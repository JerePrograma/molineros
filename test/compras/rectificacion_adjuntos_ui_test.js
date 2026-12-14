/* Ensayo de transporte en Chrome, con el JSP y JS de Compras y respuestas de negocio simuladas.
 * Iniciar rectificacion_popup_ui_test.py. Ejecutar node test/compras/rectificacion_adjuntos_ui_test.js
 * con Playwright en NODE_PATH. El primer argumento admite otro puerto de la fixture local.
 */
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { chromium } = require('playwright');

const vistas = path.resolve(__dirname, '../../ext-web/docroot/html/portlet/compras/requerimientos');
const jsp = fs.readFileSync(path.join(vistas, 'requerimiento_compra_rectificar_adjuntos.jsp'), 'latin1');
const tabla = fs.readFileSync(path.join(vistas, 'partials/requerimiento_compra_adjuntos_tabla.jspf'), 'latin1');
const agregar = jsp.match(/<input type="button" class="compras-editar-adjunto" data-accion="AGREGAR"[^>]+>/)[0];
const fila = tabla.match(/<span class="compras-adjunto-datos"[\s\S]*?<\/span>/)[0];
const formulario = jsp.match(/<form action="<%= rectificarAdjuntoURL %>"[\s\S]*?<\/form>/)[0];
const base = 'http://127.0.0.1:' + (process.argv[2] || 8776);
const adjuntos = [];
const recibos = new Map();
const peticiones = [];
let revision = 1;
let perderRespuesta = false;
let reciboIncierto = '';
let lecturasFicha = 0;
let errorServidor;

function filas() {
    return adjuntos.map(a => fila.replace(/data-id="<%=[\s\S]*?%>"/, 'data-id="' + a.id + '"')
        .replace(/data-nombre="<%=[\s\S]*?%>"/, 'data-nombre="' + a.nombre + '"')
        .replace(/data-fecha="<%=[\s\S]*?%>"/, 'data-fecha="' + a.fecha + '"')
        .replace(/data-receta="<%=[\s\S]*?%>"/, 'data-receta="' + a.receta + '"')).join('');
}
function panel(estado, peticion) {
    const form = formulario.replace('<%= rectificarAdjuntoURL %>', '/ensayo_adjuntos/guardar?cmd=RECTIFICAR_ADJUNTO')
        .replace(/<portlet:namespace \/>/g, 't_').replace('<%= idCompraAdjuntos %>', '120')
        .replace('<%= HtmlUtil.escape(tokenAdjunto) %>', 'token-' + revision)
        .replace('<%= HtmlUtil.escape(revisionAdjuntos) %>', 'revision-' + revision);
    return '<div class="compras-rectificacion" data-operacion="ADJUNTOS" data-requerimiento="120" data-peticion="' + peticion
        + '" data-resultado="' + estado + '"><fieldset class="block-labels compras-adjuntos-vigentes"><legend>Adjuntos</legend><span class="nombres">'
        + adjuntos.map(a => a.nombre).join(', ') + '</span>' + filas() + agregar + '</fieldset>'
        + (estado == 'confirmado' ? '<p class="portlet-msg-success">Confirmado</p>' : form)
        + '<input class="compras-rectificacion-cerrar" value="Cerrar" type="button"></div>';
}
function ficha() {
    return '<div id="t_compras_layout"><input id="t_requerimiento_id_visual" value="120">'
        + '<form id="fichaEditada"><textarea>Servidor</textarea><input type="file"></form>'
        + '<div id="t_rectificacionRegion_adjuntos">' + (adjuntos.map(a => a.nombre + ' ' + a.fecha).join(', ') || 'Sin adjuntos')
        + '</div></div>';
}
async function responder(route) {
    const req = route.request();
    const url = new URL(req.url());
    const peticion = url.searchParams.get('t_rectificacion_peticion') || '';
    let body;
    if (req.method() == 'POST') {
        const data = await new Response(req.postDataBuffer(), {headers: {'Content-Type':req.headers()['content-type']}}).formData();
        const get = n => data.get('t_' + n);
        assert.equal(get('cmd'), 'RECTIFICAR_ADJUNTO');
        assert.equal(get('id_requerimiento_compra'), '120');
        assert.equal(get('revision_adjuntos'), 'revision-' + revision);
        assert.equal(get('rectificacion_peticion'), peticion);
        assert(peticion);
        const archivo = get('orden_medica');
        const envio = {operacion:get('operacion_adjunto'), id:get('id_adjunto'), fecha:get('fecha_adjunto'),
            receta:get('numero_receta'), nombre:archivo && archivo.name, bytes:archivo && Buffer.from(await archivo.arrayBuffer())};
        peticiones.push(envio);
        const rechazo = envio.receta == 'CORREGIR';
        if (!rechazo) {
            revision++;
            if (envio.operacion == 'RETIRAR') adjuntos.length = 0;
            else adjuntos[0] = {id:8, nombre:envio.nombre, fecha:envio.fecha, receta:envio.receta};
        }
        recibos.set(peticion, rechazo ? 'error' : 'confirmado');
        if (perderRespuesta) { perderRespuesta=false; await route.abort('connectionreset'); return; }
        body = panel(recibos.get(peticion), peticion);
    } else if (url.pathname.endsWith('/ficha')) {
        lecturasFicha++;
        body = ficha();
    } else {
        body = reciboIncierto && peticion ? panel(reciboIncierto,reciboIncierto == 'incierto' ? peticion : '') : panel(recibos.get(peticion) || 'consulta', peticion);
    }
    await route.fulfill({status:200,contentType:'text/html; charset=utf-8',body});
}
async function ejecutar() {
    const chrome = await chromium.launch({channel:'chrome',headless:true});
    try {
        const page = await chrome.newPage();
        await page.route('**/ensayo_adjuntos/**', async route => {
            try { await responder(route); } catch (e) { errorServidor=e; await route.abort(); }
        });
        await page.goto(base);
        await page.evaluate(html => {
            document.getElementById('escenario').innerHTML = html + menuRectificarPrueba;
            const btn = document.querySelector('[data-operacion="ADJUNTOS"]');
            btn.setAttribute('data-url','/ensayo_adjuntos/panel');
            btn.setAttribute('data-consulta','/ensayo_adjuntos/ficha');
            window.formInicial = document.getElementById('fichaEditada');
        }, ficha());
        const borrador=page.locator('#fichaEditada');
        await borrador.locator('textarea').fill('Cambio sin guardar');
        await borrador.locator('input[type=file]').setInputFiles({name:'borrador.txt',mimeType:'text/plain',buffer:Buffer.from('borrador')});
        const inputs=page.locator('form.compras-rectificacion-adjunto');
        const archivo=inputs.locator('input[type=file]');
        const fecha=inputs.locator('input[type=date]');
        const receta=inputs.locator('input[name=t_numero_receta]');
        const guardar=inputs.locator('input[type=submit]');
        const lista=page.locator('#t_rectificacionRegion_adjuntos');
        const elegir=async (accion) => {
            await page.locator('#t_btnRectificar').click();
            await page.locator('#t_opcionesRectificar [data-operacion="ADJUNTOS"]').click();
            await page.locator('.compras-editar-adjunto[data-accion="'+accion+'"]').click();
        };
        const cerrar=()=>page.locator('.compras-rectificacion-cerrar').click();
        const verificarFicha=async (texto) => {
            await page.waitForFunction(t=>document.getElementById('t_rectificacionRegion_adjuntos').textContent===t,texto);
            assert(await page.evaluate(()=>document.getElementById('fichaEditada')===window.formInicial));
            assert.equal(await borrador.locator('textarea').inputValue(),'Cambio sin guardar');
            assert.equal(await borrador.locator('input[type=file]').evaluate(e=>e.files[0].name),'borrador.txt');
        };
        const muestra = await chrome.newPage();
        await muestra.setContent('<p>Adjunto de prueba de Compras</p>');
        const pdf = await muestra.pdf();
        const png = await muestra.screenshot({clip:{x:0,y:0,width:300,height:50}});
        await muestra.close();
        await elegir('AGREGAR');
        await archivo.setInputFiles({name:'orden.pdf',mimeType:'application/pdf',buffer:pdf});
        await guardar.click();
        assert.equal(await fecha.evaluate(e=>e.validity.valueMissing),true);
        assert.equal(peticiones.length,0);
        await fecha.fill('2026-12-12');
        await receta.fill('CORREGIR');
        await guardar.click();
        await page.waitForSelector('.compras-rectificacion[data-resultado=error]');
        assert.equal(await archivo.evaluate(e=>e.files[0].name),'orden.pdf');
        assert.equal(await fecha.inputValue(),'2026-12-12');
        assert.equal(await receta.inputValue(),'CORREGIR');
        assert.equal(lecturasFicha,0);
        await receta.fill('R-1');
        await guardar.click();
        await verificarFicha('orden.pdf 2026-12-12');
        assert.deepEqual(peticiones[1],{operacion:'AGREGAR',id:'0',nombre:'orden.pdf',fecha:'2026-12-12',receta:'R-1',bytes:pdf});
        await cerrar();
        await elegir('REEMPLAZAR');
        assert.equal(await fecha.inputValue(),'2026-12-12');
        assert.equal(await receta.inputValue(),'R-1');
        await archivo.setInputFiles({name:'orden-v2.png',mimeType:'image/png',buffer:png});
        await fecha.fill('2026-12-13');
        perderRespuesta=true;
        await guardar.click();
        const consultar=page.getByRole('button',{name:'Consultar estado',exact:true});
        await consultar.waitFor();
        assert.equal(await lista.textContent(),'orden.pdf 2026-12-12');
        assert.equal(await guardar.isDisabled(),true);
        await consultar.click();
        await verificarFicha('orden-v2.png 2026-12-13');
        assert.deepEqual(peticiones[2],{operacion:'REEMPLAZAR',id:'8',nombre:'orden-v2.png',fecha:'2026-12-13',receta:'R-1',bytes:png});
        await cerrar();
        await elegir('RETIRAR');
        assert(await archivo.isDisabled() && await fecha.isDisabled());
        await guardar.click();
        await verificarFicha('Sin adjuntos');
        assert.deepEqual(peticiones[3],{operacion:'RETIRAR',id:'8',nombre:null,fecha:null,receta:null,bytes:null});
        assert.equal(peticiones.length,4);assert.equal(lecturasFicha,3);
        await cerrar();
        for (const tipo of ['consulta','incierto']) {
            const accion = adjuntos.length ? 'REEMPLAZAR' : 'AGREGAR';
            const nombre = 'sin-confirmar-' + tipo + '.pdf';
            await elegir(accion);
            await archivo.setInputFiles({name:nombre,mimeType:'application/pdf',buffer:pdf});
            await fecha.fill('2026-12-14');
            reciboIncierto=tipo;
            perderRespuesta=true;
            const cantidad=peticiones.length;
            await guardar.click();
            await consultar.click();
            await page.locator('.compras-adjuntos-sin-confirmacion').waitFor();
            await verificarFicha(nombre + ' 2026-12-14');
            assert.equal(await page.locator('.compras-rectificacion .portlet-msg-success').count(),0);
            assert.equal(await page.locator('.compras-adjuntos-vigentes .nombres').textContent(),nombre);
            assert.equal(await guardar.isDisabled(),true);
            assert.equal(await archivo.evaluate(e=>e.files[0].name),nombre);
            assert.equal(peticiones.length,cantidad+1);
            await cerrar();
            reciboIncierto='';
        }
        console.log('ADJUNTOS_CHROME_OK recibo-ausente recibo-incierto alta reemplazo retiro rechazo reconciliacion archivo-fecha refresco-ficha');
    } finally { await chrome.close(); }
}
ejecutar().catch(e=>{ console.error(errorServidor || e);process.exitCode=1; });

