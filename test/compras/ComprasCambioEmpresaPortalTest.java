import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.helper.CambioEmpresaCompraHelper;
import ar.com.ospim.compras.requerimientos.helper.CambioEmpresaCompraHelper.Formulario;
import ar.com.ospim.compras.requerimientos.helper.CambioEmpresaCompraHelper.Propuesta;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceImpl;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion;
import com.liferay.portal.model.impl.UserImpl;
import com.liferay.portal.theme.ThemeDisplay;
import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.LinkedHashMap;
import java.util.Map;

/** Lectura del catálogo persistido y revisión por el Helper público, sin almacén de archivos ni sesión Liferay. */
public class ComprasCambioEmpresaPortalTest {
    private static class Caso extends CambioEmpresaCompraHelper {
        String conexion;
        String version = "1.0";
        protected Transaccion abrir() throws Exception {
            Connection con = DriverManager.getConnection(conexion, "postgres", "");
            con.setAutoCommit(false);
            Class<EditarRequerimientoCompraServiceImpl.Transaccion> clase = EditarRequerimientoCompraServiceImpl.Transaccion.class;
            Constructor<?> impl = clase.getDeclaredConstructor(EditarRequerimientoCompraServiceImpl.class, Connection.class);
            impl.setAccessible(true);
            Constructor<Transaccion> fachada = Transaccion.class.getDeclaredConstructor(clase);
            fachada.setAccessible(true);
            return fachada.newInstance(impl.newInstance(new EditarRequerimientoCompraServiceImpl(), con));
        }
        protected void validarAcceso(int id, ThemeDisplay tema) { }
        protected void validarEmpresa(Transaccion tx, RequerimientoCompraPresupuesto doc) { }
        protected BigDecimal maximoImporte(Transaccion tx) { return new BigDecimal("9000000"); }
        protected void leerRespaldo(RequerimientoCompraPresupuesto doc, ThemeDisplay tema, Propuesta p) {
            p.archivo = doc.getDlFileEntryId().longValue();
            p.version = version;
            p.sha = "1234567890abcdef1234567890abcdef1234567890abcdef1234567890abcdef";
        }
    }

    private static void prepararSectorEnFixture(String url) throws Exception {
        Connection con = DriverManager.getConnection(url, "postgres", "");
        try {
            con.setAutoCommit(false);
            java.sql.Statement sql = con.createStatement();
            try {
                // La fixture de carreras usa un único sector para ambos circuitos de compra.
                // Este clon representa su variante de Sistemas, con las mismas tres cotizaciones de empresa.
                sql.executeUpdate("UPDATE compras.sector_requerimiento SET descripcion='SISTEMAS' "
                        + "WHERE id_sector=(SELECT id_sector FROM compras.requerimiento WHERE id_requerimiento=36) "
                        + "AND descripcion='PRESTACIONES MEDICAS'");
            } finally {
                sql.close();
            }
            con.commit();
        } finally {
            con.close();
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2 || !args[0].matches("compras_test_empresa_java_[a-z0-9]+") || !args[1].matches("[0-9]{1,5}")) {
            throw new IllegalArgumentException("Indique el clon de la fixture de empresa y su puerto local.");
        }
        Class.forName("org.postgresql.Driver");
        Caso helper = new Caso();
        helper.conexion = "jdbc:postgresql://127.0.0.1:" + args[1] + "/" + args[0];

        prepararSectorEnFixture(helper.conexion);
        final UserImpl user = new UserImpl();
        user.setUserId(72L);
        user.setScreenName("qa_empresa_portal");
        ThemeDisplay tema = new ThemeDisplay() {
            public com.liferay.portal.model.User getUser() { return user; }
            public long getUserId() { return user.getUserId(); }
        };
        Formulario inicio = helper.consultar(36, 0, tema);
        if (inicio.anterior == null || !inicio.anterior.isCotizacionEmpresa() || !inicio.anterior.isEmpresaAdjudicada()
                || inicio.anterior.getIdRequerimientoPresupuesto().intValue() != 360001 || inicio.alternativas.size() < 2) {
            throw new AssertionError("El catálogo de empresas debe cargar el adjudicado y sus alternativas");
        }
        for (RequerimientoCompraPresupuesto p : inicio.alternativas) {
            if (!p.isCotizacionEmpresa() || p.isPresupuestoPrestador()) throw new AssertionError("Tipo de documento erróneo");
        }
        System.out.println("OK consulta pública, ganador y alternativas desde el catálogo de empresas, tipo 3");
        int solicitud = Integer.parseInt(inicio.historial.get(0).get("id_solicitud"));
        Formulario reanudado = helper.consultar(36, solicitud, tema);
        Map<Integer, String> importes = new LinkedHashMap<Integer, String>();
        importes.put(Integer.valueOf(3006), reanudado.transcripcion.get("3006"));
        Propuesta vista = helper.revisar(36, 360002, reanudado.transcripcion.get("motivo"), importes, tema);
        if (vista.archivo <= 0 || !"1.0".equals(vista.version) || vista.area == null || vista.area.length() == 0) {
            throw new AssertionError("Falta documento o área antes de confirmar");
        }
        helper.version = "2.0";
        try {
            helper.confirmar(vista, tema);
            throw new AssertionError("Se aceptó una versión documental posterior");
        } catch (IllegalArgumentException esperado) {
            if (esperado.getMessage().indexOf("presupuesto") < 0) throw esperado;
        }
        Formulario despues = helper.consultar(36, solicitud, tema);
        if (!despues.anterior.getIdRequerimientoPresupuesto().equals(inicio.anterior.getIdRequerimientoPresupuesto())
                || despues.historial.size() != inicio.historial.size()) {
            throw new AssertionError("El rechazo alteró el adjudicado o el historial");
        }
        System.out.println("OK retoma, motivo almacenado, cambio de versión y rechazo íntegro");
    }
}
