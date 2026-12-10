\set ON_ERROR_STOP on
\encoding LATIN1
-- Base vacia desechable compras_test_adjudicado*. Reutiliza el fixture de prestador y RP.
\ir cambio_adjudicado_rp_test.sql
ALTER TABLE compras.requerimiento_presupuesto ADD empresa_adjudicada boolean, ADD empresa_cuit varchar,
    ADD empresa_sucursal varchar, ADD descripcion_empresa varchar;
ALTER TABLE compras.orden_compra ADD version_edicion integer, ADD fecha_emision date;
CREATE TABLE compras.orden_compra_detalle(id_orden_compra integer,id_requerimiento_detalle integer,cantidad numeric,precio_unitario numeric);
CREATE TABLE compras.orden_compra_sustitucion(id_orden_anterior integer,id_orden_nueva integer);
\ir ../../docs/sql/compras/20261204_solicitud_cambio_adjudicado.sql
ALTER TABLE compras.requerimiento_presupuesto ADD dl_group_id bigint DEFAULT 1, ADD nombre_original varchar DEFAULT 'Original.pdf',
    ADD baja_usr varchar;
\ir ../../docs/sql/compras/20261209_ofertas_rectificacion.sql
\ir ../../docs/sql/compras/20261209_ofertas_empresa.sql
CREATE SCHEMA informacion_afip;
CREATE TABLE informacion_afip.empresa(cuit varchar,sucursal varchar,razon_soc varchar,baja_fecha timestamp);
-- Delegados de infraestructura del fixture. La conciliacion, cotizacion, retiro y auditoria son las de las migraciones.
CREATE FUNCTION compras.bloquear_requerimiento_y_detalles(integer) RETURNS boolean LANGUAGE plpgsql AS $$
BEGIN PERFORM 1 FROM compras.requerimiento WHERE id_requerimiento=$1 FOR UPDATE; RETURN FOUND; END $$;
CREATE FUNCTION compras.quitar_adjudicacion_empresas(integer) RETURNS integer LANGUAGE sql AS $$
    WITH u AS (UPDATE compras.requerimiento_presupuesto SET empresa_adjudicada=false WHERE id_requerimiento=$1 AND tipo_documento=3 AND empresa_adjudicada RETURNING 1)
    SELECT count(*)::integer FROM u $$;
CREATE FUNCTION compras.marcar_cotizacion_empresa(integer,integer) RETURNS integer LANGUAGE sql AS $$
    WITH u AS (UPDATE compras.requerimiento_presupuesto SET empresa_adjudicada=true WHERE id_requerimiento_presupuesto=$1 AND id_requerimiento=$2
         AND tipo_documento=3 AND baja_fecha IS NULL RETURNING 1) SELECT count(*)::integer FROM u $$;
\ir ../../docs/sql/compras/20261204_orden_compra_externa.sql
\ir ../../docs/sql/compras/20261204_cambio_empresa_adjudicada.sql

UPDATE public.prestador SET sucursal='B02' WHERE id_prestador=102;
INSERT INTO informacion_afip.empresa VALUES('20000000001','001','A',NULL),('20000000002','B02','B',NULL);
INSERT INTO compras.requerimiento(id_requerimiento,estado) VALUES(611,41);
INSERT INTO autorizaciones.reclamos_prestacionales VALUES(711,NULL);
INSERT INTO compras.requerimiento_reclamo_prestacional VALUES(611,711,'VINCULADO',NULL);
INSERT INTO compras.requerimiento_presupuesto(id_requerimiento_presupuesto,id_requerimiento,tipo_documento,dl_file_entry_id,
        empresa_adjudicada,empresa_cuit,empresa_sucursal,descripcion_empresa)
    VALUES(1011,611,3,951,true,'20000000001','001','A'),(1012,611,3,952,false,'20000000002','B02','B');
INSERT INTO compras.requerimiento_detalle(id_detalle,id_requerimiento,tipo_item,id_prestacion,id_prestador,cantidad,
       precio_unitario_estimado,precio_total_estimado) VALUES(820,611,'NOMENCLADOR',21,101,2,10,20);
INSERT INTO autorizaciones.reclamos_prestacionales_prestaciones(id,id_reclamo_prestacional,id_prestacion,cantidad,importe,
       comprobante_cuit,comprobante_cuit_sucursal,comprobante_tipo,comprobante_nro,comprobante_cantidad,comprobante_importe,
       comprobante_total,estado_aprobacion,cargo_ospim,cargo_ps,reconocido_sss)
    VALUES(921,711,21,2,10,'20000000001','001','OTR','58277',1,20,20,2,16,4,20);
INSERT INTO compras.orden_compra_externa_preparacion(id_requerimiento,numero_externo,id_rp,fecha_original,documento_origen,huella,
    condiciones,seguimiento,renglones,total,carpeta_original,nombre_interno,version_original,usuario,estado_preparacion)
    VALUES(611,331,711,'2011-01-01','PDF',repeat('a',64),repeat('b',64),'Entrega','Renglon',20,0,'original','1','abm','CONFIRMADA');

DO $test$
DECLARE v record; s record; folio integer; repetida record;
BEGIN
    SELECT * INTO STRICT v FROM compras.previsualizar_cambio_empresa(611,1012);
    IF v.area IS NOT NULL THEN RAISE EXCEPTION 'Pendiente inesperada: %',v.consecuencia; END IF;
    INSERT INTO public.prestador(id_prestador,cuit,sucursal) VALUES(109,'20000000002','B02');
    SELECT * INTO STRICT v FROM compras.previsualizar_cambio_empresa(611,1012);
    IF v.area IS DISTINCT FROM 'Autorizaciones' OR v.consecuencia NOT LIKE '%unica ficha%' THEN RAISE EXCEPTION 'No detecto la ficha duplicada'; END IF;
    SELECT * INTO STRICT s FROM compras.iniciar_cambio_empresa(611,1012,v.revision,'1',repeat('c',64),'abm','Verificado',ARRAY[820],ARRAY[12.75]);
    folio:=s.id_solicitud;
    IF s.situacion IS DISTINCT FROM 'PENDIENTE' OR NOT EXISTS(SELECT 1 FROM compras.orden_compra_externa_preparacion
              WHERE id_requerimiento=611 AND estado_preparacion='CONFIRMADA') THEN RAISE EXCEPTION 'La pendiente retiro el original'; END IF;
    UPDATE public.prestador SET baja_fecha=localtimestamp WHERE id_prestador=109;
    UPDATE autorizaciones.reclamos_prestacionales_prestaciones SET id_prestacion=23 WHERE id=921;
    SELECT * INTO STRICT v FROM compras.previsualizar_cambio_empresa(611,1012);
    IF v.area IS DISTINCT FROM 'Autorizaciones' OR v.consecuencia NOT LIKE '%820%' THEN RAISE EXCEPTION 'Se infirio una prestacion no cubierta'; END IF;
    UPDATE autorizaciones.reclamos_prestacionales_prestaciones SET id_prestacion=21,comprobante_cuit='20000000009' WHERE id=921;
    SELECT * INTO STRICT v FROM compras.previsualizar_cambio_empresa(611,1012);
    IF v.area IS DISTINCT FROM 'Autorizaciones' THEN RAISE EXCEPTION 'El RP pertenecia a otro proveedor'; END IF;
    UPDATE autorizaciones.reclamos_prestacionales_prestaciones SET comprobante_cuit='20000000001' WHERE id=921;
    SELECT * INTO STRICT v FROM compras.previsualizar_cambio_empresa(611,1012);
    SELECT * INTO STRICT s FROM compras.iniciar_cambio_empresa(611,1012,v.revision,'1',repeat('c',64),'abm','Verificado',ARRAY[820],ARRAY[12.75]);
    IF s.id_solicitud<>folio OR s.situacion IS DISTINCT FROM 'EN_CURSO' THEN RAISE EXCEPTION 'No retomo su pendiente'; END IF;
    PERFORM compras.aplicar_cambio_empresa(611,folio,'abm');
    PERFORM compras.finalizar_cambio_empresa(611,folio,0,'abm');
    SELECT * INTO STRICT repetida FROM compras.iniciar_cambio_empresa(611,1012,v.revision,'1',repeat('c',64),'abm','Verificado',ARRAY[820],ARRAY[12.75]);
    IF repetida.id_solicitud<>folio OR repetida.situacion IS DISTINCT FROM 'APLICADA'
       OR NOT EXISTS(SELECT 1 FROM compras.requerimiento r JOIN compras.requerimiento_reclamo_prestacional vinculo USING(id_requerimiento)
           WHERE r.id_requerimiento=611 AND r.estado=41 AND vinculo.estado='VINCULADO' AND vinculo.id_reclamo_prestacional=711)
       OR NOT EXISTS(SELECT 1 FROM autorizaciones.reclamos_prestacionales_prestaciones WHERE id=921 AND id_prestacion=21 AND cantidad=2
           AND estado_aprobacion=2 AND importe=12.75 AND cargo_ospim=20.40 AND cargo_ps=5.10 AND reconocido_sss=25.50
           AND comprobante_nro='58277' AND comprobante_cuit='20000000002' AND comprobante_cuit_sucursal='B02' AND comprobante_total=25.50)
       OR NOT EXISTS(SELECT 1 FROM compras.requerimiento_detalle WHERE id_detalle=820 AND id_prestador=102 AND precio_total_estimado=25.50)
       OR NOT EXISTS(SELECT 1 FROM compras.historial_cambio_empresa(611) h WHERE h.id_solicitud=folio AND h.area_inicial='Autorizaciones'
            AND h.renglones->0->'rp_anterior'->>'comprobante_cuit'='20000000001' AND h.renglones->0->'rp_nuevo'->>'comprobante_cuit'='20000000002')
       OR NOT EXISTS(SELECT 1 FROM compras.orden_compra_externa_preparacion WHERE id_requerimiento=611 AND estado_preparacion='RETIRADA')
       OR EXISTS(SELECT 1 FROM compras.requerimiento_presupuesto WHERE id_requerimiento=611 AND id_prestador IS NOT NULL)
    THEN RAISE EXCEPTION 'Resultado, autorizacion, retiro, padron o auditoria incorrectos'; END IF;
    SELECT * INTO STRICT v FROM compras.previsualizar_cambio_empresa(611,1011);
    SELECT * INTO STRICT s FROM compras.iniciar_cambio_empresa(611,1011,v.revision,'1',repeat('e',64),'abm','Segundo cambio',ARRAY[820],ARRAY[10]);
    PERFORM compras.aplicar_cambio_empresa(611,s.id_solicitud,'abm');
    PERFORM compras.finalizar_cambio_empresa(611,s.id_solicitud,0,'abm');
    IF (SELECT count(*) FROM compras.historial_cambio_empresa(611) WHERE situacion='APLICADA')<>2
       OR (SELECT comprobante_cuit FROM autorizaciones.reclamos_prestacionales_prestaciones WHERE id=921)<>'20000000001'
       OR EXISTS(SELECT 1 FROM compras.orden_compra_externa_preparacion WHERE id_requerimiento=611 AND estado_preparacion='CONFIRMADA')
    THEN RAISE EXCEPTION 'Volver a A perdio el historial o reactivo el original'; END IF;
END;
$test$;
SELECT 'EMPRESA_RP_CONCILIACION_OK';

-- La misma empresa puede rectificar precios sin cambiar su ficha, RP o autorizacion.
UPDATE compras.requerimiento SET estado=6 WHERE id_requerimiento=611;
DO $misma_empresa$
DECLARE v record; s record; revision0 bigint; original integer;
BEGIN
    original:=1011;
    SELECT * INTO STRICT v FROM compras.previsualizar_cambio_empresa(611,original);
    IF v.area IS NOT NULL THEN RAISE EXCEPTION 'Misma empresa quedo pendiente: %',v.consecuencia; END IF;
    revision0:=compras.revision_solicitud_autorizacion(611);
    SELECT * INTO STRICT s FROM compras.iniciar_cambio_empresa(611,original,v.revision,'1',repeat('f',64),'abm','Actualizar precios de la misma empresa',ARRAY[820],ARRAY[15.25]);
    PERFORM compras.aplicar_cambio_empresa(611,s.id_solicitud,'abm');
    PERFORM compras.finalizar_cambio_empresa(611,s.id_solicitud,0,'abm');
    IF (SELECT estado FROM compras.requerimiento WHERE id_requerimiento=611)<>6
       OR compras.revision_solicitud_autorizacion(611)<=revision0
       OR NOT EXISTS(SELECT 1 FROM autorizaciones.reclamos_prestacionales_prestaciones WHERE id=921 AND importe=15.25
            AND cantidad=2 AND comprobante_cuit='20000000001' AND comprobante_total=30.50 AND estado_aprobacion=2)
       OR (SELECT id_reclamo_prestacional FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento=611)<>711 THEN
        RAISE EXCEPTION 'La misma empresa perdio el RP, la autorizacion o la solicitud vigente'; END IF;
END;
$misma_empresa$;
-- Un nuevo PDF no retira el respaldo aplicado antes de confirmar la nueva version.
INSERT INTO compras.requerimiento_presupuesto(id_requerimiento_presupuesto,id_requerimiento,tipo_documento,dl_file_entry_id,
    empresa_adjudicada,empresa_cuit,empresa_sucursal,descripcion_empresa)
VALUES(1013,611,3,953,false,'20000000001','001','A');
DO $nueva_version$
DECLARE v record; s record; rechazo boolean:=false;
BEGIN
    IF NOT EXISTS(SELECT 1 FROM compras.requerimiento_presupuesto WHERE id_requerimiento_presupuesto=1011 AND empresa_adjudicada AND baja_fecha IS NULL) THEN
        RAISE EXCEPTION 'La propuesta retiro la fuente adjudicada'; END IF;
    BEGIN
        INSERT INTO compras.requerimiento_presupuesto(id_requerimiento_presupuesto,id_requerimiento,tipo_documento,dl_file_entry_id,
            empresa_adjudicada,empresa_cuit,empresa_sucursal,descripcion_empresa)
        VALUES(1014,611,3,954,false,'20000000001','001','A');
    EXCEPTION WHEN unique_violation THEN rechazo:=true;
    END;
    IF NOT rechazo THEN RAISE EXCEPTION 'Se admitieron dos propuestas vigentes de la misma empresa'; END IF;
    SELECT * INTO STRICT v FROM compras.previsualizar_cambio_empresa(611,1013);
    IF v.area IS NOT NULL THEN RAISE EXCEPTION 'La nueva version de la empresa quedo pendiente: %',v.consecuencia; END IF;
    SELECT * INTO STRICT s FROM compras.iniciar_cambio_empresa(611,1013,v.revision,'1',repeat('a',64),'abm','Rectificar contra nuevo PDF de la misma empresa',ARRAY[820],ARRAY[16.75]);
    PERFORM compras.aplicar_cambio_empresa(611,s.id_solicitud,'abm');
    PERFORM compras.finalizar_cambio_empresa(611,s.id_solicitud,0,'abm');
    IF NOT EXISTS(SELECT 1 FROM compras.requerimiento_presupuesto WHERE id_requerimiento_presupuesto=1011
                    AND NOT empresa_adjudicada AND baja_fecha IS NOT NULL AND dl_file_entry_id=951)
       OR NOT EXISTS(SELECT 1 FROM compras.requerimiento_presupuesto WHERE id_requerimiento_presupuesto=1013
                    AND empresa_adjudicada AND baja_fecha IS NULL)
       OR (SELECT importe FROM autorizaciones.reclamos_prestacionales_prestaciones WHERE id=921)<>16.75 THEN
        RAISE EXCEPTION 'No se conservo el PDF anterior o no se aplico la nueva version'; END IF;
END;
$nueva_version$;
SELECT 'EMPRESA_MISMO_CUIT_Y_VERSION_OK' AS resultado;
