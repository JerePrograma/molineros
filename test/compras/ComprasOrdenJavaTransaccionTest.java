import java.lang.reflect.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.locks.ReentrantLock;
import java.math.BigDecimal;
import ar.com.ospim.compras.requerimientos.beans.*;
import ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraOrdenHelper;
import ar.com.ospim.compras.requerimientos.service.*;

public class ComprasOrdenJavaTransaccionTest {
    private static final java.time.LocalDate ENTREGA = RequerimientoCompraOrdenHelper.hoyEntregaEstimada().plusDays(1);
    static int checks;
    static void ok(boolean condicion,String mensaje){if(!condicion)throw new IllegalStateException(mensaje);checks++;}
    static Object defecto(Class c){if(c==Boolean.TYPE)return Boolean.FALSE;if(c==Integer.TYPE)return Integer.valueOf(0);if(c==Long.TYPE)return Long.valueOf(0);return null;}
    static Map<String,Object> fila(Object... datos){Map<String,Object> f=new HashMap<String,Object>();for(int i=0;i<datos.length;i+=2)f.put((String)datos[i],datos[i+1]);return f;}
    static final class BD {
        final ReentrantLock lock=new ReentrantLock();final List<String> sql=Collections.synchronizedList(new ArrayList<String>());
        RequerimientoCompra r; String estadoRp="VINCULADO";Timestamp bajaRp;boolean sinRp; boolean sectorActivo=true; boolean fallarDetalle; boolean casPerdido; int orden; int origen=101;int version;int inserts;int commits;int rollbacks;BigDecimal precio;java.sql.Date fechaEstimada;String condicion;String usuarioModi;int detalle=10;
        byte[] pdfAnterior;
        int rpEmpresa;
        BD() {
            configuracion();BusquedaRequerimientoCompraServiceUtil.permitirLecturaGlobalPreparacion=true;
            r=new RequerimientoCompra();BusquedaRequerimientoCompraServiceUtil.permitirLecturaGlobalPreparacion=false;
            r.setIdRequerimientoCompra(42);r.setEstado(7);r.setIdSector(Integer.valueOf(4));r.setSectorDescripcion("Sistemas");r.setAltaUsr("solicitante");
            RequerimientoCompraDetalle d=new RequerimientoCompraDetalle();d.setId(Integer.valueOf(10));d.setIdRequerimientoCompra(42);d.setTipoItem("OBSERVACION");d.setObservaciones("Equipo de prueba");d.setDescripcionItem(null);d.setCantidad(Integer.valueOf(2));r.getDetalles().add(d);
            BusquedaRequerimientoCompraServiceUtil.requerimiento=r;
            BusquedaRequerimientoCompraServiceUtil.documentos.clear();RequerimientoCompraPresupuesto p=new RequerimientoCompraPresupuesto();p.setIdRequerimientoPresupuesto(Integer.valueOf(101));p.setIdRequerimiento(Integer.valueOf(42));p.setTipoDocumento(Integer.valueOf(3));p.setEmpresaAdjudicada(true);p.setDescripcionEmpresa("Empresa de prueba");BusquedaRequerimientoCompraServiceUtil.documentos.add(p);
        }
        Connection conexion(){return(Connection)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{Connection.class},new Conexion(this));}
    }
    static final class Conexion implements InvocationHandler {
        final BD b;int locks;boolean snap;int orden;int estado;int version;BigDecimal precio;java.sql.Date fechaEstimada;String condicion;
        Conexion(BD b){this.b=b;}
        void bloquear(){b.lock.lock();locks++;if(!snap){snap=true;orden=b.orden;estado=b.r.getEstado();version=b.version;precio=b.precio;fechaEstimada=b.fechaEstimada;condicion=b.condicion;}}
        void soltar(){while(locks>0){locks--;b.lock.unlock();}snap=false;}
        public Object invoke(Object proxy,Method m,Object[] a)throws Throwable {
            String n=m.getName();if(n.equals("prepareStatement")||n.equals("prepareCall")){String sql=(String)a[0];b.sql.add(sql);return Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{n.equals("prepareCall")?CallableStatement.class:PreparedStatement.class},new Sentencia(this,sql));}
            if(n.equals("commit")){b.commits++;soltar();}
            if(n.equals("rollback")){b.rollbacks++;if(snap){b.orden=orden;b.r.setEstado(estado);b.version=version;b.precio=precio;b.fechaEstimada=fechaEstimada;b.condicion=condicion;}soltar();}
            if(n.equals("close"))soltar();return defecto(m.getReturnType());
        }
    }
    static final class Sentencia implements InvocationHandler {
        final Conexion c;final String sql;final Map<Integer,Object> p=new HashMap<Integer,Object>();
        Sentencia(Conexion c,String sql){this.c=c;this.sql=sql;}
        public Object invoke(Object proxy,Method m,Object[] a)throws Throwable {
            String n=m.getName();if(n.startsWith("set")&&a!=null&&a.length>=2)p.put((Integer)a[0],a[1]);
            if(n.equals("execute")){
                c.bloquear();
                if (sql.indexOf("compras.preparar_sustitucion_orden(") >= 0) {
                    if (c.b.orden != 811 || !"Empresa original".equals(p.get(5))) throw new SQLException("OC de origen inesperada.");
                    c.b.pdfAnterior = (byte[])p.get(6);
                    c.b.orden = 0;
                }
                return Boolean.TRUE;
            }
            if(n.equals("executeQuery"))return resultado();if(n.equals("executeUpdate"))return Integer.valueOf(escribir());return defecto(m.getReturnType());
        }
        int escribir()throws SQLException {
            BD b=c.b;
            if(sql.indexOf("compras.insertar_orden_detalle(") >= 0){if(b.fallarDetalle)throw new SQLException("Fallo detalle aislado.");b.precio=(BigDecimal)p.get(5);b.detalle=((Integer)p.get(3)).intValue();return 1;}
            if(sql.indexOf("compras.confirmar_estado_desde_orden(") >= 0){if(b.casPerdido)return 0;b.r.setEstado(((Integer)p.get(1)).intValue());b.usuarioModi=(String)p.get(2);return 1;}
            if(sql.indexOf("compras.actualizar_orden_comercial(") >= 0){if(b.casPerdido)return 0;b.version++;b.condicion=(String)p.get(1);return 1;}
            if(sql.indexOf("compras.completar_orden_precio(") >= 0){if(b.precio!=null)return 0;b.precio=(BigDecimal)p.get(1);return 1;}
            throw new SQLException("Escritura inesperada: "+sql);
        }
        ResultSet resultado()throws Exception {
            BD b=c.b;List<Map<String,Object>> f=new ArrayList<Map<String,Object>>();
            if(sql.indexOf("compras.bloquear_filas_orden(")>=0||sql.indexOf("compras.orden_bloquear_sector(")>=0)c.bloquear();
            if (sql.indexOf("compras.insertar_orden_detalle(")>=0 || sql.indexOf("compras.confirmar_estado_desde_orden(")>=0
                    || sql.indexOf("compras.actualizar_orden_comercial(")>=0 || sql.indexOf("compras.completar_orden_precio(")>=0) f.add(fila("1", Integer.valueOf(escribir())));
            else if (sql.indexOf("compras.consultar_preparacion_orden_externa(") >= 0) { return rs(f); }
            else if (sql.indexOf("compras.completar_sustitucion_orden(") >= 0) {
                if (!Integer.valueOf(42).equals(p.get(1)) || !Integer.valueOf(811).equals(p.get(2))
                        || !Integer.valueOf(b.orden).equals(p.get(3)) || !Integer.valueOf(b.origen).equals(p.get(4))
                        || !"rectificador".equals(p.get(5))) throw new SQLException("Vinculo inesperado.");
                f.add(fila("1", Integer.valueOf(b.orden)));
            }
            else if(sql.indexOf("compras.orden_bloquear_sector(") >= 0)f.add(fila("activo",Boolean.valueOf(b.sectorActivo)));
            else if(sql.indexOf("compras.orden_fecha_actual(") >= 0)f.add(fila("1",java.sql.Date.valueOf("2026-10-30")));
            else if(sql.indexOf("compras.orden_requerimiento_origen(") >= 0){if(b.orden>0)f.add(fila("1",Integer.valueOf(42)));}
            else if(sql.indexOf("compras.orden_presupuesto_origen(") >= 0){if(b.orden>0)f.add(fila("1",Integer.valueOf(b.origen)));}
            else if(sql.indexOf("compras.insertar_orden_cabecera(") >= 0){b.orden=900;b.inserts++;b.origen=((Integer)p.get(2)).intValue();b.condicion=(String)p.get(5);b.fechaEstimada=(java.sql.Date)p.get(12);f.add(fila("1",Integer.valueOf(900)));}
            else if(sql.indexOf("compras.orden_por_requerimiento(") >= 0){if(b.orden>0)f.add(fila("id_orden_compra",Integer.valueOf(b.orden),"id_requerimiento",Integer.valueOf(42),"id_reclamo_prestacional",Integer.valueOf(b.rpEmpresa),"alta_usr","auditoria","version_edicion",Integer.valueOf(b.version),"fecha_emision",java.sql.Date.valueOf("2026-10-30"),"fecha_estimada_entrega",b.fechaEstimada,"iva",BigDecimal.ZERO,"iibb",BigDecimal.ZERO,"condicion",b.condicion));}
            else if(sql.indexOf("compras.orden_descripciones_prestaciones(") >= 0) {
                for (RequerimientoCompraDetalle d : b.r.getDetalles()) {
                    if (d.esNomenclador() && d.getIdPrestacionInt() > 0
                            && (p.get(2) == null || d.getIdInt() == b.detalle)) {
                        f.add(fila("id_detalle",d.getId(),"descripcion",d.getDescripcionNomenclador()));
                    }
                }
            }
            else if(sql.indexOf("compras.orden_detalles(") >= 0){if(b.orden>0)f.add(fila("id_requerimiento_detalle",Integer.valueOf(b.detalle),"tipo_item","OBSERVACION","observaciones","Equipo de prueba","cantidad",Integer.valueOf(2),"precio_unitario",b.precio,"precio_total",b.precio==null?null:b.precio.multiply(new BigDecimal(2))));}
            else if(sql.indexOf("compras.orden_fechas_documento(") >= 0){}
            else if(sql.indexOf("compras.bloquear_filas_orden(")>=0)f.add(fila("1",Integer.valueOf(42)));
            else if(sql.indexOf("compras.orden_relacion_rp(") >= 0){if(!b.sinRp)f.add(fila("estado",b.estadoRp,"id_reclamo_prestacional",Integer.valueOf(800),"rp_id",Integer.valueOf(800),"baja_fecha",b.bajaRp));}
            else throw new SQLException("Lectura inesperada: "+sql);
            return rs(f);
        }
    }
    static ResultSet rs(final List<Map<String,Object>> f){return(ResultSet)Proxy.newProxyInstance(ComprasOrdenJavaTransaccionTest.class.getClassLoader(),new Class[]{ResultSet.class},new InvocationHandler(){int i=-1;boolean nulo;public Object invoke(Object p,Method m,Object[] a){String n=m.getName();if(n.equals("next"))return Boolean.valueOf(++i<f.size());if(n.equals("wasNull"))return Boolean.valueOf(nulo);if(n.startsWith("get")){Object v=f.get(i).get(String.valueOf(a[0]));nulo=v==null;if(n.equals("getInt"))return Integer.valueOf(v==null?0:((Number)v).intValue());if(n.equals("getBoolean"))return Boolean.valueOf(Boolean.TRUE.equals(v));return v;}return defecto(m.getReturnType());}});}
    static class Helper extends RequerimientoCompraOrdenHelper {
        final BD b;Helper(BD b){this.b=b;}
        protected RequerimientoCompraOrdenServiceUtil.Transaccion abrirTransaccion()throws Exception {
            Constructor c=RequerimientoCompraOrdenServiceImpl.Transaccion.class.getDeclaredConstructor(new Class[]{RequerimientoCompraOrdenServiceImpl.class,Connection.class});c.setAccessible(true);
            Object tx=c.newInstance(new Object[]{new RequerimientoCompraOrdenServiceImpl(),b.conexion()});
            Constructor u=RequerimientoCompraOrdenServiceUtil.Transaccion.class.getDeclaredConstructor(new Class[]{RequerimientoCompraOrdenServiceImpl.Transaccion.class});u.setAccessible(true);
            return(RequerimientoCompraOrdenServiceUtil.Transaccion)u.newInstance(new Object[]{tx});
        }
    }
    static void configuracion(){Map<String,String> c=BusquedaRequerimientoCompraServiceUtil.configuraciones;c.clear();c.put("COMPRAS_OC_MAX_IMPORTE","99999999999999.99");c.put("COMPRAS_ESTADOS_IDS","PENDIENTE=1;A_COTIZAR=2;COTIZADO=3;RECLAMO_RP=4;ORDEN_COMPRA=5;PARA_AUTORIZAR=6;AUTORIZADO=7;ANULADO=99");c.put("COMPRAS_SECTORES_SIN_COTIZACION_PRESTADOR","RRHH;SISTEMAS");c.put("COMPRAS_SECTORES_DETALLE_OBSERVACION","RRHH;SISTEMAS");}
    static BD prestador() {
        BD b=new BD();b.r.setSectorDescripcion("Insumos diabetes");
        RequerimientoCompraDetalle d=b.r.getDetalles().get(0);d.setTipoItem("NOMENCLADOR");d.setIdPrestacion(Integer.valueOf(501));d.setIdTipoPrestacion(Integer.valueOf(15));d.setIdTipoNomenclador(Integer.valueOf(15));d.setCodigoNomenclador("PRUEBA");d.setDescripcionNomenclador("Equipo de prueba");d.setIdPrestador(Integer.valueOf(33));d.setPrestadorRazonSocial("Proveedor de prueba");d.setPrestadorCuit("00000000000");d.setPrecioUnitarioEstimado(new BigDecimal("5.00"));d.setPrecioTotalEstimado(new BigDecimal("10.00"));
        RequerimientoCompraPresupuesto p=BusquedaRequerimientoCompraServiceUtil.documentos.get(0);p.setTipoDocumento(Integer.valueOf(1));p.setIdPrestador(Integer.valueOf(33));p.setEmpresaAdjudicada(false);
        RequerimientoCompraComparativa c=RequerimientoCompraComparativa.paraMapeo();c.setIdComparativa(4);c.setIdRequerimiento(42);c.setIdPrestador(33);c.setIva(BigDecimal.ZERO);c.setIibb(BigDecimal.ZERO);
        RequerimientoCompraComparativaDetalle cd=new RequerimientoCompraComparativaDetalle();cd.setIdDetalle(6);cd.setIdPrestacion(501);cd.setCantidad(Integer.valueOf(2));cd.setImporteUnitario(new BigDecimal("5.00"));c.getDetalles().add(cd);
        RequerimientoCompraComparativaServiceUtil.comparativas.clear();RequerimientoCompraComparativaServiceUtil.comparativas.add(c);return b;
    }
    static BD prestadorParcial() {
        BD b = prestador();
        RequerimientoCompraDetalle omitido = new RequerimientoCompraDetalle(Integer.valueOf(11));
        omitido.setIdRequerimientoCompra(42);
        omitido.setTipoItem("NOMENCLADOR");
        omitido.setIdPrestacion(Integer.valueOf(502));
        omitido.setIdTipoPrestacion(Integer.valueOf(15));
        omitido.setIdTipoNomenclador(Integer.valueOf(15));
        omitido.setCodigoNomenclador("OTRO");
        omitido.setDescripcionNomenclador("Otro insumo");
        omitido.setCantidad(Integer.valueOf(3));
        omitido.setPrecioUnitarioEstimado(new BigDecimal("7.00"));
        omitido.setPrecioTotalEstimado(new BigDecimal("21.00"));
        omitido.setIdPrestador(Integer.valueOf(33));
        omitido.setPrestadorRazonSocial("Proveedor de prueba");
        omitido.setPrestadorCuit("00000000000");
        b.r.getDetalles().add(omitido);
        return b;
    }

    static void adjudicacionParcial() throws Exception {
        BD b = prestadorParcial();
        Helper h = new Helper(b);
        RequerimientoCompraOrden orden = h.crear(42, entrada(), "auditoria");
        ok(orden.getDetalles().size() == 1 && orden.getDetalles().get(0).getIdInt() == 10
                && b.r.getEstado() == 5 && b.r.getDetalles().size() == 2,
                "OC parcial conserva exclusivamente las lineas del ganador y ambas del requerimiento.");
        ok(orden.getTotal().compareTo(new BigDecimal("10.00")) == 0 && b.commits == 1,
                "El total de la OC parcial corresponde a la cantidad y precio del presupuesto.");
        h.crear(42, null, "auditoria");
        ok(b.inserts == 1, "Un reintento de la OC parcial no duplica la compra.");

        b = prestadorParcial();
        RequerimientoCompraDetalle sinAdjudicar = b.r.getDetalles().get(1);
        sinAdjudicar.setCantidad(Integer.valueOf(0));
        sinAdjudicar.setIdPrestador(null);
        sinAdjudicar.setPrecioUnitarioEstimado(BigDecimal.ZERO);
        sinAdjudicar.setPrecioTotalEstimado(BigDecimal.ZERO);
        orden = new Helper(b).crear(42, entrada(), "auditoria");
        ok(orden.getDetalles().size() == 1 && b.detalle == 10,
                "Un renglon historico en cero sin prestador tampoco se emite.");

        b = prestadorParcial();
        b.orden = 900;
        b.precio = new BigDecimal("15.00");
        boolean diferencia = false;
        try { new Helper(b).crear(42, null, "auditoria"); }
        catch (IllegalStateException e) { diferencia = true; }
        ok(diferencia && b.r.getEstado() == 7, "No confirma una OC parcial con un precio distinto del adjudicado.");

        b = prestadorParcial();
        RequerimientoCompraComparativaDetalle incompleta = new RequerimientoCompraComparativaDetalle();
        incompleta.setIdDetalle(7);
        incompleta.setIdPrestacion(502);
        incompleta.setImporteUnitario(new BigDecimal("9.00"));
        RequerimientoCompraComparativaServiceUtil.comparativas.get(0).getDetalles().add(incompleta);
        boolean rechazo = false;
        try { new Helper(b).crear(42, entrada(), "auditoria"); }
        catch (IllegalArgumentException e) { rechazo = true; }
        ok(rechazo && b.orden == 0 && b.r.getEstado() == 7, "Una linea con precio y sin cantidad no se omite.");
    }

    static Map<String,String> entrada(){Map<String,String> f=new HashMap<String,String>();f.put("precio_10","12.30");f.put("fecha_estimada_entrega",ENTREGA.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));return f;}
    static void sustituirEmpresa(int rpAnterior) throws Exception {
        BD b = new BD();
        b.r.setEstado(5);
        b.rpEmpresa = rpAnterior;
        b.sinRp = rpAnterior == 0;
        b.orden = 811;
        b.precio = new BigDecimal("12.30");
        Helper helper = new Helper(b) {
            protected void completarDatosConsulta(RequerimientoCompraOrden orden, RequerimientoCompra r) throws Exception {
                orden.setProveedor("Empresa original");
                orden.setMoneda(RequerimientoCompraOrden.MONEDA_PESOS);
            }
        };
        RequerimientoCompraOrdenServiceUtil.Transaccion tx = helper.abrirTransaccion();
        try {
            ok(tx.obtenerOrden(42).getIdReclamoPrestacional() == rpAnterior, "La OC inicial refleja el vinculo del expediente.");
            BusquedaRequerimientoCompraServiceUtil.configuraciones.put("COMPRAS_SECTORES_DESCRIPCION_VISIBLE","SISTEMAS=Sistemas");
            BusquedaRequerimientoCompraServiceUtil.permitirLecturaGlobalPreparacion = true;
            try {
                helper.prepararSustitucion(tx,42,811,"rectificador");
            } finally {
                BusquedaRequerimientoCompraServiceUtil.permitirLecturaGlobalPreparacion = false;
            }
            ok(b.orden == 0 && b.pdfAnterior != null && b.pdfAnterior.length > 1000,
                    "Congela el PDF de la OC empresarial anterior antes de aplicar la nueva transcripcion.");
            RequerimientoCompraPresupuesto oferta = BusquedaRequerimientoCompraServiceUtil.documentos.get(0);
            oferta.setIdRequerimientoPresupuesto(Integer.valueOf(102));
            oferta.setDescripcionEmpresa("Empresa nueva");
            RequerimientoCompraDetalle d = b.r.getDetalles().get(0);
            d.setPrecioUnitarioEstimado(new BigDecimal("29.75"));
            d.setPrecioTotalEstimado(new BigDecimal("59.50"));
            int nueva = helper.sustituirPorReadjudicacion(tx,42,811,102,"rectificador");
            ok(nueva == 900 && b.origen == 102 && b.precio.compareTo(new BigDecimal("29.75")) == 0
                    && b.r.getEstado() == 5, "La OC usa el presupuesto y el precio cotizados de la empresa nueva.");
            ok(tx.obtenerOrden(42).getIdReclamoPrestacional() == rpAnterior, "Al releer la nueva orden se conserva el RP anterior.");
            org.pdfbox.pdmodel.PDDocument doc = org.pdfbox.pdmodel.PDDocument.load(new java.io.ByteArrayInputStream(b.pdfAnterior));
            try {
                String texto = new org.pdfbox.util.PDFTextStripper().getText(doc);
                ok(texto.indexOf("Empresa original") >= 0 && texto.indexOf("12,30") >= 0
                        && texto.indexOf("Empresa nueva") < 0 && texto.indexOf("29,75") < 0,
                        "La reimpresion archivada conserva razon social y precio anteriores.");
            } finally {
                doc.close();
            }
        } finally {
            tx.rollback();
            tx.cerrar();
        }
    }

    static void sustituirOrdenAdjudicada() throws Exception {
        BD b = prestador();
        b.r.setEstado(5);
        RequerimientoCompraDetalle linea = b.r.getDetalles().get(0);
        linea.setPrecioUnitarioEstimado(new BigDecimal("7.50"));
        linea.setPrecioTotalEstimado(new BigDecimal("15.00"));
        RequerimientoCompraComparativaServiceUtil.comparativas.get(0).getDetalles().get(0).setImporteUnitario(new BigDecimal("7.50"));
        Helper helper = new Helper(b);
        RequerimientoCompraOrdenServiceUtil.Transaccion tx = helper.abrirTransaccion();
        try {
            boolean rechazado = false;
            try {
                helper.sustituirPorReadjudicacion(tx,42,811,102,"rectificador");
            } catch (IllegalArgumentException esperado) {
                rechazado = true;
            }
            ok(rechazado && b.inserts == 0, "Rechaza presupuesto distinto del cotejado antes de emitir.");
            int nueva = helper.sustituirPorReadjudicacion(tx,42,811,101,"rectificador");
            ok(nueva == 900 && b.inserts == 1 && b.precio.compareTo(new BigDecimal("7.50")) == 0,
                    "Emite la nueva OC con el importe de la oferta vigente.");
            ok(b.r.getEstado() == 5 && b.commits == 0, "Sustitucion dentro de la transaccion externa de Compras.");
            for (String q : b.sql) {
                if (q.indexOf("confirmar_estado_desde_orden") >= 0) throw new IllegalStateException("Cambio de estado ajeno a la sustitucion.");
            }
        } finally {
            tx.rollback();
            tx.cerrar();
        }
    }

    public static void main(String[] args)throws Exception {
        BD b=new BD();Helper h=new Helper(b);RequerimientoCompraOrden o=h.crear(42,entrada(),"auditoria");ok(o.getIdOrdenCompra()==900&&b.r.getEstado()==5&&b.inserts==1,"Crea y confirma bajo una TX.");
        ok(java.sql.Date.valueOf(ENTREGA).equals(o.getFechaEstimadaEntrega()),"Fecha confirmada roundtrip tipada SQL DATE.");
        ok(b.precio.compareTo(new BigDecimal("12.30"))==0&&b.commits==1&&b.rollbacks==0,"Precio persistido y unico commit.");
        ok(b.sql.get(0).indexOf("bloquear_requerimiento_reclamo")>=0&&b.sql.get(1).indexOf("compras.bloquear_filas_orden(")>=0,"Bloqueo RP previo a cabecera.");
        for(String q:b.sql)ok(q.indexOf("bloquear_creacion_orden_compra")<0&&q.indexOf("confirmar_orden_compra_requerimiento")<0,"Sin decisiones SQL de OC.");
        h.crear(42,null,"auditoria");ok(b.inserts==1&&b.commits==2,"Reintento OC emitida idempotente.");
        Map<String,String> cambios=new HashMap<String,String>();cambios.put("condicion","Entrega coordinada");h.actualizar(42,900,0,cambios,"editor");ok(b.version==1&&"Entrega coordinada".equals(b.condicion),"Edicion CAS incrementa version.");
        boolean rechazo=false;try{h.actualizar(42,900,0,cambios,"editor");}catch(IllegalArgumentException e){rechazo=true;}ok(rechazo&&b.version==1,"Version obsoleta rechazada.");
        b=new BD();b.orden=900;b.precio=new BigDecimal("12.30");new Helper(b).crear(42,null," auditoria ");ok(b.inserts==0&&b.r.getEstado()==5&&"auditoria".equals(b.usuarioModi),"OC existente autorizada confirma origen/cobertura y normaliza auditoria.");
        b=new BD();b.orden=900;b.precio=new BigDecimal("12.30");b.origen=102;rechazo=false;try{new Helper(b).crear(42,null,"auditoria");}catch(IllegalStateException e){rechazo=true;}ok(rechazo&&b.r.getEstado()==7,"Origen distinto rechaza confirmacion OC existente.");
        b=new BD();b.orden=900;b.precio=new BigDecimal("12.30");b.detalle=999;rechazo=false;try{new Helper(b).crear(42,null,"auditoria");}catch(IllegalStateException e){rechazo=true;}ok(rechazo&&b.r.getEstado()==7,"Detalle ajeno rechaza confirmacion OC existente.");
        b=new BD();b.fallarDetalle=true;rechazo=false;try{new Helper(b).crear(42,entrada(),"auditoria");}catch(SQLException e){rechazo=true;}ok(rechazo&&b.orden==0&&b.r.getEstado()==7&&b.rollbacks==1,"Error detalle revierte cabecera y estado.");
        b=new BD();b.casPerdido=true;rechazo=false;try{new Helper(b).crear(42,entrada(),"auditoria");}catch(IllegalStateException e){rechazo=true;}ok(rechazo&&b.orden==0&&b.r.getEstado()==7,"CAS perdido revierte toda OC.");
        b=new BD();b.sectorActivo=false;rechazo=false;try{new Helper(b).crear(42,entrada(),"auditoria");}catch(IllegalArgumentException e){rechazo=true;}ok(rechazo&&b.inserts==0,"Sector inactivo rechazado antes persistir.");
        b=new BD();BusquedaRequerimientoCompraServiceUtil.configuraciones.remove("COMPRAS_SECTORES_SIN_COTIZACION_PRESTADOR");rechazo=false;try{new Helper(b).crear(42,entrada(),"auditoria");}catch(IllegalStateException e){rechazo=true;}ok(rechazo&&b.inserts==0,"Configuracion ausente falla cerrada.");
        b=new BD();BusquedaRequerimientoCompraServiceUtil.documentos.get(0).setEmpresaAdjudicada(false);rechazo=false;try{new Helper(b).crear(42,entrada(),"auditoria");}catch(IllegalArgumentException e){rechazo=true;}ok(rechazo&&b.inserts==0,"Empresa no adjudicada rechazada.");
        b=new BD();Map<String,String> ajeno=entrada();ajeno.put("precio_999","1");rechazo=false;try{new Helper(b).crear(42,ajeno,"auditoria");}catch(IllegalArgumentException e){rechazo=true;}ok(rechazo&&b.inserts==0,"Precio de detalle ajeno rechazado.");
        b=new BD();BusquedaRequerimientoCompraServiceUtil.configuraciones.put("COMPRAS_OC_MAX_IMPORTE","20.00");rechazo=false;try{new Helper(b).crear(42,entrada(),"auditoria");}catch(IllegalArgumentException e){rechazo=true;}ok(rechazo&&b.inserts==0,"Limite de importe configurado se aplica al subtotal.");
        b=new BD();BusquedaRequerimientoCompraServiceUtil.configuraciones.remove("COMPRAS_OC_MAX_IMPORTE");rechazo=false;try{new Helper(b).crear(42,entrada(),"auditoria");}catch(IllegalStateException e){rechazo=true;}ok(rechazo&&b.inserts==0,"Limite de importe ausente falla cerrado.");
        final BD concurrente=new BD();final List<Throwable> fallos=Collections.synchronizedList(new ArrayList<Throwable>());Runnable tarea=new Runnable(){public void run(){try{new Helper(concurrente).crear(42,entrada(),"auditoria");}catch(Throwable e){fallos.add(e);}}};Thread a=new Thread(tarea),c=new Thread(tarea);a.start();c.start();a.join();c.join();ok(fallos.isEmpty()&&concurrente.inserts==1&&concurrente.r.getEstado()==5,"Dos emisiones concurrentes conservan una sola OC.");
        b=new BD();ar.com.ospim.util.ConnectionHelper.transaccionPreparada=b.conexion();RequerimientoCompraOrden dto=new RequerimientoCompraOrden();dto.setIdRequerimientoCompra(42);dto.setFechaEstimadaEntrega(java.sql.Date.valueOf(ENTREGA));dto.setDetalles(new ArrayList<RequerimientoCompraDetalle>());RequerimientoCompraDetalle d=new RequerimientoCompraDetalle();d.setId(Integer.valueOf(10));d.setPrecioUnitarioEstimado(new BigDecimal("12.30"));d.setDescripcionItem("Descripcion manipulada");dto.getDetalles().add(d);o=RequerimientoCompraOrdenServiceUtil.crear(dto,"auditoria");ok(o.getDetalles().get(0).getDescripcionItemVisible().equals("Equipo de prueba")&&b.inserts==1,"Facade reconstruye DB e ignora descripcion DTO.");
        adjudicacionParcial();
        sustituirOrdenAdjudicada();
        sustituirEmpresa(0);
        sustituirEmpresa(800);
        b=prestador();o=new Helper(b).crear(42,entrada(),"auditoria");ok(o.getIdOrdenCompra()==900&&b.r.getEstado()==5&&b.precio.compareTo(new BigDecimal("5.00"))==0,"OC prestador reconstruye comparativa y RP vigentes.");
        b=prestador();b.bajaRp=Timestamp.valueOf("2026-10-30 12:00:00.123456");rechazo=false;try{new Helper(b).crear(42,entrada(),"auditoria");}catch(IllegalArgumentException e){rechazo=true;}ok(rechazo&&b.inserts==0,"RP de baja no permite OC prestador.");
        b=prestador();b.sinRp=true;rechazo=false;try{new Helper(b).crear(42,entrada(),"auditoria");}catch(IllegalArgumentException e){rechazo=true;}ok(rechazo&&b.inserts==0,"Vinculo RP inexistente rechaza.");
        b=prestador();b.r.getDetalles().get(0).setPrecioTotalEstimado(new BigDecimal("11.00"));rechazo=false;try{new Helper(b).crear(42,entrada(),"auditoria");}catch(IllegalArgumentException e){rechazo=true;}ok(rechazo&&b.inserts==0,"Subtotal instalado incoherente rechaza antes insertar.");
        b=prestador();BusquedaRequerimientoCompraServiceUtil.documentos.clear();rechazo=false;try{new Helper(b).crear(42,entrada(),"auditoria");}catch(IllegalArgumentException e){rechazo=true;}ok(rechazo&&b.inserts==0,"Presupuesto prestador activo obligatorio.");
        b=new BD();rechazo=false;try{new Helper(b).crearDirecta(42,"auditoria","auditoria");}catch(IllegalArgumentException e){rechazo=true;}ok(rechazo&&b.inserts==0&&b.r.getEstado()==7,"Directa nueva requiere confirmar el formulario.");
        b = new BD();
        Map<String,String> sinFecha = entrada();
        sinFecha.remove("fecha_estimada_entrega");
        o = new Helper(b).crear(42, sinFecha, "auditoria");
        ok(o.getFechaEstimadaEntrega() == null && b.inserts == 1 && b.r.getEstado() == 5,
                "OC sin fecha se emite con SQL NULL.");
        b=prestador();b.r.setEstado(6);int presupuestoPrevia=new Helper(b).obtenerPresupuestoOrigenConsulta(42);
        ok(presupuestoPrevia==101,"PARA AUTORIZAR consulta el presupuesto del prestador adjudicado.");
        ok(b.r.getEstado()==6&&b.orden==0&&b.inserts==0&&b.version==0&&b.fechaEstimada==null,"Consulta previa conserva estado y no emite ni completa entrega.");
        ok(b.commits==1&&b.rollbacks==0,"Consulta de origen confirma solo su transaccion de lectura.");
        for(String q:b.sql)ok(q.startsWith("{call compras.orden_") || q.startsWith("{call compras.bloquear_"),"Consulta previa sin DML: "+q);
        ok(ar.com.ospim.util.ConnectionHelper.aperturas==0,"Ninguna conexion global oculta.");
        System.out.println("APROBADAS="+checks+"; JDBC simulado, sin DB, UI ni DL reales.");
    }
}
