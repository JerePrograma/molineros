<%@ include file="/html/portlet/compras/init.jsp" %>
<% boolean rectificacionPopup = ar.com.ospim.compras.requerimientos.action.RectificacionCompraPopup.esPopup(renderRequest);
request.setAttribute("compras.rectificacion.operacion", "RP"); %>
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_rectificacion_cabecera.jspf" %>
<% String errorVinculoPopup = (String)renderRequest.getAttribute(WebKeysCompras.ERROR_PARA_ALERT);
if (errorVinculoPopup != null) { %><div class="portlet-msg-error"><%= HtmlUtil.escape(errorVinculoPopup) %></div><% } %>
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_vinculo_rp.jspf" %>
<div class="compras-rectificacion-botones"><input type="button" class="compras-rectificacion-cerrar" value="Cerrar" /></div>
</div>
