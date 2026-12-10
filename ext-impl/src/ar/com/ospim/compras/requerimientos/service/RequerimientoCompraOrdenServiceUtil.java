package ar.com.ospim.compras.requerimientos.service;

import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrden;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrdenSuministro;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa;
import ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraOrdenHelper;
import java.util.List;
import java.util.Map;
import java.util.Date;
import java.math.BigDecimal;

public class RequerimientoCompraOrdenServiceUtil {

    private static final RequerimientoCompraOrdenServiceImpl service =
            new RequerimientoCompraOrdenServiceImpl();

    public static void completarDatosConsulta(RequerimientoCompraOrden orden,
            RequerimientoCompra requerimiento) throws Exception {
        service.completarDatosConsulta(orden, requerimiento);
    }

    public static List<RequerimientoCompraOrden> buscarEmitidas(Integer idOrdenCompra,
            Date fechaAltaDesde, Date fechaAltaHasta, Integer idSector,
            int estadoOrdenCompra, int inicio, int cantidad) throws Exception {
        return service.buscarEmitidas(idOrdenCompra, fechaAltaDesde, fechaAltaHasta,
                idSector, estadoOrdenCompra, inicio, cantidad);
    }

    public static List<RequerimientoCompraOrden> buscarEmitidas(Integer idOrdenCompra,
            Date fechaAltaDesde, Date fechaAltaHasta, Integer idSector,
            int estadoOrdenCompra, int inicio, int cantidad, Integer idReclamoPrestacional) throws Exception {
        return service.buscarEmitidas(idOrdenCompra, fechaAltaDesde, fechaAltaHasta,
                idSector, estadoOrdenCompra, inicio, cantidad, idReclamoPrestacional);
    }

    public static RequerimientoCompraOrdenSuministro obtenerSuministro(int idOrdenCompra)
            throws Exception {
        return service.obtenerSuministro(idOrdenCompra);
    }

    public static Map<Integer, String> obtenerDescripcionesOrden(int idRequerimiento) throws Exception {
        return service.obtenerDescripcionesOrden(idRequerimiento);
    }

    public static RequerimientoCompraOrden obtenerPorRequerimiento(int idRequerimiento)
            throws Exception {
        return service.obtenerPorRequerimiento(idRequerimiento);
    }

    public static RequerimientoCompraOrden crear(RequerimientoCompraOrden orden,
            String usuario) throws Exception {
        return new RequerimientoCompraOrdenHelper().crear(orden, usuario);
    }

    public static RequerimientoCompraOrden actualizar(RequerimientoCompraOrden orden,
            String usuario) throws Exception {
        return new RequerimientoCompraOrdenHelper().actualizar(orden, usuario);
    }
    public static Transaccion abrirTransaccion() throws Exception {return new Transaccion(service.abrirTransaccion());}
    static Transaccion usarTransaccion(java.sql.Connection con) {
        return new Transaccion(service.usarTransaccion(con));
    }

    public static byte[] pdfOrdenSustituida(int req, int orden) throws Exception {
        return service.pdfOrdenSustituida(req, orden);
    }

    public static class Transaccion {
        public void archivarParaSustitucion(int req, int orden, int version, String usuario, String proveedor, byte[] pdf) throws Exception {
            tx.archivarParaSustitucion(req, orden, version, usuario, proveedor, pdf);
        }

        public void completarSustitucion(int req, int anterior, int nueva, int presupuesto, String usuario) throws Exception {
            tx.completarSustitucion(req, anterior, nueva, presupuesto, usuario);
        }

        private final RequerimientoCompraOrdenServiceImpl.Transaccion tx;
        private Transaccion(RequerimientoCompraOrdenServiceImpl.Transaccion tx){this.tx=tx;}
        public Map<String, String> preparacionOrdenExterna(int req, int numero) throws Exception {
            return tx.preparacionOrdenExterna(req, numero);
        }
        public long prepararOrdenExterna(int req, int numero, int rp, java.util.Date fecha, String documento, String huella,
                String condiciones, String seguimiento, String renglones, java.math.BigDecimal total, long carpeta,
                String nombre, String version, String usuario, String motivo) throws Exception {
            return tx.prepararOrdenExterna(req, numero, rp, fecha, documento, huella, condiciones, seguimiento,
                    renglones, total, carpeta, nombre, version, usuario, motivo);
        }
        public long cambiarPreparacionOrdenExterna(long id, int req, String operacion, String huella,
                String condiciones, String usuario, String motivo) throws Exception {
            return tx.cambiarPreparacionOrdenExterna(id, req, operacion, huella, condiciones, usuario, motivo);
        }
        public void autorizarPreparacion(int req, int autorizado, String usuario) throws Exception {
            tx.autorizarPreparacion(req, autorizado, usuario);
        }
        public List<Map<String, String>> historialPreparacionesOrdenExterna(int numero) throws Exception {
            return tx.historialPreparacionesOrdenExterna(numero);
        }

        public Map<String,String> referenciaOrdenExterna(int numero) throws Exception {
            return tx.referenciaOrdenExterna(numero);
        }
        public int consultarOrdenExterna(int numero, String huella) throws Exception {
            return tx.consultarOrdenExterna(numero, huella);
        }
        public List<String> renglonesRpExterna(int req, int rp, int prestador) throws Exception {
            return tx.renglonesRpExterna(req, rp, prestador);
        }
        public int registrarOrdenExterna(int numero, int orden, int rp, String documento, String huella, String usuario, String revision) throws Exception {
            return tx.registrarOrdenExterna(numero, orden, rp, documento, huella, usuario, revision);
        }
        public RequerimientoCompra bloquearYObtenerRequerimiento(int id)throws Exception{return tx.bloquearYObtenerRequerimiento(id);}
        public String getConfiguracionCompra(String clave)throws Exception{return tx.getConfiguracionCompra(clave);}
        public Map<String,Object> obtenerSector(int id)throws Exception{return tx.obtenerSector(id);}
        public Map<String,Object> obtenerRelacionRp(int id)throws Exception{return tx.obtenerRelacionRp(id);}
        public RequerimientoCompraOrden obtenerOrden(int id)throws Exception{return tx.obtenerOrden(id);}
        public RequerimientoCompraOrdenSuministro obtenerSuministro(int id)throws Exception{return tx.obtenerSuministro(id);}
        public int insertarSuministro(RequerimientoCompraOrdenSuministro datos,String usuario)throws Exception{return tx.insertarSuministro(datos,usuario);}
        public int actualizarSuministro(RequerimientoCompraOrdenSuministro datos,String usuario)throws Exception{return tx.actualizarSuministro(datos,usuario);}
        public int guardarCalificacionProveedor(int idOrden, int version, String calificacion,
                String usuario) throws Exception {
            return tx.guardarCalificacionProveedor(idOrden, version, calificacion, usuario);
        }
        public List<RequerimientoCompraPresupuesto> listarDocumentos(int id,int tipo)throws Exception{return tx.listarDocumentos(id,tipo);}
        public List<RequerimientoCompraPresupuesto> listarOrdenesMedicas(int id)throws Exception{return tx.listarOrdenesMedicas(id);}
        public String getOfertaAplicada(int id, int prestador) throws Exception {
            return tx.getOfertaAplicada(id, prestador);
        }

        public List<RequerimientoCompraComparativa> listarComparativas(int id,int prestador)throws Exception{return tx.listarComparativas(id,prestador);}
        public List<ar.com.ospim.global.beans.Empresa> buscarEmpresa(String cuit,String sucursal)throws Exception{return tx.buscarEmpresa(cuit,sucursal);}
        public int obtenerRequerimientoOrigenOrden(int id)throws Exception{return tx.obtenerRequerimientoOrigenOrden(id);}
        public int obtenerPresupuestoOrigenOrden(int id)throws Exception{return tx.obtenerPresupuestoOrigenOrden(id);}
        public Date getFechaActual()throws Exception{return tx.getFechaActual();}
        public void insertar(RequerimientoCompraOrden orden,int presupuesto,String usuario)throws Exception{tx.insertar(orden,presupuesto,usuario);}
        public int darDeBaja(int idRequerimiento, int idOrden, int version, String usuario) throws Exception {
            return tx.darDeBaja(idRequerimiento, idOrden, version, usuario);
        }
        public int actualizar(RequerimientoCompraOrden orden,String usuario)throws Exception{return tx.actualizar(orden,usuario);}
        public Map<Integer, String> obtenerDescripcionesOrden(int idRequerimiento) throws Exception {
            return tx.obtenerDescripcionesOrden(idRequerimiento);
        }
        public int actualizarDescripcionOrden(int idOrden, int idDetalle, String descripcion,
                String usuario) throws Exception {
            return tx.actualizarDescripcionOrden(idOrden, idDetalle, descripcion, usuario);
        }
        public int completarPrecio(int orden,int detalle,BigDecimal precio)throws Exception{return tx.completarPrecio(orden,detalle,precio);}
        public int confirmarEstado(int id,int esperado,int nuevo,String usuario)throws Exception{return tx.confirmarEstado(id,esperado,nuevo,usuario);}
        public void commit()throws Exception{tx.commit();}
        public void rollback()throws Exception{tx.rollback();}
        public void cerrar(){tx.cerrar();}
    }
}
