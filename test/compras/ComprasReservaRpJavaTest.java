import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraReclamoPrestacional;
import ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraReclamoPrestacionalHelper;
import ar.com.ospim.compras.requerimientos.service.*;
import java.lang.reflect.*;
import java.sql.*;
import java.util.*;

/** Guardas Helper y persistencias JDBC reales, datos de lectura simulados. */
public class ComprasReservaRpJavaTest {
    private static int pruebas;
    public static void main(String[] args)throws Exception {
        RequerimientoCompraReclamoPrestacionalHelper h=new RequerimientoCompraReclamoPrestacionalHelper();
        Estado e=new Estado();RequerimientoCompraReclamoPrestacionalTransaccion tx=e.tx();
        comprobar(h.reservarCreacionEnTransaccion(tx,1388,"  nonce  ",null)&&e.insertados==1,"Reserva valida cabecera y inserta el vinculo bajo misma TX");
        comprobar("nonce".equals(e.relacion.getTokenReserva())&&"db_actual".equals(e.relacion.getAltaUsr()),"Reserva conserva btrim SQL y auditoria current_user de la conexion");
        comprobar(e.eventos.indexOf("ADVISORY")<e.eventos.indexOf("RP")&&e.eventos.indexOf("RP")<e.eventos.indexOf("VINCULO")
                &&e.eventos.indexOf("VINCULO")<e.eventos.indexOf("CABECERA"),"Reserva conserva orden advisory RP vinculo cabecera");
        comprobar(e.commits==0&&!e.cerrada&&e.callNegocio==0,"Overload con TX no confirma ni cierra conexion caller ni llama SQL de negocio");
        String[] estados={"RESERVADO","VINCULADO","ERROR"};
        for(int i=0;i<estados.length;i++){
            e=new Estado();e.relacion=relacion(estados[i],i>0?Integer.valueOf(88):null);boolean error=false;
            try{h.reservarCreacionEnTransaccion(e.tx(),1388,"nonce","u");}catch(Exception esperado){error=true;}
            comprobar(error&&e.insertados==0,"Reserva existente "+estados[i]+" no se pisa ni informa exito falso");
        }
        e=new Estado();e.estado=2;comprobar(rechazaReserva(h,e)&&e.insertados==0,"Reserva exige estado COTIZADO autoritativo");
        e=new Estado();e.estado=33;e.config.put("COMPRAS_ESTADOS_IDS","COTIZADO=33");
        comprobar(rechazaReserva(h,e)&&e.insertados==0,"Una clave SQL retirada no reemplaza el estado COTIZADO de la configuracion estructural");
        e=new Estado();e.baja=new Timestamp(1);comprobar(rechazaReserva(h,e),"Cabecera de baja no se reserva");
        e=new Estado();e.cuil="   ";comprobar(rechazaReserva(h,e),"Reserva rechaza afiliado vacio con btrim SQL");
        e=new Estado();e.integrante=null;comprobar(rechazaReserva(h,e),"Reserva rechaza integrante NULL");
        e=new Estado();e.sinCabecera=true;comprobar(rechazaReserva(h,e),"Reserva rechaza cabecera inexistente");
        e=new Estado();boolean error=false;try{h.reservarCreacionEnTransaccion(e.tx(),1388,"   ","u");}catch(Exception esperado){error=true;}
        comprobar(error&&e.insertados==0,"Token vacio no genera reserva");
        e=new Estado();e.ciclo=2;error=false;
        try{h.reservarCreacionEnTransaccion(e.tx(),1388,"nonce.1","u");}catch(IllegalStateException esperado){error=true;}
        comprobar(error&&e.insertados==0,"Un borrador anterior no puede reservar el nuevo ciclo");
        comprobar(h.reservarCreacionEnTransaccion(e.tx(),1388,"nonce.2","u")&&e.insertados==1,"El nonce del ciclo vigente habilita la reserva");
        e=new Estado();e.relacion=relacion("RESERVADO",null);e.relacion.setBajaFecha(new Timestamp(1));error=false;
        try{h.finalizarCreacionEnTransaccion(e.tx(),1388,"nonce",88,"u");}catch(Exception esperado){error=true;}
        comprobar(error&&e.actualizados==0,"Una reserva con marca de baja no puede finalizarse");
        e=new Estado();e.relacion=relacion("RESERVADO",null);
        comprobar(h.finalizarCreacionEnTransaccion(e.tx(),1388,"nonce",88,null)&&e.actualizados==1
                &&e.relacion.isVinculado()&&e.relacion.getTokenReserva()==null&&e.relacion.getUltimoError()==null,
                "Finalizacion valida token y CAS crudo limpia reserva y error");
        comprobar("db_actual".equals(e.relacion.getModiUsr()),"Finalizacion audita con identidad de misma conexion");
        e=new Estado();e.relacion=relacion("VINCULADO",Integer.valueOf(88));
        comprobar(h.finalizarCreacionEnTransaccion(e.tx(),1388,"otro",88,null)&&e.actualizados==0,"Reintento ya vinculado al mismo RP es idempotente sin mutacion");
        e=new Estado();e.relacion=relacion("RESERVADO",null);error=false;
        try{h.finalizarCreacionEnTransaccion(e.tx(),1388,"otro",88,"u");}catch(Exception esperado){error=true;}
        comprobar(error&&e.actualizados==0,"Token diferente impide finalizacion");
        e=new Estado();e.relacion=relacion("VINCULADO",Integer.valueOf(88));error=false;
        try{h.finalizarCreacionEnTransaccion(e.tx(),1388,"nonce",99,"u");}catch(Exception esperado){error=true;}
        comprobar(error&&e.actualizados==0,"RP diferente no reemplaza vinculo existente");
        e=new Estado();e.relacion=relacion("RESERVADO",null);e.falloCas=true;error=false;
        try{h.finalizarCreacionEnTransaccion(e.tx(),1388,"nonce",88,"u");}catch(Exception esperado){error=true;}
        comprobar(error&&e.actualizados==0&&e.commits==0,"CAS fallido no informa finalizacion exitosa");
        e=new Estado();e.relacion=relacion("RESERVADO",null);
        comprobar(h.liberarReservaEnTransaccion(e.tx(),1388,"nonce")&&e.eliminados==1&&e.relacion==null,"Liberacion borra solo reserva propia sin RP creado");
        e=new Estado();e.relacion=relacion("RESERVADO",null);
        comprobar(!h.liberarReservaEnTransaccion(e.tx(),1388,"otro")&&e.eliminados==0,"Liberacion con otro token no borra");
        e=new Estado();e.relacion=relacion("RESERVADO",Integer.valueOf(88));
        comprobar(!h.liberarReservaEnTransaccion(e.tx(),1388,"nonce")&&e.eliminados==0,"Liberacion no borra fila que conserva RP creado");
        e=new Estado();e.relacion=relacion("RESERVADO",null);
        comprobar(h.marcarErrorEnTransaccion(e.tx(),1388,"nonce",88,"   ",null)&&e.relacion.isError()
                &&"Error de vinculacion no especificado.".equals(e.relacion.getUltimoError())&&"nonce".equals(e.relacion.getTokenReserva()),
                "Registro de error aplica default DB y conserva token como SQL instalado");
        e=new Estado();e.relacion=relacion("ERROR",Integer.valueOf(88));
        comprobar(h.marcarErrorEnTransaccion(e.tx(),1388,"otro",88,"nuevo","u")&&e.actualizados==0,"Reintento ERROR del mismo RP es idempotente sin modificar diagnostico");
        e=new Estado();e.relacion=relacion("RESERVADO",null);e.falloCas=true;
        comprobar(!h.marcarErrorEnTransaccion(e.tx(),1388,"nonce",88,"error","u")&&e.actualizados==0,"CAS de error fallido no produce exito falso");
        e=new Estado();e.relacion=relacion("RESERVADO",null);
        int maxError = Integer.parseInt(ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper
                .getValorFijo("COMPRAS_RP_MAX_ERROR"));
        StringBuilder unicode = new StringBuilder();
        for (int i = 1; i < maxError; i++) unicode.append('A');
        unicode.append(Character.toChars(0x1F600)).append('B');
        e.config.put("COMPRAS_RP_MAX_ERROR", "mal");
        comprobar(h.marcarErrorEnTransaccion(e.tx(),1388,"nonce",88,unicode.toString(),"u")
                && unicode.substring(0, unicode.length()-1).equals(e.relacion.getUltimoError()),
                "Limite estructural de error cuenta caracteres Unicode y conserva el par sustituto");
        e=new Estado();Datos datos=new Datos(e);
        comprobar(datos.reservarCreacion(e.con,1388,"nonce"," u ")&&"u".equals(e.relacion.getAltaUsr())&&!e.cerrada&&e.commits==0,
                "Bridge publico Connection ejecuta guardas Java y conserva control TX del caller");
        String[] codigos = {"P4001","P4002","P4003","P4004","P4005","P4006","XX000"};
        String[] motivos = {"Orden de Compra", "estado del requerimiento", "Verifique con Autorizaciones la baja del RP asociado",
                "Liquidaciones o Reintegros", "Solicite a Sistemas", "notificacion de autorizacion",
                "No se pudo confirmar el estado del vinculo"};
        for (int i = 0; i < codigos.length; i++) {
            e = new Estado();
            e.errorCiclo = codigos[i];
            String motivo = null;
            try {
                new Datos(e).cicloRecreacion(e.con, 1388);
            } catch (Exception rechazo) {
                motivo = rechazo.getMessage();
            }
            if ("P4003".equals(codigos[i])) {
                comprobar(motivo != null && motivo.contains("con Compras") && motivo.contains("requerimiento 1388"),
                        "La revision del vinculo identifica el area y el requerimiento");
            }
            comprobar(motivo != null && motivo.contains(motivos[i]) && !motivo.contains("detalle de PostgreSQL"),
                    "Rechazo " + codigos[i] + " informa su motivo seguro");
        }
        System.out.println("APROBADAS_RESERVA_RP="+pruebas+"; Helper/JDBC reales con datos simulados, sin DB ni UI");
    }
    private static boolean rechazaReserva(RequerimientoCompraReclamoPrestacionalHelper h,Estado e)throws Exception{try{h.reservarCreacionEnTransaccion(e.tx(),1388,"nonce","u");return false;}catch(Exception esperado){return true;}}
    private static void comprobar(boolean ok,String nombre)throws Exception{if(!ok)throw new Exception("FALLO: "+nombre);pruebas++;System.out.println("OK "+nombre);}
    private static RequerimientoCompraReclamoPrestacional relacion(String estado,Integer id){RequerimientoCompraReclamoPrestacional r=new RequerimientoCompraReclamoPrestacional();r.setIdRequerimientoCompra(1388);r.setEstado(estado);r.setTokenReserva("nonce");r.setReservaFecha(new Timestamp(1));r.setIdReclamoPrestacional(id);r.setAltaUsr("u");return r;}
    private static class Datos extends RequerimientoCompraReclamoPrestacionalServiceImpl {
        private Estado e;Datos(Estado estado){e=estado;}
        public RequerimientoCompraReclamoPrestacional obtenerPorRequerimiento(Connection con,int id)throws Exception{if(con!=e.con)throw new Exception("Otra conexion");return e.relacion;}
    }
    private static class Estado implements InvocationHandler {
        Connection con;RequerimientoCompraReclamoPrestacional relacion;Map<String,String> config=new HashMap<String,String>();
        List<String> eventos=new ArrayList<String>();Integer integrante=Integer.valueOf(0);String cuil="20111111112";int estado=3;
        String errorCiclo; long ciclo; Timestamp baja;boolean sinCabecera,cerrada,falloCas;int insertados,actualizados,eliminados,commits,callNegocio;
        Estado(){config.put("COMPRAS_ESTADOS_IDS","COTIZADO=3");config.put("COMPRAS_RP_MAX_ERROR","2000");config.put("COMPRAS_RP_ERROR_DEFECTO","Error de vinculacion no especificado.");con=(Connection)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{Connection.class},this);}
        RequerimientoCompraReclamoPrestacionalTransaccion tx(){return RequerimientoCompraReclamoPrestacionalTransaccion.sobreConexion(new Datos(this),con);}
        public Object invoke(Object p,Method m,Object[] a)throws Throwable{
            String n=m.getName();if("close".equals(n)){cerrada=true;return null;}if("isClosed".equals(n))return Boolean.valueOf(cerrada);
            if("commit".equals(n)){commits++;return null;}if("rollback".equals(n))return null;
            if("prepareCall".equals(n)||"prepareStatement".equals(n))return sentencia((String)a[0]);throw new UnsupportedOperationException(n);
        }
        private Object sentencia(final String sql){
            if(sql.contains("reservar_reclamo_prestacional")||sql.contains("finalizar_reclamo_prestacional")||sql.contains("liberar_reserva_reclamo_prestacional")||sql.contains("marcar_error_reclamo_prestacional")){callNegocio++;throw new IllegalStateException("CALL de negocio prohibido");}
            Class<?> api=sql.startsWith("{call")?CallableStatement.class:PreparedStatement.class;
            return Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{api},new InvocationHandler(){
                Map<Integer,Object> v=new HashMap<Integer,Object>();
                public Object invoke(Object p,Method m,Object[] a)throws Throwable{
                    String n=m.getName();if(n.startsWith("set")){v.put((Integer)a[0],"setNull".equals(n)?null:a[1]);return null;}if("close".equals(n))return null;
                    if("execute".equals(n)){eventos.add("ADVISORY");return Boolean.FALSE;}
                    if("executeQuery".equals(n)){
                        List<Map<String,Object>> rows=new ArrayList<Map<String,Object>>();
                        Map<String,Object> f=new HashMap<String,Object>();
                        if (sql.startsWith("SELECT compras.rp_insertar_reserva(")) {
                            int filas = 0;
                            if (!falloCas && relacion == null) {
                                relacion = relacion((String)v.get(2), null);
                                relacion.setTokenReserva((String)v.get(3));
                                relacion.setAltaUsr((String)v.get(4));
                                insertados++;
                                filas = 1;
                            }
                            f.put("1", Integer.valueOf(filas));
                            rows.add(f);
                        } else if (sql.startsWith("SELECT compras.rp_actualizar_vinculo(")
                                || sql.startsWith("SELECT compras.rp_confirmar_vinculo(")) {
                            if (!falloCas) {
                                relacion.setIdReclamoPrestacional((Integer)v.get(1));
                                relacion.setEstado((String)v.get(2));
                                relacion.setUltimoError((String)v.get(3));
                                relacion.setModiUsr((String)v.get(4));
                                if (sql.contains("rp_confirmar_vinculo(")) relacion.setTokenReserva(null);
                                actualizados++;
                            }
                            f.put("1", Integer.valueOf(falloCas ? 0 : 1));
                            rows.add(f);
                        } else if (sql.startsWith("SELECT compras.rp_eliminar_reserva(")) {
                            if (!falloCas) {
                                relacion = null;
                                eliminados++;
                            }
                            f.put("1", Integer.valueOf(falloCas ? 0 : 1));
                            rows.add(f);
                        } else if(sql.startsWith("SELECT * FROM compras.rp_bloquear_reclamo_por_requerimiento("))eventos.add("RP");
                        else if(sql.startsWith("SELECT * FROM compras.rp_bloquear_vinculo_por_requerimiento("))eventos.add("VINCULO");
                        else if(sql.startsWith("SELECT * FROM compras.bloquear_fila_requerimiento("))eventos.add("CABECERA");
                        else if(sql.startsWith("SELECT * FROM compras.rp_bloquear_cabecera_reserva(")){if(!sinCabecera){f.put("estado",Integer.valueOf(estado));f.put("baja_fecha",baja);f.put("afiliado_cuil_titular",cuil);f.put("afiliado_int",integrante);rows.add(f);}}
                        else if(sql.startsWith("SELECT * FROM compras.consulta_configuracion(")){f.put("valor",config.get((String)v.get(1)));rows.add(f);}
                        else if(sql.startsWith("SELECT compras.ciclo_recreacion_rp(")){
                            if(errorCiclo!=null)throw new SQLException("detalle de PostgreSQL",errorCiclo);
                            f.put("1",Long.valueOf(ciclo));rows.add(f);
                        }
                        else if(sql.startsWith("SELECT * FROM compras.usuario_conexion_compras()")){f.put("1","db_actual");rows.add(f);}else throw new SQLException(sql);
                        return resultado(rows);
                    }throw new UnsupportedOperationException(n);
                }});
        }
        private ResultSet resultado(final List<Map<String,Object>> rows){return (ResultSet)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{ResultSet.class},new InvocationHandler(){int pos=-1;boolean nulo;
            public Object invoke(Object p,Method m,Object[] a)throws Throwable{String n=m.getName();if("next".equals(n))return Boolean.valueOf(++pos<rows.size());if("close".equals(n))return null;if("wasNull".equals(n))return Boolean.valueOf(nulo);Object v=rows.get(pos).get(String.valueOf(a[0]));nulo=v==null;if("getInt".equals(n))return v!=null?v:Integer.valueOf(0);if("getLong".equals(n))return v!=null?v:Long.valueOf(0);if("getString".equals(n)||"getTimestamp".equals(n))return v;throw new UnsupportedOperationException(n);}});}
    }
}
