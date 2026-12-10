package ar.com.ospim.compras.requerimientos.action;

import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.documentos.DocumentoLibraryComprasHelper;
import ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper;
import ar.com.ospim.compras.requerimientos.helper.ExportarRequerimientosCompraHelper;
import ar.com.ospim.util.PermissionUtil;
import ar.com.ospim.compras.requerimientos.helper.PresupuestoCompraHelper;

import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.model.User;
import com.liferay.portal.security.auth.PrincipalException;
import com.liferay.portal.struts.ActionConstants;
import com.liferay.portal.struts.PortletAction;
import com.liferay.portal.theme.ThemeDisplay;
import com.liferay.portal.util.PortalUtil;
import com.liferay.portal.util.WebKeys;
import com.liferay.portlet.documentlibrary.model.DLFileEntry;
import com.liferay.portlet.documentlibrary.service.DLFileEntryLocalServiceUtil;

import javax.portlet.ActionRequest;
import javax.portlet.ActionResponse;
import javax.portlet.PortletConfig;
import javax.servlet.http.HttpServletResponse;

import org.apache.struts.action.ActionForm;
import org.apache.struts.action.ActionMapping;

public class DescargarPresupuestoCompraAction extends PortletAction {

    private static final Log _log = LogFactoryUtil.getLog(DescargarPresupuestoCompraAction.class);

    public void processAction(ActionMapping mapping, ActionForm form, PortletConfig config,
            ActionRequest request, ActionResponse response) throws Exception {
        try {
            User user = PortalUtil.getUser(request);
            ThemeDisplay theme = (ThemeDisplay) request.getAttribute(WebKeys.THEME_DISPLAY);
            if (theme == null || !theme.isSignedIn() || theme.getScopeGroupId() <= 0
                    || user == null || user.getUserId() != theme.getUserId()
                    || user.getCompanyId() != theme.getCompanyId()
                    || !ExportarRequerimientosCompraHelper.puedeConsultar(user)) {
                throw new PrincipalException();
            }

            long sitioHistorial = 0L;
            if (ParamUtil.getBoolean(request, "presupuesto_retirado")) {
                if (!PermissionUtil.userContainsRole(user, ConfiguracionComprasHelper.getRolAbmCompras())) {
                    throw new PrincipalException();
                }
                sitioHistorial = theme.getScopeGroupId();
            }
            int idCompra = ParamUtil.getInteger(request, "id_requerimiento_compra");
            int idPresupuesto = ParamUtil.getInteger(request, "id_requerimiento_presupuesto");
            RequerimientoCompraPresupuesto presupuesto = PresupuestoCompraHelper.obtenerPresupuestoVisible(idCompra, idPresupuesto, sitioHistorial);
            DLFileEntry entry = DLFileEntryLocalServiceUtil.getDLFileEntry(
                    presupuesto.getDlFileEntryId().longValue());
            if (entry == null || entry.getCompanyId() != theme.getCompanyId()
                    || entry.getGroupId() != theme.getScopeGroupId()
                    || !DocumentoLibraryComprasHelper.coincideIdentidadAsociacionDocumento(presupuesto, entry)) {
                throw new PrincipalException();
            }

            byte[] pdf = DocumentoLibraryComprasHelper.leerContenidoDocumentLibrary(entry);
            if (pdf == null || pdf.length < 5 || pdf[0] != '%' || pdf[1] != 'P'
                    || pdf[2] != 'D' || pdf[3] != 'F' || pdf[4] != '-') {
                throw new IllegalStateException("El presupuesto no contiene un PDF valido.");
            }
            presupuesto = PresupuestoCompraHelper.obtenerPresupuestoVisible(idCompra, idPresupuesto, sitioHistorial);
            if (!DocumentoLibraryComprasHelper.coincideIdentidadAsociacionDocumento(presupuesto, entry)) {
                throw new PrincipalException();
            }

            HttpServletResponse http = PortalUtil.getHttpServletResponse(response);
            RespuestaDocumentoCompraUtil.enviar(http, pdf, "application/pdf", presupuesto.getNombreOriginal(), false);
            setForward(request, ActionConstants.COMMON_NULL);
        } catch (Exception e) {
            _log.error("No se pudo descargar el presupuesto del requerimiento.", e);
            PortalUtil.sendError(e, request, response);
        }
    }

    protected boolean isCheckMethodOnProcessAction() {
        return false;
    }
}
