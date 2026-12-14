<%@ include file="/html/portlet/farmacia_ospim/init.jsp" %>

<%@ page import="java.util.List" %>
<%@ page import="java.util.Collections" %>
<%@ page import="com.liferay.portal.kernel.util.HtmlUtil" %>

<%
    String codigoAdmifarm = ParamUtil.getString(renderRequest, "codigoAdmifarm", "");
    String cuitAdmifarm = ParamUtil.getString(renderRequest, "cuitAdmifarm", "");
    String nombreAdmifarm = ParamUtil.getString(renderRequest, "nombreAdmifarm", "");
    String provinciaAdmifarm = ParamUtil.getString(renderRequest, "provinciaAdmifarm", "");
    String localidadAdmifarm = ParamUtil.getString(renderRequest, "localidadAdmifarm", "");
    String tipoFarmaciaAdmifarm = ParamUtil.getString(renderRequest, "tipoFarmaciaAdmifarm", "");
    
    List<Object[]> farmaciasAdmifarm = (List<Object[]>) renderRequest.getAttribute("farmaciasAdmifarmResultado");

    if (farmaciasAdmifarm == null) {
        farmaciasAdmifarm = Collections.emptyList();
    }

    List<Object[]> ubicacionesAdmifarm = (List<Object[]>) renderRequest.getAttribute("ubicacionesFarmaciasAdmifarm");

    if (ubicacionesAdmifarm == null) {
        ubicacionesAdmifarm = Collections.emptyList();
    }

    Integer paginaObjAdmifarm = (Integer) renderRequest.getAttribute("paginaFarmaciasAdmifarm");
    int paginaActualAdmifarm = paginaObjAdmifarm != null ? paginaObjAdmifarm.intValue() : 1;
    Integer totalObjAdmifarm = (Integer) renderRequest.getAttribute("totalRegistrosFarmaciasAdmifarm");
    Integer totalPaginasObjAdmifarm = (Integer) renderRequest.getAttribute("totalPaginasFarmaciasAdmifarm");
    int totalRegistrosAdmifarm = totalObjAdmifarm != null ? totalObjAdmifarm.intValue() : 0;
    int totalPaginasAdmifarm = totalPaginasObjAdmifarm != null ? totalPaginasObjAdmifarm.intValue() : 0;
    boolean errorBusquedaAdmifarm = Boolean.TRUE.equals(renderRequest.getAttribute("errorBusquedaFarmaciasAdmifarm"));
    boolean busquedaEjecutadaAdmifarm = Boolean.TRUE.equals(renderRequest.getAttribute("busquedaEjecutadaFarmaciasAdmifarm"));
%>

<portlet:renderURL var="urlBusquedaAdmifarm" windowState="<%= LiferayWindowState.MAXIMIZED.toString() %>">
	<portlet:param name="struts_action" value="/farmaciaospim/buscar_farmacias_admifarm"/>
	<portlet:param name="tabs1" value="farmacias-admifarm"/>
</portlet:renderURL>

<fieldset class="block-labels">
    <legend>Farmacias</legend>

    <table>
        <tr>
            <td colspan="12">&nbsp;</td>
        </tr>
		
		<tr>
		    <td>
		        <label for="<portlet:namespace />tipoFarmaciaAdmifarm">
		            Tipo Farmacia:
		            <span style="color:red;">*</span>
		        </label>
		    </td>
		
		    <td>
		        <select
		            id="<portlet:namespace />tipoFarmaciaAdmifarm"
		            style="width:200px;"
		            onchange="<portlet:namespace />cambiarTipoFarmaciaAdmifarm();">
		
		            <option value="">
		                Seleccione Tipo Farmacia
		            </option>
		
		            <option value="501"
		                <%= "501".equals(tipoFarmaciaAdmifarm) ? "selected=\"selected\"" : "" %>>
		                501 - Monotributo
		            </option>
		
		            <option value="526"
		                <%= "526".equals(tipoFarmaciaAdmifarm) ? "selected=\"selected\"" : "" %>>
		                526 - Ospim General
		            </option>
		
		        </select>
		    </td>
		</tr>
		
		<tr>
            <td colspan="12">&nbsp;</td>
        </tr>
        
		<tr>

            <td>
                <label>
                    Provincia:
                </label>
            </td>

            <td>

                <select
                    id="<portlet:namespace />provinciaAdmifarm"
                    style="width:150px;"
                    onchange="<portlet:namespace />filtrarLocalidadesAdmifarm('');">

                    <option value="">
                        Seleccione Provincia
                    </option>

                </select>

            </td>

            <td colspan="12">&nbsp;</td>
            <td colspan="12">&nbsp;</td>

            <td>
                <label>
                    Localidad:
                </label>
            </td>

            <td>

                <select
                    id="<portlet:namespace />localidadAdmifarm"
                    style="width:250px;">

                    <option value="">
                        Seleccione una localidad
                    </option>

                </select>

            </td>

        </tr>
        
         <tr>
            <td colspan="12">&nbsp;</td>
            <td colspan="12">&nbsp;</td>
        </tr>
        
        <tr>
            <td>
                <label>
                    Código Farmacia:&nbsp;&nbsp;
                </label>
            </td>

            <td>
                <input id="<portlet:namespace />codigoAdmifarm"
                    type="text"
                    size="20"
                    maxlength="16"
                    value="<%= HtmlUtil.escape(codigoAdmifarm) %>"/>
            </td>

            <td colspan="12">&nbsp;</td>
            <td colspan="12">&nbsp;</td>

            <td>
                <label>
                    CUIT:&nbsp;&nbsp;
                </label>
            </td>

            <td>
                <input id="<portlet:namespace />cuitAdmifarm"
                    type="text"
                    size="35"
                    maxlength="20"
                    value="<%= HtmlUtil.escape(cuitAdmifarm) %>"/>
            </td>

            <td colspan="12">&nbsp;</td>
            <td colspan="12">&nbsp;</td>

            <td>
                <label>
                    Descripción:&nbsp;&nbsp;
                </label>
            </td>

            <td>
                <input id="<portlet:namespace />nombreAdmifarm"
                    type="text"
                    size="35"
                    maxlength="100"
                    value="<%= HtmlUtil.escape(nombreAdmifarm) %>"/>
            </td>

        </tr>
    </table>

</fieldset>

<table>

    <tr>
        <td colspan="12">&nbsp;</td>
    </tr>

    <tr>

        <td align="left">

            <input
                id="<portlet:namespace />buscarAdmifarm"
                type="button"
                value="Buscar"
                onclick="<portlet:namespace />buscarFarmaciasAdmifarm(1, false);"/>

        </td>

    </tr>

    <tr>
        <td colspan="12">&nbsp;</td>
    </tr>

</table>

<fieldset class="block-labels">

    <div align="center" id="<portlet:namespace />buscandoAdmifarm" style="display:none;">

        <table>

            <tr>

                <td>
                    <liferay-ui:message key="buscando"/>
                </td>

                <td align="center">

                    <img alt="Buscando" src="<%= themeDisplay.getPathThemeImages() %>/progress_bar/loading_animation.gif"/>
                </td>

            </tr>

        </table>

    </div>

    <div id="<portlet:namespace />contenedorResultadosAdmifarm">
        <div id="<portlet:namespace />fragmentoResultadosAdmifarm">

            <select id="<portlet:namespace />catalogoUbicacionesAdmifarm"
                style="display:none;">

                <%
                    for (Object[] ubicacionAdmifarm : ubicacionesAdmifarm) {
                        String provinciaUbicacionAdmifarm = ubicacionAdmifarm[0] == null ? "" : String.valueOf(ubicacionAdmifarm[0]);
                        String localidadUbicacionAdmifarm = ubicacionAdmifarm[1] == null ? "" : String.valueOf(ubicacionAdmifarm[1]);
                %>

                    <option value="<%= HtmlUtil.escape(localidadUbicacionAdmifarm) %>"
                        data-provincia="<%= HtmlUtil.escape(provinciaUbicacionAdmifarm) %>">
                        <%= HtmlUtil.escape(localidadUbicacionAdmifarm) %>
                    </option>

                <%
                    }
                %>

            </select>

            <% if (errorBusquedaAdmifarm) { %>

                <div class="portlet-msg-error">
                    Ocurrió un error al consultar
                    las Farmacias Admifarm.
                </div>
            <% } else { %>
                <table class="lfr-table" style="width:100%;">

                    <tr>

                        <td style="text-align:center;">

                            <%= totalRegistrosAdmifarm %>
                            Resultados.
                            &nbsp;&nbsp;
                            <%= totalPaginasAdmifarm == 0 ? 0 : paginaActualAdmifarm %> / <%= totalPaginasAdmifarm %> páginas
                            &nbsp;&nbsp;

                            <% if (totalPaginasAdmifarm == 0) { %>

							    <select disabled="disabled">
							        <option value="0">0</option>
							    </select>
							
							<% } else { %>

                                <select id="<portlet:namespace />paginaSeleccionadaAdmifarm"
                                    onchange="<portlet:namespace />buscarFarmaciasAdmifarm(this.value, false);">

                                    <%
                                        for (int numeroPaginaAdmifarm = 1;
                                            numeroPaginaAdmifarm <= totalPaginasAdmifarm;
                                            numeroPaginaAdmifarm++) {
                                    %>

                                        <option value="<%= numeroPaginaAdmifarm %>"
                                            <%= numeroPaginaAdmifarm == paginaActualAdmifarm
                                                ? "selected=\"selected\""
                                                : "" %>>

                                            <%= numeroPaginaAdmifarm %>

                                        </option>

                                    <%
                                        }
                                    %>

                                </select>

                            <% } %>

                            <% if (paginaActualAdmifarm > 1) { %>

                                &nbsp;&nbsp;
                                <a href="javascript:void(0)"
                                    onclick="<portlet:namespace />buscarFarmaciasAdmifarm(<%= paginaActualAdmifarm - 1 %>, false);">
                                    &laquo; Anterior
                                </a>

                            <% } %>

                            <% if (paginaActualAdmifarm < totalPaginasAdmifarm) { %>

                                &nbsp;&nbsp;

                                <a href="javascript:void(0)"
                                    onclick="<portlet:namespace />buscarFarmaciasAdmifarm(<%= paginaActualAdmifarm + 1 %>, false);">
                                    Siguiente &raquo;

                                </a>

                            <% } %>

                        </td>

                    </tr>

                </table>

<div style="width:100%; overflow-x:auto;">

    <table class="farmacias-admifarm-resultados">

        <thead>
            <tr>
                <th>Código Farmacia</th>
                <th>Descripción</th>
                <th>CUIT</th>
                <th>Dirección</th>
                <th>Localidad</th>
                <th>Provincia</th>
                <th>C.P.</th>
                <th>Región</th>
                <th>Teléfono</th>
            </tr>
        </thead>

        <tbody>

            <% if (farmaciasAdmifarm.isEmpty()) { %>

                <tr class="farmacias-admifarm-fila-par">

                    <td colspan="9" align="center">
                        No se ha encontrado ningún registro de farmacia.
                    </td>

                </tr>

            <% } else { %>

                <%
                    int numeroFilaAdmifarm = 0;

                    int[] ordenColumnasAdmifarm = {
                        0, 1, 7, 2, 4, 5, 3, 6, 8
                    };

                    for (Object[] farmaciaAdmifarm : farmaciasAdmifarm) {

                        String claseFilaAdmifarm = numeroFilaAdmifarm % 2 == 0
                                ? "farmacias-admifarm-fila-par"
                                : "farmacias-admifarm-fila-impar";
                %>

                    <tr class="<%= claseFilaAdmifarm %>">

                        <% for (int columnaAdmifarm : ordenColumnasAdmifarm) { %>
                            <td>
                                <%= HtmlUtil.escape(farmaciaAdmifarm[columnaAdmifarm] == null ? "" : String.valueOf(farmaciaAdmifarm[columnaAdmifarm])
                                ) %>
                            </td>

                        <% } %>

                    </tr>

                <%
                        numeroFilaAdmifarm++;
                    }
                %>

            <% } %>

        </tbody>

    </table>

</div>

<% } %>
        </div>

    </div>

</fieldset>

<script type="text/javascript">

function <portlet:namespace />filtrarLocalidadesAdmifarm(localidadSeleccionada) {

    var provincia = jQuery("#<portlet:namespace />provinciaAdmifarm").val();
    var comboLocalidades = jQuery("#<portlet:namespace />localidadAdmifarm");
    var localidades = jQuery("#<portlet:namespace />catalogoUbicacionesAdmifarm option");

    comboLocalidades.empty();
    comboLocalidades.append(jQuery("<option></option>").val("").text("Seleccione una localidad"));

    var agregadas = {};

    localidades.each(function() {

        var provinciaItem = jQuery(this).attr("data-provincia");
        var localidadItem = jQuery(this).val();

        if ((provincia == "" || provincia == provinciaItem) && !agregadas[localidadItem]) {
            comboLocalidades.append(jQuery("<option></option>").val(localidadItem).text(localidadItem));

            agregadas[localidadItem] = true;
        }

    });

    if (localidadSeleccionada) {
        comboLocalidades.val(localidadSeleccionada);
    }
}

function <portlet:namespace />cargarUbicacionesAdmifarm() {

    var comboProvincia = jQuery("#<portlet:namespace />provinciaAdmifarm");
    var comboLocalidad = jQuery("#<portlet:namespace />localidadAdmifarm");
    var provinciaActual = comboProvincia.val();
    var localidadActual = comboLocalidad.val();
    var provinciasAgregadas = {};

    comboProvincia.empty();
    comboProvincia.append(jQuery("<option></option>").val("").text("Seleccione Provincia"));

    jQuery("#<portlet:namespace />catalogoUbicacionesAdmifarm option").each(function() {

        var provinciaItem =jQuery(this).attr("data-provincia");

        if (provinciaItem && !provinciasAgregadas[provinciaItem]) {
            comboProvincia.append(jQuery("<option></option>").val(provinciaItem).text(provinciaItem));
            provinciasAgregadas[provinciaItem] = true;
        }

    });

    comboProvincia.val(provinciaActual || "");

    <portlet:namespace />filtrarLocalidadesAdmifarm(localidadActual);
}

function <portlet:namespace />buscarFarmaciasAdmifarm(pagina,soloUbicaciones) {

	var tipoFarmacia = jQuery("#<portlet:namespace />tipoFarmaciaAdmifarm").val();

	if (tipoFarmacia != "501" && tipoFarmacia != "526") {

	    if (soloUbicaciones !== true) {
	        alert("Debe seleccionar un Tipo de Farmacia.");
	    }

	    return;
	}
	
    var codigo = jQuery("#<portlet:namespace />codigoAdmifarm").val();
    var cuit = jQuery("#<portlet:namespace />cuitAdmifarm").val();
    var nombre = jQuery("#<portlet:namespace />nombreAdmifarm").val();
    var provincia = jQuery("#<portlet:namespace />provinciaAdmifarm").val();
    var localidad = jQuery("#<portlet:namespace />localidadAdmifarm").val();
    
    var url = '<%= urlBusquedaAdmifarm %>';
    
    url += "&<portlet:namespace />tipoFarmaciaAdmifarm="+ encodeURIComponent(tipoFarmacia);

    url += "&<portlet:namespace />codigoAdmifarm=" + encodeURIComponent(codigo);
    url += "&<portlet:namespace />cuitAdmifarm=" + encodeURIComponent(cuit);
    url += "&<portlet:namespace />nombreAdmifarm=" + encodeURIComponent(nombre);
    url += "&<portlet:namespace />provinciaAdmifarm=" + encodeURIComponent(provincia);
    url += "&<portlet:namespace />localidadAdmifarm=" + encodeURIComponent(localidad);
    url += "&<portlet:namespace />paginaAdmifarm=" + encodeURIComponent(pagina);

    if (soloUbicaciones === true) {

        url += "&<portlet:namespace />soloUbicacionesAdmifarm=1";

        jQuery.get(url, function(response) {

            if (jQuery("#<portlet:namespace />tipoFarmaciaAdmifarm").val() != tipoFarmacia) {
                return;
            }

            //elimina scripts antes de procesar el HTML
            var htmlLimpio = response.replace(/<script\b[^>]*>[\s\S]*?<\/script\s*>/gi,"");
            var respuesta = jQuery("<div></div>").html(htmlLimpio);
            var ubicaciones = respuesta.find("#<portlet:namespace />catalogoUbicacionesAdmifarm");

            if (ubicaciones.length > 0) {

                jQuery("#<portlet:namespace />catalogoUbicacionesAdmifarm").html(ubicaciones.html());

                <portlet:namespace />cargarUbicacionesAdmifarm();
            }

        });

        return;
    }

    if (soloUbicaciones !== true) {
        jQuery("#<portlet:namespace />buscandoAdmifarm").show();
    }

    jQuery("#<portlet:namespace />contenedorResultadosAdmifarm").load(
        url + " #<portlet:namespace />fragmentoResultadosAdmifarm",
        function(response, status) {
            jQuery("#<portlet:namespace />buscandoAdmifarm").hide();

            if (status == "error") {
                jQuery(this).html("Ocurrió un error al buscar las farmacias.");
                return;
            }

            <portlet:namespace />cargarUbicacionesAdmifarm();

        }
    );
}

jQuery(function() {
    <portlet:namespace />cargarUbicacionesAdmifarm();

    jQuery(
        "#<portlet:namespace />codigoAdmifarm, " +
        "#<portlet:namespace />cuitAdmifarm, " +
        "#<portlet:namespace />nombreAdmifarm"
    ).keydown(function(e) {

        if (e.which == 13) {
            e.preventDefault();
            <portlet:namespace />buscarFarmaciasAdmifarm(1,false);
        }

    });

    <% if (!busquedaEjecutadaAdmifarm && ("501".equals(tipoFarmaciaAdmifarm) || "526".equals(tipoFarmaciaAdmifarm))) { %>
   		<portlet:namespace />buscarFarmaciasAdmifarm(1, true);
	<% } %>

});

function <portlet:namespace />cambiarTipoFarmaciaAdmifarm() {

    var tipoFarmacia = jQuery("#<portlet:namespace />tipoFarmaciaAdmifarm").val();

    jQuery("#<portlet:namespace />codigoAdmifarm").val("");
    jQuery("#<portlet:namespace />cuitAdmifarm").val("");
    jQuery("#<portlet:namespace />nombreAdmifarm").val("");

    jQuery("#<portlet:namespace />provinciaAdmifarm")
        .empty()
        .append(
            jQuery("<option></option>")
                .val("")
                .text("Seleccione Provincia")
        );

    jQuery("#<portlet:namespace />localidadAdmifarm")
        .empty()
        .append(
            jQuery("<option></option>")
                .val("")
                .text("Seleccione una localidad")
        );

    if (tipoFarmacia == "501" || tipoFarmacia == "526") {

        <portlet:namespace />buscarFarmaciasAdmifarm(1, true);
    }
}

</script>


<style type="text/css">

.farmacias-admifarm-resultados {
    width: 100%;
    border-collapse: collapse;
    font-size: 11px;
    white-space: nowrap;
}

.farmacias-admifarm-resultados th {
    background-color: #918580;
    color: #FFFFFF;
    font-weight: bold;
    padding: 6px;
    text-align: left;
}

.farmacias-admifarm-resultados td {
    padding: 7px 6px;
    border-bottom: 1px solid #DDDDDD;
    white-space: nowrap;
}

.farmacias-admifarm-fila-par {
    background-color: #F3EEEB;
}

.farmacias-admifarm-fila-impar {
    background-color: #DED9D6;
}

</style>
