-- Base de Compras con las migraciones de OC y reapertura de RP instaladas.
-- Una factura cargada en el RP se conserva al darlo de baja.
BEGIN;
SET LOCAL lock_timeout = '5s';

DO $base$
BEGIN
    PERFORM 'compras.validar_dependencias_reapertura_rp(integer,integer)'::regprocedure;
    PERFORM o.id_requerimiento, o.baja_fecha FROM compras.orden_compra o LIMIT 0;
END;
$base$;

CREATE OR REPLACE FUNCTION compras.validar_dependencias_reapertura_rp(
    p_req integer, p_rp integer
) RETURNS void LANGUAGE plpgsql AS $dep$
BEGIN
    -- Las asociaciones financieras pueden referenciar la cabecera o un item
    -- del RP. Serializar con sus escritores por ambas claves referenciadas.
    PERFORM id FROM autorizaciones.reclamos_prestacionales_prestaciones
     WHERE id_reclamo_prestacional = p_rp ORDER BY id FOR UPDATE;
    IF EXISTS (SELECT 1 FROM compras.orden_compra WHERE id_requerimiento = p_req AND baja_fecha IS NULL) THEN
        RAISE EXCEPTION 'El requerimiento ya tiene una Orden de Compra.' USING ERRCODE = 'P4001';
    END IF;
    IF compras.tiene_imputacion_financiera_rp(p_rp) THEN
        RAISE EXCEPTION 'El RP tiene una imputacion de liquidacion o reintegro.' USING ERRCODE = 'P4004';
    END IF;
    IF EXISTS (SELECT 1 FROM compras.requerimiento_autorizacion_notificacion WHERE id_requerimiento = p_req) THEN
        RAISE EXCEPTION 'Ya existe un envio de autorizacion registrado o pendiente.' USING ERRCODE = 'P4006';
    END IF;
END;
$dep$;

COMMIT;
