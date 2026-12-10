import ar.com.ospim.autorizaciones.beans.PrestacionesReclamo;
import ar.com.ospim.compras.requerimientos.action.RequerimientoCompraRenderActionUtil;
import ar.com.ospim.compras.requerimientos.beans.*;
import ar.com.ospim.compras.requerimientos.helper.*;
import ar.com.ospim.compras.requerimientos.service.RequerimientoCompraOrdenServiceUtil;
import java.math.BigDecimal;
import java.lang.reflect.*;
import java.sql.SQLException;
import java.util.*;

/** Ejecuta reglas productivas con fuente de comparativa simulada; sin DB ni UI. */
public class ComprasDetalleAdjudicadoVistaTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        ConfiguracionComprasDatosFixture.instalar();
        casoBase();
        seleccionarOtraOferta();
        respaldoProductoNuevo();
        decimalesYExtras();
        elegibilidad();
        datosInvalidos();
        adjudicacionHistoricaIncompleta();
        consumidoresOriginales();
        precargaAdjudicacionParcial();
        mensajeCotizacionTrasRedireccion();
        System.out.println("DETALLE_ADJUDICADO_VISTA_OK checks=" + checks + "; sin DB, UI ni persistencia real");
    }
    private static void respaldoProductoNuevo() throws Exception {
        Method validar = EditarRequerimientoCompraHelper.class.getDeclaredMethod("debeOmitirProductoNuevo",
                new Class[] {Boolean.class, Integer.class, RequerimientoCompraDetalle.class, BigDecimal.class, Map.class});
        validar.setAccessible(true);
        EditarRequerimientoCompraHelper helper = new EditarRequerimientoCompraHelper();
        Integer ganador = Integer.valueOf(20);
        RequerimientoCompraDetalle flete = requerimiento().getDetalles().get(1);
        Integer idFlete = flete.getIdPrestacion();
        Map<Integer, RequerimientoCompraComparativaDetalle> sinFlete = new HashMap<Integer, RequerimientoCompraComparativaDetalle>();
        sinFlete.put(Integer.valueOf(101), cotizado(101, 7, "120"));
        Object[] entrada = {Boolean.FALSE, ganador, flete, new BigDecimal("200"), sinFlete};
        check(Boolean.TRUE.equals(validar.invoke(helper, entrada)), "El ganador que omite flete no hereda el importe de otro");
        Map<Integer, RequerimientoCompraComparativaDetalle> conFlete = new HashMap<Integer, RequerimientoCompraComparativaDetalle>(sinFlete);
        conFlete.put(idFlete, cotizado(idFlete.intValue(), 1, "200"));
        entrada[4] = conFlete;
        try {
            validar.invoke(helper, entrada);
            throw new AssertionError("El reemplazo heredo un importe de la oferta previa.");
        } catch (InvocationTargetException error) {
            check(error.getCause().getMessage().indexOf("nuevo PDF") >= 0, "Importe con respaldo anterior rechazado");
        }
        entrada[0] = Boolean.TRUE;
        check(Boolean.FALSE.equals(validar.invoke(helper, entrada)), "Desglose y PDF posterior habilitan el importe nuevo");
        conFlete.put(idFlete, cotizado(idFlete.intValue(), 0, "0"));
        entrada[0] = Boolean.FALSE;
        check(Boolean.TRUE.equals(validar.invoke(helper, entrada)), "Flete con cantidad cero permanece excluido");
        entrada[4] = null;
        try {
            validar.invoke(helper, entrada);
            throw new AssertionError("El reemplazo sin desglose heredo un precio manual.");
        } catch (InvocationTargetException error) {
            check(error.getCause().getMessage().indexOf("desglose") >= 0, "Precio manual sin renglon respaldado rechazado");
        }
        entrada[3] = BigDecimal.ZERO;
        check(Boolean.TRUE.equals(validar.invoke(helper, entrada)), "Flete legado a cero se excluye del ganador");
        check(sinFlete.get(Integer.valueOf(101)).getCantidad().intValue() == 7,
                "La oferta ganadora mantiene su otro producto adjudicable");
    }

    private static void seleccionarOtraOferta() throws Exception {
        RequerimientoCompra r = requerimiento();
        r.setEstado(2);
        RequerimientoCompraComparativa segunda = comparativa();
        segunda.setIdPrestador(21);
        segunda.getDetalles().get(0).setCantidad(Integer.valueOf(3));
        RequerimientoCompraComparativa historica = comparativa();
        historica.setIdPrestador(22);
        historica.getDetalles().clear();
        RequerimientoCompraComparativa incompleta = comparativa();
        incompleta.setIdPrestador(23);
        incompleta.getDetalles().get(0).setCantidad(null);
        List<RequerimientoCompraComparativa> ofertas = new ArrayList<RequerimientoCompraComparativa>();
        ofertas.add(comparativa());
        ofertas.add(segunda);
        ofertas.add(historica);
        ofertas.add(incompleta);
        Map<Integer, String> errores = new HashMap<Integer, String>();
        Fuente fuente = new Fuente();
        Map<Integer, Map<Integer, RequerimientoCompraDetalle>> vistas = fuente.obtenerOfertasParaAdjudicar(r, ofertas, errores);
        valores(vistas.get(Integer.valueOf(20)).get(Integer.valueOf(11)), 7, "120.00", "840.00");
        valores(vistas.get(Integer.valueOf(21)).get(Integer.valueOf(11)), 3, "120.00", "360.00");
        valores(vistas.get(Integer.valueOf(21)).get(Integer.valueOf(12)), 0, "0.00", "0.00");
        check(vistas.get(Integer.valueOf(22)) == null && !errores.containsKey(Integer.valueOf(22)), "Legado sin desglose");
        check(errores.containsKey(Integer.valueOf(23)), "La oferta incompleta tiene su propio aviso");
        valores(r.getDetalles().get(0), 10, "100.00", "1000.00");
        ofertas.add(segunda);
        errores.clear();
        vistas = fuente.obtenerOfertasParaAdjudicar(r, ofertas, errores);
        check(!vistas.containsKey(Integer.valueOf(21)) && errores.containsKey(Integer.valueOf(21))
                && vistas.containsKey(Integer.valueOf(20)), "Aislar la oferta duplicada de las restantes");
    }
    private static void casoBase() throws Exception {
        Fuente f = new Fuente(); RequerimientoCompra r = requerimiento();
        f.lista.add(comparativa());
        Map<Integer, RequerimientoCompraDetalle> vista = f.obtenerDetalleAdjudicadoParaVista(r);
        check(vista.size() == 2, "Conserva dos filas sin agregar ni borrar identidades");
        valores(vista.get(Integer.valueOf(11)), 7, "120.00", "840.00");
        valores(vista.get(Integer.valueOf(12)), 0, "0.00", "0.00");
        valores(r.getDetalles().get(0), 10, "100.00", "1000.00");
        valores(r.getDetalles().get(1), 5, "200.00", "1000.00");
        check(vista.get(Integer.valueOf(11)) != r.getDetalles().get(0), "Bean visual independiente del original");
        check(vista.get(Integer.valueOf(12)).getIdInt() == 12, "Fila omitida mantiene ID de vista");
        check(f.req == 40 && f.prestador == 20, "Fuente consultada por requerimiento y ganador persistido");
        vista.get(Integer.valueOf(11)).setCantidad(Integer.valueOf(999));
        Map<Integer, RequerimientoCompraDetalle> reabierta = f.obtenerDetalleAdjudicadoParaVista(r);
        valores(reabierta.get(Integer.valueOf(11)), 7, "120.00", "840.00");
        check(f.lista.get(0).getDetalles().get(0).getCantidad().intValue() == 7,
                "Reapertura y cambios en vista no mutan presupuesto");
    }
    private static void decimalesYExtras() throws Exception {
        Fuente f = new Fuente(); RequerimientoCompraComparativa c = comparativa(); f.lista.add(c);
        c.getDetalles().get(0).setImporteUnitario(new BigDecimal("120.25"));
        c.getDetalles().add(cotizado(102, 2, "15.50"));
        c.getDetalles().add(cotizado(999, 3, "99.99"));
        Map<Integer, RequerimientoCompraDetalle> vista = f.obtenerDetalleAdjudicadoParaVista(requerimiento());
        valores(vista.get(Integer.valueOf(11)), 7, "120.25", "841.75");
        valores(vista.get(Integer.valueOf(12)), 2, "15.50", "31.00");
        check(vista.size() == 2 && c.getDetalles().size() == 3, "Extra no incorporada ni eliminada de fuente");
        c.getDetalles().get(0).setImporteUnitario(new BigDecimal("1.005"));
        vista = f.obtenerDetalleAdjudicadoParaVista(requerimiento());
        valores(vista.get(Integer.valueOf(11)), 7, "1.01", "7.07");
    }
    private static void elegibilidad() throws Exception {
        int[] cerrados = new int[] {3, 4, 6, 7, 5};
        for (int i = 0; i < cerrados.length; i++) {
            Fuente f = new Fuente(); f.lista.add(comparativa()); RequerimientoCompra r = requerimiento();
            r.setEstado(cerrados[i]);
            check(f.obtenerDetalleAdjudicadoParaVista(r) != null, "Proyeccion cerrada estado " + cerrados[i]);
        }
        int[] sinCierre = new int[] {1, 2, 99};
        for (int i = 0; i < sinCierre.length; i++) {
            Fuente f = new Fuente(); RequerimientoCompra r = requerimiento(); r.setEstado(sinCierre[i]);
            check(f.obtenerDetalleAdjudicadoParaVista(r) == null && f.lecturas == 0,
                    "Antes de cierre o anulado conserva vista sin consultar fuente: " + sinCierre[i]);
        }
        Fuente f = new Fuente(); RequerimientoCompra r = requerimiento();
        for (RequerimientoCompraDetalle d : r.getDetalles()) d.setIdPrestador(null);
        check(f.obtenerDetalleAdjudicadoParaVista(r) == null && f.lecturas == 0, "Sin ganador conserva vista original");
        r = requerimiento(); r.getDetalles().get(1).setIdPrestador(Integer.valueOf(21));
        check(f.obtenerDetalleAdjudicadoParaVista(r) == null, "Ganadores mixtos no proyectan");
        r = requerimiento(); r.setSectorDescripcion("SISTEMAS");
        check(f.obtenerDetalleAdjudicadoParaVista(r) == null && f.lecturas == 0, "Circuito documental excluido");
        r = requerimiento(); r.setBajaFecha(new Date());
        check(f.obtenerDetalleAdjudicadoParaVista(r) == null, "Requerimiento inactivo conserva vista");
        f = new Fuente();
        check(f.obtenerDetalleAdjudicadoParaVista(requerimiento()) == null, "Sin comparativa no inventa ceros");
        RequerimientoCompraComparativa c = comparativa(); c.setIdComparativa(0); f.lista.add(c);
        check(f.obtenerDetalleAdjudicadoParaVista(requerimiento()) == null, "Placeholder sin guardar no adjudica");
        c.setIdComparativa(30); c.getDetalles().clear();
        check(f.obtenerDetalleAdjudicadoParaVista(requerimiento()) == null, "Cabecera sin desglose conserva original");
    }
    private static void datosInvalidos() throws Exception {
        Fuente f = new Fuente(); f.error = new SQLException("lectura simulada");
        falla(f, requerimiento(), "Error de lectura propagado, nunca todo cero");
        f = fuente(); f.lista.add(comparativa()); falla(f, requerimiento(), "Comparativa ambigua rechazada");
        f = fuente(); f.lista.get(0).setIdPrestador(21); falla(f, requerimiento(), "Ganador ajeno rechazado");
        f = fuente(); f.lista.get(0).setIdRequerimiento(41); falla(f, requerimiento(), "Requerimiento ajeno rechazado");
        f = fuente(); f.lista.get(0).getDetalles().add(cotizado(101, 3, "20"));
        falla(f, requerimiento(), "Dos coincidencias de prestacion rechazadas");
        f = fuente(); RequerimientoCompra r = requerimiento(); r.getDetalles().get(1).setIdPrestacion(Integer.valueOf(101));
        falla(f, r, "Duplicado de prestacion original conserva validacion");
        f = fuente(); f.lista.get(0).getDetalles().get(0).setImporteUnitario(null);
        falla(f, requerimiento(), "Renglon incompleto no se interpreta como omitido");
        f = fuente(); f.lista.get(0).getDetalles().get(0).setCantidad(Integer.valueOf(-1));
        falla(f, requerimiento(), "Cantidad invalida no produce proyeccion");
    }
    private static void adjudicacionHistoricaIncompleta() throws Exception {
        RequerimientoCompra requerimiento = requerimiento();
        requerimiento.setIdRequerimientoCompra(55);
        for (RequerimientoCompraDetalle detalle : requerimiento.getDetalles()) {
            detalle.setIdRequerimientoCompra(55);
            detalle.setIdPrestador(Integer.valueOf(92967));
        }
        RequerimientoCompraDetalle original = requerimiento.getDetalles().get(0);
        original.setIdPrestacion(Integer.valueOf(11503));
        original.setCodigoNomenclador("9100058");
        Fuente fuente = fuente();
        RequerimientoCompraComparativa comparativa = fuente.lista.get(0);
        comparativa.setIdComparativa(35);
        comparativa.setIdRequerimiento(55);
        comparativa.setIdPrestador(92967);
        RequerimientoCompraComparativaDetalle parcial = comparativa.getDetalles().get(0);
        parcial.setIdDetalle(49);
        parcial.setIdPrestacion(11503);
        parcial.setCantidad(null);
        parcial.setImporteUnitario(new BigDecimal("20.00"));
        parcial.setSubtotal(null);

        try {
            fuente.obtenerDetalleAdjudicadoParaVista(requerimiento);
            throw new AssertionError("Se acepto una adjudicacion historica sin cantidad cotizada");
        } catch (EditarRequerimientoCompraHelper.MensajeUsuarioException esperado) {
            String mensaje = esperado.getMessage();
            check(mensaje.indexOf("Falta la cantidad cotizada") >= 0
                    && mensaje.indexOf("35") >= 0 && mensaje.indexOf("11503") >= 0
                    && mensaje.indexOf("9100058") >= 0,
                    "El aviso identifica cantidad, comparativa, ID y codigo de prestacion");
        }
        valores(original, 10, "100.00", "1000.00");
        valores(requerimiento.getDetalles().get(1), 5, "200.00", "1000.00");
        check(parcial.getCantidad() == null && parcial.getSubtotal() == null
                && new BigDecimal("20.00").equals(parcial.getImporteUnitario()),
                "La consulta conserva la cantidad faltante y el unitario de la oferta");
    }
    private static void mensajeCotizacionTrasRedireccion() {
        RequerimientoCompra req = requerimiento();
        req.setEstado(2);
        RequerimientoCompraDetalle primero = req.getDetalles().get(0);
        RequerimientoCompraDetalle segundo = req.getDetalles().get(1);
        primero.setIdPrestador(null);
        segundo.setIdPrestador(null);
        primero.setPrecioUnitarioEstimado(null);
        segundo.setPrecioUnitarioEstimado(null);
        verificarMensajeCotizacion(req, "Avance guardado. Falta seleccionar el prestador y completar los precios.");
        primero.setPrecioUnitarioEstimado(BigDecimal.ZERO);
        segundo.setPrecioUnitarioEstimado(BigDecimal.ZERO);
        verificarMensajeCotizacion(req, "Avance guardado. Falta seleccionar el prestador.");
        primero.setIdPrestador(Integer.valueOf(20));
        segundo.setIdPrestador(Integer.valueOf(20));
        verificarMensajeCotizacion(req, "Avance guardado.");
        segundo.setPrecioUnitarioEstimado(null);
        verificarMensajeCotizacion(req, "Avance guardado. Falta completar los precios.");
        segundo.setCantidad(null);
        verificarMensajeCotizacion(req, "Avance guardado. Falta completar precios y cantidades.");
        segundo.setPrecioUnitarioEstimado(BigDecimal.ZERO);
        verificarMensajeCotizacion(req, "Avance guardado. Falta completar las cantidades.");
        segundo.setCantidad(Integer.valueOf(1));
        req.setEstado(3);
        verificarMensajeCotizacion(req, "Cotización cerrada.");
        verificarMensajeCotizacion(null, "Cotización guardada.");
    }

    private static void verificarMensajeCotizacion(RequerimientoCompra requerimiento, String esperado) {
        String mensaje = RequerimientoCompraRenderActionUtil.mensajeCotizacionGuardada(requerimiento, false, false);
        check(esperado.equals(mensaje), "Retorno sin mensajes de sesion: " + mensaje);
    }
    private static void consumidoresOriginales() throws Exception {
        Fuente f = fuente(); RequerimientoCompra r = requerimiento();
        RequerimientoCompraComparativaHelper pdf = new RequerimientoCompraComparativaHelper();
        List<Map<String, ?>> antes = pdf.filasPdf(r, f.lista);
        f.obtenerDetalleAdjudicadoParaVista(r);
        List<Map<String, ?>> despues = pdf.filasPdf(r, f.lista);
        check(antes.equals(despues) && despues.size() == 2
                && "7".equals(despues.get(0).get("unidad")) && "7".equals(despues.get(0).get("cantidad"))
                && "120".equals(despues.get(0).get("importe")) && "840.00".equals(despues.get(0).get("subtotal"))
                && "0".equals(despues.get(1).get("unidad")) && "".equals(despues.get(1).get("importe")),
                "PDF refleja la oferta adjudicada y conserva la prestacion sin cotizar antes y despues de abrir el requerimiento");
        Method rp = ReclamoPrestacionalCompraPrecargaHelper.class.getDeclaredMethod("validarDetalleCotizado", RequerimientoCompraDetalle.class);
        rp.setAccessible(true);
        Method oc = RequerimientoCompraOrdenHelper.class.getDeclaredMethod("validarDetalles", RequerimientoCompra.class,
                Boolean.TYPE, RequerimientoCompraOrdenServiceUtil.Transaccion.class);
        oc.setAccessible(true);
        for (int i = 0; i < 2; i++) {
            for (RequerimientoCompraDetalle d : r.getDetalles()) rp.invoke(null, new Object[] {d});
            oc.invoke(new RequerimientoCompraOrdenHelper(), new Object[] {r, Boolean.FALSE, null});
            f.obtenerDetalleAdjudicadoParaVista(r);
        }
        check(true, "RP/OC mantienen validacion exitosa sobre entradas originales tras proyectar");
        r.getDetalles().get(1).setCantidad(Integer.valueOf(0));
        String rpAntes = rechazo(rp, null, new Object[] {r.getDetalles().get(1)});
        String ocAntes = rechazo(oc, new RequerimientoCompraOrdenHelper(), new Object[] {r, Boolean.FALSE, null});
        f.obtenerDetalleAdjudicadoParaVista(r);
        check(rpAntes.equals(rechazo(rp, null, new Object[] {r.getDetalles().get(1)})), "RP conserva rechazo y mensaje");
        check(ocAntes.equals(rechazo(oc, new RequerimientoCompraOrdenHelper(), new Object[] {r, Boolean.FALSE, null})),
                "OC conserva rechazo y mensaje");
    }
    private static void precargaAdjudicacionParcial() throws Exception {
        RequerimientoCompra req = requerimiento();
        req.setIdRequerimientoCompra(0); // Este caso no consulta la fecha de un adjunto.
        req.setSectorDescripcion("FARMACIA");
        req.setCargoOspim(Integer.valueOf(100));
        RequerimientoCompraDetalle omitido = req.getDetalles().get(0);
        RequerimientoCompraDetalle adjudicado = req.getDetalles().get(1);
        omitido.setCantidad(Integer.valueOf(0));
        omitido.setPrecioUnitarioEstimado(BigDecimal.ZERO);
        omitido.setPrecioTotalEstimado(BigDecimal.ZERO);
        omitido.setPrestadorCuit("30000000004");
        adjudicado.setTipoItem("MEDICAMENTO");
        adjudicado.setIdMedicamento(Integer.valueOf(101));
        adjudicado.setNombreMedicamento("Medicamento de prueba");
        adjudicado.setPrestadorCuit(omitido.getPrestadorCuit());
        adjudicado.setCantidad(Integer.valueOf(7));
        adjudicado.setPrecioUnitarioEstimado(new BigDecimal("120.00"));
        List<PrestacionesReclamo> prestaciones = ReclamoPrestacionalCompraPrecargaHelper.crearPrestaciones(req);
        check(prestaciones.size() == 1 && prestaciones.get(0).getCantidad() == 7
                && prestaciones.get(0).getImporte() == 120 && prestaciones.get(0).getCargo_ospim() == 840,
                "RP omite la fila sin cotizar y precarga la oferta de 7 x 120");

        ReclamoPrestacionalCompraContexto contexto = new ReclamoPrestacionalCompraContexto(
                40, null, null, "prueba", System.currentTimeMillis(), "prueba");
        Method registrar = ReclamoPrestacionalCompraPrecargaHelper.class.getDeclaredMethod("registrarDetallesOrigen",
                ReclamoPrestacionalCompraContexto.class, RequerimientoCompra.class, List.class);
        registrar.setAccessible(true);
        registrar.invoke(null, new Object[] {contexto, req, prestaciones});
        check(contexto.getCantidadDetallesOrigen() == 1 && adjudicado.getId().equals(
                contexto.getIdDetalleOrigen(prestaciones.get(0).getIdRegistro())), "RP conserva el ID del detalle adjudicado");
        contexto.validarDetallesOrigen(req.getDetalles());
        omitido.setCantidad(Integer.valueOf(1));
        try {
            contexto.validarDetallesOrigen(req.getDetalles());
            throw new AssertionError("Se acepto un cambio en la fila omitida");
        } catch (Exception esperado) {
            check(esperado.getMessage().indexOf("cambiaron") >= 0, "RP detecta cambios concurrentes en una fila omitida");
        }
        omitido.setCantidad(Integer.valueOf(0));
        omitido.setPrecioTotalEstimado(BigDecimal.ONE);
        try {
            ReclamoPrestacionalCompraPrecargaHelper.crearPrestaciones(req);
            throw new AssertionError("Se omitio una fila de cantidad cero con importe total positivo");
        } catch (Exception esperado) {
            check(esperado.getMessage().indexOf("cantidad") >= 0, "Un cero con total positivo conserva el rechazo de RP");
        }
    }
    private static String rechazo(Method m, Object target, Object[] args) throws Exception {
        try { m.invoke(target, args); throw new AssertionError("Validacion omitida"); }
        catch (InvocationTargetException e) { return e.getCause().getMessage(); }
    }
    private static void falla(Fuente f, RequerimientoCompra r, String mensaje) throws Exception {
        boolean rechazada = false;
        try { f.obtenerDetalleAdjudicadoParaVista(r); } catch (Exception esperado) { rechazada = true; }
        check(rechazada, mensaje);
    }
    private static void valores(RequerimientoCompraDetalle d, int cantidad, String unitario, String subtotal) {
        check(d != null && d.getCantidadInt() == cantidad && unitario.equals(d.getPrecioUnitarioEstimadoString())
                && subtotal.equals(d.getPrecioTotalEstimadoString()), "Valores " + cantidad + " x " + unitario + " = " + subtotal);
    }
    private static void check(boolean ok, String mensaje) {
        if (!ok) throw new AssertionError(mensaje); checks++; System.out.println("OK " + mensaje);
    }
    private static RequerimientoCompra requerimiento() {
        RequerimientoCompra r = new RequerimientoCompra(); r.setIdRequerimientoCompra(40); r.setEstado(3);
        r.setSectorDescripcion("PRESTACIONES MEDICAS"); r.setIdSector(Integer.valueOf(1));
        List<RequerimientoCompraDetalle> detalles = new ArrayList<RequerimientoCompraDetalle>();
        detalles.add(original(11, 101, 10, "100")); detalles.add(original(12, 102, 5, "200")); r.setDetalles(detalles); return r;
    }
    private static RequerimientoCompraDetalle original(int id, int prestacion, int cantidad, String unitario) {
        RequerimientoCompraDetalle d = new RequerimientoCompraDetalle(Integer.valueOf(id)); d.setIdRequerimientoCompra(40);
        d.setIdPrestacion(Integer.valueOf(prestacion)); d.setIdPrestador(Integer.valueOf(20));
        d.setTipoItem("NOMENCLADOR"); d.setIdTipoNomenclador(Integer.valueOf(1));
        d.setCodigoNomenclador(String.valueOf(prestacion)); d.setDescripcionNomenclador("Prestacion " + prestacion);
        d.setCantidad(Integer.valueOf(cantidad)); d.setPrecioUnitarioEstimado(new BigDecimal(unitario)); return d;
    }
    private static RequerimientoCompraComparativa comparativa() {
        RequerimientoCompraComparativa c = RequerimientoCompraComparativa.paraMapeo();
        c.setIdComparativa(30); c.setIdRequerimiento(40); c.setIdPrestador(20);
        List<RequerimientoCompraComparativaDetalle> detalles = new ArrayList<RequerimientoCompraComparativaDetalle>();
        detalles.add(cotizado(101, 7, "120")); c.setDetalles(detalles); return c;
    }
    private static RequerimientoCompraComparativaDetalle cotizado(int prestacion, int cantidad, String unitario) {
        RequerimientoCompraComparativaDetalle d = new RequerimientoCompraComparativaDetalle();
        d.setIdDetalle(prestacion + 1000); d.setIdPrestacion(prestacion); d.setCantidad(Integer.valueOf(cantidad));
        d.setImporteUnitario(new BigDecimal(unitario));
        d.setSubtotal(ImportesCompraHelper.calcularPrecioTotal(d.getCantidad(), d.getImporteUnitario())); return d;
    }
    private static Fuente fuente() { Fuente f = new Fuente(); f.lista.add(comparativa()); return f; }
    private static class Fuente extends EditarRequerimientoCompraHelper {
        List<RequerimientoCompraComparativa> lista = new ArrayList<RequerimientoCompraComparativa>();
        Exception error; int lecturas, req, prestador;
        protected List<RequerimientoCompraComparativa> obtenerComparativaParaDetalleAdjudicado(int id, int ganador) throws Exception {
            lecturas++; req = id; prestador = ganador; if (error != null) throw error; return lista;
        }
    }
}
