\set ON_ERROR_STOP on
-- Ejecutar en una base de prueba vacia con psql -f.
DO $test$
BEGIN
    IF current_database() NOT LIKE 'compras_test_comparativa%'
       OR EXISTS (SELECT 1 FROM pg_namespace WHERE nspname IN ('compras', 'autorizaciones'))
       OR to_regclass('public.prestador') IS NOT NULL THEN
        RAISE EXCEPTION 'La prueba requiere una base compras_test_comparativa* vacia';
    END IF;
END;
$test$;
CREATE SCHEMA compras;
CREATE SCHEMA autorizaciones;
CREATE TABLE compras.requerimiento (id_requerimiento integer PRIMARY KEY);
CREATE TABLE public.prestador (id_prestador integer PRIMARY KEY, descripcion varchar);
CREATE TABLE autorizaciones.nomenclador (id_prestacion integer PRIMARY KEY, codigo varchar, descripcion varchar);
CREATE TABLE compras.requerimiento_presupuesto
    (id_requerimiento integer, id_prestador integer, tipo_documento integer, baja_fecha timestamp);
CREATE TABLE compras.requerimiento_detalle (id_requerimiento integer, id_prestacion integer, baja_fecha timestamp);
\ir ../../docs/sql/compras/20260923_requerimiento_comparativa.sql
\ir ../../docs/sql/compras/20261120_05_comparativa_funciones.sql
\ir ../../docs/sql/compras/20261120_05_comparativa_funciones.sql

BEGIN;
INSERT INTO compras.requerimiento VALUES (14), (15);
INSERT INTO public.prestador VALUES (11, 'A'), (12, 'B'), (13, 'C');
INSERT INTO autorizaciones.nomenclador VALUES (1, '001', 'Uno'), (2, '002', 'Dos');
INSERT INTO compras.requerimiento_presupuesto VALUES
    (14, 12, 1, null), (14, 11, 1, null), (14, 12, 1, null),
    (14, 13, 2, null), (14, 13, 1, now()), (15, 13, 1, null);
INSERT INTO compras.requerimiento_detalle VALUES (14, 1, now()), (15, 2, now());

DO $test$
DECLARE
    cabecera integer;
    detalle integer;
    otra integer;
    proveedores integer[];
    bajas boolean[];
BEGIN
    SELECT * INTO STRICT cabecera FROM compras.guardar_cabecera_comparativa(
        current_date, 30, null, null, null, null, 0, 'alta', 14, 13, 0);
    SELECT * INTO STRICT otra FROM compras.guardar_cabecera_comparativa(
        current_date, 30, '48h', 7, null, 21.25, 0, 'alta', 14, 11, 0);

    SELECT array_agg(prestador_id) INTO proveedores FROM compras.listar_comparativas(14, 0, false);
    IF proveedores IS DISTINCT FROM ARRAY[11,12,12] THEN RAISE EXCEPTION 'Presupuestos vigentes: %', proveedores; END IF;
    SELECT array_agg(prestador_id) INTO proveedores FROM compras.listar_comparativas(14, 0, true);
    IF proveedores IS DISTINCT FROM ARRAY[13,11] THEN RAISE EXCEPTION 'Orden recuperacion: %', proveedores; END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.listar_comparativas(14, 12, false)
                   WHERE descripcion = 'B' AND id_comparativa IS NULL) THEN RAISE EXCEPTION 'Prestador sin cabecera'; END IF;
    IF EXISTS (SELECT 1 FROM compras.listar_comparativas(14, 99, false)) THEN RAISE EXCEPTION 'Prestador inexistente'; END IF;

    IF EXISTS (SELECT 1 FROM compras.guardar_cabecera_comparativa(
        null, 20, null, null, null, null, null, 'cambio', 15, 13, cabecera)) THEN RAISE EXCEPTION 'Otro requerimiento'; END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.guardar_cabecera_comparativa(
        null, 20, null, null, null, null, null, 'cambio', 14, 13, cabecera)) THEN RAISE EXCEPTION 'Cabecera sin actualizar'; END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.requerimiento_comparativa WHERE id_comparativa = cabecera
                   AND fecha_presupuesto IS NULL AND iibb IS NULL AND alta_usr = 'alta' AND modi_usr = 'cambio'
                   AND forma_pago = 20 AND modi_fecha IS NOT NULL) THEN RAISE EXCEPTION 'Auditoria o nulos de cabecera'; END IF;

    SELECT * INTO STRICT detalle FROM compras.guardar_detalle_comparativa(null, 1.25, 'alta', cabecera, 1, 0);
    PERFORM * FROM compras.guardar_detalle_comparativa(4, null, 'alta', cabecera, 2, 0);
    IF EXISTS (SELECT 1 FROM compras.guardar_detalle_comparativa(8, 11.50, 'cambio', otra, 1, detalle)) THEN
        RAISE EXCEPTION 'Actualizacion cruzada de detalle';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.guardar_detalle_comparativa(8, 11.50, 'cambio', cabecera, 1, detalle)) THEN
        RAISE EXCEPTION 'Detalle sin actualizar';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.requerimiento_comparativa_detalle WHERE id_detalle = detalle
                   AND cantidad = 8 AND importe_unitario = 11.50 AND modi_usr = 'cambio' AND modi_fecha IS NOT NULL) THEN
        RAISE EXCEPTION 'Auditoria o contenido de detalle';
    END IF;
    SELECT array_agg(baja_real) INTO bajas FROM compras.listar_detalles_comparativa(cabecera, 14);
    IF bajas IS DISTINCT FROM ARRAY[true,false] THEN RAISE EXCEPTION 'Bajas por requerimiento: %', bajas; END IF;
    IF EXISTS (SELECT 1 FROM compras.listar_detalles_comparativa(cabecera, null) WHERE codigo IS NOT NULL OR baja_real) THEN
        RAISE EXCEPTION 'Detalle normal consulto la baja historica';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.listar_detalles_comparativa(cabecera, 14)
                   WHERE codigo = '001' AND descripcion = 'Uno') THEN RAISE EXCEPTION 'Datos del nomenclador'; END IF;
    PERFORM compras.eliminar_detalle_comparativa(detalle);
    PERFORM compras.eliminar_detalle_comparativa(detalle);
    IF (SELECT count(*) FROM compras.listar_detalles_comparativa(cabecera, null)) <> 1 THEN
        RAISE EXCEPTION 'Borrado o reintento';
    END IF;
END;
$test$;
ROLLBACK;

DO $test$
BEGIN
    IF EXISTS (SELECT 1 FROM compras.requerimiento_comparativa)
       OR EXISTS (SELECT 1 FROM compras.requerimiento_comparativa_detalle) THEN
        RAISE EXCEPTION 'El rollback dejo datos';
    END IF;
END;
$test$;
