import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrden;
import ar.com.ospim.compras.requerimientos.helper.ConciliacionOrdenExterna;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

public class ComprasConciliacionOrdenExternaTest {
    private static final String SEGUIMIENTO = "8227\t1542\t6000\t\t\tMedicamento\tProveedor SA\t30-11111111-1\t\t\t\t4/10/2026";
    private static final String ORIGINAL = "8227\t00134\tMedicamento\t2\t12,25\t24,50\tArchivo OC 8227, version 2";
    private static int checks;

    public static void main(String[] args) throws Exception {
        ConciliacionOrdenExterna fila = leer(SEGUIMIENTO, ORIGINAL);
        RequerimientoCompraOrden orden = new RequerimientoCompraOrden();
        orden.setIdRequerimientoCompra(1542);
        orden.setIdReclamoPrestacional(6000);
        orden.setProveedor("Proveedor S.A.");
        orden.setProveedorCuit("30111111111");
        RequerimientoCompraDetalle detalle = new RequerimientoCompraDetalle();
        detalle.setCodigoItem("00134");
        detalle.setDescripcionItem("Medicamento");
        detalle.setCantidad(Integer.valueOf(2));
        detalle.setPrecioUnitarioEstimado(new BigDecimal("12.25"));
        orden.setDetalles(Arrays.asList(new RequerimientoCompraDetalle[] { detalle }));
        fila.validar(orden);
        comprobar(!fila.requiereRevision());
        ConciliacionOrdenExterna multilinea = leer(SEGUIMIENTO.replace("Medicamento","\"Medicamento\""), ORIGINAL);
        multilinea.validar(orden);
        comprobar(!multilinea.requiereRevision());
        List<ConciliacionOrdenExterna> conAjena = ConciliacionOrdenExterna.leer(SEGUIMIENTO, ORIGINAL + "\n999\totro");
        comprobar(conAjena.size()==2 && conAjena.get(0).resultado==null && conAjena.get(1).resultado!=null);
        comprobar(fila.huella().equals(leer(SEGUIMIENTO, ORIGINAL.replace("12,25", "12.250")).huella()));
        comprobar(!fila.huella().equals(leer(SEGUIMIENTO, ORIGINAL.replace("version 2", "version 3")).huella()));
        ConciliacionOrdenExterna discrepante = leer(SEGUIMIENTO.replace("Medicamento","Otro 1,7 mg"), ORIGINAL);
        discrepante.validar(orden);
        comprobar(discrepante.revisarProducto);
        rechazada(leer(SEGUIMIENTO, ORIGINAL.replace("Medicamento","Otra presentacion")), orden);
        rechazada(leer(SEGUIMIENTO.replace("6000", "6001"), ORIGINAL), orden);
        rechazada(leer(SEGUIMIENTO, ORIGINAL.replace("00134","00135")), orden);
        rechazada(leer(SEGUIMIENTO, ORIGINAL.replace("12,25","12,00")), orden);
        rechazada(leer(SEGUIMIENTO, ORIGINAL.replace("24,50","25,50")), orden);
        rechazada(leer(SEGUIMIENTO, ""), orden);
        comprobar(leer(SEGUIMIENTO.replace("4/10/2026", "31/02/2026"), ORIGINAL).resultado != null);
        comprobar(leer(SEGUIMIENTO, ORIGINAL + "\n" + ORIGINAL).resultado != null);
        List<ConciliacionOrdenExterna> duplicadas = ConciliacionOrdenExterna.leer(SEGUIMIENTO+"\n"+SEGUIMIENTO, ORIGINAL);
        comprobar(duplicadas.size() == 2 && duplicadas.get(0).resultado != null && duplicadas.get(1).resultado != null);
        comprobar("6/0/3/14.5".equals(ConciliacionOrdenExterna.clavePrestacion(6,0,new BigDecimal("3.0"),new BigDecimal("14.50"))));
        comprobar("".equals(ConciliacionOrdenExterna.clavePrestacion(6,2,new BigDecimal("3"),BigDecimal.ONE)));
        System.out.println("CONCILIACION_OC_OK checks=" + checks);
    }

    private static ConciliacionOrdenExterna leer(String fila, String detalle) {
        return ConciliacionOrdenExterna.leer(fila, detalle).get(0);
    }
    private static void rechazada(ConciliacionOrdenExterna fila, RequerimientoCompraOrden orden) {
        try { fila.validar(orden); } catch (IllegalArgumentException bloqueo) { checks++; return; }
        throw new AssertionError("La conciliacion acepto evidencia diferente o insuficiente.");
    }
    private static void comprobar(boolean condicion) {
        if (!condicion) throw new AssertionError("Resultado inesperado en comprobacion " + (checks+1));
        checks++;
    }
}
