<%-- Referencia: Liquidaciones/ordenes_pago/editar_orden_pago_ospim.jsp: cabecera readonly, fieldsets y acciones Guardar/Imprimir en una fila. --%>
<%
javax.portlet.PortletRequest peticionOC = (javax.portlet.PortletRequest) request.getAttribute("javax.portlet.request");
if (peticionOC != null && Boolean.TRUE.equals(peticionOC.getAttribute("ordenSoloContabilidad"))) {
    RequerimientoCompraOrdenSeguimiento ordenSeguimiento =
            (RequerimientoCompraOrdenSeguimiento) peticionOC.getAttribute("ordenSeguimiento");
    String errorContable = (String) peticionOC.getAttribute("ordenCompraError");
    int numeroContable = ParamUtil.getInteger(peticionOC, "id_orden_compra", 0);
    if (errorContable == null && ordenSeguimiento != null && ordenSeguimiento.getIdOrdenCompra() == numeroContable) {
        boolean ordenNueva = false;
%>
<div class="compras-respuesta-contable" data-estado="<%= ordenSeguimiento.isConsultaContableDisponible() ? "ok" : "parcial" %>" data-orden="<%= numeroContable %>"
     data-liquidaciones="<%= ordenCompraTexto(ordenSeguimiento.getLiquidacionesVisibles()) %>"
     data-pagos="<%= ordenCompraTexto(ordenSeguimiento.getOrdenesPagoVisibles()) %>">
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_orden_contabilidad.jsp" %>
</div>
<%  } else { %>
<div class="compras-respuesta-contable" data-estado="error" data-orden="<%= numeroContable %>"><%= ordenCompraTexto(
        errorContable == null ? "No se pudo confirmar la consulta de Liquidaciones." : errorContable) %></div>
<%  }
} else { %>
<%@ include file="/html/portlet/compras/init.jsp" %>
<%@ page import="ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrden" %>
<%@ page import="java.util.Map" %>
<%@ include file="/html/portlet/compras/requerimientos/partials/runtime/requerimiento_compra_runtime_javascript_helper_componente.jsp" %>
<%@ page import="ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrdenSeguimiento" %>
<%!
private String ordenCompraValor(Map<String, String> entrada, String campo, Object original) {
    String valor = entrada != null && entrada.containsKey(campo)
            ? entrada.get(campo) : (original == null ? "" : original.toString());
    return HtmlUtil.escape(valor == null ? "" : valor);
}
private String ordenCompraTexto(Object valor) {
    return HtmlUtil.escape(valor == null || valor.toString().trim().length() == 0
            ? "" : valor.toString());
}
private String ordenCompraImporte(java.math.BigDecimal valor) {
    if (valor == null) return "";
    java.text.NumberFormat formato = java.text.NumberFormat.getNumberInstance(new java.util.Locale("es", "AR"));
    formato.setMinimumFractionDigits(2);
    formato.setMaximumFractionDigits(2);
    return HtmlUtil.escape(formato.format(valor));
}
%>
<%
RequerimientoCompraOrden ordenCompra = (RequerimientoCompraOrden) renderRequest.getAttribute("ordenCompra");
String ordenError = (String) renderRequest.getAttribute("ordenCompraError");
boolean ordenEditable = Boolean.TRUE.equals(renderRequest.getAttribute("ordenCompraEditable"));
boolean ordenNueva = Boolean.TRUE.equals(renderRequest.getAttribute("ordenCompraPuedeCrear"));
boolean ordenContabilidadDiferida = !ordenNueva && Boolean.TRUE.equals(renderRequest.getAttribute("ordenContabilidadDiferida"));
boolean ordenPuedeActualizar = Boolean.TRUE.equals(renderRequest.getAttribute("ordenCompraPuedeActualizar"));
boolean ordenIncompleta = Boolean.TRUE.equals(renderRequest.getAttribute("ordenCompraRequiereDatos"));
Map<String, String> ordenEntrada = (Map<String, String>) renderRequest.getAttribute("ordenCompraEntrada");
RequerimientoCompraOrdenSeguimiento ordenSeguimiento =
        (RequerimientoCompraOrdenSeguimiento) renderRequest.getAttribute("ordenSeguimiento");
if (ordenSeguimiento == null) ordenSeguimiento = new RequerimientoCompraOrdenSeguimiento();
PortletURL ordenGuardarURL = renderResponse.createActionURL();
ordenGuardarURL.setWindowState(WindowState.MAXIMIZED);
ordenGuardarURL.setParameter("struts_action", "/compras/orden_compra");
PortletURL ordenVolverURL = renderResponse.createRenderURL();
ordenVolverURL.setWindowState(WindowState.MAXIMIZED);
ordenVolverURL.setParameter("struts_action", "/compras/ver_requerimiento");
ordenVolverURL.setParameter("id_requerimiento_compra", ParamUtil.getString(renderRequest, "id_requerimiento_compra"));
if (!ordenNueva) {
    ordenVolverURL.setParameter("struts_action", "/compras/view");
    ordenVolverURL.setParameter("tabs1", "orden-de-compra");
}
%>
<portlet:renderURL var="comprasActualizaDomicilioURL"
        windowState="<%= LiferayWindowState.EXCLUSIVE.toString() %>">
    <portlet:param name="struts_action" value="/compras/actualiza_domicilio" />
</portlet:renderURL>
<style type="text/css">
.compras-orden-cabecera {
    width: 100%;
    table-layout: fixed;
    margin-bottom: 12px;
    border: 1px solid #cfc8bd;
    border-top: 3px solid #877b73;
    background: #f2eee8;
}
.lfr-table.compras-orden-cabecera tr td { padding: 10px 12px; vertical-align: bottom; }
.compras-orden-cabecera label { display: block; margin: 0 0 4px; font-weight: bold; }
.compras-orden-cabecera input[type="text"] {
    box-sizing: border-box;
    width: 100%;
    max-width: 14em;
    padding: 4px 7px;
    font-size: 1.25em;
    font-weight: bold;
}
.compras-orden-cabecera .compras-orden-req { color: #854c10; background: #fff7df; }
.compras-orden-cabecera .compras-orden-rp { color: #265779; background: #eaf2f8; }
.compras-orden-panel { margin: 0 0 7px; padding: 5px 9px; }
.compras-orden-panel table { width: 100%; }
.compras-orden-proveedor input { width: 96%; }
.compras-orden-condiciones td { white-space: pre-line; }
.compras-orden-detalle th { background: #877b73; color: #fff; padding: 4px; text-align: left; }
.compras-orden-detalle td { border-bottom: 1px solid #ddd; padding: 3px 5px; }
.compras-orden-detalle td.compras-orden-total { background: #f5f2ed; }
.compras-orden-entrega { margin: 5px 0 8px; }
.compras-orden-entrega label { font-weight: bold; }
.compras-orden-seguimiento { width: 100%; table-layout: fixed; }
.compras-orden-seguimiento > tbody > tr > td { vertical-align: top; padding: 3px; }
.compras-orden-seguimiento fieldset { margin: 0; padding: 6px; background: #faf9f7; }
.compras-orden-seguimiento table { border-collapse: collapse; }
.compras-orden-seguimiento td { overflow-wrap: break-word; }
.compras-orden-seguimiento th { padding: 3px 6px 3px 0; text-align: left; vertical-align: top; }
.compras-orden-contable { margin: 3px 0; border-top: 1px solid #d8d3cd; }
.compras-orden-acciones { width: 100%; margin-top: 7px; border-top: 1px solid #ccc; }
.compras-orden-acciones td { padding-top: 5px; }
.compras-orden-acciones input[type="submit"] { color: #fff; background: #2c6788; border: 1px solid #1d4c68; font-weight: bold; }
.compras-orden-acciones input[type="submit"]:disabled { color: #eee; background: #777; cursor: wait; }
</style>
<% if (ordenError != null && ordenError.length() > 0) { %>
<div class="portlet-msg-error<%= "confirmar_baja".equals(ParamUtil.getString(renderRequest, "accion_orden")) ? " compras-baja-respuesta" : "" %>"><%= HtmlUtil.escape(ordenError) %></div>
<% } %>
<% if (ordenCompra != null) {
    RequerimientoCompra ordenRequerimiento = ordenCompra.getRequerimiento();
    if (Boolean.TRUE.equals(renderRequest.getAttribute("ordenCompraCreada"))) { %>
<div class="portlet-msg-success">La Orden de Compra N&deg; <%= ordenCompra.getIdOrdenCompra() %> fue emitida.</div>
<%  }
    if (!ordenNueva) { %>
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_orden_consulta.jsp" %>
<% } else { %>
<% if (ordenIncompleta) { %>
<div class="portlet-msg-info">Complete tambi&eacute;n los precios unitarios pendientes del requerimiento.</div>
<% } %>
<form action="<%= ordenGuardarURL.toString() %>" method="post" name="<portlet:namespace />ordenCompraCondicionesForm"
      onsubmit="document.getElementById('<portlet:namespace />guardarCondicionesOrdenCompra').disabled = true;">
<input type="hidden" name="<portlet:namespace />cmd" value="create" />
<input type="hidden" name="<portlet:namespace />id_requerimiento_compra" value="<%= ordenCompra.getIdRequerimientoCompra() %>" />
<input type="hidden" name="<portlet:namespace />compras_save_token" value="<%= HtmlUtil.escape((String) renderRequest.getAttribute("COMPRAS_SAVE_TOKEN")) %>" />
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_orden_datos.jsp" %>
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_orden_seguimiento.jsp" %>
<table class="lfr-table compras-orden-acciones"><tr><td>
<input type="button" value="Volver al requerimiento" onclick="window.location.href='<%= ordenVolverURL.toString() %>';" />
</td><td align="right">
<input type="submit" id="<portlet:namespace />guardarCondicionesOrdenCompra" value="Guardar Orden de Compra" />
</td></tr></table>
</form>
<% } %>
<% } else { %>
<input type="button" value="Volver" onclick="window.location.href='<%= ordenVolverURL.toString() %>';" />
<% } %>
<% } %>
