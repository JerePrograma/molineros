-- Esquema sintetico cargado en una sola transaccion JDBC. El test hace rollback.
CREATE SCHEMA autorizaciones;
CREATE SCHEMA compras;
CREATE TABLE autorizaciones.test_rp(pr_id_reclamo_prestacional int,pr_id_prestacion int,pr_id_medicamento int,pr_comprobante_tipo text,pr_comprobante_letra text,pr_comprobante_sucursal text,pr_comprobante_nro text,pr_comprobante_fecha date,pr_comprobante_cuit text,pr_baja_fecha date);
CREATE FUNCTION autorizaciones.reclamos_prestacionales_prestaciones_by_id_reclamo(integer) RETURNS SETOF autorizaciones.test_rp LANGUAGE sql STABLE AS 'SELECT * FROM autorizaciones.test_rp WHERE $1=0 OR pr_id_reclamo_prestacional=$1';
CREATE TABLE compras.orden_compra(id_orden_compra int,alta_fecha timestamp);
CREATE TABLE compras.requerimiento_detalle(id_detalle int,id_prestacion int,id_medicamento int);
CREATE TABLE compras.orden_compra_detalle(id_orden_compra int,id_requerimiento_detalle int,cantidad int);
CREATE TABLE public.prestador(id_prestador int,cuit text);
CREATE TABLE public.liquidacion(id_liquidacion int,id_orden_compra int,id_prestador int,alta_fecha timestamp,estado int,compro_a_debitar_tipo text,compro_a_debitar_letra text,sucu int,compro_a_debitar_numero text,fecha_emitido date,baja_fecha date);
CREATE TABLE public.orden_pago_ospim(id_orden_pago int,baja_fecha date);
CREATE TABLE public.orden_pago_ospim_liquidaciones(id_liquidacion int,id_orden_pago_ospim int,baja_fecha date);
CREATE TABLE public.comprobante(id_punto_venta int,compro_tipo text,compro_letra text,compro_sucu int,compro_nro text,cuit text,cuit_acreedor text,baja_fecha date,anulado_fecha date);
CREATE TABLE public.comprobante_liquidacion(id_punto_venta int,compro_tipo text,compro_letra text,compro_sucu int,compro_nro text,cuit text,id_liquidacion int);
CREATE TABLE public.comprobante_orden_pago_ospim(id_punto_venta int,compro_tipo text,compro_letra text,compro_sucu int,compro_nro text,cuit text,id_orden_pago_ospim int);
INSERT INTO compras.orden_compra VALUES(7,'2010-01-01'),(8,'2010-01-01'),(10,'2010-01-01');
INSERT INTO public.prestador VALUES (1,'991-11'),(2,'992-22');
INSERT INTO compras.requerimiento_detalle VALUES (11,20,0),(12,0,30),(13,21,0);
INSERT INTO compras.orden_compra_detalle VALUES (7,11,1),(7,12,2),(7,13,0),(8,11,1);
INSERT INTO autorizaciones.test_rp VALUES
 (700,20,0,'FCP','A','0001','000001','2010-01-03','991-11',NULL),
 (700,20,0,'FCP','A','0001','000001','2010-01-03','991-11',NULL),
 (700,0,30,'FCE','A','01','002','2010-01-04','991-11',NULL),
 (700,20,0,'FCP','A','0001','000009','2010-01-03','992-22',NULL),
 (700,21,0,'FCP','A','0001','000008','2010-01-03','991-11',NULL),
 (700,20,0,'REM','A','0001','000007','2010-01-03','991-11',NULL),
 (700,20,0,'FCP','A','0001','000006','2010-01-03','991-11','2010-01-04'),
 (700,20,0,'FCP','A','0001',' ','2010-01-03','991-11',NULL),
 (701,20,0,'FCP','A','1','701','2010-01-03','991-11',NULL);
INSERT INTO public.liquidacion VALUES
 (100,0,1,'2010-01-07',1,'FCP','A',1,'1','2010-01-03',NULL),
 (190,0,2,'2010-01-07',1,'FCP','A',1,'1','2010-01-03',NULL),
 (191,51,1,'2010-01-07',1,'FCP','A',1,'1','2010-01-03',NULL),
 (192,0,1,'2010-01-07',1,'FCP','A',1,'1','2010-01-03','2010-01-08'),
 (101,7,1,'2010-01-07',2,'FCP','B',2,'000003','2010-01-06',NULL),
 (193,7,2,'2010-01-07',2,'FCP','B',2,'000004','2010-01-06',NULL),
 (194,7,1,'1990-01-01',2,'FCP','B',2,'000005','1990-01-01',NULL),
 (195,7,1,'2010-01-07',2,'FCP','B',2,'000006','2010-01-06','2010-01-08'),
 (102,10,1,'2010-01-07',1,NULL,NULL,NULL,NULL,NULL,NULL);
INSERT INTO public.orden_pago_ospim VALUES(200,NULL),(201,NULL),(202,NULL),(203,'2010-01-09'),(204,NULL),(205,NULL),(206,NULL),(207,NULL);
INSERT INTO public.orden_pago_ospim_liquidaciones VALUES(100,200,NULL),(100,203,NULL),(100,204,'2010-01-09'),(101,207,NULL);
INSERT INTO public.comprobante VALUES
 (1,'FCP','A',1,'000001','fiscal','99111',NULL,NULL),
 (2,'FCP','A',1,'000001','fiscal','99222',NULL,NULL),
 (3,'FCP','A',1,'000001','fiscal','99111',NULL,'2010-01-09'),
 (4,'FCP','A',1,'000001','fiscal','99111','2010-01-09',NULL),
 (5,'FCE','A',1,'2','fiscal','99111',NULL,NULL);
INSERT INTO public.comprobante_orden_pago_ospim VALUES(1,'FCP','A',1,'000001','fiscal',200),(1,'FCP','A',1,'000001','fiscal',201),(2,'FCP','A',1,'000001','fiscal',205),(3,'FCP','A',1,'000001','fiscal',205),(4,'FCP','A',1,'000001','fiscal',205),(5,'FCE','A',1,'2','fiscal',202);

-- La referencia de cabecera es distinta de ambas facturas del puente.
ALTER TABLE public.comprobante ADD fecha_emision date;
INSERT INTO public.liquidacion VALUES
 (110,7,1,'2010-01-08',2,'FCP','C',9,'CABECERA','2010-01-07',NULL),
 (111,7,1,'2010-01-08',2,'FCP','C',9,'ANULADO','2010-01-07',NULL),
 (112,7,1,'2010-01-08',2,'FCP','C',9,'00000000','2010-01-07',NULL);
INSERT INTO public.comprobante VALUES
 (6,'FCP','A',2,'301','fiscal','99111',NULL,NULL,'2010-01-04'),
 (7,'FCE','B',3,'302','fiscal','99111',NULL,NULL,'2010-01-05'),
 (8,'FCE','B',3,'303','fiscal','99222',NULL,NULL,'2010-01-05'),
 (9,'FCE','B',3,'304','fiscal','99111',NULL,'2010-01-06','2010-01-05');
INSERT INTO public.comprobante_liquidacion VALUES
 (6,'FCP','A',2,'301','fiscal',110),(7,'FCE','B',3,'302','fiscal',110),
 (8,'FCE','B',3,'303','fiscal',110),(9,'FCE','B',3,'304','fiscal',111);
INSERT INTO autorizaciones.test_rp VALUES
 (700,20,0,'FCP','A','1','00000000','2010-01-03','991-11',NULL);

-- Proyecciones de RP y de Consulta Gral para probar el consumo JDBC de Compras.
-- Las funciones sinteticas no intentan reproducir el calculo interno de Liquidaciones.
ALTER TABLE compras.orden_compra ADD id_requerimiento integer;
UPDATE compras.orden_compra SET id_requerimiento=1000+id_orden_compra;
INSERT INTO compras.orden_compra (id_orden_compra,alta_fecha,id_requerimiento)
 SELECT i, date '2010-01-01', 1000+i FROM generate_series(11,21) i;
CREATE TABLE compras.requerimiento_reclamo_prestacional (
    id_requerimiento integer, id_reclamo_prestacional integer, estado varchar, baja_fecha date
);
CREATE TABLE autorizaciones.reclamos_prestacionales (
    id integer PRIMARY KEY, baja_fecha date, estado integer, evaluacion varchar
);
CREATE FUNCTION autorizaciones.reclamoprestaciones_by_id(integer)
RETURNS TABLE(rp_id_reclamo integer, rp_id_estado integer, rp_evaluacion varchar)
LANGUAGE sql STABLE AS $rp$
    SELECT id,estado,evaluacion FROM autorizaciones.reclamos_prestacionales WHERE id=$1
$rp$;
INSERT INTO autorizaciones.reclamos_prestacionales VALUES
 (700,NULL,3,'AUTORIZADO'), (701,NULL,1,'AUTORIZADO'), (702,NULL,3,'RECHAZADO'),
 (703,NULL,3,'AUTORIZADO'), (704,'2010-02-01',3,'AUTORIZADO'), (705,NULL,3,'AUTORIZADO'),
 (706,NULL,3,'AUTORIZADO'), (707,NULL,3,'AUTORIZADO'), (708,NULL,3,'AUTORIZADO'),
 (709,NULL,3,'AUTORIZADO'), (710,NULL,3,'AUTORIZADO');
INSERT INTO compras.requerimiento_reclamo_prestacional VALUES
 (1007,700,'VINCULADO',NULL), (1011,701,'VINCULADO',NULL), (1012,702,'VINCULADO',NULL),
 (1013,703,'VINCULADO',NULL), (1014,704,'VINCULADO',NULL), (1015,705,'VINCULADO','2010-02-01'),
 (1016,999,'VINCULADO',NULL), (1017,706,'ERROR',NULL), (1018,707,'VINCULADO',NULL),
 (1019,708,'VINCULADO',NULL), (1020,709,'VINCULADO',NULL), (1021,710,'VINCULADO',NULL);
INSERT INTO compras.orden_compra_detalle
 SELECT i,11,1 FROM generate_series(11,21) i;
INSERT INTO autorizaciones.test_rp VALUES
 (702,20,0,'FCP','A','1','702','2010-01-03','991-11',NULL),
 (707,20,0,'FCP','A','7','707','2010-02-03','991-11',NULL),
 (707,20,0,'FCP','A','7','707','2010-02-01','991-11',NULL),
 (708,20,0,'FCP','A','1','708',NULL,'991-11',NULL),
 (709,20,0,'FCP','A','1','709','2010-02-03','991-11',NULL),
 (710,20,0,'FCP','A','1','710','2010-02-03','991-11',NULL);
ALTER TABLE public.liquidacion ADD fecha_recibido date;
UPDATE public.liquidacion SET fecha_recibido=date '2010-01-13';
UPDATE public.liquidacion SET fecha_recibido=date '2010-01-09' WHERE id_liquidacion=111;
ALTER TABLE public.orden_pago_ospim ADD alta_fecha timestamp;
UPDATE public.orden_pago_ospim SET alta_fecha=timestamp '2010-01-13';
UPDATE public.orden_pago_ospim SET alta_fecha=timestamp '2010-01-08' WHERE id_orden_pago IN (201,207);
CREATE FUNCTION public.trae_fecha_ultimo_per_contable()
RETURNS TABLE(fecha_cierre date) LANGUAGE sql STABLE AS 'SELECT date ''2010-01-10''';

CREATE TABLE public.test_consulta_gral (
    cuit varchar, tipo varchar, letra varchar, sucursal integer, numero varchar, fecha date,
    origen varchar, reclamo numeric, liquidacion numeric, orden_pago numeric,
    total numeric, pagado numeric, fecha_transferencia date
);
-- Las filas ajenas comparten el numero fiscal, como ocurre en la consulta por CUIT.
INSERT INTO public.test_consulta_gral VALUES
 ('99111','FCP','A',1,'00000001','2009-12-31','REC_PRESTA',700,100,200,100.50,40.25,'2010-01-11'),
 ('99111','FCP','A',1,'00000001','2009-12-31','REC_PRESTA',700,100,201,100.50,0.00,NULL),
 ('99111','FCP','A',1,'00000001','2009-12-31','REC_PRESTA',701,100,204,100.50,100.50,'2010-01-19'),
 ('99111','FCP','A',1,'00000001','2009-12-31','PPP Rechazado',700,100,206,100.50,100.50,'2010-01-19'),
 ('99222','FCP','A',1,'00000001','2009-12-31','REC_PRESTA',700,190,205,100.50,100.50,'2010-01-19'),
 ('99111','FCE','A',1,'000002','2009-12-31','REC_PRESTA',700,NULL,202,42.00,42.00,'2010-01-18'),
 ('99111','FCP','A',1,'708','2010-01-06','REC_PRESTA',708,NULL,NULL,77,NULL,NULL),
 ('99111','FCP','A',1,'710','2010-02-03','REC_PRESTA',710,NULL,NULL,25,0,NULL);
-- Las referencias fiscales numeric invalidas no deben redondear a la liquidacion 100
-- ni a la OP 200, ni impedir que se recuperen las filas validas de esta misma factura.
INSERT INTO public.test_consulta_gral (cuit,tipo,letra,sucursal,numero,origen,reclamo,liquidacion,orden_pago,total)
 SELECT '99111','FCP','A',1,'00000001','REC_PRESTA',700,liq,op,781
 FROM (VALUES (100.1,200),(100,200.1),(2147483648,200),(-2147483649,200),
              (100,2147483648),(100,-2147483649)) AS referencias(liq,op);

-- El comprobante del RP 710 queda en la segunda pagina para la misma sucursal.
INSERT INTO public.test_consulta_gral
 SELECT '99111','FCP','A',1,'710',date '2010-02-03','REC_PRESTA',i,NULL,NULL,99,99,date '2010-02-08'
 FROM generate_series(600,652) i;
CREATE FUNCTION public.buscar_comprobantes_global(varchar,varchar,varchar,varchar,varchar,integer)
RETURNS TABLE(cuit varchar,tipo varchar,letra varchar,sucursal integer,numero varchar,fecha date,
              origen varchar,reclamo numeric,liquidacion numeric,orden_pago numeric,
              total numeric,pagado numeric,fecha_transferencia date,total_registros integer)
LANGUAGE plpgsql STABLE AS $gral$
BEGIN
    IF nullif(btrim($5),'') IS NULL OR $6 IS DISTINCT FROM 0 THEN
        RAISE EXCEPTION 'Compras debe consultar todas las coincidencias de un numero fiscal concreto';
    END IF;
    IF $4='7' THEN
        RAISE EXCEPTION 'Consulta Gral temporalmente no disponible (fixture)';
    END IF;
    -- Consulta Gral compara ocho digitos y devuelve todas las filas para pagina 0.
    RETURN QUERY SELECT g.cuit,g.tipo,g.letra,g.sucursal,lpad(right(trim(g.numero),8),8,'0')::varchar,
        g.fecha,g.origen,g.reclamo,g.liquidacion,g.orden_pago,g.total,g.pagado,g.fecha_transferencia,
        (count(*) OVER ())::integer FROM public.test_consulta_gral g
     WHERE g.cuit=$1 AND g.tipo=$2 AND g.letra=$3 AND g.sucursal::text=$4
       AND lpad(right(trim(g.numero),8),8,'0')=lpad($5,8,'0')
     ORDER BY g.reclamo,g.orden_pago;
END;
$gral$;


-- La baja de la OP no elimina una liquidacion vigente ni prueba un pago.
INSERT INTO compras.orden_compra VALUES
 (22,date '2010-01-01',1022), (23,date '2010-01-01',1023);
INSERT INTO compras.orden_compra_detalle VALUES (22,11,1),(23,11,1);
INSERT INTO compras.requerimiento_reclamo_prestacional VALUES
 (1022,711,'VINCULADO',NULL),(1023,712,'VINCULADO',NULL);
INSERT INTO autorizaciones.reclamos_prestacionales VALUES
 (711,NULL,3,'AUTORIZADO'),(712,NULL,3,'AUTORIZADO');
INSERT INTO autorizaciones.test_rp VALUES
 (711,20,0,'FCP','A','1','711','2010-02-03','991-11',NULL),
 (712,20,0,'FCP','A','1','712','2010-02-03','991-11',NULL);
INSERT INTO public.liquidacion(id_liquidacion,id_orden_compra,id_prestador,alta_fecha,estado,fecha_recibido)
 VALUES(113,NULL,1,'2010-02-03',2,'2010-02-03'), (114,NULL,1,'2010-02-03',2,'2010-02-03');
INSERT INTO public.test_consulta_gral VALUES
 ('99111','FCP','A',1,'711','2010-02-03','REC_PRESTA',711,113,203,88,80,'2010-02-08'),
 ('99111','FCP','A',1,'712','2010-02-03','REC_PRESTA',712,114,203,88,80,'2010-02-08'),
 ('99111','FCP','A',1,'712','2010-02-03','REC_PRESTA',712,114,200,88,70,'2010-02-07');

-- Lineas del mismo documento fiscal con ceros de relleno y fechas parciales o contradictorias.
INSERT INTO compras.orden_compra VALUES
 (24,date '2010-01-01',1024), (25,date '2010-01-01',1025);
INSERT INTO compras.orden_compra_detalle VALUES (24,11,1),(25,11,1);
INSERT INTO compras.requerimiento_reclamo_prestacional VALUES
 (1024,713,'VINCULADO',NULL),(1025,714,'VINCULADO',NULL);
INSERT INTO autorizaciones.reclamos_prestacionales VALUES
 (713,NULL,3,'AUTORIZADO'),(714,NULL,3,'AUTORIZADO');
INSERT INTO autorizaciones.test_rp VALUES
 (713,20,0,'FCP','A','1','713','2010-02-03','991-11',NULL),
 (713,20,0,'FCP','A','0001','00000713',NULL,'991-11',NULL),
 (714,20,0,'FCP','A','1','714','2010-02-03','991-11',NULL),
 (714,20,0,'FCP','A','0001','00000714','2010-02-04','991-11',NULL),
 (714,20,0,'FCP','A','01','000714','2010-02-01','991-11',NULL),
 (714,20,0,'FCP','A','01','000714','2010-02-04','991-11',NULL);
INSERT INTO public.test_consulta_gral VALUES
 ('99111','FCP','A',1,'714','2010-02-09','REC_PRESTA',714,114,200,120,70,'2010-02-12'),
 ('99111','FCP','A',1,'714','2010-02-09','REC_PRESTA',714,114,201,120,50,'2010-02-14');

-- La OC anterior al snapshot de CUIT puede identificar al emisor por su propio presupuesto.
ALTER TABLE compras.orden_compra ADD id_presupuesto integer;
CREATE TABLE compras.requerimiento_presupuesto (
    id_requerimiento_presupuesto integer PRIMARY KEY, id_requerimiento integer,
    tipo_documento integer, empresa_cuit varchar
);
INSERT INTO compras.orden_compra VALUES
 (26,date '2010-01-01',1026,66), (27,date '2010-01-01',1027,67),
 (28,date '2010-01-01',1028,68), (29,date '2010-01-01',1029,69);
INSERT INTO compras.requerimiento_presupuesto VALUES
 (66,1026,3,'99-99999999-9'), (67,2027,3,'99-99999999-9'),
 (68,1028,1,'99-99999999-9'), (69,1029,3,'999-99');
INSERT INTO compras.orden_compra_detalle
 SELECT i,11,1 FROM generate_series(26,29) i;
INSERT INTO compras.requerimiento_reclamo_prestacional
 SELECT 1000+i,689+i,'VINCULADO',NULL::date FROM generate_series(26,29) i;
INSERT INTO autorizaciones.reclamos_prestacionales
 SELECT 689+i,NULL::date,3,'AUTORIZADO' FROM generate_series(26,29) i;
INSERT INTO autorizaciones.test_rp
 SELECT 689+i,20,0,'FCP','B','2', (689+i)::text, date '2010-02-08','99-99999999-9',NULL::date
 FROM generate_series(26,29) i;
INSERT INTO public.test_consulta_gral VALUES
 ('99999999999','FCP','B',2,'00000715','2010-02-09','REC_PRESTA',715,NULL,200,75.25,70.00,'2010-02-10');
