package ar.com.ospim.compras.requerimientos.helper;

import ar.com.ospim.automatico.ReportesScheduler.ReportesAutomaticosConfiguracion;
import ar.com.ospim.automatico.service.ReportesServiceUtil;
import ar.com.ospim.compras.requerimientos.documentos.DocumentoLibraryComprasHelper;
import ar.com.ospim.mail.MailUtils;

import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.sun.mail.smtp.SMTPSendFailedException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

import javax.activation.DataHandler;
import javax.activation.DataSource;
import javax.mail.Address;
import javax.mail.Message;
import javax.mail.Multipart;
import javax.mail.SendFailedException;
import javax.mail.MessagingException;
import javax.mail.Session;
import javax.mail.Transport;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeBodyPart;
import javax.mail.internet.MimeMessage;
import javax.mail.internet.MimeMultipart;
import javax.mail.internet.MimeUtility;

public class CotizacionPrestadorMailHelper {

    private static final Log _log =
            LogFactoryUtil.getLog(
                    CotizacionPrestadorMailHelper.class
            );

    public void enviar(
            String emailDestino,
            String asunto,
            String cuerpo,
            byte[] pedidoPresupuestoPdf,
            String nombrePedidoPresupuestoPdf)
            throws Exception {

        enviar(
                emailDestino,
                null,
                asunto,
                cuerpo,
                pedidoPresupuestoPdf,
                nombrePedidoPresupuestoPdf
        );
    }

    public void enviar(
            String emailDestino,
            String[] emailsCopia,
            String asunto,
            String cuerpo,
            byte[] pedidoPresupuestoPdf,
            String nombrePedidoPresupuestoPdf)
            throws Exception {

        enviarInterno(
                new String[] {
                        emailDestino
                },
                emailsCopia,
                asunto,
                cuerpo,
                pedidoPresupuestoPdf,
                nombrePedidoPresupuestoPdf,
                null
        );
    }

    /**
     * Contrato legacy de una única Orden médica.
     */
    public void enviar(
            String emailDestino,
            String asunto,
            String cuerpo,
            byte[] pedidoPresupuestoPdf,
            String nombrePedidoPresupuestoPdf,
            byte[] ordenMedica,
            String nombreOrdenMedica,
            String contentTypeOrdenMedica)
            throws Exception {

        enviar(
                emailDestino,
                null,
                asunto,
                cuerpo,
                pedidoPresupuestoPdf,
                nombrePedidoPresupuestoPdf,
                ordenMedica,
                nombreOrdenMedica,
                contentTypeOrdenMedica
        );
    }

    /**
     * Contrato legacy de una única Orden médica + BCC.
     */
    public void enviar(
            String emailDestino,
            String[] emailsCopia,
            String asunto,
            String cuerpo,
            byte[] pedidoPresupuestoPdf,
            String nombrePedidoPresupuestoPdf,
            byte[] ordenMedica,
            String nombreOrdenMedica,
            String contentTypeOrdenMedica)
            throws Exception {

        validarOrdenMedica(
                ordenMedica,
                nombreOrdenMedica,
                contentTypeOrdenMedica
        );

        List<AdjuntoOrdenMedica> ordenesMedicas =
                new ArrayList<AdjuntoOrdenMedica>(1);

        ordenesMedicas.add(
                new AdjuntoOrdenMedica(
                        ordenMedica,
                        nombreOrdenMedica,
                        contentTypeOrdenMedica
                )
        );

        enviarInterno(
                new String[] {
                        emailDestino
                },
                emailsCopia,
                asunto,
                cuerpo,
                pedidoPresupuestoPdf,
                nombrePedidoPresupuestoPdf,
                ordenesMedicas
        );
    }

    /**
     * Contrato canónico: un único mensaje SMTP con 0..N Órdenes médicas.
     */
    public void enviar(
            String emailDestino,
            String[] emailsCopia,
            String asunto,
            String cuerpo,
            byte[] pedidoPresupuestoPdf,
            String nombrePedidoPresupuestoPdf,
            List<AdjuntoOrdenMedica> ordenesMedicas)
            throws Exception {

        enviarInterno(
                new String[] {
                        emailDestino
                },
                emailsCopia,
                asunto,
                cuerpo,
                pedidoPresupuestoPdf,
                nombrePedidoPresupuestoPdf,
                ordenesMedicas
        );
    }

    public void enviar(
            String[] emailsDestino,
            String[] emailsCopia,
            String asunto,
            String cuerpo,
            byte[] pedidoPresupuestoPdf,
            String nombrePedidoPresupuestoPdf,
            List<AdjuntoOrdenMedica> ordenesMedicas)
            throws Exception {

        enviarInterno(
                emailsDestino,
                emailsCopia,
                asunto,
                cuerpo,
                pedidoPresupuestoPdf,
                nombrePedidoPresupuestoPdf,
                ordenesMedicas
        );
    }

    /** Valida la configuracion antes de reservar; no crea Session ni Transport. */
    public void validarConfiguracionEnvio() throws Exception {
        prepararConfiguracionEnvio(ReportesServiceUtil.getConfiguracion());
    }

    private Properties prepararConfiguracionEnvio(ReportesAutomaticosConfiguracion configuracion)
            throws Exception {
        if (configuracion == null) {
            throw new Exception(
                    "No se encontró la configuración "
                            + "de correo de reportes automáticos."
            );
        }

        Properties propiedades =
                new Properties();

        propiedades.putAll(
                MailUtils.getMailServerProperties()
        );

        propiedades.setProperty(
                "mail.smtp.starttls.enable",
                "true"
        );

        propiedades.setProperty(
                "mail.smtp.starttls.required",
                "true"
        );

        propiedades.setProperty(
                "mail.smtp.ssl.protocols",
                "TLSv1.2"
        );

        /*
         * Si un prestador posee varios emails, se intenta enviar
         * a todos los destinatarios válidos aunque alguno falle.
         */
        propiedades.setProperty(
                "mail.smtp.sendpartial",
                "true"
        );

        propiedades.setProperty(
                "mail.smtp.reportsuccess",
                "false"
        );

        String usuarioSmtp =
                normalizar(
                        propiedades.getProperty(
                                "mail.smtp.user"
                        )
                );

        String password =
                configuracion.getPass();

        String remitente =
                normalizar(
                        configuracion.getMailFrom()
                );

        if (usuarioSmtp == null) {
            throw new Exception(
                    "La configuración SMTP no tiene "
                            + "usuario informado."
            );
        }

        if (isEmpty(password)) {
            throw new Exception(
                    "La configuración de correo "
                            + "no tiene contraseña informada."
            );
        }

        if (remitente == null) {
            remitente = usuarioSmtp;
        }

        validarEmail(
                remitente,
                "remitente"
        );

        return propiedades;
    }

    private void enviarInterno(
            String[] emailsDestino,
            String[] emailsCopia,
            String asunto,
            String cuerpo,
            byte[] pedidoPresupuestoPdf,
            String nombrePedidoPresupuestoPdf,
            List<AdjuntoOrdenMedica> ordenesMedicas)
            throws Exception {

        prepararEnvio(emailsDestino, emailsCopia, asunto, cuerpo, pedidoPresupuestoPdf,
                nombrePedidoPresupuestoPdf, ordenesMedicas).enviar();
    }

    public interface EnvioPreparado {
        void enviar() throws Exception;
    }

    EnvioPreparado prepararEnvio(final String[] emailsDestino, final String[] emailsCopia,
            String asunto, String cuerpo, byte[] pedidoPresupuestoPdf, String nombrePedidoPresupuestoPdf,
            List<AdjuntoOrdenMedica> ordenesMedicas) throws Exception {
        validarParametros(
                emailsDestino,
                emailsCopia,
                asunto,
                cuerpo
        );

        ReportesAutomaticosConfiguracion configuracion =
                ReportesServiceUtil.getConfiguracion();

        Properties propiedades = prepararConfiguracionEnvio(configuracion);
        final String usuarioSmtp = normalizar(propiedades.getProperty("mail.smtp.user"));
        final String password = configuracion.getPass();
        String remitente = normalizar(configuracion.getMailFrom());
        if (remitente == null) remitente = usuarioSmtp;
        // JavaMail usa mail.from para crear el Message-ID sin consultar DNS.
        propiedades.setProperty("mail.from", remitente);

        final Session session =
                Session.getInstance(
                        propiedades,
                        null
                );

        session.setDebug(
                Boolean.parseBoolean(
                        propiedades.getProperty(
                                "mail.debug",
                                "false"
                        )
                )
        );

        final MimeMessage mensaje =
                new MimeMessage(session);

        mensaje.setFrom(
                new InternetAddress(
                        remitente,
                        true
                )
        );

        agregarDestinatariosPrincipales(
                mensaje,
                emailsDestino
        );

        agregarDestinatariosCopia(
                mensaje,
                emailsCopia
        );

        mensaje.setSubject(
                asunto,
                "UTF-8"
        );

        Multipart multipart =
                construirMultipart(
                        cuerpo,
                        pedidoPresupuestoPdf,
                        nombrePedidoPresupuestoPdf,
                        ordenesMedicas
                );

        mensaje.setContent(
                multipart
        );

        mensaje.setSentDate(
                new Date()
        );

        mensaje.saveChanges();
        final int cantidadAdjuntos = ordenesMedicas != null ? ordenesMedicas.size() : 0;
        return new EnvioPreparado() {
            public void enviar() throws Exception {
                transmitir(session, mensaje, usuarioSmtp, password, emailsDestino, emailsCopia, cantidadAdjuntos);
            }
        };
    }

    private void transmitir(Session session, MimeMessage mensaje, String usuarioSmtp, String password,
            String[] emailsDestino, String[] emailsCopia, int cantidadAdjuntos) throws Exception {
        Transport transport = null;
        boolean enviado = false;

        try {
            transport =
                    session.getTransport("smtp");

            transport.connect(
                    usuarioSmtp,
                    password
            );

            transport.sendMessage(
                    mensaje,
                    mensaje.getAllRecipients()
            );

            enviado = true;

            if (_log.isDebugEnabled()) {
                _log.debug(
                        "Correo de cotización aceptado por el servidor SMTP. "
                                + "ordenesMedicasAdjuntas="
                                + cantidadAdjuntos
                );
            }

        } catch (SendFailedException e) {

            int destinosEnviados =
                    contarDireccionesEnviadas(
                            e.getValidSentAddresses(),
                            emailsDestino
                    );

            boolean copiaEnviada =
                    contarDireccionesEnviadas(
                            e.getValidSentAddresses(),
                            emailsCopia
                    ) > 0;

            if (destinosEnviados > 0) {

                enviado = true;

                _log.warn(
                        "El envío SMTP de cotización fue parcial. "
                                + "destinatariosEnviados="
                                + destinosEnviados
                                + ", destinatariosTotales="
                                + emailsDestino.length,
                        e
                );

                throw new EnvioParcialException(
                        destinosEnviados,
                        emailsDestino.length,
                        copiaEnviada,
                        e
                );
            }

            _log.error(
                    "Falló el envío SMTP de cotización.",
                    e
            );

            throw e;

        } catch (Exception e) {

            _log.error(
                    "Falló el envío SMTP de cotización.",
                    e
            );

            throw e;

        } finally {
            cerrarTransport(
                    transport,
                    enviado
            );
        }
    }

    /**
     * Contrato legacy conservado.
     */
    protected Multipart construirMultipart(
            String cuerpo,
            byte[] pedidoPresupuestoPdf,
            String nombrePedidoPresupuestoPdf,
            byte[] ordenMedica,
            String nombreOrdenMedica,
            String contentTypeOrdenMedica)
            throws Exception {

        List<AdjuntoOrdenMedica> ordenesMedicas =
                null;

        boolean incluyeOrdenMedica =
                ordenMedica != null
                        || nombreOrdenMedica != null
                        || contentTypeOrdenMedica != null;

        if (incluyeOrdenMedica) {
            validarOrdenMedica(
                    ordenMedica,
                    nombreOrdenMedica,
                    contentTypeOrdenMedica
            );

            ordenesMedicas =
                    new ArrayList<AdjuntoOrdenMedica>(1);

            ordenesMedicas.add(
                    new AdjuntoOrdenMedica(
                            ordenMedica,
                            nombreOrdenMedica,
                            contentTypeOrdenMedica
                    )
            );
        }

        return construirMultipart(
                cuerpo,
                pedidoPresupuestoPdf,
                nombrePedidoPresupuestoPdf,
                ordenesMedicas
        );
    }

    protected Multipart construirMultipart(
            String cuerpo,
            byte[] pedidoPresupuestoPdf,
            String nombrePedidoPresupuestoPdf,
            List<AdjuntoOrdenMedica> ordenesMedicas)
            throws Exception {

        if (cuerpo == null) {
            throw new Exception(
                    "Debe informar el cuerpo del correo."
            );
        }

        validarPedidoPresupuesto(
                pedidoPresupuestoPdf,
                nombrePedidoPresupuestoPdf
        );

        validarOrdenesMedicas(
                ordenesMedicas
        );

        MimeBodyPart parteTexto =
                new MimeBodyPart();

        parteTexto.setText(
                cuerpo,
                "UTF-8"
        );

        Multipart multipart =
                new MimeMultipart();

        multipart.addBodyPart(
                parteTexto
        );

        multipart.addBodyPart(
                crearParteAdjunto(
                        pedidoPresupuestoPdf,
                        nombrePedidoPresupuestoPdf,
                        "application/pdf"
                )
        );

        for (int i = 0;
             ordenesMedicas != null
                     && i < ordenesMedicas.size();
             i++) {

            AdjuntoOrdenMedica ordenMedica =
                    ordenesMedicas.get(i);

            multipart.addBodyPart(
                    crearParteAdjunto(
                            ordenMedica.getContenido(),
                            ordenMedica.getNombre(),
                            ordenMedica.getContentType()
                    )
            );
        }

        return multipart;
    }

    private MimeBodyPart crearParteAdjunto(
            byte[] contenido,
            String nombre,
            String contentType)
            throws Exception {

        MimeBodyPart parte =
                new MimeBodyPart();

        parte.setDataHandler(
                new DataHandler(
                        new AdjuntoDataSource(
                                contenido,
                                nombre,
                                contentType
                        )
                )
        );

        parte.setFileName(
                MimeUtility.encodeText(
                        nombre,
                        "UTF-8",
                        null
                )
        );

        return parte;
    }

    private void validarParametros(
            String[] emailsDestino,
            String[] emailsCopia,
            String asunto,
            String cuerpo)
            throws Exception {

        validarEmailsDestino(
                emailsDestino
        );

        validarEmailsCopia(
                emailsCopia
        );

        if (isEmpty(asunto)) {
            throw new Exception(
                    "Debe informar el asunto del correo."
            );
        }

        if (cuerpo == null) {
            throw new Exception(
                    "Debe informar el cuerpo del correo."
            );
        }
    }

    private void validarEmailsDestino(
            String[] emailsDestino)
            throws Exception {

        if (emailsDestino == null
                || emailsDestino.length == 0) {

            throw new Exception(
                    "Debe informar al menos un email destino."
            );
        }

        for (int i = 0;
             i < emailsDestino.length;
             i++) {

            if (isEmpty(
                    emailsDestino[i]
            )) {

                throw new Exception(
                        "Existe un email destino vacío."
                );
            }

            validarEmail(
                    emailsDestino[i],
                    "destino"
            );
        }
    }

    private void validarPedidoPresupuesto(
            byte[] pedidoPresupuestoPdf,
            String nombrePedidoPresupuestoPdf)
            throws Exception {

        if (pedidoPresupuestoPdf == null
                || pedidoPresupuestoPdf.length == 0) {

            throw new Exception(
                    "El pedido de presupuesto PDF "
                            + "no fue generado."
            );
        }

        if (isEmpty(nombrePedidoPresupuestoPdf)
                || !nombrePedidoPresupuestoPdf
                .toLowerCase(Locale.ENGLISH)
                .endsWith(".pdf")) {

            throw new Exception(
                    "El nombre del adjunto PDF "
                            + "no es válido."
            );
        }
    }

    private void validarOrdenesMedicas(
            List<AdjuntoOrdenMedica> ordenesMedicas)
            throws Exception {

        if (ordenesMedicas == null
                || ordenesMedicas.isEmpty()) {

            return;
        }

        for (int i = 0;
             i < ordenesMedicas.size();
             i++) {

            AdjuntoOrdenMedica ordenMedica =
                    ordenesMedicas.get(i);

            if (ordenMedica == null) {
                throw new Exception(
                        "Existe un adjunto inválido."
                );
            }

            validarOrdenMedica(
                    ordenMedica.getContenido(),
                    ordenMedica.getNombre(),
                    ordenMedica.getContentType()
            );
        }
    }

    private void validarOrdenMedica(
            byte[] ordenMedica,
            String nombreOrdenMedica,
            String contentTypeOrdenMedica)
            throws Exception {

        if (ordenMedica == null
                || ordenMedica.length == 0) {

            throw new Exception(
                    "El adjunto no fue recuperado."
            );
        }

        if (isEmpty(nombreOrdenMedica)
                || !nombreOrdenMedica.equals(
                nombreOrdenMedica.trim()
        )
                || nombreOrdenMedica.indexOf("..") >= 0
                || nombreOrdenMedica.indexOf('/') >= 0
                || nombreOrdenMedica.indexOf('\\') >= 0
                || nombreOrdenMedica.matches(
                ".*\\p{Cntrl}.*"
        )) {

            throw new Exception(
                    "El nombre original del adjunto no es válido."
            );
        }

        /*
         * Vuelve a comprobar el contenido real antes de construir
         * el MimeBodyPart. Esto también protege los overloads legacy
         * que pueden ser invocados sin pasar previamente por el flujo
         * normal de recuperación desde Document Library.
         */
        String contentTypeValidado =
                DocumentoLibraryComprasHelper
                        .validarContenidoOrdenMedica(
                                ordenMedica,
                                nombreOrdenMedica
                        );

        if (!contentTypeValidado.equals(
                contentTypeOrdenMedica
        )) {

            throw new Exception(
                    "El tipo MIME del adjunto "
                            + "no coincide con su contenido real."
            );
        }
    }

    private void validarEmail(
            String email,
            String tipo)
            throws Exception {

        try {
            InternetAddress direccion =
                    new InternetAddress(
                            email.trim(),
                            true
                    );

            direccion.validate();

        } catch (Exception e) {
            throw new Exception(
                    "Email "
                            + tipo
                            + " inválido: "
                            + email,
                    e
            );
        }
    }

    private void cerrarTransport(
            Transport transport,
            boolean enviado) {

        if (transport == null) {
            return;
        }

        try {
            transport.close();

        } catch (Exception e) {
            if (enviado) {
                _log.warn(
                        "El correo fue enviado, pero falló "
                                + "el cierre de la conexión SMTP.",
                        e
                );

            } else {
                _log.debug(
                        "Falló el cierre de la conexión SMTP.",
                        e
                );
            }
        }
    }

    private String normalizar(
            String value) {

        if (value == null) {
            return null;
        }

        String resultado =
                value.trim();

        return resultado.length() > 0
                ? resultado
                : null;
    }

    private boolean isEmpty(
            String value) {

        return normalizar(value) == null;
    }

    private void validarEmailsCopia(
            String[] emailsCopia)
            throws Exception {

        if (emailsCopia == null
                || emailsCopia.length == 0) {

            return;
        }

        for (int i = 0;
             i < emailsCopia.length;
             i++) {

            if (isEmpty(emailsCopia[i])) {
                throw new Exception(
                        "Existe un email de copia vacío."
                );
            }

            validarEmail(
                    emailsCopia[i],
                    "de copia"
            );
        }
    }

    /*
     * Los destinatarios BCC se establecen en una única operación.
     *
     * Esto evita generar múltiples cabeceras Bcc en stacks
     * JavaMail legacy.
     */
    private void agregarDestinatariosCopia(
            MimeMessage mensaje,
            String[] emailsCopia)
            throws Exception {

        if (emailsCopia == null
                || emailsCopia.length == 0) {

            return;
        }

        InternetAddress[] destinatarios =
                new InternetAddress[
                        emailsCopia.length
                        ];

        for (int i = 0;
             i < emailsCopia.length;
             i++) {

            destinatarios[i] =
                    new InternetAddress(
                            emailsCopia[i].trim(),
                            true
                    );
        }

        mensaje.setRecipients(
                Message.RecipientType.BCC,
                destinatarios
        );
    }

    /*
     * Los destinatarios TO se establecen en una única operación.
     *
     * Esto evita que versiones legacy de JavaMail construyan
     * más de una cabecera To cuando existen múltiples emails
     * para un mismo prestador.
     */
    private void agregarDestinatariosPrincipales(
            MimeMessage mensaje,
            String[] emailsDestino)
            throws Exception {

        InternetAddress[] destinatarios =
                new InternetAddress[
                        emailsDestino.length
                        ];

        for (int i = 0;
             i < emailsDestino.length;
             i++) {

            destinatarios[i] =
                    new InternetAddress(
                            emailsDestino[i].trim(),
                            true
                    );
        }

        mensaje.setRecipients(
                Message.RecipientType.TO,
                destinatarios
        );
    }

    private int contarDireccionesEnviadas(
            Address[] direccionesEnviadas,
            String[] emailsEsperados) {

        if (direccionesEnviadas == null
                || emailsEsperados == null) {

            return 0;
        }

        int cantidad = 0;

        for (int i = 0;
             i < direccionesEnviadas.length;
             i++) {

            String emailEnviado = null;

            if (direccionesEnviadas[i]
                    instanceof InternetAddress) {

                emailEnviado =
                        ((InternetAddress)
                                direccionesEnviadas[i])
                                .getAddress();
            }

            if (isEmpty(emailEnviado)) {
                continue;
            }

            for (int j = 0;
                 j < emailsEsperados.length;
                 j++) {

                if (!isEmpty(emailsEsperados[j])
                        && emailEnviado.trim()
                        .equalsIgnoreCase(
                                emailsEsperados[j].trim()
                        )) {

                    cantidad++;
                    break;
                }
            }
        }

        return cantidad;
    }

    public static final class AdjuntoOrdenMedica {

        private final byte[] contenido;
        private final String nombre;
        private final String contentType;

        public AdjuntoOrdenMedica(
                byte[] contenido,
                String nombre,
                String contentType) {

            this.contenido = contenido;
            this.nombre = nombre;
            this.contentType = contentType;
        }

        public byte[] getContenido() {
            return contenido;
        }

        public String getNombre() {
            return nombre;
        }

        public String getContentType() {
            return contentType;
        }
    }

    private static final class AdjuntoDataSource
            implements DataSource {

        private final byte[] contenido;
        private final String nombre;
        private final String contentType;

        private AdjuntoDataSource(
                byte[] contenido,
                String nombre,
                String contentType) {

            this.contenido =
                    contenido;

            this.nombre =
                    nombre;

            this.contentType =
                    contentType;
        }

        public InputStream getInputStream() {
            return new ByteArrayInputStream(
                    contenido
            );
        }

        public OutputStream getOutputStream()
                throws IOException {

            throw new IOException(
                    "El adjunto es de solo lectura."
            );
        }

        public String getContentType() {
            return contentType;
        }

        public String getName() {
            return nombre;
        }
    }

    /** Solo acredita rechazo cuando SMTP respondio negativamente antes de aceptar. */
    public static boolean esRechazoSmtpConfirmado(Exception error) {
        boolean autenticacionRechazada = error instanceof javax.mail.AuthenticationFailedException;
        if (!autenticacionRechazada) {
            if (!(error instanceof SMTPSendFailedException)) return false;
            SMTPSendFailedException smtp = (SMTPSendFailedException) error;
            int codigo = smtp.getReturnCode();
            String comando = smtp.getCommand();
            if (codigo < 400 || codigo >= 600 || comando == null) return false;
            comando = comando.trim().toUpperCase(Locale.ENGLISH);
            if (!comando.startsWith("MAIL FROM:") && !comando.startsWith("RCPT TO:")
                    && !"DATA".equals(comando) && !".".equals(comando)) return false;
        }
        List<Throwable> causas = new ArrayList<Throwable>();
        causas.add(error);
        for (int i = 0; i < causas.size(); i++) {
            if (i >= 32) return false;
            Throwable causa = causas.get(i);
            if (!(causa instanceof MessagingException)) return false;
            if (causa instanceof SendFailedException) {
                Address[] aceptados = ((SendFailedException) causa).getValidSentAddresses();
                if (aceptados != null && aceptados.length > 0) return false;
            }
            Throwable siguiente = causa.getCause();
            if (siguiente != null && !causas.contains(siguiente)) causas.add(siguiente);
            Exception anidada = ((MessagingException) causa).getNextException();
            if (anidada != null && !causas.contains(anidada)) causas.add(anidada);
        }
        return true;
    }

    public static final class EnvioParcialException
            extends Exception {

        private final int destinatariosEnviados;
        private final int destinatariosTotales;
        private final boolean copiaEnviada;

        private EnvioParcialException(
                int destinatariosEnviados,
                int destinatariosTotales,
                boolean copiaEnviada,
                Throwable causa) {

            super(
                    "Envío SMTP parcial: "
                            + destinatariosEnviados
                            + " de "
                            + destinatariosTotales
                            + " destinatarios principales "
                            + "fueron aceptados.",
                    causa
            );

            this.destinatariosEnviados =
                    destinatariosEnviados;

            this.destinatariosTotales =
                    destinatariosTotales;

            this.copiaEnviada =
                    copiaEnviada;
        }

        public int getDestinatariosEnviados() {
            return destinatariosEnviados;
        }

        public int getDestinatariosTotales() {
            return destinatariosTotales;
        }

        public boolean isCopiaEnviada() {
            return copiaEnviada;
        }
    }
}
