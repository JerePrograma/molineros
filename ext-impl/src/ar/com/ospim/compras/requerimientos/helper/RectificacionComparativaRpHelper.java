package ar.com.ospim.compras.requerimientos.helper;

import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.documentos.DocumentoComprasCreado;
import ar.com.ospim.compras.requerimientos.documentos.DocumentoLibraryComprasHelper;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion;
import ar.com.ospim.servlets.PdfServlet;
import com.liferay.lock.model.Lock;
import com.liferay.portal.security.permission.ActionKeys;
import com.liferay.portal.security.permission.PermissionChecker;
import com.liferay.portal.service.ServiceContext;
import com.liferay.portal.theme.ThemeDisplay;
import com.liferay.portlet.documentlibrary.model.DLFileEntry;
import com.liferay.portlet.documentlibrary.model.DLFolder;
import com.liferay.portlet.documentlibrary.service.DLFileEntryServiceUtil;
import com.liferay.portlet.documentlibrary.service.DLFolderLocalServiceUtil;
import com.liferay.portlet.documentlibrary.service.permission.DLFileEntryPermission;
import com.liferay.portlet.documentlibrary.service.permission.DLFolderPermission;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Una instancia por guardado, mientras se conserva el bloqueo del requerimiento. */
public final class RectificacionComparativaRpHelper {
    private static final String MARCA = "Rectificacion de cotizaciones | ";
    private int id;
    private int rp;
    private ServiceContext servicio;
    private PermissionChecker permisos;
    private DLFileEntry anterior;
    private long idAnterior;
    private String uuidAnterior;
    private byte[] original;
    private String descripcionAnterior;
    private double versionAnterior;
    private String descripcion;
    private byte[] pdf;
    private DocumentoComprasCreado creado;

    static int rpVigente(List<Map<String, Object>> relaciones) {
        int vigente = 0;
        for (Map<String, Object> vinculo : relaciones) {
            if (WebKeysCompras.VINCULO_RECLAMO_BAJA.equals(vinculo.get("estado")) && vinculo.get("vinculo_baja") != null) continue;
            Integer destino = (Integer) vinculo.get("rp_id");
            if (vigente != 0 || destino == null || destino.intValue() <= 0 || !destino.equals(vinculo.get("id"))
                    || !WebKeysCompras.VINCULO_RECLAMO_VINCULADO.equals(vinculo.get("estado"))
                    || vinculo.get("vinculo_baja") != null || vinculo.get("baja") != null) {
                throw new IllegalArgumentException("Revise el v\u00ednculo del RP antes de rectificar sus cotizaciones.");
            }
            vigente = destino.intValue();
        }
        return vigente;
    }

    public void actualizar(Transaccion tx, RequerimientoCompra compra, ServiceContext contexto, ThemeDisplay tema) throws Exception {
        id = compra.getIdRequerimientoCompra();
        rp = rpVigente(tx.obtenerRelacionesRp(id));
        if (rp == 0) return;
        DocumentoLibraryComprasHelper.validarContextoDocumentLibrary(contexto);
        if (tema == null || tema.getPermissionChecker() == null || contexto.getUserId() != tema.getPermissionChecker().getUserId()
                || contexto.getScopeGroupId() != tema.getScopeGroupId() || contexto.getCompanyId() != tema.getCompanyId()) {
            throw new com.liferay.portal.security.auth.PrincipalException();
        }
        compra.setDetalles(tx.getDetalles(id));
        byte[] contenido = new PdfServlet().crearPdfComparativa(compra, new RequerimientoCompraComparativaHelper().cargar(compra, tx), true);
        archivar(id, rp, contenido, contexto, tema.getPermissionChecker());
    }

    void archivar(int requerimiento, int reclamo, byte[] contenido, ServiceContext contexto, PermissionChecker checker) throws Exception {
        id = requerimiento;
        rp = reclamo;
        servicio = contexto;
        permisos = checker;
        pdf = contenido;
        DocumentoLibraryComprasHelper.validarPdfParaCorreoAutorizacion(pdf, "ComparativaCompra_" + id + ".pdf");
        String marca = MARCA + "Req " + id + " | RP " + rp + " | " + UUID.randomUUID().toString() + " | PDF " + sha256(pdf);
        anterior = obtener();
        if (anterior == null) {
            DLFolder carpeta = DLFolderLocalServiceUtil.getFolder(servicio.getScopeGroupId(),
                    WebKeysCompras.DOCUMENT_LIBRARY_PARENT_FOLDER_ID_COMPRAS, "ReclamosPrestacionales");
            DLFolderPermission.check(permisos, carpeta, ActionKeys.ADD_DOCUMENT);
            descripcion = marca;
            creado = DocumentoLibraryComprasHelper.crearComparativaReclamoPrestacional(id, rp, pdf, servicio, descripcion);
            comprobarEscritura();
            return;
        }
        DLFileEntryPermission.check(permisos, anterior.getFolderId(), anterior.getName(), ActionKeys.VIEW);
        DLFileEntryPermission.check(permisos, anterior.getFolderId(), anterior.getName(), ActionKeys.UPDATE);
        idAnterior = anterior.getFileEntryId();
        uuidAnterior = anterior.getUuid();
        versionAnterior = anterior.getVersion();
        Lock bloqueo = bloquearArchivo();
        try {
            DLFileEntry vigente = obtener();
            if (!mismaEntrada(vigente) || versionAnterior != vigente.getVersion()) {
                throw new IllegalStateException("La comparativa del RP cambi\u00f3 durante la rectificaci\u00f3n.");
            }
            original = DocumentoLibraryComprasHelper.leerContenidoDocumentLibrary(vigente);
            descripcionAnterior = vigente.getDescription();
            descripcion = marca;
            DocumentoLibraryComprasHelper.actualizarComparativaReclamoPrestacional(id, rp, pdf, servicio, permisos, vigente, descripcion);
            comprobarEscritura();
        } finally {
            liberarArchivo(bloqueo);
        }
    }

    private void comprobarEscritura() throws Exception {
        DLFileEntry vigente = obtener();
        if (vigente == null || (creado != null && vigente.getFileEntryId() != creado.getFileEntryId())
                || (anterior != null && (!mismaEntrada(vigente) || vigente.getVersion() <= versionAnterior))
                || !esNuestraVersion(vigente)) {
            throw new IllegalStateException("No se pudo verificar el PDF rectificado en el RP.");
        }
    }

    static boolean esRectificacion(DLFileEntry entrada) {
        return entrada != null && entrada.getDescription() != null && entrada.getDescription().startsWith(MARCA);
    }

    static void validarSello(DLFileEntry entrada, int id, int rp, byte[] contenido) throws Exception {
        String prefijo = MARCA + "Req " + id + " | RP " + rp + " | ";
        if (!entrada.getDescription().startsWith(prefijo) || !entrada.getDescription().endsWith(" | PDF " + sha256(contenido))) {
            throw new IllegalArgumentException("El PDF del RP cambi\u00f3 despu\u00e9s de rectificar las cotizaciones.");
        }
    }

    private static String sha256(byte[] contenido) throws Exception {
        return new String(org.apache.commons.codec.binary.Hex.encodeHex(MessageDigest.getInstance("SHA-256").digest(contenido)));
    }

    private DLFileEntry obtener() throws Exception {
        DLFileEntry entrada = DocumentoLibraryComprasHelper.obtenerComparativaReclamoPrestacional(id, rp, servicio.getScopeGroupId());
        if (entrada != null && entrada.getCompanyId() != servicio.getCompanyId()) {
            throw new com.liferay.portal.security.auth.PrincipalException();
        }
        return entrada;
    }

    private boolean mismaEntrada(DLFileEntry vigente) {
        return vigente != null && idAnterior == vigente.getFileEntryId() && uuidAnterior.equals(vigente.getUuid());
    }

    private boolean esNuestraVersion(DLFileEntry vigente) throws Exception {
        return descripcion.equals(vigente.getDescription())
                && MessageDigest.isEqual(pdf, DocumentoLibraryComprasHelper.leerContenidoDocumentLibrary(vigente));
    }

    public void compensar() throws Exception {
        if (descripcion == null) return;
        if (anterior == null) {
            if (creado == null) {
                DLFileEntry vigente = obtener();
                if (vigente == null || !descripcion.equals(vigente.getDescription())) return;
                creado = new DocumentoComprasCreado(vigente.getGroupId(), vigente.getFolderId(), vigente.getFileEntryId(),
                        vigente.getUuid(), vigente.getName(), vigente.getTitle(), vigente.getVersion());
            }
            DocumentoLibraryComprasHelper.compensarComparativaRecuperada(creado, descripcion, pdf);
            return;
        }
        Lock bloqueo = bloquearArchivo();
        try {
            DLFileEntry vigente = obtener();
            if (!mismaEntrada(vigente)) throw new IllegalStateException("Cambi\u00f3 el adjunto del RP.");
            if (versionAnterior == vigente.getVersion() && MessageDigest.isEqual(original,
                    DocumentoLibraryComprasHelper.leerContenidoDocumentLibrary(vigente))) return;
            if (!esNuestraVersion(vigente)) throw new IllegalStateException("El PDF del RP tiene una versi\u00f3n posterior.");
            DocumentoLibraryComprasHelper.actualizarComparativaReclamoPrestacional(id, rp, original, servicio,
                    permisos, vigente, descripcionAnterior == null ? "" : descripcionAnterior);
        } finally {
            liberarArchivo(bloqueo);
        }
    }

    private Lock bloquearArchivo() throws Exception {
        String propietario = UUID.randomUUID().toString();
        Lock bloqueo = DLFileEntryServiceUtil.lockFileEntry(anterior.getFolderId(), anterior.getName(), propietario, 0L);
        if (bloqueo == null || !propietario.equals(bloqueo.getOwner()) || WebKeysCompras.isEmpty(bloqueo.getUuid())) {
            throw new IllegalStateException("El PDF del RP est\u00e1 en uso. Actualice la pantalla.");
        }
        return bloqueo;
    }

    private void liberarArchivo(Lock bloqueo) throws Exception {
        DLFileEntryServiceUtil.unlockFileEntry(anterior.getFolderId(), anterior.getName(), bloqueo.getUuid());
    }
}
