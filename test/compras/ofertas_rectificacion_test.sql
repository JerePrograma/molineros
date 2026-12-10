\set ON_ERROR_STOP on
\encoding LATIN1
\ir cambio_adjudicado_rp_test.sql
\ir ../../docs/sql/compras/20261204_solicitud_cambio_adjudicado.sql
-- The production states are structural IDs. The previous fixture also verifies its custom catalog.
UPDATE compras.requerimiento SET estado=7 WHERE id_requerimiento=601;
UPDATE compras.requerimiento SET estado=3 WHERE id_requerimiento=602;
ALTER TABLE compras.requerimiento_presupuesto ADD COLUMN IF NOT EXISTS dl_group_id bigint DEFAULT 1, ADD COLUMN IF NOT EXISTS nombre_original varchar DEFAULT 'Original.pdf';
\ir ../../docs/sql/compras/20261209_ofertas_rectificacion.sql
\ir ../../docs/sql/compras/20261209_ofertas_rectificacion.sql
DO $versiones$
DECLARE v1 bigint; v2 bigint; filas_aplicadas integer;
BEGIN
    v1:=compras.registrar_version_oferta(601,102,'abm');
    IF v1<=0 OR (SELECT count(*) FROM compras.requerimiento_oferta_version WHERE id_requerimiento=601 AND aplicada)<>1 THEN
        RAISE EXCEPTION 'No se conservo la fuente adjudicada antes de editar'; END IF;
    IF compras.registrar_version_oferta(601,102,'abm')<>v1 THEN RAISE EXCEPTION 'Un reintento duplico la version'; END IF;
    UPDATE compras.requerimiento_comparativa_detalle SET importe_unitario=20 WHERE id_comparativa=1101 AND id_prestacion=11;
    v2:=compras.registrar_version_oferta(601,102,'abm');
    IF v2=v1 OR NOT compras.tiene_oferta_pendiente_adjudicacion(601) THEN RAISE EXCEPTION 'La nueva propuesta no se distingue de la aplicada'; END IF;
    IF (SELECT count(*) FROM compras.requerimiento_oferta_version WHERE id_requerimiento=601 AND vigente)<>1
       OR (SELECT count(*) FROM compras.requerimiento_oferta_version WHERE id_requerimiento=601)<>2 THEN
        RAISE EXCEPTION 'Se perdio la version anterior o quedaron dos vigentes'; END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.requerimiento_detalle WHERE id_detalle=801 AND cantidad=2 AND precio_unitario_estimado=6.55)
       OR NOT EXISTS (SELECT 1 FROM autorizaciones.reclamos_prestacionales_prestaciones WHERE id=901 AND importe=6.55) THEN
        RAISE EXCEPTION 'Registrar una oferta modifico la adjudicacion o el RP'; END IF;
    filas_aplicadas:=compras.aplicar_cambio_adjudicado_rp(601,701,102,102,1001,ARRAY[801,802],ARRAY[2,3],ARRAY[20,9.14],'abm');
    IF filas_aplicadas<>2 THEN RAISE EXCEPTION 'No se aplico la rectificacion del mismo prestador'; END IF;
    PERFORM compras.marcar_oferta_adjudicada(601,102,'abm');
    IF compras.tiene_oferta_pendiente_adjudicacion(601) OR NOT EXISTS(
        SELECT 1 FROM compras.requerimiento_oferta_version WHERE id_version=v2 AND aplicada AND vigente) THEN
        RAISE EXCEPTION 'La rectificacion no identifico la version aplicada'; END IF;
    IF (SELECT estado FROM compras.requerimiento WHERE id_requerimiento=601)<>7
       OR (SELECT id_reclamo_prestacional FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento=601)<>701 THEN
        RAISE EXCEPTION 'La rectificacion cambio el estado o el RP'; END IF;
    -- Una oferta registrada antes del cierre debe capturarse como aplicada antes de reemplazarla.
    UPDATE compras.requerimiento SET estado=2 WHERE id_requerimiento=602;
    v1:=compras.registrar_version_oferta(602,102,'abm');
    UPDATE compras.requerimiento SET estado=3 WHERE id_requerimiento=602;
    v2:=compras.registrar_version_oferta(602,102,'abm');
    IF v2<>v1 OR NOT EXISTS(
        SELECT 1 FROM compras.requerimiento_oferta_version WHERE id_version=v1 AND aplicada) THEN
        RAISE EXCEPTION 'El cierre posterior no conservo la oferta aplicada'; END IF;
    UPDATE compras.requerimiento_comparativa_detalle SET importe_unitario=18 WHERE id_comparativa=1102 AND id_prestacion=11;
    v2:=compras.registrar_version_oferta(602,102,'abm');
    IF NOT compras.tiene_oferta_pendiente_adjudicacion(602) OR EXISTS(
        SELECT 1 FROM compras.requerimiento_oferta_version WHERE id_version=v2 AND aplicada) THEN
        RAISE EXCEPTION 'La propuesta posterior al cierre se marco como aplicada'; END IF;
END;
$versiones$;
SELECT 'VERSIONES_Y_MISMO_PRESTADOR_OK' AS resultado;
