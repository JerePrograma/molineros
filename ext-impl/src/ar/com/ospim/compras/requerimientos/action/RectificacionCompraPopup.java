package ar.com.ospim.compras.requerimientos.action;

import com.liferay.portal.kernel.portlet.LiferayWindowState;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.theme.ThemeDisplay;
import com.liferay.portal.util.WebKeys;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.portlet.ActionRequest;
import javax.portlet.ActionResponse;
import javax.portlet.PortletRequest;
import javax.portlet.PortletSession;
import javax.portlet.RenderRequest;

/** Recibo HTTP de las rectificaciones abiertas dentro de la ficha. No valida ni persiste el negocio. */
public final class RectificacionCompraPopup {
    private static final String SESION = "compras.rectificacion.popup";
    private static final Object BLOQUEO = new Object();
    private static final long VIGENCIA = 30L * 60L * 1000L;

    private RectificacionCompraPopup() { }

    public static boolean esPopup(PortletRequest request) {
        return "1".equals(ParamUtil.getString(request, "rectificacion_popup"));
    }

    public static void registrar(ActionRequest request, ActionResponse response,
            String operacion, String estado, String mensaje) throws Exception {
        if (!esPopup(request)) return;
        response.setWindowState(LiferayWindowState.EXCLUSIVE);
        response.setRenderParameter("rectificacion_popup", "1");
        String peticion = ParamUtil.getString(request, "rectificacion_peticion");
        ThemeDisplay tema = (ThemeDisplay) request.getAttribute(WebKeys.THEME_DISPLAY);
        int id = ParamUtil.getInteger(request, "id_requerimiento_compra");
        if (tema == null || !tema.isSignedIn() || id <= 0 || !peticion.matches("[A-Za-z0-9_-]{1,80}")) return;
        Map<String,Object> recibo = new LinkedHashMap<String,Object>();
        recibo.put("operacion", operacion);
        recibo.put("estado", estado);
        recibo.put("mensaje", mensaje == null ? "" : mensaje);
        recibo.put("peticion", peticion);
        recibo.put("fecha", Long.valueOf(System.currentTimeMillis()));
        String[] atributos = {"errorEmpresa", "transcripcionEmpresa", "resultadoEmpresa"};
        for (String atributo : atributos) {
            if (request.getAttribute(atributo) != null) recibo.put(atributo, request.getAttribute(atributo));
        }
        PortletSession sesion = request.getPortletSession();
        synchronized (BLOQUEO) {
            Map<String,Map<String,Object>> recibos = recibos(sesion);
            Map<String,Object> anterior = recibos.get(clave(tema, id, peticion));
            if (anterior != null && "confirmado".equals(anterior.get("estado"))) {
                response.setRenderParameter("rectificacion_peticion", peticion);
                return;
            }
            if (recibos.size() >= 20) recibos.remove(recibos.keySet().iterator().next());
            recibos.put(clave(tema, id, peticion), recibo);
            sesion.setAttribute(SESION, recibos);
        }
        response.setRenderParameter("rectificacion_peticion", peticion);
    }

    public static void publicar(RenderRequest request, String operacion) {
        if (!esPopup(request)) return;
        ThemeDisplay tema = (ThemeDisplay) request.getAttribute(WebKeys.THEME_DISPLAY);
        PortletSession sesion = request.getPortletSession(false);
        if (tema == null || !tema.isSignedIn() || sesion == null) return;
        String peticion = ParamUtil.getString(request, "rectificacion_peticion");
        synchronized (BLOQUEO) {
            Map<String,Object> recibo = recibos(sesion).get(clave(tema,
                    ParamUtil.getInteger(request, "id_requerimiento_compra"), peticion));
            if (recibo == null || !operacion.equals(recibo.get("operacion"))
                    || System.currentTimeMillis() - ((Long)recibo.get("fecha")).longValue() > VIGENCIA) return;
            request.setAttribute("compras.rectificacion.recibo", recibo);
            String[] atributos = {"errorEmpresa", "transcripcionEmpresa", "resultadoEmpresa"};
            for (String atributo : atributos) {
                if (recibo.get(atributo) != null) request.setAttribute(atributo, recibo.get(atributo));
            }
        }
    }

    private static String clave(ThemeDisplay tema, int id, String peticion) {
        return tema.getCompanyId() + "_" + tema.getUserId() + "_" + tema.getScopeGroupId() + "_" + id + "_" + peticion;
    }

    @SuppressWarnings("unchecked")
    private static Map<String,Map<String,Object>> recibos(PortletSession sesion) {
        Object valor = sesion.getAttribute(SESION);
        return valor instanceof LinkedHashMap ? (Map<String,Map<String,Object>>)valor
                : new LinkedHashMap<String,Map<String,Object>>();
    }
}
