-- Fixture aislada en PostgreSQL 9.6; la semilla queda disponible para la prueba de dos sesiones.
\set ON_ERROR_STOP on
BEGIN;
DO $base$
BEGIN
    IF current_database() NOT LIKE 'compras_test_sustitucion_orden%' OR
       (to_regnamespace('compras') IS NOT NULL AND to_regclass('compras.fixture_sustitucion_orden') IS NULL) THEN
        RAISE EXCEPTION 'Se requiere una base aislada de prueba de sustitucion';
    END IF;
END;
$base$;
CREATE SCHEMA IF NOT EXISTS compras;
CREATE TABLE IF NOT EXISTS compras.fixture_sustitucion_orden (id integer PRIMARY KEY);
CREATE TABLE IF NOT EXISTS compras.requerimiento(id_requerimiento integer PRIMARY KEY, estado integer);
CREATE TABLE IF NOT EXISTS compras.orden_compra(id_orden_compra integer PRIMARY KEY, id_requerimiento integer NOT NULL,
    id_presupuesto integer NOT NULL, alta_fecha timestamp NOT NULL, baja_fecha timestamp, baja_usr varchar(100),
    version_edicion integer NOT NULL, id_rp integer, tipo integer, prestador integer, cuit varchar,
    email_proveedor_estado varchar(12), email_proveedor_reserva varchar, fecha_email_proveedor timestamp);
CREATE UNIQUE INDEX IF NOT EXISTS ix_oc_unica_activa ON compras.orden_compra(id_requerimiento) WHERE baja_fecha IS NULL;
CREATE TABLE IF NOT EXISTS compras.orden_compra_detalle(id_orden_compra integer REFERENCES compras.orden_compra,
    id_requerimiento_detalle integer, orden integer, descripcion varchar, cantidad integer, precio_unitario numeric);
CREATE TABLE IF NOT EXISTS compras.orden_compra_suministro(id_orden_compra integer PRIMARY KEY REFERENCES compras.orden_compra,
    recepcion_suministro varchar);
CREATE TABLE IF NOT EXISTS compras.orden_compra_seguimiento(id_orden_compra integer PRIMARY KEY REFERENCES compras.orden_compra,
    id_liquidacion integer, id_orden_pago integer, estado_liquidacion varchar, estado_pago varchar);
CREATE TABLE IF NOT EXISTS public.prestador(id_prestador int PRIMARY KEY,cuit varchar);
CREATE TABLE IF NOT EXISTS public.liquidacion(id_orden_compra int, id_prestador int, alta_fecha timestamp, baja_fecha timestamp);
CREATE TABLE IF NOT EXISTS public.comprobante(id integer);
CREATE TABLE IF NOT EXISTS public.comprobante_liquidacion(id integer);
CREATE TABLE IF NOT EXISTS public.comprobante_orden_pago_ospim(id integer);
CREATE TABLE IF NOT EXISTS public.orden_pago_ospim(id integer);
CREATE TABLE IF NOT EXISTS public.orden_pago_ospim_liquidaciones(id integer);
CREATE TABLE IF NOT EXISTS compras.fixture_contable(id_orden int, id_liquidacion int, id_orden_pago int);
CREATE OR REPLACE FUNCTION compras.bloquear_requerimiento_reclamo_prestacional(integer) RETURNS void LANGUAGE sql AS $f$
    SELECT pg_advisory_xact_lock(4123,$1);
$f$;
CREATE OR REPLACE FUNCTION compras.bloquear_filas_orden(integer) RETURNS void LANGUAGE plpgsql AS $f$
BEGIN PERFORM 1 FROM compras.orden_compra WHERE id_requerimiento=$1 FOR UPDATE; END;
$f$;
CREATE OR REPLACE FUNCTION compras.orden_por_requerimiento(integer,integer)
RETURNS TABLE(id_orden_compra int,id_reclamo_prestacional int,tipo_documento int,empresa_cuit varchar,
              prestador_cuit_actual varchar,alta_fecha timestamp,id_prestador int)
LANGUAGE sql STABLE AS $f$
  SELECT o.id_orden_compra,o.id_rp,o.tipo,o.cuit,o.cuit,o.alta_fecha,o.prestador
    FROM compras.orden_compra o WHERE o.id_requerimiento=$1 AND o.baja_fecha IS NULL;
$f$;
CREATE OR REPLACE FUNCTION compras.orden_detalles(integer)
RETURNS TABLE(id_requerimiento_detalle int, descripcion varchar, cantidad int, precio_unitario numeric)
LANGUAGE sql STABLE AS $f$
   SELECT d.id_requerimiento_detalle,d.descripcion,d.cantidad,d.precio_unitario FROM compras.orden_compra_detalle d WHERE d.id_orden_compra=$1;
$f$;
CREATE OR REPLACE FUNCTION compras.orden_consulta_contable(integer,integer,varchar,integer)
RETURNS TABLE(id_liquidacion int,id_orden_pago int) LANGUAGE sql AS $f$
   SELECT d.id_liquidacion,d.id_orden_pago FROM compras.fixture_contable d WHERE d.id_orden=$1;
$f$;
INSERT INTO compras.requerimiento VALUES (1401,8),(1402,8) ON CONFLICT DO NOTHING;
INSERT INTO compras.orden_compra(id_orden_compra,id_requerimiento,id_presupuesto,alta_fecha,version_edicion,id_rp,tipo,prestador,cuit,email_proveedor_estado,fecha_email_proveedor) VALUES
    (91,1401,501,'2000-01-01',3,71,1,10,'20111111112','ENVIADO','2000-01-02'),
    (92,1402,502,'2000-01-01',2,NULL,3,NULL,'30222222223',NULL,NULL) ON CONFLICT DO NOTHING;
INSERT INTO compras.orden_compra_detalle SELECT 91,101,1,'Linea original',3,17.0
  WHERE NOT EXISTS(SELECT 1 FROM compras.orden_compra_detalle WHERE id_orden_compra=91);
INSERT INTO compras.orden_compra_detalle SELECT 92,111,1,'Servicio original',2,30.0
  WHERE NOT EXISTS(SELECT 1 FROM compras.orden_compra_detalle WHERE id_orden_compra=92);
INSERT INTO public.prestador VALUES(10,'20111111112'),(20,'30333333334') ON CONFLICT DO NOTHING;
COMMIT;
\ir ../../docs/sql/compras/20261204_sustitucion_orden_adjudicado.sql

BEGIN;
DO $casos$
DECLARE
    archivo bytea := decode('255044462D312E34','hex');
    fallo boolean;
BEGIN
    IF compras.impedimento_sustitucion_orden(1401,91) IS NOT NULL THEN RAISE EXCEPTION 'El correo enviado no impide sustituir'; END IF;
    INSERT INTO public.liquidacion VALUES(91,20,'2000-01-02',NULL);
    IF compras.impedimento_sustitucion_orden(1401,91) IS NOT NULL THEN RAISE EXCEPTION 'Colision con OC de otro emisor'; END IF;
    INSERT INTO public.liquidacion VALUES(91,10,'2000-01-02',NULL);
    IF coalesce(compras.impedimento_sustitucion_orden(1401,91), '') NOT LIKE 'Liquidaciones%' THEN RAISE EXCEPTION 'Liquidacion directa'; END IF;
    DELETE FROM public.liquidacion;
    INSERT INTO compras.fixture_contable VALUES(91,NULL,1222);
    IF coalesce(compras.impedimento_sustitucion_orden(1401,91), '') NOT LIKE 'Liquidaciones%' THEN RAISE EXCEPTION 'Pago de factura'; END IF;
    DELETE FROM compras.fixture_contable;
    INSERT INTO compras.orden_compra_suministro VALUES(91,'PARCIALMENTE');
    IF coalesce(compras.impedimento_sustitucion_orden(1401,91), '') NOT LIKE 'Gestion de Suministro%' THEN RAISE EXCEPTION 'Entrega parcial'; END IF;
    UPDATE compras.orden_compra_suministro SET recepcion_suministro='NO';
    INSERT INTO compras.orden_compra_seguimiento VALUES(91,NULL,NULL,NULL,'PAGADO');
    IF coalesce(compras.impedimento_sustitucion_orden(1401,91), '') NOT LIKE 'Liquidaciones%' THEN RAISE EXCEPTION 'Pago registrado'; END IF;
    DELETE FROM compras.orden_compra_seguimiento;
    fallo := false;
    BEGIN
        PERFORM compras.preparar_sustitucion_orden(1401,91,3,'abm','Anterior',archivo);
        SET CONSTRAINTS ALL IMMEDIATE;
    EXCEPTION WHEN raise_exception THEN fallo := true;
    END;
    IF NOT fallo OR EXISTS(SELECT 1 FROM compras.orden_compra_sustitucion) OR
       NOT EXISTS(SELECT 1 FROM compras.orden_compra WHERE id_orden_compra=91 AND baja_fecha IS NULL)
       THEN RAISE EXCEPTION 'Rollback del primer paso sin reemplazo'; END IF;
    PERFORM compras.preparar_sustitucion_orden(1401,91,3,'abm','Anterior',archivo);
    INSERT INTO compras.orden_compra(id_orden_compra,id_requerimiento,id_presupuesto,alta_fecha,version_edicion,id_rp,tipo,prestador,cuit)
        VALUES(95,1401,503,now(),0,71,1,20,'30333333334');
    IF compras.completar_sustitucion_orden(1401,91,95,503,'abm') <> 95 THEN RAISE EXCEPTION 'Vinculo'; END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.orden_compra_sustitucion WHERE id_orden_anterior=91 AND id_orden_nueva=95
            AND pdf_original=archivo AND proveedor='Anterior' AND id_reclamo_prestacional=71
            AND original->'renglones'->0->>'descripcion'='Linea original'
            AND original->'orden'->>'email_proveedor_estado'='ENVIADO') THEN RAISE EXCEPTION 'Archivo saliente'; END IF;
    IF NOT EXISTS(SELECT 1 FROM compras.orden_compra WHERE id_orden_compra=95 AND fecha_email_proveedor IS NULL AND id_rp=71)
        OR (SELECT estado FROM compras.requerimiento WHERE id_requerimiento=1401)<>8 THEN RAISE EXCEPTION 'Nueva sin correo y mismo estado'; END IF;
    PERFORM compras.preparar_sustitucion_orden(1402,92,2,'abm','Empresa',archivo);
    INSERT INTO compras.orden_compra(id_orden_compra,id_requerimiento,id_presupuesto,alta_fecha,version_edicion,tipo,cuit)
        VALUES(96,1402,504,now(),0,3,'30444444445');
    PERFORM compras.completar_sustitucion_orden(1402,92,96,504,'abm');
    SET CONSTRAINTS ALL IMMEDIATE;
END;
$casos$;
ROLLBACK;
\echo SUSTITUCION_ORDEN_ADJUDICADO_OK
