package ar.com.ospim.farmaciaOspim.services;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import java.util.ArrayList;
import java.util.List;

import ar.com.ospim.util.ConnectionHelper;

import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;

public class BuscarFarmaciasAdmifarmServiceImpl {

    private static final Log log = LogFactoryUtil.getLog(BuscarFarmaciasAdmifarmServiceImpl.class);

    public List<Object[]> buscar(
            String tipoFarmacia,
            String codigo,
            String cuit,
            String nombre,
            String provincia,
            String localidad,
            int pagina,
            int limite) throws Exception {

        List<Object[]> resultados = new ArrayList<Object[]>();
        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        String sql;

        if ("501".equals(tipoFarmacia)) {
            sql = "SELECT * FROM farmacia.buscar_farmacias_admifarm_monotributo(?, ?, ?, ?, ?, ?, ?)";
        } else if ("526".equals(tipoFarmacia)) {
            sql = "SELECT * FROM farmacia.buscar_farmacias_admifarm_ospim_general(?, ?, ?, ?, ?, ?, ?)";
        } else {
            throw new IllegalArgumentException("Debe seleccionar un tipo de farmacia valido.");
        }

        try {

            con = ConnectionHelper.getConnection();

            stmt = con.prepareStatement(sql);

            stmt.setString(1, codigo);
            stmt.setString(2, cuit);
            stmt.setString(3, nombre);
            stmt.setString(4, provincia);
            stmt.setString(5, localidad);
            stmt.setInt(6, Math.max(1, pagina));
            stmt.setInt(7, Math.max(1, Math.min(limite, 100)));

            rs = stmt.executeQuery();

            while (rs.next()) {

                Object[] fila = new Object[10];

                fila[0] = Integer.valueOf(rs.getInt("codigo"));
                fila[1] = rs.getString("denominacion_comercial");
                fila[2] = rs.getString("direccion");
                fila[3] = rs.getString("codigo_postal");
                fila[4] = rs.getString("localidad");
                fila[5] = rs.getString("provincia");
                fila[6] = rs.getString("region");
                fila[7] = rs.getString("cuit");
                fila[8] = rs.getString("telefono");
                fila[9] = Long.valueOf(rs.getLong("total_registros"));

                resultados.add(fila);
            }

            return resultados;

        } catch (SQLException e) {
            log.error("Error buscando Farmacias Admifarm. Tipo: "+ tipoFarmacia, e);

            throw e;

        } finally {
            cerrarResultSet(rs);

            ConnectionHelper.cerrar(stmt);
            ConnectionHelper.cerrar(con);
        }
    }

    public List<Object[]> listarUbicaciones(
            String tipoFarmacia) throws Exception {

        List<Object[]> ubicaciones = new ArrayList<Object[]>();

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        String sql;

        if ("501".equals(tipoFarmacia)) {
            sql = "SELECT * FROM farmacia.listar_ubicaciones_admifarm_monotributo()";
        } else if ("526".equals(tipoFarmacia)) {
            sql = "SELECT * FROM farmacia.listar_ubicaciones_admifarm_ospim_general()";
        } else {
            throw new IllegalArgumentException("Debe seleccionar un tipo de farmacia valido.");
        }

        try {

            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement(sql);
            rs = stmt.executeQuery();

            while (rs.next()) {

                Object[] fila = new Object[2];

                fila[0] = rs.getString("provincia");
                fila[1] = rs.getString("localidad");

                ubicaciones.add(fila);
            }

            return ubicaciones;

        } catch (SQLException e) {

            log.error("Error consultando ubicaciones de Farmacias Admifarm. Tipo: "+ tipoFarmacia, e);

            throw e;

        } finally {

            cerrarResultSet(rs);

            ConnectionHelper.cerrar(stmt);
            ConnectionHelper.cerrar(con);
        }
    }

    private void cerrarResultSet(ResultSet rs) {

        if (rs == null) {
            return;
        }

        try {

            rs.close();

        } catch (SQLException e) {

            log.warn("No se pudo cerrar el ResultSet", e);
        }
    }
}
