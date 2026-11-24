-- Padrones sinteticos para las lecturas de Busqueda que usa la edicion de OC.
ALTER TABLE autorizaciones.nomenclador
    ADD COLUMN id_tipo_nomenclador integer;
ALTER TABLE compras.requerimiento_detalle
    ADD COLUMN id_tipo_prestacion smallint;
ALTER TABLE compras.requerimiento_presupuesto
    ADD COLUMN numero_receta character varying(100),
    ADD COLUMN dl_group_id bigint,
    ADD COLUMN dl_folder_id bigint,
    ADD COLUMN dl_file_entry_id bigint,
    ADD COLUMN dl_file_uuid character varying(75),
    ADD COLUMN nombre_original character varying(255),
    ADD COLUMN nombre_persistido character varying(255),
    ADD COLUMN titulo character varying(240),
    ADD COLUMN alta_fecha timestamp without time zone,
    ADD COLUMN alta_usr character varying(100),
    ADD COLUMN baja_usr character varying(100);
CREATE TABLE compras.tipo_prestacion (
    id_tipo_prestacion smallint,
    descripcion character varying(120)
);
ALTER TABLE informacion_afip.empresa
    ADD COLUMN baja_fecha timestamp without time zone;
CREATE TABLE public.afi_domicilio (
    cuil_titular character varying(13),
    inte integer,
    domi_tipo character varying(1),
    localidad integer, provincia integer,
    calle varchar(100), numero varchar, piso varchar(5), depto varchar(4),
    cod_area_telefono varchar(10), telefono varchar(100),
    cod_area_celular varchar(10), celular varchar(100),
    alta_usr character varying(15),
    baja_fecha timestamp without time zone,
    id_domicilio integer
);
ALTER TABLE public.afiliado
    ADD COLUMN id_ospim integer,
    ADD COLUMN documento_tipo character varying(4),
    ADD COLUMN id_seccional integer,
    ADD COLUMN docu_numero character varying(15),
    ADD COLUMN email character varying(50);
CREATE TABLE public.localidad (
    id_localidad integer,
    detalle character varying
);
ALTER TABLE public.prestador
    ADD COLUMN sucursal character varying(6);
CREATE TABLE public.provincia (
    id_provincia integer,
    detalle character varying
);
CREATE TABLE public.seccional (
    id_seccional integer,
    descripcion character varying(150)
);
CREATE TABLE public.system_config (
    id character varying,
    valor character varying
);

-- Fallo fisico controlado despues de insertar la cabecera. El Helper obtiene la cantidad
-- del requerimiento, por lo que una cantidad manipulada en el DTO no fuerza un rechazo SQL.
CREATE FUNCTION compras.rechazar_detalle_fixture_orden() RETURNS trigger
LANGUAGE plpgsql AS $fixture$
BEGIN
    IF EXISTS (SELECT 1 FROM compras.orden_compra o
               WHERE o.id_orden_compra=NEW.id_orden_compra AND o.alta_usr='emisor_fallido') THEN
        RAISE check_violation USING MESSAGE='Detalle rechazado por la prueba de rollback.';
    END IF;
    RETURN NEW;
END;
$fixture$;
CREATE TRIGGER rechazar_detalle_fixture_orden BEFORE INSERT ON compras.orden_compra_detalle
FOR EACH ROW EXECUTE PROCEDURE compras.rechazar_detalle_fixture_orden();

ALTER TABLE compras.orden_compra
    ADD CONSTRAINT ck_error_edicion_fixture CHECK (modi_usr IS DISTINCT FROM 'editor_fallo_sql');

-- Prestaciones con padron resuelto. La OC 1002 es historica y tiene fecha de entrega NULL.
INSERT INTO autorizaciones.nomenclador (id_prestacion,codigo,descripcion,id_tipo_nomenclador)
VALUES (2002,'MED2002','Descripcion del padron',10);
INSERT INTO compras.requerimiento_detalle
    (id_detalle,id_requerimiento,cantidad,tipo_item,id_prestacion,id_tipo_nomenclador,
     codigo_nomenclador,descripcion_nomenclador,precio_unitario_estimado,precio_total_estimado,observaciones)
VALUES (2108,1008,1,'NOMENCLADOR',2002,10,'MED2002','Descripcion del renglon',12,12,'Nota tecnica');

INSERT INTO public.medicamentos (id_medicamento,troquel,nombre,presentacion)
VALUES (2118,712118,'Producto historico','caja de diez');
INSERT INTO compras.requerimiento_detalle
    (id_detalle,id_requerimiento,cantidad,tipo_item,id_medicamento,troquel,nombre_medicamento,
     precio_unitario_estimado,precio_total_estimado,observaciones)
VALUES (2118,1008,1,'MEDICAMENTO',2118,712118,'Nombre historico',20,20,'Nota de farmacia');
