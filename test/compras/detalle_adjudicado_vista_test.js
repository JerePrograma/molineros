/* Ejecuta la funcion real de tabla con ramas JSP simuladas, sin navegador. */
var fs = require('fs');
var vm = require('vm');
var assert = require('assert');
var path = require('path');
var repo = path.resolve(__dirname, '../..');
var jsp = fs.readFileSync(path.join(repo, 'ext-web/docroot/html/portlet/compras/requerimientos/partials/requerimiento_compra_detalle_scripts_base_componente.jsp'), 'latin1');
var start = jsp.indexOf('    function <portlet:namespace />renderDetallesCompra()');
var end = jsp.indexOf('    jQuery(function()', start);
assert(start >= 0 && end > start, 'Funcion de tabla localizada');
var render = jsp.substring(start, end).replace(/<portlet:namespace \/>/g, 't_');
render = render.replace(/<%=([\s\S]*?)%>/g, function(all, expr) {
    if (expr.indexOf('detalleColspan') >= 0) return '8';
    if (expr.indexOf('themeDisplay') >= 0) return '/theme';
    if (expr.indexOf('puedeABMDetalle ? "Corregir"') >= 0) return 'Editar';
    return "' + (" + expr.replace(/^\s+|\s+$/g, '') + ") + '";
});
render = render.replace(/<%([\s\S]*?)%>/g, '$1');
function run(adjudicados, editable, eliminar, corregir) {
    var rows = [];
    var originales = [
        {id:'11', tipoItem:'NOMENCLADOR', codigoItem:'A', descripcionItem:'Prestacion A', cantidad:'10', precioUnitario:'100.00', precioTotal:'1000.00', observaciones:''},
        {id:'12', codigoItem:'B', descripcionItem:'Prestacion B', cantidad:'5', precioUnitario:'200.00', precioTotal:'1000.00', observaciones:''}
    ];
    var before = JSON.stringify(originales);
    var context = {
        puedeVerCotizacionDetalle:true, puedeCotizarDetalle:editable, puedeABMDetalle:false,
        puedeEliminarDetalle:!!eliminar, puedeCorregirItemDetalle:!!corregir, mostrarTipoCotizacionDetalle:false,
        requerimientoPersistidoDetalle:true,
        t_detallesCompra:originales, t_detalleAdjudicadoVista:adjudicados,
        t_ofertaAdjudicacion:function(){return null;},
        t_actualizarVisibilidadColumnasDetalleCompra:function(){},
        t_mostrarComparacionAdjudicacion:function(){},
        t_esDetalleMedicamentosFarmaciaCompra:function(){return false;},
        t_detalleEscapeHtml:function(s){return s == null ? '' : String(s);},
        jQuery:function(selector) {
            if (selector === '#t_detalle_body') return {
                empty:function(){ rows.length = 0; }, append:function(s){ rows.push(s); }
            };
            return {val:function(){return this;},bind:function(){return this;},append:function(){return this;}};
        }
    };
    vm.runInNewContext(render + '\nt_renderDetallesCompra();', context);
    assert.strictEqual(JSON.stringify(originales), before, 'Render no modifica modelo que se envia al servidor');
    return rows;
}
var inicioImporte = jsp.indexOf('    function <portlet:namespace />ofertaAdjudicacion(detalle)');
var finImporte = jsp.indexOf('    function <portlet:namespace />capturarPrestadorAdjudicado()', inicioImporte);
assert(inicioImporte >= 0 && finImporte > inicioImporte, 'Funciones de proyeccion presentes');
var calculo = jsp.slice(inicioImporte, finImporte).replace(/<portlet:namespace \/>/g, 't_');
var base = {id:'11', cantidad:'10', precioUnitario:'120.00'};
var contextoOferta = {
    t_ofertasAdjudicacion:{A:{'11':{cantidad:'7', precioUnitario:'120.00', precioTotal:'840.00'}},
            B:{'11':{cantidad:'0', precioUnitario:'0.00', precioTotal:'0.00'}}},
    t_idPrestadorAdjudicado:'A', t_detallesCompra:[base], t_parseImporteDetalle:Number
};
vm.runInNewContext(calculo, contextoOferta);
assert.strictEqual(contextoOferta.t_calcularTotalDetalle(0), '840.00', 'Cantidad cotizada distinta de la solicitada');
contextoOferta.t_idPrestadorAdjudicado='B';
base.precioUnitario='0.00';
assert.strictEqual(contextoOferta.t_calcularTotalDetalle(0), '0.00', 'Renglon omitido por otro prestador');
contextoOferta.t_idPrestadorAdjudicado='C';
base.precioUnitario='120.00';
assert.strictEqual(contextoOferta.t_calcularTotalDetalle(0), '1200.00', 'Oferta anterior sin desglose conserva el calculo manual');
assert.strictEqual(base.cantidad, '10', 'La vista previa conserva la cantidad original del formulario');
var vista = {'11':{cantidad:'7',precioUnitario:'120.00',precioTotal:'840.00'},
             '12':{cantidad:'0',precioUnitario:'0.00',precioTotal:'0.00'}};
var rows = run(vista, false);
assert(rows[0].indexOf('<td>7</td>') >= 0 && rows[0].indexOf('<td>120.00</td>') >= 0 && rows[0].indexOf('<td>840.00</td>') >= 0, 'A muestra cantidades y unitario adjudicados');
assert(rows[1].indexOf('<td>0</td>') >= 0 && rows[1].indexOf('<td>0.00</td>') >= 0, 'B conserva fila y muestra ceros');
rows = run({}, false);
assert(rows[0].indexOf('<td>10</td>') >= 0 && rows[0].indexOf('<td>100.00</td>') >= 0, 'Sin proyeccion conserva originales');
rows = run({}, true);
assert(rows[0].indexOf('<td>10</td>') >= 0 && rows[0].indexOf('1000.00</span>') >= 0, 'Cotizacion editable conserva cantidades y subtotal originales');
assert(jsp.indexOf('!puedeABMDetalle && !puedeCotizarDetalle && detalleAdjudicadoVista != null') >= 0, 'Mapa de consulta no se publica en edicion');
assert(jsp.indexOf('cantidad: \'<%= jsDetalleCompra(detalle.getCantidadString()) %>\'') >= 0, 'Modelo serializable conserva fuente original de cantidad');
var parciales = path.join(repo, 'ext-web/docroot/html/portlet/compras/requerimientos/partials');
var modelo = fs.readFileSync(path.join(parciales, 'requerimiento_compra_detalle_modelo_componente.jsp'), 'latin1');
var borrado = modelo.match(/boolean puedeEliminarDetalle\s*=([^;]+);/)[1];
function permiteBorrar(permiso, libre, consulta, cotizado) {
    return vm.runInNewContext(borrado, {
        usuarioPuedeEliminarDetalle:permiso, detalleSinRpNiOrden:libre, soloLecturaDetalle:consulta,
        reqDetalle:{isCotizado:function() { return cotizado; }}
    });
}
assert(permiteBorrar(true, true, true, true), 'COTIZADO sin RP permite la baja desde Ver');
assert(!permiteBorrar(false, true, true, true), 'Se exige permiso de baja');
assert(!permiteBorrar(true, false, true, true), 'El vinculo RP u OC impide la baja');
assert(!permiteBorrar(true, false, false, false), 'El vinculo tambien bloquea desde Editar');
assert(!permiteBorrar(true, true, true, false), 'En otros estados se respeta la vista de consulta');
assert(permiteBorrar(true, true, false, false), 'Se mantiene la baja desde Editar');
rows = run(vista, false, permiteBorrar(true, true, true, true), true);
assert(rows[0].indexOf('corregirDetalleEnPantalla(0)') >= 0, 'COTIZADO presenta el editor tecnico');
assert(rows[0].indexOf('quitarDetalleEnPantalla(0)') >= 0, 'COTIZADO permite quitar la fila');
assert(rows[0].indexOf('editarDetalleEnPantalla(0)') < 0, 'La edicion general sigue restringida');
rows = run(vista, false, permiteBorrar(true, false, true, true), false);
assert(rows[0].indexOf('quitarDetalleEnPantalla') < 0 && rows[0].indexOf('corregirDetalleEnPantalla') < 0,
        'Con RP u OC se ocultan ambos controles');

var editor = fs.readFileSync(path.join(parciales, 'requerimiento_compra_detalle_scripts_edicion_componente.jsp'), 'latin1');
function funcionEditor(nombre) {
    var inicio = editor.indexOf('    function <portlet:namespace />' + nombre + '(');
    var fin = editor.indexOf('    function <portlet:namespace />', inicio + 1);
    assert(inicio >= 0 && fin > inicio, nombre);
    return editor.substring(inicio, fin).replace(/<portlet:namespace \/>/g, 't_')
            .replace(/<%= Constants.CMD %>/g, 'cmd')
            .replace(/<%= (puedeCotizarDetalle|soloLecturaDetalle) \? "true" : "false" %>/g, '$1');
}
var quitar = funcionEditor('quitarDetalleEnPantalla') + funcionEditor('postDetalleServidor');
function enviarBaja(filas, consulta, confirmar, cotizar, ventana) {
    var envio = null;
    var ctx = {
        puedeCotizarDetalle:!!cotizar, soloLecturaDetalle:consulta, t_detalleAccionEnCurso:false,
        window:ventana || {}, t_esEnteroPositivo:function(id) { return /^[1-9][0-9]*$/.test(id); },
        t_tokenBajaConsulta:'token-consulta',
        jQuery:function(selector) {
            return {length:consulta ? 0 : 1, val:function() { return selector == '#t_compras_save_token' ? 'token-editor' : '-1'; }};
        },
        t_renderDetallesCompra:function() {},
        t_capturarCotizacionDetalle:function(i) { if (i == 1) filas[i].precioUnitario = '11.50'; },
        t_requerimientoPersistidoDetalle:true, t_idRequerimientoCompraDetalle:39,
        t_detalleActionURL:'/compras/editar_detalle', t_detallesCompra:filas,
        t_setDetalleAccionEnCurso:function() {}, t_liberarDetalleAccion:function() {},
        alert:function() {}, confirm:function() { return confirmar; },
        document:{createElement:function(tipo) {
            if (tipo != 'form') { return {}; }
            return {style:{}, campos:{}, appendChild:function(input) { this.campos[input.name] = input.value; }};
        }, body:{appendChild:function() {}}},
        t_enviarOperacionCompra:function(form, opciones) { envio = form; envio.opciones = opciones; }
    };
    vm.runInNewContext(quitar + '\nt_quitarDetalleEnPantalla(0);', ctx);
    return envio;
}
var dos = [{id:17}, {id:19}];
var formulario = enviarBaja(dos, true, true);
assert.strictEqual(formulario.method, 'post');
assert.strictEqual(formulario.campos.t_cmd, 'deleteItem');
assert.strictEqual(formulario.campos.t_id_requerimiento_compra, 39);
assert.strictEqual(formulario.campos.t_id_detalle, 17);
assert.strictEqual(formulario.campos.t_modo, 'ver', 'La baja desde consulta vuelve a Ver');
assert.strictEqual(formulario.campos.t_compras_save_token, 'token-consulta');
assert.strictEqual(enviarBaja(dos, false, true).campos.t_modo, undefined, 'En edicion se conserva el destino anterior');
assert.strictEqual(enviarBaja(dos, true, false), null, 'Cancelar no envia el formulario');
assert.strictEqual(enviarBaja([{id:17}], true, true), null, 'Se conserva la ultima prestacion');
var cotizacion = [{id:17, codigo:'9999009'}, {id:19, precioUnitario:'10.00'}];
assert.strictEqual(enviarBaja(cotizacion, false, true, true, {t_guardandoCompra:true}), null,
        'Mientras se guarda la cotizacion la papelera espera el resultado');
var baja = enviarBaja(cotizacion, false, true, true);
assert.strictEqual(baja.campos.t_cmd, 'deleteItem', 'La papelera de cotizacion persiste por separado');
assert.strictEqual(baja.campos.t_id_detalle, 17);
assert.strictEqual(baja.campos.t_compras_save_token, 'token-editor');
assert.strictEqual(baja.opciones.detalleBaja, 17);
assert.strictEqual(cotizacion.length, 2, 'El envio no simula una baja');
baja.opciones.alError();
assert.strictEqual(cotizacion.length, 2, 'La fila permanece ante rechazo');
baja.opciones.alQuitar();
assert.strictEqual(cotizacion.length, 1);
assert.strictEqual(cotizacion[0].precioUnitario, '11.50', 'Conserva la edicion de la otra prestacion');
assert.strictEqual(enviarBaja(cotizacion, false, true, true), null, 'El ultimo renglon tampoco se envia al cotizar');
var inicioComparacion = jsp.indexOf('    function <portlet:namespace />mostrarComparacionAdjudicacion');
var finComparacion = jsp.indexOf('    function <portlet:namespace />capturarPrestadorAdjudicado', inicioComparacion);
var comparacion = jsp.slice(inicioComparacion, finComparacion).replace(/<portlet:namespace \/>/g, 't_');
function elementoComparacion() {
    return {length:1, hijos:[], valor:'', attr:function(){return this;},
        append:function(nodo){this.hijos.push(nodo);return this;},
        text:function(v){if (arguments.length) {this.valor=v;return this;} return this.valor;},
        empty:function(){this.hijos=[];return this;}, hide:function(){this.visible=false;}, show:function(){this.visible=true;}};
}
var cuerpoComparacion = elementoComparacion();
var tablaComparacion = elementoComparacion();
tablaComparacion.find = function(){return cuerpoComparacion;};
var anteriorComparacion = elementoComparacion();
var selectorComparacion = {find:function(opcion){
    return elementoComparacion().text(opcion == 'option:selected' ? 'Candidato' : 'Prestador anterior');
}};
var historicosComparacion = {11:{prestador:'22',origen:'baja de RP',cantidad:'',precioUnitario:'2.00',precioTotal:'4.00'},
    12:{prestador:'22',origen:'baja de RP',omitido:true},15:{prestador:'22',origen:'baja de RP',cantidad:'2',precioUnitario:'3',precioTotal:'6'}};
var baseComparacion = JSON.stringify(historicosComparacion);
var ctxComparacion = {t_adjudicacionAnterior:historicosComparacion, t_idPrestadorAdjudicado:'77',
    t_detallesCompra:[{id:'11',descripcionItem:'<Item 1>'},{id:'12'},{id:'14'}],
    t_ofertasAdjudicacion:{77:{11:{cantidad:'2',precioUnitario:'0.00',precioTotal:'0.00'},12:{cantidad:'0'},14:{cantidad:'3',precioUnitario:'2.00',precioTotal:'6.00'}}},
    jQuery:function(id){if(id=='#t_comparacion_adjudicacion')return tablaComparacion;
        if(id=='#t_adjudicacion_anterior')return anteriorComparacion;
        return elementoComparacion();}};
vm.runInNewContext(comparacion,ctxComparacion);
ctxComparacion.t_mostrarComparacionAdjudicacion(selectorComparacion);
var celdasComparacion = cuerpoComparacion.hijos.map(function(fila){return fila.hijos.map(function(celda){return celda.valor;});});
assert.deepStrictEqual(celdasComparacion,[['#11 <Item 1>','Sin registrar','2.00','4.00','2','0.00','0.00'],
    ['#12','No cotizado','No cotizado'],['#14','Sin anterior identificable','3','2.00','6.00'],['#15','2','3','6','Fuera del detalle actual']]);
assert.strictEqual(anteriorComparacion.valor,'Anterior (baja de RP) - Prestador anterior');
ctxComparacion.t_idPrestadorAdjudicado='78';
ctxComparacion.t_mostrarComparacionAdjudicacion(selectorComparacion);
assert.strictEqual(cuerpoComparacion.hijos[0].hijos[4].valor,'Sin desglose verificable');
assert.strictEqual(JSON.stringify(historicosComparacion),baseComparacion);
ctxComparacion.t_idPrestadorAdjudicado='';
ctxComparacion.t_mostrarComparacionAdjudicacion(selectorComparacion);
assert.strictEqual(tablaComparacion.visible,false);
console.log('DETALLE_ADJUDICADO_TABLA_OK; funcion real con ramas JSP simuladas, sin navegador ni JSP desplegado');
