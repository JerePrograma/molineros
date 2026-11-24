package ar.com.ospim.compras.requerimientos.service;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

final class FuncionesComprasJdbc {

    private FuncionesComprasJdbc() {
    }

    static int leerFilasAfectadas(PreparedStatement stmt) throws SQLException {
        ResultSet rs = stmt.executeQuery();
        try {
            if (!rs.next()) {
                throw new SQLException("La funcion de Compras no devolvio el numero de filas afectadas.");
            }
            int filas = rs.getInt(1);
            if (rs.wasNull() || filas < 0 || rs.next()) {
                throw new SQLException("La funcion de Compras devolvio un recuento de filas invalido.");
            }
            return filas;
        } finally {
            rs.close();
        }
    }
}
