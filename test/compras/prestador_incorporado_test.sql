-- Ejecutar en una base PostgreSQL temporal y vacia.
\set ON_ERROR_STOP on
CREATE SCHEMA compras;
CREATE TABLE public.prestador(id_prestador integer PRIMARY KEY, descripcion varchar, cuit varchar, sucursal integer, baja_fecha timestamp,
    solicitar_cotizacion boolean DEFAULT true);
CREATE TABLE compras.requerimiento(id_requerimiento integer PRIMARY KEY,estado integer,baja_fecha timestamp);
CREATE TABLE compras.requerimiento_detalle(id_requerimiento integer,id_tipo_prestacion integer,baja_fecha timestamp);
CREATE TABLE compras.tipo_prestacion(id_tipo_prestacion integer PRIMARY KEY,descripcion varchar);
CREATE TABLE public.prestador_rubro(id_prestador integer,rubro varchar);
CREATE TABLE public.system_config(id varchar PRIMARY KEY,valor varchar);
CREATE TABLE compras.requerimiento_reclamo_prestacional(id_requerimiento integer);
CREATE TABLE compras.orden_compra(id_requerimiento integer,baja_fecha timestamp);
CREATE TABLE compras.requerimiento_cotizacion_prestador(
    id_requerimiento integer REFERENCES compras.requerimiento,id_prestador integer REFERENCES public.prestador,
    estado_envio varchar(20) NOT NULL CHECK(estado_envio IN ('PENDIENTE','PROCESANDO','ENVIADO','COTIZADO','EMAIL_INVALIDO','ERROR')),
    intentos integer NOT NULL CHECK(intentos>=0),fecha_envio timestamp,fecha_ultimo_intento timestamp,email_destino varchar,
    ultimo_error varchar,alta_usr varchar,modi_usr varchar,modi_fecha timestamp,fecha_creacion timestamp,PRIMARY KEY(id_requerimiento,id_prestador),
    CHECK(estado_envio NOT IN ('ENVIADO','COTIZADO') OR fecha_envio IS NOT NULL)
);
CREATE TABLE compras.catalogo_estado(id integer,descripcion varchar);
INSERT INTO compras.catalogo_estado VALUES(2,'ENVIADO A COTIZAR');
CREATE FUNCTION compras.listar_estados_requerimiento() RETURNS TABLE(id integer,descripcion varchar)
LANGUAGE sql AS $$ SELECT e.id,e.descripcion FROM compras.catalogo_estado e $$;
CREATE FUNCTION compras.cotizacion_prestadores_notificados(integer)
RETURNS TABLE(id_prestador integer,descripcion varchar,cuit varchar,email varchar,id_tipo_prestador integer,
              tipo_prestador varchar,baja_fecha timestamp,solicitar_cotizacion boolean,estado_envio varchar,email_destino varchar)
LANGUAGE sql STABLE AS $$
    SELECT p.id_prestador,p.descripcion,p.cuit,NULL::varchar,1,'Prestador'::varchar,p.baja_fecha,true,c.estado_envio,c.email_destino
      FROM public.prestador p JOIN compras.requerimiento_cotizacion_prestador c USING(id_prestador)
     WHERE c.id_requerimiento=$1;
$$;
INSERT INTO public.prestador(id_prestador,descripcion,cuit,sucursal,baja_fecha) VALUES (1,'Clinica Uno','20-12345678-1',1,NULL),(2,'Clinica Dos','20-12345678-1',2,NULL),
    (3,'Prestador con envio','20-77777777-1',1,NULL),(4,'Prestador con intento','20-44444444-1',1,NULL),
    (5,'Prestador inactivo','20-55555555-1',1,now());
INSERT INTO compras.requerimiento VALUES (1,2,NULL),(2,2,NULL),(3,2,NULL),(4,7,NULL);
INSERT INTO compras.tipo_prestacion VALUES(7,'CLINICA');
INSERT INTO compras.requerimiento_detalle VALUES(1,7,NULL);
INSERT INTO public.prestador_rubro VALUES(1,'CLINICA'),(2,'CLINICA');
INSERT INTO public.system_config VALUES('COMPRAS_EXCEPCIONES_PRESTADOR_REQUERIMIENTO','');
INSERT INTO compras.requerimiento_reclamo_prestacional VALUES(3);
INSERT INTO compras.orden_compra VALUES(2,NULL);
INSERT INTO compras.requerimiento_cotizacion_prestador(id_requerimiento,id_prestador,estado_envio,intentos,fecha_envio,alta_usr)
VALUES (1,3,'ENVIADO',1,now(),'anterior'),(1,4,'PROCESANDO',1,NULL,'anterior');
\ir ../../docs/sql/compras/20261204_incorporar_prestador.sql
\ir ../../docs/sql/compras/20261204_incorporar_prestador.sql

DO $prueba$
BEGIN
    IF (SELECT count(*) FROM compras.buscar_prestador_incorporacion('20123456781'))<>2 OR
       (SELECT count(*) FROM compras.buscar_prestador_incorporacion('1'))<>1 THEN
        RAISE EXCEPTION 'La busqueda no distingue fichas por CUIT y sucursal o por ID';
    END IF;
    IF compras.incorporar_prestador_cotizacion(1,1,'Oferta por otra via','abm',2)<>1 OR
       compras.incorporar_prestador_cotizacion(1,1,'Repetido','otro',2)<>0 THEN
        RAISE EXCEPTION 'Incorporacion o reintento incorrectos';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.requerimiento_cotizacion_prestador
        WHERE id_requerimiento=1 AND id_prestador=1 AND estado_envio='INCORPORADO' AND intentos=0
        AND alta_usr='abm' AND fecha_envio IS NULL AND email_destino IS NULL
        AND fecha_incorporacion_manual IS NOT NULL AND motivo_incorporacion_manual='Oferta por otra via') THEN
        RAISE EXCEPTION 'La incorporacion no preservo el origen';
    END IF;
    IF NOT EXISTS(SELECT 1 FROM compras.cotizacion_prestadores_con_origen(1)
                  WHERE id_prestador=1 AND estado_envio='INCORPORADO' AND incorporacion_manual) THEN
        RAISE EXCEPTION 'La grilla no ofrece el prestador incorporado antes de la primera carga';
    END IF;
    IF compras.actualizar_estado_prestador_cotizacion('COTIZADO','abm',1,1,'INCORPORADO')<>1 THEN
        RAISE EXCEPTION 'No se registro la oferta externa';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.requerimiento_cotizacion_prestador WHERE id_requerimiento=1 AND id_prestador=1
                   AND estado_envio='COTIZADO' AND fecha_envio IS NULL AND intentos=0) THEN
        RAISE EXCEPTION 'El oferente externo no puede cotizar';
    END IF;
    IF NOT EXISTS(SELECT 1 FROM compras.cotizacion_prestadores_con_origen(1)
                  WHERE id_prestador=1 AND estado_envio='COTIZADO' AND incorporacion_manual)
       OR NOT EXISTS(SELECT 1 FROM compras.cotizacion_prestadores_con_origen(1)
                     WHERE id_prestador=3 AND estado_envio='ENVIADO' AND NOT incorporacion_manual) THEN
        RAISE EXCEPTION 'El portal perdio el origen de una oferta';
    END IF;
    IF compras.actualizar_estado_prestador_cotizacion('ENVIADO','abm',1,1,'COTIZADO')<>1 THEN
        RAISE EXCEPTION 'No se retiro la oferta externa';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.requerimiento_cotizacion_prestador WHERE id_requerimiento=1 AND id_prestador=1
                   AND estado_envio='INCORPORADO' AND fecha_envio IS NULL) THEN
        RAISE EXCEPTION 'Retirar la oferta no restauro la incorporacion manual';
    END IF;
    IF compras.incorporar_prestador_cotizacion(1,3,'Oferta','abm',2)<>0 OR
       compras.incorporar_prestador_cotizacion(1,4,'Oferta','abm',2)<>-2 OR
       compras.incorporar_prestador_cotizacion(1,5,'Oferta','abm',2)<>-1 OR
       compras.incorporar_prestador_cotizacion(2,2,'Oferta','abm',2)<>-1 OR
       compras.incorporar_prestador_cotizacion(3,2,'Oferta','abm',2)<>-1 OR
       compras.incorporar_prestador_cotizacion(4,2,'Oferta','abm',2)<>-1 THEN
        RAISE EXCEPTION 'No se preservo un bloqueo o el registro preexistente';
    END IF;
    IF compras.actualizar_estado_prestador_cotizacion('COTIZADO','abm',1,3,'ENVIADO')<>1 OR
       compras.actualizar_estado_prestador_cotizacion('ENVIADO','abm',1,3,'COTIZADO')<>1 THEN
        RAISE EXCEPTION 'No se retiro la oferta con correo';
    END IF;
    IF NOT EXISTS(SELECT 1 FROM compras.requerimiento_cotizacion_prestador WHERE id_requerimiento=1 AND id_prestador=3
                  AND fecha_envio IS NOT NULL AND intentos=1 AND fecha_incorporacion_manual IS NULL AND estado_envio='ENVIADO') THEN
        RAISE EXCEPTION 'Cambio el circuito de notificacion real';
    END IF;
    BEGIN
        UPDATE compras.requerimiento_cotizacion_prestador SET fecha_envio=now() WHERE id_requerimiento=1 AND id_prestador=1;
        RAISE EXCEPTION 'La incorporacion acepto una fecha de correo';
    EXCEPTION WHEN check_violation THEN NULL;
    END;
    BEGIN
        UPDATE compras.requerimiento_cotizacion_prestador SET fecha_envio=NULL WHERE id_requerimiento=1 AND id_prestador=3;
        RAISE EXCEPTION 'El correo enviado perdio el control de fecha';
    EXCEPTION WHEN check_violation THEN NULL;
    END;
END;
$prueba$;

UPDATE compras.catalogo_estado SET descripcion='A COTIZAR' WHERE id=2;
DO $etiqueta$
BEGIN
    IF compras.incorporar_prestador_cotizacion(1,2,'Catalogo historico','abm',2)<>1 THEN
        RAISE EXCEPTION 'Fallo la etiqueta historica A COTIZAR';
    END IF;
END;
$etiqueta$;

INSERT INTO compras.requerimiento VALUES (5,2,NULL);
INSERT INTO compras.requerimiento_detalle VALUES (5,7,NULL);
INSERT INTO public.prestador(id_prestador,descripcion,cuit,sucursal,solicitar_cotizacion) VALUES
    (6,'Sin habilitacion','20101010101',1,false),(7,'Ficha elegida','20222222229',1,true),
    (8,'Otra sucursal','20222222229',2,true);
DO $excepcion$
BEGIN
    IF compras.registrar_excepcion_rubro_cotizacion(1,7,' ','abm',2) <> -1
       OR compras.registrar_excepcion_rubro_cotizacion(1,7,NULL,'abm',2) <> -1
       OR compras.registrar_excepcion_rubro_cotizacion(1,7,repeat('x',251)::varchar,'abm',2) <> -1
       OR compras.registrar_excepcion_rubro_cotizacion(1,7,'Especial',' ',2) <> -1
       OR compras.registrar_excepcion_rubro_cotizacion(1,5,'Especial','abm',2) <> -1
       OR compras.registrar_excepcion_rubro_cotizacion(1,6,'Especial','abm',2) <> -1
       OR compras.registrar_excepcion_rubro_cotizacion(2,7,'Especial','abm',2) <> -1
       OR compras.registrar_excepcion_rubro_cotizacion(3,7,'Especial','abm',2) <> -1
       OR compras.registrar_excepcion_rubro_cotizacion(4,7,'Especial','abm',2) <> -1
       OR EXISTS (SELECT 1 FROM compras.requerimiento_excepcion_rubro) THEN
        RAISE EXCEPTION 'Una excepcion sin motivo, operador, habilitacion o etapa valida fue aceptada';
    END IF;
    IF compras.registrar_excepcion_rubro_cotizacion(1,7,'  Prestacion excepcional  ','  abm  ',2) <> 1 THEN
        RAISE EXCEPTION 'No se registro la excepcion para la ficha elegida';
    END IF;
    IF compras.registrar_excepcion_rubro_cotizacion(1,7,'Intento duplicado','otro',2) <> 0
       OR NOT compras.tiene_excepcion_rubro_cotizacion(1,7)
       OR compras.tiene_excepcion_rubro_cotizacion(1,8)
       OR compras.tiene_excepcion_rubro_cotizacion(5,7)
       OR (SELECT count(*) FROM compras.listar_excepciones_rubro_cotizacion(1)) <> 1
       OR NOT EXISTS (SELECT 1 FROM compras.listar_excepciones_rubro_cotizacion(1)
            WHERE id_prestador=7 AND descripcion='Ficha elegida' AND fecha IS NOT NULL
              AND usuario='abm' AND motivo='Prestacion excepcional')
       OR EXISTS (SELECT 1 FROM compras.listar_excepciones_rubro_cotizacion(5)) THEN
        RAISE EXCEPTION 'El alcance, la autoria o el motivo de la excepcion no se conservaron';
    END IF;
END;
$excepcion$;

-- Mismo limite de transaccion que el helper cuando la incorporacion rechaza la fila PROCESANDO.
BEGIN;
DO $intento$
BEGIN
    IF compras.registrar_excepcion_rubro_cotizacion(1,4,'Adjuntar su oferta','abm',2) <> 1 THEN
        RAISE EXCEPTION 'No se alcanzo la operacion a revertir';
    END IF;
    IF compras.incorporar_prestador_cotizacion(1,4,'Recibida','abm',2) <> -2 THEN
        RAISE EXCEPTION 'Se esperaba el rechazo de la fila PROCESANDO';
    END IF;
END;
$intento$;
ROLLBACK;
DO $relectura$
BEGIN
    IF compras.tiene_excepcion_rubro_cotizacion(1,4) OR NOT EXISTS
        (SELECT 1 FROM compras.requerimiento_cotizacion_prestador WHERE id_requerimiento=1 AND id_prestador=4
         AND estado_envio='PROCESANDO' AND intentos=1 AND fecha_envio IS NULL) THEN
        RAISE EXCEPTION 'Quedo habilitada la ficha de una operacion revertida o cambio el intento previo';
    END IF;
END;
$relectura$;
