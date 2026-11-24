<%-- Detalle compartido por la pagina de OC y la consulta exclusiva de facturacion. --%>
<% if (!ordenNueva && !ordenSeguimiento.isConsultaContableDisponible()) { %>
<div>No se pudo completar la consulta de Liquidaciones para esta orden.</div>
<% } %>
<%
Boolean rpCerradoAutorizado = ordenSeguimiento.getRpCerradoAutorizado();
SimpleDateFormat formatoFechaContable = new SimpleDateFormat("dd/MM/yyyy");
%>
<table class="lfr-table compras-orden-contable">
<tr><th>&iquest;Ingres&oacute; factura?</th><td><% if (ordenNueva) { %>Se consulta al emitir la orden<% }
else if (rpCerradoAutorizado == null) { %>Sin confirmar<% }
else if (rpCerradoAutorizado.booleanValue()) { %>S&iacute;<% } else { %>No<% } %></td></tr>
</table>
<%
java.util.List<RequerimientoCompraOrdenSeguimiento.ComprobanteOrden> documentosOrden =
        ordenSeguimiento.getComprobantes();
String facturaAnterior = null;
java.util.Date[] fechasAnteriores = null;
int gruposContables = Math.max(1, documentosOrden.size());
for (int indice = 0; indice < gruposContables; indice++) {
    RequerimientoCompraOrdenSeguimiento.ComprobanteOrden doc = documentosOrden.isEmpty() ? null : documentosOrden.get(indice);
    String factura = doc == null ? null : doc.getFactura();
    java.util.Date[] fechasFactura = doc == null ? new java.util.Date[0] : doc.getFechasFactura();
    boolean mostrarFactura = factura == null || !factura.equals(facturaAnterior)
            || !java.util.Arrays.equals(fechasFactura, fechasAnteriores);
    facturaAnterior = factura;
    fechasAnteriores = fechasFactura;
%>
<table class="lfr-table compras-orden-contable">
<% if (mostrarFactura) { %>
<tr><th>N&deg; Factura</th><td><%= factura == null ? "Sin informar" : ordenCompraTexto(factura) %></td></tr>
<tr><th>Fecha factura (dd/mm/aaaa)</th><td>
<% if (fechasFactura.length == 0) { %>Sin informar<% }
else {
    for (int iFecha = 0; iFecha < fechasFactura.length; iFecha++) {
        if (iFecha > 0) out.print(", ");
        out.print(formatoFechaContable.format(fechasFactura[iFecha]));
    }
    if (fechasFactura.length > 1) { %><div>Fechas distintas en las prestaciones del RP</div><% }
} %></td></tr>
<% } %>
<tr><th>Estado liquidaci&oacute;n</th><td>
<% if (doc != null && doc.getIdLiquidacion() > 0) {
    switch (doc.getEstadoLiquidacion()) {
    case WebKeysLiquidaciones.LIQUIDACION_ESTADO_CARGADO: %>Cargada<% break;
    case WebKeysLiquidaciones.LIQUIDACION_ESTADO_CERRADO: %>Cerrada<% break;
    case WebKeysLiquidaciones.LIQUIDACION_ESTADO_LIQUIDADO: %>Liquidada<% break;
    case WebKeysLiquidaciones.LIQUIDACION_ESTADO_CIERRE_PERIODO_CONTABLE: %>Per&iacute;odo contable cerrado<% break;
    default: %>Sin informar<%
    }
} else { %>Sin informar<% } %></td></tr>
<tr><th>Auditada</th><td>Sin informar</td></tr>
<tr><th>ID Liquidaci&oacute;n</th><td><%= doc != null && doc.getIdLiquidacion() > 0 ? String.valueOf(doc.getIdLiquidacion()) : "Sin informar" %></td></tr>
<tr><th>Estado de pago</th><td><% if (doc != null && doc.getImportePagado() != null) { %>
Importe pagado seg&uacute;n Consulta Gral: $ <%= ordenCompraImporte(doc.getImportePagado()) %><% if (doc.getImporteComprobante() != null) { %> de $ <%= ordenCompraImporte(doc.getImporteComprobante()) %><% } %>
<% } else { %>Sin informar<% } %></td></tr>
<% if (doc != null && doc.getFechaTransferencia() != null) { %>
<tr><th>Transferencia</th><td><%= formatoFechaContable.format(doc.getFechaTransferencia()) %></td></tr>
<% } %>
<tr><th>ID Orden de Pago</th><td><%= doc != null && doc.getIdOrdenPago() > 0 ? String.valueOf(doc.getIdOrdenPago()) : "Sin informar" %></td></tr>
<% if (doc != null) { %>
<tr><th>Origen</th><td><%= ordenCompraTexto(doc.getOrigen()) %></td></tr>
<% } %></table>
<% } %>
