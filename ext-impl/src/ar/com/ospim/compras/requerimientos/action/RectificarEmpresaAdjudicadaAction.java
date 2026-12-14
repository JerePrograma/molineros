package ar.com.ospim.compras.requerimientos.action;

import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.helper.PresupuestoCompraHelper;
import ar.com.ospim.compras.requerimientos.helper.CambioEmpresaCompraHelper;
import ar.com.ospim.compras.requerimientos.helper.CambioEmpresaCompraHelper.Formulario;
import ar.com.ospim.compras.requerimientos.helper.CambioEmpresaCompraHelper.Propuesta;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.kernel.upload.UploadPortletRequest;
import com.liferay.portal.service.ServiceContextFactory;
import com.liferay.portal.util.PortalUtil;
import com.liferay.portlet.documentlibrary.model.DLFileEntry;
import com.liferay.portal.theme.ThemeDisplay;
import com.liferay.portal.util.WebKeys;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import javax.portlet.ActionRequest;
import javax.portlet.ActionResponse;
import javax.portlet.PortletConfig;
import javax.portlet.PortletSession;
import javax.portlet.RenderRequest;
import javax.portlet.RenderResponse;
import org.apache.struts.action.ActionForm;
import org.apache.struts.action.ActionForward;
import org.apache.struts.action.ActionMapping;

public class RectificarEmpresaAdjudicadaAction extends RequerimientoCompraOrdenAction {

    private static final Log LOG = LogFactoryUtil.getLog(RectificarEmpresaAdjudicadaAction.class);
    private static final String RUTA = "/compras/rectificar_empresa_adjudicada";
    private static final String SESION = "compras.rectificarEmpresa.vista";

    public ActionForward render(ActionMapping mapping, ActionForm form, PortletConfig config,
            RenderRequest request, RenderResponse response) throws Exception {
        int id = ParamUtil.getInteger(request, "id_requerimiento_compra");
        ThemeDisplay tema = (ThemeDisplay) request.getAttribute(WebKeys.THEME_DISPLAY);
        try {
            if (!puedeEditar(obtenerUsuario(request))) {
                throw new IllegalArgumentException("Se requiere el rol ABM de Compras.");
            }
            if ("1".equals(ParamUtil.getString(request, "rectificar_cotizaciones"))) {
                RectificacionCompraPopup.publicar(request, "COTIZACIONES");
                prepararCotizaciones(request, tema, id);
                return mapping.findForward("portlet.compras.requerimiento_compra_cambio_empresa");
            }
            RectificacionCompraPopup.publicar(request, "EMPRESA");
            Formulario datos = helperEmpresa().consultar(id, ParamUtil.getInteger(request, "id_solicitud"), tema);
            request.setAttribute("formularioEmpresa", datos);
            Propuesta vista = (Propuesta) request.getPortletSession().getAttribute(SESION);
            if (vista != null && vista.usuario == tema.getUserId() && vista.requerimiento == id
                    && vista.token.equals(ParamUtil.getString(request, "revision_empresa"))) {
                if (ParamUtil.getBoolean(request, "editar_empresa")) {
                    Map<String, String> campos = new LinkedHashMap<String, String>();
                    campos.put("motivo", vista.motivo);
                    campos.put("documento", String.valueOf(vista.documento));
                    for (Map.Entry<Integer, java.math.BigDecimal> fila : vista.unitarios.entrySet()) {
                        campos.put(String.valueOf(fila.getKey()), fila.getValue().toPlainString());
                    }
                    request.setAttribute("transcripcionEmpresa", campos);
                } else {
                    request.setAttribute("vistaEmpresa", vista);
                }
            }
            publicarToken(request);
        } catch (IllegalArgumentException e) {
            request.setAttribute("errorEmpresa", e.getMessage());
        } catch (Exception e) {
            LOG.error("No se pudo consultar la rectificación de empresa. Compra " + id, e);
            request.setAttribute("errorEmpresa", "No se pudo consultar el requerimiento y sus presupuestos.");
        }
        return mapping.findForward("portlet.compras.requerimiento_compra_cambio_empresa");
    }

    private void prepararCotizaciones(RenderRequest request, ThemeDisplay tema, int id) throws Exception {
        PresupuestoCompraHelper presupuestos = new PresupuestoCompraHelper();
        String revision = presupuestos.huellaCotizacionesEmpresa(id);
        List<RequerimientoCompraPresupuesto> ofertas = presupuestos.listarParaRectificarEmpresa(id, tema);
        int documento = ParamUtil.getInteger(request, "id_requerimiento_presupuesto");
        RequerimientoCompraPresupuesto seleccionado = null;
        for (RequerimientoCompraPresupuesto oferta : ofertas) {
            if (Integer.valueOf(documento).equals(oferta.getIdRequerimientoPresupuesto())) seleccionado = oferta;
        }
        request.setAttribute("ofertasEmpresa", ofertas);
        if (documento != 0 && seleccionado == null) {
            throw new IllegalArgumentException("La cotización seleccionada ya no está vigente.");
        }
        request.setAttribute("ofertaEmpresa", seleccionado);
        request.setAttribute("revisionCotizacionesEmpresa", revision);
        request.setAttribute("COMPRAS_SAVE_TOKEN", RequerimientoCompraGuardadoToken.emitirCotizacionEmpresa(request,
                id, documento, revision));
    }

    public void processAction(ActionMapping mapping, ActionForm form, PortletConfig config,
            ActionRequest request, ActionResponse response) throws Exception {
        int id = ParamUtil.getInteger(request, "id_requerimiento_compra");
        response.setRenderParameter("struts_action", RUTA);
        response.setRenderParameter("id_requerimiento_compra", String.valueOf(id));
        ThemeDisplay tema = (ThemeDisplay) request.getAttribute(WebKeys.THEME_DISPLAY);
        boolean cotizaciones = "1".equals(ParamUtil.getString(request, "rectificar_cotizaciones"));
        if (cotizaciones) response.setRenderParameter("rectificar_cotizaciones", "1");
        String resultadoPopup = "revision";
        try {
            if (!"POST".equals(request.getMethod()) || !puedeEditar(obtenerUsuario(request))) {
                throw new IllegalArgumentException("Se requiere el rol ABM de Compras.");
            }
            PortletSession sesion = request.getPortletSession();
            String cmd = ParamUtil.getString(request, "cmd");
            if (!cotizaciones) consumirToken(request);
            if (cotizaciones) {
                if (!"RECTIFICAR_COTIZACION".equals(cmd) || request.getContentType() == null
                        || !"multipart/form-data".equalsIgnoreCase(request.getContentType().split(";", 2)[0].trim())) {
                    throw new IllegalArgumentException("La rectificación de empresa requiere su presupuesto en PDF.");
                }
                UploadPortletRequest carga = PortalUtil.getUploadPortletRequest(request);
                int documento = ParamUtil.getInteger(carga, "id_requerimiento_presupuesto", -1);
                String revision = ParamUtil.getString(carga, "revision_empresas");
                if (id != ParamUtil.getInteger(carga, "id_requerimiento_compra", -1) || documento < 0) {
                    throw new IllegalArgumentException("Vuelva a abrir el formulario de la cotización.");
                }
                response.setRenderParameter("id_requerimiento_presupuesto", String.valueOf(documento));
                RequerimientoCompraGuardadoToken.consumirCotizacionEmpresa(request,
                        ParamUtil.getString(carga, RequerimientoCompraGuardadoToken.PARAMETRO), id, documento, revision);
                new PresupuestoCompraHelper().rectificarCotizacionEmpresa(id, documento,
                        UploadPresupuestosComprasAction.leerEntradasPresupuesto(carga, 1, true).get(0),
                        ServiceContextFactory.getInstance(DLFileEntry.class.getName(), request), tema, revision);
                response.setRenderParameter("id_requerimiento_presupuesto", "0");
                resultadoPopup = "confirmado";
            } else if ("revisar".equals(cmd)) {
                Map<String, String> campos = new LinkedHashMap<String, String>();
                campos.put("motivo", ParamUtil.getString(request, "motivo"));
                campos.put("documento", ParamUtil.getString(request, "documento"));
                request.setAttribute("transcripcionEmpresa", campos);
                Map<Integer, String> precios = leerPrecios(request, campos);
                Propuesta vista = helperEmpresa().revisar(id, ParamUtil.getInteger(request, "documento"),
                        campos.get("motivo"), precios, tema);
                vista.token = UUID.randomUUID().toString();
                sesion.setAttribute(SESION, vista);
                response.setRenderParameter("revision_empresa", vista.token);
            } else if ("confirmar".equals(cmd)) {
                Propuesta vista = (Propuesta) sesion.getAttribute(SESION);
                if (vista == null || vista.requerimiento != id || vista.usuario != tema.getUserId()
                        || !vista.token.equals(ParamUtil.getString(request, "revision_empresa"))) {
                    throw new IllegalArgumentException("La confirmación no corresponde a la revisión abierta. Revise otra vez.");
                }
                if (!"1".equals(request.getParameter("verificado"))) {
                    response.setRenderParameter("revision_empresa", vista.token);
                    throw new IllegalArgumentException("Confirme que verificó el desglose contra el PDF revisado.");
                }
                Map<String, String> resultado = helperEmpresa().confirmar(vista, tema);
                request.setAttribute("resultadoEmpresa", resultado);
                resultadoPopup = "confirmado";
                sesion.removeAttribute(SESION);
            } else {
                throw new IllegalArgumentException("La operación seleccionada no es válida.");
            }
        } catch (ValidacionCompraException e) {
            resultadoPopup = "error";
            request.setAttribute("errorEmpresa", e.getMessage());
        } catch (IllegalArgumentException e) {
            resultadoPopup = "error";
            request.setAttribute("errorEmpresa", e.getMessage());
        } catch (Exception e) {
            resultadoPopup = "incierto";
            LOG.error("No se pudo completar la rectificación de empresa. Compra " + id, e);
            request.setAttribute("errorEmpresa", "No se pudo confirmar el resultado. Consulte el historial del requerimiento.");
        }
        RectificacionCompraPopup.registrar(request, response, cotizaciones ? "COTIZACIONES" : "EMPRESA", resultadoPopup,
                (String)request.getAttribute("errorEmpresa"));
    }

    private Map<Integer, String> leerPrecios(ActionRequest request, Map<String, String> campos) {
        Map<Integer, String> precios = new LinkedHashMap<Integer, String>();
        String[] ids = request.getParameterValues("renglon");
        if (ids == null || ids.length == 0) {
            throw new IllegalArgumentException("Faltan los renglones del pedido.");
        }
        for (int i = 0; i < ids.length; i++) {
            if (!ids[i].matches("[1-9][0-9]{0,8}")) {
                throw new IllegalArgumentException("Se recibió un identificador de renglón inválido.");
            }
            Integer renglon = Integer.valueOf(ids[i]);
            String precio = ParamUtil.getString(request, "unitario_" + renglon);
            if (precios.put(renglon, precio) != null) {
                throw new IllegalArgumentException("Se recibió dos veces el mismo renglón.");
            }
            campos.put(ids[i], precio);
        }
        return precios;
    }

    protected CambioEmpresaCompraHelper helperEmpresa() {
        return new CambioEmpresaCompraHelper();
    }
}
