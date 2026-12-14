BEGIN;

-- El editor incluye los renglones sin ofertar que el ganador dejo en cero.
-- Las bajas manuales siguen fuera de la comparativa.
CREATE OR REPLACE FUNCTION compras.listar_omitidos_rectificacion_cotizaciones(
    p_requerimiento integer, p_ganador integer)
RETURNS TABLE (id_detalle integer, id_prestacion integer, codigo text, descripcion text)
LANGUAGE sql STABLE AS $func$
    SELECT d.id_detalle, d.id_prestacion, n.codigo::text, n.descripcion::text
      FROM compras.requerimiento_detalle d
      JOIN autorizaciones.nomenclador n ON n.id_prestacion = d.id_prestacion
     WHERE d.id_requerimiento = p_requerimiento AND d.id_prestador = p_ganador
       AND d.cantidad = 0 AND (d.baja_fecha IS NULL OR d.baja_por_adjudicacion IS TRUE)
     ORDER BY d.id_detalle;
$func$;

CREATE OR REPLACE FUNCTION compras.listar_prestadores_rectificacion_cotizacion(
    p_requerimiento integer, p_enviado varchar, p_cotizado varchar)
RETURNS TABLE (id_prestador integer, descripcion text, id_comparativa integer)
LANGUAGE sql STABLE AS $func$
    WITH candidatos AS (
        SELECT n.id_prestador FROM compras.requerimiento_cotizacion_prestador n
         WHERE n.id_requerimiento = p_requerimiento AND n.estado_envio IN ('INCORPORADO', p_enviado, p_cotizado)
        UNION
        SELECT p.id_prestador FROM compras.requerimiento_presupuesto p
         WHERE p.id_requerimiento = p_requerimiento AND p.tipo_documento = 1 AND p.baja_fecha IS NULL
        UNION
        SELECT c.id_prestador FROM compras.requerimiento_comparativa c WHERE c.id_requerimiento = p_requerimiento
    )
    SELECT p.id_prestador, p.descripcion::text, c.id_comparativa
      FROM candidatos a JOIN public.prestador p ON p.id_prestador = a.id_prestador
      LEFT JOIN compras.requerimiento_comparativa c
        ON c.id_requerimiento = p_requerimiento AND c.id_prestador = a.id_prestador
     ORDER BY p.descripcion, p.id_prestador;
$func$;

COMMIT;
