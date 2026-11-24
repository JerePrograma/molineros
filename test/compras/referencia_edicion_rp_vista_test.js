/* Prueba las funciones del editor real del RP con el DOM y el preflight simulados. */
var fs = require('fs');
var path = require('path');
var vm = require('vm');
var assert = require('assert');
var base = path.resolve(__dirname, '../../ext-web/docroot/html/portlet/autorizaciones/reclamos_prestacionales');

function leer(archivo) {
    return fs.readFileSync(path.join(base, archivo), 'latin1').replace(/<portlet:namespace \/>/g, 'rp_');
}

function funcion(texto, nombre) {
    var inicio = texto.indexOf('function ' + nombre + '(');
    var fin = texto.indexOf('\n}', inicio);
    assert(inicio >= 0 && fin > inicio, nombre);
    return texto.slice(inicio, fin + 2);
}

var editor = leer('datos_edicion_prestacion.jsp');
var vista = leer('view_reclamo.jsp');
var campos = {};
var popup = {};
var mensajes = [];
var urlValidada;
var respuestaAjax;

function campo(id, valor) {
    campos[id] = {value: valor, defaultValue: valor};
}
function jQuery(selector) {
    if (selector === popup) {
        return {data: function() { return popup.edicion; }};
    }
    var id = selector.replace('#rp_', '');
    var nodo = campos[id];
    return {
        0: nodo,
        length: nodo ? 1 : 0,
        val: function(valor) {
            if (arguments.length && nodo) nodo.value = String(valor);
            return nodo ? nodo.value : undefined;
        }
    };
}
jQuery.ajax = function(opciones) {
    urlValidada = opciones.url;
    if (respuestaAjax !== undefined) opciones.success(opciones.dataType === 'json' ? JSON.parse(respuestaAjax) : respuestaAjax);
};
jQuery.parseJSON = JSON.parse;
var ctx = {
    jQuery: jQuery, popupMD: popup, Liferay: {Popup: {close: function() {}}},
    alert: function(mensaje) { mensajes.push(mensaje); },
    rp_urlContextoReclamo: function(url) { return url + '&origen=compras&nonce=vigente'; }
};
[
    funcion(editor, 'rp_actualizarSeleccionCompras'),
    funcion(editor, 'rp_referenciaEdicionComprasConfirmada'),
    funcion(vista, 'seleccionaCamposNm'),
    funcion(vista, 'rp_limpiarNomencladorAutocompletar'),
    funcion(vista, 'ValidaDatosReclamoEditar')
].forEach(function(fuente) { vm.runInNewContext(fuente, ctx); });

function abrirCompras(codigo, descripcion) {
    campo('nom_seleccionado_edit', '0');
    campo('tipoNomenclador_edit', '0');
    campo('id_prestacion_nomenclador_edit', '0');
    campo('codigoSeguimiento_filtro_edit', codigo);
    campo('descripcionSeguimiento_filtro_edit', descripcion);
    campo('idRegistro', '2');
}
campo('nom_seleccionado', '1');
campo('tipoNomenclador', '6');
campo('codigoSeguimiento_filtro', 'ALTA');
campo('descripcionSeguimiento_filtro', 'Otra fila');

assert(/id="rp_nom_seleccionado_edit" value="0"/.test(editor));
assert(/id="rp_tipoNomenclador_edit" value="0"/.test(editor));
assert(/if \(!esFarmacia && !restringirRecuperableCompras\)[\s\S]*?buscarNomencladorAutocompletar_edit\(\)/.test(editor));
assert(vista.indexOf("data('edicionNomenclador', true)") >= 0);
assert(vista.indexOf("data('edicionNomenclador', false)") >= 0);
var selector = leer('../nomenclador/nomenclador_search_result.jsp');
assert(/seleccionEdicionCompras \? ", " \+ nom.getId_prestacion\(\)/.test(selector));
assert(/finSeleccion = seleccionEdicionCompras \?[^\n]*liq.getId_prestacion\(\)/.test(selector));
assert.strictEqual((selector.match(/\.append\(finSeleccion\)/g) || []).length, 6);
var guardar = funcion(vista, 'rp_editarPrestacionSeleccionada');
assert(guardar.indexOf('rp_referenciaEdicionComprasConfirmada()') >= 0);
assert(guardar.indexOf('else if (!edicionCompras)') >= 0);
assert(guardar.indexOf('params.id_prestacion_nomenclador_edit') >= 0);

['3101780', '1234567', 'ART-2'].forEach(function(codigo) {
    abrirCompras(codigo, 'Texto de origen');
    assert.strictEqual(ctx.rp_referenciaEdicionComprasConfirmada(), true);
    campos.codigoSeguimiento_filtro_edit.value = codigo + 'X';
    assert.strictEqual(ctx.rp_referenciaEdicionComprasConfirmada(), false);
});
abrirCompras('3101780', 'KOATE-DVI');
popup.edicion = true;
ctx.seleccionaCamposNm(8, 'N-12', 'Nueva');
assert.strictEqual(ctx.rp_referenciaEdicionComprasConfirmada(), false);
abrirCompras('1234567', 'Medicamento');
ctx.seleccionaCamposNm(8, 'N-12', 'Nueva', 451);
assert.strictEqual(ctx.rp_referenciaEdicionComprasConfirmada(), true);
assert.strictEqual(campos.nom_seleccionado_edit.value, '1');
assert.strictEqual(campos.tipoNomenclador_edit.value, '8');
assert.strictEqual(campos.id_prestacion_nomenclador_edit.value, '451');
assert.strictEqual(campos.codigoSeguimiento_filtro.value, 'ALTA');
respuestaAjax = '{"codError":"0"}';
assert.strictEqual(ctx.ValidaDatosReclamoEditar(), true);
assert(urlValidada.indexOf('&id_prestacion_nomenclador_edit=451') >= 0);
campos.descripcionSeguimiento_filtro_edit.value = 'Manual';
assert.strictEqual(ctx.rp_referenciaEdicionComprasConfirmada(), false);
ctx.rp_limpiarNomencladorAutocompletar(true);
assert.strictEqual(ctx.rp_referenciaEdicionComprasConfirmada(), false);

abrirCompras('N-12', 'Nueva');
popup.edicion = false;
ctx.seleccionaCamposNm(3, 'A-2', 'Alta');
assert.strictEqual(campos.codigoSeguimiento_filtro_edit.value, 'N-12');
assert.strictEqual(campos.nom_seleccionado_edit.value, '0');
assert.strictEqual(campos.tipoNomenclador.value, '3');

respuestaAjax = '{"codError":"0"}';
assert.strictEqual(ctx.ValidaDatosReclamoEditar(), true);
assert(urlValidada.indexOf('&idRegistro=2') >= 0 && urlValidada.indexOf('&origen=compras') >= 0);
assert(urlValidada.indexOf('&prestacion=N-12') >= 0 && urlValidada.indexOf('&nom_seleccionado_edit=0') >= 0);
respuestaAjax = '{"codError":"8"}';
assert.strictEqual(ctx.ValidaDatosReclamoEditar(), false);
respuestaAjax = undefined;
assert.strictEqual(ctx.ValidaDatosReclamoEditar(), false);
assert(/origen vigente/.test(mensajes.pop()));

delete campos.nom_seleccionado_edit;
delete campos.tipoNomenclador_edit;
ctx.seleccionaCamposNm(7, 'M-1', 'Manual');
assert.strictEqual(campos.nom_seleccionado.value, '1');
assert.strictEqual(campos.codigoSeguimiento_filtro_edit.value, 'M-1');
respuestaAjax = '{"codError":"0"}';
assert.strictEqual(ctx.ValidaDatosReclamoEditar(), true);
assert(urlValidada.indexOf('&origen=compras') < 0);
console.log('OK: referencia conservada, eleccion explicita, limpieza, alta, preflight y RP manual.');
