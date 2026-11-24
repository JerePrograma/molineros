package ar.com.ospim.autorizaciones.action;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

import javax.portlet.PortletConfig;
import javax.portlet.RenderRequest;
import javax.portlet.RenderResponse;
import javax.servlet.http.HttpSession;

import org.apache.struts.action.ActionForm;
import org.apache.struts.action.ActionForward;
import org.apache.struts.action.ActionMapping;

import com.liferay.portal.kernel.servlet.SessionErrors;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.Constants;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.struts.PortletAction;
import com.liferay.portal.util.PortalUtil;

import ar.com.ospim.autorizaciones.beans.Nomenclador;
import ar.com.ospim.autorizaciones.beans.PrestacionesReclamo;
import ar.com.ospim.autorizaciones.services.NomencladorServiceUtil;
import ar.com.ospim.autorizaciones.services.WebKeysAutorizaciones;
import ar.com.ospim.compras.requerimientos.helper.ReclamoPrestacionalCompraPrecargaHelper;
import ar.com.ospim.global.beans.Empresa;
import ar.com.ospim.global.services.EmpresaServiceUtil;
import ar.com.ospim.util.StringUtils;


public class EditarPrestacionReclamoAction  extends PortletAction {
	private static Log _log = LogFactoryUtil.getLog(EditarPrestacionReclamoAction .class);

	public ActionForward render(
			ActionMapping mapping, ActionForm form, PortletConfig portletConfig,
			RenderRequest renderRequest, RenderResponse renderResponse)
		throws Exception {		
		HttpSession session = (HttpSession) PortalUtil.getHttpServletRequest(renderRequest).getSession();
        synchronized (session) {
            boolean altaCompras = ReclamosBaseAction.validarContextoEditorCompras(renderRequest) != null;

		String cmdSeccional = ParamUtil.getString(renderRequest, Constants.ACTION, null);

		
		
		String frecuencia = ParamUtil.getString(renderRequest, "frecuencia");
		double importe  = ReclamosBaseAction.getImportePrestacionFromRequest(renderRequest, "importe");
		double cantidad = ReclamosBaseAction.getImportePrestacionFromRequest(renderRequest, "cantidad");
		double cargoOspim = ReclamosBaseAction.getImportePrestacionFromRequest(renderRequest, "cargoospim");
		double cargoPs = ReclamosBaseAction.getImportePrestacionFromRequest(renderRequest, "cargops");
		double cargoImesa = ReclamosBaseAction.getImportePrestacionFromRequest(renderRequest, "cargoimesa");
		double reconocidoSSS = ReclamosBaseAction.getImportePrestacionFromRequest(renderRequest, "reconocidoSSS");
		String prestacion= ParamUtil.getString(renderRequest, "prestacion");
		String observaciones= ParamUtil.getString(renderRequest, "observaciones");		
		int idPrestacion= ParamUtil.getInteger(renderRequest, "idprestacion");
		int idRegistro= ParamUtil.getInteger(renderRequest, "idRegistro");
		int tipoEdicion= ParamUtil.getInteger(renderRequest, "tipoEdicion");
		boolean GrabaEdicion= ParamUtil.getBoolean(renderRequest, "grabaedicion");
		int estadoAprobaRechazado = ParamUtil.getInteger(renderRequest, "estadoAprobacion"); // 1 editado 2 autorizado 3 rechazado 
        boolean edicionCompras = altaCompras && GrabaEdicion && estadoAprobaRechazado == 0;
        String decisionComprobante = renderRequest.getParameter("aplicarComprobanteCompras");
        boolean respuestaComprobante = edicionCompras && decisionComprobante != null;
        boolean aplicarComprobanteCompras = respuestaComprobante && "true".equals(decisionComprobante);
        if (respuestaComprobante) {
            renderRequest.setAttribute("idRegistroEdicionComprobanteCompras", Integer.valueOf(idRegistro));
        }
		boolean recuperableSur= false; //ParamUtil.getBoolean(renderRequest, "recuperableSur");		
		
		String recuperableSurAux =   ParamUtil.getString(renderRequest, "recuperableSur","0");	
		
		String idTercerizadora = ParamUtil.getString(renderRequest, "id_tercerizadora", "");

		if (StringUtils.checkEmpty(idTercerizadora)
		        || "null".equalsIgnoreCase(idTercerizadora)
		        || "undefined".equalsIgnoreCase(idTercerizadora)) {
			idTercerizadora = null;
		}
		
		/*
		if ("1".equals(recuperableSurAux) || "3".equals(recuperableSurAux)){
			recuperableSur =  true;
		}else if ("2".equals(recuperableSurAux)){
			recuperableSur =  false;
		}
		*/
		
		Integer recuperable =0;
		try {
			recuperable=recuperableSurAux!=null && !"".equals(recuperableSurAux) ? Integer.parseInt(recuperableSurAux):0;
		}catch(Exception e) {}
		
		String codigoPrestacion= ParamUtil.getString(renderRequest, "codigoPrestacion");
		
		//double importeFC  = ReclamosBaseAction.getImportePrestacionFromRequest(renderRequest, "importeFC");
		
		String cpteTipo= ParamUtil.getString(renderRequest, "cpbte_tipo");
		String cpteNro= ParamUtil.getString(renderRequest, "cpbte_nro");
		Double cpbteCantidad  = ReclamosBaseAction.getImportePrestacionFromRequest(renderRequest, "cpbte_cantidad");
		Double cpbteImporte= ReclamosBaseAction.getImportePrestacionFromRequest(renderRequest, "cpbte_importe");
		Double cpbteTotal  = ReclamosBaseAction.getImportePrestacionFromRequest(renderRequest, "importeFC");
		String cpteCUIT= ParamUtil.getString(renderRequest, "cpbte_cuit");
		String cpteCUITSucursal= ParamUtil.getString(renderRequest, "cpbte_cuit_sucursal");
		String cpteSucursal= ParamUtil.getString(renderRequest, "cpbte_sucursal");
		
		int idMedicamentoEdit = ParamUtil.getInteger(renderRequest, "id_medicamento_edit");
		String nombreMedicamentoEdit = ParamUtil.getString(renderRequest, "nombre_medicamento_edit");

		

		String codigoSeguimientoFiltroEdit= ParamUtil.getString(renderRequest, "codigoSeguimiento_filtro_edit");
		String descripcionSeguimientoFiltroEdit= ParamUtil.getString(renderRequest, "descripcionSeguimiento_filtro_edit");
		int nomSeleccionadoEdit= ParamUtil.getInteger(renderRequest, "nom_seleccionado_edit",0);
		int tipoNomencladorEdit= ParamUtil.getInteger(renderRequest, "tipoNomenclador_edit",0);

		String cpbteLetra = ParamUtil.getString(renderRequest, "cpbte_letra");


		int  idPrestacionNomenclador = 0;
		
		if (!altaCompras && nomSeleccionadoEdit==1){
			// buscar id de la prestacion
			idPrestacionNomenclador=0;
			List<Nomenclador> nomencladores = NomencladorServiceUtil.getListaNomenclador(tipoNomencladorEdit,"",0, codigoSeguimientoFiltroEdit,false,"");
			   for(Nomenclador nom:nomencladores){			   				   
				   if(codigoSeguimientoFiltroEdit.equals(nom.getCodigo())  ){
					   idPrestacionNomenclador= nom.getId_prestacion();
				   }   
			   }
            if ( idPrestacionNomenclador==0){
            	_log.debug("Error en la busqueda de id prestacion : ");
            }     
		}    
            
        Date cpbteFecha = leerFechaEdicion(renderRequest, "cpbte_", aplicarComprobanteCompras);
        Date fechaPrestacion = leerFechaEdicion(renderRequest, "fecha_prestacion_", aplicarComprobanteCompras);

		renderRequest.setAttribute("tipoEdicion", tipoEdicion);
		
		if ( WebKeysAutorizaciones.RECLAMO_PRESTACIONAL_SECCIONAL.equals(cmdSeccional)){
			renderRequest.setAttribute("ocultar", "S");
		}

		
		PrestacionesReclamo presta  = new PrestacionesReclamo();
		presta.setIdRegistro(idRegistro);  				
		_log.debug("Editando prestacion id: " + idRegistro);		
	    presta.setCodigoPrestacion(codigoPrestacion);	    
		List<PrestacionesReclamo> listaPrestacionesReclamo = (ArrayList<PrestacionesReclamo>) session.getAttribute(WebKeysAutorizaciones.LISTADO_PRESTACIONES_RECLAMOS_EN_SESION );
		try {			
		
		int pos = listaPrestacionesReclamo.indexOf(presta);  
		
//		obtiene la instancia en memoria 
 	     presta= listaPrestacionesReclamo.get(pos);
		 if  (GrabaEdicion) {    
             if (altaCompras) {
                 try {
                     Nomenclador canonicoCompra = ReclamoPrestacionalCompraPrecargaHelper.resolverNomencladorEdicion(
                             session, presta, tipoNomencladorEdit,
                             codigoSeguimientoFiltroEdit, ParamUtil.getInteger(renderRequest, "id_prestacion_nomenclador_edit"),
                             nomSeleccionadoEdit, idMedicamentoEdit);
                     if (canonicoCompra != null) {
                         idPrestacionNomenclador = canonicoCompra.getId_prestacion();
                         codigoSeguimientoFiltroEdit = canonicoCompra.getCodigo();
                         descripcionSeguimientoFiltroEdit = canonicoCompra.getDescripcion();
                     } else {
                         // La edicion de importes conserva la referencia historica de la fila.
                         idMedicamentoEdit = presta.getId_medicamento();
                         nombreMedicamentoEdit = presta.getDescripcion();
                         codigoSeguimientoFiltroEdit = presta.getCodigoPrestacion();
                         descripcionSeguimientoFiltroEdit = presta.getDescripcion();
                     }
                 } catch (Exception errorSeleccionCompra) {
                     _log.error("No se pudo validar la referencia de origen de Compras.", errorSeleccionCompra);
                     if (respuestaComprobante) {
                         renderRequest.setAttribute("edicionComprobanteComprasConfirmada", Boolean.FALSE);
                     }
                     SessionErrors.add(renderRequest, "error-seleccion-compras");
                     renderRequest.setAttribute("msgErrorSeleccionCompras",
                             "No se pudo validar la prestacion contra el detalle de origen vigente. Vuelva al requerimiento y reintente.");
                     return mapping.findForward(WebKeysAutorizaciones.RECLAMO_PRESTACIONAL_SECCIONAL.equals(cmdSeccional)
                             ? "portlet.autorizaciones.reclamosprestacionales.prestacion_reclamo_seccional"
                             : "portlet.autorizaciones.reclamosprestacionales.prestacion_reclamo");
                 }
             }
             boolean consentimientoOTR = ParamUtil.getBoolean(renderRequest, "aplicarComprobanteOTR");
             boolean aplicarComprobanteOTR = !altaCompras && consentimientoOTR && estadoAprobaRechazado == 0
                     && "OTR".equals(presta.getComprobanteTipo())
                     && !PrestacionesReclamo.ESTADOS.BAJA.equals(presta.getEstado())
                     && ("FCP".equals(cpteTipo) || "RCB".equals(cpteTipo) || "AUT".equals(cpteTipo));
             if (edicionCompras) {
                 String error = null;
                 if (PrestacionesReclamo.ESTADOS.BAJA.equals(presta.getEstado())) {
                     error = "La prestación editada está de baja.";
                 } else if (decisionComprobante == null && (consentimientoOTR
                         || ParamUtil.getBoolean(renderRequest, "aplicarNumeroCompras")
                         || ParamUtil.getBoolean(renderRequest, "aplicarFechaCompras"))) {
                     error = "Vuelva a abrir la edición para confirmar los datos del comprobante en conjunto.";
                 } else if (respuestaComprobante && !aplicarComprobanteCompras && !"false".equals(decisionComprobante)) {
                     error = "La confirmación de los datos del comprobante no es válida.";
                 } else if (aplicarComprobanteCompras) {
                     error = ValidarReclamo.validarComprobanteCompartidoCompras(cpteTipo, cpbteLetra,
                             cpteSucursal, cpteNro, cpteCUIT, cpteCUITSucursal,
                             listaPrestacionesReclamo, presta, fechaPrestacion, cpbteFecha);
                 }
                 if (error != null) {
                     renderRequest.setAttribute("edicionComprobanteComprasConfirmada", Boolean.FALSE);
                     SessionErrors.add(renderRequest, "error-fecha-comprobante-compras");
                     renderRequest.setAttribute("msgErrorFechaComprobanteCompras", error);
                     return mapping.findForward(WebKeysAutorizaciones.RECLAMO_PRESTACIONAL_SECCIONAL.equals(cmdSeccional)
                             ? "portlet.autorizaciones.reclamosprestacionales.prestacion_reclamo_seccional"
                             : "portlet.autorizaciones.reclamosprestacionales.prestacion_reclamo");
                 }
             }
			 if (estadoAprobaRechazado >1 && observaciones!=""){ // observacion de rechazo o autorizacion
				 presta.setObservacionesAutorizaRechaza(presta.getObservaciones() + " (OBSERVACION: "  +  observaciones + " )" ) ;
				 presta.setObservaciones(presta.getObservaciones() + " (OBSERVACION: "  +  observaciones + " )" ) ;
			 }else{
				 presta.setObservaciones(observaciones); 
			 } 
			    presta.setCantidad(cantidad);
			    presta.setImporte(importe);
			    
			    presta.setFrecuencia(frecuencia);		
			    presta.setCargo_ospim(cargoOspim);
			    presta.setReconocidoSSS(reconocidoSSS);
			    presta.setCargo_ps(cargoPs);
			    presta.setCargo_imesa(cargoImesa);
//			    presta.setRecuperableSur(recuperableSur);
			    if (!StringUtils.checkEmpty(idTercerizadora)
			            && !"null".equalsIgnoreCase(idTercerizadora)
			            && !"undefined".equalsIgnoreCase(idTercerizadora)) {
			        presta.setIdTercerizadora(idTercerizadora);
			    }
			    presta.setRecuperable(recuperable);
			    presta.setEstado(PrestacionesReclamo.ESTADOS.MODIF );
			    presta.setEstadoRechazoAprobado(!PrestacionesReclamo.ESTADOS.BAJA.equals(presta.getEstado()) ? estadoAprobaRechazado : 0);
			    presta.setIdRegistro(idRegistro);
			    presta.setComprobanteCantidad(cpbteCantidad);
			    presta.setComprobanteFecha(cpbteFecha);
			    presta.setComprobanteImporte(StringUtils.checkNotEmpty(cpbteImporte)?cpbteImporte:null);
			    presta.setComprobanteNro(StringUtils.checkNotEmpty(cpteNro)?cpteNro:null);
			    presta.setComprobanteTipo(StringUtils.checkNotEmpty(cpteTipo)?cpteTipo:null);
			    presta.setComprobanteTotal(StringUtils.checkNotEmpty(cpbteTotal)?cpbteTotal:null);
			    presta.setComprobanteSucursal(cpteSucursal);
			    presta.setComprobanteLetra(cpbteLetra);
                if (edicionCompras) {
                    asignarEmisorCompras(presta, cpteCUIT, cpteCUITSucursal, null);
                } else {
                    presta.setComprobanteCUIT(cpteCUIT);
                    presta.setComprobanteCUITSucursal(cpteCUITSucursal);
                }
			    presta.setFechaPrestacion(fechaPrestacion);
			    presta.setId_medicamento(idMedicamentoEdit);
			    presta.setId_prestacion(idPrestacionNomenclador); 
			    if (idMedicamentoEdit != 0){
			    	presta.setCodigoPrestacion(String.valueOf(idMedicamentoEdit));
			    	presta.setDescripcion(nombreMedicamentoEdit);			    	
			    }else{
			    	presta.setCodigoPrestacion(codigoSeguimientoFiltroEdit);
			    	presta.setDescripcion(descripcionSeguimientoFiltroEdit);	
			    }

                if (aplicarComprobanteCompras || aplicarComprobanteOTR) {
                    for (PrestacionesReclamo otra : listaPrestacionesReclamo) {
                        if (otra == presta || PrestacionesReclamo.ESTADOS.BAJA.equals(otra.getEstado())
                                || (aplicarComprobanteOTR && !"OTR".equals(otra.getComprobanteTipo()))) {
                            continue;
                        }
                        otra.setComprobanteTipo(presta.getComprobanteTipo());
                        otra.setComprobanteLetra(presta.getComprobanteLetra());
                        otra.setComprobanteSucursal(presta.getComprobanteSucursal());
                        otra.setComprobanteNro(presta.getComprobanteNro());
                        if (aplicarComprobanteCompras) {
                            otra.setComprobanteFecha(new Date(cpbteFecha.getTime()));
                            asignarEmisorCompras(otra, cpteCUIT, cpteCUITSucursal, presta.getComprobanteRazonSocial());
                        }
                        if (!PrestacionesReclamo.ESTADOS.NUEVO.equals(otra.getEstado())) {
                            otra.setEstado(PrestacionesReclamo.ESTADOS.MODIF);
                        }
                    }
                }

			    listaPrestacionesReclamo.remove(pos);
			    session.removeAttribute(WebKeysAutorizaciones.PRESTACION_EN_PROCESO_DE_EDICION   );
			    listaPrestacionesReclamo.add(presta);
			    session.setAttribute(WebKeysAutorizaciones.LISTADO_PRESTACIONES_RECLAMOS_EN_SESION, listaPrestacionesReclamo);
                if (respuestaComprobante) {
                    renderRequest.setAttribute("edicionComprobanteComprasConfirmada", Boolean.TRUE);
                }
			    
				if (WebKeysAutorizaciones.RECLAMO_PRESTACIONAL_SECCIONAL.equals(cmdSeccional)){
					return mapping.findForward("portlet.autorizaciones.reclamosprestacionales.prestacion_reclamo_seccional");	
				}else{					
					return mapping.findForward("portlet.autorizaciones.reclamosprestacionales.prestacion_reclamo");	
				}

         }else{       // pasa los datos de la instancia al JSP para su edicion

             completarRazonSocialComprobante(
                     presta
             );

             session.setAttribute(
                     WebKeysAutorizaciones
                             .PRESTACION_EN_PROCESO_DE_EDICION,
                     presta
             );
         }
			 
		    
		    
		}
		catch (Exception e) {
			_log.error("Editando prestacion", e);	
		}		
		return mapping.findForward("portlet.autorizaciones.reclamosprestacionales.edicion_prestacion_reclamo");
		
		
		                            
	        }
	}

    private static void asignarEmisorCompras(PrestacionesReclamo fila, String cuit, String sucursal, String razonSocial) {
        // Al reabrir el editor se consulta el padrón si falta el nombre para esta identidad.
        String cuitAnterior = fila.getComprobanteCUIT();
        boolean mismoEmisor = cuitAnterior != null && cuit.replace("-", "").equals(cuitAnterior.replace("-", ""))
                && sucursal.equals(fila.getComprobanteCUITSucursal());
        if (!mismoEmisor || StringUtils.checkNotEmpty(razonSocial)) {
            fila.setComprobanteRazonSocial(razonSocial);
        }
        fila.setComprobanteCUIT(cuit);
        fila.setComprobanteCUITSucursal(sucursal);
    }

    private static Date leerFechaEdicion(RenderRequest request, String prefijo, boolean estricta) {
        int anio = ParamUtil.getInteger(request, prefijo + "anio");
        int dia = ParamUtil.getInteger(request, prefijo + "dia");
        if (anio <= 0 || dia <= 0) {
            return null;
        }
        int mes = ParamUtil.getInteger(request, prefijo + "mes", estricta ? -1 : 0);
        Calendar fecha = Calendar.getInstance();
        fecha.setLenient(!estricta);
        fecha.set(anio, mes, dia);
        try {
            return fecha.getTime();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Completa la razón social desde el padrón únicamente cuando la
     * prestación todavía no la posee.
     *
     * Si Compras ya informó una razón social válida, se conserva.
     * Si el padrón no encuentra el CUIT, tampoco se borra el valor existente.
     */
    private void completarRazonSocialComprobante(
            PrestacionesReclamo prestacion) {

        if (prestacion == null
                || StringUtils.checkEmpty(
                prestacion.getComprobanteCUIT()
        )
                || StringUtils.checkNotEmpty(
                prestacion.getComprobanteRazonSocial()
        )) {

            return;
        }

        try {
            Empresa empresa =
                    EmpresaServiceUtil
                            .getEmpleadorCompleto(
                                    prestacion
                                            .getComprobanteCUIT(),
                                    prestacion
                                            .getComprobanteCUITSucursal()
                            );

            if (empresa != null
                    && StringUtils.checkNotEmpty(
                    empresa.getRazon_soc()
            )) {

                prestacion.setComprobanteRazonSocial(
                        empresa.getRazon_soc()
                );
            }

        } catch (Exception e) {
            /*
             * El padrón es un complemento. Su indisponibilidad no debe borrar
             * los datos recibidos desde Compras ni impedir abrir la edición.
             */
            _log.warn(
                    "No se pudo completar la razón social del comprobante "
                            + "desde el padrón. Se conserva el valor "
                            + "precargado en la prestación.",
                    e
            );
        }
    }
}

