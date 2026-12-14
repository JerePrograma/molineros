package ar.com.ospim.compras.requerimientos.service;

import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrden;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrdenSeguimiento;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrdenSeguimiento.ComprobanteOrden;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.util.ConnectionHelper;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** JDBC adaptado de obtener/insertar/actualizarSuministro y su orden de bloqueos. */
public class RequerimientoCompraOrdenSeguimientoServiceImpl {
    private static final Log _log = LogFactoryUtil.getLog(RequerimientoCompraOrdenSeguimientoServiceImpl.class);

    public RequerimientoCompraOrdenSeguimiento obtener(int idOrden) throws Exception {
        Connection con = null;
        try {
            con = ConnectionHelper.getConnection();
            if (con == null) throw new SQLException("No se pudo obtener la conexion de Compras.");
            return obtener(con, idOrden);
        } finally { ConnectionHelper.cerrar(con); }
    }

    private RequerimientoCompraOrdenSeguimiento obtener(Connection con, int idOrden)
            throws Exception {
        PreparedStatement stmt = con.prepareCall("{call compras.orden_seguimiento(?)}");
        try {
            stmt.setInt(1, idOrden);
            ResultSet rs = stmt.executeQuery();
            try {
                if (!rs.next()) return null;
                RequerimientoCompraOrdenSeguimiento datos = new RequerimientoCompraOrdenSeguimiento();
                datos.setIdOrdenCompra(rs.getInt("id_orden_compra"));
                datos.setCalificacionProveedor(rs.getString("calificacion_proveedor"));
                datos.setObservacionesProveedor(rs.getString("observaciones_proveedor"));
                datos.setFacturaIngresada(rs.getString("factura_ingresada"));
                datos.setNumeroFactura(rs.getString("numero_factura"));
                datos.setFechaFactura(rs.getDate("fecha_factura"));
                datos.setEstadoLiquidacion(rs.getString("estado_liquidacion"));
                datos.setLiquidacionAuditada(rs.getBoolean("liquidacion_auditada"));
                datos.setEstadoPago(rs.getString("estado_pago"));
                int liquidacion = rs.getInt("id_liquidacion");
                datos.setIdLiquidacion(rs.wasNull() ? null : Integer.valueOf(liquidacion));
                int pago = rs.getInt("id_orden_pago");
                datos.setIdOrdenPago(rs.wasNull() ? null : Integer.valueOf(pago));
                datos.setVersionEdicion(rs.getInt("version_edicion"));
                datos.setAltaFecha(rs.getTimestamp("alta_fecha"));
                datos.setAltaUsr(rs.getString("alta_usr"));
                datos.setModiFecha(rs.getTimestamp("modi_fecha"));
                datos.setModiUsr(rs.getString("modi_usr"));
                return datos;
            } finally { rs.close(); }
        } finally { stmt.close(); }
    }

    /**
     * Consulta Gral vincula el comprobante fiscal al RP. La referencia directa de
     * Liquidaciones a la OC puede existir antes de que el RP informe una factura.
     */
    public void cargarComprobantes(RequerimientoCompraOrdenSeguimiento datos, int idReclamo, String cuit)
            throws Exception {
        datos.getComprobantes().clear();
        datos.setConsultaContableDisponible(false);
        datos.setRpCerradoAutorizado(null);
        if (datos.getIdOrdenCompra() <= 0) return;

        if (leerFacturacion(datos, idReclamo, cuit, Lectura.CONTABLE)) return;
        if (leerFacturacion(datos, idReclamo, cuit, Lectura.FACTURAS)) return;
        leerFacturacion(datos, idReclamo, cuit, Lectura.CABECERA);
    }

    private enum Lectura { CONTABLE, FACTURAS, CABECERA }

    private boolean leerFacturacion(RequerimientoCompraOrdenSeguimiento datos, int idReclamo, String cuit,
            Lectura lectura) {
        boolean contable = lectura == Lectura.CONTABLE;
        boolean soloCabecera = lectura == Lectura.CABECERA;
        String sql = soloCabecera ? "{call compras.orden_cabecera_factura(?,?)}"
                : contable ? "{call compras.orden_consulta_contable(?,?,?,?)}"
                : "{call compras.orden_detalle_facturas_rp(?,?,?,?)}";
        Connection con = null;
        PreparedStatement stmt = null;
        long inicio = System.nanoTime();
        try {
            con = ConnectionHelper.getConnectionForTransaction();
            if (con == null) throw new SQLException("Sin conexion para consultar la facturacion.");
            // El limite cubre la consulta completa en PostgreSQL aunque el cliente se desconecte.
            CallableStatement limite = con.prepareCall("{call pg_catalog.set_config(?,?,?)}");
            try {
                limite.setString(1, "statement_timeout");
                limite.setString(2, contable ? "15s" : "5s");
                limite.setBoolean(3, true);
                limite.execute();
            } finally { limite.close(); }
            stmt = con.prepareCall(sql);
            stmt.setInt(1, datos.getIdOrdenCompra());
            stmt.setInt(2, idReclamo);
            if (!soloCabecera) {
                stmt.setString(3, cuit);
                stmt.setInt(4, RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_COTIZACION_EMPRESA);
            }
            ResultSet rs = stmt.executeQuery();
            try {
                Boolean ingresada = null;
                boolean emisorConfirmado = false;
                List<ComprobanteOrden> leidos = new ArrayList<ComprobanteOrden>();
                while (rs.next()) {
                    ingresada = (Boolean) rs.getObject("ingresada");
                    if (contable) emisorConfirmado = rs.getBoolean("emisor_confirmado");
                    if (soloCabecera || rs.getString("origen") == null) continue;
                    String factura = null;
                    String numero = rs.getString("numero");
                    if (numero != null) {
                        String letra = rs.getString("letra");
                        String sucursal = rs.getString("sucursal");
                        factura = rs.getString("tipo") + (letra == null ? "" : " " + letra)
                                + " " + (sucursal == null ? "" : sucursal + "-") + numero;
                    }
                    java.sql.Array fechasSql = rs.getArray("fechas");
                    java.sql.Date[] fechas = null;
                    if (fechasSql != null) {
                        try { fechas = (java.sql.Date[]) fechasSql.getArray(); }
                        finally { fechasSql.free(); }
                    }
                    if (contable) {
                        leidos.add(new ComprobanteOrden(factura, rs.getInt("id_liquidacion"), rs.getInt("estado"),
                                rs.getInt("id_orden_pago"), rs.getString("origen"), rs.getBigDecimal("total"),
                                rs.getBigDecimal("pagado"), rs.getDate("fecha_transferencia"), fechas));
                    } else {
                        leidos.add(new ComprobanteOrden(factura, 0, 0, 0, rs.getString("origen"), null, null, null, fechas));
                    }
                }
                datos.setRpCerradoAutorizado(ingresada);
                datos.setConsultaContableDisponible(emisorConfirmado);
                datos.getComprobantes().addAll(leidos);
                return true;
            } finally { rs.close(); }
        } catch (SQLException e) {
            String etapa = contable ? "Liquidaciones" : (soloCabecera ? "la cabecera del RP" : "las facturas del RP");
            _log.error("No se pudo consultar " + etapa + " para la OC " + datos.getIdOrdenCompra()
                    + " (SQLState " + e.getSQLState() + ", " + (System.nanoTime() - inicio) / 1000000L + " ms).");
            return false;
        } finally {
            ConnectionHelper.cerrar(stmt);
            // La funcion de consulta trabaja con temporales. Revertir tambien restaura el timeout del pool.
            if (con != null) ConnectionHelper.rollback(con);
            ConnectionHelper.cerrar(con);
        }
    }

    public Transaccion abrirTransaccion() throws Exception {
        Connection con = ConnectionHelper.getConnectionForTransaction();
        if (con == null) throw new SQLException("No se pudo obtener la conexion de Compras.");
        return new Transaccion(this, con);
    }

    private int cargarCampos(PreparedStatement stmt, int posicion,
            RequerimientoCompraOrdenSeguimiento datos) throws Exception {
        stmt.setString(posicion++, datos.getCalificacionProveedor());
        stmt.setString(posicion++, datos.getObservacionesProveedor());
        stmt.setString(posicion++, datos.getFacturaIngresada());
        stmt.setString(posicion++, datos.getNumeroFactura());
        stmt.setDate(posicion++, datos.getFechaFactura() == null ? null
                : new java.sql.Date(datos.getFechaFactura().getTime()));
        stmt.setString(posicion++, datos.getEstadoLiquidacion());
        stmt.setBoolean(posicion++, datos.isLiquidacionAuditada());
        stmt.setString(posicion++, datos.getEstadoPago());
        if (datos.getIdLiquidacion() == null) stmt.setNull(posicion++, Types.INTEGER);
        else stmt.setInt(posicion++, datos.getIdLiquidacion().intValue());
        if (datos.getIdOrdenPago() == null) stmt.setNull(posicion++, Types.INTEGER);
        else stmt.setInt(posicion++, datos.getIdOrdenPago().intValue());
        return posicion;
    }

    public static class Transaccion {
        private final RequerimientoCompraOrdenSeguimientoServiceImpl service;
        private final Connection con;
        private Transaccion(RequerimientoCompraOrdenSeguimientoServiceImpl service, Connection con) {
            this.service = service;
            this.con = con;
        }
        public RequerimientoCompra bloquearYObtenerRequerimiento(int id) throws Exception {
            CallableStatement call = con.prepareCall("{call compras.bloquear_requerimiento_reclamo_prestacional(?)}");
            try { call.setInt(1, id); call.execute(); }
            finally { call.close(); }
            // Mismo orden que el seguimiento de suministro/comercial para evitar interbloqueos.
            CallableStatement filas = con.prepareCall("{call compras.bloquear_filas_orden(?)}");
            try { filas.setInt(1, id); filas.execute(); } finally { filas.close(); }
            PreparedStatement stmt = con.prepareCall("{call compras.orden_requerimiento_estado(?)}");
            try {
                stmt.setInt(1, id);
                ResultSet rs = stmt.executeQuery();
                try {
                    if (!rs.next()) return null;
                    RequerimientoCompra req = RequerimientoCompra.paraMapeo();
                    req.setIdRequerimientoCompra(rs.getInt("id_requerimiento"));
                    req.setEstado(rs.getInt("estado"));
                    req.setSectorId(Integer.valueOf(rs.getInt("id_sector")));
                    req.setBajaFecha(rs.getTimestamp("baja_fecha"));
                    return req;
                } finally { rs.close(); }
            } finally { stmt.close(); }
        }

        public Map<String, Object> obtenerSector(int id) throws Exception {
            PreparedStatement stmt = con.prepareCall("{call compras.orden_bloquear_sector(?)}");
            try {
                stmt.setInt(1, id);
                ResultSet rs = stmt.executeQuery();
                try {
                    if (!rs.next()) return null;
                    Map<String, Object> sector = new HashMap<String, Object>();
                    sector.put("activo", Boolean.valueOf(rs.getBoolean("activo")));
                    sector.put("baja", rs.getTimestamp("baja_fecha"));
                    return sector;
                } finally { rs.close(); }
            } finally { stmt.close(); }
        }

        public RequerimientoCompraOrden obtenerOrden(int idRequerimiento) throws Exception {
            PreparedStatement stmt = con.prepareCall("{call compras.orden_datos_entrega(?)}");
            try {
                stmt.setInt(1, idRequerimiento);
                ResultSet rs = stmt.executeQuery();
                try {
                    if (!rs.next()) return null;
                    RequerimientoCompraOrden orden = new RequerimientoCompraOrden();
                    orden.setIdOrdenCompra(rs.getInt("id_orden_compra"));
                    orden.setIdRequerimientoCompra(rs.getInt("id_requerimiento"));
                    orden.setFechaEstimadaEntrega(rs.getDate("fecha_estimada_entrega"));
                    orden.setLugarEntrega(rs.getString("lugar_entrega"));
                    orden.setVersionEdicion(rs.getInt("version_edicion"));
                    return orden;
                } finally { rs.close(); }
            } finally { stmt.close(); }
        }

        public Map<Integer, String> obtenerDescripcionesOrden(int idRequerimiento, int idOrden) throws Exception {
            return RequerimientoCompraOrdenServiceImpl.obtenerDescripcionesOrden(con, idRequerimiento, Integer.valueOf(idOrden));
        }

        public int actualizarDescripcionOrden(int idOrden, int idDetalle, String descripcion,
                String usuario) throws Exception {
            return RequerimientoCompraOrdenServiceImpl.actualizarDescripcionOrden(con, idOrden, idDetalle, descripcion, usuario);
        }

        public int actualizarDatosEntrega(RequerimientoCompraOrden orden, java.util.Date fecha,
                String lugar, String usuario) throws Exception {
            PreparedStatement stmt = con.prepareCall("{call compras.actualizar_orden_entrega(?,?,?,?,?,?)}");
            try {
                stmt.setDate(1, fecha == null ? null : new java.sql.Date(fecha.getTime()));
                stmt.setString(2, lugar);
                stmt.setString(3, usuario);
                stmt.setInt(4, orden.getIdOrdenCompra());
                stmt.setInt(5, orden.getIdRequerimientoCompra());
                stmt.setInt(6, orden.getVersionEdicion());
                return FuncionesComprasJdbc.leerFilasAfectadas(stmt);
            } finally { stmt.close(); }
        }

        public int actualizarFechaEntrega(RequerimientoCompraOrden orden, java.util.Date fecha,
                String usuario) throws Exception {
            PreparedStatement stmt = con.prepareCall("{call compras.actualizar_orden_fecha_entrega(?,?,?,?,?)}");
            try {
                stmt.setDate(1, fecha == null ? null : new java.sql.Date(fecha.getTime()));
                stmt.setString(2, usuario);
                stmt.setInt(3, orden.getIdOrdenCompra());
                stmt.setInt(4, orden.getIdRequerimientoCompra());
                stmt.setInt(5, orden.getVersionEdicion());
                return FuncionesComprasJdbc.leerFilasAfectadas(stmt);
            } finally { stmt.close(); }
        }

        public String getConfiguracionCompra(String clave) throws Exception {
            return BusquedaRequerimientoCompraServiceUtil.getConfiguracionCompra(clave, con);
        }
        public RequerimientoCompraOrdenSeguimiento obtener(int idOrden) throws Exception {
            return service.obtener(con, idOrden);
        }
        public int insertar(RequerimientoCompraOrdenSeguimiento datos, String usuario) throws Exception {
            PreparedStatement stmt = con.prepareCall("{call compras.insertar_orden_seguimiento(?,?,?,?,?,?,?,?,?,?,?,?)}");
            try {
                stmt.setInt(1, datos.getIdOrdenCompra());
                int posicion = service.cargarCampos(stmt, 2, datos);
                stmt.setString(posicion, usuario);
                return FuncionesComprasJdbc.leerFilasAfectadas(stmt);
            } finally { stmt.close(); }
        }
        public int actualizar(RequerimientoCompraOrdenSeguimiento datos, String usuario) throws Exception {
            PreparedStatement stmt = con.prepareCall("{call compras.actualizar_orden_seguimiento(?,?,?,?,?,?,?,?,?,?,?,?,?)}");
            try {
                int posicion = service.cargarCampos(stmt, 1, datos);
                stmt.setString(posicion++, usuario);
                stmt.setInt(posicion++, datos.getIdOrdenCompra());
                stmt.setInt(posicion, datos.getVersionEdicion());
                return FuncionesComprasJdbc.leerFilasAfectadas(stmt);
            } finally { stmt.close(); }
        }
        public void commit() throws Exception { con.commit(); }
        public void rollback() throws Exception { con.rollback(); }
        public void cerrar() { ConnectionHelper.cerrar(con); }
    }
}
