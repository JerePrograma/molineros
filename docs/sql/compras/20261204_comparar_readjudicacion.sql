-- PostgreSQL 9.6. Aplicar despues de 20261204_reabrir_cotizacion_sin_rp.sql.
BEGIN;

CREATE OR REPLACE FUNCTION compras.listar_adjudicacion_anterior(p_req integer)
RETURNS TABLE(id_detalle integer, id_prestador integer, origen text, cantidad numeric,
              unitario numeric, subtotal numeric, omitido boolean)
LANGUAGE sql STABLE STRICT AS $comparar$
    WITH vigentes AS (
        SELECT d.id_detalle, d.id_prestador, d.cantidad::numeric,
               d.precio_unitario_estimado AS unitario, d.precio_total_estimado AS subtotal,
               d.baja_por_adjudicacion IS TRUE AS omitido
          FROM compras.requerimiento_detalle d
         WHERE d.id_requerimiento = p_req AND (d.baja_fecha IS NULL OR d.baja_por_adjudicacion IS TRUE)
    ), ciclos AS (
        SELECT h.fecha, h.transaccion_id, 'reapertura de cotización'::text AS origen,
               h.adjudicacion_anterior AS detalles, NULL::integer AS orden, NULL::integer AS prestador
          FROM compras.requerimiento_reapertura_cotizacion h WHERE h.id_requerimiento = p_req
        UNION ALL
        SELECT h.reapertura_fecha, h.transaccion_id, 'baja de RP', h.adjudicacion_anterior->'detalles', NULL, NULL
          FROM compras.requerimiento_reclamo_prestacional_historial h
         WHERE h.id_requerimiento = p_req AND NOT EXISTS (
             SELECT 1 FROM compras.orden_compra_reapertura oc
              WHERE oc.id_reclamo_prestacional = h.id_reclamo_prestacional AND oc.transaccion_id = h.transaccion_id)
        UNION ALL
        SELECT o.baja_fecha, h.transaccion_id,
               CASE WHEN rp.id_reclamo_prestacional IS NULL THEN 'orden de compra' ELSE 'baja de OC y RP' END,
               rp.adjudicacion_anterior->'detalles', o.id_orden_compra, p.id_prestador
          FROM compras.orden_compra o JOIN compras.orden_compra_reapertura h USING (id_orden_compra)
          LEFT JOIN compras.requerimiento_reclamo_prestacional_historial rp
               ON rp.id_requerimiento = o.id_requerimiento AND rp.id_reclamo_prestacional = h.id_reclamo_prestacional
              AND rp.transaccion_id = h.transaccion_id
          LEFT JOIN compras.requerimiento_presupuesto p ON p.id_requerimiento_presupuesto = o.id_presupuesto
               AND p.id_requerimiento = o.id_requerimiento
         WHERE o.id_requerimiento = p_req AND o.baja_fecha IS NOT NULL
    ), ultimo AS (
        SELECT * FROM ciclos WHERE NOT EXISTS (SELECT 1 FROM vigentes WHERE id_prestador IS NOT NULL)
         ORDER BY fecha DESC, transaccion_id DESC LIMIT 1
    ), anterior AS (
        SELECT v.id_detalle, v.id_prestador, 'vigente'::text AS origen, v.cantidad, v.unitario, v.subtotal, v.omitido
          FROM vigentes v
         WHERE EXISTS (
                    SELECT 1 FROM vigentes WHERE id_prestador IS NOT NULL)
        UNION ALL
        SELECT (d->>'id_detalle')::integer, (d->>'id_prestador')::integer, u.origen,
               coalesce((d->>'cantidad')::numeric, CASE
                   WHEN u.prestador = (d->>'id_prestador')::integer AND od.precio_unitario > 0
                        AND od.precio_unitario = (d->>'precio_unitario_estimado')::numeric
                        AND od.cantidad * od.precio_unitario = (d->>'precio_total_estimado')::numeric
                   THEN od.cantidad END),
               (d->>'precio_unitario_estimado')::numeric, (d->>'precio_total_estimado')::numeric,
               (d->>'baja_por_adjudicacion')::boolean IS TRUE
          FROM ultimo u CROSS JOIN LATERAL jsonb_array_elements(
               CASE WHEN jsonb_typeof(u.detalles) = 'array' THEN u.detalles ELSE '[]'::jsonb END) d
          LEFT JOIN compras.orden_compra_detalle od ON od.id_orden_compra = u.orden
               AND od.id_requerimiento_detalle = (d->>'id_detalle')::integer
        UNION ALL
        SELECT d.id_requerimiento_detalle, u.prestador, u.origen, d.cantidad, d.precio_unitario,
               round(d.cantidad * d.precio_unitario, 2), false
          FROM ultimo u JOIN compras.orden_compra_detalle d ON d.id_orden_compra = u.orden
         WHERE u.origen = 'orden de compra'
    ), ganador AS (
        SELECT min(a.id_prestador) AS id FROM anterior a WHERE NOT a.omitido
        HAVING count(DISTINCT a.id_prestador) = 1 AND min(a.id_prestador) > 0
           AND count(a.id_prestador) = count(*)
    )
    SELECT a.id_detalle, g.id, a.origen, a.cantidad, a.unitario, a.subtotal, a.omitido
      FROM anterior a CROSS JOIN ganador g
     WHERE NOT EXISTS (SELECT 1 FROM anterior GROUP BY id_detalle HAVING count(*) > 1)
     ORDER BY a.id_detalle;
$comparar$;

COMMIT;
