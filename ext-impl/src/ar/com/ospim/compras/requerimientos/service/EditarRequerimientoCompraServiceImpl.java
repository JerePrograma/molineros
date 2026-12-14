package ar.com.ospim.compras.requerimientos.service;

import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.helper.EditarRequerimientoCompraHelper;
import ar.com.ospim.compras.requerimientos.helper.ConfiguracionComprasHelper;
import ar.com.ospim.autorizaciones.beans.Nomenclador;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraSector;
import ar.com.ospim.compras.requerimientos.beans.SectorNomencladorCompra;
import ar.com.ospim.compras.requerimientos.beans.TipoPrestacionCompra;
import ar.com.ospim.compras.requerimientos.beans.CambioAdjudicadoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.documentos.DocumentoComprasCreado;
import ar.com.ospim.compras.requerimientos.documentos.OrdenMedicaValidada;
import ar.com.ospim.util.ConnectionHelper;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.ArrayList;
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

    public boolean habilitarReintentoAvisoRechazado(int id, String version, String motivo, String usuario) throws Exception {
        Connection con = null;
        PreparedStatement stmt = null;
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT compras.habilitar_reintento_aviso_rechazado(?, ?, ?, ?)");
            stmt.setInt(1, id);
            stmt.setString(2, version);
            stmt.setString(3, motivo);
            stmt.setString(4, usuario);
            return FuncionesComprasJdbc.leerFilasAfectadas(stmt) == 1;
        } finally {
            ConnectionHelper.cerrar(stmt, con);
        }
    }

    public int presupuestoReparableAdjudicadoRp(int id, int rp) throws Exception {
        Connection con = null;
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            con = ConnectionHelper.getConnection();
            stmt = con.prepareStatement("SELECT compras.presupuesto_reparable_adjudicado_rp(?, ?, ?)");
            stmt.setInt(1, id);
            stmt.setInt(2, rp);
            stmt.setString(3, ConfiguracionComprasHelper.getSucursalComprobanteInicialRP());
            rs = stmt.executeQuery();
            if (!rs.next()) throw new SQLException("No se pudo verificar el adjudicado.");
            return rs.getInt(1);
        } finally {
            cerrar(rs);
            ConnectionHelper.cerrar(stmt, con);
        }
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
            if (idPresupuesto > 0) {
                stmt = con.prepareStatement("SELECT compras.preparar_cambio_oferta_empresa(?, ?, ?)");
                stmt.setInt(1, idRequerimiento);
                stmt.setInt(2, idPresupuesto);
                stmt.setString(3, usuario);
                FuncionesComprasJdbc.leerFilasAfectadas(stmt);
                ConnectionHelper.cerrar(stmt);
                stmt = null;
            }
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

    public boolean expedienteEdicionPresupuestoRp(Connection con, int id, int rp) throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            stmt = con.prepareStatement("SELECT compras.expediente_edicion_presupuesto_rp(?, ?)");
            stmt.setInt(1, id);
            stmt.setInt(2, rp);
            rs = stmt.executeQuery();
            return rs.next() && rs.getBoolean(1);
        } finally {
            cerrar(rs);
            ConnectionHelper.cerrar(stmt);
        }
    }

    public int reemplazarPdfPresupuestoRp(Connection con, int rp, RequerimientoCompraPresupuesto anterior,
            RequerimientoCompraPresupuesto nuevo, String usuario) throws Exception {
        PreparedStatement stmt = null;
        ResultSet rs = null;
        try {
            stmt = con.prepareStatement("SELECT compras.reemplazar_pdf_presupuesto_rp(?,?,?,?,?,?,?,?,?,?,?,?,?)");
            stmt.setInt(1, nuevo.getIdRequerimiento().intValue());
            stmt.setInt(2, rp);
            stmt.setInt(3, anterior.getIdRequerimientoPresupuesto().intValue());
            stmt.setInt(4, nuevo.getIdPrestador().intValue());
            stmt.setLong(5, anterior.getDlFileEntryId().longValue());
            stmt.setString(6, anterior.getDlFileUuid());
            stmt.setLong(7, nuevo.getDlFolderId().longValue());
            stmt.setLong(8, nuevo.getDlFileEntryId().longValue());
            stmt.setString(9, nuevo.getDlFileUuid());
            stmt.setString(10, nuevo.getNombreOriginal());
            stmt.setString(11, nuevo.getNombrePersistido());
            stmt.setString(12, nuevo.getTitulo());
            stmt.setString(13, resolverUsuarioAuditoria(con, usuario));
            rs = stmt.executeQuery();
            return rs.next() ? rs.getInt(1) : 0;
        } finally {
            cerrar(rs);
            ConnectionHelper.cerrar(stmt);
        }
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
        return insertarReservaCorreoAutorizacion(con, id, token, usuario, null);
    }

    private int insertarReservaCorreoAutorizacion(Connection con, int id, String token,
            String usuario, String destinatarios) throws Exception {
        String sql = destinatarios == null ? "SELECT * FROM compras.insertar_reserva_correo_autorizacion(?, ?, ?)"
                : "SELECT * FROM compras.insertar_reserva_correo_autorizacion(?, ?, ?, ?)";
        PreparedStatement stmt = con.prepareStatement(sql);
        try {
            stmt.setInt(1, id);
            stmt.setString(2, token);
            stmt.setString(3, usuario);
            if (destinatarios != null) stmt.setString(4, destinatarios);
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
        private Map<String,String> leerRevisionRenglon(PreparedStatement ps) throws Exception {
            ResultSet rs = null;
            try {
                rs = ps.executeQuery();
                if (!rs.next()) throw new java.sql.SQLException("No se pudo revisar la propuesta de productos.");
                Map<String,String> fila = new java.util.HashMap<String,String>();
                String[] campos = {"revision","renglones","id_rp","id_orden","area","consecuencia","total_anterior","total_nuevo",
                        "detalle_anterior","detalle_nuevo","prestador","empresa","nombre_proveedor"};
                for (String campo : campos) fila.put(campo, rs.getString(campo));
                return fila;
            } finally {
                service.cerrar(rs);
            }
        }

        public Map<String,String> revisarRectificacionRenglon(int id, String operacion, int anterior, int prestacion,
                int tipo, int cantidad, java.math.BigDecimal unitario, int presupuesto, String preciosEmpresa, String descripcion) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT * FROM compras.revisar_rectificacion_renglon(?,?,?,?,?,?,?,?,?::jsonb,?)");
            try {
                ps.setInt(1,id);ps.setString(2,operacion);ps.setInt(3,anterior);ps.setInt(4,prestacion);
                ps.setInt(5,tipo);ps.setInt(6,cantidad);ps.setBigDecimal(7,unitario);ps.setInt(8,presupuesto);ps.setString(9,preciosEmpresa);ps.setString(10,descripcion);
                return leerRevisionRenglon(ps);
            } finally { ConnectionHelper.cerrar(ps); }
        }

        public Map<String,String> revisarSolicitudRenglon(int id, long solicitud) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT * FROM compras.revisar_solicitud_renglon(?,?)");
            try {
                ps.setInt(1,id);ps.setLong(2,solicitud);
                return leerRevisionRenglon(ps);
            } finally { ConnectionHelper.cerrar(ps); }
        }

        public long registrarRectificacionRenglon(int id, String operacion, int anterior, int prestacion, int tipo,
                int cantidad, java.math.BigDecimal unitario, int presupuesto, String revision, String respaldo,
                String motivo, String usuario, String preciosEmpresa, String descripcion) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT compras.registrar_rectificacion_renglon(?,?,?,?,?,?,?,?,?,?,?,?,?::jsonb,?)");
            ResultSet rs = null;
            try {
                ps.setInt(1,id);ps.setString(2,operacion);ps.setInt(3,anterior);ps.setInt(4,prestacion);ps.setInt(5,tipo);
                ps.setInt(6,cantidad);ps.setBigDecimal(7,unitario);ps.setInt(8,presupuesto);ps.setString(9,revision);
                ps.setString(10,respaldo);ps.setString(11,motivo);ps.setString(12,usuario);ps.setString(13,preciosEmpresa);ps.setString(14,descripcion);
                rs=ps.executeQuery();
                if (!rs.next() || rs.getLong(1)<=0L) throw new java.sql.SQLException("No se pudo registrar la propuesta de productos.");
                return rs.getLong(1);
            } finally { service.cerrar(rs);ConnectionHelper.cerrar(ps); }
        }

        public void actualizarPendienteRectificacionRenglon(int id, long solicitud, String revision, String motivo, String usuario) throws Exception {
            PreparedStatement ps=con.prepareStatement("SELECT compras.actualizar_pendiente_rectificacion_renglon(?,?,?,?,?)");
            ResultSet rs=null;
            try {
                ps.setInt(1,id);ps.setLong(2,solicitud);ps.setString(3,revision);ps.setString(4,motivo);ps.setString(5,usuario);
                rs=ps.executeQuery();
                if(!rs.next()) throw new java.sql.SQLException("No se pudo actualizar el pendiente de productos.");
            } finally {service.cerrar(rs);ConnectionHelper.cerrar(ps);}
        }

        public void prepararOrdenRectificacionRenglon(int id, long solicitud, int orden) throws Exception {
            PreparedStatement ps=con.prepareStatement("SELECT compras.preparar_orden_rectificacion_renglon(?,?,?)");
            ResultSet rs=null;
            try {ps.setInt(1,id);ps.setLong(2,solicitud);ps.setInt(3,orden);rs=ps.executeQuery();
                if(!rs.next()) throw new java.sql.SQLException("No se pudo preparar la orden de la rectificacion.");
            } finally {service.cerrar(rs);ConnectionHelper.cerrar(ps);}
        }

        public void aplicarRectificacionRenglon(int id, long solicitud, String revision, String usuario) throws Exception {
            PreparedStatement ps=con.prepareStatement("SELECT compras.aplicar_rectificacion_renglon(?,?,?,?)");
            ResultSet rs=null;
            try {ps.setInt(1,id);ps.setLong(2,solicitud);ps.setString(3,revision);ps.setString(4,usuario);rs=ps.executeQuery();
                if(!rs.next() || rs.getInt(1)<=0) throw new java.sql.SQLException("No se pudo aplicar la propuesta de productos.");
            } finally {service.cerrar(rs);ConnectionHelper.cerrar(ps);}
        }

        public void finalizarRectificacionRenglon(int id, long solicitud, String revision, int orden, String motivo, String usuario) throws Exception {
            PreparedStatement ps=con.prepareStatement("SELECT compras.finalizar_rectificacion_renglon(?,?,?,?,?,?)");
            ResultSet rs=null;
            try {ps.setInt(1,id);ps.setLong(2,solicitud);ps.setString(3,revision);ps.setInt(4,orden);ps.setString(5,motivo);ps.setString(6,usuario);rs=ps.executeQuery();
                if(!rs.next()) throw new java.sql.SQLException("No se pudo confirmar la rectificacion de productos.");
            } finally {service.cerrar(rs);ConnectionHelper.cerrar(ps);}
        }

        public List<Map<String,String>> historialRectificacionRenglon(int id) throws Exception {
            PreparedStatement ps=con.prepareStatement("SELECT * FROM compras.historial_rectificacion_renglon(?)");
            ResultSet rs=null;
            try {
                ps.setInt(1,id);rs=ps.executeQuery();
                List<Map<String,String>> filas=new java.util.ArrayList<Map<String,String>>();
                String[] campos={"id_solicitud","id_presupuesto","operacion","id_detalle_anterior","id_prestacion_nueva","descripcion_nueva","id_tipo_prestacion",
                    "cantidad","unitario","precios_empresa","respaldo","revision","renglones","detalle_anterior","detalle_nuevo","area","consecuencia",
                    "motivo","usuario","fecha","total_anterior","total_nuevo","situacion","id_orden_anterior","id_orden_nueva","fecha_resolucion","motivo_resolucion"};
                while(rs.next()) {
                    Map<String,String> fila=new java.util.HashMap<String,String>();
                    for(String campo:campos) fila.put(campo,rs.getString(campo));
                    filas.add(fila);
                }
                return filas;
            } finally {service.cerrar(rs);ConnectionHelper.cerrar(ps);}
        }

        public List<Map<String,String>> historialCorreccionVinculoRp(int id) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT * FROM compras.historial_correccion_vinculo_rp(?)");
            ResultSet rs = null;
            try {
                ps.setInt(1, id);
                rs = ps.executeQuery();
                List<Map<String,String>> filas = new java.util.ArrayList<Map<String,String>>();
                String[] campos = {"id_correccion","id_rp_anterior","id_rp_nuevo","fecha","motivo","usuario"};
                while (rs.next()) {
                    Map<String,String> fila = new java.util.HashMap<String,String>();
                    for (String campo : campos) fila.put(campo, rs.getString(campo));
                    filas.add(fila);
                }
                return filas;
            } finally {
                service.cerrar(rs);
                ConnectionHelper.cerrar(ps);
            }
        }

        public Map<String,String> revisarCorreccionVinculoRp(int id, int nuevo) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT * FROM compras.revisar_correccion_vinculo_rp(?,?)");
            ResultSet rs = null;
            try {
                ps.setInt(1, id);
                ps.setInt(2, nuevo);
                rs = ps.executeQuery();
                if (!rs.next()) throw new java.sql.SQLException("No se pudo revisar el vinculo de RP.");
                Map<String,String> fila = new java.util.HashMap<String,String>();
                String[] campos = {"rp_actual","rp_nuevo","revision","consecuencia","impedimento"};
                for (String campo : campos) fila.put(campo, rs.getString(campo));
                return fila;
            } finally {
                service.cerrar(rs);
                ConnectionHelper.cerrar(ps);
            }
        }

        public long corregirVinculoRp(int id, int nuevo, String revision, String motivo, String usuario) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT compras.corregir_vinculo_rp(?,?,?,?,?)");
            ResultSet rs = null;
            try {
                ps.setInt(1, id);
                ps.setInt(2, nuevo);
                ps.setString(3, revision);
                ps.setString(4, motivo);
                ps.setString(5, usuario);
                rs = ps.executeQuery();
                if (!rs.next() || rs.getLong(1)<=0L) throw new java.sql.SQLException("No se pudo corregir el vinculo de RP.");
                return rs.getLong(1);
            } finally {
                service.cerrar(rs);
                ConnectionHelper.cerrar(ps);
            }
        }

        public long revisionSolicitudAutorizacion(int id) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT compras.revision_solicitud_autorizacion(?)");
            ResultSet rs = null;
            try {
                ps.setInt(1, id);
                rs = ps.executeQuery();
                if (!rs.next()) throw new java.sql.SQLException("No se pudo consultar la version de la autorizacion.");
                return rs.getLong(1);
            } finally {
                service.cerrar(rs);
                ConnectionHelper.cerrar(ps);
            }
        }

        public void actualizarSolicitudAutorizacion(int id, String origen, long operacion, String usuario) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT compras.actualizar_solicitud_autorizacion(?,?,?,?)");
            ResultSet rs = null;
            try {
                ps.setInt(1, id);
                ps.setString(2, origen);
                ps.setLong(3, operacion);
                ps.setString(4, usuario);
                rs = ps.executeQuery();
                if (!rs.next()) throw new java.sql.SQLException("No se pudo actualizar la solicitud de autorizacion.");
            } finally {
                service.cerrar(rs);
                ConnectionHelper.cerrar(ps);
            }
        }

        public String getHuellaCotizacionesEmpresa(int id) throws Exception {
            PreparedStatement st = null;
            ResultSet rs = null;
            try {
                st = con.prepareStatement("SELECT compras.huella_cotizaciones_empresa(?)");
                st.setInt(1, id);
                rs = st.executeQuery();
                return rs.next() ? rs.getString(1) : null;
            } finally {
                service.cerrar(rs);
                ConnectionHelper.cerrar(st);
            }
        }

        public String getOfertaAplicada(int id, int prestador) throws Exception {
            PreparedStatement st = null;
            ResultSet rs = null;
            try {
                st = con.prepareStatement("SELECT compras.oferta_aplicada(?, ?)");
                st.setInt(1, id);
                st.setInt(2, prestador);
                rs = st.executeQuery();
                return rs.next() ? rs.getString(1) : null;
            } finally {
                if (rs != null) rs.close();
                ConnectionHelper.cerrar(st);
            }
        }

        public String getHuellaOferta(int id, int prestador) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT compras.huella_oferta(?,?)");
            ResultSet rs = null;
            try {
                ps.setInt(1, id);
                ps.setInt(2, prestador);
                rs = ps.executeQuery();
                if (!rs.next()) throw new java.sql.SQLException("No se pudo identificar la version de la oferta.");
                return rs.getString(1);
            } finally {
                service.cerrar(rs);
                ConnectionHelper.cerrar(ps);
            }
        }

        public boolean tieneOfertaPendienteAdjudicacion(int id) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT compras.tiene_oferta_pendiente_adjudicacion(?)");
            ResultSet rs = null;
            try {
                ps.setInt(1, id);
                rs = ps.executeQuery();
                if (!rs.next()) throw new java.sql.SQLException("No se pudo consultar la oferta vigente.");
                return rs.getBoolean(1);
            } finally {
                service.cerrar(rs);
                ConnectionHelper.cerrar(ps);
            }
        }

        public long marcarOfertaAdjudicada(int id, int prestador, String usuario) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT compras.marcar_oferta_adjudicada(?,?,?)");
            ResultSet rs = null;
            try {
                ps.setInt(1, id);
                ps.setInt(2, prestador);
                ps.setString(3, usuario);
                rs = ps.executeQuery();
                if (!rs.next() || rs.getLong(1) <= 0L) throw new java.sql.SQLException("No se pudo identificar la oferta adjudicada.");
                return rs.getLong(1);
            } finally {
                service.cerrar(rs);
                ConnectionHelper.cerrar(ps);
            }
        }

        public long registrarVersionOferta(int id, int prestador, String usuario) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT compras.registrar_version_oferta(?,?,?)");
            ResultSet rs = null;
            try {
                ps.setInt(1, id);
                ps.setInt(2, prestador);
                ps.setString(3, usuario);
                rs = ps.executeQuery();
                if (!rs.next()) throw new java.sql.SQLException("No se pudo versionar la oferta.");
                return rs.getLong(1);
            } finally {
                service.cerrar(rs);
                ConnectionHelper.cerrar(ps);
            }
        }

        public List<Map<String, String>> historialCambioEmpresa(int req) throws Exception {
            String sql = "SELECT h.id_solicitud,h.id_anterior,h.id_nuevo,h.empresa_anterior,h.empresa_nueva,"
                    + "h.cuit_anterior,h.sucursal_anterior,h.cuit_nuevo,h.sucursal_nueva,h.version_pdf,"
                    + "h.total_anterior,h.total_nuevo,h.usuario,h.fecha,h.motivo,h.situacion,h.area,h.consecuencia,"
                    + "h.id_orden_anterior,h.id_orden_nueva, (SELECT string_agg("
                    + "'Renglón ' || (d->>'id_detalle') || ': cantidad ' || (d->>'cantidad') || ', unitario anterior ' "
                    + "|| COALESCE(d->>'unitario_anterior','sin registrar') || ', unitario nuevo ' || (d->>'unitario_nuevo') "
                    + "|| ', subtotal nuevo ' || (d->>'total_nuevo'), chr(10) ORDER BY n) "
                    + "FROM jsonb_array_elements(h.renglones) WITH ORDINALITY AS detalle(d,n)) AS detalle_visible "
                    + "FROM compras.historial_cambio_empresa(?) h ORDER BY h.fecha DESC, h.id_solicitud DESC";
            PreparedStatement ps = con.prepareStatement(sql);
            try {
                ps.setInt(1, req);
                ResultSet rs = ps.executeQuery();
                List<Map<String, String>> historial = new java.util.ArrayList<Map<String, String>>();
                while (rs.next()) {
                    historial.add(filaCambioEmpresa(rs));
                }
                return historial;
            } finally {
                ps.close();
            }
        }

        public List<Map<String, String>> renglonesPrecioCambioEmpresa(int req) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT * FROM compras.renglones_precio_cambio_empresa(?,NULL)");
            try {
                ps.setInt(1, req);
                ResultSet rs = ps.executeQuery();
                List<Map<String, String>> filas = new java.util.ArrayList<Map<String, String>>();
                while (rs.next()) {
                    Map<String, String> fila = new java.util.HashMap<String, String>();
                    fila.put("id_detalle", rs.getString("id_detalle"));
                    fila.put("cantidad", rs.getString("cantidad"));
                    fila.put("cantidad_anterior", rs.getString("cantidad_anterior"));
                    fila.put("unitario_anterior", rs.getString("unitario_anterior"));
                    fila.put("descripcion", rs.getString("descripcion"));
                    filas.add(fila);
                }
                return filas;
            } finally {
                ps.close();
            }
        }

        public Map<String, String> previsualizarCambioEmpresa(int req, int documento) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT * FROM compras.previsualizar_cambio_empresa(?,?)");
            try {
                ps.setInt(1, req);
                ps.setInt(2, documento);
                return resultadoCambioEmpresa(ps);
            } finally {
                ps.close();
            }
        }

        public Map<String, String> iniciarCambioEmpresa(int req, int documento, String revision, String version,
                String sha, String usuario, String motivo, Integer[] ids, java.math.BigDecimal[] unitarios) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT * FROM compras.iniciar_cambio_empresa(?,?,?,?,?,?,?,CAST(? AS integer[]),CAST(? AS numeric[]))");
            try {
                ps.setInt(1, req);
                ps.setInt(2, documento);
                ps.setString(3, revision);
                ps.setString(4, version);
                ps.setString(5, sha);
                ps.setString(6, usuario);
                ps.setString(7, motivo);
                ps.setString(8, service.construirArrayEnterosPostgreSql(ids));
                ps.setString(9, service.construirArrayNumericosPostgreSql(unitarios));
                return resultadoCambioEmpresa(ps);
            } finally {
                ps.close();
            }
        }

        private Map<String, String> resultadoCambioEmpresa(PreparedStatement ps) throws Exception {
            ResultSet rs = ps.executeQuery();
            if (!rs.next()) {
                throw new SQLException("No se obtuvo el resultado del cambio de empresa.");
            }
            return filaCambioEmpresa(rs);
        }

        private Map<String, String> filaCambioEmpresa(ResultSet rs) throws SQLException {
            Map<String, String> resultado = new java.util.HashMap<String, String>();
            java.sql.ResultSetMetaData columnas = rs.getMetaData();
            for (int i = 1; i <= columnas.getColumnCount(); i++) {
                resultado.put(columnas.getColumnLabel(i), rs.getString(i));
            }
            return resultado;
        }

        public void aplicarCambioEmpresa(int req, int solicitud, String usuario) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT compras.aplicar_cambio_empresa(?,?,?)");
            try {
                ps.setInt(1, req);
                ps.setInt(2, solicitud);
                ps.setString(3, usuario);
                verificarEscrituraEmpresa(ps);
            } finally {
                ps.close();
            }
        }

        public void finalizarCambioEmpresa(int req, int solicitud, int ordenNueva, String usuario) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT compras.finalizar_cambio_empresa(?,?,?,?)");
            try {
                ps.setInt(1, req);
                ps.setInt(2, solicitud);
                ps.setInt(3, ordenNueva);
                ps.setString(4, usuario);
                verificarEscrituraEmpresa(ps);
            } finally {
                ps.close();
            }
        }

        private void verificarEscrituraEmpresa(PreparedStatement ps) throws Exception {
            ResultSet rs = ps.executeQuery();
            if (!rs.next() || rs.getInt(1) != 1) {
                throw new SQLException("No se pudo completar el cambio de empresa.");
            }
        }

        public Map<String, String> leerPendienteCambioEmpresa(int req, int solicitud) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT h.id_nuevo,h.motivo,d->>'id_detalle',d->>'unitario_nuevo' "
                    + "FROM compras.historial_cambio_empresa(?) h CROSS JOIN LATERAL jsonb_array_elements(h.renglones) d "
                    + "WHERE h.id_solicitud=? AND h.situacion='PENDIENTE'");
            try {
                ps.setInt(1, req);
                ps.setInt(2, solicitud);
                ResultSet rs = ps.executeQuery();
                Map<String, String> valores = new java.util.HashMap<String, String>();
                while (rs.next()) {
                    valores.put("documento", rs.getString(1));
                    valores.put("motivo", rs.getString(2));
                    valores.put(rs.getString(3), rs.getString(4));
                }
                return valores;
            } finally {
                ps.close();
            }
        }

        public void prepararSustitucionOrdenCambioAdjudicado(int req, int orden, String usuario) throws Exception {
            new ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraOrdenHelper()
                    .prepararSustitucion(RequerimientoCompraOrdenServiceUtil.usarTransaccion(con), req, orden, usuario);
        }

        public int sustituirOrdenCambioAdjudicado(int req, int anterior, int presupuesto, String usuario) throws Exception {
            return new ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraOrdenHelper()
                    .sustituirPorReadjudicacion(RequerimientoCompraOrdenServiceUtil.usarTransaccion(con),
                            req, anterior, presupuesto, usuario);
        }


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
        public int reabrirCotizacionSinRp(int id, java.sql.Timestamp revision, String usuario, String motivo)
                throws Exception {
            PreparedStatement stmt = null;
            ResultSet rs = null;
            try {
                stmt = con.prepareStatement("SELECT compras.reabrir_cotizacion_sin_rp(?, ?, ?, ?)");
                stmt.setInt(1, id);
                stmt.setTimestamp(2, revision);
                stmt.setString(3, usuario);
                stmt.setString(4, motivo);
                rs = stmt.executeQuery();
                if (!rs.next()) {
                    throw new java.sql.SQLException("La reapertura no devolvio un resultado.");
                }
                return rs.getInt(1);
            } finally {
                service.cerrar(rs);
                ConnectionHelper.cerrar(stmt);
            }
        }

        public int persistirEstado(int id,int anterior,int nuevo,String usuario,String motivo,boolean baja)throws Exception {
            return service.persistirEstado(con,id,anterior,nuevo,usuario,motivo,baja);
        }
        public int persistirSurge(int id,int estado,boolean surge,String usuario)throws Exception {
            return service.persistirSurge(con,id,estado,surge,usuario);
        }
        public void bloquearImpactoCambioAdjudicado(int id) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT compras.bloquear_impacto_cambio_adjudicado(?)");
            try {
                ps.setInt(1, id);
                ResultSet rs = ps.executeQuery();
                if (!rs.next() || !rs.getBoolean(1)) throw new IllegalArgumentException("El requerimiento ya no existe.");
            } finally {
                ps.close();
            }
        }

        public CambioAdjudicadoCompra obtenerImpactoCambioAdjudicado(int id, int anterior) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT i.*, p.descripcion AS proveedor_anterior "
                    + "FROM compras.impacto_cambio_adjudicado(?) i LEFT JOIN public.prestador p ON p.id_prestador=?");
            try {
                ps.setInt(1, id);
                ps.setInt(2, anterior);
                ResultSet rs = ps.executeQuery();
                if (!rs.next()) throw new IllegalArgumentException("No se encontró el requerimiento.");
                CambioAdjudicadoCompra c = new CambioAdjudicadoCompra();
                c.setIdRequerimiento(id);
                c.setIdEstado(rs.getInt("estado"));
                c.setEstado(rs.getString("estado_descripcion"));
                c.setIdRp(rs.getInt("id_reclamo_prestacional"));
                c.setIdOrdenAnterior(rs.getInt("id_orden_compra"));
                c.setAreaPendiente(rs.getString("area_pendiente"));
                c.setConsecuencia(rs.getString("consecuencia"));
                c.setHuellaImpacto(rs.getString("huella_impacto"));
                c.setProveedorAnterior(rs.getString("proveedor_anterior"));
                return c;
            } finally {
                ps.close();
            }
        }

        private Map<String,String> mapCondicionesOferta(String json, String campo) throws Exception {
            Map<String,String> resultado = new java.util.LinkedHashMap<String,String>();
            org.json.JSONObject raiz = new org.json.JSONObject(json == null ? "{}" : json);
            org.json.JSONObject datos = raiz.optJSONObject(campo);
            if (datos != null) {
                String[] claves = {"fecha_presupuesto","forma_pago","plazo_entrega","validez_presupuesto","envio","iva","iibb"};
                for (String clave : claves) {
                    resultado.put(clave, datos.isNull(clave) ? null : datos.optString(clave));
                }
            }
            return resultado;
        }

        public void cargarCondicionesCambioAdjudicado(CambioAdjudicadoCompra cambio) throws Exception {
            PreparedStatement st = null;
            ResultSet rs = null;
            try {
                st = con.prepareStatement("SELECT compras.condiciones_rectificacion_oferta(?, ?)");
                st.setInt(1, cambio.getIdRequerimiento());
                st.setInt(2, cambio.getIdNuevo());
                rs = st.executeQuery();
                if (!rs.next()) throw new SQLException("No se obtuvieron las condiciones de la oferta.");
                String json = rs.getString(1);
                cambio.setCondicionesAnteriores(mapCondicionesOferta(json, "condiciones_anterior"));
                cambio.setCondicionesNuevas(mapCondicionesOferta(json, "condiciones_nueva"));
            } finally {
                service.cerrar(rs);
                ConnectionHelper.cerrar(st);
            }
        }

        public List<Map<String,String>> historialOfertas(int id, long grupo) throws Exception {
            PreparedStatement st = null;
            ResultSet rs = null;
            try {
                st = con.prepareStatement("SELECT * FROM compras.historial_ofertas(?, ?)");
                st.setInt(1, id);
                st.setLong(2, grupo);
                rs = st.executeQuery();
                List<Map<String,String>> resultado = new java.util.ArrayList<Map<String,String>>();
                String[] campos = {"id_version","id_prestador","prestador","fecha","usuario","vigencia","id_presupuesto","retirado","archivo","subtotal","iva","iibb","detalles"};
                while (rs.next()) {
                    Map<String,String> fila = new java.util.LinkedHashMap<String,String>();
                    for (String campo : campos) fila.put(campo, rs.getString(campo));
                    resultado.add(fila);
                }
                return resultado;
            } finally {
                service.cerrar(rs);
                ConnectionHelper.cerrar(st);
            }
        }

        public List<CambioAdjudicadoCompra> listarCambiosAdjudicado(int id) throws Exception {
            String sql = "SELECT s.*, (impacto_inicial->>'estado')::integer estado, "
                    + "impacto_inicial->>'estado_descripcion' estado_descripcion, "
                    + "(impacto_inicial->>'id_reclamo_prestacional')::integer rp, "
                    + "(impacto_inicial->>'id_orden_compra')::integer oc "
                    + "FROM compras.requerimiento_cambio_adjudicado s WHERE id_requerimiento=? ORDER BY id_solicitud DESC";
            PreparedStatement ps = con.prepareStatement(sql);
            try {
                ps.setInt(1, id);
                ResultSet rs = ps.executeQuery();
                List<CambioAdjudicadoCompra> cambios = new java.util.ArrayList<CambioAdjudicadoCompra>();
                while (rs.next()) {
                    CambioAdjudicadoCompra c = new CambioAdjudicadoCompra();
                    c.setIdSolicitud(rs.getInt("id_solicitud"));
                    c.setIdRequerimiento(id);
                    c.setIdAnterior(rs.getInt("id_anterior"));
                    c.setIdNuevo(rs.getInt("id_nuevo"));
                    c.setIdPresupuesto(rs.getInt("id_presupuesto"));
                    c.setProveedorAnterior(rs.getString("proveedor_anterior"));
                    c.setProveedorNuevo(rs.getString("proveedor_nuevo"));
                    c.setTotalAnterior(rs.getBigDecimal("total_anterior"));
                    c.setTotalNuevo(rs.getBigDecimal("total_nuevo"));
                    c.setRevision(rs.getString("revision"));
                    c.setRevisionComercial(rs.getString("revision_comercial"));
                    c.setRevisionResolucion(rs.getString("revision_resolucion"));
                    c.setSituacion(rs.getString("situacion"));
                    c.setMotivo(rs.getString("motivo"));
                    c.setUsuario(rs.getString("usuario"));
                    c.setFecha(rs.getTimestamp("fecha"));
                    String condiciones = rs.getString("impacto_inicial");
                    c.setCondicionesAnteriores(mapCondicionesOferta(condiciones,"condiciones_anterior"));
                    c.setCondicionesNuevas(mapCondicionesOferta(condiciones,"condiciones_nueva"));
                    c.setIdEstado(rs.getInt("estado"));
                    c.setEstado(rs.getString("estado_descripcion"));
                    c.setIdRp(rs.getInt("rp"));
                    c.setIdOrdenAnterior(rs.getInt("oc"));
                    c.setIdOrdenNueva(rs.getInt("id_orden_nueva"));
                    c.setAreaPendiente(rs.getString("area_pendiente"));
                    c.setConsecuencia(rs.getString("consecuencia"));
                    c.setUsuarioResolucion(rs.getString("usuario_resolucion"));
                    c.setFechaResolucion(rs.getTimestamp("fecha_resolucion"));
                    c.setMotivoResolucion(rs.getString("motivo_resolucion"));
                    c.setDetallesAnteriores(new java.util.ArrayList<RequerimientoCompraDetalle>());
                    c.setDetallesNuevos(new java.util.ArrayList<RequerimientoCompraDetalle>());
                    cambios.add(c);
                }
                cargarRenglonesCambioAdjudicado(id, cambios);
                return cambios;
            } finally {
                ps.close();
            }
        }

        private void cargarRenglonesCambioAdjudicado(int id, List<CambioAdjudicadoCompra> cambios) throws Exception {
            if (cambios.isEmpty()) return;
            Map<Integer,CambioAdjudicadoCompra> porSolicitud = new HashMap<Integer,CambioAdjudicadoCompra>();
            for (CambioAdjudicadoCompra c : cambios) porSolicitud.put(Integer.valueOf(c.getIdSolicitud()), c);
            String sql = "SELECT d.* FROM compras.requerimiento_cambio_adjudicado_detalle d "
                    + "JOIN compras.requerimiento_cambio_adjudicado s ON s.id_solicitud=d.id_solicitud "
                    + "WHERE s.id_requerimiento=? ORDER BY d.id_solicitud,d.id_detalle";
            PreparedStatement ps = con.prepareStatement(sql);
            try {
                ps.setInt(1, id);
                ResultSet rs = ps.executeQuery();
                while (rs.next()) {
                    CambioAdjudicadoCompra c = porSolicitud.get(Integer.valueOf(rs.getInt("id_solicitud")));
                    if (c == null) continue;
                    c.getDetallesAnteriores().add(leerRenglonCambio(rs, id, true, c.getIdAnterior()));
                    c.getDetallesNuevos().add(leerRenglonCambio(rs, id, false, c.getIdNuevo()));
                }
            } finally {
                ps.close();
            }
        }

        private RequerimientoCompraDetalle leerRenglonCambio(ResultSet rs, int id, boolean anterior, int prestador)
                throws SQLException {
            RequerimientoCompraDetalle d = new RequerimientoCompraDetalle(Integer.valueOf(rs.getInt("id_detalle")));
            d.setIdRequerimientoCompra(id);
            d.setIdPrestacion((Integer)rs.getObject("id_prestacion"));
            d.setDescripcionItem(rs.getString("descripcion"));
            d.setIdPrestador(Integer.valueOf(prestador));
            d.setCantidad((Integer)rs.getObject(anterior ? "cantidad_anterior" : "cantidad_nueva"));
            d.setPrecioUnitarioEstimado(rs.getBigDecimal(anterior ? "unitario_anterior" : "unitario_nuevo"));
            d.setPrecioTotalEstimado(rs.getBigDecimal(anterior ? "total_anterior" : "total_nuevo"));
            return d;
        }

        public int registrarSolicitudCambioAdjudicado(CambioAdjudicadoCompra c, int pendiente) throws Exception {
            PreparedStatement ps = con.prepareStatement(
                    "SELECT compras.registrar_solicitud_cambio_adjudicado(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)");
            try {
                ps.setInt(1, c.getIdRequerimiento());
                ps.setInt(2, c.getIdAnterior());
                ps.setInt(3, c.getIdNuevo());
                ps.setInt(4, c.getIdPresupuesto());
                ps.setString(5, c.getProveedorAnterior());
                ps.setString(6, c.getProveedorNuevo());
                ps.setBigDecimal(7, c.getTotalAnterior());
                ps.setBigDecimal(8, c.getTotalNuevo());
                ps.setString(9, c.getRevision());
                ps.setString(10, c.getRevisionComercial());
                ps.setString(11, c.getMotivo());
                ps.setString(12, c.getUsuario());
                ps.setString(13, c.getAreaPendiente());
                ps.setString(14, c.getConsecuencia());
                ps.setInt(15, pendiente);
                ResultSet rs = ps.executeQuery();
                if (!rs.next() || rs.getInt(1) <= 0) throw new SQLException("No se registró la rectificación.");
                return rs.getInt(1);
            } finally {
                ps.close();
            }
        }

        public void registrarDetalleCambioAdjudicado(int solicitud, RequerimientoCompraDetalle anterior,
                RequerimientoCompraDetalle nuevo) throws Exception {
            String sql = "INSERT INTO compras.requerimiento_cambio_adjudicado_detalle "
                    + "(id_solicitud,id_detalle,id_prestacion,descripcion,cantidad_anterior,unitario_anterior,"
                    + "total_anterior,cantidad_nueva,unitario_nuevo,total_nuevo) VALUES (?,?,?,?,?,?,?,?,?,?)";
            PreparedStatement ps = con.prepareStatement(sql);
            try {
                ps.setInt(1, solicitud);
                ps.setInt(2, nuevo.getIdInt());
                ps.setObject(3, nuevo.getIdPrestacion(), Types.INTEGER);
                ps.setString(4, nuevo.getDescripcionItemVisible());
                ps.setObject(5, anterior.getCantidad(), Types.INTEGER);
                ps.setBigDecimal(6, anterior.getPrecioUnitarioEstimado());
                ps.setBigDecimal(7, anterior.getPrecioTotalEstimado());
                ps.setInt(8, nuevo.getCantidadInt());
                ps.setBigDecimal(9, nuevo.getPrecioUnitarioEstimado());
                ps.setBigDecimal(10, nuevo.getPrecioTotalEstimado());
                if (ps.executeUpdate() != 1) throw new SQLException("No se registró el renglón rectificado.");
            } finally {
                ps.close();
            }
        }

        public void finalizarCambioAdjudicado(CambioAdjudicadoCompra c) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT compras.finalizar_solicitud_cambio_adjudicado(?,?,?,?,?,?)");
            try {
                ps.setInt(1, c.getIdRequerimiento());
                ps.setInt(2, c.getIdSolicitud());
                ps.setString(3, c.getRevision());
                ps.setString(4, c.getUsuario());
                ps.setString(5, c.getMotivo());
                ps.setInt(6, c.getIdOrdenNueva());
                ResultSet rs = ps.executeQuery();
                if (!rs.next() || !rs.getBoolean(1)) throw new SQLException("La rectificación ya no está pendiente.");
            } finally {
                ps.close();
            }
        }

        private void parametrizarRenglonesCambio(PreparedStatement ps, int inicio,
                List<RequerimientoCompraDetalle> renglones, boolean incluirPrecios) throws SQLException {
            Integer[] ids = new Integer[renglones.size()];
            Integer[] cantidades = new Integer[ids.length];
            BigDecimal[] unitarios = incluirPrecios ? new BigDecimal[ids.length] : null;
            for (int i = 0; i < ids.length; i++) {
                RequerimientoCompraDetalle detalle = renglones.get(i);
                ids[i] = detalle.getId();
                if (detalle.getCantidadInt() > 0) {
                    cantidades[i] = detalle.getCantidad();
                    if (incluirPrecios) unitarios[i] = detalle.getPrecioUnitarioEstimado();
                }
            }
            ps.setString(inicio, service.construirArrayEnterosPostgreSql(ids));
            ps.setString(inicio + 1, service.construirArrayEnterosPostgreSql(cantidades));
            if (incluirPrecios) ps.setString(inicio + 2, service.construirArrayNumericosPostgreSql(unitarios));
        }

        public String impedimentoPrestacionesCambio(int id, int rp, List<RequerimientoCompraDetalle> renglones)
                throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT compras.impedimento_prestaciones_cambio(?,?,CAST(? AS integer[]),CAST(? AS integer[]))");
            try {
                ps.setInt(1, id);
                ps.setInt(2, rp);
                parametrizarRenglonesCambio(ps, 3, renglones, false);
                ResultSet rs = ps.executeQuery();
                if (!rs.next()) throw new SQLException("No se pudo verificar el alcance de las prestaciones.");
                return rs.getString(1);
            } finally {
                ps.close();
            }
        }

        public void aplicarCambioAdjudicadoRp(int id, int rp, int anterior, int nuevo, int presupuesto,
                List<RequerimientoCompraDetalle> renglones, String usuario) throws Exception {
            PreparedStatement ps = con.prepareStatement("SELECT compras.aplicar_cambio_adjudicado_rp(?,?,?,?,?,"
                    + "CAST(? AS integer[]),CAST(? AS integer[]),CAST(? AS numeric[]),?)");
            try {
                ps.setInt(1, id);
                ps.setInt(2, rp);
                ps.setInt(3, anterior);
                ps.setInt(4, nuevo);
                ps.setInt(5, presupuesto);
                parametrizarRenglonesCambio(ps, 6, renglones, true);
                ps.setString(9, usuario);
                ResultSet rs = ps.executeQuery();
                if (!rs.next() || rs.getInt(1) <= 0) throw new SQLException("No se pudo aplicar el cambio comercial.");
            } finally {
                ps.close();
            }
        }

        public boolean tieneExcepcionRubro(int id, int prestador) throws Exception {
            return NotificarCotizacionPrestadorServiceUtil.usarTransaccion(con).tieneExcepcionRubro(id, prestador);
        }

        public List<RequerimientoCompraDetalle> listarBajasManuales(int id, int idDetalle) throws Exception {
            PreparedStatement stmt = con.prepareStatement("SELECT * FROM compras.renglones_baja_manual(?, ?)");
            try {
                stmt.setInt(1, id);
                if (idDetalle > 0) stmt.setInt(2, idDetalle);
                else stmt.setNull(2, java.sql.Types.INTEGER);
                ResultSet rs = stmt.executeQuery();
                try {
                    List<RequerimientoCompraDetalle> bajas = new java.util.ArrayList<RequerimientoCompraDetalle>();
                    while (rs.next()) {
                        RequerimientoCompraDetalle fila = new RequerimientoCompraDetalle();
                        fila.setId(Integer.valueOf(rs.getInt("id_detalle")));
                        fila.setIdRequerimientoCompra(id);
                        fila.setTipoItem("NOMENCLADOR");
                        fila.setIdPrestacion(Integer.valueOf(rs.getInt("id_prestacion")));
                        fila.setIdTipoPrestacion((Integer) rs.getObject("id_tipo_prestacion"));
                        fila.setIdTipoNomenclador((Integer) rs.getObject("id_tipo_nomenclador"));
                        fila.setCodigoNomenclador(rs.getString("codigo"));
                        fila.setDescripcionNomenclador(rs.getString("descripcion"));
                        fila.setCantidad(Integer.valueOf(rs.getInt("cantidad")));
                        fila.setObservaciones(rs.getString("observaciones"));
                        bajas.add(fila);
                    }
                    return bajas;
                } finally { rs.close(); }
            } finally { stmt.close(); }
        }

        public List<RequerimientoCompraComparativa> listarPrestadoresRectificacionCotizacion(
                int id, String enviado, String cotizado) throws Exception {
            List<RequerimientoCompraComparativa> resultado = new ArrayList<RequerimientoCompraComparativa>();
            PreparedStatement st = con.prepareStatement("SELECT * FROM compras.listar_prestadores_rectificacion_cotizacion(?, ?, ?)");
            ResultSet rs = null;
            try {
                st.setInt(1, id);
                st.setString(2, enviado);
                st.setString(3, cotizado);
                rs = st.executeQuery();
                while (rs.next()) {
                    RequerimientoCompraComparativa oferta = RequerimientoCompraComparativa.paraMapeo();
                    oferta.setIdRequerimiento(id);
                    oferta.setIdPrestador(rs.getInt("id_prestador"));
                    oferta.setPrestador(rs.getString("descripcion"));
                    oferta.setIdComparativa(rs.getInt("id_comparativa"));
                    resultado.add(oferta);
                }
                return resultado;
            } finally {
                service.cerrar(rs);
                ConnectionHelper.cerrar(st);
            }
        }

        public List<RequerimientoCompraDetalle> listarOmitidosRectificacionCotizaciones(int id, int ganador) throws Exception {
            return RequerimientoCompraComparativaServiceUtil.listarOmitidosRectificacionCotizaciones(con, id, ganador);
        }

        public List<RequerimientoCompraDetalle> listarOmitidosOfertados(int id, int ganador) throws Exception {
            return RequerimientoCompraComparativaServiceUtil.listarOmitidosOfertados(con, id, ganador);
        }

        public void registrarSustitucionDetalle(int id, int anterior, int nuevo, String motivo, String usuario, String operacion) throws Exception {
            PreparedStatement stmt = null;
            ResultSet rs = null;
            try {
                stmt = con.prepareStatement("SELECT compras.registrar_sustitucion_detalle(?, ?, ?, ?, ?, ?)");
                stmt.setInt(1, id);
                stmt.setInt(2, anterior);
                stmt.setInt(3, nuevo);
                stmt.setString(4, motivo);
                stmt.setString(5, usuario);
                stmt.setString(6, operacion);
                rs = stmt.executeQuery();
                if (!rs.next() || rs.getInt(1) != nuevo) {
                    throw new IllegalStateException("No se pudo registrar el reemplazo del detalle.");
                }
            } finally {
                service.cerrar(rs);
                ConnectionHelper.cerrar(stmt);
            }
        }

        public Map<Integer, Boolean> listarRespaldoSustituciones(int id, int prestador) throws Exception {
            PreparedStatement stmt = null;
            ResultSet rs = null;
            Map<Integer, Boolean> resultado = new HashMap<Integer, Boolean>();
            try {
                stmt = con.prepareStatement("SELECT * FROM compras.respaldo_sustituciones_detalle(?, ?)");
                stmt.setInt(1, id);
                stmt.setInt(2, prestador);
                rs = stmt.executeQuery();
                while (rs.next()) {
                    resultado.put(Integer.valueOf(rs.getInt("id_detalle")), Boolean.valueOf(rs.getBoolean("pdf_nuevo")));
                }
                return resultado;
            } finally {
                service.cerrar(rs);
                ConnectionHelper.cerrar(stmt);
            }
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

        public java.util.List<ar.com.ospim.compras.requerimientos.beans.PrestadorCotizacion>
                prestadoresRecuperacionPresupuestoRp(int id, int rp) throws Exception {
            PreparedStatement stmt = con.prepareStatement("SELECT * FROM compras.prestadores_recuperacion_presupuesto_rp(?, ?, ?)");
            ResultSet rs = null;
            try {
                stmt.setInt(1, id);
                stmt.setInt(2, rp);
                stmt.setString(3, ConfiguracionComprasHelper.getSucursalComprobanteInicialRP());
                rs = stmt.executeQuery();
                java.util.List<ar.com.ospim.compras.requerimientos.beans.PrestadorCotizacion> candidatos =
                        new java.util.ArrayList<ar.com.ospim.compras.requerimientos.beans.PrestadorCotizacion>();
                while (rs.next()) {
                    ar.com.ospim.compras.requerimientos.beans.PrestadorCotizacion p =
                            new ar.com.ospim.compras.requerimientos.beans.PrestadorCotizacion();
                    p.setIdPrestador(rs.getInt("id_prestador"));
                    p.setDescripcion(rs.getString("descripcion"));
                    candidatos.add(p);
                }
                return candidatos;
            } finally {
                service.cerrar(rs);
                ConnectionHelper.cerrar(stmt);
            }
        }

        public int presupuestoCoincidenteRp(int id, int rp) throws Exception {
            PreparedStatement stmt = con.prepareStatement("SELECT compras.presupuesto_coincidente_rp(?, ?, ?)");
            ResultSet rs = null;
            try {
                stmt.setInt(1, id);
                stmt.setInt(2, rp);
                stmt.setString(3, ConfiguracionComprasHelper.getSucursalComprobanteInicialRP());
                rs = stmt.executeQuery();
                if (!rs.next()) throw new SQLException("No se pudo cotejar el presupuesto con el RP.");
                return rs.getInt(1);
            } finally {
                service.cerrar(rs);
                ConnectionHelper.cerrar(stmt);
            }
        }

        public RequerimientoCompra bloquearReparacionAdjudicadoRp(int id) throws Exception {
            PreparedStatement stmt = con.prepareStatement("SELECT compras.bloquear_requerimiento_reclamo_prestacional(?)");
            try {
                stmt.setInt(1, id);
                stmt.execute();
            } finally {
                ConnectionHelper.cerrar(stmt);
            }
            return bloquearYObtenerRequerimiento(id);
        }

        public int repararAdjudicadoRp(int id, int rp, int presupuesto, String usuario) throws Exception {
            PreparedStatement stmt = con.prepareStatement("SELECT compras.reparar_adjudicado_rp(?, ?, ?, ?, ?)");
            try {
                stmt.setInt(1, id);
                stmt.setInt(2, rp);
                stmt.setInt(3, presupuesto);
                stmt.setString(4, usuario);
                stmt.setString(5, ConfiguracionComprasHelper.getSucursalComprobanteInicialRP());
                return FuncionesComprasJdbc.leerFilasAfectadas(stmt);
            } finally {
                ConnectionHelper.cerrar(stmt);
            }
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

        public boolean expedienteEdicionPresupuestoRp(int id, int rp) throws Exception {
            return service.expedienteEdicionPresupuestoRp(con, id, rp);
        }

        public int reemplazarPdfPresupuestoRp(int rp, RequerimientoCompraPresupuesto anterior,
                RequerimientoCompraPresupuesto nuevo, String usuario) throws Exception {
            return service.reemplazarPdfPresupuestoRp(con, rp, anterior, nuevo, usuario);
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

        public int insertarReservaCorreoAutorizacion(int id, String token,
                String usuario, String destinatarios) throws Exception {
            return service.insertarReservaCorreoAutorizacion(con, id, token, usuario, destinatarios);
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
