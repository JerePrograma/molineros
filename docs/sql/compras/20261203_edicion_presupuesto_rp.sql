-- Edición del presupuesto y sus renglones desde la comparativa de un RP vinculado.
BEGIN;

CREATE OR REPLACE FUNCTION compras.expediente_edicion_presupuesto_rp(p_req integer, p_rp integer)
RETURNS boolean LANGUAGE sql STABLE AS $expediente$
SELECT EXISTS (
    SELECT 1
      FROM compras.requerimiento r
      JOIN compras.requerimiento_reclamo_prestacional v USING (id_requerimiento)
      JOIN autorizaciones.reclamos_prestacionales rp ON rp.id=v.id_reclamo_prestacional
     WHERE r.id_requerimiento=p_req AND r.baja_fecha IS NULL
       AND r.estado=(SELECT e.id FROM compras.listar_estados_requerimiento() e WHERE e.descripcion='RECLAMO (RP)')
       AND v.baja_fecha IS NULL AND v.estado='VINCULADO' AND rp.id=p_rp AND rp.baja_fecha IS NULL
       AND NOT EXISTS (SELECT 1 FROM compras.orden_compra WHERE id_requerimiento=p_req AND baja_fecha IS NULL)
       AND NOT EXISTS (SELECT 1 FROM compras.requerimiento_autorizacion_notificacion WHERE id_requerimiento=p_req)
       AND NOT EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional_historial h
                        WHERE h.id_requerimiento=p_req AND h.id_reclamo_prestacional=p_rp
                          AND h.adjudicacion_anterior ? 'notificacion_autorizacion')
       AND NOT EXISTS (SELECT 1 FROM compras.orden_compra_reapertura a JOIN compras.orden_compra o
                               ON o.id_orden_compra=a.id_orden_compra
                       WHERE o.id_requerimiento=p_req AND a.id_reclamo_prestacional=p_rp
                         AND a.notificacion_autorizacion IS NOT NULL AND a.notificacion_autorizacion <> 'null'::jsonb)
);
$expediente$;

-- Preserva el ID del presupuesto y el archivo anterior de Document Library.
CREATE OR REPLACE FUNCTION compras.reemplazar_pdf_presupuesto_rp(
    p_req integer, p_rp integer, p_presupuesto integer, p_proveedor integer, p_dl_anterior bigint,
    p_uuid_anterior varchar, p_folder bigint, p_dl bigint, p_uuid varchar, p_original varchar,
    p_persistido varchar, p_titulo varchar, p_usuario varchar)
RETURNS integer LANGUAGE plpgsql AS $presupuesto$
DECLARE
    actualizado integer;
BEGIN
    PERFORM 1 FROM compras.requerimiento WHERE id_requerimiento = p_req FOR UPDATE;
    IF NOT compras.expediente_edicion_presupuesto_rp(p_req,p_rp) THEN
        RETURN 0;
    END IF;
    IF coalesce(p_folder,0) <= 0 OR coalesce(p_dl,0) <= 0 OR p_dl = p_dl_anterior OR nullif(btrim(p_uuid),'') IS NULL
       OR nullif(btrim(p_original),'') IS NULL OR nullif(btrim(p_persistido),'') IS NULL
       OR nullif(btrim(p_titulo),'') IS NULL OR nullif(btrim(p_usuario),'') IS NULL THEN
        RETURN 0;
    END IF;
    UPDATE compras.requerimiento_presupuesto
       SET dl_folder_id = p_folder, dl_file_entry_id = p_dl, dl_file_uuid = p_uuid,
           nombre_original = p_original, nombre_persistido = p_persistido, titulo = p_titulo
     WHERE id_requerimiento = p_req AND id_requerimiento_presupuesto = p_presupuesto
       AND tipo_documento = 1 AND id_prestador = p_proveedor AND baja_fecha IS NULL
       AND dl_file_entry_id = p_dl_anterior AND dl_file_uuid = p_uuid_anterior
    RETURNING id_requerimiento_presupuesto INTO actualizado;
    IF actualizado IS NOT NULL THEN
        PERFORM compras.auditar_edicion_requerimiento(p_usuario,p_req);
    END IF;
    RETURN coalesce(actualizado,0);
END;
$presupuesto$;

COMMIT;
