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

    public static void publicarRevisionOC(RenderRequest request, int idRequerimiento, long idPreparacion) {
        request.setAttribute("compras.tokenRevisionOC", emitir(request, ".oc." + idRequerimiento + "." + idPreparacion));
    }

    static String emitirCambioAdjudicado(PortletRequest request, int id, int nuevo, String revision) {
        return emitir(request, contextoCambioAdjudicado(id, nuevo, revision));
    }

    private static String contextoCambioAdjudicado(int id, int nuevo, String revision) {
        if (id <= 0 || nuevo <= 0 || revision == null || !revision.matches("[a-zA-Z0-9_-]{1,128}")) {
            throw new IllegalArgumentException("Vuelva a revisar la oferta y sus efectos.");
        }
        return ".adjudicado." + id + "." + nuevo + "." + revision;
    }

    static void consumirCambioAdjudicado(ActionRequest request, int id, int nuevo, String revision)
            throws ValidacionCompraException {
        String valor = request.getParameter(PARAMETRO);
        if (valor == null || !valor.endsWith(contextoCambioAdjudicado(id, nuevo, revision))) {
            throw rechazoEnvio("El formulario no corresponde a esta propuesta de cambio.");
        }
        consumirToken(request, valor);
    }

    private static String contextoCotizacion(int id, int prestador, String revision) {
        if (id <= 0 || prestador <= 0 || revision == null || !revision.matches("[a-f0-9]{32}")) {
            throw new IllegalArgumentException("Vuelva a abrir la cotización que desea rectificar.");
        }
        return ".cotizacion." + id + "." + prestador + "." + revision;
    }

    static String emitirRectificacionCotizacion(PortletRequest request, int id, int prestador, String revision) {
        return emitir(request, contextoCotizacion(id, prestador, revision));
    }

    static void consumirRectificacionCotizacion(ActionRequest request, String valor,
            int id, int prestador, String revision) throws ValidacionCompraException {
        if (valor == null || !valor.endsWith(contextoCotizacion(id, prestador, revision))) {
            throw rechazoEnvio("El formulario no corresponde a la cotización revisada.");
        }
        consumirToken(request, valor);
    }

    private static String contextoEmpresa(int id, int documento, String revision) {
        if (id <= 0 || documento < 0 || revision == null || !revision.matches("[a-f0-9]{32}")) {
            throw new IllegalArgumentException("Vuelva a abrir la cotización de la empresa.");
        }
        return ".cotizacionEmpresa." + id + "." + documento + "." + revision;
    }

    static String emitirCotizacionEmpresa(PortletRequest request, int id, int documento, String revision) {
        return emitir(request, contextoEmpresa(id, documento, revision));
    }

    static void consumirCotizacionEmpresa(ActionRequest request, String token, int id, int documento, String revision)
            throws ValidacionCompraException {
        if (token == null || !token.endsWith(contextoEmpresa(id, documento, revision))) {
            throw rechazoEnvio("El formulario no corresponde a la cotización de empresa seleccionada.");
        }
        consumirToken(request, token);
    }

    private static String contextoAdjuntos(int id, String revision) {
        if (id <= 0 || revision == null || !revision.matches("[a-f0-9]{64}")) {
            throw new IllegalArgumentException("Vuelva a abrir los adjuntos del requerimiento.");
        }
        return ".adjuntos." + id + "." + revision;
    }

    static String emitirRectificacionAdjuntos(PortletRequest request, int id, String revision) {
        return emitir(request, contextoAdjuntos(id, revision));
    }

    static void consumirRectificacionAdjuntos(ActionRequest request, String token, int id, String revision)
            throws ValidacionCompraException {
        if (token == null || !token.endsWith(contextoAdjuntos(id, revision))) {
            throw rechazoEnvio("El formulario no corresponde a los adjuntos revisados.");
        }
        consumirToken(request, token);
    }

    static String emitir(PortletRequest request) {
        return emitir(request, "");
    }

    private static String emitir(PortletRequest request, String contexto) {
        String token = UUID.randomUUID().toString() + contexto;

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

    public static void consumirRevisionOC(ActionRequest request, int idRequerimiento, long idPreparacion)
            throws ValidacionCompraException {
        String valor = request.getParameter(PARAMETRO);
        if (valor == null || !valor.endsWith(".oc." + idRequerimiento + "." + idPreparacion)) {
            throw rechazoEnvio("Vuelva a abrir la versión de la OC externa que desea confirmar.");
        }
        consumirToken(request, valor);
    }

    public static void consumir(ActionRequest request, String valor) throws ValidacionCompraException {
        if (valor != null && valor.indexOf(".adjuntos.") >= 0) {
            throw rechazoEnvio("El formulario corresponde a la rectificación de adjuntos.");
        }
        if (valor != null && valor.indexOf(".cotizacion.") >= 0) {
            throw rechazoEnvio("El formulario corresponde a una rectificación de cotización.");
        }
        if (valor != null && valor.indexOf(".adjudicado.") >= 0) {
            throw rechazoEnvio("El formulario corresponde a un cambio de adjudicatario.");
        }
        if (valor != null && valor.indexOf(".oc.") >= 0) {
            throw rechazoEnvio("El formulario corresponde a la revisión de una OC externa.");
        }
        consumirToken(request, valor);
    }

    private static void consumirToken(ActionRequest request, String valor) throws ValidacionCompraException {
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
