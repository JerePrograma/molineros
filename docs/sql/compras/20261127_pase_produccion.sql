-- Pasaje 27/11/2026, cambios del 13 al 27/11. Base de negocio del portal Molineros.
-- Compras, Prestadores, Autorizaciones y Farmacia. El reporte XLS de Liquidaciones
-- cambia encabezados y formato de periodo en Java. No requiere DDL especifico.
-- Los controles usan funciones SQL reales que deberian estar instaladas en esta base.
-- Si falta DDL externo, el pase informa la llamada o la columna y aborta la transaccion.
-- Vademecum: se incorporan las cuatro tablas del DDL existente si faltan. Si se crean,
-- verificar en la instancia los permisos del rol real que usa el pool de la aplicacion.
-- Alcance de los controles con conexiones separadas:
-- * Liferay guarda los roles en lportal. Identificar el valor GESTION de COMPRAS_ROLES
--   del portal o su valor predeterminado GESTION_COMPRAS. En Administracion de Liferay
--   verificar el rol regular de esa compania y las personas autorizadas para Suministro.
--   No se realizan asignaciones de permisos o roles. Un COMMIT aqui no acredita el rol.
-- * DDJJ se consulta por el pool PortalEmpleadoresV01. En la conexion de ESE pool se
--   puede preparar, sin ejecutar, esta comprobacion adicional de los resultados JDBC:
--   PREPARE ver_ddjj_20261127 AS SELECT cuit,periodo,razon_social FROM fmail_notificacion_ddjj_pendiente_consul();
--   DEALLOCATE ver_ddjj_20261127;
-- * Interbanking y DDJJ entraron en la sincronizacion con produccion del 13/11.
--   Interbanking se comprueba de forma informativa en la conexion de negocio.
-- CANDIDATO NO VALIDADO EN UNA COPIA DE PRODUCCION. Requiere ensayo y aprobacion del pasaje.
-- PostgreSQL 9.6 | Base Molineros con Compras y las cuatro tablas de OC ya instaladas.
-- Fuente: main 4b1e4a74157b0996388c31e9f96003a4d69df85d mas SQL de trabajo del 25, 26 y 28/11.
-- Abrir ESTE archivo desde disco en una consulta nueva de pgAdmin, sin seleccion.
-- Ejecutar completo una vez en la ventana de mantenimiento, antes del Java correspondiente.
-- En psql: psql -X -v ON_ERROR_STOP=1 -f 20261127_pase_produccion.sql
-- Verificar el destino de la conexion y disponer de respaldo probado antes de ejecutar.
-- Un solo BEGIN/COMMIT. Un error invalida la transaccion completa. Si la sesion
-- queda en transaccion abortada, ejecutar ROLLBACK antes de reutilizarla.
-- Conserva OC/RP y correos historicos. Unifica fecha_mail_proveedor si existe.
-- Si ambos nombres de fecha coexisten, coteja los valores, conserva el envio y retira el nombre viejo (RESTRICT).
-- Cambia la unicidad global por requerimiento a una sola OC vigente; conserva las bajas e historiales.
-- El unico REVOKE explicito afecta al acceso PUBLIC a la conciliacion administrativa del correo de la OC.
-- En cierres COTIZADO previos, marca como baja logica solo renglones adjudicados
-- a cero que conservan la cantidad solicitada y otro renglon positivo del ganador.
-- No ejecutar acciones individuales sobre requerimientos, reenvios o correos.
BEGIN;
SET LOCAL standard_conforming_strings = on;
SET LOCAL check_function_bodies = on;
SET LOCAL lock_timeout = '5s';
DO $inicio$
DECLARE
    funcion_protegida regprocedure;
BEGIN
    IF current_setting('server_version_num')::integer / 100 <> 906 THEN
        RAISE EXCEPTION 'Este pasaje esta preparado para PostgreSQL 9.6. Version conectada: %.', version();
    END IF;
    IF NOT pg_try_advisory_xact_lock(20261127, 1) THEN
        RAISE EXCEPTION 'Ya hay un pasaje de Compras en ejecucion en esta base.';
    END IF;
    -- CREATE OR REPLACE conserva propietario y ACL. No retirar atributos locales de seguridad o configuracion.
    SELECT p.oid::regprocedure INTO funcion_protegida FROM pg_proc p
      JOIN unnest(ARRAY[
        'compras.actualizar_cabecera_requerimiento(integer,integer,varchar,boolean,boolean,varchar,varchar,varchar,integer,integer)',
        'compras.actualizar_descripcion_prestacion_orden(integer,integer,varchar,varchar)',
        'compras.actualizar_detalle_adjudicado(integer,numeric,numeric,integer,varchar,integer,integer)',
        'compras.actualizar_detalle_requerimiento(integer,varchar,integer,integer,integer,varchar,varchar,integer,integer,varchar,integer,varchar,varchar,integer,integer)',
        'compras.actualizar_empresa_documento(varchar,varchar,varchar,integer,integer,integer)',
        'compras.actualizar_estado_prestador_cotizacion(varchar,varchar,integer,integer,varchar)',
        'compras.actualizar_estado_vigente(integer,varchar,integer,integer)',
        'compras.actualizar_importes_detalle(numeric,numeric,integer,varchar,integer,integer)',
        'compras.actualizar_observacion_interna(varchar,varchar,integer,integer)',
        'compras.actualizar_orden_calificacion(text,text,integer,integer)',
        'compras.actualizar_orden_comercial(text,text,text,text,text,text,integer,integer,integer)',
        'compras.actualizar_orden_fecha_entrega(date,text,integer,integer,integer)',
        'compras.actualizar_orden_seguimiento(text,text,text,text,date,text,boolean,text,integer,integer,text,integer,integer)',
        'compras.actualizar_orden_suministro(date,text,text,text,text,text,text,text,text,text,text,text,integer,integer)',
        'compras.actualizar_referencia_en_comparativas(integer,varchar,integer,integer)',
        'compras.actualizar_surge_vigente(boolean,varchar,integer,integer)',
        'compras.actualizar_total_detalle(numeric,varchar,integer,integer)',
        'compras.anular_estado_vigente(integer,varchar,varchar,integer,integer)',
        'compras.auditar_edicion_requerimiento(varchar,integer)',
        'compras.bajar_detalle_activo(varchar,integer,integer)',
        'compras.bajar_documento_requerimiento(varchar,integer,integer)',
        'compras.bajar_documento_y_adjudicacion(varchar,integer,integer)',
        'compras.bloquear_clave_receta(date,varchar,integer)',
        'compras.bloquear_documento_consulta(integer,integer)',
        'compras.bloquear_documentos_autorizacion(integer)',
        'compras.bloquear_estado_prestador_cotizacion(integer,integer)',
        'compras.bloquear_fila_requerimiento(integer)',
        'compras.bloquear_filas_orden(integer)',
        'compras.bloquear_prestaciones_de_comparativas(integer)',
        'compras.bloquear_requerimiento_y_detalles(integer)',
        'compras.bloquear_reserva_correo_autorizacion(integer)',
        'compras.bloquear_sector_para_edicion(integer)',
        'compras.buscar_orden_para_edicion(integer)',
        'compras.buscar_ordenes_emitidas(integer,integer,date,date,integer,integer,integer)',
        'compras.buscar_receta_duplicada(integer,integer,varchar,date,integer)',
        'compras.buscar_vinculo_rp_para_edicion(integer)',
        'compras.ciclo_recreacion_rp(integer)',
        'compras.completar_orden_precio(numeric,integer,integer)',
        'compras.confirmar_estado_desde_orden(integer,text,integer,integer)',
        'compras.consulta_afiliado_vigente(varchar,integer)',
        'compras.consulta_asociaciones_nomenclador(integer)',
        'compras.consulta_cabeceras()',
        'compras.consulta_catalogo_sectores()',
        'compras.consulta_catalogo_tipos_prestacion()',
        'compras.consulta_configuracion(varchar)',
        'compras.consulta_datos_duplicado(varchar,integer,integer)',
        'compras.consulta_detalle_persistido(integer)',
        'compras.consulta_detalle_requerimiento(integer)',
        'compras.consulta_detalles_vigentes()',
        'compras.consulta_documento(integer,integer,integer)',
        'compras.consulta_documentos(integer,integer)',
        'compras.consulta_documentos_resueltos()',
        'compras.consulta_drogas_troqueles(integer[])',
        'compras.consulta_empresas_cotizacion(varchar,varchar,varchar,integer)',
        'compras.consulta_empresas_cotizacion_rapida(varchar,varchar,varchar,integer)',
        'compras.consulta_estado_requerimiento(integer)',
        'compras.consulta_huella_autorizacion(integer)',
        'compras.consulta_items_historicos_afiliado(varchar,integer,integer,integer,integer)',
        'compras.consulta_ordenes_medicas(integer)',
        'compras.consulta_pedido_autorizacion(integer,integer)',
        'compras.consulta_pedido_cotizacion(integer,integer,varchar,varchar)',
        'compras.consulta_prestadores_adjudicados(integer)',
        'compras.consulta_prestadores_adjudicados_lote(integer[],integer)',
        'compras.consulta_presupuestos_prestador(integer,integer)',
        'compras.consulta_requerimiento(integer)',
        'compras.consulta_requerimiento_pdf(integer)',
        'compras.consulta_requerimientos(integer,integer,varchar,integer,varchar,boolean,boolean,varchar,date,date,integer,integer)',
        'compras.consulta_requerimientos_iniciales(integer,integer,bigint)',
        'compras.consulta_requerimientos_paginados(integer,integer,varchar,integer,varchar,boolean,boolean,varchar,date,date,integer,integer,integer,integer,bigint)',
        'compras.consulta_requerimientos_paginados(integer,integer,varchar,integer,varchar,boolean,boolean,varchar,date,date,integer,integer,integer,integer,bigint,integer,boolean)',
        'compras.consulta_sector_vigente(integer)',
        'compras.consulta_sectores_nomenclador()',
        'compras.consulta_situacion_medica_vigente(varchar,integer)',
        'compras.consulta_tipos_prestacion()',
        'compras.corregir_detalle_activo(varchar,integer,integer,integer,numeric,integer,varchar,varchar,varchar,integer,integer)',
        'compras.cotizacion_actualizar_reserva(varchar,integer,varchar,varchar,integer,integer,varchar,integer)',
        'compras.cotizacion_bloquear_notificacion(integer,integer)',
        'compras.cotizacion_contactos_prestador(integer)',
        'compras.cotizacion_estados_notificaciones(integer)',
        'compras.cotizacion_finalizar_notificacion(varchar,timestamp,text,varchar,integer,integer,varchar)',
        'compras.cotizacion_habilitacion_prestadores(integer)',
        'compras.cotizacion_insertar_notificacion(integer,integer,varchar,varchar,varchar)',
        'compras.cotizacion_insertar_pedido(integer,integer,integer,bigint,bigint,bigint,varchar,varchar,varchar,varchar,varchar)',
        'compras.cotizacion_obtener_notificacion(integer,integer)',
        'compras.cotizacion_obtener_pedido(integer,integer,integer)',
        'compras.cotizacion_obtener_rubro(integer)',
        'compras.cotizacion_prestadores_notificados(integer)',
        'compras.cotizacion_prestadores_por_ids(integer,integer[])',
        'compras.cotizacion_rubros_prestadores(integer)',
        'compras.cotizacion_rubros_requerimiento(integer)',
        'compras.dar_baja_orden_compra(integer,integer,integer,varchar)',
        'compras.eliminar_detalle_comparativa(integer)',
        'compras.empresa_reabierta_por_orden(integer)',
        'compras.finalizar_reserva_correo_autorizacion(varchar,varchar,integer,varchar)',
        'compras.guardar_cabecera_comparativa(date,integer,text,integer,text,numeric,numeric,text,integer,integer,integer)',
        'compras.guardar_detalle_comparativa(integer,numeric,text,integer,integer,integer)',
        'compras.insertar_cabecera_requerimiento(integer,integer,varchar,integer,integer,integer,varchar,boolean,boolean,boolean,varchar,varchar,varchar)',
        'compras.insertar_concepto_automatico(integer,varchar,integer,integer,varchar,varchar,integer,integer,varchar)',
        'compras.insertar_detalle_requerimiento(integer,varchar,integer,integer,integer,varchar,varchar,integer,integer,varchar,integer,varchar,varchar)',
        'compras.insertar_documento_requerimiento(integer,integer,date,varchar,integer,varchar,varchar,varchar,bigint,bigint,bigint,varchar,varchar,varchar,varchar,varchar)',
        'compras.insertar_historial_reasignacion(integer,varchar,integer,varchar,integer,varchar)',
        'compras.insertar_orden_cabecera(integer,integer,text,date,text,text,text,text,text,numeric,numeric,date)',
        'compras.insertar_orden_calificacion(text,text,integer)',
        'compras.insertar_orden_detalle(integer,integer,integer,integer,numeric)',
        'compras.insertar_orden_seguimiento(integer,text,text,text,text,date,text,boolean,text,integer,integer,text)',
        'compras.insertar_orden_suministro(integer,date,text,text,text,text,text,text,text,text,text,text,text)',
        'compras.insertar_reserva_correo_autorizacion(integer,varchar,varchar)',
        'compras.listar_comparativas(integer,integer,boolean)',
        'compras.listar_detalles_comparativa(integer,integer)',
        'compras.listar_detalles_comparativa_reparables(integer,integer)',
        'compras.listar_detalles_omitidos_por_adjudicacion(integer,integer)',
        'compras.listar_omitidos_ofertados_comparativa(integer,integer)',
        'compras.marcar_cotizacion_empresa(integer,integer)',
        'compras.orden_bloquear_sector(integer)',
        'compras.orden_cabecera_factura(integer,integer)',
        'compras.orden_conciliar_mail_proveedor(integer,integer,varchar,varchar,varchar,timestamp without time zone,varchar,varchar)',
        'compras.orden_consulta_contable(integer,integer,varchar,integer)',
        'compras.orden_cuit_facturacion(integer,varchar,integer)',
        'compras.orden_descripciones_prestaciones(integer,integer)',
        'compras.orden_detalle_facturas_rp(integer,integer,varchar,integer)',
        'compras.orden_detalles(integer)',
        'compras.orden_estado_mail_proveedor(integer,integer)',
        'compras.orden_facturas_prestaciones(integer,integer,varchar)',
        'compras.orden_fecha_actual()',
        'compras.orden_fecha_entrega(integer)',
        'compras.orden_fechas_documento(integer,integer)',
        'compras.orden_finalizar_mail_proveedor(integer,integer,varchar,varchar)',
        'compras.orden_por_requerimiento(integer,integer)',
        'compras.orden_presupuesto_origen(integer)',
        'compras.orden_proveedor_emitida(integer,integer)',
        'compras.orden_proveedor_presupuesto(integer,integer)',
        'compras.orden_relacion_rp(integer)',
        'compras.orden_requerimiento_estado(integer)',
        'compras.orden_requerimiento_origen(integer)',
        'compras.orden_reservar_mail_proveedor(integer,integer,integer,integer,varchar,varchar)',
        'compras.orden_seguimiento(integer)',
        'compras.orden_suministro(integer)',
        'compras.prestador_para_correccion(integer)',
        'compras.proteger_orden_envio_email()',
        'compras.quitar_adjudicacion_empresas(integer)',
        'compras.reabrir_baja_rp_verificada(integer,integer,varchar,integer,integer,boolean)',
        'compras.reabrir_por_baja_rp(integer,integer,varchar,integer,integer)',
        'compras.reactivar_documento_requerimiento(integer,integer)',
        'compras.reactivar_omitidos_al_reabrir()',
        'compras.reasignar_cabecera_requerimiento(integer,integer,varchar,boolean,boolean,varchar,varchar,varchar,varchar,integer,integer,integer)',
        'compras.recuperar_baja_rp(integer,integer,varchar)',
        'compras.relaciones_rp_para_edicion(integer)',
        'compras.requerimiento_de_detalle_activo(integer)',
        'compras.restaurar_cantidad_solicitada()',
        'compras.rp_actualizar_vinculo(integer,varchar,text,varchar,integer,varchar,varchar)',
        'compras.rp_bloquear_cabecera_reserva(integer)',
        'compras.rp_bloquear_reclamo(integer)',
        'compras.rp_bloquear_reclamo_por_requerimiento(integer)',
        'compras.rp_bloquear_vinculo_por_requerimiento(integer)',
        'compras.rp_bloquear_vinculos_por_reclamo(integer)',
        'compras.rp_confirmar_vinculo(integer,varchar,text,varchar,integer,varchar,varchar)',
        'compras.rp_eliminar_reserva(integer,varchar,varchar)',
        'compras.rp_guardar_baja_vinculo(varchar,timestamp,varchar,varchar,varchar,integer,integer,varchar)',
        'compras.rp_guardar_observacion_estado(text,integer,integer)',
        'compras.rp_insertar_reserva(integer,varchar,varchar,varchar)',
        'compras.rp_requerimientos_por_reclamo(integer)',
        'compras.rp_vinculo_requerimiento(integer)',
        'compras.rp_vinculos_por_reclamo(integer,varchar)',
        'compras.rp_vinculos_requerimientos(varchar,integer[],varchar,varchar)',
        'compras.rubros_prestador_para_correccion(integer)',
        'compras.tiene_asociaciones_afiliado(integer)',
        'compras.tiene_cantidades_adjudicadas(integer)',
        'compras.tiene_imputacion_financiera_rp(integer)',
        'compras.usuario_conexion_compras()',
        'compras.validar_dependencias_reapertura_rp(integer,integer)'
      ]::text[]) s(firma) ON p.oid=to_regprocedure(s.firma)
     WHERE p.prosecdef OR p.proleakproof OR p.proconfig IS NOT NULL
     ORDER BY p.oid LIMIT 1;
    IF funcion_protegida IS NOT NULL THEN
        RAISE EXCEPTION 'La funcion % tiene atributos locales de seguridad o configuracion. Revisar antes de sustituir.', funcion_protegida;
    END IF;
END;
$inicio$;

-- Las dependencias por OID (por ejemplo las vistas y FK) siguen el RENAME;
-- los textos SQL/PLpgSQL y el SQL dinamico pueden usar el nombre anterior.
-- Se admite el renombrado documentado del 06 en Compras. Una referencia que
-- aun se reconozca en el cuerpo requiere revision de su propietario.
DO $precheck_nombres$
DECLARE
    afectada regprocedure;
    patron text := '\mcompras\s*[.]\s*requerimiento_orden_compra(?:_detalle|_seguimiento|_suministro)?\M'
        || '|\m(?:from|join|into|update|table|using|references|truncate)\s+(?:only\s+)?requerimiento_orden_compra(?:_detalle|_seguimiento|_suministro)?\M'
        || '|\mrequerimiento_orden_compra(?:_detalle|_seguimiento|_suministro)?\M\s*%\s*rowtype'
        || '|''requerimiento_orden_compra(?:_detalle|_seguimiento|_suministro)?''\s*::\s*(?:pg_catalog\s*\.\s*)?regclass\M'
        || '|\mto_regclass\s*\(\s*''requerimiento_orden_compra(?:_detalle|_seguimiento|_suministro)?''';
BEGIN
    SELECT p.oid::regprocedure INTO afectada
      FROM pg_catalog.pg_proc p JOIN pg_catalog.pg_namespace n ON n.oid=p.pronamespace
      JOIN pg_catalog.pg_language l ON l.oid=p.prolang
     WHERE n.nspname NOT IN ('compras','pg_catalog','information_schema') AND l.lanname IN ('sql','plpgsql')
       AND replace(p.prosrc, '"', '') ~* patron
     ORDER BY p.oid LIMIT 1;
    IF afectada IS NOT NULL THEN
        RAISE EXCEPTION 'Revisar referencia textual al nombre anterior de una tabla OC en %.', afectada
            USING HINT = 'Comprobar esquema y search_path de la funcion. Conservar su definicion y coordinar el cambio antes de reintentar.';
    END IF;
END;
$precheck_nombres$;

-- Contratos externos usados por los cambios 13-27/11. PREPARE analiza las
-- llamadas con los tipos JDBC del portal y las columnas de salida reales.
-- No se ejecuta ninguna de las sentencias preparadas, incluidas las de escritura.
DO $contratos_portal$
DECLARE
    contrato record;
    errores text[] := ARRAY[]::text[];
    nombre text := 'pase_molineros_20261127_' || pg_backend_pid()::text;
BEGIN
    FOR contrato IN SELECT * FROM (VALUES
        ('Autorizaciones / detalle por ID', $consulta$
SELECT td_cantidad,td_importe_total,td_cantidad_viajes_mes,td_cantidad_kilometros_dia,td_cantidad_kilometros_mes,td_importe_kilometro_unit,td_hs_espera_dia,td_hs_espera_mes,td_importe_hs_espera_unit,td_id_prestacion,td_descripcion,td_codigo FROM autorizaciones.buscar_autorizacion_prestacional_prestaciones_by_id(NULL::integer) AS fila
$consulta$),
        ('Autorizaciones / alta de renglon', $consulta$
SELECT * FROM autorizaciones.inserta_autorizacion_prestacional_prestacion(NULL::integer,NULL::integer,NULL::numeric,NULL::numeric,NULL::numeric,NULL::numeric,NULL::numeric,NULL::numeric,NULL::numeric,NULL::numeric,NULL::numeric,NULL::varchar) AS fila
$consulta$),
        ('Autorizaciones / reemplazo del detalle', $consulta$
SELECT * FROM autorizaciones.delete_autorizacion_prestacional_prestaciones(NULL::integer) AS fila
$consulta$),
        ('Preautorizaciones / medicamento de diabetes', $consulta$
SELECT CASE WHEN autorizaciones.es_medicamento_diabetes(NULL::integer) THEN true ELSE false END
$consulta$),
        ('Preautorizaciones / nomenclador de diabetes', $consulta$
SELECT CASE WHEN autorizaciones.es_nomenclador_diabetes(NULL::integer) THEN true ELSE false END
$consulta$),
        ('Autorizaciones / listado con prestaciones y paginacion', $consulta$
SELECT td_prestaciones,td_id_prestacion,total_registros FROM autorizaciones.buscar_autorizaciones_prestacionales(NULL::date,NULL::date,NULL::varchar,NULL::integer,NULL::varchar,NULL::integer,NULL::varchar,NULL::varchar,NULL::integer,NULL::varchar,NULL::boolean,NULL::integer,NULL::boolean,NULL::boolean,NULL::boolean,NULL::integer) AS fila
$consulta$),
        ('Prestadores / ID para la lectura del email de OC', $consulta$
SELECT prs__id_prestador FROM buscar_prestador_by_id(NULL::integer) AS fila
$consulta$),
        ('Jasper / autorizacionPrestacional_V01', $consulta$
select td_id as td_id_tratamiento,  a_nombre  || ', ' || a_apellido  as afiliado_string,  TO_CHAR(localtimestamp, 'DD/MM/YYYY') as fecha_actual, prestador_string,
cast (a_docu_numero as character varying) as a_id_ospim, s_descripcion, cast(TO_CHAR(td_periodo_desde,'YYYY') as character varying) as anio_actual,
TO_CHAR(td_periodo_desde, 'DD/MM/YYYY') as td_periodo_desde,
TO_CHAR(td_periodo_hasta, 'DD/MM/YYYY') as td_periodo_hasta, '(' || td_periodicidad || ')' as td_periodicidad,td_alta_fecha,
coalesce(p.descripcion,'') as plan_molineros,coalesce(po.descripcion_prevencion,'') as plan_tercerizadora,td_cuit,td_razon_soc,td_observaciones,td_nro_autorizacion,td_dependencia,td_discapacitado, coalesce(td_copago,0) as td_copago,
n.descripcion as n_descripcion, n.codigo as n_codigo,pp.cantidad as td_cantidad,pp.importe_total as td_importe_total,  pp.cantidad_kilometros_mes as td_cantidad_kilometros_mes,
pp.importe_kilometro_unit as td_importe_kilometro_unit,pp.hs_espera_mes as  td_hs_espera_mes, pp.importe_hs_espera_unit as  td_importe_hs_espera_unit
from autorizaciones.buscar_autorizacion_prestacional_by_id(cast (NULL::integer as integer)) ap
left join afiliado af on ap.a_cuil_titular=af.cuil_titular and ap.a_inte=af.inte
left join afi_plan afp on afp.cuil_titular = ap.a_cuil_titular and 0=afp.inte and
afp.id in(select max(id) from afi_plan afp1 where afp.cuil_titular=afp1.cuil_titular and 0=afp1.inte)
left join plan p on afp.id_plan=p.id_plan
left join plan_omint po on afp.id_plan=po.id_plan
inner join autorizaciones.autorizaciones_prestacionales_prestaciones pp on pp.autorizacion_id=ap.td_id
inner join autorizaciones.nomenclador n on pp.id_prestacion= n.id_prestacion
where td_estado not in(6)
$consulta$),
        ('Jasper / autorizacionPrestacionalCopago_V01', $consulta$
select td_id as td_id_tratamiento,  a_nombre  || ', ' || a_apellido  as afiliado_string,  TO_CHAR(localtimestamp, 'DD/MM/YYYY') as fecha_actual, prestador_string,
cast (a_docu_numero as character varying) as a_id_ospim, s_descripcion, cast(TO_CHAR(td_periodo_desde,'YYYY') as character varying) as anio_actual,
TO_CHAR(td_periodo_desde, 'DD/MM/YYYY') as td_periodo_desde,
TO_CHAR(td_periodo_hasta, 'DD/MM/YYYY') as td_periodo_hasta, '(' || td_periodicidad || ')' as td_periodicidad,td_alta_fecha,
coalesce(p.descripcion,'') as plan_molineros,coalesce(po.descripcion_prevencion,'') as plan_tercerizadora,td_cuit,td_razon_soc,td_observaciones,td_nro_autorizacion,td_dependencia,td_discapacitado,
coalesce(td_copago,0) as td_copago,
n.descripcion as n_descripcion, n.codigo as n_codigo,pp.cantidad as td_cantidad,pp.importe_total as td_importe_total,  pp.cantidad_kilometros_mes as td_cantidad_kilometros_mes,
pp.importe_kilometro_unit as td_importe_kilometro_unit,pp.hs_espera_mes as  td_hs_espera_mes, pp.importe_hs_espera_unit as  td_importe_hs_espera_unit
from autorizaciones.buscar_autorizacion_prestacional_by_id(cast (NULL::integer as integer)) ap
left join afiliado af on ap.a_cuil_titular=af.cuil_titular and ap.a_inte=af.inte
left join afi_plan afp on afp.cuil_titular = ap.a_cuil_titular and 0=afp.inte and
          afp.id in(select max(id) from afi_plan afp1 where afp.cuil_titular=afp1.cuil_titular and 0=afp1.inte)
left join plan p on afp.id_plan=p.id_plan
left join plan_omint po on afp.id_plan=po.id_plan
inner join autorizaciones.autorizaciones_prestacionales_prestaciones pp on pp.autorizacion_id=ap.td_id
inner join autorizaciones.nomenclador n on pp.id_prestacion= n.id_prestacion
where td_estado not in(6)
$consulta$)
    ) AS entradas(etiqueta, consulta)
    LOOP
        BEGIN
            EXECUTE format('PREPARE %I AS %s', nombre, contrato.consulta);
            EXECUTE format('DEALLOCATE %I', nombre);
        EXCEPTION WHEN OTHERS THEN
            errores := array_append(errores, contrato.etiqueta || ' [' || SQLSTATE || '] ' || SQLERRM);
        END;
    END LOOP;
    IF array_length(errores, 1) > 0 THEN
        RAISE EXCEPTION 'Faltan contratos SQL de la aplicacion o difieren de los requeridos.'
            USING DETAIL = array_to_string(errores, chr(10)),
                  HINT = 'Revisar el DDL del modulo y los tipos en la base indicada antes de reintentar el archivo.';
    END IF;
END;
$contratos_portal$;

-- Contratos de Farmacia. Las ramas falsas solo describen tipos y columnas:
-- ni el importador ni la limpieza del padron reciben registros durante el control.
DO $contratos_farmacia$
DECLARE
    contrato record;
    campo text;
    expresion text;
    tipo_salida oid;
    categoria "char";
    fallas text[] := ARRAY[]::text[];
BEGIN
    FOR contrato IN SELECT * FROM (VALUES
        ('farmacia.buscar_farmacias_admifarm(NULL::varchar,NULL::varchar,NULL::varchar,NULL::varchar,NULL::varchar,NULL::integer,NULL::integer)',
         ARRAY['codigo','denominacion_comercial','direccion','codigo_postal','localidad','provincia','region','cuit','telefono','total_registros']),
        ('farmacia.listar_ubicaciones_admifarm()', ARRAY['provincia','localidad']),
        ('farmacia.buscar_importaciones_farmacias_admifarm()', ARRAY['id_importacion','fecha_importacion','cantidad_registros']),
        ('farmacia.insertar_farmacias_admifarm_cabecera(NULL::integer)', ARRAY['$integer']),
        ('farmacia.limpiar_farmacias_admifarm()', ARRAY['$sin_lectura']),
        ('farmacia.insertar_farmacia_admifarm(NULL::integer,NULL::integer,NULL::varchar,NULL::varchar,NULL::varchar,NULL::varchar,NULL::varchar,NULL::varchar,NULL::varchar,NULL::varchar)',
         ARRAY['$sin_lectura']),
        ('public.buscar_importaciones_vademecum_admifarm(NULL::varchar)', ARRAY['$refcursor']),
        ('public.buscar_importacion_vademecum_admifarm(NULL::varchar,NULL::timestamp)', ARRAY['$refcursor']),
        ('public.importar_vademecum_admifarm(NULL::varchar,NULL::numeric[],NULL::text[],NULL::text[],NULL::text[],NULL::text[],NULL::text[],NULL::text[])',
         ARRAY['$refcursor'])
    ) AS f(llamada,campos)
    LOOP
        BEGIN
            FOREACH campo IN ARRAY contrato.campos LOOP
                IF left(campo,1)='$' THEN
                    expresion := 'SELECT ' || contrato.llamada;
                ELSE
                    expresion := format('SELECT f.%I FROM %s AS f', campo, contrato.llamada);
                END IF;
                -- El analizador resuelve la sobrecarga y el nombre del campo.
                -- El CASE constante descarta la subconsulta antes de ejecutar.
                EXECUTE 'SELECT pg_typeof(CASE WHEN false THEN (' || expresion || ' LIMIT 0) END)::oid'
                    INTO tipo_salida;
                SELECT t.typcategory INTO categoria FROM pg_catalog.pg_type t WHERE t.oid=tipo_salida;
                IF (campo='$refcursor' AND tipo_salida <> 'refcursor'::regtype)
                    OR (campo='$integer' AND tipo_salida <> 'integer'::regtype)
                    OR (campo IN ('codigo','total_registros','id_importacion','cantidad_registros') AND categoria <> 'N')
                    OR (campo='fecha_importacion' AND tipo_salida NOT IN ('date'::regtype,'timestamp'::regtype,'timestamptz'::regtype))
                THEN
                    RAISE EXCEPTION 'campo % con tipo inesperado %', campo, format_type(tipo_salida,NULL);
                END IF;
            END LOOP;
        EXCEPTION WHEN OTHERS THEN
            fallas := array_append(fallas,contrato.llamada || ' [' || SQLSTATE || '] ' || SQLERRM);
        END;
    END LOOP;
    IF array_length(fallas,1) IS NOT NULL THEN
        RAISE EXCEPTION 'Dependencias SQL de Farmacia incompatibles o ausentes'
            USING DETAIL=array_to_string(fallas,chr(10)),
                  HINT='Verificar el esquema operativo de Farmacia y sus definiciones aprobadas antes del pasaje.';
    END IF;
END
$contratos_farmacia$;

-- La consulta ya formaba parte de la sincronizacion de produccion del 13/11.
-- Su diagnostico es informativo para el recorrido de archivos subidos.
DO $consulta_interbanking$
BEGIN
    BEGIN
        EXECUTE 'PREPARE revision_interbanking_20261127 AS
                 SELECT proceso::date, cantidad::integer FROM interbanking_comprobantes_transferencias_procesados()';
        EXECUTE 'DEALLOCATE revision_interbanking_20261127';
    EXCEPTION WHEN OTHERS THEN
        RAISE WARNING 'Revisar Interbanking en el pool de la aplicacion: [%] %', SQLSTATE, SQLERRM;
    END;
END;
$consulta_interbanking$;

-- sql-scripts/tablas/vademecum_admifarm.sql

CREATE TABLE IF NOT EXISTS public.vademecum_admifarm_ampliado (
    registro numeric,
    nombre character varying,
    presentacion character varying,
    accion character varying,
    monodroga character varying,
    laboratorio character varying,
    tipo_venta character varying
);

CREATE TABLE IF NOT EXISTS public.vademecum_admifarm_ampliado_historico (
    alta_fecha timestamp without time zone,
    registro numeric,
    nombre character varying,
    presentacion character varying,
    accion character varying,
    monodroga character varying,
    laboratorio character varying,
    tipo_venta character varying
);

CREATE TABLE IF NOT EXISTS public.vademecum_admifarm_pmo (
    registro numeric,
    nombre character varying,
    monodroga character varying,
    presentacion character varying,
    accion character varying,
    laboratorio character varying
);

CREATE TABLE IF NOT EXISTS public.vademecum_admifarm_pmo_historico (
    alta_fecha timestamp without time zone,
    registro numeric,
    nombre character varying,
    monodroga character varying,
    presentacion character varying,
    accion character varying,
    laboratorio character varying
);

-- Verificar el DDL de las cuatro tablas de Vademecum, aun si existian.
DO $tablas_vademecum$
DECLARE
    tabla text;
    campo text;
    columnas text[];
    rel oid;
    tipo oid;
BEGIN
    FOREACH tabla IN ARRAY ARRAY['vademecum_admifarm_ampliado','vademecum_admifarm_ampliado_historico',
                                  'vademecum_admifarm_pmo','vademecum_admifarm_pmo_historico']
    LOOP
        SELECT c.oid INTO rel FROM pg_catalog.pg_class c JOIN pg_catalog.pg_namespace n ON n.oid=c.relnamespace
          WHERE n.nspname='public' AND c.relname=tabla AND c.relkind='r';
        IF rel IS NULL THEN RAISE EXCEPTION 'Se requiere la tabla public.%', tabla; END IF;
        columnas := ARRAY['registro','nombre','presentacion','accion','monodroga','laboratorio'];
        IF tabla LIKE '%ampliado%' THEN columnas := array_append(columnas,'tipo_venta'); END IF;
        IF tabla LIKE '%historico' THEN columnas := array_append(columnas,'alta_fecha'); END IF;
        FOREACH campo IN ARRAY columnas LOOP
            SELECT a.atttypid INTO tipo FROM pg_catalog.pg_attribute a
              WHERE a.attrelid=rel AND a.attname=campo AND a.attnum>0 AND NOT a.attisdropped;
            IF tipo IS NULL
               OR (campo='registro' AND tipo <> 'numeric'::regtype)
               OR (campo='alta_fecha' AND tipo <> 'timestamp'::regtype)
               OR (campo NOT IN ('registro','alta_fecha') AND tipo NOT IN ('varchar'::regtype,'text'::regtype))
            THEN
                RAISE EXCEPTION 'Columna de Vademecum incompatible o ausente: public.%.% (%)', tabla, campo,
                    coalesce(format_type(tipo,NULL),'ausente');
            END IF;
        END LOOP;
    END LOOP;
END
$tablas_vademecum$;

-- 20261120_06_orden_compra_entidad.sql

SET LOCAL lock_timeout = '5s';
SET LOCAL standard_conforming_strings = on;

DO $entidad_oc$
DECLARE
    funcion record;
    cuerpo text;
    -- Solo nombres de relacion completos y calificados. Mantener las vistas y otros sufijos.
    patron text := '\mcompras\s*[.]\s*requerimiento_(orden_compra(?:_detalle|_suministro|_seguimiento)?)\M';
BEGIN
    IF to_regclass('compras.requerimiento_orden_compra') IS NOT NULL THEN
        ALTER TABLE compras.requerimiento_orden_compra RENAME TO orden_compra;
        ALTER TABLE compras.requerimiento_orden_compra_detalle RENAME TO orden_compra_detalle;
        ALTER TABLE compras.requerimiento_orden_compra_suministro RENAME TO orden_compra_suministro;
        ALTER TABLE compras.requerimiento_orden_compra_seguimiento RENAME TO orden_compra_seguimiento;
    END IF;

    -- Tambien en un reintento se exigen las cuatro tablas y el retiro del prefijo anterior.
    IF (SELECT count(*) FROM pg_catalog.pg_tables WHERE schemaname = 'compras'
         AND tablename IN ('orden_compra', 'orden_compra_detalle',
                           'orden_compra_suministro', 'orden_compra_seguimiento')) <> 4
       OR EXISTS (SELECT 1 FROM pg_catalog.pg_tables WHERE schemaname = 'compras'
                   AND tablename IN ('requerimiento_orden_compra', 'requerimiento_orden_compra_detalle',
                                     'requerimiento_orden_compra_suministro', 'requerimiento_orden_compra_seguimiento')) THEN
        RAISE EXCEPTION 'La familia de tablas de Orden de Compra difiere del esquema esperado.';
    END IF;

    ALTER TABLE compras.orden_compra
        ADD COLUMN IF NOT EXISTS baja_fecha timestamp without time zone,
        ADD COLUMN IF NOT EXISTS baja_usr varchar(100);
    IF (SELECT count(*) FROM pg_catalog.pg_attribute
         WHERE attrelid = 'compras.orden_compra'::regclass AND attnum > 0 AND NOT attisdropped
           AND NOT attnotnull AND NOT atthasdef
           AND ((attname = 'baja_fecha' AND format_type(atttypid, atttypmod) = 'timestamp without time zone')
             OR (attname = 'baja_usr' AND format_type(atttypid, atttypmod) = 'character varying(100)'))) <> 2 THEN
        RAISE EXCEPTION 'Las columnas de baja de compras.orden_compra difieren del contrato esperado.';
    END IF;

    -- Las vistas y las FK referencian OID. Los cuerpos SQL/PLpgSQL se almacenan como texto.
    -- Reinstalar solo los cuerpos afectados tal como existen en esta base, con sus atributos.
    FOR funcion IN
        SELECT p.oid, p.prosrc
          FROM pg_catalog.pg_proc p
          JOIN pg_catalog.pg_namespace n ON n.oid = p.pronamespace
          JOIN pg_catalog.pg_language l ON l.oid = p.prolang
         WHERE n.nspname = 'compras' AND l.lanname IN ('sql', 'plpgsql')
           AND p.prosrc ~ patron
         ORDER BY p.oid
    LOOP
        cuerpo := regexp_replace(funcion.prosrc, patron, 'compras.\1', 'g');
        EXECUTE replace(pg_get_functiondef(funcion.oid), funcion.prosrc, cuerpo);
    END LOOP;
END;
$entidad_oc$;

-- Las dependencias por OID (por ejemplo las vistas y FK) siguen el RENAME;
-- los textos SQL/PLpgSQL y el SQL dinamico pueden usar el nombre anterior.
-- Se admite el renombrado documentado del 06 en Compras. Una referencia que
-- aun se reconozca en el cuerpo requiere revision de su propietario.
DO $precheck_nombres$
DECLARE
    afectada regprocedure;
    patron text := '\mcompras\s*[.]\s*requerimiento_orden_compra(?:_detalle|_seguimiento|_suministro)?\M'
        || '|\m(?:from|join|into|update|table|using|references|truncate)\s+(?:only\s+)?requerimiento_orden_compra(?:_detalle|_seguimiento|_suministro)?\M'
        || '|\mrequerimiento_orden_compra(?:_detalle|_seguimiento|_suministro)?\M\s*%\s*rowtype'
        || '|''requerimiento_orden_compra(?:_detalle|_seguimiento|_suministro)?''\s*::\s*(?:pg_catalog\s*\.\s*)?regclass\M'
        || '|\mto_regclass\s*\(\s*''requerimiento_orden_compra(?:_detalle|_seguimiento|_suministro)?''';
BEGIN
    SELECT p.oid::regprocedure INTO afectada
      FROM pg_catalog.pg_proc p JOIN pg_catalog.pg_namespace n ON n.oid=p.pronamespace
      JOIN pg_catalog.pg_language l ON l.oid=p.prolang
     WHERE n.nspname = 'compras' AND l.lanname IN ('sql','plpgsql')
       AND replace(p.prosrc, '"', '') ~* patron
     ORDER BY p.oid LIMIT 1;
    IF afectada IS NOT NULL THEN
        RAISE EXCEPTION 'Revisar referencia textual al nombre anterior de una tabla OC en %.', afectada
            USING HINT = 'Comprobar esquema y search_path de la funcion. Conservar su definicion y coordinar el cambio antes de reintentar.';
    END IF;
END;
$precheck_nombres$;

-- 20261119_reapertura_rp.sql

SET LOCAL lock_timeout = '5s';

-- Comprobar las dependencias del circuito instalado sin invocar la baja,
-- tomar reservas ni ejecutar conciliaciones de requerimientos anteriores.
DO $base$
BEGIN
    PERFORM 'autorizaciones.borra_reclamo_prestacional(integer,character varying)'::regprocedure,
            'compras.bloquear_requerimiento_reclamo_prestacional(integer)'::regprocedure,
            'compras.listar_estados_requerimiento()'::regprocedure;
    PERFORM v.id_requerimiento, v.id_reclamo_prestacional, v.estado, v.baja_fecha,
            v.baja_usr, v.token_reserva, v.ultimo_error
       FROM compras.requerimiento_reclamo_prestacional v LIMIT 0;
    PERFORM o.id_requerimiento FROM compras.orden_compra o LIMIT 0;
    PERFORM p.comprobante_tipo, p.comprobante_nro, p.comprobante_fecha
       FROM autorizaciones.reclamos_prestacionales_prestaciones p LIMIT 0;
END;
$base$;

-- DDL de compras_autorizacion_notificacion.sql para una instalacion en una
-- sola transaccion. Las notificaciones existentes conservan toda su auditoria.
CREATE TABLE IF NOT EXISTS compras.requerimiento_autorizacion_notificacion (
    id_requerimiento INTEGER PRIMARY KEY
        REFERENCES compras.requerimiento (id_requerimiento),
    token VARCHAR(36) NOT NULL,
    estado_envio VARCHAR(10) NOT NULL
        CHECK (estado_envio IN ('ENVIANDO', 'ENVIADO', 'INCIERTO')),
    alta_fecha TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    alta_usr VARCHAR(255) NOT NULL,
    fecha_resultado TIMESTAMP WITHOUT TIME ZONE,
    CHECK ((estado_envio = 'ENVIANDO' AND fecha_resultado IS NULL)
        OR (estado_envio IN ('ENVIADO', 'INCIERTO') AND fecha_resultado IS NOT NULL))
);

-- Los registros previos conservan resultado desconocido (NULL).
-- INCIERTO mantiene bloqueada la reserva aunque el resultado conocido sea parcial o rechazo.
ALTER TABLE compras.requerimiento_autorizacion_notificacion
    ADD COLUMN IF NOT EXISTS resultado_smtp VARCHAR(10);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'compras.requerimiento_autorizacion_notificacion'::regclass
          AND conname = 'requerimiento_autorizacion_resultado_smtp_ck'
    ) THEN
        ALTER TABLE compras.requerimiento_autorizacion_notificacion
            ADD CONSTRAINT requerimiento_autorizacion_resultado_smtp_ck
            CHECK (resultado_smtp IS NULL
                OR (estado_envio = 'ENVIADO' AND resultado_smtp = 'ACEPTADO')
                OR (estado_envio = 'INCIERTO'
                    AND resultado_smtp IN ('RECHAZADO', 'PARCIAL', 'INCIERTO')));
    END IF;
END;
$$;

-- IF NOT EXISTS conserva tablas previas. Comprobar las columnas y la clave
-- unica que usa insertarReservaCorreoAutorizacion con ON CONFLICT.
-- EXPLAIN sin ANALYZE solo planifica; el SELECT tampoco produce filas.
EXPLAIN (COSTS OFF)
INSERT INTO compras.requerimiento_autorizacion_notificacion
       (id_requerimiento, token, estado_envio, alta_fecha, alta_usr, fecha_resultado, resultado_smtp)
SELECT id_requerimiento, token, estado_envio, alta_fecha, alta_usr, fecha_resultado, resultado_smtp
  FROM compras.requerimiento_autorizacion_notificacion WHERE false
ON CONFLICT (id_requerimiento) DO NOTHING;

CREATE TABLE IF NOT EXISTS compras.requerimiento_reclamo_prestacional_historial (
    LIKE compras.requerimiento_reclamo_prestacional,
    reapertura_fecha timestamp without time zone NOT NULL,
    reapertura_usr varchar(100) NOT NULL,
    estado_origen integer NOT NULL,
    estado_destino integer NOT NULL,
    transaccion_id bigint NOT NULL,
    adjudicacion_anterior jsonb NOT NULL,
    PRIMARY KEY (id_reclamo_prestacional),
    FOREIGN KEY (id_requerimiento) REFERENCES compras.requerimiento(id_requerimiento),
    FOREIGN KEY (id_reclamo_prestacional) REFERENCES autorizaciones.reclamos_prestacionales(id),
    CHECK (estado = 'BAJA' AND baja_fecha IS NOT NULL AND baja_usr IS NOT NULL
           AND baja_fecha <= reapertura_fecha AND token_reserva IS NULL AND ultimo_error IS NULL)
);
CREATE INDEX IF NOT EXISTS ix_compras_historial_rp_requerimiento
    ON compras.requerimiento_reclamo_prestacional_historial(id_requerimiento);

-- Contrato compartido por Liquidaciones, Reintegros y Autorizaciones.
-- Buscar por ambos IDs tambien detecta una imputacion con cabecera incompleta.
CREATE OR REPLACE FUNCTION compras.tiene_imputacion_financiera_rp(integer)
RETURNS boolean LANGUAGE sql STABLE AS $financiera$
    SELECT EXISTS (
        SELECT 1 FROM (
            SELECT id_reclamo_prestacional, id_reclamos_prestacional_prestaciones
              FROM public.liquidacion_reclamo_prestacional WHERE baja_fecha IS NULL
            UNION ALL
            SELECT id_reclamo_prestacional, id_reclamos_prestacional_prestaciones
              FROM public.reintegro_reclamo_prestacional WHERE baja_fecha IS NULL
            UNION ALL
            SELECT id_reclamo_prestacional, id_reclamos_prestacional_prestaciones
              FROM public.reintegro_farmacia_reclamo_prestacional WHERE baja_fecha IS NULL
            UNION ALL
            SELECT id_reclamo_prestacional, id_reclamos_prestacional_prestaciones
              FROM public.reintegro_odo_protesis_reclamo_prestacional WHERE baja_fecha IS NULL
        ) ref
        WHERE ref.id_reclamo_prestacional = $1
           OR ref.id_reclamos_prestacional_prestaciones IN (
               SELECT p.id FROM autorizaciones.reclamos_prestacionales_prestaciones p
                WHERE p.id_reclamo_prestacional = $1)
    );
$financiera$;

-- Consultas acotadas a los identificadores del ciclo. Una OC comprende
-- tambien sus seguimientos e identificadores de liquidacion y orden de pago.
CREATE OR REPLACE FUNCTION compras.validar_dependencias_reapertura_rp(
    p_req integer, p_rp integer
) RETURNS void LANGUAGE plpgsql AS $dep$
BEGIN
    -- Las asociaciones financieras pueden referenciar la cabecera o un item
    -- del RP. Serializar con sus escritores por ambas claves referenciadas.
    PERFORM id FROM autorizaciones.reclamos_prestacionales_prestaciones
     WHERE id_reclamo_prestacional = p_rp ORDER BY id FOR UPDATE;
    IF EXISTS (SELECT 1 FROM compras.orden_compra WHERE id_requerimiento = p_req) THEN
        RAISE EXCEPTION 'El requerimiento ya tiene una Orden de Compra.' USING ERRCODE = 'P4001';
    END IF;
    IF compras.tiene_imputacion_financiera_rp(p_rp) THEN
        RAISE EXCEPTION 'El RP tiene una imputacion de liquidacion o reintegro.' USING ERRCODE = 'P4004';
    END IF;
    IF EXISTS (SELECT 1 FROM compras.requerimiento_autorizacion_notificacion WHERE id_requerimiento = p_req) THEN
        RAISE EXCEPTION 'Ya existe un envio de autorizacion registrado o pendiente.' USING ERRCODE = 'P4006';
    END IF;
    IF EXISTS (SELECT 1 FROM autorizaciones.reclamos_prestacionales_prestaciones p
                WHERE p.id_reclamo_prestacional = p_rp
                  AND (p.comprobante_tipo IN ('FCP','FCE')
                       -- Autorizaciones exige fecha de emision incluso en OTR/AUT sin numero.
                       OR (p.comprobante_fecha IS NOT NULL
                           AND coalesce(p.comprobante_tipo, '') NOT IN ('OTR','AUT'))
                       OR nullif(ltrim(btrim(p.comprobante_nro::text), '0'), '') IS NOT NULL)) THEN
        RAISE EXCEPTION 'El RP contiene una referencia de comprobante.' USING ERRCODE = 'P4005';
    END IF;
END;
$dep$;

-- Se ejecuta al iniciar/reservar/confirmar un RP. La generacion permite
-- detectar incluso el formulario abierto ANTES de la reserva de otro ciclo.
CREATE OR REPLACE FUNCTION compras.ciclo_recreacion_rp(p_req integer)
RETURNS bigint LANGUAGE plpgsql AS $ciclo$
DECLARE
    anterior record;
    ciclos bigint := 0;
BEGIN
    FOR anterior IN
        SELECT h.id_reclamo_prestacional, h.baja_fecha, h.baja_usr
          FROM compras.requerimiento_reclamo_prestacional_historial h
         WHERE h.id_requerimiento = p_req ORDER BY h.id_reclamo_prestacional
    LOOP
        PERFORM rp.id FROM autorizaciones.reclamos_prestacionales rp
         WHERE rp.id = anterior.id_reclamo_prestacional AND rp.baja_fecha = anterior.baja_fecha
           AND rp.baja_fecha <= LOCALTIMESTAMP AND rp.baja_usr = anterior.baja_usr FOR UPDATE;
        IF NOT FOUND OR EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional r
                       WHERE r.id_reclamo_prestacional = anterior.id_reclamo_prestacional) THEN
            RAISE EXCEPTION 'El historial no concuerda con la baja del RP.' USING ERRCODE = 'P4003';
        END IF;
        PERFORM compras.validar_dependencias_reapertura_rp(p_req, anterior.id_reclamo_prestacional);
        ciclos := ciclos + 1;
    END LOOP;
    RETURN ciclos;
END;
$ciclo$;

CREATE OR REPLACE FUNCTION compras.reabrir_baja_rp_verificada(
    p_req integer, p_rp integer, p_usuario varchar, p_estado_rp integer, p_estado_cotizar integer,
    p_recuperacion boolean
) RETURNS boolean LANGUAGE plpgsql AS $reabrir$
DECLARE
    relacion compras.requerimiento_reclamo_prestacional%ROWTYPE;
    fecha_baja timestamp without time zone;
    usuario_baja varchar;
    estado_actual integer;
    estado_autorizacion boolean;
    aviso compras.requerimiento_autorizacion_notificacion%ROWTYPE;
    detalles jsonb;
    empresas jsonb;
    cantidad integer;
    usuario varchar(100);
BEGIN
    IF p_req IS NULL OR p_req <= 0 OR p_rp IS NULL OR p_rp <= 0
       OR nullif(btrim(p_usuario), '') IS NULL OR length(btrim(p_usuario)) > 100 THEN
        RAISE EXCEPTION 'Falta identificar requerimiento, RP o usuario.' USING ERRCODE = 'P4003';
    END IF;
    usuario := btrim(p_usuario);

    -- El Helper resuelve la configuracion efectiva. El catalogo SQL impide
    -- usar esta operacion excepcional para forzar otras transiciones por ID.
    IF p_estado_rp IS DISTINCT FROM
           (SELECT id FROM compras.listar_estados_requerimiento() WHERE descripcion = 'RECLAMO (RP)')
       OR p_estado_cotizar IS DISTINCT FROM
           (SELECT id FROM compras.listar_estados_requerimiento()
             WHERE descripcion IN ('A COTIZAR','ENVIADO A COTIZAR'))
       OR p_estado_rp IS NULL OR p_estado_cotizar IS NULL OR p_estado_rp = p_estado_cotizar THEN
        RAISE EXCEPTION 'La configuracion de estados no coincide con el catalogo.' USING ERRCODE = 'P4002';
    END IF;

    PERFORM compras.bloquear_requerimiento_reclamo_prestacional(p_req);
    SELECT baja_fecha, baja_usr INTO fecha_baja, usuario_baja
      FROM autorizaciones.reclamos_prestacionales WHERE id = p_rp FOR UPDATE;
    IF NOT FOUND OR fecha_baja IS NULL OR fecha_baja > LOCALTIMESTAMP
       OR nullif(btrim(usuario_baja), '') IS NULL THEN
        RAISE EXCEPTION 'El RP no tiene una baja confirmada.' USING ERRCODE = 'P4003';
    END IF;
    SELECT * INTO relacion FROM compras.requerimiento_reclamo_prestacional
     WHERE id_requerimiento = p_req FOR UPDATE;
    IF NOT FOUND OR relacion.id_reclamo_prestacional IS DISTINCT FROM p_rp
       OR relacion.estado IS DISTINCT FROM 'BAJA' OR relacion.baja_fecha IS DISTINCT FROM fecha_baja
       OR relacion.baja_usr IS DISTINCT FROM usuario_baja OR relacion.token_reserva IS NOT NULL
       OR relacion.ultimo_error IS NOT NULL OR nullif(btrim(relacion.alta_usr), '') IS NULL THEN
        RAISE EXCEPTION 'La baja del vinculo es incompleta o contradictoria.' USING ERRCODE = 'P4003';
    END IF;
    SELECT estado INTO estado_actual FROM compras.requerimiento
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL FOR UPDATE;
    estado_autorizacion := EXISTS (SELECT 1 FROM compras.listar_estados_requerimiento()
        WHERE id = estado_actual AND descripcion IN ('PARA AUTORIZAR', 'AUTORIZADO'));
    IF estado_actual IS NULL OR (estado_actual <> p_estado_rp AND NOT estado_autorizacion
       AND (p_recuperacion IS DISTINCT FROM true OR estado_actual <> p_estado_cotizar)) THEN
        RAISE EXCEPTION 'El requerimiento no esta activo en un estado que admita la reapertura del RP.' USING ERRCODE = 'P4002';
    END IF;
    -- Igual que la baja de OC: un aviso confirmado pasa al historial del ciclo;
    -- un envio abierto o incierto impide la baja. Todo se revierte ante otra dependencia.
    IF estado_autorizacion THEN
        SELECT * INTO aviso FROM compras.requerimiento_autorizacion_notificacion
         WHERE id_requerimiento = p_req FOR UPDATE;
        IF FOUND THEN
            IF aviso.estado_envio IS DISTINCT FROM 'ENVIADO' OR aviso.fecha_resultado IS NULL
               OR (aviso.resultado_smtp IS NOT NULL AND aviso.resultado_smtp <> 'ACEPTADO') THEN
                RAISE EXCEPTION 'El resultado del correo de autorizacion requiere conciliacion.' USING ERRCODE = 'P4006';
            END IF;
            DELETE FROM compras.requerimiento_autorizacion_notificacion
             WHERE id_requerimiento = p_req AND token = aviso.token;
        END IF;
    END IF;
    PERFORM compras.validar_dependencias_reapertura_rp(p_req, p_rp);
    PERFORM compras.ciclo_recreacion_rp(p_req);

    -- El ganador vigente se materializa en cada detalle. Las cantidades originales,
    -- la comparativa de cada oferente, los presupuestos y sus documentos se conservan.
    PERFORM id_detalle FROM compras.requerimiento_detalle
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL ORDER BY id_detalle FOR UPDATE;
    SELECT jsonb_agg(jsonb_build_object('id_detalle',id_detalle,'id_prestador',id_prestador,
                     'precio_unitario_estimado',precio_unitario_estimado,
                     'precio_total_estimado',precio_total_estimado) ORDER BY id_detalle),
           count(DISTINCT id_prestador)
      INTO detalles,cantidad FROM compras.requerimiento_detalle
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL;
    IF detalles IS NULL OR cantidad > 1 OR (cantidad = 0 AND estado_actual <> p_estado_cotizar)
       OR (cantidad = 1 AND EXISTS (SELECT 1 FROM compras.requerimiento_detalle
                                     WHERE id_requerimiento = p_req AND baja_fecha IS NULL
                                       AND (id_prestador IS NULL OR id_prestador <= 0))) THEN
        RAISE EXCEPTION 'El adjudicado de los detalles es inconsistente.' USING ERRCODE = 'P4003';
    END IF;
    PERFORM id_requerimiento_presupuesto FROM compras.requerimiento_presupuesto
     WHERE id_requerimiento = p_req ORDER BY id_requerimiento_presupuesto FOR UPDATE;
    SELECT coalesce(jsonb_agg(id_requerimiento_presupuesto), '[]'::jsonb) INTO empresas
      FROM compras.requerimiento_presupuesto
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL AND empresa_adjudicada;

    IF jsonb_array_length(empresas) > 1 OR EXISTS (SELECT 1 FROM compras.requerimiento_presupuesto
            WHERE id_requerimiento = p_req AND baja_fecha IS NULL AND empresa_adjudicada
              AND tipo_documento IS DISTINCT FROM 3) THEN
        RAISE EXCEPTION 'La seleccion de empresa no concuerda con sus presupuestos.' USING ERRCODE = 'P4003';
    END IF;
    IF estado_actual = p_estado_cotizar AND
       (empresas <> '[]'::jsonb OR EXISTS (
            SELECT 1 FROM compras.requerimiento_detalle d
             WHERE d.id_requerimiento = p_req AND d.baja_fecha IS NULL
               AND (d.id_prestador IS NOT NULL OR d.precio_unitario_estimado IS NOT NULL
                    OR d.precio_total_estimado IS NOT NULL)
               AND (coalesce(d.modi_fecha, d.alta_fecha) IS NULL
                    OR coalesce(d.modi_fecha, d.alta_fecha) >= fecha_baja))) THEN
        RAISE EXCEPTION 'Hay una adjudicacion cuya anterioridad a la baja no se puede demostrar.' USING ERRCODE = 'P4003';
    END IF;

    INSERT INTO compras.requerimiento_reclamo_prestacional_historial
        SELECT relacion.*, clock_timestamp(), usuario, estado_actual, p_estado_cotizar, txid_current(),
               jsonb_build_object('detalles', detalles, 'presupuestos_empresa', empresas)
               || CASE WHEN aviso.id_requerimiento IS NULL THEN '{}'::jsonb
                       ELSE jsonb_build_object('notificacion_autorizacion', to_jsonb(aviso)) END;
    UPDATE compras.requerimiento SET estado = p_estado_cotizar, modi_fecha = now(), modi_usr = usuario
     WHERE id_requerimiento = p_req AND estado = estado_actual AND baja_fecha IS NULL;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'No se pudo confirmar el retorno a cotizacion.' USING ERRCODE = 'P4002';
    END IF;
    UPDATE compras.requerimiento_detalle
       SET id_prestador = NULL, precio_unitario_estimado = NULL, precio_total_estimado = NULL,
           modi_fecha = now(), modi_usr = usuario
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL
       AND (id_prestador IS NOT NULL OR precio_unitario_estimado IS NOT NULL OR precio_total_estimado IS NOT NULL);
    UPDATE compras.requerimiento_presupuesto SET empresa_adjudicada = false
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL AND empresa_adjudicada;
    DELETE FROM compras.requerimiento_reclamo_prestacional
     WHERE id_requerimiento = p_req AND id_reclamo_prestacional = p_rp AND estado = 'BAJA';
    IF NOT FOUND OR EXISTS (SELECT 1 FROM compras.requerimiento_detalle
                              WHERE id_requerimiento = p_req AND baja_fecha IS NULL
                                AND (id_prestador IS NOT NULL OR precio_unitario_estimado IS NOT NULL
                                     OR precio_total_estimado IS NOT NULL))
       OR EXISTS (SELECT 1 FROM compras.requerimiento_presupuesto
                   WHERE id_requerimiento = p_req AND baja_fecha IS NULL AND empresa_adjudicada)
       OR NOT EXISTS (SELECT 1 FROM compras.requerimiento
                       WHERE id_requerimiento = p_req AND estado = p_estado_cotizar AND baja_fecha IS NULL) THEN
        RAISE EXCEPTION 'No se pudo confirmar el cierre del ciclo anterior.' USING ERRCODE = 'P4003';
    END IF;
    RETURN true;
END;
$reabrir$;

-- Baja por Autorizaciones desde RP, PARA AUTORIZAR o AUTORIZADO.
CREATE OR REPLACE FUNCTION compras.reabrir_por_baja_rp(integer, integer, varchar, integer, integer)
RETURNS boolean LANGUAGE sql AS $normal$
    SELECT compras.reabrir_baja_rp_verificada($1, $2, $3, $4, $5, false);
$normal$;

-- Recuperacion individual solicitada por un operador. Para el caso cuyo
-- estado ya fue devuelto a cotizacion se preserva el trabajo posterior.
CREATE OR REPLACE FUNCTION compras.recuperar_baja_rp(integer, integer, varchar)
RETURNS boolean LANGUAGE sql AS $recuperar$
    SELECT compras.reabrir_baja_rp_verificada($1, $2, $3,
        (SELECT id FROM compras.listar_estados_requerimiento() WHERE descripcion = 'RECLAMO (RP)'),
        (SELECT id FROM compras.listar_estados_requerimiento()
          WHERE descripcion IN ('A COTIZAR', 'ENVIADO A COTIZAR')), true);
$recuperar$;

-- Algunos ambientes instalan este validador como trigger y otros solo tienen
-- la funcion. La excepcion requiere la fila historica del MISMO acto de baja,
-- y solo admite los cambios de estado y auditoria. No habilita un UPDATE general.
DO $adaptar$
DECLARE
    oid_func oid := to_regprocedure('compras.validar_requerimiento_fila()');
    definicion text;
    marca text := '-- Anulacion acotada: preserva cabecera y comprueba el RP bajo bloqueo.';
    guarda text := $guarda$
    IF TG_OP = 'UPDATE' AND OLD.baja_fecha IS NULL AND NEW.estado IS DISTINCT FROM OLD.estado
       AND EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional_historial h
                    JOIN compras.requerimiento_reclamo_prestacional rr
                      ON rr.id_requerimiento = h.id_requerimiento
                     AND rr.id_reclamo_prestacional = h.id_reclamo_prestacional
                    WHERE h.id_requerimiento = OLD.id_requerimiento AND h.transaccion_id = txid_current()
                      AND h.estado_origen = OLD.estado AND h.estado_destino = NEW.estado
                      AND h.reapertura_usr = NEW.modi_usr AND rr.estado = 'BAJA') THEN
        v_fila_transicion := NEW;
        v_fila_transicion.estado := OLD.estado;
        v_fila_transicion.modi_fecha := OLD.modi_fecha;
        v_fila_transicion.modi_usr := OLD.modi_usr;
        IF v_fila_transicion IS DISTINCT FROM OLD THEN
            RAISE EXCEPTION 'La reapertura debe conservar los datos de cabecera.' USING ERRCODE = 'P4002';
        END IF;
        RETURN NEW;
    END IF;
    $guarda$;
BEGIN
    IF oid_func IS NULL THEN RETURN; END IF;
    definicion := pg_get_functiondef(oid_func);
    IF strpos(definicion, guarda) > 0 THEN RETURN; END IF;
    IF strpos(definicion, 'v_fila_transicion compras.requerimiento%ROWTYPE;') = 0
       OR length(definicion) - length(replace(definicion, marca, '')) <> length(marca) THEN
        RAISE EXCEPTION 'Variante desconocida de validar_requerimiento_fila; revisar antes de instalar.';
    END IF;
    EXECUTE replace(definicion, marca, guarda || marca);
END;
$adaptar$;

-- 20261120_01_busqueda_funciones.sql

CREATE OR REPLACE FUNCTION compras.consulta_cabeceras()
RETURNS TABLE (
    id compras.requerimiento.id_requerimiento%TYPE,
    alta_fecha compras.requerimiento.alta_fecha%TYPE,
    alta_usr compras.requerimiento.alta_usr%TYPE,
    modi_fecha compras.requerimiento.modi_fecha%TYPE,
    modi_usr compras.requerimiento.modi_usr%TYPE,
    baja_fecha compras.requerimiento.baja_fecha%TYPE,
    baja_usr compras.requerimiento.baja_usr%TYPE,
    afiliado_cuil_titular compras.requerimiento.afiliado_cuil_titular%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE,
    afiliado_id_ospim public.afiliado.id_ospim%TYPE,
    afiliado_nombre public.afiliado.nombre%TYPE,
    afiliado_apellido public.afiliado.apellido%TYPE,
    afiliado_nombre_apellido varchar,
    afiliado_documento_tipo public.afiliado.documento_tipo%TYPE,
    afiliado_documento_nro public.afiliado.docu_numero%TYPE,
    afiliado_documento varchar,
    afiliado_direccion varchar,
    afiliado_localidad varchar,
    afiliado_provincia varchar,
    afiliado_celular varchar,
    afiliado_telefono varchar,
    afiliado_email public.afiliado.email%TYPE,
    afiliado_id_seccional public.afiliado.id_seccional%TYPE,
    afiliado_seccional_descripcion public.seccional.descripcion%TYPE,
    id_sector compras.requerimiento.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE,
    requiere_afiliado compras.sector_requerimiento.requiere_afiliado%TYPE,
    cargo_ospim compras.requerimiento.cargo_ospim%TYPE,
    cargo_tercerizadora compras.requerimiento.cargo_tercerizadora%TYPE,
    id_tercerizadora compras.requerimiento.id_tercerizadora%TYPE,
    recupero compras.requerimiento.recupero%TYPE,
    surge compras.requerimiento.surge%TYPE,
    legales compras.requerimiento.legales%TYPE,
    observaciones compras.requerimiento.observaciones%TYPE,
    observacion_interna compras.requerimiento.observacion_interna%TYPE,
    motivo_baja compras.requerimiento.motivo_baja%TYPE,
    id_estado compras.requerimiento.estado%TYPE,
    estado_descripcion varchar
)
LANGUAGE sql STABLE AS $func$
SELECT r.id_requerimiento AS id, r.alta_fecha, r.alta_usr, r.modi_fecha, r.modi_usr, r.baja_fecha, r.baja_usr,
       r.afiliado_cuil_titular, r.afiliado_int, a.id_ospim AS afiliado_id_ospim,
       a.nombre AS afiliado_nombre, a.apellido AS afiliado_apellido,
       CASE WHEN a.cuil_titular IS NULL AND r.afiliado_cuil_titular IS NOT NULL THEN '[AFILIADO NO RESUELTO]'
            ELSE NULLIF(concat_ws(', ', NULLIF(btrim(a.apellido), ''), NULLIF(btrim(a.nombre), '')), '')
       END::varchar AS afiliado_nombre_apellido,
       a.documento_tipo AS afiliado_documento_tipo, a.docu_numero AS afiliado_documento_nro,
       NULLIF(concat_ws(' ', NULLIF(btrim(a.documento_tipo), ''), NULLIF(btrim(a.docu_numero), '')), '')::varchar
           AS afiliado_documento,
       NULLIF(concat_ws(' ', NULLIF(btrim(dom.calle), ''), dom.numero::varchar,
                        'Piso ' || NULLIF(btrim(dom.piso), ''), 'Dto ' || NULLIF(btrim(dom.depto), '')), '')::varchar
           AS afiliado_direccion,
       loc.detalle::varchar AS afiliado_localidad, prov.detalle::varchar AS afiliado_provincia,
       NULLIF(concat_ws(' ', NULLIF(btrim(dom.cod_area_celular), ''), NULLIF(btrim(dom.celular), '')), '')::varchar
           AS afiliado_celular,
       NULLIF(concat_ws(' ', NULLIF(btrim(dom.cod_area_telefono), ''), NULLIF(btrim(dom.telefono), '')), '')::varchar
           AS afiliado_telefono,
       a.email AS afiliado_email, a.id_seccional AS afiliado_id_seccional, sec.descripcion AS afiliado_seccional_descripcion,
       r.id_sector, s.descripcion AS sector_descripcion, s.requiere_afiliado, r.cargo_ospim, r.cargo_tercerizadora,
       r.id_tercerizadora, r.recupero, r.surge, r.legales, r.observaciones, r.observacion_interna, r.motivo_baja,
       r.estado AS id_estado, NULL::varchar AS estado_descripcion
FROM compras.requerimiento r
JOIN compras.sector_requerimiento s ON s.id_sector = r.id_sector
LEFT JOIN public.afiliado a ON a.cuil_titular = r.afiliado_cuil_titular AND a.inte = r.afiliado_int
LEFT JOIN public.seccional sec ON sec.id_seccional = a.id_seccional
LEFT JOIN LATERAL (
    SELECT ad.* FROM public.afi_domicilio ad
    WHERE ad.cuil_titular = a.cuil_titular AND (ad.inte = a.inte OR ad.inte = 0)
      AND ad.domi_tipo = 'P' AND ad.alta_usr <> 'datosveraz' AND ad.baja_fecha IS NULL
    ORDER BY CASE WHEN ad.inte = a.inte THEN 0 ELSE 1 END, ad.id_domicilio DESC
    LIMIT 1
) dom ON TRUE
LEFT JOIN public.localidad loc ON loc.id_localidad = dom.localidad
LEFT JOIN public.provincia prov ON prov.id_provincia = dom.provincia;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_detalles_vigentes()
RETURNS TABLE (
    id compras.requerimiento_detalle.id_detalle%TYPE,
    id_requerimiento compras.requerimiento_detalle.id_requerimiento%TYPE,
    tipo_item compras.requerimiento_detalle.tipo_item%TYPE,
    id_tipo_prestacion compras.requerimiento_detalle.id_tipo_prestacion%TYPE,
    tipo_prestacion varchar,
    codigo_item varchar,
    descripcion_item varchar,
    id_prestacion compras.requerimiento_detalle.id_prestacion%TYPE,
    id_tipo_nomenclador autorizaciones.nomenclador.id_tipo_nomenclador%TYPE,
    codigo_nomenclador varchar,
    descripcion_nomenclador varchar,
    id_medicamento compras.requerimiento_detalle.id_medicamento%TYPE,
    troquel integer,
    nombre_medicamento varchar,
    cantidad compras.requerimiento_detalle.cantidad%TYPE,
    precio_unitario_estimado compras.requerimiento_detalle.precio_unitario_estimado%TYPE,
    precio_total_estimado compras.requerimiento_detalle.precio_total_estimado%TYPE,
    id_prestador compras.requerimiento_detalle.id_prestador%TYPE,
    prestador_cuit varchar,
    prestador_razon_social varchar,
    observaciones compras.requerimiento_detalle.observaciones%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT d.id_detalle AS id, d.id_requerimiento, d.tipo_item, d.id_tipo_prestacion,
       tp.descripcion::varchar AS tipo_prestacion,
       CASE WHEN d.tipo_item = 'MEDICAMENTO' THEN COALESCE(m.troquel::varchar, m.id_medicamento::varchar)
            ELSE n.codigo END::varchar AS codigo_item,
       CASE WHEN d.tipo_item = 'MEDICAMENTO' AND m.id_medicamento IS NULL THEN '[MEDICAMENTO NO RESUELTO]'
            WHEN d.tipo_item = 'MEDICAMENTO' THEN med.nombre
            WHEN d.tipo_item = 'NOMENCLADOR' AND n.id_prestacion IS NULL THEN '[PRESTACION NO RESUELTA]'
            WHEN d.tipo_item = 'NOMENCLADOR' THEN n.descripcion
            ELSE d.descripcion_nomenclador END::varchar AS descripcion_item,
       d.id_prestacion, n.id_tipo_nomenclador, n.codigo::varchar AS codigo_nomenclador,
       n.descripcion::varchar AS descripcion_nomenclador, d.id_medicamento, m.troquel::integer AS troquel,
       med.nombre::varchar AS nombre_medicamento, d.cantidad, d.precio_unitario_estimado, d.precio_total_estimado,
       d.id_prestador, p.cuit::varchar AS prestador_cuit,
       CASE WHEN d.id_prestador IS NOT NULL AND p.id_prestador IS NULL THEN '[PRESTADOR NO RESUELTO]'
            ELSE p.descripcion END::varchar AS prestador_razon_social, d.observaciones
FROM compras.requerimiento_detalle d
LEFT JOIN compras.tipo_prestacion tp ON tp.id_tipo_prestacion = d.id_tipo_prestacion
LEFT JOIN autorizaciones.nomenclador n ON n.id_prestacion = d.id_prestacion AND d.tipo_item = 'NOMENCLADOR'
LEFT JOIN public.medicamentos m ON m.id_medicamento = d.id_medicamento AND d.tipo_item = 'MEDICAMENTO'
CROSS JOIN LATERAL (
    SELECT NULLIF(concat_ws(' ', NULLIF(btrim(m.nombre), ''), NULLIF(btrim(m.presentacion), '')), '') AS nombre
) med
LEFT JOIN public.prestador p ON p.id_prestador = d.id_prestador
WHERE d.baja_fecha IS NULL;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_requerimiento(p_id integer)
RETURNS TABLE (
    id compras.requerimiento.id_requerimiento%TYPE,
    alta_fecha compras.requerimiento.alta_fecha%TYPE,
    alta_usr compras.requerimiento.alta_usr%TYPE,
    modi_fecha compras.requerimiento.modi_fecha%TYPE,
    modi_usr compras.requerimiento.modi_usr%TYPE,
    baja_fecha compras.requerimiento.baja_fecha%TYPE,
    baja_usr compras.requerimiento.baja_usr%TYPE,
    afiliado_cuil_titular compras.requerimiento.afiliado_cuil_titular%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE,
    afiliado_id_ospim public.afiliado.id_ospim%TYPE,
    afiliado_nombre public.afiliado.nombre%TYPE,
    afiliado_apellido public.afiliado.apellido%TYPE,
    afiliado_nombre_apellido varchar,
    afiliado_documento_tipo public.afiliado.documento_tipo%TYPE,
    afiliado_documento_nro public.afiliado.docu_numero%TYPE,
    afiliado_documento varchar,
    afiliado_direccion varchar,
    afiliado_localidad varchar,
    afiliado_provincia varchar,
    afiliado_celular varchar,
    afiliado_telefono varchar,
    afiliado_email public.afiliado.email%TYPE,
    afiliado_id_seccional public.afiliado.id_seccional%TYPE,
    afiliado_seccional_descripcion public.seccional.descripcion%TYPE,
    id_sector compras.requerimiento.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE,
    requiere_afiliado compras.sector_requerimiento.requiere_afiliado%TYPE,
    cargo_ospim compras.requerimiento.cargo_ospim%TYPE,
    cargo_tercerizadora compras.requerimiento.cargo_tercerizadora%TYPE,
    id_tercerizadora compras.requerimiento.id_tercerizadora%TYPE,
    recupero compras.requerimiento.recupero%TYPE,
    surge compras.requerimiento.surge%TYPE,
    legales compras.requerimiento.legales%TYPE,
    observaciones compras.requerimiento.observaciones%TYPE,
    observacion_interna compras.requerimiento.observacion_interna%TYPE,
    motivo_baja compras.requerimiento.motivo_baja%TYPE,
    id_estado compras.requerimiento.estado%TYPE,
    estado_descripcion varchar
)
LANGUAGE sql STABLE AS $func$
SELECT r.*
FROM compras.consulta_cabeceras() AS r
WHERE r.id = p_id;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_detalle_requerimiento(p_id integer)
RETURNS TABLE (
    id compras.requerimiento_detalle.id_detalle%TYPE,
    id_requerimiento compras.requerimiento_detalle.id_requerimiento%TYPE,
    tipo_item compras.requerimiento_detalle.tipo_item%TYPE,
    id_tipo_prestacion compras.requerimiento_detalle.id_tipo_prestacion%TYPE,
    tipo_prestacion varchar,
    codigo_item varchar,
    descripcion_item varchar,
    id_prestacion compras.requerimiento_detalle.id_prestacion%TYPE,
    id_tipo_nomenclador autorizaciones.nomenclador.id_tipo_nomenclador%TYPE,
    codigo_nomenclador varchar,
    descripcion_nomenclador varchar,
    id_medicamento compras.requerimiento_detalle.id_medicamento%TYPE,
    troquel integer,
    nombre_medicamento varchar,
    cantidad compras.requerimiento_detalle.cantidad%TYPE,
    precio_unitario_estimado compras.requerimiento_detalle.precio_unitario_estimado%TYPE,
    precio_total_estimado compras.requerimiento_detalle.precio_total_estimado%TYPE,
    id_prestador compras.requerimiento_detalle.id_prestador%TYPE,
    prestador_cuit varchar,
    prestador_razon_social varchar,
    observaciones compras.requerimiento_detalle.observaciones%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT d.*
FROM compras.consulta_detalles_vigentes() AS d
WHERE d.id_requerimiento = p_id
ORDER BY d.id;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_requerimientos(
    p_estado integer,
    p_sector integer,
    p_cuil varchar,
    p_integrante integer,
    p_tercerizadora varchar,
    p_recupero boolean,
    p_surge boolean,
    p_texto varchar,
    p_desde date,
    p_hasta date,
    p_requerimiento integer,
    p_anulado integer
)
RETURNS TABLE (
    id compras.requerimiento.id_requerimiento%TYPE,
    alta_fecha compras.requerimiento.alta_fecha%TYPE,
    alta_usr compras.requerimiento.alta_usr%TYPE,
    modi_fecha compras.requerimiento.modi_fecha%TYPE,
    modi_usr compras.requerimiento.modi_usr%TYPE,
    baja_fecha compras.requerimiento.baja_fecha%TYPE,
    baja_usr compras.requerimiento.baja_usr%TYPE,
    afiliado_cuil_titular compras.requerimiento.afiliado_cuil_titular%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE,
    afiliado_id_ospim public.afiliado.id_ospim%TYPE,
    afiliado_nombre public.afiliado.nombre%TYPE,
    afiliado_apellido public.afiliado.apellido%TYPE,
    afiliado_nombre_apellido varchar,
    afiliado_documento_tipo public.afiliado.documento_tipo%TYPE,
    afiliado_documento_nro public.afiliado.docu_numero%TYPE,
    afiliado_documento varchar,
    afiliado_direccion varchar,
    afiliado_localidad varchar,
    afiliado_provincia varchar,
    afiliado_celular varchar,
    afiliado_telefono varchar,
    afiliado_email public.afiliado.email%TYPE,
    afiliado_id_seccional public.afiliado.id_seccional%TYPE,
    afiliado_seccional_descripcion public.seccional.descripcion%TYPE,
    id_sector compras.requerimiento.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE,
    requiere_afiliado compras.sector_requerimiento.requiere_afiliado%TYPE,
    cargo_ospim compras.requerimiento.cargo_ospim%TYPE,
    cargo_tercerizadora compras.requerimiento.cargo_tercerizadora%TYPE,
    id_tercerizadora compras.requerimiento.id_tercerizadora%TYPE,
    recupero compras.requerimiento.recupero%TYPE,
    surge compras.requerimiento.surge%TYPE,
    legales compras.requerimiento.legales%TYPE,
    observaciones compras.requerimiento.observaciones%TYPE,
    observacion_interna compras.requerimiento.observacion_interna%TYPE,
    motivo_baja compras.requerimiento.motivo_baja%TYPE,
    id_estado compras.requerimiento.estado%TYPE,
    estado_descripcion varchar
)
LANGUAGE sql STABLE AS $func$
SELECT rb.*
FROM compras.consulta_cabeceras() AS rb
     CROSS JOIN (SELECT NULLIF(upper(btrim(p_texto)), '') AS texto
                      , NULLIF(regexp_replace(COALESCE(p_cuil, ''), '[^0-9]', '', 'g'), '') AS cuil) AS filtro
WHERE (rb.baja_fecha IS NULL OR rb.id_estado = p_anulado)
  AND (p_estado IS NULL OR rb.id_estado = p_estado)
  AND (p_sector IS NULL OR rb.id_sector = p_sector)
  AND (p_requerimiento IS NULL OR rb.id = p_requerimiento)
  AND (filtro.cuil IS NULL
    OR regexp_replace(COALESCE(rb.afiliado_cuil_titular, ''), '[^0-9]', '', 'g') LIKE '%' || filtro.cuil || '%')
  AND (p_integrante IS NULL OR rb.afiliado_int = p_integrante)
  AND (NULLIF(btrim(p_tercerizadora), '') IS NULL
    OR upper(COALESCE(rb.id_tercerizadora, '')) = upper(btrim(p_tercerizadora)))
  AND (p_recupero IS NULL OR rb.recupero = p_recupero)
  AND (p_surge IS NULL OR rb.surge = p_surge)
  AND (p_desde IS NULL OR rb.alta_fecha >= p_desde)
  AND (p_hasta IS NULL OR rb.alta_fecha < (p_hasta + CAST('1 day' AS interval)))
  AND (filtro.texto IS NULL
    OR rb.id::varchar = btrim(p_texto)
    OR upper(COALESCE(rb.observaciones, '')) LIKE '%' || filtro.texto || '%'
    OR upper(COALESCE(rb.sector_descripcion, '')) LIKE '%' || filtro.texto || '%'
    OR upper(COALESCE(rb.afiliado_nombre_apellido, '')) LIKE '%' || filtro.texto || '%'
    OR upper(COALESCE(rb.afiliado_documento, '')) LIKE '%' || filtro.texto || '%'
    OR EXISTS (SELECT 1
               FROM compras.consulta_detalles_vigentes() AS d
               WHERE d.id_requerimiento = rb.id
                 AND (upper(COALESCE(d.tipo_item, '')) LIKE '%' || filtro.texto || '%'
                   OR upper(COALESCE(d.codigo_nomenclador, '')) LIKE '%' || filtro.texto || '%'
                   OR upper(COALESCE(d.descripcion_nomenclador, '')) LIKE '%' || filtro.texto || '%'
                   OR upper(COALESCE(d.nombre_medicamento, '')) LIKE '%' || filtro.texto || '%'
                   OR COALESCE(d.troquel::varchar, '') LIKE '%' || btrim(p_texto) || '%'
                   OR upper(COALESCE(d.observaciones, '')) LIKE '%' || filtro.texto || '%')))
ORDER BY rb.id DESC;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_requerimientos_iniciales(p_anulado integer, p_limite integer, p_offset bigint)
RETURNS TABLE (
    id compras.requerimiento.id_requerimiento%TYPE,
    alta_fecha compras.requerimiento.alta_fecha%TYPE,
    alta_usr compras.requerimiento.alta_usr%TYPE,
    modi_fecha compras.requerimiento.modi_fecha%TYPE,
    modi_usr compras.requerimiento.modi_usr%TYPE,
    baja_fecha compras.requerimiento.baja_fecha%TYPE,
    baja_usr compras.requerimiento.baja_usr%TYPE,
    afiliado_cuil_titular compras.requerimiento.afiliado_cuil_titular%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE,
    afiliado_id_ospim public.afiliado.id_ospim%TYPE,
    afiliado_nombre public.afiliado.nombre%TYPE,
    afiliado_apellido public.afiliado.apellido%TYPE,
    afiliado_nombre_apellido varchar,
    afiliado_documento_tipo public.afiliado.documento_tipo%TYPE,
    afiliado_documento_nro public.afiliado.docu_numero%TYPE,
    afiliado_documento varchar,
    afiliado_direccion varchar,
    afiliado_localidad varchar,
    afiliado_provincia varchar,
    afiliado_celular varchar,
    afiliado_telefono varchar,
    afiliado_email public.afiliado.email%TYPE,
    afiliado_id_seccional public.afiliado.id_seccional%TYPE,
    afiliado_seccional_descripcion public.seccional.descripcion%TYPE,
    id_sector compras.requerimiento.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE,
    requiere_afiliado compras.sector_requerimiento.requiere_afiliado%TYPE,
    cargo_ospim compras.requerimiento.cargo_ospim%TYPE,
    cargo_tercerizadora compras.requerimiento.cargo_tercerizadora%TYPE,
    id_tercerizadora compras.requerimiento.id_tercerizadora%TYPE,
    recupero compras.requerimiento.recupero%TYPE,
    surge compras.requerimiento.surge%TYPE,
    legales compras.requerimiento.legales%TYPE,
    observaciones compras.requerimiento.observaciones%TYPE,
    observacion_interna compras.requerimiento.observacion_interna%TYPE,
    motivo_baja compras.requerimiento.motivo_baja%TYPE,
    id_estado compras.requerimiento.estado%TYPE,
    estado_descripcion varchar,
    total_registros bigint
)
LANGUAGE sql STABLE AS $func$
SELECT rb.*, pagina.total_registros
FROM (
    SELECT r.id_requerimiento, count(*) OVER () AS total_registros
    FROM compras.requerimiento r
    JOIN compras.sector_requerimiento s ON s.id_sector = r.id_sector
    WHERE r.baja_fecha IS NULL OR r.estado = p_anulado
    ORDER BY r.id_requerimiento DESC
    LIMIT p_limite OFFSET p_offset
) pagina
JOIN compras.consulta_cabeceras() rb ON rb.id = pagina.id_requerimiento
ORDER BY rb.id DESC;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_requerimientos_paginados(
    p_estado integer,
    p_sector integer,
    p_cuil varchar,
    p_integrante integer,
    p_tercerizadora varchar,
    p_recupero boolean,
    p_surge boolean,
    p_texto varchar,
    p_desde date,
    p_hasta date,
    p_requerimiento integer,
    p_anulado integer,
    p_estado_rp integer,
    p_limite integer,
    p_offset bigint
)
RETURNS TABLE (
    id compras.requerimiento.id_requerimiento%TYPE,
    alta_fecha compras.requerimiento.alta_fecha%TYPE,
    alta_usr compras.requerimiento.alta_usr%TYPE,
    modi_fecha compras.requerimiento.modi_fecha%TYPE,
    modi_usr compras.requerimiento.modi_usr%TYPE,
    baja_fecha compras.requerimiento.baja_fecha%TYPE,
    baja_usr compras.requerimiento.baja_usr%TYPE,
    afiliado_cuil_titular compras.requerimiento.afiliado_cuil_titular%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE,
    afiliado_id_ospim public.afiliado.id_ospim%TYPE,
    afiliado_nombre public.afiliado.nombre%TYPE,
    afiliado_apellido public.afiliado.apellido%TYPE,
    afiliado_nombre_apellido varchar,
    afiliado_documento_tipo public.afiliado.documento_tipo%TYPE,
    afiliado_documento_nro public.afiliado.docu_numero%TYPE,
    afiliado_documento varchar,
    afiliado_direccion varchar,
    afiliado_localidad varchar,
    afiliado_provincia varchar,
    afiliado_celular varchar,
    afiliado_telefono varchar,
    afiliado_email public.afiliado.email%TYPE,
    afiliado_id_seccional public.afiliado.id_seccional%TYPE,
    afiliado_seccional_descripcion public.seccional.descripcion%TYPE,
    id_sector compras.requerimiento.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE,
    requiere_afiliado compras.sector_requerimiento.requiere_afiliado%TYPE,
    cargo_ospim compras.requerimiento.cargo_ospim%TYPE,
    cargo_tercerizadora compras.requerimiento.cargo_tercerizadora%TYPE,
    id_tercerizadora compras.requerimiento.id_tercerizadora%TYPE,
    recupero compras.requerimiento.recupero%TYPE,
    surge compras.requerimiento.surge%TYPE,
    legales compras.requerimiento.legales%TYPE,
    observaciones compras.requerimiento.observaciones%TYPE,
    observacion_interna compras.requerimiento.observacion_interna%TYPE,
    motivo_baja compras.requerimiento.motivo_baja%TYPE,
    id_estado compras.requerimiento.estado%TYPE,
    estado_descripcion varchar,
    total_registros bigint
)
LANGUAGE sql STABLE AS $func$
WITH requerimientos AS (
    SELECT * FROM compras.consulta_requerimientos(
        p_estado, p_sector, p_cuil, p_integrante, p_tercerizadora, p_recupero,
        p_surge, p_texto, p_desde, p_hasta, p_requerimiento, p_anulado
    )
    UNION ALL
    SELECT * FROM compras.consulta_requerimientos(
        p_estado_rp, p_sector, p_cuil, p_integrante, p_tercerizadora, p_recupero,
        p_surge, p_texto, p_desde, p_hasta, p_requerimiento, p_anulado
    ) WHERE p_estado_rp IS NOT NULL
)
SELECT rb.*, (SELECT count(*) FROM requerimientos) AS total_registros
FROM requerimientos rb
ORDER BY rb.id DESC
LIMIT p_limite OFFSET p_offset;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_requerimiento_pdf(p_id integer)
RETURNS TABLE (
    id_requerimiento compras.requerimiento.id_requerimiento%TYPE,
    alta_fecha compras.requerimiento.alta_fecha%TYPE,
    alta_usr compras.requerimiento.alta_usr%TYPE,
    id_estado compras.requerimiento.estado%TYPE,
    estado_descripcion varchar,
    id_sector compras.requerimiento.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE,
    requiere_afiliado compras.sector_requerimiento.requiere_afiliado%TYPE,
    afiliado_id_ospim public.afiliado.id_ospim%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE,
    afiliado_nombre_apellido varchar,
    afiliado_documento varchar,
    afiliado_direccion varchar,
    afiliado_localidad varchar,
    afiliado_provincia varchar,
    afiliado_celular varchar,
    afiliado_telefono varchar,
    afiliado_email public.afiliado.email%TYPE,
    afiliado_seccional public.seccional.descripcion%TYPE,
    cargo_ospim compras.requerimiento.cargo_ospim%TYPE,
    cargo_tercerizadora compras.requerimiento.cargo_tercerizadora%TYPE,
    id_tercerizadora compras.requerimiento.id_tercerizadora%TYPE,
    recupero compras.requerimiento.recupero%TYPE,
    surge compras.requerimiento.surge%TYPE,
    observaciones compras.requerimiento.observaciones%TYPE,
    detalle_id compras.requerimiento_detalle.id_detalle%TYPE,
    detalle_orden integer,
    tipo_item compras.requerimiento_detalle.tipo_item%TYPE,
    codigo_item varchar,
    descripcion_item varchar,
    id_prestacion compras.requerimiento_detalle.id_prestacion%TYPE,
    id_tipo_nomenclador autorizaciones.nomenclador.id_tipo_nomenclador%TYPE,
    codigo_nomenclador varchar,
    descripcion_nomenclador varchar,
    id_medicamento compras.requerimiento_detalle.id_medicamento%TYPE,
    troquel integer,
    nombre_medicamento varchar,
    cantidad compras.requerimiento_detalle.cantidad%TYPE,
    precio_unitario_estimado compras.requerimiento_detalle.precio_unitario_estimado%TYPE,
    precio_total_estimado compras.requerimiento_detalle.precio_total_estimado%TYPE,
    prestador_razon_social varchar,
    prestador_cuit varchar,
    detalle_observaciones compras.requerimiento_detalle.observaciones%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT rb.id AS id_requerimiento, rb.alta_fecha, rb.alta_usr, rb.id_estado, rb.estado_descripcion,
       rb.id_sector, rb.sector_descripcion, rb.requiere_afiliado, rb.afiliado_id_ospim, rb.afiliado_int,
       rb.afiliado_nombre_apellido, rb.afiliado_documento, rb.afiliado_direccion, rb.afiliado_localidad,
       rb.afiliado_provincia, rb.afiliado_celular, rb.afiliado_telefono, rb.afiliado_email,
       rb.afiliado_seccional_descripcion AS afiliado_seccional, rb.cargo_ospim, rb.cargo_tercerizadora,
       rb.id_tercerizadora, rb.recupero, rb.surge, rb.observaciones, d.id AS detalle_id,
       CASE WHEN d.id IS NOT NULL THEN row_number() OVER (PARTITION BY rb.id ORDER BY d.id)::integer END AS detalle_orden,
       d.tipo_item, d.codigo_item, d.descripcion_item, d.id_prestacion, d.id_tipo_nomenclador, d.codigo_nomenclador,
       d.descripcion_nomenclador, d.id_medicamento, d.troquel, d.nombre_medicamento, d.cantidad,
       d.precio_unitario_estimado, d.precio_total_estimado, d.prestador_razon_social, d.prestador_cuit,
       d.observaciones AS detalle_observaciones
FROM compras.consulta_cabeceras() rb
LEFT JOIN compras.consulta_detalles_vigentes() d ON d.id_requerimiento = rb.id
WHERE rb.id = p_id
ORDER BY d.id NULLS LAST;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_afiliado_vigente(p_cuil varchar, p_integrante integer)
RETURNS TABLE (
    afiliado_cuil_titular public.afiliado.cuil_titular%TYPE,
    afiliado_int public.afiliado.inte%TYPE,
    afiliado_id_ospim public.afiliado.id_ospim%TYPE,
    afiliado_nombre public.afiliado.nombre%TYPE,
    afiliado_apellido public.afiliado.apellido%TYPE,
    afiliado_nombre_apellido varchar,
    afiliado_documento_tipo public.afiliado.documento_tipo%TYPE,
    afiliado_documento_nro public.afiliado.docu_numero%TYPE,
    afiliado_documento varchar,
    afiliado_direccion varchar,
    afiliado_localidad varchar,
    afiliado_provincia varchar,
    afiliado_celular varchar,
    afiliado_telefono varchar,
    afiliado_email public.afiliado.email%TYPE,
    afiliado_id_seccional public.afiliado.id_seccional%TYPE,
    afiliado_seccional_descripcion public.seccional.descripcion%TYPE
)
LANGUAGE sql VOLATILE AS $func$
SELECT a.cuil_titular AS afiliado_cuil_titular, a.inte AS afiliado_int, a.id_ospim AS afiliado_id_ospim,
       a.nombre AS afiliado_nombre, a.apellido AS afiliado_apellido,
       NULLIF(concat_ws(', ', NULLIF(btrim(a.apellido), ''), NULLIF(btrim(a.nombre), '')), '')::varchar AS afiliado_nombre_apellido,
       a.documento_tipo AS afiliado_documento_tipo, a.docu_numero AS afiliado_documento_nro,
       NULLIF(concat_ws(' ', NULLIF(btrim(a.documento_tipo), ''), NULLIF(btrim(a.docu_numero), '')), '')::varchar
           AS afiliado_documento,
       NULLIF(concat_ws(' ', NULLIF(btrim(dom.calle), ''), dom.numero::varchar,
                        'Piso ' || NULLIF(btrim(dom.piso), ''), 'Dto ' || NULLIF(btrim(dom.depto), '')), '')::varchar
           AS afiliado_direccion,
       loc.detalle::varchar AS afiliado_localidad, prov.detalle::varchar AS afiliado_provincia,
       NULLIF(concat_ws(' ', NULLIF(btrim(dom.cod_area_celular), ''), NULLIF(btrim(dom.celular), '')), '')::varchar
           AS afiliado_celular,
       NULLIF(concat_ws(' ', NULLIF(btrim(dom.cod_area_telefono), ''), NULLIF(btrim(dom.telefono), '')), '')::varchar
           AS afiliado_telefono,
       a.email AS afiliado_email, a.id_seccional AS afiliado_id_seccional, sec.descripcion AS afiliado_seccional_descripcion
FROM public.afiliado a
LEFT JOIN public.seccional sec ON sec.id_seccional = a.id_seccional
LEFT JOIN LATERAL (
    SELECT ad.* FROM public.afi_domicilio ad
    WHERE ad.cuil_titular = a.cuil_titular AND (ad.inte = a.inte OR ad.inte = 0)
      AND ad.domi_tipo = 'P' AND ad.alta_usr <> 'datosveraz' AND ad.baja_fecha IS NULL
    ORDER BY CASE WHEN ad.inte = a.inte THEN 0 ELSE 1 END, ad.id_domicilio DESC
    LIMIT 1
) dom ON TRUE
LEFT JOIN public.localidad loc ON loc.id_localidad = dom.localidad
LEFT JOIN public.provincia prov ON prov.id_provincia = dom.provincia
WHERE a.cuil_titular = p_cuil AND a.inte = p_integrante AND a.baja_fecha IS NULL
FOR SHARE OF a;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_detalle_persistido(p_id integer)
RETURNS TABLE (
    id compras.requerimiento_detalle.id_detalle%TYPE,
    tipo_prestacion varchar,
    codigo_item varchar,
    descripcion_item varchar,
    prestador_cuit varchar,
    prestador_razon_social varchar,
    id_requerimiento compras.requerimiento_detalle.id_requerimiento%TYPE,
    tipo_item compras.requerimiento_detalle.tipo_item%TYPE,
    id_tipo_prestacion compras.requerimiento_detalle.id_tipo_prestacion%TYPE,
    id_prestacion compras.requerimiento_detalle.id_prestacion%TYPE,
    id_tipo_nomenclador compras.requerimiento_detalle.id_tipo_nomenclador%TYPE,
    codigo_nomenclador compras.requerimiento_detalle.codigo_nomenclador%TYPE,
    descripcion_nomenclador compras.requerimiento_detalle.descripcion_nomenclador%TYPE,
    id_medicamento compras.requerimiento_detalle.id_medicamento%TYPE,
    troquel compras.requerimiento_detalle.troquel%TYPE,
    nombre_medicamento compras.requerimiento_detalle.nombre_medicamento%TYPE,
    cantidad compras.requerimiento_detalle.cantidad%TYPE,
    precio_unitario_estimado compras.requerimiento_detalle.precio_unitario_estimado%TYPE,
    precio_total_estimado compras.requerimiento_detalle.precio_total_estimado%TYPE,
    id_prestador compras.requerimiento_detalle.id_prestador%TYPE,
    observaciones compras.requerimiento_detalle.observaciones%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT d.id_detalle AS id, tp.descripcion::varchar AS tipo_prestacion,
       CASE WHEN d.tipo_item = 'MEDICAMENTO' THEN COALESCE(d.troquel::varchar, d.id_medicamento::varchar)
            ELSE d.codigo_nomenclador END::varchar AS codigo_item,
       CASE WHEN d.tipo_item = 'MEDICAMENTO' THEN d.nombre_medicamento
            ELSE d.descripcion_nomenclador END::varchar AS descripcion_item,
       NULL::varchar AS prestador_cuit, NULL::varchar AS prestador_razon_social,
       d.id_requerimiento, d.tipo_item, d.id_tipo_prestacion, d.id_prestacion, d.id_tipo_nomenclador,
       d.codigo_nomenclador, d.descripcion_nomenclador, d.id_medicamento, d.troquel, d.nombre_medicamento,
       d.cantidad, d.precio_unitario_estimado, d.precio_total_estimado, d.id_prestador, d.observaciones
FROM compras.requerimiento_detalle d
LEFT JOIN compras.tipo_prestacion tp ON tp.id_tipo_prestacion = d.id_tipo_prestacion
WHERE d.id_requerimiento = p_id AND d.baja_fecha IS NULL
ORDER BY d.id_detalle;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_tipos_prestacion()
RETURNS TABLE (
    id_tipo_prestacion compras.tipo_prestacion.id_tipo_prestacion%TYPE,
    descripcion compras.tipo_prestacion.descripcion%TYPE,
    id_sector compras.tipo_prestacion.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT t.id_tipo_prestacion, t.descripcion, t.id_sector, s.descripcion AS sector_descripcion
FROM compras.tipo_prestacion AS t
     INNER JOIN compras.sector_requerimiento AS s ON s.id_sector = t.id_sector
WHERE s.activo = TRUE AND s.baja_fecha IS NULL
ORDER BY t.id_tipo_prestacion;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_sector_vigente(p_sector integer)
RETURNS TABLE (
    id compras.sector_requerimiento.id_sector%TYPE,
    descripcion compras.sector_requerimiento.descripcion%TYPE,
    requiere_afiliado compras.sector_requerimiento.requiere_afiliado%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT s.id_sector AS id, s.descripcion, s.requiere_afiliado
FROM compras.sector_requerimiento AS s
WHERE s.id_sector = p_sector AND s.activo = TRUE AND s.baja_fecha IS NULL;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_empresas_cotizacion(
    p_cuit varchar,
    p_descripcion varchar,
    p_sucursal varchar,
    p_limite integer
)
RETURNS TABLE (
    cuit varchar,
    sucursal varchar,
    razon_soc varchar
)
LANGUAGE sql STABLE AS $func$
SELECT btrim(e.cuit)::varchar, btrim(e.sucursal)::varchar, btrim(e.razon_soc)::varchar
FROM informacion_afip.empresa e
WHERE e.baja_fecha IS NULL
  AND length(btrim(e.cuit)) BETWEEN 1 AND 11
  AND length(btrim(e.sucursal)) BETWEEN 1 AND 6
  AND btrim(e.razon_soc) <> ''
  AND (NULLIF(btrim(p_cuit), '') IS NULL OR btrim(e.cuit) = btrim(p_cuit))
  AND (NULLIF(btrim(p_sucursal), '') IS NULL OR btrim(e.sucursal) = btrim(p_sucursal))
  AND (NULLIF(btrim(p_descripcion), '') IS NULL
       OR upper(e.razon_soc) LIKE '%' || upper(btrim(p_descripcion)) || '%')
ORDER BY e.razon_soc, e.cuit, e.sucursal
LIMIT CASE WHEN p_limite > 0 THEN LEAST(p_limite, 100) ELSE 100 END;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_empresas_cotizacion_rapida(
    p_cuit varchar,
    p_descripcion varchar,
    p_sucursal varchar,
    p_limite integer
)
RETURNS TABLE (
    cuit varchar,
    sucursal varchar,
    razon_soc varchar
)
LANGUAGE sql STABLE AS $func$
WITH filtro AS (
    SELECT NULLIF(btrim(p_cuit), '') AS cuit, NULLIF(btrim(p_sucursal), '') AS sucursal,
           '%' || NULLIF(upper(btrim(p_descripcion)), '') || '%' AS patron
)
SELECT btrim(q.cuit)::varchar AS cuit, btrim(q.sucursal)::varchar AS sucursal,
       btrim(q.razon_soc)::varchar AS razon_soc
FROM filtro f
CROSS JOIN LATERAL (
    -- El CUIT exacto usa el indice del padron y limita en orden de sucursal.
    (SELECT e.cuit, e.sucursal, e.razon_soc
     FROM informacion_afip.empresa e
     WHERE f.cuit ~ '^[0-9]{11}$' AND e.cuit = f.cuit
       AND (f.sucursal IS NULL OR e.sucursal = f.sucursal)
       AND (f.patron IS NULL OR upper(e.razon_soc) LIKE f.patron)
       AND e.baja_fecha IS NULL
       AND length(btrim(e.cuit)) BETWEEN 1 AND 11
       AND length(btrim(e.sucursal)) BETWEEN 1 AND 6 AND btrim(e.razon_soc) <> ''
     ORDER BY e.cuit, e.sucursal
     LIMIT CASE WHEN p_limite > 0 THEN LEAST(p_limite, 101) ELSE 101 END)
    UNION ALL
    -- Por descripcion se limita antes de ordenar el resultado visible.
    (SELECT e.cuit, e.sucursal, e.razon_soc
     FROM informacion_afip.empresa e
     WHERE f.cuit IS NULL AND length(btrim(p_descripcion)) >= 3
       AND upper(e.razon_soc) LIKE f.patron
       AND (f.sucursal IS NULL OR btrim(e.sucursal) = f.sucursal)
       AND e.baja_fecha IS NULL
       AND length(btrim(e.cuit)) BETWEEN 1 AND 11
       AND length(btrim(e.sucursal)) BETWEEN 1 AND 6 AND btrim(e.razon_soc) <> ''
     LIMIT CASE WHEN p_limite > 0 THEN LEAST(p_limite, 101) ELSE 101 END)
) q
ORDER BY razon_soc, cuit, sucursal;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_documentos_resueltos()
RETURNS TABLE (
    id_requerimiento_presupuesto compras.requerimiento_presupuesto.id_requerimiento_presupuesto%TYPE,
    id_requerimiento compras.requerimiento_presupuesto.id_requerimiento%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    fecha_documento compras.requerimiento_presupuesto.fecha_documento%TYPE,
    numero_receta compras.requerimiento_presupuesto.numero_receta%TYPE,
    id_prestador compras.requerimiento_presupuesto.id_prestador%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE,
    descripcion_empresa varchar,
    dl_group_id compras.requerimiento_presupuesto.dl_group_id%TYPE,
    dl_folder_id compras.requerimiento_presupuesto.dl_folder_id%TYPE,
    dl_file_entry_id compras.requerimiento_presupuesto.dl_file_entry_id%TYPE,
    dl_file_uuid compras.requerimiento_presupuesto.dl_file_uuid%TYPE,
    nombre_original compras.requerimiento_presupuesto.nombre_original%TYPE,
    nombre_persistido compras.requerimiento_presupuesto.nombre_persistido%TYPE,
    titulo compras.requerimiento_presupuesto.titulo%TYPE,
    descripcion_prestador varchar,
    alta_fecha compras.requerimiento_presupuesto.alta_fecha%TYPE,
    alta_usr compras.requerimiento_presupuesto.alta_usr%TYPE,
    baja_fecha compras.requerimiento_presupuesto.baja_fecha%TYPE,
    baja_usr compras.requerimiento_presupuesto.baja_usr%TYPE,
    empresa_adjudicada compras.requerimiento_presupuesto.empresa_adjudicada%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT rp.id_requerimiento_presupuesto, rp.id_requerimiento, rp.tipo_documento, rp.fecha_documento, rp.numero_receta,
       rp.id_prestador, rp.empresa_cuit, rp.empresa_sucursal,
       CASE WHEN rp.empresa_cuit IS NULL OR rp.empresa_sucursal IS NULL THEN rp.descripcion_empresa
            WHEN e.cuit IS NULL THEN '[EMPRESA NO RESUELTA]'
            ELSE e.razon_soc END::varchar AS descripcion_empresa,
       rp.dl_group_id, rp.dl_folder_id, rp.dl_file_entry_id, rp.dl_file_uuid,
       rp.nombre_original, rp.nombre_persistido, rp.titulo,
       CASE WHEN rp.id_prestador IS NOT NULL AND p.id_prestador IS NULL THEN '[PRESTADOR NO RESUELTO]'
            ELSE p.descripcion END::varchar AS descripcion_prestador,
       rp.alta_fecha, rp.alta_usr, rp.baja_fecha, rp.baja_usr, rp.empresa_adjudicada
FROM compras.requerimiento_presupuesto rp
LEFT JOIN public.prestador p ON p.id_prestador = rp.id_prestador
LEFT JOIN informacion_afip.empresa e ON e.cuit = rp.empresa_cuit AND e.sucursal = rp.empresa_sucursal;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_documentos(p_id integer, p_tipo integer)
RETURNS TABLE (
    id_requerimiento_presupuesto compras.requerimiento_presupuesto.id_requerimiento_presupuesto%TYPE,
    id_requerimiento compras.requerimiento_presupuesto.id_requerimiento%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    fecha_documento compras.requerimiento_presupuesto.fecha_documento%TYPE,
    numero_receta compras.requerimiento_presupuesto.numero_receta%TYPE,
    id_prestador compras.requerimiento_presupuesto.id_prestador%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE,
    descripcion_empresa varchar,
    dl_group_id compras.requerimiento_presupuesto.dl_group_id%TYPE,
    dl_folder_id compras.requerimiento_presupuesto.dl_folder_id%TYPE,
    dl_file_entry_id compras.requerimiento_presupuesto.dl_file_entry_id%TYPE,
    dl_file_uuid compras.requerimiento_presupuesto.dl_file_uuid%TYPE,
    nombre_original compras.requerimiento_presupuesto.nombre_original%TYPE,
    nombre_persistido compras.requerimiento_presupuesto.nombre_persistido%TYPE,
    titulo compras.requerimiento_presupuesto.titulo%TYPE,
    descripcion_prestador varchar,
    alta_fecha compras.requerimiento_presupuesto.alta_fecha%TYPE,
    alta_usr compras.requerimiento_presupuesto.alta_usr%TYPE,
    baja_fecha compras.requerimiento_presupuesto.baja_fecha%TYPE,
    baja_usr compras.requerimiento_presupuesto.baja_usr%TYPE,
    empresa_adjudicada compras.requerimiento_presupuesto.empresa_adjudicada%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT rp.*
FROM compras.consulta_documentos_resueltos() AS rp
WHERE rp.id_requerimiento = p_id AND rp.tipo_documento = p_tipo AND rp.baja_fecha IS NULL
ORDER BY rp.alta_fecha DESC, rp.id_requerimiento_presupuesto DESC;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_documento(p_documento integer, p_id integer, p_tipo integer)
RETURNS TABLE (
    id_requerimiento_presupuesto compras.requerimiento_presupuesto.id_requerimiento_presupuesto%TYPE,
    id_requerimiento compras.requerimiento_presupuesto.id_requerimiento%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    fecha_documento compras.requerimiento_presupuesto.fecha_documento%TYPE,
    numero_receta compras.requerimiento_presupuesto.numero_receta%TYPE,
    id_prestador compras.requerimiento_presupuesto.id_prestador%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE,
    descripcion_empresa varchar,
    dl_group_id compras.requerimiento_presupuesto.dl_group_id%TYPE,
    dl_folder_id compras.requerimiento_presupuesto.dl_folder_id%TYPE,
    dl_file_entry_id compras.requerimiento_presupuesto.dl_file_entry_id%TYPE,
    dl_file_uuid compras.requerimiento_presupuesto.dl_file_uuid%TYPE,
    nombre_original compras.requerimiento_presupuesto.nombre_original%TYPE,
    nombre_persistido compras.requerimiento_presupuesto.nombre_persistido%TYPE,
    titulo compras.requerimiento_presupuesto.titulo%TYPE,
    descripcion_prestador varchar,
    alta_fecha compras.requerimiento_presupuesto.alta_fecha%TYPE,
    alta_usr compras.requerimiento_presupuesto.alta_usr%TYPE,
    baja_fecha compras.requerimiento_presupuesto.baja_fecha%TYPE,
    baja_usr compras.requerimiento_presupuesto.baja_usr%TYPE,
    empresa_adjudicada compras.requerimiento_presupuesto.empresa_adjudicada%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT rp.*
FROM compras.consulta_documentos_resueltos() AS rp
WHERE rp.id_requerimiento_presupuesto = p_documento
  AND rp.id_requerimiento = p_id
  AND rp.tipo_documento = p_tipo
  AND rp.baja_fecha IS NULL;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_ordenes_medicas(p_id integer)
RETURNS TABLE (
    id_requerimiento_presupuesto compras.requerimiento_presupuesto.id_requerimiento_presupuesto%TYPE,
    id_requerimiento compras.requerimiento_presupuesto.id_requerimiento%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    fecha_documento compras.requerimiento_presupuesto.fecha_documento%TYPE,
    numero_receta compras.requerimiento_presupuesto.numero_receta%TYPE,
    id_prestador compras.requerimiento_presupuesto.id_prestador%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE,
    descripcion_empresa varchar,
    dl_group_id compras.requerimiento_presupuesto.dl_group_id%TYPE,
    dl_folder_id compras.requerimiento_presupuesto.dl_folder_id%TYPE,
    dl_file_entry_id compras.requerimiento_presupuesto.dl_file_entry_id%TYPE,
    dl_file_uuid compras.requerimiento_presupuesto.dl_file_uuid%TYPE,
    nombre_original compras.requerimiento_presupuesto.nombre_original%TYPE,
    nombre_persistido compras.requerimiento_presupuesto.nombre_persistido%TYPE,
    titulo compras.requerimiento_presupuesto.titulo%TYPE,
    descripcion_prestador varchar,
    alta_fecha compras.requerimiento_presupuesto.alta_fecha%TYPE,
    alta_usr compras.requerimiento_presupuesto.alta_usr%TYPE,
    baja_fecha compras.requerimiento_presupuesto.baja_fecha%TYPE,
    baja_usr compras.requerimiento_presupuesto.baja_usr%TYPE,
    empresa_adjudicada compras.requerimiento_presupuesto.empresa_adjudicada%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT rp.*
FROM compras.consulta_documentos_resueltos() AS rp
WHERE rp.id_requerimiento = p_id AND rp.tipo_documento = 2 AND rp.baja_fecha IS NULL;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_presupuestos_prestador(p_id integer, p_prestador integer)
RETURNS TABLE (
    id_requerimiento_presupuesto compras.requerimiento_presupuesto.id_requerimiento_presupuesto%TYPE,
    id_requerimiento compras.requerimiento_presupuesto.id_requerimiento%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    fecha_documento compras.requerimiento_presupuesto.fecha_documento%TYPE,
    numero_receta compras.requerimiento_presupuesto.numero_receta%TYPE,
    id_prestador compras.requerimiento_presupuesto.id_prestador%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE,
    descripcion_empresa varchar,
    dl_group_id compras.requerimiento_presupuesto.dl_group_id%TYPE,
    dl_folder_id compras.requerimiento_presupuesto.dl_folder_id%TYPE,
    dl_file_entry_id compras.requerimiento_presupuesto.dl_file_entry_id%TYPE,
    dl_file_uuid compras.requerimiento_presupuesto.dl_file_uuid%TYPE,
    nombre_original compras.requerimiento_presupuesto.nombre_original%TYPE,
    nombre_persistido compras.requerimiento_presupuesto.nombre_persistido%TYPE,
    titulo compras.requerimiento_presupuesto.titulo%TYPE,
    descripcion_prestador varchar,
    alta_fecha compras.requerimiento_presupuesto.alta_fecha%TYPE,
    alta_usr compras.requerimiento_presupuesto.alta_usr%TYPE,
    baja_fecha compras.requerimiento_presupuesto.baja_fecha%TYPE,
    baja_usr compras.requerimiento_presupuesto.baja_usr%TYPE,
    empresa_adjudicada compras.requerimiento_presupuesto.empresa_adjudicada%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT rp.*
FROM compras.consulta_documentos_resueltos() AS rp
WHERE rp.id_requerimiento = p_id
  AND rp.id_prestador = p_prestador
  AND rp.tipo_documento = 1
  AND rp.baja_fecha IS NULL
ORDER BY rp.id_requerimiento_presupuesto;
$func$;

CREATE OR REPLACE FUNCTION compras.bloquear_documento_consulta(p_id integer, p_documento integer)
RETURNS TABLE (
    id_requerimiento_presupuesto compras.requerimiento_presupuesto.id_requerimiento_presupuesto%TYPE,
    id_requerimiento compras.requerimiento_presupuesto.id_requerimiento%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    fecha_documento compras.requerimiento_presupuesto.fecha_documento%TYPE,
    numero_receta compras.requerimiento_presupuesto.numero_receta%TYPE,
    id_prestador compras.requerimiento_presupuesto.id_prestador%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE,
    descripcion_empresa compras.requerimiento_presupuesto.descripcion_empresa%TYPE,
    dl_group_id compras.requerimiento_presupuesto.dl_group_id%TYPE,
    dl_folder_id compras.requerimiento_presupuesto.dl_folder_id%TYPE,
    dl_file_entry_id compras.requerimiento_presupuesto.dl_file_entry_id%TYPE,
    dl_file_uuid compras.requerimiento_presupuesto.dl_file_uuid%TYPE,
    nombre_original compras.requerimiento_presupuesto.nombre_original%TYPE,
    nombre_persistido compras.requerimiento_presupuesto.nombre_persistido%TYPE,
    titulo compras.requerimiento_presupuesto.titulo%TYPE,
    descripcion_prestador varchar,
    alta_fecha compras.requerimiento_presupuesto.alta_fecha%TYPE,
    alta_usr compras.requerimiento_presupuesto.alta_usr%TYPE,
    baja_fecha compras.requerimiento_presupuesto.baja_fecha%TYPE,
    baja_usr compras.requerimiento_presupuesto.baja_usr%TYPE,
    empresa_adjudicada compras.requerimiento_presupuesto.empresa_adjudicada%TYPE
)
LANGUAGE sql VOLATILE AS $func$
SELECT rp.id_requerimiento_presupuesto, rp.id_requerimiento, rp.tipo_documento, rp.fecha_documento, rp.numero_receta,
       rp.id_prestador, rp.empresa_cuit, rp.empresa_sucursal, rp.descripcion_empresa,
       rp.dl_group_id, rp.dl_folder_id, rp.dl_file_entry_id, rp.dl_file_uuid,
       rp.nombre_original, rp.nombre_persistido, rp.titulo,
       CASE WHEN rp.id_prestador IS NOT NULL AND p.id_prestador IS NULL THEN '[PRESTADOR NO RESUELTO]'
            ELSE p.descripcion END::varchar AS descripcion_prestador,
       rp.alta_fecha, rp.alta_usr, rp.baja_fecha, rp.baja_usr, rp.empresa_adjudicada
FROM compras.requerimiento_presupuesto rp
LEFT JOIN public.prestador p ON p.id_prestador = rp.id_prestador
WHERE rp.id_requerimiento = p_id AND rp.id_requerimiento_presupuesto = p_documento
FOR UPDATE OF rp;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_items_historicos_afiliado(
    p_cuil varchar,
    p_integrante integer,
    p_sector integer,
    p_excluir integer,
    p_limite integer
)
RETURNS TABLE (
    id_prestacion compras.requerimiento_detalle.id_prestacion%TYPE,
    id_tipo_nomenclador autorizaciones.nomenclador.id_tipo_nomenclador%TYPE,
    codigo varchar,
    descripcion varchar,
    id_tipo_prestacion compras.requerimiento_detalle.id_tipo_prestacion%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT h.id_prestacion, h.id_tipo_nomenclador, h.codigo, h.descripcion, h.id_tipo_prestacion
FROM (
    SELECT DISTINCT ON (d.id_prestacion, n.id_tipo_nomenclador)
           d.id_prestacion, n.id_tipo_nomenclador, btrim(n.codigo)::varchar AS codigo,
           btrim(n.descripcion)::varchar AS descripcion, d.id_tipo_prestacion,
           r.alta_fecha, r.id_requerimiento, d.id_detalle
    FROM compras.requerimiento r
    JOIN compras.requerimiento_detalle d ON d.id_requerimiento = r.id_requerimiento
    JOIN autorizaciones.nomenclador n ON n.id_prestacion = d.id_prestacion
    WHERE r.afiliado_cuil_titular = p_cuil AND r.afiliado_int = p_integrante
      AND r.id_sector = p_sector AND r.id_requerimiento <> p_excluir
      AND r.baja_fecha IS NULL AND d.baja_fecha IS NULL AND d.tipo_item = 'NOMENCLADOR'
      AND d.id_prestacion > 0 AND n.id_tipo_nomenclador > 0
      AND btrim(n.codigo) NOT IN ('', '101002', '9999009') AND btrim(n.descripcion) <> ''
    ORDER BY d.id_prestacion, n.id_tipo_nomenclador, r.alta_fecha DESC NULLS LAST,
             r.id_requerimiento DESC, d.id_detalle DESC
) h
ORDER BY h.alta_fecha DESC NULLS LAST, h.id_requerimiento DESC, h.id_detalle DESC
LIMIT p_limite;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_situacion_medica_vigente(p_cuil varchar, p_integrante integer)
RETURNS boolean
LANGUAGE sql STABLE AS $func$
SELECT EXISTS (SELECT 1
               FROM public.afi_situ_medica AS sm
               WHERE sm.cuil_titular = p_cuil
                 AND sm.inte = p_integrante
                 AND sm.baja_fecha IS NULL
                 AND (sm.vigen_hasta IS NULL OR sm.vigen_hasta > CURRENT_DATE));
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_prestadores_adjudicados(p_id integer)
RETURNS TABLE (
    id_prestador integer
)
LANGUAGE sql STABLE AS $func$
SELECT DISTINCT d.id_prestador::integer AS id_prestador
FROM compras.requerimiento_detalle AS d
WHERE d.id_requerimiento = p_id AND d.baja_fecha IS NULL;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_prestadores_adjudicados_lote(p_ids integer[], p_anulado integer)
RETURNS TABLE (
    id_requerimiento integer,
    id_prestador integer,
    descripcion varchar
)
LANGUAGE sql STABLE AS $func$
SELECT DISTINCT d.id_requerimiento::integer
              , d.id_prestador::integer
              , p.descripcion::varchar
FROM compras.requerimiento_detalle AS d
     INNER JOIN compras.requerimiento AS r ON r.id_requerimiento = d.id_requerimiento
     LEFT JOIN public.prestador AS p ON p.id_prestador = d.id_prestador
WHERE d.id_requerimiento = ANY(p_ids)
  AND d.baja_fecha IS NULL
  AND r.baja_fecha IS NULL
  AND r.estado <> p_anulado
ORDER BY d.id_requerimiento::integer, d.id_prestador::integer;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_pedido_cotizacion(
    p_id integer,
    p_prestador integer,
    p_enviado varchar,
    p_cotizado varchar
)
RETURNS SETOF compras.requerimiento_pedido_cotizacion
LANGUAGE sql STABLE AS $func$
SELECT pc.*
FROM compras.requerimiento_pedido_cotizacion AS pc
     INNER JOIN compras.requerimiento_cotizacion_prestador AS rcp ON rcp.id_requerimiento = pc.id_requerimiento
                                                                 AND rcp.id_prestador = pc.id_prestador
WHERE pc.id_requerimiento = p_id
  AND pc.id_prestador = p_prestador
  AND pc.intento = rcp.intentos
  AND rcp.estado_envio IN (p_enviado, p_cotizado)
ORDER BY pc.intento DESC
LIMIT 1;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_pedido_autorizacion(p_id integer, p_prestador integer)
RETURNS TABLE (
    id_requerimiento compras.requerimiento_cotizacion_prestador.id_requerimiento%TYPE,
    id_prestador compras.requerimiento_cotizacion_prestador.id_prestador%TYPE,
    estado_envio compras.requerimiento_cotizacion_prestador.estado_envio%TYPE,
    intentos compras.requerimiento_cotizacion_prestador.intentos%TYPE,
    tiene_pedido boolean
)
LANGUAGE sql STABLE AS $func$
SELECT rcp.id_requerimiento
     , rcp.id_prestador
     , rcp.estado_envio
     , rcp.intentos
     , EXISTS (SELECT 1
               FROM compras.requerimiento_pedido_cotizacion AS pc
               WHERE pc.id_requerimiento = rcp.id_requerimiento
                 AND pc.id_prestador = rcp.id_prestador) AS tiene_pedido
FROM compras.requerimiento_cotizacion_prestador AS rcp
WHERE rcp.id_requerimiento = p_id AND rcp.id_prestador = p_prestador;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_huella_autorizacion(p_id integer)
RETURNS TABLE (
    huella text
)
LANGUAGE sql STABLE AS $func$
SELECT md5(COALESCE(string_agg(s.tipo || ':' || s.datos, chr(10) ORDER BY s.tipo, s.datos), '')) AS huella
FROM (
    SELECT 'requerimiento', row_to_json(r)::text
    FROM compras.requerimiento r
    WHERE r.id_requerimiento = p_id
    UNION ALL
    SELECT 'detalle', row_to_json(d)::text
    FROM compras.requerimiento_detalle d
    WHERE d.id_requerimiento = p_id
    UNION ALL
    SELECT 'vinculo_rp', row_to_json(rr)::text
    FROM compras.requerimiento_reclamo_prestacional rr
    WHERE rr.id_requerimiento = p_id
    UNION ALL
    SELECT 'rp', row_to_json(rp)::text
    FROM autorizaciones.reclamos_prestacionales rp
    JOIN compras.requerimiento_reclamo_prestacional rr ON rr.id_reclamo_prestacional = rp.id
    WHERE rr.id_requerimiento = p_id
    UNION ALL
    SELECT 'prestacion_rp', row_to_json(rpp)::text
    FROM autorizaciones.reclamos_prestacionales_prestaciones rpp
    JOIN compras.requerimiento_reclamo_prestacional rr ON rr.id_reclamo_prestacional = rpp.id_reclamo_prestacional
    WHERE rr.id_requerimiento = p_id
    UNION ALL
    SELECT 'estado_rp', row_to_json(rpe)::text
    FROM autorizaciones.reclamos_prestacionales_estados rpe
    JOIN compras.requerimiento_reclamo_prestacional rr ON rr.id_reclamo_prestacional = rpe.id_reclamo_prestacional
    WHERE rr.id_requerimiento = p_id
    UNION ALL
    SELECT 'notificacion_prestador', row_to_json(rcp)::text
    FROM compras.requerimiento_cotizacion_prestador rcp
    WHERE rcp.id_requerimiento = p_id
    UNION ALL
    SELECT 'pedido', row_to_json(pc)::text
    FROM compras.requerimiento_pedido_cotizacion pc
    WHERE pc.id_requerimiento = p_id
    UNION ALL
    SELECT 'documento', row_to_json(p)::text
    FROM compras.requerimiento_presupuesto p
    WHERE p.id_requerimiento = p_id
    UNION ALL
    SELECT 'comparativa', row_to_json(c)::text
    FROM compras.requerimiento_comparativa c
    WHERE c.id_requerimiento = p_id
    UNION ALL
    SELECT 'comparativa_detalle', row_to_json(cd)::text
    FROM compras.requerimiento_comparativa_detalle cd
    JOIN compras.requerimiento_comparativa c ON c.id_comparativa = cd.id_comparativa
    WHERE c.id_requerimiento = p_id
    UNION ALL
    SELECT 'cabecera_resuelta', row_to_json(cr)::text
    FROM compras.consulta_requerimiento(p_id) cr
    UNION ALL
    SELECT 'detalle_resuelto', row_to_json(dr)::text
    FROM compras.consulta_detalle_requerimiento(p_id) dr
) s(tipo, datos);
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_drogas_troqueles(p_troqueles integer[])
RETURNS TABLE (
    troquel public.medicamentos.troquel%TYPE,
    droga public.medicamentos.droga%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT m.troquel, m.droga FROM public.medicamentos m
WHERE m.troquel = ANY(p_troqueles)
  AND m.fecha <= current_date AND m.baja_fecha IS NULL
  AND m.fecha = (SELECT max(m2.fecha) FROM public.medicamentos m2
                 WHERE m2.nro_registro = m.nro_registro);
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_estado_requerimiento(p_id integer)
RETURNS TABLE (
    id compras.requerimiento.estado%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT estado AS id
FROM compras.requerimiento
WHERE id_requerimiento = p_id;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_sectores_nomenclador()
RETURNS TABLE (
    id_sector compras.sector_nomenclador.id_sector%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT DISTINCT sn.id_sector
FROM compras.sector_nomenclador AS sn
     INNER JOIN compras.sector_requerimiento AS s ON s.id_sector = sn.id_sector
WHERE s.activo = TRUE AND s.baja_fecha IS NULL
ORDER BY sn.id_sector;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_configuracion(p_clave varchar)
RETURNS TABLE (
    valor public.system_config.valor%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT valor
FROM public.system_config
WHERE id = p_clave;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_catalogo_sectores()
RETURNS TABLE (
    id_sector compras.sector_requerimiento.id_sector%TYPE,
    descripcion compras.sector_requerimiento.descripcion%TYPE,
    requiere_afiliado compras.sector_requerimiento.requiere_afiliado%TYPE,
    activo compras.sector_requerimiento.activo%TYPE,
    baja_fecha compras.sector_requerimiento.baja_fecha%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT id_sector, descripcion, requiere_afiliado, activo, baja_fecha
FROM compras.sector_requerimiento
ORDER BY descripcion;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_catalogo_tipos_prestacion()
RETURNS TABLE (
    id_tipo_prestacion compras.tipo_prestacion.id_tipo_prestacion%TYPE,
    descripcion compras.tipo_prestacion.descripcion%TYPE,
    id_sector compras.tipo_prestacion.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT t.id_tipo_prestacion, t.descripcion, t.id_sector, s.descripcion AS sector_descripcion
FROM compras.tipo_prestacion AS t
     INNER JOIN compras.sector_requerimiento AS s ON s.id_sector = t.id_sector
ORDER BY t.id_tipo_prestacion;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_asociaciones_nomenclador(p_sector integer)
RETURNS TABLE (
    id_sector compras.sector_nomenclador.id_sector%TYPE,
    id_tipo_prestacion compras.sector_nomenclador.id_tipo_prestacion%TYPE,
    id_tipo_nomenclador compras.sector_nomenclador.id_tipo_nomenclador%TYPE,
    marca_rein_liq compras.sector_nomenclador.marca_rein_liq%TYPE,
    codigo_nomenclador compras.sector_nomenclador.codigo_nomenclador%TYPE,
    tipo_nomenclador_catalogo public.tipo_nomenclador.id_tipo_nomenclador%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT sn.id_sector
     , sn.id_tipo_prestacion
     , sn.id_tipo_nomenclador
     , sn.marca_rein_liq
     , sn.codigo_nomenclador
     , tn.id_tipo_nomenclador AS tipo_nomenclador_catalogo
FROM compras.sector_nomenclador AS sn
     LEFT JOIN public.tipo_nomenclador AS tn ON tn.id_tipo_nomenclador = sn.id_tipo_nomenclador
WHERE sn.id_sector = p_sector
ORDER BY sn.id_tipo_nomenclador, sn.marca_rein_liq, sn.codigo_nomenclador;
$func$;

CREATE OR REPLACE FUNCTION compras.consulta_datos_duplicado(p_cuil varchar, p_integrante integer, p_prestacion integer)
RETURNS TABLE (
    id_requerimiento compras.requerimiento.id_requerimiento%TYPE,
    estado compras.requerimiento.estado%TYPE,
    requerimiento_baja compras.requerimiento.baja_fecha%TYPE,
    afiliado_cuil_titular compras.requerimiento.afiliado_cuil_titular%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE,
    tipo_item compras.requerimiento_detalle.tipo_item%TYPE,
    id_prestacion compras.requerimiento_detalle.id_prestacion%TYPE,
    detalle_baja compras.requerimiento_detalle.baja_fecha%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    fecha_documento compras.requerimiento_presupuesto.fecha_documento%TYPE,
    documento_baja compras.requerimiento_presupuesto.baja_fecha%TYPE
)
LANGUAGE sql STABLE AS $func$
SELECT r.id_requerimiento
     , r.estado
     , r.baja_fecha AS requerimiento_baja
     , r.afiliado_cuil_titular
     , r.afiliado_int
     , d.tipo_item
     , d.id_prestacion
     , d.baja_fecha AS detalle_baja
     , rp.tipo_documento
     , rp.fecha_documento
     , rp.baja_fecha AS documento_baja
FROM compras.requerimiento AS r
     INNER JOIN compras.requerimiento_detalle AS d ON d.id_requerimiento = r.id_requerimiento
     INNER JOIN compras.requerimiento_presupuesto AS rp ON rp.id_requerimiento = r.id_requerimiento
WHERE r.afiliado_cuil_titular = p_cuil
  AND r.afiliado_int = p_integrante
  AND d.id_prestacion = p_prestacion
ORDER BY r.id_requerimiento, d.id_detalle, rp.id_requerimiento_presupuesto;
$func$;

-- 20261120_02_edicion_funciones.sql

CREATE OR REPLACE FUNCTION compras.insertar_cabecera_requerimiento(
    p_estado integer,
    p_sector integer,
    p_cuil varchar,
    p_integrante integer,
    p_cargo_ospim integer,
    p_cargo_tercerizadora integer,
    p_tercerizadora varchar,
    p_recupero boolean,
    p_surge boolean,
    p_legales boolean,
    p_observaciones varchar,
    p_usuario varchar,
    p_observacion_interna varchar
)
RETURNS SETOF integer
LANGUAGE sql VOLATILE AS $func$
    INSERT INTO compras.requerimiento (estado, id_sector, afiliado_cuil_titular, afiliado_int,
        cargo_ospim, cargo_tercerizadora, id_tercerizadora, recupero, surge, legales, observaciones,
        alta_usr, observacion_interna)
    VALUES (p_estado, p_sector, p_cuil, p_integrante, p_cargo_ospim, p_cargo_tercerizadora,
        p_tercerizadora, p_recupero, p_surge, p_legales, p_observaciones, p_usuario,
        p_observacion_interna)
    RETURNING id_requerimiento;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_cabecera_requerimiento(
    p_cargo_ospim integer,
    p_cargo_tercerizadora integer,
    p_tercerizadora varchar,
    p_recupero boolean,
    p_surge boolean,
    p_observaciones varchar,
    p_observacion_interna varchar,
    p_usuario varchar,
    p_requerimiento integer,
    p_estado integer
)
RETURNS SETOF integer
LANGUAGE sql VOLATILE AS $func$
    UPDATE compras.requerimiento
    SET cargo_ospim = p_cargo_ospim, cargo_tercerizadora = p_cargo_tercerizadora, id_tercerizadora =
        p_tercerizadora, recupero = p_recupero, surge = p_surge, observaciones = p_observaciones,
        observacion_interna = p_observacion_interna, modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
    AND estado = p_estado
    AND baja_fecha IS NULL
    RETURNING id_requerimiento;
$func$;

CREATE OR REPLACE FUNCTION compras.reasignar_cabecera_requerimiento(
    p_cargo_ospim integer,
    p_cargo_tercerizadora integer,
    p_tercerizadora varchar,
    p_recupero boolean,
    p_surge boolean,
    p_observaciones varchar,
    p_observacion_interna varchar,
    p_usuario varchar,
    p_cuil varchar,
    p_integrante integer,
    p_requerimiento integer,
    p_estado integer
)
RETURNS SETOF integer
LANGUAGE sql VOLATILE AS $func$
    UPDATE compras.requerimiento
    SET cargo_ospim = p_cargo_ospim, cargo_tercerizadora = p_cargo_tercerizadora, id_tercerizadora =
        p_tercerizadora, recupero = p_recupero, surge = p_surge, observaciones = p_observaciones,
        observacion_interna = p_observacion_interna, modi_fecha = now(), modi_usr = p_usuario,
        afiliado_cuil_titular = p_cuil, afiliado_int = p_integrante
    WHERE id_requerimiento = p_requerimiento
    AND estado = p_estado
    AND baja_fecha IS NULL
    RETURNING id_requerimiento;
$func$;

CREATE OR REPLACE FUNCTION compras.corregir_detalle_activo(
    p_tipo_item varchar,
    p_prestacion integer,
    p_tipo_prestacion integer,
    p_cantidad integer,
    p_precio_total numeric,
    p_tipo_nomenclador integer,
    p_codigo varchar,
    p_descripcion varchar,
    p_usuario varchar,
    p_detalle integer,
    p_requerimiento integer
)
RETURNS SETOF integer
LANGUAGE sql VOLATILE AS $func$
    UPDATE compras.requerimiento_detalle
    SET tipo_item = p_tipo_item, id_prestacion = p_prestacion, id_tipo_prestacion =
        p_tipo_prestacion, cantidad = p_cantidad, precio_total_estimado = p_precio_total,
        id_tipo_nomenclador = p_tipo_nomenclador, codigo_nomenclador = p_codigo,
        descripcion_nomenclador = p_descripcion, id_medicamento = NULL, troquel = NULL,
        nombre_medicamento = NULL, modi_fecha = now(), modi_usr = p_usuario
    WHERE id_detalle = p_detalle
    AND id_requerimiento = p_requerimiento
    AND baja_fecha IS NULL
    RETURNING id_detalle;
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_detalle_requerimiento(
    p_requerimiento integer,
    p_tipo_item varchar,
    p_tipo_prestacion integer,
    p_prestacion integer,
    p_tipo_nomenclador integer,
    p_codigo varchar,
    p_descripcion varchar,
    p_medicamento integer,
    p_troquel integer,
    p_nombre varchar,
    p_cantidad integer,
    p_observaciones varchar,
    p_usuario varchar
)
RETURNS SETOF integer
LANGUAGE sql VOLATILE AS $func$
    INSERT INTO compras.requerimiento_detalle (id_requerimiento, tipo_item, id_tipo_prestacion,
        id_prestacion, id_tipo_nomenclador, codigo_nomenclador, descripcion_nomenclador,
        id_medicamento, troquel, nombre_medicamento, cantidad, observaciones, alta_usr)
    VALUES (p_requerimiento, p_tipo_item, p_tipo_prestacion, p_prestacion, p_tipo_nomenclador,
        p_codigo, p_descripcion, p_medicamento, p_troquel, p_nombre, p_cantidad, p_observaciones,
        p_usuario)
    RETURNING id_detalle;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_detalle_requerimiento(
    p_requerimiento integer,
    p_tipo_item varchar,
    p_tipo_prestacion integer,
    p_prestacion integer,
    p_tipo_nomenclador integer,
    p_codigo varchar,
    p_descripcion varchar,
    p_medicamento integer,
    p_troquel integer,
    p_nombre varchar,
    p_cantidad integer,
    p_observaciones varchar,
    p_usuario varchar,
    p_detalle integer,
    p_requerimiento_anterior integer
)
RETURNS SETOF integer
LANGUAGE sql VOLATILE AS $func$
    UPDATE compras.requerimiento_detalle
    SET id_requerimiento = p_requerimiento, tipo_item = p_tipo_item, id_tipo_prestacion =
        p_tipo_prestacion, id_prestacion = p_prestacion, id_tipo_nomenclador = p_tipo_nomenclador,
        codigo_nomenclador = p_codigo, descripcion_nomenclador = p_descripcion, id_medicamento =
        p_medicamento, troquel = p_troquel, nombre_medicamento = p_nombre, cantidad = p_cantidad,
        observaciones = p_observaciones, modi_usr = p_usuario, precio_unitario_estimado = NULL,
        precio_total_estimado = NULL, id_prestador = NULL, modi_fecha = now()
    WHERE id_detalle = p_detalle
    AND id_requerimiento = p_requerimiento_anterior
    AND baja_fecha IS NULL
    RETURNING id_detalle;
$func$;

CREATE OR REPLACE FUNCTION compras.requerimiento_de_detalle_activo(
    p_detalle integer
)
RETURNS SETOF integer
LANGUAGE sql STABLE AS $func$
    SELECT id_requerimiento
    FROM compras.requerimiento_detalle
    WHERE id_detalle = p_detalle
    AND baja_fecha IS NULL;
$func$;

CREATE OR REPLACE FUNCTION compras.buscar_vinculo_rp_para_edicion(
    p_requerimiento integer
)
RETURNS SETOF integer
LANGUAGE sql STABLE AS $func$
    SELECT 1
    FROM compras.requerimiento_reclamo_prestacional
    WHERE id_requerimiento = p_requerimiento;
$func$;

CREATE OR REPLACE FUNCTION compras.buscar_orden_para_edicion(
    p_requerimiento integer
)
RETURNS SETOF integer
LANGUAGE sql STABLE AS $func$
    SELECT 1
    FROM compras.orden_compra
    WHERE id_requerimiento = p_requerimiento;
$func$;

CREATE OR REPLACE FUNCTION compras.bloquear_requerimiento_y_detalles(
    p_requerimiento integer
)
RETURNS void
LANGUAGE plpgsql VOLATILE AS $func$
BEGIN
    PERFORM compras.bloquear_requerimiento_reclamo_prestacional(p_requerimiento);
    PERFORM 1
    FROM autorizaciones.reclamos_prestacionales rp
    JOIN compras.requerimiento_reclamo_prestacional rr ON rr.id_reclamo_prestacional = rp.id
    WHERE rr.id_requerimiento = p_requerimiento
    ORDER BY rp.id
    FOR UPDATE OF rp;
    PERFORM 1
    FROM compras.requerimiento_reclamo_prestacional
    WHERE id_requerimiento = p_requerimiento
    FOR UPDATE;
    PERFORM 1
    FROM compras.requerimiento
    WHERE id_requerimiento = p_requerimiento
    FOR UPDATE;
    PERFORM 1
    FROM compras.requerimiento_detalle
    WHERE id_requerimiento = p_requerimiento
    AND baja_fecha IS NULL
    ORDER BY id_detalle
    FOR UPDATE;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_historial_reasignacion(
    p_requerimiento integer,
    p_cuil_anterior varchar,
    p_integrante_anterior integer,
    p_cuil_nuevo varchar,
    p_integrante_nuevo integer,
    p_usuario varchar
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
BEGIN
    INSERT INTO compras.requerimiento_afiliado_historial (id_requerimiento,
        afiliado_cuil_titular_anterior, afiliado_int_anterior, afiliado_cuil_titular_nuevo,
        afiliado_int_nuevo, modi_usr, modi_fecha)
    VALUES (p_requerimiento, p_cuil_anterior, p_integrante_anterior, p_cuil_nuevo,
        p_integrante_nuevo, p_usuario, now());
    RETURN FOUND::integer;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.tiene_asociaciones_afiliado(
    p_requerimiento integer
)
RETURNS boolean
LANGUAGE sql STABLE AS $func$
    SELECT EXISTS (SELECT 1 FROM compras.buscar_vinculo_rp_para_edicion(p_requerimiento))
        OR EXISTS (SELECT 1 FROM compras.buscar_orden_para_edicion(p_requerimiento));
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_concepto_automatico(
    p_requerimiento integer,
    p_tipo_item varchar,
    p_prestacion integer,
    p_tipo_nomenclador integer,
    p_codigo varchar,
    p_descripcion varchar,
    p_cantidad integer,
    p_tipo_prestacion integer,
    p_usuario varchar
)
RETURNS SETOF integer
LANGUAGE sql VOLATILE AS $func$
    INSERT INTO compras.requerimiento_detalle (id_requerimiento, tipo_item, id_prestacion,
        id_tipo_nomenclador, codigo_nomenclador, descripcion_nomenclador, cantidad,
        id_tipo_prestacion, alta_usr)
    VALUES (p_requerimiento, p_tipo_item, p_prestacion, p_tipo_nomenclador, p_codigo, p_descripcion,
        p_cantidad, p_tipo_prestacion, p_usuario)
    RETURNING id_detalle;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_total_detalle(
    p_total numeric,
    p_usuario varchar,
    p_requerimiento integer,
    p_detalle integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_detalle
    SET precio_total_estimado = p_total, modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND id_detalle = p_detalle
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_importes_detalle(
    p_unitario numeric,
    p_total numeric,
    p_prestador integer,
    p_usuario varchar,
    p_requerimiento integer,
    p_detalle integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_detalle
    SET precio_unitario_estimado = p_unitario, precio_total_estimado = p_total,
        id_prestador = p_prestador, modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND id_detalle = p_detalle
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.bloquear_prestaciones_de_comparativas(
    p_requerimiento integer
)
RETURNS SETOF integer
LANGUAGE plpgsql VOLATILE AS $func$
BEGIN
    PERFORM 1
    FROM compras.requerimiento_comparativa
    WHERE id_requerimiento = p_requerimiento
    ORDER BY id_comparativa
    FOR UPDATE;
    RETURN QUERY
        SELECT cd.id_prestacion
        FROM compras.requerimiento_comparativa_detalle cd
        JOIN compras.requerimiento_comparativa c ON c.id_comparativa = cd.id_comparativa
        WHERE c.id_requerimiento = p_requerimiento
        ORDER BY cd.id_detalle
        FOR UPDATE OF cd;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_referencia_en_comparativas(
    p_destino integer,
    p_usuario varchar,
    p_requerimiento integer,
    p_origen integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_comparativa_detalle AS cd
    SET id_prestacion = p_destino, modi_fecha = now(), modi_usr = p_usuario
    FROM compras.requerimiento_comparativa AS c
    WHERE c.id_comparativa = cd.id_comparativa
      AND c.id_requerimiento = p_requerimiento
      AND cd.id_prestacion = p_origen
      AND cd.id_prestacion IS DISTINCT FROM p_destino;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.prestador_para_correccion(
    p_prestador integer
)
RETURNS TABLE (
    id_prestador public.prestador.id_prestador%TYPE,
    cuit public.prestador.cuit%TYPE,
    baja_fecha public.prestador.baja_fecha%TYPE,
    solicitar_cotizacion public.prestador.solicitar_cotizacion%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT id_prestador, cuit, baja_fecha, solicitar_cotizacion
    FROM public.prestador
    WHERE id_prestador = p_prestador;
$func$;

CREATE OR REPLACE FUNCTION compras.rubros_prestador_para_correccion(
    p_prestador integer
)
RETURNS SETOF text
LANGUAGE sql STABLE AS $func$
    SELECT rubro::text
    FROM public.prestador_rubro
    WHERE id_prestador = p_prestador;
$func$;

CREATE OR REPLACE FUNCTION compras.quitar_adjudicacion_empresas(
    p_requerimiento integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_presupuesto
    SET empresa_adjudicada = FALSE
    WHERE id_requerimiento = p_requerimiento
      AND tipo_documento = 3
      AND empresa_adjudicada;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.marcar_cotizacion_empresa(
    p_documento integer,
    p_requerimiento integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_presupuesto
    SET empresa_adjudicada = TRUE
    WHERE id_requerimiento_presupuesto = p_documento
      AND id_requerimiento = p_requerimiento
      AND tipo_documento = 3
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.auditar_edicion_requerimiento(
    p_usuario varchar,
    p_requerimiento integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento
    SET modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_documento_requerimiento(
    p_requerimiento integer,
    p_tipo_documento integer,
    p_fecha date,
    p_receta varchar,
    p_prestador integer,
    p_cuit varchar,
    p_sucursal varchar,
    p_descripcion varchar,
    p_grupo bigint,
    p_carpeta bigint,
    p_archivo bigint,
    p_uuid varchar,
    p_nombre_original varchar,
    p_nombre_persistido varchar,
    p_titulo varchar,
    p_usuario varchar
)
RETURNS SETOF integer
LANGUAGE sql VOLATILE AS $func$
    INSERT INTO compras.requerimiento_presupuesto (id_requerimiento, tipo_documento,
        fecha_documento, numero_receta, id_prestador, empresa_cuit, empresa_sucursal,
        descripcion_empresa, dl_group_id, dl_folder_id, dl_file_entry_id, dl_file_uuid,
        nombre_original, nombre_persistido, titulo, alta_usr)
    VALUES (p_requerimiento, p_tipo_documento, p_fecha, p_receta, p_prestador, p_cuit, p_sucursal,
        p_descripcion, p_grupo, p_carpeta, p_archivo, p_uuid, p_nombre_original,
        p_nombre_persistido, p_titulo, p_usuario)
    RETURNING id_requerimiento_presupuesto;
$func$;

CREATE OR REPLACE FUNCTION compras.bloquear_estado_prestador_cotizacion(
    p_requerimiento integer,
    p_prestador integer
)
RETURNS SETOF text
LANGUAGE sql VOLATILE AS $func$
    SELECT estado_envio::text
    FROM compras.requerimiento_cotizacion_prestador
    WHERE id_requerimiento = p_requerimiento
    AND id_prestador = p_prestador
    FOR UPDATE;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_estado_prestador_cotizacion(
    p_estado_nuevo varchar,
    p_usuario varchar,
    p_requerimiento integer,
    p_prestador integer,
    p_estado_anterior varchar
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_cotizacion_prestador
    SET estado_envio = p_estado_nuevo, modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND id_prestador = p_prestador
      AND estado_envio = p_estado_anterior;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.reactivar_documento_requerimiento(
    p_requerimiento integer,
    p_documento integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_presupuesto
    SET baja_fecha = NULL, baja_usr = NULL
    WHERE id_requerimiento = p_requerimiento
      AND id_requerimiento_presupuesto = p_documento
      AND baja_fecha IS NOT NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.bajar_documento_requerimiento(
    p_usuario varchar,
    p_requerimiento integer,
    p_documento integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_presupuesto
    SET baja_fecha = now(), baja_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND id_requerimiento_presupuesto = p_documento
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.bajar_documento_y_adjudicacion(
    p_usuario varchar,
    p_requerimiento integer,
    p_documento integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_presupuesto
    SET baja_fecha = now(), baja_usr = p_usuario, empresa_adjudicada = FALSE
    WHERE id_requerimiento = p_requerimiento
      AND id_requerimiento_presupuesto = p_documento
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.bloquear_clave_receta(
    p_fecha date,
    p_receta varchar,
    p_requerimiento integer
)
RETURNS SETOF boolean
LANGUAGE plpgsql VOLATILE AS $func$
BEGIN
    PERFORM pg_advisory_xact_lock(hashtext('compras.orden_medica.receta'),
        hashtext(r.afiliado_cuil_titular || chr(31) || r.afiliado_int::varchar || chr(31)
            || to_char(p_fecha, 'YYYY-MM-DD') || chr(31) || p_receta))
    FROM compras.requerimiento r WHERE r.id_requerimiento = p_requerimiento;
    IF FOUND THEN
        RETURN NEXT true;
    END IF;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.buscar_receta_duplicada(
    p_requerimiento integer,
    p_tipo_documento integer,
    p_receta varchar,
    p_fecha date,
    p_estado_excluido integer
)
RETURNS SETOF integer
LANGUAGE sql STABLE AS $func$
    SELECT rp.id_requerimiento
    FROM compras.requerimiento_presupuesto rp
    JOIN compras.requerimiento r ON r.id_requerimiento = rp.id_requerimiento
    JOIN compras.requerimiento origen ON origen.id_requerimiento = p_requerimiento
    WHERE rp.tipo_documento = p_tipo_documento
    AND rp.baja_fecha IS NULL
    AND rp.numero_receta = p_receta
    AND rp.fecha_documento = p_fecha
    AND r.estado <> p_estado_excluido
    AND r.afiliado_cuil_titular = origen.afiliado_cuil_titular
    AND r.afiliado_int = origen.afiliado_int
    ORDER BY rp.id_requerimiento, rp.id_requerimiento_presupuesto
    LIMIT 1;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_empresa_documento(
    p_nombre varchar,
    p_cuit varchar,
    p_sucursal varchar,
    p_requerimiento integer,
    p_documento integer,
    p_tipo_documento integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_presupuesto
    SET descripcion_empresa = p_nombre, empresa_cuit = p_cuit, empresa_sucursal = p_sucursal
    WHERE id_requerimiento = p_requerimiento
      AND id_requerimiento_presupuesto = p_documento
      AND tipo_documento = p_tipo_documento
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.usuario_conexion_compras()
RETURNS varchar
LANGUAGE sql STABLE AS $func$
    SELECT current_user::character varying;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_observacion_interna(
    p_observacion varchar,
    p_usuario varchar,
    p_requerimiento integer,
    p_estado integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento
    SET observacion_interna = p_observacion, modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND estado = p_estado;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_estado_vigente(
    p_nuevo integer,
    p_usuario varchar,
    p_requerimiento integer,
    p_anterior integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento
    SET estado = p_nuevo, modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND estado = p_anterior
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.anular_estado_vigente(
    p_nuevo integer,
    p_usuario varchar,
    p_motivo varchar,
    p_requerimiento integer,
    p_anterior integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento
    SET estado = p_nuevo, modi_fecha = now(), modi_usr = p_usuario, motivo_baja = p_motivo,
        baja_fecha = now(), baja_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND estado = p_anterior
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_surge_vigente(
    p_surge boolean,
    p_usuario varchar,
    p_requerimiento integer,
    p_estado integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento
    SET surge = p_surge, modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND estado = p_estado
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.bajar_detalle_activo(
    p_usuario varchar,
    p_requerimiento integer,
    p_detalle integer
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_detalle
    SET baja_fecha = now(), baja_usr = p_usuario, modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND id_detalle = p_detalle
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.bloquear_sector_para_edicion(
    p_sector integer
)
RETURNS TABLE (
    descripcion compras.sector_requerimiento.descripcion%TYPE,
    requiere_afiliado compras.sector_requerimiento.requiere_afiliado%TYPE,
    activo compras.sector_requerimiento.activo%TYPE,
    baja_fecha compras.sector_requerimiento.baja_fecha%TYPE
)
LANGUAGE sql VOLATILE AS $func$
    SELECT descripcion, requiere_afiliado, activo, baja_fecha
    FROM compras.sector_requerimiento
    WHERE id_sector = p_sector
    FOR SHARE;
$func$;

CREATE OR REPLACE FUNCTION compras.relaciones_rp_para_edicion(
    p_requerimiento integer
)
RETURNS TABLE (
    estado compras.requerimiento_reclamo_prestacional.estado%TYPE,
    id_reclamo_prestacional compras.requerimiento_reclamo_prestacional.id_reclamo_prestacional%TYPE,
    vinculo_baja compras.requerimiento_reclamo_prestacional.baja_fecha%TYPE,
    rp_id autorizaciones.reclamos_prestacionales.id%TYPE,
    rp_baja autorizaciones.reclamos_prestacionales.baja_fecha%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT rr.estado, rr.id_reclamo_prestacional, rr.baja_fecha AS vinculo_baja,
        rp.id AS rp_id, rp.baja_fecha AS rp_baja
    FROM compras.requerimiento_reclamo_prestacional rr
    LEFT JOIN autorizaciones.reclamos_prestacionales rp ON rp.id = rr.id_reclamo_prestacional
    WHERE rr.id_requerimiento = p_requerimiento;
$func$;

CREATE OR REPLACE FUNCTION compras.bloquear_documentos_autorizacion(
    p_requerimiento integer
)
RETURNS void
LANGUAGE plpgsql VOLATILE AS $func$
BEGIN
    PERFORM 1
    FROM autorizaciones.reclamos_prestacionales_prestaciones rpp
    JOIN compras.requerimiento_reclamo_prestacional rr ON rr.id_reclamo_prestacional =
        rpp.id_reclamo_prestacional
    WHERE rr.id_requerimiento = p_requerimiento
    ORDER BY rpp::TEXT
    FOR UPDATE OF rpp;
    PERFORM 1
    FROM autorizaciones.reclamos_prestacionales_estados rpe
    JOIN compras.requerimiento_reclamo_prestacional rr ON rr.id_reclamo_prestacional =
        rpe.id_reclamo_prestacional
    WHERE rr.id_requerimiento = p_requerimiento
    ORDER BY rpe::TEXT
    FOR UPDATE OF rpe;
    PERFORM 1
    FROM compras.requerimiento_cotizacion_prestador
    WHERE id_requerimiento = p_requerimiento
    ORDER BY id_prestador
    FOR UPDATE;
    PERFORM 1
    FROM compras.requerimiento_pedido_cotizacion
    WHERE id_requerimiento = p_requerimiento
    ORDER BY id_prestador, intento
    FOR UPDATE;
    PERFORM 1
    FROM compras.requerimiento_presupuesto
    WHERE id_requerimiento = p_requerimiento
    ORDER BY id_requerimiento_presupuesto
    FOR UPDATE;
    PERFORM 1
    FROM compras.requerimiento_comparativa
    WHERE id_requerimiento = p_requerimiento
    ORDER BY id_comparativa
    FOR UPDATE;
    PERFORM 1
    FROM compras.requerimiento_comparativa_detalle cd
    JOIN compras.requerimiento_comparativa c ON c.id_comparativa = cd.id_comparativa
    WHERE c.id_requerimiento = p_requerimiento
    ORDER BY cd.id_detalle
    FOR UPDATE OF cd;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_reserva_correo_autorizacion(
    p_requerimiento integer,
    p_token varchar,
    p_usuario varchar
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
BEGIN
    INSERT INTO compras.requerimiento_autorizacion_notificacion (id_requerimiento, token,
        estado_envio, alta_fecha, alta_usr)
    VALUES (p_requerimiento, p_token, 'ENVIANDO', clock_timestamp(), p_usuario)
    ON CONFLICT (id_requerimiento) DO NOTHING;
    RETURN FOUND::integer;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.bloquear_reserva_correo_autorizacion(
    p_requerimiento integer
)
RETURNS TABLE (
    estado_envio compras.requerimiento_autorizacion_notificacion.estado_envio%TYPE,
    token compras.requerimiento_autorizacion_notificacion.token%TYPE,
    resultado_smtp compras.requerimiento_autorizacion_notificacion.resultado_smtp%TYPE
)
LANGUAGE sql VOLATILE AS $func$
    SELECT estado_envio, token, resultado_smtp
    FROM compras.requerimiento_autorizacion_notificacion
    WHERE id_requerimiento = p_requerimiento
    FOR UPDATE;
$func$;

CREATE OR REPLACE FUNCTION compras.finalizar_reserva_correo_autorizacion(
    p_estado varchar,
    p_resultado varchar,
    p_requerimiento integer,
    p_token varchar
)
RETURNS integer
LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_autorizacion_notificacion
    SET estado_envio = p_estado, resultado_smtp = p_resultado,
        fecha_resultado = clock_timestamp()
    WHERE id_requerimiento = p_requerimiento
      AND token = p_token
      AND estado_envio = 'ENVIANDO';
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

-- 20261120_03_orden_funciones.sql

CREATE OR REPLACE FUNCTION compras.orden_proveedor_emitida(p_orden integer, p_requerimiento integer)
RETURNS TABLE (
    id_prestador compras.requerimiento_presupuesto.id_prestador%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT p.id_prestador
         , p.empresa_cuit
         , p.empresa_sucursal
    FROM compras.requerimiento_presupuesto AS p
         INNER JOIN compras.orden_compra AS o ON o.id_presupuesto = p.id_requerimiento_presupuesto
                                                           AND o.id_requerimiento = p.id_requerimiento
    WHERE o.id_orden_compra = p_orden
      AND o.id_requerimiento = p_requerimiento;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_proveedor_presupuesto(
    p_presupuesto integer,
    p_requerimiento integer
)
RETURNS TABLE (
    id_prestador compras.requerimiento_presupuesto.id_prestador%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT p.id_prestador
         , p.empresa_cuit
         , p.empresa_sucursal
    FROM compras.requerimiento_presupuesto AS p
    WHERE p.id_requerimiento_presupuesto = p_presupuesto
      AND p.id_requerimiento = p_requerimiento;
$func$;

CREATE OR REPLACE FUNCTION compras.buscar_ordenes_emitidas(
    p_estado integer,
    p_orden integer,
    p_desde date,
    p_hasta date,
    p_sector integer,
    p_cantidad integer,
    p_inicio integer
)
RETURNS TABLE (
    id_orden_compra compras.orden_compra.id_orden_compra%TYPE,
    id_requerimiento compras.orden_compra.id_requerimiento%TYPE,
    alta_fecha compras.orden_compra.alta_fecha%TYPE,
    id_reclamo_prestacional compras.requerimiento_reclamo_prestacional.id_reclamo_prestacional%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE,
    descripcion_empresa compras.requerimiento_presupuesto.descripcion_empresa%TYPE,
    prestador_id_actual public.prestador.id_prestador%TYPE,
    prestador_descripcion_actual public.prestador.descripcion%TYPE,
    prestador_cuit_actual public.prestador.cuit%TYPE,
    empresa_cuit_actual informacion_afip.empresa.cuit%TYPE,
    empresa_razon_actual informacion_afip.empresa.razon_soc%TYPE,
    id_sector compras.requerimiento.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE,
    afiliado_cuil_titular compras.requerimiento.afiliado_cuil_titular%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE,
    afiliado_nombre public.afiliado.nombre%TYPE,
    afiliado_apellido public.afiliado.apellido%TYPE,
    afiliado_no_resuelto text
)
LANGUAGE sql STABLE AS $func$
    SELECT o.id_orden_compra, o.id_requerimiento, o.alta_fecha, rr.id_reclamo_prestacional,
           rp.tipo_documento, rp.empresa_cuit, rp.empresa_sucursal, rp.descripcion_empresa,
           p.id_prestador, p.descripcion, p.cuit, e.cuit, e.razon_soc,
           r.id_sector, s.descripcion, r.afiliado_cuil_titular, r.afiliado_int, a.nombre, a.apellido,
           CASE WHEN r.afiliado_cuil_titular IS NOT NULL AND a.cuil_titular IS NULL
                THEN '[AFILIADO NO RESUELTO]' END
    FROM compras.orden_compra o
    JOIN compras.requerimiento r ON r.id_requerimiento = o.id_requerimiento
    JOIN compras.sector_requerimiento s ON s.id_sector = r.id_sector
    LEFT JOIN compras.requerimiento_presupuesto rp
           ON rp.id_requerimiento_presupuesto = o.id_presupuesto AND rp.id_requerimiento = o.id_requerimiento
    LEFT JOIN public.prestador p ON p.id_prestador = rp.id_prestador
    LEFT JOIN informacion_afip.empresa e ON e.cuit = rp.empresa_cuit AND e.sucursal = rp.empresa_sucursal
    LEFT JOIN compras.requerimiento_reclamo_prestacional rr ON rr.id_requerimiento = o.id_requerimiento
    LEFT JOIN public.afiliado a ON a.cuil_titular = r.afiliado_cuil_titular AND a.inte = r.afiliado_int
    WHERE o.baja_fecha IS NULL AND r.baja_fecha IS NULL AND r.estado = p_estado
      AND (p_orden IS NULL OR o.id_orden_compra = p_orden)
      AND (p_desde IS NULL OR o.alta_fecha >= p_desde)
      AND (p_hasta IS NULL OR o.alta_fecha < p_hasta + interval '1 day')
      AND (p_sector IS NULL OR r.id_sector = p_sector)
    ORDER BY o.alta_fecha DESC, o.id_orden_compra DESC
    LIMIT p_cantidad OFFSET p_inicio;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_suministro(p_orden integer)
RETURNS TABLE (
    id_orden_compra compras.orden_compra_suministro.id_orden_compra%TYPE,
    fecha_contacto compras.orden_compra_suministro.fecha_contacto%TYPE,
    persona_contactada compras.orden_compra_suministro.persona_contactada%TYPE,
    medio_contacto compras.orden_compra_suministro.medio_contacto%TYPE,
    detalle compras.orden_compra_suministro.detalle%TYPE,
    respuesta_1 compras.orden_compra_suministro.respuesta_1%TYPE,
    respuesta_2 compras.orden_compra_suministro.respuesta_2%TYPE,
    respuesta_3 compras.orden_compra_suministro.respuesta_3%TYPE,
    respuesta_4 compras.orden_compra_suministro.respuesta_4%TYPE,
    respuesta_5 compras.orden_compra_suministro.respuesta_5%TYPE,
    recepcion_suministro compras.orden_compra_suministro.recepcion_suministro%TYPE,
    satisfaccion_entrega compras.orden_compra_suministro.satisfaccion_entrega%TYPE,
    alta_fecha compras.orden_compra_suministro.alta_fecha%TYPE,
    alta_usr compras.orden_compra_suministro.alta_usr%TYPE,
    modi_fecha compras.orden_compra_suministro.modi_fecha%TYPE,
    modi_usr compras.orden_compra_suministro.modi_usr%TYPE,
    version_edicion compras.orden_compra_suministro.version_edicion%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT id_orden_compra
         , fecha_contacto
         , persona_contactada
         , medio_contacto
         , detalle
         , respuesta_1
         , respuesta_2
         , respuesta_3
         , respuesta_4
         , respuesta_5
         , recepcion_suministro
         , satisfaccion_entrega
         , alta_fecha
         , alta_usr
         , modi_fecha
         , modi_usr
         , version_edicion
    FROM compras.orden_compra_suministro
    WHERE id_orden_compra = p_orden;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_por_requerimiento(p_requerimiento integer, p_tipo_presupuesto integer)
RETURNS TABLE (
    id_orden_compra compras.orden_compra.id_orden_compra%TYPE,
    id_requerimiento compras.orden_compra.id_requerimiento%TYPE,
    alta_fecha compras.orden_compra.alta_fecha%TYPE,
    alta_usr compras.orden_compra.alta_usr%TYPE,
    modi_fecha compras.orden_compra.modi_fecha%TYPE,
    modi_usr compras.orden_compra.modi_usr%TYPE,
    version_edicion compras.orden_compra.version_edicion%TYPE,
    fecha_emision compras.orden_compra.fecha_emision%TYPE,
    fecha_estimada_entrega compras.orden_compra.fecha_estimada_entrega%TYPE,
    condicion compras.orden_compra.condicion%TYPE,
    forma_pago compras.orden_compra.forma_pago%TYPE,
    plazo_pago compras.orden_compra.plazo_pago%TYPE,
    entrega compras.orden_compra.entrega%TYPE,
    plazo_entrega compras.requerimiento_comparativa.plazo_entrega%TYPE,
    observaciones compras.orden_compra.observaciones%TYPE,
    iva compras.orden_compra.iva%TYPE,
    iibb compras.orden_compra.iibb%TYPE,
    solicitante compras.requerimiento.alta_usr%TYPE,
    id_reclamo_prestacional compras.requerimiento_reclamo_prestacional.id_reclamo_prestacional%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    id_prestador compras.requerimiento_presupuesto.id_prestador%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE,
    descripcion_empresa compras.requerimiento_presupuesto.descripcion_empresa%TYPE,
    prestador_id_actual public.prestador.id_prestador%TYPE,
    prestador_descripcion_actual public.prestador.descripcion%TYPE,
    prestador_cuit_actual public.prestador.cuit%TYPE,
    empresa_cuit_actual informacion_afip.empresa.cuit%TYPE,
    empresa_razon_actual informacion_afip.empresa.razon_soc%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT o.id_orden_compra
         , o.id_requerimiento
         , o.alta_fecha
         , o.alta_usr
         , o.modi_fecha
         , o.modi_usr
         , o.version_edicion
         , o.fecha_emision
         , o.fecha_estimada_entrega
         , o.condicion
         , o.forma_pago
         , o.plazo_pago
         , o.entrega
         , c.plazo_entrega
         , o.observaciones
         , o.iva
         , o.iibb
         , r.alta_usr AS solicitante
         , rr.id_reclamo_prestacional
         , rp.tipo_documento
         , rp.id_prestador
         , rp.empresa_cuit
         , rp.empresa_sucursal
         , rp.descripcion_empresa
         , p.id_prestador AS prestador_id_actual
         , p.descripcion AS prestador_descripcion_actual
         , p.cuit AS prestador_cuit_actual
         , e.cuit AS empresa_cuit_actual
         , e.razon_soc AS empresa_razon_actual
    FROM compras.orden_compra AS o
         INNER JOIN compras.requerimiento AS r ON r.id_requerimiento = o.id_requerimiento
         LEFT JOIN compras.requerimiento_presupuesto AS rp ON rp.id_requerimiento_presupuesto = o.id_presupuesto
                                                          AND rp.id_requerimiento = o.id_requerimiento
         LEFT JOIN public.prestador AS p ON p.id_prestador = rp.id_prestador
         LEFT JOIN informacion_afip.empresa AS e ON e.cuit = rp.empresa_cuit
                                                AND e.sucursal = rp.empresa_sucursal
         LEFT JOIN compras.requerimiento_comparativa AS c ON c.id_requerimiento = rp.id_requerimiento
                                                         AND c.id_prestador = rp.id_prestador
                                                         AND rp.tipo_documento = p_tipo_presupuesto
         LEFT JOIN compras.requerimiento_reclamo_prestacional AS rr ON rr.id_requerimiento = o.id_requerimiento
    WHERE o.id_requerimiento = p_requerimiento AND o.baja_fecha IS NULL;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_fechas_documento(p_requerimiento integer, p_tipo integer)
RETURNS TABLE (
    fecha_documento compras.requerimiento_presupuesto.fecha_documento%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT fecha_documento
    FROM compras.requerimiento_presupuesto
    WHERE id_requerimiento = p_requerimiento
      AND tipo_documento = p_tipo
      AND baja_fecha IS NULL;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_detalles(p_orden integer)
RETURNS TABLE (
    id_requerimiento_detalle compras.orden_compra_detalle.id_requerimiento_detalle%TYPE,
    cantidad compras.orden_compra_detalle.cantidad%TYPE,
    precio_unitario compras.orden_compra_detalle.precio_unitario%TYPE,
    tipo_item compras.requerimiento_detalle.tipo_item%TYPE,
    observaciones compras.requerimiento_detalle.observaciones%TYPE,
    nomenclador_id_actual autorizaciones.nomenclador.id_prestacion%TYPE,
    nomenclador_codigo_actual autorizaciones.nomenclador.codigo%TYPE,
    nomenclador_descripcion_actual autorizaciones.nomenclador.descripcion%TYPE,
    medicamento_id_actual public.medicamentos.id_medicamento%TYPE,
    medicamento_troquel_actual public.medicamentos.troquel%TYPE,
    medicamento_nombre_actual public.medicamentos.nombre%TYPE,
    medicamento_presentacion_actual public.medicamentos.presentacion%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT od.id_requerimiento_detalle
         , od.cantidad
         , od.precio_unitario
         , d.tipo_item
         , d.observaciones
         , n.id_prestacion AS nomenclador_id_actual
         , n.codigo AS nomenclador_codigo_actual
         , CASE WHEN n.id_prestacion IS NOT NULL
                THEN COALESCE(NULLIF(btrim(d.descripcion_nomenclador), ''), n.descripcion)
           END AS nomenclador_descripcion_actual
         , m.id_medicamento AS medicamento_id_actual
         , m.troquel AS medicamento_troquel_actual
         , m.nombre AS medicamento_nombre_actual
         , m.presentacion AS medicamento_presentacion_actual
    FROM compras.orden_compra_detalle AS od
         INNER JOIN compras.orden_compra AS o ON o.id_orden_compra = od.id_orden_compra
         INNER JOIN compras.requerimiento_detalle AS d ON d.id_detalle = od.id_requerimiento_detalle
                                                      AND d.id_requerimiento = o.id_requerimiento
         LEFT JOIN autorizaciones.nomenclador AS n ON n.id_prestacion = d.id_prestacion
         LEFT JOIN public.medicamentos AS m ON m.id_medicamento = d.id_medicamento
    WHERE od.id_orden_compra = p_orden
    ORDER BY od.orden;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_descripciones_prestaciones(
    p_requerimiento integer, p_orden integer DEFAULT NULL
)
RETURNS TABLE (id_detalle integer, descripcion varchar)
LANGUAGE sql STABLE AS $func$
    SELECT d.id_detalle, COALESCE(NULLIF(btrim(d.descripcion_nomenclador), ''), n.descripcion)::varchar
    FROM compras.requerimiento_detalle AS d
         INNER JOIN autorizaciones.nomenclador AS n ON n.id_prestacion = d.id_prestacion
    WHERE d.id_requerimiento = p_requerimiento
      AND d.tipo_item = 'NOMENCLADOR'
      AND d.baja_fecha IS NULL
      AND (p_orden IS NULL OR EXISTS (
          SELECT 1
          FROM compras.orden_compra AS o
               JOIN compras.orden_compra_detalle AS od ON od.id_orden_compra = o.id_orden_compra
          WHERE o.id_orden_compra = p_orden AND o.id_requerimiento = d.id_requerimiento
            AND od.id_requerimiento_detalle = d.id_detalle
      ));
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_descripcion_prestacion_orden(
    p_orden integer, p_detalle integer, p_descripcion varchar, p_usuario varchar
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_detalle AS d
    SET descripcion_nomenclador = btrim(p_descripcion), modi_fecha = now(), modi_usr = p_usuario
    FROM compras.orden_compra AS o
         JOIN compras.orden_compra_detalle AS od ON od.id_orden_compra = o.id_orden_compra
    WHERE o.id_orden_compra = p_orden AND d.id_requerimiento = o.id_requerimiento
      AND od.id_requerimiento_detalle = p_detalle AND d.id_detalle = p_detalle
      AND d.tipo_item = 'NOMENCLADOR' AND d.baja_fecha IS NULL
      AND EXISTS (SELECT 1 FROM autorizaciones.nomenclador AS n WHERE n.id_prestacion = d.id_prestacion)
      AND NULLIF(btrim(p_descripcion), '') IS NOT NULL
      AND NULLIF(btrim(p_usuario), '') IS NOT NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.bloquear_filas_orden(p_requerimiento integer)
RETURNS void LANGUAGE plpgsql VOLATILE AS $func$
BEGIN
    PERFORM rp.id
    FROM autorizaciones.reclamos_prestacionales AS rp
         INNER JOIN compras.requerimiento_reclamo_prestacional AS rr ON rr.id_reclamo_prestacional = rp.id
    WHERE rr.id_requerimiento = p_requerimiento
    ORDER BY rp.id
    FOR UPDATE OF rp;
    PERFORM id_requerimiento
    FROM compras.requerimiento_reclamo_prestacional
    WHERE id_requerimiento = p_requerimiento
    FOR UPDATE;
    PERFORM id_requerimiento
    FROM compras.requerimiento
    WHERE id_requerimiento = p_requerimiento
    FOR UPDATE;
    PERFORM id_detalle
    FROM compras.requerimiento_detalle
    WHERE id_requerimiento = p_requerimiento
      AND baja_fecha IS NULL
    ORDER BY id_detalle
    FOR UPDATE;
    PERFORM id_requerimiento_presupuesto
    FROM compras.requerimiento_presupuesto
    WHERE id_requerimiento = p_requerimiento
    ORDER BY id_requerimiento_presupuesto
    FOR UPDATE;
    PERFORM id_comparativa
    FROM compras.requerimiento_comparativa
    WHERE id_requerimiento = p_requerimiento
    ORDER BY id_comparativa
    FOR UPDATE;
    PERFORM cd.id_detalle
    FROM compras.requerimiento_comparativa_detalle AS cd
         INNER JOIN compras.requerimiento_comparativa AS c ON c.id_comparativa = cd.id_comparativa
    WHERE c.id_requerimiento = p_requerimiento
    ORDER BY cd.id_detalle
    FOR UPDATE OF cd;
    PERFORM id_orden_compra
    FROM compras.orden_compra
    WHERE id_requerimiento = p_requerimiento
    FOR UPDATE;
    PERFORM od.id_orden_compra
    FROM compras.orden_compra_detalle AS od
         INNER JOIN compras.orden_compra AS o ON o.id_orden_compra = od.id_orden_compra
    WHERE o.id_requerimiento = p_requerimiento
    ORDER BY od.orden
    FOR UPDATE OF od;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_bloquear_sector(p_sector integer)
RETURNS TABLE (
    activo compras.sector_requerimiento.activo%TYPE,
    baja_fecha compras.sector_requerimiento.baja_fecha%TYPE
)
LANGUAGE sql VOLATILE AS $func$
    SELECT activo
         , baja_fecha
    FROM compras.sector_requerimiento
    WHERE id_sector = p_sector
    FOR SHARE;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_relacion_rp(p_requerimiento integer)
RETURNS TABLE (
    estado compras.requerimiento_reclamo_prestacional.estado%TYPE,
    id_reclamo_prestacional compras.requerimiento_reclamo_prestacional.id_reclamo_prestacional%TYPE,
    rp_id autorizaciones.reclamos_prestacionales.id%TYPE,
    baja_fecha autorizaciones.reclamos_prestacionales.baja_fecha%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT rr.estado
         , rr.id_reclamo_prestacional
         , rp.id AS rp_id
         , rp.baja_fecha
    FROM compras.requerimiento_reclamo_prestacional AS rr
         LEFT JOIN autorizaciones.reclamos_prestacionales AS rp ON rp.id = rr.id_reclamo_prestacional
    WHERE rr.id_requerimiento = p_requerimiento;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_requerimiento_origen(p_orden integer)
RETURNS SETOF compras.requerimiento_presupuesto.id_requerimiento%TYPE
LANGUAGE sql STABLE AS $func$
    SELECT p.id_requerimiento
    FROM compras.orden_compra AS o
         INNER JOIN compras.requerimiento_presupuesto AS p ON p.id_requerimiento_presupuesto = o.id_presupuesto
    WHERE o.id_orden_compra = p_orden;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_presupuesto_origen(p_orden integer)
RETURNS SETOF compras.orden_compra.id_presupuesto%TYPE
LANGUAGE sql STABLE AS $func$
    SELECT id_presupuesto
    FROM compras.orden_compra
    WHERE id_orden_compra = p_orden;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_fecha_actual()
RETURNS date
LANGUAGE sql STABLE AS $func$
    SELECT CURRENT_DATE;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_orden_comercial(
    p_condicion text,
    p_forma_pago text,
    p_plazo_pago text,
    p_entrega text,
    p_observaciones text,
    p_usuario text,
    p_orden integer,
    p_requerimiento integer,
    p_version integer
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.orden_compra
    SET condicion = p_condicion
      , forma_pago = p_forma_pago
      , plazo_pago = p_plazo_pago
      , entrega = p_entrega
      , observaciones = p_observaciones
      , modi_fecha = now()
      , modi_usr = p_usuario
      , version_edicion = version_edicion + 1
    WHERE id_orden_compra = p_orden
      AND id_requerimiento = p_requerimiento
      AND version_edicion = p_version;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_orden_calificacion(
    p_calificacion text,
    p_usuario text,
    p_orden integer
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    INSERT INTO compras.orden_compra_seguimiento (calificacion_proveedor
                                                              , alta_usr
                                                              , id_orden_compra)
    VALUES (p_calificacion, p_usuario, p_orden)
    ON CONFLICT (id_orden_compra) DO NOTHING;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_orden_calificacion(
    p_calificacion text,
    p_usuario text,
    p_orden integer,
    p_version integer
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.orden_compra_seguimiento
    SET calificacion_proveedor = p_calificacion
      , modi_usr = p_usuario
      , modi_fecha = now()
      , version_edicion = version_edicion + 1
    WHERE id_orden_compra = p_orden
      AND version_edicion = p_version;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_orden_suministro(
    p_orden integer,
    p_fecha date,
    p_persona text,
    p_medio text,
    p_detalle text,
    p_respuesta_1 text,
    p_respuesta_2 text,
    p_respuesta_3 text,
    p_respuesta_4 text,
    p_respuesta_5 text,
    p_recepcion text,
    p_satisfaccion text,
    p_usuario text
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    INSERT INTO compras.orden_compra_suministro (id_orden_compra
                                                             , fecha_contacto
                                                             , persona_contactada
                                                             , medio_contacto
                                                             , detalle
                                                             , respuesta_1
                                                             , respuesta_2
                                                             , respuesta_3
                                                             , respuesta_4
                                                             , respuesta_5
                                                             , recepcion_suministro
                                                             , satisfaccion_entrega
                                                             , alta_usr
                                                             , version_edicion)
    VALUES (p_orden, p_fecha, p_persona, p_medio, p_detalle, p_respuesta_1, p_respuesta_2, p_respuesta_3, p_respuesta_4, p_respuesta_5, p_recepcion, p_satisfaccion, p_usuario, 1);
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_orden_suministro(
    p_fecha date,
    p_persona text,
    p_medio text,
    p_detalle text,
    p_respuesta_1 text,
    p_respuesta_2 text,
    p_respuesta_3 text,
    p_respuesta_4 text,
    p_respuesta_5 text,
    p_recepcion text,
    p_satisfaccion text,
    p_usuario text,
    p_orden integer,
    p_version integer
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.orden_compra_suministro
    SET fecha_contacto = p_fecha
      , persona_contactada = p_persona
      , medio_contacto = p_medio
      , detalle = p_detalle
      , respuesta_1 = p_respuesta_1
      , respuesta_2 = p_respuesta_2
      , respuesta_3 = p_respuesta_3
      , respuesta_4 = p_respuesta_4
      , respuesta_5 = p_respuesta_5
      , recepcion_suministro = p_recepcion
      , satisfaccion_entrega = p_satisfaccion
      , modi_fecha = now()
      , modi_usr = p_usuario
      , version_edicion = version_edicion + 1
    WHERE id_orden_compra = p_orden
      AND version_edicion = p_version;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.completar_orden_precio(
    p_precio numeric,
    p_orden integer,
    p_detalle integer
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.orden_compra_detalle
    SET precio_unitario = p_precio
    WHERE id_orden_compra = p_orden
      AND id_requerimiento_detalle = p_detalle
      AND precio_unitario IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.confirmar_estado_desde_orden(
    p_estado_nuevo integer,
    p_usuario text,
    p_requerimiento integer,
    p_estado_esperado integer
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento
    SET estado = p_estado_nuevo
      , modi_fecha = now()
      , modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento
      AND estado = p_estado_esperado
      AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_orden_cabecera(
    p_requerimiento integer,
    p_presupuesto integer,
    p_usuario text,
    p_emision date,
    p_condicion text,
    p_forma_pago text,
    p_plazo_pago text,
    p_entrega text,
    p_observaciones text,
    p_iva numeric,
    p_iibb numeric,
    p_fecha_entrega date
)
RETURNS SETOF integer
LANGUAGE sql VOLATILE AS $func$
    INSERT INTO compras.orden_compra (id_requerimiento
                                                  , id_presupuesto
                                                  , alta_usr
                                                  , fecha_emision
                                                  , condicion
                                                  , forma_pago
                                                  , plazo_pago
                                                  , entrega
                                                  , observaciones
                                                  , iva
                                                  , iibb
                                                  , fecha_estimada_entrega)
    VALUES (p_requerimiento, p_presupuesto, p_usuario, p_emision, p_condicion, p_forma_pago, p_plazo_pago, p_entrega, p_observaciones, p_iva, p_iibb, p_fecha_entrega)
    RETURNING id_orden_compra;
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_orden_detalle(
    p_orden integer,
    p_posicion integer,
    p_detalle integer,
    p_cantidad integer,
    p_precio numeric
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    INSERT INTO compras.orden_compra_detalle (id_orden_compra
                                                          , orden
                                                          , id_requerimiento_detalle
                                                          , cantidad
                                                          , precio_unitario)
    VALUES (p_orden, p_posicion, p_detalle, p_cantidad, p_precio);
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_seguimiento(p_orden integer)
RETURNS TABLE (
    id_orden_compra compras.orden_compra_seguimiento.id_orden_compra%TYPE,
    calificacion_proveedor compras.orden_compra_seguimiento.calificacion_proveedor%TYPE,
    observaciones_proveedor compras.orden_compra_seguimiento.observaciones_proveedor%TYPE,
    factura_ingresada compras.orden_compra_seguimiento.factura_ingresada%TYPE,
    numero_factura compras.orden_compra_seguimiento.numero_factura%TYPE,
    fecha_factura compras.orden_compra_seguimiento.fecha_factura%TYPE,
    estado_liquidacion compras.orden_compra_seguimiento.estado_liquidacion%TYPE,
    liquidacion_auditada compras.orden_compra_seguimiento.liquidacion_auditada%TYPE,
    estado_pago compras.orden_compra_seguimiento.estado_pago%TYPE,
    id_liquidacion compras.orden_compra_seguimiento.id_liquidacion%TYPE,
    id_orden_pago compras.orden_compra_seguimiento.id_orden_pago%TYPE,
    version_edicion compras.orden_compra_seguimiento.version_edicion%TYPE,
    alta_fecha compras.orden_compra_seguimiento.alta_fecha%TYPE,
    alta_usr compras.orden_compra_seguimiento.alta_usr%TYPE,
    modi_fecha compras.orden_compra_seguimiento.modi_fecha%TYPE,
    modi_usr compras.orden_compra_seguimiento.modi_usr%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT id_orden_compra
         , calificacion_proveedor
         , observaciones_proveedor
         , factura_ingresada
         , numero_factura
         , fecha_factura
         , estado_liquidacion
         , liquidacion_auditada
         , estado_pago
         , id_liquidacion
         , id_orden_pago
         , version_edicion
         , alta_fecha
         , alta_usr
         , modi_fecha
         , modi_usr
    FROM compras.orden_compra_seguimiento
    WHERE id_orden_compra = p_orden;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_requerimiento_estado(p_requerimiento integer)
RETURNS TABLE (
    id_requerimiento compras.requerimiento.id_requerimiento%TYPE,
    estado compras.requerimiento.estado%TYPE,
    id_sector compras.requerimiento.id_sector%TYPE,
    baja_fecha compras.requerimiento.baja_fecha%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT id_requerimiento
         , estado
         , id_sector
         , baja_fecha
    FROM compras.requerimiento
    WHERE id_requerimiento = p_requerimiento;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_fecha_entrega(p_requerimiento integer)
RETURNS TABLE (
    id_orden_compra compras.orden_compra.id_orden_compra%TYPE,
    id_requerimiento compras.orden_compra.id_requerimiento%TYPE,
    fecha_estimada_entrega compras.orden_compra.fecha_estimada_entrega%TYPE,
    version_edicion compras.orden_compra.version_edicion%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT id_orden_compra
         , id_requerimiento
         , fecha_estimada_entrega
         , version_edicion
    FROM compras.orden_compra
    WHERE id_requerimiento = p_requerimiento AND baja_fecha IS NULL;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_orden_fecha_entrega(
    p_fecha date,
    p_usuario text,
    p_orden integer,
    p_requerimiento integer,
    p_version integer
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.orden_compra
    SET fecha_estimada_entrega = p_fecha
      , modi_fecha = now()
      , modi_usr = p_usuario
      , version_edicion = version_edicion + 1
    WHERE id_orden_compra = p_orden
      AND id_requerimiento = p_requerimiento
      AND version_edicion = p_version;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.insertar_orden_seguimiento(
    p_orden integer,
    p_calificacion text,
    p_observaciones text,
    p_ingresada text,
    p_numero_factura text,
    p_fecha date,
    p_estado_liquidacion text,
    p_auditada boolean,
    p_estado_pago text,
    p_liquidacion integer,
    p_pago integer,
    p_usuario text
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    INSERT INTO compras.orden_compra_seguimiento (id_orden_compra
                                                              , calificacion_proveedor
                                                              , observaciones_proveedor
                                                              , factura_ingresada
                                                              , numero_factura
                                                              , fecha_factura
                                                              , estado_liquidacion
                                                              , liquidacion_auditada
                                                              , estado_pago
                                                              , id_liquidacion
                                                              , id_orden_pago
                                                              , alta_usr
                                                              , version_edicion)
    VALUES (p_orden, p_calificacion, p_observaciones, p_ingresada, p_numero_factura, p_fecha, p_estado_liquidacion, p_auditada, p_estado_pago, p_liquidacion, p_pago, p_usuario, 1);
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_orden_seguimiento(
    p_calificacion text,
    p_observaciones text,
    p_ingresada text,
    p_numero_factura text,
    p_fecha date,
    p_estado_liquidacion text,
    p_auditada boolean,
    p_estado_pago text,
    p_liquidacion integer,
    p_pago integer,
    p_usuario text,
    p_orden integer,
    p_version integer
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.orden_compra_seguimiento
    SET calificacion_proveedor = p_calificacion
      , observaciones_proveedor = p_observaciones
      , factura_ingresada = p_ingresada
      , numero_factura = p_numero_factura
      , fecha_factura = p_fecha
      , estado_liquidacion = p_estado_liquidacion
      , liquidacion_auditada = p_auditada
      , estado_pago = p_estado_pago
      , id_liquidacion = p_liquidacion
      , id_orden_pago = p_pago
      , modi_fecha = now()
      , modi_usr = p_usuario
      , version_edicion = version_edicion + 1
    WHERE id_orden_compra = p_orden
      AND version_edicion = p_version;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

-- Facturacion de la orden

CREATE OR REPLACE FUNCTION compras.orden_cabecera_factura(p_orden integer, p_rp integer)
RETURNS TABLE (
    ingresada boolean
)
LANGUAGE plpgsql STABLE AS $func$
#variable_conflict use_column
BEGIN
    RETURN QUERY
    WITH vinculo AS (
        SELECT o.id_requerimiento, rr.id_requerimiento AS req_vinculado,
               rr.id_reclamo_prestacional, rr.estado, rr.baja_fecha,
               rp.id AS id_rp, rp.baja_fecha AS baja_rp
        FROM (VALUES (p_orden)) AS buscada(id_orden)
        LEFT JOIN compras.orden_compra o ON o.id_orden_compra = buscada.id_orden
        LEFT JOIN compras.requerimiento_reclamo_prestacional rr ON rr.id_requerimiento = o.id_requerimiento
        LEFT JOIN autorizaciones.reclamos_prestacionales rp ON rp.id = rr.id_reclamo_prestacional
    ), evaluacion AS (
        SELECT DISTINCT r.rp_id_estado AS estado, r.rp_evaluacion AS resolucion
        FROM vinculo v
        CROSS JOIN LATERAL autorizaciones.reclamoprestaciones_by_id(v.id_rp) r
        WHERE v.estado = 'VINCULADO' AND v.baja_fecha IS NULL AND v.baja_rp IS NULL
          AND v.id_rp = p_rp AND p_rp > 0 AND r.rp_id_reclamo = v.id_rp
    )
    SELECT CASE
               WHEN v.id_requerimiento IS NULL THEN NULL
               WHEN v.req_vinculado IS NULL OR v.estado = 'BAJA'
                    OR v.baja_fecha IS NOT NULL OR v.baja_rp IS NOT NULL
                    OR (v.estado = 'RESERVADO' AND v.id_reclamo_prestacional IS NULL) THEN FALSE
               ELSE (SELECT bool_and(e.estado = 3 AND COALESCE(e.resolucion, '') = 'AUTORIZADO')
                     FROM evaluacion e HAVING count(*) = 1)
           END
    FROM vinculo v;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_cuit_facturacion(
    p_orden integer,
    p_cuit varchar,
    p_tipo_empresa integer
)
RETURNS varchar LANGUAGE plpgsql STABLE AS $func$
BEGIN
    IF p_cuit IS NOT NULL THEN
        RETURN p_cuit;
    END IF;
    RETURN (
        SELECT replace(btrim(pp.empresa_cuit), '-', '')
        FROM compras.orden_compra o
        JOIN compras.requerimiento_presupuesto pp
          ON pp.id_requerimiento_presupuesto = o.id_presupuesto AND pp.id_requerimiento = o.id_requerimiento
        WHERE o.id_orden_compra = p_orden AND pp.tipo_documento = p_tipo_empresa
          AND replace(btrim(pp.empresa_cuit), '-', '') ~ '^[0-9]{11}$'
    );
END;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_facturas_prestaciones(
    p_orden integer,
    p_rp integer,
    p_cuit varchar
)
RETURNS TABLE (
    tipo text,
    letra text,
    sucursal text,
    numero text,
    fechas date[]
)
LANGUAGE plpgsql STABLE AS $func$
#variable_conflict use_column
BEGIN
    IF p_cuit IS NULL THEN
        RETURN;
    END IF;
    RETURN QUERY
    WITH lineas AS (
        SELECT DISTINCT btrim(r.pr_comprobante_tipo) AS tipo,
               CASE WHEN n.numero IS NOT NULL THEN NULLIF(btrim(r.pr_comprobante_letra), '') END AS letra,
               CASE WHEN n.numero IS NOT NULL THEN NULLIF(btrim(r.pr_comprobante_sucursal::text), '') END AS sucursal,
               n.numero, r.pr_comprobante_fecha::date AS fecha
        FROM autorizaciones.reclamos_prestacionales_prestaciones_by_id_reclamo(p_rp) r
        CROSS JOIN LATERAL (
            SELECT CASE WHEN ltrim(btrim(r.pr_comprobante_nro), '0') <> ''
                        THEN btrim(r.pr_comprobante_nro) END AS numero
        ) n
        WHERE r.pr_id_reclamo_prestacional = p_rp AND r.pr_baja_fecha IS NULL
          AND r.pr_comprobante_tipo IN ('FCP', 'FCE')
          AND replace(btrim(r.pr_comprobante_cuit), '-', '') = p_cuit
          AND (n.numero IS NOT NULL OR r.pr_comprobante_fecha IS NOT NULL)
          AND EXISTS (
              SELECT 1
              FROM compras.orden_compra_detalle od
              JOIN compras.requerimiento_detalle d ON d.id_detalle = od.id_requerimiento_detalle
              WHERE od.id_orden_compra = p_orden AND od.cantidad > 0
                AND ((d.id_prestacion > 0 AND d.id_prestacion = r.pr_id_prestacion)
                     OR (COALESCE(d.id_prestacion, 0) = 0 AND d.id_medicamento > 0
                         AND d.id_medicamento = r.pr_id_medicamento))
          )
    ), identificadas AS (
        SELECT l.*,
               CASE WHEN sucursal ~ '^[0-9]+$' THEN ltrim(sucursal, '0') ELSE sucursal END AS clave_sucursal,
               CASE WHEN numero ~ '^[0-9]+$' THEN ltrim(numero, '0') ELSE numero END AS clave_numero,
               CASE WHEN numero IS NULL THEN fecha END AS fecha_sin_numero
        FROM lineas l
    ), facturas AS (
        SELECT tipo, letra, first_value(sucursal) OVER misma AS sucursal,
               first_value(numero) OVER misma AS numero, fecha, fecha_sin_numero
        FROM identificadas
        WINDOW misma AS (PARTITION BY tipo, letra, clave_sucursal, clave_numero, fecha_sin_numero
                         ORDER BY length(numero) DESC, length(sucursal) DESC, numero, sucursal)
    )
    SELECT tipo, letra, sucursal, numero, array_agg(DISTINCT fecha ORDER BY fecha) FILTER (WHERE fecha IS NOT NULL)
    FROM facturas
    GROUP BY tipo, letra, sucursal, numero, fecha_sin_numero;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_detalle_facturas_rp(
    p_orden integer,
    p_rp integer,
    p_cuit varchar,
    p_tipo_empresa integer
)
RETURNS TABLE (
    ingresada boolean,
    tipo text,
    letra text,
    sucursal text,
    numero text,
    fechas date[],
    origen text
)
LANGUAGE plpgsql STABLE AS $func$
#variable_conflict use_column
BEGIN
    RETURN QUERY
    WITH cabecera AS (
        SELECT * FROM compras.orden_cabecera_factura(p_orden, p_rp)
    ), facturas AS (
        SELECT f.*
        FROM compras.orden_facturas_prestaciones(
            p_orden, p_rp, compras.orden_cuit_facturacion(p_orden, p_cuit, p_tipo_empresa)
        ) f
        WHERE EXISTS (SELECT 1 FROM cabecera WHERE ingresada)
    )
    SELECT c.ingresada, f.tipo, f.letra, f.sucursal, f.numero, f.fechas,
           CASE WHEN f.tipo IS NOT NULL THEN 'Reclamo prestacional'::text END
    FROM cabecera c
    LEFT JOIN facturas f ON TRUE
    ORDER BY f.tipo, f.letra, f.sucursal, f.numero, f.fechas;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_consulta_contable(
    p_orden integer,
    p_rp integer,
    p_cuit varchar,
    p_tipo_empresa integer
)
RETURNS TABLE (
    ingresada boolean,
    tipo text,
    letra text,
    sucursal text,
    numero text,
    fechas date[],
    id_liquidacion integer,
    id_orden_pago integer,
    total numeric,
    pagado numeric,
    fecha_transferencia date,
    origen text,
    estado integer,
    emisor_confirmado boolean
)
LANGUAGE plpgsql VOLATILE AS $func$
#variable_conflict use_column
BEGIN
    RETURN QUERY
    WITH emisor AS (
        SELECT compras.orden_cuit_facturacion(p_orden, p_cuit, p_tipo_empresa) AS cuit
    ), cabecera AS (
        SELECT * FROM compras.orden_cabecera_factura(p_orden, p_rp)
    ), facturas_rp AS (
        SELECT f.*
        FROM emisor em
        CROSS JOIN LATERAL compras.orden_facturas_prestaciones(p_orden, p_rp, em.cuit) f
        WHERE em.cuit IS NOT NULL AND EXISTS (SELECT 1 FROM cabecera WHERE ingresada)
    ), claves AS (
        -- Consulta Gral recibe un numero fiscal valido, sin relleno, y pagina 0.
        SELECT DISTINCT tipo, letra, sucursal, numero,
               ltrim(sucursal, '0') AS sucursal_fiscal, ltrim(numero, '0') AS numero_fiscal
        FROM facturas_rp
        WHERE letra ~ '^[A-Za-z]$' AND sucursal ~ '^[0-9]+$' AND numero ~ '^[0-9]+$'
          AND length(ltrim(numero, '0')) BETWEEN 1 AND 8
    ), consulta AS (
        SELECT f.tipo, f.letra, f.sucursal, f.numero, g.liquidacion,
               g.total, g.pagado, g.fecha_transferencia, op.id_orden_pago,
               (COALESCE(g.orden_pago, 0) = 0 OR op.id_orden_pago IS NOT NULL) AS conserva_pago,
               bool_or(op.id_orden_pago IS NOT NULL) OVER (
                   PARTITION BY f.tipo, f.letra, f.sucursal, f.numero, g.liquidacion
               ) AS tiene_op_vigente
        FROM claves AS f CROSS JOIN emisor AS em
        CROSS JOIN LATERAL public.buscar_comprobantes_global(
            em.cuit, f.tipo::varchar, f.letra::varchar, COALESCE(NULLIF(f.sucursal_fiscal, ''), '0')::varchar,
            f.numero_fiscal::varchar, 0
        ) AS g
        -- Consulta Gral devuelve referencias numeric. Validarlas del lado fiscal
        -- permite usar las claves integer sin redondear ni desbordar IDs legacy.
        LEFT JOIN public.orden_pago_ospim AS op ON op.id_orden_pago = CASE
            WHEN g.orden_pago BETWEEN -2147483648 AND 2147483647 AND g.orden_pago = trunc(g.orden_pago)
            THEN g.orden_pago::integer END AND op.baja_fecha IS NULL
        WHERE btrim(g.origen) = 'REC_PRESTA' AND g.reclamo = p_rp
          AND replace(btrim(g.cuit), '-', '') = em.cuit
          AND btrim(g.tipo) = f.tipo AND btrim(g.letra) = f.letra
          AND ltrim(g.sucursal::text, '0') = f.sucursal_fiscal AND ltrim(btrim(g.numero), '0') = f.numero_fiscal
    ), orden AS (
        SELECT o.id_orden_compra, o.alta_fecha FROM compras.orden_compra AS o
        WHERE o.id_orden_compra = p_orden
    ), vinculadas AS (
        SELECT DISTINCT g.tipo, g.letra, g.sucursal, g.numero, l.id_liquidacion, g.id_orden_pago, g.total,
               CASE WHEN g.conserva_pago THEN g.pagado END AS pagado,
               CASE WHEN g.conserva_pago THEN g.fecha_transferencia END AS fecha_transferencia
        FROM consulta AS g
        LEFT JOIN public.liquidacion AS l ON l.id_liquidacion = CASE
            WHEN g.liquidacion BETWEEN -2147483648 AND 2147483647 AND g.liquidacion = trunc(g.liquidacion)
            THEN g.liquidacion::integer END AND l.baja_fecha IS NULL
        WHERE (COALESCE(g.liquidacion, 0) = 0 OR (
                   l.id_liquidacion IS NOT NULL AND (COALESCE(l.id_orden_compra, 0) = 0 OR EXISTS (
                       SELECT 1 FROM orden AS o WHERE o.id_orden_compra = l.id_orden_compra AND l.alta_fecha >= o.alta_fecha
                   ))
              ))
          AND (g.conserva_pago
               OR (l.id_liquidacion IS NOT NULL AND NOT g.tiene_op_vigente))
    ), directas AS (
        SELECT l.id_liquidacion
        FROM orden AS o CROSS JOIN emisor AS em
        JOIN public.liquidacion AS l ON l.id_orden_compra = p_orden AND l.alta_fecha >= o.alta_fecha AND l.baja_fecha IS NULL
        JOIN public.prestador AS pr ON pr.id_prestador = l.id_prestador AND replace(btrim(pr.cuit), '-', '') = em.cuit
    ), pagos_liquidacion AS (
        -- Solo pagos de las liquidaciones de esta consulta. Se usan para el documento y su estado.
        SELECT candidatas.id_liquidacion, pago.id_orden_pago, pago.fecha
        FROM (SELECT id_liquidacion FROM directas UNION SELECT id_liquidacion FROM vinculadas) AS candidatas
        CROSS JOIN LATERAL (
            SELECT DISTINCT op.id_orden_pago, op.alta_fecha::date AS fecha
            FROM public.orden_pago_ospim_liquidaciones AS ol
            JOIN public.orden_pago_ospim AS op ON op.id_orden_pago = ol.id_orden_pago_ospim AND op.baja_fecha IS NULL
            WHERE ol.id_liquidacion = candidatas.id_liquidacion AND ol.baja_fecha IS NULL
        ) AS pago
    ), pagos_directos AS (
        SELECT id_liquidacion, id_orden_pago FROM pagos_liquidacion
        UNION
        SELECT cl.id_liquidacion, op.id_orden_pago
        FROM directas AS d
        JOIN public.comprobante_liquidacion AS cl ON cl.id_liquidacion = d.id_liquidacion
        JOIN public.comprobante AS c USING (id_punto_venta, compro_tipo, compro_letra, compro_sucu, compro_nro, cuit)
        JOIN public.comprobante_orden_pago_ospim AS co USING (id_punto_venta, compro_tipo, compro_letra, compro_sucu, compro_nro, cuit)
        JOIN public.orden_pago_ospim AS op ON op.id_orden_pago = co.id_orden_pago_ospim AND op.baja_fecha IS NULL
        CROSS JOIN emisor AS em
        WHERE c.baja_fecha IS NULL AND c.anulado_fecha IS NULL AND c.compro_tipo IN ('FCP', 'FCE')
          AND ltrim(btrim(c.compro_nro), '0') <> '' AND replace(btrim(c.cuit_acreedor), '-', '') = em.cuit
    ), documentos AS (
        SELECT f.*, v.id_liquidacion, v.id_orden_pago, v.total, v.pagado, v.fecha_transferencia,
               'Reclamo prestacional'::text AS origen
        FROM facturas_rp AS f
        LEFT JOIN vinculadas AS v USING (tipo, letra, sucursal, numero)
        UNION ALL
        SELECT NULL, NULL, NULL, NULL, NULL, d.id_liquidacion, p.id_orden_pago, NULL, NULL, NULL, 'OC en Liquidaciones'
        FROM directas AS d
        LEFT JOIN pagos_directos AS p USING (id_liquidacion)
        WHERE NOT EXISTS (
            SELECT 1 FROM vinculadas AS v
            WHERE v.id_liquidacion = d.id_liquidacion AND (p.id_orden_pago IS NULL OR p.id_orden_pago = v.id_orden_pago)
        )
    ), cierre AS (
        SELECT COALESCE(max(fecha_cierre)::date, date '1800-01-01') AS fecha
        FROM public.trae_fecha_ultimo_per_contable()
    ), estados_liquidacion AS (
        SELECT l.id_liquidacion, pago.id_orden_pago,
               CASE
                   WHEN pago.id_orden_pago IS NOT NULL AND pago.fecha IS NULL THEN NULL
                   WHEN pago.id_orden_pago IS NOT NULL AND pago.fecha > cierre.fecha THEN 3
                   WHEN pago.id_orden_pago IS NOT NULL AND l.estado <> 1 THEN 11
                   WHEN pago.id_orden_pago IS NULL AND l.fecha_recibido IS NULL THEN NULL
                   WHEN pago.id_orden_pago IS NULL AND l.fecha_recibido::date < cierre.fecha AND l.estado <> 1 THEN 11
                   ELSE l.estado
               END AS estado
        FROM (SELECT DISTINCT id_liquidacion FROM documentos WHERE id_liquidacion > 0) d
        JOIN public.liquidacion l USING (id_liquidacion)
        CROSS JOIN cierre
        LEFT JOIN pagos_liquidacion AS pago USING (id_liquidacion)
    ), estados_sin_op_especifica AS (
        SELECT id_liquidacion,
               CASE WHEN count(estado) = count(*) AND min(estado) = max(estado) THEN min(estado) END AS estado
        FROM estados_liquidacion GROUP BY id_liquidacion
    )
    SELECT c.ingresada, d.tipo, d.letra, d.sucursal, d.numero, d.fechas,
           d.id_liquidacion::integer, d.id_orden_pago::integer, d.total::numeric, d.pagado::numeric,
           d.fecha_transferencia::date, d.origen::text, COALESCE(e.estado, unico.estado)::integer, em.cuit IS NOT NULL
    FROM cabecera c CROSS JOIN emisor em
    LEFT JOIN documentos d ON TRUE
    LEFT JOIN estados_liquidacion e ON e.id_liquidacion = d.id_liquidacion AND e.id_orden_pago = d.id_orden_pago
    LEFT JOIN estados_sin_op_especifica unico ON unico.id_liquidacion = d.id_liquidacion
    ORDER BY d.tipo, d.letra, d.sucursal, d.numero, d.fechas,
             d.id_liquidacion, d.id_orden_pago, d.total, d.pagado, d.fecha_transferencia;
END;
$func$;

-- 20261120_04_rp_notificaciones_funciones.sql

CREATE OR REPLACE FUNCTION compras.rp_vinculo_requerimiento(p_requerimiento integer)
RETURNS SETOF compras.requerimiento_reclamo_prestacional LANGUAGE sql STABLE AS $$
    SELECT v.* FROM compras.requerimiento_reclamo_prestacional v
    WHERE v.id_requerimiento = p_requerimiento;
$$;

CREATE OR REPLACE FUNCTION compras.rp_vinculos_requerimientos(
    p_estado varchar, p_ids integer[], p_vinculado varchar, p_baja varchar)
RETURNS SETOF compras.requerimiento_reclamo_prestacional LANGUAGE sql STABLE AS $$
    SELECT v.* FROM compras.requerimiento_reclamo_prestacional v
    WHERE v.id_reclamo_prestacional IS NOT NULL AND v.id_requerimiento = ANY(p_ids)
      AND (v.estado = COALESCE(p_estado, p_vinculado)
           OR (p_estado IS NULL AND v.estado = p_baja AND v.baja_fecha IS NOT NULL
               AND EXISTS (SELECT 1 FROM autorizaciones.reclamos_prestacionales rp
                           WHERE rp.id = v.id_reclamo_prestacional AND rp.baja_fecha IS NOT NULL)))
    ORDER BY v.id_requerimiento;
$$;

CREATE OR REPLACE FUNCTION compras.rp_vinculos_por_reclamo(p_reclamo integer, p_estado varchar)
RETURNS SETOF compras.requerimiento_reclamo_prestacional LANGUAGE sql STABLE AS $$
    SELECT v.* FROM compras.requerimiento_reclamo_prestacional v
    JOIN compras.requerimiento r ON r.id_requerimiento = v.id_requerimiento
    WHERE v.id_reclamo_prestacional = p_reclamo AND v.estado = p_estado AND r.baja_fecha IS NULL
    ORDER BY v.id_requerimiento;
$$;

CREATE OR REPLACE FUNCTION compras.rp_requerimientos_por_reclamo(p_reclamo integer)
RETURNS SETOF integer LANGUAGE sql STABLE AS $$
    SELECT v.id_requerimiento FROM compras.requerimiento_reclamo_prestacional v
    WHERE v.id_reclamo_prestacional = p_reclamo;
$$;

CREATE OR REPLACE FUNCTION compras.rp_bloquear_reclamo(p_reclamo integer)
RETURNS TABLE (baja_fecha autorizaciones.reclamos_prestacionales.baja_fecha%TYPE)
LANGUAGE sql VOLATILE AS $$
    SELECT rp.baja_fecha FROM autorizaciones.reclamos_prestacionales rp
    WHERE rp.id = p_reclamo FOR UPDATE;
$$;

CREATE OR REPLACE FUNCTION compras.rp_bloquear_vinculos_por_reclamo(p_reclamo integer)
RETURNS SETOF compras.requerimiento_reclamo_prestacional LANGUAGE sql VOLATILE AS $$
    SELECT v.* FROM compras.requerimiento_reclamo_prestacional v
    WHERE v.id_reclamo_prestacional = p_reclamo
    ORDER BY v.id_requerimiento FOR UPDATE;
$$;

CREATE OR REPLACE FUNCTION compras.rp_guardar_baja_vinculo(
    p_estado varchar, p_fecha timestamp, p_baja_usr varchar, p_token varchar, p_modi_usr varchar,
    p_requerimiento integer, p_reclamo integer, p_estado_esperado varchar)
RETURNS integer LANGUAGE plpgsql AS $$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_reclamo_prestacional
    SET estado = p_estado, baja_fecha = p_fecha, baja_usr = p_baja_usr, token_reserva = p_token,
        modi_fecha = now(), modi_usr = p_modi_usr
    WHERE id_requerimiento = p_requerimiento AND id_reclamo_prestacional = p_reclamo
      AND estado = p_estado_esperado;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$$;

CREATE OR REPLACE FUNCTION compras.rp_bloquear_cabecera_reserva(p_requerimiento integer)
RETURNS TABLE (estado compras.requerimiento.estado%TYPE, baja_fecha compras.requerimiento.baja_fecha%TYPE,
    afiliado_cuil_titular compras.requerimiento.afiliado_cuil_titular%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE)
LANGUAGE sql VOLATILE AS $$
    SELECT r.estado, r.baja_fecha, r.afiliado_cuil_titular, r.afiliado_int
    FROM compras.requerimiento r WHERE r.id_requerimiento = p_requerimiento FOR UPDATE;
$$;

CREATE OR REPLACE FUNCTION compras.rp_insertar_reserva(
    p_requerimiento integer, p_estado varchar, p_token varchar, p_usuario varchar)
RETURNS integer LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO compras.requerimiento_reclamo_prestacional
        (id_requerimiento, estado, token_reserva, reserva_fecha, alta_fecha, alta_usr)
    VALUES (p_requerimiento, p_estado, p_token, now(), now(), p_usuario)
    ON CONFLICT (id_requerimiento) DO NOTHING;
    RETURN FOUND::integer;
END;
$$;

CREATE OR REPLACE FUNCTION compras.rp_confirmar_vinculo(
    p_reclamo integer, p_estado varchar, p_error text, p_usuario varchar, p_requerimiento integer,
    p_estado_esperado varchar, p_token varchar)
RETURNS integer LANGUAGE plpgsql AS $$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_reclamo_prestacional
    SET id_reclamo_prestacional = p_reclamo, estado = p_estado, ultimo_error = p_error,
        modi_fecha = now(), modi_usr = p_usuario, token_reserva = NULL
    WHERE id_requerimiento = p_requerimiento AND estado = p_estado_esperado
      AND token_reserva IS NOT DISTINCT FROM p_token
      AND EXISTS (
          SELECT 1 FROM autorizaciones.reclamos_prestacionales rp
          LEFT JOIN compras.requerimiento_reclamo_prestacional_historial h ON h.id_reclamo_prestacional = rp.id
          WHERE rp.id = p_reclamo AND rp.baja_fecha IS NULL AND rp.baja_usr IS NULL
            AND h.id_reclamo_prestacional IS NULL);
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$$;

CREATE OR REPLACE FUNCTION compras.rp_actualizar_vinculo(
    p_reclamo integer, p_estado varchar, p_error text, p_usuario varchar, p_requerimiento integer,
    p_estado_esperado varchar, p_token varchar)
RETURNS integer LANGUAGE plpgsql AS $$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_reclamo_prestacional
    SET id_reclamo_prestacional = p_reclamo, estado = p_estado, ultimo_error = p_error,
        modi_fecha = now(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento AND estado = p_estado_esperado
      AND token_reserva IS NOT DISTINCT FROM p_token;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$$;

CREATE OR REPLACE FUNCTION compras.rp_eliminar_reserva(
    p_requerimiento integer, p_estado varchar, p_token varchar)
RETURNS integer LANGUAGE plpgsql AS $$
DECLARE
    filas integer;
BEGIN
    DELETE FROM compras.requerimiento_reclamo_prestacional
    WHERE id_requerimiento = p_requerimiento AND estado = p_estado
      AND id_reclamo_prestacional IS NULL AND token_reserva = p_token;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$$;

CREATE OR REPLACE FUNCTION compras.rp_bloquear_reclamo_por_requerimiento(p_requerimiento integer)
RETURNS SETOF integer LANGUAGE sql VOLATILE AS $$
    SELECT rp.id FROM autorizaciones.reclamos_prestacionales rp
    JOIN compras.requerimiento_reclamo_prestacional v ON v.id_reclamo_prestacional = rp.id
    WHERE v.id_requerimiento = p_requerimiento ORDER BY rp.id FOR UPDATE OF rp;
$$;

CREATE OR REPLACE FUNCTION compras.rp_bloquear_vinculo_por_requerimiento(p_requerimiento integer)
RETURNS SETOF integer LANGUAGE sql VOLATILE AS $$
    SELECT v.id_requerimiento FROM compras.requerimiento_reclamo_prestacional v
    WHERE v.id_requerimiento = p_requerimiento FOR UPDATE;
$$;

CREATE OR REPLACE FUNCTION compras.bloquear_fila_requerimiento(p_requerimiento integer)
RETURNS SETOF integer LANGUAGE sql VOLATILE AS $$
    SELECT r.id_requerimiento FROM compras.requerimiento r
    WHERE r.id_requerimiento = p_requerimiento FOR UPDATE;
$$;

CREATE OR REPLACE FUNCTION compras.rp_guardar_observacion_estado(p_observacion text, p_reclamo integer, p_estado integer)
RETURNS integer LANGUAGE plpgsql AS $$
DECLARE
    filas integer;
BEGIN
    UPDATE autorizaciones.reclamos_prestacionales_estados SET observacion = p_observacion
    WHERE id_reclamo_prestacional = p_reclamo AND id_estado = p_estado AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_prestadores_notificados(p_requerimiento integer)
RETURNS TABLE (id_prestador public.prestador.id_prestador%TYPE, descripcion public.prestador.descripcion%TYPE,
    cuit public.prestador.cuit%TYPE, email varchar, id_tipo_prestador public.prestador.id_tipo_prestador%TYPE,
    tipo_prestador varchar, baja_fecha public.prestador.baja_fecha%TYPE,
    solicitar_cotizacion public.prestador.solicitar_cotizacion%TYPE,
    estado_envio compras.requerimiento_cotizacion_prestador.estado_envio%TYPE,
    email_destino compras.requerimiento_cotizacion_prestador.email_destino%TYPE)
LANGUAGE sql STABLE AS $$
    SELECT DISTINCT p.id_prestador, p.descripcion, p.cuit, NULL::varchar AS email, p.id_tipo_prestador,
           tp.descripcion, p.baja_fecha, p.solicitar_cotizacion, c.estado_envio, c.email_destino
    FROM compras.requerimiento_cotizacion_prestador c
    JOIN public.prestador p ON p.id_prestador = c.id_prestador
    LEFT JOIN public.trae_tipos_prestadores() tp ON tp.id_tipo_prestador = p.id_tipo_prestador
    WHERE c.id_requerimiento = p_requerimiento ORDER BY p.descripcion, p.cuit, p.id_prestador;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_rubros_prestadores(p_prestador integer)
RETURNS TABLE (id_prestador public.prestador_rubro.id_prestador%TYPE, rubro public.prestador_rubro.rubro%TYPE)
LANGUAGE sql STABLE AS $$
    SELECT pr.id_prestador, pr.rubro FROM public.prestador_rubro pr
    WHERE p_prestador IS NULL OR pr.id_prestador = p_prestador;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_rubros_requerimiento(p_requerimiento integer)
RETURNS TABLE (id_tipo_prestacion compras.requerimiento_detalle.id_tipo_prestacion%TYPE,
    descripcion compras.tipo_prestacion.descripcion%TYPE, baja_fecha compras.requerimiento_detalle.baja_fecha%TYPE)
LANGUAGE sql STABLE AS $$
    SELECT d.id_tipo_prestacion, t.descripcion, d.baja_fecha
    FROM compras.requerimiento_detalle d LEFT JOIN compras.tipo_prestacion t ON t.id_tipo_prestacion = d.id_tipo_prestacion
    WHERE d.id_requerimiento = p_requerimiento;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_prestadores_por_ids(p_requerimiento integer, p_prestadores integer[])
RETURNS TABLE (id_prestador public.prestador.id_prestador%TYPE, descripcion public.prestador.descripcion%TYPE,
    cuit public.prestador.cuit%TYPE, email varchar, id_tipo_prestador public.prestador.id_tipo_prestador%TYPE,
    tipo_prestador varchar, baja_fecha public.prestador.baja_fecha%TYPE,
    solicitar_cotizacion public.prestador.solicitar_cotizacion%TYPE,
    estado_envio compras.requerimiento_cotizacion_prestador.estado_envio%TYPE,
    email_destino compras.requerimiento_cotizacion_prestador.email_destino%TYPE)
LANGUAGE sql STABLE AS $$
    SELECT p.id_prestador, p.descripcion, p.cuit, NULL::varchar, p.id_tipo_prestador, tp.descripcion,
           p.baja_fecha, p.solicitar_cotizacion, c.estado_envio, c.email_destino
    FROM public.prestador p LEFT JOIN public.trae_tipos_prestadores() tp ON tp.id_tipo_prestador = p.id_tipo_prestador
    LEFT JOIN compras.requerimiento_cotizacion_prestador c ON c.id_prestador = p.id_prestador AND c.id_requerimiento = p_requerimiento
    WHERE p.id_prestador = ANY(p_prestadores) ORDER BY p.descripcion, p.id_prestador;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_contactos_prestador(p_prestador integer)
RETURNS TABLE (id_contacto_e public.contacto_e.id_contacto_e%TYPE, tipo_contacto_e public.contacto_e.tipo_contacto_e%TYPE,
    contacto public.contacto_e.contacto%TYPE, contacto_clave text, baja_fecha public.contacto_e.baja_fecha%TYPE,
    modi_fecha public.contacto_e.modi_fecha%TYPE, alta_fecha public.contacto_e.alta_fecha%TYPE,
    contacto_desde public.contacto_e.vigen_desde%TYPE, relacion_desde public.prestad_contacto_e.vigen_desde%TYPE)
LANGUAGE sql STABLE AS $$
    SELECT ce.id_contacto_e, ce.tipo_contacto_e, ce.contacto, lower(btrim(ce.contacto)),
           ce.baja_fecha, ce.modi_fecha, ce.alta_fecha, ce.vigen_desde, pce.vigen_desde
    FROM public.prestad_contacto_e pce JOIN public.contacto_e ce ON ce.id_contacto_e = pce.id_contacto_e
    WHERE pce.id_prestador = p_prestador;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_obtener_notificacion(p_requerimiento integer, p_prestador integer)
RETURNS SETOF compras.requerimiento_cotizacion_prestador LANGUAGE sql STABLE AS $$
    SELECT c.* FROM compras.requerimiento_cotizacion_prestador c
    WHERE c.id_requerimiento = p_requerimiento AND c.id_prestador = p_prestador;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_bloquear_notificacion(p_requerimiento integer, p_prestador integer)
RETURNS SETOF compras.requerimiento_cotizacion_prestador LANGUAGE sql VOLATILE AS $$
    SELECT c.* FROM compras.requerimiento_cotizacion_prestador c
    WHERE c.id_requerimiento = p_requerimiento AND c.id_prestador = p_prestador FOR UPDATE;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_insertar_notificacion(
    p_requerimiento integer, p_prestador integer, p_estado varchar, p_email varchar, p_usuario varchar)
RETURNS integer LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO compras.requerimiento_cotizacion_prestador
        (id_requerimiento, id_prestador, estado_envio, intentos, email_destino, fecha_creacion, alta_usr)
    VALUES (p_requerimiento, p_prestador, p_estado, 0, p_email, clock_timestamp(), p_usuario)
    ON CONFLICT (id_requerimiento, id_prestador) DO NOTHING;
    RETURN FOUND::integer;
END;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_actualizar_reserva(
    p_estado varchar, p_intento integer, p_email varchar, p_usuario varchar, p_requerimiento integer,
    p_prestador integer, p_estado_esperado varchar, p_intento_esperado integer)
RETURNS integer LANGUAGE plpgsql AS $$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_cotizacion_prestador
    SET estado_envio = p_estado, intentos = p_intento, email_destino = p_email,
        fecha_ultimo_intento = clock_timestamp(), fecha_envio = NULL, ultimo_error = NULL,
        modi_fecha = clock_timestamp(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento AND id_prestador = p_prestador
      AND estado_envio = p_estado_esperado AND intentos = p_intento_esperado;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_finalizar_notificacion(
    p_estado varchar, p_envio timestamp, p_error text, p_usuario varchar, p_requerimiento integer,
    p_prestador integer, p_estado_esperado varchar)
RETURNS integer LANGUAGE plpgsql AS $$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_cotizacion_prestador
    SET estado_envio = p_estado, fecha_envio = p_envio, ultimo_error = p_error,
        modi_fecha = clock_timestamp(), modi_usr = p_usuario
    WHERE id_requerimiento = p_requerimiento AND id_prestador = p_prestador AND estado_envio = p_estado_esperado;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_obtener_pedido(p_requerimiento integer, p_prestador integer, p_intento integer)
RETURNS SETOF compras.requerimiento_pedido_cotizacion LANGUAGE sql STABLE AS $$
    SELECT d.* FROM compras.requerimiento_pedido_cotizacion d
    WHERE d.id_requerimiento = p_requerimiento AND d.id_prestador = p_prestador AND d.intento = p_intento;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_insertar_pedido(
    p_requerimiento integer, p_prestador integer, p_intento integer, p_grupo bigint, p_carpeta bigint, p_documento bigint,
    p_uuid varchar, p_original varchar, p_persistido varchar, p_titulo varchar, p_usuario varchar)
RETURNS integer LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO compras.requerimiento_pedido_cotizacion
        (id_requerimiento, id_prestador, intento, dl_group_id, dl_folder_id, dl_file_entry_id,
         dl_file_uuid, nombre_original, nombre_persistido, titulo, alta_usr)
    VALUES (p_requerimiento, p_prestador, p_intento, p_grupo, p_carpeta, p_documento,
            p_uuid, p_original, p_persistido, p_titulo, p_usuario);
    RETURN FOUND::integer;
END;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_habilitacion_prestadores(p_requerimiento integer)
RETURNS TABLE (id_prestador public.prestador.id_prestador%TYPE, baja_fecha public.prestador.baja_fecha%TYPE,
    solicitar_cotizacion public.prestador.solicitar_cotizacion%TYPE, estado_envio compras.requerimiento_cotizacion_prestador.estado_envio%TYPE)
LANGUAGE sql STABLE AS $$
    SELECT p.id_prestador, p.baja_fecha, p.solicitar_cotizacion, c.estado_envio
    FROM public.prestador p LEFT JOIN compras.requerimiento_cotizacion_prestador c
      ON c.id_prestador = p.id_prestador AND c.id_requerimiento = p_requerimiento;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_obtener_rubro(p_tipo integer)
RETURNS TABLE (descripcion compras.tipo_prestacion.descripcion%TYPE, activo compras.sector_requerimiento.activo%TYPE,
    baja_fecha compras.sector_requerimiento.baja_fecha%TYPE)
LANGUAGE sql STABLE AS $$
    SELECT t.descripcion, s.activo, s.baja_fecha FROM compras.tipo_prestacion t
    JOIN compras.sector_requerimiento s ON s.id_sector = t.id_sector WHERE t.id_tipo_prestacion = p_tipo;
$$;

CREATE OR REPLACE FUNCTION compras.cotizacion_estados_notificaciones(p_requerimiento integer)
RETURNS SETOF compras.requerimiento_cotizacion_prestador.estado_envio%TYPE LANGUAGE sql STABLE AS $$
    SELECT c.estado_envio FROM compras.requerimiento_cotizacion_prestador c
    WHERE c.id_requerimiento = p_requerimiento ORDER BY c.id_prestador;
$$;

-- 20261120_05_comparativa_funciones.sql

CREATE OR REPLACE FUNCTION compras.listar_comparativas(
    p_requerimiento integer, p_prestador integer, p_recuperacion boolean)
RETURNS TABLE (
    id_comparativa integer, prestador_id integer, descripcion text, fecha_presupuesto date,
    forma_pago integer, plazo_entrega text, validez_presupuesto integer, envio text,
    iva numeric, iibb numeric
) LANGUAGE sql STABLE AS $func$
    SELECT c.id_comparativa, p.id_prestador, p.descripcion::text, c.fecha_presupuesto, c.forma_pago,
           c.plazo_entrega::text, c.validez_presupuesto, c.envio::text, c.iva, c.iibb
    FROM public.prestador p
    LEFT JOIN compras.requerimiento_comparativa c
      ON c.id_requerimiento = p_requerimiento AND c.id_prestador = p.id_prestador
    -- Solo la grilla necesita una fila por presupuesto vigente, incluidos los repetidos.
    LEFT JOIN compras.requerimiento_presupuesto rp
      ON NOT p_recuperacion AND p_prestador <= 0
     AND rp.id_requerimiento = p_requerimiento AND rp.id_prestador = p.id_prestador
     AND rp.tipo_documento = 1 AND rp.baja_fecha IS NULL
    WHERE (p_recuperacion AND c.id_prestador IS NOT NULL)
       OR (NOT p_recuperacion AND ((p_prestador > 0 AND p.id_prestador = p_prestador)
                                   OR (p_prestador <= 0 AND rp.id_prestador IS NOT NULL)))
    ORDER BY CASE WHEN p_recuperacion THEN c.id_comparativa ELSE p.id_prestador END;
$func$;

CREATE OR REPLACE FUNCTION compras.listar_detalles_comparativa(
    p_comparativa integer, p_requerimiento_recuperacion integer)
RETURNS TABLE (
    id_detalle integer, id_prestacion integer, cantidad integer, importe_unitario numeric,
    codigo text, descripcion text, baja_real boolean
) LANGUAGE sql STABLE AS $func$
    SELECT cd.id_detalle, cd.id_prestacion, cd.cantidad, cd.importe_unitario,
           n.codigo::text, n.descripcion::text,
           EXISTS (SELECT 1 FROM compras.requerimiento_detalle d
                    WHERE d.id_requerimiento = p_requerimiento_recuperacion
                      AND d.id_prestacion = cd.id_prestacion AND d.baja_fecha IS NOT NULL)
      FROM compras.requerimiento_comparativa_detalle cd
      LEFT JOIN autorizaciones.nomenclador n
        ON p_requerimiento_recuperacion IS NOT NULL AND n.id_prestacion = cd.id_prestacion
     WHERE cd.id_comparativa = p_comparativa
     ORDER BY cd.id_prestacion;
$func$;

-- Ambas escrituras devuelven solamente las filas efectivamente insertadas o actualizadas.
CREATE OR REPLACE FUNCTION compras.guardar_cabecera_comparativa(
    p_fecha_presupuesto date, p_forma_pago integer, p_plazo_entrega text,
    p_validez_presupuesto integer, p_envio text, p_iva numeric, p_iibb numeric,
    p_usuario text, p_requerimiento integer, p_prestador integer, p_comparativa integer)
RETURNS SETOF integer LANGUAGE plpgsql VOLATILE AS $func$
BEGIN
    IF p_comparativa = 0 THEN
        RETURN QUERY
            INSERT INTO compras.requerimiento_comparativa
                (fecha_presupuesto, forma_pago, plazo_entrega, validez_presupuesto, envio,
                 iva, iibb, alta_usr, id_requerimiento, id_prestador)
            VALUES (p_fecha_presupuesto, p_forma_pago, p_plazo_entrega,
                    p_validez_presupuesto, p_envio, p_iva, p_iibb, p_usuario,
                    p_requerimiento, p_prestador)
            RETURNING id_comparativa;
    ELSE
        RETURN QUERY
            UPDATE compras.requerimiento_comparativa
               SET fecha_presupuesto = p_fecha_presupuesto, forma_pago = p_forma_pago,
                   plazo_entrega = p_plazo_entrega, validez_presupuesto = p_validez_presupuesto,
                   envio = p_envio, iva = p_iva, iibb = p_iibb,
                   modi_usr = p_usuario, modi_fecha = now()
             WHERE id_requerimiento = p_requerimiento AND id_prestador = p_prestador
               AND id_comparativa = p_comparativa
            RETURNING id_comparativa;
    END IF;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.guardar_detalle_comparativa(
    p_cantidad integer, p_importe_unitario numeric, p_usuario text,
    p_comparativa integer, p_prestacion integer, p_detalle integer)
RETURNS SETOF integer LANGUAGE plpgsql VOLATILE AS $func$
BEGIN
    IF p_detalle = 0 THEN
        RETURN QUERY
            INSERT INTO compras.requerimiento_comparativa_detalle
                (cantidad, importe_unitario, alta_usr, id_comparativa, id_prestacion)
            VALUES (p_cantidad, p_importe_unitario, p_usuario, p_comparativa, p_prestacion)
            RETURNING id_detalle;
    ELSE
        RETURN QUERY
            UPDATE compras.requerimiento_comparativa_detalle
               SET cantidad = p_cantidad, importe_unitario = p_importe_unitario,
                   modi_usr = p_usuario, modi_fecha = now()
             WHERE id_comparativa = p_comparativa AND id_prestacion = p_prestacion
               AND id_detalle = p_detalle
            RETURNING id_detalle;
    END IF;
END;
$func$;

CREATE OR REPLACE FUNCTION compras.eliminar_detalle_comparativa(p_detalle integer)
RETURNS void LANGUAGE sql VOLATILE AS $func$
    DELETE FROM compras.requerimiento_comparativa_detalle WHERE id_detalle = p_detalle;
$func$;

-- 20261120_07_baja_orden_compra.sql

SET LOCAL lock_timeout = '5s';

CREATE OR REPLACE FUNCTION compras.buscar_ordenes_emitidas(
    p_estado integer,
    p_orden integer,
    p_desde date,
    p_hasta date,
    p_sector integer,
    p_cantidad integer,
    p_inicio integer
)
RETURNS TABLE (
    id_orden_compra compras.orden_compra.id_orden_compra%TYPE,
    id_requerimiento compras.orden_compra.id_requerimiento%TYPE,
    alta_fecha compras.orden_compra.alta_fecha%TYPE,
    id_reclamo_prestacional compras.requerimiento_reclamo_prestacional.id_reclamo_prestacional%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE,
    descripcion_empresa compras.requerimiento_presupuesto.descripcion_empresa%TYPE,
    prestador_id_actual public.prestador.id_prestador%TYPE,
    prestador_descripcion_actual public.prestador.descripcion%TYPE,
    prestador_cuit_actual public.prestador.cuit%TYPE,
    empresa_cuit_actual informacion_afip.empresa.cuit%TYPE,
    empresa_razon_actual informacion_afip.empresa.razon_soc%TYPE,
    id_sector compras.requerimiento.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE,
    afiliado_cuil_titular compras.requerimiento.afiliado_cuil_titular%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE,
    afiliado_nombre public.afiliado.nombre%TYPE,
    afiliado_apellido public.afiliado.apellido%TYPE,
    afiliado_no_resuelto text
)
LANGUAGE sql STABLE AS $func$
    SELECT o.id_orden_compra, o.id_requerimiento, o.alta_fecha, rr.id_reclamo_prestacional,
           rp.tipo_documento, rp.empresa_cuit, rp.empresa_sucursal, rp.descripcion_empresa,
           p.id_prestador, p.descripcion, p.cuit, e.cuit, e.razon_soc,
           r.id_sector, s.descripcion, r.afiliado_cuil_titular, r.afiliado_int, a.nombre, a.apellido,
           CASE WHEN r.afiliado_cuil_titular IS NOT NULL AND a.cuil_titular IS NULL
                THEN '[AFILIADO NO RESUELTO]' END
    FROM compras.orden_compra o
    JOIN compras.requerimiento r ON r.id_requerimiento = o.id_requerimiento
    JOIN compras.sector_requerimiento s ON s.id_sector = r.id_sector
    LEFT JOIN compras.requerimiento_presupuesto rp
           ON rp.id_requerimiento_presupuesto = o.id_presupuesto AND rp.id_requerimiento = o.id_requerimiento
    LEFT JOIN public.prestador p ON p.id_prestador = rp.id_prestador
    LEFT JOIN informacion_afip.empresa e ON e.cuit = rp.empresa_cuit AND e.sucursal = rp.empresa_sucursal
    LEFT JOIN compras.requerimiento_reclamo_prestacional rr ON rr.id_requerimiento = o.id_requerimiento
    LEFT JOIN public.afiliado a ON a.cuil_titular = r.afiliado_cuil_titular AND a.inte = r.afiliado_int
    WHERE o.baja_fecha IS NULL AND r.baja_fecha IS NULL AND r.estado = p_estado
      AND (p_orden IS NULL OR o.id_orden_compra = p_orden)
      AND (p_desde IS NULL OR o.alta_fecha >= p_desde)
      AND (p_hasta IS NULL OR o.alta_fecha < p_hasta + interval '1 day')
      AND (p_sector IS NULL OR r.id_sector = p_sector)
    ORDER BY o.alta_fecha DESC, o.id_orden_compra DESC
    LIMIT p_cantidad OFFSET p_inicio;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_por_requerimiento(p_requerimiento integer, p_tipo_presupuesto integer)
RETURNS TABLE (
    id_orden_compra compras.orden_compra.id_orden_compra%TYPE,
    id_requerimiento compras.orden_compra.id_requerimiento%TYPE,
    alta_fecha compras.orden_compra.alta_fecha%TYPE,
    alta_usr compras.orden_compra.alta_usr%TYPE,
    modi_fecha compras.orden_compra.modi_fecha%TYPE,
    modi_usr compras.orden_compra.modi_usr%TYPE,
    version_edicion compras.orden_compra.version_edicion%TYPE,
    fecha_emision compras.orden_compra.fecha_emision%TYPE,
    fecha_estimada_entrega compras.orden_compra.fecha_estimada_entrega%TYPE,
    condicion compras.orden_compra.condicion%TYPE,
    forma_pago compras.orden_compra.forma_pago%TYPE,
    plazo_pago compras.orden_compra.plazo_pago%TYPE,
    entrega compras.orden_compra.entrega%TYPE,
    plazo_entrega compras.requerimiento_comparativa.plazo_entrega%TYPE,
    observaciones compras.orden_compra.observaciones%TYPE,
    iva compras.orden_compra.iva%TYPE,
    iibb compras.orden_compra.iibb%TYPE,
    solicitante compras.requerimiento.alta_usr%TYPE,
    id_reclamo_prestacional compras.requerimiento_reclamo_prestacional.id_reclamo_prestacional%TYPE,
    tipo_documento compras.requerimiento_presupuesto.tipo_documento%TYPE,
    id_prestador compras.requerimiento_presupuesto.id_prestador%TYPE,
    empresa_cuit compras.requerimiento_presupuesto.empresa_cuit%TYPE,
    empresa_sucursal compras.requerimiento_presupuesto.empresa_sucursal%TYPE,
    descripcion_empresa compras.requerimiento_presupuesto.descripcion_empresa%TYPE,
    prestador_id_actual public.prestador.id_prestador%TYPE,
    prestador_descripcion_actual public.prestador.descripcion%TYPE,
    prestador_cuit_actual public.prestador.cuit%TYPE,
    empresa_cuit_actual informacion_afip.empresa.cuit%TYPE,
    empresa_razon_actual informacion_afip.empresa.razon_soc%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT o.id_orden_compra
         , o.id_requerimiento
         , o.alta_fecha
         , o.alta_usr
         , o.modi_fecha
         , o.modi_usr
         , o.version_edicion
         , o.fecha_emision
         , o.fecha_estimada_entrega
         , o.condicion
         , o.forma_pago
         , o.plazo_pago
         , o.entrega
         , c.plazo_entrega
         , o.observaciones
         , o.iva
         , o.iibb
         , r.alta_usr AS solicitante
         , rr.id_reclamo_prestacional
         , rp.tipo_documento
         , rp.id_prestador
         , rp.empresa_cuit
         , rp.empresa_sucursal
         , rp.descripcion_empresa
         , p.id_prestador AS prestador_id_actual
         , p.descripcion AS prestador_descripcion_actual
         , p.cuit AS prestador_cuit_actual
         , e.cuit AS empresa_cuit_actual
         , e.razon_soc AS empresa_razon_actual
    FROM compras.orden_compra AS o
         INNER JOIN compras.requerimiento AS r ON r.id_requerimiento = o.id_requerimiento
         LEFT JOIN compras.requerimiento_presupuesto AS rp ON rp.id_requerimiento_presupuesto = o.id_presupuesto
                                                          AND rp.id_requerimiento = o.id_requerimiento
         LEFT JOIN public.prestador AS p ON p.id_prestador = rp.id_prestador
         LEFT JOIN informacion_afip.empresa AS e ON e.cuit = rp.empresa_cuit
                                                AND e.sucursal = rp.empresa_sucursal
         LEFT JOIN compras.requerimiento_comparativa AS c ON c.id_requerimiento = rp.id_requerimiento
                                                         AND c.id_prestador = rp.id_prestador
                                                         AND rp.tipo_documento = p_tipo_presupuesto
         LEFT JOIN compras.requerimiento_reclamo_prestacional AS rr ON rr.id_requerimiento = o.id_requerimiento
    WHERE o.id_requerimiento = p_requerimiento AND o.baja_fecha IS NULL;
$func$;

CREATE OR REPLACE FUNCTION compras.orden_fecha_entrega(p_requerimiento integer)
RETURNS TABLE (
    id_orden_compra compras.orden_compra.id_orden_compra%TYPE,
    id_requerimiento compras.orden_compra.id_requerimiento%TYPE,
    fecha_estimada_entrega compras.orden_compra.fecha_estimada_entrega%TYPE,
    version_edicion compras.orden_compra.version_edicion%TYPE
)
LANGUAGE sql STABLE AS $func$
    SELECT id_orden_compra
         , id_requerimiento
         , fecha_estimada_entrega
         , version_edicion
    FROM compras.orden_compra
    WHERE id_requerimiento = p_requerimiento AND baja_fecha IS NULL;
$func$;

-- El Helper valida rol y estado y toma los locks del circuito de OC en esta transaccion.
-- Resultado: 1 baja confirmada, 0 datos/version no vigentes, -1 movimiento financiero vinculado.
CREATE OR REPLACE FUNCTION compras.dar_baja_orden_compra(
    p_requerimiento integer, p_orden integer, p_version integer, p_usuario varchar
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $baja$
DECLARE
    orden record;
    v_cuit varchar;
    imputada boolean;
    consulta_completa boolean := false;
BEGIN
    IF NULLIF(btrim(p_usuario), '') IS NULL OR length(p_usuario) > 100 THEN
        RETURN 0;
    END IF;

    PERFORM 1 FROM compras.orden_compra
     WHERE id_orden_compra = p_orden AND id_requerimiento = p_requerimiento
       AND baja_fecha IS NULL AND version_edicion = p_version FOR UPDATE;
    IF NOT FOUND THEN
        RETURN 0;
    END IF;

    -- Mismos datos de origen y tipo de presupuesto empresa (3) que la consulta del portal.
    SELECT * INTO STRICT orden FROM compras.orden_por_requerimiento(p_requerimiento, 3);
    v_cuit := replace(btrim(CASE WHEN orden.tipo_documento = 3 THEN orden.empresa_cuit
                               ELSE orden.prestador_cuit_actual END), '-', '');
    IF v_cuit !~ '^[0-9]{11}$' THEN
        v_cuit := NULL;
    END IF;

    -- Las OC historicas de Liquidaciones pueden tener el mismo numero.
    IF EXISTS (
        SELECT 1 FROM public.liquidacion l
        LEFT JOIN public.prestador pr ON pr.id_prestador = l.id_prestador
         WHERE l.id_orden_compra = p_orden AND l.alta_fecha >= orden.alta_fecha AND l.baja_fecha IS NULL
           AND (replace(btrim(pr.cuit), '-', '') = v_cuit
                OR (v_cuit IS NULL AND l.id_prestador = orden.id_prestador))
    ) THEN
        RETURN -1;
    END IF;

    IF orden.id_reclamo_prestacional > 0 THEN
        -- Una imputacion directa al RP o a sus prestaciones puede preceder a la factura.
        IF EXISTS (
            SELECT 1 FROM public.liquidacion_reclamo_prestacional lr
             WHERE lr.baja_fecha IS NULL AND EXISTS (
                   SELECT 1 FROM compras.requerimiento_reclamo_prestacional rr
                   JOIN autorizaciones.reclamos_prestacionales rp ON rp.id = rr.id_reclamo_prestacional
                    WHERE rr.id_requerimiento = p_requerimiento AND rp.id = orden.id_reclamo_prestacional
                      AND rr.estado = 'VINCULADO' AND rr.baja_fecha IS NULL AND rp.baja_fecha IS NULL)
               AND (
                   lr.id_reclamo_prestacional = orden.id_reclamo_prestacional
                OR lr.id_reclamos_prestacional_prestaciones IN (
                    SELECT p.id FROM autorizaciones.reclamos_prestacionales_prestaciones p
                     WHERE p.id_reclamo_prestacional = orden.id_reclamo_prestacional))
        ) THEN
            RETURN -1;
        END IF;

        IF v_cuit IS NOT NULL THEN
            -- Consulta Gral puede usar temporales. Como el lector JDBC de seguimiento,
            -- revertir solo esta lectura antes de confirmar la baja en la misma conexion.
            BEGIN
                SELECT EXISTS (
                    SELECT 1 FROM compras.orden_consulta_contable(p_orden, orden.id_reclamo_prestacional, v_cuit, 3) c
                     WHERE c.id_liquidacion > 0 OR c.id_orden_pago > 0
                ) INTO imputada;
                consulta_completa := true;
                RAISE SQLSTATE 'P0701' USING MESSAGE = 'Fin de lectura contable de la OC.';
            EXCEPTION WHEN SQLSTATE 'P0701' THEN
                IF NOT consulta_completa THEN RAISE; END IF;
            END;
            IF imputada THEN RETURN -1; END IF;
        END IF;
    END IF;

    UPDATE compras.orden_compra SET baja_fecha = LOCALTIMESTAMP, baja_usr = btrim(p_usuario),
                                    version_edicion = version_edicion + 1
     WHERE id_orden_compra = p_orden AND id_requerimiento = p_requerimiento
       AND baja_fecha IS NULL AND version_edicion = p_version;
    IF FOUND THEN RETURN 1; END IF;
    RETURN 0;
END;
$baja$;

-- 20261120_08_reapertura_orden_compra.sql

SET LOCAL lock_timeout = '5s';

CREATE UNIQUE INDEX IF NOT EXISTS ux_orden_compra_vigente
    ON compras.orden_compra (id_requerimiento) WHERE baja_fecha IS NULL;
DO $unicidad$
DECLARE
    anterior record;
BEGIN
    FOR anterior IN
        SELECT conname FROM pg_constraint
         WHERE conrelid = 'compras.orden_compra'::regclass AND contype = 'u'
           AND conkey = ARRAY[(SELECT attnum FROM pg_attribute
                 WHERE attrelid = 'compras.orden_compra'::regclass AND attname = 'id_requerimiento')]
    LOOP
        EXECUTE format('ALTER TABLE compras.orden_compra DROP CONSTRAINT %I', anterior.conname);
    END LOOP;
END;
$unicidad$;

-- El vinculo vigente con RP y la reserva SMTP de autorizacion son unicos por
-- requerimiento. La reapertura conserva el ciclo saliente antes de liberarlos.
CREATE TABLE IF NOT EXISTS compras.orden_compra_reapertura (
    id_orden_compra integer PRIMARY KEY REFERENCES compras.orden_compra(id_orden_compra),
    id_reclamo_prestacional integer UNIQUE REFERENCES autorizaciones.reclamos_prestacionales(id),
    estado_origen integer NOT NULL,
    estado_destino integer NOT NULL,
    transaccion_id bigint NOT NULL,
    notificacion_autorizacion jsonb
);

CREATE OR REPLACE FUNCTION compras.empresa_reabierta_por_orden(p_requerimiento integer)
RETURNS boolean LANGUAGE sql STABLE AS $empresa$
    SELECT EXISTS (
        SELECT 1 FROM compras.orden_compra_reapertura h
          JOIN compras.orden_compra o USING (id_orden_compra)
          JOIN compras.requerimiento r ON r.id_requerimiento = o.id_requerimiento
          JOIN compras.requerimiento_presupuesto p ON p.id_requerimiento_presupuesto = o.id_presupuesto
                AND p.id_requerimiento = r.id_requerimiento
         WHERE r.id_requerimiento = p_requerimiento AND r.baja_fecha IS NULL
           AND r.estado = h.estado_destino AND h.id_reclamo_prestacional IS NULL
           AND o.baja_fecha IS NOT NULL AND p.tipo_documento = 3
           AND NOT EXISTS (SELECT 1 FROM compras.orden_compra vigente
                WHERE vigente.id_requerimiento = p_requerimiento AND vigente.baja_fecha IS NULL)
    );
$empresa$;

CREATE OR REPLACE FUNCTION compras.buscar_orden_para_edicion(p_requerimiento integer)
RETURNS SETOF integer LANGUAGE sql STABLE AS $orden$
    SELECT 1 FROM compras.orden_compra WHERE id_requerimiento = p_requerimiento AND baja_fecha IS NULL;
$orden$;

-- El numero de OC identifica su ciclo incluso si el requerimiento ya tiene otro RP.
DO $vista$
DECLARE
    vista regclass := to_regclass('compras.requerimiento_orden_compra_consulta');
    cuerpo text;
    anterior text := 'COALESCE(rr.id_reclamo_prestacional, 0) AS id_reclamo_prestacional';
BEGIN
    IF vista IS NULL THEN RETURN; END IF;
    cuerpo := pg_get_viewdef(vista);
    IF strpos(cuerpo, 'orden_compra_reapertura') > 0 THEN RETURN; END IF;
    IF strpos(cuerpo, anterior) = 0 THEN RAISE EXCEPTION 'Variante desconocida de la vista de OC.'; END IF;
    EXECUTE 'CREATE OR REPLACE VIEW compras.requerimiento_orden_compra_consulta AS ' ||
        replace(cuerpo, anterior, 'COALESCE((
            SELECT COALESCE(h.id_reclamo_prestacional, 0) FROM compras.orden_compra_reapertura h
            WHERE h.id_orden_compra = o.id_orden_compra), rr.id_reclamo_prestacional, 0) AS id_reclamo_prestacional');
END;
$vista$;

-- Conservar el resto de cada rutina instalada y sus atributos. No sobrescribir
-- variantes de produccion que no se puedan identificar de manera inequivoca.
DO $vigentes$
DECLARE
    ajuste record;
    funcion regprocedure;
    cuerpo text;
BEGIN
    FOR ajuste IN SELECT * FROM (VALUES
       ('compras.validar_dependencias_reapertura_rp(integer,integer)',
        'FROM compras.orden_compra WHERE id_requerimiento = p_req)',
        'FROM compras.orden_compra WHERE id_requerimiento = p_req AND baja_fecha IS NULL)'),
       ('compras.bloquear_creacion_orden_compra(integer,character varying)',
        'FROM compras.orden_compra[[:space:]]+WHERE id_requerimiento = p_id_requerimiento;',
        'FROM compras.orden_compra WHERE id_requerimiento = p_id_requerimiento AND baja_fecha IS NULL;'),
       ('compras.confirmar_orden_compra_requerimiento(integer,character varying)',
        'WHERE o.id_requerimiento = p_id_requerimiento;',
        'WHERE o.id_requerimiento = p_id_requerimiento AND o.baja_fecha IS NULL;')
    ) AS cambios(firma, original, nuevo)
    LOOP
        funcion := to_regprocedure(ajuste.firma);
        IF funcion IS NULL THEN
            IF ajuste.firma LIKE '%validar_dependencias%' THEN
                RAISE EXCEPTION 'Falta la migracion de reapertura de RP.';
            END IF;
            CONTINUE;
        END IF;
        cuerpo := pg_get_functiondef(funcion);
        IF strpos(cuerpo, ajuste.nuevo) > 0 THEN CONTINUE; END IF;
        IF ajuste.firma LIKE '%bloquear_creacion%' THEN
            IF cuerpo !~ ajuste.original THEN RAISE EXCEPTION 'Variante desconocida de %', funcion; END IF;
            EXECUTE regexp_replace(cuerpo, ajuste.original, ajuste.nuevo);
        ELSE
            IF length(cuerpo) - length(replace(cuerpo, ajuste.original, '')) <> length(ajuste.original) THEN
                RAISE EXCEPTION 'Variante desconocida de %', funcion;
            END IF;
            EXECUTE replace(cuerpo, ajuste.original, ajuste.nuevo);
        END IF;
    END LOOP;
END;
$vigentes$;

-- Las instalaciones con el trigger de estados activo identifican esta transicion
-- por la baja de la OC y el historial de la MISMA transaccion, tambien sin RP.
DO $validador$
DECLARE
    funcion regprocedure := to_regprocedure('compras.validar_requerimiento_fila()');
    cuerpo text;
    marca text := '-- Anulacion acotada: preserva cabecera y comprueba el RP bajo bloqueo.';
    guarda text := $caso$
    IF TG_OP = 'UPDATE' AND OLD.baja_fecha IS NULL AND NEW.estado IS DISTINCT FROM OLD.estado
       AND EXISTS (SELECT 1 FROM compras.orden_compra_reapertura h
                   JOIN compras.orden_compra o USING (id_orden_compra)
                    WHERE o.id_requerimiento = OLD.id_requerimiento AND o.baja_fecha IS NOT NULL
                      AND o.baja_usr = NEW.modi_usr AND h.transaccion_id = txid_current()
                      AND h.estado_origen = OLD.estado AND h.estado_destino = NEW.estado) THEN
        v_fila_transicion := NEW;
        v_fila_transicion.estado := OLD.estado;
        v_fila_transicion.modi_fecha := OLD.modi_fecha;
        v_fila_transicion.modi_usr := OLD.modi_usr;
        IF v_fila_transicion IS DISTINCT FROM OLD THEN
            RAISE EXCEPTION 'La baja de OC debe conservar la cabecera del requerimiento.';
        END IF;
        RETURN NEW;
    END IF;
    $caso$;
BEGIN
    IF funcion IS NULL THEN RETURN; END IF;
    cuerpo := pg_get_functiondef(funcion);
    IF strpos(cuerpo, guarda) > 0 THEN RETURN; END IF;
    IF strpos(cuerpo, 'v_fila_transicion compras.requerimiento%ROWTYPE;') = 0
       OR length(cuerpo) - length(replace(cuerpo, marca, '')) <> length(marca) THEN
        RAISE EXCEPTION 'Variante desconocida de validar_requerimiento_fila.';
    END IF;
    EXECUTE replace(cuerpo, marca, guarda || marca);
END;
$validador$;

-- 1 confirma el ciclo completo, 0 identifica version/estado obsoleto.
-- -1 contabilidad, -2 comprobante fiscal, -3 autorizacion SMTP pendiente de conciliar.
CREATE OR REPLACE FUNCTION compras.dar_baja_orden_compra(
    p_requerimiento integer, p_orden integer, p_version integer, p_usuario varchar
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $baja$
DECLARE
    vinculo compras.requerimiento_reclamo_prestacional%ROWTYPE;
    aviso compras.requerimiento_autorizacion_notificacion%ROWTYPE;
    estado_oc integer;
    estado_cotizar integer;
    fecha_rp timestamp;
    detalles jsonb;
    usuario varchar(100);
    orden record;
    v_cuit varchar;
    imputada boolean;
    consulta_completa boolean := false;
BEGIN
    IF NULLIF(btrim(p_usuario), '') IS NULL OR length(p_usuario) > 100 THEN
        RETURN 0;
    END IF;

    usuario := btrim(p_usuario);
    PERFORM compras.bloquear_requerimiento_reclamo_prestacional(p_requerimiento);
    PERFORM compras.bloquear_filas_orden(p_requerimiento);
    SELECT id INTO STRICT estado_oc FROM compras.listar_estados_requerimiento()
     WHERE descripcion = 'ORDEN DE COMPRA';
    SELECT id INTO STRICT estado_cotizar FROM compras.listar_estados_requerimiento()
     WHERE descripcion IN ('A COTIZAR', 'ENVIADO A COTIZAR');
    IF NOT EXISTS (SELECT 1 FROM compras.requerimiento WHERE id_requerimiento = p_requerimiento
                    AND estado = estado_oc AND baja_fecha IS NULL) THEN
        RETURN 0;
    END IF;

    PERFORM 1 FROM compras.orden_compra
     WHERE id_orden_compra = p_orden AND id_requerimiento = p_requerimiento
       AND baja_fecha IS NULL AND version_edicion = p_version FOR UPDATE;
    IF NOT FOUND THEN
        RETURN 0;
    END IF;

    -- Mismos datos de origen y tipo de presupuesto empresa (3) que la consulta del portal.
    SELECT * INTO STRICT orden FROM compras.orden_por_requerimiento(p_requerimiento, 3);
    SELECT * INTO vinculo FROM compras.requerimiento_reclamo_prestacional
     WHERE id_requerimiento = p_requerimiento;
    IF orden.tipo_documento = 3 THEN
        IF FOUND OR NOT EXISTS (SELECT 1 FROM compras.orden_compra o JOIN compras.requerimiento_presupuesto p
                ON p.id_requerimiento_presupuesto = o.id_presupuesto AND p.id_requerimiento = o.id_requerimiento
               WHERE o.id_orden_compra = p_orden AND p.empresa_adjudicada AND p.baja_fecha IS NULL) THEN
            RAISE EXCEPTION 'El origen de la OC de Empresa no concuerda con la adjudicacion vigente.';
        END IF;
    ELSIF orden.tipo_documento IS DISTINCT FROM 1 OR vinculo.id_reclamo_prestacional IS NULL
        OR vinculo.id_reclamo_prestacional IS DISTINCT FROM orden.id_reclamo_prestacional
        OR vinculo.estado IS DISTINCT FROM 'VINCULADO' OR vinculo.baja_fecha IS NOT NULL
        OR vinculo.baja_usr IS NOT NULL OR vinculo.token_reserva IS NOT NULL OR vinculo.ultimo_error IS NOT NULL
        OR NOT EXISTS (SELECT 1 FROM autorizaciones.reclamos_prestacionales rp
            WHERE rp.id = vinculo.id_reclamo_prestacional AND rp.baja_fecha IS NULL) THEN
        RAISE EXCEPTION 'El vinculo del RP de esta OC requiere conciliacion.';
    END IF;
    v_cuit := replace(btrim(CASE WHEN orden.tipo_documento = 3 THEN orden.empresa_cuit
                               ELSE orden.prestador_cuit_actual END), '-', '');
    IF v_cuit !~ '^[0-9]{11}$' THEN
        v_cuit := NULL;
    END IF;

    -- Las OC historicas de Liquidaciones pueden tener el mismo numero.
    IF EXISTS (
        SELECT 1 FROM public.liquidacion l
        LEFT JOIN public.prestador pr ON pr.id_prestador = l.id_prestador
         WHERE l.id_orden_compra = p_orden AND l.alta_fecha >= orden.alta_fecha AND l.baja_fecha IS NULL
           AND (replace(btrim(pr.cuit), '-', '') = v_cuit
                OR (v_cuit IS NULL AND l.id_prestador = orden.id_prestador))
    ) THEN
        RETURN -1;
    END IF;

    IF orden.id_reclamo_prestacional > 0 AND v_cuit IS NOT NULL THEN
        -- Consulta Gral puede usar temporales. Como el lector JDBC de seguimiento,
        -- revertir solo esta lectura antes de confirmar la baja en la misma conexion.
        BEGIN
            SELECT EXISTS (
                SELECT 1 FROM compras.orden_consulta_contable(p_orden, orden.id_reclamo_prestacional, v_cuit, 3) c
                 WHERE c.id_liquidacion > 0 OR c.id_orden_pago > 0
            ) INTO imputada;
            consulta_completa := true;
            RAISE SQLSTATE 'P0701' USING MESSAGE = 'Fin de lectura contable de la OC.';
        EXCEPTION WHEN SQLSTATE 'P0701' THEN
            IF NOT consulta_completa THEN RAISE; END IF;
        END;
        IF imputada THEN RETURN -1; END IF;
    END IF;

    UPDATE compras.orden_compra SET baja_fecha = LOCALTIMESTAMP, baja_usr = btrim(p_usuario),
                                    version_edicion = version_edicion + 1
     WHERE id_orden_compra = p_orden AND id_requerimiento = p_requerimiento
       AND baja_fecha IS NULL AND version_edicion = p_version;
    IF NOT FOUND THEN RETURN 0; END IF;

    SELECT * INTO aviso FROM compras.requerimiento_autorizacion_notificacion
     WHERE id_requerimiento = p_requerimiento FOR UPDATE;
    IF FOUND THEN
        IF aviso.estado_envio IS DISTINCT FROM 'ENVIADO' OR aviso.fecha_resultado IS NULL
           OR (aviso.resultado_smtp IS NOT NULL AND aviso.resultado_smtp <> 'ACEPTADO') THEN
            RAISE EXCEPTION 'El resultado del correo de autorizacion requiere conciliacion.' USING ERRCODE = 'P4006';
        END IF;
        DELETE FROM compras.requerimiento_autorizacion_notificacion
         WHERE id_requerimiento = p_requerimiento AND token = aviso.token;
    END IF;

    INSERT INTO compras.orden_compra_reapertura
       (id_orden_compra, id_reclamo_prestacional, estado_origen, estado_destino, transaccion_id,
        notificacion_autorizacion)
    VALUES (p_orden, vinculo.id_reclamo_prestacional, estado_oc, estado_cotizar, txid_current(),
            CASE WHEN aviso.id_requerimiento IS NOT NULL THEN to_jsonb(aviso) END);
    PERFORM compras.ciclo_recreacion_rp(p_requerimiento);

    IF vinculo.id_reclamo_prestacional IS NOT NULL THEN
        PERFORM compras.validar_dependencias_reapertura_rp(p_requerimiento, vinculo.id_reclamo_prestacional);
        IF autorizaciones.borra_reclamo_prestacional(vinculo.id_reclamo_prestacional, usuario) IS DISTINCT FROM 1 THEN
            RAISE EXCEPTION 'Autorizaciones no confirmo la baja del RP.';
        END IF;
        SELECT rp.baja_fecha INTO STRICT fecha_rp FROM autorizaciones.reclamos_prestacionales rp
         WHERE rp.id = vinculo.id_reclamo_prestacional AND rp.baja_usr = usuario AND rp.baja_fecha IS NOT NULL;
        -- El trigger de Autorizaciones sincroniza el vinculo; en instalaciones sin ese
        -- trigger se completa bajo los mismos bloqueos y se verifica el resultado.
        UPDATE compras.requerimiento_reclamo_prestacional
           SET estado = 'BAJA', baja_fecha = fecha_rp, baja_usr = usuario, modi_fecha = now(), modi_usr = usuario
         WHERE id_requerimiento = p_requerimiento AND estado = 'VINCULADO'
           AND id_reclamo_prestacional = vinculo.id_reclamo_prestacional AND baja_fecha IS NULL;
        SELECT * INTO STRICT vinculo FROM compras.requerimiento_reclamo_prestacional
         WHERE id_requerimiento = p_requerimiento AND id_reclamo_prestacional = orden.id_reclamo_prestacional
           AND estado = 'BAJA' AND baja_fecha = fecha_rp AND baja_usr = usuario
           AND token_reserva IS NULL AND ultimo_error IS NULL;
        SELECT jsonb_agg(jsonb_build_object('id_detalle', id_detalle, 'id_prestador', id_prestador,
                    'precio_unitario_estimado', precio_unitario_estimado,
                    'precio_total_estimado', precio_total_estimado) ORDER BY id_detalle)
          INTO detalles FROM compras.requerimiento_detalle
         WHERE id_requerimiento = p_requerimiento AND baja_fecha IS NULL;
        INSERT INTO compras.requerimiento_reclamo_prestacional_historial
            SELECT vinculo.*, clock_timestamp(), usuario, estado_oc, estado_cotizar, txid_current(),
                   jsonb_build_object('detalles', detalles, 'presupuestos_empresa', '[]'::jsonb);
        DELETE FROM compras.requerimiento_reclamo_prestacional
         WHERE id_requerimiento = p_requerimiento AND id_reclamo_prestacional = orden.id_reclamo_prestacional
           AND estado = 'BAJA';
        IF NOT FOUND THEN RAISE EXCEPTION 'No se pudo liberar el vinculo del RP.'; END IF;
    END IF;

    UPDATE compras.requerimiento SET estado = estado_cotizar, modi_fecha = now(), modi_usr = usuario
     WHERE id_requerimiento = p_requerimiento AND estado = estado_oc AND baja_fecha IS NULL;
    IF NOT FOUND THEN RAISE EXCEPTION 'No se pudo reabrir el requerimiento.'; END IF;
    UPDATE compras.requerimiento_detalle
       SET id_prestador = NULL, precio_unitario_estimado = NULL, precio_total_estimado = NULL,
           modi_fecha = now(), modi_usr = usuario
     WHERE id_requerimiento = p_requerimiento AND baja_fecha IS NULL
       AND (id_prestador IS NOT NULL OR precio_unitario_estimado IS NOT NULL OR precio_total_estimado IS NOT NULL);
    UPDATE compras.requerimiento_presupuesto SET empresa_adjudicada = false
     WHERE id_requerimiento = p_requerimiento AND baja_fecha IS NULL AND empresa_adjudicada;
    IF NOT EXISTS (SELECT 1 FROM compras.requerimiento
                   WHERE id_requerimiento = p_requerimiento AND estado = estado_cotizar AND baja_fecha IS NULL)
       OR EXISTS (SELECT 1 FROM compras.requerimiento_presupuesto
                   WHERE id_requerimiento = p_requerimiento AND baja_fecha IS NULL AND empresa_adjudicada)
       OR EXISTS (SELECT 1 FROM compras.requerimiento_detalle
                   WHERE id_requerimiento = p_requerimiento AND baja_fecha IS NULL
                     AND (id_prestador IS NOT NULL OR precio_unitario_estimado IS NOT NULL OR precio_total_estimado IS NOT NULL))
       OR EXISTS (SELECT 1 FROM compras.requerimiento_reclamo_prestacional WHERE id_requerimiento = p_requerimiento)
       OR EXISTS (SELECT 1 FROM compras.requerimiento_autorizacion_notificacion WHERE id_requerimiento = p_requerimiento) THEN
        RAISE EXCEPTION 'No se pudo confirmar la reapertura del requerimiento.';
    END IF;
    RETURN 1;
EXCEPTION
    -- PL/pgSQL revierte TODAS las escrituras de este bloque antes de informar el rechazo.
    WHEN SQLSTATE 'P4004' THEN RETURN -1;
    WHEN SQLSTATE 'P4005' THEN RETURN -2;
    WHEN SQLSTATE 'P4006' THEN RETURN -3;
END;
$baja$;

-- Las empresas vuelven a ENVIADO A COTIZAR tras la baja. Para su siguiente
-- autorizacion se reutilizan las mismas validaciones fiscales y de adjudicacion
-- que se aplican al primer envio desde PENDIENTE.
DO $autorizar_empresa$
DECLARE
    funcion regprocedure := to_regprocedure('compras.validar_requerimiento_fila()');
    cuerpo text;
    anterior text := 'OLD.estado = 1 AND NEW.estado = 6';
    nuevo text := '(OLD.estado = 1 OR (OLD.estado = 2 AND compras.empresa_reabierta_por_orden(OLD.id_requerimiento))) AND NEW.estado = 6';
BEGIN
    IF funcion IS NULL THEN RETURN; END IF;
    cuerpo := pg_get_functiondef(funcion);
    IF strpos(cuerpo, nuevo) > 0 THEN RETURN; END IF;
    IF length(cuerpo) - length(replace(cuerpo, anterior, '')) <> 2 * length(anterior) THEN
        RAISE EXCEPTION 'Revisar las guardas de autorizacion de empresa de validar_requerimiento_fila.';
    END IF;
    EXECUTE replace(cuerpo, anterior, nuevo);
END;
$autorizar_empresa$;

-- 20261120_09_correo_orden_compra.sql

SET LOCAL lock_timeout = '5s';
LOCK TABLE compras.orden_compra IN ACCESS EXCLUSIVE MODE;

-- Aceptar el nombre usado en algunas instalaciones y conservar la hora si se registro.
DO $fecha$
DECLARE
    anterior regtype;
    actual regtype;
BEGIN
    SELECT atttypid::regtype INTO anterior FROM pg_attribute
     WHERE attrelid = 'compras.orden_compra'::regclass AND NOT attisdropped AND attname = 'fecha_mail_proveedor';
    SELECT atttypid::regtype INTO actual FROM pg_attribute
     WHERE attrelid = 'compras.orden_compra'::regclass AND NOT attisdropped AND attname = 'fecha_email_proveedor';
    IF anterior NOT IN ('date'::regtype, 'timestamp'::regtype)
       OR actual NOT IN ('date'::regtype, 'timestamp'::regtype) THEN
        RAISE EXCEPTION 'Tipo de fecha de email de proveedor incompatible con date o timestamp sin zona.';
    END IF;
    IF actual IS NULL AND anterior IS NOT NULL THEN
        ALTER TABLE compras.orden_compra RENAME COLUMN fecha_mail_proveedor TO fecha_email_proveedor;
        actual := anterior;
        anterior := NULL;
    END IF;
    IF actual IS NULL THEN
        ALTER TABLE compras.orden_compra ADD COLUMN fecha_email_proveedor timestamp without time zone;
    ELSIF actual = 'date'::regtype THEN
        ALTER TABLE compras.orden_compra ALTER COLUMN fecha_email_proveedor TYPE timestamp without time zone;
    END IF;
    IF anterior IS NOT NULL THEN
        IF EXISTS (SELECT 1 FROM compras.orden_compra
                    WHERE fecha_email_proveedor IS NOT NULL AND fecha_mail_proveedor IS NOT NULL
                      AND CASE WHEN 'date'::regtype IN (actual, anterior)
                               THEN fecha_email_proveedor::date <> fecha_mail_proveedor::date
                               ELSE fecha_email_proveedor <> fecha_mail_proveedor END) THEN
            RAISE EXCEPTION 'Existen dos fechas de envio distintas para la misma OC; revisar antes de migrar.';
        END IF;
        UPDATE compras.orden_compra SET fecha_email_proveedor = fecha_mail_proveedor
         WHERE fecha_mail_proveedor IS NOT NULL AND (fecha_email_proveedor IS NULL OR actual = 'date'::regtype);
        ALTER TABLE compras.orden_compra DROP COLUMN fecha_mail_proveedor RESTRICT;
    END IF;
END;
$fecha$;

ALTER TABLE compras.orden_compra
    ALTER COLUMN fecha_email_proveedor DROP DEFAULT,
    ALTER COLUMN fecha_email_proveedor DROP NOT NULL,
    ADD COLUMN IF NOT EXISTS email_proveedor_reserva varchar(100),
    ADD COLUMN IF NOT EXISTS email_proveedor_estado varchar(12),
    ADD COLUMN IF NOT EXISTS email_proveedor_usr varchar(100),
    ADD COLUMN IF NOT EXISTS email_proveedor_reserva_fecha timestamp without time zone;

CREATE OR REPLACE FUNCTION compras.orden_estado_mail_proveedor(p_requerimiento integer, p_orden integer)
RETURNS TABLE (fecha_email_proveedor timestamp without time zone, estado varchar)
LANGUAGE sql STABLE AS $estado$
    SELECT o.fecha_email_proveedor,
           CASE WHEN o.fecha_email_proveedor IS NOT NULL THEN 'ENVIADO'
                ELSE COALESCE(o.email_proveedor_estado, 'PENDIENTE') END::varchar
      FROM compras.orden_compra o
     WHERE o.id_requerimiento = p_requerimiento AND o.id_orden_compra = p_orden AND o.baja_fecha IS NULL;
$estado$;

-- La reserva se confirma en una transaccion corta antes de contactar SMTP.
CREATE OR REPLACE FUNCTION compras.orden_reservar_mail_proveedor(
    p_requerimiento integer, p_orden integer, p_version integer, p_prestador integer, p_token varchar, p_usuario varchar
)
RETURNS integer LANGUAGE plpgsql AS $reserva$
BEGIN
    IF NULLIF(btrim(p_usuario), '') IS NULL OR length(p_usuario) > 100
       OR NULLIF(btrim(p_token), '') IS NULL OR length(p_token) > 100 THEN
        RETURN 0;
    END IF;
    UPDATE compras.orden_compra o
       SET email_proveedor_reserva = p_token, email_proveedor_estado = 'EN_PROCESO',
           email_proveedor_usr = btrim(p_usuario), email_proveedor_reserva_fecha = LOCALTIMESTAMP
      FROM compras.requerimiento r, compras.requerimiento_presupuesto p
     WHERE o.id_requerimiento = p_requerimiento AND o.id_orden_compra = p_orden
       AND o.baja_fecha IS NULL AND o.version_edicion = p_version
       AND o.fecha_email_proveedor IS NULL AND o.email_proveedor_estado IS NULL
       AND r.id_requerimiento = o.id_requerimiento AND r.baja_fecha IS NULL
       AND r.estado = (SELECT id FROM compras.listar_estados_requerimiento() WHERE descripcion = 'ORDEN DE COMPRA')
       AND p.id_requerimiento = r.id_requerimiento AND p.id_requerimiento_presupuesto = o.id_presupuesto
       AND p.baja_fecha IS NULL AND p.tipo_documento = 1 AND p.id_prestador = p_prestador AND p_prestador > 0
       AND EXISTS (SELECT 1 FROM public.prestador pr WHERE pr.id_prestador = p_prestador AND pr.baja_fecha IS NULL)
       AND (SELECT bool_and(d.id_prestador IS NOT DISTINCT FROM p_prestador)
              FROM compras.requerimiento_detalle d WHERE d.id_requerimiento = r.id_requerimiento AND d.baja_fecha IS NULL);
    RETURN FOUND::integer;
END;
$reserva$;

CREATE OR REPLACE FUNCTION compras.orden_finalizar_mail_proveedor(
    p_requerimiento integer, p_orden integer, p_token varchar, p_resultado varchar
)
RETURNS integer LANGUAGE plpgsql AS $resultado$
BEGIN
    IF p_resultado IS NULL OR p_resultado NOT IN ('ENVIADO', 'RECHAZADO', 'INCIERTO') THEN RETURN 0; END IF;
    UPDATE compras.orden_compra
       SET fecha_email_proveedor = CASE WHEN p_resultado = 'ENVIADO' THEN LOCALTIMESTAMP END,
           email_proveedor_estado = CASE WHEN p_resultado <> 'RECHAZADO' THEN p_resultado END,
           email_proveedor_reserva = CASE WHEN p_resultado <> 'RECHAZADO' THEN p_token END
     WHERE id_requerimiento = p_requerimiento AND id_orden_compra = p_orden
       AND email_proveedor_reserva = p_token AND email_proveedor_estado = 'EN_PROCESO'
       AND fecha_email_proveedor IS NULL AND baja_fecha IS NULL;
    IF FOUND THEN RETURN 1; END IF;
    -- Releer tras perder la confirmacion del COMMIT, sin modificar la fecha inicial.
    RETURN EXISTS (SELECT 1 FROM compras.orden_compra
                    WHERE id_requerimiento = p_requerimiento AND id_orden_compra = p_orden
                      AND email_proveedor_reserva = p_token AND email_proveedor_estado = p_resultado)::integer;
END;
$resultado$;

-- Conciliacion administrativa. Verificar que el ejecutor original termino y consultar el
-- registro del relay. ENVIADO exige aceptacion acreditada; RECHAZADO, ningun destinatario
-- aceptado. Si el resultado es parcial o ambiguo, conservar la reserva. En referencia
-- registrar el identificador del evento o ticket, sin direcciones ni contenido del correo.
CREATE TABLE IF NOT EXISTS compras.orden_email_proveedor_conciliacion (
    id_orden_compra integer NOT NULL REFERENCES compras.orden_compra(id_orden_compra),
    token_reserva varchar(100) NOT NULL,
    estado_anterior varchar(12) NOT NULL,
    resultado varchar(12) NOT NULL,
    fecha_email_proveedor timestamp without time zone,
    fecha_conciliacion timestamp without time zone NOT NULL DEFAULT LOCALTIMESTAMP,
    usuario_bd name NOT NULL DEFAULT session_user,
    usuario varchar(100) NOT NULL,
    referencia varchar(250) NOT NULL,
    PRIMARY KEY (id_orden_compra, token_reserva)
);
CREATE OR REPLACE FUNCTION compras.orden_conciliar_mail_proveedor(
    p_requerimiento integer, p_orden integer, p_token varchar, p_estado_anterior varchar,
    p_resultado varchar, p_fecha_email timestamp without time zone, p_usuario varchar, p_referencia varchar
)
RETURNS integer LANGUAGE plpgsql AS $conciliar$
BEGIN
    IF p_estado_anterior IS NULL OR p_estado_anterior NOT IN ('EN_PROCESO','INCIERTO')
       OR p_resultado IS NULL OR p_resultado NOT IN ('ENVIADO','RECHAZADO')
       OR (p_resultado = 'ENVIADO') <> (p_fecha_email IS NOT NULL)
       OR NULLIF(btrim(p_usuario), '') IS NULL OR length(p_usuario) > 100
       OR NULLIF(btrim(p_referencia), '') IS NULL OR length(p_referencia) > 250 THEN RETURN 0; END IF;
    UPDATE compras.orden_compra
       SET fecha_email_proveedor = p_fecha_email,
           email_proveedor_estado = CASE WHEN p_resultado = 'ENVIADO' THEN p_resultado END,
           email_proveedor_reserva = CASE WHEN p_resultado = 'ENVIADO' THEN p_token END
     WHERE id_requerimiento = p_requerimiento AND id_orden_compra = p_orden
       AND email_proveedor_reserva = p_token AND email_proveedor_estado = p_estado_anterior
       AND fecha_email_proveedor IS NULL;
    IF NOT FOUND THEN RETURN 0; END IF;
    INSERT INTO compras.orden_email_proveedor_conciliacion
        (id_orden_compra, token_reserva, estado_anterior, resultado, fecha_email_proveedor, usuario, referencia)
    VALUES (p_orden, p_token, p_estado_anterior, p_resultado, p_fecha_email, btrim(p_usuario), btrim(p_referencia));
    RETURN 1;
END;
$conciliar$;
REVOKE ALL ON FUNCTION compras.orden_conciliar_mail_proveedor(integer,integer,varchar,varchar,varchar,timestamp,varchar,varchar)
    FROM PUBLIC;

-- La edicion de entrega, detalle comercial y baja comprueban/modifican version_edicion.
-- Su transaccion completa debe retroceder si el SMTP esta procesando el PDF de esa version.
CREATE OR REPLACE FUNCTION compras.proteger_orden_envio_email() RETURNS trigger LANGUAGE plpgsql AS $proteccion$
BEGIN
    IF OLD.email_proveedor_estado = 'EN_PROCESO'
       AND (NEW.version_edicion IS DISTINCT FROM OLD.version_edicion OR NEW.baja_fecha IS DISTINCT FROM OLD.baja_fecha) THEN
        RAISE EXCEPTION 'La Orden de Compra tiene un envio de correo en curso.' USING ERRCODE = 'P4008';
    END IF;
    RETURN NEW;
END;
$proteccion$;
DROP TRIGGER IF EXISTS proteger_orden_envio_email ON compras.orden_compra;
CREATE TRIGGER proteger_orden_envio_email BEFORE UPDATE OF version_edicion, baja_fecha ON compras.orden_compra
    FOR EACH ROW EXECUTE PROCEDURE compras.proteger_orden_envio_email();

-- 20261120_10_prestador_email_orden_compra.sql

ALTER TABLE public.prestador
    ADD COLUMN IF NOT EXISTS email_orden_compra varchar(254);

-- 20261120_11_descripciones_productos_orden.sql

SET LOCAL lock_timeout = '5s';

-- El nombre y el troquel originales del medicamento historico identifican el producto.
-- NULL conserva la presentacion habitual (nombre y presentacion del catalogo).
ALTER TABLE compras.requerimiento_detalle ADD COLUMN IF NOT EXISTS descripcion_orden varchar(500);

CREATE OR REPLACE FUNCTION compras.orden_descripciones_prestaciones(
    p_requerimiento integer, p_orden integer DEFAULT NULL
)
RETURNS TABLE (id_detalle integer, descripcion varchar)
LANGUAGE sql STABLE AS $func$
    SELECT d.id_detalle, (CASE d.tipo_item
        WHEN 'NOMENCLADOR' THEN COALESCE(NULLIF(btrim(d.descripcion_nomenclador), ''), n.descripcion)
        WHEN 'MEDICAMENTO' THEN COALESCE(d.descripcion_orden,
            concat_ws(' ', NULLIF(btrim(m.nombre), ''), NULLIF(btrim(m.presentacion), '')))
        WHEN 'OBSERVACION' THEN d.observaciones
    END)::varchar
    FROM compras.requerimiento_detalle d
    LEFT JOIN autorizaciones.nomenclador n ON n.id_prestacion = d.id_prestacion
    LEFT JOIN public.medicamentos m ON m.id_medicamento = d.id_medicamento
    WHERE d.id_requerimiento = p_requerimiento AND d.baja_fecha IS NULL
      AND ((d.tipo_item = 'NOMENCLADOR' AND n.id_prestacion IS NOT NULL)
        OR (d.tipo_item = 'MEDICAMENTO' AND m.id_medicamento IS NOT NULL)
        OR d.tipo_item = 'OBSERVACION')
      AND (p_orden IS NULL OR EXISTS (
          SELECT 1 FROM compras.orden_compra o
          JOIN compras.orden_compra_detalle od ON od.id_orden_compra = o.id_orden_compra
          WHERE o.id_orden_compra = p_orden AND o.id_requerimiento = p_requerimiento
            AND o.baja_fecha IS NULL AND od.id_requerimiento_detalle = d.id_detalle));
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_descripcion_prestacion_orden(
    p_orden integer, p_detalle integer, p_descripcion varchar, p_usuario varchar
)
RETURNS integer LANGUAGE plpgsql VOLATILE AS $func$
DECLARE
    filas integer;
BEGIN
    UPDATE compras.requerimiento_detalle d
       SET descripcion_nomenclador = CASE WHEN d.tipo_item = 'NOMENCLADOR'
               THEN btrim(p_descripcion) ELSE d.descripcion_nomenclador END,
           descripcion_orden = CASE WHEN d.tipo_item = 'MEDICAMENTO'
               THEN btrim(p_descripcion) ELSE d.descripcion_orden END,
           observaciones = CASE WHEN d.tipo_item = 'OBSERVACION'
               THEN btrim(p_descripcion) ELSE d.observaciones END,
           modi_fecha = now(), modi_usr = p_usuario
     WHERE d.id_detalle = p_detalle AND d.baja_fecha IS NULL
       AND length(btrim(p_descripcion)) BETWEEN 1 AND 500
       AND NULLIF(btrim(p_usuario), '') IS NOT NULL
       AND EXISTS (SELECT 1 FROM compras.orden_descripciones_prestaciones(d.id_requerimiento, p_orden) e
                   WHERE p_orden IS NOT NULL AND e.id_detalle = p_detalle);
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

-- Algunas instalaciones conservan el trigger general de detalle. Habilita exclusivamente
-- la descripcion de un renglon de una OC que el mismo operador acaba de emitir/versionar.
DO $adaptar$
DECLARE
    oid_func oid := to_regprocedure('compras.validar_requerimiento_detalle_fila()');
    definicion text;
    guarda text := $guarda$
    IF TG_OP = 'UPDATE' AND OLD.baja_fecha IS NULL AND NEW.modi_fecha = now()
       AND NULLIF(btrim(NEW.modi_usr), '') IS NOT NULL
       AND OLD.tipo_item IN ('NOMENCLADOR', 'MEDICAMENTO', 'OBSERVACION') THEN
      DECLARE
        campo text := CASE OLD.tipo_item WHEN 'MEDICAMENTO' THEN 'descripcion_orden'
                        WHEN 'OBSERVACION' THEN 'observaciones' ELSE 'descripcion_nomenclador' END;
        anterior jsonb := to_jsonb(OLD);
        nueva jsonb := to_jsonb(NEW);
      BEGIN
        IF length(btrim(nueva ->> campo)) BETWEEN 1 AND 500
         AND (nueva ->> campo) IS DISTINCT FROM (anterior ->> campo)
         AND (nueva - 'modi_fecha' - 'modi_usr' - campo) = (anterior - 'modi_fecha' - 'modi_usr' - campo)
         AND EXISTS (
          SELECT 1 FROM compras.orden_compra o
          JOIN compras.orden_compra_detalle od ON od.id_orden_compra = o.id_orden_compra
          JOIN compras.requerimiento r ON r.id_requerimiento = o.id_requerimiento
          WHERE o.id_requerimiento = OLD.id_requerimiento AND od.id_requerimiento_detalle = OLD.id_detalle
            AND o.baja_fecha IS NULL AND r.baja_fecha IS NULL AND o.xmin::text::bigint = txid_current() % 4294967296
            AND COALESCE(o.modi_usr, o.alta_usr) = NEW.modi_usr) THEN
            RETURN NEW;
        END IF;
      END;
    END IF;
$guarda$;
BEGIN
    IF oid_func IS NULL OR NOT EXISTS (
        SELECT 1 FROM pg_trigger WHERE tgrelid = 'compras.requerimiento_detalle'::regclass
          AND tgfoid = oid_func AND NOT tgisinternal) THEN RETURN; END IF;
    definicion := pg_get_functiondef(oid_func);
    IF strpos(definicion, guarda) > 0 THEN RETURN; END IF;
    IF definicion !~ E'\nBEGIN[[:blank:]]*\r?\n' THEN
        RAISE EXCEPTION 'Revisar el validador de detalle instalado antes de aplicar la edicion de OC.';
    END IF;
    EXECUTE regexp_replace(definicion, E'\nBEGIN[[:blank:]]*\r?\n', E'\nBEGIN\n' || guarda);
END;
$adaptar$;

-- 20261125_busqueda_requerimientos_por_rp.sql

CREATE OR REPLACE FUNCTION compras.consulta_requerimientos_paginados(
    p_estado integer,
    p_sector integer,
    p_cuil varchar,
    p_integrante integer,
    p_tercerizadora varchar,
    p_recupero boolean,
    p_surge boolean,
    p_texto varchar,
    p_desde date,
    p_hasta date,
    p_requerimiento integer,
    p_anulado integer,
    p_estado_rp integer,
    p_limite integer,
    p_offset bigint,
    p_id_rp integer,
    p_orden_rp boolean
)
RETURNS TABLE (
    id compras.requerimiento.id_requerimiento%TYPE,
    alta_fecha compras.requerimiento.alta_fecha%TYPE,
    alta_usr compras.requerimiento.alta_usr%TYPE,
    modi_fecha compras.requerimiento.modi_fecha%TYPE,
    modi_usr compras.requerimiento.modi_usr%TYPE,
    baja_fecha compras.requerimiento.baja_fecha%TYPE,
    baja_usr compras.requerimiento.baja_usr%TYPE,
    afiliado_cuil_titular compras.requerimiento.afiliado_cuil_titular%TYPE,
    afiliado_int compras.requerimiento.afiliado_int%TYPE,
    afiliado_id_ospim public.afiliado.id_ospim%TYPE,
    afiliado_nombre public.afiliado.nombre%TYPE,
    afiliado_apellido public.afiliado.apellido%TYPE,
    afiliado_nombre_apellido varchar,
    afiliado_documento_tipo public.afiliado.documento_tipo%TYPE,
    afiliado_documento_nro public.afiliado.docu_numero%TYPE,
    afiliado_documento varchar,
    afiliado_direccion varchar,
    afiliado_localidad varchar,
    afiliado_provincia varchar,
    afiliado_celular varchar,
    afiliado_telefono varchar,
    afiliado_email public.afiliado.email%TYPE,
    afiliado_id_seccional public.afiliado.id_seccional%TYPE,
    afiliado_seccional_descripcion public.seccional.descripcion%TYPE,
    id_sector compras.requerimiento.id_sector%TYPE,
    sector_descripcion compras.sector_requerimiento.descripcion%TYPE,
    requiere_afiliado compras.sector_requerimiento.requiere_afiliado%TYPE,
    cargo_ospim compras.requerimiento.cargo_ospim%TYPE,
    cargo_tercerizadora compras.requerimiento.cargo_tercerizadora%TYPE,
    id_tercerizadora compras.requerimiento.id_tercerizadora%TYPE,
    recupero compras.requerimiento.recupero%TYPE,
    surge compras.requerimiento.surge%TYPE,
    legales compras.requerimiento.legales%TYPE,
    observaciones compras.requerimiento.observaciones%TYPE,
    observacion_interna compras.requerimiento.observacion_interna%TYPE,
    motivo_baja compras.requerimiento.motivo_baja%TYPE,
    id_estado compras.requerimiento.estado%TYPE,
    estado_descripcion varchar,
    total_registros bigint
)
LANGUAGE sql STABLE AS $func$
SELECT rb.*, count(*) OVER () AS total_registros
FROM (
    SELECT * FROM compras.consulta_requerimientos(
        p_estado, p_sector, p_cuil, p_integrante, p_tercerizadora, p_recupero,
        p_surge, p_texto, p_desde, p_hasta, p_requerimiento, p_anulado
    )
    UNION ALL
    SELECT * FROM compras.consulta_requerimientos(
        p_estado_rp, p_sector, p_cuil, p_integrante, p_tercerizadora, p_recupero,
        p_surge, p_texto, p_desde, p_hasta, p_requerimiento, p_anulado
    ) WHERE p_estado_rp IS NOT NULL
) rb
LEFT JOIN compras.requerimiento_reclamo_prestacional v
       ON v.id_requerimiento = rb.id AND v.estado = 'VINCULADO' AND v.id_reclamo_prestacional > 0
WHERE p_id_rp IS NULL OR v.id_reclamo_prestacional = p_id_rp
ORDER BY CASE WHEN p_orden_rp THEN v.id_reclamo_prestacional END DESC NULLS LAST, rb.id DESC
LIMIT p_limite OFFSET p_offset;
$func$;

-- 20261126_cantidad_adjudicada.sql

-- NULL identifica un detalle que todavia conserva su cantidad solicitada.
ALTER TABLE compras.requerimiento_detalle
    ADD COLUMN IF NOT EXISTS cantidad_solicitada integer,
    ADD COLUMN IF NOT EXISTS baja_por_adjudicacion boolean;

ALTER TABLE compras.requerimiento_detalle
    DROP CONSTRAINT IF EXISTS ck_compras_detalle_cantidad,
    ADD CONSTRAINT ck_compras_detalle_cantidad CHECK (
        cantidad IS NOT NULL AND (cantidad_solicitada IS NULL OR cantidad_solicitada > 0)
        AND (cantidad > 0 OR (
            cantidad = 0 AND cantidad_solicitada IS NOT NULL
            AND id_prestador IS NOT NULL AND id_prestador > 0
            AND precio_unitario_estimado IS NOT NULL AND precio_unitario_estimado = 0
            AND precio_total_estimado IS NOT NULL AND precio_total_estimado = 0
        ))
        AND (baja_por_adjudicacion IS NOT TRUE OR (
            baja_fecha IS NOT NULL AND baja_usr IS NOT NULL AND cantidad = 0
        ))
    );

CREATE OR REPLACE FUNCTION compras.listar_detalles_omitidos_por_adjudicacion(
    p_requerimiento integer, p_prestador integer)
RETURNS TABLE (id_detalle integer, id_prestacion integer) LANGUAGE sql STABLE AS $func$
    SELECT d.id_detalle, d.id_prestacion
      FROM compras.requerimiento_detalle d
     WHERE d.id_requerimiento = p_requerimiento AND d.id_prestador = p_prestador
       AND d.baja_por_adjudicacion IS TRUE AND d.baja_fecha IS NOT NULL;
$func$;

-- Solo para comparar presupuestos. Las bajas manuales quedan fuera aun si tienen una oferta.
CREATE OR REPLACE FUNCTION compras.listar_omitidos_ofertados_comparativa(
    p_requerimiento integer, p_ganador integer)
RETURNS TABLE (id_detalle integer, id_prestacion integer, codigo text, descripcion text)
LANGUAGE sql STABLE AS $func$
    SELECT d.id_detalle, d.id_prestacion, n.codigo::text, n.descripcion::text
      FROM compras.requerimiento_detalle d
      JOIN autorizaciones.nomenclador n ON n.id_prestacion = d.id_prestacion
     WHERE d.id_requerimiento = p_requerimiento AND d.id_prestador = p_ganador
       AND d.cantidad = 0 AND (d.baja_fecha IS NULL OR d.baja_por_adjudicacion IS TRUE)
       AND EXISTS (
           SELECT 1 FROM compras.listar_comparativas(p_requerimiento, 0, false) c
           JOIN compras.requerimiento_comparativa_detalle cd ON cd.id_comparativa = c.id_comparativa
           WHERE cd.id_prestacion = d.id_prestacion AND cd.cantidad > 0 AND cd.importe_unitario >= 0
             AND (btrim(n.codigo) <> '9999009' OR cd.importe_unitario > 0))
     ORDER BY d.id_detalle;
$func$;

-- La recuperacion manual de una comparativa no debe borrar la oferta de un
-- renglon que volvera con la reapertura, aunque se trate de otro prestador.
CREATE OR REPLACE FUNCTION compras.listar_detalles_comparativa_reparables(
    p_comparativa integer, p_requerimiento integer)
RETURNS TABLE (id_detalle integer, id_prestacion integer, cantidad integer, importe_unitario numeric,
               codigo text, descripcion text, baja_real boolean) LANGUAGE sql STABLE AS $func$
    SELECT cd.*
      FROM compras.listar_detalles_comparativa(p_comparativa, p_requerimiento) cd
     WHERE NOT EXISTS (SELECT 1 FROM compras.requerimiento_detalle d
                        WHERE d.id_requerimiento = p_requerimiento AND d.id_prestacion = cd.id_prestacion
                          AND d.baja_por_adjudicacion IS TRUE AND d.baja_fecha IS NOT NULL)
     ORDER BY cd.id_prestacion;
$func$;

CREATE OR REPLACE FUNCTION compras.tiene_cantidades_adjudicadas(p_requerimiento integer)
RETURNS boolean LANGUAGE sql STABLE AS $func$
    SELECT EXISTS (
        SELECT 1 FROM compras.requerimiento_detalle
        WHERE id_requerimiento = p_requerimiento AND baja_fecha IS NULL
          AND cantidad_solicitada IS NOT NULL
    );
$func$;

CREATE OR REPLACE FUNCTION compras.actualizar_detalle_adjudicado(
    p_cantidad integer, p_unitario numeric, p_total numeric, p_prestador integer,
    p_usuario varchar, p_requerimiento integer, p_detalle integer)
RETURNS integer LANGUAGE plpgsql AS $func$
DECLARE
    filas integer;
BEGIN
    IF p_cantidad IS NULL OR p_cantidad < 0 OR p_unitario IS NULL OR p_unitario < 0
       OR p_unitario <> round(p_unitario, 2) OR (p_cantidad = 0 AND p_unitario <> 0)
       OR p_total IS DISTINCT FROM round(p_cantidad * p_unitario, 2)
       OR p_prestador IS NULL OR p_prestador <= 0 THEN
        RAISE EXCEPTION 'Los datos del detalle adjudicado estan incompletos o son inconsistentes.';
    END IF;

    UPDATE compras.requerimiento_detalle
       SET cantidad_solicitada = coalesce(cantidad_solicitada, cantidad),
           cantidad = p_cantidad, precio_unitario_estimado = p_unitario,
           precio_total_estimado = p_total, id_prestador = p_prestador,
           baja_por_adjudicacion = CASE WHEN p_cantidad = 0 THEN true END,
           baja_fecha = CASE WHEN p_cantidad = 0 THEN now() END,
           baja_usr = CASE WHEN p_cantidad = 0 THEN p_usuario END,
           modi_fecha = now(), modi_usr = p_usuario
     WHERE id_requerimiento = p_requerimiento AND id_detalle = p_detalle
       AND baja_fecha IS NULL;
    GET DIAGNOSTICS filas = ROW_COUNT;
    RETURN filas;
END;
$func$;

-- RP y OC reabren quitando el ganador de los detalles. Una edicion que ademas
-- cambia expresamente la cantidad conserva el nuevo valor.
CREATE OR REPLACE FUNCTION compras.restaurar_cantidad_solicitada()
RETURNS trigger LANGUAGE plpgsql AS $func$
BEGIN
    IF NEW.cantidad IS NOT DISTINCT FROM OLD.cantidad THEN
        NEW.cantidad := OLD.cantidad_solicitada;
    END IF;
    NEW.cantidad_solicitada := NULL;
    NEW.precio_total_estimado := round(NEW.cantidad * NEW.precio_unitario_estimado, 2);
    RETURN NEW;
END;
$func$;

DROP TRIGGER IF EXISTS tr_compras_detalle_restaurar_cantidad ON compras.requerimiento_detalle;
CREATE TRIGGER tr_compras_detalle_restaurar_cantidad
BEFORE UPDATE OF id_prestador ON compras.requerimiento_detalle
FOR EACH ROW WHEN (OLD.cantidad_solicitada IS NOT NULL AND NEW.id_prestador IS NULL)
EXECUTE PROCEDURE compras.restaurar_cantidad_solicitada();

-- Al volver a cotizar, recuperar la cantidad solicitada de cada renglon del cierre.
-- Una baja manual sigue archivada aunque el renglon antes tuviera adjudicacion.
CREATE OR REPLACE FUNCTION compras.reactivar_omitidos_al_reabrir()
RETURNS trigger LANGUAGE plpgsql AS $func$
BEGIN
    IF EXISTS (SELECT 1 FROM compras.listar_estados_requerimiento()
                WHERE id = OLD.estado AND descripcion IN ('COTIZADO', 'RECLAMO (RP)', 'PARA AUTORIZAR', 'AUTORIZADO', 'ORDEN DE COMPRA'))
       AND EXISTS (SELECT 1 FROM compras.listar_estados_requerimiento()
                    WHERE id = NEW.estado AND descripcion IN ('A COTIZAR','ENVIADO A COTIZAR')) THEN
        UPDATE compras.requerimiento_detalle
           SET baja_por_adjudicacion = NULL, baja_fecha = NULL, baja_usr = NULL,
               id_prestador = NULL, precio_unitario_estimado = NULL, precio_total_estimado = NULL,
               modi_fecha = now(), modi_usr = NEW.modi_usr
         WHERE id_requerimiento = NEW.id_requerimiento AND cantidad_solicitada IS NOT NULL
           AND (baja_fecha IS NULL OR baja_por_adjudicacion IS TRUE);
    END IF;
    RETURN NEW;
END;
$func$;

DROP TRIGGER IF EXISTS tr_compras_reactivar_omitidos ON compras.requerimiento;
CREATE TRIGGER tr_compras_reactivar_omitidos
AFTER UPDATE OF estado ON compras.requerimiento
FOR EACH ROW WHEN (OLD.estado IS DISTINCT FROM NEW.estado AND NEW.baja_fecha IS NULL)
EXECUTE PROCEDURE compras.reactivar_omitidos_al_reabrir();

-- La version anterior conservaba filas adjudicadas a cero en el detalle activo.
-- Solo se actualizan cierres aun en COTIZADO con otra prestacion vigente del ganador.
-- Se preservan los datos de modificacion del cierre y se audita la baja de hoy.
UPDATE compras.requerimiento_detalle d
   SET baja_por_adjudicacion = true, baja_fecha = now(), baja_usr = current_user
  FROM compras.requerimiento r
 WHERE r.id_requerimiento = d.id_requerimiento AND r.baja_fecha IS NULL
   AND r.estado IN (SELECT id FROM compras.listar_estados_requerimiento() WHERE descripcion = 'COTIZADO')
   AND d.baja_fecha IS NULL AND d.cantidad_solicitada > 0 AND d.cantidad = 0
   AND d.precio_unitario_estimado = 0 AND d.precio_total_estimado = 0 AND d.id_prestador > 0
   AND EXISTS (SELECT 1 FROM compras.requerimiento_detalle positivo
                WHERE positivo.id_requerimiento = d.id_requerimiento AND positivo.id_prestador = d.id_prestador
                  AND positivo.baja_fecha IS NULL AND positivo.cantidad > 0 AND positivo.cantidad_solicitada > 0);

-- 20261128_reapertura_rp_estados.sql

DO $cantidades$
BEGIN
    PERFORM d.cantidad_solicitada, d.baja_por_adjudicacion
      FROM compras.requerimiento_detalle d LIMIT 0;
    IF NOT EXISTS (SELECT 1 FROM pg_trigger
                    WHERE tgrelid = 'compras.requerimiento_detalle'::regclass
                      AND tgname = 'tr_compras_detalle_restaurar_cantidad'
                      AND tgfoid = 'compras.restaurar_cantidad_solicitada()'::regprocedure
                      AND tgenabled IN ('O','A') AND NOT tgisinternal) THEN
        RAISE EXCEPTION 'Falta el trigger de restauracion de cantidades adjudicadas.';
    END IF;
END;
$cantidades$;

CREATE OR REPLACE FUNCTION compras.reabrir_baja_rp_verificada(
    p_req integer, p_rp integer, p_usuario varchar, p_estado_rp integer, p_estado_cotizar integer,
    p_recuperacion boolean
) RETURNS boolean LANGUAGE plpgsql AS $reabrir$
DECLARE
    relacion compras.requerimiento_reclamo_prestacional%ROWTYPE;
    fecha_baja timestamp without time zone;
    usuario_baja varchar;
    estado_actual integer;
    descripcion_estado varchar;
    fecha_operacion autorizaciones.reclamos_prestacionales.baja_fecha%TYPE := LOCALTIMESTAMP;
    aviso compras.requerimiento_autorizacion_notificacion%ROWTYPE;
    detalles jsonb;
    empresas jsonb;
    cantidad integer;
    usuario varchar(100);
BEGIN
    IF p_recuperacion IS NULL OR p_req IS NULL OR p_req <= 0 OR p_rp IS NULL OR p_rp <= 0
       OR nullif(btrim(p_usuario), '') IS NULL OR length(btrim(p_usuario)) > 100 THEN
        RAISE EXCEPTION 'Falta identificar requerimiento, RP o usuario.' USING ERRCODE = 'P4003';
    END IF;
    usuario := btrim(p_usuario);

    -- El Helper resuelve la configuracion efectiva. El catalogo SQL impide
    -- usar esta operacion excepcional para forzar otras transiciones por ID.
    IF p_estado_rp IS DISTINCT FROM
           (SELECT id FROM compras.listar_estados_requerimiento() WHERE descripcion = 'RECLAMO (RP)')
       OR p_estado_cotizar IS DISTINCT FROM
           (SELECT id FROM compras.listar_estados_requerimiento()
             WHERE descripcion IN ('A COTIZAR','ENVIADO A COTIZAR'))
       OR p_estado_rp IS NULL OR p_estado_cotizar IS NULL OR p_estado_rp = p_estado_cotizar THEN
        RAISE EXCEPTION 'La configuracion de estados no coincide con el catalogo.' USING ERRCODE = 'P4002';
    END IF;

    PERFORM compras.bloquear_requerimiento_reclamo_prestacional(p_req);
    SELECT baja_fecha, baja_usr INTO fecha_baja, usuario_baja
      FROM autorizaciones.reclamos_prestacionales WHERE id = p_rp FOR UPDATE;
    -- Autorizaciones graba CURRENT_TIMESTAMP y el usuario del portal al ejecutar Eliminar.
    -- Una baja anterior requiere el circuito de recuperacion, con sus propios controles.
    IF NOT FOUND OR fecha_baja IS NULL OR fecha_baja > fecha_operacion
       OR nullif(btrim(usuario_baja), '') IS NULL
       OR (NOT p_recuperacion AND (fecha_baja <> fecha_operacion OR usuario_baja <> usuario)) THEN
        RAISE EXCEPTION 'El RP no tiene una baja confirmada.' USING ERRCODE = 'P4003';
    END IF;
    SELECT * INTO relacion FROM compras.requerimiento_reclamo_prestacional
     WHERE id_requerimiento = p_req FOR UPDATE;
    IF NOT FOUND OR relacion.id_reclamo_prestacional IS DISTINCT FROM p_rp
       OR relacion.estado IS DISTINCT FROM 'BAJA' OR relacion.baja_fecha IS DISTINCT FROM fecha_baja
       OR relacion.baja_usr IS DISTINCT FROM usuario_baja OR relacion.token_reserva IS NOT NULL
       OR relacion.ultimo_error IS NOT NULL OR nullif(btrim(relacion.alta_usr), '') IS NULL THEN
        RAISE EXCEPTION 'La baja del vinculo es incompleta o contradictoria.' USING ERRCODE = 'P4003';
    END IF;
    SELECT estado INTO estado_actual FROM compras.requerimiento
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL FOR UPDATE;
    SELECT descripcion INTO descripcion_estado FROM compras.listar_estados_requerimiento()
     WHERE id = estado_actual;
    IF NOT FOUND OR descripcion_estado IS NULL OR (p_recuperacion
       AND estado_actual NOT IN (p_estado_rp, p_estado_cotizar)
       AND descripcion_estado NOT IN ('PARA AUTORIZAR', 'AUTORIZADO')) THEN
        RAISE EXCEPTION 'El requerimiento no esta activo en un estado que admita la reapertura del RP.' USING ERRCODE = 'P4002';
    END IF;
    -- Igual que la baja de OC: un aviso confirmado pasa al historial del ciclo;
    -- un envio abierto o incierto impide la baja. Todo se revierte ante otra dependencia.
    IF NOT p_recuperacion OR descripcion_estado IN ('PARA AUTORIZAR', 'AUTORIZADO') THEN
        SELECT * INTO aviso FROM compras.requerimiento_autorizacion_notificacion
         WHERE id_requerimiento = p_req FOR UPDATE;
        IF FOUND THEN
            IF aviso.estado_envio IS DISTINCT FROM 'ENVIADO' OR aviso.fecha_resultado IS NULL
               OR (aviso.resultado_smtp IS NOT NULL AND aviso.resultado_smtp <> 'ACEPTADO') THEN
                RAISE EXCEPTION 'El resultado del correo de autorizacion requiere conciliacion.' USING ERRCODE = 'P4006';
            END IF;
            DELETE FROM compras.requerimiento_autorizacion_notificacion
             WHERE id_requerimiento = p_req AND token = aviso.token;
        END IF;
    END IF;
    PERFORM compras.validar_dependencias_reapertura_rp(p_req, p_rp);
    PERFORM compras.ciclo_recreacion_rp(p_req);

    -- El ganador vigente se materializa en cada detalle. Las cantidades originales,
    -- la comparativa de cada oferente, los presupuestos y sus documentos se conservan.
    PERFORM id_detalle FROM compras.requerimiento_detalle
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL ORDER BY id_detalle FOR UPDATE;
    SELECT jsonb_agg(jsonb_build_object('id_detalle',id_detalle,'id_prestador',id_prestador,
                     'precio_unitario_estimado',precio_unitario_estimado,
                     'precio_total_estimado',precio_total_estimado) ORDER BY id_detalle),
           count(DISTINCT id_prestador)
      INTO detalles,cantidad FROM compras.requerimiento_detalle
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL;
    IF cantidad > 1
       OR (p_recuperacion AND (detalles IS NULL OR (cantidad = 0 AND estado_actual <> p_estado_cotizar)))
       OR (cantidad = 1 AND EXISTS (SELECT 1 FROM compras.requerimiento_detalle
                                     WHERE id_requerimiento = p_req AND baja_fecha IS NULL
                                       AND (id_prestador IS NULL OR id_prestador <= 0))) THEN
        RAISE EXCEPTION 'El adjudicado de los detalles es inconsistente.' USING ERRCODE = 'P4003';
    END IF;
    PERFORM id_requerimiento_presupuesto FROM compras.requerimiento_presupuesto
     WHERE id_requerimiento = p_req ORDER BY id_requerimiento_presupuesto FOR UPDATE;
    SELECT coalesce(jsonb_agg(id_requerimiento_presupuesto), '[]'::jsonb) INTO empresas
      FROM compras.requerimiento_presupuesto
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL AND empresa_adjudicada;

    IF jsonb_array_length(empresas) > 1 OR EXISTS (SELECT 1 FROM compras.requerimiento_presupuesto
            WHERE id_requerimiento = p_req AND baja_fecha IS NULL AND empresa_adjudicada
              AND tipo_documento IS DISTINCT FROM 3) THEN
        RAISE EXCEPTION 'La seleccion de empresa no concuerda con sus presupuestos.' USING ERRCODE = 'P4003';
    END IF;
    IF p_recuperacion AND estado_actual = p_estado_cotizar AND
       (empresas <> '[]'::jsonb OR EXISTS (
            SELECT 1 FROM compras.requerimiento_detalle d
             WHERE d.id_requerimiento = p_req AND d.baja_fecha IS NULL
               AND (d.id_prestador IS NOT NULL OR d.precio_unitario_estimado IS NOT NULL
                    OR d.precio_total_estimado IS NOT NULL)
               AND (coalesce(d.modi_fecha, d.alta_fecha) IS NULL
                    OR coalesce(d.modi_fecha, d.alta_fecha) >= fecha_baja))) THEN
        RAISE EXCEPTION 'Hay una adjudicacion cuya anterioridad a la baja no se puede demostrar.' USING ERRCODE = 'P4003';
    END IF;

    INSERT INTO compras.requerimiento_reclamo_prestacional_historial
        SELECT relacion.*, greatest(clock_timestamp()::timestamp, fecha_baja),
               usuario, estado_actual, p_estado_cotizar, txid_current(),
               jsonb_build_object('detalles', coalesce(detalles, '[]'::jsonb), 'presupuestos_empresa', empresas)
               || CASE WHEN aviso.id_requerimiento IS NULL THEN '{}'::jsonb
                       ELSE jsonb_build_object('notificacion_autorizacion', to_jsonb(aviso)) END;
    UPDATE compras.requerimiento SET estado = p_estado_cotizar, modi_fecha = now(), modi_usr = usuario
     WHERE id_requerimiento = p_req AND estado = estado_actual AND baja_fecha IS NULL;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'No se pudo confirmar el retorno a cotizacion.' USING ERRCODE = 'P4002';
    END IF;
    -- El trigger de vuelta a cotizacion atiende los cambios de estado habituales.
    -- Completar los renglones que quedan si la cabecera ya estaba en cotizacion
    -- o venia de otro estado. Las bajas manuales conservan su fecha y su usuario.
    IF NOT p_recuperacion THEN
        UPDATE compras.requerimiento_detalle
           SET baja_por_adjudicacion = NULL, baja_fecha = NULL, baja_usr = NULL,
               id_prestador = NULL, precio_unitario_estimado = NULL, precio_total_estimado = NULL,
               modi_fecha = now(), modi_usr = usuario
         WHERE id_requerimiento = p_req AND cantidad_solicitada IS NOT NULL
           AND (baja_fecha IS NULL OR baja_por_adjudicacion IS TRUE);
    END IF;
    UPDATE compras.requerimiento_detalle
       SET id_prestador = NULL, precio_unitario_estimado = NULL, precio_total_estimado = NULL,
           modi_fecha = now(), modi_usr = usuario
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL
       AND (id_prestador IS NOT NULL OR precio_unitario_estimado IS NOT NULL OR precio_total_estimado IS NOT NULL);
    UPDATE compras.requerimiento_presupuesto SET empresa_adjudicada = false
     WHERE id_requerimiento = p_req AND baja_fecha IS NULL AND empresa_adjudicada;
    DELETE FROM compras.requerimiento_reclamo_prestacional
     WHERE id_requerimiento = p_req AND id_reclamo_prestacional = p_rp AND estado = 'BAJA';
    IF NOT FOUND OR EXISTS (SELECT 1 FROM compras.requerimiento_detalle
                              WHERE id_requerimiento = p_req AND baja_fecha IS NULL
                                AND (id_prestador IS NOT NULL OR precio_unitario_estimado IS NOT NULL
                                     OR precio_total_estimado IS NOT NULL))
       OR (NOT p_recuperacion AND EXISTS (SELECT 1 FROM compras.requerimiento_detalle
                WHERE id_requerimiento = p_req AND (baja_por_adjudicacion IS TRUE
                    OR (baja_fecha IS NULL AND cantidad_solicitada IS NOT NULL))))
       OR EXISTS (SELECT 1 FROM compras.requerimiento_presupuesto
                   WHERE id_requerimiento = p_req AND baja_fecha IS NULL AND empresa_adjudicada)
       OR NOT EXISTS (SELECT 1 FROM compras.requerimiento
                       WHERE id_requerimiento = p_req AND estado = p_estado_cotizar AND baja_fecha IS NULL) THEN
        RAISE EXCEPTION 'No se pudo confirmar el cierre del ciclo anterior.' USING ERRCODE = 'P4003';
    END IF;
    RETURN true;
END;
$reabrir$;

-- Verificacion del contrato instalado. No invoca escrituras de negocio.
DO $verificacion$
DECLARE
    faltante text;
BEGIN
    SELECT firma INTO faltante FROM unnest(ARRAY[
        'compras.actualizar_cabecera_requerimiento(integer,integer,varchar,boolean,boolean,varchar,varchar,varchar,integer,integer)',
        'compras.actualizar_descripcion_prestacion_orden(integer,integer,varchar,varchar)',
        'compras.actualizar_detalle_adjudicado(integer,numeric,numeric,integer,varchar,integer,integer)',
        'compras.actualizar_detalle_requerimiento(integer,varchar,integer,integer,integer,varchar,varchar,integer,integer,varchar,integer,varchar,varchar,integer,integer)',
        'compras.actualizar_empresa_documento(varchar,varchar,varchar,integer,integer,integer)',
        'compras.actualizar_estado_prestador_cotizacion(varchar,varchar,integer,integer,varchar)',
        'compras.actualizar_estado_vigente(integer,varchar,integer,integer)',
        'compras.actualizar_importes_detalle(numeric,numeric,integer,varchar,integer,integer)',
        'compras.actualizar_observacion_interna(varchar,varchar,integer,integer)',
        'compras.actualizar_orden_calificacion(text,text,integer,integer)',
        'compras.actualizar_orden_comercial(text,text,text,text,text,text,integer,integer,integer)',
        'compras.actualizar_orden_fecha_entrega(date,text,integer,integer,integer)',
        'compras.actualizar_orden_seguimiento(text,text,text,text,date,text,boolean,text,integer,integer,text,integer,integer)',
        'compras.actualizar_orden_suministro(date,text,text,text,text,text,text,text,text,text,text,text,integer,integer)',
        'compras.actualizar_referencia_en_comparativas(integer,varchar,integer,integer)',
        'compras.actualizar_surge_vigente(boolean,varchar,integer,integer)',
        'compras.actualizar_total_detalle(numeric,varchar,integer,integer)',
        'compras.anular_estado_vigente(integer,varchar,varchar,integer,integer)',
        'compras.auditar_edicion_requerimiento(varchar,integer)',
        'compras.bajar_detalle_activo(varchar,integer,integer)',
        'compras.bajar_documento_requerimiento(varchar,integer,integer)',
        'compras.bajar_documento_y_adjudicacion(varchar,integer,integer)',
        'compras.bloquear_clave_receta(date,varchar,integer)',
        'compras.bloquear_documento_consulta(integer,integer)',
        'compras.bloquear_documentos_autorizacion(integer)',
        'compras.bloquear_estado_prestador_cotizacion(integer,integer)',
        'compras.bloquear_fila_requerimiento(integer)',
        'compras.bloquear_filas_orden(integer)',
        'compras.bloquear_prestaciones_de_comparativas(integer)',
        'compras.bloquear_requerimiento_y_detalles(integer)',
        'compras.bloquear_reserva_correo_autorizacion(integer)',
        'compras.bloquear_sector_para_edicion(integer)',
        'compras.buscar_orden_para_edicion(integer)',
        'compras.buscar_ordenes_emitidas(integer,integer,date,date,integer,integer,integer)',
        'compras.buscar_receta_duplicada(integer,integer,varchar,date,integer)',
        'compras.buscar_vinculo_rp_para_edicion(integer)',
        'compras.ciclo_recreacion_rp(integer)',
        'compras.completar_orden_precio(numeric,integer,integer)',
        'compras.confirmar_estado_desde_orden(integer,text,integer,integer)',
        'compras.consulta_afiliado_vigente(varchar,integer)',
        'compras.consulta_asociaciones_nomenclador(integer)',
        'compras.consulta_cabeceras()',
        'compras.consulta_catalogo_sectores()',
        'compras.consulta_catalogo_tipos_prestacion()',
        'compras.consulta_configuracion(varchar)',
        'compras.consulta_datos_duplicado(varchar,integer,integer)',
        'compras.consulta_detalle_persistido(integer)',
        'compras.consulta_detalle_requerimiento(integer)',
        'compras.consulta_detalles_vigentes()',
        'compras.consulta_documento(integer,integer,integer)',
        'compras.consulta_documentos(integer,integer)',
        'compras.consulta_documentos_resueltos()',
        'compras.consulta_drogas_troqueles(integer[])',
        'compras.consulta_empresas_cotizacion(varchar,varchar,varchar,integer)',
        'compras.consulta_empresas_cotizacion_rapida(varchar,varchar,varchar,integer)',
        'compras.consulta_estado_requerimiento(integer)',
        'compras.consulta_huella_autorizacion(integer)',
        'compras.consulta_items_historicos_afiliado(varchar,integer,integer,integer,integer)',
        'compras.consulta_ordenes_medicas(integer)',
        'compras.consulta_pedido_autorizacion(integer,integer)',
        'compras.consulta_pedido_cotizacion(integer,integer,varchar,varchar)',
        'compras.consulta_prestadores_adjudicados(integer)',
        'compras.consulta_prestadores_adjudicados_lote(integer[],integer)',
        'compras.consulta_presupuestos_prestador(integer,integer)',
        'compras.consulta_requerimiento(integer)',
        'compras.consulta_requerimiento_pdf(integer)',
        'compras.consulta_requerimientos(integer,integer,varchar,integer,varchar,boolean,boolean,varchar,date,date,integer,integer)',
        'compras.consulta_requerimientos_iniciales(integer,integer,bigint)',
        'compras.consulta_requerimientos_paginados(integer,integer,varchar,integer,varchar,boolean,boolean,varchar,date,date,integer,integer,integer,integer,bigint)',
        'compras.consulta_requerimientos_paginados(integer,integer,varchar,integer,varchar,boolean,boolean,varchar,date,date,integer,integer,integer,integer,bigint,integer,boolean)',
        'compras.consulta_sector_vigente(integer)',
        'compras.consulta_sectores_nomenclador()',
        'compras.consulta_situacion_medica_vigente(varchar,integer)',
        'compras.consulta_tipos_prestacion()',
        'compras.corregir_detalle_activo(varchar,integer,integer,integer,numeric,integer,varchar,varchar,varchar,integer,integer)',
        'compras.cotizacion_actualizar_reserva(varchar,integer,varchar,varchar,integer,integer,varchar,integer)',
        'compras.cotizacion_bloquear_notificacion(integer,integer)',
        'compras.cotizacion_contactos_prestador(integer)',
        'compras.cotizacion_estados_notificaciones(integer)',
        'compras.cotizacion_finalizar_notificacion(varchar,timestamp,text,varchar,integer,integer,varchar)',
        'compras.cotizacion_habilitacion_prestadores(integer)',
        'compras.cotizacion_insertar_notificacion(integer,integer,varchar,varchar,varchar)',
        'compras.cotizacion_insertar_pedido(integer,integer,integer,bigint,bigint,bigint,varchar,varchar,varchar,varchar,varchar)',
        'compras.cotizacion_obtener_notificacion(integer,integer)',
        'compras.cotizacion_obtener_pedido(integer,integer,integer)',
        'compras.cotizacion_obtener_rubro(integer)',
        'compras.cotizacion_prestadores_notificados(integer)',
        'compras.cotizacion_prestadores_por_ids(integer,integer[])',
        'compras.cotizacion_rubros_prestadores(integer)',
        'compras.cotizacion_rubros_requerimiento(integer)',
        'compras.dar_baja_orden_compra(integer,integer,integer,varchar)',
        'compras.eliminar_detalle_comparativa(integer)',
        'compras.empresa_reabierta_por_orden(integer)',
        'compras.finalizar_reserva_correo_autorizacion(varchar,varchar,integer,varchar)',
        'compras.guardar_cabecera_comparativa(date,integer,text,integer,text,numeric,numeric,text,integer,integer,integer)',
        'compras.guardar_detalle_comparativa(integer,numeric,text,integer,integer,integer)',
        'compras.insertar_cabecera_requerimiento(integer,integer,varchar,integer,integer,integer,varchar,boolean,boolean,boolean,varchar,varchar,varchar)',
        'compras.insertar_concepto_automatico(integer,varchar,integer,integer,varchar,varchar,integer,integer,varchar)',
        'compras.insertar_detalle_requerimiento(integer,varchar,integer,integer,integer,varchar,varchar,integer,integer,varchar,integer,varchar,varchar)',
        'compras.insertar_documento_requerimiento(integer,integer,date,varchar,integer,varchar,varchar,varchar,bigint,bigint,bigint,varchar,varchar,varchar,varchar,varchar)',
        'compras.insertar_historial_reasignacion(integer,varchar,integer,varchar,integer,varchar)',
        'compras.insertar_orden_cabecera(integer,integer,text,date,text,text,text,text,text,numeric,numeric,date)',
        'compras.insertar_orden_calificacion(text,text,integer)',
        'compras.insertar_orden_detalle(integer,integer,integer,integer,numeric)',
        'compras.insertar_orden_seguimiento(integer,text,text,text,text,date,text,boolean,text,integer,integer,text)',
        'compras.insertar_orden_suministro(integer,date,text,text,text,text,text,text,text,text,text,text,text)',
        'compras.insertar_reserva_correo_autorizacion(integer,varchar,varchar)',
        'compras.listar_comparativas(integer,integer,boolean)',
        'compras.listar_detalles_comparativa(integer,integer)',
        'compras.listar_detalles_comparativa_reparables(integer,integer)',
        'compras.listar_detalles_omitidos_por_adjudicacion(integer,integer)',
        'compras.listar_omitidos_ofertados_comparativa(integer,integer)',
        'compras.marcar_cotizacion_empresa(integer,integer)',
        'compras.orden_bloquear_sector(integer)',
        'compras.orden_cabecera_factura(integer,integer)',
        'compras.orden_conciliar_mail_proveedor(integer,integer,varchar,varchar,varchar,timestamp without time zone,varchar,varchar)',
        'compras.orden_consulta_contable(integer,integer,varchar,integer)',
        'compras.orden_cuit_facturacion(integer,varchar,integer)',
        'compras.orden_descripciones_prestaciones(integer,integer)',
        'compras.orden_detalle_facturas_rp(integer,integer,varchar,integer)',
        'compras.orden_detalles(integer)',
        'compras.orden_estado_mail_proveedor(integer,integer)',
        'compras.orden_facturas_prestaciones(integer,integer,varchar)',
        'compras.orden_fecha_actual()',
        'compras.orden_fecha_entrega(integer)',
        'compras.orden_fechas_documento(integer,integer)',
        'compras.orden_finalizar_mail_proveedor(integer,integer,varchar,varchar)',
        'compras.orden_por_requerimiento(integer,integer)',
        'compras.orden_presupuesto_origen(integer)',
        'compras.orden_proveedor_emitida(integer,integer)',
        'compras.orden_proveedor_presupuesto(integer,integer)',
        'compras.orden_relacion_rp(integer)',
        'compras.orden_requerimiento_estado(integer)',
        'compras.orden_requerimiento_origen(integer)',
        'compras.orden_reservar_mail_proveedor(integer,integer,integer,integer,varchar,varchar)',
        'compras.orden_seguimiento(integer)',
        'compras.orden_suministro(integer)',
        'compras.prestador_para_correccion(integer)',
        'compras.proteger_orden_envio_email()',
        'compras.quitar_adjudicacion_empresas(integer)',
        'compras.reabrir_baja_rp_verificada(integer,integer,varchar,integer,integer,boolean)',
        'compras.reabrir_por_baja_rp(integer,integer,varchar,integer,integer)',
        'compras.reactivar_documento_requerimiento(integer,integer)',
        'compras.reactivar_omitidos_al_reabrir()',
        'compras.reasignar_cabecera_requerimiento(integer,integer,varchar,boolean,boolean,varchar,varchar,varchar,varchar,integer,integer,integer)',
        'compras.recuperar_baja_rp(integer,integer,varchar)',
        'compras.relaciones_rp_para_edicion(integer)',
        'compras.requerimiento_de_detalle_activo(integer)',
        'compras.restaurar_cantidad_solicitada()',
        'compras.rp_actualizar_vinculo(integer,varchar,text,varchar,integer,varchar,varchar)',
        'compras.rp_bloquear_cabecera_reserva(integer)',
        'compras.rp_bloquear_reclamo(integer)',
        'compras.rp_bloquear_reclamo_por_requerimiento(integer)',
        'compras.rp_bloquear_vinculo_por_requerimiento(integer)',
        'compras.rp_bloquear_vinculos_por_reclamo(integer)',
        'compras.rp_confirmar_vinculo(integer,varchar,text,varchar,integer,varchar,varchar)',
        'compras.rp_eliminar_reserva(integer,varchar,varchar)',
        'compras.rp_guardar_baja_vinculo(varchar,timestamp,varchar,varchar,varchar,integer,integer,varchar)',
        'compras.rp_guardar_observacion_estado(text,integer,integer)',
        'compras.rp_insertar_reserva(integer,varchar,varchar,varchar)',
        'compras.rp_requerimientos_por_reclamo(integer)',
        'compras.rp_vinculo_requerimiento(integer)',
        'compras.rp_vinculos_por_reclamo(integer,varchar)',
        'compras.rp_vinculos_requerimientos(varchar,integer[],varchar,varchar)',
        'compras.rubros_prestador_para_correccion(integer)',
        'compras.tiene_asociaciones_afiliado(integer)',
        'compras.tiene_cantidades_adjudicadas(integer)',
        'compras.tiene_imputacion_financiera_rp(integer)',
        'compras.usuario_conexion_compras()',
        'compras.validar_dependencias_reapertura_rp(integer,integer)'
    ]::text[]) s(firma) WHERE to_regprocedure(firma) IS NULL LIMIT 1;
    IF faltante IS NOT NULL THEN RAISE EXCEPTION 'Falta la firma %.', faltante; END IF;
    SELECT col INTO faltante FROM (VALUES
        ('compras.requerimiento_detalle','cantidad_solicitada','integer'),
        ('compras.requerimiento_detalle','baja_por_adjudicacion','boolean'),
        ('compras.requerimiento_detalle','descripcion_orden','character varying(500)'),
        ('compras.orden_compra','fecha_email_proveedor','timestamp without time zone'),
        ('compras.orden_compra','email_proveedor_reserva','character varying(100)'),
        ('compras.orden_compra','email_proveedor_estado','character varying(12)'),
        ('compras.orden_compra','email_proveedor_usr','character varying(100)'),
        ('compras.orden_compra','email_proveedor_reserva_fecha','timestamp without time zone'),
        ('public.prestador','email_orden_compra','character varying(254)')
    ) e(tabla,col,tipo)
    WHERE NOT EXISTS (SELECT 1 FROM pg_attribute a WHERE a.attrelid=to_regclass(e.tabla)
                       AND a.attname=e.col AND a.attnum>0 AND NOT a.attisdropped
                       AND format_type(a.atttypid,a.atttypmod)=e.tipo)
    LIMIT 1;
    IF faltante IS NOT NULL THEN RAISE EXCEPTION 'Columna incompatible o ausente: %.', faltante; END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_index i JOIN pg_attribute a ON a.attrelid=i.indrelid AND a.attnum=i.indkey[0]
                    WHERE i.indexrelid=to_regclass('compras.ux_orden_compra_vigente')
                      AND i.indrelid='compras.orden_compra'::regclass AND i.indisvalid AND i.indisunique
                      AND i.indnatts=1 AND a.attname='id_requerimiento'
                      AND trim(both '()' FROM lower(pg_get_expr(i.indpred,i.indrelid)))='baja_fecha is null') THEN
        RAISE EXCEPTION 'No se pudo comprobar la unicidad de la OC vigente por requerimiento.';
    END IF;
    SELECT nombre INTO faltante FROM (VALUES
        ('compras.requerimiento','tr_compras_reactivar_omitidos','compras.reactivar_omitidos_al_reabrir()'),
        ('compras.requerimiento_detalle','tr_compras_detalle_restaurar_cantidad','compras.restaurar_cantidad_solicitada()'),
        ('compras.orden_compra','proteger_orden_envio_email','compras.proteger_orden_envio_email()')
    ) e(tabla,nombre,funcion) WHERE NOT EXISTS (SELECT 1 FROM pg_trigger t
      WHERE t.tgrelid=to_regclass(e.tabla) AND t.tgname=e.nombre AND t.tgfoid=to_regprocedure(e.funcion)
        AND t.tgenabled IN ('A','O') AND NOT t.tgisinternal) LIMIT 1;
    IF faltante IS NOT NULL THEN RAISE EXCEPTION 'Trigger ausente o inactivo: %.', faltante; END IF;
END;
$verificacion$;

COMMIT; -- El cliente debe confirmar COMMIT sin errores previos.
