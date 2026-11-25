package ar.com.ospim.farmaciaOspim.action;

import java.io.ByteArrayOutputStream;
import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.util.List;

import javax.portlet.ActionRequest;
import javax.portlet.ActionResponse;
import javax.portlet.PortletConfig;
import javax.portlet.RenderRequest;
import javax.portlet.RenderResponse;
import javax.servlet.http.HttpServletResponse;

import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.struts.action.ActionForm;
import org.apache.struts.action.ActionForward;
import org.apache.struts.action.ActionMapping;

import ar.com.ospim.farmaciaOspim.beans.ImportacionVademecumAdmifarm;
import ar.com.ospim.farmaciaOspim.beans.ImportacionVademecumAdmifarm.Comparacion;
import ar.com.ospim.farmaciaOspim.beans.ImportacionVademecumAdmifarm.Registro;
import ar.com.ospim.farmaciaOspim.helper.VademecumAdmifarmHelper;
import ar.com.ospim.farmaciaOspim.reportes.GeneraVademecumAdmifarmXLS;
import ar.com.ospim.farmaciaOspim.services.VademecumAdmifarmServiceUtil;

import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.servlet.SessionErrors;
import com.liferay.portal.kernel.servlet.SessionMessages;
import com.liferay.portal.kernel.upload.UploadPortletRequest;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.model.User;
import com.liferay.portal.struts.ActionConstants;
import com.liferay.portal.struts.PortletAction;
import com.liferay.portal.util.PortalUtil;
import com.liferay.util.servlet.ServletResponseUtil;

public class ImportarVademecumAdmifarmAction extends PortletAction {

    private static final Log log =
            LogFactoryUtil.getLog(ImportarVademecumAdmifarmAction.class);

    public ActionForward render(ActionMapping mapping, ActionForm form,
            PortletConfig config, RenderRequest request, RenderResponse response)
            throws Exception {
        VademecumAdmifarmHelper.validarPermiso(PortalUtil.getUser(request));
        request.setAttribute("tabs1", "vademecum");
        return mapping.findForward(getForward(request, "portlet.farmaciaospim.view"));
    }

    public void processAction(ActionMapping mapping, ActionForm form,
            PortletConfig config, ActionRequest request, ActionResponse response)
            throws Exception {
        try {
            User usuario = PortalUtil.getUser(request);
            VademecumAdmifarmHelper.validarPermiso(usuario);
            String operacion = ParamUtil.getString(request, "operacion");

            boolean actual = "descargarActual".equals(operacion);
            if (actual || "descargar".equals(operacion)) {
                descargar(request, response, actual);
                return;
            }
            if (operacion.length() > 0 && !"importar".equals(operacion)) {
                throw new IllegalArgumentException("La operacion de Vademecum no es valida.");
            }
            importar(request, usuario);
        } catch (SecurityException e) {
            SessionErrors.add(request, "vademecum-error", e.getMessage());
        } catch (IllegalArgumentException e) {
            SessionErrors.add(request, "vademecum-error", e.getMessage());
        } catch (Exception e) {
            log.error("Error procesando Vademecum Admifarm", e);
            SessionErrors.add(request, "vademecum-error",
                    "No se pudo completar la operacion de Vademecum. "
                            + "Verifique el estado antes de reintentar.");
        }

        HttpServletResponse httpResponse = PortalUtil.getHttpServletResponse(response);
        if (httpResponse != null && httpResponse.isCommitted()) {
            setForward(request, ActionConstants.COMMON_NULL);
            return;
        }
        response.setRenderParameter("struts_action", "/farmaciaospim/view");
        response.setRenderParameter("tabs1", "vademecum");
    }

    private void importar(ActionRequest request, User usuario) throws Exception {
        if (!"POST".equalsIgnoreCase(
                PortalUtil.getHttpServletRequest(request).getMethod())) {
            throw new IllegalArgumentException(
                    "La importacion debe enviarse desde el formulario.");
        }

        UploadPortletRequest upload = PortalUtil.getUploadPortletRequest(request);
        String tipo = ParamUtil.getString(upload, "tipo");
        VademecumAdmifarmHelper.consumirToken(request.getPortletSession(),
                usuario.getUserId(), tipo, ParamUtil.getString(upload, "tokenVademecum"));

        List<Registro> registros = VademecumAdmifarmHelper.leerArchivo(
                upload.getFile("archivo"), upload.getFileName("archivo"), tipo);
        ImportacionVademecumAdmifarm importacion =
                VademecumAdmifarmServiceUtil.importar(tipo, registros);
        Comparacion cambios = VademecumAdmifarmHelper.comparar(
                importacion.getAnteriores(), importacion.getRegistros());

        int cantidadSinRegistro = 0;
        for (Registro registro : importacion.getRegistros()) {
            if (registro.getRegistro() == null) {
                cantidadSinRegistro++;
            }
        }
        String advertencia = "";
        if (cantidadSinRegistro > 0) {
            advertencia = " Advertencia: " + cantidadSinRegistro
                    + " filas se cargaron sin numero de registro.";
        }

        SessionMessages.add(request, "vademecum-importado", "Vademecum " + tipo
                + " importado: " + importacion.getRegistros().size()
                + " registros. Altas: " + cambios.getAltas().size()
                + ". Bajas: " + cambios.getBajas().size()
                + ". Modificaciones: " + cambios.getModificadosDespues().size()
                + ". Sin cambios: " + cambios.getSinCambios() + "." + advertencia);
    }

    private void descargar(ActionRequest request, ActionResponse response, boolean actual)
            throws Exception {
        String tipo = ParamUtil.getString(request, "tipo");
        ImportacionVademecumAdmifarm.getColumnas(tipo);
        HSSFWorkbook libro;
        String version;
        if (actual) {
            List<Registro> registros = VademecumAdmifarmServiceUtil.getRegistrosVigentes(tipo);
            libro = GeneraVademecumAdmifarmXLS.generarVigente(tipo, registros);
            version = "actual";
        } else {
            Timestamp fecha;
            try {
                fecha = Timestamp.valueOf(ParamUtil.getString(request, "fecha"));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("La fecha de importacion no es valida.");
            }
            ImportacionVademecumAdmifarm importacion =
                    VademecumAdmifarmServiceUtil.getImportacion(tipo, fecha);
            libro = GeneraVademecumAdmifarmXLS.generar(tipo, importacion);
            version = new SimpleDateFormat("yyyyMMdd_HHmmss").format(fecha);
        }
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        try {
            libro.write(salida);
        } finally {
            libro.close();
        }

        byte[] contenido = salida.toByteArray();
        HttpServletResponse httpResponse = PortalUtil.getHttpServletResponse(response);
        if (httpResponse == null) {
            throw new IllegalStateException("No se pudo preparar la descarga.");
        }
        String nombre = "vademecum_" + tipo + "_" + version + ".xls";
        httpResponse.setContentType("application/vnd.ms-excel");
        httpResponse.setHeader("Content-Disposition", "attachment; filename=\"" + nombre + "\"");
        httpResponse.setHeader("Cache-Control", "no-store");
        ServletResponseUtil.write(httpResponse, contenido);
        setForward(request, ActionConstants.COMMON_NULL);
    }

    protected boolean isCheckMethodOnProcessAction() {
        // El enlace de descarga se conserva. La importacion exige POST en importar().
        return false;
    }
}
