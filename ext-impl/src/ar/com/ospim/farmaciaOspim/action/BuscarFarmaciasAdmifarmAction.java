package ar.com.ospim.farmaciaOspim.action;

import java.util.Collections;
import java.util.List;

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
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.struts.PortletAction;

import ar.com.ospim.farmaciaOspim.services.BuscarFarmaciasAdmifarmServiceUtil;

public class BuscarFarmaciasAdmifarmAction extends PortletAction {

    private static final Log _log = LogFactoryUtil.getLog(BuscarFarmaciasAdmifarmAction.class);

    private static final String FORWARD = "portlet.farmaciaospim.view";

    private static final int REGISTROS_POR_PAGINA = 100;

    @Override
    public void processAction(
            ActionMapping mapping,
            ActionForm form,
            PortletConfig portletConfig,
            ActionRequest actionRequest,
            ActionResponse actionResponse) throws Exception {
    }

    @Override
    public ActionForward render(
            ActionMapping mapping,
            ActionForm form,
            PortletConfig portletConfig,
            RenderRequest renderRequest,
            RenderResponse renderResponse) throws Exception {

        String tipoFarmacia = ParamUtil.getString(renderRequest, "tipoFarmaciaAdmifarm", "");
        String codigo = ParamUtil.getString(renderRequest, "codigoAdmifarm", "");
        String cuit = ParamUtil.getString(renderRequest, "cuitAdmifarm", "");
        String nombre = ParamUtil.getString(renderRequest, "nombreAdmifarm", "");
        String provincia = ParamUtil.getString(renderRequest, "provinciaAdmifarm", "");
        String localidad = ParamUtil.getString(renderRequest, "localidadAdmifarm", "");
        int pagina = ParamUtil.getInteger(renderRequest, "paginaAdmifarm", 1);

        pagina = Math.max(1, pagina);

        boolean soloUbicaciones = "1".equals(ParamUtil.getString(renderRequest,"soloUbicacionesAdmifarm", ""));
        boolean tipoFarmaciaValido ="501".equals(tipoFarmacia) || "526".equals(tipoFarmacia);

        List<Object[]> farmacias = Collections.emptyList();
        List<Object[]> ubicaciones = Collections.emptyList();

        int totalRegistros = 0;
        int totalPaginas = 0;

        boolean errorBusqueda = false;
        boolean busquedaEjecutada = false;

        if (tipoFarmaciaValido) {

            try {
                ubicaciones = BuscarFarmaciasAdmifarmServiceUtil.listarUbicaciones(tipoFarmacia);

            } catch (Exception e) {
                _log.error("Error consultando ubicaciones Admifarm. Tipo: "+ tipoFarmacia, e);

                errorBusqueda = true;
            }

            if (!soloUbicaciones && !errorBusqueda) {

                busquedaEjecutada = true;

                try {

                    farmacias =
                            BuscarFarmaciasAdmifarmServiceUtil.buscar(
                                    tipoFarmacia,
                                    codigo,
                                    cuit,
                                    nombre,
                                    provincia,
                                    localidad,
                                    pagina,
                                    REGISTROS_POR_PAGINA);

                    if (!farmacias.isEmpty()) {
                        totalRegistros =((Number) farmacias.get(0)[9]).intValue();
                        totalPaginas =(totalRegistros + REGISTROS_POR_PAGINA - 1)/ REGISTROS_POR_PAGINA;
                    }

                } catch (Exception e) {

                    _log.error("Error buscando Farmacias Admifarm. Tipo: "+ tipoFarmacia, e);

                    errorBusqueda = true;
                    farmacias = Collections.emptyList();
                }
            }
        }

        renderRequest.setAttribute("farmaciasAdmifarmResultado", farmacias);
        renderRequest.setAttribute("ubicacionesFarmaciasAdmifarm", ubicaciones);
        renderRequest.setAttribute("paginaFarmaciasAdmifarm", Integer.valueOf(pagina));
        renderRequest.setAttribute("totalRegistrosFarmaciasAdmifarm",Integer.valueOf(totalRegistros));
        renderRequest.setAttribute("totalPaginasFarmaciasAdmifarm",Integer.valueOf(totalPaginas));
        renderRequest.setAttribute("errorBusquedaFarmaciasAdmifarm",Boolean.valueOf(errorBusqueda));
        renderRequest.setAttribute("busquedaEjecutadaFarmaciasAdmifarm",Boolean.valueOf(busquedaEjecutada));

        return mapping.findForward(getForward(renderRequest, FORWARD));
    }
}