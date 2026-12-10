-- Compras, PostgreSQL 9.6. Aplicar antes de publicar el notificador y la consulta.
BEGIN;

ALTER TABLE compras.requerimiento_autorizacion_notificacion
    ADD COLUMN IF NOT EXISTS destinatarios text;

CREATE TABLE IF NOT EXISTS compras.aviso_autorizacion_rechazo_revisado (
    id_requerimiento integer NOT NULL REFERENCES compras.requerimiento(id_requerimiento),
    id_reclamo_prestacional integer NOT NULL,
    token varchar(36) NOT NULL,
    aviso jsonb NOT NULL,
    motivo varchar(500) NOT NULL,
    revision_usr varchar(255) NOT NULL,
    revision_fecha timestamp NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (id_requerimiento, token)
);

-- Mantiene la reserva unica y guarda las direcciones usadas al preparar el mensaje.
-- Los avisos anteriores conservan destinatarios NULL.
CREATE OR REPLACE FUNCTION compras.insertar_reserva_correo_autorizacion(
    p_requerimiento integer, p_token varchar, p_usuario varchar, p_destinatarios text
) RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    IF NULLIF(btrim(p_destinatarios), '') IS NULL THEN
        RAISE EXCEPTION 'Faltan los destinatarios del aviso de autorizacion.';
    END IF;

    filas := compras.insertar_reserva_correo_autorizacion(p_requerimiento, p_token, p_usuario);
    IF filas = 1 THEN
        UPDATE compras.requerimiento_autorizacion_notificacion
           SET destinatarios = p_destinatarios
         WHERE id_requerimiento = p_requerimiento AND token = p_token;
        IF NOT FOUND THEN
            RAISE EXCEPTION 'No se pudo confirmar la reserva de destinatarios.';
        END IF;
    END IF;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.consultar_aviso_autorizacion(p_requerimiento integer)
RETURNS TABLE (estado_envio varchar, resultado_smtp varchar, fecha_inicio text,
               fecha_resultado text, destinatarios text, version_rechazo text,
               revision_rp integer, revision_fecha text, revision_usr varchar, motivo varchar)
LANGUAGE sql STABLE STRICT AS $func$
    SELECT n.estado_envio, n.resultado_smtp, to_char(n.alta_fecha, 'DD/MM/YYYY HH24:MI:SS'),
           to_char(n.fecha_resultado, 'DD/MM/YYYY HH24:MI:SS'), n.destinatarios,
           CASE WHEN n.estado_envio = 'INCIERTO' AND n.resultado_smtp = 'RECHAZADO'
                     AND n.fecha_resultado IS NOT NULL THEN md5(n.token) END,
           h.id_reclamo_prestacional, to_char(h.revision_fecha, 'DD/MM/YYYY HH24:MI:SS'), h.revision_usr, h.motivo
      FROM (SELECT * FROM compras.requerimiento_autorizacion_notificacion
             WHERE id_requerimiento = p_requerimiento) n
      FULL JOIN (SELECT id_requerimiento, id_reclamo_prestacional, revision_fecha, revision_usr, motivo
                   FROM compras.aviso_autorizacion_rechazo_revisado
                  WHERE id_requerimiento = p_requerimiento
                  ORDER BY revision_fecha DESC, token DESC LIMIT 1) h ON h.id_requerimiento = n.id_requerimiento;
$func$;

-- Libera exclusivamente el rechazo total que ABM acaba de revisar en pantalla.
CREATE OR REPLACE FUNCTION compras.habilitar_reintento_aviso_rechazado(
    p_req integer, p_version varchar, p_motivo varchar, p_usuario varchar
) RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    rp integer;
    intento compras.requerimiento_autorizacion_notificacion%ROWTYPE;
BEGIN
    IF p_version IS NULL OR p_version !~ '^[a-f0-9]{32}$'
            OR coalesce(length(btrim(p_motivo)), 0) NOT BETWEEN 1 AND 500
            OR coalesce(length(btrim(p_usuario)), 0) NOT BETWEEN 1 AND 255 THEN
        RETURN 0;
    END IF;

    PERFORM compras.bloquear_requerimiento_reclamo_prestacional(p_req);
    SELECT v.id_reclamo_prestacional INTO rp
      FROM compras.requerimiento r
      JOIN compras.listar_estados_requerimiento() e ON e.id = r.estado
      JOIN compras.requerimiento_reclamo_prestacional v ON v.id_requerimiento = r.id_requerimiento
      JOIN autorizaciones.reclamos_prestacionales recl ON recl.id = v.id_reclamo_prestacional
     WHERE r.id_requerimiento = p_req AND r.baja_fecha IS NULL AND e.descripcion = 'PARA AUTORIZAR'
       AND v.estado = 'VINCULADO' AND v.baja_fecha IS NULL AND recl.baja_fecha IS NULL
     FOR UPDATE OF r;
    IF NOT FOUND THEN RETURN 0; END IF;

    SELECT * INTO intento FROM compras.requerimiento_autorizacion_notificacion
     WHERE id_requerimiento = p_req AND estado_envio = 'INCIERTO'
       AND resultado_smtp = 'RECHAZADO' AND fecha_resultado IS NOT NULL
       AND md5(token) = p_version FOR UPDATE;
    IF NOT FOUND THEN RETURN 0; END IF;

    INSERT INTO compras.aviso_autorizacion_rechazo_revisado
        (id_requerimiento, id_reclamo_prestacional, token, aviso, motivo, revision_usr)
    VALUES (p_req, rp, intento.token, to_jsonb(intento), btrim(p_motivo), btrim(p_usuario));
    DELETE FROM compras.requerimiento_autorizacion_notificacion
     WHERE id_requerimiento = p_req AND token = intento.token;
    IF NOT FOUND THEN RAISE EXCEPTION 'No se pudo archivar el rechazo.'; END IF;
    RETURN 1;
END;
$func$;

COMMIT;
