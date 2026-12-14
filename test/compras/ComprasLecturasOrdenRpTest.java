import java.lang.reflect.*;
import java.math.BigDecimal;
import java.sql.*;
import java.util.*;
import ar.com.ospim.compras.requerimientos.beans.*;
import ar.com.ospim.compras.requerimientos.service.*;

/* Las fuentes reales consultan una frontera JDBC controlada; ningun dato QA se modifica. */
public class ComprasLecturasOrdenRpTest {
    private static int checks;
    private static void ok(boolean valor,String caso) { checks++;if(!valor)throw new AssertionError(caso); }
    private static Map<String,Object> fila(Object... valores) { Map<String,Object> m=new HashMap<String,Object>();for(int i=0;i<valores.length;i+=2)m.put((String)valores[i],valores[i+1]);return m; }
    private static Object vacio(Class tipo) { if(tipo==Boolean.TYPE)return Boolean.FALSE;if(tipo==Integer.TYPE)return Integer.valueOf(0);if(tipo==Long.TYPE)return Long.valueOf(0);return null; }
    private static class Datos implements InvocationHandler {
        String nombre="Prestador vigente",codigo="VIGENTE",descripcion="Prestacion vigente";
        boolean sinMaestro,sinProveedor,empresa,empresaLibre,sinOrden,dosFechas,falla,sinAfiliado,afiliadoNoResuelto,sinReclamo;
        String tipo="NOMENCLADOR";
        int filasPagina = 1;
        int totalRegistros = 1;
        final List<String> consultas=new ArrayList<String>();
        final List<Map<Integer,Object>> parametros=new ArrayList<Map<Integer,Object>>();
        Connection conexion() { return (Connection)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{Connection.class},this); }
        public Object invoke(Object proxy,Method metodo,Object[] args)throws Throwable {
            String nombreMetodo=metodo.getName();
            if(nombreMetodo.equals("prepareStatement") || nombreMetodo.equals("prepareCall")) {
                final String sql=(String)args[0];consultas.add(sql);
                final Map<Integer,Object> p=new HashMap<Integer,Object>();parametros.add(p);
                return Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{nombreMetodo.equals("prepareCall") ? CallableStatement.class : PreparedStatement.class},new InvocationHandler(){public Object invoke(Object x,Method m,Object[] a)throws Throwable{
                    if(m.getName().startsWith("set")&&a!=null&&a.length>=2)p.put((Integer)a[0],a[1]);
                    if(m.getName().equals("executeUpdate")||m.getName().equals("execute"))throw new SQLException("Una lectura intento escribir");
                    if(m.getName().equals("executeQuery"))return resultado(sql);
                    return vacio(m.getReturnType());
                }});
            }
            return vacio(metodo.getReturnType());
        }
        ResultSet resultado(String sql)throws Exception {
            if(falla)throw new SQLException("Fallo JDBC sintetico");
            List<Map<String,Object>> filas=new ArrayList<Map<String,Object>>();
            if(sql.indexOf("compras.buscar_ordenes_emitidas(")>=0) {
                for (int i = 0; !sinOrden && i < filasPagina; i++) {
                    filas.add(fila("id_orden_compra", Integer.valueOf(90 - i), "id_requerimiento", Integer.valueOf(42),
                            "total_registros", Long.valueOf(totalRegistros),
                            "alta_fecha", Timestamp.valueOf("2026-11-02 15:23:45"), "fecha_emision", java.sql.Date.valueOf("2026-10-31"),
                            "alta_fecha_requerimiento", Timestamp.valueOf("2026-10-01 09:00:00"),
                            "id_sector", Integer.valueOf(4), "sector_descripcion", "Sistemas",
                            "afiliado_cuil_titular", sinAfiliado ? null : "20000000001", "afiliado_int", sinAfiliado ? null : Integer.valueOf(0),
                            "afiliado_nombre", sinAfiliado || afiliadoNoResuelto ? null : "Nombre",
                            "afiliado_apellido", sinAfiliado || afiliadoNoResuelto ? null : "Apellido",
                            "afiliado_no_resuelto", afiliadoNoResuelto ? "[AFILIADO NO RESUELTO]" : null,
                            "id_reclamo_prestacional", sinReclamo ? null : Integer.valueOf(3002), "tipo_documento", Integer.valueOf(empresa ? 3 : 1),
                            "prestador_id_actual", sinProveedor ? null : Integer.valueOf(33),
                            "prestador_descripcion_actual", nombre, "prestador_cuit_actual", "30000000001",
                            "empresa_cuit", empresaLibre ? null : "30000000002", "empresa_sucursal", empresaLibre ? null : "1",
                            "empresa_cuit_actual", sinProveedor ? null : "30000000002", "empresa_razon_actual", nombre, "descripcion_empresa", "Texto libre"));
                }
            } else if(sql.indexOf("compras.orden_por_requerimiento(")>=0) {
                if(!sinOrden)filas.add(fila("id_orden_compra",Integer.valueOf(90),"id_requerimiento",Integer.valueOf(42),"alta_fecha",Timestamp.valueOf("2026-11-02 15:23:45"),"fecha_emision",java.sql.Date.valueOf("2026-11-02"),"alta_usr","auditor","solicitante","solicitante","version_edicion",Integer.valueOf(3),"tipo_documento",Integer.valueOf(empresa?3:1),"id_prestador",empresa?null:Integer.valueOf(33),"prestador_id_actual",sinProveedor?null:Integer.valueOf(33),"prestador_descripcion_actual",nombre,"prestador_cuit_actual","30000000001","empresa_cuit",empresaLibre?null:"30000000002","empresa_sucursal",empresaLibre?null:"1","empresa_cuit_actual",sinProveedor?null:"30000000002","empresa_razon_actual",nombre,"descripcion_empresa","Texto libre","iva",BigDecimal.ZERO,"iibb",BigDecimal.ZERO));
            } else if(sql.indexOf("compras.orden_descripciones_prestaciones(")>=0) {
                if ("NOMENCLADOR".equals(tipo) && !sinMaestro) {
                    filas.add(fila("id_detalle",Integer.valueOf(7),"descripcion",descripcion));
                }
            } else if(sql.indexOf("compras.orden_detalles(")>=0) {
                filas.add(fila("id_requerimiento_detalle",Integer.valueOf(7),"cantidad",Integer.valueOf(2),"precio_unitario",new BigDecimal("12.345"),"tipo_item",tipo,"id_prestacion",Integer.valueOf(501),"nomenclador_id_actual",sinMaestro?null:Integer.valueOf(501),"nomenclador_codigo_actual",codigo,"nomenclador_descripcion_actual",descripcion,"medicamento_id_actual",sinMaestro?null:Integer.valueOf(801),"medicamento_troquel_actual",new BigDecimal("789"),"medicamento_nombre_actual","Medicamento vigente","medicamento_presentacion_actual","20 comprimidos","observaciones","Aclaracion"));
            } else if(sql.indexOf("compras.orden_fechas_documento(")>=0) {
                filas.add(fila("fecha_documento",java.sql.Date.valueOf("2026-11-01")));
                filas.add(fila("fecha_documento",java.sql.Date.valueOf(dosFechas?"2026-11-02":"2026-11-01")));
            } else if(sql.indexOf("compras.rp_vinculo_requerimiento(")>=0 || sql.indexOf("compras.rp_vinculos_requerimientos(")>=0 || sql.indexOf("compras.rp_vinculos_por_reclamo(")>=0) {
                filas.add(fila("id_requerimiento",Integer.valueOf(42),"id_reclamo_prestacional",null,"estado","RESERVADO","token_reserva","token","alta_usr","auditor"));
            } else throw new SQLException("Consulta inesperada: "+sql);
            return rs(filas);
        }
    }
    private static ResultSet rs(final List<Map<String,Object>> filas) { return (ResultSet)Proxy.newProxyInstance(ComprasLecturasOrdenRpTest.class.getClassLoader(),new Class[]{ResultSet.class},new InvocationHandler(){int pos=-1;boolean nulo;public Object invoke(Object p,Method m,Object[] a){String n=m.getName();if(n.equals("next"))return Boolean.valueOf(++pos<filas.size());if(n.equals("wasNull"))return Boolean.valueOf(nulo);if(n.startsWith("get")){Object v=filas.get(pos).get(String.valueOf(a[0]));nulo=v==null;if(n.equals("getInt"))return Integer.valueOf(v==null?0:((Number)v).intValue());if(n.equals("getString"))return v==null?null:v.toString();return v;}return vacio(m.getReturnType());}}); }
    private static RequerimientoCompraOrden orden(Datos d)throws Exception {
        Method m=RequerimientoCompraOrdenServiceImpl.class.getDeclaredMethod("obtenerPorRequerimiento",new Class[]{Connection.class,Integer.TYPE});m.setAccessible(true);
        try{return (RequerimientoCompraOrden)m.invoke(new RequerimientoCompraOrdenServiceImpl(),new Object[]{d.conexion(),Integer.valueOf(42)});}catch(InvocationTargetException e){throw (Exception)e.getCause();}
    }
    private static void comprobarConsultaListado(String sql, boolean conRp) {
        String parametros = conRp ? "?,?,?,?,?,null::integer,0,?" : "?,?,?,?,?,null::integer,0";
        String esperada = "select o.*, count(*) over () as total_registros from compras.buscar_ordenes_emitidas("
                + parametros + ") o order by o.alta_fecha desc, o.id_orden_compra desc limit ? offset ?";
        ok(esperada.replace(" ", "").equals(sql.toLowerCase(Locale.ENGLISH).replaceAll("\\s+", "")),
                "El conteo precede al limite y al desplazamiento; RP opcional=" + conRp);
    }

    private static void listadoEmitidas() throws Exception {
        Datos d=new Datos();
        ar.com.ospim.util.ConnectionHelper.lectura=d.conexion();
        RequerimientoCompraOrdenServiceImpl servicio=new RequerimientoCompraOrdenServiceImpl();
        java.sql.Date desde=java.sql.Date.valueOf("2026-11-01");
        java.sql.Date hasta=java.sql.Date.valueOf("2026-11-02");
        List<RequerimientoCompraOrden> ordenes=servicio.buscarEmitidas(Integer.valueOf(90),desde,hasta,Integer.valueOf(4),45,0,10);
        ok(ordenes.size()==1,"Listado devuelve una cabecera por OC sin consultar detalles");
        RequerimientoCompraOrden o=ordenes.get(0);
        ok(o.getIdOrdenCompra()==90&&o.getIdRequerimientoCompra()==42,"Listado distingue ID OC del requerimiento");
        ok(o.getIdReclamoPrestacional()==3002,"Listado muestra el reclamo vinculado al requerimiento");
        ok("Prestador vigente".equals(o.getProveedor()),"Listado muestra el prestador de origen de la OC");
        ok(Timestamp.valueOf("2026-11-02 15:23:45").equals(o.getAltaFecha()),"Listado conserva alta propia OC con hora");
        ok("02/11/2026".equals(o.getAltaFechaAsString()),"Fecha visible es alta OC y no emision ni requerimiento");
        ok(o.getRequerimiento().getEstado()==45,"Listado conserva estado configurado de emitidas");
        ok("Nombre".equals(o.getRequerimiento().getAfiliadoNombre())&&"Apellido".equals(o.getRequerimiento().getAfiliadoApellido()),"Referencia de afiliado actual");
        ok(d.consultas.size()==1,"Listado no hidrata cada OC ni consulta detalles por fila");
        String sql=d.consultas.get(0);
        comprobarConsultaListado(sql, false);
        ok(o.getTotalRegistros() == 1, "Busqueda por numero OC informa una coincidencia");
        Map<Integer,Object> p=d.parametros.get(0);
        ok(Integer.valueOf(45).equals(p.get(Integer.valueOf(1))),"Estado emitida parametrizado desde configuracion");
        ok(Integer.valueOf(90).equals(p.get(Integer.valueOf(2))),"Numero OC parametrizado sin sustituir por requerimiento");
        ok(desde.equals(p.get(Integer.valueOf(3)))&&hasta.equals(p.get(Integer.valueOf(4))),"Fechas desde y hasta parametrizadas en orden");
        ok(Integer.valueOf(4).equals(p.get(Integer.valueOf(5))),"Sector parametrizado");
        ok(Integer.valueOf(10).equals(p.get(6)) && Integer.valueOf(0).equals(p.get(7)), "Primera pagina conserva limite y desplazamiento");
        d=new Datos();ar.com.ospim.util.ConnectionHelper.lectura=d.conexion();
        ordenes=servicio.buscarEmitidas(Integer.valueOf(90),desde,hasta,Integer.valueOf(4),45,0,10,Integer.valueOf(3002));
        ok(ordenes.size()==1 && ordenes.get(0).getIdReclamoPrestacional()==3002,"Filtro RP conserva el mapeo del listado");
        comprobarConsultaListado(d.consultas.get(0), true);
        ok(ordenes.get(0).getTotalRegistros() == 1, "Busqueda por RP informa solo las coincidencias filtradas");
        p=d.parametros.get(0);
        ok(p.size()==8 && Integer.valueOf(3002).equals(p.get(6)),"Numero RP parametrizado como entero");
        ok(Integer.valueOf(90).equals(p.get(Integer.valueOf(2))) && desde.equals(p.get(Integer.valueOf(3)))
                && hasta.equals(p.get(Integer.valueOf(4))) && Integer.valueOf(4).equals(p.get(Integer.valueOf(5))),"RP combina los filtros existentes");
        ok(Integer.valueOf(10).equals(p.get(7)) && Integer.valueOf(0).equals(p.get(8)), "RP conserva limite y desplazamiento");
        d = new Datos();
        d.filasPagina = 3;
        d.totalRegistros = 23;
        ar.com.ospim.util.ConnectionHelper.lectura = d.conexion();
        ordenes = servicio.buscarEmitidas(null, null, null, null, 45, 20, 10, null);
        comprobarConsultaListado(d.consultas.get(0), false);
        p = d.parametros.get(0);
        ok(p.size() == 7 && Integer.valueOf(10).equals(p.get(6)) && Integer.valueOf(20).equals(p.get(7)),
                "Sin RP, la tercera pagina solicita diez filas desde la posicion veinte");
        ok(ordenes.size() == 3, "La ultima pagina tiene tres ordenes");
        for (RequerimientoCompraOrden emitida : ordenes) {
            ok(emitida.getTotalRegistros() == 23, "Cada OC conserva el total de la busqueda completa");
        }
        d=new Datos();d.nombre="Prestador actualizado";ar.com.ospim.util.ConnectionHelper.lectura=d.conexion();
        ordenes=servicio.buscarEmitidas(null,null,null,null,45,0,11);
        ok("Prestador actualizado".equals(ordenes.get(0).getProveedor()),"Listado vuelve a resolver el prestador vigente");
        d=new Datos();d.empresa=true;ar.com.ospim.util.ConnectionHelper.lectura=d.conexion();
        ordenes=servicio.buscarEmitidas(null,null,null,null,45,0,11);
        ok("Prestador vigente".equals(ordenes.get(0).getProveedor()),"Listado resuelve empresa por CUIT y sucursal");
        d.empresaLibre=true;ar.com.ospim.util.ConnectionHelper.lectura=d.conexion();
        ordenes=servicio.buscarEmitidas(null,null,null,null,45,0,11);
        ok("Texto libre".equals(ordenes.get(0).getProveedor()),"Listado conserva empresa sin referencia");
        d=new Datos();d.sinProveedor=true;d.sinReclamo=true;ar.com.ospim.util.ConnectionHelper.lectura=d.conexion();
        ordenes=servicio.buscarEmitidas(null,null,null,null,45,0,11);
        ok(ordenes.size()==1&&ordenes.get(0).getIdReclamoPrestacional()==0,"Sin reclamo conserva OC sin inventar ID");
        ok("[PROVEEDOR NO RESUELTO]".equals(ordenes.get(0).getProveedor()),"Prestador ausente no elimina la OC");
        d.empresa=true;ar.com.ospim.util.ConnectionHelper.lectura=d.conexion();
        ordenes=servicio.buscarEmitidas(null,null,null,null,45,0,11);
        ok("[EMPRESA NO RESUELTA]".equals(ordenes.get(0).getProveedor()),"Empresa ausente conserva marca explicita");
        d=new Datos();d.sinAfiliado=true;ar.com.ospim.util.ConnectionHelper.lectura=d.conexion();
        ordenes=servicio.buscarEmitidas(null,null,null,null,45,0,11);
        ok(ordenes.size()==1&&ordenes.get(0).getRequerimiento().getAfiliadoCuilTitular()==null&&ordenes.get(0).getRequerimiento().getAfiliadoInt()==null,"Compra sin afiliado conserva cabecera y valores nulos");
        p=d.parametros.get(0);
        ok(p.size()==7 && p.get(2)==null && p.get(3)==null && p.get(4)==null && p.get(5)==null,"Busqueda sin filtros envia SQL NULL en los cuatro parametros opcionales");
        d=new Datos();d.afiliadoNoResuelto=true;ar.com.ospim.util.ConnectionHelper.lectura=d.conexion();
        ordenes=servicio.buscarEmitidas(null,null,null,null,45,0,11);
        ok("[AFILIADO NO RESUELTO]".equals(ordenes.get(0).getRequerimiento().getAfiliadoNombreApellido()),"Afiliado ausente no elimina OC ni inventa identidad");
        d=new Datos();d.sinOrden=true;ar.com.ospim.util.ConnectionHelper.lectura=d.conexion();
        ok(servicio.buscarEmitidas(Integer.valueOf(999),null,null,null,45,0,11).isEmpty(),"Sin coincidencias devuelve lista vacia");
        d=new Datos();d.falla=true;ar.com.ospim.util.ConnectionHelper.lectura=d.conexion();
        boolean fallo=false;try{servicio.buscarEmitidas(null,null,null,null,45,0,11);}catch(SQLException e){fallo=true;}
        ok(fallo,"Error JDBC listado se propaga sin exito falso");
    }
    public static void main(String[] args)throws Exception {
        listadoEmitidas();
        Datos d=new Datos();RequerimientoCompraOrden o=orden(d);
        ok("Prestador vigente".equals(o.getProveedor()),"Proveedor actual sin snapshot");
        ok("VIGENTE".equals(o.getDetalles().get(0).getCodigoItemVisible()),"Codigo actual");
        ok(o.getDetalles().get(0).getDescripcionItemVisible().indexOf("Prestacion vigente")>=0,"Descripcion actual");
        ok(new BigDecimal("24.69").equals(o.getDetalles().get(0).getPrecioTotalEstimado()),"Total conserva cantidad/precio OC y redondeo");
        ok(java.sql.Date.valueOf("2026-11-01").equals(o.getFechaOrdenMedica()),"Fecha unica OM");
        d.nombre="Cambio maestro";d.codigo="NUEVO";d.descripcion="Cambio prestacion";o=orden(d);
        ok("Cambio maestro".equals(o.getProveedor())&&"NUEVO".equals(o.getDetalles().get(0).getCodigoItemVisible()),"Segunda lectura sin cache");
        d.nombre="";d.codigo="";d.descripcion="";o=orden(d);ok(o.getProveedor()==null||o.getProveedor().length()==0,"Maestro vacio prevalece");
        d.sinMaestro=true;d.sinProveedor=true;o=orden(d);ok(o.getProveedor().indexOf("NO RESUELTO")>=0,"Proveedor ausente explicito");ok(o.getDetalles().get(0).getDescripcionItemVisible().indexOf("NO RESUELTO")>=0,"Canonico ausente explicito");
        d=new Datos();d.tipo="MEDICAMENTO";o=orden(d);ok("789".equals(o.getDetalles().get(0).getCodigoItemVisible()),"Troquel actual");ok(o.getDetalles().get(0).getDescripcionItemVisible().indexOf("Medicamento vigente 20 comprimidos")>=0,"Medicamento actual completo");
        d=new Datos();d.empresa=true;o=orden(d);ok("Prestador vigente".equals(o.getProveedor()),"Empresa desde maestro");d.empresaLibre=true;o=orden(d);ok("Texto libre".equals(o.getProveedor()),"Empresa sin referencia conserva texto libre");
        d=new Datos();d.dosFechas=true;o=orden(d);ok(o.getFechaOrdenMedica()==null,"OM ambiguas no inventan fecha");
        d=new Datos();d.sinOrden=true;ok(orden(d)==null,"OC ausente sigue ausente");
        d=new Datos();d.falla=true;boolean fallo=false;try{orden(d);}catch(SQLException e){fallo=true;}ok(fallo,"Error JDBC se propaga");
        d=new Datos();ar.com.ospim.util.ConnectionHelper.lectura=d.conexion();RequerimientoCompraReclamoPrestacionalServiceImpl rp=new RequerimientoCompraReclamoPrestacionalServiceImpl();
        RequerimientoCompraReclamoPrestacional r=rp.obtenerPorRequerimiento(d.conexion(),42);ok(r.getIdReclamoPrestacional()==null,"RP null conserva null");
        ok(rp.listarPorReclamoPrestacional(8,"VINCULADO").size()==1,"Lista RP directa");
        ok(rp.listarVinculadasPorRequerimientos(null,Arrays.asList(new Integer[]{Integer.valueOf(42)})).size()==1,"Batch RP directo");
        ok("{42}".equals(d.parametros.get(2).get(Integer.valueOf(2))),"Array parametrizado conserva contrato");
        for(String sql:d.consultas)ok(sql.indexOf("compras.rp_vinculo")>=0,"Lectura de vinculos mediante funcion SQL");
        System.out.println("COMPRAS_LECTURAS_OC_RP_OK checks="+checks);
    }
}
