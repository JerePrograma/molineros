<%-- Referencias: Liquidaciones/ordenes_pago/editar_orden_pago_ospim.jsp:83-110;
     Autorizaciones/pre_autorizaciones/preautorizacion_edit.jsp:905-913.
     Datos comunes de creacion, consulta y suministro; no ejecuta persistencia. --%>
<%@ page import="ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraOrdenHelper" %>
<%@ page import="java.time.LocalDate" %>
<%
boolean editarDatosOrden = ordenNueva || ordenPuedeActualizar;
String liquidacionesVinculadas = ordenSeguimiento.getLiquidacionesVisibles();
String ordenesPagoVinculadas = ordenSeguimiento.getOrdenesPagoVisibles();
%>
<div><img src="<%= request.getContextPath() %>/html/portlet/compras/images/logo_ospim.jpg" alt="OSPIM" width="151" /></div>
<table class="lfr-table compras-orden-cabecera"><tr>
<td><label for="<portlet:namespace />ocRequerimiento">C&oacute;digo requerimiento</label>
<input id="<portlet:namespace />ocRequerimiento" class="compras-orden-req" type="text" readonly="readonly" value="<%= ordenCompra.getIdRequerimientoCompra() %>" /></td>
<td><label for="<portlet:namespace />ocReclamo">ID Reclamo Prestacional</label>
<input id="<portlet:namespace />ocReclamo" class="compras-orden-rp" type="text" readonly="readonly" value="<%= ordenCompra.getIdReclamoPrestacional() > 0 ? String.valueOf(ordenCompra.getIdReclamoPrestacional()) : "" %>" /></td>
<% if (!ordenNueva && ordenCompra.getIdOrdenCompra() > 0) { %>
<td><label for="<portlet:namespace />ocIdOrdenCompra">Id OC</label>
<input id="<portlet:namespace />ocIdOrdenCompra" type="text" readonly="readonly" value="<%= ordenCompra.getIdOrdenCompra() %>" /></td>
<% } %>
<td><label for="<portlet:namespace />segIdLiquidacion">ID Liquidaci&oacute;n</label>
<input id="<portlet:namespace />segIdLiquidacion" type="text" readonly="readonly" <%= ordenContabilidadDiferida ? "placeholder=\"Pendiente\" aria-describedby=\"" + renderResponse.getNamespace() + "contabilidadOrdenCompra\"" : "" %> title="<%= ordenCompraTexto(liquidacionesVinculadas) %>" value="<%= ordenCompraTexto(liquidacionesVinculadas) %>" /></td>
<td><label for="<portlet:namespace />segIdOrdenPago">ID Orden de Pago</label>
<input id="<portlet:namespace />segIdOrdenPago" type="text" readonly="readonly" <%= ordenContabilidadDiferida ? "placeholder=\"Pendiente\" aria-describedby=\"" + renderResponse.getNamespace() + "contabilidadOrdenCompra\"" : "" %> title="<%= ordenCompraTexto(ordenesPagoVinculadas) %>" value="<%= ordenCompraTexto(ordenesPagoVinculadas) %>" /></td>
</tr></table>
<fieldset class="block-labels compras-orden-panel">
<legend><%= ordenNueva ? "Alta de Orden de Compra" : "Orden de Compra" %></legend>
<table class="lfr-table" width="100%"><tr>
<% if (ordenNueva) { %>
<td><label>N&uacute;mero OC:</label></td><td><input type="text" size="20" readonly="readonly" value="Se asigna al guardar" /></td>
<% } %>
<td><label>Fecha Alta OC:</label></td><td><input type="text" size="12" readonly="readonly" value="<%= ordenNueva && ordenCompra.getFechaEmision() != null ? new SimpleDateFormat("dd/MM/yyyy").format(ordenCompra.getFechaEmision()) : ordenCompraTexto(ordenCompra.getAltaFechaAsString()) %>" /></td>
<td><label>Sector:</label></td><td><input type="text" size="40" readonly="readonly" value="<%= ordenCompraTexto(ordenRequerimiento.getSectorDescripcionVisible()) %>" /></td>
</tr>
</table>
</fieldset>
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_orden_afiliado.jsp" %>
<fieldset class="block-labels compras-orden-panel"><legend>Datos del Prestador / Proveedor</legend>
<table class="lfr-table compras-orden-proveedor">
<tr><td><label>Raz&oacute;n social / Nombre:</label></td><td><input type="text" size="32" readonly="readonly" value="<%= ordenCompraTexto(ordenCompra.getProveedor()) %>" /></td>
<td><label>CUIT Proveedor:</label></td><td><input type="text" size="18" readonly="readonly" value="<%= ordenCompraTexto(ordenCompra.getProveedorCuit()) %>" /></td></tr>
<tr><td><label>Contacto:</label></td><td><input type="text" size="32" readonly="readonly" value="<%= ordenCompraTexto(ordenCompra.getProveedorContacto()) %>" /></td>
<td><label>Tel&eacute;fono:</label></td><td><input type="text" size="25" readonly="readonly" value="<%= ordenCompraTexto(ordenCompra.getProveedorTelefono()) %>" /></td></tr>
<tr><td><label>Correo electr&oacute;nico:</label></td><td colspan="3"><input type="text" size="48" readonly="readonly" value="<%= ordenCompraTexto(ordenCompra.getProveedorEmail()) %>" /></td></tr>
</table></fieldset>
<fieldset class="block-labels compras-orden-panel"><legend>Condiciones de la compra</legend>
<table class="lfr-table compras-orden-condiciones">
<tr><th align="left">Forma de pago</th><td><%= ordenCompraTexto(ordenCompra.getFormaPago()) %></td>
<th align="left">Plazo de entrega</th><td><%= ordenCompraTexto(ordenCompra.getPlazoEntrega()) %></td></tr>
<% if (ordenCompraTexto(ordenCompra.getPlazoPago()).length() > 0 && !ordenCompra.getPlazoPago().equals(ordenCompra.getFormaPago())) { %>
<tr><th align="left">Plazo de pago</th><td colspan="3"><%= ordenCompraTexto(ordenCompra.getPlazoPago()) %></td></tr>
<% } %>
<% if (ordenCompraTexto(ordenCompra.getCondicion()).length() > 0) { %>
<tr><th align="left">Condiciones</th><td colspan="3"><%= ordenCompraTexto(ordenCompra.getCondicion()) %></td></tr>
<% } %>
<% if (ordenCompraTexto(ordenCompra.getIndicacionesEntrega()).length() > 0) { %>
<tr><th align="left">Indicaciones de entrega</th><td colspan="3"><%= ordenCompraTexto(ordenCompra.getIndicacionesEntrega()) %></td></tr>
<% } %>
</table></fieldset>
<% if (ordenNueva) { %>
<input type="hidden" name="<portlet:namespace />forma_pago" value="<%= ordenCompraTexto(ordenCompra.getFormaPago()) %>" />
<input type="hidden" name="<portlet:namespace />plazo_pago" value="<%= ordenCompraTexto(ordenCompra.getPlazoPago()) %>" />
<input type="hidden" name="<portlet:namespace />condicion" value="<%= ordenCompraTexto(ordenCompra.getCondicion()) %>" />
<input type="hidden" name="<portlet:namespace />entrega" value="<%= ordenCompraTexto(ordenCompra.getEntrega()) %>" />
<input type="hidden" name="<portlet:namespace />observaciones" value="<%= ordenCompraTexto(ordenCompra.getObservaciones()) %>" />
<% } %>
<fieldset class="block-labels compras-orden-panel"><legend>Detalle de la compra</legend>
<table class="lfr-table taglib-search-iterator compras-orden-detalle" width="100%">
<thead><tr class="portlet-section-header results-header"><th width="8%">Cantidad</th><th width="12%">C&oacute;digo Art.</th><th>Art&iacute;culo / prestaci&oacute;n</th><th width="17%">Precio unit. ($)</th><th width="17%">Subtotal ($)</th></tr></thead>
<tbody>
<% int ordenFilaDatos = 0;
   for (RequerimientoCompraDetalle detalleOrden : ordenCompra.getDetalles()) { %>
<tr class="results-row<%= ordenFilaDatos++ % 2 == 0 ? "" : " alt" %>">
<td align="center"><%= detalleOrden.getCantidad() %></td><td><%= ordenCompraTexto(detalleOrden.getCodigoItemVisible()) %></td>
<td><% if (editarDatosOrden && detalleOrden.isDescripcionOrdenEditable()) {
    String campoDescripcion = "descripcion_" + detalleOrden.getIdInt(); %>
<textarea name="<portlet:namespace /><%= campoDescripcion %>" id="<portlet:namespace /><%= campoDescripcion %>"
          title="Descripci&oacute;n del rengl&oacute;n <%= ordenCompraTexto(detalleOrden.getCodigoItemVisible()) %>"
          rows="2" cols="35" maxlength="500"><%= ordenCompraValor(ordenEntrada, campoDescripcion, detalleOrden.getDescripcionItemVisible()) %></textarea>
<% } else { %><%= ordenCompraTexto(detalleOrden.getDescripcionItemVisible()) %><% } %>
<% if (detalleOrden.getObservacionesVisible().length() > 0) { %>
<div><%= ordenCompraTexto(detalleOrden.getObservacionesVisible()) %></div>
<% } %></td>
<td align="right"><% if (ordenEditable && ordenRequerimiento.esSectorSinCotizacionPrestador() && detalleOrden.getPrecioUnitarioEstimado() == null) {
    String campoPrecio = "precio_" + detalleOrden.getIdInt(); %>
<input type="text" name="<portlet:namespace /><%= campoPrecio %>" id="<portlet:namespace /><%= campoPrecio %>" size="17" maxlength="18" title="Precio unitario obligatorio" value="<%= ordenCompraValor(ordenEntrada, campoPrecio, null) %>" />
<% } else { %><%= ordenCompraImporte(detalleOrden.getPrecioUnitarioEstimado()) %><% } %></td>
<td align="right"><%= ordenCompraImporte(detalleOrden.getPrecioTotalEstimado()) %></td>
</tr><% } %>
<tr><td colspan="3" align="right">IVA: <%= ordenCompraImporte(ordenCompra.getIva()) %> &nbsp; IIBB: <%= ordenCompraImporte(ordenCompra.getIibb()) %></td>
<td class="compras-orden-total" align="right"><b>TOTAL ORDEN DE COMPRA:</b></td><td class="compras-orden-total" align="right"><b><%= ordenCompraImporte(ordenCompra.getTotal()) %></b></td></tr>
</tbody></table>
</fieldset>
<table class="lfr-table compras-orden-entrega"><tr><td><label for="<portlet:namespace />fecha_estimada_entrega">Fecha estimada de entrega confirmada por el proveedor:</label></td><td>
<%
String fechaGuardada = ordenCompra.getFechaEstimadaEntrega() == null ? ""
        : new SimpleDateFormat("dd/MM/yyyy").format(ordenCompra.getFechaEstimadaEntrega());
if (editarDatosOrden) {
    themeDisplay.setIncludeCalendarJs(true);
    LocalDate desdeEntrega = RequerimientoCompraOrdenHelper.hoyEntregaEstimada();
    LocalDate hastaEntrega = desdeEntrega.plusYears(RequerimientoCompraOrdenHelper.ANIOS_ENTREGA_ESTIMADA);
%>
<input type="text" id="<portlet:namespace />fecha_estimada_entrega" name="<portlet:namespace />fecha_estimada_entrega"
    size="12" maxlength="10" title="Fecha opcional (dd/mm/aaaa)" value="<%= ordenCompraValor(ordenEntrada, "fecha_estimada_entrega", fechaGuardada) %>" />
<%-- Mismo calendario jQuery del input-date de Liquidaciones, con limites de dia ademas del anio. --%>
<style type="text/css">.compras-entrega-fuera-de-rango { visibility: hidden; }</style>
<script type="text/javascript">
jQuery(function() {
    var desde = new Date(<%= desdeEntrega.getYear() %>, <%= desdeEntrega.getMonthValue() - 1 %>, <%= desdeEntrega.getDayOfMonth() %>);
    var hasta = new Date(<%= hastaEntrega.getYear() %>, <%= hastaEntrega.getMonthValue() - 1 %>, <%= hastaEntrega.getDayOfMonth() %>);
    jQuery('#<portlet:namespace />fecha_estimada_entrega').datepicker({
        dateFormat: 'dd/mm/yy', minDate: desde, maxDate: hasta, defaultDate: desde,
        yearRange: desde.getFullYear() + ':' + hasta.getFullYear(),
        firstDay: <%= Calendar.getInstance().getFirstDayOfWeek() - 1 %>,
        showOn: 'both', buttonImageOnly: true, buttonText: 'Seleccionar fecha',
        buttonImage: '<%= themeDisplay.getPathThemeImages() %>/common/calendar.png',
        clearText: 'Borrar', hideIfNoPrevNext: true,
        beforeShowDay: function(dia) {
            var permitido = dia >= desde && dia <= hasta;
            return [permitido, permitido ? '' : 'compras-entrega-fuera-de-rango'];
        }
    });
});
</script>
<% } else { %>
<input type="text" id="<portlet:namespace />fecha_estimada_entrega" size="15" readonly="readonly" value="<%= fechaGuardada %>" />
<% } %>
</td></tr>
<tr><td><label for="<portlet:namespace />lugar_entrega">Lugar de entrega:</label></td>
<td><input type="text" id="<portlet:namespace />lugar_entrega" name="<portlet:namespace />lugar_entrega"
    size="60" maxlength="500" <%= editarDatosOrden ? "" : "readonly=\"readonly\"" %>
    value="<%= ordenCompraValor(ordenEntrada, "lugar_entrega", ordenCompra.getLugarEntrega()) %>" /></td></tr></table>
<% if (ordenNueva) { %>
<input type="hidden" name="<portlet:namespace />iva" value="<%= ordenCompra.getIva().toPlainString() %>" />
<input type="hidden" name="<portlet:namespace />iibb" value="<%= ordenCompra.getIibb().toPlainString() %>" />
<% } %>
