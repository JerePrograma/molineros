package ar.com.ospim.compras.requerimientos.helper;

import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.documentos.DocumentoLibraryComprasHelper;
import com.liferay.portal.kernel.dao.orm.DynamicQuery;
import com.liferay.portal.kernel.dao.orm.DynamicQueryFactoryUtil;
import com.liferay.portal.kernel.dao.orm.RestrictionsFactoryUtil;
import com.liferay.portal.kernel.portlet.PortletClassLoaderUtil;
import com.liferay.portal.security.permission.ActionKeys;
import com.liferay.portal.theme.ThemeDisplay;
import com.liferay.portlet.documentlibrary.model.DLFileEntry;
import com.liferay.portlet.documentlibrary.model.DLFolder;
import com.liferay.portlet.documentlibrary.service.DLFolderLocalServiceUtil;
import com.liferay.portlet.documentlibrary.service.permission.DLFileEntryPermission;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Resuelve el titulo que Archivos del RP muestra al usuario y fija la version revisada. */
final class DocumentoOrdenExterna {
    private DocumentoOrdenExterna() {
    }

    /** Comprueba las partes del libro sin extraer archivos, con un limite de expansion en memoria. */
    private static void validarLibroXlsx(byte[] archivo) throws Exception {
        boolean workbook = false;
        boolean hoja = false;
        int entradas = 0;
        long leidos = 0L;
        byte[] buffer = new byte[8192];
        java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(archivo));
        try {
            java.util.zip.ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++entradas > 10000) {
                    throw new IllegalArgumentException("El XLSX excede las partes admitidas.");
                }
                int cantidad;
                while ((cantidad = zip.read(buffer)) != -1) {
                    leidos += cantidad;
                    if (leidos > 64L * 1024L * 1024L) {
                        throw new IllegalArgumentException("El libro descomprimido excede el limite de lectura.");
                    }
                }
                if ("xl/workbook.xml".equals(entry.getName()) && entry.getSize() > 0) {
                    workbook = true;
                }
                if (entry.getName().matches("xl/worksheets/[^/]+\\.xml") && entry.getSize() > 0) {
                    hoja = true;
                }
            }
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException("El archivo XLSX esta incompleto.", e);
        } finally {
            zip.close();
        }
        if (!workbook || !hoja) {
            throw new IllegalArgumentException("El adjunto XLSX no contiene un libro con hojas legibles.");
        }
    }

    static void verificar(ConciliacionOrdenExterna fila, ThemeDisplay tema, boolean aplicar) throws Exception {
        if (tema == null || tema.getPermissionChecker() == null || fila.original == null
                || !fila.original.matches(String.valueOf(fila.rp) + "-[0-9]{1,2}")) {
            throw new IllegalArgumentException("Informe el titulo del original que figura en Archivos de este RP.");
        }
        DLFolder carpeta = DLFolderLocalServiceUtil.getFolder(tema.getScopeGroupId(),
                WebKeysCompras.DOCUMENT_LIBRARY_PARENT_FOLDER_ID_COMPRAS, "ReclamosPrestacionales");
        DynamicQuery query = DynamicQueryFactoryUtil.forClass(DLFileEntry.class, PortletClassLoaderUtil.getClassLoader());
        query.add(RestrictionsFactoryUtil.eq("folderId", Long.valueOf(carpeta.getFolderId())));
        query.add(RestrictionsFactoryUtil.eq("title", fila.original));
        List documentos = DLFolderLocalServiceUtil.dynamicQuery(query, 0, 2);
        if (documentos == null || documentos.size() != 1) {
            throw new IllegalArgumentException("El titulo no identifica un solo archivo del RP.");
        }
        DLFileEntry archivo = (DLFileEntry) documentos.get(0);
        if (archivo.getCompanyId() != tema.getCompanyId() || archivo.getGroupId() != tema.getScopeGroupId()
                || archivo.getFolderId() != carpeta.getFolderId() || !fila.original.equals(archivo.getTitle())) {
            throw new IllegalArgumentException("El original no pertenece a este expediente.");
        }
        try {
            DLFileEntryPermission.check(tema.getPermissionChecker(), archivo.getFolderId(), archivo.getName(), ActionKeys.VIEW);
        } catch (com.liferay.portal.security.auth.PrincipalException e) {
            throw new IllegalArgumentException("El usuario no tiene permiso para abrir el original del RP.", e);
        }
        String descripcion = archivo.getDescription();
        java.util.regex.Matcher numero = Pattern.compile("(?i)\\b(?:OC|ORDEN DE COMPRA)(?: EXTERNA)?[\\s#:.\\-]*0*([0-9]+)")
                .matcher(descripcion == null ? "" : descripcion);
        fila.revisarDocumento = true;
        while (numero.find()) {
            if (!String.valueOf(fila.numero).equals(numero.group(1))) {
                throw new IllegalArgumentException("La descripcion del archivo indica otra OC. Seleccione el original correcto.");
            }
            fila.revisarDocumento = false;
        }
        byte[] bytes = DocumentoLibraryComprasHelper.leerContenidoDocumentLibrary(archivo);
        String nombre = archivo.getName().toLowerCase(Locale.ROOT);
        boolean pdf = nombre.endsWith(".pdf") && bytes.length >= 5 && bytes[0] == '%' && bytes[1] == 'P'
                && bytes[2] == 'D' && bytes[3] == 'F' && bytes[4] == '-';
        boolean xls = nombre.endsWith(".xls") && bytes.length >= 8 && bytes[0] == (byte) 0xd0
                && bytes[1] == (byte) 0xcf && bytes[2] == 0x11 && bytes[3] == (byte) 0xe0;
        boolean xlsx = nombre.endsWith(".xlsx") && bytes.length >= 4 && bytes[0] == 'P'
                && bytes[1] == 'K' && bytes[2] == 3 && bytes[3] == 4;
        if (pdf) {
            try {
                DocumentoLibraryComprasHelper.validarPdfParaCorreoAutorizacion(bytes, archivo.getTitle());
            } catch (Exception e) {
                throw new IllegalArgumentException("El PDF original no se puede leer. Revise el adjunto del RP.", e);
            }
        } else if (xls) {
            org.apache.poi.poifs.filesystem.POIFSFileSystem libro;
            try {
                libro = new org.apache.poi.poifs.filesystem.POIFSFileSystem(new java.io.ByteArrayInputStream(bytes));
            } catch (java.io.IOException e) {
                throw new IllegalArgumentException("El XLS original esta incompleto.", e);
            }
            if (!libro.getRoot().hasEntry("Workbook") && !libro.getRoot().hasEntry("Book")) {
                throw new IllegalArgumentException("El adjunto XLS no contiene un libro de calculo.");
            }
        } else if (xlsx) {
            validarLibroXlsx(bytes);
        } else {
            throw new IllegalArgumentException("El original debe ser una OC en PDF, XLS o XLSX legible.");
        }
        String sha = ConciliacionOrdenExterna.sha256(bytes);
        String version = String.valueOf(archivo.getVersion());
        if (aplicar && (fila.idOriginal != archivo.getFileEntryId() || !sha.equals(fila.huellaOriginal)
                || !version.equals(fila.versionOriginal))) {
            throw new IllegalArgumentException("El archivo original cambio desde la vista previa. Vuelva a consultar.");
        }
        fila.huellaOriginal = sha;
        fila.versionOriginal = version;
        fila.idOriginal = archivo.getFileEntryId();
        fila.carpetaOriginal = archivo.getFolderId();
        fila.nombreInternoOriginal = archivo.getName();
    }
}
