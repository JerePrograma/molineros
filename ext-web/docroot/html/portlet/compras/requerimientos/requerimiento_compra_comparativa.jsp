<%@ include file="/html/portlet/compras/init.jsp" %>
<%@ page import="java.util.Map" %>
<%@ page import="ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa" %>
<%@ page import="ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativaDetalle" %>
<%@ page import="ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraComparativaHelper" %>
<%!
private String valorComparativa(Map<String, String> entrada, String clave, Object valor) {
    return HtmlUtil.escape(valorComparativaCrudo(entrada, clave, valor));
}
private List<String> opcionesComparativa(List<String> opciones, Object guardado, boolean rectificar) {
    String vigente = RequerimientoCompraComparativaHelper.texto(guardado);
    if (!rectificar || vigente.length() == 0 || opciones.contains(vigente)) return opciones;
    List<String> opcionesConVigente = new ArrayList<String>(opciones);
    opcionesConVigente.add(vigente);
    return opcionesConVigente;
}
private String condicionComparativa(Object valor, String unidad) {
    String texto = RequerimientoCompraComparativaHelper.texto(valor);
    return texto.length() == 0 ? "Sin informar" : HtmlUtil.escape(texto + unidad);
}
private String valorComparativaCrudo(Map<String, String> entrada, String clave, Object valor) {
    return entrada != null && entrada.containsKey(clave)
            ? RequerimientoCompraComparativaHelper.texto(entrada.get(clave)) : RequerimientoCompraComparativaHelper.texto(valor);
}
%>
<%
boolean rectificacionPopup = ar.com.ospim.compras.requerimientos.action.RectificacionCompraPopup.esPopup(renderRequest);
RequerimientoCompra comparativaReq = (RequerimientoCompra) renderRequest.getAttribute("comparativaRequerimiento");
List<RequerimientoCompraComparativa> comparativas =
        (List<RequerimientoCompraComparativa>) renderRequest.getAttribute("comparativas");
Map<String, String> comparativaEntrada =
        (Map<String, String>) renderRequest.getAttribute("comparativaEntrada");
boolean comparativaEditable = Boolean.TRUE.equals(renderRequest.getAttribute("comparativaEditable"));
boolean rectificarCotizaciones = Boolean.TRUE.equals(renderRequest.getAttribute("vistaRectificacionCotizacion"));
boolean comparativaOfertaRp = Boolean.TRUE.equals(renderRequest.getAttribute("comparativaOfertaRp"));
List<RequerimientoCompraComparativa> ofertasPendientesRp =
        (List<RequerimientoCompraComparativa>) renderRequest.getAttribute("comparativaOfertasPendientesRp");
List<RequerimientoCompraComparativa> proveedoresRp =
        (List<RequerimientoCompraComparativa>) renderRequest.getAttribute("comparativaProveedoresRp");
boolean comparativaExiste = Boolean.TRUE.equals(renderRequest.getAttribute("comparativaExiste"));
String comparativaError = (String) renderRequest.getAttribute("comparativaError");
List<RequerimientoCompraComparativa> comparativaInconsistencias =
        (List<RequerimientoCompraComparativa>) renderRequest.getAttribute("comparativaInconsistencias");
boolean comparativaPuedeReparar = Boolean.TRUE.equals(renderRequest.getAttribute("comparativaPuedeReparar"));
boolean comparativaPdfDisponible = Boolean.TRUE.equals(renderRequest.getAttribute("comparativaPdfDisponible"));
String comparativaAperturaToken = (String) renderRequest.getAttribute("comparativaAperturaToken");
String comparativaRecuperacionError = (String) renderRequest.getAttribute("comparativaRecuperacionError");
String comparativaArchivoActual = (String) renderRequest.getAttribute("comparativaArchivoActual");
Map<String, List<String>> comparativaOpciones = null;
boolean comparativaOpcionesDisponibles = true;
if (comparativaEditable) {
    try {
        comparativaOpciones = RequerimientoCompraComparativaHelper.cargarOpciones();
    } catch (ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper.ConfiguracionInvalidaException errorConfiguracion) {
        comparativaOpcionesDisponibles = false;
        comparativaError = errorConfiguracion.getMessage();
    }
}
%>
<div id="<portlet:namespace /><%= comparativaEditable && !comparativaOfertaRp ? "comparativaPrestadorContenido" : "comparativaContenido" %>">
<% boolean vistaRectificacionPopup = rectificarCotizaciones || Boolean.TRUE.equals(renderRequest.getAttribute("vistaRectificacionRenglon"))
        || Boolean.TRUE.equals(renderRequest.getAttribute("vistaCambioAdjudicado"));
if (vistaRectificacionPopup) {
    request.setAttribute("compras.rectificacion.operacion", rectificarCotizaciones ? "COTIZACIONES" :
            Boolean.TRUE.equals(renderRequest.getAttribute("vistaRectificacionRenglon")) ? "PRODUCTOS" : "ADJUDICACION"); %>
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_rectificacion_cabecera.jspf" %>
<% } %>
<% if (vistaRectificacionPopup && comparativaReq == null) { %>
<div class="portlet-msg-error"><%= HtmlUtil.escape(comparativaError == null ? "No se pudo consultar el requerimiento." : comparativaError) %></div>
<% } else if (Boolean.TRUE.equals(renderRequest.getAttribute("vistaRectificacionRenglon"))) { %>
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_rectificar_renglon.jspf" %>
<% } else if (Boolean.TRUE.equals(renderRequest.getAttribute("vistaCambioAdjudicado"))) { %>
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_cambio_adjudicado.jspf" %>
<% } else { %>
<style type="text/css">
    .compras-comparativa-campos > tbody > tr > td {
        padding: 6px 8px 6px 0;
        vertical-align: middle;
    }
    .compras-comparativa-campos > tbody > tr > .compras-celda-label {
        white-space: nowrap;
    }
    .compras-comparativa-campos > tbody > tr > .compras-celda-control {
        padding-right: 20px;
    }
    .compras-comparativa-campos > tbody > tr > td label {
        display: inline;
        margin: 0;
    }
</style>
<% if (comparativaError != null) { %>
    <div class="portlet-msg-error"><%= HtmlUtil.escape(comparativaError) %></div>
<% } %>
<% if (Boolean.TRUE.equals(renderRequest.getAttribute("comparativaGuardada"))) { %>
    <div class="portlet-msg-success">Comparativa guardada.</div>
<% } %>
<% if (!rectificarCotizaciones && Boolean.TRUE.equals(renderRequest.getAttribute("comparativaOfertaGuardada"))) { %>
    <div class="portlet-msg-success compras-oferta-guardada" role="status">Presupuesto guardado.</div>
<% } %>
<% if (renderRequest.getAttribute("comparativaReparada") != null) { %>
    <div class="portlet-msg-success">Comparativa corregida. Renglones retirados: <%= HtmlUtil.escape(String.valueOf(renderRequest.getAttribute("comparativaReparada"))) %>.</div>
<% } %>
<% if (Boolean.TRUE.equals(renderRequest.getAttribute("comparativaDocumentoRecuperado"))) { %>
    <div class="portlet-msg-success">Comparativa disponible en el requerimiento y en el RP.</div>
<% } %>
<% if (!comparativaEditable && comparativaRecuperacionError != null) { %>
    <div class="portlet-msg-info"><%= HtmlUtil.escape(comparativaRecuperacionError) %></div>
<% } %>
<% if (!comparativaEditable && comparativaAperturaToken != null && comparativaReq != null) {
    LiferayPortletURL abrirComparativaURL = (LiferayPortletURL) renderResponse.createActionURL();
    abrirComparativaURL.setEscapeXml(false);
    abrirComparativaURL.setWindowState(LiferayWindowState.EXCLUSIVE);
    abrirComparativaURL.setParameter("struts_action", "/compras/comparativa");
%>
    <form id="<portlet:namespace />abrirComparativaForm" action="<%= HtmlUtil.escape(abrirComparativaURL.toString()) %>" method="post">
        <input type="hidden" name="<portlet:namespace />cmd" value="ABRIR_COMPARATIVA" />
        <input type="hidden" name="<portlet:namespace />id_requerimiento_compra" value="<%= comparativaReq.getIdRequerimientoCompra() %>" />
        <input type="hidden" name="<portlet:namespace />comparativa_rp" value="<%= (Integer) renderRequest.getAttribute("comparativaRpDocumental") %>" />
        <input type="hidden" name="<portlet:namespace />compras_save_token" value="<%= HtmlUtil.escape(comparativaAperturaToken) %>" />
        <noscript><input type="submit" value="Ver Comparativa" /></noscript>
    </form>
<% } %>
<% if (comparativaReq != null && proveedoresRp != null && !proveedoresRp.isEmpty()) { %>
    <fieldset class="block-labels">
        <legend><%= rectificarCotizaciones ? "Cotizaciones del requerimiento" : "Carga de presupuestos" %></legend>
        <label for="<portlet:namespace />proveedorPresupuestoRp">Proveedor</label>
        <select id="<portlet:namespace />proveedorPresupuestoRp" class="compras-proveedor-oferta">
            <option value="">Seleccione el proveedor</option>
            <% for (RequerimientoCompraComparativa proveedorRp : proveedoresRp) {
                LiferayPortletURL editarOfertaRpURL = (LiferayPortletURL) renderResponse.createRenderURL();
                editarOfertaRpURL.setEscapeXml(false);
                editarOfertaRpURL.setWindowState(LiferayWindowState.EXCLUSIVE);
                editarOfertaRpURL.setParameter("struts_action", "/compras/comparativa");
                if (rectificarCotizaciones) {
                    editarOfertaRpURL.setParameter("rectificar_cotizaciones", "1");
                    editarOfertaRpURL.setParameter("rectificacion_popup", "1");
                } else {
                    editarOfertaRpURL.setParameter("comparativa_oferta_rp", "1");
                }
                editarOfertaRpURL.setParameter("id_requerimiento_compra", String.valueOf(comparativaReq.getIdRequerimientoCompra()));
                editarOfertaRpURL.setParameter("id_prestador", String.valueOf(proveedorRp.getIdPrestador()));
                editarOfertaRpURL.setParameter("comparativa_rp", String.valueOf(renderRequest.getAttribute("comparativaRpDocumental")));
                boolean pendiente = proveedorRp.getDetalles().isEmpty();
                for (RequerimientoCompraComparativaDetalle detalle : proveedorRp.getDetalles()) {
                    if (detalle.getIdDetalle() <= 0 || (detalle.getCantidad() == null) != (detalle.getImporteUnitario() == null)) {
                        pendiente = true;
                        break;
                    }
                }
                boolean proveedorActual = comparativaOfertaRp && comparativas != null && comparativas.size() == 1
                        && comparativas.get(0).getIdPrestador() == proveedorRp.getIdPrestador();
            %>
            <option value="<%= HtmlUtil.escape(editarOfertaRpURL.toString()) %>" <%= proveedorActual ? "selected=\"selected\"" : "" %>><%= HtmlUtil.escape(proveedorRp.getPrestador()) %><%= rectificarCotizaciones ? (proveedorRp.getIdComparativa() > 0 ? " (modificar)" : " (agregar)") : pendiente ? " (pendiente)" : "" %></option>
            <% } %>
        </select>
    </fieldset>
<% } %>
<% if (rectificarCotizaciones && comparativaError == null && (proveedoresRp == null || proveedoresRp.isEmpty())) { %>
    <div class="portlet-msg-info">El requerimiento no tiene prestadores disponibles para cotizar.</div>
<% } %>
<% if (comparativaPuedeReparar && comparativaReq != null && comparativaInconsistencias != null && !comparativaInconsistencias.isEmpty()) { %>
    <input type="button" value="Revisar prestaciones retiradas"
           onclick="jQuery('#<portlet:namespace />comparativaRetiradas').show(); jQuery(this).hide();" />
    <fieldset id="<portlet:namespace />comparativaRetiradas" class="block-labels" style="display:none;">
        <legend>Prestaciones fuera del requerimiento</legend>
        <p>Estas prestaciones ya est&aacute;n excluidas de la comparativa vigente. Puede eliminar sus renglones guardados de los presupuestos que se detallan abajo.</p>
        <table class="lfr-table" width="100%">
            <thead><tr><th>Proveedor</th><th>C&oacute;digo</th><th>Prestaci&oacute;n</th><th>Cantidad cotizada</th><th>Importe unitario neto</th><th>Subtotal</th><th>Situaci&oacute;n</th></tr></thead>
            <tbody>
            <% for (RequerimientoCompraComparativa inconsistencia : comparativaInconsistencias) {
                for (RequerimientoCompraComparativaDetalle fuera : inconsistencia.getDetalles()) { %>
                <tr>
                    <td><%= HtmlUtil.escape(inconsistencia.getPrestador()) %></td>
                    <td><%= HtmlUtil.escape(fuera.getCodigo()) %></td>
                    <td><%= HtmlUtil.escape(fuera.getPrestacion()) %> (ID <%= fuera.getIdPrestacion() %>)</td>
                    <td><%= valorComparativa(null, "", fuera.getCantidad()) %></td>
                    <td><%= valorComparativa(null, "", fuera.getImporteUnitario()) %></td>
                    <td><%= valorComparativa(null, "", fuera.getSubtotal()) %></td>
                    <td><%= fuera.isBajaReal() ? "Baja registrada" : "Sin baja comprobada" %></td>
                </tr>
            <% } } %>
            </tbody>
        </table>
        <%
            PortletURL repararComparativaURL = renderResponse.createActionURL();
            repararComparativaURL.setWindowState(WindowState.MAXIMIZED);
            repararComparativaURL.setParameter("struts_action", "/compras/comparativa");
        %>
        <form action="<%= repararComparativaURL.toString() %>" method="post" name="<portlet:namespace />repararComparativaForm"
              onsubmit="if (!confirm('Se eliminar&aacute;n los renglones hist&oacute;ricos mostrados. &iquest;Desea continuar?')) { return false; } document.getElementById('<portlet:namespace />repararComparativaBoton').disabled = true;">
            <input type="hidden" name="<portlet:namespace />cmd" value="REPARAR_COMPARATIVA" />
            <input type="hidden" name="<portlet:namespace />id_requerimiento_compra" value="<%= comparativaReq.getIdRequerimientoCompra() %>" />
            <input type="hidden" name="<portlet:namespace />compras_save_token" value="<%= HtmlUtil.escape((String) renderRequest.getAttribute("COMPRAS_SAVE_TOKEN")) %>" />
            <input type="hidden" name="<portlet:namespace />comparativa_firma_reparacion" value="<%= HtmlUtil.escape((String) renderRequest.getAttribute("comparativaFirmaReparacion")) %>" />
            <input type="hidden" name="<portlet:namespace />comparativa_confirmar_reparacion" value="SI" />
            <input type="submit" id="<portlet:namespace />repararComparativaBoton" value="Corregir comparativa" />
        </form>

    </fieldset>
<% } %>
<% if (comparativaReq != null && comparativas != null && (!rectificarCotizaciones || comparativaOfertaRp) && (!comparativaEditable || comparativaOpcionesDisponibles)) { %>
    <% if (!comparativaEditable) { %>
    <h3>Comparativa del requerimiento <%= comparativaReq.getIdRequerimientoCompra() %></h3>
        <% if (!comparativaExiste && !comparativaPdfDisponible && comparativaAperturaToken == null
                && comparativaRecuperacionError == null && comparativaError == null
                && (ofertasPendientesRp == null || ofertasPendientesRp.isEmpty())) { %>
        <div class="portlet-msg-info">Todavía no hay datos de comparativa guardados.</div>
        <% } %>
    <% } %>
        <% if (comparativaOfertaRp && comparativas.size() == 1) {
            LiferayPortletURL guardarOfertaRpURL = (LiferayPortletURL) renderResponse.createActionURL();
            guardarOfertaRpURL.setEscapeXml(false);
            guardarOfertaRpURL.setWindowState(LiferayWindowState.EXCLUSIVE);
            guardarOfertaRpURL.setParameter("struts_action", "/compras/comparativa");
            String comandoOferta = rectificarCotizaciones ? "RECTIFICAR_COTIZACION" : "GUARDAR_OFERTA_RP";
            guardarOfertaRpURL.setParameter("cmd", comandoOferta);
            if (rectificarCotizaciones) {
                guardarOfertaRpURL.setParameter("rectificacion_popup", "1");
                guardarOfertaRpURL.setParameter("rectificar_cotizaciones", "1");
                guardarOfertaRpURL.setParameter("id_requerimiento_compra", String.valueOf(comparativaReq.getIdRequerimientoCompra()));
            }
        %>
        <form class="compras-oferta-rp" action="<%= HtmlUtil.escape(guardarOfertaRpURL.toString()) %>" method="post" enctype="multipart/form-data">
            <input type="hidden" name="<portlet:namespace />cmd" value="<%= comandoOferta %>" />
            <input type="hidden" name="<portlet:namespace />id_requerimiento_compra" value="<%= comparativaReq.getIdRequerimientoCompra() %>" />
            <input type="hidden" name="<portlet:namespace />id_prestador" value="<%= comparativas.get(0).getIdPrestador() %>" />
            <input type="hidden" name="<portlet:namespace />comparativa_rp" value="<%= (Integer) renderRequest.getAttribute("comparativaRpDocumental") %>" />
            <input type="hidden" name="<portlet:namespace />comparativa_huella_documental" value="<%= HtmlUtil.escape((String) renderRequest.getAttribute("comparativaHuellaDocumental")) %>" />
            <input type="hidden" name="<portlet:namespace />compras_save_token" value="<%= HtmlUtil.escape((String) renderRequest.getAttribute("comparativaOfertaRpToken")) %>" />
            <% String presupuestoOfertaRpURL = (String) renderRequest.getAttribute("comparativaPresupuestoUrl"); %>
            <% if (rectificarCotizaciones && comparativas.get(0).getIdPrestador() == comparativaReq.getIdPrestadorAdjudicadoInt()) { %>
                <p class="portlet-msg-info">Esta oferta corresponde al prestador adjudicado. Para cambiar la adjudicaci&oacute;n, use Rectificar adjudicaci&oacute;n.</p>
            <% } %>
            <fieldset class="block-labels">
                <legend>Presupuesto en PDF</legend>
                <% if (presupuestoOfertaRpURL != null) { %>
                    <a href="<%= HtmlUtil.escape(presupuestoOfertaRpURL) %>" target="_blank" rel="noopener noreferrer">Ver PDF actual</a>
                <% } %>
                <label for="<portlet:namespace />archivoPresupuestoRp"><%= presupuestoOfertaRpURL == null ? "Adjuntar PDF" : "Cambiar PDF (opcional)" %></label>
                <input type="file" id="<portlet:namespace />archivoPresupuestoRp" name="<portlet:namespace />presupuesto_archivo"
                       accept="application/pdf,.pdf" <%= presupuestoOfertaRpURL == null ? "required=\"required\"" : "" %> />
            </fieldset>
        <% } else if (comparativaEditable && !comparativaOfertaRp) { %>
            <input type="hidden" name="<portlet:namespace />revision_oferta"
                   value="<%= HtmlUtil.escape((String)renderRequest.getAttribute("comparativaRevisionOferta")) %>" />
            <input type="hidden" id="<portlet:namespace />comparativaTieneArchivo"
                   value="<%= comparativaArchivoActual != null %>" />
        <% } %>
        <div <%= comparativaEditable ? "" : "style=\"max-height:550px;overflow:auto;\"" %>>
        <% for (RequerimientoCompraComparativa comparativa : comparativas) {
            if (!comparativaEditable && comparativa.getIdComparativa() == 0) {
                continue;
            }
            String sufijoComparativa = "_" + comparativa.getIdPrestador();
        %>
        <fieldset class="block-labels">
            <legend><%= HtmlUtil.escape(comparativa.getPrestador()) %>
                <% if (comparativa.getIdPrestador() == comparativaReq.getIdPrestadorAdjudicadoInt()) { %>
                    (Adjudicado)
                <% } %>
            </legend>
            <% if (comparativaEditable) { %>
            <input type="hidden" name="<portlet:namespace />prestador<%= sufijoComparativa %>"
                   value="<%= comparativa.getIdPrestador() %>" />
            <% } %>
            <table class="lfr-table compras-comparativa-campos" width="100%">
                <tr>
                    <td class="compras-celda-label"><label for="<portlet:namespace /><%= comparativaOfertaRp ? "fecha" : "fechaDia" %><%= sufijoComparativa %>">Fecha presupuesto</label></td>
                    <td class="compras-celda-control">
                        <% if (comparativaOfertaRp) { %>
                        <input type="text" id="<portlet:namespace />fecha<%= sufijoComparativa %>" name="<portlet:namespace />fecha<%= sufijoComparativa %>"
                               size="10" maxlength="10" placeholder="dd/mm/aaaa" title="Fecha del presupuesto (dd/mm/aaaa)"
                               value="<%= valorComparativa(comparativaEntrada, "fecha" + sufijoComparativa, comparativa.getFechaPresupuesto()) %>" />
                        <% } else if (comparativaEditable) {
                            String valorFechaComparativa = valorComparativa(comparativaEntrada,
                                    "fecha" + sufijoComparativa, comparativa.getFechaPresupuesto());
                            SimpleDateFormat formatoFechaComparativa = new SimpleDateFormat("dd/MM/yyyy");
                            formatoFechaComparativa.setLenient(false);
                            java.text.ParsePosition posicionFechaComparativa = new java.text.ParsePosition(0);
                            Date fechaPresupuestoComparativa = formatoFechaComparativa.parse(
                                    valorFechaComparativa, posicionFechaComparativa);
                            if (posicionFechaComparativa.getIndex() != valorFechaComparativa.length()) {
                                fechaPresupuestoComparativa = null;
                            }
                            Calendar calendarioFechaComparativa = Calendar.getInstance();
                            if (fechaPresupuestoComparativa != null) {
                                calendarioFechaComparativa.setTime(fechaPresupuestoComparativa);
                            }
                        %>
                        <input type="hidden" id="<portlet:namespace />fecha<%= sufijoComparativa %>"
                               name="<portlet:namespace />fecha<%= sufijoComparativa %>"
                               value="<%= valorFechaComparativa %>" />
                        <span class="comparativa-fecha" data-sufijo="<%= sufijoComparativa %>">
                            <liferay-ui:input-date
                                dayParam='<%= "fechaDia" + sufijoComparativa %>'
                                dayValue="<%= fechaPresupuestoComparativa == null ? -1 : calendarioFechaComparativa.get(Calendar.DATE) %>"
                                dayNullable="<%= true %>"
                                monthParam='<%= "fechaMes" + sufijoComparativa %>'
                                monthValue="<%= fechaPresupuestoComparativa == null ? -1 : calendarioFechaComparativa.get(Calendar.MONTH) %>"
                                monthNullable="<%= true %>"
                                yearParam='<%= "fechaAnio" + sufijoComparativa %>'
                                yearValue="<%= fechaPresupuestoComparativa == null ? -1 : calendarioFechaComparativa.get(Calendar.YEAR) %>"
                                yearNullable="<%= true %>"
                                yearRangeStart="<%= 2025 %>"
                                yearRangeEnd="<%= Calendar.getInstance().get(Calendar.YEAR) %>"
                                firstDayOfWeek="<%= calendarioFechaComparativa.getFirstDayOfWeek() - 1 %>" />
                        </span>
                        <% } else { %><%= condicionComparativa(comparativa.getFechaPresupuesto(), "") %><% } %>
                    </td>
                    <td class="compras-celda-label"><label for="<portlet:namespace />pago<%= sufijoComparativa %>">Forma de pago</label></td>
                    <td class="compras-celda-control">
                        <% if (comparativaEditable) { %>
                        <select id="<portlet:namespace />pago<%= sufijoComparativa %>" name="<portlet:namespace />pago<%= sufijoComparativa %>">
                            <% if (comparativaOfertaRp) { %><option value="">No informada</option><% } %>
                            <% for (String opcion : opcionesComparativa(comparativaOpciones.get("PAGO"), comparativa.getFormaPago(), rectificarCotizaciones)) { %>
                            <option value="<%= HtmlUtil.escape(opcion) %>" <%= opcion.equals(valorComparativaCrudo(comparativaEntrada, "pago" + sufijoComparativa, comparativa.getFormaPago())) ? "selected=\"selected\"" : "" %>><%= HtmlUtil.escape(opcion) %> días</option>
                            <% } %>
                        </select>
                        <% } else { %><%= condicionComparativa(comparativa.getFormaPago(), " días") %><% } %>
                    </td>
                    <td class="compras-celda-label"><label for="<portlet:namespace />plazo<%= sufijoComparativa %>">Plazo de entrega</label></td>
                    <td class="compras-celda-control">
                        <% if (comparativaEditable) { %>
                        <select id="<portlet:namespace />plazo<%= sufijoComparativa %>" name="<portlet:namespace />plazo<%= sufijoComparativa %>">
                            <option value=""><%= comparativaOfertaRp ? "No informado" : "" %></option>
                            <% for (String opcion : opcionesComparativa(comparativaOpciones.get("PLAZO"), comparativa.getPlazoEntrega(), rectificarCotizaciones)) { %>
                            <option value="<%= HtmlUtil.escape(opcion) %>" <%= opcion.equals(valorComparativaCrudo(comparativaEntrada, "plazo" + sufijoComparativa, comparativa.getPlazoEntrega())) ? "selected=\"selected\"" : "" %>><%= HtmlUtil.escape(opcion) %></option>
                            <% } %>
                        </select>
                        <% } else { %><%= condicionComparativa(comparativa.getPlazoEntrega(), "") %><% } %>
                    </td>
                    <td class="compras-celda-label"><label for="<portlet:namespace />validez<%= sufijoComparativa %>">Validez (horas)</label></td>
                    <td class="compras-celda-control">
                        <% if (comparativaEditable) { %>
                        <select id="<portlet:namespace />validez<%= sufijoComparativa %>" name="<portlet:namespace />validez<%= sufijoComparativa %>">
                            <option value=""><%= comparativaOfertaRp ? "No informada" : "" %></option>
                            <% for (String opcion : opcionesComparativa(comparativaOpciones.get("VALIDEZ"), comparativa.getValidezPresupuesto(), rectificarCotizaciones)) { %>
                            <option value="<%= HtmlUtil.escape(opcion) %>" <%= opcion.equals(valorComparativaCrudo(comparativaEntrada, "validez" + sufijoComparativa, comparativa.getValidezPresupuesto())) ? "selected=\"selected\"" : "" %>><%= HtmlUtil.escape(opcion) %></option>
                            <% } %>
                        </select>
                        <% } else { %><%= condicionComparativa(comparativa.getValidezPresupuesto(), "") %><% } %>
                    </td>
                </tr>
                <tr>
                    <td class="compras-celda-label"><label for="<portlet:namespace />envio<%= sufijoComparativa %>">Envío</label></td>
                    <td class="compras-celda-control">
                        <% if (comparativaEditable) { %>
                        <select id="<portlet:namespace />envio<%= sufijoComparativa %>" name="<portlet:namespace />envio<%= sufijoComparativa %>">
                            <option value=""><%= comparativaOfertaRp ? "No informado" : "" %></option>
                            <% for (String opcion : opcionesComparativa(comparativaOpciones.get("ENVIO"), comparativa.getEnvio(), rectificarCotizaciones)) { %>
                            <option value="<%= HtmlUtil.escape(opcion) %>" <%= opcion.equals(valorComparativaCrudo(comparativaEntrada, "envio" + sufijoComparativa, comparativa.getEnvio())) ? "selected=\"selected\"" : "" %>><%= HtmlUtil.escape(opcion) %></option>
                            <% } %>
                        </select>
                        <% } else { %><%= condicionComparativa(comparativa.getEnvio(), "") %><% } %>
                    </td>
                    <td class="compras-celda-label"><label for="<portlet:namespace />iva<%= sufijoComparativa %>">IVA (importe)</label></td>
                    <td class="compras-celda-control">
                        <% if (comparativaEditable) { %>
                        <input type="text" id="<portlet:namespace />iva<%= sufijoComparativa %>" name="<portlet:namespace />iva<%= sufijoComparativa %>"
                               size="16" maxlength="20" value="<%= valorComparativa(comparativaEntrada, "iva" + sufijoComparativa, comparativa.getIva()) %>" />
                        <% } else { %><%= condicionComparativa(comparativa.getIva(), "") %><% } %>
                    </td>
                    <td class="compras-celda-label"><label for="<portlet:namespace />iibb<%= sufijoComparativa %>">IIBB (importe)</label></td>
                    <td class="compras-celda-control">
                        <% if (comparativaEditable) { %>
                        <input type="text" id="<portlet:namespace />iibb<%= sufijoComparativa %>" name="<portlet:namespace />iibb<%= sufijoComparativa %>"
                               size="16" maxlength="20" value="<%= valorComparativa(comparativaEntrada, "iibb" + sufijoComparativa, comparativa.getIibb()) %>" />
                        <% } else { %><%= condicionComparativa(comparativa.getIibb(), "") %><% } %>
                    </td>
                    <td colspan="2"></td>
                </tr>
            </table>
            <table class="lfr-table" width="100%">
                <thead><tr><th>Código</th><th>Prestación</th><% if (comparativaOfertaRp) { %><th>Cotizaci&oacute;n</th><% } %><th>Cantidad cotizada</th><th>Importe unitario neto</th>
                    <% if (!comparativaEditable) { %><th>Subtotal</th><% } %>
                </tr></thead>
                <tbody>
                <% for (RequerimientoCompraComparativaDetalle detalleComparativa : comparativa.getDetalles()) {
                    String claveComparativa = sufijoComparativa + "_" + detalleComparativa.getIdPrestacion();
                %>
                    <tr>
                        <td><%= HtmlUtil.escape(detalleComparativa.getCodigo()) %></td>
                        <td><%= HtmlUtil.escape(detalleComparativa.getPrestacion()) %></td>
                        <% if (comparativaOfertaRp) {
                            String estadoGuardado = "";
                            if (detalleComparativa.getIdDetalle() > 0) {
                                if (detalleComparativa.getCantidad() != null && detalleComparativa.getImporteUnitario() != null) {
                                    estadoGuardado = "COTIZADO";
                                } else if (detalleComparativa.getCantidad() == null && detalleComparativa.getImporteUnitario() == null) {
                                    estadoGuardado = "NO_COTIZADO";
                                }
                            }
                            String estadoOferta = valorComparativaCrudo(comparativaEntrada, "estado" + claveComparativa, estadoGuardado);
                        %>
                        <td>
                            <select class="compras-estado-oferta" name="<portlet:namespace />estado<%= claveComparativa %>" required="required"
                                    title="Cotizaci&oacute;n de <%= HtmlUtil.escape(detalleComparativa.getCodigo()) %>">
                                <option value="">Seleccione</option>
                                <option value="COTIZADO" <%= "COTIZADO".equals(estadoOferta) ? "selected='selected'" : "" %>>Cotizado</option>
                                <option value="NO_COTIZADO" <%= "NO_COTIZADO".equals(estadoOferta) ? "selected='selected'" : "" %>>No cotizado</option>
                            </select>
                        </td>
                        <% } %>
                        <% if (!comparativaEditable && detalleComparativa.getCantidad() == null && detalleComparativa.getImporteUnitario() == null) { %>
                        <td colspan="3"><%= detalleComparativa.getIdDetalle() > 0 ? "No cotizado" : "Sin completar" %></td>
                        <% } else { %>
                        <td>
                            <% if (comparativaEditable) { %>
                            <input type="text" name="<portlet:namespace />cantidad<%= claveComparativa %>" size="9" maxlength="11"
                                   title="Cantidad cotizada para <%= HtmlUtil.escape(detalleComparativa.getCodigo()) %>"
                                   value="<%= valorComparativa(comparativaEntrada, "cantidad" + claveComparativa, detalleComparativa.getCantidad()) %>" />
                            <% } else { %><%= valorComparativa(null, "", detalleComparativa.getCantidad()) %><% } %>
                        </td>
                        <td>
                            <% if (comparativaEditable) { %>
                            <input type="text" name="<portlet:namespace />importe<%= claveComparativa %>" size="16" maxlength="20"
                                   title="Importe unitario para <%= HtmlUtil.escape(detalleComparativa.getCodigo()) %>"
                                   value="<%= valorComparativa(comparativaEntrada, "importe" + claveComparativa, detalleComparativa.getImporteUnitario()) %>" />
                            <% } else { %><%= valorComparativa(null, "", detalleComparativa.getImporteUnitario()) %><% } %>
                        </td>
                        <% if (!comparativaEditable) { %><td><%= valorComparativa(null, "", detalleComparativa.getSubtotal()) %></td><% } %>
                        <% } %>
                    </tr>
                <% } %>
                </tbody>
            </table>
            <% if (comparativaEditable) { %>
                <p style="text-align:right;color:red;">Total: <span
                        id="<portlet:namespace />totalPresupuesto<%= sufijoComparativa %>"
                        class="comparativa-total-presupuesto" data-sufijo="<%= sufijoComparativa %>">0,00</span></p>
            <% } else if (!comparativaEditable) { %>
                <p><strong>Neto:</strong> <%= valorComparativa(null, "", comparativa.getNeto()) %>
                   &nbsp; <strong><%= comparativa.getIncompleto() ? "Total parcial" : "Total" %>:</strong>
                   <%= valorComparativa(null, "", comparativa.getTotal()) %></p>
                <% if (comparativa.getIncompleto()) { %>
                <p>El total incluye únicamente las prestaciones con cantidad e importe cargados.</p>
                <% } %>
            <% } %>
        </fieldset>
        <% } %>
        </div>
        <% if (comparativaOfertaRp && comparativas.size() == 1) { %>
            <div style="text-align:right;">
                <input type="submit" value="<%= rectificarCotizaciones ? "Guardar cotizaci&oacute;n" : "Guardar" %>" />
                <% if (!rectificarCotizaciones) { %>
                <input type="button" class="compras-volver-comparativa" value="Volver a la comparativa" />
                <% } %>
            </div>
        </form>
        <% } else if (comparativaEditable && !comparativaOfertaRp) { %>
            <div style="text-align:right;">
                <input type="button" id="<portlet:namespace />guardarComparativaBoton" value="Guardar"
                       onclick="return <portlet:namespace />uploadPresupuestoRequerimientoCompra();" />
                <input type="button" value="Eliminar"
                       onclick="return <portlet:namespace />limpiarPresupuestoComparativa();" />
            </div>
        <% } %>
        <% if (comparativaPdfDisponible && !comparativaEditable && comparativaError == null) {
            boolean rectificada = Boolean.TRUE.equals(renderRequest.getAttribute("comparativaRectificada")); %>
            <% if (!rectificada || Boolean.TRUE.equals(renderRequest.getAttribute("comparativaPuedeVerArchivo"))) { %>
            <form action="/pdfservlet/" method="get" target="_blank" rel="noopener noreferrer" style="display:inline;">
                <input type="hidden" name="accion" value="comparativaCompra" />
                <input type="hidden" name="id_requerimiento" value="<%= comparativaReq.getIdRequerimientoCompra() %>" />
                <input type="hidden" name="visualizar" value="true" />
                <% if (rectificada) { %><input type="hidden" name="archivada" value="true" /><% } %>
                <input type="submit" value="<%= rectificada ? "Ver comparativa archivada del RP" : "Ver Comparativa" %>" title="Ver el PDF en otra ventana" />
            </form>
            <% } %>
            <form action="/pdfservlet/" method="get" style="display:inline;">
                <input type="hidden" name="accion" value="comparativaCompra" />
                <input type="hidden" name="id_requerimiento" value="<%= comparativaReq.getIdRequerimientoCompra() %>" />
                <input type="submit" value="<%= rectificada ? "Descargar comparativa vigente" : "Descargar Comparativa" %>" />
            </form>
        <% } %>
<% } %>
<% if (comparativaEditable && !comparativaOfertaRp) { %>
<script type="text/javascript">
function <portlet:namespace />actualizarFechaComparativa() {
    var valido = true;
    jQuery('#<portlet:namespace />comparativaPrestadorContenido .comparativa-fecha').each(function() {
        var sufijo = jQuery(this).attr('data-sufijo');
        var dia = jQuery('#<portlet:namespace />fechaDia' + sufijo).val();
        var mes = jQuery('#<portlet:namespace />fechaMes' + sufijo).val();
        var anio = jQuery('#<portlet:namespace />fechaAnio' + sufijo).val();
        var fecha = jQuery('#<portlet:namespace />fecha' + sufijo);
        if (dia == null || dia == '' || mes == null || mes == '' || anio == null || anio == '') {
            fecha.val('');
            return;
        }
        if (new Date(parseInt(anio, 10), parseInt(mes, 10), parseInt(dia, 10)) > new Date()) {
            alert('La fecha del presupuesto no puede ser posterior al día de hoy.');
            jQuery('#<portlet:namespace />fechaDia' + sufijo).focus();
            valido = false;
            return false;
        }
        mes = parseInt(mes, 10) + 1;
        fecha.val(('0' + dia).slice(-2) + '/' + ('0' + mes).slice(-2) + '/' + anio);
    });
    return valido;
}
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_total_presupuesto.jspf" %>
function <portlet:namespace />actualizarTotalPresupuesto() {
    <portlet:namespace />calcularTotalPresupuesto(jQuery('#<portlet:namespace />comparativaPrestadorContenido'));
}

jQuery(function() {
    jQuery('#<portlet:namespace />comparativaPrestadorContenido .comparativa-fecha select')
            .change(<portlet:namespace />actualizarFechaComparativa);
    jQuery('#<portlet:namespace />comparativaPrestadorContenido input[type="text"]')
            .bind('input keyup change', <portlet:namespace />actualizarTotalPresupuesto);
    <portlet:namespace />actualizarTotalPresupuesto();
});
</script>
<% } %>
<% } %>
<% if (rectificarCotizaciones) { %>
    <p class="compras-rectificacion-botones"><input type="button" class="compras-rectificacion-cerrar" value="Cerrar" /></p>
<% } %>
<% if (vistaRectificacionPopup) { %></div><% } %>
</div>
