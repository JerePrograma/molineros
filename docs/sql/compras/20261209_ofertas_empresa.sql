-- Una propuesta vigente por CUIT/sucursal. El respaldo aplicado se conserva hasta confirmar.
BEGIN;
SET LOCAL lock_timeout='5s';
DROP INDEX IF EXISTS compras.ux_compras_presupuesto_requerimiento_empresa_activa;
CREATE UNIQUE INDEX ux_compras_presupuesto_requerimiento_empresa_activa
    ON compras.requerimiento_presupuesto(id_requerimiento,empresa_cuit,coalesce(empresa_sucursal,''))
    WHERE baja_fecha IS NULL AND tipo_documento=3 AND empresa_cuit IS NOT NULL AND NOT empresa_adjudicada;

CREATE OR REPLACE FUNCTION compras.huella_cotizaciones_empresa(p_req integer)
RETURNS varchar LANGUAGE sql STABLE AS $huella$
    SELECT md5(jsonb_build_array(to_jsonb(r),
        (SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle) FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req),
        (SELECT jsonb_agg(to_jsonb(p) ORDER BY p.id_requerimiento_presupuesto) FROM compras.requerimiento_presupuesto p
          WHERE p.id_requerimiento=p_req AND p.tipo_documento=3 AND p.baja_fecha IS NULL))::text)::varchar
    FROM compras.requerimiento r WHERE r.id_requerimiento=p_req;
$huella$;

CREATE OR REPLACE FUNCTION compras.preparar_cambio_oferta_empresa(p_req integer,p_nuevo integer,p_usuario varchar)
RETURNS integer LANGUAGE plpgsql AS $preparar$
DECLARE nuevo compras.requerimiento_presupuesto%ROWTYPE; filas integer;
BEGIN
    IF nullif(btrim(p_usuario),'') IS NULL OR length(p_usuario)>100 THEN RAISE EXCEPTION 'Falta el usuario de la rectificacion.'; END IF;
    PERFORM 1 FROM compras.requerimiento WHERE id_requerimiento=p_req AND baja_fecha IS NULL FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'El requerimiento no esta vigente.'; END IF;
    SELECT * INTO STRICT nuevo FROM compras.requerimiento_presupuesto WHERE id_requerimiento=p_req
     AND id_requerimiento_presupuesto=p_nuevo AND tipo_documento=3 AND baja_fecha IS NULL FOR UPDATE;
    UPDATE compras.requerimiento_presupuesto a SET baja_fecha=localtimestamp,baja_usr=btrim(p_usuario),empresa_adjudicada=false
     WHERE a.id_requerimiento=p_req AND a.tipo_documento=3 AND a.baja_fecha IS NULL AND a.empresa_adjudicada
       AND a.id_requerimiento_presupuesto<>p_nuevo AND a.empresa_cuit=nuevo.empresa_cuit
       AND coalesce(a.empresa_sucursal,'')=coalesce(nuevo.empresa_sucursal,'');
    GET DIAGNOSTICS filas=ROW_COUNT;
    RETURN filas;
END;
$preparar$;
COMMIT;
