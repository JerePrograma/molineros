-- Funciones JDBC de vinculos RP y notificaciones. PostgreSQL 9.6.
-- Aplicar despues de 20261119_reapertura_rp.sql y antes del Java que las invoca.
BEGIN;

CREATE OR REPLACE FUNCTION compras.rp_vinculo_requerimiento(p_requerimiento integer)
RETURNS SETOF compras.requerimiento_reclamo_prestacional LANGUAGE sql STABLE AS $$
    SELECT v.* FROM compras.requerimiento_reclamo_prestacional v
    WHERE v.id_requerimiento = p_requerimiento;
$$;

CREATE OR REPLACE FUNCTION compras.rp_vinculos_requerimientos(
    p_estado varchar, p_ids integer[], p_vinculado varchar, p_baja varchar)
RETURNS SETOF compras.requerimiento_reclamo_prestacional LANGUAGE sql STABLE AS $$
    SELECT v.* FROM compras.requerimiento_reclamo_prestacional v
    WHERE v.id_reclamo_prestacional IS NOT NULL AND v.id_requerimiento = ANY(p_ids)
      AND (v.estado = COALESCE(p_estado, p_vinculado)
           OR (p_estado IS NULL AND v.estado = p_baja AND v.baja_fecha IS NOT NULL
               AND EXISTS (SELECT 1 FROM autorizaciones.reclamos_prestacionales rp
                           WHERE rp.id = v.id_reclamo_prestacional AND rp.baja_fecha IS NOT NULL)))
    ORDER BY v.id_requerimiento;
$$;

CREATE OR REPLACE FUNCTION compras.rp_vinculos_por_reclamo(p_reclamo integer, p_estado varchar)
RETURNS SETOF compras.requerimiento_reclamo_prestacional LANGUAGE sql STABLE AS $$
    SELECT v.* FROM compras.requerimiento_reclamo_prestacional v
    JOIN compras.requerimiento r ON r.id_requerimiento = v.id_requerimiento
    WHERE v.id_reclamo_prestacional = p_reclamo AND v.estado = p_estado AND r.baja_fecha IS NULL
    ORDER BY v.id_requerimiento;
$$;

CREATE OR REPLACE FUNCTION compras.rp_requerimientos_por_reclamo(p_reclamo integer)
RETURNS SETOF integer LANGUAGE sql STABLE AS $$
    SELECT v.id_requerimiento FROM compras.requerimiento_reclamo_prestacional v
    WHERE v.id_reclamo_prestacional = p_reclamo;
$$;

CREATE OR REPLACE FUNCTION compras.rp_bloquear_reclamo(p_reclamo integer)
RETURNS TABLE (baja_fecha autorizaciones.reclamos_prestacionales.baja_fecha%TYPE)
LANGUAGE sql VOLATILE AS $$
    SELECT rp.baja_fecha FROM autorizaciones.reclamos_prestacionales rp
    WHERE rp.id = p_reclamo FOR UPDATE;
$$;

CREATE OR REPLACE FUNCTION compras.rp_bloquear_vinculos_por_reclamo(p_reclamo integer)
RETURNS SETOF compras.requerimiento_reclamo_prestacional LANGUAGE sql VOLATILE AS $$
    SELECT v.* FROM compras.requerimiento_reclamo_prestacional v
    WHERE v.id_reclamo_prestacional = p_reclamo
    ORDER BY v.id_requerimiento FOR UPDATE;
$$;

CREATE OR REPLACE FUNCTION compras.rp_guardar_baja_vinculo(
    p_estado varchar, p_fecha timestamp, p_baja_usr varchar, p_token varchar, p_modi_usr varchar,
    p_requerimiento integer, p_reclamo integer, p_estado_esperado varchar)
RETURNS integer LANGUAGE plpgsql AS $$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_reclamo_prestacional
    SET estado = p_estado, baja_fecha = p_fecha, baja_usr = p_baja_usr, token_reserva = p_token,
        modi_fecha = now(), modi_usr = p_modi_usr
    WHERE id_requerimiento = p_requerimiento AND id_reclamo_prestacional = p_reclamo
      AND estado = p_estado_esperado;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$$;

CREATE OR REPLACE FUNCTION compras.rp_bloquear_cabecera_reserva(p_requerimiento integer)
RETURNS TABLE (estado compras.requerimiento.estado%TYPE, baja_fecha compras.requerimiento.baja_fecha%TYPE,
    afiliado_cuil_titular compras.requerimiento.afiliado_cuil_titular%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE)
LANGUAGE sql VOLATILE AS $$
    SELECT r.estado, r.baja_fecha, r.afiliado_cuil_titular, r.afiliado_int
    FROM compras.requerimiento r WHERE r.id_requerimiento = p_requerimiento FOR UPDATE;
$$;

CREATE OR REPLACE FUNCTION compras.rp_insertar_reserva(
    p_requerimiento integer, p_estado varchar, p_token varchar, p_usuario varchar)
RETURNS integer LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO compras.requerimiento_reclamo_prestacional
        (id_requerimiento, estado, token_reserva, reserva_fecha, alta_fecha, alta_usr)
    VALUES (p_requerimiento, p_estado, p_token, now(), now(), p_usuario)
    ON CONFLICT (id_requerimiento) DO NOTHING;
    RETURN FOUND::integer;
END;
$$;

CREATE OR REPLACE FUNCTION compras.rp_confirmar_vinculo(
    p_reclamo integer, p_estado varchar, p_error text, p_usuario varchar, p_requerimiento integer,
    p_estado_esperado varchar, p_token varchar)
RETURNS integer LANGUAGE plpgsql AS $$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_reclamo_prestacional
    SET id_reclamo_prestacional = p_reclamo, estado = p_estado, ultimo_error = p_error,
        modi_fecha = now(), modi_usr = p_usuario, token_reserva = NULL
    WHERE id_requerimiento = p_requerimiento AND estado = p_estado_esperado
      AND token_reserva IS NOT DISTINCT FROM p_token
      AND EXISTS (
          SELECT 1 FROM autorizaciones.reclamos_prestacionales rp
          LEFT JOIN compras.requerimiento_reclamo_prestacional_historial h ON h.id_reclamo_prestacional = rp.id
          WHERE rp.id = p_reclamo AND rp.baja_fecha IS NULL AND rp.baja_usr IS NULL
            AND h.id_reclamo_prestacional IS NULL);
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$$;

CREATE OR REPLACE FUNCTION compras.rp_actualizar_vinculo(
    p_reclamo integer, p_estado varchar, p_error text, p_usuario varchar, p_requerimiento integer,
    p_estado_esperado varchar, p_token varchar)
RETURNS integer LANGUAGE plpgsql AS $$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_reclamo_prestacional
    SET id_reclamo_prestacional = p_reclamo, estado = p_estado, ultimo_error = p_error,
        modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento AND estado = p_estado_esperado
      AND token_reserva IS NOT DISTINCT FROM p_token;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$$;

CREATE OR REPLACE FUNCTION compras.rp_eliminar_reserva(
    p_requerimiento integer, p_estado varchar, p_token varchar)
RETURNS integer LANGUAGE plpgsql AS $$
DECLARE
    filas integer;
BEGIN
    DELETE FROM compras.requerimiento_reclamo_prestacional
    WHERE id_requerimiento = p_requerimiento AND estado = p_estado
      AND id_reclamo_prestacional IS NULL AND token_reserva = p_token;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$$;

CREATE OR REPLACE FUNCTION compras.rp_bloquear_reclamo_por_requerimiento(p_requerimiento integer)
RETURNS SETOF integer LANGUAGE sql VOLATILE AS $$
    SELECT rp.id FROM autorizaciones.reclamos_prestacionales rp
    JOIN compras.requerimiento_reclamo_prestacional v ON v.id_reclamo_prestacional = rp.id
    WHERE v.id_requerimiento = p_requerimiento ORDER BY rp.id FOR UPDATE OF rp;
$$;

CREATE OR REPLACE FUNCTION compras.rp_bloquear_vinculo_por_requerimiento(p_requerimiento integer)
RETURNS SETOF integer LANGUAGE sql VOLATILE AS $$
    SELECT v.id_requerimiento FROM compras.requerimiento_reclamo_prestacional v
    WHERE v.id_requerimiento = p_requerimiento FOR UPDATE;
$$;

CREATE OR REPLACE FUNCTION compras.bloquear_fila_requerimiento(p_requerimiento integer)
RETURNS SETOF integer LANGUAGE sql VOLATILE AS $$
    SELECT r.id_requerimiento FROM compras.requerimiento r
    WHERE r.id_requerimiento = p_requerimiento FOR UPDATE;
$$;

CREATE OR REPLACE FUNCTION compras.rp_guardar_observacion_estado(p_observacion text, p_reclamo integer, p_estado integer)
RETURNS integer LANGUAGE plpgsql AS $$
DECLARE
    filas integer;
BEGIN
    UPDATE autorizaciones.reclamos_prestacionales_estados SET observacion = p_observacion
    WHERE id_reclamo_prestacional = p_reclamo AND id_estado = p_estado AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_prestadores_notificados(p_requerimiento integer)
RETURNS TABLE (id_prestador public.prestador.id_prestador%TYPE, descripcion public.prestador.descripcion%TYPE,
    cuit public.prestador.cuit%TYPE, email varchar, id_tipo_prestador public.prestador.id_tipo_prestador%TYPE,
    tipo_prestador varchar, baja_fecha public.prestador.baja_fecha%TYPE,
    solicitar_cotizacion public.prestador.solicitar_cotizacion%TYPE,
    estado_envio compras.requerimiento_cotizacion_prestador.estado_envio%TYPE,
    email_destino compras.requerimiento_cotizacion_prestador.email_destino%TYPE)
LANGUAGE sql STABLE AS $$
    SELECT DISTINCT p.id_prestador, p.descripcion, p.cuit, NULL::varchar AS email, p.id_tipo_prestador,
           tp.descripcion, p.baja_fecha, p.solicitar_cotizacion, c.estado_envio, c.email_destino
    FROM compras.requerimiento_cotizacion_prestador c
    JOIN public.prestador p ON p.id_prestador = c.id_prestador
    LEFT JOIN public.trae_tipos_prestadores() tp ON tp.id_tipo_prestador = p.id_tipo_prestador
    WHERE c.id_requerimiento = p_requerimiento ORDER BY p.descripcion, p.cuit, p.id_prestador;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_rubros_prestadores(p_prestador integer)
RETURNS TABLE (id_prestador public.prestador_rubro.id_prestador%TYPE, rubro public.prestador_rubro.rubro%TYPE)
LANGUAGE sql STABLE AS $$
    SELECT pr.id_prestador, pr.rubro FROM public.prestador_rubro pr
    WHERE p_prestador IS NULL OR pr.id_prestador = p_prestador;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_rubros_requerimiento(p_requerimiento integer)
RETURNS TABLE (id_tipo_prestacion compras.requerimiento_detalle.id_tipo_prestacion%TYPE,
    descripcion compras.tipo_prestacion.descripcion%TYPE, baja_fecha compras.requerimiento_detalle.baja_fecha%TYPE)
LANGUAGE sql STABLE AS $$
    SELECT d.id_tipo_prestacion, t.descripcion, d.baja_fecha
    FROM compras.requerimiento_detalle d LEFT JOIN compras.tipo_prestacion t ON t.id_tipo_prestacion = d.id_tipo_prestacion
    WHERE d.id_requerimiento = p_requerimiento;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_prestadores_por_ids(p_requerimiento integer, p_prestadores integer[])
RETURNS TABLE (id_prestador public.prestador.id_prestador%TYPE, descripcion public.prestador.descripcion%TYPE,
    cuit public.prestador.cuit%TYPE, email varchar, id_tipo_prestador public.prestador.id_tipo_prestador%TYPE,
    tipo_prestador varchar, baja_fecha public.prestador.baja_fecha%TYPE,
    solicitar_cotizacion public.prestador.solicitar_cotizacion%TYPE,
    estado_envio compras.requerimiento_cotizacion_prestador.estado_envio%TYPE,
    email_destino compras.requerimiento_cotizacion_prestador.email_destino%TYPE)
LANGUAGE sql STABLE AS $$
    SELECT p.id_prestador, p.descripcion, p.cuit, NULL::varchar, p.id_tipo_prestador, tp.descripcion,
           p.baja_fecha, p.solicitar_cotizacion, c.estado_envio, c.email_destino
    FROM public.prestador p LEFT JOIN public.trae_tipos_prestadores() tp ON tp.id_tipo_prestador = p.id_tipo_prestador
    LEFT JOIN compras.requerimiento_cotizacion_prestador c ON c.id_prestador = p.id_prestador AND c.id_requerimiento = p_requerimiento
    WHERE p.id_prestador = ANY(p_prestadores) ORDER BY p.descripcion, p.id_prestador;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_contactos_prestador(p_prestador integer)
RETURNS TABLE (id_contacto_e public.contacto_e.id_contacto_e%TYPE, tipo_contacto_e public.contacto_e.tipo_contacto_e%TYPE,
    contacto public.contacto_e.contacto%TYPE, contacto_clave text, baja_fecha public.contacto_e.baja_fecha%TYPE,
    modi_fecha public.contacto_e.modi_fecha%TYPE, alta_fecha public.contacto_e.alta_fecha%TYPE,
    contacto_desde public.contacto_e.vigen_desde%TYPE, relacion_desde public.prestad_contacto_e.vigen_desde%TYPE)
LANGUAGE sql STABLE AS $$
    SELECT ce.id_contacto_e, ce.tipo_contacto_e, ce.contacto, lower(btrim(ce.contacto)),
           ce.baja_fecha, ce.modi_fecha, ce.alta_fecha, ce.vigen_desde, pce.vigen_desde
    FROM public.prestad_contacto_e pce JOIN public.contacto_e ce ON ce.id_contacto_e = pce.id_contacto_e
    WHERE pce.id_prestador = p_prestador;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_obtener_notificacion(p_requerimiento integer, p_prestador integer)
RETURNS SETOF compras.requerimiento_cotizacion_prestador LANGUAGE sql STABLE AS $$
    SELECT c.* FROM compras.requerimiento_cotizacion_prestador c
    WHERE c.id_requerimiento = p_requerimiento AND c.id_prestador = p_prestador;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_bloquear_notificacion(p_requerimiento integer, p_prestador integer)
RETURNS SETOF compras.requerimiento_cotizacion_prestador LANGUAGE sql VOLATILE AS $$
    SELECT c.* FROM compras.requerimiento_cotizacion_prestador c
    WHERE c.id_requerimiento = p_requerimiento AND c.id_prestador = p_prestador FOR UPDATE;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_insertar_notificacion(
    p_requerimiento integer, p_prestador integer, p_estado varchar, p_email varchar, p_usuario varchar)
RETURNS integer LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO compras.requerimiento_cotizacion_prestador
        (id_requerimiento, id_prestador, estado_envio, intentos, email_destino, fecha_creacion, alta_usr)
    VALUES (p_requerimiento, p_prestador, p_estado, 0, p_email, clock_timestamp(), p_usuario)
    ON CONFLICT (id_requerimiento, id_prestador) DO NOTHING;
    RETURN FOUND::integer;
END;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_actualizar_reserva(
    p_estado varchar, p_intento integer, p_email varchar, p_usuario varchar, p_requerimiento integer,
    p_prestador integer, p_estado_esperado varchar, p_intento_esperado integer)
RETURNS integer LANGUAGE plpgsql AS $$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_cotizacion_prestador
    SET estado_envio = p_estado, intentos = p_intento, email_destino = p_email,
        fecha_ultimo_intento = clock_timestamp(), fecha_envio = NULL, ultimo_error = NULL,
        modi_fecha = clock_timestamp(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento AND id_prestador = p_prestador
      AND estado_envio = p_estado_esperado AND intentos = p_intento_esperado;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_finalizar_notificacion(
    p_estado varchar, p_envio timestamp, p_error text, p_usuario varchar, p_requerimiento integer,
    p_prestador integer, p_estado_esperado varchar)
RETURNS integer LANGUAGE plpgsql AS $$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_cotizacion_prestador
    SET estado_envio = p_estado, fecha_envio = p_envio, ultimo_error = p_error,
        modi_fecha = clock_timestamp(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento AND id_prestador = p_prestador AND estado_envio = p_estado_esperado;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_obtener_pedido(p_requerimiento integer, p_prestador integer, p_intento integer)
RETURNS SETOF compras.requerimiento_pedido_cotizacion LANGUAGE sql STABLE AS $$
    SELECT d.* FROM compras.requerimiento_pedido_cotizacion d
    WHERE d.id_requerimiento = p_requerimiento AND d.id_prestador = p_prestador AND d.intento = p_intento;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_insertar_pedido(
    p_requerimiento integer, p_prestador integer, p_intento integer, p_grupo bigint, p_carpeta bigint, p_documento bigint,
    p_uuid varchar, p_original varchar, p_persistido varchar, p_titulo varchar, p_usuario varchar)
RETURNS integer LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO compras.requerimiento_pedido_cotizacion
        (id_requerimiento, id_prestador, intento, dl_group_id, dl_folder_id, dl_file_entry_id,
         dl_file_uuid, nombre_original, nombre_persistido, titulo, alta_usr)
    VALUES (p_requerimiento, p_prestador, p_intento, p_grupo, p_carpeta, p_documento,
            p_uuid, p_original, p_persistido, p_titulo, p_usuario);
    RETURN FOUND::integer;
END;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_habilitacion_prestadores(p_requerimiento integer)
RETURNS TABLE (id_prestador public.prestador.id_prestador%TYPE, baja_fecha public.prestador.baja_fecha%TYPE,
    solicitar_cotizacion public.prestador.solicitar_cotizacion%TYPE, estado_envio compras.requerimiento_cotizacion_prestador.estado_envio%TYPE)
LANGUAGE sql STABLE AS $$
    SELECT p.id_prestador, p.baja_fecha, p.solicitar_cotizacion, c.estado_envio
    FROM public.prestador p LEFT JOIN compras.requerimiento_cotizacion_prestador c
      ON c.id_prestador = p.id_prestador AND c.id_requerimiento = p_requerimiento;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_obtener_rubro(p_tipo integer)
RETURNS TABLE (descripcion compras.tipo_prestacion.descripcion%TYPE, activo compras.sector_requerimiento.activo%TYPE,
    baja_fecha compras.sector_requerimiento.baja_fecha%TYPE)
LANGUAGE sql STABLE AS $$
    SELECT t.descripcion, s.activo, s.baja_fecha FROM compras.tipo_prestacion t
    JOIN compras.sector_requerimiento s ON s.id_sector = t.id_sector WHERE t.id_tipo_prestacion = p_tipo;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_estados_notificaciones(p_requerimiento integer)
RETURNS SETOF compras.requerimiento_cotizacion_prestador.estado_envio%TYPE LANGUAGE sql STABLE AS $$
    SELECT c.estado_envio FROM compras.requerimiento_cotizacion_prestador c
    WHERE c.id_requerimiento = p_requerimiento ORDER BY c.id_prestador;
$$;

COMMIT;
