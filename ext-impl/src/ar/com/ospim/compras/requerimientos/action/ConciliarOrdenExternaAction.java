package ar.com.ospim.compras.requerimientos.action;

import ar.com.ospim.compras.requerimientos.helper.ConciliacionOrdenExterna;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.model.User;
import java.io.Serializable;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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

/** Seleccion por lote siguiendo el circuito de ordenes de pago de Liquidaciones. */
public class ConciliarOrdenExternaAction extends RequerimientoCompraOrdenAction {
    private static final Object BLOQUEO_LOTE = new Object();
    private static final String LOTE = "compras.conciliacionOrdenExterna";
    private static final String RUTA = "/compras/conciliar_orden_externa";
    private static final Log LOG = LogFactoryUtil.getLog(ConciliarOrdenExternaAction.class);

    public static class Lote implements Serializable {
        private static final long serialVersionUID = 1L;
        public final long usuario;
        public final String token = UUID.randomUUID().toString();
        public final List<ConciliacionOrdenExterna> filas;
        Lote(long usuario, List<ConciliacionOrdenExterna> filas) {
            this.usuario = usuario;
            this.filas = filas;
        }
    }

    public ActionForward render(ActionMapping mapping, ActionForm form, PortletConfig config,
            RenderRequest request, RenderResponse response) throws Exception {
        User user = obtenerUsuario(request);
        if (RequerimientoCompraOrdenAction.puedeEditar(user)) {
            request.setAttribute("conciliacionPermitida", Boolean.TRUE);
            publicarToken(request);
            if (request.getAttribute("loteOrdenesExternas") == null) {
                Lote lote = (Lote) request.getPortletSession().getAttribute(LOTE);
                if (lote != null && lote.usuario == user.getUserId()) {
                    request.setAttribute("loteOrdenesExternas", lote);
                }
            }
        }
        return mapping.findForward("portlet.compras.conciliar_orden_externa");
    }

    public void processAction(ActionMapping mapping, ActionForm form, PortletConfig config,
            ActionRequest request, ActionResponse response) throws Exception {
        response.setRenderParameter("struts_action", RUTA);
        try {
            User user = obtenerUsuario(request);
            if (!RequerimientoCompraOrdenAction.puedeEditar(user) || !"POST".equals(request.getMethod())) {
                throw new IllegalArgumentException("La conciliacion requiere el permiso ABM de Compras.");
            }
            consumirToken(request);
            PortletSession sesion = request.getPortletSession();
            com.liferay.portal.theme.ThemeDisplay tema = (com.liferay.portal.theme.ThemeDisplay) request.getAttribute(com.liferay.portal.util.WebKeys.THEME_DISPLAY);
            String cmd = ParamUtil.getString(request, "cmd");
            if ("buscar".equals(cmd)) {
                publicarConsulta(request, ParamUtil.getInteger(request, "numero_externo"));
                return;
            }
            if ("retirar".equals(cmd)) {
                int id = ParamUtil.getInteger(request, "id_requerimiento_compra");
                long version = ParamUtil.getLong(request, "id_preparacion");
                java.util.Map<String,String> anterior = obtenerHelper().preparacionOrdenExterna(id);
                if (anterior == null || !String.valueOf(version).equals(anterior.get("id_preparacion"))) {
                    throw new IllegalArgumentException("La preparacion ya cambio. Consulte la OC por su numero.");
                }
                obtenerHelper().retirarPreparacionOrdenExterna(id, version, user.getScreenName(),
                        ParamUtil.getString(request, "motivo_retiro"));
                request.setAttribute("mensajeOrdenesExternas", "Se retiro la preparacion. Puede volver a conciliar el expediente.");
                publicarConsulta(request, Integer.parseInt(anterior.get("numero_externo")));
                return;
            }
            if ("consultar".equals(cmd) || "retomar".equals(cmd)) {
                List<ConciliacionOrdenExterna> filas;
                if ("retomar".equals(cmd)) {
                    ConciliacionOrdenExterna preparada = obtenerHelper().retomarPreparacionOrdenExterna(
                            ParamUtil.getInteger(request, "id_requerimiento_compra"), ParamUtil.getLong(request, "id_preparacion"));
                    filas = java.util.Collections.singletonList(preparada);
                } else {
                    String seguimiento = ParamUtil.getString(request, "seguimiento");
                    String originales = ParamUtil.getString(request, "originales");
                    try {
                        filas = ConciliacionOrdenExterna.leer(seguimiento, originales);
                    } catch (IllegalArgumentException e) {
                        if (seguimiento.length() <= 200000 && originales.length() <= 200000) {
                            request.setAttribute("seguimientoConError", seguimiento);
                            request.setAttribute("originalesConError", originales);
                        }
                        throw e;
                    }
                }
                Lote lote = new Lote(user.getUserId(), filas);
                for (ConciliacionOrdenExterna fila : filas) {
                    if (fila.resultado == null) {
                        procesar(fila, user.getScreenName(), false, tema);
                    }
                }
                synchronized (BLOQUEO_LOTE) {
                    sesion.setAttribute(LOTE, lote);
                }
                request.setAttribute("loteOrdenesExternas", lote);
            } else if ("registrar".equals(cmd)) {
                if (!"1".equals(ParamUtil.getString(request, "original_verificado"))) {
                    throw new IllegalArgumentException("Confirme que verifico las OC originales.");
                }
                Set<Integer> elegidas = seleccion(request.getParameterValues("orden_seleccionada"));
                Lote lote = (Lote) sesion.getAttribute(LOTE);
                if (lote == null || lote.usuario != user.getUserId() || !lote.token.equals(ParamUtil.getString(request, "lote"))) {
                    throw new IllegalArgumentException("La vista previa ya no esta vigente. Vuelva a consultar el lote.");
                }
                synchronized (BLOQUEO_LOTE) {
                    if (sesion.getAttribute(LOTE) != lote) {
                        throw new IllegalArgumentException("El lote ya fue confirmado. Consulte el resultado.");
                    }
                    Set<Integer> disponibles = new HashSet<Integer>();
                    for (ConciliacionOrdenExterna fila : lote.filas) {
                        if (fila.aplicable) {
                            disponibles.add(Integer.valueOf(fila.numero));
                        }
                    }
                    if (!disponibles.containsAll(elegidas)) {
                        throw new IllegalArgumentException("La seleccion no coincide con la vista previa.");
                    }
                    sesion.removeAttribute(LOTE);
                }
                for (ConciliacionOrdenExterna fila : lote.filas) {
                    if (elegidas.contains(Integer.valueOf(fila.numero))) {
                        fila.motivoRevision = ParamUtil.getString(request, "motivo_oc_" + fila.numero).trim();
                        procesar(fila, user.getScreenName(), true, tema);
                    }
                    else if (fila.aplicable) {
                        fila.resultado = "Pendiente. La orden no fue seleccionada.";
                    }
                    fila.aplicable = false;
                }
                request.setAttribute("loteOrdenesExternas", lote);
            } else {
                throw new IllegalArgumentException("Accion de conciliacion desconocida.");
            }
        } catch (ValidacionCompraException e) {
            request.setAttribute("errorOrdenesExternas", e.getMessage());
        } catch (IllegalArgumentException e) {
            request.setAttribute("errorOrdenesExternas", e.getMessage());
        } catch (Exception e) {
            LOG.error("No se pudo procesar la conciliacion de OC externas.", e);
            request.setAttribute("errorOrdenesExternas", "Consulte nuevamente el lote para verificar el resultado.");
        }
    }

    private void publicarConsulta(ActionRequest request, int numero) throws Exception {
        if (numero <= 0) {
            throw new IllegalArgumentException("Indique el numero original de la OC externa.");
        }
        java.util.Map<String,String> referencia = obtenerHelper().referenciaOrdenExterna(numero);
        java.util.Map<String,String> preparacion = obtenerHelper().preparacionPorNumero(numero);
        List historial = obtenerHelper().historialPreparacionesOrdenExterna(numero);
        if (referencia == null && preparacion == null && (historial == null || historial.isEmpty())) {
            throw new IllegalArgumentException("No se encontro una OC externa con ese numero.");
        }
        request.setAttribute("referenciaOrdenExterna", referencia);
        request.setAttribute("preparacionOrdenExterna", preparacion);
        request.setAttribute("historialPreparacionesOrdenExterna", historial);
    }

    private Set<Integer> seleccion(String[] valores) {
        Set<Integer> elegidas = new HashSet<Integer>();
        if (valores == null || valores.length == 0 || valores.length > ConciliacionOrdenExterna.MAX_ORDENES) {
            throw new IllegalArgumentException("Seleccione al menos una orden de la vista previa.");
        }
        for (String valor : valores) {
            if (valor == null || !valor.matches("[0-9]{1,9}") || !elegidas.add(Integer.valueOf(valor))) {
                throw new IllegalArgumentException("Revise los numeros seleccionados.");
            }
        }
        return elegidas;
    }

    private void procesar(ConciliacionOrdenExterna fila, String usuario, boolean aplicar, com.liferay.portal.theme.ThemeDisplay tema) {
        try {
            fila.resultado = obtenerHelper().conciliarExterna(fila, usuario, aplicar, tema);
        } catch (IllegalArgumentException e) {
            fila.resultado = e.getMessage();
        } catch (Exception e) {
            LOG.error("No se pudo conciliar el requerimiento " + fila.requerimiento + " con OC externa " + fila.numero, e);
            fila.resultado = "No se pudo confirmar el resultado. Vuelva a consultar el expediente.";
        }
    }
}
