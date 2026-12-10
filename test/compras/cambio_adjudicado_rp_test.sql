\set ON_ERROR_STOP on
\encoding LATIN1
-- Esquema sintetico y contratos de los modulos vecinos del ensayo de reparacion de RP.
\ir adjudicado_rp_funciones_test.sql
ALTER TABLE compras.requerimiento ADD cargo_ospim integer DEFAULT 80, ADD surge boolean DEFAULT true;
ALTER TABLE compras.requerimiento_detalle ADD baja_por_adjudicacion boolean, ADD cantidad_solicitada integer,
    ADD baja_usr varchar, ADD codigo_nomenclador varchar;
ALTER TABLE compras.requerimiento_detalle ADD CONSTRAINT ck_cantidad_readjudicada CHECK (
    cantidad IS NOT NULL AND (cantidad_solicitada IS NULL OR cantidad_solicitada>0)
    AND (cantidad>0 OR (cantidad=0 AND cantidad_solicitada IS NOT NULL AND id_prestador>0
        AND precio_unitario_estimado=0 AND precio_total_estimado=0))
    AND (baja_por_adjudicacion IS NOT TRUE OR (cantidad=0 AND baja_fecha IS NOT NULL AND baja_usr IS NOT NULL)));
ALTER TABLE compras.orden_compra ADD fecha_email_proveedor timestamp,ADD email_proveedor_estado varchar;
ALTER TABLE compras.requerimiento_autorizacion_notificacion ADD estado_envio varchar,ADD fecha_resultado timestamp;
ALTER TABLE public.prestador ADD baja_fecha timestamp;
ALTER TABLE autorizaciones.reclamos_prestacionales_prestaciones ADD comprobante_nro varchar, ADD comprobante_tipo varchar,
    ADD comprobante_fecha date, ADD cargo_ospim numeric, ADD cargo_ps numeric, ADD cargo_imesa numeric DEFAULT 0,
    ADD reconocido_sss numeric,ADD comprobante_cantidad numeric, ADD comprobante_importe numeric,ADD comprobante_total numeric,
    ADD estado_aprobacion integer;
CREATE TABLE public.system_config(id varchar PRIMARY KEY,valor varchar);
CREATE TABLE compras.requerimiento_comparativa(id_comparativa integer PRIMARY KEY,id_requerimiento integer,id_prestador integer);
CREATE TABLE compras.requerimiento_comparativa_detalle(id_detalle integer PRIMARY KEY,id_comparativa integer,id_prestacion integer,
    cantidad integer,importe_unitario numeric);
CREATE TABLE public.liquidacion_reclamo_prestacional(id_reclamo_prestacional integer,id_reclamos_prestacional_prestaciones integer,baja_fecha timestamp);
CREATE TABLE public.reintegro_reclamo_prestacional(LIKE public.liquidacion_reclamo_prestacional);
CREATE TABLE public.reintegro_farmacia_reclamo_prestacional(LIKE public.liquidacion_reclamo_prestacional);
CREATE TABLE public.reintegro_odo_protesis_reclamo_prestacional(LIKE public.liquidacion_reclamo_prestacional);
CREATE OR REPLACE FUNCTION compras.listar_estados_requerimiento() RETURNS TABLE(id integer,descripcion varchar)
LANGUAGE sql AS $$ VALUES(40,'RECLAMO (RP)'::varchar),(41,'AUTORIZADO'::varchar),(42,'COTIZADO'::varchar) $$;
-- El circuito de OC se verifica en su prueba propia; este ensayo no crea una OC.
CREATE FUNCTION compras.impedimento_sustitucion_orden(integer,integer) RETURNS text LANGUAGE sql AS $$ SELECT NULL::text $$;
\ir ../../docs/sql/compras/20261204_cambio_adjudicado_rp.sql
\ir ../../docs/sql/compras/20261204_cambio_adjudicado_rp.sql

INSERT INTO public.prestador(id_prestador,cuit,sucursal,descripcion) VALUES(101,'20000000001','001','Anterior'),(102,'20000000002','002','Nuevo');
INSERT INTO compras.requerimiento(id_requerimiento,estado) VALUES(601,41),(602,42);
INSERT INTO autorizaciones.reclamos_prestacionales(id) VALUES(701);
INSERT INTO compras.requerimiento_reclamo_prestacional VALUES(601,701,'VINCULADO',NULL);
INSERT INTO compras.requerimiento_autorizacion_notificacion VALUES(601,'ENVIADO','2010-01-01');
INSERT INTO compras.requerimiento_detalle(id_detalle,id_requerimiento,tipo_item,id_prestacion,id_prestador,cantidad,precio_unitario_estimado,
    precio_total_estimado,codigo_nomenclador) VALUES(801,601,'NOMENCLADOR',11,101,1,10,10,'A'),(802,601,'NOMENCLADOR',12,101,2,10,20,'B'),
    (811,602,'NOMENCLADOR',11,101,1,5,5,'A'),(812,602,'NOMENCLADOR',12,101,2,5,10,'9999009');
INSERT INTO autorizaciones.reclamos_prestacionales_prestaciones(id,id_reclamo_prestacional,id_prestacion,cantidad,importe,comprobante_cuit,
    comprobante_cuit_sucursal,comprobante_tipo,comprobante_nro,comprobante_fecha,comprobante_cantidad,comprobante_importe,
    comprobante_total,estado_aprobacion,cargo_ospim,cargo_ps,reconocido_sss) VALUES
    (901,701,11,1,10,'20000000001','001','OTR','58277','2010-01-01',1,30,30,2,8,2,10),
    (902,701,12,2,10,'20000000001','001','OTR','58277','2010-01-01',1,30,30,2,16,4,20);
INSERT INTO compras.requerimiento_presupuesto VALUES(1001,601,102,1,919,NULL),(1002,602,102,1,920,NULL);
INSERT INTO compras.requerimiento_comparativa VALUES(1101,601,102),(1102,602,102);
INSERT INTO compras.requerimiento_comparativa_detalle VALUES(1,1101,11,2,6.55),(2,1101,12,3,9.14),(3,1102,11,3,4),(4,1102,12,1,0);

DO $casos$
DECLARE
    i record;
    filas integer;
BEGIN
    SELECT * INTO STRICT i FROM compras.impacto_cambio_adjudicado(601);
    IF NOT i.rp_vigente OR i.area_pendiente IS NOT NULL OR i.id_reclamo_prestacional<>701 OR i.estado_aviso<>'ENVIADO'
       OR i.consecuencia NOT LIKE '%ENVIADO%' OR i.huella_impacto IS NULL OR jsonb_array_length(i.valores_prestaciones)<>2 THEN RAISE EXCEPTION 'Impacto inicial incorrecto'; END IF;
    UPDATE autorizaciones.reclamos_prestacionales_prestaciones SET comprobante_tipo='FCP' WHERE id=901;
    IF (SELECT area_pendiente FROM compras.impacto_cambio_adjudicado(601)) IS DISTINCT FROM 'Liquidaciones/Reintegros' THEN
        RAISE EXCEPTION 'La factura identificada no quedo resguardada'; END IF;
    UPDATE autorizaciones.reclamos_prestacionales_prestaciones SET comprobante_tipo='OTR' WHERE id=901;
    IF coalesce(compras.impedimento_prestaciones_cambio(601,701,ARRAY[801,802],ARRAY[2,NULL]),'') NOT LIKE '%902%' THEN
        RAISE EXCEPTION 'Omitir una prestacion autorizada debe indicar su ID'; END IF;
    INSERT INTO autorizaciones.reclamos_prestacionales_prestaciones(id,id_reclamo_prestacional,id_prestacion) VALUES(903,701,11);
    IF coalesce(compras.impedimento_prestaciones_cambio(601,701,ARRAY[801,802],ARRAY[2,3]),'') NOT LIKE '%801%' THEN
        RAISE EXCEPTION 'No se rechazo una correspondencia clinica ambigua'; END IF;
    DELETE FROM autorizaciones.reclamos_prestacionales_prestaciones WHERE id=903;
    INSERT INTO compras.imputacion_prueba VALUES(701);
    BEGIN
        PERFORM compras.aplicar_cambio_adjudicado_rp(601,701,101,102,1001,ARRAY[801,802],ARRAY[2,3],ARRAY[6.55,9.14],'abm');
        RAISE EXCEPTION 'La imputacion permitio una escritura' USING ERRCODE='P0999';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE '%imputacion%' THEN RAISE; END IF;
    END;
    DELETE FROM compras.imputacion_prueba WHERE id_rp=701;
    UPDATE autorizaciones.reclamos_prestacionales_prestaciones SET cargo_ospim=4,cargo_ps=2,cargo_imesa=3,reconocido_sss=0 WHERE id=901;
    IF coalesce(compras.impedimento_prestaciones_cambio(601,701,ARRAY[801,802],ARRAY[2,3]),'') NOT LIKE '%901%IMESA 3%' THEN
        RAISE EXCEPTION 'El reparto manual que no concilia no se derivo con sus importes'; END IF;
    UPDATE autorizaciones.reclamos_prestacionales_prestaciones SET cargo_ospim=5,cargo_ps=3,cargo_imesa=2,reconocido_sss=0 WHERE id=901;
    filas:=compras.aplicar_cambio_adjudicado_rp(601,701,101,102,1001,ARRAY[801,802],ARRAY[2,3],ARRAY[6.55,9.14],'abm');
    IF filas<>2 OR (SELECT count(*) FROM autorizaciones.reclamos_prestacionales_prestaciones WHERE id_reclamo_prestacional=701
            AND comprobante_nro='58277' AND comprobante_fecha='2010-01-01' AND comprobante_cuit='20000000002'
            AND comprobante_cuit_sucursal='002' AND comprobante_total=40.52 AND comprobante_importe=40.52 AND comprobante_cantidad=1
            AND estado_aprobacion=2 AND baja_fecha IS NULL)<>2
       OR NOT EXISTS (SELECT 1 FROM autorizaciones.reclamos_prestacionales_prestaciones WHERE id=901
            AND cantidad=2 AND importe=6.55 AND cargo_ospim=6.55 AND cargo_ps=3.93 AND cargo_imesa=2.62 AND reconocido_sss=0)
       OR NOT EXISTS (SELECT 1 FROM autorizaciones.reclamos_prestacionales_prestaciones WHERE id=902
            AND cantidad=3 AND importe=9.14 AND cargo_ospim=21.94 AND cargo_ps=5.48 AND reconocido_sss=27.42)
       OR NOT EXISTS (SELECT 1 FROM compras.requerimiento WHERE id_requerimiento=601 AND estado=41)
       OR NOT EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento=601
            AND estado='VINCULADO' AND id_reclamo_prestacional=701 AND baja_fecha IS NULL)
       OR (SELECT count(*) FROM compras.requerimiento_detalle WHERE id_requerimiento=601 AND id_prestador=102 AND baja_fecha IS NULL)<>2 THEN
        RAISE EXCEPTION 'La readjudicacion perdio identidad, cargos, comprobante, estado o totales'; END IF;
    filas:=compras.aplicar_cambio_adjudicado_rp(602,0,101,102,1002,ARRAY[811,812],ARRAY[3,NULL],ARRAY[4,NULL]::numeric[],'abm');
    IF filas<>2 OR NOT EXISTS (SELECT 1 FROM compras.requerimiento_detalle WHERE id_detalle=812 AND baja_por_adjudicacion
                               AND id_prestador=102 AND cantidad_solicitada=2 AND cantidad=0 AND precio_total_estimado=0) THEN
        RAISE EXCEPTION 'La nueva oferta pre-RP no conserva el flete omitido a cero'; END IF;
END;
$casos$;
