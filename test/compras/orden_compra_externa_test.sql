\set ON_ERROR_STOP on
-- Fixture aislado. Ejercita las funciones productivas, las claves unicas y el rollback real.
DO $$
BEGIN
    IF current_database() NOT LIKE 'compras_oc_ext_%' OR to_regnamespace('compras') IS NOT NULL THEN
        RAISE EXCEPTION 'Se requiere una base compras_oc_ext_* de prueba vacia.';
    END IF;
END;
$$;
CREATE SCHEMA compras;
CREATE SCHEMA autorizaciones;
CREATE TABLE autorizaciones.reclamos_prestacionales(id integer PRIMARY KEY, baja_fecha timestamp);
CREATE TABLE compras.orden_compra(id_orden_compra integer PRIMARY KEY,id_requerimiento integer,baja_fecha timestamp,fecha_emision date);
CREATE TABLE compras.requerimiento_reclamo_prestacional(id_requerimiento integer,id_reclamo_prestacional integer,estado varchar,baja_fecha timestamp);
CREATE TABLE autorizaciones.reclamos_prestacionales_prestaciones(id integer PRIMARY KEY,id_reclamo_prestacional integer,
    id_prestacion integer,id_medicamento integer,cantidad numeric,importe numeric,comprobante_cuit varchar,comprobante_cuit_sucursal varchar,baja_fecha timestamp);
CREATE TABLE public.prestador(id_prestador integer PRIMARY KEY,cuit varchar,sucursal varchar,baja_fecha timestamp);
-- El stub reproduce el bloqueo de cabecera en esta base minima. Las transiciones del
-- expediente se realizan de forma explicita para aislar la persistencia de la cola.
CREATE TABLE compras.requerimiento(id_requerimiento integer PRIMARY KEY, estado integer NOT NULL, baja_fecha timestamp);
CREATE FUNCTION compras.bloquear_requerimiento_y_detalles(p_req integer) RETURNS void LANGUAGE plpgsql AS $$
BEGIN
    PERFORM 1 FROM compras.requerimiento WHERE id_requerimiento = p_req FOR UPDATE;
END;
$$;
\ir ../../docs/sql/compras/20261204_orden_compra_externa.sql
INSERT INTO compras.requerimiento VALUES (1542,7,NULL);
INSERT INTO autorizaciones.reclamos_prestacionales VALUES (6000,NULL);
INSERT INTO compras.requerimiento_reclamo_prestacional VALUES (1542,6000,'VINCULADO',NULL);
INSERT INTO public.prestador VALUES (8,'30111111111','00',NULL);
INSERT INTO autorizaciones.reclamos_prestacionales_prestaciones VALUES (1,6000,NULL,54,2,12.25,'30-11111111-1','00',NULL);
DO $$
DECLARE r record;
BEGIN
    SELECT * INTO STRICT r FROM compras.renglones_rp_orden_externa(1542,6000,8);
    IF NOT r.misma_ficha OR r.medicamento <> 54 OR r.cantidad <> 2 OR r.unitario <> 12.25 THEN RAISE EXCEPTION 'RP incorrecto'; END IF;
    UPDATE autorizaciones.reclamos_prestacionales_prestaciones SET comprobante_cuit_sucursal='01';
    IF (SELECT misma_ficha FROM compras.renglones_rp_orden_externa(1542,6000,8)) IS NOT FALSE THEN RAISE EXCEPTION 'Sucursal ignorada'; END IF;
    IF EXISTS (SELECT 1 FROM compras.renglones_rp_orden_externa(1543,6000,8)) THEN RAISE EXCEPTION 'RP cruzado'; END IF;
END;
$$;
BEGIN;
INSERT INTO compras.orden_compra VALUES(25,1542,NULL);
SELECT compras.registrar_orden_externa(8227,25,6000,'Archivo original',repeat('a',64),'qa',NULL);
ROLLBACK;
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM compras.orden_compra) OR compras.consultar_orden_externa(8227,repeat('a',64)) <> 0 THEN
        RAISE EXCEPTION 'Rollback parcial';
    END IF;
END;
$$;
INSERT INTO compras.orden_compra VALUES(26,1542,NULL),(27,1542,NULL);
DO $$
BEGIN
    IF compras.registrar_orden_externa(8227,26,6000,'Archivo original',repeat('a',64),'qa','Verificado por Compras') <> 26 THEN RAISE EXCEPTION 'Alta fallida'; END IF;
    IF (SELECT motivo_revision FROM compras.orden_compra_externa WHERE numero_externo=8227) IS DISTINCT FROM 'Verificado por Compras' THEN RAISE EXCEPTION 'Revision sin auditar'; END IF;
    IF compras.consultar_orden_externa(8227,repeat('a',64)) <> 26 THEN RAISE EXCEPTION 'Reintento sin reconocer'; END IF;
    IF compras.consultar_orden_externa(8227,repeat('b',64)) <> -1 THEN RAISE EXCEPTION 'Conflicto sin detectar'; END IF;
    BEGIN
        PERFORM compras.registrar_orden_externa(8227,27,6000,'Otro origen',repeat('b',64),'qa',NULL);
        RAISE EXCEPTION 'Se duplico una OC externa';
    EXCEPTION WHEN unique_violation THEN NULL;
    END;
    IF (SELECT id_orden_compra FROM compras.referencia_orden_externa(8227)) <> 26 THEN RAISE EXCEPTION 'Consulta sin referencia'; END IF;
    UPDATE compras.orden_compra SET baja_fecha=now() WHERE id_orden_compra=26;
    IF compras.consultar_orden_externa(8227,repeat('a',64)) <> -2 OR
       (SELECT situacion FROM compras.referencia_orden_externa(8227)) <> 'Dada de baja' THEN RAISE EXCEPTION 'Baja sin informar'; END IF;
    IF compras.registrar_orden_externa(8228,27,6001,'RP ajeno',repeat('c',64),'qa',NULL) IS NOT NULL THEN RAISE EXCEPTION 'RP ajeno'; END IF;
END;
$$;
\echo CONCILIACION_OC_SQL_OK
-- Ninguna preparacion puede modificar el RP, autorizar por si sola o emitir una orden.
INSERT INTO compras.requerimiento VALUES (1601,4,NULL),(1602,6,NULL),(1603,7,NULL),(1604,4,NULL);
INSERT INTO autorizaciones.reclamos_prestacionales VALUES (6101,NULL),(6102,NULL),(6103,NULL),(6104,NULL),(6105,NULL);
INSERT INTO compras.requerimiento_reclamo_prestacional VALUES
    (1601,6101,'VINCULADO',NULL),(1602,6102,'VINCULADO',NULL),(1603,6103,'VINCULADO',NULL),(1604,6104,'VINCULADO',NULL);
CREATE FUNCTION pg_temp.preparar_oc(req integer, num integer, rp integer, huella varchar, usuario varchar)
RETURNS bigint LANGUAGE sql AS $$
    SELECT compras.preparar_orden_externa(req,num,rp,date '2026-12-01','Documento original',repeat(huella,64)::varchar,
           repeat('c',64)::varchar,'Seguimiento sin datos personales','N 33 x 2',24.50,0,'oc-original','1.0',usuario,NULL);
$$;
CREATE FUNCTION pg_temp.cambiar_oc(id bigint, req integer, operacion varchar, huella varchar, actor varchar, motivo varchar)
RETURNS bigint LANGUAGE sql AS $$
    SELECT compras.cambiar_preparacion_orden_externa(id,req,operacion,repeat(huella,64)::varchar,
                                                     repeat('c',64)::varchar,actor,motivo);
$$;
DO $$
DECLARE
    primera bigint;
    segunda bigint;
    otra bigint;
    p compras.orden_compra_externa_preparacion%ROWTYPE;
BEGIN
    primera := pg_temp.preparar_oc(1601,8301,6101,'a','operador');
    IF primera <= 0 OR pg_temp.preparar_oc(1601,8301,6101,'a','otro') IS DISTINCT FROM primera OR
        pg_temp.preparar_oc(1601,8302,6101,'b','otro') IS DISTINCT FROM 0::bigint OR
        pg_temp.preparar_oc(1602,8301,6102,'a','otro') IS DISTINCT FROM 0::bigint OR
        pg_temp.preparar_oc(1602,8302,6101,'a','otro') IS DISTINCT FROM 0::bigint OR
        pg_temp.preparar_oc(1603,8303,6103,'a','otro') IS DISTINCT FROM 0::bigint OR
        (SELECT count(*) FROM compras.orden_compra_externa_preparacion) <> 1 THEN
        RAISE EXCEPTION 'Idempotencia, reserva de numero o alcance de la preparacion incorrectos';
    END IF;
    IF (SELECT estado FROM compras.requerimiento WHERE id_requerimiento=1601) <> 4 OR
        EXISTS (SELECT 1 FROM compras.orden_compra WHERE id_requerimiento=1601) THEN
        RAISE EXCEPTION 'La preparacion modifico el expediente o emitio una orden';
    END IF;
    SELECT * INTO STRICT p FROM compras.consultar_preparacion_orden_externa(0,8301);
    IF p.id_preparacion <> primera OR p.usuario <> 'operador' OR p.confirmado_usr IS NOT NULL OR
        p.estado_preparacion <> 'PENDIENTE' OR p.total <> 24.50 OR p.version_original <> '1.0' OR
        EXISTS (SELECT 1 FROM compras.consultar_preparacion_orden_externa(0,0)) THEN
        RAISE EXCEPTION 'Lectura inicial o identidad del original incorrecta';
    END IF;
    IF pg_temp.cambiar_oc(primera,1601,'CONFIRMAR','a','autorizador',NULL) IS DISTINCT FROM 0::bigint OR
       pg_temp.cambiar_oc(primera,1601,'RETIRAR','a','operador',' ') IS DISTINCT FROM 0::bigint THEN
        RAISE EXCEPTION 'Confirmacion prematura o retiro inmotivado';
    END IF;
    UPDATE compras.requerimiento SET estado=7 WHERE id_requerimiento=1601;
    INSERT INTO compras.orden_compra VALUES (41,1601,NULL);
    IF compras.registrar_orden_externa(8301,41,6101,'Documento original',repeat('a',64),'operador',NULL) IS NOT NULL THEN
        RAISE EXCEPTION 'La autorizacion del expediente salteo la revision del original';
    END IF;
    DELETE FROM compras.orden_compra WHERE id_orden_compra=41;
    IF pg_temp.cambiar_oc(primera,1601,'CONFIRMAR','b','autorizador',NULL) IS DISTINCT FROM 0::bigint OR
       pg_temp.cambiar_oc(primera,1602,'CONFIRMAR','a','autorizador',NULL) IS DISTINCT FROM 0::bigint OR
       pg_temp.cambiar_oc(primera,1601,'CONFIRMAR','a','autorizador',NULL) IS DISTINCT FROM primera OR
       pg_temp.cambiar_oc(primera,1601,'CONFIRMAR','a','otro',NULL) IS DISTINCT FROM primera OR
       pg_temp.cambiar_oc(primera,1601,'REGISTRAR','a','operador',NULL) IS DISTINCT FROM 0::bigint THEN
        RAISE EXCEPTION 'Revision de usuario, expediente, huella o emision incorrecta';
    END IF;
    IF pg_temp.cambiar_oc(primera,1601,'RETIRAR','a','operador','Reemplazar original') IS DISTINCT FROM primera OR
       pg_temp.cambiar_oc(primera,1601,'RETIRAR','a','otro','Reemplazar original') IS DISTINCT FROM primera THEN
        RAISE EXCEPTION 'No se pudo retirar la preparacion';
    END IF;
    IF EXISTS (SELECT 1 FROM compras.consultar_preparacion_orden_externa(1601,0)) THEN
        RAISE EXCEPTION 'El retiro no libero el numero';
    END IF;
    SELECT * INTO STRICT p FROM compras.consultar_preparacion_orden_externa(1601,8311);
    IF p.estado_preparacion <> 'RETIRADA' OR p.confirmado_usr <> 'autorizador' OR p.retirado_usr <> 'operador'
       OR p.confirmado_fecha IS NULL OR p.retirado_fecha IS NULL OR p.motivo_retiro <> 'Reemplazar original' THEN
        RAISE EXCEPTION 'Se perdio el retiro, el motivo o la identidad de quien confirmo';
    END IF;
    INSERT INTO compras.orden_compra VALUES (42,1601,NULL);
    IF compras.registrar_orden_externa(8311,42,6101,'Documento original',repeat('b',64),'operador',NULL) IS NOT NULL THEN
        RAISE EXCEPTION 'Cambiar el numero tras retirar salteo la revision';
    END IF;
    DELETE FROM compras.orden_compra WHERE id_orden_compra=42;
    segunda := pg_temp.preparar_oc(1601,8311,6101,'b','operador');
    otra := pg_temp.preparar_oc(1602,8301,6102,'a','operador');
    IF segunda <= primera OR otra <= 0 OR
        pg_temp.cambiar_oc(primera,1601,'CONFIRMAR','a','autorizador',NULL) IS DISTINCT FROM 0::bigint OR
        pg_temp.cambiar_oc(segunda,1601,'CONFIRMAR','b','autorizador',NULL) IS DISTINCT FROM segunda THEN
        RAISE EXCEPTION 'La rectificacion no genero una revision independiente';
    END IF;
    INSERT INTO compras.orden_compra VALUES (43,1601,NULL);
    IF compras.registrar_orden_externa(8311,43,6101,'Original ajeno',repeat('a',64),'operador',NULL) IS NOT NULL OR
        compras.registrar_orden_externa(8311,43,6101,'Original ajeno',repeat('b',64),'operador',NULL) IS NOT NULL OR
        compras.registrar_orden_externa(8311,43,6101,'Documento original',repeat('b',64),'operador',NULL) IS DISTINCT FROM 43 OR
        pg_temp.cambiar_oc(segunda,1601,'REGISTRAR','b','otro',NULL) IS DISTINCT FROM segunda OR
        pg_temp.cambiar_oc(segunda,1601,'RETIRAR','b','operador','tarde') IS DISTINCT FROM 0::bigint THEN
        RAISE EXCEPTION 'Registro sin concordancia con la confirmacion, o retiro despues de emitir';
    END IF;
    SELECT * INTO STRICT p FROM compras.orden_compra_externa_preparacion WHERE id_preparacion=segunda;
    IF p.estado_preparacion <> 'REGISTRADA' OR p.registrado_usr <> 'operador' OR p.registrado_fecha IS NULL THEN
        RAISE EXCEPTION 'El registro de la OC perdio la autoria del primer intento';
    END IF;
    SELECT * INTO STRICT p FROM compras.historial_preparaciones_orden_externa(8301);
    IF p.id_preparacion <> primera OR p.estado_preparacion <> 'RETIRADA' OR p.retirado_usr <> 'operador'
       OR p.motivo_retiro <> 'Reemplazar original' OR p.retirado_fecha IS NULL THEN
        RAISE EXCEPTION 'Historial por numero perdio la rectificacion anterior';
    END IF;
    IF (SELECT id_preparacion FROM compras.historial_preparaciones_orden_externa(8311)) IS DISTINCT FROM segunda THEN
        RAISE EXCEPTION 'La preparacion registrada no aparece en el historial';
    END IF;
    -- Retirar tambien funciona despues de una baja de RP. Un ciclo nuevo autorizado puede registrar directamente.
    UPDATE compras.requerimiento_reclamo_prestacional SET baja_fecha=now() WHERE id_requerimiento=1602;
    IF pg_temp.cambiar_oc(otra,1602,'RETIRAR','a','operador','Cambio de RP') IS DISTINCT FROM otra THEN
        RAISE EXCEPTION 'No se pudo retirar el original del ciclo anterior';
    END IF;
    INSERT INTO compras.requerimiento_reclamo_prestacional VALUES (1602,6105,'VINCULADO',NULL);
    UPDATE compras.requerimiento SET estado=7 WHERE id_requerimiento=1602;
    INSERT INTO compras.orden_compra VALUES (44,1602,NULL);
    IF EXISTS (SELECT 1 FROM compras.consultar_preparacion_orden_externa(1602,8305)) OR
       compras.registrar_orden_externa(8305,44,6105,'Otro original',repeat('d',64),'operador',NULL) IS DISTINCT FROM 44 THEN
        RAISE EXCEPTION 'Una preparacion retirada en otro RP bloqueo la OC del ciclo nuevo';
    END IF;
END;
$$;
\echo PREPARACION_OC_SQL_OK
-- El retiro por readjudicacion solo se confirma junto al cambio real del ganador.
DO $caso$
DECLARE
    id bigint; nueva bigint;
    huella varchar := repeat('a',64);
BEGIN
    id := pg_temp.preparar_oc(1604,8314,6104,'a','abm');
    UPDATE compras.requerimiento SET estado=7 WHERE id_requerimiento=1604;
    IF pg_temp.cambiar_oc(id,1604,'CONFIRMAR','a','autorizador',NULL) IS DISTINCT FROM id THEN
        RAISE EXCEPTION 'Falta la preparacion confirmada';
    END IF;
    BEGIN
        IF compras.retirar_preparacion_por_cambio_adjudicado(1604,6104,'abm','Cambio A-B') IS DISTINCT FROM id THEN
            RAISE EXCEPTION 'No se retiro la preparacion esperada';
        END IF;
        RAISE SQLSTATE 'P4441';
    EXCEPTION WHEN SQLSTATE 'P4441' THEN NULL;
    END;
    IF (SELECT estado_preparacion FROM compras.consultar_preparacion_orden_externa(1604,0)) IS DISTINCT FROM 'CONFIRMADA' OR
        compras.retirar_preparacion_por_cambio_adjudicado(1604,6103,'abm','Otro RP') IS DISTINCT FROM 0::bigint THEN
        RAISE EXCEPTION 'Un cambio revertido o de otro ciclo retiro el original';
    END IF;
    IF compras.retirar_preparacion_por_cambio_adjudicado(1604,6104,'abm','Cambio A-B') IS DISTINCT FROM id OR
       compras.retirar_preparacion_por_cambio_adjudicado(1604,6104,'otro','Cambio B-A') IS DISTINCT FROM 0::bigint THEN
        RAISE EXCEPTION 'Retiro duplicado durante el cambio de prestador';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.historial_preparaciones_orden_externa(8314)
      WHERE id_preparacion=id AND estado_preparacion='RETIRADA' AND retirado_usr='abm' AND retirado_fecha IS NOT NULL
        AND motivo_retiro='Cambio de adjudicado: Cambio A-B') THEN RAISE EXCEPTION 'Falta el motivo historico del cambio'; END IF;
    INSERT INTO compras.orden_compra VALUES (45,1604,NULL);
    IF compras.registrar_orden_externa(8314,45,6104,'Documento original',huella,'abm',NULL) IS NOT NULL OR
       pg_temp.cambiar_oc(id,1604,'CONFIRMAR','a','autorizador',NULL) IS DISTINCT FROM 0::bigint THEN
        RAISE EXCEPTION 'Se reutilizo la revision retirada con la misma huella';
    END IF;
    DELETE FROM compras.orden_compra WHERE id_orden_compra=45;
    nueva:=pg_temp.preparar_oc(1604,8314,6104,'a','abm');
    IF nueva <= id OR (SELECT estado FROM compras.requerimiento WHERE id_requerimiento=1604) <> 7 THEN
        RAISE EXCEPTION 'Readjudicacion perdio autorizacion o no exigio nueva preparacion';
    END IF;
    SELECT estado_preparacion INTO STRICT huella FROM compras.consultar_preparacion_orden_externa(1604,0);
    IF huella <> 'PENDIENTE' THEN RAISE EXCEPTION 'El nuevo original requiere otra confirmacion'; END IF;
END;
$caso$;
\echo READJUDICACION_OC_PREPARADA_OK
