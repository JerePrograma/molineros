package ar.com.ospim.farmaciaOspim.services;

import java.util.List;

public class BuscarFarmaciasAdmifarmServiceUtil {

    private static final BuscarFarmaciasAdmifarmServiceImpl service = new BuscarFarmaciasAdmifarmServiceImpl();

    public static List<Object[]> buscar(String codigo, String cuit, String nombre, String provincia, String localidad, int pagina, int limite) throws Exception {
        return service.buscar(codigo,cuit,nombre,provincia,localidad,pagina,limite);
    }
    
    public static List<Object[]> listarUbicaciones() throws Exception {
        return service.listarUbicaciones();
    }
}