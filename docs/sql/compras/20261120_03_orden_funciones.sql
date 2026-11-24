-- Acceso JDBC de Ordenes de Compra y seguimiento (PostgreSQL 9.6).
BEGIN;

CREATE OR REPLACE FUNCTION compras.orden_proveedor_emitida(p_orden integer, p_requerimiento integer)
RETURNS TABLE (
    id_prestador compras.requerimiento_presupuesto.id_prestador%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT p.id_prestador
         , p.empresa_cuit
         , p.empresa_sucursal
    FROM compras.requerimiento_presupuesto AS p
         INNER JOIN compras.orden_compra AS o ON o.id_presupuesto = p.id_requerimiento_presupuesto
                                                           AND o.id_requerimiento = p.id_requerimiento
    WHERE o.id_orden_compra = p_orden
      AND o.id_requerimiento = p_requerimiento;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_proveedor_presupuesto(
    p_presupuesto integer,
    p_requerimiento integer
)
RETURNS TABLE (
    id_prestador compras.requerimiento_presupuesto.id_prestador%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT p.id_prestador
         , p.empresa_cuit
         , p.empresa_sucursal
    FROM compras.requerimiento_presupuesto AS p
    WHERE p.id_requerimiento_presupuesto = p_presupuesto
      AND p.id_requerimiento = p_requerimiento;
$func$;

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

CREATE OR REPLACE FUNCTION compras.orden_suministro(p_orden integer)
RETURNS TABLE (
    id_orden_compra compras.orden_compra_suministro.id_orden_compra%TYPE,
    fecha_contacto compras.orden_compra_suministro.fecha_contacto%TYPE,
    persona_contactada compras.orden_compra_suministro.persona_contactada%TYPE,
    medio_contacto compras.orden_compra_suministro.medio_contacto%TYPE,
    detalle compras.orden_compra_suministro.detalle%TYPE,
    respuesta_1 compras.orden_compra_suministro.respuesta_1%TYPE,
    respuesta_2 compras.orden_compra_suministro.respuesta_2%TYPE,
    respuesta_3 compras.orden_compra_suministro.respuesta_3%TYPE,
    respuesta_4 compras.orden_compra_suministro.respuesta_4%TYPE,
    respuesta_5 compras.orden_compra_suministro.respuesta_5%TYPE,
    recepcion_suministro compras.orden_compra_suministro.recepcion_suministro%TYPE,
    satisfaccion_entrega compras.orden_compra_suministro.satisfaccion_entrega%TYPE,
    alta_fecha compras.orden_compra_suministro.alta_fecha%TYPE,
    alta_usr compras.orden_compra_suministro.alta_usr%TYPE,
    modi_fecha compras.orden_compra_suministro.modi_fecha%TYPE,
    modi_usr compras.orden_compra_suministro.modi_usr%TYPE,
    version_edicion compras.orden_compra_suministro.version_edicion%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT id_orden_compra
         , fecha_contacto
         , persona_contactada
         , medio_contacto
         , detalle
         , respuesta_1
         , respuesta_2
         , respuesta_3
         , respuesta_4
         , respuesta_5
         , recepcion_suministro
         , satisfaccion_entrega
         , alta_fecha
         , alta_usr
         , modi_fecha
         , modi_usr
         , version_edicion
    FROM compras.orden_compra_suministro
    WHERE id_orden_compra = p_orden;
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

CREATE OR REPLACE FUNCTION compras.orden_fechas_documento(p_requerimiento integer, p_tipo integer)
RETURNS TABLE (
    fecha_documento compras.requerimiento_presupuesto.fecha_documento%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT fecha_documento
    FROM compras.requerimiento_presupuesto
    WHERE id_requerimiento = p_requerimiento
      AND tipo_documento = p_tipo
      AND baja_fecha IS NULL;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_detalles(p_orden integer)
RETURNS TABLE (
    id_requerimiento_detalle compras.orden_compra_detalle.id_requerimiento_detalle%TYPE,
    cantidad compras.orden_compra_detalle.cantidad%TYPE,
    precio_unitario compras.orden_compra_detalle.precio_unitario%TYPE,
    tipo_item compras.requerimiento_detalle.tipo_item%TYPE,
    observaciones compras.requerimiento_detalle.observaciones%TYPE,
    nomenclador_id_actual autorizaciones.nomenclador.id_prestacion%TYPE,
    nomenclador_codigo_actual autorizaciones.nomenclador.codigo%TYPE,
    nomenclador_descripcion_actual autorizaciones.nomenclador.descripcion%TYPE,
    medicamento_id_actual public.medicamentos.id_medicamento%TYPE,
    medicamento_troquel_actual public.medicamentos.troquel%TYPE,
    medicamento_nombre_actual public.medicamentos.nombre%TYPE,
    medicamento_presentacion_actual public.medicamentos.presentacion%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT od.id_requerimiento_detalle
         , od.cantidad
         , od.precio_unitario
         , d.tipo_item
         , d.observaciones
         , n.id_prestacion AS nomenclador_id_actual
         , n.codigo AS nomenclador_codigo_actual
         , CASE WHEN n.id_prestacion IS NOT NULL
                THEN COALESCE(NULLIF(btrim(d.descripcion_nomenclador), ''), n.descripcion)
           END AS nomenclador_descripcion_actual
         , m.id_medicamento AS medicamento_id_actual
         , m.troquel AS medicamento_troquel_actual
         , m.nombre AS medicamento_nombre_actual
         , m.presentacion AS medicamento_presentacion_actual
    FROM compras.orden_compra_detalle AS od
         INNER JOIN compras.orden_compra AS o ON o.id_orden_compra = od.id_orden_compra
         INNER JOIN compras.requerimiento_detalle AS d ON d.id_detalle = od.id_requerimiento_detalle
                                                      AND d.id_requerimiento = o.id_requerimiento
         LEFT JOIN autorizaciones.nomenclador AS n ON n.id_prestacion = d.id_prestacion
         LEFT JOIN public.medicamentos AS m ON m.id_medicamento = d.id_medicamento
    WHERE od.id_orden_compra = p_orden
    ORDER BY od.orden;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_descripciones_prestaciones(
    p_requerimiento integer, p_orden integer DEFAULT NULL
)
RETURNS TABLE (id_detalle integer, descripcion varchar)
LANGUAGE sql STABLE AS $func$
    SELECT d.id_detalle, COALESCE(NULLIF(btrim(d.descripcion_nomenclador), ''), n.descripcion)::varchar
    FROM compras.requerimiento_detalle AS d
         INNER JOIN autorizaciones.nomenclador AS n ON n.id_prestacion = d.id_prestacion
    WHERE d.id_requerimiento = p_requerimiento
      AND d.tipo_item = 'NOMENCLADOR'
      AND d.baja_fecha IS NULL
      AND (p_orden IS NULL OR EXISTS (
          SELECT 1
          FROM compras.orden_compra AS o
               JOIN compras.orden_compra_detalle AS od ON od.id_orden_compra = o.id_orden_compra
          WHERE o.id_orden_compra = p_orden AND o.id_requerimiento = d.id_requerimiento
            AND od.id_requerimiento_detalle = d.id_detalle
      ));
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_descripcion_prestacion_orden(
    p_orden integer, p_detalle integer, p_descripcion varchar, p_usuario varchar
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_detalle AS d
    SET descripcion_nomenclador = btrim(p_descripcion), modi_fecha = now(), modi_usr = p_usuario
    FROM compras.orden_compra AS o
         JOIN compras.orden_compra_detalle AS od ON od.id_orden_compra = o.id_orden_compra
    WHERE o.id_orden_compra = p_orden AND d.id_requerimiento = o.id_requerimiento
      AND od.id_requerimiento_detalle = p_detalle AND d.id_detalle = p_detalle
      AND d.tipo_item = 'NOMENCLADOR' AND d.baja_fecha IS NULL
      AND EXISTS (SELECT 1 FROM autorizaciones.nomenclador AS n WHERE n.id_prestacion = d.id_prestacion)
      AND NULLIF(btrim(p_descripcion), '') IS NOT NULL
      AND NULLIF(btrim(p_usuario), '') IS NOT NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.bloquear_filas_orden(p_requerimiento integer)
RETURNS void LANGUAGE plpgsql VOLATILE AS $func$
BEGIN
    PERFORM rp.id
    FROM autorizaciones.reclamos_prestacionales AS rp
         INNER JOIN compras.requerimiento_reclamo_prestacional AS rr ON rr.id_reclamo_prestacional = rp.id
    WHERE rr.id_requerimiento = p_requerimiento
    ORDER BY rp.id
    FOR UPDATE OF rp;
    PERFORM id_requerimiento
    FROM compras.requerimiento_reclamo_prestacional
    WHERE id_requerimiento = p_requerimiento
    FOR UPDATE;
    PERFORM id_requerimiento
    FROM compras.requerimiento
    WHERE id_requerimiento = p_requerimiento
    FOR UPDATE;
    PERFORM id_detalle
    FROM compras.requerimiento_detalle
    WHERE id_requerimiento = p_requerimiento
      AND baja_fecha IS NULL
    ORDER BY id_detalle
    FOR UPDATE;
    PERFORM id_requerimiento_presupuesto
    FROM compras.requerimiento_presupuesto
    WHERE id_requerimiento = p_requerimiento
    ORDER BY id_requerimiento_presupuesto
    FOR UPDATE;
    PERFORM id_comparativa
    FROM compras.requerimiento_comparativa
    WHERE id_requerimiento = p_requerimiento
    ORDER BY id_comparativa
    FOR UPDATE;
    PERFORM cd.id_detalle
    FROM compras.requerimiento_comparativa_detalle AS cd
         INNER JOIN compras.requerimiento_comparativa AS c ON c.id_comparativa = cd.id_comparativa
    WHERE c.id_requerimiento = p_requerimiento
    ORDER BY cd.id_detalle
    FOR UPDATE OF cd;
    PERFORM id_orden_compra
    FROM compras.orden_compra
    WHERE id_requerimiento = p_requerimiento
    FOR UPDATE;
    PERFORM od.id_orden_compra
    FROM compras.orden_compra_detalle AS od
         INNER JOIN compras.orden_compra AS o ON o.id_orden_compra = od.id_orden_compra
    WHERE o.id_requerimiento = p_requerimiento
    ORDER BY od.orden
    FOR UPDATE OF od;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_bloquear_sector(p_sector integer)
RETURNS TABLE (
    activo compras.sector_requerimiento.activo%TYPE,
    baja_fecha compras.sector_requerimiento.baja_fecha%TYPE
)
LANGUAGE sql VOLATILE AS $func$
    SELECT activo
         , baja_fecha
    FROM compras.sector_requerimiento
    WHERE id_sector = p_sector
    FOR SHARE;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_relacion_rp(p_requerimiento integer)
RETURNS TABLE (
    estado compras.requerimiento_reclamo_prestacional.estado%TYPE,
    id_reclamo_prestacional compras.requerimiento_reclamo_prestacional.id_reclamo_prestacional%TYPE,
    rp_id autorizaciones.reclamos_prestacionales.id%TYPE,
    baja_fecha autorizaciones.reclamos_prestacionales.baja_fecha%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT rr.estado
         , rr.id_reclamo_prestacional
         , rp.id AS rp_id
         , rp.baja_fecha
    FROM compras.requerimiento_reclamo_prestacional AS rr
         LEFT JOIN autorizaciones.reclamos_prestacionales AS rp ON rp.id = rr.id_reclamo_prestacional
    WHERE rr.id_requerimiento = p_requerimiento;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_requerimiento_origen(p_orden integer)
RETURNS SETOF compras.requerimiento_presupuesto.id_requerimiento%TYPE
LANGUAGE sql STABLE AS $func$
    SELECT p.id_requerimiento
    FROM compras.orden_compra AS o
         INNER JOIN compras.requerimiento_presupuesto AS p ON p.id_requerimiento_presupuesto = o.id_presupuesto
    WHERE o.id_orden_compra = p_orden;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_presupuesto_origen(p_orden integer)
RETURNS SETOF compras.orden_compra.id_presupuesto%TYPE
LANGUAGE sql STABLE AS $func$
    SELECT id_presupuesto
    FROM compras.orden_compra
    WHERE id_orden_compra = p_orden;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_fecha_actual()
RETURNS date
LANGUAGE sql STABLE AS $func$
    SELECT CURRENT_DATE;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_orden_comercial(
    p_condicion text,
    p_forma_pago text,
    p_plazo_pago text,
    p_entrega text,
    p_observaciones text,
    p_usuario text,
    p_orden integer,
    p_requerimiento integer,
    p_version integer
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.orden_compra
    SET condicion = p_condicion
      , forma_pago = p_forma_pago
      , plazo_pago = p_plazo_pago
      , entrega = p_entrega
      , observaciones = p_observaciones
      , modi_fecha = now()
      , modi_usr = p_usuario
      , version_edicion = version_edicion + 1
    WHERE id_orden_compra = p_orden
      AND id_requerimiento = p_requerimiento
      AND version_edicion = p_version;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_orden_calificacion(
    p_calificacion text,
    p_usuario text,
    p_orden integer
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    INSERT INTO compras.orden_compra_seguimiento (calificacion_proveedor
                                                              , alta_usr
                                                              , id_orden_compra)
    VALUES (p_calificacion, p_usuario, p_orden)
    ON CONFLICT (id_orden_compra) DO NOTHING;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_orden_calificacion(
    p_calificacion text,
    p_usuario text,
    p_orden integer,
    p_version integer
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.orden_compra_seguimiento
    SET calificacion_proveedor = p_calificacion
      , modi_usr = p_usuario
      , modi_fecha = now()
      , version_edicion = version_edicion + 1
    WHERE id_orden_compra = p_orden
      AND version_edicion = p_version;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_orden_suministro(
    p_orden integer,
    p_fecha date,
    p_persona text,
    p_medio text,
    p_detalle text,
    p_respuesta_1 text,
    p_respuesta_2 text,
    p_respuesta_3 text,
    p_respuesta_4 text,
    p_respuesta_5 text,
    p_recepcion text,
    p_satisfaccion text,
    p_usuario text
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    INSERT INTO compras.orden_compra_suministro (id_orden_compra
                                                             , fecha_contacto
                                                             , persona_contactada
                                                             , medio_contacto
                                                             , detalle
                                                             , respuesta_1
                                                             , respuesta_2
                                                             , respuesta_3
                                                             , respuesta_4
                                                             , respuesta_5
                                                             , recepcion_suministro
                                                             , satisfaccion_entrega
                                                             , alta_usr
                                                             , version_edicion)
    VALUES (p_orden, p_fecha, p_persona, p_medio, p_detalle, p_respuesta_1, p_respuesta_2, p_respuesta_3, p_respuesta_4, p_respuesta_5, p_recepcion, p_satisfaccion, p_usuario, 1);
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_orden_suministro(
    p_fecha date,
    p_persona text,
    p_medio text,
    p_detalle text,
    p_respuesta_1 text,
    p_respuesta_2 text,
    p_respuesta_3 text,
    p_respuesta_4 text,
    p_respuesta_5 text,
    p_recepcion text,
    p_satisfaccion text,
    p_usuario text,
    p_orden integer,
    p_version integer
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.orden_compra_suministro
    SET fecha_contacto = p_fecha
      , persona_contactada = p_persona
      , medio_contacto = p_medio
      , detalle = p_detalle
      , respuesta_1 = p_respuesta_1
      , respuesta_2 = p_respuesta_2
      , respuesta_3 = p_respuesta_3
      , respuesta_4 = p_respuesta_4
      , respuesta_5 = p_respuesta_5
      , recepcion_suministro = p_recepcion
      , satisfaccion_entrega = p_satisfaccion
      , modi_fecha = now()
      , modi_usr = p_usuario
      , version_edicion = version_edicion + 1
    WHERE id_orden_compra = p_orden
      AND version_edicion = p_version;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.completar_orden_precio(
    p_precio numeric,
    p_orden integer,
    p_detalle integer
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.orden_compra_detalle
    SET precio_unitario = p_precio
    WHERE id_orden_compra = p_orden
      AND id_requerimiento_detalle = p_detalle
      AND precio_unitario IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.confirmar_estado_desde_orden(
    p_estado_nuevo integer,
    p_usuario text,
    p_requerimiento integer,
    p_estado_esperado integer
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento
    SET estado = p_estado_nuevo
      , modi_fecha = now()
      , modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND estado = p_estado_esperado
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_orden_cabecera(
    p_requerimiento integer,
    p_presupuesto integer,
    p_usuario text,
    p_emision date,
    p_condicion text,
    p_forma_pago text,
    p_plazo_pago text,
    p_entrega text,
    p_observaciones text,
    p_iva numeric,
    p_iibb numeric,
    p_fecha_entrega date
)
RETURNS SETOF integer
LANGUAGE sql VOLATILE AS $func$
    INSERT INTO compras.orden_compra (id_requerimiento
                                                  , id_presupuesto
                                                  , alta_usr
                                                  , fecha_emision
                                                  , condicion
                                                  , forma_pago
                                                  , plazo_pago
                                                  , entrega
                                                  , observaciones
                                                  , iva
                                                  , iibb
                                                  , fecha_estimada_entrega)
    VALUES (p_requerimiento, p_presupuesto, p_usuario, p_emision, p_condicion, p_forma_pago, p_plazo_pago, p_entrega, p_observaciones, p_iva, p_iibb, p_fecha_entrega)
    RETURNING id_orden_compra;
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_orden_detalle(
    p_orden integer,
    p_posicion integer,
    p_detalle integer,
    p_cantidad integer,
    p_precio numeric
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    INSERT INTO compras.orden_compra_detalle (id_orden_compra
                                                          , orden
                                                          , id_requerimiento_detalle
                                                          , cantidad
                                                          , precio_unitario)
    VALUES (p_orden, p_posicion, p_detalle, p_cantidad, p_precio);
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_seguimiento(p_orden integer)
RETURNS TABLE (
    id_orden_compra compras.orden_compra_seguimiento.id_orden_compra%TYPE,
    calificacion_proveedor compras.orden_compra_seguimiento.calificacion_proveedor%TYPE,
    observaciones_proveedor compras.orden_compra_seguimiento.observaciones_proveedor%TYPE,
    factura_ingresada compras.orden_compra_seguimiento.factura_ingresada%TYPE,
    numero_factura compras.orden_compra_seguimiento.numero_factura%TYPE,
    fecha_factura compras.orden_compra_seguimiento.fecha_factura%TYPE,
    estado_liquidacion compras.orden_compra_seguimiento.estado_liquidacion%TYPE,
    liquidacion_auditada compras.orden_compra_seguimiento.liquidacion_auditada%TYPE,
    estado_pago compras.orden_compra_seguimiento.estado_pago%TYPE,
    id_liquidacion compras.orden_compra_seguimiento.id_liquidacion%TYPE,
    id_orden_pago compras.orden_compra_seguimiento.id_orden_pago%TYPE,
    version_edicion compras.orden_compra_seguimiento.version_edicion%TYPE,
    alta_fecha compras.orden_compra_seguimiento.alta_fecha%TYPE,
    alta_usr compras.orden_compra_seguimiento.alta_usr%TYPE,
    modi_fecha compras.orden_compra_seguimiento.modi_fecha%TYPE,
    modi_usr compras.orden_compra_seguimiento.modi_usr%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT id_orden_compra
         , calificacion_proveedor
         , observaciones_proveedor
         , factura_ingresada
         , numero_factura
         , fecha_factura
         , estado_liquidacion
         , liquidacion_auditada
         , estado_pago
         , id_liquidacion
         , id_orden_pago
         , version_edicion
         , alta_fecha
         , alta_usr
         , modi_fecha
         , modi_usr
    FROM compras.orden_compra_seguimiento
    WHERE id_orden_compra = p_orden;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_requerimiento_estado(p_requerimiento integer)
RETURNS TABLE (
    id_requerimiento compras.requerimiento.id_requerimiento%TYPE,
    estado compras.requerimiento.estado%TYPE,
    id_sector compras.requerimiento.id_sector%TYPE,
    baja_fecha compras.requerimiento.baja_fecha%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT id_requerimiento
         , estado
         , id_sector
         , baja_fecha
    FROM compras.requerimiento
    WHERE id_requerimiento = p_requerimiento;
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

CREATE OR REPLACE FUNCTION compras.actualizar_orden_fecha_entrega(
    p_fecha date,
    p_usuario text,
    p_orden integer,
    p_requerimiento integer,
    p_version integer
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.orden_compra
    SET fecha_estimada_entrega = p_fecha
      , modi_fecha = now()
      , modi_usr = p_usuario
      , version_edicion = version_edicion + 1
    WHERE id_orden_compra = p_orden
      AND id_requerimiento = p_requerimiento
      AND version_edicion = p_version;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_orden_seguimiento(
    p_orden integer,
    p_calificacion text,
    p_observaciones text,
    p_ingresada text,
    p_numero_factura text,
    p_fecha date,
    p_estado_liquidacion text,
    p_auditada boolean,
    p_estado_pago text,
    p_liquidacion integer,
    p_pago integer,
    p_usuario text
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    INSERT INTO compras.orden_compra_seguimiento (id_orden_compra
                                                              , calificacion_proveedor
                                                              , observaciones_proveedor
                                                              , factura_ingresada
                                                              , numero_factura
                                                              , fecha_factura
                                                              , estado_liquidacion
                                                              , liquidacion_auditada
                                                              , estado_pago
                                                              , id_liquidacion
                                                              , id_orden_pago
                                                              , alta_usr
                                                              , version_edicion)
    VALUES (p_orden, p_calificacion, p_observaciones, p_ingresada, p_numero_factura, p_fecha, p_estado_liquidacion, p_auditada, p_estado_pago, p_liquidacion, p_pago, p_usuario, 1);
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_orden_seguimiento(
    p_calificacion text,
    p_observaciones text,
    p_ingresada text,
    p_numero_factura text,
    p_fecha date,
    p_estado_liquidacion text,
    p_auditada boolean,
    p_estado_pago text,
    p_liquidacion integer,
    p_pago integer,
    p_usuario text,
    p_orden integer,
    p_version integer
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.orden_compra_seguimiento
    SET calificacion_proveedor = p_calificacion
      , observaciones_proveedor = p_observaciones
      , factura_ingresada = p_ingresada
      , numero_factura = p_numero_factura
      , fecha_factura = p_fecha
      , estado_liquidacion = p_estado_liquidacion
      , liquidacion_auditada = p_auditada
      , estado_pago = p_estado_pago
      , id_liquidacion = p_liquidacion
      , id_orden_pago = p_pago
      , modi_fecha = now()
      , modi_usr = p_usuario
      , version_edicion = version_edicion + 1
    WHERE id_orden_compra = p_orden
      AND version_edicion = p_version;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

-- Facturacion de la orden

CREATE OR REPLACE FUNCTION compras.orden_cabecera_factura(p_orden integer, p_rp integer)
RETURNS TABLE (
    ingresada boolean
)
LANGUAGE plpgsql STABLE AS $func$
#variable_conflict use_column
BEGIN
    RETURN QUERY
    WITH vinculo AS (
        SELECT o.id_requerimiento, rr.id_requerimiento AS req_vinculado,
               rr.id_reclamo_prestacional, rr.estado, rr.baja_fecha,
               rp.id AS id_rp, rp.baja_fecha AS baja_rp
        FROM (VALUES (p_orden)) AS buscada(id_orden)
        LEFT JOIN compras.orden_compra o ON o.id_orden_compra = buscada.id_orden
        LEFT JOIN compras.requerimiento_reclamo_prestacional rr ON rr.id_requerimiento = o.id_requerimiento
        LEFT JOIN autorizaciones.reclamos_prestacionales rp ON rp.id = rr.id_reclamo_prestacional
    ), evaluacion AS (
        SELECT DISTINCT r.rp_id_estado AS estado, r.rp_evaluacion AS resolucion
        FROM vinculo v
        CROSS JOIN LATERAL autorizaciones.reclamoprestaciones_by_id(v.id_rp) r
        WHERE v.estado = 'VINCULADO' AND v.baja_fecha IS NULL AND v.baja_rp IS NULL
          AND v.id_rp = p_rp AND p_rp > 0 AND r.rp_id_reclamo = v.id_rp
    )
    SELECT CASE
               WHEN v.id_requerimiento IS NULL THEN NULL
               WHEN v.req_vinculado IS NULL OR v.estado = 'BAJA'
                    OR v.baja_fecha IS NOT NULL OR v.baja_rp IS NOT NULL
                    OR (v.estado = 'RESERVADO' AND v.id_reclamo_prestacional IS NULL) THEN FALSE
               ELSE (SELECT bool_and(e.estado = 3 AND COALESCE(e.resolucion, '') = 'AUTORIZADO')
                     FROM evaluacion e HAVING count(*) = 1)
           END
    FROM vinculo v;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_cuit_facturacion(
    p_orden integer,
    p_cuit varchar,
    p_tipo_empresa integer
)
RETURNS varchar LANGUAGE plpgsql STABLE AS $func$
BEGIN
    IF p_cuit IS NOT NULL THEN
        RETURN p_cuit;
    END IF;
    RETURN (
        SELECT replace(btrim(pp.empresa_cuit), '-', '')
        FROM compras.orden_compra o
        JOIN compras.requerimiento_presupuesto pp
          ON pp.id_requerimiento_presupuesto = o.id_presupuesto AND pp.id_requerimiento = o.id_requerimiento
        WHERE o.id_orden_compra = p_orden AND pp.tipo_documento = p_tipo_empresa
          AND replace(btrim(pp.empresa_cuit), '-', '') ~ '^[0-9]{11}$'
    );
END;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_facturas_prestaciones(
    p_orden integer,
    p_rp integer,
    p_cuit varchar
)
RETURNS TABLE (
    tipo text,
    letra text,
    sucursal text,
    numero text,
    fechas date[]
)
LANGUAGE plpgsql STABLE AS $func$
#variable_conflict use_column
BEGIN
    IF p_cuit IS NULL THEN
        RETURN;
    END IF;
    RETURN QUERY
    WITH lineas AS (
        SELECT DISTINCT btrim(r.pr_comprobante_tipo) AS tipo,
               CASE WHEN n.numero IS NOT NULL THEN NULLIF(btrim(r.pr_comprobante_letra), '') END AS letra,
               CASE WHEN n.numero IS NOT NULL THEN NULLIF(btrim(r.pr_comprobante_sucursal::text), '') END AS sucursal,
               n.numero, r.pr_comprobante_fecha::date AS fecha
        FROM autorizaciones.reclamos_prestacionales_prestaciones_by_id_reclamo(p_rp) r
        CROSS JOIN LATERAL (
            SELECT CASE WHEN ltrim(btrim(r.pr_comprobante_nro), '0') <> ''
                        THEN btrim(r.pr_comprobante_nro) END AS numero
        ) n
        WHERE r.pr_id_reclamo_prestacional = p_rp AND r.pr_baja_fecha IS NULL
          AND r.pr_comprobante_tipo IN ('FCP', 'FCE')
          AND replace(btrim(r.pr_comprobante_cuit), '-', '') = p_cuit
          AND (n.numero IS NOT NULL OR r.pr_comprobante_fecha IS NOT NULL)
          AND EXISTS (
              SELECT 1
              FROM compras.orden_compra_detalle od
              JOIN compras.requerimiento_detalle d ON d.id_detalle = od.id_requerimiento_detalle
              WHERE od.id_orden_compra = p_orden AND od.cantidad > 0
                AND ((d.id_prestacion > 0 AND d.id_prestacion = r.pr_id_prestacion)
                     OR (COALESCE(d.id_prestacion, 0) = 0 AND d.id_medicamento > 0
                         AND d.id_medicamento = r.pr_id_medicamento))
          )
    ), identificadas AS (
        SELECT l.*,
               CASE WHEN sucursal ~ '^[0-9]+$' THEN ltrim(sucursal, '0') ELSE sucursal END AS clave_sucursal,
               CASE WHEN numero ~ '^[0-9]+$' THEN ltrim(numero, '0') ELSE numero END AS clave_numero,
               CASE WHEN numero IS NULL THEN fecha END AS fecha_sin_numero
        FROM lineas l
    ), facturas AS (
        SELECT tipo, letra, first_value(sucursal) OVER misma AS sucursal,
               first_value(numero) OVER misma AS numero, fecha, fecha_sin_numero
        FROM identificadas
        WINDOW misma AS (PARTITION BY tipo, letra, clave_sucursal, clave_numero, fecha_sin_numero
                         ORDER BY length(numero) DESC, length(sucursal) DESC, numero, sucursal)
    )
    SELECT tipo, letra, sucursal, numero, array_agg(DISTINCT fecha ORDER BY fecha) FILTER (WHERE fecha IS NOT NULL)
    FROM facturas
    GROUP BY tipo, letra, sucursal, numero, fecha_sin_numero;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_detalle_facturas_rp(
    p_orden integer,
    p_rp integer,
    p_cuit varchar,
    p_tipo_empresa integer
)
RETURNS TABLE (
    ingresada boolean,
    tipo text,
    letra text,
    sucursal text,
    numero text,
    fechas date[],
    origen text
)
LANGUAGE plpgsql STABLE AS $func$
#variable_conflict use_column
BEGIN
    RETURN QUERY
    WITH cabecera AS (
        SELECT * FROM compras.orden_cabecera_factura(p_orden, p_rp)
    ), facturas AS (
        SELECT f.*
        FROM compras.orden_facturas_prestaciones(
            p_orden, p_rp, compras.orden_cuit_facturacion(p_orden, p_cuit, p_tipo_empresa)
        ) f
        WHERE EXISTS (SELECT 1 FROM cabecera WHERE ingresada)
    )
    SELECT c.ingresada, f.tipo, f.letra, f.sucursal, f.numero, f.fechas,
           CASE WHEN f.tipo IS NOT NULL THEN 'Reclamo prestacional'::text END
    FROM cabecera c
    LEFT JOIN facturas f ON TRUE
    ORDER BY f.tipo, f.letra, f.sucursal, f.numero, f.fechas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_consulta_contable(
    p_orden integer,
    p_rp integer,
    p_cuit varchar,
    p_tipo_empresa integer
)
RETURNS TABLE (
    ingresada boolean,
    tipo text,
    letra text,
    sucursal text,
    numero text,
    fechas date[],
    id_liquidacion integer,
    id_orden_pago integer,
    total numeric,
    pagado numeric,
    fecha_transferencia date,
    origen text,
    estado integer,
    emisor_confirmado boolean
)
LANGUAGE plpgsql VOLATILE AS $func$
#variable_conflict use_column
BEGIN
    RETURN QUERY
    WITH emisor AS (
        SELECT compras.orden_cuit_facturacion(p_orden, p_cuit, p_tipo_empresa) AS cuit
    ), cabecera AS (
        SELECT * FROM compras.orden_cabecera_factura(p_orden, p_rp)
    ), facturas_rp AS (
        SELECT f.*
        FROM emisor em
        CROSS JOIN LATERAL compras.orden_facturas_prestaciones(p_orden, p_rp, em.cuit) f
        WHERE em.cuit IS NOT NULL AND EXISTS (SELECT 1 FROM cabecera WHERE ingresada)
    ), claves AS (
        -- Consulta Gral recibe un numero fiscal valido, sin relleno, y pagina 0.
        SELECT DISTINCT tipo, letra, sucursal, numero,
               ltrim(sucursal, '0') AS sucursal_fiscal, ltrim(numero, '0') AS numero_fiscal
        FROM facturas_rp
        WHERE letra ~ '^[A-Za-z]$' AND sucursal ~ '^[0-9]+$' AND numero ~ '^[0-9]+$'
          AND length(ltrim(numero, '0')) BETWEEN 1 AND 8
    ), consulta AS (
        SELECT f.tipo, f.letra, f.sucursal, f.numero, g.liquidacion,
               g.total, g.pagado, g.fecha_transferencia, op.id_orden_pago,
               (COALESCE(g.orden_pago, 0) = 0 OR op.id_orden_pago IS NOT NULL) AS conserva_pago,
               bool_or(op.id_orden_pago IS NOT NULL) OVER (
                   PARTITION BY f.tipo, f.letra, f.sucursal, f.numero, g.liquidacion
               ) AS tiene_op_vigente
        FROM claves AS f CROSS JOIN emisor AS em
        CROSS JOIN LATERAL public.buscar_comprobantes_global(
            em.cuit, f.tipo::varchar, f.letra::varchar, COALESCE(NULLIF(f.sucursal_fiscal, ''), '0')::varchar,
            f.numero_fiscal::varchar, 0
        ) AS g
        -- Consulta Gral devuelve referencias numeric. Validarlas del lado fiscal
        -- permite usar las claves integer sin redondear ni desbordar IDs legacy.
        LEFT JOIN public.orden_pago_ospim AS op ON op.id_orden_pago = CASE
            WHEN g.orden_pago BETWEEN -2147483648 AND 2147483647 AND g.orden_pago = trunc(g.orden_pago)
            THEN g.orden_pago::integer END AND op.baja_fecha IS NULL
        WHERE btrim(g.origen) = 'REC_PRESTA' AND g.reclamo = p_rp
          AND replace(btrim(g.cuit), '-', '') = em.cuit
          AND btrim(g.tipo) = f.tipo AND btrim(g.letra) = f.letra
          AND ltrim(g.sucursal::text, '0') = f.sucursal_fiscal AND ltrim(btrim(g.numero), '0') = f.numero_fiscal
    ), orden AS (
        SELECT o.id_orden_compra, o.alta_fecha FROM compras.orden_compra AS o
        WHERE o.id_orden_compra = p_orden
    ), vinculadas AS (
        SELECT DISTINCT g.tipo, g.letra, g.sucursal, g.numero, l.id_liquidacion, g.id_orden_pago, g.total,
               CASE WHEN g.conserva_pago THEN g.pagado END AS pagado,
               CASE WHEN g.conserva_pago THEN g.fecha_transferencia END AS fecha_transferencia
        FROM consulta AS g
        LEFT JOIN public.liquidacion AS l ON l.id_liquidacion = CASE
            WHEN g.liquidacion BETWEEN -2147483648 AND 2147483647 AND g.liquidacion = trunc(g.liquidacion)
            THEN g.liquidacion::integer END AND l.baja_fecha IS NULL
        WHERE (COALESCE(g.liquidacion, 0) = 0 OR (
                   l.id_liquidacion IS NOT NULL AND (COALESCE(l.id_orden_compra, 0) = 0 OR EXISTS (
                       SELECT 1 FROM orden AS o WHERE o.id_orden_compra = l.id_orden_compra AND l.alta_fecha >= o.alta_fecha
                   ))
              ))
          AND (g.conserva_pago
               OR (l.id_liquidacion IS NOT NULL AND NOT g.tiene_op_vigente))
    ), directas AS (
        SELECT l.id_liquidacion
        FROM orden AS o CROSS JOIN emisor AS em
        JOIN public.liquidacion AS l ON l.id_orden_compra = p_orden AND l.alta_fecha >= o.alta_fecha AND l.baja_fecha IS NULL
        JOIN public.prestador AS pr ON pr.id_prestador = l.id_prestador AND replace(btrim(pr.cuit), '-', '') = em.cuit
    ), pagos_liquidacion AS (
        -- Solo pagos de las liquidaciones de esta consulta. Se usan para el documento y su estado.
        SELECT candidatas.id_liquidacion, pago.id_orden_pago, pago.fecha
        FROM (SELECT id_liquidacion FROM directas UNION SELECT id_liquidacion FROM vinculadas) AS candidatas
        CROSS JOIN LATERAL (
            SELECT DISTINCT op.id_orden_pago, op.alta_fecha::date AS fecha
            FROM public.orden_pago_ospim_liquidaciones AS ol
            JOIN public.orden_pago_ospim AS op ON op.id_orden_pago = ol.id_orden_pago_ospim AND op.baja_fecha IS NULL
            WHERE ol.id_liquidacion = candidatas.id_liquidacion AND ol.baja_fecha IS NULL
        ) AS pago
    ), pagos_directos AS (
        SELECT id_liquidacion, id_orden_pago FROM pagos_liquidacion
        UNION
        SELECT cl.id_liquidacion, op.id_orden_pago
        FROM directas AS d
        JOIN public.comprobante_liquidacion AS cl ON cl.id_liquidacion = d.id_liquidacion
        JOIN public.comprobante AS c USING (id_punto_venta, compro_tipo, compro_letra, compro_sucu, compro_nro, cuit)
        JOIN public.comprobante_orden_pago_ospim AS co USING (id_punto_venta, compro_tipo, compro_letra, compro_sucu, compro_nro, cuit)
        JOIN public.orden_pago_ospim AS op ON op.id_orden_pago = co.id_orden_pago_ospim AND op.baja_fecha IS NULL
        CROSS JOIN emisor AS em
        WHERE c.baja_fecha IS NULL AND c.anulado_fecha IS NULL AND c.compro_tipo IN ('FCP', 'FCE')
          AND ltrim(btrim(c.compro_nro), '0') <> '' AND replace(btrim(c.cuit_acreedor), '-', '') = em.cuit
    ), documentos AS (
        SELECT f.*, v.id_liquidacion, v.id_orden_pago, v.total, v.pagado, v.fecha_transferencia,
               'Reclamo prestacional'::text AS origen
        FROM facturas_rp AS f
        LEFT JOIN vinculadas AS v USING (tipo, letra, sucursal, numero)
        UNION ALL
        SELECT NULL, NULL, NULL, NULL, NULL, d.id_liquidacion, p.id_orden_pago, NULL, NULL, NULL, 'OC en Liquidaciones'
        FROM directas AS d
        LEFT JOIN pagos_directos AS p USING (id_liquidacion)
        WHERE NOT EXISTS (
            SELECT 1 FROM vinculadas AS v
            WHERE v.id_liquidacion = d.id_liquidacion AND (p.id_orden_pago IS NULL OR p.id_orden_pago = v.id_orden_pago)
        )
    ), cierre AS (
        SELECT COALESCE(max(fecha_cierre)::date, date '1800-01-01') AS fecha
        FROM public.trae_fecha_ultimo_per_contable()
    ), estados_liquidacion AS (
        SELECT l.id_liquidacion, pago.id_orden_pago,
               CASE
                   WHEN pago.id_orden_pago IS NOT NULL AND pago.fecha IS NULL THEN NULL
                   WHEN pago.id_orden_pago IS NOT NULL AND pago.fecha > cierre.fecha THEN 3
                   WHEN pago.id_orden_pago IS NOT NULL AND l.estado <> 1 THEN 11
                   WHEN pago.id_orden_pago IS NULL AND l.fecha_recibido IS NULL THEN NULL
                   WHEN pago.id_orden_pago IS NULL AND l.fecha_recibido::date < cierre.fecha AND l.estado <> 1 THEN 11
                   ELSE l.estado
               END AS estado
        FROM (SELECT DISTINCT id_liquidacion FROM documentos WHERE id_liquidacion > 0) d
        JOIN public.liquidacion l USING (id_liquidacion)
        CROSS JOIN cierre
        LEFT JOIN pagos_liquidacion AS pago USING (id_liquidacion)
    ), estados_sin_op_especifica AS (
        SELECT id_liquidacion,
               CASE WHEN count(estado) = count(*) AND min(estado) = max(estado) THEN min(estado) END AS estado
        FROM estados_liquidacion GROUP BY id_liquidacion
    )
    SELECT c.ingresada, d.tipo, d.letra, d.sucursal, d.numero, d.fechas,
           d.id_liquidacion::integer, d.id_orden_pago::integer, d.total::numeric, d.pagado::numeric,
           d.fecha_transferencia::date, d.origen::text, COALESCE(e.estado, unico.estado)::integer, em.cuit IS NOT NULL
    FROM cabecera c CROSS JOIN emisor em
    LEFT JOIN documentos d ON TRUE
    LEFT JOIN estados_liquidacion e ON e.id_liquidacion = d.id_liquidacion AND e.id_orden_pago = d.id_orden_pago
    LEFT JOIN estados_sin_op_especifica unico ON unico.id_liquidacion = d.id_liquidacion
    ORDER BY d.tipo, d.letra, d.sucursal, d.numero, d.fechas,
             d.id_liquidacion, d.id_orden_pago, d.total, d.pagado, d.fecha_transferencia;
END;
$func$;

COMMIT;
