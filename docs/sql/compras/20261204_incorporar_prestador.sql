-- Incorporacion de un prestador a una cotizacion sin generar un envio SMTP.
-- Instalar junto con el Java que reconoce INCORPORADO.
BEGIN;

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

COMMIT;
