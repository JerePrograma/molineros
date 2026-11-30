import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.action.DescargarOrdenMedicaCompraAction;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.service.BusquedaRequerimientoCompraServiceUtil;
import com.liferay.documentlibrary.service.DLLocalService;
import com.liferay.documentlibrary.service.DLLocalServiceUtil;
import com.liferay.portal.kernel.util.PortalClassLoaderUtil;
import com.liferay.portal.model.Role;
import com.liferay.portal.model.User;
import com.liferay.portal.model.impl.RoleImpl;
import com.liferay.portal.model.impl.UserImpl;
import com.liferay.portal.security.permission.PermissionChecker;
import com.liferay.portal.service.PermissionLocalService;
import com.liferay.portal.service.PermissionLocalServiceUtil;
import com.liferay.portal.service.ResourcePermissionLocalService;
import com.liferay.portal.service.ResourcePermissionLocalServiceUtil;
import com.liferay.portal.theme.ThemeDisplay;
import com.liferay.portal.util.Portal;
import com.liferay.portal.util.PortalUtil;
import com.liferay.portal.util.WebKeys;
import com.liferay.portlet.documentlibrary.model.impl.DLFileEntryImpl;
import com.liferay.portlet.documentlibrary.service.DLFileEntryLocalService;
import com.liferay.portlet.documentlibrary.service.DLFileEntryLocalServiceUtil;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import javax.imageio.ImageIO;
import javax.portlet.ActionRequest;
import javax.portlet.PortletRequest;
import javax.servlet.ServletOutputStream;
import javax.servlet.http.HttpServletResponse;

/** Action real, sin BD ni servidor. El perfil autorizado carece de VIEW directo en DL. */
public class ComprasDescargaOrdenMedicaActionTest extends ConfiguracionComprasDatosFixture implements InvocationHandler {
    private final RequerimientoCompra requerimiento = new RequerimientoCompra();
    private final RequerimientoCompraPresupuesto orden = new RequerimientoCompraPresupuesto();
    private final DLFileEntryImpl entry = new DLFileEntryImpl();
    private final ByteArrayOutputStream cuerpo = new ByteArrayOutputStream();
    private final byte[] png;
    private final Role rol = new RoleImpl();
    private final User usuario = new UserImpl() {
        public List<Role> getRoles() { return Collections.singletonList(rol); }
    };
    private final ThemeDisplay contexto = new ThemeDisplay() {
        public long getScopeGroupId() { return 20L; }
        public long getCompanyId() { return 10L; }
        public long getUserId() { return usuario.getUserId(); }
        public User getUser() { return usuario; }
    };
    private String fileId = "40";
    private int lecturas;
    private final Map<String, Object> cabeceras = new HashMap<String, Object>();
    private boolean visualizar = true;
    private Throwable error;
    private boolean revocarDuranteLectura;

    private ComprasDescargaOrdenMedicaActionTest() throws Exception {
        ByteArrayOutputStream imagen = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB), "png", imagen);
        png = imagen.toByteArray();
        requerimiento.setId(Integer.valueOf(55));
        requerimiento.setEstado(6);
        orden.setIdRequerimientoPresupuesto(Integer.valueOf(12));
        orden.setIdRequerimiento(requerimiento.getId());
        orden.setTipoDocumento(Integer.valueOf(RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_ORDEN_MEDICA));
        orden.setFechaDocumento(new Date(1000L));
        orden.setTitulo(WebKeysCompras.TITULO_ORDEN_MEDICA);
        orden.setNombreOriginal("receta.png");
        orden.setDlGroupId(Long.valueOf(20));
        orden.setDlFolderId(Long.valueOf(30));
        orden.setDlFileEntryId(Long.valueOf(40));
        orden.setDlFileUuid("uuid-orden");
        orden.setNombrePersistido("orden-prueba.png");
        entry.setUuid(orden.getDlFileUuid());
        entry.setName(orden.getNombrePersistido());
        entry.setCompanyId(10L);
        entry.setGroupId(20L);
        entry.setFolderId(30L);
        entry.setFileEntryId(40L);
        entry.setVersion(1.0);
        entry.setSize(png.length);
        usuario.setUserId(1L);
        usuario.setCompanyId(10L);
        rol.setName("Compras_AUTORIZAR");
        contexto.setSignedIn(true);
        contexto.setPermissionChecker(doble(PermissionChecker.class));
    }

    public static void main(String[] args) throws Exception {
        ImageIO.setUseCache(false);
        PortalClassLoaderUtil.setClassLoader(ComprasDescargaOrdenMedicaActionTest.class.getClassLoader());
        for (String perfil : new String[] {"Compras_AUTORIZAR", "ABM_COMPRAS", "VIEW_COMPRAS",
                "COTIZAR_COMPRAS", "ANULAR_COMPRAS"}) {
            ComprasDescargaOrdenMedicaActionTest caso = new ComprasDescargaOrdenMedicaActionTest();
            caso.rol.setName(perfil);
            caso.comprobar(true, 1);
        }
        ComprasDescargaOrdenMedicaActionTest descarga = new ComprasDescargaOrdenMedicaActionTest();
        descarga.visualizar = false;
        descarga.comprobar(true, 1);
        ComprasDescargaOrdenMedicaActionTest sinId = new ComprasDescargaOrdenMedicaActionTest();
        sinId.fileId = null;
        sinId.comprobar(true, 1);
        ComprasDescargaOrdenMedicaActionTest sinSesion = new ComprasDescargaOrdenMedicaActionTest();
        sinSesion.contexto.setSignedIn(false);
        sinSesion.comprobar(false, 0);
        ComprasDescargaOrdenMedicaActionTest sinRol = new ComprasDescargaOrdenMedicaActionTest();
        sinRol.rol.setName("OTRO");
        sinRol.comprobar(false, 0);
        ComprasDescargaOrdenMedicaActionTest fileAjeno = new ComprasDescargaOrdenMedicaActionTest();
        fileAjeno.fileId = "99";
        fileAjeno.comprobar(false, 0);
        ComprasDescargaOrdenMedicaActionTest invalido = new ComprasDescargaOrdenMedicaActionTest();
        invalido.fileId = "invalido";
        invalido.comprobar(false, 0);
        ComprasDescargaOrdenMedicaActionTest requerimientoAjeno = new ComprasDescargaOrdenMedicaActionTest();
        requerimientoAjeno.orden.setIdRequerimiento(Integer.valueOf(54));
        requerimientoAjeno.comprobar(false, 0);
        ComprasDescargaOrdenMedicaActionTest sitio = new ComprasDescargaOrdenMedicaActionTest();
        sitio.orden.setDlGroupId(Long.valueOf(21L));
        sitio.entry.setGroupId(21L);
        sitio.comprobar(false, 0);
        ComprasDescargaOrdenMedicaActionTest empresa = new ComprasDescargaOrdenMedicaActionTest();
        empresa.entry.setCompanyId(11L);
        empresa.comprobar(false, 0);
        ComprasDescargaOrdenMedicaActionTest baja = new ComprasDescargaOrdenMedicaActionTest();
        baja.orden.setBajaFecha(new Date());
        baja.comprobar(false, 0);
        ComprasDescargaOrdenMedicaActionTest revocada = new ComprasDescargaOrdenMedicaActionTest();
        revocada.revocarDuranteLectura = true;
        revocada.comprobar(false, 1);
        System.out.println("COMPRAS_DESCARGA_ORDEN_MEDICA_ACTION_OK casos=16");
    }

    public RequerimientoCompra getRequerimientoCompra(int id) {
        return requerimiento.getIdRequerimientoCompra() == id ? requerimiento : null;
    }

    public List<RequerimientoCompraPresupuesto> listarOrdenesMedicas(int id) {
        if (id != requerimiento.getIdRequerimientoCompra()) throw new AssertionError("Requerimiento inesperado");
        return Collections.singletonList(orden);
    }

    private <T> T doble(Class<T> clase) {
        return clase.cast(Proxy.newProxyInstance(clase.getClassLoader(), new Class[] {clase}, this));
    }

    private void comprobar(boolean concedida, int lecturasEsperadas) throws Exception {
        Field servicio = BusquedaRequerimientoCompraServiceUtil.class.getDeclaredField("instance");
        servicio.setAccessible(true);
        servicio.set(null, this);
        Field portal = PortalUtil.class.getDeclaredField("_portal");
        portal.setAccessible(true);
        portal.set(null, doble(Portal.class));
        // Ambas APIs de escritura de ACL rechazan cualquier invocacion.
        new PermissionLocalServiceUtil().setService(doble(PermissionLocalService.class));
        new ResourcePermissionLocalServiceUtil().setService(doble(ResourcePermissionLocalService.class));
        new DLFileEntryLocalServiceUtil().setService(doble(DLFileEntryLocalService.class));
        new DLLocalServiceUtil().setService(doble(DLLocalService.class));
        DescargarOrdenMedicaCompraAction action = new DescargarOrdenMedicaCompraAction() {
            protected void setForward(PortletRequest request, String forward) { }
        };
        action.processAction(null, null, null, doble(ActionRequest.class), null);
        if (lecturas != lecturasEsperadas || (error == null) != concedida) {
            throw new AssertionError("Lecturas=" + lecturas + ", esperadas=" + lecturasEsperadas, error);
        }
        if (concedida) {
            String esperado = visualizar ? "inline" : "attachment; filename=\"receta.png\"";
            if (!Arrays.equals(png, cuerpo.toByteArray()) || !esperado.equals(cabeceras.get("Content-Disposition"))
                    || !"image/png".equals(cabeceras.get("setContentType"))
                    || !Integer.valueOf(png.length).equals(cabeceras.get("setContentLength"))
                    || !"private, no-store, no-cache, must-revalidate".equals(cabeceras.get("Cache-Control"))
                    || !"no-cache".equals(cabeceras.get("Pragma")) || !Long.valueOf(0L).equals(cabeceras.get("Expires"))
                    || !"nosniff".equals(cabeceras.get("X-Content-Type-Options"))) {
                throw new AssertionError("La respuesta documental cambio los bytes o cabeceras: " + cabeceras);
            }
        } else if (cuerpo.size() != 0 || !cabeceras.isEmpty()) {
            throw new AssertionError("El rechazo escribio contenido o cabeceras de descarga");
        }
    }

    public Object invoke(Object proxy, Method method, Object[] args) {
        String op = method.getName();
        if ("getUser".equals(op)) return usuario;
        if ("getHttpServletResponse".equals(op)) return doble(HttpServletResponse.class);
        if ("sendError".equals(op)) { error = (Throwable) args[0]; return null; }
        if ("getAttribute".equals(op) && WebKeys.THEME_DISPLAY.equals(args[0])) return contexto;
        if ("getParameter".equals(op)) {
            if ("id_requerimiento_compra".equals(args[0])) return "55";
            if ("dl_file_entry_id".equals(args[0])) return fileId;
            if ("visualizar".equals(args[0])) return String.valueOf(visualizar);
        }
        if ("getDLFileEntry".equals(op) && Long.valueOf(40).equals(args[0])) return entry;
        if ("getFileEntry".equals(op) && Long.valueOf(30).equals(args[0]) && entry.getName().equals(args[1])) return entry;
        if ("hasOwnerPermission".equals(op) || "hasPermission".equals(op)) return Boolean.FALSE;
        if ("getFileAsStream".equals(op)) {
            if (!Arrays.asList(args).equals(Arrays.asList(new Object[] {
                    Long.valueOf(10), Long.valueOf(30), entry.getName(), Double.valueOf(1.0)}))) {
                throw new AssertionError("Se solicito contenido de otra entrada DL");
            }
            lecturas++;
            if (revocarDuranteLectura) orden.setBajaFecha(new Date());
            return new ByteArrayInputStream(png);
        }
        if ("setHeader".equals(op) || "setDateHeader".equals(op) || "setContentLength".equals(op) || "setContentType".equals(op)) {
            if ("setHeader".equals(op) || "setDateHeader".equals(op)) {
                cabeceras.put((String) args[0], args[1]);
            } else {
                cabeceras.put(op, args[0]);
            }
            return null;
        }
        if ("isCommitted".equals(op)) return Boolean.FALSE;
        if ("getOutputStream".equals(op)) return new ServletOutputStream() {
            public void write(int b) { cuerpo.write(b); }
        };
        throw new AssertionError("Llamada inesperada: " + method);
    }
}
