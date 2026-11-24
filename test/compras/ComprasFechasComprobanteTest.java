import java.io.*;
import java.lang.reflect.*;
import java.text.*;
import java.util.*;
import javax.portlet.*;
import javax.servlet.http.*;
import org.apache.struts.action.*;
import ar.com.ospim.autorizaciones.action.*;
import ar.com.ospim.autorizaciones.beans.PrestacionesReclamo;
import ar.com.ospim.autorizaciones.beans.Nomenclador;
import ar.com.ospim.autorizaciones.beans.ReclamoPrestacional;
import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.beans.*;
import ar.com.ospim.autorizaciones.services.WebKeysAutorizaciones;
import com.liferay.portal.kernel.servlet.SessionErrors;
import com.liferay.portal.util.PortalUtil;

public class ComprasFechasComprobanteTest {
    private static int passed;
    private static int failed;
    private interface Scenario { void run() throws Exception; }
    private static void test(String name, Scenario scenario) {
        try { scenario.run(); passed++; System.out.println("PASS " + name); }
        catch (Throwable error) { failed++; System.out.println("FAIL " + name + ": " + error); }
    }
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    private static Date date(String value) throws Exception {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm").parse(value);
    }
    private static PrestacionesReclamo row(int id, String type, String prestation) throws Exception {
        PrestacionesReclamo row = new PrestacionesReclamo();
        row.setIdRegistro(id); row.setId_prestacion(1000+id);
        row.setCodigoPrestacion("COD"+id); row.setDescripcion("Fila "+id);
        row.setEstado(PrestacionesReclamo.ESTADOS.MODIF);
        row.setComprobanteTipo(type); row.setComprobanteNro("ANTERIOR"+id);
        row.setComprobanteLetra("B"); row.setComprobanteSucursal("0002");
        row.setComprobanteCUIT("30000000007"); row.setComprobanteCUITSucursal("002");
        row.setComprobanteRazonSocial("Emisor inicial");
        row.setComprobanteFecha(date("2020-10-25 12:00"));
        row.setFechaPrestacion(prestation==null?null:date(prestation));
        row.setCantidad(2); row.setImporte(300); row.setObservaciones("antes "+id);
        return row;
    }
    private static byte[] snapshot(Object value) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ObjectOutputStream out = new ObjectOutputStream(bytes); out.writeObject(value); out.close();
        return bytes.toByteArray();
    }
    private static class DatosEdicion extends ComprasFuenteDatosFixture {
        public List<Nomenclador> buscarNomencladoresCandidatos(Integer tipo, String descripcion, String codigo) {
            return new ArrayList<Nomenclador>(canonicos.values());
        }
    }
    private static class Fixture implements InvocationHandler {
        final Map<String,String> params = new HashMap<String,String>();
        final Map<String,Object> attributes = new HashMap<String,Object>();
        final Map<String,Object> sessionValues = new HashMap<String,Object>();
        final ArrayList<PrestacionesReclamo> rows = new ArrayList<PrestacionesReclamo>();
        HttpSession session;
        RenderRequest request;
        PortletSession portletSession;
        final DatosEdicion datos = new DatosEdicion();
        final Map<Integer,Integer> origenes = new HashMap<Integer,Integer>();
        final RequerimientoCompra req = new RequerimientoCompra(Integer.valueOf(7001));
        ReclamoPrestacionalCompraContexto contexto;
        Fixture() throws Exception {
            datos.cargarConfiguracionPrueba(); datos.instalar();
            rows.add(row(1,"OTR","2020-10-01 12:00"));
            rows.add(row(2,"OTR","2020-10-05 12:00"));
            rows.add(row(3,"RCB","2020-10-07 12:00"));
            rows.add(row(4,"OTR","2020-10-29 12:00"));
            rows.get(3).setEstado(PrestacionesReclamo.ESTADOS.BAJA);
            sessionValues.put(WebKeysAutorizaciones.LISTADO_PRESTACIONES_RECLAMOS_EN_SESION,rows);
            session=(HttpSession)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{HttpSession.class},new InvocationHandler(){
                public Object invoke(Object proxy,Method method,Object[] args) {
                    String name=method.getName();
                    if ("getAttribute".equals(name)) return sessionValues.get(args[0]);
                    if ("setAttribute".equals(name)) {sessionValues.put((String)args[0],args[1]);return null;}
                    if ("removeAttribute".equals(name)) {sessionValues.remove(args[0]);return null;}
                    return primitiveDefault(method.getReturnType());
                }
            });
            portletSession=(PortletSession)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{PortletSession.class},Proxy.getInvocationHandler(session));
            request=(RenderRequest)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{RenderRequest.class},this);
            PortalUtil.request=(HttpServletRequest)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{HttpServletRequest.class},this);
            params.put("idRegistro","1"); params.put("grabaedicion","true");
            params.put("cpbte_tipo","FCP"); params.put("cpbte_nro","00000123");
            params.put("cpbte_letra","A"); params.put("cpbte_sucursal","0001");
            params.put("cpbte_cuit","30000000007"); params.put("cpbte_cuit_sucursal","002");
            params.put("cpbte_dia","10"); params.put("cpbte_mes","9"); params.put("cpbte_anio","2020");
            params.put("fecha_prestacion_dia","1"); params.put("fecha_prestacion_mes","9"); params.put("fecha_prestacion_anio","2020");
            params.put("cantidad","7"); params.put("importe","100"); params.put("observaciones","despues");
            params.put("codigoSeguimiento_filtro_edit","");
            params.put("aplicarComprobanteCompras","true");
            RequerimientoCompra requerimiento = req;
            requerimiento.setEstado(43); requerimiento.setIdSector(Integer.valueOf(2));
            requerimiento.setAfiliadoCuilTitular("20000000001"); requerimiento.setAfiliadoInt(Integer.valueOf(0));
            for (PrestacionesReclamo fila : rows) {
                RequerimientoCompraDetalle detalle = new RequerimientoCompraDetalle();
                int idDetalle = 500 + fila.getIdRegistro();
                detalle.setId(Integer.valueOf(idDetalle)); detalle.setIdRequerimientoCompra(7001);
                detalle.setTipoItem(RequerimientoCompraDetalle.TIPO_ITEM_NOMENCLADOR);
                detalle.setIdTipoPrestacion(Integer.valueOf(8)); detalle.setIdPrestacion(Integer.valueOf(fila.getId_prestacion()));
                detalle.setIdTipoNomenclador(Integer.valueOf(3)); detalle.setCodigoNomenclador(fila.getCodigoPrestacion());
                detalle.setDescripcionNomenclador(fila.getDescripcion()); requerimiento.getDetalles().add(detalle);
                origenes.put(Integer.valueOf(fila.getIdRegistro()),Integer.valueOf(idDetalle));
                Nomenclador canonico = new Nomenclador(); canonico.setId_prestacion(fila.getId_prestacion());
                canonico.setId_tipo_nomenclador(3); canonico.setCodigo(fila.getCodigoPrestacion()); canonico.setDescripcion(fila.getDescripcion());
                datos.canonicos.put(Integer.valueOf(canonico.getId_prestacion()),canonico);
            }
            datos.requerimientos.put(Integer.valueOf(7001),requerimiento);
            contexto = new ReclamoPrestacionalCompraContexto(7001,"20000000001",Integer.valueOf(0),"fixture",System.currentTimeMillis(),"fixture-nonce");
            ReclamoPrestacional borrador = new ReclamoPrestacional(); contexto.setReclamoEnEdicion(borrador);
            registrarOrigen();
            sessionValues.put(WebKeysCompras.CONTEXTO_RECLAMO_PRESTACIONAL_COMPRA,contexto);
            sessionValues.put(WebKeysAutorizaciones.RECLAMO_PRESTACION_EN_EDICION,borrador);
            ReclamosBaseAction.contexto=contexto;
            ReclamosBaseAction.compras=true;
        }
        void registrarOrigen() {
            contexto.definirDetallesOrigen(origenes,req.getDetalles());
        }
        String preflight() throws Exception {
            com.liferay.portal.model.User user=(com.liferay.portal.model.User)Proxy.newProxyInstance(
                    getClass().getClassLoader(),new Class[]{com.liferay.portal.model.User.class},this);
            PortalUtil.usuario=user;
            params.put("tipopedido","REINTEGRO"); params.put("origen","compras");
            if(!params.containsKey(WebKeysCompras.PARAM_RECLAMO_PRESTACIONAL_NONCE)) {
                params.put(WebKeysCompras.PARAM_RECLAMO_PRESTACIONAL_NONCE,"fixture-nonce");
            }
            return new ValidarReclamo().getJSON(null,null,PortalUtil.request,null);
        }
        public Object invoke(Object proxy,Method method,Object[] args) {
            String name=method.getName();
            if ("getScreenName".equals(name)) return "fixture";
            if ("getSession".equals(name)) return session;
            if ("getPortletSession".equals(name)) return portletSession;
            if ("getParameter".equals(name)) return params.get(args[0]);
            if ("getAttribute".equals(name)) return attributes.get(args[0]);
            if ("setAttribute".equals(name)) {attributes.put((String)args[0],args[1]);return null;}
            if ("removeAttribute".equals(name)) {attributes.remove(args[0]);return null;}
            if ("getParameterMap".equals(name)) return Collections.emptyMap();
            if ("hashCode".equals(name)) return Integer.valueOf(System.identityHashCode(proxy));
            if ("equals".equals(name)) return Boolean.valueOf(proxy==args[0]);
            return primitiveDefault(method.getReturnType());
        }
        void execute() throws Exception {
            ActionMapping mapping = new ActionMapping(){
                public ActionForward findForward(String name) {return new ActionForward(name);}
            };
            ActionForward forward=new EditarPrestacionReclamoAction().render(mapping,null,null,request,null);
            check(forward.getPath().startsWith("portlet.autorizaciones.reclamosprestacionales.prestacion_reclamo"),"forward no es lista");

        }
        void comprobarRespuesta(boolean confirmada) {
            check(Boolean.valueOf(confirmada).equals(attributes.get("edicionComprobanteComprasConfirmada")), "respuesta funcional inesperada");
            check(Integer.valueOf(params.get("idRegistro")).equals(attributes.get("idRegistroEdicionComprobanteCompras")), "respuesta de otra fila");
        }
        void rejectUnchanged(String blockingId) throws Exception {
            byte[] before=snapshot(rows); execute();
            Object message=attributes.get("msgErrorFechaComprobanteCompras");
            check(message!=null,"no rechazo visible; mutacion="+!Arrays.equals(before,snapshot(rows)));
            check(SessionErrors.contains(request,"error-fecha-comprobante-compras"),"sin clave de error");
            if (blockingId!=null) check(message.toString().indexOf("fila "+blockingId+".")>=0,"no identifica fila bloqueante: "+message);
            check(Arrays.equals(before,snapshot(rows)),"rechazo con mutacion de filas/orden/estados");
        }
        void rejectSelectionUnchanged() throws Exception {
            byte[] before=snapshot(rows); execute();
            check(attributes.get("msgErrorSeleccionCompras")!=null,"seleccion alterada fue aceptada");
            check(SessionErrors.contains(request,"error-seleccion-compras"),"sin error visible de seleccion");
            check(Arrays.equals(before,snapshot(rows)),"rechazo de seleccion con mutacion de sesion");
        }
        void accept() throws Exception {execute();check(attributes.get("msgErrorFechaComprobanteCompras")==null&&attributes.get("msgErrorSeleccionCompras")==null,"rechazo inesperado");}
    }
    private static Object primitiveDefault(Class type) {
        if (type==Boolean.TYPE) return Boolean.FALSE;
        if (type==Integer.TYPE) return Integer.valueOf(0);
        if (type==Long.TYPE) return Long.valueOf(0);
        return null;
    }
    public static void main(String[] args) throws Exception {
        TimeZone.setDefault(TimeZone.getTimeZone("America/Argentina/Buenos_Aires"));
        test("destino posterior impide copiar el comprobante sin ninguna mutacion",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.rows.get(1).setFechaPrestacion(date("2020-10-20 12:00"));
            f.rejectUnchanged("2");
        }});
        test("ultimo destino invalido no deja primera copia parcial",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.rows.get(2).setFechaPrestacion(date("2020-10-20 12:00"));f.rejectUnchanged("3");
        }});
        test("mismo dia con hora posterior acepta",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.rows.get(1).setFechaPrestacion(date("2020-10-10 23:59"));f.accept();
            check(new SimpleDateFormat("yyyy-MM-dd").format(f.rows.get(0).getComprobanteFecha()).equals("2020-10-10"),"destino no actualizado");
        }});
        test("baja con fecha nula no bloquea y no cambia",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();PrestacionesReclamo baja=f.rows.get(3);baja.setFechaPrestacion(null);byte[] before=snapshot(baja);f.accept();
            check(Arrays.equals(before,snapshot(baja)),"baja modificada");
        }});
        test("emision nula rechaza sin mutar",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.params.put("cpbte_anio","0");f.rejectUnchanged(null);
        }});
        test("prestacion destino nula rechaza e identifica fila",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.rows.get(1).setFechaPrestacion(null);f.rejectUnchanged("2");
        }});
        test("prestacion origen nueva nula rechaza sin mutar",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.params.put("fecha_prestacion_anio","0");f.rejectUnchanged("1");
        }});
        test("emision futura rechaza sin mutar",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.params.put("cpbte_anio","2100");f.rejectUnchanged(null);
        }});
        test("origen usa fecha nueva, destinos usan sesion",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.rows.get(0).setFechaPrestacion(date("2020-10-25 12:00"));f.accept();
        }});
        test("con una confirmacion copia el comprobante y su emisor a OTR y a otro tipo",new Scenario(){public void run() throws Exception{
            Fixture f = new Fixture();
            PrestacionesReclamo origen = f.rows.get(0);
            PrestacionesReclamo otr = f.rows.get(1);
            PrestacionesReclamo recibo = f.rows.get(2);
            origen.setComprobanteFecha(date("2020-10-10 12:00"));
            otr.setComprobanteFecha(null);
            recibo.setFrecuencia("MENSUAL");
            recibo.setComprobanteCUIT("30000000015");
            recibo.setComprobanteCUITSucursal("003");
            recibo.setComprobanteRazonSocial("Otro emisor");
            recibo.setComprobanteImporte(Double.valueOf(42));
            recibo.setComprobanteTotal(Double.valueOf(84));
            recibo.setComprobanteCantidad(Double.valueOf(2));
            PrestacionesReclamo baja = f.rows.get(3);
            byte[] bajaInicial = snapshot(baja);
            f.accept();
            f.comprobarRespuesta(true);
            for (PrestacionesReclamo destino : new PrestacionesReclamo[]{otr, recibo}) {
                check("FCP".equals(destino.getComprobanteTipo()), "tipo sin copiar");
                check("A".equals(destino.getComprobanteLetra()), "letra sin copiar");
                check("0001".equals(destino.getComprobanteSucursal()), "sucursal sin copiar");
                check("00000123".equals(destino.getComprobanteNro()), "numero sin copiar");
                check(origen.getComprobanteFecha() != null && origen.getComprobanteFecha().equals(destino.getComprobanteFecha()), "fecha sin copiar");
            }
            check("30000000007".equals(recibo.getComprobanteCUIT()) && "002".equals(recibo.getComprobanteCUITSucursal())
                    && "Emisor inicial".equals(recibo.getComprobanteRazonSocial()), "no se copio la identidad conocida del emisor");
            check("MENSUAL".equals(recibo.getFrecuencia()), "se modifico la frecuencia destino");
            check(recibo.getComprobanteImporte().doubleValue() == 42 && recibo.getComprobanteTotal().doubleValue() == 84
                    && recibo.getComprobanteCantidad().doubleValue() == 2, "se propagaron importes o cantidad");
            check(recibo.getId_prestacion() == 1003 && recibo.getFechaPrestacion().equals(date("2020-10-07 12:00")), "se modifico la prestacion destino");
            check(Arrays.equals(bajaInicial, snapshot(baja)), "se modifico una baja");
        }});
        test("editar solo el CUIT actualiza la identidad en el alcance confirmado",new Scenario(){public void run() throws Exception{
            for (boolean propagar : new boolean[]{true, false}) {
                Fixture f = new Fixture();
                PrestacionesReclamo origen = f.rows.get(0), otra = f.rows.get(1), recibo = f.rows.get(2), baja = f.rows.get(3);
                f.accept();
                Object[] destinos = new Object[]{otra, recibo, baja};
                byte[] antes = snapshot(destinos), bajaInicial = snapshot(baja);
                f.params.put("cpbte_cuit", "30000000015");
                f.params.put("aplicarComprobanteCompras", String.valueOf(propagar));
                f.accept();
                f.comprobarRespuesta(true);
                PrestacionesReclamo[] cambiadas = propagar ? new PrestacionesReclamo[]{origen, otra, recibo} : new PrestacionesReclamo[]{origen};
                for (PrestacionesReclamo fila : cambiadas) {
                    check("30000000015".equals(fila.getComprobanteCUIT()) && "002".equals(fila.getComprobanteCUITSucursal()), "CUIT o sucursal anterior");
                    check(fila.getComprobanteRazonSocial() == null || fila.getComprobanteRazonSocial().length() == 0, "quedo el nombre del CUIT anterior");
                }
                check(Arrays.equals(bajaInicial, snapshot(baja)), "se modifico una baja");
                if (!propagar) check(Arrays.equals(antes, snapshot(destinos)), "se modificaron destinos al cancelar");
            }
        }});
        test("conserva el formato de CUIT con guiones de los datos legacy",new Scenario(){public void run() throws Exception{
            Fixture f = new Fixture();
            f.params.put("cpbte_cuit", "30-00000000-7");
            f.accept();
            f.comprobarRespuesta(true);
            for (PrestacionesReclamo fila : f.rows) {
                if (PrestacionesReclamo.ESTADOS.BAJA.equals(fila.getEstado())) continue;
                check("30-00000000-7".equals(fila.getComprobanteCUIT()), "se perdio el CUIT con guiones");
                check("Emisor inicial".equals(fila.getComprobanteRazonSocial()), "se perdio el nombre al cambiar solo el formato del CUIT");
                check("002".equals(fila.getComprobanteCUITSucursal()), "se perdieron los ceros de la sucursal");
            }
        }});
        test("cambiar solo la sucursal invalida el nombre anterior y conserva la sucursal del comprobante",new Scenario(){public void run() throws Exception{
            Fixture f = new Fixture();
            PrestacionesReclamo origen = f.rows.get(0), destino = f.rows.get(1);
            PrestacionesReclamo mismaSucursal = f.rows.get(2);
            mismaSucursal.setComprobanteCUITSucursal("004");
            mismaSucursal.setComprobanteRazonSocial("Sucursal seleccionada");
            f.params.put("cpbte_cuit_sucursal", "004");
            f.accept();
            check("Sucursal seleccionada".equals(mismaSucursal.getComprobanteRazonSocial()), "se perdio la razon social vigente para el mismo par");
            for (PrestacionesReclamo fila : new PrestacionesReclamo[]{origen, destino}) {
                check("004".equals(fila.getComprobanteCUITSucursal()) && "0001".equals(fila.getComprobanteSucursal()), "se confundieron las sucursales");
                check(fila.getComprobanteRazonSocial() == null || fila.getComprobanteRazonSocial().length() == 0, "se conservo el nombre de otra sucursal");
            }
        }});
        test("OTR y AUT permiten copiar con datos opcionales vacios",new Scenario(){public void run() throws Exception{
            for (String tipo : new String[]{"OTR", "AUT"}) {
                Fixture f = new Fixture();
                f.params.put("cpbte_tipo", tipo);
                f.params.put("cpbte_letra", "");
                f.params.put("cpbte_sucursal", "");
                f.params.put("cpbte_nro", "");
                PrestacionesReclamo destino = f.rows.get(2);
                f.accept();
                check(tipo.equals(destino.getComprobanteTipo()), "tipo no copiado: " + tipo);
                for (String dato : new String[]{destino.getComprobanteLetra(), destino.getComprobanteSucursal(), destino.getComprobanteNro()}) {
                    check(dato == null || dato.length() == 0, "quedaron datos previos en el destino");
                }
                check("2020-10-10".equals(new SimpleDateFormat("yyyy-MM-dd").format(destino.getComprobanteFecha())), "fecha no copiada");
            }
        }});
        test("comprobante invalido se rechaza antes de modificar el borrador",new Scenario(){public void run() throws Exception{
            String[][] casos = {
                {"FCP", "cpbte_letra", ""}, {"RCB", "cpbte_sucursal", ""},
                {"FCP", "cpbte_nro", ""}, {"FCP", "cpbte_sucursal", "0X01"},
                {"AUT", "cpbte_nro", "X123"}, {"OTR", "cpbte_tipo", "X"},
                {"FCP", "cpbte_dia", "32"}, {"FCP", "cpbte_mes", "12"},
                {"FCP", "cpbte_mes", ""}, {"FCP", "cpbte_cuit", ""}, {"OTR", "cpbte_cuit", "3000000001X"},
                {"RCB", "cpbte_cuit", "3000000001"}, {"FCP", "cpbte_cuit", "300-0000001-5"},
                {"AUT", "cpbte_cuit_sucursal", ""}
            };
            for (String[] caso : casos) {
                Fixture f = new Fixture();
                f.params.put("cpbte_tipo", caso[0]);
                f.params.put(caso[1], caso[2]);
                f.rejectUnchanged(null);
                f.comprobarRespuesta(false);
            }
        }});
        test("un formulario anterior que pedia copiar requiere reabrir sin modificar ninguna fila",new Scenario(){public void run() throws Exception{
            for (String flag : new String[]{"aplicarNumeroCompras", "aplicarFechaCompras", "aplicarComprobanteOTR"}) {
                Fixture f = new Fixture();
                f.params.remove("aplicarComprobanteCompras");
                f.params.put(flag, "true");
                f.rejectUnchanged(null);
            }
        }});
        test("declinar guarda el origen y deja intactos todos los destinos",new Scenario(){public void run() throws Exception{
            Fixture f = new Fixture();
            f.params.put("aplicarComprobanteCompras", "false");
            f.params.put("aplicarNumeroCompras", "true");
            f.params.put("aplicarFechaCompras", "true");
            f.params.put("aplicarComprobanteOTR", "true");
            PrestacionesReclamo origen = f.rows.get(0);
            Object[] destinos = f.rows.subList(1, 4).toArray();
            byte[] antes = snapshot(destinos);
            f.accept();
            f.comprobarRespuesta(true);
            check("FCP".equals(origen.getComprobanteTipo()) && "00000123".equals(origen.getComprobanteNro())
                    && "2020-10-10".equals(new SimpleDateFormat("yyyy-MM-dd").format(origen.getComprobanteFecha())), "origen sin editar");
            check(Arrays.equals(antes, snapshot(destinos)), "destinos modificados a pesar del rechazo");
        }});
        test("RP manual y seccional conservan copia legacy de OTR sin fecha",new Scenario(){public void run() throws Exception{
            for (boolean seccional : new boolean[]{false, true}) {
                Fixture f = new Fixture();
                ReclamosBaseAction.compras = false;
                f.params.remove("aplicarComprobanteCompras");
                if (seccional) {
                    f.params.put(com.liferay.portal.kernel.util.Constants.ACTION, WebKeysAutorizaciones.RECLAMO_PRESTACIONAL_SECCIONAL);
                }
                f.params.put("aplicarComprobanteOTR", "true");
                PrestacionesReclamo otr = f.rows.get(1), recibo = f.rows.get(2);
                otr.setComprobanteCUIT("30000000015");
                otr.setComprobanteCUITSucursal("003");
                otr.setComprobanteRazonSocial("Emisor OTR");
                Date fechaAnterior = otr.getComprobanteFecha();
                byte[] antes = snapshot(recibo);
                f.accept();
                check("00000123".equals(otr.getComprobanteNro()) && "FCP".equals(otr.getComprobanteTipo())
                        && "A".equals(otr.getComprobanteLetra()) && "0001".equals(otr.getComprobanteSucursal()), "OTR incompleto");
                check(fechaAnterior.equals(otr.getComprobanteFecha()), "OTR manual propago fecha");
                check("30000000015".equals(otr.getComprobanteCUIT()) && "003".equals(otr.getComprobanteCUITSucursal())
                        && "Emisor OTR".equals(otr.getComprobanteRazonSocial()), "OTR manual propago los datos del emisor");
                check(Arrays.equals(antes, snapshot(recibo)), "OTR manual cambio destino no OTR");
            }
        }});
        test("sin indicador ni solicitud de copia antigua se guarda solo el origen",new Scenario(){public void run() throws Exception{
            Fixture f = new Fixture();
            f.params.remove("aplicarComprobanteCompras");
            Object[] destinos = f.rows.subList(1, 4).toArray();
            byte[] antes = snapshot(destinos);
            PrestacionesReclamo origen = f.rows.get(0);
            f.accept();
            check("00000123".equals(origen.getComprobanteNro()), "origen sin guardar");
            check(Arrays.equals(antes, snapshot(destinos)), "copia sin confirmacion");
        }});
        test("RP manual ignora flags Compras",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();ReclamosBaseAction.compras=false;f.rows.get(1).setFechaPrestacion(date("2020-10-20 12:00"));
            PrestacionesReclamo other=f.rows.get(1);byte[] before=snapshot(other);f.params.put("aplicarNumeroCompras","true");f.accept();
            check(Arrays.equals(before,snapshot(other)),"RP manual cambio destino por flags Compras");
        }});
        test("autorizar y rechazar no propagan datos de Compras",new Scenario(){public void run() throws Exception{
            for (String estado : new String[]{"1", "2"}) {
                Fixture f = new Fixture();
                f.params.put("estadoAprobacion", estado);
                Object[] destinos = f.rows.subList(1, 4).toArray();
                byte[] antes = snapshot(destinos);
                f.accept();
                check(Arrays.equals(antes, snapshot(destinos)), "cambio de estado modifico otra fila");
            }
        }});
        test("flag cero no convierte origen canonico en medicamento HTTP",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.params.put("nom_seleccionado_edit","0");f.params.put("id_medicamento_edit","987654");f.rejectSelectionUnchanged();
        }});
        test("flag manipulado tampoco permite medicamento en origen canonico",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.params.put("nom_seleccionado_edit","2");f.params.put("id_medicamento_edit","987654");f.rejectSelectionUnchanged();
        }});
        test("sin reseleccion conserva ID canonico por origen servidor",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();PrestacionesReclamo origen=f.rows.get(0);f.params.put("nom_seleccionado_edit","0");f.accept();
            check(origen.getId_prestacion()==1001&&origen.getId_medicamento()==0,"identidad canonica perdida");
            check(f.datos.lecturasRequerimiento==1&&f.datos.lecturasCanonico==1&&f.datos.lecturasAsociaciones==0,"historico fue revalidado con matriz nueva");
        }});
        test("flag cero con codigo cambiado rechaza antes de mutar",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.params.put("nom_seleccionado_edit","0");f.params.put("codigoSeguimiento_filtro_edit","CODIGO_AJENO");f.rejectSelectionUnchanged();
        }});
        test("mapa de origen ausente falla cerrado sin mutar",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();f.contexto.definirDetallesOrigen(Collections.singletonMap(Integer.valueOf(999),Integer.valueOf(501)));f.rejectSelectionUnchanged();
        }});
        test("medicamento historico omitido en HTTP conserva identidad validada en servidor",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();PrestacionesReclamo origen=f.rows.get(0);
            RequerimientoCompraDetalle detalle=f.datos.requerimientos.get(Integer.valueOf(7001)).getDetalles().get(0);
            detalle.setTipoItem(RequerimientoCompraDetalle.TIPO_ITEM_MEDICAMENTO);detalle.setIdMedicamento(Integer.valueOf(556));detalle.setNombreMedicamento("Medicamento prueba");
            origen.setId_prestacion(0);origen.setId_medicamento(556);f.registrarOrigen();
            f.params.put("nom_seleccionado_edit","0");f.params.put("id_medicamento_edit","0");f.params.put("nombre_medicamento_edit","Medicamento prueba");f.accept();
            check(origen.getId_prestacion()==0&&origen.getId_medicamento()==556,"medicamento historico quedo sin identidad");
        }});
        test("Farmacia conserva el codigo y descripcion del medicamento aunque HTTP no envie el nombre",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture(); PrestacionesReclamo fila=f.rows.get(0);
            RequerimientoCompraDetalle detalle=f.datos.requerimientos.get(Integer.valueOf(7001)).getDetalles().get(0);
            detalle.setTipoItem(RequerimientoCompraDetalle.TIPO_ITEM_MEDICAMENTO);
            detalle.setIdMedicamento(Integer.valueOf(3101780)); detalle.setNombreMedicamento("KOATE-DVI");
            fila.setId_prestacion(0); fila.setId_medicamento(3101780); fila.setDescripcion("KOATE-DVI");
            fila.setCodigoPrestacion("3101780"); f.registrarOrigen(); f.params.put("nom_seleccionado_edit","0");
            f.accept();
            check("KOATE-DVI".equals(fila.getDescripcion()) && "3101780".equals(fila.getCodigoPrestacion()),"la edicion borro la referencia visible");
        }});
        test("observacion sin reseleccion conserva el codigo temporal y su descripcion",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture(); PrestacionesReclamo fila=f.rows.get(0);
            RequerimientoCompraDetalle detalle=f.datos.requerimientos.get(Integer.valueOf(7001)).getDetalles().get(0);
            detalle.setTipoItem(RequerimientoCompraDetalle.TIPO_ITEM_OBSERVACION);
            fila.setId_prestacion(0); fila.setCodigoPrestacion("ART-501"); fila.setDescripcion("Texto de origen"); f.registrarOrigen();
            f.params.put("nom_seleccionado_edit","0"); f.accept();
            check("ART-501".equals(fila.getCodigoPrestacion()) && "Texto de origen".equals(fila.getDescripcion()),"se perdio la observacion temporal");
        }});
        test("Farmacia selecciona por tipo y codigo exactos aun con codigo repetido en otro tipo",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();
            PrestacionesReclamo fila=f.rows.get(0);
            Nomenclador vigente=f.datos.canonicos.get(Integer.valueOf(1001));
            vigente.setCodigo("3101780");
            f.datos.canonicos.get(Integer.valueOf(1002)).setCodigo("3101780");
            f.datos.canonicos.get(Integer.valueOf(1002)).setId_tipo_nomenclador(9);
            f.req.getDetalles().get(0).setCodigoNomenclador("3101780");
            f.rows.get(0).setCodigoPrestacion("3101780"); f.registrarOrigen();
            f.params.put("nom_seleccionado_edit","1"); f.params.put("tipoNomenclador_edit","3");
            f.params.put("codigoSeguimiento_filtro_edit","3101780"); f.accept();
            check(fila.getId_prestacion()==1001,"aplico el ID de otro tipo");
        }});
        test("rechaza dos IDs activos del mismo tipo y codigo sin elegir por orden",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();
            f.datos.canonicos.get(Integer.valueOf(1002)).setCodigo("COD1");
            f.params.put("nom_seleccionado_edit","1"); f.params.put("tipoNomenclador_edit","3");
            f.params.put("codigoSeguimiento_filtro_edit","COD1"); f.rejectSelectionUnchanged();
        }});
        test("elige el ID enviado por el selector entre prestaciones de igual tipo y codigo",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture(); PrestacionesReclamo fila=f.rows.get(0);
            f.datos.canonicos.get(Integer.valueOf(1002)).setCodigo("COD1");
            f.datos.asociaciones.add(new SectorNomencladorCompra(){
                public String getCodigoNomenclador(){return "COD1";}
            });
            f.params.put("nom_seleccionado_edit","1"); f.params.put("tipoNomenclador_edit","3");
            f.params.put("codigoSeguimiento_filtro_edit","COD1"); f.params.put("id_prestacion_nomenclador_edit","1002");
            f.accept(); check(fila.getId_prestacion()==1002,"se impuso el ID original sobre el seleccionado");
        }});
        test("rechaza el ID del popup si el codigo o el tipo no coincide",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture(); f.params.put("nom_seleccionado_edit","1"); f.params.put("tipoNomenclador_edit","3");
            f.params.put("codigoSeguimiento_filtro_edit","COD1"); f.params.put("id_prestacion_nomenclador_edit","1002");
            f.rejectSelectionUnchanged();
            f=new Fixture(); f.params.put("nom_seleccionado_edit","1"); f.params.put("tipoNomenclador_edit","9");
            f.params.put("codigoSeguimiento_filtro_edit","COD1"); f.params.put("id_prestacion_nomenclador_edit","1001");
            f.rejectSelectionUnchanged();
        }});
        test("la reseleccion explicita permite otra prestacion configurada y su posterior edicion",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture(); PrestacionesReclamo fila=f.rows.get(0);
            f.datos.asociaciones.add(new SectorNomencladorCompra(){
                public String getCodigoNomenclador(){return "COD2";}
            });
            f.params.put("nom_seleccionado_edit","1"); f.params.put("tipoNomenclador_edit","3");
            f.params.put("codigoSeguimiento_filtro_edit","COD2"); f.accept();
            check(fila.getId_prestacion()==1002,"la seleccion no actualizo la referencia");
            f.params.put("nom_seleccionado_edit","0"); f.params.put("tipoNomenclador_edit","0"); f.accept();
            check(fila.getId_prestacion()==1002,"la segunda edicion perdio la seleccion");
        }});
        test("el preflight de Compras valida una observacion sin parsear ART como troquel",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();
            f.req.getDetalles().get(0).setTipoItem(RequerimientoCompraDetalle.TIPO_ITEM_OBSERVACION);
            f.rows.get(0).setId_prestacion(0); f.rows.get(0).setCodigoPrestacion("ART-501");
            f.registrarOrigen(); f.params.put("prestacion","ART-501"); f.params.put("troquel","");
            f.params.put("nom_seleccionado_edit","0");
            check(f.preflight().indexOf("\"0\"")>=0,"rechazo observacion vigente");
            f.params.put(WebKeysCompras.PARAM_RECLAMO_PRESTACIONAL_NONCE,"vencido");
            check(f.preflight().indexOf("\"8\"")>=0,"acepto nonce invalido");
        }});
        test("preflight preserva error de fecha aun con referencia de medicamento",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture();
            f.params.put("cpbte_anio","2100"); f.params.put("troquel","");
            check(f.preflight().indexOf("\"2\"")>=0,"se perdio el error de fecha");
        }});
        test("editar importes del RP no altera la fuente y un cambio posterior en Compras exige reabrir",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture(); PrestacionesReclamo fila=f.rows.get(0);
            RequerimientoCompraDetalle detalle=f.req.getDetalles().get(0);
            detalle.setCantidad(Integer.valueOf(10)); detalle.setPrecioUnitarioEstimado(new java.math.BigDecimal("110.00"));
            detalle.setPrecioTotalEstimado(new java.math.BigDecimal("1100.00")); detalle.setIdPrestador(Integer.valueOf(71));
            f.registrarOrigen();
            f.params.put("cantidad","5"); f.params.put("importe","125");
            f.accept();
            check(fila.getCantidad()==5 && fila.getImporte()==125,"el borrador no recibio los valores autorizados");
            check(detalle.getCantidad().intValue()==10,"se modifico la cantidad de Compras desde el RP");
            detalle.setPrecioUnitarioEstimado(new java.math.BigDecimal("110.0")); f.accept();
            detalle.setCantidad(Integer.valueOf(11)); detalle.setPrecioTotalEstimado(new java.math.BigDecimal("1210.00"));
            f.rejectSelectionUnchanged();
        }});
        test("un cambio de referencia en el origen o la baja de la fila exige reabrir",new Scenario(){public void run() throws Exception{
            Fixture f=new Fixture(); f.req.getDetalles().get(0).setIdPrestacion(Integer.valueOf(1002));
            f.rejectSelectionUnchanged();
            f=new Fixture(); f.req.getDetalles().remove(0); f.rejectSelectionUnchanged();
        }});
        System.out.println("RESULT passed="+passed+" failed="+failed);
        if (failed>0) System.exit(1);
    }
}