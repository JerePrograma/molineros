package ar.com.ospim.compras.requerimientos.beans;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Seguimiento de Indicom y documentos contables consultados para la OC. */
public class RequerimientoCompraOrdenSeguimiento {

    private final List<ComprobanteOrden> comprobantes = new ArrayList<ComprobanteOrden>();
    private boolean consultaContableDisponible;
    private Boolean rpCerradoAutorizado;

    /** Null cuando no se pudo verificar el vinculo o el estado vigente del RP. */
    public Boolean getRpCerradoAutorizado() { return rpCerradoAutorizado; }
    public void setRpCerradoAutorizado(Boolean valor) { rpCerradoAutorizado = valor; }

    public List<ComprobanteOrden> getComprobantes() { return comprobantes; }
    public boolean isConsultaContableDisponible() { return consultaContableDisponible; }
    public void setConsultaContableDisponible(boolean disponible) { consultaContableDisponible = disponible; }

    public String getLiquidacionesVisibles() {
        return referenciasContablesVisibles(false);
    }

    public String getOrdenesPagoVisibles() {
        return referenciasContablesVisibles(true);
    }

    private String referenciasContablesVisibles(boolean mostrarOrdenesPago) {
        Set<Integer> ids = new LinkedHashSet<Integer>();
        for (ComprobanteOrden doc : comprobantes) {
            int id = mostrarOrdenesPago ? doc.getIdOrdenPago() : doc.getIdLiquidacion();
            if (id > 0) ids.add(Integer.valueOf(id));
        }
        StringBuilder resultado = new StringBuilder();
        for (Integer id : ids) {
            if (resultado.length() > 0) resultado.append(", ");
            resultado.append(id);
        }
        return resultado.toString();
    }

    /** Una factura del RP o una liquidacion con referencia expresa a esta OC. */
    public static class ComprobanteOrden {
        private final String factura;
        private final Date[] fechasFactura;
        private final int idLiquidacion;
        private final int estadoLiquidacion;
        private final int idOrdenPago;
        private final String origen;
        private final BigDecimal importeComprobante;
        private final BigDecimal importePagado;
        private final Date fechaTransferencia;

        public ComprobanteOrden(String factura, Date fechaFactura, int idLiquidacion,
                int estadoLiquidacion, int idOrdenPago, String origen) {
            this(factura, fechaFactura, idLiquidacion, estadoLiquidacion, idOrdenPago, origen, null, null, null);
        }

        public ComprobanteOrden(String factura, Date fechaFactura, int idLiquidacion,
                int estadoLiquidacion, int idOrdenPago, String origen, BigDecimal importeComprobante,
                BigDecimal importePagado, Date fechaTransferencia) {
            this(factura, idLiquidacion, estadoLiquidacion, idOrdenPago, origen, importeComprobante,
                    importePagado, fechaTransferencia, fechaFactura == null ? new Date[0] : new Date[] {fechaFactura});
        }

        public ComprobanteOrden(String factura, int idLiquidacion, int estadoLiquidacion, int idOrdenPago,
                String origen, BigDecimal importeComprobante, BigDecimal importePagado, Date fechaTransferencia,
                Date[] fechasFactura) {
            this.factura = factura;
            this.fechasFactura = fechasFactura == null ? new Date[0] : fechasFactura.clone();
            this.idLiquidacion = idLiquidacion;
            this.estadoLiquidacion = estadoLiquidacion;
            this.idOrdenPago = idOrdenPago;
            this.origen = origen;
            this.importeComprobante = importeComprobante;
            this.importePagado = importePagado;
            this.fechaTransferencia = fechaTransferencia;
        }
        public String getFactura() { return factura; }
        public Date getFechaFactura() { return fechasFactura.length == 1 ? fechasFactura[0] : null; }
        public Date[] getFechasFactura() { return fechasFactura.clone(); }
        public int getIdLiquidacion() { return idLiquidacion; }
        public int getEstadoLiquidacion() { return estadoLiquidacion; }
        public int getIdOrdenPago() { return idOrdenPago; }
        public String getOrigen() { return origen; }
        public BigDecimal getImporteComprobante() { return importeComprobante; }
        public BigDecimal getImportePagado() { return importePagado; }
        public Date getFechaTransferencia() { return fechaTransferencia; }
    }

    private int idOrdenCompra;
    private String calificacionProveedor;
    private String observacionesProveedor;
    private String facturaIngresada;
    private String numeroFactura;
    private Date fechaFactura;
    private String estadoLiquidacion;
    private boolean liquidacionAuditada;
    private String estadoPago;
    private Integer idLiquidacion;
    private Integer idOrdenPago;
    private int versionEdicion;
    private Date altaFecha;
    private String altaUsr;
    private Date modiFecha;
    private String modiUsr;

    public int getIdOrdenCompra() { return idOrdenCompra; }
    public void setIdOrdenCompra(int idOrdenCompra) { this.idOrdenCompra = idOrdenCompra; }
    public String getCalificacionProveedor() { return calificacionProveedor; }
    public void setCalificacionProveedor(String calificacionProveedor) { this.calificacionProveedor = calificacionProveedor; }
    public String getObservacionesProveedor() { return observacionesProveedor; }
    public void setObservacionesProveedor(String observacionesProveedor) { this.observacionesProveedor = observacionesProveedor; }
    public String getFacturaIngresada() { return facturaIngresada; }
    public void setFacturaIngresada(String facturaIngresada) { this.facturaIngresada = facturaIngresada; }
    public String getNumeroFactura() { return numeroFactura; }
    public void setNumeroFactura(String numeroFactura) { this.numeroFactura = numeroFactura; }
    public Date getFechaFactura() { return fechaFactura; }
    public void setFechaFactura(Date fechaFactura) { this.fechaFactura = fechaFactura; }
    public String getEstadoLiquidacion() { return estadoLiquidacion; }
    public void setEstadoLiquidacion(String estadoLiquidacion) { this.estadoLiquidacion = estadoLiquidacion; }
    public boolean isLiquidacionAuditada() { return liquidacionAuditada; }
    public void setLiquidacionAuditada(boolean liquidacionAuditada) { this.liquidacionAuditada = liquidacionAuditada; }
    public String getEstadoPago() { return estadoPago; }
    public void setEstadoPago(String estadoPago) { this.estadoPago = estadoPago; }
    public Integer getIdLiquidacion() { return idLiquidacion; }
    public void setIdLiquidacion(Integer idLiquidacion) { this.idLiquidacion = idLiquidacion; }
    public Integer getIdOrdenPago() { return idOrdenPago; }
    public void setIdOrdenPago(Integer idOrdenPago) { this.idOrdenPago = idOrdenPago; }
    public int getVersionEdicion() { return versionEdicion; }
    public void setVersionEdicion(int versionEdicion) { this.versionEdicion = versionEdicion; }
    public Date getAltaFecha() { return altaFecha; }
    public void setAltaFecha(Date altaFecha) { this.altaFecha = altaFecha; }
    public String getAltaUsr() { return altaUsr; }
    public void setAltaUsr(String altaUsr) { this.altaUsr = altaUsr; }
    public Date getModiFecha() { return modiFecha; }
    public void setModiFecha(Date modiFecha) { this.modiFecha = modiFecha; }
    public String getModiUsr() { return modiUsr; }
    public void setModiUsr(String modiUsr) { this.modiUsr = modiUsr; }
}
