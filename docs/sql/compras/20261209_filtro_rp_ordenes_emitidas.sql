-- PostgreSQL 9.6.5. Ejecutar antes de utilizar el filtro Numero RP en Orden de Compra.
-- Agrega una sobrecarga de ocho parametros; conserva la funcion existente de siete.
-- No modifica tablas ni datos. El RP se filtra antes de paginar.
BEGIN;
SET LOCAL lock_timeout = '5s';

CREATE OR REPLACE FUNCTION compras.buscar_ordenes_emitidas(
    p_estado integer,
    p_orden integer,
    p_desde date,
    p_hasta date,
    p_sector integer,
    p_cantidad integer,
    p_inicio integer,
    p_rp integer
)
RETURNS TABLE (
    id_orden_compra compras.orden_compra.id_orden_compra%TYPE,
    id_requerimiento compras.orden_compra.id_requerimiento%TYPE,
    alta_fecha compras.orden_compra.alta_fecha%TYPE,
    id_reclamo_prestacional compras.requerimiento_reclamo_prestacional.id_reclamo_prestacional%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE,
    descripcion_empresa compras.requerimiento_presupuesto.descripcion_empresa%TYPE,
    prestador_id_actual public.prestador.id_prestador%TYPE,
    prestador_descripcion_actual public.prestador.descripcion%TYPE,
    prestador_cuit_actual public.prestador.cuit%TYPE,
    empresa_cuit_actual informacion_afip.empresa.cuit%TYPE,
    empresa_razon_actual informacion_afip.empresa.razon_soc%TYPE,
    id_sector compras.requerimiento.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE,
    afiliado_cuil_titular compras.requerimiento.afiliado_cuil_titular%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE,
    afiliado_nombre public.afiliado.nombre%TYPE,
    afiliado_apellido public.afiliado.apellido%TYPE,
    afiliado_no_resuelto text
)
LANGUAGE sql STABLE AS $func$
    SELECT o.id_orden_compra, o.id_requerimiento, o.alta_fecha, rr.id_reclamo_prestacional,
           rp.tipo_documento, rp.empresa_cuit, rp.empresa_sucursal, rp.descripcion_empresa,
           p.id_prestador, p.descripcion, p.cuit, e.cuit, e.razon_soc,
           r.id_sector, s.descripcion, r.afiliado_cuil_titular, r.afiliado_int, a.nombre, a.apellido,
           CASE WHEN r.afiliado_cuil_titular IS NOT NULL AND a.cuil_titular IS NULL
                THEN '[AFILIADO NO RESUELTO]' END
    FROM compras.orden_compra o
    JOIN compras.requerimiento r ON r.id_requerimiento = o.id_requerimiento
    JOIN compras.sector_requerimiento s ON s.id_sector = r.id_sector
    LEFT JOIN compras.requerimiento_presupuesto rp
           ON rp.id_requerimiento_presupuesto = o.id_presupuesto AND rp.id_requerimiento = o.id_requerimiento
    LEFT JOIN public.prestador p ON p.id_prestador = rp.id_prestador
    LEFT JOIN informacion_afip.empresa e ON e.cuit = rp.empresa_cuit AND e.sucursal = rp.empresa_sucursal
    LEFT JOIN compras.requerimiento_reclamo_prestacional rr ON rr.id_requerimiento = o.id_requerimiento
    LEFT JOIN public.afiliado a ON a.cuil_titular = r.afiliado_cuil_titular AND a.inte = r.afiliado_int
    WHERE o.baja_fecha IS NULL AND r.baja_fecha IS NULL AND r.estado = p_estado
      AND (p_orden IS NULL OR o.id_orden_compra = p_orden)
      AND (p_desde IS NULL OR o.alta_fecha >= p_desde)
      AND (p_hasta IS NULL OR o.alta_fecha < p_hasta + interval '1 day')
      AND (p_sector IS NULL OR r.id_sector = p_sector)
      AND (p_rp IS NULL OR rr.id_reclamo_prestacional = p_rp)
    ORDER BY o.alta_fecha DESC, o.id_orden_compra DESC
    LIMIT p_cantidad OFFSET p_inicio;
$func$;

COMMIT;
