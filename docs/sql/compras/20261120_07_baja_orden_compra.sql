-- PostgreSQL 9.6. Ejecutar el archivo completo despues de 20261120_06_orden_compra_entidad.sql.
-- Conserva la OC, sus renglones, sus asociaciones y el estado del requerimiento.
BEGIN;
SET LOCAL lock_timeout = '5s';

CREATE OR REPLACE FUNCTION compras.buscar_ordenes_emitidas(
    p_estado integer,
    p_orden integer,
    p_desde date,
    p_hasta date,
    p_sector integer,
    p_cantidad integer,
    p_inicio integer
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
    ORDER BY o.alta_fecha DESC, o.id_orden_compra DESC
    LIMIT p_cantidad OFFSET p_inicio;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_por_requerimiento(p_requerimiento integer, p_tipo_presupuesto integer)
RETURNS TABLE (
    id_orden_compra compras.orden_compra.id_orden_compra%TYPE,
    id_requerimiento compras.orden_compra.id_requerimiento%TYPE,
    alta_fecha compras.orden_compra.alta_fecha%TYPE,
    alta_usr compras.orden_compra.alta_usr%TYPE,
    modi_fecha compras.orden_compra.modi_fecha%TYPE,
    modi_usr compras.orden_compra.modi_usr%TYPE,
    version_edicion compras.orden_compra.version_edicion%TYPE,
    fecha_emision compras.orden_compra.fecha_emision%TYPE,
    fecha_estimada_entrega compras.orden_compra.fecha_estimada_entrega%TYPE,
    condicion compras.orden_compra.condicion%TYPE,
    forma_pago compras.orden_compra.forma_pago%TYPE,
    plazo_pago compras.orden_compra.plazo_pago%TYPE,
    entrega compras.orden_compra.entrega%TYPE,
    plazo_entrega compras.requerimiento_comparativa.plazo_entrega%TYPE,
    observaciones compras.orden_compra.observaciones%TYPE,
    iva compras.orden_compra.iva%TYPE,
    iibb compras.orden_compra.iibb%TYPE,
    solicitante compras.requerimiento.alta_usr%TYPE,
    id_reclamo_prestacional compras.requerimiento_reclamo_prestacional.id_reclamo_prestacional%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    id_prestador compras.requerimiento_presupuesto.id_prestador%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE,
    descripcion_empresa compras.requerimiento_presupuesto.descripcion_empresa%TYPE,
    prestador_id_actual public.prestador.id_prestador%TYPE,
    prestador_descripcion_actual public.prestador.descripcion%TYPE,
    prestador_cuit_actual public.prestador.cuit%TYPE,
    empresa_cuit_actual informacion_afip.empresa.cuit%TYPE,
    empresa_razon_actual informacion_afip.empresa.razon_soc%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT o.id_orden_compra
         , o.id_requerimiento
         , o.alta_fecha
         , o.alta_usr
         , o.modi_fecha
         , o.modi_usr
         , o.version_edicion
         , o.fecha_emision
         , o.fecha_estimada_entrega
         , o.condicion
         , o.forma_pago
         , o.plazo_pago
         , o.entrega
         , c.plazo_entrega
         , o.observaciones
         , o.iva
         , o.iibb
         , r.alta_usr AS solicitante
         , rr.id_reclamo_prestacional
         , rp.tipo_documento
         , rp.id_prestador
         , rp.empresa_cuit
         , rp.empresa_sucursal
         , rp.descripcion_empresa
         , p.id_prestador AS prestador_id_actual
         , p.descripcion AS prestador_descripcion_actual
         , p.cuit AS prestador_cuit_actual
         , e.cuit AS empresa_cuit_actual
         , e.razon_soc AS empresa_razon_actual
    FROM compras.orden_compra AS o
         INNER JOIN compras.requerimiento AS r ON r.id_requerimiento = o.id_requerimiento
         LEFT JOIN compras.requerimiento_presupuesto AS rp ON rp.id_requerimiento_presupuesto = o.id_presupuesto
                                                          AND rp.id_requerimiento = o.id_requerimiento
         LEFT JOIN public.prestador AS p ON p.id_prestador = rp.id_prestador
         LEFT JOIN informacion_afip.empresa AS e ON e.cuit = rp.empresa_cuit
                                                AND e.sucursal = rp.empresa_sucursal
         LEFT JOIN compras.requerimiento_comparativa AS c ON c.id_requerimiento = rp.id_requerimiento
                                                         AND c.id_prestador = rp.id_prestador
                                                         AND rp.tipo_documento = p_tipo_presupuesto
         LEFT JOIN compras.requerimiento_reclamo_prestacional AS rr ON rr.id_requerimiento = o.id_requerimiento
    WHERE o.id_requerimiento = p_requerimiento AND o.baja_fecha IS NULL;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_fecha_entrega(p_requerimiento integer)
RETURNS TABLE (
    id_orden_compra compras.orden_compra.id_orden_compra%TYPE,
    id_requerimiento compras.orden_compra.id_requerimiento%TYPE,
    fecha_estimada_entrega compras.orden_compra.fecha_estimada_entrega%TYPE,
    version_edicion compras.orden_compra.version_edicion%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT id_orden_compra
         , id_requerimiento
         , fecha_estimada_entrega
         , version_edicion
    FROM compras.orden_compra
    WHERE id_requerimiento = p_requerimiento AND baja_fecha IS NULL;
$func$;

-- El Helper valida rol y estado y toma los locks del circuito de OC en esta transaccion.
-- Resultado: 1 baja confirmada, 0 datos/version no vigentes, -1 movimiento financiero vinculado.
CREATE OR REPLACE FUNCTION compras.dar_baja_orden_compra(
    p_requerimiento integer, p_orden integer, p_version integer, p_usuario varchar
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $baja$
DECLARE
    orden record;
    v_cuit varchar;
    imputada boolean;
    consulta_completa boolean := false;
BEGIN
    IF NULLIF(btrim(p_usuario), '') IS NULL OR length(p_usuario) > 100 THEN
        RETURN 0;
    END IF;

    PERFORM 1 FROM compras.orden_compra
     WHERE id_orden_compra = p_orden AND id_requerimiento = p_requerimiento
       AND baja_fecha IS NULL AND version_edicion = p_version FOR UPDATE;
    IF NOT FOUND THEN
        RETURN 0;
    END IF;

    -- Mismos datos de origen y tipo de presupuesto empresa (3) que la consulta del portal.
    SELECT * INTO STRICT orden FROM compras.orden_por_requerimiento(p_requerimiento, 3);
    v_cuit := replace(btrim(CASE WHEN orden.tipo_documento = 3 THEN orden.empresa_cuit
                               ELSE orden.prestador_cuit_actual END), '-', '');
    IF v_cuit !~ '^[0-9]{11}$' THEN
        v_cuit := NULL;
    END IF;

    -- Las OC historicas de Liquidaciones pueden tener el mismo numero.
    IF EXISTS (
        SELECT 1 FROM public.liquidacion l
        LEFT JOIN public.prestador pr ON pr.id_prestador = l.id_prestador
         WHERE l.id_orden_compra = p_orden AND l.alta_fecha >= orden.alta_fecha AND l.baja_fecha IS NULL
           AND (replace(btrim(pr.cuit), '-', '') = v_cuit
                OR (v_cuit IS NULL AND l.id_prestador = orden.id_prestador))
    ) THEN
        RETURN -1;
    END IF;

    IF orden.id_reclamo_prestacional > 0 THEN
        -- Una imputacion directa al RP o a sus prestaciones puede preceder a la factura.
        IF EXISTS (
            SELECT 1 FROM public.liquidacion_reclamo_prestacional lr
             WHERE lr.baja_fecha IS NULL AND EXISTS (
                   SELECT 1 FROM compras.requerimiento_reclamo_prestacional rr
                   JOIN autorizaciones.reclamos_prestacionales rp ON rp.id = rr.id_reclamo_prestacional
                    WHERE rr.id_requerimiento = p_requerimiento AND rp.id = orden.id_reclamo_prestacional
                      AND rr.estado = 'VINCULADO' AND rr.baja_fecha IS NULL AND rp.baja_fecha IS NULL)
               AND (
                   lr.id_reclamo_prestacional = orden.id_reclamo_prestacional
                OR lr.id_reclamos_prestacional_prestaciones IN (
                    SELECT p.id FROM autorizaciones.reclamos_prestacionales_prestaciones p
                     WHERE p.id_reclamo_prestacional = orden.id_reclamo_prestacional))
        ) THEN
            RETURN -1;
        END IF;

        IF v_cuit IS NOT NULL THEN
            -- Consulta Gral puede usar temporales. Como el lector JDBC de seguimiento,
            -- revertir solo esta lectura antes de confirmar la baja en la misma conexion.
            BEGIN
                SELECT EXISTS (
                    SELECT 1 FROM compras.orden_consulta_contable(p_orden, orden.id_reclamo_prestacional, v_cuit, 3) c
                     WHERE c.id_liquidacion > 0 OR c.id_orden_pago > 0
                ) INTO imputada;
                consulta_completa := true;
                RAISE SQLSTATE 'P0701' USING MESSAGE = 'Fin de lectura contable de la OC.';
            EXCEPTION WHEN SQLSTATE 'P0701' THEN
                IF NOT consulta_completa THEN RAISE; END IF;
            END;
            IF imputada THEN RETURN -1; END IF;
        END IF;
    END IF;

    UPDATE compras.orden_compra SET baja_fecha = LOCALTIMESTAMP, baja_usr = btrim(p_usuario),
                                    version_edicion = version_edicion + 1
     WHERE id_orden_compra = p_orden AND id_requerimiento = p_requerimiento
       AND baja_fecha IS NULL AND version_edicion = p_version;
    IF FOUND THEN RETURN 1; END IF;
    RETURN 0;
END;
$baja$;

COMMIT;
