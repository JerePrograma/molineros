import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrdenSeguimiento;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrdenSeguimiento.ComprobanteOrden;
import ar.com.ospim.compras.requerimientos.service.RequerimientoCompraOrdenSeguimientoServiceImpl;
import ar.com.ospim.util.ConnectionHelper;
import com.mchange.v2.c3p0.AbstractConnectionCustomizer;
import com.mchange.v2.c3p0.ComboPooledDataSource;
import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Cruza facturas, liquidaciones y OP con JDBC real, sin conservar el esquema de prueba. */
public class ComprasOrdenContableJdbcTest {
    private static String base;
    private static int puerto;
    private static String fixture;

    public static void main(String[] args) throws Exception {
        if (args.length != 2 || !args[0].matches("compras_orden_test_contable_[a-z0-9_]+")) {
            throw new IllegalArgumentException("Se requiere una base sintetica de OC y el fixture contable.");
        }
        base = args[0];
        puerto = Integer.parseInt(System.getProperty("compras.test.port", "0"));
        if (puerto <= 0 || puerto > 65535 || puerto == 5432) {
            throw new IllegalArgumentException("Se requiere el puerto exclusivo de la instancia de pruebas.");
        }
        BufferedReader lector = new BufferedReader(new InputStreamReader(new FileInputStream(args[1]), "ISO-8859-1"));
        try {
            StringBuilder texto = new StringBuilder();
            String linea;
            while ((linea = lector.readLine()) != null) texto.append(linea).append('\n');
            fixture = texto.toString();
        } finally { lector.close(); }

        String sqlOrden = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
                "docs/sql/compras/20261120_03_orden_funciones.sql")), "ISO-8859-1");
        int inicio = sqlOrden.indexOf("-- Facturacion de la orden");
        int fin = sqlOrden.lastIndexOf("COMMIT;");
        if (inicio < 0 || fin < inicio) throw new IllegalStateException("No se encontro el bloque contable de la migracion.");
        fixture += "\n" + sqlOrden.substring(inicio, fin);

        ComboPooledDataSource pool = new ComboPooledDataSource();
        Field campo = ConnectionHelper.class.getDeclaredField("datasource");
        campo.setAccessible(true);
        Object anterior = campo.get(null);
        try {
            pool.setDriverClass("org.postgresql.Driver");
            pool.setJdbcUrl("jdbc:postgresql://127.0.0.1:" + puerto + "/" + base);
            pool.setUser(System.getenv("PGUSER") == null ? "postgres" : System.getenv("PGUSER"));
            pool.setPassword(System.getenv("PGPASSWORD"));
            pool.setMinPoolSize(1);
            pool.setInitialPoolSize(1);
            pool.setMaxPoolSize(1);
            pool.setAcquireRetryAttempts(1);
            pool.setCheckoutTimeout(10000);
            pool.setConnectionCustomizerClassName(DatosContables.class.getName());
            campo.set(null, pool);
            comprobar(700, 7, "99111", Boolean.TRUE, true, "100, 101, 110, 111, 112", "200, 201, 202, 207", new String[] {
                "FCP A 0001-000001|2010-01-03|100|3|200|100.5|40.25|2010-01-11",
                "FCP A 0001-000001|2010-01-03|100|3|201|100.5|0|null",
                "FCE A 01-002|2010-01-04|0|0|202|42|42|2010-01-18",
                "null|2010-01-03|0|0|0|null|null|null",
                "null|null|101|11|207|null|null|null",
                "null|null|110|2|0|null|null|null",
                "null|null|111|11|0|null|null|null",
                "null|null|112|2|0|null|null|null"
            });
            comprobarVacio(0, 8, "99111", Boolean.FALSE);
            comprobarVacio(999, 8, "99111", Boolean.FALSE);
            comprobarVacio(700, 7, "99999", Boolean.TRUE);
            comprobar(700, 7, null, Boolean.TRUE, false, "", "", new String[0]);
            comprobar(0, 10, "99111", Boolean.FALSE, true, "102", "", new String[] {
                "null|null|102|1|0|null|null|null"
            });
            comprobarVacio(701, 11, "99111", Boolean.FALSE); // abierto y autorizado
            comprobarVacio(702, 12, "99111", Boolean.FALSE); // cerrado y rechazado
            comprobarVacio(703, 13, "99111", Boolean.TRUE);  // elegible sin comprobante
            comprobarVacio(704, 14, "99111", Boolean.FALSE); // baja del reclamo
            comprobarVacio(705, 15, "99111", Boolean.FALSE); // baja del vinculo
            comprobarVacio(999, 16, "99111", null);          // vinculo sin cabecera real
            comprobarVacio(706, 17, "99111", null);          // incidente del vinculo
            comprobar(707, 18, "99111", Boolean.TRUE, false, "", "", new String[] {
                "FCP A 7-707|2010-02-01,2010-02-03|0|0|0|null|null|null"
            });
            comprobar(708, 19, "99111", Boolean.TRUE, true, "", "", new String[] {
                "FCP A 1-708|null|0|0|0|77|null|null"
            });
            comprobar(709, 20, "99111", Boolean.TRUE, true, "", "", new String[] {
                "FCP A 1-709|2010-02-03|0|0|0|null|null|null"
            });
            comprobar(710, 21, "99111", Boolean.TRUE, true, "", "", new String[] {
                "FCP A 1-710|2010-02-03|0|0|0|25|0|null"
            });
            comprobar(711, 22, "99111", Boolean.TRUE, true, "113", "", new String[] {
                "FCP A 1-711|2010-02-03|113|2|0|88|null|null"
            });
            comprobar(712, 23, "99111", Boolean.TRUE, true, "114", "200", new String[] {
                "FCP A 1-712|2010-02-03|114|2|200|88|70|2010-02-07"
            });
            comprobar(713, 24, "99111", Boolean.TRUE, true, "", "", new String[] {
                "FCP A 0001-00000713|2010-02-03|0|0|0|null|null|null"
            });
            comprobar(714, 25, "99111", Boolean.TRUE, true, "114", "200, 201", new String[] {
                "FCP A 0001-00000714|2010-02-01,2010-02-03,2010-02-04|114|2|200|120|70|2010-02-12",
                "FCP A 0001-00000714|2010-02-01,2010-02-03,2010-02-04|114|2|201|120|50|2010-02-14"
            });
            comprobar(715, 26, null, Boolean.TRUE, true, "", "200", new String[] {
                "FCP B 2-715|2010-02-08|0|0|200|75.25|70|2010-02-10"
            });
            comprobar(716, 27, null, Boolean.TRUE, false, "", "", new String[0]); // presupuesto de otro requerimiento
            comprobar(717, 28, null, Boolean.TRUE, false, "", "", new String[0]); // tipo de documento distinto
            comprobar(718, 29, null, Boolean.TRUE, false, "", "", new String[0]); // CUIT incompleto
            System.out.println("COMPRAS_ORDEN_CONTABLE_JDBC_OK");
        } finally {
            try { campo.set(null, anterior); } finally { pool.close(); }
        }
    }

    /** Un esquema nuevo por lectura, visible solo para la consulta del servicio. */
    public static class DatosContables extends AbstractConnectionCustomizer {
        public void onCheckOut(Connection con, String token) throws Exception {
            con.setAutoCommit(false);
            Statement st = con.createStatement();
            try {
                ResultSet rs = st.executeQuery("SELECT current_database(), host(inet_server_addr()), inet_server_port(), "
                        + "to_regnamespace('compras') IS NULL AND to_regnamespace('autorizaciones') IS NULL "
                        + "AND to_regclass('public.liquidacion') IS NULL");
                try {
                    if (!rs.next() || !base.equals(rs.getString(1)) || !"127.0.0.1".equals(rs.getString(2))
                            || puerto != rs.getInt(3) || !rs.getBoolean(4)) {
                        throw new IllegalStateException("La base local debe estar vacia y ser exclusiva de esta prueba.");
                    }
                } finally { rs.close(); }
                st.execute(fixture);
            } finally { st.close(); }
        }
        public void onCheckIn(Connection con, String token) throws Exception {
            if (!con.getAutoCommit()) con.rollback();
        }
    }

    private static void comprobarVacio(int rp, int orden, String cuit, Boolean elegible) throws Exception {
        comprobar(rp, orden, cuit, elegible, true, "", "", new String[0]);
    }

    private static List<String> idsVisibles(String ids) {
        List<String> resultado = new ArrayList<String>();
        if (ids.length() > 0) resultado.addAll(Arrays.asList(ids.split(", ")));
        Collections.sort(resultado);
        return resultado;
    }

    private static String importe(java.math.BigDecimal valor) {
        return valor == null ? "null" : valor.stripTrailingZeros().toPlainString();
    }

    private static void comprobar(int rp, int orden, String cuit, Boolean elegible, boolean disponible,
            String liquidaciones, String ordenesPago, String[] esperadas) throws Exception {
        RequerimientoCompraOrdenSeguimiento datos = new RequerimientoCompraOrdenSeguimiento();
        datos.setIdOrdenCompra(orden);
        new RequerimientoCompraOrdenSeguimientoServiceImpl().cargarComprobantes(datos, rp, cuit);
        if (disponible != datos.isConsultaContableDisponible()) {
            throw new AssertionError("Disponibilidad contable inesperada para OC " + orden);
        }
        Boolean resultadoRp = datos.getRpCerradoAutorizado();
        if (elegible == null ? resultadoRp != null : !elegible.equals(resultadoRp)) {
            throw new AssertionError("RP elegible de OC " + orden + ": esperado " + elegible + ", obtenido " + resultadoRp);
        }
        if (!idsVisibles(liquidaciones).equals(idsVisibles(datos.getLiquidacionesVisibles()))
                || !idsVisibles(ordenesPago).equals(idsVisibles(datos.getOrdenesPagoVisibles()))) {
            throw new AssertionError("Referencias contables de OC " + orden + ": "
                    + datos.getLiquidacionesVisibles() + " / " + datos.getOrdenesPagoVisibles());
        }
        List<String> filas = new ArrayList<String>();
        SimpleDateFormat fecha = new SimpleDateFormat("yyyy-MM-dd");
        Set<String> grupos = new HashSet<String>();
        String grupoAnterior = null;
        for (ComprobanteOrden c : datos.getComprobantes()) {
            Date[] fechasFactura = c.getFechasFactura();
            Date fechaUnica = c.getFechaFactura();
            if (fechasFactura.length == 1 ? !fechasFactura[0].equals(fechaUnica) : fechaUnica != null) {
                throw new AssertionError("Fecha individual incompatible con las fechas del RP para OC " + orden);
            }
            StringBuilder dias = new StringBuilder();
            for (Date dia : fechasFactura) {
                if (dias.length() > 0) dias.append(',');
                dias.append(fecha.format(dia));
            }
            String grupo = c.getFactura() + "|" + (dias.length() == 0 ? "null" : dias.toString());
            if (!grupo.equals(grupoAnterior) && !grupos.add(grupo)) {
                throw new AssertionError("Los datos del mismo comprobante deben mostrarse juntos en la OC " + orden);
            }
            grupoAnterior = grupo;
            filas.add(grupo
                    + "|" + c.getIdLiquidacion() + "|" + c.getEstadoLiquidacion() + "|" + c.getIdOrdenPago()
                    + "|" + importe(c.getImporteComprobante()) + "|" + importe(c.getImportePagado())
                    + "|" + (c.getFechaTransferencia() == null ? "null" : fecha.format(c.getFechaTransferencia())));
        }
        List<String> esperado = Arrays.asList(esperadas);
        Collections.sort(filas);
        Collections.sort(esperado);
        if (!esperado.equals(filas)) {
            throw new AssertionError("RP " + rp + ", OC " + orden + ": esperado " + esperado + ", obtenido " + filas);
        }
    }
}
