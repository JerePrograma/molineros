\set ON_ERROR_STOP on
-- Usar una base sintetica nueva, de nombre compras_orden_test_mail_*. Ejecuta las funciones productivas.
DO $entorno$
BEGIN
    IF current_database() NOT LIKE 'compras_orden_test_mail_%' OR to_regnamespace('compras') IS NOT NULL THEN
        RAISE EXCEPTION 'Se requiere una base sintetica vacia compras_orden_test_mail_*.';
    END IF;
END;
$entorno$;
SET plpgsql.check_asserts = on;
CREATE SCHEMA compras;
CREATE TABLE public.prestador (id_prestador integer PRIMARY KEY, baja_fecha timestamp);
INSERT INTO public.prestador VALUES (10,NULL),(11,NULL),(12,NULL);
CREATE TABLE compras.requerimiento (id_requerimiento integer PRIMARY KEY, estado integer NOT NULL, baja_fecha timestamp);
CREATE TABLE compras.requerimiento_presupuesto (
    id_requerimiento_presupuesto integer PRIMARY KEY, id_requerimiento integer NOT NULL, id_prestador integer,
    tipo_documento integer, baja_fecha timestamp
);
CREATE TABLE compras.requerimiento_detalle (id_requerimiento integer NOT NULL, id_prestador integer, baja_fecha timestamp);
CREATE TABLE compras.orden_compra (
    id_orden_compra integer PRIMARY KEY, id_requerimiento integer NOT NULL, id_presupuesto integer NOT NULL,
    version_edicion integer NOT NULL DEFAULT 0, baja_fecha timestamp, fecha_mail_proveedor date
);
CREATE FUNCTION compras.listar_estados_requerimiento() RETURNS TABLE (id integer, descripcion varchar)
LANGUAGE sql AS $$ SELECT 5, 'ORDEN DE COMPRA'::varchar $$;
INSERT INTO compras.requerimiento VALUES (100,5,NULL),(101,5,NULL),(102,5,NULL),(103,2,NULL);
INSERT INTO compras.requerimiento_presupuesto VALUES (20,100,10,1,NULL),(21,101,11,1,NULL),(22,102,11,1,NULL),(23,103,12,1,NULL);
INSERT INTO compras.requerimiento_detalle VALUES (100,10,NULL),(101,11,NULL),(102,11,NULL),(103,12,NULL);
INSERT INTO compras.orden_compra VALUES (1,100,20,0,NULL,'2025-11-15'),(2,101,21,0,NULL,NULL),
    (3,102,22,0,NULL,NULL),(4,103,23,0,NULL,NULL);
\ir ../../docs/sql/compras/20261120_09_correo_orden_compra.sql
DO $renombre$
BEGIN
    ASSERT (SELECT fecha_email_proveedor = '2025-11-15'::timestamp AND estado='ENVIADO'
              FROM compras.orden_estado_mail_proveedor(100,1)), 'fecha legacy';
    ASSERT NOT EXISTS (SELECT 1 FROM pg_attribute WHERE attrelid='compras.orden_compra'::regclass
                        AND NOT attisdropped AND attname = 'fecha_mail_proveedor');
END;
$renombre$;

-- Base parcialmente migrada: se conserva la fecha y la hora de la variante anterior.
ALTER TABLE compras.orden_compra ALTER COLUMN fecha_email_proveedor TYPE date;
ALTER TABLE compras.orden_compra ALTER COLUMN fecha_email_proveedor SET DEFAULT CURRENT_DATE;
ALTER TABLE compras.orden_compra ADD COLUMN fecha_mail_proveedor timestamp;
UPDATE compras.orden_compra SET fecha_mail_proveedor = '2025-11-15 12:34:56' WHERE id_orden_compra=1;
\ir ../../docs/sql/compras/20261120_09_correo_orden_compra.sql
\ir ../../docs/sql/compras/20261120_09_correo_orden_compra.sql
DO $correo$
DECLARE marca timestamp;
BEGIN
    ASSERT (SELECT fecha_email_proveedor='2025-11-15 12:34:56'::timestamp AND estado='ENVIADO'
              FROM compras.orden_estado_mail_proveedor(100,1)), 'conservar hora historica';
    ASSERT compras.orden_reservar_mail_proveedor(100,1,0,10,'uno','prueba')=0, 'ya enviado';
    ASSERT compras.orden_reservar_mail_proveedor(100,2,0,11,'dos','prueba')=0, 'req cruzado';
    ASSERT compras.orden_reservar_mail_proveedor(101,2,0,10,'dos','prueba')=0, 'proveedor cruzado';
    ASSERT compras.orden_reservar_mail_proveedor(101,2,1,11,'dos','prueba')=0, 'version obsoleta';
    ASSERT compras.orden_reservar_mail_proveedor(101,2,0,11,'dos',' ')=0, 'auditoria vacia';
    ASSERT compras.orden_reservar_mail_proveedor(103,4,0,12,'otro','prueba')=0, 'fuera de estado OC';
    ASSERT NOT (SELECT atthasdef FROM pg_attribute WHERE attrelid='compras.orden_compra'::regclass AND attname='fecha_email_proveedor');
    UPDATE public.prestador SET baja_fecha=LOCALTIMESTAMP WHERE id_prestador=11;
    ASSERT compras.orden_reservar_mail_proveedor(101,2,0,11,'dos','prueba')=0, 'prestador de baja';
    UPDATE public.prestador SET baja_fecha=NULL WHERE id_prestador=11;
    UPDATE compras.requerimiento_presupuesto SET tipo_documento=3 WHERE id_requerimiento=101;
    ASSERT compras.orden_reservar_mail_proveedor(101,2,0,11,'dos','prueba')=0, 'empresa sin presupuesto de prestador';
    UPDATE compras.requerimiento_presupuesto SET tipo_documento=1 WHERE id_requerimiento=101;
    INSERT INTO compras.requerimiento_detalle VALUES (101,NULL,NULL);
    ASSERT compras.orden_reservar_mail_proveedor(101,2,0,11,'dos','prueba')=0, 'adjudicacion inconsistente';
    UPDATE compras.requerimiento_detalle SET baja_fecha=LOCALTIMESTAMP WHERE id_requerimiento=101 AND id_prestador IS NULL;
    ASSERT compras.orden_reservar_mail_proveedor(101,2,0,11,'dos','prueba')=1;
    ASSERT compras.orden_reservar_mail_proveedor(101,2,0,11,'tres','prueba')=0, 'doble reserva';
    ASSERT (SELECT estado='EN_PROCESO' AND fecha_email_proveedor IS NULL FROM compras.orden_estado_mail_proveedor(101,2));
    BEGIN
        UPDATE compras.orden_compra SET version_edicion=1 WHERE id_orden_compra=2;
        RAISE EXCEPTION 'No bloqueo la edicion';
    EXCEPTION WHEN SQLSTATE 'P4008' THEN NULL;
    END;
    BEGIN
        UPDATE compras.orden_compra SET baja_fecha=LOCALTIMESTAMP WHERE id_orden_compra=2;
        RAISE EXCEPTION 'No bloqueo la baja';
    EXCEPTION WHEN SQLSTATE 'P4008' THEN NULL;
    END;
    ASSERT compras.orden_finalizar_mail_proveedor(101,2,'otro','ENVIADO')=0, 'token ajeno';
    ASSERT compras.orden_finalizar_mail_proveedor(101,2,'dos','OTRO')=0;
    ASSERT compras.orden_finalizar_mail_proveedor(101,2,'dos','RECHAZADO')=1;
    ASSERT (SELECT estado='PENDIENTE' FROM compras.orden_estado_mail_proveedor(101,2));
    ASSERT compras.orden_reservar_mail_proveedor(101,2,0,11,'cuatro','prueba')=1, 'rechazo definitivo admite reintento';
    ASSERT compras.orden_finalizar_mail_proveedor(101,2,'dos','ENVIADO')=0, 'intento anterior';
    ASSERT compras.orden_finalizar_mail_proveedor(101,2,'cuatro','ENVIADO')=1;
    SELECT fecha_email_proveedor INTO STRICT marca FROM compras.orden_estado_mail_proveedor(101,2) WHERE estado='ENVIADO';
    ASSERT marca IS NOT NULL;
    ASSERT compras.orden_finalizar_mail_proveedor(101,2,'cuatro','ENVIADO')=1;
    ASSERT (SELECT fecha_email_proveedor=marca FROM compras.orden_estado_mail_proveedor(101,2));
    ASSERT compras.orden_reservar_mail_proveedor(101,2,0,11,'cinco','prueba')=0;
    ASSERT compras.orden_reservar_mail_proveedor(102,3,0,11,'seis','prueba')=1;
    ASSERT compras.orden_finalizar_mail_proveedor(102,3,'seis','INCIERTO')=1;
    ASSERT (SELECT estado='INCIERTO' AND fecha_email_proveedor IS NULL FROM compras.orden_estado_mail_proveedor(102,3));
    ASSERT compras.orden_reservar_mail_proveedor(102,3,0,11,'siete','prueba')=0;
    UPDATE compras.orden_compra SET version_edicion=1, baja_fecha=LOCALTIMESTAMP WHERE id_orden_compra=3;
    ASSERT NOT EXISTS (SELECT 1 FROM compras.orden_estado_mail_proveedor(102,3));
    ASSERT compras.orden_reservar_mail_proveedor(102,3,1,11,'ocho','prueba')=0, 'orden de baja';
    -- Una OC que se dio de baja tras el resultado incierto se puede conciliar sin reabrirla.
    ASSERT compras.orden_conciliar_mail_proveedor(102,3,'otro','INCIERTO','ENVIADO',LOCALTIMESTAMP,'operador','evento-42')=0;
    ASSERT compras.orden_conciliar_mail_proveedor(102,3,'seis','EN_PROCESO','ENVIADO',LOCALTIMESTAMP,'operador','evento-42')=0;
    ASSERT compras.orden_conciliar_mail_proveedor(102,3,'seis','INCIERTO','ENVIADO',NULL,'operador','evento-42')=0;
    ASSERT compras.orden_conciliar_mail_proveedor(102,3,'seis','INCIERTO','ENVIADO',LOCALTIMESTAMP,'operador','')=0;
    ASSERT compras.orden_conciliar_mail_proveedor(102,3,'seis','INCIERTO','ENVIADO',timestamp '2026-11-15 15:05:06','operador','evento-42')=1;
    ASSERT (SELECT baja_fecha IS NOT NULL AND fecha_email_proveedor=timestamp '2026-11-15 15:05:06'
              FROM compras.orden_compra WHERE id_orden_compra=3);
    ASSERT (SELECT estado_anterior='INCIERTO' AND resultado='ENVIADO' AND usuario='operador' AND referencia='evento-42'
              FROM compras.orden_email_proveedor_conciliacion WHERE id_orden_compra=3 AND token_reserva='seis');
    ASSERT compras.orden_conciliar_mail_proveedor(102,3,'seis','INCIERTO','RECHAZADO',NULL,'otro','evento-43')=0;
    -- Interrupcion del proceso: una vez verificado el rechazo total se habilita un nuevo intento.
    UPDATE compras.requerimiento SET estado=5 WHERE id_requerimiento=103;
    ASSERT compras.orden_reservar_mail_proveedor(103,4,0,12,'nueve','prueba')=1;
    ASSERT compras.orden_conciliar_mail_proveedor(103,4,'nueve','EN_PROCESO','RECHAZADO',NULL,'operador','evento-44')=1;
    ASSERT (SELECT estado='PENDIENTE' FROM compras.orden_estado_mail_proveedor(103,4));
    ASSERT compras.orden_reservar_mail_proveedor(103,4,0,12,'diez','prueba')=1;
    ASSERT compras.orden_finalizar_mail_proveedor(103,4,'nueve','ENVIADO')=0;
END;
$correo$;
SELECT 'orden_mail_proveedor: OK' AS resultado;
