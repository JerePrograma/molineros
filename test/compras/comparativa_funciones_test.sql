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
CREATE TABLE compras.requerimiento (id_requerimiento integer PRIMARY KEY, estado integer, modi_usr varchar, baja_fecha timestamp);
CREATE FUNCTION compras.listar_estados_requerimiento() RETURNS TABLE(id integer, descripcion varchar)
LANGUAGE sql AS $$ VALUES (20,'ENVIADO A COTIZAR'::varchar),(30,'COTIZADO'::varchar),
                          (40,'RECLAMO (RP)'::varchar),(50,'ORDEN DE COMPRA'::varchar),
                          (60,'PARA AUTORIZAR'::varchar),(70,'AUTORIZADO'::varchar) $$;
CREATE TABLE public.prestador (id_prestador integer PRIMARY KEY, descripcion varchar);
CREATE TABLE autorizaciones.nomenclador (id_prestacion integer PRIMARY KEY, codigo varchar, descripcion varchar);
CREATE TABLE compras.requerimiento_presupuesto
    (id_requerimiento integer, id_prestador integer, tipo_documento integer, baja_fecha timestamp);
CREATE TABLE compras.requerimiento_detalle (id_detalle serial PRIMARY KEY, id_requerimiento integer,
    id_prestacion integer, cantidad integer NOT NULL DEFAULT 1, precio_unitario_estimado numeric,
    precio_total_estimado numeric, id_prestador integer, modi_fecha timestamp, modi_usr varchar,
    baja_fecha timestamp, baja_usr varchar);
\ir ../../docs/sql/compras/20260923_requerimiento_comparativa.sql
\ir ../../docs/sql/compras/20261203_comparativa_condiciones_no_informadas.sql
\ir ../../docs/sql/compras/20261120_05_comparativa_funciones.sql
\ir ../../docs/sql/compras/20261120_05_comparativa_funciones.sql
\ir ../../docs/sql/compras/20261126_cantidad_adjudicada.sql
\ir ../../docs/sql/compras/20261126_cantidad_adjudicada.sql

BEGIN;
INSERT INTO compras.requerimiento (id_requerimiento) VALUES (14), (15);
INSERT INTO public.prestador VALUES (11, 'A'), (12, 'B'), (13, 'C');
INSERT INTO autorizaciones.nomenclador VALUES (1, '001', 'Uno'), (2, '002', 'Dos');
INSERT INTO compras.requerimiento_presupuesto VALUES
    (14, 12, 1, null), (14, 11, 1, null), (14, 12, 1, null),
    (14, 13, 2, null), (14, 13, 1, now()), (15, 13, 1, null);
INSERT INTO compras.requerimiento_detalle (id_requerimiento, id_prestacion, baja_fecha)
VALUES (14, 1, now()), (15, 2, now());

SAVEPOINT oferta_historica;
DO $oferta$
DECLARE
    cab integer;
BEGIN
    SELECT * INTO STRICT cab FROM compras.guardar_cabecera_comparativa(
            null, null, null, null, null, null, null, 'prueba', 15, 13, 0);
    PERFORM compras.guardar_detalle_comparativa(null, null, 'prueba', cab, 1, 0);
    PERFORM compras.guardar_detalle_comparativa(2, 0.00, 'prueba', cab, 2, 0);
    IF NOT EXISTS (SELECT 1 FROM compras.listar_comparativas(15, 0, false)
                    WHERE id_comparativa = cab AND forma_pago IS NULL AND fecha_presupuesto IS NULL
                      AND plazo_entrega IS NULL AND validez_presupuesto IS NULL AND envio IS NULL
                      AND iva IS NULL AND iibb IS NULL) THEN
        RAISE EXCEPTION 'La oferta debe conservar las condiciones no informadas';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.listar_detalles_comparativa(cab, 15)
                    WHERE id_prestacion = 1 AND id_detalle > 0 AND cantidad IS NULL AND importe_unitario IS NULL)
       OR NOT EXISTS (SELECT 1 FROM compras.listar_detalles_comparativa(cab, 15)
                       WHERE id_prestacion = 2 AND cantidad = 2 AND importe_unitario = 0)
       OR EXISTS (SELECT 1 FROM compras.listar_detalles_comparativa(cab, 15) WHERE id_prestacion = 3) THEN
        RAISE EXCEPTION 'Deben distinguirse no cotizado, cero cotizado y sin cargar';
    END IF;
END;
$oferta$;
ROLLBACK TO SAVEPOINT oferta_historica;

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


-- Un mismo detalle se omite al cerrar y vuelve al reabrir. La baja manual queda archivada.
BEGIN;
INSERT INTO compras.requerimiento (id_requerimiento, estado) VALUES (14, 20);
INSERT INTO public.prestador VALUES (11, 'Ganador'), (12, 'Otro');
INSERT INTO autorizaciones.nomenclador VALUES (1, '001', 'Ofertada'), (2, '9999009', 'Envio'), (3, '003', 'Retirada');
INSERT INTO compras.requerimiento_detalle (id_detalle, id_requerimiento, id_prestacion, cantidad, baja_fecha, baja_usr)
VALUES (101, 14, 1, 10, NULL, NULL), (102, 14, 2, 3, NULL, NULL), (103, 14, 3, 1, now(), 'manual');

DO $test$
DECLARE
    otra integer;
    oferta integer;
    estado_anterior integer;
BEGIN
    SELECT * INTO STRICT otra FROM compras.guardar_cabecera_comparativa(
        current_date, 30, NULL, NULL, NULL, NULL, 0, 'carga', 14, 12, 0);
    SELECT * INTO STRICT oferta FROM compras.guardar_detalle_comparativa(5, 15, 'carga', otra, 2, 0);

    INSERT INTO compras.requerimiento_presupuesto VALUES (14, 12, 1, NULL);
    PERFORM * FROM compras.guardar_detalle_comparativa(1, 100, 'carga', otra, 3, 0);

    FOREACH estado_anterior IN ARRAY ARRAY[30, 40, 50, 60, 70] LOOP
        PERFORM compras.actualizar_detalle_adjudicado(7, 20, 140, 11, 'cierre', 14, 101);
        PERFORM compras.actualizar_detalle_adjudicado(0, 0, 0, 11, 'cierre', 14, 102);
        UPDATE compras.requerimiento SET estado = 30 WHERE id_requerimiento = 14;
        UPDATE compras.requerimiento SET estado = estado_anterior WHERE id_requerimiento = 14;

        IF (SELECT count(*) FROM compras.requerimiento_detalle WHERE id_requerimiento = 14 AND baja_fecha IS NULL) <> 1
           OR NOT EXISTS (SELECT 1 FROM compras.listar_detalles_omitidos_por_adjudicacion(14, 11) WHERE id_detalle = 102)
           OR EXISTS (SELECT 1 FROM compras.listar_detalles_omitidos_por_adjudicacion(14, 12)) THEN
            RAISE EXCEPTION 'La exclusion debe corresponder al detalle y al ganador del cierre';
        END IF;
        IF EXISTS (SELECT 1 FROM compras.listar_detalles_comparativa_reparables(otra, 14) WHERE id_prestacion = 2)
           OR NOT EXISTS (SELECT 1 FROM compras.listar_detalles_comparativa(otra, NULL)
                           WHERE id_detalle = oferta AND id_prestacion = 2 AND cantidad = 5 AND importe_unitario = 15) THEN
            RAISE EXCEPTION 'La oferta de otro prestador debe conservarse y quedar fuera de la reparacion';
        END IF;

        IF (SELECT array_agg(id_detalle) FROM compras.listar_omitidos_ofertados_comparativa(14, 11))
           IS DISTINCT FROM ARRAY[102] THEN
            RAISE EXCEPTION 'La comparativa debe mostrar el envio ofertado y excluir la baja manual';
        END IF;
        PERFORM * FROM compras.guardar_detalle_comparativa(1, 0, 'sin cargo', otra, 2, oferta);
        IF EXISTS (SELECT 1 FROM compras.listar_omitidos_ofertados_comparativa(14, 11)) THEN
            RAISE EXCEPTION 'El envio sin cargo para todos debe quedar fuera de la comparativa';
        END IF;
        PERFORM * FROM compras.guardar_detalle_comparativa(5, 15, 'con cargo', otra, 2, oferta);

        UPDATE compras.requerimiento SET estado = 20, modi_usr = 'reabrir' WHERE id_requerimiento = 14;
        IF NOT EXISTS (SELECT 1 FROM compras.requerimiento_detalle WHERE id_detalle = 101 AND cantidad = 10 AND baja_fecha IS NULL
                           AND id_prestador IS NULL AND precio_total_estimado IS NULL AND cantidad_solicitada IS NULL)
           OR NOT EXISTS (SELECT 1 FROM compras.requerimiento_detalle WHERE id_detalle = 102 AND cantidad = 3
                           AND id_prestador IS NULL AND baja_fecha IS NULL AND cantidad_solicitada IS NULL)
           OR NOT EXISTS (SELECT 1 FROM compras.requerimiento_detalle WHERE id_detalle = 103
                           AND baja_fecha IS NOT NULL AND baja_usr = 'manual')
           OR NOT EXISTS (SELECT 1 FROM compras.listar_detalles_comparativa_reparables(otra, 14)
                           WHERE id_detalle = oferta AND id_prestacion = 2 AND cantidad = 5 AND importe_unitario = 15 AND NOT baja_real) THEN
            RAISE EXCEPTION 'Reapertura desde % inconsistente', estado_anterior;
        END IF;
        -- El nuevo ganador ofrecio cinco, aunque originalmente se pidieron tres.
        PERFORM compras.actualizar_detalle_adjudicado(0, 0, 0, 12, 'segundo', 14, 101);
        PERFORM compras.actualizar_detalle_adjudicado(c.cantidad, c.importe_unitario,
                    c.cantidad * c.importe_unitario, 12, 'segundo', 14, 102)
          FROM compras.listar_detalles_comparativa(otra, 14) c WHERE c.id_detalle = oferta;
        UPDATE compras.requerimiento SET estado = 30 WHERE id_requerimiento = 14;
        IF NOT EXISTS (SELECT 1 FROM compras.requerimiento_detalle
                        WHERE id_detalle = 102 AND baja_fecha IS NULL AND id_prestador = 12
                          AND cantidad_solicitada = 3 AND cantidad = 5 AND precio_total_estimado = 75)
           OR NOT EXISTS (SELECT 1 FROM compras.listar_detalles_omitidos_por_adjudicacion(14, 12)
                           WHERE id_detalle = 101)
           OR (SELECT count(*) FROM compras.requerimiento_detalle WHERE id_requerimiento = 14) <> 3 THEN
            RAISE EXCEPTION 'El segundo ganador no conservo el detalle y su propia oferta';
        END IF;
        UPDATE compras.requerimiento SET estado = 20, modi_usr = 'reabrir' WHERE id_requerimiento = 14;
    END LOOP;
END;
$test$;
ROLLBACK;
