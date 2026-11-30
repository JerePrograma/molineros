package ar.com.ospim.compras.requerimientos.service;

import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.helper.EditarRequerimientoCompraHelper;
import ar.com.ospim.autorizaciones.beans.Nomenclador;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraSector;
import ar.com.ospim.compras.requerimientos.beans.SectorNomencladorCompra;
import ar.com.ospim.compras.requerimientos.beans.TipoPrestacionCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.documentos.DocumentoComprasCreado;
import ar.com.ospim.compras.requerimientos.documentos.OrdenMedicaValidada;
import ar.com.ospim.util.ConnectionHelper;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * Persistencia de edición de Requerimientos de Compra.
 *
 * Sólo abre/cierra conexiones, invoca funciones PostgreSQL, parametriza
 * valores y recupera los resultados técnicos de esas funciones.
 */
public class EditarRequerimientoCompraServiceImpl {

    public Transaccion abrirTransaccion() throws Exception {
        Connection con = ConnectionHelper.getConnectionForTransaction();

        if (con == null) {
            throw new SQLException(
                    "No se obtuvo una conexión transaccional para Compras."
            );
        }

        return new Transaccion(this, con);
    }

    public int guardarRequerimientoCompra(RequerimientoCompra r, String usuario) throws Exception {
        return new EditarRequerimientoCompraHelper().guardarRequerimientoCompra(r, usuario);
    }

    public int guardarRequerimientoCompra(Connection con, RequerimientoCompra r, String usuario) throws Exception {
        return guardarRequerimientoCompra(con, r, usuario, false);
    }

    private int guardarRequerimientoCompra(Connection con, RequerimientoCompra r, String usuario,
            boolean actualizarAfiliado) throws Exception {
        usuario = resolverUsuarioAuditoria(con, usuario);
        PreparedStatement stmt=null; ResultSet rs=null;
        try {
            if (r.getIdRequerimientoCompra() <= 0) {
                stmt=con.prepareStatement("SELECT * FROM compras.insertar_cabecera_requerimiento(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
                stmt.setInt(1,r.getEstado()); setNullableInteger(stmt,2,r.getIdSector());
                stmt.setString(3,r.getAfiliadoCuilTitular());setNullableInteger(stmt,4,r.getAfiliadoInt());
                setNullableInteger(stmt,5,r.getCargoOspim());setNullableInteger(stmt,6,r.getCargoTercerizadora());
                stmt.setString(7,r.getIdTercerizadora());stmt.setBoolean(8,r.isRecupero());stmt.setBoolean(9,r.isSurge());
                stmt.setBoolean(10,r.isLegales());stmt.setString(11,r.getObservaciones());stmt.setString(12,usuario);
                stmt.setString(13,r.getObservacionInterna());
            } else {
                stmt = con.prepareStatement(actualizarAfiliado
                        ? "SELECT * FROM compras.reasignar_cabecera_requerimiento(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"
                        : "SELECT * FROM compras.actualizar_cabecera_requerimiento(?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
                setNullableInteger(stmt,1,r.getCargoOspim());setNullableInteger(stmt,2,r.getCargoTercerizadora());stmt.setString(3,r.getIdTercerizadora());
                stmt.setBoolean(4,r.isRecupero());stmt.setBoolean(5,r.isSurge());stmt.setString(6,r.getObservaciones());
                stmt.setString(7,r.getObservacionInterna());stmt.setString(8,usuario);
                int indice=9;
                if(actualizarAfiliado){
                    stmt.setString(indice++,r.getAfiliadoCuilTitular());setNullableInteger(stmt,indice++,r.getAfiliadoInt());
                }
                stmt.setInt(indice++,r.getIdRequerimientoCompra());stmt.setInt(indice,r.getEstado());
            }
            rs=stmt.executeQuery();return rs.next()?rs.getInt(1):0;
        } finally {cerrar(rs);ConnectionHelper.cerrar(stmt);}
    }

    public int registrarOrdenMedica(Connection con,int id,OrdenMedicaValidada orden,
            DocumentoComprasCreado documento,String usuario)throws Exception {
        return ar.com.ospim.compras.requerimientos.documentos.DocumentoLibraryComprasHelper.registrarOrdenMedicaEnTransaccion(
                new EditarRequerimientoCompraServiceUtil.Transaccion(new Transaccion(this,con)),id,orden,documento,usuario);
    }

    public int guardarObservacionInterna(int id,String observacion,String usuario)throws Exception {
        return new EditarRequerimientoCompraHelper().guardarObservacionInterna(id,observacion,usuario);
    }

    public int corregirItem(RequerimientoCompraDetalle detalle, String usuario) throws Exception {
        return new ar.com.ospim.compras.requerimientos.helper.EditarRequerimientoCompraHelper()
                .corregirItem(detalle, usuario);
    }

    private int corregirItem(Connection con, RequerimientoCompraDetalle detalle,
            String usuario) throws Exception {
        usuario = resolverUsuarioAuditoria(con, usuario);
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.corregir_detalle_activo(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
            stmt.setString(1, detalle.getTipoItemNormalizado());
            stmt.setInt(2, detalle.getIdPrestacionInt());
            if (detalle.getIdTipoPrestacion() == null) stmt.setNull(3, Types.INTEGER);
            else stmt.setInt(3, detalle.getIdTipoPrestacion().intValue());
            stmt.setInt(4, detalle.getCantidad().intValue());
            stmt.setBigDecimal(5, detalle.getPrecioTotalEstimadoInformado());
            stmt.setInt(6, detalle.getIdTipoNomencladorInt());
            stmt.setString(7, detalle.getCodigoNomenclador());
            stmt.setString(8, detalle.getDescripcionNomenclador());
            stmt.setString(9, usuario);
            stmt.setInt(10, detalle.getIdInt());
            stmt.setInt(11, detalle.getIdRequerimientoCompra());
            rs = stmt.executeQuery();
            return rs.next() ? rs.getInt(1) : 0;
        } finally {
            cerrar(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    public int guardarDetalle(RequerimientoCompraDetalle d, String usuario) throws Exception {
        return new EditarRequerimientoCompraHelper().guardarDetalle(d,usuario);
    }

    private int guardarDetalle(Connection con, RequerimientoCompraDetalle d, String usuario) throws Exception {
        usuario = resolverUsuarioAuditoria(con, usuario);
        PreparedStatement stmt=null;ResultSet rs=null;
        try {
            if(d.getIdInt()<=0) {
                stmt=con.prepareStatement("SELECT * FROM compras.insertar_detalle_requerimiento(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
            } else {
                stmt=con.prepareStatement("SELECT * FROM compras.actualizar_detalle_requerimiento(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
            }
            stmt.setInt(1,d.getIdRequerimientoCompra());stmt.setString(2,d.getTipoItem());setNullableInteger(stmt,3,d.getIdTipoPrestacion());
            setNullableInteger(stmt,4,d.getIdPrestacion());setNullableInteger(stmt,5,d.getIdTipoNomenclador());stmt.setString(6,d.getCodigoNomenclador());
            stmt.setString(7,d.getDescripcionNomenclador());setNullableInteger(stmt,8,d.getIdMedicamento());setNullableInteger(stmt,9,d.getTroquel());
            stmt.setString(10,d.getNombreMedicamento());setNullableInteger(stmt,11,d.getCantidad());stmt.setString(12,d.getObservaciones());stmt.setString(13,usuario);
            if(d.getIdInt()>0){stmt.setInt(14,d.getIdInt());stmt.setInt(15,d.getIdRequerimientoCompra());}
            rs=stmt.executeQuery();return rs.next()?rs.getInt(1):0;
        } finally {cerrar(rs);ConnectionHelper.cerrar(stmt);}
    }

    public void borrarDetalle(int detalle,String usuario)throws Exception {
        Connection con=null;PreparedStatement stmt=null;ResultSet rs=null;int id=0;
        try{
            con=ConnectionHelper.getConnection();
            stmt=con.prepareStatement("SELECT * FROM compras.requerimiento_de_detalle_activo(?)");
            stmt.setInt(1,detalle);rs=stmt.executeQuery();if(rs.next())id=rs.getInt(1);
        }finally{cerrar(rs);ConnectionHelper.cerrar(stmt,con);}
        new EditarRequerimientoCompraHelper().borrarDetalle(id,detalle,usuario);
    }

    public void borrarRequerimientoCompra(
            int idRequerimientoCompra,
            String usuario) throws Exception {

        anularRequerimiento(
                idRequerimientoCompra,
                "",
                usuario
        );
    }

    public void anularRequerimiento(int id,String motivo,String usuario)throws Exception {
        new EditarRequerimientoCompraHelper().anularRequerimiento(id,motivo,usuario);
    }

    public void cambiarEstado(int id,int estado,String usuario)throws Exception {
        new EditarRequerimientoCompraHelper().cambiarEstado(id,estado,usuario);
    }

    public void cambiarEstado(Connection con,int id,int estado,String usuario)throws Exception {
        new EditarRequerimientoCompraHelper().cambiarEstadoEnTransaccion(
            new EditarRequerimientoCompraServiceUtil.Transaccion(new Transaccion(this,con)),id,estado,usuario);
    }

    public int guardarCotizacion(
            int idRequerimientoCompra,
            Integer[] idsDetalle,
            BigDecimal[] preciosUnitarios,
            Integer idPrestadorAdjudicado,
            String usuario) throws Exception {

        return guardarCotizacion(
                idRequerimientoCompra,
                construirArrayEnterosPostgreSql(idsDetalle),
                construirArrayNumericosPostgreSql(preciosUnitarios),
                "{}",
                idPrestadorAdjudicado,
                null,
                usuario
        );
    }

    public int guardarCotizacion(
            int idRequerimientoCompra,
            Integer[] idsDetalle,
            BigDecimal[] preciosUnitarios,
            Integer[] idsDetalleEliminados,
            Integer idPrestadorAdjudicado,
            boolean surge,
            String usuario) throws Exception {

        return guardarCotizacion(
                idRequerimientoCompra,
                construirArrayEnterosPostgreSql(idsDetalle),
                construirArrayNumericosPostgreSql(preciosUnitarios),
                construirArrayEnterosPostgreSql(idsDetalleEliminados),
                idPrestadorAdjudicado,
                Boolean.valueOf(surge),
                usuario
        );
    }

    public int guardarCotizacion(int id,String ids,String precios,String eliminados,
            Integer prestador,Boolean surge,String usuario)throws Exception {
        return new EditarRequerimientoCompraHelper().guardarCotizacionPersistida(id,ids,precios,eliminados,prestador,surge,usuario);
    }

    public int registrarPresupuesto(RequerimientoCompraPresupuesto presupuesto,String usuario)throws Exception {
        return new ar.com.ospim.compras.requerimientos.helper.PresupuestoCompraHelper()
                .registrarAsociacionConTransaccionPropia(presupuesto,usuario);
    }





    public boolean darDeBajaPresupuesto(int doc,int id,String usuario)throws Exception {
        return new ar.com.ospim.compras.requerimientos.helper.PresupuestoCompraHelper()
                .cambiarAsociacionConTransaccionPropia(id,doc,false,usuario,false);
    }

    public boolean reactivarPresupuesto(int doc,int id)throws Exception {
        return new ar.com.ospim.compras.requerimientos.helper.PresupuestoCompraHelper()
                .cambiarAsociacionConTransaccionPropia(id,doc,true,null,false);
    }

    public boolean darDeBajaCotizacionEmpresa(int doc,int id,String usuario)throws Exception {
        return new ar.com.ospim.compras.requerimientos.helper.PresupuestoCompraHelper()
                .cambiarAsociacionConTransaccionPropia(id,doc,false,usuario,true);
    }

    public boolean reactivarCotizacionEmpresa(int doc,int id)throws Exception {
        return new ar.com.ospim.compras.requerimientos.helper.PresupuestoCompraHelper()
                .cambiarAsociacionConTransaccionPropia(id,doc,true,null,true);
    }

    public int confirmarEnvioACotizar(int id,String usuario)throws Exception {
        return new ar.com.ospim.compras.requerimientos.helper.NotificarCotizacionPrestadorHelper().confirmarEnvioACotizarJava(id,usuario);
    }

    public int confirmarOrdenCompra(int id,String usuario)throws Exception {
        return new EditarRequerimientoCompraHelper().pasarAOrdenCompra(id,usuario);
    }

    public void guardarEmpresaAdjudicada(int idRequerimiento, String cuit, String sucursal, String usuario) throws Exception {
        new ar.com.ospim.compras.requerimientos.helper.PresupuestoCompraHelper()
                .guardarEmpresaAdjudicada(idRequerimiento, cuit, sucursal, usuario);
    }

    private void guardarEmpresaAdjudicada(Connection con, int idRequerimiento,
            String cuit, String sucursal, String usuario) throws Exception {
        new ar.com.ospim.compras.requerimientos.helper.PresupuestoCompraHelper().guardarEmpresaAdjudicadaEnTransaccion(
                new EditarRequerimientoCompraServiceUtil.Transaccion(new Transaccion(this, con)),
                idRequerimiento, cuit, sucursal, usuario);
    }

    public void guardarEmpresaAdjudicada(int idRequerimiento, int idPresupuesto, String usuario) throws Exception {
        new ar.com.ospim.compras.requerimientos.helper.PresupuestoCompraHelper()
                .guardarEmpresaAdjudicada(idRequerimiento, idPresupuesto, usuario);
    }

    private void guardarEmpresaAdjudicada(Connection con, int idRequerimiento,
            int idPresupuesto, String usuario) throws Exception {
        new ar.com.ospim.compras.requerimientos.helper.PresupuestoCompraHelper().guardarEmpresaAdjudicadaEnTransaccion(
                new EditarRequerimientoCompraServiceUtil.Transaccion(new Transaccion(this, con)),
                idRequerimiento, idPresupuesto, usuario);
    }

    public void completarEmpresaCotizacion(int id,int doc,String cuit,String sucursal,String usuario)throws Exception {
        new ar.com.ospim.compras.requerimientos.helper.PresupuestoCompraHelper().completarEmpresaCotizacion(id,doc,cuit,sucursal,usuario);
    }

    public void editarEmpresaCotizacion(int id,int doc,String nombre,String cuit,String sucursal,String usuario)throws Exception {
        new ar.com.ospim.compras.requerimientos.helper.PresupuestoCompraHelper().editarEmpresaCotizacion(id,doc,nombre,cuit,sucursal,usuario);
    }

    private boolean tieneCreacionReclamoPrestacional(
            Connection con, int idRequerimiento) throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.buscar_vinculo_rp_para_edicion(?)");
            stmt.setInt(1, idRequerimiento);
            rs = stmt.executeQuery();
            return rs.next();
        } finally {
            cerrar(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    private boolean tieneOrdenCompra(Connection con, int idRequerimiento) throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.buscar_orden_para_edicion(?)");
            stmt.setInt(1, idRequerimiento);
            rs = stmt.executeQuery();
            return rs.next();
        } finally {
            cerrar(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    private void bloquearRequerimientoYDetalles(
            Connection con, int idRequerimiento) throws Exception {
        PreparedStatement stmt = con.prepareStatement("SELECT * FROM compras.bloquear_requerimiento_y_detalles(?)");
        try {
            stmt.setInt(1, idRequerimiento);
            stmt.execute();
        } finally {
            ConnectionHelper.cerrar(stmt);
        }
    }

    private void registrarReasignacionAfiliado(Connection con,RequerimientoCompra anterior,
            RequerimientoCompra nuevo,String usuario)throws Exception {
        usuario=resolverUsuarioAuditoria(con,usuario);
        PreparedStatement stmt=null;
        try{
            stmt=con.prepareStatement("SELECT * FROM compras.insertar_historial_reasignacion(?, ?, ?, ?, ?, ?)");
            stmt.setInt(1,nuevo.getIdRequerimientoCompra());
            stmt.setString(2,anterior.getAfiliadoCuilTitular());setNullableInteger(stmt,3,anterior.getAfiliadoInt());
            stmt.setString(4,nuevo.getAfiliadoCuilTitular());setNullableInteger(stmt,5,nuevo.getAfiliadoInt());
            stmt.setString(6,usuario);
            if(FuncionesComprasJdbc.leerFilasAfectadas(stmt)!=1)throw new SQLException("No se pudo registrar la reasignacion del afiliado.");
        }finally{ConnectionHelper.cerrar(stmt);}
    }

    private boolean tieneAsociacionesAfiliado(Connection con,int id)throws Exception {
        PreparedStatement stmt=null;ResultSet rs=null;
        try{
            stmt=con.prepareStatement("SELECT * FROM compras.tiene_asociaciones_afiliado(?)");
            stmt.setInt(1,id);
            rs=stmt.executeQuery();
            if(!rs.next())throw new SQLException("No se pudieron verificar las asociaciones del requerimiento.");
            boolean tieneAsociaciones=rs.getBoolean(1);
            if(rs.wasNull())throw new SQLException("No se pudieron verificar las asociaciones del requerimiento.");
            return tieneAsociaciones;
        }finally{cerrar(rs);ConnectionHelper.cerrar(stmt);}
    }

    private int guardarConceptoAutomatico(
            Connection con, RequerimientoCompraDetalle detalle,
            String usuario) throws Exception {
        usuario = resolverUsuarioAuditoria(con, usuario);
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.insertar_concepto_automatico(?, ?, ?, ?, ?, ?, ?, ?, ?)");
            stmt.setInt(1, detalle.getIdRequerimientoCompra());
            stmt.setString(2, detalle.getTipoItem());
            setNullableInteger(stmt, 3, detalle.getIdPrestacion());
            setNullableInteger(stmt, 4, detalle.getIdTipoNomenclador());
            stmt.setString(5, detalle.getCodigoNomenclador());
            stmt.setString(6, detalle.getDescripcionNomenclador());
            setNullableInteger(stmt, 7, detalle.getCantidad());
            setNullableInteger(stmt, 8, detalle.getIdTipoPrestacion());
            stmt.setString(9, usuario);
            rs = stmt.executeQuery();
            return rs.next() ? rs.getInt(1) : 0;
        } finally {
            cerrar(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    private int persistirTotalDetalle(
            Connection con, RequerimientoCompraDetalle detalle,
            String usuario) throws Exception {
        usuario = resolverUsuarioAuditoria(con, usuario);
        PreparedStatement stmt = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.actualizar_total_detalle(?, ?, ?, ?)");
            stmt.setBigDecimal(1, detalle.getPrecioTotalEstimadoInformado());
            stmt.setString(2, usuario);
            stmt.setInt(3, detalle.getIdRequerimientoCompra());
            stmt.setInt(4, detalle.getIdInt());
            return FuncionesComprasJdbc.leerFilasAfectadas(stmt);
        } finally {
            ConnectionHelper.cerrar(stmt);
        }
    }

    private Map<Integer, Integer> listarDetallesOmitidosPorAdjudicacion(
            Connection con, int idRequerimiento, int idPrestador) throws Exception {
        Map<Integer, Integer> omitidos = new HashMap<Integer, Integer>();
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.listar_detalles_omitidos_por_adjudicacion(?, ?)");
            stmt.setInt(1, idRequerimiento);
            stmt.setInt(2, idPrestador);
            rs = stmt.executeQuery();
            while (rs.next()) {
                omitidos.put(Integer.valueOf(rs.getInt("id_detalle")), Integer.valueOf(rs.getInt("id_prestacion")));
            }
            return omitidos;
        } finally {
            cerrar(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    private boolean tieneCantidadesAdjudicadas(Connection con, int idRequerimiento) throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.tiene_cantidades_adjudicadas(?)");
            stmt.setInt(1, idRequerimiento);
            rs = stmt.executeQuery();
            if (!rs.next()) throw new SQLException("No se pudo verificar la cantidad adjudicada.");
            boolean adjudicadas = rs.getBoolean(1);
            if (rs.wasNull()) throw new SQLException("No se pudo verificar la cantidad adjudicada.");
            return adjudicadas;
        } finally {
            cerrar(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    private int persistirDetalleAdjudicado(
            Connection con, RequerimientoCompraDetalle detalle,
            String usuario) throws Exception {
        usuario = resolverUsuarioAuditoria(con, usuario);
        PreparedStatement stmt = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.actualizar_detalle_adjudicado(?, ?, ?, ?, ?, ?, ?)");
            stmt.setInt(1, detalle.getCantidad().intValue());
            stmt.setBigDecimal(2, detalle.getPrecioUnitarioEstimado());
            stmt.setBigDecimal(3, detalle.getPrecioTotalEstimadoInformado());
            stmt.setInt(4, detalle.getIdPrestadorInt());
            stmt.setString(5, usuario);
            stmt.setInt(6, detalle.getIdRequerimientoCompra());
            stmt.setInt(7, detalle.getIdInt());
            return FuncionesComprasJdbc.leerFilasAfectadas(stmt);
        } finally {
            ConnectionHelper.cerrar(stmt);
        }
    }

    private int persistirImportesDetalle(
            Connection con, RequerimientoCompraDetalle detalle,
            String usuario) throws Exception {
        usuario = resolverUsuarioAuditoria(con, usuario);
        PreparedStatement stmt = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.actualizar_importes_detalle(?, ?, ?, ?, ?, ?)");
            stmt.setBigDecimal(1, detalle.getPrecioUnitarioEstimado());
            stmt.setBigDecimal(2, detalle.getPrecioTotalEstimadoInformado());
            setNullableInteger(stmt, 3, detalle.getIdPrestador());
            stmt.setString(4, usuario);
            stmt.setInt(5, detalle.getIdRequerimientoCompra());
            stmt.setInt(6, detalle.getIdInt());
            return FuncionesComprasJdbc.leerFilasAfectadas(stmt);
        } finally {
            ConnectionHelper.cerrar(stmt);
        }
    }

    private String construirArrayEnterosPostgreSql(
            Integer[] valores) {

        if (valores == null) {
            return null;
        }

        StringBuilder value = new StringBuilder();
        value.append('{');

        for (int i = 0; i < valores.length; i++) {
            if (i > 0) {
                value.append(',');
            }

            Integer actual = valores[i];
            value.append(
                    actual != null
                            ? actual.toString()
                            : "NULL"
            );
        }

        value.append('}');
        return value.toString();
    }

    private String construirArrayNumericosPostgreSql(
            BigDecimal[] valores) {

        if (valores == null) {
            return null;
        }

        StringBuilder value = new StringBuilder();
        value.append('{');

        for (int i = 0; i < valores.length; i++) {
            if (i > 0) {
                value.append(',');
            }

            BigDecimal actual = valores[i];
            value.append(
                    actual != null
                            ? actual.toPlainString()
                            : "NULL"
            );
        }

        value.append('}');
        return value.toString();
    }


    private List<Integer> bloquearPrestacionesComparativaCorreccion(Connection con, int id)
            throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        List<Integer> prestaciones = new java.util.ArrayList<Integer>();
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.bloquear_prestaciones_de_comparativas(?)");
            stmt.setInt(1, id); rs = stmt.executeQuery();
            while (rs.next()) {
                int prestacion = rs.getInt(1);
                prestaciones.add(rs.wasNull() ? null : Integer.valueOf(prestacion));
            }
            return prestaciones;
        } finally { cerrar(rs); ConnectionHelper.cerrar(stmt); }
    }

    private int actualizarReferenciaComparativaCorreccion(Connection con, int requerimiento,
            Integer origen, int destino, String usuario) throws Exception {
        usuario = resolverUsuarioAuditoria(con, usuario);
        PreparedStatement stmt = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.actualizar_referencia_en_comparativas(?, ?, ?, ?)");
            stmt.setInt(1, destino); stmt.setString(2, usuario); stmt.setInt(3, requerimiento);
            if (origen == null) stmt.setNull(4, Types.INTEGER); else stmt.setInt(4, origen.intValue());
            return FuncionesComprasJdbc.leerFilasAfectadas(stmt);
        } finally { ConnectionHelper.cerrar(stmt); }
    }

    private java.util.Map<String, Object> consultarPrestadorCorreccion(Connection con, int id)
            throws Exception {
        PreparedStatement stmt = null; ResultSet rs = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.prestador_para_correccion(?)");
            stmt.setInt(1, id); rs = stmt.executeQuery();
            if (!rs.next()) return null;
            java.util.Map<String, Object> datos = new java.util.HashMap<String, Object>();
            datos.put("id", Integer.valueOf(rs.getInt("id_prestador")));
            datos.put("cuit", rs.getString("cuit")); datos.put("baja", rs.getTimestamp("baja_fecha"));
            datos.put("solicitar", Boolean.valueOf(rs.getBoolean("solicitar_cotizacion")));
            return datos;
        } finally { cerrar(rs); ConnectionHelper.cerrar(stmt); }
    }

    private List<String> listarRubrosPrestadorCorreccion(Connection con, int id) throws Exception {
        PreparedStatement stmt = null; ResultSet rs = null;
        List<String> rubros = new java.util.ArrayList<String>();
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.rubros_prestador_para_correccion(?)");
            stmt.setInt(1, id); rs = stmt.executeQuery();
            while (rs.next()) rubros.add(rs.getString(1));
            return rubros;
        } finally { cerrar(rs); ConnectionHelper.cerrar(stmt); }
    }


    public void marcarEmpresaAdjudicada(Connection con, int idRequerimiento,
            int idPresupuesto, String usuario) throws Exception {
        usuario = resolverUsuarioAuditoria(con, usuario);
        PreparedStatement stmt = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.quitar_adjudicacion_empresas(?)");
            stmt.setInt(1, idRequerimiento); FuncionesComprasJdbc.leerFilasAfectadas(stmt);
            ConnectionHelper.cerrar(stmt); stmt = null;
            if (idPresupuesto > 0) {
                stmt = con.prepareStatement("SELECT * FROM compras.marcar_cotizacion_empresa(?, ?)");
                stmt.setInt(1, idPresupuesto); stmt.setInt(2, idRequerimiento);
                if (FuncionesComprasJdbc.leerFilasAfectadas(stmt) != 1) throw new SQLException("No se pudo marcar la cotizacion adjudicada.");
                ConnectionHelper.cerrar(stmt); stmt = null;
            }
            stmt = con.prepareStatement("SELECT * FROM compras.auditar_edicion_requerimiento(?, ?)");
            stmt.setString(1, usuario); stmt.setInt(2, idRequerimiento);
            if (FuncionesComprasJdbc.leerFilasAfectadas(stmt) != 1) throw new SQLException("No se pudo auditar la adjudicacion de Empresa.");
        } finally { ConnectionHelper.cerrar(stmt); }
    }

    public int insertarDocumento(Connection con, RequerimientoCompraPresupuesto documento,
            String usuario) throws Exception {
        usuario = resolverUsuarioAuditoria(con, usuario);
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.insertar_documento_requerimiento(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
            stmt.setInt(1, documento.getIdRequerimiento().intValue());
            stmt.setInt(2, documento.getTipoDocumento().intValue());
            if (documento.getFechaDocumento() == null) {
                stmt.setNull(3, Types.DATE);
            } else {
                stmt.setDate(3, new java.sql.Date(documento.getFechaDocumento().getTime()));
            }
            stmt.setString(4, documento.getNumeroReceta());
            setNullableInteger(stmt, 5, documento.getIdPrestador());
            stmt.setString(6, documento.getEmpresaCuit());
            stmt.setString(7, documento.getEmpresaSucursal());
            stmt.setString(8, documento.getDescripcionEmpresa());
            stmt.setLong(9, documento.getDlGroupId().longValue());
            stmt.setLong(10, documento.getDlFolderId().longValue());
            stmt.setLong(11, documento.getDlFileEntryId().longValue());
            stmt.setString(12, documento.getDlFileUuid());
            stmt.setString(13, documento.getNombreOriginal());
            stmt.setString(14, documento.getNombrePersistido());
            stmt.setString(15, documento.getTitulo());
            stmt.setString(16, usuario);
            rs = stmt.executeQuery();
            return rs.next() ? rs.getInt(1) : 0;
        } finally {
            cerrar(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    public String bloquearEstadoPrestadorCotizacion(Connection con,
            int idRequerimiento, int idPrestador) throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.bloquear_estado_prestador_cotizacion(?, ?)");
            stmt.setInt(1, idRequerimiento);
            stmt.setInt(2, idPrestador);
            rs = stmt.executeQuery();
            return rs.next() ? rs.getString(1) : null;
        } finally {
            cerrar(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    public boolean actualizarEstadoPrestadorCotizacion(Connection con,
            int idRequerimiento, int idPrestador, String estadoAnterior,
            String estadoNuevo, String usuario) throws Exception {
        usuario = resolverUsuarioAuditoria(con, usuario);
        PreparedStatement stmt = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.actualizar_estado_prestador_cotizacion(?, ?, ?, ?, ?)");
            stmt.setString(1, estadoNuevo);
            stmt.setString(2, usuario);
            stmt.setInt(3, idRequerimiento);
            stmt.setInt(4, idPrestador);
            stmt.setString(5, estadoAnterior);
            return FuncionesComprasJdbc.leerFilasAfectadas(stmt) == 1;
        } finally {
            ConnectionHelper.cerrar(stmt);
        }
    }

    public boolean cambiarBajaDocumento(Connection con, int idRequerimiento,
            int idDocumento, boolean reactivar, boolean limpiarAdjudicacion,
            String usuario) throws Exception {
        usuario = resolverUsuarioAuditoria(con, usuario);
        PreparedStatement stmt = null;
        try {
            if (reactivar) {
                stmt = con.prepareStatement("SELECT * FROM compras.reactivar_documento_requerimiento(?, ?)");
            } else if (limpiarAdjudicacion) {
                stmt = con.prepareStatement("SELECT * FROM compras.bajar_documento_y_adjudicacion(?, ?, ?)");
            } else {
                stmt = con.prepareStatement("SELECT * FROM compras.bajar_documento_requerimiento(?, ?, ?)");
            }
            int posicion = 1;
            if (!reactivar) {
                stmt.setString(posicion++, usuario);
            }
            stmt.setInt(posicion++, idRequerimiento);
            stmt.setInt(posicion, idDocumento);
            return FuncionesComprasJdbc.leerFilasAfectadas(stmt) == 1;
        } finally {
            ConnectionHelper.cerrar(stmt);
        }
    }

    public void bloquearClaveReceta(Connection con, int idRequerimiento,
            java.util.Date fecha, String receta) throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.bloquear_clave_receta(?, ?, ?)");
            stmt.setDate(1, new java.sql.Date(fecha.getTime()));
            stmt.setString(2, receta);
            stmt.setInt(3, idRequerimiento);
            rs = stmt.executeQuery();
            if (!rs.next()) {
                throw new SQLException("No se encontro la cabecera bloqueada para la clave de receta.");
            }
        } finally {
            cerrar(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    public Integer buscarRequerimientoRecetaDuplicada(Connection con,
            int idRequerimiento, java.util.Date fecha, String receta, int estadoExcluido)
            throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.buscar_receta_duplicada(?, ?, ?, ?, ?)");
            stmt.setInt(1, idRequerimiento);
            stmt.setInt(2, RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_ORDEN_MEDICA);
            stmt.setString(3, receta);
            stmt.setDate(4, new java.sql.Date(fecha.getTime()));
            stmt.setInt(5, estadoExcluido);
            rs = stmt.executeQuery();
            return rs.next() ? Integer.valueOf(rs.getInt(1)) : null;
        } finally {
            cerrar(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    public boolean actualizarEmpresaDocumento(Connection con, int idRequerimiento,
            int idDocumento, String nombre, String cuit, String sucursal,
            String usuario) throws Exception {
        usuario = resolverUsuarioAuditoria(con, usuario);
        PreparedStatement stmt = null;
        try {
            stmt = con.prepareStatement("SELECT * FROM compras.actualizar_empresa_documento(?, ?, ?, ?, ?, ?)");
            stmt.setString(1, nombre);
            stmt.setString(2, cuit);
            stmt.setString(3, sucursal);
            stmt.setInt(4, idRequerimiento);
            stmt.setInt(5, idDocumento);
            stmt.setInt(6, RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_COTIZACION_EMPRESA);
            if (FuncionesComprasJdbc.leerFilasAfectadas(stmt) != 1) {
                return false;
            }
            ConnectionHelper.cerrar(stmt);
            stmt = con.prepareStatement("SELECT * FROM compras.auditar_edicion_requerimiento(?, ?)");
            stmt.setString(1, usuario);
            stmt.setInt(2, idRequerimiento);
            if (FuncionesComprasJdbc.leerFilasAfectadas(stmt) != 1) {
                throw new SQLException("No se pudo guardar la auditoria de la Empresa.");
            }
            return true;
        } finally {
            ConnectionHelper.cerrar(stmt);
        }
    }

    public String resolverUsuarioAuditoria(Connection con,String usuario)throws Exception {
        String normalizado=EditarRequerimientoCompraHelper.normalizarUsuarioAuditoria(usuario);
        if(normalizado!=null)return normalizado;
        PreparedStatement stmt=null;ResultSet rs=null;
        try{
            stmt=con.prepareStatement("SELECT * FROM compras.usuario_conexion_compras()");rs=stmt.executeQuery();
            if(!rs.next()||rs.getString(1)==null||rs.getString(1).length()==0)
                throw new SQLException("No se pudo obtener la identidad de auditoria de la conexion.");
            return rs.getString(1);
        }finally{cerrar(rs);ConnectionHelper.cerrar(stmt);}
    }

    private int persistirObservacionInterna(Connection con,int id,int estado,String observacion,String usuario)throws Exception {
        usuario = resolverUsuarioAuditoria(con, usuario);
        PreparedStatement stmt=null;
        try{
            stmt=con.prepareStatement("SELECT * FROM compras.actualizar_observacion_interna(?, ?, ?, ?)");
            stmt.setString(1,observacion);stmt.setString(2,usuario);stmt.setInt(3,id);stmt.setInt(4,estado);return FuncionesComprasJdbc.leerFilasAfectadas(stmt);
        }finally{ConnectionHelper.cerrar(stmt);}
    }

    public int persistirEstado(Connection con,int id,int anterior,int nuevo,String usuario,String motivo,boolean baja)throws Exception {
        usuario = resolverUsuarioAuditoria(con, usuario);
        PreparedStatement stmt=null;
        try {
            stmt = con.prepareStatement(baja
                    ? "SELECT * FROM compras.anular_estado_vigente(?, ?, ?, ?, ?)"
                    : "SELECT * FROM compras.actualizar_estado_vigente(?, ?, ?, ?)");
            stmt.setInt(1, nuevo);
            stmt.setString(2, usuario);
            int i = 3;
            if (baja) stmt.setString(i++, motivo);
            stmt.setInt(i++, id);
            stmt.setInt(i, anterior);
            return FuncionesComprasJdbc.leerFilasAfectadas(stmt);
        }finally{ConnectionHelper.cerrar(stmt);}
    }

    private int persistirSurge(Connection con,int id,int estado,boolean surge,String usuario)throws Exception {
        usuario = resolverUsuarioAuditoria(con, usuario);
        PreparedStatement stmt=null;
        try{
            stmt=con.prepareStatement("SELECT * FROM compras.actualizar_surge_vigente(?, ?, ?, ?)");
            stmt.setBoolean(1,surge);stmt.setString(2,usuario);stmt.setInt(3,id);stmt.setInt(4,estado);return FuncionesComprasJdbc.leerFilasAfectadas(stmt);
        }finally{ConnectionHelper.cerrar(stmt);}
    }

    private int persistirBajaDetalle(Connection con,int id,int detalle,String usuario)throws Exception {
        usuario = resolverUsuarioAuditoria(con, usuario);
        PreparedStatement stmt=null;
        try{
            stmt=con.prepareStatement("SELECT * FROM compras.bajar_detalle_activo(?, ?, ?)");
            stmt.setString(1,usuario);stmt.setInt(2,id);stmt.setInt(3,detalle);return FuncionesComprasJdbc.leerFilasAfectadas(stmt);
        }finally{ConnectionHelper.cerrar(stmt);}
    }

    private java.util.Map<String,Object> obtenerSectorCatalogo(Connection con,int id)throws Exception {
        PreparedStatement stmt=null;ResultSet rs=null;
        try{
            stmt=con.prepareStatement("SELECT * FROM compras.bloquear_sector_para_edicion(?)");
            stmt.setInt(1,id);rs=stmt.executeQuery();if(!rs.next())return null;
            java.util.Map<String,Object> f=new java.util.HashMap<String,Object>();
            f.put("descripcion",rs.getString("descripcion"));f.put("requiere_afiliado",Boolean.valueOf(rs.getBoolean("requiere_afiliado")));
            f.put("activo",Boolean.valueOf(rs.getBoolean("activo")));f.put("baja",rs.getTimestamp("baja_fecha"));return f;
        }finally{cerrar(rs);ConnectionHelper.cerrar(stmt);}
    }

    private java.util.List<java.util.Map<String,Object>> obtenerRelacionesRp(Connection con,int id)throws Exception {
        PreparedStatement stmt=null;ResultSet rs=null;
        try{
            stmt=con.prepareStatement("SELECT * FROM compras.relaciones_rp_para_edicion(?)");
            stmt.setInt(1,id);rs=stmt.executeQuery();java.util.List<java.util.Map<String,Object>> filas=new java.util.ArrayList<java.util.Map<String,Object>>();
            while(rs.next()){
                java.util.Map<String,Object> f=new java.util.HashMap<String,Object>();f.put("estado",rs.getString("estado"));
                f.put("id",Integer.valueOf(rs.getInt("id_reclamo_prestacional")));f.put("rp_id",Integer.valueOf(rs.getInt("rp_id")));
                f.put("baja",rs.getTimestamp("rp_baja"));f.put("vinculo_baja",rs.getTimestamp("vinculo_baja"));filas.add(f);
            }return filas;
        }finally{cerrar(rs);ConnectionHelper.cerrar(stmt);}
    }

    /** Mismo orden de cabecera/detalles: bloquear antes de comprobar el snapshot del MIME. */
    private void bloquearDocumentosAutorizacion(Connection con, int id) throws Exception {
        PreparedStatement stmt = con.prepareStatement("SELECT * FROM compras.bloquear_documentos_autorizacion(?)");
        try {
            stmt.setInt(1, id);
            stmt.execute();
        } finally {
            ConnectionHelper.cerrar(stmt);
        }
    }

    private int insertarReservaCorreoAutorizacion(Connection con, int id,
            String token, String usuario) throws Exception {
        PreparedStatement stmt = con.prepareStatement("SELECT * FROM compras.insertar_reserva_correo_autorizacion(?, ?, ?)");
        try {
            stmt.setInt(1, id); stmt.setString(2, token); stmt.setString(3, usuario);
            return FuncionesComprasJdbc.leerFilasAfectadas(stmt);
        } finally { ConnectionHelper.cerrar(stmt); }
    }

    private java.util.Map<String,Object> obtenerReservaCorreoAutorizacion(
            Connection con, int id) throws Exception {
        PreparedStatement stmt = con.prepareStatement("SELECT * FROM compras.bloquear_reserva_correo_autorizacion(?)");
        ResultSet rs = null;
        try {
            stmt.setInt(1, id); rs = stmt.executeQuery();
            if (!rs.next()) return null;
            java.util.Map<String,Object> fila = new java.util.HashMap<String,Object>();
            fila.put("estado_envio", rs.getString("estado_envio"));
            fila.put("token", rs.getString("token"));
            fila.put("resultado_smtp", rs.getString("resultado_smtp"));
            return fila;
        } finally { cerrar(rs); ConnectionHelper.cerrar(stmt); }
    }

    private int finalizarCorreoAutorizacion(Connection con, int id,
            String token, String estado, String resultado) throws Exception {
        PreparedStatement stmt = con.prepareStatement("SELECT * FROM compras.finalizar_reserva_correo_autorizacion(?, ?, ?, ?)");
        try {
            stmt.setString(1, estado); stmt.setString(2, resultado);
            stmt.setInt(3, id); stmt.setString(4, token);
            return FuncionesComprasJdbc.leerFilasAfectadas(stmt);
        } finally { ConnectionHelper.cerrar(stmt); }
    }

    public static final class Transaccion {

        private final EditarRequerimientoCompraServiceImpl service;
        private Connection con;

        private Transaccion(
                EditarRequerimientoCompraServiceImpl service,
                Connection con) {

            this.service = service;
            this.con = con;
        }

        public int guardarRequerimientoCompra(RequerimientoCompra requerimiento,
                String usuario,boolean actualizarAfiliado)throws Exception {
            return service.guardarRequerimientoCompra(con,requerimiento,usuario,actualizarAfiliado);
        }

        public void registrarReasignacionAfiliado(RequerimientoCompra anterior,
                RequerimientoCompra nuevo,String usuario)throws Exception {
            service.registrarReasignacionAfiliado(con,anterior,nuevo,usuario);
        }

        public boolean tieneAsociacionesAfiliado(int id)throws Exception {
            return service.tieneAsociacionesAfiliado(con,id);
        }

        public RequerimientoCompra getAfiliadoVigente(String cuil,int integrante)throws Exception {
            return BusquedaRequerimientoCompraServiceUtil.getAfiliadoVigente(con,cuil,integrante);
        }

        public int guardarRequerimientoCompra(
                RequerimientoCompra requerimiento,
                String usuario) throws Exception {

            return service.guardarRequerimientoCompra(
                    con,
                    requerimiento,
                    usuario
            );
        }

        public int guardarDetalle(
                RequerimientoCompraDetalle detalle,
                String usuario) throws Exception {

            return service.guardarDetalle(con, detalle, usuario);
        }

        public int registrarPresupuesto(RequerimientoCompraPresupuesto presupuesto,String usuario)throws Exception {
            return new ar.com.ospim.compras.requerimientos.helper.PresupuestoCompraHelper().registrarAsociacionEnTransaccion(
                    new EditarRequerimientoCompraServiceUtil.Transaccion(this),presupuesto,usuario);
        }

        public void guardarEmpresaAdjudicada(
                int idRequerimientoCompra,
                String empresaCuit,
                String empresaSucursal,
                String usuario) throws Exception {

            service.guardarEmpresaAdjudicada(
                    con, idRequerimientoCompra, empresaCuit,
                    empresaSucursal, usuario);
        }

        public void guardarEmpresaAdjudicada(
                int idRequerimientoCompra,
                int idRequerimientoPresupuesto,
                String usuario) throws Exception {

            service.guardarEmpresaAdjudicada(
                    con, idRequerimientoCompra, idRequerimientoPresupuesto,
                    usuario);
        }

        public int registrarOrdenMedica(
                int idRequerimiento,
                OrdenMedicaValidada ordenMedica,
                DocumentoComprasCreado documento,
                String usuario) throws Exception {

            return service.registrarOrdenMedica(
                    con,
                    idRequerimiento,
                    ordenMedica,
                    documento,
                    usuario
            );
        }

        public boolean tieneCreacionReclamoPrestacional(int idRequerimiento) throws Exception {
            return service.tieneCreacionReclamoPrestacional(con, idRequerimiento);
        }

        public boolean existeRequerimientoDuplicado(String cuilTitular, int inte,
                int idPrestacion, java.util.Date fechaOrdenMedica,
                int idRequerimientoExcluir) throws Exception {
            return BusquedaRequerimientoCompraServiceUtil.existeRequerimientoDuplicado(
                    con, cuilTitular, inte, idPrestacion, fechaOrdenMedica,
                    idRequerimientoExcluir);
        }

        public int persistirObservacionInterna(int id,int estado,String observacion,String usuario)throws Exception {
            return service.persistirObservacionInterna(con,id,estado,observacion,usuario);
        }
        public int persistirEstado(int id,int anterior,int nuevo,String usuario,String motivo,boolean baja)throws Exception {
            return service.persistirEstado(con,id,anterior,nuevo,usuario,motivo,baja);
        }
        public int persistirSurge(int id,int estado,boolean surge,String usuario)throws Exception {
            return service.persistirSurge(con,id,estado,surge,usuario);
        }
        public int persistirBajaDetalle(int id,int detalle,String usuario)throws Exception {
            return service.persistirBajaDetalle(con,id,detalle,usuario);
        }
        public java.util.List<java.util.Map<String,Object>> listarCatalogoSectores()throws Exception {
            return BusquedaRequerimientoCompraServiceUtil.listarCatalogoSectores(con);
        }
        public java.util.Map<String,Object> obtenerSectorCatalogo(int id)throws Exception {
            return service.obtenerSectorCatalogo(con,id);
        }
        public java.util.List<java.util.Map<String,Object>> obtenerRelacionesRp(int id)throws Exception {
            return service.obtenerRelacionesRp(con,id);
        }

        public RequerimientoCompra bloquearYObtenerRequerimiento(
                int idRequerimiento) throws Exception {
            service.bloquearRequerimientoYDetalles(con, idRequerimiento);
            return BusquedaRequerimientoCompraServiceUtil
                    .getRequerimientoPersistido(con, idRequerimiento);
        }

        public List<RequerimientoCompraDetalle> getDetalles(
                int idRequerimiento) throws Exception {
            return BusquedaRequerimientoCompraServiceUtil.getDetallesPersistidos(con, idRequerimiento);
        }

        public List<RequerimientoCompraPresupuesto> listarOrdenesMedicas(int idRequerimiento) throws Exception {
            return BusquedaRequerimientoCompraServiceUtil.listarOrdenesMedicas(con, idRequerimiento);
        }

        public List<RequerimientoCompraPresupuesto> listarPresupuestos(int idRequerimiento) throws Exception {
            return BusquedaRequerimientoCompraServiceUtil.listarPresupuestos(con, idRequerimiento);
        }

        public List<TipoPrestacionCompra> listarTiposPrestacion() throws Exception {
            return BusquedaRequerimientoCompraServiceUtil.listarTiposPrestacion(con);
        }

        public List<RequerimientoCompraSector> listarSectores() throws Exception {
            return BusquedaRequerimientoCompraServiceUtil.listarSectores(con);
        }

        public List<SectorNomencladorCompra> listarAsociacionesNomenclador(
                int idSector) throws Exception {
            return BusquedaRequerimientoCompraServiceUtil
                    .listarAsociacionesNomenclador(con, idSector);
        }

        public Nomenclador obtenerNomencladorCanonico(int idPrestacion) throws Exception {
            return BusquedaRequerimientoCompraServiceUtil
                    .obtenerNomencladorCanonico(con, idPrestacion);
        }

        public String getConfiguracionCompra(String clave) throws Exception {
            return BusquedaRequerimientoCompraServiceUtil.getConfiguracionCompra(clave, con);
        }

        public boolean tieneOrdenCompra(int id) throws Exception {
            return service.tieneOrdenCompra(con, id);
        }

        public java.util.List<ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa>
                listarComparativas(int id, int idPrestador) throws Exception {
            return RequerimientoCompraComparativaServiceUtil.listar(con, id, idPrestador);
        }

        public java.util.List<ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa>
                listarComparativasParaRecuperacion(int id) throws Exception {
            return RequerimientoCompraComparativaServiceUtil.listarParaRecuperacion(con, id);
        }

        public List<Integer> bloquearPrestacionesComparativaCorreccion(int id) throws Exception {
            return service.bloquearPrestacionesComparativaCorreccion(con, id);
        }
        public int actualizarReferenciaComparativaCorreccion(int id, Integer origen,
                int destino, String usuario) throws Exception {
            return service.actualizarReferenciaComparativaCorreccion(con, id, origen, destino, usuario);
        }
        public java.util.Map<String, Object> consultarPrestadorCorreccion(int id) throws Exception {
            return service.consultarPrestadorCorreccion(con, id);
        }
        public List<String> listarRubrosPrestadorCorreccion(int id) throws Exception {
            return service.listarRubrosPrestadorCorreccion(con, id);
        }

        public int corregirItem(RequerimientoCompraDetalle detalle,
                String usuario) throws Exception {
            return service.corregirItem(con, detalle, usuario);
        }

        public int guardarConceptoAutomatico(RequerimientoCompraDetalle detalle,
                String usuario) throws Exception {
            return service.guardarConceptoAutomatico(con, detalle, usuario);
        }

        public int persistirTotalDetalle(RequerimientoCompraDetalle detalle,
                String usuario) throws Exception {
            return service.persistirTotalDetalle(con, detalle, usuario);
        }

        public Map<Integer, Integer> listarDetallesOmitidosPorAdjudicacion(
                int idRequerimiento, int idPrestador) throws Exception {
            return service.listarDetallesOmitidosPorAdjudicacion(con, idRequerimiento, idPrestador);
        }

        public boolean tieneCantidadesAdjudicadas(int idRequerimiento) throws Exception {
            return service.tieneCantidadesAdjudicadas(con, idRequerimiento);
        }

        public int persistirDetalleAdjudicado(RequerimientoCompraDetalle detalle,
                String usuario) throws Exception {
            return service.persistirDetalleAdjudicado(con, detalle, usuario);
        }

        public int persistirImportesDetalle(RequerimientoCompraDetalle detalle,
                String usuario) throws Exception {
            return service.persistirImportesDetalle(con, detalle, usuario);
        }

        public int guardarCotizacion(int id,Integer[] ids,BigDecimal[] precios,Integer[] eliminados,
                Integer prestador,boolean surge,String usuario)throws Exception {
            return new EditarRequerimientoCompraHelper().guardarCotizacionEnTransaccion(
                    new EditarRequerimientoCompraServiceUtil.Transaccion(this),id,ids,precios,eliminados,prestador,Boolean.valueOf(surge),usuario);
        }

        public RequerimientoCompraPresupuesto bloquearDocumento(int idRequerimiento, int idDocumento) throws Exception {
            return BusquedaRequerimientoCompraServiceUtil.bloquearDocumento(con, idRequerimiento, idDocumento);
        }
        public java.util.List<ar.com.ospim.compras.requerimientos.beans.PrestadorCotizacion> listarPrestadoresEnviados(int id,int limite)throws Exception {
            return BusquedaRequerimientoCompraServiceUtil.listarPrestadoresEnviados(con,id,limite);
        }
        public List<RequerimientoCompraPresupuesto> listarDocumentos(int idRequerimiento, int tipoDocumento) throws Exception {
            return BusquedaRequerimientoCompraServiceUtil.listarDocumentos(con, idRequerimiento, tipoDocumento);
        }
        public java.util.List<ar.com.ospim.global.beans.Empresa> buscarEmpresasCotizacion(String cuit, String sucursal) throws Exception {
            return BusquedaRequerimientoCompraServiceUtil.buscarEmpresasCotizacion(con, cuit, null, sucursal, 2);
        }
        public void marcarEmpresaAdjudicada(int idRequerimiento, int idPresupuesto, String usuario) throws Exception {
            service.marcarEmpresaAdjudicada(con, idRequerimiento, idPresupuesto, usuario);
        }

        public int insertarDocumento(RequerimientoCompraPresupuesto documento, String usuario) throws Exception {
            return service.insertarDocumento(con, documento, usuario);
        }
        public String bloquearEstadoPrestadorCotizacion(int idRequerimiento, int idPrestador) throws Exception {
            return service.bloquearEstadoPrestadorCotizacion(con, idRequerimiento, idPrestador);
        }
        public boolean actualizarEstadoPrestadorCotizacion(int idRequerimiento, int idPrestador, String anterior, String nuevo, String usuario) throws Exception {
            return service.actualizarEstadoPrestadorCotizacion(con, idRequerimiento, idPrestador, anterior, nuevo, usuario);
        }
        public boolean cambiarBajaDocumento(int idRequerimiento, int idDocumento, boolean reactivar, boolean limpiarAdjudicacion, String usuario) throws Exception {
            return service.cambiarBajaDocumento(con, idRequerimiento, idDocumento, reactivar, limpiarAdjudicacion, usuario);
        }
        public void bloquearClaveReceta(int idRequerimiento, java.util.Date fecha, String receta) throws Exception {
            service.bloquearClaveReceta(con, idRequerimiento, fecha, receta);
        }
        public Integer buscarRequerimientoRecetaDuplicada(int idRequerimiento, java.util.Date fecha, String receta, int estadoExcluido) throws Exception {
            return service.buscarRequerimientoRecetaDuplicada(con, idRequerimiento, fecha, receta, estadoExcluido);
        }

        public void guardarDatosComparativas(
                java.util.List<ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa> comparativas,
                java.util.List<Integer> vaciados, String usuario) throws Exception {
            RequerimientoCompraComparativaServiceUtil.guardarDatos(con, comparativas, vaciados, usuario);
        }

        public boolean actualizarEmpresaDocumento(int idRequerimiento, int idDocumento,
                String nombre, String cuit, String sucursal, String usuario) throws Exception {
            return service.actualizarEmpresaDocumento(con, idRequerimiento, idDocumento, nombre, cuit, sucursal, usuario);
        }

        public String getHuellaPreparacionAutorizacion(int id) throws Exception {
            service.bloquearDocumentosAutorizacion(con, id);
            return BusquedaRequerimientoCompraServiceUtil.getHuellaPreparacionAutorizacion(con, id);
        }

        public int insertarReservaCorreoAutorizacion(int id, String token,
                String usuario) throws Exception {
            return service.insertarReservaCorreoAutorizacion(con, id, token, usuario);
        }

        public java.util.Map<String,Object> obtenerReservaCorreoAutorizacion(int id)
                throws Exception {
            return service.obtenerReservaCorreoAutorizacion(con, id);
        }

        public int finalizarCorreoAutorizacion(int id, String token, String estado)
                throws Exception {
            return finalizarCorreoAutorizacion(id, token, estado,
                    "ENVIADO".equals(estado) ? "ACEPTADO" : "INCIERTO");
        }

        public int finalizarCorreoAutorizacion(int id, String token,
                String estado, String resultado) throws Exception {
            return service.finalizarCorreoAutorizacion(con, id, token, estado, resultado);
        }

        public void commit() throws Exception {
            con.commit();
        }

        public void rollback() throws Exception {
            con.rollback();
        }

        public void cerrar() {
            Connection actual = con;
            con = null;
            ConnectionHelper.cerrar(actual);
        }
    }

    private void setNullableInteger(
            PreparedStatement stmt,
            int index,
            Integer value) throws SQLException {

        if (value == null) {
            stmt.setNull(index, Types.INTEGER);
        } else {
            stmt.setInt(index, value.intValue());
        }
    }


    private void cerrar(ResultSet rs) {
        if (rs == null) {
            return;
        }

        try {
            rs.close();
        } catch (Exception ignored) {
        }
    }
}
