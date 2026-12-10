\set ON_ERROR_STOP on
-- Requiere una base vacia dedicada en el cluster de pruebas.
DO $guard$
BEGIN
    IF current_database() NOT LIKE 'compras_test_aviso%'
       OR EXISTS (SELECT 1 FROM pg_namespace WHERE nspname IN ('compras', 'autorizaciones')) THEN
        RAISE EXCEPTION 'Se requiere una base compras_test_aviso* vacia.';
    END IF;
END;
$guard$;
CREATE SCHEMA compras;
CREATE SCHEMA autorizaciones;
CREATE TABLE compras.requerimiento (id_requerimiento integer PRIMARY KEY, estado integer, baja_fecha timestamp);
CREATE TABLE autorizaciones.reclamos_prestacionales (id integer PRIMARY KEY, baja_fecha timestamp);
CREATE TABLE compras.requerimiento_reclamo_prestacional
    (id_requerimiento integer PRIMARY KEY, id_reclamo_prestacional integer, estado varchar, baja_fecha timestamp);
CREATE FUNCTION compras.bloquear_requerimiento_reclamo_prestacional(integer) RETURNS void
LANGUAGE sql AS $$ SELECT pg_advisory_xact_lock(0, $1) $$;
CREATE FUNCTION compras.listar_estados_requerimiento() RETURNS TABLE(id integer, descripcion varchar)
LANGUAGE sql AS $$ VALUES (8,'PARA AUTORIZAR'::varchar), (15,'AUTORIZADO'::varchar) $$;
CREATE TABLE compras.requerimiento_autorizacion_notificacion (
    id_requerimiento integer PRIMARY KEY, token varchar(36) NOT NULL,
    estado_envio varchar(10) NOT NULL, alta_fecha timestamp NOT NULL, alta_usr varchar(255) NOT NULL,
    fecha_resultado timestamp, resultado_smtp varchar(10)
);
CREATE FUNCTION compras.insertar_reserva_correo_autorizacion(integer, varchar, varchar)
RETURNS integer LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO compras.requerimiento_autorizacion_notificacion
        (id_requerimiento,token,estado_envio,alta_fecha,alta_usr)
    VALUES ($1,$2,'ENVIANDO',now(),$3) ON CONFLICT (id_requerimiento) DO NOTHING;
    RETURN FOUND::integer;
END;
$$;
INSERT INTO compras.requerimiento VALUES (11,8,NULL),(12,8,NULL),(13,8,NULL);
INSERT INTO autorizaciones.reclamos_prestacionales VALUES (41,NULL),(42,NULL),(43,NULL);
INSERT INTO compras.requerimiento_reclamo_prestacional
VALUES (11,41,'VINCULADO',NULL),(12,42,'VINCULADO',NULL),(13,43,'VINCULADO',NULL);
SELECT compras.insertar_reserva_correo_autorizacion(11,'legado','fixture');
UPDATE compras.requerimiento_autorizacion_notificacion
   SET fecha_resultado='2026-12-04 10:00', estado_envio='ENVIADO', resultado_smtp='ACEPTADO';

\ir ../../docs/sql/compras/20261204_consulta_estado_aviso.sql
\ir ../../docs/sql/compras/20261204_consulta_estado_aviso.sql

DO $test$
DECLARE aviso record; resultado text;
BEGIN
    SELECT * INTO STRICT aviso FROM compras.consultar_aviso_autorizacion(11);
    IF aviso.destinatarios IS NOT NULL OR aviso.version_rechazo IS NOT NULL
       OR aviso.fecha_resultado IS DISTINCT FROM '04/12/2026 10:00:00' THEN
        RAISE EXCEPTION 'La lectura altera o infiere datos legacy.';
    END IF;
    IF EXISTS (SELECT 1 FROM compras.consultar_aviso_autorizacion(12)) THEN RAISE EXCEPTION 'Aviso inexistente.'; END IF;
    IF compras.insertar_reserva_correo_autorizacion(12,'t1','abc','qa@example.invalid') <> 1
       OR compras.insertar_reserva_correo_autorizacion(12,'t2','abc','x@example.invalid') <> 0 THEN
        RAISE EXCEPTION 'Reserva duplicada.';
    END IF;
    SELECT * INTO STRICT aviso FROM compras.consultar_aviso_autorizacion(12);
    IF aviso.destinatarios IS DISTINCT FROM 'qa@example.invalid' OR aviso.estado_envio IS DISTINCT FROM 'ENVIANDO'
       OR aviso.version_rechazo IS NOT NULL OR aviso.fecha_resultado IS NOT NULL THEN
        RAISE EXCEPTION 'Se alteraron los destinatarios del intento.';
    END IF;

    FOREACH resultado IN ARRAY ARRAY['PARCIAL','INCIERTO','ACEPTADO'] LOOP
        UPDATE compras.requerimiento_autorizacion_notificacion
           SET estado_envio=CASE WHEN resultado='ACEPTADO' THEN 'ENVIADO' ELSE 'INCIERTO' END,
               resultado_smtp=resultado, fecha_resultado=now() WHERE id_requerimiento=12;
        IF compras.habilitar_reintento_aviso_rechazado(12,md5('t1'),'Revisado','abm') <> 0 THEN
            RAISE EXCEPTION 'Se libero un envio con resultado %.', resultado;
        END IF;
    END LOOP;

    UPDATE compras.requerimiento_autorizacion_notificacion
       SET estado_envio='INCIERTO',resultado_smtp='RECHAZADO' WHERE id_requerimiento=12;
    SELECT * INTO STRICT aviso FROM compras.consultar_aviso_autorizacion(12);
    IF aviso.version_rechazo IS DISTINCT FROM md5('t1')
       OR compras.habilitar_reintento_aviso_rechazado(12,md5('anterior'),'Revisado','abm') <> 0
       OR compras.habilitar_reintento_aviso_rechazado(12,md5('t1'),' ','abm') <> 0 THEN
        RAISE EXCEPTION 'Identidad del rechazo o motivo invalido.';
    END IF;
    UPDATE compras.requerimiento SET estado=15 WHERE id_requerimiento=12;
    IF compras.habilitar_reintento_aviso_rechazado(12,md5('t1'),'Revisado','abm') <> 0 THEN
        RAISE EXCEPTION 'Se libero un requerimiento ya autorizado.';
    END IF;
    UPDATE compras.requerimiento SET estado=8 WHERE id_requerimiento=12;
    IF compras.habilitar_reintento_aviso_rechazado(12,md5('t1'),'Se corrigio la causa','abm') <> 1 THEN
        RAISE EXCEPTION 'No se habilito la revision comprobada.';
    END IF;
    SELECT * INTO STRICT aviso FROM compras.consultar_aviso_autorizacion(12);
    IF aviso.estado_envio IS NOT NULL OR aviso.revision_rp IS DISTINCT FROM 42 OR aviso.revision_usr IS DISTINCT FROM 'abm'
       OR aviso.motivo IS DISTINCT FROM 'Se corrigio la causa' OR aviso.revision_fecha IS NULL THEN
        RAISE EXCEPTION 'La pantalla no prueba la ultima revision.';
    END IF;
    IF compras.habilitar_reintento_aviso_rechazado(12,md5('t1'),'Duplicada','otro') <> 0
       OR NOT EXISTS (SELECT 1 FROM compras.aviso_autorizacion_rechazo_revisado h WHERE h.id_requerimiento=12
                      AND h.aviso->>'resultado_smtp'='RECHAZADO' AND h.aviso->>'destinatarios'='qa@example.invalid')
       OR EXISTS (SELECT 1 FROM compras.requerimiento_autorizacion_notificacion WHERE id_requerimiento=12) THEN
        RAISE EXCEPTION 'La revision duplico o perdio el intento.';
    END IF;
    IF compras.insertar_reserva_correo_autorizacion(12,'nuevo','cotizar','otro@example.invalid') <> 1 THEN
        RAISE EXCEPTION 'No se admite un intento independiente.';
    END IF;
    SELECT * INTO STRICT aviso FROM compras.consultar_aviso_autorizacion(12);
    IF aviso.destinatarios IS DISTINCT FROM 'otro@example.invalid' OR aviso.revision_rp IS DISTINCT FROM 42 THEN
        RAISE EXCEPTION 'Se mezclaron ambos intentos.';
    END IF;
END;
$test$;
\echo REVISION_RECHAZO_AVISO_OK
