package ar.com.ospim.compras.requerimientos.service;

import ar.com.ospim.liquidaciones.services.PrestadorServiceUtil;
import ar.com.ospim.util.ConnectionHelper;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Date;

public class OrdenCompraCorreoServiceImpl {

    public static final class Estado {
        private final String estado;
        private final Date fechaEmailProveedor;

        public Estado(String estado, Date fechaEmailProveedor) {
            this.estado = estado;
            this.fechaEmailProveedor = fechaEmailProveedor == null ? null : new Date(fechaEmailProveedor.getTime());
        }

        public String getEstado() { return estado; }
        public Date getFechaEmailProveedor() { return fechaEmailProveedor == null ? null : new Date(fechaEmailProveedor.getTime()); }
    }

    public Estado consultar(int idRequerimiento, int idOrden) throws Exception {
        Connection con = abrirConexion();
        try {
            PreparedStatement consulta = con.prepareStatement(
                    "SELECT fecha_email_proveedor, estado FROM compras.orden_estado_mail_proveedor(?, ?)");
            try {
                consulta.setInt(1, idRequerimiento);
                consulta.setInt(2, idOrden);
                ResultSet rs = consulta.executeQuery();
                try {
                    if (!rs.next()) return null;
                    Estado resultado = new Estado(rs.getString("estado"), rs.getTimestamp("fecha_email_proveedor"));
                    if (rs.next()) throw new SQLException("Resultado de correo de OC duplicado.");
                    return resultado;
                } finally { rs.close(); }
            } finally { consulta.close(); }
        } finally { con.close(); }
    }

    public String obtenerEmailOrdenCompra(int idPrestador) throws Exception {
        Connection con = abrirConexion();
        try {
            return PrestadorServiceUtil.obtenerEmailOrdenCompra(con, idPrestador);
        } finally { con.close(); }
    }

    public boolean reservar(int idRequerimiento, int idOrden, int version, int idPrestador,
            String token, String usuario) throws Exception {
        Connection con = abrirConexion();
        try {
            PreparedStatement reserva = con.prepareStatement(
                    "SELECT compras.orden_reservar_mail_proveedor(?, ?, ?, ?, ?, ?)");
            try {
                reserva.setInt(1, idRequerimiento);
                reserva.setInt(2, idOrden);
                reserva.setInt(3, version);
                reserva.setInt(4, idPrestador);
                reserva.setString(5, token);
                reserva.setString(6, usuario);
                return FuncionesComprasJdbc.leerFilasAfectadas(reserva) == 1;
            } finally { reserva.close(); }
        } finally { con.close(); }
    }

    public boolean finalizar(int idRequerimiento, int idOrden, String token, String estado) throws Exception {
        Connection con = abrirConexion();
        try {
            PreparedStatement resultado = con.prepareStatement(
                    "SELECT compras.orden_finalizar_mail_proveedor(?, ?, ?, ?)");
            try {
                resultado.setInt(1, idRequerimiento);
                resultado.setInt(2, idOrden);
                resultado.setString(3, token);
                resultado.setString(4, estado);
                return FuncionesComprasJdbc.leerFilasAfectadas(resultado) == 1;
            } finally { resultado.close(); }
        } finally { con.close(); }
    }

    // Cada llamada consiste en una sola sentencia atomica. La reserva queda confirmada antes de SMTP.
    private Connection abrirConexion() throws SQLException {
        Connection con = ConnectionHelper.getConnection();
        if (con == null) throw new SQLException("Falta la conexion de Compras para el correo de OC.");
        try {
            if (!con.getAutoCommit()) throw new SQLException("La reserva requiere una conexion con autocommit.");
            return con;
        } catch (SQLException e) {
            con.close();
            throw e;
        }
    }
}
