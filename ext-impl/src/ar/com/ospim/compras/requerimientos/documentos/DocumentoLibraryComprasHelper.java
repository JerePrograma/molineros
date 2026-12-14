package ar.com.ospim.compras.requerimientos.documentos;

import ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper;
import ar.com.ospim.compras.requerimientos.helper.EditarRequerimientoCompraHelper;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion;
import com.liferay.portal.theme.ThemeDisplay;

import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.util.PermissionUtil;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPedidoCotizacion;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;

import com.liferay.documentlibrary.service.DLLocalServiceUtil;
import com.lowagie.text.pdf.PdfReader;
import com.liferay.portlet.documentlibrary.NoSuchFileEntryException;
import com.liferay.portlet.documentlibrary.NoSuchFolderException;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.upload.UploadPortletRequest;
import com.liferay.portal.kernel.util.PropsUtil;
import com.liferay.portal.model.Permission;
import com.liferay.portal.model.Resource;
import com.liferay.portal.model.ResourceAction;
import com.liferay.portal.model.ResourceConstants;
import com.liferay.portal.model.Role;
import com.liferay.portal.security.permission.ActionKeys;
import com.liferay.portal.security.permission.PermissionChecker;
import com.liferay.portlet.documentlibrary.service.permission.DLFileEntryPermission;
import com.liferay.portal.service.PermissionLocalServiceUtil;
import com.liferay.portal.service.ResourceActionLocalServiceUtil;
import com.liferay.portal.service.ResourceLocalServiceUtil;
import com.liferay.portal.service.ResourcePermissionLocalServiceUtil;
import com.liferay.portal.service.RoleLocalServiceUtil;
import com.liferay.portal.util.PropsValues;
import com.liferay.portal.service.ServiceContext;
import com.liferay.portal.service.ServiceContextFactory;
import com.liferay.portlet.documentlibrary.model.DLFileEntry;
import com.liferay.portlet.documentlibrary.model.DLFolder;
import com.liferay.portlet.documentlibrary.service.DLFileEntryLocalServiceUtil;
import com.liferay.portlet.documentlibrary.service.DLFolderLocalServiceUtil;

import javax.portlet.ActionRequest;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.event.IIOReadWarningListener;
import javax.imageio.stream.MemoryCacheImageInputStream;

import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.sql.Date;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.pdfbox.pdmodel.PDDocument;
import org.pdfbox.util.PDFTextStripper;

public class DocumentoLibraryComprasHelper
        implements GestorOrdenMedicaDocumento {

    private static final Log _log =
            LogFactoryUtil.getLog(
                    DocumentoLibraryComprasHelper.class
            );

    public static final String TITULO_ORDEN_MEDICA =
            WebKeysCompras.TITULO_ORDEN_MEDICA;

    public static final String PARAM_ARCHIVO_ORDEN_MEDICA =
            "orden_medica";

    public static final String PARAM_FECHA_ORDEN_MEDICA =
            "fecha_orden_medica";

    private static final String DESCRIPCION_ORDEN_MEDICA =
            "Orden médica";

    private static final String CONTENT_TYPE_JPEG =
            "image/jpeg";

    private static final String CONTENT_TYPE_PNG =
            "image/png";

    public static final String TITULO_PEDIDO_COTIZACION =
            "Pedido de cotización";

    private static final String DESCRIPCION_PEDIDO_COTIZACION =
            "Pedido de cotización enviado al prestador";

    private static final java.util.regex.Pattern CIERRE_ORDEN_PDF = java.util.regex.Pattern.compile(
            "\\bstartxref[\\x00\\t\\n\\f\\r ]+[0-9]+[\\x00\\t\\n\\f\\r ]+%%EOF[\\x00\\t\\n\\f\\r ]*\\z");

    private static final String CONTENT_TYPE_PDF =
            "application/pdf";

    private final ServiceContext serviceContext;
    private final long groupId;
    private final long userId;

    public static void validarRelacionOrdenMedica(
            RequerimientoCompraPresupuesto ordenMedica,
            int idRequerimientoCompra) throws Exception {

        if (ordenMedica == null
                || ordenMedica.getIdRequerimiento() == null
                || ordenMedica.getIdRequerimiento().intValue()
                != idRequerimientoCompra
                || ordenMedica.getTipoDocumento() == null
                || ordenMedica.getTipoDocumento().intValue()
                != RequerimientoCompraPresupuesto
                .TIPO_DOCUMENTO_ORDEN_MEDICA
                || ordenMedica.getIdPrestador() != null
                || !ordenMedica.isActivo()
                || ordenMedica.getFechaDocumento() == null
                || WebKeysCompras.isEmpty(
                ordenMedica.getDlFileUuid()
        )
                || WebKeysCompras.isEmpty(
                ordenMedica.getNombreOriginal()
        )
                || !WebKeysCompras.esTituloOrdenMedica(
                ordenMedica.getTitulo()
        )) {

            throw new Exception(
                    "La asociación del adjunto activo es inconsistente."
            );
        }

        validarIdentidadAsociacionDocumento(
                ordenMedica
        );
    }

    /**
     * Regla genérica de identidad SQL -> Document Library reutilizable
     * tanto por Orden médica como por Presupuesto.
     */
    public static void validarIdentidadAsociacionDocumento(
            RequerimientoCompraPresupuesto documento)
            throws Exception {

        if (documento == null
                || documento.getDlGroupId() == null
                || documento.getDlGroupId().longValue() <= 0L
                || documento.getDlFolderId() == null
                || documento.getDlFolderId().longValue() <= 0L
                || documento.getDlFileEntryId() == null
                || documento.getDlFileEntryId().longValue() <= 0L
                || WebKeysCompras.isEmpty(
                documento.getNombrePersistido()
        )) {

            throw new Exception(
                    "La asociación del documento contiene "
                            + "una identidad de Document Library inválida."
            );
        }
    }

    public static boolean coincideIdentidadAsociacionDocumento(
            RequerimientoCompraPresupuesto documento,
            DLFileEntry entry) {

        if (documento == null
                || entry == null
                || documento.getDlGroupId() == null
                || documento.getDlFolderId() == null
                || documento.getDlFileEntryId() == null
                || WebKeysCompras.isEmpty(
                documento.getNombrePersistido()
        )) {

            return false;
        }

        boolean coincide =
                entry.getFileEntryId()
                        == documento.getDlFileEntryId().longValue()
                        && entry.getGroupId()
                        == documento.getDlGroupId().longValue()
                        && entry.getFolderId()
                        == documento.getDlFolderId().longValue()
                        && documento.getNombrePersistido().equals(
                        entry.getName()
                );

        String uuidPersistido =
                documento.getDlFileUuid();

        if (coincide
                && !WebKeysCompras.isEmpty(
                uuidPersistido
        )) {

            coincide =
                    uuidPersistido.equals(
                            entry.getUuid()
                    );
        }

        return coincide;
    }

    /**
     * Recupera la entrada de Document Library y comprueba toda la identidad
     * persistida de la Orden médica.
     *
     * El llamador puede validar el sitio y el acceso al registro antes de leer los bytes.
     */
    public static DLFileEntry obtenerEntradaOrdenMedicaValidada(
            RequerimientoCompraPresupuesto ordenMedica,
            int idRequerimientoCompra,
            long companyId) throws Exception {

        validarRelacionOrdenMedica(
                ordenMedica,
                idRequerimientoCompra
        );

        if (companyId <= 0L) {
            throw new Exception(
                    "No se pudo determinar la empresa "
                            + "del adjunto."
            );
        }

        DLFileEntry entry =
                DLFileEntryLocalServiceUtil.getDLFileEntry(
                        ordenMedica
                                .getDlFileEntryId()
                                .longValue()
                );

        validarIdentidadOrdenMedicaPersistida(
                ordenMedica,
                entry,
                companyId
        );

        return entry;
    }

    /**
     * ABM_COMPRAS puede consultar los documentos validados por Compras.
     * Concede solamente VIEW sobre la entrada individual y conserva las
     * otras acciones que el rol ya tuviera sobre ese documento.
     */
    public static void asegurarPermisoVistaAbm(
            DLFileEntry entry) throws Exception {

        asegurarPermisosAbm(entry, false);
    }

    /* Comparativa: VIEW para consulta; UPDATE solo para ABM. */
    private static void asegurarPermisosAbm(
            DLFileEntry entry, boolean permitirUpdate) throws Exception {

        if (entry == null
                || entry.getCompanyId() <= 0L
                || entry.getFileEntryId() <= 0L) {

            throw new Exception(
                    "No se puede autorizar un adjunto sin identidad DL."
            );
        }

        String rolAbmCompras = ConfiguracionComprasHelper.getRolAbmCompras();

        List<Role> roles = RoleLocalServiceUtil.getRoles(entry.getCompanyId());
        if (roles == null) {
            throw new Exception(
                    "No se pudieron determinar los roles de la empresa.");
        }
        List<Long> rolesAbm = new ArrayList<Long>();
        List<Long> rolesLecturaComparativa = new ArrayList<Long>();
        String rolViewCompras = null;
        String rolCotizarCompras = null;
        String rolAutorizarCompras = null;
        if (permitirUpdate) {
            rolViewCompras = ConfiguracionComprasHelper.getRolViewCompras();
            rolCotizarCompras = ConfiguracionComprasHelper.getRolCotizarCompras();
            rolAutorizarCompras = ConfiguracionComprasHelper.getRolAutorizarCompras();
        }
        for (int i = 0; i < roles.size(); i++) {
            Role candidato = roles.get(i);
            if (candidato != null && PermissionUtil.rolesEquivalentes(
                    rolAbmCompras, candidato.getName())) {
                Long roleId = Long.valueOf(candidato.getRoleId());
                if (!rolesAbm.contains(roleId)) {
                    rolesAbm.add(roleId);
                }
            } else if (permitirUpdate && candidato != null
                    && (PermissionUtil.rolesEquivalentes(
                            rolViewCompras, candidato.getName())
                        || PermissionUtil.rolesEquivalentes(
                            rolCotizarCompras, candidato.getName())
                        || PermissionUtil.rolesEquivalentes(
                            rolAutorizarCompras, candidato.getName()))) {
                Long roleId = Long.valueOf(candidato.getRoleId());
                if (!rolesLecturaComparativa.contains(roleId)) {
                    rolesLecturaComparativa.add(roleId);
                }
            }
        }
        if (rolesAbm.isEmpty()) {
            // Sin un rol equivalente, la descarga mantiene su check DL.
            _log.warn("No se agregan permisos de documento de Compras: rol "
                    + rolAbmCompras
                    + " no configurado. companyId=" + entry.getCompanyId()
                    + ", fileEntryId=" + entry.getFileEntryId());
            return;
        }
        List<Long> rolesDocumento = new ArrayList<Long>();
        rolesDocumento.addAll(rolesAbm);
        rolesDocumento.addAll(rolesLecturaComparativa);
        for (int indiceRol = 0; indiceRol < rolesDocumento.size(); indiceRol++) {
            long roleId = rolesDocumento.get(indiceRol).longValue();
            String nombreRecurso = DLFileEntry.class.getName();
            String primKey = String.valueOf(entry.getFileEntryId());
            int scope = ResourceConstants.SCOPE_INDIVIDUAL;
            int algoritmo = PropsValues.PERMISSIONS_USER_CHECK_ALGORITHM;
            List<String> acciones = new ArrayList<String>();
            long resourceId = 0L;

            if (algoritmo == 6) {
                List<ResourceAction> recursosAccion =
                        ResourceActionLocalServiceUtil
                                .getResourceActions(nombreRecurso);
                List<String> disponibles = new ArrayList<String>();
                for (int i = 0; recursosAccion != null
                        && i < recursosAccion.size(); i++) {

                    ResourceAction accion = recursosAccion.get(i);
                    if (accion != null && accion.getActionId() != null) {
                        disponibles.add(accion.getActionId());
                    }
                }
                if (disponibles.isEmpty()) {
                    throw new Exception(
                            "No se pudieron determinar las acciones de DL."
                    );
                }
                List<String> concedidas =
                        ResourcePermissionLocalServiceUtil
                                .getAvailableResourcePermissionActionIds(
                                        entry.getCompanyId(),
                                        nombreRecurso,
                                        scope,
                                        primKey,
                                        roleId,
                                        disponibles
                                );
                if (concedidas == null) {
                    throw new Exception(
                            "No se pudieron determinar los permisos de DL."
                    );
                }
                acciones.addAll(concedidas);
            } else if (algoritmo >= 1 && algoritmo <= 5) {
                Resource recurso = ResourceLocalServiceUtil.getResource(
                        entry.getCompanyId(),
                        nombreRecurso,
                        scope,
                        primKey
                );
                resourceId = recurso.getResourceId();
                List<Permission> permisos =
                        PermissionLocalServiceUtil.getRolePermissions(
                                roleId,
                                resourceId
                        );
                for (int i = 0; permisos != null && i < permisos.size(); i++) {
                    Permission permiso = permisos.get(i);
                    if (permiso != null && permiso.getActionId() != null
                            && !acciones.contains(permiso.getActionId())) {

                        acciones.add(permiso.getActionId());
                    }
                }
            } else {
                throw new Exception(
                        "Algoritmo de permisos de Liferay no soportado."
                );
            }

            boolean cambio = false;
            if (!acciones.contains(ActionKeys.VIEW)) {
                acciones.add(ActionKeys.VIEW);
                cambio = true;
            }
            if (permitirUpdate && rolesAbm.contains(Long.valueOf(roleId))
                    && !acciones.contains(ActionKeys.UPDATE)) {
                acciones.add(ActionKeys.UPDATE);
                cambio = true;
            }
            if (!cambio) {
                continue;
            }
            String[] accionesActualizadas =
                    acciones.toArray(new String[acciones.size()]);
            if (algoritmo == 6) {
                ResourcePermissionLocalServiceUtil.setResourcePermissions(
                        entry.getCompanyId(),
                        nombreRecurso,
                        scope,
                        primKey,
                        roleId,
                        accionesActualizadas
                );
            } else {
                PermissionLocalServiceUtil.setRolePermissions(
                        roleId,
                        accionesActualizadas,
                        resourceId
                );
            }
        }
    }

    public static void validarIdentidadOrdenMedicaPersistida(
            RequerimientoCompraPresupuesto ordenMedica,
            DLFileEntry entry,
            long companyId) throws Exception {

        validarIdentidadAsociacionDocumento(
                ordenMedica
        );

        boolean coincide =
                entry != null
                        && entry.getCompanyId() == companyId
                        && coincideIdentidadAsociacionDocumento(
                        ordenMedica,
                        entry
                );

        if (!coincide) {
            throw new Exception(
                    "El adjunto no coincide con "
                            + "su identidad en Document Library."
            );
        }
    }

    /**
     * Lee el contenido binario de una Orden médica ya autorizada.
     *
     * IMPORTANTE:
     *
     * No utilizar DLFileEntryLocalServiceUtil.getFileAsStream(...)
     * en esta frontera.
     *
     * En Liferay legacy esa llamada actualiza DLFileRank y readCount antes
     * de recuperar el archivo. El update de DLFileRank depende de Counter
     * y puede impedir la lectura de un archivo válido por un fallo ajeno
     * al almacenamiento del documento.
     *
     * El llamador debe verificar el acceso funcional al registro y validar
     * la identidad y el sitio de la entrada antes de invocar este método.
     */
    public static OrdenMedicaContenido leerOrdenMedicaValidada(
            DLFileEntry entry,
            String nombreOriginal) throws Exception {

        return leerOrdenMedicaValidada(entry, nombreOriginal,
                com.liferay.portal.security.permission.PermissionThreadLocal.getPermissionChecker());
    }

    public static OrdenMedicaContenido leerOrdenMedicaValidada(DLFileEntry entry, String nombreOriginal,
            PermissionChecker checker) throws Exception {
        byte[] contenido = leerContenidoDocumentLibrary(entry);
        String contentType;
        try {
            contentType = validarContenidoOrdenMedica(contenido, nombreOriginal);
        } catch (Exception formato) {
            throw new OrdenMedicaIlegibleException("El formato del archivo de la orden médica no es válido.", formato);
        }
        RecuperacionJpegOrdenMedica.Copia copia = null;
        if (CONTENT_TYPE_JPEG.equals(contentType)) {
            try {
                validarImagenParaCorreoAutorizacion(contenido, nombreOriginal, contentType);
            } catch (OrdenMedicaIlegibleException invalida) {
                if (checker != null) copia = RecuperacionJpegOrdenMedica.buscar(entry, nombreOriginal, contenido, checker);
                if (copia == null) throw invalida;
                contenido = copia.contenido;
            }
        }
        return new OrdenMedicaContenido(contenido, nombreOriginal, contentType, copia);
    }

    /**
     * Fuente única de validación del contenido persistido de una Orden médica.
     */
    public static String validarContenidoOrdenMedica(
            byte[] contenido,
            String nombreOriginal) throws Exception {

        if (contenido == null
                || contenido.length == 0) {

            throw new Exception(
                    "El adjunto persistido está vacío."
            );
        }

        validarNombreOriginalOrdenMedicaPersistido(
                nombreOriginal
        );

        String extension =
                obtenerExtensionSeguraDocumento(
                        nombreOriginal
                );

        if (!esExtensionOrdenMedicaSegura(
                extension
        )) {

            throw new Exception(
                    "El adjunto persistido "
                            + "no es JPG, JPEG, PNG ni PDF."
            );
        }

        String contentTypeEsperado =
                ".pdf".equals(extension)
                        ? CONTENT_TYPE_PDF
                        : (".png".equals(extension)
                                ? CONTENT_TYPE_PNG
                                : CONTENT_TYPE_JPEG);

        /*
         * La firma binaria es la fuente autoritativa.
         * No depender de MimeTypesUtil para aceptar/rechazar
         * un documento ya validado por contenido.
         */
        validarFirmaImagen(
                contenido,
                contentTypeEsperado
        );

        return contentTypeEsperado;
    }

    /** Validacion estructural del PDF adjuntado al correo, sin alterar el original. */
    public static void validarPdfParaCorreoAutorizacion(
            byte[] contenido, String nombre) throws Exception {
        validarPdfParaCorreoAutorizacion(contenido, nombre, false);
    }

    public static void validarPdfParaCorreoAutorizacion(
            byte[] contenido, String nombre, boolean ordenMedicaOriginal) throws Exception {
        if (contenido == null || contenido.length < 5) {
            throw new Exception("El PDF " + nombre + " esta vacio o incompleto.");
        }
        int inicio = Math.max(0, contenido.length - 1024);
        String cierre = new String(contenido, inicio, contenido.length - inicio, "ISO-8859-1");
        if (ordenMedicaOriginal) {
            // Se adjunta el original de DL. Inspeccionar el cierre no requiere descifrar sus paginas.
            validarFirmaImagen(contenido, CONTENT_TYPE_PDF);
            if (!CIERRE_ORDEN_PDF.matcher(cierre).find()) {
                throw new Exception("El PDF " + nombre + " esta incompleto: cierre de archivo invalido.");
            }
            return;
        }
        if (cierre.lastIndexOf("%%EOF") < 0) {
            throw new Exception("El PDF " + nombre + " esta incompleto: falta su cierre.");
        }
        PdfReader lector = null;
        try {
            lector = new PdfReader(contenido);
            // PdfReader abre sin clave solo documentos de lectura publica.
            // Las restricciones de edicion no impiden adjuntar el original; no se reescribe.
            if (lector.isRebuilt()) {
                throw new Exception("El PDF " + nombre + " requiere reparar su estructura.");
            }
            if (lector.getNumberOfPages() <= 0) {
                throw new Exception("El PDF " + nombre + " no contiene paginas.");
            }
            for (int pagina = 1; pagina <= lector.getNumberOfPages(); pagina++) {
                if (lector.getPageN(pagina) == null) {
                    throw new Exception("El PDF " + nombre + " contiene una pagina invalida.");
                }
                // Leer tambien los streams evita aceptar un arbol de paginas sin contenido recuperable.
                lector.getPageContent(pagina);
            }
        } catch (LinkageError e) {
            throw new Exception("El servidor no puede validar el PDF " + nombre
                    + " por una dependencia PDF ausente o incompatible.", e);
        } catch (java.io.IOException e) {
            throw new Exception("El PDF " + nombre + " no tiene una estructura valida o esta protegido.", e);
        } finally {
            if (lector != null) lector.close();
        }
    }
    public static final class OrdenMedicaIlegibleException extends Exception {
        private static final long serialVersionUID = 1L;

        private OrdenMedicaIlegibleException(String mensaje, Throwable causa) {
            super(mensaje, causa);
        }
    }

    /** Valida la imagen de la orden tanto al cargarla como al adjuntarla al aviso. */
    public static void validarImagenParaCorreoAutorizacion(
            byte[] contenido, String nombre, String tipo) throws Exception {
        if (!CONTENT_TYPE_PNG.equals(tipo) && !CONTENT_TYPE_JPEG.equals(tipo)) {
            throw new Exception("La imagen " + nombre + " no es PNG ni JPEG.");
        }
        if (contenido == null || contenido.length == 0) {
            throw new Exception("La imagen " + nombre + " esta vacia o incompleta.");
        }
        validarFirmaImagen(contenido, tipo);
        if (CONTENT_TYPE_PNG.equals(tipo)) {
            byte[] cierre = {0, 0, 0, 0, 'I', 'E', 'N', 'D', (byte) 0xAE, 0x42, 0x60, (byte) 0x82};
            for (int i = 0; i < cierre.length; i++) {
                if (contenido.length < cierre.length || contenido[contenido.length - cierre.length + i] != cierre[i]) {
                    throw new Exception("La imagen " + nombre + " esta incompleta: falta su cierre.");
                }
            }
        }
        MemoryCacheImageInputStream entrada = new MemoryCacheImageInputStream(new ByteArrayInputStream(contenido));
        ImageReader lector = null;
        BufferedImage imagen = null;
        try {
            Iterator<ImageReader> lectores = ImageIO.getImageReaders(entrada);
            if (!lectores.hasNext()) throw new OrdenMedicaIlegibleException("La imagen " + nombre + " no tiene un formato decodificable.", null);
            lector = lectores.next();
            final boolean[] advertencia = new boolean[] {false};
            lector.addIIOReadWarningListener(new IIOReadWarningListener() {
                public void warningOccurred(ImageReader origen, String mensaje) { advertencia[0] = true; }
            });
            lector.setInput(entrada, false, false);
            int ancho = lector.getWidth(0);
            int alto = lector.getHeight(0);
            if (ancho <= 0 || alto <= 0) throw new OrdenMedicaIlegibleException("La imagen " + nombre + " no tiene dimensiones validas.", null);
            long pixeles = (long) ancho * (long) alto;
            // Hasta ocho bytes por pixel PNG de 16 bits, con reserva equivalente para el decoder.
            if (pixeles > memoriaDisponibleParaImagen() / 16L) {
                throw new Exception("No hay memoria suficiente para validar la imagen " + nombre + " con sus dimensiones actuales.");
            }
            imagen = lector.read(0);
            if (imagen == null || imagen.getWidth() != ancho || imagen.getHeight() != alto || advertencia[0]) {
                throw new OrdenMedicaIlegibleException("La imagen " + nombre + " contiene datos incompletos o inconsistentes.", null);
            }
            if (CONTENT_TYPE_JPEG.equals(tipo)) {
                // El lector JPEG del JDK queda tras el EOI de la imagen principal, incluso con miniaturas.
                long finImagen = entrada.getStreamPosition();
                if (finImagen < 2 || finImagen > contenido.length
                        || contenido[(int) finImagen - 2] != (byte) 0xFF
                        || contenido[(int) finImagen - 1] != (byte) 0xD9) {
                    throw new OrdenMedicaIlegibleException("La imagen " + nombre + " esta incompleta: falta su cierre.", null);
                }
                if (finImagen < contenido.length && !tieneMetadatosSefCompletos(contenido, (int) finImagen)) {
                    throw new Exception("La imagen " + nombre + " contiene datos adicionales no reconocidos. "
                            + "Exporte una copia como JPG o PNG y vuelva a cargarla.");
                }
            }
        } catch (java.io.IOException e) {
            throw new OrdenMedicaIlegibleException("La imagen " + nombre + " no puede decodificarse completamente.", e);
        } finally {
            if (imagen != null) imagen.flush();
            if (lector != null) lector.dispose();
            try { entrada.close(); }
            catch (java.io.IOException e) { _log.warn("No se pudo cerrar el lector de imagen del correo.", e); }
        }
    }

    private static long memoriaDisponibleParaImagen() {
        Runtime memoria = Runtime.getRuntime();
        return memoria.maxMemory() - memoria.totalMemory() + memoria.freeMemory();
    }

    /** Samsung Extended Format: los bloques de datos siguen al JPEG y terminan en un directorio. */
    private static boolean tieneMetadatosSefCompletos(byte[] contenido, int finImagen)
            throws java.io.UnsupportedEncodingException {
        int finDirectorio = contenido.length - 8;
        if (finDirectorio - finImagen < 24
                || !"SEFT".equals(new String(contenido, finDirectorio + 4, 4, "US-ASCII"))) {
            return false;
        }
        ByteBuffer datos = ByteBuffer.wrap(contenido).order(ByteOrder.LITTLE_ENDIAN);
        int largoDirectorio = datos.getInt(finDirectorio);
        if (largoDirectorio < 24 || largoDirectorio > finDirectorio - finImagen) return false;
        int directorio = finDirectorio - largoDirectorio;
        int cantidad = datos.getInt(directorio + 8);
        if (!"SEFH".equals(new String(contenido, directorio, 4, "US-ASCII"))
                || largoDirectorio != 12L + 12L * cantidad) return false;

        int bloque = finImagen;
        for (int entrada = directorio + 12; entrada < finDirectorio; entrada += 12) {
            int distancia = datos.getInt(entrada + 4);
            int largo = datos.getInt(entrada + 8);
            if (distancia != directorio - bloque || largo < 9 || largo > distancia) return false;
            int largoNombre = datos.getInt(bloque + 4);
            if (datos.getInt(entrada) != datos.getInt(bloque)
                    || largoNombre <= 0 || largoNombre > largo - 8) return false;
            bloque += largo;
        }
        return bloque == directorio;
    }

    public static DocumentoLibraryComprasHelper crear(
            ActionRequest actionRequest) throws Exception {

        if (actionRequest == null) {
            throw new Exception(
                    "No se pudo preparar la carga del adjunto."
            );
        }

        ServiceContext serviceContext =
                ServiceContextFactory.getInstance(
                        DLFileEntry.class.getName(),
                        actionRequest
                );

        return new DocumentoLibraryComprasHelper(
                serviceContext
        );
    }

    protected DocumentoLibraryComprasHelper(
            ServiceContext serviceContext) throws Exception {

        if (serviceContext == null) {
            throw new Exception(
                    "No se pudo preparar el contexto de Document Library."
            );
        }

        this.serviceContext =
                serviceContext;

        this.groupId =
                serviceContext.getScopeGroupId();

        this.userId =
                serviceContext.getUserId();

        validarContextoDocumentLibrary(
                groupId,
                userId
        );
    }

    public DocumentoComprasCreado crearOrdenMedica(
            int idRequerimientoCompra,
            OrdenMedicaValidada ordenMedica)
            throws Exception {

        if (idRequerimientoCompra <= 0) {
            throw new Exception(
                    "El requerimiento de compra no es válido."
            );
        }

        byte[] contenidoValidado = validarOrdenMedicaPreparada(
                ordenMedica
        );

        DLFolder folder =
                obtenerOCrearFolderCompras();

        String identificador =
                UUID.randomUUID()
                        .toString()
                        .replace("-", "");

        String nombrePersistido =
                construirNombreOrdenMedica(
                        idRequerimientoCompra,
                        identificador,
                        ordenMedica.getExtension()
                );

        String tituloPersistido =
                construirTituloOrdenMedica(
                        idRequerimientoCompra,
                        identificador
                );

        DLFileEntry entry = DLFileEntryLocalServiceUtil.addFileEntry(
                userId, folder.getFolderId(), nombrePersistido, tituloPersistido,
                DESCRIPCION_ORDEN_MEDICA, "", contenidoValidado, serviceContext);

        try {
            if (entry == null
                    || entry.getFileEntryId() <= 0L) {

                throw new Exception(
                        "Document Library no devolvió "
                                + "un adjunto válido."
                );
            }

            DocumentoComprasCreado documento =
                    new DocumentoComprasCreado(
                            entry.getGroupId(),
                            entry.getFolderId(),
                            entry.getFileEntryId(),
                            entry.getUuid(),
                            entry.getName(),
                            entry.getTitle()
                    );

            validarIdentidadDocumento(
                    documento
            );

            if (!coincideIdentidad(
                    documento,
                    entry
            )
                    || !tituloPersistido.equals(
                    entry.getTitle()
            )) {

                throw new Exception(
                        "El adjunto creado no conserva "
                                + "la identidad requerida."
                );
            }

            asegurarPermisoVistaAbm(entry);
            return documento;

        } catch (Exception postAddError) {
            if (entry != null
                    && entry.getFileEntryId() > 0L) {

                try {
                    DLFileEntryLocalServiceUtil
                            .deleteFileEntry(
                                    entry
                            );

                } catch (Exception cleanupError) {
                    _log.error(
                            "Falló la compensación de un adjunto "
                                    + "creado pero no validado. fileEntryId="
                                    + entry.getFileEntryId()
                                    + ", folderId="
                                    + entry.getFolderId()
                                    + ", nombre="
                                    + entry.getName(),
                            cleanupError
                    );
                }
            }

            throw postAddError;
        }
    }

    public void eliminarDocumento(
            DocumentoComprasCreado documento)
            throws Exception {

        validarIdentidadDocumento(
                documento
        );

        DLFileEntry entry =
                DLFileEntryLocalServiceUtil.getDLFileEntry(
                        documento.getFileEntryId()
                );

        if (!coincideIdentidad(
                documento,
                entry
        )) {

            throw new Exception(
                    "El documento a compensar no coincide "
                            + "con la identidad persistida."
            );
        }

        DLFileEntryLocalServiceUtil.deleteFileEntry(
                entry
        );
    }

    public void validarIdentidadDocumento(
            DocumentoComprasCreado documento)
            throws Exception {

        if (documento == null
                || documento.getGroupId() <= 0L
                || documento.getFolderId() <= 0L
                || documento.getFileEntryId() <= 0L
                || WebKeysCompras.isEmpty(
                documento.getNombrePersistido()
        )
                || WebKeysCompras.isEmpty(
                documento.getTitulo()
        )) {

            throw new Exception(
                    "La identidad del documento de Compras no es válida."
            );
        }
    }

    public boolean coincideIdentidad(
            DocumentoComprasCreado documento,
            DLFileEntry entry) {

        if (documento == null
                || entry == null) {

            return false;
        }

        boolean coincide =
                entry.getFileEntryId()
                        == documento.getFileEntryId()
                        && entry.getGroupId()
                        == documento.getGroupId()
                        && entry.getFolderId()
                        == documento.getFolderId()
                        && documento.getNombrePersistido().equals(
                        entry.getName()
                );

        return coincide
                && (
                WebKeysCompras.isEmpty(
                        documento.getUuid()
                )
                        || documento.getUuid().equals(
                        entry.getUuid()
                )
        );
    }

    public String construirTituloOrdenMedica(
            int idRequerimientoCompra,
            String identificador)
            throws Exception {

        if (idRequerimientoCompra <= 0
                || WebKeysCompras.isEmpty(
                identificador
        )
                || !identificador.matches(
                "^[A-Za-z0-9]+$"
        )) {

            throw new Exception(
                    "No se pudo construir el título persistido "
                            + "del adjunto."
            );
        }

        return TITULO_ORDEN_MEDICA
                + " "
                + idRequerimientoCompra
                + " "
                + identificador;
    }

    public String construirNombreOrdenMedica(
            int idRequerimientoCompra,
            String identificador,
            String extension)
            throws Exception {

        if (idRequerimientoCompra <= 0
                || WebKeysCompras.isEmpty(
                identificador
        )
                || !identificador.matches(
                "^[A-Za-z0-9]+$"
        )
                || !esExtensionOrdenMedica(
                extension
        )) {

            throw new Exception(
                    "No se pudo construir el nombre persistido "
                            + "del adjunto."
            );
        }

        return "ORDEN-MEDICA-COMPRA-"
                + idRequerimientoCompra
                + "-"
                + identificador
                + extension;
    }

    /**
     * Primitiva documental común.
     */
    public static String normalizarNombreArchivoSeguro(
            String filename) {

        if (filename == null) {
            return "";
        }

        String nombre =
                filename.trim();

        if (WebKeysCompras.isEmpty(
                nombre
        )
                || ".".equals(nombre)
                || "..".equals(nombre)
                || nombre.indexOf("..") >= 0
                || nombre.indexOf('/') >= 0
                || nombre.indexOf('\\') >= 0
                || nombre.matches(
                ".*\\p{Cntrl}.*"
        )) {

            return "";
        }

        return nombre;
    }

    public String obtenerNombreArchivo(
            String filename) {

        return normalizarNombreArchivoSeguro(
                filename
        );
    }

    /**
     * Primitiva documental común.
     */
    public static String obtenerExtensionSeguraDocumento(
            String nombreOriginal) {

        if (WebKeysCompras.isEmpty(
                nombreOriginal
        )) {

            return "";
        }

        int posicionExtension =
                nombreOriginal.lastIndexOf('.');

        if (posicionExtension < 0
                || posicionExtension
                >= nombreOriginal.length() - 1) {

            return "";
        }

        String extension =
                nombreOriginal.substring(
                        posicionExtension
                );

        if (extension.length()
                > ConfiguracionComprasHelper.getMaxExtensionDocumento()
                || !extension.matches(
                "^\\.[A-Za-z0-9]+$"
        )) {

            return "";
        }

        return extension.toLowerCase(
                Locale.ENGLISH
        );
    }

    public String obtenerExtensionSegura(
            String nombreOriginal) {

        return obtenerExtensionSeguraDocumento(
                nombreOriginal
        );
    }

    private static boolean esExtensionOrdenMedicaSegura(
            String extension) {

        return ".jpg".equals(extension)
                || ".jpeg".equals(extension)
                || ".png".equals(extension)
                || ".pdf".equals(extension);
    }

    public boolean esExtensionOrdenMedica(
            String extension) {

        return esExtensionOrdenMedicaSegura(
                extension
        );
    }

    /**
     * Primitiva documental común.
     */
    public static long obtenerMaximoTamanoDocumento()
            throws Exception {

        String valor =
                PropsUtil.get(
                        "dl.file.max.size"
                );

        if (WebKeysCompras.isEmpty(
                valor
        )) {

            return Long.MAX_VALUE;
        }

        try {
            long maximo =
                    Long.parseLong(
                            valor.trim()
                    );

            return maximo > 0L
                    ? maximo
                    : Long.MAX_VALUE;

        } catch (NumberFormatException e) {
            throw new Exception(
                    "La configuración dl.file.max.size no es válida.",
                    e
            );
        }
    }

    public long obtenerMaximoTamanoArchivo()
            throws Exception {

        return obtenerMaximoTamanoDocumento();
    }

    protected Date parseFechaDocumento(
            String value) throws Exception {

        String fecha =
                value != null
                        ? value.trim()
                        : "";

        if (WebKeysCompras.isEmpty(
                fecha
        )) {

            throw new Exception(
                    "Fecha del adjunto: "
                            + "debe informar una fecha."
            );
        }

        SimpleDateFormat formato =
                new SimpleDateFormat(
                        "yyyy-MM-dd"
                );

        formato.setLenient(
                false
        );

        ParsePosition posicion =
                new ParsePosition(
                        0
                );

        java.util.Date parsed =
                formato.parse(
                        fecha,
                        posicion
                );

        if (parsed == null
                || posicion.getIndex()
                != fecha.length()) {

            throw new Exception(
                    "Fecha del adjunto: "
                            + "el formato no es válido."
            );
        }

        if (parsed.after(new java.util.Date())) {
            throw new Exception(
                    "Fecha del adjunto: "
                            + "no puede ser posterior al día de hoy."
            );
        }

        return new Date(
                parsed.getTime()
        );
    }

    protected void validarFirmaImagen(
            File archivo,
            String contentTypeEsperado)
            throws Exception {

        InputStream input =
                null;

        try {
            input =
                    new FileInputStream(
                            archivo
                    );

            byte[] firma =
                    new byte[8];

            int leidos =
                    0;

            while (leidos < firma.length) {
                int cantidad =
                        input.read(
                                firma,
                                leidos,
                                firma.length - leidos
                        );

                if (cantidad < 0) {
                    break;
                }

                leidos +=
                        cantidad;
            }

            validarFirmaImagen(
                    firma,
                    leidos,
                    contentTypeEsperado
            );

        } finally {
            if (input != null) {
                try {
                    input.close();

                } catch (Exception closeError) {
                    if (_log.isDebugEnabled()) {
                        _log.debug(
                                "No se pudo cerrar la lectura "
                                        + "de la firma de imagen.",
                                closeError
                        );
                    }
                }
            }
        }
    }

    private static void validarFirmaImagen(
            byte[] contenido,
            String contentTypeEsperado)
            throws Exception {

        validarFirmaImagen(
                contenido,
                contenido != null
                        ? contenido.length
                        : 0,
                contentTypeEsperado
        );
    }

    private static void validarFirmaImagen(
            byte[] firma,
            int leidos,
            String contentTypeEsperado)
            throws Exception {

        boolean valida = false;

        if (CONTENT_TYPE_PNG.equals(contentTypeEsperado)) {

            valida =
                    firma != null
                            && leidos >= 8
                            && (firma[0] & 0xFF) == 0x89
                            && firma[1] == 0x50
                            && firma[2] == 0x4E
                            && firma[3] == 0x47
                            && firma[4] == 0x0D
                            && firma[5] == 0x0A
                            && firma[6] == 0x1A
                            && firma[7] == 0x0A;

        } else if (CONTENT_TYPE_JPEG.equals(contentTypeEsperado)) {

            valida =
                    firma != null
                            && leidos >= 3
                            && (firma[0] & 0xFF) == 0xFF
                            && (firma[1] & 0xFF) == 0xD8
                            && (firma[2] & 0xFF) == 0xFF;

        } else if (CONTENT_TYPE_PDF.equals(contentTypeEsperado)) {

            valida =
                    firma != null
                            && leidos >= 5
                            && firma[0] == '%'
                            && firma[1] == 'P'
                            && firma[2] == 'D'
                            && firma[3] == 'F'
                            && firma[4] == '-';
        }

        if (!valida) {
            throw new Exception(
                    "Adjunto: el contenido no coincide "
                            + "con el formato JPG, JPEG, PNG o PDF informado."
            );
        }
    }

    private static void validarContentTypeCompatible(
            String origen,
            String contentType,
            String esperado)
            throws Exception {

        if (WebKeysCompras.isEmpty(contentType)
                || "application/octet-stream".equals(contentType)) {

            throw new Exception(
                    "Adjunto: el tipo MIME "
                            + origen
                            + " no identifica un archivo JPG, JPEG, PNG o PDF."
            );
        }

        if (!esperado.equals(contentType)) {
            throw new Exception(
                    "Adjunto: el tipo MIME "
                            + origen
                            + " no coincide con la extensión del archivo."
            );
        }
    }

    private static String normalizarContentType(
            String value) {

        if (value == null) {
            return "";
        }

        String contentType =
                value.trim().toLowerCase(Locale.ENGLISH);

        int separador =
                contentType.indexOf(';');

        if (separador >= 0) {
            contentType =
                    contentType.substring(0, separador).trim();
        }

        if ("image/jpg".equals(contentType)
                || "image/pjpeg".equals(contentType)) {

            return CONTENT_TYPE_JPEG;
        }

        if ("image/x-png".equals(contentType)) {
            return CONTENT_TYPE_PNG;
        }

        return contentType;
    }

    private static void validarNombreOriginalOrdenMedicaPersistido(
            String nombreOriginal)
            throws Exception {

        if (WebKeysCompras.isEmpty(
                nombreOriginal
        )
                || nombreOriginal.length() > 255
                || !nombreOriginal.equals(
                nombreOriginal.trim()
        )
                || WebKeysCompras.isEmpty(
                normalizarNombreArchivoSeguro(
                        nombreOriginal
                )
        )) {

            throw new Exception(
                    "El nombre original del adjunto es inválido."
            );
        }
    }

    private byte[] validarOrdenMedicaPreparada(
            OrdenMedicaValidada ordenMedica)
            throws Exception {

        if (ordenMedica == null
                || ordenMedica.getArchivo() == null
                || !ordenMedica.getArchivo().exists()
                || ordenMedica.getArchivo().length() <= 0L
                || WebKeysCompras.isEmpty(
                ordenMedica.getNombreOriginal()
        )
                || !esExtensionOrdenMedica(
                ordenMedica.getExtension()
        )
                || ordenMedica.getFechaDocumento() == null
                || !(
                CONTENT_TYPE_JPEG.equals(ordenMedica.getContentType())
                        || CONTENT_TYPE_PNG.equals(ordenMedica.getContentType())
                        || CONTENT_TYPE_PDF.equals(ordenMedica.getContentType())
        )) {

            throw new Exception(
                    "El adjunto validado no contiene "
                            + "todos los datos requeridos."
            );
        }

        String nombreOriginal =
                obtenerNombreArchivo(
                        ordenMedica.getNombreOriginal()
                );

        if (WebKeysCompras.isEmpty(
                nombreOriginal
        )
                || nombreOriginal.length()
                > ConfiguracionComprasHelper.getMaxTituloDocumento()) {

            throw new Exception(
                    "El adjunto validado tiene "
                            + "un nombre de archivo inválido."
            );
        }

        String extensionNombre =
                obtenerExtensionSegura(
                        nombreOriginal
                );

        if (!ordenMedica.getExtension().equals(
                extensionNombre
        )) {

            throw new Exception(
                    "La extensión del adjunto "
                            + "no coincide con su nombre original."
            );
        }

        long maximoTamanoArchivo =
                obtenerMaximoTamanoArchivo();

        if (ordenMedica.getArchivo().length()
                > maximoTamanoArchivo) {

            throw new Exception(
                    "El adjunto validado "
                            + "supera el tamaño permitido."
            );
        }

        String contentTypeEsperado =
                ".pdf".equals(extensionNombre)
                        ? CONTENT_TYPE_PDF
                        : (".png".equals(extensionNombre)
                                ? CONTENT_TYPE_PNG
                                : CONTENT_TYPE_JPEG);

        String contentTypeInformado =
                normalizarContentType(
                        ordenMedica.getContentType()
                );

        validarContentTypeCompatible(
                "informado",
                contentTypeInformado,
                contentTypeEsperado
        );

        return validarArchivoOrdenMedica(ordenMedica.getArchivo(), nombreOriginal,
                contentTypeEsperado, maximoTamanoArchivo);
    }

    /**
     * Primitiva común para Presupuestos y Órdenes médicas.
     */
    public static void validarContextoDocumentLibrary(
            ServiceContext serviceContext)
            throws Exception {

        if (serviceContext == null) {
            throw new Exception(
                    "No se pudo preparar el contexto de Document Library."
            );
        }

        validarContextoDocumentLibrary(
                serviceContext.getScopeGroupId(),
                serviceContext.getUserId()
        );
    }

    /**
     * Primitiva común para obtener la carpeta de documentos de Compras.
     */
    public static DLFolder obtenerOCrearFolderCompras(
            ServiceContext serviceContext)
            throws Exception {

        validarContextoDocumentLibrary(
                serviceContext
        );

        long groupId =
                serviceContext.getScopeGroupId();

        long userId =
                serviceContext.getUserId();

        try {
            return getFolderCompras(
                    groupId
            );

        } catch (NoSuchFolderException e) {
            if (_log.isDebugEnabled()) {
                _log.debug(
                        "La carpeta de documentos de Compras "
                                + "no existe; se intentara crear. groupId="
                                + groupId
                );
            }
        }

        try {
            return DLFolderLocalServiceUtil.addFolder(
                    userId,
                    groupId,
                    WebKeysCompras
                            .DOCUMENT_LIBRARY_PARENT_FOLDER_ID_COMPRAS,
                    WebKeysCompras
                            .DOCUMENT_LIBRARY_FOLDER_PRESUPUESTOS_COMPRAS,
                    WebKeysCompras
                            .DOCUMENT_LIBRARY_FOLDER_DESCRIPCION_COMPRAS,
                    serviceContext
            );

        } catch (Exception createError) {
            try {
                return getFolderCompras(
                        groupId
                );

            } catch (Exception lookupError) {
                _log.error(
                        "No se pudo crear ni recuperar "
                                + "la carpeta de documentos de Compras. "
                                + "groupId="
                                + groupId,
                        createError
                );

                throw createError;
            }
        }
    }

    private DLFolder obtenerOCrearFolderCompras()
            throws Exception {

        return obtenerOCrearFolderCompras(
                serviceContext
        );
    }

    private static DLFolder getFolderCompras(
            long groupId) throws Exception {

        return DLFolderLocalServiceUtil.getFolder(
                groupId,
                WebKeysCompras
                        .DOCUMENT_LIBRARY_PARENT_FOLDER_ID_COMPRAS,
                WebKeysCompras
                        .DOCUMENT_LIBRARY_FOLDER_PRESUPUESTOS_COMPRAS
        );
    }

    private static void validarContextoDocumentLibrary(
            long groupId,
            long userId)
            throws Exception {

        if (groupId <= 0L) {
            throw new Exception(
                    "No se pudo determinar el groupId del sitio actual."
            );
        }

        if (userId <= 0L) {
            throw new Exception(
                    "No se pudo determinar el usuario "
                            + "de Document Library."
            );
        }
    }

    public OrdenMedicaValidada validarOrdenMedica(
            UploadPortletRequest uploadRequest,
            String nombreCampoArchivo,
            String fechaNormalizada,
            String numeroReceta)
            throws Exception {

        if (uploadRequest == null) {
            throw new Exception(
                    "No se recibió el formulario multipart "
                            + "del adjunto."
            );
        }

        if (WebKeysCompras.isEmpty(
                nombreCampoArchivo
        )) {

            throw new Exception(
                    "No se informó el campo de archivo "
                            + "del adjunto."
            );
        }

        nombreCampoArchivo =
                nombreCampoArchivo.trim();

        Date fechaDocumento =
                parseFechaDocumento(
                        fechaNormalizada
                );

        File archivo =
                uploadRequest.getFile(
                        nombreCampoArchivo
                );

        String nombreOriginal =
                obtenerNombreArchivo(
                        uploadRequest.getFileName(
                                nombreCampoArchivo
                        )
                );

        if (archivo == null
                || !archivo.exists()
                || archivo.length() <= 0L) {

            throw new Exception(
                    "Adjunto: debe seleccionar "
                            + "un archivo no vacío."
            );
        }

        if (WebKeysCompras.isEmpty(
                nombreOriginal
        )) {

            throw new Exception(
                    "Adjunto: el nombre del archivo no es válido."
            );
        }

        long maximoTamanoArchivo =
                obtenerMaximoTamanoArchivo();

        if (maximoTamanoArchivo > 0L
                && archivo.length()
                > maximoTamanoArchivo) {

            throw new Exception(
                    "Adjunto: el archivo supera "
                            + "el tamaño permitido."
            );
        }

        String extension =
                obtenerExtensionSegura(
                        nombreOriginal
                );

        if (!esExtensionOrdenMedica(
                extension
        )) {

            throw new Exception(
                    "Adjunto: sólo se permiten "
                            + "archivos JPG, JPEG, PNG o PDF."
            );
        }

        String contentTypeEsperado =
                ".pdf".equals(extension)
                        ? CONTENT_TYPE_PDF
                        : (".png".equals(extension)
                                ? CONTENT_TYPE_PNG
                                : CONTENT_TYPE_JPEG);

        validarArchivoOrdenMedica(archivo, nombreOriginal, contentTypeEsperado, maximoTamanoArchivo);

        return new OrdenMedicaValidada(
                archivo,
                nombreOriginal,
                extension,
                contentTypeEsperado,
                fechaDocumento,
                numeroReceta
        );
    }

    /** Devuelve los mismos bytes de la orden validados para el aviso y el alta en DL. */
    private byte[] validarArchivoOrdenMedica(File archivo, String nombre, String tipo, long maximo)
            throws Exception {
        byte[] contenido;
        try {
            java.io.RandomAccessFile entrada = new java.io.RandomAccessFile(archivo, "r");
            try {
                long tamano = entrada.length();
                if (tamano <= 0 || tamano > maximo || tamano > Integer.MAX_VALUE) {
                    throw new Exception("El tamaño del archivo " + nombre + " no es válido.");
                }
                // El limite de DL puede estar desactivado. Reservar espacio para procesar el adjunto.
                if (tamano > memoriaDisponibleParaImagen() / 2L) {
                    throw new Exception("No hay memoria suficiente para validar el archivo " + nombre + ".");
                }
                contenido = new byte[(int) tamano];
                entrada.readFully(contenido);
                if (entrada.read() != -1) {
                    throw new Exception("El archivo " + nombre + " cambió durante la carga.");
                }
            } finally {
                entrada.close();
            }
        } catch (java.io.IOException e) {
            throw new Exception("No se pudo leer el archivo " + nombre + ". Volvé a seleccionarlo.", e);
        }
        if (CONTENT_TYPE_PDF.equals(tipo)) {
            validarPdfParaCorreoAutorizacion(contenido, nombre, true);
        } else {
            validarImagenParaCorreoAutorizacion(contenido, nombre, tipo);
        }
        return contenido;
    }

    public static final class OrdenMedicaContenido {

        private final byte[] contenido;
        private final String nombreOriginal;
        private final String contentType;

        private final RecuperacionJpegOrdenMedica.Copia copia;

        private OrdenMedicaContenido(
                byte[] contenido,
                String nombreOriginal,
                String contentType, RecuperacionJpegOrdenMedica.Copia copia) {
            this.copia = copia;

            this.contenido =
                    contenido;

            this.nombreOriginal =
                    nombreOriginal;

            this.contentType =
                    contentType;
        }

        public DLFileEntry getFuenteRecuperada() {
            return copia == null ? null : copia.fuente;
        }

        public byte[] getContenido() {
            return contenido;
        }

        public String getNombreOriginal() {
            return nombreOriginal;
        }

        public String getContentType() {
            return contentType;
        }
    }

    public static byte[] leerContenidoDocumentLibrary(
            DLFileEntry entry) throws Exception {

        if (entry == null
                || entry.getFileEntryId() <= 0L) {

            throw new Exception(
                    "No se pudo recuperar el documento "
                            + "desde Document Library."
            );
        }

        return leerContenidoDocumentLibrary(entry, entry.getVersion(), entry.getSize());
    }

    static byte[] leerContenidoDocumentLibrary(DLFileEntry entry, double version, int tamano) throws Exception {
        long maximoTamano = obtenerMaximoTamanoDocumento();

        if (tamano <= 0 || tamano > maximoTamano) {

            throw new Exception(
                    "El documento persistido tiene un tamaño inválido."
            );
        }

        InputStream input =
                null;

        try {
            input =
                    DLLocalServiceUtil.getFileAsStream(
                            entry.getCompanyId(),
                            entry.getFolderId(),
                            entry.getName(),
                            version
                    );

            if (input == null) {
                throw new Exception(
                        "Document Library no devolvió el documento."
                );
            }

            ByteArrayOutputStream output =
                    new ByteArrayOutputStream(tamano);

            byte[] buffer =
                    new byte[8192];

            long total =
                    0L;

            int cantidad;

            while ((cantidad = input.read(buffer)) >= 0) {
                if (cantidad == 0) {
                    continue;
                }

                total += cantidad;

                if (total > maximoTamano) {
                    throw new Exception(
                            "El documento supera dl.file.max.size."
                    );
                }

                output.write(
                        buffer,
                        0,
                        cantidad
                );
            }

            byte[] contenido =
                    output.toByteArray();

            if (contenido.length != tamano) {

                throw new Exception(
                        "El tamaño leído del documento "
                                + "no coincide con Document Library."
                );
            }

            return contenido;

        } finally {
            if (input != null) {
                try {
                    input.close();
                } catch (Exception closeError) {
                    if (_log.isDebugEnabled()) {
                        _log.debug(
                                "No se pudo cerrar la lectura "
                                        + "del documento.",
                                closeError
                        );
                    }
                }
            }
        }
    }

    public static DocumentoComprasCreado crearPedidoCotizacion(
            int idRequerimientoCompra,
            int idPrestador,
            byte[] contenido,
            String nombreOriginal,
            ServiceContext serviceContext)
            throws Exception {

        if (idRequerimientoCompra <= 0) {
            throw new Exception(
                    "El requerimiento de compra no es válido."
            );
        }

        if (idPrestador <= 0) {
            throw new Exception(
                    "El prestador del pedido de cotización no es válido."
            );
        }

        validarContextoDocumentLibrary(
                serviceContext
        );

        String nombreSeguro =
                normalizarNombreArchivoSeguro(
                        nombreOriginal
                );

        if (WebKeysCompras.isEmpty(
                nombreSeguro
        )
                || nombreSeguro.length() > 255
                || !".pdf".equals(
                obtenerExtensionSeguraDocumento(
                        nombreSeguro
                )
        )) {

            throw new Exception(
                    "El nombre del pedido de cotización no es válido."
            );
        }

        validarContenidoPdfPedidoCotizacion(
                contenido
        );

        long maximo =
                obtenerMaximoTamanoDocumento();

        if (contenido.length > maximo) {
            throw new Exception(
                    "El pedido de cotización supera "
                            + "el tamaño permitido."
            );
        }

        DLFolder folder =
                obtenerOCrearFolderCompras(
                        serviceContext
                );

        String identificador =
                UUID.randomUUID()
                        .toString()
                        .replace(
                                "-",
                                ""
                        );

        String nombrePersistido =
                "PEDIDO-COTIZACION-COMPRA-"
                        + idRequerimientoCompra
                        + "-PRESTADOR-"
                        + idPrestador
                        + "-"
                        + identificador
                        + ".pdf";

        String titulo =
                TITULO_PEDIDO_COTIZACION
                        + " "
                        + idRequerimientoCompra
                        + " prestador "
                        + idPrestador
                        + " "
                        + identificador.substring(
                        0,
                        8
                );

        File archivoTemporal =
                null;

        FileOutputStream output =
                null;

        DLFileEntry entry =
                null;

        try {
            archivoTemporal =
                    File.createTempFile(
                            "pedido-cotizacion-",
                            ".pdf"
                    );

            output =
                    new FileOutputStream(
                            archivoTemporal
                    );

            output.write(
                    contenido
            );

            output.flush();
            output.close();
            output = null;

            entry =
                    DLFileEntryLocalServiceUtil
                            .addFileEntry(
                                    serviceContext.getUserId(),
                                    folder.getFolderId(),
                                    nombrePersistido,
                                    titulo,
                                    DESCRIPCION_PEDIDO_COTIZACION,
                                    "",
                                    archivoTemporal,
                                    serviceContext
                            );

            if (entry == null
                    || entry.getFileEntryId() <= 0L) {

                throw new Exception(
                        "Document Library no devolvió "
                                + "un pedido de cotización válido."
                );
            }

            DocumentoComprasCreado documento =
                    new DocumentoComprasCreado(
                            entry.getGroupId(),
                            entry.getFolderId(),
                            entry.getFileEntryId(),
                            entry.getUuid(),
                            entry.getName(),
                            entry.getTitle()
                    );

            if (documento.getGroupId() <= 0L
                    || documento.getFolderId() <= 0L
                    || documento.getFileEntryId() <= 0L
                    || WebKeysCompras.isEmpty(
                    documento.getUuid()
            )
                    || WebKeysCompras.isEmpty(
                    documento.getNombrePersistido()
            )
                    || WebKeysCompras.isEmpty(
                    documento.getTitulo()
            )) {

                throw new Exception(
                        "El pedido de cotización creado "
                                + "no conserva una identidad válida."
                );
            }

            asegurarPermisoVistaAbm(entry);
            return documento;

        } catch (Exception error) {

            if (entry != null
                    && entry.getFileEntryId() > 0L) {

                try {
                    DLFileEntryLocalServiceUtil
                            .deleteFileEntry(
                                    entry
                            );

                } catch (Exception cleanupError) {
                    _log.error(
                            "No se pudo compensar un pedido "
                                    + "de cotización inválido. "
                                    + "fileEntryId="
                                    + entry.getFileEntryId(),
                            cleanupError
                    );
                }
            }

            throw error;

        } finally {

            if (output != null) {
                try {
                    output.close();
                } catch (Exception ignored) {
                }
            }

            if (archivoTemporal != null
                    && archivoTemporal.exists()
                    && !archivoTemporal.delete()
                    && _log.isDebugEnabled()) {

                _log.debug(
                        "No se pudo eliminar el archivo temporal "
                                + "del pedido de cotización."
                );
            }
        }
    }

    /** Compara datos visibles; ignora fechas y otros metadatos del PDF. */
    public static boolean mismoContenidoComparativa(
            byte[] anterior, byte[] nuevo) throws Exception {

        return textoComparativa(anterior).equals(textoComparativa(nuevo));
    }

    private static String textoComparativa(byte[] contenido) throws Exception {
        if (contenido == null || contenido.length < 5
                || contenido[0] != '%' || contenido[1] != 'P'
                || contenido[2] != 'D' || contenido[3] != 'F'
                || contenido[4] != '-') {
            throw new Exception("La comparativa no contiene un PDF valido.");
        }

        PDDocument documento = PDDocument.load(
                new ByteArrayInputStream(contenido));
        try {
            String texto = new PDFTextStripper().getText(documento)
                    .replaceAll("\\s+", " ").trim();
            if (texto.length() == 0) {
                throw new Exception(
                        "No se pudieron comparar los datos de la comparativa.");
            }
            return texto;
        } finally {
            documento.close();
        }
    }

    /** Se invoca con el requerimiento bloqueado durante la impresion. */
    public static boolean actualizarComparativaReclamoPrestacional(
            int idRequerimientoCompra,
            int idReclamoPrestacional,
            byte[] contenido,
            ServiceContext serviceContext,
            PermissionChecker permissionChecker) throws Exception {
        return actualizarComparativaReclamoPrestacional(idRequerimientoCompra, idReclamoPrestacional, contenido,
                serviceContext, permissionChecker, null, null);
    }

    public static boolean actualizarComparativaReclamoPrestacional(
            int idRequerimientoCompra, int idReclamoPrestacional, byte[] contenido, ServiceContext serviceContext,
            PermissionChecker permissionChecker, DLFileEntry versionAnterior, String descripcion) throws Exception {
        validarContextoDocumentLibrary(serviceContext);
        if (permissionChecker == null
                || permissionChecker.getUserId() != serviceContext.getUserId()) {
            throw new Exception(
                    "No se pudo validar al usuario de la comparativa.");
        }
        if (contenido == null
                || contenido.length > obtenerMaximoTamanoDocumento()) {
            throw new Exception("El PDF de comparativa tiene un tamano invalido.");
        }

        DLFileEntry anterior = obtenerComparativaReclamoPrestacional(
                idRequerimientoCompra, idReclamoPrestacional,
                serviceContext.getScopeGroupId());
        if (anterior == null
                || anterior.getCompanyId() != serviceContext.getCompanyId()) {
            throw new Exception(
                    "La comparativa asociada al RP no esta disponible en el sitio actual.");
        }

        DLFileEntryPermission.check(permissionChecker, anterior.getFolderId(),
                anterior.getName(), ActionKeys.VIEW);
        byte[] guardado = leerContenidoDocumentLibrary(anterior);
        if (versionAnterior != null && (versionAnterior.getFileEntryId() != anterior.getFileEntryId()
                || !versionAnterior.getUuid().equals(anterior.getUuid()) || versionAnterior.getVersion() != anterior.getVersion()
                || !java.util.Objects.equals(versionAnterior.getDescription(), anterior.getDescription()) || descripcion == null)) {
            throw new Exception("La comparativa cambió durante la actualización. Vuelva a abrirla.");
        }
        if (versionAnterior == null && mismoContenidoComparativa(guardado, contenido)) {
            return false;
        }

        DLFileEntryPermission.check(permissionChecker, anterior.getFolderId(),
                anterior.getName(), ActionKeys.UPDATE);
        long companyId = anterior.getCompanyId();
        DocumentoComprasCreado identidad = new DocumentoComprasCreado(
                anterior.getGroupId(), anterior.getFolderId(), anterior.getFileEntryId(),
                anterior.getUuid(), anterior.getName(), anterior.getTitle());
        DLFileEntry actualizado = DLFileEntryLocalServiceUtil.updateFileEntry(
                serviceContext.getUserId(),
                identidad.getFolderId(), identidad.getFolderId(),
                identidad.getNombrePersistido(), identidad.getNombrePersistido(),
                identidad.getTitulo(), descripcion == null ? anterior.getDescription() : descripcion, anterior.getExtraSettings(),
                contenido, serviceContext);

        if (actualizado == null
                || actualizado.getFileEntryId() != identidad.getFileEntryId()
                || actualizado.getCompanyId() != companyId
                || actualizado.getGroupId() != identidad.getGroupId()
                || actualizado.getFolderId() != identidad.getFolderId()
                || !identidad.getNombrePersistido().equals(actualizado.getName())
                || !identidad.getTitulo().equals(actualizado.getTitle())
                || !identidad.getUuid().equals(actualizado.getUuid())) {
            throw new Exception(
                    "La actualizacion no conservo la identidad de la comparativa del RP.");
        }
        return true;
    }

    public static DLFileEntry obtenerComparativaReclamoPrestacional(
            int idRequerimientoCompra,
            int idReclamoPrestacional,
            long groupId)
            throws Exception {

        if (idRequerimientoCompra <= 0
                || idReclamoPrestacional <= 0
                || groupId <= 0L) {

            throw new Exception(
                    "No se pudo identificar la comparativa "
                            + "del Reclamo Prestacional."
            );
        }

        String titulo = idReclamoPrestacional
                + "-ComparativaCompra_" + idRequerimientoCompra;

        try {
            DLFolder folder = DLFolderLocalServiceUtil.getFolder(
                    groupId,
                    WebKeysCompras.DOCUMENT_LIBRARY_PARENT_FOLDER_ID_COMPRAS,
                    "ReclamosPrestacionales"
            );

            DLFileEntry entry = DLFileEntryLocalServiceUtil.getFileEntryByTitle(
                    folder.getFolderId(),
                    titulo + ".pdf"
            );

            if (entry == null
                    || entry.getFileEntryId() <= 0L
                    || entry.getGroupId() != groupId
                    || entry.getFolderId() != folder.getFolderId()
                    || !titulo.equals(entry.getTitle())
                    || WebKeysCompras.isEmpty(entry.getName())
                    || !".pdf".equals(
                            obtenerExtensionSeguraDocumento(entry.getName()))
                    || WebKeysCompras.isEmpty(entry.getUuid())) {

                throw new Exception(
                        "La comparativa del Reclamo Prestacional "
                                + "no conserva una identidad válida "
                                + "en Document Library."
                );
            }

            return entry;

        } catch (NoSuchFolderException e) {
            return null;

        } catch (NoSuchFileEntryException e) {
            return null;
        }
    }

    public static boolean esComparativaRecuperada(DLFileEntry entrada) {
        return entrada != null && entrada.getDescription() != null
                && entrada.getDescription().startsWith("Recuperacion de comparativa | ");
    }

    public static DocumentoComprasCreado crearComparativaReclamoPrestacional(
            int idRequerimientoCompra, int idReclamoPrestacional, byte[] contenido,
            ServiceContext serviceContext) throws Exception {
        return crearComparativaReclamoPrestacional(idRequerimientoCompra, idReclamoPrestacional,
                contenido, serviceContext, "Comparativa del requerimiento #" + idRequerimientoCompra);
    }

    public static DocumentoComprasCreado crearComparativaReclamoPrestacional(
            int idRequerimientoCompra, int idReclamoPrestacional, byte[] contenido,
            ServiceContext serviceContext, String descripcion) throws Exception {

        if (idRequerimientoCompra <= 0 || idReclamoPrestacional <= 0) {
            throw new Exception(
                    "El requerimiento y el Reclamo Prestacional "
                            + "de la comparativa no son válidos."
            );
        }

        validarContextoDocumentLibrary(serviceContext);

        if (contenido == null
                || contenido.length < 5
                || contenido[0] != '%'
                || contenido[1] != 'P'
                || contenido[2] != 'D'
                || contenido[3] != 'F'
                || contenido[4] != '-') {

            throw new Exception(
                    "La comparativa generada no contiene un PDF válido."
            );
        }

        if (contenido.length > obtenerMaximoTamanoDocumento()) {
            throw new Exception(
                    "La comparativa supera el tamaño permitido."
            );
        }

        DLFolder folder = DLFolderLocalServiceUtil.getFolder(
                ConfiguracionComprasHelper.getGrupoDocumentLibraryLegacy(),
                WebKeysCompras.DOCUMENT_LIBRARY_PARENT_FOLDER_ID_COMPRAS,
                "ReclamosPrestacionales"
        );

        if (folder.getGroupId() != serviceContext.getScopeGroupId()) {
            throw new Exception(
                    "La carpeta de adjuntos del Reclamo Prestacional "
                            + "no corresponde al sitio actual."
            );
        }

        String titulo = idReclamoPrestacional
                + "-ComparativaCompra_" + idRequerimientoCompra;
        String nombrePersistido = titulo + ".pdf";


        File archivoTemporal = null;
        FileOutputStream output = null;
        DLFileEntry entry = null;
        DocumentoComprasCreado documento = null;
        Exception errorOperacion = null;

        try {
            archivoTemporal = File.createTempFile("comparativa-rp-", ".pdf");
            output = new FileOutputStream(archivoTemporal);
            output.write(contenido);
            output.flush();
            output.close();
            output = null;

            entry = DLFileEntryLocalServiceUtil.addFileEntry(
                    serviceContext.getUserId(),
                    folder.getFolderId(),
                    nombrePersistido,
                    titulo,
                    descripcion,
                    "",
                    archivoTemporal,
                    serviceContext
            );

            if (entry == null || entry.getFileEntryId() <= 0L) {
                throw new Exception(
                        "Document Library no devolvió una comparativa válida."
                );
            }

            documento = new DocumentoComprasCreado(
                    entry.getGroupId(),
                    entry.getFolderId(),
                    entry.getFileEntryId(),
                    entry.getUuid(),
                    entry.getName(),
                    entry.getTitle(), entry.getVersion()
            );

            if (documento.getGroupId() != folder.getGroupId()
                    || documento.getFolderId() != folder.getFolderId()
                    || WebKeysCompras.isEmpty(documento.getUuid())
                    || WebKeysCompras.isEmpty(documento.getNombrePersistido())
                    || !titulo.equals(documento.getTitulo())) {

                throw new Exception(
                        "La comparativa creada no conserva "
                                + "una identidad válida en Document Library."
                );
            }

            asegurarPermisosAbm(entry, true);
            return documento;

        } catch (Exception error) {
            errorOperacion = error;

            if (entry != null && entry.getFileEntryId() > 0L) {
                try {
                    if (descripcion.startsWith("Recuperacion de comparativa | ")) {
                        compensarComparativaRecuperada(documento, descripcion, contenido);
                    } else if (documento != null) {
                        eliminarDocumentoCreado(documento);
                    } else {
                        DLFileEntryLocalServiceUtil.deleteFileEntry(entry);
                    }

                } catch (Exception cleanupError) {
                    error.addSuppressed(cleanupError);
                    _log.error(
                            "No se pudo compensar la comparativa del RP. "
                                    + "fileEntryId=" + entry.getFileEntryId(),
                            cleanupError
                    );
                    throw new Exception(
                            "No se pudo guardar la comparativa del RP "
                                    + "ni retirar el documento creado. "
                                    + "Informe a Sistemas antes de reintentar.",
                            error
                    );
                }
            }

            throw error;

        } finally {
            if (output != null) {
                try {
                    output.close();
                } catch (Exception closeError) {
                    if (errorOperacion != null) {
                        errorOperacion.addSuppressed(closeError);
                    }
                    _log.error(
                            "No se pudo cerrar el archivo temporal "
                                    + "de la comparativa del RP.",
                            closeError
                    );
                }
            }

            if (archivoTemporal != null
                    && archivoTemporal.exists()
                    && !archivoTemporal.delete()) {

                _log.error(
                        "No se pudo eliminar el archivo temporal "
                                + "de la comparativa del RP."
                );
            }
        }
    }

    private static void validarContenidoPdfPedidoCotizacion(
            byte[] contenido)
            throws Exception {

        if (contenido == null
                || contenido.length < 5
                || contenido[0] != '%'
                || contenido[1] != 'P'
                || contenido[2] != 'D'
                || contenido[3] != 'F'
                || contenido[4] != '-') {

            throw new Exception(
                    "El pedido de cotización generado "
                            + "no contiene un PDF válido."
            );
        }
    }

    public static void validarIdentidadAsociacionDocumento(
            RequerimientoCompraPedidoCotizacion documento)
            throws Exception {

        if (documento == null
                || documento.getDlGroupId() == null
                || documento.getDlGroupId().longValue() <= 0L
                || documento.getDlFolderId() == null
                || documento.getDlFolderId().longValue() <= 0L
                || documento.getDlFileEntryId() == null
                || documento.getDlFileEntryId().longValue() <= 0L
                || WebKeysCompras.isEmpty(
                documento.getDlFileUuid()
        )
                || WebKeysCompras.isEmpty(
                documento.getNombrePersistido()
        )) {

            throw new Exception(
                    "La asociación del pedido de cotización "
                            + "contiene una identidad "
                            + "de Document Library inválida."
            );
        }
    }

    public static boolean coincideIdentidadAsociacionDocumento(
            RequerimientoCompraPedidoCotizacion documento,
            DLFileEntry entry) {

        if (documento == null
                || entry == null
                || documento.getDlGroupId() == null
                || documento.getDlFolderId() == null
                || documento.getDlFileEntryId() == null
                || WebKeysCompras.isEmpty(
                documento.getNombrePersistido()
        )) {

            return false;
        }

        boolean coincide =
                entry.getFileEntryId()
                        == documento
                        .getDlFileEntryId()
                        .longValue()
                        && entry.getGroupId()
                        == documento
                        .getDlGroupId()
                        .longValue()
                        && entry.getFolderId()
                        == documento
                        .getDlFolderId()
                        .longValue()
                        && documento
                        .getNombrePersistido()
                        .equals(
                                entry.getName()
                        );

        if (coincide
                && !WebKeysCompras.isEmpty(
                documento.getDlFileUuid()
        )) {

            coincide =
                    documento
                            .getDlFileUuid()
                            .equals(
                                    entry.getUuid()
                            );
        }

        return coincide;
    }

    public static void compensarComparativaRecuperada(DocumentoComprasCreado creado,
            String descripcion, byte[] contenido) throws Exception {
        if (creado == null || creado.getVersion() <= 0) {
            throw new IllegalStateException("No se obtuvo la version del documento que debe conciliarse.");
        }
        long carpeta = creado.getFolderId();
        String nombre = creado.getNombrePersistido();
        String propietario = java.util.UUID.randomUUID().toString();
        com.liferay.lock.model.Lock bloqueo = com.liferay.portlet.documentlibrary.service.DLFileEntryServiceUtil
                .lockFileEntry(carpeta, nombre, propietario, 0L);
        if (bloqueo == null || !propietario.equals(bloqueo.getOwner()) || WebKeysCompras.isEmpty(bloqueo.getUuid())) {
            throw new IllegalStateException("El archivo esta en uso. Concilie la recuperacion antes de reintentar.");
        }
        try {
            DLFileEntry vigente = DLFileEntryLocalServiceUtil.getDLFileEntry(creado.getFileEntryId());
            if (vigente == null || creado.getVersion() != vigente.getVersion() || !creado.getTitulo().equals(vigente.getTitle())
                    || !descripcion.equals(vigente.getDescription())
                    || !java.security.MessageDigest.isEqual(contenido, leerContenidoDocumentLibrary(vigente))) {
                throw new IllegalStateException("El documento cambio y requiere conciliacion antes de reintentar.");
            }
            eliminarDocumentoCreado(creado);
        } finally {
            com.liferay.portlet.documentlibrary.service.DLFileEntryServiceUtil.unlockFileEntry(carpeta, nombre, bloqueo.getUuid());
        }
    }

    public static void eliminarDocumentoCreado(
            DocumentoComprasCreado documento)
            throws Exception {

        if (documento == null
                || documento.getGroupId() <= 0L
                || documento.getFolderId() <= 0L
                || documento.getFileEntryId() <= 0L
                || WebKeysCompras.isEmpty(
                documento.getNombrePersistido()
        )) {

            throw new Exception(
                    "La identidad del documento "
                            + "a eliminar no es válida."
            );
        }

        DLFileEntry entry =
                DLFileEntryLocalServiceUtil
                        .getDLFileEntry(
                                documento.getFileEntryId()
                        );

        if (entry == null
                || entry.getFileEntryId()
                != documento.getFileEntryId()
                || entry.getGroupId()
                != documento.getGroupId()
                || entry.getFolderId()
                != documento.getFolderId()
                || !documento
                .getNombrePersistido()
                .equals(
                        entry.getName()
                )
                || (
                !WebKeysCompras.isEmpty(
                        documento.getUuid()
                )
                        && !documento
                        .getUuid()
                        .equals(
                                entry.getUuid()
                        )
        )) {

            throw new Exception(
                    "El documento a compensar no coincide "
                            + "con su identidad en Document Library."
            );
        }

        DLFileEntryLocalServiceUtil
                .deleteFileEntry(
                        entry
                );
    }

    public static int registrarOrdenMedicaEnTransaccion(
            ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion tx,
            int idRequerimiento, OrdenMedicaValidada orden,
            DocumentoComprasCreado documento, String usuario) throws Exception {
        if (tx == null || idRequerimiento <= 0 || orden == null
                || orden.getFechaDocumento() == null || documento == null) {
            throw new IllegalArgumentException("Debe informar la transaccion y los datos de la orden medica.");
        }
        ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra actual =
                tx.bloquearYObtenerRequerimiento(idRequerimiento);
        String estados = tx.getConfiguracionCompra("COMPRAS_ESTADOS_IDS");
        if (actual == null || !actual.isActivo() || actual.getEstado()
                != ConfiguracionComprasHelper.resolverEstado("PENDIENTE", estados)) {
            throw new IllegalArgumentException("La orden medica solo puede registrarse en un requerimiento PENDIENTE activo.");
        }
        String receta = validarRecetaAdjunto(tx, idRequerimiento, actual, orden, estados);
        return insertarAsociacionOrdenMedica(tx, idRequerimiento, orden, documento, receta, usuario);
    }

    private static String validarRecetaAdjunto(Transaccion tx, int idRequerimiento, RequerimientoCompra actual,
            OrdenMedicaValidada orden, String estados) throws Exception {
        java.util.Map<String,String> limites = ConfiguracionComprasHelper.parsearPares(
                "COMPRAS_LIMITES", tx.getConfiguracionCompra("COMPRAS_LIMITES"));
        for (String limite : limites.values()) {
            ConfiguracionComprasHelper.parsearEntero("COMPRAS_LIMITES", limite, false);
        }
        int maxReceta = ConfiguracionComprasHelper.parsearEntero("COMPRAS_LIMITES",
                limites.get("RECETA_ORDEN_MEDICA"), false);
        // El techo estructural corresponde al VARCHAR(100) instalado.
        if (maxReceta > 100) {
            throw new ConfiguracionComprasHelper.ConfiguracionInvalidaException("COMPRAS_LIMITES");
        }
        String receta = normalizarNumeroReceta(orden.getNumeroReceta(), maxReceta);
        if (receta != null && !WebKeysCompras.isEmpty(actual.getAfiliadoCuilTitular())
                && actual.getAfiliadoInt() != null) {
            tx.bloquearClaveReceta(idRequerimiento, orden.getFechaDocumento(), receta);
            Integer duplicado = tx.buscarRequerimientoRecetaDuplicada(idRequerimiento,
                    orden.getFechaDocumento(), receta,
                    ConfiguracionComprasHelper.resolverEstado("ANULADO", estados));
            if (duplicado != null) {
                throw new IllegalArgumentException("La orden medica ya fue cargada con esa fecha y receta en el requerimiento " + duplicado + ".");
            }
        }
        return receta;
    }

    private static int insertarAsociacionOrdenMedica(Transaccion tx, int idRequerimiento,
            OrdenMedicaValidada orden, DocumentoComprasCreado documento, String receta, String usuario) throws Exception {
        RequerimientoCompraPresupuesto asociacion = new RequerimientoCompraPresupuesto();
        asociacion.setIdRequerimiento(Integer.valueOf(idRequerimiento));
        asociacion.setTipoDocumento(Integer.valueOf(RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_ORDEN_MEDICA));
        asociacion.setFechaDocumento(orden.getFechaDocumento());
        asociacion.setNumeroReceta(receta);
        asociacion.setDlGroupId(Long.valueOf(documento.getGroupId()));
        asociacion.setDlFolderId(Long.valueOf(documento.getFolderId()));
        asociacion.setDlFileEntryId(Long.valueOf(documento.getFileEntryId()));
        asociacion.setDlFileUuid(WebKeysCompras.trimToNull(documento.getUuid()));
        asociacion.setNombreOriginal(WebKeysCompras.trimToNull(orden.getNombreOriginal()));
        asociacion.setNombrePersistido(WebKeysCompras.trimToNull(documento.getNombrePersistido()));
        asociacion.setTitulo(WebKeysCompras.TITULO_ORDEN_MEDICA);
        validarIdentidadAsociacionDocumento(asociacion);
        if (asociacion.getDlFileUuid() == null || asociacion.getNombreOriginal() == null) {
            throw new IllegalArgumentException("La orden medica no conserva una identidad documental completa.");
        }
        int id = tx.insertarDocumento(asociacion,
                usuario);
        if (id <= 0) {
            throw new IllegalStateException("La orden medica no devolvio una asociacion valida.");
        }
        return id;
    }

    private static void validarActorAdjuntos(ThemeDisplay tema) {
        if (tema == null || !tema.isSignedIn() || tema.getUser() == null || tema.getUser().isDefaultUser()
                || tema.getUserId() <= 0 || tema.getUserId() != tema.getUser().getUserId()
                || tema.getScopeGroupId() <= 0 || tema.getCompanyId() != tema.getUser().getCompanyId()
                || tema.getPermissionChecker() == null || tema.getPermissionChecker().getUserId() != tema.getUserId()
                || !EditarRequerimientoCompraHelper.puedeRepararExpediente(tema.getUser())) {
            throw new IllegalArgumentException("Se requiere el permiso ABM de Compras para rectificar adjuntos.");
        }
    }

    public static List<RequerimientoCompraPresupuesto> listarAdjuntosRectificacion(int id, ThemeDisplay tema)
            throws Exception {
        validarActorAdjuntos(tema);
        Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        try {
            return adjuntosRectificables(tx, id, tema.getScopeGroupId(), tx.bloquearYObtenerRequerimiento(id));
        } finally {
            tx.cerrar();
        }
    }

    private static List<RequerimientoCompraPresupuesto> adjuntosRectificables(Transaccion tx, int id, long sitio,
            RequerimientoCompra actual) throws Exception {
        if (actual == null || id <= 0 || actual.getIdRequerimientoCompra() != id || !actual.isActivo() || actual.isAnulado()) {
            throw new IllegalArgumentException("El requerimiento ya no admite rectificar adjuntos.");
        }
        List<RequerimientoCompraPresupuesto> visibles = new java.util.ArrayList<RequerimientoCompraPresupuesto>();
        for (RequerimientoCompraPresupuesto orden : tx.listarOrdenesMedicas(id)) {
            if (orden.isActivo() && Integer.valueOf(id).equals(orden.getIdRequerimiento()) && Integer.valueOf(RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_ORDEN_MEDICA).equals(orden.getTipoDocumento())
                    && Long.valueOf(sitio).equals(orden.getDlGroupId())) {
                visibles.add(orden);
            }
        }
        return visibles;
    }

    public static String revisionAdjuntos(List<RequerimientoCompraPresupuesto> ordenes) throws Exception {
        // Una correccion crea otra asociacion. Las identidades vigentes determinan la revision de la ficha.
        java.util.TreeMap<Integer,String> firmas = new java.util.TreeMap<Integer,String>();
        for (RequerimientoCompraPresupuesto orden : ordenes) {
            org.json.JSONArray fila = new org.json.JSONArray();
            fila.put(orden.getIdRequerimientoPresupuesto()).put(orden.getIdRequerimiento()).put(orden.getDlGroupId())
                    .put(orden.getDlFileEntryId()).put(orden.getDlFileUuid()).put(orden.getDlFolderId())
                    .put(orden.getNombrePersistido()).put(orden.getNombreOriginal())
                    .put(String.valueOf(orden.getFechaDocumento())).put(orden.getNumeroReceta());
            firmas.put(orden.getIdRequerimientoPresupuesto(), fila.toString());
        }
        byte[] bytes = new org.json.JSONArray(firmas.values()).toString().getBytes("UTF-8");
        return new String(org.apache.commons.codec.binary.Hex.encodeHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)));
    }

    public void rectificarAdjunto(int id, String operacion, int documento, String revision,
            UploadPortletRequest upload, ThemeDisplay tema) throws Exception {
        validarActorAdjuntos(tema);
        if (tema.getUserId() != userId || tema.getScopeGroupId() != groupId || tema.getCompanyId() != serviceContext.getCompanyId()) {
            throw new IllegalArgumentException("El adjunto no corresponde al sitio actual.");
        }
        boolean agregar = "AGREGAR".equals(operacion);
        boolean retirar = "RETIRAR".equals(operacion);
        if ((!agregar && !retirar && !"REEMPLAZAR".equals(operacion)) || (agregar ? documento != 0 : documento <= 0)) {
            throw new IllegalArgumentException("Seleccione una operación y su adjunto.");
        }
        Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        DocumentoComprasCreado creado = null;
        boolean confirmando = false;
        try {
            RequerimientoCompra actual = tx.bloquearYObtenerRequerimiento(id);
            List<RequerimientoCompraPresupuesto> ordenes = adjuntosRectificables(tx, id, groupId, actual);
            if (!revisionAdjuntos(ordenes).equals(revision)) throw new IllegalArgumentException(
                    "Los adjuntos cambiaron. Vuelva a abrir el requerimiento antes de guardar.");
            if (!agregar) {
                RequerimientoCompraPresupuesto anterior = tx.bloquearDocumento(id, documento);
                if (anterior == null || !anterior.isActivo() || !Integer.valueOf(RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_ORDEN_MEDICA).equals(anterior.getTipoDocumento())
                        || !Integer.valueOf(id).equals(anterior.getIdRequerimiento())
                        || !Long.valueOf(groupId).equals(anterior.getDlGroupId())) {
                    throw new IllegalArgumentException("Seleccione un adjunto vigente de este requerimiento y sitio.");
                }
                try {
                    DLFileEntry original = obtenerEntradaOrdenMedicaValidada(anterior, id, tema.getCompanyId());
                    DLFileEntryPermission.check(tema.getPermissionChecker(), original.getFolderId(), original.getName(), ActionKeys.VIEW);
                } catch (NoSuchFileEntryException faltaOriginal) {
                    // Solo se retira la asociacion identificada de Compras. El archivo anterior nunca se elimina.
                    _log.warn("Falta la entrada DL del adjunto a rectificar. compra=" + id + ", adjunto=" + documento);
                }
            }
            String usuario = tema.getUser().getScreenName();
            if (WebKeysCompras.isEmpty(usuario)) throw new IllegalArgumentException("No se pudo identificar al usuario de auditoría.");
            if (!retirar) {
                String fecha = upload.getParameter("fecha_adjunto");
                if (fecha == null || !fecha.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
                    throw new IllegalArgumentException("Ingrese la fecha del adjunto.");
                }
                OrdenMedicaValidada orden;
                try {
                    orden = validarOrdenMedica(upload, PARAM_ARCHIVO_ORDEN_MEDICA, fecha, upload.getParameter("numero_receta"));
                } catch (Exception invalido) {
                    throw new IllegalArgumentException("Revise la fecha y seleccione un PDF, JPG o PNG completo y legible, dentro del tamaño permitido.", invalido);
                }
                String receta = validarRecetaAdjunto(tx, id, actual, orden, tx.getConfiguracionCompra("COMPRAS_ESTADOS_IDS"));
                DLFolder carpeta = obtenerOCrearFolderCompras();
                com.liferay.portlet.documentlibrary.service.permission.DLFolderPermission.check(
                        tema.getPermissionChecker(), carpeta, ActionKeys.ADD_DOCUMENT);
                byte[] bytes = validarOrdenMedicaPreparada(orden);
                creado = crearOrdenMedica(id, orden);
                int nuevo = insertarAsociacionOrdenMedica(tx, id, orden, creado, receta, usuario);
                DLFileEntry vigente = obtenerEntradaOrdenMedicaValidada(tx.bloquearDocumento(id, nuevo), id, tema.getCompanyId());
                if (vigente.getGroupId() != groupId || !java.util.Arrays.equals(bytes, leerContenidoDocumentLibrary(vigente))) {
                    throw new IllegalStateException("La copia registrada difiere del archivo seleccionado.");
                }
                DLFileEntryPermission.check(tema.getPermissionChecker(), vigente.getFolderId(), vigente.getName(), ActionKeys.VIEW);
            }
            if (!agregar && !tx.cambiarBajaDocumento(id, documento, false, false, usuario)) {
                throw new IllegalArgumentException("El adjunto cambió. Vuelva a consultar la ficha.");
            }
            confirmando = true;
            tx.commit();
        } catch (Exception fallo) {
            try {
                tx.rollback();
            } catch (Exception rollback) {
                _log.error("No se pudo confirmar el rollback del adjunto. compra=" + id, rollback);
                throw new IllegalStateException("Verifique el resultado de la rectificación.", fallo);
            }
            if (confirmando) throw new IllegalStateException("El resultado de la rectificación requiere verificación.", fallo);
            if (creado != null) eliminarDocumento(creado);
            throw fallo;
        } finally {
            tx.cerrar();
        }
    }

    /** Reemplaza una sola orden activa y conserva su asociación anterior para auditoría. */
    public boolean reemplazarOrdenMedica(int id, int rp, int idOrden, long dlEsperado,
            UploadPortletRequest upload, ThemeDisplay tema) throws Exception {
        if (id <= 0 || rp <= 0 || idOrden <= 0 || dlEsperado <= 0 || tema == null || !tema.isSignedIn()
                || tema.getUser() == null || tema.getPermissionChecker() == null
                || tema.getPermissionChecker().getUserId() != userId || tema.getUserId() != userId
                || tema.getScopeGroupId() != groupId || tema.getUser().getCompanyId() != tema.getCompanyId()
                || !EditarRequerimientoCompraHelper.puedeRepararExpediente(tema.getUser())) {
            throw new IllegalArgumentException("Se requiere el permiso ABM de Compras para reemplazar una orden médica.");
        }
        Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        DocumentoComprasCreado creado = null;
        boolean commitIniciado = false;
        try {
            RequerimientoCompra actual = tx.bloquearReparacionAdjudicadoRp(id);
            if (actual == null || !actual.isActivo() || !actual.isReclamoRP()
                    || actual.esSectorSinCotizacionPrestador()) {
                throw new IllegalArgumentException("El requerimiento ya no admite reemplazar la orden médica.");
            }
            List<java.util.Map<String,Object>> relaciones = tx.obtenerRelacionesRp(id);
            java.util.Map<String,Object> vinculo = relaciones != null && relaciones.size() == 1 ? relaciones.get(0) : null;
            if (vinculo == null || !Integer.valueOf(rp).equals(vinculo.get("id"))
                    || !Integer.valueOf(rp).equals(vinculo.get("rp_id")) || vinculo.get("baja") != null
                    || vinculo.get("vinculo_baja") != null || !WebKeysCompras.VINCULO_RECLAMO_VINCULADO.equals(vinculo.get("estado"))) {
                throw new IllegalArgumentException("El RP cambió. Vuelva a abrir el requerimiento.");
            }
            if (!tx.expedienteEdicionPresupuestoRp(id, rp)) {
                throw new IllegalArgumentException("El requerimiento tiene un aviso de autorización o una orden de compra. Revise su historial.");
            }
            RequerimientoCompraPresupuesto anterior = tx.bloquearDocumento(id, idOrden);
            if (anterior == null || !anterior.isActivo() || !Long.valueOf(dlEsperado).equals(anterior.getDlFileEntryId())) {
                throw new IllegalArgumentException("El adjunto cambió. Vuelva a abrir el requerimiento para ver el archivo vigente.");
            }
            DLFileEntry original = obtenerEntradaOrdenMedicaValidada(anterior, id, tema.getCompanyId());
            if (original.getGroupId() != groupId || original.getTitle() == null
                    || !original.getTitle().startsWith(TITULO_ORDEN_MEDICA + " " + id + " ")) {
                throw new IllegalArgumentException("No se pudo identificar esta orden en el requerimiento.");
            }
            DLFileEntryPermission.check(tema.getPermissionChecker(), original.getFolderId(), original.getName(), ActionKeys.VIEW);
            OrdenMedicaValidada copia;
            byte[] bytes;
            try {
                copia = validarOrdenMedica(upload, PARAM_ARCHIVO_ORDEN_MEDICA,
                        new SimpleDateFormat("yyyy-MM-dd").format(anterior.getFechaDocumento()), anterior.getNumeroReceta());
                bytes = validarOrdenMedicaPreparada(copia);
            } catch (Exception invalida) {
                throw new IllegalArgumentException("Seleccione una copia completa y legible de la misma orden en PDF, JPG o PNG.", invalida);
            }
            try {
                if (java.util.Arrays.equals(bytes, leerContenidoDocumentLibrary(original))) return false;
            } catch (com.liferay.documentlibrary.NoSuchFileException faltaBinario) {
                _log.info("Se reemplaza el contenido faltante de la orden. compra=" + id + ", orden=" + idOrden);
            }
            creado = crearOrdenMedica(id, copia);
            String usuario = tema.getUser().getScreenName();
            if (!tx.cambiarBajaDocumento(id, idOrden, false, false, usuario)) {
                throw new IllegalArgumentException("La orden ya fue reemplazada. Vuelva a consultar el requerimiento.");
            }
            int nueva = insertarAsociacionOrdenMedica(tx, id, copia, creado, anterior.getNumeroReceta(), usuario);
            RequerimientoCompraPresupuesto vigente = tx.bloquearDocumento(id, nueva);
            DLFileEntry guardado = obtenerEntradaOrdenMedicaValidada(vigente, id, tema.getCompanyId());
            if (guardado.getGroupId() != groupId || !java.util.Arrays.equals(bytes, leerContenidoDocumentLibrary(guardado))) {
                throw new IllegalStateException("La copia almacenada no coincide con el archivo seleccionado.");
            }
            DLFileEntryPermission.check(tema.getPermissionChecker(), guardado.getFolderId(), guardado.getName(), ActionKeys.VIEW);
            commitIniciado = true;
            tx.commit();
            _log.info("Orden médica reemplazada. compra=" + id + ", RP=" + rp + ", anterior=" + idOrden + ", nueva=" + nueva);
            return true;
        } catch (Exception fallo) {
            try {
                tx.rollback();
            } catch (Exception rollback) {
                _log.error("No se pudo confirmar rollback de la orden médica. compra=" + id, rollback);
                throw new IllegalStateException("El resultado quedó sin confirmar. Consulte los adjuntos antes de repetir.", fallo);
            }
            if (commitIniciado) {
                throw new IllegalStateException("El resultado quedó sin confirmar. Consulte los adjuntos antes de repetir.", fallo);
            }
            if (creado != null) eliminarDocumento(creado);
            throw fallo;
        } finally {
            tx.cerrar();
        }
    }

    public static String normalizarNumeroReceta(String numero, int maximo) {
        if (numero != null && numero.length() > maximo) {
            throw new IllegalArgumentException("El numero de receta supera el limite configurado.");
        }
        String normalizado = numero != null
                ? numero.trim().toUpperCase(java.util.Locale.ROOT).replaceAll("\\s+", "") : "";
        if (normalizado.length() > maximo) {
            throw new IllegalArgumentException("El numero de receta supera el limite configurado.");
        }
        return normalizado.length() == 0 ? null : normalizado;
    }
}
