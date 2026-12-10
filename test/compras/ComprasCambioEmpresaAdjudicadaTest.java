import ar.com.ospim.compras.requerimientos.helper.CambioEmpresaCompraHelper;
import ar.com.ospim.compras.requerimientos.helper.CambioEmpresaCompraHelper.Propuesta;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceImpl;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion;
import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Corre sobre un clon aislado de la fixture de empresa con compras 9 (sin OC) y 36 (con RP). */
public class ComprasCambioEmpresaAdjudicadaTest {

    public static void main(String[] args) throws Exception {
        if (args.length != 2 || !args[0].matches("compras_test_empresa_java_[a-z0-9]+") || !args[1].matches("[0-9]{1,5}")) {
            throw new IllegalArgumentException("Indique el clon de la fixture de empresa y su puerto local.");
        }
        Class.forName("org.postgresql.Driver");
        Connection con = DriverManager.getConnection("jdbc:postgresql://127.0.0.1:" + args[1] + "/" + args[0], "postgres", "");
        try {
            con.setAutoCommit(false);
            Transaccion tx = transaccion(con);
            List<Map<String, String>> filas = tx.renglonesPrecioCambioEmpresa(9);
            exigir(filas.size() == 2, "Dos renglones vigentes de la compra");
            Map<Integer, String> precios = new LinkedHashMap<Integer, String>();
            Integer primero = Integer.valueOf(filas.get(0).get("id_detalle"));
            Integer segundo = Integer.valueOf(filas.get(1).get("id_detalle"));
            precios.put(primero, "0");
            precios.put(segundo, "23,45");
            Propuesta vista = new Propuesta();
            CambioEmpresaCompraHelper.transcribir(vista, filas, precios, new BigDecimal("9999999"));
            exigir(vista.total.compareTo(new BigDecimal("23.45").multiply(new BigDecimal(filas.get(1).get("cantidad")))) == 0,
                    "Cero informado, coma decimal, cantidad original y total propuesto");
            rechazar(filas, precios, primero, "", "Renglón vacío");
            rechazar(filas, precios, primero, "-0.01", "Negativo");
            rechazar(filas, precios, primero, "2.001", "Escala excesiva");
            rechazar(filas, precios, primero, "999999999999", "Tope de la OC");
            precios.remove(primero);
            try {
                CambioEmpresaCompraHelper.transcribir(new Propuesta(), filas, precios, new BigDecimal("99999"));
                throw new AssertionError("Se aceptó un detalle faltante");
            } catch (IllegalArgumentException esperado) {
                System.out.println("OK renglón omitido");
            }

            String usuario = "qa_empresa_java";
            String sha = "1234567890abcdef1234567890abcdef1234567890abcdef1234567890abcdef";
            tx.bloquearImpactoCambioAdjudicado(9);
            Map<String, String> efecto = tx.previsualizarCambioEmpresa(9, 90003);
            int historicos = tx.historialCambioEmpresa(9).size();
            Integer[] ids = vista.unitarios.keySet().toArray(new Integer[2]);
            BigDecimal[] valores = vista.unitarios.values().toArray(new BigDecimal[2]);
            Map<String, String> resultado = tx.iniciarCambioEmpresa(9, 90003, efecto.get("revision"),
                    "3.0", sha, usuario, "Revisión de la oferta de empresa C", ids, valores);
            exigir("EN_CURSO".equals(resultado.get("situacion")), "Oferta aplicable en compra sin OC");
            int solicitud = Integer.parseInt(resultado.get("id_solicitud"));
            tx.aplicarCambioEmpresa(9, solicitud, usuario);
            tx.rollback();
            exigir(tx.historialCambioEmpresa(9).size() == historicos
                    && efecto.get("revision").equals(tx.previsualizarCambioEmpresa(9, 90003).get("revision")),
                    "Rollback de ganador, auditoría e importes después de escribir");

            tx.bloquearImpactoCambioAdjudicado(9);
            resultado = tx.iniciarCambioEmpresa(9, 90003, efecto.get("revision"), "3.0", sha, usuario,
                    "Revisión de la oferta de empresa C", ids, valores);
            solicitud = Integer.parseInt(resultado.get("id_solicitud"));
            tx.aplicarCambioEmpresa(9, solicitud, usuario);
            tx.finalizarCambioEmpresa(9, solicitud, 0, usuario);
            tx.commit();
            Map<String, String> registrado = tx.historialCambioEmpresa(9).get(0);
            exigir("APLICADA".equals(registrado.get("situacion")) && usuario.equals(registrado.get("usuario"))
                    && "90003".equals(registrado.get("id_nuevo")) && registrado.get("detalle_visible").indexOf("23.45") >= 0,
                    "Historial con actor, presupuesto, importes y detalle legible");
            resultado = tx.iniciarCambioEmpresa(9, 90003, efecto.get("revision"), "3.0", sha, usuario,
                    "Revisión de la oferta de empresa C", ids, valores);
            exigir(String.valueOf(solicitud).equals(resultado.get("id_solicitud"))
                    && "APLICADA".equals(resultado.get("situacion")), "Reintento sin duplicar");

            Map<String, String> pendiente = tx.historialCambioEmpresa(36).get(0);
            Map<String, String> transcripcion = tx.leerPendienteCambioEmpresa(36,
                    Integer.parseInt(pendiente.get("id_solicitud")));
            exigir("PENDIENTE".equals(pendiente.get("situacion")) && "360002".equals(transcripcion.get("documento"))
                    && transcripcion.get("3006") != null && transcripcion.get("motivo") != null,
                    "Retoma por expediente y versión con transcripción preexistente");
            exigir(tx.leerPendienteCambioEmpresa(9, Integer.parseInt(pendiente.get("id_solicitud"))).isEmpty(),
                    "Otro expediente no puede retomar la pendiente");
            tx.rollback();
        } finally {
            con.close();
        }
    }

    private static void rechazar(List<Map<String, String>> filas, Map<Integer, String> precios,
            Integer id, String valor, String caso) {
        String anterior = precios.put(id, valor);
        try {
            CambioEmpresaCompraHelper.transcribir(new Propuesta(), filas, precios, new BigDecimal("9999999"));
            throw new AssertionError(caso);
        } catch (IllegalArgumentException esperado) {
            System.out.println("OK " + caso);
        } finally {
            precios.put(id, anterior);
        }
    }

    private static Transaccion transaccion(Connection con) throws Exception {
        Class<EditarRequerimientoCompraServiceImpl.Transaccion> tipo = EditarRequerimientoCompraServiceImpl.Transaccion.class;
        Constructor<?> impl = tipo.getDeclaredConstructor(EditarRequerimientoCompraServiceImpl.class, Connection.class);
        impl.setAccessible(true);
        Constructor<Transaccion> fachada = Transaccion.class.getDeclaredConstructor(tipo);
        fachada.setAccessible(true);
        return fachada.newInstance(impl.newInstance(new EditarRequerimientoCompraServiceImpl(), con));
    }

    private static void exigir(boolean valor, String caso) {
        if (!valor) {
            throw new AssertionError(caso);
        }
        System.out.println("OK " + caso);
    }
}
