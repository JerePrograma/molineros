package ar.com.ospim.autorizaciones.action;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.apache.struts.action.ActionForm;
import org.apache.struts.action.ActionMapping;

import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.struts.JSONAction;
import com.liferay.portal.model.User;
import com.liferay.portal.util.PortalUtil;

import ar.com.ospim.autorizaciones.beans.Nomenclador;
import ar.com.ospim.autorizaciones.beans.PrestacionesReclamo;
import ar.com.ospim.autorizaciones.services.NomencladorServiceUtil;
import ar.com.ospim.autorizaciones.services.WebKeysAutorizaciones;
import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.helper.ReclamoPrestacionalCompraPrecargaHelper;
import ar.com.ospim.farmacia.beans.Medicamento;
import ar.com.ospim.farmacia.services.BusquedaMedicamentoServiceUtil;
import ar.com.ospim.liquidaciones.beans.Prestador;
import ar.com.ospim.liquidaciones.services.PrestadorServiceUtil;
import ar.com.ospim.util.DateUtils;

public class ValidarReclamo extends JSONAction  {
	private static Log _log = LogFactoryUtil.getLog(ValidarReclamo.class);


	public String getJSON(ActionMapping arg0, ActionForm arg1,
			HttpServletRequest req, HttpServletResponse arg3) throws Exception {
		
	
	    String resultado = "{}";
		String codError = "0";
	
		_log.debug("ValidarReclamo ");
		
		String tipoPedido = ParamUtil.getString(req, "tipopedido");
		int tipoNomnecladorPrestacion= ParamUtil.getInteger(req, "tiponomnecladorprestacion");


		
		PrestacionesReclamo prestacionFromRequest = getPrestacionesReclamosFromRequest(req);
		
		boolean fechaPrestacion =  DateUtils.esMayor(prestacionFromRequest.getFechaPrestacion(),new Date());
		boolean fechaComprobante =  DateUtils.esMayor(prestacionFromRequest.getComprobanteFecha(), new Date());
		boolean fechaBaja =false;
		
		boolean fechaPrestacionMayorFechaEmision = DateUtils.esMayor(DateUtils.getMismoDia_00_00hs(prestacionFromRequest.getFechaPrestacion()),
			    DateUtils.getMismoDia_00_00hs(prestacionFromRequest.getComprobanteFecha()));
		
		if(prestacionFromRequest.getBajaFecha()!=null) {
		  fechaBaja=DateUtils.esMayor( DateUtils.getMismoDia_00_00hs(prestacionFromRequest.getFechaPrestacion()), DateUtils.getMismoDia_00_00hs(prestacionFromRequest.getBajaFecha())); 
		}
		
		if (fechaPrestacion == true){
			codError = "1";
		}
	
		if (fechaComprobante == true){
			codError = "2";
		}
		
		if (fechaPrestacionMayorFechaEmision == true){
		    codError = "7";
		}
		
		if (!"REINTEGRO".equalsIgnoreCase(tipoPedido)){
			List<Prestador> lp = PrestadorServiceUtil.getPrestadores(0, prestacionFromRequest.getComprobanteCUIT() ,null, false);
			if(lp==null || lp.size()==0){
				codError = "3";//No existe prestador
			}	
		}
		
        if ("compras".equalsIgnoreCase(ParamUtil.getString(req, "origen")) && req.getParameter("idRegistro") != null) {
            if ("0".equals(codError)) {
                try {
                    HttpSession session = req.getSession();
                    synchronized (session) {
                        User usuario = PortalUtil.getUser(req);
                        ReclamoPrestacionalCompraPrecargaHelper.validarContextoEditor(session,
                                ParamUtil.getString(req, WebKeysCompras.PARAM_RECLAMO_PRESTACIONAL_NONCE),
                                "compras", usuario != null ? usuario.getScreenName() : "",
                                ParamUtil.getInteger(req, "id_reclamosel"));
                        List<PrestacionesReclamo> filas = (List<PrestacionesReclamo>) session.getAttribute(
                                WebKeysAutorizaciones.LISTADO_PRESTACIONES_RECLAMOS_EN_SESION);
                        PrestacionesReclamo clave = new PrestacionesReclamo();
                        clave.setIdRegistro(ParamUtil.getInteger(req, "idRegistro"));
                        int posicion = filas != null ? filas.indexOf(clave) : -1;
                        if (posicion < 0) {
                            throw new Exception("La prestacion en edicion ya no esta vigente.");
                        }
                        PrestacionesReclamo fila = filas.get(posicion);
                        ReclamoPrestacionalCompraPrecargaHelper.resolverNomencladorEdicion(session, fila,
                                ParamUtil.getInteger(req, "tipoNomenclador_edit"), ParamUtil.getString(req, "prestacion"),
                                ParamUtil.getInteger(req, "id_prestacion_nomenclador_edit"),
                                ParamUtil.getInteger(req, "nom_seleccionado_edit"), ParamUtil.getInteger(req, "id_medicamento_edit"));
                    }
                } catch (Exception error) {
                    _log.error("No se pudo validar la prestacion del borrador de Compras.", error);
                    codError = "8";
                }
            }
        } else if (prestacionFromRequest.getTipoPrestacion()==1){
			List<Nomenclador> nomencladores = NomencladorServiceUtil.getListaNomenclador(tipoNomnecladorPrestacion,"",0, prestacionFromRequest.getCodigoPrestacion(),false,"");
			if(nomencladores==null || nomencladores.size()==0){
				codError = "4";//No existe Prestación
			}	
		}else{
			List<Medicamento> medicamentos  = BusquedaMedicamentoServiceUtil.getBusquedaMedicamentos(Integer.parseInt(prestacionFromRequest.getCodigoPrestacion()), null);
			if(medicamentos==null || medicamentos.size()==0){
				codError = "5";//No existe medicamento
			}	
		}
		
		if (fechaBaja == true){
			codError = "6";
		}
		
		return  resultado = "{ \"codError\" : \"" 
								    + codError 
							        + "\" }";
		  
	}
	
	
    static String validarComprobanteCompartidoCompras(String tipo, String letra, String sucursal, String numero,
            String cuit, String sucursalEmisor, List<PrestacionesReclamo> prestaciones, PrestacionesReclamo origen,
            Date fechaPrestacion, Date emision) {
        boolean admiteDatosVacios = "OTR".equals(tipo) || "AUT".equals(tipo);
        if (!admiteDatosVacios && !"FCP".equals(tipo) && !"RCB".equals(tipo)) {
            return "Seleccione un tipo de comprobante válido.";
        }
        if (!admiteDatosVacios && (letra == null || letra.trim().length() == 0)) {
            return "Debe ingresar la letra del comprobante.";
        }
        if (!numeroComprobanteValido(sucursal, admiteDatosVacios)) {
            return "La sucursal del comprobante no es válida.";
        }
        if (!numeroComprobanteValido(numero, admiteDatosVacios)) {
            return "El número del comprobante no es válido.";
        }
        if (cuit == null || !cuit.matches("[0-9]{11}|[0-9]{2}-[0-9]{8}-[0-9]")) {
            return "El CUIT del emisor debe tener 11 dígitos.";
        }
        if (sucursalEmisor == null || sucursalEmisor.trim().length() == 0) {
            return "Debe ingresar la sucursal del emisor del comprobante.";
        }
        return validarFechaEmisionCompras(prestaciones, origen, fechaPrestacion, emision);
    }

    private static boolean numeroComprobanteValido(String valor, boolean opcional) {
        if (valor == null || valor.length() == 0) {
            return opcional;
        }
        return valor.matches("[0-9]+") && (opcional || !valor.matches("0+"));
    }

    public static String validarFechaEmisionCompras(
            List<PrestacionesReclamo> prestaciones, PrestacionesReclamo origen,
            Date fechaPrestacionOrigen, Date fechaEmision) {
        if (fechaEmision == null) {
            return "No se puede copiar la Fecha de Emision: la fecha no esta informada.";
        }
        if (DateUtils.esMayor(fechaEmision, new Date())) {
            return "No se puede copiar la Fecha de Emision: la fecha es posterior a hoy.";
        }
        for (PrestacionesReclamo prestacion : prestaciones) {
            if (!PrestacionesReclamo.ESTADOS.BAJA.equals(prestacion.getEstado())) {
                Date fechaPrestacion = prestacion == origen
                        ? fechaPrestacionOrigen : prestacion.getFechaPrestacion();
                if (fechaPrestacion == null) {
                    return "No se puede copiar la Fecha de Emision: falta la fecha de prestacion de la fila "
                            + prestacion.getIdRegistro() + ".";
                }
                if (DateUtils.esMayor(DateUtils.getMismoDia_00_00hs(fechaPrestacion),
                        DateUtils.getMismoDia_00_00hs(fechaEmision))) {
                    return "No se puede copiar la Fecha de Emision: es anterior a la fecha de prestacion de la fila "
                            + prestacion.getIdRegistro() + ".";
                }
            }
        }
        return null;
    }

	public PrestacionesReclamo getPrestacionesReclamosFromRequest(HttpServletRequest req) {


		int cpbteDia = ParamUtil.getInteger(req, "cpbte_dia");
		int cpbteMes = ParamUtil.getInteger(req, "cpbte_mes");
		int cpbteAnio = ParamUtil.getInteger(req, "cpbte_anio");
	
		int fechaPrestacionDia = ParamUtil.getInteger(req, "fecha_prestacion_dia");
		int fechaPrestacionMes = ParamUtil.getInteger(req, "fecha_prestacion_mes");
		int fechaPrestacionAnio = ParamUtil.getInteger(req, "fecha_prestacion_anio");
	
		String cpbteCuit = ParamUtil.getString(req, "cpbteCuit");
		
		Calendar cpbteFecha = Calendar.getInstance();
		try {
		  cpbteFecha.set(cpbteAnio, cpbteMes, cpbteDia);
		}catch( Exception e) {		
			cpbteFecha=null;
		}
		
		
		Calendar fechaPrestacion = Calendar.getInstance();
		try {
			fechaPrestacion.set(fechaPrestacionAnio, fechaPrestacionMes, fechaPrestacionDia);
		}catch( Exception e) {
			fechaPrestacion=null;	
		}
	
		int  tipoNomenclador= ParamUtil.getInteger(req, "tiponomenclador");
		String prestacion= ParamUtil.getString(req, "prestacion");
		String troquel = ParamUtil.getString(req, "troquel","0");
		
		
		PrestacionesReclamo prestacionreclamo = new PrestacionesReclamo();
		
		
		prestacionreclamo.setFechaPrestacion(fechaPrestacion.getTime());
		prestacionreclamo.setComprobanteFecha(cpbteFecha.getTime());
		prestacionreclamo.setComprobanteCUIT(cpbteCuit);  
		prestacionreclamo.setTipoPrestacion(tipoNomenclador);
		if (tipoNomenclador==1){
			prestacionreclamo.setCodigoPrestacion(prestacion);
		}else{
			prestacionreclamo.setCodigoPrestacion(troquel);
		}
		
		
        String baja = ParamUtil.getString(req, "baja");
		
		SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy");
		Date bajaFecha = new Date();
		try {
		  bajaFecha= sdf.parse(baja);
		}catch(Exception e) {
			bajaFecha=null;
		}
		prestacionreclamo.setBajaFecha(bajaFecha);
		
		return prestacionreclamo;
	}

	
	
	
}