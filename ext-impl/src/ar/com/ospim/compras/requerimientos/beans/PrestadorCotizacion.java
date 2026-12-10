package ar.com.ospim.compras.requerimientos.beans;

import ar.com.ospim.compras.WebKeysCompras;

import java.util.Locale;

public class PrestadorCotizacion {

    private java.util.Date bajaFecha;
    private Boolean solicitarCotizacion;
    private int idPrestador;
    private String descripcion;
    private String cuit;
    private String email;
    private int idTipoPrestador;
    private String tipoPrestador;
    private String estadoEnvio;
    private String emailDestino;
    private String sucursal;
    private boolean incorporacionManual;
    private String situacionRubro;
    private java.util.Date fechaExcepcionRubro;
    private String usuarioExcepcionRubro;
    private String motivoExcepcionRubro;

    public String getSituacionRubro() { return situacionRubro; }
    public void setSituacionRubro(String valor) { situacionRubro = valor; }
    public java.util.Date getFechaExcepcionRubro() { return fechaExcepcionRubro; }
    public void setFechaExcepcionRubro(java.util.Date valor) { fechaExcepcionRubro = valor; }
    public String getUsuarioExcepcionRubro() { return usuarioExcepcionRubro; }
    public void setUsuarioExcepcionRubro(String valor) { usuarioExcepcionRubro = valor; }
    public String getMotivoExcepcionRubro() { return motivoExcepcionRubro; }
    public void setMotivoExcepcionRubro(String valor) { motivoExcepcionRubro = valor; }

    public boolean isIncorporacionManual() {
        return incorporacionManual;
    }

    public void setIncorporacionManual(boolean valor) {
        incorporacionManual = valor;
    }

    public static final String INCORPORADO = "INCORPORADO";

    public String getSucursal() {
        return sucursal;
    }

    public void setSucursal(String valor) {
        sucursal = valor;
    }

    public boolean admitePresupuesto(String enviado, String cotizado) {
        return INCORPORADO.equals(estadoEnvio) || enviado.equals(estadoEnvio) || cotizado.equals(estadoEnvio);
    }

    public java.util.Date getBajaFecha() { return bajaFecha; }
    public void setBajaFecha(java.util.Date fecha) { bajaFecha = fecha; }
    public Boolean getSolicitarCotizacion() { return solicitarCotizacion; }
    public void setSolicitarCotizacion(Boolean valor) { solicitarCotizacion = valor; }

    public int getIdPrestador() {
        return idPrestador;
    }

    public void setIdPrestador(int idPrestador) {
        this.idPrestador = idPrestador;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public String getDescripcionVisible() {
        String value = getDescripcion();

        return value != null
                ? value.toUpperCase(Locale.ROOT)
                : "";
    }

    public String getRazonSocialVisible() {
        return getDescripcionVisible();
    }

    public String getEtiquetaVisible() {
        if (WebKeysCompras.isEmpty(descripcion)) {
            return getCuitVisible();
        }

        if (WebKeysCompras.isEmpty(cuit)) {
            return getDescripcionVisible();
        }

        return getDescripcionVisible() + " - " + getCuitVisible();
    }

    public void setDescripcion(String descripcion) {
        this.descripcion =
                WebKeysCompras.trimToNull(descripcion);
    }

    public String getCuit() {
        return cuit;
    }

    public String getCuitVisible() {
        return cuit != null ? cuit : "";
    }

    public void setCuit(String cuit) {
        this.cuit =
                WebKeysCompras.trimToNull(cuit);
    }

    public String getEmail() {
        return email;
    }

    public String getEmailVisible() {
        return email != null ? email : "";
    }

    public void setEmail(String email) {
        this.email =
                WebKeysCompras.trimToNull(email);
    }

    public int getIdTipoPrestador() {
        return idTipoPrestador;
    }

    public void setIdTipoPrestador(
            int idTipoPrestador) {

        this.idTipoPrestador =
                idTipoPrestador;
    }

    public String getTipoPrestador() {
        return tipoPrestador;
    }

    public String getTipoPrestadorVisible() {
        return tipoPrestador != null
                ? tipoPrestador
                : "";
    }

    public void setTipoPrestador(
            String tipoPrestador) {

        this.tipoPrestador =
                WebKeysCompras.trimToNull(
                        tipoPrestador
                );
    }

    public String getEstadoEnvio() {
        return estadoEnvio;
    }

    public String getEstadoEnvioVisible() {
        if (INCORPORADO.equals(estadoEnvio)) return "Incorporado sin correo";
        if (incorporacionManual) return "Cotizado por otro medio";
        return estadoEnvio != null
                ? estadoEnvio
                : "";
    }

    public void setEstadoEnvio(
            String estadoEnvio) {

        this.estadoEnvio =
                WebKeysCompras.trimToNull(
                        estadoEnvio
                );
    }

    public String getEmailDestino() {
        return emailDestino;
    }

    public String getEmailDestinoVisible() {
        return emailDestino != null
                ? emailDestino
                : "";
    }

    public void setEmailDestino(
            String emailDestino) {

        this.emailDestino =
                WebKeysCompras.trimToNull(
                        emailDestino
                );
    }
}
