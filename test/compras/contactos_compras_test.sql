\set ON_ERROR_STOP on
DO $entorno$
BEGIN
    IF current_database() NOT LIKE 'compras_contactos_test_%' OR to_regnamespace('compras') IS NOT NULL THEN
        RAISE EXCEPTION 'Se requiere una base sintetica vacia compras_contactos_test_*.';
    END IF;
END;
$entorno$;
SET plpgsql.check_asserts = on;
CREATE SCHEMA compras;
CREATE TABLE public.tipo_contacto_e (id_tipo_contacto_e varchar(1) PRIMARY KEY, descripcion varchar(50));
INSERT INTO public.tipo_contacto_e VALUES ('E','E-Mail'),('S','Sitio Web'),('F','Facturacion');
CREATE TABLE public.prestador (id_prestador integer PRIMARY KEY, email_orden_compra varchar(254), baja_fecha timestamp);
CREATE SEQUENCE public.contacto_e_id_seq START WITH 100;
CREATE TABLE public.contacto_e (
    id_contacto_e integer PRIMARY KEY DEFAULT nextval('public.contacto_e_id_seq'),
    tipo_contacto_e varchar(1) NOT NULL REFERENCES public.tipo_contacto_e,
    vigen_desde timestamp NOT NULL, contacto varchar(100), observaciones varchar(250),
    alta_fecha timestamp NOT NULL, alta_usr varchar(15) NOT NULL,
    modi_fecha timestamp NOT NULL, modi_usr varchar(15) NOT NULL,
    baja_fecha timestamp, baja_usr varchar(15), seccional integer
);
CREATE TABLE public.prestad_contacto_e (
    id_prestador integer NOT NULL REFERENCES public.prestador,
    id_contacto_e integer NOT NULL REFERENCES public.contacto_e,
    vigen_desde timestamp NOT NULL, id_domicilio integer
);
INSERT INTO public.prestador VALUES
 (10,'  migrado@example.invalid  ',NULL),(11,'existente@example.invalid',NULL),
 (12,'',NULL),(13,'   ',NULL),(14,'dato legacy invalido',NULL),
 (15,NULL,NULL),(16,NULL,NULL),(17,'inactivo@example.invalid',LOCALTIMESTAMP);
INSERT INTO public.contacto_e (id_contacto_e,tipo_contacto_e,vigen_desde,contacto,alta_fecha,alta_usr,modi_fecha,modi_usr)
VALUES (1,'E',LOCALTIMESTAMP,'general@example.invalid',LOCALTIMESTAMP,session_user,LOCALTIMESTAMP,session_user),
       (2,'F',LOCALTIMESTAMP,'factura@example.invalid',LOCALTIMESTAMP,session_user,LOCALTIMESTAMP,session_user),
       (3,'S',LOCALTIMESTAMP,'https://example.invalid',LOCALTIMESTAMP,session_user,LOCALTIMESTAMP,session_user);
INSERT INTO public.prestad_contacto_e VALUES
 (10,1,LOCALTIMESTAMP,NULL),(16,1,LOCALTIMESTAMP,NULL),(10,2,LOCALTIMESTAMP,NULL),(10,3,LOCALTIMESTAMP,NULL);
\ir ../../docs/sql/compras/20261210_contactos_compras_orden_compra.sql
DO $migracion$
BEGIN
    ASSERT (SELECT descripcion='Compras' FROM public.tipo_contacto_e WHERE id_tipo_contacto_e='C');
    ASSERT NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public'
                       AND table_name='prestador' AND column_name='email_orden_compra');
    ASSERT (SELECT count(*)=4 FROM public.contacto_e WHERE tipo_contacto_e='C');
    ASSERT (SELECT count(*)=3 FROM public.contacto_e WHERE tipo_contacto_e IN ('E','F','S'));
    ASSERT EXISTS (SELECT 1 FROM compras.cotizacion_contactos_prestador(10)
                   WHERE tipo_contacto_e='C' AND contacto='migrado@example.invalid');
    ASSERT EXISTS (SELECT 1 FROM compras.cotizacion_contactos_prestador(14)
                   WHERE tipo_contacto_e='C' AND contacto='dato legacy invalido'), 'dato invalido conservado sin truncar';
    ASSERT EXISTS (SELECT 1 FROM compras.cotizacion_contactos_prestador(17)
                   WHERE tipo_contacto_e='C' AND contacto='inactivo@example.invalid'), 'se conserva tambien la ficha inactiva';
    ASSERT NOT EXISTS (SELECT 1 FROM compras.cotizacion_contactos_prestador(12) WHERE tipo_contacto_e='C');
END;
$migracion$;
-- Simula reinstalar el agregado anterior: la normalizacion no debe duplicar contactos C vigentes.
ALTER TABLE public.prestador ADD COLUMN email_orden_compra varchar(254);
UPDATE public.prestador SET email_orden_compra=' EXISTENTE@example.invalid ' WHERE id_prestador=11;
CREATE TEMP TABLE cantidad_antes AS SELECT count(*) AS cantidad FROM public.contacto_e;
\ir ../../docs/sql/compras/20261210_contactos_compras_orden_compra.sql
\ir ../../docs/sql/compras/20261210_contactos_compras_orden_compra.sql
DO $reintento$
BEGIN
    ASSERT (SELECT count(*)=(SELECT cantidad FROM cantidad_antes) FROM public.contacto_e), 'reintento sin duplicados';
    ASSERT (SELECT count(*)=1 FROM compras.cotizacion_contactos_prestador(11) WHERE tipo_contacto_e='C');
END;
$reintento$;
INSERT INTO public.contacto_e (id_contacto_e,tipo_contacto_e,vigen_desde,contacto,alta_fecha,alta_usr,modi_fecha,modi_usr)
VALUES (10,'C',LOCALTIMESTAMP,'compras@example.invalid',LOCALTIMESTAMP,session_user,LOCALTIMESTAMP,session_user),
       (11,'C',LOCALTIMESTAMP,'COMPRAS@example.invalid',LOCALTIMESTAMP,session_user,LOCALTIMESTAMP,session_user),
       (12,'C',LOCALTIMESTAMP,'otra@example.invalid',LOCALTIMESTAMP,session_user,LOCALTIMESTAMP,session_user),
       (13,'C',LOCALTIMESTAMP + interval '1 day','futuro@example.invalid',LOCALTIMESTAMP,session_user,LOCALTIMESTAMP,session_user),
       (14,'C',LOCALTIMESTAMP,'baja@example.invalid',LOCALTIMESTAMP,session_user,LOCALTIMESTAMP,session_user),
       (15,'C',LOCALTIMESTAMP,'relacion-futura@example.invalid',LOCALTIMESTAMP,session_user,LOCALTIMESTAMP,session_user),
       (16,'C',LOCALTIMESTAMP,'invalido',LOCALTIMESTAMP,session_user,LOCALTIMESTAMP,session_user),
       (17,'E',LOCALTIMESTAMP,'general@example.invalid',LOCALTIMESTAMP,session_user,LOCALTIMESTAMP,session_user),
       (18,'F',LOCALTIMESTAMP,'facturacion@example.invalid',LOCALTIMESTAMP,session_user,LOCALTIMESTAMP,session_user),
       (19,'S',LOCALTIMESTAMP,'https://example.invalid',LOCALTIMESTAMP,session_user,LOCALTIMESTAMP,session_user);
UPDATE public.contacto_e SET baja_fecha=LOCALTIMESTAMP WHERE id_contacto_e=14;
INSERT INTO public.prestad_contacto_e VALUES
 (15,10,LOCALTIMESTAMP,NULL),(15,11,LOCALTIMESTAMP,90),(15,12,LOCALTIMESTAMP,91),
 (15,13,LOCALTIMESTAMP,NULL),(15,14,LOCALTIMESTAMP,NULL),(15,15,LOCALTIMESTAMP + interval '1 day',NULL),
 (15,16,LOCALTIMESTAMP,NULL),(15,17,LOCALTIMESTAMP,NULL),(15,18,LOCALTIMESTAMP,NULL),(15,19,LOCALTIMESTAMP,NULL);
SELECT 'contactos_compras SQL: OK migracion, catalogo, conservacion, idempotencia y vinculos.' AS resultado;

-- Datos aislados del ABM. Se simula solo la funcion legacy que actualiza el check.
ALTER TABLE public.prestador ADD COLUMN solicitar_cotizacion boolean DEFAULT false;
CREATE TABLE public.prestad_lugar_atencion (
    id_prestador integer NOT NULL, id_domicilio integer NOT NULL, vigen_desde timestamp NOT NULL,
    baja_fecha timestamp, PRIMARY KEY (id_prestador, id_domicilio)
);
INSERT INTO public.prestad_lugar_atencion VALUES
    (15,90,LOCALTIMESTAMP,NULL), (15,91,LOCALTIMESTAMP,LOCALTIMESTAMP),
    (16,92,LOCALTIMESTAMP,NULL), (11,93,LOCALTIMESTAMP + interval '1 day',NULL);
CREATE SCHEMA autorizaciones;
CREATE FUNCTION autorizaciones.actualizar_solicitar_cotizacion_prestador(integer,boolean,varchar)
RETURNS integer LANGUAGE plpgsql AS $test$
DECLARE filas integer;
BEGIN
    UPDATE public.prestador SET solicitar_cotizacion=$2 WHERE id_prestador=$1;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$test$;

-- Solo se implementan los efectos del padron necesarios para probar el rollback del ABM.
CREATE FUNCTION autorizaciones.actualizar_prestador(varchar,integer,varchar,varchar,varchar,varchar,
    boolean,date,boolean,varchar,date,varchar,integer,varchar,varchar)
RETURNS void LANGUAGE sql AS $$
    UPDATE public.prestador SET baja_fecha=baja_fecha WHERE id_prestador=$13;
$$;
CREATE FUNCTION autorizaciones.borrar_contacto_prestador(integer,integer,varchar)
RETURNS void LANGUAGE sql AS $$
    UPDATE public.contacto_e SET baja_fecha=LOCALTIMESTAMP WHERE id_contacto_e=$2;
$$;
CREATE FUNCTION autorizaciones.insertar_contactose_prestador(integer,integer,varchar,varchar,varchar,varchar)
RETURNS void LANGUAGE sql AS $$
    WITH nuevo AS (
        INSERT INTO public.contacto_e(tipo_contacto_e,vigen_desde,contacto,observaciones,
            alta_fecha,alta_usr,modi_fecha,modi_usr) VALUES ($3,now(),$4,$5,now(),$6,now(),$6)
        RETURNING id_contacto_e
    )
    INSERT INTO public.prestad_contacto_e SELECT $1,id_contacto_e,now(),$2 FROM nuevo;
$$;
