<%@ include file="/html/portlet/farmacia_ospim/init.jsp" %>

<%@ page import="java.text.SimpleDateFormat" %>
<%@ page import="java.util.Collections" %>
<%@ page import="java.util.List" %>
<%@ page import="ar.com.ospim.farmaciaOspim.services.ImportarFarmaciasMonotributoServiceUtil" %>

<%
    List<Object[]> importaciones = Collections.emptyList();

    try {
        importaciones = ImportarFarmaciasMonotributoServiceUtil.getImportacionesFarmaciasMonotributo();
    } catch (Exception e) {
        importaciones = Collections.emptyList();
    }

    SimpleDateFormat formatoFecha = new SimpleDateFormat("dd/MM/yyyy");
%>

<portlet:renderURL var="volverFarmaciasMonotributoURL" windowState="<%= LiferayWindowState.MAXIMIZED.toString() %>">
    <portlet:param name="struts_action" value="/farmaciaospim/view"/>
    <portlet:param name="tabs1" value="subir-archivo"/>
    <portlet:param name="tipoImportacion" value="5"/>
</portlet:renderURL>

<portlet:actionURL var="importarFarmaciasMonotributoURL" windowState="<%= LiferayWindowState.MAXIMIZED.toString() %>">
    <portlet:param name="struts_action" value="/farmaciaospim/farmacias_monotributo"/>
</portlet:actionURL>

<form id="<portlet:namespace />formFarmaciasMonotributo"
    name="<portlet:namespace />formFarmaciasMonotributo"
    action="<%= importarFarmaciasMonotributoURL %>"
    method="post"
    enctype="multipart/form-data"
    onsubmit="return <portlet:namespace />importarFarmaciasMonotributo();">

    <input type="hidden"
        name="redirect"
        value="<%= volverFarmaciasMonotributoURL %>"/>

    <fieldset class="block-labels">

        <legend>Subir Archivo Farmacias Operativas Monotributo</legend>

        <table class="lfr-table" style="width: 100%;">

            <tr>
                <td style="vertical-align: top; width: 45%;">

                    <table class="lfr-table">
                        <tr>

                            <td>
                                <input type="file"
                                    id="<portlet:namespace />archivoMonotributo"
                                    name="archivo"
                                    accept=".xlsx"/>
                            </td>

                            <td>
                                <a href="javascript:void(0)"
                                   onclick="help(event, 'helpFarmaciasAdmifarmMono')">

                                    <img
                                        style="height: 16px; width: 16px"
                                        src="/html/images/help.png"
                                        title="Ayuda"
                                        alt="Ayuda"/>

                                </a>
                            </td>

                            <td>
                                <input id="<portlet:namespace />botonImportarMonotributo"
                                    type="submit"
                                    value="Subir archivo"/>

                                <span id="<portlet:namespace />procesandoFarmaciasMonotributo"
                                    style="display: none; margin-left: 10px; white-space: nowrap;">

                                    <img src="<%= themeDisplay.getPathThemeImages() %>/progress_bar/loading_animation.gif"
                                        alt="Procesando"
                                        style="height: 16px; vertical-align: middle;"/>

                                    Procesando archivo...

                                </span>
                            </td>

                        </tr>
                    </table>

                </td>

                <td style="vertical-align: top; width: 55%;">

                    <table style="width: 100%;">

                        <tr>
                            <td>
                                <label>
                                    Listado Archivos Farmacias Operativas Monotributo:
                                </label>
                            </td>
                        </tr>

                        <tr>
                            <td>&nbsp;</td>
                        </tr>

                        <% if (importaciones.isEmpty()) { %>

                            <tr>
                                <td>No hay archivos subidos.</td>
                            </tr>

                        <% } else { %>

                            <tr>
                                <td>
                                    Mostrando <%= importaciones.size() %> resultados.
                                </td>
                            </tr>

                            <tr>
                                <td>&nbsp;</td>
                            </tr>

                            <tr>
                                <td>

                                    <table class="farmacias-admifarm-tabla">

                                        <thead>
                                            <tr>
                                                <th>Fecha Importación</th>
                                                <th>Cantidad de registros</th>
                                            </tr>
                                        </thead>

                                        <tbody>

                                            <%
                                                int numeroFila = 0;

                                                for (Object[] importacion : importaciones) {

                                                    String claseFila = numeroFila % 2 == 0
                                                            ? "farmacias-admifarm-fila-par"
                                                            : "farmacias-admifarm-fila-impar";

                                                    java.sql.Timestamp fechaImportacion = (java.sql.Timestamp) importacion[1];
                                                    Integer cantidadRegistros = (Integer) importacion[2];
                                            %>

                                            <tr class="<%= claseFila %>">

                                                <td>
                                                    <% if (fechaImportacion != null) { %>
                                                        <%= formatoFecha.format(fechaImportacion) %>
                                                    <% } else { %>
                                                        -
                                                    <% } %>
                                                </td>

                                                <td>
                                                    <%= cantidadRegistros %>
                                                </td>

                                            </tr>

                                            <%
                                                    numeroFila++;
                                                }
                                            %>

                                        </tbody>

                                    </table>

                                </td>
                            </tr>

                        <% } %>

                    </table>

                </td>

            </tr>

        </table>

    </fieldset>

</form>

<script type="text/javascript">

function <portlet:namespace />importarFarmaciasMonotributo() {

    var archivo = document.getElementById("<portlet:namespace />archivoMonotributo");
    var boton = document.getElementById("<portlet:namespace />botonImportarMonotributo");
    var procesando = document.getElementById("<portlet:namespace />procesandoFarmaciasMonotributo");

    if (archivo == null || archivo.value == null || archivo.value == "") {
        alert("Debe seleccionar un archivo Excel.");
        return false;
    }

    boton.disabled = true;
    boton.value = "Procesando...";

    procesando.style.display = "inline-block";

    return true;
}

</script>

<style type="text/css">

.farmacias-admifarm-tabla {
    width: 100%;
    border-collapse: collapse;
}

.farmacias-admifarm-tabla th {
    background-color: #918580;
    color: #FFFFFF;
    font-weight: bold;
    padding: 8px 6px;
    text-align: center;
}

.farmacias-admifarm-tabla td {
    padding: 7px 6px;
    text-align: center;
}

.farmacias-admifarm-fila-par {
    background-color: #F3EEEB;
}

.farmacias-admifarm-fila-impar {
    background-color: #DED9D6;
}

</style>