import ar.com.ospim.autorizaciones.action.DescargarDocumentoCompraReclamoAction;
import ar.com.ospim.autorizaciones.beans.ReclamoPrestacional;
import ar.com.ospim.autorizaciones.services.ReclamoPrestacionServiceImpl;
import ar.com.ospim.autorizaciones.services.ReclamosPrestacionesServiceUtil;
import ar.com.ospim.autorizaciones.services.WebKeysAutorizaciones;
import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPedidoCotizacion;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraReclamoPrestacional;
import ar.com.ospim.compras.requerimientos.service.RequerimientoCompraReclamoPrestacionalServiceImpl;
import ar.com.ospim.compras.requerimientos.service.RequerimientoCompraReclamoPrestacionalServiceUtil;
import com.liferay.documentlibrary.service.DLLocalService;
import com.liferay.documentlibrary.service.DLLocalServiceUtil;
import com.liferay.portal.kernel.util.PortalClassLoaderUtil;
import com.liferay.portal.model.User;
import com.liferay.portal.security.permission.PermissionChecker;
import com.liferay.portal.service.PermissionLocalService;
import com.liferay.portal.service.PermissionLocalServiceUtil;
import com.liferay.portal.service.ResourcePermissionLocalService;
import com.liferay.portal.service.ResourcePermissionLocalServiceUtil;
import com.liferay.portal.struts.ActionConstants;
import com.liferay.portal.theme.ThemeDisplay;
import com.liferay.portal.util.Portal;
import com.liferay.portal.util.PortalUtil;
import com.liferay.portal.util.WebKeys;
import com.liferay.portlet.documentlibrary.model.impl.DLFileEntryImpl;
import com.liferay.portlet.documentlibrary.service.DLFileEntryLocalService;
import com.liferay.portlet.documentlibrary.service.DLFileEntryLocalServiceUtil;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.portlet.ActionRequest;
import javax.portlet.PortletRequest;
import javax.servlet.ServletOutputStream;
import javax.servlet.http.HttpServletResponse;

/** Action de descarga real; un proceso aislado con portal, consultas y almacen DL simulados. */
public class ComprasDocumentosRpPermisoTest {
    private static final int COMPRA = 107;
    private static final int RP = 203;
    private static final int ADJUDICADO = 311;
    private static final int ORDEN = 401;
    private static final int PRESUPUESTO = 402;
    private static final int PEDIDO = 403;
    private static final long GRUPO = 10136L;
    private static final String LECTOR = WebKeysAutorizaciones.ROL_CONSULTA_RECLAMOS_PRESTACIONALES;

    private final RequerimientoCompraReclamoPrestacional vinculacion = new RequerimientoCompraReclamoPrestacional();
    private final ReclamoPrestacional reclamo = new ReclamoPrestacional();
    private final RequerimientoCompraPresupuesto orden = documento(ORDEN, RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_ORDEN_MEDICA);
    private final RequerimientoCompraPresupuesto presupuesto = documento(PRESUPUESTO, RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_PRESUPUESTO);
    private final RequerimientoCompraPedidoCotizacion pedido = new RequerimientoCompraPedidoCotizacion();
    private final byte[] pdf;
    private final ByteArrayOutputStream cuerpo = new ByteArrayOutputStream();
    private final Map<String, Object> cabeceras = new HashMap<String, Object>();
    private User usuario = ComprasComparativaSincronizacionTest.usuario(LECTOR);
    private int solicitado;
    private long grupo = GRUPO;
    private int lecturas;
    private Throwable rechazo;
    private boolean cambioDuranteLectura;
    private int escenarios;
    private boolean termino;
    private boolean permisoNativo;

    public static void main(String[] args) throws Exception {
        PortalClassLoaderUtil.setClassLoader(ComprasDocumentosRpPermisoTest.class.getClassLoader());
        new ComprasDocumentosRpPermisoTest().probar();
    }

    private ComprasDocumentosRpPermisoTest() throws Exception {
        pdf = ComprasComparativaSincronizacionTest.pdfVacio();
        vinculacion.setIdRequerimientoCompra(COMPRA);
        vinculacion.setIdReclamoPrestacional(Integer.valueOf(RP));
        vinculacion.setEstado(WebKeysCompras.VINCULO_RECLAMO_VINCULADO);
        reclamo.setId(RP);
        pedido.setIdRequerimiento(Integer.valueOf(COMPRA));
        pedido.setIdPrestador(Integer.valueOf(ADJUDICADO));
        pedido.setIntento(Integer.valueOf(1));
        pedido.setDlGroupId(Long.valueOf(GRUPO));
        pedido.setDlFolderId(Long.valueOf(50));
        pedido.setDlFileEntryId(Long.valueOf(PEDIDO));
        pedido.setDlFileUuid("uuid-" + PEDIDO);
        pedido.setNombreOriginal("pedido.pdf");
        pedido.setNombrePersistido(PEDIDO + ".pdf");
        pedido.setTitulo("Pedido");
    }

    private static RequerimientoCompraPresupuesto documento(int id, int tipo) {
        RequerimientoCompraPresupuesto d = new RequerimientoCompraPresupuesto();
        d.setIdRequerimiento(Integer.valueOf(COMPRA));
        d.setIdRequerimientoPresupuesto(Integer.valueOf(id));
        d.setTipoDocumento(Integer.valueOf(tipo));
        d.setFechaDocumento(new Date());
        if (tipo == RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_PRESUPUESTO) d.setIdPrestador(Integer.valueOf(ADJUDICADO));
        d.setDlGroupId(Long.valueOf(GRUPO));
        d.setDlFolderId(Long.valueOf(50));
        d.setDlFileEntryId(Long.valueOf(id));
        d.setDlFileUuid("uuid-" + id);
        d.setNombreOriginal("adjunto.pdf");
        d.setNombrePersistido(id + ".pdf");
        d.setTitulo(tipo == RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_ORDEN_MEDICA ? WebKeysCompras.TITULO_ORDEN_MEDICA : "Presupuesto");
        return d;
    }

    private void probar() throws Exception {
        instalarDatos();
        new com.liferay.portal.kernel.util.FileUtil().setFile(com.liferay.portal.util.FileImpl.getInstance());
        instalarPortal();
        ejecutar(ORDEN, true, 1, "orden medica sin VIEW nativo");
        ejecutar(PRESUPUESTO, true, 1, "presupuesto adjudicado sin VIEW nativo");
        ejecutar(PEDIDO, true, 1, "pedido adjudicado sin VIEW nativo");
        ejecutar(999, false, 0, "documento ajeno");
        reclamo.setBaja_fecha(new Date());
        ejecutar(ORDEN, false, 0, "RP de baja");
        reclamo.setBaja_fecha(null);
        vinculacion.setBajaFecha(new Date());
        ejecutar(ORDEN, false, 0, "vinculo de baja");
        vinculacion.setBajaFecha(null);
        grupo++;
        ejecutar(PEDIDO, false, 0, "sitio distinto");
        grupo = GRUPO;
        usuario = ComprasComparativaSincronizacionTest.usuario(WebKeysAutorizaciones.ROL_REABRIR_RECLAMO_PRESTACIONAL);
        ejecutar(ORDEN, false, 0, "reapertura sin VIEW nativo");
        permisoNativo = true;
        ejecutar(ORDEN, true, 1, "reapertura con VIEW nativo");
        usuario = ComprasComparativaSincronizacionTest.usuario("AUTORIZAR_COMPRAS");
        ejecutar(ORDEN, false, 0, "sin permiso RP");
        usuario = ComprasComparativaSincronizacionTest.usuario(LECTOR);
        permisoNativo = false;
        cambioDuranteLectura = true;
        ejecutar(PEDIDO, false, 1, "retiro del adjudicado durante lectura");
        System.out.println("DOCUMENTOS_RP_PERMISO_OK escenarios=" + escenarios);
    }

    private void instalarDatos() throws Exception {
        ComprasFuenteDatosFixture datos = new ComprasFuenteDatosFixture() {
            public List<RequerimientoCompraPresupuesto> listarOrdenesMedicas(int id) {
                exigir(id == COMPRA, "Consulta de otra compra");
                return Collections.singletonList(orden);
            }
            public List<Integer> listarPrestadoresAdjudicados(int id) {
                exigir(id == COMPRA, "Adjudicado de otra compra");
                return Collections.singletonList(Integer.valueOf(ADJUDICADO));
            }
            public List<RequerimientoCompraPresupuesto> listarPresupuestosPrestador(int id, int prestador) {
                exigir(id == COMPRA && prestador == ADJUDICADO, "Presupuesto ajeno");
                return Collections.singletonList(presupuesto);
            }
            public RequerimientoCompraPedidoCotizacion getPedidoCotizacionPrestador(int id, int prestador) {
                exigir(id == COMPRA && prestador == ADJUDICADO, "Pedido ajeno");
                return cambioDuranteLectura && ComprasDocumentosRpPermisoTest.this.lecturas > 0 ? null : pedido;
            }
        };
        datos.cargarConfiguracionPrueba();
        datos.instalar();
        ComprasComparativaSincronizacionTest.reemplazarCampo(ReclamosPrestacionesServiceUtil.class, "instance",
                new ReclamoPrestacionServiceImpl() {
                    public ReclamoPrestacional getReclamoPrestacional(int id) { return id == RP ? reclamo : null; }
                });
        ComprasComparativaSincronizacionTest.reemplazarCampo(RequerimientoCompraReclamoPrestacionalServiceUtil.class, "instance",
                new RequerimientoCompraReclamoPrestacionalServiceImpl() {
                    public RequerimientoCompraReclamoPrestacional obtenerPorRequerimiento(int id) {
                        return id == COMPRA ? vinculacion : null;
                    }
                    public List<RequerimientoCompraReclamoPrestacional> listarPorReclamoPrestacional(int id, String estado) {
                        return id == RP ? Collections.singletonList(vinculacion) : Collections.<RequerimientoCompraReclamoPrestacional>emptyList();
                    }
                });
    }

    private void instalarPortal() throws Exception {
        InvocationHandler permisosPersistidos = new InvocationHandler() {
            public Object invoke(Object obj, Method metodo, Object[] args) {
                throw new AssertionError("La lectura intento operar sobre permisos persistidos: " + metodo.getName());
            }
        };
        ComprasComparativaSincronizacionTest.reemplazarServicio(PermissionLocalServiceUtil.class,
                ComprasComparativaSincronizacionTest.proxy(PermissionLocalService.class, permisosPersistidos));
        ComprasComparativaSincronizacionTest.reemplazarServicio(ResourcePermissionLocalServiceUtil.class,
                ComprasComparativaSincronizacionTest.proxy(ResourcePermissionLocalService.class, permisosPersistidos));
        InvocationHandler archivos = new InvocationHandler() {
            public Object invoke(Object obj, Method metodo, Object[] args) {
                String operacion = metodo.getName();
                if ("getDLFileEntry".equals(operacion) || "getFileEntry".equals(operacion)) {
                    long id = solicitado;
                    if ("getDLFileEntry".equals(operacion)) id = ((Long) args[0]).longValue();
                    DLFileEntryImpl archivo = new DLFileEntryImpl();
                    archivo.setFileEntryId(id);
                    archivo.setCompanyId(usuario.getCompanyId());
                    archivo.setFolderId(50L);
                    archivo.setGroupId(GRUPO);
                    archivo.setUuid("uuid-" + id);
                    archivo.setName(id + ".pdf");
                    archivo.setSize(pdf.length);
                    archivo.setVersion(1.0D);
                    return archivo;
                }
                if ("getFileAsStream".equals(operacion)) {
                    exigir((solicitado + ".pdf").equals(args[2]), "Lectura de contenido ajeno");
                    lecturas++;
                    return new ByteArrayInputStream(pdf);
                }
                throw new AssertionError("Operacion de Document Library inesperada: " + operacion);
            }
        };
        ComprasComparativaSincronizacionTest.reemplazarServicio(DLFileEntryLocalServiceUtil.class,
                ComprasComparativaSincronizacionTest.proxy(DLFileEntryLocalService.class, archivos));
        ComprasComparativaSincronizacionTest.reemplazarServicio(DLLocalServiceUtil.class,
                ComprasComparativaSincronizacionTest.proxy(DLLocalService.class, archivos));
        final HttpServletResponse respuesta = (HttpServletResponse) ComprasComparativaSincronizacionTest.proxy(
                HttpServletResponse.class, new InvocationHandler() {
                    public Object invoke(Object obj, Method metodo, Object[] args) {
                        String operacion = metodo.getName();
                        if ("setHeader".equals(operacion) || "setDateHeader".equals(operacion)) {
                            cabeceras.put((String) args[0], args[1]);
                        } else if ("setContentType".equals(operacion)) {
                            cabeceras.put("Content-Type", args[0]);
                        } else if ("setContentLength".equals(operacion)) {
                            cabeceras.put("Content-Length", args[0]);
                        }
                        if ("getOutputStream".equals(operacion)) return new ServletOutputStream() {
                            public void write(int b) { cuerpo.write(b); }
                        };
                        return ComprasComparativaSincronizacionTest.valorDefecto(metodo.getReturnType());
                    }
                });
        ComprasComparativaSincronizacionTest.reemplazarCampo(PortalUtil.class, "_portal",
                ComprasComparativaSincronizacionTest.proxy(Portal.class, new InvocationHandler() {
                    public Object invoke(Object obj, Method metodo, Object[] args) {
                        if ("getUser".equals(metodo.getName())) return usuario;
                        if ("getHttpServletResponse".equals(metodo.getName())) return respuesta;
                        if ("sendError".equals(metodo.getName())) rechazo = (Throwable) args[0];
                        return ComprasComparativaSincronizacionTest.valorDefecto(metodo.getReturnType());
                    }
                }));
    }

    private void ejecutar(int idDocumento, boolean esperado, int lecturasEsperadas, String caso) throws Exception {
        solicitado = idDocumento;
        rechazo = null;
        lecturas = 0;
        termino = false;
        cuerpo.reset();
        cabeceras.clear();
        final ThemeDisplay contexto = new ThemeDisplay() {
            public long getCompanyId() { return usuario.getCompanyId(); }
            public long getScopeGroupId() { return grupo; }
        };
        contexto.setPermissionChecker((PermissionChecker) ComprasComparativaSincronizacionTest.proxy(PermissionChecker.class,
                new InvocationHandler() {
                    public Object invoke(Object obj, Method metodo, Object[] args) {
                        if ("hasPermission".equals(metodo.getName())) return Boolean.valueOf(permisoNativo && "VIEW".equals(args[args.length - 1]));
                        if ("getUserId".equals(metodo.getName())) return Long.valueOf(usuario.getUserId());
                        if ("getCompanyId".equals(metodo.getName())) return Long.valueOf(usuario.getCompanyId());
                        return ComprasComparativaSincronizacionTest.valorDefecto(metodo.getReturnType());
                    }
                }));
        ActionRequest peticion = (ActionRequest) ComprasComparativaSincronizacionTest.proxy(ActionRequest.class,
                new InvocationHandler() {
                    public Object invoke(Object obj, Method metodo, Object[] args) {
                        if ("getAttribute".equals(metodo.getName()) && WebKeys.THEME_DISPLAY.equals(args[0])) return contexto;
                        if ("getParameter".equals(metodo.getName())) {
                            if ("id_reclamo_prestacional".equals(args[0])) return String.valueOf(RP);
                            if ("id_requerimiento_presupuesto".equals(args[0])) return String.valueOf(solicitado);
                            if (WebKeysCompras.PARAM_TIPO_DOCUMENTO_COMPRA_RECLAMO.equals(args[0]) && solicitado == PEDIDO) {
                                return WebKeysCompras.DOCUMENTO_COMPRA_RECLAMO_PEDIDO_COTIZACION;
                            }
                        }
                        return ComprasComparativaSincronizacionTest.valorDefecto(metodo.getReturnType());
                    }
                });
        new DescargarDocumentoCompraReclamoAction() {
            protected void setForward(PortletRequest request, String destino) {
                exigir(ActionConstants.COMMON_NULL.equals(destino), "Forward inesperado");
                termino = true;
            }
        }.processAction(null, null, null, peticion, null);
        if (esperado && rechazo != null) throw new Exception(caso, rechazo);
        exigir((rechazo == null) == esperado && termino == esperado && lecturas == lecturasEsperadas, caso);
        exigir(esperado ? Arrays.equals(pdf, cuerpo.toByteArray()) : cuerpo.size() == 0, caso + ": bytes incorrectos");
        if (esperado) {
            String nombre = solicitado == PEDIDO ? "pedido.pdf" : "adjunto.pdf";
            exigir(("attachment; filename=\"" + nombre + "\"").equals(cabeceras.get("Content-Disposition")), caso + ": nombre");
            exigir("application/pdf".equals(cabeceras.get("Content-Type"))
                    && Integer.valueOf(pdf.length).equals(cabeceras.get("Content-Length")), caso + ": tipo o longitud");
            exigir("private, no-store, no-cache, must-revalidate".equals(cabeceras.get("Cache-Control"))
                    && "no-cache".equals(cabeceras.get("Pragma")) && Long.valueOf(0L).equals(cabeceras.get("Expires"))
                    && "nosniff".equals(cabeceras.get("X-Content-Type-Options")), caso + ": cache o nosniff");
        } else {
            exigir(cabeceras.isEmpty(), caso + ": se enviaron cabeceras de descarga tras el rechazo");
        }
        escenarios++;
    }

    private static void exigir(boolean condicion, String mensaje) {
        if (!condicion) throw new AssertionError(mensaje);
    }
}
