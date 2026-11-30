<%--
Responsabilidad:
    Renderiza la botonera autorizada del requerimiento según estado y permisos.
Incluido desde:
    requerimiento_compra_acciones_runtime_componente.jsp
Pantallas o estados de uso:
    Alta, edición o consulta según el caller indicado.
Entradas requeridas:
    Variables léxicas preparadas por requerimiento_compra_modelo_vista_componente.jsp o por el caller indicado.
Atributos de request consumidos:
    Ninguno directamente, salvo los accesos request declarados en el cuerpo.
Parámetros consumidos:
    Ninguno directamente; sólo renderiza names y valores del contrato legacy cuando corresponde.
IDs o funciones JavaScript expuestos:
    id_requerimiento_compra, estado_nuevo, reintentar_notificaciones, btnGuardarCompras, btnGuardarCotizacionCompra, btnEnviarCotizarRequerimientoCompra, btnOrdenCompraRequerimientoCompra, btnReintentarCotizacionRequerimientoCompra, btnCrearReclamoPrestacional
Efectos secundarios:
    Sólo modifica el DOM o el modelo JavaScript; no ejecuta persistencia.
--%>
<%@ page import="ar.com.ospim.autorizaciones.services.WebKeysAutorizaciones" %>
<%@ page import="ar.com.ospim.compras.requerimientos.action.RequerimientoCompraRenderActionUtil" %>
<%@ page import="ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraOrdenHelper" %>
<%@ page import="ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraReclamoPrestacional" %>
<%
int botoneraIdRequerimientoActual = req != null ? req.getIdRequerimientoCompra() : 0;
int botoneraEstadoActual = req != null ? req.getEstado() : 0;
String botoneraSectorDescripcionActual =
        req != null
                ? req.getSectorDescripcion()
                : "";

boolean botoneraSectorPermiteReclamoPrestacional =
        WebKeysCompras
                .puedeGenerarReclamoPrestacional(
                        botoneraSectorDescripcionActual
                );

boolean botoneraRequerimientoPersistido =
        req != null && botoneraIdRequerimientoActual > 0;

boolean botoneraTieneRolAnular =
        user != null
        && PermissionUtil.userContainsRole(user, ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper.getRolAbmCompras());

boolean botoneraTieneRolView =
        user != null
        && PermissionUtil.userContainsRole(user, ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper.getRolViewCompras());

boolean botoneraTieneRolCotizar =
        user != null
        && PermissionUtil.userContainsRole(user, ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper.getRolCotizarCompras());

boolean botoneraTieneRolAutorizar =
        user != null
        && PermissionUtil.userContainsRole(user, ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper.getRolAutorizarCompras());

boolean botoneraTieneRolCrearReclamo =
        user != null
        && PermissionUtil.userContainsRole(
                user,
                WebKeysAutorizaciones.ROL_ABM_RECLAM_PREST
        );

boolean botoneraTieneRolVerReclamo =
        user != null
        && (
                botoneraTieneRolCrearReclamo
                || PermissionUtil.userContainsRole(
                        user,
                        WebKeysAutorizaciones
                                .ROL_CONSULTA_RECLAMOS_PRESTACIONALES
                )
        );

Object botoneraPendientesNotificacionAttr =
        renderRequest.getAttribute(
                WebKeysCompras.HAY_PRESTADORES_PENDIENTES_NOTIFICACION
        );

/*
 * Fail closed: el boton solo se muestra cuando el action confirmo mediante
 * la consulta canónica que realmente existen prestadores pendientes.
 */
boolean botoneraHayPrestadoresPendientesNotificacion =
        Boolean.TRUE.equals(
                botoneraPendientesNotificacionAttr
        );

Object botoneraCotizacionesEmpresaAttr =
        renderRequest.getAttribute(
                RequerimientoCompraRenderActionUtil
                        .ATTR_PRESUPUESTOS
        );

boolean botoneraHayCotizacionesEmpresa = false;
int botoneraEmpresasAdjudicadas = 0;
if (botoneraCotizacionesEmpresaAttr instanceof java.util.List) {
    for (Object documentoEmpresa : (java.util.List) botoneraCotizacionesEmpresaAttr) {
        if (documentoEmpresa instanceof ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto) {
            ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto cotizacionEmpresa =
                    (ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto) documentoEmpresa;
            if (cotizacionEmpresa.isActivo() && cotizacionEmpresa.isCotizacionEmpresa()
                    && cotizacionEmpresa.getIdRequerimiento() != null
                    && cotizacionEmpresa.getIdRequerimiento().intValue() == botoneraIdRequerimientoActual) {
                botoneraHayCotizacionesEmpresa = true;
                if (cotizacionEmpresa.isEmpresaAdjudicada()) {
                    botoneraEmpresasAdjudicadas++;
                }
            }
        }
    }
}

Object botoneraRelacionAttr =
        renderRequest.getAttribute(
                WebKeysCompras
                        .RELACION_RECLAMO_PRESTACIONAL_COMPRA
        );

RequerimientoCompraReclamoPrestacional botoneraRelacionReclamo =
        botoneraRelacionAttr
                instanceof RequerimientoCompraReclamoPrestacional
                ? (RequerimientoCompraReclamoPrestacional)
                        botoneraRelacionAttr
                : null;

boolean botoneraConsultaRelacionReclamoOk =
        Boolean.TRUE.equals(
                renderRequest.getAttribute(
                        WebKeysCompras
                                .RELACION_RECLAMO_PRESTACIONAL_CONSULTA_OK
                )
        );

boolean botoneraPuedeEnviarACotizar =
        botoneraRequerimientoPersistido
        && botoneraTieneRolCotizar
        && req.puedeEnviarACotizar();

boolean botoneraPuedePasarAOrdenCompra =
        botoneraRequerimientoPersistido
        && req.isActivo()
        && puedeABM
        && WebKeysCompras.esAutorizado(botoneraEstadoActual)
        && Boolean.TRUE.equals(renderRequest.getAttribute(
                RequerimientoCompraRenderActionUtil.ATTR_PUEDE_CREAR_ORDEN_COMPRA))
        && req.tieneDetalles()
        && (req.esSectorSinCotizacionPrestador()
                ? botoneraEmpresasAdjudicadas == 1
                : botoneraConsultaRelacionReclamoOk
                        && botoneraRelacionReclamo != null
                        && botoneraRelacionReclamo.isVinculado()
                        && RequerimientoCompraOrdenHelper.puedePrepararDetallePrestador(req));

boolean botoneraPuedeVerOrdenCompra =
        botoneraRequerimientoPersistido && req.isActivo()
        && req.isOrdenCompra()
        && Boolean.TRUE.equals(renderRequest.getAttribute(
                RequerimientoCompraRenderActionUtil.ATTR_ORDEN_COMPRA_EMITIDA))
        && ar.com.ospim.compras.requerimientos.action.RequerimientoCompraOrdenAction.puedeConsultar(user);

PortletURL botoneraOrdenCompraURL = renderResponse.createRenderURL();
botoneraOrdenCompraURL.setWindowState(WindowState.MAXIMIZED);
botoneraOrdenCompraURL.setParameter("struts_action", "/compras/orden_compra");
botoneraOrdenCompraURL.setParameter("id_requerimiento_compra", String.valueOf(botoneraIdRequerimientoActual));

boolean botoneraHayDetalles =
        botoneraRequerimientoPersistido
        && req.getDetalles() != null
        && !req.getDetalles().isEmpty();

Object botoneraTokenAutorizacionAttr = renderRequest.getAttribute("COMPRAS_SAVE_TOKEN");
String botoneraTokenAutorizacion = botoneraTokenAutorizacionAttr instanceof String
        ? (String) botoneraTokenAutorizacionAttr : "";
boolean botoneraPuedeEnviarAAutorizar =
        botoneraRequerimientoPersistido
        && botoneraTokenAutorizacion.length() > 0
        && req.isActivo()
        && botoneraTieneRolCotizar
        && (req.isEmpresaReabiertaPorOrden() && botoneraHayDetalles && botoneraHayCotizacionesEmpresa
            || WebKeysCompras.puedeEnviarAAutorizar(
                botoneraEstadoActual,
                botoneraSectorDescripcionActual,
                botoneraHayDetalles,
                botoneraHayCotizacionesEmpresa
        ))
        && (req.esSectorSinCotizacionPrestador()
                ? botoneraEmpresasAdjudicadas == 1
                : botoneraConsultaRelacionReclamoOk
                        && botoneraRelacionReclamo != null
                        && botoneraRelacionReclamo.isVinculado());

boolean botoneraContextoAutorizacionValido =
        botoneraRequerimientoPersistido
        && (req.esSectorSinCotizacionPrestador()
                ? botoneraHayDetalles && botoneraEmpresasAdjudicadas == 1
                : botoneraConsultaRelacionReclamoOk
                        && botoneraRelacionReclamo != null
                        && botoneraRelacionReclamo.isVinculado());

boolean botoneraPuedeAutorizar =
        botoneraRequerimientoPersistido
        && req.isActivo()
        && WebKeysCompras.esParaAutorizar(botoneraEstadoActual)
        && botoneraTieneRolAutorizar
        && botoneraContextoAutorizacionValido;

boolean botoneraPuedeReintentarAutorizacion =
        botoneraRequerimientoPersistido
        && req.isActivo()
        && !req.esSectorSinCotizacionPrestador()
        && WebKeysCompras.esParaAutorizar(botoneraEstadoActual)
        && botoneraTieneRolCotizar
        && botoneraContextoAutorizacionValido
        && botoneraTokenAutorizacion.length() > 0;

boolean botoneraPuedeReintentarCotizacion =
        botoneraRequerimientoPersistido
        && botoneraTieneRolCotizar
        && req.puedeReintentarNotificaciones(
                botoneraHayPrestadoresPendientesNotificacion
        );

boolean botoneraPuedeImprimir =
        botoneraRequerimientoPersistido
        && (botoneraTieneRolView || puedeABM || botoneraTieneRolCotizar
                || botoneraTieneRolAutorizar);

boolean botoneraHayPresupuestoPrestador = false;
if (botoneraCotizacionesEmpresaAttr instanceof java.util.List) {
    for (Object documento : (java.util.List) botoneraCotizacionesEmpresaAttr) {
        if (documento instanceof ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto) {
            ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto presupuestoComparativa =
                    (ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto) documento;
            if (presupuestoComparativa.isActivo() && presupuestoComparativa.isPresupuestoPrestador()) {
                botoneraHayPresupuestoPrestador = true;
            }
        }
    }
}
PortletURL botoneraComparativaURL = renderResponse.createRenderURL();
botoneraComparativaURL.setWindowState(LiferayWindowState.EXCLUSIVE);
botoneraComparativaURL.setParameter("struts_action", "/compras/comparativa");
botoneraComparativaURL.setParameter("id_requerimiento_compra", String.valueOf(botoneraIdRequerimientoActual));

boolean botoneraPuedeCrearReclamoPrestacional =
        botoneraRequerimientoPersistido && req.isActivo()
        && botoneraSectorPermiteReclamoPrestacional
        && WebKeysCompras.esCotizado(botoneraEstadoActual)
        && (puedeABM || botoneraTieneRolCotizar)
        && botoneraTieneRolCrearReclamo
        && botoneraConsultaRelacionReclamoOk
        && botoneraRelacionReclamo == null;

boolean botoneraPuedeVerReclamoPrestacional =
        botoneraRequerimientoPersistido
        && (
                WebKeysCompras.puedeConsultarReclamoPrestacional(
                        botoneraEstadoActual
                )
        )
        && (
                botoneraTieneRolView
                || puedeABM
                || botoneraTieneRolCotizar
                || botoneraTieneRolAnular
                || botoneraTieneRolAutorizar
        )
        && botoneraTieneRolVerReclamo
        && botoneraConsultaRelacionReclamoOk
        && botoneraRelacionReclamo != null
        && botoneraRelacionReclamo.isVinculado();

String botoneraAvisoReclamo = null;
if (botoneraRequerimientoPersistido && req.isActivo()
        && botoneraConsultaRelacionReclamoOk && botoneraRelacionReclamo != null
        && (botoneraTieneRolVerReclamo || botoneraTieneRolCrearReclamo)) {
    if (WebKeysCompras.VINCULO_RECLAMO_BAJA.equals(botoneraRelacionReclamo.getEstado())
            && (WebKeysCompras.esACotizar(botoneraEstadoActual)
                || WebKeysCompras.esCotizado(botoneraEstadoActual)
                || WebKeysCompras.esReclamoRP(botoneraEstadoActual))) {
        botoneraAvisoReclamo = "Baja de RP pendiente de revisión para volver a cotizar";
    } else if (WebKeysCompras.esCotizado(botoneraEstadoActual)
            && !botoneraRelacionReclamo.isVinculado()) {
        if (botoneraRelacionReclamo.isReservado()) {
            botoneraAvisoReclamo = "Creación de reclamo en proceso";
        } else if (botoneraRelacionReclamo.isError()) {
            botoneraAvisoReclamo = "Reclamo creado: vinculación pendiente";
        } else {
            botoneraAvisoReclamo = "Vínculo de RP pendiente de revisión";
        }
    }
}

PortletURL botoneraCambiarEstadoURL = renderResponse.createActionURL();
botoneraCambiarEstadoURL.setWindowState(WindowState.MAXIMIZED);
botoneraCambiarEstadoURL.setParameter("struts_action", "/compras/cambiar_estado_requerimiento");

PortletURL botoneraReclamoPrestacionalURL =
        renderResponse.createActionURL();
botoneraReclamoPrestacionalURL.setWindowState(
        WindowState.MAXIMIZED
);
botoneraReclamoPrestacionalURL.setParameter(
        "struts_action",
        "/compras/iniciar_reclamo_prestacional"
);

// Como la vista de orden medica, la respuesta exclusiva evita renderizar otra vista del portlet.
String botoneraAccionAutorizacion = null;
String botoneraAccionAviso = null;
String botoneraFichaAutorizada = null;
if (botoneraPuedeAutorizar) {
    LiferayPortletURL botoneraAutorizarURL = (LiferayPortletURL) renderResponse.createActionURL();
    botoneraAutorizarURL.setEscapeXml(false);
    botoneraAutorizarURL.setWindowState(LiferayWindowState.EXCLUSIVE);
    botoneraAutorizarURL.setParameter("struts_action", "/compras/cambiar_estado_requerimiento");
    botoneraAutorizarURL.setParameter("compras_respuesta_autorizacion", "true");
    botoneraAccionAutorizacion = HtmlUtil.escape(botoneraAutorizarURL.toString());
}
if (botoneraPuedeEnviarAAutorizar || botoneraPuedeReintentarAutorizacion) {
    LiferayPortletURL botoneraAvisoURL = (LiferayPortletURL) renderResponse.createActionURL();
    botoneraAvisoURL.setEscapeXml(false);
    botoneraAvisoURL.setWindowState(LiferayWindowState.EXCLUSIVE);
    botoneraAvisoURL.setParameter("struts_action", "/compras/cambiar_estado_requerimiento");
    botoneraAvisoURL.setParameter("compras_operacion_aviso",
            botoneraPuedeEnviarAAutorizar ? "enviar_a_autorizar" : "reintentar_aviso");
    botoneraAccionAviso = HtmlUtil.escape(botoneraAvisoURL.toString());
}
if (botoneraPuedeAutorizar || botoneraPuedeEnviarAAutorizar || botoneraPuedeReintentarAutorizacion) {
    LiferayPortletURL botoneraFichaAutorizadaURL = (LiferayPortletURL) renderResponse.createRenderURL();
    botoneraFichaAutorizadaURL.setEscapeXml(false);
    botoneraFichaAutorizadaURL.setWindowState(WindowState.MAXIMIZED);
    botoneraFichaAutorizadaURL.setParameter("struts_action", "/compras/ver_requerimiento");
    botoneraFichaAutorizadaURL.setParameter("id_requerimiento_compra", String.valueOf(botoneraIdRequerimientoActual));
    botoneraFichaAutorizada = HtmlUtil.escape(botoneraFichaAutorizadaURL.toString());
}

String botoneraEnviarCotizarFormId =
        namespaceCompra + "enviarCotizarRequerimientoCompraForm";
String botoneraAutorizacionFormId =
        namespaceCompra + "autorizacionRequerimientoCompraForm";
String botoneraReintentarCotizacionFormId =
        namespaceCompra + "reintentarCotizacionRequerimientoCompraForm";
String botoneraReintentarAutorizacionFormId =
        namespaceCompra + "reintentarAutorizacionRequerimientoCompraForm";
String botoneraReclamoPrestacionalFormId =
        namespaceCompra + "reclamoPrestacionalCompraForm";
%>

<% if (botoneraPuedeEnviarACotizar) { %>
    <form action="<%= botoneraCambiarEstadoURL.toString() %>"
          method="post"
          id="<%= botoneraEnviarCotizarFormId %>"
          style="display:none;">
        <input type="hidden"
               name="<portlet:namespace />id_requerimiento_compra"
               value="<%= String.valueOf(botoneraIdRequerimientoActual) %>" />
        <input type="hidden"
               name="<portlet:namespace />estado_nuevo"
               value="<%= String.valueOf(ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper.getEstadoACotizar()) %>" />
    </form>
<% } %>

<% if (botoneraPuedeEnviarAAutorizar || botoneraPuedeAutorizar) { %>
    <form action="<%= botoneraPuedeAutorizar ? botoneraAccionAutorizacion : botoneraAccionAviso %>"
          method="post"
          <% if (botoneraPuedeAutorizar) { %>
          data-compras-ficha-autorizada="<%= botoneraFichaAutorizada %>"
          data-compras-operacion="autorizar"
          <% } else { %>
          data-compras-ficha-aviso="<%= botoneraFichaAutorizada %>"
          data-compras-operacion="enviar_a_autorizar"
          <% } %>
          id="<%= botoneraAutorizacionFormId %>"
          style="display:none;">
        <% if (botoneraPuedeEnviarAAutorizar && botoneraTokenAutorizacion.length() > 0) { %>
        <input type="hidden" name="<portlet:namespace />compras_save_token"
               value="<%= HtmlUtil.escape(botoneraTokenAutorizacion) %>" />
        <% } %>
        <input type="hidden"
               name="<portlet:namespace />id_requerimiento_compra"
               value="<%= String.valueOf(botoneraIdRequerimientoActual) %>" />
        <input type="hidden"
               name="<portlet:namespace />estado_nuevo"
               value="<%= botoneraPuedeAutorizar
                       ? ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper.getEstadoAutorizado()
                       : ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper.getEstadoParaAutorizar() %>" />
    </form>
<% } %>

<% if (botoneraPuedeReintentarAutorizacion) { %>
    <form action="<%= botoneraAccionAviso %>" method="post"
          data-compras-ficha-aviso="<%= botoneraFichaAutorizada %>"
          data-compras-operacion="reintentar_aviso"
          id="<%= botoneraReintentarAutorizacionFormId %>" style="display:none;">
        <input type="hidden" name="<portlet:namespace />estado_nuevo" value="0" />
        <input type="hidden" name="<portlet:namespace />id_requerimiento_compra"
               value="<%= String.valueOf(botoneraIdRequerimientoActual) %>" />
        <input type="hidden" name="<portlet:namespace />reintentar_autorizacion" value="true" />
        <input type="hidden" name="<portlet:namespace />confirmar_reintento_autorizacion" value="SI" />
        <input type="hidden" name="<portlet:namespace />compras_save_token"
               value="<%= HtmlUtil.escape(botoneraTokenAutorizacion) %>" />
    </form>
<% } %>

<% if (botoneraPuedeReintentarCotizacion) { %>
    <form action="<%= botoneraCambiarEstadoURL.toString() %>"
          method="post"
          id="<%= botoneraReintentarCotizacionFormId %>"
          style="display:none;">
        <input type="hidden"
               name="<portlet:namespace />id_requerimiento_compra"
               value="<%= String.valueOf(botoneraIdRequerimientoActual) %>" />
        <input type="hidden"
               name="<portlet:namespace />reintentar_notificaciones"
               value="true" />
    </form>
<% } %>

<% if (botoneraPuedeCrearReclamoPrestacional
        || botoneraPuedeVerReclamoPrestacional) { %>
    <form action="<%= botoneraReclamoPrestacionalURL.toString() %>"
          method="post"
          target="_blank"
          id="<%= botoneraReclamoPrestacionalFormId %>"
          style="display:none;">
        <input type="hidden"
               name="<portlet:namespace />id_requerimiento_compra"
               value="<%= String.valueOf(botoneraIdRequerimientoActual) %>" />
    </form>
<% } %>

<% if (botoneraPuedeAutorizar) { %>
<div class="portlet-msg-info">
    Revise el detalle y las cotizaciones del requerimiento antes de autorizar.
</div>
<% } %>

<div class="compras-seccion compras-seccion-botonera">
<table class="lfr-table">
    <tr>
        <td class="compras-botonera-acciones">
            <% if (botoneraPuedeEnviarAAutorizar || botoneraPuedeAutorizar) { %>
                <input type="button"
                       id="<portlet:namespace />btnAutorizacionRequerimientoCompra"
                       value="<%= botoneraPuedeAutorizar ? "Autorizar" : "Enviar a Autorizar" %>"
                       onClick="return <%= namespaceCompra %>cambiarEstadoRequerimientoCompra(
                               '<%= botoneraAutorizacionFormId %>',
                               '<portlet:namespace />btnAutorizacionRequerimientoCompra',
                               '<%= botoneraPuedeAutorizar
                                       ? "Confirma autorizar el requerimiento?"
                                       : "Confirma enviar el requerimiento a autorizar?" %>',
                               '<%= botoneraPuedeAutorizar ? "Autorizando..." : "Enviando..." %>'
                       );" />
            <% } %>

            <% if (botoneraPuedeReintentarAutorizacion) { %>
                <input type="button"
                       id="<portlet:namespace />btnReintentarAutorizacionRequerimientoCompra"
                       value="Reintentar aviso de autorizaci&#243;n"
                       onClick="return <%= namespaceCompra %>cambiarEstadoRequerimientoCompra(
                               '<%= botoneraReintentarAutorizacionFormId %>',
                               '<portlet:namespace />btnReintentarAutorizacionRequerimientoCompra',
                               'Verifico que no hubo otro envio de este aviso y confirmo reintentar la notificacion de autorizacion. El estado no cambiara.',
                               'Enviando...'
                       );" />
            <% } %>

            <% if (modoEditable && puedeEditarEstructuraPantalla) { %>
                <input type="button"
                       id="<portlet:namespace />btnGuardarCompras"
                       value="Guardar"
                       onClick="return <%= namespaceCompra %>guardar();" />
            <% } %>

            <% if (modoEditable && puedeEditarCotizacionPantalla) { %>
                <input type="button"
                       id="<portlet:namespace />btnGuardarCotizacionCompra"
                       value="Guardar cotizaci&#243;n"
                       onClick="return <%= namespaceCompra %>guardarCotizacion();" />
            <% } %>

            <%--
                No se muestra Editar dentro de la vista.
                La edicion continua disponible en el menu de acciones del
                listado, respetando la observación funcional más reciente.
            --%>

            <% if (botoneraPuedeEnviarACotizar) { %>
                <input type="button"
                       id="<portlet:namespace />btnEnviarCotizarRequerimientoCompra"
                       value="Enviar a Cotizar"
                       onClick="return <%= namespaceCompra %>cambiarEstadoRequerimientoCompra(
                               '<%= botoneraEnviarCotizarFormId %>',
                               '<portlet:namespace />btnEnviarCotizarRequerimientoCompra',
                               '\u00bfConfirma enviar a Cotizar a los prestadores habilitados?',
                               'Notificando...'
                       );" />
            <% } %>

            <% if (botoneraPuedePasarAOrdenCompra) { %>
                <input type="button" id="<portlet:namespace />btnOrdenCompraRequerimientoCompra"
                       value="Crear Orden de Compra"
                       onclick="return <portlet:namespace />crearOrdenCompraDirecta(this);" />
            <% } else if (botoneraPuedeVerOrdenCompra) { %>
                <input type="button" id="<portlet:namespace />btnOrdenCompraRequerimientoCompra"
                       value="Ver Orden de Compra"
                       onclick="window.location.href='<%= botoneraOrdenCompraURL.toString() %>';" />
            <% } %>

            <% if (botoneraPuedeReintentarCotizacion) { %>
                <input type="button"
                       id="<portlet:namespace />btnReintentarCotizacionRequerimientoCompra"
                       value="Notificar prestadores pendientes"
                       onClick="return <%= namespaceCompra %>cambiarEstadoRequerimientoCompra(
                               '<%= botoneraReintentarCotizacionFormId %>',
                               '<portlet:namespace />btnReintentarCotizacionRequerimientoCompra',
                               '\u00bfConfirma notificar nuevamente a los prestadores pendientes?',
                               'Notificando...'
                       );" />
            <% } %>

            <% if (botoneraPuedeImprimir && botoneraHayPresupuestoPrestador) { %>
                <input type="button" id="<portlet:namespace />btnCrearComparativa"
                       value="Ver Comparativa"
                       onclick="return <portlet:namespace />abrirComparativaCompra();" />
            <% } %>

            <% if (botoneraPuedeCrearReclamoPrestacional) { %>
                <input type="button"
                       id="<portlet:namespace />btnCrearReclamoPrestacional"
                       value="Crear Reclamo Prestacional"
                       onClick="document.getElementById('<%= botoneraReclamoPrestacionalFormId %>').submit(); return false;" />
            <% } %>

            <% if (botoneraPuedeVerReclamoPrestacional) { %>
                <input type="button"
                       id="<portlet:namespace />btnVerReclamoPrestacional"
                       value="Ver Reclamo Prestacional"
                       onClick="document.getElementById('<%= botoneraReclamoPrestacionalFormId %>').submit(); return false;" />
            <% } %>

            <% if (botoneraAvisoReclamo != null) { %>
                <input type="button"
                       value="<%= botoneraAvisoReclamo %>"
                       disabled="disabled" />
            <% } %>

            <% if (botoneraPuedeImprimir) { %>
                <input type="button"
                       id="<portlet:namespace />btnImprimirRequerimientoCompra"
                       value="Imprimir PDF"
                       onClick="return <%= namespaceCompra %>imprimirRequerimientoCompra();" />
            <% } %>

            <input type="button"
                   id="<portlet:namespace />btnVolverCompras"
                   class="compras-btn-volver"
                   value="Volver"
                   onClick="window.location.href='<%= volverURL.toString() %>';" />
        </td>
    </tr>
</table>
</div>

<iframe id="<portlet:namespace />iframeImpresionRequerimientoCompra"
        name="<portlet:namespace />iframeImpresionRequerimientoCompra"
        style="position:absolute; width:0; height:0; border:0; visibility:hidden;">
</iframe>

<script type="text/javascript">
    function <portlet:namespace />crearOrdenCompraDirecta(boton) {
        if (!boton || boton.disabled) { return false; }
        boton.disabled = true;
        boton.value = 'Abriendo...';
        try {
            window.location.href = '<%= botoneraOrdenCompraURL.toString() %>';
        } catch (e) {
            boton.disabled = false;
            boton.value = 'Crear Orden de Compra';
            alert('No se pudo abrir el formulario de Orden de Compra.');
        }
        return false;
    }

    var <portlet:namespace />popupComparativaCompra = null;

    function <portlet:namespace />abrirComparativaCompra() {
        if (<portlet:namespace />popupComparativaCompra != null) {
            Liferay.Popup.close(<portlet:namespace />popupComparativaCompra);
        }
        <portlet:namespace />popupComparativaCompra = Liferay.Popup({
            title: 'Comparativa de presupuestos',
            modal: true,
            width: 1050
        });
        jQuery(<portlet:namespace />popupComparativaCompra).load(
                '<%= botoneraComparativaURL.toString() %>');
        return false;
    }

    function <%= namespaceCompra %>cambiarEstadoRequerimientoCompra(formId, botonId, mensajeConfirmacion, textoProcesando) {
        var form = document.getElementById(formId);
        var btn = document.getElementById(botonId);

        if (btn && btn.disabled) {
            return false;
        }

        if (!form) {
            alert('No se pudo preparar el cambio de estado del requerimiento.');
            return false;
        }

        if (<portlet:namespace />enviandoOperacionCompra || <portlet:namespace />operacionCompraIncierta || !confirm(mensajeConfirmacion)) {
            return false;
        }

        var textoOriginal = btn ? btn.value : '';

        if (btn) {
            btn.disabled = true;
            btn.value = textoProcesando;
        }

        return <portlet:namespace />enviarOperacionCompra(form, {
            alError: function() {
                if (btn) {
                    btn.disabled = !!form.comprasResultadoIncierto;
                    btn.value = textoOriginal;
                }
            }
        });
    }

    function <%= namespaceCompra %>imprimirRequerimientoCompra() {
    
        var id = jQuery('#<portlet:namespace />requerimiento_id_visual').val();
        window.location.href =
            "/pdfservlet/?accion=requerimientoCompra&id_requerimiento="+ id;
        
        return false;
    }
</script>
