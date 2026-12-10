-- PostgreSQL 9.6. Una sustitucion conserva el expediente, el RP y el numero de la OC saliente.
BEGIN;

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
COMMIT;
