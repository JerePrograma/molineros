-- Ejecutar en una base sintetica vacia con psql -v ON_ERROR_STOP=1.
BEGIN;
DO $entorno$
BEGIN
    IF current_database() <> 'compras_test_comparar_adjudicacion' OR to_regnamespace('compras') IS NOT NULL THEN
        RAISE EXCEPTION 'Se requiere la base aislada y vacia de esta prueba';
    END IF;
END;
$entorno$;
CREATE SCHEMA compras;
CREATE TABLE compras.requerimiento_detalle(id_requerimiento int, id_detalle int, id_prestador int, cantidad int,
    precio_unitario_estimado numeric, precio_total_estimado numeric, baja_fecha timestamp, baja_por_adjudicacion boolean);
CREATE TABLE compras.requerimiento_reapertura_cotizacion(id_requerimiento int, fecha timestamp,
    transaccion_id bigint, adjudicacion_anterior jsonb);
CREATE TABLE compras.requerimiento_reclamo_prestacional_historial(id_requerimiento int, id_reclamo_prestacional int,
    reapertura_fecha timestamp, transaccion_id bigint, adjudicacion_anterior jsonb);
CREATE TABLE compras.orden_compra(id_orden_compra int, id_presupuesto int, id_requerimiento int, baja_fecha timestamp);
CREATE TABLE compras.orden_compra_reapertura(id_orden_compra int, id_reclamo_prestacional int, transaccion_id bigint);
CREATE TABLE compras.requerimiento_presupuesto(id_requerimiento_presupuesto int, id_requerimiento int, id_prestador int);
CREATE TABLE compras.orden_compra_detalle(id_orden_compra int, id_requerimiento_detalle int, cantidad numeric, precio_unitario numeric);
COMMIT;
\ir ../../docs/sql/compras/20261204_comparar_readjudicacion.sql
BEGIN;
INSERT INTO compras.requerimiento_reapertura_cotizacion VALUES
 (1,'2000-01-01',10,'[{"id_detalle":11,"id_prestador":50,"cantidad":5,"precio_unitario_estimado":9,"precio_total_estimado":45}]'),
 (2,'2000-01-03',12,'[{"id_detalle":21,"id_prestador":52,"cantidad":5,"precio_unitario_estimado":0,"precio_total_estimado":0},
                        {"id_detalle":22,"baja_por_adjudicacion":true}]'),
 (3,'2000-01-01',10,'[{"id_detalle":31,"id_prestador":51,"cantidad":4}]'),
 (6,'2000-01-01',10,'[{"id_detalle":61,"id_prestador":51},{"id_detalle":62,"id_prestador":52}]');
INSERT INTO compras.requerimiento_detalle VALUES
 (1,11,88,4,4.2,16.8,NULL,false),(1,12,NULL,12,NULL,NULL,'2000-01-01',true),(2,21,NULL,8,NULL,NULL,NULL,false);
INSERT INTO compras.requerimiento_reclamo_prestacional_historial VALUES
 (2,20,'2000-01-01',9,'{"detalles":[{"id_detalle":21,"id_prestador":51,"precio_unitario_estimado":12}]}'),
 (3,30,'2000-01-02',11,'{"detalles":[{"id_detalle":31,"id_prestador":53,"precio_unitario_estimado":15,"precio_total_estimado":30}]}'),
 (4,40,'2000-01-03',12,'{"detalles":[{"id_detalle":41,"id_prestador":54,"precio_unitario_estimado":5,"precio_total_estimado":15},
                                                 {"id_detalle":42,"id_prestador":54,"precio_unitario_estimado":12,"precio_total_estimado":24}]}');
INSERT INTO compras.orden_compra VALUES(40,401,4,'2000-01-02'),(50,501,5,'2000-01-03');
INSERT INTO compras.orden_compra_reapertura VALUES(40,40,12),(50,NULL,20);
INSERT INTO compras.requerimiento_presupuesto VALUES(401,4,54),(501,5,55);
INSERT INTO compras.orden_compra_detalle VALUES(40,41,3,5),(40,42,9,8),(50,51,2,3.333);
DO $prueba$
BEGIN
    IF (SELECT count(*) FROM compras.listar_adjudicacion_anterior(1)) <> 2 OR NOT EXISTS (
        SELECT 1 FROM compras.listar_adjudicacion_anterior(1) WHERE id_detalle=11 AND id_prestador=88
               AND origen='vigente' AND subtotal=16.8) THEN RAISE EXCEPTION 'Prioridad de la vigente'; END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.listar_adjudicacion_anterior(2)
                    WHERE id_detalle=21 AND id_prestador=52 AND cantidad=5 AND unitario=0 AND subtotal=0 AND NOT omitido)
        OR NOT EXISTS (SELECT 1 FROM compras.listar_adjudicacion_anterior(2) WHERE id_detalle=22 AND omitido)
        OR EXISTS (SELECT 1 FROM compras.listar_adjudicacion_anterior(2) WHERE id_detalle=31)
        THEN RAISE EXCEPTION 'Ultimo cierre, cero, omitido y aislamiento'; END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.listar_adjudicacion_anterior(3)
                    WHERE id_detalle=31 AND id_prestador=53 AND cantidad IS NULL AND unitario=15 AND subtotal=30)
        THEN RAISE EXCEPTION 'Snapshot legacy del RP'; END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.listar_adjudicacion_anterior(4)
                    WHERE id_detalle=41 AND origen='baja de OC y RP' AND cantidad=3 AND unitario=5)
        OR NOT EXISTS (SELECT 1 FROM compras.listar_adjudicacion_anterior(4)
                    WHERE id_detalle=42 AND cantidad IS NULL AND unitario=12 AND subtotal=24)
        OR NOT EXISTS (SELECT 1 FROM compras.listar_adjudicacion_anterior(5)
                    WHERE id_detalle=51 AND id_prestador=55 AND cantidad=2 AND subtotal=6.67)
        THEN RAISE EXCEPTION 'OC con y sin RP'; END IF;
    IF EXISTS (SELECT 1 FROM compras.listar_adjudicacion_anterior(6))
        OR EXISTS (SELECT 1 FROM compras.listar_adjudicacion_anterior(7))
        THEN RAISE EXCEPTION 'Historial ambiguo o ausente'; END IF;
END;
$prueba$;
ROLLBACK;
BEGIN;
DROP FUNCTION compras.listar_adjudicacion_anterior(integer);
DROP TABLE compras.requerimiento_detalle, compras.requerimiento_reapertura_cotizacion,
           compras.requerimiento_reclamo_prestacional_historial, compras.orden_compra,
           compras.orden_compra_reapertura, compras.requerimiento_presupuesto, compras.orden_compra_detalle;
DROP SCHEMA compras RESTRICT;
COMMIT;
\echo COMPARAR_READJUDICACION_OK
