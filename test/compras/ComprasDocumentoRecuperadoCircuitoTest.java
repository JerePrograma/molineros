import ar.com.ospim.autorizaciones.beans.ReclamoPrestacional;
import ar.com.ospim.autorizaciones.services.ReclamoPrestacionServiceImpl;
import ar.com.ospim.autorizaciones.services.ReclamosPrestacionesServiceUtil;
import ar.com.ospim.autorizaciones.services.WebKeysAutorizaciones;
import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.action.EditarRequerimientoCompraAction;
import ar.com.ospim.compras.requerimientos.action.UploadPresupuestosComprasAction;
import ar.com.ospim.compras.requerimientos.action.RequerimientoCompraComparativaAction;
import com.liferay.portal.util.Portal;
import com.liferay.portal.util.PortalUtil;
import ar.com.ospim.compras.requerimientos.beans.*;
import ar.com.ospim.compras.requerimientos.helper.*;
import ar.com.ospim.compras.requerimientos.service.*;
import com.liferay.documentlibrary.service.*;
import com.liferay.lock.model.Lock;
import com.liferay.portal.kernel.upload.UploadPortletRequest;
import com.liferay.portal.kernel.util.PortalClassLoaderUtil;
import com.liferay.portal.model.User;
import com.liferay.portal.security.permission.PermissionChecker;
import com.liferay.portal.service.*;
import com.liferay.portal.theme.ThemeDisplay;
import com.liferay.portal.util.WebKeys;
import com.liferay.portlet.documentlibrary.NoSuchFileEntryException;
import com.liferay.portlet.documentlibrary.NoSuchFolderException;
import com.liferay.portlet.documentlibrary.model.*;
import com.liferay.portlet.documentlibrary.model.impl.*;
import com.liferay.portlet.documentlibrary.service.*;
import com.lowagie.text.Document;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfWriter;
import java.io.*;
import java.lang.reflect.*;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.sql.*;
import java.util.*;
import javax.portlet.*;

/** POST real y tres lectores reales. Solo se sustituyen el contenedor portlet, JDBC y los servicios DL. */
public class ComprasDocumentoRecuperadoCircuitoTest implements InvocationHandler {
    private final int id, rp, presupuesto;
    private static final long GRUPO = 12345L, EMPRESA = 1L, CARPETA = 60L;
    private static final int GANADOR = 27;
    private final RequerimientoCompra req = RequerimientoCompra.paraMapeo();
    private final RequerimientoCompraReclamoPrestacional vinculo = new RequerimientoCompraReclamoPrestacional();
    private final List<RequerimientoCompraPresupuesto> originales = new ArrayList<RequerimientoCompraPresupuesto>();
    private final Map<Long,DLFileEntry> entradas = new HashMap<Long,DLFileEntry>();
    private final Map<String,byte[]> archivos = new HashMap<String,byte[]>();
    private final ServiceContext servicio = new ServiceContext();
    private User actor;
    private long grupo = GRUPO, empresa = EMPRESA;
    private boolean vista = true, difiere, aviso, oc, fallaLectura, bloqueado;
    private int commits, rollbacks, altas, bajas, transacciones;
    private static final long CARPETA_OFERTAS = 61L;
    private boolean probarOferta, fallarAsociacion, perderRespuestaCommit, perderRespuestaAltaDL;
    private int prestadorAdmisible=GANADOR;
    private String nombreComercial="oferta-comercial.pdf";
    private DLFileEntry ofertaCreada;
    private RequerimientoCompraPresupuesto asociacionPendiente;
    private boolean adjudicacionPendiente;
    private DLFileEntry canonico;
    private Lock lock;
    private File subida;
    private byte[] comparativa;
    private String firma;
    private String metodo = "POST", tipo = "multipart/form-data; boundary=prueba";
    private static int pruebas;
    private boolean conOfertasEstructuradas;
    private BigDecimal ofertaGanadora;
    private BigDecimal ofertaAlternativa = new BigDecimal("125.00");
    private int actualizaciones;
    private boolean faltaOfertaGanadora;
    private boolean fallarRenglones;
    private boolean reemplazoPendiente;
    private RequerimientoCompraComparativa ofertaPorConfirmar;

    ComprasDocumentoRecuperadoCircuitoTest(int id, int rp, int presupuesto) {
        this.id = id; this.rp = rp; this.presupuesto = presupuesto;
    }
    public static void main(String[] args) throws Exception {
        PortalClassLoaderUtil.setClassLoader(ComprasDocumentoRecuperadoCircuitoTest.class.getClassLoader());
        new ComprasDocumentoRecuperadoCircuitoTest(75,92,777).probarCargaIntegralRp(false, false);
        new ComprasDocumentoRecuperadoCircuitoTest(76,93,777).probarCargaIntegralRp(false, true);
        new ComprasDocumentoRecuperadoCircuitoTest(77,94,777).probarCargaIntegralRp(true, false);
        System.out.println("PRESUPUESTO_RP_INTEGRAL_OK checks=" + pruebas);
        if (args.length == 1 && "presupuesto".equals(args[0])) return;
        new ComprasDocumentoRecuperadoCircuitoTest(17,58249,38).probarAperturaAutomatica();
        new ComprasDocumentoRecuperadoCircuitoTest(62,83,8).probarPresupuestoRp(true);
        new ComprasDocumentoRecuperadoCircuitoTest(63,84,9).probarPresupuestoRp(false);
        new ComprasDocumentoRecuperadoCircuitoTest(64,85,10).probarResultadoIncierto();
        new ComprasDocumentoRecuperadoCircuitoTest(65,86,11).probarAltaDlIncierta();
        System.out.println("PRESUPUESTO_RP_POST_OK checks=" + pruebas);
        new ComprasDocumentoRecuperadoCircuitoTest(66,87,12).probarActualizacionComparativa();
        new ComprasDocumentoRecuperadoCircuitoTest(61,82,7).probarAdjudicado();
        new ComprasDocumentoRecuperadoCircuitoTest(1186,66720,34).probar();
        new ComprasDocumentoRecuperadoCircuitoTest(1226,66999,115).probar();
        System.out.println("COMPARATIVA_DOCUMENTAL_POST_LECTORES_OK checks=" + pruebas + " sin SMTP ni conexion a base de datos");
    }
    private static void exigir(boolean ok, String caso) {
        if (!ok) throw new AssertionError(caso);
        pruebas++; System.out.println("OK " + caso);
    }
    private static Object proxy(Class tipo, InvocationHandler manejador) {
        return Proxy.newProxyInstance(tipo.getClassLoader(), new Class[] {tipo}, manejador);
    }
    private static void inyectar(Class tipo, String atributo, Object valor) throws Exception {
        Field campo = tipo.getDeclaredField(atributo); campo.setAccessible(true);
        if (Modifier.isFinal(campo.getModifiers())) {
            Field mods = Field.class.getDeclaredField("modifiers"); mods.setAccessible(true);
            mods.setInt(campo, campo.getModifiers() & ~Modifier.FINAL);
        }
        campo.set(null, valor);
    }
    private void inyectarServicio(Class util, Class interfaz) throws Exception {
        inyectar(util, "_service", proxy(interfaz, this));
    }
    private void preparar() throws Exception {
        Datos datos = new Datos(); datos.cargarConfiguracionPrueba(); datos.instalar();
        actor = usuario("rol_abm_prueba");
        servicio.setUserId(actor.getUserId()); servicio.setScopeGroupId(GRUPO); servicio.setCompanyId(EMPRESA);
        req.setIdRequerimientoCompra(id); req.setEstado(44); req.setSectorDescripcion("FARMACIA");
        RequerimientoCompraDetalle d = new RequerimientoCompraDetalle();
        d.setId(Integer.valueOf(50)); d.setIdPrestacion(Integer.valueOf(32));
        d.setIdPrestador(Integer.valueOf(GANADOR)); d.setDescripcionItem("Presentacion sintetica");
        d.setCantidad(Integer.valueOf(1)); d.setPrecioUnitarioEstimado(BigDecimal.TEN);
        req.setDetalles(Collections.singletonList(d)); datos.requerimientos.put(Integer.valueOf(id), req);
        vinculo.setIdRequerimientoCompra(id); vinculo.setIdReclamoPrestacional(Integer.valueOf(rp));
        vinculo.setEstado(WebKeysCompras.VINCULO_RECLAMO_VINCULADO);
        final ReclamoPrestacional reclamo = new ReclamoPrestacional(); reclamo.setId(rp);
        inyectar(RequerimientoCompraReclamoPrestacionalServiceUtil.class,"instance",new RequerimientoCompraReclamoPrestacionalServiceImpl(){
            public boolean tieneRectificacionAdjudicado(int codigo) { return false; }
            public RequerimientoCompraReclamoPrestacional obtenerPorRequerimiento(int codigo){return codigo == id ? vinculo : null;}
        });
        inyectar(ReclamosPrestacionesServiceUtil.class,"instance",new ReclamoPrestacionServiceImpl(){
            public ReclamoPrestacional getReclamoPrestacional(int codigo){return codigo == rp ? reclamo : null;}
        });
        inyectar(EditarRequerimientoCompraServiceUtil.class,"instance",new EditarRequerimientoCompraServiceImpl(){
            public Transaccion abrirTransaccion() throws Exception {
                transacciones++;
                Constructor<Transaccion> constructor = Transaccion.class.getDeclaredConstructor(EditarRequerimientoCompraServiceImpl.class,Connection.class);
                constructor.setAccessible(true);
                return constructor.newInstance(this,(Connection)proxy(Connection.class,ComprasDocumentoRecuperadoCircuitoTest.this));
            }
        });
        inyectar(RequerimientoCompraComparativaServiceUtil.class,"service",new RequerimientoCompraComparativaServiceImpl(){
            public List<RequerimientoCompraComparativa> listar(int codigo) { return ofertasConPresupuestos(codigo); }
            public List<RequerimientoCompraComparativa> listar(Connection con, int codigo, int prestador) {
                if (prestador <= 0) return ofertasConPresupuestos(codigo);
                List<RequerimientoCompraComparativa> resultado = new ArrayList<RequerimientoCompraComparativa>();
                for (RequerimientoCompraComparativa oferta : ofertasEstructuradas(codigo)) {
                    if (oferta.getIdPrestador() == prestador) resultado.add(oferta);
                }
                if (resultado.isEmpty() && codigo == id) {
                    RequerimientoCompraComparativa nueva = RequerimientoCompraComparativa.paraMapeo();
                    nueva.setIdRequerimiento(codigo);
                    nueva.setIdPrestador(prestador);
                    nueva.setPrestador("Oferente de prueba " + prestador);
                    resultado.add(nueva);
                }
                return resultado;
            }
            public List<RequerimientoCompraDetalle> listarOmitidosOfertados(int codigo, int prestador) {
                return Collections.emptyList();
            }
            public void guardarDatos(Connection con, List<RequerimientoCompraComparativa> ofertas,
                    List<Integer> vaciados, String usuario) {
                if (!bloqueado || ofertas.size() != 1 || ofertas.get(0).getIdPrestador() != GANADOR
                        || !vaciados.isEmpty() || !actor.getScreenName().equals(usuario)) {
                    throw new AssertionError("Guardado de oferta historica sin bloqueo o ajeno al formulario");
                }
                if (fallarRenglones) throw new IllegalStateException("FALLO_PRUEBA_RENGLONES");
                ofertaPorConfirmar = ofertas.get(0);
            }
            public List<RequerimientoCompraComparativa> listarParaRecuperacion(int codigo) { return ofertasEstructuradas(codigo); }
            public List<RequerimientoCompraComparativa> listarParaRecuperacion(Connection con,int codigo) { return ofertasEstructuradas(codigo); }
        });
        inyectarServicio(DLFolderLocalServiceUtil.class, DLFolderLocalService.class);
        inyectarServicio(DLFileEntryLocalServiceUtil.class, DLFileEntryLocalService.class);
        inyectarServicio(DLLocalServiceUtil.class, DLLocalService.class);
        inyectarServicio(DLFileEntryServiceUtil.class, DLFileEntryService.class);
        inyectarServicio(RoleLocalServiceUtil.class, RoleLocalService.class);
        original(presupuesto,GANADOR); original(presupuesto+200,28);
        comparativa = pdf("Comparativa documental sintetica de requerimiento " + id + " RP " + rp);
        subida = File.createTempFile("comparativa-prueba-", ".pdf");
        Files.write(subida.toPath(), comparativa);
    }
    private List<RequerimientoCompraComparativa> ofertasEstructuradas(int codigo) {
        List<RequerimientoCompraComparativa> ofertas = new ArrayList<RequerimientoCompraComparativa>();
        if (!conOfertasEstructuradas || codigo != id) return ofertas;
        for (int prestador : new int[] {GANADOR, 28}) {
            if (faltaOfertaGanadora && prestador == GANADOR) continue;
            RequerimientoCompraComparativa cotizacion = RequerimientoCompraComparativa.paraMapeo();
            cotizacion.setIdComparativa(prestador + 100);
            cotizacion.setIdRequerimiento(id);
            cotizacion.setIdPrestador(prestador);
            cotizacion.setPrestador("Oferente de prueba " + prestador);
            RequerimientoCompraComparativaDetalle renglon = new RequerimientoCompraComparativaDetalle();
            renglon.setIdDetalle(prestador + 200);
            renglon.setIdPrestacion(32);
            renglon.setCantidad(Integer.valueOf(1));
            renglon.setImporteUnitario(prestador == GANADOR ? ofertaGanadora : ofertaAlternativa);
            cotizacion.getDetalles().add(renglon);
            ofertas.add(cotizacion);
        }
        return ofertas;
    }

    private List<RequerimientoCompraComparativa> ofertasConPresupuestos(int codigo) {
        List<RequerimientoCompraComparativa> ofertas = ofertasEstructuradas(codigo);
        Set<Integer> conDocumento = new HashSet<Integer>();
        for (RequerimientoCompraPresupuesto documento : originales) {
            if (documento.isActivo()) conDocumento.add(documento.getIdPrestador());
        }
        Iterator<RequerimientoCompraComparativa> it = ofertas.iterator();
        while (it.hasNext()) {
            if (!conDocumento.contains(Integer.valueOf(it.next().getIdPrestador()))) it.remove();
        }
        if (faltaOfertaGanadora && codigo == id) {
            RequerimientoCompraComparativa sinRenglones = RequerimientoCompraComparativa.paraMapeo();
            sinRenglones.setIdRequerimiento(id);
            sinRenglones.setIdPrestador(GANADOR);
            sinRenglones.setPrestador("Oferente de prueba " + GANADOR);
            ofertas.add(sinRenglones);
        }
        return ofertas;
    }

    private class Datos extends ComprasFuenteDatosFixture {
        public String getHuellaPreparacionAutorizacion(int codigo){return "base-" + codigo;}
        public String getHuellaPreparacionAutorizacion(Connection con,int codigo){return getHuellaPreparacionAutorizacion(codigo);}
        public RequerimientoCompraPresupuesto bloquearDocumento(Connection con, int compra, int doc) {
            if (bloqueado && compra == id) {
                for (RequerimientoCompraPresupuesto p : originales) {
                    if (p.getIdRequerimientoPresupuesto().intValue() == doc) return p;
                }
            }
            return null;
        }
        public List<RequerimientoCompraPresupuesto> listarPresupuestos(int codigo){return originales;}
        public List<RequerimientoCompraPresupuesto> listarPresupuestos(Connection con,int codigo){return originales;}
        public List<RequerimientoCompraDetalle> getDetalles(int codigo){return req.getDetalles();}
        public List<RequerimientoCompraDetalle> getDetallesPersistidos(Connection con,int codigo){return req.getDetalles();}
    }
    private User usuario(String nombre) {
        final com.liferay.portal.model.Role rol = new com.liferay.portal.model.impl.RoleImpl(); rol.setName(nombre);
        User u = new com.liferay.portal.model.impl.UserImpl(){
            public List<com.liferay.portal.model.Role> getRoles(){return Collections.singletonList(rol);}
        };
        u.setUserId(501L); u.setCompanyId(EMPRESA); u.setScreenName("operador-prueba"); return u;
    }
    private byte[] pdf(String titulo) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(); PdfWriter.getInstance(doc,out);
        doc.open(); doc.add(new Paragraph(titulo)); doc.close(); return out.toByteArray();
    }
    private void original(int codigo, int prestador) throws Exception {
        String titulo = WebKeysCompras.getPrefijoDocumentoRequerimientoCompra(id) + codigo;
        byte[] bytes = pdf("Original sintetico " + codigo);
        DLFileEntry e = entrada(codigo,titulo,"",bytes);
        RequerimientoCompraPresupuesto p = new RequerimientoCompraPresupuesto();
        p.setIdRequerimiento(Integer.valueOf(id)); p.setIdRequerimientoPresupuesto(Integer.valueOf(codigo));
        p.setTipoDocumento(Integer.valueOf(1)); p.setIdPrestador(Integer.valueOf(prestador));
        p.setDlFileEntryId(Long.valueOf(codigo));p.setDlGroupId(Long.valueOf(GRUPO));p.setDlFolderId(Long.valueOf(CARPETA));
        p.setDlFileUuid(e.getUuid());p.setTitulo(titulo);p.setNombrePersistido(e.getName());p.setNombreOriginal("original.pdf");
        originales.add(p);
    }
    private DLFileEntry entrada(long codigo,String titulo,String descripcion,byte[] bytes){
        DLFileEntry e = new DLFileEntryImpl();e.setFileEntryId(codigo);e.setCompanyId(EMPRESA);e.setFolderId(CARPETA);
        e.setGroupId(GRUPO);e.setName("DLFE-"+codigo+".pdf");e.setUuid("uuid-"+codigo);e.setTitle(titulo);
        e.setDescription(descripcion);e.setUserId(501L);e.setVersion(1.0);e.setSize(bytes.length);
        archivos.put(e.getName(),bytes); entradas.put(Long.valueOf(codigo),e); return e;
    }
    private ThemeDisplay tema(){
        return new ThemeDisplay(){
            public boolean isSignedIn(){return actor != null;}
            public User getUser(){return actor;} public long getUserId(){return actor.getUserId();}
            public long getCompanyId(){return empresa;} public long getScopeGroupId(){return grupo;}
            public PermissionChecker getPermissionChecker(){return (PermissionChecker)proxy(PermissionChecker.class,ComprasDocumentoRecuperadoCircuitoTest.this);}
        };
    }
    public Object invoke(Object obj, Method method, Object[] a) throws Throwable {
        String n = method.getName();
        if ("getFolder".equals(n)){
            if (probarOferta && Long.valueOf(GRUPO).equals(a[0])
                    && WebKeysCompras.DOCUMENT_LIBRARY_FOLDER_PRESUPUESTOS_COMPRAS.equals(a[2])) {
                DLFolder f = new DLFolderImpl(); f.setFolderId(CARPETA_OFERTAS); f.setGroupId(GRUPO); return f;
            }
            if (!Long.valueOf(GRUPO).equals(a[0]) || !"ReclamosPrestacionales".equals(a[2])) throw new NoSuchFolderException();
            DLFolder f = new DLFolderImpl();f.setFolderId(CARPETA);f.setGroupId(GRUPO);return f;
        }
        if ("getFileEntryByTitle".equals(n)){
            if (Long.valueOf(CARPETA_OFERTAS).equals(a[0]) && ofertaCreada!=null
                    && (ofertaCreada.getTitle()+".pdf").equals(a[1])) return ofertaCreada;
            DLFileEntry fuenteRp=entradas.get(Long.valueOf(950));
            if (Long.valueOf(CARPETA).equals(a[0]) && fuenteRp!=null && (fuenteRp.getTitle()+".pdf").equals(a[1])) return fuenteRp;
            if (canonico == null || !Long.valueOf(CARPETA).equals(a[0]) || !(canonico.getTitle()+".pdf").equals(a[1])) throw new NoSuchFileEntryException();
            return canonico;
        }
        if ("getDLFileEntry".equals(n)) return entradas.get(a[0]);
        if ("getFileEntry".equals(n)){
            for (DLFileEntry e: entradas.values()) if (Long.valueOf(e.getFolderId()).equals(a[0]) && e.getName().equals(a[1])) return e;
            throw new NoSuchFileEntryException();
        }
        if ("getFileAsStream".equals(n)){
            boolean versionValida = (canonico != null && canonico.getName().equals(a[2]) && Double.valueOf(canonico.getVersion()).equals(a[3]))
                    || Double.valueOf(1.0).equals(a[3])
                    || ("DLFE-950.pdf".equals(a[2]) && Double.valueOf(2.0).equals(a[3]));
            if (!Long.valueOf(EMPRESA).equals(a[0]) || (!Long.valueOf(CARPETA).equals(a[1])
                    && !(probarOferta && Long.valueOf(CARPETA_OFERTAS).equals(a[1]))) || !versionValida) {
                throw new AssertionError("Frontera de lectura ajena");
            }
            if (fallaLectura && canonico != null && canonico.getName().equals(a[2])){fallaLectura=false;throw new IOException("fallo de relectura simulado");}
            if (!archivos.containsKey(a[2])) throw new com.liferay.documentlibrary.NoSuchFileException();
            return new ByteArrayInputStream(archivos.get(a[2]));
        }
        if ("addFileEntry".equals(n)){
            if (probarOferta) {
                if (!bloqueado || ofertaCreada != null || !Long.valueOf(CARPETA_OFERTAS).equals(a[1])) throw new AssertionError("Alta comercial fuera del bloqueo o de su carpeta");
                ofertaCreada = entrada(902,(String)a[3],(String)a[4],Files.readAllBytes(((File)a[6]).toPath()));
                ofertaCreada.setFolderId(CARPETA_OFERTAS); altas++;
                if (perderRespuestaAltaDL) throw new com.liferay.portal.SystemException("Alta DL aceptada, respuesta perdida");
                return ofertaCreada;
            }
            if (!bloqueado || canonico != null || !Long.valueOf(CARPETA).equals(a[1])) throw new AssertionError("Alta sin exclusividad");
            altas++; canonico = entrada(900,(String)a[3],(String)a[4],Files.readAllBytes(((File)a[6]).toPath()));return canonico;
        }
        if ("updateFileEntry".equals(n)) {
            if (canonico == null || !bloqueado || !Long.valueOf(CARPETA).equals(a[1]) || !a[1].equals(a[2])
                    || !canonico.getName().equals(a[3]) || !a[3].equals(a[4])
                    || !canonico.getTitle().equals(a[5]) || servicio != a[9]) {
                throw new AssertionError("Actualizacion de otra comparativa o fuera del bloqueo");
            }
            byte[] actualizado = (byte[])a[8];
            archivos.put(canonico.getName(), actualizado);
            canonico.setSize(actualizado.length);
            canonico.setDescription((String)a[6]);
            canonico.setVersion(canonico.getVersion() + 0.1);
            actualizaciones++;
            return canonico;
        }
        if ("getRoles".equals(n)) return Collections.emptyList();
        if ("lockFileEntry".equals(n)){lock=new Lock("test","doc","key",501L,(String)a[2],false,10000L); lock.setUuid("lock-prueba");return lock;}
        if ("unlockFileEntry".equals(n)){lock=null;return null;}
        if ("deleteFileEntry".equals(n)){
            if (probarOferta) {
                if (ofertaCreada == null || !((a.length == 1 && ofertaCreada == a[0]) ||
                        (a.length == 2 && Long.valueOf(CARPETA_OFERTAS).equals(a[0]) && ofertaCreada.getName().equals(a[1])))) {
                    throw new AssertionError("Se intento compensar otra entrada comercial");
                }
                entradas.remove(Long.valueOf(ofertaCreada.getFileEntryId()));
                archivos.remove(ofertaCreada.getName()); ofertaCreada=null; bajas++; return null;
            }
            if (!bloqueado || lock == null || a[0] != canonico) throw new AssertionError("Compensacion sin bloqueo o de otro documento");
            entradas.remove(Long.valueOf(canonico.getFileEntryId()));archivos.remove(canonico.getName());canonico=null;bajas++;return null;
        }
        if ("hasPermission".equals(n)) return Boolean.valueOf(vista && Long.valueOf(GRUPO).equals(a[0]));
        if ("hasOwnerPermission".equals(n)) return Boolean.FALSE;
        if ("getUserId".equals(n)) return Long.valueOf(actor.getUserId());
        if ("commit".equals(n)){
            if (ofertaPorConfirmar != null) {
                ofertaGanadora = ofertaPorConfirmar.getDetalles().get(0).getImporteUnitario();
                ofertaPorConfirmar = null;
                faltaOfertaGanadora = false;
            }
            if (asociacionPendiente != null) {
                if (reemplazoPendiente) originales.remove(0);
                originales.add(asociacionPendiente);
                asociacionPendiente = null;
            }
            reemplazoPendiente = false;
            if (adjudicacionPendiente) req.getDetalles().get(0).setIdPrestador(Integer.valueOf(GANADOR));
            adjudicacionPendiente=false; commits++; bloqueado=false;
            if (perderRespuestaCommit) throw new SQLException("Se perdio la respuesta tras persistir");
            return null;
        }
        if ("rollback".equals(n)){reemplazoPendiente=false;ofertaPorConfirmar=null;asociacionPendiente=null;adjudicacionPendiente=false;rollbacks++;bloqueado=false;return null;}
        if ("close".equals(n) || "setAutoCommit".equals(n))return null;
        if ("isClosed".equals(n) || "getAutoCommit".equals(n)) return Boolean.FALSE;
        if ("prepareStatement".equals(n)) return sentencia((String)a[0]);
        throw new AssertionError("Frontera inesperada: " + method);
    }
    private void cargarAsociacion(Map<Integer,Object> args) throws SQLException {
        if (!bloqueado || ofertaCreada == null || !Integer.valueOf(id).equals(args.get(1))
                || !Integer.valueOf(1).equals(args.get(2)) || !Integer.valueOf(GANADOR).equals(args.get(5))
                || !Long.valueOf(GRUPO).equals(args.get(9)) || !Long.valueOf(CARPETA_OFERTAS).equals(args.get(10))
                || !Long.valueOf(ofertaCreada.getFileEntryId()).equals(args.get(11))
                || !ofertaCreada.getUuid().equals(args.get(12)) || !ofertaCreada.getName().equals(args.get(14))
                || !ofertaCreada.getTitle().equals(args.get(15)) || !actor.getScreenName().equals(args.get(16))) {
            throw new AssertionError("Identidad de la asociacion comercial o transaccion incorrecta");
        }
        if (fallarAsociacion) throw new SQLException("FALLO_CONTROLADO_EN_ASOCIACION");
        asociacionPendiente = new RequerimientoCompraPresupuesto();
        asociacionPendiente.setIdRequerimiento((Integer)args.get(1));
        asociacionPendiente.setTipoDocumento((Integer)args.get(2));
        asociacionPendiente.setIdPrestador((Integer)args.get(5));
        asociacionPendiente.setDlGroupId((Long)args.get(9));
        asociacionPendiente.setDlFolderId((Long)args.get(10));
        asociacionPendiente.setDlFileEntryId((Long)args.get(11));
        asociacionPendiente.setDlFileUuid((String)args.get(12));
        asociacionPendiente.setNombreOriginal((String)args.get(13));
        asociacionPendiente.setNombrePersistido((String)args.get(14));
        asociacionPendiente.setTitulo((String)args.get(15));
        asociacionPendiente.setIdRequerimientoPresupuesto(Integer.valueOf(777));
    }

    private Object sentencia(final String sql){
        return proxy(PreparedStatement.class,new InvocationHandler(){
            final Map<Integer,Object> parametros = new HashMap<Integer,Object>();
            public Object invoke(Object o, Method m,Object[] a) throws Exception {
                String n=m.getName();
                if(n.startsWith("set")){parametros.put((Integer)a[0],a[1]);return null;}
                if("close".equals(n)) return null;
                if ("execute".equals(n)){
                    if (sql.indexOf("bloquear_requerimiento_y_detalles")>=0) bloqueado=true;
                    else if (sql.indexOf("bloquear_documentos_autorizacion")<0 && sql.indexOf("bloquear_requerimiento_reclamo_prestacional")<0)throw new AssertionError(sql);
                    return Boolean.FALSE;
                }
                if(!"executeQuery".equals(n))throw new AssertionError(n);
                final boolean relacion=sql.indexOf("relaciones_rp_para_edicion")>=0;
                final boolean cotejo=sql.indexOf("presupuesto_coincidente_rp")>=0;
                final boolean edicion = sql.indexOf("expediente_edicion_presupuesto_rp") >= 0;
                final boolean orden=sql.indexOf("buscar_orden_para_edicion")>=0;
                final boolean correo=sql.indexOf("bloquear_reserva_correo_autorizacion")>=0;
                final boolean reparar=sql.indexOf("compras.reparar_adjudicado_rp(")>=0;
                if (reparar) {
                    if (probarOferta) throw new AssertionError("La recuperacion comercial intento modificar la adjudicacion");
                    if (!bloqueado || !Integer.valueOf(id).equals(parametros.get(1)) || !Integer.valueOf(rp).equals(parametros.get(2))
                            || !Integer.valueOf(presupuesto).equals(parametros.get(3)) || !actor.getScreenName().equals(parametros.get(4))
                            || !ConfiguracionComprasHelper.getSucursalComprobanteInicialRP().equals(parametros.get(5))) throw new AssertionError(sql);
                    adjudicacionPendiente = !req.getDetalles().get(0).tienePrestadorAdjudicado();
                }
                final boolean admisibles=sql.indexOf("prestadores_recuperacion_presupuesto_rp")>=0;
                final boolean insertar=sql.indexOf("insertar_documento_requerimiento")>=0;
                if (insertar) cargarAsociacion(parametros);
                final boolean sustituir = sql.indexOf("reemplazar_pdf_presupuesto_rp") >= 0;
                if (sustituir) {
                    RequerimientoCompraPresupuesto anterior = originales.get(0);
                    exigir(bloqueado && Integer.valueOf(id).equals(parametros.get(1)) && Integer.valueOf(rp).equals(parametros.get(2))
                            && anterior.getIdRequerimientoPresupuesto().equals(parametros.get(3))
                            && anterior.getIdPrestador().equals(parametros.get(4)) && anterior.getDlFileEntryId().equals(parametros.get(5))
                            && anterior.getDlFileUuid().equals(parametros.get(6)) && Long.valueOf(CARPETA_OFERTAS).equals(parametros.get(7))
                            && Long.valueOf(ofertaCreada.getFileEntryId()).equals(parametros.get(8))
                            && ofertaCreada.getUuid().equals(parametros.get(9)) && actor.getScreenName().equals(parametros.get(13)),
                            "Reemplazo CAS del archivo del proveedor y usuario bajo bloqueo");
                    asociacionPendiente = new RequerimientoCompraPresupuesto();
                    asociacionPendiente.setIdRequerimiento(anterior.getIdRequerimiento());
                    asociacionPendiente.setIdRequerimientoPresupuesto(anterior.getIdRequerimientoPresupuesto());
                    asociacionPendiente.setIdPrestador(anterior.getIdPrestador());
                    asociacionPendiente.setTipoDocumento(anterior.getTipoDocumento());
                    asociacionPendiente.setDlGroupId(anterior.getDlGroupId());
                    asociacionPendiente.setDlFolderId((Long)parametros.get(7));
                    asociacionPendiente.setDlFileEntryId((Long)parametros.get(8));
                    asociacionPendiente.setDlFileUuid((String)parametros.get(9));
                    asociacionPendiente.setNombreOriginal((String)parametros.get(10));
                    asociacionPendiente.setNombrePersistido((String)parametros.get(11));
                    asociacionPendiente.setTitulo((String)parametros.get(12));
                    reemplazoPendiente = true;
                }
                // Estos expedientes historicos no tienen una version adjudicada en la tabla de ofertas.
                final boolean ofertaAplicada = "SELECT compras.oferta_aplicada(?, ?)".equals(sql);
                if (ofertaAplicada && (!Integer.valueOf(id).equals(parametros.get(1))
                        || !Integer.valueOf(GANADOR).equals(parametros.get(2)))) throw new AssertionError(sql);
                if(!ofertaAplicada && !relacion && !edicion && !cotejo && !orden && !correo && !reparar && !admisibles && !insertar && !sustituir) throw new AssertionError(sql);
                return proxy(ResultSet.class,new InvocationHandler(){
                    boolean primera=true;
                    public Object invoke(Object o,Method m,Object[] a){
                        String n=m.getName();
                        if("next".equals(n)){
                            boolean permitido=admisibles && Integer.valueOf(id).equals(parametros.get(1))
                                    && Integer.valueOf(rp).equals(parametros.get(2))
                                    && ConfiguracionComprasHelper.getSucursalComprobanteInicialRP().equals(parametros.get(3))
                                    && !oc && !aviso && req.isReclamoRP()
                                    && originales.size()==1;
                            boolean hay=primera && (ofertaAplicada || relacion || cotejo || edicion || reparar || insertar || sustituir || permitido || (orden && oc) || (correo && aviso));
                            primera=false;return Boolean.valueOf(hay);
                        }
                        if ("getBoolean".equals(n) && edicion) {
                            return Boolean.valueOf(Integer.valueOf(id).equals(parametros.get(1))
                                    && Integer.valueOf(rp).equals(parametros.get(2)) && !oc && !aviso && req.isReclamoRP());
                        }
                        if("getInt".equals(n) && admisibles) return Integer.valueOf(prestadorAdmisible);
                        if("getString".equals(n) && admisibles) return "Proveedor sintetico";
                        if("getInt".equals(n) && (insertar || sustituir)) return Integer.valueOf(777);
                        if ("getString".equals(n) && ofertaAplicada) return null;
                        if("getString".equals(n))return relacion ? WebKeysCompras.VINCULO_RECLAMO_VINCULADO : "ENVIANDO";
                        if("getInt".equals(n) && reparar) return Integer.valueOf(adjudicacionPendiente ? 1 : 0);
                        if("getInt".equals(n))return Integer.valueOf(cotejo ? (difiere ? 0 : presupuesto) : rp);
                        if("getTimestamp".equals(n) || "close".equals(n))return null;
                        if("wasNull".equals(n))return Boolean.valueOf(cotejo && difiere);
                        throw new AssertionError(n);
                    }
                });
            }
        });
    }
    private ComprasComparativaRecuperacionActionTest.Peticion formulario(){
        ComprasComparativaRecuperacionActionTest.Peticion p=new ComprasComparativaRecuperacionActionTest.Peticion(){
            public Object invoke(Object obj, Method m, Object[] args) {
                if ("getMethod".equals(m.getName())) return metodo;
                if ("getContentType".equals(m.getName())) return tipo;
                return super.invoke(obj,m,args);
            }
        };
        p.parametros.put("cmd","RECUPERAR_DOCUMENTO_COMPARATIVA");p.parametros.put("id_requerimiento_compra",String.valueOf(id));
        p.parametros.put("comparativa_modo","DOCUMENTO");p.parametros.put("comparativa_fuentes_confirmadas","SI");
        p.parametros.put("comparativa_rp",String.valueOf(rp));p.parametros.put("comparativa_adjudicado",String.valueOf(GANADOR));
        p.parametros.put("comparativa_huella_documental",firma);p.atributos.put(WebKeys.THEME_DISPLAY,tema());
        ComprasComparativaRecuperacionActionTest.token(p);return p;
    }
    private RequerimientoCompraComparativaAction accion(ComprasComparativaRecuperacionActionTest.Peticion p) {
        return accionConCuerpo(p);
    }
    private RequerimientoCompraComparativaAction accionConCuerpo(final ComprasComparativaRecuperacionActionTest.Peticion cuerpo) {
        return new RequerimientoCompraComparativaAction(){
            protected User obtenerUsuario(PortletRequest request){return actor;}
            protected ServiceContext obtenerServicioDocumento(ActionRequest request){return servicio;}
            protected UploadPortletRequest obtenerCargaDocumento(ActionRequest request){
                return (UploadPortletRequest)proxy(UploadPortletRequest.class,new InvocationHandler(){
                    public Object invoke(Object o,Method m,Object[] a){
                        if ("getFile".equals(m.getName()))return subida;
                        if ("getFileName".equals(m.getName()))
                            return "presupuesto_archivo".equals(a[0]) ? "" : "comparativa.pdf";
                        return cuerpo.invoke(o,m,a);
                    }
                });
            }
        };
    }
    private ComprasComparativaRecuperacionActionTest.Peticion renderNuevo(ComprasComparativaRecuperacionActionTest.Peticion post) throws Exception {
        ComprasComparativaRecuperacionActionTest.Peticion vista = new ComprasComparativaRecuperacionActionTest.Peticion();
        vista.sesion.putAll(post.sesion);
        vista.parametros.putAll(post.parametros);
        vista.parametros.putAll(post.render);
        vista.atributos.put(WebKeys.THEME_DISPLAY, tema());
        org.apache.struts.action.ActionMapping rutas = new org.apache.struts.action.ActionMapping(){
            public org.apache.struts.action.ActionForward findForward(String nombre) {
                return new org.apache.struts.action.ActionForward("/comparativa.jsp");
            }
        };
        final PortletURL url = (PortletURL)proxy(PortletURL.class, vista);
        RenderResponse response = (RenderResponse)proxy(RenderResponse.class, new InvocationHandler() {
            public Object invoke(Object o, Method m, Object[] a) {
                return "createActionURL".equals(m.getName()) ? url : null;
            }
        });
        accion(vista).render(rutas,null,null,(RenderRequest)vista.proxy(),response);
        return vista;
    }
    private String post(final ComprasComparativaRecuperacionActionTest.Peticion p) throws Exception {
        RequerimientoCompraComparativaAction accion=accion(p);
        p.atributos.remove("comparativaError");p.atributos.remove("comparativaDocumentoRecuperado");
        accion.processAction(null,null,null,(ActionRequest)p.proxy(),(ActionResponse)proxy(ActionResponse.class,p));
        if(Boolean.TRUE.equals(p.atributos.get("comparativaDocumentoRecuperado"))) return "OK";
        return String.valueOf(p.atributos.get("comparativaError"));
    }
    private byte[] descarga(int canal) throws Exception {
        RequerimientoCompraReclamoPrestacionalHelper h=new RequerimientoCompraReclamoPrestacionalHelper();
        if(canal==0) return h.obtenerPdfComparativa(id,actor,servicio,tema().getPermissionChecker(),false);
        if(canal==1) return h.consultarComparativaDesdeReclamo(id,rp,grupo,empresa,tema().getPermissionChecker(),
                usuario(WebKeysAutorizaciones.ROL_REABRIR_RECLAMO_PRESTACIONAL));
        class Aviso extends NotificarAutorizacionCompraHelper {
            protected byte[] generarFichaRp(int codigo){return comparativa;}
            byte[] preparar()throws Exception {return recuperarAdjuntos(id,vinculo,tema()).get(0).getContenido();}
        }
        return new Aviso().preparar();
    }
    private void rechazoLectura(int canal, String caso) throws Exception {
        try { descarga(canal);throw new AssertionError("Descarga indebida: "+caso); }
        catch(Exception e){exigir(true,caso+" lector "+canal);}
    }
    private ComprasComparativaRecuperacionActionTest.Peticion formularioPresupuesto(boolean conOrigenRp) {
        ComprasComparativaRecuperacionActionTest.Peticion p=formulario();
        p.parametros.clear();
        p.parametros.put("presupuesto_accion","recuperarPresupuestoRP");
        p.parametros.put("modo","ver");
        p.parametros.put("id_requerimiento_compra",String.valueOf(id));
        p.parametros.put("id_reclamo_prestacional",String.valueOf(rp));
        p.parametros.put("presupuesto_0_id_prestador",String.valueOf(GANADOR));
        p.parametros.put("recuperacion_fuente","Original comercial del proveedor, presupuesto 72.");
        p.parametros.put("recuperacion_revision","SI");
        p.parametros.put("recuperacion_huella","base-"+id);
        if (conOrigenRp) p.parametros.put("recuperacion_dl",String.valueOf(Long.MAX_VALUE));
        ComprasComparativaRecuperacionActionTest.token(p);
        return p;
    }

    private boolean postPresupuesto(final ComprasComparativaRecuperacionActionTest.Peticion p) throws Exception {
        Portal anterior = PortalUtil.getPortal();
        new PortalUtil().setPortal((Portal)proxy(Portal.class, new InvocationHandler(){
            public Object invoke(Object o, Method m, Object[] args) {
                String metodo=m.getName();
                if ("getUser".equals(metodo)) return actor;
                if ("getPortletNamespace".equals(metodo)) return "_compras_prueba_";
                if ("getHttpServletRequest".equals(metodo)) return proxy(javax.servlet.http.HttpServletRequest.class,p);
                if ("getUploadPortletRequest".equals(metodo)) return proxy(UploadPortletRequest.class,new InvocationHandler(){
                    public Object invoke(Object objeto, Method metodo, Object[] valores){
                        if ("getFile".equals(metodo.getName()) && "presupuesto_0".equals(valores[0])) return subida;
                        if ("getFileName".equals(metodo.getName()) && "presupuesto_0".equals(valores[0])) return nombreComercial;
                        return p.invoke(objeto,metodo,valores);
                    }
                });
                throw new AssertionError(m);
            }
        }));
        try {
            configurarPortlet(p);
            p.atributos.remove(WebKeysCompras.ERROR_PARA_ALERT);
            p.render.clear();
            UploadPresupuestosComprasAction accion=new UploadPresupuestosComprasAction() {
                protected ServiceContext obtenerServicioDocumento(ActionRequest request){return servicio;}
            };
            accion.processAction(null,null,null,(ActionRequest)p.proxy(),(ActionResponse)proxy(ActionResponse.class,p));
            if ("true".equals(p.render.get("compras_guardado"))) return true;
            if (!"true".equals(p.render.get("compras_error")) || p.atributos.get(WebKeysCompras.ERROR_PARA_ALERT)==null) {
                throw new AssertionError("La accion no informo su resultado");
            }
            return false;
        } finally {new PortalUtil().setPortal(anterior);}
    }

    private void rechazarPresupuesto(ComprasComparativaRecuperacionActionTest.Peticion p, String motivo) throws Exception {
        exigir(!postPresupuesto(p) && commits==0 && altas==0 && originales.size()==1,
                "Presupuesto RP rechazado sin asociacion ni archivo: "+motivo);
    }

    private void probarAltaDlIncierta() throws Exception {
        preparar(); probarOferta=true; originales.remove(0);
        try {
            byte[] comercial=pdf("Presupuesto sintetico con respuesta de Document Library pendiente");
            Files.write(subida.toPath(),comercial);
            perderRespuestaAltaDL=true;
            ComprasComparativaRecuperacionActionTest.Peticion p=formularioPresupuesto(false);
            exigir(!postPresupuesto(p) && String.valueOf(p.atributos.get(WebKeysCompras.ERROR_PARA_ALERT)).indexOf("incierto")>=0
                    && originales.size()==1 && commits==0 && altas==1 && bajas==0 && rollbacks>0 && ofertaCreada!=null,
                    "Si DL acepta el alta y pierde su respuesta se exige conciliacion y se conserva la entrada");
            perderRespuestaAltaDL=false;
            nombreComercial="renombrado.pdf"; prestadorAdmisible=29;
            ComprasComparativaRecuperacionActionTest.Peticion otro=formularioPresupuesto(false);
            otro.parametros.put("presupuesto_0_id_prestador",String.valueOf(prestadorAdmisible));
            exigir(!postPresupuesto(otro) && String.valueOf(otro.atributos.get(WebKeysCompras.ERROR_PARA_ALERT)).indexOf("Concilie")>=0
                    && commits==0 && altas==1 && originales.size()==1 && bajas==0,
                    "Un nuevo nonce, nombre y prestador admisible conservan una sola copia pendiente de conciliacion");
        } finally {Files.deleteIfExists(subida.toPath());}
    }

    private void probarResultadoIncierto() throws Exception {
        preparar(); probarOferta=true; originales.remove(0);
        try {
            byte[] comercial=pdf("Presupuesto de prueba con confirmacion pendiente");
            Files.write(subida.toPath(),comercial);
            perderRespuestaCommit=true;
            ComprasComparativaRecuperacionActionTest.Peticion p=formularioPresupuesto(false);
            exigir(!postPresupuesto(p) && String.valueOf(p.atributos.get(WebKeysCompras.ERROR_PARA_ALERT)).indexOf("incierto")>=0
                    && originales.size()==2 && commits==1 && altas==1 && bajas==0,
                    "Un commit incierto conserva la copia y exige conciliar el presupuesto");
            perderRespuestaCommit=false;
            exigir(!postPresupuesto(formularioPresupuesto(false)) && commits==1 && altas==1 && originales.size()==2,
                    "Despues del commit incierto una consulta encuentra la asociacion y el reintento no duplica");
        } finally {Files.deleteIfExists(subida.toPath());}
    }

    private void probarCargaIntegralRp(boolean sustituir, boolean falla) throws Exception {
        preparar();
        probarOferta = true;
        fallarRenglones = falla;
        conOfertasEstructuradas = true;
        ofertaGanadora = BigDecimal.TEN;
        if (!sustituir) {
            originales.remove(0);
        } else {
            archivos.remove(originales.get(0).getNombrePersistido());
        }
        try {
            byte[] comercial = pdf("Presupuesto del proveedor de prueba");
            Files.write(subida.toPath(), comercial);
            RequerimientoCompraComparativaHelper h = new RequerimientoCompraComparativaHelper();
            RequerimientoCompraComparativaHelper.EditorOfertaRp editor = h.cargarEditorOfertaRp(req, rp, GANADOR, tema());
            exigir(editor.proveedores.size() == 2 && editor.oferta.getDetalles().size() == 1,
                    "La carga ofrece todos los proveedores y los renglones vigentes");
            exigir(editor.oferta.getIdComparativa() == GANADOR + 100
                    && editor.oferta.getDetalles().get(0).getIdDetalle() == GANADOR + 200,
                    "Una cotizacion sin PDF conserva los IDs de su cabecera y renglon guardados");
            exigir(editor.oferta.getDetalles().get(0).getImporteUnitario().compareTo(BigDecimal.TEN) == 0,
                    "El editor recupera el precio existente aunque todavia falte el PDF");
            Map<String,String> campos = new HashMap<String,String>();
            campos.put("prestador_" + GANADOR, String.valueOf(GANADOR));
            campos.put("estado_" + GANADOR + "_32", "COTIZADO");
            campos.put("cantidad_" + GANADOR + "_32", "1");
            campos.put("importe_" + GANADOR + "_32", "10,00");
            if (sustituir) {
                try {
                    h.guardarOfertaPendienteRp(id, rp, GANADOR, editor.huella, campos, tema(), null, "", servicio);
                    throw new AssertionError("Se conservó un PDF sin contenido en Document Library");
                } catch (IllegalArgumentException esperado) {
                    exigir(commits == 0 && altas == 0 && originales.size() == 2, "Un PDF ausente requiere adjuntar la copia");
                }
            }
            try {
                h.guardarOfertaPendienteRp(id, rp, GANADOR, editor.huella, campos, tema(), subida, nombreComercial, servicio);
                exigir(!falla, "El fallo controlado de renglones debe llegar al usuario");
            } catch (IllegalStateException fallo) {
                if (!falla || !"FALLO_PRUEBA_RENGLONES".equals(fallo.getMessage())) throw fallo;
                exigir(commits == 0 && rollbacks > 0 && altas == 1 && bajas == 1 && originales.size() == 1
                        && ofertaPorConfirmar == null && asociacionPendiente == null && ofertaCreada == null,
                        "Un fallo de renglones revierte la asociación y retira la copia del PDF");
                return;
            }
            RequerimientoCompraPresupuesto vigente = originales.get(originales.size() - 1);
            exigir(commits == 1 && originales.size() == 2 && altas == 1 && bajas == 0
                    && clasificarGanador(vigente) && ofertaGanadora.compareTo(BigDecimal.TEN) == 0,
                    "PDF, ID del presupuesto ganador y datos quedaron confirmados en un guardado");
            if (sustituir) exigir(entradas.get(Long.valueOf(presupuesto)) != null
                    && !Long.valueOf(presupuesto).equals(vigente.getDlFileEntryId()), "El archivo anterior queda conservado");
            try {
                h.guardarOfertaPendienteRp(id, rp, GANADOR, editor.huella, campos, tema(), subida, nombreComercial, servicio);
                throw new AssertionError("Se reutilizó la huella previa al cambio del archivo");
            } catch (IllegalArgumentException esperada) {
                exigir(commits == 1 && altas == 1, "El reintento con huella anterior no duplica la carga");
            }
            editor = h.cargarEditorOfertaRp(req, rp, GANADOR, tema());
            h.guardarOfertaPendienteRp(id, rp, GANADOR, editor.huella, campos, tema(), null, "", servicio);
            exigir(commits == 2 && originales.size() == 2 && altas == 1 && bajas == 0,
                    "La edición sin archivo conserva el original");
        } finally {
            Files.deleteIfExists(subida.toPath());
        }
    }

    private boolean clasificarGanador(RequerimientoCompraPresupuesto p) {
        return Integer.valueOf(presupuesto).equals(p.getIdRequerimientoPresupuesto())
                && Integer.valueOf(GANADOR).equals(p.getIdPrestador())
                && Long.valueOf(ofertaCreada.getFileEntryId()).equals(p.getDlFileEntryId());
    }

    private void probarPresupuestoRp(boolean conOrigenRp) throws Exception {
        preparar(); probarOferta=true;
        originales.remove(0);
        byte[] comercial=pdf("Presupuesto comercial No. 72 / Proveedor sintetico / 1 unidad a 10.00");
        Files.write(subida.toPath(),comercial);
        DLFileEntry origen=entrada(Long.MAX_VALUE,rp+"-72","Presupuesto comercial de proveedor",comercial);
        try {
            if (conOrigenRp) {
                actor=usuario("rol_view_prueba"); rechazarPresupuesto(formularioPresupuesto(true), "rol VIEW");
                actor=usuario("rol_cotizar_prueba"); rechazarPresupuesto(formularioPresupuesto(true), "rol COTIZAR");
                actor=usuario("rol_abm_prueba"); metodo="GET";
                rechazarPresupuesto(formularioPresupuesto(true),"GET");
                metodo="POST"; tipo="application/x-www-form-urlencoded";
                rechazarPresupuesto(formularioPresupuesto(true),"POST sin multipart");
                tipo="multipart/form-data-falso";
                rechazarPresupuesto(formularioPresupuesto(true),"tipo de contenido con sufijo ajeno");
                tipo="multipart/form-data; boundary=prueba";
                String[][] alteraciones={{"id_requerimiento_compra",String.valueOf(id+1)},
                        {"id_reclamo_prestacional",String.valueOf(rp+1)}, {"presupuesto_0_id_prestador","10"},
                        {"recuperacion_huella","expirada"}, {"recuperacion_fuente",""}, {"recuperacion_revision","NO"},
                        {"compras_save_token","consumido"}};
                for (String[] cambio:alteraciones) {
                    ComprasComparativaRecuperacionActionTest.Peticion p=formularioPresupuesto(true);
                    p.parametros.put(cambio[0],cambio[1]); rechazarPresupuesto(p,cambio[0]);
                }
                int previas=transacciones;
                String[] idsInvalidos={"0","-1","9223372036854775808","10000000000000000000","1e1"};
                for (String dato:idsInvalidos) {
                    ComprasComparativaRecuperacionActionTest.Peticion p=formularioPresupuesto(true);
                    p.parametros.put("recuperacion_dl",dato);
                    rechazarPresupuesto(p,"entrada DL invalida: "+dato);
                }
                exigir(previas==transacciones,"Las entradas DL invalidas se rechazan antes de abrir una transaccion");
                req.setSectorDescripcion("LEGALES");
                rechazarPresupuesto(formularioPresupuesto(true),"sector configurado sin cotizacion de prestador");
                req.setSectorDescripcion("FARMACIA");
                req.setEstado(46); rechazarPresupuesto(formularioPresupuesto(true),"estado PARA AUTORIZAR"); req.setEstado(44);
                oc=true; rechazarPresupuesto(formularioPresupuesto(true),"OC vigente"); oc=false;
                aviso=true; rechazarPresupuesto(formularioPresupuesto(true),"aviso reservado"); aviso=false;
                origen.setTitle((rp+1)+"-72"); rechazarPresupuesto(formularioPresupuesto(true),"archivo de otro RP"); origen.setTitle(rp+"-72");
                origen.setGroupId(GRUPO+1); rechazarPresupuesto(formularioPresupuesto(true),"archivo de otro grupo"); origen.setGroupId(GRUPO);
                origen.setCompanyId(EMPRESA+1); rechazarPresupuesto(formularioPresupuesto(true),"archivo de otra empresa"); origen.setCompanyId(EMPRESA);
                vista=false; rechazarPresupuesto(formularioPresupuesto(true),"sin permiso de lectura de la fuente"); vista=true;
                Files.write(subida.toPath(),pdf("Otro presupuesto, legal pero diferente"));
                rechazarPresupuesto(formularioPresupuesto(true),"los bytes del RP difieren de la carga");
                Files.write(subida.toPath(),new byte[] {4,3,2,1});
                rechazarPresupuesto(formularioPresupuesto(false),"archivo ilegible con extension .pdf");
                Files.write(subida.toPath(),comercial);
                fallarAsociacion=true;
                int vueltas=rollbacks;
                exigir(!postPresupuesto(formularioPresupuesto(true)) && altas==1 && bajas==1 && ofertaCreada==null
                        && originales.size()==1 && commits==0 && rollbacks>vueltas && entradas.get(Long.valueOf(Long.MAX_VALUE))==origen,
                        "La insercion fallida compensa el PDF recien creado y preserva la fuente en RP");
                fallarAsociacion=false;
            }
            ComprasComparativaRecuperacionActionTest.Peticion p=formularioPresupuesto(conOrigenRp);
            if (!postPresupuesto(p)) throw new AssertionError("No se acepto la oferta: "+p.atributos.get(WebKeysCompras.ERROR_PARA_ALERT));
            List<RequerimientoCompraPresupuesto> leidos=BusquedaRequerimientoCompraServiceUtil.listarPresupuestos(id);
            RequerimientoCompraPresupuesto vinculado=leidos.get(1);
            exigir(leidos.size()==2 && vinculado.getIdPrestador().intValue()==GANADOR && vinculado.getIdRequerimiento().intValue()==id
                    && commits==1 && altas-bajas==1, "Nueva consulta recupera una unica asociacion, fuente del RP="+conOrigenRp);
            exigir(Arrays.equals(comercial,archivos.get(vinculado.getNombrePersistido())) && vinculado.getDlFileEntryId().longValue()==ofertaCreada.getFileEntryId()
                    && entradas.get(Long.valueOf(Long.MAX_VALUE))==origen,"La asociacion identifica exactamente los bytes y conserva el original");
            String desc=ofertaCreada.getDescription();
            String procedencia=conOrigenRp ? "DL "+Long.MAX_VALUE+", UUID "+origen.getUuid()+", v"+origen.getVersion() : "Fuente declarada por el operador";
            exigir(desc.indexOf(procedencia)>=0 && desc.indexOf("presupuesto 72.")>=0
                    && desc.indexOf(org.apache.commons.codec.digest.DigestUtils.sha256Hex(comercial))>=0,
                    "La fuente, su referencia y la huella del PDF quedan en la entrada de Compras");
            PresupuestoCompraHelper helper=new PresupuestoCompraHelper();
            exigir(helper.fuentesPresupuestosRecuperados(id,tema()).size()==1,"La ficha recupera la referencia de la oferta con su hash");
            byte[] alterado=(byte[])comercial.clone(); alterado[14]^=1;
            archivos.put(vinculado.getNombrePersistido(),alterado);
            try {
                helper.fuentesPresupuestosRecuperados(id,tema());
                throw new AssertionError("Se acepto una sustitucion de contenido comercial");
            } catch (IllegalArgumentException e) {
                exigir(e.getMessage().indexOf("Concilie")>=0,"La ficha detecta la sustitucion de los bytes de la oferta comercial");
            } finally {archivos.put(vinculado.getNombrePersistido(),comercial);}
            exigir(!postPresupuesto(p) && !postPresupuesto(formularioPresupuesto(conOrigenRp)) && commits==1 && altas-bajas==1,
                    "Ni el token usado ni otro token duplican la oferta comercial");
            RequerimientoCompra leido=BusquedaRequerimientoCompraServiceUtil.getRequerimientoCompra(id);
            exigir(leido.getEstado()==44 && leido.getIdPrestadorAdjudicadoInt()==GANADOR && leido.getDetalles().get(0).getCantidad().intValue()==1
                    && BigDecimal.TEN.compareTo(leido.getDetalles().get(0).getPrecioUnitarioEstimado())==0
                    && vinculo.getIdReclamoPrestacionalInt()==rp && !aviso && !oc,
                    "La recuperacion conserva estado, RP, adjudicacion, cantidades, importes y avisos");
        } finally {Files.deleteIfExists(subida.toPath());}
    }

    private void probarAdjudicado() throws Exception {
        preparar();
        req.getDetalles().get(0).setIdPrestador(null);
        final Portal anterior = PortalUtil.getPortal();
        new PortalUtil().setPortal((Portal) proxy(Portal.class, new InvocationHandler() {
            public Object invoke(Object o, Method m, Object[] a) {
                if ("getUser".equals(m.getName())) return actor;
                if ("getPortletNamespace".equals(m.getName())) return "_compras_prueba_";
                if ("getHttpServletRequest".equals(m.getName()))
                    return proxy(javax.servlet.http.HttpServletRequest.class, Proxy.getInvocationHandler(a[0]));
                throw new AssertionError(m);
            }
        }));
        try {
            String huella = EditarRequerimientoCompraHelper.huellaRespaldoAdjudicado(originales.get(0), tema(), "base-" + id);
            String[] roles = {"rol_view_prueba", "rol_cotizar_prueba", "rol_abm_prueba", "rol_abm_prueba",
                    "rol_abm_prueba", "rol_abm_prueba", "rol_abm_prueba", "rol_abm_prueba"};
            String[] errores = {"permisos", "permisos", "confirme", "confirme", "No se proces", "cambiaron", "vigente", null};
            tipo = "application/x-www-form-urlencoded";
            for (int i = 0; i < roles.length; i++) {
                actor = usuario(roles[i]);
                metodo = i == 2 ? "GET" : "POST";
                ComprasComparativaRecuperacionActionTest.Peticion p = formulario();
                p.parametros.clear();
                p.parametros.put("cmd", "repararAdjudicadoRP");
                p.parametros.put("id_requerimiento_compra", String.valueOf(id));
                p.parametros.put("id_reclamo_prestacional", String.valueOf(rp));
                p.parametros.put("id_requerimiento_presupuesto", String.valueOf(i == 6 ? presupuesto + 1 : presupuesto));
                p.parametros.put("respaldo_adjudicado_huella", huella);
                if (i != 3) p.parametros.put("respaldo_adjudicado_verificado", "1");
                ComprasComparativaRecuperacionActionTest.token(p);
                if (i == 4) p.parametros.put("compras_save_token", "caducado");
                String nombre = originales.get(0).getNombrePersistido();
                byte[] previo = archivos.get(nombre);
                if (i == 5) {
                    byte[] modificado = (byte[])previo.clone();
                    modificado[14] ^= 1;
                    archivos.put(nombre, modificado);
                }
                String error = postAdjudicado(p);
                archivos.put(nombre, previo);
                if (errores[i] != null) {
                    exigir(error.indexOf(errores[i]) >= 0 && "false".equals(p.render.get("compras_guardado"))
                            && commits == 0 && req.getIdPrestadorAdjudicadoInt() <= 0, "Rechazo de adjudicacion " + i + ": " + error);
                } else {
                    RequerimientoCompra leido = BusquedaRequerimientoCompraServiceUtil.getRequerimientoCompra(id);
                    exigir(error.length() == 0 && "true".equals(p.render.get("compras_guardado")) && commits == 1
                            && leido.getIdPrestadorAdjudicadoInt() == GANADOR && leido.getEstado() == 44
                            && "/compras/ver_requerimiento".equals(p.render.get("struts_action")),
                            "POST de ABM confirma y una consulta nueva recupera el ganador. " + error);
                    exigir(postAdjudicado(p).indexOf("No se proces") >= 0 && commits == 1, "El nonce consumido impide repetir la adjudicacion");
                }
            }
        } finally {
            new PortalUtil().setPortal(anterior);
            Files.deleteIfExists(subida.toPath());
        }
    }
    private void configurarPortlet(ComprasComparativaRecuperacionActionTest.Peticion p) {
        com.liferay.portal.model.Portlet portlet = (com.liferay.portal.model.Portlet) proxy(com.liferay.portal.model.Portlet.class,
                new InvocationHandler() {
                    public Object invoke(Object o, Method m, Object[] a) {
                        return "getRootPortletId".equals(m.getName()) || "getPortletId".equals(m.getName()) ? "compras_prueba" : null;
                    }
                });
        p.atributos.put("javax.portlet.config", new com.liferay.portlet.PortletConfigImpl(portlet, null));
    }
    private String postAdjudicado(ComprasComparativaRecuperacionActionTest.Peticion p) throws Exception {
        configurarPortlet(p);
        p.atributos.remove(WebKeysCompras.ERROR_PARA_ALERT);
        new EditarRequerimientoCompraAction().processAction(null, null, null, (ActionRequest)p.proxy(), (ActionResponse)proxy(ActionResponse.class,p));
        String motivo = (String)p.atributos.get(WebKeysCompras.ERROR_PARA_ALERT);
        return motivo == null ? "" : motivo;
    }
    private ComprasComparativaRecuperacionActionTest.Peticion formularioApertura() {
        ComprasComparativaRecuperacionActionTest.Peticion p = formulario();
        String token = p.parametros.get("compras_save_token");
        p.parametros.clear();
        p.parametros.put("cmd", "ABRIR_COMPARATIVA");
        p.parametros.put("id_requerimiento_compra", String.valueOf(id));
        p.parametros.put("comparativa_rp", String.valueOf(rp));
        p.parametros.put("compras_save_token", token);
        return p;
    }

    private ComprasComparativaRecuperacionActionTest.Peticion formularioRenglones(String huella) {
        ComprasComparativaRecuperacionActionTest.Peticion p = formularioApertura();
        p.parametros.put("cmd", "GUARDAR_OFERTA_RP");
        p.parametros.put("comparativa_huella_documental", huella);
        p.parametros.put("id_prestador", String.valueOf(GANADOR));
        p.parametros.put("prestador_" + GANADOR, String.valueOf(GANADOR));
        p.parametros.put("estado_" + GANADOR + "_32", "COTIZADO");
        p.parametros.put("cantidad_" + GANADOR + "_32", "1");
        p.parametros.put("importe_" + GANADOR + "_32", "200,00");
        return p;
    }

    private void probarCompletarRenglones() throws Exception {
        faltaOfertaGanadora = true;
        String huella = new RecuperacionDocumentoComparativaHelper().consultar(req, tema()).huella;
        ComprasComparativaRecuperacionActionTest.Peticion precioErroneo = formularioRenglones(huella);
        precioErroneo.parametros.put("importe_" + GANADOR + "_32", "100,00");
        String mensaje = post(precioErroneo);
        exigir(mensaje.indexOf("adjudicad") >= 0 && faltaOfertaGanadora,
                "Completar oferta comprueba el precio adjudicado antes de guardar: " + mensaje);
        ComprasComparativaRecuperacionActionTest.Peticion rechazo = renderNuevo(precioErroneo);
        Map entrada = (Map)rechazo.atributos.get("comparativaEntrada");
        exigir(mensaje.equals(rechazo.atributos.get("comparativaError"))
                && Boolean.TRUE.equals(rechazo.atributos.get("comparativaOfertaRp"))
                && entrada != null && "100,00".equals(entrada.get("importe_" + GANADOR + "_32"))
                && rechazo.atributos.get("comparativaOfertaRpToken") != null && faltaOfertaGanadora,
                "Un rechazo conserva el formulario y un nuevo token para corregir el precio: "
                        + rechazo.atributos.get("comparativaError"));
        ComprasComparativaRecuperacionActionTest.Peticion correcta = formularioRenglones(huella);
        mensaje = post(correcta);
        exigir(Boolean.TRUE.equals(correcta.atributos.get("comparativaOfertaGuardada")) && !faltaOfertaGanadora
                && ofertaGanadora.compareTo(new BigDecimal("200")) == 0 && altas == 0,
                "Guarda la cotizacion original sin modificar el RP ni adjuntar PDF: " + mensaje);
        ComprasComparativaRecuperacionActionTest.Peticion confirmacion = renderNuevo(correcta);
        exigir(confirmacion.atributos.get("comparativaError") == null
                && Boolean.TRUE.equals(confirmacion.atributos.get("comparativaOfertaGuardada"))
                && Boolean.FALSE.equals(confirmacion.atributos.get("comparativaEditable")),
                "POST y render de la oferta del RP confirman el guardado en el consolidado: "
                        + confirmacion.atributos.get("comparativaError"));
        int guardados = commits;
        post(correcta);
        exigir(commits == guardados, "Un doble envio no vuelve a guardar la oferta historica");

        RequerimientoCompraComparativaHelper.EditorOfertaRp editor =
                new RequerimientoCompraComparativaHelper().cargarEditorOfertaRp(req, rp, GANADOR, tema());
        ComprasComparativaRecuperacionActionTest.Peticion cuerpo = formularioRenglones(editor.huella);
        ComprasComparativaRecuperacionActionTest.Peticion ruta = formularioApertura();
        ruta.parametros.clear();
        ruta.parametros.put("cmd", "GUARDAR_OFERTA_RP");
        ruta.sesion.putAll(cuerpo.sesion);
        String tipoAnterior = tipo;
        tipo = "multipart/form-data; boundary=solo_cuerpo";
        try {
            RequerimientoCompraComparativaAction multipart = accionConCuerpo(cuerpo);
            multipart.processAction(null, null, null, (ActionRequest)ruta.proxy(), (ActionResponse)proxy(ActionResponse.class, ruta));
            ComprasComparativaRecuperacionActionTest.Peticion resultado = renderNuevo(ruta);
            exigir(Boolean.TRUE.equals(resultado.atributos.get("comparativaOfertaGuardada"))
                    && resultado.atributos.get("comparativaError") == null && !faltaOfertaGanadora
                    && ofertaGanadora.compareTo(new BigDecimal("200")) == 0 && altas == 0,
                    "Multipart: lee identidad, nonce y precios del cuerpo, conserva el PDF y confirma en el consolidado: "
                            + resultado.atributos.get("comparativaError"));
            guardados = commits;
            multipart.processAction(null, null, null, (ActionRequest)ruta.proxy(), (ActionResponse)proxy(ActionResponse.class, ruta));
            exigir(ruta.atributos.get("comparativaError") != null && commits == guardados,
                    "Un reenvio multipart con el nonce consumido no duplica la oferta");
        } finally { tipo = tipoAnterior; }
    }

    private void probarActualizacionComparativa() throws Exception {
        preparar();
        try {
            conOfertasEstructuradas = true;
            ofertaGanadora = BigDecimal.TEN;
            RecuperacionDocumentoComparativaHelper helper = new RecuperacionDocumentoComparativaHelper();
            helper.generarSiFalta(id, rp, tema(), servicio);
            long identidad = canonico.getFileEntryId();
            String titulo = canonico.getTitle(), nombre = canonico.getName(), uuid = canonico.getUuid();
            String selloAnterior = canonico.getDescription();
            double versionAnterior = canonico.getVersion();
            byte[] anterior = archivos.get(nombre);
            exigir(helper.consultarApertura(req, tema()).disponible, "La comparativa generada se puede consultar antes de editar");

            EditarRequerimientoCompraServiceUtil.Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
            try {
                exigir(helper.huellaEdicionPresupuestoRp(tx, req, rp, tema()).length() > 0,
                        "Una comparativa generada e integra admite editar los presupuestos");
            } finally { tx.cerrar(); }
            ofertaAlternativa = new BigDecimal("197.00");
            exigir(!helper.consultarApertura(req, tema()).disponible && actualizaciones == 0,
                    "La consulta detecta la cotizacion actualizada sin escribir en Document Library");

            byte[] ajeno = pdf("Comparativa sustituida por otro contenido");
            archivos.put(nombre, ajeno);
            canonico.setSize(ajeno.length);
            comprobarRechazoActualizacion(helper, "Un PDF alterado no se puede regenerar");
            archivos.put(nombre, anterior);
            canonico.setSize(anterior.length);
            canonico.setDescription(selloAnterior.replace(" | GENERAR | ", " | DOCUMENTO | "));
            comprobarRechazoActualizacion(helper, "Una comparativa original archivada no se reemplaza");
            canonico.setDescription(selloAnterior);

            helper.generarSiFalta(id, rp, tema(), servicio);
            String sello = canonico.getDescription();
            byte[] vigente = archivos.get(nombre);
            double version = canonico.getVersion();
            exigir(altas == 1 && actualizaciones == 1 && bajas == 0 && version > versionAnterior
                    && identidad == canonico.getFileEntryId() && uuid.equals(canonico.getUuid())
                    && titulo.equals(canonico.getTitle()) && nombre.equals(canonico.getName()),
                    "La actualizacion conserva titulo, UUID e ID y crea una sola version");
            exigir(!Arrays.equals(anterior, vigente) && !selloAnterior.equals(sello)
                    && sello.startsWith("Recuperacion de comparativa | GENERAR | Req " + id + " | RP " + rp + " | Adjudicado " + GANADOR + " | "),
                    "El PDF actualizado registra el expediente, el adjudicado y el sello nuevos");
            org.pdfbox.pdmodel.PDDocument pdfActual = org.pdfbox.pdmodel.PDDocument.load(new ByteArrayInputStream(vigente));
            try {
                String texto = new org.pdfbox.util.PDFTextStripper().getText(pdfActual);
                exigir(texto.indexOf("197") >= 0 && texto.indexOf("125") < 0,
                        "El PDF muestra el nuevo precio de la oferta alternativa");
            } finally { pdfActual.close(); }
            for (int canal = 0; canal < 3; canal++) {
                exigir(Arrays.equals(vigente, descarga(canal)), "El lector " + canal + " recupera el PDF y valida su nueva huella");
            }
            exigir(helper.consultarApertura(req, tema()).disponible, "La comparativa actualizada queda disponible al reabrir");
            helper.generarSiFalta(id, rp, tema(), servicio);
            exigir(actualizaciones == 1 && altas == 1 && bajas == 0 && version == canonico.getVersion()
                    && Arrays.equals(vigente, archivos.get(nombre)) && sello.equals(canonico.getDescription())
                    && req.isReclamoRP() && vinculo.getIdReclamoPrestacionalInt() == rp
                    && req.getIdPrestadorAdjudicadoInt() == GANADOR && !aviso && !oc,
                    "Reabrir conserva la version del archivo, el RP, la adjudicacion y el aviso");
        } finally { Files.deleteIfExists(subida.toPath()); }
    }

    private void comprobarRechazoActualizacion(RecuperacionDocumentoComparativaHelper helper, String caso) throws Exception {
        byte[] bytes = archivos.get(canonico.getName());
        double version = canonico.getVersion();
        String descripcion = canonico.getDescription();
        try {
            helper.generarSiFalta(id, rp, tema(), servicio);
            throw new AssertionError(caso);
        } catch (IllegalArgumentException esperado) {
            exigir(altas == 1 && actualizaciones == 0 && bajas == 0 && version == canonico.getVersion()
                    && Arrays.equals(bytes, archivos.get(canonico.getName())) && descripcion.equals(canonico.getDescription()), caso);
        }
    }

    private void probarAperturaAutomatica() throws Exception {
        preparar();
        try {
            tipo = "application/x-www-form-urlencoded";
            conOfertasEstructuradas = true;
            ofertaGanadora = new BigDecimal("100.00");
            req.getDetalles().get(0).setPrecioUnitarioEstimado(new BigDecimal("200.00"));
            ComprasComparativaRecuperacionActionTest.Peticion discordante = formularioApertura();
            String mensaje = post(discordante);
            exigir(mensaje.indexOf("100") >= 0 && mensaje.indexOf("200") >= 0 && altas == 0,
                    "Abrir el 17 informa los importes cotizado y adjudicado sin guardar un PDF incorrecto: " + mensaje);

            conOfertasEstructuradas = false;
            mensaje = post(formularioApertura());
            exigir(mensaje.indexOf("cantidades") >= 0 && mensaje.indexOf("precios") >= 0 && altas == 0,
                    "Abrir sin ofertas explica el dato que falta y no crea un PDF: " + mensaje);

            conOfertasEstructuradas = true;
            for (int canal = 0; canal < 2; canal++) {
                try {
                    descarga(canal);
                    throw new AssertionError("La lectura sin canonico debe indicar que falta el PDF");
                } catch (RequerimientoCompraComparativaHelper.SinComparativaGuardadaException esperado) {
                    exigir(altas == 0, "El enlace al PDF faltante no genera documentos por GET, canal " + canal);
                }
            }
            String origen = originales.get(0).getNombrePersistido();
            byte[] comercial = archivos.get(origen);
            byte[] ajena = pdf("Comparativa de presupuestos - Requerimiento 999");
            DLFileEntry entradaPresupuesto = entradas.get(originales.get(0).getDlFileEntryId());
            archivos.put(origen, ajena);
            entradaPresupuesto.setSize(ajena.length);
            mensaje = post(formularioApertura());
            exigir(mensaje.indexOf("999") >= 0 && altas == 0,
                    "La comparativa ajena cargada como presupuesto se detecta en la apertura: " + mensaje);
            archivos.put(origen, comercial);
            entradaPresupuesto.setSize(comercial.length);
            probarCompletarRenglones();

            ComprasComparativaRecuperacionActionTest.Peticion abrir = formularioApertura();
            metodo = "GET";
            post(abrir);
            exigir(altas == 0 && abrir.atributos.get("comparativaError") != null,
                    "La consulta GET no crea ni reemplaza el documento");

            metodo = "POST";
            ComprasComparativaRecuperacionActionTest.Peticion sinToken = formularioApertura();
            sinToken.parametros.remove("compras_save_token");
            post(sinToken);
            exigir(altas == 0 && sinToken.atributos.get("comparativaError") != null,
                    "Un POST sin token no genera el PDF");

            actor = usuario("rol_view_prueba");
            ComprasComparativaRecuperacionActionTest.Peticion sinPermiso = formularioApertura();
            post(sinPermiso);
            exigir(altas == 0 && sinPermiso.atributos.get("comparativaError") != null,
                    "Un perfil de lectura no crea el archivo al abrir");
            actor = usuario("rol_abm_prueba");

            ComprasComparativaRecuperacionActionTest.Peticion rpAjeno = formularioApertura();
            rpAjeno.parametros.put("comparativa_rp", String.valueOf(rp + 1));
            post(rpAjeno);
            exigir(altas == 0 && rpAjeno.atributos.get("comparativaError") != null,
                    "Rechaza un RP distinto del vinculado antes de crear la comparativa");

            ComprasComparativaRecuperacionActionTest.Peticion nuevaVista = formularioApertura();
            nuevaVista.render.put("id_requerimiento_compra", String.valueOf(id));
            ComprasComparativaRecuperacionActionTest.Peticion render = renderNuevo(nuevaVista);
            String tokenApertura = (String) render.atributos.get("comparativaAperturaToken");
            exigir(tokenApertura != null && !tokenApertura.equals(render.atributos.get("COMPRAS_SAVE_TOKEN")) && altas == 0,
                    "Ver comparativa emite un nonce de apertura independiente y no escribe por GET");
            abrir.parametros.put("compras_save_token", tokenApertura);
            abrir.sesion.putAll(render.sesion);
            mensaje = post(abrir);
            exigir(altas == 1 && canonico != null && Boolean.TRUE.equals(abrir.atributos.get("comparativaDocumentoDisponible")),
                    "Abrir crea el canonico desde las dos ofertas, sin subir un PDF ni seleccionar fuentes: " + mensaje);
            byte[] generado = archivos.get(canonico.getName());
            aviso = true;
            try {
                String[] roles = {"rol_abm_prueba", "rol_view_prueba"};
                for (String rol : roles) {
                    actor = usuario(rol);
                    ComprasComparativaRecuperacionActionTest.Peticion consulta = renderNuevo(formularioApertura());
                    exigir(Boolean.TRUE.equals(consulta.atributos.get("comparativaPdfDisponible"))
                            && consulta.atributos.get("comparativaProveedoresRp") == null
                            && consulta.atributos.get("comparativaError") == null
                            && consulta.atributos.get("comparativaRecuperacionError") == null,
                            "Un aviso permite consultar el PDF vigente sin ofrecer la edicion al perfil " + rol
                                    + ": " + consulta.atributos.get("comparativaError"));
                }
            } finally { aviso = false; actor = usuario("rol_abm_prueba"); }
            com.lowagie.text.pdf.PdfReader lector = new com.lowagie.text.pdf.PdfReader(generado);
            try {
                exigir(lector.getNumberOfPages() > 0, "El PDF generado por Jasper se abre");
            } finally {
                lector.close();
            }
            for (int canal = 0; canal < 3; canal++) {
                exigir(Arrays.equals(generado, descarga(canal)),
                        "Req, RP y preparacion del aviso obtienen el PDF generado, canal " + canal);
            }
            post(abrir);
            exigir(altas == 1 && bajas == 0, "Repetir el mismo POST no duplica el PDF");
            ComprasComparativaRecuperacionActionTest.Peticion otraApertura = formularioApertura();
            post(otraApertura);
            exigir(altas == 1 && bajas == 0 && Boolean.TRUE.equals(otraApertura.atributos.get("comparativaDocumentoDisponible")),
                    "Otra apertura encuentra el mismo PDF sin volver a generarlo");
            exigir(req.isReclamoRP() && vinculo.getIdReclamoPrestacionalInt() == rp
                    && req.getIdPrestadorAdjudicadoInt() == GANADOR && originales.size() == 2 && !aviso && !oc,
                    "La generacion conserva el requerimiento, RP, adjudicado y presupuestos");
        } finally {
            Files.deleteIfExists(subida.toPath());
        }
    }

    private void probar() throws Exception {
        preparar();
        try {
            RecuperacionDocumentoComparativaHelper.Contexto c=new RecuperacionDocumentoComparativaHelper().consultar(req,tema());
            exigir(c!=null && !c.generable && !c.disponible,"Ofertas sin transcribir "+id);firma=c.huella;
            ComprasComparativaRecuperacionActionTest.Peticion transporte = formulario();
            metodo = "GET";
            exigir(post(transporte).indexOf("POST") >= 0 && altas == 0, "GET rechazado antes de consumir el token");
            exigir(String.valueOf(renderNuevo(transporte).atributos.get("comparativaError")).indexOf("POST") >= 0,
                    "El rechazo se conserva entre accion y nueva peticion de render");
            transporte.parametros.put("comparativa_modo", "GENERAR");
            exigir(post(transporte).indexOf("POST") >= 0 && altas == 0, "GET tampoco puede ejecutar GENERAR");
            transporte.parametros.put("comparativa_modo", "DOCUMENTO");
            transporte.parametros.remove("cmd"); metodo = "POST";
            exigir(!"OK".equals(post(transporte)) && altas == 0, "Multipart sin comando explicito no recupera el PDF");
            transporte.parametros.put("cmd", "RECUPERAR_DOCUMENTO_COMPARATIVA");
            tipo = "application/x-www-form-urlencoded";
            exigir(post(transporte).indexOf("POST") >= 0 && altas == 0, "POST sin multipart rechazado");
            tipo = "multipart/form-data; boundary=prueba";
            difiere=true;exigir(post(transporte).indexOf("difieren")>=0 && altas==0, "El token sigue disponible tras los rechazos de transporte");difiere=false;
            difiere=true;exigir(post(formulario()).indexOf("difieren")>=0 && altas==0,"Discordancia real del cotejo impide el POST");difiere=false;
            actor=usuario("rol_view_prueba");exigir(post(formulario()).indexOf("ABM")>=0 && altas==0,"Rechazo de rol");actor=usuario("rol_abm_prueba");
            grupo=999L;exigir(!"OK".equals(post(formulario())) && altas==0,"POST de otro grupo");grupo=GRUPO;
            empresa=999L;exigir(!"OK".equals(post(formulario())) && altas==0,"POST de otra empresa");empresa=EMPRESA;
            aviso=true;exigir(!"OK".equals(post(formulario())) && altas==0,"Reserva de aviso impide el alta");aviso=false;
            oc=true;exigir(!"OK".equals(post(formulario())) && altas==0,"OC impide el alta");oc=false;
            req.setEstado(46);exigir(!"OK".equals(post(formulario())) && altas==0,"Cambio a PARA AUTORIZAR impide recuperar");req.setEstado(44);
            String origen=originales.get(0).getNombrePersistido();byte[] bytesOriginal=archivos.get(origen);
            byte[] cambiado=(byte[])bytesOriginal.clone();cambiado[14]^=1;archivos.put(origen,cambiado);
            exigir(!"OK".equals(post(formulario())) && altas==0,"Cambio de presupuesto con metadata intacta entre vista y POST");archivos.put(origen,bytesOriginal);
            DLFileEntry adicional = entrada(950, rp + "-17", "Presupuesto comercial", pdf("Oferta complementaria"));
            RecuperacionDocumentoComparativaHelper documental = new RecuperacionDocumentoComparativaHelper();
            RecuperacionDocumentoComparativaHelper.Contexto conRp = documental.consultar(req, tema(), rp + "-17");
            exigir("950".equals(conRp.idsFuentesRp) && !firma.equals(conRp.huella), "El titulo visible del RP identifica y sella el archivo exacto");
            ComprasComparativaRecuperacionActionTest.Peticion seleccion = formulario();
            seleccion.parametros.put("cmd", "REVISAR_FUENTES_COMPARATIVA");
            seleccion.parametros.put("comparativa_fuentes_rp", rp + "-17");
            post(seleccion);
            ComprasComparativaRecuperacionActionTest.Peticion vistaRp = renderNuevo(seleccion);
            exigir(vistaRp.atributos.get("comparativaSeleccionRp") == null && altas == 0,
                    "La pantalla de consulta abre sin pedir identificadores de los archivos fuente");
            byte[] bytesRp = archivos.get(adicional.getName());
            byte[] alteradoRp = (byte[])bytesRp.clone();
            alteradoRp[14] ^= 1;
            firma = conRp.huella;
            archivos.put(adicional.getName(), alteradoRp);
            ComprasComparativaRecuperacionActionTest.Peticion cambiadoRp = formulario();
            cambiadoRp.parametros.put("comparativa_fuentes_rp", "950");
            exigir(!"OK".equals(post(cambiadoRp)) && altas == 0, "POST rechaza el adicional de RP con mismo ID/version y bytes distintos");
            exigir("950".equals(cambiadoRp.render.get("comparativa_fuentes_rp")), "El rechazo conserva la seleccion para revisarla");
            archivos.put(adicional.getName(), bytesRp);
            adicional.setVersion(2.0);
            cambiadoRp = formulario(); cambiadoRp.parametros.put("comparativa_fuentes_rp", "950");
            exigir(!"OK".equals(post(cambiadoRp)) && altas == 0, "POST rechaza la nueva version del mismo adicional aunque tenga iguales bytes");
            adicional.setVersion(1.0);
            adicional.setTitle((rp+1) + "-17");
            cambiadoRp = formulario(); cambiadoRp.parametros.put("comparativa_fuentes_rp", "950");
            exigir(!"OK".equals(post(cambiadoRp)) && altas == 0, "Una entrada de otro RP no se puede asociar");
            adicional.setTitle(rp + "-ComparativaCompra_" + id);
            cambiadoRp = formulario(); cambiadoRp.parametros.put("comparativa_fuentes_rp", "950");
            exigir(!"OK".equals(post(cambiadoRp)) && altas == 0, "La propia comparativa no se puede usar como fuente");
            adicional.setTitle(rp + "-17");
            exigir(!"OK".equals(post(formulario())) && altas == 0, "El POST no puede omitir una fuente verificada desde GET");
            firma=c.huella;
            fallaLectura=true;int antes=rollbacks;
            exigir(!"OK".equals(post(formulario())) && altas==1 && bajas==1 && canonico==null && rollbacks==antes+1,"Fallo despues de crear compensa el PDF y revierte");
            ComprasComparativaRecuperacionActionTest.Peticion p=formulario();
            p.parametros.put("comparativa_huella_documental", conRp.huella);
            p.parametros.put("comparativa_fuentes_rp", "950");
            String respuesta=post(p); exigir("OK".equals(respuesta) && altas==2 && commits==1,"POST DOCUMENTO real "+id+" "+respuesta);
            ComprasComparativaRecuperacionActionTest.Peticion vistaNueva = renderNuevo(p);
            exigir(Boolean.TRUE.equals(vistaNueva.atributos.get("comparativaDocumentoRecuperado"))
                    && Boolean.TRUE.equals(vistaNueva.atributos.get("comparativaDocumentoDisponible")),
                    "Exito y PDF disponibles en una peticion nueva de render");
            vistaNueva.render.putAll(p.render);
            exigir(renderNuevo(vistaNueva).atributos.get("comparativaDocumentoRecuperado") == null,
                    "Volver a cargar la URL no repite la confirmacion");
            exigir(!"OK".equals(post(p)) && altas==2,"Mismo token no repite el alta");
            exigir(!"OK".equals(post(formulario())) && altas==2 && commits==1,"Token nuevo sobre canonicidad existente no reemplaza");
            for(int canal=0;canal<3;canal++) exigir(Arrays.equals(comparativa,descarga(canal)),"Mismos bytes por lector "+canal+" Req "+id);
            archivos.put(adicional.getName(), alteradoRp);
            for (int canal=0;canal<3;canal++) rechazoLectura(canal, "El adicional de RP cambio con la misma version");
            archivos.put(adicional.getName(), bytesRp);
            adicional.setVersion(2.0);
            for (int canal=0;canal<3;canal++) rechazoLectura(canal, "Nueva version del adicional archivado");
            adicional.setVersion(1.0);
            archivos.put(origen,cambiado);for(int canal=0;canal<3;canal++) rechazoLectura(canal,"Fuente alterada con la misma version");archivos.put(origen,bytesOriginal);
            byte[] reemplazo=(byte[])comparativa.clone();reemplazo[14]^=1;archivos.put(canonico.getName(),reemplazo);
            for(int canal=0;canal<3;canal++) rechazoLectura(canal,"PDF cambiado con metadata intacta");archivos.put(canonico.getName(),comparativa);
            grupo=999L;servicio.setScopeGroupId(grupo);for(int canal=0;canal<3;canal++) rechazoLectura(canal,"Grupo ajeno");grupo=GRUPO;servicio.setScopeGroupId(grupo);
            empresa=999L;servicio.setCompanyId(empresa);for(int canal=0;canal<3;canal++) rechazoLectura(canal,"Empresa ajena");empresa=EMPRESA;servicio.setCompanyId(empresa);
            difiere=true;rechazoLectura(2,"Cambios en el RP despues del alta impiden preparar el correo");
            exigir(Arrays.equals(comparativa,descarga(0)), "La consulta historica no prepara el envio");difiere=false;
            vista=false;rechazoLectura(1,"RP con rol de reapertura sin VIEW");rechazoLectura(2,"Notificador sin VIEW");vista=true;
            actor=usuario("sin_permiso");rechazoLectura(0,"Compras sin rol");actor=usuario("rol_abm_prueba");
            req.setEstado(46);exigir(Arrays.equals(comparativa,descarga(0)) && Arrays.equals(comparativa,descarga(1)),
                    "Archivo disponible en Req y RP despues del pase");
            exigir(commits==1 && altas-bajas==1 && vinculo.getIdReclamoPrestacionalInt()==rp && req.getIdPrestadorAdjudicadoInt()==GANADOR,
                    "Un solo alta persistente conserva el RP y adjudicado");
        } finally { Files.deleteIfExists(subida.toPath()); }
    }
}
