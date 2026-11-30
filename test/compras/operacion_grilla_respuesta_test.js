/* Ejecuta los scripts JSP reales con DOM, reloj y transporte simulados.
 * No acredita permisos del servidor, transacciones JDBC ni persistencia real.
 * Ejecutar: node test/compras/operacion_grilla_respuesta_test.js
 */
var assert = require('assert');
var fs = require('fs');
var path = require('path');
var vm = require('vm');
var base = path.resolve(__dirname, '../../ext-web/docroot/html/portlet/compras/requerimientos');
function leer(p) { return fs.readFileSync(path.join(base, p), 'latin1'); }
function script(jsp) {
    return jsp.slice(jsp.indexOf('<script type="text/javascript">') + 31, jsp.lastIndexOf('</script>'))
            .replace(/<portlet:namespace \/>/g, 't_');
}
var envio = script(leer('partials/requerimiento_compra_scripts_envio_componente.jsp'));
var eliminar = script(leer('requerimiento_compra_acciones.jsp'));
var observacion = leer('partials/requerimiento_compra_observaciones_componente.jsp');
var submitObservacion = observacion.match(/onsubmit="([^"]*enviarOperacionCompra[^\"]*)"/)[1]
        .replace(/<portlet:namespace \/>/g, 't_');
function nodo(tag, attrs) { return { tag: tag, attrs: attrs || {}, children: [], value: '', disabled: false, events: {} }; }
function descendientes(n) {
    var result = [];
    (n.children || []).forEach(function(child) { result.push(child); result = result.concat(descendientes(child)); });
    return result;
}
function coincide(n, selector) {
    return selector.split(',').some(function(raw) {
        var s = raw.trim(), a;
        if (s.charAt(0) === '#') { return n.attrs.id === s.slice(1); }
        if (s.charAt(0) === '.') { return (' ' + (n.attrs['class'] || '') + ' ').indexOf(' ' + s.slice(1) + ' ') >= 0; }
        a = /^(\w+)(?:\[(\w+)="([^"]*)"\])?$/.exec(s);
        return a && n.tag === a[1] && (!a[2] || n.attrs[a[2]] === a[3]);
    });
}
function escenario() {
    var doc = nodo('document'), cuerpo = nodo('body'); doc.children.push(cuerpo);
    var now = 0, nextTimer = 0, timers = {}, frames = [], alerts = [], posts = [], navigations = [];
    var promptResult = 'Motivo de prueba';
    function Q(items) { this.items = items; this.length = items.length; items.forEach(function(n,i) { this[i] = n; }, this); }
    function jq(input) {
        if (input instanceof Q) { return input; }
        if (Array.isArray(input)) { return new Q(input); }
        if (typeof input === 'string') {
            if (input.charAt(0) === '<') {
                var n = nodo(/^<(\w+)/.exec(input)[1]);
                input.replace(/([\w-]+)="([^"]*)"/g, function(_,k,v) { n.attrs[k] = v; });
                if (n.tag === 'iframe') { n.contentWindow = { document: nodo('document') }; n.contentWindow.document.location = {href:'about:blank'}; frames.push(n); }
                return new Q([n]);
            }
            return new Q(descendientes(doc).filter(function(n) { return coincide(n,input); }));
        }
        return new Q(input ? [input] : []);
    }
    jq.trim = function(s) { return String(s).trim(); };
    Q.prototype.each = function(fn) { this.items.forEach(function(n,i) { fn.call(n,i,n); }); return this; };
    Q.prototype.find = function(s) { var all=[]; this.items.forEach(function(n) { all=all.concat(descendientes(n)); }); return new Q(all.filter(function(n) { return coincide(n,s); })); };
    Q.prototype.attr = function(k,v) { if (arguments.length === 1) { return this[0] && this[0].attrs[k]; } return this.each(function() { this.attrs[k]=v; }); };
    Q.prototype.removeAttr = function(k) { return this.each(function() { delete this.attrs[k]; }); };
    Q.prototype.val = function(v) { if (!arguments.length) { return this[0] && this[0].value; } return this.each(function() { this.value=v; }); };
    Q.prototype.text = function(v) { if (!arguments.length) { return this.items.map(function(n) { return n.text || ''; }).join(''); } return this.each(function() { this.text=v; }); };
    Q.prototype.add = function(other) { return new Q(this.items.concat(jq(other).items)); };
    Q.prototype.eq = function(i) { return new Q(this.items.slice(i,i+1)); };
    Q.prototype.appendTo = function(parent) { var target=jq(parent)[0]; return this.each(function() { target.children.push(this); this.parent=target; }); };
    Q.prototype.insertBefore = function(other) { var target=jq(other)[0]; var parent=target.parent; var index=parent.children.indexOf(target); return this.each(function() { parent.children.splice(index,0,this); this.parent=parent; }); };
    Q.prototype.bind = function(name,fn) { return this.each(function() { this.events[name]=fn; }); };
    Q.prototype.unbind = function(name) { return this.each(function() { delete this.events[name]; }); };
    Q.prototype.remove = function() { return this.each(function() { this.removed=true; if(this.parent) { this.parent.children=this.parent.children.filter(function(x) { return x!==this; },this); } }); };
    Q.prototype.addClass = function(c) { return this.each(function() { this.attrs['class']=c; }); };
    Q.prototype.show = function() { return this; };
    Q.prototype.focus = function() { return this.each(function() { doc.activeElement=this; }); };
    function input(name,value) { var n=nodo('input',{name:name,type:'hidden'}); n.value=value; return n; }
    function form(id,domId) {
        var f=nodo('form',{id:domId || 't_anular_'+id,target:'destino_previo'});
        f.children=[input('t_id_requerimiento_compra',id),input('t_estado_nuevo','99'),input('t_motivo_baja','')];
        f.children[2].attrs.id='t_motivo_baja_'+id;
        f.submit=function() { posts.push({id:jq(f).find('input[name="t_id_requerimiento_compra"]').val(),estado:jq(f).find('input[name="t_estado_nuevo"]').val(),motivo:jq(f).find('input[name="t_motivo_baja"]').val(),conservar:jq(f).find('input[name="t_compras_conservar_campos"]').val(),target:f.attrs.target}); };
        f.parent=cuerpo; cuerpo.children.push(f); return f;
    }
    var location={protocol:'http:',host:'qa.local:8080'};
    Object.defineProperty(location,'href',{set:function(v) { navigations.push(v); }});
    var contexto={jQuery:jq,document:{createElement:function(tag) {
        if(tag==='a') { var a={}; Object.defineProperty(a,'href',{set:function(v) { var u=new URL(v,'http://qa.local:8080/compras'); a.protocol=u.protocol; a.host=u.host; }}); return a; }
        return nodo(tag);
    },getElementById:function(id) { return descendientes(doc).filter(function(n) { return n.attrs.id===id; })[0] || null; }},
    window:{location:location,prompt:function() { return promptResult; },setTimeout:function(fn,delay) { var id=++nextTimer; timers[id]={at:now+delay,fn:fn}; return id; },clearTimeout:function(id) { delete timers[id]; }},
    alert:function(s) { alerts.push(s); }};
    vm.createContext(contexto); vm.runInContext(envio+'\n'+eliminar,contexto);
    function respuesta(attrs,extra) {
        var d=nodo('document'); d.location={href:'http://qa.local:8080/compras'};
        if(attrs) { var m=nodo('span',{'id':'t_respuestaOperacionCompra','data-compras-id':'700001','data-compras-guardado':'true','data-compras-error':'false','data-compras-destino':'http://qa.local:8080/compras?id=700001'}); Object.keys(attrs).forEach(function(k) { m.attrs['data-compras-'+k]=attrs[k]; }); d.children.push(m); }
        if(extra) { d.children=d.children.concat(extra); } return d;
    }
    function cargar(d) { var f=frames[frames.length-1]; f.contentWindow={document:d}; if(f.events.load) { f.events.load.call(f); } }
    function avanzar(ms) { now+=ms; Object.keys(timers).forEach(function(id) { if(timers[id] && timers[id].at<=now) { var fn=timers[id].fn; delete timers[id]; fn(); } }); }
    var f=form('700001');
    return {c:contexto,f:f,form:form,posts:posts,frames:frames,alerts:alerts,navigations:navigations,jq:jq,input:input,respuesta:respuesta,cargar:cargar,avanzar:avanzar,
        prompt:function(v) { promptResult=v; },enviar:function(options) { return contexto.t_enviarOperacionCompra(f,options); },
        eliminar:function() { return contexto.t_solicitarMotivoBaja('t_anular_700001','t_motivo_baja_700001'); }};
}
var count=0;
function caso(name,fn) { fn(); count++; console.log('OK '+name); }
function pantallaCotizacion() {
    var s=escenario();
    s.f.attrs.id='t_fmCompras';
    s.f.attrs['data-compras-editar-url']='http://qa.local:8080/compras?id=700001';
    var token=s.input('t_compras_save_token','token-de-la-pantalla');
    token.attrs.id='t_compras_save_token';
    var cmd=s.input('t_cmd','saveAll');
    cmd.attrs.id='t_compras_cmd';
    s.f.children.push(token,cmd);
    var boton=nodo('input',{id:'t_btnGuardarCotizacionCompra',type:'button'});
    s.f.parent.children.push(boton);
    var jsp=leer('partials/requerimiento_compra_scripts_edicion_guardado_componente.jsp');
    var inicio=jsp.indexOf('function <portlet:namespace />guardarCotizacion()');
    var fin=jsp.indexOf('function <portlet:namespace />guardar()',inicio);
    vm.runInContext(jsp.slice(inicio,fin).replace(/<portlet:namespace \/>/g,'t_'),s.c);
    s.c.t_guardandoCompra=false;
    s.c.t_setGuardandoCompraActivo=function(activo){s.c.t_guardandoCompra=activo;};
    s.c.t_cancelarGuardadoCompra=function(){s.c.t_guardandoCompra=false;return false;};
    s.c.t_sincronizarFormularioCompra=function(){};
    s.c.t_obtenerSerializadorDetallesCompra=function(){return function(){return true;};};
    s.c.t_validarTokenGuardadoCompra=function(){return !!token.value;};
    s.guardar=function(){s.c.t_guardarCotizacion();};
    s.rechazar=function(seguro,nuevo){
        var datos={'operacion':'saveCotizacion','error':'true','guardado':'false','reintento-seguro':String(seguro),'error-mensaje':'No pudo guardarse.'};
        s.cargar(s.respuesta(datos,nuevo ? [s.input('t_compras_save_token',nuevo)] : []));
    };
    s.token=token; s.boton=boton;
    return s;
}
caso('Adjudicar despues de agregar un presupuesto confirma solo la cotizacion del mismo ID', function() {
    ['saveCotizacion', 'presupuestoAgregar'].forEach(function(recibo) {
        var s = pantallaCotizacion();
        s.f.attrs['data-compras-operacion'] = 'presupuestoAgregar';
        s.guardar();
        s.cargar(s.respuesta({operacion:recibo}));
        assert.strictEqual(s.posts.length, 1);
        assert.strictEqual(s.navigations.length, recibo == 'saveCotizacion' ? 1 : 0);
        assert.strictEqual(s.c.t_operacionCompraIncierta, recibo != 'saveCotizacion');
    });
});
caso('Cotizacion: un solo POST mientras espera y despues de un rechazo no repetible',function() {
    var s=pantallaCotizacion();
    s.guardar(); s.guardar();
    assert.strictEqual(s.posts.length,1); assert.strictEqual(s.boton.disabled,true);
    s.rechazar(false,'otro-token');
    s.guardar(); assert.strictEqual(s.posts.length,1);
    assert.strictEqual(s.token.value,'token-de-la-pantalla'); assert.strictEqual(s.boton.disabled,true);
    var aviso=s.jq('#t_resultado_operacion_compra');
    assert.strictEqual(aviso.find('a').length,0);
    assert.strictEqual(aviso.text(),'No pudo guardarse.');
    assert.strictEqual(s.navigations.length,0); assert.strictEqual(s.alerts.length,0);
    var actualizada=pantallaCotizacion();
    actualizada.token.value='token-de-la-nueva-consulta';
    actualizada.guardar(); assert.strictEqual(actualizada.posts.length,1);
});
caso('Cotizacion rechazada antes de persistir permite reintento solo con token nuevo',function() {
    [null,'token-de-la-pantalla','token-renovado'].forEach(function(nuevo){
        var s=pantallaCotizacion();
        var tercero=s.input('t_compras_save_token','token-de-otra-ficha');
        s.form('700002').children.push(tercero);
        s.guardar(); s.rechazar(true,nuevo); s.guardar();
        assert.strictEqual(s.posts.length,nuevo=='token-renovado'?2:1);
        assert.strictEqual(s.token.value,nuevo=='token-renovado'?nuevo:'token-de-la-pantalla');
        assert.strictEqual(tercero.value,'token-de-otra-ficha');
    });
});
caso('La respuesta confirmada mantiene bloqueadas las otras acciones hasta navegar',function() {
    var s=pantallaCotizacion();
    s.guardar();
    s.cargar(s.respuesta({operacion:'saveCotizacion'}));
    s.c.t_enviarOperacionCompra(s.form('700002'));
    assert.strictEqual(s.posts.length,1);
    assert.strictEqual(s.navigations.length,1);
});
caso('Eliminar envia ID, ANULADO, motivo y conservar_campos una sola vez',function() {
    var s=escenario(); assert.strictEqual(s.eliminar(),false); s.eliminar();
    assert.strictEqual(s.posts.length,1); assert.strictEqual(s.posts[0].id,'700001'); assert.strictEqual(s.posts[0].estado,'99');
    assert.strictEqual(s.posts[0].motivo,'Motivo de prueba'); assert.strictEqual(s.posts[0].conservar,'true');
    assert.strictEqual(s.f.attrs.target,'destino_previo');
});
caso('Cancelar no envia; motivo vacio es valido',function() {
    var s=escenario(); s.prompt(null); s.eliminar(); assert.strictEqual(s.posts.length,0);
    s.prompt(''); s.eliminar(); assert.strictEqual(s.posts.length,1); assert.strictEqual(s.posts[0].motivo,'');
});
caso('Carga inicial about:blank no finaliza la operacion',function() {
    var s=escenario(); s.eliminar(); var blank=s.respuesta(); blank.location.href='about:blank'; s.cargar(blank);
    assert.strictEqual(s.c.t_enviandoOperacionCompra,true); assert.strictEqual(s.alerts.length,0);
    s.cargar(s.respuesta({})); assert.strictEqual(s.navigations.length,1); assert.strictEqual(s.c.t_operacionCompraIncierta,false);
});
caso('Una marca del mismo ID confirma; segundo load no vuelve a navegar',function() {
    var s=escenario(); s.eliminar(); s.cargar(s.respuesta({})); s.cargar(s.respuesta({})); s.avanzar(120001);
    assert.strictEqual(s.navigations.length,1); assert.strictEqual(s.alerts.length,0); assert.strictEqual(s.posts.length,1);
});
caso('Rechazo confirmado muestra el motivo del servidor y no navega',function() {
    var s=escenario(); var btn=nodo('button'); s.f.children.push(btn); s.eliminar();
    assert.strictEqual(btn.disabled,true);
    s.cargar(s.respuesta({'guardado':'false','error':'true','error-mensaje':'El requerimiento ya no esta disponible.'}));
    assert.strictEqual(s.jq('#t_resultado_operacion_compra').text(),'El requerimiento ya no esta disponible.');
    assert.strictEqual(s.alerts.length,0); assert.strictEqual(s.navigations.length,0);
    assert.strictEqual(s.c.t_operacionCompraIncierta,false); assert.strictEqual(btn.disabled,false);
});
caso('Respuesta sin marca conserva incertidumbre y bloquea otros formularios',function() {
    var s=escenario(); s.eliminar(); s.cargar(s.respuesta(null)); s.eliminar();
    s.c.t_enviarOperacionCompra(s.form('700002'));
    assert.strictEqual(s.posts.length,1); assert.strictEqual(s.navigations.length,0); assert.strictEqual(s.f.comprasResultadoIncierto,true);
    assert.strictEqual(s.c.t_operacionCompraIncierta,true); assert.strictEqual(s.alerts.length,0);
    assert.ok(s.jq('#t_resultado_operacion_compra').text().indexOf('No se pudo confirmar')>=0);
    assert.strictEqual(s.jq(s.f).find('input[name="t_motivo_baja"]').val(),'Motivo de prueba');
});
caso('Timeout de 120 segundos no reenvia ni desbloquea',function() {
    var s=escenario(); s.eliminar(); s.avanzar(119999); assert.strictEqual(s.alerts.length,0);
    s.avanzar(1); s.eliminar(); assert.strictEqual(s.posts.length,1); assert.strictEqual(s.f.comprasResultadoIncierto,true);
});
caso('Marca de otro ID nunca confirma',function() {
    var s=escenario(); s.eliminar(); s.cargar(s.respuesta({'id':'700002'}));
    assert.strictEqual(s.navigations.length,0); assert.strictEqual(s.c.t_operacionCompraIncierta,true);
});
caso('Marcas duplicadas no confirman',function() {
    var s=escenario(); var d=s.respuesta({}); d.children.push(s.respuesta({}).children[0]); s.eliminar(); s.cargar(d);
    assert.strictEqual(s.navigations.length,0); assert.strictEqual(s.c.t_operacionCompraIncierta,true);
});
caso('Destino de otro origen o protocolo conserva incertidumbre',function() {
    ['http://otro.local:8080/compras','https://qa.local:8080/compras','javascript:alert(1)',''].forEach(function(url) {
        var s=escenario(); s.eliminar(); s.cargar(s.respuesta({'destino':url}));
        assert.strictEqual(s.navigations.length,0); assert.strictEqual(s.c.t_operacionCompraIncierta,true);
    });
});
caso('Guardado false sin rechazo explicito conserva incertidumbre',function() {
    var s=escenario(); s.eliminar(); s.cargar(s.respuesta({'guardado':'false'}));
    assert.strictEqual(s.navigations.length,0); assert.strictEqual(s.c.t_operacionCompraIncierta,true);
});
caso('Iframe inaccesible conserva incertidumbre',function() {
    var s=escenario(); s.eliminar(); var f=s.frames[0]; Object.defineProperty(f,'contentWindow',{get:function() { throw new Error('Cross origin'); }});
    f.events.load.call(f); assert.strictEqual(s.c.t_operacionCompraIncierta,true); assert.strictEqual(s.navigations.length,0);
});
caso('Error local de submit no habilita un reenvio automatico',function() {
    var s=escenario(); s.f.submit=function() { throw new Error('Transporte interrumpido'); }; s.eliminar();
    assert.strictEqual(s.f.attrs.target,'destino_previo'); assert.strictEqual(s.c.t_operacionCompraIncierta,true);
});
caso('Observacion interna usa el componente compartido y conserva token en incertidumbre',function() {
    var s=escenario(); var token=s.input('t_compras_save_token','token-simulado'); s.f.children.push(token);
    vm.runInContext('function ejecutarObservacion(){'+submitObservacion+'}',s.c);
    s.c.ejecutarObservacion.call(s.f); assert.strictEqual(s.posts.length,1);
    s.cargar(s.respuesta(null)); s.c.ejecutarObservacion.call(s.f);
    assert.strictEqual(s.posts.length,1); assert.strictEqual(token.value,'token-simulado');
});
caso('Al adjudicar se retira el resultado previo del portlet y se muestra el rechazo actual',function() {
    var s = escenario();
    var consulta = s.form('57','t_fmCompras');
    var presupuesto = nodo('div', {'class':'portlet-msg-success t_resultadoGuardadoCompra'});
    var otroPortlet = nodo('div', {'class':'portlet-msg-success otro_resultadoGuardadoCompra'});
    var advertencia = nodo('div', {'class':'portlet-msg-alert'});
    s.jq(presupuesto).appendTo('body');
    s.jq(otroPortlet).appendTo('body');
    s.jq(advertencia).appendTo('body');
    s.c.t_enviarOperacionCompra(consulta,{});
    var motivo = 'El formulario de adjudicacion ya no esta vigente.';
    s.cargar(s.respuesta({'id':'57','error':'true','guardado':'false','error-mensaje':motivo}));
    assert.strictEqual(s.jq('.t_resultadoGuardadoCompra').length,0);
    assert.strictEqual(s.jq('#t_resultado_operacion_compra').text(),motivo);
    assert.strictEqual(s.jq('.otro_resultadoGuardadoCompra').length,1);
    assert.strictEqual(s.jq('.portlet-msg-alert').length,1);
    assert.strictEqual(s.navigations.length,0);
});
function pantallaAutorizacion() {
    var s = escenario();
    s.f.attrs['data-compras-ficha-autorizada'] = '/compras?id=700001';
    s.jq(s.f).find('input[name="t_estado_nuevo"]').val('7');
    var nota = nodo('textarea');
    nota.value = 'Observacion pendiente de guardar';
    s.f.parent.children.push(nota);
    s.nota = nota;
    return s;
}
caso('Autorizar confirma con el recibo del POST aun sin render de la ficha',function() {
    var s = pantallaAutorizacion();
    s.enviar(); s.enviar();
    s.cargar(s.respuesta({'operacion':'autorizar','destino':''}));
    s.enviar();
    assert.deepStrictEqual(s.navigations, ['/compras?id=700001']);
    assert.strictEqual(s.posts.length, 1);
});
caso('Autorizar rechaza recibos ajenos, sesion vencida y timeout sin reenviar ni borrar la nota',function() {
    [null, {'id':'700002','operacion':'autorizar'}, {'operacion':'guardar'}, {'operacion':'guardar',
        'guardado':'false','error':'true','error-mensaje':'Rechazo de otra operacion.'}].forEach(function(attrs) {
        var s = pantallaAutorizacion(), avisoAjeno = nodo('div',{'class':'portlet-msg-error'});
        avisoAjeno.text = 'Rechazo ajeno al recibo';
        s.enviar();
        s.cargar(s.respuesta(attrs,[avisoAjeno]));
        s.avanzar(120001); s.enviar();
        assert.strictEqual(s.posts.length,1); assert.strictEqual(s.navigations.length,0);
        assert.strictEqual(s.jq('#t_resultado_operacion_compra').text(),'No se pudo confirmar la operaci\u00f3n.');
        var enlace = s.jq('#t_resultado_operacion_compra').find('a');
        assert.strictEqual(enlace.attr('href'),'/compras?id=700001');
        assert.strictEqual(enlace.text(),'Consultar estado');
        assert.strictEqual(s.nota.value,'Observacion pendiente de guardar');
    });
    var s = pantallaAutorizacion();
    s.enviar(); s.avanzar(120001); s.enviar();
    assert.strictEqual(s.posts.length,1); assert.strictEqual(s.navigations.length,0);
});
caso('Autorizar conserva el primer rechazo y exige mismo origen para el destino de la ficha',function() {
    var motivo = 'El RP ya no esta vigente.';
    var s = pantallaAutorizacion(); s.enviar();
    s.cargar(s.respuesta({'operacion':'autorizar','error':'true','guardado':'false','error-mensaje':motivo}));
    s.enviar();
    assert.strictEqual(s.posts.length,1); assert.strictEqual(s.navigations.length,0);
    assert.strictEqual(s.jq('#t_resultado_operacion_compra').text(),motivo);
    assert.strictEqual(s.nota.value,'Observacion pendiente de guardar');
    s = pantallaAutorizacion();
    s.f.attrs['data-compras-ficha-autorizada']='http://ajeno.local/compras?id=700001';
    s.enviar(); s.cargar(s.respuesta({'operacion':'autorizar'})); s.enviar();
    assert.strictEqual(s.posts.length,1); assert.strictEqual(s.navigations.length,0);
    assert.strictEqual(s.jq('#t_resultado_operacion_compra').find('a').length,0);
});
caso('Baja manual confirmada conserva el editor y renueva el token', function() {
    var s = escenario(), confirmado = 0;
    var token = s.input('t_compras_save_token', 'token-inicial');
    s.f.children.push(token);
    s.c.t_enviarOperacionCompra(s.f, {detalleBaja:92, alQuitar:function() { confirmado++; }});
    var nuevo = s.input('t_compras_save_token', 'token-nuevo');
    nuevo.attrs.id = 't_compras_save_token';
    s.cargar(s.respuesta({operacion:'deleteItem','detalle-baja':'92'}, [nuevo]));
    assert.strictEqual(confirmado, 1);
    assert.strictEqual(token.value, 'token-nuevo');
    assert.strictEqual(s.navigations.length, 0);
    assert.strictEqual(s.c.t_enviandoOperacionCompra, false);
});
caso('Baja manual con respuesta ajena o token ausente conserva la fila', function() {
    [{operacion:'saveCotizacion','detalle-baja':'92'}, {operacion:'deleteItem','detalle-baja':'93'},
     {operacion:'deleteItem','detalle-baja':'92'}].forEach(function(atributos, i) {
        var s = escenario(), confirmado = 0;
        s.f.children.push(s.input('t_compras_save_token','token-inicial'));
        s.c.t_enviarOperacionCompra(s.f, {detalleBaja:92, alQuitar:function() { confirmado++; }});
        var nuevo = s.input('t_compras_save_token','token-nuevo');
        nuevo.attrs.id = 't_compras_save_token';
        s.cargar(s.respuesta(atributos, i < 2 ? [nuevo] : []));
        assert.strictEqual(confirmado, 0);
        assert.strictEqual(s.c.t_operacionCompraIncierta, true);
        assert.strictEqual(s.navigations.length, 0);
    });
});
console.log('OPERACION_GRILLA_RESPUESTA_JS_OK casos='+count+' transporte=simulado persistencia=no_ejercida');
