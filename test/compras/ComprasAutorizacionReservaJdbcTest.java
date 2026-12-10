import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import ar.com.ospim.compras.requerimientos.service.BusquedaRequerimientoCompraServiceImpl;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceImpl;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil;

/** Frontera JDBC simulada, adaptada de ComprasEfectosTransaccionTest. Sin BD ni SMTP. */
public class ComprasAutorizacionReservaJdbcTest {
    private static int checks;
    private static void verificar(boolean valor, String mensaje) {
        if (!valor) throw new IllegalStateException(mensaje);
        checks++;
    }
    private static Object defecto(Class tipo) {
        if (tipo == Boolean.TYPE) return Boolean.FALSE;
        if (tipo == Integer.TYPE) return Integer.valueOf(0);
        if (tipo == Long.TYPE) return Long.valueOf(0);
        return null;
    }
    private static final class JDBC implements InvocationHandler {
        final Map<Integer,Map<String,Object>> filas = new HashMap<Integer,Map<String,Object>>();
        final List<Sentencia> sentencias = new ArrayList<Sentencia>();
        int commits;
        int rollbacks;
        int resultadosAbiertos;
        int resultadosCerrados;
        boolean fallar;
        boolean huellaPresente = true;
        boolean fallarLecturaHuella;
        String huella = "0123456789abcdef0123456789abcdef";
        int conexionesCerradas;
        Connection conexion() {
            return (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class[] {Connection.class}, this);
        }
        public Object invoke(Object proxy, Method metodo, Object[] args) throws Throwable {
            String n = metodo.getName();
            if ("prepareStatement".equals(n)) {
                Sentencia s = new Sentencia(this, (String) args[0]);
                sentencias.add(s);
                return Proxy.newProxyInstance(getClass().getClassLoader(),
                        new Class[] {PreparedStatement.class}, s);
            }
            if ("close".equals(n)) conexionesCerradas++;
            if ("commit".equals(n)) commits++;
            if ("rollback".equals(n)) rollbacks++;
            return defecto(metodo.getReturnType());
        }
    }
    private static final class Sentencia implements InvocationHandler {
        final JDBC jdbc;
        final String sql;
        final Map<Integer,Object> parametros = new HashMap<Integer,Object>();
        boolean cerrada;
        private Map<String,Object> contador(int filas) {
            Map<String,Object> valor = new HashMap<String,Object>();
            valor.put("afectadas", Integer.valueOf(filas));
            return valor;
        }
        Sentencia(JDBC jdbc, String sql) { this.jdbc = jdbc; this.sql = sql; }
        public Object invoke(Object proxy, Method metodo, Object[] args) throws Throwable {
            String n = metodo.getName();
            if ("close".equals(n)) { cerrada = true; return null; }
            if (n.startsWith("set")) { parametros.put((Integer) args[0], args[1]); return null; }
            if ("executeUpdate".equals(n) || "executeQuery".equals(n)) {
                if (jdbc.fallar) throw new SQLException("Fallo JDBC de prueba.");
            }
            if ("execute".equals(n) && sql.contains("compras.bloquear_documentos_autorizacion(")) {
                if (jdbc.fallar) throw new SQLException("Fallo JDBC de prueba.");
                return Boolean.TRUE;
            }
            if ("executeQuery".equals(n)) {
                Map<String,Object> encontrada;
                if (sql.contains("compras.insertar_reserva_correo_autorizacion(")) {
                    Integer id = (Integer) parametros.get(Integer.valueOf(1));
                    int afectadas = 0;
                    if (!jdbc.filas.containsKey(id)) {
                        Map<String,Object> reserva = new HashMap<String,Object>();
                        reserva.put("token", parametros.get(Integer.valueOf(2)));
                        reserva.put("estado_envio", "ENVIANDO");
                        reserva.put("alta_usr", parametros.get(Integer.valueOf(3)));
                        reserva.put("destinatarios", parametros.get(Integer.valueOf(4)));
                        jdbc.filas.put(id, reserva);
                        afectadas = 1;
                    }
                    encontrada = contador(afectadas);
                } else if (sql.contains("compras.finalizar_reserva_correo_autorizacion(")) {
                    Integer id = (Integer) parametros.get(Integer.valueOf(3));
                    Map<String,Object> reserva = jdbc.filas.get(id);
                    int afectadas = 0;
                    if (reserva != null && "ENVIANDO".equals(reserva.get("estado_envio"))
                            && reserva.get("token").equals(parametros.get(Integer.valueOf(4)))) {
                        reserva.put("estado_envio", parametros.get(Integer.valueOf(1)));
                        reserva.put("resultado_smtp", parametros.get(Integer.valueOf(2)));
                        afectadas = 1;
                    }
                    encontrada = contador(afectadas);
                } else if (sql.contains("compras.consulta_huella_autorizacion(")) {
                    encontrada = jdbc.huellaPresente ? new HashMap<String,Object>() : null;
                    if (encontrada != null) encontrada.put("huella", jdbc.huella);
                } else if (sql.contains("compras.bloquear_reserva_correo_autorizacion(")) {
                    encontrada = jdbc.filas.get(parametros.get(Integer.valueOf(1)));
                } else {
                    throw new SQLException("Consulta inesperada: " + sql);
                }
                final Map<String,Object> fila = encontrada;
                jdbc.resultadosAbiertos++;
                return Proxy.newProxyInstance(getClass().getClassLoader(), new Class[] {ResultSet.class},
                        new InvocationHandler() {
                            boolean consumido;
                            public Object invoke(Object p, Method m, Object[] a) throws Throwable {
                                String nombre = m.getName();
                                if ("next".equals(nombre)) {
                                    boolean disponible = !consumido && fila != null;
                                    consumido = true;
                                    return Boolean.valueOf(disponible);
                                }
                                if ("getInt".equals(nombre)) return fila.get("afectadas");
                                if ("getString".equals(nombre)) {
                                    if ("huella".equals(a[0]) && jdbc.fallarLecturaHuella) {
                                        throw new SQLException("Fallo al leer huella de prueba.");
                                    }
                                    return fila.get(a[0]);
                                }
                                if ("close".equals(nombre)) jdbc.resultadosCerrados++;
                                return defecto(m.getReturnType());
                            }
                        });
            }
            return defecto(metodo.getReturnType());
        }
    }
    private static EditarRequerimientoCompraServiceUtil.Transaccion transaccion(JDBC jdbc) throws Exception {
        Constructor c = EditarRequerimientoCompraServiceImpl.Transaccion.class.getDeclaredConstructor(
                new Class[] {EditarRequerimientoCompraServiceImpl.class, Connection.class});
        c.setAccessible(true);
        Object impl = c.newInstance(new Object[] {new EditarRequerimientoCompraServiceImpl(), jdbc.conexion()});
        Constructor u = EditarRequerimientoCompraServiceUtil.Transaccion.class.getDeclaredConstructor(
                new Class[] {EditarRequerimientoCompraServiceImpl.Transaccion.class});
        u.setAccessible(true);
        return (EditarRequerimientoCompraServiceUtil.Transaccion) u.newInstance(new Object[] {impl});
    }
    public static void main(String[] args) throws Exception {
        JDBC jdbc = new JDBC();
        EditarRequerimientoCompraServiceUtil.Transaccion tx = transaccion(jdbc);
        String token = "00000000-0000-0000-0000-000000000001";
        String otro = "00000000-0000-0000-0000-000000000002";
        verificar(tx.obtenerReservaCorreoAutorizacion(1458) == null, "Sin fila no se inventa un envio.");
        String destinos = "compras@example.invalid, auditoria@example.invalid";
        verificar(tx.insertarReservaCorreoAutorizacion(1458, token, "usuario-prueba", destinos) == 1,
                "Primera reserva obtiene una fila.");
        verificar(tx.insertarReservaCorreoAutorizacion(1458, otro, "otro-usuario", "otro@example.invalid") == 0,
                "Segunda reserva no reemplaza token ni auditor.");
        verificar(destinos.equals(jdbc.filas.get(Integer.valueOf(1458)).get("destinatarios")),
                "La reserva conserva los destinos del primer intento, incluyendo envios en curso.");
        Map<String,Object> fila = tx.obtenerReservaCorreoAutorizacion(1458);
        verificar(token.equals(fila.get("token")) && "ENVIANDO".equals(fila.get("estado_envio")),
                "La consulta devuelve el propietario original de la reserva.");
        verificar(tx.finalizarCorreoAutorizacion(1458, otro, "ENVIADO") == 0,
                "Otra ejecucion no confirma el correo.");
        verificar(tx.finalizarCorreoAutorizacion(1458, token, "ENVIADO") == 1,
                "El propietario confirma su resultado.");
        verificar("ACEPTADO".equals(jdbc.filas.get(Integer.valueOf(1458)).get("resultado_smtp")),
                "La firma legacy de tres parametros conserva la aceptacion SMTP.");
        verificar(tx.finalizarCorreoAutorizacion(1458, token, "INCIERTO") == 0,
                "Un resultado final no se sobreescribe.");
        verificar(tx.insertarReservaCorreoAutorizacion(1458, otro, "otro-usuario") == 0,
                "Un correo confirmado no se reserva de nuevo.");
        verificar(tx.insertarReservaCorreoAutorizacion(1459, otro, "usuario-prueba") == 1,
                "Otro requerimiento posee su reserva independiente.");
        verificar(jdbc.filas.get(Integer.valueOf(1459)).get("destinatarios") == null,
                "En un registro legacy no se inventan destinatarios.");
        verificar(tx.finalizarCorreoAutorizacion(1459, otro, "INCIERTO") == 1,
                "La incertidumbre se conserva como resultado final.");
        verificar("INCIERTO".equals(jdbc.filas.get(Integer.valueOf(1459)).get("resultado_smtp")),
                "La firma legacy conserva resultado incierto sin inferir rechazo.");
        verificar(tx.insertarReservaCorreoAutorizacion(1459, token, "usuario-prueba") == 0,
                "Un resultado incierto no se libera para reintento.");
        verificar(jdbc.commits == 0 && jdbc.rollbacks == 0,
                "La persistencia no decide commit ni rollback por el Helper.");
        jdbc.fallar = true;
        boolean fallo = false;
        try { tx.insertarReservaCorreoAutorizacion(1460, token, "usuario-prueba"); }
        catch (SQLException e) { fallo = true; }
        verificar(fallo, "Fallo JDBC se propaga sin devolver exito.");
        fallo = false;
        try { tx.obtenerReservaCorreoAutorizacion(1460); }
        catch (SQLException e) { fallo = true; }
        verificar(fallo, "Fallo de lectura no se confunde con fila inexistente.");
        for (int i = 0; i < jdbc.sentencias.size(); i++) {
            Sentencia s = jdbc.sentencias.get(i);
            verificar(s.cerrada, "Toda sentencia se cierra incluso ante excepcion.");
            verificar(s.sql.contains("reserva_correo_autorizacion(")
                    && s.sql.indexOf("requerimiento_cotizacion_prestador") < 0,
                    "No se modifica estado de compra ni notificaciones a prestadores.");
        }
        verificar(jdbc.resultadosAbiertos > 0 && jdbc.resultadosCerrados == jdbc.resultadosAbiertos, "Los resultados existentes y vacios se cierran.");
        probarResultadosSmtp();
        probarHuellaPreparacion();
        System.out.println("COMPRAS_AUTORIZACION_RESERVA_JDBC_OK checks=" + checks);
        System.out.println("JDBC simulado: bindings, locks, huella y cierres. No ejecuta SQL ni contencion PostgreSQL.");
    }
    private static void probarResultadosSmtp() throws Exception {
        JDBC jdbc = new JDBC();
        EditarRequerimientoCompraServiceUtil.Transaccion tx = transaccion(jdbc);
        String[] resultados = {"RECHAZADO", "PARCIAL", "INCIERTO", "ACEPTADO"};
        for (int i = 0; i < resultados.length; i++) {
            int id = 1500 + i;
            String estado = "ACEPTADO".equals(resultados[i]) ? "ENVIADO" : "INCIERTO";
            verificar(tx.insertarReservaCorreoAutorizacion(id, "token-prueba", "usuario-prueba") == 1,
                    "Cada resultado dispone de reserva propia.");
            verificar(tx.finalizarCorreoAutorizacion(id, "token-prueba", estado, resultados[i]) == 1,
                    "Registra resultado tipado " + resultados[i]);
            verificar(resultados[i].equals(jdbc.filas.get(Integer.valueOf(id)).get("resultado_smtp")),
                    "No colapsa la clasificacion SMTP en la persistencia.");
            verificar(resultados[i].equals(tx.obtenerReservaCorreoAutorizacion(id).get("resultado_smtp")),
                    "El bloqueo posterior conserva el resultado SMTP tipado para el usuario.");
            verificar(tx.insertarReservaCorreoAutorizacion(id, "otro-token", "otro-usuario") == 0,
                    "Ningun resultado final se libera automaticamente.");
        }
        verificar(jdbc.commits == 0 && jdbc.rollbacks == 0,
                "Registrar clasificacion SMTP no decide la transaccion del helper.");
        for (int i = 0; i < jdbc.sentencias.size(); i++) verificar(jdbc.sentencias.get(i).cerrada,
                "La finalizacion tipada cierra cada sentencia.");
    }

    private static String dependencia(String sql, String nombre) throws Exception {
        String funcion = "compras." + nombre + "(";
        verificar(sql.contains(funcion), "La consulta usa la funcion " + nombre);
        return FuncionesComprasFixture.cuerpo("SELECT * FROM " + funcion + "?)");
    }

    private static void probarHuellaPreparacion() throws Exception {
        JDBC jdbc = new JDBC();
        BusquedaRequerimientoCompraServiceImpl service = new BusquedaRequerimientoCompraServiceImpl();
        String inicial = service.getHuellaPreparacionAutorizacion(jdbc.conexion(), 1376);
        verificar(jdbc.huella.equals(inicial), "Devuelve huella calculada por PostgreSQL sin reconstruir datos en Java.");
        Sentencia consulta = jdbc.sentencias.get(0);
        String cuerpo = FuncionesComprasFixture.cuerpo(consulta.sql);
        String[] tablas = {"compras.requerimiento", "compras.requerimiento_detalle", "compras.requerimiento_reclamo_prestacional",
            "autorizaciones.reclamos_prestacionales", "autorizaciones.reclamos_prestacionales_prestaciones",
            "autorizaciones.reclamos_prestacionales_estados", "compras.requerimiento_cotizacion_prestador",
            "compras.requerimiento_pedido_cotizacion", "compras.requerimiento_presupuesto",
            "compras.requerimiento_comparativa", "compras.requerimiento_comparativa_detalle"};
        for (int i = 0; i < tablas.length; i++) {
            String tabla = tablas[i] + " ";
            verificar(cuerpo.contains("FROM " + tabla) || cuerpo.contains("JOIN " + tabla),
                    "La huella incluye dataset documental directo " + tablas[i]);
        }
        verificar(consulta.parametros.size() == 1 && Integer.valueOf(1376).equals(consulta.parametros.get(Integer.valueOf(1))),
                "La funcion recibe un unico identificador para todos los datasets.");
        verificar(cuerpo.indexOf("ORDER BY s.tipo, s.datos") >= 0,
                "La serializacion tiene orden determinista.");
        verificar(cuerpo.indexOf("row_to_json(") >= 0 && cuerpo.indexOf("md5(") >= 0,
                "El snapshot retorna solo huella, no datos sensibles al caller.");
        String cabecera = dependencia(dependencia(cuerpo, "consulta_requerimiento"), "consulta_cabeceras");
        String detalle = dependencia(dependencia(cuerpo, "consulta_detalle_requerimiento"), "consulta_detalles_vigentes");
        verificar(cuerpo.indexOf("'cabecera_resuelta'") >= 0
                && cabecera.indexOf("public.afiliado") >= 0 && cabecera.indexOf("public.afi_domicilio") >= 0,
                "La huella incluye afiliado y domicilio resueltos usados en asunto y PDF.");
        verificar(cuerpo.indexOf("'detalle_resuelto'") >= 0
                && detalle.indexOf("public.prestador") >= 0 && detalle.indexOf("autorizaciones.nomenclador") >= 0,
                "La huella incluye nombres y prestaciones resueltos usados en documentos.");
        verificar(jdbc.conexionesCerradas == 0 && jdbc.resultadosCerrados == 1 && consulta.cerrada,
                "La lectura respeta la conexion prestada y cierra statement/resultset.");
        jdbc.huella = "fedcba9876543210fedcba9876543210";
        String cambiada = service.getHuellaPreparacionAutorizacion(jdbc.conexion(), 1376);
        verificar(!inicial.equals(cambiada), "Una nueva lectura conserva cambio de huella para rechazar snapshot obsoleto.");
        jdbc.huellaPresente = false;
        boolean fallo = false;
        try { service.getHuellaPreparacionAutorizacion(jdbc.conexion(), 1376); }
        catch (Exception e) { fallo = true; }
        verificar(fallo, "Sin resultado no se inventa una huella valida.");
        jdbc.huellaPresente = true;
        jdbc.huella = null;
        fallo = false;
        try { service.getHuellaPreparacionAutorizacion(jdbc.conexion(), 1376); }
        catch (Exception e) { fallo = true; }
        verificar(fallo, "Huella null bloquea sin devolver exito.");
        jdbc.huella = "incompleta";
        fallo = false;
        try { service.getHuellaPreparacionAutorizacion(jdbc.conexion(), 1376); }
        catch (Exception e) { fallo = true; }
        verificar(fallo, "Huella incompleta bloquea sin devolver exito.");
        jdbc.huella = inicial;
        jdbc.fallarLecturaHuella = true;
        fallo = false;
        try { service.getHuellaPreparacionAutorizacion(jdbc.conexion(), 1376); }
        catch (SQLException e) { fallo = true; }
        verificar(fallo, "La excepcion al leer huella se propaga y no se interpreta como faltante.");
        verificar(jdbc.resultadosCerrados == 6, "Se cierran resultados incluso ante fallo de lectura/mapeo.");
        jdbc.fallarLecturaHuella = false;
        jdbc.fallar = true;
        fallo = false;
        try { service.getHuellaPreparacionAutorizacion(jdbc.conexion(), 1376); }
        catch (SQLException e) { fallo = true; }
        verificar(fallo, "El fallo JDBC de preparacion se propaga.");
        for (int i = 0; i < jdbc.sentencias.size(); i++) verificar(jdbc.sentencias.get(i).cerrada,
                "Toda consulta de huella cierra su sentencia.");

        JDBC bloqueada = new JDBC();
        EditarRequerimientoCompraServiceUtil.Transaccion tx = transaccion(bloqueada);
        verificar(bloqueada.huella.equals(tx.getHuellaPreparacionAutorizacion(1376)),
                "La fachada transaccional lee huella por su misma conexion.");
        verificar(bloqueada.sentencias.size() == 2, "El bloqueo de los documentos precede a la huella.");
        Sentencia lock = bloqueada.sentencias.get(0);
        verificar(lock.sql.contains("compras.bloquear_documentos_autorizacion(")
                && Integer.valueOf(1376).equals(lock.parametros.get(Integer.valueOf(1))),
                "Bloqueo parametrizado del mismo requerimiento.");
        String locks = FuncionesComprasFixture.cuerpo(lock.sql);
        verificar(locks.split("FOR UPDATE", -1).length - 1 == 7, "El bloqueo cubre los siete datasets.");
        verificar(bloqueada.sentencias.get(1).sql.contains("compras.consulta_huella_autorizacion("),
                "La huella se obtiene despues de todos los locks documentales.");
        verificar(bloqueada.resultadosCerrados == 1 && bloqueada.conexionesCerradas == 0,
                "La transaccion conserva conexion propia y cierra su resultado.");
        verificar(bloqueada.commits == 0 && bloqueada.rollbacks == 0,
                "La comprobacion no confirma ni revierte transaccion implicitamente.");
    }
}
