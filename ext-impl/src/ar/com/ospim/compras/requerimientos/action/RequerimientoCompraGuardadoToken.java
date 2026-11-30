package ar.com.ospim.compras.requerimientos.action;

import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

import javax.portlet.ActionRequest;
import javax.portlet.PortletSession;
import javax.portlet.PortletRequest;
import javax.portlet.RenderRequest;

public final class RequerimientoCompraGuardadoToken {

    public static final String PARAMETRO = "compras_save_token";

    private static final String ATRIBUTO = "COMPRAS_SAVE_TOKEN";
    private static final String SESION = "COMPRAS_SAVE_TOKENS";
    private static final int MAX_TOKENS = 20;

    private static final Object BLOQUEO = new Object();

    private RequerimientoCompraGuardadoToken() {
    }

    public static void publicar(RenderRequest request) {
        if (request == null) {
            return;
        }

        request.setAttribute(ATRIBUTO, emitir(request));
    }

    static String emitir(PortletRequest request) {
        String token = UUID.randomUUID().toString();

        PortletSession session =
                request.getPortletSession();

        synchronized (BLOQUEO) {
            Set<String> tokens =
                    copiarTokens(
                            session.getAttribute(
                                    SESION
                            )
                    );

            while (tokens.size() >= MAX_TOKENS) {
                Iterator<String> iterator =
                        tokens.iterator();

                if (!iterator.hasNext()) {
                    break;
                }

                iterator.next();
                iterator.remove();
            }

            tokens.add(token);

            session.setAttribute(
                    SESION,
                    tokens
            );
        }

        return token;
    }

    public static void consumir(
            ActionRequest request,
            String valor)
            throws ValidacionCompraException {

        if (request == null) {
            throw new IllegalArgumentException(
                    "No se recibio la solicitud de guardado."
            );
        }

        String token =
                valor != null
                        ? valor.trim()
                        : "";

        PortletSession session =
                request.getPortletSession(false);

        if (session == null) {
            throw rechazoEnvio("La sesión de Compras ya no está disponible. "
                    + "Vuelva a ingresar y consulte el registro antes de guardar.");
        }
        if (token.length() == 0 || "null".equals(token)) {
            throw rechazoEnvio("Falta la confirmación del formulario. "
                    + "Vuelva a abrir la ficha desde el listado y revise los datos antes de guardar.");
        }

        synchronized (BLOQUEO) {
            Set<String> tokens =
                    copiarTokens(
                            session.getAttribute(
                                    SESION
                            )
                    );

            if (!tokens.remove(token)) {
                throw rechazoEnvio("Este formulario ya no está vigente. Abra la ficha desde el listado "
                        + "y compruebe si los cambios ya se guardaron antes de repetir la operación.");
            }

            if (tokens.isEmpty()) {
                session.removeAttribute(
                        SESION
                );
            } else {
                session.setAttribute(
                        SESION,
                        tokens
                );
            }
        }
    }

    private static Set<String> copiarTokens(Object valor) {
        Set<String> tokens = new LinkedHashSet<String>();

        if (valor instanceof Set) {
            for (Object item : (Set<?>) valor) {
                if (item instanceof String) {
                    tokens.add((String) item);
                }
            }
        }

        return tokens;
    }

    private static ValidacionCompraException rechazoEnvio(String motivo) {
        return new ValidacionCompraException("guardar", "No se procesó este envío. " + motivo);
    }
}
