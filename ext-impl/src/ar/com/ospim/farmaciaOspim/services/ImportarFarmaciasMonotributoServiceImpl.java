package ar.com.ospim.farmaciaOspim.services;

import java.io.File;
import java.io.FileInputStream;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import ar.com.ospim.util.ConnectionHelper;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;

public class ImportarFarmaciasMonotributoServiceImpl {

    private static final Log log = LogFactoryUtil.getLog(ImportarFarmaciasMonotributoServiceImpl.class);

    private static final int COLUMNA_INICIAL = 0;
    private static final int FILA_ENCABEZADO = 0;
    private static final int FILA_INICIAL_DATOS = 1;

    private static final String[] COLUMNAS_ESPERADAS = {
        "codigo", "denominacion comercial", "direccion", "c.p", "localidad",
        "provincia", "region", "cuit", "telefonos"
    };

    public int importarFarmaciasMonotributo(File archivo, String username) throws Exception {
    	
    	if (username == null || username.trim().length() == 0) {
    	    throw new IllegalArgumentException("No se pudo identificar el usuario que realiza la importación.");
    	}
    	 
        if (archivo == null || !archivo.exists() || archivo.length() == 0) {
            throw new IllegalArgumentException("El archivo está vacío o no existe.");
        }

        List<RegistroFarmaciaMonotributo> registros = leerYValidarExcel(archivo);
        if (registros.isEmpty()) {
            throw new IllegalArgumentException("El archivo no contiene registros.");
        }

        Connection con = null;
        try {
            con = ConnectionHelper.getConnection();
            con.setAutoCommit(false);

            int idImportacion = insertarImportacion(con, registros.size(), username);
            limpiarFarmaciasMonotributo(con);
            insertarRegistros(con, idImportacion, registros);
            con.commit();

            return registros.size();
        } catch (Exception e) {
            if (con != null) {
                try {
                    con.rollback();
                } catch (SQLException rollbackException) {
                    log.error("Error haciendo rollback de Farmacias Monotributo", rollbackException);
                }
            }
            log.error("Error importando Farmacias Monotributo", e);
            throw e;
        } finally {
            if (con != null) {
                try {
                    con.setAutoCommit(true);
                } catch (SQLException e) {
                    log.warn("No se pudo restaurar el autocommit", e);
                }
            }
            ConnectionHelper.cerrar(con);
        }
    }

    public List<Object[]> getImportacionesFarmaciasMonotributo() throws Exception {

        List<Object[]> importaciones = new ArrayList<Object[]>();
        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;

        try {
            con = ConnectionHelper.getConnection();

            String sql = "SELECT * FROM farmacia.buscar_importaciones_farmacias_admifarm_monotributo()";

            stmt = con.prepareStatement(sql);
            rs = stmt.executeQuery();

            while (rs.next()) {
                Object[] fila = new Object[4];

                fila[0] = Integer.valueOf(rs.getInt("id_importacion"));
                fila[1] = rs.getTimestamp("alta_fecha");
                fila[2] = Integer.valueOf(rs.getInt("cantidad_registros"));
                fila[3] = rs.getString("alta_usr");

                importaciones.add(fila);
            }

            return importaciones;

        } catch (SQLException e) {
            log.error("Error consultando importaciones de Farmacias Monotributo", e);
            throw e;

        } finally {
            cerrarResultSet(rs);
            ConnectionHelper.cerrar(stmt);
            ConnectionHelper.cerrar(con);
        }
    }

    private List<RegistroFarmaciaMonotributo> leerYValidarExcel(File archivo) throws Exception {
        List<RegistroFarmaciaMonotributo> registros = new ArrayList<RegistroFarmaciaMonotributo>();
        FileInputStream inputStream = null;
        XSSFWorkbook workbook = null;

        try {
            inputStream = new FileInputStream(archivo);
            workbook = new XSSFWorkbook(inputStream);
            DataFormatter formatter = new DataFormatter(new Locale("es", "AR"));
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            Sheet sheet = buscarSolapaConDatos(workbook, formatter, evaluator);

            if (sheet == null) {
                throw new IllegalArgumentException("El archivo no contiene una solapa con el formato de Farmacias Monotributo.");
            }

            validarEncabezado(sheet, formatter, evaluator);
            leerRegistros(sheet, formatter, evaluator, registros);
            validarCodigosDuplicados(registros);
            return registros;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            log.error("No se pudo leer el archivo Excel de Farmacias Monotributo", e);
            throw new IllegalArgumentException("El archivo no es un Excel XLSX válido.", e);
        } finally {
            if (workbook != null) {
                try {
                    workbook.close();
                } catch (Exception e) {
                    log.warn("No se pudo cerrar el Excel", e);
                }
            }
            if (inputStream != null) {
                try {
                    inputStream.close();
                } catch (Exception e) {
                    log.warn("No se pudo cerrar el archivo", e);
                }
            }
        }
    }

    private Sheet buscarSolapaConDatos(XSSFWorkbook workbook, DataFormatter formatter, FormulaEvaluator evaluator) {
        for (int numeroSolapa = 0; numeroSolapa < workbook.getNumberOfSheets(); numeroSolapa++) {
            Sheet sheet = workbook.getSheetAt(numeroSolapa);
            Row encabezado = sheet.getRow(FILA_ENCABEZADO);
            if (encabezado == null) {
                continue;
            }

            String primeraColumna = obtenerValorCelda(encabezado.getCell(COLUMNA_INICIAL), formatter, evaluator);
            if ("codigo".equals(normalizarTexto(primeraColumna))) {
                return sheet;
            }
        }
        return null;
    }

    private void validarEncabezado(Sheet sheet, DataFormatter formatter, FormulaEvaluator evaluator) {
        Row encabezado = sheet.getRow(FILA_ENCABEZADO);
        if (encabezado == null) {
            throw new IllegalArgumentException("El archivo no tiene encabezado en la primera fila.");
        }

        for (int posicion = 0; posicion < COLUMNAS_ESPERADAS.length; posicion++) {
            int numeroColumna = COLUMNA_INICIAL + posicion;
            String valor = obtenerValorCelda(encabezado.getCell(numeroColumna), formatter, evaluator);
            valor = normalizarTexto(valor);

            if (!COLUMNAS_ESPERADAS[posicion].equals(valor)) {
                throw new IllegalArgumentException("Formato incorrecto. La columna " + obtenerNombreColumnaExcel(numeroColumna)
                    + " de la primera fila debe llamarse '" + COLUMNAS_ESPERADAS[posicion] + "'.");
            }
        }

        String columnaPosterior = obtenerValorCelda(
            encabezado.getCell(COLUMNA_INICIAL + COLUMNAS_ESPERADAS.length), formatter, evaluator);
        if (!estaVacio(columnaPosterior)) {
            throw new IllegalArgumentException("El archivo solamente debe contener las columnas Codigo, Denominacion Comercial, "
                + "Dirección, C.P, Localidad, Provincia, Región, CUIT y Teléfonos.");
        }
    }

    private void leerRegistros(Sheet sheet, DataFormatter formatter, FormulaEvaluator evaluator,
                              List<RegistroFarmaciaMonotributo> registros) {
        for (int numeroFila = FILA_INICIAL_DATOS; numeroFila <= sheet.getLastRowNum(); numeroFila++) {
            Row row = sheet.getRow(numeroFila);
            if (row == null) {
                continue;
            }

            String codigo = obtenerValorCelda(row.getCell(0), formatter, evaluator);
            String denominacionComercial = obtenerValorCelda(row.getCell(1), formatter, evaluator);
            String direccion = obtenerValorCelda(row.getCell(2), formatter, evaluator);
            String codigoPostal = obtenerValorCelda(row.getCell(3), formatter, evaluator);
            String localidad = obtenerValorCelda(row.getCell(4), formatter, evaluator);
            String provincia = obtenerValorCelda(row.getCell(5), formatter, evaluator);
            String region = obtenerValorCelda(row.getCell(6), formatter, evaluator);
            String cuit = obtenerValorCelda(row.getCell(7), formatter, evaluator);
            String telefono = obtenerValorCelda(row.getCell(8), formatter, evaluator);

            if (estaVacio(codigo) && estaVacio(denominacionComercial) && estaVacio(direccion)
                    && estaVacio(codigoPostal) && estaVacio(localidad) && estaVacio(provincia)
                    && estaVacio(region) && estaVacio(cuit) && estaVacio(telefono)) {
                continue;
            }

            int filaExcel = numeroFila + 1;
            validarCampoObligatorio(codigo, "Código", filaExcel);
            validarCampoObligatorio(denominacionComercial, "Denominación Comercial", filaExcel);
            validarCampoObligatorio(direccion, "Dirección", filaExcel);
            validarCampoObligatorio(codigoPostal, "C.P", filaExcel);
            validarCampoObligatorio(localidad, "Localidad", filaExcel);
            validarCampoObligatorio(provincia, "Provincia", filaExcel);
            validarCampoObligatorio(region, "Región", filaExcel);

            Integer codigoNumerico = convertirCodigo(codigo, filaExcel);
            RegistroFarmaciaMonotributo registro = new RegistroFarmaciaMonotributo();
            registro.codigo = codigoNumerico;
            registro.denominacionComercial = denominacionComercial.trim();
            registro.direccion = direccion.trim();
            registro.codigoPostal = limpiarNumeroExcel(codigoPostal);
            registro.localidad = localidad.trim();
            registro.provincia = provincia.trim();
            registro.region = region.trim();
            registro.cuit = limpiarNullable(limpiarNumeroExcel(cuit));
            registro.telefono = limpiarNullable(telefono);
            registro.numeroFila = filaExcel;
            registros.add(registro);
        }
    }

    private void validarCodigosDuplicados(List<RegistroFarmaciaMonotributo> registros) {
        Set<Integer> codigos = new HashSet<Integer>();
        for (RegistroFarmaciaMonotributo registro : registros) {
            if (!codigos.add(registro.codigo)) {
                throw new IllegalArgumentException("El código de farmacia " + registro.codigo
                    + " está repetido en la fila " + registro.numeroFila + ".");
            }
        }
    }

    private Integer convertirCodigo(String codigo, int numeroFila) {
        String codigoLimpio = limpiarNumeroExcel(codigo);
        try {
            return Integer.valueOf(codigoLimpio);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("El código de la fila " + numeroFila + " debe ser numérico.");
        }
    }

    private int insertarImportacion(Connection con, int cantidadRegistros,
            String username) throws SQLException {

        CallableStatement stmt = null;

        try {
            String sql = "{? = call farmacia.insertar_farmacias_admifarm_monotributo_cabecera(?, ?)}";

            stmt = con.prepareCall(sql);
            stmt.registerOutParameter(1, Types.INTEGER);
            stmt.setInt(2, cantidadRegistros);
            stmt.setString(3, username);

            stmt.execute();

            return stmt.getInt(1);

        } catch (SQLException e) {
            log.error("Error creando la cabecera de importación de Farmacias Monotributo", e);
            throw e;

        } finally {
            ConnectionHelper.cerrar(stmt);
        }
    }

    private void limpiarFarmaciasMonotributo(Connection con) throws SQLException {
        CallableStatement stmt = null;
        try {
        	String sql = "{call farmacia.limpiar_farmacias_admifarm_monotributo()}";
            stmt = con.prepareCall(sql);
            stmt.execute();
        } catch (SQLException e) {
            log.error("Error limpiando Farmacias Monotributo", e);
            throw e;
        } finally {
            ConnectionHelper.cerrar(stmt);
        }
    }

    private void insertarRegistros(Connection con, int idImportacion,
                                  List<RegistroFarmaciaMonotributo> registros) throws SQLException {
        CallableStatement stmt = null;
        try {
        	String sql = "{call farmacia.insertar_farmacia_admifarm_monotributo(?, ?, ?, ?, ?, ?, ?, ?, ?, ?)}";
            stmt = con.prepareCall(sql);

            for (RegistroFarmaciaMonotributo registro : registros) {
                stmt.clearParameters();
                stmt.setInt(1, idImportacion);
                stmt.setInt(2, registro.codigo.intValue());
                stmt.setString(3, registro.denominacionComercial);
                stmt.setString(4, registro.direccion);
                stmt.setString(5, registro.codigoPostal);
                stmt.setString(6, registro.localidad);
                stmt.setString(7, registro.provincia);
                stmt.setString(8, registro.region);
                setStringNullable(stmt, 9, registro.cuit);
                setStringNullable(stmt, 10, registro.telefono);
                stmt.execute();
            }
        } catch (SQLException e) {
            log.error("Error insertando registros de Farmacias Monotributo", e);
            throw e;
        } finally {
            ConnectionHelper.cerrar(stmt);
        }
    }

    private String obtenerValorCelda(Cell cell, DataFormatter formatter, FormulaEvaluator evaluator) {
        if (cell == null) {
            return "";
        }
        String valor = formatter.formatCellValue(cell, evaluator);
        return valor == null ? "" : valor.trim();
    }

    private void validarCampoObligatorio(String valor, String nombreCampo, int numeroFila) {
        if (estaVacio(valor)) {
            throw new IllegalArgumentException("El campo " + nombreCampo + " es obligatorio en la fila " + numeroFila + ".");
        }
    }

    private void setStringNullable(CallableStatement stmt, int posicion, String valor) throws SQLException {
        if (estaVacio(valor)) {
            stmt.setNull(posicion, Types.VARCHAR);
        } else {
            stmt.setString(posicion, valor.trim());
        }
    }

    private String limpiarNumeroExcel(String valor) {
        if (valor == null) {
            return "";
        }
        String valorLimpio = valor.trim();
        if (valorLimpio.endsWith(".0") && valorLimpio.indexOf(".") == valorLimpio.length() - 2) {
            return valorLimpio.substring(0, valorLimpio.length() - 2);
        }
        return valorLimpio;
    }

    private String limpiarNullable(String valor) {
        return estaVacio(valor) ? null : valor.trim();
    }

    private boolean estaVacio(String valor) {
        return valor == null || valor.trim().length() == 0;
    }

    private String normalizarTexto(String valor) {
        if (valor == null) {
            return "";
        }
        String texto = Normalizer.normalize(valor.trim(), Normalizer.Form.NFD);
        texto = texto.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        texto = texto.replaceAll("\\s+", " ");
        return texto.toLowerCase();
    }

    private String obtenerNombreColumnaExcel(int numeroColumna) {
        return String.valueOf((char) ('A' + numeroColumna));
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

    private static class RegistroFarmaciaMonotributo {
        private Integer codigo;
        private String denominacionComercial;
        private String direccion;
        private String codigoPostal;
        private String localidad;
        private String provincia;
        private String region;
        private String cuit;
        private String telefono;
        private int numeroFila;
    }
}
