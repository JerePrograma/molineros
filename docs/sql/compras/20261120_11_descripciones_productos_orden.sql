-- PostgreSQL 9.6. Aplicar despues de las funciones de OC y de la baja logica.
BEGIN;
SET LOCAL lock_timeout = '5s';

-- El nombre y el troquel originales del medicamento historico identifican el producto.
-- NULL conserva la presentacion habitual (nombre y presentacion del catalogo).
ALTER TABLE compras.requerimiento_detalle ADD COLUMN IF NOT EXISTS descripcion_orden varchar(500);

CREATE OR REPLACE FUNCTION compras.orden_descripciones_prestaciones(
    p_requerimiento integer, p_orden integer DEFAULT NULL
)
RETURNS TABLE (id_detalle integer, descripcion varchar)
LANGUAGE sql STABLE AS $func$
    SELECT d.id_detalle, (CASE d.tipo_item
        WHEN 'NOMENCLADOR' THEN COALESCE(NULLIF(btrim(d.descripcion_nomenclador), ''), n.descripcion)
        WHEN 'MEDICAMENTO' THEN COALESCE(d.descripcion_orden,
            concat_ws(' ', NULLIF(btrim(m.nombre), ''), NULLIF(btrim(m.presentacion), '')))
        WHEN 'OBSERVACION' THEN d.observaciones
    END)::varchar
    FROM compras.requerimiento_detalle d
    LEFT JOIN autorizaciones.nomenclador n ON n.id_prestacion = d.id_prestacion
    LEFT JOIN public.medicamentos m ON m.id_medicamento = d.id_medicamento
    WHERE d.id_requerimiento = p_requerimiento AND d.baja_fecha IS NULL
      AND ((d.tipo_item = 'NOMENCLADOR' AND n.id_prestacion IS NOT NULL)
        OR (d.tipo_item = 'MEDICAMENTO' AND m.id_medicamento IS NOT NULL)
        OR d.tipo_item = 'OBSERVACION')
      AND (p_orden IS NULL OR EXISTS (
          SELECT 1 FROM compras.orden_compra o
          JOIN compras.orden_compra_detalle od ON od.id_orden_compra = o.id_orden_compra
          WHERE o.id_orden_compra = p_orden AND o.id_requerimiento = p_requerimiento
            AND o.baja_fecha IS NULL AND od.id_requerimiento_detalle = d.id_detalle));
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_descripcion_prestacion_orden(
    p_orden integer, p_detalle integer, p_descripcion varchar, p_usuario varchar
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_detalle d
       SET descripcion_nomenclador = CASE WHEN d.tipo_item = 'NOMENCLADOR'
               THEN btrim(p_descripcion) ELSE d.descripcion_nomenclador END,
           descripcion_orden = CASE WHEN d.tipo_item = 'MEDICAMENTO'
               THEN btrim(p_descripcion) ELSE d.descripcion_orden END,
           observaciones = CASE WHEN d.tipo_item = 'OBSERVACION'
               THEN btrim(p_descripcion) ELSE d.observaciones END,
           modi_fecha = now(), modi_usr = p_usuario
     WHERE d.id_detalle = p_detalle AND d.baja_fecha IS NULL
       AND length(btrim(p_descripcion)) BETWEEN 1 AND 500
       AND NULLIF(btrim(p_usuario), '') IS NOT NULL
       AND EXISTS (SELECT 1 FROM compras.orden_descripciones_prestaciones(d.id_requerimiento, p_orden) e
                   WHERE p_orden IS NOT NULL AND e.id_detalle = p_detalle);
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

-- Algunas instalaciones conservan el trigger general de detalle. Habilita exclusivamente
-- la descripcion de un renglon de una OC que el mismo operador acaba de emitir/versionar.
DO $adaptar$
DECLARE
    oid_func oid := to_regprocedure('compras.validar_requerimiento_detalle_fila()');
    definicion text;
    guarda text := $guarda$
    IF TG_OP = 'UPDATE' AND OLD.baja_fecha IS NULL AND NEW.modi_fecha = now()
       AND NULLIF(btrim(NEW.modi_usr), '') IS NOT NULL
       AND OLD.tipo_item IN ('NOMENCLADOR', 'MEDICAMENTO', 'OBSERVACION') THEN
      DECLARE
        campo text := CASE OLD.tipo_item WHEN 'MEDICAMENTO' THEN 'descripcion_orden'
                        WHEN 'OBSERVACION' THEN 'observaciones' ELSE 'descripcion_nomenclador' END;
        anterior jsonb := to_jsonb(OLD);
        nueva jsonb := to_jsonb(NEW);
      BEGIN
        IF length(btrim(nueva ->> campo)) BETWEEN 1 AND 500
         AND (nueva ->> campo) IS DISTINCT FROM (anterior ->> campo)
         AND (nueva - 'modi_fecha' - 'modi_usr' - campo) = (anterior - 'modi_fecha' - 'modi_usr' - campo)
         AND EXISTS (
          SELECT 1 FROM compras.orden_compra o
          JOIN compras.orden_compra_detalle od ON od.id_orden_compra = o.id_orden_compra
          JOIN compras.requerimiento r ON r.id_requerimiento = o.id_requerimiento
          WHERE o.id_requerimiento = OLD.id_requerimiento AND od.id_requerimiento_detalle = OLD.id_detalle
            AND o.baja_fecha IS NULL AND r.baja_fecha IS NULL AND o.xmin::text::bigint = txid_current() % 4294967296
            AND COALESCE(o.modi_usr, o.alta_usr) = NEW.modi_usr) THEN
            RETURN NEW;
        END IF;
      END;
    END IF;
$guarda$;
BEGIN
    IF oid_func IS NULL OR NOT EXISTS (
        SELECT 1 FROM pg_trigger WHERE tgrelid = 'compras.requerimiento_detalle'::regclass
          AND tgfoid = oid_func AND NOT tgisinternal) THEN RETURN; END IF;
    definicion := pg_get_functiondef(oid_func);
    IF strpos(definicion, guarda) > 0 THEN RETURN; END IF;
    IF definicion !~ E'\nBEGIN[[:blank:]]*\r?\n' THEN
        RAISE EXCEPTION 'Revisar el validador de detalle instalado antes de aplicar la edicion de OC.';
    END IF;
    EXECUTE regexp_replace(definicion, E'\nBEGIN[[:blank:]]*\r?\n', E'\nBEGIN\n' || guarda);
END;
$adaptar$;

COMMIT;