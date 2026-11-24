-- PostgreSQL 9.6. Aplicar despues de 20261119_reapertura_rp.sql y antes de las funciones 01 a 05.
-- Acepta las cuatro tablas de OC originales o ya renombradas. Continuar en el orden de 20261120_instalar_funciones_compras.psql.
-- Conservar las vistas *_consulta, las claves de origen y el ciclo de autorizacion.
-- Coordinar el cambio con los clientes que aun ejecuten SQL directo sobre las tablas.
BEGIN;
SET LOCAL lock_timeout = '5s';
SET LOCAL standard_conforming_strings = on;

DO $entidad_oc$
DECLARE
    funcion record;
    cuerpo text;
    -- Solo nombres de relacion completos y calificados. Mantener las vistas y otros sufijos.
    patron text := '\mcompras\s*[.]\s*requerimiento_(orden_compra(?:_detalle|_suministro|_seguimiento)?)\M';
BEGIN
    IF to_regclass('compras.requerimiento_orden_compra') IS NOT NULL THEN
        ALTER TABLE compras.requerimiento_orden_compra RENAME TO orden_compra;
        ALTER TABLE compras.requerimiento_orden_compra_detalle RENAME TO orden_compra_detalle;
        ALTER TABLE compras.requerimiento_orden_compra_suministro RENAME TO orden_compra_suministro;
        ALTER TABLE compras.requerimiento_orden_compra_seguimiento RENAME TO orden_compra_seguimiento;
    END IF;

    -- Tambien en un reintento se exigen las cuatro tablas y el retiro del prefijo anterior.
    IF (SELECT count(*) FROM pg_catalog.pg_tables WHERE schemaname = 'compras'
         AND tablename IN ('orden_compra', 'orden_compra_detalle',
                           'orden_compra_suministro', 'orden_compra_seguimiento')) <> 4
       OR EXISTS (SELECT 1 FROM pg_catalog.pg_tables WHERE schemaname = 'compras'
                   AND tablename IN ('requerimiento_orden_compra', 'requerimiento_orden_compra_detalle',
                                     'requerimiento_orden_compra_suministro', 'requerimiento_orden_compra_seguimiento')) THEN
        RAISE EXCEPTION 'La familia de tablas de Orden de Compra difiere del esquema esperado.';
    END IF;

    ALTER TABLE compras.orden_compra
        ADD COLUMN IF NOT EXISTS baja_fecha timestamp without time zone,
        ADD COLUMN IF NOT EXISTS baja_usr varchar(100);
    IF (SELECT count(*) FROM pg_catalog.pg_attribute
         WHERE attrelid = 'compras.orden_compra'::regclass AND attnum > 0 AND NOT attisdropped
           AND NOT attnotnull AND NOT atthasdef
           AND ((attname = 'baja_fecha' AND format_type(atttypid, atttypmod) = 'timestamp without time zone')
             OR (attname = 'baja_usr' AND format_type(atttypid, atttypmod) = 'character varying(100)'))) <> 2 THEN
        RAISE EXCEPTION 'Las columnas de baja de compras.orden_compra difieren del contrato esperado.';
    END IF;

    -- Las vistas y las FK referencian OID. Los cuerpos SQL/PLpgSQL se almacenan como texto.
    -- Reinstalar solo los cuerpos afectados tal como existen en esta base, con sus atributos.
    FOR funcion IN
        SELECT p.oid, p.prosrc
          FROM pg_catalog.pg_proc p
          JOIN pg_catalog.pg_namespace n ON n.oid = p.pronamespace
          JOIN pg_catalog.pg_language l ON l.oid = p.prolang
         WHERE n.nspname = 'compras' AND l.lanname IN ('sql', 'plpgsql')
           AND p.prosrc ~ patron
         ORDER BY p.oid
    LOOP
        cuerpo := regexp_replace(funcion.prosrc, patron, 'compras.\1', 'g');
        EXECUTE replace(pg_get_functiondef(funcion.oid), funcion.prosrc, cuerpo);
    END LOOP;
END;
$entidad_oc$;

COMMIT;
