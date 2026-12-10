-- Reabrir una cotizacion de prestadores antes de reservar su primer RP.
-- Requiere el circuito de baja de RP/OC y la restauracion de cantidades de noviembre.
BEGIN;
SET LOCAL lock_timeout = '5s';

CREATE TABLE IF NOT EXISTS compras.requerimiento_reapertura_cotizacion (
    id_requerimiento integer NOT NULL REFERENCES compras.requerimiento(id_requerimiento),
    transaccion_id bigint NOT NULL,
    fecha timestamp without time zone NOT NULL DEFAULT LOCALTIMESTAMP,
    usuario varchar(100) NOT NULL,
    motivo varchar(500) NOT NULL,
    estado_origen integer NOT NULL,
    estado_destino integer NOT NULL,
    adjudicacion_anterior jsonb NOT NULL,
    PRIMARY KEY (id_requerimiento, transaccion_id)
);

-- El validador original protege la cabecera cerrada. Reconocer solo esta
-- operacion auditada y los cambios de estado, fecha y usuario de la misma fila.
DO $validador$
DECLARE
    funcion regprocedure := to_regprocedure('compras.validar_requerimiento_fila()');
    cuerpo text;
    marca text := '-- Anulacion acotada: preserva cabecera y comprueba el RP bajo bloqueo.';
    guarda text := $caso$
    IF TG_OP = 'UPDATE' AND OLD.baja_fecha IS NULL AND NEW.estado IS DISTINCT FROM OLD.estado
       AND EXISTS (SELECT 1 FROM compras.requerimiento_reapertura_cotizacion h
                    WHERE h.id_requerimiento = OLD.id_requerimiento AND h.transaccion_id = txid_current()
                      AND h.usuario = NEW.modi_usr AND h.estado_origen = OLD.estado
                      AND h.estado_destino = NEW.estado) THEN
        v_fila_transicion := NEW;
        v_fila_transicion.estado := OLD.estado;
        v_fila_transicion.modi_fecha := OLD.modi_fecha;
        v_fila_transicion.modi_usr := OLD.modi_usr;
        IF v_fila_transicion IS DISTINCT FROM OLD THEN
            RAISE EXCEPTION 'La reapertura de cotizacion debe conservar la cabecera.';
        END IF;
        RETURN NEW;
    END IF;
    $caso$;
BEGIN
    IF funcion IS NULL THEN RETURN; END IF;
    cuerpo := pg_get_functiondef(funcion);
    IF strpos(cuerpo, guarda) > 0 THEN RETURN; END IF;
    IF strpos(cuerpo, 'v_fila_transicion compras.requerimiento%ROWTYPE;') = 0
       OR length(cuerpo) - length(replace(cuerpo, marca, '')) <> length(marca) THEN
        RAISE EXCEPTION 'Variante desconocida de validar_requerimiento_fila.';
    END IF;
    EXECUTE replace(cuerpo, marca, guarda || marca);
END;
$validador$;

CREATE OR REPLACE FUNCTION compras.reabrir_cotizacion_sin_rp(
    p_req integer, p_revision timestamp without time zone, p_usuario varchar, p_motivo varchar
) RETURNS integer LANGUAGE plpgsql AS $reabrir$
DECLARE
    cabecera compras.requerimiento%ROWTYPE;
    cotizado integer;
    a_cotizar integer;
    anterior jsonb;
BEGIN
    IF p_req IS NULL OR p_req <= 0 OR p_revision IS NULL
       OR nullif(btrim(p_usuario), '') IS NULL OR length(btrim(p_usuario)) > 100
       OR nullif(btrim(p_motivo), '') IS NULL OR length(btrim(p_motivo)) > 500 THEN
        RETURN 0;
    END IF;
    PERFORM compras.bloquear_requerimiento_reclamo_prestacional(p_req);
    SELECT * INTO cabecera FROM compras.requerimiento WHERE id_requerimiento = p_req FOR UPDATE;
    SELECT id INTO STRICT cotizado FROM compras.listar_estados_requerimiento() WHERE descripcion = 'COTIZADO';
    SELECT id INTO STRICT a_cotizar FROM compras.listar_estados_requerimiento()
     WHERE descripcion IN ('A COTIZAR','ENVIADO A COTIZAR');

    IF cabecera.id_requerimiento IS NULL OR cabecera.baja_fecha IS NOT NULL
       OR cabecera.estado IS DISTINCT FROM cotizado
       OR coalesce(cabecera.modi_fecha, cabecera.alta_fecha) IS DISTINCT FROM p_revision THEN
        RETURN 0;
    END IF;
    IF EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento = p_req)
       OR EXISTS (SELECT 1 FROM compras.orden_compra WHERE id_requerimiento = p_req AND baja_fecha IS NULL)
       OR EXISTS (SELECT 1 FROM compras.requerimiento_autorizacion_notificacion WHERE id_requerimiento = p_req)
       OR EXISTS (SELECT 1 FROM compras.requerimiento_presupuesto WHERE id_requerimiento = p_req
                   AND tipo_documento = 3 AND baja_fecha IS NULL) THEN
        RETURN -1;
    END IF;

    PERFORM id_detalle FROM compras.requerimiento_detalle
     WHERE id_requerimiento = p_req AND (baja_fecha IS NULL OR baja_por_adjudicacion IS TRUE)
     ORDER BY id_detalle FOR UPDATE;
    SELECT jsonb_agg(jsonb_build_object('id_detalle',id_detalle,'id_prestador',id_prestador,
                      'cantidad',cantidad,'cantidad_solicitada',cantidad_solicitada,
                      'precio_unitario_estimado',precio_unitario_estimado,'precio_total_estimado',precio_total_estimado,
                      'baja_por_adjudicacion',baja_por_adjudicacion) ORDER BY id_detalle)
      INTO anterior FROM compras.requerimiento_detalle
     WHERE id_requerimiento = p_req AND (baja_fecha IS NULL OR baja_por_adjudicacion IS TRUE);
    IF anterior IS NULL THEN RETURN -2; END IF;

    INSERT INTO compras.requerimiento_reapertura_cotizacion
        (id_requerimiento,transaccion_id,usuario,motivo,estado_origen,estado_destino,adjudicacion_anterior)
        VALUES (p_req,txid_current(),btrim(p_usuario),btrim(p_motivo),cotizado,a_cotizar,anterior);
    UPDATE compras.requerimiento SET estado = a_cotizar, modi_fecha = LOCALTIMESTAMP, modi_usr = btrim(p_usuario)
     WHERE id_requerimiento = p_req AND estado = cotizado AND baja_fecha IS NULL;
    IF NOT FOUND THEN RAISE EXCEPTION 'No se pudo reabrir la cotizacion.'; END IF;

    -- El trigger del cambio de estado restaura cantidades y omitidos. Para cierres
    -- anteriores al trigger solo se conserva la cantidad efectivamente registrada.
    UPDATE compras.requerimiento_detalle
       SET id_prestador = NULL, precio_unitario_estimado = NULL, precio_total_estimado = NULL,
           modi_fecha = LOCALTIMESTAMP, modi_usr = btrim(p_usuario)
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL
       AND (id_prestador IS NOT NULL OR precio_unitario_estimado IS NOT NULL OR precio_total_estimado IS NOT NULL);
    IF EXISTS (SELECT 1 FROM compras.requerimiento_detalle WHERE id_requerimiento = p_req
                AND (baja_por_adjudicacion IS TRUE OR (baja_fecha IS NULL AND cantidad_solicitada IS NOT NULL))) THEN
        RAISE EXCEPTION 'No se pudieron restituir los renglones del cierre.';
    END IF;
    RETURN 1;
END;
$reabrir$;

CREATE OR REPLACE FUNCTION compras.listar_reaperturas_cotizacion(p_req integer)
RETURNS TABLE(fecha text, usuario varchar, motivo varchar, prestadores text)
LANGUAGE sql STABLE STRICT AS $historial$
    SELECT to_char(h.fecha,'DD/MM/YYYY HH24:MI'), h.usuario, h.motivo,
           (SELECT string_agg(DISTINCT d->>'id_prestador', ', ' ORDER BY d->>'id_prestador')
              FROM jsonb_array_elements(h.adjudicacion_anterior) d)
      FROM compras.requerimiento_reapertura_cotizacion h
     WHERE h.id_requerimiento = p_req ORDER BY h.fecha DESC, h.transaccion_id DESC;
$historial$;

COMMIT;
