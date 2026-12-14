package ar.com.ospim.compras.requerimientos.service;

import ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper;

import ar.com.ospim.compras.requerimientos.helper.PresupuestoCompraHelper;

import ar.com.ospim.compras.requerimientos.helper.NotificarCotizacionPrestadorHelper;

import ar.com.ospim.compras.requerimientos.beans.*;
import ar.com.ospim.autorizaciones.beans.Nomenclador;
import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.helper.NomencladorCompraBusquedaHelper;
import ar.com.ospim.global.beans.Empresa;
import ar.com.ospim.util.ConnectionHelper;

import java.util.ArrayList;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Types;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

/**
 * Capa de persistencia de Requerimientos de Compra.
 *
 * Regla de esta clase:
 * - abrir/cerrar conexiones;
 * - invocar funciones PostgreSQL parametrizadas;
 * - parametrizar;
 * - mapear ResultSet a beans.
 *
 * No contiene validaciones funcionales ni reglas de negocio.
 */
public class BusquedaRequerimientoCompraServiceImpl {
    private static final String COLUMNAS_REQUERIMIENTO = "SELECT r.*, "
            + "(SELECT oc.id_orden_compra FROM compras.orden_fecha_entrega(r.id) oc) AS id_orden_compra";
    private static final String CONSULTA_CABECERA = COLUMNAS_REQUERIMIENTO
            + ", compras.empresa_reabierta_por_orden(r.id) AS empresa_reabierta_oc "
            + "FROM compras.consulta_requerimiento(?) r";

    public List<RequerimientoCompra> buscarRequerimientos(
            RequerimientoCompraFiltro filtro) throws Exception {

        return consultarListado(filtro, false, null);
    }

    public List<RequerimientoCompra> buscarRequerimientosInicialesPaginados(
            int pagina) throws Exception {

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<RequerimientoCompra> resultado = new ArrayList<RequerimientoCompra>();

        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement(COLUMNAS_REQUERIMIENTO
                    + " FROM compras.consulta_requerimientos_iniciales(?, ?, ?) r");
            String estadosIds = ConfiguracionComprasHelper.leerObligatoria(ConfiguracionComprasHelper.CONFIG_ESTADOS_IDS, con);
            int estadoAnulado = ConfiguracionComprasHelper.resolverEstado("ANULADO", estadosIds);
            int porPagina = ConfiguracionComprasHelper.resolverLimite("REQUERIMIENTOS_POR_PAGINA",
                    ConfiguracionComprasHelper.leerObligatoria("COMPRAS_LIMITES", con));
            stmt.setInt(1, estadoAnulado);
            stmt.setInt(2, porPagina);
            stmt.setLong(3, ((long) pagina - 1L) * porPagina);
            Map<String, String> estadosDescripciones = leerDescripcionesEstados(con);
            rs = stmt.executeQuery();
            while (rs.next()) {
                RequerimientoCompra requerimiento = mapRequerimiento(rs, estadosDescripciones);
                requerimiento.setTotalRegistros(rs.getInt("total_registros"));
                resultado.add(requerimiento);
            }
            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public List<RequerimientoCompra> buscarRequerimientosPaginados(
            RequerimientoCompraFiltro filtro,
            boolean incluirReclamoRp,
            int pagina) throws Exception {
        return consultarListado(filtro, incluirReclamoRp, Integer.valueOf(pagina));
    }

    // Una pagina nula exporta el mismo resultado completo, en el mismo orden.
    List<RequerimientoCompra> consultarListado(RequerimientoCompraFiltro filtro,
            boolean incluirReclamoRp, Integer pagina) throws Exception {
        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<RequerimientoCompra> resultado = new ArrayList<RequerimientoCompra>();
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement(COLUMNAS_REQUERIMIENTO + " FROM compras.consulta_requerimientos_paginados("
                    + "?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) r");
            String estadosIds = ConfiguracionComprasHelper.leerObligatoria(ConfiguracionComprasHelper.CONFIG_ESTADOS_IDS, con);
            int estadoAnulado = ConfiguracionComprasHelper.resolverEstado("ANULADO", estadosIds);
            setParametrosBusqueda(stmt, filtro, filtro.getIdEstado());
            stmt.setInt(12, estadoAnulado);
            Integer estadoRp = incluirReclamoRp
                    ? Integer.valueOf(ConfiguracionComprasHelper.resolverEstado("RECLAMO_RP", estadosIds)) : null;
            setNullableInteger(stmt, 13, estadoRp);
            Integer limite = pagina == null ? null : Integer.valueOf(
                    ConfiguracionComprasHelper.resolverLimite("REQUERIMIENTOS_POR_PAGINA",
                            ConfiguracionComprasHelper.leerObligatoria("COMPRAS_LIMITES", con)));
            setNullableInteger(stmt, 14, limite);
            stmt.setLong(15, pagina == null ? 0L : (pagina.longValue() - 1L) * limite.intValue());
            setNullableInteger(stmt, 16, filtro.getIdReclamoPrestacional());
            stmt.setBoolean(17, filtro.isOrdenarPorRp());
            Map<String, String> estadosDescripciones = leerDescripcionesEstados(con);
            rs = stmt.executeQuery();
            while (rs.next()) {
                RequerimientoCompra requerimiento = mapRequerimiento(rs, estadosDescripciones);
                requerimiento.setAfiliadoIdSeccional(getInteger(rs, "afiliado_id_seccional"));
                requerimiento.setAfiliadoSeccionalDescripcion(rs.getString("afiliado_seccional_descripcion"));
                requerimiento.setTotalRegistros(rs.getInt("total_registros"));
                resultado.add(requerimiento);
            }
            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    private void setParametrosBusqueda(PreparedStatement stmt,
            RequerimientoCompraFiltro filtro, Integer estado) throws Exception {
        setNullableInteger(stmt, 1, estado);
        setNullableInteger(stmt, 2, filtro.getIdSector());
        stmt.setString(3, filtro.getAfiliadoCuilTitular());
        setNullableInteger(stmt, 4, filtro.getAfiliadoInt());
        stmt.setString(5, filtro.getIdTercerizadora());
        setNullableBoolean(stmt, 6, filtro.getRecupero());
        setNullableBoolean(stmt, 7, filtro.getSurge());
        stmt.setString(8, filtro.getTexto());
        setNullableDate(stmt, 9, filtro.getFechaAltaDesde());
        setNullableDate(stmt, 10, filtro.getFechaAltaHasta());
        setNullableInteger(stmt, 11, filtro.getIdRequerimientoCompra());
    }

    public RequerimientoCompra getRequerimientoCompra(
            int idRequerimientoCompra) throws Exception {

        RequerimientoCompra requerimiento =
                getCabeceraRequerimiento(idRequerimientoCompra);

        if (requerimiento != null) {
            requerimiento.setDetalles(
                    getDetalles(idRequerimientoCompra)
            );
        }

        return requerimiento;
    }

    public RequerimientoCompra getCabeceraRequerimiento(
            int idRequerimientoCompra) throws Exception {

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;

        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement(CONSULTA_CABECERA);
            stmt.setInt(1, idRequerimientoCompra);
            Map<String, String> estadosDescripciones = leerDescripcionesEstados(con);
            rs = stmt.executeQuery();

            if (!rs.next()) {
                return null;
            }

            RequerimientoCompra requerimiento = mapRequerimiento(rs, estadosDescripciones);
            requerimiento.setObservacionInterna(rs.getString("observacion_interna"));
            requerimiento.setMotivoBaja(rs.getString("motivo_baja"));
            requerimiento.setEmpresaReabiertaPorOrden(rs.getBoolean("empresa_reabierta_oc"));
            return requerimiento;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public List<Map<String, Object>> getFilasPedidoPresupuestoPdf(
            int idRequerimientoCompra) throws Exception {

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<Map<String, Object>> filas =
                new ArrayList<Map<String, Object>>();

        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement(
                    "SELECT * FROM compras.consulta_requerimiento_pdf(?)"
            );
            stmt.setInt(1, idRequerimientoCompra);
            rs = stmt.executeQuery();
            Map<String, String> estadosDescripciones = leerDescripcionesEstados(con);
            ResultSetMetaData columnas = rs.getMetaData();

            while (rs.next()) {
                Map<String, Object> fila = new HashMap<String, Object>();
                for (int i = 1; i <= columnas.getColumnCount(); i++) {
                    fila.put(columnas.getColumnLabel(i), rs.getObject(i));
                }
                fila.put("estado_descripcion", estadosDescripciones.get(String.valueOf(fila.get("id_estado"))));
                filas.add(fila);
            }
            return filas;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public List<RequerimientoCompraDetalle> getDetalles(
            int idRequerimientoCompra) throws Exception {

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<RequerimientoCompraDetalle> resultado =
                new ArrayList<RequerimientoCompraDetalle>();

        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_detalle_requerimiento(?)");
            stmt.setInt(1, idRequerimientoCompra);
            rs = stmt.executeQuery();

            while (rs.next()) {
                resultado.add(mapDetalle(rs));
            }

            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public Map<Integer, String> listarDrogasMedicamentosBatch(
            List<Integer> troqueles) throws Exception {

        Map<Integer, String> resultado = new HashMap<Integer, String>();
        if (troqueles == null || troqueles.isEmpty()) {
            return resultado;
        }

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_drogas_troqueles(?::integer[])");
            stmt.setString(1, arrayEnteros(troqueles));
            rs = stmt.executeQuery();

            while (rs.next()) {
                Integer troquel = Integer.valueOf(rs.getInt("troquel"));
                String droga = rs.getString("droga");
                droga = droga != null ? droga.trim() : "";

                if (!resultado.containsKey(troquel)) {
                    resultado.put(troquel, droga);
                } else if (!resultado.get(troquel).equals(droga)) {
                    // Una asociacion ambigua usa la convencion de dato ausente.
                    resultado.put(troquel, "");
                }
            }

            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public List<RequerimientoCompraDetalle> buscarItemsHistoricosAfiliado(
            String cuilTitular,
            int inte,
            int idSector,
            int idRequerimientoExcluir,
            int limite) throws Exception {

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<RequerimientoCompraDetalle> resultado =
                new ArrayList<RequerimientoCompraDetalle>();

        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_items_historicos_afiliado(?, ?, ?, ?, ?)");
            stmt.setString(1, cuilTitular);
            stmt.setInt(2, inte);
            stmt.setInt(3, idSector);
            stmt.setInt(4, idRequerimientoExcluir);
            stmt.setInt(5, limite);
            rs = stmt.executeQuery();

            while (rs.next()) {
                RequerimientoCompraDetalle detalle =
                        new RequerimientoCompraDetalle();

                detalle.setIdPrestacion(
                        getInteger(rs, "id_prestacion")
                );

                detalle.setIdTipoNomenclador(
                        getInteger(rs, "id_tipo_nomenclador")
                );

                detalle.setCodigoNomenclador(
                        getString(rs, "codigo")
                );

                detalle.setDescripcionNomenclador(
                        getString(rs, "descripcion")
                );

                detalle.setIdTipoPrestacion(
                        getInteger(rs, "id_tipo_prestacion")
                );

                resultado.add(detalle);
            }

            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public List<RequerimientoCompraSector> listarSectores() throws Exception {
        Connection con=null;
        try{con=ConnectionHelper.getConnection();return listarSectores(con);}
        finally{ConnectionHelper.cerrar(con);}
    }

    public List<TipoPrestacionCompra> listarTiposPrestacion()
            throws Exception {

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<TipoPrestacionCompra> resultado =
                new ArrayList<TipoPrestacionCompra>();

        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_tipos_prestacion()");
            rs = stmt.executeQuery();

            while (rs.next()) {
                TipoPrestacionCompra tipo =
                        new TipoPrestacionCompra();
                tipo.setId(getInteger(rs, "id_tipo_prestacion"));
                tipo.setDescripcion(getString(rs, "descripcion"));
                tipo.setIdSector(getInteger(rs, "id_sector"));
                tipo.setSectorDescripcion(
                        getString(rs, "sector_descripcion")
                );
                resultado.add(tipo);
            }

            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public RequerimientoCompraEstado getEstado(
            int idRequerimientoCompra) throws Exception {
        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_estado_requerimiento(?)");
            stmt.setInt(1, idRequerimientoCompra);
            rs = stmt.executeQuery();
            if (!rs.next()) {
                return null;
            }
            RequerimientoCompraEstado estado = new RequerimientoCompraEstado();
            estado.setId(getInteger(rs, "id"));
            return estado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public RequerimientoCompraSector getSector(int idSector)
            throws Exception {

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;

        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_sector_vigente(?)");
            stmt.setInt(1, idSector);
            rs = stmt.executeQuery();

            return rs.next() ? mapSector(rs) : null;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public boolean tieneSituacionMedicaVigente(
            String cuilTitular,
            int inte) throws Exception {

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;

        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_situacion_medica_vigente(?, ?)");
            stmt.setString(1, cuilTitular);
            stmt.setInt(2, inte);
            rs = stmt.executeQuery();

            return rs.next() && rs.getBoolean(1);
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public boolean existeRequerimientoDuplicado(String cuil,int integrante,int prestacion,
            java.util.Date fecha,int excluir)throws Exception {
        Connection con=null;
        try{con=ConnectionHelper.getConnection();return existeRequerimientoDuplicado(con,cuil,integrante,prestacion,fecha,excluir);}
        finally{ConnectionHelper.cerrar(con);}
    }

    public List<PrestadorCotizacion> listarPrestadoresEnviados(
            int idRequerimientoCompra, int limite) throws Exception {
        Connection con = null;
        try {
            con = ConnectionHelper.getConnection();
            return listarPrestadoresEnviados(con, idRequerimientoCompra, limite);
        } finally {
            ConnectionHelper.cerrar(con);
        }
    }

    public List<PrestadorCotizacion> listarPrestadoresEnviados(Connection con,
            int idRequerimientoCompra, int limite) throws Exception {
        return new NotificarCotizacionPrestadorHelper().listarPrestadoresEnviados(con, idRequerimientoCompra, limite);
    }

    public Map<String, String> consultarAvisoAutorizacion(int idRequerimientoCompra) throws Exception {
        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.consultar_aviso_autorizacion(?)");
            stmt.setInt(1, idRequerimientoCompra);
            rs = stmt.executeQuery();
            if (!rs.next()) return null;

            Map<String, String> aviso = new HashMap<String, String>();
            aviso.put("estado", rs.getString("estado_envio"));
            aviso.put("resultado", rs.getString("resultado_smtp"));
            aviso.put("inicio", rs.getString("fecha_inicio"));
            aviso.put("fin", rs.getString("fecha_resultado"));
            aviso.put("destinos", rs.getString("destinatarios"));
            aviso.put("versionRechazo", rs.getString("version_rechazo"));
            aviso.put("revisionRp", rs.getString("revision_rp"));
            aviso.put("revisionFecha", rs.getString("revision_fecha"));
            aviso.put("revisionUsuario", rs.getString("revision_usr"));
            aviso.put("revisionMotivo", rs.getString("motivo"));
            return aviso;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public Map<Integer, String> listarCambiosAdjudicadoPendientes(List<Integer> ids) throws Exception {
        Map<Integer, String> pendientes = new HashMap<Integer, String>();
        if (ids == null || ids.isEmpty()) return pendientes;
        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.pendientes_cambio_adjudicado(CAST(? AS integer[]))");
            stmt.setString(1, arrayEnteros(ids));
            rs = stmt.executeQuery();
            while (rs.next()) {
                pendientes.put(Integer.valueOf(rs.getInt("id_requerimiento")), rs.getString("area_pendiente"));
            }
            return pendientes;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public List<Integer> listarPendientesRevisionOC(List<Integer> ids) throws Exception {
        List<Integer> pendientes = new ArrayList<Integer>();
        if (ids == null || ids.isEmpty()) return pendientes;
        StringBuilder arreglo = new StringBuilder("{");
        for (Integer id : ids) {
            if (arreglo.length() > 1) arreglo.append(',');
            arreglo.append(id.intValue());
        }
        arreglo.append('}');
        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT r.id FROM unnest(CAST(? AS integer[])) r(id) "
                    + "JOIN LATERAL compras.consultar_preparacion_orden_externa(r.id, 0) p ON p.estado_preparacion = 'PENDIENTE'");
            stmt.setString(1, arreglo.toString());
            rs = stmt.executeQuery();
            while (rs.next()) pendientes.add(Integer.valueOf(rs.getInt(1)));
            return pendientes;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public List<Map<String, String>> listarAdjudicacionAnterior(int idRequerimientoCompra) throws Exception {
        List<Map<String, String>> filas = new ArrayList<Map<String, String>>();
        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.listar_adjudicacion_anterior(?)");
            stmt.setInt(1, idRequerimientoCompra);
            rs = stmt.executeQuery();
            while (rs.next()) {
                Map<String, String> fila = new HashMap<String, String>();
                fila.put("id", rs.getString("id_detalle"));
                fila.put("prestador", rs.getString("id_prestador"));
                fila.put("origen", rs.getString("origen"));
                fila.put("cantidad", rs.getString("cantidad"));
                fila.put("unitario", rs.getString("unitario"));
                fila.put("subtotal", rs.getString("subtotal"));
                fila.put("omitido", rs.getBoolean("omitido") ? "1" : "0");
                filas.add(fila);
            }
            return filas;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public List<Map<String, String>> listarReaperturasCotizacion(int idRequerimientoCompra) throws Exception {
        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<Map<String, String>> reaperturas = new ArrayList<Map<String, String>>();
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.listar_reaperturas_cotizacion(?)");
            stmt.setInt(1, idRequerimientoCompra);
            rs = stmt.executeQuery();
            while (rs.next()) {
                Map<String, String> reapertura = new HashMap<String, String>();
                reapertura.put("fecha", rs.getString("fecha"));
                reapertura.put("usuario", rs.getString("usuario"));
                reapertura.put("motivo", rs.getString("motivo"));
                reapertura.put("prestadores", rs.getString("prestadores"));
                reaperturas.add(reapertura);
            }
            return reaperturas;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public List<Map<String, String>> listarCambiosRenglon(int idRequerimientoCompra) throws Exception {
        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<Map<String, String>> cambios = new ArrayList<Map<String, String>>();
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.consultar_historial_renglones(?)");
            stmt.setInt(1, idRequerimientoCompra);
            rs = stmt.executeQuery();
            while (rs.next()) {
                Map<String, String> cambio = new HashMap<String, String>();
                cambio.put("fecha", rs.getString("fecha"));
                cambio.put("usuario", rs.getString("usuario"));
                cambio.put("operacion", rs.getString("operacion"));
                cambio.put("motivo", rs.getString("motivo"));
                cambio.put("anterior", rs.getString("anterior"));
                cambio.put("nuevo", rs.getString("nuevo"));
                cambio.put("invitacionesPrevias", rs.getString("invitaciones_previas"));
                cambios.add(cambio);
            }
            return cambios;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public boolean tieneHistorialCotizacion(int idRequerimientoCompra) throws Exception {
        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement(
                    "SELECT EXISTS (SELECT 1 FROM compras.listar_reaperturas_cotizacion(?)) "
                    + "OR EXISTS (SELECT 1 FROM compras.consultar_historial_renglones(?))");
            stmt.setInt(1, idRequerimientoCompra);
            stmt.setInt(2, idRequerimientoCompra);
            rs = stmt.executeQuery();
            rs.next();
            return rs.getBoolean(1);
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public boolean avisoAutorizacionSinReserva(int idRequerimientoCompra) throws Exception {
        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT compras.aviso_autorizacion_sin_reserva(?)");
            stmt.setInt(1, idRequerimientoCompra);
            rs = stmt.executeQuery();
            return rs.next() && rs.getBoolean(1);
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public boolean hayPrestadoresPendientesNotificacion(
            int idRequerimientoCompra) throws Exception {
        return new NotificarCotizacionPrestadorHelper().hayPrestadoresPendientesNotificacionJava(idRequerimientoCompra);
    }

    public List<Empresa> buscarEmpresasCotizacion(
            String cuit,
            String descripcion,
            String sucursal,
            int limite) throws Exception {

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<Empresa> resultado = new ArrayList<Empresa>();

        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_empresas_cotizacion(?, ?, ?, ?)");
            stmt.setString(1, cuit);
            stmt.setString(2, descripcion);
            stmt.setString(3, sucursal);
            stmt.setInt(4, limite);
            rs = stmt.executeQuery();

            while (rs.next()) {
                resultado.add(
                        new Empresa(
                                rs.getString("cuit"),
                                rs.getString("sucursal"),
                                rs.getString("razon_soc")
                        )
                );
            }

            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public List<Empresa> buscarEmpresasCotizacionRapida(
            String cuit,
            String descripcion,
            String sucursal,
            int limite) throws Exception {

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<Empresa> resultado = new ArrayList<Empresa>();

        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement(
                    "SELECT * FROM compras.consulta_empresas_cotizacion_rapida(?, ?, ?, ?)"
            );
            stmt.setString(1, cuit);
            stmt.setString(2, descripcion);
            stmt.setString(3, sucursal);
            stmt.setInt(4, limite);
            rs = stmt.executeQuery();

            while (rs.next()) {
                resultado.add(
                        new Empresa(
                                rs.getString("cuit"),
                                rs.getString("sucursal"),
                                rs.getString("razon_soc")
                        )
                );
            }

            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public boolean esRequerimientoHabilitadoBusquedaEmpresaCotizacion(
            int idRequerimientoCompra) throws Exception {
        return new PresupuestoCompraHelper().esRequerimientoHabilitadoBusquedaEmpresaCotizacion(idRequerimientoCompra);
    }

    public List<RequerimientoCompraPresupuesto> listarPresupuestos(
            int idRequerimientoCompra) throws Exception {

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<RequerimientoCompraPresupuesto> resultado =
                new ArrayList<RequerimientoCompraPresupuesto>();

        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_documentos(?, ?)");
            stmt.setInt(1, idRequerimientoCompra);
            stmt.setInt(2, 1);
            rs = stmt.executeQuery();

            while (rs.next()) {
                resultado.add(mapPresupuesto(rs));
            }

            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public List<RequerimientoCompraPresupuesto> listarPresupuestosRetirados(
            int idCompra, boolean empresa, long idSitio, int idDocumento) throws Exception {
        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<RequerimientoCompraPresupuesto> retirados = new ArrayList<RequerimientoCompraPresupuesto>();
        try {
            con = ConnectionHelper.getConnection();
            String sql = "SELECT * FROM compras.consulta_documentos_resueltos()"
                    + " WHERE id_requerimiento = ? AND tipo_documento = ? AND dl_group_id = ?"
                    + " AND baja_fecha IS NOT NULL";
            if (idDocumento > 0) {
                sql += " AND id_requerimiento_presupuesto = ?";
            }
            stmt = con.prepareStatement(sql + " ORDER BY baja_fecha DESC, id_requerimiento_presupuesto DESC");
            stmt.setInt(1, idCompra);
            stmt.setInt(2, empresa ? RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_COTIZACION_EMPRESA
                    : RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_PRESUPUESTO);
            stmt.setLong(3, idSitio);
            if (idDocumento > 0) {
                stmt.setInt(4, idDocumento);
            }
            rs = stmt.executeQuery();
            while (rs.next()) {
                retirados.add(empresa ? mapCotizacionEmpresa(rs) : mapPresupuesto(rs));
            }
            return retirados;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public List<RequerimientoCompraPresupuesto> listarCotizacionesEmpresa(
            int idRequerimientoCompra) throws Exception {

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<RequerimientoCompraPresupuesto> resultado =
                new ArrayList<RequerimientoCompraPresupuesto>();

        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_documentos(?, ?)");
            stmt.setInt(1, idRequerimientoCompra);
            stmt.setInt(2, 3);
            rs = stmt.executeQuery();

            while (rs.next()) {
                resultado.add(mapCotizacionEmpresa(rs));
            }

            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public RequerimientoCompraPresupuesto getPresupuesto(
            int idRequerimientoPresupuesto,
            int idRequerimientoCompra) throws Exception {

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;

        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_documento(?, ?, ?)");
            stmt.setInt(1, idRequerimientoPresupuesto);
            stmt.setInt(2, idRequerimientoCompra);
            stmt.setInt(3, 1);
            rs = stmt.executeQuery();

            return rs.next() ? mapPresupuesto(rs) : null;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public RequerimientoCompraPresupuesto getCotizacionEmpresa(
            int idRequerimientoPresupuesto,
            int idRequerimientoCompra) throws Exception {

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;

        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_documento(?, ?, ?)");
            stmt.setInt(1, idRequerimientoPresupuesto);
            stmt.setInt(2, idRequerimientoCompra);
            stmt.setInt(3, 3);
            rs = stmt.executeQuery();

            return rs.next() ? mapCotizacionEmpresa(rs) : null;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public List<RequerimientoCompraPresupuesto> listarOrdenesMedicas(
            int idRequerimientoCompra) throws Exception {

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<RequerimientoCompraPresupuesto> resultado =
                new ArrayList<RequerimientoCompraPresupuesto>();

        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_ordenes_medicas(?)");
            stmt.setInt(1, idRequerimientoCompra);
            rs = stmt.executeQuery();

            while (rs.next()) {
                resultado.add(mapPresupuesto(rs));
            }

            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    private String arrayEnteros(List<Integer> ids) {
        StringBuilder array = new StringBuilder("{");
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) {
                array.append(',');
            }
            array.append(ids.get(i).intValue());
        }
        array.append('}');
        return array.toString();
    }

    public Map<Integer, List<PrestadorCotizacion>> listarPrestadoresAdjudicadosBatch(
            List<Integer> ids) throws Exception {
        Map<Integer, List<PrestadorCotizacion>> resultado =
                new HashMap<Integer, List<PrestadorCotizacion>>();
        if (ids.isEmpty()) {
            return resultado;
        }
        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_prestadores_adjudicados_lote(?::integer[], ?)");
            stmt.setString(1, arrayEnteros(ids));
            stmt.setInt(2, ConfiguracionComprasHelper.resolverEstado("ANULADO",
                    ConfiguracionComprasHelper.leerObligatoria(ConfiguracionComprasHelper.CONFIG_ESTADOS_IDS, con)));
            rs = stmt.executeQuery();
            while (rs.next()) {
                Integer id = Integer.valueOf(rs.getInt("id_requerimiento"));
                List<PrestadorCotizacion> prestadores = resultado.get(id);
                if (prestadores == null) {
                    prestadores = new ArrayList<PrestadorCotizacion>();
                    resultado.put(id, prestadores);
                }
                PrestadorCotizacion prestador = new PrestadorCotizacion();
                prestador.setIdPrestador(rs.getInt("id_prestador"));
                prestador.setDescripcion(rs.getString("descripcion"));
                prestadores.add(prestador);
            }
            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public List<Integer> listarPrestadoresAdjudicados(
            int idRequerimientoCompra) throws Exception {

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<Integer> resultado = new ArrayList<Integer>();

        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_prestadores_adjudicados(?)");
            stmt.setInt(1, idRequerimientoCompra);
            rs = stmt.executeQuery();

            while (rs.next()) {
                int value = rs.getInt("id_prestador");
                resultado.add(
                        rs.wasNull() ? null : Integer.valueOf(value)
                );
            }

            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public List<RequerimientoCompraPresupuesto> listarPresupuestosPrestador(
            int idRequerimientoCompra,
            int idPrestador) throws Exception {

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<RequerimientoCompraPresupuesto> resultado =
                new ArrayList<RequerimientoCompraPresupuesto>();

        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_presupuestos_prestador(?, ?)");
            stmt.setInt(1, idRequerimientoCompra);
            stmt.setInt(2, idPrestador);
            rs = stmt.executeQuery();

            while (rs.next()) {
                resultado.add(mapPresupuesto(rs));
            }

            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    private Map<String, String> leerDescripcionesEstados(Connection con) throws Exception {
        return ConfiguracionComprasHelper.parsearPares("COMPRAS_ESTADOS_DESCRIPCIONES",
                ConfiguracionComprasHelper.leerObligatoria("COMPRAS_ESTADOS_DESCRIPCIONES", con));
    }

    private void mapAfiliado(RequerimientoCompra r, ResultSet rs) throws Exception {
        r.setAfiliadoCuilTitular(getString(rs, "afiliado_cuil_titular"));
        r.setAfiliadoInt(getInteger(rs, "afiliado_int"));
        r.setAfiliadoIdOspim(getInteger(rs, "afiliado_id_ospim"));
        r.setAfiliadoNombre(getString(rs, "afiliado_nombre"));
        r.setAfiliadoApellido(getString(rs, "afiliado_apellido"));
        r.setAfiliadoNombreApellido(getString(rs, "afiliado_nombre_apellido"));
        r.setAfiliadoDocumentoTipo(getString(rs, "afiliado_documento_tipo"));
        r.setAfiliadoDocumentoNro(getString(rs, "afiliado_documento_nro"));
        r.setAfiliadoDocumento(getString(rs, "afiliado_documento"));
        r.setAfiliadoDireccion(getString(rs, "afiliado_direccion"));
        r.setAfiliadoLocalidad(getString(rs, "afiliado_localidad"));
        r.setAfiliadoProvincia(getString(rs, "afiliado_provincia"));
        r.setAfiliadoCelular(getString(rs, "afiliado_celular"));
        r.setAfiliadoTelefono(getString(rs, "afiliado_telefono"));
        r.setAfiliadoEmail(getString(rs, "afiliado_email"));
    }

    /** Identidad vigente bloqueada dentro de la transaccion recibida. */
    public RequerimientoCompra getAfiliadoVigente(Connection con, String cuilTitular,
            int integrante) throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_afiliado_vigente(?, ?)");
            stmt.setString(1, cuilTitular);
            stmt.setInt(2, integrante);
            rs = stmt.executeQuery();
            if (!rs.next()) {
                return null;
            }
            RequerimientoCompra afiliado = RequerimientoCompra.paraMapeo();
            mapAfiliado(afiliado, rs);
            if (rs.next()) {
                throw new java.sql.SQLException("La referencia del afiliado no es unica.");
            }
            return afiliado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    private RequerimientoCompra mapRequerimiento(ResultSet rs, Map<String, String> estadosDescripciones) throws Exception {
        RequerimientoCompra r = RequerimientoCompra.paraMapeo();

        r.setId(getInteger(rs, "id"));
        r.setIdOrdenCompra(getInteger(rs, "id_orden_compra"));
        r.setAltaFecha(rs.getTimestamp("alta_fecha"));
        r.setAltaUsr(getString(rs, "alta_usr"));
        r.setModiFecha(rs.getTimestamp("modi_fecha"));
        r.setModiUsr(getString(rs, "modi_usr"));
        r.setBajaFecha(rs.getTimestamp("baja_fecha"));
        r.setBajaUsr(getString(rs, "baja_usr"));

        mapAfiliado(r, rs);

        r.setIdSector(getInteger(rs, "id_sector"));
        r.setSectorDescripcion(getString(rs, "sector_descripcion"));
        r.setRequiereAfiliado(getBoolean(rs, "requiere_afiliado"));
        r.setCargoOspim(getInteger(rs, "cargo_ospim"));
        r.setCargoTercerizadora(getInteger(rs, "cargo_tercerizadora"));
        r.setIdTercerizadora(getString(rs, "id_tercerizadora"));
        r.setRecupero(getBoolean(rs, "recupero"));
        r.setSurge(getBoolean(rs, "surge"));
        r.setLegales(getBoolean(rs, "legales"));
        r.setObservaciones(getString(rs, "observaciones"));
        r.setIdEstado(getInteger(rs, "id_estado"));
        r.setEstadoDescripcion(estadosDescripciones.get(String.valueOf(r.getIdEstado())));

        return r;
    }

    private RequerimientoCompraDetalle mapDetalle(ResultSet rs) throws Exception {
        RequerimientoCompraDetalle d = new RequerimientoCompraDetalle();

        d.setId(getInteger(rs, "id"));
        d.setIdRequerimiento(getInteger(rs, "id_requerimiento"));

        d.setTipoItem(getString(rs, "tipo_item"));
        d.setIdTipoPrestacion(
                getInteger(rs, "id_tipo_prestacion")
        );
        d.setTipoPrestacionDescripcion(
                getString(rs, "tipo_prestacion")
        );
        d.setCodigoItem(getString(rs, "codigo_item"));
        d.setDescripcionItem(getString(rs, "descripcion_item"));

        d.setIdPrestacion(getInteger(rs, "id_prestacion"));
        d.setIdTipoNomenclador(getInteger(rs, "id_tipo_nomenclador"));
        d.setCodigoNomenclador(getString(rs, "codigo_nomenclador"));
        d.setDescripcionNomenclador(getString(rs, "descripcion_nomenclador"));

        d.setIdMedicamento(getInteger(rs, "id_medicamento"));
        d.setTroquel(getInteger(rs, "troquel"));
        d.setNombreMedicamento(getString(rs, "nombre_medicamento"));

        d.setCantidad(getInteger(rs, "cantidad"));

        d.setPrecioUnitarioEstimado(
                getNullableBigDecimal(rs, "precio_unitario_estimado")
        );

        d.setPrecioTotalEstimado(
                getNullableBigDecimal(rs, "precio_total_estimado")
        );

        d.setIdPrestador(getInteger(rs, "id_prestador"));
        d.setPrestadorCuit(getString(rs, "prestador_cuit"));
        d.setPrestadorRazonSocial(getString(rs, "prestador_razon_social"));
        d.setObservaciones(getString(rs, "observaciones"));

        return d;
    }

    private RequerimientoCompraSector mapSector(ResultSet rs) throws Exception {
        RequerimientoCompraSector sector = new RequerimientoCompraSector();
        sector.setId(getInteger(rs, "id"));
        sector.setDescripcion(getString(rs, "descripcion"));
        sector.setRequiereAfiliado(getBoolean(rs, "requiere_afiliado"));
        return sector;
    }

    private PrestadorCotizacion mapPrestadorCotizacion(ResultSet rs)
            throws Exception {

        PrestadorCotizacion prestador = new PrestadorCotizacion();
        Integer idPrestador = getInteger(rs, "id_prestador");
        Integer idTipoPrestador = getInteger(rs, "id_tipo_prestador");

        prestador.setIdPrestador(
                idPrestador != null ? idPrestador.intValue() : 0
        );
        prestador.setDescripcion(getString(rs, "descripcion"));
        prestador.setCuit(
                getString(
                        rs,
                        "cuit"
                )
        );

        prestador.setEmail(
                getString(
                        rs,
                        "email"
                )
        );

        prestador.setEmailDestino(
                getString(
                        rs,
                        "email_destino"
                )
        );

        prestador.setIdTipoPrestador(
                idTipoPrestador != null ? idTipoPrestador.intValue() : 0
        );
        prestador.setTipoPrestador(getString(rs, "tipo_prestador"));
        prestador.setEstadoEnvio(getString(rs, "estado_envio"));
        return prestador;
    }

    private RequerimientoCompraPresupuesto mapPresupuesto(ResultSet rs)
            throws Exception {

        RequerimientoCompraPresupuesto presupuesto =
                new RequerimientoCompraPresupuesto();

        presupuesto.setIdRequerimientoPresupuesto(
                getInteger(rs, "id_requerimiento_presupuesto")
        );
        presupuesto.setIdRequerimiento(getInteger(rs, "id_requerimiento"));
        presupuesto.setIdPrestador(getInteger(rs, "id_prestador"));

        if (hasColumn(rs, "tipo_documento")) {
            presupuesto.setTipoDocumento(getInteger(rs, "tipo_documento"));
        }

        if (hasColumn(rs, "fecha_documento")) {
            presupuesto.setFechaDocumento(rs.getDate("fecha_documento"));
        }

        if (hasColumn(rs, "numero_receta")) {
            presupuesto.setNumeroReceta(getString(rs, "numero_receta"));
        }

        presupuesto.setDlGroupId(getLong(rs, "dl_group_id"));
        presupuesto.setDlFolderId(getLong(rs, "dl_folder_id"));
        presupuesto.setDlFileEntryId(getLong(rs, "dl_file_entry_id"));
        presupuesto.setDlFileUuid(getString(rs, "dl_file_uuid"));
        presupuesto.setNombreOriginal(getString(rs, "nombre_original"));
        presupuesto.setNombrePersistido(getString(rs, "nombre_persistido"));
        presupuesto.setTitulo(getString(rs, "titulo"));
        presupuesto.setDescripcionPrestador(
                getString(rs, "descripcion_prestador")
        );
        if (hasColumn(rs, "alta_fecha")) {
            presupuesto.setAltaFecha(rs.getTimestamp("alta_fecha"));
        }

        presupuesto.setAltaUsr(getString(rs, "alta_usr"));

        if (hasColumn(rs, "baja_fecha")) {
            presupuesto.setBajaFecha(rs.getTimestamp("baja_fecha"));
        }

        presupuesto.setBajaUsr(getString(rs, "baja_usr"));
        return presupuesto;
    }

    private RequerimientoCompraPresupuesto mapCotizacionEmpresa(ResultSet rs)
            throws Exception {

        RequerimientoCompraPresupuesto presupuesto =
                mapPresupuesto(rs);

        presupuesto.setEmpresaAdjudicada(rs.getBoolean("empresa_adjudicada"));
        presupuesto.setEmpresaCuit(getString(rs, "empresa_cuit"));
        presupuesto.setEmpresaSucursal(
                getString(rs, "empresa_sucursal")
        );
        presupuesto.setDescripcionEmpresa(
                getString(rs, "descripcion_empresa")
        );

        return presupuesto;
    }

    private void setNullableInteger(
            PreparedStatement stmt,
            int index,
            Integer value) throws Exception {

        if (value == null || value.intValue() < 0) {
            stmt.setNull(index, Types.INTEGER);
        } else {
            stmt.setInt(index, value.intValue());
        }
    }

    private void setNullableDate(
            PreparedStatement stmt,
            int index,
            java.util.Date value) throws Exception {

        if (value == null) {
            stmt.setNull(index, Types.DATE);
        } else {
            stmt.setDate(
                    index,
                    new java.sql.Date(value.getTime())
            );
        }
    }

    private void setNullableBoolean(
            PreparedStatement stmt,
            int index,
            Boolean value) throws Exception {

        if (value == null) {
            stmt.setNull(index, Types.BOOLEAN);
        } else {
            stmt.setBoolean(index, value.booleanValue());
        }
    }

    private String getString(ResultSet rs, String column) throws Exception {
        return hasColumn(rs, column) ? rs.getString(column) : null;
    }

    private Integer getInteger(ResultSet rs, String column) throws Exception {
        if (!hasColumn(rs, column)) {
            return null;
        }

        int value = rs.getInt(column);
        return rs.wasNull() ? null : Integer.valueOf(value);
    }

    private Long getLong(ResultSet rs, String column) throws Exception {
        if (!hasColumn(rs, column)) {
            return null;
        }

        long value = rs.getLong(column);
        return rs.wasNull() ? null : Long.valueOf(value);
    }

    private Boolean getBoolean(ResultSet rs, String column) throws Exception {
        if (!hasColumn(rs, column)) {
            return null;
        }

        boolean value = rs.getBoolean(column);
        return rs.wasNull() ? null : Boolean.valueOf(value);
    }

    private BigDecimal getNullableBigDecimal(ResultSet rs, String column)
            throws Exception {

        return hasColumn(rs, column) ? rs.getBigDecimal(column) : null;
    }

    private boolean hasColumn(ResultSet rs, String column) {
        try {
            rs.findColumn(column);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void closeQuietly(ResultSet rs) {
        if (rs == null) {
            return;
        }

        try {
            rs.close();
        } catch (Exception ignored) {
        }
    }

    public String getHuellaPreparacionAutorizacion(int id) throws Exception {
        Connection con = null;
        try {
            con = ConnectionHelper.getConnection();
            return getHuellaPreparacionAutorizacion(con, id);
        } finally { ConnectionHelper.cerrar(con); }
    }

    public String getHuellaPreparacionAutorizacion(Connection con, int id) throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_huella_autorizacion(?)");
            stmt.setInt(1, id);
            rs = stmt.executeQuery();
            if (!rs.next()) throw new Exception("No se pudo comprobar la preparacion documental del correo.");
            String huella = rs.getString("huella");
            if (huella == null || huella.length() != 32) {
                throw new Exception("La comprobacion documental del correo no es valida.");
            }
            return huella;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    public Map<String, Object> getContextoPedidoAutorizacion(
            int idRequerimientoCompra, int idPrestador) throws Exception {
        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_pedido_autorizacion(?, ?)");
            stmt.setInt(1, idRequerimientoCompra);
            stmt.setInt(2, idPrestador);
            rs = stmt.executeQuery();
            if (!rs.next()) return null;
            Map<String, Object> fila = new HashMap<String, Object>();
            fila.put("id_requerimiento", getInteger(rs, "id_requerimiento"));
            fila.put("id_prestador", getInteger(rs, "id_prestador"));
            fila.put("estado_envio", rs.getString("estado_envio"));
            fila.put("intentos", getInteger(rs, "intentos"));
            fila.put("tiene_pedido", Boolean.valueOf(rs.getBoolean("tiene_pedido")));
            return fila;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public RequerimientoCompraPedidoCotizacion
    getPedidoCotizacionPrestador(
            int idRequerimientoCompra,
            int idPrestador)
            throws Exception {

        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;

        try {
            con =
                    ConnectionHelper.getConnection();

            stmt =
                    con.prepareStatement(
                            "SELECT * FROM compras.consulta_pedido_cotizacion(?, ?, ?, ?)"
                    );

            stmt.setInt(
                    1,
                    idRequerimientoCompra
            );

            stmt.setInt(
                    2,
                    idPrestador
            );
            String estadosEnvio = ConfiguracionComprasHelper.leerObligatoria(ConfiguracionComprasHelper.CONFIG_ESTADOS_ENVIO, con);
            stmt.setString(3, ConfiguracionComprasHelper.resolverEstadoEnvio("ENVIADO", estadosEnvio));
            stmt.setString(4, ConfiguracionComprasHelper.resolverEstadoEnvio("COTIZADO", estadosEnvio));

            rs =
                    stmt.executeQuery();

            return rs.next()
                    ? mapPedidoCotizacion(
                    rs
            )
                    : null;

        } finally {
            closeQuietly(
                    rs
            );

            ConnectionHelper.cerrar(
                    stmt,
                    con
            );
        }
    }

    private RequerimientoCompraPedidoCotizacion
    mapPedidoCotizacion(
            ResultSet rs)
            throws Exception {

        RequerimientoCompraPedidoCotizacion documento =
                new RequerimientoCompraPedidoCotizacion();

        documento.setIdRequerimiento(
                getInteger(
                        rs,
                        "id_requerimiento"
                )
        );

        documento.setIdPrestador(
                getInteger(
                        rs,
                        "id_prestador"
                )
        );

        documento.setIntento(
                getInteger(
                        rs,
                        "intento"
                )
        );

        documento.setDlGroupId(
                getLong(
                        rs,
                        "dl_group_id"
                )
        );

        documento.setDlFolderId(
                getLong(
                        rs,
                        "dl_folder_id"
                )
        );

        documento.setDlFileEntryId(
                getLong(
                        rs,
                        "dl_file_entry_id"
                )
        );

        documento.setDlFileUuid(
                getString(
                        rs,
                        "dl_file_uuid"
                )
        );

        documento.setNombreOriginal(
                getString(
                        rs,
                        "nombre_original"
                )
        );

        documento.setNombrePersistido(
                getString(
                        rs,
                        "nombre_persistido"
                )
        );

        documento.setTitulo(
                getString(
                        rs,
                        "titulo"
                )
        );

        if (hasColumn(
                rs,
                "alta_fecha"
        )) {

            documento.setAltaFecha(
                    rs.getTimestamp(
                            "alta_fecha"
                    )
            );
        }

        documento.setAltaUsr(
                getString(
                        rs,
                        "alta_usr"
                )
        );

        return documento;
    }
    public List<SectorNomencladorCompra> getConfiguracionNomenclador(
            int idSector, Integer idTipoPrestacion) throws Exception {
        Connection con = null;
        try {
            con = ConnectionHelper.getConnection();
            return ar.com.ospim.compras.requerimientos.helper.NomencladorCompraBusquedaHelper
                    .resolverConfiguracion(idSector, idTipoPrestacion,
                            listarSectores(con), listarTiposPrestacion(con),
                            listarAsociacionesNomenclador(con, idSector));
        } finally {
            ConnectionHelper.cerrar(con);
        }
    }

    public List<Integer> listarSectoresNomenclador() throws Exception {
        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<Integer> resultado = new ArrayList<Integer>();
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement(
                    "SELECT * FROM compras.consulta_sectores_nomenclador()");
            rs = stmt.executeQuery();
            while (rs.next()) {
                resultado.add(Integer.valueOf(rs.getInt("id_sector")));
            }
            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public List<Nomenclador> buscarNomencladores(
            int idSector, Integer idTipoPrestacion,
            String descripcion, String codigo,
            List<Integer> troqueles) throws Exception {
        // Adaptador de compatibilidad: la decision funcional reside en el Helper.
        return ar.com.ospim.compras.requerimientos.helper.NomencladorCompraBusquedaHelper
                .buscarConfigurados(idSector, idTipoPrestacion, descripcion, codigo, troqueles);
    }


    public String getConfiguracionCompra(String clave) throws Exception {
        String fijo = ConfiguracionComprasHelper.getValorFijo(clave);
        if (fijo != null) {
            return fijo;
        }
        Connection con = null;
        try {
            con = ConnectionHelper.getConnection();
            return getConfiguracionCompra(clave, con);
        } finally {
            ConnectionHelper.cerrar(con);
        }
    }

    /** Resuelve el contrato fijo o lee el parametro operativo sin cerrar la conexion. */
    public String getConfiguracionCompra(String clave, Connection con)
            throws Exception {
        String fijo = ConfiguracionComprasHelper.getValorFijo(clave);
        if (fijo != null) {
            return fijo;
        }
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_configuracion(?)");
            stmt.setString(1, clave);
            rs = stmt.executeQuery();
            if (!rs.next()) {
                return null;
            }
            String valor = rs.getString("valor");
            if (rs.next()) {
                throw new java.sql.SQLException(
                        "La configuracion de Compras tiene una clave duplicada: " + clave);
            }
            return valor;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    /** Cabecera por referencias y detalle del evento para la edicion bloqueada, en la misma conexion. */
    public RequerimientoCompra getRequerimientoPersistido(Connection con,
            int idRequerimientoCompra) throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        RequerimientoCompra requerimiento = null;
        try {
            stmt = con.prepareStatement(CONSULTA_CABECERA);
            stmt.setInt(1, idRequerimientoCompra);
            Map<String, String> estadosDescripciones = leerDescripcionesEstados(con);
            rs = stmt.executeQuery();
            if (rs.next()) {
                requerimiento = mapRequerimiento(rs, estadosDescripciones);
                requerimiento.setObservacionInterna(rs.getString("observacion_interna"));
                requerimiento.setMotivoBaja(rs.getString("motivo_baja"));
                requerimiento.setEmpresaReabiertaPorOrden(rs.getBoolean("empresa_reabierta_oc"));
            }
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt);
        }
        if (requerimiento != null) {
            requerimiento.setDetalles(getDetallesPersistidos(con, idRequerimientoCompra));
        }
        return requerimiento;
    }

    public List<RequerimientoCompraDetalle> getDetallesPersistidos(Connection con,
            int idRequerimientoCompra) throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<RequerimientoCompraDetalle> resultado = new ArrayList<RequerimientoCompraDetalle>();
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_detalle_persistido(?)");
            stmt.setInt(1, idRequerimientoCompra);
            rs = stmt.executeQuery();
            while (rs.next()) {
                resultado.add(mapDetalle(rs));
            }
            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    public RequerimientoCompra getRequerimientoCompra(Connection con,
            int idRequerimientoCompra) throws Exception {
        RequerimientoCompra requerimiento = getCabeceraRequerimiento(con, idRequerimientoCompra);
        if (requerimiento != null) {
            requerimiento.setDetalles(getDetalles(con, idRequerimientoCompra));
        }
        return requerimiento;
    }

    public RequerimientoCompra getCabeceraRequerimiento(Connection con,
            int idRequerimientoCompra) throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            stmt = con.prepareStatement(CONSULTA_CABECERA);
            stmt.setInt(1, idRequerimientoCompra);
            Map<String, String> estadosDescripciones = leerDescripcionesEstados(con);
            rs = stmt.executeQuery();
            if (!rs.next()) {
                return null;
            }
            RequerimientoCompra requerimiento = mapRequerimiento(rs, estadosDescripciones);
            requerimiento.setObservacionInterna(rs.getString("observacion_interna"));
            requerimiento.setMotivoBaja(rs.getString("motivo_baja"));
            requerimiento.setEmpresaReabiertaPorOrden(rs.getBoolean("empresa_reabierta_oc"));
            return requerimiento;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    public List<RequerimientoCompraDetalle> getDetalles(Connection con,
            int idRequerimientoCompra) throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<RequerimientoCompraDetalle> resultado = new ArrayList<RequerimientoCompraDetalle>();
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_detalle_requerimiento(?)");
            stmt.setInt(1, idRequerimientoCompra);
            rs = stmt.executeQuery();
            while (rs.next()) {
                resultado.add(mapDetalle(rs));
            }
            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    public List<RequerimientoCompraSector> listarSectores(Connection con)throws Exception {
        return NomencladorCompraBusquedaHelper.filtrarSectoresSeleccionables(listarCatalogoSectores(con),
                getConfiguracionCompra("COMPRAS_SECTORES_NO_SELECCIONABLES",con));
    }

    public List<Map<String,Object>> listarCatalogoSectores(Connection con)throws Exception {
        PreparedStatement stmt=null;ResultSet rs=null;
        List<Map<String,Object>> catalogo=new ArrayList<Map<String,Object>>();
        try{
            stmt=con.prepareStatement("SELECT * FROM compras.consulta_catalogo_sectores()");
            rs=stmt.executeQuery();
            while(rs.next()){
                Map<String,Object> fila=new HashMap<String,Object>();fila.put("id",getInteger(rs,"id_sector"));
                fila.put("descripcion",getString(rs,"descripcion"));fila.put("requiere_afiliado",Boolean.valueOf(rs.getBoolean("requiere_afiliado")));
                fila.put("activo",Boolean.valueOf(rs.getBoolean("activo")));fila.put("baja",rs.getTimestamp("baja_fecha"));catalogo.add(fila);
            }
        }finally{closeQuietly(rs);ConnectionHelper.cerrar(stmt);}
        return catalogo;
    }

    public List<TipoPrestacionCompra> listarTiposPrestacion(Connection con) throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<TipoPrestacionCompra> resultado = new ArrayList<TipoPrestacionCompra>();
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_catalogo_tipos_prestacion()");
            rs = stmt.executeQuery();
            while (rs.next()) {
                TipoPrestacionCompra tipo = new TipoPrestacionCompra();
                tipo.setId(getInteger(rs, "id_tipo_prestacion"));
                tipo.setDescripcion(getString(rs, "descripcion"));
                tipo.setIdSector(getInteger(rs, "id_sector"));
                tipo.setSectorDescripcion(getString(rs, "sector_descripcion"));
                resultado.add(tipo);
            }
            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    public List<SectorNomencladorCompra> listarAsociacionesNomenclador(int idSector)
            throws Exception {
        Connection con = null;
        try {
            con = ConnectionHelper.getConnection();
            return listarAsociacionesNomenclador(con, idSector);
        } finally {
            ConnectionHelper.cerrar(con);
        }
    }

    public List<SectorNomencladorCompra> listarAsociacionesNomenclador(Connection con,
            int idSector) throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<SectorNomencladorCompra> resultado = new ArrayList<SectorNomencladorCompra>();
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_asociaciones_nomenclador(?)");
            stmt.setInt(1, idSector);
            rs = stmt.executeQuery();
            while (rs.next()) {
                resultado.add(SectorNomencladorCompra.getMapping(rs));
            }
            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    public Nomenclador obtenerNomencladorCanonico(int idPrestacion) throws Exception {
        Connection con = null;
        try {
            con = ConnectionHelper.getConnection();
            return obtenerNomencladorCanonico(con, idPrestacion);
        } finally {
            ConnectionHelper.cerrar(con);
        }
    }

    public Nomenclador obtenerNomencladorCanonico(Connection con, int idPrestacion)
            throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM autorizaciones.busca_nomenclador_por_id(?)");
            stmt.setInt(1, idPrestacion);
            rs = stmt.executeQuery();
            return rs.next() ? Nomenclador.getMapping(rs) : null;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    public List<Nomenclador> buscarNomencladoresCandidatos(Integer idTipo,
            String descripcion, String codigo) throws Exception {
        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<Nomenclador> resultado = new ArrayList<Nomenclador>();
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT * FROM autorizaciones.busca_nomenclador(?,?,NULL,?,FALSE,NULL)");
            if (idTipo == null) {
                stmt.setNull(1, Types.INTEGER);
            } else {
                stmt.setInt(1, idTipo.intValue());
            }
            stmt.setString(2, WebKeysCompras.trimToNull(descripcion));
            stmt.setString(3, WebKeysCompras.trimToNull(codigo));
            rs = stmt.executeQuery();
            while (rs.next()) {
                resultado.add(Nomenclador.getMapping(rs));
            }
            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public boolean existeRequerimientoDuplicado(Connection con,String cuil,int integrante,
            int prestacion,java.util.Date fecha,int excluir)throws Exception {
        return NomencladorCompraBusquedaHelper.existeRequerimientoDuplicado(con,cuil,integrante,prestacion,fecha,excluir);
    }

    public List<Map<String,Object>> listarDatosDuplicado(Connection con,String cuil,int integrante,int prestacion)throws Exception {
        PreparedStatement stmt=null;ResultSet rs=null;
        List<Map<String,Object>> filas=new ArrayList<Map<String,Object>>();
        try{
            stmt=con.prepareStatement("SELECT * FROM compras.consulta_datos_duplicado(?, ?, ?)");
            stmt.setString(1,cuil);stmt.setInt(2,integrante);stmt.setInt(3,prestacion);rs=stmt.executeQuery();
            while(rs.next()){
                Map<String,Object> f=new HashMap<String,Object>();int valor_id_requerimiento=rs.getInt("id_requerimiento");f.put("id_requerimiento",rs.wasNull()?null:Integer.valueOf(valor_id_requerimiento));
                int valor_estado=rs.getInt("estado");f.put("estado",rs.wasNull()?null:Integer.valueOf(valor_estado));f.put("requerimiento_baja",rs.getTimestamp("requerimiento_baja"));
                f.put("cuil",rs.getString("afiliado_cuil_titular"));int valor_integrante=rs.getInt("afiliado_int");f.put("integrante",rs.wasNull()?null:Integer.valueOf(valor_integrante));
                f.put("tipo_item",rs.getString("tipo_item"));int valor_id_prestacion=rs.getInt("id_prestacion");f.put("id_prestacion",rs.wasNull()?null:Integer.valueOf(valor_id_prestacion));
                f.put("detalle_baja",rs.getTimestamp("detalle_baja"));int valor_tipo_documento=rs.getInt("tipo_documento");f.put("tipo_documento",rs.wasNull()?null:Integer.valueOf(valor_tipo_documento));
                f.put("fecha_documento",rs.getDate("fecha_documento"));f.put("documento_baja",rs.getTimestamp("documento_baja"));filas.add(f);
            }return filas;
        }finally{closeQuietly(rs);ConnectionHelper.cerrar(stmt);}
    }

    public List<RequerimientoCompraPresupuesto> listarOrdenesMedicas(
            Connection con, int idRequerimientoCompra) throws Exception {

        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<RequerimientoCompraPresupuesto> resultado =
                new ArrayList<RequerimientoCompraPresupuesto>();

        try {
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_ordenes_medicas(?)");
            stmt.setInt(1, idRequerimientoCompra);
            rs = stmt.executeQuery();

            while (rs.next()) {
                resultado.add(mapPresupuesto(rs));
            }

            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    public List<RequerimientoCompraPresupuesto> listarPresupuestos(
            Connection con, int idRequerimientoCompra) throws Exception {

        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<RequerimientoCompraPresupuesto> resultado =
                new ArrayList<RequerimientoCompraPresupuesto>();

        try {
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_documentos(?, ?)");
            stmt.setInt(1, idRequerimientoCompra);
            stmt.setInt(2, 1);
            rs = stmt.executeQuery();

            while (rs.next()) {
                resultado.add(mapPresupuesto(rs));
            }

            return resultado;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    public RequerimientoCompraPresupuesto bloquearDocumento(Connection con,
            int idRequerimiento, int idDocumento) throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.bloquear_documento_consulta(?, ?)");
            stmt.setInt(1, idRequerimiento);
            stmt.setInt(2, idDocumento);
            rs = stmt.executeQuery();
            if (!rs.next()) {
                return null;
            }
            return rs.getInt("tipo_documento") == RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_COTIZACION_EMPRESA
                    ? mapCotizacionEmpresa(rs) : mapPresupuesto(rs);
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    public List<RequerimientoCompraPresupuesto> listarDocumentos(Connection con,
            int idRequerimiento, int tipoDocumento) throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<RequerimientoCompraPresupuesto> documentos = new ArrayList<RequerimientoCompraPresupuesto>();
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_documentos(?, ?)");
            stmt.setInt(1, idRequerimiento);
            stmt.setInt(2, tipoDocumento);
            rs = stmt.executeQuery();
            while (rs.next()) {
                documentos.add(tipoDocumento == RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_COTIZACION_EMPRESA
                        ? mapCotizacionEmpresa(rs) : mapPresupuesto(rs));
            }
            return documentos;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    public List<Empresa> buscarEmpresasCotizacion(Connection con, String cuit,
            String descripcion, String sucursal, int limite) throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<Empresa> empresas = new ArrayList<Empresa>();
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.consulta_empresas_cotizacion(?, ?, ?, ?)");
            stmt.setString(1, cuit);
            stmt.setString(2, descripcion);
            stmt.setString(3, sucursal);
            stmt.setInt(4, limite);
            rs = stmt.executeQuery();
            while (rs.next()) {
                empresas.add(new Empresa(rs.getString("cuit"), rs.getString("sucursal"), rs.getString("razon_soc")));
            }
            return empresas;
        } finally {
            closeQuietly(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }
}
