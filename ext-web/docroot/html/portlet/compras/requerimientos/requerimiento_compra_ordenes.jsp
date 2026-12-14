<%--
Referencia legacy:
    Liquidaciones/ordenes_pago/editar_orden_pago_ospim.jsp: fieldset, lfr-table,
    etiquetas laterales, input-date y botonera.
    Liquidaciones/ordenes_pago/orden_pago_ospim_search_result.jsp:
    SearchContainer, ResultRow y enlace a la vista propia de la orden.
--%>
<%@ include file="/html/portlet/compras/init.jsp" %>
<%@ page import="ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrden" %>
<%@ page import="ar.com.ospim.compras.requerimientos.action.RequerimientoCompraOrdenAction" %>
<%@ page import="com.liferay.portal.kernel.util.GetterUtil" %>
<%@ page import="com.liferay.portal.kernel.servlet.SessionMessages" %>
<%
if (!RequerimientoCompraOrdenAction.puedeConsultar(user)) {
%>
<div class="portlet-msg-error">No posee permisos para consultar &oacute;rdenes de compra.</div>
<%
} else {
    List<RequerimientoCompraOrden> ordenes =
            (List<RequerimientoCompraOrden>) renderRequest.getAttribute("comprasOrdenesEmitidas");
    if (ordenes == null) {
        ordenes = new ArrayList<RequerimientoCompraOrden>();
    }
    List<RequerimientoCompraSector> sectores =
            (List<RequerimientoCompraSector>) renderRequest.getAttribute(WebKeysCompras.SECTORES_REQUERIMIENTO);
    if (sectores == null) {
        sectores = new ArrayList<RequerimientoCompraSector>();
    }
    Integer paginaAttribute = (Integer) renderRequest.getAttribute("comprasOrdenesPagina");
    int paginaOrdenes = paginaAttribute == null ? 1 : paginaAttribute.intValue();
    Integer totalAttribute = (Integer) renderRequest.getAttribute("comprasOrdenesTotal");
    int totalOrdenes = totalAttribute == null ? 0 : totalAttribute.intValue();
    Integer totalPaginasAttribute = (Integer) renderRequest.getAttribute("comprasOrdenesTotalPaginas");
    int totalPaginas = totalPaginasAttribute == null ? 0 : totalPaginasAttribute.intValue();
    String errorOrdenes = (String) renderRequest.getAttribute("comprasOrdenesError");
    String[] nombresFiltros = { "id_orden_compra", "id_sector_oc",
            "fechaAltaOCDesdeDia", "fechaAltaOCDesdeMes", "fechaAltaOCDesdeAnio",
            "fechaAltaOCHastaDia", "fechaAltaOCHastaMes", "fechaAltaOCHastaAnio",
            "id_reclamo_prestacional" };
    String[] valoresFiltros = new String[nombresFiltros.length];
    String namespaceOrdenes = renderResponse.getNamespace();
    PortletURL buscarOrdenesURL = renderResponse.createRenderURL();
    buscarOrdenesURL.setWindowState(LiferayWindowState.MAXIMIZED);
    buscarOrdenesURL.setParameter("struts_action", "/compras/view");
    buscarOrdenesURL.setParameter("tabs1", "orden-de-compra");
    pageContext.setAttribute("buscarOrdenesURL", buscarOrdenesURL);
    PortletURL paginaOrdenesURL = renderResponse.createRenderURL();
    paginaOrdenesURL.setWindowState(LiferayWindowState.MAXIMIZED);
    paginaOrdenesURL.setParameter("struts_action", "/compras/view");
    paginaOrdenesURL.setParameter("tabs1", "orden-de-compra");
    for (int f = 0; f < nombresFiltros.length; f++) {
        String value = ParamUtil.getString(renderRequest, nombresFiltros[f], "");
        if (WebKeysCompras.isEmpty(value)) {
            value = ParamUtil.getString(renderRequest, namespaceOrdenes + nombresFiltros[f], "");
        }
        valoresFiltros[f] = value;
        paginaOrdenesURL.setParameter(nombresFiltros[f], value);
    }
    pageContext.setAttribute("paginaOrdenesURL", paginaOrdenesURL);
    int anioActualOrdenes = Calendar.getInstance().get(Calendar.YEAR);
    Integer ordenDadaDeBaja = (Integer) SessionMessages.get(renderRequest, "orden-compra-dada-de-baja");
%>
<% if (ordenDadaDeBaja != null) { %>
<div class="portlet-msg-success">Se dio de baja la Orden de Compra N&deg; <%= ordenDadaDeBaja %>.</div>
<% } %>
<% if (RequerimientoCompraOrdenAction.puedeEditar(user)) { %>
<portlet:renderURL var="externasOrdenesURL">
    <portlet:param name="struts_action" value="/compras/conciliar_orden_externa" />
</portlet:renderURL>
<p><a href="<%= externasOrdenesURL %>">Conciliar &oacute;rdenes de compra externas</a></p>
<% } %>
<form action="<%= buscarOrdenesURL %>" method="get" name="<portlet:namespace />fmOrdenesCompra">
    <liferay-portlet:renderURLParams varImpl="buscarOrdenesURL" />
    <fieldset class="block-labels">
        <legend>Filtro de b&uacute;squeda de &oacute;rdenes de compra</legend>
        <table class="lfr-table" width="100%">
            <tr>
                <td><label for="<portlet:namespace />id_orden_compra">N&uacute;mero OC:</label></td>
                <td><input id="<portlet:namespace />id_orden_compra" name="<portlet:namespace />id_orden_compra" type="text" size="15" maxlength="10" value="<%= HtmlUtil.escape(valoresFiltros[0]) %>" /></td>
                <td><label for="<portlet:namespace />id_reclamo_prestacional">N&uacute;mero RP:</label></td>
                <td><input id="<portlet:namespace />id_reclamo_prestacional" name="<portlet:namespace />id_reclamo_prestacional" type="text" size="15" maxlength="10" value="<%= HtmlUtil.escape(valoresFiltros[8]) %>" /></td>
                <td><label for="<portlet:namespace />id_sector_oc">Sector:</label></td>
                <td>
                    <select id="<portlet:namespace />id_sector_oc" name="<portlet:namespace />id_sector_oc">
                        <option value="0">Todos</option>
                        <% for (int s = 0; s < sectores.size(); s++) {
                            RequerimientoCompraSector sector = sectores.get(s);
                            String idSector = String.valueOf(sector.getIdSector()); %>
                        <option value="<%= idSector %>" <%= idSector.equals(valoresFiltros[1]) ? "selected=\"selected\"" : "" %>><%= HtmlUtil.escape(sector.getDescripcionVisible()) %></option>
                        <% } %>
                    </select>
                </td>
            </tr>
            <tr><td colspan="6">&nbsp;</td></tr>
            <tr>
                <td><label>Fecha Alta OC desde:</label></td>
                <td colspan="2">
                    <liferay-ui:input-date dayParam="fechaAltaOCDesdeDia"
                            dayValue="<%= GetterUtil.getInteger(valoresFiltros[2], -1) %>"
                            monthParam="fechaAltaOCDesdeMes"
                            monthValue="<%= GetterUtil.getInteger(valoresFiltros[3], -1) %>"
                            yearParam="fechaAltaOCDesdeAnio"
                            yearValue="<%= GetterUtil.getInteger(valoresFiltros[4], -1) %>"
                            yearRangeStart="1900" yearRangeEnd="<%= anioActualOrdenes %>"
                            firstDayOfWeek="<%= Calendar.getInstance().getFirstDayOfWeek() - 1 %>"
                            dayNullable="true" monthNullable="true" yearNullable="true" />
                </td>
                <td><label>Fecha Alta OC hasta:</label></td>
                <td colspan="2">
                    <liferay-ui:input-date dayParam="fechaAltaOCHastaDia"
                            dayValue="<%= GetterUtil.getInteger(valoresFiltros[5], -1) %>"
                            monthParam="fechaAltaOCHastaMes"
                            monthValue="<%= GetterUtil.getInteger(valoresFiltros[6], -1) %>"
                            yearParam="fechaAltaOCHastaAnio"
                            yearValue="<%= GetterUtil.getInteger(valoresFiltros[7], -1) %>"
                            yearRangeStart="1900" yearRangeEnd="<%= anioActualOrdenes %>"
                            firstDayOfWeek="<%= Calendar.getInstance().getFirstDayOfWeek() - 1 %>"
                            dayNullable="true" monthNullable="true" yearNullable="true" />
                </td>
            </tr>
            <tr><td colspan="6">&nbsp;</td></tr>
            <tr><td colspan="6"><input type="submit" value="Buscar" />&nbsp;&nbsp;<input type="button" value="Limpiar" onclick="window.location.href='<%= HtmlUtil.escape(buscarOrdenesURL.toString()) %>';" /></td></tr>
        </table>
    </fieldset>
</form>
<% if (!WebKeysCompras.isEmpty(errorOrdenes)) { %>
<div class="portlet-msg-error"><%= HtmlUtil.escape(errorOrdenes) %></div>
<% } else {
    List<String> cabecerasOrdenes = new ArrayList<String>();
    cabecerasOrdenes.add("ID Requerimiento");
    cabecerasOrdenes.add("ID Reclamo Prestacional");
    cabecerasOrdenes.add("Id OC");
    cabecerasOrdenes.add("Fecha Alta OC");
    cabecerasOrdenes.add("Sector");
    cabecerasOrdenes.add("Prestador adjudicado");
    cabecerasOrdenes.add("Referencia");
    cabecerasOrdenes.add("Acciones");
    SearchContainer contenedorOrdenes = new SearchContainer(renderRequest, null, null,
            SearchContainer.DEFAULT_CUR_PARAM,
            ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper.getRequerimientosPorPagina(),
            paginaOrdenesURL, cabecerasOrdenes, "No se encontraron ordenes de compra emitidas.");
    contenedorOrdenes.setTotal(totalOrdenes);
    List filasOrdenes = contenedorOrdenes.getResultRows();
    boolean puedeEditarOrden = RequerimientoCompraOrdenAction.puedeEditar(user);
    for (int i = 0; i < ordenes.size(); i++) {
        RequerimientoCompraOrden orden = ordenes.get(i);
        RequerimientoCompra requerimientoOrden = orden.getRequerimiento();
        PortletURL verOrdenURL = renderResponse.createRenderURL();
        verOrdenURL.setWindowState(LiferayWindowState.MAXIMIZED);
        verOrdenURL.setParameter("struts_action", "/compras/orden_compra");
        verOrdenURL.setParameter("id_requerimiento_compra", String.valueOf(orden.getIdRequerimientoCompra()));
        verOrdenURL.setParameter("origen_ordenes", "1");
        verOrdenURL.setParameter("id_orden_compra", String.valueOf(orden.getIdOrdenCompra()));
        String referenciaOrden = requerimientoOrden.getAfiliadoNombreApellidoVisible();
        if (WebKeysCompras.isEmpty(referenciaOrden)) {
            referenciaOrden = "Compra del sector";
        }
        ResultRow filaOrden = new ResultRow(orden, String.valueOf(orden.getIdOrdenCompra()), i);
        filaOrden.addText(String.valueOf(orden.getIdRequerimientoCompra()), verOrdenURL);
        filaOrden.addText(orden.getIdReclamoPrestacional() > 0
                ? String.valueOf(orden.getIdReclamoPrestacional()) : "", verOrdenURL);
        filaOrden.addText(String.valueOf(orden.getIdOrdenCompra()), verOrdenURL);
        filaOrden.addText(HtmlUtil.escape(orden.getAltaFechaAsString()), verOrdenURL);
        filaOrden.addText(HtmlUtil.escape(requerimientoOrden.getSectorDescripcionVisible()), verOrdenURL);
        filaOrden.addText(HtmlUtil.escape(orden.getProveedor() == null ? "" : orden.getProveedor()), verOrdenURL);
        filaOrden.addText(HtmlUtil.escape(referenciaOrden), verOrdenURL);
        if (puedeEditarOrden) {
            filaOrden.addJSP("right", SearchEntry.DEFAULT_VALIGN,
                    "/html/portlet/compras/requerimientos/requerimiento_compra_orden_acciones.jsp");
        } else {
            filaOrden.addText("Ver", verOrdenURL);
        }
        filasOrdenes.add(filaOrden);
    }
%>
<div id="<portlet:namespace />ordenesCompraListado">
    <liferay-ui:search-iterator paginate="false" searchContainer="<%= contenedorOrdenes %>" />
</div>
<style type="text/css">
#<portlet:namespace />ordenesCompraListado .taglib-search-iterator { width: 100%; table-layout: fixed; }
#<portlet:namespace />ordenesCompraListado .taglib-search-iterator td { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
#<portlet:namespace />ordenesCompraListado .taglib-search-iterator td:last-child { white-space: normal; overflow: visible; }
</style>
<% if (puedeEditarOrden) { %>
<script type="text/javascript">
var <portlet:namespace />popupBajaOrden = null;

function <portlet:namespace />confirmarBajaOrden(idOrden) {
    var fila = document.getElementById('<portlet:namespace />accionesOrden' + idOrden);
    if (!fila || <portlet:namespace />popupBajaOrden) return;
    var menu = jQuery(fila).find('.lfr-actions');
    var popup = Liferay.Popup({
        title: 'Eliminar orden de compra',
        modal: true,
        width: 480,
        onClose: function() {
            <portlet:namespace />popupBajaOrden = null;
            menu.focus();
        }
    });
    <portlet:namespace />popupBajaOrden = popup;
    var url = fila.getAttribute('data-confirmacion').split('#')[0];
    popup.load(url + '&_=' + new Date().getTime() + ' .compras-baja-respuesta', function(respuesta, estado) {
        if (<portlet:namespace />popupBajaOrden !== popup) return;
        if ((estado != 'success' && estado != 'notmodified') || !popup.find('.compras-baja-respuesta').length) {
            popup.html('<div class="portlet-msg-error">No se pudo cargar la confirmaci&oacute;n. Cierre esta ventana y vuelva a intentarlo.</div>');
        }
        if (!popup.find('form').length) {
            jQuery('<input type="button" value="Cerrar" />').click(function() {
                Liferay.Popup.close(popup);
            }).appendTo(popup);
        }
        popup.find('input[type=button]:first').focus();
    });
}

jQuery(function() {
    jQuery('#<portlet:namespace />ordenesCompraListado .lfr-actions').attr('tabindex', '0')
        .attr('role', 'button').attr('aria-haspopup', 'true').keydown(function(evento) {
            if (evento.which != 13 && evento.which != 32) return;
            var menu = jQuery(this);
            this.click();
            var opciones = menu.data('lfr-menu-list');
            if (opciones && opciones.is(':visible')) opciones.find('a:first').focus();
            return false;
        });
});
</script>
<% } %>
<% if (totalPaginas > 0) { %>
<div align="center">
    <form action="<%= HtmlUtil.escape(paginaOrdenesURL.toString()) %>" method="get">
        <liferay-portlet:renderURLParams varImpl="paginaOrdenesURL" />
        <table class="lfr-table">
            <tr>
                <td>Total filas encontradas: <%= totalOrdenes %></td>
                <td><%= paginaOrdenes %>/<%= totalPaginas %> p&aacute;ginas&nbsp;</td>
                <td>
                    <select name="<portlet:namespace />pagina_ordenes" id="<portlet:namespace />pagina_ordenes"
                            aria-label="P&aacute;gina de &oacute;rdenes de compra" onchange="this.form.submit();">
                        <% for (int pagina = 1; pagina <= totalPaginas; pagina++) { %>
                        <option value="<%= pagina %>" <% if (pagina == paginaOrdenes) { %>selected="selected"<% } %>><%= pagina %></option>
                        <% } %>
                    </select>
                </td>
                <td>
                    <div class="taglib-page-iterator"><div class="search-pages"><div class="page-links">
                        <% if (paginaOrdenes > 1) {
                            paginaOrdenesURL.setParameter("pagina_ordenes", "1"); %>
                            <a class="first" href="<%= HtmlUtil.escape(paginaOrdenesURL.toString()) %>"><liferay-ui:message key="first" /></a>
                            <% paginaOrdenesURL.setParameter("pagina_ordenes", String.valueOf(paginaOrdenes - 1)); %>
                            <a class="previous" href="<%= HtmlUtil.escape(paginaOrdenesURL.toString()) %>"><liferay-ui:message key="previous" /></a>
                        <% } else { %>
                            <span class="first"><liferay-ui:message key="first" /></span>
                            <span class="previous"><liferay-ui:message key="previous" /></span>
                        <% } %>
                        <% if (paginaOrdenes < totalPaginas) {
                            paginaOrdenesURL.setParameter("pagina_ordenes", String.valueOf(paginaOrdenes + 1)); %>
                            <a class="next" href="<%= HtmlUtil.escape(paginaOrdenesURL.toString()) %>"><liferay-ui:message key="next" /></a>
                            <% paginaOrdenesURL.setParameter("pagina_ordenes", String.valueOf(totalPaginas)); %>
                            <a class="last" href="<%= HtmlUtil.escape(paginaOrdenesURL.toString()) %>"><liferay-ui:message key="last" /></a>
                        <% } else { %>
                            <span class="next"><liferay-ui:message key="next" /></span>
                            <span class="last"><liferay-ui:message key="last" /></span>
                        <% } %>
                    </div></div></div>
                </td>
            </tr>
        </table>
    </form>
</div>
<% } %>
<% }
} %>
