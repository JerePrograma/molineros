package ar.com.ospim.compras.requerimientos.helper;

import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrden;
import java.io.Serializable;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Fila del seguimiento y transcripcion de la OC original verificada por Compras. */
public class ConciliacionOrdenExterna implements Serializable {
    private static final long serialVersionUID = 1L;
    public static final int MAX_ORDENES = 100;
    public final int fila;
    public int numero;
    public int requerimiento;
    public int rp;
    public String cuit;
    public String proveedor;
    public String producto;
    public Date fecha;
    public String original;
    public String versionOriginal;
    public String huellaOriginal;
    public long idOriginal;
    public long carpetaOriginal;
    public String nombreInternoOriginal;
    public String condicionesPrevias;
    public String operacionPrevia;
    public long preparacionPrevia;
    public BigDecimal total;
    public boolean revisarProducto;
    public boolean revisarDocumento;
    public String motivoRevision;

    public final Map<String, Renglon> renglones = new LinkedHashMap<String, Renglon>();
    public String resultado;
    public boolean aplicable;

    public boolean necesitaMotivo() {
        return requiereRevision() && !("REGISTRAR".equals(operacionPrevia) && preparacionPrevia > 0);
    }

    public boolean requiereRevision() {
        return revisarProducto || revisarDocumento;
    }

    public String detalleRevision() {
        String motivo = revisarProducto ? "El texto del seguimiento difiere del detalle adjudicado. " : "";
        if (revisarDocumento) {
            motivo += "El rotulo del adjunto no indica el numero de OC. ";
        }
        return motivo;
    }

    public String detalleOriginal() {
        StringBuilder detalle = new StringBuilder();
        for (String codigo : renglones.keySet()) {
            if (detalle.length() > 0) {
                detalle.append("; ");
            }
            detalle.append(codigo).append(" ").append(renglones.get(codigo).descripcion);
        }
        return detalle.toString();
    }


    public static class Renglon implements Serializable {
        private static final long serialVersionUID = 1L;
        private final String descripcion;
        private final int cantidad;
        private final BigDecimal unitario;

        Renglon(String descripcion, int cantidad, BigDecimal unitario) {
            this.descripcion = descripcion;
            this.cantidad = cantidad;
            this.unitario = unitario;
        }
    }

    private ConciliacionOrdenExterna(int fila) {
        this.fila = fila;
    }

    public static List<ConciliacionOrdenExterna> leer(String seguimiento, String detalle) {
        List<String[]> filas = filas(seguimiento, MAX_ORDENES + 1, "seguimiento");
        Map<Integer, ConciliacionOrdenExterna> porNumero = new HashMap<Integer, ConciliacionOrdenExterna>();
        Map<Integer, ConciliacionOrdenExterna> porRequerimiento = new HashMap<Integer, ConciliacionOrdenExterna>();
        List<ConciliacionOrdenExterna> resultado = new ArrayList<ConciliacionOrdenExterna>();
        for (int i = 0; i < filas.size(); i++) {
            String[] celdas = filas.get(i);
            if (i == 0 && "NRO DE OC".equals(normalizar(celdas[0]))) {
                continue;
            }
            if (resultado.size() >= MAX_ORDENES) {
                throw new IllegalArgumentException("El lote admite hasta 100 ordenes.");
            }
            ConciliacionOrdenExterna orden = new ConciliacionOrdenExterna(i + 1);
            resultado.add(orden);
            try {
                if (celdas.length != 12) {
                    throw new IllegalArgumentException("Pegue las columnas A a L del seguimiento.");
                }
                orden.numero = entero(celdas[0], "numero de OC externa");
                marcarDuplicado(porNumero, orden.numero, orden, "OC externa");
                orden.requerimiento = entero(celdas[1], "requerimiento");
                marcarDuplicado(porRequerimiento, orden.requerimiento, orden, "requerimiento");
                orden.rp = entero(celdas[2], "RP");
                orden.producto = campo(celdas[5], 4000, "producto del seguimiento");
                orden.proveedor = campo(celdas[6], 250, "proveedor");
                orden.cuit = celdas[7].trim().replace("-", "");
                if (!orden.cuit.matches("[0-9]{11}")) {
                    throw new IllegalArgumentException("Revise el CUIT del proveedor.");
                }
                String fecha = celdas[11].trim();
                if (!fecha.matches("[0-9]{1,2}/[0-9]{1,2}/[0-9]{4}")) {
                    throw new IllegalArgumentException("Revise la fecha de compra (dia/mes/anio).");
                }
                SimpleDateFormat formato = new SimpleDateFormat("d/M/yyyy", Locale.ROOT);
                formato.setLenient(false);
                try {
                    orden.fecha = formato.parse(fecha);
                } catch (ParseException e) {
                    throw new IllegalArgumentException("Revise la fecha de compra.");
                }
            } catch (IllegalArgumentException e) {
                orden.resultado = e.getMessage();
            }
        }
        if (resultado.isEmpty()) {
            throw new IllegalArgumentException("Pegue al menos una fila del seguimiento.");
        }
        List<String[]> lineas = filas(detalle, 1000, "detalle de originales");
        for (int i = 0; i < lineas.size(); i++) {
            String[] celdas = lineas.get(i);
            if (i == 0 && "OC".equals(normalizar(celdas[0]))) {
                continue;
            }
            ConciliacionOrdenExterna orden = null;
            int numero = 0;
            if (celdas[0].trim().matches("[0-9]{1,9}")) {
                numero = Integer.parseInt(celdas[0].trim());
                orden = porNumero.get(Integer.valueOf(numero));
            }
            if (orden == null) {
                orden = new ConciliacionOrdenExterna(i + 1);
                orden.numero = numero;
                orden.resultado = "Fila de detalle sin OC identificable en el seguimiento.";
                resultado.add(orden);
                continue;
            }
            if (orden.resultado != null) {
                continue;
            }
            try {
                if (celdas.length != 7) {
                    throw new IllegalArgumentException("El detalle del original requiere siete columnas.");
                }
                String codigo = campo(celdas[1], 100, "codigo o troquel");
                String descripcion = campo(celdas[2], 1000, "descripcion y presentacion del original");
                int cantidad = entero(celdas[3], "cantidad");
                BigDecimal unitario = importe(celdas[4]);
                BigDecimal total = importe(celdas[5]);
                String original = campo(celdas[6], 100, "titulo del original en Archivos del RP");
                if (orden.total != null && (orden.total.compareTo(total) != 0 || !orden.original.equals(original))) {
                    throw new IllegalArgumentException("Los renglones difieren en total o documento original.");
                }
                if (orden.renglones.put(codigo, new Renglon(descripcion, cantidad, unitario)) != null) {
                    throw new IllegalArgumentException("El codigo aparece mas de una vez. Revise los renglones con Compras.");
                }
                orden.total = total;
                orden.original = original;
            } catch (IllegalArgumentException e) {
                orden.resultado = e.getMessage();
            }
        }
        return resultado;
    }

    /** Acepta el pegado de Sheets, incluidas celdas con comillas, tabs o saltos de linea. */
    private static List<String[]> filas(String texto, int maximo, String tipo) {
        List<String[]> filas = new ArrayList<String[]>();
        if (texto == null || texto.trim().length() == 0) {
            return filas;
        }
        if (texto.length() > 200000) {
            throw new IllegalArgumentException("Reduzca el " + tipo + " y vuelva a consultar.");
        }
        String normal = texto.replace("\r\n", "\n").replace('\r', '\n');
        List<String> celdas = new ArrayList<String>();
        StringBuilder valor = new StringBuilder();
        boolean entreComillas = false;
        boolean terminoComillas = false;
        for (int i = 0; i <= normal.length(); i++) {
            char c = i == normal.length() ? '\n' : normal.charAt(i);
            if (entreComillas) {
                if (c == '"' && i + 1 < normal.length() && normal.charAt(i + 1) == '"') {
                    valor.append(c);
                    i++;
                } else if (c == '"') {
                    entreComillas = false;
                    terminoComillas = true;
                } else {
                    valor.append(c);
                }
            } else if (c == '\t' || c == '\n') {
                celdas.add(valor.toString());
                valor.setLength(0);
                terminoComillas = false;
                if (c == '\n') {
                    if (celdas.size() > 1 || celdas.get(0).trim().length() > 0) {
                        filas.add(celdas.toArray(new String[celdas.size()]));
                    }
                    celdas.clear();
                    if (filas.size() > maximo) {
                        throw new IllegalArgumentException("Hay demasiadas filas en " + tipo + ".");
                    }
                }
            } else if (terminoComillas) {
                throw new IllegalArgumentException("Revise las comillas de las celdas en " + tipo + ".");
            } else if (c == '"' && valor.length() == 0) {
                entreComillas = true;
            } else {
                valor.append(c);
            }
        }
        if (entreComillas) {
            throw new IllegalArgumentException("Falta cerrar una celda entre comillas en " + tipo + ".");
        }
        return filas;
    }

    private static void marcarDuplicado(Map<Integer, ConciliacionOrdenExterna> existentes, int id,
            ConciliacionOrdenExterna orden, String campo) {
        ConciliacionOrdenExterna anterior = existentes.put(Integer.valueOf(id), orden);
        if (anterior != null) {
            anterior.resultado = "Se repite el " + campo + " en el seguimiento.";
            orden.resultado = anterior.resultado;
        }
    }

    private static String campo(String valor, int maximo, String nombre) {
        String limpio = valor.trim();
        if (limpio.length() == 0 || limpio.length() > maximo) {
            throw new IllegalArgumentException("Revise el " + nombre + ".");
        }
        return limpio;
    }

    private static int entero(String texto, String campo) {
        String valor = texto.trim();
        if (!valor.matches("[0-9]{1,9}") || Integer.parseInt(valor) == 0) {
            throw new IllegalArgumentException("Revise el " + campo + ".");
        }
        return Integer.parseInt(valor);
    }

    private static BigDecimal importe(String texto) {
        String valor = texto.trim();
        if (!valor.matches("[0-9]{1,13}([.,][0-9]{1,4})?")) {
            throw new IllegalArgumentException("Ingrese los importes sin simbolo monetario ni separador de miles.");
        }
        return new BigDecimal(valor.replace(',', '.'));
    }

    private static String normalizar(String texto) {
        return Normalizer.normalize(texto.trim().toUpperCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replaceAll("[^A-Z0-9 ]", "").replaceAll("\\s+", " ");
    }

    private static String columna(String valor) {
        return "\"" + valor.replace("\"", "\"\"") + "\"";
    }

    public String seguimientoPersistido() {
        // Se guardan exclusivamente los campos utilizados para conciliar.
        String fechaOriginal = new SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).format(fecha);
        return numero + "\t" + requerimiento + "\t" + rp + "\t\t\t" + columna(producto) + "\t"
                + columna(proveedor) + "\t" + cuit + "\t\t\t\t" + fechaOriginal;
    }

    public String renglonesPersistidos() {
        StringBuilder texto = new StringBuilder();
        for (Map.Entry<String, Renglon> item : renglones.entrySet()) {
            Renglon r = item.getValue();
            if (texto.length() > 0) {
                texto.append('\n');
            }
            texto.append(numero).append('\t').append(columna(item.getKey())).append('\t')
                    .append(columna(r.descripcion)).append('\t').append(r.cantidad).append('\t')
                    .append(r.unitario.toPlainString()).append('\t').append(total.toPlainString())
                    .append('\t').append(columna(original));
        }
        return texto.toString();
    }

    public String detalleValorizado() {
        StringBuilder texto = new StringBuilder();
        for (Map.Entry<String, Renglon> item : renglones.entrySet()) {
            Renglon r = item.getValue();
            if (texto.length() > 0) {
                texto.append('\n');
            }
            texto.append(item.getKey()).append(" ").append(r.descripcion).append(" - ")
                    .append(r.cantidad).append(" x ").append(r.unitario.toPlainString());
        }
        return texto.toString();
    }

    public String huella() throws Exception {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        java.io.DataOutputStream datos = new java.io.DataOutputStream(bytes);
        datos.writeInt(numero);
        datos.writeInt(requerimiento);
        datos.writeInt(rp);
        datos.writeUTF(new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(fecha));
        datos.writeUTF(cuit);
        datos.writeUTF(normalizar(proveedor));
        datos.writeUTF(producto);
        datos.writeLong(idOriginal);
        datos.writeUTF(versionOriginal == null ? "" : versionOriginal);
        datos.writeUTF(huellaOriginal == null ? "" : huellaOriginal);
        datos.writeUTF(original == null ? "" : original);
        datos.writeUTF(total == null ? "" : total.stripTrailingZeros().toPlainString());
        for (String codigo : new java.util.TreeSet<String>(renglones.keySet())) {
            Renglon r = renglones.get(codigo);
            datos.writeUTF(codigo);
            datos.writeUTF(descripcion(r.descripcion));
            datos.writeInt(r.cantidad);
            datos.writeUTF(r.unitario.stripTrailingZeros().toPlainString());
        }
        return sha256(bytes.toByteArray());
    }

    static String sha256(byte[] bytes) throws Exception {
        java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
        StringBuilder resultado = new StringBuilder();
        for (byte b : digest.digest(bytes)) {
            resultado.append(Character.forDigit((b & 255) >>> 4, 16));
            resultado.append(Character.forDigit(b & 15, 16));
        }
        return resultado.toString();
    }

    private static String descripcion(String valor) {
        return Normalizer.normalize(valor.trim().toUpperCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replaceAll("\\s+", " ").replaceAll("(?<=[0-9]),(?=[0-9])", ".");
    }

    public static String clavePrestacion(int nomenclador, int medicamento, BigDecimal cantidad, BigDecimal precio) {
        if ((nomenclador > 0) == (medicamento > 0) || cantidad == null || precio == null) {
            return "";
        }
        return nomenclador + "/" + medicamento + "/" + cantidad.stripTrailingZeros().toPlainString()
                + "/" + precio.stripTrailingZeros().toPlainString();
    }

    public void validar(RequerimientoCompraOrden orden) {
        if (orden == null || requerimiento != orden.getIdRequerimientoCompra() || rp != orden.getIdReclamoPrestacional()) {
            throw new IllegalArgumentException("El RP no corresponde al requerimiento del seguimiento.");
        }
        if (orden.getProveedorCuit() == null || !cuit.equals(orden.getProveedorCuit().replace("-", "").trim())
                || orden.getProveedor() == null || !normalizar(proveedor).equals(normalizar(orden.getProveedor()))) {
            throw new IllegalArgumentException("El proveedor o CUIT difiere de la adjudicacion. Revise la ficha y el original.");
        }
        if (renglones.isEmpty()) {
            throw new IllegalArgumentException("Faltan los renglones y la referencia de la OC original.");
        }
        List<String> productos = new ArrayList<String>();
        for (String nombre : producto.split("[;\\n]", -1)) {
            productos.add(descripcion(nombre));
        }
        revisarProducto = false;
        Set<String> comprobados = new HashSet<String>();
        for (RequerimientoCompraDetalle detalle : orden.getDetalles()) {
            String codigo = detalle.getCodigoItemVisible().trim();
            Renglon renglon = renglones.get(codigo);
            if (renglon == null || !descripcion(renglon.descripcion).equals(descripcion(detalle.getDescripcionItemVisible()))) {
                throw new IllegalArgumentException("El producto o la presentacion del original difiere de la adjudicacion en " + codigo + ".");
            }
            if (!productos.remove(descripcion(renglon.descripcion))) {
                revisarProducto = true;
            }
            if (!comprobados.add(codigo) || detalle.getPrecioUnitarioEstimado() == null
                    || renglon.cantidad != detalle.getCantidadInt() || renglon.unitario.compareTo(detalle.getPrecioUnitarioEstimado()) != 0) {
                throw new IllegalArgumentException("Difiere el codigo, cantidad o unitario del renglon " + codigo + ".");
            }
        }
        if (!productos.isEmpty()) {
            revisarProducto = true;
        }
        if (comprobados.size() != renglones.size()) {
            throw new IllegalArgumentException("El original incluye otros renglones.");
        }
        if (orden.getTotal() == null || total.compareTo(orden.getTotal()) != 0) {
            throw new IllegalArgumentException("El total de la OC original difiere del total con impuestos.");
        }
    }
}
