/* Funciones ES5 reales del JSP. DOM, AJAX y validadores E/F/S simulados. */
var fs = require('fs');
var vm = require('vm');
var assert = require('assert');
var jsp = fs.readFileSync('ext-web/docroot/html/portlet/prestadores/prestador_lugar_atencion.jsp', 'latin1');
function extraer(nombre) {
    var comienzo = jsp.indexOf('function <portlet:namespace />' + nombre + '(');
    assert(comienzo >= 0, nombre);
    var fin = jsp.indexOf('function <portlet:namespace />', comienzo + 10);
    return jsp.slice(comienzo, fin).replace(/<%--[\s\S]*?--%>/g, '')
        .replace(/<portlet:namespace\s*\/>/g, 'p_')
        .replace(/<%=ContactoElectronico.Tipo.([A-Z]+)%>/g, '$1')
        .replace(/<%=\s*LiferayWindowState.EXCLUSIVE.toString\(\)\s*%>/g, 'exclusive');
}
var valores, pedido, errorServidor, avisos, legacy;
var contenedor = {};
function jquery(selector) {
    return {
        val: function(valor) {
            if (arguments.length) valores[selector] = valor;
            return valores[selector] || '';
        },
        load: function(url, callback) { pedido = { url: url, callback: callback }; },
        focus: function() {},
        find: function() { return { length: errorServidor ? 1 : 0 }; }
    };
}
jquery.trim = function(valor) { return valor.replace(/^\s+|\s+$/g, ''); };
var contexto = {
    jQuery: jquery,
    alert: function() { avisos++; },
    p_validarEmail: function() { legacy++; return true; },
    p_validarSitioWeb: function() { legacy++; return true; }
};
vm.createContext(contexto);
vm.runInContext(extraer('agregarLugarAtContactoE') + extraer('validaLugarAtContacto'), contexto);
function iniciar(tipo, contacto) {
    valores = { '#p_tipo_contacto': tipo, '#p_contactoe_descripcion': contacto,
        '#p_contactoe_obs': 'Referencia', '#p_lugarat_factura': 'DIRECTO' };
    pedido = null; errorServidor = false; avisos = 0; legacy = 0;
    contexto.p_agregarLugarAtContactoE.enviando = false;
}
iniciar('COMPRAS', 'compras+oc@example.invalid');
assert.strictEqual(contexto.p_validaLugarAtContacto(), true);
assert.strictEqual(legacy, 0);
contexto.p_agregarLugarAtContactoE();
assert(pedido.url.indexOf('compras%2Boc%40example.invalid') >= 0, 'codifica + y @ en el parametro');
var primero = pedido;
contexto.p_agregarLugarAtContactoE();
assert.strictEqual(pedido, primero, 'bloquea el doble clic mientras espera la respuesta');
assert.strictEqual(valores['#p_contactoe_descripcion'], 'compras+oc@example.invalid', 'conserva durante la solicitud');
errorServidor = true;
pedido.callback.call(contenedor, '', 'success');
assert.strictEqual(valores['#p_contactoe_descripcion'], 'compras+oc@example.invalid', 'conserva ante rechazo funcional');
errorServidor = false;
pedido.callback.call(contenedor, '', 'error');
assert.strictEqual(valores['#p_contactoe_obs'], 'Referencia', 'conserva ante fallo HTTP');
pedido.callback.call(contenedor, '', 'success');
assert.strictEqual(valores['#p_contactoe_descripcion'], '');
assert.strictEqual(valores['#p_contactoe_obs'], '');
iniciar('COMPRAS', 'compras@example.invalid');
contexto.p_agregarLugarAtContactoE();
valores['#p_contactoe_descripcion'] = 'siguiente@example.invalid';
pedido.callback.call(contenedor, '', 'success');
assert.strictEqual(valores['#p_contactoe_descripcion'], 'siguiente@example.invalid', 'no borra entrada posterior');
['', 'sin-correo', 'a@example.invalid;b@example.invalid', '<a@example.invalid>'].forEach(function(contacto) {
    iniciar('COMPRAS', contacto);
    contexto.p_agregarLugarAtContactoE();
    assert.strictEqual(pedido, null);
    assert.strictEqual(valores['#p_contactoe_descripcion'], contacto);
    assert.strictEqual(avisos, 1);
});
['EMAIL', 'FAX', 'SITIOWEB'].forEach(function(tipo) {
    iniciar(tipo, 'dato legacy');
    assert.strictEqual(contexto.p_validaLugarAtContacto(), true);
    assert.strictEqual(legacy, 1, 'conserva el validador de ' + tipo);
});
console.log('OK JavaScript de contactos: C, + codificado, rechazo, red, campos y validadores legacy.');
