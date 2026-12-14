package ar.com.ospim.compras.requerimientos.helper;

import ar.com.ospim.util.ConnectionHelper;
import ar.com.ospim.liquidaciones.services.PrestadorServiceImpl;
import ar.com.ospim.prestadores.exception.FaltaContactoOrdenCompraException;
import ar.com.ospim.global.beans.ContactoElectronico;
import ar.com.ospim.liquidaciones.beans.ContactoElectronicoPrestador;
import ar.com.ospim.liquidaciones.beans.Prestador;
import ar.com.ospim.liquidaciones.beans.PrestadorLugarAtencion;
import java.util.Collections;
import java.sql.Connection;
import java.sql.Statement;
import java.sql.ResultSet;
import com.mchange.v2.c3p0.ComboPooledDataSource;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Helper y ServiceImpl reales sobre PostgreSQL aislado; no usa SMTP ni datos del portal. */
public class ComprasContactosOrdenJdbcTest {
    private static class Padron extends NotificarCotizacionPrestadorHelper {
        protected boolean redireccionQaHabilitada() { return false; }
    }

    private static void exigir(boolean condicion, String detalle) {
        if (!condicion) throw new AssertionError(detalle);
    }

    private static void probarObligatoriedad(ComboPooledDataSource pool) throws Exception {
        PrestadorServiceImpl servicio = new PrestadorServiceImpl();
        Connection con = pool.getConnection();
        try {
            Statement stmt = con.createStatement();
            try {
                stmt.executeUpdate("INSERT INTO public.prestad_contacto_e VALUES "
                        + "(16,1,now(),92),(16,16,now(),92),(16,14,now(),92),(16,11,now(),90),"
                        + "(16,13,now(),92),(16,12,now()+interval '1 day',92),(11,10,now(),93)");
                for (int id : new int[] {10, 11, 16}) {
                    try {
                        servicio.actualizarSolicitarCotizacionPrestador(id, true, "prueba");
                        throw new AssertionError("Se habilito cotizacion sin C propio y vigente en un lugar activo.");
                    } catch (FaltaContactoOrdenCompraException esperado) {
                        ResultSet rs = stmt.executeQuery("SELECT solicitar_cotizacion FROM public.prestador WHERE id_prestador=" + id);
                        try { exigir(rs.next() && !rs.getBoolean(1), "se conserva el check desmarcado"); }
                        finally { rs.close(); }
                    }
                }
                exigir(servicio.actualizarSolicitarCotizacionPrestador(15, true, "prueba") == 1, "habilita con C");
                ResultSet rs = stmt.executeQuery("SELECT solicitar_cotizacion FROM public.prestador WHERE id_prestador=15");
                try { exigir(rs.next() && rs.getBoolean(1), "habilitacion persistida"); }
                finally { rs.close(); }
                Prestador ficha = new Prestador(15);
                ficha.setTipo(new Prestador.TipoPrestador(1, "Prueba"));
                PrestadorLugarAtencion lugar = new PrestadorLugarAtencion();
                lugar.setFactura("INDIRECTO");
                lugar.setId_domicilio(90);
                lugar.setEstado(PrestadorLugarAtencion.ESTADOS.MODIF);
                ContactoElectronicoPrestador baja = new ContactoElectronicoPrestador();
                baja.setId(11);
                baja.setTipo(ContactoElectronico.Tipo.COMPRAS);
                baja.setEstado(ContactoElectronico.ESTADOS.BAJA);
                lugar.setContactosElectronicos(Collections.singletonList(baja));
                ficha.setLugaresAtencion(Collections.singletonList(lugar));
                try {
                    servicio.actualizar(ficha, "prueba");
                    throw new AssertionError("Se guardo la baja del ultimo C con el check activo.");
                } catch (FaltaContactoOrdenCompraException esperado) {
                    rs = stmt.executeQuery("SELECT baja_fecha IS NULL FROM public.contacto_e WHERE id_contacto_e=11");
                    try { exigir(rs.next() && rs.getBoolean(1), "rollback de la baja del ultimo C"); }
                    finally { rs.close(); }
                }
                servicio.actualizar(ficha, "prueba", Boolean.FALSE);
                rs = stmt.executeQuery("SELECT NOT p.solicitar_cotizacion AND ce.baja_fecha IS NOT NULL "
                        + "FROM public.prestador p, public.contacto_e ce WHERE p.id_prestador=15 AND ce.id_contacto_e=11");
                try { exigir(rs.next() && rs.getBoolean(1), "desmarcar y quitar ultimo C es atomico"); }
                finally { rs.close(); }
                ContactoElectronicoPrestador nuevo = new ContactoElectronicoPrestador();
                nuevo.setTipo(ContactoElectronico.Tipo.COMPRAS);
                nuevo.setEstado(ContactoElectronico.ESTADOS.NUEVO);
                nuevo.setContacto("oc-lugar@example.invalid");
                lugar.setContactosElectronicos(Collections.singletonList(nuevo));
                servicio.actualizar(ficha, "prueba", Boolean.TRUE);
                rs = stmt.executeQuery("SELECT pc.id_domicilio, p.solicitar_cotizacion FROM public.prestad_contacto_e pc "
                        + "JOIN public.contacto_e ce USING(id_contacto_e) JOIN public.prestador p USING(id_prestador) "
                        + "WHERE p.id_prestador=15 AND ce.contacto='oc-lugar@example.invalid' AND ce.tipo_contacto_e='C'");
                try { exigir(rs.next() && rs.getInt(1)==90 && rs.getBoolean(2) && !rs.next(), "C guardado en su lugar y check activo"); }
                finally { rs.close(); }
                exigir(Arrays.asList(new Padron().resolverDestinosOrdenCompra(15)).contains("oc-lugar@example.invalid"),
                        "la OC lee el nuevo destinatario del lugar");
                exigir(servicio.actualizarSolicitarCotizacionPrestador(10, false, "prueba") == 1,
                        "desmarcado permitido sin C asociado a lugar");
            } finally { stmt.close(); }
        } finally { con.close(); }
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 3 || !args[0].matches("compras_contactos_test_[a-z0-9_]+")
                || !args[1].matches("[0-9]{4,5}")) {
            throw new IllegalArgumentException("Se requiere base sintetica, puerto local y usuario de pruebas.");
        }
        ComboPooledDataSource pool = new ComboPooledDataSource();
        Field campo = ConnectionHelper.class.getDeclaredField("datasource");
        campo.setAccessible(true);
        Object anterior = campo.get(null);
        try {
            pool.setDriverClass("org.postgresql.Driver");
            pool.setJdbcUrl("jdbc:postgresql://127.0.0.1:" + args[1] + "/" + args[0]);
            pool.setUser(args[2]);
            pool.setMinPoolSize(1);
            pool.setMaxPoolSize(2);
            campo.set(null, pool);
            Padron padron = new Padron();
            String[] destinos = padron.resolverDestinosOrdenCompra(15);
            Set<String> reales = new HashSet<String>();
            for (String destino : destinos) reales.add(destino.toLowerCase(java.util.Locale.ENGLISH));
            exigir(destinos.length == 2 && reales.equals(new HashSet<String>(Arrays.asList(
                    "compras@example.invalid", "otra@example.invalid"))),
                    "Solo C vigentes, deduplicados; excluir E/F/S, bajas, futuros e invalidos");
            destinos = padron.resolverDestinosOrdenCompra(10);
            exigir(destinos.length == 1 && "migrado@example.invalid".equals(destinos[0]), "correo migrado del prestador");
            for (int id : new int[] { 12, 14, 16 }) {
                try {
                    padron.resolverDestinosOrdenCompra(id);
                    throw new AssertionError("Se acepto una ficha sin C valido: " + id);
                } catch (IllegalArgumentException esperado) {
                    exigir(esperado.getMessage().indexOf("C - Compras") >= 0, "rechazo explicito por falta de C");
                }
            }
            probarObligatoriedad(pool);
        } finally {
            campo.set(null, anterior);
            pool.close();
        }
        System.out.println("OK JDBC contactos C: relacion real, vigencia, bajas, tipos, deduplicacion y rechazos.");
    }
}
