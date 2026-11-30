-- Compras / Autorizaciones. PostgreSQL 9.6. Instalar antes del Java de reapertura.
-- La instalacion no modifica ningun requerimiento. La recuperacion individual
-- y Eliminar RP usan la misma funcion con ambos identificadores esperados.
BEGIN;
SET LOCAL lock_timeout = '5s';

-- Comprobar las dependencias del circuito instalado sin invocar la baja,
-- tomar reservas ni ejecutar conciliaciones de requerimientos anteriores.
DO $base$
BEGIN
    PERFORM 'autorizaciones.borra_reclamo_prestacional(integer,character varying)'::regprocedure,
            'compras.bloquear_requerimiento_reclamo_prestacional(integer)'::regprocedure,
            'compras.listar_estados_requerimiento()'::regprocedure;
    PERFORM v.id_requerimiento, v.id_reclamo_prestacional, v.estado, v.baja_fecha,
            v.baja_usr, v.token_reserva, v.ultimo_error
       FROM compras.requerimiento_reclamo_prestacional v LIMIT 0;
    PERFORM o.id_requerimiento FROM compras.requerimiento_orden_compra o LIMIT 0;
    PERFORM p.comprobante_tipo, p.comprobante_nro, p.comprobante_fecha
       FROM autorizaciones.reclamos_prestacionales_prestaciones p LIMIT 0;
END;
$base$;

-- DDL de compras_autorizacion_notificacion.sql para una instalacion en una
-- sola transaccion. Las notificaciones existentes conservan toda su auditoria.
CREATE TABLE IF NOT EXISTS compras.requerimiento_autorizacion_notificacion (
    id_requerimiento INTEGER PRIMARY KEY
        REFERENCES compras.requerimiento (id_requerimiento),
    token VARCHAR(36) NOT NULL,
    estado_envio VARCHAR(10) NOT NULL
        CHECK (estado_envio IN ('ENVIANDO', 'ENVIADO', 'INCIERTO')),
    alta_fecha TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    alta_usr VARCHAR(255) NOT NULL,
    fecha_resultado TIMESTAMP WITHOUT TIME ZONE,
    CHECK ((estado_envio = 'ENVIANDO' AND fecha_resultado IS NULL)
        OR (estado_envio IN ('ENVIADO', 'INCIERTO') AND fecha_resultado IS NOT NULL))
);

-- Los registros previos conservan resultado desconocido (NULL).
-- INCIERTO mantiene bloqueada la reserva aunque el resultado conocido sea parcial o rechazo.
ALTER TABLE compras.requerimiento_autorizacion_notificacion
    ADD COLUMN IF NOT EXISTS resultado_smtp VARCHAR(10);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'compras.requerimiento_autorizacion_notificacion'::regclass
          AND conname = 'requerimiento_autorizacion_resultado_smtp_ck'
    ) THEN
        ALTER TABLE compras.requerimiento_autorizacion_notificacion
            ADD CONSTRAINT requerimiento_autorizacion_resultado_smtp_ck
            CHECK (resultado_smtp IS NULL
                OR (estado_envio = 'ENVIADO' AND resultado_smtp = 'ACEPTADO')
                OR (estado_envio = 'INCIERTO'
                    AND resultado_smtp IN ('RECHAZADO', 'PARCIAL', 'INCIERTO')));
    END IF;
END;
$$;

-- IF NOT EXISTS conserva tablas previas. Comprobar las columnas y la clave
-- unica que usa insertarReservaCorreoAutorizacion con ON CONFLICT.
-- EXPLAIN sin ANALYZE solo planifica; el SELECT tampoco produce filas.
EXPLAIN (COSTS OFF)
INSERT INTO compras.requerimiento_autorizacion_notificacion
       (id_requerimiento, token, estado_envio, alta_fecha, alta_usr, fecha_resultado, resultado_smtp)
SELECT id_requerimiento, token, estado_envio, alta_fecha, alta_usr, fecha_resultado, resultado_smtp
  FROM compras.requerimiento_autorizacion_notificacion WHERE false
ON CONFLICT (id_requerimiento) DO NOTHING;

CREATE TABLE IF NOT EXISTS compras.requerimiento_reclamo_prestacional_historial (
    LIKE compras.requerimiento_reclamo_prestacional,
    reapertura_fecha timestamp without time zone NOT NULL,
    reapertura_usr varchar(100) NOT NULL,
    estado_origen integer NOT NULL,
    estado_destino integer NOT NULL,
    transaccion_id bigint NOT NULL,
    adjudicacion_anterior jsonb NOT NULL,
    PRIMARY KEY (id_reclamo_prestacional),
    FOREIGN KEY (id_requerimiento) REFERENCES compras.requerimiento(id_requerimiento),
    FOREIGN KEY (id_reclamo_prestacional) REFERENCES autorizaciones.reclamos_prestacionales(id),
    CHECK (estado = 'BAJA' AND baja_fecha IS NOT NULL AND baja_usr IS NOT NULL
           AND baja_fecha <= reapertura_fecha AND token_reserva IS NULL AND ultimo_error IS NULL)
);
CREATE INDEX IF NOT EXISTS ix_compras_historial_rp_requerimiento
    ON compras.requerimiento_reclamo_prestacional_historial(id_requerimiento);

-- Contrato compartido por Liquidaciones, Reintegros y Autorizaciones.
-- Buscar por ambos IDs tambien detecta una imputacion con cabecera incompleta.
CREATE OR REPLACE FUNCTION compras.tiene_imputacion_financiera_rp(integer)
RETURNS boolean LANGUAGE sql STABLE AS $financiera$
    SELECT EXISTS (
        SELECT 1 FROM (
            SELECT id_reclamo_prestacional, id_reclamos_prestacional_prestaciones
              FROM public.liquidacion_reclamo_prestacional WHERE baja_fecha IS NULL
            UNION ALL
            SELECT id_reclamo_prestacional, id_reclamos_prestacional_prestaciones
              FROM public.reintegro_reclamo_prestacional WHERE baja_fecha IS NULL
            UNION ALL
            SELECT id_reclamo_prestacional, id_reclamos_prestacional_prestaciones
              FROM public.reintegro_farmacia_reclamo_prestacional WHERE baja_fecha IS NULL
            UNION ALL
            SELECT id_reclamo_prestacional, id_reclamos_prestacional_prestaciones
              FROM public.reintegro_odo_protesis_reclamo_prestacional WHERE baja_fecha IS NULL
        ) ref
        WHERE ref.id_reclamo_prestacional = $1
           OR ref.id_reclamos_prestacional_prestaciones IN (
               SELECT p.id FROM autorizaciones.reclamos_prestacionales_prestaciones p
                WHERE p.id_reclamo_prestacional = $1)
    );
$financiera$;

-- Consultas acotadas a los identificadores del ciclo. Una OC comprende
-- tambien sus seguimientos e identificadores de liquidacion y orden de pago.
CREATE OR REPLACE FUNCTION compras.validar_dependencias_reapertura_rp(
    p_req integer, p_rp integer
) RETURNS void LANGUAGE plpgsql AS $dep$
BEGIN
    -- Las asociaciones financieras pueden referenciar la cabecera o un item
    -- del RP. Serializar con sus escritores por ambas claves referenciadas.
    PERFORM id FROM autorizaciones.reclamos_prestacionales_prestaciones
     WHERE id_reclamo_prestacional = p_rp ORDER BY id FOR UPDATE;
    IF EXISTS (SELECT 1 FROM compras.requerimiento_orden_compra WHERE id_requerimiento = p_req) THEN
        RAISE EXCEPTION 'El requerimiento ya tiene una Orden de Compra.' USING ERRCODE = 'P4001';
    END IF;
    IF compras.tiene_imputacion_financiera_rp(p_rp) THEN
        RAISE EXCEPTION 'El RP tiene una imputacion de liquidacion o reintegro.' USING ERRCODE = 'P4004';
    END IF;
    IF EXISTS (SELECT 1 FROM compras.requerimiento_autorizacion_notificacion WHERE id_requerimiento = p_req) THEN
        RAISE EXCEPTION 'Ya existe un envio de autorizacion registrado o pendiente.' USING ERRCODE = 'P4006';
    END IF;
    IF EXISTS (SELECT 1 FROM autorizaciones.reclamos_prestacionales_prestaciones p
                WHERE p.id_reclamo_prestacional = p_rp
                  AND (p.comprobante_tipo IN ('FCP','FCE')
                       -- Autorizaciones exige fecha de emision incluso en OTR/AUT sin numero.
                       OR (p.comprobante_fecha IS NOT NULL
                           AND coalesce(p.comprobante_tipo, '') NOT IN ('OTR','AUT'))
                       OR nullif(ltrim(btrim(p.comprobante_nro::text), '0'), '') IS NOT NULL)) THEN
        RAISE EXCEPTION 'El RP contiene una referencia de comprobante.' USING ERRCODE = 'P4005';
    END IF;
END;
$dep$;

-- Se ejecuta al iniciar/reservar/confirmar un RP. La generacion permite
-- detectar incluso el formulario abierto ANTES de la reserva de otro ciclo.
CREATE OR REPLACE FUNCTION compras.ciclo_recreacion_rp(p_req integer)
RETURNS bigint LANGUAGE plpgsql AS $ciclo$
DECLARE
    anterior record;
    ciclos bigint := 0;
BEGIN
    FOR anterior IN
        SELECT h.id_reclamo_prestacional, h.baja_fecha, h.baja_usr
          FROM compras.requerimiento_reclamo_prestacional_historial h
         WHERE h.id_requerimiento = p_req ORDER BY h.id_reclamo_prestacional
    LOOP
        PERFORM rp.id FROM autorizaciones.reclamos_prestacionales rp
         WHERE rp.id = anterior.id_reclamo_prestacional AND rp.baja_fecha = anterior.baja_fecha
           AND rp.baja_fecha <= LOCALTIMESTAMP AND rp.baja_usr = anterior.baja_usr FOR UPDATE;
        IF NOT FOUND OR EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional r
                       WHERE r.id_reclamo_prestacional = anterior.id_reclamo_prestacional) THEN
            RAISE EXCEPTION 'El historial no concuerda con la baja del RP.' USING ERRCODE = 'P4003';
        END IF;
        PERFORM compras.validar_dependencias_reapertura_rp(p_req, anterior.id_reclamo_prestacional);
        ciclos := ciclos + 1;
    END LOOP;
    RETURN ciclos;
END;
$ciclo$;

CREATE OR REPLACE FUNCTION compras.reabrir_baja_rp_verificada(
    p_req integer, p_rp integer, p_usuario varchar, p_estado_rp integer, p_estado_cotizar integer,
    p_recuperacion boolean
) RETURNS boolean LANGUAGE plpgsql AS $reabrir$
DECLARE
    relacion compras.requerimiento_reclamo_prestacional%ROWTYPE;
    fecha_baja timestamp without time zone;
    usuario_baja varchar;
    estado_actual integer;
    estado_autorizacion boolean;
    aviso compras.requerimiento_autorizacion_notificacion%ROWTYPE;
    detalles jsonb;
    empresas jsonb;
    cantidad integer;
    usuario varchar(100);
BEGIN
    IF p_req IS NULL OR p_req <= 0 OR p_rp IS NULL OR p_rp <= 0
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
    IF NOT FOUND OR fecha_baja IS NULL OR fecha_baja > LOCALTIMESTAMP
       OR nullif(btrim(usuario_baja), '') IS NULL THEN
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
    estado_autorizacion := EXISTS (SELECT 1 FROM compras.listar_estados_requerimiento()
        WHERE id = estado_actual AND descripcion IN ('PARA AUTORIZAR', 'AUTORIZADO'));
    IF estado_actual IS NULL OR (estado_actual <> p_estado_rp AND NOT estado_autorizacion
       AND (p_recuperacion IS DISTINCT FROM true OR estado_actual <> p_estado_cotizar)) THEN
        RAISE EXCEPTION 'El requerimiento no esta activo en un estado que admita la reapertura del RP.' USING ERRCODE = 'P4002';
    END IF;
    -- Igual que la baja de OC: un aviso confirmado pasa al historial del ciclo;
    -- un envio abierto o incierto impide la baja. Todo se revierte ante otra dependencia.
    IF estado_autorizacion THEN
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
    IF detalles IS NULL OR cantidad > 1 OR (cantidad = 0 AND estado_actual <> p_estado_cotizar)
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
    IF estado_actual = p_estado_cotizar AND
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
        SELECT relacion.*, clock_timestamp(), usuario, estado_actual, p_estado_cotizar, txid_current(),
               jsonb_build_object('detalles', detalles, 'presupuestos_empresa', empresas)
               || CASE WHEN aviso.id_requerimiento IS NULL THEN '{}'::jsonb
                       ELSE jsonb_build_object('notificacion_autorizacion', to_jsonb(aviso)) END;
    UPDATE compras.requerimiento SET estado = p_estado_cotizar, modi_fecha = now(), modi_usr = usuario
     WHERE id_requerimiento = p_req AND estado = estado_actual AND baja_fecha IS NULL;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'No se pudo confirmar el retorno a cotizacion.' USING ERRCODE = 'P4002';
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
       OR EXISTS (SELECT 1 FROM compras.requerimiento_presupuesto
                   WHERE id_requerimiento = p_req AND baja_fecha IS NULL AND empresa_adjudicada)
       OR NOT EXISTS (SELECT 1 FROM compras.requerimiento
                       WHERE id_requerimiento = p_req AND estado = p_estado_cotizar AND baja_fecha IS NULL) THEN
        RAISE EXCEPTION 'No se pudo confirmar el cierre del ciclo anterior.' USING ERRCODE = 'P4003';
    END IF;
    RETURN true;
END;
$reabrir$;

-- Baja por Autorizaciones desde RP, PARA AUTORIZAR o AUTORIZADO.
CREATE OR REPLACE FUNCTION compras.reabrir_por_baja_rp(integer, integer, varchar, integer, integer)
RETURNS boolean LANGUAGE sql AS $normal$
    SELECT compras.reabrir_baja_rp_verificada($1, $2, $3, $4, $5, false);
$normal$;

-- Recuperacion individual solicitada por un operador. Para el caso cuyo
-- estado ya fue devuelto a cotizacion se preserva el trabajo posterior.
CREATE OR REPLACE FUNCTION compras.recuperar_baja_rp(integer, integer, varchar)
RETURNS boolean LANGUAGE sql AS $recuperar$
    SELECT compras.reabrir_baja_rp_verificada($1, $2, $3,
        (SELECT id FROM compras.listar_estados_requerimiento() WHERE descripcion = 'RECLAMO (RP)'),
        (SELECT id FROM compras.listar_estados_requerimiento()
          WHERE descripcion IN ('A COTIZAR', 'ENVIADO A COTIZAR')), true);
$recuperar$;

-- Algunos ambientes instalan este validador como trigger y otros solo tienen
-- la funcion. La excepcion requiere la fila historica del MISMO acto de baja,
-- y solo admite los cambios de estado y auditoria. No habilita un UPDATE general.
DO $adaptar$
DECLARE
    oid_func oid := to_regprocedure('compras.validar_requerimiento_fila()');
    definicion text;
    marca text := '-- Anulacion acotada: preserva cabecera y comprueba el RP bajo bloqueo.';
    guarda text := $guarda$
    IF TG_OP = 'UPDATE' AND OLD.baja_fecha IS NULL AND NEW.estado IS DISTINCT FROM OLD.estado
       AND EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional_historial h
                    JOIN compras.requerimiento_reclamo_prestacional rr
                      ON rr.id_requerimiento = h.id_requerimiento
                     AND rr.id_reclamo_prestacional = h.id_reclamo_prestacional
                    WHERE h.id_requerimiento = OLD.id_requerimiento AND h.transaccion_id = txid_current()
                      AND h.estado_origen = OLD.estado AND h.estado_destino = NEW.estado
                      AND h.reapertura_usr = NEW.modi_usr AND rr.estado = 'BAJA') THEN
        v_fila_transicion := NEW;
        v_fila_transicion.estado := OLD.estado;
        v_fila_transicion.modi_fecha := OLD.modi_fecha;
        v_fila_transicion.modi_usr := OLD.modi_usr;
        IF v_fila_transicion IS DISTINCT FROM OLD THEN
            RAISE EXCEPTION 'La reapertura debe conservar los datos de cabecera.' USING ERRCODE = 'P4002';
        END IF;
        RETURN NEW;
    END IF;
    $guarda$;
BEGIN
    IF oid_func IS NULL THEN RETURN; END IF;
    definicion := pg_get_functiondef(oid_func);
    IF strpos(definicion, guarda) > 0 THEN RETURN; END IF;
    IF strpos(definicion, 'v_fila_transicion compras.requerimiento%ROWTYPE;') = 0
       OR length(definicion) - length(replace(definicion, marca, '')) <> length(marca) THEN
        RAISE EXCEPTION 'Variante desconocida de validar_requerimiento_fila; revisar antes de instalar.';
    END IF;
    EXECUTE replace(definicion, marca, guarda || marca);
END;
$adaptar$;

COMMIT;
