-- PostgreSQL 9.6. Aplicar despues de la reapertura de RP y del instalador hasta 07.
-- Una sola OC vigente por requerimiento. Las bajas anteriores a esta migracion
-- conservan sus datos: su readjudicacion exige revisar el estado efectivo del caso.
BEGIN;
SET LOCAL lock_timeout = '5s';

CREATE UNIQUE INDEX IF NOT EXISTS ux_orden_compra_vigente
    ON compras.orden_compra (id_requerimiento) WHERE baja_fecha IS NULL;
DO $unicidad$
DECLARE
    anterior record;
BEGIN
    FOR anterior IN
        SELECT conname FROM pg_constraint
         WHERE conrelid = 'compras.orden_compra'::regclass AND contype = 'u'
           AND conkey = ARRAY[(SELECT attnum FROM pg_attribute
                 WHERE attrelid = 'compras.orden_compra'::regclass AND attname = 'id_requerimiento')]
    LOOP
        EXECUTE format('ALTER TABLE compras.orden_compra DROP CONSTRAINT %I', anterior.conname);
    END LOOP;
END;
$unicidad$;

-- El vinculo vigente con RP y la reserva SMTP de autorizacion son unicos por
-- requerimiento. La reapertura conserva el ciclo saliente antes de liberarlos.
CREATE TABLE IF NOT EXISTS compras.orden_compra_reapertura (
    id_orden_compra integer PRIMARY KEY REFERENCES compras.orden_compra(id_orden_compra),
    id_reclamo_prestacional integer UNIQUE REFERENCES autorizaciones.reclamos_prestacionales(id),
    estado_origen integer NOT NULL,
    estado_destino integer NOT NULL,
    transaccion_id bigint NOT NULL,
    notificacion_autorizacion jsonb
);

CREATE OR REPLACE FUNCTION compras.empresa_reabierta_por_orden(p_requerimiento integer)
RETURNS boolean LANGUAGE sql STABLE AS $empresa$
    SELECT EXISTS (
        SELECT 1 FROM compras.orden_compra_reapertura h
          JOIN compras.orden_compra o USING (id_orden_compra)
          JOIN compras.requerimiento r ON r.id_requerimiento = o.id_requerimiento
          JOIN compras.requerimiento_presupuesto p ON p.id_requerimiento_presupuesto = o.id_presupuesto
                AND p.id_requerimiento = r.id_requerimiento
         WHERE r.id_requerimiento = p_requerimiento AND r.baja_fecha IS NULL
           AND r.estado = h.estado_destino AND h.id_reclamo_prestacional IS NULL
           AND o.baja_fecha IS NOT NULL AND p.tipo_documento = 3
           AND NOT EXISTS (SELECT 1 FROM compras.orden_compra vigente
                WHERE vigente.id_requerimiento = p_requerimiento AND vigente.baja_fecha IS NULL)
    );
$empresa$;

CREATE OR REPLACE FUNCTION compras.buscar_orden_para_edicion(p_requerimiento integer)
RETURNS SETOF integer LANGUAGE sql STABLE AS $orden$
    SELECT 1 FROM compras.orden_compra WHERE id_requerimiento = p_requerimiento AND baja_fecha IS NULL;
$orden$;

-- El numero de OC identifica su ciclo incluso si el requerimiento ya tiene otro RP.
DO $vista$
DECLARE
    vista regclass := to_regclass('compras.requerimiento_orden_compra_consulta');
    cuerpo text;
    anterior text := 'COALESCE(rr.id_reclamo_prestacional, 0) AS id_reclamo_prestacional';
BEGIN
    IF vista IS NULL THEN RETURN; END IF;
    cuerpo := pg_get_viewdef(vista);
    IF strpos(cuerpo, 'orden_compra_reapertura') > 0 THEN RETURN; END IF;
    IF strpos(cuerpo, anterior) = 0 THEN RAISE EXCEPTION 'Variante desconocida de la vista de OC.'; END IF;
    EXECUTE 'CREATE OR REPLACE VIEW compras.requerimiento_orden_compra_consulta AS ' ||
        replace(cuerpo, anterior, 'COALESCE((
            SELECT COALESCE(h.id_reclamo_prestacional, 0) FROM compras.orden_compra_reapertura h
            WHERE h.id_orden_compra = o.id_orden_compra), rr.id_reclamo_prestacional, 0) AS id_reclamo_prestacional');
END;
$vista$;

-- Conservar el resto de cada rutina instalada y sus atributos. No sobrescribir
-- variantes de produccion que no se puedan identificar de manera inequivoca.
DO $vigentes$
DECLARE
    ajuste record;
    funcion regprocedure;
    cuerpo text;
BEGIN
    FOR ajuste IN SELECT * FROM (VALUES
       ('compras.validar_dependencias_reapertura_rp(integer,integer)',
        'FROM compras.orden_compra WHERE id_requerimiento = p_req)',
        'FROM compras.orden_compra WHERE id_requerimiento = p_req AND baja_fecha IS NULL)'),
       ('compras.bloquear_creacion_orden_compra(integer,character varying)',
        'FROM compras.orden_compra[[:space:]]+WHERE id_requerimiento = p_id_requerimiento;',
        'FROM compras.orden_compra WHERE id_requerimiento = p_id_requerimiento AND baja_fecha IS NULL;'),
       ('compras.confirmar_orden_compra_requerimiento(integer,character varying)',
        'WHERE o.id_requerimiento = p_id_requerimiento;',
        'WHERE o.id_requerimiento = p_id_requerimiento AND o.baja_fecha IS NULL;')
    ) AS cambios(firma, original, nuevo)
    LOOP
        funcion := to_regprocedure(ajuste.firma);
        IF funcion IS NULL THEN
            IF ajuste.firma LIKE '%validar_dependencias%' THEN
                RAISE EXCEPTION 'Falta la migracion de reapertura de RP.';
            END IF;
            CONTINUE;
        END IF;
        cuerpo := pg_get_functiondef(funcion);
        IF strpos(cuerpo, ajuste.nuevo) > 0 THEN CONTINUE; END IF;
        IF ajuste.firma LIKE '%bloquear_creacion%' THEN
            IF cuerpo !~ ajuste.original THEN RAISE EXCEPTION 'Variante desconocida de %', funcion; END IF;
            EXECUTE regexp_replace(cuerpo, ajuste.original, ajuste.nuevo);
        ELSE
            IF length(cuerpo) - length(replace(cuerpo, ajuste.original, '')) <> length(ajuste.original) THEN
                RAISE EXCEPTION 'Variante desconocida de %', funcion;
            END IF;
            EXECUTE replace(cuerpo, ajuste.original, ajuste.nuevo);
        END IF;
    END LOOP;
END;
$vigentes$;

-- Las instalaciones con el trigger de estados activo identifican esta transicion
-- por la baja de la OC y el historial de la MISMA transaccion, tambien sin RP.
DO $validador$
DECLARE
    funcion regprocedure := to_regprocedure('compras.validar_requerimiento_fila()');
    cuerpo text;
    marca text := '-- Anulacion acotada: preserva cabecera y comprueba el RP bajo bloqueo.';
    guarda text := $caso$
    IF TG_OP = 'UPDATE' AND OLD.baja_fecha IS NULL AND NEW.estado IS DISTINCT FROM OLD.estado
       AND EXISTS (SELECT 1 FROM compras.orden_compra_reapertura h
                   JOIN compras.orden_compra o USING (id_orden_compra)
                    WHERE o.id_requerimiento = OLD.id_requerimiento AND o.baja_fecha IS NOT NULL
                      AND o.baja_usr = NEW.modi_usr AND h.transaccion_id = txid_current()
                      AND h.estado_origen = OLD.estado AND h.estado_destino = NEW.estado) THEN
        v_fila_transicion := NEW;
        v_fila_transicion.estado := OLD.estado;
        v_fila_transicion.modi_fecha := OLD.modi_fecha;
        v_fila_transicion.modi_usr := OLD.modi_usr;
        IF v_fila_transicion IS DISTINCT FROM OLD THEN
            RAISE EXCEPTION 'La baja de OC debe conservar la cabecera del requerimiento.';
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

-- 1 confirma el ciclo completo, 0 identifica version/estado obsoleto.
-- -1 contabilidad, -2 comprobante fiscal, -3 autorizacion SMTP pendiente de conciliar.
CREATE OR REPLACE FUNCTION compras.dar_baja_orden_compra(
    p_requerimiento integer, p_orden integer, p_version integer, p_usuario varchar
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $baja$
DECLARE
    vinculo compras.requerimiento_reclamo_prestacional%ROWTYPE;
    aviso compras.requerimiento_autorizacion_notificacion%ROWTYPE;
    estado_oc integer;
    estado_cotizar integer;
    fecha_rp timestamp;
    detalles jsonb;
    usuario varchar(100);
    orden record;
    v_cuit varchar;
    imputada boolean;
    consulta_completa boolean := false;
BEGIN
    IF NULLIF(btrim(p_usuario), '') IS NULL OR length(p_usuario) > 100 THEN
        RETURN 0;
    END IF;

    usuario := btrim(p_usuario);
    PERFORM compras.bloquear_requerimiento_reclamo_prestacional(p_requerimiento);
    PERFORM compras.bloquear_filas_orden(p_requerimiento);
    SELECT id INTO STRICT estado_oc FROM compras.listar_estados_requerimiento()
     WHERE descripcion = 'ORDEN DE COMPRA';
    SELECT id INTO STRICT estado_cotizar FROM compras.listar_estados_requerimiento()
     WHERE descripcion IN ('A COTIZAR', 'ENVIADO A COTIZAR');
    IF NOT EXISTS (SELECT 1 FROM compras.requerimiento WHERE id_requerimiento = p_requerimiento
                    AND estado = estado_oc AND baja_fecha IS NULL) THEN
        RETURN 0;
    END IF;

    PERFORM 1 FROM compras.orden_compra
     WHERE id_orden_compra = p_orden AND id_requerimiento = p_requerimiento
       AND baja_fecha IS NULL AND version_edicion = p_version FOR UPDATE;
    IF NOT FOUND THEN
        RETURN 0;
    END IF;

    -- Mismos datos de origen y tipo de presupuesto empresa (3) que la consulta del portal.
    SELECT * INTO STRICT orden FROM compras.orden_por_requerimiento(p_requerimiento, 3);
    SELECT * INTO vinculo FROM compras.requerimiento_reclamo_prestacional
     WHERE id_requerimiento = p_requerimiento;
    IF orden.tipo_documento = 3 THEN
        IF FOUND OR NOT EXISTS (SELECT 1 FROM compras.orden_compra o JOIN compras.requerimiento_presupuesto p
                ON p.id_requerimiento_presupuesto = o.id_presupuesto AND p.id_requerimiento = o.id_requerimiento
               WHERE o.id_orden_compra = p_orden AND p.empresa_adjudicada AND p.baja_fecha IS NULL) THEN
            RAISE EXCEPTION 'El origen de la OC de Empresa no concuerda con la adjudicacion vigente.';
        END IF;
    ELSIF orden.tipo_documento IS DISTINCT FROM 1 OR vinculo.id_reclamo_prestacional IS NULL
        OR vinculo.id_reclamo_prestacional IS DISTINCT FROM orden.id_reclamo_prestacional
        OR vinculo.estado IS DISTINCT FROM 'VINCULADO' OR vinculo.baja_fecha IS NOT NULL
        OR vinculo.baja_usr IS NOT NULL OR vinculo.token_reserva IS NOT NULL OR vinculo.ultimo_error IS NOT NULL
        OR NOT EXISTS (SELECT 1 FROM autorizaciones.reclamos_prestacionales rp
            WHERE rp.id = vinculo.id_reclamo_prestacional AND rp.baja_fecha IS NULL) THEN
        RAISE EXCEPTION 'El vinculo del RP de esta OC requiere conciliacion.';
    END IF;
    v_cuit := replace(btrim(CASE WHEN orden.tipo_documento = 3 THEN orden.empresa_cuit
                               ELSE orden.prestador_cuit_actual END), '-', '');
    IF v_cuit !~ '^[0-9]{11}$' THEN
        v_cuit := NULL;
    END IF;

    -- Las OC historicas de Liquidaciones pueden tener el mismo numero.
    IF EXISTS (
        SELECT 1 FROM public.liquidacion l
        LEFT JOIN public.prestador pr ON pr.id_prestador = l.id_prestador
         WHERE l.id_orden_compra = p_orden AND l.alta_fecha >= orden.alta_fecha AND l.baja_fecha IS NULL
           AND (replace(btrim(pr.cuit), '-', '') = v_cuit
                OR (v_cuit IS NULL AND l.id_prestador = orden.id_prestador))
    ) THEN
        RETURN -1;
    END IF;

    IF orden.id_reclamo_prestacional > 0 AND v_cuit IS NOT NULL THEN
        -- Consulta Gral puede usar temporales. Como el lector JDBC de seguimiento,
        -- revertir solo esta lectura antes de confirmar la baja en la misma conexion.
        BEGIN
            SELECT EXISTS (
                SELECT 1 FROM compras.orden_consulta_contable(p_orden, orden.id_reclamo_prestacional, v_cuit, 3) c
                 WHERE c.id_liquidacion > 0 OR c.id_orden_pago > 0
            ) INTO imputada;
            consulta_completa := true;
            RAISE SQLSTATE 'P0701' USING MESSAGE = 'Fin de lectura contable de la OC.';
        EXCEPTION WHEN SQLSTATE 'P0701' THEN
            IF NOT consulta_completa THEN RAISE; END IF;
        END;
        IF imputada THEN RETURN -1; END IF;
    END IF;

    UPDATE compras.orden_compra SET baja_fecha = LOCALTIMESTAMP, baja_usr = btrim(p_usuario),
                                    version_edicion = version_edicion + 1
     WHERE id_orden_compra = p_orden AND id_requerimiento = p_requerimiento
       AND baja_fecha IS NULL AND version_edicion = p_version;
    IF NOT FOUND THEN RETURN 0; END IF;

    SELECT * INTO aviso FROM compras.requerimiento_autorizacion_notificacion
     WHERE id_requerimiento = p_requerimiento FOR UPDATE;
    IF FOUND THEN
        IF aviso.estado_envio IS DISTINCT FROM 'ENVIADO' OR aviso.fecha_resultado IS NULL
           OR (aviso.resultado_smtp IS NOT NULL AND aviso.resultado_smtp <> 'ACEPTADO') THEN
            RAISE EXCEPTION 'El resultado del correo de autorizacion requiere conciliacion.' USING ERRCODE = 'P4006';
        END IF;
        DELETE FROM compras.requerimiento_autorizacion_notificacion
         WHERE id_requerimiento = p_requerimiento AND token = aviso.token;
    END IF;

    INSERT INTO compras.orden_compra_reapertura
       (id_orden_compra, id_reclamo_prestacional, estado_origen, estado_destino, transaccion_id,
        notificacion_autorizacion)
    VALUES (p_orden, vinculo.id_reclamo_prestacional, estado_oc, estado_cotizar, txid_current(),
            CASE WHEN aviso.id_requerimiento IS NOT NULL THEN to_jsonb(aviso) END);
    PERFORM compras.ciclo_recreacion_rp(p_requerimiento);

    IF vinculo.id_reclamo_prestacional IS NOT NULL THEN
        PERFORM compras.validar_dependencias_reapertura_rp(p_requerimiento, vinculo.id_reclamo_prestacional);
        IF autorizaciones.borra_reclamo_prestacional(vinculo.id_reclamo_prestacional, usuario) IS DISTINCT FROM 1 THEN
            RAISE EXCEPTION 'Autorizaciones no confirmo la baja del RP.';
        END IF;
        SELECT rp.baja_fecha INTO STRICT fecha_rp FROM autorizaciones.reclamos_prestacionales rp
         WHERE rp.id = vinculo.id_reclamo_prestacional AND rp.baja_usr = usuario AND rp.baja_fecha IS NOT NULL;
        -- El trigger de Autorizaciones sincroniza el vinculo; en instalaciones sin ese
        -- trigger se completa bajo los mismos bloqueos y se verifica el resultado.
        UPDATE compras.requerimiento_reclamo_prestacional
           SET estado = 'BAJA', baja_fecha = fecha_rp, baja_usr = usuario, modi_fecha = now(), modi_usr = usuario
         WHERE id_requerimiento = p_requerimiento AND estado = 'VINCULADO'
           AND id_reclamo_prestacional = vinculo.id_reclamo_prestacional AND baja_fecha IS NULL;
        SELECT * INTO STRICT vinculo FROM compras.requerimiento_reclamo_prestacional
         WHERE id_requerimiento = p_requerimiento AND id_reclamo_prestacional = orden.id_reclamo_prestacional
           AND estado = 'BAJA' AND baja_fecha = fecha_rp AND baja_usr = usuario
           AND token_reserva IS NULL AND ultimo_error IS NULL;
        SELECT jsonb_agg(jsonb_build_object('id_detalle', id_detalle, 'id_prestador', id_prestador,
                    'precio_unitario_estimado', precio_unitario_estimado,
                    'precio_total_estimado', precio_total_estimado) ORDER BY id_detalle)
          INTO detalles FROM compras.requerimiento_detalle
         WHERE id_requerimiento = p_requerimiento AND baja_fecha IS NULL;
        INSERT INTO compras.requerimiento_reclamo_prestacional_historial
            SELECT vinculo.*, clock_timestamp(), usuario, estado_oc, estado_cotizar, txid_current(),
                   jsonb_build_object('detalles', detalles, 'presupuestos_empresa', '[]'::jsonb);
        DELETE FROM compras.requerimiento_reclamo_prestacional
         WHERE id_requerimiento = p_requerimiento AND id_reclamo_prestacional = orden.id_reclamo_prestacional
           AND estado = 'BAJA';
        IF NOT FOUND THEN RAISE EXCEPTION 'No se pudo liberar el vinculo del RP.'; END IF;
    END IF;

    UPDATE compras.requerimiento SET estado = estado_cotizar, modi_fecha = now(), modi_usr = usuario
     WHERE id_requerimiento = p_requerimiento AND estado = estado_oc AND baja_fecha IS NULL;
    IF NOT FOUND THEN RAISE EXCEPTION 'No se pudo reabrir el requerimiento.'; END IF;
    UPDATE compras.requerimiento_detalle
       SET id_prestador = NULL, precio_unitario_estimado = NULL, precio_total_estimado = NULL,
           modi_fecha = now(), modi_usr = usuario
     WHERE id_requerimiento = p_requerimiento AND baja_fecha IS NULL
       AND (id_prestador IS NOT NULL OR precio_unitario_estimado IS NOT NULL OR precio_total_estimado IS NOT NULL);
    UPDATE compras.requerimiento_presupuesto SET empresa_adjudicada = false
     WHERE id_requerimiento = p_requerimiento AND baja_fecha IS NULL AND empresa_adjudicada;
    IF NOT EXISTS (SELECT 1 FROM compras.requerimiento
                   WHERE id_requerimiento = p_requerimiento AND estado = estado_cotizar AND baja_fecha IS NULL)
       OR EXISTS (SELECT 1 FROM compras.requerimiento_presupuesto
                   WHERE id_requerimiento = p_requerimiento AND baja_fecha IS NULL AND empresa_adjudicada)
       OR EXISTS (SELECT 1 FROM compras.requerimiento_detalle
                   WHERE id_requerimiento = p_requerimiento AND baja_fecha IS NULL
                     AND (id_prestador IS NOT NULL OR precio_unitario_estimado IS NOT NULL OR precio_total_estimado IS NOT NULL))
       OR EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento = p_requerimiento)
       OR EXISTS (SELECT 1 FROM compras.requerimiento_autorizacion_notificacion WHERE id_requerimiento = p_requerimiento) THEN
        RAISE EXCEPTION 'No se pudo confirmar la reapertura del requerimiento.';
    END IF;
    RETURN 1;
EXCEPTION
    -- PL/pgSQL revierte TODAS las escrituras de este bloque antes de informar el rechazo.
    WHEN SQLSTATE 'P4004' THEN RETURN -1;
    WHEN SQLSTATE 'P4005' THEN RETURN -2;
    WHEN SQLSTATE 'P4006' THEN RETURN -3;
END;
$baja$;

-- Las empresas vuelven a ENVIADO A COTIZAR tras la baja. Para su siguiente
-- autorizacion se reutilizan las mismas validaciones fiscales y de adjudicacion
-- que se aplican al primer envio desde PENDIENTE.
DO $autorizar_empresa$
DECLARE
    funcion regprocedure := to_regprocedure('compras.validar_requerimiento_fila()');
    cuerpo text;
    anterior text := 'OLD.estado = 1 AND NEW.estado = 6';
    nuevo text := '(OLD.estado = 1 OR (OLD.estado = 2 AND compras.empresa_reabierta_por_orden(OLD.id_requerimiento))) AND NEW.estado = 6';
BEGIN
    IF funcion IS NULL THEN RETURN; END IF;
    cuerpo := pg_get_functiondef(funcion);
    IF strpos(cuerpo, nuevo) > 0 THEN RETURN; END IF;
    IF length(cuerpo) - length(replace(cuerpo, anterior, '')) <> 2 * length(anterior) THEN
        RAISE EXCEPTION 'Revisar las guardas de autorizacion de empresa de validar_requerimiento_fila.';
    END IF;
    EXECUTE replace(cuerpo, anterior, nuevo);
END;
$autorizar_empresa$;

COMMIT;
