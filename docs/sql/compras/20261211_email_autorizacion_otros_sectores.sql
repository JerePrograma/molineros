-- Destinatarios iniciales del aviso de autorizacion con RP para los demas sectores.
BEGIN;
SET LOCAL lock_timeout = '2s';
SET LOCAL statement_timeout = '15s';
LOCK TABLE public.system_config IN SHARE ROW EXCLUSIVE MODE;
DO $configuracion$
DECLARE
    clave CONSTANT text := 'COMPRAS_EMAIL_AUTORIZACION_OTROS_SECTORES';
BEGIN
    IF (SELECT count(*) FROM public.system_config WHERE id = clave) > 1 THEN
        RAISE EXCEPTION 'La clave % esta duplicada en system_config.', clave;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.system_config WHERE id = clave) THEN
        INSERT INTO public.system_config (id, valor)
        VALUES (clave, 'cdoumerc@ospim.org.ar;rdecandido@ospim.org.ar');
    END IF;
END;
$configuracion$;
COMMIT;
