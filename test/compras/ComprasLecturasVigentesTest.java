import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.service.BusquedaRequerimientoCompraServiceImpl;

/* Productive JDBC readers with simulated results from the PostgreSQL functions. */
public class ComprasLecturasVigentesTest {
    private static int checks;
    private static String nombre = "Nombre vigente";
    private static String descripcion = "Prestacion vigente";
    private static String codigo = "NUEVO";
    private static boolean ausente;
    private static boolean vacio;
    private static boolean reabierta;
    private static Integer idOrdenCompra;
    private static String lastSql;
    private static final Map<Integer,Object> binds = new HashMap<Integer,Object>();

    public static void main(String[] args) throws Exception {
        ConfiguracionComprasDatosFixture.instalar();
        BusquedaRequerimientoCompraServiceImpl service = new ConfiguracionComprasDatosFixture();
        Connection con = connection();
        RequerimientoCompra r = service.getCabeceraRequerimiento(con, 41);
        eq("master affiliate name", nombre, r.getAfiliadoNombre());
        eq("cabecera sin orden vigente", null, r.getIdOrdenCompra());
        check(!r.puedeAdministrarPresupuestos(), "empresa en cotizacion sin baja previa");
        reabierta = true;
        r = service.getCabeceraRequerimiento(con, 41);
        check(r.isEmpresaReabiertaPorOrden() && r.puedeAdministrarPresupuestos(),
                "una baja registrada permite readjudicar la empresa");
        r.setBajaFecha(new java.util.Date());
        check(!r.puedeAdministrarPresupuestos(), "un requerimiento inactivo no admite readjudicar");
        eq("requested requirement", Integer.valueOf(41), binds.get(Integer.valueOf(1)));
        nombre = "Nombre corregido";
        idOrdenCompra = Integer.valueOf(83);
        r = service.getCabeceraRequerimiento(con, 41);
        eq("master edit visible on next read", nombre, r.getAfiliadoNombre());
        eq("cabecera distingue numero de OC e ID del requerimiento", idOrdenCompra, r.getIdOrdenCompra());
        vacio = true;
        r = service.getCabeceraRequerimiento(con, 41);
        eq("empty master overrides old snapshot", null, r.getAfiliadoNombre());
        vacio = false;
        ausente = true;
        r = service.getCabeceraRequerimiento(con, 41);
        eq("missing master retains requirement", Integer.valueOf(41), r.getId());
        eq("missing master does not reuse old name", null, r.getAfiliadoNombre());
        ausente = false;
        RequerimientoCompraDetalle d = service.getDetalles(con, 41).get(0);
        eq("canonical detail description", descripcion, d.getDescripcionNomenclador());
        eq("canonical detail code", codigo, d.getCodigoNomenclador());
        descripcion = "Prestacion corregida"; codigo = "OTRO";
        d = service.getDetalles(con, 41).get(0);
        eq("detail master edit visible", descripcion, d.getDescripcionNomenclador());
        eq("detail master code edit visible", codigo, d.getCodigoNomenclador());
        vacio = true;
        d = service.getDetalles(con, 41).get(0);
        eq("empty detail master clears copied text", null, d.getDescripcionNomenclador());
        eq("current detail function", "select * from compras.consulta_detalle_requerimiento(?)", lastSql);
        System.out.println("COMPRAS_LECTURAS_VIGENTES_OFFLINE_OK checks=" + checks);
    }
    private static Connection connection() {
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class[] {Connection.class}, new InvocationHandler() {
            public Object invoke(Object p, Method m, Object[] a) throws Throwable {
                if ("prepareCall".equals(m.getName())) throw new SQLException("No SQL functions installed in fixture");
                if ("prepareStatement".equals(m.getName())) {
                    final String sql = ((String)a[0]).toLowerCase(); lastSql = sql;
                    final boolean detail = "select * from compras.consulta_detalle_requerimiento(?)".equals(sql);
                    String cabecera = "select r.*, (select oc.id_orden_compra from compras.orden_fecha_entrega(r.id) oc) as id_orden_compra, "
                            + "compras.empresa_reabierta_por_orden(r.id) as empresa_reabierta_oc from compras.consulta_requerimiento(?) r";
                    check(detail || cabecera.equals(sql), "canonical reader");
                    binds.clear();
                    return Proxy.newProxyInstance(PreparedStatement.class.getClassLoader(), new Class[] {PreparedStatement.class}, new InvocationHandler() {
                        public Object invoke(Object p, Method m, Object[] a) throws Throwable {
                            if (m.getName().startsWith("set") && a != null && a.length > 1) {binds.put((Integer)a[0],a[1]);return null;}
                            if ("executeQuery".equals(m.getName())) return rows(detail);
                            return defaultValue(m.getReturnType());
                        }
                    });
                }
                return defaultValue(m.getReturnType());
            }
        });
    }
    private static ResultSet rows(final boolean detail) {
        return (ResultSet) Proxy.newProxyInstance(ResultSet.class.getClassLoader(), new Class[] {ResultSet.class}, new InvocationHandler() {
            private boolean first = true;
            private Object last;
            public Object invoke(Object p, Method m, Object[] a) {
                if ("next".equals(m.getName())) {boolean r = first;first=false;return Boolean.valueOf(r);}
                if ("wasNull".equals(m.getName())) return Boolean.valueOf(last == null);
                if (m.getName().startsWith("get") && a != null) {
                    String key = String.valueOf(a[0]); last=null;
                    if ("empresa_reabierta_oc".equals(key)) return Boolean.valueOf(reabierta);
                    if ("sector_descripcion".equals(key)) last="RRHH";
                    if ("id".equals(key)) last=Integer.valueOf(detail?17:41);
                    if ("id_requerimiento".equals(key)) last=Integer.valueOf(41);
                    if ("id_orden_compra".equals(key)) last=idOrdenCompra;
                    if ("id_estado".equals(key)) last=Integer.valueOf(2);
                    if ("afiliado_cuil_titular".equals(key)) last="20000000001";
                    if ("afiliado_int".equals(key)) last=Integer.valueOf(0);
                    if ("afiliado_nombre".equals(key) && !ausente && !vacio) last=nombre;
                    if ("codigo_nomenclador".equals(key) && !vacio) last=codigo;
                    if ("descripcion_nomenclador".equals(key) && !vacio) last=descripcion;
                    if ("getInt".equals(m.getName())) return Integer.valueOf(last==null?0:((Number)last).intValue());
                    if ("getLong".equals(m.getName())) return Long.valueOf(last==null?0:((Number)last).longValue());
                    if ("getBoolean".equals(m.getName())) return Boolean.FALSE;
                    if ("getString".equals(m.getName())) return last==null?null:String.valueOf(last);
                    return last;
                }
                return defaultValue(m.getReturnType());
            }
        });
    }
    private static Object defaultValue(Class type) {
        if (type == Boolean.TYPE) return Boolean.FALSE;
        if (type == Integer.TYPE) return Integer.valueOf(0);
        if (type == Long.TYPE) return Long.valueOf(0);
        return null;
    }
    private static void eq(String label, Object expected, Object actual) {
        check(expected==null?actual==null:expected.equals(actual),label+": expected="+expected+" actual="+actual);
    }
    private static void check(boolean ok,String label) {checks++;if(!ok)throw new AssertionError(label);}
}
