package ar.com.ospim.compras.requerimientos.service;

public class OrdenCompraCorreoServiceUtil {

    private static final OrdenCompraCorreoServiceImpl servicio = new OrdenCompraCorreoServiceImpl();

    public static OrdenCompraCorreoServiceImpl.Estado consultar(int idRequerimiento, int idOrden) throws Exception {
        return servicio.consultar(idRequerimiento, idOrden);
    }

    public static String obtenerEmailOrdenCompra(int idPrestador) throws Exception {
        return servicio.obtenerEmailOrdenCompra(idPrestador);
    }

    public static boolean reservar(int idRequerimiento, int idOrden, int version, int idPrestador,
            String token, String usuario) throws Exception {
        return servicio.reservar(idRequerimiento, idOrden, version, idPrestador, token, usuario);
    }

    public static boolean finalizar(int idRequerimiento, int idOrden, String token, String estado) throws Exception {
        return servicio.finalizar(idRequerimiento, idOrden, token, estado);
    }
}
