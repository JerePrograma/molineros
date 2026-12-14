\set ON_ERROR_STOP on
\encoding LATIN1
\ir ofertas_rectificacion_test.sql
ALTER TABLE compras.requerimiento ADD afiliado_cuil_titular varchar DEFAULT '20000000001',
    ADD afiliado_int integer DEFAULT 0,ADD modi_fecha timestamp,ADD modi_usr varchar;
ALTER TABLE compras.requerimiento_reclamo_prestacional ADD token_reserva varchar,ADD ultimo_error varchar,
    ADD modi_fecha timestamp,ADD modi_usr varchar,ADD baja_usr varchar;
ALTER TABLE autorizaciones.reclamos_prestacionales ADD cuil_titular varchar DEFAULT '20000000001', ADD inte integer DEFAULT 0;
CREATE TABLE compras.orden_compra_externa (
    id_orden_compra integer UNIQUE REFERENCES compras.orden_compra(id_orden_compra), id_reclamo_prestacional integer);
-- La conciliacion externa tiene su propia suite. Esta frontera registra solo la invalidacion solicitada.
CREATE TABLE compras.fixture_retiro_vinculo(req integer,rp integer,usuario varchar,motivo varchar);
CREATE FUNCTION compras.retirar_preparacion_por_cambio_adjudicado(integer,integer,varchar,varchar)
RETURNS bigint LANGUAGE plpgsql AS $retiro$
BEGIN INSERT INTO compras.fixture_retiro_vinculo VALUES($1,$2,$3,$4); RETURN 1; END;
$retiro$;
\ir ../../docs/sql/compras/20261209_correccion_vinculo_rp.sql
\ir ../../docs/sql/compras/20261209_correccion_vinculo_rp.sql
INSERT INTO autorizaciones.reclamos_prestacionales(id) VALUES(702),(703);
UPDATE autorizaciones.reclamos_prestacionales SET cuil_titular='20000000002' WHERE id=703;
INSERT INTO autorizaciones.reclamos_prestacionales_prestaciones
    (id,id_reclamo_prestacional,id_prestacion,cantidad,importe,comprobante_cuit,comprobante_cuit_sucursal,
     comprobante_tipo,comprobante_nro,comprobante_fecha,comprobante_cantidad,comprobante_importe,comprobante_total,
     estado_aprobacion,cargo_ospim,cargo_ps,cargo_imesa,reconocido_sss)
SELECT id+1000,702,id_prestacion,cantidad,importe,comprobante_cuit,comprobante_cuit_sucursal,
       comprobante_tipo,comprobante_nro,comprobante_fecha,comprobante_cantidad,comprobante_importe,comprobante_total,
       estado_aprobacion,cargo_ospim,cargo_ps,cargo_imesa,reconocido_sss
  FROM autorizaciones.reclamos_prestacionales_prestaciones WHERE id_reclamo_prestacional=701 AND baja_fecha IS NULL;
UPDATE compras.requerimiento SET estado=6 WHERE id_requerimiento=601;
DO $casos$
DECLARE vista record; id1 bigint; id2 bigint; rp0 jsonb; prestaciones0 jsonb; aviso0 jsonb; version0 bigint;
BEGIN
    SELECT * INTO STRICT vista FROM compras.revisar_correccion_vinculo_rp(601,703);
    IF vista.impedimento IS NULL OR vista.impedimento NOT LIKE '%otro afiliado%' THEN
        RAISE EXCEPTION 'Se admitio un RP de otro afiliado'; END IF;
    INSERT INTO compras.orden_compra(id_orden_compra,id_requerimiento) VALUES(9901,601);
    SELECT * INTO STRICT vista FROM compras.revisar_correccion_vinculo_rp(601,702);
    IF vista.impedimento IS NULL OR vista.impedimento NOT LIKE '%OC activa%' THEN RAISE EXCEPTION 'Se admitio la correccion con OC'; END IF;
    UPDATE compras.orden_compra SET id_requerimiento=602 WHERE id_orden_compra=9901;
    INSERT INTO compras.requerimiento_reclamo_prestacional(id_requerimiento,id_reclamo_prestacional,estado)
        VALUES(602,702,'VINCULADO');
    SELECT * INTO STRICT vista FROM compras.revisar_correccion_vinculo_rp(601,702);
    IF vista.impedimento IS DISTINCT FROM 'La compra o uno de los RP tiene una OC activa. Revise su rectificacion antes de corregir el vinculo.' THEN
        RAISE EXCEPTION 'No se detecto la OC del requerimiento asociado al RP de destino'; END IF;
    DELETE FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento=602;
    INSERT INTO compras.orden_compra_externa VALUES(9901,702);
    SELECT * INTO STRICT vista FROM compras.revisar_correccion_vinculo_rp(601,702);
    IF vista.impedimento IS NULL OR vista.impedimento NOT LIKE '%OC activa%' THEN RAISE EXCEPTION 'Falta la OC externa del RP'; END IF;
    UPDATE compras.orden_compra SET baja_fecha=now() WHERE id_orden_compra=9901;
    SELECT * INTO STRICT vista FROM compras.revisar_correccion_vinculo_rp(601,702);
    IF vista.impedimento IS NOT NULL THEN RAISE EXCEPTION 'Una OC dada de baja bloqueo la correccion: %',vista.impedimento; END IF;
    DELETE FROM compras.orden_compra_externa WHERE id_orden_compra=9901;
    DELETE FROM compras.orden_compra WHERE id_orden_compra=9901;
    INSERT INTO compras.imputacion_prueba VALUES(702);
    SELECT * INTO STRICT vista FROM compras.revisar_correccion_vinculo_rp(601,702);
    IF vista.impedimento IS NULL OR vista.impedimento NOT LIKE '%movimientos%' THEN RAISE EXCEPTION 'Se admitio el RP con imputacion'; END IF;
    DELETE FROM compras.imputacion_prueba WHERE id_rp=702;
    SELECT * INTO STRICT vista FROM compras.revisar_correccion_vinculo_rp(601,702);
    IF vista.impedimento IS NOT NULL THEN RAISE EXCEPTION 'No se admitio la coincidencia: %',vista.impedimento; END IF;
    UPDATE compras.requerimiento SET modi_fecha=clock_timestamp() WHERE id_requerimiento=601;
    BEGIN
        PERFORM compras.corregir_vinculo_rp(601,702,vista.revision,'Corregir el RP asociado','abm');
        RAISE EXCEPTION 'Una ficha vieja cambio el vinculo' USING ERRCODE='P0999';
    EXCEPTION WHEN raise_exception THEN NULL;
    END;
    SELECT * INTO STRICT vista FROM compras.revisar_correccion_vinculo_rp(601,702);
    SELECT to_jsonb(rp) INTO rp0 FROM autorizaciones.reclamos_prestacionales rp WHERE id=701;
    SELECT jsonb_agg(to_jsonb(x) ORDER BY x.id) INTO prestaciones0 FROM autorizaciones.reclamos_prestacionales_prestaciones x
     WHERE id_reclamo_prestacional IN(701,702);
    SELECT to_jsonb(n) INTO aviso0 FROM compras.requerimiento_autorizacion_notificacion n WHERE id_requerimiento=601;
    version0:=compras.revision_solicitud_autorizacion(601);
    id1:=compras.corregir_vinculo_rp(601,702,vista.revision,'Corregir el RP asociado','abm');
    id2:=compras.corregir_vinculo_rp(601,702,vista.revision,'Corregir el RP asociado','abm');
    IF id1<=0 OR id2<>id1 OR (SELECT count(*) FROM compras.requerimiento_correccion_vinculo_rp WHERE id_requerimiento=601)<>1 THEN
        RAISE EXCEPTION 'La correccion o su reintento no conservaron una sola operacion'; END IF;
    IF (SELECT id_reclamo_prestacional FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento=601)<>702
       OR (SELECT estado FROM compras.requerimiento WHERE id_requerimiento=601)<>6
       OR compras.revision_solicitud_autorizacion(601)<=version0
       OR (SELECT to_jsonb(n) FROM compras.requerimiento_autorizacion_notificacion n WHERE id_requerimiento=601) IS DISTINCT FROM aviso0 THEN
        RAISE EXCEPTION 'La solicitud pendiente o el aviso cambiaron incorrectamente'; END IF;
    SELECT * INTO STRICT vista FROM compras.revisar_correccion_vinculo_rp(601,0);
    id1:=compras.corregir_vinculo_rp(601,0,vista.revision,'Desvincular un RP asociado por error','abm');
    IF EXISTS(SELECT 1 FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento=601)
       OR (SELECT estado FROM compras.requerimiento WHERE id_requerimiento=601)<>2 THEN
        RAISE EXCEPTION 'La desvinculacion no devolvio el requerimiento a cotizar'; END IF;
    IF NOT EXISTS(SELECT 1 FROM compras.requerimiento_correccion_vinculo_rp
                   WHERE id_correccion=id1 AND vinculo_anterior IS NOT NULL AND aviso_anterior IS NOT NULL) THEN
        RAISE EXCEPTION 'Se perdio el antecedente del vinculo o de la solicitud'; END IF;
    SELECT * INTO STRICT vista FROM compras.revisar_correccion_vinculo_rp(601,702);
    IF vista.impedimento IS NOT NULL THEN RAISE EXCEPTION 'No se puede restaurar el vinculo: %',vista.impedimento; END IF;
    PERFORM compras.corregir_vinculo_rp(601,702,vista.revision,'Restaurar el RP correcto','abm');
    IF (SELECT id_reclamo_prestacional FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento=601)<>702
       OR (SELECT estado FROM compras.requerimiento WHERE id_requerimiento=601)<>4 THEN
        RAISE EXCEPTION 'No se recupero el vinculo auditado'; END IF;
    IF (SELECT to_jsonb(rp) FROM autorizaciones.reclamos_prestacionales rp WHERE id=701) IS DISTINCT FROM rp0
       OR (SELECT jsonb_agg(to_jsonb(x) ORDER BY x.id) FROM autorizaciones.reclamos_prestacionales_prestaciones x
            WHERE id_reclamo_prestacional IN(701,702)) IS DISTINCT FROM prestaciones0 THEN
        RAISE EXCEPTION 'La correccion modifico un RP o sus prestaciones'; END IF;
END;
$casos$;
SELECT 'CORRECCION_VINCULO_RP_OK' AS resultado;

UPDATE compras.requerimiento SET estado=2 WHERE id_requerimiento=601;
DO $estado$
DECLARE v record;
BEGIN
    SELECT * INTO STRICT v FROM compras.revisar_correccion_vinculo_rp(601,702);
    IF v.impedimento IS NOT NULL THEN RAISE EXCEPTION 'No permite regularizar el estado con el mismo RP: %',v.impedimento; END IF;
    PERFORM compras.corregir_vinculo_rp(601,702,v.revision,'Regularizar estado que no coincide con RP vigente','abm');
    IF (SELECT estado FROM compras.requerimiento WHERE id_requerimiento=601)<>4
       OR (SELECT id_reclamo_prestacional FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento=601)<>702 THEN
        RAISE EXCEPTION 'La regularizacion no conservo el RP'; END IF;
END;
$estado$;
SELECT 'ESTADO_CON_RP_REGULARIZADO_OK' AS resultado;

-- La consulta del vinculo ya activo no abre otra rectificacion.
DO $consulta$
DECLARE
    vista record;
    etapa integer;
    cantidad_inicial integer;
    retiros_iniciales integer;
    version_inicial bigint;
    requerimiento_previo jsonb;
    vinculo_previo jsonb;
    aviso_previo jsonb;
BEGIN
    SELECT count(*) INTO cantidad_inicial FROM compras.requerimiento_correccion_vinculo_rp WHERE id_requerimiento=601;
    SELECT count(*) INTO retiros_iniciales FROM compras.fixture_retiro_vinculo WHERE req=601;
    version_inicial:=compras.revision_solicitud_autorizacion(601);
    INSERT INTO compras.requerimiento_autorizacion_notificacion(id_requerimiento,estado_envio,fecha_resultado)
        VALUES(601,'ENVIADO',now());
    INSERT INTO compras.imputacion_prueba VALUES(702);
    FOREACH etapa IN ARRAY ARRAY[4,5,6,7] LOOP
        UPDATE compras.requerimiento SET estado=etapa WHERE id_requerimiento=601;
        SELECT to_jsonb(r) INTO requerimiento_previo FROM compras.requerimiento r WHERE id_requerimiento=601;
        SELECT to_jsonb(v) INTO vinculo_previo FROM compras.requerimiento_reclamo_prestacional v WHERE id_requerimiento=601;
        SELECT to_jsonb(n) INTO aviso_previo FROM compras.requerimiento_autorizacion_notificacion n WHERE id_requerimiento=601;
        SELECT * INTO STRICT vista FROM compras.revisar_correccion_vinculo_rp(601,702);
        IF vista.rp_actual IS DISTINCT FROM 702 OR vista.rp_nuevo IS DISTINCT FROM 702 OR
           vista.impedimento IS DISTINCT FROM 'El RP 702 ya figura vinculado a este requerimiento. No hay cambios para guardar.'
           OR vista.revision IS NOT NULL OR vista.consecuencia IS NOT NULL THEN
            RAISE EXCEPTION 'La consulta del mismo RP en estado % no fue informativa: %',etapa,vista;
        END IF;
        BEGIN
            PERFORM compras.corregir_vinculo_rp(601,702,repeat('1',32)::varchar,'Intento directo','abm');
            RAISE EXCEPTION 'La escritura directa admitio una nueva correccion' USING ERRCODE='P0999';
        EXCEPTION WHEN raise_exception THEN
            IF SQLERRM IS DISTINCT FROM 'Los datos cambiaron. Vuelva a revisar el vinculo.' THEN RAISE; END IF;
        END;
        IF (SELECT to_jsonb(r) FROM compras.requerimiento r WHERE id_requerimiento=601) IS DISTINCT FROM requerimiento_previo
           OR (SELECT to_jsonb(v) FROM compras.requerimiento_reclamo_prestacional v WHERE id_requerimiento=601) IS DISTINCT FROM vinculo_previo
           OR (SELECT to_jsonb(n) FROM compras.requerimiento_autorizacion_notificacion n WHERE id_requerimiento=601) IS DISTINCT FROM aviso_previo
           OR (SELECT count(*) FROM compras.requerimiento_correccion_vinculo_rp WHERE id_requerimiento=601)<>cantidad_inicial
           OR (SELECT count(*) FROM compras.fixture_retiro_vinculo WHERE req=601)<>retiros_iniciales
           OR compras.revision_solicitud_autorizacion(601) IS DISTINCT FROM version_inicial THEN
            RAISE EXCEPTION 'La consulta o su intento de escritura altero el expediente en estado %',etapa;
        END IF;
    END LOOP;
    UPDATE compras.requerimiento_reclamo_prestacional SET token_reserva='reserva' WHERE id_requerimiento=601;
    SELECT * INTO STRICT vista FROM compras.revisar_correccion_vinculo_rp(601,702);
    IF vista.impedimento IS NULL OR vista.impedimento NOT LIKE 'Revise el estado del vinculo%' THEN
        RAISE EXCEPTION 'Se informo como vigente un vinculo con reserva pendiente';
    END IF;
    UPDATE compras.requerimiento_reclamo_prestacional SET token_reserva=NULL WHERE id_requerimiento=601;
    UPDATE autorizaciones.reclamos_prestacionales SET baja_fecha=now() WHERE id=702;
    SELECT * INTO STRICT vista FROM compras.revisar_correccion_vinculo_rp(601,702);
    IF vista.impedimento IS NULL OR vista.impedimento NOT LIKE 'Revise el estado del vinculo%' THEN
        RAISE EXCEPTION 'Se informo como vigente un RP dado de baja';
    END IF;
END;
$consulta$;
SELECT 'MISMO_RP_CONSULTA_SIN_EFECTOS_OK' AS resultado;
