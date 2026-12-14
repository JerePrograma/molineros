\set ON_ERROR_STOP on
\encoding LATIN1
-- Ejecutar en base de prueba vacía, fuera del portal.
DO $$
BEGIN
    IF current_database() NOT LIKE 'compras_cambio_adj_test_%' THEN
        RAISE EXCEPTION 'Se requiere una base de prueba aislada compras_cambio_adj_test_*.';
    END IF;
END;
$$;
CREATE SCHEMA compras;
CREATE TABLE compras.requerimiento(id_requerimiento integer PRIMARY KEY);
INSERT INTO compras.requerimiento VALUES (1001),(1002);
CREATE TABLE compras.fixture_retiro_externo(id_requerimiento integer,id_rp integer,usuario varchar,motivo varchar);
CREATE FUNCTION compras.retirar_preparacion_por_cambio_adjudicado(integer,integer,varchar,varchar)
RETURNS bigint LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO compras.fixture_retiro_externo VALUES($1,$2,$3,$4);
    RETURN 1;
END;
$$;
CREATE FUNCTION compras.impacto_cambio_adjudicado(integer)
RETURNS TABLE(id_requerimiento integer, estado integer, estado_descripcion varchar,
        id_reclamo_prestacional integer,id_orden_compra integer) LANGUAGE sql STABLE AS $$
    SELECT id_requerimiento,3,'AUTORIZADO'::varchar,81,72 FROM compras.requerimiento WHERE id_requerimiento=$1;
$$;
-- La comparativa es una frontera de este ensayo de coordinacion; las versiones se verifican en ofertas_rectificacion_test.sql.
CREATE FUNCTION compras.condiciones_rectificacion_oferta(integer,integer) RETURNS jsonb LANGUAGE sql STABLE AS $$ SELECT '{}'::jsonb $$;
CREATE FUNCTION compras.registrar_version_oferta(integer,integer,varchar) RETURNS bigint LANGUAGE sql AS $$ SELECT 1::bigint $$;
CREATE FUNCTION compras.marcar_oferta_adjudicada(integer,integer,varchar) RETURNS bigint LANGUAGE sql AS $$ SELECT 1::bigint $$;
CREATE FUNCTION compras.actualizar_solicitud_autorizacion(integer,varchar,bigint,varchar) RETURNS bigint LANGUAGE sql AS $$ SELECT 0::bigint $$;
\ir ../../docs/sql/compras/20261204_solicitud_cambio_adjudicado.sql
\ir ../../docs/sql/compras/20261204_solicitud_cambio_adjudicado.sql

DO $test$
DECLARE
    v_id integer;
    v_reemplazo integer;
    v_retoma integer;
    v_s compras.requerimiento_cambio_adjudicado;
BEGIN
    v_id := compras.registrar_solicitud_cambio_adjudicado(1001,10,20,45,'Anterior','Alternativa',10,22,
            repeat('a',64)::varchar,repeat('b',64)::varchar,'Rectificar','abm','Liquidaciones','Pago imputado',0);
    IF (SELECT count(*) FROM compras.pendientes_cambio_adjudicado(ARRAY[1001,1002,1001]) WHERE id_requerimiento=1001 AND area_pendiente='Liquidaciones') <> 1
            OR EXISTS(SELECT 1 FROM compras.pendientes_cambio_adjudicado(ARRAY[1002]))
            OR EXISTS(SELECT 1 FROM compras.pendientes_cambio_adjudicado(ARRAY[]::integer[])) THEN
        RAISE EXCEPTION 'La bandeja mezcla requerimientos o repite el aviso de área.';
    END IF;
    INSERT INTO compras.requerimiento_cambio_adjudicado_detalle
        VALUES(v_id,205,90,'Flete',0,0,0,1,22,22);
    SELECT * INTO STRICT v_s FROM compras.requerimiento_cambio_adjudicado WHERE id_solicitud=v_id;
    IF v_s.impacto_inicial->>'estado_descripcion' <> 'AUTORIZADO' OR v_s.impacto_inicial->>'id_orden_compra' <> '72'
            OR v_s.area_pendiente <> 'Liquidaciones' OR v_s.total_nuevo-v_s.total_anterior <> 12 THEN
        RAISE EXCEPTION 'Snapshot incompleto.';
    END IF;
    BEGIN
        PERFORM compras.registrar_solicitud_cambio_adjudicado(1001,10,21,48,'Anterior','Otra',10,18,
                repeat('d',64)::varchar,repeat('e',64)::varchar,'Pantalla vieja','abm',NULL,'Aplicar',0);
        RAISE EXCEPTION 'Se aceptó una revisión obsoleta.' USING ERRCODE='P9001';
    EXCEPTION WHEN raise_exception THEN NULL;
    END;
    v_retoma := compras.registrar_solicitud_cambio_adjudicado(1001,10,20,45,'Anterior','Alternativa',10,22,
            repeat('c',64)::varchar,repeat('b',64)::varchar,'Conciliado pago','abm2','Autorizaciones','Cambian prestaciones',v_id);
    IF v_retoma<>v_id OR NOT EXISTS (SELECT 1 FROM compras.requerimiento_cambio_adjudicado WHERE id_solicitud=v_id
            AND area_pendiente='Autorizaciones' AND jsonb_array_length(seguimiento)=1 AND motivo='Rectificar') THEN
        RAISE EXCEPTION 'La retoma entre áreas perdió trazabilidad.';
    END IF;
    BEGIN
        v_reemplazo := compras.registrar_solicitud_cambio_adjudicado(1001,10,21,48,'Anterior','Otra',10,18,
                repeat('d',64)::varchar,repeat('e',64)::varchar,'Otra oferta','abm',NULL,'Aplicar',v_id);
        RAISE EXCEPTION 'Falla posterior simulada' USING ERRCODE='P9002';
    EXCEPTION WHEN SQLSTATE 'P9002' THEN NULL;
    END;
    IF NOT EXISTS(SELECT 1 FROM compras.requerimiento_cambio_adjudicado WHERE id_solicitud=v_id AND situacion='PENDIENTE')
            OR (SELECT count(*) FROM compras.requerimiento_cambio_adjudicado)<>1 THEN
        RAISE EXCEPTION 'La sustitución parcial no hizo rollback.';
    END IF;
    v_reemplazo := compras.registrar_solicitud_cambio_adjudicado(1001,10,21,48,'Anterior','Otra',10,18,
            repeat('d',64)::varchar,repeat('e',64)::varchar,'Otra oferta','abm3',NULL,'Aplicar',v_id);
    IF v_reemplazo=v_id OR NOT EXISTS(SELECT 1 FROM compras.requerimiento_cambio_adjudicado WHERE id_solicitud=v_id
            AND situacion='REEMPLAZADA' AND usuario_resolucion='abm3') THEN RAISE EXCEPTION 'Reemplazo sin huella.'; END IF;
    IF compras.finalizar_solicitud_cambio_adjudicado(1002,v_reemplazo,repeat('f',64)::varchar,'abm','Resolución',89)
            OR NOT compras.finalizar_solicitud_cambio_adjudicado(1001,v_reemplazo,repeat('f',64)::varchar,'abm','Resolución',89)
            OR compras.finalizar_solicitud_cambio_adjudicado(1001,v_reemplazo,repeat('f',64)::varchar,'abm','Duplicado',90) THEN
        RAISE EXCEPTION 'Se aplicó más de una vez o a otro expediente.';
    END IF;
    IF (SELECT count(*) FROM compras.fixture_retiro_externo) <> 1 OR NOT EXISTS
            (SELECT 1 FROM compras.fixture_retiro_externo WHERE id_requerimiento=1001 AND id_rp=81
                 AND usuario='abm' AND motivo='Resolución') THEN
        RAISE EXCEPTION 'La baja de preparación externa no acompañó exactamente una aplicación.';
    END IF;
    IF EXISTS(SELECT 1 FROM compras.pendientes_cambio_adjudicado(ARRAY[1001,1002])) THEN
        RAISE EXCEPTION 'La bandeja conserva una rectificación ya aplicada.';
    END IF;
    IF NOT EXISTS(SELECT 1 FROM compras.requerimiento_cambio_adjudicado WHERE id_solicitud=v_reemplazo AND id_orden_nueva=89
            AND situacion='APLICADA' AND revision_resolucion=repeat('f',64) AND fecha_resolucion IS NOT NULL)
            OR NOT EXISTS(SELECT 1 FROM compras.requerimiento_cambio_adjudicado_detalle WHERE id_solicitud=v_id AND total_nuevo=22)
            THEN RAISE EXCEPTION 'Se perdió el historial al aplicar la nueva OC.'; END IF;
END;
$test$;

-- Dependencia de RP de la prueba Java de coordinación. El aplicador real tiene su propia prueba clínica.
CREATE TABLE compras.fixture_aplicacion(id_requerimiento integer,id_rp integer,id_prestador integer,id_documento integer,
    ids integer[],cantidades integer[],unitarios numeric[]);
CREATE FUNCTION compras.aplicar_cambio_adjudicado_rp(integer,integer,integer,integer,integer,
    integer[],integer[],numeric[],varchar) RETURNS integer LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO compras.fixture_aplicacion VALUES ($1,$2,$4,$5,$6,$7,$8);
    RETURN 1;
END;
$$;
-- Estas dos fronteras devuelven los parametros recibidos por PostgreSQL para verificar su binding JDBC.
CREATE FUNCTION compras.impedimento_prestaciones_cambio(integer,integer,integer[],integer[])
RETURNS text LANGUAGE sql STABLE AS $$
    SELECT $1::text || '|' || $2::text || '|' || $3::text || '|' || $4::text;
$$;
CREATE FUNCTION compras.iniciar_cambio_empresa(integer,integer,varchar,varchar,varchar,varchar,varchar,integer[],numeric[])
RETURNS TABLE(ids integer[],unitarios numeric[],motivo varchar) LANGUAGE sql STABLE AS $$
    SELECT $8,$9,$7;
$$;
CREATE FUNCTION compras.fixture_fallo_finalizacion() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.usuario_resolucion = 'abm_falla' THEN
        RAISE EXCEPTION 'Falla inyectada después de aplicar RP.';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER verificar_fallo_finalizacion BEFORE UPDATE ON compras.requerimiento_cambio_adjudicado
    FOR EACH ROW EXECUTE PROCEDURE compras.fixture_fallo_finalizacion();

