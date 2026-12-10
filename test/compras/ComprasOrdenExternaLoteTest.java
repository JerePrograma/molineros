import ar.com.ospim.compras.requerimientos.action.ConciliarOrdenExternaAction;
import ar.com.ospim.compras.requerimientos.action.RequerimientoCompraGuardadoToken;
import ar.com.ospim.compras.requerimientos.helper.ConciliacionOrdenExterna;
import ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraOrdenHelper;
import com.liferay.portal.model.Role;
import com.liferay.portal.model.User;
import com.liferay.portal.model.impl.RoleImpl;
import com.liferay.portal.model.impl.UserImpl;
import com.liferay.portal.theme.ThemeDisplay;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.portlet.ActionRequest;
import javax.portlet.ActionResponse;
import javax.portlet.PortletRequest;
import javax.portlet.PortletSession;
import javax.portlet.RenderRequest;

/** Action, seleccion, permisos y token reales. El Helper simula expedientes y cambio de original. */
public class ComprasOrdenExternaLoteTest {
    private static class Modelo extends RequerimientoCompraOrdenHelper {
        final Set<Integer> emitidas = new HashSet<Integer>();
        boolean originalCambio = true;
        int escrituras;
        boolean retirada;
        Map<String,String> preparada = new HashMap<String,String>();

        Modelo() {
            preparada.put("id_preparacion","17");
            preparada.put("numero_externo","33");
            preparada.put("estado_preparacion","PENDIENTE");
        }
        public Map<String,String> referenciaOrdenExterna(int numero) { return null; }
        public Map<String,String> preparacionOrdenExterna(int id) { return id == 77 && !retirada ? preparada : null; }
        public Map<String,String> preparacionPorNumero(int numero) { return numero == 33 && !retirada ? preparada : null; }
        public List<Map<String,String>> historialPreparacionesOrdenExterna(int numero) {
            return numero == 33 ? java.util.Collections.singletonList(preparada) : java.util.Collections.<Map<String,String>>emptyList();
        }
        public ConciliacionOrdenExterna retomarPreparacionOrdenExterna(int req, long id) {
            comprobar(req == 77 && id == 17L);
            return ConciliacionOrdenExterna.leer("33\t77\t66\t\t\tProducto\tProveedor\t30111111111\t\t\t\t4/10/2026",
                    "33\t123\tProducto\t1\t12\t12\t66-1").get(0);
        }
        public void retirarPreparacionOrdenExterna(int req, long id, String usuario, String motivo) {
            comprobar(req == 77 && id == 17L && "usuario_prueba".equals(usuario) && "Original equivocado".equals(motivo));
            retirada = true;
            preparada.put("estado_preparacion","RETIRADA");
        }

        public String conciliarExterna(ConciliacionOrdenExterna fila, String usuario, boolean aplicar, ThemeDisplay tema) {
            if (emitidas.contains(Integer.valueOf(fila.numero))) return "Ya registrada";
            if (!aplicar) { fila.aplicable = true; return "Apta"; }
            if (originalCambio && fila.numero == 22) throw new IllegalArgumentException("Cambio el original.");
            emitidas.add(Integer.valueOf(fila.numero));
            escrituras++;
            return "Registrada";
        }
    }

    private static class Accion extends ConciliarOrdenExternaAction {
        final Modelo modelo = new Modelo();
        String rol = "rol_abm_prueba";
        protected RequerimientoCompraOrdenHelper obtenerHelper() { return modelo; }
        protected User obtenerUsuario(PortletRequest p) {
            final Role r = new RoleImpl();
            r.setName(rol);
            return new UserImpl() {
                public List<Role> getRoles() { return Arrays.asList(new Role[] { r }); }
                public long getUserId() { return 30L; }
                public String getScreenName() { return "usuario_prueba"; }
            };
        }
    }

    private static class Peticion implements InvocationHandler {
        final Map<String, Object> atributos = new HashMap<String, Object>();
        final Map<String, Object> sesion = new HashMap<String, Object>();
        final Map<String, String> parametros = new HashMap<String, String>();
        final ActionRequest req = (ActionRequest) proxy(ActionRequest.class);
        final ActionResponse res = (ActionResponse) proxy(ActionResponse.class);
        final PortletSession ps = (PortletSession) proxy(PortletSession.class);
        String[] seleccion;

        private Object proxy(Class tipo) {
            return Proxy.newProxyInstance(getClass().getClassLoader(), new Class[] {tipo}, this);
        }
        void token() {
            RequerimientoCompraGuardadoToken.publicar((RenderRequest) proxy(RenderRequest.class));
            parametros.put("compras_save_token", (String) atributos.get("COMPRAS_SAVE_TOKEN"));
        }
        public Object invoke(Object p, Method m, Object[] args) {
            String nombre = m.getName();
            Map<String,Object> store = p instanceof PortletSession ? sesion : atributos;
            if ("getMethod".equals(nombre)) return "POST";
            if ("getPortletSession".equals(nombre)) return ps;
            if ("setAttribute".equals(nombre)) { store.put((String)args[0],args[1]); return null; }
            if ("getAttribute".equals(nombre)) return store.get(args[0]);
            if ("removeAttribute".equals(nombre)) { store.remove(args[0]); return null; }
            if ("getParameter".equals(nombre)) return parametros.get(args[0]);
            if ("getParameterValues".equals(nombre) && "orden_seleccionada".equals(args[0])) return seleccion;
            if (m.getReturnType() == Boolean.TYPE) return Boolean.FALSE;
            if (m.getReturnType() == Integer.TYPE) return Integer.valueOf(0);
            if (m.getReturnType() == Long.TYPE) return Long.valueOf(0L);
            return null;
        }
    }

    private static void comprobar(boolean valor) { if (!valor) throw new AssertionError("Resultado inesperado del lote."); }

    public static void main(String[] args) throws Exception {
        ComprasFuenteDatosFixture datos = new ComprasFuenteDatosFixture();
        datos.cargarConfiguracionPrueba();
        datos.instalar();
        Accion accion = new Accion();
        Peticion p = new Peticion();
        String seguimiento = "11\t44\t66\t\t\tProducto\tProveedor\t30111111111\t\t\t\t4/10/2026";
        String original = "11\t123\tProducto\t1\t12\t12\t66-1";
        p.parametros.put("seguimiento", seguimiento + "\n" + seguimiento.replaceFirst("11", "22").replace("44", "55"));
        p.parametros.put("originales", original + "\n" + original.replaceFirst("11", "22"));
        ConciliarOrdenExternaAction.Lote lote = consultar(accion, p);
        comprobar(lote.filas.size() == 2 && lote.filas.get(0).aplicable && lote.filas.get(1).aplicable);
        p.parametros.put("cmd", "registrar");
        p.parametros.put("original_verificado", "1");
        p.parametros.put("lote", lote.token);
        p.seleccion = new String[] {"11","22"};
        p.token();
        accion.processAction(null,null,null,p.req,p.res);
        comprobar(accion.modelo.escrituras == 1 && "Cambio el original.".equals(lote.filas.get(1).resultado));
        accion.processAction(null,null,null,p.req,p.res);
        comprobar(accion.modelo.escrituras == 1 && p.atributos.get("errorOrdenesExternas") != null);
        accion.modelo.originalCambio = false;
        lote = consultar(accion, p);
        comprobar(!lote.filas.get(0).aplicable && lote.filas.get(1).aplicable);
        p.parametros.put("cmd", "registrar");
        p.parametros.put("lote", lote.token);
        p.seleccion = new String[] {"22"};
        p.token();
        accion.processAction(null,null,null,p.req,p.res);
        comprobar(accion.modelo.escrituras == 2 && accion.modelo.emitidas.size() == 2);
        p.parametros.put("cmd","buscar");
        p.parametros.put("numero_externo","33");
        p.atributos.clear();
        p.token();
        accion.processAction(null,null,null,p.req,p.res);
        comprobar(p.atributos.get("preparacionOrdenExterna") != null);
        p.parametros.put("cmd","retomar");
        p.parametros.put("id_requerimiento_compra","77");
        p.parametros.put("id_preparacion","17");
        p.parametros.remove("seguimiento");
        p.parametros.remove("originales");
        p.atributos.clear();
        p.token();
        accion.processAction(null,null,null,p.req,p.res);
        ConciliarOrdenExternaAction.Lote retomado = (ConciliarOrdenExternaAction.Lote)p.atributos.get("loteOrdenesExternas");
        comprobar(retomado != null && retomado.filas.size() == 1 && retomado.filas.get(0).numero == 33);
        p.parametros.put("cmd","retirar");
        p.parametros.put("motivo_retiro","Original equivocado");
        p.atributos.clear();
        p.token();
        accion.processAction(null,null,null,p.req,p.res);
        comprobar(accion.modelo.retirada && p.atributos.get("preparacionOrdenExterna") == null
                && p.atributos.get("historialPreparacionesOrdenExterna") != null && p.atributos.get("errorOrdenesExternas") == null);
        accion.rol = "rol_view_prueba";
        p.parametros.put("cmd","consultar");
        p.atributos.clear();
        p.token();
        accion.processAction(null,null,null,p.req,p.res);
        comprobar(p.atributos.get("errorOrdenesExternas") != null && p.atributos.get("loteOrdenesExternas") == null);
        System.out.println("CONCILIACION_OC_ACTION_OK consulta, registro parcial, fuente cambiada, doble envio, reanudacion y rol.");
    }

    private static ConciliarOrdenExternaAction.Lote consultar(Accion accion, Peticion p) throws Exception {
        p.atributos.clear();
        p.parametros.put("cmd","consultar");
        p.token();
        accion.processAction(null,null,null,p.req,p.res);
        ConciliarOrdenExternaAction.Lote lote = (ConciliarOrdenExternaAction.Lote) p.atributos.get("loteOrdenesExternas");
        if (lote == null) throw new AssertionError("Vista previa ausente: " + p.atributos.get("errorOrdenesExternas"));
        return lote;
    }
}
