/* Ejecuta la comprobacion de adjuntos del JSP con un FileReader simulado. */
'use strict';
var assert = require('assert');
var fs = require('fs');
var path = require('path');
var vm = require('vm');
var ruta = path.join(__dirname, '../../ext-web/docroot/html/portlet/compras/requerimientos/partials/requerimiento_compra_scripts_edicion_guardado_componente.jsp');
var jsp = fs.readFileSync(ruta, 'latin1').replace(/<portlet:namespace \/>/g, 'qa_');
var inicio = jsp.indexOf('function qa_comprobarAdjuntosGuardadoCompra(');
assert.ok(inicio >= 0, 'Guardar debe comprobar los adjuntos antes de iniciar el envio.');
var fin = jsp.indexOf('\n    }', inicio) + '\n    }'.length;

function archivo(nombre, bytes) {
    return { name: nombre, size: bytes, slice: function(desde, hasta) {
        assert.strictEqual(desde, 0);
        assert.strictEqual(hasta, 1);
        return this;
    } };
}

function preparar(grupos, sinLector) {
    var lecturas = [];
    var resultados = [];
    var form = { elements: [] };
    function Lector() {}
    Lector.prototype.readAsArrayBuffer = function(fichero) {
        if (fichero.fallaAlAbrir) { throw new Error('Error sintetico'); }
        lecturas.push({ archivo: fichero, lector: this });
    };
    var c = { window: { FileReader: sinLector ? undefined : Lector } };
    vm.runInNewContext(jsp.slice(inicio, fin), c);
    form.elements = grupos.map(function(grupo) {
        return { form: form, type: 'file', files: grupo };
    });
    return {
        form: form, resultados: resultados, lecturas: lecturas,
        iniciar: function() {
            c.qa_comprobarAdjuntosGuardadoCompra(form, function(error) { resultados.push(error); });
        },
        terminar: function(i, legible) {
            var lector = lecturas[i].lector;
            lector.result = legible ? new ArrayBuffer(1) : null;
            lector.onloadend();
        }
    };
}

var a = archivo('primero.pdf', 100);
var b = archivo('segundo.pdf', 200);
var s = preparar([[a], [], [b]]);
s.iniciar();
assert.deepStrictEqual(s.resultados, []);
assert.strictEqual(s.lecturas.length, 1);
s.terminar(0, true);
assert.deepStrictEqual(s.resultados, []);
assert.strictEqual(s.lecturas[1].archivo, b);
s.terminar(1, true);
assert.deepStrictEqual(s.resultados, ['']);

s = preparar([[a], [b]]);
s.iniciar();
s.terminar(0, true);
s.terminar(1, false);
assert.strictEqual(s.resultados.length, 1);
assert.match(s.resultados[0], /segundo\.pdf/);
assert.match(s.resultados[0], /seleccionar/i);

s = preparar([[archivo('vacio.pdf', 0)]]);
s.iniciar();
assert.strictEqual(s.lecturas.length, 0);
assert.match(s.resultados[0], /vac.o/i);

s = preparar([[a]]);
s.iniciar();
s.form.elements[0].files = [b];
s.terminar(0, true);
assert.match(s.resultados[0], /cambi/i);

s = preparar([[a], [b]]);
s.iniciar();
s.terminar(0, true);
s.form.elements[0].files = [];
s.terminar(1, true);
assert.match(s.resultados[0], /cambi/i);

s = preparar([[a], []]);
s.iniciar();
s.form.elements[1].files = [b];
s.terminar(0, true);
assert.match(s.resultados[0], /cambi/i);

var inaccesible = archivo('inaccesible.pdf', 50);
inaccesible.fallaAlAbrir = true;
s = preparar([[inaccesible]]);
s.iniciar();
assert.match(s.resultados[0], /seleccionar/i);

s = preparar([[], [a]], true);
s.iniciar();
assert.deepStrictEqual(s.resultados, ['']);
s = preparar([[], [b]]);
s.form.elements[1].disabled = true;
s.iniciar();
assert.deepStrictEqual(s.resultados, ['']);
assert.strictEqual(s.lecturas.length, 0);
console.log('OK adjuntos multiples, lectura fallida, archivo vacio, cambio de seleccion y navegador legacy.');
