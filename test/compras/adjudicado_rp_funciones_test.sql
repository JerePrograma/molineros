\set ON_ERROR_STOP on
-- Ejecutar con psql -f en una base de prueba desechable, inicialmente vacia.
DO $test$
BEGIN
    IF current_database() NOT LIKE 'compras_test_adjudicado%'
       OR EXISTS (SELECT 1 FROM pg_namespace WHERE nspname IN ('compras', 'autorizaciones'))
       OR to_regclass('public.prestador') IS NOT NULL THEN
        RAISE EXCEPTION 'La prueba requiere una base compras_test_adjudicado* vacia';
    END IF;
END;
$test$;
CREATE SCHEMA compras;
CREATE SCHEMA autorizaciones;
CREATE TABLE compras.requerimiento (id_requerimiento integer PRIMARY KEY, estado integer, baja_fecha timestamp);
CREATE TABLE compras.requerimiento_detalle (
    id_detalle integer PRIMARY KEY, id_requerimiento integer, tipo_item varchar, id_prestacion integer,
    id_medicamento integer, id_prestador integer, cantidad integer, precio_unitario_estimado numeric,
    precio_total_estimado numeric, baja_fecha timestamp, modi_usr varchar, modi_fecha timestamp);
CREATE TABLE compras.requerimiento_reclamo_prestacional (
    id_requerimiento integer, id_reclamo_prestacional integer, estado varchar, baja_fecha timestamp);
CREATE TABLE compras.requerimiento_presupuesto (id_requerimiento_presupuesto integer PRIMARY KEY,
    id_requerimiento integer, id_prestador integer, tipo_documento integer, dl_file_entry_id bigint, baja_fecha timestamp);
CREATE TABLE public.prestador (id_prestador integer PRIMARY KEY, cuit varchar, sucursal varchar, descripcion varchar);
CREATE TABLE compras.requerimiento_cotizacion_prestador (id_requerimiento integer,id_prestador integer,estado_envio varchar);
CREATE TABLE autorizaciones.reclamos_prestacionales (id integer PRIMARY KEY, baja_fecha timestamp);
CREATE TABLE autorizaciones.reclamos_prestacionales_prestaciones (
    id integer PRIMARY KEY, id_reclamo_prestacional integer, id_prestacion integer, id_medicamento integer,
    cantidad double precision, importe double precision, comprobante_cuit varchar, comprobante_cuit_sucursal varchar,
    baja_fecha timestamp);
CREATE TABLE compras.orden_compra (id_orden_compra integer PRIMARY KEY, id_requerimiento integer, baja_fecha timestamp);
CREATE TABLE compras.requerimiento_autorizacion_notificacion (id_requerimiento integer);
CREATE TABLE compras.requerimiento_reclamo_prestacional_historial
    (id_requerimiento integer, id_reclamo_prestacional integer, adjudicacion_anterior jsonb);
CREATE TABLE compras.orden_compra_reapertura
    (id_orden_compra integer, id_reclamo_prestacional integer, notificacion_autorizacion jsonb);
CREATE TABLE compras.imputacion_prueba (id_rp integer);
-- Dependencias de los modulos vecinos. Las tres funciones bajo prueba se importan de la migracion.
CREATE FUNCTION compras.listar_estados_requerimiento() RETURNS TABLE(id integer, descripcion varchar)
LANGUAGE sql AS $$ VALUES (40, 'RECLAMO (RP)'::varchar) $$;
CREATE FUNCTION compras.tiene_imputacion_financiera_rp(rp integer) RETURNS boolean
LANGUAGE sql AS $$ SELECT EXISTS (SELECT 1 FROM compras.imputacion_prueba WHERE id_rp = rp) $$;
CREATE FUNCTION compras.bloquear_requerimiento_reclamo_prestacional(req integer) RETURNS boolean
LANGUAGE plpgsql AS $$ BEGIN PERFORM pg_advisory_xact_lock(5391184,req); RETURN true; END $$;
CREATE FUNCTION compras.bloquear_documentos_autorizacion(req integer) RETURNS void
LANGUAGE plpgsql AS $$ BEGIN PERFORM 1 FROM compras.requerimiento_presupuesto
                       WHERE id_requerimiento=req ORDER BY id_requerimiento_presupuesto FOR UPDATE; END $$;
\ir ../../docs/sql/compras/20261203_reparar_adjudicado_rp.sql
\ir ../../docs/sql/compras/20261203_reparar_adjudicado_rp.sql

BEGIN;
INSERT INTO public.prestador VALUES (8,'CUIT-A',NULL),(9,'CUIT-B','002');
INSERT INTO compras.requerimiento VALUES (1,40,NULL);
INSERT INTO compras.requerimiento_reclamo_prestacional VALUES (1,3,'VINCULADO',NULL);
INSERT INTO autorizaciones.reclamos_prestacionales VALUES (3,NULL);
INSERT INTO compras.requerimiento_presupuesto VALUES (5,1,8,1,105,NULL),(6,1,9,1,106,NULL);
INSERT INTO compras.requerimiento_detalle VALUES
    (11,1,'NOMENCLADOR',44,NULL,NULL,3,5.75,17.25,NULL,NULL,NULL),
    (12,1,'NOMENCLADOR',55,NULL,8,1,0,0,NULL,NULL,NULL);
INSERT INTO autorizaciones.reclamos_prestacionales_prestaciones VALUES
    (21,3,44,0,3,5.75,'CUIT-A','000',NULL),(22,3,55,0,1,0,'CUIT-A','000',NULL);

CREATE FUNCTION pg_temp.es(caso text, observado integer, esperado integer) RETURNS void
LANGUAGE plpgsql AS $test$
BEGIN
    IF observado IS DISTINCT FROM esperado THEN
        RAISE EXCEPTION '%: esperado %, obtenido %', caso, esperado, observado;
    END IF;
END;
$test$;

SELECT pg_temp.es('CUIT unico y sucursal inicial', compras.presupuesto_coincidente_rp(1,3,'000'), 5);
INSERT INTO public.prestador VALUES (10,'CUIT-A','001');
SELECT pg_temp.es('CUIT sin sucursal ambiguo', compras.presupuesto_coincidente_rp(1,3,'000'), NULL);
DELETE FROM public.prestador WHERE id_prestador=10;
SELECT pg_temp.es('Sucursal distinta de la inicial', compras.presupuesto_coincidente_rp(1,3,'999'), NULL);
UPDATE public.prestador SET sucursal='001' WHERE id_prestador=8;
SELECT pg_temp.es('Sucursal informada distinta tiene prioridad', compras.presupuesto_coincidente_rp(1,3,'000'), NULL);
UPDATE public.prestador SET sucursal='000' WHERE id_prestador=8;

UPDATE compras.requerimiento_detalle SET tipo_item='MEDICAMENTO',id_medicamento=44,id_prestacion=NULL WHERE id_detalle=11;
SELECT pg_temp.es('Mismo numero en otro catalogo', compras.presupuesto_coincidente_rp(1,3,'000'), NULL);
UPDATE autorizaciones.reclamos_prestacionales_prestaciones SET id_medicamento=44,id_prestacion=0 WHERE id=21;
SELECT pg_temp.es('Medicamento historico inequívoco', compras.presupuesto_coincidente_rp(1,3,'000'), 5);
UPDATE autorizaciones.reclamos_prestacionales_prestaciones SET id_medicamento=0,id_prestacion=99 WHERE id=21;
UPDATE compras.requerimiento_detalle SET tipo_item='NOMENCLADOR',id_prestacion=44,id_medicamento=NULL WHERE id_detalle=11;
SELECT pg_temp.es('Codigo generico no equivale por total', compras.presupuesto_coincidente_rp(1,3,'000'), NULL);
UPDATE autorizaciones.reclamos_prestacionales_prestaciones SET id_prestacion=44, cantidad=1, importe=17.25 WHERE id=21;
SELECT pg_temp.es('Total igual con unidades distintas', compras.presupuesto_coincidente_rp(1,3,'000'), NULL);
UPDATE autorizaciones.reclamos_prestacionales_prestaciones SET cantidad=3,importe=5.75 WHERE id=21;
INSERT INTO autorizaciones.reclamos_prestacionales_prestaciones VALUES (23,3,55,0,1,0,'CUIT-A','000',NULL);
SELECT pg_temp.es('Renglon duplicado a cero en RP', compras.presupuesto_coincidente_rp(1,3,'000'), NULL);
DELETE FROM autorizaciones.reclamos_prestacionales_prestaciones WHERE id=23;
UPDATE compras.requerimiento_detalle SET precio_unitario_estimado=NULL WHERE id_detalle=12;
SELECT pg_temp.es('No informado se distingue de un cero', compras.presupuesto_coincidente_rp(1,3,'000'), NULL);
UPDATE compras.requerimiento_detalle SET precio_unitario_estimado=0 WHERE id_detalle=12;
INSERT INTO compras.requerimiento_presupuesto VALUES (7,1,8,1,107,NULL);
SELECT pg_temp.es('Dos presupuestos del mismo proveedor', compras.presupuesto_coincidente_rp(1,3,'000'), NULL);
DELETE FROM compras.requerimiento_presupuesto WHERE id_requerimiento_presupuesto=7;
UPDATE compras.requerimiento_detalle SET id_prestador=9 WHERE id_detalle=12;
SELECT pg_temp.es('Ganador previo contradictorio', compras.reparar_adjudicado_rp(1,3,5,'qa','000'), 0);
UPDATE compras.requerimiento_detalle SET id_prestador=8 WHERE id_detalle=12;
UPDATE compras.requerimiento SET estado=60;
SELECT pg_temp.es('Estado posterior protegido', compras.reparar_adjudicado_rp(1,3,5,'qa','000'), 0);
UPDATE compras.requerimiento SET estado=40;

INSERT INTO compras.imputacion_prueba VALUES (3);
SELECT pg_temp.es('Imputacion no impide un cotejo documental', compras.presupuesto_coincidente_rp(1,3,'000'), 5);
SELECT pg_temp.es('Imputacion protegida al reparar', compras.presupuesto_reparable_adjudicado_rp(1,3,'000'), -3);
SELECT pg_temp.es('Imputacion impide escritura', compras.reparar_adjudicado_rp(1,3,5,'qa','000'), 0);
DELETE FROM compras.imputacion_prueba;
INSERT INTO compras.orden_compra VALUES (10,1,NULL);
SELECT pg_temp.es('OC vigente', compras.presupuesto_reparable_adjudicado_rp(1,3,'000'), -2);
UPDATE compras.orden_compra SET baja_fecha=now();
INSERT INTO compras.orden_compra_reapertura VALUES (10,3,'{"estado_envio":"ENVIADO"}');
SELECT pg_temp.es('Aviso del mismo RP archivado por OC', compras.presupuesto_reparable_adjudicado_rp(1,3,'000'), -1);
UPDATE compras.orden_compra_reapertura SET id_reclamo_prestacional=7;
INSERT INTO compras.requerimiento_reclamo_prestacional_historial VALUES (1,3,'{"notificacion_autorizacion":{}}');
SELECT pg_temp.es('Aviso del mismo RP archivado por RP', compras.presupuesto_reparable_adjudicado_rp(1,3,'000'), -1);
UPDATE compras.requerimiento_reclamo_prestacional_historial SET id_reclamo_prestacional=7;
SELECT pg_temp.es('Avisos archivados de otro ciclo', compras.presupuesto_reparable_adjudicado_rp(1,3,'000'), 5);
INSERT INTO compras.requerimiento_autorizacion_notificacion VALUES (1);
SELECT pg_temp.es('Aviso actual o incierto', compras.reparar_adjudicado_rp(1,3,5,'qa','000'), 0);
DELETE FROM compras.requerimiento_autorizacion_notificacion;

SELECT pg_temp.es('RP de otro expediente', compras.reparar_adjudicado_rp(1,7,5,'qa','000'), 0);
SELECT pg_temp.es('Oferta de otro proveedor', compras.reparar_adjudicado_rp(1,3,6,'qa','000'), 0);
SELECT pg_temp.es('Usuario ausente', compras.reparar_adjudicado_rp(1,3,5,' ','000'), 0);
SELECT pg_temp.es('Reparar solo la referencia vacia', compras.reparar_adjudicado_rp(1,3,5,'qa','000'), 1);
SELECT pg_temp.es('Reintento sin cambios', compras.reparar_adjudicado_rp(1,3,5,'qa','000'), 0);
SELECT pg_temp.es('Se preservan renglones y auditoria previa',
    (SELECT count(*)::integer FROM compras.requerimiento_detalle
     WHERE id_prestador=8 AND ((id_detalle=11 AND cantidad=3 AND precio_unitario_estimado=5.75
               AND precio_total_estimado=17.25 AND modi_usr='qa' AND modi_fecha IS NOT NULL)
       OR (id_detalle=12 AND cantidad=1 AND precio_unitario_estimado=0 AND precio_total_estimado=0
               AND modi_usr IS NULL AND modi_fecha IS NULL))),2);
SELECT pg_temp.es('Estado original', (SELECT estado FROM compras.requerimiento WHERE id_requerimiento=1), 40);
SELECT pg_temp.es('RP y presupuesto siguen dando el ganador documentado', compras.presupuesto_coincidente_rp(1,3,'000'), 5);

-- La reposicion incorpora exclusivamente fuentes; la seleccion por RP no requiere imputacion libre.
SELECT pg_temp.es('No se reemplaza el presupuesto activo del proveedor del RP',
    (SELECT count(*)::integer FROM compras.prestadores_recuperacion_presupuesto_rp(1,3,'000')),0);
UPDATE compras.requerimiento_presupuesto SET baja_fecha=now() WHERE id_requerimiento_presupuesto IN (5,6);
INSERT INTO compras.imputacion_prueba VALUES (3);
SELECT pg_temp.es('Sin invitacion, CUIT y sucursal unicos habilitan la fuente aun con imputacion',
    (SELECT id_prestador FROM compras.prestadores_recuperacion_presupuesto_rp(1,3,'000')),8);
INSERT INTO public.prestador VALUES (10,'CUIT-C','010','No invitado');
INSERT INTO compras.requerimiento_cotizacion_prestador VALUES (1,9,'ERROR'),(2,10,'ENVIADO');
SELECT pg_temp.es('Se excluyen el envio fallido y una invitacion de otro requerimiento',
    (SELECT count(*)::integer FROM compras.prestadores_recuperacion_presupuesto_rp(1,3,'000')),1);
UPDATE compras.requerimiento_cotizacion_prestador SET estado_envio='ENVIADO' WHERE id_requerimiento=1;
SELECT pg_temp.es('Tambien puede recuperarse el original de otro proveedor invitado en ese expediente',
    (SELECT count(*)::integer FROM compras.prestadores_recuperacion_presupuesto_rp(1,3,'000')),2);
UPDATE public.prestador SET sucursal=NULL WHERE id_prestador=8;
INSERT INTO public.prestador VALUES (11,'CUIT-A','001','Sucursal alternativa');
SELECT pg_temp.es('Un CUIT ambiguo no habilita el proveedor del RP',
    (SELECT id_prestador FROM compras.prestadores_recuperacion_presupuesto_rp(1,3,'000')),9);
SELECT pg_temp.es('Un RP ajeno no autoriza incorporar una fuente',
    (SELECT count(*)::integer FROM compras.prestadores_recuperacion_presupuesto_rp(1,7,'000')),0);
INSERT INTO compras.requerimiento_autorizacion_notificacion VALUES (1);
SELECT pg_temp.es('Un aviso impide incorporar nuevas fuentes',
    (SELECT count(*)::integer FROM compras.prestadores_recuperacion_presupuesto_rp(1,3,'000')),0);
DELETE FROM compras.requerimiento_autorizacion_notificacion;
UPDATE compras.orden_compra SET baja_fecha=NULL WHERE id_orden_compra=10;
SELECT pg_temp.es('Una OC vigente impide incorporar nuevas fuentes',
    (SELECT count(*)::integer FROM compras.prestadores_recuperacion_presupuesto_rp(1,3,'000')),0);
UPDATE compras.orden_compra SET baja_fecha=now() WHERE id_orden_compra=10;
UPDATE compras.orden_compra_reapertura SET id_reclamo_prestacional=3;
SELECT pg_temp.es('Un aviso archivado en el mismo RP protege el historial',
    (SELECT count(*)::integer FROM compras.prestadores_recuperacion_presupuesto_rp(1,3,'000')),0);
ROLLBACK;
