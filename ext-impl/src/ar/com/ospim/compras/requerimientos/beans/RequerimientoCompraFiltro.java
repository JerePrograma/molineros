package ar.com.ospim.compras.requerimientos.beans;

import ar.com.ospim.compras.WebKeysCompras;

import java.io.Serializable;
import java.util.Date;

public class RequerimientoCompraFiltro implements Serializable {

    private static final long serialVersionUID = 1L;

    private Integer idRequerimientoCompra;
    private Integer idReclamoPrestacional;
    private boolean ordenarPorRp;
    private Integer idEstado;
    private Integer idSector;
    private String afiliadoCuilTitular;
    private Integer afiliadoInt;
    private String idTercerizadora;
    private Boolean recupero;
    private Boolean surge;
    private String texto;
    private String afiliadoTipoDoc;
    private String afiliadoNroDoc;
    private String afiliadoApellido;
    private String afiliadoNombre;
    private Integer afiliadoIdSeccional;
    private Date fechaAltaDesde;
    private Date fechaAltaHasta;

    public Integer getIdRequerimientoCompra() {
        return idRequerimientoCompra;
    }

    public String getIdRequerimientoCompraString() {
        return idRequerimientoCompra != null
                && idRequerimientoCompra.intValue() > 0
                ? String.valueOf(idRequerimientoCompra)
                : "";
    }

    public void setIdRequerimientoCompra(Integer idRequerimientoCompra) {
        this.idRequerimientoCompra = idRequerimientoCompra;
    }

    public Integer getIdReclamoPrestacional() {
        return idReclamoPrestacional;
    }

    public void setIdReclamoPrestacional(Integer idReclamoPrestacional) {
        this.idReclamoPrestacional = idReclamoPrestacional;
    }

    public boolean isOrdenarPorRp() {
        return ordenarPorRp;
    }

    public void setOrdenarPorRp(boolean ordenarPorRp) {
        this.ordenarPorRp = ordenarPorRp;
    }

    public Integer getIdEstado() {
        return idEstado;
    }

    public Integer getEstado() {
        return idEstado;
    }

    public String getIdEstadoString() {
        return idEstado != null && idEstado.intValue() > 0
                ? String.valueOf(idEstado) : "";
    }

    public void setIdEstado(Integer idEstado) {
        this.idEstado = idEstado;
    }

    public void setEstado(Integer estado) {
        this.idEstado = estado;
    }

    public Integer getIdSector() {
        return idSector;
    }

    public Integer getSectorId() {
        return idSector;
    }

    public String getIdSectorString() {
        return idSector != null && idSector.intValue() > 0
                ? String.valueOf(idSector) : "";
    }

    public void setIdSector(Integer idSector) {
        this.idSector = idSector;
    }

    public void setSectorId(Integer sectorId) {
        this.idSector = sectorId;
    }

    public String getAfiliadoCuilTitular() {
        return afiliadoCuilTitular;
    }

    public void setAfiliadoCuilTitular(String afiliadoCuilTitular) {
        this.afiliadoCuilTitular =
                WebKeysCompras.trimToNull(afiliadoCuilTitular);
    }

    public Integer getAfiliadoInt() {
        return afiliadoInt;
    }

    public String getAfiliadoIntString() {
        return afiliadoInt != null && afiliadoInt.intValue() >= 0
                ? String.valueOf(afiliadoInt) : "";
    }

    public void setAfiliadoInt(Integer afiliadoInt) {
        this.afiliadoInt = afiliadoInt;
    }

    public String getIdTercerizadora() {
        return idTercerizadora;
    }

    public void setIdTercerizadora(String idTercerizadora) {
        this.idTercerizadora =
                WebKeysCompras.trimToNull(idTercerizadora);
    }

    public Boolean getRecupero() {
        return recupero;
    }

    public String getRecuperoString() {
        return recupero != null ? recupero.toString() : "";
    }

    public void setRecupero(Boolean recupero) {
        this.recupero = recupero;
    }

    public Boolean getSurge() {
        return surge;
    }

    public String getSurgeString() {
        return surge != null ? surge.toString() : "";
    }

    public void setSurge(Boolean surge) {
        this.surge = surge;
    }

    public String getTexto() {
        return texto;
    }

    public void setTexto(String texto) {
        this.texto = WebKeysCompras.trimToNull(texto);
    }

    public Date getFechaAltaDesde() {
        return fechaAltaDesde;
    }

    public void setFechaAltaDesde(Date fechaAltaDesde) {
        this.fechaAltaDesde = fechaAltaDesde;
    }

    public Date getFechaAltaHasta() {
        return fechaAltaHasta;
    }

    public void setFechaAltaHasta(Date fechaAltaHasta) {
        this.fechaAltaHasta = fechaAltaHasta;
    }

    public boolean tieneFiltros() {
        return idRequerimientoCompra != null
                || idReclamoPrestacional != null
                || idEstado != null
                || idSector != null
                || !WebKeysCompras.isEmpty(afiliadoCuilTitular)
                || afiliadoInt != null
                || !WebKeysCompras.isEmpty(idTercerizadora)
                || recupero != null
                || surge != null
                || fechaAltaDesde != null
                || fechaAltaHasta != null
                || !WebKeysCompras.isEmpty(texto);
    }

    public String getAfiliadoTipoDoc() {
        return afiliadoTipoDoc;
    }

    public void setAfiliadoTipoDoc(String afiliadoTipoDoc) {
        this.afiliadoTipoDoc =
                WebKeysCompras.trimToNull(afiliadoTipoDoc);
    }

    public String getAfiliadoNroDoc() {
        return afiliadoNroDoc;
    }

    public void setAfiliadoNroDoc(String afiliadoNroDoc) {
        this.afiliadoNroDoc =
                WebKeysCompras.trimToNull(afiliadoNroDoc);
    }

    public String getAfiliadoApellido() {
        return afiliadoApellido;
    }

    public void setAfiliadoApellido(String afiliadoApellido) {
        this.afiliadoApellido =
                WebKeysCompras.trimToNull(afiliadoApellido);
    }

    public String getAfiliadoNombre() {
        return afiliadoNombre;
    }

    public void setAfiliadoNombre(String afiliadoNombre) {
        this.afiliadoNombre =
                WebKeysCompras.trimToNull(afiliadoNombre);
    }

    public Integer getAfiliadoIdSeccional() {
        return afiliadoIdSeccional;
    }

    public void setAfiliadoIdSeccional(Integer afiliadoIdSeccional) {
        this.afiliadoIdSeccional = afiliadoIdSeccional;
    }
}
