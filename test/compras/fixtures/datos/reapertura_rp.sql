-- Contratos externos para ComprasReaperturaRpJdbcTest; solo base vacia del runner.
ALTER TABLE compras.requerimiento_reclamo_prestacional ADD PRIMARY KEY (id_requerimiento),
 ADD UNIQUE (id_reclamo_prestacional), ADD token_reserva varchar(100),
 ADD reserva_fecha timestamp, ADD ultimo_error text, ADD alta_fecha timestamp DEFAULT now(),
 ADD alta_usr varchar(100), ADD modi_fecha timestamp, ADD modi_usr varchar(100);
ALTER TABLE compras.requerimiento_detalle ADD modi_fecha timestamp, ADD modi_usr varchar(100), ADD alta_fecha timestamp DEFAULT now(), ADD baja_usr varchar(100);
ALTER TABLE compras.requerimiento_presupuesto ADD id_requerimiento_presupuesto serial PRIMARY KEY,
 ADD modi_fecha timestamp, ADD modi_usr varchar(100);
ALTER TABLE autorizaciones.reclamos_prestacionales ADD baja_usr varchar(100);
CREATE TABLE compras.requerimiento_orden_compra (
 id_orden_compra serial PRIMARY KEY, id_requerimiento integer, id_reclamo_prestacional integer
);
CREATE TABLE public.system_config (id varchar PRIMARY KEY, valor varchar);
INSERT INTO public.system_config VALUES ('COMPRAS_ESTADOS_IDS','PENDIENTE=1;A_COTIZAR=2;COTIZADO=3;RECLAMO_RP=4;ORDEN_COMPRA=5;PARA_AUTORIZAR=6;AUTORIZADO=7;ANULADO=99');
CREATE FUNCTION compras.listar_estados_requerimiento() RETURNS TABLE(id integer, descripcion varchar)
LANGUAGE sql AS $$SELECT * FROM (VALUES
 (1,'PENDIENTE'::varchar),(2,'A COTIZAR'),(3,'COTIZADO'),(4,'RECLAMO (RP)'),
 (5,'ORDEN DE COMPRA'),(6,'PARA AUTORIZAR'),(7,'AUTORIZADO'),(99,'ANULADO')) s$$;
CREATE FUNCTION compras.bloquear_requerimiento_reclamo_prestacional(integer) RETURNS void
LANGUAGE sql AS $$SELECT pg_advisory_xact_lock(60001,$1)$$;
-- Contrato efectivo de la rutina legacy auditada en QA el 2026-11-02.
CREATE TABLE autorizaciones.reclamos_prestacionales_cuenta_bancaria (
 id_reclamo_prestacional integer, baja_usr varchar, baja_fecha timestamp
);
CREATE FUNCTION autorizaciones.borra_reclamo_prestacional(id_reclamo integer, username varchar)
RETURNS integer LANGUAGE plpgsql AS $$
BEGIN
 UPDATE autorizaciones.reclamos_prestacionales SET baja_fecha=current_timestamp,baja_usr=username WHERE id=id_reclamo;
 UPDATE autorizaciones.reclamos_prestacionales_cuenta_bancaria SET baja_usr=username,baja_fecha=current_timestamp
 WHERE id_reclamo_prestacional=id_reclamo AND baja_fecha IS NULL;
 RETURN 1;
END;
$$;
INSERT INTO compras.sector_requerimiento (id_sector,descripcion,requiere_afiliado) VALUES (1,'PRESTACIONES MEDICAS',true);
INSERT INTO compras.requerimiento (id_requerimiento, estado, id_sector, afiliado_cuil_titular, afiliado_int)
 SELECT id,3,1,'00000000000',0 FROM generate_series(1,15) id;
INSERT INTO compras.requerimiento_detalle (id_detalle,id_requerimiento,id_prestador,cantidad,precio_unitario_estimado,precio_total_estimado)
 SELECT id,id,501,2,10,20 FROM generate_series(1,15) id;
INSERT INTO compras.requerimiento_cotizacion_prestador SELECT id,501,'COTIZADO' FROM generate_series(1,15) id;
INSERT INTO compras.requerimiento_presupuesto (id_requerimiento,tipo_documento,id_prestador,empresa_adjudicada)
 SELECT id,1,501,false FROM generate_series(1,15) id;
CREATE TABLE autorizaciones.reclamos_prestacionales_prestaciones (
 id serial PRIMARY KEY, id_reclamo_prestacional integer, comprobante_tipo varchar,
 comprobante_nro varchar, comprobante_fecha date, baja_fecha timestamp
);
ALTER TABLE compras.requerimiento_reclamo_prestacional ADD baja_fecha timestamp, ADD baja_usr varchar(100);
INSERT INTO autorizaciones.reclamos_prestacionales (id,baja_fecha,baja_usr)
 VALUES (404,'2011-05-06','operador_original'),(505,NULL,NULL),(606,NULL,NULL);
INSERT INTO compras.requerimiento_reclamo_prestacional
 (id_requerimiento,id_reclamo_prestacional,estado,baja_fecha,baja_usr,alta_usr,ultimo_error)
 VALUES (4,404,'BAJA','2011-05-06','operador_original','alta_fixture',NULL),
        (5,505,'BAJA','2011-05-06','operador_original','alta_fixture',NULL),
        (6,606,'ERROR',NULL,NULL,'alta_fixture','pendiente');
UPDATE compras.requerimiento SET estado=4 WHERE id_requerimiento IN (4,5);
INSERT INTO autorizaciones.reclamos_prestacionales (id,baja_fecha,baja_usr)
 VALUES (707,'2011-05-06','operador_original'),(808,'2011-05-06','operador_original');
INSERT INTO compras.requerimiento_reclamo_prestacional
 (id_requerimiento,id_reclamo_prestacional,estado,baja_fecha,baja_usr,alta_usr)
 SELECT id,id*101,'BAJA','2011-05-06','operador_original','alta_fixture' FROM generate_series(7,8) id;
UPDATE compras.requerimiento SET estado=2 WHERE id_requerimiento IN (7,8);
UPDATE compras.requerimiento_detalle SET id_prestador=NULL,precio_unitario_estimado=NULL,precio_total_estimado=NULL
 WHERE id_requerimiento=7;
INSERT INTO autorizaciones.reclamos_prestacionales_cuenta_bancaria(id_reclamo_prestacional) VALUES (303);
CREATE TABLE public.liquidacion_reclamo_prestacional(
 id_reclamo_prestacional integer REFERENCES autorizaciones.reclamos_prestacionales(id),
 id_reclamos_prestacional_prestaciones integer REFERENCES autorizaciones.reclamos_prestacionales_prestaciones(id),
 baja_fecha timestamp
);
CREATE TABLE public.reintegro_odo_protesis_reclamo_prestacional(
 id_reclamo_prestacional integer REFERENCES autorizaciones.reclamos_prestacionales(id),
 id_reclamos_prestacional_prestaciones integer REFERENCES autorizaciones.reclamos_prestacionales_prestaciones(id),
 baja_fecha timestamp
);
CREATE TABLE public.reintegro_reclamo_prestacional(
 id_reclamo_prestacional integer REFERENCES autorizaciones.reclamos_prestacionales(id),
 id_reclamos_prestacional_prestaciones integer REFERENCES autorizaciones.reclamos_prestacionales_prestaciones(id),
 baja_fecha timestamp
);
CREATE TABLE public.reintegro_farmacia_reclamo_prestacional(
 id_reclamo_prestacional integer REFERENCES autorizaciones.reclamos_prestacionales(id),
 id_reclamos_prestacional_prestaciones integer REFERENCES autorizaciones.reclamos_prestacionales_prestaciones(id),
 baja_fecha timestamp
);
-- Fallos en puntos posteriores a las escrituras. Las excepciones deben revertir la transaccion entera.
CREATE FUNCTION public.fallar_reserva_fixture() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF NEW.id_requerimiento=11 AND NEW.estado='RESERVADO' THEN RAISE EXCEPTION 'reserva fixture' USING ERRCODE='P4991'; END IF;
 RETURN NEW;
END;
$$;
CREATE TRIGGER fallo_reserva AFTER INSERT ON compras.requerimiento_reclamo_prestacional
 FOR EACH ROW EXECUTE PROCEDURE public.fallar_reserva_fixture();
CREATE FUNCTION public.fallar_reapertura_fixture() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF NEW.id_requerimiento=12 AND OLD.estado=4 AND NEW.estado=2 THEN RAISE EXCEPTION 'reapertura fixture' USING ERRCODE='P4992'; END IF;
 RETURN NEW;
END;
$$;
CREATE TRIGGER fallo_reapertura AFTER UPDATE ON compras.requerimiento
 FOR EACH ROW EXECUTE PROCEDURE public.fallar_reapertura_fixture();
INSERT INTO autorizaciones.reclamos_prestacionales(id,baja_fecha,baja_usr)
 SELECT id*101,'2011-05-06','operador_original' FROM generate_series(13,14) id;
INSERT INTO compras.requerimiento_reclamo_prestacional
 (id_requerimiento,id_reclamo_prestacional,estado,baja_fecha,baja_usr,alta_usr)
 SELECT id,id*101,'BAJA','2011-05-06','operador_original','alta_fixture' FROM generate_series(13,14) id;
UPDATE compras.requerimiento SET estado=99,baja_fecha='2011-05-07',baja_usr='operador_original' WHERE id_requerimiento=13;
UPDATE compras.requerimiento SET estado=5 WHERE id_requerimiento=14;
INSERT INTO autorizaciones.reclamos_prestacionales(id,baja_fecha,baja_usr)
 VALUES (1515,localtimestamp+interval '1 day','operador_fixture');
INSERT INTO compras.requerimiento_reclamo_prestacional
 (id_requerimiento,id_reclamo_prestacional,estado,baja_fecha,baja_usr,alta_usr)
 SELECT 15,id,'BAJA',baja_fecha,baja_usr,'alta_fixture' FROM autorizaciones.reclamos_prestacionales WHERE id=1515;
UPDATE compras.requerimiento SET estado=4 WHERE id_requerimiento=15;

-- Ciclos ya vinculados en cada estado antes de instalar el validador de cabecera.
INSERT INTO compras.requerimiento (id_requerimiento,estado,id_sector,afiliado_cuil_titular,afiliado_int)
 SELECT 30+id,id,1,'00000000000',0 FROM compras.listar_estados_requerimiento();
INSERT INTO autorizaciones.reclamos_prestacionales(id)
 SELECT 30000+id FROM compras.listar_estados_requerimiento();
INSERT INTO compras.requerimiento_reclamo_prestacional(id_requerimiento,id_reclamo_prestacional,estado,alta_usr)
 SELECT 30+id,30000+id,'VINCULADO','alta_fixture' FROM compras.listar_estados_requerimiento();
INSERT INTO compras.requerimiento_detalle (id_detalle,id_requerimiento,cantidad)
 SELECT 3000+id,30+id,7 FROM compras.listar_estados_requerimiento();
-- Dos lineas extra para distinguir la omision del ganador de una baja manual.
INSERT INTO compras.requerimiento_detalle (id_detalle,id_requerimiento,cantidad,baja_fecha,baja_usr)
 VALUES (3102,32,3,NULL,NULL),(3202,32,4,'2026-01-10','baja_manual');
