-- Filtro por ID RP y orden opcional de Para Autorizar. PostgreSQL 9.6.5.
-- Requiere las funciones de busqueda del 20/11. Conserva la firma previa de 15 parametros.
BEGIN;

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
    p_offset bigint,
    p_id_rp integer,
    p_orden_rp boolean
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
SELECT rb.*, count(*) OVER () AS total_registros
FROM (
    SELECT * FROM compras.consulta_requerimientos(
        p_estado, p_sector, p_cuil, p_integrante, p_tercerizadora, p_recupero,
        p_surge, p_texto, p_desde, p_hasta, p_requerimiento, p_anulado
    )
    UNION ALL
    SELECT * FROM compras.consulta_requerimientos(
        p_estado_rp, p_sector, p_cuil, p_integrante, p_tercerizadora, p_recupero,
        p_surge, p_texto, p_desde, p_hasta, p_requerimiento, p_anulado
    ) WHERE p_estado_rp IS NOT NULL
) rb
LEFT JOIN compras.requerimiento_reclamo_prestacional v
       ON v.id_requerimiento = rb.id AND v.estado = 'VINCULADO' AND v.id_reclamo_prestacional > 0
WHERE p_id_rp IS NULL OR v.id_reclamo_prestacional = p_id_rp
ORDER BY CASE WHEN p_orden_rp THEN v.id_reclamo_prestacional END DESC NULLS LAST, rb.id DESC
LIMIT p_limite OFFSET p_offset;
$func$;

COMMIT;
