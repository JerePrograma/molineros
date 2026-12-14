package ar.com.ospim.compras.requerimientos.service;

import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa;
import java.util.List;

public class RequerimientoCompraComparativaServiceUtil {

    private static final RequerimientoCompraComparativaServiceImpl service =
            new RequerimientoCompraComparativaServiceImpl();

    public static List<RequerimientoCompraComparativa> listar(int idRequerimiento)
            throws Exception {
        return service.listar(idRequerimiento);
    }

    public static List<RequerimientoCompraComparativa> listar(int idRequerimiento,
            int idPrestador) throws Exception {
        return service.listar(idRequerimiento, idPrestador);
    }

    public static List<RequerimientoCompraDetalle> listarOmitidosRectificacionCotizaciones(
            java.sql.Connection con, int id, int ganador) throws Exception {
        return service.listarOmitidos(con, id, ganador, true);
    }

    public static List<RequerimientoCompraDetalle> listarOmitidosOfertados(java.sql.Connection con, int id, int ganador)
            throws Exception {
        return service.listarOmitidosOfertados(con, id, ganador);
    }

    public static List<RequerimientoCompraDetalle> listarOmitidosOfertados(int idRequerimiento, int ganador)
            throws Exception {
        return service.listarOmitidosOfertados(idRequerimiento, ganador);
    }

    public static List<RequerimientoCompraComparativa> listarParaRecuperacion(int idRequerimiento)
            throws Exception {
        return service.listarParaRecuperacion(idRequerimiento);
    }

    public static List<RequerimientoCompraComparativa> listarParaRecuperacion(java.sql.Connection con,
            int idRequerimiento) throws Exception {
        return service.listarParaRecuperacion(con, idRequerimiento);
    }

    public static void guardar(List<RequerimientoCompraComparativa> comparativas,
            List<Integer> detallesVaciados, String usuario) throws Exception {
        service.guardar(comparativas, detallesVaciados, usuario);
    }

    public static List<RequerimientoCompraComparativa> listar(java.sql.Connection con,
            int idRequerimiento, int idPrestador) throws Exception {
        return service.listar(con, idRequerimiento, idPrestador);
    }

    public static void guardarDatos(java.sql.Connection con,
            List<RequerimientoCompraComparativa> comparativas,
            List<Integer> vaciados, String usuario) throws Exception {
        service.guardarDatos(con, comparativas, vaciados, usuario);
    }
}
