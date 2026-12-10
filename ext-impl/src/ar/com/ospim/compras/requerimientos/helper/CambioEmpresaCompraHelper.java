package ar.com.ospim.compras.requerimientos.helper;

import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.documentos.DocumentoLibraryComprasHelper;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion;
import com.liferay.portal.security.permission.ActionKeys;
import com.liferay.portal.theme.ThemeDisplay;
import com.liferay.portlet.documentlibrary.model.DLFileEntry;
import com.liferay.portlet.documentlibrary.service.DLFileEntryLocalServiceUtil;
import com.liferay.portlet.documentlibrary.service.permission.DLFileEntryPermission;
import com.lowagie.text.pdf.PdfReader;
import java.io.Serializable;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Rectificación de una adjudicación respaldada por un presupuesto de empresa. */
public class CambioEmpresaCompraHelper {

    public static class Formulario {
        public RequerimientoCompraPresupuesto anterior;
        public List<Map<String, String>> historial;
        public List<RequerimientoCompraPresupuesto> alternativas = new ArrayList<RequerimientoCompraPresupuesto>();
        public List<Map<String, String>> detalles;
        public Map<String, String> transcripcion = new LinkedHashMap<String, String>();
    }

    public static class Propuesta implements Serializable {
        private static final long serialVersionUID = 1L;
        public int requerimiento, documento, anterior, orden;
        public long usuario, archivo, carpeta;
        public String token, revision, motivo, area, consecuencia, version, sha, nombreArchivo;
        public String empresaAnterior, empresaNueva;
        public Map<Integer, BigDecimal> unitarios = new LinkedHashMap<Integer, BigDecimal>();
        public Map<Integer, Integer> cantidades = new LinkedHashMap<Integer, Integer>();
        public List<Map<String, String>> detalleRevisado;
        public BigDecimal total = BigDecimal.ZERO;
    }

    public Formulario consultar(int id, int solicitud, ThemeDisplay tema) throws Exception {
        validarAcceso(id, tema);
        Transaccion tx = abrir();
        try {
            Formulario datos = cargar(tx, id);
            datos.historial = tx.historialCambioEmpresa(id);
            if (solicitud > 0) {
                datos.transcripcion = tx.leerPendienteCambioEmpresa(id, solicitud);
                if (datos.transcripcion.isEmpty()) {
                    throw new IllegalArgumentException("La solicitud elegida ya no está pendiente en este requerimiento.");
                }
            }
            tx.commit();
            return datos;
        } catch (Exception e) {
            tx.rollback();
            throw e;
        } finally {
            tx.cerrar();
        }
    }

    public Propuesta revisar(int id, int documento, String motivo, Map<Integer, String> precios,
            ThemeDisplay tema) throws Exception {
        validarAcceso(id, tema);
        Transaccion tx = abrir();
        try {
            Propuesta propuesta = preparar(tx, id, documento, motivo, precios, tema);
            tx.commit();
            return propuesta;
        } catch (Exception e) {
            tx.rollback();
            throw e;
        } finally {
            tx.cerrar();
        }
    }

    public Map<String, String> confirmar(Propuesta vista, ThemeDisplay tema) throws Exception {
        if (vista == null) {
            throw new IllegalArgumentException("Revise el presupuesto y los importes antes de confirmar.");
        }
        validarAcceso(vista.requerimiento, tema);
        if (vista.usuario != tema.getUserId()) {
            throw new IllegalArgumentException("La revisión pertenece a otro usuario.");
        }
        Map<Integer, String> precios = new LinkedHashMap<Integer, String>();
        for (Map.Entry<Integer, BigDecimal> fila : vista.unitarios.entrySet()) {
            precios.put(fila.getKey(), fila.getValue().toPlainString());
        }
        Transaccion tx = abrir();
        try {
            tx.bloquearImpactoCambioAdjudicado(vista.requerimiento);
            Propuesta actual = preparar(tx, vista.requerimiento, vista.documento, vista.motivo, precios, tema);
            if (!vista.revision.equals(actual.revision) || vista.archivo != actual.archivo
                    || !vista.version.equals(actual.version) || !vista.sha.equals(actual.sha)
                    || !vista.cantidades.equals(actual.cantidades)) {
                throw new IllegalArgumentException("Cambió el presupuesto, el pedido o el impacto. Vuelva a revisar.");
            }
            String usuario = tema.getUser().getScreenName();
            Map<String, String> resultado = tx.iniciarCambioEmpresa(actual.requerimiento, actual.documento,
                    actual.revision, actual.version, actual.sha, usuario, actual.motivo,
                    actual.unitarios.keySet().toArray(new Integer[actual.unitarios.size()]),
                    actual.unitarios.values().toArray(new BigDecimal[actual.unitarios.size()]));
            String situacion = resultado.get("situacion");
            if ("EN_CURSO".equals(situacion)) {
                int solicitud = Integer.parseInt(resultado.get("id_solicitud"));
                int anterior = Integer.parseInt(resultado.get("id_orden"));
                int nueva = 0;
                if (anterior > 0) {
                    tx.prepararSustitucionOrdenCambioAdjudicado(actual.requerimiento, anterior, usuario);
                }
                tx.aplicarCambioEmpresa(actual.requerimiento, solicitud, usuario);
                if (anterior > 0) {
                    nueva = tx.sustituirOrdenCambioAdjudicado(actual.requerimiento, anterior, actual.documento, usuario);
                }
                tx.finalizarCambioEmpresa(actual.requerimiento, solicitud, nueva, usuario);
                resultado.put("situacion", "APLICADA");
                resultado.put("id_orden_nueva", String.valueOf(nueva));
            } else if (!"PENDIENTE".equals(situacion) && !"APLICADA".equals(situacion)) {
                throw new IllegalStateException("Situación de adjudicación desconocida.");
            }
            tx.commit();
            return resultado;
        } catch (Exception e) {
            tx.rollback();
            throw e;
        } finally {
            tx.cerrar();
        }
    }

    protected Transaccion abrir() throws Exception {
        return EditarRequerimientoCompraServiceUtil.abrirTransaccion();
    }

    protected void validarAcceso(int id, ThemeDisplay tema) throws Exception {
        if (id <= 0 || tema == null || !tema.isSignedIn() || tema.getPermissionChecker() == null
                || tema.getPermissionChecker().getUserId() != tema.getUserId()
                || !EditarRequerimientoCompraHelper.puedeRepararExpediente(tema.getUser())) {
            throw new IllegalArgumentException("Se requiere el rol ABM de Compras para rectificar la empresa.");
        }
    }

    private Formulario cargar(Transaccion tx, int id) throws Exception {
        RequerimientoCompra req = tx.bloquearYObtenerRequerimiento(id);
        if (req == null || !ConfiguracionComprasHelper.resolverSectorSinCotizacionPrestador(
                req.getSectorDescripcion(), tx.getConfiguracionCompra("COMPRAS_SECTORES_SIN_COTIZACION_PRESTADOR"))) {
            throw new IllegalArgumentException("El requerimiento no corresponde al circuito de empresas.");
        }
        Formulario datos = new Formulario();
        datos.detalles = tx.renglonesPrecioCambioEmpresa(id);
        for (RequerimientoCompraPresupuesto presupuesto : tx.listarDocumentos(id,
                RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_COTIZACION_EMPRESA)) {
            if (presupuesto.isActivo() && presupuesto.isCotizacionEmpresa()) {
                if (presupuesto.isEmpresaAdjudicada()) {
                    if (datos.anterior != null) {
                        throw new IllegalArgumentException("Hay más de una empresa adjudicada. Revise las asociaciones.");
                    }
                    datos.anterior = presupuesto;
                } else {
                    datos.alternativas.add(presupuesto);
                }
            }
        }
        if (datos.anterior == null) {
            throw new IllegalArgumentException("El requerimiento no tiene un presupuesto de empresa adjudicado.");
        }
        boolean nuevaVersion = false;
        for (RequerimientoCompraPresupuesto propuesta : datos.alternativas) {
            nuevaVersion = nuevaVersion || (String.valueOf(propuesta.getEmpresaCuit()).equals(String.valueOf(datos.anterior.getEmpresaCuit()))
                    && String.valueOf(propuesta.getEmpresaSucursal()).equals(String.valueOf(datos.anterior.getEmpresaSucursal())));
        }
        if (!nuevaVersion) datos.alternativas.add(datos.anterior);
        return datos;
    }

    private Propuesta preparar(Transaccion tx, int id, int documento, String motivo, Map<Integer, String> precios,
            ThemeDisplay tema) throws Exception {
        if (motivo == null || motivo.trim().length() == 0 || motivo.trim().length() > 500) {
            throw new IllegalArgumentException("Indique el motivo de la rectificación (hasta 500 caracteres).");
        }
        Formulario datos = cargar(tx, id);
        RequerimientoCompraPresupuesto nuevo = null;
        for (RequerimientoCompraPresupuesto p : datos.alternativas) {
            if (p.getIdRequerimientoPresupuesto().intValue() == documento) {
                nuevo = p;
            }
        }
        if (nuevo == null || vacio(nuevo.getEmpresaCuit()) || vacio(nuevo.getEmpresaSucursal())) {
            throw new IllegalArgumentException("Seleccione un presupuesto asociado a una empresa con CUIT y sucursal.");
        }
        validarEmpresa(tx, nuevo);
        Map<String, String> impacto = tx.previsualizarCambioEmpresa(id, documento);
        Propuesta p = new Propuesta();
        p.requerimiento = id;
        p.documento = documento;
        p.anterior = Integer.parseInt(impacto.get("id_anterior"));
        if (p.anterior != datos.anterior.getIdRequerimientoPresupuesto().intValue()) {
            throw new IllegalArgumentException("Cambió el presupuesto adjudicado. Vuelva a abrir la compra.");
        }
        p.orden = Integer.parseInt(impacto.get("id_orden"));
        p.revision = impacto.get("revision");
        p.area = impacto.get("area");
        p.consecuencia = impacto.get("consecuencia");
        p.usuario = tema.getUserId();
        p.motivo = motivo.trim();
        p.empresaAnterior = empresa(datos.anterior);
        p.empresaNueva = empresa(nuevo);
        p.detalleRevisado = datos.detalles;
        transcribir(p, datos.detalles, precios, maximoImporte(tx));
        leerRespaldo(nuevo, tema, p);
        return p;
    }

    protected BigDecimal maximoImporte(Transaccion tx) throws Exception {
        return ConfiguracionComprasHelper.resolverMaxImporteOrdenCompra(
                tx.getConfiguracionCompra(ConfiguracionComprasHelper.CONFIG_OC_MAX_IMPORTE));
    }

    protected void validarEmpresa(Transaccion tx, RequerimientoCompraPresupuesto doc) throws Exception {
        new PresupuestoCompraHelper().validarDatosEmpresaCotizacion(tx, doc.getEmpresaCuit(),
                doc.getEmpresaSucursal(), doc.getDescripcionEmpresa(), 1);
    }

    public static void transcribir(Propuesta p, List<Map<String, String>> detalles,
            Map<Integer, String> precios, BigDecimal maximo) {
        if (detalles == null || detalles.isEmpty() || precios == null || precios.size() != detalles.size()) {
            throw new IllegalArgumentException("Transcriba un precio unitario por cada renglón del pedido vigente.");
        }
        for (Map<String, String> detalle : detalles) {
            Integer id = Integer.valueOf(detalle.get("id_detalle"));
            Integer cantidad = Integer.valueOf(detalle.get("cantidad"));
            String dato = precios.get(id);
            if (cantidad.intValue() <= 0 || dato == null || !dato.trim().matches("[0-9]{1,30}([.,][0-9]{1,2})?")) {
                throw new IllegalArgumentException("Revise la cantidad y el precio unitario del renglón " + id + ".");
            }
            BigDecimal precio = new BigDecimal(dato.trim().replace(',', '.'));
            if (p.unitarios.containsKey(id)) {
                throw new IllegalArgumentException("El renglón " + id + " se encuentra duplicado.");
            }
            p.unitarios.put(id, precio);
            p.cantidades.put(id, cantidad);
            p.total = p.total.add(precio.multiply(BigDecimal.valueOf(cantidad.intValue())));
            if (p.total.compareTo(maximo) > 0) {
                throw new IllegalArgumentException("El importe supera el máximo configurado para una OC.");
            }
        }
    }

    protected void leerRespaldo(RequerimientoCompraPresupuesto doc, ThemeDisplay tema, Propuesta p) throws Exception {
        if (doc.getDlFileEntryId() == null) {
            throw new IllegalArgumentException("El presupuesto requiere un archivo PDF asociado.");
        }
        DLFileEntry entrada = DLFileEntryLocalServiceUtil.getDLFileEntry(doc.getDlFileEntryId().longValue());
        if (entrada.getGroupId() != tema.getScopeGroupId() || entrada.getCompanyId() != tema.getCompanyId()
                || !DocumentoLibraryComprasHelper.coincideIdentidadAsociacionDocumento(doc, entrada)) {
            throw new IllegalArgumentException("El archivo corresponde a otro documento o sitio.");
        }
        DLFileEntryPermission.check(tema.getPermissionChecker(), entrada.getFolderId(), entrada.getName(), ActionKeys.VIEW);
        byte[] bytes = DocumentoLibraryComprasHelper.leerContenidoDocumentLibrary(entrada);
        PdfReader lector = null;
        try {
            lector = new PdfReader(bytes);
            if (lector.getNumberOfPages() < 1) {
                throw new java.io.IOException("Sin páginas");
            }
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException("El presupuesto no se puede abrir como PDF.", e);
        } finally {
            if (lector != null) {
                lector.close();
            }
        }
        p.archivo = entrada.getFileEntryId();
        p.carpeta = entrada.getFolderId();
        p.nombreArchivo = entrada.getName();
        p.version = String.valueOf(entrada.getVersion());
        byte[] firma = MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder hex = new StringBuilder(firma.length * 2);
        for (int i = 0; i < firma.length; i++) {
            hex.append(Character.forDigit((firma[i] & 255) >> 4, 16));
            hex.append(Character.forDigit(firma[i] & 15, 16));
        }
        p.sha = hex.toString();
    }

    public static String empresa(RequerimientoCompraPresupuesto doc) {
        return doc.getDescripcionEmpresa() + " (CUIT " + doc.getEmpresaCuit() + ", sucursal " + doc.getEmpresaSucursal() + ")";
    }

    private boolean vacio(String valor) {
        return valor == null || valor.trim().length() == 0;
    }
}
