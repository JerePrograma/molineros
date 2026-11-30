<%--
Responsabilidad:
    Renderiza la pantalla principal y listado de requerimientos.
Incluido desde:
    requerimiento_compra_cotizados.jsp
Pantallas o estados de uso:
    Búsqueda, selección o popup según el forward indicado.
Entradas requeridas:
    Atributos preparados por el Action asociado al forward.
Atributos de request consumidos:
    Los atributos enumerados en el scriptlet inicial del archivo.
Parámetros consumidos:
    Sólo parámetros de render ya validados por el Action; no persiste datos.
IDs o funciones JavaScript expuestos:
    estado, sector_id, afiliado_cuil_titular, afiliado_int, afiliado_tipo_doc, afiliado_nro_doc
Efectos secundarios:
    Sólo modifica el DOM o comunica la selección al callback namespaced.
--%>
<%@ include file="/html/portlet/compras/init.jsp" %>
<%@ taglib uri="http://java.sun.com/portlet_2_0" prefix="portlet" %>

<%@ page import="ar.com.ospim.compras.requerimientos.helper.ExportarRequerimientosCompraHelper" %>

<%
String estadoForzado =
        (String) request.getAttribute(
                "COMPRAS_ESTADO_FORZADO"
        );

boolean estadoForzadoActivo =
        !WebKeysCompras.isEmpty(estadoForzado);

boolean cotizadosIncluyeReclamoRp =
        Boolean.TRUE.equals(
                request.getAttribute(
                        WebKeysCompras.COTIZADOS_INCLUYE_RECLAMO_RP
                )
        );

boolean showABMButtons =
        user != null
        && PermissionUtil.userContainsRole(
                user,
                ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper.getRolAbmCompras()
        )
        && !estadoForzadoActivo;

/*
 * ViewComprasAction y BuscarRequerimientosComprasAction publican estos
 * catálogos. El JSP deja de abrir consultas de respaldo para estados/sectores.
 */
List<RequerimientoCompraSector> sectores =
        (List<RequerimientoCompraSector>)
                renderRequest.getAttribute(
                        WebKeysCompras.SECTORES_REQUERIMIENTO
                );

if (sectores == null) {
    sectores =
            new ArrayList<RequerimientoCompraSector>();
}

List<RequerimientoCompraEstado> estados =
        (List<RequerimientoCompraEstado>)
                renderRequest.getAttribute(
                        WebKeysCompras.ESTADOS_REQUERIMIENTO
                );

if (estados == null) {
    estados =
            new ArrayList<RequerimientoCompraEstado>();
}

// ViewComprasAction prepara los pendientes iniciales; el filtro queda en Todos.
String estadoFiltro =
        ParamUtil.getString(
                renderRequest,
                "estado",
                "0"
        );

if (WebKeysCompras.isEmpty(estadoFiltro)) {
    estadoFiltro = "0";
}

if (estadoForzadoActivo) {
    estadoFiltro = estadoForzado;
}

String sectorFiltro =
        ParamUtil.getString(
                renderRequest,
                "sector_id",
                "0"
        );

if (WebKeysCompras.isEmpty(sectorFiltro)) {
    sectorFiltro = "0";
}

String idRequerimientoCompraFiltro =
        ParamUtil.getString(
                renderRequest,
                "id_requerimiento_compra",
                ""
        );

if (WebKeysCompras.isEmpty(idRequerimientoCompraFiltro)) {
    idRequerimientoCompraFiltro =
            ParamUtil.getString(
                    renderRequest,
                    renderResponse.getNamespace()
                            + "id_requerimiento_compra",
                    ""
            );
}

idRequerimientoCompraFiltro =
        idRequerimientoCompraFiltro.trim();

String numeroRpFiltro = ParamUtil.getString(renderRequest, "id_reclamo_prestacional",
        ParamUtil.getString(renderRequest, renderResponse.getNamespace() + "id_reclamo_prestacional", "")).trim();
boolean listadoParaAutorizar = "para-autorizar".equals(renderRequest.getAttribute("tabs1"));

String surgeFiltro =
        ParamUtil.getString(
                renderRequest,
                "surge",
                ""
        );

if (!"true".equals(surgeFiltro)
        && !"false".equals(surgeFiltro)) {
    surgeFiltro = "";
}

String idTercerizadoraFiltro =
        ParamUtil.getString(
                renderRequest,
                "id_tercerizadora",
                ""
        );

if (WebKeysCompras.isEmpty(idTercerizadoraFiltro)) {
    idTercerizadoraFiltro =
            ParamUtil.getString(
                    renderRequest,
                    renderResponse.getNamespace()
                            + "id_tercerizadora",
                    ""
            );
}

if (idTercerizadoraFiltro != null) {
    idTercerizadoraFiltro =
            idTercerizadoraFiltro
                    .trim()
                    .toUpperCase();
}

if ("0".equals(idTercerizadoraFiltro)) {
    idTercerizadoraFiltro = "";
}

Calendar fechaAltaDesde =
        CalendarFactoryUtil.getCalendar();
fechaAltaDesde.setTime(new Date());

Calendar fechaAltaHasta =
        CalendarFactoryUtil.getCalendar();
fechaAltaHasta.setTime(new Date());

List<TercerizadoraServicio> tercerizadoras =
        (List<TercerizadoraServicio>) request.getAttribute(
                "compras.requerimientos.tercerizadoras"
        );

if (tercerizadoras == null) {
    tercerizadoras =
            new ArrayList<TercerizadoraServicio>();
}
%>

<style type="text/css">
    .compras-filtro-requerimientos {
        margin-bottom: 12px;
    }

    .compras-filtro-requerimientos
    .compras-filtro-afiliado > td {
        padding-top: 12px;
        padding-bottom: 12px;
    }

    .compras-filtro-requerimientos
    .compras-filtro-acciones > td {
        padding-top: 12px;
    }

    .compras-filtro-requerimientos
    .compras-filtro-boton-buscar {
        margin-right: 8px;
    }
</style>

<fieldset class="block-labels compras-filtro-requerimientos">
    <legend>
        Filtro de búsqueda de requerimientos de compras
    </legend>

    <table class="lfr-table">
        <tr>
            <td>
                <label>Fecha de alta desde:</label>
            </td>

            <td>
                <liferay-ui:input-date
                        dayParam="fechaAltaDesdeDia"
                        dayValue="-1"
                        dayNullable="<%= true %>"
                        monthParam="fechaAltaDesdeMes"
                        monthValue="-1"
                        monthNullable="<%= true %>"
                        yearParam="fechaAltaDesdeAnio"
                        yearValue="-1"
                        yearNullable="<%= true %>"
                        yearRangeStart="2025"
                        yearRangeEnd="<%= fechaAltaDesde.get(Calendar.YEAR)%>"
                        firstDayOfWeek="<%= fechaAltaDesde.getFirstDayOfWeek() - 1 %>"
                        disabled="<%= false %>" />
            </td>

            <td>
                <label>Fecha de alta hasta:</label>
            </td>

            <td>
                <liferay-ui:input-date
                        dayParam="fechaAltaHastaDia"
                        dayValue="-1"
                        dayNullable="<%= true %>"
                        monthParam="fechaAltaHastaMes"
                        monthValue="-1"
                        monthNullable="<%= true %>"
                        yearParam="fechaAltaHastaAnio"
                        yearValue="-1"
                        yearNullable="<%= true %>"
                        yearRangeStart="2025"
                        yearRangeEnd="<%= fechaAltaHasta.get(Calendar.YEAR)%>"
                        firstDayOfWeek="<%= fechaAltaHasta.getFirstDayOfWeek() - 1 %>"
                        disabled="<%= false %>" />
            </td>

            <td><label for="<portlet:namespace />id_reclamo_prestacional">Nro. de RP:</label></td>
            <td><input id="<portlet:namespace />id_reclamo_prestacional"
                       name="<portlet:namespace />id_reclamo_prestacional" type="text" size="10"
                       value="<%= HtmlUtil.escape(numeroRpFiltro) %>" /></td>
        </tr>

        <tr>
            <td>
                <label for="<portlet:namespace />id_requerimiento_compra">
                    ID:
                </label>
            </td>

            <td>
                <input id="<portlet:namespace />id_requerimiento_compra"
                       name="<portlet:namespace />id_requerimiento_compra"
                       type="text"
                       size="10"
                       value="<%= HtmlUtil.escape(
                               idRequerimientoCompraFiltro
                       ) %>" />
            </td>

            <td>
                <label>Estado:</label>
            </td>

            <td>
                <select id="<portlet:namespace />estado"
                        name="<portlet:namespace />estado"
                        <%= estadoForzadoActivo
                                ? "disabled=\"disabled\""
                                : "" %>>

                    <option value="0"
                            <%= "0".equals(estadoFiltro)
                                    ? "selected"
                                    : "" %>>
                        Todos
                    </option>

                    <%
                    for (int i = 0; i < estados.size(); i++) {
                        RequerimientoCompraEstado estado =
                                estados.get(i);

                        if (estado == null) {
                            continue;
                        }

                        String idEstado =
                                String.valueOf(
                                        estado.getIdEstado()
                                );
                    %>

                        <option value="<%= idEstado %>"
                                <%= idEstado.equals(estadoFiltro)
                                        ? "selected"
                                        : "" %>>

                            <%= HtmlUtil.escape(
                                    cotizadosIncluyeReclamoRp
                                    && idEstado.equals(
                                            String.valueOf(
                                                    ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper.getEstadoCotizado()
                                            )
                                    )
                                            ? "COTIZADO / RECLAMO (RP)"
                                            : estado.getDescripcionVisible()
                            ) %>
                        </option>

                    <%
                    }
                    %>
                </select>
            </td>

            <td>
                <label>Sector:</label>
            </td>

            <td>
                <select id="<portlet:namespace />sector_id"
                        name="<portlet:namespace />sector_id">

                    <option value="0"
                            <%= "0".equals(sectorFiltro)
                                    ? "selected"
                                    : "" %>>
                        Todos
                    </option>

                    <%
                    for (int i = 0; i < sectores.size(); i++) {
                        RequerimientoCompraSector sector =
                                sectores.get(i);

                        if (sector == null) {
                            continue;
                        }

                        String idSector =
                                String.valueOf(
                                        sector.getIdSector()
                                );
                    %>

                        <option value="<%= idSector %>"
                                <%= idSector.equals(sectorFiltro)
                                        ? "selected"
                                        : "" %>>

                            <%= HtmlUtil.escape(
                                    sector.getDescripcionVisible()
                            ) %>
                        </option>

                    <%
                    }
                    %>
                </select>
            </td>
        </tr>

        <tr class="compras-filtro-afiliado">
            <td colspan="6">
                <fieldset class="block-labels">
                    <legend>
                        Búsqueda por afiliado
                    </legend>

                    <liferay-util:include
                            page="/html/portlet/autorizaciones/busqueda_afiliado.jsp">

                        <liferay-util:param
                                name="edit_mode"
                                value="true" />
                    </liferay-util:include>

                    <input id="<portlet:namespace />afiliado_cuil_titular"
                           name="<portlet:namespace />afiliado_cuil_titular"
                           type="hidden"
                           value="" />

                    <input id="<portlet:namespace />afiliado_int"
                           name="<portlet:namespace />afiliado_int"
                           type="hidden"
                           value="" />

                    <input id="<portlet:namespace />afiliado_tipo_doc"
                           name="<portlet:namespace />afiliado_tipo_doc"
                           type="hidden"
                           value="" />

                    <input id="<portlet:namespace />afiliado_nro_doc"
                           name="<portlet:namespace />afiliado_nro_doc"
                           type="hidden"
                           value="" />

                    <input id="<portlet:namespace />afiliado_apellido"
                           name="<portlet:namespace />afiliado_apellido"
                           type="hidden"
                           value="" />

                    <input id="<portlet:namespace />afiliado_nombre"
                           name="<portlet:namespace />afiliado_nombre"
                           type="hidden"
                           value="" />

                    <input id="<portlet:namespace />afiliado_id_seccional"
                           name="<portlet:namespace />afiliado_id_seccional"
                           type="hidden"
                           value="" />
                </fieldset>
            </td>
        </tr>

        <tr>
            <td>
                <label>Tercerizadora:</label>
            </td>

            <td>
                <select id="<portlet:namespace />id_tercerizadora_combo"
                        name="<portlet:namespace />id_tercerizadora_combo">

                    <option value=""
                            <%= WebKeysCompras.isEmpty(
                                    idTercerizadoraFiltro
                            ) ? "selected" : "" %>>
                        Todas
                    </option>

                    <%
                    for (int i = 0; i < tercerizadoras.size(); i++) {
                        TercerizadoraServicio tercerizadora =
                                tercerizadoras.get(i);

                        String idTercerizadora =
                                tercerizadora != null
                                        ? tercerizadora.getId_tercerizadora()
                                        : "";

                        String descripcionTercerizadora =
                                tercerizadora != null
                                        ? tercerizadora.getDescripcion()
                                        : "";

                        if (WebKeysCompras.isEmpty(idTercerizadora)) {
                            continue;
                        }
                    %>
                        <option value="<%= HtmlUtil.escape(idTercerizadora) %>"
                                <%= idTercerizadora.equalsIgnoreCase(
                                        idTercerizadoraFiltro
                                ) ? "selected" : "" %>>
                            <%= HtmlUtil.escape(descripcionTercerizadora) %>
                        </option>
                    <%
                    }
                    %>
                </select>

                <input id="<portlet:namespace />id_tercerizadora_filtro"
                       name="<portlet:namespace />id_tercerizadora"
                       type="hidden"
                       value="<%= HtmlUtil.escape(
                               idTercerizadoraFiltro
                       ) %>" />
            </td>

            <td>
                <label>Surge:</label>
            </td>

            <td>
                <select id="<portlet:namespace />surge"
                        name="<portlet:namespace />surge">

                    <option value=""
                            <%= "".equals(surgeFiltro)
                                    ? "selected"
                                    : "" %>>
                        Todos
                    </option>

                    <option value="true"
                            <%= "true".equals(surgeFiltro)
                                    ? "selected"
                                    : "" %>>
                        Sí
                    </option>

                    <option value="false"
                            <%= "false".equals(surgeFiltro)
                                    ? "selected"
                                    : "" %>>
                        No
                    </option>
                </select>
            </td>

            <td colspan="2"></td>
        </tr>

        <tr class="compras-filtro-acciones">
            <td colspan="1">
                <input id="<portlet:namespace />buscar"
                       value="<liferay-ui:message key='buscar' />"
                       title="<liferay-ui:message key='buscar' />"
                       class="compras-filtro-boton-buscar"
                       type="button" />

                <input type="button"
                       value="Limpiar"
                       onClick="<portlet:namespace />limpiarTodosCamposFiltro();" />
            </td>

            <td colspan="5">
                <c:if test="<%= showABMButtons %>">
                    <input type="button"
                           value="Nuevo requerimiento"
                           onClick="<portlet:namespace />altaRequerimiento();" />
                </c:if>
                <c:if test="<%= !estadoForzadoActivo
                        && ExportarRequerimientosCompraHelper.puedeExportar(user) %>">
                    <input type="button" id="<portlet:namespace />exportar"
                           value="Exportar" disabled="disabled"
                           onClick="<portlet:namespace />exportarRequerimientos();" />
                    <span id="<portlet:namespace />estadoExportacion"
                          role="status" aria-live="polite"></span>
                    <iframe id="<portlet:namespace />descargaRequerimientos"
                            title="Descarga de requerimientos" style="display:none"></iframe>
                </c:if>
            </td>
        </tr>
    </table>
</fieldset>

<fieldset class="block-labels compras-resultados-requerimientos">
    <div align="center"
         id="<portlet:namespace />buscando" style="display:none;">

        <table style="align:center;">
            <tr>
                <td>
                    <liferay-ui:message key="buscando" />
                </td>

                <td align="center">
                    <img alt="<liferay-ui:message key='buscando' />"
                         src="<%= themeDisplay.getPathThemeImages() %>/progress_bar/loading_animation.gif" />
                </td>
            </tr>
        </table>
    </div>

    <div align="center"
         id="<portlet:namespace />busquedaRequerimientosDiv">
        <c:choose>
            <c:when test="<%= renderRequest.getAttribute(WebKeysCompras.ERROR_PARA_ALERT) != null %>">
                <div class="portlet-msg-error"><%= HtmlUtil.escape(
                        (String) renderRequest.getAttribute(WebKeysCompras.ERROR_PARA_ALERT)) %></div>
            </c:when>
            <c:otherwise>
                <liferay-util:include
                        page="/html/portlet/compras/requerimientos/requerimiento_compra_busqueda_resultado.jsp" />
            </c:otherwise>
        </c:choose>
    </div>
</fieldset>

<script type="text/javascript">
    var <portlet:namespace />busquedasPendientesExportacion = 0;
    var <portlet:namespace />tokenExportacion = null;

    function <portlet:namespace />actualizarExportacion(mensaje) {
        jQuery('#<portlet:namespace />estadoExportacion').text(mensaje);
        if (<portlet:namespace />busquedasPendientesExportacion > 0
                || !<portlet:namespace />tokenExportacion) {
            jQuery('#<portlet:namespace />exportar').attr('disabled', 'disabled');
        } else {
            jQuery('#<portlet:namespace />exportar').removeAttr('disabled');
        }
    }

    function <portlet:namespace />exportarRequerimientos() {
        if (<portlet:namespace />busquedasPendientesExportacion > 0
                || !<portlet:namespace />tokenExportacion) {
            return false;
        }
        var url = '<%= themeDisplay.getPathContext() %>/xlsservlet/'
                + '?reporte=COMPRAS_REQUERIMIENTOS&compras_exportacion_token='
                + encodeURIComponent(<portlet:namespace />tokenExportacion);
        jQuery('#<portlet:namespace />descargaRequerimientos').attr('src', url);
        <portlet:namespace />actualizarExportacion('Descarga solicitada.');
        return false;
    }

    function <portlet:namespace />verificarDescargaRequerimientos() {
        var marco = document.getElementById('<portlet:namespace />descargaRequerimientos');
        try {
            var doc = marco.contentDocument || marco.contentWindow.document;
            var mensaje = doc && doc.body ? jQuery(doc.body).text() : '';
            if (jQuery.trim(mensaje) != '') {
                <portlet:namespace />actualizarExportacion(mensaje);
            }
        } catch (e) {
            <portlet:namespace />actualizarExportacion(
                    'No se pudo verificar la descarga. Vuelva a buscar e intente nuevamente.');
        }
    }

    var popupAfill = null;
    var popup = null;

    function <portlet:namespace />trimValue(id) {
        return jQuery.trim(
                jQuery(
                        '#<portlet:namespace />' + id
                ).val()
        );
    }

    function <portlet:namespace />valorCredencialAfiliado() {
        return jQuery(
                '#<portlet:namespace />numero_afi'
        ).val();
    }

    function <portlet:namespace />normalizarTercerizadora(value) {
        if (value == null || value == 'null') {
            return '';
        }

        return jQuery.trim(value).toUpperCase();
    }

    function <portlet:namespace />sincronizarTercerizadoraFiltro() {
        var idTercerizadora =
                <portlet:namespace />normalizarTercerizadora(
                        jQuery(
                                '#<portlet:namespace />id_tercerizadora_combo'
                        ).val()
                );

        jQuery(
                '#<portlet:namespace />id_tercerizadora_combo'
        ).val(idTercerizadora);

        jQuery(
                '#<portlet:namespace />id_tercerizadora_filtro'
        ).val(idTercerizadora);

        return idTercerizadora;
    }

    function <portlet:namespace />desbloquearTercerizadoraFiltro(
            limpiar) {

        jQuery(
                '#<portlet:namespace />id_tercerizadora_combo'
        ).removeAttr('disabled');

        if (limpiar) {
            jQuery(
                    '#<portlet:namespace />id_tercerizadora_combo'
            ).val('');

            jQuery(
                    '#<portlet:namespace />id_tercerizadora_filtro'
            ).val('');
        } else {
            <portlet:namespace />sincronizarTercerizadoraFiltro();
        }
    }

    function <portlet:namespace />sincronizarAfiliadoFiltro() {
        jQuery(
                '#<portlet:namespace />afiliado_cuil_titular'
        ).val(
                <portlet:namespace />trimValue('cuil')
        );

        jQuery(
                '#<portlet:namespace />afiliado_int'
        ).val(
                <portlet:namespace />trimValue('inte')
        );

        jQuery(
                '#<portlet:namespace />afiliado_tipo_doc'
        ).val(
                <portlet:namespace />trimValue('tipoDoc')
        );

        jQuery(
                '#<portlet:namespace />afiliado_nro_doc'
        ).val(
                <portlet:namespace />trimValue('nroDoc')
        );

        jQuery(
                '#<portlet:namespace />afiliado_apellido'
        ).val(
                <portlet:namespace />trimValue('apellido')
        );

        jQuery(
                '#<portlet:namespace />afiliado_nombre'
        ).val(
                <portlet:namespace />trimValue('nombre')
        );

        jQuery(
                '#<portlet:namespace />afiliado_id_seccional'
        ).val(
                <portlet:namespace />trimValue('id_seccional')
        );
    }

    function <portlet:namespace />limpiarCampoSiExiste(id) {
        var campo = jQuery(
                '#<portlet:namespace />' + id
        );

        if (campo.length > 0) {
            campo.val('');
        }
    }

    function <portlet:namespace />normalizarValorFechaAlta(value) {
        if (value == null || value == '-1') {
            return '';
        }

        return jQuery.trim(value);
    }

    function <portlet:namespace />limpiarFechasAltaFiltro() {
        jQuery('#<portlet:namespace />fechaAltaDesdeDia').val('');
        jQuery('#<portlet:namespace />fechaAltaDesdeMes').val('');
        jQuery('#<portlet:namespace />fechaAltaDesdeAnio').val('');
        jQuery('#<portlet:namespace />fechaAltaHastaDia').val('');
        jQuery('#<portlet:namespace />fechaAltaHastaMes').val('');
        jQuery('#<portlet:namespace />fechaAltaHastaAnio').val('');
    }

    function <portlet:namespace />obtenerFechaAltaFiltro(
            prefijo,
            descripcion) {

        var dia =
                <portlet:namespace />normalizarValorFechaAlta(
                        jQuery(
                                '#<portlet:namespace />'
                                + prefijo
                                + 'Dia'
                        ).val()
                );

        var mes =
                <portlet:namespace />normalizarValorFechaAlta(
                        jQuery(
                                '#<portlet:namespace />'
                                + prefijo
                                + 'Mes'
                        ).val()
                );

        var anio =
                <portlet:namespace />normalizarValorFechaAlta(
                        jQuery(
                                '#<portlet:namespace />'
                                + prefijo
                                + 'Anio'
                        ).val()
                );

        var algunoInformado =
                dia != ''
                || mes != ''
                || anio != '';

        if (!algunoInformado) {
            return null;
        }

        if (dia == '' || mes == '' || anio == '') {
            alert(
                    'Debe completar dia, mes y anio de la '
                    + descripcion
                    + '.'
            );

            return false;
        }

        var diaNumero = parseInt(dia, 10);
        var mesNumero = parseInt(mes, 10);
        var anioNumero = parseInt(anio, 10);
        var fecha =
                new Date(
                        anioNumero,
                        mesNumero,
                        diaNumero
                );

        if (fecha.getFullYear() != anioNumero
                || fecha.getMonth() != mesNumero
                || fecha.getDate() != diaNumero) {

            alert(
                    'La '
                    + descripcion
                    + ' no es valida.'
            );

            return false;
        }

        return fecha;
    }

    function <portlet:namespace />validarFechasAltaFiltro() {
        var fechaDesde =
                <portlet:namespace />obtenerFechaAltaFiltro(
                        'fechaAltaDesde',
                        'fecha de alta desde'
                );

        if (fechaDesde === false) {
            return false;
        }

        var fechaHasta =
                <portlet:namespace />obtenerFechaAltaFiltro(
                        'fechaAltaHasta',
                        'fecha de alta hasta'
                );

        if (fechaHasta === false) {
            return false;
        }

        if (fechaDesde != null
                && fechaHasta != null
                && fechaDesde.getTime() > fechaHasta.getTime()) {

            alert(
                    'La fecha de alta desde no puede ser posterior '
                    + 'a la fecha de alta hasta.'
            );

            return false;
        }

        return true;
    }

    function <portlet:namespace />limpiarTodosCamposFiltro() {
        if (typeof <portlet:namespace />limpiarCamposAfiliado
                == 'function') {
            <portlet:namespace />limpiarCamposAfiliado();
        }

        <portlet:namespace />limpiarFechasAltaFiltro();

        <portlet:namespace />limpiarCampoSiExiste(
                'id_requerimiento_compra'
        );
        <portlet:namespace />limpiarCampoSiExiste('id_reclamo_prestacional');

        jQuery(
                '#<portlet:namespace />estado'
        ).val(
                '<%= estadoForzadoActivo
                        ? estadoFiltro
                        : "0" %>'
        );

        jQuery(
                '#<portlet:namespace />sector_id'
        ).val('0');

        jQuery(
                '#<portlet:namespace />surge'
        ).val('');

        jQuery(
                '#<portlet:namespace />id_tercerizadora_combo'
        ).removeAttr('disabled');

        jQuery(
                '#<portlet:namespace />id_tercerizadora_combo'
        ).val('');

        jQuery(
                '#<portlet:namespace />id_tercerizadora_filtro'
        ).val('');

        <portlet:namespace />limpiarCampoSiExiste('cuil');
        <portlet:namespace />limpiarCampoSiExiste('inte');
        <portlet:namespace />limpiarCampoSiExiste('tipoDoc');
        <portlet:namespace />limpiarCampoSiExiste('nroDoc');
        <portlet:namespace />limpiarCampoSiExiste('id_seccional');
        <portlet:namespace />limpiarCampoSiExiste('seccional');
        <portlet:namespace />limpiarCampoSiExiste('apellido');
        <portlet:namespace />limpiarCampoSiExiste('nombre');
        <portlet:namespace />limpiarCampoSiExiste('baja_fecha');
        <portlet:namespace />limpiarCampoSiExiste('fecha_alta_af');
        <portlet:namespace />limpiarCampoSiExiste('numero_afi');
        <portlet:namespace />limpiarCampoSiExiste('nombre_plan');
        <portlet:namespace />limpiarCampoSiExiste('id_plan');
        <portlet:namespace />limpiarCampoSiExiste('id_tercerizadora');
        <portlet:namespace />limpiarCampoSiExiste('afi_tercerizadora');
        <portlet:namespace />limpiarCampoSiExiste('incapacidad_af');
        <portlet:namespace />limpiarCampoSiExiste('secc_seleccionada');
        <portlet:namespace />limpiarCampoSiExiste('tieneAntecedentes');
        <portlet:namespace />limpiarCampoSiExiste('colorAntecedente');
        <portlet:namespace />limpiarCampoSiExiste('codigoAntecedente');
        <portlet:namespace />aplicarAntecedentesAfiliado('0','','');
        <portlet:namespace />limpiarCampoSiExiste('nroSocioPrevencion');
        <portlet:namespace />limpiarCampoSiExiste('nroCredencialPrevencion');

        jQuery(
                '#<portlet:namespace />afiliado_cuil_titular'
        ).val('');

        jQuery(
                '#<portlet:namespace />afiliado_int'
        ).val('');

        jQuery(
                '#<portlet:namespace />afiliado_tipo_doc'
        ).val('');

        jQuery(
                '#<portlet:namespace />afiliado_nro_doc'
        ).val('');

        jQuery(
                '#<portlet:namespace />afiliado_apellido'
        ).val('');

        jQuery(
                '#<portlet:namespace />afiliado_nombre'
        ).val('');

        jQuery(
                '#<portlet:namespace />afiliado_id_seccional'
        ).val('');

        var bajaInput =
                document.getElementById(
                        '<portlet:namespace />baja_fecha'
                );

        if (bajaInput) {
            bajaInput.style.background = 'white';
            bajaInput.style.color = 'black';
        }

        jQuery('#divSeccional').hide();

        <portlet:namespace />sincronizarAfiliadoFiltro();
        <portlet:namespace />sincronizarTercerizadoraFiltro();

        return false;
    }

    function <portlet:namespace />validarFiltroBusqueda() {
        <portlet:namespace />sincronizarAfiliadoFiltro();
        <portlet:namespace />desbloquearTercerizadoraFiltro(false);

        if (!<portlet:namespace />validarFechasAltaFiltro()) {
            return false;
        }

        var cuil = jQuery.trim(
                jQuery(
                        '#<portlet:namespace />afiliado_cuil_titular'
                ).val()
        );

        if (cuil.length > 0
                && cuil.length == 11
                && typeof validarCuil == 'function') {

            if (!validarCuil(
                    cuil,
                    'CUIL titular inválido.'
            )) {
                jQuery(
                        '#<portlet:namespace />cuil'
                ).focus();

                return false;
            }
        }

        return <portlet:namespace />validarIdPositivo('id_requerimiento_compra', 'ID')
                && <portlet:namespace />validarIdPositivo('id_reclamo_prestacional', 'n\u00famero de RP');
    }

    function <portlet:namespace />validarIdPositivo(campo, etiqueta) {
        var valor = <portlet:namespace />trimValue(campo);
        if (valor != '' && (!/^[0-9]+$/.test(valor) || Number(valor) <= 0 || Number(valor) > 2147483647)) {
            alert('El ' + etiqueta + ' debe ser un numero entero positivo dentro del rango permitido.');
            jQuery('#<portlet:namespace />' + campo).focus();
            return false;
        }
        return true;
    }

    function <portlet:namespace />buscarAfiliados() {
        var cuil =
                jQuery('#<portlet:namespace />cuil').val();
        var inte =
                jQuery('#<portlet:namespace />inte').val();
        var tipoDoc =
                jQuery('#<portlet:namespace />tipoDoc').val();
        var nroDoc =
                jQuery('#<portlet:namespace />nroDoc').val();
        var seccional =
                jQuery('#<portlet:namespace />id_seccional').val();
        var apellido =
                jQuery('#<portlet:namespace />apellido').val();
        var nombre =
                jQuery('#<portlet:namespace />nombre').val();
        var entidad =
                jQuery('#<portlet:namespace />entidad').val();
        var numeroAfi =
                jQuery('#<portlet:namespace />numero_afi').val();

        if (!<portlet:namespace />validarBusqueda(
                cuil,
                inte,
                tipoDoc,
                nroDoc,
                seccional,
                apellido,
                nombre,
                entidad,
                numeroAfi
        )) {
            return false;
        }

        if (cuil.length > 0) {
            if (typeof validarCuil == 'function'
                    && !validarCuil(
                            cuil,
                            '<liferay-ui:message key="valida-cuil-mensaje-limpiar"/>'
                    )) {

                jQuery('#<portlet:namespace />cuil').focus();
                return false;
            }
        }

        if (jQuery(
                '#<portlet:namespace />secc_seleccionada'
        ).val() != '1') {

            jQuery('#<portlet:namespace />seccional').val('');
            jQuery('#<portlet:namespace />id_seccional').val('');
        }

        popupAfill = Liferay.Popup({
            title:
                    '<liferay-ui:message key="grupo-filtro-busqueda-afiliado" />',
            modal: true,
            width: 830
        });

        var url =
                '<portlet:renderURL windowState="<%= LiferayWindowState.EXCLUSIVE.toString() %>"/>'
                + '&struts_action=/compras/buscar_afiliados'
                + '&cuil=' + encodeURIComponent(cuil)
                + '&inte=' + encodeURIComponent(inte)
                + '&tipoDoc=' + encodeURIComponent(tipoDoc)
                + '&nroDoc=' + encodeURIComponent(nroDoc)
                + '&seccional=' + encodeURIComponent(seccional)
                + '&nombre=' + encodeURIComponent(nombre)
                + '&apellido=' + encodeURIComponent(apellido)
                + '&entidad=' + encodeURIComponent(entidad)
                + '&numero_afi=' + encodeURIComponent(numeroAfi)
                + '&fecha_referencia=null'
                + '&origen='
                + '&popup=true';

        jQuery(popupAfill).load(url);
        return false;
    }

    function <portlet:namespace />buscarAfiliados_(fechaReferencia) {
        return <portlet:namespace />buscarAfiliados();
    }

    function <portlet:namespace />buscarSeccional() {
        var id_seccional =
                jQuery('#<portlet:namespace />id_seccional').val();
        var seccional =
                jQuery('#<portlet:namespace />seccional').val();

        if (!<portlet:namespace />validaFormSecc(
                id_seccional,
                seccional
        )) {
            return false;
        }

        popup = Liferay.Popup({
            title:
                    '<liferay-ui:message key="busqueda-seccionales" />',
            modal: true,
            width: 420
        });

        var url =
                '<portlet:renderURL windowState="<%= LiferayWindowState.EXCLUSIVE.toString() %>"/>'
                + '&struts_action=/compras/buscar_seccional'
                + '&id_seccional=' + encodeURIComponent(id_seccional)
                + '&seccional=' + encodeURIComponent(seccional)
                + '&prefijo=';

        jQuery(popup).load(url);
        return false;
    }

    function <portlet:namespace />buscarSeccionalOnDiv(e) {
        var evtobj = window.event ? event : e;
        var keyPressed =
                evtobj.keyCode
                        ? evtobj.keyCode
                        : evtobj.charCode;

        if (jQuery(
                '#<portlet:namespace />secc_seleccionada'
        ).val() == '1'
                && keyPressed != 9
                && keyPressed != 16) {

            jQuery('#<portlet:namespace />seccional').val('');
            jQuery('#<portlet:namespace />id_seccional').val('');
            jQuery('#<portlet:namespace />secc_seleccionada').val('');
            jQuery('#<portlet:namespace />btnBuscarSeccional').show();

            <portlet:namespace />sincronizarAfiliadoFiltro();
            return false;
        }

        var id_seccional =
                jQuery('#<portlet:namespace />id_seccional').val();
        var seccional =
                jQuery('#<portlet:namespace />seccional').val();

        if ((seccional.length >= 3
                || id_seccional.length > 2)
                && keyPressed != 9
                && keyPressed != 16) {

            if (id_seccional.length > 2) {
                jQuery('#<portlet:namespace />seccional').val('');
            } else {
                jQuery('#<portlet:namespace />id_seccional').val('');
            }

            var url =
                    '<portlet:renderURL windowState="<%= LiferayWindowState.EXCLUSIVE.toString() %>"/>'
                    + '&struts_action=/compras/buscar_seccional'
                    + '&id_seccional=' + encodeURIComponent(id_seccional)
                    + '&seccional=' + encodeURIComponent(seccional)
                    + '&prefijo=';

            jQuery('#divSeccional').load(url);
            jQuery('#divSeccional').show();
        } else {
            jQuery('#divSeccional').hide('slow');
        }

        return true;
    }

    /*
     * Firma global legacy consumida por el resultado de búsqueda de afiliado.
     * No modificar orden ni cantidad de parámetros.
     */
    function seleccionaCamposAfiliado(
            cuil,
            inte,
            docu_tipo,
            docu_nro,
            nombre,
            apellido,
            id_secc,
            desc_secc,
            ospim,
            uoma,
            amtima,
            bajaFecha,
            nombre_plan,
            id_plan,
            fecha_alta_af,
            incapacidad_af,
            id_tercerizadora,
            afi_tercerizadora,
            reclamoPrestacional,
            nroSocioPrev,
            nroCredenPrev,
            fechaRecepcion,
            tieneAntecedentes,
            colorAntecedente,
            codigoAntecedente) {

        jQuery('#<portlet:namespace />cuil').val(cuil);
        jQuery('#<portlet:namespace />inte').val(inte);
        jQuery('#<portlet:namespace />tipoDoc').val(docu_tipo);
        jQuery('#<portlet:namespace />nroDoc').val(docu_nro);
        jQuery('#<portlet:namespace />id_seccional').val(id_secc);
        jQuery('#<portlet:namespace />seccional').val(desc_secc);
        jQuery('#<portlet:namespace />apellido').val(apellido);
        jQuery('#<portlet:namespace />nombre').val(nombre);
        jQuery('#<portlet:namespace />secc_seleccionada').val('1');

        <portlet:namespace />aplicarAntecedentesAfiliado(tieneAntecedentes,colorAntecedente,codigoAntecedente);
        
        var entidadSeleccionada =
                jQuery('#<portlet:namespace />entidad').val();

        var numeroAfiliado = '';

        if (entidadSeleccionada
                == '<%= WebKeysGlobal.ENTIDADES_UOMA[0] %>') {
            numeroAfiliado = ospim;
        }

        if (entidadSeleccionada
                == '<%= WebKeysGlobal.ENTIDADES_UOMA[2] %>') {
            numeroAfiliado = uoma;
        }

        if (entidadSeleccionada
                == '<%= WebKeysGlobal.ENTIDADES_UOMA[1] %>') {
            numeroAfiliado = amtima;
        }

        if (numeroAfiliado == null
                || numeroAfiliado == 'null') {
            numeroAfiliado = '';
        }

        jQuery('#<portlet:namespace />numero_afi').val(numeroAfiliado);

        if (bajaFecha != null
                && bajaFecha != 'null') {

            jQuery('#<portlet:namespace />baja_fecha').val(bajaFecha);

            var bajaFechaInput =
                    document.getElementById(
                            '<portlet:namespace />baja_fecha'
                    );

            if (bajaFechaInput) {
                if (bajaFecha != '') {
                    bajaFechaInput.style.background = 'red';
                    bajaFechaInput.style.color = 'white';
                } else {
                    bajaFechaInput.style.background = 'white';
                    bajaFechaInput.style.color = 'black';
                }
            }
        }

        jQuery('#<portlet:namespace />fecha_alta_af').val(
                fecha_alta_af != null
                && fecha_alta_af != 'null'
                        ? fecha_alta_af
                        : ''
        );

        if (jQuery('#<portlet:namespace />nombre_plan').length > 0) {
            jQuery('#<portlet:namespace />nombre_plan').val(
                    nombre_plan != null
                    && nombre_plan != 'null'
                            ? nombre_plan
                            : ''
            );
        }

        if (jQuery('#<portlet:namespace />id_plan').length > 0) {
            jQuery('#<portlet:namespace />id_plan').val(
                    id_plan != null
                    && id_plan != 'null'
                            ? id_plan
                            : ''
            );
        }

        if (jQuery('#<portlet:namespace />id_tercerizadora').length > 0) {
            jQuery('#<portlet:namespace />id_tercerizadora').val(
                    id_tercerizadora != null
                    && id_tercerizadora != 'null'
                            ? id_tercerizadora
                            : ''
            );
        }

        if (jQuery('#<portlet:namespace />afi_tercerizadora').length > 0) {
            jQuery('#<portlet:namespace />afi_tercerizadora').val(
                    afi_tercerizadora != null
                    && afi_tercerizadora != 'null'
                            ? afi_tercerizadora
                            : ''
            );
        }

        if (jQuery('#<portlet:namespace />incapacidad_af').length > 0) {
            jQuery('#<portlet:namespace />incapacidad_af').val(
                    incapacidad_af != null
                    && incapacidad_af != 'null'
                            ? incapacidad_af
                            : ''
            );
        }

        if (jQuery('#<portlet:namespace />nroSocioPrevencion').length > 0) {
            jQuery('#<portlet:namespace />nroSocioPrevencion').val(
                    nroSocioPrev != null
                    && nroSocioPrev != 'null'
                            ? nroSocioPrev
                            : ''
            );
        }

        if (jQuery('#<portlet:namespace />nroCredencialPrevencion').length > 0) {
            jQuery('#<portlet:namespace />nroCredencialPrevencion').val(
                    nroCredenPrev != null
                    && nroCredenPrev != 'null'
                            ? nroCredenPrev
                            : ''
            );
        }

        if (jQuery('#<portlet:namespace />tieneAntecedentes').length > 0) {
            jQuery('#<portlet:namespace />tieneAntecedentes').val(
                    tieneAntecedentes == '1'
                            ? '1'
                            : '0'
            );
        }
        
        if (jQuery('#<portlet:namespace />colorAntecedente').length > 0) {
            jQuery('#<portlet:namespace />colorAntecedente').val(
                colorAntecedente != null
                && colorAntecedente != 'null'
                    ? colorAntecedente
                    : ''
            );
        }

        jQuery(
                '#<portlet:namespace />id_tercerizadora_combo'
        ).removeAttr('disabled');

        <portlet:namespace />sincronizarTercerizadoraFiltro();
        <portlet:namespace />sincronizarAfiliadoFiltro();

        if (popupAfill != null) {
            Liferay.Popup.close(popupAfill);
        }
    }

    function <portlet:namespace />buscarRequerimientos(pagina) {
        if (!<portlet:namespace />validarFiltroBusqueda()) {
            return false;
        }

        pagina = parseInt(pagina, 10);
        if (isNaN(pagina) || pagina < 1) {
            pagina = 1;
        }

        var estado =
                '<%= estadoForzadoActivo
                        ? estadoFiltro
                        : "" %>';

        if (estado == '') {
            estado =
                    jQuery('#<portlet:namespace />estado').val();
        }

        var sector_id =
                jQuery('#<portlet:namespace />sector_id').val();

        var idRequerimientoCompra =
                <portlet:namespace />trimValue(
                        'id_requerimiento_compra'
                );

        var fechaAltaDesdeDia =
                <portlet:namespace />normalizarValorFechaAlta(
                        jQuery(
                                '#<portlet:namespace />fechaAltaDesdeDia'
                        ).val()
                );

        var fechaAltaDesdeMes =
                <portlet:namespace />normalizarValorFechaAlta(
                        jQuery(
                                '#<portlet:namespace />fechaAltaDesdeMes'
                        ).val()
                );

        var fechaAltaDesdeAnio =
                <portlet:namespace />normalizarValorFechaAlta(
                        jQuery(
                                '#<portlet:namespace />fechaAltaDesdeAnio'
                        ).val()
                );

        var fechaAltaHastaDia =
                <portlet:namespace />normalizarValorFechaAlta(
                        jQuery(
                                '#<portlet:namespace />fechaAltaHastaDia'
                        ).val()
                );

        var fechaAltaHastaMes =
                <portlet:namespace />normalizarValorFechaAlta(
                        jQuery(
                                '#<portlet:namespace />fechaAltaHastaMes'
                        ).val()
                );

        var fechaAltaHastaAnio =
                <portlet:namespace />normalizarValorFechaAlta(
                        jQuery(
                                '#<portlet:namespace />fechaAltaHastaAnio'
                        ).val()
                );

        var afiliado_cuil_titular =
                jQuery('#<portlet:namespace />afiliado_cuil_titular').val();

        var afiliado_int =
                jQuery('#<portlet:namespace />afiliado_int').val();

        var afiliado_tipo_doc =
                jQuery('#<portlet:namespace />afiliado_tipo_doc').val();

        var afiliado_nro_doc =
                jQuery('#<portlet:namespace />afiliado_nro_doc').val();

        var afiliado_apellido =
                jQuery('#<portlet:namespace />afiliado_apellido').val();

        var afiliado_nombre =
                jQuery('#<portlet:namespace />afiliado_nombre').val();

        var afiliado_id_seccional =
                jQuery('#<portlet:namespace />afiliado_id_seccional').val();

        var id_tercerizadora =
                <portlet:namespace />sincronizarTercerizadoraFiltro();

        var surge =
                jQuery('#<portlet:namespace />surge').val();

        jQuery('#<portlet:namespace />buscando').show();

        var url =
                '<portlet:renderURL windowState="<%= LiferayWindowState.EXCLUSIVE.toString() %>" />'
                + '&struts_action=/compras/buscar_requerimientos'
                + '&<portlet:namespace />tabs1=<%= listadoParaAutorizar ? "para-autorizar" : "requerimientos" %>'
                + '&pagina=' + encodeURIComponent(pagina)
                + '&<portlet:namespace />pagina=' + encodeURIComponent(pagina)
                + '&id_reclamo_prestacional='
                    + encodeURIComponent(<portlet:namespace />trimValue('id_reclamo_prestacional'))
                + '&<portlet:namespace />id_reclamo_prestacional='
                    + encodeURIComponent(<portlet:namespace />trimValue('id_reclamo_prestacional'))
                + '&estado=' + encodeURIComponent(estado)
                + '&sector_id=' + encodeURIComponent(sector_id)
                + '&fechaAltaDesdeDia='
                    + encodeURIComponent(fechaAltaDesdeDia)
                + '&fechaAltaDesdeMes='
                    + encodeURIComponent(fechaAltaDesdeMes)
                + '&fechaAltaDesdeAnio='
                    + encodeURIComponent(fechaAltaDesdeAnio)
                + '&fechaAltaHastaDia='
                    + encodeURIComponent(fechaAltaHastaDia)
                + '&fechaAltaHastaMes='
                    + encodeURIComponent(fechaAltaHastaMes)
                + '&fechaAltaHastaAnio='
                    + encodeURIComponent(fechaAltaHastaAnio)
                + '&afiliado_cuil_titular='
                    + encodeURIComponent(afiliado_cuil_titular)
                + '&afiliado_int='
                    + encodeURIComponent(afiliado_int)
                + '&afiliado_tipo_doc='
                    + encodeURIComponent(afiliado_tipo_doc)
                + '&afiliado_nro_doc='
                    + encodeURIComponent(afiliado_nro_doc)
                + '&afiliado_apellido='
                    + encodeURIComponent(afiliado_apellido)
                + '&afiliado_nombre='
                    + encodeURIComponent(afiliado_nombre)
                + '&afiliado_id_seccional='
                    + encodeURIComponent(afiliado_id_seccional)
                + '&id_tercerizadora='
                    + encodeURIComponent(id_tercerizadora)
                + '&surge=' + encodeURIComponent(surge)
                + '&id_requerimiento_compra='
                    + encodeURIComponent(idRequerimientoCompra)
                + '&<portlet:namespace />id_requerimiento_compra='
                    + encodeURIComponent(idRequerimientoCompra)
                + '&<portlet:namespace />estado='
                    + encodeURIComponent(estado)
                + '&<portlet:namespace />sector_id='
                    + encodeURIComponent(sector_id)
                + '&<portlet:namespace />fechaAltaDesdeDia='
                    + encodeURIComponent(fechaAltaDesdeDia)
                + '&<portlet:namespace />fechaAltaDesdeMes='
                    + encodeURIComponent(fechaAltaDesdeMes)
                + '&<portlet:namespace />fechaAltaDesdeAnio='
                    + encodeURIComponent(fechaAltaDesdeAnio)
                + '&<portlet:namespace />fechaAltaHastaDia='
                    + encodeURIComponent(fechaAltaHastaDia)
                + '&<portlet:namespace />fechaAltaHastaMes='
                    + encodeURIComponent(fechaAltaHastaMes)
                + '&<portlet:namespace />fechaAltaHastaAnio='
                    + encodeURIComponent(fechaAltaHastaAnio)
                + '&<portlet:namespace />afiliado_cuil_titular='
                    + encodeURIComponent(afiliado_cuil_titular)
                + '&<portlet:namespace />afiliado_int='
                    + encodeURIComponent(afiliado_int)
                + '&<portlet:namespace />afiliado_tipo_doc='
                    + encodeURIComponent(afiliado_tipo_doc)
                + '&<portlet:namespace />afiliado_nro_doc='
                    + encodeURIComponent(afiliado_nro_doc)
                + '&<portlet:namespace />afiliado_apellido='
                    + encodeURIComponent(afiliado_apellido)
                + '&<portlet:namespace />afiliado_nombre='
                    + encodeURIComponent(afiliado_nombre)
                + '&<portlet:namespace />afiliado_id_seccional='
                    + encodeURIComponent(afiliado_id_seccional)
                + '&<portlet:namespace />id_tercerizadora='
                    + encodeURIComponent(id_tercerizadora)
                + '&<portlet:namespace />surge='
                    + encodeURIComponent(surge)
                + '&<%= WebKeysCompras.PARAM_COTIZADOS_INCLUYE_RECLAMO_RP %>='
                    + encodeURIComponent(
                            '<%= cotizadosIncluyeReclamoRp
                                    ? "true"
                                    : "false" %>'
                    );

        <portlet:namespace />busquedasPendientesExportacion++;
        <portlet:namespace />actualizarExportacion('');
        jQuery(
                '#<portlet:namespace />busquedaRequerimientosDiv'
        ).load(
                url,
                function(responseText, status) {
                    jQuery('#<portlet:namespace />buscando').hide();
                    <portlet:namespace />busquedasPendientesExportacion--;
                    <portlet:namespace />tokenExportacion =
                            status == 'success' || status == 'notmodified'
                            ? jQuery('#<portlet:namespace />busquedaRequerimientosDiv'
                                    + ' .compras-exportacion-token').val()
                            : null;
                    <portlet:namespace />actualizarExportacion('');
                }
        );

        return false;
    }

    function <portlet:namespace />altaRequerimiento() {
        var url =
                '<portlet:renderURL windowState="<%= WindowState.MAXIMIZED.toString() %>">'
                + '<portlet:param name="struts_action" value="/compras/nuevo_requerimiento" />'
                + '<portlet:param name="modo" value="alta" />'
                + '</portlet:renderURL>';

        window.location.href = url;
    }

    jQuery(function() {
        jQuery('#<portlet:namespace />descargaRequerimientos').bind(
                'load', <portlet:namespace />verificarDescargaRequerimientos);
        jQuery('#<portlet:namespace />buscar').click(function() {
            <portlet:namespace />buscarRequerimientos();
        });

        jQuery(
                '#<portlet:namespace />id_tercerizadora_combo'
        ).change(function() {
            <portlet:namespace />sincronizarTercerizadoraFiltro();
        });

        jQuery(
                '#<portlet:namespace />cuil, '
                + '#<portlet:namespace />inte, '
                + '#<portlet:namespace />tipoDoc, '
                + '#<portlet:namespace />nroDoc, '
                + '#<portlet:namespace />apellido, '
                + '#<portlet:namespace />nombre, '
                + '#<portlet:namespace />id_seccional'
        ).change(function() {
            <portlet:namespace />sincronizarAfiliadoFiltro();
            <portlet:namespace />desbloquearTercerizadoraFiltro(false);
        });

        jQuery(
                '#<portlet:namespace />cuil, '
                + '#<portlet:namespace />inte, '
                + '#<portlet:namespace />tipoDoc, '
                + '#<portlet:namespace />nroDoc, '
                + '#<portlet:namespace />apellido, '
                + '#<portlet:namespace />nombre, '
                + '#<portlet:namespace />id_seccional'
        ).keyup(function() {
            <portlet:namespace />sincronizarAfiliadoFiltro();
            <portlet:namespace />desbloquearTercerizadoraFiltro(false);
        });

        jQuery(
                '#<portlet:namespace />id_requerimiento_compra, '
                + '#<portlet:namespace />id_reclamo_prestacional, '
                + '#<portlet:namespace />cuil, '
                + '#<portlet:namespace />inte, '
                + '#<portlet:namespace />tipoDoc, '
                + '#<portlet:namespace />nroDoc, '
                + '#<portlet:namespace />apellido, '
                + '#<portlet:namespace />nombre'
        ).keypress(function(event) {
            if (event.which == 13) {
                return false;
            }

            return true;
        });

        <portlet:namespace />desbloquearTercerizadoraFiltro(false);
        jQuery('#<portlet:namespace />buscando').hide();
        <portlet:namespace />tokenExportacion =
                jQuery('#<portlet:namespace />busquedaRequerimientosDiv'
                        + ' .compras-exportacion-token').val();
        <portlet:namespace />actualizarExportacion('');
    });
</script>
