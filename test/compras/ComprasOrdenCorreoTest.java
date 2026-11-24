package ar.com.ospim.compras.requerimientos.helper;

import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrden;
import ar.com.ospim.global.services.TraeListasServiceImpl;
import ar.com.ospim.global.services.TraeListasServiceUtil;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.List;
import javax.mail.AuthenticationFailedException;

/** Ejecuta la coordinacion real. Sustituye la carga de OC, Jasper, el padron, la reserva y SMTP. */
public class ComprasOrdenCorreoTest {

    private static final byte[] PDF = { 37, 80, 68, 70, 45, 49, 46, 52 };

    private static class Datos extends RequerimientoCompraOrdenHelper {
        final RequerimientoCompraOrden orden = new RequerimientoCompraOrden();

        Datos() {
            RequerimientoCompra req = new RequerimientoCompra() {
                public boolean isOrdenCompra() { return true; }
                public int getIdPrestadorAdjudicadoInt() { return 17; }
            };
            req.setIdRequerimientoCompra(11);
            orden.setIdRequerimientoCompra(11);
            orden.setIdOrdenCompra(22);
            orden.setVersionEdicion(3);
            orden.setRequerimiento(req);
        }

        public RequerimientoCompraOrden preparar(int id, String usuario) { return orden; }
    }

    private static class Documento extends RequerimientoCompraOrdenPdfHelper {
        public byte[] generar(RequerimientoCompraOrden orden) {
            exigir(orden.getIdOrdenCompra() == 22, "OC del adjunto");
            return PDF;
        }
    }

    private static class Correo extends CotizacionPrestadorMailHelper {
        int envios;
        Exception fallo;

        public void validarConfiguracionEnvio() { }

        public void enviar(String[] destinos, String[] copia, String asunto, String cuerpo, byte[] pdf,
                String nombre, List<AdjuntoOrdenMedica> adjuntos) throws Exception {
            exigir(destinos.length == 1 && destinos[0].equals("oc@example.invalid"), "destino del padron");
            exigir(copia.length == 0 && adjuntos == null && nombre.equals("OrdenCompra_22.pdf")
                    && pdf == PDF && asunto.indexOf("22") >= 0, "contenido");
            envios++;
            if (fallo != null) throw fallo;
        }
    }

    private static class Operacion extends OrdenCompraCorreoHelper {
        String reserva;
        String estado;
        boolean fallaConfirmacion;

        Operacion(Correo correo) { super(new Datos(), new Documento(), correo); }

        String[] resolverDestinatarios(int prestador) {
            exigir(prestador == 17, "prestador adjudicado");
            return new String[] {"oc@example.invalid"};
        }

        boolean reservar(int req, int orden, int version, int prestador, String token, String usuario) {
            exigir(req == 11 && orden == 22 && version == 3 && prestador == 17 && usuario.equals("compras"), "reserva");
            if (reserva != null) return false;
            reserva = token;
            return true;
        }

        boolean finalizar(int req, int orden, String token, String resultado) {
            exigir(reserva.equals(token), "titular de reserva");
            if (fallaConfirmacion) return false;
            estado = resultado;
            if ("RECHAZADO".equals(resultado)) reserva = null;
            return true;
        }
    }

    private static void exigir(boolean cumple, String mensaje) {
        if (!cumple) throw new AssertionError(mensaje);
    }

    private static void rechazo(Operacion op, int version) throws Exception {
        try {
            op.enviar(11, 22, version, "compras");
            throw new AssertionError("Se esperaba un rechazo.");
        } catch (IllegalArgumentException esperado) {
            exigir(esperado.getMessage().length() > 0, "motivo");
        }
    }

    private static class Padron extends NotificarCotizacionPrestadorHelper {
        int consultas;
        String contacto = "cotizaciones@example.invalid;cotizaciones@example.invalid";

        boolean qa;
        protected boolean redireccionQaHabilitada() { return qa; }

        String resolverContactosCotizacion(int prestador) {
            exigir(prestador == 17, "padron del adjudicado");
            consultas++;
            return contacto;
        }
    }

    private static void probarDestinos() throws Exception {
        Padron padron = new Padron();
        String[] destinos = padron.resolverDestinosOrdenCompra(17, "oc@example.invalid");
        exigir(destinos.length == 1 && destinos[0].equals("oc@example.invalid") && padron.consultas == 0,
                "buzon especifico preferente");
        destinos = padron.resolverDestinosOrdenCompra(17, "  ");
        exigir(destinos.length == 1 && destinos[0].equals("cotizaciones@example.invalid")
                && padron.consultas == 1, "contactos de cotizacion deduplicados");
        try {
            padron.resolverDestinosOrdenCompra(17, "invalido");
            throw new AssertionError("Se envio a otro buzon pese a un especifico invalido.");
        } catch (IllegalArgumentException correcto) {
            exigir(padron.consultas == 1, "sin sustitucion del correo explicito invalido");
        }
        padron.contacto = "invalido;<fuera@example.invalid>";
        try {
            padron.resolverDestinosOrdenCompra(17, null);
            throw new AssertionError("Acepto direcciones de cotizacion invalidas en produccion.");
        } catch (IllegalArgumentException correcto) {
            exigir(padron.consultas == 2, "rechazo sin redireccion de produccion");
        }
        padron.contacto = null;
        try {
            padron.resolverDestinosOrdenCompra(17, null);
            throw new AssertionError("Acepto un prestador sin destinatarios.");
        } catch (IllegalArgumentException correcto) {
            exigir(padron.consultas == 3, "rechazo con contactos vacios");
        }
    }

    private static void probarRedireccionQa() throws Exception {
        Field instancia = TraeListasServiceUtil.class.getDeclaredField("instance");
        instancia.setAccessible(true);
        Object original = instancia.get(null);
        try {
            instancia.set(null, new TraeListasServiceImpl() {
                public String getSystemConfig(String clave) {
                    exigir("REQUERIMIENTO_EMAIL_QA".equals(clave), "configuracion QA");
                    return "prueba@example.invalid";
                }
            });
            Padron padron = new Padron();
            padron.qa = true;
            String[] destinos = padron.resolverDestinosOrdenCompra(17, "oc@example.invalid");
            exigir(destinos.length == 1 && destinos[0].equals("prueba@example.invalid"), "destino exclusivo QA");
            padron.contacto = null;
            destinos = padron.resolverDestinosOrdenCompra(17, null);
            exigir(destinos.length == 1 && destinos[0].equals("prueba@example.invalid"), "QA sin correo real");
        } finally {
            instancia.set(null, original);
        }
    }

    public static void main(String[] args) throws Exception {
        probarDestinos();
        probarRedireccionQa();
        Correo correo = new Correo();
        Operacion op = new Operacion(correo);
        rechazo(op, 2);
        exigir(correo.envios == 0 && op.reserva == null, "version obsoleta");
        op.enviar(11, 22, 3, "compras");
        rechazo(op, 3);
        exigir(correo.envios == 1 && "ENVIADO".equals(op.estado), "aceptacion y doble envio");

        correo = new Correo();
        correo.fallo = new AuthenticationFailedException();
        op = new Operacion(correo);
        rechazo(op, 3);
        exigir("RECHAZADO".equals(op.estado) && op.reserva == null, "rechazo definitivo");
        correo.fallo = null;
        op.enviar(11, 22, 3, "compras");
        exigir(correo.envios == 2 && "ENVIADO".equals(op.estado), "reintento luego de rechazo");

        correo = new Correo();
        correo.fallo = new IOException("Sin respuesta SMTP");
        op = new Operacion(correo);
        rechazo(op, 3);
        rechazo(op, 3);
        exigir(correo.envios == 1 && "INCIERTO".equals(op.estado), "resultado incierto");

        correo = new Correo();
        op = new Operacion(correo);
        op.fallaConfirmacion = true;
        rechazo(op, 3);
        rechazo(op, 3);
        exigir(correo.envios == 1 && op.reserva != null && op.estado == null, "aceptacion sin registro");
        System.out.println("OK correo OC: adjunto y adjudicado, version, aceptacion, rechazo, reintento e incertidumbre.");
    }
}
