-- Readjudicar sin perder el RP ni su autorizacion. PostgreSQL 9.6.
-- La transaccion que llama registra el antes/despues y sustituye la OC cuando corresponde.
BEGIN;

CREATE OR REPLACE FUNCTION compras.bloquear_impacto_cambio_adjudicado(p_req integer)
RETURNS boolean LANGUAGE plpgsql AS $bloqueo$
DECLARE
    rp integer;
    prestaciones integer[];
    fuente regclass;
BEGIN
    PERFORM compras.bloquear_requerimiento_reclamo_prestacional(p_req);
    SELECT v.id_reclamo_prestacional INTO rp FROM compras.requerimiento_reclamo_prestacional v
     WHERE v.id_requerimiento=p_req;
    IF rp IS NOT NULL THEN
        PERFORM 1 FROM autorizaciones.reclamos_prestacionales WHERE id=rp FOR UPDATE;
    END IF;
    PERFORM 1 FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento=p_req FOR UPDATE;
    PERFORM 1 FROM compras.requerimiento WHERE id_requerimiento=p_req FOR UPDATE;
    IF NOT FOUND THEN RETURN false; END IF;
    IF rp IS NOT NULL THEN
        -- Las cuatro fuentes contables referencian cabecera y/o prestacion con FK.
        -- FOR UPDATE contrasta con el KEY SHARE de un alta concurrente. Tomar ademas
        -- las referencias existentes (incluidas bajas) impide reactivarlas durante el cambio.
        PERFORM 1 FROM autorizaciones.reclamos_prestacionales_prestaciones
         WHERE id_reclamo_prestacional=rp ORDER BY id FOR UPDATE;
        SELECT array_agg(id) INTO prestaciones FROM autorizaciones.reclamos_prestacionales_prestaciones
         WHERE id_reclamo_prestacional=rp;
        FOREACH fuente IN ARRAY ARRAY['public.liquidacion_reclamo_prestacional'::regclass,
                'public.reintegro_reclamo_prestacional'::regclass, 'public.reintegro_farmacia_reclamo_prestacional'::regclass,
                'public.reintegro_odo_protesis_reclamo_prestacional'::regclass] LOOP
            EXECUTE format('SELECT 1 FROM %s WHERE id_reclamo_prestacional=$1
                         OR id_reclamos_prestacional_prestaciones=ANY($2) ORDER BY ctid FOR UPDATE', fuente)
                USING rp, prestaciones;
        END LOOP;
    END IF;
    PERFORM 1 FROM compras.orden_compra WHERE id_requerimiento=p_req AND baja_fecha IS NULL
     ORDER BY id_orden_compra FOR UPDATE;
    PERFORM 1 FROM compras.requerimiento_autorizacion_notificacion WHERE id_requerimiento=p_req FOR UPDATE;
    PERFORM 1 FROM compras.requerimiento_detalle WHERE id_requerimiento=p_req ORDER BY id_detalle FOR UPDATE;
    PERFORM compras.bloquear_documentos_autorizacion(p_req);
    PERFORM 1 FROM compras.requerimiento_comparativa WHERE id_requerimiento=p_req ORDER BY id_comparativa FOR UPDATE;
    PERFORM 1 FROM compras.requerimiento_comparativa_detalle f JOIN compras.requerimiento_comparativa c USING(id_comparativa)
     WHERE c.id_requerimiento=p_req ORDER BY f.id_detalle FOR UPDATE OF f;
    PERFORM 1 FROM public.prestador p WHERE p.id_prestador IN (
        SELECT doc.id_prestador FROM compras.requerimiento_presupuesto doc WHERE doc.id_requerimiento=p_req AND doc.baja_fecha IS NULL
        UNION SELECT d.id_prestador FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req AND d.baja_fecha IS NULL)
     ORDER BY p.id_prestador FOR SHARE;
    IF rp IS NOT NULL AND EXISTS (SELECT 1 FROM compras.requerimiento_presupuesto d
          WHERE d.id_requerimiento=p_req AND d.tipo_documento=3 AND d.baja_fecha IS NULL
            AND to_jsonb(d)->>'empresa_adjudicada'='true') THEN
        -- Los padrones son independientes. Sin UNIQUE fiscal, un bloqueo de fila no evita
        -- una segunda ficha con el mismo CUIT/sucursal. Solo el caso historico necesita este cierre.
        BEGIN
            LOCK TABLE public.prestador IN SHARE MODE NOWAIT;
            IF to_regclass('informacion_afip.empresa') IS NOT NULL THEN
                LOCK TABLE informacion_afip.empresa IN SHARE MODE NOWAIT;
            END IF;
        EXCEPTION WHEN lock_not_available THEN
            RAISE EXCEPTION 'Se estan actualizando los padrones de empresas o prestadores. Vuelva a intentar la confirmacion.';
        END;
    END IF;
    RETURN true;
END;
$bloqueo$;

-- Solo los datos de adjudicacion y comprobante que corresponden a esta rectificacion.
CREATE OR REPLACE FUNCTION compras.valores_prestaciones_cambio_adjudicado(p_req integer)
RETURNS jsonb LANGUAGE plpgsql STABLE AS $valores$
DECLARE
    valores jsonb;
BEGIN
    SELECT jsonb_agg(to_jsonb(f) ORDER BY f.id) INTO valores
      FROM (SELECT x.id,x.id_reclamo_prestacional,x.id_prestacion,x.id_medicamento,x.cantidad,x.importe,
                   x.cargo_ospim,x.cargo_ps,x.cargo_imesa,x.reconocido_sss,x.comprobante_tipo,x.comprobante_nro,
                   x.comprobante_fecha,x.comprobante_cuit,x.comprobante_cuit_sucursal,x.comprobante_cantidad,
                   x.comprobante_importe,x.comprobante_total,to_jsonb(x)->'estado_aprobacion' AS estado_aprobacion
              FROM compras.requerimiento_reclamo_prestacional v
              JOIN autorizaciones.reclamos_prestacionales_prestaciones x ON x.id_reclamo_prestacional=v.id_reclamo_prestacional
             WHERE v.id_requerimiento=p_req AND x.baja_fecha IS NULL) f;
    RETURN coalesce(valores,'[]'::jsonb);
END;
$valores$;

CREATE OR REPLACE FUNCTION compras.impacto_cambio_adjudicado(p_req integer)
RETURNS TABLE(id_requerimiento integer, estado integer, estado_descripcion varchar, id_reclamo_prestacional integer,
              estado_vinculo varchar, rp_vigente boolean, id_orden_compra integer, imputacion_rp boolean,
              estado_aviso varchar, area_pendiente varchar, consecuencia varchar, huella_impacto text, valores_prestaciones jsonb)
LANGUAGE plpgsql AS $impacto$
DECLARE
    r record;
    diagnostico_oc text;
    detalle_fiscal integer;
BEGIN
    SELECT r0.id_requerimiento, r0.estado, e.descripcion AS etapa, r0.baja_fecha AS baja_requerimiento,
           v.id_reclamo_prestacional AS rp, v.estado AS vinculo, v.baja_fecha AS baja_vinculo,
           rp0.id AS rp_encontrado, rp0.baja_fecha AS baja_rp, oc.id_orden_compra AS oc,
           oc.fecha_email_proveedor AS envio_oc, oc.email_proveedor_estado AS aviso_oc,
           n.estado_envio AS aviso, n.fecha_resultado AS fecha_aviso, to_jsonb(oc) AS version_oc,
           to_jsonb(r0) AS version_req, to_jsonb(v) AS version_vinculo, to_jsonb(rp0) AS version_rp
      INTO r FROM compras.requerimiento r0
      LEFT JOIN compras.listar_estados_requerimiento() e ON e.id=r0.estado
      LEFT JOIN compras.requerimiento_reclamo_prestacional v ON v.id_requerimiento=r0.id_requerimiento
      LEFT JOIN autorizaciones.reclamos_prestacionales rp0 ON rp0.id=v.id_reclamo_prestacional
      LEFT JOIN compras.orden_compra oc ON oc.id_requerimiento=r0.id_requerimiento AND oc.baja_fecha IS NULL
      LEFT JOIN compras.requerimiento_autorizacion_notificacion n ON n.id_requerimiento=r0.id_requerimiento
     WHERE r0.id_requerimiento=p_req;
    IF NOT FOUND THEN RETURN; END IF;
    id_requerimiento:=r.id_requerimiento; estado:=r.estado; estado_descripcion:=r.etapa;
    id_reclamo_prestacional:=r.rp; estado_vinculo:=r.vinculo; id_orden_compra:=r.oc; estado_aviso:=r.aviso;
    rp_vigente:=coalesce(r.vinculo='VINCULADO' AND r.baja_vinculo IS NULL AND r.rp_encontrado IS NOT NULL AND r.baja_rp IS NULL,false);
    imputacion_rp:=r.rp IS NOT NULL AND compras.tiene_imputacion_financiera_rp(r.rp);
    IF r.oc IS NOT NULL THEN diagnostico_oc:=compras.impedimento_sustitucion_orden(p_req,r.oc); END IF;
    valores_prestaciones:=compras.valores_prestaciones_cambio_adjudicado(p_req);
    SELECT min(x.id) INTO detalle_fiscal FROM autorizaciones.reclamos_prestacionales_prestaciones x
     WHERE x.id_reclamo_prestacional=r.rp AND x.baja_fecha IS NULL
       AND upper(btrim(x.comprobante_tipo::text)) IN ('FCP','RCB')
       AND nullif(ltrim(btrim(x.comprobante_nro::text),'0'),'') IS NOT NULL
       AND nullif(btrim(x.comprobante_cuit::text),'') IS NOT NULL AND x.comprobante_fecha IS NOT NULL;
    IF r.baja_requerimiento IS NOT NULL OR r.etapa IN ('ANULADO','BAJA') THEN
        area_pendiente:='Compras';
        consecuencia:='Compras debe revisar la baja del requerimiento '||p_req||' antes de aplicar la rectificacion.';
    ELSIF imputacion_rp THEN
        area_pendiente:='Liquidaciones/Reintegros';
        consecuencia:='El RP '||r.rp||' tiene una imputacion. El area titular debe resolverla antes de aplicar el cambio.';
    ELSIF diagnostico_oc IS NOT NULL THEN
        area_pendiente:=CASE WHEN diagnostico_oc ILIKE 'Liquidaciones%' THEN 'Liquidaciones/Reintegros'
                             WHEN diagnostico_oc ILIKE 'Reintegros%' THEN 'Reintegros'
                             WHEN diagnostico_oc ILIKE '%Suministro%' THEN 'Gestion de Suministro/Compras' ELSE 'Compras' END;
        consecuencia:=diagnostico_oc;
    ELSIF detalle_fiscal IS NOT NULL THEN
        area_pendiente:='Liquidaciones/Reintegros';
        consecuencia:='El RP '||r.rp||' tiene un comprobante fiscal identificado en la prestacion '||detalle_fiscal||'. Revisar el comprobante del prestador anterior.';
    ELSIF r.vinculo IS NOT NULL AND NOT rp_vigente THEN
        area_pendiente:='Autorizaciones';
        consecuencia:='Autorizaciones debe revisar el vinculo del RP del requerimiento '||p_req||'.';
    ELSIF r.oc IS NOT NULL THEN
        consecuencia:='Se sustituira la OC '||r.oc||' y se conservara el RP y la autorizacion vigentes.';
    ELSIF rp_vigente THEN
        consecuencia:='Se conservara el RP '||r.rp||' y la autorizacion vigente. Cambiaran prestador e importes.';
    ELSE
        consecuencia:='Se actualizara la adjudicacion del requerimiento.';
    END IF;
    IF r.aviso IS NOT NULL THEN consecuencia:=consecuencia||' Aviso de autorizacion anterior: '||r.aviso||'.'; END IF;
    IF r.envio_oc IS NOT NULL THEN consecuencia:=consecuencia||' La OC anterior registra envio al proveedor el '||
        to_char(r.envio_oc,'DD/MM/YYYY HH24:MI')||'. Coordine la rectificacion.';
    ELSIF nullif(btrim(r.aviso_oc),'') IS NOT NULL AND r.aviso_oc IN ('PROCESANDO','ENVIANDO','INCIERTO') THEN
        consecuencia:=consecuencia||' Compruebe el aviso anterior al proveedor ('||r.aviso_oc||').';
    END IF;
    huella_impacto:=md5(jsonb_build_array(r.version_req,r.version_vinculo,r.version_rp,valores_prestaciones,r.version_oc,
            r.aviso,r.fecha_aviso,imputacion_rp,diagnostico_oc,area_pendiente)::text);
    RETURN NEXT;
END;
$impacto$;

-- Identidad usada al emitir la prestacion. Sin identidad inequivoca se rectifica en Autorizaciones.
CREATE OR REPLACE FUNCTION compras.prestaciones_rp_por_renglon(p_req integer,p_rp integer)
RETURNS TABLE(id_detalle integer,id_rp_prestacion integer) LANGUAGE sql STABLE AS $pares$
    SELECT d.id_detalle,x.id FROM compras.requerimiento_detalle d
      JOIN autorizaciones.reclamos_prestacionales_prestaciones x ON x.id_reclamo_prestacional=p_rp AND x.baja_fecha IS NULL
       AND ((d.tipo_item='NOMENCLADOR' AND d.id_prestacion>0 AND x.id_prestacion=d.id_prestacion AND coalesce(x.id_medicamento,0)=0)
         OR (d.tipo_item='MEDICAMENTO' AND d.id_medicamento>0 AND x.id_medicamento=d.id_medicamento AND coalesce(x.id_prestacion,0)=0)
         OR (d.tipo_item='OBSERVACION' AND coalesce(x.id_prestacion,0)=0 AND coalesce(x.id_medicamento,0)=0
             AND to_jsonb(x)->>'codigo_prestacion'='ART-'||d.id_detalle))
     WHERE d.id_requerimiento=p_req AND (d.baja_fecha IS NULL OR d.baja_por_adjudicacion IS TRUE);
$pares$;

-- Validacion de cargos del cierre de Autorizaciones: SSS participa si no es recuperable.
-- La precarga normal tiene IMESA cero; un reparto manual se conserva solo si los importes
-- de la prestacion permiten reconstruirlo. No se toman proporciones de otra prestacion.
CREATE OR REPLACE FUNCTION compras.reparto_prestacion_cambio_adjudicado(p_req integer,p_id integer,p_total numeric)
RETURNS TABLE(ospim numeric,ps numeric,imesa numeric,sss numeric,impedimento text)
LANGUAGE plpgsql STABLE AS $reparto$
DECLARE
    f record;
    anterior numeric;
    distribuido numeric;
    incluye_sss boolean;
BEGIN
    SELECT x.cantidad::numeric AS cant,x.importe::numeric AS unitario,x.cargo_ospim::numeric AS ospim,
           x.cargo_ps::numeric AS ps,x.cargo_imesa::numeric AS imesa,coalesce(x.reconocido_sss::numeric,0) AS sss,
           coalesce(to_jsonb(x)->>'recuperablesur',to_jsonb(x)->>'recuperable_sur') AS recuperable,
           r.cargo_ospim AS porcentaje,r.surge INTO STRICT f
      FROM compras.requerimiento r JOIN compras.requerimiento_reclamo_prestacional v USING(id_requerimiento)
      JOIN autorizaciones.reclamos_prestacionales_prestaciones x ON x.id_reclamo_prestacional=v.id_reclamo_prestacional
     WHERE r.id_requerimiento=p_req AND x.id=p_id AND x.baja_fecha IS NULL;
    IF coalesce(f.imesa,0)=0 THEN
        ospim:=round(p_total*f.porcentaje/100,2); ps:=p_total-ospim; imesa:=f.imesa;
        sss:=CASE WHEN f.surge THEN p_total ELSE 0 END;
        RETURN NEXT; RETURN;
    END IF;
    anterior:=round(f.cant*f.unitario,2);
    distribuido:=f.ospim+f.ps+f.imesa;
    IF f.recuperable IN ('1','true','t') OR f.sss=0 THEN incluye_sss:=false;
    ELSIF f.recuperable IN ('0','false','f') THEN incluye_sss:=true;
    ELSIF abs(anterior-distribuido)<=0.01 AND abs(anterior-distribuido-f.sss)>0.01 THEN incluye_sss:=false;
    ELSIF abs(anterior-distribuido-f.sss)<=0.01 AND abs(anterior-distribuido)>0.01 THEN incluye_sss:=true;
    END IF;
    IF incluye_sss THEN distribuido:=distribuido+f.sss; END IF;
    IF incluye_sss IS NULL OR anterior IS NULL OR anterior<=0 OR distribuido IS NULL OR distribuido<=0
       OR abs(anterior-distribuido)>0.01 OR f.ospim<0 OR f.ps<0 OR f.imesa<0 OR f.sss<0 THEN
        impedimento:=format('Autorizaciones debe conciliar los cargos de la prestacion %s (importe %s, OSPIM %s, PS %s, IMESA %s, SSS %s).',
                            p_id,anterior,f.ospim,f.ps,f.imesa,f.sss);
        RETURN NEXT; RETURN;
    END IF;
    ospim:=round(p_total*f.ospim/distribuido,2);
    sss:=round(p_total*f.sss/(CASE WHEN incluye_sss THEN distribuido ELSE anterior END),2);
    IF incluye_sss THEN sss:=least(sss,p_total-ospim); END IF;
    imesa:=least(round(p_total*f.imesa/distribuido,2),p_total-ospim-(CASE WHEN incluye_sss THEN sss ELSE 0 END));
    ps:=p_total-ospim-imesa-(CASE WHEN incluye_sss THEN sss ELSE 0 END);
    RETURN NEXT;
END;
$reparto$;

CREATE OR REPLACE FUNCTION compras.impedimento_prestaciones_cambio(p_req integer,p_rp integer,p_ids integer[],p_cantidades integer[])
RETURNS text LANGUAGE sql STABLE AS $clinica$
    WITH propuestos AS (SELECT id,cantidad FROM unnest(p_ids,p_cantidades) p(id,cantidad) WHERE cantidad>0),
    pares AS (SELECT m.* FROM compras.prestaciones_rp_por_renglon(p_req,p_rp) m JOIN propuestos p ON p.id=m.id_detalle),
    no_cubierto AS (SELECT p.id FROM propuestos p LEFT JOIN pares m ON m.id_detalle=p.id
                    GROUP BY p.id HAVING count(m.id_rp_prestacion)<>1 ORDER BY p.id LIMIT 1),
    sin_oferta AS (SELECT x.id FROM autorizaciones.reclamos_prestacionales_prestaciones x LEFT JOIN pares m ON m.id_rp_prestacion=x.id
                   WHERE x.id_reclamo_prestacional=p_rp AND x.baja_fecha IS NULL GROUP BY x.id
                   HAVING count(m.id_detalle)<>1 ORDER BY x.id LIMIT 1)
    SELECT CASE WHEN coalesce(p_rp,0)<=0 THEN NULL
        WHEN EXISTS (SELECT 1 FROM no_cubierto) THEN 'Autorizaciones debe revisar el renglon '||(SELECT id FROM no_cubierto)||
             ': no corresponde a una unica prestacion activa del RP '||p_rp||'.'
        WHEN EXISTS (SELECT 1 FROM sin_oferta) THEN 'Autorizaciones debe revisar la prestacion '||(SELECT id FROM sin_oferta)||
             ' del RP '||p_rp||': no tiene un unico renglon adjudicado en la nueva oferta.'
        ELSE (SELECT cargos.impedimento FROM autorizaciones.reclamos_prestacionales_prestaciones x
                    CROSS JOIN LATERAL compras.reparto_prestacion_cambio_adjudicado(p_req,x.id,round(x.cantidad::numeric*x.importe::numeric,2)) cargos
               WHERE x.id_reclamo_prestacional=p_rp AND x.baja_fecha IS NULL AND coalesce(x.cargo_imesa,0)<>0
                 AND cargos.impedimento IS NOT NULL ORDER BY x.id LIMIT 1) END;
$clinica$;

CREATE OR REPLACE FUNCTION compras.aplicar_cambio_adjudicado_rp(
    p_req integer,p_rp integer,p_anterior integer,p_nuevo integer,p_presupuesto integer,
    p_ids integer[],p_cantidades integer[],p_unitarios numeric[],p_usuario varchar)
RETURNS integer LANGUAGE plpgsql AS $aplicar$
DECLARE
    impacto record;
    impedimento text;
    empresa record;
    comparativa integer;
    sucursal varchar;
    total numeric;
    cantidad_activas integer;
    modificadas integer;
BEGIN
    IF coalesce(p_anterior,0)<=0 OR coalesce(p_nuevo,0)<=0
       OR nullif(btrim(p_usuario),'') IS NULL OR length(btrim(p_usuario))>100
       OR coalesce(cardinality(p_ids),0)=0 OR cardinality(p_ids) IS DISTINCT FROM cardinality(p_cantidades)
       OR cardinality(p_ids) IS DISTINCT FROM cardinality(p_unitarios) THEN
        RAISE EXCEPTION 'Faltan los datos de la adjudicacion o las filas completas de la oferta.';
    END IF;
    IF NOT compras.bloquear_impacto_cambio_adjudicado(p_req) THEN RAISE EXCEPTION 'El requerimiento ya no existe.'; END IF;
    SELECT * INTO STRICT impacto FROM compras.impacto_cambio_adjudicado(p_req);
    IF NOT EXISTS (SELECT 1 FROM compras.requerimiento WHERE id_requerimiento=p_req AND baja_fecha IS NULL)
       OR coalesce(impacto.id_reclamo_prestacional,0) IS DISTINCT FROM p_rp
       OR (p_rp>0 AND NOT impacto.rp_vigente)
       OR (p_rp=0 AND (impacto.estado_vinculo IS NOT NULL OR
                coalesce(impacto.estado_descripcion,'') NOT IN ('COTIZADO','AUTORIZADO'))) THEN
        RAISE EXCEPTION 'El requerimiento o su RP cambiaron. Vuelva a consultar el expediente.';
    END IF;
    IF impacto.area_pendiente IS NOT NULL THEN RAISE EXCEPTION '%',impacto.consecuencia; END IF;
    IF impacto.id_orden_compra IS NOT NULL THEN
        RAISE EXCEPTION 'La OC % debe sustituirse en esta misma transaccion.',impacto.id_orden_compra;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.requerimiento_detalle WHERE id_requerimiento=p_req AND baja_fecha IS NULL)
       OR EXISTS (SELECT 1 FROM compras.requerimiento_detalle WHERE id_requerimiento=p_req AND baja_fecha IS NULL
                  AND id_prestador IS DISTINCT FROM p_anterior) THEN
        RAISE EXCEPTION 'La adjudicacion anterior no coincide con todos los renglones vigentes.';
    END IF;
    SELECT pr.cuit,pr.sucursal,pr.id_prestador INTO STRICT empresa
      FROM compras.requerimiento_presupuesto doc JOIN public.prestador pr ON pr.id_prestador=doc.id_prestador
     WHERE doc.id_requerimiento=p_req AND doc.id_requerimiento_presupuesto=p_presupuesto AND doc.id_prestador=p_nuevo
       AND doc.tipo_documento=1 AND doc.dl_file_entry_id>0 AND doc.baja_fecha IS NULL AND pr.baja_fecha IS NULL
       FOR SHARE OF pr;
    SELECT c.id_comparativa INTO STRICT comparativa FROM compras.requerimiento_comparativa c
     WHERE c.id_requerimiento=p_req AND c.id_prestador=p_nuevo FOR UPDATE;
    PERFORM 1 FROM compras.requerimiento_comparativa_detalle f WHERE f.id_comparativa=comparativa ORDER BY f.id_detalle FOR UPDATE;
    IF EXISTS (SELECT 1 FROM unnest(p_ids,p_cantidades,p_unitarios) n(id,cant,unit)
                WHERE n.id IS NULL OR n.cant<=0 OR n.unit<0 OR n.unit='NaN'::numeric
                   OR (n.cant IS NULL)<>(n.unit IS NULL))
       OR (SELECT count(DISTINCT i) FROM unnest(p_ids) i)<>cardinality(p_ids)
       OR EXISTS ((SELECT d.id_detalle FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req
                     AND d.baja_fecha IS NULL AND d.cantidad>0) EXCEPT SELECT unnest(p_ids))
       OR EXISTS ((SELECT unnest(p_ids)) EXCEPT SELECT d.id_detalle FROM compras.requerimiento_detalle d
                   WHERE d.id_requerimiento=p_req AND (d.baja_fecha IS NULL OR d.baja_por_adjudicacion IS TRUE)) THEN
        RAISE EXCEPTION 'La propuesta no identifica el conjunto vigente de renglones o contiene un importe invalido.';
    END IF;
    -- El helper arma la proyeccion por ID de prestacion; volver a cotejarla con la misma oferta bajo lock.
    IF EXISTS (
        SELECT n.id FROM unnest(p_ids,p_cantidades,p_unitarios) n(id,cant,unit)
          JOIN compras.requerimiento_detalle d ON d.id_detalle=n.id
          LEFT JOIN compras.requerimiento_comparativa_detalle f ON f.id_comparativa=comparativa AND f.id_prestacion=d.id_prestacion
         GROUP BY n.id,n.cant,n.unit
        HAVING count(f.id_detalle)>1 OR (n.cant IS NOT NULL AND (count(f.id_detalle)<>1
                OR max(f.cantidad) IS DISTINCT FROM n.cant OR max(f.importe_unitario) IS DISTINCT FROM n.unit))
               OR (n.cant IS NULL AND coalesce(max(f.cantidad),0)>0 AND max(f.importe_unitario) IS NOT NULL
                   AND NOT (btrim(coalesce(max(d.codigo_nomenclador::text),''))='9999009' AND max(f.importe_unitario)=0))
               OR (n.cant IS NOT NULL AND btrim(coalesce(max(d.codigo_nomenclador::text),''))='9999009'
                   AND max(f.importe_unitario)=0)
    ) THEN RAISE EXCEPTION 'Los valores propuestos ya no coinciden con las filas de la cotizacion.'; END IF;
    SELECT sum(round(cant*unit,2)),count(cant) INTO total,cantidad_activas
      FROM unnest(p_cantidades,p_unitarios) n(cant,unit);
    IF cantidad_activas=0 THEN RAISE EXCEPTION 'La nueva oferta no contiene renglones adjudicables.'; END IF;
    IF p_rp>0 THEN
        impedimento:=compras.impedimento_prestaciones_cambio(p_req,p_rp,p_ids,p_cantidades);
        IF impedimento IS NOT NULL THEN RAISE EXCEPTION '%',impedimento; END IF;
        sucursal:=nullif(btrim(empresa.sucursal::text),'');
        IF sucursal IS NULL THEN
            SELECT btrim(valor) INTO sucursal FROM public.system_config WHERE id='COMPRAS_RP_SUCURSAL_INICIAL';
        END IF;
        IF nullif(btrim(empresa.cuit::text),'') IS NULL OR sucursal IS NULL OR sucursal !~ '^[0-9]+$' THEN
            RAISE EXCEPTION 'La ficha nueva no permite identificar el CUIT y la sucursal del RP.';
        END IF;
        WITH nuevos AS (
            SELECT m.id_rp_prestacion,n.cant,n.unit,cargos.ospim,cargos.ps,cargos.imesa,cargos.sss,
                   upper(btrim(p.comprobante_tipo::text)) IN ('FCP','RCB') AS es_fiscal
              FROM unnest(p_ids,p_cantidades,p_unitarios) n(id,cant,unit)
              JOIN compras.prestaciones_rp_por_renglon(p_req,p_rp) m ON m.id_detalle=n.id
              JOIN autorizaciones.reclamos_prestacionales_prestaciones p ON p.id=m.id_rp_prestacion
              CROSS JOIN LATERAL compras.reparto_prestacion_cambio_adjudicado(p_req,p.id,round(n.cant*n.unit,2)) cargos
             WHERE n.cant IS NOT NULL AND cargos.impedimento IS NULL
        )
        UPDATE autorizaciones.reclamos_prestacionales_prestaciones x
           SET cantidad=n.cant,importe=n.unit,cargo_ospim=n.ospim,cargo_ps=n.ps,cargo_imesa=n.imesa,reconocido_sss=n.sss,
               comprobante_cuit=CASE WHEN n.es_fiscal THEN x.comprobante_cuit ELSE empresa.cuit END,
               comprobante_cuit_sucursal=CASE WHEN n.es_fiscal THEN x.comprobante_cuit_sucursal ELSE sucursal END,
               comprobante_cantidad=CASE WHEN n.es_fiscal THEN x.comprobante_cantidad ELSE 1 END,
               comprobante_importe=CASE WHEN n.es_fiscal THEN x.comprobante_importe ELSE total END,
               comprobante_total=CASE WHEN n.es_fiscal THEN x.comprobante_total ELSE total END
          FROM nuevos n WHERE x.id=n.id_rp_prestacion AND x.id_reclamo_prestacional=p_rp AND x.baja_fecha IS NULL;
        GET DIAGNOSTICS modificadas=ROW_COUNT;
        IF modificadas<>cantidad_activas THEN RAISE EXCEPTION 'Cambio el conjunto vigente de prestaciones del RP %.',p_rp; END IF;
    END IF;
    UPDATE compras.requerimiento_detalle d
       SET id_prestador=p_nuevo,cantidad_solicitada=coalesce(d.cantidad_solicitada,nullif(d.cantidad,0)),
           cantidad=coalesce(n.cant,0),precio_unitario_estimado=coalesce(n.unit,0),precio_total_estimado=coalesce(round(n.cant*n.unit,2),0),
           baja_por_adjudicacion=CASE WHEN n.cant IS NULL THEN true END,baja_fecha=CASE WHEN n.cant IS NULL THEN localtimestamp END,
           baja_usr=CASE WHEN n.cant IS NULL THEN btrim(p_usuario) END,modi_fecha=localtimestamp,modi_usr=btrim(p_usuario)
      FROM unnest(p_ids,p_cantidades,p_unitarios) n(id,cant,unit)
     WHERE d.id_requerimiento=p_req AND d.id_detalle=n.id AND (n.cant IS NOT NULL OR d.baja_fecha IS NULL);
    GET DIAGNOSTICS modificadas=ROW_COUNT;
    IF modificadas<cantidad_activas THEN RAISE EXCEPTION 'El detalle de Compras cambio al aplicar la adjudicacion.'; END IF;
    -- Omitidos historicos no ofertados permanecen a cero y siguen siendo recuperables para el ganador nuevo.
    UPDATE compras.requerimiento_detalle SET id_prestador=p_nuevo,modi_fecha=localtimestamp,modi_usr=btrim(p_usuario)
     WHERE id_requerimiento=p_req AND id_prestador=p_anterior AND baja_por_adjudicacion IS TRUE AND cantidad=0;
    RETURN modificadas;
END;
$aplicar$;

-- Empresa y prestador usan padrones distintos. La coincidencia fiscal es necesaria y
-- cada prestacion anterior debe acreditar ademas el producto, su cantidad y su importe.
CREATE OR REPLACE FUNCTION compras.conciliar_empresa_con_rp(p_req integer,p_rp integer,p_anterior integer,p_nuevo integer,p_oc integer)
RETURNS TABLE(ficha_anterior integer,ficha_nueva integer,area varchar,motivo text)
LANGUAGE plpgsql STABLE AS $empresa$
DECLARE
    doc record;
    ficha integer;
    coincidencias integer;
    detalle integer;
    ids integer[];
    cantidades integer[];
    total_previo numeric;
BEGIN
    IF coalesce(p_oc,0)>0 THEN
      IF NOT EXISTS (SELECT 1 FROM compras.orden_por_requerimiento(p_req,3) o JOIN compras.orden_compra cab USING(id_orden_compra)
                      WHERE o.id_orden_compra=p_oc AND o.tipo_documento=3 AND cab.id_presupuesto=p_anterior
                        AND o.id_reclamo_prestacional=p_rp) THEN
        area:='Compras'; motivo:=format('Compras debe conciliar la OC %s con el presupuesto de empresa %s y el RP %s.',p_oc,p_anterior,p_rp);
        RETURN NEXT; RETURN;
      END IF;
      IF (SELECT jsonb_agg(jsonb_build_array(d.id_detalle,d.cantidad,d.precio_unitario_estimado) ORDER BY d.id_detalle)
            FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req AND d.baja_fecha IS NULL)
         IS DISTINCT FROM (SELECT jsonb_agg(jsonb_build_array(o.id_requerimiento_detalle,o.cantidad,o.precio_unitario)
                                            ORDER BY o.id_requerimiento_detalle)
                             FROM compras.orden_compra_detalle o WHERE o.id_orden_compra=p_oc) THEN
          area:='Compras'; motivo:=format('Compras debe conciliar el detalle y los importes de la OC %s con el RP %s.',p_oc,p_rp);
          RETURN NEXT; RETURN;
      END IF;
    END IF;
    area:='Autorizaciones';
    FOR doc IN SELECT d.id_requerimiento_presupuesto AS id,btrim(d.empresa_cuit) AS cuit,btrim(d.empresa_sucursal) AS suc
               FROM compras.requerimiento_presupuesto d WHERE d.id_requerimiento=p_req AND d.baja_fecha IS NULL
               AND d.tipo_documento=3 AND ((d.id_requerimiento_presupuesto=p_anterior AND d.empresa_adjudicada)
                   OR (d.id_requerimiento_presupuesto=p_nuevo AND NOT coalesce(d.empresa_adjudicada,false)))
               ORDER BY d.id_requerimiento_presupuesto LOOP
        SELECT min(p.id_prestador),count(*) INTO ficha,coincidencias FROM public.prestador p
        WHERE btrim(p.cuit::text)=doc.cuit AND btrim(p.sucursal::text)=doc.suc AND p.baja_fecha IS NULL;
        IF coincidencias<>1 OR ficha<=0 OR doc.cuit !~ '^[0-9]{11}$' OR nullif(doc.suc,'') IS NULL THEN
            motivo:=format('El RP %s requiere una unica ficha de prestador activa para el CUIT y sucursal del presupuesto %s.',p_rp,doc.id);
            RETURN NEXT; RETURN;
        END IF;
        IF to_regclass('informacion_afip.empresa') IS NULL THEN
            motivo:=format('Falta verificar el padron de empresas del presupuesto %s para el RP %s.',doc.id,p_rp);
            RETURN NEXT; RETURN;
        END IF;
        SELECT count(*) INTO coincidencias FROM informacion_afip.empresa e WHERE e.baja_fecha IS NULL
         AND btrim(e.cuit)=doc.cuit AND btrim(e.sucursal)=doc.suc AND nullif(btrim(e.razon_soc),'') IS NOT NULL;
        IF coincidencias<>1 THEN
            motivo:=format('El presupuesto %s del RP %s requiere una unica empresa activa para el CUIT y sucursal declarados.',doc.id,p_rp);
            RETURN NEXT; RETURN;
        END IF;
        IF doc.id=p_anterior THEN ficha_anterior:=ficha; END IF;
        IF doc.id=p_nuevo THEN ficha_nueva:=ficha; END IF;
    END LOOP;
    IF ficha_anterior IS NULL OR ficha_nueva IS NULL THEN
        motivo:=format('Falta identificar ambas fichas de empresa del RP %s.',p_rp); RETURN NEXT; RETURN;
    END IF;
    SELECT array_agg(d.id_detalle ORDER BY d.id_detalle),array_agg(d.cantidad ORDER BY d.id_detalle),sum(d.precio_total_estimado)
      INTO ids,cantidades,total_previo FROM compras.requerimiento_detalle d WHERE d.id_requerimiento=p_req AND d.baja_fecha IS NULL;
    motivo:=compras.impedimento_prestaciones_cambio(p_req,p_rp,ids,cantidades);
    IF motivo IS NOT NULL THEN RETURN NEXT; RETURN; END IF;
    SELECT min(d.id_detalle) INTO detalle FROM compras.requerimiento_detalle d
      LEFT JOIN compras.prestaciones_rp_por_renglon(p_req,p_rp) m USING(id_detalle)
      LEFT JOIN autorizaciones.reclamos_prestacionales_prestaciones x ON x.id=m.id_rp_prestacion
      JOIN compras.requerimiento_presupuesto a ON a.id_requerimiento_presupuesto=p_anterior
      CROSS JOIN LATERAL compras.reparto_prestacion_cambio_adjudicado(p_req,x.id,x.cantidad::numeric*x.importe::numeric) cargos
     WHERE d.id_requerimiento=p_req AND d.baja_fecha IS NULL AND
       (d.tipo_item NOT IN ('NOMENCLADOR','MEDICAMENTO') OR x.id IS NULL OR coalesce(d.cantidad,0)<=0
        OR (d.id_prestador IS NOT NULL AND d.id_prestador<>ficha_anterior)
        OR d.precio_unitario_estimado IS NULL OR d.precio_unitario_estimado<0
        OR d.precio_total_estimado IS DISTINCT FROM round(d.cantidad*d.precio_unitario_estimado,2)
        OR x.cantidad IS DISTINCT FROM d.cantidad OR x.importe::numeric IS DISTINCT FROM d.precio_unitario_estimado
        OR upper(btrim(x.comprobante_tipo::text)) IS DISTINCT FROM 'OTR'
        OR (x.comprobante_cantidad IS NOT NULL AND x.comprobante_cantidad<>1)
        OR (x.comprobante_importe IS NOT NULL AND x.comprobante_importe::numeric IS DISTINCT FROM total_previo)
        OR (x.comprobante_total IS NOT NULL AND x.comprobante_total::numeric IS DISTINCT FROM total_previo)
        OR btrim(x.comprobante_cuit::text) IS DISTINCT FROM btrim(a.empresa_cuit)
        OR btrim(x.comprobante_cuit_sucursal::text) IS DISTINCT FROM btrim(a.empresa_sucursal)
        OR cargos.impedimento IS NOT NULL OR cargos.ospim IS NULL OR cargos.ps IS NULL
        OR abs(cargos.ospim-coalesce(x.cargo_ospim::numeric,0))>0.01 OR abs(cargos.ps-coalesce(x.cargo_ps::numeric,0))>0.01
        OR abs(cargos.sss-coalesce(x.reconocido_sss::numeric,0))>0.01);
    IF detalle IS NOT NULL OR ids IS NULL THEN
        motivo:=format('Autorizaciones debe conciliar la prestacion, ficha anterior, cantidad, importes y cargos del renglon %s con el RP %s.',detalle,p_rp);
        RETURN NEXT; RETURN;
    END IF;
    area:=NULL;
    RETURN NEXT;
END;
$empresa$;

COMMIT;
