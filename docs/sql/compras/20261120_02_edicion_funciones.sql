-- Funciones JDBC para la edicion de requerimientos. PostgreSQL 9.6.
-- Instalar antes del ServiceImpl. Las escrituras y los bloqueos usan la transaccion del llamador.
BEGIN;

CREATE OR REPLACE FUNCTION compras.insertar_cabecera_requerimiento(
    p_estado integer,
    p_sector integer,
    p_cuil varchar,
    p_integrante integer,
    p_cargo_ospim integer,
    p_cargo_tercerizadora integer,
    p_tercerizadora varchar,
    p_recupero boolean,
    p_surge boolean,
    p_legales boolean,
    p_observaciones varchar,
    p_usuario varchar,
    p_observacion_interna varchar
)
RETURNS SETOF integer
LANGUAGE sql VOLATILE AS $func$
    INSERT INTO compras.requerimiento (estado, id_sector, afiliado_cuil_titular, afiliado_int,
        cargo_ospim, cargo_tercerizadora, id_tercerizadora, recupero, surge, legales, observaciones,
        alta_usr, observacion_interna)
    VALUES (p_estado, p_sector, p_cuil, p_integrante, p_cargo_ospim, p_cargo_tercerizadora,
        p_tercerizadora, p_recupero, p_surge, p_legales, p_observaciones, p_usuario,
        p_observacion_interna)
    RETURNING id_requerimiento;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_cabecera_requerimiento(
    p_cargo_ospim integer,
    p_cargo_tercerizadora integer,
    p_tercerizadora varchar,
    p_recupero boolean,
    p_surge boolean,
    p_observaciones varchar,
    p_observacion_interna varchar,
    p_usuario varchar,
    p_requerimiento integer,
    p_estado integer
)
RETURNS SETOF integer
LANGUAGE sql VOLATILE AS $func$
    UPDATE compras.requerimiento
    SET cargo_ospim = p_cargo_ospim, cargo_tercerizadora = p_cargo_tercerizadora, id_tercerizadora =
        p_tercerizadora, recupero = p_recupero, surge = p_surge, observaciones = p_observaciones,
        observacion_interna = p_observacion_interna, modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
    AND estado = p_estado
    AND baja_fecha IS NULL
    RETURNING id_requerimiento;
$func$;

CREATE OR REPLACE FUNCTION compras.reasignar_cabecera_requerimiento(
    p_cargo_ospim integer,
    p_cargo_tercerizadora integer,
    p_tercerizadora varchar,
    p_recupero boolean,
    p_surge boolean,
    p_observaciones varchar,
    p_observacion_interna varchar,
    p_usuario varchar,
    p_cuil varchar,
    p_integrante integer,
    p_requerimiento integer,
    p_estado integer
)
RETURNS SETOF integer
LANGUAGE sql VOLATILE AS $func$
    UPDATE compras.requerimiento
    SET cargo_ospim = p_cargo_ospim, cargo_tercerizadora = p_cargo_tercerizadora, id_tercerizadora =
        p_tercerizadora, recupero = p_recupero, surge = p_surge, observaciones = p_observaciones,
        observacion_interna = p_observacion_interna, modi_fecha = now(), modi_usr = p_usuario,
        afiliado_cuil_titular = p_cuil, afiliado_int = p_integrante
    WHERE id_requerimiento = p_requerimiento
    AND estado = p_estado
    AND baja_fecha IS NULL
    RETURNING id_requerimiento;
$func$;

CREATE OR REPLACE FUNCTION compras.corregir_detalle_activo(
    p_tipo_item varchar,
    p_prestacion integer,
    p_tipo_prestacion integer,
    p_cantidad integer,
    p_precio_total numeric,
    p_tipo_nomenclador integer,
    p_codigo varchar,
    p_descripcion varchar,
    p_usuario varchar,
    p_detalle integer,
    p_requerimiento integer
)
RETURNS SETOF integer
LANGUAGE sql VOLATILE AS $func$
    UPDATE compras.requerimiento_detalle
    SET tipo_item = p_tipo_item, id_prestacion = p_prestacion, id_tipo_prestacion =
        p_tipo_prestacion, cantidad = p_cantidad, precio_total_estimado = p_precio_total,
        id_tipo_nomenclador = p_tipo_nomenclador, codigo_nomenclador = p_codigo,
        descripcion_nomenclador = p_descripcion, id_medicamento = NULL, troquel = NULL,
        nombre_medicamento = NULL, modi_fecha = now(), modi_usr = p_usuario
    WHERE id_detalle = p_detalle
    AND id_requerimiento = p_requerimiento
    AND baja_fecha IS NULL
    RETURNING id_detalle;
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_detalle_requerimiento(
    p_requerimiento integer,
    p_tipo_item varchar,
    p_tipo_prestacion integer,
    p_prestacion integer,
    p_tipo_nomenclador integer,
    p_codigo varchar,
    p_descripcion varchar,
    p_medicamento integer,
    p_troquel integer,
    p_nombre varchar,
    p_cantidad integer,
    p_observaciones varchar,
    p_usuario varchar
)
RETURNS SETOF integer
LANGUAGE sql VOLATILE AS $func$
    INSERT INTO compras.requerimiento_detalle (id_requerimiento, tipo_item, id_tipo_prestacion,
        id_prestacion, id_tipo_nomenclador, codigo_nomenclador, descripcion_nomenclador,
        id_medicamento, troquel, nombre_medicamento, cantidad, observaciones, alta_usr)
    VALUES (p_requerimiento, p_tipo_item, p_tipo_prestacion, p_prestacion, p_tipo_nomenclador,
        p_codigo, p_descripcion, p_medicamento, p_troquel, p_nombre, p_cantidad, p_observaciones,
        p_usuario)
    RETURNING id_detalle;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_detalle_requerimiento(
    p_requerimiento integer,
    p_tipo_item varchar,
    p_tipo_prestacion integer,
    p_prestacion integer,
    p_tipo_nomenclador integer,
    p_codigo varchar,
    p_descripcion varchar,
    p_medicamento integer,
    p_troquel integer,
    p_nombre varchar,
    p_cantidad integer,
    p_observaciones varchar,
    p_usuario varchar,
    p_detalle integer,
    p_requerimiento_anterior integer
)
RETURNS SETOF integer
LANGUAGE sql VOLATILE AS $func$
    UPDATE compras.requerimiento_detalle
    SET id_requerimiento = p_requerimiento, tipo_item = p_tipo_item, id_tipo_prestacion =
        p_tipo_prestacion, id_prestacion = p_prestacion, id_tipo_nomenclador = p_tipo_nomenclador,
        codigo_nomenclador = p_codigo, descripcion_nomenclador = p_descripcion, id_medicamento =
        p_medicamento, troquel = p_troquel, nombre_medicamento = p_nombre, cantidad = p_cantidad,
        observaciones = p_observaciones, modi_usr = p_usuario, precio_unitario_estimado = NULL,
        precio_total_estimado = NULL, id_prestador = NULL, modi_fecha = now()
    WHERE id_detalle = p_detalle
    AND id_requerimiento = p_requerimiento_anterior
    AND baja_fecha IS NULL
    RETURNING id_detalle;
$func$;

CREATE OR REPLACE FUNCTION compras.requerimiento_de_detalle_activo(
    p_detalle integer
)
RETURNS SETOF integer
LANGUAGE sql STABLE AS $func$
    SELECT id_requerimiento
    FROM compras.requerimiento_detalle
    WHERE id_detalle = p_detalle
    AND baja_fecha IS NULL;
$func$;

CREATE OR REPLACE FUNCTION compras.buscar_vinculo_rp_para_edicion(
    p_requerimiento integer
)
RETURNS SETOF integer
LANGUAGE sql STABLE AS $func$
    SELECT 1
    FROM compras.requerimiento_reclamo_prestacional
    WHERE id_requerimiento = p_requerimiento;
$func$;

CREATE OR REPLACE FUNCTION compras.buscar_orden_para_edicion(
    p_requerimiento integer
)
RETURNS SETOF integer
LANGUAGE sql STABLE AS $func$
    SELECT 1
    FROM compras.orden_compra
    WHERE id_requerimiento = p_requerimiento;
$func$;

CREATE OR REPLACE FUNCTION compras.bloquear_requerimiento_y_detalles(
    p_requerimiento integer
)
RETURNS void
LANGUAGE plpgsql VOLATILE AS $func$
BEGIN
    PERFORM compras.bloquear_requerimiento_reclamo_prestacional(p_requerimiento);
    PERFORM 1
    FROM autorizaciones.reclamos_prestacionales rp
    JOIN compras.requerimiento_reclamo_prestacional rr ON rr.id_reclamo_prestacional = rp.id
    WHERE rr.id_requerimiento = p_requerimiento
    ORDER BY rp.id
    FOR UPDATE OF rp;
    PERFORM 1
    FROM compras.requerimiento_reclamo_prestacional
    WHERE id_requerimiento = p_requerimiento
    FOR UPDATE;
    PERFORM 1
    FROM compras.requerimiento
    WHERE id_requerimiento = p_requerimiento
    FOR UPDATE;
    PERFORM 1
    FROM compras.requerimiento_detalle
    WHERE id_requerimiento = p_requerimiento
    AND baja_fecha IS NULL
    ORDER BY id_detalle
    FOR UPDATE;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_historial_reasignacion(
    p_requerimiento integer,
    p_cuil_anterior varchar,
    p_integrante_anterior integer,
    p_cuil_nuevo varchar,
    p_integrante_nuevo integer,
    p_usuario varchar
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
BEGIN
    INSERT INTO compras.requerimiento_afiliado_historial (id_requerimiento,
        afiliado_cuil_titular_anterior, afiliado_int_anterior, afiliado_cuil_titular_nuevo,
        afiliado_int_nuevo, modi_usr, modi_fecha)
    VALUES (p_requerimiento, p_cuil_anterior, p_integrante_anterior, p_cuil_nuevo,
        p_integrante_nuevo, p_usuario, now());
    RETURN FOUND::integer;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.tiene_asociaciones_afiliado(
    p_requerimiento integer
)
RETURNS boolean
LANGUAGE sql STABLE AS $func$
    SELECT EXISTS (SELECT 1 FROM compras.buscar_vinculo_rp_para_edicion(p_requerimiento))
        OR EXISTS (SELECT 1 FROM compras.buscar_orden_para_edicion(p_requerimiento));
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_concepto_automatico(
    p_requerimiento integer,
    p_tipo_item varchar,
    p_prestacion integer,
    p_tipo_nomenclador integer,
    p_codigo varchar,
    p_descripcion varchar,
    p_cantidad integer,
    p_tipo_prestacion integer,
    p_usuario varchar
)
RETURNS SETOF integer
LANGUAGE sql VOLATILE AS $func$
    INSERT INTO compras.requerimiento_detalle (id_requerimiento, tipo_item, id_prestacion,
        id_tipo_nomenclador, codigo_nomenclador, descripcion_nomenclador, cantidad,
        id_tipo_prestacion, alta_usr)
    VALUES (p_requerimiento, p_tipo_item, p_prestacion, p_tipo_nomenclador, p_codigo, p_descripcion,
        p_cantidad, p_tipo_prestacion, p_usuario)
    RETURNING id_detalle;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_total_detalle(
    p_total numeric,
    p_usuario varchar,
    p_requerimiento integer,
    p_detalle integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_detalle
    SET precio_total_estimado = p_total, modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND id_detalle = p_detalle
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_importes_detalle(
    p_unitario numeric,
    p_total numeric,
    p_prestador integer,
    p_usuario varchar,
    p_requerimiento integer,
    p_detalle integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_detalle
    SET precio_unitario_estimado = p_unitario, precio_total_estimado = p_total,
        id_prestador = p_prestador, modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND id_detalle = p_detalle
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.bloquear_prestaciones_de_comparativas(
    p_requerimiento integer
)
RETURNS SETOF integer
LANGUAGE plpgsql VOLATILE AS $func$
BEGIN
    PERFORM 1
    FROM compras.requerimiento_comparativa
    WHERE id_requerimiento = p_requerimiento
    ORDER BY id_comparativa
    FOR UPDATE;
    RETURN QUERY
        SELECT cd.id_prestacion
        FROM compras.requerimiento_comparativa_detalle cd
        JOIN compras.requerimiento_comparativa c ON c.id_comparativa = cd.id_comparativa
        WHERE c.id_requerimiento = p_requerimiento
        ORDER BY cd.id_detalle
        FOR UPDATE OF cd;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_referencia_en_comparativas(
    p_destino integer,
    p_usuario varchar,
    p_requerimiento integer,
    p_origen integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_comparativa_detalle AS cd
    SET id_prestacion = p_destino, modi_fecha = now(), modi_usr = p_usuario
    FROM compras.requerimiento_comparativa AS c
    WHERE c.id_comparativa = cd.id_comparativa
      AND c.id_requerimiento = p_requerimiento
      AND cd.id_prestacion = p_origen
      AND cd.id_prestacion IS DISTINCT FROM p_destino;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.prestador_para_correccion(
    p_prestador integer
)
RETURNS TABLE (
    id_prestador public.prestador.id_prestador%TYPE,
    cuit public.prestador.cuit%TYPE,
    baja_fecha public.prestador.baja_fecha%TYPE,
    solicitar_cotizacion public.prestador.solicitar_cotizacion%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT id_prestador, cuit, baja_fecha, solicitar_cotizacion
    FROM public.prestador
    WHERE id_prestador = p_prestador;
$func$;

CREATE OR REPLACE FUNCTION compras.rubros_prestador_para_correccion(
    p_prestador integer
)
RETURNS SETOF text
LANGUAGE sql STABLE AS $func$
    SELECT rubro::text
    FROM public.prestador_rubro
    WHERE id_prestador = p_prestador;
$func$;

CREATE OR REPLACE FUNCTION compras.quitar_adjudicacion_empresas(
    p_requerimiento integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_presupuesto
    SET empresa_adjudicada = FALSE
    WHERE id_requerimiento = p_requerimiento
      AND tipo_documento = 3
      AND empresa_adjudicada;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.marcar_cotizacion_empresa(
    p_documento integer,
    p_requerimiento integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_presupuesto
    SET empresa_adjudicada = TRUE
    WHERE id_requerimiento_presupuesto = p_documento
      AND id_requerimiento = p_requerimiento
      AND tipo_documento = 3
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.auditar_edicion_requerimiento(
    p_usuario varchar,
    p_requerimiento integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento
    SET modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_documento_requerimiento(
    p_requerimiento integer,
    p_tipo_documento integer,
    p_fecha date,
    p_receta varchar,
    p_prestador integer,
    p_cuit varchar,
    p_sucursal varchar,
    p_descripcion varchar,
    p_grupo bigint,
    p_carpeta bigint,
    p_archivo bigint,
    p_uuid varchar,
    p_nombre_original varchar,
    p_nombre_persistido varchar,
    p_titulo varchar,
    p_usuario varchar
)
RETURNS SETOF integer
LANGUAGE sql VOLATILE AS $func$
    INSERT INTO compras.requerimiento_presupuesto (id_requerimiento, tipo_documento,
        fecha_documento, numero_receta, id_prestador, empresa_cuit, empresa_sucursal,
        descripcion_empresa, dl_group_id, dl_folder_id, dl_file_entry_id, dl_file_uuid,
        nombre_original, nombre_persistido, titulo, alta_usr)
    VALUES (p_requerimiento, p_tipo_documento, p_fecha, p_receta, p_prestador, p_cuit, p_sucursal,
        p_descripcion, p_grupo, p_carpeta, p_archivo, p_uuid, p_nombre_original,
        p_nombre_persistido, p_titulo, p_usuario)
    RETURNING id_requerimiento_presupuesto;
$func$;

CREATE OR REPLACE FUNCTION compras.bloquear_estado_prestador_cotizacion(
    p_requerimiento integer,
    p_prestador integer
)
RETURNS SETOF text
LANGUAGE sql VOLATILE AS $func$
    SELECT estado_envio::text
    FROM compras.requerimiento_cotizacion_prestador
    WHERE id_requerimiento = p_requerimiento
    AND id_prestador = p_prestador
    FOR UPDATE;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_estado_prestador_cotizacion(
    p_estado_nuevo varchar,
    p_usuario varchar,
    p_requerimiento integer,
    p_prestador integer,
    p_estado_anterior varchar
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_cotizacion_prestador
    SET estado_envio = p_estado_nuevo, modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND id_prestador = p_prestador
      AND estado_envio = p_estado_anterior;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.reactivar_documento_requerimiento(
    p_requerimiento integer,
    p_documento integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_presupuesto
    SET baja_fecha = NULL, baja_usr = NULL
    WHERE id_requerimiento = p_requerimiento
      AND id_requerimiento_presupuesto = p_documento
      AND baja_fecha IS NOT NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.bajar_documento_requerimiento(
    p_usuario varchar,
    p_requerimiento integer,
    p_documento integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_presupuesto
    SET baja_fecha = now(), baja_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND id_requerimiento_presupuesto = p_documento
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.bajar_documento_y_adjudicacion(
    p_usuario varchar,
    p_requerimiento integer,
    p_documento integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_presupuesto
    SET baja_fecha = now(), baja_usr = p_usuario, empresa_adjudicada = FALSE
    WHERE id_requerimiento = p_requerimiento
      AND id_requerimiento_presupuesto = p_documento
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.bloquear_clave_receta(
    p_fecha date,
    p_receta varchar,
    p_requerimiento integer
)
RETURNS SETOF boolean
LANGUAGE plpgsql VOLATILE AS $func$
BEGIN
    PERFORM pg_advisory_xact_lock(hashtext('compras.orden_medica.receta'),
        hashtext(r.afiliado_cuil_titular || chr(31) || r.afiliado_int::varchar || chr(31)
            || to_char(p_fecha, 'YYYY-MM-DD') || chr(31) || p_receta))
    FROM compras.requerimiento r WHERE r.id_requerimiento = p_requerimiento;
    IF FOUND THEN
        RETURN NEXT true;
    END IF;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.buscar_receta_duplicada(
    p_requerimiento integer,
    p_tipo_documento integer,
    p_receta varchar,
    p_fecha date,
    p_estado_excluido integer
)
RETURNS SETOF integer
LANGUAGE sql STABLE AS $func$
    SELECT rp.id_requerimiento
    FROM compras.requerimiento_presupuesto rp
    JOIN compras.requerimiento r ON r.id_requerimiento = rp.id_requerimiento
    JOIN compras.requerimiento origen ON origen.id_requerimiento = p_requerimiento
    WHERE rp.tipo_documento = p_tipo_documento
    AND rp.baja_fecha IS NULL
    AND rp.numero_receta = p_receta
    AND rp.fecha_documento = p_fecha
    AND r.estado <> p_estado_excluido
    AND r.afiliado_cuil_titular = origen.afiliado_cuil_titular
    AND r.afiliado_int = origen.afiliado_int
    ORDER BY rp.id_requerimiento, rp.id_requerimiento_presupuesto
    LIMIT 1;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_empresa_documento(
    p_nombre varchar,
    p_cuit varchar,
    p_sucursal varchar,
    p_requerimiento integer,
    p_documento integer,
    p_tipo_documento integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_presupuesto
    SET descripcion_empresa = p_nombre, empresa_cuit = p_cuit, empresa_sucursal = p_sucursal
    WHERE id_requerimiento = p_requerimiento
      AND id_requerimiento_presupuesto = p_documento
      AND tipo_documento = p_tipo_documento
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.usuario_conexion_compras()
RETURNS varchar
LANGUAGE sql STABLE AS $func$
    SELECT current_user::character varying;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_observacion_interna(
    p_observacion varchar,
    p_usuario varchar,
    p_requerimiento integer,
    p_estado integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento
    SET observacion_interna = p_observacion, modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND estado = p_estado;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_estado_vigente(
    p_nuevo integer,
    p_usuario varchar,
    p_requerimiento integer,
    p_anterior integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento
    SET estado = p_nuevo, modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND estado = p_anterior
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.anular_estado_vigente(
    p_nuevo integer,
    p_usuario varchar,
    p_motivo varchar,
    p_requerimiento integer,
    p_anterior integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento
    SET estado = p_nuevo, modi_fecha = now(), modi_usr = p_usuario, motivo_baja = p_motivo,
        baja_fecha = now(), baja_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND estado = p_anterior
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_surge_vigente(
    p_surge boolean,
    p_usuario varchar,
    p_requerimiento integer,
    p_estado integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento
    SET surge = p_surge, modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND estado = p_estado
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.bajar_detalle_activo(
    p_usuario varchar,
    p_requerimiento integer,
    p_detalle integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_detalle
    SET baja_fecha = now(), baja_usr = p_usuario, modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND id_detalle = p_detalle
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.bloquear_sector_para_edicion(
    p_sector integer
)
RETURNS TABLE (
    descripcion compras.sector_requerimiento.descripcion%TYPE,
    requiere_afiliado compras.sector_requerimiento.requiere_afiliado%TYPE,
    activo compras.sector_requerimiento.activo%TYPE,
    baja_fecha compras.sector_requerimiento.baja_fecha%TYPE
)
LANGUAGE sql VOLATILE AS $func$
    SELECT descripcion, requiere_afiliado, activo, baja_fecha
    FROM compras.sector_requerimiento
    WHERE id_sector = p_sector
    FOR SHARE;
$func$;

CREATE OR REPLACE FUNCTION compras.relaciones_rp_para_edicion(
    p_requerimiento integer
)
RETURNS TABLE (
    estado compras.requerimiento_reclamo_prestacional.estado%TYPE,
    id_reclamo_prestacional compras.requerimiento_reclamo_prestacional.id_reclamo_prestacional%TYPE,
    vinculo_baja compras.requerimiento_reclamo_prestacional.baja_fecha%TYPE,
    rp_id autorizaciones.reclamos_prestacionales.id%TYPE,
    rp_baja autorizaciones.reclamos_prestacionales.baja_fecha%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT rr.estado, rr.id_reclamo_prestacional, rr.baja_fecha AS vinculo_baja,
        rp.id AS rp_id, rp.baja_fecha AS rp_baja
    FROM compras.requerimiento_reclamo_prestacional rr
    LEFT JOIN autorizaciones.reclamos_prestacionales rp ON rp.id = rr.id_reclamo_prestacional
    WHERE rr.id_requerimiento = p_requerimiento;
$func$;

CREATE OR REPLACE FUNCTION compras.bloquear_documentos_autorizacion(
    p_requerimiento integer
)
RETURNS void
LANGUAGE plpgsql VOLATILE AS $func$
BEGIN
    PERFORM 1
    FROM autorizaciones.reclamos_prestacionales_prestaciones rpp
    JOIN compras.requerimiento_reclamo_prestacional rr ON rr.id_reclamo_prestacional =
        rpp.id_reclamo_prestacional
    WHERE rr.id_requerimiento = p_requerimiento
    ORDER BY rpp::TEXT
    FOR UPDATE OF rpp;
    PERFORM 1
    FROM autorizaciones.reclamos_prestacionales_estados rpe
    JOIN compras.requerimiento_reclamo_prestacional rr ON rr.id_reclamo_prestacional =
        rpe.id_reclamo_prestacional
    WHERE rr.id_requerimiento = p_requerimiento
    ORDER BY rpe::TEXT
    FOR UPDATE OF rpe;
    PERFORM 1
    FROM compras.requerimiento_cotizacion_prestador
    WHERE id_requerimiento = p_requerimiento
    ORDER BY id_prestador
    FOR UPDATE;
    PERFORM 1
    FROM compras.requerimiento_pedido_cotizacion
    WHERE id_requerimiento = p_requerimiento
    ORDER BY id_prestador, intento
    FOR UPDATE;
    PERFORM 1
    FROM compras.requerimiento_presupuesto
    WHERE id_requerimiento = p_requerimiento
    ORDER BY id_requerimiento_presupuesto
    FOR UPDATE;
    PERFORM 1
    FROM compras.requerimiento_comparativa
    WHERE id_requerimiento = p_requerimiento
    ORDER BY id_comparativa
    FOR UPDATE;
    PERFORM 1
    FROM compras.requerimiento_comparativa_detalle cd
    JOIN compras.requerimiento_comparativa c ON c.id_comparativa = cd.id_comparativa
    WHERE c.id_requerimiento = p_requerimiento
    ORDER BY cd.id_detalle
    FOR UPDATE OF cd;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_reserva_correo_autorizacion(
    p_requerimiento integer,
    p_token varchar,
    p_usuario varchar
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
BEGIN
    INSERT INTO compras.requerimiento_autorizacion_notificacion (id_requerimiento, token,
        estado_envio, alta_fecha, alta_usr)
    VALUES (p_requerimiento, p_token, 'ENVIANDO', clock_timestamp(), p_usuario)
    ON CONFLICT (id_requerimiento) DO NOTHING;
    RETURN FOUND::integer;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.bloquear_reserva_correo_autorizacion(
    p_requerimiento integer
)
RETURNS TABLE (
    estado_envio compras.requerimiento_autorizacion_notificacion.estado_envio%TYPE,
    token compras.requerimiento_autorizacion_notificacion.token%TYPE,
    resultado_smtp compras.requerimiento_autorizacion_notificacion.resultado_smtp%TYPE
)
LANGUAGE sql VOLATILE AS $func$
    SELECT estado_envio, token, resultado_smtp
    FROM compras.requerimiento_autorizacion_notificacion
    WHERE id_requerimiento = p_requerimiento
    FOR UPDATE;
$func$;

CREATE OR REPLACE FUNCTION compras.finalizar_reserva_correo_autorizacion(
    p_estado varchar,
    p_resultado varchar,
    p_requerimiento integer,
    p_token varchar
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_autorizacion_notificacion
    SET estado_envio = p_estado, resultado_smtp = p_resultado,
        fecha_resultado = clock_timestamp()
    WHERE id_requerimiento = p_requerimiento
      AND token = p_token
      AND estado_envio = 'ENVIANDO';
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

COMMIT;
