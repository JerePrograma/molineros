package ar.com.ospim.farmaciaOspim.action;

import java.io.File;

import javax.portlet.ActionRequest;
import javax.portlet.ActionResponse;
import javax.portlet.PortletConfig;
import javax.portlet.RenderRequest;
import javax.portlet.RenderResponse;

import org.apache.struts.action.ActionForm;
import org.apache.struts.action.ActionForward;
import org.apache.struts.action.ActionMapping;

import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.servlet.SessionErrors;
import com.liferay.portal.kernel.servlet.SessionMessages;
import com.liferay.portal.kernel.upload.UploadPortletRequest;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.model.User;
import com.liferay.portal.struts.PortletAction;
import com.liferay.portal.util.PortalUtil;

import ar.com.ospim.farmaciaOspim.services.ImportarFarmaciasMonotributoServiceUtil;

public class ImportarFarmaciasMonotributoAction extends PortletAction {

    private static final String FORWARD = "portlet.farmaciaospim.view";

    private static final Log _log = LogFactoryUtil.getLog(ImportarFarmaciasMonotributoAction.class);

    @Override
    public void processAction(
            ActionMapping mapping,
            ActionForm form,
            PortletConfig portletConfig,
            ActionRequest actionRequest,
            ActionResponse actionResponse)throws Exception {

        UploadPortletRequest uploadRequest =
            PortalUtil.getUploadPortletRequest(actionRequest);

        String redirect = ParamUtil.getString(uploadRequest, "redirect");

        if (redirect == null || redirect.trim().length() == 0) {
            throw new IllegalStateException("No se recibio URL para Farmacias Monotributo.");
        }

        File archivo = uploadRequest.getFile("archivo");
        String nombreArchivo = uploadRequest.getFileName("archivo");

        SessionErrors.clear(actionRequest);
        SessionMessages.add(actionRequest,"sel_proceso_farmacias_mono");

        if (archivo == null || !archivo.exists() || archivo.length() == 0) {

            SessionErrors.add(actionRequest,"error-farmacias-monotributo-archivo");
            redirigirFarmaciasMonotributo(redirect,actionResponse);

            return;
        }

        if (nombreArchivo == null ||nombreArchivo.trim().length() == 0) {

            SessionErrors.add(actionRequest,"error-farmacias-monotributo-formato");

            redirigirFarmaciasMonotributo(redirect,actionResponse);

            return;
        }

        String nombreNormalizado = nombreArchivo.replace("\\", "/");

        int ultimaBarra = nombreNormalizado.lastIndexOf("/");

        if (ultimaBarra >= 0) {
            nombreNormalizado = nombreNormalizado.substring(ultimaBarra + 1);
        }

        nombreNormalizado = nombreNormalizado.trim();

        if (!"501_monotributo.xlsx".equalsIgnoreCase(nombreNormalizado)) {

            SessionErrors.add(actionRequest,"error-farmacias-monotributo-nombre");
            redirigirFarmaciasMonotributo(redirect,actionResponse);

            return;
        }

        try {

        	User usuario = PortalUtil.getUser(actionRequest);

            if (usuario == null || usuario.isDefaultUser()) {
                throw new IllegalStateException("No se pudo identificar el usuario que realiza la importación.");
            }

            String username = usuario.getScreenName();
            
            int cantidadImportada =ImportarFarmaciasMonotributoServiceUtil.importarFarmaciasMonotributo(archivo, username);
            SessionMessages.add(actionRequest,"farmacias-monotributo-importadas");

        } catch (IllegalArgumentException e) {

            SessionErrors.add(actionRequest,"error-farmacias-monotributo-formato");

        } catch (Exception e) {

            _log.error("Error procesando Farmacias Monotributo",e);

            SessionErrors.add(actionRequest,"error-farmacias-monotributo-procesamiento");
        }

        redirigirFarmaciasMonotributo(redirect,actionResponse);
    }

    private void redirigirFarmaciasMonotributo(String redirect,ActionResponse actionResponse) throws Exception {

        actionResponse.sendRedirect(redirect);
    }

    @Override
    public ActionForward render(
            ActionMapping mapping,
            ActionForm form,
            PortletConfig portletConfig,
            RenderRequest renderRequest,
            RenderResponse renderResponse) throws Exception {

        return mapping.findForward(getForward(renderRequest, FORWARD));
    }
}
