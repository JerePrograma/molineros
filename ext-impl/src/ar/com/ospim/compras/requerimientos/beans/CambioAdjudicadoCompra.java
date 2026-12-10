package ar.com.ospim.compras.requerimientos.beans;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

/** Datos de la propuesta mostrada por ABM y de su registro histórico. */
public class CambioAdjudicadoCompra {
    private int idSolicitud;
    private int idRequerimiento;
    private int idAnterior;
    private int idNuevo;
    private int idPresupuesto;
    private int idEstado;
    private int idRp;
    private int idOrdenAnterior;
    private int idOrdenNueva;
    private String proveedorAnterior;
    private String proveedorNuevo;
    private String revision;
    private String revisionComercial;
    private String revisionResolucion;
    private String estado;
    private String consecuencia;
    private String areaPendiente;
    private String situacion;
    private String usuario;
    private String motivo;
    private String usuarioResolucion;
    private String motivoResolucion;
    private String huellaImpacto;
    private java.util.Map<String,String> condicionesAnteriores;
    private java.util.Map<String,String> condicionesNuevas;
    private BigDecimal totalAnterior;
    private BigDecimal totalNuevo;
    private Date fecha;
    private Date fechaResolucion;
    private List<RequerimientoCompraDetalle> detallesAnteriores;
    private List<RequerimientoCompraDetalle> detallesNuevos;

    public java.util.Map<String,String> getCondicionesAnteriores() { return condicionesAnteriores; }
    public void setCondicionesAnteriores(java.util.Map<String,String> valor) { condicionesAnteriores = valor; }
    public java.util.Map<String,String> getCondicionesNuevas() { return condicionesNuevas; }
    public void setCondicionesNuevas(java.util.Map<String,String> valor) { condicionesNuevas = valor; }

    private BigDecimal impuesto(java.util.Map<String,String> condiciones, String clave) {
        if (condiciones == null || condiciones.isEmpty()) return null;
        String valor = condiciones.get(clave);
        return valor == null || valor.trim().length() == 0 ? BigDecimal.ZERO : new BigDecimal(valor);
    }

    public BigDecimal getIvaAnterior() { return impuesto(condicionesAnteriores,"iva"); }
    public BigDecimal getIvaNuevo() { return impuesto(condicionesNuevas,"iva"); }
    public BigDecimal getIibbAnterior() { return impuesto(condicionesAnteriores,"iibb"); }
    public BigDecimal getIibbNuevo() { return impuesto(condicionesNuevas,"iibb"); }
    public BigDecimal getTotalDocumentalAnterior() {
        return totalAnterior == null || getIvaAnterior() == null ? null : totalAnterior.add(getIvaAnterior()).add(getIibbAnterior());
    }
    public BigDecimal getTotalDocumentalNuevo() {
        return totalNuevo == null || getIvaNuevo() == null ? null : totalNuevo.add(getIvaNuevo()).add(getIibbNuevo());
    }

    public BigDecimal getDiferencia() {
        return totalNuevo == null || totalAnterior == null ? null : totalNuevo.subtract(totalAnterior);
    }

    public int getIdSolicitud() {
        return idSolicitud;
    }

    public void setIdSolicitud(int idSolicitud) {
        this.idSolicitud = idSolicitud;
    }

    public int getIdRequerimiento() {
        return idRequerimiento;
    }

    public void setIdRequerimiento(int idRequerimiento) {
        this.idRequerimiento = idRequerimiento;
    }

    public int getIdAnterior() {
        return idAnterior;
    }

    public void setIdAnterior(int idAnterior) {
        this.idAnterior = idAnterior;
    }

    public int getIdNuevo() {
        return idNuevo;
    }

    public void setIdNuevo(int idNuevo) {
        this.idNuevo = idNuevo;
    }

    public int getIdPresupuesto() {
        return idPresupuesto;
    }

    public void setIdPresupuesto(int idPresupuesto) {
        this.idPresupuesto = idPresupuesto;
    }

    public int getIdEstado() {
        return idEstado;
    }

    public void setIdEstado(int idEstado) {
        this.idEstado = idEstado;
    }

    public int getIdRp() {
        return idRp;
    }

    public void setIdRp(int idRp) {
        this.idRp = idRp;
    }

    public int getIdOrdenAnterior() {
        return idOrdenAnterior;
    }

    public void setIdOrdenAnterior(int idOrdenAnterior) {
        this.idOrdenAnterior = idOrdenAnterior;
    }

    public int getIdOrdenNueva() {
        return idOrdenNueva;
    }

    public void setIdOrdenNueva(int idOrdenNueva) {
        this.idOrdenNueva = idOrdenNueva;
    }

    public String getProveedorAnterior() {
        return proveedorAnterior;
    }

    public void setProveedorAnterior(String proveedorAnterior) {
        this.proveedorAnterior = proveedorAnterior;
    }

    public String getProveedorNuevo() {
        return proveedorNuevo;
    }

    public void setProveedorNuevo(String proveedorNuevo) {
        this.proveedorNuevo = proveedorNuevo;
    }

    public String getRevision() {
        return revision;
    }

    public void setRevision(String revision) {
        this.revision = revision;
    }

    public String getRevisionComercial() {
        return revisionComercial;
    }

    public void setRevisionComercial(String revisionComercial) {
        this.revisionComercial = revisionComercial;
    }

    public String getRevisionResolucion() {
        return revisionResolucion;
    }

    public void setRevisionResolucion(String revisionResolucion) {
        this.revisionResolucion = revisionResolucion;
    }

    public String getEstado() {
        return estado;
    }

    public void setEstado(String estado) {
        this.estado = estado;
    }

    public String getConsecuencia() {
        return consecuencia;
    }

    public void setConsecuencia(String consecuencia) {
        this.consecuencia = consecuencia;
    }

    public String getAreaPendiente() {
        return areaPendiente;
    }

    public void setAreaPendiente(String areaPendiente) {
        this.areaPendiente = areaPendiente;
    }

    public String getSituacion() {
        return situacion;
    }

    public void setSituacion(String situacion) {
        this.situacion = situacion;
    }

    public String getUsuario() {
        return usuario;
    }

    public void setUsuario(String usuario) {
        this.usuario = usuario;
    }

    public String getMotivo() {
        return motivo;
    }

    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }

    public String getUsuarioResolucion() {
        return usuarioResolucion;
    }

    public void setUsuarioResolucion(String usuarioResolucion) {
        this.usuarioResolucion = usuarioResolucion;
    }

    public String getMotivoResolucion() {
        return motivoResolucion;
    }

    public void setMotivoResolucion(String motivoResolucion) {
        this.motivoResolucion = motivoResolucion;
    }

    public String getHuellaImpacto() {
        return huellaImpacto;
    }

    public void setHuellaImpacto(String huellaImpacto) {
        this.huellaImpacto = huellaImpacto;
    }

    public BigDecimal getTotalAnterior() {
        return totalAnterior;
    }

    public void setTotalAnterior(BigDecimal totalAnterior) {
        this.totalAnterior = totalAnterior;
    }

    public BigDecimal getTotalNuevo() {
        return totalNuevo;
    }

    public void setTotalNuevo(BigDecimal totalNuevo) {
        this.totalNuevo = totalNuevo;
    }

    public Date getFecha() {
        return fecha;
    }

    public void setFecha(Date fecha) {
        this.fecha = fecha;
    }

    public Date getFechaResolucion() {
        return fechaResolucion;
    }

    public void setFechaResolucion(Date fechaResolucion) {
        this.fechaResolucion = fechaResolucion;
    }

    public List<RequerimientoCompraDetalle> getDetallesAnteriores() {
        return detallesAnteriores;
    }

    public void setDetallesAnteriores(List<RequerimientoCompraDetalle> detallesAnteriores) {
        this.detallesAnteriores = detallesAnteriores;
    }

    public List<RequerimientoCompraDetalle> getDetallesNuevos() {
        return detallesNuevos;
    }

    public void setDetallesNuevos(List<RequerimientoCompraDetalle> detallesNuevos) {
        this.detallesNuevos = detallesNuevos;
    }
}
