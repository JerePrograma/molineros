/* Ejecuta el JavaScript productivo con DOM/jQuery/Popup reales. Solo se simula ajax. */
function ejecutarPruebasRectificacion() {
    var salida = document.getElementById('resultado');
    var pruebas = 0;
    var ajaxOriginal = jQuery.ajax;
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
    function enviar() { jQuery('.compras-rectificacion form').triggerHandler('submit');return siguiente(); }
    function cerrar() { jQuery('.compras-rectificacion-cerrar').triggerHandler('click'); }
    salida.textContent='';
    // No inicia peticiones de negocio; cada caso entrega una respuesta controlada.
    jQuery.ajax = function(opciones) { pendientes.push(opciones); };
    try {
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
        var get=preparar('RP');get.success(fragmento('RP','consulta','',formulario('corregir_vinculo_rp')));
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
        jQuery('button[name="t_buscar_producto_rectificacion"]').triggerHandler('click');
        post=enviar();comprobar(dato(post,'t_buscar_producto_rectificacion')=='SI','Buscar conserva el boton pulsado en el POST');
        post.success(fragmento('PRODUCTOS','revision',dato(post,'t_rectificacion_peticion'),campos+'<div class="compras-rectificacion-revision"><input type="button" class="compras-rectificacion-editar" value="Modificar propuesta"></div>'));
        comprobar(jQuery('.compras-rectificacion-editor').css('display')=='none','revisar separa la propuesta de su confirmacion');
        jQuery('.compras-rectificacion-editar').triggerHandler('click');
        comprobar(jQuery('.compras-rectificacion-editor').css('display')!='none' && !jQuery('.compras-rectificacion-revision').length,'modificar vuelve al mismo formulario');cerrar();
        comprobar(window.location.href==ubicacion,'ninguna operacion navego ni recargo la pagina');
        comprobar(!pendientes.length,'no quedaron peticiones ni guardados pendientes');
        salida.textContent+='RECTIFICACION_POPUP_UI_OK controles='+pruebas+'\n';
    } catch (error) {
        salida.textContent+='FALLO: '+error.message+'\n';
        throw error;
    } finally { jQuery.ajax=ajaxOriginal; }
}
