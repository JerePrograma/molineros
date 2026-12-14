package ar.com.ospim.compras.requerimientos.action;

import ar.com.ospim.compras.requerimientos.beans.CambioAdjudicadoCompra;
import ar.com.ospim.compras.requerimientos.helper.CambioAdjudicadoCompraHelper;
import ar.com.ospim.compras.requerimientos.helper.CambioAdjudicadoCompraHelper.PropuestaRenglon;
import ar.com.ospim.compras.requerimientos.helper.EditarRequerimientoCompraHelper.MensajeUsuarioException;
import ar.com.ospim.compras.requerimientos.service.BusquedaRequerimientoCompraServiceUtil;
import ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper;

import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.helper.RecuperacionDocumentoComparativaHelper;
import com.liferay.portal.kernel.upload.UploadPortletRequest;
import com.liferay.portal.service.ServiceContext;
import com.liferay.portal.service.ServiceContextFactory;
import com.liferay.portal.theme.ThemeDisplay;
import com.liferay.portal.util.WebKeys;
import com.liferay.portlet.documentlibrary.model.DLFileEntry;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraReclamoPrestacional;
import ar.com.ospim.compras.requerimientos.helper.PresupuestoCompraHelper;
import ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraComparativaHelper;
import ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraReclamoPrestacionalHelper;
import ar.com.ospim.util.PermissionUtil;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.portlet.LiferayWindowState;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.model.User;
import com.liferay.portal.struts.PortletAction;
import com.liferay.portal.util.PortalUtil;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.portlet.ActionRequest;
import javax.portlet.ActionResponse;
import javax.portlet.PortletConfig;
import javax.portlet.PortletRequest;
import javax.portlet.PortletSession;
import javax.portlet.PortletURL;
import javax.portlet.RenderRequest;
import javax.portlet.RenderResponse;
import org.apache.struts.action.ActionForm;
import org.apache.struts.action.ActionForward;
import org.apache.struts.action.ActionMapping;

public class RequerimientoCompraComparativaAction extends PortletAction {

    private static final Log _log = LogFactoryUtil.getLog(RequerimientoCompraComparativaAction.class);
    private static final String RESULTADOS = "COMPRAS_RESULTADOS_COMPARATIVA";
    private static final int MAX_RESULTADOS = 20;
    private static final Object BLOQUEO_RESULTADOS = new Object();
    private final RequerimientoCompraComparativaHelper helper =
            new RequerimientoCompraComparativaHelper();

    public static boolean puedeEditar(User user) throws Exception {
        return ConfiguracionComprasHelper.puedeGestionarCotizaciones(user);
    }

    public static void validarPermiso(User user, boolean editar) throws Exception {
        if (!puedeEditar(user) && (editar || user == null
                || (!PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolViewCompras())
                && !PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolAutorizarCompras())))) {
            throw new IllegalArgumentException("No posee permisos para la comparativa de Compras.");
        }
    }

    public void processAction(ActionMapping mapping, ActionForm form,
            PortletConfig config, ActionRequest request, ActionResponse response) throws Exception {
        String operacionRenglon=ParamUtil.getString(request,"cmd");
        if ("BUSCAR_PRODUCTO_RECTIFICACION".equals(operacionRenglon) || "REVISAR_RENGLON".equals(operacionRenglon)
                || "CONFIRMAR_RENGLON".equals(operacionRenglon)) {
            procesarRectificacionRenglon(request,response);
            return;
        }
        if ("CONFIRMAR_CAMBIO_ADJUDICADO".equals(ParamUtil.getString(request, "cmd"))) {
            confirmarCambioAdjudicado(request, response);
            return;
        }
        if ("RECTIFICAR_COTIZACION".equals(operacionRenglon)) {
            guardarRectificacionCotizacion(request, response);
            return;
        }
        if ("GUARDAR_OFERTA_RP".equals(ParamUtil.getString(request, "cmd"))) {
            guardarOfertaRp(request, response);
            return;
        }
        if ("ABRIR_COMPARATIVA".equals(ParamUtil.getString(request, "cmd"))) {
            abrirComparativa(request, response);
            return;
        }
        if ("REVISAR_FUENTES_COMPARATIVA".equals(ParamUtil.getString(request, "cmd"))) {
            validarPermiso(obtenerUsuario(request), true);
            response.setRenderParameter("struts_action", "/compras/comparativa");
            response.setRenderParameter("id_requerimiento_compra", ParamUtil.getString(request, "id_requerimiento_compra"));
            response.setRenderParameter("comparativa_fuentes_rp", ParamUtil.getString(request, "comparativa_fuentes_rp"));
            return;
        }
        if ("RECUPERAR_DOCUMENTO_COMPARATIVA".equals(ParamUtil.getString(request, "cmd"))) {
            recuperarDocumento(request, response);
            return;
        }
        if ("REPARAR_COMPARATIVA".equals(ParamUtil.getString(request, "cmd"))) {
            int id = ParamUtil.getInteger(request, "id_requerimiento_compra");
            try {
                User user = obtenerUsuario(request);
                validarPermiso(user, true);
                RequerimientoCompraGuardadoToken.consumir(request,
                        ParamUtil.getString(request, RequerimientoCompraGuardadoToken.PARAMETRO));
                String firma = ParamUtil.getString(request, "comparativa_firma_reparacion");
                if (id <= 0 || firma.trim().length() == 0
                        || !"SI".equals(ParamUtil.getString(request, "comparativa_confirmar_reparacion"))) {
                    throw new IllegalArgumentException("Debe confirmar las prestaciones que se quitaran de la comparativa.");
                }
                int retiradas = obtenerHelper().reparar(id, firma, user.getScreenName());
                if (retiradas <= 0) {
                    throw new IllegalArgumentException("No hay prestaciones pendientes de correccion. Actualice la comparativa.");
                }
                request.setAttribute("comparativaReparada", Integer.valueOf(retiradas));
            } catch (ValidacionCompraException e) {
                request.setAttribute("comparativaError", e.getMessage());
            } catch (IllegalArgumentException e) {
                request.setAttribute("comparativaError", e.getMessage());
            } catch (Exception e) {
                _log.error("No se pudo reparar la comparativa. Requerimiento=" + id, e);
                request.setAttribute("comparativaError",
                        "No se pudo confirmar la correccion. Actualice la comparativa antes de reintentar.");
            }
            response.setRenderParameter("struts_action", "/compras/comparativa");
            response.setRenderParameter("id_requerimiento_compra", String.valueOf(id));
            return;
        }
        validarPermiso(obtenerUsuario(request), false);
        response.setRenderParameter("struts_action", "/compras/comparativa");
        response.setRenderParameter("id_requerimiento_compra",
                ParamUtil.getString(request, "id_requerimiento_compra"));
        request.setAttribute("comparativaError",
                "La comparativa consolidada es de solo lectura. Cargue el presupuesto desde Prestador enviado.");
    }

    private PropuestaRenglon leerPropuestaRenglon(PortletRequest request, RequerimientoCompra req) throws Exception {
        PropuestaRenglon p=new PropuestaRenglon();
        p.requerimiento=req.getIdRequerimientoCompra();p.solicitud=ParamUtil.getLong(request,"solicitud_renglon");
        p.operacion=ParamUtil.getString(request,"operacion_renglon");
        p.descripcion=ParamUtil.getString(request,"descripcion_renglon_nueva");
        p.anterior="ALTA".equals(p.operacion) ? 0 : ParamUtil.getInteger(request,"id_detalle_renglon");
        p.prestacion="BAJA".equals(p.operacion) ? 0 : ParamUtil.getInteger(request,"id_producto_renglon");
        p.tipo=ParamUtil.getInteger(request,"id_tipo_renglon");
        p.cantidad="BAJA".equals(p.operacion) ? 0 : ParamUtil.getInteger(request,"cantidad_renglon");
        p.unitario="BAJA".equals(p.operacion) ? java.math.BigDecimal.ZERO
                : RequerimientoCompraComparativaHelper.importe(ParamUtil.getString(request,"unitario_renglon"),"Unitario propuesto");
        p.presupuesto=ParamUtil.getInteger(request,"id_presupuesto_renglon");p.motivo=ParamUtil.getString(request,"motivo_renglon");
        if (req.esSectorSinCotizacionPrestador() && p.solicitud==0) {
            org.json.JSONObject precios=new org.json.JSONObject();
            for (RequerimientoCompraDetalle d:req.getDetalles()) {
                if (d.getIdInt()==p.anterior) continue;
                java.math.BigDecimal unitario=RequerimientoCompraComparativaHelper.importe(
                        ParamUtil.getString(request,"unitario_renglon_empresa_"+d.getIdInt()),"Unitario de "+d.getDescripcionItemVisible());
                if (unitario==null) throw new IllegalArgumentException("Transcriba todos los precios contra el presupuesto de la empresa.");
                precios.put(String.valueOf(d.getIdInt()),unitario);
            }
            p.preciosEmpresa=precios.toString();
        }
        return p;
    }

    private void procesarRectificacionRenglon(ActionRequest request, ActionResponse response) throws Exception {
        User user=obtenerUsuario(request);
        String resultadoPopup = "revision";
        int id=ParamUtil.getInteger(request,"id_requerimiento_compra");
        response.setRenderParameter("struts_action","/compras/comparativa");
        response.setRenderParameter("rectificar_renglones","1");
        response.setRenderParameter("id_requerimiento_compra",String.valueOf(id));
        String[] campos={"operacion_renglon","id_detalle_renglon","id_producto_renglon","id_tipo_renglon","cantidad_renglon",
            "unitario_renglon","id_presupuesto_renglon","motivo_renglon","descripcion_renglon_nueva","solicitud_renglon","codigo_renglon_busqueda","descripcion_renglon_busqueda"};
        for (String campo:campos) response.setRenderParameter(campo,ParamUtil.getString(request,campo));
        try {
            ThemeDisplay tema=validarAccesoCambioAdjudicado(request,user);
            if (!"POST".equals(request.getMethod())) throw new IllegalArgumentException("Utilice el formulario de rectificacion.");
            RequerimientoCompra req=obtenerHelper().obtenerRequerimiento(id);
            if (req.esSectorSinCotizacionPrestador()) {
                for (RequerimientoCompraDetalle filaEmpresa : req.getDetalles()) {
                    String campoEmpresa = "unitario_renglon_empresa_" + filaEmpresa.getIdInt();
                    response.setRenderParameter(campoEmpresa, ParamUtil.getString(request, campoEmpresa));
                }
            }
            String cmd=ParamUtil.getString(request,"cmd");
            if ("SI".equals(ParamUtil.getString(request,"buscar_producto_rectificacion"))) cmd="BUSCAR_PRODUCTO_RECTIFICACION";
            CambioAdjudicadoCompraHelper cambio=new CambioAdjudicadoCompraHelper();
            if ("BUSCAR_PRODUCTO_RECTIFICACION".equals(cmd)) {
                String codigo=ParamUtil.getString(request,"codigo_renglon_busqueda").trim();
                String descripcion=ParamUtil.getString(request,"descripcion_renglon_busqueda").trim();
                if (codigo.length()>100 || descripcion.length()>100 || (codigo.length()==0 && descripcion.length()==0)) {
                    throw new IllegalArgumentException("Ingrese un codigo o una descripcion para buscar el producto.");
                }
                int tipo=ParamUtil.getInteger(request,"id_tipo_renglon");
                List<ar.com.ospim.autorizaciones.beans.Nomenclador> resultados=BusquedaRequerimientoCompraServiceUtil.buscarNomencladores(
                    req.getIdSector().intValue(),tipo>0 ? Integer.valueOf(tipo) : null,descripcion,codigo,Collections.<Integer>emptyList());
                request.setAttribute("renglonResultados",resultados.subList(0,Math.min(resultados.size(),50)));
                response.setRenderParameter("renglon_revisado","false");
                response.setRenderParameter("renglon_buscar","true");
            } else {
                response.setRenderParameter("renglon_buscar","false");
                PropuestaRenglon p=leerPropuestaRenglon(request,req);
                if ("CONFIRMAR_RENGLON".equals(cmd)) {
                    if (!"SI".equals(ParamUtil.getString(request,"confirmar_renglon"))) throw new IllegalArgumentException("Confirme los productos e importes revisados contra el PDF.");
                    RequerimientoCompraGuardadoToken.consumir(request,ParamUtil.getString(request,RequerimientoCompraGuardadoToken.PARAMETRO));
                    p=cambio.confirmarRenglon(p,ParamUtil.getString(request,"revision_renglon"),tema);
                    resultadoPopup = "confirmado";
                    response.setRenderParameter("recibo_renglon",String.valueOf(p.solicitud));
                    response.setRenderParameter("solicitud_renglon","0");
                    response.setRenderParameter("renglon_revisado","false");
                } else {
                    request.setAttribute("propuestaRenglon",cambio.revisarRenglon(p,tema));
                    response.setRenderParameter("renglon_revisado","true");
                }
            }
        } catch (IllegalArgumentException error) {
            resultadoPopup = "error";
            response.setRenderParameter("renglon_revisado", "false");
            request.setAttribute("comparativaError",error.getMessage());
        } catch (Exception error) {
            resultadoPopup = "incierto";
            response.setRenderParameter("renglon_revisado", "false");
            _log.error("No se pudo procesar la rectificacion de productos. Requerimiento="+id,error);
            request.setAttribute("comparativaError","No se pudo confirmar la propuesta. Consulte el historial antes de repetirla.");
        }
        enviarResultadoDocumento(request,response,id,user);
        RectificacionCompraPopup.registrar(request, response, "PRODUCTOS", resultadoPopup,
                (String)request.getAttribute("comparativaError"));
    }

    private void mostrarRectificacionRenglon(RenderRequest request, User user) throws Exception {
        ThemeDisplay tema=validarAccesoCambioAdjudicado(request,user);
        int id=ParamUtil.getInteger(request,"id_requerimiento_compra");
        RequerimientoCompra req=obtenerHelper().obtenerRequerimiento(id);
        request.setAttribute("comparativaRequerimiento",req);
        RectificacionCompraPopup.publicar(request, "PRODUCTOS");
        mostrarResultadoDocumento(request,user,id);
        CambioAdjudicadoCompraHelper cambio=new CambioAdjudicadoCompraHelper();
        List<Map<String,String>> historia=cambio.historialRenglones(id,tema);
        request.setAttribute("historialRectificacionRenglon",historia);
        long recibo=ParamUtil.getLong(request,"recibo_renglon");
        for(Map<String,String> h:historia) if (recibo>0 && String.valueOf(recibo).equals(h.get("id_solicitud"))) {
            request.setAttribute("renglonResultado",h);
        }
        List<RequerimientoCompraPresupuesto> fuentes=new java.util.ArrayList<RequerimientoCompraPresupuesto>();
        List<RequerimientoCompraPresupuesto> documentos=req.esSectorSinCotizacionPrestador()
                ? BusquedaRequerimientoCompraServiceUtil.listarCotizacionesEmpresa(id) : BusquedaRequerimientoCompraServiceUtil.listarPresupuestos(id);
        for(RequerimientoCompraPresupuesto doc:documentos) if(doc.isActivo() && Long.valueOf(tema.getScopeGroupId()).equals(doc.getDlGroupId())) fuentes.add(doc);
        request.setAttribute("presupuestosRectificacionRenglon",fuentes);
        request.setAttribute("tiposRectificacionRenglon",BusquedaRequerimientoCompraServiceUtil.listarTiposPrestacion());
        if (ParamUtil.getBoolean(request,"renglon_buscar")) {
            int tipoBusqueda=ParamUtil.getInteger(request,"id_tipo_renglon");
            List<ar.com.ospim.autorizaciones.beans.Nomenclador> productos=BusquedaRequerimientoCompraServiceUtil.buscarNomencladores(
                req.getIdSector().intValue(),tipoBusqueda>0 ? Integer.valueOf(tipoBusqueda) : null,
                ParamUtil.getString(request,"descripcion_renglon_busqueda").trim(),
                ParamUtil.getString(request,"codigo_renglon_busqueda").trim(),Collections.<Integer>emptyList());
            request.setAttribute("renglonResultados",productos.subList(0,Math.min(productos.size(),50)));
        }
        PropuestaRenglon p=(PropuestaRenglon)request.getAttribute("propuestaRenglon");
        if (p==null && request.getAttribute("comparativaError")==null
                && (ParamUtil.getBoolean(request,"renglon_revisado") || ParamUtil.getLong(request,"solicitud_renglon")>0)) {
            p=cambio.revisarRenglon(leerPropuestaRenglon(request,req),tema);
            request.setAttribute("propuestaRenglon",p);
        }
        if (p!=null && request.getAttribute("comparativaError")==null) request.setAttribute("tokenRectificacionRenglon",RequerimientoCompraGuardadoToken.emitir(request));
    }

    private ThemeDisplay validarAccesoCambioAdjudicado(PortletRequest request, User user) throws Exception {
        ThemeDisplay tema = (ThemeDisplay)request.getAttribute(WebKeys.THEME_DISPLAY);
        if (user == null || tema == null || !tema.isSignedIn() || tema.getUserId() != user.getUserId()
                || tema.getCompanyId() != user.getCompanyId() || tema.getScopeGroupId() <= 0
                || !PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolAbmCompras())) {
            throw new IllegalArgumentException("Se requiere el permiso ABM de Compras para rectificar el requerimiento.");
        }
        return tema;
    }

    private void mostrarCambioAdjudicado(RenderRequest request, User user) throws Exception {
        ThemeDisplay tema = validarAccesoCambioAdjudicado(request, user);
        int id = ParamUtil.getInteger(request, "id_requerimiento_compra");
        int nuevo = ParamUtil.getInteger(request, "prestador_propuesto");
        RequerimientoCompra req = obtenerHelper().obtenerRequerimiento(id);
        if (req.esSectorSinCotizacionPrestador()) {
            throw new IllegalArgumentException("Consulte las cotizaciones de empresa desde la ficha.");
        }
        request.setAttribute("comparativaRequerimiento", req);
        RectificacionCompraPopup.publicar(request, "ADJUDICACION");
        CambioAdjudicadoCompraHelper cambio = new CambioAdjudicadoCompraHelper();
        mostrarResultadoDocumento(request, user, id);
        List<CambioAdjudicadoCompra> historial = cambio.listar(id);
        request.setAttribute("cambiosAdjudicado", historial);
        if (!historial.isEmpty()) {
            try {
                request.setAttribute("cambioPuedeReimprimir", Boolean.valueOf(RequerimientoCompraOrdenAction.puedeReimprimir(user)));
            } catch (Exception e) {
                _log.warn("No se pudo comprobar el permiso para consultar la OC original. Requerimiento=" + id, e);
            }
        }
        Map<Integer,String> candidatos = new LinkedHashMap<Integer,String>();
        for (RequerimientoCompraPresupuesto doc : BusquedaRequerimientoCompraServiceUtil.listarPresupuestos(id)) {
            Integer prestador = doc.getIdPrestador();
            if (!doc.isActivo() || !doc.isPresupuestoPrestador() || !Integer.valueOf(id).equals(doc.getIdRequerimiento())
                    || !Long.valueOf(tema.getScopeGroupId()).equals(doc.getDlGroupId())
                    || prestador == null || prestador.intValue() <= 0) continue;
            candidatos.put(prestador, doc.getDescripcionPrestador());
        }
        request.setAttribute("candidatosAdjudicado", candidatos);
        if (nuevo > 0) {
            CambioAdjudicadoCompra vista = cambio.previsualizar(id, nuevo, tema);
            request.setAttribute("cambioAdjudicado", vista);
            request.setAttribute("tokenCambioAdjudicado", RequerimientoCompraGuardadoToken.emitirCambioAdjudicado(
                    request, id, nuevo, vista.getRevision()));
        }
    }

    private void confirmarCambioAdjudicado(ActionRequest request, ActionResponse response) throws Exception {
        int id = ParamUtil.getInteger(request, "id_requerimiento_compra");
        int nuevo = ParamUtil.getInteger(request, "prestador_propuesto");
        String revision = ParamUtil.getString(request, "revision_adjudicado");
        String motivo = ParamUtil.getString(request, "motivo_adjudicado").trim();
        response.setRenderParameter("struts_action", "/compras/comparativa");
        response.setRenderParameter("cambio_adjudicado", "1");
        response.setRenderParameter("id_requerimiento_compra", String.valueOf(id));
        User user = obtenerUsuario(request);
        String resultadoPopup = "error";
        try {
            ThemeDisplay tema = validarAccesoCambioAdjudicado(request, user);
            if (!"POST".equals(request.getMethod()) || !"SI".equals(ParamUtil.getString(request, "confirmar_adjudicado"))) {
                throw new IllegalArgumentException("Revise y confirme expresamente los efectos del cambio.");
            }
            if (motivo.length() == 0 || motivo.length() > 500) {
                throw new IllegalArgumentException("Ingrese un motivo de hasta 500 caracteres.");
            }
            RequerimientoCompraGuardadoToken.consumirCambioAdjudicado(request, id, nuevo, revision);
            CambioAdjudicadoCompra resultado = new CambioAdjudicadoCompraHelper().confirmar(
                    id, nuevo, tema, revision, motivo, user.getScreenName());
            response.setRenderParameter("recibo_cambio_adjudicado", String.valueOf(resultado.getIdSolicitud()));
            RectificacionCompraPopup.registrar(request, response, "ADJUDICACION", "confirmado", null);
            return;
        } catch (ValidacionCompraException e) {
            request.setAttribute("comparativaError", e.getMessage());
        } catch (MensajeUsuarioException e) {
            request.setAttribute("comparativaError", e.getMessage());
        } catch (IllegalArgumentException e) {
            request.setAttribute("comparativaError", e.getMessage());
        } catch (Exception e) {
            resultadoPopup = "incierto";
            _log.error("No se pudo confirmar el cambio de adjudicatario. Requerimiento=" + id, e);
            request.setAttribute("comparativaError", "Consulte el historial para verificar si se registr\u00f3 el cambio antes de repetirlo.");
        }
        RectificacionCompraPopup.registrar(request, response, "ADJUDICACION", resultadoPopup,
                (String)request.getAttribute("comparativaError"));
        request.setAttribute("motivoCambioAdjudicado", motivo);
        response.setRenderParameter("prestador_propuesto", String.valueOf(nuevo));
        enviarResultadoDocumento(request, response, id, user);
    }

    private void abrirComparativa(ActionRequest request, ActionResponse response) throws Exception {
        int id = ParamUtil.getInteger(request, "id_requerimiento_compra");
        int rp = ParamUtil.getInteger(request, "comparativa_rp");
        User user = obtenerUsuario(request);
        try {
            ThemeDisplay tema = validarApertura(request, user, id, rp);
            generarComparativaSiFalta(id, rp, tema, obtenerServicioDocumento(request));
            request.setAttribute("comparativaDocumentoDisponible", Boolean.TRUE);
        } catch (ValidacionCompraException e) {
            request.setAttribute("comparativaError", e.getMessage());
        } catch (IllegalArgumentException e) {
            request.setAttribute("comparativaError", e.getMessage());
        } catch (Exception e) {
            _log.error("No se pudo abrir la comparativa. Requerimiento=" + id + ", RP=" + rp, e);
            request.setAttribute("comparativaError",
                    "No se pudo comprobar el PDF de la comparativa. Vuelva a abrir el requerimiento.");
        }
        enviarResultadoDocumento(request, response, id, user);
    }

    private ThemeDisplay validarApertura(ActionRequest request, User user, int id, int rp) throws Exception {
        return validarApertura(request, user, id, rp, ParamUtil.getString(request, RequerimientoCompraGuardadoToken.PARAMETRO));
    }

    private ThemeDisplay validarApertura(ActionRequest request, User user, int id, int rp, String token) throws Exception {
        if (user == null || !PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolAbmCompras())) {
            throw new IllegalArgumentException("Se requiere el permiso ABM de Compras.");
        }
        if (!"POST".equals(request.getMethod()) || id <= 0 || rp <= 0) {
            throw new IllegalArgumentException("Vuelva a abrir la comparativa desde el requerimiento.");
        }
        ThemeDisplay tema = (ThemeDisplay)request.getAttribute(WebKeys.THEME_DISPLAY);
        if (tema == null || user.getUserId() != tema.getUserId()) {
            throw new IllegalArgumentException("Vuelva a ingresar a Compras para abrir la comparativa.");
        }
        RequerimientoCompraGuardadoToken.consumir(request, token);
        return tema;
    }

    private String parametroOferta(ActionRequest request, UploadPortletRequest carga, String campo) {
        return carga == null ? ParamUtil.getString(request, campo) : ParamUtil.getString(carga, campo);
    }

    private void guardarRectificacionCotizacion(ActionRequest request, ActionResponse response) throws Exception {
        int id = ParamUtil.getInteger(request, "id_requerimiento_compra");
        int prestador = 0;
        User user = obtenerUsuario(request);
        String resultado = "error";
        String huella = "";
        Map<String,String> entrada = new HashMap<String,String>();
        try {
            ThemeDisplay tema = validarAccesoCambioAdjudicado(request, user);
            String tipo = request.getContentType();
            if (!"POST".equals(request.getMethod()) || tipo == null
                    || !"multipart/form-data".equalsIgnoreCase(tipo.split(";", 2)[0].trim())) {
                throw new IllegalArgumentException("Utilice el formulario de rectificación de cotizaciones.");
            }
            UploadPortletRequest carga = obtenerCargaDocumento(request);
            int idEnviado = ParamUtil.getInteger(carga, "id_requerimiento_compra");
            if (id <= 0 || id != idEnviado) throw new IllegalArgumentException("El formulario no corresponde al requerimiento.");
            prestador = ParamUtil.getInteger(carga, "id_prestador");
            huella = ParamUtil.getString(carga, "comparativa_huella_documental");
            RequerimientoCompraGuardadoToken.consumirRectificacionCotizacion(request,
                    ParamUtil.getString(carga, RequerimientoCompraGuardadoToken.PARAMETRO), id, prestador, huella);
            RequerimientoCompraComparativaHelper.EditorOfertaRp editor =
                    obtenerHelper().cargarEditorRectificacion(id, prestador, tema);
            if (!huella.equals(editor.huella) || editor.oferta == null) {
                throw new IllegalArgumentException("La cotización o el expediente cambiaron. Vuelva a revisar los datos.");
            }
            String sufijo = "_" + prestador;
            leerCabeceraOferta(request, carga, entrada, sufijo);
            for (ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativaDetalle d : editor.oferta.getDetalles()) {
                String clave = sufijo + "_" + d.getIdPrestacion();
                leerRenglonOferta(request, carga, entrada, clave);
            }
            entrada.put("revision_oferta", huella);
            String nombre = carga.getFileName("presupuesto_archivo");
            PresupuestoCompraHelper.PresupuestoEntrada archivo = new PresupuestoCompraHelper.PresupuestoEntrada(0,
                    nombre == null || nombre.trim().length() == 0 ? null : carga.getFile("presupuesto_archivo"), nombre, prestador);
            rectificarCotizacion(editor.oferta, archivo, entrada, obtenerServicioDocumento(request), tema);
            resultado = "confirmado";
        } catch (ValidacionCompraException e) {
            request.setAttribute("comparativaError", e.getMessage());
        } catch (IllegalArgumentException e) {
            request.setAttribute("comparativaError", e.getMessage());
        } catch (Exception e) {
            resultado = "incierto";
            _log.error("No se pudo confirmar la rectificacion de la cotizacion. Requerimiento=" + id, e);
            request.setAttribute("comparativaError", "No se pudo confirmar el resultado. Consulte la cotización antes de repetir.");
        }
        if (!"confirmado".equals(resultado)) {
            request.setAttribute("comparativaEntrada", entrada);
            request.setAttribute("comparativaHuellaEnviada", huella);
        }
        response.setRenderParameter("rectificar_cotizaciones", "1");
        response.setRenderParameter("id_prestador", String.valueOf(prestador));
        enviarResultadoDocumento(request, response, id, user);
        RectificacionCompraPopup.registrar(request, response, "COTIZACIONES", resultado,
                (String)request.getAttribute("comparativaError"));
    }

    protected void rectificarCotizacion(RequerimientoCompraComparativa oferta,
            PresupuestoCompraHelper.PresupuestoEntrada archivo, Map<String,String> entrada,
            ServiceContext servicio, ThemeDisplay tema) throws Exception {
        new PresupuestoCompraHelper().rectificarCotizacion(oferta, archivo, entrada, servicio, tema);
    }

    private void leerCabeceraOferta(ActionRequest request, UploadPortletRequest carga, Map<String,String> entrada, String sufijo) {
        String[] campos = {"prestador", "fecha", "pago", "plazo", "validez", "envio", "iva", "iibb"};
        for (String campo : campos) entrada.put(campo + sufijo, parametroOferta(request, carga, campo + sufijo));
    }

    private void leerRenglonOferta(ActionRequest request, UploadPortletRequest carga, Map<String,String> entrada, String clave) {
        entrada.put("estado" + clave, parametroOferta(request, carga, "estado" + clave));
        entrada.put("cantidad" + clave, parametroOferta(request, carga, "cantidad" + clave));
        entrada.put("importe" + clave, parametroOferta(request, carga, "importe" + clave));
    }

    private void mostrarRectificacionCotizacion(RenderRequest request, RenderResponse response, User user) throws Exception {
        ThemeDisplay tema = validarAccesoCambioAdjudicado(request, user);
        int id = ParamUtil.getInteger(request, "id_requerimiento_compra");
        int prestador = ParamUtil.getInteger(request, "id_prestador");
        RequerimientoCompraComparativaHelper.EditorOfertaRp editor = obtenerHelper().cargarEditorRectificacion(id, prestador, tema);
        request.setAttribute("comparativaRequerimiento", obtenerHelper().obtenerRequerimiento(id));
        request.setAttribute("comparativaProveedoresRp", editor.proveedores);
        RectificacionCompraPopup.publicar(request, "COTIZACIONES");
        mostrarResultadoDocumento(request, user, id);
        if (editor.oferta == null) return;
        request.setAttribute("comparativaOfertaRp", Boolean.TRUE);
        request.setAttribute("comparativaEditable", Boolean.TRUE);
        request.setAttribute("comparativas", Collections.singletonList(editor.oferta));
        request.setAttribute("comparativaOfertaRpToken",
                RequerimientoCompraGuardadoToken.emitirRectificacionCotizacion(request, id, prestador, editor.huella));
        request.setAttribute("comparativaHuellaDocumental", editor.huella);
        Object huellaAnterior = request.getAttribute("comparativaHuellaEnviada");
        if (huellaAnterior != null && !editor.huella.equals(huellaAnterior)) {
            request.removeAttribute("comparativaEntrada");
        }
        RequerimientoCompraReclamoPrestacional relacion = new RequerimientoCompraReclamoPrestacionalHelper().obtenerPorRequerimiento(id);
        request.setAttribute("comparativaRpDocumental",
                Integer.valueOf(relacion != null && relacion.isVinculado() ? relacion.getIdReclamoPrestacionalInt() : 0));
        RequerimientoCompraPresupuesto presupuesto = new PresupuestoCompraHelper().obtenerPresupuesto(id, prestador);
        publicarPresupuesto(request, response, id, presupuesto, true);
    }

    private void publicarPresupuesto(RenderRequest request, RenderResponse response, int id,
            RequerimientoCompraPresupuesto presupuesto, boolean incluirEnlace) throws Exception {
        request.setAttribute("comparativaArchivoActual", presupuesto == null ? null : presupuesto.getNombreOriginal());
        if (incluirEnlace && presupuesto != null && presupuesto.getIdRequerimientoPresupuesto() != null) {
            PortletURL url = response.createActionURL();
            url.setWindowState(LiferayWindowState.EXCLUSIVE);
            url.setParameter("struts_action", "/compras/descargar_presupuesto");
            url.setParameter("id_requerimiento_compra", String.valueOf(id));
            url.setParameter("id_requerimiento_presupuesto", presupuesto.getIdRequerimientoPresupuesto().toString());
            java.io.StringWriter destino = new java.io.StringWriter();
            url.write(destino, false);
            request.setAttribute("comparativaPresupuestoUrl", destino.toString());
        }
    }

    private void guardarOfertaRp(ActionRequest request, ActionResponse response) throws Exception {
        int id = ParamUtil.getInteger(request, "id_requerimiento_compra");
        int rp = 0;
        int prestador = 0;
        String huella = "";
        User user = obtenerUsuario(request);
        Map<String,String> entrada = new HashMap<String,String>();
        boolean multipart = false;
        try {
            String tipo = request.getContentType();
            multipart = tipo != null && "multipart/form-data".equalsIgnoreCase(tipo.split(";", 2)[0].trim());
            UploadPortletRequest carga = multipart ? obtenerCargaDocumento(request) : null;
            if (multipart && carga == null) throw new IllegalArgumentException("Vuelva a abrir el formulario del presupuesto.");
            id = GetterUtil.getInteger(parametroOferta(request, carga, "id_requerimiento_compra"));
            rp = GetterUtil.getInteger(parametroOferta(request, carga, "comparativa_rp"));
            prestador = GetterUtil.getInteger(parametroOferta(request, carga, "id_prestador"));
            huella = parametroOferta(request, carga, "comparativa_huella_documental");
            ThemeDisplay tema = validarApertura(request, user, id, rp,
                    parametroOferta(request, carga, RequerimientoCompraGuardadoToken.PARAMETRO));
            RequerimientoCompraComparativaHelper modelo = obtenerHelper();
            RequerimientoCompra requerimiento = modelo.obtenerRequerimiento(id);
            String sufijo = "_" + prestador;
            leerCabeceraOferta(request, carga, entrada, sufijo);
            for (RequerimientoCompraDetalle detalle : requerimiento.getDetalles()) {
                leerRenglonOferta(request, carga, entrada, sufijo + "_" + detalle.getIdPrestacion());
            }
            if (multipart) {
                String nombre = carga.getFileName("presupuesto_archivo");
                modelo.guardarOfertaPendienteRp(id, rp, prestador, huella, entrada, tema,
                        nombre == null || nombre.trim().length() == 0 ? null : carga.getFile("presupuesto_archivo"),
                        nombre, obtenerServicioDocumento(request));
            } else {
                modelo.guardarOfertaPendienteRp(id, rp, prestador, huella, entrada, tema);
            }
            request.setAttribute("comparativaOfertaGuardada", Boolean.TRUE);
            response.setRenderParameter("id_prestador", "0");
            response.setRenderParameter("comparativa_oferta_rp", "0");
        } catch (ValidacionCompraException e) {
            request.setAttribute("comparativaError", e.getMessage());
        } catch (IllegalArgumentException e) {
            request.setAttribute("comparativaError", e.getMessage());
        } catch (Exception e) {
            _log.error("No se pudo confirmar la cotizacion. Requerimiento=" + id + ", RP=" + rp, e);
            request.setAttribute("comparativaError", "No se pudo confirmar la cotizaci\u00f3n. Vuelva a abrir el requerimiento.");
        }
        if (request.getAttribute("comparativaError") != null && prestador > 0) {
            response.setRenderParameter("id_prestador", String.valueOf(prestador));
            response.setRenderParameter("comparativa_oferta_rp", "1");
            response.setRenderParameter("comparativa_rp", String.valueOf(rp));
            request.setAttribute("comparativaEntrada", entrada);
            request.setAttribute("comparativaHuellaEnviada", huella);
            if (!multipart) request.setAttribute("comparativaEntradaAnterior", Boolean.TRUE);
        }
        enviarResultadoDocumento(request, response, id, user);
    }

    protected void generarComparativaSiFalta(int id, int rp, ThemeDisplay tema, ServiceContext servicio)
            throws Exception {
        new RecuperacionDocumentoComparativaHelper().generarSiFalta(id, rp, tema, servicio);
    }

    private void recuperarDocumento(ActionRequest request, ActionResponse response) throws Exception {
        int id = ParamUtil.getInteger(request, "id_requerimiento_compra");
        User user = obtenerUsuario(request);
        String seleccionRp = "";
        try {
            if (user == null || !PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolAbmCompras())) {
                throw new IllegalArgumentException("Se requiere el permiso ABM de Compras.");
            }
            String tipo = request.getContentType();
            if (!"POST".equals(request.getMethod()) || tipo == null
                    || !"multipart/form-data".equalsIgnoreCase(tipo.split(";", 2)[0].trim())) {
                throw new IllegalArgumentException("La recuperacion requiere el formulario POST de la comparativa.");
            }
            UploadPortletRequest carga = obtenerCargaDocumento(request);
            seleccionRp = ParamUtil.getString(carga, "comparativa_fuentes_rp");
            id = ParamUtil.getInteger(carga, "id_requerimiento_compra", id);
            if (!"RECUPERAR_DOCUMENTO_COMPARATIVA".equals(ParamUtil.getString(carga, "cmd",
                        ParamUtil.getString(request, "cmd"))) || !"SI".equals(ParamUtil.getString(carga, "comparativa_fuentes_confirmadas"))) {
                throw new IllegalArgumentException("Confirme que reviso todos los originales, el adjudicado y el total del RP.");
            }
            RequerimientoCompraGuardadoToken.consumir(request,
                    ParamUtil.getString(carga, RequerimientoCompraGuardadoToken.PARAMETRO));
            ServiceContext servicio = obtenerServicioDocumento(request);
            ThemeDisplay tema = (ThemeDisplay)request.getAttribute(WebKeys.THEME_DISPLAY);
            if (tema == null || user.getUserId() != tema.getUserId()) throw new IllegalArgumentException("La sesion cambio.");
            new RecuperacionDocumentoComparativaHelper().recuperar(id,
                    ParamUtil.getInteger(carga, "comparativa_rp"), ParamUtil.getInteger(carga, "comparativa_adjudicado"),
                    ParamUtil.getString(carga, "comparativa_huella_documental"), ParamUtil.getString(carga, "comparativa_modo"),
                    carga.getFile("comparativa_archivo"), carga.getFileName("comparativa_archivo"), tema, servicio, seleccionRp);
            request.setAttribute("comparativaDocumentoRecuperado", Boolean.TRUE);
        } catch (ValidacionCompraException e) {
            request.setAttribute("comparativaError", e.getMessage());
        } catch (IllegalArgumentException e) {
            request.setAttribute("comparativaError", e.getMessage());
        } catch (Exception e) {
            _log.error("No se pudo confirmar el PDF recuperado. Requerimiento=" + id, e);
            request.setAttribute("comparativaError", "No se pudo confirmar el PDF. Revise el documento del RP antes de reintentar.");
        }
        if (request.getAttribute("comparativaError") != null && seleccionRp.length() > 0) {
            response.setRenderParameter("comparativa_fuentes_rp", seleccionRp);
        }
        enviarResultadoDocumento(request, response, id, user);
    }

    private void enviarResultadoDocumento(ActionRequest request, ActionResponse response, int id, User user) {
        PortletSession sesion = request.getPortletSession(false);
        if (user != null && id > 0 && sesion != null) {
            String clave = java.util.UUID.randomUUID().toString();
            String identificador = id + "_" + user.getUserId() + "_" + clave;
            Map<String,Object> resultado = new HashMap<String,Object>();
            String[] atributos = {"comparativaError", "comparativaEntrada", "comparativaHuellaEnviada", "comparativaEntradaAnterior",
                    "comparativaOfertaGuardada", "comparativaDocumentoRecuperado", "motivoCambioAdjudicado"};
            for (String atributo : atributos) {
                Object valor = request.getAttribute(atributo);
                if (valor != null) resultado.put(atributo, valor);
            }
            synchronized (BLOQUEO_RESULTADOS) {
                Map<String,Map<String,Object>> pendientes = resultadosPendientes(sesion);
                if (pendientes.size() >= MAX_RESULTADOS) {
                    pendientes.remove(pendientes.keySet().iterator().next());
                }
                pendientes.put(identificador, resultado);
                sesion.setAttribute(RESULTADOS, pendientes);
            }
            response.setRenderParameter("comparativa_resultado_documental", clave);
        }
        response.setRenderParameter("struts_action", "/compras/comparativa");
        response.setRenderParameter("id_requerimiento_compra", String.valueOf(id));
    }

    private void mostrarResultadoDocumento(RenderRequest request, User user, int id) {
        String clave = ParamUtil.getString(request, "comparativa_resultado_documental");
        PortletSession sesion = request.getPortletSession(false);
        if (clave.length() == 0 || sesion == null) return;
        String identificador = id + "_" + user.getUserId() + "_" + clave;
        synchronized (BLOQUEO_RESULTADOS) {
            Map<String,Map<String,Object>> pendientes = resultadosPendientes(sesion);
            Map<String,Object> resultado = pendientes.remove(identificador);
            if (resultado == null) return;
            if (pendientes.isEmpty()) sesion.removeAttribute(RESULTADOS);
            else sesion.setAttribute(RESULTADOS, pendientes);
            for (Map.Entry<String,Object> entrada : resultado.entrySet()) {
                request.setAttribute(entrada.getKey(), entrada.getValue());
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String,Map<String,Object>> resultadosPendientes(PortletSession sesion) {
        Object valor = sesion.getAttribute(RESULTADOS);
        if (valor instanceof LinkedHashMap) return (Map<String,Map<String,Object>>)valor;
        return new LinkedHashMap<String,Map<String,Object>>();
    }

    public ActionForward render(ActionMapping mapping, ActionForm form,
            PortletConfig config, RenderRequest request, RenderResponse response) throws Exception {
        try {
            User user = obtenerUsuario(request);
            if ("1".equals(ParamUtil.getString(request, "rectificar_cotizaciones"))) {
                request.setAttribute("vistaRectificacionCotizacion", Boolean.TRUE);
                mostrarRectificacionCotizacion(request, response, user);
                return mapping.findForward("portlet.compras.comparativa");
            }
            if ("1".equals(ParamUtil.getString(request,"rectificar_renglones"))) {
                request.setAttribute("vistaRectificacionRenglon",Boolean.TRUE);
                mostrarRectificacionRenglon(request,user);
                return mapping.findForward("portlet.compras.comparativa");
            }
            if ("1".equals(ParamUtil.getString(request, "cambio_adjudicado"))) {
                request.setAttribute("vistaCambioAdjudicado", Boolean.TRUE);
                mostrarCambioAdjudicado(request, user);
                return mapping.findForward("portlet.compras.comparativa");
            }
            validarPermiso(user, false);
            RequerimientoCompraComparativaHelper helper = obtenerHelper();
            RequerimientoCompra r = helper.obtenerRequerimiento(
                    ParamUtil.getInteger(request, "id_requerimiento_compra"));
            mostrarResultadoDocumento(request, user, r.getIdRequerimientoCompra());
            int idPrestador = Boolean.TRUE.equals(request.getAttribute("comparativaOfertaGuardada"))
                    ? 0 : ParamUtil.getInteger(request, "id_prestador");
            boolean editar = idPrestador > 0;
            boolean ofertaRp = editar && "1".equals(ParamUtil.getString(request, "comparativa_oferta_rp"));
            boolean abm = PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolAbmCompras());
            if (ofertaRp && (!abm || !r.isActivo() || !r.isReclamoRP())) {
                throw new IllegalArgumentException("Se requiere un requerimiento con RP y el permiso ABM de Compras.");
            }
            if (editar && !ofertaRp) {
                validarPermiso(user, true);
                if (!r.puedeAdministrarPresupuestos() && !ConfiguracionComprasHelper.puedeRegistrarOferta(user, r)) {
                    throw new IllegalArgumentException("No se pueden administrar presupuestos en este contexto.");
                }
            }
            request.setAttribute("comparativaRequerimiento", r);
            request.setAttribute("comparativaEditable", Boolean.valueOf(editar));
            if (!editar && !r.esSectorSinCotizacionPrestador()
                    && (r.isReclamoRP() || WebKeysCompras.esParaAutorizar(r.getEstado())
                        || WebKeysCompras.esAutorizado(r.getEstado()) || r.isOrdenCompra())) {
                try {
                    RecuperacionDocumentoComparativaHelper.Contexto documento =
                            new RecuperacionDocumentoComparativaHelper().consultarApertura(r,
                                    (ThemeDisplay)request.getAttribute(WebKeys.THEME_DISPLAY));
                    if (documento != null) {
                        request.setAttribute("comparativaDocumentoDisponible", Boolean.valueOf(documento.disponible));
                        request.setAttribute("comparativaRectificada", Boolean.valueOf(documento.rectificada));
                        request.setAttribute("comparativaPuedeVerArchivo", Boolean.valueOf(documento.puedeVerArchivo));
                        request.setAttribute("comparativaRpDocumental", Integer.valueOf(documento.rp));
                        if (documento.disponible) {
                            if (request.getAttribute("comparativaError") == null) request.setAttribute("comparativaPdfDisponible", Boolean.TRUE);
                        } else if (r.isActivo() && r.isReclamoRP() && abm) {
                            boolean ofertaGuardada = Boolean.TRUE.equals(request.getAttribute("comparativaOfertaGuardada"));
                            if (request.getAttribute("comparativaError") == null
                                    && (ofertaGuardada || ParamUtil.getString(request, "comparativa_resultado_documental").length() == 0)) {
                                request.setAttribute("comparativaAperturaToken", RequerimientoCompraGuardadoToken.emitir(request));
                            } else {
                                if (request.getAttribute("comparativaError") == null) {
                                    request.setAttribute("comparativaError", "No se pudo confirmar la comparativa. Vuelva a abrir el requerimiento.");
                                }
                                request.setAttribute("comparativaOfertasPendientesRp", helper.ofertasPendientesRp(r));
                            }
                        } else {
                            request.setAttribute("comparativaRecuperacionError",
                                    "El RP " + documento.rp + " no tiene una comparativa guardada.");
                        }
                        if (abm && r.isActivo() && r.isReclamoRP()) {
                            try {
                                request.setAttribute("comparativaProveedoresRp", helper.cargarEditorOfertaRp(r, documento.rp, 0,
                                        (ThemeDisplay)request.getAttribute(WebKeys.THEME_DISPLAY)).proveedores);
                            } catch (IllegalArgumentException e) {
                                if (!documento.disponible) request.setAttribute("comparativaRecuperacionError", e.getMessage());
                                _log.debug("La edicion de presupuestos no esta disponible. Requerimiento=" + r.getIdRequerimientoCompra(), e);
                            } catch (Exception e) {
                                if (!documento.disponible) request.setAttribute("comparativaRecuperacionError",
                                        "No se pudo cargar la lista de proveedores para este requerimiento.");
                                _log.warn("No se pudo cargar la lista de proveedores para la comparativa. Requerimiento="
                                        + r.getIdRequerimientoCompra(), e);
                            }
                        }
                    } else if (r.isReclamoRP()) {
                        request.setAttribute("comparativaRecuperacionError", "Revise el v\u00ednculo del requerimiento con el RP.");
                    }
                } catch (IllegalArgumentException e) {
                    request.setAttribute("comparativaRecuperacionError", e.getMessage());
                } catch (Exception e) {
                    _log.warn("No se pudo consultar el PDF de la comparativa. Requerimiento=" + r.getIdRequerimientoCompra(), e);
                    request.setAttribute("comparativaRecuperacionError", "No se pudo comprobar el PDF del RP. Vuelva a abrir el requerimiento.");
                }
            }
            if (!editar && puedeEditar(user)) {
                List<RequerimientoCompraComparativa> guardadas =
                        helper.listarParaRecuperacion(r.getIdRequerimientoCompra());
                List<RequerimientoCompraComparativa> inconsistencias =
                        helper.obtenerInconsistencias(r, guardadas);
                if (!inconsistencias.isEmpty() && helper.puedeReparar(r, inconsistencias)) {
                    request.setAttribute("comparativaInconsistencias", inconsistencias);
                    request.setAttribute("comparativaPuedeReparar", Boolean.TRUE);
                    request.setAttribute("comparativaFirmaReparacion", helper.firmaRecuperacion(r, guardadas));
                    RequerimientoCompraGuardadoToken.publicar(request);
                }
            }
            List<RequerimientoCompraComparativa> lista;
            if (editar) {
                if (ofertaRp) {
                    ThemeDisplay tema = (ThemeDisplay)request.getAttribute(WebKeys.THEME_DISPLAY);
                    int rp = ParamUtil.getInteger(request, "comparativa_rp");
                    if (rp <= 0) {
                        RecuperacionDocumentoComparativaHelper.Contexto fuente =
                                new RecuperacionDocumentoComparativaHelper().consultarApertura(r, tema);
                        if (fuente == null) throw new IllegalArgumentException("Vuelva a abrir la comparativa desde el requerimiento.");
                        rp = fuente.rp;
                    }
                    RequerimientoCompraComparativaHelper.EditorOfertaRp editor = helper.cargarEditorOfertaRp(r, rp, idPrestador, tema);
                    String huella = editor.huella;
                    lista = Collections.singletonList(editor.oferta);
                    request.setAttribute("comparativaProveedoresRp", editor.proveedores);
                    Object anterior = request.getAttribute("comparativaHuellaEnviada");
                    String huellaAlEnviar = huella;
                    if (anterior != null && Boolean.TRUE.equals(request.getAttribute("comparativaEntradaAnterior"))) {
                        RecuperacionDocumentoComparativaHelper.Contexto original =
                                new RecuperacionDocumentoComparativaHelper().consultar(r, tema);
                        huellaAlEnviar = original == null ? null : original.huella;
                    }
                    if (anterior != null && !anterior.equals(huellaAlEnviar)) {
                        request.removeAttribute("comparativaEntrada");
                        request.setAttribute("comparativaError", "Los datos del expediente cambiaron. Vuelva a revisar el presupuesto.");
                    }
                    request.setAttribute("comparativaOfertaRp", Boolean.TRUE);
                    request.setAttribute("comparativaOfertaRpToken", RequerimientoCompraGuardadoToken.emitir(request));
                    request.setAttribute("comparativaRpDocumental", Integer.valueOf(rp));
                    request.setAttribute("comparativaHuellaDocumental", huella);
                } else {
                    lista = Collections.singletonList(helper.cargarPrestador(r, idPrestador));
                    request.setAttribute("comparativaRevisionOferta", helper.huellaOferta(r.getIdRequerimientoCompra(), idPrestador));
                }
                RequerimientoCompraPresupuesto presupuesto =
                        new PresupuestoCompraHelper().obtenerPresupuesto(
                                r.getIdRequerimientoCompra(), idPrestador);
                publicarPresupuesto(request, response, r.getIdRequerimientoCompra(), presupuesto, ofertaRp);
            } else {
                try {
                    lista = helper.cargar(r);
                } catch (RequerimientoCompraComparativaHelper.SinComparativaGuardadaException e) {
                    if (!r.isReclamoRP() && !Boolean.TRUE.equals(request.getAttribute("comparativaDocumentoDisponible"))) throw e;
                    lista = Collections.emptyList();
                }
            }
            boolean guardada = false;
            for (RequerimientoCompraComparativa c : lista) {
                guardada = guardada || c.getIdComparativa() > 0;
            }
            boolean puedeEnviarAAutorizar = !editar && r.isActivo()
                    && WebKeysCompras.puedeEnviarAAutorizar(r.getEstado())
                    && PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolCotizarCompras());
            boolean puedeAutorizar = !editar && r.isActivo()
                    && r.getEstado() == ConfiguracionComprasHelper.getEstadoParaAutorizar()
                    && PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolAutorizarCompras());
            boolean comprobarVistaPrevia = !editar && abm && guardada && !r.isReclamoRP()
                    && request.getAttribute("comparativaDocumentoDisponible") == null
                    && request.getAttribute("comparativaRecuperacionError") == null
                    && request.getAttribute("comparativaError") == null;
            if (puedeEnviarAAutorizar || puedeAutorizar || comprobarVistaPrevia) {
                try {
                    RequerimientoCompraReclamoPrestacional relacion =
                            new RequerimientoCompraReclamoPrestacionalHelper()
                                    .obtenerPorRequerimiento(r.getIdRequerimientoCompra());
                    boolean vinculado = relacion != null && relacion.isVinculado();
                    if (comprobarVistaPrevia && !vinculado) {
                        request.setAttribute("comparativaPdfDisponible", Boolean.TRUE);
                    }
                    puedeEnviarAAutorizar = puedeEnviarAAutorizar && vinculado;
                    puedeAutorizar = puedeAutorizar && vinculado;
                } catch (Exception e) {
                    puedeEnviarAAutorizar = false;
                    puedeAutorizar = false;
                    _log.warn("No se pudo consultar el Reclamo Prestacional. "
                            + "Las acciones de autorizacion permaneceran ocultas. Requerimiento="
                            + r.getIdRequerimientoCompra(), e);
                }
            }
            request.setAttribute("comparativaPuedeEnviarAAutorizar",
                    Boolean.valueOf(puedeEnviarAAutorizar));
            request.setAttribute("comparativaPuedeAutorizar", Boolean.valueOf(puedeAutorizar));
            request.setAttribute("comparativaRequerimiento", r);
            request.setAttribute("comparativas", lista);
            request.setAttribute("comparativaEditable", Boolean.valueOf(editar));
            request.setAttribute("comparativaExiste", Boolean.valueOf(guardada));
        } catch (MensajeUsuarioException e) {
            request.setAttribute("comparativaError", e.getMessage());
        } catch (IllegalArgumentException e) {
            request.setAttribute("comparativaError", e.getMessage());
        } catch (Exception e) {
            _log.error("No se pudo consultar la comparativa.", e);
            request.setAttribute("comparativaError",
                    "No se pudo consultar la comparativa. Revise la disponibilidad de Compras.");
        }
        return mapping.findForward("portlet.compras.comparativa");
    }

    protected UploadPortletRequest obtenerCargaDocumento(ActionRequest request) {
        return PortalUtil.getUploadPortletRequest(request);
    }

    protected ServiceContext obtenerServicioDocumento(ActionRequest request) throws Exception {
        return ServiceContextFactory.getInstance(DLFileEntry.class.getName(), request);
    }

    protected RequerimientoCompraComparativaHelper obtenerHelper() {
        return helper;
    }

    protected User obtenerUsuario(PortletRequest request) throws Exception {
        return PortalUtil.getUser(request);
    }
}
