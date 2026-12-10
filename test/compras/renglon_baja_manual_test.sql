-- PostgreSQL 9.6.5. Ejecutar en una base de pruebas vacia.
\set ON_ERROR_STOP on
CREATE SCHEMA compras;
CREATE TABLE compras.requerimiento(id_requerimiento integer PRIMARY KEY,baja_fecha timestamp);
CREATE TABLE public.prestador(id_prestador integer PRIMARY KEY,descripcion varchar);
CREATE TABLE compras.requerimiento_cotizacion_prestador(id_requerimiento integer,id_prestador integer,
    fecha_envio timestamp,fecha_incorporacion_manual timestamp);
CREATE TABLE compras.requerimiento_detalle(id_detalle integer PRIMARY KEY,id_requerimiento integer,
    id_prestacion integer,id_tipo_prestacion smallint,id_tipo_nomenclador integer,codigo_nomenclador varchar,
    descripcion_nomenclador varchar,cantidad integer,observaciones varchar,tipo_item varchar,
    nombre_medicamento varchar(1000),troquel integer,
    baja_fecha timestamp,baja_por_adjudicacion boolean,id_prestador integer,precio_unitario_estimado numeric,
    precio_total_estimado numeric);
CREATE TABLE compras.requerimiento_comparativa(id_comparativa integer PRIMARY KEY,id_requerimiento integer,id_prestador integer);
CREATE TABLE compras.requerimiento_comparativa_detalle(id_comparativa integer,id_prestacion integer,cantidad integer,
    importe_unitario numeric,alta_fecha timestamp,modi_fecha timestamp,id_detalle serial PRIMARY KEY);
CREATE TABLE compras.requerimiento_presupuesto(id_requerimiento integer,id_prestador integer,tipo_documento integer,
    baja_fecha timestamp,dl_file_entry_id bigint,alta_fecha timestamp);
INSERT INTO compras.requerimiento VALUES (1516,NULL),(1517,NULL);
INSERT INTO compras.requerimiento_detalle(id_detalle,id_requerimiento,id_prestacion,id_tipo_prestacion,id_tipo_nomenclador,
    codigo_nomenclador,descripcion_nomenclador,cantidad,tipo_item,baja_fecha,baja_por_adjudicacion,precio_unitario_estimado)
VALUES (1,1516,90,4,2,'9999009','Envio',1,'NOMENCLADOR',now(),NULL,75),
       (2,1516,91,4,2,'001','Omitido al adjudicar',1,'NOMENCLADOR',now(),true,81),
       (3,1517,92,4,2,'002','Otro expediente',1,'NOMENCLADOR',now(),false,55);
INSERT INTO compras.requerimiento_presupuesto VALUES (1516,10,1,NULL,100,now()),(1516,11,1,NULL,101,now());
INSERT INTO compras.requerimiento_comparativa VALUES(201,1516,10),(202,1516,11);
INSERT INTO compras.requerimiento_comparativa_detalle(id_comparativa,id_prestacion,cantidad,importe_unitario,alta_fecha,modi_fecha)
    VALUES(201,90,1,75,now(),NULL);
\ir ../../docs/sql/compras/20261204_sustitucion_item.sql
\ir ../../docs/sql/compras/20261204_bajas_manuales_renglon.sql
\ir ../../docs/sql/compras/20261204_bajas_manuales_renglon.sql
DO $prueba$
BEGIN
    IF (SELECT count(*) FROM compras.renglones_baja_manual(1516,NULL))<>1
        OR (SELECT id_tipo_prestacion FROM compras.renglones_baja_manual(1516,1)) IS DISTINCT FROM 4
        OR (SELECT cantidad FROM compras.renglones_baja_manual(1516,1))<>1
        OR EXISTS (SELECT 1 FROM compras.renglones_baja_manual(1516,2))
        OR EXISTS (SELECT 1 FROM compras.renglones_baja_manual(1516,3)) THEN
        RAISE EXCEPTION 'La lista de bajas manuales mezcla adjucacion o expedientes';
    END IF;
    INSERT INTO compras.requerimiento_detalle(id_detalle,id_requerimiento,id_prestacion,id_tipo_prestacion,
           id_tipo_nomenclador,codigo_nomenclador,descripcion_nomenclador,cantidad,observaciones,tipo_item)
    SELECT 4,1516,id_prestacion,id_tipo_prestacion,id_tipo_nomenclador,codigo,descripcion,cantidad,observaciones,'NOMENCLADOR'
      FROM compras.renglones_baja_manual(1516,1);
    IF compras.registrar_sustitucion_detalle(1516,1,4,'Incluir el flete','abm','REPOSICION')<>4 THEN
        RAISE EXCEPTION 'Fallo la reposicion';
    END IF;
    IF EXISTS(SELECT 1 FROM compras.renglones_baja_manual(1516,1)) OR NOT EXISTS
        (SELECT 1 FROM compras.requerimiento_detalle WHERE id_detalle=1 AND baja_fecha IS NOT NULL AND precio_unitario_estimado=75)
        OR NOT EXISTS (SELECT 1 FROM compras.requerimiento_detalle WHERE id_detalle=4 AND baja_fecha IS NULL
                            AND id_prestador IS NULL AND precio_unitario_estimado IS NULL AND precio_total_estimado IS NULL)
        OR EXISTS (SELECT 1 FROM compras.respaldo_sustituciones_detalle(1516,10) WHERE pdf_nuevo)
        OR EXISTS (SELECT 1 FROM compras.respaldo_sustituciones_detalle(1516,11) WHERE pdf_nuevo) THEN
        RAISE EXCEPTION 'La reposicion perdio el original, reutilizo un importe o admitio un respaldo previo';
    END IF;
    INSERT INTO compras.requerimiento_presupuesto VALUES(1516,10,1,NULL,102,clock_timestamp()+interval '1 second');
    IF EXISTS(SELECT 1 FROM compras.respaldo_sustituciones_detalle(1516,10) WHERE pdf_nuevo) THEN
        RAISE EXCEPTION 'El PDF nuevo no convierte el precio anterior en oferta del renglon restaurado';
    END IF;
    IF NOT compras.es_precio_anterior_renglon(1) THEN
        RAISE EXCEPTION 'La oferta previa del renglon repuesto no fue identificada como anterior';
    END IF;
    UPDATE compras.requerimiento_comparativa_detalle SET importe_unitario=52,modi_fecha=clock_timestamp()+interval '1 second'
     WHERE id_comparativa=201 AND id_prestacion=90;
    IF compras.es_precio_anterior_renglon(1) THEN
        RAISE EXCEPTION 'La nueva oferta del renglon repuesto fue tomada como anterior';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM compras.respaldo_sustituciones_detalle(1516,10) WHERE id_detalle=4 AND pdf_nuevo)
        OR EXISTS (SELECT 1 FROM compras.respaldo_sustituciones_detalle(1516,11) WHERE pdf_nuevo) THEN
        RAISE EXCEPTION 'No se distinguio al prestador con flete del que no lo cotizo';
    END IF;
END;
$prueba$;

-- El historial debe conservar lo que vio el ABM aunque se corrija la denominacion despues.
DO $historial$
BEGIN
    INSERT INTO public.prestador VALUES (10,'Proveedor previo'),(11,'Manual'),(12,'Otro expediente'),(13,'Posterior');
    INSERT INTO compras.requerimiento_cotizacion_prestador VALUES
        (1516,10,'2000-01-02 03:04:05',NULL),(1516,11,NULL,clock_timestamp()),
        (1517,12,'2000-01-02 03:04:05',NULL),(1516,13,clock_timestamp()+interval '1 day',NULL);
    INSERT INTO compras.requerimiento_detalle(id_detalle,id_requerimiento,descripcion_nomenclador,codigo_nomenclador)
        VALUES (5,1516,'Presentacion A',NULL),(6,1516,'Presentacion B',NULL),(7,1517,'','ART-7'),(8,1516,NULL,NULL);
    INSERT INTO compras.requerimiento_detalle(id_detalle,id_requerimiento,tipo_item,nombre_medicamento,troquel,baja_fecha)
        VALUES (9,1516,'MEDICAMENTO','Producto 10 mg',82581,clock_timestamp());
    INSERT INTO compras.requerimiento_detalle(id_detalle,id_requerimiento,tipo_item,descripcion_nomenclador)
        VALUES (10,1516,'NOMENCLADOR','Producto 20 mg');
    PERFORM compras.registrar_sustitucion_detalle(1516,9,10,'Cambio de presentacion','operador','SUSTITUCION');
    PERFORM compras.registrar_sustitucion_detalle(1516,0,5,'Alta tardia','operador','ALTA');
    UPDATE compras.requerimiento_detalle SET baja_fecha=clock_timestamp() WHERE id_detalle=5;
    PERFORM compras.registrar_sustitucion_detalle(1516,5,6,'Otro envase','operador','SUSTITUCION');
    PERFORM compras.registrar_sustitucion_detalle(1517,0,7,'Alta del otro expediente','operador','ALTA');
    UPDATE public.prestador SET descripcion='Razon social nueva' WHERE id_prestador=10;
    UPDATE compras.requerimiento_cotizacion_prestador SET fecha_envio=NULL WHERE id_prestador=10;
    UPDATE compras.requerimiento_detalle SET descripcion_nomenclador='Edicion posterior' WHERE id_detalle IN (1,4,5,6);
    INSERT INTO compras.requerimiento_detalle_sustitucion(id_requerimiento,id_detalle_nuevo,motivo,usuario)
        VALUES (1516,8,'Registro previo','operador');
    IF (SELECT count(*) FROM compras.consultar_historial_renglones(1516)) <> 5
       OR NOT EXISTS (SELECT 1 FROM compras.consultar_historial_renglones(1516)
                      WHERE operacion='REPOSICION' AND anterior='#1 Envio' AND nuevo='#4 Envio' AND usuario='abm' AND invitaciones_previas='')
       OR NOT EXISTS (SELECT 1 FROM compras.consultar_historial_renglones(1516)
                      WHERE operacion='ALTA' AND anterior IS NULL AND nuevo='#5 Presentacion A' AND motivo='Alta tardia'
                        AND invitaciones_previas='#10 Proveedor previo (02/01/2000 03:04:05)')
       OR NOT EXISTS (SELECT 1 FROM compras.consultar_historial_renglones(1516)
                      WHERE operacion='SUSTITUCION' AND anterior='#5 Presentacion A' AND nuevo='#6 Presentacion B'
                        AND motivo='Otro envase' AND usuario='operador' AND fecha IS NOT NULL
                        AND invitaciones_previas='#10 Proveedor previo (02/01/2000 03:04:05)')
       OR NOT EXISTS (SELECT 1 FROM compras.consultar_historial_renglones(1516)
                      WHERE anterior='#9 Producto 10 mg (troquel 82581)' AND nuevo='#10 Producto 20 mg')
       OR NOT EXISTS (SELECT 1 FROM compras.consultar_historial_renglones(1516)
                      WHERE operacion IS NULL AND anterior IS NULL AND nuevo='#8' AND invitaciones_previas IS NULL)
       OR (SELECT count(*) FROM compras.consultar_historial_renglones(1517)) <> 1
       OR NOT EXISTS (SELECT 1 FROM compras.consultar_historial_renglones(1517) WHERE nuevo='#7 ART-7'
                        AND invitaciones_previas='#12 Otro expediente (02/01/2000 03:04:05)')
       OR EXISTS (SELECT 1 FROM compras.consultar_historial_renglones(0)) THEN
        RAISE EXCEPTION 'Historial comercial incompleto, fuera de expediente o alterado por una edicion posterior';
    END IF;
END;
$historial$;
