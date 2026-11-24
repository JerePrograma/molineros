import ar.com.ospim.afiliados.NoSuchAfiliadoEntryException;
import ar.com.ospim.afiliados.beans.Afiliado;
import ar.com.ospim.afiliados.services.EditarAfiliadoServiceImpl;
import ar.com.ospim.afiliados.services.EditarAfiliadoServiceUtil;
import ar.com.ospim.autorizaciones.beans.ReclamoPrestacional;
import ar.com.ospim.autorizaciones.services.ReclamoPrestacionServiceImpl;
import ar.com.ospim.util.ConnectionHelper;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.util.Date;

/** Ejecuta getReclamoPrestacional con una cabecera JDBC y un padron de prueba. */
public class ReclamoPrestacionalTitularTest {
    private static final String CLAVE = "grupo-de-prueba";
    private static final int ID_RP = 25;

    private static class Padron extends EditarAfiliadoServiceImpl {
        final Afiliado titular = new Afiliado(CLAVE, 0, "personal-titular");
        final Afiliado familiar = new Afiliado(CLAVE, 3, "personal-familiar");
        boolean sinTitular;
        int consultasTitular;

        public Afiliado getAfiliadoEntryInclusoDadoBaja(String clave, int integrante, Connection con)
                throws NoSuchAfiliadoEntryException {
            exigir(CLAVE.equals(clave), "Se consulto otra familia.");
            if (integrante == 3) return familiar;
            exigir(integrante == 0, "Se consulto otro integrante.");
            consultasTitular++;
            if (sinTitular) throw new NoSuchAfiliadoEntryException("Titular de prueba ausente.");
            return titular;
        }

        public Afiliado getAfiliadoInclusoDadoBajaPorCuil(String cuil, Connection con)
                throws NoSuchAfiliadoEntryException {
            throw new NoSuchAfiliadoEntryException("La clave familiar no identifica un CUIL personal.");
        }
    }

    private static class Cabecera implements InvocationHandler {
        int integrante;
        boolean fila;

        Object objeto(Class tipo) {
            return Proxy.newProxyInstance(getClass().getClassLoader(), new Class[] { tipo }, this);
        }

        public Object invoke(Object proxy, Method metodo, Object[] argumentos) {
            String nombre = metodo.getName();
            if ("prepareCall".equals(nombre)) {
                fila = ((String) argumentos[0]).indexOf("reclamoprestaciones_by_id") >= 0;
                return objeto(CallableStatement.class);
            }
            if ("executeQuery".equals(nombre)) return objeto(ResultSet.class);
            if ("next".equals(nombre)) {
                boolean actual = fila;
                fila = false;
                return Boolean.valueOf(actual);
            }
            if ("getString".equals(nombre) && "rp_cuil_titular".equals(argumentos[0])) return CLAVE;
            if ("getInt".equals(nombre) && "rp_inte".equals(argumentos[0])) return Integer.valueOf(integrante);
            if (metodo.getReturnType() == Integer.TYPE) return Integer.valueOf(0);
            if (metodo.getReturnType() == Boolean.TYPE) return Boolean.FALSE;
            return null;
        }
    }

    private static void exigir(boolean condicion, String mensaje) {
        if (!condicion) throw new AssertionError(mensaje);
    }

    public static void main(String[] args) throws Exception {
        Cabecera datos = new Cabecera();
        ConnectionHelper.lectura = (Connection) datos.objeto(Connection.class);
        Field servicio = EditarAfiliadoServiceUtil.class.getDeclaredField("instance");
        servicio.setAccessible(true);
        Object original = servicio.get(null);
        Padron padron = new Padron();
        padron.titular.setBaja_fecha(new Date(0));
        try {
            servicio.set(null, padron);
            ReclamoPrestacionServiceImpl reclamos = new ReclamoPrestacionServiceImpl();
            datos.integrante = 0;
            ReclamoPrestacional rp = reclamos.getReclamoPrestacional(ID_RP);
            exigir(rp.getAfiliadoTitular() == rp.getAfiliado() && rp.getAfiliadoTitular() == padron.titular,
                    "El titular cargado debe conservar identidad y baja.");
            exigir(padron.consultasTitular == 1, "Se volvio a consultar al titular ya cargado.");

            datos.integrante = 3;
            rp = reclamos.getReclamoPrestacional(ID_RP);
            exigir(rp.getAfiliado() == padron.familiar && rp.getAfiliadoTitular() == padron.titular,
                    "Se deben distinguir beneficiario y titular del grupo.");
            exigir(padron.consultasTitular == 2, "Falta la consulta por integrante cero.");

            padron.sinTitular = true;
            try {
                reclamos.getReclamoPrestacional(ID_RP);
                throw new AssertionError("Se acepto un familiar sin titular.");
            } catch (NoSuchAfiliadoEntryException esperado) {
                exigir(padron.consultasTitular == 3, "Se consulto otra clave al faltar el titular.");
            }
            System.out.println("OK RP titular, familiar, titular de baja y titular ausente.");
        } finally {
            servicio.set(null, original);
            ConnectionHelper.lectura = null;
        }
    }
}
