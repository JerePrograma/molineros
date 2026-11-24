-- PostgreSQL 9.6. Instalar despues de crear compras.orden_compra y sus columnas de baja.
BEGIN;
SET LOCAL lock_timeout = '5s';
LOCK TABLE compras.orden_compra IN ACCESS EXCLUSIVE MODE;

-- Aceptar el nombre usado en algunas instalaciones y conservar la hora si se registro.
DO $fecha$
DECLARE
    anterior regtype;
    actual regtype;
BEGIN
    SELECT atttypid::regtype INTO anterior FROM pg_attribute
     WHERE attrelid = 'compras.orden_compra'::regclass AND NOT attisdropped AND attname = 'fecha_mail_proveedor';
    SELECT atttypid::regtype INTO actual FROM pg_attribute
     WHERE attrelid = 'compras.orden_compra'::regclass AND NOT attisdropped AND attname = 'fecha_email_proveedor';
    IF anterior NOT IN ('date'::regtype, 'timestamp'::regtype)
       OR actual NOT IN ('date'::regtype, 'timestamp'::regtype) THEN
        RAISE EXCEPTION 'Tipo de fecha de email de proveedor incompatible con date o timestamp sin zona.';
    END IF;
    IF actual IS NULL AND anterior IS NOT NULL THEN
        ALTER TABLE compras.orden_compra RENAME COLUMN fecha_mail_proveedor TO fecha_email_proveedor;
        actual := anterior;
        anterior := NULL;
    END IF;
    IF actual IS NULL THEN
        ALTER TABLE compras.orden_compra ADD COLUMN fecha_email_proveedor timestamp without time zone;
    ELSIF actual = 'date'::regtype THEN
        ALTER TABLE compras.orden_compra ALTER COLUMN fecha_email_proveedor TYPE timestamp without time zone;
    END IF;
    IF anterior IS NOT NULL THEN
        IF EXISTS (SELECT 1 FROM compras.orden_compra
                    WHERE fecha_email_proveedor IS NOT NULL AND fecha_mail_proveedor IS NOT NULL
                      AND CASE WHEN 'date'::regtype IN (actual, anterior)
                               THEN fecha_email_proveedor::date <> fecha_mail_proveedor::date
                               ELSE fecha_email_proveedor <> fecha_mail_proveedor END) THEN
            RAISE EXCEPTION 'Existen dos fechas de envio distintas para la misma OC; revisar antes de migrar.';
        END IF;
        UPDATE compras.orden_compra SET fecha_email_proveedor = fecha_mail_proveedor
         WHERE fecha_mail_proveedor IS NOT NULL AND (fecha_email_proveedor IS NULL OR actual = 'date'::regtype);
        ALTER TABLE compras.orden_compra DROP COLUMN fecha_mail_proveedor RESTRICT;
    END IF;
END;
$fecha$;

ALTER TABLE compras.orden_compra
    ALTER COLUMN fecha_email_proveedor DROP DEFAULT,
    ALTER COLUMN fecha_email_proveedor DROP NOT NULL,
    ADD COLUMN IF NOT EXISTS email_proveedor_reserva varchar(100),
    ADD COLUMN IF NOT EXISTS email_proveedor_estado varchar(12),
    ADD COLUMN IF NOT EXISTS email_proveedor_usr varchar(100),
    ADD COLUMN IF NOT EXISTS email_proveedor_reserva_fecha timestamp without time zone;

CREATE OR REPLACE FUNCTION compras.orden_estado_mail_proveedor(p_requerimiento integer, p_orden integer)
RETURNS TABLE (fecha_email_proveedor timestamp without time zone, estado varchar)
LANGUAGE sql STABLE AS $estado$
    SELECT o.fecha_email_proveedor,
           CASE WHEN o.fecha_email_proveedor IS NOT NULL THEN 'ENVIADO'
                ELSE COALESCE(o.email_proveedor_estado, 'PENDIENTE') END::varchar
      FROM compras.orden_compra o
     WHERE o.id_requerimiento = p_requerimiento AND o.id_orden_compra = p_orden AND o.baja_fecha IS NULL;
$estado$;

-- La reserva se confirma en una transaccion corta antes de contactar SMTP.
CREATE OR REPLACE FUNCTION compras.orden_reservar_mail_proveedor(
    p_requerimiento integer, p_orden integer, p_version integer, p_prestador integer, p_token varchar, p_usuario varchar
)
RETURNS integer LANGUAGE plpgsql AS $reserva$
BEGIN
    IF NULLIF(btrim(p_usuario), '') IS NULL OR length(p_usuario) > 100
       OR NULLIF(btrim(p_token), '') IS NULL OR length(p_token) > 100 THEN
        RETURN 0;
    END IF;
    UPDATE compras.orden_compra o
       SET email_proveedor_reserva = p_token, email_proveedor_estado = 'EN_PROCESO',
           email_proveedor_usr = btrim(p_usuario), email_proveedor_reserva_fecha = LOCALTIMESTAMP
      FROM compras.requerimiento r, compras.requerimiento_presupuesto p
     WHERE o.id_requerimiento = p_requerimiento AND o.id_orden_compra = p_orden
       AND o.baja_fecha IS NULL AND o.version_edicion = p_version
       AND o.fecha_email_proveedor IS NULL AND o.email_proveedor_estado IS NULL
       AND r.id_requerimiento = o.id_requerimiento AND r.baja_fecha IS NULL
       AND r.estado = (SELECT id FROM compras.listar_estados_requerimiento() WHERE descripcion = 'ORDEN DE COMPRA')
       AND p.id_requerimiento = r.id_requerimiento AND p.id_requerimiento_presupuesto = o.id_presupuesto
       AND p.baja_fecha IS NULL AND p.tipo_documento = 1 AND p.id_prestador = p_prestador AND p_prestador > 0
       AND EXISTS (SELECT 1 FROM public.prestador pr WHERE pr.id_prestador = p_prestador AND pr.baja_fecha IS NULL)
       AND (SELECT bool_and(d.id_prestador IS NOT DISTINCT FROM p_prestador)
              FROM compras.requerimiento_detalle d WHERE d.id_requerimiento = r.id_requerimiento AND d.baja_fecha IS NULL);
    RETURN FOUND::integer;
END;
$reserva$;

CREATE OR REPLACE FUNCTION compras.orden_finalizar_mail_proveedor(
    p_requerimiento integer, p_orden integer, p_token varchar, p_resultado varchar
)
RETURNS integer LANGUAGE plpgsql AS $resultado$
BEGIN
    IF p_resultado IS NULL OR p_resultado NOT IN ('ENVIADO', 'RECHAZADO', 'INCIERTO') THEN RETURN 0; END IF;
    UPDATE compras.orden_compra
       SET fecha_email_proveedor = CASE WHEN p_resultado = 'ENVIADO' THEN LOCALTIMESTAMP END,
           email_proveedor_estado = CASE WHEN p_resultado <> 'RECHAZADO' THEN p_resultado END,
           email_proveedor_reserva = CASE WHEN p_resultado <> 'RECHAZADO' THEN p_token END
     WHERE id_requerimiento = p_requerimiento AND id_orden_compra = p_orden
       AND email_proveedor_reserva = p_token AND email_proveedor_estado = 'EN_PROCESO'
       AND fecha_email_proveedor IS NULL AND baja_fecha IS NULL;
    IF FOUND THEN RETURN 1; END IF;
    -- Releer tras perder la confirmacion del COMMIT, sin modificar la fecha inicial.
    RETURN EXISTS (SELECT 1 FROM compras.orden_compra
                    WHERE id_requerimiento = p_requerimiento AND id_orden_compra = p_orden
                      AND email_proveedor_reserva = p_token AND email_proveedor_estado = p_resultado)::integer;
END;
$resultado$;

-- Conciliacion administrativa. Verificar que el ejecutor original termino y consultar el
-- registro del relay. ENVIADO exige aceptacion acreditada; RECHAZADO, ningun destinatario
-- aceptado. Si el resultado es parcial o ambiguo, conservar la reserva. En referencia
-- registrar el identificador del evento o ticket, sin direcciones ni contenido del correo.
CREATE TABLE IF NOT EXISTS compras.orden_email_proveedor_conciliacion (
    id_orden_compra integer NOT NULL REFERENCES compras.orden_compra(id_orden_compra),
    token_reserva varchar(100) NOT NULL,
    estado_anterior varchar(12) NOT NULL,
    resultado varchar(12) NOT NULL,
    fecha_email_proveedor timestamp without time zone,
    fecha_conciliacion timestamp without time zone NOT NULL DEFAULT LOCALTIMESTAMP,
    usuario_bd name NOT NULL DEFAULT session_user,
    usuario varchar(100) NOT NULL,
    referencia varchar(250) NOT NULL,
    PRIMARY KEY (id_orden_compra, token_reserva)
);
CREATE OR REPLACE FUNCTION compras.orden_conciliar_mail_proveedor(
    p_requerimiento integer, p_orden integer, p_token varchar, p_estado_anterior varchar,
    p_resultado varchar, p_fecha_email timestamp without time zone, p_usuario varchar, p_referencia varchar
)
RETURNS integer LANGUAGE plpgsql AS $conciliar$
BEGIN
    IF p_estado_anterior IS NULL OR p_estado_anterior NOT IN ('EN_PROCESO','INCIERTO')
       OR p_resultado IS NULL OR p_resultado NOT IN ('ENVIADO','RECHAZADO')
       OR (p_resultado = 'ENVIADO') <> (p_fecha_email IS NOT NULL)
       OR NULLIF(btrim(p_usuario), '') IS NULL OR length(p_usuario) > 100
       OR NULLIF(btrim(p_referencia), '') IS NULL OR length(p_referencia) > 250 THEN RETURN 0; END IF;
    UPDATE compras.orden_compra
       SET fecha_email_proveedor = p_fecha_email,
           email_proveedor_estado = CASE WHEN p_resultado = 'ENVIADO' THEN p_resultado END,
           email_proveedor_reserva = CASE WHEN p_resultado = 'ENVIADO' THEN p_token END
     WHERE id_requerimiento = p_requerimiento AND id_orden_compra = p_orden
       AND email_proveedor_reserva = p_token AND email_proveedor_estado = p_estado_anterior
       AND fecha_email_proveedor IS NULL;
    IF NOT FOUND THEN RETURN 0; END IF;
    INSERT INTO compras.orden_email_proveedor_conciliacion
        (id_orden_compra, token_reserva, estado_anterior, resultado, fecha_email_proveedor, usuario, referencia)
    VALUES (p_orden, p_token, p_estado_anterior, p_resultado, p_fecha_email, btrim(p_usuario), btrim(p_referencia));
    RETURN 1;
END;
$conciliar$;
REVOKE ALL ON FUNCTION compras.orden_conciliar_mail_proveedor(integer,integer,varchar,varchar,varchar,timestamp,varchar,varchar)
    FROM PUBLIC;

-- La edicion de entrega, detalle comercial y baja comprueban/modifican version_edicion.
-- Su transaccion completa debe retroceder si el SMTP esta procesando el PDF de esa version.
CREATE OR REPLACE FUNCTION compras.proteger_orden_envio_email() RETURNS trigger LANGUAGE plpgsql AS $proteccion$
BEGIN
    IF OLD.email_proveedor_estado = 'EN_PROCESO'
       AND (NEW.version_edicion IS DISTINCT FROM OLD.version_edicion OR NEW.baja_fecha IS DISTINCT FROM OLD.baja_fecha) THEN
        RAISE EXCEPTION 'La Orden de Compra tiene un envio de correo en curso.' USING ERRCODE = 'P4008';
    END IF;
    RETURN NEW;
END;
$proteccion$;
DROP TRIGGER IF EXISTS proteger_orden_envio_email ON compras.orden_compra;
CREATE TRIGGER proteger_orden_envio_email BEFORE UPDATE OF version_edicion, baja_fecha ON compras.orden_compra
    FOR EACH ROW EXECUTE PROCEDURE compras.proteger_orden_envio_email();

COMMIT;
