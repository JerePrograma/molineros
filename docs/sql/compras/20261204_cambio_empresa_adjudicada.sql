-- Cambio de empresa adjudicada por documento, CUIT y sucursal.
BEGIN;
SET LOCAL lock_timeout = '5s';

CREATE TABLE IF NOT EXISTS compras.requerimiento_cambio_empresa (
    id_solicitud serial PRIMARY KEY,
    id_requerimiento integer NOT NULL REFERENCES compras.requerimiento(id_requerimiento),
    id_anterior integer NOT NULL, id_nuevo integer NOT NULL CHECK (id_nuevo > 0),
    empresa_anterior varchar NOT NULL, empresa_nueva varchar NOT NULL,
    cuit_anterior varchar, sucursal_anterior varchar,
    cuit_nuevo varchar NOT NULL, sucursal_nueva varchar NOT NULL,
    id_archivo bigint NOT NULL, version_pdf varchar(100) NOT NULL, sha_pdf varchar(64) NOT NULL,
    revision varchar(64) NOT NULL, renglones jsonb NOT NULL,
    total_anterior numeric, total_nuevo numeric NOT NULL,
    motivo varchar(500) NOT NULL, usuario varchar(100) NOT NULL,
    fecha timestamp NOT NULL DEFAULT clock_timestamp(),
    situacion varchar(16) NOT NULL CHECK (situacion IN ('EN_CURSO','PENDIENTE','APLICADA','REEMPLAZADA')),
    area varchar, consecuencia varchar NOT NULL,
    area_inicial varchar, consecuencia_inicial varchar NOT NULL,
    id_orden_anterior integer, id_orden_nueva integer,
    usuario_resolucion varchar(100), fecha_resolucion timestamp, motivo_resolucion varchar(500),
    transaccion bigint NOT NULL
);
DO $compatibilidad$
DECLARE c record;
BEGIN
    FOR c IN SELECT conname FROM pg_constraint WHERE conrelid='compras.requerimiento_cambio_empresa'::regclass
        AND contype='c' AND pg_get_constraintdef(oid) LIKE '%id_nuevo <> id_anterior%' LOOP
        EXECUTE format('ALTER TABLE compras.requerimiento_cambio_empresa DROP CONSTRAINT %I',c.conname);
    END LOOP;
END;
$compatibilidad$;
CREATE UNIQUE INDEX IF NOT EXISTS cambio_empresa_pendiente_req ON compras.requerimiento_cambio_empresa(id_requerimiento)
 WHERE situacion IN ('PENDIENTE','EN_CURSO');

CREATE OR REPLACE FUNCTION compras.verificar_fin_cambio_empresa()
RETURNS trigger LANGUAGE plpgsql AS $fin$
BEGIN
    IF EXISTS (SELECT 1 FROM compras.requerimiento_cambio_empresa s
                WHERE s.id_solicitud=NEW.id_solicitud AND s.situacion='EN_CURSO') THEN
        RAISE EXCEPTION 'Falta completar el cambio de empresa y vincular la OC sustituta.';
    END IF;
    RETURN NULL;
END;
$fin$;
DROP TRIGGER IF EXISTS verificar_fin_cambio_empresa ON compras.requerimiento_cambio_empresa;
CREATE CONSTRAINT TRIGGER verificar_fin_cambio_empresa AFTER INSERT OR UPDATE ON compras.requerimiento_cambio_empresa
 DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE PROCEDURE compras.verificar_fin_cambio_empresa();

CREATE OR REPLACE FUNCTION compras.renglones_precio_cambio_empresa(p_req integer, p_orden integer)
RETURNS TABLE(id_detalle integer,cantidad integer,unitario_anterior numeric,descripcion varchar,cantidad_anterior numeric)
LANGUAGE sql STABLE AS $renglones$
    SELECT d.id_detalle, d.cantidad::integer,
           CASE WHEN o.id>0 THEN od.precio_unitario ELSE d.precio_unitario_estimado END::numeric,
           coalesce(nullif(CASE WHEN to_jsonb(d)->>'tipo_item'='MEDICAMENTO' THEN to_jsonb(d)->>'nombre_medicamento'
                                ELSE to_jsonb(d)->>'descripcion_nomenclador' END,''),
                    nullif(to_jsonb(d)->>'observaciones',''),'')::varchar,
           CASE WHEN o.id>0 THEN od.cantidad ELSE d.cantidad END::numeric
      FROM compras.requerimiento_detalle d
      CROSS JOIN (SELECT coalesce(p_orden,(SELECT oc.id_orden_compra FROM compras.orden_compra oc
                         WHERE oc.id_requerimiento=p_req AND oc.baja_fecha IS NULL),0) AS id) o
      LEFT JOIN compras.orden_compra_detalle od ON od.id_orden_compra=o.id AND od.id_requerimiento_detalle=d.id_detalle
     WHERE d.id_requerimiento=p_req AND d.baja_fecha IS NULL ORDER BY d.id_detalle;
$renglones$;

CREATE OR REPLACE FUNCTION compras.previsualizar_cambio_empresa(p_req integer, p_documento integer)
RETURNS TABLE(revision varchar,id_anterior integer,id_orden integer,version_orden integer,area varchar,consecuencia varchar)
LANGUAGE plpgsql AS $previa$
DECLARE
    impacto record; anterior compras.requerimiento_presupuesto%ROWTYPE; nueva compras.requerimiento_presupuesto%ROWTYPE;
    detalle jsonb; ultima integer; identidad record; padrones jsonb;
BEGIN
    SELECT * INTO impacto FROM compras.impacto_cambio_adjudicado(p_req);
    IF NOT FOUND THEN RAISE EXCEPTION 'No se encontro el requerimiento.'; END IF;
    SELECT * INTO STRICT anterior FROM compras.requerimiento_presupuesto
     WHERE id_requerimiento=p_req AND tipo_documento=3 AND baja_fecha IS NULL AND empresa_adjudicada;
    SELECT * INTO nueva FROM compras.requerimiento_presupuesto WHERE id_requerimiento=p_req AND tipo_documento=3
      AND id_requerimiento_presupuesto=p_documento AND baja_fecha IS NULL;
    IF NOT FOUND OR coalesce(nueva.dl_file_entry_id,0)<=0 OR nullif(btrim(nueva.empresa_cuit),'') IS NULL
       OR nullif(btrim(nueva.empresa_sucursal),'') IS NULL THEN
        RAISE EXCEPTION 'Seleccione un presupuesto vigente de empresa del mismo requerimiento.';
    END IF;
    IF nueva.empresa_adjudicada AND EXISTS(SELECT 1 FROM compras.requerimiento_presupuesto p
        WHERE p.id_requerimiento=p_req AND p.tipo_documento=3 AND p.baja_fecha IS NULL AND NOT p.empresa_adjudicada
          AND p.empresa_cuit=nueva.empresa_cuit AND coalesce(p.empresa_sucursal,'')=coalesce(nueva.empresa_sucursal,'')) THEN
        RAISE EXCEPTION 'Seleccione la nueva oferta vigente de esa empresa.';
    END IF;
    id_anterior:=anterior.id_requerimiento_presupuesto;
    id_orden:=coalesce(impacto.id_orden_compra,0);
    SELECT o.version_edicion INTO version_orden FROM compras.orden_compra o WHERE o.id_orden_compra=id_orden;
    version_orden:=coalesce(version_orden,0);
    area:=impacto.area_pendiente;
    consecuencia:=impacto.consecuencia;
    IF area IS NULL AND (nullif(btrim(anterior.empresa_cuit),'') IS NULL OR nullif(btrim(anterior.empresa_sucursal),'') IS NULL) THEN
        area:='Compras'; consecuencia:='Falta identificar el CUIT y la sucursal del presupuesto adjudicado de origen.';
    ELSIF area IS NULL AND impacto.id_reclamo_prestacional>0 THEN
        SELECT * INTO STRICT identidad FROM compras.conciliar_empresa_con_rp(p_req,impacto.id_reclamo_prestacional,id_anterior,p_documento,id_orden);
        area:=identidad.area; padrones:=to_jsonb(identidad);
        IF area IS NOT NULL THEN consecuencia:=identidad.motivo; END IF;
    ELSIF area IS NULL THEN
        consecuencia:=CASE WHEN id_orden>0 THEN 'Sustituir la OC '||id_orden||' y conservar su historial.'
                           ELSE 'Actualizar la empresa y los importes conservando el estado del requerimiento.' END;
    END IF;
    SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle) INTO detalle FROM compras.renglones_precio_cambio_empresa(p_req,id_orden) d;
    IF detalle IS NULL THEN RAISE EXCEPTION 'No hay renglones vigentes para transcribir el presupuesto.'; END IF;
    SELECT max(s.id_solicitud) INTO ultima FROM compras.requerimiento_cambio_empresa s
      WHERE s.id_requerimiento=p_req AND s.situacion IN ('APLICADA','PENDIENTE','REEMPLAZADA');
    revision:=md5(jsonb_build_array(impacto.huella_impacto,to_jsonb(anterior),to_jsonb(nueva),detalle,ultima,padrones)::text);
    RETURN NEXT;
EXCEPTION WHEN NO_DATA_FOUND OR TOO_MANY_ROWS THEN
    RAISE EXCEPTION 'Debe haber una unica empresa adjudicada vigente en el requerimiento.';
END;
$previa$;

CREATE OR REPLACE FUNCTION compras.iniciar_cambio_empresa(p_req integer,p_documento integer,p_revision varchar,
    p_version_pdf varchar,p_sha_pdf varchar,p_usuario varchar,p_motivo varchar,p_ids integer[],p_unitarios numeric[])
RETURNS TABLE(id_solicitud integer,situacion varchar,id_orden integer,version_orden integer,area varchar,consecuencia varchar)
LANGUAGE plpgsql AS $inicio$
DECLARE
    vista record; previo compras.requerimiento_cambio_empresa%ROWTYPE;
    nuevo compras.requerimiento_presupuesto%ROWTYPE; viejo compras.requerimiento_presupuesto%ROWTYPE;
    desglose jsonb; faltantes integer; nuevos integer; total_previo numeric; total_propuesto numeric;
BEGIN
    IF nullif(btrim(p_usuario),'') IS NULL OR length(p_usuario)>100 OR nullif(btrim(p_motivo),'') IS NULL OR length(p_motivo)>500
       OR nullif(btrim(p_version_pdf),'') IS NULL OR length(p_version_pdf)>100
       OR p_sha_pdf IS NULL OR p_sha_pdf !~ '^[a-f0-9]{64}$' OR p_revision IS NULL OR p_revision !~ '^[a-f0-9]{32}$'
       OR coalesce(array_length(p_ids,1),0)=0 OR array_length(p_ids,1) IS DISTINCT FROM array_length(p_unitarios,1)
       OR array_ndims(p_ids)<>1 OR array_ndims(p_unitarios)<>1 OR array_lower(p_ids,1)<>1 OR array_lower(p_unitarios,1)<>1
       OR EXISTS (SELECT 1 FROM unnest(p_ids) AS x(id) GROUP BY x.id HAVING x.id IS NULL OR count(*)<>1)
       OR EXISTS (SELECT 1 FROM unnest(p_unitarios) AS x(precio) WHERE x.precio IS NULL OR x.precio='NaN'::numeric
                    OR x.precio<0 OR x.precio<>round(x.precio,2)) THEN
        RAISE EXCEPTION 'Revise el motivo, la version del presupuesto y el importe de cada renglon.';
    END IF;
    IF NOT compras.bloquear_impacto_cambio_adjudicado(p_req) THEN RAISE EXCEPTION 'No se encontro el requerimiento.'; END IF;
    -- Repetir el mismo POST confirmado conserva el resultado aun si el ganador ya cambio.
    SELECT s.* INTO previo FROM compras.requerimiento_cambio_empresa s WHERE s.id_requerimiento=p_req AND s.id_nuevo=p_documento
       AND s.revision=p_revision AND s.version_pdf=p_version_pdf AND s.sha_pdf=p_sha_pdf AND s.situacion IN ('APLICADA','PENDIENTE')
       AND jsonb_array_length(s.renglones)=array_length(p_ids,1)
       AND NOT EXISTS (SELECT 1 FROM jsonb_array_elements(s.renglones) j
                        WHERE (j->>'id_detalle')::integer<>ALL(p_ids)
                          OR (j->>'unitario_nuevo')::numeric IS DISTINCT FROM p_unitarios[array_position(p_ids,(j->>'id_detalle')::integer)])
       ORDER BY s.id_solicitud DESC LIMIT 1;
    IF FOUND THEN
        RETURN QUERY SELECT previo.id_solicitud,previo.situacion,coalesce(previo.id_orden_anterior,0),0,previo.area,previo.consecuencia;
        RETURN;
    END IF;
    SELECT * INTO STRICT vista FROM compras.previsualizar_cambio_empresa(p_req,p_documento);
    IF p_revision<>vista.revision THEN RAISE EXCEPTION 'La adjudicacion o sus antecedentes cambiaron. Consulte nuevamente.'; END IF;

    SELECT jsonb_agg(jsonb_build_object('id_detalle',d.id_detalle,'descripcion',d.descripcion,'cantidad',d.cantidad,
                   'cantidad_anterior',d.cantidad_anterior,'unitario_anterior',d.unitario_anterior,
                   'total_anterior',round(d.cantidad_anterior*d.unitario_anterior,2),'unitario_nuevo',p_unitarios[pos.i],
                   'total_nuevo',round(d.cantidad*p_unitarios[pos.i],2)) ORDER BY d.id_detalle),
           count(*) FILTER(WHERE pos.i IS NULL OR d.cantidad IS NULL OR d.cantidad<=0),count(*),
           CASE WHEN count(d.cantidad_anterior*d.unitario_anterior)=count(*) THEN sum(round(d.cantidad_anterior*d.unitario_anterior,2)) END,
           sum(round(d.cantidad*p_unitarios[pos.i],2))
      INTO desglose,faltantes,nuevos,total_previo,total_propuesto
      FROM compras.renglones_precio_cambio_empresa(p_req,vista.id_orden) d
      CROSS JOIN LATERAL (SELECT array_position(p_ids,d.id_detalle) AS i) pos;
    IF faltantes<>0 OR nuevos<>array_length(p_ids,1) OR total_propuesto IS NULL THEN
        RAISE EXCEPTION 'El desglose debe identificar una vez cada renglon vigente con su cantidad.';
    END IF;
    IF vista.id_anterior=p_documento AND NOT EXISTS(SELECT 1 FROM jsonb_array_elements(desglose) j
            WHERE (j->>'unitario_anterior')::numeric IS DISTINCT FROM (j->>'unitario_nuevo')::numeric) THEN
        RAISE EXCEPTION 'El presupuesto y sus importes ya son los adjudicados.';
    END IF;
    SELECT s.* INTO previo FROM compras.requerimiento_cambio_empresa s WHERE s.id_requerimiento=p_req AND s.situacion='PENDIENTE' FOR UPDATE;
    IF FOUND AND previo.id_anterior=vista.id_anterior AND previo.id_nuevo=p_documento AND previo.version_pdf=p_version_pdf
       AND previo.sha_pdf=p_sha_pdf AND previo.renglones=desglose THEN
        id_solicitud:=previo.id_solicitud;
        UPDATE compras.requerimiento_cambio_empresa s SET revision=p_revision,area=vista.area,consecuencia=vista.consecuencia,
            situacion=CASE WHEN vista.area IS NULL THEN 'EN_CURSO' ELSE 'PENDIENTE' END, transaccion=txid_current(),
            id_orden_anterior=nullif(vista.id_orden,0), motivo_resolucion=btrim(p_motivo)
         WHERE s.id_solicitud=previo.id_solicitud;
    ELSE
        IF previo.id_solicitud IS NOT NULL THEN
            UPDATE compras.requerimiento_cambio_empresa s SET situacion='REEMPLAZADA',fecha_resolucion=clock_timestamp(),
                  usuario_resolucion=btrim(p_usuario),motivo_resolucion=btrim(p_motivo) WHERE s.id_solicitud=previo.id_solicitud;
        END IF;
        SELECT * INTO STRICT viejo FROM compras.requerimiento_presupuesto WHERE id_requerimiento_presupuesto=vista.id_anterior;
        SELECT * INTO STRICT nuevo FROM compras.requerimiento_presupuesto WHERE id_requerimiento_presupuesto=p_documento;
        INSERT INTO compras.requerimiento_cambio_empresa AS s(id_requerimiento,id_anterior,id_nuevo,empresa_anterior,empresa_nueva,
             cuit_anterior,sucursal_anterior,cuit_nuevo,sucursal_nueva,id_archivo,version_pdf,sha_pdf,revision,renglones,
             total_anterior,total_nuevo,motivo,usuario,situacion,area,consecuencia,area_inicial,consecuencia_inicial,id_orden_anterior,transaccion)
        VALUES(p_req,vista.id_anterior,p_documento,coalesce(nullif(viejo.descripcion_empresa,''),viejo.empresa_cuit,'Presupuesto '||vista.id_anterior),
             coalesce(nullif(nuevo.descripcion_empresa,''),nuevo.empresa_cuit),viejo.empresa_cuit,viejo.empresa_sucursal,
             nuevo.empresa_cuit,nuevo.empresa_sucursal,nuevo.dl_file_entry_id,p_version_pdf,p_sha_pdf,p_revision,desglose,
             total_previo,total_propuesto,btrim(p_motivo),btrim(p_usuario),
             CASE WHEN vista.area IS NULL THEN 'EN_CURSO' ELSE 'PENDIENTE' END,vista.area,vista.consecuencia,vista.area,vista.consecuencia,nullif(vista.id_orden,0),txid_current())
        RETURNING s.id_solicitud INTO id_solicitud;
    END IF;
    situacion:=CASE WHEN vista.area IS NULL THEN 'EN_CURSO' ELSE 'PENDIENTE' END;
    id_orden:=vista.id_orden; version_orden:=vista.version_orden; area:=vista.area; consecuencia:=vista.consecuencia;
    RETURN NEXT;
END;
$inicio$;

CREATE OR REPLACE FUNCTION compras.aplicar_cambio_empresa(p_req integer,p_solicitud integer,p_usuario varchar)
RETURNS integer LANGUAGE plpgsql AS $aplicar$
DECLARE
    s compras.requerimiento_cambio_empresa%ROWTYPE;
    cantidad integer;
    impacto record;
    identidad record;
    archivadas integer;
    anteriores jsonb;
    posteriores jsonb;
BEGIN
    SELECT * INTO STRICT s FROM compras.requerimiento_cambio_empresa WHERE id_solicitud=p_solicitud AND id_requerimiento=p_req FOR UPDATE;
    IF s.transaccion<>txid_current() OR s.situacion<>'EN_CURSO' OR nullif(btrim(p_usuario),'') IS NULL
       OR NOT EXISTS (SELECT 1 FROM compras.requerimiento_presupuesto d WHERE d.id_requerimiento=p_req
                      AND d.id_requerimiento_presupuesto=s.id_anterior AND d.empresa_adjudicada AND d.baja_fecha IS NULL)
       OR (s.id_orden_anterior IS NOT NULL AND NOT EXISTS (SELECT 1 FROM compras.orden_compra_sustitucion oc
                        WHERE oc.id_orden_anterior=s.id_orden_anterior AND oc.id_orden_nueva IS NULL)) THEN
        RAISE EXCEPTION 'La preparacion del cambio de empresa no esta vigente en esta transaccion.';
    END IF;
    SELECT * INTO STRICT impacto FROM compras.impacto_cambio_adjudicado(p_req);
    IF impacto.id_reclamo_prestacional>0 THEN
        IF impacto.area_pendiente IS NOT NULL THEN RAISE EXCEPTION '%',impacto.consecuencia; END IF;
        IF NOT impacto.rp_vigente OR impacto.id_orden_compra IS NOT NULL THEN
            RAISE EXCEPTION 'El RP o la OC ya no coinciden con la preparacion confirmada.';
        END IF;
        SELECT * INTO STRICT identidad FROM compras.conciliar_empresa_con_rp(p_req,impacto.id_reclamo_prestacional,s.id_anterior,s.id_nuevo,0);
        IF identidad.area IS NOT NULL THEN RAISE EXCEPTION '%',identidad.motivo; END IF;
        anteriores:=impacto.valores_prestaciones;
        WITH nuevos AS (
            SELECT m.id_rp_prestacion,j.unitario_nuevo,c.ospim,c.ps,c.imesa,c.sss
              FROM jsonb_to_recordset(s.renglones) AS j(id_detalle integer,unitario_nuevo numeric,total_nuevo numeric)
              JOIN compras.prestaciones_rp_por_renglon(p_req,impacto.id_reclamo_prestacional) m USING(id_detalle)
              CROSS JOIN LATERAL compras.reparto_prestacion_cambio_adjudicado(p_req,m.id_rp_prestacion,j.total_nuevo) c
             WHERE c.impedimento IS NULL
        )
        UPDATE autorizaciones.reclamos_prestacionales_prestaciones x
           SET importe=n.unitario_nuevo,cargo_ospim=n.ospim,cargo_ps=n.ps,cargo_imesa=n.imesa,reconocido_sss=n.sss,
               comprobante_cuit=s.cuit_nuevo,comprobante_cuit_sucursal=s.sucursal_nueva,
               comprobante_cantidad=1,comprobante_importe=s.total_nuevo,comprobante_total=s.total_nuevo
          FROM nuevos n WHERE x.id=n.id_rp_prestacion AND x.id_reclamo_prestacional=impacto.id_reclamo_prestacional AND x.baja_fecha IS NULL;
        GET DIAGNOSTICS cantidad=ROW_COUNT;
        IF cantidad<>jsonb_array_length(s.renglones) THEN RAISE EXCEPTION 'Cambio el conjunto de prestaciones del RP.'; END IF;
        -- Los presupuestos de empresa conservan id_prestador nulo; una referencia previa de detalle cambia con su ficha.
        UPDATE compras.requerimiento_detalle SET id_prestador=identidad.ficha_nueva
         WHERE id_requerimiento=p_req AND baja_fecha IS NULL AND id_prestador=identidad.ficha_anterior;
        posteriores:=compras.valores_prestaciones_cambio_adjudicado(p_req);
        UPDATE compras.requerimiento_cambio_empresa SET renglones=(
            SELECT jsonb_agg(j||jsonb_build_object('ficha_anterior',identidad.ficha_anterior,'ficha_nueva',identidad.ficha_nueva,
                     'rp_anterior',a,'rp_nuevo',n) ORDER BY m.id_detalle)
              FROM jsonb_array_elements(s.renglones) j JOIN compras.prestaciones_rp_por_renglon(p_req,impacto.id_reclamo_prestacional) m
                ON m.id_detalle=(j->>'id_detalle')::integer
              JOIN jsonb_array_elements(anteriores) a ON (a->>'id')::integer=m.id_rp_prestacion
              JOIN jsonb_array_elements(posteriores) n ON (n->>'id')::integer=m.id_rp_prestacion)
         WHERE id_solicitud=p_solicitud;
        PERFORM compras.retirar_preparacion_por_cambio_adjudicado(p_req,impacto.id_reclamo_prestacional,p_usuario,s.motivo);
    END IF;
    archivadas:=compras.preparar_cambio_oferta_empresa(p_req,s.id_nuevo,p_usuario);
    IF compras.quitar_adjudicacion_empresas(p_req)+archivadas<1 THEN
        RAISE EXCEPTION 'Ya no hay una adjudicacion anterior para sustituir.';
    END IF;
    IF compras.marcar_cotizacion_empresa(s.id_nuevo,p_req)<>1 THEN
        RAISE EXCEPTION 'No se pudo actualizar la cotizacion de empresa seleccionada.';
    END IF;
    UPDATE compras.requerimiento_detalle d
       SET precio_unitario_estimado=j.unitario_nuevo,precio_total_estimado=j.total_nuevo,
           modi_usr=btrim(p_usuario),modi_fecha=clock_timestamp()
      FROM jsonb_to_recordset(s.renglones) AS j(id_detalle integer,cantidad integer,unitario_nuevo numeric,total_nuevo numeric)
     WHERE d.id_requerimiento=p_req AND d.id_detalle=j.id_detalle AND d.cantidad=j.cantidad AND d.baja_fecha IS NULL;
    GET DIAGNOSTICS cantidad=ROW_COUNT;
    IF cantidad<>jsonb_array_length(s.renglones) THEN RAISE EXCEPTION 'Cambió el detalle del requerimiento.'; END IF;
    RETURN 1;
END;
$aplicar$;

CREATE OR REPLACE FUNCTION compras.finalizar_cambio_empresa(p_req integer,p_solicitud integer,p_orden_nueva integer,p_usuario varchar)
RETURNS integer LANGUAGE plpgsql AS $finalizar$
DECLARE s compras.requerimiento_cambio_empresa%ROWTYPE;
BEGIN
    SELECT * INTO STRICT s FROM compras.requerimiento_cambio_empresa WHERE id_solicitud=p_solicitud AND id_requerimiento=p_req FOR UPDATE;
    IF s.situacion<>'EN_CURSO' OR s.transaccion<>txid_current() OR nullif(btrim(p_usuario),'') IS NULL OR p_orden_nueva IS NULL
       OR NOT EXISTS (SELECT 1 FROM compras.requerimiento_presupuesto d WHERE d.id_requerimiento=p_req
             AND d.id_requerimiento_presupuesto=s.id_nuevo AND d.empresa_adjudicada AND d.baja_fecha IS NULL)
       OR (s.id_orden_anterior IS NULL AND p_orden_nueva<>0)
       OR (s.id_orden_anterior IS NOT NULL AND NOT EXISTS (
              SELECT 1 FROM compras.orden_compra_sustitucion oc WHERE oc.id_orden_anterior=s.id_orden_anterior AND oc.id_orden_nueva=p_orden_nueva)) THEN
        RAISE EXCEPTION 'La adjudicacion y su orden sustituta deben quedar confirmadas juntas.';
    END IF;
    UPDATE compras.requerimiento_cambio_empresa SET situacion='APLICADA',id_orden_nueva=nullif(p_orden_nueva,0),
          usuario_resolucion=btrim(p_usuario),fecha_resolucion=clock_timestamp() WHERE id_solicitud=p_solicitud;
    PERFORM compras.actualizar_solicitud_autorizacion(p_req,'EMPRESA',p_solicitud::bigint,p_usuario);
    RETURN 1;
END;
$finalizar$;

CREATE OR REPLACE FUNCTION compras.historial_cambio_empresa(p_req integer)
RETURNS SETOF compras.requerimiento_cambio_empresa LANGUAGE sql STABLE AS $historial$
    SELECT s.* FROM compras.requerimiento_cambio_empresa s WHERE s.id_requerimiento=p_req ORDER BY s.id_solicitud DESC;
$historial$;

CREATE OR REPLACE FUNCTION compras.tiene_rectificacion_adjudicado(p_requerimiento integer)
RETURNS boolean LANGUAGE sql STABLE AS $consulta$
    SELECT EXISTS(SELECT 1 FROM compras.requerimiento_cambio_adjudicado WHERE id_requerimiento=p_requerimiento)
        OR EXISTS(SELECT 1 FROM compras.requerimiento_cambio_empresa WHERE id_requerimiento=p_requerimiento);
$consulta$;

CREATE OR REPLACE FUNCTION compras.pendientes_cambio_adjudicado(p_requerimientos integer[])
RETURNS TABLE(id_requerimiento integer,area_pendiente varchar) LANGUAGE sql STABLE AS $areas$
    SELECT s.id_requerimiento,s.area_pendiente FROM compras.requerimiento_cambio_adjudicado s
     WHERE s.situacion='PENDIENTE' AND s.id_requerimiento=ANY(p_requerimientos)
    UNION ALL
    SELECT s.id_requerimiento,s.area FROM compras.requerimiento_cambio_empresa s
     WHERE s.situacion='PENDIENTE' AND s.id_requerimiento=ANY(p_requerimientos);
$areas$;

COMMIT;
