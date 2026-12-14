import java.io.*;
import java.lang.reflect.*;
import java.math.BigDecimal;
import com.liferay.portal.kernel.upload.UploadPortletRequest;
import com.liferay.portal.theme.ThemeDisplay;
import com.liferay.portal.service.ServiceContext;
import com.liferay.portal.security.permission.PermissionChecker;
import com.liferay.portlet.documentlibrary.model.DLFileEntry;
import com.liferay.portlet.documentlibrary.model.impl.DLFileEntryImpl;
import com.liferay.portlet.documentlibrary.service.DLFileEntryLocalService;
import com.liferay.portlet.documentlibrary.service.DLFileEntryLocalServiceUtil;
import com.liferay.documentlibrary.service.DLLocalService;
import com.liferay.documentlibrary.service.DLLocalServiceUtil;
import java.sql.*;
import java.util.*;
import ar.com.ospim.compras.requerimientos.beans.*;
import ar.com.ospim.compras.requerimientos.documentos.*;
import ar.com.ospim.compras.requerimientos.helper.*;
import ar.com.ospim.compras.requerimientos.service.*;
import ar.com.ospim.global.beans.Empresa;

/** Helpers reales; unicamente datos, JDBC y DL se sustituyen en sus fronteras. */
public class ComprasDocumentosTransaccionTest {
    private interface Scenario {void run() throws Exception;}
    private static int passed;
    private static int failed;
    private static void test(String name,Scenario action) {
        try {action.run();passed++;System.out.println("PASS "+name);}
        catch(Throwable error) {failed++;System.out.println("FAIL "+name+": "+error);error.printStackTrace(System.out);}
    }
    private static void check(boolean value,String message) {if(!value)throw new AssertionError(message);}
    private static void reject(Scenario action) throws Exception {
        try {action.run();}catch(Exception expected){return;}
        throw new AssertionError("La operacion invalida fue aceptada.");
    }
    private static Object invoke(Method method,Object target,Object[] args) throws Exception {
        try{return method.invoke(target,args);}catch(InvocationTargetException error){if(error.getCause() instanceof Exception)throw (Exception)error.getCause();throw error;}
    }
    private static Object defaults(Class type) {
        if(type==Boolean.TYPE)return Boolean.FALSE;
        if(type==Integer.TYPE)return Integer.valueOf(0);
        if(type==Long.TYPE)return Long.valueOf(0);
        return null;
    }
    private static RequerimientoCompraPresupuesto copy(RequerimientoCompraPresupuesto original) throws Exception {
        RequerimientoCompraPresupuesto result=new RequerimientoCompraPresupuesto();
        for(Field field:RequerimientoCompraPresupuesto.class.getDeclaredFields()) {
            if(Modifier.isStatic(field.getModifiers()))continue;
            field.setAccessible(true);Object value=field.get(original);
            if(value instanceof java.util.Date)value=((java.util.Date)value).clone();
            field.set(result,value);
        }
        return result;
    }
    private static final class Fixture implements InvocationHandler {
        final List<String> events=new ArrayList<String>();
        final List<Integer> lockedDocumentIds=new ArrayList<Integer>();
        final ComprasFuenteDatosFixture data=new ComprasFuenteDatosFixture(){
            public List<RequerimientoCompraPresupuesto> listarOrdenesMedicas(Connection con,int id) throws Exception {
                return listarDocumentos(con,id,RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_ORDEN_MEDICA);
            }
            public RequerimientoCompraPresupuesto bloquearDocumento(Connection con,int req,int doc) throws Exception {
                events.add("lock-documento");lockedDocumentIds.add(Integer.valueOf(doc));return super.bloquearDocumento(con,req,doc);
            }
        };
        final Map<Integer,String> envios=new HashMap<Integer,String>();
        final List<Map<Integer,Object>> bindings=new ArrayList<Map<Integer,Object>>();
        final List<String> statements=new ArrayList<String>();
        Map<Integer,RequerimientoCompraPresupuesto> beforeDocuments;
        Map<Integer,String> beforeEnvios;
        final Connection con;
        final Storage service;
        final EditarRequerimientoCompraServiceUtil.Transaccion tx;
        RequerimientoCompra req;
        int inserts;
        int insertFailAt;
        int commits;
        int rollbacks;
        int closes;
        int comparisonWrites;
        int nextId=500;
        int adjudWrites;
        String headerAuditUser;
        boolean failAdjudMark;
        boolean useJdbcStatus;
        boolean failEmpresa;
        boolean failStatus;
        boolean failCommit;
        boolean failRollback;
        boolean rpPresent;
        boolean failComparison;
        Integer duplicateReq;
        String ultimaReceta;
        Fixture() throws Exception {
            data.cargarConfiguracionPrueba();data.instalar();
            data.configuracion.put("COMPRAS_ESTADOS_ADMINISTRAR_PRESUPUESTOS","42");
            req=RequerimientoCompra.paraMapeo();req.setIdRequerimientoCompra(7001);req.setEstado(42);
            req.setIdSector(Integer.valueOf(2));req.setSectorDescripcion("PRESTACIONES MEDICAS");
            data.requerimientos.put(Integer.valueOf(7001),req);
            RequerimientoCompraSector sector=new RequerimientoCompraSector();sector.setId(Integer.valueOf(2));sector.setDescripcion("LEGALES");data.sectores.add(sector);
            envios.put(Integer.valueOf(101),"ENVIADO");envios.put(Integer.valueOf(102),"ENVIADO");
            con=(Connection)Proxy.newProxyInstance(Connection.class.getClassLoader(),new Class[]{Connection.class},this);
            service=new Storage(this);
            tx=transaction(service,con);
            Field instance=EditarRequerimientoCompraServiceUtil.class.getDeclaredField("instance");instance.setAccessible(true);instance.set(null,service);
            begin();
        }
        void begin() throws Exception {
            beforeDocuments=new HashMap<Integer,RequerimientoCompraPresupuesto>();
            for(Map.Entry<Integer,RequerimientoCompraPresupuesto> e:data.documentos.entrySet())beforeDocuments.put(e.getKey(),copy(e.getValue()));
            beforeEnvios=new HashMap<Integer,String>(envios);
        }
        void empresa() {req.setEstado(41);req.setSectorDescripcion("LEGALES");}
        void sameConnection() {
            for(Connection actual:data.conexiones)check(actual==con,"Se abrio una lectura fuera de la transaccion.");
            check(commits==0&&closes==0,"El Helper cerro o confirmo la transaccion del caller.");
        }
        public Object invoke(Object proxy,Method method,Object[] args) throws Throwable {
            String name=method.getName();
            if("prepareStatement".equals(name)||"prepareCall".equals(name)) {
                String sql=(String)args[0];statements.add(sql);
                if(sql.contains("compras.bloquear_requerimiento_y_detalles("))events.add("lock-cabecera");
                return statement(sql);
            }
            if("commit".equals(name)){commits++;if(failCommit)throw new SQLException("COMMIT_SIMULADO");return null;}
            if("rollback".equals(name)) {
                rollbacks++;if(failRollback)throw new SQLException("ROLLBACK_SIMULADO");
                data.documentos.clear();for(Map.Entry<Integer,RequerimientoCompraPresupuesto> e:beforeDocuments.entrySet())data.documentos.put(e.getKey(),copy(e.getValue()));
                envios.clear();envios.putAll(beforeEnvios);comparisonWrites=0;return null;
            }
            if("close".equals(name)){closes++;return null;}
            if("toString".equals(name))return "JDBC_FIXTURE_SIN_RED";
            return defaults(method.getReturnType());
        }
        Object statement(final String sql) {
            final Map<Integer,Object> values=new HashMap<Integer,Object>();bindings.add(values);
            return Proxy.newProxyInstance(CallableStatement.class.getClassLoader(),new Class[]{CallableStatement.class},new InvocationHandler(){
                public Object invoke(Object proxy,Method method,Object[] args) throws Throwable {
                    String name=method.getName();
                    if(name.startsWith("set")&&args!=null&&args.length>=2&&args[0] instanceof Integer){values.put((Integer)args[0],"setNull".equals(name)?null:args[1]);return null;}
                    if("getConnection".equals(name))return con;
                    if("executeQuery".equals(name)) {
                        boolean exists=true;int value=sql.contains("compras.usuario_conexion_compras(")?999:1;
                        if(sql.contains("compras.quitar_adjudicacion_empresas(")) {
                            adjudWrites++;events.add("limpiar-adjudicacion");for(RequerimientoCompraPresupuesto row:data.documentos.values())if(row.isCotizacionEmpresa())row.setEmpresaAdjudicada(false);
                        } else if(sql.contains("compras.marcar_cotizacion_empresa(")) {
                            if(failAdjudMark)throw new SQLException("ADJUDICACION_SIMULADA");adjudWrites++;events.add("marcar-adjudicacion");data.documentos.get((Integer)values.get(Integer.valueOf(1))).setEmpresaAdjudicada(true);
                        } else if(sql.contains("compras.auditar_edicion_requerimiento(")) {
                            events.add("auditar-adjudicacion");headerAuditUser=(String)values.get(Integer.valueOf(1));
                        } else if(sql.contains("compras.buscar_vinculo_rp_para_edicion(")) {
                            exists=rpPresent;
                        } else if(sql.contains("compras.buscar_receta_duplicada(")) {
                            exists=duplicateReq!=null;value=exists?duplicateReq.intValue():0;
                        } else if(sql.contains("compras.guardar_cabecera_comparativa(") || sql.contains("compras.guardar_detalle_comparativa(")) {
                            if(failComparison)throw new SQLException("COMPARATIVA_SIMULADA");comparisonWrites++;value=999;
                        }
                        return rows(exists,value);
                    }
                    return defaults(method.getReturnType());
                }
            });
        }
        ResultSet rows(final boolean exists,final int value) {
            return (ResultSet)Proxy.newProxyInstance(ResultSet.class.getClassLoader(),new Class[]{ResultSet.class},new InvocationHandler(){
                int cursor;
                public Object invoke(Object proxy,Method method,Object[] args) {
                    if("next".equals(method.getName()))return Boolean.valueOf(exists&&cursor++==0);
                    if("getInt".equals(method.getName()))return Integer.valueOf(value);
                    if("getLong".equals(method.getName()))return Long.valueOf(value);
                    if("getBoolean".equals(method.getName()))return Boolean.valueOf(value!=0);
                    if("getString".equals(method.getName()))return String.valueOf(value);
                    return defaults(method.getReturnType());
                }
            });
        }
    }
    private static final class Storage extends EditarRequerimientoCompraServiceImpl {
        final Fixture f;
        Storage(Fixture fixture){f=fixture;}
        private void con(Connection actual){check(actual==f.con,"La escritura recibio otra conexion.");}
        public Transaccion abrirTransaccion() throws Exception {f.begin();return nativeTransaction(this,f.con);}
        public int insertarDocumento(Connection con,RequerimientoCompraPresupuesto p,String usuario) throws Exception {
            con(con);f.events.add("insertar");f.inserts++;
            if(f.insertFailAt==f.inserts)throw new SQLException("INSERT_DOC_SIMULADO");
            int id=++f.nextId;RequerimientoCompraPresupuesto row=copy(p);row.setIdRequerimientoPresupuesto(Integer.valueOf(id));f.data.documentos.put(Integer.valueOf(id),row);return id;
        }
        public String bloquearEstadoPrestadorCotizacion(Connection con,int req,int prest) {
            con(con);f.events.add("lock-prestador");return f.envios.get(Integer.valueOf(prest));
        }
        public boolean actualizarEstadoPrestadorCotizacion(Connection con,int req,int prest,String expected,String next,String user) throws Exception {
            con(con);f.events.add("estado:"+next);
            if(f.failStatus||!expected.equals(f.envios.get(Integer.valueOf(prest))))return false;
            if(f.useJdbcStatus&&!super.actualizarEstadoPrestadorCotizacion(con,req,prest,expected,next,user))return false;
            f.envios.put(Integer.valueOf(prest),next);return true;
        }
        public boolean cambiarBajaDocumento(Connection con,int req,int doc,boolean activate,boolean clear,String user) {
            con(con);f.events.add("baja:"+activate);RequerimientoCompraPresupuesto row=f.data.documentos.get(Integer.valueOf(doc));
            row.setBajaFecha(activate?null:new java.util.Date());if(clear)row.setEmpresaAdjudicada(false);return true;
        }
        public void bloquearClaveReceta(Connection con,int req,java.util.Date fecha,String receta) {con(con);f.events.add("lock-receta");f.ultimaReceta=receta;}
        public Integer buscarRequerimientoRecetaDuplicada(Connection con,int req,java.util.Date fecha,String receta,int excluded) {
            con(con);f.events.add("buscar-receta");check(excluded==48,"Estado excluido de receta no configurable");return f.duplicateReq;
        }
        public boolean actualizarEmpresaDocumento(Connection con,int req,int doc,String nombre,String cuit,String suc,String user) throws Exception {
            con(con);if(f.failEmpresa)throw new SQLException("SQL_PRIVADO_SIMULADO");f.events.add("empresa");RequerimientoCompraPresupuesto row=f.data.documentos.get(Integer.valueOf(doc));row.setDescripcionEmpresa(nombre);row.setEmpresaCuit(cuit);row.setEmpresaSucursal(suc);return true;
        }
    }
    private static EditarRequerimientoCompraServiceImpl.Transaccion nativeTransaction(EditarRequerimientoCompraServiceImpl impl,Connection con) throws Exception {
        Constructor ctor=EditarRequerimientoCompraServiceImpl.Transaccion.class.getDeclaredConstructor(new Class[]{EditarRequerimientoCompraServiceImpl.class,Connection.class});ctor.setAccessible(true);
        return (EditarRequerimientoCompraServiceImpl.Transaccion)ctor.newInstance(new Object[]{impl,con});
    }
    private static EditarRequerimientoCompraServiceUtil.Transaccion transaction(EditarRequerimientoCompraServiceImpl impl,Connection con) throws Exception {
        Constructor ctor=EditarRequerimientoCompraServiceUtil.Transaccion.class.getDeclaredConstructor(new Class[]{EditarRequerimientoCompraServiceImpl.Transaccion.class});ctor.setAccessible(true);
        return (EditarRequerimientoCompraServiceUtil.Transaccion)ctor.newInstance(new Object[]{nativeTransaction(impl,con)});
    }
    private static RequerimientoCompraPresupuesto presupuesto(int id,int prest) {
        RequerimientoCompraPresupuesto p=new RequerimientoCompraPresupuesto();p.setIdRequerimiento(Integer.valueOf(7001));p.setIdRequerimientoPresupuesto(Integer.valueOf(id));p.setIdPrestador(Integer.valueOf(prest));
        p.setDlGroupId(Long.valueOf(10136));p.setDlFolderId(Long.valueOf(200));p.setDlFileEntryId(Long.valueOf(300+id));p.setDlFileUuid("doc-fixture");p.setNombreOriginal("presupuesto.pdf");p.setNombrePersistido("presupuesto-"+id+".pdf");p.setTitulo("Presupuesto fixture");return p;
    }
    private static RequerimientoCompraPresupuesto empresa(int id,String cuit,String suc) {
        RequerimientoCompraPresupuesto p=presupuesto(id,101);p.setTipoDocumento(Integer.valueOf(3));p.setIdPrestador(null);p.setEmpresaCuit(cuit);p.setEmpresaSucursal(suc);p.setDescripcionEmpresa("Empresa fixture");return p;
    }
    private static OrdenMedicaValidada orden(String receta) {
        return new OrdenMedicaValidada(new File("fixture-validado.pdf"),"orden.pdf","pdf","application/pdf",java.sql.Date.valueOf("2020-10-10"),receta);
    }
    private static DocumentoComprasCreado documento() {return new DocumentoComprasCreado(10136,200,300,"uuid-fixture","orden-persistida.pdf","Orden fixture");}
    private static void miembro(Fixture f){f.req.setEstado(41);f.req.setAfiliadoCuilTitular("20000000001");f.req.setAfiliadoInt(Integer.valueOf(0));}
    private static List<RequerimientoCompraComparativa> comparativa(Fixture f) {
        RequerimientoCompraDetalle origen=new RequerimientoCompraDetalle();origen.setIdPrestacion(Integer.valueOf(1001));
        f.req.setDetalles(new ArrayList<RequerimientoCompraDetalle>());f.req.getDetalles().add(origen);
        RequerimientoCompraComparativa c=RequerimientoCompraComparativa.paraMapeo();c.setIdComparativa(10);c.setIdRequerimiento(7001);c.setIdPrestador(101);c.setPrestacionesEsperadas("1001");
        RequerimientoCompraComparativaDetalle d=new RequerimientoCompraComparativaDetalle();d.setIdDetalle(20);d.setIdPrestacion(1001);c.getDetalles().add(d);
        return new ArrayList<RequerimientoCompraComparativa>(Collections.singletonList(c));
    }
    private static Map<String,String> entrada() {
        Map<String,String> result=new HashMap<String,String>();result.put("prestador_101","101");result.put("fecha_101","10/10/2020");result.put("pago_101","30");result.put("plazo_101","24/48");result.put("validez_101","24");result.put("envio_101","Beneficiario");result.put("cantidad_101_1001","1");result.put("importe_101_1001","100");return result;
    }
    private static void noBusinessCall(Fixture f) {
        for(String sql:f.statements) {
            String lower=sql.toLowerCase(java.util.Locale.ROOT);
            check(lower.indexOf("call compras.registrar_requerimiento")<0&&lower.indexOf("call compras.baja_")<0&&lower.indexOf("call compras.reactivar_")<0&&lower.indexOf("bloquear_guardado_comparativa")<0&&lower.indexOf("call compras.editar_empresa")<0&&lower.indexOf("call compras.completar_empresa")<0&&lower.indexOf("call compras.guardar_empresa_adjudicada")<0,"CALL funcional en bridge publico: "+sql);
        }
    }
    private static Map<Integer,Object> binding(Fixture f,String fragment) {
        for(int i=f.statements.size()-1;i>=0;i--)if(f.statements.get(i).indexOf(fragment)>=0)return f.bindings.get(i);
        throw new AssertionError("Falta sentencia raw esperada: "+fragment);
    }
    private static com.liferay.portal.theme.ThemeDisplay temaOferta(final com.liferay.portal.service.ServiceContext contexto, final String nombreRol) {
        final com.liferay.portal.model.Role rol = (com.liferay.portal.model.Role)Proxy.newProxyInstance(
                com.liferay.portal.model.Role.class.getClassLoader(),new Class[]{com.liferay.portal.model.Role.class},new InvocationHandler(){
                    public Object invoke(Object p,Method m,Object[] a) {
                        if ("getName".equals(m.getName())) return nombreRol;
                        return defaults(m.getReturnType());
                    }
                });
        com.liferay.portal.model.User user = (com.liferay.portal.model.User)Proxy.newProxyInstance(
                com.liferay.portal.model.User.class.getClassLoader(),new Class[]{com.liferay.portal.model.User.class},new InvocationHandler(){
                    public Object invoke(Object p,Method m,Object[] a) {
                        if ("getRoles".equals(m.getName())) return Collections.singletonList(rol);
                        if ("getUserId".equals(m.getName())) return Long.valueOf(contexto.getUserId());
                        if ("getCompanyId".equals(m.getName())) return Long.valueOf(contexto.getCompanyId());
                        if ("getScreenName".equals(m.getName())) return "fixture";
                        return defaults(m.getReturnType());
                    }
                });
        com.liferay.portal.theme.ThemeDisplay tema = new com.liferay.portal.theme.ThemeDisplay() {
            public long getUserId() { return contexto.getUserId(); }
            public long getCompanyId() { return contexto.getCompanyId(); }
            public long getScopeGroupId() { return contexto.getScopeGroupId(); }
        };
        tema.setUser(user);
        tema.setPermissionChecker((com.liferay.portal.security.permission.PermissionChecker)Proxy.newProxyInstance(
                com.liferay.portal.security.permission.PermissionChecker.class.getClassLoader(),
                new Class[]{com.liferay.portal.security.permission.PermissionChecker.class},new InvocationHandler(){
                    public Object invoke(Object p,Method m,Object[] a) {
                        if ("getUserId".equals(m.getName())) return Long.valueOf(contexto.getUserId());
                        return defaults(m.getReturnType());
                    }
                }));
        tema.setSignedIn(true);
        return tema;
    }

    private static File evidence;
    private static final class DlBoundary {
        final Object fixture;
        final Class fixtureType;
        final com.liferay.portal.service.ServiceContext context;
        final List<String> deleted=new ArrayList<String>();
        final List<String> created=new ArrayList<String>();
        final File pdf;
        boolean failDelete;
        DlBoundary() throws Exception {
            fixtureType=Class.forName("ComprasDocumentosPermisoAltaTest$Fixture");Constructor ctor=fixtureType.getDeclaredConstructor(new Class[0]);ctor.setAccessible(true);fixture=ctor.newInstance(new Object[0]);
            method("install").invoke(fixture,new Object[0]);Field field=fixtureType.getDeclaredField("context");field.setAccessible(true);context=(com.liferay.portal.service.ServiceContext)field.get(fixture);
            final Field service=com.liferay.portlet.documentlibrary.service.DLFileEntryLocalServiceUtil.class.getDeclaredField("_service");service.setAccessible(true);final Object original=service.get(null);
            service.set(null,Proxy.newProxyInstance(com.liferay.portlet.documentlibrary.service.DLFileEntryLocalService.class.getClassLoader(),new Class[]{com.liferay.portlet.documentlibrary.service.DLFileEntryLocalService.class},new InvocationHandler(){
                public Object invoke(Object proxy,Method m,Object[] args)throws Throwable {
                    if("deleteFileEntry".equals(m.getName())&&args!=null&&args.length==2) {
                        deleted.add(String.valueOf(args[1]));if(failDelete)throw new com.liferay.portal.SystemException("DELETE_DL_SIMULADO");return null;
                    }
                    try {Object result=m.invoke(original,args);if("addFileEntry".equals(m.getName()))created.add(String.valueOf(args[2]));return result;}catch(InvocationTargetException error){throw error.getCause();}
                }
            }));
            Method pdfMethod=ComprasDocumentosPermisoAltaTest.class.getDeclaredMethod("generarPdf",new Class[0]);pdfMethod.setAccessible(true);byte[] bytes=(byte[])pdfMethod.invoke(null,new Object[0]);
            pdf=File.createTempFile("documentos-tx-fixture-",".pdf",evidence);FileOutputStream output=new FileOutputStream(pdf);try{output.write(bytes);}finally{output.close();}
        }
        private Method method(String name)throws Exception {Method m=fixtureType.getDeclaredMethod(name,new Class[0]);m.setAccessible(true);return m;}
        void close()throws Exception {try{method("restore").invoke(fixture,new Object[0]);}finally{if(!pdf.delete())throw new IOException("No se pudo retirar PDF sintetico.");}}
        int adds()throws Exception {Field f=fixtureType.getDeclaredField("adds");f.setAccessible(true);return f.getInt(fixture);}
    }
    private static List<PresupuestoCompraHelper.PresupuestoEntrada> batch(Fixture f,DlBoundary dl,int count) {
        f.data.configuracion.put("COMPRAS_ROLES","VIEW=VIEW_COMPRAS;ABM=ABM_COMPRAS;ANULAR=ANULAR_COMPRAS;COTIZAR=COTIZAR_COMPRAS;AUTORIZAR=AUTORIZAR_COMPRAS");
        List<PresupuestoCompraHelper.PresupuestoEntrada> result=new ArrayList<PresupuestoCompraHelper.PresupuestoEntrada>();
        for(int i=0;i<count;i++) {PrestadorCotizacion prest=new PrestadorCotizacion();prest.setIdPrestador(101+i);prest.setDescripcion("Prestador fixture "+i);prest.setEstadoEnvio("ENVIADO");f.data.prestadores.add(prest);result.add(new PresupuestoCompraHelper.PresupuestoEntrada(i,dl.pdf,"presupuesto.pdf",101+i));}
        return result;
    }
    // Simula las entradas y los bytes de DL. Las decisiones, el parseo del PDF y la transaccion son productivos.
    private static final class AdjuntosDL extends DocumentoLibraryComprasHelper implements InvocationHandler {
        final Map<Long,DLFileEntry> entradas = new HashMap<Long,DLFileEntry>();
        final Map<String,byte[]> archivos = new HashMap<String,byte[]>();
        final Field entradasDL = DLFileEntryLocalServiceUtil.class.getDeclaredField("_service");
        final Field contenidoDL = DLLocalServiceUtil.class.getDeclaredField("_service");
        final Object entradasPrevias;
        final Object contenidoPrevio;
        final ServiceContext contexto;

        AdjuntosDL(ServiceContext contexto) throws Exception {
            super(contexto);
            this.contexto = contexto;
            entradasDL.setAccessible(true);
            contenidoDL.setAccessible(true);
            entradasPrevias = entradasDL.get(null);
            contenidoPrevio = contenidoDL.get(null);
            entradasDL.set(null, Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{DLFileEntryLocalService.class}, this));
            contenidoDL.set(null, Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{DLLocalService.class}, this));
        }
        void restaurar() throws Exception {
            entradasDL.set(null, entradasPrevias);
            contenidoDL.set(null, contenidoPrevio);
        }
        public long obtenerMaximoTamanoArchivo() { return 2 * 1024 * 1024; }
        public DocumentoComprasCreado crearOrdenMedica(int id, OrdenMedicaValidada orden) throws Exception {
            byte[] bytes = java.nio.file.Files.readAllBytes(orden.getArchivo().toPath());
            DLFileEntry entrada = new DLFileEntryImpl();
            entrada.setFileEntryId(8000L + entradas.size());
            entrada.setFolderId(200);
            entrada.setGroupId(contexto.getScopeGroupId());
            entrada.setCompanyId(contexto.getCompanyId());
            entrada.setUuid("uuid-" + entrada.getFileEntryId());
            entrada.setName("orden-" + entrada.getFileEntryId() + ".pdf");
            entrada.setTitle(orden.getNombreOriginal());
            entrada.setVersion(1.0);
            entrada.setSize(bytes.length);
            entradas.put(Long.valueOf(entrada.getFileEntryId()), entrada);
            archivos.put(entrada.getName(), bytes);
            return new DocumentoComprasCreado(entrada.getGroupId(), entrada.getFolderId(), entrada.getFileEntryId(),
                    entrada.getUuid(), entrada.getName(), entrada.getTitle());
        }
        public Object invoke(Object proxy, Method metodo, Object[] args) throws Throwable {
            String nombre = metodo.getName();
            if ("getDLFileEntry".equals(nombre)) return entradas.get(args[0]);
            if ("getFileEntry".equals(nombre)) {
                for (DLFileEntry entrada : entradas.values()) {
                    if (Long.valueOf(entrada.getFolderId()).equals(args[0]) && entrada.getName().equals(args[1])) return entrada;
                }
            }
            if ("getFileAsStream".equals(nombre)) return new ByteArrayInputStream(archivos.get(args[2]));
            if ("deleteFileEntry".equals(nombre) && args[0] instanceof DLFileEntry) {
                DLFileEntry entrada = (DLFileEntry)args[0];
                entradas.remove(Long.valueOf(entrada.getFileEntryId()));
                archivos.remove(entrada.getName());
                return null;
            }
            throw new AssertionError("Llamada a DL inesperada: " + nombre);
        }
    }

    private static UploadPortletRequest ordenMultipart(final File archivo, final String fecha, final String receta) {
        return (UploadPortletRequest)Proxy.newProxyInstance(UploadPortletRequest.class.getClassLoader(),
                new Class[]{UploadPortletRequest.class}, new InvocationHandler() {
            public Object invoke(Object proxy,Method m,Object[] args) {
                if ("getFile".equals(m.getName()) && "orden_medica".equals(args[0])) return archivo;
                if ("getFileName".equals(m.getName()) && "orden_medica".equals(args[0])) return "orden.pdf";
                if ("getParameter".equals(m.getName())) {
                    if ("fecha_adjunto".equals(args[0])) return fecha;
                    if ("numero_receta".equals(args[0])) return receta;
                }
                return defaults(m.getReturnType());
            }
        });
    }

    private static void probarRectificacionAdjuntos() throws Exception {
        final int id = 128;
        final Fixture f = new Fixture();
        final DlBoundary dl = new DlBoundary();
        AdjuntosDL adjuntos = new AdjuntosDL(dl.context);
        try {
            batch(f,dl,0);
            f.data.requerimientos.remove(Integer.valueOf(7001));
            f.req.setIdRequerimientoCompra(id);
            f.req.setEstado(42); // ENVIADO A COTIZAR en la configuracion de la prueba.
            f.data.requerimientos.put(Integer.valueOf(id), f.req);
            f.rpPresent = true;
            final RequerimientoCompraPresupuesto cotizacion = presupuesto(90,101);
            cotizacion.setTipoDocumento(Integer.valueOf(1));
            cotizacion.setIdRequerimiento(Integer.valueOf(id));
            f.data.documentos.put(Integer.valueOf(90), cotizacion);
            RequerimientoCompraPresupuesto ajena = presupuesto(91,101);
            ajena.setIdRequerimiento(Integer.valueOf(129));
            ajena.setTipoDocumento(Integer.valueOf(RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_ORDEN_MEDICA));
            f.data.documentos.put(Integer.valueOf(91), ajena);
            ThemeDisplay tema = temaOferta(dl.context,"ABM_COMPRAS");
            tema.setPermissionChecker((PermissionChecker)Proxy.newProxyInstance(PermissionChecker.class.getClassLoader(),
                    new Class[]{PermissionChecker.class}, new InvocationHandler() {
                public Object invoke(Object p,Method m,Object[] a) {
                    if ("getUserId".equals(m.getName())) return Long.valueOf(dl.context.getUserId());
                    if ("hasPermission".equals(m.getName())) return Boolean.TRUE;
                    return defaults(m.getReturnType());
                }
            }));
            List<RequerimientoCompraPresupuesto> inicial = DocumentoLibraryComprasHelper.listarAdjuntosRectificacion(id,tema);
            check(inicial.isEmpty(), "se confundio el presupuesto con una orden medica");
            String vacia = DocumentoLibraryComprasHelper.revisionAdjuntos(inicial);
            UploadPortletRequest archivo = ordenMultipart(dl.pdf,"2020-10-10","a 1");
            adjuntos.rectificarAdjunto(id,"AGREGAR",0,vacia,archivo,tema);
            List<RequerimientoCompraPresupuesto> alta = DocumentoLibraryComprasHelper.listarAdjuntosRectificacion(id,tema);
            check(alta.size()==1 && "A1".equals(alta.get(0).getNumeroReceta())
                    && alta.get(0).getIdRequerimiento().intValue()==id && f.commits==1,"no persistio la primera orden");
            int anterior = alta.get(0).getIdRequerimientoPresupuesto().intValue();
            String vigente = DocumentoLibraryComprasHelper.revisionAdjuntos(alta);
            exigirRechazoAdjunto(adjuntos,id,"AGREGAR",0,vacia,archivo,tema);
            exigirRechazoAdjunto(adjuntos,id,"RETIRAR",90,vigente,null,tema);
            exigirRechazoAdjunto(adjuntos,id,"RETIRAR",91,vigente,null,tema);
            exigirRechazoAdjunto(adjuntos,129,"RETIRAR",anterior,vigente,null,tema);
            exigirRechazoAdjunto(adjuntos,id,"RETIRAR",anterior,vigente,null,temaOferta(dl.context,"VIEW_COMPRAS"));
            f.req.setEstado(48);
            exigirRechazoAdjunto(adjuntos,id,"RETIRAR",anterior,vigente,null,tema);
            f.req.setEstado(42);
            check(f.commits==1 && adjuntos.entradas.size()==1,"un rechazo modifico los archivos");
            int reversiones = f.rollbacks;
            f.insertFailAt = f.inserts + 1;
            try {
                adjuntos.rectificarAdjunto(id,"REEMPLAZAR",anterior,vigente,archivo,tema);
                throw new AssertionError("el reemplazo con error de persistencia se presento como guardado");
            } catch (SQLException esperada) {
                check("INSERT_DOC_SIMULADO".equals(esperada.getMessage()),"fallo inesperado");
            }
            check(f.rollbacks==reversiones+1 && f.commits==1 && f.data.documentos.get(anterior).isActivo()
                    && adjuntos.entradas.size()==1 && adjuntos.entradas.containsKey(alta.get(0).getDlFileEntryId()),
                    "el rollback del reemplazo no conservo la orden anterior o dejo el archivo nuevo");
            adjuntos.rectificarAdjunto(id,"REEMPLAZAR",anterior,vigente,ordenMultipart(dl.pdf,"2020-10-11","A2"),tema);
            List<RequerimientoCompraPresupuesto> nuevas = DocumentoLibraryComprasHelper.listarAdjuntosRectificacion(id,tema);
            check(nuevas.size()==1 && "A2".equals(nuevas.get(0).getNumeroReceta()) && !f.data.documentos.get(anterior).isActivo(),
                    "no versiono la orden seleccionada");
            adjuntos.rectificarAdjunto(id,"RETIRAR",nuevas.get(0).getIdRequerimientoPresupuesto().intValue(),
                    DocumentoLibraryComprasHelper.revisionAdjuntos(nuevas),null,tema);
            check(DocumentoLibraryComprasHelper.listarAdjuntosRectificacion(id,tema).isEmpty() && adjuntos.entradas.size()==2,
                    "el retiro debe conservar los dos originales");
            check(f.data.documentos.get(90).isActivo() && cotizacion.getDlFileEntryId().equals(f.data.documentos.get(90).getDlFileEntryId())
                    && f.data.documentos.get(91).isActivo() && f.rpPresent && f.req.getEstado()==42
                    && f.adjudWrites==0 && f.comparisonWrites==0 && f.commits==3,
                    "la rectificacion altero el presupuesto, estado, RP o adjudicacion");
        } finally {
            adjuntos.restaurar();
            dl.close();
        }
    }
    private static void exigirRechazoAdjunto(AdjuntosDL gestor,int req,String operacion,int doc,String revision,
            UploadPortletRequest archivo,ThemeDisplay tema) throws Exception {
        try {
            gestor.rectificarAdjunto(req,operacion,doc,revision,archivo,tema);
        } catch (IllegalArgumentException esperado) {
            return;
        }
        throw new AssertionError("Se acepto un formulario incorrecto para " + operacion);
    }
    public static void main(String[] args) throws Exception {
        // Ninguna dependencia del portal puede enviar datos durante esta prueba.
        System.setSecurityManager(new SecurityManager() {
            public void checkPermission(java.security.Permission permiso) { }
            public void checkPermission(java.security.Permission permiso,Object contexto) { }
            public void checkConnect(String host,int puerto) {
                throw new SecurityException("La prueba documental no permite conexiones de red.");
            }
            public void checkConnect(String host,int puerto,Object contexto) { checkConnect(host,puerto); }
        });
        evidence=new File(args[0]);
        com.liferay.portal.kernel.util.PortalClassLoaderUtil.setClassLoader(ComprasDocumentosTransaccionTest.class.getClassLoader());
        com.liferay.portal.util.PropsValues.PERMISSIONS_USER_CHECK_ALGORITHM=5;
        test("alta proveedor cambia ENVIADO a COTIZADO misma TX y sin commit interno",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();int id=new PresupuestoCompraHelper().registrarAsociacionEnTransaccion(f.tx,presupuesto(0,101),"fixture");
            check(id>0&&"COTIZADO".equals(f.envios.get(Integer.valueOf(101))),"alta o estado omitido");f.sameConnection();
        }});
        test("estado permitido de presupuesto viene de DB sin matriz fija",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.req.setEstado(43);f.data.configuracion.put("COMPRAS_ESTADOS_ADMINISTRAR_PRESUPUESTOS","43");
            new PresupuestoCompraHelper().registrarAsociacionEnTransaccion(f.tx,presupuesto(0,101),"fixture");f.sameConnection();
        }});
        test("estado fuera de configuracion no escribe presupuesto",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();f.req.setEstado(43);reject(new Scenario(){public void run() throws Exception{new PresupuestoCompraHelper().registrarAsociacionEnTransaccion(f.tx,presupuesto(0,101),"fixture");}});check(f.inserts==0,"escritura previa a validacion");
        }});
        test("duplicado activo de prestador rechaza y baja no bloquea nueva alta",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();RequerimientoCompraPresupuesto p=presupuesto(20,101);f.data.documentos.put(Integer.valueOf(20),p);
            reject(new Scenario(){public void run() throws Exception{new PresupuestoCompraHelper().registrarAsociacionEnTransaccion(f.tx,presupuesto(0,101),"fixture");}});
            p.setBajaFecha(new java.util.Date());new PresupuestoCompraHelper().registrarAsociacionEnTransaccion(f.tx,presupuesto(0,101),"fixture");
        }});
        test("prestador no habilitado no inserta presupuesto", new Scenario() {
            public void run() throws Exception {
                String[] estados = {null, "PENDIENTE", "ERROR", "ENVIANDO"};
                for (int i = 0; i < estados.length; i++) {
                    final Fixture f = new Fixture();
                    f.envios.put(Integer.valueOf(101), estados[i]);
                    reject(new Scenario() {
                        public void run() throws Exception {
                            new PresupuestoCompraHelper().registrarAsociacionEnTransaccion(
                                    f.tx, presupuesto(0, 101), "fixture");
                        }
                    });
                    check(f.inserts == 0, "se inserto con estado invalido");
                    f.sameConnection();
                }
            }
        });
        test("prestador cotizado sin documento permite asociar su primer PDF", new Scenario() {
            public void run() throws Exception {
                Fixture f = new Fixture();
                f.envios.put(Integer.valueOf(101), "COTIZADO");
                int id = new PresupuestoCompraHelper().registrarAsociacionEnTransaccion(
                        f.tx, presupuesto(0, 101), "fixture");
                check(id > 0 && f.inserts == 1 && f.data.documentos.size() == 1,
                        "no se asocio el documento faltante");
                check("COTIZADO".equals(f.envios.get(Integer.valueOf(101))),
                        "cambio el estado de la oferta existente");
                f.sameConnection();
            }
        });
        test("prestador cotizado rechaza un segundo presupuesto activo", new Scenario() {
            public void run() throws Exception {
                final Fixture f = new Fixture();
                PresupuestoCompraHelper helper = new PresupuestoCompraHelper();
                helper.registrarAsociacionEnTransaccion(f.tx, presupuesto(0, 101), "fixture");
                try {
                    helper.registrarAsociacionEnTransaccion(f.tx, presupuesto(0, 101), "fixture");
                    throw new AssertionError("se acepto un segundo presupuesto activo");
                } catch (IllegalArgumentException esperado) {
                    check("El prestador ya tiene otro presupuesto activo.".equals(esperado.getMessage()),
                            "el rechazo debe identificar el presupuesto duplicado");
                }
                check(f.inserts == 1 && f.data.documentos.size() == 1, "se duplico el documento");
                f.sameConnection();
            }
        });
        test("prestador incorporado admite su primer presupuesto sin correo", new Scenario() {
            public void run() throws Exception {
                Fixture f = new Fixture();
                f.envios.put(Integer.valueOf(101), PrestadorCotizacion.INCORPORADO);
                int id = new PresupuestoCompraHelper().registrarAsociacionEnTransaccion(
                        f.tx, presupuesto(0, 101), "fixture");
                check(id > 0 && "COTIZADO".equals(f.envios.get(Integer.valueOf(101))),
                        "no registro la oferta externa");
                f.sameConnection();
            }
        });
        test("ultimo presupuesto restaura ENVIADO con locks cabecera documento prestador",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.data.documentos.put(Integer.valueOf(20),presupuesto(20,101));f.envios.put(Integer.valueOf(101),"COTIZADO");
            check(new PresupuestoCompraHelper().cambiarAsociacionEnTransaccion(f.tx,7001,20,false,"fixture"),"baja sin resultado");
            check("ENVIADO".equals(f.envios.get(Integer.valueOf(101))),"no restauro ENVIADO");check(f.events.indexOf("lock-cabecera")<f.events.indexOf("lock-documento")&&f.events.indexOf("lock-documento")<f.events.indexOf("lock-prestador"),"orden de locks modificado");f.sameConnection();
        }});
        test("baja con otro presupuesto activo mantiene COTIZADO",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.data.documentos.put(Integer.valueOf(20),presupuesto(20,101));f.data.documentos.put(Integer.valueOf(21),presupuesto(21,101));f.envios.put(Integer.valueOf(101),"COTIZADO");
            new PresupuestoCompraHelper().cambiarAsociacionEnTransaccion(f.tx,7001,20,false,"fixture");check("COTIZADO".equals(f.envios.get(Integer.valueOf(101))),"restauro antes del ultimo");
        }});
        test("reactivacion restaura COTIZADO y rechaza otro activo",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();RequerimientoCompraPresupuesto p=presupuesto(20,101);p.setBajaFecha(new java.util.Date());f.data.documentos.put(Integer.valueOf(20),p);
            new PresupuestoCompraHelper().cambiarAsociacionEnTransaccion(f.tx,7001,20,true,"fixture");check(p.isActivo()&&"COTIZADO".equals(f.envios.get(Integer.valueOf(101))),"reactivacion incompleta");
            p.setBajaFecha(new java.util.Date());f.data.documentos.put(Integer.valueOf(21),presupuesto(21,101));reject(new Scenario(){public void run() throws Exception{new PresupuestoCompraHelper().cambiarAsociacionEnTransaccion(f.tx,7001,20,true,"fixture");}});
        }});
        test("fallo parcial de estado se revierte con rollback del caller",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();f.data.documentos.put(Integer.valueOf(20),presupuesto(20,101));f.envios.put(Integer.valueOf(101),"COTIZADO");f.begin();f.failStatus=true;
            reject(new Scenario(){public void run() throws Exception{new PresupuestoCompraHelper().cambiarAsociacionEnTransaccion(f.tx,7001,20,false,"fixture");}});f.tx.rollback();check(f.data.documentos.get(Integer.valueOf(20)).isActivo()&&"COTIZADO".equals(f.envios.get(Integer.valueOf(101))),"rollback no restauro ambos efectos");
        }});
        test("empresa duplica CUIT y sucursal nula sin escribir",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();f.empresa();f.data.documentos.put(Integer.valueOf(20),empresa(20,"20123456786",null));
            reject(new Scenario(){public void run() throws Exception{new PresupuestoCompraHelper().registrarAsociacionEnTransaccion(f.tx,empresa(0,"20123456786",null),"fixture");}});check(f.inserts==0,"duplicado empresa escrito");
        }});
        test("empresa con sucursal verifica padron en misma conexion",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.empresa();f.data.empresas.add(new Empresa("20123456786","0001","Empresa padron"));new PresupuestoCompraHelper().registrarAsociacionEnTransaccion(f.tx,empresa(0,"20123456786","0001"),"fixture");f.sameConnection();
        }});
        test("reactivacion empresa rechaza duplicado sin prestador",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();f.empresa();RequerimientoCompraPresupuesto p=empresa(20,"20123456786",null);p.setBajaFecha(new java.util.Date());f.data.documentos.put(Integer.valueOf(20),p);f.data.documentos.put(Integer.valueOf(21),empresa(21,"20123456786",null));
            reject(new Scenario(){public void run() throws Exception{new PresupuestoCompraHelper().cambiarAsociacionEnTransaccion(f.tx,7001,20,true,"fixture");}});check(!p.isActivo(),"reactivacion parcial");
        }});
        test("completar Empresa preserva sucursal y CUIT inmutable",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();f.empresa();f.data.empresas.add(new Empresa("20123456786","0001","Empresa padron"));f.data.documentos.put(Integer.valueOf(20),empresa(20,"20123456786","0001"));
            new PresupuestoCompraHelper().actualizarEmpresaEnTransaccion(f.tx,7001,20,null,"20123456786",null,true,"fixture");check("0001".equals(f.data.documentos.get(Integer.valueOf(20)).getEmpresaSucursal()),"borro sucursal");
            reject(new Scenario(){public void run() throws Exception{new PresupuestoCompraHelper().actualizarEmpresaEnTransaccion(f.tx,7001,20,null,"20999999999",null,true,"fixture");}});f.sameConnection();
        }});
        test("editar Empresa admite OC configurada y preserva identidad",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.empresa();f.req.setEstado(45);f.data.documentos.put(Integer.valueOf(20),empresa(20,"20123456786",null));new PresupuestoCompraHelper().actualizarEmpresaEnTransaccion(f.tx,7001,20,"Nombre nuevo","20123456786",null,false,"fixture");check("Nombre nuevo".equals(f.data.documentos.get(Integer.valueOf(20)).getDescripcionEmpresa()),"nombre no actualizado");
        }});
        test("rectificar adjuntos del 128 con RP y solo presupuesto: alta, rechazos, reemplazo y retiro",new Scenario(){
            public void run() throws Exception { probarRectificacionAdjuntos(); }
        });
        test("orden medica normaliza receta y bloquea antes de consultar duplicado",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();miembro(f);DocumentoLibraryComprasHelper.registrarOrdenMedicaEnTransaccion(f.tx,7001,orden(" a 1\t\n "),documento(),"fixture");
            check("A1".equals(f.ultimaReceta)&&"A1".equals(f.data.documentos.get(Integer.valueOf(501)).getNumeroReceta()),"normalizacion distinta");check(f.events.indexOf("lock-cabecera")<f.events.indexOf("lock-receta")&&f.events.indexOf("lock-receta")<f.events.indexOf("buscar-receta"),"orden de lock/consulta");f.sameConnection();
        }});
        test("receta duplicada no inserta documento",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();miembro(f);f.duplicateReq=Integer.valueOf(9001);reject(new Scenario(){public void run() throws Exception{DocumentoLibraryComprasHelper.registrarOrdenMedicaEnTransaccion(f.tx,7001,orden("a1"),documento(),"fixture");}});check(f.inserts==0,"duplicado insertado");
        }});
        test("receta opcional o requerimiento sin afiliado no toma lock funcional",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.req.setEstado(41);DocumentoLibraryComprasHelper.registrarOrdenMedicaEnTransaccion(f.tx,7001,orden(null),documento(),"fixture");check(!f.events.contains("lock-receta"),"lock indebido sin receta");
        }});
        test("limite receta viene de DB y techo de columna no se sobrepasa",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();miembro(f);f.data.configuracion.put("COMPRAS_LIMITES","RECETA_ORDEN_MEDICA=2");reject(new Scenario(){public void run() throws Exception{DocumentoLibraryComprasHelper.registrarOrdenMedicaEnTransaccion(f.tx,7001,orden("ABC"),documento(),"fixture");}});
            f.data.configuracion.put("COMPRAS_LIMITES","RECETA_ORDEN_MEDICA=101");reject(new Scenario(){public void run() throws Exception{DocumentoLibraryComprasHelper.registrarOrdenMedicaEnTransaccion(f.tx,7001,orden("AB"),documento(),"fixture");}});check(f.inserts==0,"limite incumplido insertado");
        }});
        test("config documental ausente falla sin fallback",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();f.data.configuracion.remove("COMPRAS_ESTADOS_ENVIO");reject(new Scenario(){public void run() throws Exception{new PresupuestoCompraHelper().registrarAsociacionEnTransaccion(f.tx,presupuesto(0,101),"fixture");}});check(f.inserts==0,"acepto config ausente");
        }});
        test("JDBC documental real usa INSERT y UPDATE parametrizados sin CALL negocio",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();EditarRequerimientoCompraServiceImpl real=new EditarRequerimientoCompraServiceImpl();real.insertarDocumento(f.con,presupuesto(0,101),"fixture");real.cambiarBajaDocumento(f.con,7001,20,false,false,"fixture");real.actualizarEstadoPrestadorCotizacion(f.con,7001,101,"ENVIADO","COTIZADO","fixture");
            for(String sql:f.statements)check(sql.indexOf("call compras.registrar_requerimiento")<0&&sql.indexOf("call compras.baja_requerimiento_presupuesto")<0,"decision SQL de negocio conservada en escritura raw");check(f.bindings.get(0).get(Integer.valueOf(1)).equals(Integer.valueOf(7001)),"parametro requerimiento cambiado");check(f.commits==0&&f.closes==0,"JDBC raw cierra conexion del caller");
        }});
        test("advisory SQL conserva namespace y origen autoritativo de la cabecera",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();new EditarRequerimientoCompraServiceImpl().bloquearClaveReceta(f.con,7001,java.sql.Date.valueOf("2020-10-10"),"A1");String sql=FuncionesComprasFixture.cuerpo(f.statements.get(0));check(sql.indexOf("hashtext('compras.orden_medica.receta')")>=0&&sql.indexOf("r.afiliado_cuil_titular")>=0&&sql.indexOf("chr(31)")>=0,"clave distinta de instalada");
        }});
        test("dejar en blanco una oferta anterior no borra el respaldo del adicional", new Scenario() {
            public void run() throws Exception {
                Fixture f = new Fixture();
                List<RequerimientoCompraComparativa> ofertas = comparativa(f);
                RequerimientoCompraComparativaDetalle adicional = ofertas.get(0).getDetalles().get(0);
                adicional.setIdDetalle(90);
                adicional.setPrecioAnterior(true);
                Map<String,String> cambios = entrada();
                cambios.put("cantidad_101_1001", "");
                cambios.put("importe_101_1001", "");
                new RequerimientoCompraComparativaHelper().guardar(f.tx, ofertas, cambios, "fixture");
                check(f.comparisonWrites == 1, "solo debe guardarse la cabecera");
                for (int i = 0; i < f.statements.size(); i++) {
                    if (f.statements.get(i).contains("compras.eliminar_detalle_comparativa(")) {
                        check(f.bindings.get(i).isEmpty(), "el guardado intento eliminar el adicional anterior");
                    }
                }
            }
        });
        test("comparativa guarda JDBC real con guardas Java y conexion del caller",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();new RequerimientoCompraComparativaHelper().guardar(f.tx,comparativa(f),entrada(),"fixture");check(f.comparisonWrites==2,"cabecera y detalle no guardados");
            for(String sql:f.statements)check(sql.indexOf("bloquear_guardado_comparativa")<0,"decision en CALL negocio");f.sameConnection();
        }});
        test("comparativa rechaza dataset cambiado sin mutacion de entrada ni JDBC",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();final List<RequerimientoCompraComparativa> list=comparativa(f);f.req.getDetalles().clear();reject(new Scenario(){public void run() throws Exception{new RequerimientoCompraComparativaHelper().guardar(f.tx,list,entrada(),"fixture");}});check(f.comparisonWrites==0&&list.get(0).getFechaPresupuesto()==null,"mutacion anterior a guardas");
        }});
        test("comparativa rechaza IDs duplicados y RP incluso si no activo",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();final List<RequerimientoCompraComparativa> list=comparativa(f);list.get(0).setPrestacionesEsperadas("1001,1001");reject(new Scenario(){public void run() throws Exception{new RequerimientoCompraComparativaHelper().guardar(f.tx,list,entrada(),"fixture");}});
            list.get(0).setPrestacionesEsperadas("1001");f.rpPresent=true;reject(new Scenario(){public void run() throws Exception{new RequerimientoCompraComparativaHelper().guardar(f.tx,list,entrada(),"fixture");}});check(f.comparisonWrites==0,"guarda RP posterior a escritura");
        }});
        test("comparativa falla persistencia y rollback unico restaura JDBC",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();final List<RequerimientoCompraComparativa> list=comparativa(f);f.failComparison=true;reject(new Scenario(){public void run() throws Exception{new RequerimientoCompraComparativaHelper().guardar(list,entrada(),"fixture");}});check(f.rollbacks==1&&f.commits==0&&f.comparisonWrites==0,"rollback no atomico");
        }});
        test("opciones y defaults comparativa releen DB sin arrays funcionales",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();RequerimientoCompraComparativa c=new RequerimientoCompraComparativa();check(c.getFormaPago().intValue()==45&&"Beneficiario".equals(c.getEnvio()),"default legacy GUI distinto");
            f.data.configuracion.put("COMPRAS_COMPARATIVA_PAGO","75;90");f.data.configuracion.put("COMPRAS_COMPARATIVA_VALIDEZ","72;96");f.data.configuracion.put("COMPRAS_COMPARATIVA_PLAZO","7 dias;15 dias");f.data.configuracion.put("COMPRAS_COMPARATIVA_ENVIO","Destino & especial;Retiro");f.data.configuracion.put("COMPRAS_COMPARATIVA_DEFAULTS","PAGO=90;PLAZO=7 dias;VALIDEZ=96;ENVIO=Destino & especial");
            c=new RequerimientoCompraComparativa();check(c.getFormaPago().intValue()==90&&c.getValidezPresupuesto().intValue()==96&&"Destino & especial".equals(c.getEnvio()),"default cacheado");check(f.data.lecturas("COMPRAS_COMPARATIVA_PAGO")==2,"lecturas constructor extra");
            List<RequerimientoCompraComparativa> list=comparativa(f);Map<String,String> input=entrada();input.put("pago_101","75");input.put("validez_101","72");input.put("plazo_101","15 dias");input.put("envio_101","Destino & especial");new RequerimientoCompraComparativaHelper().aplicarEntrada(f.tx,list,input);check(list.get(0).getFormaPago().intValue()==75,"rechazo nueva opcion DB");f.sameConnection();
        }});
        test("paraMapeo comparativa evita lecturas ocultas y preserva historico",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.data.configuracion.clear();RequerimientoCompraComparativa c=RequerimientoCompraComparativa.paraMapeo();c.setFormaPago(Integer.valueOf(30));check(f.data.lecturas.isEmpty()&&c.getFormaPago().intValue()==30,"factory consulto DB o aplico default");
        }});
        test("TODAS opciones numericas se validan aunque se elija una valida",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();final List<RequerimientoCompraComparativa> list=comparativa(f);
            for(String bad:new String[]{"30;mal","30;0","30;2147483648","30;030","30;30"}) {
                f.data.configuracion.put("COMPRAS_COMPARATIVA_PAGO",bad);reject(new Scenario(){public void run() throws Exception{new RequerimientoCompraComparativaHelper().aplicarEntrada(f.tx,list,entrada());}});
            }
            f.data.configuracion.put("COMPRAS_COMPARATIVA_PAGO","30;45;60");f.data.configuracion.put("COMPRAS_COMPARATIVA_VALIDEZ","24;bad");reject(new Scenario(){public void run() throws Exception{RequerimientoCompraComparativaHelper.cargarOpciones();}});check(list.get(0).getFechaPresupuesto()==null,"mutacion previa a validar configcompleta");
        }});
        test("defaults ausentes extra duplicados o fuera lista fallan sin fallback",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();for(String bad:new String[]{"PAGO=45;PLAZO=48/72;VALIDEZ=48","PAGO=45;PLAZO=48/72;VALIDEZ=48;ENVIO=Beneficiario;EXTRA=x","PAGO=75;PLAZO=48/72;VALIDEZ=48;ENVIO=Beneficiario","PAGO=45;PAGO=45;PLAZO=48/72;VALIDEZ=48;ENVIO=Beneficiario"}) {
                f.data.configuracion.put("COMPRAS_COMPARATIVA_DEFAULTS",bad);reject(new Scenario(){public void run() throws Exception{new RequerimientoCompraComparativa();}});
            }
        }});
        test("opciones vacias duplicadas controles o ausentes fallan cerradas",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();for(String bad:new String[]{"x;","x;x","x;\nY",""}) {f.data.configuracion.put("COMPRAS_COMPARATIVA_ENVIO",bad);reject(new Scenario(){public void run() throws Exception{RequerimientoCompraComparativaHelper.cargarOpciones();}});}
            f.data.configuracion.remove("COMPRAS_COMPARATIVA_ENVIO");reject(new Scenario(){public void run() throws Exception{new RequerimientoCompraComparativa();}});
        }});
        test("carga de comparativa guarda PDF e importes de prestador ya cotizado", new Scenario() {
            public void run() throws Exception {
                Fixture f = new Fixture();
                DlBoundary dl = new DlBoundary();
                try {
                    PresupuestoCompraHelper.PresupuestoEntrada archivo = batch(f, dl, 1).get(0);
                    RequerimientoCompraComparativa oferta = comparativa(f).get(0);
                    f.envios.put(Integer.valueOf(101), "COTIZADO");
                    new PresupuestoCompraHelper().guardarPresupuestoComparativa(
                            oferta, archivo, entrada(), dl.context, "fixture");
                    check(f.commits == 1 && f.rollbacks == 0 && f.data.documentos.size() == 1,
                            "el primer PDF no quedo asociado en una sola transaccion");
                    check(f.comparisonWrites == 2 && dl.adds() == 1 && dl.deleted.isEmpty(),
                            "no se guardaron juntos el PDF y los importes");
                    check("COTIZADO".equals(f.envios.get(Integer.valueOf(101))),
                            "no se conservo la oferta cotizada");
                    for (Connection con : f.data.conexiones) {
                        check(con == f.con, "lectura de comparativa fuera de la transaccion");
                    }
                } finally {
                    dl.close();
                }
            }
        });
        test("fallo al asociar PDF de prestador cotizado revierte y compensa el archivo", new Scenario() {
            public void run() throws Exception {
                Fixture f = new Fixture();
                DlBoundary dl = new DlBoundary();
                try {
                    PresupuestoCompraHelper.PresupuestoEntrada archivo = batch(f, dl, 1).get(0);
                    RequerimientoCompraComparativa oferta = comparativa(f).get(0);
                    f.envios.put(Integer.valueOf(101), "COTIZADO");
                    f.failStatus = true;
                    try {
                        new PresupuestoCompraHelper().guardarPresupuestoComparativa(
                                oferta, archivo, entrada(), dl.context, "fixture");
                        throw new AssertionError("se acepto una asociacion incompleta");
                    } catch (IllegalStateException esperado) {
                        check(esperado.getMessage().indexOf("No se pudo registrar el presupuesto") >= 0,
                                "el fallo debe provenir de la actualizacion del estado");
                    }
                    check(f.rollbacks == 1 && f.commits == 0 && f.data.documentos.isEmpty(),
                            "se conservo una asociacion parcial");
                    check(f.comparisonWrites == 0 && dl.adds() == 1 && dl.deleted.size() == 1,
                            "no se compenso el PDF o se guardaron importes parciales");
                    check("COTIZADO".equals(f.envios.get(Integer.valueOf(101))),
                            "el rechazo modifico el estado original");
                } finally {
                    dl.close();
                }
            }
        });
        test("batch real DL y presupuesto confirma una vez sin compensar",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();DlBoundary dl=new DlBoundary();try {int count=new PresupuestoCompraHelper().guardarPresupuestos(7001,batch(f,dl,1),dl.context,"fixture");check(count==1&&f.commits==1&&f.rollbacks==0&&f.data.documentos.size()==1&&dl.adds()==1&&dl.deleted.isEmpty(),"alta no atomica");for(Connection con:f.data.conexiones)check(con==f.con,"lectura funcional global fueraTX");}finally{dl.close();}
        }});
        test("fallo segundo presupuesto revierte todos y compensa DL en orden inverso",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();final DlBoundary dl=new DlBoundary();try {final List<PresupuestoCompraHelper.PresupuestoEntrada> files=batch(f,dl,2);f.insertFailAt=2;reject(new Scenario(){public void run()throws Exception{new PresupuestoCompraHelper().guardarPresupuestos(7001,files,dl.context,"fixture");}});check(f.rollbacks==1&&f.commits==0&&f.data.documentos.isEmpty()&&"ENVIADO".equals(f.envios.get(Integer.valueOf(101))),"rollback parcial");check(dl.adds()==2&&dl.deleted.size()==2&&dl.deleted.get(0).equals(dl.created.get(1))&&dl.deleted.get(1).equals(dl.created.get(0)),"compensacion DL incompleta o desordenada");}finally{dl.close();}
        }});
        test("commit incierto conserva archivo DL y no comunica exito",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();final DlBoundary dl=new DlBoundary();try {final List<PresupuestoCompraHelper.PresupuestoEntrada> files=batch(f,dl,1);f.failCommit=true;reject(new Scenario(){public void run()throws Exception{new PresupuestoCompraHelper().guardarPresupuestos(7001,files,dl.context,"fixture");}});check(f.commits==1&&dl.adds()==1&&dl.deleted.isEmpty(),"elimino archivo con commit incierto");}finally{dl.close();}
        }});
        test("rollback incierto conserva archivos y error de compensacion no da exito",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();final DlBoundary dl=new DlBoundary();try {final List<PresupuestoCompraHelper.PresupuestoEntrada> files=batch(f,dl,1);f.insertFailAt=1;f.failRollback=true;reject(new Scenario(){public void run()throws Exception{new PresupuestoCompraHelper().guardarPresupuestos(7001,files,dl.context,"fixture");}});check(dl.adds()==1&&dl.deleted.isEmpty(),"elimino archivo con rollback incierto");}finally{dl.close();}
            final Fixture f2=new Fixture();final DlBoundary dl2=new DlBoundary();try {final List<PresupuestoCompraHelper.PresupuestoEntrada> files=batch(f2,dl2,1);f2.insertFailAt=1;dl2.failDelete=true;reject(new Scenario(){public void run()throws Exception{new PresupuestoCompraHelper().guardarPresupuestos(7001,files,dl2.context,"fixture");}});check(f2.rollbacks==1&&dl2.deleted.size()==1,"no intento compensacion confirmada");}finally{dl2.close();}
        }});
        test("empresa valida catalogo activo aun si sector no seleccionable",new Scenario(){public void run() throws Exception{
            final Fixture f=new Fixture();f.empresa();f.data.documentos.put(Integer.valueOf(20),empresa(20,"20123456786",null));
            Map<String,Object> row=new HashMap<String,Object>();row.put("id",Integer.valueOf(2));row.put("activo",Boolean.TRUE);f.data.catalogoSectores.add(row);f.data.sectores.clear();
            new PresupuestoCompraHelper().actualizarEmpresaEnTransaccion(f.tx,7001,20,"Nombre","20123456786",null,false,"fixture");
            row.put("activo",Boolean.FALSE);reject(new Scenario(){public void run()throws Exception{new PresupuestoCompraHelper().actualizarEmpresaEnTransaccion(f.tx,7001,20,"Otro","20123456786",null,false,"fixture");}});
            row.put("activo",Boolean.TRUE);row.put("baja",new java.util.Date());reject(new Scenario(){public void run()throws Exception{new PresupuestoCompraHelper().actualizarEmpresaEnTransaccion(f.tx,7001,20,"Otro","20123456786",null,false,"fixture");}});f.sameConnection();
        }});
        test("fallo JDBC empresa entrega mensaje seguro y rollback confirmado",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.empresa();f.data.documentos.put(Integer.valueOf(20),empresa(20,"20123456786",null));f.failEmpresa=true;
            try{new PresupuestoCompraHelper().editarEmpresaCotizacion(7001,20,"Nombre","20123456786",null,"fixture");throw new AssertionError("fallo JDBC aceptado");}
            catch(Exception expected){check(expected.getMessage().indexOf("SQL_PRIVADO")<0&&expected.getCause()!=null,"SQLException filtrada aUI");}
            check(f.rollbacks==1&&f.commits==0,"rollback empresa omitido");
        }});
        test("API publica presupuesto alta baja reactivacion reutiliza guardasJava",new Scenario(){public void run()throws Exception{
            Fixture f=new Fixture();int id=EditarRequerimientoCompraServiceUtil.registrarPresupuesto(presupuesto(0,101),"fixture");
            check(EditarRequerimientoCompraServiceUtil.darDeBajaPresupuesto(id,7001,"fixture"),"bridge baja omitido");check(EditarRequerimientoCompraServiceUtil.reactivarPresupuesto(id,7001),"bridge reactivacion omitido");
            check(f.commits==3&&f.rollbacks==0&&f.data.documentos.get(Integer.valueOf(id)).isActivo()&&"COTIZADO".equals(f.envios.get(Integer.valueOf(101))),"bridge no atomico");noBusinessCall(f);
        }});
        test("API publica empresa respeta tipo y metadata con mismaTX",new Scenario(){public void run()throws Exception{
            Fixture f=new Fixture();f.empresa();int id=EditarRequerimientoCompraServiceUtil.registrarPresupuesto(empresa(0,"20123456786",null),"fixture");
            check(!EditarRequerimientoCompraServiceUtil.darDeBajaPresupuesto(id,7001,"fixture"),"bridge presupuesto acepto documento empresa");
            EditarRequerimientoCompraServiceUtil.editarEmpresaCotizacion(7001,id,"Nombre API","20123456786",null,"fixture");
            check(EditarRequerimientoCompraServiceUtil.darDeBajaCotizacionEmpresa(id,7001,"fixture")&&EditarRequerimientoCompraServiceUtil.reactivarCotizacionEmpresa(id,7001),"bridge empresa no delego");check("Nombre API".equals(f.data.documentos.get(Integer.valueOf(id)).getDescripcionEmpresa()),"metadata omitida");noBusinessCall(f);
        }});
        test("API Transaccion presupuesto y orden mantienen conexion sin commit",new Scenario(){public void run()throws Exception{
            Fixture f=new Fixture();f.empresa();int id=f.tx.registrarPresupuesto(empresa(0,"20123456786",null),"fixture");check(id>0,"TX presupuesto omitido");f.sameConnection();noBusinessCall(f);
            Fixture om=new Fixture();miembro(om);int doc=om.service.registrarOrdenMedica(om.con,7001,orden("API1"),documento(),"fixture");check(doc>0&&"API1".equals(om.ultimaReceta),"bridge orden no valido receta");om.sameConnection();noBusinessCall(om);
        }});
        test("API Comparativa publica valida snapshot Java sin CALLdeguarda",new Scenario(){public void run()throws Exception{
            final Fixture f=new Fixture();final List<RequerimientoCompraComparativa> list=comparativa(f);new RequerimientoCompraComparativaHelper().aplicarEntrada(f.tx,list,entrada());
            new RequerimientoCompraComparativaServiceImpl().guardar(list,new ArrayList<Integer>(),"fixture");check(f.commits==1&&f.comparisonWrites==2,"bridge comparativa no guardo");
            f.req.getDetalles().clear();reject(new Scenario(){public void run()throws Exception{new RequerimientoCompraComparativaServiceImpl().guardar(list,new ArrayList<Integer>(),"fixture");}});check(f.rollbacks==1,"guarda Java API no rechazo snapshot");noBusinessCall(f);
        }});
        test("habilitacion busqueda empresa preserva false y no exige sector activo",new Scenario(){public void run()throws Exception{
            Fixture f=new Fixture();PresupuestoCompraHelper helper=new PresupuestoCompraHelper();check(!helper.esRequerimientoHabilitadoBusquedaEmpresaCotizacion(0)&&!helper.esRequerimientoHabilitadoBusquedaEmpresaCotizacion(-1)&&!helper.esRequerimientoHabilitadoBusquedaEmpresaCotizacion(9000),"ID invalido o inexistente habilitado");
            check(!helper.esRequerimientoHabilitadoBusquedaEmpresaCotizacion(7001),"no pendiente habilitado");f.empresa();f.data.sectores.clear();check(helper.esRequerimientoHabilitadoBusquedaEmpresaCotizacion(7001),"consulta bool exige sectoractivo adicional");
            f.req.setBajaFecha(new java.util.Date());check(!helper.esRequerimientoHabilitadoBusquedaEmpresaCotizacion(7001),"baja habilitada");f.req.setBajaFecha(null);f.req.setSectorDescripcion("PRESTACIONES MEDICAS");check(!helper.esRequerimientoHabilitadoBusquedaEmpresaCotizacion(7001),"sector fuera config habilitado");
            f.data.configuracion.put("COMPRAS_SECTORES_SIN_COTIZACION_PRESTADOR","PRESTACIONES MEDICAS");check(helper.esRequerimientoHabilitadoBusquedaEmpresaCotizacion(7001),"sector de DB cacheado");
        }});
        test("raw documental normaliza auditoria por mismaCon y conserva tabs",new Scenario(){public void run()throws Exception{
            Fixture f=new Fixture();EditarRequerimientoCompraServiceImpl real=new EditarRequerimientoCompraServiceImpl();real.insertarDocumento(f.con,presupuesto(0,101),null);
            check(f.statements.get(0).contains("compras.usuario_conexion_compras("),"fallback no se leyo en conexioncaller");check("999".equals(f.bindings.get(f.bindings.size()-1).get(Integer.valueOf(16))),"no uso current_user en INSERT");
            real.insertarDocumento(f.con,presupuesto(0,101)," \tfixture\t ");check("\tfixture\t".equals(f.bindings.get(f.bindings.size()-1).get(Integer.valueOf(16))),"trim removio tabs noASCII de contrato");check(f.commits==0&&f.closes==0,"auditoria cierra conexion");
        }});
        test("Action real respeta maximo adjuntos DB superior a20 y retorno UI1",new Scenario(){public void run()throws Exception{
            Fixture f=new Fixture();f.data.configuracion.put("COMPRAS_LIMITES","ORDENES_MEDICAS_POR_CARGA=30");
            final Map<String,String> values=new HashMap<String,String>();final Map<String,String> output=new HashMap<String,String>();values.put("orden_medica_count","25");
            javax.portlet.ActionRequest request=(javax.portlet.ActionRequest)Proxy.newProxyInstance(javax.portlet.ActionRequest.class.getClassLoader(),new Class[]{javax.portlet.ActionRequest.class},new InvocationHandler(){public Object invoke(Object p,Method m,Object[] a){if("getParameter".equals(m.getName()))return values.get((String)a[0]);return defaults(m.getReturnType());}});
            javax.portlet.ActionResponse response=(javax.portlet.ActionResponse)Proxy.newProxyInstance(javax.portlet.ActionResponse.class.getClassLoader(),new Class[]{javax.portlet.ActionResponse.class},new InvocationHandler(){public Object invoke(Object p,Method m,Object[] a){if("setRenderParameter".equals(m.getName())&&a[1] instanceof String)output.put((String)a[0],(String)a[1]);return defaults(m.getReturnType());}});
            ar.com.ospim.compras.requerimientos.action.EditarRequerimientoCompraAction action=new ar.com.ospim.compras.requerimientos.action.EditarRequerimientoCompraAction();
            Method count=action.getClass().getDeclaredMethod("obtenerCantidadOrdenesMedicas",new Class[]{javax.portlet.ActionRequest.class});count.setAccessible(true);
            check(((Integer)invoke(count,action,new Object[]{request})).intValue()==25,"Action mantiene maximo fijo20");
            Method copy=action.getClass().getDeclaredMethod("copiarParametrosOrdenesMedicas",new Class[]{javax.portlet.ActionRequest.class,javax.portlet.ActionResponse.class});copy.setAccessible(true);invoke(copy,action,new Object[]{request,response});check("25".equals(output.get("orden_medica_count")),"retorno recorta por20");
            f.data.configuracion.put("COMPRAS_LIMITES","ORDENES_MEDICAS_POR_CARGA=2");values.put("orden_medica_count","3");try{invoke(count,action,new Object[]{request});throw new AssertionError("acepto excedente configurado");}catch(Exception expected){check(expected.getMessage().indexOf("2")>=0,"mensaje no usa limiteactual");}
            values.remove("orden_medica_count");check(((Integer)invoke(count,action,new Object[]{request})).intValue()==1,"defaultUI1 perdido");values.put("orden_medica_count","invalido");invoke(copy,action,new Object[]{request,response});check("1".equals(output.get("orden_medica_count")),"retorno error perdio filaUI1");
        }});
        test("reactivacion proveedor audita politica DB y Empresa conserva ausencia de auditor",new Scenario(){public void run()throws Exception{
            final Fixture f=new Fixture();RequerimientoCompraPresupuesto doc=presupuesto(20,101);doc.setBajaFecha(new java.util.Date());f.data.documentos.put(Integer.valueOf(20),doc);f.useJdbcStatus=true;
            EditarRequerimientoCompraServiceUtil.reactivarPresupuesto(20,7001);check("sistema".equals(binding(f,"compras.actualizar_estado_prestador_cotizacion(").get(Integer.valueOf(2))),"no preservo sistema configuradoinstalled");
            doc.setBajaFecha(new java.util.Date());f.envios.put(Integer.valueOf(101),"ENVIADO");f.data.configuracion.put("COMPRAS_DOCUMENTOS_USUARIO_REACTIVACION","auditor_configurado");new PresupuestoCompraHelper().cambiarAsociacionEnTransaccion(f.tx,7001,20,true,"usuario_recibido");check("auditor_configurado".equals(binding(f,"compras.actualizar_estado_prestador_cotizacion(").get(Integer.valueOf(2))),"politica cacheada o reemplazada por caller");
            StringBuilder longUser=new StringBuilder();for(int i=0;i<101;i++)longUser.append('a');doc.setBajaFecha(new java.util.Date());f.envios.put(Integer.valueOf(101),"ENVIADO");f.data.configuracion.put("COMPRAS_DOCUMENTOS_USUARIO_REACTIVACION",longUser.toString());new PresupuestoCompraHelper().cambiarAsociacionEnTransaccion(f.tx,7001,20,true,null);check(((String)binding(f,"compras.actualizar_estado_prestador_cotizacion(").get(Integer.valueOf(2))).length()==100,"LEFT100 estructural perdido");
            doc.setBajaFecha(new java.util.Date());f.envios.put(Integer.valueOf(101),"ENVIADO");f.data.configuracion.remove("COMPRAS_DOCUMENTOS_USUARIO_REACTIVACION");reject(new Scenario(){public void run()throws Exception{new PresupuestoCompraHelper().cambiarAsociacionEnTransaccion(f.tx,7001,20,true,null);}});check(!doc.isActivo(),"config ausente reactivo parcialmente");
            f.empresa();RequerimientoCompraPresupuesto company=empresa(30,"20123456786",null);company.setBajaFecha(new java.util.Date());f.data.documentos.put(Integer.valueOf(30),company);int reads=f.data.lecturas("COMPRAS_DOCUMENTOS_USUARIO_REACTIVACION");check(new PresupuestoCompraHelper().cambiarAsociacionEnTransaccion(f.tx,7001,30,true,null),"empresa no reactiva");check(reads==f.data.lecturas("COMPRAS_DOCUMENTOS_USUARIO_REACTIVACION"),"empresa aplica politica no existente eninstalled");
        }});
        test("adjudicacion porID publica limpia antes de marcar y audita mismaTX",new Scenario(){public void run()throws Exception{
            Fixture f=new Fixture();f.empresa();RequerimientoCompraPresupuesto old=empresa(30,"20123456786",null);old.setEmpresaAdjudicada(true);f.data.documentos.put(Integer.valueOf(30),old);f.data.documentos.put(Integer.valueOf(20),empresa(20,null,null));
            EditarRequerimientoCompraServiceUtil.guardarEmpresaAdjudicada(7001,20,"fixture");check(f.data.documentos.get(Integer.valueOf(20)).isEmpresaAdjudicada()&&!old.isEmpresaAdjudicada(),"adjudicacion no unica");check(f.events.indexOf("limpiar-adjudicacion")<f.events.indexOf("marcar-adjudicacion")&&f.events.indexOf("marcar-adjudicacion")<f.events.indexOf("auditar-adjudicacion"),"orden UPDATE causa unique transitorio");check(f.lockedDocumentIds.equals(Arrays.asList(new Integer[]{Integer.valueOf(20),Integer.valueOf(30)})),"presupuestos no bloqueadosordenados");check(f.commits==1&&"fixture".equals(f.headerAuditUser),"auditoria o commit omitido");noBusinessCall(f);
        }});
        test("adjudicacionCUIT verifica padron unica activa y limpia conambosnulos",new Scenario(){public void run()throws Exception{
            final Fixture f=new Fixture();f.empresa();f.data.empresas.add(new Empresa("20123456786","0001","Padron"));f.data.documentos.put(Integer.valueOf(20),empresa(20,"20123456786","0001"));new PresupuestoCompraHelper().guardarEmpresaAdjudicadaEnTransaccion(f.tx,7001," 20123456786 "," 0001 ","fixture");check(f.data.documentos.get(Integer.valueOf(20)).isEmpresaAdjudicada(),"CUIT no selecciono fuente");
            f.data.documentos.put(Integer.valueOf(30),empresa(30,"20123456786","0001"));reject(new Scenario(){public void run()throws Exception{new PresupuestoCompraHelper().guardarEmpresaAdjudicadaEnTransaccion(f.tx,7001,"20123456786","0001","fixture");}});
            reject(new Scenario(){public void run()throws Exception{new PresupuestoCompraHelper().guardarEmpresaAdjudicadaEnTransaccion(f.tx,7001,"20123456786",null,"fixture");}});new PresupuestoCompraHelper().guardarEmpresaAdjudicadaEnTransaccion(f.tx,7001,(String)null,(String)null,"fixture");check(!f.data.documentos.get(Integer.valueOf(20)).isEmpresaAdjudicada(),"no limpio seleccion");f.sameConnection();noBusinessCall(f);
        }});
        test("adjudicacion rechaza estado sectorbaja tipoodescripcion antes de escribir",new Scenario(){public void run()throws Exception{
            final Fixture f=new Fixture();f.empresa();f.data.documentos.put(Integer.valueOf(20),empresa(20,null,null));f.req.setEstado(42);reject(new Scenario(){public void run()throws Exception{new PresupuestoCompraHelper().guardarEmpresaAdjudicadaEnTransaccion(f.tx,7001,20,"fixture");}});f.req.setEstado(41);Map<String,Object> sector=new HashMap<String,Object>();sector.put("id",Integer.valueOf(2));sector.put("activo",Boolean.FALSE);f.data.catalogoSectores.add(sector);reject(new Scenario(){public void run()throws Exception{new PresupuestoCompraHelper().guardarEmpresaAdjudicadaEnTransaccion(f.tx,7001,20,"fixture");}});sector.put("activo",Boolean.TRUE);f.data.documentos.get(Integer.valueOf(20)).setDescripcionEmpresa(" ");reject(new Scenario(){public void run()throws Exception{new PresupuestoCompraHelper().guardarEmpresaAdjudicadaEnTransaccion(f.tx,7001,20,"fixture");}});reject(new Scenario(){public void run()throws Exception{new PresupuestoCompraHelper().guardarEmpresaAdjudicadaEnTransaccion(f.tx,7001,-1,"fixture");}});check(f.adjudWrites==0,"guarda posterior a escritura");
        }});
        test("falloalmarcar adjudicacion revierte limpieza enAPI real y noCALL",new Scenario(){public void run()throws Exception{
            final Fixture f=new Fixture();f.empresa();RequerimientoCompraPresupuesto old=empresa(30,null,null);old.setEmpresaAdjudicada(true);f.data.documentos.put(Integer.valueOf(30),old);f.data.documentos.put(Integer.valueOf(20),empresa(20,null,null));f.failAdjudMark=true;reject(new Scenario(){public void run()throws Exception{EditarRequerimientoCompraServiceUtil.guardarEmpresaAdjudicada(7001,20,"fixture");}});check(f.rollbacks==1&&f.commits==0&&f.data.documentos.get(Integer.valueOf(30)).isEmpresaAdjudicada()&&!f.data.documentos.get(Integer.valueOf(20)).isEmpresaAdjudicada(),"limpieza parcial sinrollback");noBusinessCall(f);
        }});
        test("ABM registra propuestas en todos los estados activos aun con RP",new Scenario(){public void run() throws Exception {
            for (int estado=1;estado<=7;estado++) {
                Fixture f=new Fixture(); DlBoundary dl=new DlBoundary();
                try {
                    PresupuestoCompraHelper.PresupuestoEntrada archivo=batch(f,dl,1).get(0);
                    RequerimientoCompraComparativa oferta=comparativa(f).get(0);
                    f.req.setEstado(estado);f.rpPresent=true;f.envios.put(Integer.valueOf(101),"COTIZADO");
                    Map<String,String> datos=entrada();datos.put("revision_oferta","1");
                    new PresupuestoCompraHelper().guardarPresupuestoComparativa(oferta,archivo,datos,dl.context,"fixture",temaOferta(dl.context,"ABM_COMPRAS"));
                    check(f.commits==1 && f.rollbacks==0 && f.data.documentos.size()==1,"no se registro la propuesta del estado "+estado);
                    check(f.req.getEstado()==estado && f.rpPresent,"la carga modifico el estado o el vinculo del RP");
                    check(f.comparisonWrites==2 && f.adjudWrites==0,"la carga altero la adjudicacion vigente");
                    int versiones=0;for(String sql:f.statements)if(sql.contains("registrar_version_oferta("))versiones++;
                    check(versiones==2,"no se preservaron las versiones anterior y nueva");
                    for (Connection con : f.data.conexiones) check(con==f.con,"la propuesta uso otra conexion");
                } finally {dl.close();}
            }
        }});
        test("propuesta con revision desactualizada se rechaza antes del PDF",new Scenario(){public void run() throws Exception {
            final Fixture f=new Fixture();final DlBoundary dl=new DlBoundary();
            try {
                final PresupuestoCompraHelper.PresupuestoEntrada archivo=batch(f,dl,1).get(0);
                final RequerimientoCompraComparativa oferta=comparativa(f).get(0);f.req.setEstado(4);f.rpPresent=true;
                final Map<String,String> datos=entrada();datos.put("revision_oferta","anterior");
                reject(new Scenario(){public void run() throws Exception {
                    new PresupuestoCompraHelper().guardarPresupuestoComparativa(oferta,archivo,datos,dl.context,"fixture",temaOferta(dl.context,"ABM_COMPRAS"));
                }});
                check(f.commits==0 && f.rollbacks==1 && dl.adds()==0 && f.comparisonWrites==0,"una ficha vieja escribio la propuesta");
            } finally {dl.close();}
        }});
        test("COTIZAR no obtiene facultades de rectificacion de ABM",new Scenario(){public void run() throws Exception {
            final Fixture f=new Fixture();final DlBoundary dl=new DlBoundary();
            try {
                final PresupuestoCompraHelper.PresupuestoEntrada archivo=batch(f,dl,1).get(0);
                final RequerimientoCompraComparativa oferta=comparativa(f).get(0);f.req.setEstado(4);f.rpPresent=true;
                final Map<String,String> datos=entrada();datos.put("revision_oferta","1");
                reject(new Scenario(){public void run() throws Exception {
                    new PresupuestoCompraHelper().guardarPresupuestoComparativa(oferta,archivo,datos,dl.context,"fixture",temaOferta(dl.context,"COTIZAR_COMPRAS"));
                }});
                check(f.commits==0 && dl.adds()==0 && f.comparisonWrites==0,"COTIZAR registro una propuesta avanzada");
            } finally {dl.close();}
        }});
        test("ABM reemplaza propuesta de empresa conservando respaldo adjudicado en los siete estados",new Scenario(){public void run() throws Exception {
            for (int estado=1;estado<=7;estado++) {
                Fixture f=new Fixture();DlBoundary dl=new DlBoundary();
                try {
                    batch(f,dl,0);f.empresa();f.req.setEstado(estado);f.rpPresent=true;
                    f.data.empresas.add(new Empresa("20123456786","0001","Empresa padron"));
                    RequerimientoCompraPresupuesto aplicada=empresa(20,"20123456786","0001");
                    aplicada.setEmpresaAdjudicada(true);aplicada.setDlGroupId(Long.valueOf(dl.context.getScopeGroupId()));
                    RequerimientoCompraPresupuesto propuesta=empresa(21,"20123456786","0001");
                    propuesta.setDlGroupId(Long.valueOf(dl.context.getScopeGroupId()));
                    f.data.documentos.put(Integer.valueOf(20),aplicada);f.data.documentos.put(Integer.valueOf(21),propuesta);
                    PresupuestoCompraHelper.PresupuestoEntrada entradaEmpresa=new PresupuestoCompraHelper.PresupuestoEntrada(
                        0,dl.pdf,"nueva_oferta.pdf",0,"20123456786","0001","Empresa padron");
                    new PresupuestoCompraHelper().guardarPresupuestos(7001,Collections.singletonList(entradaEmpresa),dl.context,
                        "fixture",temaOferta(dl.context,"ABM_COMPRAS"),"1");
                    int actuales=0;
                    for(RequerimientoCompraPresupuesto doc:f.data.documentos.values())if(doc.isActivo()&&!doc.isEmpresaAdjudicada())actuales++;
                    check(actuales==1 && aplicada.isActivo() && aplicada.isEmpresaAdjudicada() && !propuesta.isActivo(),
                        "la carga duplico propuestas o retiro el respaldo aplicado en el estado "+estado);
                    check(f.req.getEstado()==estado && f.rpPresent && f.adjudWrites==0 && f.commits==1 && f.rollbacks==0,
                        "la propuesta cambio el estado, RP o adjudicacion de empresa");
                } finally {dl.close();}
            }
        }});
        test("rectificar por ID y agregar ofertas de empresa sin CUIT preserva las otras empresas",new Scenario(){public void run() throws Exception {
            for (int seleccionado = 0; seleccionado <= 1; seleccionado++) {
                Fixture f = new Fixture();
                DlBoundary dl = new DlBoundary();
                try {
                    batch(f, dl, 0);
                    f.empresa();
                    f.req.setEstado(7);
                    RequerimientoCompraPresupuesto primera = empresa(20, null, null);
                    RequerimientoCompraPresupuesto segunda = empresa(21, null, null);
                    primera.setDescripcionEmpresa("Primera empresa");
                    segunda.setDescripcionEmpresa("Segunda empresa");
                    primera.setDlGroupId(Long.valueOf(dl.context.getScopeGroupId()));
                    segunda.setDlGroupId(Long.valueOf(dl.context.getScopeGroupId()));
                    f.data.documentos.put(Integer.valueOf(20), primera);
                    f.data.documentos.put(Integer.valueOf(21), segunda);
                    PresupuestoCompraHelper.PresupuestoEntrada entrada = new PresupuestoCompraHelper.PresupuestoEntrada(
                            0, dl.pdf, "oferta.pdf", 0, null, null, "Empresa nueva");
                    new PresupuestoCompraHelper().rectificarCotizacionEmpresa(7001, seleccionado == 0 ? 0 : 20, entrada,
                            dl.context, temaOferta(dl.context, "ABM_COMPRAS"), "1");
                    check(f.commits == 1 && f.rollbacks == 0 && dl.adds() == 1, "no guardo una unica version");
                    check(primera.isActivo() == (seleccionado == 0) && segunda.isActivo(), "retiro una oferta de otra empresa");
                    String esperado = seleccionado == 0 ? "Empresa nueva" : "Primera empresa";
                    boolean nueva = false;
                    for (RequerimientoCompraPresupuesto doc : f.data.documentos.values()) {
                        if (doc != primera && doc != segunda && doc.isActivo() && esperado.equals(doc.getDescripcionEmpresa())) nueva = true;
                    }
                    check(nueva, "no registro el nuevo PDF con la identidad elegida");
                } finally { dl.close(); }
            }
        }});
        test("empresa rechaza ficha vieja y COTIZAR antes de crear un PDF",new Scenario(){public void run() throws Exception {
            final Fixture f=new Fixture();final DlBoundary dl=new DlBoundary();
            try {
                batch(f,dl,0);f.empresa();f.req.setEstado(7);
                final List<PresupuestoCompraHelper.PresupuestoEntrada> entradasEmpresa=Collections.singletonList(
                    new PresupuestoCompraHelper.PresupuestoEntrada(0,dl.pdf,"oferta.pdf",0,"20123456786","0001","Empresa"));
                reject(new Scenario(){public void run()throws Exception {
                    new PresupuestoCompraHelper().guardarPresupuestos(7001,entradasEmpresa,dl.context,"fixture",temaOferta(dl.context,"ABM_COMPRAS"),"vieja");
                }});
                reject(new Scenario(){public void run()throws Exception {
                    new PresupuestoCompraHelper().guardarPresupuestos(7001,entradasEmpresa,dl.context,"fixture",temaOferta(dl.context,"COTIZAR_COMPRAS"),"1");
                }});
                check(dl.adds()==0 && f.adjudWrites==0 && f.commits==0,"el rechazo de empresa produjo escrituras");
            } finally {dl.close();}
        }});
        test("las salidas usan cantidades impuestos y PDF aplicados aunque exista una oferta nueva",new Scenario(){public void run() throws Exception {
            Fixture f=new Fixture();RequerimientoCompraComparativa columna=comparativa(f).get(0);
            for(RequerimientoCompraDetalle adjudicado:f.req.getDetalles()) adjudicado.setIdPrestador(Integer.valueOf(101));
            columna.setIva(new BigDecimal("99"));columna.setIibb(new BigDecimal("5"));
            org.json.JSONObject cab=new org.json.JSONObject();cab.put("id_comparativa",501);cab.put("iva",new BigDecimal("21"));cab.put("iibb",0);
            org.json.JSONObject fila=new org.json.JSONObject();fila.put("id_detalle",601);fila.put("id_prestacion",columna.getDetalles().get(0).getIdPrestacion());fila.put("cantidad",2);fila.put("importe_unitario",10);
            org.json.JSONObject version=new org.json.JSONObject();version.put("id_requerimiento",7001);version.put("id_prestador",101);version.put("aplicada",true);
            version.put("id_presupuesto",20);version.put("cabecera",cab);version.put("detalles",new org.json.JSONArray().put(fila));
            org.json.JSONObject documento=new org.json.JSONObject();documento.put("id_requerimiento_presupuesto",20);documento.put("dl_file_entry_id",9001);
            version.put("documento",documento);version.put("documento_actual",new org.json.JSONObject(documento.toString()).put("baja_fecha","2026-12-09"));
            RequerimientoCompraComparativaHelper helper=new RequerimientoCompraComparativaHelper();
            helper.usarOfertaAplicada(f.req,Collections.singletonList(columna),version.toString());
            check(columna.getIva().compareTo(new BigDecimal("21"))==0 && columna.getDetalles().get(0).getCantidad().intValue()==2
                    && columna.getDetalles().get(0).getImporteUnitario().compareTo(BigDecimal.TEN)==0,"una propuesta no aplicada se uso como adjudicada");
            check(RequerimientoCompraComparativaHelper.presupuestoAplicado(f.req,version.toString())==20,"se perdio el PDF aplicado al retirarlo de las propuestas");
            version.getJSONObject("documento_actual").put("dl_file_entry_id",9999);
            final String manipulada=version.toString();final RequerimientoCompra req=f.req;
            reject(new Scenario(){public void run()throws Exception {RequerimientoCompraComparativaHelper.presupuestoAplicado(req,manipulada);}});
        }});
        System.out.println("RESULT passed="+passed+" failed="+failed);
        if(failed>0)System.exit(1);
    }
}