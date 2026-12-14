import ar.com.ospim.compras.requerimientos.action.RectificacionCompraPopup;
import ar.com.ospim.compras.requerimientos.action.RequerimientoCompraGuardadoToken;
import ar.com.ospim.compras.requerimientos.action.ValidacionCompraException;
import com.liferay.portal.theme.ThemeDisplay;
import com.liferay.portal.util.WebKeys;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.security.Permission;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.portlet.ActionRequest;
import javax.portlet.ActionResponse;
import javax.portlet.PortletSession;
import javax.portlet.RenderRequest;

/** Transporte real; request/response/session simulados. No consulta DB ni envia correo. */
public class ComprasRectificacionPopupTest {
    private static int controles;
    private static final class Tema extends ThemeDisplay {
        long usuario = 71;
        long sitio = 17;
        public long getUserId() { return usuario; }
        public long getCompanyId() { return 1; }
        public long getScopeGroupId() { return sitio; }
        public boolean isSignedIn() { return true; }
    }
    private static final class Contexto implements InvocationHandler {
        final Map<String,String> parametros = new HashMap<String,String>();
        final Map<String,String> respuesta = new HashMap<String,String>();
        final Map<String,Object> atributos = new HashMap<String,Object>();
        final Map<String,Object> sesion;
        Tema tema = new Tema();
        Contexto(Map<String,Object> sesion) {
            this.sesion = sesion;
            atributos.put(WebKeys.THEME_DISPLAY, tema);
            parametros.put("id_requerimiento_compra", "120");
            parametros.put("rectificacion_popup", "1");parametros.put("rectificacion_peticion", "prueba_1");
        }
        Object proxy(Class tipo) { return Proxy.newProxyInstance(tipo.getClassLoader(), new Class[] {tipo}, this); }
        public Object invoke(Object p, Method m, Object[] a) {
            String n = m.getName();
            if (n.equals("getPortletSession")) return proxy(PortletSession.class);
            if (n.equals("getParameter")) return parametros.get(a[0]);
            if (n.equals("getParameterValues")) { String v=parametros.get(a[0]);return v==null ? null : new String[]{v}; }
            Map<String,Object> datos = p instanceof PortletSession ? sesion : atributos;
            if (n.equals("getAttribute")) return datos.get(a[0]);
            if (n.equals("removeAttribute")) { datos.remove(a[0]);return null; }
            if (n.equals("setAttribute")) { datos.put((String)a[0],a[1]);return null; }
            if (n.equals("setRenderParameter")) { respuesta.put((String)a[0],(String)a[1]);return null; }
            if (n.equals("getMethod")) return "POST";
            if (m.getReturnType().equals(Boolean.TYPE)) return Boolean.FALSE;
            if (m.getReturnType().equals(Integer.TYPE)) return Integer.valueOf(0);
            if (m.getReturnType().equals(Long.TYPE)) return Long.valueOf(0);
            return null;
        }
        void registrar(String operacion, String resultado) throws Exception {
            RectificacionCompraPopup.registrar((ActionRequest)proxy(ActionRequest.class),
                    (ActionResponse)proxy(ActionResponse.class), operacion, resultado, "Motivo conservado");
        }
        Map recibo(String operacion) {
            atributos.remove("compras.rectificacion.recibo");
            RectificacionCompraPopup.publicar((RenderRequest)proxy(RenderRequest.class), operacion);
            return (Map)atributos.get("compras.rectificacion.recibo");
        }
    }
    private static void comprobar(boolean valor, String nombre) {
        if (!valor) throw new AssertionError(nombre);
        controles++;System.out.println("OK " + nombre);
    }
    private static void probarTokenAdjuntos() throws Exception {
        String revision = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        Contexto c = new Contexto(new HashMap<String,Object>());
        Method emitir = RequerimientoCompraGuardadoToken.class.getDeclaredMethod("emitirRectificacionAdjuntos",
                javax.portlet.PortletRequest.class, Integer.TYPE, String.class);
        Method consumir = RequerimientoCompraGuardadoToken.class.getDeclaredMethod("consumirRectificacionAdjuntos",
                ActionRequest.class, String.class, Integer.TYPE, String.class);
        emitir.setAccessible(true);
        consumir.setAccessible(true);
        String token = (String)emitir.invoke(null, c.proxy(RenderRequest.class), Integer.valueOf(128), revision);
        ActionRequest post = (ActionRequest)c.proxy(ActionRequest.class);
        exigirRechazoToken(consumir, post, token, 129, revision, "otro requerimiento");
        exigirRechazoToken(consumir, post, token, 128, revision.substring(1) + "a", "otra revision");
        consumir.invoke(null, post, token, Integer.valueOf(128), revision);
        exigirRechazoToken(consumir, post, token, 128, revision, "reenvio consumido");
    }

    private static void exigirRechazoToken(Method consumir, ActionRequest post, String token, int id,
            String revision, String caso) throws Exception {
        try {
            consumir.invoke(null, post, token, Integer.valueOf(id), revision);
        } catch (java.lang.reflect.InvocationTargetException fallo) {
            if (!(fallo.getCause() instanceof ValidacionCompraException)) throw fallo;
            comprobar(true, "token de adjuntos rechazado por " + caso);
            return;
        }
        throw new AssertionError("Se acepto el token de adjuntos para " + caso);
    }

    public static void main(String[] args) throws Exception {
        System.setSecurityManager(new SecurityManager() {
            public void checkPermission(Permission p) { }
            public void checkConnect(String host, int port) { throw new SecurityException("Prueba sin red"); }
        });
        probarTokenAdjuntos();
        for (String op : new String[]{"ADJUDICACION","PRODUCTOS","RP","EMPRESA","ADJUNTOS"}) {
            Contexto c=new Contexto(new HashMap<String,Object>());
            c.registrar(op,"revision");
            comprobar("revision".equals(c.recibo(op).get("estado")),op+" devuelve revision correlacionada");
            comprobar(c.respuesta.get("rectificacion_peticion").equals("prueba_1"),op+" conserva correlacion");
            c.registrar(op,"confirmado");
            comprobar("confirmado".equals(c.recibo(op).get("estado")),op+" confirma desde servidor");
            comprobar(c.recibo(op)!=null,op+" permite consultar tras perder la respuesta");
            c.registrar(op,"error");
            comprobar("confirmado".equals(c.recibo(op).get("estado")),op+" no degrada confirmacion ante reenvio");
            comprobar(c.recibo("OTRA")==null,op+" rechaza otra operacion");
            c.parametros.put("id_requerimiento_compra","121");comprobar(c.recibo(op)==null,op+" rechaza otro requerimiento");
            c.parametros.put("id_requerimiento_compra","120");
            c.tema.sitio=18;comprobar(c.recibo(op)==null,op+" rechaza otro sitio");c.tema.sitio=17;
            c.tema.usuario=72;comprobar(c.recibo(op)==null,op+" rechaza otro usuario");c.tema.usuario=71;
            Contexto otra=new Contexto(new HashMap<String,Object>());comprobar(otra.recibo(op)==null,op+" rechaza otra sesion");
        }
        Contexto c=new Contexto(new HashMap<String,Object>());
        c.parametros.put("rectificacion_resultado","confirmado");
        comprobar(c.recibo("RP")==null,"un parametro del cliente no acredita guardado");
        c.atributos.put("transcripcionEmpresa",new LinkedHashMap<String,String>());
        c.atributos.put("errorEmpresa","Precio invalido");c.registrar("EMPRESA","error");
        c.atributos.remove("errorEmpresa");c.atributos.remove("transcripcionEmpresa");c.recibo("EMPRESA");
        comprobar("Precio invalido".equals(c.atributos.get("errorEmpresa")),"restaura validacion de empresa");
        comprobar(c.atributos.get("transcripcionEmpresa") instanceof Map,"conserva transcripcion en el render");
        c.parametros.put("rectificacion_peticion","incierta");c.registrar("RP","incierto");
        comprobar("incierto".equals(c.recibo("RP").get("estado")),"un fallo no se presenta como exito");
        c.parametros.put("rectificacion_peticion","<invalido>");c.registrar("RP","confirmado");
        comprobar(c.recibo("RP")==null,"rechaza correlacion invalida");
        for(int i=0;i<25;i++) {c.parametros.put("rectificacion_peticion","p_"+i);c.registrar("RP","revision");}
        comprobar(((Map)c.sesion.get("compras.rectificacion.popup")).size()==20,"limita recibos por sesion");
        c.parametros.put("rectificacion_peticion","p_0");comprobar(c.recibo("RP")==null,"descarta recibo mas antiguo");
        c.parametros.put("rectificacion_peticion","p_24");Map recibo=c.recibo("RP");recibo.put("fecha",Long.valueOf(0));
        comprobar(c.recibo("RP")==null,"no acepta recibo vencido");
        Contexto normal=new Contexto(new HashMap<String,Object>());normal.parametros.remove("rectificacion_popup");normal.registrar("RP","revision");
        comprobar(normal.respuesta.isEmpty() && normal.sesion.isEmpty(),"no altera flujo fuera del popup");
        System.out.println("RECTIFICACION_POPUP_JAVA_OK controles="+controles);
    }
}
