<%@ include file="/html/portlet/afiliados/init.jsp" %>
<portlet:defineObjects/>
 	<c:choose>
		<c:when test='<%= SessionMessages.contains(renderRequest, "request_processed") %>'>			
			<liferay-ui:success key="request_processed" message="grabar-exitoso" />
		</c:when>
	</c:choose>
	<liferay-ui:error exception="<%= Exception.class %>" message="error-al-grabar" />
	
	<liferay-ui:error
    	key="afiliado-vigente-en-otro-grupo"
    	message="El afiliado se encuentra vigente en otro grupo familiar a la fecha de reincorporacion seleccionada." />

	<liferay-ui:error
	    key="fecha-reincorporacion-invalida"
	    message="Debe ingresar una fecha de reincorporacion valida." />