import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativaDetalle;
import ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraComparativaHelper;
import java.lang.reflect.Method;
import java.lang.reflect.Field;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.CallableStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.HashMap;
import java.util.Iterator;
import ar.com.ospim.compras.requerimientos.service.BusquedaRequerimientoCompraServiceImpl;
import ar.com.ospim.compras.requerimientos.service.BusquedaRequerimientoCompraServiceUtil;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceImpl;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Referencia: ComprasCorreccionJavaTransaccionTest; Helper real sin DB ni UI. */
public class ComprasComparativaRecuperacionTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        probarLecturaVigente();
        if (args.length > 0 && "baseline".equals(args[0])) {
            System.out.println("COMPARATIVA_RECUPERACION_LECTURA_VIGENTE checks=" + checks);
            return;
        }
        probarModeloVigente();
        probarEnvioSoloEnLaOfertaAlternativa();
        probarAusenciaDeComparativa();
        probarCotizacionParcial();
        probarDiagnostico();
        probarFirma();
        probarReparacionTransaccional();
        probarPresupuestoSinColumnaEnRp();
        probarGeneracionDocumental();
        probarSelloDocumental();
        System.out.println("COMPARATIVA_RECUPERACION_OK checks=" + checks);
    }

    private static void probarLecturaVigente() throws Exception {
        RequerimientoCompra r = requerimiento();
        RequerimientoCompraComparativa c = comparativa();
        List<RequerimientoCompraComparativaDetalle> guardados = c.getDetalles();
        completarDetalles(new RequerimientoCompraComparativaHelper(), r, c);
        verificar(c.getDetalles().size() == 1 && c.getDetalles().get(0).getIdPrestacion() == 1,
                "La comparativa selecciona las prestaciones vigentes");
        verificar(guardados.size() == 2 && guardados.get(1).getIdDetalle() == 366,
                "La consulta no retira el renglon historico de los datos guardados");
    }

    private static void probarModeloVigente() throws Exception {
        RequerimientoCompra r = requerimiento();
        RequerimientoCompraDetalle primera = r.getDetalles().get(0);
        primera.setCantidad(Integer.valueOf(40));
        primera.setPrecioUnitarioEstimado(new BigDecimal("999.99"));
        RequerimientoCompraDetalle nueva = new RequerimientoCompraDetalle();
        nueva.setIdPrestacion(Integer.valueOf(3));
        nueva.setCodigoItem("COD3");
        nueva.setDescripcionItem("Prestacion sin cotizar");
        nueva.setCantidad(Integer.valueOf(8));
        r.getDetalles().add(nueva);
        List<RequerimientoCompraComparativa> ofertas = lista();
        RequerimientoCompraComparativa ganadora = ofertas.get(1);
        primera.setIdPrestadorAdjudicado(Integer.valueOf(ganadora.getIdPrestador()));
        ganadora.getDetalles().get(0).setCantidad(Integer.valueOf(3));
        ganadora.getDetalles().get(0).setImporteUnitario(new BigDecimal("20.50"));
        ganadora.setIva(new BigDecimal("5.00"));
        ganadora.setIibb(new BigDecimal("2.00"));
        RequerimientoCompraComparativaHelper helper = new RequerimientoCompraComparativaHelper();
        for (RequerimientoCompraComparativa oferta : ofertas) {
            completarDetalles(helper, r, oferta);
            verificar(oferta.getDetalles().size() == 2 && oferta.getDetalles().get(1).getIdPrestacion() == 3,
                    "Lectura incluye nueva prestacion y excluye del calculo la prestacion retirada");
        }
        Map<String, Map<String, ?>> proveedores = new HashMap<String, Map<String, ?>>();
        List<Map<String, ?>> filas = helper.filasReportePdf(r, ofertas, proveedores);
        verificar("COD1 - Prestacion vigente".equals(filas.get(0).get("etiqueta"))
                && "3".equals(filas.get(0).get("unidad")), "Unidad y nombre vigentes con el ganador en segunda columna");
        verificar("COD3 - Prestacion sin cotizar".equals(filas.get(1).get("etiqueta"))
                && "0".equals(filas.get(1).get("unidad")), "Renglon vigente sin ninguna cotizacion permanece con unidad cero");
        Map<?, ?> celdas = (Map<?, ?>) filas.get(0).get("proveedores");
        Map<?, ?> celdaGanadora = (Map<?, ?>) celdas.get(String.valueOf(ganadora.getIdPrestador()));
        Map<?, ?> celdaOtra = (Map<?, ?>) celdas.get(String.valueOf(ofertas.get(0).getIdPrestador()));
        verificar("20.50".equals(celdaGanadora.get("importe")) && "61.50".equals(celdaGanadora.get("subtotal"))
                && "68.50".equals(celdaGanadora.get("total")), "Ganador usa precio, subtotal e impuestos de su oferta vigente");
        verificar("100.00".equals(celdaOtra.get("importe")) && "100.00".equals(celdaOtra.get("subtotal"))
                && "100.00".equals(celdaOtra.get("total")), "Otro proveedor conserva el precio y cantidad de su propia oferta");
        verificar(primera.getCantidad().intValue() == 40 && nueva.getCantidad().intValue() == 8,
                "Imprimir mantiene intacto el detalle almacenado del requerimiento");
        primera.setIdPrestadorAdjudicado(Integer.valueOf(ofertas.get(0).getIdPrestador()));
        filas = helper.filasReportePdf(r, ofertas, proveedores);
        verificar("1".equals(filas.get(0).get("unidad")), "Reasignar el ganador cambia la cantidad mostrada");
        primera.setIdPrestadorAdjudicado(null);
        filas = helper.filasReportePdf(r, ofertas, proveedores);
        verificar("40".equals(filas.get(0).get("unidad")) && "8".equals(filas.get(1).get("unidad")),
                "Sin adjudicar se conservan las cantidades solicitadas");
        primera.setIdPrestadorAdjudicado(Integer.valueOf(77));
        filas = helper.filasReportePdf(r, ofertas, proveedores);
        verificar("40".equals(filas.get(0).get("unidad")) && "8".equals(filas.get(1).get("unidad")),
                "Adjudicacion historica sin oferta estructurada conserva las cantidades solicitadas");
        RequerimientoCompraComparativa retirada = comparativa();
        retirada.getDetalles().remove(0);
        ofertas.set(0, retirada);
        primera.setIdPrestadorAdjudicado(Integer.valueOf(retirada.getIdPrestador()));
        completarDetalles(helper, r, retirada);
        filas = helper.filasReportePdf(r, ofertas, proveedores);
        verificar("0".equals(filas.get(0).get("unidad")) && "0".equals(filas.get(1).get("unidad")),
                "Presupuesto estructurado con todas sus prestaciones retiradas deja las activas en cero");
        RequerimientoCompraComparativa sinDesglose = comparativa();
        sinDesglose.getDetalles().clear();
        ofertas.set(0, sinDesglose);
        completarDetalles(helper, r, sinDesglose);
        filas = helper.filasReportePdf(r, ofertas, proveedores);
        verificar("40".equals(filas.get(0).get("unidad")) && "8".equals(filas.get(1).get("unidad")),
                "Cabecera sin ningun renglon historico conserva las cantidades solicitadas");
    }

    private static void completarDetalles(RequerimientoCompraComparativaHelper helper, RequerimientoCompra r,
            RequerimientoCompraComparativa oferta) throws Exception {
        Method completar = RequerimientoCompraComparativaHelper.class.getDeclaredMethod(
                "completarDetalles", new Class[] {RequerimientoCompra.class, RequerimientoCompraComparativa.class});
        completar.setAccessible(true);
        completar.invoke(helper, new Object[] {r, oferta});
    }

    private static void probarEnvioSoloEnLaOfertaAlternativa() throws Exception {
        RequerimientoCompra r = requerimiento();
        RequerimientoCompraComparativa ganador = comparativa();
        ganador.getDetalles().remove(1);
        ganador.getDetalles().add(detalle(367, 2, 1, "0.00"));
        r.getDetalles().get(0).setIdPrestador(Integer.valueOf(ganador.getIdPrestador()));
        RequerimientoCompraComparativa otro = comparativa();
        otro.setIdComparativa(110);
        otro.setIdPrestador(88);
        RequerimientoCompraDetalle envio = new RequerimientoCompraDetalle(Integer.valueOf(512));
        envio.setIdPrestacion(Integer.valueOf(2));
        envio.setCodigoItem("9999009");
        envio.setDescripcionItem("Gastos de envio");
        envio.setCantidad(Integer.valueOf(0));
        envio.setPrecioUnitarioEstimado(BigDecimal.ZERO);
        List<RequerimientoCompraDetalle> omitidos = new ArrayList<RequerimientoCompraDetalle>();
        omitidos.add(envio);
        RequerimientoCompraComparativaHelper helper = new RequerimientoCompraComparativaHelper();
        Method preparar = RequerimientoCompraComparativaHelper.class.getDeclaredMethod(
                "renglonesComparables", new Class[] {List.class, List.class});
        List<RequerimientoCompraDetalle> activos = r.getDetalles();
        preparar.setAccessible(true);
        r.setDetalles((List<RequerimientoCompraDetalle>) preparar.invoke(helper, new Object[] {activos, omitidos}));
        completarDetalles(helper, r, ganador);
        completarDetalles(helper, r, otro);
        verificar(activos.size() == 1 && r.getDetalles().size() == 2, "El envio solo se incorpora a la comparativa");
        verificar(ganador.getNeto().compareTo(new BigDecimal("100.00")) == 0
                && otro.getNeto().compareTo(new BigDecimal("135.00")) == 0,
                "Cada grilla totaliza solo el envio de su oferta");
        List<RequerimientoCompraComparativa> ofertas = new ArrayList<RequerimientoCompraComparativa>();
        ofertas.add(ganador);
        ofertas.add(otro);
        List<Map<String, ?>> filas = helper.filasReportePdf(r, ofertas, new HashMap<String, Map<String, ?>>());
        Map<?, ?> celdas = (Map<?, ?>) filas.get(1).get("proveedores");
        Map<?, ?> gratis = (Map<?, ?>) celdas.get(String.valueOf(ganador.getIdPrestador()));
        Map<?, ?> pago = (Map<?, ?>) celdas.get("88");
        verificar("9999009 - Gastos de envio".equals(filas.get(1).get("etiqueta"))
                && "0".equals(filas.get(1).get("unidad")) && "0.00".equals(gratis.get("subtotal"))
                && "2".equals(pago.get("cantidad")) && "17.50".equals(pago.get("importe"))
                && "35.00".equals(pago.get("subtotal")), "PDF compara el envio sin adjudicar su costo al ganador");
        omitidos.clear();
        List<?> sinEnvio = (List<?>) preparar.invoke(helper, new Object[] {r.getDetalles(), omitidos});
        verificar(sinEnvio.size() == 1, "El cero historico sin oferta no forma parte de la comparativa");
    }

    private static void probarCotizacionParcial() throws Exception {
        RequerimientoCompra r = requerimiento();
        List<RequerimientoCompraComparativa> ofertas = lista();
        RequerimientoCompraComparativa ganador = ofertas.get(0);
        r.getDetalles().get(0).setIdPrestadorAdjudicado(Integer.valueOf(ganador.getIdPrestador()));
        RequerimientoCompraComparativaDetalle d = ganador.getDetalles().get(0);
        d.setCantidad(Integer.valueOf(7));
        d.setImporteUnitario(null);
        RequerimientoCompraComparativaHelper helper = new RequerimientoCompraComparativaHelper();
        for (RequerimientoCompraComparativa oferta : ofertas) {
            completarDetalles(helper, r, oferta);
        }
        Map<String, ?> fila = helper.filasPdf(r, ofertas).get(0);
        verificar("7".equals(fila.get("unidad")) && "".equals(fila.get("importe")) && "".equals(fila.get("subtotal")),
                "Una cotizacion solo con cantidad muestra la cantidad y deja vacios precio y subtotal");
        d.setCantidad(null);
        d.setImporteUnitario(new BigDecimal("12.75"));
        helper.calcular(ganador);
        fila = helper.filasPdf(r, ofertas).get(0);
        verificar("".equals(fila.get("unidad")) && "12.75".equals(fila.get("importe")) && "".equals(fila.get("subtotal")),
                "Una cotizacion solo con precio deja vacias la cantidad desconocida y el subtotal");
    }

    private static void probarAusenciaDeComparativa() {
        RequerimientoCompra r = requerimiento();
        List<RequerimientoCompraComparativa> ofertas = new ArrayList<RequerimientoCompraComparativa>();
        IllegalArgumentException sinOfertas = errorDeReporte(r, ofertas);
        RequerimientoCompraComparativa borrador = comparativa();
        borrador.setIdComparativa(0);
        ofertas.add(borrador);
        IllegalArgumentException sinCabeceraGuardada = errorDeReporte(r, ofertas);
        verificar(sinOfertas instanceof RequerimientoCompraComparativaHelper.SinComparativaGuardadaException
                && sinCabeceraGuardada instanceof RequerimientoCompraComparativaHelper.SinComparativaGuardadaException,
                "Sin ofertas o con solo borradores se informa ausencia de comparativa guardada");
        ofertas.add(comparativa());
        r.getDetalles().clear();
        IllegalArgumentException error = errorDeReporte(r, ofertas);
        verificar(!(error instanceof RequerimientoCompraComparativaHelper.SinComparativaGuardadaException)
                && error.getMessage().indexOf("no tiene prestaciones") >= 0,
                "Una comparativa guardada con requerimiento sin prestaciones falla por datos invalidos");
    }

    private static IllegalArgumentException errorDeReporte(RequerimientoCompra r,
            List<RequerimientoCompraComparativa> ofertas) {
        try {
            new RequerimientoCompraComparativaHelper().filasReportePdf(r, ofertas,
                    new HashMap<String, Map<String, ?>>());
        } catch (IllegalArgumentException esperado) {
            return esperado;
        }
        throw new AssertionError("El reporte genero filas sin los datos requeridos");
    }

    private static void probarDiagnostico() throws Exception {
        RequerimientoCompra r = requerimiento();
        List<RequerimientoCompraComparativa> raw = lista();
        marcarBaja(raw.get(0).getDetalles().get(1), true);
        List<RequerimientoCompraComparativa> fuera = inconsistencias(r, raw);
        verificar(fuera.size() == 2, "Diagnostico conserva ambos proveedores afectados");
        verificar(fuera.get(0).getIdComparativa() == 109 && fuera.get(1).getIdComparativa() == 110,
                "Diagnostico conserva identidad de cada comparativa");
        verificar(fuera.get(0).getDetalles().size() == 1 && fuera.get(1).getDetalles().size() == 1,
                "Diagnostico muestra solamente prestaciones fuera del requerimiento");
        RequerimientoCompraComparativaDetalle d = fuera.get(0).getDetalles().get(0);
        verificar(d.getIdDetalle() == 366 && d.getIdPrestacion() == 2,
                "Diagnostico conserva identidad exacta de la fila retirada");
        verificar(d.getCantidad().intValue() == 2 && d.getImporteUnitario().compareTo(new BigDecimal("17.50")) == 0,
                "Diagnostico conserva cantidad e importe para revision del usuario");
        verificar(baja(d), "Diagnostico conserva evidencia de baja real");
        verificar(!baja(fuera.get(1).getDetalles().get(0)),
                "Diagnostico no inventa baja para una referencia sin historial");
        verificar(raw.get(0).getDetalles().size() == 2 && raw.get(1).getDetalles().size() == 2,
                "Diagnosticar no altera las listas de cotizacion originales");
        raw.get(0).getDetalles().remove(1);
        raw.get(1).getDetalles().remove(1);
        verificar(inconsistencias(r, raw).isEmpty(), "Comparativa coherente no presenta reparacion");
    }

    private static void probarFirma() throws Exception {
        RequerimientoCompra r = requerimiento();
        List<RequerimientoCompraComparativa> raw = lista();
        String inicial = firma(r, raw);
        verificar(inicial != null && inicial.length() > 0, "Firma de revision no vacia");
        verificar(inicial.equals(firma(r, raw)), "Firma estable para la misma revision");
        RequerimientoCompraComparativaDetalle d = raw.get(0).getDetalles().get(1);
        d.setImporteUnitario(new BigDecimal("18.00"));
        verificar(!inicial.equals(firma(r, raw)), "Precio cambiado invalida confirmacion anterior");
        d.setImporteUnitario(new BigDecimal("17.50"));
        d.setCantidad(Integer.valueOf(3));
        verificar(!inicial.equals(firma(r, raw)), "Cantidad cambiada invalida confirmacion anterior");
        d.setCantidad(Integer.valueOf(2));
        d.setIdDetalle(999);
        verificar(!inicial.equals(firma(r, raw)), "Otra fila guardada invalida confirmacion anterior");
        d.setIdDetalle(366);
        raw.get(0).setIdPrestador(999);
        verificar(!inicial.equals(firma(r, raw)), "Otro proveedor invalida confirmacion anterior");
        raw.get(0).setIdPrestador(92967);
        r.getDetalles().get(0).setIdPrestacion(Integer.valueOf(3));
        verificar(!inicial.equals(firma(r, raw)), "Prestaciones vigentes cambiadas invalidan confirmacion");
    }

    private static List<RequerimientoCompraComparativa> lista() {
        List<RequerimientoCompraComparativa> raw = new ArrayList<RequerimientoCompraComparativa>();
        raw.add(comparativa());
        RequerimientoCompraComparativa otra = comparativa();
        otra.setIdComparativa(110);
        otra.setIdPrestador(92266);
        otra.setPrestador("Segundo proveedor de prueba");
        otra.getDetalles().get(0).setIdDetalle(451);
        otra.getDetalles().get(1).setIdDetalle(466);
        otra.getDetalles().get(1).setImporteUnitario(BigDecimal.ZERO);
        raw.add(otra);
        return raw;
    }

    private static List<RequerimientoCompraComparativa> inconsistencias(RequerimientoCompra r,
            List<RequerimientoCompraComparativa> raw) throws Exception {
        Method metodo = RequerimientoCompraComparativaHelper.class.getMethod("obtenerInconsistencias",
                new Class[] {RequerimientoCompra.class, List.class});
        return (List<RequerimientoCompraComparativa>) metodo.invoke(
                new RequerimientoCompraComparativaHelper(), new Object[] {r, raw});
    }

    private static String firma(RequerimientoCompra r, List<RequerimientoCompraComparativa> raw) throws Exception {
        Method metodo = RequerimientoCompraComparativaHelper.class.getMethod("firmaRecuperacion",
                new Class[] {RequerimientoCompra.class, List.class});
        return (String) metodo.invoke(new RequerimientoCompraComparativaHelper(), new Object[] {r, raw});
    }

    private static void marcarBaja(RequerimientoCompraComparativaDetalle d, boolean valor) throws Exception {
        Method metodo = RequerimientoCompraComparativaDetalle.class.getMethod("setBajaReal", new Class[] {Boolean.TYPE});
        metodo.invoke(d, new Object[] {Boolean.valueOf(valor)});
    }

    private static boolean baja(RequerimientoCompraComparativaDetalle d) throws Exception {
        Method metodo = RequerimientoCompraComparativaDetalle.class.getMethod("isBajaReal", new Class[0]);
        return ((Boolean) metodo.invoke(d, new Object[0])).booleanValue();
    }

    private static void probarPresupuestoSinColumnaEnRp() throws Exception {
        RequerimientoCompra r = new RequerimientoCompra() {
            public boolean isReclamoRP() { return true; }
        };
        r.setDetalles(requerimiento().getDetalles());
        List<RequerimientoCompraComparativa> ofertas = new ArrayList<RequerimientoCompraComparativa>();
        ofertas.add(comparativa());
        ofertas.add(RequerimientoCompraComparativa.paraMapeo());
        try {
            new RequerimientoCompraComparativaHelper().filasPdf(r, ofertas);
            throw new AssertionError("No se debe generar un PDF parcial para el RP");
        } catch (RequerimientoCompraComparativaHelper.SinComparativaGuardadaException e) {
            verificar(e.getMessage().indexOf("archivada") >= 0, "Un original historico precede a una grilla con ofertas faltantes");
        }
    }

    private static void probarSelloDocumental() throws Exception {
        Class tipo = ar.com.ospim.compras.requerimientos.helper.RecuperacionDocumentoComparativaHelper.class;
        Method firma = tipo.getDeclaredMethod("huellaContenido", RequerimientoCompra.class, Integer.TYPE, List.class, String.class);
        Method digest = tipo.getDeclaredMethod("digest", byte[].class);
        Method sello = tipo.getDeclaredMethod("validarSello", String.class, byte[].class, String.class);
        firma.setAccessible(true); digest.setAccessible(true); sello.setAccessible(true);
        RequerimientoCompra r = requerimiento();
        List<RequerimientoCompraComparativa> ofertas = java.util.Collections.singletonList(comparativa());
        String fuentes = "34=11/DL135v1";
        String huella = (String)firma.invoke(null, r, Integer.valueOf(66720), ofertas, fuentes);
        byte[] pdf = new byte[] {1, 4, 9};
        String marca = "Recuperacion | PDF " + digest.invoke(null, new Object[] {pdf}) + " | Huella " + huella;
        r.setEstado(6);
        verificar(huella.equals(firma.invoke(null, r, Integer.valueOf(66720), ofertas, fuentes)), "El pase de estado conserva el sello");
        verificar(!huella.equals(firma.invoke(null, r, Integer.valueOf(66720), ofertas, "34=11/DL135v2")), "La nueva version del original cambia el sello");
        r.getDetalles().get(0).setCodigoItem("COD_NUEVO");
        verificar(!huella.equals(firma.invoke(null, r, Integer.valueOf(66720), ofertas, fuentes)), "El codigo visible cambia el sello");
        sello.invoke(null, marca, pdf, huella);
        pdf[0] = 2;
        try {
            sello.invoke(null, marca, pdf, huella);
            throw new AssertionError("El contenido distinto debio rechazarse");
        } catch (java.lang.reflect.InvocationTargetException esperado) {
            verificar(esperado.getCause() instanceof IllegalArgumentException, "Una nueva version del PDF con la misma descripcion se rechaza");
        }
    }

    private static void probarGeneracionDocumental() throws Exception {
        Method generable = ar.com.ospim.compras.requerimientos.helper.RecuperacionDocumentoComparativaHelper.class
                .getDeclaredMethod("esGenerable", RequerimientoCompra.class, List.class, java.util.Set.class);
        generable.setAccessible(true);
        RequerimientoCompra r = requerimiento();
        RequerimientoCompraComparativa ganadora = comparativa();
        int prestador = ganadora.getIdPrestador();
        ganadora.getDetalles().remove(1);
        r.getDetalles().get(0).setIdPrestador(Integer.valueOf(prestador));
        r.getDetalles().get(0).setPrecioUnitarioEstimado(new BigDecimal("100.00"));
        List<RequerimientoCompraComparativa> ofertas = new ArrayList<RequerimientoCompraComparativa>();
        ofertas.add(ganadora);
        java.util.Set<Integer> originales = new java.util.HashSet<Integer>();
        originales.add(Integer.valueOf(prestador));
        verificar(Boolean.TRUE.equals(generable.invoke(null, r, ofertas, originales)), "Oferta original coincide con el adjudicado");
        originales.add(Integer.valueOf(27));
        verificar(Boolean.FALSE.equals(generable.invoke(null, r, ofertas, originales)), "Falta transcribir una oferta");
        RequerimientoCompraComparativa otra = comparativa();
        otra.setIdPrestador(27);
        otra.getDetalles().remove(1);
        ofertas.add(otra);
        otra.getDetalles().get(0).setCantidad(Integer.valueOf(2));
        verificar(Boolean.TRUE.equals(generable.invoke(null, r, ofertas, originales)), "Otro oferente puede cotizar una cantidad distinta");
        RequerimientoCompraComparativaHelper helper = new RequerimientoCompraComparativaHelper();
        helper.calcular(otra);
        Map<String, ?> cantidadDistinta = helper.filasPdf(r, ofertas).get(1);
        String visible = String.valueOf(cantidadDistinta.get("unitarioVisible"));
        verificar(visible.indexOf("2") >= 0 && visible.indexOf("\u00d7") >= 0 && visible.indexOf("100,00") >= 0,
                "El PDF muestra las dos unidades que cotizo el segundo oferente y su unitario");
        otra.getDetalles().get(0).setCantidad(Integer.valueOf(1));
        otra.getDetalles().get(0).setImporteUnitario(null);
        verificar(Boolean.FALSE.equals(generable.invoke(null, r, ofertas, originales)), "Par incompleto impide generar");
        otra.getDetalles().get(0).setCantidad(null);
        verificar(Boolean.FALSE.equals(generable.invoke(null, r, ofertas, originales)), "No cotizado con subtotal residual requiere revision");
        otra.getDetalles().get(0).setSubtotal(null);
        verificar(Boolean.TRUE.equals(generable.invoke(null, r, ofertas, originales)), "No cotizado explicitamente se conserva");
        helper.calcular(otra);
        Map<String, ?> sinCotizar = helper.filasPdf(r, ofertas).get(1);
        verificar("".equals(sinCotizar.get("importe")) && "".equals(sinCotizar.get("subtotal"))
                && "No cotiz\u00f3".equals(sinCotizar.get("unitarioVisible")), "El PDF distingue el renglon no cotizado");
        otra.getDetalles().get(0).setCantidad(Integer.valueOf(1));
        otra.getDetalles().get(0).setImporteUnitario(BigDecimal.ZERO);
        helper.calcular(otra);
        Map<String, ?> cero = helper.filasPdf(r, ofertas).get(1);
        verificar("0".equals(cero.get("importe")) && "0.00".equals(cero.get("subtotal"))
                && String.valueOf(cero.get("unitarioVisible")).indexOf("0,00") >= 0, "El precio cero explicito tiene unitario y subtotal visibles");
        verificar(Boolean.TRUE.equals(generable.invoke(null, r, ofertas, originales)), "Unitario cero explicito es valido");
        otra.getDetalles().remove(0);
        verificar(Boolean.FALSE.equals(generable.invoke(null, r, ofertas, originales)), "Una fila ausente no simula no cotizado");
        ofertas.remove(otra);
        originales.remove(Integer.valueOf(27));
        r.getDetalles().get(0).setPrecioUnitarioEstimado(new BigDecimal("95.00"));
        verificar(Boolean.FALSE.equals(generable.invoke(null, r, ofertas, originales)), "Total adjudicado incompatible requiere conciliacion");
    }

    private static RequerimientoCompra requerimiento() {
        RequerimientoCompra r = RequerimientoCompra.paraMapeo();
        r.setIdRequerimientoCompra(1405);
        r.setEstado(3);
        List<RequerimientoCompraDetalle> detalles = new ArrayList<RequerimientoCompraDetalle>();
        RequerimientoCompraDetalle d = new RequerimientoCompraDetalle();
        d.setId(Integer.valueOf(511));
        d.setIdPrestacion(Integer.valueOf(1));
        d.setCodigoItem("COD1");
        d.setDescripcionItem("Prestacion vigente");
        d.setCantidad(Integer.valueOf(1));
        detalles.add(d);
        r.setDetalles(detalles);
        return r;
    }

    private static RequerimientoCompraComparativa comparativa() {
        RequerimientoCompraComparativa c = RequerimientoCompraComparativa.paraMapeo();
        c.setIdComparativa(109);
        c.setIdRequerimiento(1405);
        c.setIdPrestador(92967);
        c.setPrestador("Proveedor de prueba");
        c.getDetalles().add(detalle(351, 1, 1, "100.00"));
        c.getDetalles().add(detalle(366, 2, 2, "17.50"));
        return c;
    }

    private static RequerimientoCompraComparativaDetalle detalle(int id, int prestacion,
            int cantidad, String importe) {
        RequerimientoCompraComparativaDetalle d = new RequerimientoCompraComparativaDetalle();
        d.setIdDetalle(id);
        d.setIdPrestacion(prestacion);
        d.setCodigo("COD" + prestacion);
        d.setPrestacion("Prestacion " + prestacion);
        d.setCantidad(Integer.valueOf(cantidad));
        d.setImporteUnitario(new BigDecimal(importe));
        return d;
    }


    /** Mismo patron de ComprasCorreccionJavaTransaccionTest: Helper y JDBC reales sobre una conexion simulada. */
    private static void probarReparacionTransaccional() throws Exception {
        Field buscar = BusquedaRequerimientoCompraServiceUtil.class.getDeclaredField("instance");
        Field editar = EditarRequerimientoCompraServiceUtil.class.getDeclaredField("instance");
        buscar.setAccessible(true); editar.setAccessible(true);
        Object anteriorBuscar = buscar.get(null); Object anteriorEditar = editar.get(null);
        try {
            for (int estado = 2; estado <= 3; estado++) {
                Estado e = estado(estado); instalar(e, buscar, editar);
                String antes = firma(e.requerimiento, e.guardadas);
                int retiradas = new RequerimientoCompraComparativaHelper().reparar(1405, antes, "recuperador_fixture");
                verificar(retiradas == 2 && e.commits == 1 && e.rollbacks == 0 && e.cerrada,
                        "Reparacion real confirma dos bajas en estado " + estado + " y cierra conexion");
                verificar(e.guardadas.size() == 2 && e.guardadas.get(0).getDetalles().size() == 1
                        && e.guardadas.get(1).getDetalles().size() == 1 && e.borrados == 2,
                        "Reparacion retira solamente las dos filas confirmadas y conserva proveedores");
                verificar(e.actualizaciones == 2 && "recuperador_fixture".equals(e.actor),
                        "JDBC real audita ambas cabeceras con el actor recibido");
                verificar(e.eventos.indexOf("LOCK_REQ") >= 0
                        && e.eventos.indexOf("LOCK_REQ") < e.eventos.indexOf("LOCK_COMP")
                        && e.eventos.indexOf("LOCK_COMP") < e.eventos.indexOf("WRITE"),
                        "Bloquea requerimiento y comparativas antes de escribir");
                List<RequerimientoCompraComparativa> esperadas = copia(e.iniciales);
                esperadas.get(0).getDetalles().remove(1); esperadas.get(1).getDetalles().remove(1);
                verificar(firma(e.requerimiento, esperadas).equals(firma(e.requerimiento, e.guardadas)),
                        "Reparacion conserva cabeceras, referencias, cantidades y precios restantes");
                verificar(inconsistencias(e.requerimiento, e.guardadas).isEmpty(),
                        "Reparacion real deja cero huerfanos");
                String despues = firma(e.requerimiento, e.guardadas);
                rechazo(e, despues, "acreditar");
                verificar(e.borrados == 2 && e.commits == 1 && e.rollbacks == 1,
                        "Repetir reparacion no vuelve a escribir ni devuelve falso exito");
            }
            Estado e = estado(2); instalar(e, buscar, editar);
            String vieja = firma(e.requerimiento, e.guardadas);
            e.guardadas.get(0).getDetalles().get(1).setImporteUnitario(new BigDecimal("999.00"));
            rechazo(e, vieja, "cambiaron");
            verificar(e.actualizaciones == 0 && e.borrados == 0 && e.rollbacks == 1 && e.commits == 0,
                    "Firma desactualizada rechazada sin escritura");

            e = estado(2); e.guardadas.get(1).getDetalles().get(1).setBajaReal(false);
            instalar(e, buscar, editar); rechazo(e, firma(e.requerimiento, e.guardadas), "acreditar");
            verificar(e.actualizaciones == 0 && e.borrados == 0 && e.rollbacks == 1,
                    "Una baja no acreditada impide toda la reparacion, incluso la baja demostrada");

            int[] bloqueados = {1, 4, 5, 6, 7, 99};
            for (int i = 0; i < bloqueados.length; i++) {
                e = estado(bloqueados[i]); instalar(e, buscar, editar);
                rechazo(e, firma(e.requerimiento, e.guardadas), "estado");
                verificar(e.borrados == 0 && e.actualizaciones == 0 && e.rollbacks == 1,
                        "Estado bloqueado " + bloqueados[i] + " no permite reparar");
            }
            e = estado(2); e.requerimiento.setBajaFecha(new java.util.Date(1)); instalar(e, buscar, editar);
            rechazo(e, firma(e.requerimiento, e.guardadas), "estado");
            verificar(e.actualizaciones == 0 && e.rollbacks == 1, "Requerimiento inactivo no permite reparar");
            for (int i = 0; i < 2; i++) {
                e = estado(2); e.rp = i == 0; e.orden = i == 1; instalar(e, buscar, editar);
                rechazo(e, firma(e.requerimiento, e.guardadas), "RP u orden");
                verificar(e.actualizaciones == 0 && e.borrados == 0 && e.rollbacks == 1,
                        "Asociacion " + (e.rp ? "RP" : "OC") + " bloquea reparacion bajo locks");
            }
            for (int modo = 1; modo <= 5; modo++) {
                e = estado(2); e.fallo = modo; instalar(e, buscar, editar);
                String antes = firma(e.requerimiento, e.guardadas);
                rechazo(e, antes, modo == 1 ? "persistencia" : modo == 4 || modo == 5 ? "confirmar" : "verificar");
                verificar(e.rollbacks == 1 && e.cerrada && e.commits == (modo == 4 ? 1 : 0),
                        "Fallo " + modo + " nunca informa exito y cierra conexion tras rollback");
                if (modo != 5) verificar(antes.equals(firma(e.requerimiento, e.guardadas)),
                        "Fallo " + modo + " revierte incluso escrituras parciales y conserva todas las filas");
            }
        } finally { buscar.set(null, anteriorBuscar); editar.set(null, anteriorEditar); }
    }

    private static void rechazo(Estado e, String firma, String fragmento) throws Exception {
        boolean rechazado = false;
        try { new RequerimientoCompraComparativaHelper().reparar(1405, firma, "recuperador_fixture"); }
        catch (Exception esperada) { rechazado = esperada.getMessage() != null
                && esperada.getMessage().indexOf(fragmento) >= 0; }
        verificar(rechazado, "Helper real rechaza " + fragmento);
    }

    private static Estado estado(int estado) throws Exception {
        Estado e = new Estado(); e.requerimiento = requerimiento(); e.requerimiento.setEstado(estado);
        e.guardadas = lista();
        for (RequerimientoCompraComparativa c : e.guardadas) {
            c.setFechaPresupuesto(new java.sql.Date(1794441600000L)); c.setFormaPago(Integer.valueOf(1));
            c.setPlazoEntrega("72 horas"); c.setValidezPresupuesto(Integer.valueOf(10));
            c.setEnvio("INCLUIDO"); c.setIva(new BigDecimal("21.00")); c.setIibb(new BigDecimal("3.00"));
            c.getDetalles().get(1).setBajaReal(true);
        }
        e.iniciales = copia(e.guardadas); e.confirmadas = copia(e.guardadas);
        e.con = (Connection) Proxy.newProxyInstance(ComprasComparativaRecuperacionTest.class.getClassLoader(),
                new Class[] {Connection.class}, e);
        return e;
    }

    private static List<RequerimientoCompraComparativa> copia(List<RequerimientoCompraComparativa> origen) {
        List<RequerimientoCompraComparativa> resultado = new ArrayList<RequerimientoCompraComparativa>();
        for (RequerimientoCompraComparativa c : origen) {
            RequerimientoCompraComparativa n = RequerimientoCompraComparativa.paraMapeo();
            n.setIdComparativa(c.getIdComparativa()); n.setIdRequerimiento(c.getIdRequerimiento());
            n.setIdPrestador(c.getIdPrestador()); n.setPrestador(c.getPrestador());
            n.setFechaPresupuesto(c.getFechaPresupuesto()); n.setFormaPago(c.getFormaPago());
            n.setPlazoEntrega(c.getPlazoEntrega()); n.setValidezPresupuesto(c.getValidezPresupuesto());
            n.setEnvio(c.getEnvio()); n.setIva(c.getIva()); n.setIibb(c.getIibb());
            for (RequerimientoCompraComparativaDetalle d : c.getDetalles()) {
                RequerimientoCompraComparativaDetalle x = new RequerimientoCompraComparativaDetalle();
                x.setIdDetalle(d.getIdDetalle()); x.setIdPrestacion(d.getIdPrestacion());
                x.setCantidad(d.getCantidad()); x.setImporteUnitario(d.getImporteUnitario());
                x.setBajaReal(d.isBajaReal()); x.setCodigo(d.getCodigo()); x.setPrestacion(d.getPrestacion());
                n.getDetalles().add(x);
            }
            resultado.add(n);
        }
        return resultado;
    }

    private static void instalar(Estado e, Field buscar, Field editar) throws Exception {
        buscar.set(null, new Lecturas(e)); editar.set(null, new Escrituras(e));
    }

    private static class Escrituras extends EditarRequerimientoCompraServiceImpl {
        private final Estado e;
        Escrituras(Estado estado) { e = estado; }
        public Transaccion abrirTransaccion() throws Exception {
            Constructor<Transaccion> c = Transaccion.class.getDeclaredConstructor(
                    EditarRequerimientoCompraServiceImpl.class, Connection.class);
            c.setAccessible(true); return c.newInstance(this, e.con);
        }
    }

    private static class Lecturas extends BusquedaRequerimientoCompraServiceImpl {
        private final Estado e;
        Lecturas(Estado estado) { e = estado; }
        public RequerimientoCompra getRequerimientoPersistido(Connection con, int id) throws Exception {
            if (con != e.con || id != 1405) throw new Exception("Contexto JDBC inesperado");
            return e.requerimiento;
        }
        public String getConfiguracionCompra(String clave, Connection con) throws Exception {
            if (con != e.con || !"COMPRAS_ESTADOS_IDS".equals(clave)) throw new Exception("Configuracion inesperada");
            return "PENDIENTE=1;A_COTIZAR=2;COTIZADO=3;RECLAMO_RP=4;ORDEN_COMPRA=5;PARA_AUTORIZAR=6;AUTORIZADO=7;ANULADO=99";
        }
    }

    private static class Estado implements InvocationHandler {
        Connection con; RequerimientoCompra requerimiento;
        List<RequerimientoCompraComparativa> guardadas, iniciales, confirmadas;
        List<String> eventos = new ArrayList<String>();
        boolean rp, orden, cerrada; int commits, rollbacks, actualizaciones, borrados, fallo; String actor;
        public Object invoke(Object proxy, Method metodo, Object[] args) throws Throwable {
            String n = metodo.getName();
            if ("commit".equals(n)) { commits++; if (fallo == 4) throw new SQLException("Commit incierto simulado"); confirmadas = copia(guardadas); return null; }
            if ("rollback".equals(n)) { rollbacks++; if (fallo == 5) throw new SQLException("Rollback fallido simulado"); guardadas = copia(confirmadas); return null; }
            if ("close".equals(n)) { cerrada = true; return null; }
            if ("isClosed".equals(n)) return Boolean.valueOf(cerrada);
            if ("setAutoCommit".equals(n)) return null;
            if ("getAutoCommit".equals(n)) return Boolean.FALSE;
            if ("prepareStatement".equals(n) || "prepareCall".equals(n)) return sentencia((String) args[0]);
            throw new UnsupportedOperationException(n);
        }
        private Object sentencia(final String sql) {
            return Proxy.newProxyInstance(ComprasComparativaRecuperacionTest.class.getClassLoader(),
                    new Class[] {sql.startsWith("{call") ? CallableStatement.class : PreparedStatement.class},
                    new InvocationHandler() {
                final Map<Integer, Object> p = new HashMap<Integer, Object>();
                public Object invoke(Object proxy, Method m, Object[] a) throws Throwable {
                    String n = m.getName();
                    if (n.startsWith("set")) { p.put((Integer) a[0], "setNull".equals(n) ? null : a[1]); return null; }
                    if ("close".equals(n)) return null;
                    if ("execute".equals(n) && sql.equals("SELECT * FROM compras.bloquear_requerimiento_y_detalles(?)")) {
                        verificar(Integer.valueOf(1405).equals(p.get(Integer.valueOf(1))), "Bloqueo del requerimiento esperado");
                        eventos.add("LOCK_REQ");
                        return Boolean.TRUE;
                    }
                    if ("executeQuery".equals(n)) return resultado(filas(sql, p));
                    throw new UnsupportedOperationException(n);
                }
            });
        }
        private RequerimientoCompraComparativa comparativaPorId(int id) {
            for (RequerimientoCompraComparativa c : guardadas) if (c.getIdComparativa() == id) return c;
            return null;
        }
        private List<Map<String, Object>> filas(String sql, Map<Integer, Object> p) throws Exception {
            List<Map<String, Object>> filas = new ArrayList<Map<String, Object>>();
            if (sql.startsWith("SELECT * FROM compras.guardar_cabecera_comparativa(")) {
                eventos.add("WRITE");
                actualizaciones++; actor = (String) p.get(Integer.valueOf(8));
                RequerimientoCompraComparativa c = comparativaPorId(((Integer) p.get(Integer.valueOf(11))).intValue());
                verificar(c != null && Integer.valueOf(1405).equals(p.get(Integer.valueOf(9)))
                        && Integer.valueOf(c.getIdPrestador()).equals(p.get(Integer.valueOf(10))), "UPDATE cabecera mantiene contexto");
                c.setFechaPresupuesto((java.sql.Date) p.get(Integer.valueOf(1))); c.setFormaPago((Integer) p.get(Integer.valueOf(2)));
                c.setPlazoEntrega((String) p.get(Integer.valueOf(3))); c.setValidezPresupuesto((Integer) p.get(Integer.valueOf(4)));
                c.setEnvio((String) p.get(Integer.valueOf(5))); c.setIva((BigDecimal) p.get(Integer.valueOf(6))); c.setIibb((BigDecimal) p.get(Integer.valueOf(7)));
                filas.add(fila("1", Integer.valueOf(c.getIdComparativa())));
                return filas;
            }
            if (sql.startsWith("SELECT compras.eliminar_detalle_comparativa(")) {
                eventos.add("WRITE");
                if ((fallo == 1 || fallo == 5) && borrados == 1) throw new SQLException("Delete parcial simulado");
                filas.add(fila("1", null));
                if (fallo == 2) return filas;
                Integer id = (Integer) p.get(Integer.valueOf(1));
                for (RequerimientoCompraComparativa c : guardadas) {
                    for (Iterator<RequerimientoCompraComparativaDetalle> it = c.getDetalles().iterator(); it.hasNext();) {
                        if (it.next().getIdDetalle() == id.intValue()) {
                            it.remove(); borrados++;
                            if (fallo == 3) c.getDetalles().get(0).setImporteUnitario(new BigDecimal("999.00"));
                            return filas;
                        }
                    }
                }
                return filas;
            }
            if (sql.startsWith("SELECT * FROM compras.buscar_vinculo_rp_para_edicion(")) {
                if (rp) filas.add(fila("1", Integer.valueOf(1)));
            } else if (sql.startsWith("SELECT * FROM compras.buscar_orden_para_edicion(")) {
                if (orden) filas.add(fila("1", Integer.valueOf(1)));
            } else if (sql.startsWith("SELECT * FROM compras.bloquear_prestaciones_de_comparativas(")) {
                verificar(Integer.valueOf(1405).equals(p.get(Integer.valueOf(1))), "Bloqueo de comparativas del requerimiento");
                eventos.add("LOCK_COMP");
                for (RequerimientoCompraComparativa c : guardadas) {
                    for (RequerimientoCompraComparativaDetalle d : c.getDetalles()) {
                        filas.add(fila("1", Integer.valueOf(d.getIdPrestacion())));
                    }
                }
            } else if (sql.startsWith("SELECT * FROM compras.usuario_conexion_compras(")) filas.add(fila("1", "fixture_db"));
            else if (sql.startsWith("SELECT * FROM compras.listar_comparativas(")) {
                verificar(Integer.valueOf(1405).equals(p.get(Integer.valueOf(1)))
                        && Boolean.TRUE.equals(p.get(Integer.valueOf(3))), "Lectura de recuperacion del requerimiento");
                for (RequerimientoCompraComparativa c : guardadas) {
                    Map<String, Object> f = fila("id_comparativa", Integer.valueOf(c.getIdComparativa()));
                    f.put("prestador_id", Integer.valueOf(c.getIdPrestador())); f.put("descripcion", c.getPrestador());
                    f.put("fecha_presupuesto", c.getFechaPresupuesto()); f.put("forma_pago", c.getFormaPago());
                    f.put("plazo_entrega", c.getPlazoEntrega()); f.put("validez_presupuesto", c.getValidezPresupuesto());
                    f.put("envio", c.getEnvio()); f.put("iva", c.getIva()); f.put("iibb", c.getIibb()); filas.add(f);
                }
            } else if (sql.startsWith("SELECT * FROM compras.listar_detalles_comparativa_reparables(")) {
                verificar(Integer.valueOf(1405).equals(p.get(Integer.valueOf(2))), "Recuperacion de bajas del requerimiento");
                RequerimientoCompraComparativa c = comparativaPorId(((Integer) p.get(Integer.valueOf(1))).intValue());
                for (RequerimientoCompraComparativaDetalle d : c.getDetalles()) {
                    Map<String, Object> f = fila("id_detalle", Integer.valueOf(d.getIdDetalle()));
                    f.put("id_prestacion", Integer.valueOf(d.getIdPrestacion())); f.put("cantidad", d.getCantidad());
                    f.put("importe_unitario", d.getImporteUnitario()); f.put("codigo", d.getCodigo());
                    f.put("descripcion", d.getPrestacion()); f.put("baja_real", Boolean.valueOf(d.isBajaReal())); filas.add(f);
                }
            } else throw new SQLException("Lectura fuera de alcance: " + sql);
            return filas;
        }
    }

    private static Map<String, Object> fila(String clave, Object valor) {
        Map<String, Object> fila = new HashMap<String, Object>(); fila.put(clave, valor); return fila;
    }

    private static ResultSet resultado(final List<Map<String, Object>> filas) {
        return (ResultSet) Proxy.newProxyInstance(ComprasComparativaRecuperacionTest.class.getClassLoader(),
                new Class[] {ResultSet.class}, new InvocationHandler() {
            int posicion = -1; boolean nulo;
            public Object invoke(Object proxy, Method m, Object[] args) throws Throwable {
                String n = m.getName();
                if ("next".equals(n)) return Boolean.valueOf(++posicion < filas.size());
                if ("close".equals(n)) return null;
                if ("wasNull".equals(n)) return Boolean.valueOf(nulo);
                Object valor = filas.get(posicion).get(String.valueOf(args[0])); nulo = valor == null;
                if ("getInt".equals(n)) return valor == null ? Integer.valueOf(0) : valor;
                if ("getBoolean".equals(n)) return valor == null ? Boolean.FALSE : valor;
                if ("getString".equals(n) || "getDate".equals(n) || "getBigDecimal".equals(n)) return valor;
                throw new UnsupportedOperationException(n);
            }
        });
    }

    private static void verificar(boolean condicion, String mensaje) {
        checks++;
        if (!condicion) throw new AssertionError(mensaje);
        System.out.println("OK " + mensaje);
    }
}
