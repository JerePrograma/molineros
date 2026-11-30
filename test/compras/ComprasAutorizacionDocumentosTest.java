import ar.com.ospim.compras.requerimientos.documentos.DocumentoLibraryComprasHelper;
import ar.com.ospim.servlets.PdfServlet;
import com.lowagie.text.Document;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfName;
import com.lowagie.text.pdf.PdfNumber;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.PdfStamper;
import com.lowagie.text.pdf.PdfWriter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.util.Arrays;

/** PdfReader y sello reales, documentos sinteticos; sin JDBC, DL ni transporte. */
public class ComprasAutorizacionDocumentosTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        probarImagenes();
        probarJpegConMetadatos();
        byte[] original = pdf(false);
        byte[] conservado = (byte[]) original.clone();
        DocumentoLibraryComprasHelper.validarPdfParaCorreoAutorizacion(original, "original.pdf");
        verificar(Arrays.equals(original, conservado), "Validar conserva los bytes del original.");
        rechazar(null, "original.pdf");
        rechazar(new byte[0], "original.pdf");
        rechazar("%PDF-".getBytes("ISO-8859-1"), "presupuesto_truncado.pdf");
        rechazar(Arrays.copyOf(original, original.length / 2), "presupuesto_cortado.pdf");
        rechazar("%PDF-1.4\ncontenido ajeno\n%%EOF".getBytes("ISO-8859-1"), "presupuesto_invalido.pdf");
        rechazar(pdf(true), "presupuesto_protegido.pdf");
        byte[] restringido = pdf(true, "", PdfWriter.ENCRYPTION_AES_128);
        aceptarPresupuesto(restringido, "presupuesto_sin_clave_con_restricciones.pdf");
        aceptarPresupuesto(pdf(true, "", PdfWriter.STANDARD_ENCRYPTION_128), "presupuesto_restringido_legacy.pdf");
        byte[] conClave = pdf(true, "lectura", PdfWriter.ENCRYPTION_AES_128);
        probarVisibilidadProveedor(original, restringido, conClave, false);
        probarVisibilidadProveedor(original, restringido, conClave, true);
        PdfServlet generador = new PdfServlet();
        byte[] actual = generador.identificarCopiaActualAutorizacion(original, 1376, "PEDIDO DE PRESUPUESTO");
        DocumentoLibraryComprasHelper.validarPdfParaCorreoAutorizacion(actual, "pedido_copia_actual.pdf");
        if (args.length > 0) {
            File carpeta = new File(args[0]);
            if (!carpeta.isDirectory() && !carpeta.mkdirs()) throw new IllegalStateException("No se pudo crear evidencia PDF.");
            guardar(carpeta, "autorizacion_original_sintetico.pdf", original);
            guardar(carpeta, "autorizacion_copia_actual_sintetica.pdf", actual);
        }
        verificar(Arrays.equals(original, conservado), "El sello no reemplaza ni altera el PDF original.");
        PdfReader anterior = new PdfReader(original);
        PdfReader nuevo = new PdfReader(actual);
        try {
            verificar(nuevo.getNumberOfPages() == 2 && nuevo.getNumberOfPages() == anterior.getNumberOfPages(), "Copia mantiene las dos paginas.");
            for (int pagina = 1; pagina <= nuevo.getNumberOfPages(); pagina++) {
                Rectangle a = anterior.getPageSize(pagina);
                Rectangle b = nuevo.getPageSize(pagina);
                verificar(Math.abs(a.getWidth() - b.getWidth()) < 0.01F && b.getHeight() > a.getHeight(), "Banda actual amplia altura sin reducir ancho de pagina " + pagina);
                String contenido = new String(nuevo.getPageContent(pagina), "ISO-8859-1");
                verificar(contenido.indexOf("COPIA ACTUAL") >= 0 && contenido.indexOf("1376") >= 0, "Cada pagina identifica copia actual y requerimiento.");
                verificar(contenido.indexOf("CONTENIDO ORIGINAL CONTROLADO " + pagina) >= 0, "Conserva el contenido del documento en pagina " + pagina);
                verificar(contenido.toLowerCase(java.util.Locale.ENGLISH).indexOf("historico") >= 0, "No acredita envio historico.");
            }
        } finally { anterior.close(); nuevo.close(); }
        boolean rechazado = false;
        try { generador.identificarCopiaActualAutorizacion(original, 0, "PEDIDO"); } catch (Exception esperado) { rechazado = true; }
        verificar(rechazado, "Sello rechaza requerimiento sin identidad.");
        rechazado = false;
        try { generador.identificarCopiaActualAutorizacion(original, 1376, ""); } catch (Exception esperado) { rechazado = true; }
        verificar(rechazado, "Sello rechaza tipo documental vacio.");
        byte[] rotado = rotar(original);
        rechazado = false;
        try { generador.identificarCopiaActualAutorizacion(rotado, 1376, "PEDIDO"); } catch (Exception esperado) { rechazado = true; }
        verificar(rechazado, "Rotacion no soportada se rechaza expresamente, sin producir copia dudosa.");
        System.out.println("COMPRAS_AUTORIZACION_DOCUMENTOS_REALES_OK checks=" + checks + " JDBC=0 SMTP=0 documentos=sinteticos");
    }
    private static void probarImagenes() throws Exception {
        String[] formatos = {"png", "jpg"};
        String[] tipos = {"image/png", "image/jpeg"};
        for (int i = 0; i < formatos.length; i++) {
            BufferedImage imagen = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
            imagen.setRGB(0, 0, 0x123456);
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            verificar(ImageIO.write(imagen, formatos[i], salida), "Codec de prueba disponible.");
            byte[] bytes = salida.toByteArray();
            byte[] copia = (byte[]) bytes.clone();
            DocumentoLibraryComprasHelper.validarImagenParaCorreoAutorizacion(bytes, "orden." + formatos[i], tipos[i]);
            verificar(Arrays.equals(bytes, copia), "Decodificar imagen conserva el original " + formatos[i]);
            byte[] soloFirma = Arrays.copyOf(bytes, i == 0 ? 8 : 3);
            rechazarImagen(soloFirma, "orden." + formatos[i], tipos[i]);
            rechazarImagen(Arrays.copyOf(bytes, bytes.length - 2), "orden." + formatos[i], tipos[i]);
            if ("png".equals(formatos[i])) {
                rechazarImagen(Arrays.copyOf(bytes, bytes.length + 1), "orden_con_datos_despues_de_IEND.png", tipos[i]);
            }
        }
    }
    private static void probarJpegConMetadatos() throws Exception {
        byte[] jpeg = ComprasImagenSefFixture.jpeg();
        byte[] conSef = ComprasImagenSefFixture.agregarSef(jpeg);
        byte[] conservado = (byte[]) conSef.clone();
        DocumentoLibraryComprasHelper.validarImagenParaCorreoAutorizacion(conSef, "orden.jpg", "image/jpeg");
        verificar(Arrays.equals(conSef, conservado), "El JPEG completo conserva los 474 bytes de metadatos SEF.");

        byte[] doble = Arrays.copyOf(jpeg, jpeg.length * 2);
        System.arraycopy(jpeg, 0, doble, jpeg.length, jpeg.length);
        rechazarImagen(doble, "dos_imagenes.jpg", "image/jpeg");
        rechazarImagen(Arrays.copyOf(jpeg, jpeg.length + 474), "cola_desconocida.jpg", "image/jpeg");
        int directorio = conSef.length - 8 - (12 + 2 * 12);
        byte[] cantidadInvalida = (byte[]) conSef.clone();
        cantidadInvalida[directorio + 8] = 3;
        rechazarImagen(cantidadInvalida, "directorio_sef_incompleto.jpg", "image/jpeg");
        byte[] solapado = (byte[]) conSef.clone();
        solapado[directorio + 12 + 12 + 4]++;
        rechazarImagen(solapado, "entradas_sef_solapadas.jpg", "image/jpeg");

        // El ultimo FF D9 pertenece a la carga de un comentario, no cierra el JPEG.
        ByteArrayOutputStream sinCierre = new ByteArrayOutputStream();
        sinCierre.write(jpeg, 0, jpeg.length - 2);
        sinCierre.write(new byte[] {(byte) 0xff, (byte) 0xfe, 0, 4, (byte) 0xff, (byte) 0xd9});
        rechazarImagen(ComprasImagenSefFixture.agregarSef(sinCierre.toByteArray()),
                "cierre_en_comentario.jpg", "image/jpeg");
    }

    private static void rechazarImagen(byte[] bytes, String nombre, String tipo) throws Exception {
        boolean rechazado = false;
        try { DocumentoLibraryComprasHelper.validarImagenParaCorreoAutorizacion(bytes, nombre, tipo); } catch (Exception esperado) { rechazado = true; }
        verificar(rechazado, "Imagen incompleta se rechaza por contenido real: " + nombre);
    }
    private static void guardar(File carpeta, String nombre, byte[] bytes) throws Exception {
        FileOutputStream salida = new FileOutputStream(new File(carpeta, nombre));
        try { salida.write(bytes); } finally { salida.close(); }
    }
    /** Reproduce el cargador de iText de Tomcat, antes y despues de alinear el proveedor. */
    private static void probarVisibilidadProveedor(byte[] normal, byte[] cifrado, byte[] conClave,
            boolean proveedorComun) throws Exception {
        java.net.URL itext = PdfReader.class.getProtectionDomain().getCodeSource().getLocation();
        String[] rutas = System.getProperty("java.class.path").split(java.util.regex.Pattern.quote(File.pathSeparator));
        java.net.URL proveedor = org.bouncycastle.asn1.DEREncodable.class.getProtectionDomain().getCodeSource().getLocation();
        java.util.List<java.net.URL> urlsPortal = new java.util.ArrayList<java.net.URL>();
        for (int i = 0; i < rutas.length; i++) {
            java.net.URL url = new File(rutas[i]).toURI().toURL();
            if (!url.equals(itext) && !(proveedorComun && url.equals(proveedor))) urlsPortal.add(url);
        }
        java.net.URL[] bibliotecas = proveedorComun ? new java.net.URL[] {itext, proveedor} : new java.net.URL[] {itext};
        java.net.URLClassLoader comun = new java.net.URLClassLoader(bibliotecas,
                ClassLoader.getSystemClassLoader().getParent());
        java.net.URLClassLoader portal = new java.net.URLClassLoader(urlsPortal.toArray(new java.net.URL[urlsPortal.size()]), comun);
        Thread hilo = Thread.currentThread();
        ClassLoader anterior = hilo.getContextClassLoader();
        try {
            hilo.setContextClassLoader(portal);
            verificar(portal.loadClass("org.bouncycastle.asn1.DEREncodable").getClassLoader() == (proveedorComun ? comun : portal),
                    "El proveedor esta en el cargador configurado para el caso.");
            Class lector = portal.loadClass("com.lowagie.text.pdf.PdfReader");
            verificar(lector.getClassLoader() == comun, "iText procede del cargador padre.");
            Class helper = portal.loadClass(DocumentoLibraryComprasHelper.class.getName());
            java.lang.reflect.Method validar = helper.getMethod("validarPdfParaCorreoAutorizacion",
                    new Class[] {byte[].class, String.class, Boolean.TYPE});
            validar.invoke(null, new Object[] {normal, "orden_normal.pdf", Boolean.TRUE});
            byte[] conEspaciosFinales = Arrays.copyOf(cifrado, cifrado.length + 3);
            conEspaciosFinales[cifrado.length] = ' ';
            conEspaciosFinales[cifrado.length + 1] = '\r';
            conEspaciosFinales[cifrado.length + 2] = '\n';
            byte[][] ordenesCompletas = {cifrado, conClave, conEspaciosFinales};
            for (int i = 0; i < ordenesCompletas.length; i++) {
                byte[] bytes = ordenesCompletas[i];
                byte[] original = (byte[]) bytes.clone();
                validar.invoke(null, new Object[] {bytes, "orden_cifrada.pdf", Boolean.TRUE});
                verificar(Arrays.equals(original, bytes), "La orden cifrada conserva sus bytes en ambas topologias.");
            }
            byte[] sufijoInvalido = Arrays.copyOf(normal, normal.length + 1);
            sufijoInvalido[normal.length] = 'X';
            byte[][] invalidas = {Arrays.copyOf(cifrado, cifrado.length / 2), sufijoInvalido,
                    "no es PDF\nstartxref\n1\n%%EOF".getBytes("ISO-8859-1"),
                    "%PDF-1.4\n%%EOF".getBytes("ISO-8859-1"),
                    "%PDF-1.4\nstartxref\nno_numerico\n%%EOF".getBytes("ISO-8859-1")};
            for (int i = 0; i < invalidas.length; i++) {
                Throwable errorOrden = falloValidacion(validar, invalidas[i], "orden_invalida.pdf", true);
                verificar(errorOrden instanceof Exception && !(errorOrden.getCause() instanceof LinkageError),
                        "El rechazo de firma, truncado o cierre invalido es controlado.");
            }
            Throwable error = falloValidacion(validar, cifrado, "presupuesto_restringido.pdf", false);
            if (proveedorComun) {
                verificar(error == null, "Con proveedor comun se acepta el presupuesto legible sin clave.");
                Throwable protegido = falloValidacion(validar, conClave, "presupuesto_con_clave.pdf", false);
                verificar(protegido instanceof Exception && protegido.getCause() instanceof java.io.IOException,
                        "Con proveedor comun se rechaza el presupuesto que requiere clave.");
                return;
            }
            verificar(error instanceof Exception, "Sin proveedor comun el rechazo es controlado.");
            verificar(error.getCause() instanceof LinkageError, "Conserva el fallo de dependencias para el log.");
            verificar(error.getMessage().indexOf("presupuesto_restringido.pdf") >= 0,
                    "La causa identifica el PDF que no pudo validarse.");
            Class notificador = portal.loadClass("ar.com.ospim.compras.requerimientos.helper.NotificarAutorizacionCompraHelper");
            Object notificacion = notificador.getConstructor(new Class[0]).newInstance(new Object[0]);
            java.lang.reflect.Method clasificar = notificador.getDeclaredMethod("falloPreparacion",
                    new Class[] {String.class, Exception.class});
            clasificar.setAccessible(true);
            Exception clasificado = (Exception) clasificar.invoke(notificacion,
                    new Object[] {"El presupuesto tiene contenido invalido.", new Exception("Validacion de documento", error)});
            String advertencia = (String) notificador.getMethod("getAdvertenciaNotificacion", new Class[0])
                    .invoke(notificacion, new Object[0]);
            verificar(advertencia.indexOf("dependencias del servidor") >= 0
                    && advertencia.indexOf("contenido invalido") < 0,
                    "Informa infraestructura, sin atribuir corrupcion al original.");
            verificar(clasificado.getCause().getCause() == error, "La clasificacion conserva toda la cadena causal.");
            verificar(Boolean.FALSE.equals(notificador.getMethod("isCorreoConfirmado", new Class[0])
                    .invoke(notificacion, new Object[0])), "El fallo no confirma un correo inexistente.");
        } finally {
            hilo.setContextClassLoader(anterior);
            try { portal.close(); } finally { comun.close(); }
        }
    }
    private static Throwable falloValidacion(java.lang.reflect.Method validar, byte[] bytes, String nombre, boolean orden)
            throws Exception {
        try {
            validar.invoke(null, new Object[] {bytes, nombre, Boolean.valueOf(orden)});
            return null;
        } catch (java.lang.reflect.InvocationTargetException esperado) {
            return esperado.getCause();
        }
    }

    private static byte[] pdf(boolean cifrado) throws Exception {
        return pdf(cifrado, "lectura", PdfWriter.STANDARD_ENCRYPTION_128);
    }
    private static byte[] pdf(boolean cifrado, String claveLectura, int cifradoPdf) throws Exception {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document documento = new Document();
        PdfWriter writer = PdfWriter.getInstance(documento, salida);
        if (cifrado) writer.setEncryption(claveLectura.getBytes("ISO-8859-1"), "propietario".getBytes("ISO-8859-1"), PdfWriter.ALLOW_PRINTING, cifradoPdf);
        documento.open();
        documento.add(new Paragraph("CONTENIDO ORIGINAL CONTROLADO 1"));
        documento.newPage();
        documento.add(new Paragraph("CONTENIDO ORIGINAL CONTROLADO 2"));
        documento.close();
        return salida.toByteArray();
    }
    private static byte[] rotar(byte[] bytes) throws Exception {
        PdfReader lector = new PdfReader(bytes);
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        PdfStamper stamp = null;
        try {
            lector.getPageN(1).put(PdfName.ROTATE, new PdfNumber(90));
            stamp = new PdfStamper(lector, salida);
            stamp.close(); stamp = null;
            return salida.toByteArray();
        } finally { if (stamp != null) stamp.close(); lector.close(); }
    }
    private static void aceptarPresupuesto(byte[] bytes, String nombre) throws Exception {
        byte[] original = (byte[]) bytes.clone();
        DocumentoLibraryComprasHelper.validarPdfParaCorreoAutorizacion(bytes, nombre);
        verificar(Arrays.equals(original, bytes), "El presupuesto restringido conserva sus bytes: " + nombre);
        PdfReader lector = new PdfReader(bytes);
        try {
            verificar(lector.isEncrypted() && lector.getNumberOfPages() == 2,
                    "El original conserva cifrado y paginas: " + nombre);
            for (int pagina = 1; pagina <= lector.getNumberOfPages(); pagina++) {
                verificar(new String(lector.getPageContent(pagina), "ISO-8859-1")
                        .indexOf("CONTENIDO ORIGINAL CONTROLADO " + pagina) >= 0,
                        "Se puede leer el contenido del presupuesto restringido: " + nombre);
            }
        } finally { lector.close(); }
    }
    private static void rechazar(byte[] bytes, String nombre) throws Exception {
        boolean rechazado = false;
        try { DocumentoLibraryComprasHelper.validarPdfParaCorreoAutorizacion(bytes, nombre); } catch (Exception esperado) { rechazado = true; }
        verificar(rechazado, "PDF original invalido se rechaza: " + nombre);
    }
    private static void verificar(boolean valor, String mensaje) {
        if (!valor) throw new IllegalStateException(mensaje);
        checks++;
    }
}