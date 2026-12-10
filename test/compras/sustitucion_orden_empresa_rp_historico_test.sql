-- Parte de un clon de la fixture de OC de noviembre con la OC empresarial del requerimiento 1001.
\set ON_ERROR_STOP on
DO $base$
BEGIN
    IF current_database() NOT LIKE 'compras_orden_test_edicion_sustitucion_empresa%' OR
       NOT EXISTS (SELECT 1 FROM compras.orden_por_requerimiento(1001,3) WHERE tipo_documento=3) THEN
        RAISE EXCEPTION 'Se requiere una base aislada de OC empresarial de noviembre.';
    END IF;
END;
$base$;
\ir ../../docs/sql/compras/20261120_09_correo_orden_compra.sql
\ir ../../docs/sql/compras/20261204_sustitucion_orden_adjudicado.sql

BEGIN;
-- La fixture de padrones de noviembre omite tablas externas sin movimientos.
CREATE TABLE IF NOT EXISTS public.comprobante(id integer);
CREATE TABLE IF NOT EXISTS public.comprobante_liquidacion(id integer);
CREATE TABLE IF NOT EXISTS public.comprobante_orden_pago_ospim(id integer);
CREATE TABLE IF NOT EXISTS public.orden_pago_ospim(id integer);
CREATE TABLE IF NOT EXISTS public.orden_pago_ospim_liquidaciones(id integer);
-- El cotejo financiero completo tiene su propia prueba de dos sesiones.
DROP FUNCTION compras.orden_consulta_contable(integer,integer,varchar,integer);
CREATE FUNCTION compras.orden_consulta_contable(integer,integer,varchar,integer)
RETURNS TABLE(id_liquidacion int,id_orden_pago int) LANGUAGE sql AS $$ SELECT NULL::integer,NULL::integer WHERE false $$;

DO $empresa$
DECLARE
    vigente record;
    anterior integer;
    nueva integer;
    presupuesto integer;
    estado_inicial integer;
    archivo bytea := decode('255044462D312E34','hex');
    rp_original jsonb;
    prestacion_original jsonb;
BEGIN
    SELECT estado INTO STRICT estado_inicial FROM compras.requerimiento WHERE id_requerimiento=1001;
    INSERT INTO autorizaciones.reclamos_prestacionales(id) VALUES(83001);
    INSERT INTO autorizaciones.reclamos_prestacionales_prestaciones(id,id_reclamo_prestacional) VALUES(83101,83001);
    INSERT INTO compras.requerimiento_reclamo_prestacional(id_requerimiento,id_reclamo_prestacional,estado)
        VALUES(1001,83001,'VINCULADO');
    SELECT to_jsonb(p) INTO STRICT rp_original FROM autorizaciones.reclamos_prestacionales p WHERE id=83001;
    SELECT to_jsonb(p) INTO STRICT prestacion_original FROM autorizaciones.reclamos_prestacionales_prestaciones p WHERE id=83101;
    UPDATE compras.requerimiento_presupuesto SET empresa_cuit='30222222223',descripcion_empresa='Empresa anterior'
        WHERE id_requerimiento=1001 AND tipo_documento=3;
    SELECT * INTO STRICT vigente FROM compras.orden_por_requerimiento(1001,3);
    anterior := vigente.id_orden_compra;
    IF vigente.id_reclamo_prestacional IS DISTINCT FROM 83001 OR vigente.tipo_documento IS DISTINCT FROM 3 THEN
        RAISE EXCEPTION 'La OC original no muestra el RP historico de la empresa.';
    END IF;
    PERFORM compras.preparar_sustitucion_orden(1001,anterior,vigente.version_edicion,'abm','Empresa anterior',archivo);
    UPDATE compras.requerimiento_presupuesto SET empresa_adjudicada=false WHERE id_requerimiento=1001 AND tipo_documento=3;
    INSERT INTO compras.requerimiento_presupuesto(id_requerimiento,tipo_documento,empresa_adjudicada,empresa_cuit,descripcion_empresa)
        VALUES(1001,3,true,'30333333334','Empresa nueva') RETURNING id_requerimiento_presupuesto INTO presupuesto;
    SELECT * INTO STRICT nueva FROM compras.insertar_orden_cabecera(1001,presupuesto,'abm',CURRENT_DATE,
                NULL,NULL,NULL,NULL,NULL,0,0,NULL);
    PERFORM compras.insertar_orden_detalle(nueva,1,2001,2,29.75);
    PERFORM compras.completar_sustitucion_orden(1001,anterior,nueva,presupuesto,'abm');
    SET CONSTRAINTS ALL IMMEDIATE;
    SELECT * INTO STRICT vigente FROM compras.orden_por_requerimiento(1001,3);
    IF anterior=nueva OR vigente.id_orden_compra IS DISTINCT FROM nueva OR vigente.id_reclamo_prestacional IS DISTINCT FROM 83001
       OR vigente.empresa_cuit IS DISTINCT FROM '30333333334' OR vigente.tipo_documento IS DISTINCT FROM 3
       OR (SELECT estado FROM compras.requerimiento WHERE id_requerimiento=1001) IS DISTINCT FROM estado_inicial
       OR NOT EXISTS (SELECT 1 FROM compras.orden_compra_sustitucion WHERE id_orden_anterior=anterior AND id_orden_nueva=nueva
                       AND id_reclamo_prestacional=83001 AND pdf_original=archivo AND original->'origen'->>'empresa_cuit'='30222222223')
       OR (SELECT to_jsonb(p) FROM autorizaciones.reclamos_prestacionales p WHERE id=83001) IS DISTINCT FROM rp_original
       OR (SELECT to_jsonb(p) FROM autorizaciones.reclamos_prestacionales_prestaciones p WHERE id=83101) IS DISTINCT FROM prestacion_original THEN
        RAISE EXCEPTION 'La sustitucion altero el RP, su prestacion, el archivo o los datos comerciales de las OC.';
    END IF;
END;
$empresa$;
ROLLBACK;
\echo SUSTITUCION_ORDEN_EMPRESA_RP_HISTORICO_OK
