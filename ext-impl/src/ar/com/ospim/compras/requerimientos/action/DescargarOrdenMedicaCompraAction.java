package ar.com.ospim.compras.requerimientos.action;

import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.documentos.DocumentoLibraryComprasHelper;
import ar.com.ospim.compras.requerimientos.helper.ExportarRequerimientosCompraHelper;
import ar.com.ospim.compras.requerimientos.service.BusquedaRequerimientoCompraServiceUtil;

import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.model.User;
import com.liferay.portal.struts.ActionConstants;
import com.liferay.portal.struts.PortletAction;
import com.liferay.portal.theme.ThemeDisplay;
import com.liferay.portal.util.PortalUtil;
import com.liferay.portal.util.WebKeys;
import com.liferay.portlet.documentlibrary.model.DLFileEntry;

import org.apache.struts.action.ActionForm;
import org.apache.struts.action.ActionMapping;

import java.util.List;

import javax.portlet.ActionRequest;
import javax.portlet.ActionResponse;
import javax.portlet.PortletConfig;

public class DescargarOrdenMedicaCompraAction
        extends PortletAction {

    private static final Log _log =
            LogFactoryUtil.getLog(
                    DescargarOrdenMedicaCompraAction.class
            );

    public void processAction(
            ActionMapping mapping,
            ActionForm form,
            PortletConfig portletConfig,
            ActionRequest actionRequest,
            ActionResponse actionResponse)
            throws Exception {

        try {
            User user =
                    PortalUtil.getUser(
                            actionRequest
                    );

            if (!ExportarRequerimientosCompraHelper.puedeConsultar(user)) {
                throw new SecurityException(
                        "No posee permisos para consultar documentos de Compras.");
            }

            int idRequerimientoCompra =
                    ParamUtil.getInteger(
                            actionRequest,
                            "id_requerimiento_compra",
                            0
                    );

            if (idRequerimientoCompra <= 0) {
                throw new Exception(
                        "Debe informar el requerimiento de compra."
                );
            }

            long dlFileEntryIdSolicitado =
                    ParamUtil.getLong(
                            actionRequest,
                            "dl_file_entry_id",
                            0L
                    );

            if (actionRequest.getParameter("dl_file_entry_id") != null
                    && dlFileEntryIdSolicitado <= 0L) {
                throw new IllegalArgumentException("El identificador del adjunto es inválido.");
            }

            RequerimientoCompra requerimiento = BusquedaRequerimientoCompraServiceUtil
                    .getRequerimientoCompra(idRequerimientoCompra);
            if (requerimiento == null
                    || requerimiento.getIdRequerimientoCompra() != idRequerimientoCompra) {
                throw new IllegalArgumentException("No se encontró el requerimiento de compra.");
            }

            boolean visualizar =
                    ParamUtil.getBoolean(
                            actionRequest,
                            "visualizar",
                            false
                    );

            RequerimientoCompraPresupuesto ordenMedica =
                    resolverOrdenMedica(
                            idRequerimientoCompra,
                            dlFileEntryIdSolicitado
                    );

            ThemeDisplay themeDisplay =
                    (ThemeDisplay)
                            actionRequest.getAttribute(
                                    WebKeys.THEME_DISPLAY
                            );

            if (themeDisplay == null || !themeDisplay.isSignedIn()
                    || themeDisplay.getUserId() != user.getUserId() || themeDisplay.getScopeGroupId() <= 0L
                    || themeDisplay.getCompanyId() != user.getCompanyId()) {
                throw new Exception(
                        "No se pudo determinar el contexto "
                                + "del portal para descargar "
                                + "el adjunto."
                );
            }

            DLFileEntry entry =
                    DocumentoLibraryComprasHelper
                            .obtenerEntradaOrdenMedicaValidada(
                                    ordenMedica,
                                    idRequerimientoCompra,
                                    themeDisplay.getCompanyId()
                            );

            if (entry.getGroupId() != themeDisplay.getScopeGroupId()) {
                throw new SecurityException("El adjunto no pertenece al sitio de Compras.");
            }

            DocumentoLibraryComprasHelper.OrdenMedicaContenido documento =
                    DocumentoLibraryComprasHelper
                            .leerOrdenMedicaValidada(
                                    entry, ordenMedica.getNombreOriginal(),
                                    themeDisplay.getPermissionChecker()
                            );

            byte[] contenido =
                    documento.getContenido();

            if (contenido == null
                    || contenido.length == 0) {

                throw new Exception(
                        "El adjunto recuperado está vacío."
                );
            }

            // Una baja o reasignación durante la lectura invalida esta respuesta.
            RequerimientoCompraPresupuesto vigente =
                    resolverOrdenMedica(idRequerimientoCompra, entry.getFileEntryId());
            DocumentoLibraryComprasHelper.validarRelacionOrdenMedica(vigente, idRequerimientoCompra);
            DocumentoLibraryComprasHelper.validarIdentidadOrdenMedicaPersistida(
                    vigente, entry, themeDisplay.getCompanyId());

            RespuestaDocumentoCompraUtil.enviar(PortalUtil.getHttpServletResponse(actionResponse),
                    contenido, documento.getContentType(), documento.getNombreOriginal(), visualizar);
            setForward(
                    actionRequest,
                    ActionConstants.COMMON_NULL
            );

        } catch (Exception e) {
            _log.error(
                    "No se pudo descargar de forma segura "
                            + "el adjunto de Compras.",
                    e
            );

            PortalUtil.sendError(
                    e,
                    actionRequest,
                    actionResponse
            );

        }
    }

    /*
     * Si la URL identifica un fileEntry concreto, se busca exactamente
     * esa Orden médica dentro del requerimiento.
     */
    private RequerimientoCompraPresupuesto resolverOrdenMedica(
            int idRequerimientoCompra,
            long dlFileEntryIdSolicitado)
            throws Exception {

        if (dlFileEntryIdSolicitado <= 0L) {
            return BusquedaRequerimientoCompraServiceUtil
                    .getOrdenMedica(
                            idRequerimientoCompra
                    );
        }

        List<RequerimientoCompraPresupuesto> ordenesMedicas =
                BusquedaRequerimientoCompraServiceUtil
                        .listarOrdenesMedicas(
                                idRequerimientoCompra
                        );

        if (ordenesMedicas != null) {
            for (int i = 0;
                 i < ordenesMedicas.size();
                 i++) {

                RequerimientoCompraPresupuesto ordenMedica =
                        ordenesMedicas.get(i);

                if (ordenMedica == null
                        || ordenMedica.getDlFileEntryId() == null) {

                    continue;
                }

                if (ordenMedica
                        .getDlFileEntryId()
                        .longValue()
                        == dlFileEntryIdSolicitado) {

                    return ordenMedica;
                }
            }
        }

        throw new Exception(
                "El adjunto solicitado "
                        + "no pertenece al requerimiento informado."
        );
    }

    protected boolean isCheckMethodOnProcessAction() {
        return false;
    }
}
