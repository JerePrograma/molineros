\set ON_ERROR_STOP on
-- Ejecutar en una base vacia de prueba.
CREATE SCHEMA compras;
CREATE SCHEMA autorizaciones;
CREATE TABLE autorizaciones.nomenclador(id_prestacion int PRIMARY KEY, codigo text, descripcion text);
CREATE TABLE compras.requerimiento_detalle(
    id_detalle int PRIMARY KEY, id_prestacion int, id_requerimiento int, id_prestador int,
    cantidad int, baja_fecha timestamp, baja_por_adjudicacion boolean);
CREATE TABLE public.prestador(id_prestador int PRIMARY KEY, descripcion text);
CREATE TABLE compras.requerimiento_cotizacion_prestador(id_requerimiento int, id_prestador int, estado_envio varchar);
CREATE TABLE compras.requerimiento_presupuesto(id_requerimiento int, id_prestador int, tipo_documento int, baja_fecha timestamp);
CREATE TABLE compras.requerimiento_comparativa(id_comparativa int PRIMARY KEY, id_requerimiento int, id_prestador int);
INSERT INTO public.prestador SELECT i, 'Prestador ' || i FROM generate_series(1,11) i;
INSERT INTO compras.requerimiento_cotizacion_prestador VALUES
    (100,1,'INCORPORADO'), (100,2,'Enviado de prueba'), (100,3,'Cotizado de prueba'),
    (100,4,'ERROR'), (101,10,'Enviado de prueba');
INSERT INTO compras.requerimiento_presupuesto VALUES
    (100,2,1,NULL), (100,5,1,NULL), (100,7,1,now()), (100,8,3,NULL), (101,9,1,NULL);
INSERT INTO compras.requerimiento_comparativa VALUES (600,100,6), (610,100,2), (620,101,11);
INSERT INTO autorizaciones.nomenclador VALUES (11,'9999009','Envio'), (12,'A','Articulo');
INSERT INTO compras.requerimiento_detalle VALUES
    (10,11,100,7,0,now(),true),    -- envio omitido aun sin una oferta
    (20,12,100,7,0,NULL,NULL),     -- cero activo en expedientes antiguos
    (30,11,100,7,0,now(),false),   -- baja manual
    (40,12,101,7,0,now(),true),    -- otro requerimiento
    (50,11,100,8,0,now(),true),    -- otro adjudicado
    (60,12,100,7,3,NULL,NULL);     -- ya incluido en los activos
\ir ../../docs/sql/compras/20261211_rectificar_cotizaciones.sql
\ir ../../docs/sql/compras/20261211_rectificar_cotizaciones.sql
DO $verificar$
BEGIN
    IF (SELECT array_agg(id_detalle ORDER BY id_detalle)
        FROM compras.listar_omitidos_rectificacion_cotizaciones(100,7)) IS DISTINCT FROM ARRAY[10,20]
        OR (SELECT codigo FROM compras.listar_omitidos_rectificacion_cotizaciones(100,7) WHERE id_detalle=10)
           IS DISTINCT FROM '9999009' THEN
        RAISE EXCEPTION 'El editor omitio renglones cotizables o incluyo renglones ajenos.';
    END IF;
    IF EXISTS (SELECT 1 FROM compras.listar_omitidos_rectificacion_cotizaciones(999,7)) THEN
        RAISE EXCEPTION 'El editor devolvio un renglon de otro expediente.';
    END IF;
    IF (SELECT array_agg(id_prestador ORDER BY id_prestador)
        FROM compras.listar_prestadores_rectificacion_cotizacion(100,'Enviado de prueba','Cotizado de prueba'))
        IS DISTINCT FROM ARRAY[1,2,3,5,6]
        OR (SELECT id_comparativa FROM compras.listar_prestadores_rectificacion_cotizacion(100,'x','y')
            WHERE id_prestador=6) IS DISTINCT FROM 600 THEN
        RAISE EXCEPTION 'La seleccion de prestadores no respeta el expediente o duplico una oferta.';
    END IF;
END;
$verificar$;
