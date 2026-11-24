/* Ejercita la seleccion real del componente con el DOM y el transporte simulados. */
var assert = require('assert');
var fs = require('fs');
var path = require('path');
var vm = require('vm');
var paginas = path.resolve(__dirname, '../../ext-web/docroot/html/portlet');
function jsp(nombre) { return fs.readFileSync(path.join(paginas, nombre), 'latin1'); }
var componente = jsp('autorizaciones/busqueda_afiliado.jsp');
var funcion = componente.match(/\tfunction seleccionaCamposAfiliado[\s\S]*?\n\t\}/)[0]
        .replace(/<c:if test='[^\n]*_TES_1_[^\n]*>[\s\S]*?<\/c:if>/g, '')
        .replace(/<\/?c:if[^\n]*>/g, '').replace(/<portlet:renderURL[^\n]*?\/>/g, '/portal')
        .replace(/<portlet:namespace\s*\/>/g, 'oc_').replace(/<%=prefijo%>/g, '')
        .replace(/<%=datos_afiliado_struts_action%>/g, 'contacto')
        .replace(/<%=fecha_vto_struts_action%>/g, 'cud').replace(/<%=[\s\S]*?%>/g, 'valor');
var orden = jsp('compras/requerimientos/partials/requerimiento_compra_orden_afiliado.jsp');
var llamada = orden.match(/\n\s+seleccionaCamposAfiliado\([\s\S]*?\);/)[0]
        .replace(/<%=[\s\S]*?%>/g, 'valor');
function abrir(esOrden, tieneControl, cud) {
    var elementos = {};
    var peticiones = [];
    function elemento(id) {
        if (!elementos[id]) elementos[id] = { style:{}, visible:id !== 'oc_divResultadoActualizarOK' };
        return elementos[id];
    }
    if (tieneControl) {
        elemento('oc_divBotonActualizar');
        elemento('oc_divResultadoActualizarOK');
    }
    function seleccionar(selector) {
        var id = selector.substring(1);
        var datos = elemento(id);
        return {
            length: id === 'oc_seccionVerificarDomicilio' && !tieneControl ? 0 : 1,
            val:function(v) { if (arguments.length) datos.value = v; return datos.value; },
            attr:function(k, v) { datos[k] = v; },
            removeAttr:function(k) { delete datos[k]; },
            show:function() { datos.visible = true; },
            hide:function() { datos.visible = false; }
        };
    }
    seleccionar.ajax = function(peticion) { peticiones.push(peticion); };
    seleccionar.parseJSON = JSON.parse;
    var entorno = { jQuery:seleccionar, oc_aplicarAntecedentesAfiliado:function(){},
        document:{getElementById:function(id) {
            return !tieneControl && id === 'oc_seccionVerificarDomicilio' ? null : elemento(id);
        }}
    };
    vm.runInNewContext(funcion, entorno);
    if (esOrden) {
        // incapacidad_af determina la consulta independiente de vencimiento del CUD.
        var args = vm.runInNewContext(llamada.replace('seleccionaCamposAfiliado(', '[').replace(');', ']'));
        args[15] = cud ? '1' : '0';
        entorno.seleccionaCamposAfiliado.apply(null, args);
    } else {
        entorno.seleccionaCamposAfiliado('cuil', '0');
    }
    return {peticiones:peticiones, elementos:elementos};
}
var vista = abrir(true, false, false);
assert.strictEqual(vista.peticiones.length, 0, 'OC sin control de contacto');
vista = abrir(true, false, true);
assert.strictEqual(vista.peticiones.length, 1, 'La OC conserva la consulta de CUD');
assert(vista.peticiones[0].url.indexOf('cud') !== -1);
vista = abrir(true, true, false);
assert.strictEqual(vista.peticiones.length, 1);
var p = vista.peticiones[0];
assert.strictEqual(p.async, true, 'Gestion consulta en segundo plano');
assert.strictEqual(p.dataType, 'json');
assert.strictEqual(vista.elementos.oc_seccionVerificarDomicilio['aria-busy'], 'true');
assert.strictEqual(vista.elementos.oc_divBotonActualizar.visible, true);
assert.strictEqual(vista.elementos.oc_divResultadoActualizarOK.visible, false);
p.success({status:'falla_inesperada'});
p.complete();
assert.strictEqual(vista.elementos.oc_seccionVerificarDomicilio['aria-busy'], undefined);
assert.strictEqual(vista.elementos.oc_divBotonActualizar.visible, true);
assert.strictEqual(vista.elementos.oc_divResultadoActualizarOK.visible, false);
vista = abrir(true, true, false);
p = vista.peticiones[0];
p.success({actualizadomicilio:false, actualizatelefono:false});
assert.strictEqual(vista.elementos.oc_divResultadoActualizarOK.visible, true);
vista = abrir(true, true, false);
p = vista.peticiones[0];
p.success({actualizadomicilio:'true', actualizatelefono:'false'});
assert.strictEqual(vista.elementos.oc_divBotonActualizar.visible, true);
assert.strictEqual(vista.elementos.oc_divResultadoActualizarOK.visible, false);
p.complete();
assert.strictEqual(vista.elementos.oc_seccionVerificarDomicilio['aria-busy'], undefined);
vista = abrir(false, false, false);
assert.strictEqual(vista.peticiones.length, 1, 'Otros callers conservan la peticion');
assert.strictEqual(vista.peticiones[0].async, false);
vista.peticiones[0].success('{"actualizadomicilio":false,"actualizatelefono":false}');
assert.strictEqual(vista.elementos.oc_divResultadoActualizarOK.visible, true);
console.log('OK: OC sin contacto, CUD, Gestion asincrona, respuesta incompleta y caller legacy.');
