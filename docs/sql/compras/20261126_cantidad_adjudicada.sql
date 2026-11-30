-- Aplicar antes del Java que guarda las cantidades del ganador. PostgreSQL 9.6.
BEGIN;

-- NULL identifica un detalle que todavia conserva su cantidad solicitada.
ALTER TABLE compras.requerimiento_detalle
    ADD COLUMN IF NOT EXISTS cantidad_solicitada integer,
    ADD COLUMN IF NOT EXISTS baja_por_adjudicacion boolean;

ALTER TABLE compras.requerimiento_detalle
    DROP CONSTRAINT IF EXISTS ck_compras_detalle_cantidad,
    ADD CONSTRAINT ck_compras_detalle_cantidad CHECK (
        cantidad IS NOT NULL AND (cantidad_solicitada IS NULL OR cantidad_solicitada > 0)
        AND (cantidad > 0 OR (
            cantidad = 0 AND cantidad_solicitada IS NOT NULL
            AND id_prestador IS NOT NULL AND id_prestador > 0
            AND precio_unitario_estimado IS NOT NULL AND precio_unitario_estimado = 0
            AND precio_total_estimado IS NOT NULL AND precio_total_estimado = 0
        ))
        AND (baja_por_adjudicacion IS NOT TRUE OR (
            baja_fecha IS NOT NULL AND baja_usr IS NOT NULL AND cantidad = 0
        ))
    );

CREATE OR REPLACE FUNCTION compras.listar_detalles_omitidos_por_adjudicacion(
    p_requerimiento integer, p_prestador integer)
RETURNS TABLE (id_detalle integer, id_prestacion integer) LANGUAGE sql STABLE AS $func$
    SELECT d.id_detalle, d.id_prestacion
      FROM compras.requerimiento_detalle d
     WHERE d.id_requerimiento = p_requerimiento AND d.id_prestador = p_prestador
       AND d.baja_por_adjudicacion IS TRUE AND d.baja_fecha IS NOT NULL;
$func$;

-- Solo para comparar presupuestos. Las bajas manuales quedan fuera aun si tienen una oferta.
CREATE OR REPLACE FUNCTION compras.listar_omitidos_ofertados_comparativa(
    p_requerimiento integer, p_ganador integer)
RETURNS TABLE (id_detalle integer, id_prestacion integer, codigo text, descripcion text)
LANGUAGE sql STABLE AS $func$
    SELECT d.id_detalle, d.id_prestacion, n.codigo::text, n.descripcion::text
      FROM compras.requerimiento_detalle d
      JOIN autorizaciones.nomenclador n ON n.id_prestacion = d.id_prestacion
     WHERE d.id_requerimiento = p_requerimiento AND d.id_prestador = p_ganador
       AND d.cantidad = 0 AND (d.baja_fecha IS NULL OR d.baja_por_adjudicacion IS TRUE)
       AND EXISTS (
           SELECT 1 FROM compras.listar_comparativas(p_requerimiento, 0, false) c
           JOIN compras.requerimiento_comparativa_detalle cd ON cd.id_comparativa = c.id_comparativa
           WHERE cd.id_prestacion = d.id_prestacion AND cd.cantidad > 0 AND cd.importe_unitario >= 0
             AND (btrim(n.codigo) <> '9999009' OR cd.importe_unitario > 0))
     ORDER BY d.id_detalle;
$func$;

-- La recuperacion manual de una comparativa no debe borrar la oferta de un
-- renglon que volvera con la reapertura, aunque se trate de otro prestador.
CREATE OR REPLACE FUNCTION compras.listar_detalles_comparativa_reparables(
    p_comparativa integer, p_requerimiento integer)
RETURNS TABLE (id_detalle integer, id_prestacion integer, cantidad integer, importe_unitario numeric,
               codigo text, descripcion text, baja_real boolean) LANGUAGE sql STABLE AS $func$
    SELECT cd.*
      FROM compras.listar_detalles_comparativa(p_comparativa, p_requerimiento) cd
     WHERE NOT EXISTS (SELECT 1 FROM compras.requerimiento_detalle d
                        WHERE d.id_requerimiento = p_requerimiento AND d.id_prestacion = cd.id_prestacion
                          AND d.baja_por_adjudicacion IS TRUE AND d.baja_fecha IS NOT NULL)
     ORDER BY cd.id_prestacion;
$func$;

CREATE OR REPLACE FUNCTION compras.tiene_cantidades_adjudicadas(p_requerimiento integer)
RETURNS boolean LANGUAGE sql STABLE AS $func$
    SELECT EXISTS (
        SELECT 1 FROM compras.requerimiento_detalle
        WHERE id_requerimiento = p_requerimiento AND baja_fecha IS NULL
          AND cantidad_solicitada IS NOT NULL
    );
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_detalle_adjudicado(
    p_cantidad integer, p_unitario numeric, p_total numeric, p_prestador integer,
    p_usuario varchar, p_requerimiento integer, p_detalle integer)
RETURNS integer LANGUAGE plpgsql AS $func$
DECLARE
    filas integer;
BEGIN
    IF p_cantidad IS NULL OR p_cantidad < 0 OR p_unitario IS NULL OR p_unitario < 0
       OR p_unitario <> round(p_unitario, 2) OR (p_cantidad = 0 AND p_unitario <> 0)
       OR p_total IS DISTINCT FROM round(p_cantidad * p_unitario, 2)
       OR p_prestador IS NULL OR p_prestador <= 0 THEN
        RAISE EXCEPTION 'Los datos del detalle adjudicado estan incompletos o son inconsistentes.';
    END IF;

    UPDATE compras.requerimiento_detalle
       SET cantidad_solicitada = coalesce(cantidad_solicitada, cantidad),
           cantidad = p_cantidad, precio_unitario_estimado = p_unitario,
           precio_total_estimado = p_total, id_prestador = p_prestador,
           baja_por_adjudicacion = CASE WHEN p_cantidad = 0 THEN true END,
           baja_fecha = CASE WHEN p_cantidad = 0 THEN now() END,
           baja_usr = CASE WHEN p_cantidad = 0 THEN p_usuario END,
           modi_fecha = now(), modi_usr = p_usuario
     WHERE id_requerimiento = p_requerimiento AND id_detalle = p_detalle
       AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

-- RP y OC reabren quitando el ganador de los detalles. Una edicion que ademas
-- cambia expresamente la cantidad conserva el nuevo valor.
CREATE OR REPLACE FUNCTION compras.restaurar_cantidad_solicitada()
RETURNS trigger LANGUAGE plpgsql AS $func$
BEGIN
    IF NEW.cantidad IS NOT DISTINCT FROM OLD.cantidad THEN
        NEW.cantidad := OLD.cantidad_solicitada;
    END IF;
    NEW.cantidad_solicitada := NULL;
    NEW.precio_total_estimado := round(NEW.cantidad * NEW.precio_unitario_estimado, 2);
    RETURN NEW;
END;
$func$;

DROP TRIGGER IF EXISTS tr_compras_detalle_restaurar_cantidad ON compras.requerimiento_detalle;
CREATE TRIGGER tr_compras_detalle_restaurar_cantidad
BEFORE UPDATE OF id_prestador ON compras.requerimiento_detalle
FOR EACH ROW WHEN (OLD.cantidad_solicitada IS NOT NULL AND NEW.id_prestador IS NULL)
EXECUTE PROCEDURE compras.restaurar_cantidad_solicitada();

-- Al volver a cotizar, recuperar la cantidad solicitada de cada renglon del cierre.
-- Una baja manual sigue archivada aunque el renglon antes tuviera adjudicacion.
CREATE OR REPLACE FUNCTION compras.reactivar_omitidos_al_reabrir()
RETURNS trigger LANGUAGE plpgsql AS $func$
BEGIN
    IF EXISTS (SELECT 1 FROM compras.listar_estados_requerimiento()
                WHERE id = OLD.estado AND descripcion IN ('COTIZADO', 'RECLAMO (RP)', 'PARA AUTORIZAR', 'AUTORIZADO', 'ORDEN DE COMPRA'))
       AND EXISTS (SELECT 1 FROM compras.listar_estados_requerimiento()
                    WHERE id = NEW.estado AND descripcion IN ('A COTIZAR','ENVIADO A COTIZAR')) THEN
        UPDATE compras.requerimiento_detalle
           SET baja_por_adjudicacion = NULL, baja_fecha = NULL, baja_usr = NULL,
               id_prestador = NULL, precio_unitario_estimado = NULL, precio_total_estimado = NULL,
               modi_fecha = now(), modi_usr = NEW.modi_usr
         WHERE id_requerimiento = NEW.id_requerimiento AND cantidad_solicitada IS NOT NULL
           AND (baja_fecha IS NULL OR baja_por_adjudicacion IS TRUE);
    END IF;
    RETURN NEW;
END;
$func$;

DROP TRIGGER IF EXISTS tr_compras_reactivar_omitidos ON compras.requerimiento;
CREATE TRIGGER tr_compras_reactivar_omitidos
AFTER UPDATE OF estado ON compras.requerimiento
FOR EACH ROW WHEN (OLD.estado IS DISTINCT FROM NEW.estado AND NEW.baja_fecha IS NULL)
EXECUTE PROCEDURE compras.reactivar_omitidos_al_reabrir();

-- La version anterior conservaba filas adjudicadas a cero en el detalle activo.
-- Solo se actualizan cierres aun en COTIZADO con otra prestacion vigente del ganador.
-- Se preservan los datos de modificacion del cierre y se audita la baja de hoy.
UPDATE compras.requerimiento_detalle d
   SET baja_por_adjudicacion = true, baja_fecha = now(), baja_usr = current_user
  FROM compras.requerimiento r
 WHERE r.id_requerimiento = d.id_requerimiento AND r.baja_fecha IS NULL
   AND r.estado IN (SELECT id FROM compras.listar_estados_requerimiento() WHERE descripcion = 'COTIZADO')
   AND d.baja_fecha IS NULL AND d.cantidad_solicitada > 0 AND d.cantidad = 0
   AND d.precio_unitario_estimado = 0 AND d.precio_total_estimado = 0 AND d.id_prestador > 0
   AND EXISTS (SELECT 1 FROM compras.requerimiento_detalle positivo
                WHERE positivo.id_requerimiento = d.id_requerimiento AND positivo.id_prestador = d.id_prestador
                  AND positivo.baja_fecha IS NULL AND positivo.cantidad > 0 AND positivo.cantidad_solicitada > 0);

COMMIT;
