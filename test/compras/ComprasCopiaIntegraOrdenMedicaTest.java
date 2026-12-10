import ar.com.ospim.compras.requerimientos.documentos.CopiaIntegraOrdenMedica;
import ar.com.ospim.compras.requerimientos.documentos.DocumentoLibraryComprasHelper;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;

/** Imagen sintetica con comentario JPEG y corridas de controles mezclados. */
public class ComprasCopiaIntegraOrdenMedicaTest {
    private static int controles;

    public static void main(String[] args) throws Exception {
        com.liferay.portal.kernel.util.PortalClassLoaderUtil.setClassLoader(ComprasCopiaIntegraOrdenMedicaTest.class.getClassLoader());
        byte[] jpeg = ComprasImagenSefFixture.jpeg();
        byte[] original = conComentario(jpeg, new byte[] {'A', '\t', '\n', '\r', ' ', '\n', '\t', 'Z'});
        byte[] daniado = colapsarControles(original);
        verificar(daniado.length < original.length, "El fixture debe perder bytes.");
        verificarJpegDaniado(daniado);
        verificar(CopiaIntegraOrdenMedica.esCopiaIntegraJpeg(daniado, original), "Copia integra exacta.");
        verificar(!CopiaIntegraOrdenMedica.esCopiaIntegraJpeg(original, original), "Archivo ya integro.");
        verificar(!CopiaIntegraOrdenMedica.esCopiaIntegraJpeg(null, original), "Falta copia daniada.");
        verificar(!CopiaIntegraOrdenMedica.esCopiaIntegraJpeg(daniado, null), "Falta original.");

        byte[] cambioTexto = conComentario(jpeg, new byte[] {'B', '\t', '\n', '\r', ' ', '\n', '\t', 'Z'});
        verificar(!CopiaIntegraOrdenMedica.esCopiaIntegraJpeg(daniado, cambioTexto), "Cambio de texto.");
        byte[] cambioControl = conComentario(jpeg, new byte[] {'A', '\t', '\r', '\n', ' ', '\n', '\t', 'Z'});
        verificar(!CopiaIntegraOrdenMedica.esCopiaIntegraJpeg(daniado, cambioControl), "Cambio del ultimo control.");
        byte[] sinEspacio = conComentario(jpeg, new byte[] {'A', '\t', '\n', '\r', '\n', '\t', 'Z'});
        verificar(!CopiaIntegraOrdenMedica.esCopiaIntegraJpeg(daniado, sinEspacio), "El espacio se conserva.");
        byte[] masLarga = Arrays.copyOf(daniado, daniado.length + 1);
        verificar(!CopiaIntegraOrdenMedica.esCopiaIntegraJpeg(masLarga, original), "Basura al final de la copia daniada.");
        byte[] truncada = Arrays.copyOf(daniado, daniado.length - 1);
        verificar(!CopiaIntegraOrdenMedica.esCopiaIntegraJpeg(truncada, original), "Falta otro byte.");

        byte[] otraCompatible = conComentario(jpeg, new byte[] {'A', '\r', '\r', '\r', ' ', '\n', '\t', 'Z'});
        verificar(!Arrays.equals(original, otraCompatible)
                && CopiaIntegraOrdenMedica.esCopiaIntegraJpeg(daniado, otraCompatible),
                "Dos candidatos distintos pueden dar la misma copia daniada; el selector debe rechazar el par.");
        byte[] sinCierre = Arrays.copyOf(original, original.length - 2);
        boolean rechazo = false;
        try {
            CopiaIntegraOrdenMedica.esCopiaIntegraJpeg(colapsarControles(sinCierre), sinCierre);
        } catch (Exception e) {
            rechazo = true;
        }
        verificar(rechazo, "La equivalencia de bytes exige ademas una imagen integra.");
        if (args.length == 2) {
            byte[] observado = Files.readAllBytes(Paths.get(args[0]));
            byte[] fuente = Files.readAllBytes(Paths.get(args[1]));
            verificarJpegDaniado(observado);
            verificar(CopiaIntegraOrdenMedica.esCopiaIntegraJpeg(observado, fuente), "Par de control externo.");
        }
        System.out.println("COMPRAS_COPIA_INTEGRA_ORDEN_MEDICA_OK controles=" + controles);
    }

    static byte[] conComentario(byte[] jpeg, byte[] comentario) {
        ByteBuffer salida = ByteBuffer.allocate(jpeg.length + comentario.length + 4);
        salida.put(jpeg, 0, 2).put((byte) 0xff).put((byte) 0xfe).putShort((short) (comentario.length + 2));
        salida.put(comentario).put(jpeg, 2, jpeg.length - 2);
        return salida.array();
    }

    static byte[] colapsarControles(byte[] bytes) throws Exception {
        // Referencia independiente del recorrido binario de produccion: conservar la ultima captura.
        return new String(bytes, "ISO-8859-1").replaceAll("([\\r\\n\\t])+", "$1").getBytes("ISO-8859-1");
    }

    private static void verificarJpegDaniado(byte[] bytes) throws Exception {
        boolean rechazo = false;
        try {
            DocumentoLibraryComprasHelper.validarImagenParaCorreoAutorizacion(bytes, "copia.jpg", "image/jpeg");
        } catch (Exception esperado) {
            rechazo = true;
        }
        verificar(rechazo, "El validador de correo debe rechazar el JPEG daniado.");
    }

    private static void verificar(boolean condicion, String mensaje) {
        if (!condicion) throw new AssertionError(mensaje);
        controles++;
    }
}
