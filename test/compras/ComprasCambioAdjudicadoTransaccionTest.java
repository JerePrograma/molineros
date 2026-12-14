import ar.com.ospim.compras.requerimientos.beans.CambioAdjudicadoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.helper.CambioAdjudicadoCompraHelper;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceImpl;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.sql.Connection;
import com.mchange.v2.c3p0.ComboPooledDataSource;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.List;

/** Fixture aislada de solicitud_cambio_adjudicado_test.sql, con el aplicador de RP simulado en PG. */
public class ComprasCambioAdjudicadoTransaccionTest {
    private static final CambioAdjudicadoCompraHelper helper = new CambioAdjudicadoCompraHelper();

    public static void main(String[] args) throws Exception {
        if (args.length != 2 || !args[0].matches("compras_cambio_adj_test_[0-9]+") || !args[1].matches("[0-9]{1,5}")) {
            throw new IllegalArgumentException("Indique la base temporal y el puerto local.");
        }
        final int puertoPrueba=Integer.parseInt(args[1]);
        System.setSecurityManager(new SecurityManager() {
            public void checkPermission(java.security.Permission permiso) { }
            public void checkPermission(java.security.Permission permiso,Object contexto) { }
            public void checkConnect(String host,int puerto) {
                if (!"127.0.0.1".equals(host) || (puerto!=-1 && puerto!=puertoPrueba)) {
                    throw new SecurityException("La prueba solo permite el PostgreSQL local indicado.");
                }
            }
            public void checkConnect(String host,int puerto,Object contexto) { checkConnect(host,puerto); }
        });
        Class.forName("org.postgresql.Driver");
        ComboPooledDataSource pool = new ComboPooledDataSource();
        pool.setJdbcUrl("jdbc:postgresql://127.0.0.1:" + args[1] + "/" + args[0]);
        pool.setUser("postgres");
        pool.setMinPoolSize(1);
        pool.setInitialPoolSize(1);
        pool.setMaxPoolSize(1);
        Connection con = null;
        try {
            con = pool.getConnection();
            exigir("com.mchange.v2.c3p0.impl.NewProxyConnection".equals(con.getClass().getName()),
                    "La transaccion debe usar el proxy c3p0 del portal");
            con.setAutoCommit(false);
            Transaccion tx = transaccion(con);
            probarArraysRectificacion(tx, con);
            CambioAdjudicadoCompra c = propuesta("a", "abm_inicial");
            c.setAreaPendiente("Liquidaciones");
            c.setConsecuencia("Pago imputado");
            c.setSituacion("PENDIENTE");
            guardar(tx, c);
            int solicitud = c.getIdSolicitud();
            tx.commit();
            List<CambioAdjudicadoCompra> historial = tx.listarCambiosAdjudicado(1002);
            exigir(historial.size() == 1 && historial.get(0).getDetallesAnteriores().size() == 2
                    && historial.get(0).getDetallesNuevos().get(0).getPrecioTotalEstimado().compareTo(new BigDecimal("35")) == 0
                    && cantidad(con, "SELECT count(*) FROM compras.fixture_aplicacion") == 0, "Pendiente, sin aplicación en RP");
            Method repetida = CambioAdjudicadoCompraHelper.class.getDeclaredMethod("buscarConfirmada", List.class, Integer.TYPE, String.class);
            repetida.setAccessible(true);
            exigir(repetida.invoke(helper, historial, Integer.valueOf(31), c.getRevision()) == historial.get(0)
                    && repetida.invoke(helper, historial, Integer.valueOf(99), c.getRevision()) == null, "Doble envío y otro destino");

            CambioAdjudicadoCompra retoma = propuesta("c", "abm_falla");
            retoma.setIdSolicitud(solicitud);
            try {
                guardar(tx, retoma);
                throw new AssertionError("La finalización inyectada debía fallar");
            } catch (java.sql.SQLException esperado) {
                tx.rollback();
            }
            exigir(cantidad(con, "SELECT count(*) FROM compras.fixture_aplicacion") == 0
                    && "PENDIENTE".equals(tx.listarCambiosAdjudicado(1002).get(0).getSituacion()), "Rollback posterior al RP");
            retoma.setUsuario("abm_resuelve");
            guardar(tx, retoma);
            tx.commit();
            historial = tx.listarCambiosAdjudicado(1002);
            CambioAdjudicadoCompra finalizada = historial.get(0);
            exigir(historial.size() == 1 && "APLICADA".equals(finalizada.getSituacion())
                    && finalizada.getIdSolicitud() == solicitud && "abm_inicial".equals(finalizada.getUsuario())
                    && "abm_resuelve".equals(finalizada.getUsuarioResolucion())
                    && "Motivo abm_inicial".equals(finalizada.getMotivo()), "Resolución conserva el origen");
            exigir(repetida.invoke(helper, historial, Integer.valueOf(31), retoma.getRevision()) == finalizada
                    && cantidad(con, "SELECT count(*) FROM compras.fixture_aplicacion WHERE id_rp=81 AND id_prestador=31 "
                    + "AND ids=ARRAY[701,702] AND cantidades=ARRAY[1,NULL] AND unitarios=ARRAY[35,NULL]::numeric[]") == 1,
                    "Nueva oferta efectiva una vez y segundo renglón omitido explícitamente");
            System.out.println("JAVA_PG_OK pendientes, importes, retoma, idempotencia, rollback, renglones y auditoria");
        } finally {
            try {
                if (con != null) con.close();
            } finally {
                pool.close();
            }
        }
    }

    private static void probarArraysRectificacion(Transaccion tx, Connection con) throws Exception {
        RequerimientoCompraDetalle primero = detalle(804, 3, 0);
        primero.setPrecioUnitarioEstimado(new BigDecimal("1234567890.01"));
        List<RequerimientoCompraDetalle> filas = Arrays.asList(primero, detalle(702,0,0), detalle(701,2,7));
        exigir("128|58296|{804,702,701}|{3,NULL,2}".equals(tx.impedimentoPrestacionesCambio(128, 58296, filas)),
                "La previsualizacion debe conservar orden y omisiones");
        exigir("128|58296|{}|{}".equals(tx.impedimentoPrestacionesCambio(128, 58296,
                Collections.<RequerimientoCompraDetalle>emptyList())), "Previsualizacion sin renglones");
        tx.aplicarCambioAdjudicadoRp(128, 58296, 10, 11, 2624, filas, "fixture");
        exigir(cantidad(con, "SELECT count(*) FROM compras.fixture_aplicacion WHERE id_requerimiento=128 "
                + "AND id_rp=58296 AND id_documento=2624 AND ids=ARRAY[804,702,701] AND cantidades=ARRAY[3,NULL,2] "
                + "AND unitarios=ARRAY[1234567890.01,NULL,7]::numeric[]") == 1, "Aplicacion en RP de los mismos renglones");
        String motivo = "Ajustar oferta, con 'comillas' y {llaves}";
        Map<String,String> empresa = tx.iniciarCambioEmpresa(128, 2624, "rev", "ver", "sha", "fixture", motivo,
                new Integer[]{17,null,5}, new BigDecimal[]{new BigDecimal("42.012300"),null,new BigDecimal("1E+4")});
        exigir("{17,NULL,5}".equals(empresa.get("ids")) && "{42.012300,NULL,10000}".equals(empresa.get("unitarios"))
                && motivo.equals(empresa.get("motivo")),
                "El inicio de cambio de empresa conserva precision, escala y nulos");
        empresa = tx.iniciarCambioEmpresa(128, 2624, "rev", "ver", "sha", "fixture", "rectificacion",
                new Integer[0], new BigDecimal[0]);
        exigir("{}".equals(empresa.get("ids")) && "{}".equals(empresa.get("unitarios")), "Arrays vacios de empresa");
        empresa = tx.iniciarCambioEmpresa(128, 2624, "rev", "ver", "sha", "fixture", motivo, null, null);
        exigir(empresa.containsKey("ids") && empresa.get("ids") == null && empresa.containsKey("unitarios")
                && empresa.get("unitarios") == null, "Arrays SQL nulos de empresa");
        tx.rollback();
    }

    private static Transaccion transaccion(Connection con) throws Exception {
        Class<EditarRequerimientoCompraServiceImpl.Transaccion> tipo = EditarRequerimientoCompraServiceImpl.Transaccion.class;
        Constructor<?> impl = tipo.getDeclaredConstructor(EditarRequerimientoCompraServiceImpl.class, Connection.class);
        impl.setAccessible(true);
        Constructor<Transaccion> fachada = Transaccion.class.getDeclaredConstructor(tipo);
        fachada.setAccessible(true);
        return fachada.newInstance(impl.newInstance(new EditarRequerimientoCompraServiceImpl(), con));
    }

    private static void guardar(Transaccion tx, CambioAdjudicadoCompra c) throws Exception {
        Method metodo = CambioAdjudicadoCompraHelper.class.getDeclaredMethod("guardarPropuesta", Transaccion.class, CambioAdjudicadoCompra.class);
        metodo.setAccessible(true);
        try {
            metodo.invoke(helper, tx, c);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof Exception) throw (Exception)e.getCause();
            throw e;
        }
    }

    private static int cantidad(Connection con, String sql) throws Exception {
        Statement stmt = con.createStatement();
        try {
            ResultSet rs = stmt.executeQuery(sql);
            rs.next();
            return rs.getInt(1);
        } finally {
            stmt.close();
        }
    }

    private static CambioAdjudicadoCompra propuesta(String letra, String usuario) {
        CambioAdjudicadoCompra c = new CambioAdjudicadoCompra();
        c.setIdRequerimiento(1002);
        c.setIdAnterior(30);
        c.setIdNuevo(31);
        c.setIdPresupuesto(231);
        c.setIdRp(81);
        c.setSituacion("APLICADA");
        c.setConsecuencia("Conserva autorización");
        c.setProveedorAnterior("Primero");
        c.setProveedorNuevo("Segundo");
        c.setTotalAnterior(new BigDecimal("32"));
        c.setTotalNuevo(new BigDecimal("35"));
        c.setDetallesAnteriores(Arrays.asList(detalle(701,1,30),detalle(702,1,2)));
        c.setDetallesNuevos(Arrays.asList(detalle(701,1,35),detalle(702,0,0)));
        char[] huella = new char[64];
        Arrays.fill(huella, letra.charAt(0));
        c.setRevision(new String(huella));
        Arrays.fill(huella, 'b');
        c.setRevisionComercial(new String(huella));
        c.setMotivo("Motivo " + usuario);
        c.setUsuario(usuario);
        return c;
    }

    private static RequerimientoCompraDetalle detalle(int id, int cantidad, int precio) {
        RequerimientoCompraDetalle d = new RequerimientoCompraDetalle(Integer.valueOf(id));
        d.setIdPrestacion(Integer.valueOf(id + 100));
        d.setDescripcionItem("Renglón " + id);
        d.setCantidad(Integer.valueOf(cantidad));
        d.setPrecioUnitarioEstimado(BigDecimal.valueOf(precio));
        d.setPrecioTotalEstimado(BigDecimal.valueOf(cantidad * precio));
        return d;
    }

    private static void exigir(boolean condicion, String caso) {
        if (!condicion) throw new AssertionError(caso);
    }
}
