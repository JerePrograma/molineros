\set ON_ERROR_STOP on
-- Fixture aislado de orden_compra_normalizacion_test.ps1 -SqlOnly, mas
-- orden_seguimiento_test.sql y 20261120_06_orden_compra_entidad.sql.
DO $entorno$
BEGIN
    IF current_database() NOT LIKE 'compras_orden_test_edicion_%'
       OR to_regclass('compras.orden_compra') IS NULL THEN
        RAISE EXCEPTION 'Se requiere la base sintetica de OC posterior al renombre.';
    END IF;
END;
$entorno$;

\ir ../../docs/sql/compras/20261120_07_baja_orden_compra.sql
\ir ../../docs/sql/compras/20261120_07_baja_orden_compra.sql
\ir ../../docs/sql/compras/20261120_03_orden_funciones.sql

BEGIN;
SET LOCAL plpgsql.check_asserts = on;

-- Solo se simulan las fuentes externas de Liquidaciones y su consulta contable.
ALTER TABLE compras.requerimiento_reclamo_prestacional ADD COLUMN IF NOT EXISTS baja_fecha timestamp;
CREATE TABLE public.liquidacion (
    id_liquidacion integer PRIMARY KEY, id_orden_compra integer, id_prestador integer,
    alta_fecha timestamp, baja_fecha timestamp
);
CREATE TABLE public.liquidacion_reclamo_prestacional (
    id_liquidacion integer, id_reclamo_prestacional integer,
    id_reclamos_prestacional_prestaciones integer, baja_fecha timestamp
);
CREATE TABLE autorizaciones.reclamos_prestacionales_prestaciones (
    id integer PRIMARY KEY, id_reclamo_prestacional integer
);
CREATE TEMP TABLE pagos_baja(oc integer, rp integer, cuit varchar, op integer);
CREATE OR REPLACE FUNCTION compras.orden_consulta_contable(
    p_orden integer, p_rp integer, p_cuit varchar, p_tipo_empresa integer
)
RETURNS TABLE (
    ingresada boolean, tipo text, letra text, sucursal text, numero text,
    fechas date[], id_liquidacion integer, id_orden_pago integer, total numeric,
    pagado numeric, fecha_transferencia date, origen text, estado integer, emisor_confirmado boolean
) LANGUAGE sql VOLATILE AS $contable$
    SELECT NULL::boolean, NULL::text, NULL::text, NULL::text, NULL::text,
           NULL::date[], NULL::integer, p.op, NULL::numeric, NULL::numeric,
           NULL::date, NULL::text, NULL::integer, true
      FROM pg_temp.pagos_baja p
     WHERE p.oc=p_orden AND p.rp=p_rp AND p.cuit=p_cuit;
$contable$;

DO $baja$
DECLARE
    oc integer;
    otra integer;
    marca timestamp;
    detalle jsonb;
BEGIN
    SELECT id_orden_compra INTO STRICT oc FROM compras.orden_compra WHERE id_requerimiento=1002;
    SELECT id_orden_compra INTO STRICT otra FROM compras.orden_compra WHERE id_requerimiento=1001;
    ASSERT (SELECT version_edicion=0 AND baja_fecha IS NULL FROM compras.orden_compra WHERE id_orden_compra=oc);
    ASSERT EXISTS (SELECT 1 FROM compras.buscar_ordenes_emitidas(5,oc,NULL,NULL,NULL,10,0));
    ASSERT EXISTS (SELECT 1 FROM compras.orden_por_requerimiento(1002,3));
    ASSERT EXISTS (SELECT 1 FROM compras.orden_fecha_entrega(1002));
    SELECT to_jsonb(d) INTO STRICT detalle FROM compras.orden_compra_detalle d WHERE id_orden_compra=oc;

    ASSERT compras.dar_baja_orden_compra(1001,oc,0,'operador')=0, 'ID cruzado';
    ASSERT compras.dar_baja_orden_compra(1002,oc,1,'operador')=0, 'Version obsoleta';
    ASSERT compras.dar_baja_orden_compra(1002,oc,0,'  ')=0, 'Auditoria vacia';
    ASSERT compras.dar_baja_orden_compra(1002,oc,0,NULL)=0, 'Auditoria nula';

    INSERT INTO public.liquidacion(id_liquidacion,id_orden_compra,id_prestador,alta_fecha)
    VALUES (100,oc,50,clock_timestamp());
    ASSERT compras.dar_baja_orden_compra(1002,oc,0,'operador')=-1, 'Liquidacion vigente directa';
    UPDATE public.liquidacion SET baja_fecha=clock_timestamp() WHERE id_liquidacion=100;
    INSERT INTO pagos_baja VALUES (oc,3002,'30700000001',200);
    ASSERT compras.dar_baja_orden_compra(1002,oc,0,'operador')=-1, 'OP sin liquidacion visible';
    ASSERT (SELECT baja_fecha IS NULL AND baja_usr IS NULL FROM compras.orden_compra WHERE id_orden_compra=oc);
    DELETE FROM pagos_baja;

    -- La imputacion explicita del RP impide la baja aun antes de que haya factura.
    INSERT INTO public.liquidacion(id_liquidacion,alta_fecha) VALUES (102,clock_timestamp());
    INSERT INTO public.liquidacion_reclamo_prestacional VALUES (102,3002,NULL,NULL);
    ASSERT compras.dar_baja_orden_compra(1002,oc,0,'operador')=-1, 'Liquidacion vinculada al RP sin factura';
    UPDATE public.liquidacion SET baja_fecha=clock_timestamp() WHERE id_liquidacion=102;
    ASSERT compras.dar_baja_orden_compra(1002,oc,0,'operador')=-1, 'Imputacion activa hasta la baja del vinculo';
    UPDATE public.liquidacion_reclamo_prestacional SET baja_fecha=clock_timestamp();
    UPDATE public.prestador SET cuit=NULL WHERE id_prestador=50;
    INSERT INTO autorizaciones.reclamos_prestacionales_prestaciones VALUES (800,3002);
    INSERT INTO public.liquidacion_reclamo_prestacional VALUES (102,NULL,800,NULL);
    ASSERT compras.dar_baja_orden_compra(1002,oc,0,'operador')=-1, 'Imputacion vigente de la prestacion del RP';
    UPDATE public.liquidacion_reclamo_prestacional SET baja_fecha=clock_timestamp();
    UPDATE public.prestador SET cuit='30700000001' WHERE id_prestador=50;

    -- Un numero de OC de Liquidaciones anterior a la emision no identifica esta orden.
    INSERT INTO public.liquidacion(id_liquidacion,id_orden_compra,id_prestador,alta_fecha)
    SELECT 101,oc,50,alta_fecha-interval '1 day' FROM compras.orden_compra WHERE id_orden_compra=oc;

    INSERT INTO compras.orden_compra_suministro(id_orden_compra,detalle,alta_usr)
    VALUES (oc,'Entrega previa','alta');
    INSERT INTO compras.orden_compra_seguimiento(id_orden_compra,observaciones_proveedor,alta_usr)
    VALUES (oc,'Seguimiento previo','alta');
    ASSERT compras.dar_baja_orden_compra(1002,oc,0,'operador')=1, 'OC habilitada';
    SELECT baja_fecha INTO STRICT marca FROM compras.orden_compra WHERE id_orden_compra=oc AND baja_usr='operador';
    ASSERT marca IS NOT NULL;
    ASSERT compras.dar_baja_orden_compra(1002,oc,0,'otro')=0, 'Reintento de baja';
    ASSERT (SELECT baja_fecha=marca AND baja_usr='operador' FROM compras.orden_compra WHERE id_orden_compra=oc);
    ASSERT (SELECT estado=5 FROM compras.requerimiento WHERE id_requerimiento=1002);
    ASSERT (SELECT to_jsonb(d)=detalle FROM compras.orden_compra_detalle d WHERE id_orden_compra=oc);
    ASSERT (SELECT s.detalle='Entrega previa' FROM compras.orden_compra_suministro s WHERE s.id_orden_compra=oc);
    ASSERT (SELECT observaciones_proveedor='Seguimiento previo' FROM compras.orden_compra_seguimiento s WHERE s.id_orden_compra=oc);

    ASSERT NOT EXISTS (SELECT 1 FROM compras.buscar_ordenes_emitidas(5,oc,NULL,NULL,NULL,10,0));
    ASSERT NOT EXISTS (SELECT 1 FROM compras.orden_por_requerimiento(1002,3));
    ASSERT NOT EXISTS (SELECT 1 FROM compras.orden_fecha_entrega(1002));
    ASSERT EXISTS (SELECT 1 FROM compras.buscar_ordenes_emitidas(5,otra,NULL,NULL,NULL,10,0));
    ASSERT compras.dar_baja_orden_compra(1001,otra,0,'empresa')=1, 'Empresa sin CUIT ni RP';
END;
$baja$;
ROLLBACK;
SELECT 'orden_compra_baja: OK' AS resultado;
