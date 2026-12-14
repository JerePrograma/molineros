<%@ include file="/html/portlet/compras/init.jsp" %>
<%@ page import="ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto" %>
<%@ page import="ar.com.ospim.compras.requerimientos.helper.CambioEmpresaCompraHelper" %>
<%@ page import="ar.com.ospim.compras.requerimientos.helper.CambioEmpresaCompraHelper.Formulario" %>
<%@ page import="ar.com.ospim.compras.requerimientos.helper.CambioEmpresaCompraHelper.Propuesta" %>
<%@ page import="java.math.BigDecimal" %>
<%@ page import="java.util.Map" %>
<%!
private String compraEmpresaDato(String texto) {
    return texto == null ? "" : HtmlUtil.escape(texto);
}
private String compraEmpresaImporte(String texto) {
    return texto == null ? "Sin registrar" : HtmlUtil.escape(texto);
}
%>
<% boolean rectificacionPopup = ar.com.ospim.compras.requerimientos.action.RectificacionCompraPopup.esPopup(renderRequest); %>
<portlet:actionURL var="cambiarEmpresaURL" windowState="<%= rectificacionPopup ? LiferayWindowState.EXCLUSIVE.toString() : WindowState.MAXIMIZED.toString() %>">
    <portlet:param name="rectificacion_popup" value='<%= rectificacionPopup ? "1" : "0" %>' />
    <portlet:param name="struts_action" value="/compras/rectificar_empresa_adjudicada" />
</portlet:actionURL>
<%
int idEmpresaReq = ParamUtil.getInteger(renderRequest, "id_requerimiento_compra");
Formulario datosEmpresa = (Formulario) renderRequest.getAttribute("formularioEmpresa");
Propuesta vistaEmpresa = (Propuesta) renderRequest.getAttribute("vistaEmpresa");
String errorEmpresa = (String) renderRequest.getAttribute("errorEmpresa");
Map<String,String> resultadoEmpresa = (Map<String,String>) renderRequest.getAttribute("resultadoEmpresa");
String tokenEmpresa = (String) renderRequest.getAttribute("COMPRAS_SAVE_TOKEN");
%>
<% boolean rectificarOfertasEmpresa = "1".equals(ParamUtil.getString(renderRequest, "rectificar_cotizaciones"));
request.setAttribute("compras.rectificacion.operacion", rectificarOfertasEmpresa ? "COTIZACIONES" : "EMPRESA"); %>
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_rectificacion_cabecera.jspf" %>
<% if (!rectificacionPopup && !rectificarOfertasEmpresa) { %><h3>Rectificar empresa adjudicada - Requerimiento <%= idEmpresaReq %></h3><% } %>
<% if (errorEmpresa != null) { %>
    <div class="portlet-msg-error"><%= compraEmpresaDato(errorEmpresa) %></div>
<% }
if (rectificarOfertasEmpresa) { %>
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_rectificar_cotizacion_empresa.jspf" %>
<% } else if (resultadoEmpresa != null) { %>
    <div class="portlet-msg-info">Solicitud <%= compraEmpresaDato(resultadoEmpresa.get("id_solicitud")) %>.
    <% if ("PENDIENTE".equals(resultadoEmpresa.get("situacion"))) { %>
        Pendiente de <%= compraEmpresaDato(resultadoEmpresa.get("area")) %>.
        <%= compraEmpresaDato(resultadoEmpresa.get("consecuencia")) %> Puede retomarla desde el historial del requerimiento.
    <% } else { %>
        Se registró el cambio de empresa.
        <% if (resultadoEmpresa.get("id_orden_nueva") != null && !"0".equals(resultadoEmpresa.get("id_orden_nueva"))) { %>
            OC de reemplazo <%= compraEmpresaDato(resultadoEmpresa.get("id_orden_nueva")) %>.
        <% } %>
    <% } %></div>
<% }
if (datosEmpresa != null && tokenEmpresa != null) {
Map<String,String> camposEmpresa = (Map<String,String>) renderRequest.getAttribute("transcripcionEmpresa");
if (camposEmpresa == null) {
    camposEmpresa = datosEmpresa.transcripcion;
}
String docElegido = vistaEmpresa == null ? camposEmpresa.get("documento") : String.valueOf(vistaEmpresa.documento);
String motivoEmpresa = vistaEmpresa == null ? camposEmpresa.get("motivo") : vistaEmpresa.motivo;
%>
<fieldset class="block-labels"><legend>Adjudicación vigente</legend>
    <p>Presupuesto <%= datosEmpresa.anterior.getIdRequerimientoPresupuesto() %> &mdash;
    <%= compraEmpresaDato(CambioEmpresaCompraHelper.empresa(datosEmpresa.anterior)) %></p>
</fieldset>
<% if (datosEmpresa.alternativas.isEmpty()) { %>
    <div class="portlet-msg-info">Para rectificar, asocie primero el presupuesto de la otra empresa al requerimiento.</div>
<% } else if (vistaEmpresa == null) { %>
<form action="<%= cambiarEmpresaURL %>" method="post" class="uniForm">
    <input type="hidden" name="<portlet:namespace />cmd" value="revisar" />
    <input type="hidden" name="<portlet:namespace />id_requerimiento_compra" value="<%= idEmpresaReq %>" />
    <input type="hidden" name="<portlet:namespace />compras_save_token" value="<%= compraEmpresaDato(tokenEmpresa) %>" />
    <fieldset class="block-labels"><legend>Presupuesto propuesto</legend>
        <table class="lfr-table">
        <% for (RequerimientoCompraPresupuesto docEmpresa : datosEmpresa.alternativas) {
            int docIdEmpresa = docEmpresa.getIdRequerimientoPresupuesto().intValue();
        %><tr>
            <td><input type="radio" name="<portlet:namespace />documento" value="<%= docIdEmpresa %>"
                    id="<portlet:namespace />empresaDoc<%= docIdEmpresa %>" <%= String.valueOf(docIdEmpresa).equals(docElegido) ? "checked=\"checked\"" : "" %> />
            <label for="<portlet:namespace />empresaDoc<%= docIdEmpresa %>"><%= compraEmpresaDato(CambioEmpresaCompraHelper.empresa(docEmpresa)) %></label></td>
            <td>Presupuesto <%= docIdEmpresa %>
            <% if (docEmpresa.getDlFileUuid() != null && docEmpresa.getDlGroupId() != null) {
                String enlaceEmpresa = themeDisplay.getPathMain() + "/document_library/get_file?uuid="
                    + java.net.URLEncoder.encode(docEmpresa.getDlFileUuid(), "UTF-8") + "&groupId=" + docEmpresa.getDlGroupId();
            %> <a href="<%= HtmlUtil.escape(enlaceEmpresa) %>" target="_blank" rel="noopener noreferrer">Ver archivo</a><% } %></td>
        </tr><% } %>
        </table>
    </fieldset>
    <fieldset class="block-labels"><legend>Importes del presupuesto</legend>
        <table class="lfr-table"><thead><tr><th>Renglón</th><th>Descripción</th><th>Cantidad solicitada</th>
        <th>Cantidad anterior</th><th>Unitario anterior</th><th>Unitario propuesto</th></tr></thead><tbody>
        <% for (Map<String,String> renglonEmpresa : datosEmpresa.detalles) {
            String idDetalleEmpresa = renglonEmpresa.get("id_detalle");
            String precioEmpresa = camposEmpresa.get(idDetalleEmpresa);
            if (vistaEmpresa != null && vistaEmpresa.unitarios.get(Integer.valueOf(idDetalleEmpresa)) != null) {
                precioEmpresa = vistaEmpresa.unitarios.get(Integer.valueOf(idDetalleEmpresa)).toPlainString();
            }
        %><tr>
            <td><%= compraEmpresaDato(idDetalleEmpresa) %><input type="hidden" name="<portlet:namespace />renglon" value="<%= compraEmpresaDato(idDetalleEmpresa) %>" /></td>
            <td><%= compraEmpresaDato(renglonEmpresa.get("descripcion")) %></td>
            <td><%= compraEmpresaDato(renglonEmpresa.get("cantidad")) %></td>
            <td><%= compraEmpresaImporte(renglonEmpresa.get("cantidad_anterior")) %></td>
            <td><%= compraEmpresaImporte(renglonEmpresa.get("unitario_anterior")) %></td>
            <td><input type="text" title="Precio unitario del renglón <%= compraEmpresaDato(idDetalleEmpresa) %>" size="14"
                name="<portlet:namespace />unitario_<%= compraEmpresaDato(idDetalleEmpresa) %>" value="<%= compraEmpresaDato(precioEmpresa) %>" /></td>
        </tr><% } %></tbody></table>
        <label for="<portlet:namespace />motivoEmpresa">Motivo de la rectificación</label>
        <textarea rows="3" cols="68" name="<portlet:namespace />motivo" id="<portlet:namespace />motivoEmpresa"><%= compraEmpresaDato(motivoEmpresa) %></textarea>
        <div><input type="submit" value="Revisar importes e impacto" /></div>
    </fieldset>
</form>
<% }
if (vistaEmpresa != null) {
    String pdfEmpresa = themeDisplay.getPathMain() + "/document_library/get_file?folderId=" + vistaEmpresa.carpeta
        + "&name=" + java.net.URLEncoder.encode(vistaEmpresa.nombreArchivo,"UTF-8")
        + "&version=" + java.net.URLEncoder.encode(vistaEmpresa.version,"UTF-8");
%>
<portlet:renderURL var="editarRevisionEmpresaURL" windowState="<%= rectificacionPopup ? LiferayWindowState.EXCLUSIVE.toString() : WindowState.MAXIMIZED.toString() %>">
    <portlet:param name="rectificacion_popup" value='<%= rectificacionPopup ? "1" : "0" %>' />
    <portlet:param name="struts_action" value="/compras/rectificar_empresa_adjudicada" />
    <portlet:param name="id_requerimiento_compra" value="<%= String.valueOf(idEmpresaReq) %>" />
    <portlet:param name="revision_empresa" value="<%= vistaEmpresa.token %>" />
    <portlet:param name="editar_empresa" value="true" />
</portlet:renderURL>
<form method="post" action="<%= cambiarEmpresaURL %>">
    <fieldset class="block-labels"><legend>Revisión para confirmar</legend>
        <p>De <%= compraEmpresaDato(vistaEmpresa.empresaAnterior) %> a <%= compraEmpresaDato(vistaEmpresa.empresaNueva) %>.
        <a href="<%= HtmlUtil.escape(pdfEmpresa) %>" target="_blank" rel="noopener noreferrer">Presupuesto <%= vistaEmpresa.documento %>, versión <%= compraEmpresaDato(vistaEmpresa.version) %></a></p>
        <table class="lfr-table"><thead><tr><th>Renglón</th><th>Descripción</th><th>Cantidad</th><th>Unitario</th><th>Subtotal</th></tr></thead><tbody>
        <% for (Map<String,String> lineaEmpresa : vistaEmpresa.detalleRevisado) {
            Integer lineaId = Integer.valueOf(lineaEmpresa.get("id_detalle"));
            int cantidadEmpresa = vistaEmpresa.cantidades.get(lineaId).intValue();
            BigDecimal unitarioEmpresa = vistaEmpresa.unitarios.get(lineaId);
        %><tr><td><%= lineaId %></td><td><%= compraEmpresaDato(lineaEmpresa.get("descripcion")) %></td>
            <td><%= cantidadEmpresa %></td><td><%= unitarioEmpresa.toPlainString() %></td>
            <td><%= unitarioEmpresa.multiply(BigDecimal.valueOf(cantidadEmpresa)).toPlainString() %></td></tr><% } %></tbody></table>
        <p><strong>Total propuesto <%= vistaEmpresa.total.toPlainString() %></strong></p>
        <p>Motivo: <%= compraEmpresaDato(vistaEmpresa.motivo) %></p>
        <% if (vistaEmpresa.area != null && vistaEmpresa.area.length() > 0) { %>
            <p>Pendiente de <%= compraEmpresaDato(vistaEmpresa.area) %>.</p>
        <% } %>
        <p><%= compraEmpresaDato(vistaEmpresa.consecuencia) %></p>
        <input type="hidden" name="<portlet:namespace />cmd" value="confirmar" />
        <input type="hidden" name="<portlet:namespace />id_requerimiento_compra" value="<%= idEmpresaReq %>" />
        <input type="hidden" name="<portlet:namespace />revision_empresa" value="<%= compraEmpresaDato(vistaEmpresa.token) %>" />
        <input type="hidden" name="<portlet:namespace />compras_save_token" value="<%= compraEmpresaDato(tokenEmpresa) %>" />
        <label><input type="checkbox" name="<portlet:namespace />verificado" value="1" /> Verifiqué los importes de esta revisión contra la versión indicada del presupuesto.</label>
        <input type="submit" value="Confirmar revisión" />
        <a class="compras-rectificacion-enlace" href="<%= editarRevisionEmpresaURL %>">Volver a editar los importes</a>
    </fieldset>
</form>
<% }
} %>

<% if (datosEmpresa != null && datosEmpresa.historial != null && !datosEmpresa.historial.isEmpty()) { %>
<p><a href="#" class="compras-rectificacion-historial" aria-expanded="false">Consultar cambios de empresa</a></p>
<fieldset class="block-labels compras-historial-rectificacion" style="display:none;">
    <legend>Cambios de empresa</legend>
    <table class="lfr-table">
        <tr><th>Solicitud</th><th>Empresa anterior</th><th>Empresa propuesta</th><th>Respaldo y motivo</th><th>Resultado</th></tr>
        <% for (Map<String,String> registroEmpresa : datosEmpresa.historial) {
            String estadoSolicitud = registroEmpresa.get("situacion");
            boolean pendienteEmpresa = "PENDIENTE".equals(estadoSolicitud); %>
        <tr>
            <td><%= compraEmpresaDato(registroEmpresa.get("id_solicitud")) %><br />
                <%= compraEmpresaDato(registroEmpresa.get("fecha")) %><br /><%= compraEmpresaDato(registroEmpresa.get("usuario")) %></td>
            <td><%= compraEmpresaDato(registroEmpresa.get("empresa_anterior")) %><br />
                <%= compraEmpresaDato(registroEmpresa.get("cuit_anterior")) %> / <%= compraEmpresaDato(registroEmpresa.get("sucursal_anterior")) %><br />
                Total <%= compraEmpresaImporte(registroEmpresa.get("total_anterior")) %></td>
            <td><%= compraEmpresaDato(registroEmpresa.get("empresa_nueva")) %><br />
                <%= compraEmpresaDato(registroEmpresa.get("cuit_nuevo")) %> / <%= compraEmpresaDato(registroEmpresa.get("sucursal_nueva")) %><br />
                Total <%= compraEmpresaImporte(registroEmpresa.get("total_nuevo")) %></td>
            <td>Presupuesto <%= compraEmpresaDato(registroEmpresa.get("id_nuevo")) %>, versi&oacute;n <%= compraEmpresaDato(registroEmpresa.get("version_pdf")) %><br />
                <%= compraEmpresaDato(registroEmpresa.get("motivo")) %></td>
            <td><%= compraEmpresaDato(estadoSolicitud) %><br /><%= compraEmpresaDato(registroEmpresa.get("consecuencia")) %>
                <% if (pendienteEmpresa) {
                    PortletURL retomarEmpresaURL = renderResponse.createRenderURL();
                    if (rectificacionPopup) { retomarEmpresaURL.setWindowState(LiferayWindowState.EXCLUSIVE);retomarEmpresaURL.setParameter("rectificacion_popup","1"); }
                    retomarEmpresaURL.setParameter("struts_action", "/compras/rectificar_empresa_adjudicada");
                    retomarEmpresaURL.setParameter("id_requerimiento_compra", String.valueOf(idEmpresaReq));
                    retomarEmpresaURL.setParameter("id_solicitud", registroEmpresa.get("id_solicitud")); %>
                    <br /><a class="compras-rectificacion-enlace" href="<%= HtmlUtil.escape(retomarEmpresaURL.toString()) %>">Retomar solicitud</a>
                <% } %>
                <% if (registroEmpresa.get("id_orden_anterior") != null) { %>
                    <br />OC anterior <%= compraEmpresaDato(registroEmpresa.get("id_orden_anterior")) %>
                <% } if (registroEmpresa.get("id_orden_nueva") != null) { %>
                    / OC sustituta <%= compraEmpresaDato(registroEmpresa.get("id_orden_nueva")) %>
                <% } %>
            </td>
        </tr>
        <% if (registroEmpresa.get("detalle_visible") != null) { %>
        <tr><th>Renglones</th><td colspan="4"><%= compraEmpresaDato(registroEmpresa.get("detalle_visible")).replace("\n", "<br />") %></td></tr>
        <% } } %>
    </table>
</fieldset>
<% } %>

<% if (rectificacionPopup) { %><div class="compras-rectificacion-botones"><input type="button" class="compras-rectificacion-cerrar" value="Cerrar" /></div><% } %>
</div>
