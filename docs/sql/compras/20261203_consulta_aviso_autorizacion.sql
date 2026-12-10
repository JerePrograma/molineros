BEGIN;

-- Para volver a intentar el aviso, el notificador necesita poder reservar el requerimiento.
CREATE OR REPLACE FUNCTION compras.aviso_autorizacion_sin_reserva(p_requerimiento integer)
RETURNS boolean
LANGUAGE sql STABLE STRICT AS $func$
    SELECT NOT EXISTS (
        SELECT 1
        FROM compras.requerimiento_autorizacion_notificacion
        WHERE id_requerimiento = p_requerimiento
    );
$func$;

COMMIT;
