package ar.com.ospim.compras.requerimientos.service;

import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativaDetalle;
import ar.com.ospim.util.ConnectionHelper;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class RequerimientoCompraComparativaServiceImpl {

    public List<RequerimientoCompraComparativa> listar(int idRequerimiento)
            throws Exception {
        return listar(idRequerimiento, 0);
    }

    public List<RequerimientoCompraComparativa> listar(int idRequerimiento,
            int idPrestador) throws Exception {
        Connection con = ConnectionHelper.getConnection();
        try {
            return listar(con, idRequerimiento, idPrestador);
        } finally {
            ConnectionHelper.cerrar(con);
        }
    }

    public List<RequerimientoCompraComparativa> listar(Connection con, int idRequerimiento,
            int idPrestador) throws Exception {
        return listar(con, idRequerimiento, idPrestador, false);
    }

    public List<RequerimientoCompraDetalle> listarOmitidosOfertados(int idRequerimiento, int ganador)
            throws Exception {
        Connection con = ConnectionHelper.getConnection();
        try {
            return listarOmitidosOfertados(con, idRequerimiento, ganador);
        } finally {
            ConnectionHelper.cerrar(con);
        }
    }

    public List<RequerimientoCompraDetalle> listarOmitidosOfertados(Connection con, int idRequerimiento, int ganador)
            throws Exception {
        return listarOmitidos(con, idRequerimiento, ganador, false);
    }

    List<RequerimientoCompraDetalle> listarOmitidos(Connection con, int idRequerimiento, int ganador,
            boolean incluirSinOferta) throws Exception {
        List<RequerimientoCompraDetalle> detalles = new ArrayList<RequerimientoCompraDetalle>();
        PreparedStatement stmt = null;
        try {
            stmt = con.prepareStatement(incluirSinOferta
                    ? "SELECT * FROM compras.listar_omitidos_rectificacion_cotizaciones(?, ?)"
                    : "SELECT * FROM compras.listar_omitidos_ofertados_comparativa(?, ?)");
            stmt.setInt(1, idRequerimiento);
            stmt.setInt(2, ganador);
            ResultSet rs = stmt.executeQuery();
            try {
                while (rs.next()) {
                    RequerimientoCompraDetalle d = new RequerimientoCompraDetalle(Integer.valueOf(rs.getInt("id_detalle")));
                    d.setIdRequerimientoCompra(idRequerimiento);
                    d.setIdPrestacion(Integer.valueOf(rs.getInt("id_prestacion")));
                    d.setIdPrestador(Integer.valueOf(ganador));
                    d.setCodigoNomenclador(rs.getString("codigo"));
                    d.setCodigoItem(rs.getString("codigo"));
                    d.setDescripcionItem(rs.getString("descripcion"));
                    d.setCantidad(Integer.valueOf(0));
                    d.setPrecioUnitarioEstimado(java.math.BigDecimal.ZERO);
                    detalles.add(d);
                }
            } finally {
                rs.close();
            }
            return detalles;
        } finally {
            ConnectionHelper.cerrar(stmt);
        }
    }

    public List<RequerimientoCompraComparativa> listarParaRecuperacion(int idRequerimiento)
            throws Exception {
        Connection con = ConnectionHelper.getConnection();
        try {
            return listarParaRecuperacion(con, idRequerimiento);
        } finally {
            ConnectionHelper.cerrar(con);
        }
    }

    public List<RequerimientoCompraComparativa> listarParaRecuperacion(Connection con,
            int idRequerimiento) throws Exception {
        return listar(con, idRequerimiento, 0, true);
    }

    private List<RequerimientoCompraComparativa> listar(Connection con, int idRequerimiento,
            int idPrestador, boolean recuperacion) throws Exception {
        PreparedStatement stmt = null;
        List<RequerimientoCompraComparativa> resultado =
                new ArrayList<RequerimientoCompraComparativa>();
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.listar_comparativas(?, ?, ?)");
            stmt.setInt(1, idRequerimiento);
            stmt.setInt(2, idPrestador);
            stmt.setBoolean(3, recuperacion);
            ResultSet rs = stmt.executeQuery();
            try {
                while (rs.next()) {
                    RequerimientoCompraComparativa c = RequerimientoCompraComparativa.paraMapeo();
                    c.setIdComparativa(rs.getInt("id_comparativa"));
                    c.setIdRequerimiento(idRequerimiento);
                    c.setIdPrestador(rs.getInt("prestador_id"));
                    c.setPrestador(rs.getString("descripcion"));
                    if (c.getIdComparativa() > 0) {
                        c.setFechaPresupuesto(rs.getDate("fecha_presupuesto"));
                        int pago = rs.getInt("forma_pago");
                        c.setFormaPago(rs.wasNull() ? null : Integer.valueOf(pago));
                        c.setPlazoEntrega(rs.getString("plazo_entrega"));
                        int validez = rs.getInt("validez_presupuesto");
                        c.setValidezPresupuesto(rs.wasNull() ? null : Integer.valueOf(validez));
                        c.setEnvio(rs.getString("envio"));
                        c.setIva(rs.getBigDecimal("iva"));
                        c.setIibb(rs.getBigDecimal("iibb"));
                    }
                    resultado.add(c);
                }
            } finally {
                rs.close();
            }
            stmt.close();
            stmt = con.prepareStatement(recuperacion
                    ? "SELECT * FROM compras.listar_detalles_comparativa_reparables(?, ?)"
                    : "SELECT d.*, compras.es_precio_anterior_renglon(d.id_detalle) AS precio_anterior"
                            + " FROM compras.listar_detalles_comparativa(?, ?) d");
            for (RequerimientoCompraComparativa c : resultado) {
                if (c.getIdComparativa() == 0) {
                    continue;
                }
                stmt.setInt(1, c.getIdComparativa());
                if (recuperacion || idPrestador > 0) {
                    stmt.setInt(2, idRequerimiento);
                } else {
                    stmt.setNull(2, Types.INTEGER);
                }
                rs = stmt.executeQuery();
                try {
                    while (rs.next()) {
                        RequerimientoCompraComparativaDetalle d =
                                new RequerimientoCompraComparativaDetalle();
                        d.setIdDetalle(rs.getInt("id_detalle"));
                        d.setIdPrestacion(rs.getInt("id_prestacion"));
                        d.setPrecioAnterior(!recuperacion && rs.getBoolean("precio_anterior"));
                        if (!d.isPrecioAnterior()) {
                            int cantidad = rs.getInt("cantidad");
                            d.setCantidad(rs.wasNull() ? null : Integer.valueOf(cantidad));
                            d.setImporteUnitario(rs.getBigDecimal("importe_unitario"));
                        }
                        d.setBajaReal(rs.getBoolean("baja_real"));
                        if (recuperacion) {
                            d.setCodigo(rs.getString("codigo"));
                            d.setPrestacion(rs.getString("descripcion"));
                        }
                        c.getDetalles().add(d);
                    }
                } finally {
                    rs.close();
                }
            }
            return resultado;
        } finally {
            ConnectionHelper.cerrar(stmt);
        }
    }

    public void guardar(List<RequerimientoCompraComparativa> comparativas,
            List<Integer> detallesVaciados, String usuario) throws Exception {
        new ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraComparativaHelper()
                .guardarDatosValidados(comparativas, detallesVaciados, usuario);
    }

    public void guardarDatos(Connection con,
            List<RequerimientoCompraComparativa> comparativas,
            List<Integer> detallesVaciados, String usuario) throws Exception {
            usuario = new ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceImpl()
                    .resolverUsuarioAuditoria(con, usuario);
            for (RequerimientoCompraComparativa c : comparativas) {
                guardarCabecera(con, c, usuario);
                for (RequerimientoCompraComparativaDetalle d : c.getDetalles()) {
                    guardarDetalle(con, c.getIdComparativa(), d, usuario);
                }
            }
            PreparedStatement stmt = con.prepareStatement(
                    "SELECT compras.eliminar_detalle_comparativa(?)");
            try {
                for (Integer id : detallesVaciados) {
                    stmt.setInt(1, id.intValue());
                    stmt.executeQuery().close();
                }
            } finally {
                stmt.close();
            }
    }

    private void guardarCabecera(Connection con, RequerimientoCompraComparativa c,
            String usuario) throws Exception {
        boolean alta = c.getIdComparativa() == 0;
        PreparedStatement stmt = con.prepareStatement(
                "SELECT * FROM compras.guardar_cabecera_comparativa(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
        try {
            stmt.setDate(1, c.getFechaPresupuesto() == null ? null
                    : new java.sql.Date(c.getFechaPresupuesto().getTime()));
            stmt.setObject(2, c.getFormaPago(), Types.INTEGER);
            stmt.setString(3, c.getPlazoEntrega());
            stmt.setObject(4, c.getValidezPresupuesto(), Types.INTEGER);
            stmt.setString(5, c.getEnvio());
            stmt.setBigDecimal(6, c.getIva());
            stmt.setBigDecimal(7, c.getIibb());
            stmt.setString(8, usuario);
            stmt.setInt(9, c.getIdRequerimiento());
            stmt.setInt(10, c.getIdPrestador());
            stmt.setInt(11, c.getIdComparativa());
            ResultSet rs = stmt.executeQuery();
            try {
                if (!rs.next()) {
                    throw new SQLException(alta ? "No se obtuvo la cabecera de la comparativa."
                            : "No se pudo actualizar la cabecera de la comparativa.");
                }
                if (alta) {
                    c.setIdComparativa(rs.getInt(1));
                }
            } finally {
                rs.close();
            }
        } finally {
            stmt.close();
        }
    }

    private void guardarDetalle(Connection con, int idComparativa,
            RequerimientoCompraComparativaDetalle d, String usuario) throws Exception {
        PreparedStatement stmt = con.prepareStatement(
                "SELECT * FROM compras.guardar_detalle_comparativa(?, ?, ?, ?, ?, ?)");
        try {
            stmt.setObject(1, d.getCantidad(), Types.INTEGER);
            stmt.setBigDecimal(2, d.getImporteUnitario());
            stmt.setString(3, usuario);
            stmt.setInt(4, idComparativa);
            stmt.setInt(5, d.getIdPrestacion());
            stmt.setInt(6, d.getIdDetalle());
            ResultSet rs = stmt.executeQuery();
            try {
                if (!rs.next()) {
                    throw new SQLException("No se pudo guardar la prestación de la comparativa.");
                }
            } finally {
                rs.close();
            }
        } finally {
            stmt.close();
        }
    }
}
