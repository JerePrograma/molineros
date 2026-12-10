import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.helper.PresupuestoCompraHelper;
import ar.com.ospim.compras.requerimientos.service.BusquedaRequerimientoCompraServiceUtil;
import java.lang.reflect.Field;
import java.util.Date;

/** Ejecuta el resolver que usa la descarga. Solo sustituye la frontera de datos. */
public class ComprasPresupuestoConsultaTest {
    private static final int COMPRA = 81;
    private static final int DOCUMENTO = 27;

    private static final class Datos extends ConfiguracionComprasDatosFixture {
        final RequerimientoCompra compra = RequerimientoCompra.paraMapeo();
        final RequerimientoCompraPresupuesto fila = new RequerimientoCompraPresupuesto();
        boolean empresa;

        public RequerimientoCompra getRequerimientoCompra(int id) {
            return id == COMPRA ? compra : null;
        }

        public RequerimientoCompraPresupuesto getPresupuesto(int documento, int id) {
            if (empresa) {
                throw new AssertionError("Se consulto el listado de prestadores para una empresa.");
            }
            return fila;
        }

        public java.util.List<RequerimientoCompraPresupuesto> listarPresupuestosRetirados(
                int compra, boolean esEmpresa, long sitio, int documento) {
            if (esEmpresa != empresa || compra != COMPRA || documento != DOCUMENTO || sitio <= 0L) {
                throw new AssertionError("No se acoto el historial al expediente y documento solicitados.");
            }
            return java.util.Collections.singletonList(fila);
        }

        public RequerimientoCompraPresupuesto getCotizacionEmpresa(int documento, int id) {
            if (!empresa) {
                throw new AssertionError("Se consulto el listado de empresas para un prestador.");
            }
            return fila;
        }
    }

    private static void denegado(int compra, int documento) throws Exception {
        try {
            PresupuestoCompraHelper.obtenerPresupuestoVisible(compra, documento);
            throw new AssertionError("Se devolvio un documento fuera de la grilla.");
        } catch (IllegalArgumentException esperado) {
            // El resolver rechaza antes de abrir Document Library.
        }
    }

    public static void main(String[] args) throws Exception {
        Field campo = BusquedaRequerimientoCompraServiceUtil.class.getDeclaredField("instance");
        campo.setAccessible(true);
        Object anterior = campo.get(null);
        Datos datos = new Datos();
        campo.set(null, datos);
        try {
            datos.compra.setIdRequerimientoCompra(COMPRA);
            datos.compra.setIdEstado(2);
            datos.compra.setSectorDescripcion("FARMACIA");
            datos.fila.setIdRequerimiento(Integer.valueOf(COMPRA));
            datos.fila.setIdRequerimientoPresupuesto(Integer.valueOf(DOCUMENTO));
            datos.fila.setTipoDocumento(Integer.valueOf(RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_PRESUPUESTO));
            datos.fila.setDlGroupId(Long.valueOf(1L));
            datos.fila.setDlFolderId(Long.valueOf(2L));
            datos.fila.setDlFileEntryId(Long.valueOf(3L));
            datos.fila.setNombrePersistido("DLFE-3.pdf");
            if (PresupuestoCompraHelper.obtenerPresupuestoVisible(COMPRA, DOCUMENTO) != datos.fila) {
                throw new AssertionError("No recupero el presupuesto de prestador.");
            }
            denegado(COMPRA + 1, DOCUMENTO);
            denegado(COMPRA, DOCUMENTO + 1);
            datos.fila.setIdRequerimiento(Integer.valueOf(COMPRA + 1));
            denegado(COMPRA, DOCUMENTO);
            datos.fila.setIdRequerimiento(Integer.valueOf(COMPRA));
            datos.fila.setBajaFecha(new Date());
            denegado(COMPRA, DOCUMENTO);
            if (PresupuestoCompraHelper.obtenerPresupuestoVisible(COMPRA, DOCUMENTO, 1L) != datos.fila) {
                throw new AssertionError("El historial no recupero el documento retirado.");
            }
            try {
                PresupuestoCompraHelper.obtenerPresupuestoVisible(COMPRA, DOCUMENTO, 2L);
                throw new AssertionError("El historial permitio el presupuesto de otro sitio.");
            } catch (IllegalArgumentException esperado) {
                // Se valida tambien el sitio devuelto por la consulta.
            }
            datos.fila.setBajaFecha(null);
            try {
                PresupuestoCompraHelper.obtenerPresupuestoVisible(COMPRA, DOCUMENTO, 1L);
                throw new AssertionError("El historial permitio un presupuesto vigente.");
            } catch (IllegalArgumentException esperado) {
                // La vista de historial solo admite documentos retirados.
            }
            datos.compra.setIdEstado(1);
            denegado(COMPRA, DOCUMENTO);
            datos.compra.setSectorDescripcion("SISTEMAS");
            datos.empresa = true;
            denegado(COMPRA, DOCUMENTO);
            datos.fila.setTipoDocumento(Integer.valueOf(RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_COTIZACION_EMPRESA));
            if (PresupuestoCompraHelper.obtenerPresupuestoVisible(COMPRA, DOCUMENTO) != datos.fila) {
                throw new AssertionError("No recupero la cotizacion de empresa.");
            }
            System.out.println("PRESUPUESTO_CONSULTA_OK casos=11");
        } finally {
            campo.set(null, anterior);
        }
    }
}
