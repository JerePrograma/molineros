package ar.com.ospim.compras.requerimientos.documentos;

import ar.com.ospim.compras.WebKeysCompras;
import com.liferay.portal.kernel.dao.orm.DynamicQuery;
import com.liferay.portal.kernel.dao.orm.DynamicQueryFactoryUtil;
import com.liferay.portal.kernel.dao.orm.RestrictionsFactoryUtil;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.PortalClassLoaderUtil;
import com.liferay.portal.security.permission.ActionKeys;
import com.liferay.portal.security.permission.PermissionChecker;
import com.liferay.portlet.documentlibrary.NoSuchFolderException;
import com.liferay.portlet.documentlibrary.model.DLFileEntry;
import com.liferay.portlet.documentlibrary.model.DLFileVersion;
import com.liferay.portlet.documentlibrary.model.DLFolder;
import com.liferay.portlet.documentlibrary.service.DLFileEntryLocalServiceUtil;
import com.liferay.portlet.documentlibrary.service.DLFileVersionLocalServiceUtil;
import com.liferay.portlet.documentlibrary.service.DLFolderLocalServiceUtil;
import com.liferay.portlet.documentlibrary.service.permission.DLFileEntryPermission;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Recupera solamente una copia legible que reproduce byte por byte el daño observado. */
final class RecuperacionJpegOrdenMedica {
    private static final Log LOG = LogFactoryUtil.getLog(RecuperacionJpegOrdenMedica.class);
    private static final Pattern ARCHIVO_RP = Pattern.compile(
            "^([1-9][0-9]{0,9}-(?:ORDEN-MEDICA-[0-9]{1,10}|[0-9]{1,2}))( \\([1-9][0-9]{0,8}\\))?\\.(jpe?g)$",
            Pattern.CASE_INSENSITIVE);

    static final class Copia {
        final byte[] contenido;
        final DLFileEntry fuente;
        final double version;

        Copia(byte[] contenido, DLFileEntry fuente, double version) {
            this.contenido = contenido;
            this.fuente = fuente;
            this.version = version;
        }
    }

    private final byte[] daniado;
    private final long maximo;
    private Copia encontrada;
    private boolean sinConfirmar;

    private RecuperacionJpegOrdenMedica(byte[] daniado) throws Exception {
        this.daniado = daniado;
        maximo = DocumentoLibraryComprasHelper.obtenerMaximoTamanoDocumento();
    }

    static Copia buscar(DLFileEntry actual, String nombreOriginal, byte[] daniado, PermissionChecker checker)
            throws Exception {
        if (actual == null || checker == null || daniado == null || daniado.length < 3
                || daniado[0] != (byte) 0xff || daniado[1] != (byte) 0xd8 || daniado[2] != (byte) 0xff
                || !DLFileEntryPermission.contains(checker, actual, ActionKeys.VIEW)) return null;

        RecuperacionJpegOrdenMedica busqueda = new RecuperacionJpegOrdenMedica(daniado);
        busqueda.revisarVersionesAnteriores(actual);
        Matcher referencia = ARCHIVO_RP.matcher(DocumentoLibraryComprasHelper.normalizarNombreArchivoSeguro(nombreOriginal));
        if (referencia.matches() && !busqueda.sinConfirmar) {
            DLFolder carpeta;
            try {
                carpeta = DLFolderLocalServiceUtil.getFolder(actual.getGroupId(),
                        WebKeysCompras.DOCUMENT_LIBRARY_PARENT_FOLDER_ID_COMPRAS, "ReclamosPrestacionales");
            } catch (NoSuchFolderException ausente) {
                carpeta = null;
            }
            if (carpeta != null && carpeta.getGroupId() == actual.getGroupId()
                    && carpeta.getCompanyId() == actual.getCompanyId()) {
                String titulo = referencia.group(1);
                String extension = "." + referencia.group(3).toLowerCase(Locale.ENGLISH);
                String sufijoDescarga = referencia.group(2);
                if (sufijoDescarga != null)
                    busqueda.revisarTitulo(actual, carpeta, titulo + sufijoDescarga, extension, checker);
                if (!busqueda.sinConfirmar) busqueda.revisarTitulo(actual, carpeta, titulo, extension, checker);
            }
        }
        if (busqueda.sinConfirmar || busqueda.encontrada == null) return null;
        Copia copia = busqueda.encontrada;
        LOG.info("Orden médica recuperada. DL=" + actual.getFileEntryId() + " v=" + actual.getVersion()
                + ", fuente DL=" + copia.fuente.getFileEntryId() + " v=" + copia.version);
        return copia;
    }

    private void revisarTitulo(DLFileEntry actual, DLFolder carpeta, String titulo, String extension,
            PermissionChecker checker) throws Exception {
        DynamicQuery consulta = DynamicQueryFactoryUtil.forClass(DLFileEntry.class, PortalClassLoaderUtil.getClassLoader());
        consulta.add(RestrictionsFactoryUtil.eq("folderId", Long.valueOf(carpeta.getFolderId())));
        consulta.add(RestrictionsFactoryUtil.eq("title", titulo));
        for (Object resultado : DLFileEntryLocalServiceUtil.dynamicQuery(consulta)) {
            DLFileEntry fuente = (DLFileEntry) resultado;
            if (fuente == null || fuente.getFileEntryId() == actual.getFileEntryId()
                    || fuente.getCompanyId() != actual.getCompanyId() || fuente.getGroupId() != actual.getGroupId()
                    || fuente.getFolderId() != carpeta.getFolderId() || !titulo.equals(fuente.getTitle())
                    || WebKeysCompras.isEmpty(fuente.getName())
                    || !fuente.getName().toLowerCase(Locale.ENGLISH).endsWith(extension)) continue;
            if (fuente.getFileEntryId() <= 0 || WebKeysCompras.isEmpty(fuente.getUuid())
                    || !DLFileEntryPermission.contains(checker, fuente, ActionKeys.VIEW)) {
                sinConfirmar = true;
                return;
            }
            if (tamanoPosible(fuente.getSize())) {
                considerar(fuente, fuente.getVersion(), DocumentoLibraryComprasHelper.leerContenidoDocumentLibrary(fuente));
            }
            if (!sinConfirmar) revisarVersionesAnteriores(fuente);
            if (sinConfirmar) return;
        }
    }

    private void revisarVersionesAnteriores(DLFileEntry entrada) throws Exception {
        List<DLFileVersion> versiones = DLFileVersionLocalServiceUtil.getFileVersions(entrada.getFolderId(), entrada.getName());
        for (DLFileVersion anterior : versiones) {
            if (anterior.getVersion() <= 0 || anterior.getVersion() >= entrada.getVersion()
                    || anterior.getCompanyId() != entrada.getCompanyId() || anterior.getGroupId() != entrada.getGroupId()
                    || anterior.getFolderId() != entrada.getFolderId() || !entrada.getName().equals(anterior.getName())
                    || !tamanoPosible(anterior.getSize())) continue;
            considerar(entrada, anterior.getVersion(), DocumentoLibraryComprasHelper.leerContenidoDocumentLibrary(
                    entrada, anterior.getVersion(), anterior.getSize()));
            if (sinConfirmar) return;
        }
    }

    private boolean tamanoPosible(int tamano) {
        return tamano > daniado.length && tamano <= maximo;
    }

    private void considerar(DLFileEntry fuente, double version, byte[] contenido) throws Exception {
        if (!CopiaIntegraOrdenMedica.esCopiaIntegraJpeg(daniado, contenido)) return;
        if (encontrada != null && !Arrays.equals(encontrada.contenido, contenido)) {
            sinConfirmar = true;
            return;
        }
        if (encontrada == null || fuente.getFileEntryId() < encontrada.fuente.getFileEntryId()
                || (fuente.getFileEntryId() == encontrada.fuente.getFileEntryId() && version > encontrada.version)) {
            encontrada = new Copia(contenido, fuente, version);
        }
    }
}
