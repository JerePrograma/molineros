-- Fixture aislada: los roles, Document Library y el circuito de OC tienen ensayos separados.
-- Aqui se usan las funciones reales de cambio de empresa y se controlan las dependencias previas.
\set ON_ERROR_STOP on
DO $$ BEGIN
    IF current_database() NOT LIKE 'compras_cambio_empresa_test_%' OR to_regnamespace('compras') IS NOT NULL THEN
        RAISE EXCEPTION 'Se requiere una base sintetica vacia para cambio de empresa.';
    END IF;
END $$;
CREATE SCHEMA compras;
CREATE TABLE compras.requerimiento(id_requerimiento integer PRIMARY KEY,estado integer,area varchar,rp integer);
CREATE TABLE compras.requerimiento_presupuesto(id_requerimiento_presupuesto integer PRIMARY KEY,id_requerimiento integer,
    tipo_documento integer,empresa_adjudicada boolean,empresa_cuit varchar,empresa_sucursal varchar,descripcion_empresa varchar,
    dl_file_entry_id bigint,baja_fecha timestamp);
CREATE TABLE compras.requerimiento_detalle(id_detalle integer PRIMARY KEY,id_requerimiento integer,cantidad integer,
    precio_unitario_estimado numeric,precio_total_estimado numeric,descripcion_nomenclador varchar,baja_fecha timestamp,modi_usr varchar,modi_fecha timestamp);
CREATE TABLE compras.orden_compra(id_orden_compra integer PRIMARY KEY,id_requerimiento integer,version_edicion integer,baja_fecha timestamp);
CREATE TABLE compras.orden_compra_detalle(id_orden_compra integer,id_requerimiento_detalle integer,cantidad numeric,precio_unitario numeric);
CREATE TABLE compras.orden_compra_sustitucion(id_orden_anterior integer PRIMARY KEY,id_orden_nueva integer);
CREATE TABLE compras.requerimiento_cambio_adjudicado(id_requerimiento integer,situacion varchar,area_pendiente varchar);
CREATE FUNCTION compras.impacto_cambio_adjudicado(integer)
RETURNS TABLE(id_orden_compra integer,area_pendiente varchar,consecuencia varchar,id_reclamo_prestacional integer,huella_impacto text)
LANGUAGE sql AS $$ SELECT o.id_orden_compra,r.area,coalesce(r.area,'Revisar')::varchar,r.rp,
              md5(row(r.estado,r.area,r.rp,o.id_orden_compra,o.version_edicion)::text)
    FROM compras.requerimiento r LEFT JOIN compras.orden_compra o ON o.id_requerimiento=r.id_requerimiento AND o.baja_fecha IS NULL
    WHERE r.id_requerimiento=$1 $$;
CREATE FUNCTION compras.bloquear_impacto_cambio_adjudicado(integer) RETURNS boolean LANGUAGE plpgsql AS $$
BEGIN PERFORM 1 FROM compras.requerimiento WHERE id_requerimiento=$1 FOR UPDATE; RETURN FOUND; END $$;
CREATE FUNCTION compras.quitar_adjudicacion_empresas(integer) RETURNS integer LANGUAGE sql AS $$
    WITH r AS (UPDATE compras.requerimiento_presupuesto SET empresa_adjudicada=false WHERE id_requerimiento=$1 AND empresa_adjudicada RETURNING 1) SELECT count(*)::integer FROM r $$;
CREATE FUNCTION compras.marcar_cotizacion_empresa(integer,integer) RETURNS integer LANGUAGE sql AS $$
    WITH r AS (UPDATE compras.requerimiento_presupuesto SET empresa_adjudicada=true WHERE id_requerimiento_presupuesto=$1 AND id_requerimiento=$2 AND baja_fecha IS NULL RETURNING 1) SELECT count(*)::integer FROM r $$;
\ir ../../docs/sql/compras/20261204_cambio_empresa_adjudicada.sql
\ir ../../docs/sql/compras/20261204_cambio_empresa_adjudicada.sql
INSERT INTO compras.requerimiento VALUES(401,7,NULL,NULL),(402,7,NULL,NULL),(403,7,'Liquidaciones',NULL);
INSERT INTO compras.requerimiento_presupuesto
SELECT 10*r.id_requerimiento+n,r.id_requerimiento,3,n=1,'3012345678'||n,'1','Empresa '||n,100+n,NULL
 FROM compras.requerimiento r CROSS JOIN generate_series(1,3) n;
INSERT INTO compras.requerimiento_detalle VALUES (10,401,2,5,10,'Producto',NULL,NULL,NULL),(20,401,1,NULL,NULL,'Envio',NULL,NULL,NULL),
(30,402,3,11,33,'Herramienta',NULL,NULL,NULL),(40,403,1,15,15,'Repuesto',NULL,NULL,NULL);

ALTER TABLE compras.requerimiento_detalle ADD COLUMN tipo_item varchar, ADD COLUMN nombre_medicamento varchar, ADD COLUMN observaciones varchar;
UPDATE compras.requerimiento_detalle SET tipo_item='MEDICAMENTO', nombre_medicamento='Presentacion confirmada', observaciones='Nota interna' WHERE id_detalle=10;
UPDATE compras.requerimiento_detalle SET tipo_item='OBSERVACION', descripcion_nomenclador=NULL, observaciones='Envio por expreso' WHERE id_detalle=20;

DO $casos$
DECLARE v record; s record; otro record; folio integer; invalido boolean; original integer;
BEGIN
    IF (SELECT descripcion FROM compras.renglones_precio_cambio_empresa(401,NULL) WHERE id_detalle=10) IS DISTINCT FROM 'Presentacion confirmada'
       OR (SELECT descripcion FROM compras.renglones_precio_cambio_empresa(401,NULL) WHERE id_detalle=20) IS DISTINCT FROM 'Envio por expreso' THEN
        RAISE EXCEPTION 'Descripcion incorrecta para medicamento o renglon libre';
    END IF;
    SELECT * INTO v FROM compras.previsualizar_cambio_empresa(401,4012);
    IF v.id_anterior<>4011 OR v.area IS NOT NULL OR v.id_orden<>0 THEN RAISE EXCEPTION 'Vista previa incorrecta'; END IF;
    BEGIN
        PERFORM * FROM compras.iniciar_cambio_empresa(401,4012,v.revision,'1',repeat('a',64),'abm','verificado',ARRAY[10,30],ARRAY[12.5,5]);
        RAISE EXCEPTION 'ACEPTO_DETALLE_AJENO';
    EXCEPTION WHEN others THEN IF SQLERRM='ACEPTO_DETALLE_AJENO' OR SQLERRM NOT LIKE '%renglon vigente%' THEN RAISE; END IF; END;
    BEGIN
        PERFORM * FROM compras.iniciar_cambio_empresa(401,4012,v.revision,'1',repeat('a',64),'abm','verificado',ARRAY[10,10],ARRAY[12.5,5]);
        RAISE EXCEPTION 'ACEPTO_DUPLICADO';
    EXCEPTION WHEN others THEN IF SQLERRM='ACEPTO_DUPLICADO' OR SQLERRM NOT LIKE 'Revise el motivo%' THEN RAISE; END IF; END;
    UPDATE compras.requerimiento_detalle SET cantidad=3 WHERE id_detalle=10;
    BEGIN
        PERFORM * FROM compras.iniciar_cambio_empresa(401,4012,v.revision,'1',repeat('a',64),'abm','verificado',ARRAY[20,10],ARRAY[0,12.5]);
        RAISE EXCEPTION 'ACEPTO_VERSION_VIEJA';
    EXCEPTION WHEN others THEN IF SQLERRM='ACEPTO_VERSION_VIEJA' OR SQLERRM NOT LIKE 'La adjudicacion%' THEN RAISE; END IF; END;
    SELECT * INTO v FROM compras.previsualizar_cambio_empresa(401,4012);
    SELECT * INTO s FROM compras.iniciar_cambio_empresa(401,4012,v.revision,'1',repeat('a',64),'abm','verificado',ARRAY[20,10],ARRAY[0,12.5]);
    IF s.situacion<>'EN_CURSO' THEN RAISE EXCEPTION 'No inicia cambio directo'; END IF;
    PERFORM compras.aplicar_cambio_empresa(401,s.id_solicitud,'abm');
    PERFORM compras.finalizar_cambio_empresa(401,s.id_solicitud,0,'abm');
    SELECT * INTO otro FROM compras.iniciar_cambio_empresa(401,4012,v.revision,'1',repeat('a',64),'abm','verificado',ARRAY[10,20],ARRAY[12.5,0]);
    IF otro.id_solicitud<>s.id_solicitud OR otro.situacion<>'APLICADA' OR (SELECT estado FROM compras.requerimiento WHERE id_requerimiento=401)<>7
       OR NOT (SELECT empresa_adjudicada FROM compras.requerimiento_presupuesto WHERE id_requerimiento_presupuesto=4012)
       OR (SELECT precio_total_estimado FROM compras.requerimiento_detalle WHERE id_detalle=10)<>37.50
       OR (SELECT precio_total_estimado FROM compras.requerimiento_detalle WHERE id_detalle=20)<>0
       OR NOT EXISTS (SELECT 1 FROM compras.historial_cambio_empresa(401) h WHERE h.total_anterior IS NULL AND h.total_nuevo=37.50
                AND h.cuit_anterior<>h.cuit_nuevo AND h.sha_pdf=repeat('a',64)) THEN RAISE EXCEPTION 'Resultado o historial incorrectos'; END IF;

    SELECT * INTO v FROM compras.previsualizar_cambio_empresa(403,4032);
    SELECT * INTO s FROM compras.iniciar_cambio_empresa(403,4032,v.revision,'2',repeat('b',64),'operador','Factura',ARRAY[40],ARRAY[16]);
    folio:=s.id_solicitud;
    IF s.situacion<>'PENDIENTE' OR NOT EXISTS(SELECT 1 FROM compras.pendientes_cambio_adjudicado(ARRAY[403]) WHERE area_pendiente='Liquidaciones')
       OR (SELECT precio_total_estimado FROM compras.requerimiento_detalle WHERE id_detalle=40)<>15 THEN RAISE EXCEPTION 'Se aplico una pendiente'; END IF;
    UPDATE compras.requerimiento SET area=NULL WHERE id_requerimiento=403;
    SELECT * INTO v FROM compras.previsualizar_cambio_empresa(403,4032);
    SELECT * INTO s FROM compras.iniciar_cambio_empresa(403,4032,v.revision,'2',repeat('b',64),'operador','Liquidacion liberada',ARRAY[40],ARRAY[16]);
    IF s.id_solicitud<>folio OR s.situacion<>'EN_CURSO' THEN RAISE EXCEPTION 'Retoma incorrecta'; END IF;
    PERFORM compras.aplicar_cambio_empresa(403,folio,'operador');
    PERFORM compras.finalizar_cambio_empresa(403,folio,0,'operador');
    IF NOT EXISTS (SELECT 1 FROM compras.historial_cambio_empresa(403) WHERE area_inicial='Liquidaciones' AND situacion='APLICADA')
        OR EXISTS (SELECT 1 FROM compras.pendientes_cambio_adjudicado(ARRAY[403])) THEN RAISE EXCEPTION 'Se perdio el motivo del pendiente'; END IF;

    INSERT INTO compras.orden_compra VALUES(7001,402,3,NULL);
    INSERT INTO compras.orden_compra_detalle VALUES(7001,30,3,14);
    IF (SELECT unitario_anterior FROM compras.renglones_precio_cambio_empresa(402,NULL)) IS DISTINCT FROM 14::numeric THEN RAISE EXCEPTION 'La vista no usa el precio de la OC'; END IF;
    SELECT * INTO v FROM compras.previsualizar_cambio_empresa(402,4022);
    BEGIN
        SELECT * INTO s FROM compras.iniciar_cambio_empresa(402,4022,v.revision,'1',repeat('c',64),'abm','Cambiar OC',ARRAY[30],ARRAY[18]);
        PERFORM compras.aplicar_cambio_empresa(402,s.id_solicitud,'abm');
        RAISE EXCEPTION 'ACEPTO_SIN_SNAPSHOT';
    EXCEPTION WHEN others THEN IF SQLERRM='ACEPTO_SIN_SNAPSHOT' OR SQLERRM NOT LIKE 'La preparacion%' THEN RAISE; END IF; END;
    BEGIN
        SELECT * INTO s FROM compras.iniciar_cambio_empresa(402,4022,v.revision,'1',repeat('c',64),'abm','Cambiar OC',ARRAY[30],ARRAY[18]);
        SET CONSTRAINTS ALL IMMEDIATE;
        RAISE EXCEPTION 'ACEPTO_CAMBIO_INCOMPLETO';
    EXCEPTION WHEN others THEN IF SQLERRM='ACEPTO_CAMBIO_INCOMPLETO' OR SQLERRM NOT LIKE 'Falta completar%' THEN RAISE; END IF; END;
    IF EXISTS(SELECT 1 FROM compras.historial_cambio_empresa(402)) THEN RAISE EXCEPTION 'Sin rollback'; END IF;
END;
$casos$;
SELECT 'CAMBIO_EMPRESA_ADJUDICADA_OK';
