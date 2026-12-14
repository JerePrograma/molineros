-- PostgreSQL 9.6.5. Instalar junto con Java/JSP que usan el contacto C - Compras.
-- Ejecutar completo despues del instalador de Compras de noviembre/diciembre.
-- Migra el valor anterior sin truncarlo. Cualquier error revierte tambien el DROP.
BEGIN;
SET LOCAL lock_timeout = '5s';

LOCK TABLE public.prestador IN ACCESS EXCLUSIVE MODE;
LOCK TABLE public.tipo_contacto_e, public.contacto_e, public.prestad_contacto_e
    IN SHARE ROW EXCLUSIVE MODE;

DO $contactos_compras$
DECLARE
    fila record;
    nuevo_contacto integer;
    capacidad integer;
BEGIN
    IF EXISTS (SELECT 1 FROM public.tipo_contacto_e
               WHERE id_tipo_contacto_e = 'C' AND lower(btrim(descripcion)) IS DISTINCT FROM 'compras') THEN
        RAISE EXCEPTION 'El tipo de contacto C ya existe con otro significado. No se modifico el catalogo.';
    END IF;
    INSERT INTO public.tipo_contacto_e (id_tipo_contacto_e, descripcion)
    SELECT 'C', 'Compras'
    WHERE NOT EXISTS (SELECT 1 FROM public.tipo_contacto_e WHERE id_tipo_contacto_e = 'C');

    IF EXISTS (SELECT 1 FROM pg_catalog.pg_attribute
               WHERE attrelid = 'public.prestador'::regclass AND attname = 'email_orden_compra'
                 AND NOT attisdropped) THEN
        SELECT character_maximum_length INTO capacidad
          FROM information_schema.columns
         WHERE table_schema = 'public' AND table_name = 'contacto_e' AND column_name = 'contacto';
        IF capacidad IS NOT NULL AND EXISTS (
            SELECT 1 FROM public.prestador
             WHERE length(btrim(email_orden_compra)) > capacidad
        ) THEN
            RAISE EXCEPTION 'Hay correos de OC que superan la capacidad de contacto_e.contacto. La columna original se conserva.';
        END IF;

        FOR fila IN SELECT id_prestador, btrim(email_orden_compra) AS correo
                      FROM public.prestador
                     WHERE NULLIF(btrim(email_orden_compra), '') IS NOT NULL
                     ORDER BY id_prestador
        LOOP
            IF NOT EXISTS (
                SELECT 1 FROM public.prestad_contacto_e pce
                JOIN public.contacto_e ce ON ce.id_contacto_e = pce.id_contacto_e
                WHERE pce.id_prestador = fila.id_prestador AND ce.tipo_contacto_e = 'C'
                  AND lower(btrim(ce.contacto)) = lower(fila.correo) AND ce.baja_fecha IS NULL
                  AND ce.vigen_desde <= LOCALTIMESTAMP AND pce.vigen_desde <= LOCALTIMESTAMP
            ) THEN
                INSERT INTO public.contacto_e (tipo_contacto_e, vigen_desde, contacto, observaciones,
                        alta_fecha, alta_usr, modi_fecha, modi_usr)
                VALUES ('C', LOCALTIMESTAMP, fila.correo, 'Migrado desde prestador.email_orden_compra',
                        LOCALTIMESTAMP, session_user, LOCALTIMESTAMP, session_user)
                RETURNING id_contacto_e INTO nuevo_contacto;
                INSERT INTO public.prestad_contacto_e (id_prestador, id_contacto_e, vigen_desde, id_domicilio)
                VALUES (fila.id_prestador, nuevo_contacto, LOCALTIMESTAMP, NULL);
            END IF;
        END LOOP;

        IF EXISTS (
            SELECT 1 FROM public.prestador p
            WHERE NULLIF(btrim(p.email_orden_compra), '') IS NOT NULL
              AND NOT EXISTS (
                  SELECT 1 FROM public.prestad_contacto_e pce
                  JOIN public.contacto_e ce ON ce.id_contacto_e = pce.id_contacto_e
                  WHERE pce.id_prestador = p.id_prestador AND ce.tipo_contacto_e = 'C'
                    AND lower(btrim(ce.contacto)) = lower(btrim(p.email_orden_compra))
                    AND ce.baja_fecha IS NULL AND ce.vigen_desde <= LOCALTIMESTAMP
                    AND pce.vigen_desde <= LOCALTIMESTAMP
              )
        ) THEN
            RAISE EXCEPTION 'No se pudo conservar cada correo de OC como contacto C vinculado al prestador.';
        END IF;
        ALTER TABLE public.prestador DROP COLUMN email_orden_compra RESTRICT;
    END IF;
END;
$contactos_compras$;

-- Se conserva el contrato utilizado por la notificacion de cotizaciones.
-- El Helper de OC elige C; la invitacion a cotizar continua eligiendo E.
CREATE OR REPLACE FUNCTION compras.cotizacion_contactos_prestador(p_prestador integer)
RETURNS TABLE (id_contacto_e public.contacto_e.id_contacto_e%TYPE,
    tipo_contacto_e public.contacto_e.tipo_contacto_e%TYPE,
    contacto public.contacto_e.contacto%TYPE, contacto_clave text,
    baja_fecha public.contacto_e.baja_fecha%TYPE, modi_fecha public.contacto_e.modi_fecha%TYPE,
    alta_fecha public.contacto_e.alta_fecha%TYPE, contacto_desde public.contacto_e.vigen_desde%TYPE,
    relacion_desde public.prestad_contacto_e.vigen_desde%TYPE)
LANGUAGE sql STABLE AS $contactos$
    SELECT ce.id_contacto_e, ce.tipo_contacto_e, ce.contacto, lower(btrim(ce.contacto)),
           ce.baja_fecha, ce.modi_fecha, ce.alta_fecha, ce.vigen_desde, pce.vigen_desde
      FROM public.prestad_contacto_e pce
      JOIN public.contacto_e ce ON ce.id_contacto_e = pce.id_contacto_e
      JOIN public.tipo_contacto_e tipo ON tipo.id_tipo_contacto_e = ce.tipo_contacto_e
     WHERE pce.id_prestador = p_prestador;
$contactos$;

COMMIT;
