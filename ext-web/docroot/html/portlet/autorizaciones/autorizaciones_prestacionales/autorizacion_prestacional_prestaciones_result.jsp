<%@ include file="/html/portlet/autorizaciones/init.jsp" %>
<%@ page import="java.text.DecimalFormat" %>
<%@ page import="java.text.NumberFormat" %>
<%@ taglib uri="http://java.sun.com/portlet_2_0" prefix="portlet"%>
<portlet:defineObjects/>
			<%
			
			AutorizacionPrestacional tratamiento = 
					(AutorizacionPrestacional)session.getAttribute(WebKeysAutorizaciones.AUTORIZACION_PRESTACIONAL_EN_EDICION);
			
		    List<AutorizacionPrestacionalPrestacion>  detalles= new ArrayList<AutorizacionPrestacionalPrestacion>();
	        if(tratamiento != null && tratamiento.getPrestaciones()!=null && tratamiento.getPrestaciones().size()>0 ){
	        	detalles=tratamiento.getPrestaciones();
	        }
	        
			String esEditableStr = ParamUtil.getString(request, "esEdicion");
			if (esEditableStr == null || esEditableStr.equals("false")){
				esEditableStr ="false";
			}
			boolean esEdicion = Boolean.parseBoolean(esEditableStr);
		

			PortletURL portletURLTercerizadora = renderResponse.createRenderURL();
	 		List<String> headerNamesTercerizadora = new ArrayList<String>();
//	 		headerNamesTercerizadora.add("Id ");
	 		headerNamesTercerizadora.add("Código ");
	 		headerNamesTercerizadora.add("Descripción");
	 		headerNamesTercerizadora.add("Cantidad");
	 		headerNamesTercerizadora.add("Importe");
	 		headerNamesTercerizadora.add("Total");
	 		headerNamesTercerizadora.add("Cantidad Viajes(Mes)");
	 		headerNamesTercerizadora.add("Cantidad Km.(Día)");
	 		headerNamesTercerizadora.add("Cantidad Km.(Mes)");
	 		headerNamesTercerizadora.add("Importe Km.(Unit)");
	 		headerNamesTercerizadora.add("Hs. Espera(Día)");
	 		headerNamesTercerizadora.add("Hs. espera(Mes)");
	 		headerNamesTercerizadora.add("Importe Hora(Unit)");
	 		
			if( esEdicion) { 
				headerNamesTercerizadora.add("Borrar");
			}else{
				headerNamesTercerizadora.add("");
			}
			SearchContainer searchContainer= new SearchContainer(renderRequest, null, null,
			SearchContainer.DEFAULT_CUR_PARAM,SearchContainer.DEFAULT_DELTA, portletURLTercerizadora, headerNamesTercerizadora,
			LanguageUtil.get(pageContext, "no-prestaciones-were-found"));
		
			NumberFormat format2D = new DecimalFormat("#0.00");
			NumberFormat format0D = new DecimalFormat("#0");
			
			if(null!=detalles){
 				List resultRowsInspector = searchContainer.getResultRows();
 			 	for (int i = 0; i < detalles.size(); i++) {
 			 		AutorizacionPrestacionalPrestacion detalle = detalles.get(i);
	 					ResultRow row = new ResultRow(detalle, detalle.getPrestacion().getId_prestacion() , i);
//	 					row.addText(detalle.getNomenclador().getId_prestacion_string() );
	 					row.addText(detalle.getPrestacion().getCodigo() );
	 					row.addText(detalle.getPrestacion().getDescripcion() );
	 					row.addText(format0D.format(detalle.getCantidad()));
	 					row.addText(format2D.format(detalle.getImporte()));
	 					row.addText(format2D.format(detalle.getImporte().multiply(detalle.getCantidad())));
	 					row.addText(format0D.format(detalle.getViajesAlMes()));
	 					row.addText(format2D.format(detalle.getKmAlDia()));
	 					row.addText(format2D.format(detalle.getKmAlMes()));
	 					row.addText(format2D.format(detalle.getKmImporte()));
	 					row.addText(format2D.format(detalle.getHsEsperaDia()));
	 					row.addText(format2D.format(detalle.getHsEsperaMes()));
	 					row.addText(format2D.format(detalle.getHsImporte()));
	 					if ( esEdicion ){
	 						
	 						StringBuilder sb= new StringBuilder();
		 					sb.append("<img alt=\"<liferay-ui:message key='eliminar'/>\" src=\"");
		 					sb.append(themeDisplay.getPathThemeImages());
		 					sb.append("/common/delete.png\" onClick=\"javascript:borrarPrestacion('");
		 					sb.append(detalle.getPrestacion().getId_prestacion());
		 					sb.append("');\" />");
		 					row.addText(sb.toString());
		 					
	 			 		} else{
	 			 			row.addText("");
	 			 		}
	 					resultRowsInspector.add(row);
 			 		}
	 		}
 		%>
 		
	<liferay-ui:error exception="<%= Exception.class %>" message="error-al-grabar" />
	
	<liferay-ui:search-iterator paginate="false"  searchContainer="<%=searchContainer%>" />
	
		
		