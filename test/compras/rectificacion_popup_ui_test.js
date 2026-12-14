/* Ejecuta el JavaScript productivo con DOM/jQuery/Popup reales. Solo se simula ajax. */
function ejecutarPruebasRectificacion() {
    var salida = document.getElementById('resultado');
    var pruebas = 0;
    var ajaxOriginal = jQuery.ajax;
    var xhrOriginal = window.XMLHttpRequest;
    var pendientes = [];
    var ubicacion = window.location.href;
    function comprobar(valor, texto) {
        if (!valor) throw new Error(texto);
        pruebas++;
        salida.textContent += 'OK ' + texto + '\n';
    }
    function siguiente() { if (!pendientes.length) throw new Error('Falta peticion');return pendientes.shift(); }
    function dato(p, nombre) {
        for(var i=0;i<p.data.length;i++) if (p.data[i].name==nombre) return p.data[i].value;
        return null;
    }
    function ficha(estado) {
        return '<div id="t_compras_layout"><table><tr><td><input id="t_requerimiento_id_visual" value="120"></td>' +
            '<td><input id="t_estado_visual" value="' + (estado || 'RECLAMO (RP)') + '"></td><td class="compras-celda-rp">58288</td></tr></table>' +
            '<div id="t_rectificacionRegion_detalle"><textarea id="t_observaciones">Del servidor</textarea><textarea id="t_observacion_interna">Interna servidor</textarea><span id="precio">300</span></div>' +
            '<div id="t_rectificacionRegion_adjudicacion">Proveedor nuevo</div>' +
            '<div id="t_rectificacionRegion_acciones"><input name="t_revision_autorizacion" value="revision_nueva"></div>' +
            '<div id="t_rectificacionRegion_auditoria">Auditoria nueva</div></div>';
    }
    function preparar(op) {
        if (t_rectificacionCompra && t_rectificacionCompra.abierta) jQuery('.ui-dialog-content').dialog('close');
        t_rectificacionCompra = null;t_enviandoOperacionCompra=false;t_operacionCompraIncierta=false;pendientes=[];
        jQuery('#t_rectificacionPendienteConsulta').remove();
        jQuery('#escenario').html(ficha()+'<input type="file" id="archivoConservado"><input type="button" id="abrir" value="Rectificar" data-operacion="'+op+'" data-requerimiento="120" data-url="/fragmento" data-consulta="/ficha">');
        document.getElementById('t_observaciones').value='Observacion sin guardar';
        document.getElementById('t_observacion_interna').value='Interna sin guardar';
        t_abrirRectificacionCompra(document.getElementById('abrir'));
        return siguiente();
    }
    function fragmento(op, estado, peticion, contenido, id) {
        return '<div class="compras-rectificacion" data-requerimiento="'+(id || '120')+'" data-operacion="'+op+'" data-resultado="'+estado+'" data-peticion="'+(peticion || '')+'">'+
            (contenido || '')+'<input type="button" value="Cerrar" class="compras-rectificacion-cerrar"></div>';
    }
    function formulario(cmd, valor) {
        return '<form action="/guardar"><input type="hidden" name="t_cmd" value="'+cmd+'">'+
            '<input name="t_motivo" id="motivo" value="'+(valor || 'Motivo ingresado')+'"><input type="submit" value="Confirmar"></form>';
    }
    function editorVinculo(rpConsultable) {
        return '<form action="/guardar" class="compras-editor-vinculo-rp compras-rectificacion-editor" data-rp-consulta="'+rpConsultable+'">'+
            '<input type="hidden" name="t_cmd" value="revisar_vinculo_rp">'+
            '<select id="t_operacionVinculoRp" name="t_operacion_vinculo"><option value="ASOCIAR">Guardar</option><option value="DESVINCULAR">Desvincular</option></select>'+
            '<input type="text" name="t_rp_nuevo" value="58296"><textarea name="t_motivo_vinculo" maxlength="500"></textarea>'+
            '<div class="compras-error-motivo-vinculo" role="alert" style="display:none"></div><input type="submit" value="Revisar"></form>';
    }
    function enviar() { jQuery('.compras-rectificacion form').triggerHandler('submit');return siguiente(); }
    function cerrar() { jQuery('.compras-rectificacion-cerrar').triggerHandler('click'); }
    salida.textContent='';
    // No inicia peticiones de negocio; cada caso entrega una respuesta controlada.
    jQuery.ajax = function(opciones) { pendientes.push(opciones); };
    try {
        jQuery('#escenario').html(menuRectificarPrueba+'<input type="button" id="accionExterior" value="Otra acci&oacute;n">');
        var disparador=document.getElementById('t_btnRectificar');
        var opciones=jQuery('#t_opcionesRectificar');
        var acciones=opciones.find('input[data-operacion]');
        comprobar(disparador && opciones.css('display')=='none' && disparador.getAttribute('aria-expanded')=='false','Rectificar inicia cerrado');
        var unicas={};
        acciones.each(function() { unicas[jQuery(this).attr('data-operacion')]=true; });
        comprobar(acciones.length==6 && unicas.COTIZACIONES && unicas.ADJUDICACION && unicas.EMPRESA && unicas.PRODUCTOS && unicas.RP && unicas.ADJUNTOS,'todas las variantes del JSP conservan una opcion por accion');
        comprobar(acciones.filter('[data-operacion="RP"]').val()=='Corregir v\u00ednculo de RP','otros estados mantienen la opcion de corregir el vinculo');
        var menuGuardar=jQuery(menuGuardarRpPrueba);
        var guardarRp=menuGuardar.find('input[data-operacion="RP"]');
        comprobar(guardarRp.length==1 && guardarRp.val()=='Guardar RP actual','el caso enviado con RP rotula el mismo acceso sin duplicar la accion');
        disparador.click();
        comprobar(disparador.getAttribute('aria-expanded')=='true' && document.activeElement===acciones[0],'abrir da foco a la primera opcion');
        acciones[0].dispatchEvent(new KeyboardEvent('keydown',{keyCode:27,bubbles:true}));
        comprobar(opciones.css('display')=='none' && document.activeElement===disparador,'Escape cierra y devuelve foco a Rectificar');
        disparador.click();document.getElementById('accionExterior').focus();
        comprobar(disparador.getAttribute('aria-expanded')=='false' && document.activeElement.id=='accionExterior','salir con el teclado cierra sin quitar foco al siguiente control');
        disparador.click();document.getElementById('accionExterior').dispatchEvent(new MouseEvent('mousedown',{bubbles:true}));
        comprobar(opciones.css('display')=='none','clic fuera cierra las opciones');
        disparador.click();acciones.filter('[data-operacion="ADJUNTOS"]')[0].click();
        get=siguiente();comprobar(get.type=='GET' && opciones.css('display')=='none','elegir Adjuntos cierra el menu y abre una sola consulta');
        get.success(fragmento('ADJUNTOS','consulta','',''));cerrar();
        comprobar(document.activeElement===disparador,'cerrar el popup devuelve foco al disparador');
        var operaciones = { ADJUDICACION:'CONFIRMAR_CAMBIO_ADJUDICADO', PRODUCTOS:'CONFIRMAR_RENGLON', RP:'corregir_vinculo_rp', EMPRESA:'confirmar' };
        jQuery.each(operaciones,function(op, cmd) {
            var get = preparar(op);
            comprobar(get.type=='GET',op+': abre sin navegar');
            get.success(fragmento(op,'consulta','',formulario(cmd)));
            var archivo=document.getElementById('archivoConservado');
            var post=enviar();
            comprobar(post.type=='POST',op+': envia dentro del popup');
            jQuery('.compras-rectificacion form').triggerHandler('submit');
            comprobar(pendientes.length==0,op+': bloquea doble envio');
            comprobar(jQuery('.compras-rectificacion :submit')[0].disabled,op+': deshabilita confirmar mientras espera');
            var peticion=dato(post,'t_rectificacion_peticion');
            post.success(fragmento(op,'confirmado',peticion,'<div class="portlet-msg-success">Registrado</div>'));
            var refresco=siguiente();
            comprobar(refresco.url=='/ficha',op+': relee tras confirmacion');
            refresco.success(ficha('AUTORIZADO'));
            comprobar(jQuery('#t_observaciones').val()=='Observacion sin guardar',op+': conserva observacion');
            comprobar(jQuery('#t_observacion_interna').val()=='Interna sin guardar',op+': conserva observacion interna');
            comprobar(document.getElementById('archivoConservado')===archivo,op+': conserva el control de archivo');
            comprobar(jQuery('#t_estado_visual').val()=='AUTORIZADO' && jQuery('#precio').text()=='300',op+': actualiza estado y detalle');
            comprobar(jQuery('#t_rectificacionRegion_adjudicacion').text()=='Proveedor nuevo',op+': actualiza adjudicado');
            comprobar(!t_enviandoOperacionCompra && !t_operacionCompraIncierta,op+': libera al comprobar la ficha');
            cerrar();comprobar(!t_rectificacionCompra.abierta,op+': cierra en la misma pagina');
        });
        var get=preparar('RP');get.success(fragmento('RP','consulta','',editorVinculo(0)));
        var editorRp=jQuery('.compras-editor-vinculo-rp');
        var motivoRp=editorRp.find('textarea');
        var botonRevisar=editorRp.find(':submit')[0];
        botonRevisar.click();
        comprobar(!pendientes.length && document.activeElement===motivoRp[0] && motivoRp.attr('aria-invalid')=='true','motivo vacio impide la revision y recibe el foco');
        motivoRp.val('  \t ').trigger('input');botonRevisar.click();
        comprobar(!pendientes.length && editorRp.find('[role=alert]').text()=='Indique el motivo de la correcci\u00f3n.','motivo de espacios muestra el mensaje junto al campo');
        motivoRp.val(new Array(502).join('x')).trigger('input');botonRevisar.click();
        comprobar(!pendientes.length && editorRp.find('[role=alert]').text().indexOf('500')>=0,'501 caracteres explican el limite antes de enviar');
        motivoRp.val(new Array(501).join('x')).trigger('input');
        comprobar(motivoRp.attr('aria-invalid')=='false' && editorRp.find('[role=alert]').css('display')=='none','corregir el motivo retira el aviso');
        botonRevisar.click();var revisionRp=siguiente();
        comprobar(dato(revisionRp,'t_cmd')=='revisar_vinculo_rp' && dato(revisionRp,'t_motivo_vinculo').length==500,'500 caracteres se conservan en la revision');
        var rechazado=editorVinculo(0).replace('<textarea name=', '<textarea aria-invalid="true" name=');
        revisionRp.success(fragmento('RP','error',dato(revisionRp,'t_rectificacion_peticion'),'<div style="height:1300px"></div>'+rechazado));
        var campoRechazado=jQuery('.compras-editor-vinculo-rp textarea')[0];
        comprobar(document.activeElement===campoRechazado && jQuery('.ui-dialog-content:visible').scrollTop()>0,'el rechazo del servidor deja el campo enfocado y visible en un dialogo largo');cerrar();
        get=preparar('RP');get.success(fragmento('RP','consulta','',editorVinculo(58296)));
        editorRp=jQuery('.compras-editor-vinculo-rp');
        comprobar(editorRp.find('textarea').attr('aria-required')=='false','consultar el mismo RP coherente admite motivo vacio');
        editorRp.find(':submit')[0].click();revisionRp=siguiente();
        comprobar(dato(revisionRp,'t_rp_nuevo')=='58296' && dato(revisionRp,'t_motivo_vinculo')=='','la consulta llega al servidor sin motivo ni confirmacion');
        revisionRp.success(fragmento('RP','revision',dato(revisionRp,'t_rectificacion_peticion'),editorVinculo(58296)));
        editorRp=jQuery('.compras-editor-vinculo-rp');editorRp.find('[name=t_rp_nuevo]').val('58310').trigger('input');editorRp.find(':submit')[0].click();
        comprobar(!pendientes.length && editorRp.find('textarea').attr('aria-required')=='true','cambiar de RP vuelve a requerir motivo');
        editorRp.find('select').val('DESVINCULAR').trigger('change');editorRp.find(':submit')[0].click();
        comprobar(!pendientes.length && document.activeElement===editorRp.find('textarea')[0],'desvincular exige motivo antes de revisar');cerrar();
        get=preparar('RP');get.success(fragmento('RP','consulta','',formulario('corregir_vinculo_rp')));
        var formularioAnterior=jQuery('.compras-rectificacion form')[0];
        var post=enviar();post.error();
        comprobar(jQuery('.compras-rectificacion form')[0]===formularioAnterior,'fallo de red conserva el formulario original');
        comprobar(jQuery('#motivo').val()=='Motivo ingresado' && t_operacionCompraIncierta,'fallo de red conserva motivo y bloquea reenvio');
        jQuery('.compras-rectificacion form').triggerHandler('submit');comprobar(!pendientes.length,'resultado incierto no repite POST');
        cerrar();comprobar(!t_rectificacionCompra.abierta,'resultado incierto permite cerrar');
        jQuery('#t_rectificacionPendienteConsulta input').triggerHandler('click');
        comprobar(t_rectificacionCompra.abierta && jQuery('.compras-rectificacion form')[0]===formularioAnterior,'reabrir conserva nodos y datos del formulario');
        jQuery('.compras-rectificacion-aviso input').triggerHandler('click');
        var consulta=siguiente();comprobar(consulta.type=='GET' && consulta.data.t_rectificacion_peticion==dato(post,'t_rectificacion_peticion'),'consulta por la misma peticion sin repetir guardado');
        consulta.success(fragmento('RP','confirmado',dato(post,'t_rectificacion_peticion')));siguiente().success(ficha());cerrar();
        get=preparar('ADJUDICACION');get.success(fragmento('ADJUDICACION','consulta','',formulario('CONFIRMAR_CAMBIO_ADJUDICADO')));post=enviar();
        post.success(fragmento('ADJUDICACION','confirmado',dato(post,'t_rectificacion_peticion'),'',121));
        comprobar(t_operacionCompraIncierta && jQuery('#motivo').val()=='Motivo ingresado','rechaza respuesta de otro requerimiento y conserva datos');
        // Reconciliar para que el siguiente caso pueda empezar en limpio.
        jQuery('.compras-rectificacion-aviso input').triggerHandler('click');siguiente().success(fragmento('ADJUDICACION','error',dato(post,'t_rectificacion_peticion'),formulario('CONFIRMAR_CAMBIO_ADJUDICADO')));cerrar();
        get=preparar('EMPRESA');get.success(fragmento('EMPRESA','consulta','',formulario('revisar','Transcripcion original')));post=enviar();
        post.success(fragmento('EMPRESA','error',dato(post,'t_rectificacion_peticion'),'<div class="portlet-msg-error">Precio invalido</div>'+formulario('revisar','Transcripcion original')));
        comprobar(jQuery('#motivo').val()=='Transcripcion original' && !t_operacionCompraIncierta,'rechazo funcional conserva transcripcion y permite corregir');cerrar();
        get=preparar('RP');get.success(fragmento('RP','consulta','',formulario('corregir_vinculo_rp')));post=enviar();post.success('<html><body>Ingresar al portal</body></html>');
        comprobar(t_operacionCompraIncierta && jQuery('.compras-rectificacion form').length==1,'sesion vencida no borra campos ni aparenta guardado');
        jQuery('.compras-rectificacion-aviso input').triggerHandler('click');siguiente().success(fragmento('RP','error',dato(post,'t_rectificacion_peticion'),formulario('corregir_vinculo_rp')));cerrar();
        get=preparar('RP');get.success(fragmento('RP','consulta','',formulario('corregir_vinculo_rp')));post=enviar();
        post.success(fragmento('RP','confirmado',dato(post,'t_rectificacion_peticion')));siguiente().error();
        comprobar(t_rectificacionCompra.actualizar && t_operacionCompraIncierta,'lectura fallida conserva confirmacion y bloquea nuevas escrituras');
        comprobar(jQuery('.compras-rectificacion-aviso').text().indexOf('se registr')>=0,'lectura fallida distingue guardado de refresco');
        cerrar();jQuery('#t_rectificacionPendienteConsulta input').triggerHandler('click');
        jQuery('.compras-rectificacion-aviso input').triggerHandler('click');var lectura=siguiente();
        comprobar(lectura.url=='/ficha' && !lectura.data,'Actualizar ficha reintenta solo la consulta');
        lectura.success(ficha('ENVIADO A COTIZAR').replace('<td class="compras-celda-rp">58288</td>','<td colspan="2" class="compras-celda-rp-vacia"></td>'));
        comprobar(!jQuery('#t_compras_layout .compras-celda-rp').length && jQuery('#t_estado_visual').val()=='ENVIADO A COTIZAR','desvincular actualiza RP y estado de la cabecera');
        comprobar(!t_rectificacionCompra.actualizar && !t_operacionCompraIncierta,'lectura confirmada libera las acciones');cerrar();
        get=preparar('PRODUCTOS');
        var campos='<form action="/productos" id="t_propuestaProductoForm" class="compras-rectificacion-editor"><input type="hidden" name="t_cmd" value="REVISAR_RENGLON">'+
            '<select id="t_operacionProducto" name="t_operacion_renglon"><option value="ALTA">Agregar</option><option value="BAJA">Quitar</option><option value="SUSTITUCION">Reemplazar</option></select>'+
            '<table><tr class="producto-actual"><td><select id="t_anteriorProducto"><option value="217">Producto actual</option></select></td></tr>'+
            '<tr class="producto-nuevo"><td><input id="cantidad" name="t_cantidad_renglon" value="2"><button type="submit" name="t_buscar_producto_rectificacion" value="SI">Buscar</button></td></tr>'+
            '<tr class="producto-empresa" data-detalle="217"><td><input id="unitario217" value="100"></td></tr></table><input type="submit" value="Revisar"></form>'+
            '<script>'+pruebaProductoScript+'<\/script>';
        get.success(fragmento('PRODUCTOS','consulta','',campos));
        comprobar(jQuery('.producto-actual').css('display')=='none' && !jQuery('#cantidad')[0].disabled,'agregar muestra solo los campos nuevos');
        jQuery('#t_operacionProducto').val('BAJA').trigger('change');
        comprobar(jQuery('#cantidad')[0].disabled && jQuery('.producto-actual').css('display')!='none','quitar oculta y deshabilita los datos nuevos');
        comprobar(jQuery('#unitario217')[0].disabled,'excluye la fila de empresa afectada');
        jQuery('#t_operacionProducto').val('SUSTITUCION').trigger('change');
        comprobar(jQuery('.producto-nuevo').css('display')=='table-row' && jQuery('.producto-actual').css('display')=='table-row','reemplazar conserva las dos filas de la tabla');
        jQuery('#t_anteriorProducto').trigger('change');
        comprobar(jQuery('.producto-nuevo').css('display')=='table-row' && jQuery('.producto-actual').css('display')=='table-row','cambiar el producto actual conserva la alineacion');
        jQuery('#t_operacionProducto').val('ALTA').trigger('change');
        comprobar(jQuery('.producto-actual').css('display')=='none' && jQuery('#t_anteriorProducto')[0].disabled,'agregar excluye el producto anterior al volver de reemplazo');
        jQuery('#t_operacionProducto').val('SUSTITUCION').trigger('change');
        jQuery('button[name="t_buscar_producto_rectificacion"]').triggerHandler('click');
        post=enviar();comprobar(dato(post,'t_buscar_producto_rectificacion')=='SI','Buscar conserva el boton pulsado en el POST');
        post.success(fragmento('PRODUCTOS','revision',dato(post,'t_rectificacion_peticion'),campos+'<div class="compras-rectificacion-revision"><input type="button" class="compras-rectificacion-editar" value="Modificar propuesta"></div>'));
        comprobar(jQuery('.compras-rectificacion-editor').css('display')=='none','revisar separa la propuesta de su confirmacion');
        jQuery('.compras-rectificacion-editar').triggerHandler('click');
        comprobar(jQuery('.compras-rectificacion-editor').css('display')!='none' && !jQuery('.compras-rectificacion-revision').length,'modificar vuelve al mismo formulario');cerrar();
        get=preparar('COTIZACIONES');
        var selector='<select class="compras-proveedor-oferta"><option value="">Seleccione</option><option value="/oferta">Prestador</option></select>';
        var editorOferta='<form action="/rectificar?cmd=RECTIFICAR_COTIZACION" class="compras-oferta-rp">'+
            '<input type="hidden" name="t_cmd" value="RECTIFICAR_COTIZACION"><input type="hidden" name="t_id_prestador" value="22">'+
            '<table><tr><td><select class="compras-estado-oferta" name="t_estado_22_31"><option value="NO_COTIZADO">No cotizado</option><option value="COTIZADO">Cotizado</option></select></td>'+
            '<td><input type="text" name="t_cantidad_22_31" value="2"><input type="text" name="t_importe_22_31" value="5"></td></tr></table>'+
            '<input id="t_iva_22" value="1"><input id="t_iibb_22" value="0"><span class="comparativa-total-presupuesto" data-sufijo="_22"></span>'+
            '<input type="file" name="t_presupuesto_archivo"><input type="submit" value="Guardar cotizacion"></form>';
        get.success(fragmento('COTIZACIONES','consulta','',selector));
        jQuery('.compras-proveedor-oferta').val('/oferta').trigger('change');
        get=siguiente();comprobar(get.type=='GET' && get.url=='/oferta','seleccionar prestador carga su oferta');
        get.success(fragmento('COTIZACIONES','consulta','',selector+editorOferta));
        comprobar(jQuery('input[name="t_cantidad_22_31"]')[0].disabled,'no cotizado excluye cantidades e importes');
        jQuery('.compras-estado-oferta').val('COTIZADO').trigger('change');
        comprobar(!jQuery('input[name="t_cantidad_22_31"]')[0].disabled && jQuery('.comparativa-total-presupuesto').text()=='11,00','cotizado habilita los renglones y recalcula impuestos y total');
        var adjunto=jQuery('.compras-oferta-rp input[type="file"]')[0];
        var archivos=new DataTransfer();
        archivos.items.add(new File(['%PDF-1.4'], 'oferta.pdf', {type:'application/pdf'}));
        adjunto.files=archivos.files;
        var subidas=[];
        window.XMLHttpRequest=function(){
            var solicitud=this;
            this.open=function(metodo,url) { solicitud.url=url;solicitud.metodo=metodo; };
            this.send=function(body) { solicitud.body=body;subidas.push(solicitud); };
        };
        jQuery('.compras-oferta-rp').triggerHandler('submit');
        jQuery('.compras-oferta-rp').triggerHandler('submit');
        comprobar(subidas.length==1 && subidas[0].metodo=='POST' && subidas[0].body.get('t_presupuesto_archivo').name=='oferta.pdf','un unico POST multipart contiene el PDF');
        comprobar(subidas[0].body.get('t_cantidad_22_31')=='2' && subidas[0].body.get('t_estado_22_31')=='COTIZADO','el mismo POST contiene la oferta seleccionada');
        var correlacion=new URL(subidas[0].url).searchParams.get('t_rectificacion_peticion');
        comprobar(!!correlacion,'el identificador del recibo esta disponible antes de procesar el archivo');
        subidas[0].status=200;
        subidas[0].responseText=fragmento('COTIZACIONES','error',correlacion,selector+editorOferta);
        subidas[0].onload();
        comprobar(jQuery('.compras-oferta-rp input[type="file"]')[0]===adjunto && !t_operacionCompraIncierta,'el rechazo conserva el PDF seleccionado para corregir la oferta');
        jQuery('.compras-estado-oferta').val('COTIZADO').trigger('change');
        jQuery('#t_compras_layout').append('<div id="t_listado_presupuestos_requerimiento">Anterior</div>');
        jQuery('.compras-oferta-rp').triggerHandler('submit');
        correlacion=new URL(subidas[1].url).searchParams.get('t_rectificacion_peticion');
        subidas[1].onerror();
        jQuery('.compras-oferta-rp').triggerHandler('submit');
        comprobar(subidas.length==2 && t_operacionCompraIncierta,'resultado incierto bloquea una nueva carga multipart');
        jQuery('.compras-rectificacion-aviso input').triggerHandler('click');
        consulta=siguiente();comprobar(consulta.type=='GET' && consulta.data.t_rectificacion_peticion==correlacion,'el estado se reconcilia por la misma peticion');
        consulta.success(fragmento('COTIZACIONES','confirmado',correlacion));
        siguiente().success(ficha().replace('<div id="t_rectificacionRegion_detalle">','<div id="t_listado_presupuestos_requerimiento">Oferta vigente</div><div id="t_rectificacionRegion_detalle">'));
        comprobar(jQuery('#t_listado_presupuestos_requerimiento').text()=='Oferta vigente','la ficha muestra el presupuesto confirmado');
        cerrar();
        get=preparar('COTIZACIONES');
        var elegirEmpresa='<a href="/cotizacionEmpresa" class="compras-rectificacion-enlace">Agregar cotizacion</a>';
        var formEmpresa='<form class="uniForm compras-rectificacion-oferta-empresa" action="/guardarEmpresa" method="post" enctype="multipart/form-data">'+
            '<input type="hidden" name="t_cmd" value="RECTIFICAR_COTIZACION"><input type="hidden" name="t_id_requerimiento_presupuesto" value="0">'+
            '<input type="hidden" name="t_compras_save_token" value="siguiente"><input type="text" name="t_presupuesto_0_descripcion_empresa">'+
            '<input type="text" name="t_presupuesto_0_empresa_cuit"><input type="text" name="t_presupuesto_0_empresa_sucursal">'+
            '<input type="file" name="t_presupuesto_0"><input type="submit" value="Guardar cotizacion"></form>';
        get.success(fragmento('COTIZACIONES','consulta','',elegirEmpresa));
        jQuery('.compras-rectificacion-enlace').triggerHandler('click');
        get=siguiente();comprobar(get.url.indexOf('/cotizacionEmpresa')>0 && get.type=='GET','el alta de empresa abre su editor');
        get.success(fragmento('COTIZACIONES','consulta','',formEmpresa));
        jQuery('input[name="t_presupuesto_0_descripcion_empresa"]').val('Empresa de prueba');
        jQuery('input[name="t_presupuesto_0_empresa_cuit"]').val('12345678901');
        jQuery('input[name="t_presupuesto_0_empresa_sucursal"]').val('1');
        var pdfEmpresa=jQuery('input[name="t_presupuesto_0"]')[0];pdfEmpresa.files=archivos.files;
        jQuery('.compras-rectificacion-oferta-empresa').triggerHandler('submit');
        var altaEmpresa=subidas[2];
        correlacion=new URL(altaEmpresa.url).searchParams.get('t_rectificacion_peticion');
        comprobar(altaEmpresa.body.get('t_presupuesto_0').name=='oferta.pdf' && altaEmpresa.body.get('t_presupuesto_0_empresa_sucursal')=='1','el POST de empresa incluye PDF y sucursal');
        altaEmpresa.status=200;altaEmpresa.responseText=fragmento('COTIZACIONES','error',correlacion,formEmpresa);
        altaEmpresa.onload();
        comprobar(jQuery('input[name="t_presupuesto_0"]')[0]===pdfEmpresa && jQuery('input[name="t_presupuesto_0_descripcion_empresa"]').val()=='Empresa de prueba' &&
            jQuery('input[name="t_presupuesto_0_empresa_cuit"]').val()=='12345678901' && jQuery('input[name="t_presupuesto_0_empresa_sucursal"]').val()=='1','el rechazo de empresa conserva PDF e identificacion fiscal');
        cerrar();
        comprobar(window.location.href==ubicacion,'ninguna operacion navego ni recargo la pagina');
        comprobar(!pendientes.length,'no quedaron peticiones ni guardados pendientes');
        salida.textContent+='RECTIFICACION_POPUP_UI_OK controles='+pruebas+'\n';
    } catch (error) {
        salida.textContent+='FALLO: '+error.message+'\n';
        throw error;
    } finally { jQuery.ajax=ajaxOriginal;window.XMLHttpRequest=xhrOriginal; }
}
