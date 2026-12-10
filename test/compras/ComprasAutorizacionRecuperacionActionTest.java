import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.action.CambiarEstadoRequerimientoCompraAction;
import ar.com.ospim.compras.requerimientos.action.RequerimientoCompraGuardadoToken;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.service.BusquedaRequerimientoCompraServiceUtil;
import ar.com.ospim.compras.requerimientos.helper.EditarRequerimientoCompraHelper;
import ar.com.ospim.compras.requerimientos.helper.NotificarAutorizacionCompraHelper;
import ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraOrdenHelper;
import com.liferay.portal.theme.ThemeDisplay;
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

    private static void probarRevisionOcExterna() throws Exception {
        Peticion p = new Peticion();
        p.parametros.put("cmd", "confirmarPreparacionOC");
        p.parametros.put("id_requerimiento_compra", "1458");
        p.parametros.put("id_preparacion_oc", "72");
        RequerimientoCompraGuardadoToken.publicarRevisionOC((RenderRequest) p.proxy(), 1458, 72L);
        p.parametros.put(RequerimientoCompraGuardadoToken.PARAMETRO, (String) p.atributos.get("compras.tokenRevisionOC"));
        usuario = usuario("ABM_COMPRAS");
        rechazar(p, "permisos para autorizar", "ABM no confirma una OC externa");
        usuario = usuario("AUTORIZAR_COMPRAS");
        p.metodoHttp = "GET";
        rechazar(p, "requiere revisar", "se exige POST");
        p.metodoHttp = "POST";
        p.parametros.put("estado_nuevo", "5");
        rechazar(p, "una sola operacion", "confirmar preparacion y cambiar estado son comandos distintos");
        p.parametros.remove("estado_nuevo");
        p.parametros.put("id_preparacion_oc", "73");
        rechazar(p, "No se proces", "el nonce pertenece al original revisado");
        p.parametros.put("id_preparacion_oc", "72");
        p.parametros.remove("cmd");
        rechazar(p, "una sola operacion", "enviar la revision por una entrada ordinaria no la confirma");
        p.parametros.put("cmd", "confirmarPreparacionOC");
        final int[] llamadas = {0};
        CambiarEstadoRequerimientoCompraAction action = new CambiarEstadoRequerimientoCompraAction() {
            protected RequerimientoCompraOrdenHelper obtenerOrdenHelper() {
                return new RequerimientoCompraOrdenHelper() {
                    public void confirmarPreparacionOrdenExterna(int id, long revision, String actor, ThemeDisplay tema) {
                        comprobar("remite expediente, revision y autorizador autenticado", id == 1458 && revision == 72L
                                && "recuperacion_action_fixture".equals(actor));
                        llamadas[0]++;
                    }
                };
            }
        };
        action.processAction(null, null, null, (ActionRequest) p.proxy(), (ActionResponse) Proxy.newProxyInstance(
                ActionResponse.class.getClassLoader(), new Class[] {ActionResponse.class}, p));
        comprobar("el POST confirma con el helper de OC", llamadas[0] == 1 && "true".equals(p.render.get("compras_guardado")));
        rechazar(p, "No se proces", "el mismo formulario confirmado no se puede repetir");
        token(p);
        rechazar(p, "No se proces", "un nonce de un formulario ordinario no confirma el original");
    }

    private static void probarRechazosRecuperacionBajaRp() throws Exception {
        Peticion p = new Peticion();
        p.parametros.put("cmd", "recuperar_baja_rp");
        p.parametros.put("id_requerimiento_compra", "1458");
        p.parametros.put("id_reclamo_prestacional", "404");
        p.parametros.put("estado_revisado", "4");
        usuario = usuario("VIEW_COMPRAS");
        token(p);
        rechazar(p, "permisos para reabrir", "la recuperacion de un vinculo requiere ABM");
        RequerimientoCompraGuardadoToken.consumir((ActionRequest) p.proxy(),
                p.parametros.get(RequerimientoCompraGuardadoToken.PARAMETRO));
        usuario = usuario("ABM_COMPRAS");
        rechazar(p, "No se proces", "rechaza un token consumido antes de recuperar la baja");
    }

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
            probarRevisionOcExterna();
            probarRechazosRecuperacionBajaRp();
            comandos(); permisos(); tokens(); confirmacion(); reciboAutorizar();
            probarRechazosPrestadorYReapertura();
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
            probarRenderOriginales(campo);
            probarDisponibilidadReintento(campo);
            System.out.println("COMPRAS_AUTORIZACION_RECUPERACION_ACTION_OK checks=" + checks);
            System.out.println("Action, permisos, helper y transacciones de autorizacion reales; JDBC simulado, sin BD ni SMTP.");
        } finally {
            new PortalUtil().setPortal(anterior);
            new HtmlUtil().setHtml(htmlAnterior);
            campo.set(null, consultasAnteriores);
            logger.setLevel(nivelAnterior);
        }
    }

    private static void probarDisponibilidadReintento(Field consultas) throws Exception {
        final class Avisos extends ConfiguracionComprasDatosFixture {
            int lecturas;
            boolean sinReserva;
            boolean falla;
            public boolean avisoAutorizacionSinReserva(int id) throws Exception {
                comprobar("Consulta el aviso del requerimiento visible", id == 501);
                lecturas++;
                if (falla) throw new Exception("Error de lectura simulado");
                return sinReserva;
            }
        }
        Avisos avisos = new Avisos();
        consultas.set(null, avisos);
        RequerimientoCompra req = new RequerimientoCompra();
        req.setId(Integer.valueOf(501));
        req.setSectorDescripcion("PRESTACIONES MEDICAS");
        ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraReclamoPrestacional rp =
                new ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraReclamoPrestacional();
        rp.setEstado("VINCULADO");
        rp.setIdReclamoPrestacional(Integer.valueOf(502));
        final String atributo = "compras.requerimiento.avisoAutorizacionSinReserva";
        final AssertionError fin = new AssertionError("Fin del render del reintento");
        String[] casos = {"sin reserva", "reservado", "consulta fallida", "sin RP", "sin rol", "enviado a cotizar"};
        for (int i = 0; i < casos.length; i++) {
            avisos.sinReserva = i != 1;
            avisos.falla = i == 2;
            avisos.lecturas = 0;
            req.setEstado(i == 5 ? 2 : 6);
            usuario = usuario(i == 4 ? "VIEW_COMPRAS" : "COTIZAR_COMPRAS");
            Peticion p = new Peticion() {
                public Object invoke(Object proxy, Method metodo, Object[] args) {
                    Object resultado = super.invoke(proxy, metodo, args);
                    if ("setAttribute".equals(metodo.getName()) && atributo.equals(args[0])) throw fin;
                    return resultado;
                }
            };
            p.atributos.put(WebKeysCompras.RELACION_RECLAMO_PRESTACIONAL_CONSULTA_OK, Boolean.TRUE);
            if (i != 3) p.atributos.put(WebKeysCompras.RELACION_RECLAMO_PRESTACIONAL_COMPRA, rp);
            try {
                ar.com.ospim.compras.requerimientos.action.RequerimientoCompraRenderActionUtil
                        .publicarContexto((RenderRequest) p.proxy(), req);
                throw new AssertionError("El render no publico la disponibilidad del reintento");
            } catch (AssertionError e) {
                if (e != fin) throw e;
            }
            comprobar(casos[i] + " habilitacion", Boolean.valueOf(i == 0).equals(p.atributos.get(atributo)));
            comprobar(casos[i] + " consultas", avisos.lecturas == (i < 3 ? 1 : 0));
        }
    }

    private static void probarRenderOriginales(Field consultas) throws Exception {
        final RequerimientoCompra r = new RequerimientoCompra();
        r.setId(Integer.valueOf(1376));
        r.setSectorDescripcion("PRESTACIONES MEDICAS");
        // La prueba termina despues del diagnostico, en la primera consulta del catalogo de la pantalla.
        final AssertionError fin = new AssertionError("Fin de la prueba focalizada del render");
        consultas.set(null, new ConfiguracionComprasDatosFixture() {
            public RequerimientoCompra getRequerimientoCompra(int id) { return id == 1376 ? r : null; }
        });
        String[] roles = {"ABM_COMPRAS", "COTIZAR_COMPRAS", "VIEW_COMPRAS", "AUTORIZAR_COMPRAS"};
        int[] estados = {4, 6, 7};
        for (int i = 0; i < roles.length; i++) {
            usuario = usuario(roles[i]);
            comprobar("Rol de consulta documental independiente: " + roles[i],
                    EditarRequerimientoCompraHelper.puedeRevisarExpediente(usuario) == (i < 2));
            comprobar("Solo ABM puede reparar la adjudicacion: " + roles[i],
                    EditarRequerimientoCompraHelper.puedeRepararExpediente(usuario) == (i == 0));
            for (int j = 0; j < estados.length; j++) {
                r.setEstado(estados[j]);
                Peticion p = new Peticion() {
                    public Object invoke(Object proxy, Method metodo, Object[] args) {
                        if ("setAttribute".equals(metodo.getName()) && WebKeysCompras.ESTADOS_REQUERIMIENTO.equals(args[0])) {
                            throw fin;
                        }
                        return super.invoke(proxy, metodo, args);
                    }
                };
                p.parametros.put("id_requerimiento_compra", "1376");
                p.parametros.put("revisar_originales", "true");
                try {
                    new ar.com.ospim.compras.requerimientos.action.VerRequerimientoCompraAction() {
                        protected Map<String, String> cargarPreparacionOrdenExterna(int id) {
                            Map<String, String> prep = new HashMap<String, String>();
                            prep.put("id_preparacion", "72");
                            prep.put("estado_preparacion", "PENDIENTE");
                            return prep;
                        }
                    }.render(null, null, null, (RenderRequest) p.proxy(), null);
                    throw new AssertionError("La vista no alcanzo el catalogo de la consulta autorizada.");
                } catch (AssertionError e) {
                    if (e != fin) throw e;
                }
                boolean revisionOC = WebKeysCompras.esParaAutorizar(r.getEstado()) || WebKeysCompras.esAutorizado(r.getEstado());
                comprobar("Respaldo externo visible a ABM y al autorizador", p.atributos.containsKey("compras.preparacionOC") == ((i == 0 || i == 3) && revisionOC));
                comprobar("Version confirmable solo por autorizador", p.atributos.containsKey("compras.tokenRevisionOC") == (i == 3 && revisionOC));
                boolean permitido = i < 2 && j < 2;
                comprobar("Acceso al enlace de originales por rol y estado",
                        p.atributos.containsKey("compras.revisionOriginales.id") == permitido);
                comprobar("El GET directo respeta el mismo rol y estado",
                        p.atributos.containsKey("compras.revisionOriginales.resultado") == permitido);
            }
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

    private static void probarRechazosPrestadorYReapertura() throws Exception {
        usuario = usuario("VIEW_COMPRAS");
        Peticion denegada = new Peticion();
        denegada.parametros.put("id_requerimiento_compra", "1458");
        denegada.parametros.put("operacion_prestador", "incorporar");
        rechazar(denegada, "permiso para incorporar", "incorporar sin ABM");
        denegada.parametros.put("operacion_prestador", "invitar");
        rechazar(denegada, "permiso para incorporar", "invitar sin ABM");
        denegada.parametros.put("exceptuar_rubro", "true");
        denegada.parametros.put("motivo_excepcion_rubro", "Prestacion excepcional en este expediente");
        denegada.parametros.put("ficha_prestador", "7");
        denegada.parametros.put("motivo_incorporacion", "Cotizacion recibida");
        token(denegada);
        rechazar(denegada, "permiso para incorporar", "VIEW no puede exceptuar rubro al invitar");
        denegada.parametros.put("operacion_prestador", "incorporar");
        rechazar(denegada, "permiso para incorporar", "VIEW no puede exceptuar rubro al incorporar");
        denegada.parametros.remove("operacion_prestador");
        denegada.parametros.put("cmd", "reabrirCotizacion");
        rechazar(denegada, "permiso para reabrir", "reabrir sin ABM");

        usuario = usuario("ABM_COMPRAS");

        Peticion reapertura = new Peticion();
        reapertura.parametros.put("id_requerimiento_compra", "1458");
        reapertura.parametros.put("cmd", "reabrirCotizacion");
        token(reapertura);
        reapertura.metodoHttp = "GET";
        rechazar(reapertura, "requiere confirmar el formulario", "reapertura por GET");
        reapertura.metodoHttp = "POST";
        rechazar(reapertura, "motivo", "reapertura sin motivo");
        rechazar(reapertura, "No se proces", "doble envio de reapertura");
        token(reapertura);
        reapertura.parametros.put("motivo_reapertura", "Se revisaron los precios");
        reapertura.parametros.put("revision_cotizacion", "invalida");
        rechazar(reapertura, "Vuelva a abrir", "reapertura sin revision valida");

        String[] parametros = {"cmd", "cmd", "estado_nuevo", "compras_operacion_aviso", "compras_respuesta_autorizacion"};
        String[] valores = {"recuperar_baja_rp", "reabrirCotizacion", "2", "enviar_a_autorizar", "true"};
        for (int i=0; i<parametros.length; i++) {
            Peticion mezcla = new Peticion();
            mezcla.parametros.put("id_requerimiento_compra", "1458");
            mezcla.parametros.put("operacion_prestador", "invitar");
            mezcla.parametros.put(parametros[i], valores[i]);
            rechazar(mezcla, "una sola operacion", "invitacion junto a " + valores[i]);
        }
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
        String metodoHttp = "POST";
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
            if ("getMethod".equals(nombre)) return metodoHttp;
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
