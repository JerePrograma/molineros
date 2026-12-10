-- Las ofertas historicas pueden omitir la forma de pago. El alta habitual conserva su valor por defecto.
BEGIN;
ALTER TABLE compras.requerimiento_comparativa ALTER COLUMN forma_pago DROP NOT NULL;
COMMIT;
