-- Consultas JDBC de BusquedaRequerimientoCompraServiceImpl. PostgreSQL 9.6.
-- Partir de la base de negocio con 20261119_reapertura_rp.sql aplicada.
-- Ejecutar primero 20261120_06, luego 20261120_01 a 20261120_05, y al final 20261120_07.
-- Desplegar el Java de esta entrega despues de confirmar la instalacion completa.
BEGIN;

CREATE OR REPLACE FUNCTION compras.consulta_cabeceras()
RETURNS TABLE (
    id compras.requerimiento.id_requerimiento%TYPE,
    alta_fecha compras.requerimiento.alta_fecha%TYPE,
    alta_usr compras.requerimiento.alta_usr%TYPE,
    modi_fecha compras.requerimiento.modi_fecha%TYPE,
    modi_usr compras.requerimiento.modi_usr%TYPE,
    baja_fecha compras.requerimiento.baja_fecha%TYPE,
    baja_usr compras.requerimiento.baja_usr%TYPE,
    afiliado_cuil_titular compras.requerimiento.afiliado_cuil_titular%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE,
    afiliado_id_ospim public.afiliado.id_ospim%TYPE,
    afiliado_nombre public.afiliado.nombre%TYPE,
    afiliado_apellido public.afiliado.apellido%TYPE,
    afiliado_nombre_apellido varchar,
    afiliado_documento_tipo public.afiliado.documento_tipo%TYPE,
    afiliado_documento_nro public.afiliado.docu_numero%TYPE,
    afiliado_documento varchar,
    afiliado_direccion varchar,
    afiliado_localidad varchar,
    afiliado_provincia varchar,
    afiliado_celular varchar,
    afiliado_telefono varchar,
    afiliado_email public.afiliado.email%TYPE,
    afiliado_id_seccional public.afiliado.id_seccional%TYPE,
    afiliado_seccional_descripcion public.seccional.descripcion%TYPE,
    id_sector compras.requerimiento.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE,
    requiere_afiliado compras.sector_requerimiento.requiere_afiliado%TYPE,
    cargo_ospim compras.requerimiento.cargo_ospim%TYPE,
    cargo_tercerizadora compras.requerimiento.cargo_tercerizadora%TYPE,
    id_tercerizadora compras.requerimiento.id_tercerizadora%TYPE,
    recupero compras.requerimiento.recupero%TYPE,
    surge compras.requerimiento.surge%TYPE,
    legales compras.requerimiento.legales%TYPE,
    observaciones compras.requerimiento.observaciones%TYPE,
    observacion_interna compras.requerimiento.observacion_interna%TYPE,
    motivo_baja compras.requerimiento.motivo_baja%TYPE,
    id_estado compras.requerimiento.estado%TYPE,
    estado_descripcion varchar
)
LANGUAGE sql STABLE AS $func$
SELECT r.id_requerimiento AS id, r.alta_fecha, r.alta_usr, r.modi_fecha, r.modi_usr, r.baja_fecha, r.baja_usr,
       r.afiliado_cuil_titular, r.afiliado_int, a.id_ospim AS afiliado_id_ospim,
       a.nombre AS afiliado_nombre, a.apellido AS afiliado_apellido,
       CASE WHEN a.cuil_titular IS NULL AND r.afiliado_cuil_titular IS NOT NULL THEN '[AFILIADO NO RESUELTO]'
            ELSE NULLIF(concat_ws(', ', NULLIF(btrim(a.apellido), ''), NULLIF(btrim(a.nombre), '')), '')
       END::varchar AS afiliado_nombre_apellido,
       a.documento_tipo AS afiliado_documento_tipo, a.docu_numero AS afiliado_documento_nro,
       NULLIF(concat_ws(' ', NULLIF(btrim(a.documento_tipo), ''), NULLIF(btrim(a.docu_numero), '')), '')::varchar
           AS afiliado_documento,
       NULLIF(concat_ws(' ', NULLIF(btrim(dom.calle), ''), dom.numero::varchar,
                        'Piso ' || NULLIF(btrim(dom.piso), ''), 'Dto ' || NULLIF(btrim(dom.depto), '')), '')::varchar
           AS afiliado_direccion,
       loc.detalle::varchar AS afiliado_localidad, prov.detalle::varchar AS afiliado_provincia,
       NULLIF(concat_ws(' ', NULLIF(btrim(dom.cod_area_celular), ''), NULLIF(btrim(dom.celular), '')), '')::varchar
           AS afiliado_celular,
       NULLIF(concat_ws(' ', NULLIF(btrim(dom.cod_area_telefono), ''), NULLIF(btrim(dom.telefono), '')), '')::varchar
           AS afiliado_telefono,
       a.email AS afiliado_email, a.id_seccional AS afiliado_id_seccional, sec.descripcion AS afiliado_seccional_descripcion,
       r.id_sector, s.descripcion AS sector_descripcion, s.requiere_afiliado, r.cargo_ospim, r.cargo_tercerizadora,
       r.id_tercerizadora, r.recupero, r.surge, r.legales, r.observaciones, r.observacion_interna, r.motivo_baja,
       r.estado AS id_estado, NULL::varchar AS estado_descripcion
FROM compras.requerimiento r
JOIN compras.sector_requerimiento s ON s.id_sector = r.id_sector
LEFT JOIN public.afiliado a ON a.cuil_titular = r.afiliado_cuil_titular AND a.inte = r.afiliado_int
LEFT JOIN public.seccional sec ON sec.id_seccional = a.id_seccional
LEFT JOIN LATERAL (
    SELECT ad.* FROM public.afi_domicilio ad
    WHERE ad.cuil_titular = a.cuil_titular AND (ad.inte = a.inte OR ad.inte = 0)
      AND ad.domi_tipo = 'P' AND ad.alta_usr <> 'datosveraz' AND ad.baja_fecha IS NULL
    ORDER BY CASE WHEN ad.inte = a.inte THEN 0 ELSE 1 END, ad.id_domicilio DESC
    LIMIT 1
) dom ON TRUE
LEFT JOIN public.localidad loc ON loc.id_localidad = dom.localidad
LEFT JOIN public.provincia prov ON prov.id_provincia = dom.provincia;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_detalles_vigentes()
RETURNS TABLE (
    id compras.requerimiento_detalle.id_detalle%TYPE,
    id_requerimiento compras.requerimiento_detalle.id_requerimiento%TYPE,
    tipo_item compras.requerimiento_detalle.tipo_item%TYPE,
    id_tipo_prestacion compras.requerimiento_detalle.id_tipo_prestacion%TYPE,
    tipo_prestacion varchar,
    codigo_item varchar,
    descripcion_item varchar,
    id_prestacion compras.requerimiento_detalle.id_prestacion%TYPE,
    id_tipo_nomenclador autorizaciones.nomenclador.id_tipo_nomenclador%TYPE,
    codigo_nomenclador varchar,
    descripcion_nomenclador varchar,
    id_medicamento compras.requerimiento_detalle.id_medicamento%TYPE,
    troquel integer,
    nombre_medicamento varchar,
    cantidad compras.requerimiento_detalle.cantidad%TYPE,
    precio_unitario_estimado compras.requerimiento_detalle.precio_unitario_estimado%TYPE,
    precio_total_estimado compras.requerimiento_detalle.precio_total_estimado%TYPE,
    id_prestador compras.requerimiento_detalle.id_prestador%TYPE,
    prestador_cuit varchar,
    prestador_razon_social varchar,
    observaciones compras.requerimiento_detalle.observaciones%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT d.id_detalle AS id, d.id_requerimiento, d.tipo_item, d.id_tipo_prestacion,
       tp.descripcion::varchar AS tipo_prestacion,
       CASE WHEN d.tipo_item = 'MEDICAMENTO' THEN COALESCE(m.troquel::varchar, m.id_medicamento::varchar)
            ELSE n.codigo END::varchar AS codigo_item,
       CASE WHEN d.tipo_item = 'MEDICAMENTO' AND m.id_medicamento IS NULL THEN '[MEDICAMENTO NO RESUELTO]'
            WHEN d.tipo_item = 'MEDICAMENTO' THEN med.nombre
            WHEN d.tipo_item = 'NOMENCLADOR' AND n.id_prestacion IS NULL THEN '[PRESTACION NO RESUELTA]'
            WHEN d.tipo_item = 'NOMENCLADOR' THEN n.descripcion
            ELSE d.descripcion_nomenclador END::varchar AS descripcion_item,
       d.id_prestacion, n.id_tipo_nomenclador, n.codigo::varchar AS codigo_nomenclador,
       n.descripcion::varchar AS descripcion_nomenclador, d.id_medicamento, m.troquel::integer AS troquel,
       med.nombre::varchar AS nombre_medicamento, d.cantidad, d.precio_unitario_estimado, d.precio_total_estimado,
       d.id_prestador, p.cuit::varchar AS prestador_cuit,
       CASE WHEN d.id_prestador IS NOT NULL AND p.id_prestador IS NULL THEN '[PRESTADOR NO RESUELTO]'
            ELSE p.descripcion END::varchar AS prestador_razon_social, d.observaciones
FROM compras.requerimiento_detalle d
LEFT JOIN compras.tipo_prestacion tp ON tp.id_tipo_prestacion = d.id_tipo_prestacion
LEFT JOIN autorizaciones.nomenclador n ON n.id_prestacion = d.id_prestacion AND d.tipo_item = 'NOMENCLADOR'
LEFT JOIN public.medicamentos m ON m.id_medicamento = d.id_medicamento AND d.tipo_item = 'MEDICAMENTO'
CROSS JOIN LATERAL (
    SELECT NULLIF(concat_ws(' ', NULLIF(btrim(m.nombre), ''), NULLIF(btrim(m.presentacion), '')), '') AS nombre
) med
LEFT JOIN public.prestador p ON p.id_prestador = d.id_prestador
WHERE d.baja_fecha IS NULL;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_requerimiento(p_id integer)
RETURNS TABLE (
    id compras.requerimiento.id_requerimiento%TYPE,
    alta_fecha compras.requerimiento.alta_fecha%TYPE,
    alta_usr compras.requerimiento.alta_usr%TYPE,
    modi_fecha compras.requerimiento.modi_fecha%TYPE,
    modi_usr compras.requerimiento.modi_usr%TYPE,
    baja_fecha compras.requerimiento.baja_fecha%TYPE,
    baja_usr compras.requerimiento.baja_usr%TYPE,
    afiliado_cuil_titular compras.requerimiento.afiliado_cuil_titular%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE,
    afiliado_id_ospim public.afiliado.id_ospim%TYPE,
    afiliado_nombre public.afiliado.nombre%TYPE,
    afiliado_apellido public.afiliado.apellido%TYPE,
    afiliado_nombre_apellido varchar,
    afiliado_documento_tipo public.afiliado.documento_tipo%TYPE,
    afiliado_documento_nro public.afiliado.docu_numero%TYPE,
    afiliado_documento varchar,
    afiliado_direccion varchar,
    afiliado_localidad varchar,
    afiliado_provincia varchar,
    afiliado_celular varchar,
    afiliado_telefono varchar,
    afiliado_email public.afiliado.email%TYPE,
    afiliado_id_seccional public.afiliado.id_seccional%TYPE,
    afiliado_seccional_descripcion public.seccional.descripcion%TYPE,
    id_sector compras.requerimiento.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE,
    requiere_afiliado compras.sector_requerimiento.requiere_afiliado%TYPE,
    cargo_ospim compras.requerimiento.cargo_ospim%TYPE,
    cargo_tercerizadora compras.requerimiento.cargo_tercerizadora%TYPE,
    id_tercerizadora compras.requerimiento.id_tercerizadora%TYPE,
    recupero compras.requerimiento.recupero%TYPE,
    surge compras.requerimiento.surge%TYPE,
    legales compras.requerimiento.legales%TYPE,
    observaciones compras.requerimiento.observaciones%TYPE,
    observacion_interna compras.requerimiento.observacion_interna%TYPE,
    motivo_baja compras.requerimiento.motivo_baja%TYPE,
    id_estado compras.requerimiento.estado%TYPE,
    estado_descripcion varchar
)
LANGUAGE sql STABLE AS $func$
SELECT r.*
FROM compras.consulta_cabeceras() AS r
WHERE r.id = p_id;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_detalle_requerimiento(p_id integer)
RETURNS TABLE (
    id compras.requerimiento_detalle.id_detalle%TYPE,
    id_requerimiento compras.requerimiento_detalle.id_requerimiento%TYPE,
    tipo_item compras.requerimiento_detalle.tipo_item%TYPE,
    id_tipo_prestacion compras.requerimiento_detalle.id_tipo_prestacion%TYPE,
    tipo_prestacion varchar,
    codigo_item varchar,
    descripcion_item varchar,
    id_prestacion compras.requerimiento_detalle.id_prestacion%TYPE,
    id_tipo_nomenclador autorizaciones.nomenclador.id_tipo_nomenclador%TYPE,
    codigo_nomenclador varchar,
    descripcion_nomenclador varchar,
    id_medicamento compras.requerimiento_detalle.id_medicamento%TYPE,
    troquel integer,
    nombre_medicamento varchar,
    cantidad compras.requerimiento_detalle.cantidad%TYPE,
    precio_unitario_estimado compras.requerimiento_detalle.precio_unitario_estimado%TYPE,
    precio_total_estimado compras.requerimiento_detalle.precio_total_estimado%TYPE,
    id_prestador compras.requerimiento_detalle.id_prestador%TYPE,
    prestador_cuit varchar,
    prestador_razon_social varchar,
    observaciones compras.requerimiento_detalle.observaciones%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT d.*
FROM compras.consulta_detalles_vigentes() AS d
WHERE d.id_requerimiento = p_id
ORDER BY d.id;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_requerimientos(
    p_estado integer,
    p_sector integer,
    p_cuil varchar,
    p_integrante integer,
    p_tercerizadora varchar,
    p_recupero boolean,
    p_surge boolean,
    p_texto varchar,
    p_desde date,
    p_hasta date,
    p_requerimiento integer,
    p_anulado integer
)
RETURNS TABLE (
    id compras.requerimiento.id_requerimiento%TYPE,
    alta_fecha compras.requerimiento.alta_fecha%TYPE,
    alta_usr compras.requerimiento.alta_usr%TYPE,
    modi_fecha compras.requerimiento.modi_fecha%TYPE,
    modi_usr compras.requerimiento.modi_usr%TYPE,
    baja_fecha compras.requerimiento.baja_fecha%TYPE,
    baja_usr compras.requerimiento.baja_usr%TYPE,
    afiliado_cuil_titular compras.requerimiento.afiliado_cuil_titular%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE,
    afiliado_id_ospim public.afiliado.id_ospim%TYPE,
    afiliado_nombre public.afiliado.nombre%TYPE,
    afiliado_apellido public.afiliado.apellido%TYPE,
    afiliado_nombre_apellido varchar,
    afiliado_documento_tipo public.afiliado.documento_tipo%TYPE,
    afiliado_documento_nro public.afiliado.docu_numero%TYPE,
    afiliado_documento varchar,
    afiliado_direccion varchar,
    afiliado_localidad varchar,
    afiliado_provincia varchar,
    afiliado_celular varchar,
    afiliado_telefono varchar,
    afiliado_email public.afiliado.email%TYPE,
    afiliado_id_seccional public.afiliado.id_seccional%TYPE,
    afiliado_seccional_descripcion public.seccional.descripcion%TYPE,
    id_sector compras.requerimiento.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE,
    requiere_afiliado compras.sector_requerimiento.requiere_afiliado%TYPE,
    cargo_ospim compras.requerimiento.cargo_ospim%TYPE,
    cargo_tercerizadora compras.requerimiento.cargo_tercerizadora%TYPE,
    id_tercerizadora compras.requerimiento.id_tercerizadora%TYPE,
    recupero compras.requerimiento.recupero%TYPE,
    surge compras.requerimiento.surge%TYPE,
    legales compras.requerimiento.legales%TYPE,
    observaciones compras.requerimiento.observaciones%TYPE,
    observacion_interna compras.requerimiento.observacion_interna%TYPE,
    motivo_baja compras.requerimiento.motivo_baja%TYPE,
    id_estado compras.requerimiento.estado%TYPE,
    estado_descripcion varchar
)
LANGUAGE sql STABLE AS $func$
SELECT rb.*
FROM compras.consulta_cabeceras() AS rb
     CROSS JOIN (SELECT NULLIF(upper(btrim(p_texto)), '') AS texto
                      , NULLIF(regexp_replace(COALESCE(p_cuil, ''), '[^0-9]', '', 'g'), '') AS cuil) AS filtro
WHERE (rb.baja_fecha IS NULL OR rb.id_estado = p_anulado)
  AND (p_estado IS NULL OR rb.id_estado = p_estado)
  AND (p_sector IS NULL OR rb.id_sector = p_sector)
  AND (p_requerimiento IS NULL OR rb.id = p_requerimiento)
  AND (filtro.cuil IS NULL
    OR regexp_replace(COALESCE(rb.afiliado_cuil_titular, ''), '[^0-9]', '', 'g') LIKE '%' || filtro.cuil || '%')
  AND (p_integrante IS NULL OR rb.afiliado_int = p_integrante)
  AND (NULLIF(btrim(p_tercerizadora), '') IS NULL
    OR upper(COALESCE(rb.id_tercerizadora, '')) = upper(btrim(p_tercerizadora)))
  AND (p_recupero IS NULL OR rb.recupero = p_recupero)
  AND (p_surge IS NULL OR rb.surge = p_surge)
  AND (p_desde IS NULL OR rb.alta_fecha >= p_desde)
  AND (p_hasta IS NULL OR rb.alta_fecha < (p_hasta + CAST('1 day' AS interval)))
  AND (filtro.texto IS NULL
    OR rb.id::varchar = btrim(p_texto)
    OR upper(COALESCE(rb.observaciones, '')) LIKE '%' || filtro.texto || '%'
    OR upper(COALESCE(rb.sector_descripcion, '')) LIKE '%' || filtro.texto || '%'
    OR upper(COALESCE(rb.afiliado_nombre_apellido, '')) LIKE '%' || filtro.texto || '%'
    OR upper(COALESCE(rb.afiliado_documento, '')) LIKE '%' || filtro.texto || '%'
    OR EXISTS (SELECT 1
               FROM compras.consulta_detalles_vigentes() AS d
               WHERE d.id_requerimiento = rb.id
                 AND (upper(COALESCE(d.tipo_item, '')) LIKE '%' || filtro.texto || '%'
                   OR upper(COALESCE(d.codigo_nomenclador, '')) LIKE '%' || filtro.texto || '%'
                   OR upper(COALESCE(d.descripcion_nomenclador, '')) LIKE '%' || filtro.texto || '%'
                   OR upper(COALESCE(d.nombre_medicamento, '')) LIKE '%' || filtro.texto || '%'
                   OR COALESCE(d.troquel::varchar, '') LIKE '%' || btrim(p_texto) || '%'
                   OR upper(COALESCE(d.observaciones, '')) LIKE '%' || filtro.texto || '%')))
ORDER BY rb.id DESC;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_requerimientos_iniciales(p_anulado integer, p_limite integer, p_offset bigint)
RETURNS TABLE (
    id compras.requerimiento.id_requerimiento%TYPE,
    alta_fecha compras.requerimiento.alta_fecha%TYPE,
    alta_usr compras.requerimiento.alta_usr%TYPE,
    modi_fecha compras.requerimiento.modi_fecha%TYPE,
    modi_usr compras.requerimiento.modi_usr%TYPE,
    baja_fecha compras.requerimiento.baja_fecha%TYPE,
    baja_usr compras.requerimiento.baja_usr%TYPE,
    afiliado_cuil_titular compras.requerimiento.afiliado_cuil_titular%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE,
    afiliado_id_ospim public.afiliado.id_ospim%TYPE,
    afiliado_nombre public.afiliado.nombre%TYPE,
    afiliado_apellido public.afiliado.apellido%TYPE,
    afiliado_nombre_apellido varchar,
    afiliado_documento_tipo public.afiliado.documento_tipo%TYPE,
    afiliado_documento_nro public.afiliado.docu_numero%TYPE,
    afiliado_documento varchar,
    afiliado_direccion varchar,
    afiliado_localidad varchar,
    afiliado_provincia varchar,
    afiliado_celular varchar,
    afiliado_telefono varchar,
    afiliado_email public.afiliado.email%TYPE,
    afiliado_id_seccional public.afiliado.id_seccional%TYPE,
    afiliado_seccional_descripcion public.seccional.descripcion%TYPE,
    id_sector compras.requerimiento.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE,
    requiere_afiliado compras.sector_requerimiento.requiere_afiliado%TYPE,
    cargo_ospim compras.requerimiento.cargo_ospim%TYPE,
    cargo_tercerizadora compras.requerimiento.cargo_tercerizadora%TYPE,
    id_tercerizadora compras.requerimiento.id_tercerizadora%TYPE,
    recupero compras.requerimiento.recupero%TYPE,
    surge compras.requerimiento.surge%TYPE,
    legales compras.requerimiento.legales%TYPE,
    observaciones compras.requerimiento.observaciones%TYPE,
    observacion_interna compras.requerimiento.observacion_interna%TYPE,
    motivo_baja compras.requerimiento.motivo_baja%TYPE,
    id_estado compras.requerimiento.estado%TYPE,
    estado_descripcion varchar,
    total_registros bigint
)
LANGUAGE sql STABLE AS $func$
SELECT rb.*, pagina.total_registros
FROM (
    SELECT r.id_requerimiento, count(*) OVER () AS total_registros
    FROM compras.requerimiento r
    JOIN compras.sector_requerimiento s ON s.id_sector = r.id_sector
    WHERE r.baja_fecha IS NULL OR r.estado = p_anulado
    ORDER BY r.id_requerimiento DESC
    LIMIT p_limite OFFSET p_offset
) pagina
JOIN compras.consulta_cabeceras() rb ON rb.id = pagina.id_requerimiento
ORDER BY rb.id DESC;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_requerimientos_paginados(
    p_estado integer,
    p_sector integer,
    p_cuil varchar,
    p_integrante integer,
    p_tercerizadora varchar,
    p_recupero boolean,
    p_surge boolean,
    p_texto varchar,
    p_desde date,
    p_hasta date,
    p_requerimiento integer,
    p_anulado integer,
    p_estado_rp integer,
    p_limite integer,
    p_offset bigint
)
RETURNS TABLE (
    id compras.requerimiento.id_requerimiento%TYPE,
    alta_fecha compras.requerimiento.alta_fecha%TYPE,
    alta_usr compras.requerimiento.alta_usr%TYPE,
    modi_fecha compras.requerimiento.modi_fecha%TYPE,
    modi_usr compras.requerimiento.modi_usr%TYPE,
    baja_fecha compras.requerimiento.baja_fecha%TYPE,
    baja_usr compras.requerimiento.baja_usr%TYPE,
    afiliado_cuil_titular compras.requerimiento.afiliado_cuil_titular%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE,
    afiliado_id_ospim public.afiliado.id_ospim%TYPE,
    afiliado_nombre public.afiliado.nombre%TYPE,
    afiliado_apellido public.afiliado.apellido%TYPE,
    afiliado_nombre_apellido varchar,
    afiliado_documento_tipo public.afiliado.documento_tipo%TYPE,
    afiliado_documento_nro public.afiliado.docu_numero%TYPE,
    afiliado_documento varchar,
    afiliado_direccion varchar,
    afiliado_localidad varchar,
    afiliado_provincia varchar,
    afiliado_celular varchar,
    afiliado_telefono varchar,
    afiliado_email public.afiliado.email%TYPE,
    afiliado_id_seccional public.afiliado.id_seccional%TYPE,
    afiliado_seccional_descripcion public.seccional.descripcion%TYPE,
    id_sector compras.requerimiento.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE,
    requiere_afiliado compras.sector_requerimiento.requiere_afiliado%TYPE,
    cargo_ospim compras.requerimiento.cargo_ospim%TYPE,
    cargo_tercerizadora compras.requerimiento.cargo_tercerizadora%TYPE,
    id_tercerizadora compras.requerimiento.id_tercerizadora%TYPE,
    recupero compras.requerimiento.recupero%TYPE,
    surge compras.requerimiento.surge%TYPE,
    legales compras.requerimiento.legales%TYPE,
    observaciones compras.requerimiento.observaciones%TYPE,
    observacion_interna compras.requerimiento.observacion_interna%TYPE,
    motivo_baja compras.requerimiento.motivo_baja%TYPE,
    id_estado compras.requerimiento.estado%TYPE,
    estado_descripcion varchar,
    total_registros bigint
)
LANGUAGE sql STABLE AS $func$
WITH requerimientos AS (
    SELECT * FROM compras.consulta_requerimientos(
        p_estado, p_sector, p_cuil, p_integrante, p_tercerizadora, p_recupero,
        p_surge, p_texto, p_desde, p_hasta, p_requerimiento, p_anulado
    )
    UNION ALL
    SELECT * FROM compras.consulta_requerimientos(
        p_estado_rp, p_sector, p_cuil, p_integrante, p_tercerizadora, p_recupero,
        p_surge, p_texto, p_desde, p_hasta, p_requerimiento, p_anulado
    ) WHERE p_estado_rp IS NOT NULL
)
SELECT rb.*, (SELECT count(*) FROM requerimientos) AS total_registros
FROM requerimientos rb
ORDER BY rb.id DESC
LIMIT p_limite OFFSET p_offset;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_requerimiento_pdf(p_id integer)
RETURNS TABLE (
    id_requerimiento compras.requerimiento.id_requerimiento%TYPE,
    alta_fecha compras.requerimiento.alta_fecha%TYPE,
    alta_usr compras.requerimiento.alta_usr%TYPE,
    id_estado compras.requerimiento.estado%TYPE,
    estado_descripcion varchar,
    id_sector compras.requerimiento.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE,
    requiere_afiliado compras.sector_requerimiento.requiere_afiliado%TYPE,
    afiliado_id_ospim public.afiliado.id_ospim%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE,
    afiliado_nombre_apellido varchar,
    afiliado_documento varchar,
    afiliado_direccion varchar,
    afiliado_localidad varchar,
    afiliado_provincia varchar,
    afiliado_celular varchar,
    afiliado_telefono varchar,
    afiliado_email public.afiliado.email%TYPE,
    afiliado_seccional public.seccional.descripcion%TYPE,
    cargo_ospim compras.requerimiento.cargo_ospim%TYPE,
    cargo_tercerizadora compras.requerimiento.cargo_tercerizadora%TYPE,
    id_tercerizadora compras.requerimiento.id_tercerizadora%TYPE,
    recupero compras.requerimiento.recupero%TYPE,
    surge compras.requerimiento.surge%TYPE,
    observaciones compras.requerimiento.observaciones%TYPE,
    detalle_id compras.requerimiento_detalle.id_detalle%TYPE,
    detalle_orden integer,
    tipo_item compras.requerimiento_detalle.tipo_item%TYPE,
    codigo_item varchar,
    descripcion_item varchar,
    id_prestacion compras.requerimiento_detalle.id_prestacion%TYPE,
    id_tipo_nomenclador autorizaciones.nomenclador.id_tipo_nomenclador%TYPE,
    codigo_nomenclador varchar,
    descripcion_nomenclador varchar,
    id_medicamento compras.requerimiento_detalle.id_medicamento%TYPE,
    troquel integer,
    nombre_medicamento varchar,
    cantidad compras.requerimiento_detalle.cantidad%TYPE,
    precio_unitario_estimado compras.requerimiento_detalle.precio_unitario_estimado%TYPE,
    precio_total_estimado compras.requerimiento_detalle.precio_total_estimado%TYPE,
    prestador_razon_social varchar,
    prestador_cuit varchar,
    detalle_observaciones compras.requerimiento_detalle.observaciones%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT rb.id AS id_requerimiento, rb.alta_fecha, rb.alta_usr, rb.id_estado, rb.estado_descripcion,
       rb.id_sector, rb.sector_descripcion, rb.requiere_afiliado, rb.afiliado_id_ospim, rb.afiliado_int,
       rb.afiliado_nombre_apellido, rb.afiliado_documento, rb.afiliado_direccion, rb.afiliado_localidad,
       rb.afiliado_provincia, rb.afiliado_celular, rb.afiliado_telefono, rb.afiliado_email,
       rb.afiliado_seccional_descripcion AS afiliado_seccional, rb.cargo_ospim, rb.cargo_tercerizadora,
       rb.id_tercerizadora, rb.recupero, rb.surge, rb.observaciones, d.id AS detalle_id,
       CASE WHEN d.id IS NOT NULL THEN row_number() OVER (PARTITION BY rb.id ORDER BY d.id)::integer END AS detalle_orden,
       d.tipo_item, d.codigo_item, d.descripcion_item, d.id_prestacion, d.id_tipo_nomenclador, d.codigo_nomenclador,
       d.descripcion_nomenclador, d.id_medicamento, d.troquel, d.nombre_medicamento, d.cantidad,
       d.precio_unitario_estimado, d.precio_total_estimado, d.prestador_razon_social, d.prestador_cuit,
       d.observaciones AS detalle_observaciones
FROM compras.consulta_cabeceras() rb
LEFT JOIN compras.consulta_detalles_vigentes() d ON d.id_requerimiento = rb.id
WHERE rb.id = p_id
ORDER BY d.id NULLS LAST;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_afiliado_vigente(p_cuil varchar, p_integrante integer)
RETURNS TABLE (
    afiliado_cuil_titular public.afiliado.cuil_titular%TYPE,
    afiliado_int public.afiliado.inte%TYPE,
    afiliado_id_ospim public.afiliado.id_ospim%TYPE,
    afiliado_nombre public.afiliado.nombre%TYPE,
    afiliado_apellido public.afiliado.apellido%TYPE,
    afiliado_nombre_apellido varchar,
    afiliado_documento_tipo public.afiliado.documento_tipo%TYPE,
    afiliado_documento_nro public.afiliado.docu_numero%TYPE,
    afiliado_documento varchar,
    afiliado_direccion varchar,
    afiliado_localidad varchar,
    afiliado_provincia varchar,
    afiliado_celular varchar,
    afiliado_telefono varchar,
    afiliado_email public.afiliado.email%TYPE,
    afiliado_id_seccional public.afiliado.id_seccional%TYPE,
    afiliado_seccional_descripcion public.seccional.descripcion%TYPE
)
LANGUAGE sql VOLATILE AS $func$
SELECT a.cuil_titular AS afiliado_cuil_titular, a.inte AS afiliado_int, a.id_ospim AS afiliado_id_ospim,
       a.nombre AS afiliado_nombre, a.apellido AS afiliado_apellido,
       NULLIF(concat_ws(', ', NULLIF(btrim(a.apellido), ''), NULLIF(btrim(a.nombre), '')), '')::varchar AS afiliado_nombre_apellido,
       a.documento_tipo AS afiliado_documento_tipo, a.docu_numero AS afiliado_documento_nro,
       NULLIF(concat_ws(' ', NULLIF(btrim(a.documento_tipo), ''), NULLIF(btrim(a.docu_numero), '')), '')::varchar
           AS afiliado_documento,
       NULLIF(concat_ws(' ', NULLIF(btrim(dom.calle), ''), dom.numero::varchar,
                        'Piso ' || NULLIF(btrim(dom.piso), ''), 'Dto ' || NULLIF(btrim(dom.depto), '')), '')::varchar
           AS afiliado_direccion,
       loc.detalle::varchar AS afiliado_localidad, prov.detalle::varchar AS afiliado_provincia,
       NULLIF(concat_ws(' ', NULLIF(btrim(dom.cod_area_celular), ''), NULLIF(btrim(dom.celular), '')), '')::varchar
           AS afiliado_celular,
       NULLIF(concat_ws(' ', NULLIF(btrim(dom.cod_area_telefono), ''), NULLIF(btrim(dom.telefono), '')), '')::varchar
           AS afiliado_telefono,
       a.email AS afiliado_email, a.id_seccional AS afiliado_id_seccional, sec.descripcion AS afiliado_seccional_descripcion
FROM public.afiliado a
LEFT JOIN public.seccional sec ON sec.id_seccional = a.id_seccional
LEFT JOIN LATERAL (
    SELECT ad.* FROM public.afi_domicilio ad
    WHERE ad.cuil_titular = a.cuil_titular AND (ad.inte = a.inte OR ad.inte = 0)
      AND ad.domi_tipo = 'P' AND ad.alta_usr <> 'datosveraz' AND ad.baja_fecha IS NULL
    ORDER BY CASE WHEN ad.inte = a.inte THEN 0 ELSE 1 END, ad.id_domicilio DESC
    LIMIT 1
) dom ON TRUE
LEFT JOIN public.localidad loc ON loc.id_localidad = dom.localidad
LEFT JOIN public.provincia prov ON prov.id_provincia = dom.provincia
WHERE a.cuil_titular = p_cuil AND a.inte = p_integrante AND a.baja_fecha IS NULL
FOR SHARE OF a;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_detalle_persistido(p_id integer)
RETURNS TABLE (
    id compras.requerimiento_detalle.id_detalle%TYPE,
    tipo_prestacion varchar,
    codigo_item varchar,
    descripcion_item varchar,
    prestador_cuit varchar,
    prestador_razon_social varchar,
    id_requerimiento compras.requerimiento_detalle.id_requerimiento%TYPE,
    tipo_item compras.requerimiento_detalle.tipo_item%TYPE,
    id_tipo_prestacion compras.requerimiento_detalle.id_tipo_prestacion%TYPE,
    id_prestacion compras.requerimiento_detalle.id_prestacion%TYPE,
    id_tipo_nomenclador compras.requerimiento_detalle.id_tipo_nomenclador%TYPE,
    codigo_nomenclador compras.requerimiento_detalle.codigo_nomenclador%TYPE,
    descripcion_nomenclador compras.requerimiento_detalle.descripcion_nomenclador%TYPE,
    id_medicamento compras.requerimiento_detalle.id_medicamento%TYPE,
    troquel compras.requerimiento_detalle.troquel%TYPE,
    nombre_medicamento compras.requerimiento_detalle.nombre_medicamento%TYPE,
    cantidad compras.requerimiento_detalle.cantidad%TYPE,
    precio_unitario_estimado compras.requerimiento_detalle.precio_unitario_estimado%TYPE,
    precio_total_estimado compras.requerimiento_detalle.precio_total_estimado%TYPE,
    id_prestador compras.requerimiento_detalle.id_prestador%TYPE,
    observaciones compras.requerimiento_detalle.observaciones%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT d.id_detalle AS id, tp.descripcion::varchar AS tipo_prestacion,
       CASE WHEN d.tipo_item = 'MEDICAMENTO' THEN COALESCE(d.troquel::varchar, d.id_medicamento::varchar)
            ELSE d.codigo_nomenclador END::varchar AS codigo_item,
       CASE WHEN d.tipo_item = 'MEDICAMENTO' THEN d.nombre_medicamento
            ELSE d.descripcion_nomenclador END::varchar AS descripcion_item,
       NULL::varchar AS prestador_cuit, NULL::varchar AS prestador_razon_social,
       d.id_requerimiento, d.tipo_item, d.id_tipo_prestacion, d.id_prestacion, d.id_tipo_nomenclador,
       d.codigo_nomenclador, d.descripcion_nomenclador, d.id_medicamento, d.troquel, d.nombre_medicamento,
       d.cantidad, d.precio_unitario_estimado, d.precio_total_estimado, d.id_prestador, d.observaciones
FROM compras.requerimiento_detalle d
LEFT JOIN compras.tipo_prestacion tp ON tp.id_tipo_prestacion = d.id_tipo_prestacion
WHERE d.id_requerimiento = p_id AND d.baja_fecha IS NULL
ORDER BY d.id_detalle;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_tipos_prestacion()
RETURNS TABLE (
    id_tipo_prestacion compras.tipo_prestacion.id_tipo_prestacion%TYPE,
    descripcion compras.tipo_prestacion.descripcion%TYPE,
    id_sector compras.tipo_prestacion.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT t.id_tipo_prestacion, t.descripcion, t.id_sector, s.descripcion AS sector_descripcion
FROM compras.tipo_prestacion AS t
     INNER JOIN compras.sector_requerimiento AS s ON s.id_sector = t.id_sector
WHERE s.activo = TRUE AND s.baja_fecha IS NULL
ORDER BY t.id_tipo_prestacion;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_sector_vigente(p_sector integer)
RETURNS TABLE (
    id compras.sector_requerimiento.id_sector%TYPE,
    descripcion compras.sector_requerimiento.descripcion%TYPE,
    requiere_afiliado compras.sector_requerimiento.requiere_afiliado%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT s.id_sector AS id, s.descripcion, s.requiere_afiliado
FROM compras.sector_requerimiento AS s
WHERE s.id_sector = p_sector AND s.activo = TRUE AND s.baja_fecha IS NULL;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_empresas_cotizacion(
    p_cuit varchar,
    p_descripcion varchar,
    p_sucursal varchar,
    p_limite integer
)
RETURNS TABLE (
    cuit varchar,
    sucursal varchar,
    razon_soc varchar
)
LANGUAGE sql STABLE AS $func$
SELECT btrim(e.cuit)::varchar, btrim(e.sucursal)::varchar, btrim(e.razon_soc)::varchar
FROM informacion_afip.empresa e
WHERE e.baja_fecha IS NULL
  AND length(btrim(e.cuit)) BETWEEN 1 AND 11
  AND length(btrim(e.sucursal)) BETWEEN 1 AND 6
  AND btrim(e.razon_soc) <> ''
  AND (NULLIF(btrim(p_cuit), '') IS NULL OR btrim(e.cuit) = btrim(p_cuit))
  AND (NULLIF(btrim(p_sucursal), '') IS NULL OR btrim(e.sucursal) = btrim(p_sucursal))
  AND (NULLIF(btrim(p_descripcion), '') IS NULL
       OR upper(e.razon_soc) LIKE '%' || upper(btrim(p_descripcion)) || '%')
ORDER BY e.razon_soc, e.cuit, e.sucursal
LIMIT CASE WHEN p_limite > 0 THEN LEAST(p_limite, 100) ELSE 100 END;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_empresas_cotizacion_rapida(
    p_cuit varchar,
    p_descripcion varchar,
    p_sucursal varchar,
    p_limite integer
)
RETURNS TABLE (
    cuit varchar,
    sucursal varchar,
    razon_soc varchar
)
LANGUAGE sql STABLE AS $func$
WITH filtro AS (
    SELECT NULLIF(btrim(p_cuit), '') AS cuit, NULLIF(btrim(p_sucursal), '') AS sucursal,
           '%' || NULLIF(upper(btrim(p_descripcion)), '') || '%' AS patron
)
SELECT btrim(q.cuit)::varchar AS cuit, btrim(q.sucursal)::varchar AS sucursal,
       btrim(q.razon_soc)::varchar AS razon_soc
FROM filtro f
CROSS JOIN LATERAL (
    -- El CUIT exacto usa el indice del padron y limita en orden de sucursal.
    (SELECT e.cuit, e.sucursal, e.razon_soc
     FROM informacion_afip.empresa e
     WHERE f.cuit ~ '^[0-9]{11}$' AND e.cuit = f.cuit
       AND (f.sucursal IS NULL OR e.sucursal = f.sucursal)
       AND (f.patron IS NULL OR upper(e.razon_soc) LIKE f.patron)
       AND e.baja_fecha IS NULL
       AND length(btrim(e.cuit)) BETWEEN 1 AND 11
       AND length(btrim(e.sucursal)) BETWEEN 1 AND 6 AND btrim(e.razon_soc) <> ''
     ORDER BY e.cuit, e.sucursal
     LIMIT CASE WHEN p_limite > 0 THEN LEAST(p_limite, 101) ELSE 101 END)
    UNION ALL
    -- Por descripcion se limita antes de ordenar el resultado visible.
    (SELECT e.cuit, e.sucursal, e.razon_soc
     FROM informacion_afip.empresa e
     WHERE f.cuit IS NULL AND length(btrim(p_descripcion)) >= 3
       AND upper(e.razon_soc) LIKE f.patron
       AND (f.sucursal IS NULL OR btrim(e.sucursal) = f.sucursal)
       AND e.baja_fecha IS NULL
       AND length(btrim(e.cuit)) BETWEEN 1 AND 11
       AND length(btrim(e.sucursal)) BETWEEN 1 AND 6 AND btrim(e.razon_soc) <> ''
     LIMIT CASE WHEN p_limite > 0 THEN LEAST(p_limite, 101) ELSE 101 END)
) q
ORDER BY razon_soc, cuit, sucursal;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_documentos_resueltos()
RETURNS TABLE (
    id_requerimiento_presupuesto compras.requerimiento_presupuesto.id_requerimiento_presupuesto%TYPE,
    id_requerimiento compras.requerimiento_presupuesto.id_requerimiento%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    fecha_documento compras.requerimiento_presupuesto.fecha_documento%TYPE,
    numero_receta compras.requerimiento_presupuesto.numero_receta%TYPE,
    id_prestador compras.requerimiento_presupuesto.id_prestador%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE,
    descripcion_empresa varchar,
    dl_group_id compras.requerimiento_presupuesto.dl_group_id%TYPE,
    dl_folder_id compras.requerimiento_presupuesto.dl_folder_id%TYPE,
    dl_file_entry_id compras.requerimiento_presupuesto.dl_file_entry_id%TYPE,
    dl_file_uuid compras.requerimiento_presupuesto.dl_file_uuid%TYPE,
    nombre_original compras.requerimiento_presupuesto.nombre_original%TYPE,
    nombre_persistido compras.requerimiento_presupuesto.nombre_persistido%TYPE,
    titulo compras.requerimiento_presupuesto.titulo%TYPE,
    descripcion_prestador varchar,
    alta_fecha compras.requerimiento_presupuesto.alta_fecha%TYPE,
    alta_usr compras.requerimiento_presupuesto.alta_usr%TYPE,
    baja_fecha compras.requerimiento_presupuesto.baja_fecha%TYPE,
    baja_usr compras.requerimiento_presupuesto.baja_usr%TYPE,
    empresa_adjudicada compras.requerimiento_presupuesto.empresa_adjudicada%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT rp.id_requerimiento_presupuesto, rp.id_requerimiento, rp.tipo_documento, rp.fecha_documento, rp.numero_receta,
       rp.id_prestador, rp.empresa_cuit, rp.empresa_sucursal,
       CASE WHEN rp.empresa_cuit IS NULL OR rp.empresa_sucursal IS NULL THEN rp.descripcion_empresa
            WHEN e.cuit IS NULL THEN '[EMPRESA NO RESUELTA]'
            ELSE e.razon_soc END::varchar AS descripcion_empresa,
       rp.dl_group_id, rp.dl_folder_id, rp.dl_file_entry_id, rp.dl_file_uuid,
       rp.nombre_original, rp.nombre_persistido, rp.titulo,
       CASE WHEN rp.id_prestador IS NOT NULL AND p.id_prestador IS NULL THEN '[PRESTADOR NO RESUELTO]'
            ELSE p.descripcion END::varchar AS descripcion_prestador,
       rp.alta_fecha, rp.alta_usr, rp.baja_fecha, rp.baja_usr, rp.empresa_adjudicada
FROM compras.requerimiento_presupuesto rp
LEFT JOIN public.prestador p ON p.id_prestador = rp.id_prestador
LEFT JOIN informacion_afip.empresa e ON e.cuit = rp.empresa_cuit AND e.sucursal = rp.empresa_sucursal;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_documentos(p_id integer, p_tipo integer)
RETURNS TABLE (
    id_requerimiento_presupuesto compras.requerimiento_presupuesto.id_requerimiento_presupuesto%TYPE,
    id_requerimiento compras.requerimiento_presupuesto.id_requerimiento%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    fecha_documento compras.requerimiento_presupuesto.fecha_documento%TYPE,
    numero_receta compras.requerimiento_presupuesto.numero_receta%TYPE,
    id_prestador compras.requerimiento_presupuesto.id_prestador%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE,
    descripcion_empresa varchar,
    dl_group_id compras.requerimiento_presupuesto.dl_group_id%TYPE,
    dl_folder_id compras.requerimiento_presupuesto.dl_folder_id%TYPE,
    dl_file_entry_id compras.requerimiento_presupuesto.dl_file_entry_id%TYPE,
    dl_file_uuid compras.requerimiento_presupuesto.dl_file_uuid%TYPE,
    nombre_original compras.requerimiento_presupuesto.nombre_original%TYPE,
    nombre_persistido compras.requerimiento_presupuesto.nombre_persistido%TYPE,
    titulo compras.requerimiento_presupuesto.titulo%TYPE,
    descripcion_prestador varchar,
    alta_fecha compras.requerimiento_presupuesto.alta_fecha%TYPE,
    alta_usr compras.requerimiento_presupuesto.alta_usr%TYPE,
    baja_fecha compras.requerimiento_presupuesto.baja_fecha%TYPE,
    baja_usr compras.requerimiento_presupuesto.baja_usr%TYPE,
    empresa_adjudicada compras.requerimiento_presupuesto.empresa_adjudicada%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT rp.*
FROM compras.consulta_documentos_resueltos() AS rp
WHERE rp.id_requerimiento = p_id AND rp.tipo_documento = p_tipo AND rp.baja_fecha IS NULL
ORDER BY rp.alta_fecha DESC, rp.id_requerimiento_presupuesto DESC;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_documento(p_documento integer, p_id integer, p_tipo integer)
RETURNS TABLE (
    id_requerimiento_presupuesto compras.requerimiento_presupuesto.id_requerimiento_presupuesto%TYPE,
    id_requerimiento compras.requerimiento_presupuesto.id_requerimiento%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    fecha_documento compras.requerimiento_presupuesto.fecha_documento%TYPE,
    numero_receta compras.requerimiento_presupuesto.numero_receta%TYPE,
    id_prestador compras.requerimiento_presupuesto.id_prestador%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE,
    descripcion_empresa varchar,
    dl_group_id compras.requerimiento_presupuesto.dl_group_id%TYPE,
    dl_folder_id compras.requerimiento_presupuesto.dl_folder_id%TYPE,
    dl_file_entry_id compras.requerimiento_presupuesto.dl_file_entry_id%TYPE,
    dl_file_uuid compras.requerimiento_presupuesto.dl_file_uuid%TYPE,
    nombre_original compras.requerimiento_presupuesto.nombre_original%TYPE,
    nombre_persistido compras.requerimiento_presupuesto.nombre_persistido%TYPE,
    titulo compras.requerimiento_presupuesto.titulo%TYPE,
    descripcion_prestador varchar,
    alta_fecha compras.requerimiento_presupuesto.alta_fecha%TYPE,
    alta_usr compras.requerimiento_presupuesto.alta_usr%TYPE,
    baja_fecha compras.requerimiento_presupuesto.baja_fecha%TYPE,
    baja_usr compras.requerimiento_presupuesto.baja_usr%TYPE,
    empresa_adjudicada compras.requerimiento_presupuesto.empresa_adjudicada%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT rp.*
FROM compras.consulta_documentos_resueltos() AS rp
WHERE rp.id_requerimiento_presupuesto = p_documento
  AND rp.id_requerimiento = p_id
  AND rp.tipo_documento = p_tipo
  AND rp.baja_fecha IS NULL;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_ordenes_medicas(p_id integer)
RETURNS TABLE (
    id_requerimiento_presupuesto compras.requerimiento_presupuesto.id_requerimiento_presupuesto%TYPE,
    id_requerimiento compras.requerimiento_presupuesto.id_requerimiento%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    fecha_documento compras.requerimiento_presupuesto.fecha_documento%TYPE,
    numero_receta compras.requerimiento_presupuesto.numero_receta%TYPE,
    id_prestador compras.requerimiento_presupuesto.id_prestador%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE,
    descripcion_empresa varchar,
    dl_group_id compras.requerimiento_presupuesto.dl_group_id%TYPE,
    dl_folder_id compras.requerimiento_presupuesto.dl_folder_id%TYPE,
    dl_file_entry_id compras.requerimiento_presupuesto.dl_file_entry_id%TYPE,
    dl_file_uuid compras.requerimiento_presupuesto.dl_file_uuid%TYPE,
    nombre_original compras.requerimiento_presupuesto.nombre_original%TYPE,
    nombre_persistido compras.requerimiento_presupuesto.nombre_persistido%TYPE,
    titulo compras.requerimiento_presupuesto.titulo%TYPE,
    descripcion_prestador varchar,
    alta_fecha compras.requerimiento_presupuesto.alta_fecha%TYPE,
    alta_usr compras.requerimiento_presupuesto.alta_usr%TYPE,
    baja_fecha compras.requerimiento_presupuesto.baja_fecha%TYPE,
    baja_usr compras.requerimiento_presupuesto.baja_usr%TYPE,
    empresa_adjudicada compras.requerimiento_presupuesto.empresa_adjudicada%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT rp.*
FROM compras.consulta_documentos_resueltos() AS rp
WHERE rp.id_requerimiento = p_id AND rp.tipo_documento = 2 AND rp.baja_fecha IS NULL;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_presupuestos_prestador(p_id integer, p_prestador integer)
RETURNS TABLE (
    id_requerimiento_presupuesto compras.requerimiento_presupuesto.id_requerimiento_presupuesto%TYPE,
    id_requerimiento compras.requerimiento_presupuesto.id_requerimiento%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    fecha_documento compras.requerimiento_presupuesto.fecha_documento%TYPE,
    numero_receta compras.requerimiento_presupuesto.numero_receta%TYPE,
    id_prestador compras.requerimiento_presupuesto.id_prestador%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE,
    descripcion_empresa varchar,
    dl_group_id compras.requerimiento_presupuesto.dl_group_id%TYPE,
    dl_folder_id compras.requerimiento_presupuesto.dl_folder_id%TYPE,
    dl_file_entry_id compras.requerimiento_presupuesto.dl_file_entry_id%TYPE,
    dl_file_uuid compras.requerimiento_presupuesto.dl_file_uuid%TYPE,
    nombre_original compras.requerimiento_presupuesto.nombre_original%TYPE,
    nombre_persistido compras.requerimiento_presupuesto.nombre_persistido%TYPE,
    titulo compras.requerimiento_presupuesto.titulo%TYPE,
    descripcion_prestador varchar,
    alta_fecha compras.requerimiento_presupuesto.alta_fecha%TYPE,
    alta_usr compras.requerimiento_presupuesto.alta_usr%TYPE,
    baja_fecha compras.requerimiento_presupuesto.baja_fecha%TYPE,
    baja_usr compras.requerimiento_presupuesto.baja_usr%TYPE,
    empresa_adjudicada compras.requerimiento_presupuesto.empresa_adjudicada%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT rp.*
FROM compras.consulta_documentos_resueltos() AS rp
WHERE rp.id_requerimiento = p_id
  AND rp.id_prestador = p_prestador
  AND rp.tipo_documento = 1
  AND rp.baja_fecha IS NULL
ORDER BY rp.id_requerimiento_presupuesto;
$func$;

CREATE OR REPLACE FUNCTION compras.bloquear_documento_consulta(p_id integer, p_documento integer)
RETURNS TABLE (
    id_requerimiento_presupuesto compras.requerimiento_presupuesto.id_requerimiento_presupuesto%TYPE,
    id_requerimiento compras.requerimiento_presupuesto.id_requerimiento%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    fecha_documento compras.requerimiento_presupuesto.fecha_documento%TYPE,
    numero_receta compras.requerimiento_presupuesto.numero_receta%TYPE,
    id_prestador compras.requerimiento_presupuesto.id_prestador%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE,
    descripcion_empresa compras.requerimiento_presupuesto.descripcion_empresa%TYPE,
    dl_group_id compras.requerimiento_presupuesto.dl_group_id%TYPE,
    dl_folder_id compras.requerimiento_presupuesto.dl_folder_id%TYPE,
    dl_file_entry_id compras.requerimiento_presupuesto.dl_file_entry_id%TYPE,
    dl_file_uuid compras.requerimiento_presupuesto.dl_file_uuid%TYPE,
    nombre_original compras.requerimiento_presupuesto.nombre_original%TYPE,
    nombre_persistido compras.requerimiento_presupuesto.nombre_persistido%TYPE,
    titulo compras.requerimiento_presupuesto.titulo%TYPE,
    descripcion_prestador varchar,
    alta_fecha compras.requerimiento_presupuesto.alta_fecha%TYPE,
    alta_usr compras.requerimiento_presupuesto.alta_usr%TYPE,
    baja_fecha compras.requerimiento_presupuesto.baja_fecha%TYPE,
    baja_usr compras.requerimiento_presupuesto.baja_usr%TYPE,
    empresa_adjudicada compras.requerimiento_presupuesto.empresa_adjudicada%TYPE
)
LANGUAGE sql VOLATILE AS $func$
SELECT rp.id_requerimiento_presupuesto, rp.id_requerimiento, rp.tipo_documento, rp.fecha_documento, rp.numero_receta,
       rp.id_prestador, rp.empresa_cuit, rp.empresa_sucursal, rp.descripcion_empresa,
       rp.dl_group_id, rp.dl_folder_id, rp.dl_file_entry_id, rp.dl_file_uuid,
       rp.nombre_original, rp.nombre_persistido, rp.titulo,
       CASE WHEN rp.id_prestador IS NOT NULL AND p.id_prestador IS NULL THEN '[PRESTADOR NO RESUELTO]'
            ELSE p.descripcion END::varchar AS descripcion_prestador,
       rp.alta_fecha, rp.alta_usr, rp.baja_fecha, rp.baja_usr, rp.empresa_adjudicada
FROM compras.requerimiento_presupuesto rp
LEFT JOIN public.prestador p ON p.id_prestador = rp.id_prestador
WHERE rp.id_requerimiento = p_id AND rp.id_requerimiento_presupuesto = p_documento
FOR UPDATE OF rp;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_items_historicos_afiliado(
    p_cuil varchar,
    p_integrante integer,
    p_sector integer,
    p_excluir integer,
    p_limite integer
)
RETURNS TABLE (
    id_prestacion compras.requerimiento_detalle.id_prestacion%TYPE,
    id_tipo_nomenclador autorizaciones.nomenclador.id_tipo_nomenclador%TYPE,
    codigo varchar,
    descripcion varchar,
    id_tipo_prestacion compras.requerimiento_detalle.id_tipo_prestacion%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT h.id_prestacion, h.id_tipo_nomenclador, h.codigo, h.descripcion, h.id_tipo_prestacion
FROM (
    SELECT DISTINCT ON (d.id_prestacion, n.id_tipo_nomenclador)
           d.id_prestacion, n.id_tipo_nomenclador, btrim(n.codigo)::varchar AS codigo,
           btrim(n.descripcion)::varchar AS descripcion, d.id_tipo_prestacion,
           r.alta_fecha, r.id_requerimiento, d.id_detalle
    FROM compras.requerimiento r
    JOIN compras.requerimiento_detalle d ON d.id_requerimiento = r.id_requerimiento
    JOIN autorizaciones.nomenclador n ON n.id_prestacion = d.id_prestacion
    WHERE r.afiliado_cuil_titular = p_cuil AND r.afiliado_int = p_integrante
      AND r.id_sector = p_sector AND r.id_requerimiento <> p_excluir
      AND r.baja_fecha IS NULL AND d.baja_fecha IS NULL AND d.tipo_item = 'NOMENCLADOR'
      AND d.id_prestacion > 0 AND n.id_tipo_nomenclador > 0
      AND btrim(n.codigo) NOT IN ('', '101002', '9999009') AND btrim(n.descripcion) <> ''
    ORDER BY d.id_prestacion, n.id_tipo_nomenclador, r.alta_fecha DESC NULLS LAST,
             r.id_requerimiento DESC, d.id_detalle DESC
) h
ORDER BY h.alta_fecha DESC NULLS LAST, h.id_requerimiento DESC, h.id_detalle DESC
LIMIT p_limite;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_situacion_medica_vigente(p_cuil varchar, p_integrante integer)
RETURNS boolean
LANGUAGE sql STABLE AS $func$
SELECT EXISTS (SELECT 1
               FROM public.afi_situ_medica AS sm
               WHERE sm.cuil_titular = p_cuil
                 AND sm.inte = p_integrante
                 AND sm.baja_fecha IS NULL
                 AND (sm.vigen_hasta IS NULL OR sm.vigen_hasta > CURRENT_DATE));
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_prestadores_adjudicados(p_id integer)
RETURNS TABLE (
    id_prestador integer
)
LANGUAGE sql STABLE AS $func$
SELECT DISTINCT d.id_prestador::integer AS id_prestador
FROM compras.requerimiento_detalle AS d
WHERE d.id_requerimiento = p_id AND d.baja_fecha IS NULL;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_prestadores_adjudicados_lote(p_ids integer[], p_anulado integer)
RETURNS TABLE (
    id_requerimiento integer,
    id_prestador integer,
    descripcion varchar
)
LANGUAGE sql STABLE AS $func$
SELECT DISTINCT d.id_requerimiento::integer
              , d.id_prestador::integer
              , p.descripcion::varchar
FROM compras.requerimiento_detalle AS d
     INNER JOIN compras.requerimiento AS r ON r.id_requerimiento = d.id_requerimiento
     LEFT JOIN public.prestador AS p ON p.id_prestador = d.id_prestador
WHERE d.id_requerimiento = ANY(p_ids)
  AND d.baja_fecha IS NULL
  AND r.baja_fecha IS NULL
  AND r.estado <> p_anulado
ORDER BY d.id_requerimiento::integer, d.id_prestador::integer;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_pedido_cotizacion(
    p_id integer,
    p_prestador integer,
    p_enviado varchar,
    p_cotizado varchar
)
RETURNS SETOF compras.requerimiento_pedido_cotizacion
LANGUAGE sql STABLE AS $func$
SELECT pc.*
FROM compras.requerimiento_pedido_cotizacion AS pc
     INNER JOIN compras.requerimiento_cotizacion_prestador AS rcp ON rcp.id_requerimiento = pc.id_requerimiento
                                                                 AND rcp.id_prestador = pc.id_prestador
WHERE pc.id_requerimiento = p_id
  AND pc.id_prestador = p_prestador
  AND pc.intento = rcp.intentos
  AND rcp.estado_envio IN (p_enviado, p_cotizado)
ORDER BY pc.intento DESC
LIMIT 1;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_pedido_autorizacion(p_id integer, p_prestador integer)
RETURNS TABLE (
    id_requerimiento compras.requerimiento_cotizacion_prestador.id_requerimiento%TYPE,
    id_prestador compras.requerimiento_cotizacion_prestador.id_prestador%TYPE,
    estado_envio compras.requerimiento_cotizacion_prestador.estado_envio%TYPE,
    intentos compras.requerimiento_cotizacion_prestador.intentos%TYPE,
    tiene_pedido boolean
)
LANGUAGE sql STABLE AS $func$
SELECT rcp.id_requerimiento
     , rcp.id_prestador
     , rcp.estado_envio
     , rcp.intentos
     , EXISTS (SELECT 1
               FROM compras.requerimiento_pedido_cotizacion AS pc
               WHERE pc.id_requerimiento = rcp.id_requerimiento
                 AND pc.id_prestador = rcp.id_prestador) AS tiene_pedido
FROM compras.requerimiento_cotizacion_prestador AS rcp
WHERE rcp.id_requerimiento = p_id AND rcp.id_prestador = p_prestador;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_huella_autorizacion(p_id integer)
RETURNS TABLE (
    huella text
)
LANGUAGE sql STABLE AS $func$
SELECT md5(COALESCE(string_agg(s.tipo || ':' || s.datos, chr(10) ORDER BY s.tipo, s.datos), '')) AS huella
FROM (
    SELECT 'requerimiento', row_to_json(r)::text
    FROM compras.requerimiento r
    WHERE r.id_requerimiento = p_id
    UNION ALL
    SELECT 'detalle', row_to_json(d)::text
    FROM compras.requerimiento_detalle d
    WHERE d.id_requerimiento = p_id
    UNION ALL
    SELECT 'vinculo_rp', row_to_json(rr)::text
    FROM compras.requerimiento_reclamo_prestacional rr
    WHERE rr.id_requerimiento = p_id
    UNION ALL
    SELECT 'rp', row_to_json(rp)::text
    FROM autorizaciones.reclamos_prestacionales rp
    JOIN compras.requerimiento_reclamo_prestacional rr ON rr.id_reclamo_prestacional = rp.id
    WHERE rr.id_requerimiento = p_id
    UNION ALL
    SELECT 'prestacion_rp', row_to_json(rpp)::text
    FROM autorizaciones.reclamos_prestacionales_prestaciones rpp
    JOIN compras.requerimiento_reclamo_prestacional rr ON rr.id_reclamo_prestacional = rpp.id_reclamo_prestacional
    WHERE rr.id_requerimiento = p_id
    UNION ALL
    SELECT 'estado_rp', row_to_json(rpe)::text
    FROM autorizaciones.reclamos_prestacionales_estados rpe
    JOIN compras.requerimiento_reclamo_prestacional rr ON rr.id_reclamo_prestacional = rpe.id_reclamo_prestacional
    WHERE rr.id_requerimiento = p_id
    UNION ALL
    SELECT 'notificacion_prestador', row_to_json(rcp)::text
    FROM compras.requerimiento_cotizacion_prestador rcp
    WHERE rcp.id_requerimiento = p_id
    UNION ALL
    SELECT 'pedido', row_to_json(pc)::text
    FROM compras.requerimiento_pedido_cotizacion pc
    WHERE pc.id_requerimiento = p_id
    UNION ALL
    SELECT 'documento', row_to_json(p)::text
    FROM compras.requerimiento_presupuesto p
    WHERE p.id_requerimiento = p_id
    UNION ALL
    SELECT 'comparativa', row_to_json(c)::text
    FROM compras.requerimiento_comparativa c
    WHERE c.id_requerimiento = p_id
    UNION ALL
    SELECT 'comparativa_detalle', row_to_json(cd)::text
    FROM compras.requerimiento_comparativa_detalle cd
    JOIN compras.requerimiento_comparativa c ON c.id_comparativa = cd.id_comparativa
    WHERE c.id_requerimiento = p_id
    UNION ALL
    SELECT 'cabecera_resuelta', row_to_json(cr)::text
    FROM compras.consulta_requerimiento(p_id) cr
    UNION ALL
    SELECT 'detalle_resuelto', row_to_json(dr)::text
    FROM compras.consulta_detalle_requerimiento(p_id) dr
) s(tipo, datos);
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_drogas_troqueles(p_troqueles integer[])
RETURNS TABLE (
    troquel public.medicamentos.troquel%TYPE,
    droga public.medicamentos.droga%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT m.troquel, m.droga FROM public.medicamentos m
WHERE m.troquel = ANY(p_troqueles)
  AND m.fecha <= current_date AND m.baja_fecha IS NULL
  AND m.fecha = (SELECT max(m2.fecha) FROM public.medicamentos m2
                 WHERE m2.nro_registro = m.nro_registro);
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_estado_requerimiento(p_id integer)
RETURNS TABLE (
    id compras.requerimiento.estado%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT estado AS id
FROM compras.requerimiento
WHERE id_requerimiento = p_id;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_sectores_nomenclador()
RETURNS TABLE (
    id_sector compras.sector_nomenclador.id_sector%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT DISTINCT sn.id_sector
FROM compras.sector_nomenclador AS sn
     INNER JOIN compras.sector_requerimiento AS s ON s.id_sector = sn.id_sector
WHERE s.activo = TRUE AND s.baja_fecha IS NULL
ORDER BY sn.id_sector;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_configuracion(p_clave varchar)
RETURNS TABLE (
    valor public.system_config.valor%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT valor
FROM public.system_config
WHERE id = p_clave;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_catalogo_sectores()
RETURNS TABLE (
    id_sector compras.sector_requerimiento.id_sector%TYPE,
    descripcion compras.sector_requerimiento.descripcion%TYPE,
    requiere_afiliado compras.sector_requerimiento.requiere_afiliado%TYPE,
    activo compras.sector_requerimiento.activo%TYPE,
    baja_fecha compras.sector_requerimiento.baja_fecha%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT id_sector, descripcion, requiere_afiliado, activo, baja_fecha
FROM compras.sector_requerimiento
ORDER BY descripcion;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_catalogo_tipos_prestacion()
RETURNS TABLE (
    id_tipo_prestacion compras.tipo_prestacion.id_tipo_prestacion%TYPE,
    descripcion compras.tipo_prestacion.descripcion%TYPE,
    id_sector compras.tipo_prestacion.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT t.id_tipo_prestacion, t.descripcion, t.id_sector, s.descripcion AS sector_descripcion
FROM compras.tipo_prestacion AS t
     INNER JOIN compras.sector_requerimiento AS s ON s.id_sector = t.id_sector
ORDER BY t.id_tipo_prestacion;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_asociaciones_nomenclador(p_sector integer)
RETURNS TABLE (
    id_sector compras.sector_nomenclador.id_sector%TYPE,
    id_tipo_prestacion compras.sector_nomenclador.id_tipo_prestacion%TYPE,
    id_tipo_nomenclador compras.sector_nomenclador.id_tipo_nomenclador%TYPE,
    marca_rein_liq compras.sector_nomenclador.marca_rein_liq%TYPE,
    codigo_nomenclador compras.sector_nomenclador.codigo_nomenclador%TYPE,
    tipo_nomenclador_catalogo public.tipo_nomenclador.id_tipo_nomenclador%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT sn.id_sector
     , sn.id_tipo_prestacion
     , sn.id_tipo_nomenclador
     , sn.marca_rein_liq
     , sn.codigo_nomenclador
     , tn.id_tipo_nomenclador AS tipo_nomenclador_catalogo
FROM compras.sector_nomenclador AS sn
     LEFT JOIN public.tipo_nomenclador AS tn ON tn.id_tipo_nomenclador = sn.id_tipo_nomenclador
WHERE sn.id_sector = p_sector
ORDER BY sn.id_tipo_nomenclador, sn.marca_rein_liq, sn.codigo_nomenclador;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_datos_duplicado(p_cuil varchar, p_integrante integer, p_prestacion integer)
RETURNS TABLE (
    id_requerimiento compras.requerimiento.id_requerimiento%TYPE,
    estado compras.requerimiento.estado%TYPE,
    requerimiento_baja compras.requerimiento.baja_fecha%TYPE,
    afiliado_cuil_titular compras.requerimiento.afiliado_cuil_titular%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE,
    tipo_item compras.requerimiento_detalle.tipo_item%TYPE,
    id_prestacion compras.requerimiento_detalle.id_prestacion%TYPE,
    detalle_baja compras.requerimiento_detalle.baja_fecha%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    fecha_documento compras.requerimiento_presupuesto.fecha_documento%TYPE,
    documento_baja compras.requerimiento_presupuesto.baja_fecha%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT r.id_requerimiento
     , r.estado
     , r.baja_fecha AS requerimiento_baja
     , r.afiliado_cuil_titular
     , r.afiliado_int
     , d.tipo_item
     , d.id_prestacion
     , d.baja_fecha AS detalle_baja
     , rp.tipo_documento
     , rp.fecha_documento
     , rp.baja_fecha AS documento_baja
FROM compras.requerimiento AS r
     INNER JOIN compras.requerimiento_detalle AS d ON d.id_requerimiento = r.id_requerimiento
     INNER JOIN compras.requerimiento_presupuesto AS rp ON rp.id_requerimiento = r.id_requerimiento
WHERE r.afiliado_cuil_titular = p_cuil
  AND r.afiliado_int = p_integrante
  AND d.id_prestacion = p_prestacion
ORDER BY r.id_requerimiento, d.id_detalle, rp.id_requerimiento_presupuesto;
$func$;

COMMIT;
