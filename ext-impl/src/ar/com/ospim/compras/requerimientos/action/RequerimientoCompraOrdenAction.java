package ar.com.ospim.compras.requerimientos.action;

import ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper;
import ar.com.ospim.compras.requerimientos.helper.OrdenCompraCorreoHelper;
import ar.com.ospim.compras.requerimientos.service.OrdenCompraCorreoServiceImpl.Estado;

import ar.com.ospim.afiliados.beans.Afiliado;
import ar.com.ospim.afiliados.services.BusquedaAfiliadoServiceUtil;
import ar.com.ospim.global.WebKeysGlobal;
import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrden;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrdenSuministro;
import ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraOrdenSeguimientoHelper;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraOrdenHelper;
import ar.com.ospim.util.PermissionUtil;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.servlet.SessionMessages;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.model.User;
import com.liferay.portal.struts.PortletAction;
import com.liferay.portal.util.PortalUtil;
import java.math.BigDecimal;
import java.util.Enumeration;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import javax.portlet.ActionRequest;
import javax.portlet.ActionResponse;
import javax.portlet.PortletConfig;
import javax.portlet.PortletRequest;
import javax.portlet.RenderRequest;
import javax.portlet.RenderResponse;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import org.apache.struts.action.ActionForm;
import org.apache.struts.action.ActionForward;
import org.apache.struts.action.ActionMapping;

/** Emision directa y consulta de la OC, siguiendo el guardado e impresion de Liquidaciones. */
public class RequerimientoCompraOrdenAction extends PortletAction {

    private static final Log _log = LogFactoryUtil.getLog(RequerimientoCompraOrdenAction.class);
    private static final String RUTA = "/compras/orden_compra";
    private static final String FORWARD = "portlet.compras.orden_compra";
    private static final String DESCARGA_EMISION = "COMPRAS_ORDEN_COMPRA_DESCARGA_EMISION";
    private static final long VIGENCIA_DESCARGA_EMISION = 5L * 60L * 1000L;
    private final RequerimientoCompraOrdenHelper helper = new RequerimientoCompraOrdenHelper();

    public static boolean puedeConsultar(User user) throws Exception {
        return puedeEditar(user) || puedeReimprimir(user);
    }

    public static boolean puedeReimprimir(User user) throws Exception {
        return user != null && (puedeGestionarSuministro(user) || PermissionUtil.userContainsRole(user,
                ConfiguracionComprasHelper.getRolIndicomCompras()));
    }

    public static boolean puedeGestionarSuministro(User user) throws Exception {
        return user != null && PermissionUtil.userContainsRole(user,
                ConfiguracionComprasHelper.getRolGestionCompras());
    }

    public static boolean puedeEditar(User user) throws Exception {
        return user != null && PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolAbmCompras());
    }

    public void processAction(ActionMapping mapping, ActionForm form, PortletConfig config,
            ActionRequest request, ActionResponse response) throws Exception {
        int id = ParamUtil.getInteger(request, "id_requerimiento_compra", 0);
        if ("guardar_seguimiento".equals(ParamUtil.getString(request, "cmd"))) {
            request.setAttribute("ordenSeguimientoError", "El seguimiento contable de la Orden de Compra se consulta en el sistema.");
            response.setRenderParameter("struts_action", RUTA);
            response.setRenderParameter("id_requerimiento_compra", String.valueOf(id));
            response.setRenderParameter("origen_ordenes", "1");
            return;
        }
        if ("guardar_suministro".equals(ParamUtil.getString(request, "cmd"))) {
            guardarSuministro(request, response, id);
            return;
        }
        try {
            User user = obtenerUsuario(request);
            String cmd = ParamUtil.getString(request, "cmd");
            if ("baja_orden".equals(cmd)) {
                if (!puedeEditar(user)) {
                    throw new IllegalArgumentException("No posee permisos para dar de baja la Orden de Compra.");
                }
                if (!"POST".equals(request.getMethod())) {
                    throw new IllegalArgumentException("La baja debe confirmarse desde la Orden de Compra.");
                }
                int idOrden = enteroEdicion(request, "id_orden_compra");
                consumirToken(request);
                obtenerHelper().darDeBaja(enteroEdicion(request, "id_requerimiento_compra"), idOrden,
                        enteroEdicion(request, "version_orden"), user.getScreenName());
                SessionMessages.add(request, "orden-compra-dada-de-baja", Integer.valueOf(idOrden));
                response.setRenderParameter("struts_action", "/compras/view");
                response.setRenderParameter("tabs1", "orden-de-compra");
                return;
            }
            if (!puedeEditar(user)) {
                throw new IllegalArgumentException("No posee permisos para crear o editar órdenes de compra.");
            }
            if ("update".equals(cmd)) {
                throw new IllegalArgumentException("La edicion de condiciones comerciales de una Orden de Compra emitida no esta habilitada.");
            }
            if ("enviar_email_proveedor".equals(cmd)) {
                if (!"POST".equals(request.getMethod())) {
                    throw new IllegalArgumentException("El envio debe confirmarse desde la Orden de Compra.");
                }
                consumirToken(request);
                try {
                    obtenerCorreoHelper().enviar(enteroEdicion(request, "id_requerimiento_compra"),
                            enteroEdicion(request, "id_orden_compra"), enteroEdicion(request, "version_orden"),
                            user.getScreenName());
                } catch (IllegalArgumentException e) {
                    throw e;
                } catch (Exception e) {
                    _log.error("Error al enviar el correo de la Orden de Compra. Requerimiento=" + id, e);
                    request.setAttribute("ordenCompraError", "No se pudo confirmar el envio. Verifique el estado del correo de la OC antes de reintentar.");
                }
            } else if ("actualizar_orden".equals(cmd)) {
                Map<String, String> entrada = obtenerDatosOrden(request);
                entrada.put("version_orden", ParamUtil.getString(request, "version_orden"));
                request.setAttribute("ordenCompraEntrada", entrada);
                consumirToken(request);
                obtenerSeguimientoHelper().guardarDatosOrden(
                        enteroEdicion(request, "id_requerimiento_compra"),
                        enteroEdicion(request, "id_orden_compra"),
                        enteroEdicion(request, "version_orden"),
                        entrada, user.getScreenName());
                request.removeAttribute("ordenCompraEntrada");
                request.setAttribute("ordenCompraActualizada", Boolean.TRUE);
            } else if ("create".equals(cmd)) {
                RequerimientoCompraOrden orden = obtenerHelper().prepararParaGuardar(id, user.getFullName());
                if (orden.getIdOrdenCompra() > 0) {
                    throw new IllegalArgumentException("La Orden de Compra ya fue emitida. Vuelva a abrirla desde el listado.");
                }
                Map<String, String> entrada = obtenerEntrada(request, orden);
                request.setAttribute("ordenCompraEntrada", entrada);
                consumirToken(request);
                RequerimientoCompraOrden emitida = obtenerHelper().crear(id, entrada, user.getScreenName());
                request.removeAttribute("ordenCompraEntrada");
                publicarDescargaEmision(request, user, id, emitida.getIdOrdenCompra());
                response.setRenderParameter("id_orden_compra", String.valueOf(emitida.getIdOrdenCompra()));
                request.setAttribute("ordenCompraCreada", Boolean.TRUE);
            } else if (cmd.length() == 0) {
                // Una solicitud anterior sin cmd solo abre el formulario; no emite ni consume el token.
                obtenerHelper().prepararParaGuardar(id, user.getFullName());
            } else {
                throw new IllegalArgumentException("La operación de la Orden de Compra no es válida.");
            }
        } catch (ValidacionCompraException e) {
            request.setAttribute("ordenCompraError", e.getMessage());
        } catch (IllegalArgumentException e) {
            request.setAttribute("ordenCompraError", e.getMessage());
        } catch (Exception e) {
            _log.error("No se pudo guardar la orden de compra. Requerimiento=" + id, e);
            request.setAttribute("ordenCompraError",
                    "No se pudo guardar la orden de compra. Consulte el requerimiento antes de reintentar.");
        }
        response.setRenderParameter("struts_action", RUTA);
        response.setRenderParameter("id_requerimiento_compra", String.valueOf(id));
        response.setRenderParameter("origen_ordenes", ParamUtil.getString(request, "origen_ordenes", "0"));
        if (!Boolean.TRUE.equals(request.getAttribute("ordenCompraCreada")) && request.getParameter("id_orden_compra") != null) {
            response.setRenderParameter("id_orden_compra", String.valueOf(enteroEdicion(request, "id_orden_compra")));
        }
    }

    public ActionForward render(ActionMapping mapping, ActionForm form, PortletConfig config,
            RenderRequest request, RenderResponse response) throws Exception {
        boolean soloContabilidad = "1".equals(ParamUtil.getString(request, "solo_contabilidad"));
        if (soloContabilidad) request.setAttribute("ordenSoloContabilidad", Boolean.TRUE);
        try {
            User user = obtenerUsuario(request);
            if (!puedeConsultar(user)) {
                throw new IllegalArgumentException("No posee permisos para consultar órdenes de compra.");
            }
            int idRequerimiento = ParamUtil.getInteger(request, "id_requerimiento_compra", 0);
            if (soloContabilidad) {
                request.setAttribute("ordenSeguimiento", obtenerSeguimientoHelper().cargarContabilidad(
                        idRequerimiento, ParamUtil.getInteger(request, "id_orden_compra", 0)));
                return mapping.findForward(FORWARD);
            }
            boolean emisor = puedeEditar(user);
            String accionOrden = ParamUtil.getString(request, "accion_orden");
            boolean confirmarBaja = "confirmar_baja".equals(accionOrden);
            if ((confirmarBaja || "editar".equals(accionOrden)) && !emisor) {
                throw new IllegalArgumentException("No posee permisos para editar o dar de baja la Orden de Compra.");
            }
            RequerimientoCompraOrden orden = confirmarBaja
                    ? obtenerHelper().prepararParaGuardar(idRequerimiento, user.getFullName())
                    : obtenerHelper().preparar(idRequerimiento, user.getFullName());
            boolean nueva = orden.getIdOrdenCompra() <= 0;
            int idSolicitado = ParamUtil.getInteger(request, "id_orden_compra", -1);
            if (request.getParameter("id_orden_compra") != null
                    && (idSolicitado <= 0 || idSolicitado != orden.getIdOrdenCompra())) {
                throw new IllegalArgumentException("La Orden de Compra seleccionada ya no esta disponible. Actualice la busqueda.");
            }
            if (!nueva) {
                try {
                    Estado estadoCorreo = obtenerCorreoHelper().consultar(idRequerimiento, orden.getIdOrdenCompra());
                    if (estadoCorreo == null) {
                        request.setAttribute("ordenCompraError",
                                "La Orden de Compra seleccionada ya no esta disponible. Actualice la busqueda.");
                        return mapping.findForward(FORWARD);
                    }
                    request.setAttribute("ordenEstadoCorreo", estadoCorreo.getEstado());
                    request.setAttribute("ordenFechaEmailProveedor", estadoCorreo.getFechaEmailProveedor());
                } catch (Exception e) {
                    _log.error("No se pudo consultar el estado del correo de la OC " + orden.getIdOrdenCompra(), e);
                    request.setAttribute("ordenCorreoNoDisponible", Boolean.TRUE);
                }
            }
            if ("editar".equals(accionOrden) || confirmarBaja) {
                if (nueva || idSolicitado != orden.getIdOrdenCompra()
                        || !orden.getRequerimiento().isOrdenCompra()) {
                    throw new IllegalArgumentException("La operacion no esta disponible para la Orden de Compra seleccionada.");
                }
                if (confirmarBaja) {
                    request.setAttribute("ordenCompra", orden);
                    request.setAttribute("ordenCompraPuedeActualizar", Boolean.TRUE);
                    request.setAttribute("ordenConfirmarBaja", Boolean.TRUE);
                    publicarToken(request);
                    return mapping.findForward(FORWARD);
                }
                request.setAttribute("ordenEnfocarEdicion", Boolean.TRUE);
            }
            boolean constancia = !nueva && emisor && Boolean.TRUE.equals(request.getAttribute("ordenCompraCreada"));
            boolean editable = nueva && emisor;
            if ((nueva && !editable)
                    || (!nueva && !orden.getRequerimiento().isOrdenCompra())) {
                throw new IllegalArgumentException(
                        "Todavia no se emitio una Orden de Compra para este requerimiento.");
            }
            boolean permiteSuministro = !nueva && puedeGestionarSuministro(user);
            request.setAttribute("ordenSuministroPermitido", Boolean.valueOf(permiteSuministro));
            request.setAttribute("ordenSuministroAbierto", Boolean.valueOf(permiteSuministro
                    && ParamUtil.getBoolean(request, "gestion_suministro", false)));
            if (permiteSuministro) {
                request.setAttribute("ordenSuministro", obtenerHelper().cargarSuministro(orden));
            }
            if (!nueva) {
                boolean diferida = !"1".equals(ParamUtil.getString(request, "contabilidad"));
                RequerimientoCompraOrdenSeguimientoHelper seguimiento = obtenerSeguimientoHelper();
                request.setAttribute("ordenSeguimiento", diferida ? seguimiento.cargarBase(orden) : seguimiento.cargar(orden));
                request.setAttribute("ordenContabilidadDiferida", Boolean.valueOf(diferida));
            }
            // Mismo padron que VerRequerimientoCompraAction.cargarAfiliadoRequerimiento.
            request.removeAttribute(WebKeysCompras.AFILIADO_REQUERIMIENTO_COMPRA);
            if (orden.getRequerimiento().tieneAfiliadoInformado()) {
                List<Afiliado> afiliados = null;
                try {
                    afiliados = buscarAfiliadoComponente(
                            orden.getRequerimiento().getAfiliadoCuilTitular(),
                            orden.getRequerimiento().getAfiliadoIntString());
                } catch (Exception e) {
                    _log.warn("No se pudo completar el componente visual del afiliado.", e);
                }
                if (afiliados != null && afiliados.size() == 1) {
                    Afiliado afiliado = afiliados.get(0);
                    if (!orden.getRequerimiento().getAfiliadoCuilTitular().equals(afiliado.getCuil_titular())
                            || orden.getRequerimiento().getAfiliadoInt().intValue() != afiliado.getInte()) {
                        throw new IllegalArgumentException("El afiliado consultado no coincide con el requerimiento.");
                    }
                    request.setAttribute(WebKeysCompras.AFILIADO_REQUERIMIENTO_COMPRA, afiliado);
                }
            }
            request.setAttribute("ordenCompra", orden);
            request.setAttribute("ordenCompraEditable", Boolean.valueOf(editable));
            request.setAttribute("ordenCompraPuedeCrear", Boolean.valueOf(nueva));
            request.setAttribute("ordenCompraRequiereDatos",
                    Boolean.valueOf(obtenerHelper().requiereCompletarDatos(orden)));
            boolean actualizar = !nueva && emisor;
            request.setAttribute("ordenCompraPuedeActualizar", Boolean.valueOf(actualizar));
            request.setAttribute("ordenCompraPuedeReimprimir", Boolean.valueOf(
                    constancia || (!nueva && puedeReimprimir(user))));
            if (permiteSuministro) {
                publicarToken(request);
                request.setAttribute("ordenSuministroToken", request.getAttribute("COMPRAS_SAVE_TOKEN"));
                request.removeAttribute("COMPRAS_SAVE_TOKEN");
                if (orden.getRequerimiento().tieneAfiliadoInformado()) {
                    ActualizarContactoAfiliadoCompraToken.publicarSuministro(request, orden.getRequerimiento());
                }
            }
            if (editable || actualizar) publicarToken(request);
        } catch (IllegalArgumentException e) {
            if (request.getAttribute("ordenCompraError") == null) {
                request.setAttribute("ordenCompraError", e.getMessage());
            }
        } catch (Exception e) {
            _log.error("No se pudo consultar la orden de compra.", e);
            if (request.getAttribute("ordenCompraError") == null) {
                request.setAttribute("ordenCompraError",
                        "No se pudo consultar la orden de compra. Verifique la disponibilidad de Compras.");
            }
        }
        return mapping.findForward(FORWARD);
    }

    protected RequerimientoCompraOrdenSeguimientoHelper obtenerSeguimientoHelper() {
        return new RequerimientoCompraOrdenSeguimientoHelper();
    }

    /** Guardado del seguimiento: mismo formulario y validacion que la consulta de OC. */
    private void guardarSuministro(ActionRequest request, ActionResponse response, int id) {
        Map<String, String> entrada = obtenerEntradaSuministro(request);
        request.setAttribute("ordenSuministroEntrada", entrada);
        try {
            User user = obtenerUsuario(request);
            if (!puedeGestionarSuministro(user)) {
                throw new IllegalArgumentException("No posee permisos para gestionar el suministro de la Orden de Compra.");
            }
            consumirToken(request);
            RequerimientoCompraOrdenSuministro guardado = obtenerHelper().guardarSuministro(
                    id, ParamUtil.getInteger(request, "id_orden_compra", 0),
                    ParamUtil.getInteger(request, "version_suministro", -1), entrada,
                    user.getScreenName());
            request.setAttribute("ordenSuministro", guardado);
            request.removeAttribute("ordenSuministroEntrada");
            request.setAttribute("ordenSuministroGuardado", Boolean.TRUE);
        } catch (ValidacionCompraException e) {
            request.setAttribute("ordenSuministroError", e.getMessage());
        } catch (IllegalArgumentException e) {
            request.setAttribute("ordenSuministroError", e.getMessage());
        } catch (Exception e) {
            _log.error("No se pudo guardar la gestion de suministro. Requerimiento=" + id, e);
            request.setAttribute("ordenSuministroError",
                    "No se pudo guardar la gestion de suministro. Vuelva a consultar la OC antes de reintentar.");
        }
        response.setRenderParameter("struts_action", RUTA);
        response.setRenderParameter("id_requerimiento_compra", String.valueOf(id));
        response.setRenderParameter("origen_ordenes", "1");
        response.setRenderParameter("gestion_suministro", "1");
    }

    private Map<String, String> obtenerEntradaSuministro(ActionRequest request) {
        Map<String, String> entrada = new HashMap<String, String>();
        String[] campos = { "suministro_persona", "suministro_medio", "suministro_detalle",
                "suministro_pregunta_1", "suministro_pregunta_2", "suministro_pregunta_3",
                "suministro_pregunta_4", "suministro_pregunta_5", "version_suministro",
                "contactoDia", "contactoMes", "contactoAnio" };
        for (int i = 0; i < campos.length; i++) {
            entrada.put(campos[i], ParamUtil.getString(request, campos[i]));
        }
        String[] opcionales = { "suministro_recepcion", "suministro_satisfaccion",
                "suministro_calificacion", "version_seguimiento" };
        for (int i = 0; i < opcionales.length; i++) {
            if (request.getParameter(opcionales[i]) != null) {
                entrada.put(opcionales[i], ParamUtil.getString(request, opcionales[i]));
            }
        }
        String fecha = "";
        if (entrada.get("contactoDia").length() > 0 || entrada.get("contactoMes").length() > 0
                || entrada.get("contactoAnio").length() > 0) {
            int dia = ParamUtil.getInteger(request, "contactoDia", -1);
            int mes = ParamUtil.getInteger(request, "contactoMes", -2) + 1;
            int anio = ParamUtil.getInteger(request, "contactoAnio", -1);
            fecha = (dia >= 0 && dia < 10 ? "0" : "") + dia + "/"
                    + (mes >= 0 && mes < 10 ? "0" : "") + mes + "/" + anio;
        }
        entrada.put("fecha_contacto", fecha);
        return entrada;
    }

    /** Permiso de una sola descarga, limitado al resultado de la emision. */
    protected void publicarDescargaEmision(ActionRequest request, User user, int id, int idOrden) {
        HttpServletRequest http = PortalUtil.getHttpServletRequest(request);
        if (http == null) {
            throw new IllegalStateException("No se pudo preparar la descarga de la Orden de Compra emitida.");
        }
        HttpSession session = http.getSession();
        synchronized (session) {
            session.setAttribute(DESCARGA_EMISION + "_" + id,
                    new long[] { user.getUserId(), id, System.currentTimeMillis(), idOrden });
        }
    }

    public static boolean consumirDescargaEmision(HttpServletRequest request, User user, int id, int idOrden)
            throws Exception {
        if (request == null || id <= 0 || idOrden <= 0 || !puedeEditar(user)) {
            return false;
        }
        HttpSession session = request.getSession(false);
        if (session == null) {
            return false;
        }
        synchronized (session) {
            Object valor = session.getAttribute(DESCARGA_EMISION + "_" + id);
            if (!(valor instanceof long[]) || ((long[]) valor).length != 4) {
                return false;
            }
            long[] permiso = (long[]) valor;
            long antiguedad = System.currentTimeMillis() - permiso[2];
            if (antiguedad < 0 || antiguedad > VIGENCIA_DESCARGA_EMISION) {
                session.removeAttribute(DESCARGA_EMISION + "_" + id);
                return false;
            }
            if (permiso[0] != user.getUserId() || permiso[1] != id || permiso[3] != idOrden) {
                return false;
            }
            session.removeAttribute(DESCARGA_EMISION + "_" + id);
            return true;
        }
    }

    private Map<String, String> obtenerEntrada(ActionRequest request,
            RequerimientoCompraOrden orden) {
        Map<String, String> entrada = obtenerDatosOrden(request);
        if (orden.getRequerimiento().esSectorSinCotizacionPrestador()) {
            for (RequerimientoCompraDetalle detalle : orden.getDetalles()) {
                if (detalle.getPrecioUnitarioEstimado() == null) {
                    String campo = "precio_" + detalle.getIdInt();
                    entrada.put(campo, ParamUtil.getString(request, campo));
                }
            }
        }
        return entrada;
    }

    private int enteroEdicion(ActionRequest request, String nombre) {
        String valor = request.getParameter(nombre);
        if (valor == null || !valor.matches("[0-9]{1,10}")) return -1;
        return ParamUtil.getInteger(request, nombre, -1);
    }

    private Map<String, String> obtenerDatosOrden(ActionRequest request) {
        Map<String, String> entrada = new HashMap<String, String>();
        String[] lugar = request.getParameterValues("lugar_entrega");
        if (lugar != null) {
            if (lugar.length != 1) throw new IllegalArgumentException("Indique un solo lugar de entrega.");
            entrada.put("lugar_entrega", lugar[0]);
        }
        if (request.getParameter("fecha_estimada_entrega") != null) {
            entrada.put("fecha_estimada_entrega", ParamUtil.getString(request, "fecha_estimada_entrega"));
        }
        String[] fechaEntrega = { "entregaEstimadaDia", "entregaEstimadaMes", "entregaEstimadaAnio" };
        int recibidos = 0;
        for (int i = 0; i < fechaEntrega.length; i++) {
            if (request.getParameter(fechaEntrega[i]) != null) {
                entrada.put(fechaEntrega[i], ParamUtil.getString(request, fechaEntrega[i]));
                recibidos++;
            }
        }
        if (recibidos > 0) {
            String dia = entrada.get("entregaEstimadaDia");
            String mes = entrada.get("entregaEstimadaMes");
            String anio = entrada.get("entregaEstimadaAnio");
            String fecha = "INVALIDA";
            if (recibidos == 3 && dia.length() == 0 && mes.length() == 0 && anio.length() == 0) {
                fecha = "";
            } else if (recibidos == 3 && dia.matches("[0-9]{1,2}")
                    && mes.matches("[0-9]{1,2}") && anio.matches("[0-9]{4}")) {
                int mesCalendario = Integer.parseInt(mes) + 1;
                fecha = (dia.length() == 1 ? "0" : "") + dia + "/"
                        + (mesCalendario < 10 ? "0" : "") + mesCalendario + "/" + anio;
            }
            entrada.put("fecha_estimada_entrega", fecha);
        }
        Enumeration<?> nombres = request.getParameterNames();
        while (nombres.hasMoreElements()) {
            String campo = (String) nombres.nextElement();
            if (campo.startsWith("descripcion_")) {
                String[] valores = request.getParameterValues(campo);
                if (valores == null || valores.length != 1) {
                    throw new IllegalArgumentException("Se recibio mas de una descripcion para la misma prestacion.");
                }
                entrada.put(campo, valores[0]);
            }
        }
        return entrada;
    }

    protected List<Afiliado> buscarAfiliadoComponente(String cuil, String inte) throws Exception {
        return BusquedaAfiliadoServiceUtil.getBusquedaAfiliadosComponente(
                cuil, inte, null, null, 0, null, null,
                WebKeysGlobal.ID_DEFAULT_ENTIDAD, 0, 0, new BigDecimal(0));
    }

    protected OrdenCompraCorreoHelper obtenerCorreoHelper() {
        return new OrdenCompraCorreoHelper();
    }

    protected RequerimientoCompraOrdenHelper obtenerHelper() {
        return helper;
    }

    protected User obtenerUsuario(PortletRequest request) throws Exception {
        return PortalUtil.getUser(request);
    }

    protected void consumirToken(ActionRequest request) throws Exception {
        RequerimientoCompraGuardadoToken.consumir(request,
                ParamUtil.getString(request, RequerimientoCompraGuardadoToken.PARAMETRO));
    }

    protected void publicarToken(RenderRequest request) {
        RequerimientoCompraGuardadoToken.publicar(request);
    }

}
