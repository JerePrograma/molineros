-- Propuestas comerciales de renglones. Los cambios clinicos del RP se confirman en Autorizaciones.
BEGIN;
CREATE TABLE IF NOT EXISTS compras.requerimiento_rectificacion_renglon (
    id_solicitud bigserial PRIMARY KEY,
    id_requerimiento integer NOT NULL REFERENCES compras.requerimiento(id_requerimiento),
    operacion varchar(12) NOT NULL CHECK(operacion IN ('ALTA','BAJA','SUSTITUCION')),
    id_detalle_anterior integer,
    id_detalle_nuevo integer,
    id_prestacion_nueva integer,
    descripcion_nueva varchar(500),
    id_tipo_prestacion integer,
    cantidad integer NOT NULL,
    unitario numeric NOT NULL,
    id_presupuesto integer NOT NULL REFERENCES compras.requerimiento_presupuesto(id_requerimiento_presupuesto),
    precios_empresa jsonb NOT NULL DEFAULT '{}'::jsonb,
    respaldo varchar(64) NOT NULL,
    revision varchar(32) NOT NULL,
    renglones jsonb NOT NULL,
    detalle_anterior jsonb,
    detalle_nuevo jsonb,
    impacto_inicial jsonb NOT NULL,
    total_anterior numeric NOT NULL,
    total_nuevo numeric NOT NULL,
    situacion varchar(12) NOT NULL DEFAULT 'PENDIENTE' CHECK(situacion IN ('PENDIENTE','APLICADA','REEMPLAZADA')),
    area varchar,
    consecuencia text NOT NULL,
    motivo varchar(500) NOT NULL CHECK(btrim(motivo)<>''),
    usuario varchar(100) NOT NULL CHECK(btrim(usuario)<>''),
    fecha timestamp NOT NULL DEFAULT clock_timestamp(),
    id_orden_anterior integer,
    id_orden_nueva integer,
    seguimiento jsonb NOT NULL DEFAULT '[]'::jsonb,
    revision_resolucion varchar(32),
    impacto_resolucion jsonb,
    motivo_resolucion varchar(500),
    usuario_resolucion varchar(100),
    fecha_resolucion timestamp,
    UNIQUE(id_requerimiento,revision,respaldo)
);
CREATE UNIQUE INDEX IF NOT EXISTS rectificacion_renglon_pendiente
    ON compras.requerimiento_rectificacion_renglon(id_requerimiento) WHERE situacion='PENDIENTE';

CREATE OR REPLACE FUNCTION compras.revisar_rectificacion_renglon(
    p_req integer,p_operacion varchar,p_anterior integer,p_prestacion integer,p_tipo integer,
    p_cantidad integer,p_unitario numeric,p_presupuesto integer,p_precios_empresa jsonb DEFAULT '{}'::jsonb,p_descripcion varchar DEFAULT NULL)
RETURNS TABLE(revision varchar,renglones jsonb,id_rp integer,id_orden integer,area varchar,consecuencia text,
              total_anterior numeric,total_nuevo numeric,detalle_anterior jsonb,detalle_nuevo jsonb,
              prestador integer,empresa boolean,nombre_proveedor varchar)
LANGUAGE plpgsql STABLE AS $revision$
DECLARE
    req compras.requerimiento%ROWTYPE;
    doc compras.requerimiento_presupuesto%ROWTYPE;
    original compras.requerimiento_detalle%ROWTYPE;
    d compras.requerimiento_detalle%ROWTYPE;
    nom autorizaciones.nomenclador%ROWTYPE;
    impacto record;
    cotizacion record;
    nuevo jsonb;
    filas jsonb:='[]'::jsonb;
    tipo integer;
    cant integer;
    unit numeric;
    cuit varchar;
    rp_prestacion record;
    reparto record;
BEGIN
    SELECT * INTO STRICT req FROM compras.requerimiento WHERE id_requerimiento=p_req;
    IF req.baja_fecha IS NOT NULL OR req.estado NOT IN (1,2,3,4,5,6,7) THEN RAISE EXCEPTION 'El requerimiento no esta activo.'; END IF;
    IF p_operacion IS NULL OR p_operacion NOT IN ('ALTA','BAJA','SUSTITUCION')
       OR (p_operacion='ALTA') IS DISTINCT FROM (coalesce(p_anterior,0)=0)
       OR p_anterior IS NULL OR p_anterior<0 OR p_cantidad IS NULL OR p_unitario IS NULL OR p_unitario<0 OR p_unitario='NaN'::numeric
       OR (p_operacion<>'BAJA' AND (coalesce(p_prestacion,0)<0 OR p_cantidad<=0
            OR (coalesce(p_prestacion,0)=0 AND (nullif(btrim(p_descripcion),'') IS NULL OR length(p_descripcion)>500))))
       OR (p_operacion='BAJA' AND (coalesce(p_prestacion,0)<>0 OR p_cantidad<>0 OR p_unitario<>0)) THEN
        RAISE EXCEPTION 'Revise la operacion, el producto, la cantidad y el precio propuestos.';
    END IF;
    SELECT * INTO STRICT doc FROM compras.requerimiento_presupuesto WHERE id_requerimiento=p_req
     AND id_requerimiento_presupuesto=p_presupuesto AND baja_fecha IS NULL AND tipo_documento IN(1,3) AND dl_file_entry_id>0;
    prestador:=coalesce(doc.id_prestador,0); empresa:=doc.tipo_documento=3;
    IF NOT empresa AND p_operacion<>'BAJA' AND coalesce(p_prestacion,0)=0 THEN
        RAISE EXCEPTION 'La oferta del prestador requiere un producto del nomenclador.';
    END IF;
    nombre_proveedor:=coalesce(doc.descripcion_prestador,doc.descripcion_empresa);
    IF NOT empresa AND (prestador<=0 OR NOT EXISTS (SELECT 1 FROM public.prestador pr
        WHERE pr.id_prestador=prestador AND pr.baja_fecha IS NULL AND nullif(btrim(pr.cuit::text),'') IS NOT NULL)) THEN
        RAISE EXCEPTION 'El presupuesto debe identificar a un prestador activo.';
    END IF;
    IF p_anterior>0 THEN
        SELECT * INTO STRICT original FROM compras.requerimiento_detalle WHERE id_requerimiento=p_req
         AND id_detalle=p_anterior AND baja_fecha IS NULL;
        detalle_anterior:=to_jsonb(original);
    END IF;
    tipo:=coalesce(nullif(p_tipo,0),original.id_tipo_prestacion);
    IF p_operacion<>'BAJA' AND coalesce(p_prestacion,0)>0 THEN
        SELECT * INTO STRICT nom FROM autorizaciones.nomenclador WHERE id_prestacion=p_prestacion AND baja_fecha IS NULL;
        PERFORM compras.validar_nomenclador_configurado(req.id_sector,tipo,nom.id_prestacion,nom.id_tipo_nomenclador);
        IF original.id_prestacion=nom.id_prestacion OR EXISTS (SELECT 1 FROM compras.requerimiento_detalle
            WHERE id_requerimiento=p_req AND baja_fecha IS NULL AND id_prestacion=nom.id_prestacion) THEN
            RAISE EXCEPTION 'El producto ya figura en el detalle vigente. Rectifique su cantidad o su precio desde la oferta.';
        END IF;
        nuevo:=jsonb_build_object('id_detalle',0,'id_requerimiento',p_req,'tipo_item','NOMENCLADOR',
            'id_tipo_prestacion',tipo,'id_prestacion',nom.id_prestacion,'id_tipo_nomenclador',nom.id_tipo_nomenclador,
            'codigo_nomenclador',nom.codigo,'descripcion_nomenclador',nom.descripcion,
            'id_prestador',nullif(prestador,0),'cantidad',p_cantidad,'precio_unitario_estimado',p_unitario,
            'precio_total_estimado',round(p_cantidad*p_unitario,2));
        detalle_nuevo:=nuevo;
    ELSIF p_operacion<>'BAJA' THEN
        IF NOT EXISTS(SELECT 1 FROM compras.sector_requerimiento sec
            CROSS JOIN LATERAL regexp_split_to_table((SELECT valor FROM public.system_config
                WHERE id='COMPRAS_SECTORES_DETALLE_OBSERVACION'),';') permitido
            WHERE sec.id_sector=req.id_sector AND upper(regexp_replace(sec.descripcion,'[^a-zA-Z0-9]','','g'))=upper(regexp_replace(permitido,'[^a-zA-Z0-9]','','g'))) THEN
            RAISE EXCEPTION 'Este sector requiere seleccionar un producto del nomenclador.';
        END IF;
        nuevo:=jsonb_build_object('id_detalle',0,'id_requerimiento',p_req,'tipo_item','OBSERVACION',
            'id_tipo_prestacion',nullif(tipo,0),'observaciones',btrim(p_descripcion),'id_prestador',nullif(prestador,0),
            'cantidad',p_cantidad,'precio_unitario_estimado',p_unitario,'precio_total_estimado',round(p_cantidad*p_unitario,2));
        detalle_nuevo:=nuevo;
    END IF;
    total_anterior:=0;
    FOR d IN SELECT * FROM compras.requerimiento_detalle WHERE id_requerimiento=p_req AND baja_fecha IS NULL ORDER BY id_detalle LOOP
        total_anterior:=total_anterior+coalesce(d.precio_total_estimado,0);
        IF d.id_detalle=p_anterior THEN CONTINUE; END IF;
        IF empresa THEN
            IF jsonb_typeof(p_precios_empresa) IS DISTINCT FROM 'object'
               OR (p_precios_empresa->>d.id_detalle::text) IS NULL THEN
                RAISE EXCEPTION 'Transcriba el unitario de cada producto vigente contra el presupuesto de la empresa.';
            END IF;
            cant:=d.cantidad;unit:=(p_precios_empresa->>d.id_detalle::text)::numeric;
        ELSE
            SELECT f.cantidad,f.importe_unitario INTO cotizacion FROM compras.requerimiento_comparativa c
            JOIN compras.requerimiento_comparativa_detalle f USING(id_comparativa)
             WHERE c.id_requerimiento=p_req AND c.id_prestador=prestador AND f.id_prestacion=d.id_prestacion;
            cant:=coalesce(cotizacion.cantidad,0);unit:=coalesce(cotizacion.importe_unitario,0);
            IF (cotizacion.cantidad IS NULL)<>(cotizacion.importe_unitario IS NULL) OR cant<0 OR unit<0 OR unit='NaN'::numeric THEN
                RAISE EXCEPTION 'Complete los importes de los otros productos en la oferta elegida.';
            END IF;
        END IF;
        IF cant IS NULL OR unit IS NULL THEN RAISE EXCEPTION 'Faltan importes de los renglones vigentes.'; END IF;
        IF cant=0 OR (btrim(coalesce(d.codigo_nomenclador::text,''))='9999009' AND unit=0) THEN cant:=0;unit:=0; END IF;
        filas:=filas||jsonb_build_array(to_jsonb(d)||jsonb_build_object('id_prestador',nullif(prestador,0),
            'cantidad',cant,'precio_unitario_estimado',unit,'precio_total_estimado',round(cant*unit,2)));
    END LOOP;
    IF nuevo IS NOT NULL THEN filas:=filas||jsonb_build_array(nuevo); END IF;
    IF NOT EXISTS(SELECT 1 FROM jsonb_array_elements(filas) f WHERE (f->>'cantidad')::integer>0) THEN
        RAISE EXCEPTION 'La rectificacion debe conservar al menos un producto adjudicable.';
    END IF;
    SELECT coalesce(sum((f->>'precio_total_estimado')::numeric),0) INTO total_nuevo FROM jsonb_array_elements(filas) f;
    SELECT * INTO STRICT impacto FROM compras.impacto_cambio_adjudicado(p_req);
    id_rp:=coalesce(impacto.id_reclamo_prestacional,0);id_orden:=coalesce(impacto.id_orden_compra,0);
    area:=impacto.area_pendiente;
    consecuencia:=impacto.consecuencia;
    IF area IS NULL AND id_rp>0 THEN
        SELECT coalesce(doc.empresa_cuit,pr.cuit) INTO cuit FROM public.prestador pr WHERE pr.id_prestador=prestador;
        IF empresa THEN cuit:=doc.empresa_cuit; END IF;
        IF NOT EXISTS (SELECT 1 FROM autorizaciones.reclamos_prestacionales rp WHERE rp.id=id_rp
                         AND rp.baja_fecha IS NULL AND rp.cuil_titular=req.afiliado_cuil_titular AND rp.inte=req.afiliado_int)
           OR (SELECT count(*) FROM autorizaciones.reclamos_prestacionales_prestaciones x WHERE x.id_reclamo_prestacional=id_rp AND x.baja_fecha IS NULL)
              <> (SELECT count(*) FROM jsonb_array_elements(filas) f WHERE (f->>'cantidad')::integer>0)
           OR EXISTS (
              SELECT 1 FROM jsonb_array_elements(filas) f
              LEFT JOIN autorizaciones.reclamos_prestacionales_prestaciones x ON x.id_reclamo_prestacional=id_rp
               AND x.baja_fecha IS NULL AND ((f->>'id_prestacion')::integer=x.id_prestacion
                    OR ((f->>'id_prestacion') IS NULL AND (f->>'id_medicamento')::integer=x.id_medicamento))
              WHERE (f->>'cantidad')::integer>0 GROUP BY f
              HAVING count(x.id)<>1 OR max(x.cantidad)::numeric IS DISTINCT FROM (f->>'cantidad')::numeric
                  OR round(max(x.importe)::numeric,2) IS DISTINCT FROM round((f->>'precio_unitario_estimado')::numeric,2)
                  OR max(btrim(x.comprobante_cuit::text)) IS DISTINCT FROM nullif(btrim(cuit),'')) THEN
            area:='Autorizaciones';
            consecuencia:='Autorizaciones debe confirmar en el RP los productos, cantidades, importes y prestador propuestos. Luego ABM puede retomar esta rectificacion.';
        END IF;
    END IF;
    IF area IS NULL AND id_rp>0 THEN
        FOR rp_prestacion IN SELECT * FROM autorizaciones.reclamos_prestacionales_prestaciones
            WHERE id_reclamo_prestacional=id_rp AND baja_fecha IS NULL LOOP
            SELECT * INTO STRICT reparto FROM compras.reparto_prestacion_cambio_adjudicado(
                p_req,rp_prestacion.id,round(rp_prestacion.cantidad::numeric*rp_prestacion.importe::numeric,2));
            IF reparto.impedimento IS NOT NULL THEN
                area:='Autorizaciones';consecuencia:=reparto.impedimento;EXIT;
            END IF;
        END LOOP;
    END IF;
    IF area IS NULL THEN
        consecuencia:='Se aplicaran los productos e importes revisados, conservando el RP y la autorizacion vigentes.'
            ||CASE WHEN id_orden>0 THEN ' Se sustituira la OC reversible.' ELSE '' END;
    END IF;
    renglones:=filas;
    revision:=md5(jsonb_build_array(to_jsonb(req),to_jsonb(doc),to_jsonb(impacto),p_operacion,p_anterior,p_prestacion,tipo,
        p_cantidad,p_unitario,filas,(SELECT to_jsonb(n) FROM compras.requerimiento_autorizacion_notificacion n WHERE n.id_requerimiento=p_req))::text)::varchar;
    RETURN NEXT;
END;
$revision$;

CREATE OR REPLACE FUNCTION compras.registrar_rectificacion_renglon(p_req integer,p_operacion varchar,p_anterior integer,
    p_prestacion integer,p_tipo integer,p_cantidad integer,p_unitario numeric,p_presupuesto integer,
    p_revision varchar,p_respaldo varchar,p_motivo varchar,p_usuario varchar,p_precios_empresa jsonb DEFAULT '{}'::jsonb,p_descripcion varchar DEFAULT NULL)
RETURNS bigint LANGUAGE plpgsql AS $registrar$
DECLARE vista record; solicitud bigint;
BEGIN
    IF nullif(btrim(p_motivo),'') IS NULL OR length(p_motivo)>500 OR nullif(btrim(p_usuario),'') IS NULL
       OR length(p_usuario)>100 OR p_respaldo !~ '^[0-9a-f]{64}$' THEN RAISE EXCEPTION 'Revise la fuente e indique el motivo de la rectificacion.'; END IF;
    IF NOT compras.bloquear_impacto_cambio_adjudicado(p_req) THEN RAISE EXCEPTION 'El requerimiento no existe.'; END IF;
    SELECT id_solicitud INTO solicitud FROM compras.requerimiento_rectificacion_renglon
     WHERE id_requerimiento=p_req AND revision=p_revision AND respaldo=p_respaldo;
    IF FOUND THEN RETURN solicitud; END IF;
    SELECT * INTO STRICT vista FROM compras.revisar_rectificacion_renglon(p_req,p_operacion,p_anterior,p_prestacion,p_tipo,p_cantidad,p_unitario,p_presupuesto,p_precios_empresa,p_descripcion);
    IF vista.revision IS DISTINCT FROM p_revision THEN RAISE EXCEPTION 'Los datos cambiaron. Vuelva a revisar la propuesta.'; END IF;
    UPDATE compras.requerimiento_rectificacion_renglon SET situacion='REEMPLAZADA',usuario_resolucion=btrim(p_usuario),
           motivo_resolucion=btrim(p_motivo),fecha_resolucion=clock_timestamp()
     WHERE id_requerimiento=p_req AND situacion='PENDIENTE';
    INSERT INTO compras.requerimiento_rectificacion_renglon(id_requerimiento,operacion,id_detalle_anterior,id_prestacion_nueva,descripcion_nueva,
        id_tipo_prestacion,cantidad,unitario,id_presupuesto,precios_empresa,respaldo,revision,renglones,detalle_anterior,detalle_nuevo,impacto_inicial,
        total_anterior,total_nuevo,area,consecuencia,motivo,usuario,id_orden_anterior)
    VALUES(p_req,p_operacion,nullif(p_anterior,0),nullif(p_prestacion,0),nullif(btrim(p_descripcion),''),nullif(p_tipo,0),p_cantidad,p_unitario,p_presupuesto,
        coalesce(p_precios_empresa,'{}'::jsonb),p_respaldo,p_revision,vista.renglones,vista.detalle_anterior,vista.detalle_nuevo,
        jsonb_build_object('impacto',(SELECT to_jsonb(i) FROM compras.impacto_cambio_adjudicado(p_req) i),'productos',to_jsonb(vista)),vista.total_anterior,vista.total_nuevo,
        vista.area,vista.consecuencia,btrim(p_motivo),btrim(p_usuario),nullif(vista.id_orden,0)) RETURNING id_solicitud INTO solicitud;
    RETURN solicitud;
END;
$registrar$;

CREATE OR REPLACE FUNCTION compras.revisar_solicitud_renglon(p_req integer,p_solicitud bigint)
RETURNS TABLE(revision varchar,renglones jsonb,id_rp integer,id_orden integer,area varchar,consecuencia text,
              total_anterior numeric,total_nuevo numeric,detalle_anterior jsonb,detalle_nuevo jsonb,
              prestador integer,empresa boolean,nombre_proveedor varchar)
LANGUAGE plpgsql STABLE AS $revisar$
DECLARE s compras.requerimiento_rectificacion_renglon%ROWTYPE; v record;
BEGIN
    SELECT * INTO STRICT s FROM compras.requerimiento_rectificacion_renglon WHERE id_requerimiento=p_req AND id_solicitud=p_solicitud AND situacion='PENDIENTE';
    SELECT * INTO STRICT v FROM compras.revisar_rectificacion_renglon(p_req,s.operacion,coalesce(s.id_detalle_anterior,0),
        coalesce(s.id_prestacion_nueva,0),coalesce(s.id_tipo_prestacion,0),s.cantidad,s.unitario,s.id_presupuesto,s.precios_empresa,s.descripcion_nueva);
    IF v.renglones IS DISTINCT FROM s.renglones OR v.detalle_anterior IS DISTINCT FROM s.detalle_anterior THEN
        v.area:='Compras';v.consecuencia:='La oferta o el detalle cambio. Prepare una nueva propuesta con los valores vigentes.';
    END IF;
    RETURN QUERY SELECT v.revision,v.renglones,v.id_rp,v.id_orden,v.area,v.consecuencia,v.total_anterior,v.total_nuevo,
        v.detalle_anterior,v.detalle_nuevo,v.prestador,v.empresa,v.nombre_proveedor;
END;
$revisar$;

CREATE OR REPLACE FUNCTION compras.preparar_orden_rectificacion_renglon(p_req integer,p_solicitud bigint,p_orden integer)
RETURNS void LANGUAGE plpgsql AS $orden$
BEGIN
    UPDATE compras.requerimiento_rectificacion_renglon SET id_orden_anterior=nullif(p_orden,0)
     WHERE id_requerimiento=p_req AND id_solicitud=p_solicitud AND situacion='PENDIENTE';
    IF NOT FOUND THEN RAISE EXCEPTION 'La solicitud de productos ya no esta pendiente.'; END IF;
END;
$orden$;

CREATE OR REPLACE FUNCTION compras.aplicar_rectificacion_renglon(p_req integer,p_solicitud bigint,p_revision varchar,p_usuario varchar)
RETURNS integer LANGUAGE plpgsql AS $aplicar$
DECLARE s compras.requerimiento_rectificacion_renglon%ROWTYPE; vista record; f jsonb; nuevo integer; actualizado integer;
BEGIN
    IF NOT compras.bloquear_impacto_cambio_adjudicado(p_req) THEN RAISE EXCEPTION 'El requerimiento no existe.'; END IF;
    SELECT * INTO STRICT s FROM compras.requerimiento_rectificacion_renglon WHERE id_requerimiento=p_req AND id_solicitud=p_solicitud AND situacion='PENDIENTE' FOR UPDATE;
    IF s.id_prestacion_nueva>0 THEN PERFORM 1 FROM autorizaciones.nomenclador WHERE id_prestacion=s.id_prestacion_nueva FOR SHARE; END IF;
    SELECT * INTO STRICT vista FROM compras.revisar_solicitud_renglon(p_req,p_solicitud);
    IF vista.revision IS DISTINCT FROM p_revision THEN RAISE EXCEPTION 'La propuesta cambio durante la confirmacion.'; END IF;
    IF vista.area IS NOT NULL THEN RAISE EXCEPTION '%',vista.consecuencia; END IF;
    IF vista.id_orden>0 THEN RAISE EXCEPTION 'La OC debe sustituirse en esta misma transaccion.'; END IF;
    IF s.id_orden_anterior>0 AND NOT EXISTS(SELECT 1 FROM compras.orden_compra_sustitucion
         WHERE id_orden_anterior=s.id_orden_anterior AND id_requerimiento=p_req AND id_orden_nueva IS NULL) THEN
        RAISE EXCEPTION 'Falta preparar la sustitucion de la OC.';
    END IF;
    IF vista.prestador>0 THEN PERFORM compras.registrar_version_oferta(p_req,vista.prestador,p_usuario); END IF;
    IF s.id_detalle_anterior>0 THEN
        UPDATE compras.requerimiento_detalle SET baja_fecha=localtimestamp,baja_usr=btrim(p_usuario),
               baja_por_adjudicacion=NULL,modi_fecha=localtimestamp,modi_usr=btrim(p_usuario)
         WHERE id_requerimiento=p_req AND id_detalle=s.id_detalle_anterior AND baja_fecha IS NULL;
        IF NOT FOUND THEN RAISE EXCEPTION 'El renglon anterior cambio.'; END IF;
    END IF;
    IF s.operacion<>'BAJA' THEN
        SELECT * INTO STRICT nuevo FROM compras.insertar_detalle_requerimiento(p_req,(vista.detalle_nuevo->>'tipo_item')::varchar,
            (vista.detalle_nuevo->>'id_tipo_prestacion')::integer,(vista.detalle_nuevo->>'id_prestacion')::integer,
            (vista.detalle_nuevo->>'id_tipo_nomenclador')::integer,(vista.detalle_nuevo->>'codigo_nomenclador')::varchar,
            (vista.detalle_nuevo->>'descripcion_nomenclador')::varchar,NULL,NULL,NULL,s.cantidad,
            (vista.detalle_nuevo->>'observaciones')::varchar,btrim(p_usuario));
        PERFORM compras.registrar_sustitucion_detalle(p_req,coalesce(s.id_detalle_anterior,0),nuevo,s.motivo,p_usuario,s.operacion);
    END IF;
    FOR f IN SELECT value FROM jsonb_array_elements(vista.renglones) LOOP
        actualizado:=CASE WHEN (f->>'id_detalle')::integer=0 THEN nuevo ELSE (f->>'id_detalle')::integer END;
        UPDATE compras.requerimiento_detalle d SET id_prestador=nullif(vista.prestador,0),
            cantidad_solicitada=coalesce(d.cantidad_solicitada,nullif(d.cantidad,0)),cantidad=(f->>'cantidad')::integer,
            precio_unitario_estimado=(f->>'precio_unitario_estimado')::numeric,
            precio_total_estimado=(f->>'precio_total_estimado')::numeric,
            baja_por_adjudicacion=CASE WHEN (f->>'cantidad')::integer=0 THEN true END,
            baja_fecha=CASE WHEN (f->>'cantidad')::integer=0 THEN localtimestamp END,
            baja_usr=CASE WHEN (f->>'cantidad')::integer=0 THEN btrim(p_usuario) END,
            modi_fecha=localtimestamp,modi_usr=btrim(p_usuario)
         WHERE d.id_requerimiento=p_req AND d.id_detalle=actualizado AND d.baja_fecha IS NULL;
        IF NOT FOUND THEN RAISE EXCEPTION 'Un renglon propuesto cambio durante la confirmacion.'; END IF;
    END LOOP;
    IF vista.prestador>0 THEN
        DELETE FROM compras.requerimiento_comparativa_detalle d USING compras.requerimiento_comparativa c
         WHERE d.id_comparativa=c.id_comparativa AND c.id_requerimiento=p_req AND c.id_prestador=vista.prestador
           AND NOT EXISTS(SELECT 1 FROM jsonb_array_elements(vista.renglones) propuesta WHERE (propuesta->>'id_prestacion')::integer=d.id_prestacion);
        FOR f IN SELECT value FROM jsonb_array_elements(vista.renglones) LOOP
            IF (f->>'cantidad')::integer>0 THEN
                PERFORM compras.guardar_detalle_comparativa((f->>'cantidad')::integer,(f->>'precio_unitario_estimado')::numeric,p_usuario::text,
                    (SELECT id_comparativa FROM compras.requerimiento_comparativa WHERE id_requerimiento=p_req AND id_prestador=vista.prestador),
                    (f->>'id_prestacion')::integer,coalesce((SELECT d.id_detalle FROM compras.requerimiento_comparativa_detalle d
                        JOIN compras.requerimiento_comparativa c USING(id_comparativa)
                       WHERE c.id_requerimiento=p_req AND c.id_prestador=vista.prestador AND d.id_prestacion=(f->>'id_prestacion')::integer),0));
            END IF;
        END LOOP;
        PERFORM compras.marcar_oferta_adjudicada(p_req,vista.prestador,p_usuario);
    END IF;
    IF vista.empresa THEN
        PERFORM compras.preparar_cambio_oferta_empresa(p_req,s.id_presupuesto,p_usuario);
        PERFORM compras.quitar_adjudicacion_empresas(p_req);
        PERFORM compras.marcar_cotizacion_empresa(s.id_presupuesto,p_req);
    END IF;
    IF vista.id_rp>0 THEN
        UPDATE autorizaciones.reclamos_prestacionales_prestaciones
           SET comprobante_cantidad=1,comprobante_importe=vista.total_nuevo,comprobante_total=vista.total_nuevo
         WHERE id_reclamo_prestacional=vista.id_rp AND baja_fecha IS NULL AND comprobante_tipo='OTR';
    END IF;
    UPDATE compras.requerimiento_rectificacion_renglon SET id_detalle_nuevo=nuevo WHERE id_solicitud=p_solicitud;
    UPDATE compras.requerimiento SET modi_usr=btrim(p_usuario),modi_fecha=localtimestamp WHERE id_requerimiento=p_req;
    RETURN coalesce(nuevo,s.id_detalle_anterior,0);
END;
$aplicar$;

CREATE OR REPLACE FUNCTION compras.finalizar_rectificacion_renglon(p_req integer,p_solicitud bigint,p_revision varchar,p_orden integer,p_motivo varchar,p_usuario varchar)
RETURNS void LANGUAGE plpgsql AS $finalizar$
BEGIN
    UPDATE compras.requerimiento_rectificacion_renglon SET situacion='APLICADA',area=NULL,revision_resolucion=p_revision,
        consecuencia='Se aplicaron los productos y sus importes. Se conservaron el RP y la autorizacion vigentes.', 
        impacto_resolucion=(SELECT to_jsonb(i) FROM compras.impacto_cambio_adjudicado(p_req) i),
        id_orden_nueva=nullif(p_orden,0),motivo_resolucion=btrim(p_motivo),usuario_resolucion=btrim(p_usuario),fecha_resolucion=clock_timestamp()
     WHERE id_requerimiento=p_req AND id_solicitud=p_solicitud AND situacion='PENDIENTE';
    IF NOT FOUND THEN RAISE EXCEPTION 'La rectificacion de productos cambio.'; END IF;
    PERFORM compras.actualizar_solicitud_autorizacion(p_req,'RENGLONES',p_solicitud,p_usuario);
END;
$finalizar$;

CREATE OR REPLACE FUNCTION compras.actualizar_pendiente_rectificacion_renglon(
    p_req integer,p_solicitud bigint,p_revision varchar,p_motivo varchar,p_usuario varchar)
RETURNS void LANGUAGE plpgsql AS $pendiente$
DECLARE v record;
BEGIN
    SELECT * INTO STRICT v FROM compras.revisar_solicitud_renglon(p_req,p_solicitud);
    IF v.revision IS DISTINCT FROM p_revision OR v.area IS NULL THEN RAISE EXCEPTION 'Vuelva a revisar la situacion de la propuesta.'; END IF;
    UPDATE compras.requerimiento_rectificacion_renglon
       SET seguimiento=seguimiento||jsonb_build_array(jsonb_build_object('fecha',clock_timestamp(),'usuario',p_usuario,
            'motivo',p_motivo,'area_anterior',area,'consecuencia_anterior',consecuencia,'area_actual',v.area,'consecuencia_actual',v.consecuencia)),
           area=v.area,consecuencia=v.consecuencia
     WHERE id_requerimiento=p_req AND id_solicitud=p_solicitud AND situacion='PENDIENTE'
       AND (area IS DISTINCT FROM v.area OR consecuencia IS DISTINCT FROM v.consecuencia);
END;
$pendiente$;

CREATE OR REPLACE FUNCTION compras.historial_rectificacion_renglon(p_req integer)
RETURNS SETOF compras.requerimiento_rectificacion_renglon LANGUAGE sql STABLE AS $historia$
    SELECT s.* FROM compras.requerimiento_rectificacion_renglon s WHERE s.id_requerimiento=p_req ORDER BY s.id_solicitud DESC;
$historia$;

CREATE OR REPLACE FUNCTION compras.pendientes_cambio_adjudicado(p_requerimientos integer[])
RETURNS TABLE(id_requerimiento integer,area_pendiente varchar) LANGUAGE sql STABLE AS $pendientes$
    SELECT p.id_requerimiento,string_agg(DISTINCT p.area,' / ' ORDER BY p.area)::varchar FROM (
        SELECT s.id_requerimiento,s.area_pendiente AS area FROM compras.requerimiento_cambio_adjudicado s
         WHERE s.situacion='PENDIENTE' AND s.id_requerimiento=ANY(p_requerimientos)
        UNION ALL SELECT s.id_requerimiento,s.area FROM compras.requerimiento_cambio_empresa s
         WHERE s.situacion='PENDIENTE' AND s.id_requerimiento=ANY(p_requerimientos)
        UNION ALL SELECT s.id_requerimiento,s.area FROM compras.requerimiento_rectificacion_renglon s
         WHERE s.situacion='PENDIENTE' AND s.id_requerimiento=ANY(p_requerimientos)
    ) p GROUP BY p.id_requerimiento;
$pendientes$;
COMMIT;
