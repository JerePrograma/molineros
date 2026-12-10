-- Ofertas versionadas. Registrar una propuesta no modifica la adjudicacion ni sus movimientos.
BEGIN;

CREATE TABLE IF NOT EXISTS compras.requerimiento_oferta_version (
    id_version bigserial PRIMARY KEY,
    id_requerimiento integer NOT NULL REFERENCES compras.requerimiento(id_requerimiento),
    id_prestador integer NOT NULL,
    id_comparativa integer,
    id_presupuesto integer,
    cabecera jsonb NOT NULL,
    detalles jsonb NOT NULL,
    documento jsonb,
    vigente boolean NOT NULL DEFAULT true,
    aplicada boolean NOT NULL DEFAULT false,
    renglones_adjudicados jsonb,
    usuario varchar(100) NOT NULL CHECK (btrim(usuario) <> ''),
    fecha timestamp NOT NULL DEFAULT clock_timestamp()
);
CREATE UNIQUE INDEX IF NOT EXISTS requerimiento_oferta_vigente
    ON compras.requerimiento_oferta_version(id_requerimiento,id_prestador) WHERE vigente;
CREATE UNIQUE INDEX IF NOT EXISTS requerimiento_oferta_aplicada
    ON compras.requerimiento_oferta_version(id_requerimiento) WHERE aplicada;

CREATE OR REPLACE FUNCTION compras.registrar_version_oferta(p_req integer,p_prestador integer,p_usuario varchar)
RETURNS bigint LANGUAGE plpgsql AS $version$
DECLARE
    req compras.requerimiento%ROWTYPE;
    anterior compras.requerimiento_oferta_version%ROWTYPE;
    cab jsonb;
    filas jsonb;
    doc jsonb;
    identidad bigint;
    es_adjudicado boolean;
BEGIN
    SELECT * INTO STRICT req FROM compras.requerimiento WHERE id_requerimiento=p_req FOR UPDATE;
    IF req.baja_fecha IS NOT NULL OR req.estado NOT IN (1,2,3,4,5,6,7)
       OR coalesce(p_prestador,0)<=0 OR nullif(btrim(p_usuario),'') IS NULL OR length(p_usuario)>100 THEN
        RAISE EXCEPTION 'El expediente no admite registrar la oferta.';
    END IF;
    IF (SELECT count(*) FROM compras.requerimiento_presupuesto
         WHERE id_requerimiento=p_req AND id_prestador=p_prestador AND tipo_documento=1 AND baja_fecha IS NULL)>1 THEN
        RAISE EXCEPTION 'Hay varios presupuestos vigentes del prestador. Revise los originales.';
    END IF;
    SELECT to_jsonb(c)-'modi_fecha'-'modi_usr' INTO cab FROM compras.requerimiento_comparativa c
     WHERE c.id_requerimiento=p_req AND c.id_prestador=p_prestador;
    SELECT to_jsonb(d) INTO doc FROM compras.requerimiento_presupuesto d
     WHERE d.id_requerimiento=p_req AND d.id_prestador=p_prestador AND d.tipo_documento=1 AND d.baja_fecha IS NULL;
    es_adjudicado:=NOT EXISTS (SELECT 1 FROM compras.requerimiento_oferta_version WHERE id_requerimiento=p_req AND aplicada)
        AND (req.estado IN (3,4,5,6,7) OR EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional
                                               WHERE id_requerimiento=p_req AND baja_fecha IS NULL))
        AND EXISTS (SELECT 1 FROM compras.requerimiento_detalle WHERE id_requerimiento=p_req AND baja_fecha IS NULL AND id_prestador=p_prestador)
        AND NOT EXISTS (SELECT 1 FROM compras.requerimiento_detalle WHERE id_requerimiento=p_req AND baja_fecha IS NULL
                         AND id_prestador IS DISTINCT FROM p_prestador);
    IF cab IS NULL AND doc IS NULL AND NOT es_adjudicado THEN RETURN 0; END IF;
    SELECT coalesce(jsonb_agg((to_jsonb(d)-'modi_fecha'-'modi_usr')||jsonb_build_object(
            'codigo',etiqueta.codigo,'descripcion',etiqueta.descripcion) ORDER BY d.id_detalle),'[]'::jsonb)
      INTO filas FROM compras.requerimiento_comparativa_detalle d
      JOIN compras.requerimiento_comparativa c USING(id_comparativa)
      LEFT JOIN LATERAL (
          SELECT coalesce(to_jsonb(r)->>'codigo_nomenclador',to_jsonb(r)->>'troquel') AS codigo,
                 coalesce(to_jsonb(r)->>'descripcion_nomenclador',to_jsonb(r)->>'nombre_medicamento',to_jsonb(r)->>'observaciones') AS descripcion
          FROM compras.requerimiento_detalle r WHERE r.id_requerimiento=p_req AND r.id_prestacion=d.id_prestacion
          ORDER BY r.baja_fecha NULLS FIRST,r.id_detalle DESC LIMIT 1
      ) etiqueta ON true
      WHERE c.id_requerimiento=p_req AND c.id_prestador=p_prestador;
    cab:=coalesce(cab,'{}'::jsonb);
    SELECT * INTO anterior FROM compras.requerimiento_oferta_version
     WHERE id_requerimiento=p_req AND id_prestador=p_prestador AND vigente FOR UPDATE;
    IF FOUND AND anterior.cabecera=cab AND anterior.detalles=filas AND anterior.documento IS NOT DISTINCT FROM doc THEN
        IF es_adjudicado THEN
            UPDATE compras.requerimiento_oferta_version SET aplicada=true,
                   renglones_adjudicados=(SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle)
                                           FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req
                                             AND (d.baja_fecha IS NULL OR d.baja_por_adjudicacion IS TRUE))
             WHERE id_version=anterior.id_version;
        END IF;
        RETURN anterior.id_version;
    END IF;
    UPDATE compras.requerimiento_oferta_version SET vigente=false
     WHERE id_requerimiento=p_req AND id_prestador=p_prestador AND vigente;
    INSERT INTO compras.requerimiento_oferta_version
        (id_requerimiento,id_prestador,id_comparativa,id_presupuesto,cabecera,detalles,documento,aplicada,renglones_adjudicados,usuario)
    VALUES(p_req,p_prestador,(cab->>'id_comparativa')::integer,(doc->>'id_requerimiento_presupuesto')::integer,
           cab,filas,doc,es_adjudicado,CASE WHEN es_adjudicado THEN
               (SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle) FROM compras.requerimiento_detalle d
                 WHERE d.id_requerimiento=p_req AND (d.baja_fecha IS NULL OR d.baja_por_adjudicacion IS TRUE)) END,btrim(p_usuario))
    RETURNING id_version INTO identidad;
    RETURN identidad;
END;
$version$;

CREATE OR REPLACE FUNCTION compras.tiene_oferta_pendiente_adjudicacion(p_req integer)
RETURNS boolean LANGUAGE sql STABLE AS $pendiente$
    SELECT EXISTS (SELECT 1 FROM compras.requerimiento_oferta_version a
                    JOIN compras.requerimiento_oferta_version v USING(id_requerimiento,id_prestador)
                   WHERE a.id_requerimiento=p_req AND a.aplicada AND v.vigente AND a.id_version<>v.id_version);
$pendiente$;

CREATE OR REPLACE FUNCTION compras.marcar_oferta_adjudicada(p_req integer,p_prestador integer,p_usuario varchar)
RETURNS bigint LANGUAGE plpgsql AS $adjudicada$
DECLARE version bigint;
BEGIN
    version:=compras.registrar_version_oferta(p_req,p_prestador,p_usuario);
    IF version<=0 THEN RAISE EXCEPTION 'Falta identificar la version de la oferta adjudicada.'; END IF;
    UPDATE compras.requerimiento_oferta_version SET aplicada=false WHERE id_requerimiento=p_req AND aplicada;
    UPDATE compras.requerimiento_oferta_version SET aplicada=true,
           renglones_adjudicados=(SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle)
                                   FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req
                                     AND (d.baja_fecha IS NULL OR d.baja_por_adjudicacion IS TRUE))
     WHERE id_version=version;
    RETURN version;
END;
$adjudicada$;

-- Las salidas de la adjudicacion usan la version aplicada aunque exista una propuesta mas nueva.
CREATE OR REPLACE FUNCTION compras.oferta_aplicada(p_req integer,p_prestador integer)
RETURNS jsonb LANGUAGE sql STABLE AS $aplicada$
    SELECT to_jsonb(v)||jsonb_build_object('documento_actual',to_jsonb(p))
    FROM compras.requerimiento_oferta_version v JOIN compras.requerimiento r USING(id_requerimiento)
    LEFT JOIN compras.requerimiento_presupuesto p ON p.id_requerimiento_presupuesto=v.id_presupuesto AND p.id_requerimiento=p_req
    WHERE v.id_requerimiento=p_req AND v.id_prestador=p_prestador AND v.aplicada
      AND (r.estado>=3 OR EXISTS(SELECT 1 FROM compras.requerimiento_reclamo_prestacional rp
                               WHERE rp.id_requerimiento=p_req AND rp.estado='VINCULADO' AND rp.baja_fecha IS NULL));
$aplicada$;

CREATE OR REPLACE FUNCTION compras.condiciones_rectificacion_oferta(p_req integer,p_nuevo integer)
RETURNS jsonb LANGUAGE sql STABLE AS $condiciones$
    SELECT jsonb_build_object('condiciones_anterior',coalesce(
        (SELECT v.cabecera FROM compras.requerimiento_oferta_version v WHERE v.id_requerimiento=p_req AND v.aplicada),
        (SELECT to_jsonb(c) FROM compras.requerimiento_comparativa c WHERE c.id_requerimiento=p_req AND c.id_prestador=
            (SELECT min(d.id_prestador) FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req AND d.baja_fecha IS NULL))),
        'condiciones_nueva',(SELECT to_jsonb(c) FROM compras.requerimiento_comparativa c WHERE c.id_requerimiento=p_req AND c.id_prestador=p_nuevo));
$condiciones$;

-- Rectificar tambien admite otra version del presupuesto del mismo prestador.
DO $restriccion$
DECLARE restriccion record;
BEGIN
    FOR restriccion IN SELECT conname FROM pg_constraint
        WHERE conrelid='compras.requerimiento_cambio_adjudicado'::regclass AND contype='c'
          AND pg_get_constraintdef(oid) LIKE '%id_anterior%' AND pg_get_constraintdef(oid) LIKE '%id_nuevo%'
    LOOP
        EXECUTE format('ALTER TABLE compras.requerimiento_cambio_adjudicado DROP CONSTRAINT %I',restriccion.conname);
    END LOOP;
    ALTER TABLE compras.requerimiento_cambio_adjudicado ADD CONSTRAINT cambio_adjudicado_proveedores_validos
        CHECK(id_anterior>0 AND id_nuevo>0 AND id_presupuesto>0);
END;
$restriccion$;

CREATE OR REPLACE FUNCTION compras.huella_oferta(p_req integer,p_prestador integer)
RETURNS varchar LANGUAGE sql STABLE AS $huella$
    SELECT md5(jsonb_build_array(to_jsonb(r),
        (SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle) FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req),
        (SELECT to_jsonb(c) FROM compras.requerimiento_comparativa c WHERE c.id_requerimiento=p_req AND c.id_prestador=p_prestador),
        (SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle) FROM compras.requerimiento_comparativa_detalle d
          JOIN compras.requerimiento_comparativa c USING(id_comparativa) WHERE c.id_requerimiento=p_req AND c.id_prestador=p_prestador),
        (SELECT jsonb_agg(to_jsonb(p) ORDER BY p.id_requerimiento_presupuesto) FROM compras.requerimiento_presupuesto p
          WHERE p.id_requerimiento=p_req AND p.id_prestador=p_prestador AND p.tipo_documento=1 AND p.baja_fecha IS NULL))::text)::varchar
      FROM compras.requerimiento r WHERE r.id_requerimiento=p_req;
$huella$;

-- La solicitud pendiente se actualiza y conserva sus antecedentes sin invocar SMTP.
CREATE TABLE IF NOT EXISTS compras.requerimiento_autorizacion_rectificacion (
    id_version bigserial PRIMARY KEY,
    id_requerimiento integer NOT NULL REFERENCES compras.requerimiento(id_requerimiento),
    origen varchar(30) NOT NULL CHECK(origen IN ('ADJUDICACION','EMPRESA','VINCULO_RP','RENGLONES')),
    id_operacion bigint NOT NULL,
    solicitud_anterior jsonb,
    solicitud_actual jsonb NOT NULL,
    usuario varchar(100) NOT NULL CHECK(btrim(usuario)<>''),
    fecha timestamp NOT NULL DEFAULT clock_timestamp(),
    UNIQUE(id_requerimiento,origen,id_operacion)
);

CREATE OR REPLACE FUNCTION compras.revision_solicitud_autorizacion(p_req integer)
RETURNS bigint LANGUAGE sql STABLE AS $revision$
    SELECT coalesce(max(id_version),0) FROM compras.requerimiento_autorizacion_rectificacion WHERE id_requerimiento=p_req;
$revision$;

CREATE OR REPLACE FUNCTION compras.actualizar_solicitud_autorizacion(p_req integer,p_origen varchar,p_operacion bigint,p_usuario varchar)
RETURNS bigint LANGUAGE plpgsql AS $solicitud$
DECLARE req compras.requerimiento%ROWTYPE; anterior jsonb; version bigint;
BEGIN
    SELECT * INTO STRICT req FROM compras.requerimiento WHERE id_requerimiento=p_req FOR UPDATE;
    IF req.estado<>6 THEN RETURN 0; END IF;
    IF nullif(btrim(p_usuario),'') IS NULL OR length(p_usuario)>100 OR p_operacion<=0 THEN
        RAISE EXCEPTION 'Falta identificar la rectificacion de la solicitud pendiente.';
    END IF;
    IF p_origen='ADJUDICACION' THEN
        SELECT to_jsonb(s) INTO STRICT anterior FROM compras.requerimiento_cambio_adjudicado s
         WHERE s.id_requerimiento=p_req AND s.id_solicitud=p_operacion AND s.situacion='APLICADA';
    ELSIF p_origen='EMPRESA' THEN
        SELECT to_jsonb(s) INTO STRICT anterior FROM compras.requerimiento_cambio_empresa s
         WHERE s.id_requerimiento=p_req AND s.id_solicitud=p_operacion AND s.situacion='APLICADA';
    ELSIF p_origen='VINCULO_RP' THEN
        SELECT to_jsonb(s) INTO STRICT anterior FROM compras.requerimiento_correccion_vinculo_rp s
         WHERE s.id_requerimiento=p_req AND s.id_correccion=p_operacion;
    ELSIF p_origen='RENGLONES' THEN
        SELECT to_jsonb(s) INTO STRICT anterior FROM compras.requerimiento_rectificacion_renglon s
         WHERE s.id_requerimiento=p_req AND s.id_solicitud=p_operacion AND s.situacion='APLICADA';
    ELSE RAISE EXCEPTION 'El origen de la actualizacion no es valido.';
    END IF;
    INSERT INTO compras.requerimiento_autorizacion_rectificacion
        (id_requerimiento,origen,id_operacion,solicitud_anterior,solicitud_actual,usuario)
    VALUES(p_req,p_origen,p_operacion,anterior,
        jsonb_build_object('requerimiento',to_jsonb(req),'detalle',
            (SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle) FROM compras.requerimiento_detalle d
              WHERE d.id_requerimiento=p_req AND d.baja_fecha IS NULL),
            'rp',(SELECT to_jsonb(v) FROM compras.requerimiento_reclamo_prestacional v WHERE v.id_requerimiento=p_req),
            'notificacion',(SELECT to_jsonb(n) FROM compras.requerimiento_autorizacion_notificacion n WHERE n.id_requerimiento=p_req)),
        btrim(p_usuario))
    ON CONFLICT(id_requerimiento,origen,id_operacion) DO NOTHING RETURNING id_version INTO version;
    RETURN coalesce(version,compras.revision_solicitud_autorizacion(p_req));
END;
$solicitud$;

CREATE OR REPLACE FUNCTION compras.historial_ofertas(p_req integer,p_grupo bigint)
RETURNS TABLE(id_version bigint,id_prestador integer,prestador varchar,fecha text,usuario varchar,vigencia varchar,
    id_presupuesto integer,retirado boolean,archivo varchar,subtotal numeric,iva numeric,iibb numeric,detalles jsonb)
LANGUAGE sql STABLE AS $historial$
    SELECT v.id_version,v.id_prestador,pr.descripcion,to_char(v.fecha,'DD/MM/YYYY HH24:MI:SS'),v.usuario,
        (CASE WHEN v.aplicada AND v.vigente THEN 'Vigente y adjudicada' WHEN v.aplicada THEN 'Adjudicada'
              WHEN v.vigente THEN 'Propuesta vigente' ELSE 'Anterior' END)::varchar,
        v.id_presupuesto,p.baja_fecha IS NOT NULL,p.nombre_original,
        (SELECT sum((f->>'cantidad')::numeric*(f->>'importe_unitario')::numeric) FROM jsonb_array_elements(v.detalles) f),
        (v.cabecera->>'iva')::numeric,(v.cabecera->>'iibb')::numeric,v.detalles
    FROM compras.requerimiento_oferta_version v JOIN public.prestador pr USING(id_prestador)
    LEFT JOIN compras.requerimiento_presupuesto p ON p.id_requerimiento_presupuesto=v.id_presupuesto AND p.id_requerimiento=p_req
    WHERE v.id_requerimiento=p_req AND (p.id_requerimiento_presupuesto IS NULL OR p.dl_group_id=p_grupo)
      AND (SELECT count(*) FROM compras.requerimiento_oferta_version h
            WHERE h.id_requerimiento=p_req AND h.id_prestador=v.id_prestador)>1
    ORDER BY v.id_prestador,v.id_version DESC;
$historial$;

COMMIT;
