package ar.com.ospim.compras.requerimientos.action;

import com.liferay.util.servlet.ServletResponseUtil;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URLEncoder;

import javax.servlet.http.HttpServletResponse;

/** Respuesta de documentos cuya lectura depende del registro y la sesion. */
public final class RespuestaDocumentoCompraUtil {
    private RespuestaDocumentoCompraUtil() {
    }

    public static void enviar(HttpServletResponse response, byte[] contenido, String tipoContenido,
            String nombreArchivo, boolean visualizar) throws IOException {
        if (response == null || contenido == null || contenido.length == 0) {
            throw new IllegalArgumentException("No se pudo preparar el documento para su descarga.");
        }
        String disposicion = visualizar ? "inline" : disposicionDescarga(nombreArchivo);
        response.setContentType(tipoContenido);
        response.setHeader("Content-Disposition", disposicion);
        response.setHeader("Cache-Control", "private, no-store, no-cache, must-revalidate");
        response.setHeader("Pragma", "no-cache");
        response.setDateHeader("Expires", 0L);
        response.setHeader("X-Content-Type-Options", "nosniff");
        // sendFile cambia Cache-Control a public en Liferay 5.2.
        ServletResponseUtil.write(response, new ByteArrayInputStream(contenido), contenido.length);
    }

    private static String disposicionDescarga(String nombre) throws IOException {
        if (nombre == null || nombre.trim().length() == 0 || nombre.indexOf('/') >= 0
                || nombre.indexOf('\\') >= 0 || nombre.indexOf('"') >= 0) {
            return "attachment; filename=\"adjunto\"";
        }
        boolean ascii = true;
        for (int i = 0; i < nombre.length(); i++) {
            char c = nombre.charAt(i);
            if (Character.isISOControl(c)) {
                return "attachment; filename=\"adjunto\"";
            }
            if (c > 126) {
                ascii = false;
            }
        }
        if (ascii) {
            return "attachment; filename=\"" + nombre + "\"";
        }
        String codificado = URLEncoder.encode(nombre, "UTF-8").replace("+", "%20").replace("*", "%2A");
        return "attachment; filename*=UTF-8''" + codificado;
    }
}
