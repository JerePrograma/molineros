<%@ page import="com.liferay.portal.kernel.servlet.SessionErrors" %>
<%@ include file="/html/portlet/prestadores/init.jsp"%>
<portlet:defineObjects />
<liferay-theme:defineObjects />
<%
Prestador prestador = (Prestador)request.getSession().getAttribute(WebKeysLiquidaciones.PRESTADOR_EN_EDICION);

String cmd = (String) request.getAttribute(Constants.CMD);

Integer idPrestAux = prestador!=null?prestador.getId_prestador():0;

String tabValue = ParamUtil.getString(request, "tab", null); // "datos"

if(tabValue == null || StringUtils.checkEmpty(tabValue)){
	/* tabValue = (String) request.getSession().getAttribute("tab"); */
	tabValue = (String) request.getAttribute("tab");
}
if(tabValue == null || StringUtils.checkEmpty(tabValue)){
	tabValue = "datos";
}

if (SessionErrors.contains(renderRequest, "error-prestador-orden-compra")) {
	tabValue = "lugar_atencion";
}

String tabNames="Datos,plan-prest,lugar-at," ;
String tabValues="datos,plan_prest,lugar_atencion" ;

PortletURL portletURL = renderResponse.createRenderURL();
portletURL.setWindowState(LiferayWindowState.MAXIMIZED);
portletURL.setParameter("struts_action", "/prestadores/editar_prestadores_entry");
portletURL.setParameter("tabs1", tabValue);
portletURL.setParameter("cmd", cmd);
portletURL.setParameter("prestador_id", String.valueOf(idPrestAux));


%>

<liferay-ui:error key="error-prestador" message="falta-prestador" />
<liferay-ui:error key="error-prestador-existente" message="prestador-existente" />
<liferay-ui:error key="error-prestador-existente-con-fecha-baja" message="prestador-existente-con-fecha-baja" />
<liferay-ui:error key="error-prestador-profesion" message="falta-prestador-profesion" />
<liferay-ui:error key="error-prestador-matricula-nacional" message="falta-prestador-matricula-nacional" />
<liferay-ui:error key="error-prestador-matricula" message="falta-prestador-matricula" />
<liferay-ui:error key="error-prestador-lugar-at" message="falta-prestador-domicilio" />
<liferay-ui:error key="error-prestador-telefono" message="falta-prestador-telefono" />	
<liferay-ui:error key="error-prestador-contacto" message="falta-prestador-contactoe" />	
<liferay-ui:error key="error-prestador-contacto-facturacion" message="falta-contacto-facturacion" />
<liferay-ui:error key="error-prestador-cbu" message="falta-prestador-cbu" />	
<liferay-ui:error key="error-prestador-orden-compra" message="Para solicitar cotizaciones, cargue un correo de tipo ORDEN DE COMPRA en Contactos electrónicos de un lugar de atención vigente." />
<liferay-ui:error key="error-prestador-contacto-email" message="falta-prestador-contacto-email"/>

<portlet:renderURL windowState="<%= WindowState.MAXIMIZED.toString() %>" var="volver">
			<portlet:param name="struts_action" value="/prestadores/prestadores" />
</portlet:renderURL>
<p><a href="<%= volver %>">Volver</a>
	
<liferay-ui-custom:tabs
	names="<%=tabNames%>"
	tabsValues="<%=tabValues%>"
	value="<%=tabValue%>" 
	url="<%= portletURL.toString() %>"
	param="tab" />	
		
<c:choose>
	<c:when test='<%= tabValue.equals("datos") %>'>
		<liferay-util:include page="/html/portlet/prestadores/view_prestador.jsp"/>
	</c:when>
	<c:when test='<%= tabValue.equals("lugar_atencion") %>'>
		<liferay-util:include page="/html/portlet/prestadores/prestador_lugar_atencion.jsp"/>
	</c:when>
	<c:when test='<%= tabValue.equals("plan_prest") %>'>
		<liferay-util:include page="/html/portlet/prestadores/prestador_plan.jsp"/>
	</c:when>
</c:choose>
