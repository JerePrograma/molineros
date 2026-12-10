package ar.com.ospim.compras.requerimientos.helper;

import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativaDetalle;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.documentos.DocumentoComprasCreado;
import ar.com.ospim.compras.requerimientos.documentos.DocumentoLibraryComprasHelper;
import ar.com.ospim.compras.requerimientos.service.BusquedaRequerimientoCompraServiceUtil;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil;
import ar.com.ospim.compras.requerimientos.service.RequerimientoCompraReclamoPrestacionalServiceUtil;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion;
import ar.com.ospim.servlets.PdfServlet;
import ar.com.ospim.util.PermissionUtil;
import com.liferay.portal.security.permission.ActionKeys;
import com.liferay.portal.security.permission.PermissionChecker;
import com.liferay.portal.security.permission.PermissionThreadLocal;
import com.liferay.portlet.documentlibrary.model.DLFolder;
import com.liferay.portlet.documentlibrary.service.DLFolderLocalServiceUtil;
import com.liferay.portal.service.ServiceContext;
import com.liferay.portal.theme.ThemeDisplay;
import com.liferay.portlet.documentlibrary.model.DLFileEntry;
import com.liferay.portlet.documentlibrary.service.DLFileEntryLocalServiceUtil;
import com.liferay.portlet.documentlibrary.service.permission.DLFileEntryPermission;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.pdfbox.pdmodel.PDDocument;
import org.pdfbox.util.PDFTextStripper;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Recupera el unico PDF de la compra y su RP sin editar la adjudicacion ni las prestaciones. */
public class RecuperacionDocumentoComparativaHelper {
    public static final class DiscordanciaRpException extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;

        DiscordanciaRpException() {
            super("El proveedor o los renglones e importes de Compras y del RP difieren. Concilie el expediente antes de recuperar la comparativa.");
        }
    }

    // El encabezado Jasper de Compras; una mención en el cuerpo de un presupuesto no identifica un expediente.
    private static final Pattern ENCABEZADO_COMPARATIVA = Pattern.compile(
            "^\\s*Comparativa\\s+de\\s+presupuestos\\s+(?:-\\s+)?Requerimiento\\s*#?\\s*([1-9][0-9]*)\\b");
    private static final String MARCA_FUENTES_RP = " | Fuentes RP ";

    private static final class FuentesActualizadasException extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;

        FuentesActualizadasException() {
            super("La comparativa necesita actualizarse con los presupuestos actuales.");
        }
    }

    public static final class Contexto {
        public final int rp;
        public final boolean disponible;
        public final boolean generable;
        public boolean rectificada;
        public boolean puedeVerArchivo;
        public final String motivo;
        public final String huella;
        public final String idsFuentesRp;
        private final String datos;
        private final String fuentes;
        private final String huellaContenido;
        private DLFileEntry versionAnterior;

        private Contexto(int rp, boolean disponible, String motivo, String huella, String fuentes, String huellaContenido, String idsFuentesRp, String datos) {
            this.rp = rp;
            this.disponible = disponible;
            this.motivo = motivo;
            this.generable = !disponible && motivo == null;
            this.huella = huella;
            this.fuentes = fuentes;
            this.huellaContenido = huellaContenido;
            this.idsFuentesRp = idsFuentesRp;
            this.datos = datos;
        }
    }

    /** La firma del formulario vincula las versiones y los bytes de cada original. */
    public Contexto consultar(RequerimientoCompra r, ThemeDisplay tema) throws Exception {
        return consultar(r, tema, "");
    }

    public Contexto consultar(RequerimientoCompra r, ThemeDisplay tema, String seleccionRp) throws Exception {
        if (r == null || !r.isActivo() || r.esSectorSinCotizacionPrestador()) return null;
        Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        try {
            return consultar(tx, r, tema, false, seleccionRp);
        } finally {
            tx.cerrar();
        }
    }

    private static void validarSesion(ThemeDisplay tema) throws Exception {
        if (tema == null || tema.getUser() == null || tema.getUser().isDefaultUser()
                || tema.getPermissionChecker() == null || tema.getUserId() != tema.getPermissionChecker().getUserId()
                || tema.getUser().getCompanyId() != tema.getCompanyId() || tema.getScopeGroupId() <= 0) {
            throw new IllegalArgumentException("La sesion de Compras no esta disponible.");
        }
    }

    private static int obtenerRpVigente(Transaccion tx, int id) throws Exception {
        List<Map<String, Object>> relaciones = tx.obtenerRelacionesRp(id);
        if (relaciones == null || relaciones.size() != 1) return 0;
        Map<String, Object> vinculo = relaciones.get(0);
        if (vinculo == null || !(vinculo.get("rp_id") instanceof Integer)
                || !vinculo.get("rp_id").equals(vinculo.get("id")) || vinculo.get("vinculo_baja") != null
                || vinculo.get("baja") != null || !WebKeysCompras.VINCULO_RECLAMO_VINCULADO.equals(vinculo.get("estado"))) return 0;
        return ((Integer)vinculo.get("rp_id")).intValue();
    }

    /** Consulta de apertura: los originales sólo se leen si hay que generar o verificar un documento recuperado. */
    public Contexto consultarApertura(RequerimientoCompra r, ThemeDisplay tema) throws Exception {
        if (r == null || !r.isActivo() || r.esSectorSinCotizacionPrestador()) return null;
        validarSesion(tema);
        boolean abm = PermissionUtil.userContainsRole(tema.getUser(), ConfiguracionComprasHelper.getRolAbmCompras());
        if (!abm && !PermissionUtil.userContainsRole(tema.getUser(), ConfiguracionComprasHelper.getRolViewCompras())
                && !PermissionUtil.userContainsRole(tema.getUser(), ConfiguracionComprasHelper.getRolCotizarCompras())
                && !PermissionUtil.userContainsRole(tema.getUser(), ConfiguracionComprasHelper.getRolAutorizarCompras()))
            throw new com.liferay.portal.security.auth.PrincipalException();
        int id = r.getIdRequerimientoCompra();
        Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        try {
            int rp = obtenerRpVigente(tx, id);
            if (rp <= 0) return null;
            DLFileEntry documento = DocumentoLibraryComprasHelper.obtenerComparativaReclamoPrestacional(id, rp, tema.getScopeGroupId());
            if (RequerimientoCompraReclamoPrestacionalServiceUtil.tieneRectificacionAdjudicado(id)) {
                Contexto consulta = new Contexto(rp, true, null, null, null, null, "", null);
                consulta.rectificada = true;
                consulta.puedeVerArchivo = documento != null && documento.getGroupId() == tema.getScopeGroupId()
                        && documento.getCompanyId() == tema.getCompanyId()
                        && DLFileEntryPermission.contains(tema.getPermissionChecker(), documento, ActionKeys.VIEW);
                return consulta;
            }
            if (documento != null) {
                if (archivoVigente(documento, id, rp, tema, false))
                    return new Contexto(rp, true, null, null, null, null, "", null);
                validarActualizacion(tx, r, rp, documento, tema, abm);
                return new Contexto(rp, false, "Falta actualizar la comparativa.", null, null, null, "", null);
            }
            if (!r.isReclamoRP() || !abm) return null;
            return new Contexto(rp, false, "Falta generar la comparativa.", null, null, null, "", null);
        } finally {
            tx.cerrar();
        }
    }

    private static boolean archivoVigente(DLFileEntry documento, int id, int rp, ThemeDisplay tema, boolean permisoIndividual) throws Exception {
        if (documento.getCompanyId() != tema.getCompanyId() || documento.getGroupId() != tema.getScopeGroupId())
            throw new IllegalArgumentException("No se pudo verificar el documento del requerimiento y su RP.");
        if (permisoIndividual) DLFileEntryPermission.check(tema.getPermissionChecker(), documento.getFolderId(), documento.getName(), ActionKeys.VIEW);
        byte[] contenido = DocumentoLibraryComprasHelper.leerContenidoDocumentLibrary(documento);
        DocumentoLibraryComprasHelper.validarPdfParaCorreoAutorizacion(contenido, documento.getTitle());
        if (DocumentoLibraryComprasHelper.esComparativaRecuperada(documento)) {
            try {
                validarVigenciaArchivada(documento, id, rp, contenido, false, tema.getPermissionChecker());
            } catch (FuentesActualizadasException cambio) {
                return false;
            }
        } else {
            validarNumeroComparativaImpresa(contenido, id);
        }
        return true;
    }

    private static void validarActualizacion(Transaccion tx, RequerimientoCompra r, int rp, DLFileEntry anterior,
            ThemeDisplay tema, boolean abm) throws Exception {
        if (!abm || !r.isActivo() || !r.isReclamoRP() || !tx.expedienteEdicionPresupuestoRp(r.getIdRequerimientoCompra(), rp))
            throw new IllegalArgumentException("La compra ya no admite cambios de presupuesto.");
        String prefijo = "Recuperacion de comparativa | GENERAR | Req " + r.getIdRequerimientoCompra()
                + " | RP " + rp + " | Adjudicado " + r.getIdPrestadorAdjudicadoInt() + " | ";
        String descripcion = anterior.getDescription();
        if (descripcion == null || !descripcion.startsWith(prefijo) || descripcion.indexOf(MARCA_FUENTES_RP) >= 0)
            throw new IllegalArgumentException("El expediente tiene una comparativa archivada que requiere revisión.");
        DLFileEntryPermission.check(tema.getPermissionChecker(), anterior.getFolderId(), anterior.getName(), ActionKeys.UPDATE);
    }

    /** El formulario sigue disponible cuando falta el primer original o una oferta está incompleta. */
    public String huellaEdicionPresupuestoRp(Transaccion tx, RequerimientoCompra r, int rp, ThemeDisplay tema) throws Exception {
        validarSesion(tema);
        if (r == null || !r.isActivo() || !r.isReclamoRP() || r.esSectorSinCotizacionPrestador())
            throw new IllegalArgumentException("El requerimiento ya no admite la carga de presupuestos.");
        int id = r.getIdRequerimientoCompra();
        boolean abm = PermissionUtil.userContainsRole(tema.getUser(), ConfiguracionComprasHelper.getRolAbmCompras());
        if (!abm || rp <= 0 || obtenerRpVigente(tx, id) != rp || !tx.expedienteEdicionPresupuestoRp(id, rp))
            throw new IllegalArgumentException("El expediente ya no admite la carga de presupuestos.");
        String datos = tx.getHuellaPreparacionAutorizacion(id);
        if (WebKeysCompras.isEmpty(datos)) throw new IllegalArgumentException("Vuelva a abrir el requerimiento.");
        DLFileEntry anterior = DocumentoLibraryComprasHelper.obtenerComparativaReclamoPrestacional(id, rp, tema.getScopeGroupId());
        String version = "";
        if (anterior != null) {
            validarActualizacion(tx, r, rp, anterior, tema, abm);
            if (anterior.getCompanyId() != tema.getCompanyId() || anterior.getGroupId() != tema.getScopeGroupId())
                throw new IllegalArgumentException("El documento no corresponde al expediente.");
            DLFileEntryPermission.check(tema.getPermissionChecker(), anterior.getFolderId(), anterior.getName(), ActionKeys.VIEW);
            byte[] contenido = DocumentoLibraryComprasHelper.leerContenidoDocumentLibrary(anterior);
            validarNumeroComparativaImpresa(contenido, id);
            huellaSellada(anterior.getDescription(), contenido);
            version = anterior.getFileEntryId() + "/" + anterior.getUuid() + "/" + anterior.getVersion() + "/" + anterior.getDescription();
        }
        Map<Integer,String> fuentes = new TreeMap<Integer,String>();
        for (RequerimientoCompraPresupuesto p : tx.listarPresupuestos(id)) {
            DocumentoLibraryComprasHelper.validarIdentidadAsociacionDocumento(p);
            DLFileEntry e = DLFileEntryLocalServiceUtil.getDLFileEntry(p.getDlFileEntryId().longValue());
            if (!Integer.valueOf(id).equals(p.getIdRequerimiento()) || !DocumentoLibraryComprasHelper.coincideIdentidadAsociacionDocumento(p, e)
                    || e.getGroupId() != tema.getScopeGroupId() || e.getCompanyId() != tema.getCompanyId())
                throw new IllegalArgumentException("El archivo del presupuesto no corresponde al expediente.");
            DLFileEntryPermission.check(tema.getPermissionChecker(), e.getFolderId(), e.getName(), ActionKeys.VIEW);
            try {
                agregarFuente(fuentes, p, e, DocumentoLibraryComprasHelper.leerContenidoDocumentLibrary(e));
            } catch (com.liferay.documentlibrary.NoSuchFileException faltaBinario) {
                fuentes.put(p.getIdRequerimientoPresupuesto(), p.getIdPrestador() + "/DL" + e.getFileEntryId()
                        + "v" + e.getVersion() + "/sin archivo");
            }
        }
        return digest(datos + "|" + version + "|" + huellaContenido(r, rp, tx.listarComparativasParaRecuperacion(id), fuentes.toString()));
    }

    Contexto consultar(Transaccion tx, RequerimientoCompra r, ThemeDisplay tema, boolean guardar, String seleccionRp)
            throws Exception {
        validarSesion(tema);
        boolean abm = PermissionUtil.userContainsRole(tema.getUser(), ConfiguracionComprasHelper.getRolAbmCompras());
        if (guardar && !abm) throw new IllegalArgumentException("Se requiere el permiso ABM de Compras.");
        int id = r.getIdRequerimientoCompra();
        int rp = obtenerRpVigente(tx, id);
        if (rp <= 0) return null;
        DLFileEntry existente = DocumentoLibraryComprasHelper.obtenerComparativaReclamoPrestacional(id, rp, tema.getScopeGroupId());
        if (RequerimientoCompraReclamoPrestacionalServiceUtil.tieneRectificacionAdjudicado(id)) {
            throw new IllegalArgumentException("La rectificaci\u00f3n conserva los documentos del RP. Descargue la comparativa vigente desde el expediente.");
        }
        if (existente != null) {
            if (archivoVigente(existente, id, rp, tema, true))
                return new Contexto(rp, true, null, null, null, null, "", null);
            validarActualizacion(tx, r, rp, existente, tema, abm);
        }
        if (!abm || !r.isActivo() || !r.isReclamoRP() || r.esSectorSinCotizacionPrestador()) return null;
        if (r.getIdPrestadorAdjudicadoInt() <= 0 || r.tienePrestadoresAdjudicadosMixtos()) {
            if (guardar) throw new IllegalArgumentException("Revise el proveedor adjudicado en el requerimiento.");
            return null;
        }
        if (tx.tieneOrdenCompra(id) || tx.obtenerReservaCorreoAutorizacion(id) != null) {
            if (guardar) throw new IllegalArgumentException("La compra ya tiene una orden o un aviso de autorización. Revise su estado.");
            return null;
        }

        String datos = guardar ? tx.getHuellaPreparacionAutorizacion(id)
                : BusquedaRequerimientoCompraServiceUtil.getHuellaPreparacionAutorizacion(id);
        if (WebKeysCompras.isEmpty(datos)) return null;
        List<RequerimientoCompraPresupuesto> presupuestos = tx.listarPresupuestos(id);
        if (presupuestos == null || presupuestos.isEmpty()) {
            if (guardar) throw new IllegalArgumentException("Falta el presupuesto del proveedor adjudicado.");
            return null;
        }
        validarPresupuestoRp(tx.presupuestoCoincidenteRp(id, rp), r, presupuestos);
        Set<Integer> prestadores = new HashSet<Integer>();
        Map<Integer,String> fuentes = new TreeMap<Integer,String>();
        Set<Long> entradas = new HashSet<Long>();
        String fuenteAjena = null;
        for (RequerimientoCompraPresupuesto p : presupuestos) {
            if (p == null || !p.isActivo() || p.getIdPrestador() == null || p.getIdPrestador().intValue() <= 0
                    || !Integer.valueOf(id).equals(p.getIdRequerimiento())
                    || !Integer.valueOf(RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_PRESUPUESTO).equals(p.getTipoDocumento())) {
                throw new IllegalArgumentException("Hay un presupuesto sin identificar en el expediente.");
            }
            DocumentoLibraryComprasHelper.validarIdentidadAsociacionDocumento(p);
            DLFileEntry e = DLFileEntryLocalServiceUtil.getDLFileEntry(p.getDlFileEntryId().longValue());
            if (!DocumentoLibraryComprasHelper.coincideIdentidadAsociacionDocumento(p, e)
                    || e.getGroupId() != tema.getScopeGroupId() || e.getCompanyId() != tema.getCompanyId()
                    || e.getTitle() == null || !e.getTitle().startsWith(WebKeysCompras.getPrefijoDocumentoRequerimientoCompra(id))
                    || !entradas.add(p.getDlFileEntryId())) {
                throw new IllegalArgumentException("El presupuesto asociado no corresponde al expediente.");
            }
            DLFileEntryPermission.check(tema.getPermissionChecker(), e.getFolderId(), e.getName(), ActionKeys.VIEW);
            byte[] original;
            try {
                original = DocumentoLibraryComprasHelper.leerContenidoDocumentLibrary(e);
            } catch (com.liferay.documentlibrary.NoSuchFileException faltaBinario) {
                throw new IllegalArgumentException("Falta el archivo de un presupuesto. Abra la cotización del proveedor y adjunte su PDF.", faltaBinario);
            }
            if (guardar) {
                DocumentoLibraryComprasHelper.validarPdfParaCorreoAutorizacion(original, p.getNombreOriginal());
                String motivoFuente = motivoPresupuestoAjeno(original, id);
                if (motivoFuente != null) fuenteAjena = motivoFuente;
            }
            prestadores.add(p.getIdPrestador());
            agregarFuente(fuentes, p, e, original);
        }
        if (!prestadores.contains(Integer.valueOf(r.getIdPrestadorAdjudicadoInt()))) return null;
        List<RequerimientoCompraComparativa> ofertas = tx.listarComparativasParaRecuperacion(id);
        if (ofertas == null) return null;
        for (RequerimientoCompraComparativa c : ofertas) {
            if (c == null || !prestadores.contains(Integer.valueOf(c.getIdPrestador()))) {
                throw new IllegalArgumentException("Falta el presupuesto original de un oferente de la comparativa.");
            }
        }
        String motivo = fuentes.size() == prestadores.size() ? motivoImposibleGenerar(r, ofertas, prestadores)
                : "Hay más de un presupuesto vigente para un mismo proveedor. Revise cuál corresponde.";
        if (fuenteAjena != null) throw new IllegalArgumentException(motivo == null ? fuenteAjena : motivo + " " + fuenteAjena);
        String ids = resolverFuentesRp(rp, tema.getScopeGroupId(), seleccionRp);
        String referencias = fuentes.toString() + huellaFuentesRp(rp, tema.getScopeGroupId(),
                tema.getCompanyId(), tema.getPermissionChecker(), ids);
        String huella = datos + "|" + rp + "|" + r.getIdPrestadorAdjudicadoInt() + "|" + referencias;
        Contexto contexto = new Contexto(rp, false, motivo, digest(huella), referencias,
                huellaContenido(r, rp, ofertas, referencias), ids, datos);
        contexto.versionAnterior = existente;
        return contexto;
    }

    private static void validarPresupuestoRp(int presupuestoRp, RequerimientoCompra r, List<RequerimientoCompraPresupuesto> originales) {
        if (presupuestoRp > 0) {
            for (RequerimientoCompraPresupuesto p : originales) {
                if (p != null && p.isActivo() && Integer.valueOf(presupuestoRp).equals(p.getIdRequerimientoPresupuesto())
                        && Integer.valueOf(r.getIdPrestadorAdjudicadoInt()).equals(p.getIdPrestador())) return;
            }
        }
        throw new DiscordanciaRpException();
    }

    static boolean esGenerable(RequerimientoCompra r, List<RequerimientoCompraComparativa> ofertas,
            Set<Integer> presupuestos) {
        return motivoImposibleGenerar(r, ofertas, presupuestos) == null;
    }

    static String motivoImposibleGenerar(RequerimientoCompra r, List<RequerimientoCompraComparativa> ofertas,
            Set<Integer> presupuestos) {
        if (ofertas == null || ofertas.isEmpty()) return "Falta cargar las cantidades y los precios de los presupuestos.";
        if (r == null || r.getDetalles() == null || r.getDetalles().isEmpty()) return "Faltan los renglones del requerimiento.";
        Map<Integer,RequerimientoCompraDetalle> prestaciones = new HashMap<Integer,RequerimientoCompraDetalle>();
        for (RequerimientoCompraDetalle d : r.getDetalles()) {
            if (d == null || d.getIdPrestacionInt() <= 0 || prestaciones.put(d.getIdPrestacion(), d) != null)
                return "Hay renglones repetidos o sin identificar en el requerimiento.";
        }
        Set<Integer> oferentes = new HashSet<Integer>();
        boolean ganadorCotizado = false;
        for (RequerimientoCompraComparativa c : ofertas) {
            if (c == null || c.getIdRequerimiento() != r.getIdRequerimientoCompra() || c.getIdComparativa() <= 0
                    || c.getIncompleto() || c.getDetalles() == null || !oferentes.add(Integer.valueOf(c.getIdPrestador())))
                return "Hay una oferta incompleta o repetida. Revise los presupuestos.";
            Set<Integer> vistas = new HashSet<Integer>();
            for (RequerimientoCompraComparativaDetalle d : c.getDetalles()) {
                if (d == null || d.getIdDetalle() <= 0 || d.getIdPrestacion() <= 0) return "Hay un renglón sin identificar en una oferta.";
                RequerimientoCompraDetalle vigente = prestaciones.get(Integer.valueOf(d.getIdPrestacion()));
                if (vigente == null || d.isBajaReal()) return "Una oferta contiene una prestación retirada del requerimiento.";
                if (!vistas.add(Integer.valueOf(d.getIdPrestacion()))) return "Una oferta tiene un renglón repetido.";
                Integer cantidad = d.getCantidad();
                BigDecimal precio = d.getImporteUnitario();
                if ((precio == null) != (cantidad == null) || (precio != null && precio.signum() < 0)
                        || (cantidad != null && cantidad.intValue() < 0)) return "Revise la cantidad y el precio del renglón " + vigente.getCodigoItemVisible() + ".";
                BigDecimal subtotal = precio == null ? null : precio.multiply(new BigDecimal(cantidad.toString()));
                if (d.getSubtotal() != null && (subtotal == null || subtotal.compareTo(d.getSubtotal()) != 0))
                    return "El subtotal cotizado para " + vigente.getCodigoItemVisible() + " difiere de la cantidad por el precio.";
                if (c.getIdPrestador() == r.getIdPrestadorAdjudicadoInt()) {
                    if (vigente.getCantidad() == null || vigente.getCantidad().intValue() < 0) return "Falta una cantidad adjudicada válida.";
                    if (vigente.getCantidad().intValue() > 0) {
                        if (cantidad == null || precio == null || vigente.getPrecioUnitarioEstimado() == null)
                            return "Falta la cantidad o el precio del adjudicado para " + vigente.getCodigoItemVisible() + ".";
                        if (!vigente.getCantidad().equals(cantidad))
                            return "La cantidad cotizada para " + vigente.getCodigoItemVisible() + " es " + cantidad
                                    + " y la adjudicada es " + vigente.getCantidad() + ". Revise las cantidades.";
                        if (precio.compareTo(vigente.getPrecioUnitarioEstimado()) != 0)
                            return diferenciaUnitario(vigente, precio);
                        if (vigente.getPrecioTotalEstimadoInformado() != null
                                && subtotal.compareTo(vigente.getPrecioTotalEstimadoInformado()) != 0)
                            return "El subtotal cotizado para " + vigente.getCodigoItemVisible() + " difiere del adjudicado.";
                        ganadorCotizado = true;
                    } else if (cantidad != null && cantidad.intValue() > 0) {
                        return "Se cotizó una cantidad positiva para un renglón que quedó sin adjudicar.";
                    }
                }
            }
            if (!vistas.equals(prestaciones.keySet())) return "Faltan renglones por cargar en una de las ofertas.";
        }
        if (!oferentes.equals(presupuestos)) return "Falta cargar o identificar la oferta de uno de los proveedores.";
        return ganadorCotizado ? null : "Falta la oferta del proveedor adjudicado.";
    }

    static String diferenciaUnitario(RequerimientoCompraDetalle renglon, BigDecimal precio) {
        return "El precio unitario cotizado para " + renglon.getCodigoItemVisible() + " es "
                + precio.toPlainString().replace('.', ',') + " y el adjudicado es "
                + renglon.getPrecioUnitarioEstimado().toPlainString().replace('.', ',') + ". Revise los importes.";
    }

    public void recuperar(int id, int rp, int adjudicado, String huella, String modo, File archivo,
            String nombre, ThemeDisplay tema, ServiceContext servicio) throws Exception {
        recuperar(id, rp, adjudicado, huella, modo, archivo, nombre, tema, servicio, "");
    }

    public void recuperar(int id, int rp, int adjudicado, String huella, String modo, File archivo,
            String nombre, ThemeDisplay tema, ServiceContext servicio, String seleccionRp) throws Exception {
        archivar(id, rp, adjudicado, huella, modo, archivo, nombre, tema, servicio, seleccionRp, false);
    }

    public void generarSiFalta(int id, int rp, ThemeDisplay tema, ServiceContext servicio) throws Exception {
        archivar(id, rp, 0, null, "GENERAR", null, null, tema, servicio, "", true);
    }

    private void archivar(int id, int rp, int adjudicado, String huella, String modo, File archivo,
            String nombre, ThemeDisplay tema, ServiceContext servicio, String seleccionRp, boolean alAbrir) throws Exception {
        if (id <= 0 || rp <= 0 || (!alAbrir && (adjudicado <= 0 || WebKeysCompras.isEmpty(huella)))
                || (!"GENERAR".equals(modo) && !"DOCUMENTO".equals(modo))) {
            throw new IllegalArgumentException("Actualice la comparativa y confirme el expediente.");
        }
        DocumentoLibraryComprasHelper.validarContextoDocumentLibrary(servicio);
        if (tema == null || tema.getUserId() != servicio.getUserId()
                || tema.getScopeGroupId() != servicio.getScopeGroupId() || tema.getCompanyId() != servicio.getCompanyId()) {
            throw new IllegalArgumentException("El sitio o el usuario de la comparativa cambio.");
        }
        Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        DocumentoComprasCreado creado = null;
        boolean commitIniciado = false;
        String descripcion = null;
        byte[] contenido = null;
        try {
            RequerimientoCompra r = tx.bloquearReparacionAdjudicadoRp(id);
            if (r == null || !r.isActivo() || !r.isReclamoRP() || r.esSectorSinCotizacionPrestador()) {
                throw new IllegalArgumentException("El requerimiento ya no se encuentra en RECLAMO.");
            }
            r.setDetalles(tx.getDetalles(id));
            if (alAbrir) adjudicado = r.getIdPrestadorAdjudicadoInt();
            if (r.getIdPrestadorAdjudicadoInt() != adjudicado) {
                throw new IllegalArgumentException("La adjudicacion cambio. Actualice la comparativa.");
            }
            Contexto c = consultar(tx, r, tema, true, seleccionRp);
            if (c == null || c.rp != rp || (!alAbrir && (c.disponible || !huella.equals(c.huella)))) {
                throw new IllegalArgumentException("El expediente cambió. Vuelva a abrir el requerimiento.");
            }
            if (alAbrir && c.disponible) {
                tx.commit();
                return;
            }
            if ("GENERAR".equals(modo)) {
                if (!c.generable) throw new IllegalArgumentException(c.motivo);
                if (!WebKeysCompras.isEmpty(nombre)) throw new IllegalArgumentException("La generación utiliza las ofertas guardadas.");
                contenido = new PdfServlet().crearComparativaCompraComoAdjunto(id);
            } else {
                if (archivo == null || !archivo.isFile() || nombre == null
                        || !nombre.toLowerCase(java.util.Locale.ROOT).endsWith(".pdf") || archivo.length() <= 0
                        || archivo.length() > DocumentoLibraryComprasHelper.obtenerMaximoTamanoDocumento()) {
                    throw new IllegalArgumentException("Seleccione el PDF de la comparativa dentro del tamano permitido.");
                }
                contenido = Files.readAllBytes(archivo.toPath());
            }
            DocumentoLibraryComprasHelper.validarPdfParaCorreoAutorizacion(contenido, "ComparativaCompra_" + id + ".pdf");
            validarNumeroComparativaImpresa(contenido, id);
            descripcion = "Recuperacion de comparativa | " + modo + " | Req " + id + " | RP " + rp
                    + " | Adjudicado " + adjudicado + " | " + new SimpleDateFormat("yyyy-MM-dd HH:mm Z").format(new Date())
                    + " | Usuario " + tema.getUser().getScreenName() + " | Presupuestos (ID=prestador/DL y version) "
                    + c.fuentes + (c.idsFuentesRp.length() == 0 ? "" : MARCA_FUENTES_RP + c.idsFuentesRp)
                    + " | PDF " + digest(contenido) + " | Huella " + c.huellaContenido;
            long idDocumento;
            if (c.versionAnterior == null) {
                creado = DocumentoLibraryComprasHelper.crearComparativaReclamoPrestacional(id, rp, contenido, servicio, descripcion);
                idDocumento = creado.getFileEntryId();
            } else {
                if (!alAbrir || !"GENERAR".equals(modo))
                    throw new IllegalArgumentException("Vuelva a abrir la comparativa para actualizar el PDF.");
                idDocumento = c.versionAnterior.getFileEntryId();
                DocumentoLibraryComprasHelper.actualizarComparativaReclamoPrestacional(id, rp, contenido, servicio,
                        tema.getPermissionChecker(), c.versionAnterior, descripcion);
            }
            DLFileEntry verificado = DocumentoLibraryComprasHelper.obtenerComparativaReclamoPrestacional(id, rp, servicio.getScopeGroupId());
            if (verificado == null || idDocumento != verificado.getFileEntryId()
                    || !descripcion.equals(verificado.getDescription())) throw new Exception("No se pudo verificar la comparativa recuperada.");
            DLFileEntryPermission.check(tema.getPermissionChecker(), verificado.getFolderId(), verificado.getName(), ActionKeys.VIEW);
            byte[] archivado = DocumentoLibraryComprasHelper.leerContenidoDocumentLibrary(verificado);
            validarVigenciaArchivada(verificado, id, rp, archivado, false, tema.getPermissionChecker());
            if (!c.datos.equals(tx.getHuellaPreparacionAutorizacion(id))) {
                throw new IllegalArgumentException("El expediente cambio durante la recuperacion.");
            }
            commitIniciado = true;
            tx.commit();
        } catch (Exception fallo) {
            try {
                if (!commitIniciado && creado != null) {
                    DocumentoLibraryComprasHelper.compensarComparativaRecuperada(creado, descripcion, contenido);
                }
            } catch (Exception compensacion) {
                fallo.addSuppressed(compensacion);
                throw new Exception("La recuperacion requiere conciliacion del archivo antes de reintentar.", fallo);
            } finally {
                tx.rollback();
            }
            throw fallo;
        } finally {
            tx.cerrar();
        }
    }

    private static String resolverFuentesRp(int rp, long grupo, String seleccion) throws Exception {
        if (seleccion == null || seleccion.indexOf('-') < 0) return normalizarFuentesRp(seleccion);
        String[] valores = seleccion.split(",", -1);
        if (valores.length > 100) throw new IllegalArgumentException("Hay demasiadas fuentes para este RP.");
        DLFolder carpeta = DLFolderLocalServiceUtil.getFolder(grupo,
                WebKeysCompras.DOCUMENT_LIBRARY_PARENT_FOLDER_ID_COMPRAS, "ReclamosPrestacionales");
        StringBuilder ids = new StringBuilder();
        for (String candidato : valores) {
            String valor = candidato.trim();
            if (valor.indexOf('-') >= 0) {
                if (!valor.matches(rp + "-[0-9]{1,2}")) throw new IllegalArgumentException("El titulo no corresponde a este RP.");
                DLFileEntry entrada = DLFileEntryLocalServiceUtil.getFileEntryByTitle(carpeta.getFolderId(), valor + ".pdf");
                if (entrada == null || !valor.equals(entrada.getTitle())) throw new IllegalArgumentException("No existe el PDF del RP indicado.");
                valor = String.valueOf(entrada.getFileEntryId());
            }
            if (ids.length() > 0) ids.append(',');
            ids.append(valor);
        }
        return normalizarFuentesRp(ids.toString());
    }

    static String normalizarFuentesRp(String seleccion) {
        if (seleccion == null || seleccion.trim().length() == 0) return "";
        String[] valores = seleccion.split(",", -1);
        // El cargador de Archivos del RP usa los cien titulos <RP>-0 a <RP>-99.
        if (valores.length > 100) throw new IllegalArgumentException("Hay demasiadas fuentes adicionales para este RP.");
        Set<Long> ids = new TreeSet<Long>();
        for (int i = 0; i < valores.length; i++) {
            String valor = valores[i].trim();
            if (!valor.matches("[1-9][0-9]{0,18}")) throw new IllegalArgumentException("Indique los ID DL separados por comas.");
            try {
                if (!ids.add(Long.valueOf(valor))) throw new IllegalArgumentException("Hay un documento del RP repetido.");
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("El identificador DL no es valido.");
            }
        }
        StringBuilder salida = new StringBuilder();
        for (Long id : ids) {
            if (salida.length() > 0) salida.append(',');
            salida.append(id);
        }
        return salida.toString();
    }

    private static String huellaFuentesRp(int rp, long grupo, long compania, PermissionChecker checker,
            String ids) throws Exception {
        if (ids.length() == 0) return "";
        if (checker == null || checker.getUserId() <= 0L) throw new IllegalArgumentException("Falta el permiso de consulta del RP.");
        DLFolder carpeta = DLFolderLocalServiceUtil.getFolder(grupo,
                WebKeysCompras.DOCUMENT_LIBRARY_PARENT_FOLDER_ID_COMPRAS, "ReclamosPrestacionales");
        StringBuilder firma = new StringBuilder();
        Set<String> titulos = new HashSet<String>();
        for (String valor : ids.split(",")) {
            long id = Long.parseLong(valor);
            DLFileEntry entrada = DLFileEntryLocalServiceUtil.getDLFileEntry(id);
            if (entrada == null || entrada.getFileEntryId() != id || entrada.getGroupId() != grupo
                    || entrada.getCompanyId() != compania || entrada.getFolderId() != carpeta.getFolderId()
                    || entrada.getTitle() == null || !entrada.getTitle().matches(rp + "-[0-9]{1,2}")
                    || !titulos.add(entrada.getTitle()) || WebKeysCompras.isEmpty(entrada.getUuid())
                    || WebKeysCompras.isEmpty(entrada.getName()) || entrada.getVersion() <= 0) {
                throw new IllegalArgumentException("Una fuente adicional no corresponde a Archivos del RP.");
            }
            DLFileEntryPermission.check(checker, entrada.getFolderId(), entrada.getName(), ActionKeys.VIEW);
            byte[] bytes = DocumentoLibraryComprasHelper.leerContenidoDocumentLibrary(entrada);
            if (bytes == null || bytes.length == 0) throw new IllegalArgumentException("Una fuente del RP esta vacia.");
            firma.append(id).append('/').append(entrada.getUuid()).append('/').append(entrada.getFolderId())
                    .append('/').append(entrada.getTitle()).append('/').append(entrada.getName())
                    .append('/').append(entrada.getVersion()).append('/').append(digest(bytes)).append(';');
        }
        return " | Adjuntos RP " + digest(firma.toString());
    }

    private static void agregarFuente(Map<Integer,String> fuentes, RequerimientoCompraPresupuesto p,
            DLFileEntry e, byte[] contenido) throws Exception {
        fuentes.put(p.getIdRequerimientoPresupuesto(), p.getIdPrestador() + "/DL"
                + e.getFileEntryId() + "v" + e.getVersion() + "/" + digest(contenido));
    }

    /** La huella excluye el estado del circuito: el PDF sigue abriendo despues de la autorizacion. */
    private static String huellaContenido(RequerimientoCompra r, int rp, List<RequerimientoCompraComparativa> ofertas,
            String fuentes) throws Exception {
        java.util.List<String> filas = new java.util.ArrayList<String>();
        filas.add("Requerimiento " + r.getIdRequerimientoCompra() + " RP " + rp + " adjudicado " + r.getIdPrestadorAdjudicadoInt());
        filas.add("Fuentes " + fuentes);
        for (RequerimientoCompraDetalle d : r.getDetalles()) {
            filas.add("R " + d.getId() + "|" + d.getIdPrestacion() + "|" + d.getIdPrestadorInt() + "|"
                    + d.getCantidad() + "|" + d.getPrecioUnitarioEstimado() + "|" + d.getPrecioTotalEstimadoInformado()
                    + "|" + d.getCodigoItemVisible() + "|" + d.getDescripcionItemVisible());
        }
        for (RequerimientoCompraComparativa c : ofertas) {
            filas.add("C " + c.getIdComparativa() + "|" + c.getIdPrestador() + "|" + c.getFechaPresupuesto()
                    + "|" + c.getFormaPago() + "|" + c.getPlazoEntrega() + "|" + c.getValidezPresupuesto()
                    + "|" + c.getEnvio() + "|" + c.getIva() + "|" + c.getIibb() + "|" + c.getIncompleto() + "|" + c.getPrestador());
            for (RequerimientoCompraComparativaDetalle d : c.getDetalles()) {
                filas.add("D " + c.getIdComparativa() + "|" + d.getIdDetalle() + "|" + d.getIdPrestacion()
                        + "|" + d.getCantidad() + "|" + d.getImporteUnitario() + "|" + d.isBajaReal());
            }
        }
        java.util.Collections.sort(filas);
        return digest(filas.toString());
    }

    public static void validarVigenciaArchivada(DLFileEntry archivo, int id, int rp, byte[] contenido) throws Exception {
        validarVigenciaArchivada(archivo, id, rp, contenido, false);
    }

    static void validarVigenciaArchivada(DLFileEntry archivo, int id, int rp, byte[] contenido, boolean prepararAviso) throws Exception {
        validarVigenciaArchivada(archivo, id, rp, contenido, prepararAviso, PermissionThreadLocal.getPermissionChecker());
    }

    static void validarVigenciaArchivada(DLFileEntry archivo, int id, int rp, byte[] contenido, boolean prepararAviso,
            PermissionChecker checker) throws Exception {
        validarNumeroComparativaImpresa(contenido, id);
        String firmaArchivada = huellaSellada(archivo.getDescription(), contenido);
        RequerimientoCompra r = new RequerimientoCompraComparativaHelper().obtenerRequerimiento(id);
        List<RequerimientoCompraPresupuesto> originales = BusquedaRequerimientoCompraServiceUtil.listarPresupuestos(id);
        if (prepararAviso && r.isReclamoRP()) {
            Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
            try {
                validarPresupuestoRp(tx.presupuestoCoincidenteRp(id, rp), r, originales);
            } finally {
                tx.cerrar();
            }
        }
        Map<Integer,String> fuentes = new TreeMap<Integer,String>();
        for (RequerimientoCompraPresupuesto p : originales) {
            DocumentoLibraryComprasHelper.validarIdentidadAsociacionDocumento(p);
            DLFileEntry e = DLFileEntryLocalServiceUtil.getDLFileEntry(p.getDlFileEntryId().longValue());
            if (!DocumentoLibraryComprasHelper.coincideIdentidadAsociacionDocumento(p, e)
                    || e.getCompanyId() != archivo.getCompanyId() || e.getGroupId() != archivo.getGroupId()) {
                throw new IllegalArgumentException("Cambio un presupuesto usado para la comparativa archivada.");
            }
            byte[] original;
            try {
                original = DocumentoLibraryComprasHelper.leerContenidoDocumentLibrary(e);
            } catch (com.liferay.documentlibrary.NoSuchFileException faltaBinario) {
                throw new FuentesActualizadasException();
            }
            String motivo = motivoPresupuestoAjeno(original, id);
            if (motivo != null) throw new IllegalArgumentException(motivo);
            agregarFuente(fuentes, p, e, original);
        }
        String vigente = huellaContenido(r, rp, new RequerimientoCompraComparativaHelper().listarParaRecuperacion(id),
                fuentes.toString() + fuentesRpArchivadas(archivo, rp, checker));
        if (!firmaArchivada.equals(vigente)) throw new FuentesActualizadasException();
    }

    static byte[] leerArchivoHistorico(DLFileEntry archivo, int id, int rp, PermissionChecker checker) throws Exception {
        byte[] contenido = DocumentoLibraryComprasHelper.leerContenidoDocumentLibrary(archivo);
        DocumentoLibraryComprasHelper.validarPdfParaCorreoAutorizacion(contenido, archivo.getTitle());
        validarNumeroComparativaImpresa(contenido, id);
        if (DocumentoLibraryComprasHelper.esComparativaRecuperada(archivo)) {
            huellaSellada(archivo.getDescription(), contenido);
            fuentesRpArchivadas(archivo, rp, checker);
        }
        return contenido;
    }

    private static String fuentesRpArchivadas(DLFileEntry archivo, int rp, PermissionChecker checker) throws Exception {
        String descripcion = archivo.getDescription();
        int inicio = descripcion == null ? -1 : descripcion.lastIndexOf(MARCA_FUENTES_RP);
        String ids = "";
        if (inicio >= 0) {
            int fin = descripcion.indexOf(" | PDF ", inicio + MARCA_FUENTES_RP.length());
            if (fin < 0) throw new IllegalArgumentException("No se pudieron identificar las fuentes archivadas del RP.");
            ids = normalizarFuentesRp(descripcion.substring(inicio + MARCA_FUENTES_RP.length(), fin));
        }
        return huellaFuentesRp(rp, archivo.getGroupId(), archivo.getCompanyId(), checker, ids);
    }

    static void validarSello(String descripcion, byte[] contenido, String huella) throws Exception {
        if (!huellaSellada(descripcion, contenido).equals(huella)) throw new FuentesActualizadasException();
    }

    private static String huellaSellada(String descripcion, byte[] contenido) throws Exception {
        if (contenido != null && descripcion != null) {
            String sello = " | PDF " + digest(contenido) + " | Huella ";
            int inicio = descripcion.lastIndexOf(sello);
            if (inicio >= 0) {
                String firma = descripcion.substring(inicio + sello.length());
                if (firma.matches("[0-9a-f]{64}")) return firma;
            }
        }
        throw new IllegalArgumentException("Cambio el PDF, su adjudicacion o una de las fuentes. Concilie el expediente antes de usarlo.");
    }

    static String numeroComparativaImpresa(byte[] pdf) throws Exception {
        PDDocument documento = PDDocument.load(new ByteArrayInputStream(pdf));
        try {
            PDFTextStripper lectura = new PDFTextStripper();
            lectura.setStartPage(1);
            lectura.setEndPage(1);
            Matcher encabezado = ENCABEZADO_COMPARATIVA.matcher(lectura.getText(documento));
            return encabezado.find() ? encabezado.group(1) : null;
        } finally {
            documento.close();
        }
    }

    static void validarNumeroComparativaImpresa(byte[] pdf, int id) throws Exception {
        String declarado = numeroComparativaImpresa(pdf);
        if (declarado != null && !declarado.equals(String.valueOf(id)))
            throw new IllegalArgumentException("El PDF de la comparativa pertenece al requerimiento " + declarado + ".");
    }

    static String motivoPresupuestoAjeno(byte[] pdf, int id) throws Exception {
        String declarado = numeroComparativaImpresa(pdf);
        if (declarado == null || declarado.equals(String.valueOf(id))) return null;
        return "Uno de los presupuestos adjuntos es la comparativa del requerimiento " + declarado
                + ". Revise el presupuesto original.";
    }

    private static String digest(String valor) throws Exception {
        return digest(valor.getBytes("UTF-8"));
    }

    private static String digest(byte[] contenido) throws Exception {
        byte[] bytes = MessageDigest.getInstance("SHA-256").digest(contenido);
        StringBuilder resultado = new StringBuilder();
        for (byte b : bytes) resultado.append(Integer.toHexString((b & 255) | 256).substring(1));
        return resultado.toString();
    }
}
