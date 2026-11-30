/* Ejecuta el editor del JSP con transporte, DOM y validaciones externas simuladas. */
var assert = require('assert');
var fs = require('fs');
var path = require('path');
var vm = require('vm');

var directorio = path.resolve(__dirname, '../../ext-web/docroot/html/portlet/autorizaciones/reclamos_prestacionales');
function leer(nombre) {
    return fs.readFileSync(path.join(directorio, nombre), 'latin1')
        .replace(/<portlet:namespace\s*\/>/g, 'rp_');
}
function funcion(jsp, nombre) {
    var inicio = jsp.indexOf('function ' + nombre + '(');
    var fin = jsp.indexOf('\n}', inicio);
    assert(inicio >= 0 && fin > inicio, 'Falta funcion del JSP: ' + nombre);
    return jsp.slice(inicio, fin + 2);
}

var editor = leer('datos_edicion_prestacion.jsp');
var vista = leer('view_reclamo.jsp');

function escenario(compras, otrosActivos, acepta) {
    var campos = {
        frecuenciaEdicion: 'MENSUAL', cantidadEdicion: '1', importeEdicion: '0',
        comprobante_tipo_edicion: 'FCP', comprobante_letra_edicion: 'B',
        comprobante_suc_edicion: '00001', comprobante_nro_edicion: '00000028',
        fechaComprobanteDiaEdicion: '19', fechaComprobanteMesEdicion: '10', fechaComprobanteAnioEdicion: '2026',
        cantidadFC_edicion: '1', importeUnitarioFC_edicion: '10', importeFC_edicion: '10',
        cuit_entidad_edicion: '30700000008', sucursal_entidad_edicion: '002', estado: '1', sector: 'FARMACIA',
        fechaPrestacionDiaEdicion: '18', fechaPrestacionMesEdicion: '10', fechaPrestacionAnioEdicion: '2026',
        nom_seleccionado: '1', idRegistro: '2', codigoSeguimiento_filtro_edit: '1234',
        descripcionSeguimiento_filtro_edit: 'Prestacion', observacion_prestacionEdicion: 'Conservar'
    };
    if (compras) campos.nom_seleccionado_edit = '0';
    var e = {campos: campos, avisos: [], mensajes: [], envios: [], cierres: 0, bloqueado: false};
    function jQuery(selector) {
        var campo = selector.replace('#rp_', '');
        return {
            length: Object.prototype.hasOwnProperty.call(campos, campo) ? 1 : 0,
            val: function(valor) {
                if (arguments.length) campos[campo] = valor;
                return campos[campo];
            },
            is: function() { return false; },
            attr: function(nombre) { if (nombre === 'disabled') e.bloqueado = true; },
            removeAttr: function(nombre) { if (nombre === 'disabled') e.bloqueado = false; },
            html: function(contenido) { e.grilla = contenido; },
            hide: function() {},
            show: function() {},
            load: function(url, params) { e.envios.push({url: url, data: params, legacy: true}); }
        };
    }
    jQuery.ajax = function(opciones) { e.envios.push(opciones); };
    var ctx = {
        jQuery: jQuery,
        confirm: function(mensaje) { e.avisos.push(mensaje); return acepta; },
        alert: function(mensaje) { e.mensajes.push(mensaje); },
        rp_urlContextoReclamo: function(url) { return url + '&origen=compras'; },
        rp_referenciaEdicionComprasConfirmada: function() { return true; },
        ValidaDatosReclamoEditar: function() { return true; },
        ValidarDatosObligatorios: function() { throw Error('Se intento guardar durante una edicion pendiente.'); },
        validarExisteComprobante: function() { return true; },
        rp_edicionComprobanteComprasBloqueada: false,
        document: {getElementById: function() { return {}; }},
        rp_limpiarNomencladorAutocompletar: function() {},
        rp_cancelaEdicionPrestacion: function() { e.cierres++; }
    };
    function instalar(jsp, nombre) {
        vm.runInNewContext(funcion(jsp, nombre)
            .replace(/<%=hayOtrasPrestacionesCompras%>/g, String(compras && otrosActivos))
            .replace(/<%=hayOtrasPrestacionesOTR%>/g, String(otrosActivos))
            .replace(/<%=\s*Constants.CMD\s*%>/g, 'cmd')
            .replace(/<portlet:renderURL[\s\S]*?<\/portlet:renderURL>/g, '/editar'), ctx);
    }
    instalar(editor, 'rp_confirmarDatosComprobanteCompras');
    instalar(editor, 'rp_confirmarComprobanteOTR');
    instalar(vista, 'rp_finalizarEdicionPrestacion');
    instalar(vista, 'rp_guardarEdicionComprobanteCompras');
    instalar(vista, 'rp_editarPrestacionSeleccionada');
    instalar(vista, 'rp_saveReclamo');
    e.guardarRP = ctx.rp_saveReclamo;
    e.guardar = function() { ctx.rp_editarPrestacionSeleccionada(0); };
    return e;
}

function verificarEnvioCompras(acepta, nuevoCuit) {
    var e = escenario(true, true, acepta);
    if (nuevoCuit) e.campos.cuit_entidad_edicion = nuevoCuit;
    e.guardar();
    assert.strictEqual(e.avisos.length, 1);
    assert.strictEqual(e.avisos[0],
        '\u00bfDeseas replicar el mismo CUIT, tipo, letra,  sucursal, n\u00famero y fecha de emisi\u00f3n del comprobante a todas las prestaciones activas?\n\n' +
        'Cancelar guarda solo la prestaci\u00f3n editada.');
    assert.strictEqual(e.envios.length, 1);
    var solicitud = e.envios[0];
    assert.strictEqual(solicitud.data.aplicarComprobanteCompras, acepta);
    assert.strictEqual(solicitud.data.aplicarComprobanteOTR, undefined);
    assert.strictEqual(solicitud.data.aplicarNumeroCompras, undefined);
    assert.strictEqual(solicitud.data.aplicarFechaCompras, undefined);
    assert.strictEqual(solicitud.type, 'POST');
    assert.strictEqual(solicitud.url, '/editar&origen=compras');
    assert.strictEqual(solicitud.data.idRegistro, '2');
    assert.strictEqual(solicitud.data.cpbte_tipo, 'FCP');
    assert.strictEqual(solicitud.data.cpbte_letra, 'B');
    assert.strictEqual(solicitud.data.cpbte_sucursal, '00001');
    assert.strictEqual(solicitud.data.cpbte_cuit, e.campos.cuit_entidad_edicion);
    assert.strictEqual(solicitud.data.cpbte_cuit_sucursal, '002');
    assert.strictEqual(solicitud.data.cpbte_nro, '00000028');
    assert.strictEqual(solicitud.data.cpbte_dia, '19');
    assert.strictEqual(solicitud.data.cpbte_mes, '10');
    assert.strictEqual(solicitud.data.cpbte_anio, '2026');
    assert.strictEqual(e.bloqueado, true);
    assert.strictEqual(e.cierres, 0, 'El editor debe esperar la respuesta.');
    return e;
}

function comprobarCamposIntactos(e) {
    assert.strictEqual(e.campos.fechaComprobanteDiaEdicion, '19');
    assert.strictEqual(e.campos.comprobante_nro_edicion, '00000028');
    assert.strictEqual(e.campos.observacion_prestacionEdicion, 'Conservar');
    assert.strictEqual(e.cierres, 0);
}

var aceptado = verificarEnvioCompras(true, '30700000016');
aceptado.guardar();
assert.strictEqual(aceptado.guardarRP(), false);
assert.strictEqual(aceptado.envios.length, 1, 'El doble clic no debe reiterar el POST.');
comprobarCamposIntactos(aceptado);
aceptado.envios[0].success('<table><tr><td>Prestacion</td></tr></table>\n<!--rp_comprobante-2-confirmado-->  \r\n');
assert.strictEqual(aceptado.cierres, 1);
assert.strictEqual(aceptado.bloqueado, false);
assert.strictEqual(aceptado.campos.comprobante_nro_edicion, '');

var soloOrigen = verificarEnvioCompras(false, '30700000016');
soloOrigen.envios[0].success('<!--rp_comprobante-2-confirmado-->');
assert.strictEqual(soloOrigen.cierres, 1);

var rechazado = verificarEnvioCompras(true);
rechazado.envios[0].success('<!--rp_comprobante-2-rechazado-->');
comprobarCamposIntactos(rechazado);
assert.strictEqual(rechazado.bloqueado, false);
assert.strictEqual(rechazado.grilla, '<!--rp_comprobante-2-rechazado-->');

function comprobarIncierto(fallar) {
    var e = verificarEnvioCompras(true);
    fallar(e.envios[0]);
    comprobarCamposIntactos(e);
    assert.strictEqual(e.bloqueado, true);
    assert.strictEqual(e.mensajes.length, 1);
    e.guardar();
    assert.strictEqual(e.guardarRP(), false);
    assert.strictEqual(e.envios.length, 1);
}
comprobarIncierto(function(xhr) { xhr.error(); });
comprobarIncierto(function(xhr) { xhr.success('<div>Sin resultado</div>'); });
comprobarIncierto(function(xhr) { xhr.success(null); });
comprobarIncierto(function(xhr) { xhr.success('<table><tr><td><!--rp_comprobante-2-confirmado--></td></tr></table>'); });
comprobarIncierto(function(xhr) { xhr.success('<!--rp_comprobante-2-rechazado--><!--rp_comprobante-2-confirmado-->'); });
comprobarIncierto(function(xhr) { xhr.success('<!--rp_comprobante-3-confirmado-->'); });

var manual = escenario(false, true, true);
manual.guardar();
assert.strictEqual(manual.envios.length, 1);
assert.strictEqual(manual.envios[0].legacy, true);
assert.strictEqual(manual.envios[0].data.aplicarComprobanteOTR, true);
assert.strictEqual(manual.envios[0].data.aplicarComprobanteCompras, undefined);
assert.strictEqual(manual.avisos.length, 1);

var sola = escenario(true, false, true);
sola.guardar();
assert.strictEqual(sola.avisos.length, 0);
assert.strictEqual(sola.envios.length, 1);
assert.ok(!sola.envios[0].data.aplicarComprobanteCompras);

console.log('OK: confirmacion unica con cambio de CUIT, solo origen, POST, bloqueo, rechazo, resultado incierto, fila unica y OTR manual.');
