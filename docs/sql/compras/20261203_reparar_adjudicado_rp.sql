-- Recuperar el prestador ausente sin modificar los valores ni el RP original.
-- PostgreSQL 9.6. Instalar antes de habilitar la pantalla de recuperacion.
BEGIN;

-- Refleja aplicarReferenciaTecnica: NOMENCLADOR y el MEDICAMENTO historico mantienen
-- su propia clave. Una OBSERVACION o un codigo generico diferente requiere conciliacion.
CREATE OR REPLACE FUNCTION compras.presupuesto_coincidente_rp(p_req integer, p_rp integer, p_sucursal_inicial varchar)
RETURNS integer LANGUAGE sql STABLE AS $criterio$
WITH detalle AS (
    SELECT CASE WHEN d.tipo_item = 'NOMENCLADOR' THEN nullif(d.id_prestacion, 0) END AS nom,
           CASE WHEN d.tipo_item = 'MEDICAMENTO' THEN nullif(d.id_medicamento, 0) END AS med,
           d.id_prestador, d.cantidad, d.precio_unitario_estimado AS unitario,
           d.precio_total_estimado AS total
      FROM compras.requerimiento_detalle d
     WHERE d.id_requerimiento = p_req AND d.baja_fecha IS NULL
), prestaciones AS (
    SELECT nullif(x.id_prestacion, 0) AS nom, nullif(x.id_medicamento, 0) AS med,
           x.cantidad::numeric AS cantidad, x.importe::numeric AS unitario,
           btrim(x.comprobante_cuit::text) AS cuit, btrim(x.comprobante_cuit_sucursal::text) AS sucursal
      FROM autorizaciones.reclamos_prestacionales_prestaciones x
     WHERE x.id_reclamo_prestacional = p_rp AND x.baja_fecha IS NULL
), candidatos AS (
    SELECT doc.id_requerimiento_presupuesto
      FROM compras.requerimiento r
      JOIN compras.requerimiento_reclamo_prestacional v ON v.id_requerimiento = r.id_requerimiento
      JOIN autorizaciones.reclamos_prestacionales rp ON rp.id = v.id_reclamo_prestacional
      JOIN compras.requerimiento_presupuesto doc ON doc.id_requerimiento = r.id_requerimiento
      JOIN public.prestador pr ON pr.id_prestador = doc.id_prestador
     WHERE r.id_requerimiento = p_req AND r.baja_fecha IS NULL
       AND r.estado = (SELECT e.id FROM compras.listar_estados_requerimiento() e WHERE e.descripcion = 'RECLAMO (RP)')
       AND v.estado = 'VINCULADO' AND v.baja_fecha IS NULL AND rp.id = p_rp AND rp.baja_fecha IS NULL
       AND doc.baja_fecha IS NULL AND doc.tipo_documento = 1 AND doc.dl_file_entry_id > 0
       AND EXISTS (SELECT 1 FROM detalle)
       AND NOT EXISTS (SELECT 1 FROM detalle WHERE id_prestador IS NOT NULL AND id_prestador <> 0
                                                AND id_prestador <> doc.id_prestador)
       AND NOT EXISTS (SELECT 1 FROM detalle WHERE (nom IS NULL AND med IS NULL)
                       OR nom <= 0 OR med <= 0
                       OR cantidad IS NULL OR cantidad <= 0 OR unitario IS NULL OR unitario < 0
                       OR total IS DISTINCT FROM round(cantidad * unitario, 2))
       AND NOT EXISTS (SELECT 1 FROM prestaciones WHERE nullif(cuit, '') IS NULL OR nullif(sucursal, '') IS NULL
                       OR cuit IS DISTINCT FROM btrim(pr.cuit::text)
                       OR (CASE WHEN nullif(btrim(pr.sucursal::text), '') IS NOT NULL
                                THEN sucursal = btrim(pr.sucursal::text)
                                -- La precarga de RP usa esta sucursal al crear el comprobante.
                                -- Sin sucursal de padron solo se acepta un CUIT inequivoco.
                                ELSE p_sucursal_inicial ~ '^[0-9]+$' AND sucursal = p_sucursal_inicial
                                     AND NOT EXISTS (SELECT 1 FROM public.prestador otro
                                         WHERE otro.id_prestador <> pr.id_prestador
                                         AND btrim(otro.cuit::text) = btrim(pr.cuit::text))
                           END) IS NOT TRUE)
       AND NOT EXISTS ((SELECT nom, med, cantidad, unitario FROM detalle)
                        EXCEPT ALL (SELECT nom, med, cantidad, unitario FROM prestaciones))
       AND NOT EXISTS ((SELECT nom, med, cantidad, unitario FROM prestaciones)
                        EXCEPT ALL (SELECT nom, med, cantidad, unitario FROM detalle))
)
SELECT CASE WHEN count(*) = 1 THEN min(id_requerimiento_presupuesto) END FROM candidatos;
$criterio$;

CREATE OR REPLACE FUNCTION compras.presupuesto_reparable_adjudicado_rp(p_req integer, p_rp integer, p_sucursal_inicial varchar)
RETURNS integer LANGUAGE sql STABLE AS $estado$
-- Los tres negativos permiten explicar el bloqueo antes de mostrar la seleccion.
SELECT CASE
    WHEN EXISTS (SELECT 1 FROM compras.requerimiento_autorizacion_notificacion WHERE id_requerimiento = p_req)
      OR EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional_historial h
                 WHERE h.id_requerimiento = p_req AND h.id_reclamo_prestacional = p_rp
                   AND h.adjudicacion_anterior ? 'notificacion_autorizacion')
      OR EXISTS (SELECT 1 FROM compras.orden_compra_reapertura a JOIN compras.orden_compra o
                       ON o.id_orden_compra = a.id_orden_compra
                 WHERE o.id_requerimiento = p_req AND a.id_reclamo_prestacional = p_rp
                   AND a.notificacion_autorizacion IS NOT NULL AND a.notificacion_autorizacion <> 'null'::jsonb) THEN -1
    WHEN EXISTS (SELECT 1 FROM compras.orden_compra WHERE id_requerimiento = p_req AND baja_fecha IS NULL) THEN -2
    WHEN compras.tiene_imputacion_financiera_rp(p_rp) THEN -3
    WHEN EXISTS (SELECT 1 FROM compras.requerimiento_detalle d WHERE d.id_requerimiento = p_req
                 AND d.baja_fecha IS NULL AND coalesce(d.id_prestador, 0) = 0)
        THEN compras.presupuesto_coincidente_rp(p_req, p_rp, p_sucursal_inicial)
END;
$estado$;

CREATE OR REPLACE FUNCTION compras.reparar_adjudicado_rp(
    p_req integer, p_rp integer, p_presupuesto integer, p_usuario varchar, p_sucursal_inicial varchar)
RETURNS integer LANGUAGE plpgsql AS $reparar$
DECLARE
    v_prestador integer;
    filas integer;
BEGIN
    IF p_presupuesto IS NULL OR p_presupuesto <= 0 OR nullif(btrim(p_usuario), '') IS NULL THEN
        RETURN 0;
    END IF;
    PERFORM compras.bloquear_requerimiento_reclamo_prestacional(p_req);
    PERFORM id_requerimiento FROM compras.requerimiento WHERE id_requerimiento = p_req FOR UPDATE;
    PERFORM id FROM autorizaciones.reclamos_prestacionales WHERE id = p_rp FOR UPDATE;
    PERFORM 1 FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento = p_req FOR UPDATE;
    PERFORM 1 FROM compras.requerimiento_detalle WHERE id_requerimiento = p_req ORDER BY id_detalle FOR UPDATE;
    PERFORM compras.bloquear_documentos_autorizacion(p_req);
    SELECT p.id_prestador INTO v_prestador
      FROM compras.requerimiento_presupuesto p JOIN public.prestador pr ON pr.id_prestador = p.id_prestador
     WHERE p.id_requerimiento = p_req AND p.id_requerimiento_presupuesto = p_presupuesto
       AND p.baja_fecha IS NULL AND p.tipo_documento = 1 FOR SHARE OF pr;
    IF v_prestador IS NULL OR compras.presupuesto_reparable_adjudicado_rp(p_req, p_rp, p_sucursal_inicial) IS DISTINCT FROM p_presupuesto THEN
        RETURN 0;
    END IF;
    UPDATE compras.requerimiento_detalle
       SET id_prestador = v_prestador, modi_usr = p_usuario, modi_fecha = now()
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL AND coalesce(id_prestador, 0) = 0;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$reparar$;

-- Una fuente comercial puede incorporarse sin volver a abrir la cotizacion del RP.
CREATE OR REPLACE FUNCTION compras.prestadores_recuperacion_presupuesto_rp(p_req integer, p_rp integer, p_sucursal_inicial varchar)
RETURNS TABLE(id_prestador integer, descripcion varchar) LANGUAGE sql STABLE AS $fuentes$
WITH expediente AS (
    SELECT r.id_requerimiento
      FROM compras.requerimiento r
      JOIN compras.requerimiento_reclamo_prestacional v USING (id_requerimiento)
      JOIN autorizaciones.reclamos_prestacionales rp ON rp.id=v.id_reclamo_prestacional
     WHERE r.id_requerimiento=p_req AND r.baja_fecha IS NULL
       AND r.estado=(SELECT e.id FROM compras.listar_estados_requerimiento() e WHERE e.descripcion='RECLAMO (RP)')
       AND v.baja_fecha IS NULL AND v.estado='VINCULADO' AND rp.id=p_rp AND rp.baja_fecha IS NULL
       AND NOT EXISTS (SELECT 1 FROM compras.orden_compra WHERE id_requerimiento=p_req AND baja_fecha IS NULL)
       AND NOT EXISTS (SELECT 1 FROM compras.requerimiento_autorizacion_notificacion WHERE id_requerimiento=p_req)
       AND NOT EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional_historial h
                        WHERE h.id_requerimiento=p_req AND h.id_reclamo_prestacional=p_rp
                          AND h.adjudicacion_anterior ? 'notificacion_autorizacion')
       AND NOT EXISTS (SELECT 1 FROM compras.orden_compra_reapertura a JOIN compras.orden_compra o
                               ON o.id_orden_compra=a.id_orden_compra
                       WHERE o.id_requerimiento=p_req AND a.id_reclamo_prestacional=p_rp
                         AND a.notificacion_autorizacion IS NOT NULL AND a.notificacion_autorizacion <> 'null'::jsonb)
), comprobantes AS (
    SELECT DISTINCT btrim(x.comprobante_cuit::text) AS cuit, btrim(x.comprobante_cuit_sucursal::text) AS sucursal
      FROM autorizaciones.reclamos_prestacionales_prestaciones x
     WHERE x.id_reclamo_prestacional=p_rp AND x.baja_fecha IS NULL
), del_rp AS (
    SELECT p.id_prestador
      FROM comprobantes c JOIN public.prestador p ON btrim(p.cuit::text)=c.cuit
     WHERE (SELECT count(*) FROM comprobantes)=1 AND nullif(c.cuit,'') IS NOT NULL
       AND nullif(c.sucursal,'') IS NOT NULL
       AND (c.sucursal=nullif(btrim(p.sucursal::text),'') OR
          (nullif(btrim(p.sucursal::text),'') IS NULL AND c.sucursal=p_sucursal_inicial
           AND p_sucursal_inicial ~ '^[0-9]+$' AND NOT EXISTS (SELECT 1 FROM public.prestador otro
                         WHERE otro.id_prestador<>p.id_prestador AND btrim(otro.cuit::text)=c.cuit)))
), candidatos AS (
    SELECT cp.id_prestador FROM compras.requerimiento_cotizacion_prestador cp
     WHERE cp.id_requerimiento=p_req AND cp.estado_envio IN ('ENVIADO','COTIZADO')
    UNION SELECT min(id_prestador) FROM del_rp HAVING count(*)=1
)
SELECT p.id_prestador, p.descripcion::varchar
  FROM candidatos c JOIN public.prestador p USING (id_prestador)
 WHERE EXISTS (SELECT 1 FROM expediente)
   AND NOT EXISTS (SELECT 1 FROM compras.requerimiento_presupuesto d WHERE d.id_requerimiento=p_req
                    AND d.tipo_documento=1 AND d.id_prestador=p.id_prestador AND d.baja_fecha IS NULL)
 ORDER BY p.descripcion,p.id_prestador;
$fuentes$;

COMMIT;
