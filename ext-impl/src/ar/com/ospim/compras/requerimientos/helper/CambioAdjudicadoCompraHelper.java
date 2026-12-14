package ar.com.ospim.compras.requerimientos.helper;

import ar.com.ospim.compras.requerimientos.beans.CambioAdjudicadoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.theme.ThemeDisplay;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;

/** Rectificación comercial sobre el mismo expediente, RP y autorización. */
public class CambioAdjudicadoCompraHelper {
    public static class PropuestaRenglon {
        public int requerimiento, anterior, prestacion, tipo, cantidad, presupuesto;
        public long solicitud;
        public BigDecimal unitario;
        public String operacion, motivo, revision, revisionSql, respaldo, situacion, descripcion;
        public String preciosEmpresa="{}";
        public Map<String,String> vista;
        public List<Map<String,String>> renglones;
    }

    private void validarAccesoRenglon(int id, ThemeDisplay tema) {
        if (id<=0 || tema==null || !tema.isSignedIn() || tema.getUser()==null || tema.getScopeGroupId()<=0
                || tema.getUserId()!=tema.getUser().getUserId() || tema.getCompanyId()!=tema.getUser().getCompanyId()
                || !EditarRequerimientoCompraHelper.puedeRepararExpediente(tema.getUser())) {
            throw new IllegalArgumentException("Se requiere ABM de Compras para rectificar art\u00edculos/prestaciones.");
        }
    }

    public List<Map<String,String>> historialRenglones(int id, ThemeDisplay tema) throws Exception {
        validarAccesoRenglon(id,tema);
        Transaccion tx=EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        try { return tx.historialRectificacionRenglon(id); }
        finally { tx.cerrar(); }
    }

    public PropuestaRenglon revisarRenglon(PropuestaRenglon p, ThemeDisplay tema) throws Exception {
        if (p==null) throw new IllegalArgumentException("Revise la propuesta de productos.");
        validarAccesoRenglon(p.requerimiento,tema);
        Transaccion tx=EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        try { prepararRenglon(tx,p,tema);return p; }
        finally { tx.cerrar(); }
    }

    private void cargarSolicitudRenglon(Transaccion tx, PropuestaRenglon p) throws Exception {
        for (Map<String,String> fila:tx.historialRectificacionRenglon(p.requerimiento)) {
            if (Long.parseLong(fila.get("id_solicitud"))==p.solicitud && "PENDIENTE".equals(fila.get("situacion"))) {
                p.operacion=fila.get("operacion");
                p.anterior=fila.get("id_detalle_anterior")==null ? 0 : Integer.parseInt(fila.get("id_detalle_anterior"));
                p.descripcion=fila.get("descripcion_nueva");
                p.prestacion=fila.get("id_prestacion_nueva")==null ? 0 : Integer.parseInt(fila.get("id_prestacion_nueva"));
                p.tipo=fila.get("id_tipo_prestacion")==null ? 0 : Integer.parseInt(fila.get("id_tipo_prestacion"));
                p.cantidad=Integer.parseInt(fila.get("cantidad"));p.unitario=new BigDecimal(fila.get("unitario"));
                p.presupuesto=Integer.parseInt(fila.get("id_presupuesto"));p.respaldo=fila.get("respaldo");
                p.preciosEmpresa=fila.get("precios_empresa");
                if (p.motivo==null || p.motivo.trim().length()==0) p.motivo=fila.get("motivo");
                return;
            }
        }
        throw new IllegalArgumentException("La solicitud elegida ya no esta pendiente en este requerimiento.");
    }

    private void prepararRenglon(Transaccion tx, PropuestaRenglon p, ThemeDisplay tema) throws Exception {
        if (p.solicitud>0) cargarSolicitudRenglon(tx,p);
        if (p.motivo==null || p.motivo.trim().length()==0 || p.motivo.trim().length()>500 || p.unitario==null) {
            throw new IllegalArgumentException("Complete la propuesta e indique un motivo de hasta 500 caracteres.");
        }
        p.vista=p.solicitud>0 ? tx.revisarSolicitudRenglon(p.requerimiento,p.solicitud)
            : tx.revisarRectificacionRenglon(p.requerimiento,p.operacion,p.anterior,p.prestacion,p.tipo,p.cantidad,p.unitario,p.presupuesto,p.preciosEmpresa,p.descripcion);
        BigDecimal maximo=ConfiguracionComprasHelper.resolverMaxImporteOrdenCompra(tx.getConfiguracionCompra(ConfiguracionComprasHelper.CONFIG_OC_MAX_IMPORTE));
        if (new BigDecimal(p.vista.get("total_nuevo")).compareTo(maximo)>0) throw new IllegalArgumentException("El importe supera el maximo configurado para Compras.");
        RequerimientoCompraPresupuesto fuente=tx.bloquearDocumento(p.requerimiento,p.presupuesto);
        if (fuente==null || !fuente.isActivo() || (!fuente.isPresupuestoPrestador() && !fuente.isCotizacionEmpresa())) {
            throw new IllegalArgumentException("Seleccione un presupuesto vigente de este requerimiento.");
        }
        if (fuente.isCotizacionEmpresa()) new PresupuestoCompraHelper().validarDatosEmpresaCotizacion(tx,
                fuente.getEmpresaCuit(),fuente.getEmpresaSucursal(),fuente.getDescripcionEmpresa(),1);
        String respaldo=EditarRequerimientoCompraHelper.huellaRespaldoAdjudicado(fuente,tema,"RENGLONES");
        if (p.solicitud>0 && !respaldo.equals(p.respaldo)) throw new IllegalArgumentException("El PDF del presupuesto cambio. Prepare una nueva propuesta con el original vigente.");
        p.respaldo=respaldo;p.revisionSql=p.vista.get("revision");
        StringBuffer identidad=new StringBuffer();agregar(identidad,p.revisionSql);agregar(identidad,respaldo);
        agregar(identidad,Long.valueOf(p.solicitud));
        p.revision=sha256(identidad);
        p.situacion=vacio(p.vista.get("area")) ? "APLICADA" : "PENDIENTE";
        p.renglones=filasRenglon(p.vista.get("renglones"));
    }

    public static List<Map<String,String>> filasRenglon(String json) throws Exception {
        org.json.JSONArray filas=new org.json.JSONArray(json);
        List<Map<String,String>> resultado=new java.util.ArrayList<Map<String,String>>();
        for (int i=0;i<filas.length();i++) {
            org.json.JSONObject f=filas.getJSONObject(i);
            Map<String,String> fila=new java.util.LinkedHashMap<String,String>();
            fila.put("codigo",f.optString("codigo_nomenclador",f.optString("troquel","")));
            fila.put("descripcion",f.optString("descripcion_nomenclador",f.optString("nombre_medicamento",f.optString("observaciones",""))));
            fila.put("cantidad",f.optString("cantidad","0"));
            fila.put("unitario",f.optString("precio_unitario_estimado","0"));
            fila.put("total",f.optString("precio_total_estimado","0"));
            resultado.add(fila);
        }
        return resultado;
    }

    public PropuestaRenglon confirmarRenglon(PropuestaRenglon p, String revision, ThemeDisplay tema) throws Exception {
        if (p==null || revision==null || !revision.matches("[0-9a-f]{64}")) throw new IllegalArgumentException("Vuelva a revisar los productos propuestos.");
        validarAccesoRenglon(p.requerimiento,tema);
        Transaccion tx=EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        boolean confirmando=false;
        try {
            tx.bloquearImpactoCambioAdjudicado(p.requerimiento);
            prepararRenglon(tx,p,tema);
            if (!revision.equals(p.revision)) throw new IllegalArgumentException("Los datos, el presupuesto o el RP cambiaron. Revise la propuesta actual.");
            String usuario=tema.getUser().getScreenName();
            if (p.solicitud==0) p.solicitud=tx.registrarRectificacionRenglon(p.requerimiento,p.operacion,p.anterior,p.prestacion,
                p.tipo,p.cantidad,p.unitario,p.presupuesto,p.revisionSql,p.respaldo,p.motivo.trim(),usuario,p.preciosEmpresa,p.descripcion);
            if (vacio(p.vista.get("area"))) {
                RequerimientoCompra actual=tx.bloquearYObtenerRequerimiento(p.requerimiento);
                if (actual.getIdPrestadorAdjudicadoInt()>0) tx.registrarVersionOferta(p.requerimiento,actual.getIdPrestadorAdjudicadoInt(),usuario);
                int anterior=Integer.parseInt(p.vista.get("id_orden"));
                tx.prepararOrdenRectificacionRenglon(p.requerimiento,p.solicitud,anterior);
                if (anterior>0) tx.prepararSustitucionOrdenCambioAdjudicado(p.requerimiento,anterior,usuario);
                Map<String,String> aplicar=tx.revisarSolicitudRenglon(p.requerimiento,p.solicitud);
                if (!vacio(aplicar.get("area"))) throw new IllegalArgumentException(aplicar.get("consecuencia"));
                tx.aplicarRectificacionRenglon(p.requerimiento,p.solicitud,aplicar.get("revision"),usuario);
                int nueva=anterior>0 ? tx.sustituirOrdenCambioAdjudicado(p.requerimiento,anterior,p.presupuesto,usuario) : 0;
                tx.finalizarRectificacionRenglon(p.requerimiento,p.solicitud,aplicar.get("revision"),nueva,p.motivo.trim(),usuario);
            } else {
                tx.actualizarPendienteRectificacionRenglon(p.requerimiento,p.solicitud,p.revisionSql,p.motivo.trim(),usuario);
            }
            confirmando=true;tx.commit();return p;
        } catch (Exception error) {
            try { tx.rollback(); } catch (Exception falloRollback) {
                error.addSuppressed(falloRollback);throw new Exception("No se pudo confirmar la rectificacion. Consulte su historial antes de repetirla.",error);
            }
            if (confirmando) throw new Exception("No se pudo confirmar la rectificacion. Consulte su historial antes de repetirla.",error);
            if (error instanceof java.sql.SQLException) {
                _log.warn("No se pudo aplicar la rectificacion de productos. Requerimiento="+p.requerimiento,error);
                throw new IllegalArgumentException("Los productos o sus movimientos cambiaron. Vuelva a revisar la propuesta.");
            }
            throw error;
        } finally { tx.cerrar(); }
    }

    private static final Log _log = LogFactoryUtil.getLog(CambioAdjudicadoCompraHelper.class);

    public List<CambioAdjudicadoCompra> listar(int id) throws Exception {
        Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        try {
            return tx.listarCambiosAdjudicado(id);
        } finally {
            tx.cerrar();
        }
    }

    public CambioAdjudicadoCompra previsualizar(int id, int nuevo, ThemeDisplay contexto) throws Exception {
        validarAcceso(id, nuevo, contexto);
        Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        try {
            tx.bloquearImpactoCambioAdjudicado(id);
            CambioAdjudicadoCompra propuesta = preparar(tx, id, nuevo, contexto, tx.listarCambiosAdjudicado(id));
            tx.rollback();
            return propuesta;
        } finally {
            tx.cerrar();
        }
    }

    public CambioAdjudicadoCompra confirmar(int id, int nuevo, ThemeDisplay contexto, String revision,
            String motivo, String usuario) throws Exception {
        validarAcceso(id, nuevo, contexto);
        if (!contexto.getUser().getScreenName().equals(usuario) || motivo == null || motivo.trim().length() == 0
                || motivo.trim().length() > 500 || revision == null || !revision.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Revise la propuesta e indique un motivo de hasta 500 caracteres.");
        }
        Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        boolean confirmando = false;
        try {
            tx.bloquearImpactoCambioAdjudicado(id);
            List<CambioAdjudicadoCompra> historial = tx.listarCambiosAdjudicado(id);
            CambioAdjudicadoCompra confirmado = buscarConfirmada(historial, nuevo, revision);
            if (confirmado != null) {
                tx.rollback();
                return confirmado;
            }
            CambioAdjudicadoCompra c = preparar(tx, id, nuevo, contexto, historial);
            if (!revision.equals(c.getRevision())) {
                throw new IllegalArgumentException("Cambió la oferta, el expediente o una operación vinculada. Revise la propuesta actual.");
            }
            c.setUsuario(usuario);
            c.setMotivo(motivo.trim());
            guardarPropuesta(tx, c);
            confirmando = true;
            tx.commit();
            return c;
        } catch (Exception error) {
            try {
                tx.rollback();
            } catch (Exception fallo) {
                _log.error("No se pudo confirmar el rollback del cambio de adjudicado. Compra " + id, fallo);
                throw new Exception("No se pudo confirmar la operación. Consulte su historial antes de repetirla.", error);
            }
            if (confirmando) throw new Exception("No se pudo confirmar el guardado. Consulte el historial de la compra.", error);
            if (error instanceof java.sql.SQLException && "55P03".equals(((java.sql.SQLException)error).getSQLState())) {
                throw new IllegalArgumentException("Otra operación está actualizando la compra o sus movimientos. Vuelva a revisar el impacto y confirme de nuevo.", error);
            }
            throw error;
        } finally {
            tx.cerrar();
        }
    }

    private CambioAdjudicadoCompra buscarConfirmada(List<CambioAdjudicadoCompra> historial, int nuevo, String revision) {
        for (CambioAdjudicadoCompra registrado : historial) {
            if (registrado.getIdNuevo() == nuevo && (revision.equals(registrado.getRevision())
                    || revision.equals(registrado.getRevisionResolucion()))) return registrado;
        }
        return null;
    }

    private void guardarPropuesta(Transaccion tx, CambioAdjudicadoCompra c) throws Exception {
        int id = c.getIdRequerimiento();
        int nuevo = c.getIdNuevo();
        String usuario = c.getUsuario();
        if (!"PENDIENTE".equals(c.getSituacion()) && !"APLICADA".equals(c.getSituacion())) {
            throw new IllegalArgumentException("Revise la situacion de la propuesta antes de confirmar.");
        }
        int pendiente = c.getIdSolicitud();
        int solicitud = tx.registrarSolicitudCambioAdjudicado(c, pendiente);
        c.setIdSolicitud(solicitud);
        if (solicitud != pendiente) {
            for (int i = 0; i < c.getDetallesNuevos().size(); i++) {
                tx.registrarDetalleCambioAdjudicado(solicitud, c.getDetallesAnteriores().get(i), c.getDetallesNuevos().get(i));
            }
        }
        if ("PENDIENTE".equals(c.getSituacion())) return;
        tx.registrarVersionOferta(id, c.getIdAnterior(), usuario);
        if (c.getIdOrdenAnterior() > 0) {
            tx.prepararSustitucionOrdenCambioAdjudicado(id, c.getIdOrdenAnterior(), usuario);
        }
        tx.aplicarCambioAdjudicadoRp(id, c.getIdRp(), c.getIdAnterior(), nuevo, c.getIdPresupuesto(),
                c.getDetallesNuevos(), usuario);
        tx.marcarOfertaAdjudicada(id, nuevo, usuario);
        if (c.getIdOrdenAnterior() > 0) {
            c.setIdOrdenNueva(tx.sustituirOrdenCambioAdjudicado(id, c.getIdOrdenAnterior(), c.getIdPresupuesto(), usuario));
        }
        tx.finalizarCambioAdjudicado(c);
        tx.actualizarSolicitudAutorizacion(id, "ADJUDICACION", solicitud, usuario);
    }

    private void validarAcceso(int id, int nuevo, ThemeDisplay contexto) {
        if (id <= 0 || nuevo <= 0 || contexto == null || !contexto.isSignedIn()
                || contexto.getPermissionChecker() == null || contexto.getUserId() != contexto.getPermissionChecker().getUserId()
                || !EditarRequerimientoCompraHelper.puedeRepararExpediente(contexto.getUser())) {
            throw new IllegalArgumentException("Se requiere permiso de ABM Compras para rectificar el adjudicado.");
        }
    }

    private CambioAdjudicadoCompra preparar(Transaccion tx, int id, int nuevo, ThemeDisplay contexto,
            List<CambioAdjudicadoCompra> historial) throws Exception {
        RequerimientoCompra req = tx.bloquearYObtenerRequerimiento(id);
        if (req == null) throw new IllegalArgumentException("No se encontró el requerimiento seleccionado.");
        int anterior = req.getIdPrestadorAdjudicadoInt();
        if (anterior <= 0) throw new IllegalArgumentException("Identifique y respalde el adjudicado anterior antes de rectificar esta compra.");
        if (anterior == nuevo && !tx.tieneOfertaPendienteAdjudicacion(id)) {
            throw new IllegalArgumentException("La oferta coincide con la adjudicacion vigente. Cargue primero su nueva version.");
        }
        EditarRequerimientoCompraHelper edicion = new EditarRequerimientoCompraHelper();
        CambioAdjudicadoCompra c = tx.obtenerImpactoCambioAdjudicado(id, anterior);
        c.setIdAnterior(anterior);
        c.setIdNuevo(nuevo);
        c.setDetallesAnteriores(edicion.obtenerRenglonesCambioAdjudicado(tx, req, anterior));
        c.setDetallesNuevos(edicion.validarOfertaCambioAdjudicado(tx, req, anterior, nuevo, contexto.getScopeGroupId()));
        RequerimientoCompraPresupuesto doc = presupuestoVigente(tx, id, nuevo);
        c.setIdPresupuesto(doc.getIdRequerimientoPresupuesto().intValue());
        if (vacio(c.getProveedorAnterior())) c.setProveedorAnterior("Prestador " + anterior);
        c.setProveedorNuevo(doc.getDescripcionPrestador() == null ? String.valueOf(nuevo) : doc.getDescripcionPrestador());
        c.setTotalAnterior(total(c.getDetallesAnteriores()));
        c.setTotalNuevo(total(c.getDetallesNuevos()));
        tx.cargarCondicionesCambioAdjudicado(c);
        StringBuffer identidad = new StringBuffer();
        agregar(identidad, Integer.valueOf(id));
        agregar(identidad, Integer.valueOf(anterior));
        agregar(identidad, Integer.valueOf(nuevo));
        agregar(identidad, c.getProveedorAnterior());
        agregar(identidad, c.getProveedorNuevo());
        agregar(identidad, c.getCondicionesAnteriores());
        agregar(identidad, c.getCondicionesNuevas());
        agregarRenglones(identidad, c.getDetallesAnteriores());
        agregarRenglones(identidad, c.getDetallesNuevos());
        c.setRevisionComercial(EditarRequerimientoCompraHelper.huellaRespaldoAdjudicado(doc, contexto, sha256(identidad)));
        if (!req.isActivo() || req.isAnulado()) {
            c.setAreaPendiente("Compras");
            c.setConsecuencia("La compra está anulada o dada de baja. Debe reactivarse formalmente antes de aplicar el cambio.");
        } else if (vacio(c.getAreaPendiente()) && c.getIdRp() > 0) {
            String impedimento = tx.impedimentoPrestacionesCambio(id, c.getIdRp(), c.getDetallesNuevos());
            if (!vacio(impedimento)) {
                c.setAreaPendiente("Autorizaciones");
                c.setConsecuencia(impedimento);
            }
        }
        c.setSituacion(vacio(c.getAreaPendiente()) ? "APLICADA" : "PENDIENTE");
        for (CambioAdjudicadoCompra previa : historial) {
            if ("PENDIENTE".equals(previa.getSituacion())) {
                c.setIdSolicitud(previa.getIdSolicitud());
                if (!c.getRevisionComercial().equals(previa.getRevisionComercial())) {
                    c.setConsecuencia(c.getConsecuencia() + " La confirmación reemplazará la rectificación pendiente " + previa.getIdSolicitud() + ".");
                }
                break;
            }
        }
        StringBuffer version = new StringBuffer();
        agregar(version, c.getRevisionComercial());
        agregar(version, c.getHuellaImpacto());
        agregar(version, c.getAreaPendiente());
        agregar(version, c.getConsecuencia());
        agregar(version, Integer.valueOf(c.getIdSolicitud()));
        agregar(version, Integer.valueOf(historial.isEmpty() ? 0 : historial.get(0).getIdSolicitud()));
        c.setRevision(sha256(version));
        return c;
    }

    private RequerimientoCompraPresupuesto presupuestoVigente(Transaccion tx, int id, int nuevo) throws Exception {
        for (RequerimientoCompraPresupuesto doc : tx.listarDocumentos(id, RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_PRESUPUESTO)) {
            if (doc.isActivo() && Integer.valueOf(nuevo).equals(doc.getIdPrestador())) {
                RequerimientoCompraPresupuesto actual = tx.bloquearDocumento(id, doc.getIdRequerimientoPresupuesto().intValue());
                if (actual != null && actual.isActivo() && actual.isPresupuestoPrestador()
                        && Integer.valueOf(nuevo).equals(actual.getIdPrestador())) return actual;
            }
        }
        throw new IllegalArgumentException("El presupuesto elegido ya no está vigente.");
    }

    private static BigDecimal total(List<RequerimientoCompraDetalle> renglones) {
        BigDecimal suma = BigDecimal.ZERO;
        for (RequerimientoCompraDetalle d : renglones) {
            if (d.getCantidadInt() <= 0) continue;
            if (d.getPrecioTotalEstimado() == null) return null;
            suma = suma.add(d.getPrecioTotalEstimado());
        }
        return suma;
    }

    private static void agregarRenglones(StringBuffer identidad, List<RequerimientoCompraDetalle> renglones) {
        for (RequerimientoCompraDetalle d : renglones) {
            agregar(identidad, d.getId());
            agregar(identidad, d.getIdPrestacion());
            agregar(identidad, d.getDescripcionItemVisible());
            agregar(identidad, d.getCantidad());
            agregar(identidad, d.getPrecioUnitarioEstimado());
            agregar(identidad, d.getPrecioTotalEstimado());
        }
    }

    private static void agregar(StringBuffer texto, Object dato) {
        if (dato == null) texto.append("-1:");
        else {
            String valor = dato.toString();
            texto.append(valor.length()).append(':').append(valor);
        }
    }

    private static String sha256(StringBuffer texto) throws Exception {
        byte[] bytes = MessageDigest.getInstance("SHA-256").digest(texto.toString().getBytes("UTF-8"));
        StringBuilder hex = new StringBuilder(bytes.length * 2);
        for (int i = 0; i < bytes.length; i++) {
            hex.append(Character.forDigit((bytes[i] & 255) >> 4, 16));
            hex.append(Character.forDigit(bytes[i] & 15, 16));
        }
        return hex.toString();
    }

    private static boolean vacio(String valor) {
        return valor == null || valor.trim().length() == 0;
    }
}
