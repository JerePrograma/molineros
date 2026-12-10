BEGIN;

-- Respaldo de las altas, reposiciones y sustituciones comerciales de renglones.
CREATE TABLE IF NOT EXISTS compras.requerimiento_detalle_sustitucion (
    id_requerimiento integer NOT NULL REFERENCES compras.requerimiento(id_requerimiento),
    id_detalle_anterior integer UNIQUE REFERENCES compras.requerimiento_detalle(id_detalle),
    id_detalle_nuevo integer PRIMARY KEY REFERENCES compras.requerimiento_detalle(id_detalle),
    motivo text NOT NULL CHECK (btrim(motivo) <> ''),
    usuario varchar(100) NOT NULL CHECK (btrim(usuario) <> ''),
    fecha timestamp without time zone NOT NULL DEFAULT clock_timestamp(),
    CHECK (id_detalle_anterior IS NULL OR id_detalle_anterior <> id_detalle_nuevo)
);

ALTER TABLE compras.requerimiento_detalle_sustitucion ADD COLUMN IF NOT EXISTS operacion varchar(12)
    CHECK (operacion IN ('ALTA', 'REPOSICION', 'SUSTITUCION'));

-- Denominaciones al momento de confirmar el cambio. Los registros anteriores conservan sus IDs.
ALTER TABLE compras.requerimiento_detalle_sustitucion
    ADD COLUMN IF NOT EXISTS descripcion_anterior text,
    ADD COLUMN IF NOT EXISTS descripcion_nueva text,
    ADD COLUMN IF NOT EXISTS invitaciones_previas text;

CREATE INDEX IF NOT EXISTS requerimiento_detalle_sustitucion_requerimiento_idx
    ON compras.requerimiento_detalle_sustitucion (id_requerimiento);

CREATE OR REPLACE FUNCTION compras.registrar_sustitucion_detalle(
    p_requerimiento integer, p_anterior integer, p_nuevo integer, p_motivo text, p_usuario varchar, p_operacion varchar)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    v_descripcion_anterior text;
    v_descripcion_nueva text;
    v_fecha timestamp without time zone;
    v_invitaciones_previas text;
BEGIN
    IF p_requerimiento IS NULL OR p_requerimiento <= 0 OR p_anterior IS NULL OR p_anterior < 0
            OR p_operacion IS NULL OR p_operacion NOT IN ('ALTA', 'REPOSICION', 'SUSTITUCION')
            OR (p_anterior = 0) <> (p_operacion = 'ALTA')
            OR p_nuevo IS NULL OR p_nuevo <= 0 OR p_nuevo = p_anterior
            OR nullif(btrim(p_motivo), '') IS NULL OR length(p_motivo) > 500
            OR nullif(btrim(p_usuario), '') IS NULL THEN
        RAISE EXCEPTION 'El reemplazo no identifica los renglones, el motivo o el usuario.';
    END IF;
    PERFORM 1 FROM compras.requerimiento WHERE id_requerimiento = p_requerimiento
            AND baja_fecha IS NULL FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'El requerimiento ya no esta vigente.'; END IF;
    IF p_anterior > 0 THEN
        SELECT CASE WHEN tipo_item = 'MEDICAMENTO' THEN
               nullif(concat_ws(' ', nullif(btrim(nombre_medicamento), ''), '(troquel ' || troquel || ')'), '')
               ELSE coalesce(nullif(btrim(descripcion_nomenclador), ''), nullif(btrim(codigo_nomenclador), '')) END
          INTO v_descripcion_anterior FROM compras.requerimiento_detalle WHERE id_detalle = p_anterior
                AND id_requerimiento = p_requerimiento AND baja_fecha IS NOT NULL FOR UPDATE;
        IF NOT FOUND THEN RAISE EXCEPTION 'El renglon anterior no figura retirado en el requerimiento.'; END IF;
    END IF;
    SELECT CASE WHEN tipo_item = 'MEDICAMENTO' THEN
           nullif(concat_ws(' ', nullif(btrim(nombre_medicamento), ''), '(troquel ' || troquel || ')'), '')
           ELSE coalesce(nullif(btrim(descripcion_nomenclador), ''), nullif(btrim(codigo_nomenclador), '')) END
      INTO v_descripcion_nueva FROM compras.requerimiento_detalle WHERE id_detalle = p_nuevo
            AND id_requerimiento = p_requerimiento AND baja_fecha IS NULL
            AND id_prestador IS NULL AND precio_unitario_estimado IS NULL AND precio_total_estimado IS NULL FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'El renglon nuevo ya no esta disponible sin adjudicacion.'; END IF;
    v_fecha := clock_timestamp();
    SELECT coalesce(string_agg(concat_ws(' ', '#' || c.id_prestador, nullif(btrim(p.descripcion), ''),
                   '(' || to_char(c.fecha_envio, 'DD/MM/YYYY HH24:MI:SS') || ')'),
                   '; ' ORDER BY c.fecha_envio, c.id_prestador), '')
      INTO v_invitaciones_previas
      FROM compras.requerimiento_cotizacion_prestador c
      LEFT JOIN public.prestador p ON p.id_prestador = c.id_prestador
     WHERE c.id_requerimiento = p_requerimiento AND c.fecha_incorporacion_manual IS NULL
       AND c.fecha_envio <= v_fecha;
    INSERT INTO compras.requerimiento_detalle_sustitucion
            (id_requerimiento, id_detalle_anterior, id_detalle_nuevo, motivo, usuario, operacion,
             descripcion_anterior, descripcion_nueva, invitaciones_previas, fecha)
    VALUES (p_requerimiento, nullif(p_anterior, 0), p_nuevo, btrim(p_motivo), btrim(p_usuario), p_operacion,
            v_descripcion_anterior, v_descripcion_nueva, v_invitaciones_previas, v_fecha);
    RETURN p_nuevo;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.respaldo_sustituciones_detalle(p_requerimiento integer, p_prestador integer)
RETURNS TABLE (id_detalle integer, pdf_nuevo boolean) LANGUAGE sql STABLE AS $func$
    SELECT s.id_detalle_nuevo, EXISTS (
        SELECT 1 FROM compras.requerimiento_presupuesto p
        WHERE p.id_requerimiento = s.id_requerimiento AND p.id_prestador = p_prestador
          AND p.tipo_documento = 1 AND p.baja_fecha IS NULL AND p.dl_file_entry_id > 0 AND p.alta_fecha > s.fecha
    ) AND EXISTS (
        SELECT 1
        FROM compras.requerimiento_comparativa c
        JOIN compras.requerimiento_comparativa_detalle fila ON fila.id_comparativa = c.id_comparativa
        WHERE c.id_requerimiento = s.id_requerimiento AND c.id_prestador = p_prestador
          AND fila.id_prestacion = d.id_prestacion AND fila.cantidad > 0 AND fila.importe_unitario >= 0
          AND coalesce(fila.modi_fecha, fila.alta_fecha) > s.fecha
    )
    FROM compras.requerimiento_detalle_sustitucion s
    JOIN compras.requerimiento_detalle d ON d.id_detalle = s.id_detalle_nuevo
    -- El cierre consulta los ID vigentes. Un cambio posterior puede recuperar un omitido por el ganador anterior.
    WHERE s.id_requerimiento = p_requerimiento;
$func$;

CREATE OR REPLACE FUNCTION compras.consultar_historial_renglones(p_requerimiento integer)
RETURNS TABLE (fecha text, usuario varchar, operacion varchar, motivo text, anterior text, nuevo text, invitaciones_previas text)
LANGUAGE sql STABLE AS $func$
    SELECT to_char(s.fecha, 'DD/MM/YYYY HH24:MI:SS'), s.usuario, s.operacion, s.motivo,
           CASE WHEN s.id_detalle_anterior IS NOT NULL THEN
               concat_ws(' ', '#' || s.id_detalle_anterior, s.descripcion_anterior) END,
           concat_ws(' ', '#' || s.id_detalle_nuevo, s.descripcion_nueva), s.invitaciones_previas
      FROM compras.requerimiento_detalle_sustitucion s
     WHERE s.id_requerimiento = p_requerimiento
     ORDER BY s.fecha DESC, s.id_detalle_nuevo DESC;
$func$;

CREATE OR REPLACE FUNCTION compras.es_precio_anterior_renglon(p_detalle_comparativa integer)
RETURNS boolean LANGUAGE sql STABLE AS $func$
    SELECT EXISTS (
        SELECT 1 FROM compras.requerimiento_comparativa_detalle f
        JOIN compras.requerimiento_comparativa c ON c.id_comparativa = f.id_comparativa
        JOIN compras.requerimiento_detalle_sustitucion s ON s.id_requerimiento = c.id_requerimiento
        JOIN compras.requerimiento_detalle d ON d.id_detalle = s.id_detalle_nuevo
        WHERE f.id_detalle = p_detalle_comparativa AND d.id_prestacion = f.id_prestacion
          AND coalesce(f.modi_fecha, f.alta_fecha, '-infinity'::timestamp) <= s.fecha
    );
$func$;

COMMIT;
