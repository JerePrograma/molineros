import ar.com.ospim.compras.requerimientos.action.RequerimientoCompraGuardadoToken;
import ar.com.ospim.compras.requerimientos.action.RequerimientoCompraOrdenAction;
import ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper;
import ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraOrdenSeguimientoHelper;
import ar.com.ospim.compras.requerimientos.helper.OrdenCompraCorreoHelper;
import ar.com.ospim.compras.requerimientos.service.OrdenCompraCorreoServiceImpl.Estado;
import ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraOrdenHelper;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrden;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrdenSeguimiento;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrdenSuministro;
import org.apache.struts.action.ActionForward;
import org.apache.struts.action.ActionMapping;
import com.liferay.portal.kernel.servlet.SessionMessages;
import com.liferay.portal.model.Role;
import com.liferay.portal.model.User;
import com.liferay.portal.model.impl.RoleImpl;
import com.liferay.portal.model.impl.UserImpl;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.portlet.ActionRequest;
import javax.portlet.ActionResponse;
import javax.portlet.PortletRequest;
import javax.portlet.PortletSession;
import javax.portlet.RenderRequest;

/** Action/token productivos; adapta el fixture de ComprasOrdenSuministroTest.action. */
public class ComprasOrdenSeguimientoActionTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        ComprasFuenteDatosFixture configuracion = new ComprasFuenteDatosFixture();
        configuracion.cargarConfiguracionPrueba();
        configuracion.instalar();
        String gestion = ConfiguracionComprasHelper.getRolGestionCompras();
        String indicom = ConfiguracionComprasHelper.getRolIndicomCompras();
        String abm = ConfiguracionComprasHelper.getRolAbmCompras();
        String[][] roles = { {gestion}, {indicom}, {abm}, {abm, gestion, indicom}, {}, null };
        for (int i = 0; i < roles.length; i++) {
            Accion accion = new Accion(roles[i]);
            Peticion p = peticion();
            token(p);
            accion.ejecutar(p);
            String caso = "seguimiento de solo consulta " + i;
            comprobar(caso + " muestra rechazo", p.atributos.get("ordenSeguimientoError") != null);
            comprobar(caso + " sin exito", !Boolean.TRUE.equals(p.atributos.get("ordenSeguimientoGuardado")));
            comprobar(caso + " sin estado aportado por el cliente", !p.atributos.containsKey("ordenSeguimientoEntrada"));
            comprobar(caso + " no guarda suministro", !Boolean.TRUE.equals(p.atributos.get("ordenSuministroGuardado")));
            navegacion(p, caso);
        }
        probarEdicion(gestion, indicom, abm);
        probarBaja(gestion, indicom, abm);
        probarAccionesListado(gestion, abm);
        probarEnvioCorreo(gestion, indicom, abm);
        probarRender(gestion, indicom, abm);
        System.out.println("COMPRAS_ORDEN_SEGUIMIENTO_ACTION_OK checks=" + checks);
    }

    private static void probarRender(String gestion, String indicom, String abm) throws Exception {
        for (String rol : new String[] {gestion, indicom, abm}) {
            Vista vista = new Vista(rol);
            Peticion primera = peticion();
            vista.mostrar(primera);
            igual("OC disponible " + rol, vista.orden, primera.atributos.get("ordenCompra"));
            igual("lectura diferida " + rol, Boolean.TRUE, primera.atributos.get("ordenContabilidadDiferida"));
            igual("correo confirmado visible " + rol, "ENVIADO", primera.atributos.get("ordenEstadoCorreo"));
            igual("fecha del envio " + rol, java.sql.Date.valueOf("2026-11-20"), primera.atributos.get("ordenFechaEmailProveedor"));
            RequerimientoCompraOrdenSeguimiento base =
                    (RequerimientoCompraOrdenSeguimiento) primera.atributos.get("ordenSeguimiento");
            igual("calificacion disponible", "APTO", base.getCalificacionProveedor());
            comprobar("version vigente", base.getVersionEdicion() == 3);
            comprobar("primera carga sin consulta contable", vista.lecturasBase == 1 && vista.contables == 0);

            Peticion detalle = peticion();
            detalle.parametros.put("solo_contabilidad", "1");
            detalle.parametros.put("id_reclamo_prestacional", "99");
            detalle.parametros.put("cuit", "99000000999");
            int tokens = vista.tokens;
            int suministro = vista.suministros;
            vista.mostrar(detalle);
            igual("fragmento " + rol, Boolean.TRUE, detalle.atributos.get("ordenSoloContabilidad"));
            RequerimientoCompraOrdenSeguimiento contabilidad =
                    (RequerimientoCompraOrdenSeguimiento) detalle.atributos.get("ordenSeguimiento");
            igual("liquidacion del emisor", "10", contabilidad.getLiquidacionesVisibles());
            igual("OP del emisor", "20", contabilidad.getOrdenesPagoVisibles());
            comprobar("revalida y consulta una vez", vista.busquedas == 1 && vista.contables == 1);
            comprobar("no repite formulario, padrones ni version",
                    vista.preparaciones == 1 && vista.lecturasBase == 1 && vista.suministros == suministro);
            comprobar("lectura secundaria no altera tokens", vista.tokens == tokens && detalle.sesion.isEmpty());

            Peticion completa = peticion();
            completa.parametros.put("contabilidad", "1");
            vista.mostrar(completa);
            igual("consulta sin JavaScript", Boolean.FALSE, completa.atributos.get("ordenContabilidadDiferida"));
            RequerimientoCompraOrdenSeguimiento integrada =
                    (RequerimientoCompraOrdenSeguimiento) completa.atributos.get("ordenSeguimiento");
            igual("mismas OP en vista completa", contabilidad.getOrdenesPagoVisibles(), integrada.getOrdenesPagoVisibles());
            comprobar("vista completa consulta solo una vez", vista.lecturasBase == 2 && vista.contables == 2);
        }
        Vista retirada = new Vista(abm);
        retirada.estadoCorreo = null;
        Peticion sinOrden = peticion();
        retirada.mostrar(sinOrden);
        comprobar("OC dada de baja durante la lectura no publica ficha ni acciones",
                sinOrden.atributos.get("ordenCompraError") != null && !sinOrden.atributos.containsKey("ordenCompra")
                && retirada.tokens == 0);
        Vista nueva = new Vista(abm);
        nueva.orden.setIdOrdenCompra(0);
        Peticion inicial = peticion();
        inicial.parametros.remove("id_orden_compra");
        nueva.mostrar(inicial);
        igual("nueva editable", Boolean.TRUE, inicial.atributos.get("ordenCompraPuedeCrear"));
        comprobar("nueva sin consulta", nueva.lecturasBase == 0 && nueva.contables == 0 && nueva.busquedas == 0);

        for (String[] caso : new String[][] {
                {abm, "41", "900"}, {gestion, "40", "901"}, {indicom, "40", "0"}, {"", "40", "900"}
        }) {
            Vista vista = new Vista(caso[0]);
            Peticion rechazo = peticion();
            rechazo.parametros.put("solo_contabilidad", "1");
            rechazo.parametros.put("id_requerimiento_compra", caso[1]);
            rechazo.parametros.put("id_orden_compra", caso[2]);
            vista.mostrar(rechazo);
            igual("rechazo con formato del fragmento", Boolean.TRUE, rechazo.atributos.get("ordenSoloContabilidad"));
            comprobar("rechazo explicito sin datos", rechazo.atributos.get("ordenCompraError") != null
                    && !rechazo.atributos.containsKey("ordenSeguimiento"));
            comprobar("rechazo sin consultas contables ni tokens", vista.contables == 0 && vista.tokens == 0);
            if (caso[0].length() == 0) comprobar("rol se exige antes de buscar la OC", vista.busquedas == 0);
        }
    }

    private static class Vista extends Accion {
        final RequerimientoCompraOrden orden = ComprasOrdenSeguimientoTest.orden();
        int busquedas, preparaciones, contables, lecturasBase, tokens, suministros;
        Vista(String rol) {
            super(new String[] {rol});
            orden.getRequerimiento().setEstado(ConfiguracionComprasHelper.getEstadoOrdenCompra());
            orden.setIdReclamoPrestacional(700);
            orden.setProveedorCuit("30-00000000-1");
        }
        protected RequerimientoCompraOrdenHelper obtenerHelper() {
            return new RequerimientoCompraOrdenHelper() {
                public RequerimientoCompraOrden preparar(int id, String nombre) {
                    preparaciones++;
                    return orden;
                }
                public RequerimientoCompraOrden prepararParaGuardar(int id, String nombre) {
                    return orden;
                }
                public RequerimientoCompraOrdenSuministro cargarSuministro(RequerimientoCompraOrden vigente) {
                    suministros++;
                    return new RequerimientoCompraOrdenSuministro();
                }
            };
        }
        protected RequerimientoCompraOrdenSeguimientoHelper obtenerSeguimientoHelper() {
            return new RequerimientoCompraOrdenSeguimientoHelper() {
                protected List<RequerimientoCompraOrden> buscarOrdenEmitida(int id) {
                    busquedas++;
                    return id == orden.getIdOrdenCompra() ? java.util.Collections.singletonList(orden)
                            : java.util.Collections.<RequerimientoCompraOrden>emptyList();
                }
                protected RequerimientoCompraOrdenSeguimiento obtener(int id) {
                    lecturasBase++;
                    RequerimientoCompraOrdenSeguimiento base = new RequerimientoCompraOrdenSeguimiento();
                    base.setIdOrdenCompra(id);
                    base.setCalificacionProveedor("APTO");
                    base.setVersionEdicion(3);
                    return base;
                }
                protected void cargarComprobantes(RequerimientoCompraOrdenSeguimiento datos, int rp, String cuit) {
                    comprobar("RP y CUIT del servidor", rp == 700 && "30000000001".equals(cuit));
                    comprobar("contabilidad de la OC", datos.getIdOrdenCompra() == 900);
                    contables++;
                    datos.setConsultaContableDisponible(true);
                    datos.getComprobantes().add(new RequerimientoCompraOrdenSeguimiento.ComprobanteOrden(
                            "FCP B 1-11", null, 10, 1, 20, "Reclamo prestacional"));
                }
            };
        }
        protected void publicarToken(RenderRequest request) { tokens++; }
        void mostrar(Peticion p) throws Exception {
            ActionMapping mapping = new ActionMapping() {
                public ActionForward findForward(String nombre) { return new ActionForward(nombre); }
            };
            ActionForward forward = render(mapping, null, null, (RenderRequest) p.proxy(), null);
            igual("forward de OC", "portlet.compras.orden_compra", forward.getPath());
        }
    }

    private static void probarEdicion(String gestion, String indicom, String abm) throws Exception {
        String[][] sinPermiso = { {gestion}, {indicom}, {}, null };
        for (int i = 0; i < sinPermiso.length; i++) {
            Accion accion = new Accion(sinPermiso[i]);
            Peticion p = edicion();
            token(p);
            accion.ejecutar(p);
            comprobar("edicion de fecha sin ABM rechazada", p.atributos.get("ordenCompraError") != null);
            igual("sin escritura", Integer.valueOf(0), Integer.valueOf(accion.llamadas));
        }
        Accion accion = new Accion(new String[] {abm});
        Peticion p = edicion();
        accion.ejecutar(p);
        comprobar("rechaza sin token", p.atributos.get("ordenCompraError") != null);
        igual("token requerido antes del helper", Integer.valueOf(0), Integer.valueOf(accion.llamadas));

        p = edicion();
        token(p);
        accion.ejecutar(p);
        igual("exito tras guardar", Boolean.TRUE, p.atributos.get("ordenCompraActualizada"));
        igual("sin valores residuales al guardar", null, p.atributos.get("ordenCompraEntrada"));
        igual("sin crear otra OC", null, p.atributos.get("ordenCompraCreada"));
        navegacion(p, "actualizar OC");
        igual("ABM envia la direccion", "Calle de prueba 123", accion.lugar);
        igual("fecha proviene de selectores", "25/11/2026", accion.fecha);
        igual("ABM envia la descripcion del detalle", "Prestacion de prueba", accion.descripcion);
        p.atributos.clear();
        accion.ejecutar(p);
        comprobar("token anterior consumido", p.atributos.get("ordenCompraError") != null);
        igual("el segundo envio no llega al helper", Integer.valueOf(1), Integer.valueOf(accion.llamadas));

        String[] versionesInvalidas = { "2.9", "v2", "99999999999", "-1", "" };
        for (String invalida : versionesInvalidas) {
            p = edicion();
            p.parametros.put("version_orden", invalida);
            token(p);
            accion.ejecutar(p);
            comprobar("version invalida rechazada", p.atributos.get("ordenCompraError") != null);
            igual("sin exito con version invalida", null, p.atributos.get("ordenCompraActualizada"));
        }

        p = edicion();
        p.parametros.put("entregaEstimadaDia", "31");
        p.parametros.put("entregaEstimadaMes", "1");
        token(p);
        accion.ejecutar(p);
        Map<?, ?> entrada = (Map<?, ?>) p.atributos.get("ordenCompraEntrada");
        comprobar("rechazo del helper", p.atributos.get("ordenCompraError") != null);
        igual("fecha corregible", "31", entrada.get("entregaEstimadaDia"));
        igual("conserva la direccion al rechazar", "Calle de prueba 123", entrada.get("lugar_entrega"));
        igual("conserva descripcion al rechazar", "Prestacion de prueba", entrada.get("descripcion_70"));
        comprobar("ignora liquidacion enviada por el cliente", !entrada.containsKey("seg_id_liquidacion"));
        comprobar("ignora OP enviada por el cliente", !entrada.containsKey("seg_id_orden_pago"));
        comprobar("ignora estados de pago", !entrada.containsKey("seg_estado_pago"));
        comprobar("ignora calificacion", !entrada.containsKey("seg_calificacion"));
        comprobar("ignora precios", !entrada.containsKey("precio_70"));
        igual("conserva version original de OC", "2", entrada.get("version_orden"));
        comprobar("fecha independiente de version de seguimiento", !entrada.containsKey("version_seguimiento"));
        igual("sin exito al fallar", null, p.atributos.get("ordenCompraActualizada"));

        p = edicion();
        p.parametros.put("entregaEstimadaDia", "");
        p.parametros.put("entregaEstimadaMes", "");
        p.parametros.put("entregaEstimadaAnio", "");
        token(p);
        accion.ejecutar(p);
        igual("los tres selectores vacios representan una fecha sin informar",
                "", accion.fecha);
        p.parametros.remove("entregaEstimadaAnio");
        token(p);
        accion.ejecutar(p);
        igual("una fecha parcial no representa un borrado", "INVALIDA", accion.fecha);
    }
    private static void probarBaja(String gestion, String indicom, String abm) throws Exception {
        String[][] sinPermiso = { {gestion}, {indicom}, {}, null };
        for (String[] roles : sinPermiso) {
            Accion accion = new Accion(roles);
            Peticion p = baja();
            token(p);
            accion.ejecutar(p);
            igual("baja protegida por rol ABM", Integer.valueOf(0), Integer.valueOf(accion.bajas));
            comprobar("rechazo de permiso", p.atributos.get("ordenCompraError") != null);
            navegacion(p, "baja sin permiso");
        }
        Accion accion = new Accion(new String[] {abm});
        Peticion p = baja();
        accion.ejecutar(p);
        comprobar("baja sin token rechazada", p.atributos.get("ordenCompraError") != null);
        token(p);
        p.metodo = "GET";
        accion.ejecutar(p);
        igual("baja solo por POST con token", Integer.valueOf(0), Integer.valueOf(accion.bajas));
        p.metodo = "POST";
        p.atributos.clear();
        accion.ejecutar(p);
        igual("una baja", Integer.valueOf(1), Integer.valueOf(accion.bajas));
        igual("exito muestra el numero", Integer.valueOf(900),
                SessionMessages.get((ActionRequest)p.proxy(), "orden-compra-dada-de-baja"));
        igual("vuelve al listado", "/compras/view", p.render.get("struts_action"));
        igual("pestana de ordenes", "orden-de-compra", p.render.get("tabs1"));
        accion.ejecutar(p);
        comprobar("repeticion rechazada", p.atributos.get("ordenCompraError") != null);
        igual("sin segunda baja", Integer.valueOf(1), Integer.valueOf(accion.bajas));

        p = baja();
        p.parametros.put("version_orden", "1");
        token(p);
        accion.ejecutar(p);
        igual("sin exito al rechazar el helper", null,
                SessionMessages.get((ActionRequest)p.proxy(), "orden-compra-dada-de-baja"));
        igual("explica el rechazo", "La OC fue modificada.", p.atributos.get("ordenCompraError"));
        navegacion(p, "baja rechazada");
    }

    private static void probarAccionesListado(String gestion, String abm) throws Exception {
        for (String operacion : new String[] {"editar", "confirmar_baja"}) {
            Vista vista = new Vista(abm);
            Peticion p = peticion();
            p.parametros.put("accion_orden", operacion);
            vista.mostrar(p);
            if ("editar".equals(operacion)) {
                igual("abre edicion de la OC indicada", Boolean.TRUE, p.atributos.get("ordenEnfocarEdicion"));
            } else {
                igual("abre la confirmacion", Boolean.TRUE, p.atributos.get("ordenConfirmarBaja"));
                comprobar("la vista previa consulta el envio anterior sin ejecutar la baja ni enviar correo",
                        vista.bajas == 0 && vista.lecturasBase == 0 && vista.lecturasCorreo == 1 && vista.correos == 0);
                igual("muestra el envio anterior al proveedor", "ENVIADO", p.atributos.get("ordenEstadoCorreo"));
                igual("fecha del envio anterior", java.sql.Date.valueOf("2026-11-20"),
                        p.atributos.get("ordenFechaEmailProveedor"));
            }
            p = peticion();
            p.parametros.put("accion_orden", operacion);
            p.parametros.put("id_orden_compra", "899");
            vista.mostrar(p);
            comprobar("rechaza fila desactualizada " + operacion, p.atributos.get("ordenCompraError") != null
                    && p.atributos.get("ordenCompra") == null);
            p = peticion();
            p.parametros.put("accion_orden", operacion);
            new Vista(gestion).mostrar(p);
            comprobar("rol de consulta sin " + operacion, p.atributos.get("ordenCompraError") != null
                    && p.atributos.get("ordenCompra") == null);
        }
    }

    private static void probarEnvioCorreo(String gestion, String indicom, String abm) throws Exception {
        for (String rol : new String[] {gestion, indicom}) {
            Accion accion = new Accion(new String[] {rol});
            Peticion p = edicion();
            p.parametros.put("cmd", "enviar_email_proveedor");
            token(p);
            accion.ejecutar(p);
            comprobar("correo exige ABM", accion.correos == 0 && p.atributos.get("ordenCompraError") != null);
        }
        Accion accion = new Accion(new String[] {abm});
        Peticion p = edicion();
        p.parametros.put("cmd", "enviar_email_proveedor");
        accion.ejecutar(p);
        comprobar("correo exige token", accion.correos == 0 && p.atributos.get("ordenCompraError") != null);
        token(p);
        p.metodo = "GET";
        accion.ejecutar(p);
        comprobar("correo rechaza GET", accion.correos == 0 && p.atributos.get("ordenCompraError") != null);
        p.metodo = "POST";
        p.atributos.clear();
        accion.ejecutar(p);
        comprobar("correo aceptado", accion.correos == 1 && p.atributos.get("ordenCompraError") == null);
        igual("relee la OC enviada", "900", p.render.get("id_orden_compra"));
        accion.ejecutar(p);
        comprobar("doble envio rechazado", accion.correos == 1 && p.atributos.get("ordenCompraError") != null);
    }

    private static Peticion baja() {
        Peticion p = peticion();
        p.parametros.put("cmd", "baja_orden");
        p.parametros.put("version_orden", "0");
        p.parametros.put("origen_ordenes", "1");
        return p;
    }

    private static Peticion edicion() {
        Peticion p = peticion();
        p.parametros.put("cmd", "actualizar_orden");
        p.parametros.put("origen_ordenes", "1");
        p.parametros.put("version_orden", "2");
        p.parametros.put("entregaEstimadaDia", "25");
        p.parametros.put("entregaEstimadaMes", "10");
        p.parametros.put("entregaEstimadaAnio", "2026");
        p.parametros.put("precio_70", "1000");
        p.parametros.put("lugar_entrega", "Calle de prueba 123");
        p.parametros.put("descripcion_70", "Prestacion de prueba");
        return p;
    }

    private static void navegacion(Peticion p, String caso) {
        igual(caso + " ruta", "/compras/orden_compra", p.render.get("struts_action"));
        igual(caso + " requerimiento", "40", p.render.get("id_requerimiento_compra"));
        igual(caso + " origen", "1", p.render.get("origen_ordenes"));
        comprobar(caso + " vista OC", !p.render.containsKey("gestion_suministro"));
    }
    private static Peticion peticion() {
        Peticion p = new Peticion();
        p.parametros.put("cmd", "guardar_seguimiento"); p.parametros.put("id_requerimiento_compra", "40");
        p.parametros.put("id_orden_compra", "900"); p.parametros.put("version_seguimiento", "3");
        p.parametros.put("seg_calificacion", "APTO"); p.parametros.put("seg_observaciones", "Observacion enviada <texto>");
        p.parametros.put("seg_factura_ingresada", "SI"); p.parametros.put("seg_numero_factura", "0001-00000042");
        p.parametros.put("seg_fecha_factura", "06/11/2026"); p.parametros.put("seg_estado_liquidacion", "LIQUIDADA");
        p.parametros.put("seg_liquidacion_auditada", "true"); p.parametros.put("seg_estado_pago", "PAGADO");
        p.parametros.put("seg_id_liquidacion", "123"); p.parametros.put("seg_id_orden_pago", "456");
        p.parametros.put("usuario", "actor_manipulado");
        return p;
    }
    private static void token(Peticion p) {
        RequerimientoCompraGuardadoToken.publicar((RenderRequest) p.proxy());
        p.parametros.put(RequerimientoCompraGuardadoToken.PARAMETRO, (String) p.atributos.get("COMPRAS_SAVE_TOKEN"));
    }
    private static class Accion extends RequerimientoCompraOrdenAction {
        final User usuario;
        Accion(String[] nombres) {
            if (nombres == null) { usuario = null; return; }
            final List<Role> roles = new ArrayList<Role>();
            for (String nombre : nombres) { Role rol = new RoleImpl(); rol.setName(nombre); roles.add(rol); }
            usuario = new UserImpl() {
                public List<Role> getRoles() { return roles; }
                public String getScreenName() { return "gestor_fixture"; }
                public String getFullName() { return "Gestor de prueba"; }
            };
        }
        String fecha;
        String lugar;
        String descripcion;
        int llamadas;
        int bajas;
        int correos;
        int lecturasCorreo;
        Estado estadoCorreo = new Estado("ENVIADO", java.sql.Date.valueOf("2026-11-20"));
        protected OrdenCompraCorreoHelper obtenerCorreoHelper() {
            return new OrdenCompraCorreoHelper() {
                public Estado consultar(int req, int oc) {
                    lecturasCorreo++;
                    return estadoCorreo;
                }
                public void enviar(int req, int oc, int version, String actor) {
                    comprobar("correo sobre req/OC/version de la ficha", req == 40 && oc == 900 && version == 2);
                    igual("correo con operador autenticado", "gestor_fixture", actor);
                    correos++;
                }
            };
        }
        protected RequerimientoCompraOrdenHelper obtenerHelper() {
            return new RequerimientoCompraOrdenHelper() {
                public void darDeBaja(int req, int oc, int version, String usuario) {
                    igual("req de baja", Integer.valueOf(40), Integer.valueOf(req));
                    igual("OC de baja", Integer.valueOf(900), Integer.valueOf(oc));
                    igual("operador autenticado", "gestor_fixture", usuario);
                    if (version != 0) throw new IllegalArgumentException("La OC fue modificada.");
                    bajas++;
                }
            };
        }
        protected RequerimientoCompraOrdenSeguimientoHelper obtenerSeguimientoHelper() {
            return new RequerimientoCompraOrdenSeguimientoHelper() {
                public void guardarDatosOrden(int req, int oc, int versionOrden, Map<String, String> entrada, String actor) {
                    llamadas++;
                    fecha = entrada.get("fecha_estimada_entrega");
                    lugar = entrada.get("lugar_entrega");
                    descripcion = entrada.get("descripcion_70");
                    igual("ID requerimiento", Integer.valueOf(40), Integer.valueOf(req));
                    igual("ID orden", Integer.valueOf(900), Integer.valueOf(oc));
                    if (versionOrden == -1) throw new IllegalArgumentException("Version de OC invalida.");
                    igual("version OC", Integer.valueOf(2), Integer.valueOf(versionOrden));
                    igual("actor de sesion", "gestor_fixture", actor);
                    if ("31/02/2026".equals(fecha)) {
                        throw new IllegalArgumentException("Fecha invalida.");
                    }
                }
            };
        }
        protected User obtenerUsuario(PortletRequest request) { return usuario; }
        void ejecutar(Peticion p) throws Exception {
            processAction(null, null, null, (ActionRequest) p.proxy(),
                    (ActionResponse) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[] {ActionResponse.class}, p));
        }
    }
    private static class Peticion implements InvocationHandler {
        String metodo = "POST";
        final Map<String, String> parametros = new HashMap<String, String>();
        final Map<String, String> render = new HashMap<String, String>();
        final Map<String, Object> atributos = new HashMap<String, Object>();
        final Map<String, Object> sesion = new HashMap<String, Object>();
        final PortletSession session = (PortletSession) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[] {PortletSession.class}, this);
        Object proxy() { return Proxy.newProxyInstance(getClass().getClassLoader(), new Class[] {ActionRequest.class, RenderRequest.class}, this); }
        public Object invoke(Object proxy, Method metodo, Object[] args) {
            String nombre = metodo.getName(); Map<String, Object> store = proxy instanceof PortletSession ? sesion : atributos;
            if ("getMethod".equals(nombre)) return this.metodo;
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
    private static void igual(String caso, Object esperado, Object actual) {
        comprobar(caso + ": esperado=" + esperado + ", actual=" + actual, esperado == null ? actual == null : esperado.equals(actual));
    }
    private static void comprobar(String caso, boolean condicion) { checks++; if (!condicion) throw new AssertionError(caso); }
}
