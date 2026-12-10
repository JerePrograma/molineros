<%@ include file="/html/portlet/compras/init.jsp" %>
<%@ page import="ar.com.ospim.compras.requerimientos.helper.ConciliacionOrdenExterna" %>
<%@ page import="ar.com.ospim.compras.requerimientos.action.ConciliarOrdenExternaAction.Lote" %>
<portlet:renderURL var="volverOrdenes">
    <portlet:param name="struts_action" value="/compras/view" />
    <portlet:param name="tabs1" value="orden-de-compra" />
</portlet:renderURL>
<% if (Boolean.TRUE.equals(renderRequest.getAttribute("conciliacionPermitida"))) {
    String tokenOrdenes = (String) renderRequest.getAttribute("COMPRAS_SAVE_TOKEN");
    String errorOrdenes = (String) renderRequest.getAttribute("errorOrdenesExternas");
    String mensajeOrdenes = (String) renderRequest.getAttribute("mensajeOrdenesExternas");
    java.util.Map preparacion = (java.util.Map) renderRequest.getAttribute("preparacionOrdenExterna");
    java.util.List historialPreparaciones = (java.util.List) renderRequest.getAttribute("historialPreparacionesOrdenExterna");
    Lote lote = (Lote) renderRequest.getAttribute("loteOrdenesExternas");
    String seguimientoConError = (String) renderRequest.getAttribute("seguimientoConError");
    String originalesConError = (String) renderRequest.getAttribute("originalesConError");
%>
<portlet:actionURL var="conciliarOrdenes">
    <portlet:param name="struts_action" value="/compras/conciliar_orden_externa" />
</portlet:actionURL>
<% if (mensajeOrdenes != null) { %><div class="portlet-msg-success"><%= HtmlUtil.escape(mensajeOrdenes) %></div><% } %>
<% if (errorOrdenes != null) { %><div class="portlet-msg-error"><%= HtmlUtil.escape(errorOrdenes) %></div><% } %>
<form method="post" action="<%= conciliarOrdenes %>" onsubmit="this.elements['<portlet:namespace />consultar'].disabled=true;">
    <input type="hidden" name="<portlet:namespace />cmd" value="consultar" />
    <input type="hidden" name="<portlet:namespace />compras_save_token" value="<%= HtmlUtil.escape(tokenOrdenes) %>" />
    <fieldset class="block-labels">
        <legend>Conciliar &oacute;rdenes de compra externas de OSPIM</legend>
        <table class="lfr-table"><tr><td>
            <label for="<portlet:namespace />seguimiento">Seguimiento de Entregas y EP, columnas A a L (hasta 100 &oacute;rdenes)</label>
            <textarea id="<portlet:namespace />seguimiento" name="<portlet:namespace />seguimiento" rows="5" cols="90"><%= HtmlUtil.escape(seguimientoConError == null ? "" : seguimientoConError) %></textarea>
        </td></tr><tr><td>
            <label for="<portlet:namespace />originales">Detalle del original, una fila por producto y siete columnas separadas por tabulaciones</label>
            OC, c&oacute;digo o troquel, descripci&oacute;n y presentaci&oacute;n, cantidad, unitario, total final y t&iacute;tulo del adjunto en Archivos del RP.<br />
            Si la descripci&oacute;n del adjunto indica otra OC, seleccione el documento correcto.<br />
            Repita el total y la referencia en cada rengl&oacute;n. Use importes sin separador de miles.<br />
            <textarea id="<portlet:namespace />originales" name="<portlet:namespace />originales" rows="5" cols="90"><%= HtmlUtil.escape(originalesConError == null ? "" : originalesConError) %></textarea>
        </td></tr><tr><td>
            <input type="submit" name="<portlet:namespace />consultar" value="Consultar coincidencias" />
        </td></tr></table>
    </fieldset>
</form>
<form method="post" action="<%= conciliarOrdenes %>">
    <input type="hidden" name="<portlet:namespace />cmd" value="buscar" />
    <input type="hidden" name="<portlet:namespace />compras_save_token" value="<%= HtmlUtil.escape(tokenOrdenes) %>" />
    <fieldset class="block-labels"><legend>Buscar una OC externa por n&uacute;mero</legend>
        <label for="<portlet:namespace />numero_externo">N&uacute;mero de OC externa</label>
        <input type="text" id="<portlet:namespace />numero_externo" name="<portlet:namespace />numero_externo" size="10" maxlength="9" />
        <input type="submit" value="Buscar" />
        <% java.util.Map referenciaExterna = (java.util.Map) renderRequest.getAttribute("referenciaOrdenExterna");
           if (referenciaExterna != null) { %>
        <table class="lfr-table">
            <tr><th>OC externa</th><th>OC interna</th><th>Requerimiento</th><th>RP</th><th>Fecha del original</th><th>Estado</th></tr>
            <tr><% String[] columnasReferencia = {"numero_externo", "id_orden_compra", "id_requerimiento", "rp", "fecha_emision", "situacion"};
                   for (String columna : columnasReferencia) { %>
                <td><%= HtmlUtil.escape((String) referenciaExterna.get(columna)) %></td><% } %></tr>
            <tr><th>Original</th><td colspan="5"><%= HtmlUtil.escape((String) referenciaExterna.get("documento_origen")) %></td></tr>
            <tr><th>Registrada por</th><td colspan="5"><%= HtmlUtil.escape((String) referenciaExterna.get("alta_usr")) %>,
                <%= HtmlUtil.escape((String) referenciaExterna.get("alta_fecha")) %></td></tr>
            <% if (referenciaExterna.get("motivo_revision") != null) { %>
            <tr><th>Motivo de revisi&oacute;n</th><td colspan="5"><%= HtmlUtil.escape((String) referenciaExterna.get("motivo_revision")) %></td></tr>
            <% } %>
        </table><% } %>
    </fieldset>
</form>
<% if (preparacion != null) {
    String estadoPreparacion = (String) preparacion.get("estado_preparacion");
    String reqPreparado = (String) preparacion.get("id_requerimiento");
    PortletURL reqPreparadoURL = renderResponse.createRenderURL();
    reqPreparadoURL.setWindowState(LiferayWindowState.MAXIMIZED);
    reqPreparadoURL.setParameter("struts_action", "/compras/ver_requerimiento");
    reqPreparadoURL.setParameter("id_requerimiento_compra", reqPreparado);
%>
<fieldset class="block-labels">
    <legend>Conciliaci&oacute;n de la OC externa <%= HtmlUtil.escape((String) preparacion.get("numero_externo")) %></legend>
    <table class="lfr-table">
        <tr><th>Requerimiento</th><th>RP</th><th>Fecha del original</th><th>Total</th><th>Estado de la conciliaci&oacute;n</th></tr>
        <tr>
            <td><a href="<%= HtmlUtil.escape(reqPreparadoURL.toString()) %>"><%= HtmlUtil.escape(reqPreparado) %></a></td>
            <td><%= HtmlUtil.escape((String) preparacion.get("id_rp")) %></td>
            <td><%= HtmlUtil.escape((String) preparacion.get("fecha_original")) %></td>
            <td><%= HtmlUtil.escape((String) preparacion.get("total")) %></td>
            <td><% if ("PENDIENTE".equals(estadoPreparacion)) { %>Pendiente de confirmaci&oacute;n del autorizador
                <% } else if ("CONFIRMADA".equals(estadoPreparacion)) { %>Confirmada para registrar
                <% } else { %><%= HtmlUtil.escape(estadoPreparacion) %><% } %></td>
        </tr>
        <tr><th>Original</th><td colspan="4">
            <% if (preparacion.get("nombre_interno") != null && preparacion.get("carpeta_original") != null
                    && preparacion.get("version_original") != null) {
                String urlPreparada = themeDisplay.getPathMain() + "/document_library/get_file?folderId="
                        + java.net.URLEncoder.encode((String) preparacion.get("carpeta_original"), "UTF-8")
                        + "&name=" + java.net.URLEncoder.encode((String) preparacion.get("nombre_interno"), "UTF-8")
                        + "&version=" + java.net.URLEncoder.encode((String) preparacion.get("version_original"), "UTF-8"); %>
                <a href="<%= HtmlUtil.escape(urlPreparada) %>"><%= HtmlUtil.escape((String) preparacion.get("documento_origen")) %>
                    (v<%= HtmlUtil.escape((String) preparacion.get("version_original")) %>)</a>
            <% } else { %><%= HtmlUtil.escape((String) preparacion.get("documento_origen")) %><% } %></td></tr>
        <tr><th>Preparada por</th><td colspan="4"><%= HtmlUtil.escape((String) preparacion.get("usuario")) %>,
            <%= HtmlUtil.escape((String) preparacion.get("fecha_preparacion")) %></td></tr>
        <% if (preparacion.get("confirmado_usr") != null) { %>
        <tr><th>Confirmada por</th><td colspan="4"><%= HtmlUtil.escape((String) preparacion.get("confirmado_usr")) %>,
            <%= HtmlUtil.escape((String) preparacion.get("confirmado_fecha")) %></td></tr>
        <% } %>
    </table>
    <% if ("CONFIRMADA".equals(estadoPreparacion)) { %>
    <form method="post" action="<%= conciliarOrdenes %>" onsubmit="this.elements['<portlet:namespace />retomar'].disabled=true;">
        <input type="hidden" name="<portlet:namespace />cmd" value="retomar" />
        <input type="hidden" name="<portlet:namespace />id_preparacion" value="<%= HtmlUtil.escape((String) preparacion.get("id_preparacion")) %>" />
        <input type="hidden" name="<portlet:namespace />id_requerimiento_compra" value="<%= HtmlUtil.escape(reqPreparado) %>" />
        <input type="hidden" name="<portlet:namespace />compras_save_token" value="<%= HtmlUtil.escape(tokenOrdenes) %>" />
        <input type="submit" name="<portlet:namespace />retomar" value="Retomar para registrar" />
    </form>
    <% } %>
    <% if ("PENDIENTE".equals(estadoPreparacion) || "CONFIRMADA".equals(estadoPreparacion)) { %>
    <form method="post" action="<%= conciliarOrdenes %>" onsubmit="this.elements['<portlet:namespace />retirar'].disabled=true;">
        <input type="hidden" name="<portlet:namespace />cmd" value="retirar" />
        <input type="hidden" name="<portlet:namespace />id_preparacion" value="<%= HtmlUtil.escape((String) preparacion.get("id_preparacion")) %>" />
        <input type="hidden" name="<portlet:namespace />id_requerimiento_compra" value="<%= HtmlUtil.escape(reqPreparado) %>" />
        <input type="hidden" name="<portlet:namespace />compras_save_token" value="<%= HtmlUtil.escape(tokenOrdenes) %>" />
        <label for="<portlet:namespace />motivo_retiro">Motivo del retiro</label>
        <input type="text" id="<portlet:namespace />motivo_retiro" name="<portlet:namespace />motivo_retiro" maxlength="500" size="55" />
        <input type="submit" name="<portlet:namespace />retirar" value="Retirar preparaci&oacute;n" />
    </form>
    <% } %>
</fieldset>
<% } %>
<% if (historialPreparaciones != null && !historialPreparaciones.isEmpty()) { %>
<fieldset class="block-labels">
    <legend>Historial de conciliaciones del n&uacute;mero consultado</legend>
    <table class="lfr-table">
        <tr><th>Requerimiento / RP</th><th>Original y total</th><th>Preparada por</th><th>Confirmada por</th><th>Resultado</th></tr>
        <% for (Object elementoHistorial : historialPreparaciones) {
            java.util.Map version = (java.util.Map) elementoHistorial;
            boolean retirada = "RETIRADA".equals(version.get("estado_preparacion")); %>
        <tr>
            <td><%= HtmlUtil.escape((String) version.get("id_requerimiento")) %> / <%= HtmlUtil.escape((String) version.get("id_rp")) %></td>
            <td><%= HtmlUtil.escape((String) version.get("documento_origen")) %> (v<%= HtmlUtil.escape((String) version.get("version_original")) %>)<br />
                <%= HtmlUtil.escape((String) version.get("total")) %></td>
            <td><%= HtmlUtil.escape((String) version.get("usuario")) %><br /><%= HtmlUtil.escape((String) version.get("fecha_preparacion")) %></td>
            <td><% if (version.get("confirmado_usr") != null) { %><%= HtmlUtil.escape((String) version.get("confirmado_usr")) %><br />
                <%= HtmlUtil.escape((String) version.get("confirmado_fecha")) %><% } else { %>Sin confirmaci&oacute;n<% } %></td>
            <td><%= retirada ? "Retirada" : "Registrada" %> por <%= HtmlUtil.escape((String) version.get(retirada ? "retirado_usr" : "registrado_usr")) %><br />
                <%= HtmlUtil.escape((String) version.get(retirada ? "retirado_fecha" : "registrado_fecha")) %>
                <% if (retirada) { %><br />Motivo: <%= HtmlUtil.escape((String) version.get("motivo_retiro")) %><% } %></td>
        </tr>
        <% } %>
    </table>
</fieldset>
<% } %>
<% if (lote != null) { boolean seleccionable = false; %>
<form method="post" action="<%= conciliarOrdenes %>" onsubmit="this.elements['<portlet:namespace />aplicar'].disabled=true;">
    <input type="hidden" name="<portlet:namespace />cmd" value="registrar" />
    <input type="hidden" name="<portlet:namespace />lote" value="<%= HtmlUtil.escape(lote.token) %>" />
    <input type="hidden" name="<portlet:namespace />compras_save_token" value="<%= HtmlUtil.escape(tokenOrdenes) %>" />
    <fieldset class="block-labels">
        <legend>Resultado por expediente</legend>
        <table class="lfr-table">
            <tr><th>Incluir</th><th>Fila</th><th>OC externa</th><th>Requerimiento</th><th>RP</th><th>Proveedor y producto del seguimiento</th><th>Original y total</th><th>Resultado</th></tr>
            <% for (ConciliacionOrdenExterna fila : lote.filas) { %>
            <tr><td><% if (fila.aplicable) { seleccionable = true; %>
                <input type="checkbox" name="<portlet:namespace />orden_seleccionada" value="<%= fila.numero %>" title="Seleccionar OC externa <%= fila.numero %>" />
            <% } %></td><td><%= fila.fila %></td><td><%= fila.numero %></td><td><% if (fila.requerimiento > 0) {
                PortletURL reqExternoURL = renderResponse.createRenderURL();
                reqExternoURL.setWindowState(LiferayWindowState.MAXIMIZED);
                reqExternoURL.setParameter("struts_action", "/compras/ver_requerimiento");
                reqExternoURL.setParameter("id_requerimiento_compra", String.valueOf(fila.requerimiento)); %>
                <a href="<%= HtmlUtil.escape(reqExternoURL.toString()) %>"><%= fila.requerimiento %></a>
            <% } %></td><td><%= fila.rp %></td>
            <td><%= HtmlUtil.escape(fila.proveedor == null ? "" : fila.proveedor) %><br /><%= HtmlUtil.escape(fila.producto == null ? "" : fila.producto) %></td>
            <td><% if (fila.nombreInternoOriginal != null) {
                String urlOriginal = themeDisplay.getPathMain() + "/document_library/get_file?folderId=" + fila.carpetaOriginal
                        + "&name=" + java.net.URLEncoder.encode(fila.nombreInternoOriginal, "UTF-8") + "&version=" + fila.versionOriginal; %>
                <a href="<%= HtmlUtil.escape(urlOriginal) %>"><%= HtmlUtil.escape(fila.original) %> (v<%= HtmlUtil.escape(fila.versionOriginal) %>)</a>
                <% } else { %><%= HtmlUtil.escape(fila.original == null ? "" : fila.original) %><% } %><br /><%= fila.total == null ? "" : fila.total.toPlainString() %></td>
            <td><%= HtmlUtil.escape(fila.resultado) %>
            <% if (fila.aplicable && fila.necesitaMotivo()) { %>
                <div>Detalle del original cotejado con el requerimiento: <%= HtmlUtil.escape(fila.detalleOriginal()) %></div>
                <label for="<portlet:namespace />motivo_oc_<%= fila.numero %>">Motivo para conciliar con este original</label>
                <input id="<portlet:namespace />motivo_oc_<%= fila.numero %>" name="<portlet:namespace />motivo_oc_<%= fila.numero %>" type="text" maxlength="500" size="35" />
            <% } %></td></tr>
            <% } %>
        </table>
        <% if (seleccionable) { %>
        <label><input type="checkbox" name="<portlet:namespace />original_verificado" value="1" />
            Verifiqu&eacute; identidad, fecha, productos e importes de las OC seleccionadas contra sus originales.</label>
        <input type="submit" name="<portlet:namespace />aplicar" value="Aplicar seleccionadas" />
        <% } %>
    </fieldset>
</form>
<% } } else { %><div class="portlet-msg-error">Se requiere permiso de ABM de Compras.</div><% } %>
<a href="<%= volverOrdenes %>">Volver a &oacute;rdenes de compra</a>
