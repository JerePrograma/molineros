package ar.com.ospim.compras.requerimientos.documentos;

/** Contrasta un JPEG ya rechazado por el validador del aviso con una copia del expediente. */
public final class CopiaIntegraOrdenMedica {
    private CopiaIntegraOrdenMedica() { }

    /** Una copia ilegible que coincide con el patron impide confirmar la recuperacion. */
    public static boolean esCopiaIntegraJpeg(byte[] daniado, byte[] candidato) throws Exception {
        if (daniado == null || daniado.length < 3 || candidato == null || candidato.length <= daniado.length
                || daniado[0] != (byte) 0xff || daniado[1] != (byte) 0xd8 || daniado[2] != (byte) 0xff) {
            return false;
        }
        if (candidato.length > DocumentoLibraryComprasHelper.obtenerMaximoTamanoDocumento()) {
            throw new IllegalArgumentException("La copia supera el tamano permitido.");
        }
        // La alteracion conserva solo el ultimo byte de cada secuencia de TAB, CR o LF.
        int posicion = 0;
        for (int i = 0; i < candidato.length; i++) {
            if (esControl(candidato[i]) && i + 1 < candidato.length && esControl(candidato[i + 1])) {
                continue;
            }
            if (posicion >= daniado.length || candidato[i] != daniado[posicion]) return false;
            posicion++;
        }
        if (posicion != daniado.length) return false;
        DocumentoLibraryComprasHelper.validarImagenParaCorreoAutorizacion(candidato, "orden-medica.jpg", "image/jpeg");
        return true;
    }

    private static boolean esControl(byte valor) {
        return valor == '\t' || valor == '\r' || valor == '\n';
    }
}
