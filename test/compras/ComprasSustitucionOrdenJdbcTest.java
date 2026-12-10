package ar.com.ospim.compras.requerimientos.service;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;

/** Corre con la semilla de sustitucion_orden_adjudicado_test.sql en PostgreSQL 9.6. */
public class ComprasSustitucionOrdenJdbcTest {
    private static final byte[] PDF = new byte[] {37, 80, 68, 70, 45, 49, 46, 52};
    private static final String INSERTAR = "INSERT INTO compras.orden_compra "
            + "(id_orden_compra,id_requerimiento,id_presupuesto,alta_fecha,version_edicion,id_rp,tipo,prestador,cuit) "
            + "VALUES(97,1401,503,now(),0,71,1,20,'30333333334')";

    private static void exigir(boolean cumple, String mensaje) {
        if (!cumple) throw new IllegalStateException(mensaje);
    }

    private static boolean existe(Statement sentencia, String sql) throws SQLException {
        ResultSet rs = sentencia.executeQuery(sql);
        try {
            return rs.next();
        } finally {
            rs.close();
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2 || !args[0].matches("[0-9]{1,5}")
                || !args[1].matches("compras_test_sustitucion_orden[a-z0-9_]*")) {
            throw new IllegalArgumentException("Indique puerto local y nombre de la base aislada de sustitucion.");
        }
        Class.forName("org.postgresql.Driver");
        Connection con = DriverManager.getConnection("jdbc:postgresql://127.0.0.1:" + args[0] + "/" + args[1], "postgres", "");
        try {
            con.setAutoCommit(false);
            Statement s = con.createStatement();
            try {
                exigir(existe(s, "SELECT 1 WHERE current_database() LIKE 'compras_test_sustitucion_orden%'"
                        + " AND to_regclass('compras.fixture_sustitucion_orden') IS NOT NULL"), "Falta la fixture aislada.");
                RequerimientoCompraOrdenServiceUtil.Transaccion tx = RequerimientoCompraOrdenServiceUtil.usarTransaccion(con);
                Connection financiera = DriverManager.getConnection(con.getMetaData().getURL(),"postgres","");
                try {
                    financiera.setAutoCommit(false);
                    Statement actividad = financiera.createStatement();
                    try {
                        actividad.executeUpdate("INSERT INTO public.liquidacion VALUES(91,10,now(),NULL)");
                        boolean ocupado = false;
                        try {
                            tx.archivarParaSustitucion(1401,91,3,"abm","Anterior",PDF);
                        } catch (IllegalArgumentException e) {
                            ocupado = e.getCause() instanceof SQLException
                                    && "55P03".equals(((SQLException)e.getCause()).getSQLState())
                                    && e.getMessage().indexOf("reintentar") >= 0;
                        }
                        exigir(ocupado, "No identifica la escritura contable concurrente para reintentar.");
                        con.rollback();
                    } finally {
                        actividad.close();
                    }
                } finally {
                    try {
                        financiera.rollback();
                    } finally {
                        financiera.close();
                    }
                }

                tx.archivarParaSustitucion(1401,91,3,"abm","Anterior",PDF);
                s.executeUpdate(INSERTAR);
                boolean rechazado = false;
                try {
                    tx.completarSustitucion(1401,91,97,999,"abm");
                } catch (SQLException e) {
                    if (!"P0001".equals(e.getSQLState())) throw e;
                    rechazado = true;
                }
                exigir(rechazado, "Acepto una OC con otro presupuesto.");
                con.rollback();
                exigir(existe(s, "SELECT 1 FROM compras.orden_compra WHERE id_orden_compra=91 AND baja_fecha IS NULL "
                        + "AND version_edicion=3 AND fecha_email_proveedor IS NOT NULL"), "La OC inicial no se restauro.");
                exigir(!existe(s,"SELECT 1 FROM compras.orden_compra WHERE id_orden_compra=97")
                        && !existe(s,"SELECT 1 FROM compras.orden_compra_sustitucion WHERE id_orden_anterior=91"), "Rollback incompleto.");

                tx.archivarParaSustitucion(1401,91,3,"abm","Anterior",PDF);
                s.executeUpdate(INSERTAR);
                tx.completarSustitucion(1401,91,97,503,"abm");
                s.execute("SET CONSTRAINTS ALL IMMEDIATE");
                ResultSet rs = s.executeQuery("SELECT a.pdf_original FROM compras.orden_compra_sustitucion a "
                        + "JOIN compras.orden_compra n ON n.id_orden_compra=a.id_orden_nueva "
                        + "JOIN compras.requerimiento r ON r.id_requerimiento=n.id_requerimiento "
                        + "WHERE a.id_orden_anterior=91 AND n.id_orden_compra=97 AND n.id_rp=71 AND r.estado=8 "
                        + "AND a.proveedor='Anterior' AND n.fecha_email_proveedor IS NULL");
                try {
                    exigir(rs.next() && Arrays.equals(PDF, rs.getBytes(1)), "La nueva OC o el archivo difieren del cotejo.");
                } finally {
                    rs.close();
                }
            } finally {
                s.close();
            }
        } finally {
            try {
                con.rollback();
            } finally {
                con.close();
            }
        }
        System.out.println("COMPRAS_SUSTITUCION_ORDEN_JDBC_OK");
    }
}
