import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import javax.imageio.ImageIO;

/** JPEG y directorio Samsung SEF sinteticos, sin datos del incidente. */
final class ComprasImagenSefFixture {
    private ComprasImagenSefFixture() { }

    static byte[] jpeg() throws Exception {
        BufferedImage imagen = new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < imagen.getHeight(); y++) {
            for (int x = 0; x < imagen.getWidth(); x++) {
                imagen.setRGB(x, y, (x * 7 << 16) | (y * 7 << 8) | (x * y % 256));
            }
        }
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        if (!ImageIO.write(imagen, "jpeg", salida)) throw new IllegalStateException("Falta codec JPEG.");
        return salida.toByteArray();
    }

    static byte[] agregarSef(byte[] jpeg) throws Exception {
        ByteBuffer cola = ByteBuffer.allocate(474).order(ByteOrder.LITTLE_ENDIAN);
        int tipoEditor = 0x0ba10000;
        int tipoFecha = 0x0a010000;
        byte[] editor = "PhotoEditor_Re_Edit_Data".getBytes("US-ASCII");
        cola.putInt(tipoEditor).putInt(editor.length).put(editor).put("{}".getBytes("US-ASCII"));
        while (cola.position() < 395) cola.put((byte) ' ');
        int inicioFecha = cola.position();
        byte[] fecha = "Image_UTC_Data".getBytes("US-ASCII");
        cola.putInt(tipoFecha).putInt(fecha.length).put(fecha).put("1000000000000".getBytes("US-ASCII"));
        int inicioDirectorio = cola.position();
        cola.put("SEFH".getBytes("US-ASCII")).putInt(107).putInt(2);
        cola.putInt(tipoEditor).putInt(inicioDirectorio).putInt(inicioFecha);
        cola.putInt(tipoFecha).putInt(inicioDirectorio - inicioFecha).putInt(inicioDirectorio - inicioFecha);
        int longitudDirectorio = cola.position() - inicioDirectorio;
        cola.putInt(longitudDirectorio).put("SEFT".getBytes("US-ASCII"));
        if (cola.hasRemaining()) throw new IllegalStateException("Longitud SEF de prueba incorrecta.");
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        salida.write(jpeg);
        salida.write(cola.array());
        return salida.toByteArray();
    }
}
