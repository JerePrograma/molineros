<%--
Responsabilidad:
    Declara en ES5 las reglas de sector, sincronización, validación, guardado y cotización.
Incluido desde:
    requerimiento_compra_scripts_edicion_runtime_componente.jsp
Pantallas o estados de uso:
    Alta, PENDIENTE y ENVIADO A COTIZAR según las capacidades publicadas.
Entradas requeridas:
    Atributos compras.requerimiento.* publicados por el Action/Helper.
Atributos de request consumidos:
    Contexto de edición, afiliado hidratado, tercerizadora y capacidades de estado.
Parámetros consumidos:
    Ninguno directamente; serializa los parámetros legacy al formulario.
IDs o funciones JavaScript expuestos:
    sectorRequiereAfiliado, sincronizarFormularioCompra, guardarCotizacion, guardar.
Efectos secundarios:
    Modifica el DOM y envía el formulario legacy; no ejecuta persistencia directa.
--%>
<%@ page pageEncoding="ISO-8859-1" %>
<%@ include file="/html/portlet/init.jsp" %>
<%@ page import="ar.com.ospim.global.WebKeysGlobal" %>
<%!
private String jsCompra(String value) {
    if (value == null) {
        return "";
    }

    return value
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\"", "\\\"")
            .replace("\r", " ")
            .replace("\n", " ")
            .replace("<", "\\x3C")
            .replace(">", "\\x3E");
}
%>
<%
/*
 * Este componente se compila en un contexto independiente
 * del JSP que publica el modelo de pantalla.
 *
 * No depender de variables locales declaradas por otros partials.
 * Se consumen los atributos compartidos del requerimiento.
 */
boolean modoEditableScriptsCompra =
        Boolean.TRUE.equals(
                request.getAttribute(
                        "compras.requerimiento.modoEditable"
                )
        );

boolean puedeEditarEstructuraScriptsCompra =
        Boolean.TRUE.equals(
                request.getAttribute(
                        "compras.requerimiento.puedeEditarEstructura"
                )
        );

Object idTercerizadoraScriptsCompraAttr =
        request.getAttribute(
                "compras.requerimiento.idTercerizadora"
        );

String idTercerizadoraScriptsCompra =
        idTercerizadoraScriptsCompraAttr != null
                ? String.valueOf(
                        idTercerizadoraScriptsCompraAttr
                )
                : "";
%>
<%
boolean esNuevo = Boolean.TRUE.equals(request.getAttribute("compras.requerimiento.esNuevo"));
String afiliadoCuilVisible = (String) request.getAttribute("compras.requerimiento.afiliadoCuil");
String afiliadoIntVisible = (String) request.getAttribute("compras.requerimiento.afiliadoInt");
String afiliadoTipoDocumento = (String) request.getAttribute("compras.requerimiento.afiliadoTipoDocumento");
String afiliadoNumeroDocumento = (String) request.getAttribute("compras.requerimiento.afiliadoNumeroDocumento");
String afiliadoApellido = (String) request.getAttribute("compras.requerimiento.afiliadoApellido");
String afiliadoNombre = (String) request.getAttribute("compras.requerimiento.afiliadoNombre");
String afiliadoIdSeccional = (String) request.getAttribute("compras.requerimiento.afiliadoIdSeccional");
String afiliadoSeccional = (String) request.getAttribute("compras.requerimiento.afiliadoSeccional");
String afiliadoBajaFecha = (String) request.getAttribute("compras.requerimiento.afiliadoBajaFecha");
String afiliadoFechaAlta = (String) request.getAttribute("compras.requerimiento.afiliadoFechaAlta");
String afiliadoIdTercerizadora = (String) request.getAttribute("compras.requerimiento.afiliadoIdTercerizadora");
String afiliadoIncapacidad = (String) request.getAttribute("compras.requerimiento.afiliadoIncapacidad");
String afiliadoNombrePlan = (String) request.getAttribute("compras.requerimiento.afiliadoNombrePlan");
String afiliadoIdPlan = (String) request.getAttribute("compras.requerimiento.afiliadoIdPlan");
String afiliadoAfiTercerizadora = (String) request.getAttribute("compras.requerimiento.afiliadoTercerizadora");
String afiliadoNumeroAfiliado = (String) request.getAttribute("compras.requerimiento.afiliadoNumero");
String afiliadoNumeroOspim = (String) request.getAttribute("compras.requerimiento.afiliadoNumeroOspim");
String afiliadoNumeroUoma = (String) request.getAttribute("compras.requerimiento.afiliadoNumeroUoma");
String afiliadoNumeroAmtima = (String) request.getAttribute("compras.requerimiento.afiliadoNumeroAmtima");
String afiliadoAntecedentes = (String) request.getAttribute("compras.requerimiento.afiliadoAntecedentes");
%>
<script type="text/javascript">
    var <portlet:namespace />secuenciaGuardadoCompra = 0;

    function <portlet:namespace />sectorRequiereAfiliado() {
        var sectorId = jQuery.trim(jQuery('#<portlet:namespace />sector_id').val());

        if (sectorId != '' && sectorId != '0') {
            if (typeof <portlet:namespace />sectorRequiereAfiliadoMap[sectorId] != 'undefined') {
                return <portlet:namespace />sectorRequiereAfiliadoMap[sectorId] === true;
            }
        }

        var selected = jQuery('#<portlet:namespace />sector_id option:selected');
        var attr = selected.attr('data-requiere-afiliado');

        return attr == 'true' || attr == '1' || attr == 'Sí' || attr == 'S';
    }

    function <portlet:namespace />sectorUsaCodigoPrestacion() {
        var sectorId =
                <portlet:namespace />trimValue(
                        'sector_id'
                );

        if (sectorId == ''
                || sectorId == '0') {

            return false;
        }

        var selected =
                jQuery(
                        '#<portlet:namespace />sector_id option:selected'
                );

        var attr =
                selected.attr(
                        'data-usa-codigo-prestacion'
                );

        return attr == 'true'
                || attr == '1'
                || attr == 'Sí'
                || attr == 'S';
    }

    function <portlet:namespace />actualizarVisibilidadObservaciones(
            limpiarSiSeOculta) {

        var sectorId =
                <portlet:namespace />trimValue(
                        'sector_id'
                );

        var panel =
                jQuery(
                        '#<portlet:namespace />observaciones_panel'
                );

        var observaciones =
                jQuery(
                        '#<portlet:namespace />observaciones'
                );

        var observacionesHidden =
                jQuery(
                        '#<portlet:namespace />observaciones_hidden'
                );

        if (panel.length == 0) {
            return;
        }

        var tieneSector =
                sectorId != ''
                && sectorId != '0';

        var usaCodigoPrestacion =
                tieneSector
                && <portlet:namespace />sectorUsaCodigoPrestacion();

        var mostrarObservaciones =
                tieneSector
                && !usaCodigoPrestacion;

        if (mostrarObservaciones) {
            panel.show();
            return;
        }

        /*
         * Sólo se limpia cuando el usuario cambia de sector.
         *
         * En la carga inicial se oculta, pero se conserva cualquier
         * valor histórico que ya estuviera persistido.
         */
        if (limpiarSiSeOculta) {
            if (observaciones.length > 0) {
                observaciones.val('');
            }

            if (observacionesHidden.length > 0) {
                observacionesHidden.val('');
            }
        }

        panel.hide();
    }

    function <portlet:namespace />sincronizarAfiliadoRequerimiento() {
        jQuery('#<portlet:namespace />afiliado_cuil_titular').val(
                <portlet:namespace />trimValue('cuil')
        );

        jQuery('#<portlet:namespace />afiliado_int').val(
                <portlet:namespace />trimValue('inte')
        );

        var idTerc = '';

        if (jQuery('#<portlet:namespace />id_tercerizadora').length > 0) {
            idTerc = jQuery.trim(jQuery('#<portlet:namespace />id_tercerizadora').val());
        }

        if (idTerc == ''
                && jQuery('#<portlet:namespace />requerimiento_id_tercerizadora').length > 0) {
            idTerc = jQuery.trim(jQuery('#<portlet:namespace />requerimiento_id_tercerizadora').val());
        }

        if (idTerc == ''
                && jQuery('#<portlet:namespace />requerimiento_id_tercerizadora_hidden').length > 0) {
            idTerc = jQuery.trim(jQuery('#<portlet:namespace />requerimiento_id_tercerizadora_hidden').val());
        }

        if (idTerc != ''
                && jQuery('#<portlet:namespace />id_tercerizadora').length > 0
                && jQuery.trim(jQuery('#<portlet:namespace />id_tercerizadora').val()) == '') {
            jQuery('#<portlet:namespace />id_tercerizadora').val(idTerc);
        }

        jQuery('#<portlet:namespace />requerimiento_id_tercerizadora').val(idTerc);
        jQuery('#<portlet:namespace />requerimiento_id_tercerizadora_hidden').val(idTerc);
    }

    function <portlet:namespace />sectorSinAfiliadoForzaCargoOspim() {
        var sectorId = <portlet:namespace />trimValue('sector_id');

        return sectorId != ''
                && sectorId != '0'
                && !<portlet:namespace />sectorRequiereAfiliado()
                && !<portlet:namespace />esSectorSinCotizacionPrestadorCompra();
    }

    function <portlet:namespace />limpiarCargosCompra() {
        jQuery('#<portlet:namespace />cargo_ospim').val('');
        jQuery('#<portlet:namespace />cargo_tercerizadora').val('');

        jQuery('#<portlet:namespace />cargo_ospim_hidden').val('');
        jQuery('#<portlet:namespace />cargo_tercerizadora_hidden').val('');

        <portlet:namespace />actualizarRecuperoPorCargoTercerizadora(null);
    }

    function <portlet:namespace />aplicarReglaCargosPorSector(reiniciarCargosSiRequiereAfiliado) {
        var forzarCargoOspim = <portlet:namespace />sectorSinAfiliadoForzaCargoOspim();
        var cargosPreseleccionados = <portlet:namespace />esSectorSinCotizacionPrestadorCompra();

        if (cargosPreseleccionados) {
            if (reiniciarCargosSiRequiereAfiliado) {
                jQuery('#<portlet:namespace />cargo_ospim').val('100');
                jQuery('#<portlet:namespace />cargo_tercerizadora').val('0');
            }

            if (<%= esNuevo ? "true" : "false" %>
                    && <portlet:namespace />trimValue('surge') == '') {
                jQuery('#<portlet:namespace />surge').val('0');
            }
        }

        if (forzarCargoOspim) {
            jQuery('#<portlet:namespace />cargo_ospim').val('100');
            jQuery('#<portlet:namespace />cargo_tercerizadora').val('0');

            jQuery('#<portlet:namespace />cargo_ospim_hidden').val('100');
            jQuery('#<portlet:namespace />cargo_tercerizadora_hidden').val('0');

            <portlet:namespace />actualizarRecuperoPorCargoTercerizadora(0);

            jQuery('#<portlet:namespace />fila_cargos_compra').hide();
        } else {
            jQuery('#<portlet:namespace />fila_cargos_compra').show();
            jQuery('#<portlet:namespace />fila_cargos_forzados_compra').hide();

            /*
             * Solo limpiar cuando el usuario cambia sector.
             * No limpiar durante el document.ready, porque en edición pisaría valores existentes.
             */
            if (reiniciarCargosSiRequiereAfiliado
                    && !cargosPreseleccionados) {
                <portlet:namespace />limpiarCargosCompra();
            }
        }

        return forzarCargoOspim;
    }

    function <portlet:namespace />sincronizarFormularioCompra() {
        <portlet:namespace />sincronizarAfiliadoRequerimiento();

        var cargoForzadoPorSector =
                <portlet:namespace />aplicarReglaCargosPorSector(false);

        <%
        /*
         * El sector solo se sincroniza desde la UI durante el alta.
         *
         * Una vez creado el requerimiento, sector_id_hidden conserva
         * el ID canónico publicado por servidor y nunca debe ser
         * sobrescrito desde el control visual.
         */
        if (esNuevo) {
        %>
            jQuery('#<portlet:namespace />sector_id_hidden').val(
                    <portlet:namespace />trimValue('sector_id')
            );

            jQuery('#<portlet:namespace />legales_hidden').val(
                    jQuery('#<portlet:namespace />legales').is(':checked')
                            ? 'true'
                            : 'false'
            );
        <%
        }
        %>

        jQuery('#<portlet:namespace />cargo_ospim_hidden').val(
                <portlet:namespace />trimValue('cargo_ospim')
        );

        jQuery('#<portlet:namespace />cargo_tercerizadora_hidden').val(
                <portlet:namespace />trimValue('cargo_tercerizadora')
        );

        var observacionesInput =
                jQuery(
                        '#<portlet:namespace />observaciones'
                );

        if (observacionesInput.length > 0) {
            jQuery(
                    '#<portlet:namespace />observaciones_hidden'
            ).val(
                    observacionesInput.val() || ''
            );
        }

        var observacionInternaInput =
                jQuery(
                        '#<portlet:namespace />observacion_interna'
                );

        if (observacionInternaInput.length > 0) {
            jQuery(
                    '#<portlet:namespace />observacion_interna_hidden'
            ).val(
                    observacionInternaInput.val() || ''
            );
        }

        if (cargoForzadoPorSector) {
            <portlet:namespace />actualizarRecuperoPorCargoTercerizadora(0);
        } else {
            <portlet:namespace />actualizarRecuperoPorCargoTercerizadora();
        }

        <portlet:namespace />actualizarSurgeCompra();
    }

    function <portlet:namespace />cargarAfiliadoInicial() {
        var afiliadoCuilTitular = jQuery('#<portlet:namespace />afiliado_cuil_titular').val();
        var afiliadoInt = jQuery('#<portlet:namespace />afiliado_int').val();
        var idTerc = jQuery('#<portlet:namespace />requerimiento_id_tercerizadora_hidden').val();

        if (afiliadoCuilTitular != '') {
            jQuery('#<portlet:namespace />cuil').val(afiliadoCuilTitular);
        }

        if (afiliadoInt != '') {
            jQuery('#<portlet:namespace />inte').val(afiliadoInt);
        }

        if (idTerc != '') {
            jQuery('#<portlet:namespace />id_tercerizadora').val(idTerc);
            jQuery('#<portlet:namespace />requerimiento_id_tercerizadora').val(idTerc);
        }

        <portlet:namespace />sincronizarAfiliadoRequerimiento();
    }

    function <portlet:namespace />setAfiliadoValue(id, value) {
        var input = jQuery('#<portlet:namespace />' + id);

        if (input.length > 0) {
            input.val(value == null ? '' : value);
        }
    }

    function <portlet:namespace />aplicarColorBajaAfiliadoExistente() {
        var bajaInput = jQuery('#<portlet:namespace />baja_fecha');

        if (bajaInput.length > 0) {
            if (jQuery.trim(bajaInput.val()) != '') {
                bajaInput.css('background', 'red');
                bajaInput.css('color', 'white');
            } else {
                bajaInput.css('background', 'white');
                bajaInput.css('color', 'black');
            }
        }
    }

    function <portlet:namespace />cargarAfiliadoExistenteEnEdicion() {
        if (<%= esNuevo ? "true" : "false" %>) {
            return;
        }

        <portlet:namespace />setAfiliadoValue('cuil', '<%= jsCompra(afiliadoCuilVisible) %>');
        <portlet:namespace />setAfiliadoValue('inte', '<%= jsCompra(afiliadoIntVisible) %>');
        <portlet:namespace />setAfiliadoValue('tipoDoc', '<%= jsCompra(afiliadoTipoDocumento) %>');
        <portlet:namespace />setAfiliadoValue('nroDoc', '<%= jsCompra(afiliadoNumeroDocumento) %>');
        <portlet:namespace />setAfiliadoValue('apellido', '<%= jsCompra(afiliadoApellido) %>');
        <portlet:namespace />setAfiliadoValue('nombre', '<%= jsCompra(afiliadoNombre) %>');
        <portlet:namespace />setAfiliadoValue('id_seccional', '<%= jsCompra(afiliadoIdSeccional) %>');
        <portlet:namespace />setAfiliadoValue('seccional', '<%= jsCompra(afiliadoSeccional) %>');
        <portlet:namespace />setAfiliadoValue('baja_fecha', '<%= jsCompra(afiliadoBajaFecha) %>');
        <portlet:namespace />setAfiliadoValue('fecha_alta_af', '<%= jsCompra(afiliadoFechaAlta) %>');
        <portlet:namespace />setAfiliadoValue(
                'id_tercerizadora',
                '<%= jsCompra(idTercerizadoraScriptsCompra) %>'
        );

        <portlet:namespace />setAfiliadoValue(
                'requerimiento_id_tercerizadora',
                '<%= jsCompra(idTercerizadoraScriptsCompra) %>'
        );

        <portlet:namespace />setAfiliadoValue(
                'requerimiento_id_tercerizadora_hidden',
                '<%= jsCompra(idTercerizadoraScriptsCompra) %>'
        );
        <portlet:namespace />setAfiliadoValue('incapacidad_af', '<%= jsCompra(afiliadoIncapacidad) %>');
        <portlet:namespace />setAfiliadoValue('nombre_plan', '<%= jsCompra(afiliadoNombrePlan) %>');
        <portlet:namespace />setAfiliadoValue('id_plan', '<%= jsCompra(afiliadoIdPlan) %>');
        <portlet:namespace />setAfiliadoValue('afi_tercerizadora', '<%= jsCompra(afiliadoAfiTercerizadora) %>');

        var entidadSeleccionadaInicial = jQuery('#<portlet:namespace />entidad').val();
        var numeroAfiliadoInicial = '<%= jsCompra(afiliadoNumeroAfiliado) %>';

        if (entidadSeleccionadaInicial == '<%= WebKeysGlobal.ENTIDADES_UOMA[0] %>'
                && '<%= jsCompra(afiliadoNumeroOspim) %>' != '') {
            numeroAfiliadoInicial = '<%= jsCompra(afiliadoNumeroOspim) %>';
        }

        if (entidadSeleccionadaInicial == '<%= WebKeysGlobal.ENTIDADES_UOMA[2] %>'
                && '<%= jsCompra(afiliadoNumeroUoma) %>' != '') {
            numeroAfiliadoInicial = '<%= jsCompra(afiliadoNumeroUoma) %>';
        }

        if (entidadSeleccionadaInicial == '<%= WebKeysGlobal.ENTIDADES_UOMA[1] %>'
                && '<%= jsCompra(afiliadoNumeroAmtima) %>' != '') {
            numeroAfiliadoInicial = '<%= jsCompra(afiliadoNumeroAmtima) %>';
        }

        <portlet:namespace />setAfiliadoValue('numero_afi', numeroAfiliadoInicial);

        if ('<%= jsCompra(afiliadoSeccional) %>' != '') {
            <portlet:namespace />setAfiliadoValue('secc_seleccionada', '1');
        }

        if ('<%= jsCompra(afiliadoAntecedentes) %>' == 'Sí') {
            <portlet:namespace />setAfiliadoValue('tieneAntecedentes', '1');
        } else {
            <portlet:namespace />setAfiliadoValue('tieneAntecedentes', '0');
        }

        <portlet:namespace />aplicarColorBajaAfiliadoExistente();

        if (typeof <portlet:namespace />aplicarAntecedentesAfiliado == 'function') {
            <portlet:namespace />aplicarAntecedentesAfiliado(
                    '<%= jsCompra(afiliadoAntecedentes) %>' == 'Sí' ? '1' : '0'
            );
        }

        /*
         * Un requerimiento existente no pasa por
         * seleccionaCamposAfiliado(), por lo tanto su CUD
         * debe consultarse expresamente al hidratar la pantalla.
         */
        <portlet:namespace />actualizarVencimientoCudAfiliado(
                '<%= jsCompra(afiliadoCuilVisible) %>',
                '<%= jsCompra(afiliadoIntVisible) %>',
                '<%= jsCompra(afiliadoIncapacidad) %>'
        );

        /*
         * En edición de un requerimiento existente no se ejecuta
         * seleccionaCamposAfiliado(), por lo tanto también debe
         * inicializarse explícitamente Situación Médica.
         */
        <portlet:namespace />actualizarSituacionMedicaAfiliado(
                '<%= jsCompra(afiliadoCuilVisible) %>',
                '<%= jsCompra(afiliadoIntVisible) %>'
        );

        <portlet:namespace />actualizarVerificacionContactoAfiliado(
                '<%= jsCompra(afiliadoCuilVisible) %>',
                '<%= jsCompra(afiliadoIntVisible) %>'
        );

        <portlet:namespace />sincronizarAfiliadoRequerimiento();
    }

    function <portlet:namespace />mostrarMensajeAfiliadoInicial(mensaje) {
        var panel = jQuery('#<portlet:namespace />afiliadoInicialMensaje');

        if (mensaje == null || jQuery.trim(mensaje) == '') {
            panel.hide();
            panel.text('');
            return;
        }

        panel.text(mensaje);
        panel.show();
    }

    function <portlet:namespace />limpiarAfiliadoRequerimientoSiExiste() {
        if (typeof <portlet:namespace />limpiarCamposAfiliado == 'function') {
            <portlet:namespace />limpiarCamposAfiliado();
        }

        jQuery('#<portlet:namespace />afiliado_cuil_titular').val('');
        jQuery('#<portlet:namespace />afiliado_int').val('');
        jQuery('#<portlet:namespace />id_seccional').val('');
        jQuery('#<portlet:namespace />seccional').val('');
        jQuery('#<portlet:namespace />numero_afi').val('');
        jQuery('#<portlet:namespace />id_tercerizadora').val('');
        jQuery('#<portlet:namespace />requerimiento_id_tercerizadora').val('');
        jQuery('#<portlet:namespace />requerimiento_id_tercerizadora_hidden').val('');
        jQuery('#<portlet:namespace />nombre_plan').val('');
        jQuery('#<portlet:namespace />id_plan').val('');
        jQuery('#<portlet:namespace />afi_tercerizadora').val('');

        <portlet:namespace />actualizarVerificacionContactoAfiliado('', '');

        /*
         * Nunca dejar visible el vencimiento correspondiente
         * al afiliado anterior.
         */
        <portlet:namespace />ocultarVencimientoCudAfiliado();

        <portlet:namespace />ocultarSituacionMedicaAfiliado();

        <portlet:namespace />ocultarItemsHistoricosAfiliado();

        <portlet:namespace />mostrarMensajeAfiliadoInicial('');
    }

    function <portlet:namespace />actualizarVisibilidadAfiliado(limpiarSiNoRequiere) {
        var requiereAfiliado = <portlet:namespace />sectorRequiereAfiliado();

        var tieneAfiliadoExistente =
                !<%= esNuevo ? "true" : "false" %>
                && (
                        jQuery.trim(jQuery('#<portlet:namespace />afiliado_cuil_titular').val()) != ''
                        || jQuery.trim(jQuery('#<portlet:namespace />afiliado_int').val()) != ''
                        || jQuery.trim(jQuery('#<portlet:namespace />cuil').val()) != ''
                        || jQuery.trim(jQuery('#<portlet:namespace />inte').val()) != ''
                );

        if (requiereAfiliado || tieneAfiliadoExistente) {
            jQuery('#<portlet:namespace />afiliado_requerimiento_panel').show();
        } else {
            if (limpiarSiNoRequiere) {
                <portlet:namespace />limpiarAfiliadoRequerimientoSiExiste();
            }

            <portlet:namespace />sincronizarAfiliadoRequerimiento();
            jQuery('#<portlet:namespace />afiliado_requerimiento_panel').hide();
        }
    }

    function <portlet:namespace />cambiarSectorCompra(
            limpiarSiNoRequiere) {

        if (typeof <portlet:namespace />actualizarCotizacionesEmpresaSector == 'function') {
            <portlet:namespace />actualizarCotizacionesEmpresaSector(true);
        }

        <portlet:namespace />actualizarVisibilidadAfiliado(
                limpiarSiNoRequiere
        );

        <portlet:namespace />actualizarVisibilidadObservaciones(
                true
        );

        /*
         * Si el usuario cambia hacia un sector que requiere afiliado,
         * se limpian los cargos para evitar arrastrar el 100/0 forzado.
         */
        <portlet:namespace />aplicarReglaCargosPorSector(
                true
        );

        <portlet:namespace />sincronizarFormularioCompra();

        if (typeof window[
                '<portlet:namespace />actualizarTiposPrestacionDetalle'
        ] == 'function') {

            window[
                    '<portlet:namespace />actualizarTiposPrestacionDetalle'
            ]('', false);
        }

        if (typeof window[
                '<portlet:namespace />actualizarTipoNomencladorDetallePorSector'
        ] == 'function') {

            window[
                    '<portlet:namespace />actualizarTipoNomencladorDetallePorSector'
            ](
                    true
            );
        }

        if (typeof window[
                '<portlet:namespace />filtrarArticulosPorSector'
        ] == 'function') {

            window[
                    '<portlet:namespace />filtrarArticulosPorSector'
            ](true);
        }

        <portlet:namespace />consultarItemsHistoricosAfiliado(
                <portlet:namespace />trimValue(
                        'cuil'
                ),
                <portlet:namespace />trimValue(
                        'inte'
                )
        );
    }

    function <portlet:namespace />parsePorcentaje(id, label) {
        var value = <portlet:namespace />trimValue(id);

        if (value == '') {
            value = '0';
            jQuery('#<portlet:namespace />' + id).val('0');
        }

        if (!/^[0-9]+$/.test(value)) {
            alert(label + ': debe ser un número entero entre 0 y 100. Valor recibido: "' + value + '".');
            jQuery('#<portlet:namespace />' + id).focus();
            return null;
        }

        var parsed = parseInt(value, 10);

        if (parsed < 0 || parsed > 100) {
            alert(label + ': debe estar entre 0 y 100. Valor recibido: ' + parsed + '.');
            jQuery('#<portlet:namespace />' + id).focus();
            return null;
        }

        return parsed;
    }

    function <portlet:namespace />comprobarAdjuntosGuardadoCompra(form, terminar) {
        function obtenerArchivos() {
            var seleccion = [];
            for (var i = 0; i < form.elements.length; i++) {
                var campo = form.elements[i];
                if (campo.type == 'file' && !campo.disabled && campo.files) {
                    for (var j = 0; j < campo.files.length; j++) {
                        seleccion.push({ campo: campo, archivo: campo.files[j] });
                    }
                }
            }
            return seleccion;
        }

        var archivos = obtenerArchivos();
        var indice = 0;
        function leerSiguiente() {
            if (indice == archivos.length) {
                var actuales = obtenerArchivos();
                var i = 0;
                while (i < archivos.length && actuales[i]
                        && actuales[i].campo === archivos[i].campo
                        && actuales[i].archivo === archivos[i].archivo) {
                    i++;
                }
                if (i != archivos.length || actuales.length != archivos.length) {
                    terminar('Los adjuntos cambiaron. Revise los archivos y vuelva a guardar.');
                    return;
                }
                terminar('');
                return;
            }

            var archivo = archivos[indice++].archivo;
            if (archivo.size === 0) {
                terminar('El archivo "' + archivo.name + '" est\u00e1 vac\u00edo. Seleccione otro archivo.');
                return;
            }
            if (!window.FileReader || !window.FileReader.prototype.readAsArrayBuffer) {
                leerSiguiente();
                return;
            }

            var mensaje = 'No se pudo leer "' + archivo.name + '". Vuelva a seleccionar el archivo.';
            try {
                var lector = new window.FileReader();
                lector.onloadend = function() {
                    lector.onloadend = null;
                    if (lector.result === null) {
                        terminar(mensaje);
                    } else {
                        leerSiguiente();
                    }
                };
                lector.readAsArrayBuffer(archivo.slice ? archivo.slice(0, 1) : archivo);
            } catch (e) {
                terminar(mensaje);
            }
        }
        leerSiguiente();
    }

    /*
     * Control interno del formulario.
     *
     * El usuario no administra este dato ni necesita conocer
     * su implementación. Ante una falla sólo se informa que
     * el guardado no pudo prepararse.
     */
    function <portlet:namespace />validarTokenGuardadoCompra() {
        var tokenInput =
                document.getElementById(
                        '<portlet:namespace />compras_save_token'
                );

        if (!tokenInput
                || tokenInput.value == null
                || jQuery.trim(tokenInput.value) == ''
                || jQuery.trim(tokenInput.value) == 'null') {

            alert(
                'No se pudo preparar el guardado. ' +
                'Actualice la pantalla e intente nuevamente.'
            );

            return false;
        }

        return true;
    }

    <c:if test="<%= modoEditableScriptsCompra
        && puedeEditarEstructuraScriptsCompra %>">
        function <portlet:namespace />ordenMedicaDosDigitos(valor) {
            valor = parseInt(valor, 10);

            return valor < 10
                    ? '0' + valor
                    : String(valor);
        }

        function <portlet:namespace />validarOrdenMedicaAlta(form) {
            <portlet:namespace />actualizarContratoFilasOrdenMedica();

            var filas = jQuery(
                    '#<portlet:namespace />ordenes_medicas_body '
                            + 'tr.orden-medica-activa'
            );

            var fechaHidden = document.getElementById(
                    '<portlet:namespace />fecha_orden_medica_hidden'
            );

            if (!form || filas.length == 0 || !fechaHidden) {
                alert('No se pudieron preparar los adjuntos para el envío.');
                return false;
            }

            var valido = true;

            filas.each(function(index) {
                if (!valido) {
                    return;
                }

                var fila = jQuery(this);

                var archivo =
                        fila.find(
                                'input.orden-medica-archivo'
                        ).get(0);

                /*
                 * Este hidden continúa siendo el valor que se envía
                 * al backend en formato AAAA-MM-DD.
                 */
                var fechaValorInput =
                        fila.find(
                                'input.orden-medica-fecha-valor'
                        ).get(0);

                /*
                 * La fecha visible ya no es un input de texto ni un
                 * calendario JavaScript propio.
                 *
                 * Se toma de Día / Mes / Año.
                 *
                 * Mes conserva la semántica de Calendar.MONTH:
                 * enero = 0, diciembre = 11.
                 */
                var fechaDia =
                        fila.find(
                                'select.orden-medica-fecha-dia'
                        ).get(0);

                var fechaMes =
                        fila.find(
                                'select.orden-medica-fecha-mes'
                        ).get(0);

                var fechaAnio =
                        fila.find(
                                'select.orden-medica-fecha-anio'
                        ).get(0);

                var numeroOrden = index + 1;

                if (!archivo
                        || jQuery.trim(
                                archivo.value || ''
                        ) == '') {

                    alert(
                            'Adjunto '
                                    + numeroOrden
                                    + ': debe seleccionar un archivo JPG, JPEG, PNG o PDF.'
                    );

                    if (archivo) {
                        archivo.focus();
                    }

                    valido = false;
                    return;
                }

                var nombreArchivo =
                        (archivo.value || '')
                                .replace(
                                        /^.*[\\\/]/,
                                        ''
                                );

                if (!/\.(jpe?g|png|pdf)$/i.test(nombreArchivo)) {
                    alert(
                            'Adjunto '
                                    + numeroOrden
                                    + ': sólo se permiten archivos JPG, JPEG, PNG o PDF.'
                    );

                    archivo.focus();

                    valido = false;
                    return;
                }

                if (!<portlet:namespace />validarTamanoOrdenMedica(archivo)) {
                    valido = false;
                    return;
                }

                if (!fechaDia
                        || !fechaMes
                        || !fechaAnio
                        || !fechaValorInput) {

                    alert(
                            'No se pudo preparar la fecha del adjunto '
                                    + numeroOrden
                                    + '.'
                    );

                    valido = false;
                    return;
                }

                var dia =
                        parseInt(
                                fechaDia.value,
                                10
                        );

                var mes =
                        parseInt(
                                fechaMes.value,
                                10
                        );

                var anio =
                        parseInt(
                                fechaAnio.value,
                                10
                        );

                /*
                 * Los controles nullable utilizan una opción vacía.
                 */
                if (isNaN(dia)
                        || isNaN(mes)
                        || isNaN(anio)
                        || dia < 1
                        || mes < 0
                        || anio < 1) {

                    alert(
                            'Fecha del adjunto '
                                    + numeroOrden
                                    + ': debe informar día, mes y año.'
                    );

                    fechaDia.focus();

                    valido = false;
                    return;
                }

                var fechaControl =
                        new Date(
                                anio,
                                mes,
                                dia
                        );

                /*
                 * Evita fechas como 31/02.
                 */
                if (fechaControl.getFullYear() != anio
                        || fechaControl.getMonth() != mes
                        || fechaControl.getDate() != dia) {

                    alert(
                            'Fecha del adjunto '
                                    + numeroOrden
                                    + ': la fecha informada no existe.'
                    );

                    fechaDia.focus();

                    valido = false;
                    return;
                }

                if (fechaControl > new Date()) {
                    alert(
                            'Fecha del adjunto '
                                    + numeroOrden
                                    + ': no puede ser posterior al día de hoy.'
                    );
                    fechaDia.focus();
                    valido = false;
                    return;
                }

                /*
                 * El backend conserva su contrato AAAA-MM-DD.
                 *
                 * El +1 es obligatorio porque el selector de mes
                 * utiliza enero=0.
                 */
                var fechaISO =
                        String(anio)
                                + '-'
                                + <portlet:namespace />ordenMedicaDosDigitos(
                                        mes + 1
                                )
                                + '-'
                                + <portlet:namespace />ordenMedicaDosDigitos(
                                        dia
                                );

                fechaValorInput.value =
                        fechaISO;

                /*
                 * Compatibilidad con el parámetro histórico correspondiente
                 * a la primera Orden médica.
                 */
                if (index == 0) {
                    fechaHidden.value =
                            fechaISO;
                }
            });

            if (!valido) {
                return false;
            }

            var cantidad = document.getElementById(
                    '<portlet:namespace />orden_medica_count'
            );

            if (!cantidad) {
                alert(
                        'No se pudo preparar la cantidad de adjuntos para el envío.'
                );

                return false;
            }

            cantidad.value =
                    filas.length;

            return true;
        }

        function <portlet:namespace />hayCargaOrdenMedicaInformadaPantalla() {

            <portlet:namespace />actualizarContratoFilasOrdenMedica();

            var filas =
                    jQuery(
                            '#<portlet:namespace />ordenes_medicas_body '
                                    + 'tr.orden-medica-activa'
                    );

            var informada =
                    false;

            filas.each(function() {

                if (informada) {
                    return;
                }

                var fila =
                        jQuery(this);

                var archivo =
                        fila.find(
                                'input.orden-medica-archivo'
                        ).get(0);

                var fechaValor =
                        fila.find(
                                'input.orden-medica-fecha-valor'
                        ).get(0);

                var fechaDia =
                        fila.find(
                                'select.orden-medica-fecha-dia'
                        ).get(0);

                var fechaMes =
                        fila.find(
                                'select.orden-medica-fecha-mes'
                        ).get(0);

                var fechaAnio =
                        fila.find(
                                'select.orden-medica-fecha-anio'
                        ).get(0);

                var archivoInformado =
                        archivo
                        && jQuery.trim(
                                archivo.value || ''
                        ) != '';

                var fechaInformada =
                        fechaValor
                        && jQuery.trim(
                                fechaValor.value || ''
                        ) != '';

                var diaInformado =
                        fechaDia
                        && jQuery.trim(
                                fechaDia.value || ''
                        ) != '';

                var mesInformado =
                        fechaMes
                        && jQuery.trim(
                                fechaMes.value || ''
                        ) != '';

                var anioInformado =
                        fechaAnio
                        && jQuery.trim(
                                fechaAnio.value || ''
                        ) != '';

                if (archivoInformado
                        || fechaInformada
                        || diaInformado
                        || mesInformado
                        || anioInformado) {

                    informada =
                            true;
                }
            });

            return informada;
        }

        function <portlet:namespace />incorporarOrdenesMedicas(form) {
            <portlet:namespace />actualizarContratoFilasOrdenMedica();

            var filas = jQuery(
                    '#<portlet:namespace />ordenes_medicas_body '
                            + 'tr.orden-medica-activa'
            );

            var cantidad = document.getElementById(
                    '<portlet:namespace />orden_medica_count'
            );

            if (!form || filas.length == 0 || !cantidad) {
                return null;
            }

            var contextos = [];
            var valido = true;

            function incorporarNodo(nodo) {
                if (!nodo || !nodo.parentNode) {
                    valido = false;
                    return;
                }

                contextos.push({
                    nodo: nodo,
                    padre: nodo.parentNode,
                    siguiente: nodo.nextSibling
                });

                try {
                    form.appendChild(nodo);
                } catch (e) {
                    valido = false;
                }
            }

            filas.each(function() {
                if (!valido) {
                    return;
                }

                var fila = jQuery(this);

                incorporarNodo(
                        fila.find('input.orden-medica-archivo').get(0)
                );

                incorporarNodo(
                        fila.find('input.orden-medica-fecha-valor').get(0)
                );
            });

            if (valido) {
                incorporarNodo(cantidad);
            }

            if (!valido) {
                <portlet:namespace />restaurarOrdenesMedicas(
                        contextos
                );

                return null;
            }

            return contextos;
        }

        function <portlet:namespace />restaurarOrdenesMedicas(contextos) {
            if (!contextos) {
                return;
            }

            for (var i = contextos.length - 1; i >= 0; i--) {
                var contexto = contextos[i];

                if (!contexto
                        || !contexto.nodo
                        || !contexto.padre) {

                    continue;
                }

                if (contexto.siguiente
                        && contexto.siguiente.parentNode == contexto.padre) {

                    contexto.padre.insertBefore(
                            contexto.nodo,
                            contexto.siguiente
                    );
                } else {
                    contexto.padre.appendChild(
                            contexto.nodo
                    );
                }
            }
        }
    </c:if>

    function <portlet:namespace />obtenerSerializadorDetallesCompra() {
        if (typeof <portlet:namespace />serializarDetallesCompras == 'function') {
            return <portlet:namespace />serializarDetallesCompras;
        }

        if (typeof window['<portlet:namespace />serializarDetallesCompras'] == 'function') {
            return window['<portlet:namespace />serializarDetallesCompras'];
        }

        return null;
    }

    function <portlet:namespace />guardarCotizacion() {
        if (<portlet:namespace />guardandoCompra || <portlet:namespace />enviandoOperacionCompra || <portlet:namespace />operacionCompraIncierta) {
            return false;
        }

        var selector = jQuery('#<portlet:namespace />id_prestador_adjudicado');
        var vigente = selector.attr('data-vigente');
        if (vigente && vigente != '0' && selector.val() && selector.val() != vigente &&
                !confirm('Cambiar el prestador adjudicado de ' + selector.attr('data-nombre-vigente') +
                        ' a ' + jQuery.trim(selector.find('option:selected').text()) + '?')) {
            return false;
        }
        <portlet:namespace />setGuardandoCompraActivo(true);

        var form =
                document.getElementById(
                        '<portlet:namespace />fmCompras'
                );

        if (!form) {
            alert(
                    'No se encontró el formulario de Compras.'
            );

            return <portlet:namespace />cancelarGuardadoCompra();
        }

        <portlet:namespace />sincronizarFormularioCompra();

        jQuery(
                '#<portlet:namespace />compras_cmd'
        ).val(
                'saveCotizacion'
        );

        if (!<portlet:namespace />validarTokenGuardadoCompra()) {
            return <portlet:namespace />cancelarGuardadoCompra();
        }

        var serializador =
                <portlet:namespace />obtenerSerializadorDetallesCompra();

        if (serializador == null) {
            alert(
                    'No se encontró la función de '
                            + 'serialización de detalles.'
            );

            return <portlet:namespace />cancelarGuardadoCompra();
        }

        if (!serializador()) {
            return <portlet:namespace />cancelarGuardadoCompra();
        }

        return <portlet:namespace />enviarOperacionCompra(form, {
            boton: document.getElementById('<portlet:namespace />btnGuardarCotizacionCompra'),
            alError: function(reintentoSeguro) {
                if (reintentoSeguro) { <portlet:namespace />cancelarGuardadoCompra(); }
                else { <portlet:namespace />guardandoCompra = false; }
            }
        });
    }

    function <portlet:namespace />guardar() {
        if (<portlet:namespace />guardandoCompra || <portlet:namespace />enviandoOperacionCompra || <portlet:namespace />operacionCompraIncierta) {
            return false;
        }

        <portlet:namespace />setGuardandoCompraActivo(true);

        var form =
                document.getElementById(
                        '<portlet:namespace />fmCompras'
                );

        if (!form) {
            alert(
                    'No se pudo encontrar el formulario principal de Compras. '
                            + 'No se puede guardar el requerimiento.'
            );

            return <portlet:namespace />cancelarGuardadoCompra();
        }

        var cmdInput =
                document.getElementById(
                        '<portlet:namespace />compras_cmd'
                );

        if (cmdInput) {
            cmdInput.value =
                    'saveAll';
        }

        /*
         * Una única validación para guardar y guardar cotización.
         *
         * La existencia del token es un detalle interno y no se
         * expone al usuario.
         */
        if (!<portlet:namespace />validarTokenGuardadoCompra()) {
            return <portlet:namespace />cancelarGuardadoCompra();
        }

        var incorporarNuevasOrdenesMedicas =
                false;

        <c:if test="<%= modoEditableScriptsCompra
        && puedeEditarEstructuraScriptsCompra %>">

            <% if (esNuevo) { %>

                /*
                 * En el alta el adjunto es obligatorio salvo para los
                 * sectores definidos sin cotización de prestador.
                 */
                incorporarNuevasOrdenesMedicas =
                        !<portlet:namespace />esSectorSinCotizacionPrestadorCompra()
                        || <portlet:namespace />hayCargaOrdenMedicaInformadaPantalla();

            <% } else { %>

                /*
                 * En PENDIENTE la carga adicional es opcional.
                 */
                incorporarNuevasOrdenesMedicas =
                        <portlet:namespace />hayCargaOrdenMedicaInformadaPantalla();

            <% } %>

            if (incorporarNuevasOrdenesMedicas
                    && !<portlet:namespace />validarOrdenMedicaAlta(
                            form
                    )) {

                return <portlet:namespace />cancelarGuardadoCompra();
            }

        </c:if>

        var sectorId =
                <portlet:namespace />trimValue(
                        'sector_id'
                );

        if (sectorId == ''
                || sectorId == '0') {

            alert(
                    'Sector: debe seleccionar un sector.'
            );

            <portlet:namespace />focusSeguroCompra(
                    '#<portlet:namespace />sector_id'
            );

            return <portlet:namespace />cancelarGuardadoCompra();
        }

        if (!<portlet:namespace />validarSurgeCompra()) {
            return <portlet:namespace />cancelarGuardadoCompra();
        }

        var requiereAfiliado =
                <portlet:namespace />sectorRequiereAfiliado();

        if (!requiereAfiliado) {
            <portlet:namespace />limpiarAfiliadoRequerimientoSiExiste();

            <portlet:namespace />aplicarReglaCargosPorSector(
                    false
            );
        }

        var cargoOspim =
                <portlet:namespace />parsePorcentaje(
                        'cargo_ospim',
                        'Cargo OSPIM'
                );

        if (cargoOspim == null) {
            return <portlet:namespace />cancelarGuardadoCompra();
        }

        var cargoTercerizadora =
                <portlet:namespace />parsePorcentaje(
                        'cargo_tercerizadora',
                        'Cargo tercerizadora'
                );

        if (cargoTercerizadora == null) {
            return <portlet:namespace />cancelarGuardadoCompra();
        }

        <portlet:namespace />actualizarRecuperoPorCargoTercerizadora(
                cargoTercerizadora
        );

        if (cargoOspim + cargoTercerizadora != 100) {
            alert(
                    'Cargos: la suma de Cargo OSPIM ('
                            + cargoOspim
                            + ') y Cargo tercerizadora ('
                            + cargoTercerizadora
                            + ') es '
                            + (cargoOspim + cargoTercerizadora)
                            + '. Debe ser exactamente 100.'
            );

            <portlet:namespace />focusSeguroCompra(
                    '#<portlet:namespace />cargo_tercerizadora'
            );

            return <portlet:namespace />cancelarGuardadoCompra();
        }

        if (requiereAfiliado) {
            <portlet:namespace />sincronizarAfiliadoRequerimiento();

            var afiliadoCuilTitular =
                    <portlet:namespace />trimValue(
                            'afiliado_cuil_titular'
                    );

            var afiliadoInt =
                    <portlet:namespace />trimValue(
                            'afiliado_int'
                    );

            if (afiliadoCuilTitular == '') {
                alert(
                        'Afiliado: debe seleccionar un afiliado. '
                                + 'Falta CUIL titular.'
                );

                return <portlet:namespace />cancelarGuardadoCompra();
            }

            if (afiliadoInt == '') {
                alert(
                        'Afiliado: debe seleccionar un afiliado. '
                                + 'Falta integrante.'
                );

                return <portlet:namespace />cancelarGuardadoCompra();
            }
        } else {
            <portlet:namespace />sincronizarAfiliadoRequerimiento();
        }

        <portlet:namespace />actualizarRecuperoPorCargoTercerizadora(
                cargoTercerizadora
        );

        if (requiereAfiliado
                && cargoTercerizadora > 0
                && <portlet:namespace />trimValue(
                        'requerimiento_id_tercerizadora'
                ) == '') {

            alert(
                    'Tercerizadora: debe seleccionar un afiliado '
                            + 'con tercerizadora porque Cargo tercerizadora '
                            + 'es mayor a 0.'
            );

            return <portlet:namespace />cancelarGuardadoCompra();
        }

        <portlet:namespace />sincronizarFormularioCompra();

        var serializadorDetalles =
                null;

        if (typeof <portlet:namespace />serializarDetallesCompras
                == 'function') {

            serializadorDetalles =
                    <portlet:namespace />serializarDetallesCompras;

        } else if (typeof window[
                '<portlet:namespace />serializarDetallesCompras'
        ] == 'function') {

            serializadorDetalles =
                    window[
                            '<portlet:namespace />serializarDetallesCompras'
                    ];
        }

        if (serializadorDetalles == null) {
            alert(
                    'Detalles: no se encontró la función '
                            + '<portlet:namespace />serializarDetallesCompras(). '
                            + 'El JSP embebido no se está renderizando '
                            + 'correctamente o Liferay está usando una '
                            + 'versión vieja compilada.'
            );

            return <portlet:namespace />cancelarGuardadoCompra();
        }

        if (!serializadorDetalles()) {
            return <portlet:namespace />cancelarGuardadoCompra();
        }

        var detalleCountInput =
                jQuery(form).find(
                        'input[name$="detalle_count"]'
                );

        if (detalleCountInput.length == 0) {
            alert(
                    'Detalles: serializarDetallesCompras() se ejecutó, '
                            + 'pero no dejó detalle_count dentro del '
                            + 'formulario principal. Revisar que el JSP '
                            + 'embebido agregue los hidden a '
                            + '#<portlet:namespace />fmCompras.'
            );

            return <portlet:namespace />cancelarGuardadoCompra();
        }

        var detalleCount =
                parseInt(
                        detalleCountInput.val(),
                        10
                );

        if (isNaN(detalleCount)
                || detalleCount <= 0) {

            alert(
                    'Detalles: no hay detalles para guardar. '
                            + 'detalle_count='
                            + detalleCountInput.val()
            );

            return <portlet:namespace />cancelarGuardadoCompra();
        }

        if (typeof <portlet:namespace />validarCotizacionesEmpresaGuardado == 'function'
                && !<portlet:namespace />validarCotizacionesEmpresaGuardado()) {
            return <portlet:namespace />cancelarGuardadoCompra();
        }

        var contextosCotizacionesEmpresa = null;
        var contextosOrdenesMedicas =
                null;

        <c:if test="<%= modoEditableScriptsCompra
        && puedeEditarEstructuraScriptsCompra %>">

            if (incorporarNuevasOrdenesMedicas) {

                contextosOrdenesMedicas =
                        <portlet:namespace />incorporarOrdenesMedicas(
                                form
                        );

                if (!contextosOrdenesMedicas) {

                    alert(
                            'No se pudieron incorporar los '
                                    + 'adjuntos al formulario de envío.'
                    );

                    return <portlet:namespace />cancelarGuardadoCompra();
                }
            }

        </c:if>

        /*
         * Liquidaciones: editar_orden_pago_ospim.jsp, submitFormNotSavePOP.
         * Autorizaciones: view_reclamo.jsp, agregarRevision.
         * Se conserva el POST y se exige la confirmación del servidor.
         * El iframe de este envío ignora su carga inicial about:blank;
         * el plugin Form 2.07 finaliza en el primer load, aun si está vacío.
         */
        if (typeof <portlet:namespace />incorporarCotizacionesEmpresa == 'function') {
            contextosCotizacionesEmpresa = <portlet:namespace />incorporarCotizacionesEmpresa(form);
        }

        var idAntesGuardado =
                jQuery(
                        '#<portlet:namespace />id_requerimiento_compra'
                ).val();

        function restaurarAdjuntosGuardado() {
            if (typeof <portlet:namespace />restaurarCotizacionesEmpresa == 'function') {
                <portlet:namespace />restaurarCotizacionesEmpresa(contextosCotizacionesEmpresa);
            }

            <c:if test="<%= modoEditableScriptsCompra
            && puedeEditarEstructuraScriptsCompra %>">

                <portlet:namespace />restaurarOrdenesMedicas(
                        contextosOrdenesMedicas
                );

            </c:if>
        }

        var opcionesGuardado = {

            complete: function(xhr, status) {

                restaurarAdjuntosGuardado();

                var token =
                        jQuery(
                                '#<portlet:namespace />compras_save_token'
                        );

                var respuesta =
                        jQuery(
                                xhr && xhr.responseXML
                                        ? xhr.responseXML
                                        : []
                        );

                var formularioRespuesta =
                        respuesta.find(
                                '#<portlet:namespace />fmCompras'
                        );

                var idRespuesta =
                        formularioRespuesta.find(
                                '#<portlet:namespace />id_requerimiento_compra'
                        ).val();

                var tokenRespuesta =
                        formularioRespuesta.find(
                                '#<portlet:namespace />compras_save_token'
                        ).val();

                var errorServidor =
                        formularioRespuesta.attr(
                                'data-compras-error'
                        ) == 'true';

                var reintentoSeguro =
                    formularioRespuesta.attr(
                            'data-compras-reintento-seguro'
                    ) == 'true';
                
                var urlEdicion =
                        formularioRespuesta.attr(
                                'data-compras-editar-url'
                        );

                var enlaceEdicion = document.createElement('a');
                enlaceEdicion.href = urlEdicion || '';
                var destinoLocal = urlEdicion && enlaceEdicion.protocol == window.location.protocol
                        && enlaceEdicion.host == window.location.host;
                var esAlta = !(parseInt(idAntesGuardado, 10) > 0);
                var mensajeServidor = '';

                if (status == 'success'
                        && formularioRespuesta.length == 1) {

                    if (formularioRespuesta.attr('data-compras-error') == 'false'
                            && formularioRespuesta.attr(
                                    'data-compras-guardado'
                            ) == 'true'
                            && formularioRespuesta.attr('data-compras-operacion') == 'saveAll'
                            && /^[1-9][0-9]*$/.test(String(idRespuesta))
                            && (esAlta || String(idRespuesta) == String(idAntesGuardado))
                            && destinoLocal) {

                        window.location.href =
                                urlEdicion
                                + '&<portlet:namespace />compras_guardado=true'
                                + '&<portlet:namespace />compras_operacion=saveAll';

                        return;
                    }

                    if (errorServidor) {
                        mensajeServidor = jQuery.trim(
                                formularioRespuesta.attr(
                                        'data-compras-error-mensaje'
                                ) || ''
                        );

                        if (mensajeServidor == '') {
                            mensajeServidor = jQuery.trim(
                                    respuesta.find(
                                            '.portlet-msg-error'
                                    ).eq(0).text()
                            );
                        }

                        if (mensajeServidor == '') {
                            mensajeServidor = 'No se pudo guardar el requerimiento.';
                        }

                        /*
                         * El servidor acaba de renderizar otra pantalla
                         * editable y entregó un token nuevo.
                         *
                         * Sólo se copia sobre el formulario actual cuando
                         * seguimos trabajando sobre el mismo ID. De esta
                         * manera un alta que haya avanzado parcialmente no
                         * vuelve a enviarse accidentalmente como un alta nueva.
                         */
                        if (reintentoSeguro
                                && String(idRespuesta) == String(idAntesGuardado)
                                && tokenRespuesta
                                && jQuery.trim(tokenRespuesta) != ''
                                && jQuery.trim(tokenRespuesta) != 'null'
                                && jQuery.trim(tokenRespuesta) != jQuery.trim(token.val())) {
                            token.val(jQuery.trim(tokenRespuesta));
                            <portlet:namespace />cancelarGuardadoCompra();
                            alert(mensajeServidor);
                            return;
                        }
                    }
                }

                <portlet:namespace />guardandoCompra = false;
                <portlet:namespace />operacionCompraIncierta = true;

                var botonGuardar =
                        document.getElementById(
                                '<portlet:namespace />btnGuardarCompras'
                        );

                if (botonGuardar) {
                    botonGuardar.disabled = true;

                    botonGuardar.setAttribute(
                            'disabled',
                            'disabled'
                    );

                    botonGuardar.value =
                            'Guardar';

                    jQuery(
                            botonGuardar
                    ).removeClass(
                            'compras-btn-guardando'
                    );
                }
                
                /* Sólo una respuesta incierta requiere el aviso de verificación. */
                var aviso = jQuery('#<portlet:namespace />resultado_guardado');

                if (aviso.length == 0) {
                    aviso = jQuery('<div></div>');
                    aviso.attr('id', '<portlet:namespace />resultado_guardado');
                    aviso.insertBefore('#<portlet:namespace />compras_layout');
                }

                aviso
                        .removeClass('portlet-msg-error portlet-msg-info')
                        .addClass(errorServidor ? 'portlet-msg-error' : 'portlet-msg-info')
                        .attr('role', errorServidor ? 'alert' : 'status')
                        .text(mensajeServidor != '' ? mensajeServidor :
                                (esAlta ? 'Guardado sin confirmar. Busque el alta por fecha en Requerimientos.'
                                        : 'Guardado sin confirmar. Consulte el requerimiento ' + idAntesGuardado + '.')
                        )
                        .attr('tabindex', '-1')
                        .show();

                <portlet:namespace />focusSeguroCompra(
                        '#<portlet:namespace />resultado_guardado'
                );
            }
        };

        var nombreIframeGuardado = '<portlet:namespace />iframeGuardadoCompras_'
                + (++<portlet:namespace />secuenciaGuardadoCompra);
        var iframeGuardado = jQuery(
                '<iframe name="' + nombreIframeGuardado + '" '
                        + 'src="about:blank" title="Guardado de compras" '
                        + 'style="display:none;"></iframe>'
        );
        var envioFinalizado = false;
        var timeoutGuardado = null;
        var destinoAnterior = jQuery(form).attr('target');

        function cerrarEnvioGuardado() {
            envioFinalizado = true;
            window.clearTimeout(timeoutGuardado);
            iframeGuardado.unbind('load');
            window.setTimeout(function() { iframeGuardado.remove(); }, 100);
        }

        function finalizarEnvioGuardado(xhr, status) {
            if (envioFinalizado) {
                return;
            }
            cerrarEnvioGuardado();
            opcionesGuardado.complete(xhr, status);
        }

        iframeGuardado.bind('load', function() {
            var documentoRespuesta;
            try {
                documentoRespuesta = this.contentWindow
                        ? this.contentWindow.document : this.contentDocument;
                if (!documentoRespuesta
                        || documentoRespuesta.location.href == 'about:blank') {
                    return;
                }
            } catch (e) {
                finalizarEnvioGuardado(null, 'error');
                return;
            }

            finalizarEnvioGuardado({ responseXML: documentoRespuesta }, 'success');
        });
        <portlet:namespace />comprobarAdjuntosGuardadoCompra(form, function(mensaje) {
            if (!mensaje) {
                timeoutGuardado = window.setTimeout(function() {
                    finalizarEnvioGuardado(null, 'timeout');
                }, 120000);
                iframeGuardado.appendTo('body');
                try {
                    jQuery(form).attr('target', nombreIframeGuardado);
                    form.submit();
                } catch (e) {
                    mensaje = 'No se pudo enviar el requerimiento. Vuelva a guardar.';
                } finally {
                    if (destinoAnterior) {
                        jQuery(form).attr('target', destinoAnterior);
                    } else {
                        jQuery(form).removeAttr('target');
                    }
                }
            }

            if (mensaje) {
                cerrarEnvioGuardado();
                restaurarAdjuntosGuardado();
                <portlet:namespace />cancelarGuardadoCompra();
                alert(mensaje);
            }
        });

        return false;
    }

    jQuery(function() {
        <portlet:namespace />cargarAfiliadoInicial();

        <c:if test="<%= !esNuevo %>">
            <portlet:namespace />cargarAfiliadoExistenteEnEdicion();
        </c:if>

        <portlet:namespace />actualizarVisibilidadAfiliado(
                false
        );

        <portlet:namespace />actualizarVisibilidadObservaciones(
                false
        );

        <portlet:namespace />aplicarReglaCargosPorSector(
                false
        );

        <portlet:namespace />sincronizarFormularioCompra();

        <portlet:namespace />consultarItemsHistoricosAfiliado(
                <portlet:namespace />trimValue(
                        'cuil'
                ),
                <portlet:namespace />trimValue(
                        'inte'
                )
        );

        jQuery(
                '#<portlet:namespace />cargo_ospim, '
                        + '#<portlet:namespace />cargo_tercerizadora'
        ).change(function() {

            <portlet:namespace />sincronizarFormularioCompra();
        });

        jQuery(
                '#<portlet:namespace />cargo_ospim, '
                        + '#<portlet:namespace />cargo_tercerizadora'
        ).keyup(function() {

            <portlet:namespace />sincronizarFormularioCompra();
        });

        <% if (esNuevo) { %>

            jQuery(
                    '#<portlet:namespace />sector_id, '
                            + '#<portlet:namespace />id_sector'
            ).change(function() {

                <portlet:namespace />cambiarSectorCompra(
                        true
                );
            });

        <% } %>

        jQuery(
                '#<portlet:namespace />observaciones, '
                        + '#<portlet:namespace />observacion_interna'
        ).change(function() {

            <portlet:namespace />sincronizarFormularioCompra();
        });

        jQuery(
                '#<portlet:namespace />observaciones, '
                        + '#<portlet:namespace />observacion_interna'
        ).keyup(function() {

            <portlet:namespace />sincronizarFormularioCompra();
        });

        jQuery(
                '#<portlet:namespace />surge'
        ).change(function() {

            <portlet:namespace />actualizarSurgeCompra();
        });

        /*
         * Si CUIL o integrante se modifican manualmente, el CUD
         * visible deja de ser confiable hasta volver a seleccionar
         * un afiliado.
         */
        <% if (esNuevo) { %>

            jQuery(
                    '#<portlet:namespace />cuil, '
                            + '#<portlet:namespace />inte'
            ).change(function() {

                <portlet:namespace />ocultarVencimientoCudAfiliado();

                <portlet:namespace />ocultarSituacionMedicaAfiliado();

                <portlet:namespace />ocultarItemsHistoricosAfiliado();

                <portlet:namespace />sincronizarFormularioCompra();
            });

            jQuery(
                    '#<portlet:namespace />cuil, '
                            + '#<portlet:namespace />inte'
            ).keyup(function() {

                <portlet:namespace />ocultarVencimientoCudAfiliado();

                <portlet:namespace />ocultarSituacionMedicaAfiliado();

                <portlet:namespace />ocultarItemsHistoricosAfiliado();

                <portlet:namespace />sincronizarFormularioCompra();
            });

        <% } %>

        jQuery(
                '#<portlet:namespace />id_tercerizadora'
        ).change(function() {

            <portlet:namespace />sincronizarFormularioCompra();
        });

        jQuery(
                '#<portlet:namespace />id_tercerizadora'
        ).keyup(function() {

            <portlet:namespace />sincronizarFormularioCompra();
        });

        if (typeof window[
                '<portlet:namespace />filtrarArticulosPorSector'
        ] == 'function') {

            window[
                    '<portlet:namespace />filtrarArticulosPorSector'
            ]();
        }

        setTimeout(function() {

            <portlet:namespace />actualizarVisibilidadAfiliado(
                    false
            );

            <portlet:namespace />actualizarVisibilidadObservaciones(
                    false
            );

            <portlet:namespace />aplicarReglaCargosPorSector(
                    false
            );

            <portlet:namespace />sincronizarFormularioCompra();

            if (typeof window[
                    '<portlet:namespace />filtrarArticulosPorSector'
            ] == 'function') {

                window[
                        '<portlet:namespace />filtrarArticulosPorSector'
                ]();
            }
        }, 300);
    });
</script>