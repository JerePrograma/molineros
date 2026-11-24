<%@ page pageEncoding="ISO-8859-1" %>
<%@ include file="/html/portlet/init.jsp" %>
<%@ page import="ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrden" %>
<%
ResultRow fila = (ResultRow) request.getAttribute(WebKeys.SEARCH_CONTAINER_RESULT_ROW);
RequerimientoCompraOrden orden = (RequerimientoCompraOrden) fila.getObject();
LiferayPortletURL accionURL = (LiferayPortletURL) renderResponse.createRenderURL();
accionURL.setEscapeXml(false);
accionURL.setWindowState(LiferayWindowState.MAXIMIZED);
accionURL.setParameter("struts_action", "/compras/orden_compra");
accionURL.setParameter("origen_ordenes", "1");
accionURL.setParameter("id_requerimiento_compra", String.valueOf(orden.getIdRequerimientoCompra()));
accionURL.setParameter("id_orden_compra", String.valueOf(orden.getIdOrdenCompra()));
accionURL.setParameter("accion_orden", "editar");
String editarURL = HtmlUtil.escape(accionURL.toString());
accionURL.setWindowState(LiferayWindowState.EXCLUSIVE);
accionURL.setParameter("accion_orden", "confirmar_baja");
String eliminarURL = "javascript:" + renderResponse.getNamespace()
        + "confirmarBajaOrden(" + orden.getIdOrdenCompra() + ");";
%>
<div id="<portlet:namespace />accionesOrden<%= orden.getIdOrdenCompra() %>"
     data-confirmacion="<%= HtmlUtil.escape(accionURL.toString()) %>">
    <liferay-ui:icon-menu message="Acciones">
        <liferay-ui:icon image="edit" message="Editar" url="<%= editarURL %>" />
        <liferay-ui:icon image="delete" message="Eliminar" url="<%= eliminarURL %>" />
    </liferay-ui:icon-menu>
</div>
