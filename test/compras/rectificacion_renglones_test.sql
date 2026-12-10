\set ON_ERROR_STOP on
\encoding LATIN1
\ir correccion_vinculo_rp_test.sql
ALTER TABLE compras.requerimiento ADD id_sector integer DEFAULT 2;
ALTER TABLE compras.requerimiento_detalle ADD id_tipo_prestacion integer DEFAULT 5,
    ADD id_tipo_nomenclador integer DEFAULT 11, ADD descripcion_nomenclador varchar DEFAULT 'Producto original',
    ADD troquel integer, ADD nombre_medicamento varchar, ADD observaciones varchar, ADD alta_usr varchar,
    ADD alta_fecha timestamp DEFAULT localtimestamp;
CREATE SEQUENCE compras.fixture_detalle START 10001;
ALTER TABLE compras.requerimiento_detalle ALTER id_detalle SET DEFAULT nextval('compras.fixture_detalle');
CREATE SEQUENCE compras.fixture_cotizacion_detalle START 20001;
ALTER TABLE compras.requerimiento_comparativa_detalle ALTER id_detalle SET DEFAULT nextval('compras.fixture_cotizacion_detalle');
ALTER TABLE compras.requerimiento_comparativa_detalle ADD alta_usr varchar, ADD modi_usr varchar, ADD modi_fecha timestamp, ADD alta_fecha timestamp DEFAULT localtimestamp;
ALTER TABLE compras.requerimiento_cotizacion_prestador ADD fecha_envio timestamp, ADD fecha_incorporacion_manual timestamp;
ALTER TABLE compras.requerimiento_presupuesto ADD empresa_cuit varchar, ADD empresa_sucursal varchar,
    ADD descripcion_empresa varchar, ADD descripcion_prestador varchar, ADD alta_fecha timestamp DEFAULT localtimestamp;
UPDATE compras.requerimiento_presupuesto SET descripcion_prestador='Nuevo' WHERE id_prestador=102;
CREATE TABLE autorizaciones.nomenclador(id_prestacion integer PRIMARY KEY,id_tipo_nomenclador integer,codigo varchar,
    descripcion varchar,marca_rein_liq boolean,baja_fecha timestamp);
CREATE TABLE compras.sector_nomenclador(id_sector integer,id_tipo_prestacion integer,id_tipo_nomenclador integer,
    marca_rein_liq boolean,codigo_nomenclador varchar);
INSERT INTO compras.sector_nomenclador VALUES(2,5,11,NULL,NULL);
-- El catalogo del modulo vecino es la unica frontera simulada de busqueda.
CREATE FUNCTION compras.resolver_sector_nomenclador(integer,integer) RETURNS SETOF compras.sector_nomenclador
LANGUAGE sql STABLE AS $$ SELECT * FROM compras.sector_nomenclador WHERE id_sector=$1 AND id_tipo_prestacion=$2 $$;
CREATE TABLE compras.orden_compra_sustitucion(id_orden_anterior integer,id_requerimiento integer,id_orden_nueva integer);
\i :funciones_renglon
\ir ../../docs/sql/compras/20261204_sustitucion_item.sql
CREATE TABLE IF NOT EXISTS compras.requerimiento_cambio_empresa(id_requerimiento integer,situacion varchar,area varchar);
\ir ../../docs/sql/compras/20261209_rectificacion_renglones.sql
\ir ../../docs/sql/compras/20261209_rectificacion_renglones.sql
INSERT INTO autorizaciones.nomenclador VALUES(50,11,'C','Nuevo producto',false,NULL),
    (51,11,'D','Producto adicional',false,NULL),(52,11,'E','Otro producto',false,NULL);
UPDATE compras.requerimiento SET estado=6 WHERE id_requerimiento=601;
DO $casos$
DECLARE v record; sol bigint; anterior jsonb; rp_anterior jsonb; versiones bigint; rechazo boolean;
BEGIN
    SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle) INTO anterior FROM compras.requerimiento_detalle d WHERE id_requerimiento=601;
    SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id) INTO rp_anterior FROM autorizaciones.reclamos_prestacionales_prestaciones d
      WHERE id_reclamo_prestacional=702;
    SELECT * INTO STRICT v FROM compras.revisar_rectificacion_renglon(601,'SUSTITUCION',801,50,5,4,7,1001);
    IF v.area IS DISTINCT FROM 'Autorizaciones' OR v.total_nuevo<>55.42 THEN RAISE EXCEPTION 'No se derivo el producto nuevo: %',to_jsonb(v); END IF;
    sol:=compras.registrar_rectificacion_renglon(601,'SUSTITUCION',801,50,5,4,7,1001,v.revision,repeat('a',64)::varchar,'Sustituir producto contra presupuesto','abm');
    IF (SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle) FROM compras.requerimiento_detalle d WHERE id_requerimiento=601) IS DISTINCT FROM anterior
       OR (SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id) FROM autorizaciones.reclamos_prestacionales_prestaciones d WHERE id_reclamo_prestacional=702) IS DISTINCT FROM rp_anterior THEN
        RAISE EXCEPTION 'Registrar una propuesta cambio la adjudicacion o el RP'; END IF;
    rechazo:=false;
    BEGIN PERFORM compras.aplicar_rectificacion_renglon(601,sol,v.revision,'abm');
    EXCEPTION WHEN raise_exception THEN IF SQLERRM LIKE '%Autorizaciones%' THEN rechazo:=true; ELSE RAISE; END IF; END;
    IF NOT rechazo THEN RAISE EXCEPTION 'Se aplico sin confirmacion clinica'; END IF;
    -- Confirmacion externa de Autorizaciones: misma afiliacion, prestador, cantidad, unitario y cargos conciliados.
    UPDATE autorizaciones.reclamos_prestacionales_prestaciones SET id_prestacion=50,cantidad=4,importe=7,
        cargo_ospim=14,cargo_ps=8.4,cargo_imesa=5.6,reconocido_sss=0 WHERE id=1901;
    SELECT * INTO STRICT v FROM compras.revisar_solicitud_renglon(601,sol);
    IF v.area IS NOT NULL THEN RAISE EXCEPTION 'No se pudo retomar: %',v.consecuencia; END IF;
    versiones:=compras.revision_solicitud_autorizacion(601);
    PERFORM compras.aplicar_rectificacion_renglon(601,sol,v.revision,'abm');
    PERFORM compras.finalizar_rectificacion_renglon(601,sol,v.revision,0,'Autorizaciones confirmo el producto','abm');
    IF NOT EXISTS(SELECT 1 FROM compras.requerimiento_detalle WHERE id_detalle=801 AND baja_fecha IS NOT NULL AND baja_por_adjudicacion IS NULL)
       OR NOT EXISTS(SELECT 1 FROM compras.requerimiento_detalle WHERE id_requerimiento=601 AND id_prestacion=50 AND cantidad=4
          AND precio_unitario_estimado=7 AND id_prestador=102 AND baja_fecha IS NULL)
       OR EXISTS(SELECT 1 FROM compras.requerimiento_comparativa_detalle WHERE id_comparativa=1101 AND id_prestacion=11)
       OR NOT EXISTS(SELECT 1 FROM compras.requerimiento_comparativa_detalle WHERE id_comparativa=1101 AND id_prestacion=50 AND cantidad=4 AND importe_unitario=7)
       OR (SELECT estado FROM compras.requerimiento WHERE id_requerimiento=601)<>6
       OR (SELECT id_reclamo_prestacional FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento=601)<>702
       OR compras.revision_solicitud_autorizacion(601)<=versiones
       OR EXISTS(SELECT 1 FROM autorizaciones.reclamos_prestacionales_prestaciones WHERE id_reclamo_prestacional=702 AND comprobante_total<>55.42) THEN
        RAISE EXCEPTION 'Sustitucion inconsistente entre Compras, RP y solicitud'; END IF;
    IF NOT EXISTS(SELECT 1 FROM compras.requerimiento_oferta_version WHERE id_requerimiento=601 AND NOT vigente
          AND detalles @> '[{"id_prestacion":11}]'::jsonb) THEN RAISE EXCEPTION 'Se perdio el precio anterior del producto sustituido'; END IF;
    SELECT * INTO STRICT v FROM compras.revisar_rectificacion_renglon(601,'BAJA',802,0,0,0,0,1001);
    IF v.area IS DISTINCT FROM 'Autorizaciones' OR v.total_nuevo<>28 THEN RAISE EXCEPTION 'Baja sin control clinico'; END IF;
    sol:=compras.registrar_rectificacion_renglon(601,'BAJA',802,0,0,0,0,1001,v.revision,repeat('b',64)::varchar,'Retirar producto del presupuesto','abm');
    UPDATE autorizaciones.reclamos_prestacionales_prestaciones SET baja_fecha=localtimestamp WHERE id=1902;
    SELECT * INTO STRICT v FROM compras.revisar_solicitud_renglon(601,sol);
    IF v.area IS NOT NULL THEN RAISE EXCEPTION 'Baja no confirmada: %',v.consecuencia; END IF;
    PERFORM compras.aplicar_rectificacion_renglon(601,sol,v.revision,'abm');
    PERFORM compras.finalizar_rectificacion_renglon(601,sol,v.revision,0,'Autorizaciones retiro el producto','abm');
    SELECT * INTO STRICT v FROM compras.revisar_rectificacion_renglon(601,'ALTA',0,51,5,2,3,1001);
    IF v.area IS DISTINCT FROM 'Autorizaciones' OR v.total_nuevo<>34 THEN RAISE EXCEPTION 'Alta sin control clinico'; END IF;
    sol:=compras.registrar_rectificacion_renglon(601,'ALTA',0,51,5,2,3,1001,v.revision,repeat('c',64)::varchar,'Agregar producto presupuestado','abm');
    INSERT INTO autorizaciones.reclamos_prestacionales_prestaciones(id,id_reclamo_prestacional,id_prestacion,cantidad,importe,
        comprobante_cuit,comprobante_cuit_sucursal,comprobante_tipo,comprobante_nro,cargo_ospim,cargo_ps,cargo_imesa,reconocido_sss)
    VALUES(1903,702,51,2,3,'20000000002','002','OTR','58277',4.8,1.2,0,6);
    SELECT * INTO STRICT v FROM compras.revisar_solicitud_renglon(601,sol);
    IF v.area IS NOT NULL THEN RAISE EXCEPTION 'Alta no confirmada: %',v.consecuencia; END IF;
    PERFORM compras.aplicar_rectificacion_renglon(601,sol,v.revision,'abm');
    PERFORM compras.finalizar_rectificacion_renglon(601,sol,v.revision,0,'Autorizaciones incorporo el producto','abm');
    IF (SELECT count(*) FROM compras.requerimiento_detalle WHERE id_requerimiento=601 AND baja_fecha IS NULL)<>2
       OR (SELECT sum(precio_total_estimado) FROM compras.requerimiento_detalle WHERE id_requerimiento=601 AND baja_fecha IS NULL)<>34
       OR EXISTS(SELECT 1 FROM autorizaciones.reclamos_prestacionales_prestaciones WHERE id_reclamo_prestacional=702
                    AND baja_fecha IS NULL AND comprobante_total<>34) THEN RAISE EXCEPTION 'El alta no preservo el total'; END IF;
    INSERT INTO compras.imputacion_prueba VALUES(702);
    SELECT * INTO STRICT v FROM compras.revisar_rectificacion_renglon(601,'ALTA',0,52,5,1,5,1001);
    IF v.area IS NULL THEN RAISE EXCEPTION 'Los movimientos financieros no quedaron pendientes'; END IF;
    sol:=compras.registrar_rectificacion_renglon(601,'ALTA',0,52,5,1,5,1001,v.revision,repeat('d',64)::varchar,'Agregar con imputacion pendiente de resolver','abm');
    IF EXISTS(SELECT 1 FROM compras.requerimiento_detalle WHERE id_requerimiento=601 AND id_prestacion=52)
       OR (SELECT situacion FROM compras.requerimiento_rectificacion_renglon WHERE id_solicitud=sol)<>'PENDIENTE' THEN
        RAISE EXCEPTION 'Se aplico una propuesta con movimientos'; END IF;
    DELETE FROM compras.imputacion_prueba WHERE id_rp=702;
END;
$casos$;
SELECT 'RECTIFICACION_RENGLONES_OK' AS resultado;

ALTER TABLE compras.requerimiento_presupuesto ADD empresa_adjudicada boolean DEFAULT false, ADD baja_usr varchar;
CREATE TABLE compras.sector_requerimiento(id_sector integer PRIMARY KEY,descripcion varchar);
INSERT INTO compras.sector_requerimiento VALUES(8,'RR.HH.');
INSERT INTO public.system_config VALUES('COMPRAS_SECTORES_DETALLE_OBSERVACION','RRHH;SISTEMAS');
CREATE FUNCTION compras.quitar_adjudicacion_empresas(integer) RETURNS integer LANGUAGE sql AS $$
    WITH u AS (UPDATE compras.requerimiento_presupuesto SET empresa_adjudicada=false
        WHERE id_requerimiento=$1 AND tipo_documento=3 AND empresa_adjudicada RETURNING 1)
    SELECT count(*)::integer FROM u $$;
CREATE FUNCTION compras.marcar_cotizacion_empresa(integer,integer) RETURNS integer LANGUAGE sql AS $$
    WITH u AS (UPDATE compras.requerimiento_presupuesto SET empresa_adjudicada=true
        WHERE id_requerimiento=$2 AND id_requerimiento_presupuesto=$1 AND tipo_documento=3 AND baja_fecha IS NULL RETURNING 1)
    SELECT count(*)::integer FROM u $$;
\ir ../../docs/sql/compras/20261209_ofertas_empresa.sql
INSERT INTO compras.requerimiento(id_requerimiento,estado,id_sector) VALUES(603,7,8);
INSERT INTO compras.requerimiento_detalle(id_detalle,id_requerimiento,tipo_item,cantidad,precio_unitario_estimado,precio_total_estimado,observaciones)
    VALUES(813,603,'OBSERVACION',2,10,20,'Producto original de empresa');
INSERT INTO compras.requerimiento_presupuesto(id_requerimiento_presupuesto,id_requerimiento,tipo_documento,dl_file_entry_id,
    empresa_cuit,empresa_sucursal,descripcion_empresa,empresa_adjudicada)
    VALUES(1003,603,3,950,'20000000002','002','Empresa',true);
DO $libres$
DECLARE v record; sol bigint;
BEGIN
    SELECT * INTO STRICT v FROM compras.revisar_rectificacion_renglon(603,'SUSTITUCION',813,0,0,3,15,1003,'{}'::jsonb,'Producto rectificado segun presupuesto');
    IF v.area IS NOT NULL OR v.total_nuevo<>45 THEN RAISE EXCEPTION 'No permite el producto libre de empresa: %',v.consecuencia; END IF;
    sol:=compras.registrar_rectificacion_renglon(603,'SUSTITUCION',813,0,0,3,15,1003,v.revision,repeat('e',64)::varchar,
        'Rectificar producto de empresa','abm','{}'::jsonb,'Producto rectificado segun presupuesto');
    PERFORM compras.aplicar_rectificacion_renglon(603,sol,v.revision,'abm');
    PERFORM compras.finalizar_rectificacion_renglon(603,sol,v.revision,0,'Confirmar contra presupuesto','abm');
    IF NOT EXISTS(SELECT 1 FROM compras.requerimiento_detalle WHERE id_requerimiento=603 AND tipo_item='OBSERVACION'
            AND observaciones='Producto rectificado segun presupuesto' AND cantidad=3 AND precio_total_estimado=45 AND baja_fecha IS NULL)
       OR NOT EXISTS(SELECT 1 FROM compras.requerimiento_presupuesto WHERE id_requerimiento_presupuesto=1003 AND empresa_adjudicada) THEN
        RAISE EXCEPTION 'El producto libre no quedo aplicado con el presupuesto de empresa'; END IF;
END;
$libres$;
SELECT 'RECTIFICACION_PRODUCTO_LIBRE_EMPRESA_OK' AS resultado;
