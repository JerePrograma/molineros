package ar.com.ospim.compras.requerimientos.service;

import ar.com.ospim.compras.requerimientos.beans.CambioAdjudicadoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.autorizaciones.beans.Nomenclador;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraSector;
import ar.com.ospim.compras.requerimientos.beans.SectorNomencladorCompra;
import ar.com.ospim.compras.requerimientos.beans.TipoPrestacionCompra;
import java.util.List;
import java.util.Map;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.documentos.DocumentoComprasCreado;
import ar.com.ospim.compras.requerimientos.documentos.OrdenMedicaValidada;

import java.math.BigDecimal;

/**
 * Fachada estatica de persistencia para la edicion de requerimientos.
 * Las validaciones y la coordinacion documental permanecen en el Helper.
 */
public class EditarRequerimientoCompraServiceUtil {

    private static EditarRequerimientoCompraServiceImpl instance;

    private static EditarRequerimientoCompraServiceImpl getInstance() {
        if (instance == null) {
            instance = new EditarRequerimientoCompraServiceImpl();
        }

        return instance;
    }

    public static Transaccion abrirTransaccion() throws Exception {
        return new Transaccion(getInstance().abrirTransaccion());
    }

    public static int guardarRequerimientoCompra(
            RequerimientoCompra requerimiento,
            String usuario) throws Exception {

        return getInstance().guardarRequerimientoCompra(
                requerimiento,
                usuario
        );
    }

    public static boolean habilitarReintentoAvisoRechazado(int id, String version, String motivo, String usuario) throws Exception {
        return getInstance().habilitarReintentoAvisoRechazado(id, version, motivo, usuario);
    }

    public static int presupuestoReparableAdjudicadoRp(int id, int rp) throws Exception {
        return getInstance().presupuestoReparableAdjudicadoRp(id, rp);
    }

    public static int guardarObservacionInterna(
            int idRequerimientoCompra,
            String observacionInterna,
            String usuario) throws Exception {
        return getInstance().guardarObservacionInterna(
                idRequerimientoCompra, observacionInterna, usuario);
    }

    public static int corregirItem(RequerimientoCompraDetalle detalle, String usuario) throws Exception {
        return new ar.com.ospim.compras.requerimientos.helper.EditarRequerimientoCompraHelper()
                .corregirItem(detalle, usuario);
    }

    public static int guardarDetalle(
            RequerimientoCompraDetalle detalle,
            String usuario) throws Exception {

        return getInstance().guardarDetalle(
                detalle,
                usuario
        );
    }

    public static void borrarDetalle(
            int idDetalle,
            String usuario) throws Exception {

        getInstance().borrarDetalle(
                idDetalle,
                usuario
        );
    }

    public static void anularRequerimiento(
            int idRequerimientoCompra,
            String motivoBaja,
            String usuario) throws Exception {

        getInstance().anularRequerimiento(
                idRequerimientoCompra,
                motivoBaja,
                usuario
        );
    }

    public static void cambiarEstado(
            int idRequerimientoCompra,
            int idEstadoNuevo,
            String usuario) throws Exception {

        getInstance().cambiarEstado(
                idRequerimientoCompra,
                idEstadoNuevo,
                usuario
        );
    }

    public static int guardarCotizacion(
            int idRequerimientoCompra,
            Integer[] idsDetalle,
            BigDecimal[] preciosUnitarios,
            Integer[] idsDetalleEliminados,
            Integer idPrestadorAdjudicado,
            boolean surge,
            String usuario) throws Exception {

        return getInstance().guardarCotizacion(
                idRequerimientoCompra,
                idsDetalle,
                preciosUnitarios,
                idsDetalleEliminados,
                idPrestadorAdjudicado,
                surge,
                usuario
        );
    }

    public static int registrarPresupuesto(
            RequerimientoCompraPresupuesto presupuesto,
            String usuario) throws Exception {

        return getInstance().registrarPresupuesto(
                presupuesto,
                usuario
        );
    }

    public static void guardarEmpresaAdjudicada(
            int idRequerimientoCompra,
            String empresaCuit,
            String empresaSucursal,
            String usuario) throws Exception {

        getInstance().guardarEmpresaAdjudicada(
                idRequerimientoCompra, empresaCuit, empresaSucursal, usuario);
    }

    public static void guardarEmpresaAdjudicada(
            int idRequerimientoCompra,
            int idRequerimientoPresupuesto,
            String usuario) throws Exception {

        getInstance().guardarEmpresaAdjudicada(
                idRequerimientoCompra, idRequerimientoPresupuesto, usuario);
    }

    public static void completarEmpresaCotizacion(
            int idRequerimientoCompra,
            int idRequerimientoPresupuesto,
            String empresaCuit,
            String empresaSucursal,
            String usuario) throws Exception {

        getInstance().completarEmpresaCotizacion(
                idRequerimientoCompra, idRequerimientoPresupuesto,
                empresaCuit, empresaSucursal, usuario);
    }

    public static void editarEmpresaCotizacion(
            int idRequerimientoCompra,
            int idRequerimientoPresupuesto,
            String descripcionEmpresa,
            String empresaCuit,
            String empresaSucursal,
            String usuario) throws Exception {

        getInstance().editarEmpresaCotizacion(
                idRequerimientoCompra, idRequerimientoPresupuesto,
                descripcionEmpresa, empresaCuit, empresaSucursal, usuario);
    }

    public static boolean darDeBajaPresupuesto(
            int idRequerimientoPresupuesto,
            int idRequerimientoCompra,
            String usuario) throws Exception {

        return getInstance().darDeBajaPresupuesto(
                idRequerimientoPresupuesto,
                idRequerimientoCompra,
                usuario
        );
    }

    public static boolean reactivarPresupuesto(
            int idRequerimientoPresupuesto,
            int idRequerimientoCompra) throws Exception {

        return getInstance().reactivarPresupuesto(
                idRequerimientoPresupuesto,
                idRequerimientoCompra
        );
    }

    public static boolean darDeBajaCotizacionEmpresa(
            int idRequerimientoPresupuesto,
            int idRequerimientoCompra,
            String usuario) throws Exception {

        return getInstance().darDeBajaCotizacionEmpresa(
                idRequerimientoPresupuesto,
                idRequerimientoCompra,
                usuario
        );
    }

    public static boolean reactivarCotizacionEmpresa(
            int idRequerimientoPresupuesto,
            int idRequerimientoCompra) throws Exception {

        return getInstance().reactivarCotizacionEmpresa(
                idRequerimientoPresupuesto,
                idRequerimientoCompra
        );
    }

    public static int confirmarEnvioACotizar(
            int idRequerimientoCompra,
            String usuario) throws Exception {

        return getInstance().confirmarEnvioACotizar(
                idRequerimientoCompra,
                usuario
        );
    }

    public static int confirmarOrdenCompra(
            int idRequerimientoCompra,
            String usuario) throws Exception {

        return getInstance().confirmarOrdenCompra(
                idRequerimientoCompra,
                usuario
        );
    }

    /**
     * Delega sobre la misma transaccion del Impl, sin abrir conexiones
     * adicionales ni alterar commit, rollback o cierre.
     */
    public static final class Transaccion {
        public Map<String,String> revisarRectificacionRenglon(int id,String operacion,int anterior,int prestacion,int tipo,int cantidad,java.math.BigDecimal unitario,int presupuesto,String preciosEmpresa, String descripcion) throws Exception {
            return delegate.revisarRectificacionRenglon(id,operacion,anterior,prestacion,tipo,cantidad,unitario,presupuesto,preciosEmpresa,descripcion);
        }
        public Map<String,String> revisarSolicitudRenglon(int id,long solicitud) throws Exception { return delegate.revisarSolicitudRenglon(id,solicitud); }
        public long registrarRectificacionRenglon(int id,String operacion,int anterior,int prestacion,int tipo,int cantidad,java.math.BigDecimal unitario,int presupuesto,String revision,String respaldo,String motivo,String usuario,String preciosEmpresa, String descripcion) throws Exception {
            return delegate.registrarRectificacionRenglon(id,operacion,anterior,prestacion,tipo,cantidad,unitario,presupuesto,revision,respaldo,motivo,usuario,preciosEmpresa,descripcion);
        }
        public void actualizarPendienteRectificacionRenglon(int id,long solicitud,String revision,String motivo,String usuario) throws Exception {
            delegate.actualizarPendienteRectificacionRenglon(id,solicitud,revision,motivo,usuario);
        }
        public void prepararOrdenRectificacionRenglon(int id,long solicitud,int orden) throws Exception { delegate.prepararOrdenRectificacionRenglon(id,solicitud,orden); }
        public void aplicarRectificacionRenglon(int id,long solicitud,String revision,String usuario) throws Exception { delegate.aplicarRectificacionRenglon(id,solicitud,revision,usuario); }
        public void finalizarRectificacionRenglon(int id,long solicitud,String revision,int orden,String motivo,String usuario) throws Exception { delegate.finalizarRectificacionRenglon(id,solicitud,revision,orden,motivo,usuario); }
        public List<Map<String,String>> historialRectificacionRenglon(int id) throws Exception { return delegate.historialRectificacionRenglon(id); }

        public List<Map<String,String>> historialCorreccionVinculoRp(int id) throws Exception {
            return delegate.historialCorreccionVinculoRp(id);
        }

        public Map<String,String> revisarCorreccionVinculoRp(int id, int nuevo) throws Exception {
            return delegate.revisarCorreccionVinculoRp(id, nuevo);
        }

        public long corregirVinculoRp(int id, int nuevo, String revision, String motivo, String usuario) throws Exception {
            return delegate.corregirVinculoRp(id, nuevo, revision, motivo, usuario);
        }

        public long revisionSolicitudAutorizacion(int id) throws Exception {
            return delegate.revisionSolicitudAutorizacion(id);
        }

        public void actualizarSolicitudAutorizacion(int id, String origen, long operacion, String usuario) throws Exception {
            delegate.actualizarSolicitudAutorizacion(id, origen, operacion, usuario);
        }

        public String getHuellaCotizacionesEmpresa(int id) throws Exception {
            return delegate.getHuellaCotizacionesEmpresa(id);
        }

        public String getOfertaAplicada(int id, int prestador) throws Exception {
            return delegate.getOfertaAplicada(id, prestador);
        }

        public String getHuellaOferta(int id, int prestador) throws Exception {
            return delegate.getHuellaOferta(id, prestador);
        }

        public boolean tieneOfertaPendienteAdjudicacion(int id) throws Exception {
            return delegate.tieneOfertaPendienteAdjudicacion(id);
        }

        public long marcarOfertaAdjudicada(int id, int prestador, String usuario) throws Exception {
            return delegate.marcarOfertaAdjudicada(id, prestador, usuario);
        }

        public long registrarVersionOferta(int id, int prestador, String usuario) throws Exception {
            return delegate.registrarVersionOferta(id, prestador, usuario);
        }

        public List<Map<String, String>> historialCambioEmpresa(int req) throws Exception {
            return delegate.historialCambioEmpresa(req);
        }

        public List<Map<String, String>> renglonesPrecioCambioEmpresa(int req) throws Exception {
            return delegate.renglonesPrecioCambioEmpresa(req);
        }

        public Map<String, String> previsualizarCambioEmpresa(int req, int documento) throws Exception {
            return delegate.previsualizarCambioEmpresa(req, documento);
        }

        public Map<String, String> iniciarCambioEmpresa(int req, int documento, String revision, String version,
                String sha, String usuario, String motivo, Integer[] ids, java.math.BigDecimal[] unitarios) throws Exception {
            return delegate.iniciarCambioEmpresa(req, documento, revision, version, sha, usuario, motivo, ids, unitarios);
        }

        public void aplicarCambioEmpresa(int req, int solicitud, String usuario) throws Exception {
            delegate.aplicarCambioEmpresa(req, solicitud, usuario);
        }

        public void finalizarCambioEmpresa(int req, int solicitud, int ordenNueva, String usuario) throws Exception {
            delegate.finalizarCambioEmpresa(req, solicitud, ordenNueva, usuario);
        }

        public Map<String, String> leerPendienteCambioEmpresa(int req, int solicitud) throws Exception {
            return delegate.leerPendienteCambioEmpresa(req, solicitud);
        }

        public void prepararSustitucionOrdenCambioAdjudicado(int req, int orden, String usuario) throws Exception {
            delegate.prepararSustitucionOrdenCambioAdjudicado(req, orden, usuario);
        }

        public int sustituirOrdenCambioAdjudicado(int req, int anterior, int presupuesto, String usuario) throws Exception {
            return delegate.sustituirOrdenCambioAdjudicado(req, anterior, presupuesto, usuario);
        }


        private final EditarRequerimientoCompraServiceImpl.Transaccion delegate;

        Transaccion(
                EditarRequerimientoCompraServiceImpl.Transaccion delegate) {

            this.delegate = delegate;
        }

        public int guardarRequerimientoCompra(RequerimientoCompra requerimiento,
                String usuario,boolean actualizarAfiliado)throws Exception {
            return delegate.guardarRequerimientoCompra(requerimiento,usuario,actualizarAfiliado);
        }

        public void registrarReasignacionAfiliado(RequerimientoCompra anterior,
                RequerimientoCompra nuevo,String usuario)throws Exception {
            delegate.registrarReasignacionAfiliado(anterior,nuevo,usuario);
        }

        public boolean tieneAsociacionesAfiliado(int id)throws Exception {
            return delegate.tieneAsociacionesAfiliado(id);
        }

        public RequerimientoCompra getAfiliadoVigente(String cuil,int integrante)throws Exception {
            return delegate.getAfiliadoVigente(cuil,integrante);
        }

        public int guardarRequerimientoCompra(
                RequerimientoCompra requerimiento,
                String usuario) throws Exception {

            return delegate.guardarRequerimientoCompra(
                    requerimiento,
                    usuario
            );
        }

        public int guardarDetalle(
                RequerimientoCompraDetalle detalle,
                String usuario) throws Exception {

            return delegate.guardarDetalle(detalle, usuario);
        }

        public int registrarPresupuesto(
                RequerimientoCompraPresupuesto presupuesto,
                String usuario) throws Exception {

            return delegate.registrarPresupuesto(presupuesto, usuario);
        }

        public void guardarEmpresaAdjudicada(
                int idRequerimientoCompra,
                String empresaCuit,
                String empresaSucursal,
                String usuario) throws Exception {

            delegate.guardarEmpresaAdjudicada(
                    idRequerimientoCompra, empresaCuit,
                    empresaSucursal, usuario);
        }

        public void guardarEmpresaAdjudicada(
                int idRequerimientoCompra,
                int idRequerimientoPresupuesto,
                String usuario) throws Exception {

            delegate.guardarEmpresaAdjudicada(
                    idRequerimientoCompra, idRequerimientoPresupuesto, usuario);
        }

        public int registrarOrdenMedica(
                int idRequerimiento,
                OrdenMedicaValidada ordenMedica,
                DocumentoComprasCreado documento,
                String usuario) throws Exception {

            return delegate.registrarOrdenMedica(
                    idRequerimiento,
                    ordenMedica,
                    documento,
                    usuario
            );
        }

        public boolean tieneCreacionReclamoPrestacional(int idRequerimiento) throws Exception {
            return delegate.tieneCreacionReclamoPrestacional(idRequerimiento);
        }

        public boolean existeRequerimientoDuplicado(String cuilTitular, int inte,
                int idPrestacion, java.util.Date fechaOrdenMedica,
                int idRequerimientoExcluir) throws Exception {
            return delegate.existeRequerimientoDuplicado(cuilTitular, inte,
                    idPrestacion, fechaOrdenMedica, idRequerimientoExcluir);
        }

        public int persistirObservacionInterna(int id,int estado,String observacion,String usuario)throws Exception {
            return delegate.persistirObservacionInterna(id,estado,observacion,usuario);
        }
        public int reabrirCotizacionSinRp(int id, java.sql.Timestamp revision, String usuario, String motivo)
                throws Exception {
            return delegate.reabrirCotizacionSinRp(id, revision, usuario, motivo);
        }

        public int persistirEstado(int id,int anterior,int nuevo,String usuario,String motivo,boolean baja)throws Exception {
            return delegate.persistirEstado(id,anterior,nuevo,usuario,motivo,baja);
        }
        public int persistirSurge(int id,int estado,boolean surge,String usuario)throws Exception {
            return delegate.persistirSurge(id,estado,surge,usuario);
        }
        public void bloquearImpactoCambioAdjudicado(int id) throws Exception {
            delegate.bloquearImpactoCambioAdjudicado(id);
        }

        public CambioAdjudicadoCompra obtenerImpactoCambioAdjudicado(int id, int anterior) throws Exception {
            return delegate.obtenerImpactoCambioAdjudicado(id, anterior);
        }

        public void cargarCondicionesCambioAdjudicado(CambioAdjudicadoCompra cambio) throws Exception {
            delegate.cargarCondicionesCambioAdjudicado(cambio);
        }

        public List<Map<String,String>> historialOfertas(int id, long grupo) throws Exception {
            return delegate.historialOfertas(id, grupo);
        }

        public List<CambioAdjudicadoCompra> listarCambiosAdjudicado(int id) throws Exception {
            return delegate.listarCambiosAdjudicado(id);
        }

        public int registrarSolicitudCambioAdjudicado(CambioAdjudicadoCompra c, int pendiente) throws Exception {
            return delegate.registrarSolicitudCambioAdjudicado(c, pendiente);
        }

        public void registrarDetalleCambioAdjudicado(int solicitud, RequerimientoCompraDetalle anterior, RequerimientoCompraDetalle nuevo) throws Exception {
            delegate.registrarDetalleCambioAdjudicado(solicitud, anterior, nuevo);
        }

        public void finalizarCambioAdjudicado(CambioAdjudicadoCompra c) throws Exception {
            delegate.finalizarCambioAdjudicado(c);
        }

        public String impedimentoPrestacionesCambio(int id, int rp, List<RequerimientoCompraDetalle> renglones) throws Exception {
            return delegate.impedimentoPrestacionesCambio(id, rp, renglones);
        }

        public void aplicarCambioAdjudicadoRp(int id, int rp, int anterior, int nuevo, int presupuesto, List<RequerimientoCompraDetalle> renglones, String usuario) throws Exception {
            delegate.aplicarCambioAdjudicadoRp(id, rp, anterior, nuevo, presupuesto, renglones, usuario);
        }

        public boolean tieneExcepcionRubro(int id, int prestador) throws Exception {
            return delegate.tieneExcepcionRubro(id, prestador);
        }

        public List<RequerimientoCompraDetalle> listarBajasManuales(int id, int idDetalle) throws Exception {
            return delegate.listarBajasManuales(id, idDetalle);
        }

        public List<RequerimientoCompraComparativa> listarPrestadoresRectificacionCotizacion(
                int id, String enviado, String cotizado) throws Exception {
            return delegate.listarPrestadoresRectificacionCotizacion(id, enviado, cotizado);
        }

        public List<RequerimientoCompraDetalle> listarOmitidosRectificacionCotizaciones(int id, int ganador) throws Exception {
            return delegate.listarOmitidosRectificacionCotizaciones(id, ganador);
        }

        public List<RequerimientoCompraDetalle> listarOmitidosOfertados(int id, int ganador) throws Exception {
            return delegate.listarOmitidosOfertados(id, ganador);
        }

        public void registrarSustitucionDetalle(int id, int anterior, int nuevo, String motivo, String usuario, String operacion) throws Exception {
            delegate.registrarSustitucionDetalle(id, anterior, nuevo, motivo, usuario, operacion);
        }

        public Map<Integer, Boolean> listarRespaldoSustituciones(int id, int prestador) throws Exception {
            return delegate.listarRespaldoSustituciones(id, prestador);
        }

        public int persistirBajaDetalle(int id,int detalle,String usuario)throws Exception {
            return delegate.persistirBajaDetalle(id,detalle,usuario);
        }
        public java.util.List<java.util.Map<String,Object>> listarCatalogoSectores()throws Exception {
            return delegate.listarCatalogoSectores();
        }
        public java.util.Map<String,Object> obtenerSectorCatalogo(int id)throws Exception {
            return delegate.obtenerSectorCatalogo(id);
        }
        public java.util.List<java.util.Map<String,Object>> obtenerRelacionesRp(int id)throws Exception {
            return delegate.obtenerRelacionesRp(id);
        }

        public RequerimientoCompra bloquearYObtenerRequerimiento(
                int idRequerimiento) throws Exception {
            return delegate.bloquearYObtenerRequerimiento(idRequerimiento);
        }

        public List<RequerimientoCompraDetalle> getDetalles(int idRequerimiento) throws Exception {
            return delegate.getDetalles(idRequerimiento);
        }

        public List<RequerimientoCompraPresupuesto> listarOrdenesMedicas(int idRequerimiento) throws Exception {
            return delegate.listarOrdenesMedicas(idRequerimiento);
        }

        public List<RequerimientoCompraPresupuesto> listarPresupuestos(int idRequerimiento) throws Exception {
            return delegate.listarPresupuestos(idRequerimiento);
        }

        public List<TipoPrestacionCompra> listarTiposPrestacion() throws Exception {
            return delegate.listarTiposPrestacion();
        }

        public List<RequerimientoCompraSector> listarSectores() throws Exception {
            return delegate.listarSectores();
        }

        public List<SectorNomencladorCompra> listarAsociacionesNomenclador(
                int idSector) throws Exception {
            return delegate.listarAsociacionesNomenclador(idSector);
        }

        public Nomenclador obtenerNomencladorCanonico(int idPrestacion) throws Exception {
            return delegate.obtenerNomencladorCanonico(idPrestacion);
        }

        public String getConfiguracionCompra(String clave) throws Exception {
            return delegate.getConfiguracionCompra(clave);
        }

        public boolean tieneOrdenCompra(int id) throws Exception {
            return delegate.tieneOrdenCompra(id);
        }

        public java.util.List<ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa>
                listarComparativas(int id, int idPrestador) throws Exception {
            return delegate.listarComparativas(id, idPrestador);
        }

        public java.util.List<ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa>
                listarComparativasParaRecuperacion(int id) throws Exception {
            return delegate.listarComparativasParaRecuperacion(id);
        }

        public List<Integer> bloquearPrestacionesComparativaCorreccion(int id) throws Exception {
            return delegate.bloquearPrestacionesComparativaCorreccion(id);
        }
        public int actualizarReferenciaComparativaCorreccion(int id, Integer origen,
                int destino, String usuario) throws Exception {
            return delegate.actualizarReferenciaComparativaCorreccion(id, origen, destino, usuario);
        }
        public java.util.Map<String, Object> consultarPrestadorCorreccion(int id) throws Exception {
            return delegate.consultarPrestadorCorreccion(id);
        }
        public List<String> listarRubrosPrestadorCorreccion(int id) throws Exception {
            return delegate.listarRubrosPrestadorCorreccion(id);
        }

        public int corregirItem(RequerimientoCompraDetalle detalle,
                String usuario) throws Exception {
            return delegate.corregirItem(detalle, usuario);
        }

        public int guardarConceptoAutomatico(RequerimientoCompraDetalle detalle,
                String usuario) throws Exception {
            return delegate.guardarConceptoAutomatico(detalle, usuario);
        }

        public int persistirTotalDetalle(RequerimientoCompraDetalle detalle,
                String usuario) throws Exception {
            return delegate.persistirTotalDetalle(detalle, usuario);
        }

        public Map<Integer, Integer> listarDetallesOmitidosPorAdjudicacion(
                int idRequerimiento, int idPrestador) throws Exception {
            return delegate.listarDetallesOmitidosPorAdjudicacion(idRequerimiento, idPrestador);
        }

        public java.util.List<ar.com.ospim.compras.requerimientos.beans.PrestadorCotizacion>
                prestadoresRecuperacionPresupuestoRp(int id, int rp) throws Exception {
            return delegate.prestadoresRecuperacionPresupuestoRp(id, rp);
        }

        public int presupuestoCoincidenteRp(int id, int rp) throws Exception {
            return delegate.presupuestoCoincidenteRp(id, rp);
        }

        public RequerimientoCompra bloquearReparacionAdjudicadoRp(int id) throws Exception {
            return delegate.bloquearReparacionAdjudicadoRp(id);
        }

        public int repararAdjudicadoRp(int id, int rp, int presupuesto, String usuario) throws Exception {
            return delegate.repararAdjudicadoRp(id, rp, presupuesto, usuario);
        }

        public boolean tieneCantidadesAdjudicadas(int idRequerimiento) throws Exception {
            return delegate.tieneCantidadesAdjudicadas(idRequerimiento);
        }

        public int persistirDetalleAdjudicado(RequerimientoCompraDetalle detalle,
                String usuario) throws Exception {
            return delegate.persistirDetalleAdjudicado(detalle, usuario);
        }

        public int persistirImportesDetalle(RequerimientoCompraDetalle detalle,
                String usuario) throws Exception {
            return delegate.persistirImportesDetalle(detalle, usuario);
        }

        public int guardarCotizacion(int idRequerimiento, Integer[] idsDetalle,
                BigDecimal[] preciosUnitarios, Integer[] idsEliminados,
                Integer idPrestador, boolean surge, String usuario) throws Exception {
            return delegate.guardarCotizacion(idRequerimiento, idsDetalle,
                    preciosUnitarios, idsEliminados, idPrestador, surge, usuario);
        }


        public RequerimientoCompraPresupuesto bloquearDocumento(int idRequerimiento, int idDocumento) throws Exception {
            return delegate.bloquearDocumento(idRequerimiento, idDocumento);
        }
        public java.util.List<ar.com.ospim.compras.requerimientos.beans.PrestadorCotizacion> listarPrestadoresEnviados(int id,int limite)throws Exception {
            return delegate.listarPrestadoresEnviados(id,limite);
        }
        public List<RequerimientoCompraPresupuesto> listarDocumentos(int idRequerimiento, int tipoDocumento) throws Exception {
            return delegate.listarDocumentos(idRequerimiento, tipoDocumento);
        }
        public java.util.List<ar.com.ospim.global.beans.Empresa> buscarEmpresasCotizacion(String cuit, String sucursal) throws Exception {
            return delegate.buscarEmpresasCotizacion(cuit, sucursal);
        }
        public void marcarEmpresaAdjudicada(int idRequerimiento, int idPresupuesto, String usuario) throws Exception {
            delegate.marcarEmpresaAdjudicada(idRequerimiento, idPresupuesto, usuario);
        }

        public boolean expedienteEdicionPresupuestoRp(int id, int rp) throws Exception {
            return delegate.expedienteEdicionPresupuestoRp(id, rp);
        }

        public int reemplazarPdfPresupuestoRp(int rp, RequerimientoCompraPresupuesto anterior,
                RequerimientoCompraPresupuesto nuevo, String usuario) throws Exception {
            return delegate.reemplazarPdfPresupuestoRp(rp, anterior, nuevo, usuario);
        }

        public int insertarDocumento(RequerimientoCompraPresupuesto documento, String usuario) throws Exception {
            return delegate.insertarDocumento( documento, usuario);
        }
        public String bloquearEstadoPrestadorCotizacion(int idRequerimiento, int idPrestador) throws Exception {
            return delegate.bloquearEstadoPrestadorCotizacion( idRequerimiento, idPrestador);
        }
        public boolean actualizarEstadoPrestadorCotizacion(int idRequerimiento, int idPrestador, String anterior, String nuevo, String usuario) throws Exception {
            return delegate.actualizarEstadoPrestadorCotizacion( idRequerimiento, idPrestador, anterior, nuevo, usuario);
        }
        public boolean cambiarBajaDocumento(int idRequerimiento, int idDocumento, boolean reactivar, boolean limpiarAdjudicacion, String usuario) throws Exception {
            return delegate.cambiarBajaDocumento( idRequerimiento, idDocumento, reactivar, limpiarAdjudicacion, usuario);
        }
        public void bloquearClaveReceta(int idRequerimiento, java.util.Date fecha, String receta) throws Exception {
            delegate.bloquearClaveReceta(idRequerimiento, fecha, receta);
        }
        public Integer buscarRequerimientoRecetaDuplicada(int idRequerimiento, java.util.Date fecha, String receta, int estadoExcluido) throws Exception {
            return delegate.buscarRequerimientoRecetaDuplicada(idRequerimiento, fecha, receta, estadoExcluido);
        }

        public void guardarDatosComparativas(
                java.util.List<ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa> comparativas,
                java.util.List<Integer> vaciados, String usuario) throws Exception {
            delegate.guardarDatosComparativas(comparativas, vaciados, usuario);
        }

        public boolean actualizarEmpresaDocumento(int idRequerimiento, int idDocumento,
                String nombre, String cuit, String sucursal, String usuario) throws Exception {
            return delegate.actualizarEmpresaDocumento(idRequerimiento, idDocumento, nombre, cuit, sucursal, usuario);
        }

        public String getHuellaPreparacionAutorizacion(int id) throws Exception {
            return delegate.getHuellaPreparacionAutorizacion(id);
        }

        public int insertarReservaCorreoAutorizacion(int id, String token,
                String usuario) throws Exception {
            return delegate.insertarReservaCorreoAutorizacion(id, token, usuario);
        }

        public int insertarReservaCorreoAutorizacion(int id, String token,
                String usuario, String destinatarios) throws Exception {
            return delegate.insertarReservaCorreoAutorizacion(id, token, usuario, destinatarios);
        }

        public java.util.Map<String,Object> obtenerReservaCorreoAutorizacion(int id)
                throws Exception {
            return delegate.obtenerReservaCorreoAutorizacion(id);
        }

        public int finalizarCorreoAutorizacion(int id, String token, String estado)
                throws Exception {
            return delegate.finalizarCorreoAutorizacion(id, token, estado);
        }

        public int finalizarCorreoAutorizacion(int id, String token,
                String estado, String resultado) throws Exception {
            return delegate.finalizarCorreoAutorizacion(id, token, estado, resultado);
        }

        public void commit() throws Exception {
            delegate.commit();
        }

        public void rollback() throws Exception {
            delegate.rollback();
        }

        public void cerrar() {
            delegate.cerrar();
        }
    }

    private EditarRequerimientoCompraServiceUtil() {
    }
}
