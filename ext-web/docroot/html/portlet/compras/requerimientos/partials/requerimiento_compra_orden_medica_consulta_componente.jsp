<%--
Responsabilidad:
    Renderiza lupa inline y descarga legacy de cada Orden Médica activa.
Incluido desde:
    requerimiento_compra_orden_medica_consulta_runtime_componente.jsp
Pantallas o estados de uso:
    Consulta y estados de solo lectura.
Entradas requeridas:
    Variables léxicas preparadas por requerimiento_compra_modelo_vista_componente.jsp o por el caller indicado.
Atributos de request consumidos:
    Ninguno directamente, salvo los accesos request declarados en el cuerpo.
Parámetros consumidos:
    Ninguno directamente; sólo renderiza names y valores del contrato legacy cuando corresponde.
IDs o funciones JavaScript expuestos:
    verOrdenMedicaCompra
Efectos secundarios:
    Sólo modifica el DOM o el modelo JavaScript; no ejecuta persistencia.
--%>
<%@ page import="ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto" %>
<%@ page import="java.text.SimpleDateFormat" %>
<%@ page import="java.util.ArrayList" %>
<%@ page import="java.util.List" %>
<%@ page import="javax.portlet.PortletURL" %>
<%@ page import="com.liferay.portal.kernel.portlet.LiferayWindowState" %>
<%
List<RequerimientoCompraPresupuesto> ordenesMedicasCompraVista =
        (List<RequerimientoCompraPresupuesto>) request.getAttribute(
                "compras.requerimiento.ordenesMedicas"
        );

String errorOrdenMedicaCompraVista =
        (String) request.getAttribute(
                "compras.requerimiento.errorOrdenesMedicas"
        );

if (ordenesMedicasCompraVista == null) {
    ordenesMedicasCompraVista =
            new ArrayList<RequerimientoCompraPresupuesto>();
}

if (errorOrdenMedicaCompraVista != null
        && errorOrdenMedicaCompraVista.trim().length() == 0) {
    errorOrdenMedicaCompraVista = null;
}

Integer rpReemplazoOrden = (Integer)request.getAttribute("compras.reemplazoOrden.rp");
String tokenReemplazoOrden = (String)request.getAttribute("compras.reemplazoOrden.token");
boolean puedeReemplazarOrden = rpReemplazoOrden != null && !WebKeysCompras.isEmpty(tokenReemplazoOrden);
String[] resultadoReemplazo = (String[])request.getAttribute("compras.reemplazoOrden.resultado");
PortletURL reemplazarOrdenURL = renderResponse.createActionURL();
reemplazarOrdenURL.setParameter("struts_action", "/compras/ver_requerimiento");
reemplazarOrdenURL.setParameter("cmd", "reemplazar_orden_medica");
reemplazarOrdenURL.setParameter("id_requerimiento_compra", String.valueOf(req.getIdRequerimientoCompra()));

SimpleDateFormat formatoFechaOrdenMedicaCompraVista =
        new SimpleDateFormat("dd/MM/yyyy");
%>

<div class="compras-seccion compras-seccion-orden-medica compras-seccion-adjuntos">

    <fieldset class="block-labels">

        <legend>Adjuntos</legend>
        <% if (resultadoReemplazo != null) { %>
            <div class="<%= "ok".equals(resultadoReemplazo[1]) ? "portlet-msg-success" : "portlet-msg-error" %>">
                <%= HtmlUtil.escape(resultadoReemplazo[2]) %>
            </div>
        <% } %>

        <% if (errorOrdenMedicaCompraVista != null) { %>

            <div class="portlet-msg-error">
                <%= HtmlUtil.escape(errorOrdenMedicaCompraVista) %>
            </div>

        <% } else if (ordenesMedicasCompraVista.isEmpty()) { %>

            <div class="portlet-msg-info">
                Este requerimiento no posee adjuntos asociados.
            </div>

        <% } else { %>

            <table class="lfr-table compras-resumen-requerimiento">

                <thead>
                    <tr>
                        <th>Documento</th>
                        <th>Fecha del adjunto</th>
                        <th>Nombre original</th>
                        <th>Acción</th>
                    </tr>
                </thead>

                <tbody>

                    <%
                    for (int i = 0;
                            i < ordenesMedicasCompraVista.size();
                            i++) {

                        RequerimientoCompraPresupuesto ordenMedicaCompraVista =
                                ordenesMedicasCompraVista.get(i);

                        if (ordenMedicaCompraVista == null) {
                            continue;
                        }

                        String fechaOrdenMedicaCompraVista = "";

                        if (ordenMedicaCompraVista.getFechaDocumento() != null) {

                            fechaOrdenMedicaCompraVista =
                                    formatoFechaOrdenMedicaCompraVista.format(
                                            ordenMedicaCompraVista
                                                    .getFechaDocumento()
                                    );
                        }

                        String urlOrdenMedicaCompraVista = "";

                        Long dlFileEntryIdOrdenMedica =
                                ordenMedicaCompraVista.getDlFileEntryId();

                        if (dlFileEntryIdOrdenMedica != null
                                && dlFileEntryIdOrdenMedica.longValue() > 0L) {

                            PortletURL descargarOrdenMedicaCompraURL =
                                    renderResponse.createActionURL();

                            descargarOrdenMedicaCompraURL.setWindowState(
                                    LiferayWindowState.EXCLUSIVE
                            );

                            descargarOrdenMedicaCompraURL.setParameter(
                                    "struts_action",
                                    "/compras/descargar_orden_medica"
                            );

                            descargarOrdenMedicaCompraURL.setParameter(
                                    "strip",
                                    "false"
                            );

                            descargarOrdenMedicaCompraURL.setParameter(
                                    "visualizar",
                                    "true"
                            );

                            descargarOrdenMedicaCompraURL.setParameter(
                                    "id_requerimiento_compra",
                                    String.valueOf(
                                            req.getIdRequerimientoCompra()
                                    )
                            );

                            descargarOrdenMedicaCompraURL.setParameter(
                                    "dl_file_entry_id",
                                    String.valueOf(
                                            dlFileEntryIdOrdenMedica.longValue()
                                    )
                            );

                            urlOrdenMedicaCompraVista =
                                    descargarOrdenMedicaCompraURL.toString();
                        }
                    %>

                        <tr>

                            <td>
                                Adjunto
                            </td>

                            <td>
                                <%= HtmlUtil.escape(
                                        fechaOrdenMedicaCompraVista
                                ) %>
                            </td>

                            <td>
                                <%= HtmlUtil.escape(
                                        ordenMedicaCompraVista
                                                .getNombreOriginal()
                                ) %>
                            </td>

                            <td>

                                <% if (!WebKeysCompras.isEmpty(
                                        urlOrdenMedicaCompraVista
                                )) { %>

                                    <a href="<%= HtmlUtil.escape(
                                            urlOrdenMedicaCompraVista
                                    ) %>"
                                       target="_blank"
                                       title="Ver adjunto"
                                       onclick="return <portlet:namespace />verOrdenMedicaCompra(this.href);">

                                        <img
                                                src="<%= themeDisplay.getPathThemeImages() %>/common/view.png"
                                                alt="Ver adjunto"
                                                title="Ver adjunto"
                                                style="border:0;" />

                                    </a>

                                <% } else { %>

                                    No disponible

                                <% } %>

                                <% if (puedeReemplazarOrden && dlFileEntryIdOrdenMedica != null
                                        && dlFileEntryIdOrdenMedica.longValue() > 0 && ordenMedicaCompraVista.getIdRequerimientoPresupuesto() != null) { %>
                                    <a href="#<portlet:namespace />reemplazoOrden" title="Reemplazar archivo"
                                       aria-controls="<portlet:namespace />reemplazoOrden" aria-expanded="false"
                                       data-orden="<%= ordenMedicaCompraVista.getIdRequerimientoPresupuesto() %>"
                                       data-dl="<%= dlFileEntryIdOrdenMedica %>"
                                       data-nombre="<%= HtmlUtil.escape(ordenMedicaCompraVista.getNombreOriginal()) %>"
                                       onclick="return <portlet:namespace />editarArchivoOrden(this);">
                                        <img src="<%= themeDisplay.getPathThemeImages() %>/common/edit.png"
                                             alt="Reemplazar archivo" style="border:0;" />
                                    </a>
                                <% } %>
                            </td>

                        </tr>

                    <%
                    }
                    %>

                </tbody>

            </table>

            <% if (puedeReemplazarOrden) { %>
                <form id="<portlet:namespace />reemplazoOrden" style="display:none"
                      method="post" enctype="multipart/form-data"
                      action="<%= HtmlUtil.escape(reemplazarOrdenURL.toString()) %>"
                      onsubmit="return <portlet:namespace />guardarArchivoOrden(this);">
                    <input type="hidden" name="compras_save_token" value="<%= HtmlUtil.escape(tokenReemplazoOrden) %>" />
                    <input type="hidden" name="rp" value="<%= rpReemplazoOrden %>" />
                    <input type="hidden" name="orden" value="" />
                    <input type="hidden" name="dl_orden" value="" />
                    <fieldset class="block-labels">
                        <legend>Reemplazar archivo</legend>
                        <table class="lfr-table">
                            <tr>
                                <td>Archivo actual</td>
                                <td id="<portlet:namespace />nombreArchivoOrden"></td>
                            </tr>
                            <tr>
                                <td><label for="<portlet:namespace />nuevaCopiaOrden">Nueva copia</label></td>
                                <td>
                                    <input id="<portlet:namespace />nuevaCopiaOrden" name="orden_medica" type="file"
                                           required="required"
                                           aria-describedby="<portlet:namespace />formatosCopiaOrden" />
                                    <div class="compras-ayuda-campo" id="<portlet:namespace />formatosCopiaOrden">
                                        Formatos permitidos: JPG, JPEG, PNG o PDF.
                                    </div>
                                </td>
                            </tr>
                            <tr>
                                <td></td>
                                <td>
                                    <input type="submit" name="guardar" value="Guardar" />
                                    <input type="button" name="cancelar" value="Cancelar"
                                           onclick="return <portlet:namespace />cancelarArchivoOrden(this.form);" />
                                </td>
                            </tr>
                        </table>
                    </fieldset>
                </form>
            <% } %>

        <% } %>

    </fieldset>

</div>

<script type="text/javascript">

function <portlet:namespace />editarArchivoOrden(enlace) {
    var form = document.getElementById('<portlet:namespace />reemplazoOrden');
    if (form.elements.guardar.disabled) return false;

    if (form.enlaceOrden !== enlace) {
        if (form.enlaceOrden) form.enlaceOrden.setAttribute('aria-expanded', 'false');
        form.reset();
        form.elements.orden.value = enlace.getAttribute('data-orden');
        form.elements.dl_orden.value = enlace.getAttribute('data-dl');
        jQuery('#<portlet:namespace />nombreArchivoOrden').text(enlace.getAttribute('data-nombre'));
        form.enlaceOrden = enlace;
    }
    enlace.setAttribute('aria-expanded', 'true');
    form.style.display = 'block';
    form.elements.orden_medica.focus();
    return false;
}

function <portlet:namespace />cancelarArchivoOrden(form) {
    form.reset();
    form.style.display = 'none';
    form.enlaceOrden.setAttribute('aria-expanded', 'false');
    form.enlaceOrden.focus();
    form.enlaceOrden = null;
    return false;
}

function <portlet:namespace />guardarArchivoOrden(form) {
    if (form.elements.guardar.disabled || !form.enlaceOrden) return false;
    if (!form.elements.orden_medica.value) {
        form.elements.orden_medica.focus();
        return false;
    }
    form.elements.guardar.disabled = true;
    form.elements.cancelar.disabled = true;
    return true;
}

function <portlet:namespace />verOrdenMedicaCompra(url) {

    if (!url) {
        return false;
    }

    window.open(
            url,
            'mywindow',
            'width=800,height=800,toolbar=no,resizable=yes'
    );

    return false;
}

</script>
