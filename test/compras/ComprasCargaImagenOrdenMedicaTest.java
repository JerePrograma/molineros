import ar.com.ospim.compras.requerimientos.documentos.DocumentoLibraryComprasHelper;
import ar.com.ospim.compras.requerimientos.documentos.OrdenMedicaValidada;
import com.lowagie.text.Document;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfWriter;
import com.liferay.portal.kernel.upload.UploadPortletRequest;
import com.liferay.portal.service.ServiceContext;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.Arrays;
import javax.imageio.ImageIO;

/** Entrada multipart del alta. Archivos reales de prueba, sin JDBC ni Document Library. */
public class ComprasCargaImagenOrdenMedicaTest {
    public static void main(String[] args) throws Exception {
        ConfiguracionComprasDatosFixture.instalar();
        ServiceContext contexto = new ServiceContext();
        contexto.setUserId(1L);
        contexto.setScopeGroupId(1L);
        DocumentoLibraryComprasHelper helper = new DocumentoLibraryComprasHelper(contexto) {
            public long obtenerMaximoTamanoArchivo() { return 1024 * 1024; }
        };
        byte[] jpeg = ComprasImagenSefFixture.jpeg();
        byte[] sef = ComprasImagenSefFixture.agregarSef(jpeg);
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        if (!ImageIO.write(new BufferedImage(5, 7, BufferedImage.TYPE_INT_RGB), "png", salida)) {
            throw new AssertionError("Falta el codec PNG de prueba.");
        }
        byte[] png = salida.toByteArray();

        probarCarga(helper, "orden.jpg", "image/jpeg", jpeg, true);
        probarCarga(helper, "orden_sin_marco.jpg", "image/jpeg", jpegSinMarco(jpeg), false);
        probarReemplazoSinSesion(helper);
        probarCarga(helper, "orden_sef.jpeg", "image/jpeg", sef, true);
        probarCarga(helper, "orden_truncada.jpg", "image/jpeg", Arrays.copyOf(jpeg, jpeg.length - 2), false);
        probarCarga(helper, "orden.png", "image/png", png, true);
        probarCarga(helper, "orden_truncada.png", "image/png", Arrays.copyOf(png, png.length - 4), false);
        probarTemporalAlterado(helper, "orden_alterada.jpg", jpeg, Arrays.copyOf(jpeg, jpeg.length - 2));

        byte[] pdf = pdfOriginal(true);
        byte[] pdfSinCierre = Arrays.copyOf(pdf, pdf.length - 6);
        probarCarga(helper, "orden_truncada.pdf", "application/pdf", pdfSinCierre, false);
        probarCarga(helper, "orden_cifrada.pdf", "application/pdf", pdf, true);
        probarCarga(helper, "orden_simple.pdf", "application/pdf", pdfOriginal(false), true);
        probarCarga(helper, "orden_sin_xref.pdf", "application/pdf",
                "%PDF-1.4\ncontenido\n%%EOF".getBytes("ISO-8859-1"), false);
        probarTemporalAlterado(helper, "orden_alterada.pdf", pdf, pdfSinCierre);
        System.out.println("COMPRAS_CARGA_IMAGEN_ORDEN_MEDICA_OK casos=13 JDBC=0 DL=0");
    }

    private static byte[] jpegSinMarco(byte[] original) {
        byte[] copia = (byte[])original.clone();
        for (int i = 0; i + 1 < copia.length; i++) {
            if ((copia[i] & 255) == 255 && (copia[i + 1] & 255) == 192) {
                // JPEG que conserva su inicio, escaneo y cierre, pero carece del marco SOF0.
                copia[i + 1] = (byte)225;
                return copia;
            }
        }
        throw new AssertionError("Falta el marco SOF0 del JPEG de prueba.");
    }

    private static void probarReemplazoSinSesion(DocumentoLibraryComprasHelper helper) throws Exception {
        try {
            helper.reemplazarOrdenMedica(10, 20, 14, 40L, null, null);
        } catch (IllegalArgumentException e) {
            if (e.getMessage().indexOf("ABM") < 0) throw e;
            return;
        }
        throw new AssertionError("Se acepto un reemplazo de orden sin sesion autenticada.");
    }

    private static byte[] pdfOriginal(boolean protegido) throws Exception {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document doc = new Document();
        PdfWriter writer = PdfWriter.getInstance(doc, salida);
        if (protegido) {
            writer.setEncryption("lectura".getBytes("ISO-8859-1"), "propietario".getBytes("ISO-8859-1"),
                    PdfWriter.ALLOW_PRINTING, PdfWriter.STANDARD_ENCRYPTION_128);
        }
        doc.open();
        doc.add(new Paragraph("Orden medica de prueba."));
        doc.close();
        return salida.toByteArray();
    }

    private static void probarCarga(DocumentoLibraryComprasHelper helper, final String nombre,
            String tipo, byte[] bytes, boolean debeAceptar) throws Exception {
        final File archivo = File.createTempFile("orden-carga-", ".tmp");
        try {
            Files.write(archivo.toPath(), bytes);
            OrdenMedicaValidada orden;
            try {
                orden = helper.validarOrdenMedica(multipart(archivo, nombre), "orden_medica", "2020-01-01", null);
            } catch (Exception e) {
                if (debeAceptar) throw e;
                exigirRechazoDeContenido(e, nombre);
                return;
            }
            if (!debeAceptar) throw new AssertionError("El alta acepto el documento truncado " + nombre);
            if (!nombre.equals(orden.getNombreOriginal()) || !tipo.equals(orden.getContentType())
                    || !Arrays.equals(bytes, Files.readAllBytes(orden.getArchivo().toPath()))) {
                throw new AssertionError("La orden validada cambio el nombre, tipo o contenido de " + nombre);
            }
        } finally {
            Files.delete(archivo.toPath());
        }
    }

    private static void probarTemporalAlterado(DocumentoLibraryComprasHelper helper, String nombre,
            byte[] original, byte[] sinCierre) throws Exception {
        File archivo = File.createTempFile("orden-preparada-", ".tmp");
        try {
            Files.write(archivo.toPath(), original);
            OrdenMedicaValidada orden = helper.validarOrdenMedica(
                    multipart(archivo, nombre), "orden_medica", "2020-01-01", null);
            Files.write(archivo.toPath(), sinCierre);
            try {
                helper.crearOrdenMedica(73, orden);
            } catch (Exception e) {
                exigirRechazoDeContenido(e, nombre);
                return;
            }
            throw new AssertionError("El alta persistio un documento alterado tras validar el multipart.");
        } finally {
            Files.delete(archivo.toPath());
        }
    }

    private static UploadPortletRequest multipart(final File archivo, final String nombre) {
        return (UploadPortletRequest) Proxy.newProxyInstance(UploadPortletRequest.class.getClassLoader(),
                new Class[] {UploadPortletRequest.class}, new InvocationHandler() {
                    public Object invoke(Object proxy, Method metodo, Object[] argumentos) {
                        if (argumentos != null && argumentos.length == 1 && "orden_medica".equals(argumentos[0])) {
                            if ("getFile".equals(metodo.getName())) return archivo;
                            if ("getFileName".equals(metodo.getName())) return nombre;
                        }
                        throw new AssertionError("Consulta multipart inesperada: " + metodo.getName());
                    }
                });
    }

    private static void exigirRechazoDeContenido(Exception e, String nombre) {
        String mensaje = e.getMessage();
        String causaEsperada = nombre.endsWith(".pdf") ? "cierre" : "imagen";
        if (mensaje == null || mensaje.toLowerCase(java.util.Locale.ROOT).indexOf(causaEsperada) < 0
                || mensaje.indexOf(nombre) < 0) {
            throw new AssertionError("El rechazo no identifica el problema de contenido de " + nombre, e);
        }
    }
}
