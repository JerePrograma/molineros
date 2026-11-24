-- Comparativas de Compras. PostgreSQL 9.6. Instalar antes de actualizar el Java.
BEGIN;

CREATE OR REPLACE FUNCTION compras.listar_comparativas(
    p_requerimiento integer, p_prestador integer, p_recuperacion boolean)
RETURNS TABLE (
    id_comparativa integer, prestador_id integer, descripcion text, fecha_presupuesto date,
    forma_pago integer, plazo_entrega text, validez_presupuesto integer, envio text,
    iva numeric, iibb numeric
) LANGUAGE sql STABLE AS $func$
    SELECT c.id_comparativa, p.id_prestador, p.descripcion::text, c.fecha_presupuesto, c.forma_pago,
           c.plazo_entrega::text, c.validez_presupuesto, c.envio::text, c.iva, c.iibb
    FROM public.prestador p
    LEFT JOIN compras.requerimiento_comparativa c
      ON c.id_requerimiento = p_requerimiento AND c.id_prestador = p.id_prestador
    -- Solo la grilla necesita una fila por presupuesto vigente, incluidos los repetidos.
    LEFT JOIN compras.requerimiento_presupuesto rp
      ON NOT p_recuperacion AND p_prestador <= 0
     AND rp.id_requerimiento = p_requerimiento AND rp.id_prestador = p.id_prestador
     AND rp.tipo_documento = 1 AND rp.baja_fecha IS NULL
    WHERE (p_recuperacion AND c.id_prestador IS NOT NULL)
       OR (NOT p_recuperacion AND ((p_prestador > 0 AND p.id_prestador = p_prestador)
                                   OR (p_prestador <= 0 AND rp.id_prestador IS NOT NULL)))
    ORDER BY CASE WHEN p_recuperacion THEN c.id_comparativa ELSE p.id_prestador END;
$func$;

CREATE OR REPLACE FUNCTION compras.listar_detalles_comparativa(
    p_comparativa integer, p_requerimiento_recuperacion integer)
RETURNS TABLE (
    id_detalle integer, id_prestacion integer, cantidad integer, importe_unitario numeric,
    codigo text, descripcion text, baja_real boolean
) LANGUAGE sql STABLE AS $func$
    SELECT cd.id_detalle, cd.id_prestacion, cd.cantidad, cd.importe_unitario,
           n.codigo::text, n.descripcion::text,
           EXISTS (SELECT 1 FROM compras.requerimiento_detalle d
                    WHERE d.id_requerimiento = p_requerimiento_recuperacion
                      AND d.id_prestacion = cd.id_prestacion AND d.baja_fecha IS NOT NULL)
      FROM compras.requerimiento_comparativa_detalle cd
      LEFT JOIN autorizaciones.nomenclador n
        ON p_requerimiento_recuperacion IS NOT NULL AND n.id_prestacion = cd.id_prestacion
     WHERE cd.id_comparativa = p_comparativa
     ORDER BY cd.id_prestacion;
$func$;

-- Ambas escrituras devuelven solamente las filas efectivamente insertadas o actualizadas.
CREATE OR REPLACE FUNCTION compras.guardar_cabecera_comparativa(
    p_fecha_presupuesto date, p_forma_pago integer, p_plazo_entrega text,
    p_validez_presupuesto integer, p_envio text, p_iva numeric, p_iibb numeric,
    p_usuario text, p_requerimiento integer, p_prestador integer, p_comparativa integer)
RETURNS SETOF integer LANGUAGE plpgsql VOLATILE AS $func$
BEGIN
    IF p_comparativa = 0 THEN
        RETURN QUERY
            INSERT INTO compras.requerimiento_comparativa
                (fecha_presupuesto, forma_pago, plazo_entrega, validez_presupuesto, envio,
                 iva, iibb, alta_usr, id_requerimiento, id_prestador)
            VALUES (p_fecha_presupuesto, p_forma_pago, p_plazo_entrega,
                    p_validez_presupuesto, p_envio, p_iva, p_iibb, p_usuario,
                    p_requerimiento, p_prestador)
            RETURNING id_comparativa;
    ELSE
        RETURN QUERY
            UPDATE compras.requerimiento_comparativa
               SET fecha_presupuesto = p_fecha_presupuesto, forma_pago = p_forma_pago,
                   plazo_entrega = p_plazo_entrega, validez_presupuesto = p_validez_presupuesto,
                   envio = p_envio, iva = p_iva, iibb = p_iibb,
                   modi_usr = p_usuario, modi_fecha = now()
             WHERE id_requerimiento = p_requerimiento AND id_prestador = p_prestador
               AND id_comparativa = p_comparativa
            RETURNING id_comparativa;
    END IF;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.guardar_detalle_comparativa(
    p_cantidad integer, p_importe_unitario numeric, p_usuario text,
    p_comparativa integer, p_prestacion integer, p_detalle integer)
RETURNS SETOF integer LANGUAGE plpgsql VOLATILE AS $func$
BEGIN
    IF p_detalle = 0 THEN
        RETURN QUERY
            INSERT INTO compras.requerimiento_comparativa_detalle
                (cantidad, importe_unitario, alta_usr, id_comparativa, id_prestacion)
            VALUES (p_cantidad, p_importe_unitario, p_usuario, p_comparativa, p_prestacion)
            RETURNING id_detalle;
    ELSE
        RETURN QUERY
            UPDATE compras.requerimiento_comparativa_detalle
               SET cantidad = p_cantidad, importe_unitario = p_importe_unitario,
                   modi_usr = p_usuario, modi_fecha = now()
             WHERE id_comparativa = p_comparativa AND id_prestacion = p_prestacion
               AND id_detalle = p_detalle
            RETURNING id_detalle;
    END IF;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.eliminar_detalle_comparativa(p_detalle integer)
RETURNS void LANGUAGE sql VOLATILE AS $func$
    DELETE FROM compras.requerimiento_comparativa_detalle WHERE id_detalle = p_detalle;
$func$;

COMMIT;
