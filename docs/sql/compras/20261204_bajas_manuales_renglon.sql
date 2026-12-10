BEGIN;

-- Recuperacion pre-RP de un renglon comercial dado de baja por el operador.
CREATE OR REPLACE FUNCTION compras.renglones_baja_manual(p_req integer, p_detalle integer)
RETURNS TABLE(id_detalle integer, id_prestacion integer, id_tipo_prestacion integer,
    id_tipo_nomenclador integer, codigo varchar, descripcion varchar, cantidad integer, observaciones varchar)
LANGUAGE plpgsql VOLATILE AS $renglon$
BEGIN
    IF p_detalle IS NOT NULL THEN
        PERFORM 1 FROM compras.requerimiento_detalle d
         WHERE d.id_requerimiento=p_req AND d.id_detalle=p_detalle FOR UPDATE;
    END IF;
    RETURN QUERY SELECT b.id_detalle,b.id_prestacion,b.id_tipo_prestacion::integer,b.id_tipo_nomenclador,
           b.codigo_nomenclador::varchar,b.descripcion_nomenclador::varchar,b.cantidad,b.observaciones::varchar
      FROM compras.requerimiento_detalle b
     WHERE b.id_requerimiento=p_req AND (p_detalle IS NULL OR b.id_detalle=p_detalle)
       AND b.baja_fecha IS NOT NULL AND b.baja_por_adjudicacion IS NOT TRUE
       AND b.tipo_item='NOMENCLADOR' AND b.id_prestacion > 0 AND b.cantidad > 0
       AND NOT EXISTS (SELECT 1 FROM compras.requerimiento_detalle_sustitucion s
                        WHERE s.id_requerimiento=p_req AND s.id_detalle_anterior=b.id_detalle)
       AND NOT EXISTS (SELECT 1 FROM compras.requerimiento_detalle a WHERE a.id_requerimiento=p_req
                       AND a.id_prestacion=b.id_prestacion AND a.baja_fecha IS NULL)
     ORDER BY b.baja_fecha DESC,b.id_detalle DESC;
END;
$renglon$;

COMMIT;
