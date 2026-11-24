package ar.com.ospim.compras.requerimientos.helper;

import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrden;
import ar.com.ospim.compras.requerimientos.service.OrdenCompraCorreoServiceImpl.Estado;
import ar.com.ospim.compras.requerimientos.service.OrdenCompraCorreoServiceUtil;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import java.util.UUID;

public class OrdenCompraCorreoHelper {

    private static final Log _log = LogFactoryUtil.getLog(OrdenCompraCorreoHelper.class);
    private final RequerimientoCompraOrdenHelper ordenes;
    private final RequerimientoCompraOrdenPdfHelper documentos;
    private final CotizacionPrestadorMailHelper correo;

    public OrdenCompraCorreoHelper() {
        this(new RequerimientoCompraOrdenHelper(), new RequerimientoCompraOrdenPdfHelper(),
                new CotizacionPrestadorMailHelper());
    }

    OrdenCompraCorreoHelper(RequerimientoCompraOrdenHelper ordenes, RequerimientoCompraOrdenPdfHelper documentos,
            CotizacionPrestadorMailHelper correo) {
        this.ordenes = ordenes;
        this.documentos = documentos;
        this.correo = correo;
    }

    public Estado consultar(int idRequerimiento, int idOrden) throws Exception {
        return OrdenCompraCorreoServiceUtil.consultar(idRequerimiento, idOrden);
    }

    public void enviar(int idRequerimiento, int idOrden, int version, String usuario) throws Exception {
        if (idRequerimiento <= 0 || idOrden <= 0 || version < 0 || usuario == null
                || usuario.trim().length() == 0 || usuario.length() > 100) {
            throw new IllegalArgumentException("Los datos de la solicitud de correo de OC son invalidos.");
        }
        RequerimientoCompraOrden orden = ordenes.preparar(idRequerimiento, usuario);
        RequerimientoCompra req = orden == null ? null : orden.getRequerimiento();
        if (req == null || !req.isActivo() || !req.isOrdenCompra()
                || req.getIdRequerimientoCompra() != idRequerimiento || orden.getIdRequerimientoCompra() != idRequerimiento
                || orden.getIdOrdenCompra() != idOrden || orden.getVersionEdicion() != version) {
            throw new IllegalArgumentException("La OC cambio o ya no esta vigente. Vuelva a consultarla.");
        }
        int prestador = req.getIdPrestadorAdjudicadoInt();
        String[] destinatarios = resolverDestinatarios(prestador);
        byte[] pdf = documentos.generar(orden);
        String nombre = "OrdenCompra_" + idOrden + ".pdf";
        String asunto = "Orden de Compra Nro. " + idOrden + " - OSPIM";
        String cuerpo = "Estimado proveedor,\n\nAdjuntamos la Orden de Compra Nro. " + idOrden
                + ".\n\nDepartamento de Compras\nOSPIM";
        correo.construirMultipart(cuerpo, pdf, nombre, null);
        correo.validarConfiguracionEnvio();

        String token = UUID.randomUUID().toString();
        if (!reservar(idRequerimiento, idOrden, version, prestador, token, usuario)) {
            throw new IllegalArgumentException("La OC cambio, ya tiene un envio o hay otro intento en curso. "
                    + "Vuelva a consultarla.");
        }
        try {
            correo.enviar(destinatarios, new String[0], asunto, cuerpo, pdf, nombre, null);
        } catch (Exception e) {
            boolean rechazado = CotizacionPrestadorMailHelper.esRechazoSmtpConfirmado(e);
            if (registrarResultado(idRequerimiento, idOrden, token, rechazado ? "RECHAZADO" : "INCIERTO")
                    && rechazado) {
                throw new IllegalArgumentException("El servidor de correo rechazo el envio. "
                        + "Revise la causa antes de volver a enviarlo.");
            }
            throw new IllegalArgumentException("El envio puede haber sido aceptado total o parcialmente. "
                    + "Quedo bloqueado el reenvio hasta verificar el resultado.");
        }
        if (!registrarResultado(idRequerimiento, idOrden, token, "ENVIADO")) {
            throw new IllegalArgumentException("El servidor de correo acepto la OC, pero no se pudo confirmar "
                    + "la fecha de envio. Verifique el registro antes de continuar.");
        }
    }

    String[] resolverDestinatarios(int prestador) throws Exception {
        if (prestador <= 0) throw new IllegalArgumentException("La OC carece de un prestador adjudicado.");
        String especifico = OrdenCompraCorreoServiceUtil.obtenerEmailOrdenCompra(prestador);
        return new NotificarCotizacionPrestadorHelper().resolverDestinosOrdenCompra(prestador, especifico);
    }

    boolean reservar(int idRequerimiento, int idOrden, int version, int prestador,
            String token, String usuario) throws Exception {
        return OrdenCompraCorreoServiceUtil.reservar(idRequerimiento, idOrden, version, prestador, token, usuario);
    }

    boolean finalizar(int idRequerimiento, int idOrden, String token, String estado) throws Exception {
        return OrdenCompraCorreoServiceUtil.finalizar(idRequerimiento, idOrden, token, estado);
    }

    private boolean registrarResultado(int idRequerimiento, int idOrden, String token, String estado) {
        try {
            if (finalizar(idRequerimiento, idOrden, token, estado)) return true;
            _log.error("La reserva de correo de la OC " + idOrden + " no confirmo el resultado " + estado + ".");
        } catch (Exception e) {
            _log.error("Fallo el registro del resultado " + estado + " del correo de OC " + idOrden + ".", e);
        }
        return false;
    }
}
