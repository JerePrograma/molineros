<%--
Responsabilidad:
    Muestra al pie la auditoria persistida del requerimiento de compra.
Incluido desde:
    requerimiento_compra_edicion_ensamblado.jsp, requerimiento_compra_consulta_ensamblado.jsp
Referencia legacy:
    /html/portlet/prestadores/view_prestador.jsp, bloque prestador_auditoria.
Pantallas o estados de uso:
    Edicion y consulta de requerimientos existentes; no muestra datos en alta.
Entradas requeridas:
    El bean publicado por requerimiento_compra_contexto_publicacion_componente.jsp.
Atributos de request consumidos:
    El requerimiento, permiso ABM, disponibilidad y filas del historial de cotizacion.
Parametros consumidos:
    Ninguno.
IDs o funciones JavaScript expuestos:
    compras_auditoria, con namespace del portlet.
Efectos secundarios:
    Solo presenta datos del bean; no consulta ni modifica persistencia o sesion.
--%>
<%@ include file="/html/portlet/compras/requerimientos/partials/runtime/requerimiento_compra_runtime_inicializacion_componente.jsp" %>

<div id="<portlet:namespace />rectificacionRegion_auditoria">

<%
RequerimientoCompra requerimientoAuditoria =
        (RequerimientoCompra) request.getAttribute("compras.requerimiento.req");

SimpleDateFormat sdf2 = new SimpleDateFormat("dd/MM/yyyy HH:mm");

if (requerimientoAuditoria != null
        && requerimientoAuditoria.getIdRequerimientoCompra() > 0) {
%>

    <%
    java.util.List<java.util.Map<String, String>> reaperturasCotizacion =
            (java.util.List<java.util.Map<String, String>>) renderRequest.getAttribute("compras.reaperturasCotizacion");
    java.util.List<java.util.Map<String, String>> cambiosRenglon =
            (java.util.List<java.util.Map<String, String>>) renderRequest.getAttribute("compras.cambiosRenglon");
    boolean hayReaperturas = reaperturasCotizacion != null && !reaperturasCotizacion.isEmpty();
    boolean hayCambiosRenglon = cambiosRenglon != null && !cambiosRenglon.isEmpty();
    boolean errorReaperturas = Boolean.TRUE.equals(renderRequest.getAttribute("compras.reaperturasCotizacionError"));
    boolean errorRenglones = Boolean.TRUE.equals(renderRequest.getAttribute("compras.cambiosRenglonError"));
    boolean errorHistorial = Boolean.TRUE.equals(renderRequest.getAttribute("compras.historialCotizacionError"));
    boolean consultarHistorial = Boolean.TRUE.equals(renderRequest.getAttribute("compras.historialCotizacionDisponible")) || errorHistorial;
    if (Boolean.TRUE.equals(request.getAttribute("compras.requerimiento.puedeABM"))
            && (consultarHistorial || hayReaperturas || hayCambiosRenglon || errorReaperturas || errorRenglones)) {
    %>
        <div id="<portlet:namespace />historialReaperturas">
            <% if (consultarHistorial) {
                PortletURL historialCotizacionURL = renderResponse.createRenderURL();
                historialCotizacionURL.setWindowState(WindowState.MAXIMIZED);
                historialCotizacionURL.setParameter("struts_action", "/compras/ver_requerimiento");
                historialCotizacionURL.setParameter("id_requerimiento_compra", String.valueOf(requerimientoAuditoria.getIdRequerimientoCompra()));
                historialCotizacionURL.setParameter("ver_reaperturas_cotizacion", "true");
            %>
                <a href="<%= historialCotizacionURL.toString() %>#<portlet:namespace />historialReaperturas">Ver historial de cotizaci&oacute;n</a>
            <% } %>
            <% if (errorHistorial) { %>
                <p class="portlet-msg-error">No se pudo consultar si hay historial de cotizaci&oacute;n.</p>
            <% } %>
            <% if (errorReaperturas) { %>
                <p class="portlet-msg-error">No se pudo consultar el historial de reaperturas.</p>
            <% } else if (hayReaperturas) { %>
                <table class="lfr-table">
                    <caption>Reaperturas de cotizaci&oacute;n</caption>
                    <thead><tr><th>Fecha</th><th>Usuario</th><th>ID prestador anterior</th><th>Motivo</th></tr></thead>
                    <tbody>
                    <% for (java.util.Map<String, String> reapertura : reaperturasCotizacion) { %>
                        <tr>
                            <td><%= HtmlUtil.escape(reapertura.get("fecha")) %></td>
                            <td><%= HtmlUtil.escape(reapertura.get("usuario")) %></td>
                            <td><%= reapertura.get("prestadores") == null ? "" : HtmlUtil.escape(reapertura.get("prestadores")) %></td>
                            <td><%= HtmlUtil.escape(reapertura.get("motivo")) %></td>
                        </tr>
                    <% } %>
                    </tbody>
                </table>
            <% } %>
            <% if (errorRenglones) { %>
                <p class="portlet-msg-error">No se pudo consultar el historial de renglones.</p>
            <% } else if (hayCambiosRenglon) { %>
                <table class="lfr-table">
                    <caption>Cambios comerciales de rengl&oacute;n</caption>
                    <thead><tr><th>Fecha</th><th>Usuario</th><th>Operaci&oacute;n</th><th>Rengl&oacute;n anterior</th><th>Rengl&oacute;n nuevo</th><th>Motivo</th><th>Invitaciones con env&iacute;o previo registrado</th></tr></thead>
                    <tbody>
                    <% for (java.util.Map<String, String> cambio : cambiosRenglon) {
                        String operacion = cambio.get("operacion");
                        String invitaciones = cambio.get("invitacionesPrevias"); %>
                        <tr>
                            <td><%= HtmlUtil.escape(cambio.get("fecha")) %></td>
                            <td><%= HtmlUtil.escape(cambio.get("usuario")) %></td>
                            <td><%= "ALTA".equals(operacion) ? "Alta" : "REPOSICION".equals(operacion) ? "Reposici&oacute;n"
                                    : "SUSTITUCION".equals(operacion) ? "Sustituci&oacute;n" : "Cambio sin clasificar" %></td>
                            <td><%= cambio.get("anterior") == null ? "&mdash;" : HtmlUtil.escape(cambio.get("anterior")) %></td>
                            <td><%= HtmlUtil.escape(cambio.get("nuevo")) %></td>
                            <td><%= HtmlUtil.escape(cambio.get("motivo")) %></td>
                            <td><%= invitaciones == null ? "Sin informaci&oacute;n hist&oacute;rica"
                                    : invitaciones.length() == 0 ? "Sin env&iacute;os previos registrados" : HtmlUtil.escape(invitaciones) %></td>
                        </tr>
                    <% } %>
                    </tbody>
                </table>
            <% } %>
        </div>
    <% } %>
    <div align="center">
        <table class="lfr-table"
               style="border-collapse: separate; border-spacing: 5px;">

            <tr>
                <td colspan="12"><hr /></td>
            </tr>

            <tr>
                <td colspan="12">
                    <div align="center"
                         id="<portlet:namespace />compras_auditoria">

                        <table style="font-size:8;">
                            <tr>

                                <td>
                                    <label>Alta Usuario:</label>
                                </td>
                                <td>
                                    <%= requerimientoAuditoria.getAltaUsr() != null
                                        ? requerimientoAuditoria.getAltaUsr()
                                        : "" %>
                                </td>

                                <td>
                                    <label>Alta Fecha:</label>
                                </td>
                                <td>
                                    <%= requerimientoAuditoria.getAltaFecha() != null
                                        ? sdf2.format(requerimientoAuditoria.getAltaFecha())
                                        : "" %>
                                </td>

                                <td>
                                |
                                </td>

                                <td>
                                    <label>Modi Usuario:</label>
                                </td>
                                <td>
                                    <%= requerimientoAuditoria.getModiUsr() != null
                                        ? requerimientoAuditoria.getModiUsr()
                                        : "" %>
                                </td>

                                <td>
                                    <label>Modi Fecha:</label>
                                </td>
                                <td>
                                    <%= requerimientoAuditoria.getModiFecha() != null
                                        ? sdf2.format(requerimientoAuditoria.getModiFecha())
                                        : "" %>
                                </td>

                                <td>
                                |
                                </td>

                                <td>
                                    <label>Baja Usuario:</label>
                                </td>
                                <td>
                                    <%= requerimientoAuditoria.getBajaUsr() != null
                                        ? requerimientoAuditoria.getBajaUsr()
                                        : "" %>
                                </td>

                                <td>
                                    <label>Baja Fecha:</label>
                                </td>
                                <td>
                                    <%= requerimientoAuditoria.getBajaFecha() != null
                                        ? sdf2.format(requerimientoAuditoria.getBajaFecha())
                                        : "" %>
                                </td>

                            </tr>
                        </table>

                    </div>
                </td>
            </tr>

        </table>
    </div>

<% } %>

</div>
