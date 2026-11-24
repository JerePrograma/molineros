BEGIN;

ALTER TABLE public.prestador
    ADD COLUMN IF NOT EXISTS email_orden_compra varchar(254);

COMMIT;
