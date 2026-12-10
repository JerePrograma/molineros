import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.helper.NotificarAutorizacionCompraHelper;
import ar.com.ospim.compras.requerimientos.helper.CotizacionPrestadorMailHelper.AdjuntoOrdenMedica;
import com.liferay.portal.theme.ThemeDisplay;
import com.liferay.portal.SystemException;
import com.liferay.portal.dao.orm.hibernate.DynamicQueryFactoryImpl;
import com.liferay.portal.dao.orm.hibernate.DynamicQueryImpl;
import com.liferay.portal.dao.orm.hibernate.RestrictionsFactoryImpl;
import com.liferay.portal.kernel.dao.orm.DynamicQueryFactoryUtil;
import com.liferay.portal.kernel.dao.orm.RestrictionsFactoryUtil;
import org.hibernate.HibernateException;
import org.hibernate.impl.CriteriaImpl;
import ar.com.ospim.compras.requerimientos.documentos.DocumentoLibraryComprasHelper;
import com.liferay.documentlibrary.service.DLLocalService;
import com.liferay.documentlibrary.service.DLLocalServiceUtil;
import com.liferay.portal.kernel.util.PortalClassLoaderUtil;
import com.liferay.portal.security.permission.PermissionChecker;
import com.liferay.portlet.documentlibrary.NoSuchFileEntryException;
import com.liferay.portlet.documentlibrary.model.DLFileEntry;
import com.liferay.portlet.documentlibrary.model.DLFileVersion;
import com.liferay.portlet.documentlibrary.model.impl.DLFileEntryImpl;
import com.liferay.portlet.documentlibrary.model.impl.DLFileVersionImpl;
import com.liferay.portlet.documentlibrary.model.impl.DLFolderImpl;
import com.liferay.portlet.documentlibrary.service.DLFileEntryLocalService;
import com.liferay.portlet.documentlibrary.service.DLFileEntryLocalServiceUtil;
import com.liferay.portlet.documentlibrary.service.DLFileVersionLocalService;
import com.liferay.portlet.documentlibrary.service.DLFileVersionLocalServiceUtil;
import com.liferay.portlet.documentlibrary.service.DLFolderLocalService;
import com.liferay.portlet.documentlibrary.service.DLFolderLocalServiceUtil;
import com.liferay.portlet.documentlibrary.service.persistence.DLFileEntryPersistence;
import com.liferay.portlet.documentlibrary.service.persistence.DLFileEntryUtil;
import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;

/** Lector real de Compras sobre documentos, versiones y permisos DL simulados. */
public class ComprasRecuperacionOrdenMedicaDlTest implements InvocationHandler {
    private static final long GRUPO = 63L;
    private static final long EMPRESA = 42L;
    private static final long CARPETA_RP = 81L;
    private static final String TITULO = "790-ORDEN-MEDICA-2";
    private static final String NOMBRE = TITULO + " (1).jpg";
    private final Map<String, DLFileEntry> porNombre = new HashMap<String, DLFileEntry>();
    private final Map<String, List<DLFileEntry>> porTitulo = new HashMap<String, List<DLFileEntry>>();
    private final Map<String, List<DLFileVersion>> versiones = new HashMap<String, List<DLFileVersion>>();
    private final Map<String, byte[]> archivos = new HashMap<String, byte[]>();
    private final Set<Long> permitidos = new HashSet<Long>();
    private final List<String> lecturas = new ArrayList<String>();
    private int consultasRp;
    private int consultasVersiones;
    private SystemException falloCatalogo;
    private final DLFileEntry actual;
    private final PermissionChecker checker;
    private static int casos;

    private ComprasRecuperacionOrdenMedicaDlTest(byte[] vigente) {
        actual = entrada(90L, 73L, DocumentoLibraryComprasHelper.TITULO_ORDEN_MEDICA + " 31 2", vigente);
        checker = doble(PermissionChecker.class);
        new DLFileEntryLocalServiceUtil().setService(doble(DLFileEntryLocalService.class));
        new DLFileVersionLocalServiceUtil().setService(doble(DLFileVersionLocalService.class));
        new DLFolderLocalServiceUtil().setService(doble(DLFolderLocalService.class));
        new DLLocalServiceUtil().setService(doble(DLLocalService.class));
        new DLFileEntryUtil().setPersistence(doble(DLFileEntryPersistence.class));
    }

    private <T> T doble(Class<T> tipo) {
        return tipo.cast(Proxy.newProxyInstance(tipo.getClassLoader(), new Class[] {tipo}, this));
    }

    private static String clave(long carpeta, String nombre) {
        return carpeta + "/" + nombre;
    }

    private DLFileEntry entrada(long id, long carpeta, String titulo, byte[] contenido) {
        DLFileEntryImpl e = new DLFileEntryImpl();
        e.setFileEntryId(id);
        e.setCompanyId(EMPRESA);
        e.setGroupId(GRUPO);
        e.setFolderId(carpeta);
        e.setUserId(111L);
        e.setName("DLFE-" + id + ".jpg");
        e.setTitle(titulo);
        e.setUuid("uuid-" + id);
        e.setVersion(2.0);
        e.setSize(contenido.length);
        String clave = clave(carpeta, e.getName());
        porNombre.put(clave, e);
        String claveTitulo = clave(carpeta, titulo);
        List<DLFileEntry> mismoTitulo = porTitulo.get(claveTitulo);
        if (mismoTitulo == null) {
            mismoTitulo = new ArrayList<DLFileEntry>();
            porTitulo.put(claveTitulo, mismoTitulo);
        }
        mismoTitulo.add(e);
        archivos.put(clave + "/" + e.getVersion(), contenido);
        permitidos.add(Long.valueOf(id));
        return e;
    }

    private void version(DLFileEntry e, byte[] datos) {
        DLFileVersionImpl v = new DLFileVersionImpl();
        v.setFileVersionId(123L);
        v.setCompanyId(e.getCompanyId());
        v.setGroupId(e.getGroupId());
        v.setFolderId(e.getFolderId());
        v.setName(e.getName());
        v.setSize(datos.length);
        v.setVersion(1.0);
        String clave = clave(e.getFolderId(), e.getName());
        versiones.put(clave, Collections.<DLFileVersion>singletonList(v));
        archivos.put(clave + "/1.0", datos);
    }

    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        String op = method.getName();
        if ("getUserId".equals(op)) return Long.valueOf(111L);
        if ("getCompanyId".equals(op)) return Long.valueOf(EMPRESA);
        if ("isSignedIn".equals(op)) return Boolean.TRUE;
        if ("hasOwnerPermission".equals(op)) return Boolean.FALSE;
        if ("hasPermission".equals(op)) {
            return Boolean.valueOf(Long.valueOf(GRUPO).equals(args[0]) && DLFileEntry.class.getName().equals(args[1])
                    && "VIEW".equals(args[3]) && permitidos.contains(args[2]));
        }
        if ("getFolder".equals(op) && args.length == 3) {
            exigir(Long.valueOf(GRUPO).equals(args[0]) &&
                    Long.valueOf(WebKeysCompras.DOCUMENT_LIBRARY_PARENT_FOLDER_ID_COMPRAS).equals(args[1])
                    && "ReclamosPrestacionales".equals(args[2]), "Carpeta fuera del sitio de la orden");
            consultasRp++;
            DLFolderImpl carpeta = new DLFolderImpl();
            carpeta.setFolderId(CARPETA_RP);
            carpeta.setCompanyId(EMPRESA);
            carpeta.setGroupId(GRUPO);
            carpeta.setParentFolderId(WebKeysCompras.DOCUMENT_LIBRARY_PARENT_FOLDER_ID_COMPRAS);
            carpeta.setName("ReclamosPrestacionales");
            return carpeta;
        }
        if ("findByF_T".equals(op)) {
            throw new SystemException(new HibernateException("No Hibernate Session bound to thread"));
        }
        if ("dynamicQuery".equals(op)) {
            exigir(proxy instanceof DLFileEntryLocalService && args.length == 1,
                    "La consulta del catalogo debe entrar por el servicio transaccional");
            if (falloCatalogo != null) throw falloCatalogo;
            CriteriaImpl criterios = (CriteriaImpl) ((DynamicQueryImpl) args[0])
                    .getDetachedCriteria().getExecutableCriteria(null);
            exigir(DLFileEntryImpl.class.getName().equals(criterios.getEntityOrClassName()), "Modelo DL incorrecto");
            Set<String> filtros = new HashSet<String>();
            for (Iterator it = criterios.iterateExpressionEntries(); it.hasNext();) {
                CriteriaImpl.CriterionEntry entrada = (CriteriaImpl.CriterionEntry) it.next();
                filtros.add(entrada.getCriterion().toString());
            }
            exigir(filtros.size() == 2 && filtros.remove("folderId=" + CARPETA_RP),
                    "La consulta debe incluir la carpeta exacta: " + filtros);
            String titulo = filtros.contains("title=" + TITULO) ? TITULO : TITULO + " (1)";
            exigir(filtros.contains("title=" + titulo), "La consulta debe incluir el titulo exacto: " + filtros);
            List<DLFileEntry> entradas = porTitulo.get(clave(CARPETA_RP, titulo));
            return entradas == null ? Collections.emptyList() : entradas;
        }
        if ("getDLFileEntry".equals(op)) {
            for (DLFileEntry e : porNombre.values())
                if (Long.valueOf(e.getFileEntryId()).equals(args[0])) return e;
            throw new NoSuchFileEntryException();
        }
        if ("getFileEntry".equals(op) && args.length == 2) {
            DLFileEntry e = porNombre.get(clave(((Long) args[0]).longValue(), (String) args[1]));
            if (e == null) throw new NoSuchFileEntryException();
            return e;
        }
        if ("getFileVersions".equals(op)) {
            consultasVersiones++;
            String clave = clave(((Long) args[0]).longValue(), (String) args[1]);
            List<DLFileVersion> registros = versiones.get(clave);
            return registros == null ? Collections.emptyList() : registros;
        }
        if ("getFileAsStream".equals(op)) {
            exigir(Long.valueOf(EMPRESA).equals(args[0]), "Lectura de otra empresa");
            String clave = clave(((Long) args[1]).longValue(), (String) args[2]) + "/" + args[3];
            byte[] datos = archivos.get(clave);
            exigir(datos != null, "Lectura de archivo o version inexistente: " + clave);
            lecturas.add(clave);
            return new ByteArrayInputStream(datos);
        }
        throw new AssertionError("Llamada inesperada de servicios DL: " + method);
    }

    private static void exigir(boolean ok, String mensaje) {
        if (!ok) throw new AssertionError(mensaje);
    }

    private void devuelve(String nombre, byte[] esperado, long fuenteEsperada) throws Exception {
        DocumentoLibraryComprasHelper.OrdenMedicaContenido valor =
                DocumentoLibraryComprasHelper.leerOrdenMedicaValidada(actual, nombre, checker);
        exigir(Arrays.equals(esperado, valor.getContenido()), "No se recuperaron los bytes esperados");
        exigir("image/jpeg".equals(valor.getContentType()) && nombre.equals(valor.getNombreOriginal()),
                "La descarga debe conservar el tipo y nombre de la orden");
        DLFileEntry fuente = valor.getFuenteRecuperada();
        exigir(fuenteEsperada == 0L ? fuente == null : fuente != null && fuente.getFileEntryId() == fuenteEsperada,
                "La procedencia debe permitir que el notificador revalide el permiso");
        casos++;
    }

    private void rechaza(String nombre) throws Exception {
        try {
            DocumentoLibraryComprasHelper.leerOrdenMedicaValidada(actual, nombre, checker);
        } catch (DocumentoLibraryComprasHelper.OrdenMedicaIlegibleException falloEsperado) {
            casos++;
            return;
        }
        throw new AssertionError("El lector acepto una orden irrecuperable: " + nombre);
    }

    private void preparaAviso(byte[] esperado, long idFuente) throws Exception {
        final RequerimientoCompraPresupuesto orden = new RequerimientoCompraPresupuesto();
        orden.setIdRequerimientoPresupuesto(Integer.valueOf(5));
        orden.setIdRequerimiento(Integer.valueOf(31));
        orden.setTipoDocumento(Integer.valueOf(RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_ORDEN_MEDICA));
        orden.setFechaDocumento(new java.util.Date(1000L));
        orden.setTitulo(WebKeysCompras.TITULO_ORDEN_MEDICA);
        orden.setNombreOriginal(NOMBRE);
        orden.setNombrePersistido(actual.getName());
        orden.setDlFileUuid(actual.getUuid());
        orden.setDlFileEntryId(Long.valueOf(actual.getFileEntryId()));
        orden.setDlFolderId(Long.valueOf(actual.getFolderId()));
        orden.setDlGroupId(Long.valueOf(actual.getGroupId()));
        ThemeDisplay tema = new ThemeDisplay() {
            public long getScopeGroupId() { return GRUPO; }
            public long getCompanyId() { return EMPRESA; }
        };
        tema.setPermissionChecker(checker);
        class Notificador extends NotificarAutorizacionCompraHelper {
            protected List<RequerimientoCompraPresupuesto> obtenerOrdenes(int id) {
                exigir(id == 31, "Se consulto otra compra");
                return Collections.singletonList(orden);
            }
            List<AdjuntoOrdenMedica> preparar(ThemeDisplay contexto) throws Exception {
                return recuperarOrdenes(31, contexto);
            }
        }
        Notificador notificador = new Notificador();
        List<AdjuntoOrdenMedica> adjuntos = notificador.preparar(tema);
        exigir(adjuntos.size() == 1 && Arrays.equals(esperado, adjuntos.get(0).getContenido()),
                "La preparacion del aviso debe adjuntar la misma copia integra que la descarga");
        Field identidades = NotificarAutorizacionCompraHelper.class.getDeclaredField("identidadesPreparadas");
        identidades.setAccessible(true);
        Map<?, ?> preparadas = (Map<?, ?>) identidades.get(notificador);
        exigir(preparadas.size() == 2 && preparadas.containsKey(Long.valueOf(actual.getFileEntryId()))
                && preparadas.containsKey(Long.valueOf(idFuente)), "Falta revalidar el archivo recuperado antes de SMTP");
        casos++;
    }

    public static void main(String[] args) throws Exception {
        ImageIO.setUseCache(false);
        PortalClassLoaderUtil.setClassLoader(ComprasRecuperacionOrdenMedicaDlTest.class.getClassLoader());
        new DynamicQueryFactoryUtil().setDynamicQueryFactory(new DynamicQueryFactoryImpl());
        new RestrictionsFactoryUtil().setRestrictionsFactory(new RestrictionsFactoryImpl());
        byte[] a = ComprasCopiaIntegraOrdenMedicaTest.conComentario(ComprasImagenSefFixture.jpeg(),
                new byte[] {'A','\t','\n','\r',' ','\n','\t','Z'});
        byte[] b = ComprasCopiaIntegraOrdenMedicaTest.conComentario(ComprasImagenSefFixture.jpeg(),
                new byte[] {'A','\r','\r','\r',' ','\n','\t','Z'});
        byte[] daniado = ComprasCopiaIntegraOrdenMedicaTest.colapsarControles(a);
        exigir(!Arrays.equals(a, b) && Arrays.equals(daniado, ComprasCopiaIntegraOrdenMedicaTest.colapsarControles(b)),
                "El fixture debe plantear una ambiguedad real");
        ComprasRecuperacionOrdenMedicaDlTest sano = new ComprasRecuperacionOrdenMedicaDlTest(a);
        sano.permitidos.clear();
        sano.devuelve(NOMBRE, a, 0L);
        exigir(sano.lecturas.size() == 1 && sano.consultasRp == 0 && sano.consultasVersiones == 0,
                "Una orden sana se lee sin buscar originales adicionales");

        ComprasRecuperacionOrdenMedicaDlTest historico = new ComprasRecuperacionOrdenMedicaDlTest(daniado);
        historico.version(historico.actual, a);
        historico.devuelve("orden.jpg", a, 90L);
        exigir(historico.consultasRp == 0, "Un nombre sin referencia no autoriza buscar en los RP");

        ComprasRecuperacionOrdenMedicaDlTest rp = new ComprasRecuperacionOrdenMedicaDlTest(daniado);
        rp.entrada(92, CARPETA_RP, TITULO, a);
        rp.devuelve(NOMBRE, a, 92L);
        rp.preparaAviso(a, 92L);
        exigir(rp.consultasRp > 0, "Debe localizar el titulo en la carpeta correcta");

        ComprasRecuperacionOrdenMedicaDlTest historicoRp = new ComprasRecuperacionOrdenMedicaDlTest(daniado);
        DLFileEntry fuenteRp = historicoRp.entrada(92, CARPETA_RP, TITULO, ComprasImagenSefFixture.jpeg());
        historicoRp.version(fuenteRp, a);
        historicoRp.devuelve(NOMBRE, a, 92L);

        ComprasRecuperacionOrdenMedicaDlTest duplicado = new ComprasRecuperacionOrdenMedicaDlTest(daniado);
        duplicado.version(duplicado.actual, a);
        duplicado.entrada(92, CARPETA_RP, TITULO, a);
        duplicado.devuelve(NOMBRE, a, 90L);

        ComprasRecuperacionOrdenMedicaDlTest ambiguo = new ComprasRecuperacionOrdenMedicaDlTest(daniado);
        ambiguo.version(ambiguo.actual, a);
        ambiguo.entrada(92, CARPETA_RP, TITULO, b);
        ambiguo.rechaza(NOMBRE);

        ComprasRecuperacionOrdenMedicaDlTest ambiguoMismoTitulo = new ComprasRecuperacionOrdenMedicaDlTest(daniado);
        ambiguoMismoTitulo.entrada(92, CARPETA_RP, TITULO, a);
        ambiguoMismoTitulo.entrada(93, CARPETA_RP, TITULO, b);
        ambiguoMismoTitulo.rechaza(NOMBRE);

        ComprasRecuperacionOrdenMedicaDlTest denegado = new ComprasRecuperacionOrdenMedicaDlTest(daniado);
        denegado.entrada(92, CARPETA_RP, TITULO, a);
        denegado.permitidos.remove(Long.valueOf(92));
        denegado.rechaza(NOMBRE);
        exigir(denegado.lecturas.size() == 1, "DL no debe leer un candidato sin VIEW");

        ComprasRecuperacionOrdenMedicaDlTest duplicadoSinPermiso = new ComprasRecuperacionOrdenMedicaDlTest(daniado);
        duplicadoSinPermiso.entrada(92, CARPETA_RP, TITULO, a);
        DLFileEntry oculto = duplicadoSinPermiso.entrada(93, CARPETA_RP, TITULO, b);
        duplicadoSinPermiso.permitidos.remove(Long.valueOf(oculto.getFileEntryId()));
        duplicadoSinPermiso.rechaza(NOMBRE);
        exigir(!duplicadoSinPermiso.lecturas.contains(clave(CARPETA_RP, oculto.getName()) + "/2.0"),
                "Un duplicado sin permiso impide elegir y no debe leerse");

        ComprasRecuperacionOrdenMedicaDlTest historicoDenegado = new ComprasRecuperacionOrdenMedicaDlTest(daniado);
        historicoDenegado.version(historicoDenegado.actual, a);
        historicoDenegado.permitidos.clear();
        historicoDenegado.rechaza("orden.jpg");
        exigir(historicoDenegado.lecturas.size() == 1, "La version historica requiere permiso");

        ComprasRecuperacionOrdenMedicaDlTest falta = new ComprasRecuperacionOrdenMedicaDlTest(daniado);
        falta.rechaza(NOMBRE);

        ComprasRecuperacionOrdenMedicaDlTest catalogoCaido = new ComprasRecuperacionOrdenMedicaDlTest(daniado);
        catalogoCaido.entrada(92, CARPETA_RP, TITULO, a);
        catalogoCaido.falloCatalogo = new SystemException("Fallo simulado del catalogo");
        try {
            catalogoCaido.devuelve(NOMBRE, a, 92L);
            throw new AssertionError("El lector oculto la falla de infraestructura");
        } catch (SystemException esperado) {
            exigir(esperado == catalogoCaido.falloCatalogo && catalogoCaido.lecturas.size() == 1,
                    "Una consulta fallida debe conservar su causa y evitar la lectura de candidatos");
            casos++;
        }

        ComprasRecuperacionOrdenMedicaDlTest otro = new ComprasRecuperacionOrdenMedicaDlTest(daniado);
        otro.entrada(92, CARPETA_RP, TITULO, ComprasImagenSefFixture.jpeg());
        otro.rechaza(NOMBRE);

        ComprasRecuperacionOrdenMedicaDlTest otroSitio = new ComprasRecuperacionOrdenMedicaDlTest(daniado);
        otroSitio.entrada(92, CARPETA_RP, TITULO, a).setGroupId(GRUPO + 1);
        otroSitio.rechaza(NOMBRE);
        exigir(otroSitio.lecturas.size() == 1, "DL no debe leer contenido de otro sitio");

        ComprasRecuperacionOrdenMedicaDlTest sinReferencia = new ComprasRecuperacionOrdenMedicaDlTest(daniado);
        sinReferencia.entrada(92, CARPETA_RP, TITULO, a);
        sinReferencia.rechaza("orden.jpg");
        exigir(sinReferencia.consultasRp == 0, "No corresponde hacer una busqueda general por nombre");
        System.out.println("COMPRAS_ORDEN_MEDICA_RECUPERACION_DL_OK casos=" + casos);
    }
}
