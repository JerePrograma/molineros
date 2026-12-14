package ar.com.ospim.farmaciaOspim.services;

import java.util.List;

public class BuscarFarmaciasAdmifarmServiceUtil {

    private static final BuscarFarmaciasAdmifarmServiceImpl service = new BuscarFarmaciasAdmifarmServiceImpl();

    public static List<Object[]> buscar(
            String tipoFarmacia,
            String codigo,
            String cuit,
            String nombre,
            String provincia,
            String localidad,
            int pagina,
            int limite) throws Exception {

        return service.buscar(
                tipoFarmacia,
                codigo,
                cuit,
                nombre,
                provincia,
                localidad,
                pagina,
                limite);
    }

    public static List<Object[]> listarUbicaciones(
            String tipoFarmacia) throws Exception {

        return service.listarUbicaciones(tipoFarmacia);
    }
}