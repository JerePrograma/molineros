package ar.com.ospim.compras.requerimientos.helper;

import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativaDetalle;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Una oferta sin relevar, un renglon no cotizado y un precio comercial cero son distintos. */
public class ComprasOfertaHistoricaRpTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        RequerimientoCompraComparativaDetalle d = new RequerimientoCompraComparativaDetalle();
        d.setIdPrestacion(21);
        d.setCodigo("PRUEBA");
        rechaza(d, "");
        rechaza(d, "COTIZADO");
        RequerimientoCompraComparativaHelper.validarRenglonHistorico(d, "NO_COTIZADO");
        comprobar(d.getCantidad() == null && d.getImporteUnitario() == null);
        d.setCantidad(Integer.valueOf(2));
        rechaza(d, "NO_COTIZADO");
        rechaza(d, "COTIZADO");
        d.setImporteUnitario(BigDecimal.ZERO);
        RequerimientoCompraComparativaHelper.validarRenglonHistorico(d, "COTIZADO");
        comprobar(d.getCantidad().intValue() == 2 && d.getImporteUnitario().signum() == 0);
        d.setImporteUnitario(new BigDecimal("-1.00"));
        rechaza(d, "COTIZADO");
        d.setCantidad(Integer.valueOf(0));
        d.setImporteUnitario(BigDecimal.ZERO);
        rechaza(d, "COTIZADO");

        RequerimientoCompraComparativa oferta = RequerimientoCompraComparativa.paraMapeo();
        oferta.setIdComparativa(3);
        oferta.setIdPrestador(7);
        d.setIdDetalle(11);
        d.setCantidad(Integer.valueOf(1));
        oferta.setDetalles(Collections.singletonList(d));
        RequerimientoCompra r = RequerimientoCompra.paraMapeo();
        RequerimientoCompraDetalle renglon = new RequerimientoCompraDetalle();
        renglon.setIdPrestacion(Integer.valueOf(21));
        renglon.setCantidad(Integer.valueOf(1));
        r.setDetalles(Collections.singletonList(renglon));
        RequerimientoCompraComparativaHelper helper = new RequerimientoCompraComparativaHelper();
        helper.calcular(oferta);
        List<Map<String, ?>> filas = helper.filasPdf(r, Collections.singletonList(oferta));
        comprobar(filas.size() == 1);
        for (String condicion : new String[] {"pago", "plazo", "fecha", "validez", "envio"}) {
            comprobar("No informada".equals(filas.get(0).get(condicion)));
        }
        comprobar("0".equals(filas.get(0).get("importe")));
        comprobar(oferta.getFormaPago() == null);
        System.out.println("OFERTA_HISTORICA_RP_OK checks=" + checks);
    }

    private static void rechaza(RequerimientoCompraComparativaDetalle d, String estado) {
        try {
            RequerimientoCompraComparativaHelper.validarRenglonHistorico(d, estado);
            throw new AssertionError("El estado y los valores debian ser rechazados");
        } catch (IllegalArgumentException esperado) {
            checks++;
        }
    }

    private static void comprobar(boolean condicion) {
        if (!condicion) throw new AssertionError("Oferta historica: comprobacion " + (checks + 1));
        checks++;
    }
}
