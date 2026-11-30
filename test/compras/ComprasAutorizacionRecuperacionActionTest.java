import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.action.CambiarEstadoRequerimientoCompraAction;
import ar.com.ospim.compras.requerimientos.action.RequerimientoCompraGuardadoToken;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.service.BusquedaRequerimientoCompraServiceUtil;
import ar.com.ospim.compras.requerimientos.helper.EditarRequerimientoCompraHelper;
import ar.com.ospim.compras.requerimientos.helper.NotificarAutorizacionCompraHelper;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.kernel.portlet.LiferayWindowState;
import com.liferay.portal.kernel.servlet.SessionMessages;
import com.liferay.portal.kernel.util.Html;
import com.liferay.portal.kernel.util.HtmlUtil;
import com.liferay.portal.struts.ActionConstants;
import com.liferay.portal.util.HtmlImpl;
import java.io.ByteArrayOutputStream;
import javax.portlet.WindowState;
import javax.servlet.ServletOutputStream;
import javax.servlet.http.HttpServletResponse;
import com.liferay.portal.model.Role;
import com.liferay.portal.model.User;
import com.liferay.portal.model.impl.RoleImpl;
import com.liferay.portal.model.impl.UserImpl;
import com.liferay.portal.util.Portal;
import com.liferay.portal.util.PortalUtil;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.portlet.ActionRequest;
import javax.portlet.ActionResponse;
import javax.portlet.PortletRequest;
import javax.portlet.PortletSession;
import javax.portlet.RenderRequest;

/** Adapta ComprasComparativaRecuperacionActionTest y el proxy Portal de ComprasReclamoPrestacionalNavegacionTest. */
public class ComprasAutorizacionRecuperacionActionTest {
    private static int checks;
    private static int lecturasRequerimiento;
    private static User usuario;

    public static void main(String[] args) throws Exception {
        Portal anterior = PortalUtil.getPortal();
        Html htmlAnterior = HtmlUtil.getHtml();
        new HtmlUtil().setHtml(new HtmlImpl());
        Field campo = BusquedaRequerimientoCompraServiceUtil.class.getDeclaredField("instance");
        campo.setAccessible(true);
        Object consultasAnteriores = campo.get(null);
        Logger logger = Logger.getLogger(CambiarEstadoRequerimientoCompraAction.class.getName());
        Level nivelAnterior = logger.getLevel();
        logger.setLevel(Level.OFF);
        campo.set(null, new Lecturas());
        new PortalUtil().setPortal((Portal) Proxy.newProxyInstance(Portal.class.getClassLoader(),
                new Class[] {Portal.class}, new InvocationHandler() {
                    public Object invoke(Object objeto, Method metodo, Object[] args) {
                        if ("getUser".equals(metodo.getName())) return usuario;
                        if ("getHttpServletResponse".equals(metodo.getName())) {
                            Peticion p = (Peticion) Proxy.getInvocationHandler(args[0]);
                            return Proxy.newProxyInstance(getClass().getClassLoader(), new Class[] {HttpServletResponse.class}, p);
                        }
                        if ("getCompanyId".equals(metodo.getName())) return Long.valueOf(1L);
                        if ("getPortletNamespace".equals(metodo.getName())) return "_autorizacion_prueba_";
                        throw new AssertionError("Frontera Portal inesperada: " + metodo.getName());
                    }
                }));
        try {
            comandos(); permisos(); tokens(); confirmacion(); reciboAutorizar();
            usuario = usuario("AUTORIZAR_COMPRAS");
            ComprasCorreccionJavaTransaccionTest.verificarReenvioAutorizar(new ComprasCorreccionJavaTransaccionTest.PostAutorizar() {
                public String enviar(int id) throws Exception {
                    Peticion p = peticionAutorizacion();
                    p.parametros.put("id_requerimiento_compra", String.valueOf(id));
                    return procesarRecibo(new CambiarEstadoRequerimientoCompraAction(), p);
                }
            });
            comprobar("ninguna lectura de requerimiento ni acceso al helper", lecturasRequerimiento == 0);
            rechazosReciboAviso();
            rechazoDePreparacion(campo);
            envioYReintentoPorLaAccion();
            System.out.println("COMPRAS_AUTORIZACION_RECUPERACION_ACTION_OK checks=" + checks);
            System.out.println("Action, permisos, helper y transacciones de autorizacion reales; JDBC simulado, sin BD ni SMTP.");
        } finally {
            new PortalUtil().setPortal(anterior);
            new HtmlUtil().setHtml(htmlAnterior);
            campo.set(null, consultasAnteriores);
            logger.setLevel(nivelAnterior);
        }
    }

    private static Peticion peticionAviso(boolean reintento) {
        Peticion p = new Peticion();
        p.ventana = LiferayWindowState.EXCLUSIVE;
        p.parametros.put("id_requerimiento_compra", "1376");
        p.parametros.put("compras_operacion_aviso", reintento ? "reintentar_aviso" : "enviar_a_autorizar");
        if (reintento) {
            p.parametros.put("reintentar_autorizacion", "true");
            p.parametros.put("confirmar_reintento_autorizacion", "SI");
        } else {
            p.parametros.put("estado_nuevo", "6");
        }
        token(p);
        return p;
    }

    private static void envioYReintentoPorLaAccion() throws Exception {
        ComprasAutorizacionEmailTest.Fronteras fronteras = new ComprasAutorizacionEmailTest.Fronteras();
        usuario = usuario("COTIZAR_COMPRAS");
        try {
            for (int caso = 0; caso < 4; caso++) {
                boolean reintento = caso == 1;
                final ComprasAutorizacionEmailTest.Fixture notificacion = new ComprasAutorizacionEmailTest.Fixture();
                if (reintento) {
                    notificacion.estadoPersistido = 6;
                    notificacion.requerimiento.setEstado(6);
                } else if (caso == 0) {
                    notificacion.requerimiento.setIdSector(Integer.valueOf(2));
                    notificacion.casoJdbc = 0;
                } else if (caso == 2) {
                    notificacion.fallaSmtp = true;
                } else {
                    notificacion.confirmacionCommitPerdida = true;
                }
                CambiarEstadoRequerimientoCompraAction action = new CambiarEstadoRequerimientoCompraAction() {
                    protected NotificarAutorizacionCompraHelper obtenerNotificacionHelper() { return notificacion; }
                };
                Peticion p = peticionAviso(reintento);
                p.atributos.put(WebKeys.THEME_DISPLAY, ComprasAutorizacionEmailTest.contexto());
                String recibo = procesarRecibo(action, p);
                if (caso < 2) {
                    comprobar("exito confirmado por POST", recibo.indexOf("data-compras-guardado=\"true\"") >= 0
                            && recibo.indexOf("data-compras-error=\"false\"") >= 0
                            && recibo.indexOf("El servidor SMTP acepto el aviso") >= 0);
                    comprobar("estado y correo confirmados", notificacion.estadoPersistido == 6 && notificacion.envios == 1
                            && "ENVIADO".equals(notificacion.reservaEstado) && "ACEPTADO".equals(notificacion.reservaResultado));
                    comprobar("aceptacion SMTP registrada en el portal", SessionMessages.contains((PortletRequest) p.proxy(),
                            "correo-autorizacion-compra-confirmado"));
                    comprobar("solo el envio inicial informa cambio de estado", !reintento == SessionMessages.contains(
                            (PortletRequest) p.proxy(), "estado-requerimiento-compra-actualizado"));
                } else {
                    comprobar("incertidumbre nunca confirma", recibo.indexOf("data-compras-guardado=\"false\"") >= 0
                            && recibo.indexOf("data-compras-error=\"true\"") >= 0);
                    comprobar("muestra motivo de SMTP o commit", recibo.indexOf(caso == 2
                            ? "resultado SMTP" : "No se pudo confirmar el pase") >= 0);
                    comprobar("incertidumbre no renueva token", recibo.indexOf("data-compras-reintento-seguro=\"false\"") >= 0
                            && recibo.indexOf("type=\"hidden\"") < 0);
                }
                p.salida.reset();
                recibo = procesarRecibo(action, p);
                comprobar("el mismo POST queda consumido", recibo.indexOf("data-compras-error=\"true\"") >= 0
                        && notificacion.envios == (caso == 3 ? 0 : 1));
            }
        } finally {
            fronteras.close();
        }
    }

    private static void rechazosReciboAviso() throws Exception {
        usuario = usuario("COTIZAR_COMPRAS");
        String[][] cambios = {
            {"compras_operacion_aviso", "otra"}, {"estado_nuevo", "7"},
            {"reintentar_autorizacion", "true"}, {"compras_respuesta_autorizacion", "true"},
            {"id_requerimiento_compra", "0"}, {"reintentar_notificaciones", "true"},
            {"compras_save_token", "token-ajeno"}
        };
        CambiarEstadoRequerimientoCompraAction action = new CambiarEstadoRequerimientoCompraAction();
        for (int i = 0; i < cambios.length; i++) {
            Peticion p = peticionAviso(false);
            p.parametros.put(cambios[i][0], cambios[i][1]);
            comprobar("mezcla o token invalido rechazados " + i,
                    procesarRecibo(action, p).indexOf("data-compras-error=\"true\"") >= 0);
        }
        Peticion p = peticionAviso(true);
        p.parametros.put("confirmar_reintento_autorizacion", "NO");
        comprobar("reintento exige confirmacion", procesarRecibo(action, p).indexOf("Debe verificar el envio anterior") >= 0);
        p = peticionAviso(true);
        p.parametros.put("estado_nuevo", "7");
        comprobar("reintento no autoriza", procesarRecibo(action, p).indexOf("no admite cambio de estado") >= 0);
        p = peticionAviso(false);
        p.ventana = WindowState.NORMAL;
        comprobar("ventana exclusiva requerida", procesarRecibo(action, p).indexOf("no es valida") >= 0);
        usuario = usuario("AUTORIZAR_COMPRAS");
        comprobar("autorizador sin rol cotizar no envia", procesarRecibo(action, peticionAviso(false))
                .indexOf("No posee permisos para cotizar") >= 0);
        comprobar("contratos invalidados antes de consultar", lecturasRequerimiento == 0);
    }

    private static void rechazoDePreparacion(Field consultas) throws Exception {
        consultas.set(null, new ConfiguracionComprasDatosFixture() {
            public RequerimientoCompra getRequerimientoCompra(int id) {
                lecturasRequerimiento++;
                return null;
            }
        });
        usuario = usuario("COTIZAR_COMPRAS");
        Peticion p = new Peticion();
        p.parametros.put("id_requerimiento_compra", "1458");
        p.parametros.put("estado_nuevo", "6");
        token(p);
        new CambiarEstadoRequerimientoCompraAction().processAction(null, null, null, (ActionRequest) p.proxy(),
                (ActionResponse) Proxy.newProxyInstance(ActionResponse.class.getClassLoader(),
                        new Class[] {ActionResponse.class}, p));
        comprobar("entro a la preparacion del aviso", lecturasRequerimiento > 0);
        comprobar("preparacion rechazada conserva la ficha", "/compras/ver_requerimiento".equals(p.render.get("struts_action"))
                && "1458".equals(p.render.get("id_requerimiento_compra")));
        comprobar("rechazo previo permite corregir con token renovado", "true".equals(p.render.get("compras_reintento_seguro"))
                && "true".equals(p.render.get("compras_error")) && "false".equals(p.render.get("compras_guardado")));
        comprobar("el operador recibe el motivo del rechazo", String.valueOf(p.atributos.get(WebKeysCompras.ERROR_PARA_ALERT))
                .indexOf("El requerimiento ya no esta disponible") >= 0);
        comprobar("sin confirmacion de estado ni de correo", !SessionMessages.contains((PortletRequest) p.proxy(),
                "estado-requerimiento-compra-actualizado") && !SessionMessages.contains((PortletRequest) p.proxy(),
                "correo-autorizacion-compra-confirmado"));

        Peticion exclusiva = peticionAviso(false);
        String inicial = exclusiva.parametros.get(RequerimientoCompraGuardadoToken.PARAMETRO);
        String recibo = procesarRecibo(new CambiarEstadoRequerimientoCompraAction(), exclusiva);
        comprobar("rechazo previo identificado con motivo", recibo.indexOf("El requerimiento ya no esta disponible") >= 0
                && recibo.indexOf("data-compras-reintento-seguro=\"true\"") >= 0);
        java.util.regex.Matcher campoToken = java.util.regex.Pattern.compile(
                "name=\"_autorizacion_prueba_compras_save_token\" value=\"([^\"]+)\"").matcher(recibo);
        comprobar("incluye token nuevo del mismo portlet", campoToken.find() && !inicial.equals(campoToken.group(1)));
        RequerimientoCompraGuardadoToken.consumir((ActionRequest) exclusiva.proxy(), campoToken.group(1));
    }

    private static void reciboAutorizar() throws Exception {
        final int[] cambios = {0};
        CambiarEstadoRequerimientoCompraAction action = new CambiarEstadoRequerimientoCompraAction();
        Field helper = CambiarEstadoRequerimientoCompraAction.class.getDeclaredField("requerimientoHelper");
        helper.setAccessible(true);
        helper.set(action, new EditarRequerimientoCompraHelper() {
            public void cambiarEstado(int id, int estado, String operador) throws Exception {
                comprobar("transicion del mismo requerimiento y usuario",
                        id == 1458 && estado == 7 && usuario.getScreenName().equals(operador));
                cambios[0]++;
                if (cambios[0] > 1) throw new Exception("El RP \"vinculado\" <ya autorizado>.");
            }
        });
        usuario = usuario("AUTORIZAR_COMPRAS");
        Peticion p = peticionAutorizacion();
        // Abrir vistas auxiliares modifica datos de sesion de pantalla. El recibo se asocia al POST.
        p.sesion.put("COMPRAS_SAVE_TOKEN", "token-editor-otra-vista");
        String recibo = procesarRecibo(action, p);
        comprobar("confirma tras el cambio de estado", recibo.indexOf("data-compras-guardado=\"true\"") >= 0 && cambios[0] == 1);
        p = peticionAutorizacion();
        recibo = procesarRecibo(action, p);
        comprobar("rechazo de la transicion concurrente no confirma", recibo.indexOf("data-compras-guardado=\"false\"") >= 0);
        comprobar("conserva y escapa el motivo original", recibo.indexOf("&#034;vinculado&#034; &lt;ya autorizado&gt;") >= 0);
        usuario = usuario("VIEW_COMPRAS");
        recibo = procesarRecibo(action, peticionAutorizacion());
        comprobar("comprueba el rol antes del cambio", recibo.indexOf("No posee permisos para autorizar") >= 0 && cambios[0] == 2);
        usuario = usuario("AUTORIZAR_COMPRAS");
        String[] mezclas = {"reintentar_autorizacion", "reintentar_notificaciones", "estado_nuevo", "id_requerimiento_compra"};
        String[] valores = {"true", "true", "6", "0"};
        for (int i = 0; i < mezclas.length; i++) {
            p = peticionAutorizacion(); p.parametros.put(mezclas[i], valores[i]);
            recibo = procesarRecibo(action, p);
            comprobar("rechaza combinacion " + mezclas[i], recibo.indexOf("no es valida") >= 0 && cambios[0] == 2);
        }
        p = peticionAutorizacion(); p.ventana = WindowState.NORMAL;
        recibo = procesarRecibo(action, p);
        comprobar("el recibo requiere peticion exclusiva", recibo.indexOf("no es valida") >= 0 && cambios[0] == 2);
    }

    private static Peticion peticionAutorizacion() {
        Peticion p = new Peticion();
        p.ventana = LiferayWindowState.EXCLUSIVE;
        p.parametros.put("compras_respuesta_autorizacion", "true");
        p.parametros.put("id_requerimiento_compra", "1458");
        p.parametros.put("estado_nuevo", "7");
        return p;
    }

    private static String procesarRecibo(CambiarEstadoRequerimientoCompraAction action, Peticion p) throws Exception {
        action.processAction(null, null, null, (ActionRequest) p.proxy(), (ActionResponse) Proxy.newProxyInstance(
                ActionResponse.class.getClassLoader(), new Class[] {ActionResponse.class}, p));
        String recibo = p.salida.toString("UTF-8");
        comprobar("respuesta HTML UTF8 sin cache", "text/html; charset=UTF-8".equals(p.tipo) && "no-store".equals(p.cache));
        comprobar("respuesta identificada por portlet, operacion e id",
                recibo.indexOf("id=\"_autorizacion_prueba_respuestaOperacionCompra\"") >= 0
                && recibo.indexOf("data-compras-operacion=\"" + (p.parametros.containsKey("compras_operacion_aviso")
                        ? p.parametros.get("compras_operacion_aviso") : "autorizar") + "\"") >= 0
                && recibo.indexOf("data-compras-id=\"" + p.parametros.get("id_requerimiento_compra") + "\"") >= 0);
        comprobar("el recibo no necesita un render de la ficha", p.render.isEmpty() && p.atributos.containsValue(ActionConstants.COMMON_NULL));
        return recibo;
    }

    private static void comandos() throws Exception {
        usuario = usuario("COTIZAR_COMPRAS");
        Peticion p = peticion(); token(p); p.parametros.put("estado_nuevo", "6");
        rechazar(p, "operaciones incompatibles", "mezcla con estado");
        RequerimientoCompraGuardadoToken.consumir((ActionRequest) p.proxy(),
                p.parametros.get(RequerimientoCompraGuardadoToken.PARAMETRO));
        p = peticion(); token(p); p.parametros.put("reintentar_notificaciones", "true");
        rechazar(p, "operaciones incompatibles", "mezcla con notificacion a prestadores");
    }

    private static void permisos() throws Exception {
        String[] denegados = {"VIEW_COMPRAS", "AUTORIZAR_COMPRAS", "ABM_COMPRAS", "COTIZAR_COMPRAS_OTRO", ""};
        for (int i = 0; i < denegados.length; i++) {
            usuario = usuario(denegados[i]); Peticion p = peticion(); token(p);
            rechazar(p, "No posee permisos para cotizar", "rol no autorizado " + i);
            RequerimientoCompraGuardadoToken.consumir((ActionRequest) p.proxy(),
                    p.parametros.get(RequerimientoCompraGuardadoToken.PARAMETRO));
        }
        usuario = null;
        rechazar(peticion(), "No posee permisos para cotizar", "sin usuario autenticado");
    }

    private static void tokens() throws Exception {
        usuario = usuario("COTIZAR_COMPRAS");
        rechazar(peticion(), "No se proces", "token ausente");
        Peticion p = peticion(); p.parametros.put(RequerimientoCompraGuardadoToken.PARAMETRO, "desconocido");
        rechazar(p, "No se proces", "token desconocido");
        Peticion otraSesion = peticion(); token(otraSesion); p = peticion();
        p.parametros.put(RequerimientoCompraGuardadoToken.PARAMETRO,
                otraSesion.parametros.get(RequerimientoCompraGuardadoToken.PARAMETRO));
        rechazar(p, "No se proces", "token de otra sesion");
        p = peticion(); token(p);
        RequerimientoCompraGuardadoToken.consumir((ActionRequest) p.proxy(),
                p.parametros.get(RequerimientoCompraGuardadoToken.PARAMETRO));
        rechazar(p, "No se proces", "token ya consumido");
    }

    private static void confirmacion() throws Exception {
        usuario = usuario("COTIZAR_COMPRAS");
        String[] valores = {null, "", "NO", "true"};
        for (int i = 0; i < valores.length; i++) {
            Peticion p = peticion(); token(p);
            if (valores[i] == null) p.parametros.remove("confirmar_reintento_autorizacion");
            else p.parametros.put("confirmar_reintento_autorizacion", valores[i]);
            rechazar(p, "Debe verificar el envio anterior", "confirmacion invalida " + i);
            p.parametros.put("confirmar_reintento_autorizacion", "SI");
            rechazar(p, "No se proces", "confirmacion fallida consume token " + i);
        }
    }

    private static void rechazar(Peticion p, String mensaje, String caso) throws Exception {
        new CambiarEstadoRequerimientoCompraAction().processAction(null, null, null,
                (ActionRequest) p.proxy(),
                (ActionResponse) Proxy.newProxyInstance(ActionResponse.class.getClassLoader(),
                        new Class[] {ActionResponse.class}, p));
        Object error = p.atributos.get(WebKeysCompras.ERROR_PARA_ALERT);
        comprobar(caso + " rechazo especifico", error instanceof String && ((String) error).indexOf(mensaje) >= 0);
        comprobar(caso + " no confirma operacion", "false".equals(p.render.get("compras_guardado")));
        comprobar(caso + " informa error", "true".equals(p.render.get("compras_error")));
        comprobar(caso + " exige consultar antes de repetir", "false".equals(p.render.get("compras_reintento_seguro")));
        comprobar(caso + " conserva requerimiento", "1458".equals(p.render.get("id_requerimiento_compra")));
        comprobar(caso + " conserva ruta", "/compras/ver_requerimiento".equals(p.render.get("struts_action")));
        comprobar(caso + " sin falso cambio estado", !SessionMessages.contains((PortletRequest) p.proxy(),
                "estado-requerimiento-compra-actualizado"));
        comprobar(caso + " sin falso exito SMTP", !SessionMessages.contains((PortletRequest) p.proxy(),
                "correo-autorizacion-compra-confirmado"));
        comprobar(caso + " sin lectura de datos", lecturasRequerimiento == 0);
    }

    private static Peticion peticion() {
        Peticion p = new Peticion(); p.parametros.put("id_requerimiento_compra", "1458");
        p.parametros.put("reintentar_autorizacion", "true");
        p.parametros.put("confirmar_reintento_autorizacion", "SI"); return p;
    }
    private static void token(Peticion p) {
        RequerimientoCompraGuardadoToken.publicar((RenderRequest) p.proxy());
        p.parametros.put(RequerimientoCompraGuardadoToken.PARAMETRO, (String) p.atributos.get("COMPRAS_SAVE_TOKEN"));
    }
    private static User usuario(String nombre) {
        final List<Role> roles = new ArrayList<Role>();
        if (nombre.length() > 0) { Role rol = new RoleImpl(); rol.setName(nombre); roles.add(rol); }
        return new UserImpl() {
            public List<Role> getRoles() { return roles; }
            public String getScreenName() { return "recuperacion_action_fixture"; }
        };
    }
    private static class Lecturas extends ConfiguracionComprasDatosFixture {
        public RequerimientoCompra getRequerimientoCompra(int id) throws Exception {
            lecturasRequerimiento++;
            throw new AssertionError("La Action llego al helper antes de rechazar la solicitud.");
        }
    }
    private static class Peticion implements InvocationHandler {
        WindowState ventana = WindowState.NORMAL;
        String tipo, cache;
        final ByteArrayOutputStream salida = new ByteArrayOutputStream();
        final Map<String, String> parametros = new HashMap<String, String>();
        final Map<String, String> render = new HashMap<String, String>();
        final Map<String, Object> atributos = new HashMap<String, Object>();
        final Map<String, Object> sesion = new HashMap<String, Object>();
        final PortletSession session = (PortletSession) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class[] {PortletSession.class}, this);
        Peticion() {
            // Mismo contexto de forward usado por ComprasContactoAfiliadoTokenTest.
            com.liferay.portal.model.Portlet portlet = (com.liferay.portal.model.Portlet) Proxy.newProxyInstance(
                    getClass().getClassLoader(), new Class[] {com.liferay.portal.model.Portlet.class},
                    new InvocationHandler() {
                        public Object invoke(Object objeto, Method metodo, Object[] args) {
                            if ("getRootPortletId".equals(metodo.getName()) || "getPortletId".equals(metodo.getName())) {
                                return "autorizacion_prueba";
                            }
                            return null;
                        }
                    });
            atributos.put("javax.portlet.config", new com.liferay.portlet.PortletConfigImpl(portlet, null));
        }
        Object proxy() { return Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class[] {ActionRequest.class, RenderRequest.class}, this); }
        public Object invoke(Object proxy, Method metodo, Object[] args) {
            String nombre = metodo.getName(); Map<String, Object> store = proxy instanceof PortletSession ? sesion : atributos;
            if ("getWindowState".equals(nombre)) return ventana;
            if ("getNamespace".equals(nombre)) return "_autorizacion_prueba_";
            if ("getOutputStream".equals(nombre)) return new ServletOutputStream() {
                public void write(int b) { salida.write(b); }
            };
            if ("setContentType".equals(nombre)) { tipo = (String) args[0]; return null; }
            if ("setHeader".equals(nombre) && "Cache-Control".equals(args[0])) { cache = (String) args[1]; return null; }
            if ("getPortletSession".equals(nombre)) return session;
            if ("getAttribute".equals(nombre)) return store.get(args[0]);
            if ("setAttribute".equals(nombre)) { store.put((String) args[0], args[1]); return null; }
            if ("removeAttribute".equals(nombre)) { store.remove(args[0]); return null; }
            if ("getAttributeNames".equals(nombre)) return java.util.Collections.enumeration(store.keySet());
            if ("getParameter".equals(nombre)) return parametros.get(args[0]);
            if ("getParameterValues".equals(nombre)) { String valor = parametros.get(args[0]); return valor == null ? null : new String[] {valor}; }
            if ("getParameterNames".equals(nombre)) return java.util.Collections.enumeration(parametros.keySet());
            if ("getParameterMap".equals(nombre)) { Map<String, String[]> mapa = new HashMap<String, String[]>(); for (String clave : parametros.keySet()) mapa.put(clave, new String[] {parametros.get(clave)}); return mapa; }
            if ("setRenderParameter".equals(nombre)) { render.put((String) args[0], (String) args[1]); return null; }
            if (metodo.getReturnType() == Boolean.TYPE) return Boolean.FALSE;
            if (metodo.getReturnType() == Integer.TYPE) return Integer.valueOf(0);
            if (metodo.getReturnType() == Long.TYPE) return Long.valueOf(0L);
            return null;
        }
    }
    private static void comprobar(String caso, boolean condicion) { checks++; if (!condicion) throw new AssertionError(caso); }
}
