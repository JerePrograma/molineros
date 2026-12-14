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

PortletURL botoneraEditarURL = (PortletURL) request.getAttribute("compras.requerimiento.editarURL");
boolean botoneraPuedeGestionarCotizaciones = botoneraRequerimientoPersistido
        && Boolean.TRUE.equals(request.getAttribute("compras.requerimiento.soloLecturaSolicitada"))
        && Boolean.TRUE.equals(request.getAttribute("compras.requerimiento.puedeCotizar"))
        && (ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper.puedeRegistrarOferta(user, req)
            || (req.esSectorSinCotizacionPrestador()
                ? req.puedeAdministrarPresupuestos() : req.puedeEditarCotizacion()));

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
        request.getAttribute("compras.tokenRevisionOC") == null
        && botoneraRequerimientoPersistido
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
        && botoneraTokenAutorizacion.length() > 0
        && Boolean.TRUE.equals(renderRequest.getAttribute("compras.requerimiento.avisoAutorizacionSinReserva"));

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
LiferayPortletURL botoneraCambioAdjudicadoURL = (LiferayPortletURL) renderResponse.createRenderURL();
botoneraCambioAdjudicadoURL.setEscapeXml(false);
botoneraCambioAdjudicadoURL.setWindowState(LiferayWindowState.EXCLUSIVE);
botoneraCambioAdjudicadoURL.setParameter("rectificacion_popup", "1");
botoneraCambioAdjudicadoURL.setParameter("struts_action", "/compras/comparativa");
botoneraCambioAdjudicadoURL.setParameter("cambio_adjudicado", "1");
botoneraCambioAdjudicadoURL.setParameter("id_requerimiento_compra", String.valueOf(botoneraIdRequerimientoActual));
boolean rectificarOferta = ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper.puedeRegistrarOferta(user, req);
boolean rectificarAdjudicado = botoneraRequerimientoPersistido && botoneraTieneRolAnular
        && !req.esSectorSinCotizacionPrestador() && req.getIdPrestadorAdjudicadoInt() > 0;
boolean rectificarEmpresa = botoneraRequerimientoPersistido && botoneraTieneRolAnular
        && req.esSectorSinCotizacionPrestador() && botoneraEmpresasAdjudicadas == 1;
boolean rectificarArticulos = botoneraRequerimientoPersistido && puedeABM && req.isActivo() && !req.isAnulado()
        && ((botoneraRelacionReclamo != null && botoneraRelacionReclamo.isVinculado()) || req.isCotizado() || req.isOrdenCompra()
            || WebKeysCompras.esParaAutorizar(req.getEstado()) || WebKeysCompras.esAutorizado(req.getEstado()));
boolean corregirVinculo = Boolean.TRUE.equals(renderRequest.getAttribute("compras.puedeCorregirVinculoRp"));
boolean guardarRpActual = corregirVinculo && mostrarGuardarRpActual(req, botoneraRelacionReclamo, botoneraConsultaRelacionReclamoOk);
boolean rectificarAdjuntos = botoneraRequerimientoPersistido && req.isActivo() && !req.isAnulado()
        && ar.com.ospim.compras.requerimientos.helper.EditarRequerimientoCompraHelper.puedeRepararExpediente(user);
LiferayPortletURL actualizarFichaRectificacionURL = (LiferayPortletURL)renderResponse.createRenderURL();
actualizarFichaRectificacionURL.setEscapeXml(false);
actualizarFichaRectificacionURL.setWindowState(LiferayWindowState.EXCLUSIVE);
actualizarFichaRectificacionURL.setParameter("struts_action", Boolean.TRUE.equals(request.getAttribute("compras.requerimiento.modoEditable"))
        ? "/compras/editar_requerimiento" : "/compras/ver_requerimiento");
actualizarFichaRectificacionURL.setParameter("id_requerimiento_compra", String.valueOf(botoneraIdRequerimientoActual));
boolean botoneraPuedeVerComparativa = botoneraPuedeImprimir
        && (botoneraHayPresupuestoPrestador || !req.esSectorSinCotizacionPrestador()
                && botoneraConsultaRelacionReclamoOk && botoneraRelacionReclamo != null
                && botoneraRelacionReclamo.isVinculado());
LiferayPortletURL botoneraComparativaURL = (LiferayPortletURL) renderResponse.createRenderURL();
botoneraComparativaURL.setEscapeXml(false);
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

boolean botoneraPuedeRecuperarBaja = Boolean.TRUE.equals(renderRequest.getAttribute("compras.puedeRecuperarBajaRp"))
        && botoneraTokenAutorizacion.length() > 0;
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

<% if (guardarRpActual) { %>
    <div class="portlet-msg-info">El RP N&deg; <%= botoneraRelacionReclamo.getIdReclamoPrestacionalInt() %> ya est&aacute; vinculado.
        Para conservarlo y pasar el requerimiento a RECLAMO (RP), elija <strong>Rectificar &rarr; Guardar RP actual</strong>.
        Si desea retirar la adjudicaci&oacute;n y volver a cotizar, gestione la baja del RP desde Autorizaciones.</div>
<% } else if (puedeABM && botoneraConsultaRelacionReclamoOk && botoneraRelacionReclamo != null
        && botoneraRelacionReclamo.isVinculado() && !WebKeysCompras.esOrdenCompra(botoneraEstadoActual)
        && botoneraRelacionReclamo.getIdReclamoPrestacionalInt() > 0) { %>
    <div class="portlet-msg-info">Para volver a cotizar, gestione la baja del RP N&deg;
        <%= botoneraRelacionReclamo.getIdReclamoPrestacionalInt() %> desde Autorizaciones.</div>
<% } %>
<% if (botoneraPuedeRecuperarBaja) { %>
<form action="<%= botoneraCambiarEstadoURL.toString() %>" method="post"
      onsubmit="if (this.enviando) return false; if (!confirm('&iquest;Confirma volver a cotizar el requerimiento N&deg; <%= botoneraIdRequerimientoActual %>? Se archivar&aacute; el v&iacute;nculo con el RP N&deg; <%= botoneraRelacionReclamo.getIdReclamoPrestacionalInt() %> y se liberar&aacute; la adjudicaci&oacute;n anterior.')) return false; this.enviando = true; this.elements['<portlet:namespace />confirmarRecuperacion'].disabled = true;">
    <fieldset class="block-labels">
        <legend>RP N&deg; <%= botoneraRelacionReclamo.getIdReclamoPrestacionalInt() %> dado de baja</legend>
        <input type="hidden" name="<portlet:namespace />cmd" value="recuperar_baja_rp" />
        <input type="hidden" name="<portlet:namespace />id_requerimiento_compra" value="<%= botoneraIdRequerimientoActual %>" />
        <input type="hidden" name="<portlet:namespace />id_reclamo_prestacional" value="<%= botoneraRelacionReclamo.getIdReclamoPrestacionalInt() %>" />
        <input type="hidden" name="<portlet:namespace />estado_revisado" value="<%= botoneraEstadoActual %>" />
        <input type="hidden" name="<portlet:namespace />compras_save_token" value="<%= HtmlUtil.escape(botoneraTokenAutorizacion) %>" />
        <input type="submit" name="<portlet:namespace />confirmarRecuperacion" value="Volver a cotizar" />
    </fieldset>
</form>
<% } %>
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_revision_originales.jspf" %>
<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_vinculo_rp.jspf" %>
<% if (renderRequest.getAttribute("reparacionAdjudicadoPendiente") != null) { %>
    <div class="portlet-msg-info"><%= HtmlUtil.escape(String.valueOf(renderRequest.getAttribute("reparacionAdjudicadoPendiente"))) %></div>
<% } %>
<%
Integer rpParaAdjudicar = (Integer) renderRequest.getAttribute("reparacionAdjudicadoRp");
java.util.List<ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto> ofertasParaAdjudicar =
        (java.util.List<ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto>)
                renderRequest.getAttribute("reparacionAdjudicadoPresupuestos");
if (puedeABM && rpParaAdjudicar != null && ofertasParaAdjudicar != null
        && !ofertasParaAdjudicar.isEmpty() && botoneraTokenAutorizacion.length() > 0) {
    PortletURL adjudicarRpURL = renderResponse.createActionURL();
    adjudicarRpURL.setWindowState(WindowState.MAXIMIZED);
    adjudicarRpURL.setParameter("struts_action", "/compras/editar_requerimiento");
%>
    <form action="<%= adjudicarRpURL.toString() %>" method="post"
          onsubmit="this.elements['<portlet:namespace />repararAdjudicadoBoton'].disabled=true;">
        <fieldset class="block-labels">
            <legend>Completar adjudicaci&oacute;n del RP <%= rpParaAdjudicar %></legend>
            <input type="hidden" name="<portlet:namespace />cmd" value="repararAdjudicadoRP" />
            <input type="hidden" name="<portlet:namespace />id_requerimiento_compra" value="<%= botoneraIdRequerimientoActual %>" />
            <input type="hidden" name="<portlet:namespace />id_reclamo_prestacional" value="<%= rpParaAdjudicar %>" />
            <input type="hidden" name="<portlet:namespace />compras_save_token" value="<%= HtmlUtil.escape(botoneraTokenAutorizacion) %>" />
            <input type="hidden" name="<portlet:namespace />respaldo_adjudicado_huella" value="<%= HtmlUtil.escape((String) renderRequest.getAttribute("reparacionAdjudicadoHuella")) %>" />
            <label for="<portlet:namespace />presupuestoAdjudicadoRP">Presupuesto adjudicado</label>
            <select id="<portlet:namespace />presupuestoAdjudicadoRP" name="<portlet:namespace />id_requerimiento_presupuesto">
                <option value="">Seleccione el presupuesto</option>
                <% for (ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto oferta : ofertasParaAdjudicar) { %>
                    <option value="<%= oferta.getIdRequerimientoPresupuesto() %>"><%= HtmlUtil.escape(oferta.getDescripcionPrestador()) %> (presupuesto <%= oferta.getIdRequerimientoPresupuesto() %>)</option>
                <% } %>
            </select>
            <label for="<portlet:namespace />verifiquePresupuestoAdjudicado">
                <input type="checkbox" id="<portlet:namespace />verifiquePresupuestoAdjudicado" name="<portlet:namespace />respaldo_adjudicado_verificado" value="1" />
                Abr&iacute; el presupuesto y cotej&eacute; el prestador, las prestaciones y sus importes con el RP.
            </label>
            <input type="submit" name="<portlet:namespace />repararAdjudicadoBoton" value="Completar adjudicaci&oacute;n" />
        </fieldset>
    </form>
<% } %>

<% if (puedeABM && botoneraRequerimientoPersistido && req.isActivo()
        && !req.esSectorSinCotizacionPrestador() && WebKeysCompras.esCotizado(botoneraEstadoActual)
        && botoneraConsultaRelacionReclamoOk && botoneraRelacionReclamo == null
        && botoneraTokenAutorizacion.length() > 0) {
    java.util.Date fechaCierre = req.getModiFecha() != null ? req.getModiFecha() : req.getAltaFecha();
    if (fechaCierre instanceof java.sql.Timestamp) { %>
    <form action="<%= botoneraCambiarEstadoURL.toString() %>" method="post"
          onsubmit="if (!confirm('Volver a cotizar este requerimiento y retirar la adjudicaci&oacute;n vigente?')) { return false; } this.elements['<portlet:namespace />confirmarReaperturaCotizacion'].disabled=true;">
        <fieldset class="block-labels">
            <legend>Volver a cotizar</legend>
            <input type="hidden" name="<portlet:namespace />cmd" value="reabrirCotizacion" />
            <input type="hidden" name="<portlet:namespace />id_requerimiento_compra" value="<%= botoneraIdRequerimientoActual %>" />
            <input type="hidden" name="<portlet:namespace />compras_save_token" value="<%= HtmlUtil.escape(botoneraTokenAutorizacion) %>" />
            <input type="hidden" name="<portlet:namespace />revision_cotizacion" value="<%= HtmlUtil.escape(fechaCierre.toString()) %>" />
            <p>Se retirar&aacute; la adjudicaci&oacute;n vigente y podr&aacute; revisar las ofertas y elegir otro ganador.
                Se conservar&aacute;n los presupuestos recibidos.</p>
            <label for="<portlet:namespace />motivoReaperturaCotizacion">Motivo de la reapertura</label>
            <input type="text" id="<portlet:namespace />motivoReaperturaCotizacion"
                   name="<portlet:namespace />motivo_reapertura" maxlength="500" size="60" />
            <input type="submit" name="<portlet:namespace />confirmarReaperturaCotizacion" value="Volver a cotizar" />
        </fieldset>
    </form>
<%  }
} %>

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
        <% if (botoneraPuedeAutorizar) { %>
        <input type="hidden" name="<portlet:namespace />revision_autorizacion"
               value="<%= renderRequest.getAttribute("compras.revisionAutorizacion") == null ? "-1" : renderRequest.getAttribute("compras.revisionAutorizacion").toString() %>" />
        <% } %>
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

            <% if (botoneraPuedeGestionarCotizaciones) { %>
                <input type="button" id="<portlet:namespace />btnGestionarCotizaciones"
                       value="Gestionar cotizaciones"
                       onclick="window.location.href='<%= botoneraEditarURL.toString() %>';" />
            <% } %>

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

            <% if (rectificarOferta || rectificarAdjudicado || rectificarEmpresa || rectificarArticulos || corregirVinculo || rectificarAdjuntos) { %>
            <span class="compras-menu-rectificar" onkeydown="if (event.keyCode == 27) return <portlet:namespace />mostrarMenuRectificar(false, true);">
                <button type="button" id="<portlet:namespace />btnRectificar" aria-expanded="false"
                        aria-controls="<portlet:namespace />opcionesRectificar"
                        onclick="return <portlet:namespace />mostrarMenuRectificar(this.getAttribute('aria-expanded') != 'true', true);">Rectificar <span aria-hidden="true">&#9662;</span></button>
                <span id="<portlet:namespace />opcionesRectificar" class="compras-opciones-rectificar"
                      role="group" aria-labelledby="<portlet:namespace />btnRectificar" style="display:none;">
            <% if (rectificarOferta) {
                LiferayPortletURL rectificarCotizacionesURL = (LiferayPortletURL) renderResponse.createRenderURL();
                rectificarCotizacionesURL.setEscapeXml(false);
                rectificarCotizacionesURL.setWindowState(LiferayWindowState.EXCLUSIVE);
                rectificarCotizacionesURL.setParameter("struts_action", req.esSectorSinCotizacionPrestador()
                        ? "/compras/rectificar_empresa_adjudicada" : "/compras/comparativa");
                rectificarCotizacionesURL.setParameter("rectificacion_popup", "1");
                rectificarCotizacionesURL.setParameter("rectificar_cotizaciones", "1");
                rectificarCotizacionesURL.setParameter("id_requerimiento_compra", String.valueOf(botoneraIdRequerimientoActual));
            %>
                <input type="button" value="Rectificar cotizaciones"
                       data-url="<%= HtmlUtil.escape(rectificarCotizacionesURL.toString()) %>"
                       data-operacion="COTIZACIONES" data-requerimiento="<%= botoneraIdRequerimientoActual %>"
                       data-consulta="<%= HtmlUtil.escape(actualizarFichaRectificacionURL.toString()) %>"
                       onclick="return <portlet:namespace />abrirRectificacionCompra(this);" />
            <% } %>
            <% if (rectificarAdjudicado) { %>
                <input type="button" id="<portlet:namespace />btnCambiarAdjudicatario"
                       value="Rectificar adjudicaci&oacute;n"
                       data-url="<%= HtmlUtil.escape(botoneraCambioAdjudicadoURL.toString()) %>"
                       data-operacion="ADJUDICACION" data-requerimiento="<%= botoneraIdRequerimientoActual %>"
                       data-consulta="<%= HtmlUtil.escape(actualizarFichaRectificacionURL.toString()) %>"
                       onclick="return <portlet:namespace />abrirRectificacionCompra(this);" />
            <% } %>
            <% if (rectificarEmpresa) {
                LiferayPortletURL cambiarEmpresaURL = (LiferayPortletURL) renderResponse.createRenderURL();
                cambiarEmpresaURL.setEscapeXml(false);
                cambiarEmpresaURL.setWindowState(LiferayWindowState.EXCLUSIVE);
                cambiarEmpresaURL.setParameter("rectificacion_popup", "1");
                cambiarEmpresaURL.setParameter("struts_action", "/compras/rectificar_empresa_adjudicada");
                cambiarEmpresaURL.setParameter("id_requerimiento_compra", String.valueOf(botoneraIdRequerimientoActual));
            %>
                <input type="button" id="<portlet:namespace />btnCambiarEmpresaAdjudicada"
                       value="Cambiar empresa adjudicada"
                       data-url="<%= HtmlUtil.escape(cambiarEmpresaURL.toString()) %>"
                       data-operacion="EMPRESA" data-requerimiento="<%= botoneraIdRequerimientoActual %>"
                       data-consulta="<%= HtmlUtil.escape(actualizarFichaRectificacionURL.toString()) %>"
                       onclick="return <portlet:namespace />abrirRectificacionCompra(this);" />
            <% } %>
            <% if (rectificarArticulos) {
                LiferayPortletURL rectificarProductosURL=(LiferayPortletURL)renderResponse.createRenderURL();
                rectificarProductosURL.setEscapeXml(false);rectificarProductosURL.setWindowState(LiferayWindowState.EXCLUSIVE);
                rectificarProductosURL.setParameter("rectificacion_popup", "1");
                rectificarProductosURL.setParameter("struts_action","/compras/comparativa");
                rectificarProductosURL.setParameter("rectificar_renglones","1");
                rectificarProductosURL.setParameter("id_requerimiento_compra",String.valueOf(botoneraIdRequerimientoActual)); %>
                <input type="button" value="Rectificar Art&iacute;culos/Prestaciones" data-url="<%= HtmlUtil.escape(rectificarProductosURL.toString()) %>"
                       data-operacion="PRODUCTOS" data-requerimiento="<%= botoneraIdRequerimientoActual %>"
                       data-consulta="<%= HtmlUtil.escape(actualizarFichaRectificacionURL.toString()) %>"
                       onclick="return <portlet:namespace />abrirRectificacionCompra(this);" />
            <% } %>
            <% if (corregirVinculo) {
                LiferayPortletURL corregirVinculoURL = (LiferayPortletURL)renderResponse.createRenderURL();
                corregirVinculoURL.setEscapeXml(false);
                corregirVinculoURL.setWindowState(LiferayWindowState.EXCLUSIVE);
                corregirVinculoURL.setParameter("rectificacion_popup", "1");
                corregirVinculoURL.setParameter("struts_action", "/compras/ver_requerimiento");
                corregirVinculoURL.setParameter("id_requerimiento_compra", String.valueOf(botoneraIdRequerimientoActual));
                corregirVinculoURL.setParameter("revisar_vinculo_rp", "true");
            %>
                <input type="button" value="<%= guardarRpActual ? "Guardar RP actual" : "Corregir v&iacute;nculo de RP" %>" data-url="<%= HtmlUtil.escape(corregirVinculoURL.toString()) %>"
                       data-operacion="RP" data-requerimiento="<%= botoneraIdRequerimientoActual %>"
                       data-consulta="<%= HtmlUtil.escape(actualizarFichaRectificacionURL.toString()) %>"
                       onclick="return <portlet:namespace />abrirRectificacionCompra(this);" />
            <% } %>
            <% if (rectificarAdjuntos) {
                LiferayPortletURL rectificarAdjuntosURL = (LiferayPortletURL)renderResponse.createRenderURL();
                rectificarAdjuntosURL.setEscapeXml(false);
                rectificarAdjuntosURL.setWindowState(LiferayWindowState.EXCLUSIVE);
                rectificarAdjuntosURL.setParameter("struts_action", "/compras/ver_requerimiento");
                rectificarAdjuntosURL.setParameter("rectificacion_popup", "1");
                rectificarAdjuntosURL.setParameter("rectificar_adjuntos", "1");
                rectificarAdjuntosURL.setParameter("id_requerimiento_compra", String.valueOf(botoneraIdRequerimientoActual));
            %>
                <input type="button" value="Rectificar adjuntos" data-url="<%= HtmlUtil.escape(rectificarAdjuntosURL.toString()) %>"
                       data-operacion="ADJUNTOS" data-requerimiento="<%= botoneraIdRequerimientoActual %>"
                       data-consulta="<%= HtmlUtil.escape(actualizarFichaRectificacionURL.toString()) %>"
                       onclick="return <portlet:namespace />abrirRectificacionCompra(this);" />
            <% } %>
                </span>
            </span>
            <% } %>
            <% if (botoneraPuedeVerComparativa) { %>
                <form action="<%= HtmlUtil.escape(botoneraComparativaURL.toString()) %>" method="post" style="display:inline;"
                      onsubmit="return <portlet:namespace />abrirComparativaCompra(this.action);">
                    <input type="submit" id="<portlet:namespace />btnCrearComparativa" value="Ver Comparativa" />
                </form>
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

            <% if (botoneraAvisoReclamo != null && !botoneraPuedeRecuperarBaja) { %>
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

<%@ include file="/html/portlet/compras/requerimientos/partials/requerimiento_compra_total_presupuesto.jspf" %>
    function <portlet:namespace />enlazarCamposOfertaCompra(panel) {
        panel.find('select.compras-estado-oferta').each(function() {
            var estado = this;
            function habilitarImportes() {
                jQuery(estado).parents('tr').eq(0).find('input[type="text"]').each(function() {
                    this.disabled = estado.value != 'COTIZADO';
                    this.required = !this.disabled;
                });
            }
            jQuery(estado).change(habilitarImportes);
            habilitarImportes();
        });
        function actualizarTotal() { <portlet:namespace />calcularTotalPresupuesto(panel); }
        panel.find('form.compras-oferta-rp').find('input[type="text"], select.compras-estado-oferta')
                .bind('input keyup change', actualizarTotal);
        actualizarTotal();
    }

    var <portlet:namespace />popupComparativaCompra = null;

    function <portlet:namespace />abrirComparativaCompra(url) {
        var boton = document.getElementById('<portlet:namespace />btnCrearComparativa');
        if (boton.disabled) { return false; }
        if (<portlet:namespace />popupComparativaCompra != null) {
            Liferay.Popup.close(<portlet:namespace />popupComparativaCompra);
        }
        <portlet:namespace />popupComparativaCompra = Liferay.Popup({
            title: 'Comparativa de presupuestos',
            modal: true,
            width: 1050
        });
        var contenido = jQuery(<portlet:namespace />popupComparativaCompra);
        function cargar(urlComparativa, datos, generarSiFalta, recibo) {
            if (boton.disabled) { return; }
            boton.disabled = true;
            var aviso = jQuery('<div class="portlet-msg-info" role="status"></div>').text('Cargando comparativa...');
            contenido.prepend(aviso);
            function informarError() {
                boton.disabled = false;
                var mensaje = 'No se pudo abrir la comparativa. Vuelva a intentarlo.';
                if (datos) {
                    mensaje = datos.tagName == 'FORM'
                            ? 'No se pudo confirmar si se guard\u00f3 el presupuesto. Vuelva a abrir la comparativa para consultarlo.'
                            : 'No se pudo confirmar si se gener\u00f3 el PDF. Vuelva a abrir la comparativa para consultarlo.';
                }
                aviso.attr('class', 'portlet-msg-error').text(mensaje);
                var selectorAnterior = contenido.find('select.compras-proveedor-oferta').get(0);
                if (selectorAnterior) {
                    selectorAnterior.selectedIndex = selectorAnterior.indiceCargado;
                }
            }
            function mostrar(html) {
                var respuesta = document.createElement('div');
                respuesta.innerHTML = html;
                var panel = jQuery(respuesta).find('#<portlet:namespace />comparativaContenido');
                if (panel.length != 1) { informarError(); return; }
                var formularioDevuelto = panel.find('form.compras-oferta-rp');
                if (datos && datos.tagName == 'FORM' && formularioDevuelto.length
                        && formularioDevuelto.find('input[name="<portlet:namespace />id_prestador"]').val()
                                == jQuery(datos).find('input[name="<portlet:namespace />id_prestador"]').val()) {
                    var archivo = jQuery(datos).find('input[type="file"]').get(0);
                    if (archivo && archivo.value) {
                        formularioDevuelto.find('input[type="file"]').replaceWith(archivo);
                    }
                }
                if (recibo && !panel.find('.compras-oferta-guardada').length) {
                    panel.prepend(jQuery('<div class="portlet-msg-success compras-oferta-guardada" role="status"></div>').text(recibo));
                }
                contenido.empty().append(panel);
                boton.disabled = false;
                panel.find('select.compras-proveedor-oferta').each(function() {
                    this.indiceCargado = this.selectedIndex;
                    jQuery(this).change(function() {
                        if (boton.disabled) { this.selectedIndex = this.indiceCargado; return; }
                        cargar(this.value || url, null, !this.value);
                    });
                });
                panel.find('.compras-volver-comparativa').click(function() {
                    cargar(url, null, true);
                });
                <portlet:namespace />enlazarCamposOfertaCompra(panel);
                formularioDevuelto.submit(function() {
                    if (boton.disabled || this.presupuestoEnviado) { return false; }
                    this.presupuestoEnviado = true;
                    jQuery(this).find(':submit').attr('disabled', 'disabled');
                    if (!window.FormData) { return true; }
                    cargar(this.action, this, true);
                    return false;
                });
                var apertura = panel.find('#<portlet:namespace />abrirComparativaForm');
                if (generarSiFalta && apertura.length) {
                    cargar(apertura.get(0).action, apertura.serialize(), false, panel.find('.compras-oferta-guardada').text());
                }
            }
            if (datos && datos.tagName == 'FORM') {
                var envio = new XMLHttpRequest();
                envio.open('POST', urlComparativa, true);
                envio.onload = function() {
                    if (envio.status >= 200 && envio.status < 300) { mostrar(envio.responseText); }
                    else { informarError(); }
                };
                envio.onerror = informarError;
                envio.onabort = informarError;
                envio.ontimeout = informarError;
                envio.timeout = 120000;
                try { envio.send(new FormData(datos)); }
                catch (errorEnvio) { informarError(); }
            } else {
                jQuery.ajax({
                    type: datos == null ? 'GET' : 'POST',
                    url: urlComparativa,
                    data: datos,
                    success: mostrar,
                    error: informarError
                });
            }
        }
        cargar(url, null, true);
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
