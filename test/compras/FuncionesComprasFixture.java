import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Definiciones instalables usadas por los fixtures que comprueban columnas y bloqueos fisicos. */
final class FuncionesComprasFixture {
    private static final Map<String,String> cuerpos = new HashMap<String,String>();
    private static final Pattern LLAMADA = Pattern.compile(
            "(?i)^SELECT\\s+(?:\\*\\s+FROM\\s+)?compras\\.(\\w+)\\(");
    private static final Pattern DEFINICION = Pattern.compile(
            "(?is)CREATE OR REPLACE FUNCTION\\s+compras\\.(\\w+)\\s*\\((.*?)\\)"
            + ".*?\\bAS\\s+(\\$\\w*\\$)(.*?)\\3\\s*;");

    private FuncionesComprasFixture() {
    }

    static String cuerpo(String llamada) throws IOException {
        Matcher nombre = LLAMADA.matcher(llamada);
        if (!nombre.find()) return llamada; // Tambien permite probar el snapshot anterior.
        if (cuerpos.isEmpty()) {
            File directorio = new File("docs/sql/compras");
            File[] archivos = directorio.listFiles();
            if (archivos == null) throw new IOException("No se encontro " + directorio);
            for (int i = 0; i < archivos.length; i++) {
                if (!archivos[i].getName().matches("20261120_0[1-5]_.*funciones\\.sql")) continue;
                String migracion = new String(Files.readAllBytes(archivos[i].toPath()), Charset.forName("ISO-8859-1"));
                Matcher funcion = DEFINICION.matcher(migracion);
                while (funcion.find()) {
                    String cuerpo = funcion.group(4).trim().replaceAll("\\s+", " ");
                    cuerpos.put(funcion.group(1), cuerpo);
                }
            }
        }
        String cuerpo = cuerpos.get(nombre.group(1));
        if (cuerpo == null) throw new IOException("Falta la definicion para " + llamada);
        return cuerpo;
    }
}
