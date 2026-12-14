BEGIN;
SET LOCAL lock_timeout = '5s';

ALTER TABLE compras.orden_compra ADD COLUMN IF NOT EXISTS lugar_entrega varchar(500);

CREATE OR REPLACE FUNCTION compras.orden_datos_entrega(p_requerimiento integer)
RETURNS TABLE (
    id_orden_compra compras.orden_compra.id_orden_compra%TYPE,
    id_requerimiento compras.orden_compra.id_requerimiento%TYPE,
    fecha_estimada_entrega date, version_edicion integer, lugar_entrega varchar
)
LANGUAGE sql STABLE AS $func$
    SELECT oc.id_orden_compra, oc.id_requerimiento, oc.fecha_estimada_entrega,
           oc.version_edicion, oc.lugar_entrega
    FROM compras.orden_compra oc
    WHERE oc.id_requerimiento = p_requerimiento AND oc.baja_fecha IS NULL;
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_orden_cabecera(
    p_requerimiento integer, p_presupuesto integer, p_usuario text, p_emision date,
    p_condicion text, p_forma_pago text, p_plazo_pago text, p_entrega text,
    p_observaciones text, p_iva numeric, p_iibb numeric, p_fecha_entrega date, p_lugar text
)
RETURNS SETOF integer LANGUAGE sql VOLATILE AS $func$
    INSERT INTO compras.orden_compra (
        id_requerimiento, id_presupuesto, alta_usr, fecha_emision, condicion, forma_pago,
        plazo_pago, entrega, observaciones, iva, iibb, fecha_estimada_entrega, lugar_entrega
    ) VALUES (
        p_requerimiento, p_presupuesto, p_usuario, p_emision, p_condicion, p_forma_pago,
        p_plazo_pago, p_entrega, p_observaciones, p_iva, p_iibb, p_fecha_entrega,
        NULLIF(btrim(p_lugar), '')
    )
    RETURNING id_orden_compra;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_orden_entrega(
    p_fecha date, p_lugar text, p_usuario text, p_orden integer,
    p_requerimiento integer, p_version integer
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.orden_compra
    SET fecha_estimada_entrega = p_fecha, lugar_entrega = NULLIF(btrim(p_lugar), ''),
        modi_fecha = now(), modi_usr = p_usuario, version_edicion = version_edicion + 1
    WHERE id_orden_compra = p_orden AND id_requerimiento = p_requerimiento
      AND version_edicion = p_version AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

COMMIT;
