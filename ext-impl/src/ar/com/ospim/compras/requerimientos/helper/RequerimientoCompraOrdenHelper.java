package ar.com.ospim.compras.requerimientos.helper;

import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativaDetalle;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrden;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraOrdenSuministro;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraReclamoPrestacional;
import ar.com.ospim.compras.requerimientos.service.BusquedaRequerimientoCompraServiceUtil;
import ar.com.ospim.compras.requerimientos.service.RequerimientoCompraComparativaServiceUtil;
import ar.com.ospim.compras.requerimientos.service.RequerimientoCompraOrdenServiceUtil;
import ar.com.ospim.compras.requerimientos.service.RequerimientoCompraOrdenServiceUtil.Transaccion;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import java.math.BigDecimal;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Adapta la validacion de adjudicaciones de EditarRequerimientoCompraHelper y
 * la carga de importes/fechas de RequerimientoCompraComparativaHelper.
 * La emision posterior al guardado sigue EditarOrdenesPagoOspimAction.
 */
public class RequerimientoCompraOrdenHelper {

    public static final int ANIOS_ENTREGA_ESTIMADA = 2;
    private static final ZoneId ZONA_COMPRAS = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final DateTimeFormatter FORMATO_ENTREGA = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);

    private static final Log _log = LogFactoryUtil.getLog(RequerimientoCompraOrdenHelper.class);

    /** Consulta el seguimiento de una OC ya preparada para su vista de suministro. */
    public RequerimientoCompraOrdenSuministro cargarSuministro(RequerimientoCompraOrden orden)
            throws Exception {
        if (orden == null || orden.getIdOrdenCompra() <= 0
                || orden.getRequerimiento() == null
                || !orden.getRequerimiento().isActivo()
                || !orden.getRequerimiento().isOrdenCompra()
                || orden.getIdRequerimientoCompra() <= 0
                || orden.getIdRequerimientoCompra()
                    != orden.getRequerimiento().getIdRequerimientoCompra()) {
            throw new IllegalArgumentException("La Orden de Compra emitida ya no esta disponible.");
        }
        RequerimientoCompraOrdenSuministro datos = obtenerSuministro(orden.getIdOrdenCompra());
        if (datos == null) {
            datos = new RequerimientoCompraOrdenSuministro();
            datos.setIdOrdenCompra(orden.getIdOrdenCompra());
        } else {
            validarSuministroCargado(datos, orden.getIdOrdenCompra());
        }
        return datos;
    }

    public void darDeBaja(int idRequerimiento, int idOrden, int version, String usuario)
            throws Exception {
        if (idRequerimiento <= 0 || idOrden <= 0 || version < 0 || version == Integer.MAX_VALUE) {
            throw new IllegalArgumentException("No se pudo identificar la Orden de Compra a dar de baja.");
        }
        String auditoria = texto(usuario, 100, true, "Usuario de auditoria");
        Transaccion tx = abrirTransaccion();
        try {
            RequerimientoCompra requerimiento = cargarRequerimiento(idRequerimiento, tx);
            if (requerimiento.getEstado() != estado(tx, "ORDEN_COMPRA")) {
                throw new IllegalArgumentException("El requerimiento ya no tiene una Orden de Compra emitida.");
            }
            int resultado = tx.darDeBaja(idRequerimiento, idOrden, version, auditoria);
            if (resultado == -1) {
                RequerimientoCompraOrden orden = tx.obtenerOrden(idRequerimiento);
                String referenciaRp = orden != null && orden.getIdOrdenCompra() == idOrden
                        && orden.getIdReclamoPrestacional() > 0 ? ", RP " + orden.getIdReclamoPrestacional() : "";
                throw new IllegalArgumentException("La OC " + idOrden + " (requerimiento " + idRequerimiento
                        + referenciaRp + ") tiene movimientos contables asociados. Consulte el control de "
                        + "facturación y liquidación de la OC y solicite la revisión a Liquidaciones o Reintegros.");
            }
            if (resultado == -2) {
                throw new IllegalArgumentException("El RP tiene un comprobante fiscal asociado. No se puede dar de baja la Orden de Compra.");
            }
            if (resultado == -3) {
                throw new IllegalArgumentException("El correo de autorizacion esta en curso o requiere conciliacion antes de dar de baja la OC.");
            }
            if (resultado == 0) {
                throw new IllegalArgumentException("La Orden de Compra ya no esta vigente o fue modificada. Actualice la pantalla.");
            }
            if (resultado != 1 || tx.obtenerOrden(idRequerimiento) != null) {
                throw new IllegalStateException("No se pudo confirmar la baja de la Orden de Compra.");
            }
            RequerimientoCompra reabierto = tx.bloquearYObtenerRequerimiento(idRequerimiento);
            if (reabierto == null || !reabierto.isActivo() || reabierto.getEstado() != estado(tx, "A_COTIZAR")) {
                throw new IllegalStateException("No se pudo confirmar el retorno del requerimiento a cotizacion.");
            }
            tx.commit();
        } catch (Exception e) {
            revertir(tx, e);
            throw e;
        } finally {
            tx.cerrar();
        }
    }

    /** Guarda el seguimiento sin alterar las condiciones ni la version comercial de la OC. */
    public RequerimientoCompraOrdenSuministro guardarSuministro(int idRequerimiento,
            int idOrden, int version, Map<String, String> entrada, String usuario)
            throws Exception {
        if (idRequerimiento <= 0 || idOrden <= 0 || version < 0
                || version == Integer.MAX_VALUE) {
            throw new IllegalArgumentException("No se pudo identificar la gestion de suministro.");
        }
        if (entrada == null) {
            throw new IllegalArgumentException("No se recibieron los datos de la gestion de suministro.");
        }
        String auditoria = texto(usuario, 100, true, "Usuario de auditoria");
        RequerimientoCompraOrdenSuministro cambio = new RequerimientoCompraOrdenSuministro();
        cambio.setIdOrdenCompra(idOrden);
        cambio.setVersionEdicion(version);
        cambio.setFechaContacto(fechaContactoSuministro(entrada.get("fecha_contacto")));
        cambio.setPersonaContactada(texto(entrada.get("suministro_persona"), 100, false, "Persona contactada"));
        cambio.setMedioContacto(texto(entrada.get("suministro_medio"), 100, false, "Medio de contacto"));
        cambio.setDetalle(texto(entrada.get("suministro_detalle"), 4000, false, "Detalle de la gestion"));
        String calificacion = null;
        int versionSeguimiento = 0;
        if (entrada.containsKey("suministro_calificacion") || entrada.containsKey("version_seguimiento")) {
            if (!entrada.containsKey("suministro_calificacion")) {
                throw new IllegalArgumentException("No se recibio la calificacion del proveedor.");
            }
            calificacion = RequerimientoCompraOrdenSeguimientoHelper.calificacionProveedor(
                    entrada.get("suministro_calificacion"));
            try {
                versionSeguimiento = Integer.parseInt(entrada.get("version_seguimiento"));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("La version de la calificacion del proveedor no es valida.");
            }
            if (versionSeguimiento < 0 || versionSeguimiento == Integer.MAX_VALUE) {
                throw new IllegalArgumentException("La version de la calificacion del proveedor no es valida.");
            }
        }
        boolean encuesta = entrada.containsKey("suministro_recepcion");
        if (encuesta != entrada.containsKey("suministro_satisfaccion")) {
            throw new IllegalArgumentException("No se recibieron ambas respuestas de la encuesta de suministro.");
        }
        if (encuesta) {
            cambio.setRecepcionSuministro(recepcionSuministro(entrada.get("suministro_recepcion")));
            cambio.setSatisfaccionEntrega(satisfaccionEntrega(entrada.get("suministro_satisfaccion")));
        } else {
            cambio.setRespuesta1(respuestaSuministro(entrada.get("suministro_pregunta_1")));
            cambio.setRespuesta2(respuestaSuministro(entrada.get("suministro_pregunta_2")));
            cambio.setRespuesta3(respuestaSuministro(entrada.get("suministro_pregunta_3")));
            cambio.setRespuesta4(respuestaSuministro(entrada.get("suministro_pregunta_4")));
            cambio.setRespuesta5(respuestaSuministro(entrada.get("suministro_pregunta_5")));
        }
        Transaccion tx = abrirTransaccion();
        try {
            RequerimientoCompra requerimiento = cargarRequerimiento(idRequerimiento, tx);
            RequerimientoCompraOrden orden = tx.obtenerOrden(idRequerimiento);
            if (requerimiento.getEstado() != estado(tx, "ORDEN_COMPRA")
                    || orden == null || orden.getIdOrdenCompra() != idOrden
                    || orden.getIdRequerimientoCompra() != idRequerimiento) {
                throw new IllegalArgumentException("La Orden de Compra emitida ya no esta disponible.");
            }
            RequerimientoCompraOrdenSuministro actual = tx.obtenerSuministro(idOrden);
            if (actual != null) validarSuministroCargado(actual, idOrden);
            if (version != (actual == null ? 0 : actual.getVersionEdicion())) {
                throw new IllegalArgumentException(
                        "La gestion de suministro fue modificada por otro usuario. Actualice la pantalla.");
            }
            if (actual != null) {
                if (encuesta) {
                    cambio.setRespuesta1(actual.getRespuesta1());
                    cambio.setRespuesta2(actual.getRespuesta2());
                    cambio.setRespuesta3(actual.getRespuesta3());
                    cambio.setRespuesta4(actual.getRespuesta4());
                    cambio.setRespuesta5(actual.getRespuesta5());
                } else {
                    cambio.setRecepcionSuministro(actual.getRecepcionSuministro());
                    cambio.setSatisfaccionEntrega(actual.getSatisfaccionEntrega());
                }
            }
            int filas = actual == null ? tx.insertarSuministro(cambio, auditoria)
                    : tx.actualizarSuministro(cambio, auditoria);
            if (filas != 1) {
                throw new IllegalArgumentException(
                        "La gestion de suministro fue modificada por otro usuario. Actualice la pantalla.");
            }
            RequerimientoCompraOrdenSuministro guardada = tx.obtenerSuministro(idOrden);
            if (guardada == null || guardada.getIdOrdenCompra() != idOrden
                    || guardada.getVersionEdicion() != version + 1) {
                throw new IllegalStateException("No se pudo confirmar el guardado de la gestion de suministro.");
            }
            validarSuministroCargado(guardada, idOrden);
            if (calificacion != null
                    && tx.guardarCalificacionProveedor(idOrden, versionSeguimiento, calificacion, auditoria) != 1) {
                throw new IllegalArgumentException(
                        "La calificacion del proveedor fue modificada por otro usuario. Actualice la pantalla.");
            }
            tx.commit();
            return guardada;
        } catch (Exception e) { revertir(tx, e); throw e; }
        finally { tx.cerrar(); }
    }

    private Date fechaContactoSuministro(String entrada) {
        String valor = texto(entrada, 10, false, "Fecha de contacto");
        if (valor.length() == 0) return null;
        if (!valor.matches("[0-9]{2}/[0-9]{2}/[0-9]{4}")) {
            throw new IllegalArgumentException("La fecha de contacto debe tener formato dd/MM/yyyy.");
        }
        SimpleDateFormat formato = new SimpleDateFormat("dd/MM/yyyy");
        formato.setLenient(false);
        try { return formato.parse(valor); }
        catch (ParseException e) {
            throw new IllegalArgumentException("La fecha de contacto no es valida.");
        }
    }

    private String respuestaSuministro(String entrada) {
        String valor = texto(entrada, 15, false, "Respuesta de seguimiento");
        if (valor.length() > 0 && !"SI".equals(valor) && !"NO".equals(valor)
                && !"NO_CORRESPONDE".equals(valor)) {
            throw new IllegalArgumentException("La respuesta de seguimiento no es valida.");
        }
        return valor;
    }

    private String recepcionSuministro(String entrada) {
        String valor = texto(entrada, 15, false, "Recepcion del suministro");
        if (valor.length() > 0 && !"SI".equals(valor) && !"PARCIALMENTE".equals(valor)
                && !"NO".equals(valor)) {
            throw new IllegalArgumentException("La respuesta de recepcion del suministro no es valida.");
        }
        return valor;
    }

    private String satisfaccionEntrega(String entrada) {
        String valor = texto(entrada, 20, false, "Satisfaccion con la entrega");
        if (valor.length() > 0 && !"MUY_SATISFECHO".equals(valor) && !"SATISFECHO".equals(valor)
                && !"NEUTRAL".equals(valor) && !"INSATISFECHO".equals(valor)
                && !"MUY_INSATISFECHO".equals(valor)) {
            throw new IllegalArgumentException("La respuesta de satisfaccion con la entrega no es valida.");
        }
        return valor;
    }

    private void validarSuministroCargado(RequerimientoCompraOrdenSuministro datos, int idOrden) {
        if (datos.getIdOrdenCompra() != idOrden || datos.getVersionEdicion() <= 0) {
            throw new IllegalStateException("La gestion de suministro guardada no corresponde a la OC.");
        }
        texto(datos.getPersonaContactada(), 100, false, "Persona contactada");
        texto(datos.getMedioContacto(), 100, false, "Medio de contacto");
        texto(datos.getDetalle(), 4000, false, "Detalle de la gestion");
        respuestaSuministro(datos.getRespuesta1());
        respuestaSuministro(datos.getRespuesta2());
        respuestaSuministro(datos.getRespuesta3());
        respuestaSuministro(datos.getRespuesta4());
        respuestaSuministro(datos.getRespuesta5());
        recepcionSuministro(datos.getRecepcionSuministro());
        satisfaccionEntrega(datos.getSatisfaccionEntrega());
    }

    protected RequerimientoCompraOrdenSuministro obtenerSuministro(int idOrden) throws Exception {
        return RequerimientoCompraOrdenServiceUtil.obtenerSuministro(idOrden);
    }

    /** Revalida la OC vigente antes de actualizar el contacto de su afiliado. */
    public void validarAfiliadoContactoOrden(int id, String cuilTitular,
            int integrante) throws Exception {
        RequerimientoCompra requerimiento = cargarRequerimiento(id, null);
        RequerimientoCompraOrden orden = obtenerOrden(id);
        String cuilEsperado = WebKeysCompras.trimToNull(
                requerimiento.getAfiliadoCuilTitular());
        if (!requerimiento.isOrdenCompra()
                || requerimiento.getIdRequerimientoCompra() != id
                || orden == null || orden.getIdOrdenCompra() <= 0
                || orden.getIdRequerimientoCompra() != id
                || !requerimiento.tieneAfiliadoInformado()
                || cuilEsperado == null
                || !cuilEsperado.equals(WebKeysCompras.trimToNull(cuilTitular))
                || requerimiento.getAfiliadoInt().intValue() != integrante) {
            throw new IllegalArgumentException(
                    "El afiliado no corresponde a una Orden de Compra emitida y vigente.");
        }
    }

    public RequerimientoCompraOrden preparar(int id, String nombreUsuario)
            throws Exception {
        RequerimientoCompraOrden orden = prepararParaGuardar(id, nombreUsuario);
        completarDatosConsulta(orden, orden.getRequerimiento());
        return orden;
    }

    /** Vista previa del correo; adapta prepararPrestador sin emitir ni guardar una OC. */
    public RequerimientoCompraOrden prepararParaAutorizacion(int id, String nombreUsuario)
            throws Exception {
        RequerimientoCompra r = cargarRequerimiento(id, null);
        if (!WebKeysCompras.esParaAutorizar(r.getEstado()) || esEmpresa(r, null)
                || obtenerOrden(id) != null) {
            throw new IllegalArgumentException(
                    "El requerimiento debe estar PARA AUTORIZAR y no tener una Orden de Compra emitida.");
        }
        RequerimientoCompraReclamoPrestacional relacion = obtenerRelacionRp(id);
        if (relacion == null || !relacion.isVinculado() || relacion.getBajaFecha() != null
                || relacion.getIdRequerimientoCompra() != id) {
            throw new IllegalArgumentException("El Reclamo Prestacional vinculado ya no esta disponible.");
        }
        validarDetalles(r, false, null);
        RequerimientoCompraOrden orden = new RequerimientoCompraOrden();
        orden.setIdRequerimientoCompra(id);
        orden.setRequerimiento(r);
        // Fecha del documento previo, sin alta, numero ni fecha de entrega definitiva.
        orden.setFechaEmision(new Date());
        orden.setIva(BigDecimal.ZERO);
        orden.setIibb(BigDecimal.ZERO);
        orden.setConfeccionadoPor(texto(nombreUsuario, 250, true, "Confeccionado por"));
        orden.setSolicitante(texto(r.getAltaUsr(), 250, false, "Solicitante"));
        orden.setObservaciones(texto(r.getObservaciones(), 4000, false, "Observaciones"));
        prepararPrestador(r, orden, null);
        completarDatosConsulta(orden, r);
        return orden;
    }

    /** Prepara los datos propios para validar y guardar sin consultar padrones de presentacion. */
    public RequerimientoCompraOrden prepararParaGuardar(int id, String nombreUsuario)
            throws Exception {
        return prepararParaGuardar(null, id, nombreUsuario);
    }

    private RequerimientoCompraOrden prepararParaGuardar(Transaccion tx,int id,String nombreUsuario)
            throws Exception {
        return prepararParaGuardar(tx, id, nombreUsuario, false);
    }

    private RequerimientoCompraOrden prepararParaGuardar(Transaccion tx, int id, String nombreUsuario,
            boolean conciliacion) throws Exception {
        RequerimientoCompra r = cargarRequerimiento(id,tx);
        RequerimientoCompraOrden existente = tx == null ? obtenerOrden(id) : tx.obtenerOrden(id);
        if (existente != null) {
            if (tx != null && r.getEstado() != estado(tx,"ORDEN_COMPRA")
                    && r.getEstado() != estado(tx,"AUTORIZADO")) throw new IllegalArgumentException("La Orden de Compra no esta disponible en el estado vigente.");
            if (tx != null && tx.obtenerRequerimientoOrigenOrden(existente.getIdOrdenCompra()) != id)
                throw new IllegalStateException("La cotizacion de origen no corresponde al requerimiento.");
            existente.setRequerimiento(r);
            return existente;
        }
        boolean previa = conciliacion && tx != null && (r.getEstado() == estado(tx, "RECLAMO_RP")
                || r.getEstado() == estado(tx, "PARA_AUTORIZAR"));
        if (!previa && (tx == null ? !WebKeysCompras.esAutorizado(r.getEstado()) : r.getEstado() != estado(tx,"AUTORIZADO"))) {
            if (tx == null ? r.isOrdenCompra() : r.getEstado() == estado(tx, "ORDEN_COMPRA")) {
                throw new IllegalArgumentException("La Orden de Compra emitida ya no esta disponible.");
            }
            throw new IllegalArgumentException(
                    "El requerimiento debe estar AUTORIZADO para Crear Orden de Compra.");
        }
        return prepararNueva(tx, id, r, nombreUsuario);
    }

    private RequerimientoCompraOrden prepararNueva(Transaccion tx, int id, RequerimientoCompra r, String nombreUsuario)
            throws Exception {
        validarDetalles(r, esEmpresa(r,tx), tx);
        RequerimientoCompraOrden orden = new RequerimientoCompraOrden();
        orden.setIdRequerimientoCompra(id);
        orden.setRequerimiento(r);
        orden.setFechaEmision(tx == null ? new Date() : tx.getFechaActual());
        orden.setIva(BigDecimal.ZERO);
        orden.setIibb(BigDecimal.ZERO);
        orden.setConfeccionadoPor(texto(nombreUsuario, 250, false, "Confeccionado por"));
        orden.setSolicitante(texto(r.getAltaUsr(), 250, false, "Solicitante"));
        orden.setObservaciones(texto(r.getObservaciones(), 4000, false, "Observaciones"));
        if (esEmpresa(r,tx)) {
            prepararEmpresa(r, orden, tx);
        } else {
            prepararPrestador(r, orden, tx);
        }
        Map<Integer, String> descripciones = tx == null ? obtenerDescripcionesOrden(id)
                : tx.obtenerDescripcionesOrden(id);
        for (RequerimientoCompraDetalle detalle : orden.getDetalles()) {
            String descripcion = descripciones.get(detalle.getId());
            if (descripcion != null) {
                detalle.setDescripcionOrdenEditable(true);
                detalle.setDescripcionItem(descripcion);
                if (detalle.esNomenclador()) detalle.setDescripcionNomenclador(descripcion);
            }
        }
        return orden;
    }

    public void prepararSustitucion(Transaccion tx, int id, int anterior, String usuario) throws Exception {
        RequerimientoCompraOrden orden = prepararParaGuardar(tx, id, usuario);
        if (orden.getIdOrdenCompra() != anterior || anterior <= 0
                || orden.getRequerimiento().getEstado() != estado(tx, "ORDEN_COMPRA")) {
            throw new IllegalArgumentException("La OC anterior ya no es la vigente del expediente.");
        }
        completarDatosConsulta(orden, orden.getRequerimiento());
        byte[] pdf = new RequerimientoCompraOrdenPdfHelper().generar(orden);
        tx.archivarParaSustitucion(id, anterior, orden.getVersionEdicion(), usuario, orden.getProveedor(), pdf);
    }

    public int sustituirPorReadjudicacion(Transaccion tx, int id, int anterior, int presupuesto, String usuario)
            throws Exception {
        RequerimientoCompra requerimiento = cargarRequerimiento(id, tx);
        if (anterior <= 0 || presupuesto <= 0 || requerimiento.getEstado() != estado(tx, "ORDEN_COMPRA")
                || tx.obtenerOrden(id) != null) {
            throw new IllegalArgumentException("El expediente no se encuentra en sustitución de su OC anterior.");
        }
        RequerimientoCompraOrden nueva = prepararNueva(tx, id, requerimiento, usuario);
        return emitir(tx, nueva, usuario, java.util.Collections.<Integer, String>emptyMap(), anterior, presupuesto).getIdOrdenCompra();
    }

    protected Map<Integer, String> obtenerDescripcionesOrden(int idRequerimiento) throws Exception {
        return RequerimientoCompraOrdenServiceUtil.obtenerDescripcionesOrden(idRequerimiento);
    }

    public List<Map<String, String>> historialPreparacionesOrdenExterna(int numero) throws Exception {
        if (numero <= 0) {
            throw new IllegalArgumentException("Indique el numero original de la OC externa.");
        }
        Transaccion tx = abrirTransaccion();
        try {
            List<Map<String, String>> historial = tx.historialPreparacionesOrdenExterna(numero);
            tx.rollback();
            return historial;
        } finally {
            tx.cerrar();
        }
    }

    public Map<String,String> referenciaOrdenExterna(int numero) throws Exception {
        if (numero <= 0) {
            throw new IllegalArgumentException("Indique el numero original de la OC externa.");
        }
        Transaccion tx = abrirTransaccion();
        try {
            Map<String,String> referencia = tx.referenciaOrdenExterna(numero);
            tx.rollback();
            return referencia;
        } finally {
            tx.cerrar();
        }
    }

    public Map<String,String> preparacionOrdenExterna(int req) throws Exception {
        return buscarPreparacion(req, 0);
    }

    public Map<String,String> preparacionPorNumero(int numero) throws Exception {
        return buscarPreparacion(0, numero);
    }

    private Map<String,String> buscarPreparacion(int req, int numero) throws Exception {
        Transaccion tx = abrirTransaccion();
        try {
            Map<String,String> datos = tx.preparacionOrdenExterna(req, numero);
            if (datos != null) {
                datos.put("detalle_visible", filaPreparada(datos).detalleValorizado());
            }
            tx.rollback();
            return datos;
        } finally {
            tx.cerrar();
        }
    }

    private ConciliacionOrdenExterna filaPreparada(Map<String,String> datos) {
        List<ConciliacionOrdenExterna> filas = ConciliacionOrdenExterna.leer(datos.get("seguimiento"), datos.get("renglones"));
        if (filas.size() != 1 || filas.get(0).resultado != null) {
            throw new IllegalArgumentException("La preparacion archivada no permite reconstruir el original. Retirela y vuelva a conciliar.");
        }
        return filas.get(0);
    }

    private Map<String,String> preparacionVigente(Transaccion tx, int req, long id) throws Exception {
        Map<String,String> datos = tx.preparacionOrdenExterna(req, 0);
        if (id <= 0 || datos == null || !String.valueOf(id).equals(datos.get("id_preparacion"))) {
            throw new IllegalArgumentException("La preparacion fue retirada o reemplazada. Consulte el expediente.");
        }
        return datos;
    }

    public ConciliacionOrdenExterna retomarPreparacionOrdenExterna(int req, long id) throws Exception {
        Transaccion tx = abrirTransaccion();
        try {
            Map<String,String> datos = preparacionVigente(tx, req, id);
            if (!"CONFIRMADA".equals(datos.get("estado_preparacion"))) {
                throw new IllegalArgumentException("La preparacion requiere la confirmacion del autorizador.");
            }
            ConciliacionOrdenExterna fila = filaPreparada(datos);
            fila.preparacionPrevia = id;
            tx.rollback();
            return fila;
        } finally {
            tx.cerrar();
        }
    }

    public void retirarPreparacionOrdenExterna(int req, long id, String usuario, String motivo) throws Exception {
        if (motivo == null || motivo.trim().length() == 0 || motivo.trim().length() > 500) {
            throw new IllegalArgumentException("Indique el motivo del retiro (hasta 500 caracteres).");
        }
        Transaccion tx = abrirTransaccion();
        try {
            Map<String,String> datos = preparacionVigente(tx, req, id);
            tx.consultarOrdenExterna(Integer.parseInt(datos.get("numero_externo")), "");
            if (tx.cambiarPreparacionOrdenExterna(id, req, "RETIRAR", datos.get("huella"), datos.get("condiciones"),
                    usuario, motivo.trim()) != id) {
                throw new IllegalArgumentException("La preparacion cambio. Vuelva a consultar antes de retirarla.");
            }
            tx.commit();
        } catch (Exception e) {
            revertir(tx, e);
            throw e;
        } finally {
            tx.cerrar();
        }
    }

    public void confirmarPreparacionOrdenExterna(int req, long id, String usuario,
            com.liferay.portal.theme.ThemeDisplay tema) throws Exception {
        Transaccion tx = abrirTransaccion();
        try {
            Map<String,String> datos = preparacionVigente(tx, req, id);
            ConciliacionOrdenExterna fila = filaPreparada(datos);
            if (fila.requerimiento != req || tx.consultarOrdenExterna(fila.numero, "") != 0) {
                throw new IllegalArgumentException("La OC externa ya tiene otra referencia. Consulte el expediente.");
            }
            RequerimientoCompraOrden orden = prepararParaGuardar(tx, req, usuario, true);
            datos = preparacionVigente(tx, req, id);
            String condiciones = cotejarOriginal(tx, orden, fila, tema, false);
            validarVersionPreparada(datos, fila.huella(), condiciones);
            int actual = orden.getRequerimiento().getEstado();
            int autorizado = estado(tx, "AUTORIZADO");
            if (actual == estado(tx, "PARA_AUTORIZAR")) {
                tx.autorizarPreparacion(req, autorizado, usuario);
            } else if (actual != autorizado) {
                throw new IllegalArgumentException("El requerimiento debe llegar a PARA AUTORIZAR por su circuito habitual.");
            }
            if (tx.cambiarPreparacionOrdenExterna(id, req, "CONFIRMAR", datos.get("huella"), condiciones, usuario, null) != id) {
                throw new IllegalArgumentException("La preparacion fue modificada. Vuelva a revisar la version vigente.");
            }
            tx.commit();
        } catch (Exception e) {
            revertir(tx, e);
            throw e;
        } finally {
            tx.cerrar();
        }
    }

    private void validarVersionPreparada(Map<String,String> datos, String huella, String condiciones) {
        if (!huella.equals(datos.get("huella")) || !condiciones.equals(datos.get("condiciones"))) {
            throw new IllegalArgumentException("Cambio el original, la adjudicacion o sus condiciones. ABM debe retirar esta preparacion y volver a conciliar.");
        }
    }

    /** Revalida la fila bajo los mismos locks usados para emitir una OC. Una transaccion por expediente. */
    public String conciliarExterna(ConciliacionOrdenExterna fila, String usuario, boolean aplicar,
            com.liferay.portal.theme.ThemeDisplay tema) throws Exception {
        Transaccion tx = abrirTransaccion();
        try {
            // Este bloqueo serializa tambien dos expedientes que disputan el mismo numero externo.
            if (tx.consultarOrdenExterna(fila.numero, "") != 0) {
                Map<String,String> referencia = tx.referenciaOrdenExterna(fila.numero);
                if (referencia == null || !String.valueOf(fila.requerimiento).equals(referencia.get("id_requerimiento"))
                        || !String.valueOf(fila.rp).equals(referencia.get("rp"))) {
                    throw new IllegalArgumentException("El numero externo esta asociado a otro expediente.");
                }
                if (!"Vigente".equals(referencia.get("situacion"))) {
                    throw new IllegalArgumentException("La OC interna asociada fue dada de baja. Consulte su referencia.");
                }
                verificarDocumentoExterno(fila, tema, aplicar);
                int registrada = tx.consultarOrdenExterna(fila.numero, fila.huella());
                if (registrada <= 0) {
                    throw new IllegalArgumentException("El numero externo ya fue registrado con otros datos.");
                }
                tx.rollback();
                return "Ya registrada con OC interna " + registrada + ".";
            }
            RequerimientoCompraOrden orden = prepararParaGuardar(tx, fila.requerimiento, usuario, true);
            String condiciones = cotejarOriginal(tx, orden, fila, tema, aplicar);
            String huella = fila.huella();
            Map<String,String> previa = tx.preparacionOrdenExterna(fila.requerimiento, fila.numero);
            boolean retirada = previa != null && "RETIRADA".equals(previa.get("estado_preparacion"));
            if (!aplicar && fila.preparacionPrevia > 0 && (previa == null || retirada
                    || !String.valueOf(fila.preparacionPrevia).equals(previa.get("id_preparacion")))) {
                throw new IllegalArgumentException("La preparacion que intento retomar fue retirada o reemplazada.");
            }
            if (previa != null && !retirada) {
                if (!String.valueOf(fila.numero).equals(previa.get("numero_externo"))) {
                    throw new IllegalArgumentException("El requerimiento ya tiene otra OC externa preparada. Consulte su numero antes de retirarla.");
                }
                validarVersionPreparada(previa, huella, condiciones);
            }
            Map<String,String> porNumero = tx.preparacionOrdenExterna(0, fila.numero);
            if (porNumero != null && !String.valueOf(fila.requerimiento).equals(porNumero.get("id_requerimiento"))) {
                throw new IllegalArgumentException("Otra preparacion ya usa el numero de OC externa.");
            }
            boolean pendiente = previa != null && "PENDIENTE".equals(previa.get("estado_preparacion"));
            if (pendiente) {
                String siguiente = pasoAutorizacion(orden, tx);
                tx.rollback();
                return "Ya preparada. " + siguiente;
            }
            boolean autorizado = orden.getRequerimiento().getEstado() == estado(tx, "AUTORIZADO");
            if (!autorizado && previa != null && "CONFIRMADA".equals(previa.get("estado_preparacion"))) {
                throw new IllegalArgumentException("La autorizacion cambio desde la confirmacion. Retire la preparacion y vuelva a conciliar.");
            }
            boolean confirmarPrimero = retirada || !autorizado;
            String operacion = confirmarPrimero ? "PREPARAR" : "REGISTRAR";
            long idPreparacion = previa == null ? 0 : Long.parseLong(previa.get("id_preparacion"));
            if (aplicar && (!operacion.equals(fila.operacionPrevia) || idPreparacion != fila.preparacionPrevia)) {
                throw new IllegalArgumentException("Cambio la autorizacion o la preparacion. Consulte el lote antes de continuar.");
            }
            if (aplicar && !condiciones.equals(fila.condicionesPrevias)) {
                throw new IllegalArgumentException("Cambio el presupuesto o sus condiciones. Vuelva a consultar el lote.");
            }
            if (!aplicar) {
                fila.condicionesPrevias = condiciones;
                fila.operacionPrevia = operacion;
                fila.preparacionPrevia = idPreparacion;
                String mensaje = confirmarPrimero ? "Al aplicar quedara preparada. " + pasoAutorizacion(orden, tx)
                        : "Al aplicar se registrara la OC con la autorizacion vigente.";
                tx.rollback();
                fila.aplicable = true;
                return fila.requiereRevision() ? "Revision manual. " + fila.detalleRevision() + mensaje : mensaje;
            }
            if (fila.necesitaMotivo() && (fila.motivoRevision == null || fila.motivoRevision.trim().length() == 0
                    || fila.motivoRevision.length() > 500)) {
                throw new IllegalArgumentException("Indique el motivo por el cual el original permite conciliar esta diferencia.");
            }
            String documento = fila.original + " | DL " + fila.idOriginal + " | v" + fila.versionOriginal + " | SHA-256 " + fila.huellaOriginal;
            String revision = fila.requiereRevision() ? fila.detalleRevision() + fila.motivoRevision : null;
            if (!confirmarPrimero && previa != null) {
                revision = previa.get("motivo_revision");
            }
            if (confirmarPrimero) {
                long creada = tx.prepararOrdenExterna(fila.requerimiento, fila.numero, fila.rp, fila.fecha, documento, huella,
                        condiciones, fila.seguimientoPersistido(), fila.renglonesPersistidos(), fila.total, fila.carpetaOriginal,
                        fila.nombreInternoOriginal, fila.versionOriginal, usuario, revision);
                if (creada <= 0) {
                    throw new IllegalArgumentException("El expediente o la preparacion cambiaron. Vuelva a consultar.");
                }
                String siguiente = pasoAutorizacion(orden, tx);
                tx.commit();
                return "Conciliacion preparada. " + siguiente;
            }
            orden.setFechaEmision(fila.fecha);
            RequerimientoCompraOrden guardada = emitir(tx, orden, usuario, new HashMap<Integer, String>());
            int id = guardada.getIdOrdenCompra();
            if (tx.registrarOrdenExterna(fila.numero, id, fila.rp, documento, huella, usuario, revision) != id) {
                throw new IllegalStateException("No se pudo vincular la OC externa.");
            }
            if (previa != null && tx.cambiarPreparacionOrdenExterna(idPreparacion, fila.requerimiento, "REGISTRAR",
                    huella, condiciones, usuario, null) != idPreparacion) {
                throw new IllegalArgumentException("La confirmacion ya no corresponde a esta preparacion.");
            }
            tx.commit();
            return "Registrada con OC interna " + id + ".";
        } catch (Exception e) {
            revertir(tx, e);
            throw e;
        } finally {
            tx.cerrar();
        }
    }

    private String pasoAutorizacion(RequerimientoCompraOrden orden, Transaccion tx) throws Exception {
        if (orden.getRequerimiento().getEstado() == estado(tx, "RECLAMO_RP")) {
            return "Abra el expediente y tramite el pase a PARA AUTORIZAR por el circuito vigente.";
        }
        return "El autorizador debe revisar y confirmar esta preparacion desde el expediente.";
    }

    protected void verificarDocumentoExterno(ConciliacionOrdenExterna fila,
            com.liferay.portal.theme.ThemeDisplay tema, boolean aplicar) throws Exception {
        DocumentoOrdenExterna.verificar(fila, tema, aplicar);
    }

    private String cotejarOriginal(Transaccion tx, RequerimientoCompraOrden orden, ConciliacionOrdenExterna fila,
            com.liferay.portal.theme.ThemeDisplay tema, boolean aplicar) throws Exception {
        if (orden.getIdOrdenCompra() > 0) {
            throw new IllegalArgumentException("El requerimiento ya tiene la OC interna " + orden.getIdOrdenCompra() + ". Revise ambas ordenes.");
        }
        if (fila.fecha.after(tx.getFechaActual())) {
            throw new IllegalArgumentException("La fecha de compra es futura.");
        }
        fila.validar(orden);
        verificarDocumentoExterno(fila, tema, aplicar);
        List<String> prestacionesRp = tx.renglonesRpExterna(fila.requerimiento, fila.rp,
                orden.getRequerimiento().getIdPrestadorAdjudicadoInt());
        for (RequerimientoCompraDetalle d : orden.getDetalles()) {
            String prestacion = ConciliacionOrdenExterna.clavePrestacion(
                    d.esNomenclador() ? d.getIdPrestacionInt() : 0,
                    d.esMedicamento() ? d.getIdMedicamentoInt() : 0,
                    BigDecimal.valueOf(d.getCantidadInt()), d.getPrecioUnitarioEstimado());
            if (prestacion.length() == 0 || !prestacionesRp.remove(prestacion)) {
                throw new IllegalArgumentException("Las prestaciones, importes o ficha del RP difieren del original.");
            }
        }
        if (!prestacionesRp.isEmpty()) {
            throw new IllegalArgumentException("El RP contiene prestaciones adicionales.");
        }
        return firmaCondicionesExterna(orden, tx);
    }

    private String firmaCondicionesExterna(RequerimientoCompraOrden orden, Transaccion tx) throws Exception {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        java.io.DataOutputStream firma = new java.io.DataOutputStream(bytes);
        firma.writeInt(resolverPresupuestoOrigen(tx, orden.getRequerimiento(), false));
        String[] campos = { orden.getFormaPago(), orden.getPlazoPago(), orden.getEntrega(), orden.getCondicion(),
                orden.getIva().toPlainString(), orden.getIibb().toPlainString(), orden.getObservaciones() };
        for (String campo : campos) {
            firma.writeBoolean(campo != null);
            if (campo != null) {
                firma.writeUTF(campo);
            }
        }
        return ConciliacionOrdenExterna.sha256(bytes.toByteArray());
    }

    public RequerimientoCompraOrden crear(int id, Map<String, String> entrada,
            String usuario) throws Exception {
        Transaccion tx = abrirTransaccion();
        try {
            RequerimientoCompraOrden resultado = crear(tx,id,entrada,usuario,false);
            tx.commit(); return resultado;
        } catch (Exception e) { revertir(tx,e); throw e; }
        finally { tx.cerrar(); }
    }

    private RequerimientoCompraOrden crear(Transaccion tx,int id,Map<String,String> entrada,String usuario,boolean directa) throws Exception {
        String auditoria=texto(usuario,100,true,"Usuario de auditoria");
        RequerimientoCompraOrden orden = prepararParaGuardar(tx,id,usuario);
        if (orden.getIdOrdenCompra() > 0) {
            if(orden.getRequerimiento().getEstado()==estado(tx,"AUTORIZADO")) {
                RequerimientoCompra r=orden.getRequerimiento();boolean empresa=esEmpresa(r,tx);
                validarDetalles(r,empresa,tx);
                RequerimientoCompraOrden preparacion=new RequerimientoCompraOrden();
                if(empresa)prepararEmpresa(r,preparacion,tx);else prepararPrestador(r,preparacion,tx);
                if(resolverPresupuestoOrigen(tx,r,empresa)!=tx.obtenerPresupuestoOrigenOrden(orden.getIdOrdenCompra()))
                    throw new IllegalStateException("La cotizacion de origen no corresponde a la adjudicacion vigente.");
                validarCobertura(preparacion, orden, !empresa);
                if(tx.confirmarEstado(id,estado(tx,"AUTORIZADO"),estado(tx,"ORDEN_COMPRA"),auditoria)!=1)
                    throw new IllegalStateException("El requerimiento fue modificado por otro proceso.");
            }
            return orden;
        }
        if (directa) {
            throw new IllegalArgumentException("Emita la Orden de Compra desde su formulario.");
        }
        if (entrada == null) {
            throw new IllegalArgumentException("No se recibieron los datos de la Orden de Compra.");
        }
        if (orden.getIdReclamoPrestacional() > 0 && tx.preparacionOrdenExterna(id, 0) != null) {
            throw new IllegalArgumentException("Hay una OC externa preparada. Complete su conciliacion o retirela antes de emitir otra orden.");
        }
        orden.setLugarEntrega(texto(entrada.get("lugar_entrega"), 500, false, "Lugar de entrega"));
        orden.setFechaEstimadaEntrega(fechaEstimadaEntrega(entrada.get("fecha_estimada_entrega"), null));
        if (esEmpresa(orden.getRequerimiento(),tx)) {
            completarPrecios(orden, entrada,tx);
            if (entrada.containsKey("iva")) {
                orden.setIva(importeEntrada(entrada.get("iva"), false, "IVA",tx));
            }
            if (entrada.containsKey("iibb")) {
                orden.setIibb(importeEntrada(entrada.get("iibb"), false, "IIBB",tx));
            }
            if (entrada.containsKey("condicion")) {
                orden.setCondicion(texto(entrada.get("condicion"), 1000, false, "Condicion"));
            }
            if (entrada.containsKey("forma_pago")) {
                orden.setFormaPago(texto(entrada.get("forma_pago"), 250, false, "Forma de pago"));
            }
            if (entrada.containsKey("plazo_pago")) {
                orden.setPlazoPago(texto(entrada.get("plazo_pago"), 250, false, "Plazo de pago"));
            }
            if (entrada.containsKey("entrega")) {
                orden.setEntrega(texto(entrada.get("entrega"), 1000, false, "Entrega"));
            }
            if (entrada.containsKey("observaciones")) {
                orden.setObservaciones(texto(entrada.get("observaciones"), 4000, false, "Observaciones"));
            }
        }
        return emitir(tx, orden, usuario, descripcionesModificadas(orden, entrada));
    }

    public static LocalDate hoyEntregaEstimada() {
        return LocalDate.now(ZONA_COMPRAS);
    }

    static Date fechaEstimadaEntrega(String entrada, Date original) {
        String valor = texto(entrada, 10, false, "Fecha estimada de entrega confirmada por el proveedor");
        if (valor.length() == 0) return null;
        LocalDate fecha;
        try {
            fecha = LocalDate.parse(valor, FORMATO_ENTREGA);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("La fecha estimada de entrega debe ser una fecha valida en formato dd/MM/yyyy.");
        }
        if (original != null && fecha.equals(new java.sql.Date(original.getTime()).toLocalDate())) {
            return original;
        }
        LocalDate desde = hoyEntregaEstimada();
        LocalDate hasta = desde.plusYears(ANIOS_ENTREGA_ESTIMADA);
        if (fecha.isBefore(desde) || fecha.isAfter(hasta)) {
            throw new IllegalArgumentException("La fecha estimada de entrega debe estar entre el "
                    + desde.format(FORMATO_ENTREGA) + " y el " + hasta.format(FORMATO_ENTREGA) + ".");
        }
        return java.sql.Date.valueOf(fecha);
    }

    public RequerimientoCompraOrden crearDirecta(int id, String nombreUsuario,
            String usuario) throws Exception {
        texto(nombreUsuario,250,false,"Confeccionado por");
        Transaccion tx=abrirTransaccion();
        try{RequerimientoCompraOrden resultado=crear(tx,id,null,usuario,true);tx.commit();return resultado;}
        catch(Exception e){revertir(tx,e);throw e;}finally{tx.cerrar();}
    }

    public boolean requiereCompletarDatos(RequerimientoCompraOrden orden) {
        return requiereCompletarDatos(orden,orden != null && orden.getRequerimiento() != null && orden.getRequerimiento().esSectorSinCotizacionPrestador());
    }

    private boolean requiereCompletarDatos(RequerimientoCompraOrden orden,boolean empresa) {
        if (orden != null && empresa) {
            for (RequerimientoCompraDetalle d : orden.getDetalles()) {
                if (d == null || d.getPrecioUnitarioEstimado() == null) {
                    return true;
                }
            }
        }
        return false;
    }

    private RequerimientoCompraOrden emitir(Transaccion tx,RequerimientoCompraOrden orden,
            String usuario, Map<Integer, String> descripciones) throws Exception {
        return emitir(tx, orden, usuario, descripciones, 0, 0);
    }

    private RequerimientoCompraOrden emitir(Transaccion tx, RequerimientoCompraOrden orden, String usuario,
            Map<Integer, String> descripciones, int anterior, int presupuestoRevisado) throws Exception {
        String auditoria = texto(usuario, 100, true, "Usuario de auditoria");
        if (orden.getIdOrdenCompra() > 0) {
            return orden;
        }
        if (requiereCompletarDatos(orden,esEmpresa(orden.getRequerimiento(),tx))) {
            throw new IllegalArgumentException(
                    "Debe completar los precios unitarios de la Orden de Compra antes de emitirla.");
        }
        orden.setConfeccionadoPor(auditoria);
        validarImportes(orden,tx);
        orden.setAltaUsr(auditoria);
        boolean empresa = esEmpresa(orden.getRequerimiento(),tx);
        int presupuesto = resolverPresupuestoOrigen(tx,orden.getRequerimiento(),empresa);
        if (anterior > 0 && presupuesto != presupuestoRevisado) {
            throw new IllegalArgumentException("El nuevo presupuesto ya no corresponde a la adjudicación revisada.");
        }
        tx.insertar(orden,presupuesto,auditoria);
        for (Map.Entry<Integer, String> cambio : descripciones.entrySet()) {
            if (tx.actualizarDescripcionOrden(orden.getIdOrdenCompra(), cambio.getKey().intValue(),
                    cambio.getValue(), auditoria) != 1) {
                throw new IllegalArgumentException("La prestacion de la Orden de Compra cambio. Actualice la pantalla.");
            }
        }
        RequerimientoCompraOrden guardada = tx.obtenerOrden(orden.getIdRequerimientoCompra());
        validarCobertura(orden, guardada, !empresa);
        if (anterior > 0) {
            tx.completarSustitucion(orden.getIdRequerimientoCompra(), anterior, orden.getIdOrdenCompra(), presupuesto, auditoria);
        } else if (tx.confirmarEstado(orden.getIdRequerimientoCompra(), estado(tx,"AUTORIZADO"), estado(tx,"ORDEN_COMPRA"), auditoria) != 1) {
            throw new IllegalStateException("El requerimiento fue modificado por otro proceso.");
        }
        if (guardada == null || guardada.getIdOrdenCompra() <= 0
                || guardada.getIdRequerimientoCompra() != orden.getIdRequerimientoCompra()) {
            throw new IllegalStateException("No se pudo confirmar la Orden de Compra.");
        }
        guardada.setRequerimiento(orden.getRequerimiento());
        return guardada;
    }

    /** Conserva importes aprobados; completa precios ausentes y edita condiciones. */
    public RequerimientoCompraOrden actualizar(int idRequerimiento, int idOrden,
            int version, Map<String, String> entrada, String usuario) throws Exception {
        Transaccion tx=abrirTransaccion();
        try { RequerimientoCompraOrden resultado=actualizar(tx,idRequerimiento,idOrden,version,entrada,usuario);tx.commit();return resultado;
        }catch(Exception e){revertir(tx,e);throw e;}finally{tx.cerrar();}
    }

    private RequerimientoCompraOrden actualizar(Transaccion tx,int idRequerimiento,int idOrden,int version,Map<String,String> entrada,String usuario) throws Exception {
        String auditoria = texto(usuario, 100, true, "Usuario de auditoria");
        RequerimientoCompraOrden actual = prepararParaGuardar(tx,idRequerimiento, usuario);
        if (actual.getRequerimiento().getEstado() != estado(tx,"ORDEN_COMPRA")
                || actual.getIdOrdenCompra() <= 0 || actual.getIdOrdenCompra() != idOrden
                || actual.getIdRequerimientoCompra() != idRequerimiento) {
            throw new IllegalArgumentException("La Orden de Compra emitida ya no esta disponible.");
        }
        if (version < 0 || version == Integer.MAX_VALUE
                || version != actual.getVersionEdicion()) {
            throw new IllegalArgumentException(
                    "La Orden de Compra fue modificada por otro usuario. Actualice la pantalla.");
        }
        if (entrada == null) {
            throw new IllegalArgumentException("No se recibieron las condiciones de la Orden de Compra.");
        }
        RequerimientoCompraOrden cambio = new RequerimientoCompraOrden();
        cambio.setIdOrdenCompra(idOrden);
        cambio.setIdRequerimientoCompra(idRequerimiento);
        cambio.setVersionEdicion(version);
        cambio.setCondicion(texto(entrada.get("condicion"), 1000, false, "Condicion"));
        cambio.setFormaPago(texto(entrada.get("forma_pago"), 250, false, "Forma de pago"));
        cambio.setPlazoPago(texto(entrada.get("plazo_pago"), 250, false, "Plazo de pago"));
        cambio.setEntrega(texto(entrada.get("entrega"), 1000, false, "Entrega"));
        cambio.setObservaciones(texto(entrada.get("observaciones"), 4000, false, "Observaciones"));
        if (esEmpresa(actual.getRequerimiento(),tx)) {
            RequerimientoCompraOrden completa = new RequerimientoCompraOrden();
            completa.setRequerimiento(actual.getRequerimiento());
            completa.setIva(actual.getIva());
            completa.setIibb(actual.getIibb());
            for (RequerimientoCompraDetalle original : actual.getDetalles()) {
                RequerimientoCompraDetalle copia = copiarDetalle(original);
                copia.setPrecioUnitarioEstimado(original.getPrecioUnitarioEstimado());
                completa.getDetalles().add(copia);
            }
            completarPrecios(completa, entrada,tx);
            validarImportes(completa,tx);
            for (int i = 0; i < actual.getDetalles().size(); i++) {
                if (actual.getDetalles().get(i).getPrecioUnitarioEstimado() == null) {
                    cambio.getDetalles().add(completa.getDetalles().get(i));
                }
            }
        }
        if(tx.actualizar(cambio,auditoria)!=1)throw new IllegalArgumentException("La Orden de Compra fue modificada por otro usuario. Actualice la pantalla.");
        for(RequerimientoCompraDetalle d:cambio.getDetalles()) {
            if(tx.completarPrecio(idOrden,d.getIdInt(),d.getPrecioUnitarioEstimado())!=1)
                throw new IllegalArgumentException("El precio pendiente fue modificado. Actualice la pantalla.");
        }
        RequerimientoCompraOrden guardada = tx.obtenerOrden(idRequerimiento);
        if (guardada == null || guardada.getIdOrdenCompra() != idOrden
                || guardada.getIdRequerimientoCompra() != idRequerimiento
                || guardada.getVersionEdicion() != version + 1) {
            throw new IllegalStateException("No se pudo confirmar la modificacion de la Orden de Compra.");
        }
        guardada.setRequerimiento(actual.getRequerimiento());
        return guardada;
    }

    private RequerimientoCompra cargarRequerimiento(int id,Transaccion tx) throws Exception {
        if (id <= 0) {
            throw new IllegalArgumentException("Debe informar el requerimiento de compra.");
        }
        RequerimientoCompra r = tx == null ? obtenerRequerimiento(id) : tx.bloquearYObtenerRequerimiento(id);
        if (r == null || r.getIdRequerimientoCompra() != id || !r.isActivo()) {
            throw new IllegalArgumentException("El requerimiento ya no esta disponible.");
        }
        if (tx != null) {
            Map<String,Object> sector= r.getIdSector()==null?null:tx.obtenerSector(r.getIdSector().intValue());
            if(sector==null || !Boolean.TRUE.equals(sector.get("activo")) || sector.get("baja")!=null)
                throw new IllegalArgumentException("El sector del requerimiento ya no esta disponible.");
        }
        return r;
    }

    private void validarDetalles(RequerimientoCompra r,boolean empresa,Transaccion tx) throws Exception {
        if (!r.tieneDetalles()) {
            throw new IllegalArgumentException("El requerimiento no tiene detalles activos.");
        }
        Set<Integer> ids = new HashSet<Integer>();
        for (RequerimientoCompraDetalle d : r.getDetalles()) {
            if (d == null || d.getIdInt() <= 0
                    || d.getIdRequerimientoCompra() != r.getIdRequerimientoCompra()
                    || !ids.add(d.getId()) || (d.getCantidadInt() <= 0 && (empresa || !d.sinCantidadAdjudicada()))
                    || (d.getDescripcionItemVisible().trim().length() == 0
                        && !(empresa
                            && d.esObservacion()
                            && (tx == null || ConfiguracionComprasHelper.resolverSectorDetalleObservacion(r.getSectorDescripcion(),tx.getConfiguracionCompra("COMPRAS_SECTORES_DETALLE_OBSERVACION")))
                            && d.getObservacionesVisible().trim().length() > 0))) {
                throw new IllegalArgumentException(
                        "Los detalles del requerimiento estan incompletos. Actualice la pantalla.");
            }
        }
    }

    private void prepararEmpresa(RequerimientoCompra r,
            RequerimientoCompraOrden orden,Transaccion tx) throws Exception {
        RequerimientoCompraPresupuesto adjudicada = null;
        List<RequerimientoCompraPresupuesto> cotizaciones =
                tx == null ? obtenerCotizacionesEmpresa(r.getIdRequerimientoCompra()) : tx.listarDocumentos(r.getIdRequerimientoCompra(),RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_COTIZACION_EMPRESA);
        for (int i = 0; cotizaciones != null && i < cotizaciones.size(); i++) {
            RequerimientoCompraPresupuesto c = cotizaciones.get(i);
            if (c != null && c.isActivo() && c.isCotizacionEmpresa()
                    && c.isEmpresaAdjudicada()) {
                if (adjudicada != null) {
                    throw new IllegalArgumentException(
                            "Debe existir exactamente una Empresa adjudicada.");
                }
                adjudicada = c;
            }
        }
        if (adjudicada == null || adjudicada.getIdRequerimiento() == null
                || adjudicada.getIdRequerimiento().intValue()
                != r.getIdRequerimientoCompra()) {
            throw new IllegalArgumentException(
                    "Debe seleccionar una Empresa adjudicada con cotizacion activa del requerimiento.");
        }
        if(tx==null)new PresupuestoCompraHelper().validarDatosEmpresaCotizacion(adjudicada.getEmpresaCuit(),adjudicada.getEmpresaSucursal(),adjudicada.getDescripcionEmpresa(),1);
        else validarEmpresa(tx,adjudicada);
        orden.setProveedor(texto(adjudicada.getDescripcionEmpresa(), 250, true, "Proveedor"));
        orden.setProveedorCuit(texto(adjudicada.getEmpresaCuit(), 20, false, "CUIT proveedor"));
        List<RequerimientoCompraDetalle> detalles = new ArrayList<RequerimientoCompraDetalle>();
        for (RequerimientoCompraDetalle original : r.getDetalles()) {
            RequerimientoCompraDetalle d = copiarDetalle(original);
            if (original.getPrecioUnitarioEstimado() != null
                    && original.getPrecioTotalEstimado() != null
                    && original.getPrecioUnitarioEstimado().multiply(
                            new BigDecimal(original.getCantidadInt())).compareTo(
                                    original.getPrecioTotalEstimado()) != 0) {
                throw new IllegalArgumentException(
                        "El subtotal del requerimiento no coincide con la cantidad y el precio unitario.");
            }
            d.setPrecioUnitarioEstimado(original.getPrecioUnitarioEstimado());
            detalles.add(d);
        }
        orden.setDetalles(detalles);
    }

    private void prepararPrestador(RequerimientoCompra r,
            RequerimientoCompraOrden orden,Transaccion tx) throws Exception {
        if (!puedePrepararDetallePrestador(r)) {
            throw new IllegalArgumentException("La Orden de Compra requiere detalles completos del prestador adjudicado.");
        }
        new RequerimientoCompraComparativaHelper().validarPrestaciones(r.getDetalles());
        RequerimientoCompraReclamoPrestacional relacion = tx==null?obtenerRelacionRp(r.getIdRequerimientoCompra()):null;
        Map<String,Object> crudo = tx==null?null:tx.obtenerRelacionRp(r.getIdRequerimientoCompra());
        if (tx==null ? (relacion==null || !relacion.isVinculado() || relacion.getIdRequerimientoCompra()!=r.getIdRequerimientoCompra())
                : (crudo==null || !"VINCULADO".equals(crudo.get("estado")) || ((Integer)crudo.get("id")).intValue()<=0 || ((Integer)crudo.get("rp_id")).intValue()<=0 || crudo.get("baja")!=null)) {
            throw new IllegalArgumentException(
                    "El requerimiento debe tener un Reclamo Prestacional vinculado.");
        }
        orden.setIdReclamoPrestacional(tx==null?relacion.getIdReclamoPrestacionalInt():((Integer)crudo.get("id")).intValue());
        if(tx!=null)validarCotizacionActual(tx,r);
        List<RequerimientoCompraComparativa> comparativas = tx==null?obtenerComparativas(r.getIdRequerimientoCompra(),r.getIdPrestadorAdjudicadoInt()):tx.listarComparativas(r.getIdRequerimientoCompra(),r.getIdPrestadorAdjudicadoInt());
        RequerimientoCompraComparativaHelper versiones = new RequerimientoCompraComparativaHelper();
        if (tx == null) versiones.usarOfertaAplicada(r,comparativas,obtenerOfertaAplicada(r.getIdRequerimientoCompra(),r.getIdPrestadorAdjudicadoInt()));
        else versiones.usarOfertaAplicada(r,comparativas,tx.getOfertaAplicada(r.getIdRequerimientoCompra(),r.getIdPrestadorAdjudicadoInt()));
        if (comparativas == null || comparativas.size() != 1) {
            throw new IllegalArgumentException(
                    "Debe guardar la comparativa completa del prestador adjudicado.");
        }
        RequerimientoCompraComparativa c = comparativas.get(0);
        if (c == null || c.getIdComparativa() <= 0
                || c.getIdRequerimiento() != r.getIdRequerimientoCompra()
                || c.getIdPrestador() != r.getIdPrestadorAdjudicadoInt()
                || c.getDetalles() == null) {
            throw new IllegalArgumentException("La comparativa adjudicada no es valida.");
        }
        Map<Integer, RequerimientoCompraComparativaDetalle> precios =
                new HashMap<Integer, RequerimientoCompraComparativaDetalle>();
        for (RequerimientoCompraComparativaDetalle d : c.getDetalles()) {
            if (d == null || d.getIdDetalle() <= 0 || d.getIdPrestacion() <= 0
                    || precios.put(Integer.valueOf(d.getIdPrestacion()), d) != null) {
                throw new IllegalArgumentException("La comparativa adjudicada tiene detalles invalidos.");
            }
        }
        List<RequerimientoCompraDetalle> detalles = new ArrayList<RequerimientoCompraDetalle>();
        String proveedor = null;
        String cuit = null;
        for (RequerimientoCompraDetalle original : r.getDetalles()) {
            RequerimientoCompraComparativaDetalle cotizado = precios.remove(original.getIdPrestacion());
            boolean sinCotizacion = cotizado == null
                    || (cotizado.getCantidad() == null && cotizado.getImporteUnitario() == null)
                    || (cotizado.getCantidad() != null && cotizado.getCantidad().intValue() == 0
                        && cotizado.getImporteUnitario() != null && cotizado.getImporteUnitario().signum() == 0);
            if (original.sinCantidadAdjudicada()) {
                if (!sinCotizacion) {
                    throw new IllegalArgumentException("Una prestacion sin adjudicar tiene datos en el presupuesto del ganador.");
                }
                continue;
            }
            String nombreActual = texto(original.getPrestadorRazonSocial(), 250, true, "Proveedor");
            String cuitActual = texto(original.getPrestadorCuit(), 20, false, "CUIT proveedor");
            if (proveedor != null && (!proveedor.equals(nombreActual) || !cuit.equals(cuitActual))) {
                throw new IllegalArgumentException("Los datos del prestador adjudicado no coinciden.");
            }
            proveedor = nombreActual;
            cuit = cuitActual;
            if (sinCotizacion) continue;
            if (cotizado.getCantidad() == null || cotizado.getCantidad().intValue() <= 0) {
                throw new IllegalArgumentException("La cantidad cotizada por el prestador debe ser mayor a cero.");
            }
            if (cotizado.getImporteUnitario() == null) {
                throw new IllegalArgumentException(
                        "La comparativa adjudicada debe informar todos los precios unitarios.");
            }
            validarImporte(cotizado.getImporteUnitario(), "Precio unitario adjudicado",tx);
            RequerimientoCompraDetalle d = copiarDetalle(original);
            d.setCantidad(cotizado.getCantidad());
            d.setPrecioUnitarioEstimado(cotizado.getImporteUnitario());
            detalles.add(d);
        }
        for (RequerimientoCompraComparativaDetalle restante : precios.values()) {
            if (!restante.isBajaReal()) {
                throw new IllegalArgumentException("La comparativa contiene prestaciones ajenas al requerimiento.");
            }
        }
        if (detalles.isEmpty()) {
            throw new IllegalArgumentException("El prestador adjudicado no cotizo ninguna prestacion con cantidad positiva.");
        }
        orden.setProveedor(proveedor);
        orden.setProveedorCuit(cuit);
        orden.setDetalles(detalles);
        orden.setIva(impuesto(c.getIva(), "IVA adjudicado",tx));
        orden.setIibb(impuesto(c.getIibb(), "IIBB adjudicado",tx));
        orden.setFormaPago(c.getFormaPago() == null ? null : c.getFormaPago() + " dias");
        orden.setPlazoEntregaComparativa(c.getPlazoEntrega());
        orden.setEntrega(unir(c.getPlazoEntrega(), c.getEnvio()));
        orden.setCondicion(c.getValidezPresupuesto() == null ? null
                : "Validez del presupuesto: " + c.getValidezPresupuesto() + " horas");
        orden.setFechaOrdenMedica(fechaOrdenMedica(r.getIdRequerimientoCompra(),tx));
        validarImportes(orden,tx);
    }

    private RequerimientoCompraDetalle copiarDetalle(RequerimientoCompraDetalle original) {
        RequerimientoCompraDetalle d = new RequerimientoCompraDetalle(original.getId());
        d.setIdRequerimientoCompra(original.getIdRequerimientoCompra());
        d.setTipoItem(original.getTipoItem());
        d.setIdTipoPrestacion(original.getIdTipoPrestacion());
        d.setIdPrestacion(original.getIdPrestacion());
        d.setCodigoItem(original.getCodigoItemVisible());
        String descripcion = original.getDescripcionItemVisible();
        if (original.esObservacion() && original.getObservacionesVisible().length() > 0) {
            descripcion = original.getObservacionesVisible();
        } else {
            d.setObservaciones(original.getObservaciones());
        }
        d.setDescripcionItem(descripcion);
        d.setCantidad(original.getCantidad());
        d.setIdPrestador(original.getIdPrestador());
        d.setPrestadorCuit(original.getPrestadorCuit());
        d.setPrestadorRazonSocial(original.getPrestadorRazonSocial());
        return d;
    }

    private static Map<Integer, String> descripcionesModificadas(RequerimientoCompraOrden orden,
            Map<String, String> entrada) {
        Map<Integer, String> editables = new HashMap<Integer, String>();
        for (RequerimientoCompraDetalle detalle : orden.getDetalles()) {
            if (detalle.isDescripcionOrdenEditable()) {
                editables.put(detalle.getId(), detalle.getDescripcionItemVisible());
            }
        }
        return descripcionesModificadas(editables, entrada);
    }

    static Map<Integer, String> descripcionesModificadas(Map<Integer, String> editables,
            Map<String, String> entrada) {
        Map<Integer, String> cambios = new HashMap<Integer, String>();
        Set<String> campos = new HashSet<String>();
        for (Map.Entry<Integer, String> detalle : editables.entrySet()) {
            String campo = "descripcion_" + detalle.getKey();
            if (!entrada.containsKey(campo)) continue;
            campos.add(campo);
            String nueva = WebKeysCompras.trimToNull(entrada.get(campo));
            if (nueva == null) {
                throw new IllegalArgumentException("Debe informar la descripcion de la prestacion " + detalle.getKey() + ".");
            }
            nueva = normalizarSaltos(nueva);
            if (!nueva.equals(normalizarSaltos(detalle.getValue()))) {
                if (nueva.codePointCount(0, nueva.length()) > 500) {
                    throw new IllegalArgumentException("La descripcion de la prestacion admite hasta 500 caracteres.");
                }
                cambios.put(detalle.getKey(), nueva);
            }
        }
        for (String campo : entrada.keySet()) {
            if (campo != null && campo.startsWith("descripcion_") && !campos.contains(campo)) {
                throw new IllegalArgumentException("La prestacion no es editable en esta Orden de Compra. Actualice la pantalla.");
            }
        }
        return cambios;
    }

    private static String normalizarSaltos(String texto) {
        return texto.replace("\r\n", "\n").replace('\r', '\n');
    }

    private void completarPrecios(RequerimientoCompraOrden orden,
            Map<String, String> entrada,Transaccion tx) throws Exception {
        Set<String> campos = new HashSet<String>();
        for (RequerimientoCompraDetalle d : orden.getDetalles()) {
            String campo = "precio_" + d.getIdInt();
            campos.add(campo);
            if (d.getPrecioUnitarioEstimado() == null) {
                d.setPrecioUnitarioEstimado(importeEntrada(entrada.get(campo), true,
                        "Precio unitario del detalle " + d.getIdInt(),tx));
            }
        }
        for (String campo : entrada.keySet()) {
            if (campo != null && campo.startsWith("precio_") && !campos.contains(campo)) {
                throw new IllegalArgumentException(
                        "Los detalles de la Orden de Compra cambiaron. Actualice la pantalla.");
            }
        }
    }

    private BigDecimal importeEntrada(String valor, boolean obligatorio, String campo,Transaccion tx) throws Exception {
        String s = valor == null ? "" : valor.trim();
        if (s.length() == 0 && !obligatorio) {
            return BigDecimal.ZERO;
        }
        if (s.length() > 18 || !s.matches("[0-9]+([.,][0-9]{1,2})?")) {
            throw new IllegalArgumentException(campo
                    + ": use un importe sin miles y hasta dos decimales.");
        }
        BigDecimal importe = new BigDecimal(s.replace(',', '.'));
        validarImporte(importe, campo,tx);
        return importe.setScale(2);
    }

    private void validarImportes(RequerimientoCompraOrden orden,Transaccion tx) throws Exception {
        if (orden.getDetalles() == null || orden.getDetalles().isEmpty()) {
            throw new IllegalArgumentException("La Orden de Compra no tiene detalles.");
        }
        for (RequerimientoCompraDetalle d : orden.getDetalles()) {
            if (d.getCantidadInt() <= 0) {
                throw new IllegalArgumentException("La cantidad debe ser mayor a cero.");
            }
            validarImporte(d.getPrecioUnitarioEstimado(), "Precio unitario",tx);
            validarImporte(d.getPrecioTotalEstimado(), "Subtotal",tx);
            if (d.getPrecioUnitarioEstimado() != null) {
                validarImporte(d.getPrecioUnitarioEstimado().multiply(
                        new BigDecimal(d.getCantidadInt())), "Subtotal calculado",tx);
            }
        }
        validarImporte(orden.getIva(), "IVA",tx);
        validarImporte(orden.getIibb(), "IIBB",tx);
        validarImporte(orden.getTotal(), "Total",tx);
    }

    private BigDecimal impuesto(BigDecimal valor, String campo,Transaccion tx) throws Exception {
        validarImporte(valor, campo,tx);
        return valor;
    }

    private void validarImporte(BigDecimal valor, String campo,Transaccion tx) throws Exception {
        BigDecimal maximo=tx==null?ConfiguracionComprasHelper.getMaxImporteOrdenCompra():ConfiguracionComprasHelper.resolverMaxImporteOrdenCompra(tx.getConfiguracionCompra(ConfiguracionComprasHelper.CONFIG_OC_MAX_IMPORTE));
        if (valor != null && (valor.scale() > 2
                || valor.compareTo(maximo) > 0
                || valor.compareTo(BigDecimal.ZERO) < 0)) {
            throw new IllegalArgumentException(campo + ": importe fuera de rango.");
        }
    }

    private static String texto(String valor, int maximo, boolean obligatorio, String campo) {
        String s = valor == null ? "" : valor.trim();
        if (s.length() > maximo) {
            throw new IllegalArgumentException(campo + ": admite hasta " + maximo + " caracteres.");
        }
        if (obligatorio && s.length() == 0) {
            throw new IllegalArgumentException("Debe informar " + campo + ".");
        }
        return s;
    }

    private Date fechaOrdenMedica(int id,Transaccion tx) throws Exception {
        Date fecha = null;
        List<RequerimientoCompraPresupuesto> documentos = tx==null?obtenerOrdenesMedicas(id):tx.listarOrdenesMedicas(id);
        for (int i = 0; documentos != null && i < documentos.size(); i++) {
            RequerimientoCompraPresupuesto d = documentos.get(i);
            if (d != null && d.isActivo() && d.getIdRequerimiento() != null
                    && d.getIdRequerimiento().intValue() == id && d.getFechaDocumento() != null) {
                if (fecha != null && !fecha.equals(d.getFechaDocumento())) {
                    return null;
                }
                fecha = d.getFechaDocumento();
            }
        }
        return fecha;
    }

    private String unir(String a, String b) {
        String primero = texto(a, 1000, false, "Entrega");
        String segundo = texto(b, 1000, false, "Envio");
        String entrega = primero + (primero.length() > 0 && segundo.length() > 0 ? " - " : "") + segundo;
        return entrega.length() > 0 ? entrega : null;
    }

    private int estado(Transaccion tx,String codigo)throws Exception {
        return ConfiguracionComprasHelper.resolverEstado(codigo,tx.getConfiguracionCompra(ConfiguracionComprasHelper.CONFIG_ESTADOS_IDS));
    }
    private boolean esEmpresa(RequerimientoCompra r,Transaccion tx)throws Exception {
        return tx==null?r.esSectorSinCotizacionPrestador():ConfiguracionComprasHelper.resolverSectorSinCotizacionPrestador(r.getSectorDescripcion(),tx.getConfiguracionCompra("COMPRAS_SECTORES_SIN_COTIZACION_PRESTADOR"));
    }
    private void validarEmpresa(Transaccion tx,RequerimientoCompraPresupuesto p)throws Exception {
        String sucursal=WebKeysCompras.trimToNull(p.getEmpresaSucursal());
        new PresupuestoCompraHelper().validarDatosEmpresaCotizacion(p.getEmpresaCuit(),p.getEmpresaSucursal(),p.getDescripcionEmpresa(),1,
                sucursal==null?null:tx.buscarEmpresa(WebKeysCompras.trimToNull(p.getEmpresaCuit()),sucursal));
    }
    public int obtenerPresupuestoOrigenConsulta(int id)throws Exception {
        Transaccion tx=abrirTransaccion();
        try{RequerimientoCompra r=cargarRequerimiento(id,tx);int presupuesto=resolverPresupuestoOrigen(tx,r,esEmpresa(r,tx));tx.commit();return presupuesto;}
        catch(Exception e){revertir(tx,e);throw e;}finally{tx.cerrar();}
    }
    private int resolverPresupuestoOrigen(Transaccion tx,RequerimientoCompra r,boolean empresa)throws Exception {
        if (!empresa) {
            int aplicada=RequerimientoCompraComparativaHelper.presupuestoAplicado(r,
                    tx.getOfertaAplicada(r.getIdRequerimientoCompra(),r.getIdPrestadorAdjudicadoInt()));
            if (aplicada>0) return aplicada;
        }
        int tipo=empresa?RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_COTIZACION_EMPRESA:RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_PRESUPUESTO;
        RequerimientoCompraPresupuesto elegido=null;
        for(RequerimientoCompraPresupuesto p:tx.listarDocumentos(r.getIdRequerimientoCompra(),tipo)) {
            if(p==null || !p.isActivo() || p.getIdRequerimiento()==null || p.getIdRequerimiento().intValue()!=r.getIdRequerimientoCompra())continue;
            if(empresa?!p.isEmpresaAdjudicada():(p.getIdPrestador()==null || p.getIdPrestador().intValue()!=r.getIdPrestadorAdjudicadoInt()))continue;
            if(elegido!=null)throw new IllegalArgumentException("Debe existir una cotizacion adjudicada unica del requerimiento.");elegido=p;
        }
        if(elegido==null || elegido.getIdRequerimientoPresupuesto()==null || elegido.getIdRequerimientoPresupuesto().intValue()<=0)
            throw new IllegalArgumentException("Debe existir una cotizacion adjudicada unica del requerimiento.");
        if(empresa)validarEmpresa(tx,elegido);
        return elegido.getIdRequerimientoPresupuesto().intValue();
    }
    public static boolean puedePrepararDetallePrestador(RequerimientoCompra r) {
        if (r == null || !r.tienePrestadorAdjudicado()) return false;
        int ganador = r.getIdPrestadorAdjudicadoInt();
        boolean tieneCotizado = false;
        for (RequerimientoCompraDetalle d : r.getDetalles()) {
            if (d == null) return false;
            if (d.sinCantidadAdjudicada()) continue;
            if (!d.estaCompletoParaCotizacion() || d.getIdPrestadorInt() != ganador) return false;
            tieneCotizado = true;
        }
        return tieneCotizado;
    }

    private void validarCotizacionActual(Transaccion tx,RequerimientoCompra r)throws Exception {
        resolverPresupuestoOrigen(tx,r,false);
        for(RequerimientoCompraDetalle d:r.getDetalles()) {
            if (d.sinCantidadAdjudicada()) continue;
            BigDecimal unitario=d.getPrecioUnitarioEstimado();BigDecimal total=d.getPrecioTotalEstimadoInformado();
            if(d.getIdPrestadorInt()<=0 || d.getIdPrestadorInt()!=r.getIdPrestadorAdjudicadoInt() || d.getCantidadInt()<=0 || unitario==null || total==null
                    || unitario.signum()<0 || total.signum()<0 || total.compareTo(unitario.multiply(new BigDecimal(d.getCantidadInt())).setScale(2,BigDecimal.ROUND_HALF_UP))!=0)
                throw new IllegalArgumentException("La Orden de Compra requiere un prestador unico y detalles cotizados completos.");
        }
    }
    private void validarCobertura(RequerimientoCompraOrden preparada, RequerimientoCompraOrden guardada,
            boolean verificarPreciosPrestador) {
        if (guardada == null || guardada.getDetalles() == null || guardada.getDetalles().isEmpty()) {
            throw new IllegalStateException("La Orden de Compra no tiene detalles.");
        }
        Map<Integer, RequerimientoCompraDetalle> esperados = new HashMap<Integer, RequerimientoCompraDetalle>();
        for (RequerimientoCompraDetalle d : preparada.getDetalles()) esperados.put(d.getId(), d);
        for (RequerimientoCompraDetalle d : guardada.getDetalles()) {
            RequerimientoCompraDetalle esperado = d == null ? null : esperados.remove(d.getId());
            if (esperado == null || d.getDescripcionItemVisible().trim().length() == 0) {
                throw new IllegalStateException("El detalle de la Orden de Compra no coincide con la adjudicacion.");
            }
            if (verificarPreciosPrestador && (d.getCantidadInt() != esperado.getCantidadInt()
                    || d.getPrecioUnitarioEstimado() == null
                    || d.getPrecioUnitarioEstimado().compareTo(esperado.getPrecioUnitarioEstimado()) != 0)) {
                throw new IllegalStateException("La cantidad o el precio guardado no coincide con el presupuesto adjudicado.");
            }
        }
        if (!esperados.isEmpty()) {
            throw new IllegalStateException("La Orden de Compra no conserva todos los detalles adjudicados.");
        }
    }
    protected Transaccion abrirTransaccion()throws Exception{return RequerimientoCompraOrdenServiceUtil.abrirTransaccion();}
    private void revertir(Transaccion tx,Exception original) {
        try{tx.rollback();}catch(Exception e){_log.error("No se pudo revertir la Orden de Compra.",e);}
    }
    public RequerimientoCompraOrden crear(RequerimientoCompraOrden entrada,String usuario)throws Exception {
        if(entrada==null)throw new IllegalArgumentException("No se recibio la Orden de Compra.");
        return crear(entrada.getIdRequerimientoCompra(),entradaOrden(entrada),usuario);
    }
    public RequerimientoCompraOrden actualizar(RequerimientoCompraOrden entrada,String usuario)throws Exception {
        if(entrada==null)throw new IllegalArgumentException("No se recibio la Orden de Compra.");
        return actualizar(entrada.getIdRequerimientoCompra(),entrada.getIdOrdenCompra(),entrada.getVersionEdicion(),entradaOrden(entrada),usuario);
    }
    private Map<String,String> entradaOrden(RequerimientoCompraOrden orden) {
        Map<String,String> f=new HashMap<String,String>();f.put("condicion",orden.getCondicion());f.put("forma_pago",orden.getFormaPago());f.put("plazo_pago",orden.getPlazoPago());f.put("entrega",orden.getEntrega());f.put("observaciones",orden.getObservaciones());
        f.put("lugar_entrega", orden.getLugarEntrega());
        if(orden.getFechaEstimadaEntrega()!=null)f.put("fecha_estimada_entrega",new SimpleDateFormat("dd/MM/yyyy").format(orden.getFechaEstimadaEntrega()));
        if(orden.getIva()!=null)f.put("iva",orden.getIva().toPlainString());if(orden.getIibb()!=null)f.put("iibb",orden.getIibb().toPlainString());
        if(orden.getDetalles()!=null)for(RequerimientoCompraDetalle d:orden.getDetalles())if(d!=null && d.getPrecioUnitarioEstimado()!=null)f.put("precio_"+d.getIdInt(),d.getPrecioUnitarioEstimado().toPlainString());return f;
    }

    protected void completarDatosConsulta(RequerimientoCompraOrden orden,
            RequerimientoCompra requerimiento) throws Exception {
        RequerimientoCompraOrdenServiceUtil.completarDatosConsulta(orden, requerimiento);
        if (!requerimiento.esSectorSinCotizacionPrestador()) {
            int origen = orden.getIdPrestadorOrigen();
            orden.setProveedorEmail(origen > 0
                    ? new NotificarCotizacionPrestadorHelper().resolverContactosOrdenCompra(origen) : null);
        }
    }

    protected RequerimientoCompra obtenerRequerimiento(int id) throws Exception {
        return BusquedaRequerimientoCompraServiceUtil.getRequerimientoCompra(id);
    }

    protected List<RequerimientoCompraDetalle> obtenerDetalles(int id) throws Exception {
        return BusquedaRequerimientoCompraServiceUtil.getDetalles(id);
    }

    protected RequerimientoCompraOrden obtenerOrden(int id) throws Exception {
        return RequerimientoCompraOrdenServiceUtil.obtenerPorRequerimiento(id);
    }

    protected RequerimientoCompraOrden guardarOrden(RequerimientoCompraOrden orden,
            String usuario) throws Exception {
        return RequerimientoCompraOrdenServiceUtil.crear(orden, usuario);
    }

    protected RequerimientoCompraOrden actualizarOrden(RequerimientoCompraOrden orden,
            String usuario) throws Exception {
        return RequerimientoCompraOrdenServiceUtil.actualizar(orden, usuario);
    }

    protected List<RequerimientoCompraPresupuesto> obtenerCotizacionesEmpresa(int id)
            throws Exception {
        return BusquedaRequerimientoCompraServiceUtil.listarCotizacionesEmpresa(id);
    }

    protected String obtenerOfertaAplicada(int id, int prestador) throws Exception {
        ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion tx =
                ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        try {
            return tx.getOfertaAplicada(id,prestador);
        } finally {
            tx.cerrar();
        }
    }

    protected List<RequerimientoCompraComparativa> obtenerComparativas(int id,
            int idPrestador) throws Exception {
        return RequerimientoCompraComparativaServiceUtil.listar(id, idPrestador);
    }

    protected RequerimientoCompraReclamoPrestacional obtenerRelacionRp(int id)
            throws Exception {
        return new RequerimientoCompraReclamoPrestacionalHelper().obtenerPorRequerimiento(id);
    }

    protected List<RequerimientoCompraPresupuesto> obtenerOrdenesMedicas(int id)
            throws Exception {
        return BusquedaRequerimientoCompraServiceUtil.listarOrdenesMedicas(id);
    }
}
