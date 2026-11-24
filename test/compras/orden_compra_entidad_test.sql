\set ON_ERROR_STOP on
-- Partir del fixture orden_compra_normalizacion_test.ps1 -SqlOnly, seguido
-- de orden_seguimiento_test.sql, en una base vacia exclusiva de pruebas.
SET plpgsql.check_asserts = on;
DO $fixture$
BEGIN
    IF current_database() NOT LIKE 'compras_orden_test_edicion_%'
       OR NOT EXISTS (SELECT 1 FROM compras.requerimiento_orden_compra WHERE id_requerimiento=1001) THEN
        RAISE EXCEPTION 'Se requiere el fixture historico aislado de Orden de Compra.';
    END IF;
END;
$fixture$;

INSERT INTO compras.requerimiento_orden_compra_suministro(id_orden_compra, detalle, alta_usr)
SELECT id_orden_compra, 'Entrega de prueba', 'fixture' FROM compras.requerimiento_orden_compra WHERE id_requerimiento=1001;
INSERT INTO compras.requerimiento_orden_compra_seguimiento(id_orden_compra, numero_factura, alta_usr)
SELECT id_orden_compra, '0001-00000001', 'fixture' FROM compras.requerimiento_orden_compra WHERE id_requerimiento=1001;

CREATE TEMP TABLE objetos_oc AS
SELECT c.oid AS objeto, n.anterior, n.nuevo, c.relowner, c.relacl
FROM (VALUES
    ('requerimiento_orden_compra', 'orden_compra'),
    ('requerimiento_orden_compra_detalle', 'orden_compra_detalle'),
    ('requerimiento_orden_compra_suministro', 'orden_compra_suministro'),
    ('requerimiento_orden_compra_seguimiento', 'orden_compra_seguimiento'),
    ('requerimiento_orden_compra_consulta', 'requerimiento_orden_compra_consulta'),
    ('requerimiento_orden_compra_detalle_consulta', 'requerimiento_orden_compra_detalle_consulta')
) AS n(anterior, nuevo)
JOIN pg_class c ON c.oid=to_regclass('compras.' || n.anterior);

CREATE TEMP TABLE claves_oc AS
SELECT oid, conname, conrelid, confrelid, conkey, confkey, conindid, convalidated
FROM pg_constraint
WHERE conrelid IN (SELECT objeto FROM objetos_oc) OR confrelid IN (SELECT objeto FROM objetos_oc);

CREATE TEMP TABLE indices_oc AS
SELECT i.indexrelid, c.relname AS nombre FROM pg_index i JOIN pg_class c ON c.oid=i.indexrelid
WHERE i.indrelid IN (SELECT objeto FROM objetos_oc);

CREATE TEMP TABLE secuencia_oc AS
SELECT nombre, nombre::regclass::oid AS objeto
FROM pg_get_serial_sequence('compras.requerimiento_orden_compra','id_orden_compra') AS s(nombre);

CREATE TEMP TABLE datos_oc(anterior text, datos jsonb);
DO $antes$
DECLARE
    tabla record;
BEGIN
    ASSERT (SELECT count(*) FROM objetos_oc)=6;
    FOR tabla IN SELECT * FROM objetos_oc WHERE anterior<>nuevo LOOP
        EXECUTE format('INSERT INTO datos_oc SELECT $1,to_jsonb(t) FROM compras.%I t',tabla.anterior)
            USING tabla.anterior;
    END LOOP;
    ASSERT (SELECT count(DISTINCT anterior) FROM datos_oc)=4;
END;
$antes$;

\ir ../../docs/sql/compras/20261120_06_orden_compra_entidad.sql
\ir ../../docs/sql/compras/20261120_03_orden_funciones.sql

DO $despues$
DECLARE
    tabla record;
    distintos boolean;
    id_historico integer;
    id_nuevo integer;
BEGIN
    ASSERT NOT EXISTS (
        SELECT 1 FROM objetos_oc o LEFT JOIN pg_class c ON c.oid=to_regclass('compras.' || o.nuevo)
        WHERE c.oid IS DISTINCT FROM o.objeto OR c.relowner IS DISTINCT FROM o.relowner
           OR c.relacl IS DISTINCT FROM o.relacl
           OR (o.anterior<>o.nuevo AND (c.relkind<>'r' OR to_regclass('compras.' || o.anterior) IS NOT NULL))
           OR (o.anterior=o.nuevo AND c.relkind<>'v')
    ), 'Tablas y vistas deben conservar OID, propietario y permisos.';
    ASSERT NOT EXISTS (
        SELECT 1 FROM claves_oc a LEFT JOIN pg_constraint c ON c.oid=a.oid
        WHERE (a.conname,a.conrelid,a.confrelid,a.conkey,a.confkey,a.conindid,a.convalidated)
              IS DISTINCT FROM (c.conname,c.conrelid,c.confrelid,c.conkey,c.confkey,c.conindid,c.convalidated)
    ), 'Deben conservarse las restricciones, sus nombres y sus indices.';
    ASSERT NOT EXISTS (SELECT 1 FROM indices_oc i LEFT JOIN pg_class c ON i.indexrelid=c.oid
                       WHERE c.relname IS DISTINCT FROM i.nombre), 'Los indices deben conservar su nombre y OID.';
    ASSERT (SELECT nombre=pg_get_serial_sequence('compras.orden_compra','id_orden_compra')
                   AND objeto=to_regclass(nombre)::oid FROM secuencia_oc),
        'El serial debe mantener su secuencia y su propiedad.';
    ASSERT (SELECT count(*) FROM information_schema.columns
        WHERE table_schema='compras' AND table_name='orden_compra' AND is_nullable='YES'
          AND column_default IS NULL AND ((column_name='baja_fecha' AND data_type='timestamp without time zone')
            OR (column_name='baja_usr' AND data_type='character varying' AND character_maximum_length=100)))=2;
    ASSERT NOT EXISTS (SELECT 1 FROM compras.orden_compra WHERE baja_fecha IS NOT NULL OR baja_usr IS NOT NULL);

    FOR tabla IN SELECT * FROM objetos_oc WHERE anterior<>nuevo LOOP
        EXECUTE format('WITH antes AS (SELECT datos FROM datos_oc WHERE anterior=$1), '
            'despues AS (SELECT to_jsonb(t)-''baja_fecha''-''baja_usr'' AS datos FROM compras.%I t) '
            'SELECT EXISTS((TABLE antes EXCEPT ALL TABLE despues) UNION ALL '
                         '(TABLE despues EXCEPT ALL TABLE antes))', tabla.nuevo)
            INTO distintos USING tabla.anterior;
        ASSERT NOT distintos, 'Cambios en las filas historicas de ' || tabla.anterior;
    END LOOP;

    SELECT id_orden_compra INTO STRICT id_historico FROM compras.orden_compra WHERE id_requerimiento=1001;
    ASSERT (SELECT compras.orden_requerimiento_origen(id_historico))=1001;
    ASSERT (SELECT id_requerimiento_detalle FROM compras.orden_detalles(id_historico))=2001;
    ASSERT (SELECT numero_factura FROM compras.orden_seguimiento(id_historico))='0001-00000001';
    ASSERT (SELECT detalle FROM compras.orden_suministro(id_historico))='Entrega de prueba';
    ASSERT (SELECT id_requerimiento FROM compras.requerimiento_orden_compra_consulta WHERE id_orden_compra=id_historico)=1001;
    ASSERT (SELECT id_requerimiento_detalle FROM compras.requerimiento_orden_compra_detalle_consulta WHERE id_orden_compra=id_historico)=2001;
    ASSERT compras.confirmar_orden_compra_requerimiento(1001,'fixture')=5;

    SELECT compras.insertar_orden_cabecera(53,53,'fixture',current_date,NULL,NULL,NULL,NULL,NULL,NULL,NULL,current_date)
      INTO STRICT id_nuevo;
    ASSERT id_nuevo > (SELECT max((datos->>'id_orden_compra')::integer) FROM datos_oc WHERE anterior='requerimiento_orden_compra');
    ASSERT compras.insertar_orden_detalle(id_nuevo,1,2053,1,20)=1;
    ASSERT (SELECT compras.orden_requerimiento_origen(id_nuevo))=53;
    ASSERT (SELECT id_requerimiento_detalle FROM compras.orden_detalles(id_nuevo))=2053;
    ASSERT (SELECT estado FROM compras.requerimiento WHERE id_requerimiento=53)=7, 'La sola insercion no confirma.';
    ASSERT compras.confirmar_estado_desde_orden(5,'fixture',53,7)=1;
    ASSERT (SELECT estado FROM compras.requerimiento WHERE id_requerimiento=53)=5;
    ASSERT compras.confirmar_orden_compra_requerimiento(53,'fixture')=5;
END;
$despues$;

UPDATE compras.orden_compra SET baja_fecha=TIMESTAMP '2026-11-20 09:24:00', baja_usr='fixture'
WHERE id_requerimiento=1001;
\ir ../../docs/sql/compras/20261120_06_orden_compra_entidad.sql
DO $reintento$
BEGIN
    ASSERT (SELECT baja_fecha=TIMESTAMP '2026-11-20 09:24:00' AND baja_usr='fixture'
              FROM compras.orden_compra WHERE id_requerimiento=1001);
    ASSERT (SELECT count(*) FROM compras.orden_compra WHERE id_requerimiento=53)=1;
END;
$reintento$;
SELECT 'orden_compra_entidad: OK' AS resultado;
