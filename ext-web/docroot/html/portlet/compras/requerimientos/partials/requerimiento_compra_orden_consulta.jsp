<%@ page import="ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrdenSuministro" %>
<%@ page import="com.liferay.portal.kernel.util.GetterUtil" %>
<%-- Referencia: Liquidaciones/ordenes_pago/editar_orden_pago_ospim.jsp:83-110,163,251.
     Consulta de OC y gestion de suministro con el formulario legacy de guardado. --%>
<%
boolean confirmarBaja = Boolean.TRUE.equals(renderRequest.getAttribute("ordenConfirmarBaja"));
String estadoCorreo = (String) renderRequest.getAttribute("ordenEstadoCorreo");
Date fechaCorreo = (Date) renderRequest.getAttribute("ordenFechaEmailProveedor");
boolean puedeEnviarCorreo = ordenPuedeActualizar && "PENDIENTE".equals(estadoCorreo)
        && ordenRequerimiento.getIdPrestadorAdjudicadoInt() > 0;
String efectoBaja = "El requerimiento volver&aacute; a ENVIADO A COTIZAR y se liberar&aacute; la adjudicaci&oacute;n."
        + (ordenCompra.getIdReclamoPrestacional() > 0 ? " Tambi&eacute;n se dar&aacute; de baja el RP N&deg; "
                + ordenCompra.getIdReclamoPrestacional() + "." : "");
if (fechaCorreo != null || "ENVIADO".equals(estadoCorreo)) {
    efectoBaja += " Ya figura un env&iacute;o de esta OC al proveedor. Coordine la baja o el reemplazo con el proveedor.";
} else if (!"PENDIENTE".equals(estadoCorreo)) {
    efectoBaja += " Verifique si el proveedor recibi&oacute; la OC antes de comunicar la baja.";
}
boolean suministroPermitido = Boolean.TRUE.equals(renderRequest.getAttribute("ordenSuministroPermitido"));
boolean suministroAbierto = Boolean.TRUE.equals(renderRequest.getAttribute("ordenSuministroAbierto"));
RequerimientoCompraOrdenSuministro ordenGestion =
        (RequerimientoCompraOrdenSuministro) renderRequest.getAttribute("ordenSuministro");
Map<String, String> ordenGestionEntrada =
        (Map<String, String>) renderRequest.getAttribute("ordenSuministroEntrada");
Calendar ordenContacto = Calendar.getInstance();
if (ordenGestion != null && ordenGestion.getFechaContacto() != null) {
    ordenContacto.setTime(ordenGestion.getFechaContacto());
}
int ordenContactoDia = ordenGestionEntrada != null
        ? GetterUtil.getInteger(ordenGestionEntrada.get("contactoDia"), ordenContacto.get(Calendar.DATE))
        : ordenContacto.get(Calendar.DATE);
int ordenContactoMes = ordenGestionEntrada != null
        ? GetterUtil.getInteger(ordenGestionEntrada.get("contactoMes"), ordenContacto.get(Calendar.MONTH))
        : ordenContacto.get(Calendar.MONTH);
int ordenContactoAnio = ordenGestionEntrada != null
        ? GetterUtil.getInteger(ordenGestionEntrada.get("contactoAnio"), ordenContacto.get(Calendar.YEAR))
        : ordenContacto.get(Calendar.YEAR);
String ordenRecepcion = ordenCompraValor(ordenGestionEntrada,
        "suministro_recepcion", ordenGestion != null ? ordenGestion.getRecepcionSuministro() : "");
String ordenSatisfaccion = ordenCompraValor(ordenGestionEntrada,
        "suministro_satisfaccion", ordenGestion != null ? ordenGestion.getSatisfaccionEntrega() : "");
String ordenCalificacion = ordenCompraValor(ordenGestionEntrada,
        "suministro_calificacion", ordenSeguimiento.getCalificacionProveedor());
Calendar ordenAlta = Calendar.getInstance();
boolean ordenTieneAlta = ordenCompra.getAltaFecha() != null;
if (ordenTieneAlta) {
    ordenAlta.setTime(ordenCompra.getAltaFecha());
}
%>
<% if (ordenPuedeActualizar && (!confirmarBaja || (Validator.isNull(ordenError)
        && Validator.isNotNull(renderRequest.getAttribute("COMPRAS_SAVE_TOKEN"))))) { %>
<form action="<%= ordenGuardarURL.toString() %>" method="post" id="<portlet:namespace />bajaOrdenForm"
      class="<%= confirmarBaja ? "compras-baja-respuesta" : "" %>"
      onsubmit="if (this.enviando) return false; this.enviando = true; var boton = this.elements['<portlet:namespace />confirmacion']; if (boton) boton.disabled = true;">
<input type="hidden" name="<portlet:namespace />cmd" value="baja_orden" />
<input type="hidden" name="<portlet:namespace />id_requerimiento_compra" value="<%= ordenCompra.getIdRequerimientoCompra() %>" />
<input type="hidden" name="<portlet:namespace />id_orden_compra" value="<%= ordenCompra.getIdOrdenCompra() %>" />
<input type="hidden" name="<portlet:namespace />version_orden" value="<%= ordenCompra.getVersionEdicion() %>" />
<input type="hidden" name="<portlet:namespace />compras_save_token" value="<%= HtmlUtil.escape((String) renderRequest.getAttribute("COMPRAS_SAVE_TOKEN")) %>" />
<input type="hidden" name="<portlet:namespace />origen_ordenes" value="1" />
<% if (confirmarBaja) { %>
<fieldset class="block-labels"><legend>Dar de baja la Orden de Compra N&deg; <%= ordenCompra.getIdOrdenCompra() %></legend>
<p>Requerimiento N&deg; <%= ordenCompra.getIdRequerimientoCompra() %>. <%= efectoBaja %></p>
<% if (LiferayWindowState.EXCLUSIVE.equals(renderRequest.getWindowState())) { %>
<input type="button" value="Cancelar" onclick="Liferay.Popup.close(this);" />
<% } else { %>
<a href="<%= ordenVolverURL.toString() %>">Cancelar y volver al listado</a>
<% } %>
<input type="submit" name="<portlet:namespace />confirmacion" value="Confirmar baja" />
</fieldset>
<% } %>
</form>
<% } %>
<% if (!confirmarBaja) { %>
<% if (ordenPuedeActualizar) {
    if (puedeEnviarCorreo) { %>
<form action="<%= ordenGuardarURL.toString() %>" method="post" id="<portlet:namespace />correoOrdenForm">
<input type="hidden" name="<portlet:namespace />cmd" value="enviar_email_proveedor" />
<input type="hidden" name="<portlet:namespace />id_requerimiento_compra" value="<%= ordenCompra.getIdRequerimientoCompra() %>" />
<input type="hidden" name="<portlet:namespace />id_orden_compra" value="<%= ordenCompra.getIdOrdenCompra() %>" />
<input type="hidden" name="<portlet:namespace />version_orden" value="<%= ordenCompra.getVersionEdicion() %>" />
<input type="hidden" name="<portlet:namespace />compras_save_token" value="<%= HtmlUtil.escape((String) renderRequest.getAttribute("COMPRAS_SAVE_TOKEN")) %>" />
<input type="hidden" name="<portlet:namespace />origen_ordenes" value="1" />
</form>
<% } %>
<form action="<%= ordenGuardarURL.toString() %>" method="post" name="<portlet:namespace />actualizarOrdenCompraForm"
      onsubmit="document.getElementById('<portlet:namespace />actualizarOrdenCompra').disabled = true;">
<input type="hidden" name="<portlet:namespace />cmd" value="actualizar_orden" />
<input type="hidden" name="<portlet:namespace />id_requerimiento_compra" value="<%= ordenCompra.getIdRequerimientoCompra() %>" />
<input type="hidden" name="<portlet:namespace />id_orden_compra" value="<%= ordenCompra.getIdOrdenCompra() %>" />
<input type="hidden" name="<portlet:namespace />version_orden" value="<%= ordenCompraValor(ordenEntrada, "version_orden", ordenCompra.getVersionEdicion()) %>" />
<input type="hidden" name="<portlet:namespace />compras_save_token" value="<%= HtmlUtil.escape((String) renderRequest.getAttribute("COMPRAS_SAVE_TOKEN")) %>" />
<% } %>
<% if (Boolean.TRUE.equals(renderRequest.getAttribute("ordenCompraActualizada"))) { %>
<div class="portlet-msg-success">Se guardaron los cambios de la Orden de Compra.</div>
<% } %>
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_orden_datos.jsp" %>
<% if (Boolean.TRUE.equals(renderRequest.getAttribute("ordenEnfocarEdicion"))) { %>
<script type="text/javascript">
jQuery(function() {
    jQuery(document.forms['<portlet:namespace />actualizarOrdenCompraForm']).find('textarea, input[type="text"]').filter(':enabled').not('[readonly]').eq(0).focus();
});
</script>
<% } %>
<% if (renderRequest.getAttribute("ordenSeguimientoError") != null) { %><div class="portlet-msg-error"><%= HtmlUtil.escape((String) renderRequest.getAttribute("ordenSeguimientoError")) %></div><% } %>
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_orden_seguimiento.jsp" %>
<table class="lfr-table compras-orden-acciones"><tr><td>
<% if (suministroPermitido && ordenGestion != null) { %>
<input type="button" id="<portlet:namespace />alternarSuministro" value="Gesti&oacute;n de Suministro"
       aria-controls="<portlet:namespace />panelSuministro" aria-expanded="<%= suministroAbierto %>"
       onclick="<portlet:namespace />mostrarSuministro(this.getAttribute('aria-expanded') != 'true');" />
<% } %>
<input type="button" value="Volver al listado" onclick="window.location.href='<%= ordenVolverURL.toString() %>';" />
<input type="button" value="Seguimiento y Trazabilidad" onclick="document.getElementById('<portlet:namespace />trazabilidadOrdenCompra').scrollIntoView();" />
</td><td align="right">
<% if (Boolean.TRUE.equals(renderRequest.getAttribute("ordenCompraPuedeReimprimir"))) { %>
<input type="button" value="Imprimir Orden de Compra" onclick="window.location.href='/pdfservlet/?accion=ordenCompra&amp;id_requerimiento=<%= ordenCompra.getIdRequerimientoCompra() %>&amp;id_orden_compra=<%= ordenCompra.getIdOrdenCompra() %>';" />
<% } %>
<% if ("ENVIADO".equals(estadoCorreo) && fechaCorreo != null) { %>
<span>Email enviado <%= new SimpleDateFormat("dd/MM/yyyy").format(fechaCorreo) %></span>
<% } else if ("EN_PROCESO".equals(estadoCorreo)) { %>
<span>Env&iacute;o de email en proceso.</span>
<% } else if ("INCIERTO".equals(estadoCorreo)) { %>
<span>Env&iacute;o sin confirmar. Verifique la entrega del correo.</span>
<% } else if (Boolean.TRUE.equals(renderRequest.getAttribute("ordenCorreoNoDisponible"))) { %>
<span>No se pudo consultar el estado del email al proveedor.</span>
<% } else if (puedeEnviarCorreo) { %>
<input type="button" value="Enviar Email Proveedor" onclick="if (confirm('&iquest;Enviar al prestador la versi&oacute;n guardada de la Orden de Compra N&deg; <%= ordenCompra.getIdOrdenCompra() %>?')) { this.disabled = true; document.getElementById('<portlet:namespace />correoOrdenForm').submit(); }" />
<% } else if (ordenPuedeActualizar && "PENDIENTE".equals(estadoCorreo)) { %>
<span>La orden carece de un prestador adjudicado identificado para el env&iacute;o por email.</span>
<% } %>
<% if (ordenPuedeActualizar) { %>
<input type="button" value="Dar de baja" onclick="if (confirm('&iquest;Confirma la baja de la Orden de Compra N&deg; <%= ordenCompra.getIdOrdenCompra() %>? <%= efectoBaja %>')) { this.disabled = true; document.getElementById('<portlet:namespace />bajaOrdenForm').submit(); }" />
<input type="submit" id="<portlet:namespace />actualizarOrdenCompra" value="Guardar Orden de Compra" />
<% } %>
</td></tr></table>
<% if (ordenPuedeActualizar) { %></form><% } %>
<% if (suministroPermitido && ordenGestion != null) { %>
<script type="text/javascript">
function <portlet:namespace />mostrarSuministro(abrir) {
    var panel = document.getElementById('<portlet:namespace />panelSuministro');
    var boton = document.getElementById('<portlet:namespace />alternarSuministro');
    panel.style.display = abrir ? 'block' : 'none';
    boton.setAttribute('aria-expanded', abrir ? 'true' : 'false');
    if (!abrir) boton.focus();
}
</script>
<div id="<portlet:namespace />panelSuministro" style="display:<%= suministroAbierto ? "block" : "none" %>;">
<form name="<portlet:namespace />gestionSuministroBoceto" action="<%= ordenGuardarURL.toString() %>" method="post"
      onsubmit="document.getElementById('<portlet:namespace />guardarGestionSuministro').disabled = true;">
<input type="hidden" name="<portlet:namespace />cmd" value="guardar_suministro" />
<input type="hidden" name="<portlet:namespace />id_requerimiento_compra" value="<%= ordenCompra.getIdRequerimientoCompra() %>" />
<input type="hidden" name="<portlet:namespace />id_orden_compra" value="<%= ordenCompra.getIdOrdenCompra() %>" />
<input type="hidden" name="<portlet:namespace />gestion_suministro" value="1" />
<input type="hidden" name="<portlet:namespace />version_seguimiento"
       value="<%= ordenCompraValor(ordenGestionEntrada, "version_seguimiento", ordenSeguimiento.getVersionEdicion()) %>" />
<input type="hidden" name="<portlet:namespace />version_suministro"
       value="<%= ordenCompraValor(ordenGestionEntrada, "version_suministro", ordenGestion.getVersionEdicion()) %>" />
<input type="hidden" name="<portlet:namespace />compras_save_token"
       value="<%= HtmlUtil.escape((String) renderRequest.getAttribute("ordenSuministroToken")) %>" />
<% if (renderRequest.getAttribute("ordenSuministroError") != null) { %>
<div class="portlet-msg-error"><%= HtmlUtil.escape((String) renderRequest.getAttribute("ordenSuministroError")) %></div>
<% } %>
<% if (Boolean.TRUE.equals(renderRequest.getAttribute("ordenSuministroGuardado"))) { %>
<div class="portlet-msg-success">Los datos de la gesti&oacute;n de suministro fueron guardados.</div>
<% } %>
<% if (ordenRequerimiento.tieneAfiliadoInformado()) { %>
<fieldset class="block-labels compras-orden-panel"><legend>Contacto del afiliado</legend>
<table class="lfr-table"><tr>
<td><label>Correo electr&oacute;nico:</label> <%= ordenCompraTexto(ordenRequerimiento.getAfiliadoEmailVisible()) %></td>
<td><label>Tel&eacute;fonos:</label> <%= ordenCompraTexto(ordenRequerimiento.getAfiliadoTelefonoVisible()) %></td>
<td><label>Celular:</label> <%= ordenCompraTexto(ordenRequerimiento.getAfiliadoCelularVisible()) %></td>
<% if (renderRequest.getAttribute("COMPRAS_CONTACTO_AFILIADO_TOKEN") != null) { %>
<td id="<portlet:namespace />seccionVerificarDomicilio">
<script type="text/javascript">
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_scripts_contacto_afiliado_componente.jsp" %>
</script>
<input type="hidden" id="<portlet:namespace />contacto_afiliado_identidad_fija" value="1" />
<input type="hidden" id="<portlet:namespace />contacto_afiliado_token" value="<%= ordenCompraTexto(renderRequest.getAttribute("COMPRAS_CONTACTO_AFILIADO_TOKEN")) %>" />
<div id="<portlet:namespace />divBotonActualizar"><input type="button" id="<portlet:namespace />botonActualizarContactoAfiliado" value="Actualizar contacto" onclick="return <portlet:namespace />mostrarDomicilioAfiliado();" /></div>
<div id="<portlet:namespace />divResultadoActualizarOK" style="display:none;"><liferay-ui:message key="crm-actualiza-domicilio" /></div></td>
<% } %></tr></table></fieldset>
<% } %>
<fieldset class="block-labels">
<legend>Gesti&oacute;n de Suministro</legend>
<table class="lfr-table" width="100%">
<tr>
    <td><label>Fecha de contacto:</label></td>
    <td><liferay-ui:input-date dayParam="contactoDia" dayValue="<%= ordenContactoDia %>"
        monthParam="contactoMes" monthValue="<%= ordenContactoMes %>" yearParam="contactoAnio" yearValue="<%= ordenContactoAnio %>"
        yearRangeStart="<%= ordenAlta.get(Calendar.YEAR) - 20 %>" yearRangeEnd="<%= ordenAlta.get(Calendar.YEAR) + 20 %>"
        firstDayOfWeek="<%= ordenAlta.getFirstDayOfWeek() %>" /></td>
</tr>
<tr><td colspan="2">&nbsp;</td></tr>
<tr><td><label for="<portlet:namespace />suministroPersona">Persona contactada:</label></td>
    <td><input type="text" id="<portlet:namespace />suministroPersona" name="<portlet:namespace />suministro_persona" size="50" maxlength="100" value="<%= ordenCompraValor(ordenGestionEntrada, "suministro_persona", ordenGestion.getPersonaContactada()) %>" /></td></tr>
<tr><td colspan="2">&nbsp;</td></tr>
<tr><td><label for="<portlet:namespace />suministroMedio">Medio de contacto:</label></td>
    <td><input type="text" id="<portlet:namespace />suministroMedio" name="<portlet:namespace />suministro_medio" size="50" maxlength="100" value="<%= ordenCompraValor(ordenGestionEntrada, "suministro_medio", ordenGestion.getMedioContacto()) %>" /></td></tr>
<tr><td colspan="2">&nbsp;</td></tr>
<tr><td><label for="<portlet:namespace />suministroCalificacion">Calificaci&oacute;n del proveedor:</label></td>
    <td><select id="<portlet:namespace />suministroCalificacion" name="<portlet:namespace />suministro_calificacion">
        <option value="">Sin informar</option>
        <option value="APTO"<%= "APTO".equals(ordenCalificacion) ? " selected='selected'" : "" %>>APTO</option>
        <option value="PENDIENTE_ENTREGA"<%= "PENDIENTE_ENTREGA".equals(ordenCalificacion) ? " selected='selected'" : "" %>>PENDIENTE DE ENTREGA</option>
        <option value="NO_RESPONDE"<%= "NO_RESPONDE".equals(ordenCalificacion) ? " selected='selected'" : "" %>>NO RESPONDE</option>
    </select></td></tr>
<tr><td colspan="2">&nbsp;</td></tr>
<tr><td valign="top"><label for="<portlet:namespace />suministroDetalle">Detalle de la gesti&oacute;n:</label></td>
    <td><textarea rows="5" cols="80" id="<portlet:namespace />suministroDetalle" name="<portlet:namespace />suministro_detalle"><%= ordenCompraValor(ordenGestionEntrada, "suministro_detalle", ordenGestion.getDetalle()) %></textarea></td></tr>
</table>
</fieldset>
<fieldset class="block-labels">
<legend>Preguntas de seguimiento</legend>
<table class="lfr-table" width="100%">
<tr>
    <td><label for="<portlet:namespace />suministroRecepcion">&iquest;Recibi&oacute; correctamente el suministro adquirido por OSPIM para usted?</label></td>
    <td><select id="<portlet:namespace />suministroRecepcion" name="<portlet:namespace />suministro_recepcion">
        <option value=""></option>
        <option value="SI"<%= "SI".equals(ordenRecepcion) ? " selected=\"selected\"" : "" %>>S&iacute;</option>
        <option value="PARCIALMENTE"<%= "PARCIALMENTE".equals(ordenRecepcion) ? " selected=\"selected\"" : "" %>>Parcialmente</option>
        <option value="NO"<%= "NO".equals(ordenRecepcion) ? " selected=\"selected\"" : "" %>>No</option>
    </select></td>
</tr>
<tr><td colspan="2">&nbsp;</td></tr>
<tr>
    <td><label for="<portlet:namespace />suministroSatisfaccion">&iquest;Qu&eacute; tan satisfecho/a est&aacute; con la entrega del suministro?</label></td>
    <td><select id="<portlet:namespace />suministroSatisfaccion" name="<portlet:namespace />suministro_satisfaccion">
        <option value=""></option>
        <option value="MUY_SATISFECHO"<%= "MUY_SATISFECHO".equals(ordenSatisfaccion) ? " selected=\"selected\"" : "" %>>Muy satisfecho/a</option>
        <option value="SATISFECHO"<%= "SATISFECHO".equals(ordenSatisfaccion) ? " selected=\"selected\"" : "" %>>Satisfecho/a</option>
        <option value="NEUTRAL"<%= "NEUTRAL".equals(ordenSatisfaccion) ? " selected=\"selected\"" : "" %>>Ni satisfecho/a ni insatisfecho/a</option>
        <option value="INSATISFECHO"<%= "INSATISFECHO".equals(ordenSatisfaccion) ? " selected=\"selected\"" : "" %>>Insatisfecho/a</option>
        <option value="MUY_INSATISFECHO"<%= "MUY_INSATISFECHO".equals(ordenSatisfaccion) ? " selected=\"selected\"" : "" %>>Muy insatisfecho/a</option>
    </select></td>
</tr>
</table>
</fieldset>
<table class="lfr-table"><tr><td align="left">
<input type="submit" id="<portlet:namespace />guardarGestionSuministro" value="Guardar" />&nbsp;&nbsp;
<input type="button" value="Cerrar" onclick="<portlet:namespace />mostrarSuministro(false);" />
</td></tr></table>
</form>
</div>
<% } %>
<% } %>
