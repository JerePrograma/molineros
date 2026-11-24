'use strict';

const assert = require('assert');
const fs = require('fs');
const path = require('path');
const vm = require('vm');

const raiz = path.join(__dirname, '../../ext-web/docroot/html/portlet/compras/requerimientos');
function leer(nombre) {
    return fs.readFileSync(path.join(raiz, nombre), 'latin1');
}

const pagina = leer('requerimiento_compra_orden.jsp');
const seguimiento = leer('partials/requerimiento_compra_orden_seguimiento.jsp');
const script = /<script type="text\/javascript">([\s\S]*?)<\/script>/.exec(seguimiento)[1]
    .replace(/<portlet:namespace \/>/g, 'OC_');

// El enlace debe existir en HTML inicial con independencia de la ejecucion del script.
assert.ok(seguimiento.includes('consultaCompletaURL.setParameter("contabilidad", "1")'));
assert.ok(/<a href="<%= HtmlUtil.escape\(consultaCompletaURL.toString\(\)\) %>">/.test(seguimiento.split('<script')[0]));
assert.ok(seguimiento.includes('contabilidadURL.setWindowState(LiferayWindowState.EXCLUSIVE)'));
assert.ok(seguimiento.includes('contabilidadURL.setParameter("solo_contabilidad", "1")'));
const parcial = 'partials/requerimiento_compra_orden_contabilidad.jsp';
assert.ok(pagina.includes(parcial) && seguimiento.includes(parcial));
assert.ok(pagina.includes('ordenSeguimiento.getIdOrdenCompra() == numeroContable'));
assert.ok(pagina.includes('isConsultaContableDisponible() ? "ok" : "parcial"'));

function nodo(nombre, atributos, contenido) {
    return {
        nombre, atributos: atributos || {}, texto: contenido || '', hijos: [], padre: null,
        get firstChild() { return this.hijos[0]; },
        getAttribute(clave) { return this.atributos[clave]; },
        setAttribute(clave, valor) { this.atributos[clave] = valor; },
        appendChild(hijo) {
            if (hijo.padre) hijo.padre.removeChild(hijo);
            this.hijos.push(hijo);
            hijo.padre = this;
        },
        removeChild(hijo) {
            this.hijos.splice(this.hijos.indexOf(hijo), 1);
            hijo.padre = null;
        }
    };
}

function ejecutar(respuesta) {
    const panel = nodo('div', {'data-orden': '8', 'data-url': '/oc/8/facturas'});
    const mensaje = nodo('span');
    const enlace = nodo('a');
    panel.appendChild(mensaje);
    panel.appendChild(enlace);
    const liquidacion = {value: '', title: '', placeholder: 'Pendiente'};
    const pago = {value: '', title: '', placeholder: 'Pendiente'};
    const elementos = { OC_contabilidadOrdenCompra: panel, OC_segIdLiquidacion: liquidacion, OC_segIdOrdenPago: pago };
    const fila = nodo('table');
    const fragmento = nodo('div', {
        'data-estado': respuesta.estado, 'data-orden': respuesta.orden || '8',
        'data-liquidaciones': respuesta.liquidaciones || '', 'data-pagos': respuesta.pagos || ''
    }, 'Acceso rechazado');
    fragmento.appendChild(fila);
    const document = {
        getElementById: id => elementos[id],
        createElement() {
            const contenedor = nodo('div');
            Object.defineProperty(contenedor, 'innerHTML', {
                set(html) { if (html === 'fragmento') contenedor.appendChild(fragmento); }
            });
            return contenedor;
        }
    };
    function jQuery(elemento) {
        if (typeof elemento === 'function') return elemento();
        return {
            find(selector) {
                const nodos = elemento.hijos.filter(hijo =>
                    selector === '.compras-respuesta-contable' ? hijo === fragmento : hijo.nombre === selector);
                nodos.attr = clave => nodos[0].getAttribute(clave);
                nodos.text = valor => {
                    if (valor === undefined) return nodos[0].texto;
                    nodos[0].texto = valor;
                };
                return nodos;
            }
        };
    }
    let peticiones = 0;
    jQuery.ajax = opciones => {
        peticiones++;
        assert.strictEqual(opciones.url, '/oc/8/facturas');
        assert.strictEqual(panel.getAttribute('aria-busy'), 'true');
        assert.strictEqual(opciones.async, undefined);
        if (respuesta.httpError) opciones.error();
        else opciones.success(respuesta.login ? '<html>Login</html>' : 'fragmento');
    };
    vm.runInNewContext(script, {document, jQuery});
    assert.strictEqual(peticiones, 1);
    assert.strictEqual(panel.getAttribute('aria-busy'), 'false');
    const valido = !respuesta.httpError && !respuesta.login && !respuesta.orden && respuesta.estado !== 'error';
    assert.strictEqual(panel.hijos.includes(fila), valido);
    assert.strictEqual(panel.hijos.includes(enlace), !valido || respuesta.estado === 'parcial');
    assert.strictEqual(liquidacion.value, valido ? respuesta.liquidaciones || '' : '');
    assert.strictEqual(liquidacion.title, liquidacion.value);
    assert.strictEqual(pago.value, valido ? respuesta.pagos || '' : '');
    assert.strictEqual(pago.title, pago.value);
    if (valido) {
        assert.strictEqual(liquidacion.placeholder, respuesta.estado === 'parcial' && !respuesta.liquidaciones ? 'Sin confirmar' : '');
        assert.strictEqual(pago.placeholder, respuesta.estado === 'parcial' && !respuesta.pagos ? 'Sin confirmar' : '');
    } else {
        assert.ok(mensaje.texto.trim().length > 0);
        assert.strictEqual(pago.placeholder, 'Sin confirmar');
    }
}

ejecutar({estado: 'ok', liquidaciones: '31, 32', pagos: '14'});
ejecutar({estado: 'ok'});
ejecutar({estado: 'parcial', liquidaciones: '31, 32'});
ejecutar({estado: 'parcial', pagos: '14'});
ejecutar({estado: 'parcial'});
ejecutar({estado: 'error'});
ejecutar({estado: 'ok', orden: '9'});
ejecutar({login: true});
ejecutar({httpError: true});
console.log('OC: respuesta completa, parcial, rechazo, otra orden, login, error HTTP y acceso sin JS verificados.');

