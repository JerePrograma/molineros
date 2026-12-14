package ar.com.ospim.compras.requerimientos.action;

import ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper;
import ar.com.ospim.compras.requerimientos.beans.PrestadorCotizacion;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraReclamoPrestacional;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.helper.EditarRequerimientoCompraHelper;
import ar.com.ospim.compras.requerimientos.helper.PresupuestoCompraHelper;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil;
import ar.com.ospim.compras.requerimientos.helper.NotificarAutorizacionCompraHelper;
import ar.com.ospim.compras.requerimientos.helper.ExportarRequerimientosCompraHelper;

import ar.com.ospim.afiliados.beans.Afiliado;
import ar.com.ospim.afiliados.services.BusquedaAfiliadoServiceUtil;
import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraReclamoPrestacionalHelper;
import ar.com.ospim.compras.requerimientos.service.BusquedaRequerimientoCompraServiceUtil;
import ar.com.ospim.global.WebKeysGlobal;
import ar.com.ospim.util.PermissionUtil;

import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.servlet.SessionErrors;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.model.User;
import com.liferay.portal.kernel.upload.UploadPortletRequest;
import ar.com.ospim.compras.requerimientos.documentos.DocumentoLibraryComprasHelper;
import com.liferay.portal.struts.PortletAction;
import com.liferay.portal.util.PortalUtil;
import com.liferay.portal.kernel.servlet.SessionMessages;
import com.liferay.portal.theme.ThemeDisplay;
import com.liferay.portal.util.WebKeys;

import org.apache.struts.action.ActionForm;
import org.apache.struts.action.ActionForward;
import org.apache.struts.action.ActionMapping;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraOrdenHelper;

import javax.portlet.ActionRequest;
import javax.portlet.ActionResponse;
import javax.portlet.PortletConfig;
import javax.portlet.RenderRequest;
import javax.portlet.RenderResponse;

public class VerRequerimientoCompraAction extends PortletAction {

    private static final String VISTA_ADJUNTOS = "/portlet/compras/requerimientos/requerimiento_compra_rectificar_adjuntos.jsp";
    private static final String VISTA_VINCULO_RP = "/portlet/compras/requerimientos/requerimiento_compra_vinculo_rp.jsp";

    private static final Log _log =
            LogFactoryUtil.getLog(
                    VerRequerimientoCompraAction.class
            );

    private final RequerimientoCompraReclamoPrestacionalHelper reclamoHelper =
            new RequerimientoCompraReclamoPrestacionalHelper();

    public void processAction(
            ActionMapping mapping,
            ActionForm form,
            PortletConfig portletConfig,
            ActionRequest actionRequest,
            ActionResponse actionResponse) throws Exception {

        int idRequerimientoCompra =
                ParamUtil.getInteger(
                        actionRequest,
                        "id_requerimiento_compra",
                        0
                );

        try {
            User user =
                    PortalUtil.getUser(
                            actionRequest
                    );

            validarPermisoView(
                    user
            );

            if (idRequerimientoCompra <= 0) {
                throw new Exception(
                        "Debe informar el requerimiento de compra."
                );
            }

            if ("RECTIFICAR_ADJUNTO".equals(ParamUtil.getString(actionRequest, "cmd"))) {
                procesarAdjunto(actionRequest, actionResponse, idRequerimientoCompra, user);
                return;
            }
            if ("revisar_vinculo_rp".equals(ParamUtil.getString(actionRequest, "cmd"))
                    || "corregir_vinculo_rp".equals(ParamUtil.getString(actionRequest, "cmd"))) {
                procesarCorreccionVinculo(actionRequest, actionResponse, idRequerimientoCompra, user);
            } else if ("reemplazar_orden_medica".equals(ParamUtil.getString(actionRequest, "cmd"))) {
                reemplazarOrdenMedica(actionRequest, actionResponse, idRequerimientoCompra);
            } else if ("habilitar_reintento_aviso".equals(ParamUtil.getString(actionRequest, "cmd"))) {
                revisarRechazoAviso(actionRequest, actionResponse, idRequerimientoCompra, user);
            }
            actionResponse.setRenderParameter(
                    "id_requerimiento_compra",
                    String.valueOf(
                            idRequerimientoCompra
                    )
            );

            actionResponse.setRenderParameter(
                    "struts_action",
                    "/compras/ver_requerimiento"
            );

            actionResponse.setRenderParameter(
                    "modo",
                    "ver"
            );

            setForward(
                    actionRequest,
                    WebKeysCompras.FORWARD_COMPRAS_VER_REQUERIMIENTO
            );

        } catch (Exception e) {
            _log.error(
                    "No se pudo preparar la vista del requerimiento.",
                    e
            );

            SessionErrors.add(
                    actionRequest,
                    e.getClass().getName()
            );

            String mensaje =
                    e.getMessage();

            if (WebKeysCompras.isEmpty(mensaje)) {
                mensaje =
                        "No se pudo visualizar el requerimiento de compra.";
            }

            actionRequest.setAttribute(
                    WebKeysCompras.ERROR_PARA_ALERT,
                    mensaje
            );

            setForward(
                    actionRequest,
                    WebKeysCompras.FORWARD_COMPRAS_RESULT_SEARCH
            );
        }
    }

    private void revisarRechazoAviso(ActionRequest request, ActionResponse response, int id, User usuario) {
        String mensaje;
        String motivo = ParamUtil.getString(request, "motivo_revision");
        try {
            RequerimientoCompraGuardadoToken.consumir(request,
                    ParamUtil.getString(request, RequerimientoCompraGuardadoToken.PARAMETRO));
            boolean habilitado = NotificarAutorizacionCompraHelper.habilitarReintentoRechazado(id,
                    ParamUtil.getString(request, "version_rechazo"), motivo, usuario);
            mensaje = habilitado ? "Se archiv\u00f3 el rechazo. Puede usar Reintentar aviso de autorizaci\u00f3n."
                    : "El aviso o el expediente cambi\u00f3. Consulte su estado vigente.";
        } catch (ValidacionCompraException e) {
            mensaje = e.getMessage();
        } catch (IllegalArgumentException e) {
            mensaje = e.getMessage();
        } catch (Exception e) {
            _log.error("No se pudo confirmar la revision del rechazo SMTP. Requerimiento " + id, e);
            mensaje = "No se pudo confirmar la revisi\u00f3n. Consulte el aviso antes de repetir.";
        }
        String recibo = java.util.UUID.randomUUID().toString();
        request.getPortletSession().setAttribute("compras.revisionAviso." + id,
                new String[] {recibo, mensaje, motivo.length() <= 500 ? motivo : motivo.substring(0, 500)});
        response.setRenderParameter("recibo_revision_aviso", recibo);
        response.setRenderParameter("consultar_aviso", "true");
    }

    protected DocumentoLibraryComprasHelper gestorAdjuntos(ActionRequest request) throws Exception {
        return DocumentoLibraryComprasHelper.crear(request);
    }

    private ThemeDisplay validarPermisoAdjuntos(User usuario, Object contexto) {
        ThemeDisplay tema = (ThemeDisplay)contexto;
        if (tema == null || !tema.isSignedIn() || usuario == null || usuario.getUserId() != tema.getUserId()
                || usuario.getCompanyId() != tema.getCompanyId() || !EditarRequerimientoCompraHelper.puedeRepararExpediente(usuario)) {
            throw new IllegalArgumentException("Se requiere el permiso ABM de Compras para rectificar adjuntos.");
        }
        return tema;
    }

    private void procesarAdjunto(ActionRequest request, ActionResponse response, int id, User usuario) throws Exception {
        String resultado = "error";
        String mensaje;
        try {
            ThemeDisplay tema = validarPermisoAdjuntos(usuario, request.getAttribute(WebKeys.THEME_DISPLAY));
            String tipo = request.getContentType();
            if (!"POST".equals(request.getMethod()) || tipo == null
                    || !"multipart/form-data".equalsIgnoreCase(tipo.split(";", 2)[0].trim())) {
                throw new IllegalArgumentException("Utilice el formulario de rectificación de adjuntos.");
            }
            UploadPortletRequest upload = PortalUtil.getUploadPortletRequest(request);
            if (ParamUtil.getInteger(upload, "id_requerimiento_compra") != id || !RectificacionCompraPopup.esPopup(request)) {
                throw new IllegalArgumentException("El formulario no corresponde al requerimiento abierto.");
            }
            String revision = ParamUtil.getString(upload, "revision_adjuntos");
            RequerimientoCompraGuardadoToken.consumirRectificacionAdjuntos(request,
                    ParamUtil.getString(upload, RequerimientoCompraGuardadoToken.PARAMETRO), id, revision);
            String operacion = ParamUtil.getString(upload, "operacion_adjunto");
            gestorAdjuntos(request).rectificarAdjunto(id, operacion, ParamUtil.getInteger(upload, "id_adjunto"),
                    revision, upload, tema);
            resultado = "confirmado";
            mensaje = "RETIRAR".equals(operacion) ? "Se retiró el adjunto seleccionado."
                    : ("REEMPLAZAR".equals(operacion) ? "Se reemplazó el adjunto seleccionado." : "Se agregó el adjunto.");
        } catch (ValidacionCompraException e) {
            mensaje = e.getMessage();
        } catch (IllegalArgumentException e) {
            mensaje = e.getMessage();
        } catch (com.liferay.portal.security.auth.PrincipalException e) {
            mensaje = "No posee permisos para administrar este documento en el sitio.";
        } catch (Exception e) {
            resultado = "incierto";
            mensaje = "No se pudo confirmar la rectificación. Consulte los adjuntos antes de repetir.";
            _log.error("No se pudo confirmar la rectificacion de adjuntos. compra=" + id, e);
        }
        response.setRenderParameter("id_requerimiento_compra", String.valueOf(id));
        response.setRenderParameter("struts_action", "/compras/ver_requerimiento");
        response.setRenderParameter("rectificar_adjuntos", "1");
        RectificacionCompraPopup.registrar(request, response, "ADJUNTOS", resultado, mensaje);
    }

    private void prepararAdjuntos(RenderRequest request, RequerimientoCompra requerimiento, User usuario) {
        try {
            ThemeDisplay tema = validarPermisoAdjuntos(usuario, request.getAttribute(WebKeys.THEME_DISPLAY));
            int id = requerimiento.getIdRequerimientoCompra();
            RectificacionCompraPopup.publicar(request, "ADJUNTOS");
            Map<?,?> recibo = (Map<?,?>)request.getAttribute("compras.rectificacion.recibo");
            if (recibo != null && !"confirmado".equals(recibo.get("estado"))) {
                request.setAttribute("errorRectificarAdjuntos", recibo.get("mensaje"));
            }
            List<RequerimientoCompraPresupuesto> adjuntos = DocumentoLibraryComprasHelper.listarAdjuntosRectificacion(id, tema);
            String revision = DocumentoLibraryComprasHelper.revisionAdjuntos(adjuntos);
            request.setAttribute(WebKeysCompras.REQUERIMIENTO_COMPRA_EN_VIEW, requerimiento);
            request.setAttribute("adjuntosRectificacion", adjuntos);
            request.setAttribute("revisionAdjuntos", revision);
            request.setAttribute("tokenAdjuntos", RequerimientoCompraGuardadoToken.emitirRectificacionAdjuntos(request, id, revision));
        } catch (IllegalArgumentException error) {
            request.setAttribute("errorRectificarAdjuntos", error.getMessage());
        } catch (Exception error) {
            _log.error("No se pudieron consultar los adjuntos. compra=" + requerimiento.getIdRequerimientoCompra(), error);
            request.setAttribute("errorRectificarAdjuntos", "No se pudieron consultar los adjuntos del requerimiento.");
        }
    }

    private void reemplazarOrdenMedica(ActionRequest request, ActionResponse response, int id) {
        String mensaje;
        boolean guardado = false;
        try {
            ThemeDisplay tema = (ThemeDisplay) request.getAttribute(WebKeys.THEME_DISPLAY);
            if (tema == null || !EditarRequerimientoCompraHelper.puedeRepararExpediente(tema.getUser())) {
                throw new IllegalArgumentException("Se requiere el permiso ABM de Compras.");
            }
            UploadPortletRequest upload = PortalUtil.getUploadPortletRequest(request);
            RequerimientoCompraGuardadoToken.consumir(request, upload.getParameter(RequerimientoCompraGuardadoToken.PARAMETRO));
            boolean cambio = DocumentoLibraryComprasHelper.crear(request).reemplazarOrdenMedica(id,
                    ParamUtil.getInteger(upload, "rp"), ParamUtil.getInteger(upload, "orden"),
                    ParamUtil.getLong(upload, "dl_orden"), upload, tema);
            guardado = true;
            mensaje = cambio ? "Se reemplazó la orden médica. Puede abrir la copia desde Adjuntos."
                    : "La copia seleccionada ya está guardada en esta orden médica.";
        } catch (ValidacionCompraException e) {
            mensaje = e.getMessage();
        } catch (IllegalArgumentException e) {
            mensaje = e.getMessage();
            _log.warn("Reemplazo de orden médica rechazado. compra=" + id, e);
        } catch (Exception e) {
            mensaje = "No se pudo confirmar el reemplazo. Revise el archivo vigente en Adjuntos antes de repetir.";
            _log.error("No se pudo confirmar el reemplazo de la orden médica. compra=" + id, e);
        }
        String clave = java.util.UUID.randomUUID().toString();
        request.getPortletSession().setAttribute("compras.reemplazoOrden." + id,
                new String[] {clave, guardado ? "ok" : "error", mensaje});
        response.setRenderParameter("resultado_orden", clave);
    }

    public ActionForward render(
            ActionMapping mapping,
            ActionForm form,
            PortletConfig portletConfig,
            RenderRequest renderRequest,
            RenderResponse renderResponse) throws Exception {

        try {
            User user =
                    PortalUtil.getUser(
                            renderRequest
                    );

            validarPermisoView(
                    user
            );

            int idRequerimientoCompra =
                    ParamUtil.getInteger(
                            renderRequest,
                            "id_requerimiento_compra",
                            0
                    );

            if (idRequerimientoCompra <= 0) {
                throw new Exception(
                        "Debe informar el requerimiento de compra."
                );
            }

            RequerimientoCompra requerimiento =
                    BusquedaRequerimientoCompraServiceUtil
                            .getRequerimientoCompra(
                            idRequerimientoCompra
                    );

            if (requerimiento == null) {
                throw new Exception(
                        "No se encontró el requerimiento de compra informado."
                );
            }

            if ("1".equals(ParamUtil.getString(renderRequest, "rectificar_adjuntos"))) {
                prepararAdjuntos(renderRequest, requerimiento, user);
                return new ActionForward(VISTA_ADJUNTOS);
            }
            if (RectificacionCompraPopup.esPopup(renderRequest)) {
                RectificacionCompraPopup.publicar(renderRequest, "RP");
                cargarRelacionReclamoPrestacional(renderRequest, requerimiento);
                renderRequest.setAttribute(WebKeysCompras.REQUERIMIENTO_COMPRA_EN_VIEW, requerimiento);
                prepararCorreccionVinculo(renderRequest, idRequerimientoCompra);
                return new ActionForward(VISTA_VINCULO_RP);
            }

            if (requerimiento.isActivo() && (WebKeysCompras.esParaAutorizar(requerimiento.getEstado())
                    || WebKeysCompras.esAutorizado(requerimiento.getEstado()))) {
                boolean autorizador = PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolAutorizarCompras());
                if (autorizador || puedeConsultarHistorialAbm(user)) {
                    try {
                        Map<String, String> preparacion = cargarPreparacionOrdenExterna(idRequerimientoCompra);
                        if (preparacion != null) {
                            renderRequest.setAttribute("compras.preparacionOC", preparacion);
                            if (autorizador && "PENDIENTE".equals(preparacion.get("estado_preparacion"))) {
                                long revision = Long.parseLong(preparacion.get("id_preparacion"));
                                RequerimientoCompraGuardadoToken.publicarRevisionOC(renderRequest, idRequerimientoCompra, revision);
                            }
                        }
                    } catch (Exception e) {
                        _log.error("No se pudo consultar la preparación de OC externa. Requerimiento=" + idRequerimientoCompra, e);
                        renderRequest.setAttribute("compras.errorPreparacionOC", Boolean.TRUE);
                    }
                }
            }

            String claveResultado = ParamUtil.getString(renderRequest, "resultado_orden");
            if (claveResultado.length() > 0) {
                String nombreResultado = "compras.reemplazoOrden." + idRequerimientoCompra;
                Object resultado = renderRequest.getPortletSession().getAttribute(nombreResultado);
                if (resultado instanceof String[] && claveResultado.equals(((String[]) resultado)[0])) {
                    renderRequest.setAttribute("compras.reemplazoOrden.resultado", resultado);
                    renderRequest.getPortletSession().removeAttribute(nombreResultado);
                }
            }

            if (ParamUtil.getBoolean(renderRequest, "ver_reaperturas_cotizacion", false) && puedeConsultarHistorialAbm(user)) {
                try {
                    renderRequest.setAttribute("compras.reaperturasCotizacion",
                            BusquedaRequerimientoCompraServiceUtil.listarReaperturasCotizacion(idRequerimientoCompra));
                } catch (Exception e) {
                    _log.error("No se pudo consultar el historial de reapertura. id=" + idRequerimientoCompra, e);
                    renderRequest.setAttribute("compras.reaperturasCotizacionError", Boolean.TRUE);
                }
                try {
                    renderRequest.setAttribute("compras.cambiosRenglon",
                            BusquedaRequerimientoCompraServiceUtil.listarCambiosRenglon(idRequerimientoCompra));
                } catch (Exception e) {
                    _log.error("No se pudo consultar el historial de renglones. id=" + idRequerimientoCompra, e);
                    renderRequest.setAttribute("compras.cambiosRenglonError", Boolean.TRUE);
                }
            }

            boolean puedeRevisarExpediente = EditarRequerimientoCompraHelper.puedeRevisarExpediente(user);
            boolean reparacionRp = EditarRequerimientoCompraHelper.puedeRepararExpediente(user) && requerimiento.isActivo()
                    && requerimiento.getEstado() == ConfiguracionComprasHelper.getEstadoReclamoRP()
                    && !requerimiento.esSectorSinCotizacionPrestador();
            boolean puedePrepararNotificacionAutorizacion = requerimiento.isActivo()
                    && PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolCotizarCompras())
                    && (WebKeysCompras.puedeEnviarAAutorizar(requerimiento.getEstado())
                            || WebKeysCompras.esParaAutorizar(requerimiento.getEstado())
                            || (requerimiento.esSectorSinCotizacionPrestador()
                                    && requerimiento.puedeAdministrarPresupuestos()));
            if (puedeRevisarExpediente && requerimiento.isActivo()
                    && !requerimiento.esSectorSinCotizacionPrestador()
                    && (WebKeysCompras.esReclamoRP(requerimiento.getEstado())
                            || WebKeysCompras.esParaAutorizar(requerimiento.getEstado())
                            || WebKeysCompras.esAutorizado(requerimiento.getEstado())
                            || WebKeysCompras.esOrdenCompra(requerimiento.getEstado()))) {
                renderRequest.setAttribute("compras.avisoAutorizacion.id", Integer.valueOf(idRequerimientoCompra));
                if (ParamUtil.getBoolean(renderRequest, "consultar_aviso", false)) {
                    String recibo = ParamUtil.getString(renderRequest, "recibo_revision_aviso");
                    if (recibo.length() > 0) {
                        String clave = "compras.revisionAviso." + idRequerimientoCompra;
                        Object valor = renderRequest.getPortletSession().getAttribute(clave);
                        if (valor instanceof String[] && recibo.equals(((String[]) valor)[0])) {
                            String[] resultadoRevision = (String[]) valor;
                            renderRequest.setAttribute("compras.avisoAutorizacion.mensaje", resultadoRevision[1]);
                            renderRequest.setAttribute("compras.avisoAutorizacion.motivo", resultadoRevision[2]);
                            renderRequest.getPortletSession().removeAttribute(clave);
                        }
                    }
                    try {
                        renderRequest.setAttribute("compras.avisoAutorizacion.consultado", Boolean.TRUE);
                        java.util.Map<String, String> aviso =
                                BusquedaRequerimientoCompraServiceUtil.consultarAvisoAutorizacion(idRequerimientoCompra);
                        if (aviso != null) {
                            renderRequest.setAttribute("compras.avisoAutorizacion.registro", aviso);
                            if (aviso.get("versionRechazo") != null && WebKeysCompras.esParaAutorizar(requerimiento.getEstado())
                                    && EditarRequerimientoCompraHelper.puedeRepararExpediente(user)) {
                                renderRequest.setAttribute("compras.avisoAutorizacion.token", RequerimientoCompraGuardadoToken.emitir(renderRequest));
                            }
                        }
                    } catch (Exception e) {
                        _log.error("Error al consultar el aviso de autorizacion. Requerimiento " + idRequerimientoCompra, e);
                        renderRequest.setAttribute("compras.avisoAutorizacion.error", Boolean.TRUE);
                    }
                }
            }
            boolean revisarOriginales = ParamUtil.getBoolean(renderRequest, "revisar_originales", false);
            if (reparacionRp) {
                renderRequest.setAttribute("compras.recuperacionPresupuesto.disponible", Boolean.TRUE);
            }
            if (puedeRevisarExpediente && NotificarAutorizacionCompraHelper.admiteRevisionOriginales(requerimiento)) {
                renderRequest.setAttribute("compras.revisionOriginales.id", Integer.valueOf(idRequerimientoCompra));
                if (revisarOriginales) {
                    ThemeDisplay contexto = (ThemeDisplay) renderRequest.getAttribute(WebKeys.THEME_DISPLAY);
                    renderRequest.setAttribute("compras.revisionOriginales.resultado",
                            new NotificarAutorizacionCompraHelper().revisarOriginales(requerimiento, contexto));
                }
            }
            if ((requerimiento.puedeEditarObservacionInterna()
                    && PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolAutorizarCompras()))
                    || puedePrepararNotificacionAutorizacion || reparacionRp) {
                RequerimientoCompraGuardadoToken.publicar(renderRequest);
            }

            cargarCatalogos(
                    renderRequest
            );

            cargarAfiliadoRequerimiento(
                    renderRequest,
                    requerimiento
            );

            ActualizarContactoAfiliadoCompraToken.publicar(
                    renderRequest,
                    requerimiento
            );

            cargarEstadoPrestadoresPendientesNotificacion(
                    renderRequest,
                    requerimiento
            );

            cargarRelacionReclamoPrestacional(
                    renderRequest,
                    requerimiento
            );

            if (reparacionRp) {
                RequerimientoCompraReclamoPrestacional vinculo = (RequerimientoCompraReclamoPrestacional)
                        renderRequest.getAttribute(WebKeysCompras.RELACION_RECLAMO_PRESTACIONAL_COMPRA);
                if (vinculo != null && vinculo.isVinculado()) {
                    int rp = vinculo.getIdReclamoPrestacionalInt();
                    try {
                        int situacion = EditarRequerimientoCompraServiceUtil.presupuestoReparableAdjudicadoRp(idRequerimientoCompra, rp);
                        if (situacion != -1 && situacion != -2) {
                            renderRequest.setAttribute("compras.reemplazoOrden.rp", Integer.valueOf(rp));
                            renderRequest.setAttribute("compras.reemplazoOrden.token", RequerimientoCompraGuardadoToken.emitir(renderRequest));
                        }
                    } catch (Exception estadoDesconocido) {
                        _log.warn("No se pudo verificar si se puede reemplazar una orden. compra=" + idRequerimientoCompra, estadoDesconocido);
                    }
                }
            }
            if (reparacionRp && revisarOriginales) {
                prepararRecuperacionPresupuesto(renderRequest, idRequerimientoCompra);
            }
            if (reparacionRp && EditarRequerimientoCompraHelper.tieneAdjudicadoFaltante(requerimiento)) {
                prepararReparacionAdjudicado(renderRequest, idRequerimientoCompra);
            }

            if (ParamUtil.getBoolean(renderRequest, "revisar_vinculo_rp")) {
                prepararCorreccionVinculo(renderRequest, idRequerimientoCompra);
            }
            RequerimientoCompraRenderActionUtil
                    .publicarContexto(
                            renderRequest,
                            requerimiento
                    );

            renderRequest.setAttribute(
                    WebKeysCompras.REQUERIMIENTO_COMPRA_EN_VIEW,
                    requerimiento
            );

            renderRequest.setAttribute(
                    WebKeysCompras.ITEMS_REQUERIMIENTO_COMPRA_EN_VIEW,
                    requerimiento.getDetalles()
            );

            renderRequest.setAttribute(
                    WebKeysCompras.SOLO_LECTURA_ATTR,
                    Boolean.TRUE
            );

        } catch (Exception e) {
            _log.error(
                    "No se pudo cargar la vista del requerimiento de compra.",
                    e
            );

            String mensaje =
                    e.getMessage();

            if (WebKeysCompras.isEmpty(mensaje)) {
                mensaje =
                        "No se pudo cargar la vista del requerimiento de compra.";
            }

            renderRequest.setAttribute(
                    WebKeysCompras.ERROR_PARA_ALERT,
                    mensaje
            );
        }

        if ("1".equals(ParamUtil.getString(renderRequest, "rectificar_adjuntos"))) {
            renderRequest.setAttribute("errorRectificarAdjuntos", "No se pudo consultar el requerimiento.");
            return new ActionForward(VISTA_ADJUNTOS);
        }
        if (RectificacionCompraPopup.esPopup(renderRequest)) {
            return new ActionForward(VISTA_VINCULO_RP);
        }
        return mapping.findForward(
                WebKeysCompras.FORWARD_COMPRAS_VER_REQUERIMIENTO
        );
    }

    protected Map<String, String> cargarPreparacionOrdenExterna(int id) throws Exception {
        return new RequerimientoCompraOrdenHelper().preparacionOrdenExterna(id);
    }

    private boolean puedeConsultarHistorialAbm(User user) throws Exception {
        return user != null && PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolAbmCompras());
    }

    private void validarPermisoView(
            User user) throws Exception {

        if (user == null) {
            throw new Exception(
                    "No se pudo determinar el usuario actual."
            );
        }

        if (!ExportarRequerimientosCompraHelper.puedeConsultar(user)) {
            throw new Exception(
                    "No posee permisos para consultar requerimientos de compras."
            );
        }
    }

    private void cargarEstadoPrestadoresPendientesNotificacion(
            RenderRequest renderRequest,
            RequerimientoCompra requerimiento) {

        boolean hayPendientes = false;

        if (requerimiento != null
                && requerimiento.getIdRequerimientoCompra() > 0
                && requerimiento.puedeReintentarNotificaciones()) {

            try {
                hayPendientes =
                        BusquedaRequerimientoCompraServiceUtil
                                .hayPrestadoresPendientesNotificacion(
                                        requerimiento
                                                .getIdRequerimientoCompra()
                                );

            } catch (Exception e) {
                _log.warn(
                        "No se pudo confirmar si quedan prestadores "
                                + "pendientes de notificación. "
                                + "El botón permanecerá oculto. "
                                + "idRequerimiento="
                                + requerimiento
                                .getIdRequerimientoCompra(),
                        e
                );
            }
        }

        renderRequest.setAttribute(
                WebKeysCompras
                        .HAY_PRESTADORES_PENDIENTES_NOTIFICACION,
                Boolean.valueOf(
                        hayPendientes
                )
        );
    }

    private void cargarRelacionReclamoPrestacional(
            RenderRequest renderRequest,
            RequerimientoCompra requerimiento) {

        boolean consultaOk = true;
        Object relacion = null;

        if (requerimiento != null
                && requerimiento.getIdRequerimientoCompra() > 0) {

            try {
                relacion =
                        reclamoHelper
                                .obtenerPorRequerimiento(
                                        requerimiento
                                                .getIdRequerimientoCompra()
                                );

            } catch (Exception e) {
                consultaOk = false;

                _log.warn(
                        "No se pudo consultar la relación con el "
                                + "Reclamo Prestacional. "
                                + "La acción permanecerá oculta. "
                                + "idRequerimiento="
                                + requerimiento
                                .getIdRequerimientoCompra(),
                        e
                );
            }
        }

        renderRequest.setAttribute(
                WebKeysCompras
                        .RELACION_RECLAMO_PRESTACIONAL_COMPRA,
                relacion
        );

        renderRequest.setAttribute(
                WebKeysCompras
                        .RELACION_RECLAMO_PRESTACIONAL_CONSULTA_OK,
                Boolean.valueOf(
                        consultaOk
                )
        );
    }

    private int nuevoRpCorreccion(javax.portlet.PortletRequest request) {
        String operacion = ParamUtil.getString(request, "operacion_vinculo");
        if ("DESVINCULAR".equals(operacion)) return 0;
        int nuevo = ParamUtil.getInteger(request, "rp_nuevo");
        if (!"ASOCIAR".equals(operacion) || nuevo<=0) throw new IllegalArgumentException("Seleccione la operacion e indique el RP de destino.");
        return nuevo;
    }

    private void procesarCorreccionVinculo(ActionRequest request, ActionResponse response, int id, User usuario) throws Exception {
        response.setRenderParameter("revisar_vinculo_rp", "true");
        response.setRenderParameter("vinculo_revisado", "false");
        response.setRenderParameter("operacion_vinculo", ParamUtil.getString(request, "operacion_vinculo"));
        response.setRenderParameter("rp_nuevo", ParamUtil.getString(request, "rp_nuevo"));
        String motivo = ParamUtil.getString(request, "motivo_vinculo");
        response.setRenderParameter("motivo_vinculo", motivo);
        String errorMotivo = null;
        String resultadoPopup = "revision";
        String mensajePopup = null;
        try {
            if (!"POST".equals(request.getMethod()) || !EditarRequerimientoCompraHelper.puedeRepararExpediente(usuario)) {
                throw new IllegalArgumentException("Se requiere ABM de Compras para corregir el vinculo de RP.");
            }
            int nuevo = nuevoRpCorreccion(request);
            if ("corregir_vinculo_rp".equals(ParamUtil.getString(request, "cmd"))) {
                if (!"SI".equals(ParamUtil.getString(request, "confirmar_vinculo"))) throw new IllegalArgumentException("Confirme la correccion revisada.");
                String revision = ParamUtil.getString(request, "revision_vinculo");
                RequerimientoCompraReclamoPrestacionalHelper.validarRevisionCorreccionVinculo(id, nuevo, revision);
                errorMotivo = RequerimientoCompraReclamoPrestacionalHelper.errorMotivoCorreccion(motivo);
                if (errorMotivo != null) {
                    response.setRenderParameter("motivo_vinculo_invalido", "true");
                    throw new IllegalArgumentException(errorMotivo);
                }
                RequerimientoCompraGuardadoToken.consumir(request, ParamUtil.getString(request, RequerimientoCompraGuardadoToken.PARAMETRO));
                reclamoHelper.corregirVinculo(id, nuevo, revision, motivo, (ThemeDisplay)request.getAttribute(WebKeys.THEME_DISPLAY));
                resultadoPopup = "confirmado";
                if (!RectificacionCompraPopup.esPopup(request)) {
                    response.setRenderParameter("revisar_vinculo_rp", "false");
                    SessionMessages.add(request, "requerimiento-compra-guardado");
                }
            } else {
                response.setRenderParameter("vinculo_revisado", "true");
            }
        } catch (IllegalArgumentException error) {
            resultadoPopup = "error";
            mensajePopup = error.getMessage();
        } catch (ValidacionCompraException error) {
            resultadoPopup = "error";
            mensajePopup = error.getMessage();
        } catch (Exception error) {
            resultadoPopup = "incierto";
            mensajePopup = "No se pudo confirmar la correcci\u00f3n. Consulte el estado antes de repetirla.";
            _log.error("No se pudo completar la correccion del vinculo de RP. Requerimiento=" + id, error);
        }
        if (!RectificacionCompraPopup.esPopup(request) && mensajePopup != null && errorMotivo == null) {
            String recibo = java.util.UUID.randomUUID().toString();
            SessionErrors.add(request, "compras.vinculo." + id + "." + recibo, mensajePopup);
            response.setRenderParameter("error_vinculo_rp", recibo);
        }
        RectificacionCompraPopup.registrar(request, response, "RP", resultadoPopup, mensajePopup);
    }

    private void prepararCorreccionVinculo(RenderRequest request, int id) throws Exception {
        if (!EditarRequerimientoCompraHelper.puedeRepararExpediente(PortalUtil.getUser(request))) {
            throw new IllegalArgumentException("Se requiere ABM de Compras para corregir el vinculo de RP.");
        }
        request.setAttribute("compras.revisarVinculoRp", Boolean.TRUE);
        String recibo = ParamUtil.getString(request, "error_vinculo_rp");
        if (!RectificacionCompraPopup.esPopup(request) && recibo.length()>0) {
            request.setAttribute("compras.errorVinculoRp", SessionErrors.get(request, "compras.vinculo." + id + "." + recibo));
        }
        String motivo = ParamUtil.getString(request, "motivo_vinculo");
        if (ParamUtil.getBoolean(request, "motivo_vinculo_invalido")) {
            request.setAttribute("compras.errorMotivoVinculo", RequerimientoCompraReclamoPrestacionalHelper.errorMotivoCorreccion(motivo));
        }
        if (ParamUtil.getBoolean(request, "vinculo_revisado")) {
            try {
                int nuevo = nuevoRpCorreccion(request);
                Map<String,String> vista = reclamoHelper.revisarCorreccionVinculo(id, nuevo, (ThemeDisplay)request.getAttribute(WebKeys.THEME_DISPLAY));
                if (vista.get("impedimento") == null) {
                    RequerimientoCompraReclamoPrestacionalHelper.validarRevisionCorreccionVinculo(id, nuevo, vista.get("revision"));
                    String errorMotivo = RequerimientoCompraReclamoPrestacionalHelper.errorMotivoCorreccion(motivo);
                    if (errorMotivo != null) {
                        request.setAttribute("compras.errorMotivoVinculo", errorMotivo);
                        return;
                    }
                    RequerimientoCompraGuardadoToken.publicar(request);
                }
                request.setAttribute("compras.correccionVinculoRp", vista);
            } catch (IllegalArgumentException error) {
                request.setAttribute("compras.errorVinculoRp", error.getMessage());
            }
        }
    }

    private void prepararRecuperacionPresupuesto(RenderRequest request, int id) {
        RequerimientoCompraReclamoPrestacional relacion = (RequerimientoCompraReclamoPrestacional)
                request.getAttribute(WebKeysCompras.RELACION_RECLAMO_PRESTACIONAL_COMPRA);
        if (relacion == null || !relacion.isVinculado()) {
            request.setAttribute("recuperacionPresupuestoMensaje", "Se necesita un RP vinculado y vigente para recuperar un presupuesto.");
            return;
        }
        int rp = relacion.getIdReclamoPrestacionalInt();
        ThemeDisplay contexto = (ThemeDisplay) request.getAttribute(WebKeys.THEME_DISPLAY);
        try {
            PresupuestoCompraHelper helper = new PresupuestoCompraHelper();
            request.setAttribute("recuperacionPresupuestoNotas", helper.fuentesPresupuestosRecuperados(id, contexto));
            List<PrestadorCotizacion> prestadores = helper.prestadoresParaRecuperar(id, rp, contexto);
            if (prestadores.isEmpty()) {
                request.setAttribute("recuperacionPresupuestoMensaje", "No hay proveedores habilitados para recuperar un presupuesto en este RP.");
                return;
            }
            String huella = BusquedaRequerimientoCompraServiceUtil.getHuellaPreparacionAutorizacion(id);
            if (WebKeysCompras.isEmpty(huella)) {
                throw new IllegalStateException("No se pudo identificar la versi\u00f3n del expediente.");
            }
            request.setAttribute("recuperacionPresupuestoHuella", huella);
            request.setAttribute("recuperacionPresupuestoPrestadores", prestadores);
            request.setAttribute("recuperacionPresupuestoRp", Integer.valueOf(rp));
        } catch (Exception e) {
            _log.error("No se pudo preparar la recuperaci\u00f3n del presupuesto. Requerimiento " + id, e);
            request.setAttribute("recuperacionPresupuestoMensaje", "No se pudo verificar el expediente para recuperar el presupuesto.");
        }
    }

    private void prepararReparacionAdjudicado(RenderRequest request, int id) {
        String pendiente = "Para recuperar el adjudicado se necesita un presupuesto vigente del proveedor del RP "
                + "y la coincidencia de prestacion, cantidad y unitario de todos los renglones. "
                + "Revise tambien el vinculo, la OC, la imputacion y los avisos.";
        try {
            RequerimientoCompraReclamoPrestacional relacion = (RequerimientoCompraReclamoPrestacional)
                    request.getAttribute(WebKeysCompras.RELACION_RECLAMO_PRESTACIONAL_COMPRA);
            if (relacion != null && relacion.isVinculado()) {
                int rp = relacion.getIdReclamoPrestacionalInt();
                int presupuesto = EditarRequerimientoCompraServiceUtil.presupuestoReparableAdjudicadoRp(id, rp);
                if (presupuesto == -1) {
                    pendiente = "El RP tiene un aviso de autorizacion vigente o historico. Concilie el envio antes de reparar.";
                } else if (presupuesto == -2) {
                    pendiente = "El requerimiento tiene una orden de compra vigente. Revise la adjudicacion con Compras.";
                } else if (presupuesto == -3) {
                    pendiente = "El RP tiene una imputacion de liquidacion o reintegro. Concilie el proveedor con Liquidaciones.";
                } else if (presupuesto > 0) {
                    ThemeDisplay contexto = (ThemeDisplay) request.getAttribute(WebKeys.THEME_DISPLAY);
                    if (EditarRequerimientoCompraHelper.tieneComparativaArchivada(id, rp, contexto.getScopeGroupId())) {
                        pendiente = "Ya hay una comparativa archivada. Conciliar su ganador antes de reparar.";
                    } else {
                        RequerimientoCompraPresupuesto doc = PresupuestoCompraHelper.obtenerPresupuestoVisible(id, presupuesto);
                        String huella = EditarRequerimientoCompraHelper.huellaRespaldoAdjudicado(doc, contexto,
                                BusquedaRequerimientoCompraServiceUtil.getHuellaPreparacionAutorizacion(id));
                        request.setAttribute("reparacionAdjudicadoHuella", huella);
                        request.setAttribute("reparacionAdjudicadoPresupuestos", java.util.Collections.singletonList(doc));
                        request.setAttribute("reparacionAdjudicadoRp", Integer.valueOf(rp));
                        return;
                    }
                }
            }
        } catch (Exception e) {
            _log.error("No se pudo verificar la reparacion del adjudicado. id=" + id, e);
            pendiente = "No se pudo verificar el respaldo del adjudicado. Consulte el detalle del expediente.";
        }
        request.setAttribute("reparacionAdjudicadoPendiente", pendiente);
    }

    private void cargarCatalogos(
            RenderRequest renderRequest) {

        try {
            renderRequest.setAttribute(
                    WebKeysCompras.ESTADOS_REQUERIMIENTO,
                    BusquedaRequerimientoCompraServiceUtil.listarEstados()
            );
        } catch (Exception e) {
            _log.error(
                    "No se pudieron cargar los estados de Compras.",
                    e
            );

            renderRequest.setAttribute(
                    WebKeysCompras.ESTADOS_REQUERIMIENTO,
                    new ArrayList()
            );
        }

        try {
            renderRequest.setAttribute(
                    WebKeysCompras.SECTORES_REQUERIMIENTO,
                    BusquedaRequerimientoCompraServiceUtil.listarSectores()
            );
        } catch (Exception e) {
            _log.error(
                    "No se pudieron cargar los sectores de Compras.",
                    e
            );

            renderRequest.setAttribute(
                    WebKeysCompras.SECTORES_REQUERIMIENTO,
                    new ArrayList()
            );
        }

        try {
            renderRequest.setAttribute(
                    WebKeysCompras
                            .TIPOS_PRESTACION_REQUERIMIENTO_COMPRA,
                    BusquedaRequerimientoCompraServiceUtil
                            .listarTiposPrestacion()
            );
        } catch (Exception e) {
            _log.error(
                    "No se pudieron cargar los tipos de prestación de Compras.",
                    e
            );

            renderRequest.setAttribute(
                    WebKeysCompras
                            .TIPOS_PRESTACION_REQUERIMIENTO_COMPRA,
                    new ArrayList()
            );
        }
    }

    private void cargarAfiliadoRequerimiento(
            RenderRequest renderRequest,
            RequerimientoCompra requerimiento) {

        renderRequest.removeAttribute(
                WebKeysCompras.AFILIADO_REQUERIMIENTO_COMPRA
        );

        if (requerimiento == null
                || !requerimiento.tieneAfiliadoInformado()) {

            return;
        }

        try {
            List<Afiliado> afiliados =
                    BusquedaAfiliadoServiceUtil
                            .getBusquedaAfiliadosComponente(
                                    requerimiento.getAfiliadoCuilTitular(),
                                    requerimiento.getAfiliadoIntString(),
                                    null,
                                    null,
                                    0,
                                    null,
                                    null,
                                    WebKeysGlobal.ID_DEFAULT_ENTIDAD,
                                    0,
                                    0,
                                    new BigDecimal(0)
                            );

            if (afiliados != null
                    && afiliados.size() == 1) {

                renderRequest.setAttribute(
                        WebKeysCompras.AFILIADO_REQUERIMIENTO_COMPRA,
                        afiliados.get(0)
                );
            }

        } catch (Exception e) {
            _log.warn(
                    "No se pudo completar el componente visual del afiliado.",
                    e
            );
        }
    }
}
