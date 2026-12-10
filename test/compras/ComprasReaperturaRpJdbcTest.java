import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraReclamoPrestacional;
import ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraReclamoPrestacionalHelper;
import ar.com.ospim.compras.requerimientos.service.RequerimientoCompraReclamoPrestacionalServiceImpl;
import ar.com.ospim.util.ConnectionHelper;
import com.liferay.portal.model.User;
import com.liferay.portal.model.impl.UserImpl;
import com.mchange.v2.c3p0.ComboPooledDataSource;
import java.lang.reflect.Field;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Helper, JDBC y triggers de Compras reales sobre la base sintetica del runner. */
public class ComprasReaperturaRpJdbcTest {
    private static final RequerimientoCompraReclamoPrestacionalHelper helper =
            new RequerimientoCompraReclamoPrestacionalHelper();
    private static final RequerimientoCompraReclamoPrestacionalServiceImpl servicio =
            new RequerimientoCompraReclamoPrestacionalServiceImpl();
    private static ComboPooledDataSource pool;
    private static User usuario;
    private static int aprobadas;

    public static void main(String[] args) throws Exception {
        if (args.length != 2 || !args[0].matches("compras_orden_test_rp_[a-z0-9_]+")) {
            throw new IllegalArgumentException("Se requiere la base sintetica del runner.");
        }
        int puerto = Integer.parseInt(args[1]);
        if (puerto < 1 || puerto > 65535) throw new IllegalArgumentException("Puerto invalido.");
        String url = "jdbc:postgresql://127.0.0.1:" + puerto + "/" + args[0];
        // Inicializar el driver en este hilo antes de que c3p0 abra conexiones en paralelo.
        java.sql.DriverManager.getDriver(url);
        Field campo = ConnectionHelper.class.getDeclaredField("datasource");
        campo.setAccessible(true);
        Object anterior = campo.get(null);
        pool = new ComboPooledDataSource();
        try {
            pool.setDriverClass("org.postgresql.Driver");
            pool.setJdbcUrl(url);
            pool.setUser(System.getenv("PGUSER"));
            pool.setPassword(System.getenv("PGPASSWORD"));
            pool.setCheckoutTimeout(10000);
            pool.setAcquireRetryAttempts(1);
            campo.set(null, pool);
            usuario = new UserImpl();
            usuario.setScreenName("operador_fixture");
            ciclos();
            concurrentes();
            bloqueos();
            bajaDesdeCadaEstado();
            System.out.println("APROBADAS_REAPERTURA_JDBC=" + aprobadas);
        } finally {
            campo.set(null, anterior);
            pool.close();
        }
    }

    private static void ciclos() throws Exception {
        String anterior = null;
        for (int ciclo = 0; ciclo <= 2; ciclo++) {
            String token = helper.nuevoTokenCreacion(1);
            if (anterior != null) {
                exigir(rechazaReserva(1, anterior), "Formulario del ciclo previo rechazado bajo lock");
                String cancelado = helper.nuevoTokenCreacion(1);
                helper.reservarCreacion(1, cancelado, usuario.getScreenName());
                helper.cancelarBorrador(1, cancelado, usuario.getScreenName());
                exigir(historial(1) == ciclo && relacion(1) == null, "Cancelar conserva todas las bajas");
            }
            helper.reservarCreacion(1, token, usuario.getScreenName());
            exigir(rechazaReserva(1, token(ciclo)), "Segundo intento sobre reserva vigente rechazado");
            if (anterior != null) {
                Connection con = pool.getConnection();
                boolean rechazado = false;
                try {
                    con.setAutoCommit(false);
                    try { servicio.finalizarCreacion(con,1,token,100+ciclo,usuario.getScreenName()); }
                    catch (Exception esperada) { rechazado = true; }
                    con.rollback();
                } finally { con.close(); }
                exigir(rechazado && historial(1) == ciclo && token.equals(relacion(1).getTokenReserva()),
                        "Token actual no permite revincular un ID de RP historico");
                helper.cancelarBorrador(1, anterior, usuario.getScreenName());
                exigir(token.equals(relacion(1).getTokenReserva()), "Cancelar con nonce viejo deja la reserva actual intacta");
            }
            int rp = 101 + ciclo;
            enlazar(1, token, rp);
            helper.reservarCreacion(1, token(ciclo), usuario.getScreenName());
            exigir(relacion(1).isVinculado() && relacion(1).getIdReclamoPrestacionalInt() == rp,
                    "RP corriente consultable; segundo inicio conserva vinculo");
            if (ciclo < 2) {
                String tipo = ciclo == 0 ? "OTR" : "AUT";
                ejecutar("INSERT INTO autorizaciones.reclamos_prestacionales_prestaciones "
                        + "(id_reclamo_prestacional,comprobante_tipo,comprobante_fecha,comprobante_nro) VALUES "
                        + "(" + rp + ",'" + tipo + "',DATE '2026-11-16',NULL),"
                        + "(" + rp + ",'" + tipo + "',DATE '2026-11-16','00000000')");
                helper.borrarReclamoPrestacional(rp, usuario);
                exigir(numero("SELECT count(*) FROM autorizaciones.reclamos_prestacionales_prestaciones "
                        + "WHERE id_reclamo_prestacional=" + rp + " AND comprobante_tipo='" + tipo + "' "
                        + "AND comprobante_fecha=DATE '2026-11-16' "
                        + "AND (comprobante_nro IS NULL OR comprobante_nro='00000000')") == 2,
                        "Baja conserva las fechas y ambos comprobantes sin numero significativo de tipo " + tipo);
                exigir(numero("SELECT estado FROM compras.requerimiento WHERE id_requerimiento=1") == 2
                        && relacion(1) == null && historial(1) == ciclo + 1,
                        "Baja confirmada, una sola copia y estado editable");
                exigir(numero("SELECT count(*) FROM compras.requerimiento_reclamo_prestacional_historial h "
                        + "JOIN autorizaciones.reclamos_prestacionales r ON r.id=h.id_reclamo_prestacional "
                        + "WHERE h.id_requerimiento=1 AND h.estado='BAJA' AND h.baja_fecha=r.baja_fecha "
                        + "AND h.baja_usr=r.baja_usr AND h.baja_usr='operador_fixture' AND h.token_reserva IS NULL")
                        == ciclo + 1, "Historico completo, fechas e identidad de baja coincidentes");
                exigir(numero("SELECT count(*) FROM compras.requerimiento_detalle WHERE id_requerimiento=1 "
                        + "AND id_prestador IS NULL") == 1
                        && numero("SELECT count(*) FROM compras.requerimiento_presupuesto WHERE id_requerimiento=1") == 1,
                        "Limpia adjudicado y mantiene presupuesto");
                // Simula los valores aportados por la comparativa. La transicion 2 -> 3 usa el trigger real.
                ejecutar("UPDATE compras.requerimiento_detalle SET id_prestador=501,precio_unitario_estimado=12,"
                        + "precio_total_estimado=cantidad*12 WHERE id_requerimiento=1");
                ejecutar("UPDATE compras.requerimiento SET estado=3 WHERE id_requerimiento=1");
            }
            anterior = token;
        }
        exigir(historial(1) == 2 && numero("SELECT count(*) FROM autorizaciones.reclamos_prestacionales "
                + "WHERE id BETWEEN 101 AND 103 AND baja_fecha IS NULL") == 1, "Dos ciclos completos, tres RP distintos");
    }

    private static void concurrentes() throws Exception {
        final CyclicBarrier juntos = new CyclicBarrier(2);
        Callable<Boolean> intento = new Callable<Boolean>() {
            public Boolean call() throws Exception {
                juntos.await(10,TimeUnit.SECONDS);
                return Boolean.valueOf(!rechazaReserva(2, token(0)));
            }
        };
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> uno = hilos.submit(intento);
            Future<Boolean> dos = hilos.submit(intento);
            exigir(uno.get(20,TimeUnit.SECONDS).booleanValue() != dos.get(20,TimeUnit.SECONDS).booleanValue()
                    && relacion(2).isReservado(), "Una reserva entre dos conexiones concurrentes");
        } finally { hilos.shutdownNow(); }
        String original = relacion(2).getTokenReserva();
        boolean fallo = false;
        try { enlazar(2, token(0), 202); } catch (Exception esperada) { fallo = true; }
        exigir(fallo && numero("SELECT count(*) FROM autorizaciones.reclamos_prestacionales WHERE id=202") == 0
                && original.equals(relacion(2).getTokenReserva()), "Fallo de vinculacion revierte RP insertado y conserva reserva");
    }

    private static void bloqueos() throws Exception {
        String token = token(0);
        helper.reservarCreacion(3, token, usuario.getScreenName());
        enlazar(3, token, 303);
        ejecutar("INSERT INTO compras.requerimiento_orden_compra(id_requerimiento,id_reclamo_prestacional) VALUES (3,303)");
        boolean fallo = false;
        try { helper.borrarReclamoPrestacional(303, usuario); } catch (Exception esperada) {
            fallo = estadoSql(esperada,"P4001");
            exigir(esperada.getMessage().indexOf("RP 303") >= 0 && esperada.getMessage().indexOf("listado de OC") >= 0,
                    "El bloqueo identifica el RP y donde Compras puede revisar la OC");
        }
        exigir(fallo && relacion(3).isVinculado() && historial(3) == 0 && numero("SELECT count(*) "
                + "FROM autorizaciones.reclamos_prestacionales WHERE id=303 AND baja_fecha IS NULL") == 1,
                "OC impide baja, revierte RP, vinculo y archivo");
        // La entrada del boton solo acepta la baja ejecutada en su transaccion actual.
        fallo = false;
        try { ejecutar("SELECT compras.reabrir_por_baja_rp(4,404,'operador_original'::varchar,4,2)"); }
        catch (Exception esperada) { fallo = estadoSql(esperada,"P4003"); }
        exigir(fallo && relacion(4).isBaja() && historial(4) == 0,
                "La entrada de baja normal no recupera una baja historica");
        exigir(relacion(4).isBaja() && rechazaReserva(4, token(0)) && historial(4) == 0, "BAJA anterior no se libera por abrir o reservar");
        fallo = false;
        try { helper.recuperarBajaAnterior(4, 404, 2, "operador_fixture"); }
        catch (IllegalStateException esperada) { fallo = true; }
        exigir(fallo && historial(4) == 0 && relacion(4).isBaja(), "Una vista previa desactualizada conserva la baja");
        fallo = false;
        try { helper.recuperarBajaAnterior(4, 707, 4, "operador_fixture"); }
        catch (IllegalStateException esperada) { fallo = true; }
        exigir(fallo && historial(4) == 0 && historial(7) == 0, "Un RP ajeno no permite reabrir el requerimiento");
        helper.recuperarBajaAnterior(4, 404, 4, "operador_fixture");
        exigir(historial(4) == 1 && relacion(4) == null && numero("SELECT estado FROM compras.requerimiento "
                + "WHERE id_requerimiento=4") == 2, "Recuperacion legacy individual identifica anteriores y audita");
        fallo = false;
        try { helper.recuperarBajaAnterior(4, 404, 4, "operador_fixture"); }
        catch (IllegalStateException esperada) { fallo = true; }
        exigir(fallo && historial(4) == 1 && relacion(4) == null, "Repetir la recuperacion conserva un solo ciclo");
        fallo = false;
        try { helper.recuperarBajaAnterior(5, 505, 4, "operador_fixture"); }
        catch (IllegalStateException esperada) { fallo = true; }
        exigir(fallo && relacion(5).isBaja() && historial(5) == 0, "BAJA con RP activo no mueve ni archiva");
        helper.recuperarBajaAnterior(7, 707, 2, "operador_fixture");
        exigir(historial(7) == 1 && relacion(7) == null, "BAJA ya en cotizacion sin adjudicado se recupera por ID");
        fallo = false;
        try { ejecutar("SELECT compras.recuperar_baja_rp(8,808,'operador_fixture'::varchar)"); }
        catch (java.sql.SQLException esperada) { fallo = "P4003".equals(esperada.getSQLState()); }
        exigir(fallo && relacion(8).isBaja() && historial(8) == 0, "Adjudicacion posterior a baja se conserva para revision");
        exigir(numero("SELECT count(*) FROM autorizaciones.reclamos_prestacionales_cuenta_bancaria "
                + "WHERE id_reclamo_prestacional=303 AND baja_fecha IS NULL") == 1, "Rollback conserva cuenta bancaria del RP");
        String nueve = helper.nuevoTokenCreacion(9);
        helper.reservarCreacion(9,nueve,usuario.getScreenName());
        enlazar(9,nueve,909);
        comprobarComprobantesSinImputacion();
        ejecutar("INSERT INTO autorizaciones.reclamos_prestacionales_prestaciones "
                + "(id_reclamo_prestacional,comprobante_tipo,comprobante_nro,comprobante_fecha) VALUES "
                + "(909,'OTR',NULL,DATE '2026-11-16'),(909,'FCP','1234',DATE '2026-11-16')");
        helper.borrarReclamoPrestacional(909,usuario);
        exigir(relacion(9) == null && historial(9) == 1
                && numero("SELECT estado FROM compras.requerimiento WHERE id_requerimiento=9") == 2
                && numero("SELECT count(*) FROM autorizaciones.reclamos_prestacionales WHERE id=909 AND baja_fecha IS NOT NULL") == 1
                && numero("SELECT count(*) FROM autorizaciones.reclamos_prestacionales_prestaciones "
                        + "WHERE id_reclamo_prestacional=909 AND comprobante_fecha=DATE '2026-11-16' AND "
                        + "((comprobante_tipo='FCP' AND comprobante_nro='1234') OR (comprobante_tipo='OTR' AND comprobante_nro IS NULL))") == 2,
                "La baja archiva el RP y conserva los comprobantes de ambas prestaciones");
        exigir(helper.nuevoTokenCreacion(9) != null, "La factura historica permite iniciar otro ciclo de RP");
        String diez = helper.nuevoTokenCreacion(10);
        helper.reservarCreacion(10,diez,usuario.getScreenName());
        enlazar(10,diez,1010);
        ejecutar("INSERT INTO public.liquidacion_reclamo_prestacional(id_reclamo_prestacional) VALUES (1010)");
        fallo = false;
        try { helper.borrarReclamoPrestacional(1010,usuario); } catch (Exception esperada) {
            fallo = estadoSql(esperada,"P4004");
            exigir(esperada.getMessage().indexOf("RP 1010") >= 0 && esperada.getMessage().indexOf("Liquidaciones") >= 0,
                    "El rechazo contable indica el RP y el area que puede revisar la imputacion");
        }
        exigir(fallo && relacion(10).isVinculado() && historial(10) == 0, "Liquidacion sin OC ni factura impide baja");
        ejecutar("INSERT INTO autorizaciones.reclamos_prestacionales_prestaciones(id,id_reclamo_prestacional) VALUES (8303,103)");
        ejecutar("INSERT INTO public.reintegro_farmacia_reclamo_prestacional(id_reclamos_prestacional_prestaciones) VALUES (8303)");
        fallo = false;
        try { helper.borrarReclamoPrestacional(103,usuario); } catch (Exception esperada) { fallo = estadoSql(esperada,"P4004"); }
        exigir(fallo && relacion(1).isVinculado() && historial(1) == 2, "Reintegro asociado solo a la prestacion impide baja");
        fallo = false;
        try { helper.reservarCreacion(11,token(0),usuario.getScreenName()); }
        catch (Exception esperada) { fallo = estadoSql(esperada,"P4991"); }
        exigir(fallo && relacion(11) == null && historial(11) == 0, "Fallo posterior al INSERT de reserva revierte la fila");
        String doce = helper.nuevoTokenCreacion(12);
        helper.reservarCreacion(12,doce,usuario.getScreenName());
        enlazar(12,doce,1212);
        fallo = false;
        try { helper.borrarReclamoPrestacional(1212,usuario); }
        catch (Exception esperada) { fallo = estadoSql(esperada,"P4992"); }
        exigir(fallo && relacion(12).isVinculado() && historial(12) == 0
                && numero("SELECT count(*) FROM autorizaciones.reclamos_prestacionales WHERE id=1212 AND baja_fecha IS NULL") == 1
                && numero("SELECT estado FROM compras.requerimiento WHERE id_requerimiento=12") == 4,
                "Fallo posterior al archivo y cambio de estado revierte RP, vinculo, cabecera e historial");
        ejecutar("INSERT INTO compras.requerimiento_autorizacion_notificacion "
                + "(id_requerimiento,token,estado_envio,alta_fecha,alta_usr) VALUES "
                + "(12,'00000000-0000-4000-8000-000000000012','ENVIANDO',now(),'operador_fixture')");
        fallo = false;
        try { helper.borrarReclamoPrestacional(1212,usuario); }
        catch (Exception esperada) { fallo = estadoSql(esperada,"P4006"); }
        exigir(fallo && relacion(12).isVinculado() && historial(12) == 0
                && numero("SELECT estado FROM compras.requerimiento WHERE id_requerimiento=12") == 4
                && numero("SELECT count(*) FROM autorizaciones.reclamos_prestacionales WHERE id=1212 AND baja_fecha IS NULL") == 1
                && numero("SELECT count(*) FROM compras.requerimiento_autorizacion_notificacion WHERE id_requerimiento=12 "
                        + "AND estado_envio='ENVIANDO' AND fecha_resultado IS NULL") == 1,
                "Notificacion en curso impide la baja y conserva RP, requerimiento, vinculo, historial y envio");
        for (int id=13; id<=14; id++) {
            fallo = false;
            try { ejecutar("SELECT compras.recuperar_baja_rp(" + id + "," + (id*101) + ",'operador_fixture'::varchar)"); }
            catch (Exception esperada) { fallo = estadoSql(esperada,"P4002"); }
            exigir(fallo && historial(id) == 0 && relacion(id).isBaja(),
                    "Recuperacion denegada en requerimiento " + (id==13 ? "anulado" : "finalizado"));
        }
        fallo = false;
        try { ejecutar("SELECT compras.recuperar_baja_rp(15,1515,'operador_fixture'::varchar)"); }
        catch (Exception esperada) { fallo = estadoSql(esperada,"P4003"); }
        exigir(fallo && historial(15) == 0 && relacion(15).isBaja()
                && numero("SELECT estado FROM compras.requerimiento WHERE id_requerimiento=15") == 4,
                "Baja futura coincidente de RP y vinculo no acredita baja efectiva");
        // Inyectar en otro caso sintetico la misma incoherencia, ya en el archivo.
        ejecutar("WITH futura AS (UPDATE autorizaciones.reclamos_prestacionales SET baja_fecha=localtimestamp+interval '1 day' "
                + "WHERE id=707 RETURNING id,baja_fecha) UPDATE compras.requerimiento_reclamo_prestacional_historial h "
                + "SET baja_fecha=f.baja_fecha,reapertura_fecha=f.baja_fecha FROM futura f WHERE h.id_reclamo_prestacional=f.id");
        fallo = false;
        try { helper.nuevoTokenCreacion(7); } catch (Exception esperada) { fallo = estadoSql(esperada,"P4003"); }
        exigir(fallo && historial(7) == 1 && relacion(7) == null, "Historial con fecha futura no habilita reservar");
        ejecutar("INSERT INTO public.liquidacion_reclamo_prestacional(id_reclamo_prestacional) VALUES (404)");
        fallo = false;
        try { helper.nuevoTokenCreacion(4); }
        catch (Exception esperada) { fallo = estadoSql(esperada,"P4004"); }
        exigir(fallo && historial(4) == 1 && relacion(4) == null,
                "Imputacion posterior del RP archivado impide una nueva creacion");
        exigir(rechazaReserva(6,token(0)) && relacion(6).isError(), "ERROR no se reemplaza");
    }

    private static void bajaDesdeCadaEstado() throws Exception {
        int[] estados = {1,2,3,4,5,6,7,99};
        for (int i = 0; i < estados.length; i++) {
            int origen = estados[i];
            int req = 30 + origen;
            int rp = 30000 + origen;
            int detalle = 3000 + origen;
            if (origen != 1) {
                exigir(numero("SELECT compras.actualizar_detalle_adjudicado(2,11,22,501,"
                        + "'operador_fixture'," + req + "," + detalle + ")") == 1,
                        "Preparada adjudicacion parcial para estado " + origen);
            }
            if (origen == 2) {
                exigir(numero("SELECT compras.actualizar_detalle_adjudicado(0,0,0,501,"
                        + "'operador_fixture',32,3102)") == 1, "Preparada omision automatica en A COTIZAR");
            }
            if (origen == 7) {
                ejecutar("INSERT INTO autorizaciones.reclamos_prestacionales_prestaciones "
                        + "(id_reclamo_prestacional,comprobante_tipo,comprobante_nro,comprobante_fecha) VALUES "
                        + "(" + rp + ",'FCE','7201',DATE '2026-11-30')");
            }
            if (origen == 7 || origen == 3) {
                ejecutar("INSERT INTO compras.requerimiento_autorizacion_notificacion "
                        + "(id_requerimiento,token,estado_envio,alta_fecha,alta_usr,fecha_resultado,resultado_smtp) "
                        + "VALUES (" + req + ",'aviso-" + req + "','ENVIADO',now(),'operador_fixture',now(),'ACEPTADO')");
            }
            helper.borrarReclamoPrestacional(rp,usuario);
            exigir(numero("SELECT estado FROM compras.requerimiento WHERE id_requerimiento=" + req) == 2
                    && relacion(req) == null && historial(req) == 1
                    && numero("SELECT count(*) FROM compras.requerimiento_reclamo_prestacional_historial h "
                            + "JOIN autorizaciones.reclamos_prestacionales r ON r.id=h.id_reclamo_prestacional "
                            + "WHERE h.id_requerimiento=" + req + " AND r.id=" + rp + " AND h.estado_origen=" + origen
                            + " AND h.estado_destino=2 AND h.baja_fecha=r.baja_fecha AND h.baja_usr=r.baja_usr") == 1,
                    "Baja normal desde estado " + origen + " archiva y desasocia el RP en una transaccion");
            exigir(numero("SELECT count(*) FROM compras.requerimiento_detalle WHERE id_detalle=" + detalle
                    + " AND baja_fecha IS NULL AND id_prestador IS NULL AND cantidad=7 AND cantidad_solicitada IS NULL "
                    + "AND precio_unitario_estimado IS NULL AND precio_total_estimado IS NULL") == 1,
                    "Sin ganador y con cantidad solicitada original desde estado " + origen);
        }
        exigir(numero("SELECT count(*) FROM compras.requerimiento_detalle WHERE id_detalle=3102 "
                + "AND cantidad=3 AND cantidad_solicitada IS NULL AND baja_por_adjudicacion IS NULL "
                + "AND id_prestador IS NULL AND baja_fecha IS NULL AND baja_usr IS NULL") == 1
                && numero("SELECT count(*) FROM compras.requerimiento_detalle WHERE id_detalle=3202 "
                        + "AND cantidad=4 AND baja_fecha=DATE '2026-01-10' AND baja_usr='baja_manual'") == 1,
                "A COTIZAR restaura el omitido automatico y conserva la baja manual");
        exigir(numero("SELECT count(*) FROM compras.requerimiento_autorizacion_notificacion WHERE id_requerimiento IN (33,37)") == 0
                && numero("SELECT count(*) FROM compras.requerimiento_reclamo_prestacional_historial "
                        + "WHERE id_requerimiento IN (33,37) "
                        + "AND adjudicacion_anterior->'notificacion_autorizacion'->>'token'=('aviso-' || id_requerimiento::text)") == 2,
                "Avisos confirmados pasan al historial aun si la cabecera ya cambio de estado");
    }

    private static void comprobarComprobantesSinImputacion() throws Exception {
        String[][] casos = {
            {"OTR con numero", "'OTR','00012',NULL"},
            {"AUT con numero", "'AUT','19',DATE '2026-11-16'"},
            {"FCP sin numero ni fecha", "'FCP',NULL,NULL"},
            {"FCE sin numero ni fecha", "'FCE',NULL,NULL"},
            {"Recibo con fecha", "'RCB',NULL,DATE '2026-11-16'"},
            {"Tipo desconocido con fecha", "'XYZ',NULL,DATE '2026-11-16'"},
            {"Tipo nulo con fecha", "NULL,NULL,DATE '2026-11-16'"}
        };
        for (int i=0; i<casos.length; i++) {
            Connection con = pool.getConnection();
            try {
                con.setAutoCommit(false);
                ejecutar(con,"INSERT INTO autorizaciones.reclamos_prestacionales_prestaciones "
                        + "(id_reclamo_prestacional,comprobante_tipo,comprobante_nro,comprobante_fecha) "
                        + "VALUES (909," + casos[i][1] + ")");
                ejecutar(con,"SELECT compras.validar_dependencias_reapertura_rp(9,909)");
            } finally {
                try { con.rollback(); } finally { con.close(); }
            }
            aprobadas++;
            System.out.println("OK " + casos[i][0] + " permite continuar la baja");
        }
    }

    private static boolean estadoSql(Throwable t, String estado) {
        while (t != null) {
            if (t instanceof java.sql.SQLException && estado.equals(((java.sql.SQLException)t).getSQLState())) return true;
            t=t.getCause();
        }
        return false;
    }

    private static boolean rechazaReserva(int id, String token) throws Exception {
        try { helper.reservarCreacion(id, token, usuario.getScreenName()); return false; }
        catch (Exception esperada) {
            if (esperada instanceof java.sql.SQLException) throw esperada;
            return true;
        }
    }

    private static String token(int ciclo) {
        return UUID.randomUUID().toString() + (ciclo == 0 ? "" : "." + ciclo);
    }

    private static void enlazar(int id, String token, int rp) throws Exception {
        Connection con = pool.getConnection();
        try {
            con.setAutoCommit(false);
            ejecutar(con,"INSERT INTO autorizaciones.reclamos_prestacionales(id) VALUES (" + rp + ")");
            servicio.finalizarCreacion(con,id,token,rp,usuario.getScreenName());
            ejecutar(con,"UPDATE compras.requerimiento SET estado=4 WHERE id_requerimiento=" + id);
            con.commit();
        } catch (Exception ex) { con.rollback(); throw ex; }
        finally { con.close(); }
    }

    private static RequerimientoCompraReclamoPrestacional relacion(int id) throws Exception {
        return servicio.obtenerPorRequerimiento(id);
    }

    private static int historial(int id) throws Exception {
        return numero("SELECT count(*) FROM compras.requerimiento_reclamo_prestacional_historial WHERE id_requerimiento=" + id);
    }

    private static void ejecutar(String sql) throws Exception {
        Connection con = pool.getConnection();
        try { ejecutar(con, sql); } finally { con.close(); }
    }

    private static void ejecutar(Connection con,String sql) throws Exception {
        Statement s = con.createStatement();
        try { s.execute(sql); } finally { s.close(); }
    }

    private static int numero(String sql) throws Exception {
        Connection con = pool.getConnection();
        try {
            Statement s = con.createStatement();
            try {
                ResultSet rs = s.executeQuery(sql);
                try { if (!rs.next()) throw new Exception("Falta fila para " + sql); return rs.getInt(1); }
                finally { rs.close(); }
            } finally { s.close(); }
        } finally { con.close(); }
    }

    private static void exigir(boolean ok, String caso) throws Exception {
        if (!ok) throw new Exception("FALLO: " + caso);
        System.out.println("OK " + caso);
        aprobadas++;
    }
}
