package ar.com.ospim.compras.requerimientos.helper;

import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.beans.PrestadorCotizacion;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativaDetalle;
import ar.com.ospim.compras.requerimientos.service.BusquedaRequerimientoCompraServiceUtil;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil;
import ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion;
import com.liferay.portal.theme.ThemeDisplay;
import ar.com.ospim.compras.requerimientos.service.RequerimientoCompraComparativaServiceUtil;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public class RequerimientoCompraComparativaHelper {

    public static class SinComparativaGuardadaException extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;
        public SinComparativaGuardadaException(String mensaje) {
            super(mensaje);
        }
    }

    public static final class PresupuestoAdjudicadoException extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;

        private PresupuestoAdjudicadoException(String mensaje) {
            super(mensaje);
        }
    }

    public RequerimientoCompra obtenerRequerimiento(int id) throws Exception {
        if (id <= 0) {
            throw new IllegalArgumentException("Debe informar un requerimiento.");
        }
        RequerimientoCompra r =
                BusquedaRequerimientoCompraServiceUtil.getRequerimientoCompra(id);
        if (r == null) {
            throw new IllegalArgumentException("No se encontró el requerimiento.");
        }
        r.setDetalles(BusquedaRequerimientoCompraServiceUtil.getDetalles(id));
        return r;
    }

    public void validarPrestaciones(List<RequerimientoCompraDetalle> prestaciones) {
        Set<Integer> ids = new HashSet<Integer>();
        if (prestaciones == null || prestaciones.isEmpty()) {
            throw new IllegalArgumentException("El requerimiento no tiene prestaciones.");
        }
        for (RequerimientoCompraDetalle d : prestaciones) {
            if (d.getIdPrestacionInt() <= 0) {
                throw new IllegalArgumentException(
                        "La comparativa requiere que todos los ítems tengan una prestación del nomenclador.");
            }
            if (!ids.add(d.getIdPrestacion())) {
                throw new IllegalArgumentException(
                        "El requerimiento repite una prestación del nomenclador.");
            }
        }
    }

    public List<RequerimientoCompraComparativa> cargarAdjudicacionVigente(RequerimientoCompra req) throws Exception {
        List<RequerimientoCompraComparativa> lista = cargar(req);
        usarAdjudicacionVigente(req, lista);
        return lista;
    }

    public void usarAdjudicacionVigente(RequerimientoCompra req, List<RequerimientoCompraComparativa> lista) throws Exception {
        if (req == null || req.getIdPrestadorAdjudicadoInt() <= 0) return;
        ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion tx =
                ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        try {
            usarOfertaAplicada(req, lista, tx.getOfertaAplicada(req.getIdRequerimientoCompra(), req.getIdPrestadorAdjudicadoInt()));
        } finally {
            tx.cerrar();
        }
    }

    public void usarOfertaAplicada(RequerimientoCompra req, List<RequerimientoCompraComparativa> lista, String json) throws Exception {
        if (json == null) return;
        org.json.JSONObject version = new org.json.JSONObject(json);
        if (version.getInt("id_requerimiento") != req.getIdRequerimientoCompra()
                || version.getInt("id_prestador") != req.getIdPrestadorAdjudicadoInt() || !version.getBoolean("aplicada")) {
            throw new IllegalArgumentException("La version adjudicada no corresponde al requerimiento.");
        }
        org.json.JSONObject cab = version.getJSONObject("cabecera");
        if (cab.optInt("id_comparativa") <= 0) {
            throw new IllegalArgumentException("Falta reconstruir el desglose de la version adjudicada antes de generar la OC o la autorizacion.");
        }
        for (RequerimientoCompraComparativa c : lista) {
            if (c.getIdPrestador() != req.getIdPrestadorAdjudicadoInt()) continue;
            c.setIdComparativa(cab.getInt("id_comparativa"));
            c.setFechaPresupuesto(cab.isNull("fecha_presupuesto") ? null : java.sql.Date.valueOf(cab.getString("fecha_presupuesto")));
            c.setFormaPago(cab.isNull("forma_pago") ? null : Integer.valueOf(cab.getInt("forma_pago")));
            c.setPlazoEntrega(cab.isNull("plazo_entrega") ? null : cab.getString("plazo_entrega"));
            c.setValidezPresupuesto(cab.isNull("validez_presupuesto") ? null : Integer.valueOf(cab.getInt("validez_presupuesto")));
            c.setEnvio(cab.isNull("envio") ? null : cab.getString("envio"));
            c.setIva(cab.isNull("iva") ? null : new BigDecimal(cab.getString("iva")));
            c.setIibb(cab.isNull("iibb") ? null : new BigDecimal(cab.getString("iibb")));
            Map<Integer,RequerimientoCompraComparativaDetalle> originales = new HashMap<Integer,RequerimientoCompraComparativaDetalle>();
            for (RequerimientoCompraComparativaDetalle d : c.getDetalles()) originales.put(Integer.valueOf(d.getIdPrestacion()),d);
            List<RequerimientoCompraComparativaDetalle> aplicados = new ArrayList<RequerimientoCompraComparativaDetalle>();
            org.json.JSONArray filas = version.getJSONArray("detalles");
            for (int i=0; i<filas.length(); i++) {
                org.json.JSONObject fila = filas.getJSONObject(i);
                int prestacion = fila.getInt("id_prestacion");
                RequerimientoCompraComparativaDetalle d = originales.get(Integer.valueOf(prestacion));
                if (d == null) throw new IllegalArgumentException("La version adjudicada contiene productos que no corresponden al detalle actual.");
                d.setIdDetalle(fila.getInt("id_detalle"));
                d.setCantidad(fila.isNull("cantidad") ? null : Integer.valueOf(fila.getInt("cantidad")));
                d.setImporteUnitario(fila.isNull("importe_unitario") ? null : new BigDecimal(fila.getString("importe_unitario")));
                aplicados.add(d);
            }
            c.setDetalles(aplicados);
            calcular(c);
            return;
        }
        throw new IllegalArgumentException("No se encontro la columna del prestador adjudicado.");
    }

    public static int presupuestoAplicado(RequerimientoCompra req, String json) throws Exception {
        if (json == null) return 0;
        org.json.JSONObject v = new org.json.JSONObject(json);
        if (v.getInt("id_requerimiento") != req.getIdRequerimientoCompra()
                || v.getInt("id_prestador") != req.getIdPrestadorAdjudicadoInt() || !v.getBoolean("aplicada")) {
            throw new IllegalArgumentException("La fuente adjudicada no corresponde al requerimiento.");
        }
        int prestador = req.getIdPrestadorAdjudicadoInt();
        Object idFuente = v.get("id_presupuesto");
        Object original = v.get("documento");
        Object asociado = v.get("documento_actual");
        if (idFuente == org.json.JSONObject.NULL && original == org.json.JSONObject.NULL && asociado == org.json.JSONObject.NULL) {
            throw new PresupuestoAdjudicadoException("La versi\u00f3n adjudicada del prestador " + prestador
                    + " se registr\u00f3 sin presupuesto original. Si falta el PDF, agr\u00e9guelo en Rectificar cotizaciones."
                    + " Una vez cargado, abra Rectificar, elija Rectificar adjudicaci\u00f3n y pulse Revisar oferta para ese mismo prestador.");
        }
        int id = v.getInt("id_presupuesto");
        org.json.JSONObject anterior = v.getJSONObject("documento");
        String errorIdentidad = "La identidad del presupuesto adjudicado cambi\u00f3. Solicite a Sistemas verificar la asociaci\u00f3n hist\u00f3rica.";
        if (id <= 0 || anterior.getInt("id_requerimiento_presupuesto") != id) throw new PresupuestoAdjudicadoException(errorIdentidad);
        if (asociado == org.json.JSONObject.NULL) {
            throw new PresupuestoAdjudicadoException("No se encontr\u00f3 la asociaci\u00f3n del presupuesto original adjudicado del prestador "
                    + prestador + ". Solicite a Sistemas verificar la asociaci\u00f3n hist\u00f3rica antes de continuar.");
        }
        org.json.JSONObject actual = v.getJSONObject("documento_actual");
        String[] identidad = {"id_requerimiento_presupuesto","id_requerimiento","id_prestador","tipo_documento",
            "dl_group_id","dl_folder_id","dl_file_entry_id","dl_file_uuid"};
        for (String clave : identidad) {
            if (!anterior.optString(clave).equals(actual.optString(clave))) {
                throw new PresupuestoAdjudicadoException(errorIdentidad);
            }
        }
        return id;
    }

    public List<RequerimientoCompraComparativa> cargar(final RequerimientoCompra r)
            throws Exception {
        return cargar(r, null);
    }

    public List<RequerimientoCompraComparativa> cargar(final RequerimientoCompra r, Transaccion tx)
            throws Exception {
        int id = r.getIdRequerimientoCompra();
        List<RequerimientoCompraComparativa> lista = tx == null
                ? RequerimientoCompraComparativaServiceUtil.listar(id) : tx.listarComparativas(id, 0);

        if (lista.isEmpty()) {
            throw new SinComparativaGuardadaException(
                    "El requerimiento no tiene presupuestos de prestadores cargados.");
        }

        boolean guardada = false;
        for (RequerimientoCompraComparativa c : lista) {
            if (c.getIdComparativa() > 0) {
                guardada = true;
                break;
            }
        }
        if (!guardada) return lista;
        if (r.tienePrestadorAdjudicado() && (r.isCotizado() || r.isReclamoRP() || r.isOrdenCompra()
                || WebKeysCompras.esParaAutorizar(r.getEstado()) || WebKeysCompras.esAutorizado(r.getEstado()))) {
            // Este modelo pertenece a la consulta consolidada y tambien se usa para imprimirla.
            int ganador = r.getIdPrestadorAdjudicadoInt();
            r.setDetalles(renglonesComparables(r.getDetalles(), tx == null
                    ? RequerimientoCompraComparativaServiceUtil.listarOmitidosOfertados(id, ganador)
                    : tx.listarOmitidosOfertados(id, ganador)));
        }
        validarPrestaciones(r.getDetalles());
        for (RequerimientoCompraComparativa c : lista) {
            completarDetalles(r, c);
        }

        Collections.sort(lista, new Comparator<RequerimientoCompraComparativa>() {
            public int compare(RequerimientoCompraComparativa a,
                               RequerimientoCompraComparativa b) {

                int adjudicado = r.getIdPrestadorAdjudicadoInt();

                if (a.getIdPrestador() == adjudicado
                        && b.getIdPrestador() != adjudicado) {
                    return -1;
                }

                if (b.getIdPrestador() == adjudicado
                        && a.getIdPrestador() != adjudicado) {
                    return 1;
                }

                BigDecimal totalA = a.getTotal();
                BigDecimal totalB = b.getTotal();

                if (totalA == null && totalB != null) {
                    return 1;
                }

                if (totalB == null && totalA != null) {
                    return -1;
                }

                if (totalA != null && totalB != null) {
                    int comparacion = totalA.compareTo(totalB);

                    if (comparacion != 0) {
                        return comparacion;
                    }
                }

                return a.getIdPrestador() < b.getIdPrestador() ? -1
                        : a.getIdPrestador() == b.getIdPrestador() ? 0 : 1;
            }
        });

        return lista;
    }

    public Map<Integer, Map<Integer, String>> obtenerPreciosPorPrestador(int idRequerimiento)
            throws Exception {
        return obtenerPreciosPorPrestador(RequerimientoCompraComparativaServiceUtil.listar(idRequerimiento));
    }

    public Map<Integer, Map<Integer, String>> obtenerPreciosPorPrestador(List<RequerimientoCompraComparativa> ofertas) {
        Map<Integer, Map<Integer, String>> precios =
                new HashMap<Integer, Map<Integer, String>>();
        for (RequerimientoCompraComparativa c : ofertas) {
            Map<Integer, String> importes = new HashMap<Integer, String>();
            for (RequerimientoCompraComparativaDetalle d : c.getDetalles()) {
                if (d.getImporteUnitario() != null) {
                    importes.put(Integer.valueOf(d.getIdPrestacion()),
                            d.getImporteUnitario().toPlainString());
                }
            }
            precios.put(Integer.valueOf(c.getIdPrestador()), importes);
        }
        return precios;
    }

    public RequerimientoCompraComparativa cargarPrestador(RequerimientoCompra r,
            int idPrestador) throws Exception {
        validarPrestaciones(r.getDetalles());
        String estadosEnvio = ConfiguracionComprasHelper.leerObligatoria(ConfiguracionComprasHelper.CONFIG_ESTADOS_ENVIO);
        String estadoEnviado = ConfiguracionComprasHelper.resolverEstadoEnvio("ENVIADO", estadosEnvio);
        String estadoCotizado = ConfiguracionComprasHelper.resolverEstadoEnvio("COTIZADO", estadosEnvio);
        boolean enviado = false;
        for (PrestadorCotizacion p : BusquedaRequerimientoCompraServiceUtil
                .listarPrestadoresEnviados(r.getIdRequerimientoCompra())) {
            if (p.getIdPrestador() == idPrestador
                    && p.admitePresupuesto(estadoEnviado, estadoCotizado)) {
                enviado = true;
                break;
            }
        }
        if (!enviado || r.esSectorSinCotizacionPrestador()) {
            throw new IllegalArgumentException("Seleccione un prestador notificado para este requerimiento.");
        }
        List<RequerimientoCompraComparativa> lista =
                RequerimientoCompraComparativaServiceUtil.listar(
                        r.getIdRequerimientoCompra(), idPrestador);
        if (lista.size() != 1) {
            throw new IllegalArgumentException("No se pudo cargar el prestador seleccionado.");
        }
        RequerimientoCompraComparativa c = lista.get(0);
        if (c.getIdComparativa() == 0) {
            aplicarDefaultsConfigurados(c);
        }
        completarDetalles(r, c);
        return c;
    }

    public String huellaOferta(int id, int prestador) throws Exception {
        Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        try {
            return tx.getHuellaOferta(id, prestador);
        } finally {
            tx.cerrar();
        }
    }

    public List<RequerimientoCompraComparativa> ofertasPendientesRp(RequerimientoCompra r) throws Exception {
        if (r == null || !r.isActivo() || !r.isReclamoRP() || r.esSectorSinCotizacionPrestador()) {
            return Collections.emptyList();
        }
        return ofertasSinRenglones(RequerimientoCompraComparativaServiceUtil.listar(r.getIdRequerimientoCompra()));
    }

    // listar(id, 0) trae exclusivamente presupuestos vigentes y su oferta, si existe.
    private List<RequerimientoCompraComparativa> ofertasSinRenglones(List<RequerimientoCompraComparativa> ofertas) {
        List<RequerimientoCompraComparativa> pendientes = new ArrayList<RequerimientoCompraComparativa>();
        Set<Integer> vistos = new HashSet<Integer>();
        for (RequerimientoCompraComparativa c : ofertas) {
            if (!vistos.add(Integer.valueOf(c.getIdPrestador()))) {
                throw new IllegalArgumentException("Hay dos presupuestos activos del mismo proveedor. Revise los originales.");
            }
            if (c.getDetalles().isEmpty()) pendientes.add(c);
        }
        return pendientes;
    }

    public static final class EditorOfertaRp {
        public final String huella;
        public final List<RequerimientoCompraComparativa> proveedores;
        public final RequerimientoCompraComparativa oferta;

        EditorOfertaRp(String huella, List<RequerimientoCompraComparativa> proveedores, RequerimientoCompraComparativa oferta) {
            this.huella = huella;
            this.proveedores = proveedores;
            this.oferta = oferta;
        }
    }

    public EditorOfertaRp cargarEditorRectificacion(int id, int prestador, ThemeDisplay tema) throws Exception {
        Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        try {
            RequerimientoCompra r = tx.bloquearYObtenerRequerimiento(id);
            if (tema == null || !tema.isSignedIn() || tema.getUser() == null
                    || tema.getUser().getUserId() != tema.getUserId() || tema.getScopeGroupId() <= 0
                    || tema.getCompanyId() != tema.getUser().getCompanyId()
                    || !ConfiguracionComprasHelper.puedeRegistrarOferta(tema.getUser(), r)
                    || r.esSectorSinCotizacionPrestador()) {
                throw new IllegalArgumentException("El requerimiento no admite rectificar ofertas de prestadores.");
            }
            List<RequerimientoCompraComparativa> proveedores = prestadoresRectificacion(tx, id);
            RequerimientoCompraComparativa oferta = prestador > 0
                    ? cargarOfertaRectificacion(tx, r, prestador, proveedores) : null;
            return new EditorOfertaRp(prestador > 0 ? tx.getHuellaPreparacionAutorizacion(id) : null,
                    proveedores, oferta);
        } finally {
            tx.cerrar();
        }
    }

    private List<RequerimientoCompraComparativa> prestadoresRectificacion(Transaccion tx, int id) throws Exception {
        String estados = tx.getConfiguracionCompra(ConfiguracionComprasHelper.CONFIG_ESTADOS_ENVIO);
        return tx.listarPrestadoresRectificacionCotizacion(id,
                ConfiguracionComprasHelper.resolverEstadoEnvio("ENVIADO", estados),
                ConfiguracionComprasHelper.resolverEstadoEnvio("COTIZADO", estados));
    }

    RequerimientoCompraComparativa cargarOfertaRectificacion(Transaccion tx, RequerimientoCompra actual, int prestador)
            throws Exception {
        return cargarOfertaRectificacion(tx, actual, prestador, prestadoresRectificacion(tx, actual.getIdRequerimientoCompra()));
    }

    private RequerimientoCompraComparativa cargarOfertaRectificacion(Transaccion tx, RequerimientoCompra actual, int prestador,
            List<RequerimientoCompraComparativa> candidatos) throws Exception {
        int id = actual.getIdRequerimientoCompra();
        boolean pertenece = false;
        for (RequerimientoCompraComparativa candidato : candidatos) {
            if (candidato.getIdRequerimiento() == id && candidato.getIdPrestador() == prestador) {
                pertenece = true;
                break;
            }
        }
        if (!pertenece) throw new IllegalArgumentException("Seleccione un prestador del requerimiento habilitado para cotizar.");
        List<RequerimientoCompraComparativa> ofertas = tx.listarComparativas(id, prestador);
        if (ofertas.size() != 1 || ofertas.get(0).getIdPrestador() != prestador || ofertas.get(0).getIdRequerimiento() != id) {
            throw new IllegalArgumentException("No se pudo identificar la oferta de ese prestador.");
        }
        // Las bajas por adjudicacion pueden seguir cotizadas por otros prestadores.
        List<RequerimientoCompraDetalle> detalles = actual.getDetalles();
        if (actual.tienePrestadorAdjudicado()) {
            detalles = renglonesComparables(detalles,
                    tx.listarOmitidosRectificacionCotizaciones(id, actual.getIdPrestadorAdjudicadoInt()));
        }
        validarPrestaciones(detalles);
        RequerimientoCompraComparativa oferta = ofertas.get(0);
        completarDetalles(detalles, oferta);
        return oferta;
    }

    void guardarRectificacion(Transaccion tx, RequerimientoCompraComparativa oferta,
            Map<String,String> entrada, String usuario) throws Exception {
        List<RequerimientoCompraComparativa> lista = Collections.singletonList(oferta);
        Map<String,List<String>> opciones = cargarOpciones(tx);
        conservarOpcionVigente(opciones, "PAGO", oferta.getFormaPago());
        conservarOpcionVigente(opciones, "PLAZO", oferta.getPlazoEntrega());
        conservarOpcionVigente(opciones, "VALIDEZ", oferta.getValidezPresupuesto());
        conservarOpcionVigente(opciones, "ENVIO", oferta.getEnvio());
        aplicarEntrada(opciones, lista, entrada, true);
        persistirOfertas(tx, lista, usuario);
    }

    public EditorOfertaRp cargarEditorOfertaRp(RequerimientoCompra r, int rp, int prestador, ThemeDisplay tema)
            throws Exception {
        Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        try {
            String huella = new RecuperacionDocumentoComparativaHelper().huellaEdicionPresupuestoRp(tx, r, rp, tema);
            if (WebKeysCompras.isEmpty(huella)) {
                throw new IllegalArgumentException("Este requerimiento ya no admite cargar presupuestos.");
            }
            List<RequerimientoCompraComparativa> proveedores = proveedoresOfertaRp(tx, r.getIdRequerimientoCompra(), rp);
            RequerimientoCompraComparativa oferta = prestador > 0 ? prepararOfertaRp(r, prestador, proveedores) : null;
            return new EditorOfertaRp(huella, proveedores, oferta);
        } finally {
            tx.cerrar();
        }
    }

    private List<RequerimientoCompraComparativa> proveedoresOfertaRp(Transaccion tx, int id, int rp) throws Exception {
        List<RequerimientoCompraComparativa> proveedores =
                new ArrayList<RequerimientoCompraComparativa>(tx.listarComparativas(id, 0));
        Set<Integer> vistos = new HashSet<Integer>();
        for (RequerimientoCompraComparativa oferta : proveedores) {
            if (oferta.getIdRequerimiento() != id || oferta.getIdPrestador() <= 0
                    || !vistos.add(Integer.valueOf(oferta.getIdPrestador()))) {
                throw new IllegalArgumentException("Revise los presupuestos duplicados o sin proveedor del requerimiento.");
            }
        }
        for (PrestadorCotizacion candidato : tx.prestadoresRecuperacionPresupuestoRp(id, rp)) {
            if (!vistos.add(Integer.valueOf(candidato.getIdPrestador()))) {
                throw new IllegalArgumentException("Los presupuestos cambiaron. Vuelva a abrir la comparativa.");
            }
            List<RequerimientoCompraComparativa> cotizaciones = tx.listarComparativas(id, candidato.getIdPrestador());
            if (cotizaciones.size() != 1) {
                throw new IllegalArgumentException("No se pudo recuperar la cotizacion del proveedor.");
            }
            RequerimientoCompraComparativa c = cotizaciones.get(0);
            if (c.getIdRequerimiento() != id || c.getIdPrestador() != candidato.getIdPrestador()) {
                throw new IllegalArgumentException("La cotizacion no corresponde al proveedor del expediente.");
            }
            proveedores.add(c);
        }
        return proveedores;
    }

    private RequerimientoCompraComparativa prepararOfertaRp(RequerimientoCompra r, int prestador,
            List<RequerimientoCompraComparativa> proveedores) {
        for (RequerimientoCompraComparativa oferta : proveedores) {
            if (oferta.getIdPrestador() == prestador) {
                validarPrestaciones(r.getDetalles());
                completarDetalles(r, oferta);
                if (oferta.tieneDetallesRetirados()) {
                    throw new IllegalArgumentException("La oferta contiene prestaciones retiradas. Revise el requerimiento.");
                }
                return oferta;
            }
        }
        throw new IllegalArgumentException("Seleccione un proveedor de este expediente.");
    }

    public void guardarOfertaPendienteRp(int id, int rp, int prestador, String huella,
            Map<String, String> entrada, ThemeDisplay tema, java.io.File archivo, String nombreArchivo,
            com.liferay.portal.service.ServiceContext servicio) throws Exception {
        if (id <= 0 || rp <= 0 || prestador <= 0 || WebKeysCompras.isEmpty(huella) || entrada == null) {
            throw new IllegalArgumentException("Vuelva a abrir el presupuesto desde la comparativa.");
        }
        Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        PresupuestoCompraHelper.ArchivoOfertaRp copia = null;
        boolean commitIniciado = false;
        try {
            RequerimientoCompra r = tx.bloquearReparacionAdjudicadoRp(id);
            if (r == null || !r.isActivo() || !r.isReclamoRP() || r.esSectorSinCotizacionPrestador()) {
                throw new IllegalArgumentException("El requerimiento ya no admite cargar presupuestos.");
            }
            r.setDetalles(tx.getDetalles(id));
            String actual = new RecuperacionDocumentoComparativaHelper().huellaEdicionPresupuestoRp(tx, r, rp, tema);
            if (!huella.equals(actual)) {
                throw new IllegalArgumentException("Los datos cambiaron. Vuelva a abrir el presupuesto.");
            }
            RequerimientoCompraComparativa oferta = prepararOfertaRp(r, prestador, proveedoresOfertaRp(tx, id, rp));
            List<RequerimientoCompraComparativa> lista = Collections.singletonList(oferta);
            aplicarEntrada(tx, lista, entrada, true);
            if (prestador == r.getIdPrestadorAdjudicadoInt()) validarImportesOfertaAdjudicada(r, oferta);
            copia = new PresupuestoCompraHelper.ArchivoOfertaRp(archivo, nombreArchivo);
            int presupuesto = new PresupuestoCompraHelper().guardarArchivoOfertaRp(tx, id, rp, oferta, tema, servicio, copia);
            if (prestador == r.getIdPrestadorAdjudicadoInt() && presupuesto != tx.presupuestoCoincidenteRp(id, rp)) {
                throw new IllegalArgumentException("El presupuesto adjudicado no coincide con las prestaciones e importes del RP.");
            }
            tx.guardarDatosComparativas(lista, Collections.<Integer>emptyList(), tema.getUser().getScreenName());
            commitIniciado = true;
            tx.commit();
        } catch (Exception fallo) {
            try {
                tx.rollback();
            } catch (Exception falloRollback) {
                com.liferay.portal.kernel.log.LogFactoryUtil.getLog(getClass()).error(
                        "No se pudo confirmar el rollback del presupuesto del requerimiento " + id, falloRollback);
                throw new Exception("No se pudo confirmar el guardado. Vuelva a consultar el presupuesto.", fallo);
            }
            if (commitIniciado) throw new Exception("No se pudo confirmar el guardado. Vuelva a consultar el presupuesto.", fallo);
            if (copia != null) copia.compensar(fallo, id);
            throw fallo;
        } finally {
            tx.cerrar();
        }
    }

    public RequerimientoCompraComparativa cargarOfertaPendienteRp(RequerimientoCompra r, int prestador) throws Exception {
        return prepararOfertaPendiente(r, prestador, ofertasPendientesRp(r));
    }

    private RequerimientoCompraComparativa prepararOfertaPendiente(RequerimientoCompra r, int prestador,
            List<RequerimientoCompraComparativa> pendientes) {
        for (RequerimientoCompraComparativa c : pendientes) {
            if (c.getIdPrestador() == prestador && c.getIdRequerimiento() == r.getIdRequerimientoCompra()) {
                validarPrestaciones(r.getDetalles());
                completarDetalles(r, c);
                return c;
            }
        }
        throw new IllegalArgumentException("El proveedor ya tiene renglones cargados o falta su presupuesto.");
    }

    public void guardarOfertaPendienteRp(int id, int rp, int prestador, String huella,
            Map<String, String> entrada, ThemeDisplay tema) throws Exception {
        if (id <= 0 || rp <= 0 || prestador <= 0 || huella == null || huella.length() == 0 || entrada == null) {
            throw new IllegalArgumentException("Vuelva a abrir la oferta desde el requerimiento.");
        }
        Transaccion tx = EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        boolean commitIniciado = false;
        try {
            RequerimientoCompra r = tx.bloquearReparacionAdjudicadoRp(id);
            if (r == null || !r.isActivo() || !r.isReclamoRP() || r.esSectorSinCotizacionPrestador()) {
                throw new IllegalArgumentException("El requerimiento ya no admite completar ofertas.");
            }
            r.setDetalles(tx.getDetalles(id));
            RecuperacionDocumentoComparativaHelper.Contexto contexto =
                    new RecuperacionDocumentoComparativaHelper().consultar(tx, r, tema, true, "");
            if (contexto == null || contexto.disponible || contexto.rp != rp || !huella.equals(contexto.huella)) {
                throw new IllegalArgumentException("Los datos o los presupuestos cambiaron. Vuelva a abrir la comparativa.");
            }
            RequerimientoCompraComparativa oferta = prepararOfertaPendiente(r, prestador,
                    ofertasSinRenglones(tx.listarComparativas(id, 0)));
            List<RequerimientoCompraComparativa> lista = Collections.singletonList(oferta);
            aplicarEntrada(tx, lista, entrada, true);
            if (prestador == r.getIdPrestadorAdjudicadoInt()) validarImportesOfertaAdjudicada(r, oferta);
            tx.guardarDatosComparativas(lista, Collections.<Integer>emptyList(), tema.getUser().getScreenName());
            commitIniciado = true;
            tx.commit();
        } catch (Exception e) {
            try {
                tx.rollback();
            } catch (Exception falloRollback) {
                com.liferay.portal.kernel.log.LogFactoryUtil.getLog(RequerimientoCompraComparativaHelper.class)
                        .error("No se pudo confirmar el rollback de la oferta del requerimiento " + id, falloRollback);
                throw new Exception("No se pudo confirmar el guardado. Vuelva a consultar la oferta.", e);
            }
            if (commitIniciado) throw new Exception("No se pudo confirmar el guardado. Vuelva a consultar la oferta.", e);
            throw e;
        } finally {
            tx.cerrar();
        }
    }

    private void validarImportesOfertaAdjudicada(RequerimientoCompra r, RequerimientoCompraComparativa oferta) {
        Map<Integer, RequerimientoCompraComparativaDetalle> porPrestacion =
                new HashMap<Integer, RequerimientoCompraComparativaDetalle>();
        for (RequerimientoCompraComparativaDetalle d : oferta.getDetalles()) {
            porPrestacion.put(Integer.valueOf(d.getIdPrestacion()), d);
        }
        for (RequerimientoCompraDetalle adjudicado : r.getDetalles()) {
            RequerimientoCompraComparativaDetalle cotizado = porPrestacion.get(adjudicado.getIdPrestacion());
            if (cotizado != null && adjudicado.sinCantidadAdjudicada() && cotizado.getCantidad() == null) continue;
            if (cotizado == null || adjudicado.getCantidad() == null || !adjudicado.getCantidad().equals(cotizado.getCantidad())
                    || cotizado.getImporteUnitario() == null || adjudicado.getPrecioUnitarioEstimado() == null
                    || cotizado.getImporteUnitario().compareTo(adjudicado.getPrecioUnitarioEstimado()) != 0) {
                throw new IllegalArgumentException("La cantidad o el precio del presupuesto para "
                        + adjudicado.getCodigoItemVisible() + " difiere del adjudicado. Revise el original.");
            }
        }
    }

    private List<RequerimientoCompraDetalle> renglonesComparables(List<RequerimientoCompraDetalle> activos,
            List<RequerimientoCompraDetalle> omitidosOfertados) {
        Map<Integer, RequerimientoCompraDetalle> porId = new TreeMap<Integer, RequerimientoCompraDetalle>();
        for (RequerimientoCompraDetalle d : activos) {
            // Antes de la baja por adjudicacion, el cero podia quedar activo.
            if (!d.sinCantidadAdjudicada()) porId.put(d.getId(), d);
        }
        for (RequerimientoCompraDetalle d : omitidosOfertados) porId.put(d.getId(), d);
        return new ArrayList<RequerimientoCompraDetalle>(porId.values());
    }

    private void completarDetalles(RequerimientoCompra r,
            RequerimientoCompraComparativa c) {
        completarDetalles(r.getDetalles(), c);
    }

    private void completarDetalles(List<RequerimientoCompraDetalle> items,
            RequerimientoCompraComparativa c) {
        Map<Integer, RequerimientoCompraComparativaDetalle> guardados =
                new HashMap<Integer, RequerimientoCompraComparativaDetalle>();
        for (RequerimientoCompraComparativaDetalle d : c.getDetalles()) {
            guardados.put(Integer.valueOf(d.getIdPrestacion()), d);
        }
        List<RequerimientoCompraComparativaDetalle> detalles =
                new ArrayList<RequerimientoCompraComparativaDetalle>();
        StringBuilder prestacionesEsperadas = new StringBuilder();
        for (RequerimientoCompraDetalle item : items) {
            if (prestacionesEsperadas.length() > 0) {
                prestacionesEsperadas.append(',');
            }
            prestacionesEsperadas.append(item.getIdPrestacionInt());
            RequerimientoCompraComparativaDetalle d = guardados.remove(item.getIdPrestacion());
            if (d == null) {
                d = new RequerimientoCompraComparativaDetalle();
                d.setIdPrestacion(item.getIdPrestacionInt());
            }
            d.setCodigo(item.getCodigoItemVisible());
            d.setPrestacion(item.getDescripcionItemVisible());
            detalles.add(d);
        }

        c.setHayDetallesRetirados(!guardados.isEmpty());
        c.setDetalles(detalles);
        c.setPrestacionesEsperadas(prestacionesEsperadas.toString());
        calcular(c);
    }

    public List<RequerimientoCompraComparativa> listarParaRecuperacion(int id) throws Exception {
        if (id <= 0) throw new IllegalArgumentException("Debe informar el requerimiento.");
        return RequerimientoCompraComparativaServiceUtil.listarParaRecuperacion(id);
    }

    public List<RequerimientoCompraComparativa> obtenerInconsistencias(RequerimientoCompra r,
            List<RequerimientoCompraComparativa> guardadas) {
        if (r == null || guardadas == null) {
            throw new IllegalArgumentException("No se pudo revisar la comparativa.");
        }
        validarPrestaciones(r.getDetalles());
        Set<Integer> vigentes = new HashSet<Integer>();
        for (RequerimientoCompraDetalle item : r.getDetalles()) vigentes.add(item.getIdPrestacion());
        List<RequerimientoCompraComparativa> inconsistencias =
                new ArrayList<RequerimientoCompraComparativa>();
        for (RequerimientoCompraComparativa c : guardadas) {
            List<RequerimientoCompraComparativaDetalle> fuera =
                    new ArrayList<RequerimientoCompraComparativaDetalle>();
            for (RequerimientoCompraComparativaDetalle d : c.getDetalles()) {
                if (!vigentes.contains(Integer.valueOf(d.getIdPrestacion()))) {
                    RequerimientoCompraComparativaDetalle copia = new RequerimientoCompraComparativaDetalle();
                    copia.setIdDetalle(d.getIdDetalle()); copia.setIdPrestacion(d.getIdPrestacion());
                    copia.setCodigo(d.getCodigo()); copia.setPrestacion(d.getPrestacion());
                    copia.setCantidad(d.getCantidad()); copia.setImporteUnitario(d.getImporteUnitario());
                    copia.setBajaReal(d.isBajaReal()); fuera.add(copia);
                }
            }
            if (!fuera.isEmpty()) {
                RequerimientoCompraComparativa diagnostico = copiarCabeceraRecuperacion(c, fuera);
                calcular(diagnostico);
                inconsistencias.add(diagnostico);
            }
        }
        return inconsistencias;
    }

    public String firmaRecuperacion(RequerimientoCompra r,
            List<RequerimientoCompraComparativa> guardadas) {
        if (r == null || r.getIdRequerimientoCompra() <= 0 || guardadas == null) {
            throw new IllegalArgumentException("No se pudo verificar la comparativa a corregir.");
        }
        validarPrestaciones(r.getDetalles());
        StringBuilder firma = new StringBuilder("RC1:");
        agregarFirmaRecuperacion(firma, Integer.valueOf(r.getIdRequerimientoCompra()));
        agregarFirmaRecuperacion(firma, Integer.valueOf(r.getEstado()));
        agregarFirmaRecuperacion(firma, Boolean.valueOf(r.isActivo()));
        Map<Integer, RequerimientoCompraDetalle> vigentes = new TreeMap<Integer, RequerimientoCompraDetalle>();
        for (RequerimientoCompraDetalle d : r.getDetalles()) vigentes.put(d.getIdPrestacion(), d);
        agregarFirmaRecuperacion(firma, Integer.valueOf(vigentes.size()));
        for (RequerimientoCompraDetalle d : vigentes.values()) {
            agregarFirmaRecuperacion(firma, d.getId());
            agregarFirmaRecuperacion(firma, d.getIdPrestacion());
            agregarFirmaRecuperacion(firma, d.getCantidad());
            agregarFirmaRecuperacion(firma, d.getPrecioUnitarioEstimado());
        }
        Map<Integer, RequerimientoCompraComparativa> ordenadas =
                new TreeMap<Integer, RequerimientoCompraComparativa>();
        for (RequerimientoCompraComparativa c : guardadas) {
            if (c == null || c.getIdComparativa() <= 0 || c.getIdRequerimiento() != r.getIdRequerimientoCompra()
                    || ordenadas.put(Integer.valueOf(c.getIdComparativa()), c) != null) {
                throw new IllegalArgumentException("La comparativa cambio. Actualice la pantalla.");
            }
        }
        agregarFirmaRecuperacion(firma, Integer.valueOf(ordenadas.size()));
        Set<Integer> ids = new HashSet<Integer>();
        for (RequerimientoCompraComparativa c : ordenadas.values()) {
            agregarFirmaRecuperacion(firma, Integer.valueOf(c.getIdComparativa()));
            agregarFirmaRecuperacion(firma, Integer.valueOf(c.getIdPrestador()));
            agregarFirmaRecuperacion(firma, c.getFechaPresupuesto() == null ? null
                    : Long.valueOf(c.getFechaPresupuesto().getTime()));
            agregarFirmaRecuperacion(firma, c.getFormaPago());
            agregarFirmaRecuperacion(firma, c.getPlazoEntrega());
            agregarFirmaRecuperacion(firma, c.getValidezPresupuesto());
            agregarFirmaRecuperacion(firma, c.getEnvio());
            agregarFirmaRecuperacion(firma, c.getIva());
            agregarFirmaRecuperacion(firma, c.getIibb());
            Map<Integer, RequerimientoCompraComparativaDetalle> detalles =
                    new TreeMap<Integer, RequerimientoCompraComparativaDetalle>();
            for (RequerimientoCompraComparativaDetalle d : c.getDetalles()) {
                if (d == null || d.getIdDetalle() <= 0 || d.getIdPrestacion() <= 0
                        || !ids.add(Integer.valueOf(d.getIdDetalle()))) {
                    throw new IllegalArgumentException("Los renglones de comparativa no son validos.");
                }
                detalles.put(Integer.valueOf(d.getIdDetalle()), d);
            }
            agregarFirmaRecuperacion(firma, Integer.valueOf(detalles.size()));
            for (RequerimientoCompraComparativaDetalle d : detalles.values()) {
                agregarFirmaRecuperacion(firma, Integer.valueOf(d.getIdDetalle()));
                agregarFirmaRecuperacion(firma, Integer.valueOf(d.getIdPrestacion()));
                agregarFirmaRecuperacion(firma, d.getCantidad());
                agregarFirmaRecuperacion(firma, d.getImporteUnitario());
                agregarFirmaRecuperacion(firma, Boolean.valueOf(d.isBajaReal()));
            }
        }
        return firma.toString();
    }

    private void agregarFirmaRecuperacion(StringBuilder firma, Object valor) {
        String dato = valor == null ? null : valor instanceof BigDecimal
                ? ((BigDecimal) valor).toPlainString() : String.valueOf(valor);
        if (dato == null) firma.append("-1:");
        else firma.append(dato.length()).append(':').append(dato);
    }

    public boolean puedeReparar(RequerimientoCompra r,
            List<RequerimientoCompraComparativa> inconsistencias) throws Exception {
        if (r == null || !r.isActivo() || !tienenBajaRealRecuperacion(inconsistencias)) return false;
        ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion tx =
                ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        try {
            return estadoPermiteRecuperacion(r, tx.getConfiguracionCompra("COMPRAS_ESTADOS_IDS"))
                    && !tx.tieneCreacionReclamoPrestacional(r.getIdRequerimientoCompra())
                    && !tx.tieneOrdenCompra(r.getIdRequerimientoCompra());
        } finally {
            try { tx.rollback(); } finally { tx.cerrar(); }
        }
    }

    private boolean estadoPermiteRecuperacion(RequerimientoCompra r, String estados) {
        return r != null && r.isActivo()
                && (r.getEstado() == ConfiguracionComprasHelper.resolverEstado("A_COTIZAR", estados)
                    || r.getEstado() == ConfiguracionComprasHelper.resolverEstado("COTIZADO", estados));
    }

    private boolean tienenBajaRealRecuperacion(List<RequerimientoCompraComparativa> inconsistencias) {
        if (inconsistencias == null || inconsistencias.isEmpty()) return false;
        for (RequerimientoCompraComparativa c : inconsistencias) {
            if (c == null || c.getDetalles() == null || c.getDetalles().isEmpty()) return false;
            for (RequerimientoCompraComparativaDetalle d : c.getDetalles()) {
                if (d == null || d.getIdDetalle() <= 0 || !d.isBajaReal()) return false;
            }
        }
        return true;
    }

    public int reparar(int id, String firma, String usuario) throws Exception {
        if (id <= 0 || firma == null || firma.length() == 0) {
            throw new IllegalArgumentException("Actualice la comparativa antes de corregirla.");
        }
        if (usuario == null || usuario.trim().length() == 0 || usuario.length() > 100) {
            throw new IllegalArgumentException("No se pudo determinar el usuario de auditoria.");
        }
        ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion tx =
                ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        boolean commitIniciado = false;
        try {
            RequerimientoCompra actual = tx.bloquearYObtenerRequerimiento(id);
            if (!estadoPermiteRecuperacion(actual, tx.getConfiguracionCompra("COMPRAS_ESTADOS_IDS"))) {
                throw new IllegalArgumentException("La comparativa no puede corregirse en el estado actual.");
            }
            if (tx.tieneCreacionReclamoPrestacional(id) || tx.tieneOrdenCompra(id)) {
                throw new IllegalArgumentException("No se puede corregir una comparativa con RP u orden de compra iniciados.");
            }
            tx.bloquearPrestacionesComparativaCorreccion(id);
            List<RequerimientoCompraComparativa> guardadas = tx.listarComparativasParaRecuperacion(id);
            if (!firma.equals(firmaRecuperacion(actual, guardadas))) {
                throw new IllegalArgumentException("La comparativa o sus prestaciones cambiaron. Actualice la pantalla.");
            }
            List<RequerimientoCompraComparativa> inconsistencias = obtenerInconsistencias(actual, guardadas);
            if (!tienenBajaRealRecuperacion(inconsistencias)) {
                throw new IllegalArgumentException("No se pudo acreditar la baja de todas las prestaciones. Requiere revision manual.");
            }
            List<Integer> retirados = new ArrayList<Integer>();
            List<RequerimientoCompraComparativa> auditoria = new ArrayList<RequerimientoCompraComparativa>();
            for (RequerimientoCompraComparativa c : inconsistencias) {
                for (RequerimientoCompraComparativaDetalle d : c.getDetalles()) {
                    retirados.add(Integer.valueOf(d.getIdDetalle()));
                }
                auditoria.add(copiarCabeceraRecuperacion(c,
                        new ArrayList<RequerimientoCompraComparativaDetalle>()));
            }
            Set<Integer> idsRetirados = new HashSet<Integer>(retirados);
            List<RequerimientoCompraComparativa> esperadas = new ArrayList<RequerimientoCompraComparativa>();
            int antes = 0;
            for (RequerimientoCompraComparativa c : guardadas) {
                List<RequerimientoCompraComparativaDetalle> conservados =
                        new ArrayList<RequerimientoCompraComparativaDetalle>();
                for (RequerimientoCompraComparativaDetalle d : c.getDetalles()) {
                    antes++;
                    if (!idsRetirados.contains(Integer.valueOf(d.getIdDetalle()))) conservados.add(d);
                }
                esperadas.add(copiarCabeceraRecuperacion(c, conservados));
            }
            String firmaEsperada = firmaRecuperacion(actual, esperadas);
            tx.guardarDatosComparativas(auditoria, retirados, usuario);
            List<RequerimientoCompraComparativa> restantes = tx.listarComparativasParaRecuperacion(id);
            int despues = 0;
            for (RequerimientoCompraComparativa c : restantes) despues += c.getDetalles().size();
            if (antes - despues != retirados.size() || !firmaEsperada.equals(firmaRecuperacion(actual, restantes))
                    || !obtenerInconsistencias(actual, restantes).isEmpty()) {
                throw new IllegalArgumentException("No se pudo verificar la correccion completa de la comparativa.");
            }
            commitIniciado = true;
            tx.commit();
            return retirados.size();
        } catch (Exception error) {
            try {
                tx.rollback();
            } catch (Exception rollbackError) {
                com.liferay.portal.kernel.log.LogFactoryUtil.getLog(RequerimientoCompraComparativaHelper.class)
                        .error("No se pudo confirmar el rollback de la recuperacion de comparativa.", rollbackError);
                throw new Exception("No se pudo confirmar la correccion. Actualice la pantalla antes de reintentar.", error);
            }
            if (commitIniciado) {
                throw new Exception("No se pudo confirmar la correccion. Consulte la comparativa antes de reintentar.", error);
            }
            if (error instanceof java.sql.SQLException) {
                com.liferay.portal.kernel.log.LogFactoryUtil.getLog(RequerimientoCompraComparativaHelper.class)
                        .error("No se pudo persistir la recuperacion de comparativa.", error);
                throw new Exception("No se pudo corregir la comparativa por un error de persistencia.", error);
            }
            throw error;
        } finally {
            tx.cerrar();
        }
    }

    private RequerimientoCompraComparativa copiarCabeceraRecuperacion(RequerimientoCompraComparativa origen,
            List<RequerimientoCompraComparativaDetalle> detalles) {
        RequerimientoCompraComparativa copia = RequerimientoCompraComparativa.paraMapeo();
        copia.setIdComparativa(origen.getIdComparativa()); copia.setIdRequerimiento(origen.getIdRequerimiento());
        copia.setIdPrestador(origen.getIdPrestador()); copia.setPrestador(origen.getPrestador());
        copia.setFechaPresupuesto(origen.getFechaPresupuesto()); copia.setFormaPago(origen.getFormaPago());
        copia.setPlazoEntrega(origen.getPlazoEntrega()); copia.setValidezPresupuesto(origen.getValidezPresupuesto());
        copia.setEnvio(origen.getEnvio()); copia.setIva(origen.getIva()); copia.setIibb(origen.getIibb());
        copia.setDetalles(detalles);
        return copia;
    }

    public void guardar(List<RequerimientoCompraComparativa> lista,
            Map<String, String> entrada, String usuario) throws Exception {
        ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion tx =
                ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        boolean commitIniciado = false;
        try {
            guardar(tx, lista, entrada, usuario);
            commitIniciado = true;
            tx.commit();
        } catch (Exception error) {
            try {
                tx.rollback();
            } catch (Exception rollbackError) {
                com.liferay.portal.kernel.log.LogFactoryUtil.getLog(RequerimientoCompraComparativaHelper.class)
                        .error("No se pudo confirmar el rollback de la comparativa.", rollbackError);
                throw new Exception("No se pudo confirmar el resultado de la comparativa. Actualice la pantalla antes de reintentar.", error);
            }
            if (commitIniciado) {
                throw new Exception("No se pudo confirmar el resultado de la comparativa. Verifique sus datos antes de reintentar.", error);
            }
            if (error instanceof java.sql.SQLException) {
                com.liferay.portal.kernel.log.LogFactoryUtil.getLog(RequerimientoCompraComparativaHelper.class)
                        .error("No se pudo persistir la comparativa.", error);
                throw new Exception("No se pudo guardar la comparativa por un error de persistencia.", error);
            }
            throw error;
        } finally {
            tx.cerrar();
        }
    }

    public void guardar(ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion tx,
            List<RequerimientoCompraComparativa> lista,
            Map<String, String> entrada, String usuario) throws Exception {
        guardar(tx, lista, entrada, usuario, false);
    }

    public void guardarOferta(ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion tx,
            List<RequerimientoCompraComparativa> lista, Map<String, String> entrada, String usuario) throws Exception {
        guardar(tx, lista, entrada, usuario, true);
    }

    private void guardar(ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion tx,
            List<RequerimientoCompraComparativa> lista, Map<String, String> entrada, String usuario,
            boolean oferta) throws Exception {
        if (usuario == null || usuario.trim().length() == 0 || usuario.length() > 100) {
            throw new IllegalArgumentException("No se pudo determinar el usuario de auditoría.");
        }
        if (tx == null || lista == null) {
            throw new IllegalArgumentException("No se obtuvo la transaccion de la comparativa.");
        }
        if (lista.isEmpty()) {
            return;
        }
        String estados = tx.getConfiguracionCompra("COMPRAS_ESTADOS_IDS");
        for (RequerimientoCompraComparativa comparativa : lista) {
            validarGuardadoEnTransaccion(tx, comparativa, estados, oferta);
        }
        aplicarEntrada(tx, lista, entrada);
        persistirOfertas(tx, lista, usuario);
    }

    private void persistirOfertas(Transaccion tx, List<RequerimientoCompraComparativa> lista,
            String usuario) throws Exception {
        List<Integer> vaciados = new ArrayList<Integer>();
        for (RequerimientoCompraComparativa c : lista) {
            Iterator<RequerimientoCompraComparativaDetalle> it = c.getDetalles().iterator();
            while (it.hasNext()) {
                RequerimientoCompraComparativaDetalle d = it.next();
                if (d.getCantidad() == null && d.getImporteUnitario() == null) {
                    if (d.getIdDetalle() > 0 && !d.isPrecioAnterior()) {
                        vaciados.add(Integer.valueOf(d.getIdDetalle()));
                    }
                    it.remove();
                }
            }
        }
        tx.guardarDatosComparativas(lista, vaciados, usuario);
    }

    public void guardarDatosValidados(List<RequerimientoCompraComparativa> lista,
            List<Integer> vaciados, String usuario) throws Exception {
        ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion tx =
                ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.abrirTransaccion();
        boolean commitIniciado = false;
        try {
            String estados = tx.getConfiguracionCompra("COMPRAS_ESTADOS_IDS");
            for (RequerimientoCompraComparativa comparativa : lista) {
                validarGuardadoEnTransaccion(tx, comparativa, estados);
            }
            tx.guardarDatosComparativas(lista, vaciados, usuario);
            commitIniciado = true;
            tx.commit();
        } catch (Exception error) {
            try { tx.rollback(); }
            catch (Exception rollbackError) {
                com.liferay.portal.kernel.log.LogFactoryUtil.getLog(RequerimientoCompraComparativaHelper.class)
                        .error("No se pudo confirmar el rollback de la comparativa.", rollbackError);
                throw new Exception("No se pudo confirmar el resultado de la comparativa. Verifique antes de reintentar.", error);
            }
            if (commitIniciado) {
                throw new Exception("No se pudo confirmar el resultado de la comparativa. Verifique antes de reintentar.", error);
            }
            if (error instanceof java.sql.SQLException) {
                com.liferay.portal.kernel.log.LogFactoryUtil.getLog(RequerimientoCompraComparativaHelper.class)
                        .error("No se pudo persistir la comparativa.", error);
                throw new Exception("No se pudo guardar la comparativa por un error de persistencia.", error);
            }
            throw error;
        } finally { tx.cerrar(); }
    }

    private void validarGuardadoEnTransaccion(
            ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion tx,
            RequerimientoCompraComparativa comparativa, String estados) throws Exception {
        validarGuardadoEnTransaccion(tx, comparativa, estados, false);
    }

    private void validarGuardadoEnTransaccion(
            ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion tx,
            RequerimientoCompraComparativa comparativa, String estados, boolean oferta) throws Exception {
        if (comparativa == null || comparativa.getIdRequerimiento() <= 0
                || comparativa.getPrestacionesEsperadas() == null
                || !comparativa.getPrestacionesEsperadas().matches("[1-9][0-9]*(,[1-9][0-9]*)*")) {
            throw new IllegalArgumentException("No se pudo validar la lista de prestaciones. Actualice la pantalla.");
        }
        java.util.Set<Integer> esperadas = new java.util.HashSet<Integer>();
        String[] tokens = comparativa.getPrestacionesEsperadas().split(",");
        for (int i = 0; i < tokens.length; i++) {
            try {
                if (!esperadas.add(Integer.valueOf(tokens[i]))) {
                    throw new IllegalArgumentException("La lista de prestaciones tiene duplicados.");
                }
            } catch (NumberFormatException error) {
                throw new IllegalArgumentException("La lista de prestaciones no es valida.");
            }
        }
        RequerimientoCompra actual = tx.bloquearYObtenerRequerimiento(comparativa.getIdRequerimiento());
        if (actual == null || !actual.isActivo() || actual.isAnulado()
                || (oferta ? actual.getEstado() < 1 || actual.getEstado() > 7
                    : actual.getEstado() != ConfiguracionComprasHelper.resolverEstado("A_COTIZAR", estados))) {
            throw new IllegalArgumentException("La comparativa ya no puede modificarse en el estado actual.");
        }
        if (!oferta && tx.tieneCreacionReclamoPrestacional(comparativa.getIdRequerimiento())) {
            throw new IllegalArgumentException("El requerimiento tiene un RP asociado. Registre la oferta desde Gestionar cotizaciones.");
        }
        if (actual.getDetalles() == null || actual.getDetalles().size() != esperadas.size()) {
            throw new IllegalArgumentException("Las prestaciones cambiaron durante la carga. Actualice la pantalla.");
        }
        java.util.Set<Integer> vigentes = new java.util.HashSet<Integer>();
        for (RequerimientoCompraDetalle detalle : actual.getDetalles()) {
            if (detalle == null || !esperadas.contains(detalle.getIdPrestacion())
                    || !vigentes.add(detalle.getIdPrestacion())) {
                throw new IllegalArgumentException("Las prestaciones cambiaron durante la carga. Actualice la pantalla.");
            }
        }
    }

    public void aplicarEntrada(List<RequerimientoCompraComparativa> lista,
            Map<String, String> entrada) {
        aplicarEntrada(null, lista, entrada);
    }

    public void aplicarEntrada(ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion tx,
            List<RequerimientoCompraComparativa> lista, Map<String, String> entrada) {
        aplicarEntrada(tx, lista, entrada, false);
    }

    private void aplicarEntrada(Transaccion tx, List<RequerimientoCompraComparativa> lista,
            Map<String, String> entrada, boolean ofertaDelRp) {
        aplicarEntrada(cargarOpciones(tx), lista, entrada, ofertaDelRp);
    }

    private void conservarOpcionVigente(Map<String,List<String>> opciones, String campo, Object vigente) {
        if (vigente == null || opciones.get(campo).contains(vigente.toString())) return;
        List<String> permitidas = new ArrayList<String>(opciones.get(campo));
        permitidas.add(vigente.toString());
        opciones.put(campo, permitidas);
    }

    private void aplicarEntrada(Map<String,List<String>> opciones, List<RequerimientoCompraComparativa> lista,
            Map<String,String> entrada, boolean ofertaDelRp) {
        for (RequerimientoCompraComparativa c : lista) {
            String sufijo = "_" + c.getIdPrestador();
            String contexto = "Prestador " + c.getIdPrestador() + ": ";
            if (!String.valueOf(c.getIdPrestador()).equals(entrada.get("prestador" + sufijo))) {
                throw new IllegalArgumentException(
                        "Cambió el prestador de la carga. Vuelva a seleccionarlo.");
            }
            try {
                c.setFechaPresupuesto(fecha(entrada.get("fecha" + sufijo)));
                String pago = opcion(entrada.get("pago" + sufijo), opciones.get("PAGO"), ofertaDelRp, "Forma de pago");
                c.setFormaPago(pago == null ? null : Integer.valueOf(pago));
                c.setPlazoEntrega(opcion(entrada.get("plazo" + sufijo),
                        opciones.get("PLAZO"), true, "Plazo de entrega"));
                String validez = opcion(entrada.get("validez" + sufijo),
                        opciones.get("VALIDEZ"), true, "Validez");
                c.setValidezPresupuesto(validez == null ? null : Integer.valueOf(validez));
                c.setEnvio(opcion(entrada.get("envio" + sufijo),
                        opciones.get("ENVIO"), true, "Envío"));
                c.setIva(importe(entrada.get("iva" + sufijo), "IVA"));
                c.setIibb(importe(entrada.get("iibb" + sufijo), "IIBB"));
                for (RequerimientoCompraComparativaDetalle d : c.getDetalles()) {
                    String clave = sufijo + "_" + d.getIdPrestacion();
                    d.setCantidad(cantidad(entrada.get("cantidad" + clave)));
                    d.setImporteUnitario(importe(entrada.get("importe" + clave),
                            "Importe de prestación " + d.getIdPrestacion()));
                    if (ofertaDelRp) validarRenglonHistorico(d, entrada.get("estado" + clave));
                }
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(contexto + e.getMessage());
            }
            calcular(c);
        }
    }

    static void validarRenglonHistorico(RequerimientoCompraComparativaDetalle detalle, String estado) {
        if ("NO_COTIZADO".equals(estado)) {
            if (detalle.getCantidad() == null && detalle.getImporteUnitario() == null) return;
            throw new IllegalArgumentException("Quite la cantidad y el precio del renglón no cotizado " + detalle.getCodigo() + ".");
        }
        if (!"COTIZADO".equals(estado)) {
            throw new IllegalArgumentException("Indique si el proveedor cotizó el renglón " + detalle.getCodigo() + ".");
        }
        if (detalle.getCantidad() == null || detalle.getCantidad().intValue() <= 0
                || detalle.getImporteUnitario() == null || detalle.getImporteUnitario().signum() < 0) {
            throw new IllegalArgumentException("Ingrese cantidad y precio unitario para " + detalle.getCodigo() + ".");
        }
    }

    public static Map<String, List<String>> cargarOpciones() {
        return cargarOpciones(null);
    }

    private static Map<String, List<String>> cargarOpciones(
            ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion tx) {
        Map<String, List<String>> resultado = new java.util.LinkedHashMap<String, List<String>>();
        for (String campo : new String[] {"PAGO", "PLAZO", "VALIDEZ", "ENVIO"}) {
            String clave = "COMPRAS_COMPARATIVA_" + campo;
            List<String> opciones = ConfiguracionComprasHelper.resolverListaOpciones(clave, leerConfiguracion(tx, clave));
            if ("PAGO".equals(campo) || "VALIDEZ".equals(campo)) {
                for (String opcion : opciones) {
                    try {
                        if (!opcion.matches("[1-9][0-9]*") || Integer.parseInt(opcion) <= 0) {
                            throw new NumberFormatException();
                        }
                    } catch (NumberFormatException error) {
                        throw new ConfiguracionComprasHelper.ConfiguracionInvalidaException(clave, error);
                    }
                }
            }
            resultado.put(campo, opciones);
        }
        return resultado;
    }

    public static void aplicarDefaultsConfigurados(RequerimientoCompraComparativa comparativa) {
        Map<String, List<String>> opciones = cargarOpciones();
        String clave = "COMPRAS_COMPARATIVA_DEFAULTS";
        Map<String, String> defaults = ConfiguracionComprasHelper.parsearPares(clave, leerConfiguracion(null, clave));
        if (defaults.size() != opciones.size()) {
            throw new ConfiguracionComprasHelper.ConfiguracionInvalidaException(clave);
        }
        for (String campo : opciones.keySet()) {
            if (!opciones.get(campo).contains(defaults.get(campo))) {
                throw new ConfiguracionComprasHelper.ConfiguracionInvalidaException(clave);
            }
        }
        comparativa.setFormaPago(Integer.valueOf(defaults.get("PAGO")));
        comparativa.setPlazoEntrega(defaults.get("PLAZO"));
        comparativa.setValidezPresupuesto(Integer.valueOf(defaults.get("VALIDEZ")));
        comparativa.setEnvio(defaults.get("ENVIO"));
    }

    private static String leerConfiguracion(
            ar.com.ospim.compras.requerimientos.service.EditarRequerimientoCompraServiceUtil.Transaccion tx, String clave) {
        if (tx == null) {
            return ConfiguracionComprasHelper.leerObligatoria(clave);
        }
        try {
            return tx.getConfiguracionCompra(clave);
        } catch (Exception error) {
            throw new ConfiguracionComprasHelper.ConfiguracionInvalidaException(clave, error);
        }
    }

    public void calcular(RequerimientoCompraComparativa c) {
        BigDecimal neto = null;
        boolean incompleto = false;
        for (RequerimientoCompraComparativaDetalle d : c.getDetalles()) {
            d.setSubtotal(null);
            if (d.getCantidad() != null && d.getImporteUnitario() != null) {
                d.setSubtotal(d.getImporteUnitario()
                        .multiply(new BigDecimal(d.getCantidad().toString()))
                        .setScale(2, BigDecimal.ROUND_HALF_UP));
                neto = (neto == null ? BigDecimal.ZERO : neto).add(d.getSubtotal());
            } else if (d.getCantidad() != null || d.getImporteUnitario() != null) {
                incompleto = true;
            }
        }
        c.setNeto(neto);
        c.setIncompleto(incompleto);
        c.setTotal(neto == null ? null : neto
                .add(c.getIva() == null ? BigDecimal.ZERO : c.getIva())
                .add(c.getIibb() == null ? BigDecimal.ZERO : c.getIibb()));
    }

    public static String texto(Object valor) {
        if (valor == null) {
            return "";
        }
        if (valor instanceof Date) {
            return new SimpleDateFormat("dd/MM/yyyy").format((Date) valor);
        }
        if (valor instanceof BigDecimal) {
            return ((BigDecimal) valor).toPlainString();
        }
        return valor.toString();
    }

    public static BigDecimal importe(String valor, String campo) {
        String s = texto(valor).trim();
        if (s.length() == 0) {
            return null;
        }
        if (!s.matches("-?[0-9]+([.,][0-9]{1,2})?")) {
            throw new IllegalArgumentException(campo + ": use un importe sin miles y hasta dos decimales.");
        }
        BigDecimal n = new BigDecimal(s.replace(',', '.')).setScale(2);
        if (n.precision() > 18) {
            throw new IllegalArgumentException(campo + ": importe fuera de rango.");
        }
        return n;
    }

    public static Integer cantidad(String valor) {
        String s = texto(valor).trim();
        if (s.length() == 0) {
            return null;
        }
        try {
            if (!s.matches("-?[0-9]+")) {
                throw new NumberFormatException();
            }
            return Integer.valueOf(s);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("La cantidad debe ser un número entero.");
        }
    }

    private Date fecha(String valor) {
        String s = texto(valor).trim();
        if (s.length() == 0) {
            return null;
        }
        SimpleDateFormat formato = new SimpleDateFormat("dd/MM/yyyy");
        formato.setLenient(false);
        ParsePosition posicion = new ParsePosition(0);
        Date fecha = formato.parse(s, posicion);
        if (!s.matches("[0-9]{2}/[0-9]{2}/[0-9]{4}")
                || fecha == null || posicion.getIndex() != s.length()) {
            throw new IllegalArgumentException("Fecha de presupuesto inválida. Use dd/mm/aaaa.");
        }
        if (fecha.after(new Date())) {
            throw new IllegalArgumentException(
                    "La fecha del presupuesto no puede ser posterior al día de hoy.");
        }
        return fecha;
    }

    private String opcion(String valor, List<String> opciones, boolean vacio, String campo) {
        String s = texto(valor).trim();
        if (vacio && s.length() == 0) {
            return null;
        }
        for (String opcion : opciones) {
            if (opcion.equals(s)) {
                return s;
            }
        }
        throw new IllegalArgumentException(campo + ": seleccione una opción válida.");
    }

    public List<Map<String, ?>> filasPdf(RequerimientoCompra r,
            List<RequerimientoCompraComparativa> lista) {
        return filasPdf(r, lista, false);
    }

    private List<Map<String, ?>> filasPdf(RequerimientoCompra r, List<RequerimientoCompraComparativa> lista,
            boolean cotizaciones) {
        List<Map<String, ?>> filas = new ArrayList<Map<String, ?>>();
        int adjudicado = r.getIdPrestadorAdjudicadoInt();
        Map<Integer, Integer> cantidadesAdjudicadas = new HashMap<Integer, Integer>();
        boolean adjudicacionConDetalle = false;
        boolean hayComparativa = false;
        boolean faltanOfertas = false;
        for (RequerimientoCompraComparativa c : lista) {
            if (c.getIdComparativa() <= 0) {
                faltanOfertas = true;
                continue;
            }
            if (c.getIncompleto()) faltanOfertas = true;
            hayComparativa = true;
            if (c.getIdPrestador() == adjudicado) {
                adjudicacionConDetalle = c.tieneDetallesRetirados();
                for (RequerimientoCompraComparativaDetalle d : c.getDetalles()) {
                    if (d.getIdDetalle() > 0) {
                        adjudicacionConDetalle = true;
                        cantidadesAdjudicadas.put(Integer.valueOf(d.getIdPrestacion()), d.getCantidad());
                    }
                }
            }
        }
        if (!hayComparativa) {
            throw new SinComparativaGuardadaException("Guarde la comparativa antes de imprimir.");
        }
        if (!cotizaciones && faltanOfertas && (r.isReclamoRP() || WebKeysCompras.esParaAutorizar(r.getEstado())
                || WebKeysCompras.esAutorizado(r.getEstado()) || r.isOrdenCompra())) {
            throw new SinComparativaGuardadaException("Faltan ofertas por transcribir. Se requiere la comparativa archivada del RP.");
        }
        validarPrestaciones(r.getDetalles());
        DecimalFormat moneda = new DecimalFormat("#,##0.00", new DecimalFormatSymbols(new Locale("es", "AR")));
        for (RequerimientoCompraComparativa c : lista) {
            if (!cotizaciones && c.getIdComparativa() == 0) continue;
            Map<Integer, RequerimientoCompraComparativaDetalle> cotizados =
                    new HashMap<Integer, RequerimientoCompraComparativaDetalle>();
            for (RequerimientoCompraComparativaDetalle d : c.getDetalles()) {
                cotizados.put(Integer.valueOf(d.getIdPrestacion()), d);
            }
            for (int i = 0; i < r.getDetalles().size(); i++) {
                RequerimientoCompraDetalle item = r.getDetalles().get(i);
                Integer cantidad = item.getCantidad();
                if (!cotizaciones && adjudicacionConDetalle && !item.sinCantidadAdjudicada()) {
                    cantidad = cantidadesAdjudicadas.containsKey(item.getIdPrestacion())
                            ? cantidadesAdjudicadas.get(item.getIdPrestacion()) : Integer.valueOf(0);
                }
                Map<String, String> fila = filaPdf(c, cotizados.get(item.getIdPrestacion()), item, i, cantidad, adjudicado, moneda);
                if (cotizaciones) {
                    String nombre = texto(c.getPrestador());
                    if (c.getIdPrestador() == adjudicado) nombre += " (Proveedor adjudicado)";
                    if (c.getIdComparativa() <= 0) {
                        nombre += " (Sin transcribir)";
                        String[] sinDatos = {"unitarioVisible", "neto", "iva", "iibb", "total", "pago", "envio", "plazo", "fecha", "validez"};
                        for (String campo : sinDatos) fila.put(campo, "");
                        fila.put("incompleto", "true");
                    } else if (c.getIncompleto()) {
                        nombre += " (Transcripci\u00f3n incompleta)";
                    }
                    fila.put("prestador", nombre);
                }
                filas.add(fila);
            }
        }

        return filas;
    }

    private String condicionPdf(Object valor) {
        return valor == null || texto(valor).trim().length() == 0 ? "No informada" : texto(valor);
    }

    private Map<String, String> filaPdf(RequerimientoCompraComparativa c, RequerimientoCompraComparativaDetalle d,
            RequerimientoCompraDetalle item, int orden, Integer cantidad, int adjudicado, DecimalFormat moneda) {
        Map<String, String> fila = new HashMap<String, String>();
        fila.put("idPrestador", String.valueOf(c.getIdPrestador()));
        fila.put("prestador", texto(c.getPrestador())
                + (c.getIdPrestador() == adjudicado ? " (Adjudicado)" : ""));
        String pago = c.getFormaPago() == null ? "No informada" : texto(c.getFormaPago()) + " días";
        fila.put("condiciones", "Fecha: " + condicionPdf(c.getFechaPresupuesto())
                + "   Pago: " + pago
                + "   Entrega: " + condicionPdf(c.getPlazoEntrega())
                + "   Validez (hs): " + condicionPdf(c.getValidezPresupuesto())
                + "   Envío: " + condicionPdf(c.getEnvio()));
        fila.put("codigo", texto(item.getCodigoItemVisible()));
        fila.put("prestacion", texto(item.getDescripcionItemVisible()));
        fila.put("cantidad", d == null ? "" : texto(d.getCantidad()));
        fila.put("importe", d == null ? "" : texto(d.getImporteUnitario()));
        String unitarioVisible = "";
        if (d != null && d.getImporteUnitario() != null) {
            unitarioVisible = "$ " + moneda.format(d.getImporteUnitario());
            if (d.getCantidad() != null && !d.getCantidad().equals(cantidad)) {
                unitarioVisible = d.getCantidad() + " × " + unitarioVisible;
            }
        } else if (d != null && d.getIdDetalle() > 0 && d.getCantidad() == null) {
            unitarioVisible = "No cotizó";
        }
        fila.put("unitarioVisible", unitarioVisible);
        fila.put("subtotal", d == null ? "" : texto(d.getSubtotal()));
        fila.put("idPrestacion", String.valueOf(item.getIdPrestacionInt()));
        fila.put("ordenItem", String.valueOf(orden));
        fila.put("unidad", texto(cantidad));
        fila.put("adjudicado", String.valueOf(c.getIdPrestador() == adjudicado));
        fila.put("neto", texto(c.getNeto()));
        fila.put("iva", texto(c.getIva()));
        fila.put("iibb", texto(c.getIibb()));
        fila.put("total", texto(c.getTotal()));
        fila.put("incompleto", String.valueOf(c.getIncompleto()));
        fila.put("pago", pago);
        fila.put("envio", condicionPdf(c.getEnvio()));
        fila.put("plazo", condicionPdf(c.getPlazoEntrega()));
        fila.put("fecha", condicionPdf(c.getFechaPresupuesto()));
        fila.put("validez", condicionPdf(c.getValidezPresupuesto()));
        fila.put("totales", "Neto: " + texto(c.getNeto())
                + "   IVA (importe): " + texto(c.getIva())
                + "   IIBB (importe): " + texto(c.getIibb())
                + (c.getIncompleto() ? "   Total parcial: " : "   Total: ") + texto(c.getTotal()));
        return fila;
    }

    public List<Map<String, ?>> filasReportePdf(
            RequerimientoCompra r,
            List<RequerimientoCompraComparativa> lista,
            Map<String, Map<String, ?>> proveedores) {

        return filasReportePdf(r, lista, proveedores, false);
    }

    public List<Map<String, ?>> filasReportePdf(RequerimientoCompra r, List<RequerimientoCompraComparativa> lista,
            Map<String, Map<String, ?>> proveedores, boolean cotizaciones) {
        List<Map<String, ?>> datos = filasPdf(r, lista, cotizaciones);
        TreeMap<Integer, Map<String, ?>> items =
                new TreeMap<Integer, Map<String, ?>>();

        for (Map<String, ?> dato : datos) {
            String prestador = (String) dato.get("idPrestador");
            proveedores.put(prestador, dato);

            if (!"".equals(dato.get("idPrestacion"))) {
                Integer orden =
                        Integer.valueOf((String) dato.get("ordenItem"));

                if (!items.containsKey(orden)) {
                    Map<String, Object> item =
                            new HashMap<String, Object>();

                    item.put("tipo", "detalle");
                    item.put(
                            "etiqueta",
                            dato.get("codigo") + " - " + dato.get("prestacion"));
                    item.put("unidad", dato.get("unidad"));
                    item.put(
                            "proveedores",
                            new HashMap<String, Map<String, ?>>());

                    items.put(orden, item);
                }

                ((Map<String, Map<String, ?>>)
                        items.get(orden).get("proveedores"))
                        .put(prestador, dato);
            }
        }

        List<Map<String, ?>> filas =
                new ArrayList<Map<String, ?>>(items.values());

        String[] campos = {
                "neto",
                "iva",
                "iibb",
                "total",
                "pago",
                "envio",
                "plazo",
                "fecha",
                "validez",
                "dictamen"
        };

        String[] etiquetas = {
                "Subtotal (sin IVA)",
                "IVA",
                "IIBB",
                "Total",
                "Forma de pago",
                "Envío a obra social - Beneficiario - Delegación",
                "Plazo de entrega",
                "Fecha del presupuesto",
                "Validez del presupuesto (hs)",
                "Dictamen de Auditoría Médica/Compras"
        };

        for (int i = 0; i < campos.length; i++) {
            Map<String, Object> fila =
                    new HashMap<String, Object>();

            fila.put(
                    "tipo",
                    i == 9 ? "dictamen"
                            : i == 3 ? "total"
                            : i < 4 ? "resumen"
                            : "condicion");

            fila.put("etiqueta", etiquetas[i]);
            fila.put("unidad", "");

            Map<String, Object> valores =
                    new HashMap<String, Object>();

            for (String prestador : proveedores.keySet()) {
                Map<String, ?> proveedor =
                        proveedores.get(prestador);

                Map<String, Object> valor =
                        new HashMap<String, Object>();

                valor.put(
                        "valor",
                        i == 9 ? "" : proveedor.get(campos[i]));

                valor.put(
                        "incompleto",
                        proveedor.get("incompleto"));

                valores.put(prestador, valor);
            }

            fila.put("proveedores", valores);
            filas.add(fila);
        }

        return filas;
    }
}
