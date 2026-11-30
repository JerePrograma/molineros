package ar.com.ospim.compras.requerimientos.action;

import ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper;
import ar.com.ospim.compras.requerimientos.helper.NotificarAutorizacionCompraHelper;
import com.liferay.portal.theme.ThemeDisplay;
import com.liferay.portal.kernel.portlet.LiferayWindowState;
import com.liferay.portal.kernel.util.HtmlUtil;
import com.liferay.portal.struts.ActionConstants;
import com.liferay.portal.kernel.util.WebKeys;

import ar.com.ospim.compras.WebKeysCompras;

import ar.com.ospim.compras.requerimientos.beans.NotificacionCotizacionResultado;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;

import ar.com.ospim.compras.requerimientos.service.BusquedaRequerimientoCompraServiceUtil;
import ar.com.ospim.compras.requerimientos.helper.EditarRequerimientoCompraHelper;

import ar.com.ospim.util.PermissionUtil;

import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;

import com.liferay.portal.kernel.servlet.SessionErrors;
import com.liferay.portal.kernel.servlet.SessionMessages;

import com.liferay.portal.kernel.util.ParamUtil;

import com.liferay.portal.model.User;

import com.liferay.portal.service.ServiceContext;
import com.liferay.portal.service.ServiceContextFactory;
import com.liferay.portal.struts.PortletAction;

import com.liferay.portal.util.PortalUtil;

import com.liferay.portlet.documentlibrary.model.DLFileEntry;
import com.liferay.util.servlet.ServletResponseUtil;
import org.apache.struts.action.ActionForm;
import org.apache.struts.action.ActionForward;
import org.apache.struts.action.ActionMapping;

import javax.servlet.http.HttpServletResponse;
import javax.portlet.ActionRequest;
import javax.portlet.ActionResponse;
import javax.portlet.PortletConfig;
import javax.portlet.RenderRequest;
import javax.portlet.RenderResponse;

public class CambiarEstadoRequerimientoCompraAction
        extends PortletAction {

    private static final Log _log =
            LogFactoryUtil.getLog(
                    CambiarEstadoRequerimientoCompraAction.class
            );

    private static final String
            STRUTS_ACTION_VER_REQUERIMIENTO =
            "/compras/ver_requerimiento";

    private static final String
            STRUTS_ACTION_EDITAR_REQUERIMIENTO =
            "/compras/editar_requerimiento";

    private static final String ENVIAR_A_AUTORIZAR = "enviar_a_autorizar";
    private static final String REINTENTAR_AVISO = "reintentar_aviso";

    private final EditarRequerimientoCompraHelper requerimientoHelper =
            new EditarRequerimientoCompraHelper();

    public void processAction(
            ActionMapping mapping,
            ActionForm form,
            PortletConfig portletConfig,
            ActionRequest actionRequest,
            ActionResponse actionResponse)
            throws Exception {

        int idRequerimientoCompra =
                ParamUtil.getInteger(
                        actionRequest,
                        "id_requerimiento_compra",
                        0
                );

        int estadoNuevo =
                ParamUtil.getInteger(
                        actionRequest,
                        "estado_nuevo",
                        0
                );

        String motivoBaja =
                ParamUtil.getString(
                        actionRequest,
                        "motivo_baja",
                        ""
                );

        boolean reintentarNotificaciones =
                ParamUtil.getBoolean(
                        actionRequest,
                        "reintentar_notificaciones",
                        false
                );

        boolean reintentarAutorizacion = ParamUtil.getBoolean(
                actionRequest, "reintentar_autorizacion", false);

        boolean reciboAutorizacion = ParamUtil.getBoolean(actionRequest, "compras_respuesta_autorizacion", false);
        String operacionAviso = actionRequest.getParameter("compras_operacion_aviso");
        if (operacionAviso != null) {
            confirmarAviso(actionRequest, actionResponse, idRequerimientoCompra, estadoNuevo, operacionAviso,
                    reintentarAutorizacion, reintentarNotificaciones || reciboAutorizacion);
            return;
        }
        if (reciboAutorizacion) {
            confirmarAutorizacion(actionRequest, actionResponse, idRequerimientoCompra, estadoNuevo,
                    reintentarNotificaciones || reintentarAutorizacion);
            return;
        }

        String strutsActionDestino =
                STRUTS_ACTION_VER_REQUERIMIENTO;

        String forwardDestino =
                WebKeysCompras
                        .FORWARD_COMPRAS_VER_REQUERIMIENTO;

        actionResponse.setRenderParameter("compras_guardado", "false");
        actionResponse.setRenderParameter("compras_error", "false");
        actionResponse.setRenderParameter("compras_reintento_seguro", "false");
        boolean operacionConfirmada = true;

        try {
            User user =
                    PortalUtil.getUser(
                            actionRequest
                    );

            String usuario =
                    user != null
                            ? user.getScreenName()
                            : "sistema";

            long companyId =
                    PortalUtil.getCompanyId(
                            actionRequest
                    );

            if (reintentarAutorizacion
                    && (reintentarNotificaciones || estadoNuevo != 0)) {
                throw new Exception("La solicitud contiene operaciones incompatibles.");
            }
            if (reintentarAutorizacion) {
                NotificarAutorizacionCompraHelper notificacion =
                        procesarAviso(actionRequest, user, idRequerimientoCompra, true, true);
                operacionConfirmada = registrarResultadoAutorizacion(actionRequest, notificacion);
            } else if (reintentarNotificaciones) {
                validarRolCotizar(
                        user
                );

                ServiceContext serviceContext =
                        ServiceContextFactory.getInstance(
                                DLFileEntry.class.getName(),
                                actionRequest
                        );

                NotificacionCotizacionResultado resultado =
                        requerimientoHelper
                                .reintentarNotificacionesCotizacion(
                                        idRequerimientoCompra,
                                        usuario,
                                        companyId,
                                        serviceContext
                                );

                int estadoPersistido =
                        getEstadoPersistido(
                                idRequerimientoCompra
                        );

                registrarResultado(
                        actionRequest,
                        resultado,
                        false,
                        estadoPersistido
                );
                operacionConfirmada = resultado != null
                        && resultado.getErrores() == 0
                        && resultado.getEmailsInvalidos() == 0
                        && resultado.getPendientesSinClasificar() == 0;

                if (estadoPersistido
                        == ConfiguracionComprasHelper.getEstadoACotizar()) {

                    strutsActionDestino =
                            STRUTS_ACTION_EDITAR_REQUERIMIENTO;

                    forwardDestino =
                            WebKeysCompras
                                    .FORWARD_COMPRAS_EDITAR_REQUERIMIENTO;
                }

            } else if (estadoNuevo
                    == ConfiguracionComprasHelper.getEstadoACotizar()) {

                validarRolCotizar(
                        user
                );

                ServiceContext serviceContext =
                        ServiceContextFactory.getInstance(
                                DLFileEntry.class.getName(),
                                actionRequest
                        );

                NotificacionCotizacionResultado resultado =
                        requerimientoHelper
                                .enviarACotizar(
                                        idRequerimientoCompra,
                                        usuario,
                                        companyId,
                                        serviceContext
                                );

                int estadoPersistido =
                        getEstadoPersistido(
                                idRequerimientoCompra
                        );

                registrarResultado(
                        actionRequest,
                        resultado,
                        true,
                        estadoPersistido
                );
                operacionConfirmada = resultado != null
                        && resultado.getErrores() == 0
                        && resultado.getEmailsInvalidos() == 0
                        && resultado.getPendientesSinClasificar() == 0;

                if (estadoPersistido
                        == ConfiguracionComprasHelper.getEstadoACotizar()) {

                    strutsActionDestino =
                            STRUTS_ACTION_EDITAR_REQUERIMIENTO;

                    forwardDestino =
                            WebKeysCompras
                                    .FORWARD_COMPRAS_EDITAR_REQUERIMIENTO;
                }

            } else if (estadoNuevo
                    == ConfiguracionComprasHelper.getEstadoParaAutorizar()) {

                // Los llamados legacy sin token conservan la reserva persistida del correo.
                NotificarAutorizacionCompraHelper notificacion =
                        procesarAviso(actionRequest, user, idRequerimientoCompra, false, false);

                SessionMessages.add(
                        actionRequest,
                        "estado-requerimiento-compra-actualizado"
                );
                operacionConfirmada = registrarResultadoAutorizacion(actionRequest, notificacion);

            } else if (estadoNuevo
                    == ConfiguracionComprasHelper.getEstadoAutorizado()) {

                autorizarRequerimiento(user, idRequerimientoCompra);

                SessionMessages.add(
                        actionRequest,
                        "estado-requerimiento-compra-actualizado"
                );

            } else if (estadoNuevo
                    == ConfiguracionComprasHelper.getEstadoOrdenCompra()) {

                validarRolCotizar(
                        user
                );

                throw new IllegalArgumentException(
                        "Utilice Crear Orden de Compra para emitir la orden "
                                + "directamente con los datos autorizados."
                );

            } else if (estadoNuevo
                    == ConfiguracionComprasHelper.getEstadoAnulado()) {

                validarRolAnular(
                        user
                );

                requerimientoHelper
                        .anularRequerimiento(
                                idRequerimientoCompra,
                                motivoBaja,
                                usuario
                        );

                SessionMessages.add(
                        actionRequest,
                        "requerimiento-compra-anulado"
                );

            } else {
                throw new Exception(
                        "La transición de estado solicitada "
                                + "no es válida."
                );
            }

            actionResponse.setRenderParameter("compras_guardado",
                    String.valueOf(operacionConfirmada));
            actionResponse.setRenderParameter("compras_error",
                    String.valueOf(!operacionConfirmada));

        } catch (Exception e) {
            actionResponse.setRenderParameter("compras_guardado", "false");
            actionResponse.setRenderParameter("compras_error", "true");
            if (e instanceof NotificarAutorizacionCompraHelper.PreparacionAutorizacionException) {
                actionResponse.setRenderParameter("compras_reintento_seguro", "true");
            }
            _log.error(
                    "Error procesando estado del requerimiento "
                            + "de compra. id="
                            + idRequerimientoCompra
                            + ", estadoNuevo="
                            + estadoNuevo
                            + ", reintentarNotificaciones="
                            + reintentarNotificaciones
                            + ", reintentarAutorizacion="
                            + reintentarAutorizacion,
                    e
            );

            SessionErrors.add(
                    actionRequest,
                    "estado-requerimiento-compra-error"
            );

            actionRequest.setAttribute(
                    WebKeysCompras.ERROR_PARA_ALERT,
                    mensajeError(
                            e
                    )
            );
        }

        actionResponse.setRenderParameter(
                "struts_action",
                strutsActionDestino
        );

        if (idRequerimientoCompra > 0) {
            actionResponse.setRenderParameter(
                    "id_requerimiento_compra",
                    String.valueOf(
                            idRequerimientoCompra
                    )
            );
        }

        setForward(
                actionRequest,
                forwardDestino
        );
    }

    public ActionForward render(
            ActionMapping mapping,
            ActionForm form,
            PortletConfig portletConfig,
            RenderRequest renderRequest,
            RenderResponse renderResponse)
            throws Exception {

        if (ActionConstants.COMMON_NULL.equals(getForward(renderRequest))) {
            return mapping.findForward(ActionConstants.COMMON_NULL);
        }
        return mapping.findForward(WebKeysCompras.FORWARD_COMPRAS_VER_REQUERIMIENTO);
    }

    protected NotificarAutorizacionCompraHelper obtenerNotificacionHelper() {
        return new NotificarAutorizacionCompraHelper();
    }

    private NotificarAutorizacionCompraHelper procesarAviso(ActionRequest request, User user, int id,
            boolean reintento, boolean tokenObligatorio) throws Exception {
        validarRolCotizar(user);
        String token = ParamUtil.getString(request, RequerimientoCompraGuardadoToken.PARAMETRO, "");
        if (tokenObligatorio || token.trim().length() > 0) {
            RequerimientoCompraGuardadoToken.consumir(request, token);
        }
        if (reintento && !"SI".equals(ParamUtil.getString(request, "confirmar_reintento_autorizacion", ""))) {
            throw new Exception("Debe verificar el envio anterior antes de reintentar la notificacion.");
        }
        NotificarAutorizacionCompraHelper notificacion = obtenerNotificacionHelper();
        ThemeDisplay contexto = (ThemeDisplay) request.getAttribute(WebKeys.THEME_DISPLAY);
        if (reintento) {
            notificacion.reintentarNotificacion(id, user.getScreenName(), contexto);
        } else {
            notificacion.enviarAAutorizar(id, user.getScreenName(), contexto);
        }
        return notificacion;
    }

    private void confirmarAviso(ActionRequest request, ActionResponse response, int id,
            int estadoNuevo, String operacion, boolean reintento, boolean incompatible) throws Exception {
        boolean confirmado = false;
        String mensaje = "";
        String tokenNuevo = null;
        try {
            if (!LiferayWindowState.EXCLUSIVE.equals(request.getWindowState()) || id <= 0 || incompatible) {
                throw new IllegalArgumentException("La solicitud del aviso no es valida.");
            }
            if (REINTENTAR_AVISO.equals(operacion)) {
                String estadoSolicitado = ParamUtil.getString(request, "estado_nuevo", "");
                if (!reintento || (estadoSolicitado.length() > 0 && !"0".equals(estadoSolicitado))) {
                    throw new IllegalArgumentException("El reintento del aviso no admite cambio de estado.");
                }
            } else if (!ENVIAR_A_AUTORIZAR.equals(operacion) || reintento
                    || estadoNuevo != ConfiguracionComprasHelper.getEstadoParaAutorizar()
                    || ParamUtil.getString(request, "confirmar_reintento_autorizacion", "").length() > 0) {
                throw new IllegalArgumentException("La solicitud de envio a autorizar no es valida.");
            }
            NotificarAutorizacionCompraHelper notificacion =
                    procesarAviso(request, PortalUtil.getUser(request), id, reintento, true);
            String advertencia = notificacion.getAdvertenciaNotificacion();
            if (advertencia != null && advertencia.length() > 0) {
                mensaje = reintento ? advertencia : "El requerimiento paso a PARA AUTORIZAR. " + advertencia;
            } else if (reintento && !notificacion.isCorreoConfirmado()) {
                mensaje = "No se pudo confirmar el aviso. Consulte el estado y el registro del correo.";
            } else {
                confirmado = true;
                if (!reintento) SessionMessages.add(request, "estado-requerimiento-compra-actualizado");
                if (notificacion.isCorreoConfirmado()) {
                    SessionMessages.add(request, "correo-autorizacion-compra-confirmado");
                    mensaje = "El servidor SMTP acepto el aviso de autorizacion.";
                } else {
                    mensaje = "El requerimiento paso a PARA AUTORIZAR.";
                }
            }
        } catch (NotificarAutorizacionCompraHelper.PreparacionAutorizacionException e) {
            mensaje = mensajeError(e);
            tokenNuevo = RequerimientoCompraGuardadoToken.emitir(request);
        } catch (Exception e) {
            _log.error("No se pudo confirmar la operacion del aviso de autorizacion. id=" + id, e);
            mensaje = mensajeError(e);
        }
        escribirRecibo(request, response, id, operacion, confirmado, mensaje, tokenNuevo);
    }

    private void autorizarRequerimiento(User user, int id) throws Exception {
        validarRolAutorizar(user);
        requerimientoHelper.cambiarEstado(id, ConfiguracionComprasHelper.getEstadoAutorizado(), user.getScreenName());
    }

    /** La respuesta del POST exclusivo pertenece a esta solicitud, aun con vistas auxiliares abiertas. */
    private void confirmarAutorizacion(ActionRequest request, ActionResponse response, int id,
            int estadoNuevo, boolean reintento) throws Exception {
        String mensaje = "";
        boolean confirmado = false;
        try {
            if (!LiferayWindowState.EXCLUSIVE.equals(request.getWindowState()) || reintento
                    || id <= 0 || estadoNuevo != ConfiguracionComprasHelper.getEstadoAutorizado()) {
                throw new IllegalArgumentException("La solicitud de autorizacion no es valida.");
            }
            autorizarRequerimiento(PortalUtil.getUser(request), id);
            confirmado = true;
        } catch (Exception e) {
            _log.error("Error al autorizar el requerimiento de compra. id=" + id, e);
            mensaje = mensajeError(e);
        }
        escribirRecibo(request, response, id, "autorizar", confirmado, mensaje, null);
    }

    private void escribirRecibo(ActionRequest request, ActionResponse response, int id, String operacion,
            boolean confirmado, String mensaje, String tokenNuevo) throws Exception {
        setForward(request, ActionConstants.COMMON_NULL);
        HttpServletResponse http = PortalUtil.getHttpServletResponse(response);
        http.setContentType("text/html; charset=UTF-8");
        http.setHeader("Cache-Control", "no-store");
        String namespace = HtmlUtil.escape(response.getNamespace());
        String recibo = "<span id=\"" + namespace + "respuestaOperacionCompra\""
                + " data-compras-operacion=\"" + HtmlUtil.escape(operacion) + "\" data-compras-id=\"" + id + "\""
                + " data-compras-guardado=\"" + confirmado + "\" data-compras-error=\"" + !confirmado + "\""
                + " data-compras-reintento-seguro=\"" + (tokenNuevo != null) + "\""
                + " data-compras-mensaje=\"" + HtmlUtil.escape(confirmado ? mensaje : "") + "\""
                + " data-compras-error-mensaje=\"" + HtmlUtil.escape(confirmado ? "" : mensaje) + "\"></span>";
        if (tokenNuevo != null) {
            recibo += "<input type=\"hidden\" name=\"" + namespace + RequerimientoCompraGuardadoToken.PARAMETRO
                    + "\" value=\"" + HtmlUtil.escape(tokenNuevo) + "\" />";
        }
        ServletResponseUtil.write(http, recibo.getBytes("UTF-8"));
    }

    private boolean registrarResultadoAutorizacion(ActionRequest request,
            NotificarAutorizacionCompraHelper notificacion) {
        String advertencia = notificacion.getAdvertenciaNotificacion();
        if (advertencia != null && advertencia.length() > 0) {
            request.setAttribute(WebKeysCompras.ERROR_PARA_ALERT, advertencia);
            return false;
        }
        if (notificacion.isCorreoConfirmado()) {
            SessionMessages.add(request, "correo-autorizacion-compra-confirmado");
        }
        return true;
    }

    private void registrarResultado(
            ActionRequest actionRequest,
            NotificacionCotizacionResultado resultado,
            boolean cambiaAAcotizar,
            int estadoPersistido) {

        if (resultado == null) {
            SessionMessages.add(
                    actionRequest,
                    "cotizacion-prestadores-sin-resultado"
            );

            return;
        }

        /*
         * El objeto completo queda disponible durante el render
         * para mostrar el resumen y el detalle por prestador.
         */
        SessionMessages.add(
                actionRequest,
                WebKeysCompras
                        .RESULTADO_NOTIFICACION_COTIZACION,
                resultado
        );

        boolean hayEnviados =
                resultado.getEnviados() > 0;

        boolean hayEmailsInvalidos =
                resultado.getEmailsInvalidos() > 0;

        boolean hayErroresTecnicos =
                resultado.getErrores() > 0
                        || resultado
                        .getPendientesSinClasificar() > 0;

        boolean hayOmitidos =
                resultado.getOmitidos() > 0;

        if (!hayEnviados) {

            /*
             * Estos dos diagnósticos describen situaciones
             * anteriores al procesamiento individual.
             */
            if (sinCompatiblesSector(
                    resultado
            )) {
                SessionMessages.add(
                        actionRequest,
                        "cotizacion-prestadores-sin-compatibles-sector"
                );

                return;
            }

            if (todosBloqueadosPorEstadoPrevio(
                    resultado
            )) {
                SessionMessages.add(
                        actionRequest,
                        "cotizacion-prestadores-todos-omitidos-previos"
                );

                return;
            }

            /*
             * No usar else-if entre email inválido y error técnico.
             *
             * Una misma ejecución puede contener ambas causas
             * y ambas deben quedar evidenciadas.
             */
            if (hayEmailsInvalidos) {
                SessionMessages.add(
                        actionRequest,
                        "cotizacion-prestadores-emails-invalidos"
                );
            }

            if (hayErroresTecnicos) {
                SessionMessages.add(
                        actionRequest,
                        "cotizacion-prestadores-errores-envio"
                );
            }

            /*
             * Si no hubo error ni email inválido, la ausencia
             * de envíos no debe presentarse como una falla.
             *
             * Puede deberse a omisiones por concurrencia o
             * a que no existían candidatos procesables.
             */
            if (!hayEmailsInvalidos
                    && !hayErroresTecnicos) {

                if (hayOmitidos
                        || estadoPersistido
                        != ConfiguracionComprasHelper.getEstadoPendiente()) {

                    SessionMessages.add(
                            actionRequest,
                            "cotizacion-prestadores-sin-nuevos-envios"
                    );

                } else {
                    SessionMessages.add(
                            actionRequest,
                            "cotizacion-prestadores-no-enviados"
                    );
                }
            }

            return;
        }

        /*
         * Si hubo al menos un envío, los omitidos no convierten
         * por sí solos el resultado en error.
         *
         * Los omitidos se muestran como información en el JSP.
         */
        if (hayEmailsInvalidos
                || hayErroresTecnicos) {

            boolean cambioAAcotizarConfirmado =
                    cambiaAAcotizar
                            && estadoPersistido
                            == ConfiguracionComprasHelper.getEstadoACotizar();

            SessionMessages.add(
                    actionRequest,
                    cambioAAcotizarConfirmado
                            ? "requerimiento-compra-enviado-a-cotizar-con-errores"
                            : "cotizacion-prestadores-notificados-con-errores"
            );

            return;
        }

        boolean cambioAAcotizarConfirmado =
                cambiaAAcotizar
                        && estadoPersistido
                        == ConfiguracionComprasHelper.getEstadoACotizar();

        if (cambioAAcotizarConfirmado) {
            SessionMessages.add(
                    actionRequest,
                    "requerimiento-compra-enviado-a-cotizar"
            );

        } else {
            SessionMessages.add(
                    actionRequest,
                    "cotizacion-prestadores-notificados"
            );
        }
    }

    private boolean sinCompatiblesSector(
            NotificacionCotizacionResultado resultado) {

        if (resultado == null) {
            return false;
        }

        return resultado.getTotalCandidatos() <= 0
                && resultado.getPrestadoresHabilitados() > 0
                && resultado
                .getPrestadoresCompatiblesSector() <= 0;
    }

    private boolean todosBloqueadosPorEstadoPrevio(
            NotificacionCotizacionResultado resultado) {

        if (resultado == null) {
            return false;
        }

        return resultado.getTotalCandidatos() <= 0
                && resultado
                .getPrestadoresCompatiblesSector() > 0
                && resultado
                .getPrestadoresBloqueadosEstadoPrevio()
                >= resultado
                .getPrestadoresCompatiblesSector();
    }

    private int getEstadoPersistido(
            int idRequerimientoCompra)
            throws Exception {

        RequerimientoCompra requerimiento =
                BusquedaRequerimientoCompraServiceUtil
                        .getRequerimientoCompra(
                                idRequerimientoCompra
                        );

        if (requerimiento == null) {
            throw new Exception(
                    "No se encontró el requerimiento "
                            + "de compra informado."
            );
        }

        return requerimiento.getEstado();
    }

    private void validarRolCotizar(
            User user)
            throws Exception {

        if (user == null
                || !PermissionUtil.userContainsRole(
                user,
                ConfiguracionComprasHelper.getRolCotizarCompras()
        )) {
            throw new Exception(
                    "No posee permisos para cotizar "
                            + "requerimientos de compras."
            );
        }
    }

    private void validarRolAutorizar(
            User user)
            throws Exception {

        if (user == null
                || !PermissionUtil.userContainsRole(
                user,
                ConfiguracionComprasHelper.getRolAutorizarCompras()
        )) {
            throw new Exception(
                    "No posee permisos para autorizar "
                            + "requerimientos de compras."
            );
        }
    }

    private void validarRolAnular(
            User user)
            throws Exception {

        if (user == null
                || (!PermissionUtil.userContainsRole(
                        user,
                        ConfiguracionComprasHelper.getRolAbmCompras()
                ) && !PermissionUtil.userContainsRole(
                        user,
                        ConfiguracionComprasHelper.getRolAnularCompras()
                ))) {
            throw new Exception(
                    "No posee permisos para anular "
                            + "requerimientos de compras."
            );
        }
    }

    private String mensajeError(
            Exception e) {

        if (e == null
                || WebKeysCompras.isEmpty(
                e.getMessage()
        )) {
            return "No se pudo procesar "
                    + "el requerimiento de compra.";
        }

        return e.getMessage();
    }
}
