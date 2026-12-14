<%@ include file="/html/portlet/compras/init.jsp" %>
<%@ page import="ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto" %>
<%
boolean rectificacionPopup = ar.com.ospim.compras.requerimientos.action.RectificacionCompraPopup.esPopup(renderRequest);
request.setAttribute("compras.rectificacion.operacion", "ADJUNTOS");
%>
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_rectificacion_cabecera.jspf" %>
<%
int idCompraAdjuntos = ParamUtil.getInteger(renderRequest, "id_requerimiento_compra");
List<RequerimientoCompraPresupuesto> ordenesMedicasCompraVista =
        (List<RequerimientoCompraPresupuesto>)renderRequest.getAttribute("adjuntosRectificacion");
String tokenAdjunto = (String)renderRequest.getAttribute("tokenAdjuntos");
String revisionAdjuntos = (String)renderRequest.getAttribute("revisionAdjuntos");
String errorAdjuntos = (String)renderRequest.getAttribute("errorRectificarAdjuntos");
boolean rectificarAdjuntos = !WebKeysCompras.isEmpty(tokenAdjunto) && !WebKeysCompras.isEmpty(revisionAdjuntos)
        && !"confirmado".equals(estadoRectificacion) && !"incierto".equals(estadoRectificacion);
boolean puedeReemplazarOrden = false;
SimpleDateFormat formatoFechaOrdenMedicaCompraVista = new SimpleDateFormat("dd/MM/yyyy");
if (!WebKeysCompras.isEmpty(errorAdjuntos) && !errorAdjuntos.equals(mensajeRectificacion)) { %>
    <div class="portlet-msg-error" role="alert"><%= HtmlUtil.escape(errorAdjuntos) %></div>
<% }
if (ordenesMedicasCompraVista != null) { %>
    <fieldset class="block-labels compras-adjuntos-vigentes"><legend>Adjuntos</legend>
        <% if (ordenesMedicasCompraVista.isEmpty()) { %>
            <div class="portlet-msg-info">Este requerimiento no posee adjuntos asociados.</div>
        <% } else { %>
            <%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_adjuntos_tabla.jspf" %>
        <% } %>
        <% if (rectificarAdjuntos) { %>
            <input type="button" class="compras-editar-adjunto" data-accion="AGREGAR" value="Agregar adjunto" />
        <% } %>
    </fieldset>
<% }
if (rectificarAdjuntos) { %>
    <portlet:actionURL var="rectificarAdjuntoURL" windowState="<%= LiferayWindowState.EXCLUSIVE.toString() %>">
        <portlet:param name="struts_action" value="/compras/ver_requerimiento" />
        <portlet:param name="cmd" value="RECTIFICAR_ADJUNTO" />
        <portlet:param name="rectificacion_popup" value="1" />
        <portlet:param name="rectificar_adjuntos" value="1" />
        <portlet:param name="id_requerimiento_compra" value="<%= String.valueOf(idCompraAdjuntos) %>" />
    </portlet:actionURL>
    <form action="<%= rectificarAdjuntoURL %>" method="post" enctype="multipart/form-data"
          class="uniForm compras-rectificacion-adjunto" style="display:none">
        <input type="hidden" name="<portlet:namespace />cmd" value="RECTIFICAR_ADJUNTO" />
        <input type="hidden" name="<portlet:namespace />id_requerimiento_compra" value="<%= idCompraAdjuntos %>" />
        <input type="hidden" name="<portlet:namespace />operacion_adjunto" value="" />
        <input type="hidden" name="<portlet:namespace />id_adjunto" value="0" />
        <input type="hidden" name="<portlet:namespace />compras_save_token" value="<%= HtmlUtil.escape(tokenAdjunto) %>" />
        <input type="hidden" name="<portlet:namespace />revision_adjuntos" value="<%= HtmlUtil.escape(revisionAdjuntos) %>" />
        <fieldset class="block-labels"><legend class="compras-adjunto-titulo">Adjunto</legend>
            <table class="lfr-table compras-campos-rectificacion"><tbody>
                <tr class="compras-adjunto-actual"><td>Archivo actual</td><td class="compras-adjunto-nombre"></td></tr>
                <tr class="compras-adjunto-carga"><td><label for="<portlet:namespace />rectificarAdjuntoArchivo">Archivo</label></td>
                    <td><input type="file" id="<portlet:namespace />rectificarAdjuntoArchivo" name="<portlet:namespace />orden_medica"
                               required="required" aria-describedby="<portlet:namespace />rectificarAdjuntoFormatos" />
                        <div class="compras-ayuda-campo" id="<portlet:namespace />rectificarAdjuntoFormatos">Formatos permitidos: JPG, JPEG, PNG o PDF.</div></td></tr>
                <tr class="compras-adjunto-carga"><td><label for="<portlet:namespace />rectificarAdjuntoFecha">Fecha del adjunto</label></td>
                    <td><input type="date" id="<portlet:namespace />rectificarAdjuntoFecha" name="<portlet:namespace />fecha_adjunto"
                               required="required" placeholder="aaaa-mm-dd" /></td></tr>
                <tr class="compras-adjunto-carga"><td><label for="<portlet:namespace />rectificarAdjuntoReceta">N&uacute;mero de receta</label></td>
                    <td><input type="text" id="<portlet:namespace />rectificarAdjuntoReceta" name="<portlet:namespace />numero_receta" /></td></tr>
            </tbody></table>
            <input type="submit" value="Guardar" />
        </fieldset>
    </form>
<% } %>
<div class="compras-rectificacion-botones"><input type="button" class="compras-rectificacion-cerrar" value="Cerrar" /></div>
</div>
