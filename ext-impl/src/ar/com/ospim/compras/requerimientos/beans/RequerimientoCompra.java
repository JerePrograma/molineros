package ar.com.ospim.compras.requerimientos.beans;

import ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper;

import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.util.DateUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class RequerimientoCompra {

    private Integer id;
    private Integer idOrdenCompra;
    private int totalRegistros;

    private Date altaFecha;
    private String altaUsr;
    private Date modiFecha;
    private String modiUsr;
    private Date bajaFecha;
    private String bajaUsr;
    private String motivoBaja;

    private String afiliadoCuilTitular;
    private Integer afiliadoInt;
    private Integer afiliadoIdOspim;
    private Integer afiliadoIdSeccional;
    private String afiliadoSeccionalDescripcion;

    private Integer idSector;
    private String sectorDescripcion;
    private Boolean requiereAfiliado;

    private Integer cargoOspim;
    private Integer cargoTercerizadora;
    private String idTercerizadora;

    private Boolean recupero;
    private Boolean surge;
    private Boolean legales;
    private String observaciones;
    private String observacionInterna;

    private boolean empresaReabiertaPorOrden;
    private Integer idEstado;
    private String estadoDescripcion;

    private List<RequerimientoCompraDetalle> detalles;

    private String afiliadoNombre;
    private String afiliadoApellido;
    private String afiliadoNombreApellido;
    private String afiliadoDocumentoTipo;
    private String afiliadoDocumentoNro;
    private String afiliadoDocumento;
    private String afiliadoDireccion;
    private String afiliadoLocalidad;
    private String afiliadoProvincia;
    private String afiliadoCelular;
    private String afiliadoTelefono;
    private String afiliadoEmail;

    public RequerimientoCompra() {
        this(true);
    }

    /** El mapeo JDBC no consulta configuracion ni abre otra conexion. */
    public static RequerimientoCompra paraMapeo() {
        return new RequerimientoCompra(false);
    }

    private RequerimientoCompra(boolean aplicarEstadoInicial) {
        if (aplicarEstadoInicial) {
            this.idEstado = Integer.valueOf(ConfiguracionComprasHelper.getEstadoPendiente());
        }
        this.requiereAfiliado = Boolean.FALSE;
        this.cargoOspim = Integer.valueOf(0);
        this.cargoTercerizadora = Integer.valueOf(0);
        this.recupero = Boolean.FALSE;
        this.surge = Boolean.FALSE;
        this.legales = Boolean.FALSE;
        this.detalles = new ArrayList<RequerimientoCompraDetalle>();
    }

    public RequerimientoCompra(Integer id) {
        this();
        this.id = id;
    }

    public int getTotalRegistros() {
        return totalRegistros;
    }

    public void setTotalRegistros(int totalRegistros) {
        this.totalRegistros = totalRegistros;
    }

    public Integer getId() {
        return id;
    }

    public int getIdRequerimientoCompra() {
        return id != null ? id.intValue() : 0;
    }

    public String getIdString() {
        return id != null && id.intValue() > 0 ? String.valueOf(id) : "";
    }

    public String getIdRequerimientoCompraString() {
        return getIdString();
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public void setIdRequerimientoCompra(int idRequerimientoCompra) {
        this.id = idRequerimientoCompra > 0 ? Integer.valueOf(idRequerimientoCompra) : null;
    }

    public Integer getIdOrdenCompra() {
        return idOrdenCompra;
    }

    public void setIdOrdenCompra(Integer idOrdenCompra) {
        this.idOrdenCompra = idOrdenCompra;
    }

    public Date getAltaFecha() {
        return altaFecha;
    }

    public Date getFechaAlta() {
        return altaFecha;
    }

    public String getAltaFechaAsString() {
        return altaFecha != null ? DateUtils.format(altaFecha, DateUtils.SHORT) : "";
    }

    public String getFechaAltaAsString() {
        return getAltaFechaAsString();
    }

    public void setAltaFecha(Date altaFecha) {
        this.altaFecha = altaFecha;
    }

    public void setFechaAlta(Date fechaAlta) {
        this.altaFecha = fechaAlta;
    }

    public String getAltaUsr() {
        return altaUsr;
    }

    public void setAltaUsr(String altaUsr) {
        this.altaUsr = WebKeysCompras.trimToNull(altaUsr);
    }

    public Date getModiFecha() {
        return modiFecha;
    }

    public Date getFechaModi() {
        return modiFecha;
    }

    public String getModiFechaAsString() {
        return modiFecha != null ? DateUtils.format(modiFecha, DateUtils.SHORT) : "";
    }

    public void setModiFecha(Date modiFecha) {
        this.modiFecha = modiFecha;
    }

    public void setFechaModi(Date fechaModi) {
        this.modiFecha = fechaModi;
    }

    public String getModiUsr() {
        return modiUsr;
    }

    public void setModiUsr(String modiUsr) {
        this.modiUsr = WebKeysCompras.trimToNull(modiUsr);
    }

    public Date getBajaFecha() {
        return bajaFecha;
    }

    public String getBajaFechaAsString() {
        return bajaFecha != null ? DateUtils.format(bajaFecha, DateUtils.SHORT) : "";
    }

    public void setBajaFecha(Date bajaFecha) {
        this.bajaFecha = bajaFecha;
    }

    public String getBajaUsr() {
        return bajaUsr;
    }

    public void setBajaUsr(String bajaUsr) {
        this.bajaUsr = WebKeysCompras.trimToNull(bajaUsr);
    }

    public String getMotivoBaja() {
        return motivoBaja;
    }

    public String getMotivoBajaVisible() {
        return motivoBaja != null ? motivoBaja : "";
    }

    public void setMotivoBaja(String motivoBaja) {
        this.motivoBaja = WebKeysCompras.trimToNull(motivoBaja);
    }

    public String getAfiliadoCuilTitular() {
        return afiliadoCuilTitular;
    }

    public String getAfiliadoCuilTitularVisible() {
        return afiliadoCuilTitular != null ? afiliadoCuilTitular : "";
    }

    public void setAfiliadoCuilTitular(String afiliadoCuilTitular) {
        this.afiliadoCuilTitular = WebKeysCompras.trimToNull(afiliadoCuilTitular);
    }

    public Integer getAfiliadoInt() {
        return afiliadoInt;
    }

    public String getAfiliadoIntString() {
        return afiliadoInt != null ? String.valueOf(afiliadoInt) : "";
    }

    public void setAfiliadoInt(Integer afiliadoInt) {
        this.afiliadoInt = afiliadoInt;
    }

    public Integer getAfiliadoIdOspim() {
        return afiliadoIdOspim;
    }

    public String getAfiliadoIdOspimString() {
        return afiliadoIdOspim != null
                ? String.valueOf(afiliadoIdOspim)
                : "";
    }

    public void setAfiliadoIdOspim(Integer afiliadoIdOspim) {
        this.afiliadoIdOspim = afiliadoIdOspim;
    }

    public void setAfiliadoIdOspim(int afiliadoIdOspim) {
        this.afiliadoIdOspim = afiliadoIdOspim > 0
                ? Integer.valueOf(afiliadoIdOspim)
                : null;
    }

    public Integer getAfiliadoIdSeccional() {
        return afiliadoIdSeccional;
    }

    public void setAfiliadoIdSeccional(Integer afiliadoIdSeccional) {
        this.afiliadoIdSeccional = afiliadoIdSeccional;
    }

    public String getAfiliadoSeccionalDescripcion() {
        return afiliadoSeccionalDescripcion;
    }

    public void setAfiliadoSeccionalDescripcion(String afiliadoSeccionalDescripcion) {
        this.afiliadoSeccionalDescripcion = afiliadoSeccionalDescripcion;
    }

    public boolean tieneAfiliadoInformado() {
        return !WebKeysCompras.isEmpty(afiliadoCuilTitular) && afiliadoInt != null;
    }

    public Integer getIdSector() {
        return idSector;
    }

    public Integer getSectorId() {
        return idSector;
    }

    public String getIdSectorString() {
        return idSector != null && idSector.intValue() > 0 ? String.valueOf(idSector) : "";
    }

    public void setIdSector(Integer idSector) {
        this.idSector = idSector;
    }

    public void setSectorId(Integer sectorId) {
        this.idSector = sectorId;
    }

    public String getSectorDescripcion() {
        return sectorDescripcion;
    }

    public String getSectorDescripcionVisible() {
        return WebKeysCompras.getSectorDescripcionVisible(
                sectorDescripcion
        );
    }

    public void setSectorDescripcion(String sectorDescripcion) {
        this.sectorDescripcion = WebKeysCompras.trimToNull(sectorDescripcion);
    }

    public Boolean getRequiereAfiliado() {
        return requiereAfiliado;
    }

    public boolean isRequiereAfiliado() {
        return Boolean.TRUE.equals(requiereAfiliado);
    }

    public String getRequiereAfiliadoDescripcion() {
        return WebKeysCompras.getBooleanDescripcion(requiereAfiliado);
    }

    public void setRequiereAfiliado(Boolean requiereAfiliado) {
        this.requiereAfiliado = requiereAfiliado != null ? requiereAfiliado : Boolean.FALSE;
    }

    public void setRequiereAfiliado(boolean requiereAfiliado) {
        this.requiereAfiliado = Boolean.valueOf(requiereAfiliado);
    }

    public Integer getCargoOspim() {
        return cargoOspim;
    }

    public String getCargoOspimString() {
        return cargoOspim != null ? String.valueOf(cargoOspim) : "0";
    }

    public void setCargoOspim(Integer cargoOspim) {
        this.cargoOspim = cargoOspim != null ? cargoOspim : Integer.valueOf(0);
    }

    public Integer getCargoTercerizadora() {
        return cargoTercerizadora;
    }

    public String getCargoTercerizadoraString() {
        return cargoTercerizadora != null ? String.valueOf(cargoTercerizadora) : "0";
    }

    public void setCargoTercerizadora(Integer cargoTercerizadora) {
        this.cargoTercerizadora = cargoTercerizadora != null ? cargoTercerizadora : Integer.valueOf(0);
    }

    public String getIdTercerizadora() {
        return idTercerizadora;
    }

    public void setIdTercerizadora(String idTercerizadora) {
        this.idTercerizadora = WebKeysCompras.trimToNull(idTercerizadora);
    }

    public Boolean getRecupero() {
        return recupero;
    }

    public boolean isRecupero() {
        return Boolean.TRUE.equals(recupero);
    }

    public String getRecuperoDescripcion() {
        return WebKeysCompras.getBooleanDescripcion(recupero);
    }

    public void setRecupero(Boolean recupero) {
        this.recupero = recupero != null ? recupero : Boolean.FALSE;
    }

    public void setRecupero(boolean recupero) {
        this.recupero = Boolean.valueOf(recupero);
    }

    public Boolean getSurge() {
        return surge;
    }

    public boolean isSurge() {
        return Boolean.TRUE.equals(surge);
    }

    public String getSurgeDescripcion() {
        return isSurge() ? "SI" : "NO";
    }

    public void setSurge(Boolean surge) {
        this.surge = surge != null ? surge : Boolean.FALSE;
    }

    public void setSurge(boolean surge) {
        this.surge = Boolean.valueOf(surge);
    }

    public Boolean getLegales() {
        return legales;
    }

    public boolean isLegales() {
        return Boolean.TRUE.equals(legales);
    }

    public String getLegalesDescripcion() {
        return isLegales() ? "Sí" : "No";
    }

    public void setLegales(Boolean legales) {
        this.legales = Boolean.valueOf(Boolean.TRUE.equals(legales));
    }

    public void setLegales(boolean legales) {
        this.legales = Boolean.valueOf(legales);
    }

    public String getObservaciones() {
        return observaciones;
    }

    public String getObservacionesVisible() {
        return observaciones != null ? observaciones : "";
    }

    public void setObservaciones(String observaciones) {
        this.observaciones = WebKeysCompras.trimToNull(observaciones);
    }

    public String getObservacionInterna() {
        return observacionInterna;
    }

    public String getObservacionInternaVisible() {
        return observacionInterna != null ? observacionInterna : "";
    }

    public void setObservacionInterna(String observacionInterna) {
        this.observacionInterna = WebKeysCompras.trimToNull(observacionInterna);
    }

    public Integer getIdEstado() {
        return idEstado;
    }

    public int getEstado() {
        return idEstado != null ? idEstado.intValue() : 0;
    }

    public void setIdEstado(Integer idEstado) {
        this.idEstado = idEstado;
    }

    public void setIdEstado(int idEstado) {
        this.idEstado = Integer.valueOf(idEstado);
    }

    public void setEstado(int estado) {
        this.idEstado = Integer.valueOf(estado);
    }

    public String getEstadoDescripcion() {
        String descripcionCentralizada =
                WebKeysCompras.getEstadoDescripcion(getEstado());

        return !WebKeysCompras.isEmpty(descripcionCentralizada)
                ? descripcionCentralizada
                : estadoDescripcion;
    }

    public String getEstadoDescripcionVisible() {
        String value = getEstadoDescripcion();
        return value != null ? value : "";
    }

    public void setEstadoDescripcion(String estadoDescripcion) {
        this.estadoDescripcion = WebKeysCompras.trimToNull(estadoDescripcion);
    }

    public List<RequerimientoCompraDetalle> getDetalles() {
        return detalles;
    }

    public void setDetalles(List<RequerimientoCompraDetalle> detalles) {
        this.detalles = detalles != null ? detalles : new ArrayList<RequerimientoCompraDetalle>();
    }

    public List<RequerimientoCompraDetalle> getItems() {
        return detalles;
    }

    public void setItems(List<RequerimientoCompraDetalle> items) {
        setDetalles(items);
    }

    public boolean tieneDetalles() {
        return detalles != null && !detalles.isEmpty();
    }

    public BigDecimal getTotalEstimado() {
        BigDecimal total = BigDecimal.ZERO;

        if (detalles == null) {
            return total;
        }

        for (int i = 0; i < detalles.size(); i++) {
            RequerimientoCompraDetalle detalle = detalles.get(i);

            if (detalle != null && detalle.getPrecioTotalEstimado() != null) {
                total = total.add(detalle.getPrecioTotalEstimado());
            }
        }

        return total;
    }

    public String getTotalEstimadoString() {
        BigDecimal total = getTotalEstimado();
        return WebKeysCompras.formatearImporte(total);
    }

    /*
     * Obtiene el único prestador adjudicado cuando todos los detalles que
     * informan prestador coinciden. Si existen IDs distintos devuelve null;
     * use tienePrestadoresAdjudicadosMixtos() para distinguir mezcla de falta
     * de adjudicación.
     */
    public Integer getIdPrestadorAdjudicado() {
        Integer prestador = null;

        if (detalles == null) {
            return null;
        }

        for (int i = 0; i < detalles.size(); i++) {
            RequerimientoCompraDetalle detalle = detalles.get(i);

            if (detalle == null || !detalle.tienePrestadorAdjudicado()) {
                continue;
            }

            Integer idPrestadorDetalle = detalle.getIdPrestador();

            if (prestador == null) {
                prestador = idPrestadorDetalle;
            } else if (prestador.intValue() != idPrestadorDetalle.intValue()) {
                return null;
            }
        }

        return prestador;
    }

    public int getIdPrestadorAdjudicadoInt() {
        Integer prestador = getIdPrestadorAdjudicado();
        return prestador != null ? prestador.intValue() : 0;
    }

    public String getIdPrestadorAdjudicadoString() {
        int prestador = getIdPrestadorAdjudicadoInt();
        return prestador > 0 ? String.valueOf(prestador) : "";
    }

    public boolean tienePrestadorAdjudicado() {
        return !tienePrestadoresAdjudicadosMixtos()
                && getIdPrestadorAdjudicadoInt() > 0;
    }

    public boolean tienePrestadoresAdjudicadosMixtos() {
        Integer prestador = null;

        if (detalles == null) {
            return false;
        }

        for (int i = 0; i < detalles.size(); i++) {
            RequerimientoCompraDetalle detalle = detalles.get(i);

            if (detalle == null || !detalle.tienePrestadorAdjudicado()) {
                continue;
            }

            Integer idPrestadorDetalle = detalle.getIdPrestador();

            if (prestador == null) {
                prestador = idPrestadorDetalle;
            } else if (prestador.intValue() != idPrestadorDetalle.intValue()) {
                return true;
            }
        }

        return false;
    }

    public boolean tieneCotizacionCompletaConPrestadorUnico() {
        if (!tieneDetalles()
                || tienePrestadoresAdjudicadosMixtos()
                || !tienePrestadorAdjudicado()) {

            return false;
        }

        for (int i = 0; i < detalles.size(); i++) {
            RequerimientoCompraDetalle detalle = detalles.get(i);

            if (detalle == null || !detalle.estaCompletoParaCotizacion()) {
                return false;
            }

            if (detalle.getIdPrestadorInt() != getIdPrestadorAdjudicadoInt()) {
                return false;
            }
        }

        return true;
    }

    public String getPrestadorAdjudicadoVisible() {
        if (!tienePrestadorAdjudicado() || detalles == null) {
            return "";
        }

        int idPrestador = getIdPrestadorAdjudicadoInt();

        for (int i = 0; i < detalles.size(); i++) {
            RequerimientoCompraDetalle detalle = detalles.get(i);

            if (detalle != null && detalle.getIdPrestadorInt() == idPrestador) {
                return detalle.getPrestadorSeleccionadoVisible();
            }
        }

        return "";
    }

    public boolean puedeEditarEstructura() {
        return WebKeysCompras.puedeEditarEstructura(getEstado()) && bajaFecha == null;
    }

    public boolean puedeEditarObservacionInterna() {
        return getIdRequerimientoCompra() > 0
                && WebKeysCompras.esEstadoValido(getEstado())
                && (isActivo() || WebKeysCompras.esAnulado(getEstado()));
    }

    public boolean puedeEditarSurge() {
        return WebKeysCompras.puedeEditarSurge(getEstado()) && bajaFecha == null;
    }

    public boolean puedeEditarCotizacion() {
        return WebKeysCompras.puedeEditarCotizacion(getEstado()) && bajaFecha == null;
    }

    public boolean isEmpresaReabiertaPorOrden() {
        return empresaReabiertaPorOrden;
    }

    public void setEmpresaReabiertaPorOrden(boolean valor) {
        empresaReabiertaPorOrden = valor;
    }

    public boolean puedeAdministrarPresupuestos() {
        if (bajaFecha != null) {
            return false;
        }

        return esSectorSinCotizacionPrestador()
                ? (empresaReabiertaPorOrden || WebKeysCompras.esPendiente(getEstado()))
                : WebKeysCompras.puedeAdministrarPresupuestos(getEstado());
    }

    public boolean puedeVerCotizacion() {
        return WebKeysCompras.puedeVerCotizacion(getEstado());
    }

    public boolean puedeVerPresupuestos() {
        return esSectorSinCotizacionPrestador()
                ? WebKeysCompras.esPendiente(getEstado())
                        || WebKeysCompras.puedeVerPresupuestos(getEstado())
                : WebKeysCompras.puedeVerPresupuestos(getEstado());
    }

    public boolean puedeEnviarACotizar() {
        return !esSectorSinCotizacionPrestador()
                && WebKeysCompras.puedeEnviarACotizar(getEstado())
                && bajaFecha == null;
    }

    public boolean puedePasarAOrdenCompra(
            boolean hayCotizacionesEmpresa) {

        return bajaFecha == null
                && WebKeysCompras.puedePasarAOrdenCompra(
                        getEstado(),
                        getSectorDescripcion(),
                        tieneDetalles(),
                        hayCotizacionesEmpresa
                );
    }

    public boolean puedeReintentarNotificaciones() {
        return !esSectorSinCotizacionPrestador()
                && WebKeysCompras.puedeReintentarNotificaciones(getEstado())
                && bajaFecha == null;
    }

    public boolean puedeReintentarNotificaciones(boolean hayPrestadoresPendientes) {
        return !esSectorSinCotizacionPrestador()
                && WebKeysCompras.puedeReintentarNotificaciones(
                getEstado(),
                hayPrestadoresPendientes
        ) && bajaFecha == null;
    }

    public boolean esSectorSinCotizacionPrestador() {
        return WebKeysCompras.esSectorSinCotizacionPrestador(
                getSectorDescripcion()
        );
    }

    public boolean isEditable() {
        return puedeEditarEstructura();
    }

    public boolean isPendiente() {
        return WebKeysCompras.esPendiente(getEstado());
    }

    public boolean isACotizar() {
        return WebKeysCompras.esACotizar(getEstado());
    }

    public boolean isCotizado() {
        return WebKeysCompras.esCotizado(getEstado());
    }

    public boolean isReclamoRP() {
        return WebKeysCompras.esReclamoRP(getEstado());
    }

    public boolean isOrdenCompra() {
        return WebKeysCompras.esOrdenCompra(getEstado());
    }

    public boolean isAnulado() {
        return WebKeysCompras.esAnulado(getEstado());
    }

    public boolean esSoloLectura() {
        return WebKeysCompras.esSoloLectura(getEstado());
    }

    public boolean isActivo() {
        return bajaFecha == null;
    }

    public boolean puedeCotizar() {
        return puedeEditarCotizacion();
    }

    public boolean puedeAnular() {
        return WebKeysCompras.puedeAnular(getEstado()) && bajaFecha == null;
    }

    public boolean puedeAnular(
            RequerimientoCompraReclamoPrestacional relacion) {

        boolean reclamoPrestacionalDeBaja = relacion != null
                && relacion.getIdRequerimientoCompra()
                        == getIdRequerimientoCompra()
                && relacion.isBaja();

        return WebKeysCompras.puedeAnular(
                getEstado(), reclamoPrestacionalDeBaja) && isActivo();
    }

    public boolean puedeEliminarDetalle() {
        return WebKeysCompras.puedeEliminarDetalle(
                getEstado()
        ) && bajaFecha == null;
    }

    public String getAfiliadoNombre() {
        return afiliadoNombre;
    }

    public String getAfiliadoNombreVisible() {
        return afiliadoNombre != null ? afiliadoNombre : "";
    }

    public void setAfiliadoNombre(String afiliadoNombre) {
        this.afiliadoNombre = WebKeysCompras.trimToNull(afiliadoNombre);
    }

    public String getAfiliadoApellido() {
        return afiliadoApellido;
    }

    public String getAfiliadoApellidoVisible() {
        return afiliadoApellido != null ? afiliadoApellido : "";
    }

    public void setAfiliadoApellido(String afiliadoApellido) {
        this.afiliadoApellido = WebKeysCompras.trimToNull(afiliadoApellido);
    }

    public String getAfiliadoNombreApellido() {
        return afiliadoNombreApellido;
    }

    public String getAfiliadoNombreApellidoVisible() {
        if (!WebKeysCompras.isEmpty(afiliadoNombreApellido)) {
            return afiliadoNombreApellido;
        }

        String apellido = getAfiliadoApellidoVisible();
        String nombre = getAfiliadoNombreVisible();

        if (!WebKeysCompras.isEmpty(apellido) && !WebKeysCompras.isEmpty(nombre)) {
            return apellido + ", " + nombre;
        }

        if (!WebKeysCompras.isEmpty(apellido)) {
            return apellido;
        }

        return nombre;
    }

    public void setAfiliadoNombreApellido(String afiliadoNombreApellido) {
        this.afiliadoNombreApellido = WebKeysCompras.trimToNull(afiliadoNombreApellido);
    }

    public String getAfiliadoDocumentoTipo() {
        return afiliadoDocumentoTipo;
    }

    public String getAfiliadoDocumentoTipoVisible() {
        return afiliadoDocumentoTipo != null ? afiliadoDocumentoTipo : "";
    }

    public void setAfiliadoDocumentoTipo(String afiliadoDocumentoTipo) {
        this.afiliadoDocumentoTipo = WebKeysCompras.trimToNull(afiliadoDocumentoTipo);
    }

    public String getAfiliadoDocumentoNro() {
        return afiliadoDocumentoNro;
    }

    public String getAfiliadoDocumentoNroVisible() {
        return afiliadoDocumentoNro != null ? afiliadoDocumentoNro : "";
    }

    public void setAfiliadoDocumentoNro(String afiliadoDocumentoNro) {
        this.afiliadoDocumentoNro = WebKeysCompras.trimToNull(afiliadoDocumentoNro);
    }

    public String getAfiliadoDocumento() {
        return afiliadoDocumento;
    }

    public String getAfiliadoDocumentoVisible() {
        if (!WebKeysCompras.isEmpty(afiliadoDocumento)) {
            return afiliadoDocumento;
        }

        String tipo = getAfiliadoDocumentoTipoVisible();
        String nro = getAfiliadoDocumentoNroVisible();

        if (!WebKeysCompras.isEmpty(tipo) && !WebKeysCompras.isEmpty(nro)) {
            return tipo + " " + nro;
        }

        return nro;
    }

    public void setAfiliadoDocumento(String afiliadoDocumento) {
        this.afiliadoDocumento = WebKeysCompras.trimToNull(afiliadoDocumento);
    }

    public String getAfiliadoDireccion() {
        return afiliadoDireccion;
    }

    public String getAfiliadoDireccionVisible() {
        return afiliadoDireccion != null ? afiliadoDireccion : "";
    }

    public void setAfiliadoDireccion(String afiliadoDireccion) {
        this.afiliadoDireccion = WebKeysCompras.trimToNull(afiliadoDireccion);
    }

    public String getAfiliadoLocalidad() {
        return afiliadoLocalidad;
    }

    public String getAfiliadoLocalidadVisible() {
        return afiliadoLocalidad != null ? afiliadoLocalidad : "";
    }

    public void setAfiliadoLocalidad(String afiliadoLocalidad) {
        this.afiliadoLocalidad = WebKeysCompras.trimToNull(afiliadoLocalidad);
    }

    public String getAfiliadoProvincia() {
        return afiliadoProvincia;
    }

    public String getAfiliadoProvinciaVisible() {
        return afiliadoProvincia != null ? afiliadoProvincia : "";
    }

    public void setAfiliadoProvincia(String afiliadoProvincia) {
        this.afiliadoProvincia = WebKeysCompras.trimToNull(afiliadoProvincia);
    }

    public String getAfiliadoCelular() {
        return afiliadoCelular;
    }

    public String getAfiliadoCelularVisible() {
        return afiliadoCelular != null ? afiliadoCelular : "";
    }

    public void setAfiliadoCelular(String afiliadoCelular) {
        this.afiliadoCelular = WebKeysCompras.trimToNull(afiliadoCelular);
    }

    public String getAfiliadoTelefono() {
        return afiliadoTelefono;
    }

    public String getAfiliadoTelefonoVisible() {
        return afiliadoTelefono != null ? afiliadoTelefono : "";
    }

    public void setAfiliadoTelefono(String afiliadoTelefono) {
        this.afiliadoTelefono = WebKeysCompras.trimToNull(afiliadoTelefono);
    }

    public String getAfiliadoEmail() {
        return afiliadoEmail;
    }

    public String getAfiliadoEmailVisible() {
        return afiliadoEmail != null ? afiliadoEmail : "";
    }

    public void setAfiliadoEmail(String afiliadoEmail) {
        this.afiliadoEmail = WebKeysCompras.trimToNull(afiliadoEmail);
    }
}
