\set ON_ERROR_STOP on
\encoding LATIN1
-- Partir de orden_compra_normalizacion_test.ps1 -SqlOnly en una base sintetica nueva.
DO $fixture$
BEGIN
    IF current_database() NOT LIKE 'compras_orden_test_edicion_%'
       OR to_regclass('compras.requerimiento_orden_compra') IS NULL
       OR to_regclass('compras.orden_compra') IS NOT NULL THEN
        RAISE EXCEPTION 'Se requiere el fixture sintetico de normalizacion de OC.';
    END IF;
END;
$fixture$;
\ir orden_seguimiento_test.sql
-- Padrones externos minimos, con dos OCs emitidas por las migraciones reales.
ALTER TABLE compras.requerimiento_reclamo_prestacional
    ADD PRIMARY KEY (id_requerimiento), ADD UNIQUE (id_reclamo_prestacional),
    ADD token_reserva varchar(100), ADD reserva_fecha timestamp, ADD ultimo_error text,
    ADD alta_fecha timestamp DEFAULT now(), ADD alta_usr varchar(100) DEFAULT 'fixture',
    ADD modi_fecha timestamp, ADD modi_usr varchar(100), ADD baja_fecha timestamp, ADD baja_usr varchar(100);
ALTER TABLE autorizaciones.reclamos_prestacionales ADD baja_usr varchar(100);
CREATE TABLE autorizaciones.reclamos_prestacionales_prestaciones (
    id integer PRIMARY KEY, id_reclamo_prestacional integer, comprobante_tipo varchar,
    comprobante_nro varchar, comprobante_fecha date
);
CREATE TABLE autorizaciones.reclamos_prestacionales_cuenta_bancaria
    (id_reclamo_prestacional integer, baja_fecha timestamp, baja_usr varchar);
CREATE FUNCTION autorizaciones.borra_reclamo_prestacional(integer, varchar)
RETURNS integer LANGUAGE plpgsql AS $rp$
BEGIN
    UPDATE autorizaciones.reclamos_prestacionales SET baja_fecha=now(), baja_usr=$2 WHERE id=$1;
    UPDATE autorizaciones.reclamos_prestacionales_cuenta_bancaria SET baja_fecha=now(), baja_usr=$2
     WHERE id_reclamo_prestacional=$1 AND baja_fecha IS NULL;
    RETURN 1;
END;
$rp$;
CREATE FUNCTION compras.listar_estados_requerimiento() RETURNS TABLE(id integer, descripcion varchar)
LANGUAGE sql AS $$ SELECT * FROM (VALUES (2,'ENVIADO A COTIZAR'::varchar),(4,'RECLAMO (RP)'::varchar),
                                         (5,'ORDEN DE COMPRA'::varchar)) estados $$;
CREATE TABLE public.liquidacion(id_liquidacion integer, id_orden_compra integer, id_prestador integer,
                                alta_fecha timestamp, baja_fecha timestamp);
CREATE TABLE public.liquidacion_reclamo_prestacional(id_reclamo_prestacional integer,
                id_reclamos_prestacional_prestaciones integer, baja_fecha timestamp);
CREATE TABLE public.reintegro_reclamo_prestacional (LIKE public.liquidacion_reclamo_prestacional);
CREATE TABLE public.reintegro_farmacia_reclamo_prestacional (LIKE public.liquidacion_reclamo_prestacional);
CREATE TABLE public.reintegro_odo_protesis_reclamo_prestacional (LIKE public.liquidacion_reclamo_prestacional);
\ir ../../docs/sql/compras/20261119_reapertura_rp.sql
\ir ../../docs/sql/compras/20261120_06_orden_compra_entidad.sql
\ir ../../docs/sql/compras/20261120_03_orden_funciones.sql
\ir ../../docs/sql/compras/20261120_07_baja_orden_compra.sql
\ir ../../docs/sql/compras/20261120_08_reapertura_orden_compra.sql
\ir ../../docs/sql/compras/20261120_08_reapertura_orden_compra.sql
\ir ../../docs/sql/compras/20261130_baja_rp_con_comprobante.sql

BEGIN;
SET LOCAL plpgsql.check_asserts = on;
CREATE OR REPLACE FUNCTION compras.orden_consulta_contable(
    p_orden integer, p_rp integer, p_cuit varchar, p_tipo_empresa integer)
RETURNS TABLE(ingresada boolean, tipo text, letra text, sucursal text, numero text,
    fechas date[], id_liquidacion integer, id_orden_pago integer, total numeric, pagado numeric,
    fecha_transferencia date, origen text, estado integer, emisor_confirmado boolean)
LANGUAGE sql AS $$ SELECT null::boolean,null::text,null::text,null::text,null::text,null::date[],
    null::integer,null::integer,null::numeric,null::numeric,null::date,null::text,null::integer,true WHERE false $$;

DO $prueba$
DECLARE
    oc integer;
    empresa integer;
    nueva integer;
    cotizacion integer;
    impedir boolean := false;
BEGIN
    SELECT id_orden_compra INTO STRICT oc FROM compras.orden_compra WHERE id_requerimiento=1002;
    SELECT id_orden_compra INTO STRICT empresa FROM compras.orden_compra WHERE id_requerimiento=1001;
    INSERT INTO autorizaciones.reclamos_prestacionales_cuenta_bancaria VALUES (3002,NULL,NULL);
    INSERT INTO autorizaciones.reclamos_prestacionales_prestaciones VALUES (800,3002,'OTR',NULL,current_date);
    INSERT INTO compras.requerimiento_autorizacion_notificacion
        (id_requerimiento,token,estado_envio,alta_fecha,alta_usr) VALUES (1002,'correo-1','ENVIANDO',now(),'autoriza');
    ASSERT compras.dar_baja_orden_compra(1002,oc,1,'abm')=0, 'version desactualizada';
    ASSERT compras.dar_baja_orden_compra(1002,oc,0,'abm')=-3, 'correo en curso';
    UPDATE compras.requerimiento_autorizacion_notificacion SET estado_envio='ENVIADO',
           fecha_resultado=now(), resultado_smtp='ACEPTADO' WHERE id_requerimiento=1002;
    INSERT INTO public.liquidacion VALUES (1,oc,50,now(),NULL);
    ASSERT compras.dar_baja_orden_compra(1002,oc,0,'abm')=-1, 'liquidacion directa';
    UPDATE public.liquidacion SET baja_fecha=now();
    INSERT INTO public.reintegro_reclamo_prestacional VALUES (NULL,800,NULL);
    ASSERT compras.dar_baja_orden_compra(1002,oc,0,'abm')=-1, 'reintegro de prestacion';
    UPDATE public.reintegro_reclamo_prestacional SET baja_fecha=now();
    ASSERT (SELECT baja_fecha IS NULL FROM compras.orden_compra WHERE id_orden_compra=oc);
    ASSERT (SELECT baja_fecha IS NULL FROM autorizaciones.reclamos_prestacionales WHERE id=3002);
    ASSERT (SELECT estado=5 FROM compras.requerimiento WHERE id_requerimiento=1002);
    ASSERT (SELECT estado_envio='ENVIADO' FROM compras.requerimiento_autorizacion_notificacion WHERE id_requerimiento=1002);
    ASSERT NOT EXISTS (SELECT 1 FROM compras.orden_compra_reapertura);

    UPDATE autorizaciones.reclamos_prestacionales_prestaciones SET comprobante_tipo='FCP', comprobante_nro='1234';
    ASSERT compras.dar_baja_orden_compra(1002,oc,0,'abm')=1, 'reapertura con factura sin imputar';
    ASSERT (SELECT comprobante_tipo='FCP' AND comprobante_nro='1234' AND comprobante_fecha=current_date
            FROM autorizaciones.reclamos_prestacionales_prestaciones WHERE id=800);
    ASSERT (SELECT baja_usr='abm' AND baja_fecha IS NOT NULL AND version_edicion=1 FROM compras.orden_compra WHERE id_orden_compra=oc);
    ASSERT (SELECT baja_usr='abm' AND baja_fecha IS NOT NULL FROM autorizaciones.reclamos_prestacionales WHERE id=3002);
    ASSERT (SELECT baja_usr='abm' FROM autorizaciones.reclamos_prestacionales_cuenta_bancaria WHERE id_reclamo_prestacional=3002);
    ASSERT NOT EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento=1002);
    ASSERT NOT EXISTS (SELECT 1 FROM compras.requerimiento_autorizacion_notificacion WHERE id_requerimiento=1002);
    ASSERT (SELECT notificacion_autorizacion->>'token'='correo-1' FROM compras.orden_compra_reapertura WHERE id_orden_compra=oc);
    ASSERT compras.ciclo_recreacion_rp(1002)=1;
    ASSERT (SELECT estado=2 FROM compras.requerimiento WHERE id_requerimiento=1002);
    ASSERT (SELECT id_prestador IS NULL AND precio_unitario_estimado IS NULL FROM compras.requerimiento_detalle WHERE id_detalle=2002);
    ASSERT NOT EXISTS (SELECT 1 FROM compras.buscar_orden_para_edicion(1002));
    ASSERT compras.dar_baja_orden_compra(1002,oc,0,'abm')=0, 'doble baja';
    ASSERT NOT compras.empresa_reabierta_por_orden(1002);
    ASSERT compras.dar_baja_orden_compra(1001,empresa,0,'abm')=1, 'OC de empresa sin RP';
    ASSERT (SELECT estado=2 FROM compras.requerimiento WHERE id_requerimiento=1001);
    ASSERT NOT EXISTS (SELECT 1 FROM compras.requerimiento_presupuesto WHERE id_requerimiento=1001 AND empresa_adjudicada);
    ASSERT compras.empresa_reabierta_por_orden(1001);
    -- Cargar una nueva adjudicacion y un nuevo RP. La emision y sus lecturas son las de Compras.
    INSERT INTO compras.requerimiento_presupuesto (id_requerimiento,tipo_documento,id_prestador)
    VALUES (1002,1,51) RETURNING id_requerimiento_presupuesto INTO cotizacion;
    UPDATE compras.requerimiento_detalle SET id_prestador=51, precio_unitario_estimado=23, precio_total_estimado=46
     WHERE id_detalle=2002;
    INSERT INTO autorizaciones.reclamos_prestacionales (id) VALUES (4002);
    INSERT INTO compras.requerimiento_reclamo_prestacional (id_requerimiento,id_reclamo_prestacional,estado)
    VALUES (1002,4002,'VINCULADO');
    INSERT INTO compras.requerimiento_cotizacion_prestador VALUES (1002,51,'COTIZADO');
    UPDATE compras.requerimiento SET estado=3,modi_fecha=now(),modi_usr='cotizador' WHERE id_requerimiento=1002;
    UPDATE compras.requerimiento SET estado=4,modi_fecha=now(),modi_usr='autorizaciones' WHERE id_requerimiento=1002;
    UPDATE compras.requerimiento SET estado=6,modi_fecha=now(),modi_usr='cotizador' WHERE id_requerimiento=1002;
    INSERT INTO compras.requerimiento_autorizacion_notificacion
        (id_requerimiento,token,estado_envio,alta_fecha,alta_usr,fecha_resultado,resultado_smtp)
    VALUES (1002,'correo-2','ENVIADO',now(),'autoriza',now(),'ACEPTADO');
    UPDATE compras.requerimiento SET estado=7,modi_fecha=now(),modi_usr='autoriza' WHERE id_requerimiento=1002;
    ASSERT compras.bloquear_creacion_orden_compra(1002,'abm')=0, 'la OC anterior no debe impedir emitir';
    SELECT compras.insertar_orden_cabecera(1002,cotizacion,'abm',current_date,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL)
      INTO STRICT nueva;
    ASSERT nueva<>oc;
    ASSERT compras.insertar_orden_detalle(nueva,1,2002,2,23)=1;
    ASSERT compras.confirmar_orden_compra_requerimiento(1002,'abm')=5;
    ASSERT (SELECT estado=5 FROM compras.requerimiento WHERE id_requerimiento=1002);
    ASSERT (SELECT id_orden_compra=nueva FROM compras.buscar_ordenes_emitidas(5,nueva,NULL,NULL,NULL,10,0));
    ASSERT (SELECT id_orden_compra=nueva AND id_reclamo_prestacional=4002 FROM compras.orden_por_requerimiento(1002,3));
    ASSERT (SELECT id_reclamo_prestacional=3002 FROM compras.requerimiento_orden_compra_consulta WHERE id_orden_compra=oc);
    ASSERT (SELECT id_presupuesto=cotizacion FROM compras.orden_compra WHERE id_orden_compra=nueva);
    ASSERT EXISTS (SELECT 1 FROM compras.buscar_orden_para_edicion(1002));
    BEGIN
        PERFORM compras.insertar_orden_cabecera(1002,cotizacion,'otro',current_date,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL);
    EXCEPTION WHEN unique_violation THEN impedir := true;
    END;
    ASSERT impedir, 'una sola OC vigente por requerimiento';
    INSERT INTO compras.requerimiento_presupuesto
        (id_requerimiento, tipo_documento, empresa_adjudicada, descripcion_empresa)
    VALUES (1001,3,true,'Empresa nueva') RETURNING id_requerimiento_presupuesto INTO cotizacion;
    UPDATE compras.requerimiento SET estado=6,modi_fecha=now(),modi_usr='cotizador' WHERE id_requerimiento=1001;
    UPDATE compras.requerimiento SET estado=7,modi_fecha=now(),modi_usr='autoriza' WHERE id_requerimiento=1001;
    SELECT compras.insertar_orden_cabecera(1001,cotizacion,'abm',current_date,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL)
      INTO STRICT nueva;
    ASSERT nueva<>empresa;
    ASSERT compras.insertar_orden_detalle(nueva,1,2001,2,25)=1;
    ASSERT compras.confirmar_orden_compra_requerimiento(1001,'abm')=5;
    ASSERT NOT compras.empresa_reabierta_por_orden(1001);
END;
$prueba$;
ROLLBACK;
SELECT 'orden_compra_reapertura: OK' AS resultado;
