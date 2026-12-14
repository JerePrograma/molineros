-- Correccion auditada del vinculo. Ninguna operacion da de baja ni modifica el RP original.
BEGIN;
CREATE TABLE IF NOT EXISTS compras.requerimiento_correccion_vinculo_rp (
    id_correccion bigserial PRIMARY KEY,
    id_requerimiento integer NOT NULL REFERENCES compras.requerimiento(id_requerimiento),
    id_rp_anterior integer,
    id_rp_nuevo integer,
    revision varchar(32) NOT NULL,
    motivo varchar(500) NOT NULL CHECK(btrim(motivo)<>''),
    usuario varchar(100) NOT NULL CHECK(btrim(usuario)<>''),
    fecha timestamp NOT NULL DEFAULT clock_timestamp(),
    requerimiento_anterior jsonb NOT NULL,
    vinculo_anterior jsonb,
    rp_anterior jsonb,
    rp_nuevo jsonb,
    aviso_anterior jsonb,
    UNIQUE(id_requerimiento,revision)
);

CREATE OR REPLACE FUNCTION compras.revisar_correccion_vinculo_rp(p_req integer,p_nuevo integer)
RETURNS TABLE(rp_actual integer,rp_nuevo integer,revision varchar,consecuencia varchar,impedimento varchar)
LANGUAGE plpgsql STABLE AS $revision$
DECLARE
    req compras.requerimiento%ROWTYPE;
    vinculo compras.requerimiento_reclamo_prestacional%ROWTYPE;
    origen autorizaciones.reclamos_prestacionales%ROWTYPE;
    destino autorizaciones.reclamos_prestacionales%ROWTYPE;
    renglones integer;
    consulta_mismo_rp boolean;
BEGIN
    SELECT * INTO req FROM compras.requerimiento WHERE id_requerimiento=p_req;
    IF NOT FOUND THEN RAISE EXCEPTION 'No se encontro el requerimiento.'; END IF;
    SELECT * INTO vinculo FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento=p_req;
    rp_actual:=coalesce(vinculo.id_reclamo_prestacional,0); rp_nuevo:=coalesce(p_nuevo,0);
    consulta_mismo_rp:=rp_actual>0 AND rp_actual=rp_nuevo AND req.estado IN (4,5,6,7);
    SELECT * INTO origen FROM autorizaciones.reclamos_prestacionales WHERE id=rp_actual;
    SELECT * INTO destino FROM autorizaciones.reclamos_prestacionales WHERE id=rp_nuevo;
    IF req.baja_fecha IS NOT NULL OR req.estado IS NULL OR req.estado NOT IN (1,2,3,4,5,6,7) THEN
        impedimento:='El requerimiento no esta activo.';
    ELSIF p_nuevo IS NULL OR p_nuevo<0 OR (rp_actual=0 AND rp_nuevo=0) THEN
        impedimento:='Seleccione otro RP o la desvinculacion del RP actual.';
    ELSIF rp_actual=0 AND NOT EXISTS (SELECT 1 FROM compras.requerimiento_correccion_vinculo_rp
                                     WHERE id_requerimiento=p_req AND vinculo_anterior IS NOT NULL) THEN
        impedimento:='El requerimiento no registra un vinculo a corregir.';
    ELSIF vinculo.id_requerimiento IS NOT NULL AND (vinculo.estado IS DISTINCT FROM 'VINCULADO'
             OR vinculo.baja_fecha IS NOT NULL OR origen.id IS NULL OR origen.baja_fecha IS NOT NULL
             OR (consulta_mismo_rp AND (vinculo.baja_usr IS NOT NULL OR vinculo.token_reserva IS NOT NULL
                                       OR vinculo.ultimo_error IS NOT NULL))) THEN
        impedimento:='Revise el estado del vinculo y del RP en Autorizaciones.';
    ELSIF NOT consulta_mismo_rp AND EXISTS (
        SELECT 1 FROM compras.orden_compra o
         WHERE o.baja_fecha IS NULL AND (o.id_requerimiento=p_req OR EXISTS (
             SELECT 1 FROM compras.requerimiento_reclamo_prestacional v
              WHERE v.id_requerimiento=o.id_requerimiento AND v.baja_fecha IS NULL
                AND v.estado='VINCULADO' AND v.id_reclamo_prestacional IN (nullif(rp_actual,0),nullif(rp_nuevo,0)))
             OR EXISTS (SELECT 1 FROM compras.orden_compra_externa e
                         WHERE e.id_orden_compra=o.id_orden_compra
                           AND e.id_reclamo_prestacional IN (nullif(rp_actual,0),nullif(rp_nuevo,0))))) THEN
        impedimento:='La compra o uno de los RP tiene una OC activa. Revise su rectificacion antes de corregir el vinculo.';
    ELSIF NOT consulta_mismo_rp AND ((rp_actual>0 AND compras.tiene_imputacion_financiera_rp(rp_actual))
       OR (rp_nuevo>0 AND compras.tiene_imputacion_financiera_rp(rp_nuevo))) THEN
        impedimento:='Liquidaciones/Reintegros debe resolver los movimientos del RP antes de corregir el vinculo.';
    ELSIF NOT consulta_mismo_rp AND EXISTS (SELECT 1 FROM autorizaciones.reclamos_prestacionales_prestaciones
                   WHERE id_reclamo_prestacional IN (nullif(rp_actual,0),nullif(rp_nuevo,0)) AND baja_fecha IS NULL
                     AND upper(btrim(comprobante_tipo::text)) IN ('FCP','RCB')
                     AND nullif(ltrim(btrim(comprobante_nro::text),'0'),'') IS NOT NULL
                     AND nullif(btrim(comprobante_cuit::text),'') IS NOT NULL AND comprobante_fecha IS NOT NULL) THEN
        impedimento:='Hay un comprobante fiscal identificado. Liquidaciones/Reintegros debe revisar el RP.';
    ELSIF rp_nuevo>0 THEN
        IF destino.id IS NULL OR destino.baja_fecha IS NOT NULL THEN
            impedimento:='El RP de destino no existe o esta dado de baja.';
        ELSIF nullif(btrim(req.afiliado_cuil_titular::text),'') IS NULL OR req.afiliado_int IS NULL
           OR destino.cuil_titular IS DISTINCT FROM req.afiliado_cuil_titular
           OR destino.inte IS DISTINCT FROM req.afiliado_int THEN
            impedimento:='El RP de destino corresponde a otro afiliado o integrante.';
        ELSIF EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional
                      WHERE id_reclamo_prestacional=rp_nuevo AND id_requerimiento<>p_req) THEN
            impedimento:='El RP de destino ya pertenece a otro requerimiento.';
        ELSIF consulta_mismo_rp THEN
            impedimento:='El RP '||rp_actual||' ya figura vinculado a este requerimiento. No hay cambios para guardar.';
        ELSE
            SELECT count(*) INTO renglones FROM compras.requerimiento_detalle
             WHERE id_requerimiento=p_req AND baja_fecha IS NULL AND cantidad>0;
            IF renglones=0 OR renglones<>(SELECT count(*) FROM autorizaciones.reclamos_prestacionales_prestaciones
                                         WHERE id_reclamo_prestacional=rp_nuevo AND baja_fecha IS NULL)
               OR renglones<>(SELECT count(*) FROM compras.prestaciones_rp_por_renglon(p_req,rp_nuevo))
               OR EXISTS (
                    SELECT 1 FROM compras.requerimiento_detalle d
                    LEFT JOIN compras.prestaciones_rp_por_renglon(p_req,rp_nuevo) m ON m.id_detalle=d.id_detalle
                    LEFT JOIN autorizaciones.reclamos_prestacionales_prestaciones x ON x.id=m.id_rp_prestacion
                    LEFT JOIN public.prestador pr ON pr.id_prestador=d.id_prestador
                    WHERE d.id_requerimiento=p_req AND d.baja_fecha IS NULL AND
                        (m.id_rp_prestacion IS NULL OR x.cantidad::numeric IS DISTINCT FROM d.cantidad::numeric
                         OR round(x.importe::numeric,2) IS DISTINCT FROM round(d.precio_unitario_estimado,2)
                         OR nullif(btrim(pr.cuit::text),'') IS NULL
                         OR btrim(x.comprobante_cuit::text) IS DISTINCT FROM btrim(pr.cuit::text))) THEN
                impedimento:='El RP de destino no coincide con las prestaciones, el prestador, las cantidades o los importes de Compras.';
            END IF;
        END IF;
    END IF;
    IF consulta_mismo_rp THEN
        RETURN NEXT;
        RETURN;
    END IF;
    consecuencia:=CASE WHEN rp_nuevo=0 THEN 'Se desvinculara el RP y el requerimiento volvera a ENVIADO A COTIZAR.'
                        WHEN rp_actual=rp_nuevo THEN 'Se conservara el RP y el requerimiento pasara a RECLAMO (RP).'
                        ELSE 'Se asociara el RP seleccionado al requerimiento.' END;
    consecuencia:=consecuencia||' Los RP conservaran su estado y sus prestaciones. Se registrara el motivo y el vinculo anterior.';
    revision:=md5(jsonb_build_array(to_jsonb(req),to_jsonb(vinculo),to_jsonb(origen),to_jsonb(destino),
        (SELECT jsonb_agg(to_jsonb(x) ORDER BY x.id) FROM autorizaciones.reclamos_prestacionales_prestaciones x
          WHERE x.id_reclamo_prestacional IN (nullif(rp_actual,0),nullif(rp_nuevo,0))),
        (SELECT jsonb_agg(to_jsonb(d) ORDER BY d.id_detalle) FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req),
        (SELECT to_jsonb(n) FROM compras.requerimiento_autorizacion_notificacion n WHERE n.id_requerimiento=p_req),
        rp_nuevo,impedimento)::text)::varchar;
    RETURN NEXT;
END;
$revision$;

CREATE OR REPLACE FUNCTION compras.corregir_vinculo_rp(p_req integer,p_nuevo integer,p_revision varchar,p_motivo varchar,p_usuario varchar)
RETURNS bigint LANGUAGE plpgsql AS $corregir$
DECLARE
    vista record;
    correccion bigint;
    anterior jsonb;
    restaurado compras.requerimiento_reclamo_prestacional%ROWTYPE;
BEGIN
    IF nullif(btrim(p_motivo),'') IS NULL OR length(p_motivo)>500 OR nullif(btrim(p_usuario),'') IS NULL
       OR length(p_usuario)>100 OR p_revision !~ '^[0-9a-f]{32}$' THEN
        RAISE EXCEPTION 'Revise el vinculo e indique un motivo de hasta 500 caracteres.';
    END IF;
    IF NOT compras.bloquear_impacto_cambio_adjudicado(p_req) THEN RAISE EXCEPTION 'El requerimiento no existe.'; END IF;
    SELECT id_correccion INTO correccion FROM compras.requerimiento_correccion_vinculo_rp
     WHERE id_requerimiento=p_req AND revision=p_revision AND coalesce(id_rp_nuevo,0)=p_nuevo;
    IF FOUND THEN RETURN correccion; END IF;
    LOCK TABLE public.liquidacion_reclamo_prestacional,public.reintegro_reclamo_prestacional,
               public.reintegro_farmacia_reclamo_prestacional,public.reintegro_odo_protesis_reclamo_prestacional IN SHARE MODE NOWAIT;
    PERFORM 1 FROM autorizaciones.reclamos_prestacionales
     WHERE id=p_nuevo OR id IN (SELECT id_reclamo_prestacional FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento=p_req)
     ORDER BY id FOR UPDATE;
    SELECT * INTO STRICT vista FROM compras.revisar_correccion_vinculo_rp(p_req,p_nuevo);
    IF vista.revision IS DISTINCT FROM p_revision THEN RAISE EXCEPTION 'Los datos cambiaron. Vuelva a revisar el vinculo.'; END IF;
    IF vista.impedimento IS NOT NULL THEN RAISE EXCEPTION '%',vista.impedimento; END IF;
    SELECT to_jsonb(v) INTO anterior FROM compras.requerimiento_reclamo_prestacional v WHERE v.id_requerimiento=p_req;
    INSERT INTO compras.requerimiento_correccion_vinculo_rp
        (id_requerimiento,id_rp_anterior,id_rp_nuevo,revision,motivo,usuario,requerimiento_anterior,vinculo_anterior,rp_anterior,rp_nuevo,aviso_anterior)
    VALUES(p_req,nullif(vista.rp_actual,0),nullif(p_nuevo,0),p_revision,btrim(p_motivo),btrim(p_usuario),
        (SELECT to_jsonb(r) FROM compras.requerimiento r WHERE r.id_requerimiento=p_req),anterior,
        (SELECT to_jsonb(rp) FROM autorizaciones.reclamos_prestacionales rp WHERE rp.id=vista.rp_actual),
        (SELECT to_jsonb(rp) FROM autorizaciones.reclamos_prestacionales rp WHERE rp.id=p_nuevo),
        (SELECT to_jsonb(n) FROM compras.requerimiento_autorizacion_notificacion n WHERE n.id_requerimiento=p_req))
    RETURNING id_correccion INTO correccion;
    IF p_nuevo=0 THEN
        DELETE FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento=p_req;
        DELETE FROM compras.requerimiento_autorizacion_notificacion WHERE id_requerimiento=p_req;
    ELSIF anterior IS NOT NULL THEN
        UPDATE compras.requerimiento_reclamo_prestacional
           SET id_reclamo_prestacional=p_nuevo,estado='VINCULADO',token_reserva=NULL,ultimo_error=NULL,
               modi_usr=btrim(p_usuario),modi_fecha=localtimestamp,baja_fecha=NULL,baja_usr=NULL
         WHERE id_requerimiento=p_req;
    ELSE
        SELECT vinculo_anterior INTO anterior FROM compras.requerimiento_correccion_vinculo_rp
         WHERE id_requerimiento=p_req AND vinculo_anterior IS NOT NULL ORDER BY id_correccion DESC LIMIT 1;
        SELECT * INTO restaurado FROM jsonb_populate_record(NULL::compras.requerimiento_reclamo_prestacional,
            anterior||jsonb_build_object('id_requerimiento',p_req,'id_reclamo_prestacional',p_nuevo,'estado','VINCULADO',
                'token_reserva',NULL,'ultimo_error',NULL,'baja_fecha',NULL,'baja_usr',NULL,'modi_usr',btrim(p_usuario),'modi_fecha',localtimestamp));
        INSERT INTO compras.requerimiento_reclamo_prestacional SELECT restaurado.*;
    END IF;
    UPDATE compras.requerimiento SET estado=CASE WHEN p_nuevo=0 THEN 2 WHEN estado IN(1,2,3) THEN 4 ELSE estado END,
           modi_fecha=localtimestamp,modi_usr=btrim(p_usuario) WHERE id_requerimiento=p_req;
    PERFORM compras.retirar_preparacion_por_cambio_adjudicado(p_req,vista.rp_actual,p_usuario,p_motivo);
    PERFORM compras.actualizar_solicitud_autorizacion(p_req,'VINCULO_RP',correccion,p_usuario);
    RETURN correccion;
END;
$corregir$;
CREATE OR REPLACE FUNCTION compras.historial_correccion_vinculo_rp(p_req integer)
RETURNS SETOF compras.requerimiento_correccion_vinculo_rp LANGUAGE sql STABLE AS $historial$
    SELECT h.* FROM compras.requerimiento_correccion_vinculo_rp h WHERE h.id_requerimiento=p_req ORDER BY h.id_correccion DESC;
$historial$;
COMMIT;
