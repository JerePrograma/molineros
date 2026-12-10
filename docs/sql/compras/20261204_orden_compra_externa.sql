-- PostgreSQL 9.6. Referencias de OC externas de la serie numerica de OSPIM.
BEGIN;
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

COMMIT;
