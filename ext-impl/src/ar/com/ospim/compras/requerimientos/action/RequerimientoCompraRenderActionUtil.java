package ar.com.ospim.compras.requerimientos.action;

import ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper;

import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.beans.PrestadorCotizacion;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.helper.EditarRequerimientoCompraHelper;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.documentos.DocumentoLibraryComprasHelper;
import ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraComparativaHelper;
import ar.com.ospim.util.PermissionUtil;
import com.liferay.portal.model.User;
import com.liferay.portal.util.PortalUtil;
import ar.com.ospim.compras.requerimientos.service.BusquedaRequerimientoCompraServiceUtil;
import ar.com.ospim.compras.requerimientos.service.RequerimientoCompraOrdenServiceUtil;

import com.liferay.portal.kernel.portlet.LiferayWindowState;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.theme.ThemeDisplay;
import com.liferay.portal.util.WebKeys;
import com.liferay.portlet.PortletURLFactoryUtil;
import com.liferay.portlet.documentlibrary.model.DLFileEntry;
import com.liferay.portlet.documentlibrary.service.DLFileEntryLocalServiceUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.portlet.PortletRequest;
import javax.portlet.PortletURL;
import javax.portlet.RenderRequest;

/** Publica el contexto de presentación requerido por los JSP de Compras. */
public final class RequerimientoCompraRenderActionUtil {

    public static final String ATTR_PUEDE_CREAR_ORDEN_COMPRA =
            "compras.requerimiento.puedeCrearOrdenCompra";

    public static final String ATTR_ORDEN_COMPRA_EMITIDA =
            "compras.requerimiento.ordenCompraEmitida";

    public static final String ATTR_DETALLE_SIN_RP_NI_ORDEN =
            "compras.requerimiento.detalleSinRpNiOrden";

    public static final String ATTR_PUEDE_CORREGIR_ITEM =
            "compras.requerimiento.puedeCorregirItem";

    public static final String ATTR_PRESTADORES_ENVIADOS =
            "compras.requerimiento.prestadoresEnviados";

    public static final String ATTR_ERROR_PRESTADORES_ENVIADOS =
            "compras.requerimiento.errorPrestadoresEnviados";

    public static final String ATTR_PRESTADORES_DISPONIBLES_PRESUPUESTO =
            "compras.requerimiento.prestadoresDisponiblesPresupuesto";

    public static final String ATTR_PRESUPUESTOS =
            "compras.requerimiento.presupuestos";

    public static final String ATTR_IDS_PRESTADORES_CON_PRESUPUESTO =
            "compras.requerimiento.idsPrestadoresConPresupuesto";

    public static final String ATTR_ERROR_PRESUPUESTOS =
            "compras.requerimiento.errorPresupuestos";

    public static final String ATTR_PRESUPUESTO_DOCUMENTO_VALIDO =
            "compras.requerimiento.presupuestoDocumentoValido";

    public static final String ATTR_PRESUPUESTO_DOWNLOAD_URL =
            "compras.requerimiento.presupuestoDownloadURL";

    public static final String ATTR_DETALLE_ADJUDICADO =
            "compras.requerimiento.detalleAdjudicado";

    public static final String ATTR_ERROR_DETALLE_ADJUDICADO =
            "compras.requerimiento.errorDetalleAdjudicado";

    public static final String ATTR_ORDENES_MEDICAS =
            "compras.requerimiento.ordenesMedicas";

    public static final String ATTR_ERROR_ORDENES_MEDICAS =
            "compras.requerimiento.errorOrdenesMedicas";

    private RequerimientoCompraRenderActionUtil() {
    }

    public static String mensajeCotizacionGuardada(RequerimientoCompra requerimiento,
            boolean avanceGuardado, boolean cotizacionCompleta) {
        String avance = "Avance guardado.";
        String cierre = "Cotización cerrada.";
        if (requerimiento != null && requerimiento.getIdRequerimientoCompra() > 0) {
            if (requerimiento.isCotizado()) {
                return cierre;
            }
            if (requerimiento.isACotizar()) {
                boolean faltanPrecios = false;
                boolean faltanCantidades = false;
                for (RequerimientoCompraDetalle detalle : requerimiento.getDetalles()) {
                    if (detalle != null) {
                        faltanPrecios |= !detalle.tienePrecioUnitarioEstimado();
                        faltanCantidades |= detalle.getCantidad() == null;
                    }
                }
                String pendiente = "";
                if (faltanPrecios && faltanCantidades) {
                    pendiente = "completar precios y cantidades";
                } else if (faltanPrecios) {
                    pendiente = "completar los precios";
                } else if (faltanCantidades) {
                    pendiente = "completar las cantidades";
                }
                if (!requerimiento.tienePrestadorAdjudicado()) {
                    pendiente = "seleccionar el prestador" + (pendiente.length() == 0 ? "" : " y " + pendiente);
                }
                return pendiente.length() == 0 ? avance : avance + " Falta " + pendiente + ".";
            }
        }
        if (cotizacionCompleta) {
            return cierre;
        }
        return avanceGuardado ? avance : "Cotización guardada.";
    }

    public static void publicarContexto(
            RenderRequest renderRequest,
            RequerimientoCompra requerimiento) {

        if (renderRequest == null) {
            return;
        }

        int idRequerimiento = requerimiento == null ? 0 : requerimiento.getIdRequerimientoCompra();
        String avisoValoresOriginales = " Se muestran los valores originales del requerimiento.";
        renderRequest.removeAttribute(ATTR_DETALLE_ADJUDICADO);
        renderRequest.removeAttribute(ATTR_ERROR_DETALLE_ADJUDICADO);
        try {
            Map<Integer, ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle> detalleAdjudicado =
                    new EditarRequerimientoCompraHelper().obtenerDetalleAdjudicadoParaVista(requerimiento);
            if (detalleAdjudicado != null) {
                renderRequest.setAttribute(ATTR_DETALLE_ADJUDICADO, detalleAdjudicado);
            }
        } catch (EditarRequerimientoCompraHelper.MensajeUsuarioException e) {
            LogFactoryUtil.getLog(RequerimientoCompraRenderActionUtil.class).warn(
                    "Detalle adjudicado del requerimiento " + idRequerimiento + ". " + e.getMessage());
            renderRequest.setAttribute(ATTR_ERROR_DETALLE_ADJUDICADO,
                    e.getMessage() + avisoValoresOriginales);
        } catch (Exception e) {
            LogFactoryUtil.getLog(RequerimientoCompraRenderActionUtil.class).error(
                    "No se pudo consultar el detalle adjudicado del requerimiento " + idRequerimiento + ".", e);
            renderRequest.setAttribute(ATTR_ERROR_DETALLE_ADJUDICADO,
                    "No se pudo consultar el detalle adjudicado." + avisoValoresOriginales);
        }

        boolean puedeCrearOrdenCompra = false;
        if (requerimiento != null && requerimiento.getIdRequerimientoCompra() > 0
                && requerimiento.isActivo() && WebKeysCompras.esAutorizado(requerimiento.getEstado())) {
            try {
                User user = PortalUtil.getUser(renderRequest);
                if (user != null && PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolAbmCompras())) {
                    Object token = renderRequest.getAttribute("COMPRAS_SAVE_TOKEN");
                    if (!(token instanceof String) || ((String) token).length() == 0) {
                        RequerimientoCompraGuardadoToken.publicar(renderRequest);
                    }
                    puedeCrearOrdenCompra = true;
                }
            } catch (Exception e) {
                LogFactoryUtil.getLog(RequerimientoCompraRenderActionUtil.class).warn(
                        "No se pudo preparar la emision de la Orden de Compra. Requerimiento="
                                + requerimiento.getIdRequerimientoCompra(), e);
            }
        }
        renderRequest.setAttribute(ATTR_PUEDE_CREAR_ORDEN_COMPRA, Boolean.valueOf(puedeCrearOrdenCompra));

        boolean ordenCompraEmitida = false;
        if (requerimiento != null && requerimiento.isActivo() && requerimiento.isOrdenCompra()) {
            try {
                ordenCompraEmitida = RequerimientoCompraOrdenServiceUtil.obtenerPorRequerimiento(
                                requerimiento.getIdRequerimientoCompra()) != null;
            } catch (Exception e) {
                LogFactoryUtil.getLog(RequerimientoCompraRenderActionUtil.class).warn(
                        "No se pudo consultar la Orden de Compra emitida. Requerimiento="
                                + requerimiento.getIdRequerimientoCompra(), e);
            }
        }
        renderRequest.setAttribute(ATTR_ORDEN_COMPRA_EMITIDA, Boolean.valueOf(ordenCompraEmitida));

        boolean detalleSinRpNiOrden = false;
        boolean puedeCorregirItem = false;
        if (requerimiento != null && requerimiento.getIdRequerimientoCompra() > 0
                && requerimiento.isActivo()
                && (requerimiento.puedeEditarEstructura() || requerimiento.puedeEliminarDetalle()
                        || WebKeysCompras.puedeCorregirItem(requerimiento.getEstado()))) {
            try {
                User user = PortalUtil.getUser(renderRequest);
                boolean puedeAdministrar = user != null
                        && PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolAbmCompras());
                boolean permiso = puedeAdministrar || (user != null
                        && PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolCotizarCompras()));
                detalleSinRpNiOrden = permiso && !EditarRequerimientoCompraHelper.tieneRpUOrden(
                        requerimiento.getIdRequerimientoCompra());
                if (puedeAdministrar && detalleSinRpNiOrden && requerimiento.isCotizado()
                        && requerimiento.puedeEliminarDetalle()
                        && renderRequest.getAttribute("COMPRAS_SAVE_TOKEN") == null) {
                    RequerimientoCompraGuardadoToken.publicar(renderRequest);
                }
                puedeCorregirItem = detalleSinRpNiOrden
                        && WebKeysCompras.puedeCorregirItem(requerimiento.getEstado())
                        && !WebKeysCompras.esSectorDetalleObservacionCompras(requerimiento.getSectorDescripcion());
            } catch (Exception e) {
                LogFactoryUtil.getLog(RequerimientoCompraRenderActionUtil.class).warn(
                        "No se pudo habilitar la corrección de medicamentos o prestaciones. Requerimiento="
                                + requerimiento.getIdRequerimientoCompra(), e);
            }
        }
        renderRequest.setAttribute(ATTR_DETALLE_SIN_RP_NI_ORDEN, Boolean.valueOf(detalleSinRpNiOrden));
        renderRequest.setAttribute(ATTR_PUEDE_CORREGIR_ITEM, Boolean.valueOf(puedeCorregirItem));

        List<PrestadorCotizacion> prestadoresEnviados =
                new ArrayList<PrestadorCotizacion>();
        List<PrestadorCotizacion> prestadoresDisponiblesPresupuesto =
                new ArrayList<PrestadorCotizacion>();
        List<RequerimientoCompraPresupuesto> presupuestos =
                new ArrayList<RequerimientoCompraPresupuesto>();
        Set<Integer> idsPrestadoresConPresupuesto =
                new HashSet<Integer>();
        Map<Integer, Boolean> presupuestoDocumentoValido =
                new HashMap<Integer, Boolean>();
        Map<Integer, String> presupuestoDownloadURL =
                new HashMap<Integer, String>();
        List<RequerimientoCompraPresupuesto> ordenesMedicas =
                new ArrayList<RequerimientoCompraPresupuesto>();

        String errorPrestadoresEnviados = "";
        String errorPresupuestos = "";
        String errorOrdenesMedicas = "";

        ThemeDisplay themeDisplay =
                (ThemeDisplay) renderRequest.getAttribute(
                        WebKeys.THEME_DISPLAY
                );

        long scopeGroupId =
                themeDisplay != null
                        ? themeDisplay.getScopeGroupId()
                        : 0L;

        if (requerimiento != null
                && requerimiento.getIdRequerimientoCompra() > 0) {

            int idRequerimientoCompra =
                    requerimiento.getIdRequerimientoCompra();

            if (!requerimiento.esSectorSinCotizacionPrestador()
                    && (requerimiento.puedeVerPresupuestos()
                    || requerimiento.puedeEditarCotizacion())) {

                try {
                    prestadoresEnviados.addAll(
                            BusquedaRequerimientoCompraServiceUtil
                                    .listarPrestadoresEnviados(
                                            idRequerimientoCompra
                                    )
                    );

                    String estadosEnvio = ConfiguracionComprasHelper.leerObligatoria(ConfiguracionComprasHelper.CONFIG_ESTADOS_ENVIO);
                    String estadoEnviado = ConfiguracionComprasHelper.resolverEstadoEnvio("ENVIADO", estadosEnvio);
                    String estadoCotizado = ConfiguracionComprasHelper.resolverEstadoEnvio("COTIZADO", estadosEnvio);

                    for (int i = 0;
                            i < prestadoresEnviados.size();
                            i++) {

                        PrestadorCotizacion prestador =
                                prestadoresEnviados.get(i);

                        if (prestador != null
                                && prestador.getIdPrestador() > 0
                                && (estadoEnviado.equals(
                                        prestador.getEstadoEnvio())
                                    || estadoCotizado.equals(
                                        prestador.getEstadoEnvio()))) {

                            prestadoresDisponiblesPresupuesto.add(
                                    prestador
                            );
                        }
                    }
                } catch (Exception e) {
                    errorPrestadoresEnviados =
                            !WebKeysCompras.isEmpty(e.getMessage())
                                    ? e.getMessage()
                                    : "No se pudieron cargar los prestadores enviados.";
                }
            }

            if (requerimiento.puedeVerPresupuestos()) {
                try {
                    if (requerimiento
                            .esSectorSinCotizacionPrestador()) {

                        presupuestos.addAll(
                                BusquedaRequerimientoCompraServiceUtil
                                        .listarCotizacionesEmpresa(
                                                idRequerimientoCompra
                                        )
                        );

                    } else {
                        presupuestos.addAll(
                                BusquedaRequerimientoCompraServiceUtil
                                        .listarPresupuestos(
                                                idRequerimientoCompra
                                        )
                        );
                    }

                    for (int i = 0; i < presupuestos.size(); i++) {
                        RequerimientoCompraPresupuesto presupuesto =
                                presupuestos.get(i);

                        if (presupuesto == null
                                || presupuesto
                                        .getIdRequerimientoPresupuesto()
                                        == null
                                || presupuesto
                                        .getIdRequerimientoPresupuesto()
                                        .intValue() <= 0) {

                            continue;
                        }

                        Integer idPresupuesto =
                                presupuesto
                                        .getIdRequerimientoPresupuesto();

                        if (presupuesto.getBajaFecha() == null
                                && presupuesto.getIdPrestador() != null
                                && presupuesto
                                        .getIdPrestador()
                                        .intValue() > 0
                                && presupuesto.getDlFileEntryId() != null
                                && presupuesto
                                        .getDlFileEntryId()
                                        .longValue() > 0L) {

                            idsPrestadoresConPresupuesto.add(
                                    presupuesto.getIdPrestador()
                            );
                        }

                        boolean documentoValido = false;
                        String downloadURL = "";

                        try {
                            if (presupuesto.getDlFileEntryId() != null
                                    && presupuesto
                                            .getDlFileEntryId()
                                            .longValue() > 0L) {

                                DLFileEntry fileEntry =
                                        DLFileEntryLocalServiceUtil
                                                .getDLFileEntry(
                                                        presupuesto
                                                                .getDlFileEntryId()
                                                                .longValue()
                                                );

                                documentoValido =
                                        DocumentoLibraryComprasHelper
                                                .coincideIdentidadAsociacionDocumento(
                                                        presupuesto,
                                                        fileEntry
                                                );

                                documentoValido = documentoValido && presupuesto.isActivo()
                                        && scopeGroupId > 0L && fileEntry.getGroupId() == scopeGroupId
                                        && fileEntry.getCompanyId() == themeDisplay.getCompanyId();
                                if (documentoValido) {
                                    PortletURL url = PortletURLFactoryUtil.create(
                                            PortalUtil.getHttpServletRequest(renderRequest),
                                            themeDisplay.getPortletDisplay().getId(),
                                            themeDisplay.getPlid(), PortletRequest.ACTION_PHASE);
                                    url.setWindowState(LiferayWindowState.EXCLUSIVE);
                                    url.setParameter("struts_action", "/compras/descargar_presupuesto");
                                    url.setParameter("id_requerimiento_compra", String.valueOf(idRequerimientoCompra));
                                    url.setParameter("id_requerimiento_presupuesto", idPresupuesto.toString());
                                    downloadURL = url.toString();
                                }
                            }
                        } catch (Exception ignored) {
                            documentoValido = false;
                            downloadURL = "";
                        }

                        presupuestoDocumentoValido.put(
                                idPresupuesto,
                                Boolean.valueOf(documentoValido)
                        );
                        presupuestoDownloadURL.put(
                                idPresupuesto,
                                downloadURL
                        );
                    }
                } catch (Exception e) {
                    errorPresupuestos =
                            !WebKeysCompras.isEmpty(e.getMessage())
                                    ? e.getMessage()
                                    : "No se pudieron cargar los presupuestos asociados al requerimiento.";
                }
            }

            if (!requerimiento.esSectorSinCotizacionPrestador()
                    && requerimiento.puedeEditarCotizacion()) {
                try {
                    renderRequest.setAttribute("compras.requerimiento.preciosComparativa",
                            new RequerimientoCompraComparativaHelper()
                                    .obtenerPreciosPorPrestador(idRequerimientoCompra));
                } catch (Exception e) {
                    LogFactoryUtil.getLog(RequerimientoCompraRenderActionUtil.class).error(
                            "No se pudieron consultar los precios de la comparativa. Requerimiento="
                                    + idRequerimientoCompra, e);
                    renderRequest.setAttribute("compras.requerimiento.errorPreciosComparativa",
                            "No se pudieron consultar los precios de la comparativa. "
                                    + "Revise o complete los precios unitarios antes de guardar la cotización.");
                }
            }

            try {
                ordenesMedicas.addAll(
                        BusquedaRequerimientoCompraServiceUtil
                                .listarOrdenesMedicas(
                                        idRequerimientoCompra
                                )
                );
            } catch (Exception e) {
                errorOrdenesMedicas =
                        !WebKeysCompras.isEmpty(e.getMessage())
                                ? e.getMessage()
                                : "No se pudieron recuperar los adjuntos del requerimiento.";
            }
        }

        renderRequest.setAttribute(
                ATTR_PRESTADORES_ENVIADOS,
                prestadoresEnviados
        );
        renderRequest.setAttribute(
                ATTR_ERROR_PRESTADORES_ENVIADOS,
                errorPrestadoresEnviados
        );
        renderRequest.setAttribute(
                ATTR_PRESTADORES_DISPONIBLES_PRESUPUESTO,
                prestadoresDisponiblesPresupuesto
        );
        renderRequest.setAttribute(
                ATTR_PRESUPUESTOS,
                presupuestos
        );
        renderRequest.setAttribute(
                ATTR_IDS_PRESTADORES_CON_PRESUPUESTO,
                idsPrestadoresConPresupuesto
        );
        renderRequest.setAttribute(
                ATTR_ERROR_PRESUPUESTOS,
                errorPresupuestos
        );
        renderRequest.setAttribute(
                ATTR_PRESUPUESTO_DOCUMENTO_VALIDO,
                presupuestoDocumentoValido
        );
        renderRequest.setAttribute(
                ATTR_PRESUPUESTO_DOWNLOAD_URL,
                presupuestoDownloadURL
        );
        renderRequest.setAttribute(
                ATTR_ORDENES_MEDICAS,
                ordenesMedicas
        );
        renderRequest.setAttribute(
                ATTR_ERROR_ORDENES_MEDICAS,
                errorOrdenesMedicas
        );
    }
}
