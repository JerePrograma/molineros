<%@ page import="ar.com.ospim.liquidaciones.WebKeysLiquidaciones" %>
<%-- Consulta en lectura segun liquidaciones/comprobantes/comprobantes_general_search_result.jsp. --%>
<fieldset class="block-labels compras-orden-panel" id="<portlet:namespace />seguimientoOrdenCompra">
<legend>Calificaci&oacute;n del proveedor y estado de facturaci&oacute;n / pago</legend>
<table class="lfr-table compras-orden-seguimiento"><tbody><tr><td width="46%">
<fieldset class="block-labels"><legend>1. Calificaci&oacute;n del proveedor en esta compra</legend>
<% String calificacionOrden = ordenSeguimiento.getCalificacionProveedor(); %>
<strong><%= calificacionOrden == null || calificacionOrden.length() == 0 ? "Sin calificar"
        : ordenCompraTexto(calificacionOrden.replace('_', ' ').replace("PENDIENTE ENTREGA", "PENDIENTE DE ENTREGA")) %></strong>
<% if ("APTO".equals(calificacionOrden)) { %>
<div>Cumple especificaciones t&eacute;cnicas, precio y plazos previstos.</div>
<% } else if ("PENDIENTE_ENTREGA".equals(calificacionOrden)) { %>
<div>Pedido emitido, a la espera de recepci&oacute;n.</div>
<% } else if ("NO_RESPONDE".equals(calificacionOrden)) { %>
<div>Demora en la cotizaci&oacute;n o sin acuse de recibo de la orden.</div>
<% } %>
<% if (ordenSeguimiento.getObservacionesProveedor() != null && ordenSeguimiento.getObservacionesProveedor().trim().length() > 0) { %>
<div><label>Observaciones del proveedor / entrega:</label> <%= ordenCompraTexto(ordenSeguimiento.getObservacionesProveedor()) %></div>
<% } %>
</fieldset></td><td>
<fieldset class="block-labels"><legend>2. Control de facturaci&oacute;n y liquidaci&oacute;n</legend>
<% if (ordenContabilidadDiferida) {
    PortletURL contabilidadURL = renderResponse.createRenderURL();
    contabilidadURL.setWindowState(LiferayWindowState.EXCLUSIVE);
    contabilidadURL.setParameter("struts_action", "/compras/orden_compra");
    contabilidadURL.setParameter("id_requerimiento_compra", String.valueOf(ordenCompra.getIdRequerimientoCompra()));
    contabilidadURL.setParameter("id_orden_compra", String.valueOf(ordenCompra.getIdOrdenCompra()));
    contabilidadURL.setParameter("solo_contabilidad", "1");
    PortletURL consultaCompletaURL = renderResponse.createRenderURL();
    consultaCompletaURL.setWindowState(WindowState.MAXIMIZED);
    consultaCompletaURL.setParameter("struts_action", "/compras/orden_compra");
    consultaCompletaURL.setParameter("id_requerimiento_compra", String.valueOf(ordenCompra.getIdRequerimientoCompra()));
    consultaCompletaURL.setParameter("contabilidad", "1");
%>
<div id="<portlet:namespace />contabilidadOrdenCompra" aria-live="polite"
     data-orden="<%= ordenCompra.getIdOrdenCompra() %>" data-url="<%= HtmlUtil.escape(contabilidadURL.toString()) %>">
    <span></span>
    <a href="<%= HtmlUtil.escape(consultaCompletaURL.toString()) %>">Ver facturaci&oacute;n y liquidaci&oacute;n</a>
</div>
<script type="text/javascript">
jQuery(function() {
    var panel = document.getElementById('<portlet:namespace />contabilidadOrdenCompra');
    var estado = jQuery(panel).find('span');
    var liquidacion = document.getElementById('<portlet:namespace />segIdLiquidacion');
    var pago = document.getElementById('<portlet:namespace />segIdOrdenPago');
    function mostrarError(mensaje) {
        estado.text(mensaje + ' ');
        liquidacion.placeholder = pago.placeholder = 'Sin confirmar';
        panel.setAttribute('aria-busy', 'false');
    }
    estado.text('Consultando facturas y liquidaciones... ');
    panel.setAttribute('aria-busy', 'true');
    jQuery.ajax({
        url: panel.getAttribute('data-url'),
        dataType: 'text',
        cache: false,
        success: function(html) {
            var contenedor = document.createElement('div');
            contenedor.innerHTML = html;
            var resultados = jQuery(contenedor).find('.compras-respuesta-contable');
            if (resultados.length !== 1 || resultados.attr('data-orden') !== panel.getAttribute('data-orden')) {
                mostrarError('No se pudo confirmar la respuesta de la consulta.');
                return;
            }
            var resultado = resultados[0];
            var estadoConsulta = resultado.getAttribute('data-estado');
            if (estadoConsulta !== 'ok' && estadoConsulta !== 'parcial') {
                mostrarError(resultados.text());
                return;
            }
            liquidacion.value = liquidacion.title = resultado.getAttribute('data-liquidaciones');
            pago.value = pago.title = resultado.getAttribute('data-pagos');
            liquidacion.placeholder = estadoConsulta === 'parcial' && !liquidacion.value ? 'Sin confirmar' : '';
            pago.placeholder = estadoConsulta === 'parcial' && !pago.value ? 'Sin confirmar' : '';
            var enlace = jQuery(panel).find('a')[0];
            while (panel.firstChild) panel.removeChild(panel.firstChild);
            while (resultado.firstChild) panel.appendChild(resultado.firstChild);
            if (estadoConsulta === 'parcial') panel.appendChild(enlace);
            panel.setAttribute('aria-busy', 'false');
        },
        error: function() {
            mostrarError('No se pudo cargar la consulta de Liquidaciones.');
        }
    });
});
</script>
<% } else { %>
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_orden_contabilidad.jsp" %>
<% } %>
</fieldset></td></tr></tbody></table>
</fieldset>
<% if (!ordenNueva) { %>
<div id="<portlet:namespace />trazabilidadOrdenCompra">
Alta seguimiento: <%= ordenCompraTexto(ordenSeguimiento.getAltaUsr()) %> <%= ordenCompraTexto(ordenSeguimiento.getAltaFecha()) %>
&nbsp; | &nbsp; &Uacute;ltima modificaci&oacute;n: <%= ordenCompraTexto(ordenSeguimiento.getModiUsr()) %> <%= ordenCompraTexto(ordenSeguimiento.getModiFecha()) %>
</div>
<% } %>
