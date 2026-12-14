-- PostgreSQL 9.6.5. Rectificacion de expedientes de Compras.
-- Requiere el instalador de noviembre con reapertura de RP/OC y cantidades adjudicadas.
-- En una ventana nueva de pgAdmin, abrir este archivo desde disco y ejecutar completo.
-- Comprobar al final la marca FIN FUNCIONES COMPRAS.
BEGIN;
SET LOCAL client_min_messages = warning;

-- 20261203_comparativa_condiciones_no_informadas.sql
ALTER TABLE compras.requerimiento_comparativa ALTER COLUMN forma_pago DROP NOT NULL;

-- 20261203_consulta_aviso_autorizacion.sql
-- Para volver a intentar el aviso, el notificador necesita poder reservar el requerimiento.
CREATE OR REPLACE FUNCTION compras.aviso_autorizacion_sin_reserva(p_requerimiento integer)
RETURNS boolean
LANGUAGE sql STABLE STRICT AS $func$
    SELECT NOT EXISTS (
        SELECT 1
        FROM compras.requerimiento_autorizacion_notificacion
        WHERE id_requerimiento = p_requerimiento
    );
$func$;

-- 20261203_reparar_adjudicado_rp.sql
-- Refleja aplicarReferenciaTecnica: NOMENCLADOR y el MEDICAMENTO historico mantienen
-- su propia clave. Una OBSERVACION o un codigo generico diferente requiere conciliacion.
CREATE OR REPLACE FUNCTION compras.presupuesto_coincidente_rp(p_req integer, p_rp integer, p_sucursal_inicial varchar)
RETURNS integer LANGUAGE sql STABLE AS $criterio$
WITH detalle AS (
    SELECT CASE WHEN d.tipo_item = 'NOMENCLADOR' THEN nullif(d.id_prestacion, 0) END AS nom,
           CASE WHEN d.tipo_item = 'MEDICAMENTO' THEN nullif(d.id_medicamento, 0) END AS med,
           d.id_prestador, d.cantidad, d.precio_unitario_estimado AS unitario,
           d.precio_total_estimado AS total
      FROM compras.requerimiento_detalle d
     WHERE d.id_requerimiento = p_req AND d.baja_fecha IS NULL
), prestaciones AS (
    SELECT nullif(x.id_prestacion, 0) AS nom, nullif(x.id_medicamento, 0) AS med,
           x.cantidad::numeric AS cantidad, x.importe::numeric AS unitario,
           btrim(x.comprobante_cuit::text) AS cuit, btrim(x.comprobante_cuit_sucursal::text) AS sucursal
      FROM autorizaciones.reclamos_prestacionales_prestaciones x
     WHERE x.id_reclamo_prestacional = p_rp AND x.baja_fecha IS NULL
), candidatos AS (
    SELECT doc.id_requerimiento_presupuesto
      FROM compras.requerimiento r
      JOIN compras.requerimiento_reclamo_prestacional v ON v.id_requerimiento = r.id_requerimiento
      JOIN autorizaciones.reclamos_prestacionales rp ON rp.id = v.id_reclamo_prestacional
      JOIN compras.requerimiento_presupuesto doc ON doc.id_requerimiento = r.id_requerimiento
      JOIN public.prestador pr ON pr.id_prestador = doc.id_prestador
     WHERE r.id_requerimiento = p_req AND r.baja_fecha IS NULL
       AND r.estado = (SELECT e.id FROM compras.listar_estados_requerimiento() e WHERE e.descripcion = 'RECLAMO (RP)')
       AND v.estado = 'VINCULADO' AND v.baja_fecha IS NULL AND rp.id = p_rp AND rp.baja_fecha IS NULL
       AND doc.baja_fecha IS NULL AND doc.tipo_documento = 1 AND doc.dl_file_entry_id > 0
       AND EXISTS (SELECT 1 FROM detalle)
       AND NOT EXISTS (SELECT 1 FROM detalle WHERE id_prestador IS NOT NULL AND id_prestador <> 0
                                                AND id_prestador <> doc.id_prestador)
       AND NOT EXISTS (SELECT 1 FROM detalle WHERE (nom IS NULL AND med IS NULL)
                       OR nom <= 0 OR med <= 0
                       OR cantidad IS NULL OR cantidad <= 0 OR unitario IS NULL OR unitario < 0
                       OR total IS DISTINCT FROM round(cantidad * unitario, 2))
       AND NOT EXISTS (SELECT 1 FROM prestaciones WHERE nullif(cuit, '') IS NULL OR nullif(sucursal, '') IS NULL
                       OR cuit IS DISTINCT FROM btrim(pr.cuit::text)
                       OR (CASE WHEN nullif(btrim(pr.sucursal::text), '') IS NOT NULL
                                THEN sucursal = btrim(pr.sucursal::text)
                                -- La precarga de RP usa esta sucursal al crear el comprobante.
                                -- Sin sucursal de padron solo se acepta un CUIT inequivoco.
                                ELSE p_sucursal_inicial ~ '^[0-9]+$' AND sucursal = p_sucursal_inicial
                                     AND NOT EXISTS (SELECT 1 FROM public.prestador otro
                                         WHERE otro.id_prestador <> pr.id_prestador
                                         AND btrim(otro.cuit::text) = btrim(pr.cuit::text))
                           END) IS NOT TRUE)
       AND NOT EXISTS ((SELECT nom, med, cantidad, unitario FROM detalle)
                        EXCEPT ALL (SELECT nom, med, cantidad, unitario FROM prestaciones))
       AND NOT EXISTS ((SELECT nom, med, cantidad, unitario FROM prestaciones)
                        EXCEPT ALL (SELECT nom, med, cantidad, unitario FROM detalle))
)
SELECT CASE WHEN count(*) = 1 THEN min(id_requerimiento_presupuesto) END FROM candidatos;
$criterio$;

CREATE OR REPLACE FUNCTION compras.presupuesto_reparable_adjudicado_rp(p_req integer, p_rp integer, p_sucursal_inicial varchar)
RETURNS integer LANGUAGE sql STABLE AS $estado$
-- Los tres negativos permiten explicar el bloqueo antes de mostrar la seleccion.
SELECT CASE
    WHEN EXISTS (SELECT 1 FROM compras.requerimiento_autorizacion_notificacion WHERE id_requerimiento = p_req)
      OR EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional_historial h
                 WHERE h.id_requerimiento = p_req AND h.id_reclamo_prestacional = p_rp
                   AND h.adjudicacion_anterior ? 'notificacion_autorizacion')
      OR EXISTS (SELECT 1 FROM compras.orden_compra_reapertura a JOIN compras.orden_compra o
                       ON o.id_orden_compra = a.id_orden_compra
                 WHERE o.id_requerimiento = p_req AND a.id_reclamo_prestacional = p_rp
                   AND a.notificacion_autorizacion IS NOT NULL AND a.notificacion_autorizacion <> 'null'::jsonb) THEN -1
    WHEN EXISTS (SELECT 1 FROM compras.orden_compra WHERE id_requerimiento = p_req AND baja_fecha IS NULL) THEN -2
    WHEN compras.tiene_imputacion_financiera_rp(p_rp) THEN -3
    WHEN EXISTS (SELECT 1 FROM compras.requerimiento_detalle d WHERE d.id_requerimiento = p_req
                 AND d.baja_fecha IS NULL AND coalesce(d.id_prestador, 0) = 0)
        THEN compras.presupuesto_coincidente_rp(p_req, p_rp, p_sucursal_inicial)
END;
$estado$;

CREATE OR REPLACE FUNCTION compras.reparar_adjudicado_rp(
    p_req integer, p_rp integer, p_presupuesto integer, p_usuario varchar, p_sucursal_inicial varchar)
RETURNS integer LANGUAGE plpgsql AS $reparar$
DECLARE
    v_prestador integer;
    filas integer;
BEGIN
    IF p_presupuesto IS NULL OR p_presupuesto <= 0 OR nullif(btrim(p_usuario), '') IS NULL THEN
        RETURN 0;
    END IF;
    PERFORM compras.bloquear_requerimiento_reclamo_prestacional(p_req);
    PERFORM id_requerimiento FROM compras.requerimiento WHERE id_requerimiento = p_req FOR UPDATE;
    PERFORM id FROM autorizaciones.reclamos_prestacionales WHERE id = p_rp FOR UPDATE;
    PERFORM 1 FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento = p_req FOR UPDATE;
    PERFORM 1 FROM compras.requerimiento_detalle WHERE id_requerimiento = p_req ORDER BY id_detalle FOR UPDATE;
    PERFORM compras.bloquear_documentos_autorizacion(p_req);
    SELECT p.id_prestador INTO v_prestador
      FROM compras.requerimiento_presupuesto p JOIN public.prestador pr ON pr.id_prestador = p.id_prestador
     WHERE p.id_requerimiento = p_req AND p.id_requerimiento_presupuesto = p_presupuesto
       AND p.baja_fecha IS NULL AND p.tipo_documento = 1 FOR SHARE OF pr;
    IF v_prestador IS NULL OR compras.presupuesto_reparable_adjudicado_rp(p_req, p_rp, p_sucursal_inicial) IS DISTINCT FROM p_presupuesto THEN
        RETURN 0;
    END IF;
    UPDATE compras.requerimiento_detalle
       SET id_prestador = v_prestador, modi_usr = p_usuario, modi_fecha = now()
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL AND coalesce(id_prestador, 0) = 0;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$reparar$;

-- Una fuente comercial puede incorporarse sin volver a abrir la cotizacion del RP.
CREATE OR REPLACE FUNCTION compras.prestadores_recuperacion_presupuesto_rp(p_req integer, p_rp integer, p_sucursal_inicial varchar)
RETURNS TABLE(id_prestador integer, descripcion varchar) LANGUAGE sql STABLE AS $fuentes$
WITH expediente AS (
    SELECT r.id_requerimiento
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
), comprobantes AS (
    SELECT DISTINCT btrim(x.comprobante_cuit::text) AS cuit, btrim(x.comprobante_cuit_sucursal::text) AS sucursal
      FROM autorizaciones.reclamos_prestacionales_prestaciones x
     WHERE x.id_reclamo_prestacional=p_rp AND x.baja_fecha IS NULL
), del_rp AS (
    SELECT p.id_prestador
      FROM comprobantes c JOIN public.prestador p ON btrim(p.cuit::text)=c.cuit
     WHERE (SELECT count(*) FROM comprobantes)=1 AND nullif(c.cuit,'') IS NOT NULL
       AND nullif(c.sucursal,'') IS NOT NULL
       AND (c.sucursal=nullif(btrim(p.sucursal::text),'') OR
          (nullif(btrim(p.sucursal::text),'') IS NULL AND c.sucursal=p_sucursal_inicial
           AND p_sucursal_inicial ~ '^[0-9]+$' AND NOT EXISTS (SELECT 1 FROM public.prestador otro
                         WHERE otro.id_prestador<>p.id_prestador AND btrim(otro.cuit::text)=c.cuit)))
), candidatos AS (
    SELECT cp.id_prestador FROM compras.requerimiento_cotizacion_prestador cp
     WHERE cp.id_requerimiento=p_req AND cp.estado_envio IN ('ENVIADO','COTIZADO')
    UNION SELECT min(id_prestador) FROM del_rp HAVING count(*)=1
)
SELECT p.id_prestador, p.descripcion::varchar
  FROM candidatos c JOIN public.prestador p USING (id_prestador)
 WHERE EXISTS (SELECT 1 FROM expediente)
   AND NOT EXISTS (SELECT 1 FROM compras.requerimiento_presupuesto d WHERE d.id_requerimiento=p_req
                    AND d.tipo_documento=1 AND d.id_prestador=p.id_prestador AND d.baja_fecha IS NULL)
 ORDER BY p.descripcion,p.id_prestador;
$fuentes$;

-- 20261203_edicion_presupuesto_rp.sql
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

-- 20261204_consulta_estado_aviso.sql
ALTER TABLE compras.requerimiento_autorizacion_notificacion
    ADD COLUMN IF NOT EXISTS destinatarios text;

CREATE TABLE IF NOT EXISTS compras.aviso_autorizacion_rechazo_revisado (
    id_requerimiento integer NOT NULL REFERENCES compras.requerimiento(id_requerimiento),
    id_reclamo_prestacional integer NOT NULL,
    token varchar(36) NOT NULL,
    aviso jsonb NOT NULL,
    motivo varchar(500) NOT NULL,
    revision_usr varchar(255) NOT NULL,
    revision_fecha timestamp NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (id_requerimiento, token)
);

-- Mantiene la reserva unica y guarda las direcciones usadas al preparar el mensaje.
-- Los avisos anteriores conservan destinatarios NULL.
CREATE OR REPLACE FUNCTION compras.insertar_reserva_correo_autorizacion(
    p_requerimiento integer, p_token varchar, p_usuario varchar, p_destinatarios text
) RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    IF NULLIF(btrim(p_destinatarios), '') IS NULL THEN
        RAISE EXCEPTION 'Faltan los destinatarios del aviso de autorizacion.';
    END IF;

    filas := compras.insertar_reserva_correo_autorizacion(p_requerimiento, p_token, p_usuario);
    IF filas = 1 THEN
        UPDATE compras.requerimiento_autorizacion_notificacion
           SET destinatarios = p_destinatarios
         WHERE id_requerimiento = p_requerimiento AND token = p_token;
        IF NOT FOUND THEN
            RAISE EXCEPTION 'No se pudo confirmar la reserva de destinatarios.';
        END IF;
    END IF;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.consultar_aviso_autorizacion(p_requerimiento integer)
RETURNS TABLE (estado_envio varchar, resultado_smtp varchar, fecha_inicio text,
               fecha_resultado text, destinatarios text, version_rechazo text,
               revision_rp integer, revision_fecha text, revision_usr varchar, motivo varchar)
LANGUAGE sql STABLE STRICT AS $func$
    SELECT n.estado_envio, n.resultado_smtp, to_char(n.alta_fecha, 'DD/MM/YYYY HH24:MI:SS'),
           to_char(n.fecha_resultado, 'DD/MM/YYYY HH24:MI:SS'), n.destinatarios,
           CASE WHEN n.estado_envio = 'INCIERTO' AND n.resultado_smtp = 'RECHAZADO'
                     AND n.fecha_resultado IS NOT NULL THEN md5(n.token) END,
           h.id_reclamo_prestacional, to_char(h.revision_fecha, 'DD/MM/YYYY HH24:MI:SS'), h.revision_usr, h.motivo
      FROM (SELECT * FROM compras.requerimiento_autorizacion_notificacion
             WHERE id_requerimiento = p_requerimiento) n
      FULL JOIN (SELECT id_requerimiento, id_reclamo_prestacional, revision_fecha, revision_usr, motivo
                   FROM compras.aviso_autorizacion_rechazo_revisado
                  WHERE id_requerimiento = p_requerimiento
                  ORDER BY revision_fecha DESC, token DESC LIMIT 1) h ON h.id_requerimiento = n.id_requerimiento;
$func$;

-- Libera exclusivamente el rechazo total que ABM acaba de revisar en pantalla.
CREATE OR REPLACE FUNCTION compras.habilitar_reintento_aviso_rechazado(
    p_req integer, p_version varchar, p_motivo varchar, p_usuario varchar
) RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    rp integer;
    intento compras.requerimiento_autorizacion_notificacion%ROWTYPE;
BEGIN
    IF p_version IS NULL OR p_version !~ '^[a-f0-9]{32}$'
            OR coalesce(length(btrim(p_motivo)), 0) NOT BETWEEN 1 AND 500
            OR coalesce(length(btrim(p_usuario)), 0) NOT BETWEEN 1 AND 255 THEN
        RETURN 0;
    END IF;

    PERFORM compras.bloquear_requerimiento_reclamo_prestacional(p_req);
    SELECT v.id_reclamo_prestacional INTO rp
      FROM compras.requerimiento r
      JOIN compras.listar_estados_requerimiento() e ON e.id = r.estado
      JOIN compras.requerimiento_reclamo_prestacional v ON v.id_requerimiento = r.id_requerimiento
      JOIN autorizaciones.reclamos_prestacionales recl ON recl.id = v.id_reclamo_prestacional
     WHERE r.id_requerimiento = p_req AND r.baja_fecha IS NULL AND e.descripcion = 'PARA AUTORIZAR'
       AND v.estado = 'VINCULADO' AND v.baja_fecha IS NULL AND recl.baja_fecha IS NULL
     FOR UPDATE OF r;
    IF NOT FOUND THEN RETURN 0; END IF;

    SELECT * INTO intento FROM compras.requerimiento_autorizacion_notificacion
     WHERE id_requerimiento = p_req AND estado_envio = 'INCIERTO'
       AND resultado_smtp = 'RECHAZADO' AND fecha_resultado IS NOT NULL
       AND md5(token) = p_version FOR UPDATE;
    IF NOT FOUND THEN RETURN 0; END IF;

    INSERT INTO compras.aviso_autorizacion_rechazo_revisado
        (id_requerimiento, id_reclamo_prestacional, token, aviso, motivo, revision_usr)
    VALUES (p_req, rp, intento.token, to_jsonb(intento), btrim(p_motivo), btrim(p_usuario));
    DELETE FROM compras.requerimiento_autorizacion_notificacion
     WHERE id_requerimiento = p_req AND token = intento.token;
    IF NOT FOUND THEN RAISE EXCEPTION 'No se pudo archivar el rechazo.'; END IF;
    RETURN 1;
END;
$func$;

-- 20261204_reabrir_cotizacion_sin_rp.sql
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

-- 20261204_comparar_readjudicacion.sql
CREATE OR REPLACE FUNCTION compras.listar_adjudicacion_anterior(p_req integer)
RETURNS TABLE(id_detalle integer, id_prestador integer, origen text, cantidad numeric,
              unitario numeric, subtotal numeric, omitido boolean)
LANGUAGE sql STABLE STRICT AS $comparar$
    WITH vigentes AS (
        SELECT d.id_detalle, d.id_prestador, d.cantidad::numeric,
               d.precio_unitario_estimado AS unitario, d.precio_total_estimado AS subtotal,
               d.baja_por_adjudicacion IS TRUE AS omitido
          FROM compras.requerimiento_detalle d
         WHERE d.id_requerimiento = p_req AND (d.baja_fecha IS NULL OR d.baja_por_adjudicacion IS TRUE)
    ), ciclos AS (
        SELECT h.fecha, h.transaccion_id, 'reapertura de cotización'::text AS origen,
               h.adjudicacion_anterior AS detalles, NULL::integer AS orden, NULL::integer AS prestador
          FROM compras.requerimiento_reapertura_cotizacion h WHERE h.id_requerimiento = p_req
        UNION ALL
        SELECT h.reapertura_fecha, h.transaccion_id, 'baja de RP', h.adjudicacion_anterior->'detalles', NULL, NULL
          FROM compras.requerimiento_reclamo_prestacional_historial h
         WHERE h.id_requerimiento = p_req AND NOT EXISTS (
             SELECT 1 FROM compras.orden_compra_reapertura oc
              WHERE oc.id_reclamo_prestacional = h.id_reclamo_prestacional AND oc.transaccion_id = h.transaccion_id)
        UNION ALL
        SELECT o.baja_fecha, h.transaccion_id,
               CASE WHEN rp.id_reclamo_prestacional IS NULL THEN 'orden de compra' ELSE 'baja de OC y RP' END,
               rp.adjudicacion_anterior->'detalles', o.id_orden_compra, p.id_prestador
          FROM compras.orden_compra o JOIN compras.orden_compra_reapertura h USING (id_orden_compra)
          LEFT JOIN compras.requerimiento_reclamo_prestacional_historial rp
               ON rp.id_requerimiento = o.id_requerimiento AND rp.id_reclamo_prestacional = h.id_reclamo_prestacional
              AND rp.transaccion_id = h.transaccion_id
          LEFT JOIN compras.requerimiento_presupuesto p ON p.id_requerimiento_presupuesto = o.id_presupuesto
               AND p.id_requerimiento = o.id_requerimiento
         WHERE o.id_requerimiento = p_req AND o.baja_fecha IS NOT NULL
    ), ultimo AS (
        SELECT * FROM ciclos WHERE NOT EXISTS (SELECT 1 FROM vigentes WHERE id_prestador IS NOT NULL)
         ORDER BY fecha DESC, transaccion_id DESC LIMIT 1
    ), anterior AS (
        SELECT v.id_detalle, v.id_prestador, 'vigente'::text AS origen, v.cantidad, v.unitario, v.subtotal, v.omitido
          FROM vigentes v
         WHERE EXISTS (
                    SELECT 1 FROM vigentes WHERE id_prestador IS NOT NULL)
        UNION ALL
        SELECT (d->>'id_detalle')::integer, (d->>'id_prestador')::integer, u.origen,
               coalesce((d->>'cantidad')::numeric, CASE
                   WHEN u.prestador = (d->>'id_prestador')::integer AND od.precio_unitario > 0
                        AND od.precio_unitario = (d->>'precio_unitario_estimado')::numeric
                        AND od.cantidad * od.precio_unitario = (d->>'precio_total_estimado')::numeric
                   THEN od.cantidad END),
               (d->>'precio_unitario_estimado')::numeric, (d->>'precio_total_estimado')::numeric,
               (d->>'baja_por_adjudicacion')::boolean IS TRUE
          FROM ultimo u CROSS JOIN LATERAL jsonb_array_elements(
               CASE WHEN jsonb_typeof(u.detalles) = 'array' THEN u.detalles ELSE '[]'::jsonb END) d
          LEFT JOIN compras.orden_compra_detalle od ON od.id_orden_compra = u.orden
               AND od.id_requerimiento_detalle = (d->>'id_detalle')::integer
        UNION ALL
        SELECT d.id_requerimiento_detalle, u.prestador, u.origen, d.cantidad, d.precio_unitario,
               round(d.cantidad * d.precio_unitario, 2), false
          FROM ultimo u JOIN compras.orden_compra_detalle d ON d.id_orden_compra = u.orden
         WHERE u.origen = 'orden de compra'
    ), ganador AS (
        SELECT min(a.id_prestador) AS id FROM anterior a WHERE NOT a.omitido
        HAVING count(DISTINCT a.id_prestador) = 1 AND min(a.id_prestador) > 0
           AND count(a.id_prestador) = count(*)
    )
    SELECT a.id_detalle, g.id, a.origen, a.cantidad, a.unitario, a.subtotal, a.omitido
      FROM anterior a CROSS JOIN ganador g
     WHERE NOT EXISTS (SELECT 1 FROM anterior GROUP BY id_detalle HAVING count(*) > 1)
     ORDER BY a.id_detalle;
$comparar$;

-- 20261204_incorporar_prestador.sql
ALTER TABLE compras.requerimiento_cotizacion_prestador
    ADD COLUMN IF NOT EXISTS fecha_incorporacion_manual timestamp without time zone,
    ADD COLUMN IF NOT EXISTS motivo_incorporacion_manual varchar(250);

-- Los CHECK legacy reservan la fecha de envio para ENVIADO/COTIZADO.
-- Mantenerlos completos para todas las filas de correo. Las filas externas
-- tienen su propio contrato de estado, origen, fecha e intentos.
DO $ajustar$
DECLARE
    restriccion record;
    tabla regclass := 'compras.requerimiento_cotizacion_prestador'::regclass;
    columnas smallint[];
    estado smallint;
BEGIN
    SELECT attnum INTO STRICT estado FROM pg_attribute WHERE attrelid=tabla AND attname='estado_envio';
    SELECT array_agg(attnum) INTO columnas FROM pg_attribute WHERE attrelid=tabla
        AND attname IN ('estado_envio','fecha_envio','email_destino','fecha_ultimo_intento','intentos','ultimo_error');
    FOR restriccion IN
        SELECT conname, pg_get_expr(conbin,conrelid) AS expresion, convalidated
          FROM pg_constraint WHERE conrelid=tabla AND contype='c'
            AND estado=ANY(conkey) AND conkey <@ columnas
    LOOP
        EXECUTE format('ALTER TABLE %s DROP CONSTRAINT %I',tabla,restriccion.conname);
        EXECUTE format('ALTER TABLE %s ADD CONSTRAINT %I CHECK (fecha_incorporacion_manual IS NOT NULL OR (%s)) %s',
            tabla,restriccion.conname,restriccion.expresion,CASE WHEN restriccion.convalidated THEN '' ELSE 'NOT VALID' END);
    END LOOP;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid=tabla AND conname='ck_cotizacion_origen_manual') THEN
        ALTER TABLE compras.requerimiento_cotizacion_prestador ADD CONSTRAINT ck_cotizacion_origen_manual CHECK (
            (fecha_incorporacion_manual IS NULL AND motivo_incorporacion_manual IS NULL AND estado_envio <> 'INCORPORADO')
            OR (fecha_incorporacion_manual IS NOT NULL AND motivo_incorporacion_manual IS NOT NULL
                AND length(btrim(motivo_incorporacion_manual)) > 0 AND estado_envio IN ('INCORPORADO','COTIZADO')
                AND intentos=0 AND email_destino IS NULL AND fecha_envio IS NULL
                AND fecha_ultimo_intento IS NULL AND ultimo_error IS NULL)
        );
    END IF;
END;
$ajustar$;

CREATE OR REPLACE FUNCTION compras.cotizacion_prestadores_con_origen(p_req integer)
RETURNS TABLE(id_prestador integer, descripcion varchar, cuit varchar, email varchar,
    id_tipo_prestador integer,tipo_prestador varchar,baja_fecha timestamp,solicitar_cotizacion boolean,
    estado_envio varchar,email_destino varchar,incorporacion_manual boolean)
LANGUAGE sql STABLE AS $origen$
    SELECT n.id_prestador::integer,n.descripcion::varchar,n.cuit::varchar,n.email::varchar,
           n.id_tipo_prestador::integer,n.tipo_prestador::varchar,n.baja_fecha::timestamp,n.solicitar_cotizacion::boolean,
           n.estado_envio::varchar,n.email_destino::varchar,c.fecha_incorporacion_manual IS NOT NULL
      FROM compras.cotizacion_prestadores_notificados(p_req) n
      JOIN compras.requerimiento_cotizacion_prestador c
        ON c.id_requerimiento=p_req AND c.id_prestador=n.id_prestador
     ORDER BY n.descripcion,n.cuit,n.id_prestador;
$origen$;

CREATE OR REPLACE FUNCTION compras.buscar_prestador_incorporacion(p_busqueda varchar)
RETURNS TABLE(id_prestador integer, descripcion varchar, cuit varchar, sucursal varchar)
LANGUAGE sql STABLE AS $buscar$
    SELECT p.id_prestador::integer, p.descripcion::varchar, p.cuit::varchar, p.sucursal::varchar
      FROM public.prestador p
     WHERE p.baja_fecha IS NULL AND length(btrim(p_busqueda)) BETWEEN 1 AND 100
       AND (p.id_prestador::text=btrim(p_busqueda)
            OR (btrim(p_busqueda) ~ '^[0-9 -]+$'
                AND regexp_replace(p.cuit,'[^0-9]','','g')=regexp_replace(p_busqueda,'[^0-9]','','g'))
            OR strpos(lower(p.descripcion),lower(btrim(p_busqueda)))>0)
     ORDER BY p.descripcion,p.sucursal,p.id_prestador LIMIT 51;
$buscar$;

-- La compatibilidad se resuelve en el Helper con los rubros y la excepcion
-- del expediente. Fijar esas fuentes hasta que se registre la oferta o la reserva.
CREATE OR REPLACE FUNCTION compras.bloquear_padron_incorporacion(
    p_req integer,p_prestador integer,p_estado_cotizar integer)
RETURNS boolean LANGUAGE plpgsql VOLATILE AS $bloquear$
BEGIN
    PERFORM 1 FROM compras.requerimiento r WHERE r.id_requerimiento=p_req
        AND r.baja_fecha IS NULL AND r.estado=p_estado_cotizar FOR UPDATE;
    IF NOT FOUND OR p_estado_cotizar NOT IN (1,2,3,4,5,6,7) THEN RETURN false; END IF;
    PERFORM 1 FROM public.prestador WHERE id_prestador=p_prestador AND baja_fecha IS NULL FOR SHARE;
    IF NOT FOUND THEN RETURN false; END IF;
    PERFORM 1 FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req AND d.baja_fecha IS NULL
        ORDER BY d.id_tipo_prestacion,d.ctid FOR SHARE;
    PERFORM 1 FROM compras.tipo_prestacion t WHERE EXISTS (
        SELECT 1 FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req
            AND d.baja_fecha IS NULL AND d.id_tipo_prestacion=t.id_tipo_prestacion)
        ORDER BY t.id_tipo_prestacion FOR SHARE;
    PERFORM 1 FROM public.prestador_rubro pr WHERE pr.id_prestador=p_prestador ORDER BY pr.rubro,pr.ctid FOR SHARE;
    PERFORM 1 FROM public.system_config WHERE id='COMPRAS_EXCEPCIONES_PRESTADOR_REQUERIMIENTO' FOR SHARE;
    RETURN true;
END;
$bloquear$;

-- El ABM autoriza la ficha, aun cuando existan otras sucursales con el mismo CUIT.
CREATE TABLE IF NOT EXISTS compras.requerimiento_excepcion_rubro (
    id_requerimiento integer NOT NULL REFERENCES compras.requerimiento(id_requerimiento),
    id_prestador integer NOT NULL REFERENCES public.prestador(id_prestador),
    fecha timestamp without time zone NOT NULL DEFAULT clock_timestamp(),
    usuario varchar(100) NOT NULL CHECK (length(btrim(usuario)) > 0),
    motivo varchar(250) NOT NULL CHECK (length(btrim(motivo)) > 0),
    PRIMARY KEY(id_requerimiento,id_prestador)
);

CREATE OR REPLACE FUNCTION compras.tiene_excepcion_rubro_cotizacion(p_req integer,p_prestador integer)
RETURNS boolean LANGUAGE sql STABLE AS $tiene$
    SELECT EXISTS (SELECT 1 FROM compras.requerimiento_excepcion_rubro e
                   WHERE e.id_requerimiento=p_req AND e.id_prestador=p_prestador);
$tiene$;

CREATE OR REPLACE FUNCTION compras.listar_excepciones_rubro_cotizacion(p_req integer)
RETURNS TABLE(id_prestador integer,descripcion varchar,fecha timestamp,usuario varchar,motivo varchar)
LANGUAGE sql STABLE AS $lista$
    SELECT e.id_prestador,p.descripcion::varchar,e.fecha,e.usuario,e.motivo
      FROM compras.requerimiento_excepcion_rubro e JOIN public.prestador p ON p.id_prestador=e.id_prestador
     WHERE e.id_requerimiento=p_req ORDER BY e.fecha,e.id_prestador;
$lista$;

CREATE OR REPLACE FUNCTION compras.registrar_excepcion_rubro_cotizacion(
    p_req integer,p_prestador integer,p_motivo varchar,p_usuario varchar,p_estado integer)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $excepcion$
DECLARE
    filas integer;
BEGIN
    IF nullif(btrim(p_motivo),'') IS NULL OR length(btrim(p_motivo)) > 250
        OR nullif(btrim(p_usuario),'') IS NULL OR length(btrim(p_usuario)) > 100 THEN RETURN -1; END IF;
    IF NOT compras.bloquear_padron_incorporacion(p_req,p_prestador,p_estado) THEN RETURN -1; END IF;
    IF NOT EXISTS (SELECT 1 FROM public.prestador p WHERE p.id_prestador=p_prestador
                     AND p.baja_fecha IS NULL AND p.solicitar_cotizacion IS TRUE) THEN RETURN -1; END IF;
    INSERT INTO compras.requerimiento_excepcion_rubro(id_requerimiento,id_prestador,usuario,motivo)
    VALUES (p_req,p_prestador,btrim(p_usuario),btrim(p_motivo)) ON CONFLICT (id_requerimiento,id_prestador) DO NOTHING;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$excepcion$;

CREATE OR REPLACE FUNCTION compras.incorporar_prestador_cotizacion(
    p_req integer,p_prestador integer,p_motivo varchar,p_usuario varchar,p_estado_cotizar integer)
RETURNS integer LANGUAGE plpgsql AS $incorporar$
DECLARE
    actual varchar;
BEGIN
    IF p_usuario IS NULL OR length(btrim(p_usuario)) NOT BETWEEN 1 AND 100
       OR p_motivo IS NULL OR length(btrim(p_motivo)) NOT BETWEEN 1 AND 250 THEN RETURN -1; END IF;
    IF NOT compras.bloquear_padron_incorporacion(p_req,p_prestador,p_estado_cotizar) THEN RETURN -1; END IF;
    SELECT estado_envio INTO actual FROM compras.requerimiento_cotizacion_prestador
     WHERE id_requerimiento=p_req AND id_prestador=p_prestador FOR UPDATE;
    IF FOUND THEN
        IF actual IN ('INCORPORADO','COTIZADO','ENVIADO') THEN RETURN 0; END IF;
        RETURN -2;
    END IF;
    INSERT INTO compras.requerimiento_cotizacion_prestador
        (id_requerimiento,id_prestador,estado_envio,intentos,fecha_incorporacion_manual,motivo_incorporacion_manual,alta_usr)
    VALUES (p_req,p_prestador,'INCORPORADO',0,localtimestamp,btrim(p_motivo),btrim(p_usuario));
    RETURN 1;
END;
$incorporar$;

-- El retiro de la ultima oferta restablece el origen anterior.
CREATE OR REPLACE FUNCTION compras.actualizar_estado_prestador_cotizacion(
    p_estado_nuevo varchar,p_usuario varchar,p_requerimiento integer,p_prestador integer,p_estado_anterior varchar)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $estado$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_cotizacion_prestador
       SET estado_envio=CASE WHEN fecha_incorporacion_manual IS NOT NULL AND p_estado_nuevo='ENVIADO'
                             THEN 'INCORPORADO' ELSE p_estado_nuevo END,
           modi_fecha=now(),modi_usr=p_usuario
     WHERE id_requerimiento=p_requerimiento AND id_prestador=p_prestador AND estado_envio=p_estado_anterior;
    GET DIAGNOSTICS filas=ROW_COUNT;
    RETURN filas;
END;
$estado$;

-- 20261204_sustitucion_item.sql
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

-- 20261204_bajas_manuales_renglon.sql
-- Recuperacion pre-RP de un renglon comercial dado de baja por el operador.
CREATE OR REPLACE FUNCTION compras.renglones_baja_manual(p_req integer, p_detalle integer)
RETURNS TABLE(id_detalle integer, id_prestacion integer, id_tipo_prestacion integer,
    id_tipo_nomenclador integer, codigo varchar, descripcion varchar, cantidad integer, observaciones varchar)
LANGUAGE plpgsql VOLATILE AS $renglon$
BEGIN
    IF p_detalle IS NOT NULL THEN
        PERFORM 1 FROM compras.requerimiento_detalle d
         WHERE d.id_requerimiento=p_req AND d.id_detalle=p_detalle FOR UPDATE;
    END IF;
    RETURN QUERY SELECT b.id_detalle,b.id_prestacion,b.id_tipo_prestacion::integer,b.id_tipo_nomenclador,
           b.codigo_nomenclador::varchar,b.descripcion_nomenclador::varchar,b.cantidad,b.observaciones::varchar
      FROM compras.requerimiento_detalle b
     WHERE b.id_requerimiento=p_req AND (p_detalle IS NULL OR b.id_detalle=p_detalle)
       AND b.baja_fecha IS NOT NULL AND b.baja_por_adjudicacion IS NOT TRUE
       AND b.tipo_item='NOMENCLADOR' AND b.id_prestacion > 0 AND b.cantidad > 0
       AND NOT EXISTS (SELECT 1 FROM compras.requerimiento_detalle_sustitucion s
                        WHERE s.id_requerimiento=p_req AND s.id_detalle_anterior=b.id_detalle)
       AND NOT EXISTS (SELECT 1 FROM compras.requerimiento_detalle a WHERE a.id_requerimiento=p_req
                       AND a.id_prestacion=b.id_prestacion AND a.baja_fecha IS NULL)
     ORDER BY b.baja_fecha DESC,b.id_detalle DESC;
END;
$renglon$;

-- 20261204_orden_compra_externa.sql
SET LOCAL lock_timeout = '5s';

CREATE TABLE IF NOT EXISTS compras.orden_compra_externa (
    numero_externo integer PRIMARY KEY CHECK (numero_externo > 0),
    id_orden_compra integer NOT NULL UNIQUE REFERENCES compras.orden_compra(id_orden_compra),
    id_reclamo_prestacional integer NOT NULL REFERENCES autorizaciones.reclamos_prestacionales(id),
    documento_origen varchar(500) NOT NULL CHECK (btrim(documento_origen) <> ''),
    huella char(64) NOT NULL,
    motivo_revision varchar(800),
    alta_fecha timestamp NOT NULL DEFAULT LOCALTIMESTAMP,
    alta_usr varchar(100) NOT NULL CHECK (btrim(alta_usr) <> '')
);

CREATE OR REPLACE FUNCTION compras.consultar_orden_externa(p_numero integer, p_huella varchar)
RETURNS integer LANGUAGE plpgsql AS $$
DECLARE nro integer;
BEGIN
    PERFORM pg_advisory_xact_lock(hashtext('compras.orden_compra_externa'), p_numero);
    SELECT CASE WHEN e.huella <> p_huella THEN -1 WHEN o.baja_fecha IS NOT NULL THEN -2
                ELSE e.id_orden_compra END INTO nro
      FROM compras.orden_compra_externa e JOIN compras.orden_compra o USING (id_orden_compra)
     WHERE e.numero_externo = p_numero;
    RETURN coalesce(nro,0);
END;
$$;

CREATE OR REPLACE FUNCTION compras.renglones_rp_orden_externa(p_req integer, p_rp integer, p_prestador integer)
RETURNS TABLE(nomenclador integer, medicamento integer, cantidad numeric, unitario numeric, misma_ficha boolean)
LANGUAGE sql VOLATILE AS $$
    SELECT coalesce(x.id_prestacion,0)::integer, coalesce(x.id_medicamento,0)::integer,
           x.cantidad::numeric, x.importe::numeric,
           regexp_replace(btrim(x.comprobante_cuit::text),'-','','g') = regexp_replace(btrim(p.cuit::text),'-','','g')
           AND nullif(btrim(x.comprobante_cuit_sucursal::text),'') IS NOT NULL
           AND (btrim(x.comprobante_cuit_sucursal::text) = nullif(btrim(p.sucursal::text),'')
                OR (nullif(btrim(p.sucursal::text),'') IS NULL
                    AND NOT EXISTS (SELECT 1 FROM public.prestador otro
                        WHERE otro.id_prestador <> p.id_prestador AND otro.baja_fecha IS NULL
                          AND regexp_replace(btrim(otro.cuit::text),'-','','g') = regexp_replace(btrim(p.cuit::text),'-','','g'))))
      FROM compras.requerimiento_reclamo_prestacional v
      JOIN autorizaciones.reclamos_prestacionales rp ON rp.id=v.id_reclamo_prestacional
      JOIN autorizaciones.reclamos_prestacionales_prestaciones x ON x.id_reclamo_prestacional=rp.id
      JOIN public.prestador p ON p.id_prestador=p_prestador
     WHERE v.id_requerimiento=p_req AND v.estado='VINCULADO' AND v.baja_fecha IS NULL
       AND rp.id=p_rp AND rp.baja_fecha IS NULL AND x.baja_fecha IS NULL
     ORDER BY x.id FOR SHARE OF x, p;
$$;

-- Una preparacion conserva el original revisado y pertenece a un ciclo de RP.
-- Un retiro libera el numero. Las versiones retiradas o registradas siguen consultables.
CREATE TABLE IF NOT EXISTS compras.orden_compra_externa_preparacion (
    id_preparacion bigserial PRIMARY KEY,
    id_requerimiento integer NOT NULL REFERENCES compras.requerimiento(id_requerimiento),
    numero_externo integer NOT NULL CHECK (numero_externo > 0),
    id_rp integer NOT NULL REFERENCES autorizaciones.reclamos_prestacionales(id),
    fecha_original date NOT NULL,
    documento_origen varchar(500) NOT NULL CHECK (btrim(documento_origen) <> ''),
    huella varchar(64) NOT NULL CHECK (huella ~ '^[0-9a-f]{64}$'),
    condiciones varchar(64) NOT NULL CHECK (condiciones ~ '^[0-9a-f]{64}$'),
    seguimiento text NOT NULL CHECK (btrim(seguimiento) <> ''),
    renglones text NOT NULL CHECK (btrim(renglones) <> ''),
    total numeric(18,2) NOT NULL CHECK (total >= 0 AND total <> 'NaN'::numeric),
    carpeta_original bigint NOT NULL CHECK (carpeta_original >= 0),
    nombre_interno varchar(255) NOT NULL CHECK (btrim(nombre_interno) <> ''),
    version_original varchar(75) NOT NULL CHECK (btrim(version_original) <> ''),
    usuario varchar(100) NOT NULL CHECK (btrim(usuario) <> ''),
    fecha_preparacion timestamp NOT NULL DEFAULT clock_timestamp(),
    motivo_revision varchar(800),
    estado_preparacion varchar(12) NOT NULL DEFAULT 'PENDIENTE'
        CHECK (estado_preparacion IN ('PENDIENTE','CONFIRMADA','RETIRADA','REGISTRADA')),
    confirmado_usr varchar(100),
    confirmado_fecha timestamp,
    retirado_usr varchar(100),
    retirado_fecha timestamp,
    motivo_retiro varchar(800),
    registrado_usr varchar(100),
    registrado_fecha timestamp
);
CREATE UNIQUE INDEX IF NOT EXISTS oc_externa_preparacion_req_activa
    ON compras.orden_compra_externa_preparacion(id_requerimiento)
    WHERE estado_preparacion IN ('PENDIENTE','CONFIRMADA');
CREATE UNIQUE INDEX IF NOT EXISTS oc_externa_preparacion_num_activa
    ON compras.orden_compra_externa_preparacion(numero_externo)
    WHERE estado_preparacion IN ('PENDIENTE','CONFIRMADA');
CREATE INDEX IF NOT EXISTS oc_externa_preparacion_ciclo
    ON compras.orden_compra_externa_preparacion(id_requerimiento, id_rp, id_preparacion);

CREATE OR REPLACE FUNCTION compras.consultar_preparacion_orden_externa(p_req integer, p_num integer)
RETURNS SETOF compras.orden_compra_externa_preparacion LANGUAGE sql STABLE AS $$
    SELECT p.* FROM compras.orden_compra_externa_preparacion p
     WHERE (p_req > 0 OR p_num > 0) AND p_req >= 0 AND p_num >= 0
       AND (p_req = 0 OR p.id_requerimiento = p_req)
       AND ((p.estado_preparacion IN ('PENDIENTE','CONFIRMADA')
                AND (p.numero_externo = p_num OR p_num = 0 OR p_req > 0))
            OR (p.estado_preparacion = 'RETIRADA' AND p_req > 0 AND p_num > 0
                AND EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional v
                    JOIN autorizaciones.reclamos_prestacionales rp ON rp.id = v.id_reclamo_prestacional
                    WHERE v.id_requerimiento = p_req AND rp.id = p.id_rp AND rp.baja_fecha IS NULL
                      AND v.estado = 'VINCULADO' AND v.baja_fecha IS NULL)
                AND NOT EXISTS (SELECT 1 FROM compras.orden_compra_externa e JOIN compras.orden_compra o USING (id_orden_compra)
                    WHERE o.id_requerimiento = p_req AND e.id_reclamo_prestacional = p.id_rp)))
     ORDER BY (p.estado_preparacion <> 'RETIRADA') DESC, p.id_preparacion DESC LIMIT 1;
$$;

CREATE OR REPLACE FUNCTION compras.preparar_orden_externa(
    p_req integer, p_num integer, p_rp integer, p_fecha date, p_doc varchar, p_huella varchar, p_condiciones varchar,
    p_seguimiento text, p_renglones text, p_total numeric, p_carpeta bigint, p_nombre varchar, p_version varchar,
    p_usuario varchar, p_motivo varchar)
RETURNS bigint LANGUAGE plpgsql VOLATILE AS $$
DECLARE
    vigente compras.orden_compra_externa_preparacion%ROWTYPE;
    estado_req integer;
    nueva bigint;
BEGIN
    IF p_req IS NULL OR p_req <= 0 OR p_num IS NULL OR p_num <= 0 OR p_rp IS NULL OR p_rp <= 0
       OR nullif(btrim(p_usuario),'') IS NULL THEN RETURN 0; END IF;
    -- Mismo orden que el importador: primero el numero externo, despues el expediente y su RP.
    PERFORM pg_advisory_xact_lock(hashtext('compras.orden_compra_externa'), p_num);
    PERFORM compras.bloquear_requerimiento_y_detalles(p_req);
    SELECT estado INTO estado_req FROM compras.requerimiento WHERE id_requerimiento = p_req AND baja_fecha IS NULL;
    IF NOT FOUND OR estado_req NOT IN (4,6,7) OR NOT EXISTS (
        SELECT 1 FROM compras.requerimiento_reclamo_prestacional v JOIN autorizaciones.reclamos_prestacionales rp
          ON rp.id = v.id_reclamo_prestacional WHERE v.id_requerimiento = p_req AND rp.id = p_rp
         AND v.estado = 'VINCULADO' AND v.baja_fecha IS NULL AND rp.baja_fecha IS NULL)
       OR EXISTS (SELECT 1 FROM compras.orden_compra_externa WHERE numero_externo = p_num)
       OR EXISTS (SELECT 1 FROM compras.orden_compra WHERE id_requerimiento = p_req AND baja_fecha IS NULL)
       THEN RETURN 0; END IF;

    SELECT * INTO vigente FROM compras.orden_compra_externa_preparacion
     WHERE id_requerimiento = p_req AND estado_preparacion IN ('PENDIENTE','CONFIRMADA') FOR UPDATE;
    IF FOUND THEN
        IF vigente.numero_externo = p_num AND vigente.id_rp = p_rp AND vigente.huella = p_huella
           AND vigente.condiciones = p_condiciones AND vigente.fecha_original = p_fecha
           AND vigente.carpeta_original = p_carpeta AND vigente.nombre_interno = p_nombre
           AND vigente.version_original = p_version AND vigente.total = p_total
           AND vigente.seguimiento = p_seguimiento AND vigente.renglones = p_renglones
           AND vigente.documento_origen = p_doc THEN RETURN vigente.id_preparacion; END IF;
        RETURN 0;
    END IF;
    IF EXISTS (SELECT 1 FROM compras.orden_compra_externa_preparacion WHERE numero_externo = p_num
               AND estado_preparacion IN ('PENDIENTE','CONFIRMADA'))
       OR (estado_req = 7 AND NOT EXISTS (SELECT 1 FROM compras.orden_compra_externa_preparacion
                   WHERE id_requerimiento = p_req AND id_rp = p_rp AND estado_preparacion = 'RETIRADA'))
       THEN RETURN 0; END IF;

    INSERT INTO compras.orden_compra_externa_preparacion(id_requerimiento, numero_externo, id_rp, fecha_original,
        documento_origen, huella, condiciones, seguimiento, renglones, total, carpeta_original, nombre_interno,
        version_original, usuario, motivo_revision)
    VALUES (p_req,p_num,p_rp,p_fecha,p_doc,p_huella,p_condiciones,p_seguimiento,p_renglones,p_total,p_carpeta,
            p_nombre,p_version,btrim(p_usuario),nullif(btrim(p_motivo),''))
    RETURNING id_preparacion INTO nueva;
    RETURN nueva;
END;
$$;

CREATE OR REPLACE FUNCTION compras.cambiar_preparacion_orden_externa(
    p_id bigint, p_req integer, p_operacion varchar, p_huella varchar, p_condiciones varchar, p_usuario varchar, p_motivo varchar)
RETURNS bigint LANGUAGE plpgsql VOLATILE AS $$
DECLARE
    v compras.orden_compra_externa_preparacion%ROWTYPE;
    numero integer;
BEGIN
    IF p_operacion IS NULL OR p_operacion NOT IN ('CONFIRMAR','RETIRAR','REGISTRAR')
       OR nullif(btrim(p_usuario),'') IS NULL THEN RETURN 0; END IF;
    SELECT numero_externo INTO numero FROM compras.orden_compra_externa_preparacion
     WHERE id_preparacion = p_id AND id_requerimiento = p_req;
    IF NOT FOUND THEN RETURN 0; END IF;
    PERFORM pg_advisory_xact_lock(hashtext('compras.orden_compra_externa'), numero);
    PERFORM compras.bloquear_requerimiento_y_detalles(p_req);
    SELECT * INTO STRICT v FROM compras.orden_compra_externa_preparacion WHERE id_preparacion = p_id FOR UPDATE;
    IF v.huella IS DISTINCT FROM p_huella OR v.condiciones IS DISTINCT FROM p_condiciones THEN RETURN 0; END IF;

    IF p_operacion = 'RETIRAR' THEN
        IF nullif(btrim(p_motivo),'') IS NULL OR length(p_motivo) > 800 THEN RETURN 0; END IF;
        IF v.estado_preparacion = 'RETIRADA' AND v.motivo_retiro = btrim(p_motivo) THEN RETURN p_id; END IF;
        IF v.estado_preparacion NOT IN ('PENDIENTE','CONFIRMADA') THEN RETURN 0; END IF;
        UPDATE compras.orden_compra_externa_preparacion SET estado_preparacion = 'RETIRADA',
               retirado_usr = btrim(p_usuario), retirado_fecha = clock_timestamp(), motivo_retiro = btrim(p_motivo)
         WHERE id_preparacion = p_id;
        RETURN p_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional rr
        JOIN autorizaciones.reclamos_prestacionales rp ON rp.id = rr.id_reclamo_prestacional
        WHERE rr.id_requerimiento = p_req AND rp.id = v.id_rp AND rr.estado = 'VINCULADO'
          AND rr.baja_fecha IS NULL AND rp.baja_fecha IS NULL) THEN RETURN 0; END IF;

    IF p_operacion = 'CONFIRMAR' THEN
        IF NOT EXISTS (SELECT 1 FROM compras.requerimiento WHERE id_requerimiento = p_req AND estado = 7
                       AND baja_fecha IS NULL) THEN RETURN 0; END IF;
        IF v.estado_preparacion = 'CONFIRMADA' THEN RETURN p_id; END IF;
        IF v.estado_preparacion <> 'PENDIENTE' THEN RETURN 0; END IF;
        UPDATE compras.orden_compra_externa_preparacion SET estado_preparacion = 'CONFIRMADA',
               confirmado_usr = btrim(p_usuario), confirmado_fecha = clock_timestamp() WHERE id_preparacion = p_id;
    ELSE
        IF NOT EXISTS (SELECT 1 FROM compras.orden_compra_externa e JOIN compras.orden_compra o USING (id_orden_compra)
             WHERE e.numero_externo = numero AND o.id_requerimiento = p_req AND o.baja_fecha IS NULL
               AND e.id_reclamo_prestacional = v.id_rp AND e.huella = v.huella
               AND e.documento_origen = v.documento_origen) THEN RETURN 0; END IF;
        IF v.estado_preparacion = 'REGISTRADA' THEN RETURN p_id; END IF;
        IF v.estado_preparacion <> 'CONFIRMADA' THEN RETURN 0; END IF;
        UPDATE compras.orden_compra_externa_preparacion SET estado_preparacion = 'REGISTRADA',
               registrado_usr = btrim(p_usuario), registrado_fecha = clock_timestamp() WHERE id_preparacion = p_id;
    END IF;
    RETURN p_id;
END;
$$;

-- Una confirmacion del original pertenece a la adjudicacion revisada, aunque A vuelva a ganar despues.
CREATE OR REPLACE FUNCTION compras.retirar_preparacion_por_cambio_adjudicado(
    p_req integer, p_rp integer, p_usuario varchar, p_motivo varchar)
RETURNS bigint LANGUAGE plpgsql VOLATILE AS $retiro$
DECLARE
    retirada bigint;
BEGIN
    IF coalesce(p_rp,0) = 0 THEN RETURN 0; END IF;
    IF p_req IS NULL OR p_req <= 0 OR p_rp < 0 OR nullif(btrim(p_usuario),'') IS NULL
       OR length(p_usuario) > 100 OR nullif(btrim(p_motivo),'') IS NULL OR length(p_motivo) > 500 THEN
        RAISE EXCEPTION 'Falta identificar el cambio de adjudicado que retira el original.';
    END IF;
    -- El importador toma numero, expediente y preparacion, en ese orden. El cambio
    -- ya tiene el expediente: no debe esperar el numero que retiene otro importador.
    PERFORM compras.bloquear_requerimiento_y_detalles(p_req);
    UPDATE compras.orden_compra_externa_preparacion p SET estado_preparacion = 'RETIRADA',
           retirado_usr = btrim(p_usuario), retirado_fecha = clock_timestamp(),
           motivo_retiro = 'Cambio de adjudicado: ' || btrim(p_motivo)
     WHERE p.id_requerimiento = p_req AND p.id_rp = p_rp AND p.estado_preparacion IN ('PENDIENTE','CONFIRMADA')
       AND EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional v
                    WHERE v.id_requerimiento = p_req AND v.id_reclamo_prestacional = p_rp
                      AND v.estado = 'VINCULADO' AND v.baja_fecha IS NULL)
    RETURNING id_preparacion INTO retirada;
    RETURN coalesce(retirada,0);
END;
$retiro$;

CREATE OR REPLACE FUNCTION compras.registrar_orden_externa(p_numero integer, p_orden integer, p_rp integer,
        p_documento varchar, p_huella varchar, p_usuario varchar, p_revision varchar)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $$
DECLARE
    req integer;
    v compras.orden_compra_externa_preparacion%ROWTYPE;
BEGIN
    SELECT id_requerimiento INTO req FROM compras.orden_compra WHERE id_orden_compra = p_orden AND baja_fecha IS NULL;
    IF NOT FOUND THEN RETURN NULL; END IF;
    PERFORM pg_advisory_xact_lock(hashtext('compras.orden_compra_externa'), p_numero);
    PERFORM compras.bloquear_requerimiento_y_detalles(req);
    IF NOT EXISTS (SELECT 1 FROM compras.requerimiento WHERE id_requerimiento = req AND estado IN (5,7)
                   AND baja_fecha IS NULL) THEN RETURN NULL; END IF;
    SELECT * INTO v FROM compras.orden_compra_externa_preparacion WHERE id_requerimiento = req
       AND estado_preparacion IN ('PENDIENTE','CONFIRMADA') FOR UPDATE;
    IF FOUND THEN
        IF v.estado_preparacion <> 'CONFIRMADA' OR v.numero_externo <> p_numero OR v.id_rp <> p_rp
           OR v.huella IS DISTINCT FROM p_huella OR v.documento_origen IS DISTINCT FROM p_documento THEN RETURN NULL; END IF;
    ELSIF EXISTS (SELECT 1 FROM compras.orden_compra_externa_preparacion
           WHERE (id_requerimiento = req AND id_rp = p_rp)
              OR (numero_externo = p_numero AND estado_preparacion IN ('PENDIENTE','CONFIRMADA'))) THEN
        RETURN NULL;
    END IF;
    INSERT INTO compras.orden_compra_externa(numero_externo,id_orden_compra,id_reclamo_prestacional,
               documento_origen,huella,alta_usr,motivo_revision)
    SELECT p_numero,o.id_orden_compra,p_rp,p_documento,p_huella,p_usuario,p_revision
      FROM compras.orden_compra o JOIN compras.requerimiento_reclamo_prestacional rr
        ON rr.id_requerimiento = o.id_requerimiento
      JOIN autorizaciones.reclamos_prestacionales rp ON rp.id = rr.id_reclamo_prestacional
     WHERE o.id_orden_compra = p_orden AND o.baja_fecha IS NULL AND rp.id = p_rp AND rp.baja_fecha IS NULL
       AND rr.estado = 'VINCULADO' AND rr.baja_fecha IS NULL;
    IF NOT FOUND THEN RETURN NULL; END IF;
    IF v.id_preparacion IS NOT NULL AND compras.cambiar_preparacion_orden_externa(v.id_preparacion, req,
            'REGISTRAR', v.huella, v.condiciones, p_usuario, NULL) <> v.id_preparacion THEN
        RAISE EXCEPTION 'No se pudo vincular la preparacion confirmada con la OC emitida.';
    END IF;
    RETURN p_orden;
END;
$$;
CREATE OR REPLACE FUNCTION compras.referencia_orden_externa(p_numero integer)
RETURNS TABLE(numero_externo integer,id_orden_compra integer,id_requerimiento integer,rp integer,
              fecha_emision date,alta_fecha timestamp,alta_usr varchar,documento_origen varchar,
              motivo_revision varchar,situacion varchar)
LANGUAGE sql STABLE AS $$
    SELECT e.numero_externo,e.id_orden_compra,o.id_requerimiento,e.id_reclamo_prestacional,
           o.fecha_emision::date,e.alta_fecha,e.alta_usr,e.documento_origen,e.motivo_revision,
           CASE WHEN o.baja_fecha IS NULL THEN 'Vigente' ELSE 'Dada de baja' END::varchar
      FROM compras.orden_compra_externa e JOIN compras.orden_compra o USING (id_orden_compra)
     WHERE e.numero_externo=p_numero;
$$;
CREATE OR REPLACE FUNCTION compras.historial_preparaciones_orden_externa(p_numero integer)
RETURNS SETOF compras.orden_compra_externa_preparacion LANGUAGE sql STABLE AS $$
    SELECT p.* FROM compras.orden_compra_externa_preparacion p
     WHERE p.numero_externo = p_numero AND p.estado_preparacion IN ('RETIRADA','REGISTRADA')
     ORDER BY p.id_preparacion DESC;
$$;

-- 20261204_sustitucion_orden_adjudicado.sql
CREATE TABLE IF NOT EXISTS compras.orden_compra_sustitucion (
    id_orden_anterior integer PRIMARY KEY REFERENCES compras.orden_compra(id_orden_compra),
    id_orden_nueva integer UNIQUE REFERENCES compras.orden_compra(id_orden_compra),
    id_requerimiento integer NOT NULL REFERENCES compras.requerimiento(id_requerimiento),
    id_reclamo_prestacional integer,
    transaccion_id bigint NOT NULL,
    fecha timestamp without time zone NOT NULL DEFAULT clock_timestamp(),
    usuario varchar(100) NOT NULL,
    proveedor varchar(250) NOT NULL,
    original jsonb NOT NULL,
    pdf_original bytea NOT NULL,
    CHECK (id_orden_nueva IS DISTINCT FROM id_orden_anterior)
);
CREATE INDEX IF NOT EXISTS ix_orden_sustitucion_req ON compras.orden_compra_sustitucion(id_requerimiento);

-- Se comprueba al COMMIT: nunca puede quedar la anterior de baja sin reemplazo.
CREATE OR REPLACE FUNCTION compras.validar_sustitucion_orden_completa()
RETURNS trigger LANGUAGE plpgsql AS $control$
BEGIN
    IF EXISTS (SELECT 1 FROM compras.orden_compra_sustitucion
                WHERE id_orden_anterior = NEW.id_orden_anterior AND id_orden_nueva IS NULL) THEN
        RAISE EXCEPTION 'La sustitucion no tiene una nueva Orden de Compra.';
    END IF;
    RETURN NULL;
END;
$control$;
DROP TRIGGER IF EXISTS validar_sustitucion_completa ON compras.orden_compra_sustitucion;
CREATE CONSTRAINT TRIGGER validar_sustitucion_completa AFTER INSERT OR UPDATE ON compras.orden_compra_sustitucion
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE PROCEDURE compras.validar_sustitucion_orden_completa();

CREATE OR REPLACE FUNCTION compras.impedimento_sustitucion_orden(p_req integer, p_orden integer)
RETURNS text LANGUAGE plpgsql AS $impacto$
DECLARE
    orden record;
    v_cuit varchar;
    imputada boolean;
    consultada boolean := false;
BEGIN
    SELECT * INTO orden FROM compras.orden_por_requerimiento(p_req, 3) WHERE id_orden_compra = p_orden;
    IF NOT FOUND THEN RETURN 'Compras: la OC seleccionada ya no esta vigente.'; END IF;
    IF EXISTS (SELECT 1 FROM compras.orden_compra WHERE id_orden_compra = p_orden
                AND email_proveedor_estado IN ('EN_PROCESO','INCIERTO')) THEN
        RETURN 'Compras: hay que conciliar el aviso al proveedor de la OC ' || p_orden || '.';
    END IF;
    IF EXISTS (SELECT 1 FROM compras.orden_compra_suministro WHERE id_orden_compra = p_orden
                AND recepcion_suministro IN ('SI','PARCIALMENTE')) THEN
        RETURN 'Gestion de Suministro/Compras: la OC ' || p_orden || ' registra una recepcion total o parcial.';
    END IF;
    IF EXISTS (SELECT 1 FROM compras.orden_compra_seguimiento WHERE id_orden_compra = p_orden
                AND (id_liquidacion > 0 OR id_orden_pago > 0 OR estado_liquidacion = 'LIQUIDADA' OR estado_pago = 'PAGADO')) THEN
        RETURN 'Liquidaciones/Reintegros: la OC ' || p_orden || ' registra una liquidacion o pago en su seguimiento.';
    END IF;
    v_cuit := replace(btrim(CASE WHEN orden.tipo_documento = 3 THEN orden.empresa_cuit ELSE orden.prestador_cuit_actual END), '-', '');
    IF v_cuit !~ '^[0-9]{11}$' THEN v_cuit := NULL; END IF;
    IF EXISTS (SELECT 1 FROM public.liquidacion l LEFT JOIN public.prestador pr ON pr.id_prestador = l.id_prestador
                WHERE l.id_orden_compra = p_orden AND l.alta_fecha >= orden.alta_fecha AND l.baja_fecha IS NULL
                  AND (v_cuit IS NULL OR replace(btrim(pr.cuit), '-', '') = v_cuit)) THEN
        RETURN 'Liquidaciones/Reintegros: hay una liquidacion vigente asociada a la OC ' || p_orden || '.';
    END IF;
    IF orden.id_reclamo_prestacional > 0 THEN
        IF v_cuit IS NULL THEN RETURN 'Compras: falta identificar el CUIT del proveedor original de la OC ' || p_orden || '.'; END IF;
        -- El lector oficial de Consulta Gral usa temporales. Se revierte solo esta consulta.
        BEGIN
            SELECT EXISTS (SELECT 1 FROM compras.orden_consulta_contable(p_orden, orden.id_reclamo_prestacional, v_cuit, 3)
                           WHERE id_liquidacion > 0 OR id_orden_pago > 0) INTO imputada;
            consultada := true;
            RAISE SQLSTATE 'P0701' USING MESSAGE = 'Fin de lectura contable.';
        EXCEPTION WHEN SQLSTATE 'P0701' THEN
            IF NOT consultada THEN RAISE; END IF;
        END;
        IF imputada THEN RETURN 'Liquidaciones/Reintegros: hay una liquidacion o pago vigente de la OC ' || p_orden || '.'; END IF;
    END IF;
    RETURN NULL;
END;
$impacto$;

CREATE OR REPLACE FUNCTION compras.preparar_sustitucion_orden(p_req integer, p_orden integer, p_version integer,
    p_usuario varchar, p_proveedor varchar, p_pdf bytea)
RETURNS void LANGUAGE plpgsql AS $preparar$
DECLARE
    cabecera compras.orden_compra%ROWTYPE;
    origen record;
    motivo text;
BEGIN
    IF nullif(btrim(p_usuario),'') IS NULL OR length(p_usuario) > 100 OR nullif(btrim(p_proveedor),'') IS NULL THEN
        RAISE EXCEPTION 'Falta identificar el usuario o el proveedor de la OC anterior.';
    END IF;
    IF p_pdf IS NULL OR octet_length(p_pdf) = 0 THEN
        RAISE EXCEPTION 'Falta el PDF de la OC anterior.';
    END IF;
    PERFORM compras.bloquear_requerimiento_reclamo_prestacional(p_req);
    PERFORM compras.bloquear_filas_orden(p_req);
    SELECT * INTO STRICT cabecera FROM compras.orden_compra WHERE id_orden_compra = p_orden
       AND id_requerimiento = p_req AND baja_fecha IS NULL AND version_edicion = p_version FOR UPDATE;
    SELECT * INTO STRICT origen FROM compras.orden_por_requerimiento(p_req, 3) WHERE id_orden_compra = p_orden;
    -- La numeracion historica de Liquidaciones no tiene FK a esta OC.
    -- Estos escritores externos no toman el bloqueo por expediente de Compras.
    LOCK TABLE public.liquidacion IN SHARE MODE NOWAIT;
    IF origen.id_reclamo_prestacional > 0 THEN
        LOCK TABLE public.comprobante, public.comprobante_liquidacion, public.comprobante_orden_pago_ospim,
                   public.orden_pago_ospim, public.orden_pago_ospim_liquidaciones IN SHARE MODE NOWAIT;
    END IF;
    PERFORM 1 FROM compras.orden_compra_suministro WHERE id_orden_compra = p_orden FOR UPDATE;
    PERFORM 1 FROM compras.orden_compra_seguimiento WHERE id_orden_compra = p_orden FOR UPDATE;
    motivo := compras.impedimento_sustitucion_orden(p_req, p_orden);
    IF motivo IS NOT NULL THEN RAISE EXCEPTION '%', motivo; END IF;
    INSERT INTO compras.orden_compra_sustitucion
        (id_orden_anterior, id_requerimiento, id_reclamo_prestacional, transaccion_id, usuario, proveedor, original, pdf_original)
    VALUES (p_orden, p_req, origen.id_reclamo_prestacional, txid_current(), btrim(p_usuario), p_proveedor,
            jsonb_build_object('orden',to_jsonb(cabecera) - 'email_proveedor_reserva','origen',to_jsonb(origen),
                'renglones',(SELECT jsonb_agg(to_jsonb(d) || jsonb_build_object('orden', od.orden) ORDER BY od.orden)
                    FROM compras.orden_detalles(p_orden) d JOIN compras.orden_compra_detalle od
                    ON od.id_orden_compra = p_orden AND od.id_requerimiento_detalle = d.id_requerimiento_detalle)),
            p_pdf);
    UPDATE compras.orden_compra SET baja_fecha = LOCALTIMESTAMP, baja_usr = btrim(p_usuario), version_edicion = version_edicion + 1
     WHERE id_orden_compra = p_orden AND id_requerimiento = p_req AND baja_fecha IS NULL AND version_edicion = p_version;
    IF NOT FOUND THEN RAISE EXCEPTION 'La OC original cambio durante la sustitucion.'; END IF;
END;
$preparar$;

CREATE OR REPLACE FUNCTION compras.completar_sustitucion_orden(p_req integer, p_anterior integer,
    p_nueva integer, p_presupuesto integer, p_usuario varchar)
RETURNS integer LANGUAGE plpgsql AS $completar$
BEGIN
    UPDATE compras.orden_compra_sustitucion s SET id_orden_nueva = p_nueva
     WHERE s.id_orden_anterior = p_anterior AND s.id_requerimiento = p_req AND s.id_orden_nueva IS NULL
       AND s.transaccion_id = txid_current() AND s.usuario = btrim(p_usuario)
       AND EXISTS (SELECT 1 FROM compras.orden_compra o WHERE o.id_orden_compra = p_nueva
                    AND o.id_requerimiento = p_req AND o.id_presupuesto = p_presupuesto AND o.baja_fecha IS NULL)
       AND EXISTS (SELECT 1 FROM compras.orden_por_requerimiento(p_req,3) n WHERE n.id_orden_compra = p_nueva
                    AND n.id_reclamo_prestacional IS NOT DISTINCT FROM s.id_reclamo_prestacional);
    IF NOT FOUND THEN RAISE EXCEPTION 'La nueva OC no corresponde a la sustitucion o al RP original.'; END IF;
    RETURN p_nueva;
END;
$completar$;

-- 20261204_cambio_adjudicado_rp.sql
CREATE OR REPLACE FUNCTION compras.bloquear_impacto_cambio_adjudicado(p_req integer)
RETURNS boolean LANGUAGE plpgsql AS $bloqueo$
DECLARE
    rp integer;
    prestaciones integer[];
    fuente regclass;
BEGIN
    PERFORM compras.bloquear_requerimiento_reclamo_prestacional(p_req);
    SELECT v.id_reclamo_prestacional INTO rp FROM compras.requerimiento_reclamo_prestacional v
     WHERE v.id_requerimiento=p_req;
    IF rp IS NOT NULL THEN
        PERFORM 1 FROM autorizaciones.reclamos_prestacionales WHERE id=rp FOR UPDATE;
    END IF;
    PERFORM 1 FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento=p_req FOR UPDATE;
    PERFORM 1 FROM compras.requerimiento WHERE id_requerimiento=p_req FOR UPDATE;
    IF NOT FOUND THEN RETURN false; END IF;
    IF rp IS NOT NULL THEN
        -- Las cuatro fuentes contables referencian cabecera y/o prestacion con FK.
        -- FOR UPDATE contrasta con el KEY SHARE de un alta concurrente. Tomar ademas
        -- las referencias existentes (incluidas bajas) impide reactivarlas durante el cambio.
        PERFORM 1 FROM autorizaciones.reclamos_prestacionales_prestaciones
         WHERE id_reclamo_prestacional=rp ORDER BY id FOR UPDATE;
        SELECT array_agg(id) INTO prestaciones FROM autorizaciones.reclamos_prestacionales_prestaciones
         WHERE id_reclamo_prestacional=rp;
        FOREACH fuente IN ARRAY ARRAY['public.liquidacion_reclamo_prestacional'::regclass,
                'public.reintegro_reclamo_prestacional'::regclass, 'public.reintegro_farmacia_reclamo_prestacional'::regclass,
                'public.reintegro_odo_protesis_reclamo_prestacional'::regclass] LOOP
            EXECUTE format('SELECT 1 FROM %s WHERE id_reclamo_prestacional=$1
                         OR id_reclamos_prestacional_prestaciones=ANY($2) ORDER BY ctid FOR UPDATE', fuente)
                USING rp, prestaciones;
        END LOOP;
    END IF;
    PERFORM 1 FROM compras.orden_compra WHERE id_requerimiento=p_req AND baja_fecha IS NULL
     ORDER BY id_orden_compra FOR UPDATE;
    PERFORM 1 FROM compras.requerimiento_autorizacion_notificacion WHERE id_requerimiento=p_req FOR UPDATE;
    PERFORM 1 FROM compras.requerimiento_detalle WHERE id_requerimiento=p_req ORDER BY id_detalle FOR UPDATE;
    PERFORM compras.bloquear_documentos_autorizacion(p_req);
    PERFORM 1 FROM compras.requerimiento_comparativa WHERE id_requerimiento=p_req ORDER BY id_comparativa FOR UPDATE;
    PERFORM 1 FROM compras.requerimiento_comparativa_detalle f JOIN compras.requerimiento_comparativa c USING(id_comparativa)
     WHERE c.id_requerimiento=p_req ORDER BY f.id_detalle FOR UPDATE OF f;
    PERFORM 1 FROM public.prestador p WHERE p.id_prestador IN (
        SELECT doc.id_prestador FROM compras.requerimiento_presupuesto doc WHERE doc.id_requerimiento=p_req AND doc.baja_fecha IS NULL
        UNION SELECT d.id_prestador FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req AND d.baja_fecha IS NULL)
     ORDER BY p.id_prestador FOR SHARE;
    IF rp IS NOT NULL AND EXISTS (SELECT 1 FROM compras.requerimiento_presupuesto d
          WHERE d.id_requerimiento=p_req AND d.tipo_documento=3 AND d.baja_fecha IS NULL
            AND to_jsonb(d)->>'empresa_adjudicada'='true') THEN
        -- Los padrones son independientes. Sin UNIQUE fiscal, un bloqueo de fila no evita
        -- una segunda ficha con el mismo CUIT/sucursal. Solo el caso historico necesita este cierre.
        BEGIN
            LOCK TABLE public.prestador IN SHARE MODE NOWAIT;
            IF to_regclass('informacion_afip.empresa') IS NOT NULL THEN
                LOCK TABLE informacion_afip.empresa IN SHARE MODE NOWAIT;
            END IF;
        EXCEPTION WHEN lock_not_available THEN
            RAISE EXCEPTION 'Se estan actualizando los padrones de empresas o prestadores. Vuelva a intentar la confirmacion.';
        END;
    END IF;
    RETURN true;
END;
$bloqueo$;

-- Solo los datos de adjudicacion y comprobante que corresponden a esta rectificacion.
CREATE OR REPLACE FUNCTION compras.valores_prestaciones_cambio_adjudicado(p_req integer)
RETURNS jsonb LANGUAGE plpgsql STABLE AS $valores$
DECLARE
    valores jsonb;
BEGIN
    SELECT jsonb_agg(to_jsonb(f) ORDER BY f.id) INTO valores
      FROM (SELECT x.id,x.id_reclamo_prestacional,x.id_prestacion,x.id_medicamento,x.cantidad,x.importe,
                   x.cargo_ospim,x.cargo_ps,x.cargo_imesa,x.reconocido_sss,x.comprobante_tipo,x.comprobante_nro,
                   x.comprobante_fecha,x.comprobante_cuit,x.comprobante_cuit_sucursal,x.comprobante_cantidad,
                   x.comprobante_importe,x.comprobante_total,to_jsonb(x)->'estado_aprobacion' AS estado_aprobacion
              FROM compras.requerimiento_reclamo_prestacional v
              JOIN autorizaciones.reclamos_prestacionales_prestaciones x ON x.id_reclamo_prestacional=v.id_reclamo_prestacional
             WHERE v.id_requerimiento=p_req AND x.baja_fecha IS NULL) f;
    RETURN coalesce(valores,'[]'::jsonb);
END;
$valores$;

CREATE OR REPLACE FUNCTION compras.impacto_cambio_adjudicado(p_req integer)
RETURNS TABLE(id_requerimiento integer, estado integer, estado_descripcion varchar, id_reclamo_prestacional integer,
              estado_vinculo varchar, rp_vigente boolean, id_orden_compra integer, imputacion_rp boolean,
              estado_aviso varchar, area_pendiente varchar, consecuencia varchar, huella_impacto text, valores_prestaciones jsonb)
LANGUAGE plpgsql AS $impacto$
DECLARE
    r record;
    diagnostico_oc text;
    detalle_fiscal integer;
BEGIN
    SELECT r0.id_requerimiento, r0.estado, e.descripcion AS etapa, r0.baja_fecha AS baja_requerimiento,
           v.id_reclamo_prestacional AS rp, v.estado AS vinculo, v.baja_fecha AS baja_vinculo,
           rp0.id AS rp_encontrado, rp0.baja_fecha AS baja_rp, oc.id_orden_compra AS oc,
           oc.fecha_email_proveedor AS envio_oc, oc.email_proveedor_estado AS aviso_oc,
           n.estado_envio AS aviso, n.fecha_resultado AS fecha_aviso, to_jsonb(oc) AS version_oc,
           to_jsonb(r0) AS version_req, to_jsonb(v) AS version_vinculo, to_jsonb(rp0) AS version_rp
      INTO r FROM compras.requerimiento r0
      LEFT JOIN compras.listar_estados_requerimiento() e ON e.id=r0.estado
      LEFT JOIN compras.requerimiento_reclamo_prestacional v ON v.id_requerimiento=r0.id_requerimiento
      LEFT JOIN autorizaciones.reclamos_prestacionales rp0 ON rp0.id=v.id_reclamo_prestacional
      LEFT JOIN compras.orden_compra oc ON oc.id_requerimiento=r0.id_requerimiento AND oc.baja_fecha IS NULL
      LEFT JOIN compras.requerimiento_autorizacion_notificacion n ON n.id_requerimiento=r0.id_requerimiento
     WHERE r0.id_requerimiento=p_req;
    IF NOT FOUND THEN RETURN; END IF;
    id_requerimiento:=r.id_requerimiento; estado:=r.estado; estado_descripcion:=r.etapa;
    id_reclamo_prestacional:=r.rp; estado_vinculo:=r.vinculo; id_orden_compra:=r.oc; estado_aviso:=r.aviso;
    rp_vigente:=coalesce(r.vinculo='VINCULADO' AND r.baja_vinculo IS NULL AND r.rp_encontrado IS NOT NULL AND r.baja_rp IS NULL,false);
    imputacion_rp:=r.rp IS NOT NULL AND compras.tiene_imputacion_financiera_rp(r.rp);
    IF r.oc IS NOT NULL THEN diagnostico_oc:=compras.impedimento_sustitucion_orden(p_req,r.oc); END IF;
    valores_prestaciones:=compras.valores_prestaciones_cambio_adjudicado(p_req);
    SELECT min(x.id) INTO detalle_fiscal FROM autorizaciones.reclamos_prestacionales_prestaciones x
     WHERE x.id_reclamo_prestacional=r.rp AND x.baja_fecha IS NULL
       AND upper(btrim(x.comprobante_tipo::text)) IN ('FCP','RCB')
       AND nullif(ltrim(btrim(x.comprobante_nro::text),'0'),'') IS NOT NULL
       AND nullif(btrim(x.comprobante_cuit::text),'') IS NOT NULL AND x.comprobante_fecha IS NOT NULL;
    IF r.baja_requerimiento IS NOT NULL OR r.etapa IN ('ANULADO','BAJA') THEN
        area_pendiente:='Compras';
        consecuencia:='Compras debe revisar la baja del requerimiento '||p_req||' antes de aplicar la rectificacion.';
    ELSIF imputacion_rp THEN
        area_pendiente:='Liquidaciones/Reintegros';
        consecuencia:='El RP '||r.rp||' tiene una imputacion. El area titular debe resolverla antes de aplicar el cambio.';
    ELSIF diagnostico_oc IS NOT NULL THEN
        area_pendiente:=CASE WHEN diagnostico_oc ILIKE 'Liquidaciones%' THEN 'Liquidaciones/Reintegros'
                             WHEN diagnostico_oc ILIKE 'Reintegros%' THEN 'Reintegros'
                             WHEN diagnostico_oc ILIKE '%Suministro%' THEN 'Gestion de Suministro/Compras' ELSE 'Compras' END;
        consecuencia:=diagnostico_oc;
    ELSIF detalle_fiscal IS NOT NULL THEN
        area_pendiente:='Liquidaciones/Reintegros';
        consecuencia:='El RP '||r.rp||' tiene un comprobante fiscal identificado en la prestacion '||detalle_fiscal||'. Revisar el comprobante del prestador anterior.';
    ELSIF r.vinculo IS NOT NULL AND NOT rp_vigente THEN
        area_pendiente:='Autorizaciones';
        consecuencia:='Autorizaciones debe revisar el vinculo del RP del requerimiento '||p_req||'.';
    ELSIF r.oc IS NOT NULL THEN
        consecuencia:='Se sustituira la OC '||r.oc||' y se conservara el RP y la autorizacion vigentes.';
    ELSIF rp_vigente THEN
        consecuencia:='Se conservara el RP '||r.rp||' y la autorizacion vigente. Cambiaran prestador e importes.';
    ELSE
        consecuencia:='Se actualizara la adjudicacion del requerimiento.';
    END IF;
    IF r.aviso IS NOT NULL THEN consecuencia:=consecuencia||' Aviso de autorizacion anterior: '||r.aviso||'.'; END IF;
    IF r.envio_oc IS NOT NULL THEN consecuencia:=consecuencia||' La OC anterior registra envio al proveedor el '||
        to_char(r.envio_oc,'DD/MM/YYYY HH24:MI')||'. Coordine la rectificacion.';
    ELSIF nullif(btrim(r.aviso_oc),'') IS NOT NULL AND r.aviso_oc IN ('PROCESANDO','ENVIANDO','INCIERTO') THEN
        consecuencia:=consecuencia||' Compruebe el aviso anterior al proveedor ('||r.aviso_oc||').';
    END IF;
    huella_impacto:=md5(jsonb_build_array(r.version_req,r.version_vinculo,r.version_rp,valores_prestaciones,r.version_oc,
            r.aviso,r.fecha_aviso,imputacion_rp,diagnostico_oc,area_pendiente)::text);
    RETURN NEXT;
END;
$impacto$;

-- Identidad usada al emitir la prestacion. Sin identidad inequivoca se rectifica en Autorizaciones.
CREATE OR REPLACE FUNCTION compras.prestaciones_rp_por_renglon(p_req integer,p_rp integer)
RETURNS TABLE(id_detalle integer,id_rp_prestacion integer) LANGUAGE sql STABLE AS $pares$
    SELECT d.id_detalle,x.id FROM compras.requerimiento_detalle d
      JOIN autorizaciones.reclamos_prestacionales_prestaciones x ON x.id_reclamo_prestacional=p_rp AND x.baja_fecha IS NULL
       AND ((d.tipo_item='NOMENCLADOR' AND d.id_prestacion>0 AND x.id_prestacion=d.id_prestacion AND coalesce(x.id_medicamento,0)=0)
         OR (d.tipo_item='MEDICAMENTO' AND d.id_medicamento>0 AND x.id_medicamento=d.id_medicamento AND coalesce(x.id_prestacion,0)=0)
         OR (d.tipo_item='OBSERVACION' AND coalesce(x.id_prestacion,0)=0 AND coalesce(x.id_medicamento,0)=0
             AND to_jsonb(x)->>'codigo_prestacion'='ART-'||d.id_detalle))
     WHERE d.id_requerimiento=p_req AND (d.baja_fecha IS NULL OR d.baja_por_adjudicacion IS TRUE);
$pares$;

-- Validacion de cargos del cierre de Autorizaciones: SSS participa si no es recuperable.
-- La precarga normal tiene IMESA cero; un reparto manual se conserva solo si los importes
-- de la prestacion permiten reconstruirlo. No se toman proporciones de otra prestacion.
CREATE OR REPLACE FUNCTION compras.reparto_prestacion_cambio_adjudicado(p_req integer,p_id integer,p_total numeric)
RETURNS TABLE(ospim numeric,ps numeric,imesa numeric,sss numeric,impedimento text)
LANGUAGE plpgsql STABLE AS $reparto$
DECLARE
    f record;
    anterior numeric;
    distribuido numeric;
    incluye_sss boolean;
BEGIN
    SELECT x.cantidad::numeric AS cant,x.importe::numeric AS unitario,x.cargo_ospim::numeric AS ospim,
           x.cargo_ps::numeric AS ps,x.cargo_imesa::numeric AS imesa,coalesce(x.reconocido_sss::numeric,0) AS sss,
           coalesce(to_jsonb(x)->>'recuperablesur',to_jsonb(x)->>'recuperable_sur') AS recuperable,
           r.cargo_ospim AS porcentaje,r.surge INTO STRICT f
      FROM compras.requerimiento r JOIN compras.requerimiento_reclamo_prestacional v USING(id_requerimiento)
      JOIN autorizaciones.reclamos_prestacionales_prestaciones x ON x.id_reclamo_prestacional=v.id_reclamo_prestacional
     WHERE r.id_requerimiento=p_req AND x.id=p_id AND x.baja_fecha IS NULL;
    IF coalesce(f.imesa,0)=0 THEN
        ospim:=round(p_total*f.porcentaje/100,2); ps:=p_total-ospim; imesa:=f.imesa;
        sss:=CASE WHEN f.surge THEN p_total ELSE 0 END;
        RETURN NEXT; RETURN;
    END IF;
    anterior:=round(f.cant*f.unitario,2);
    distribuido:=f.ospim+f.ps+f.imesa;
    IF f.recuperable IN ('1','true','t') OR f.sss=0 THEN incluye_sss:=false;
    ELSIF f.recuperable IN ('0','false','f') THEN incluye_sss:=true;
    ELSIF abs(anterior-distribuido)<=0.01 AND abs(anterior-distribuido-f.sss)>0.01 THEN incluye_sss:=false;
    ELSIF abs(anterior-distribuido-f.sss)<=0.01 AND abs(anterior-distribuido)>0.01 THEN incluye_sss:=true;
    END IF;
    IF incluye_sss THEN distribuido:=distribuido+f.sss; END IF;
    IF incluye_sss IS NULL OR anterior IS NULL OR anterior<=0 OR distribuido IS NULL OR distribuido<=0
       OR abs(anterior-distribuido)>0.01 OR f.ospim<0 OR f.ps<0 OR f.imesa<0 OR f.sss<0 THEN
        impedimento:=format('Autorizaciones debe conciliar los cargos de la prestacion %s (importe %s, OSPIM %s, PS %s, IMESA %s, SSS %s).',
                            p_id,anterior,f.ospim,f.ps,f.imesa,f.sss);
        RETURN NEXT; RETURN;
    END IF;
    ospim:=round(p_total*f.ospim/distribuido,2);
    sss:=round(p_total*f.sss/(CASE WHEN incluye_sss THEN distribuido ELSE anterior END),2);
    IF incluye_sss THEN sss:=least(sss,p_total-ospim); END IF;
    imesa:=least(round(p_total*f.imesa/distribuido,2),p_total-ospim-(CASE WHEN incluye_sss THEN sss ELSE 0 END));
    ps:=p_total-ospim-imesa-(CASE WHEN incluye_sss THEN sss ELSE 0 END);
    RETURN NEXT;
END;
$reparto$;

CREATE OR REPLACE FUNCTION compras.impedimento_prestaciones_cambio(p_req integer,p_rp integer,p_ids integer[],p_cantidades integer[])
RETURNS text LANGUAGE sql STABLE AS $clinica$
    WITH propuestos AS (SELECT id,cantidad FROM unnest(p_ids,p_cantidades) p(id,cantidad) WHERE cantidad>0),
    pares AS (SELECT m.* FROM compras.prestaciones_rp_por_renglon(p_req,p_rp) m JOIN propuestos p ON p.id=m.id_detalle),
    no_cubierto AS (SELECT p.id FROM propuestos p LEFT JOIN pares m ON m.id_detalle=p.id
                    GROUP BY p.id HAVING count(m.id_rp_prestacion)<>1 ORDER BY p.id LIMIT 1),
    sin_oferta AS (SELECT x.id FROM autorizaciones.reclamos_prestacionales_prestaciones x LEFT JOIN pares m ON m.id_rp_prestacion=x.id
                   WHERE x.id_reclamo_prestacional=p_rp AND x.baja_fecha IS NULL GROUP BY x.id
                   HAVING count(m.id_detalle)<>1 ORDER BY x.id LIMIT 1)
    SELECT CASE WHEN coalesce(p_rp,0)<=0 THEN NULL
        WHEN EXISTS (SELECT 1 FROM no_cubierto) THEN 'Autorizaciones debe revisar el renglon '||(SELECT id FROM no_cubierto)||
             ': no corresponde a una unica prestacion activa del RP '||p_rp||'.'
        WHEN EXISTS (SELECT 1 FROM sin_oferta) THEN 'Autorizaciones debe revisar la prestacion '||(SELECT id FROM sin_oferta)||
             ' del RP '||p_rp||': no tiene un unico renglon adjudicado en la nueva oferta.'
        ELSE (SELECT cargos.impedimento FROM autorizaciones.reclamos_prestacionales_prestaciones x
                    CROSS JOIN LATERAL compras.reparto_prestacion_cambio_adjudicado(p_req,x.id,round(x.cantidad::numeric*x.importe::numeric,2)) cargos
               WHERE x.id_reclamo_prestacional=p_rp AND x.baja_fecha IS NULL AND coalesce(x.cargo_imesa,0)<>0
                 AND cargos.impedimento IS NOT NULL ORDER BY x.id LIMIT 1) END;
$clinica$;

CREATE OR REPLACE FUNCTION compras.aplicar_cambio_adjudicado_rp(
    p_req integer,p_rp integer,p_anterior integer,p_nuevo integer,p_presupuesto integer,
    p_ids integer[],p_cantidades integer[],p_unitarios numeric[],p_usuario varchar)
RETURNS integer LANGUAGE plpgsql AS $aplicar$
DECLARE
    impacto record;
    impedimento text;
    empresa record;
    comparativa integer;
    sucursal varchar;
    total numeric;
    cantidad_activas integer;
    modificadas integer;
BEGIN
    IF coalesce(p_anterior,0)<=0 OR coalesce(p_nuevo,0)<=0
       OR nullif(btrim(p_usuario),'') IS NULL OR length(btrim(p_usuario))>100
       OR coalesce(cardinality(p_ids),0)=0 OR cardinality(p_ids) IS DISTINCT FROM cardinality(p_cantidades)
       OR cardinality(p_ids) IS DISTINCT FROM cardinality(p_unitarios) THEN
        RAISE EXCEPTION 'Faltan los datos de la adjudicacion o las filas completas de la oferta.';
    END IF;
    IF NOT compras.bloquear_impacto_cambio_adjudicado(p_req) THEN RAISE EXCEPTION 'El requerimiento ya no existe.'; END IF;
    SELECT * INTO STRICT impacto FROM compras.impacto_cambio_adjudicado(p_req);
    IF NOT EXISTS (SELECT 1 FROM compras.requerimiento WHERE id_requerimiento=p_req AND baja_fecha IS NULL)
       OR coalesce(impacto.id_reclamo_prestacional,0) IS DISTINCT FROM p_rp
       OR (p_rp>0 AND NOT impacto.rp_vigente)
       OR (p_rp=0 AND (impacto.estado_vinculo IS NOT NULL OR
                coalesce(impacto.estado_descripcion,'') NOT IN ('COTIZADO','AUTORIZADO'))) THEN
        RAISE EXCEPTION 'El requerimiento o su RP cambiaron. Vuelva a consultar el expediente.';
    END IF;
    IF impacto.area_pendiente IS NOT NULL THEN RAISE EXCEPTION '%',impacto.consecuencia; END IF;
    IF impacto.id_orden_compra IS NOT NULL THEN
        RAISE EXCEPTION 'La OC % debe sustituirse en esta misma transaccion.',impacto.id_orden_compra;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.requerimiento_detalle WHERE id_requerimiento=p_req AND baja_fecha IS NULL)
       OR EXISTS (SELECT 1 FROM compras.requerimiento_detalle WHERE id_requerimiento=p_req AND baja_fecha IS NULL
                  AND id_prestador IS DISTINCT FROM p_anterior) THEN
        RAISE EXCEPTION 'La adjudicacion anterior no coincide con todos los renglones vigentes.';
    END IF;
    SELECT pr.cuit,pr.sucursal,pr.id_prestador INTO STRICT empresa
      FROM compras.requerimiento_presupuesto doc JOIN public.prestador pr ON pr.id_prestador=doc.id_prestador
     WHERE doc.id_requerimiento=p_req AND doc.id_requerimiento_presupuesto=p_presupuesto AND doc.id_prestador=p_nuevo
       AND doc.tipo_documento=1 AND doc.dl_file_entry_id>0 AND doc.baja_fecha IS NULL AND pr.baja_fecha IS NULL
       FOR SHARE OF pr;
    SELECT c.id_comparativa INTO STRICT comparativa FROM compras.requerimiento_comparativa c
     WHERE c.id_requerimiento=p_req AND c.id_prestador=p_nuevo FOR UPDATE;
    PERFORM 1 FROM compras.requerimiento_comparativa_detalle f WHERE f.id_comparativa=comparativa ORDER BY f.id_detalle FOR UPDATE;
    IF EXISTS (SELECT 1 FROM unnest(p_ids,p_cantidades,p_unitarios) n(id,cant,unit)
                WHERE n.id IS NULL OR n.cant<=0 OR n.unit<0 OR n.unit='NaN'::numeric
                   OR (n.cant IS NULL)<>(n.unit IS NULL))
       OR (SELECT count(DISTINCT i) FROM unnest(p_ids) i)<>cardinality(p_ids)
       OR EXISTS ((SELECT d.id_detalle FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req
                     AND d.baja_fecha IS NULL AND d.cantidad>0) EXCEPT SELECT unnest(p_ids))
       OR EXISTS ((SELECT unnest(p_ids)) EXCEPT SELECT d.id_detalle FROM compras.requerimiento_detalle d
                   WHERE d.id_requerimiento=p_req AND (d.baja_fecha IS NULL OR d.baja_por_adjudicacion IS TRUE)) THEN
        RAISE EXCEPTION 'La propuesta no identifica el conjunto vigente de renglones o contiene un importe invalido.';
    END IF;
    -- El helper arma la proyeccion por ID de prestacion; volver a cotejarla con la misma oferta bajo lock.
    IF EXISTS (
        SELECT n.id FROM unnest(p_ids,p_cantidades,p_unitarios) n(id,cant,unit)
          JOIN compras.requerimiento_detalle d ON d.id_detalle=n.id
          LEFT JOIN compras.requerimiento_comparativa_detalle f ON f.id_comparativa=comparativa AND f.id_prestacion=d.id_prestacion
         GROUP BY n.id,n.cant,n.unit
        HAVING count(f.id_detalle)>1 OR (n.cant IS NOT NULL AND (count(f.id_detalle)<>1
                OR max(f.cantidad) IS DISTINCT FROM n.cant OR max(f.importe_unitario) IS DISTINCT FROM n.unit))
               OR (n.cant IS NULL AND coalesce(max(f.cantidad),0)>0 AND max(f.importe_unitario) IS NOT NULL
                   AND NOT (btrim(coalesce(max(d.codigo_nomenclador::text),''))='9999009' AND max(f.importe_unitario)=0))
               OR (n.cant IS NOT NULL AND btrim(coalesce(max(d.codigo_nomenclador::text),''))='9999009'
                   AND max(f.importe_unitario)=0)
    ) THEN RAISE EXCEPTION 'Los valores propuestos ya no coinciden con las filas de la cotizacion.'; END IF;
    SELECT sum(round(cant*unit,2)),count(cant) INTO total,cantidad_activas
      FROM unnest(p_cantidades,p_unitarios) n(cant,unit);
    IF cantidad_activas=0 THEN RAISE EXCEPTION 'La nueva oferta no contiene renglones adjudicables.'; END IF;
    IF p_rp>0 THEN
        impedimento:=compras.impedimento_prestaciones_cambio(p_req,p_rp,p_ids,p_cantidades);
        IF impedimento IS NOT NULL THEN RAISE EXCEPTION '%',impedimento; END IF;
        sucursal:=nullif(btrim(empresa.sucursal::text),'');
        IF sucursal IS NULL THEN
            SELECT btrim(valor) INTO sucursal FROM public.system_config WHERE id='COMPRAS_RP_SUCURSAL_INICIAL';
        END IF;
        IF nullif(btrim(empresa.cuit::text),'') IS NULL OR sucursal IS NULL OR sucursal !~ '^[0-9]+$' THEN
            RAISE EXCEPTION 'La ficha nueva no permite identificar el CUIT y la sucursal del RP.';
        END IF;
        WITH nuevos AS (
            SELECT m.id_rp_prestacion,n.cant,n.unit,cargos.ospim,cargos.ps,cargos.imesa,cargos.sss,
                   upper(btrim(p.comprobante_tipo::text)) IN ('FCP','RCB') AS es_fiscal
              FROM unnest(p_ids,p_cantidades,p_unitarios) n(id,cant,unit)
              JOIN compras.prestaciones_rp_por_renglon(p_req,p_rp) m ON m.id_detalle=n.id
              JOIN autorizaciones.reclamos_prestacionales_prestaciones p ON p.id=m.id_rp_prestacion
              CROSS JOIN LATERAL compras.reparto_prestacion_cambio_adjudicado(p_req,p.id,round(n.cant*n.unit,2)) cargos
             WHERE n.cant IS NOT NULL AND cargos.impedimento IS NULL
        )
        UPDATE autorizaciones.reclamos_prestacionales_prestaciones x
           SET cantidad=n.cant,importe=n.unit,cargo_ospim=n.ospim,cargo_ps=n.ps,cargo_imesa=n.imesa,reconocido_sss=n.sss,
               comprobante_cuit=CASE WHEN n.es_fiscal THEN x.comprobante_cuit ELSE empresa.cuit END,
               comprobante_cuit_sucursal=CASE WHEN n.es_fiscal THEN x.comprobante_cuit_sucursal ELSE sucursal END,
               comprobante_cantidad=CASE WHEN n.es_fiscal THEN x.comprobante_cantidad ELSE 1 END,
               comprobante_importe=CASE WHEN n.es_fiscal THEN x.comprobante_importe ELSE total END,
               comprobante_total=CASE WHEN n.es_fiscal THEN x.comprobante_total ELSE total END
          FROM nuevos n WHERE x.id=n.id_rp_prestacion AND x.id_reclamo_prestacional=p_rp AND x.baja_fecha IS NULL;
        GET DIAGNOSTICS modificadas=ROW_COUNT;
        IF modificadas<>cantidad_activas THEN RAISE EXCEPTION 'Cambio el conjunto vigente de prestaciones del RP %.',p_rp; END IF;
    END IF;
    UPDATE compras.requerimiento_detalle d
       SET id_prestador=p_nuevo,cantidad_solicitada=coalesce(d.cantidad_solicitada,nullif(d.cantidad,0)),
           cantidad=coalesce(n.cant,0),precio_unitario_estimado=coalesce(n.unit,0),precio_total_estimado=coalesce(round(n.cant*n.unit,2),0),
           baja_por_adjudicacion=CASE WHEN n.cant IS NULL THEN true END,baja_fecha=CASE WHEN n.cant IS NULL THEN localtimestamp END,
           baja_usr=CASE WHEN n.cant IS NULL THEN btrim(p_usuario) END,modi_fecha=localtimestamp,modi_usr=btrim(p_usuario)
      FROM unnest(p_ids,p_cantidades,p_unitarios) n(id,cant,unit)
     WHERE d.id_requerimiento=p_req AND d.id_detalle=n.id AND (n.cant IS NOT NULL OR d.baja_fecha IS NULL);
    GET DIAGNOSTICS modificadas=ROW_COUNT;
    IF modificadas<cantidad_activas THEN RAISE EXCEPTION 'El detalle de Compras cambio al aplicar la adjudicacion.'; END IF;
    -- Omitidos historicos no ofertados permanecen a cero y siguen siendo recuperables para el ganador nuevo.
    UPDATE compras.requerimiento_detalle SET id_prestador=p_nuevo,modi_fecha=localtimestamp,modi_usr=btrim(p_usuario)
     WHERE id_requerimiento=p_req AND id_prestador=p_anterior AND baja_por_adjudicacion IS TRUE AND cantidad=0;
    RETURN modificadas;
END;
$aplicar$;

-- Empresa y prestador usan padrones distintos. La coincidencia fiscal es necesaria y
-- cada prestacion anterior debe acreditar ademas el producto, su cantidad y su importe.
CREATE OR REPLACE FUNCTION compras.conciliar_empresa_con_rp(p_req integer,p_rp integer,p_anterior integer,p_nuevo integer,p_oc integer)
RETURNS TABLE(ficha_anterior integer,ficha_nueva integer,area varchar,motivo text)
LANGUAGE plpgsql STABLE AS $empresa$
DECLARE
    doc record;
    ficha integer;
    coincidencias integer;
    detalle integer;
    ids integer[];
    cantidades integer[];
    total_previo numeric;
BEGIN
    IF coalesce(p_oc,0)>0 THEN
      IF NOT EXISTS (SELECT 1 FROM compras.orden_por_requerimiento(p_req,3) o JOIN compras.orden_compra cab USING(id_orden_compra)
                      WHERE o.id_orden_compra=p_oc AND o.tipo_documento=3 AND cab.id_presupuesto=p_anterior
                        AND o.id_reclamo_prestacional=p_rp) THEN
        area:='Compras'; motivo:=format('Compras debe conciliar la OC %s con el presupuesto de empresa %s y el RP %s.',p_oc,p_anterior,p_rp);
        RETURN NEXT; RETURN;
      END IF;
      IF (SELECT jsonb_agg(jsonb_build_array(d.id_detalle,d.cantidad,d.precio_unitario_estimado) ORDER BY d.id_detalle)
            FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req AND d.baja_fecha IS NULL)
         IS DISTINCT FROM (SELECT jsonb_agg(jsonb_build_array(o.id_requerimiento_detalle,o.cantidad,o.precio_unitario)
                                            ORDER BY o.id_requerimiento_detalle)
                             FROM compras.orden_compra_detalle o WHERE o.id_orden_compra=p_oc) THEN
          area:='Compras'; motivo:=format('Compras debe conciliar el detalle y los importes de la OC %s con el RP %s.',p_oc,p_rp);
          RETURN NEXT; RETURN;
      END IF;
    END IF;
    area:='Autorizaciones';
    FOR doc IN SELECT d.id_requerimiento_presupuesto AS id,btrim(d.empresa_cuit) AS cuit,btrim(d.empresa_sucursal) AS suc
               FROM compras.requerimiento_presupuesto d WHERE d.id_requerimiento=p_req AND d.baja_fecha IS NULL
               AND d.tipo_documento=3 AND ((d.id_requerimiento_presupuesto=p_anterior AND d.empresa_adjudicada)
                   OR (d.id_requerimiento_presupuesto=p_nuevo AND NOT coalesce(d.empresa_adjudicada,false)))
               ORDER BY d.id_requerimiento_presupuesto LOOP
        SELECT min(p.id_prestador),count(*) INTO ficha,coincidencias FROM public.prestador p
        WHERE btrim(p.cuit::text)=doc.cuit AND btrim(p.sucursal::text)=doc.suc AND p.baja_fecha IS NULL;
        IF coincidencias<>1 OR ficha<=0 OR doc.cuit !~ '^[0-9]{11}$' OR nullif(doc.suc,'') IS NULL THEN
            motivo:=format('El RP %s requiere una unica ficha de prestador activa para el CUIT y sucursal del presupuesto %s.',p_rp,doc.id);
            RETURN NEXT; RETURN;
        END IF;
        IF to_regclass('informacion_afip.empresa') IS NULL THEN
            motivo:=format('Falta verificar el padron de empresas del presupuesto %s para el RP %s.',doc.id,p_rp);
            RETURN NEXT; RETURN;
        END IF;
        SELECT count(*) INTO coincidencias FROM informacion_afip.empresa e WHERE e.baja_fecha IS NULL
         AND btrim(e.cuit)=doc.cuit AND btrim(e.sucursal)=doc.suc AND nullif(btrim(e.razon_soc),'') IS NOT NULL;
        IF coincidencias<>1 THEN
            motivo:=format('El presupuesto %s del RP %s requiere una unica empresa activa para el CUIT y sucursal declarados.',doc.id,p_rp);
            RETURN NEXT; RETURN;
        END IF;
        IF doc.id=p_anterior THEN ficha_anterior:=ficha; END IF;
        IF doc.id=p_nuevo THEN ficha_nueva:=ficha; END IF;
    END LOOP;
    IF ficha_anterior IS NULL OR ficha_nueva IS NULL THEN
        motivo:=format('Falta identificar ambas fichas de empresa del RP %s.',p_rp); RETURN NEXT; RETURN;
    END IF;
    SELECT array_agg(d.id_detalle ORDER BY d.id_detalle),array_agg(d.cantidad ORDER BY d.id_detalle),sum(d.precio_total_estimado)
      INTO ids,cantidades,total_previo FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req AND d.baja_fecha IS NULL;
    motivo:=compras.impedimento_prestaciones_cambio(p_req,p_rp,ids,cantidades);
    IF motivo IS NOT NULL THEN RETURN NEXT; RETURN; END IF;
    SELECT min(d.id_detalle) INTO detalle FROM compras.requerimiento_detalle d
      LEFT JOIN compras.prestaciones_rp_por_renglon(p_req,p_rp) m USING(id_detalle)
      LEFT JOIN autorizaciones.reclamos_prestacionales_prestaciones x ON x.id=m.id_rp_prestacion
      JOIN compras.requerimiento_presupuesto a ON a.id_requerimiento_presupuesto=p_anterior
      CROSS JOIN LATERAL compras.reparto_prestacion_cambio_adjudicado(p_req,x.id,x.cantidad::numeric*x.importe::numeric) cargos
     WHERE d.id_requerimiento=p_req AND d.baja_fecha IS NULL AND
       (d.tipo_item NOT IN ('NOMENCLADOR','MEDICAMENTO') OR x.id IS NULL OR coalesce(d.cantidad,0)<=0
        OR (d.id_prestador IS NOT NULL AND d.id_prestador<>ficha_anterior)
        OR d.precio_unitario_estimado IS NULL OR d.precio_unitario_estimado<0
        OR d.precio_total_estimado IS DISTINCT FROM round(d.cantidad*d.precio_unitario_estimado,2)
        OR x.cantidad IS DISTINCT FROM d.cantidad OR x.importe::numeric IS DISTINCT FROM d.precio_unitario_estimado
        OR upper(btrim(x.comprobante_tipo::text)) IS DISTINCT FROM 'OTR'
        OR (x.comprobante_cantidad IS NOT NULL AND x.comprobante_cantidad<>1)
        OR (x.comprobante_importe IS NOT NULL AND x.comprobante_importe::numeric IS DISTINCT FROM total_previo)
        OR (x.comprobante_total IS NOT NULL AND x.comprobante_total::numeric IS DISTINCT FROM total_previo)
        OR btrim(x.comprobante_cuit::text) IS DISTINCT FROM btrim(a.empresa_cuit)
        OR btrim(x.comprobante_cuit_sucursal::text) IS DISTINCT FROM btrim(a.empresa_sucursal)
        OR cargos.impedimento IS NOT NULL OR cargos.ospim IS NULL OR cargos.ps IS NULL
        OR abs(cargos.ospim-coalesce(x.cargo_ospim::numeric,0))>0.01 OR abs(cargos.ps-coalesce(x.cargo_ps::numeric,0))>0.01
        OR abs(cargos.sss-coalesce(x.reconocido_sss::numeric,0))>0.01);
    IF detalle IS NOT NULL OR ids IS NULL THEN
        motivo:=format('Autorizaciones debe conciliar la prestacion, ficha anterior, cantidad, importes y cargos del renglon %s con el RP %s.',detalle,p_rp);
        RETURN NEXT; RETURN;
    END IF;
    area:=NULL;
    RETURN NEXT;
END;
$empresa$;

-- 20261204_solicitud_cambio_adjudicado.sql
CREATE TABLE IF NOT EXISTS compras.requerimiento_cambio_adjudicado (
    id_solicitud serial PRIMARY KEY,
    id_requerimiento integer NOT NULL REFERENCES compras.requerimiento(id_requerimiento),
    id_anterior integer NOT NULL,
    id_nuevo integer NOT NULL,
    id_presupuesto integer NOT NULL,
    proveedor_anterior varchar NOT NULL,
    proveedor_nuevo varchar NOT NULL,
    total_anterior numeric,
    total_nuevo numeric NOT NULL,
    revision varchar(64) NOT NULL,
    revision_comercial varchar(64) NOT NULL,
    situacion varchar NOT NULL CHECK (situacion IN ('PENDIENTE','APLICADA','REEMPLAZADA')),
    motivo varchar(500) NOT NULL CHECK (btrim(motivo) <> ''),
    usuario varchar NOT NULL CHECK (btrim(usuario) <> ''),
    fecha timestamp NOT NULL DEFAULT clock_timestamp(),
    impacto_inicial jsonb NOT NULL,
    area_pendiente varchar,
    consecuencia varchar NOT NULL,
    id_orden_nueva integer,
    revision_resolucion varchar(64),
    motivo_resolucion varchar(500),
    usuario_resolucion varchar,
    fecha_resolucion timestamp,
    impacto_resolucion jsonb,
    seguimiento jsonb NOT NULL DEFAULT '[]'::jsonb,
    UNIQUE (id_requerimiento, revision),
    CHECK (id_anterior > 0 AND id_nuevo > 0 AND id_anterior <> id_nuevo AND id_presupuesto > 0)
);

CREATE UNIQUE INDEX IF NOT EXISTS requerimiento_cambio_adjudicado_pendiente
    ON compras.requerimiento_cambio_adjudicado(id_requerimiento) WHERE situacion = 'PENDIENTE';

CREATE TABLE IF NOT EXISTS compras.requerimiento_cambio_adjudicado_detalle (
    id_solicitud integer NOT NULL REFERENCES compras.requerimiento_cambio_adjudicado(id_solicitud),
    id_detalle integer NOT NULL,
    id_prestacion integer,
    descripcion varchar NOT NULL,
    cantidad_anterior integer,
    unitario_anterior numeric,
    total_anterior numeric,
    cantidad_nueva integer NOT NULL,
    unitario_nuevo numeric NOT NULL,
    total_nuevo numeric NOT NULL,
    PRIMARY KEY(id_solicitud,id_detalle)
);

CREATE OR REPLACE FUNCTION compras.registrar_solicitud_cambio_adjudicado(
    p_req integer, p_anterior integer, p_nuevo integer, p_presupuesto integer,
    p_nombre_anterior varchar, p_nombre_nuevo varchar, p_total_anterior numeric, p_total_nuevo numeric,
    p_revision varchar, p_comercial varchar, p_motivo varchar, p_usuario varchar,
    p_area varchar, p_consecuencia varchar, p_pendiente integer)
RETURNS integer LANGUAGE plpgsql AS $$
DECLARE
    v_previa compras.requerimiento_cambio_adjudicado;
    v_id integer;
    v_impacto jsonb;
BEGIN
    PERFORM 1 FROM compras.requerimiento WHERE id_requerimiento = p_req FOR UPDATE;
    IF NOT FOUND OR nullif(btrim(p_motivo),'') IS NULL OR nullif(btrim(p_usuario),'') IS NULL
            OR length(p_motivo) > 500 OR p_revision !~ '^[0-9a-f]{64}$' OR p_comercial !~ '^[0-9a-f]{64}$' THEN
        RAISE EXCEPTION 'Datos incompletos para registrar la rectificación del adjudicado.';
    END IF;
    SELECT * INTO v_previa FROM compras.requerimiento_cambio_adjudicado
     WHERE id_requerimiento = p_req AND situacion = 'PENDIENTE' FOR UPDATE;
    IF coalesce(v_previa.id_solicitud,0) <> coalesce(p_pendiente,0) THEN
        RAISE EXCEPTION 'Cambió la rectificación pendiente. Vuelva a consultar el expediente.';
    END IF;
    SELECT to_jsonb(i) INTO STRICT v_impacto FROM compras.impacto_cambio_adjudicado(p_req) i;
    v_impacto:=v_impacto||compras.condiciones_rectificacion_oferta(p_req,p_nuevo);
    IF v_previa.id_solicitud IS NOT NULL THEN
        IF v_previa.id_nuevo = p_nuevo AND v_previa.revision_comercial = p_comercial THEN
            IF v_previa.area_pendiente IS DISTINCT FROM nullif(btrim(p_area),'') AND nullif(btrim(p_area),'') IS NOT NULL THEN
                UPDATE compras.requerimiento_cambio_adjudicado
                   SET seguimiento = seguimiento || jsonb_build_array(jsonb_build_object(
                           'fecha',clock_timestamp(),'usuario',p_usuario,'motivo',btrim(p_motivo),
                           'area_anterior',v_previa.area_pendiente,'consecuencia_anterior',v_previa.consecuencia,
                           'area_nueva',p_area,'consecuencia_nueva',p_consecuencia,'impacto',v_impacto)),
                       area_pendiente = p_area, consecuencia = p_consecuencia
                 WHERE id_solicitud = v_previa.id_solicitud;
            END IF;
            RETURN v_previa.id_solicitud;
        END IF;
        UPDATE compras.requerimiento_cambio_adjudicado
           SET situacion = 'REEMPLAZADA', fecha_resolucion = clock_timestamp(), usuario_resolucion = p_usuario,
               motivo_resolucion = p_motivo, impacto_resolucion = v_impacto
         WHERE id_solicitud = v_previa.id_solicitud;
    END IF;
    INSERT INTO compras.requerimiento_cambio_adjudicado
        (id_requerimiento,id_anterior,id_nuevo,id_presupuesto,proveedor_anterior,proveedor_nuevo,
         total_anterior,total_nuevo,revision,revision_comercial,situacion,motivo,usuario,
         impacto_inicial,area_pendiente,consecuencia)
    VALUES (p_req,p_anterior,p_nuevo,p_presupuesto,p_nombre_anterior,p_nombre_nuevo,
            p_total_anterior,p_total_nuevo,p_revision,p_comercial,'PENDIENTE',btrim(p_motivo),p_usuario,
            v_impacto,nullif(btrim(p_area),''),p_consecuencia)
    RETURNING id_solicitud INTO v_id;
    RETURN v_id;
END;
$$;

CREATE OR REPLACE FUNCTION compras.finalizar_solicitud_cambio_adjudicado(
    p_req integer,p_id integer,p_revision varchar,p_usuario varchar,p_motivo varchar,p_oc integer)
RETURNS boolean LANGUAGE plpgsql AS $$
DECLARE
    v_rp integer;
BEGIN
    UPDATE compras.requerimiento_cambio_adjudicado s
       SET situacion = 'APLICADA', revision_resolucion = p_revision, usuario_resolucion = p_usuario,
           fecha_resolucion = clock_timestamp(), motivo_resolucion = btrim(p_motivo),
           id_orden_nueva = nullif(p_oc,0),
           impacto_resolucion = (SELECT to_jsonb(i) FROM compras.impacto_cambio_adjudicado(p_req) i)
     WHERE s.id_solicitud = p_id AND s.id_requerimiento = p_req AND s.situacion = 'PENDIENTE'
    RETURNING (impacto_resolucion->>'id_reclamo_prestacional')::integer INTO v_rp;
    IF NOT FOUND THEN RETURN false; END IF;
    PERFORM compras.retirar_preparacion_por_cambio_adjudicado(p_req,coalesce(v_rp,0),p_usuario,p_motivo);
    RETURN true;
END;
$$;

CREATE OR REPLACE FUNCTION compras.pendientes_cambio_adjudicado(p_requerimientos integer[])
RETURNS TABLE (id_requerimiento integer, area_pendiente varchar) LANGUAGE sql STABLE AS $$
    SELECT s.id_requerimiento, s.area_pendiente FROM compras.requerimiento_cambio_adjudicado s
     WHERE s.situacion = 'PENDIENTE' AND s.id_requerimiento = ANY(p_requerimientos);
$$;

-- Desde la apertura de la primera solicitud, la comparativa archivada del RP conserva sus bytes.
CREATE OR REPLACE FUNCTION compras.tiene_rectificacion_adjudicado(p_requerimiento integer)
RETURNS boolean LANGUAGE sql STABLE AS $func$
    SELECT EXISTS (SELECT 1 FROM compras.requerimiento_cambio_adjudicado
                    WHERE id_requerimiento = p_requerimiento);
$func$;

-- 20261204_cambio_empresa_adjudicada.sql
SET LOCAL lock_timeout = '5s';

CREATE TABLE IF NOT EXISTS compras.requerimiento_cambio_empresa (
    id_solicitud serial PRIMARY KEY,
    id_requerimiento integer NOT NULL REFERENCES compras.requerimiento(id_requerimiento),
    id_anterior integer NOT NULL, id_nuevo integer NOT NULL CHECK (id_nuevo > 0),
    empresa_anterior varchar NOT NULL, empresa_nueva varchar NOT NULL,
    cuit_anterior varchar, sucursal_anterior varchar,
    cuit_nuevo varchar NOT NULL, sucursal_nueva varchar NOT NULL,
    id_archivo bigint NOT NULL, version_pdf varchar(100) NOT NULL, sha_pdf varchar(64) NOT NULL,
    revision varchar(64) NOT NULL, renglones jsonb NOT NULL,
    total_anterior numeric, total_nuevo numeric NOT NULL,
    motivo varchar(500) NOT NULL, usuario varchar(100) NOT NULL,
    fecha timestamp NOT NULL DEFAULT clock_timestamp(),
    situacion varchar(16) NOT NULL CHECK (situacion IN ('EN_CURSO','PENDIENTE','APLICADA','REEMPLAZADA')),
    area varchar, consecuencia varchar NOT NULL,
    area_inicial varchar, consecuencia_inicial varchar NOT NULL,
    id_orden_anterior integer, id_orden_nueva integer,
    usuario_resolucion varchar(100), fecha_resolucion timestamp, motivo_resolucion varchar(500),
    transaccion bigint NOT NULL
);
DO $compatibilidad$
DECLARE c record;
BEGIN
    FOR c IN SELECT conname FROM pg_constraint WHERE conrelid='compras.requerimiento_cambio_empresa'::regclass
        AND contype='c' AND pg_get_constraintdef(oid) LIKE '%id_nuevo <> id_anterior%' LOOP
        EXECUTE format('ALTER TABLE compras.requerimiento_cambio_empresa DROP CONSTRAINT %I',c.conname);
    END LOOP;
END;
$compatibilidad$;
CREATE UNIQUE INDEX IF NOT EXISTS cambio_empresa_pendiente_req ON compras.requerimiento_cambio_empresa(id_requerimiento)
 WHERE situacion IN ('PENDIENTE','EN_CURSO');

CREATE OR REPLACE FUNCTION compras.verificar_fin_cambio_empresa()
RETURNS trigger LANGUAGE plpgsql AS $fin$
BEGIN
    IF EXISTS (SELECT 1 FROM compras.requerimiento_cambio_empresa s
                WHERE s.id_solicitud=NEW.id_solicitud AND s.situacion='EN_CURSO') THEN
        RAISE EXCEPTION 'Falta completar el cambio de empresa y vincular la OC sustituta.';
    END IF;
    RETURN NULL;
END;
$fin$;
DROP TRIGGER IF EXISTS verificar_fin_cambio_empresa ON compras.requerimiento_cambio_empresa;
CREATE CONSTRAINT TRIGGER verificar_fin_cambio_empresa AFTER INSERT OR UPDATE ON compras.requerimiento_cambio_empresa
 DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE PROCEDURE compras.verificar_fin_cambio_empresa();

CREATE OR REPLACE FUNCTION compras.renglones_precio_cambio_empresa(p_req integer, p_orden integer)
RETURNS TABLE(id_detalle integer,cantidad integer,unitario_anterior numeric,descripcion varchar,cantidad_anterior numeric)
LANGUAGE sql STABLE AS $renglones$
    SELECT d.id_detalle, d.cantidad::integer,
           CASE WHEN o.id>0 THEN od.precio_unitario ELSE d.precio_unitario_estimado END::numeric,
           coalesce(nullif(CASE WHEN to_jsonb(d)->>'tipo_item'='MEDICAMENTO' THEN to_jsonb(d)->>'nombre_medicamento'
                                ELSE to_jsonb(d)->>'descripcion_nomenclador' END,''),
                    nullif(to_jsonb(d)->>'observaciones',''),'')::varchar,
           CASE WHEN o.id>0 THEN od.cantidad ELSE d.cantidad END::numeric
      FROM compras.requerimiento_detalle d
      CROSS JOIN (SELECT coalesce(p_orden,(SELECT oc.id_orden_compra FROM compras.orden_compra oc
                         WHERE oc.id_requerimiento=p_req AND oc.baja_fecha IS NULL),0) AS id) o
      LEFT JOIN compras.orden_compra_detalle od ON od.id_orden_compra=o.id AND od.id_requerimiento_detalle=d.id_detalle
     WHERE d.id_requerimiento=p_req AND d.baja_fecha IS NULL ORDER BY d.id_detalle;
$renglones$;

CREATE OR REPLACE FUNCTION compras.previsualizar_cambio_empresa(p_req integer, p_documento integer)
RETURNS TABLE(revision varchar,id_anterior integer,id_orden integer,version_orden integer,area varchar,consecuencia varchar)
LANGUAGE plpgsql AS $previa$
DECLARE
    impacto record; anterior compras.requerimiento_presupuesto%ROWTYPE; nueva compras.requerimiento_presupuesto%ROWTYPE;
    detalle jsonb; ultima integer; identidad record; padrones jsonb;
BEGIN
    SELECT * INTO impacto FROM compras.impacto_cambio_adjudicado(p_req);
    IF NOT FOUND THEN RAISE EXCEPTION 'No se encontro el requerimiento.'; END IF;
    SELECT * INTO STRICT anterior FROM compras.requerimiento_presupuesto
     WHERE id_requerimiento=p_req AND tipo_documento=3 AND baja_fecha IS NULL AND empresa_adjudicada;
    SELECT * INTO nueva FROM compras.requerimiento_presupuesto WHERE id_requerimiento=p_req AND tipo_documento=3
      AND id_requerimiento_presupuesto=p_documento AND baja_fecha IS NULL;
    IF NOT FOUND OR coalesce(nueva.dl_file_entry_id,0)<=0 OR nullif(btrim(nueva.empresa_cuit),'') IS NULL
       OR nullif(btrim(nueva.empresa_sucursal),'') IS NULL THEN
        RAISE EXCEPTION 'Seleccione un presupuesto vigente de empresa del mismo requerimiento.';
    END IF;
    IF nueva.empresa_adjudicada AND EXISTS(SELECT 1 FROM compras.requerimiento_presupuesto p
        WHERE p.id_requerimiento=p_req AND p.tipo_documento=3 AND p.baja_fecha IS NULL AND NOT p.empresa_adjudicada
          AND p.empresa_cuit=nueva.empresa_cuit AND coalesce(p.empresa_sucursal,'')=coalesce(nueva.empresa_sucursal,'')) THEN
        RAISE EXCEPTION 'Seleccione la nueva oferta vigente de esa empresa.';
    END IF;
    id_anterior:=anterior.id_requerimiento_presupuesto;
    id_orden:=coalesce(impacto.id_orden_compra,0);
    SELECT o.version_edicion INTO version_orden FROM compras.orden_compra o WHERE o.id_orden_compra=id_orden;
    version_orden:=coalesce(version_orden,0);
    area:=impacto.area_pendiente;
    consecuencia:=impacto.consecuencia;
    IF area IS NULL AND (nullif(btrim(anterior.empresa_cuit),'') IS NULL OR nullif(btrim(anterior.empresa_sucursal),'') IS NULL) THEN
        area:='Compras'; consecuencia:='Falta identificar el CUIT y la sucursal del presupuesto adjudicado de origen.';
    ELSIF area IS NULL AND impacto.id_reclamo_prestacional>0 THEN
        SELECT * INTO STRICT identidad FROM compras.conciliar_empresa_con_rp(p_req,impacto.id_reclamo_prestacional,id_anterior,p_documento,id_orden);
        area:=identidad.area; padrones:=to_jsonb(identidad);
        IF area IS NOT NULL THEN consecuencia:=identidad.motivo; END IF;
    ELSIF area IS NULL THEN
        consecuencia:=CASE WHEN id_orden>0 THEN 'Sustituir la OC '||id_orden||' y conservar su historial.'
                           ELSE 'Actualizar la empresa y los importes conservando el estado del requerimiento.' END;
    END IF;
    SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle) INTO detalle FROM compras.renglones_precio_cambio_empresa(p_req,id_orden) d;
    IF detalle IS NULL THEN RAISE EXCEPTION 'No hay renglones vigentes para transcribir el presupuesto.'; END IF;
    SELECT max(s.id_solicitud) INTO ultima FROM compras.requerimiento_cambio_empresa s
      WHERE s.id_requerimiento=p_req AND s.situacion IN ('APLICADA','PENDIENTE','REEMPLAZADA');
    revision:=md5(jsonb_build_array(impacto.huella_impacto,to_jsonb(anterior),to_jsonb(nueva),detalle,ultima,padrones)::text);
    RETURN NEXT;
EXCEPTION WHEN NO_DATA_FOUND OR TOO_MANY_ROWS THEN
    RAISE EXCEPTION 'Debe haber una unica empresa adjudicada vigente en el requerimiento.';
END;
$previa$;

CREATE OR REPLACE FUNCTION compras.iniciar_cambio_empresa(p_req integer,p_documento integer,p_revision varchar,
    p_version_pdf varchar,p_sha_pdf varchar,p_usuario varchar,p_motivo varchar,p_ids integer[],p_unitarios numeric[])
RETURNS TABLE(id_solicitud integer,situacion varchar,id_orden integer,version_orden integer,area varchar,consecuencia varchar)
LANGUAGE plpgsql AS $inicio$
DECLARE
    vista record; previo compras.requerimiento_cambio_empresa%ROWTYPE;
    nuevo compras.requerimiento_presupuesto%ROWTYPE; viejo compras.requerimiento_presupuesto%ROWTYPE;
    desglose jsonb; faltantes integer; nuevos integer; total_previo numeric; total_propuesto numeric;
BEGIN
    IF nullif(btrim(p_usuario),'') IS NULL OR length(p_usuario)>100 OR nullif(btrim(p_motivo),'') IS NULL OR length(p_motivo)>500
       OR nullif(btrim(p_version_pdf),'') IS NULL OR length(p_version_pdf)>100
       OR p_sha_pdf IS NULL OR p_sha_pdf !~ '^[a-f0-9]{64}$' OR p_revision IS NULL OR p_revision !~ '^[a-f0-9]{32}$'
       OR coalesce(array_length(p_ids,1),0)=0 OR array_length(p_ids,1) IS DISTINCT FROM array_length(p_unitarios,1)
       OR array_ndims(p_ids)<>1 OR array_ndims(p_unitarios)<>1 OR array_lower(p_ids,1)<>1 OR array_lower(p_unitarios,1)<>1
       OR EXISTS (SELECT 1 FROM unnest(p_ids) AS x(id) GROUP BY x.id HAVING x.id IS NULL OR count(*)<>1)
       OR EXISTS (SELECT 1 FROM unnest(p_unitarios) AS x(precio) WHERE x.precio IS NULL OR x.precio='NaN'::numeric
                    OR x.precio<0 OR x.precio<>round(x.precio,2)) THEN
        RAISE EXCEPTION 'Revise el motivo, la version del presupuesto y el importe de cada renglon.';
    END IF;
    IF NOT compras.bloquear_impacto_cambio_adjudicado(p_req) THEN RAISE EXCEPTION 'No se encontro el requerimiento.'; END IF;
    -- Repetir el mismo POST confirmado conserva el resultado aun si el ganador ya cambio.
    SELECT s.* INTO previo FROM compras.requerimiento_cambio_empresa s WHERE s.id_requerimiento=p_req AND s.id_nuevo=p_documento
       AND s.revision=p_revision AND s.version_pdf=p_version_pdf AND s.sha_pdf=p_sha_pdf AND s.situacion IN ('APLICADA','PENDIENTE')
       AND jsonb_array_length(s.renglones)=array_length(p_ids,1)
       AND NOT EXISTS (SELECT 1 FROM jsonb_array_elements(s.renglones) j
                        WHERE (j->>'id_detalle')::integer<>ALL(p_ids)
                          OR (j->>'unitario_nuevo')::numeric IS DISTINCT FROM p_unitarios[array_position(p_ids,(j->>'id_detalle')::integer)])
       ORDER BY s.id_solicitud DESC LIMIT 1;
    IF FOUND THEN
        RETURN QUERY SELECT previo.id_solicitud,previo.situacion,coalesce(previo.id_orden_anterior,0),0,previo.area,previo.consecuencia;
        RETURN;
    END IF;
    SELECT * INTO STRICT vista FROM compras.previsualizar_cambio_empresa(p_req,p_documento);
    IF p_revision<>vista.revision THEN RAISE EXCEPTION 'La adjudicacion o sus antecedentes cambiaron. Consulte nuevamente.'; END IF;

    SELECT jsonb_agg(jsonb_build_object('id_detalle',d.id_detalle,'descripcion',d.descripcion,'cantidad',d.cantidad,
                   'cantidad_anterior',d.cantidad_anterior,'unitario_anterior',d.unitario_anterior,
                   'total_anterior',round(d.cantidad_anterior*d.unitario_anterior,2),'unitario_nuevo',p_unitarios[pos.i],
                   'total_nuevo',round(d.cantidad*p_unitarios[pos.i],2)) ORDER BY d.id_detalle),
           count(*) FILTER(WHERE pos.i IS NULL OR d.cantidad IS NULL OR d.cantidad<=0),count(*),
           CASE WHEN count(d.cantidad_anterior*d.unitario_anterior)=count(*) THEN sum(round(d.cantidad_anterior*d.unitario_anterior,2)) END,
           sum(round(d.cantidad*p_unitarios[pos.i],2))
      INTO desglose,faltantes,nuevos,total_previo,total_propuesto
      FROM compras.renglones_precio_cambio_empresa(p_req,vista.id_orden) d
      CROSS JOIN LATERAL (SELECT array_position(p_ids,d.id_detalle) AS i) pos;
    IF faltantes<>0 OR nuevos<>array_length(p_ids,1) OR total_propuesto IS NULL THEN
        RAISE EXCEPTION 'El desglose debe identificar una vez cada renglon vigente con su cantidad.';
    END IF;
    IF vista.id_anterior=p_documento AND NOT EXISTS(SELECT 1 FROM jsonb_array_elements(desglose) j
            WHERE (j->>'unitario_anterior')::numeric IS DISTINCT FROM (j->>'unitario_nuevo')::numeric) THEN
        RAISE EXCEPTION 'El presupuesto y sus importes ya son los adjudicados.';
    END IF;
    SELECT s.* INTO previo FROM compras.requerimiento_cambio_empresa s WHERE s.id_requerimiento=p_req AND s.situacion='PENDIENTE' FOR UPDATE;
    IF FOUND AND previo.id_anterior=vista.id_anterior AND previo.id_nuevo=p_documento AND previo.version_pdf=p_version_pdf
       AND previo.sha_pdf=p_sha_pdf AND previo.renglones=desglose THEN
        id_solicitud:=previo.id_solicitud;
        UPDATE compras.requerimiento_cambio_empresa s SET revision=p_revision,area=vista.area,consecuencia=vista.consecuencia,
            situacion=CASE WHEN vista.area IS NULL THEN 'EN_CURSO' ELSE 'PENDIENTE' END, transaccion=txid_current(),
            id_orden_anterior=nullif(vista.id_orden,0), motivo_resolucion=btrim(p_motivo)
         WHERE s.id_solicitud=previo.id_solicitud;
    ELSE
        IF previo.id_solicitud IS NOT NULL THEN
            UPDATE compras.requerimiento_cambio_empresa s SET situacion='REEMPLAZADA',fecha_resolucion=clock_timestamp(),
                  usuario_resolucion=btrim(p_usuario),motivo_resolucion=btrim(p_motivo) WHERE s.id_solicitud=previo.id_solicitud;
        END IF;
        SELECT * INTO STRICT viejo FROM compras.requerimiento_presupuesto WHERE id_requerimiento_presupuesto=vista.id_anterior;
        SELECT * INTO STRICT nuevo FROM compras.requerimiento_presupuesto WHERE id_requerimiento_presupuesto=p_documento;
        INSERT INTO compras.requerimiento_cambio_empresa AS s(id_requerimiento,id_anterior,id_nuevo,empresa_anterior,empresa_nueva,
             cuit_anterior,sucursal_anterior,cuit_nuevo,sucursal_nueva,id_archivo,version_pdf,sha_pdf,revision,renglones,
             total_anterior,total_nuevo,motivo,usuario,situacion,area,consecuencia,area_inicial,consecuencia_inicial,id_orden_anterior,transaccion)
        VALUES(p_req,vista.id_anterior,p_documento,coalesce(nullif(viejo.descripcion_empresa,''),viejo.empresa_cuit,'Presupuesto '||vista.id_anterior),
             coalesce(nullif(nuevo.descripcion_empresa,''),nuevo.empresa_cuit),viejo.empresa_cuit,viejo.empresa_sucursal,
             nuevo.empresa_cuit,nuevo.empresa_sucursal,nuevo.dl_file_entry_id,p_version_pdf,p_sha_pdf,p_revision,desglose,
             total_previo,total_propuesto,btrim(p_motivo),btrim(p_usuario),
             CASE WHEN vista.area IS NULL THEN 'EN_CURSO' ELSE 'PENDIENTE' END,vista.area,vista.consecuencia,vista.area,vista.consecuencia,nullif(vista.id_orden,0),txid_current())
        RETURNING s.id_solicitud INTO id_solicitud;
    END IF;
    situacion:=CASE WHEN vista.area IS NULL THEN 'EN_CURSO' ELSE 'PENDIENTE' END;
    id_orden:=vista.id_orden; version_orden:=vista.version_orden; area:=vista.area; consecuencia:=vista.consecuencia;
    RETURN NEXT;
END;
$inicio$;

CREATE OR REPLACE FUNCTION compras.aplicar_cambio_empresa(p_req integer,p_solicitud integer,p_usuario varchar)
RETURNS integer LANGUAGE plpgsql AS $aplicar$
DECLARE
    s compras.requerimiento_cambio_empresa%ROWTYPE;
    cantidad integer;
    impacto record;
    identidad record;
    archivadas integer;
    anteriores jsonb;
    posteriores jsonb;
BEGIN
    SELECT * INTO STRICT s FROM compras.requerimiento_cambio_empresa WHERE id_solicitud=p_solicitud AND id_requerimiento=p_req FOR UPDATE;
    IF s.transaccion<>txid_current() OR s.situacion<>'EN_CURSO' OR nullif(btrim(p_usuario),'') IS NULL
       OR NOT EXISTS (SELECT 1 FROM compras.requerimiento_presupuesto d WHERE d.id_requerimiento=p_req
                      AND d.id_requerimiento_presupuesto=s.id_anterior AND d.empresa_adjudicada AND d.baja_fecha IS NULL)
       OR (s.id_orden_anterior IS NOT NULL AND NOT EXISTS (SELECT 1 FROM compras.orden_compra_sustitucion oc
                        WHERE oc.id_orden_anterior=s.id_orden_anterior AND oc.id_orden_nueva IS NULL)) THEN
        RAISE EXCEPTION 'La preparacion del cambio de empresa no esta vigente en esta transaccion.';
    END IF;
    SELECT * INTO STRICT impacto FROM compras.impacto_cambio_adjudicado(p_req);
    IF impacto.id_reclamo_prestacional>0 THEN
        IF impacto.area_pendiente IS NOT NULL THEN RAISE EXCEPTION '%',impacto.consecuencia; END IF;
        IF NOT impacto.rp_vigente OR impacto.id_orden_compra IS NOT NULL THEN
            RAISE EXCEPTION 'El RP o la OC ya no coinciden con la preparacion confirmada.';
        END IF;
        SELECT * INTO STRICT identidad FROM compras.conciliar_empresa_con_rp(p_req,impacto.id_reclamo_prestacional,s.id_anterior,s.id_nuevo,0);
        IF identidad.area IS NOT NULL THEN RAISE EXCEPTION '%',identidad.motivo; END IF;
        anteriores:=impacto.valores_prestaciones;
        WITH nuevos AS (
            SELECT m.id_rp_prestacion,j.unitario_nuevo,c.ospim,c.ps,c.imesa,c.sss
              FROM jsonb_to_recordset(s.renglones) AS j(id_detalle integer,unitario_nuevo numeric,total_nuevo numeric)
              JOIN compras.prestaciones_rp_por_renglon(p_req,impacto.id_reclamo_prestacional) m USING(id_detalle)
              CROSS JOIN LATERAL compras.reparto_prestacion_cambio_adjudicado(p_req,m.id_rp_prestacion,j.total_nuevo) c
             WHERE c.impedimento IS NULL
        )
        UPDATE autorizaciones.reclamos_prestacionales_prestaciones x
           SET importe=n.unitario_nuevo,cargo_ospim=n.ospim,cargo_ps=n.ps,cargo_imesa=n.imesa,reconocido_sss=n.sss,
               comprobante_cuit=s.cuit_nuevo,comprobante_cuit_sucursal=s.sucursal_nueva,
               comprobante_cantidad=1,comprobante_importe=s.total_nuevo,comprobante_total=s.total_nuevo
          FROM nuevos n WHERE x.id=n.id_rp_prestacion AND x.id_reclamo_prestacional=impacto.id_reclamo_prestacional AND x.baja_fecha IS NULL;
        GET DIAGNOSTICS cantidad=ROW_COUNT;
        IF cantidad<>jsonb_array_length(s.renglones) THEN RAISE EXCEPTION 'Cambio el conjunto de prestaciones del RP.'; END IF;
        -- Los presupuestos de empresa conservan id_prestador nulo; una referencia previa de detalle cambia con su ficha.
        UPDATE compras.requerimiento_detalle SET id_prestador=identidad.ficha_nueva
         WHERE id_requerimiento=p_req AND baja_fecha IS NULL AND id_prestador=identidad.ficha_anterior;
        posteriores:=compras.valores_prestaciones_cambio_adjudicado(p_req);
        UPDATE compras.requerimiento_cambio_empresa SET renglones=(
            SELECT jsonb_agg(j||jsonb_build_object('ficha_anterior',identidad.ficha_anterior,'ficha_nueva',identidad.ficha_nueva,
                     'rp_anterior',a,'rp_nuevo',n) ORDER BY m.id_detalle)
              FROM jsonb_array_elements(s.renglones) j JOIN compras.prestaciones_rp_por_renglon(p_req,impacto.id_reclamo_prestacional) m
                ON m.id_detalle=(j->>'id_detalle')::integer
              JOIN jsonb_array_elements(anteriores) a ON (a->>'id')::integer=m.id_rp_prestacion
              JOIN jsonb_array_elements(posteriores) n ON (n->>'id')::integer=m.id_rp_prestacion)
         WHERE id_solicitud=p_solicitud;
        PERFORM compras.retirar_preparacion_por_cambio_adjudicado(p_req,impacto.id_reclamo_prestacional,p_usuario,s.motivo);
    END IF;
    archivadas:=compras.preparar_cambio_oferta_empresa(p_req,s.id_nuevo,p_usuario);
    IF compras.quitar_adjudicacion_empresas(p_req)+archivadas<1 THEN
        RAISE EXCEPTION 'Ya no hay una adjudicacion anterior para sustituir.';
    END IF;
    IF compras.marcar_cotizacion_empresa(s.id_nuevo,p_req)<>1 THEN
        RAISE EXCEPTION 'No se pudo actualizar la cotizacion de empresa seleccionada.';
    END IF;
    UPDATE compras.requerimiento_detalle d
       SET precio_unitario_estimado=j.unitario_nuevo,precio_total_estimado=j.total_nuevo,
           modi_usr=btrim(p_usuario),modi_fecha=clock_timestamp()
      FROM jsonb_to_recordset(s.renglones) AS j(id_detalle integer,cantidad integer,unitario_nuevo numeric,total_nuevo numeric)
     WHERE d.id_requerimiento=p_req AND d.id_detalle=j.id_detalle AND d.cantidad=j.cantidad AND d.baja_fecha IS NULL;
    GET DIAGNOSTICS cantidad=ROW_COUNT;
    IF cantidad<>jsonb_array_length(s.renglones) THEN RAISE EXCEPTION 'Cambió el detalle del requerimiento.'; END IF;
    RETURN 1;
END;
$aplicar$;

CREATE OR REPLACE FUNCTION compras.finalizar_cambio_empresa(p_req integer,p_solicitud integer,p_orden_nueva integer,p_usuario varchar)
RETURNS integer LANGUAGE plpgsql AS $finalizar$
DECLARE s compras.requerimiento_cambio_empresa%ROWTYPE;
BEGIN
    SELECT * INTO STRICT s FROM compras.requerimiento_cambio_empresa WHERE id_solicitud=p_solicitud AND id_requerimiento=p_req FOR UPDATE;
    IF s.situacion<>'EN_CURSO' OR s.transaccion<>txid_current() OR nullif(btrim(p_usuario),'') IS NULL OR p_orden_nueva IS NULL
       OR NOT EXISTS (SELECT 1 FROM compras.requerimiento_presupuesto d WHERE d.id_requerimiento=p_req
             AND d.id_requerimiento_presupuesto=s.id_nuevo AND d.empresa_adjudicada AND d.baja_fecha IS NULL)
       OR (s.id_orden_anterior IS NULL AND p_orden_nueva<>0)
       OR (s.id_orden_anterior IS NOT NULL AND NOT EXISTS (
              SELECT 1 FROM compras.orden_compra_sustitucion oc WHERE oc.id_orden_anterior=s.id_orden_anterior AND oc.id_orden_nueva=p_orden_nueva)) THEN
        RAISE EXCEPTION 'La adjudicacion y su orden sustituta deben quedar confirmadas juntas.';
    END IF;
    UPDATE compras.requerimiento_cambio_empresa SET situacion='APLICADA',id_orden_nueva=nullif(p_orden_nueva,0),
          usuario_resolucion=btrim(p_usuario),fecha_resolucion=clock_timestamp() WHERE id_solicitud=p_solicitud;
    PERFORM compras.actualizar_solicitud_autorizacion(p_req,'EMPRESA',p_solicitud::bigint,p_usuario);
    RETURN 1;
END;
$finalizar$;

CREATE OR REPLACE FUNCTION compras.historial_cambio_empresa(p_req integer)
RETURNS SETOF compras.requerimiento_cambio_empresa LANGUAGE sql STABLE AS $historial$
    SELECT s.* FROM compras.requerimiento_cambio_empresa s WHERE s.id_requerimiento=p_req ORDER BY s.id_solicitud DESC;
$historial$;

CREATE OR REPLACE FUNCTION compras.tiene_rectificacion_adjudicado(p_requerimiento integer)
RETURNS boolean LANGUAGE sql STABLE AS $consulta$
    SELECT EXISTS(SELECT 1 FROM compras.requerimiento_cambio_adjudicado WHERE id_requerimiento=p_requerimiento)
        OR EXISTS(SELECT 1 FROM compras.requerimiento_cambio_empresa WHERE id_requerimiento=p_requerimiento);
$consulta$;

CREATE OR REPLACE FUNCTION compras.pendientes_cambio_adjudicado(p_requerimientos integer[])
RETURNS TABLE(id_requerimiento integer,area_pendiente varchar) LANGUAGE sql STABLE AS $areas$
    SELECT s.id_requerimiento,s.area_pendiente FROM compras.requerimiento_cambio_adjudicado s
     WHERE s.situacion='PENDIENTE' AND s.id_requerimiento=ANY(p_requerimientos)
    UNION ALL
    SELECT s.id_requerimiento,s.area FROM compras.requerimiento_cambio_empresa s
     WHERE s.situacion='PENDIENTE' AND s.id_requerimiento=ANY(p_requerimientos);
$areas$;

-- 20261209_ofertas_rectificacion.sql
CREATE TABLE IF NOT EXISTS compras.requerimiento_oferta_version (
    id_version bigserial PRIMARY KEY,
    id_requerimiento integer NOT NULL REFERENCES compras.requerimiento(id_requerimiento),
    id_prestador integer NOT NULL,
    id_comparativa integer,
    id_presupuesto integer,
    cabecera jsonb NOT NULL,
    detalles jsonb NOT NULL,
    documento jsonb,
    vigente boolean NOT NULL DEFAULT true,
    aplicada boolean NOT NULL DEFAULT false,
    renglones_adjudicados jsonb,
    usuario varchar(100) NOT NULL CHECK (btrim(usuario) <> ''),
    fecha timestamp NOT NULL DEFAULT clock_timestamp()
);
CREATE UNIQUE INDEX IF NOT EXISTS requerimiento_oferta_vigente
    ON compras.requerimiento_oferta_version(id_requerimiento,id_prestador) WHERE vigente;
CREATE UNIQUE INDEX IF NOT EXISTS requerimiento_oferta_aplicada
    ON compras.requerimiento_oferta_version(id_requerimiento) WHERE aplicada;

CREATE OR REPLACE FUNCTION compras.registrar_version_oferta(p_req integer,p_prestador integer,p_usuario varchar)
RETURNS bigint LANGUAGE plpgsql AS $version$
DECLARE
    req compras.requerimiento%ROWTYPE;
    anterior compras.requerimiento_oferta_version%ROWTYPE;
    cab jsonb;
    filas jsonb;
    doc jsonb;
    identidad bigint;
    es_adjudicado boolean;
BEGIN
    SELECT * INTO STRICT req FROM compras.requerimiento WHERE id_requerimiento=p_req FOR UPDATE;
    IF req.baja_fecha IS NOT NULL OR req.estado NOT IN (1,2,3,4,5,6,7)
       OR coalesce(p_prestador,0)<=0 OR nullif(btrim(p_usuario),'') IS NULL OR length(p_usuario)>100 THEN
        RAISE EXCEPTION 'El expediente no admite registrar la oferta.';
    END IF;
    IF (SELECT count(*) FROM compras.requerimiento_presupuesto
         WHERE id_requerimiento=p_req AND id_prestador=p_prestador AND tipo_documento=1 AND baja_fecha IS NULL)>1 THEN
        RAISE EXCEPTION 'Hay varios presupuestos vigentes del prestador. Revise los originales.';
    END IF;
    SELECT to_jsonb(c)-'modi_fecha'-'modi_usr' INTO cab FROM compras.requerimiento_comparativa c
     WHERE c.id_requerimiento=p_req AND c.id_prestador=p_prestador;
    SELECT to_jsonb(d) INTO doc FROM compras.requerimiento_presupuesto d
     WHERE d.id_requerimiento=p_req AND d.id_prestador=p_prestador AND d.tipo_documento=1 AND d.baja_fecha IS NULL;
    es_adjudicado:=NOT EXISTS (SELECT 1 FROM compras.requerimiento_oferta_version WHERE id_requerimiento=p_req AND aplicada)
        AND (req.estado IN (3,4,5,6,7) OR EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional
                                               WHERE id_requerimiento=p_req AND baja_fecha IS NULL))
        AND EXISTS (SELECT 1 FROM compras.requerimiento_detalle WHERE id_requerimiento=p_req AND baja_fecha IS NULL AND id_prestador=p_prestador)
        AND NOT EXISTS (SELECT 1 FROM compras.requerimiento_detalle WHERE id_requerimiento=p_req AND baja_fecha IS NULL
                         AND id_prestador IS DISTINCT FROM p_prestador);
    IF cab IS NULL AND doc IS NULL AND NOT es_adjudicado THEN RETURN 0; END IF;
    SELECT coalesce(jsonb_agg((to_jsonb(d)-'modi_fecha'-'modi_usr')||jsonb_build_object(
            'codigo',etiqueta.codigo,'descripcion',etiqueta.descripcion) ORDER BY d.id_detalle),'[]'::jsonb)
      INTO filas FROM compras.requerimiento_comparativa_detalle d
      JOIN compras.requerimiento_comparativa c USING(id_comparativa)
      LEFT JOIN LATERAL (
          SELECT coalesce(to_jsonb(r)->>'codigo_nomenclador',to_jsonb(r)->>'troquel') AS codigo,
                 coalesce(to_jsonb(r)->>'descripcion_nomenclador',to_jsonb(r)->>'nombre_medicamento',to_jsonb(r)->>'observaciones') AS descripcion
          FROM compras.requerimiento_detalle r WHERE r.id_requerimiento=p_req AND r.id_prestacion=d.id_prestacion
          ORDER BY r.baja_fecha NULLS FIRST,r.id_detalle DESC LIMIT 1
      ) etiqueta ON true
      WHERE c.id_requerimiento=p_req AND c.id_prestador=p_prestador;
    cab:=coalesce(cab,'{}'::jsonb);
    SELECT * INTO anterior FROM compras.requerimiento_oferta_version
     WHERE id_requerimiento=p_req AND id_prestador=p_prestador AND vigente FOR UPDATE;
    IF FOUND AND anterior.cabecera=cab AND anterior.detalles=filas AND anterior.documento IS NOT DISTINCT FROM doc THEN
        IF es_adjudicado THEN
            UPDATE compras.requerimiento_oferta_version SET aplicada=true,
                   renglones_adjudicados=(SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle)
                                           FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req
                                             AND (d.baja_fecha IS NULL OR d.baja_por_adjudicacion IS TRUE))
             WHERE id_version=anterior.id_version;
        END IF;
        RETURN anterior.id_version;
    END IF;
    UPDATE compras.requerimiento_oferta_version SET vigente=false
     WHERE id_requerimiento=p_req AND id_prestador=p_prestador AND vigente;
    INSERT INTO compras.requerimiento_oferta_version
        (id_requerimiento,id_prestador,id_comparativa,id_presupuesto,cabecera,detalles,documento,aplicada,renglones_adjudicados,usuario)
    VALUES(p_req,p_prestador,(cab->>'id_comparativa')::integer,(doc->>'id_requerimiento_presupuesto')::integer,
           cab,filas,doc,es_adjudicado,CASE WHEN es_adjudicado THEN
               (SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle) FROM compras.requerimiento_detalle d
                 WHERE d.id_requerimiento=p_req AND (d.baja_fecha IS NULL OR d.baja_por_adjudicacion IS TRUE)) END,btrim(p_usuario))
    RETURNING id_version INTO identidad;
    RETURN identidad;
END;
$version$;

CREATE OR REPLACE FUNCTION compras.tiene_oferta_pendiente_adjudicacion(p_req integer)
RETURNS boolean LANGUAGE sql STABLE AS $pendiente$
    SELECT EXISTS (SELECT 1 FROM compras.requerimiento_oferta_version a
                    JOIN compras.requerimiento_oferta_version v USING(id_requerimiento,id_prestador)
                   WHERE a.id_requerimiento=p_req AND a.aplicada AND v.vigente AND a.id_version<>v.id_version);
$pendiente$;

CREATE OR REPLACE FUNCTION compras.marcar_oferta_adjudicada(p_req integer,p_prestador integer,p_usuario varchar)
RETURNS bigint LANGUAGE plpgsql AS $adjudicada$
DECLARE version bigint;
BEGIN
    version:=compras.registrar_version_oferta(p_req,p_prestador,p_usuario);
    IF version<=0 THEN RAISE EXCEPTION 'Falta identificar la version de la oferta adjudicada.'; END IF;
    UPDATE compras.requerimiento_oferta_version SET aplicada=false WHERE id_requerimiento=p_req AND aplicada;
    UPDATE compras.requerimiento_oferta_version SET aplicada=true,
           renglones_adjudicados=(SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle)
                                   FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req
                                     AND (d.baja_fecha IS NULL OR d.baja_por_adjudicacion IS TRUE))
     WHERE id_version=version;
    RETURN version;
END;
$adjudicada$;

-- Las salidas de la adjudicacion usan la version aplicada aunque exista una propuesta mas nueva.
CREATE OR REPLACE FUNCTION compras.oferta_aplicada(p_req integer,p_prestador integer)
RETURNS jsonb LANGUAGE sql STABLE AS $aplicada$
    SELECT to_jsonb(v)||jsonb_build_object('documento_actual',to_jsonb(p))
    FROM compras.requerimiento_oferta_version v JOIN compras.requerimiento r USING(id_requerimiento)
    LEFT JOIN compras.requerimiento_presupuesto p ON p.id_requerimiento_presupuesto=v.id_presupuesto AND p.id_requerimiento=p_req
    WHERE v.id_requerimiento=p_req AND v.id_prestador=p_prestador AND v.aplicada
      AND (r.estado>=3 OR EXISTS(SELECT 1 FROM compras.requerimiento_reclamo_prestacional rp
                               WHERE rp.id_requerimiento=p_req AND rp.estado='VINCULADO' AND rp.baja_fecha IS NULL));
$aplicada$;

CREATE OR REPLACE FUNCTION compras.condiciones_rectificacion_oferta(p_req integer,p_nuevo integer)
RETURNS jsonb LANGUAGE sql STABLE AS $condiciones$
    SELECT jsonb_build_object('condiciones_anterior',coalesce(
        (SELECT v.cabecera FROM compras.requerimiento_oferta_version v WHERE v.id_requerimiento=p_req AND v.aplicada),
        (SELECT to_jsonb(c) FROM compras.requerimiento_comparativa c WHERE c.id_requerimiento=p_req AND c.id_prestador=
            (SELECT min(d.id_prestador) FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req AND d.baja_fecha IS NULL))),
        'condiciones_nueva',(SELECT to_jsonb(c) FROM compras.requerimiento_comparativa c WHERE c.id_requerimiento=p_req AND c.id_prestador=p_nuevo));
$condiciones$;

-- Rectificar tambien admite otra version del presupuesto del mismo prestador.
DO $restriccion$
DECLARE restriccion record;
BEGIN
    FOR restriccion IN SELECT conname FROM pg_constraint
        WHERE conrelid='compras.requerimiento_cambio_adjudicado'::regclass AND contype='c'
          AND pg_get_constraintdef(oid) LIKE '%id_anterior%' AND pg_get_constraintdef(oid) LIKE '%id_nuevo%'
    LOOP
        EXECUTE format('ALTER TABLE compras.requerimiento_cambio_adjudicado DROP CONSTRAINT %I',restriccion.conname);
    END LOOP;
    ALTER TABLE compras.requerimiento_cambio_adjudicado ADD CONSTRAINT cambio_adjudicado_proveedores_validos
        CHECK(id_anterior>0 AND id_nuevo>0 AND id_presupuesto>0);
END;
$restriccion$;

CREATE OR REPLACE FUNCTION compras.huella_oferta(p_req integer,p_prestador integer)
RETURNS varchar LANGUAGE sql STABLE AS $huella$
    SELECT md5(jsonb_build_array(to_jsonb(r),
        (SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle) FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req),
        (SELECT to_jsonb(c) FROM compras.requerimiento_comparativa c WHERE c.id_requerimiento=p_req AND c.id_prestador=p_prestador),
        (SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle) FROM compras.requerimiento_comparativa_detalle d
          JOIN compras.requerimiento_comparativa c USING(id_comparativa) WHERE c.id_requerimiento=p_req AND c.id_prestador=p_prestador),
        (SELECT jsonb_agg(to_jsonb(p) ORDER BY p.id_requerimiento_presupuesto) FROM compras.requerimiento_presupuesto p
          WHERE p.id_requerimiento=p_req AND p.id_prestador=p_prestador AND p.tipo_documento=1 AND p.baja_fecha IS NULL))::text)::varchar
      FROM compras.requerimiento r WHERE r.id_requerimiento=p_req;
$huella$;

-- La solicitud pendiente se actualiza y conserva sus antecedentes sin invocar SMTP.
CREATE TABLE IF NOT EXISTS compras.requerimiento_autorizacion_rectificacion (
    id_version bigserial PRIMARY KEY,
    id_requerimiento integer NOT NULL REFERENCES compras.requerimiento(id_requerimiento),
    origen varchar(30) NOT NULL CHECK(origen IN ('ADJUDICACION','EMPRESA','VINCULO_RP','RENGLONES')),
    id_operacion bigint NOT NULL,
    solicitud_anterior jsonb,
    solicitud_actual jsonb NOT NULL,
    usuario varchar(100) NOT NULL CHECK(btrim(usuario)<>''),
    fecha timestamp NOT NULL DEFAULT clock_timestamp(),
    UNIQUE(id_requerimiento,origen,id_operacion)
);

CREATE OR REPLACE FUNCTION compras.revision_solicitud_autorizacion(p_req integer)
RETURNS bigint LANGUAGE sql STABLE AS $revision$
    SELECT coalesce(max(id_version),0) FROM compras.requerimiento_autorizacion_rectificacion WHERE id_requerimiento=p_req;
$revision$;

CREATE OR REPLACE FUNCTION compras.actualizar_solicitud_autorizacion(p_req integer,p_origen varchar,p_operacion bigint,p_usuario varchar)
RETURNS bigint LANGUAGE plpgsql AS $solicitud$
DECLARE req compras.requerimiento%ROWTYPE; anterior jsonb; version bigint;
BEGIN
    SELECT * INTO STRICT req FROM compras.requerimiento WHERE id_requerimiento=p_req FOR UPDATE;
    IF req.estado<>6 THEN RETURN 0; END IF;
    IF nullif(btrim(p_usuario),'') IS NULL OR length(p_usuario)>100 OR p_operacion<=0 THEN
        RAISE EXCEPTION 'Falta identificar la rectificacion de la solicitud pendiente.';
    END IF;
    IF p_origen='ADJUDICACION' THEN
        SELECT to_jsonb(s) INTO STRICT anterior FROM compras.requerimiento_cambio_adjudicado s
         WHERE s.id_requerimiento=p_req AND s.id_solicitud=p_operacion AND s.situacion='APLICADA';
    ELSIF p_origen='EMPRESA' THEN
        SELECT to_jsonb(s) INTO STRICT anterior FROM compras.requerimiento_cambio_empresa s
         WHERE s.id_requerimiento=p_req AND s.id_solicitud=p_operacion AND s.situacion='APLICADA';
    ELSIF p_origen='VINCULO_RP' THEN
        SELECT to_jsonb(s) INTO STRICT anterior FROM compras.requerimiento_correccion_vinculo_rp s
         WHERE s.id_requerimiento=p_req AND s.id_correccion=p_operacion;
    ELSIF p_origen='RENGLONES' THEN
        SELECT to_jsonb(s) INTO STRICT anterior FROM compras.requerimiento_rectificacion_renglon s
         WHERE s.id_requerimiento=p_req AND s.id_solicitud=p_operacion AND s.situacion='APLICADA';
    ELSE RAISE EXCEPTION 'El origen de la actualizacion no es valido.';
    END IF;
    INSERT INTO compras.requerimiento_autorizacion_rectificacion
        (id_requerimiento,origen,id_operacion,solicitud_anterior,solicitud_actual,usuario)
    VALUES(p_req,p_origen,p_operacion,anterior,
        jsonb_build_object('requerimiento',to_jsonb(req),'detalle',
            (SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle) FROM compras.requerimiento_detalle d
              WHERE d.id_requerimiento=p_req AND d.baja_fecha IS NULL),
            'rp',(SELECT to_jsonb(v) FROM compras.requerimiento_reclamo_prestacional v WHERE v.id_requerimiento=p_req),
            'notificacion',(SELECT to_jsonb(n) FROM compras.requerimiento_autorizacion_notificacion n WHERE n.id_requerimiento=p_req)),
        btrim(p_usuario))
    ON CONFLICT(id_requerimiento,origen,id_operacion) DO NOTHING RETURNING id_version INTO version;
    RETURN coalesce(version,compras.revision_solicitud_autorizacion(p_req));
END;
$solicitud$;

CREATE OR REPLACE FUNCTION compras.historial_ofertas(p_req integer,p_grupo bigint)
RETURNS TABLE(id_version bigint,id_prestador integer,prestador varchar,fecha text,usuario varchar,vigencia varchar,
    id_presupuesto integer,retirado boolean,archivo varchar,subtotal numeric,iva numeric,iibb numeric,detalles jsonb)
LANGUAGE sql STABLE AS $historial$
    SELECT v.id_version,v.id_prestador,pr.descripcion,to_char(v.fecha,'DD/MM/YYYY HH24:MI:SS'),v.usuario,
        (CASE WHEN v.aplicada AND v.vigente THEN 'Vigente y adjudicada' WHEN v.aplicada THEN 'Adjudicada'
              WHEN v.vigente THEN 'Propuesta vigente' ELSE 'Anterior' END)::varchar,
        v.id_presupuesto,p.baja_fecha IS NOT NULL,p.nombre_original,
        (SELECT sum((f->>'cantidad')::numeric*(f->>'importe_unitario')::numeric) FROM jsonb_array_elements(v.detalles) f),
        (v.cabecera->>'iva')::numeric,(v.cabecera->>'iibb')::numeric,v.detalles
    FROM compras.requerimiento_oferta_version v JOIN public.prestador pr USING(id_prestador)
    LEFT JOIN compras.requerimiento_presupuesto p ON p.id_requerimiento_presupuesto=v.id_presupuesto AND p.id_requerimiento=p_req
    WHERE v.id_requerimiento=p_req AND (p.id_requerimiento_presupuesto IS NULL OR p.dl_group_id=p_grupo)
      AND (SELECT count(*) FROM compras.requerimiento_oferta_version h
            WHERE h.id_requerimiento=p_req AND h.id_prestador=v.id_prestador)>1
    ORDER BY v.id_prestador,v.id_version DESC;
$historial$;

-- 20261209_ofertas_empresa.sql
SET LOCAL lock_timeout='5s';
DROP INDEX IF EXISTS compras.ux_compras_presupuesto_requerimiento_empresa_activa;
CREATE UNIQUE INDEX ux_compras_presupuesto_requerimiento_empresa_activa
    ON compras.requerimiento_presupuesto(id_requerimiento,empresa_cuit,coalesce(empresa_sucursal,''))
    WHERE baja_fecha IS NULL AND tipo_documento=3 AND empresa_cuit IS NOT NULL AND NOT empresa_adjudicada;

CREATE OR REPLACE FUNCTION compras.huella_cotizaciones_empresa(p_req integer)
RETURNS varchar LANGUAGE sql STABLE AS $huella$
    SELECT md5(jsonb_build_array(to_jsonb(r),
        (SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle) FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req),
        (SELECT jsonb_agg(to_jsonb(p) ORDER BY p.id_requerimiento_presupuesto) FROM compras.requerimiento_presupuesto p
          WHERE p.id_requerimiento=p_req AND p.tipo_documento=3 AND p.baja_fecha IS NULL))::text)::varchar
    FROM compras.requerimiento r WHERE r.id_requerimiento=p_req;
$huella$;

CREATE OR REPLACE FUNCTION compras.preparar_cambio_oferta_empresa(p_req integer,p_nuevo integer,p_usuario varchar)
RETURNS integer LANGUAGE plpgsql AS $preparar$
DECLARE nuevo compras.requerimiento_presupuesto%ROWTYPE; filas integer;
BEGIN
    IF nullif(btrim(p_usuario),'') IS NULL OR length(p_usuario)>100 THEN RAISE EXCEPTION 'Falta el usuario de la rectificacion.'; END IF;
    PERFORM 1 FROM compras.requerimiento WHERE id_requerimiento=p_req AND baja_fecha IS NULL FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'El requerimiento no esta vigente.'; END IF;
    SELECT * INTO STRICT nuevo FROM compras.requerimiento_presupuesto WHERE id_requerimiento=p_req
     AND id_requerimiento_presupuesto=p_nuevo AND tipo_documento=3 AND baja_fecha IS NULL FOR UPDATE;
    UPDATE compras.requerimiento_presupuesto a SET baja_fecha=localtimestamp,baja_usr=btrim(p_usuario),empresa_adjudicada=false
     WHERE a.id_requerimiento=p_req AND a.tipo_documento=3 AND a.baja_fecha IS NULL AND a.empresa_adjudicada
       AND a.id_requerimiento_presupuesto<>p_nuevo AND a.empresa_cuit=nuevo.empresa_cuit
       AND coalesce(a.empresa_sucursal,'')=coalesce(nuevo.empresa_sucursal,'');
    GET DIAGNOSTICS filas=ROW_COUNT;
    RETURN filas;
END;
$preparar$;

-- 20261209_correccion_vinculo_rp.sql
CREATE TABLE IF NOT EXISTS compras.requerimiento_correccion_vinculo_rp (
    id_correccion bigserial PRIMARY KEY,
    id_requerimiento integer NOT NULL REFERENCES compras.requerimiento(id_requerimiento),
    id_rp_anterior integer,
    id_rp_nuevo integer,
    revision varchar(32) NOT NULL,
    motivo varchar(500) NOT NULL CHECK(btrim(motivo)<>''),
    usuario varchar(100) NOT NULL CHECK(btrim(usuario)<>''),
    fecha timestamp NOT NULL DEFAULT clock_timestamp(),
    requerimiento_anterior jsonb NOT NULL,
    vinculo_anterior jsonb,
    rp_anterior jsonb,
    rp_nuevo jsonb,
    aviso_anterior jsonb,
    UNIQUE(id_requerimiento,revision)
);

CREATE OR REPLACE FUNCTION compras.revisar_correccion_vinculo_rp(p_req integer,p_nuevo integer)
RETURNS TABLE(rp_actual integer,rp_nuevo integer,revision varchar,consecuencia varchar,impedimento varchar)
LANGUAGE plpgsql STABLE AS $revision$
DECLARE
    req compras.requerimiento%ROWTYPE;
    vinculo compras.requerimiento_reclamo_prestacional%ROWTYPE;
    origen autorizaciones.reclamos_prestacionales%ROWTYPE;
    destino autorizaciones.reclamos_prestacionales%ROWTYPE;
    renglones integer;
    consulta_mismo_rp boolean;
BEGIN
    SELECT * INTO req FROM compras.requerimiento WHERE id_requerimiento=p_req;
    IF NOT FOUND THEN RAISE EXCEPTION 'No se encontro el requerimiento.'; END IF;
    SELECT * INTO vinculo FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento=p_req;
    rp_actual:=coalesce(vinculo.id_reclamo_prestacional,0); rp_nuevo:=coalesce(p_nuevo,0);
    consulta_mismo_rp:=rp_actual>0 AND rp_actual=rp_nuevo AND req.estado IN (4,5,6,7);
    SELECT * INTO origen FROM autorizaciones.reclamos_prestacionales WHERE id=rp_actual;
    SELECT * INTO destino FROM autorizaciones.reclamos_prestacionales WHERE id=rp_nuevo;
    IF req.baja_fecha IS NOT NULL OR req.estado IS NULL OR req.estado NOT IN (1,2,3,4,5,6,7) THEN
        impedimento:='El requerimiento no esta activo.';
    ELSIF p_nuevo IS NULL OR p_nuevo<0 OR (rp_actual=0 AND rp_nuevo=0) THEN
        impedimento:='Seleccione otro RP o la desvinculacion del RP actual.';
    ELSIF rp_actual=0 AND NOT EXISTS (SELECT 1 FROM compras.requerimiento_correccion_vinculo_rp
                                     WHERE id_requerimiento=p_req AND vinculo_anterior IS NOT NULL) THEN
        impedimento:='El requerimiento no registra un vinculo a corregir.';
    ELSIF vinculo.id_requerimiento IS NOT NULL AND (vinculo.estado IS DISTINCT FROM 'VINCULADO'
             OR vinculo.baja_fecha IS NOT NULL OR origen.id IS NULL OR origen.baja_fecha IS NOT NULL
             OR (consulta_mismo_rp AND (vinculo.baja_usr IS NOT NULL OR vinculo.token_reserva IS NOT NULL
                                       OR vinculo.ultimo_error IS NOT NULL))) THEN
        impedimento:='Revise el estado del vinculo y del RP en Autorizaciones.';
    ELSIF NOT consulta_mismo_rp AND EXISTS (
        SELECT 1 FROM compras.orden_compra o
         WHERE o.baja_fecha IS NULL AND (o.id_requerimiento=p_req OR EXISTS (
             SELECT 1 FROM compras.requerimiento_reclamo_prestacional v
              WHERE v.id_requerimiento=o.id_requerimiento AND v.baja_fecha IS NULL
                AND v.estado='VINCULADO' AND v.id_reclamo_prestacional IN (nullif(rp_actual,0),nullif(rp_nuevo,0)))
             OR EXISTS (SELECT 1 FROM compras.orden_compra_externa e
                         WHERE e.id_orden_compra=o.id_orden_compra
                           AND e.id_reclamo_prestacional IN (nullif(rp_actual,0),nullif(rp_nuevo,0))))) THEN
        impedimento:='La compra o uno de los RP tiene una OC activa. Revise su rectificacion antes de corregir el vinculo.';
    ELSIF NOT consulta_mismo_rp AND ((rp_actual>0 AND compras.tiene_imputacion_financiera_rp(rp_actual))
       OR (rp_nuevo>0 AND compras.tiene_imputacion_financiera_rp(rp_nuevo))) THEN
        impedimento:='Liquidaciones/Reintegros debe resolver los movimientos del RP antes de corregir el vinculo.';
    ELSIF NOT consulta_mismo_rp AND EXISTS (SELECT 1 FROM autorizaciones.reclamos_prestacionales_prestaciones
                   WHERE id_reclamo_prestacional IN (nullif(rp_actual,0),nullif(rp_nuevo,0)) AND baja_fecha IS NULL
                     AND upper(btrim(comprobante_tipo::text)) IN ('FCP','RCB')
                     AND nullif(ltrim(btrim(comprobante_nro::text),'0'),'') IS NOT NULL
                     AND nullif(btrim(comprobante_cuit::text),'') IS NOT NULL AND comprobante_fecha IS NOT NULL) THEN
        impedimento:='Hay un comprobante fiscal identificado. Liquidaciones/Reintegros debe revisar el RP.';
    ELSIF rp_nuevo>0 THEN
        IF destino.id IS NULL OR destino.baja_fecha IS NOT NULL THEN
            impedimento:='El RP de destino no existe o esta dado de baja.';
        ELSIF nullif(btrim(req.afiliado_cuil_titular::text),'') IS NULL OR req.afiliado_int IS NULL
           OR destino.cuil_titular IS DISTINCT FROM req.afiliado_cuil_titular
           OR destino.inte IS DISTINCT FROM req.afiliado_int THEN
            impedimento:='El RP de destino corresponde a otro afiliado o integrante.';
        ELSIF EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional
                      WHERE id_reclamo_prestacional=rp_nuevo AND id_requerimiento<>p_req) THEN
            impedimento:='El RP de destino ya pertenece a otro requerimiento.';
        ELSIF consulta_mismo_rp THEN
            impedimento:='El RP '||rp_actual||' ya figura vinculado a este requerimiento. No hay cambios para guardar.';
        ELSE
            SELECT count(*) INTO renglones FROM compras.requerimiento_detalle
             WHERE id_requerimiento=p_req AND baja_fecha IS NULL AND cantidad>0;
            IF renglones=0 OR renglones<>(SELECT count(*) FROM autorizaciones.reclamos_prestacionales_prestaciones
                                         WHERE id_reclamo_prestacional=rp_nuevo AND baja_fecha IS NULL)
               OR renglones<>(SELECT count(*) FROM compras.prestaciones_rp_por_renglon(p_req,rp_nuevo))
               OR EXISTS (
                    SELECT 1 FROM compras.requerimiento_detalle d
                    LEFT JOIN compras.prestaciones_rp_por_renglon(p_req,rp_nuevo) m ON m.id_detalle=d.id_detalle
                    LEFT JOIN autorizaciones.reclamos_prestacionales_prestaciones x ON x.id=m.id_rp_prestacion
                    LEFT JOIN public.prestador pr ON pr.id_prestador=d.id_prestador
                    WHERE d.id_requerimiento=p_req AND d.baja_fecha IS NULL AND
                        (m.id_rp_prestacion IS NULL OR x.cantidad::numeric IS DISTINCT FROM d.cantidad::numeric
                         OR round(x.importe::numeric,2) IS DISTINCT FROM round(d.precio_unitario_estimado,2)
                         OR nullif(btrim(pr.cuit::text),'') IS NULL
                         OR btrim(x.comprobante_cuit::text) IS DISTINCT FROM btrim(pr.cuit::text))) THEN
                impedimento:='El RP de destino no coincide con las prestaciones, el prestador, las cantidades o los importes de Compras.';
            END IF;
        END IF;
    END IF;
    IF consulta_mismo_rp THEN
        RETURN NEXT;
        RETURN;
    END IF;
    consecuencia:=CASE WHEN rp_nuevo=0 THEN 'Se desvinculara el RP y el requerimiento volvera a ENVIADO A COTIZAR.'
                        WHEN rp_actual=rp_nuevo THEN 'Se conservara el RP y el requerimiento pasara a RECLAMO (RP).'
                        ELSE 'Se asociara el RP seleccionado al requerimiento.' END;
    consecuencia:=consecuencia||' Los RP conservaran su estado y sus prestaciones. Se registrara el motivo y el vinculo anterior.';
    revision:=md5(jsonb_build_array(to_jsonb(req),to_jsonb(vinculo),to_jsonb(origen),to_jsonb(destino),
        (SELECT jsonb_agg(to_jsonb(x) ORDER BY x.id) FROM autorizaciones.reclamos_prestacionales_prestaciones x
          WHERE x.id_reclamo_prestacional IN (nullif(rp_actual,0),nullif(rp_nuevo,0))),
        (SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle) FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req),
        (SELECT to_jsonb(n) FROM compras.requerimiento_autorizacion_notificacion n WHERE n.id_requerimiento=p_req),
        rp_nuevo,impedimento)::text)::varchar;
    RETURN NEXT;
END;
$revision$;

CREATE OR REPLACE FUNCTION compras.corregir_vinculo_rp(p_req integer,p_nuevo integer,p_revision varchar,p_motivo varchar,p_usuario varchar)
RETURNS bigint LANGUAGE plpgsql AS $corregir$
DECLARE
    vista record;
    correccion bigint;
    anterior jsonb;
    restaurado compras.requerimiento_reclamo_prestacional%ROWTYPE;
BEGIN
    IF nullif(btrim(p_motivo),'') IS NULL OR length(p_motivo)>500 OR nullif(btrim(p_usuario),'') IS NULL
       OR length(p_usuario)>100 OR p_revision !~ '^[0-9a-f]{32}$' THEN
        RAISE EXCEPTION 'Revise el vinculo e indique un motivo de hasta 500 caracteres.';
    END IF;
    IF NOT compras.bloquear_impacto_cambio_adjudicado(p_req) THEN RAISE EXCEPTION 'El requerimiento no existe.'; END IF;
    SELECT id_correccion INTO correccion FROM compras.requerimiento_correccion_vinculo_rp
     WHERE id_requerimiento=p_req AND revision=p_revision AND coalesce(id_rp_nuevo,0)=p_nuevo;
    IF FOUND THEN RETURN correccion; END IF;
    LOCK TABLE public.liquidacion_reclamo_prestacional,public.reintegro_reclamo_prestacional,
               public.reintegro_farmacia_reclamo_prestacional,public.reintegro_odo_protesis_reclamo_prestacional IN SHARE MODE NOWAIT;
    PERFORM 1 FROM autorizaciones.reclamos_prestacionales
     WHERE id=p_nuevo OR id IN (SELECT id_reclamo_prestacional FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento=p_req)
     ORDER BY id FOR UPDATE;
    SELECT * INTO STRICT vista FROM compras.revisar_correccion_vinculo_rp(p_req,p_nuevo);
    IF vista.revision IS DISTINCT FROM p_revision THEN RAISE EXCEPTION 'Los datos cambiaron. Vuelva a revisar el vinculo.'; END IF;
    IF vista.impedimento IS NOT NULL THEN RAISE EXCEPTION '%',vista.impedimento; END IF;
    SELECT to_jsonb(v) INTO anterior FROM compras.requerimiento_reclamo_prestacional v WHERE v.id_requerimiento=p_req;
    INSERT INTO compras.requerimiento_correccion_vinculo_rp
        (id_requerimiento,id_rp_anterior,id_rp_nuevo,revision,motivo,usuario,requerimiento_anterior,vinculo_anterior,rp_anterior,rp_nuevo,aviso_anterior)
    VALUES(p_req,nullif(vista.rp_actual,0),nullif(p_nuevo,0),p_revision,btrim(p_motivo),btrim(p_usuario),
        (SELECT to_jsonb(r) FROM compras.requerimiento r WHERE r.id_requerimiento=p_req),anterior,
        (SELECT to_jsonb(rp) FROM autorizaciones.reclamos_prestacionales rp WHERE rp.id=vista.rp_actual),
        (SELECT to_jsonb(rp) FROM autorizaciones.reclamos_prestacionales rp WHERE rp.id=p_nuevo),
        (SELECT to_jsonb(n) FROM compras.requerimiento_autorizacion_notificacion n WHERE n.id_requerimiento=p_req))
    RETURNING id_correccion INTO correccion;
    IF p_nuevo=0 THEN
        DELETE FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento=p_req;
        DELETE FROM compras.requerimiento_autorizacion_notificacion WHERE id_requerimiento=p_req;
    ELSIF anterior IS NOT NULL THEN
        UPDATE compras.requerimiento_reclamo_prestacional
           SET id_reclamo_prestacional=p_nuevo,estado='VINCULADO',token_reserva=NULL,ultimo_error=NULL,
               modi_usr=btrim(p_usuario),modi_fecha=localtimestamp,baja_fecha=NULL,baja_usr=NULL
         WHERE id_requerimiento=p_req;
    ELSE
        SELECT vinculo_anterior INTO anterior FROM compras.requerimiento_correccion_vinculo_rp
         WHERE id_requerimiento=p_req AND vinculo_anterior IS NOT NULL ORDER BY id_correccion DESC LIMIT 1;
        SELECT * INTO restaurado FROM jsonb_populate_record(NULL::compras.requerimiento_reclamo_prestacional,
            anterior||jsonb_build_object('id_requerimiento',p_req,'id_reclamo_prestacional',p_nuevo,'estado','VINCULADO',
                'token_reserva',NULL,'ultimo_error',NULL,'baja_fecha',NULL,'baja_usr',NULL,'modi_usr',btrim(p_usuario),'modi_fecha',localtimestamp));
        INSERT INTO compras.requerimiento_reclamo_prestacional SELECT restaurado.*;
    END IF;
    UPDATE compras.requerimiento SET estado=CASE WHEN p_nuevo=0 THEN 2 WHEN estado IN(1,2,3) THEN 4 ELSE estado END,
           modi_fecha=localtimestamp,modi_usr=btrim(p_usuario) WHERE id_requerimiento=p_req;
    PERFORM compras.retirar_preparacion_por_cambio_adjudicado(p_req,vista.rp_actual,p_usuario,p_motivo);
    PERFORM compras.actualizar_solicitud_autorizacion(p_req,'VINCULO_RP',correccion,p_usuario);
    RETURN correccion;
END;
$corregir$;
CREATE OR REPLACE FUNCTION compras.historial_correccion_vinculo_rp(p_req integer)
RETURNS SETOF compras.requerimiento_correccion_vinculo_rp LANGUAGE sql STABLE AS $historial$
    SELECT h.* FROM compras.requerimiento_correccion_vinculo_rp h WHERE h.id_requerimiento=p_req ORDER BY h.id_correccion DESC;
$historial$;

-- 20261209_rectificacion_renglones.sql
CREATE TABLE IF NOT EXISTS compras.requerimiento_rectificacion_renglon (
    id_solicitud bigserial PRIMARY KEY,
    id_requerimiento integer NOT NULL REFERENCES compras.requerimiento(id_requerimiento),
    operacion varchar(12) NOT NULL CHECK(operacion IN ('ALTA','BAJA','SUSTITUCION')),
    id_detalle_anterior integer,
    id_detalle_nuevo integer,
    id_prestacion_nueva integer,
    descripcion_nueva varchar(500),
    id_tipo_prestacion integer,
    cantidad integer NOT NULL,
    unitario numeric NOT NULL,
    id_presupuesto integer NOT NULL REFERENCES compras.requerimiento_presupuesto(id_requerimiento_presupuesto),
    precios_empresa jsonb NOT NULL DEFAULT '{}'::jsonb,
    respaldo varchar(64) NOT NULL,
    revision varchar(32) NOT NULL,
    renglones jsonb NOT NULL,
    detalle_anterior jsonb,
    detalle_nuevo jsonb,
    impacto_inicial jsonb NOT NULL,
    total_anterior numeric NOT NULL,
    total_nuevo numeric NOT NULL,
    situacion varchar(12) NOT NULL DEFAULT 'PENDIENTE' CHECK(situacion IN ('PENDIENTE','APLICADA','REEMPLAZADA')),
    area varchar,
    consecuencia text NOT NULL,
    motivo varchar(500) NOT NULL CHECK(btrim(motivo)<>''),
    usuario varchar(100) NOT NULL CHECK(btrim(usuario)<>''),
    fecha timestamp NOT NULL DEFAULT clock_timestamp(),
    id_orden_anterior integer,
    id_orden_nueva integer,
    seguimiento jsonb NOT NULL DEFAULT '[]'::jsonb,
    revision_resolucion varchar(32),
    impacto_resolucion jsonb,
    motivo_resolucion varchar(500),
    usuario_resolucion varchar(100),
    fecha_resolucion timestamp,
    UNIQUE(id_requerimiento,revision,respaldo)
);
CREATE UNIQUE INDEX IF NOT EXISTS rectificacion_renglon_pendiente
    ON compras.requerimiento_rectificacion_renglon(id_requerimiento) WHERE situacion='PENDIENTE';

CREATE OR REPLACE FUNCTION compras.revisar_rectificacion_renglon(
    p_req integer,p_operacion varchar,p_anterior integer,p_prestacion integer,p_tipo integer,
    p_cantidad integer,p_unitario numeric,p_presupuesto integer,p_precios_empresa jsonb DEFAULT '{}'::jsonb,p_descripcion varchar DEFAULT NULL)
RETURNS TABLE(revision varchar,renglones jsonb,id_rp integer,id_orden integer,area varchar,consecuencia text,
              total_anterior numeric,total_nuevo numeric,detalle_anterior jsonb,detalle_nuevo jsonb,
              prestador integer,empresa boolean,nombre_proveedor varchar)
LANGUAGE plpgsql STABLE AS $revision$
DECLARE
    req compras.requerimiento%ROWTYPE;
    doc compras.requerimiento_presupuesto%ROWTYPE;
    original compras.requerimiento_detalle%ROWTYPE;
    d compras.requerimiento_detalle%ROWTYPE;
    nom autorizaciones.nomenclador%ROWTYPE;
    impacto record;
    cotizacion record;
    nuevo jsonb;
    filas jsonb:='[]'::jsonb;
    tipo integer;
    cant integer;
    unit numeric;
    cuit varchar;
    rp_prestacion record;
    reparto record;
BEGIN
    SELECT * INTO STRICT req FROM compras.requerimiento WHERE id_requerimiento=p_req;
    IF req.baja_fecha IS NOT NULL OR req.estado NOT IN (1,2,3,4,5,6,7) THEN RAISE EXCEPTION 'El requerimiento no esta activo.'; END IF;
    IF p_operacion IS NULL OR p_operacion NOT IN ('ALTA','BAJA','SUSTITUCION')
       OR (p_operacion='ALTA') IS DISTINCT FROM (coalesce(p_anterior,0)=0)
       OR p_anterior IS NULL OR p_anterior<0 OR p_cantidad IS NULL OR p_unitario IS NULL OR p_unitario<0 OR p_unitario='NaN'::numeric
       OR (p_operacion<>'BAJA' AND (coalesce(p_prestacion,0)<0 OR p_cantidad<=0
            OR (coalesce(p_prestacion,0)=0 AND (nullif(btrim(p_descripcion),'') IS NULL OR length(p_descripcion)>500))))
       OR (p_operacion='BAJA' AND (coalesce(p_prestacion,0)<>0 OR p_cantidad<>0 OR p_unitario<>0)) THEN
        RAISE EXCEPTION 'Revise la operacion, el producto, la cantidad y el precio propuestos.';
    END IF;
    SELECT * INTO STRICT doc FROM compras.requerimiento_presupuesto WHERE id_requerimiento=p_req
     AND id_requerimiento_presupuesto=p_presupuesto AND baja_fecha IS NULL AND tipo_documento IN(1,3) AND dl_file_entry_id>0;
    prestador:=coalesce(doc.id_prestador,0); empresa:=doc.tipo_documento=3;
    IF NOT empresa AND p_operacion<>'BAJA' AND coalesce(p_prestacion,0)=0 THEN
        RAISE EXCEPTION 'La oferta del prestador requiere un producto del nomenclador.';
    END IF;
    nombre_proveedor:=coalesce(doc.descripcion_prestador,doc.descripcion_empresa);
    IF NOT empresa AND (prestador<=0 OR NOT EXISTS (SELECT 1 FROM public.prestador pr
        WHERE pr.id_prestador=prestador AND pr.baja_fecha IS NULL AND nullif(btrim(pr.cuit::text),'') IS NOT NULL)) THEN
        RAISE EXCEPTION 'El presupuesto debe identificar a un prestador activo.';
    END IF;
    IF p_anterior>0 THEN
        SELECT * INTO STRICT original FROM compras.requerimiento_detalle WHERE id_requerimiento=p_req
         AND id_detalle=p_anterior AND baja_fecha IS NULL;
        detalle_anterior:=to_jsonb(original);
    END IF;
    tipo:=coalesce(nullif(p_tipo,0),original.id_tipo_prestacion);
    IF p_operacion<>'BAJA' AND coalesce(p_prestacion,0)>0 THEN
        SELECT * INTO STRICT nom FROM autorizaciones.nomenclador WHERE id_prestacion=p_prestacion AND baja_fecha IS NULL;
        PERFORM compras.validar_nomenclador_configurado(req.id_sector,tipo,nom.id_prestacion,nom.id_tipo_nomenclador);
        IF original.id_prestacion=nom.id_prestacion OR EXISTS (SELECT 1 FROM compras.requerimiento_detalle
            WHERE id_requerimiento=p_req AND baja_fecha IS NULL AND id_prestacion=nom.id_prestacion) THEN
            RAISE EXCEPTION 'El producto ya figura en el detalle vigente. Rectifique su cantidad o su precio desde la oferta.';
        END IF;
        nuevo:=jsonb_build_object('id_detalle',0,'id_requerimiento',p_req,'tipo_item','NOMENCLADOR',
            'id_tipo_prestacion',tipo,'id_prestacion',nom.id_prestacion,'id_tipo_nomenclador',nom.id_tipo_nomenclador,
            'codigo_nomenclador',nom.codigo,'descripcion_nomenclador',nom.descripcion,
            'id_prestador',nullif(prestador,0),'cantidad',p_cantidad,'precio_unitario_estimado',p_unitario,
            'precio_total_estimado',round(p_cantidad*p_unitario,2));
        detalle_nuevo:=nuevo;
    ELSIF p_operacion<>'BAJA' THEN
        IF NOT EXISTS(SELECT 1 FROM compras.sector_requerimiento sec
            CROSS JOIN LATERAL regexp_split_to_table((SELECT valor FROM public.system_config
                WHERE id='COMPRAS_SECTORES_DETALLE_OBSERVACION'),';') permitido
            WHERE sec.id_sector=req.id_sector AND upper(regexp_replace(sec.descripcion,'[^a-zA-Z0-9]','','g'))=upper(regexp_replace(permitido,'[^a-zA-Z0-9]','','g'))) THEN
            RAISE EXCEPTION 'Este sector requiere seleccionar un producto del nomenclador.';
        END IF;
        nuevo:=jsonb_build_object('id_detalle',0,'id_requerimiento',p_req,'tipo_item','OBSERVACION',
            'id_tipo_prestacion',nullif(tipo,0),'observaciones',btrim(p_descripcion),'id_prestador',nullif(prestador,0),
            'cantidad',p_cantidad,'precio_unitario_estimado',p_unitario,'precio_total_estimado',round(p_cantidad*p_unitario,2));
        detalle_nuevo:=nuevo;
    END IF;
    total_anterior:=0;
    FOR d IN SELECT * FROM compras.requerimiento_detalle WHERE id_requerimiento=p_req AND baja_fecha IS NULL ORDER BY id_detalle LOOP
        total_anterior:=total_anterior+coalesce(d.precio_total_estimado,0);
        IF d.id_detalle=p_anterior THEN CONTINUE; END IF;
        IF empresa THEN
            IF jsonb_typeof(p_precios_empresa) IS DISTINCT FROM 'object'
               OR (p_precios_empresa->>d.id_detalle::text) IS NULL THEN
                RAISE EXCEPTION 'Transcriba el unitario de cada producto vigente contra el presupuesto de la empresa.';
            END IF;
            cant:=d.cantidad;unit:=(p_precios_empresa->>d.id_detalle::text)::numeric;
        ELSE
            SELECT f.cantidad,f.importe_unitario INTO cotizacion FROM compras.requerimiento_comparativa c
            JOIN compras.requerimiento_comparativa_detalle f USING(id_comparativa)
             WHERE c.id_requerimiento=p_req AND c.id_prestador=prestador AND f.id_prestacion=d.id_prestacion;
            cant:=coalesce(cotizacion.cantidad,0);unit:=coalesce(cotizacion.importe_unitario,0);
            IF (cotizacion.cantidad IS NULL)<>(cotizacion.importe_unitario IS NULL) OR cant<0 OR unit<0 OR unit='NaN'::numeric THEN
                RAISE EXCEPTION 'Complete los importes de los otros productos en la oferta elegida.';
            END IF;
        END IF;
        IF cant IS NULL OR unit IS NULL THEN RAISE EXCEPTION 'Faltan importes de los renglones vigentes.'; END IF;
        IF cant=0 OR (btrim(coalesce(d.codigo_nomenclador::text,''))='9999009' AND unit=0) THEN cant:=0;unit:=0; END IF;
        filas:=filas||jsonb_build_array(to_jsonb(d)||jsonb_build_object('id_prestador',nullif(prestador,0),
            'cantidad',cant,'precio_unitario_estimado',unit,'precio_total_estimado',round(cant*unit,2)));
    END LOOP;
    IF nuevo IS NOT NULL THEN filas:=filas||jsonb_build_array(nuevo); END IF;
    IF NOT EXISTS(SELECT 1 FROM jsonb_array_elements(filas) f WHERE (f->>'cantidad')::integer>0) THEN
        RAISE EXCEPTION 'La rectificacion debe conservar al menos un producto adjudicable.';
    END IF;
    SELECT coalesce(sum((f->>'precio_total_estimado')::numeric),0) INTO total_nuevo FROM jsonb_array_elements(filas) f;
    SELECT * INTO STRICT impacto FROM compras.impacto_cambio_adjudicado(p_req);
    id_rp:=coalesce(impacto.id_reclamo_prestacional,0);id_orden:=coalesce(impacto.id_orden_compra,0);
    area:=impacto.area_pendiente;
    consecuencia:=impacto.consecuencia;
    IF area IS NULL AND id_rp>0 THEN
        SELECT coalesce(doc.empresa_cuit,pr.cuit) INTO cuit FROM public.prestador pr WHERE pr.id_prestador=prestador;
        IF empresa THEN cuit:=doc.empresa_cuit; END IF;
        IF NOT EXISTS (SELECT 1 FROM autorizaciones.reclamos_prestacionales rp WHERE rp.id=id_rp
                         AND rp.baja_fecha IS NULL AND rp.cuil_titular=req.afiliado_cuil_titular AND rp.inte=req.afiliado_int)
           OR (SELECT count(*) FROM autorizaciones.reclamos_prestacionales_prestaciones x WHERE x.id_reclamo_prestacional=id_rp AND x.baja_fecha IS NULL)
              <> (SELECT count(*) FROM jsonb_array_elements(filas) f WHERE (f->>'cantidad')::integer>0)
           OR EXISTS (
              SELECT 1 FROM jsonb_array_elements(filas) f
              LEFT JOIN autorizaciones.reclamos_prestacionales_prestaciones x ON x.id_reclamo_prestacional=id_rp
               AND x.baja_fecha IS NULL AND ((f->>'id_prestacion')::integer=x.id_prestacion
                    OR ((f->>'id_prestacion') IS NULL AND (f->>'id_medicamento')::integer=x.id_medicamento))
              WHERE (f->>'cantidad')::integer>0 GROUP BY f
              HAVING count(x.id)<>1 OR max(x.cantidad)::numeric IS DISTINCT FROM (f->>'cantidad')::numeric
                  OR round(max(x.importe)::numeric,2) IS DISTINCT FROM round((f->>'precio_unitario_estimado')::numeric,2)
                  OR max(btrim(x.comprobante_cuit::text)) IS DISTINCT FROM nullif(btrim(cuit),'')) THEN
            area:='Autorizaciones';
            consecuencia:='Autorizaciones debe confirmar en el RP los productos, cantidades, importes y prestador propuestos. Luego ABM puede retomar esta rectificacion.';
        END IF;
    END IF;
    IF area IS NULL AND id_rp>0 THEN
        FOR rp_prestacion IN SELECT * FROM autorizaciones.reclamos_prestacionales_prestaciones
            WHERE id_reclamo_prestacional=id_rp AND baja_fecha IS NULL LOOP
            SELECT * INTO STRICT reparto FROM compras.reparto_prestacion_cambio_adjudicado(
                p_req,rp_prestacion.id,round(rp_prestacion.cantidad::numeric*rp_prestacion.importe::numeric,2));
            IF reparto.impedimento IS NOT NULL THEN
                area:='Autorizaciones';consecuencia:=reparto.impedimento;EXIT;
            END IF;
        END LOOP;
    END IF;
    IF area IS NULL THEN
        consecuencia:='Se aplicaran los productos e importes revisados, conservando el RP y la autorizacion vigentes.'
            ||CASE WHEN id_orden>0 THEN ' Se sustituira la OC reversible.' ELSE '' END;
    END IF;
    renglones:=filas;
    revision:=md5(jsonb_build_array(to_jsonb(req),to_jsonb(doc),to_jsonb(impacto),p_operacion,p_anterior,p_prestacion,tipo,
        p_cantidad,p_unitario,filas,(SELECT to_jsonb(n) FROM compras.requerimiento_autorizacion_notificacion n WHERE n.id_requerimiento=p_req))::text)::varchar;
    RETURN NEXT;
END;
$revision$;

CREATE OR REPLACE FUNCTION compras.registrar_rectificacion_renglon(p_req integer,p_operacion varchar,p_anterior integer,
    p_prestacion integer,p_tipo integer,p_cantidad integer,p_unitario numeric,p_presupuesto integer,
    p_revision varchar,p_respaldo varchar,p_motivo varchar,p_usuario varchar,p_precios_empresa jsonb DEFAULT '{}'::jsonb,p_descripcion varchar DEFAULT NULL)
RETURNS bigint LANGUAGE plpgsql AS $registrar$
DECLARE vista record; solicitud bigint;
BEGIN
    IF nullif(btrim(p_motivo),'') IS NULL OR length(p_motivo)>500 OR nullif(btrim(p_usuario),'') IS NULL
       OR length(p_usuario)>100 OR p_respaldo !~ '^[0-9a-f]{64}$' THEN RAISE EXCEPTION 'Revise la fuente e indique el motivo de la rectificacion.'; END IF;
    IF NOT compras.bloquear_impacto_cambio_adjudicado(p_req) THEN RAISE EXCEPTION 'El requerimiento no existe.'; END IF;
    SELECT id_solicitud INTO solicitud FROM compras.requerimiento_rectificacion_renglon
     WHERE id_requerimiento=p_req AND revision=p_revision AND respaldo=p_respaldo;
    IF FOUND THEN RETURN solicitud; END IF;
    SELECT * INTO STRICT vista FROM compras.revisar_rectificacion_renglon(p_req,p_operacion,p_anterior,p_prestacion,p_tipo,p_cantidad,p_unitario,p_presupuesto,p_precios_empresa,p_descripcion);
    IF vista.revision IS DISTINCT FROM p_revision THEN RAISE EXCEPTION 'Los datos cambiaron. Vuelva a revisar la propuesta.'; END IF;
    UPDATE compras.requerimiento_rectificacion_renglon SET situacion='REEMPLAZADA',usuario_resolucion=btrim(p_usuario),
           motivo_resolucion=btrim(p_motivo),fecha_resolucion=clock_timestamp()
     WHERE id_requerimiento=p_req AND situacion='PENDIENTE';
    INSERT INTO compras.requerimiento_rectificacion_renglon(id_requerimiento,operacion,id_detalle_anterior,id_prestacion_nueva,descripcion_nueva,
        id_tipo_prestacion,cantidad,unitario,id_presupuesto,precios_empresa,respaldo,revision,renglones,detalle_anterior,detalle_nuevo,impacto_inicial,
        total_anterior,total_nuevo,area,consecuencia,motivo,usuario,id_orden_anterior)
    VALUES(p_req,p_operacion,nullif(p_anterior,0),nullif(p_prestacion,0),nullif(btrim(p_descripcion),''),nullif(p_tipo,0),p_cantidad,p_unitario,p_presupuesto,
        coalesce(p_precios_empresa,'{}'::jsonb),p_respaldo,p_revision,vista.renglones,vista.detalle_anterior,vista.detalle_nuevo,
        jsonb_build_object('impacto',(SELECT to_jsonb(i) FROM compras.impacto_cambio_adjudicado(p_req) i),'productos',to_jsonb(vista)),vista.total_anterior,vista.total_nuevo,
        vista.area,vista.consecuencia,btrim(p_motivo),btrim(p_usuario),nullif(vista.id_orden,0)) RETURNING id_solicitud INTO solicitud;
    RETURN solicitud;
END;
$registrar$;

CREATE OR REPLACE FUNCTION compras.revisar_solicitud_renglon(p_req integer,p_solicitud bigint)
RETURNS TABLE(revision varchar,renglones jsonb,id_rp integer,id_orden integer,area varchar,consecuencia text,
              total_anterior numeric,total_nuevo numeric,detalle_anterior jsonb,detalle_nuevo jsonb,
              prestador integer,empresa boolean,nombre_proveedor varchar)
LANGUAGE plpgsql STABLE AS $revisar$
DECLARE s compras.requerimiento_rectificacion_renglon%ROWTYPE; v record;
BEGIN
    SELECT * INTO STRICT s FROM compras.requerimiento_rectificacion_renglon WHERE id_requerimiento=p_req AND id_solicitud=p_solicitud AND situacion='PENDIENTE';
    SELECT * INTO STRICT v FROM compras.revisar_rectificacion_renglon(p_req,s.operacion,coalesce(s.id_detalle_anterior,0),
        coalesce(s.id_prestacion_nueva,0),coalesce(s.id_tipo_prestacion,0),s.cantidad,s.unitario,s.id_presupuesto,s.precios_empresa,s.descripcion_nueva);
    IF v.renglones IS DISTINCT FROM s.renglones OR v.detalle_anterior IS DISTINCT FROM s.detalle_anterior THEN
        v.area:='Compras';v.consecuencia:='La oferta o el detalle cambio. Prepare una nueva propuesta con los valores vigentes.';
    END IF;
    RETURN QUERY SELECT v.revision,v.renglones,v.id_rp,v.id_orden,v.area,v.consecuencia,v.total_anterior,v.total_nuevo,
        v.detalle_anterior,v.detalle_nuevo,v.prestador,v.empresa,v.nombre_proveedor;
END;
$revisar$;

CREATE OR REPLACE FUNCTION compras.preparar_orden_rectificacion_renglon(p_req integer,p_solicitud bigint,p_orden integer)
RETURNS void LANGUAGE plpgsql AS $orden$
BEGIN
    UPDATE compras.requerimiento_rectificacion_renglon SET id_orden_anterior=nullif(p_orden,0)
     WHERE id_requerimiento=p_req AND id_solicitud=p_solicitud AND situacion='PENDIENTE';
    IF NOT FOUND THEN RAISE EXCEPTION 'La solicitud de productos ya no esta pendiente.'; END IF;
END;
$orden$;

CREATE OR REPLACE FUNCTION compras.aplicar_rectificacion_renglon(p_req integer,p_solicitud bigint,p_revision varchar,p_usuario varchar)
RETURNS integer LANGUAGE plpgsql AS $aplicar$
DECLARE s compras.requerimiento_rectificacion_renglon%ROWTYPE; vista record; f jsonb; nuevo integer; actualizado integer;
BEGIN
    IF NOT compras.bloquear_impacto_cambio_adjudicado(p_req) THEN RAISE EXCEPTION 'El requerimiento no existe.'; END IF;
    SELECT * INTO STRICT s FROM compras.requerimiento_rectificacion_renglon WHERE id_requerimiento=p_req AND id_solicitud=p_solicitud AND situacion='PENDIENTE' FOR UPDATE;
    IF s.id_prestacion_nueva>0 THEN PERFORM 1 FROM autorizaciones.nomenclador WHERE id_prestacion=s.id_prestacion_nueva FOR SHARE; END IF;
    SELECT * INTO STRICT vista FROM compras.revisar_solicitud_renglon(p_req,p_solicitud);
    IF vista.revision IS DISTINCT FROM p_revision THEN RAISE EXCEPTION 'La propuesta cambio durante la confirmacion.'; END IF;
    IF vista.area IS NOT NULL THEN RAISE EXCEPTION '%',vista.consecuencia; END IF;
    IF vista.id_orden>0 THEN RAISE EXCEPTION 'La OC debe sustituirse en esta misma transaccion.'; END IF;
    IF s.id_orden_anterior>0 AND NOT EXISTS(SELECT 1 FROM compras.orden_compra_sustitucion
         WHERE id_orden_anterior=s.id_orden_anterior AND id_requerimiento=p_req AND id_orden_nueva IS NULL) THEN
        RAISE EXCEPTION 'Falta preparar la sustitucion de la OC.';
    END IF;
    IF vista.prestador>0 THEN PERFORM compras.registrar_version_oferta(p_req,vista.prestador,p_usuario); END IF;
    IF s.id_detalle_anterior>0 THEN
        UPDATE compras.requerimiento_detalle SET baja_fecha=localtimestamp,baja_usr=btrim(p_usuario),
               baja_por_adjudicacion=NULL,modi_fecha=localtimestamp,modi_usr=btrim(p_usuario)
         WHERE id_requerimiento=p_req AND id_detalle=s.id_detalle_anterior AND baja_fecha IS NULL;
        IF NOT FOUND THEN RAISE EXCEPTION 'El renglon anterior cambio.'; END IF;
    END IF;
    IF s.operacion<>'BAJA' THEN
        SELECT * INTO STRICT nuevo FROM compras.insertar_detalle_requerimiento(p_req,(vista.detalle_nuevo->>'tipo_item')::varchar,
            (vista.detalle_nuevo->>'id_tipo_prestacion')::integer,(vista.detalle_nuevo->>'id_prestacion')::integer,
            (vista.detalle_nuevo->>'id_tipo_nomenclador')::integer,(vista.detalle_nuevo->>'codigo_nomenclador')::varchar,
            (vista.detalle_nuevo->>'descripcion_nomenclador')::varchar,NULL,NULL,NULL,s.cantidad,
            (vista.detalle_nuevo->>'observaciones')::varchar,btrim(p_usuario));
        PERFORM compras.registrar_sustitucion_detalle(p_req,coalesce(s.id_detalle_anterior,0),nuevo,s.motivo,p_usuario,s.operacion);
    END IF;
    FOR f IN SELECT value FROM jsonb_array_elements(vista.renglones) LOOP
        actualizado:=CASE WHEN (f->>'id_detalle')::integer=0 THEN nuevo ELSE (f->>'id_detalle')::integer END;
        UPDATE compras.requerimiento_detalle d SET id_prestador=nullif(vista.prestador,0),
            cantidad_solicitada=coalesce(d.cantidad_solicitada,nullif(d.cantidad,0)),cantidad=(f->>'cantidad')::integer,
            precio_unitario_estimado=(f->>'precio_unitario_estimado')::numeric,
            precio_total_estimado=(f->>'precio_total_estimado')::numeric,
            baja_por_adjudicacion=CASE WHEN (f->>'cantidad')::integer=0 THEN true END,
            baja_fecha=CASE WHEN (f->>'cantidad')::integer=0 THEN localtimestamp END,
            baja_usr=CASE WHEN (f->>'cantidad')::integer=0 THEN btrim(p_usuario) END,
            modi_fecha=localtimestamp,modi_usr=btrim(p_usuario)
         WHERE d.id_requerimiento=p_req AND d.id_detalle=actualizado AND d.baja_fecha IS NULL;
        IF NOT FOUND THEN RAISE EXCEPTION 'Un renglon propuesto cambio durante la confirmacion.'; END IF;
    END LOOP;
    IF vista.prestador>0 THEN
        DELETE FROM compras.requerimiento_comparativa_detalle d USING compras.requerimiento_comparativa c
         WHERE d.id_comparativa=c.id_comparativa AND c.id_requerimiento=p_req AND c.id_prestador=vista.prestador
           AND NOT EXISTS(SELECT 1 FROM jsonb_array_elements(vista.renglones) propuesta WHERE (propuesta->>'id_prestacion')::integer=d.id_prestacion);
        FOR f IN SELECT value FROM jsonb_array_elements(vista.renglones) LOOP
            IF (f->>'cantidad')::integer>0 THEN
                PERFORM compras.guardar_detalle_comparativa((f->>'cantidad')::integer,(f->>'precio_unitario_estimado')::numeric,p_usuario::text,
                    (SELECT id_comparativa FROM compras.requerimiento_comparativa WHERE id_requerimiento=p_req AND id_prestador=vista.prestador),
                    (f->>'id_prestacion')::integer,coalesce((SELECT d.id_detalle FROM compras.requerimiento_comparativa_detalle d
                        JOIN compras.requerimiento_comparativa c USING(id_comparativa)
                       WHERE c.id_requerimiento=p_req AND c.id_prestador=vista.prestador AND d.id_prestacion=(f->>'id_prestacion')::integer),0));
            END IF;
        END LOOP;
        PERFORM compras.marcar_oferta_adjudicada(p_req,vista.prestador,p_usuario);
    END IF;
    IF vista.empresa THEN
        PERFORM compras.preparar_cambio_oferta_empresa(p_req,s.id_presupuesto,p_usuario);
        PERFORM compras.quitar_adjudicacion_empresas(p_req);
        PERFORM compras.marcar_cotizacion_empresa(s.id_presupuesto,p_req);
    END IF;
    IF vista.id_rp>0 THEN
        UPDATE autorizaciones.reclamos_prestacionales_prestaciones
           SET comprobante_cantidad=1,comprobante_importe=vista.total_nuevo,comprobante_total=vista.total_nuevo
         WHERE id_reclamo_prestacional=vista.id_rp AND baja_fecha IS NULL AND comprobante_tipo='OTR';
    END IF;
    UPDATE compras.requerimiento_rectificacion_renglon SET id_detalle_nuevo=nuevo WHERE id_solicitud=p_solicitud;
    UPDATE compras.requerimiento SET modi_usr=btrim(p_usuario),modi_fecha=localtimestamp WHERE id_requerimiento=p_req;
    RETURN coalesce(nuevo,s.id_detalle_anterior,0);
END;
$aplicar$;

CREATE OR REPLACE FUNCTION compras.finalizar_rectificacion_renglon(p_req integer,p_solicitud bigint,p_revision varchar,p_orden integer,p_motivo varchar,p_usuario varchar)
RETURNS void LANGUAGE plpgsql AS $finalizar$
BEGIN
    UPDATE compras.requerimiento_rectificacion_renglon SET situacion='APLICADA',area=NULL,revision_resolucion=p_revision,
        consecuencia='Se aplicaron los productos y sus importes. Se conservaron el RP y la autorizacion vigentes.', 
        impacto_resolucion=(SELECT to_jsonb(i) FROM compras.impacto_cambio_adjudicado(p_req) i),
        id_orden_nueva=nullif(p_orden,0),motivo_resolucion=btrim(p_motivo),usuario_resolucion=btrim(p_usuario),fecha_resolucion=clock_timestamp()
     WHERE id_requerimiento=p_req AND id_solicitud=p_solicitud AND situacion='PENDIENTE';
    IF NOT FOUND THEN RAISE EXCEPTION 'La rectificacion de productos cambio.'; END IF;
    PERFORM compras.actualizar_solicitud_autorizacion(p_req,'RENGLONES',p_solicitud,p_usuario);
END;
$finalizar$;

CREATE OR REPLACE FUNCTION compras.actualizar_pendiente_rectificacion_renglon(
    p_req integer,p_solicitud bigint,p_revision varchar,p_motivo varchar,p_usuario varchar)
RETURNS void LANGUAGE plpgsql AS $pendiente$
DECLARE v record;
BEGIN
    SELECT * INTO STRICT v FROM compras.revisar_solicitud_renglon(p_req,p_solicitud);
    IF v.revision IS DISTINCT FROM p_revision OR v.area IS NULL THEN RAISE EXCEPTION 'Vuelva a revisar la situacion de la propuesta.'; END IF;
    UPDATE compras.requerimiento_rectificacion_renglon
       SET seguimiento=seguimiento||jsonb_build_array(jsonb_build_object('fecha',clock_timestamp(),'usuario',p_usuario,
            'motivo',p_motivo,'area_anterior',area,'consecuencia_anterior',consecuencia,'area_actual',v.area,'consecuencia_actual',v.consecuencia)),
           area=v.area,consecuencia=v.consecuencia
     WHERE id_requerimiento=p_req AND id_solicitud=p_solicitud AND situacion='PENDIENTE'
       AND (area IS DISTINCT FROM v.area OR consecuencia IS DISTINCT FROM v.consecuencia);
END;
$pendiente$;

CREATE OR REPLACE FUNCTION compras.historial_rectificacion_renglon(p_req integer)
RETURNS SETOF compras.requerimiento_rectificacion_renglon LANGUAGE sql STABLE AS $historia$
    SELECT s.* FROM compras.requerimiento_rectificacion_renglon s WHERE s.id_requerimiento=p_req ORDER BY s.id_solicitud DESC;
$historia$;

CREATE OR REPLACE FUNCTION compras.pendientes_cambio_adjudicado(p_requerimientos integer[])
RETURNS TABLE(id_requerimiento integer,area_pendiente varchar) LANGUAGE sql STABLE AS $pendientes$
    SELECT p.id_requerimiento,string_agg(DISTINCT p.area,' / ' ORDER BY p.area)::varchar FROM (
        SELECT s.id_requerimiento,s.area_pendiente AS area FROM compras.requerimiento_cambio_adjudicado s
         WHERE s.situacion='PENDIENTE' AND s.id_requerimiento=ANY(p_requerimientos)
        UNION ALL SELECT s.id_requerimiento,s.area FROM compras.requerimiento_cambio_empresa s
         WHERE s.situacion='PENDIENTE' AND s.id_requerimiento=ANY(p_requerimientos)
        UNION ALL SELECT s.id_requerimiento,s.area FROM compras.requerimiento_rectificacion_renglon s
         WHERE s.situacion='PENDIENTE' AND s.id_requerimiento=ANY(p_requerimientos)
    ) p GROUP BY p.id_requerimiento;
$pendientes$;

COMMIT; -- FIN FUNCIONES COMPRAS
