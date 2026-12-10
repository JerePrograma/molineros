BEGIN;

CREATE TABLE IF NOT EXISTS compras.requerimiento_cambio_adjudicado (
    id_solicitud serial PRIMARY KEY,
    id_requerimiento integer NOT NULL REFERENCES compras.requerimiento(id_requerimiento),
    id_anterior integer NOT NULL,
    id_nuevo integer NOT NULL,
    id_presupuesto integer NOT NULL,
    proveedor_anterior varchar NOT NULL,
    proveedor_nuevo varchar NOT NULL,
    total_anterior numeric,
    total_nuevo numeric NOT NULL,
    revision varchar(64) NOT NULL,
    revision_comercial varchar(64) NOT NULL,
    situacion varchar NOT NULL CHECK (situacion IN ('PENDIENTE','APLICADA','REEMPLAZADA')),
    motivo varchar(500) NOT NULL CHECK (btrim(motivo) <> ''),
    usuario varchar NOT NULL CHECK (btrim(usuario) <> ''),
    fecha timestamp NOT NULL DEFAULT clock_timestamp(),
    impacto_inicial jsonb NOT NULL,
    area_pendiente varchar,
    consecuencia varchar NOT NULL,
    id_orden_nueva integer,
    revision_resolucion varchar(64),
    motivo_resolucion varchar(500),
    usuario_resolucion varchar,
    fecha_resolucion timestamp,
    impacto_resolucion jsonb,
    seguimiento jsonb NOT NULL DEFAULT '[]'::jsonb,
    UNIQUE (id_requerimiento, revision),
    CHECK (id_anterior > 0 AND id_nuevo > 0 AND id_anterior <> id_nuevo AND id_presupuesto > 0)
);

CREATE UNIQUE INDEX IF NOT EXISTS requerimiento_cambio_adjudicado_pendiente
    ON compras.requerimiento_cambio_adjudicado(id_requerimiento) WHERE situacion = 'PENDIENTE';

CREATE TABLE IF NOT EXISTS compras.requerimiento_cambio_adjudicado_detalle (
    id_solicitud integer NOT NULL REFERENCES compras.requerimiento_cambio_adjudicado(id_solicitud),
    id_detalle integer NOT NULL,
    id_prestacion integer,
    descripcion varchar NOT NULL,
    cantidad_anterior integer,
    unitario_anterior numeric,
    total_anterior numeric,
    cantidad_nueva integer NOT NULL,
    unitario_nuevo numeric NOT NULL,
    total_nuevo numeric NOT NULL,
    PRIMARY KEY(id_solicitud,id_detalle)
);

CREATE OR REPLACE FUNCTION compras.registrar_solicitud_cambio_adjudicado(
    p_req integer, p_anterior integer, p_nuevo integer, p_presupuesto integer,
    p_nombre_anterior varchar, p_nombre_nuevo varchar, p_total_anterior numeric, p_total_nuevo numeric,
    p_revision varchar, p_comercial varchar, p_motivo varchar, p_usuario varchar,
    p_area varchar, p_consecuencia varchar, p_pendiente integer)
RETURNS integer LANGUAGE plpgsql AS $$
DECLARE
    v_previa compras.requerimiento_cambio_adjudicado;
    v_id integer;
    v_impacto jsonb;
BEGIN
    PERFORM 1 FROM compras.requerimiento WHERE id_requerimiento = p_req FOR UPDATE;
    IF NOT FOUND OR nullif(btrim(p_motivo),'') IS NULL OR nullif(btrim(p_usuario),'') IS NULL
            OR length(p_motivo) > 500 OR p_revision !~ '^[0-9a-f]{64}$' OR p_comercial !~ '^[0-9a-f]{64}$' THEN
        RAISE EXCEPTION 'Datos incompletos para registrar la rectificación del adjudicado.';
    END IF;
    SELECT * INTO v_previa FROM compras.requerimiento_cambio_adjudicado
     WHERE id_requerimiento = p_req AND situacion = 'PENDIENTE' FOR UPDATE;
    IF coalesce(v_previa.id_solicitud,0) <> coalesce(p_pendiente,0) THEN
        RAISE EXCEPTION 'Cambió la rectificación pendiente. Vuelva a consultar el expediente.';
    END IF;
    SELECT to_jsonb(i) INTO STRICT v_impacto FROM compras.impacto_cambio_adjudicado(p_req) i;
    v_impacto:=v_impacto||compras.condiciones_rectificacion_oferta(p_req,p_nuevo);
    IF v_previa.id_solicitud IS NOT NULL THEN
        IF v_previa.id_nuevo = p_nuevo AND v_previa.revision_comercial = p_comercial THEN
            IF v_previa.area_pendiente IS DISTINCT FROM nullif(btrim(p_area),'') AND nullif(btrim(p_area),'') IS NOT NULL THEN
                UPDATE compras.requerimiento_cambio_adjudicado
                   SET seguimiento = seguimiento || jsonb_build_array(jsonb_build_object(
                           'fecha',clock_timestamp(),'usuario',p_usuario,'motivo',btrim(p_motivo),
                           'area_anterior',v_previa.area_pendiente,'consecuencia_anterior',v_previa.consecuencia,
                           'area_nueva',p_area,'consecuencia_nueva',p_consecuencia,'impacto',v_impacto)),
                       area_pendiente = p_area, consecuencia = p_consecuencia
                 WHERE id_solicitud = v_previa.id_solicitud;
            END IF;
            RETURN v_previa.id_solicitud;
        END IF;
        UPDATE compras.requerimiento_cambio_adjudicado
           SET situacion = 'REEMPLAZADA', fecha_resolucion = clock_timestamp(), usuario_resolucion = p_usuario,
               motivo_resolucion = p_motivo, impacto_resolucion = v_impacto
         WHERE id_solicitud = v_previa.id_solicitud;
    END IF;
    INSERT INTO compras.requerimiento_cambio_adjudicado
        (id_requerimiento,id_anterior,id_nuevo,id_presupuesto,proveedor_anterior,proveedor_nuevo,
         total_anterior,total_nuevo,revision,revision_comercial,situacion,motivo,usuario,
         impacto_inicial,area_pendiente,consecuencia)
    VALUES (p_req,p_anterior,p_nuevo,p_presupuesto,p_nombre_anterior,p_nombre_nuevo,
            p_total_anterior,p_total_nuevo,p_revision,p_comercial,'PENDIENTE',btrim(p_motivo),p_usuario,
            v_impacto,nullif(btrim(p_area),''),p_consecuencia)
    RETURNING id_solicitud INTO v_id;
    RETURN v_id;
END;
$$;

CREATE OR REPLACE FUNCTION compras.finalizar_solicitud_cambio_adjudicado(
    p_req integer,p_id integer,p_revision varchar,p_usuario varchar,p_motivo varchar,p_oc integer)
RETURNS boolean LANGUAGE plpgsql AS $$
DECLARE
    v_rp integer;
BEGIN
    UPDATE compras.requerimiento_cambio_adjudicado s
       SET situacion = 'APLICADA', revision_resolucion = p_revision, usuario_resolucion = p_usuario,
           fecha_resolucion = clock_timestamp(), motivo_resolucion = btrim(p_motivo),
           id_orden_nueva = nullif(p_oc,0),
           impacto_resolucion = (SELECT to_jsonb(i) FROM compras.impacto_cambio_adjudicado(p_req) i)
     WHERE s.id_solicitud = p_id AND s.id_requerimiento = p_req AND s.situacion = 'PENDIENTE'
    RETURNING (impacto_resolucion->>'id_reclamo_prestacional')::integer INTO v_rp;
    IF NOT FOUND THEN RETURN false; END IF;
    PERFORM compras.retirar_preparacion_por_cambio_adjudicado(p_req,coalesce(v_rp,0),p_usuario,p_motivo);
    RETURN true;
END;
$$;

CREATE OR REPLACE FUNCTION compras.pendientes_cambio_adjudicado(p_requerimientos integer[])
RETURNS TABLE (id_requerimiento integer, area_pendiente varchar) LANGUAGE sql STABLE AS $$
    SELECT s.id_requerimiento, s.area_pendiente FROM compras.requerimiento_cambio_adjudicado s
     WHERE s.situacion = 'PENDIENTE' AND s.id_requerimiento = ANY(p_requerimientos);
$$;

-- Desde la apertura de la primera solicitud, la comparativa archivada del RP conserva sus bytes.
CREATE OR REPLACE FUNCTION compras.tiene_rectificacion_adjudicado(p_requerimiento integer)
RETURNS boolean LANGUAGE sql STABLE AS $func$
    SELECT EXISTS (SELECT 1 FROM compras.requerimiento_cambio_adjudicado
                    WHERE id_requerimiento = p_requerimiento);
$func$;

COMMIT;
