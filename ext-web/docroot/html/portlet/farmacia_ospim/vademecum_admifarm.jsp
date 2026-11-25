<%@ page pageEncoding="ISO-8859-1" %>
<%@ include file="/html/portlet/farmacia_ospim/init.jsp" %>
<%@ page import="java.text.SimpleDateFormat" %>
<%@ page import="java.sql.Timestamp" %>
<%@ page import="java.util.Collections" %>
<%@ page import="java.util.List" %>
<%@ page import="ar.com.ospim.farmaciaOspim.beans.ImportacionVademecumAdmifarm.Resumen" %>
<%@ page import="ar.com.ospim.farmaciaOspim.helper.VademecumAdmifarmHelper" %>
<%@ page import="ar.com.ospim.farmaciaOspim.services.VademecumAdmifarmServiceUtil" %>
<%@ page import="com.liferay.portal.kernel.util.HtmlUtil" %>
<%@ page import="com.liferay.portal.kernel.log.LogFactoryUtil" %>

<%
VademecumAdmifarmHelper.validarPermiso(user);

String errorVademecum = (String) SessionErrors.get(renderRequest, "vademecum-error");
String exitoVademecum = (String) SessionMessages.get(renderRequest, "vademecum-importado");
%>

<liferay-ui:error key="vademecum-error"
    message='<%= HtmlUtil.escape(errorVademecum == null ? "No se pudo completar la operacion." : errorVademecum) %>' />
<liferay-ui:success key="vademecum-importado"
    message='<%= HtmlUtil.escape(exitoVademecum == null ? "Vademecum importado." : exitoVademecum) %>' />

<div id="<portlet:namespace />vademecumAdmifarm">
<%
String[] tiposVademecum = { "ampliado", "pmo" };
SimpleDateFormat formatoFecha = new SimpleDateFormat("dd/MM/yyyy HH:mm");

for (String tipoVademecum : tiposVademecum) {
    String tituloVademecum = "ampliado".equals(tipoVademecum) ? "Ampliado" : "PMO";
    List<Resumen> listado = Collections.emptyList();
    boolean errorConsulta = false;

    try {
        listado = VademecumAdmifarmServiceUtil.getListado(tipoVademecum);
    } catch (Exception e) {
        errorConsulta = true;
        LogFactoryUtil.getLog("farmacia.vademecum_admifarm").error(
                "Error consultando Vademecum actual e historico " + tipoVademecum, e);
    }

    String tokenVademecum = VademecumAdmifarmHelper.obtenerToken(
            renderRequest.getPortletSession(), user.getUserId(), tipoVademecum);
%>
    <portlet:actionURL var="importarVademecumURL"
        windowState="<%= LiferayWindowState.MAXIMIZED.toString() %>">
        <portlet:param name="struts_action" value="/farmaciaospim/vademecum_admifarm" />
    </portlet:actionURL>

    <form id="<portlet:namespace />formVademecum_<%= tipoVademecum %>"
        name="<portlet:namespace />formVademecum_<%= tipoVademecum %>"
        action="<%= importarVademecumURL %>" method="post" enctype="multipart/form-data"
        onsubmit="return <portlet:namespace />importarVademecum('<%= tipoVademecum %>');">

        <input type="hidden" name="operacion" value="importar" />
        <input type="hidden" name="tipo" value="<%= tipoVademecum %>" />
        <input type="hidden" name="tokenVademecum" value="<%= tokenVademecum %>" />

        <fieldset class="block-labels">
            <legend>Importar Vademecum <%= tituloVademecum %></legend>
            <table class="lfr-table" style="width: 100%;">
                <tr>
                    <td style="vertical-align: top; width: 45%;">
                        <table class="lfr-table">
                            <tr>
                                <td>
                                    <label for="<portlet:namespace />archivo_<%= tipoVademecum %>">
                                        Seleccionar archivo:
                                    </label>
                                </td>
                                <td>
                                    <input type="file" name="archivo" accept=".xlsx"
                                        id="<portlet:namespace />archivo_<%= tipoVademecum %>" />
                                </td>
                                <td>
                                    <a href="javascript:void(0)"
                                        onclick="help(event, '<portlet:namespace />helpVademecum_<%= tipoVademecum %>')">
                                        <img style="height: 16px; width: 16px" src="/html/images/help.png"
                                            title="Ayuda" alt="Ayuda" />
                                    </a>
                                </td>
                                <td>
                                    <input type="submit" value="Subir archivo"
                                        id="<portlet:namespace />botonImportar_<%= tipoVademecum %>" />
                                </td>
                            </tr>
                        </table>
                        <div id="<portlet:namespace />procesandoVademecum_<%= tipoVademecum %>"
                            style="display: none; margin-top: 15px;">
                            <liferay-ui:message key="procesando" />
                            <img alt="Procesando"
                                src="<%= themeDisplay.getPathThemeImages() %>/progress_bar/loading_animation.gif" />
                        </div>
                    </td>
                    <td style="vertical-align: top; width: 55%;">
                        <% if (errorConsulta) { %>
                            No se pudo consultar el Vadem&eacute;cum <%= tituloVademecum %>.
                        <% } else { %>
                            <% if (listado.size() > 1) { %>
                                <input type="checkbox" class="vademecum-ver-historico"
                                    id="<portlet:namespace />historial_<%= tipoVademecum %>"
                                    aria-controls="<portlet:namespace />listado_<%= tipoVademecum %>" />
                                <label for="<portlet:namespace />historial_<%= tipoVademecum %>">Ver hist&oacute;rico</label>
                            <% } %>
                            <table class="vademecum-tabla" id="<portlet:namespace />listado_<%= tipoVademecum %>">
                                <thead>
                                    <tr>
                                        <th scope="col">Versi&oacute;n</th>
                                        <th scope="col">Fecha de carga</th>
                                        <th scope="col">Cantidad de registros</th>
                                        <th scope="col">Descarga</th>
                                    </tr>
                                </thead>
                                <tbody>
                                <%
                                int numeroFila = 0;
                                for (Resumen fila : listado) {
                                    Timestamp fecha = fila.getFecha();
                                    String claseFila = numeroFila++ % 2 == 0
                                            ? "vademecum-fila-par" : "vademecum-fila-impar";
                                %>
                                    <tr class="<%= claseFila %><%= fila.isActual() ? "" : " vademecum-historico" %>">
                                        <td>
                                            <% if (fila.isActual()) { %>
                                                <strong>Actual</strong>
                                            <% } else { %>
                                                Hist&oacute;rico
                                            <% } %>
                                        </td>
                                        <td title="<%= fecha == null ? "" : fecha.toString() %>">
                                            <%= fecha == null ? "Sin fecha registrada" : formatoFecha.format(fecha) %>
                                        </td>
                                        <td><%= fila.getCantidad() %></td>
                                        <td>
                                            <% if (fila.isActual()) { %>
                                                <portlet:actionURL var="descargarActualURL"
                                                    windowState="<%= LiferayWindowState.MAXIMIZED.toString() %>">
                                                    <portlet:param name="struts_action"
                                                        value="/farmaciaospim/vademecum_admifarm" />
                                                    <portlet:param name="operacion" value="descargarActual" />
                                                    <portlet:param name="tipo" value="<%= tipoVademecum %>" />
                                                </portlet:actionURL>
                                                <a href="<%= descargarActualURL %>">Descargar actual</a>
                                            <% } %>
                                            <% if (fecha != null) { %>
                                                <portlet:actionURL var="descargarVademecumURL"
                                                    windowState="<%= LiferayWindowState.MAXIMIZED.toString() %>">
                                                    <portlet:param name="struts_action"
                                                        value="/farmaciaospim/vademecum_admifarm" />
                                                    <portlet:param name="operacion" value="descargar" />
                                                    <portlet:param name="tipo" value="<%= tipoVademecum %>" />
                                                    <portlet:param name="fecha" value="<%= fecha.toString() %>" />
                                                </portlet:actionURL>
                                                <a href="<%= descargarVademecumURL %>"
                                                    title="Descargar contenido, altas, bajas y modificaciones"><%=
                                                    fila.isActual() ? "Ver cambios de la carga" : "Descargar hist&oacute;rico" %></a>
                                            <% } %>
                                        </td>
                                    </tr>
                                <% } %>
                                </tbody>
                            </table>
                        <% } %>
                    </td>
                </tr>
            </table>
        </fieldset>
    </form>

    <div id="<portlet:namespace />helpVademecum_<%= tipoVademecum %>"
        class="containerPlus draggable {buttons:'c', skin:'default', width:'700', title:'Ayuda', closed:'true'}"
        style="top: 100px; left: 250px">
        Use un archivo <strong>.xlsx</strong> de Vademecum <%= tituloVademecum %>.
        En la primera hoja, coloque los encabezados en la fila 1 y los medicamentos desde la fila 2.
        <br /><br />
        <strong>Orden de las columnas</strong>
        <table class="lfr-table">
            <thead>
                <tr>
                    <th scope="col">A</th><th scope="col">B</th><th scope="col">C</th>
                    <th scope="col">D</th><th scope="col">E</th><th scope="col">F</th>
                    <% if ("ampliado".equals(tipoVademecum)) { %><th scope="col">G</th><% } %>
                </tr>
            </thead>
            <tbody>
                <tr>
                    <td>Registro</td><td>Nombre</td>
                    <% if ("ampliado".equals(tipoVademecum)) { %>
                        <td>Monodroga</td><td>Presentaci&oacute;n</td><td>Acci&oacute;n</td>
                        <td>Laboratorio</td><td>Tipo de venta</td>
                    <% } else { %>
                        <td>Presentaci&oacute;n</td><td>Acci&oacute;n</td><td>Monodroga</td>
                        <td>Laboratorio</td>
                    <% } %>
                </tr>
            </tbody>
        </table>
        El orden es fijo aunque cambien los t&iacute;tulos. Deje vac&iacute;as las columnas adicionales.
        <br /><br />
        Cada n&uacute;mero de registro debe ser &uacute;nico. Si falta o es inv&aacute;lido, el medicamento
        se importa sin n&uacute;mero. Las filas completamente vac&iacute;as se omiten.
        L&iacute;mite por archivo: 20 MB y 65.535 registros.
        <br /><br />
        Se conserva cada carga completa y se compara con el &uacute;ltimo hist&oacute;rico del mismo tipo.
        Si no existe hist&oacute;rico, se respalda primero el vigente con la fecha de ese respaldo.
        <br /><br />
        Descargar actual incluye los medicamentos vigentes. Las descargas por fecha incluyen
        el contenido importado, altas, bajas, modificaciones y un resumen.
        Para reutilizar la primera hoja, ordene sus columnas como indica la tabla y guarde el archivo como .xlsx.
    </div>
<% } %>
</div>

<script type="text/javascript">
function <portlet:namespace />importarVademecum(tipo) {
    var archivo = document.getElementById("<portlet:namespace />archivo_" + tipo);
    var boton = document.getElementById("<portlet:namespace />botonImportar_" + tipo);
    var procesando = document.getElementById("<portlet:namespace />procesandoVademecum_" + tipo);

    if (archivo == null || archivo.value == null || archivo.value == "") {
        alert("Debe seleccionar un archivo Excel.");
        return false;
    }
    boton.disabled = true;
    boton.value = "Procesando...";
    procesando.style.display = "block";
    return true;
}
</script>

<style type="text/css">
    #<portlet:namespace />vademecumAdmifarm .vademecum-historico {
        display: none;
    }
    #<portlet:namespace />vademecumAdmifarm .vademecum-ver-historico:checked ~ .vademecum-tabla .vademecum-historico {
        display: table-row;
    }
    #<portlet:namespace />vademecumAdmifarm .vademecum-tabla {
        width: 100%;
        border-collapse: collapse;
    }
    #<portlet:namespace />vademecumAdmifarm .vademecum-tabla th {
        background-color: #918580;
        color: #FFFFFF;
        font-weight: bold;
        padding: 8px 6px;
        text-align: center;
    }
    #<portlet:namespace />vademecumAdmifarm .vademecum-tabla td {
        padding: 7px 6px;
        text-align: center;
    }
    #<portlet:namespace />vademecumAdmifarm .vademecum-fila-par {
        background-color: #F3EEEB;
    }
    #<portlet:namespace />vademecumAdmifarm .vademecum-fila-impar {
        background-color: #DED9D6;
    }
</style>
