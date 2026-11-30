-- PostgreSQL 9.6. Aplicar despues de la reapertura de RP y las cantidades adjudicadas.
-- Eliminar un RP desde Autorizaciones devuelve el requerimiento activo a cotizacion.
BEGIN;
SET LOCAL lock_timeout = '5s';

DO $cantidades$
BEGIN
    PERFORM d.cantidad_solicitada, d.baja_por_adjudicacion
      FROM compras.requerimiento_detalle d LIMIT 0;
    IF NOT EXISTS (SELECT 1 FROM pg_trigger
                    WHERE tgrelid = 'compras.requerimiento_detalle'::regclass
                      AND tgname = 'tr_compras_detalle_restaurar_cantidad'
                      AND tgfoid = 'compras.restaurar_cantidad_solicitada()'::regprocedure
                      AND tgenabled IN ('O','A') AND NOT tgisinternal) THEN
        RAISE EXCEPTION 'Falta el trigger de restauracion de cantidades adjudicadas.';
    END IF;
END;
$cantidades$;

CREATE OR REPLACE FUNCTION compras.reabrir_baja_rp_verificada(
    p_req integer, p_rp integer, p_usuario varchar, p_estado_rp integer, p_estado_cotizar integer,
    p_recuperacion boolean
) RETURNS boolean LANGUAGE plpgsql AS $reabrir$
DECLARE
    relacion compras.requerimiento_reclamo_prestacional%ROWTYPE;
    fecha_baja timestamp without time zone;
    usuario_baja varchar;
    estado_actual integer;
    descripcion_estado varchar;
    fecha_operacion autorizaciones.reclamos_prestacionales.baja_fecha%TYPE := LOCALTIMESTAMP;
    aviso compras.requerimiento_autorizacion_notificacion%ROWTYPE;
    detalles jsonb;
    empresas jsonb;
    cantidad integer;
    usuario varchar(100);
BEGIN
    IF p_recuperacion IS NULL OR p_req IS NULL OR p_req <= 0 OR p_rp IS NULL OR p_rp <= 0
       OR nullif(btrim(p_usuario), '') IS NULL OR length(btrim(p_usuario)) > 100 THEN
        RAISE EXCEPTION 'Falta identificar requerimiento, RP o usuario.' USING ERRCODE = 'P4003';
    END IF;
    usuario := btrim(p_usuario);

    -- El Helper resuelve la configuracion efectiva. El catalogo SQL impide
    -- usar esta operacion excepcional para forzar otras transiciones por ID.
    IF p_estado_rp IS DISTINCT FROM
           (SELECT id FROM compras.listar_estados_requerimiento() WHERE descripcion = 'RECLAMO (RP)')
       OR p_estado_cotizar IS DISTINCT FROM
           (SELECT id FROM compras.listar_estados_requerimiento()
             WHERE descripcion IN ('A COTIZAR','ENVIADO A COTIZAR'))
       OR p_estado_rp IS NULL OR p_estado_cotizar IS NULL OR p_estado_rp = p_estado_cotizar THEN
        RAISE EXCEPTION 'La configuracion de estados no coincide con el catalogo.' USING ERRCODE = 'P4002';
    END IF;

    PERFORM compras.bloquear_requerimiento_reclamo_prestacional(p_req);
    SELECT baja_fecha, baja_usr INTO fecha_baja, usuario_baja
      FROM autorizaciones.reclamos_prestacionales WHERE id = p_rp FOR UPDATE;
    -- Autorizaciones graba CURRENT_TIMESTAMP y el usuario del portal al ejecutar Eliminar.
    -- Una baja anterior requiere el circuito de recuperacion, con sus propios controles.
    IF NOT FOUND OR fecha_baja IS NULL OR fecha_baja > fecha_operacion
       OR nullif(btrim(usuario_baja), '') IS NULL
       OR (NOT p_recuperacion AND (fecha_baja <> fecha_operacion OR usuario_baja <> usuario)) THEN
        RAISE EXCEPTION 'El RP no tiene una baja confirmada.' USING ERRCODE = 'P4003';
    END IF;
    SELECT * INTO relacion FROM compras.requerimiento_reclamo_prestacional
     WHERE id_requerimiento = p_req FOR UPDATE;
    IF NOT FOUND OR relacion.id_reclamo_prestacional IS DISTINCT FROM p_rp
       OR relacion.estado IS DISTINCT FROM 'BAJA' OR relacion.baja_fecha IS DISTINCT FROM fecha_baja
       OR relacion.baja_usr IS DISTINCT FROM usuario_baja OR relacion.token_reserva IS NOT NULL
       OR relacion.ultimo_error IS NOT NULL OR nullif(btrim(relacion.alta_usr), '') IS NULL THEN
        RAISE EXCEPTION 'La baja del vinculo es incompleta o contradictoria.' USING ERRCODE = 'P4003';
    END IF;
    SELECT estado INTO estado_actual FROM compras.requerimiento
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL FOR UPDATE;
    SELECT descripcion INTO descripcion_estado FROM compras.listar_estados_requerimiento()
     WHERE id = estado_actual;
    IF NOT FOUND OR descripcion_estado IS NULL OR (p_recuperacion
       AND estado_actual NOT IN (p_estado_rp, p_estado_cotizar)
       AND descripcion_estado NOT IN ('PARA AUTORIZAR', 'AUTORIZADO')) THEN
        RAISE EXCEPTION 'El requerimiento no esta activo en un estado que admita la reapertura del RP.' USING ERRCODE = 'P4002';
    END IF;
    -- Igual que la baja de OC: un aviso confirmado pasa al historial del ciclo;
    -- un envio abierto o incierto impide la baja. Todo se revierte ante otra dependencia.
    IF NOT p_recuperacion OR descripcion_estado IN ('PARA AUTORIZAR', 'AUTORIZADO') THEN
        SELECT * INTO aviso FROM compras.requerimiento_autorizacion_notificacion
         WHERE id_requerimiento = p_req FOR UPDATE;
        IF FOUND THEN
            IF aviso.estado_envio IS DISTINCT FROM 'ENVIADO' OR aviso.fecha_resultado IS NULL
               OR (aviso.resultado_smtp IS NOT NULL AND aviso.resultado_smtp <> 'ACEPTADO') THEN
                RAISE EXCEPTION 'El resultado del correo de autorizacion requiere conciliacion.' USING ERRCODE = 'P4006';
            END IF;
            DELETE FROM compras.requerimiento_autorizacion_notificacion
             WHERE id_requerimiento = p_req AND token = aviso.token;
        END IF;
    END IF;
    PERFORM compras.validar_dependencias_reapertura_rp(p_req, p_rp);
    PERFORM compras.ciclo_recreacion_rp(p_req);

    -- El ganador vigente se materializa en cada detalle. Las cantidades originales,
    -- la comparativa de cada oferente, los presupuestos y sus documentos se conservan.
    PERFORM id_detalle FROM compras.requerimiento_detalle
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL ORDER BY id_detalle FOR UPDATE;
    SELECT jsonb_agg(jsonb_build_object('id_detalle',id_detalle,'id_prestador',id_prestador,
                     'precio_unitario_estimado',precio_unitario_estimado,
                     'precio_total_estimado',precio_total_estimado) ORDER BY id_detalle),
           count(DISTINCT id_prestador)
      INTO detalles,cantidad FROM compras.requerimiento_detalle
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL;
    IF cantidad > 1
       OR (p_recuperacion AND (detalles IS NULL OR (cantidad = 0 AND estado_actual <> p_estado_cotizar)))
       OR (cantidad = 1 AND EXISTS (SELECT 1 FROM compras.requerimiento_detalle
                                     WHERE id_requerimiento = p_req AND baja_fecha IS NULL
                                       AND (id_prestador IS NULL OR id_prestador <= 0))) THEN
        RAISE EXCEPTION 'El adjudicado de los detalles es inconsistente.' USING ERRCODE = 'P4003';
    END IF;
    PERFORM id_requerimiento_presupuesto FROM compras.requerimiento_presupuesto
     WHERE id_requerimiento = p_req ORDER BY id_requerimiento_presupuesto FOR UPDATE;
    SELECT coalesce(jsonb_agg(id_requerimiento_presupuesto), '[]'::jsonb) INTO empresas
      FROM compras.requerimiento_presupuesto
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL AND empresa_adjudicada;

    IF jsonb_array_length(empresas) > 1 OR EXISTS (SELECT 1 FROM compras.requerimiento_presupuesto
            WHERE id_requerimiento = p_req AND baja_fecha IS NULL AND empresa_adjudicada
              AND tipo_documento IS DISTINCT FROM 3) THEN
        RAISE EXCEPTION 'La seleccion de empresa no concuerda con sus presupuestos.' USING ERRCODE = 'P4003';
    END IF;
    IF p_recuperacion AND estado_actual = p_estado_cotizar AND
       (empresas <> '[]'::jsonb OR EXISTS (
            SELECT 1 FROM compras.requerimiento_detalle d
             WHERE d.id_requerimiento = p_req AND d.baja_fecha IS NULL
               AND (d.id_prestador IS NOT NULL OR d.precio_unitario_estimado IS NOT NULL
                    OR d.precio_total_estimado IS NOT NULL)
               AND (coalesce(d.modi_fecha, d.alta_fecha) IS NULL
                    OR coalesce(d.modi_fecha, d.alta_fecha) >= fecha_baja))) THEN
        RAISE EXCEPTION 'Hay una adjudicacion cuya anterioridad a la baja no se puede demostrar.' USING ERRCODE = 'P4003';
    END IF;

    INSERT INTO compras.requerimiento_reclamo_prestacional_historial
        SELECT relacion.*, greatest(clock_timestamp()::timestamp, fecha_baja),
               usuario, estado_actual, p_estado_cotizar, txid_current(),
               jsonb_build_object('detalles', coalesce(detalles, '[]'::jsonb), 'presupuestos_empresa', empresas)
               || CASE WHEN aviso.id_requerimiento IS NULL THEN '{}'::jsonb
                       ELSE jsonb_build_object('notificacion_autorizacion', to_jsonb(aviso)) END;
    UPDATE compras.requerimiento SET estado = p_estado_cotizar, modi_fecha = now(), modi_usr = usuario
     WHERE id_requerimiento = p_req AND estado = estado_actual AND baja_fecha IS NULL;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'No se pudo confirmar el retorno a cotizacion.' USING ERRCODE = 'P4002';
    END IF;
    -- El trigger de vuelta a cotizacion atiende los cambios de estado habituales.
    -- Completar los renglones que quedan si la cabecera ya estaba en cotizacion
    -- o venia de otro estado. Las bajas manuales conservan su fecha y su usuario.
    IF NOT p_recuperacion THEN
        UPDATE compras.requerimiento_detalle
           SET baja_por_adjudicacion = NULL, baja_fecha = NULL, baja_usr = NULL,
               id_prestador = NULL, precio_unitario_estimado = NULL, precio_total_estimado = NULL,
               modi_fecha = now(), modi_usr = usuario
         WHERE id_requerimiento = p_req AND cantidad_solicitada IS NOT NULL
           AND (baja_fecha IS NULL OR baja_por_adjudicacion IS TRUE);
    END IF;
    UPDATE compras.requerimiento_detalle
       SET id_prestador = NULL, precio_unitario_estimado = NULL, precio_total_estimado = NULL,
           modi_fecha = now(), modi_usr = usuario
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL
       AND (id_prestador IS NOT NULL OR precio_unitario_estimado IS NOT NULL OR precio_total_estimado IS NOT NULL);
    UPDATE compras.requerimiento_presupuesto SET empresa_adjudicada = false
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL AND empresa_adjudicada;
    DELETE FROM compras.requerimiento_reclamo_prestacional
     WHERE id_requerimiento = p_req AND id_reclamo_prestacional = p_rp AND estado = 'BAJA';
    IF NOT FOUND OR EXISTS (SELECT 1 FROM compras.requerimiento_detalle
                              WHERE id_requerimiento = p_req AND baja_fecha IS NULL
                                AND (id_prestador IS NOT NULL OR precio_unitario_estimado IS NOT NULL
                                     OR precio_total_estimado IS NOT NULL))
       OR (NOT p_recuperacion AND EXISTS (SELECT 1 FROM compras.requerimiento_detalle
                WHERE id_requerimiento = p_req AND (baja_por_adjudicacion IS TRUE
                    OR (baja_fecha IS NULL AND cantidad_solicitada IS NOT NULL))))
       OR EXISTS (SELECT 1 FROM compras.requerimiento_presupuesto
                   WHERE id_requerimiento = p_req AND baja_fecha IS NULL AND empresa_adjudicada)
       OR NOT EXISTS (SELECT 1 FROM compras.requerimiento
                       WHERE id_requerimiento = p_req AND estado = p_estado_cotizar AND baja_fecha IS NULL) THEN
        RAISE EXCEPTION 'No se pudo confirmar el cierre del ciclo anterior.' USING ERRCODE = 'P4003';
    END IF;
    RETURN true;
END;
$reabrir$;

COMMIT;
