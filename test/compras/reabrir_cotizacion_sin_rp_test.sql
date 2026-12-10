-- Ejecutar en el fixture sintetico de reapertura con la migracion instalada.
BEGIN;
DO $prueba$
DECLARE
    req integer;
    renglon integer;
    proveedor integer;
    revision timestamp;
    conservadas integer;
    resultado integer;
BEGIN
    IF current_database() !~ '^compras_orden_test_rp_' THEN
        RAISE EXCEPTION 'La prueba requiere una base sintetica de reapertura.';
    END IF;
    SELECT r.id_requerimiento, d.id_detalle, d.id_prestador, coalesce(r.modi_fecha,r.alta_fecha)
      INTO STRICT req, renglon, proveedor, revision
      FROM compras.requerimiento r JOIN compras.requerimiento_detalle d USING (id_requerimiento)
     WHERE r.estado = 3 AND r.baja_fecha IS NULL AND d.baja_fecha IS NULL AND d.id_prestador IS NOT NULL
       AND NOT EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional v
                        WHERE v.id_requerimiento = r.id_requerimiento)
       AND NOT EXISTS (SELECT 1 FROM compras.orden_compra o
                        WHERE o.id_requerimiento = r.id_requerimiento AND o.baja_fecha IS NULL)
       AND NOT EXISTS (SELECT 1 FROM compras.requerimiento_autorizacion_notificacion n
                        WHERE n.id_requerimiento = r.id_requerimiento)
     ORDER BY r.id_requerimiento, d.id_detalle LIMIT 1;
    SELECT count(*) INTO conservadas FROM compras.requerimiento_presupuesto
     WHERE id_requerimiento = req AND baja_fecha IS NULL;
    IF conservadas < 1 THEN RAISE EXCEPTION 'El fixture debe tener presupuesto original.'; END IF;

    IF compras.reabrir_cotizacion_sin_rp(req,revision - interval '1 second','qa','revision vieja') <> 0
       OR compras.reabrir_cotizacion_sin_rp(req,revision,'qa',' ') <> 0 THEN
        RAISE EXCEPTION 'Admitio una revision obsoleta o un motivo vacio.';
    END IF;
    -- Reserva posterior a la apertura de la pantalla. El rechazo debe conservar el expediente.
    INSERT INTO compras.requerimiento_reclamo_prestacional
           (id_requerimiento,estado,token_reserva,reserva_fecha,alta_usr)
    VALUES (req,'RESERVADO','prueba-sin-rp',now(),'qa');
    resultado := compras.reabrir_cotizacion_sin_rp(req,revision,'qa','reserva en curso');
    IF resultado <> -1 OR EXISTS (SELECT 1 FROM compras.requerimiento_reapertura_cotizacion
                                  WHERE id_requerimiento = req AND transaccion_id = txid_current()) THEN
        RAISE EXCEPTION 'No rechazo la reserva actual de RP.';
    END IF;
    DELETE FROM compras.requerimiento_reclamo_prestacional
     WHERE id_requerimiento = req AND estado = 'RESERVADO' AND token_reserva = 'prueba-sin-rp';
    -- Una cantidad adjudicada diferente debe volver a su valor solicitado.
    UPDATE compras.requerimiento_detalle SET cantidad_solicitada = cantidad + 1 WHERE id_detalle = renglon;
    resultado := compras.reabrir_cotizacion_sin_rp(req,revision,'qa','Revisar presupuesto actualizado');
    IF resultado <> 1 OR (SELECT estado FROM compras.requerimiento WHERE id_requerimiento=req) <> 2
       OR NOT EXISTS (SELECT 1 FROM compras.requerimiento_reapertura_cotizacion h
                       WHERE h.id_requerimiento=req AND h.usuario='qa' AND h.estado_origen=3 AND h.estado_destino=2
                         AND h.motivo='Revisar presupuesto actualizado'
                         AND EXISTS (SELECT 1 FROM jsonb_array_elements(h.adjudicacion_anterior) anterior
                                      JOIN compras.requerimiento_detalle d ON d.id_detalle = (anterior->>'id_detalle')::integer
                                     WHERE d.id_detalle = renglon AND d.id_prestador IS NULL
                                       AND d.cantidad = (anterior->>'cantidad_solicitada')::numeric
                                       AND (anterior->>'id_prestador')::integer = proveedor))
       OR (SELECT count(*) FROM compras.requerimiento_presupuesto WHERE id_requerimiento=req AND baja_fecha IS NULL) <> conservadas THEN
        RAISE EXCEPTION 'Fallo la reapertura, la restauracion o la auditoria.';
    END IF;
    IF compras.reabrir_cotizacion_sin_rp(req,revision,'qa','doble envio') <> 0 THEN
        RAISE EXCEPTION 'Se proceso dos veces la reapertura.';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.listar_reaperturas_cotizacion(req)
                   WHERE usuario = 'qa' AND motivo = 'Revisar presupuesto actualizado'
                     AND prestadores = proveedor::text AND fecha IS NOT NULL) THEN
        RAISE EXCEPTION 'La consulta del expediente no devuelve la reapertura confirmada.';
    END IF;
END;
$prueba$;
ROLLBACK;
