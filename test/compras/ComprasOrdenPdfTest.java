import ar.com.ospim.compras.requerimientos.beans.*;
import ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraOrdenPdfHelper;
import java.math.BigDecimal;
import java.util.Date;
import java.util.ArrayList;
import java.util.List;
import java.io.FileOutputStream;
import java.io.ByteArrayInputStream;
import org.pdfbox.pdmodel.PDDocument;
import org.pdfbox.util.PDFTextStripper;
import com.lowagie.text.pdf.PdfReader;

public class ComprasOrdenPdfTest {
    public static void main(String[] args) throws Exception {
        ComprasOrdenHelperTest.instalarConfiguracionPrueba();
        String[] nombres = new String[] {"sistemas", "medica", "multipagina", "campos-largos",
                "sistemas-opcionales-vacios", "detalle-sin-importe", "ceros-informados", "medica-pesos",
                "medica-opcionales-vacios"};
        for (int caso = 0; caso < nombres.length; caso++) {
            RequerimientoCompraOrden orden = fixture(caso);
            byte[] pdf = new RequerimientoCompraOrdenPdfHelper().generar(orden);
            FileOutputStream out = new FileOutputStream(args[0] + "/" + nombres[caso] + ".pdf");
            try { out.write(pdf); } finally { out.close(); }
            if (pdf.length < 1000 || pdf[0] != '%' || pdf[1] != 'P') throw new Exception("PDF invalido");
            comprobarPesos(pdf);
            comprobarCamposVacios(pdf, caso);
            String emitida = texto(pdf);
            if (emitida.indexOf("Lugar de entrega:") < 0 || emitida.indexOf("Observaciones:") >= 0
                    || emitida.indexOf("FIN_OBSERVACIONES") >= 0) {
                throw new Exception("Datos de entrega u observaciones generales incorrectos.");
            }
            String entregaConfirmada = new java.text.SimpleDateFormat("dd/MM/yyyy")
                    .format(orden.getFechaEstimadaEntrega());
            String numeroOrden = new java.text.DecimalFormat("00000000").format(orden.getIdOrdenCompra());
            if (emitida.indexOf("EMITIDA") < 0 || emitida.indexOf(numeroOrden) < 0
                    || emitida.indexOf(entregaConfirmada) < 0 || emitida.indexOf("PARA AUTORIZAR") >= 0) {
                throw new Exception("La OC emitida debe conservar estado, fecha de emision y entrega confirmada.");
            }
            comprobarFinalesLargos(pdf, caso);
            comprobarIdentidadYFirmas(pdf);
            if (caso == 1) {
                if (!emitida.contains(orden.getLugarEntrega()) || !emitida.contains("compras@example.invalid")
                        || !emitida.contains("pedidos@example.invalid")) {
                    throw new Exception("Falta la direccion o un correo del proveedor en el PDF.");
                }
                if (ocurrencias(emitida, "24/48") != 1 || emitida.indexOf("45 dias") < 0
                        || emitida.indexOf("Envio registrado") < 0 || emitida.indexOf("Plazo registrado") < 0) {
                    throw new Exception("El PDF debe distinguir forma de pago, plazo de entrega e indicaciones.");
                }
                if (ocurrencias(emitida, "OC-DESCRIPCION-EDITADA") != 1
                        || ocurrencias(emitida, "OC-NOTA-TECNICA") != 1) {
                    throw new Exception("La descripcion editada y la nota tecnica deben figurar una sola vez en el PDF.");
                }
                String afiliado = texto(pdf);
                String[] datos = { "DOMICILIO_AFILIADO", "PROVINCIA_AFILIADO", "TELEFONO_AFILIADO", "CELULAR_AFILIADO", "EMAIL_AFILIADO@example.invalid", "Plan de prueba", "Documento de prueba", "Localidad de prueba", "1234" };
                for (int i = 0; i < datos.length; i++) if (afiliado.indexOf(datos[i]) < 0) {
                    throw new Exception("El PDF recorto un dato de afiliado: " + datos[i]);
                }
                System.out.println("AFILIADO_PDF_DATOS_CRUZADOS_COMPLETOS");
            }
            PdfReader reader = new PdfReader(pdf);
            int paginas;
            try { paginas = reader.getNumberOfPages(); } finally { reader.close(); }
            comprobarPaginado(pdf, paginas);
            if (caso != 2 && caso != 3 && paginas != 1) throw new Exception("Formato normal no ocupa una pagina");
            if ((caso == 2 || caso == 3) && paginas <= 1) throw new Exception("Falta paginacion de campos o detalles largos");
            System.out.println("PDF_OK caso=" + caso + " bytes=" + pdf.length + " paginas=" + paginas);
        }
        probarAutorizacion(args[0]);
        RequerimientoCompraOrden monedaVacia = fixture(4);
        monedaVacia.setMoneda("  ");
        if (!"ARS".equals(monedaVacia.getMoneda())) throw new Exception("La moneda legacy vacia debe usar pesos.");
        if (new RequerimientoCompraOrdenPdfHelper().generar(monedaVacia).length < 1000) {
            throw new Exception("No genero la orden en pesos con moneda legacy vacia.");
        }
        System.out.println("MONEDA_LEGACY_VACIA_USA_PESOS");
        RequerimientoCompraOrden impuestosOpcionales = fixture(0);
        impuestosOpcionales.setIva(null); impuestosOpcionales.setIibb(null);
        if (impuestosOpcionales.getIva().signum() != 0 || impuestosOpcionales.getIibb().signum() != 0
                || impuestosOpcionales.getTotal().compareTo(new BigDecimal("7407.36")) != 0) {
            throw new Exception("Los impuestos ausentes deben usar cero y conservar el total conocido.");
        }
        String textoImpuestos = texto(new RequerimientoCompraOrdenPdfHelper().generar(impuestosOpcionales));
        int inicioFinanzas = textoImpuestos.lastIndexOf("IVA");
        String finanzas = textoImpuestos.substring(inicioFinanzas,
                Math.min(textoImpuestos.length(), inicioFinanzas + 140));
        if (textoImpuestos.indexOf("No informado") >= 0 || textoImpuestos.indexOf("IVA: 0,00") < 0
                || textoImpuestos.indexOf("IIBB: 0,00") < 0
                || textoImpuestos.indexOf("TOTAL GENERAL (ARS): $ 7.407,36") < 0) {
            throw new Exception("El PDF no muestra impuestos cero y total conocido: " + finanzas);
        }
        System.out.println("IMPUESTOS_OPCIONALES_CERO_TOTAL_CONOCIDO " + finanzas);
        RequerimientoCompraOrden faltante = fixture(0);
        faltante.getDetalles().get(0).setPrecioUnitarioEstimado(null);
        faltante.getDetalles().get(0).setPrecioTotalEstimado(null);
        rechazar(faltante, "SISTEMAS_SIN_PRECIO");
        faltante.getRequerimiento().setSectorDescripcion("RRHH");
        rechazar(faltante, "RRHH_SIN_PRECIO");
        RequerimientoCompraOrden invalida = fixture(0);
        invalida.setDetalles(new ArrayList<RequerimientoCompraDetalle>());
        try { new RequerimientoCompraOrdenPdfHelper().generar(invalida); throw new Exception("Acepto detalle vacio"); }
        catch (IllegalArgumentException expected) { System.out.println("DETALLES_VACIOS_RECHAZADOS"); }
        invalida = fixture(0);
        try { invalida.setMoneda("EUR"); throw new Exception("Acepto moneda distinta de pesos"); }
        catch (IllegalArgumentException expected) { System.out.println("MONEDA_AJENA_RECHAZADA"); }
        invalida = fixture(0); invalida.setIva(new BigDecimal("-1"));
        rechazar(invalida, "IMPUESTO_NEGATIVO");
        invalida = fixture(0); invalida.getDetalles().get(0).setPrecioUnitarioEstimado(new BigDecimal("-1"));
        rechazar(invalida, "PRECIO_NEGATIVO");
        invalida = fixture(0); invalida.getDetalles().get(0).setPrecioTotalEstimado(new BigDecimal("-1"));
        rechazar(invalida, "TOTAL_DETALLE_NEGATIVO");
        invalida = fixture(0); invalida.getDetalles().get(0).setPrecioTotalEstimado(BigDecimal.ONE);
        rechazar(invalida, "TOTAL_DETALLE_INCONSISTENTE");
        invalida = fixture(0); invalida.getDetalles().get(0).setPrecioUnitarioEstimado(null);
        invalida.getDetalles().get(0).setPrecioTotalEstimado(BigDecimal.ONE);
        rechazar(invalida, "PAR_FINANCIERO_INCOMPLETO");
        invalida = fixture(0); invalida.setIdOrdenCompra(0);
        try { new RequerimientoCompraOrdenPdfHelper().generar(invalida); throw new Exception("Acepto borrador"); }
        catch (IllegalArgumentException expected) { System.out.println("BORRADOR_RECHAZADO"); }
    }
    private static void probarAutorizacion(String destino) throws Exception {
        String[] nombres = { "autorizar-medica", "autorizar-multipagina", "autorizar-campos-largos" };
        RequerimientoCompraOrdenPdfHelper helper = new RequerimientoCompraOrdenPdfHelper();
        for (int i = 0; i < nombres.length; i++) {
            RequerimientoCompraOrden orden = previa(i + 1);
            byte[] pdf = helper.generarParaAutorizacion(orden);
            FileOutputStream out = new FileOutputStream(destino + "/" + nombres[i] + ".pdf");
            try { out.write(pdf); } finally { out.close(); }
            String contenido = texto(pdf);
            String[] esperados = { "ORDEN DE COMPRA", "PARA AUTORIZAR - SIN EMITIR",
                    "PENDIENTE DE EMISION", "Fecha del documento:", "Pendiente de confirmacion",
                    "PROVEEDOR", "INSTRUCCIONES", "1234" };
            for (int j = 0; j < esperados.length; j++) {
                if (contenido.toUpperCase(new java.util.Locale("es", "AR")).indexOf(
                        esperados[j].toUpperCase(new java.util.Locale("es", "AR"))) < 0) {
                    throw new Exception("Falta dato en OC previa: " + esperados[j]);
                }
            }
            if (contenido.toUpperCase(new java.util.Locale("es", "AR")).indexOf("FECHA DE EMISI") >= 0
                    || contenido.indexOf("00000000") >= 0 || contenido.indexOf("OC N\u00b0 0") >= 0) {
                throw new Exception("La previa no puede presentarse como una OC emitida o numerada.");
            }
            if (orden.getIdOrdenCompra() != 0 || orden.getFechaEstimadaEntrega() != null
                    || orden.getRequerimiento().getEstado() != 46) {
                throw new Exception("La generacion del PDF altero el estado de la orden previa.");
            }
            comprobarPesos(pdf);
            comprobarFinalesLargos(pdf, i + 1);
            comprobarIdentidadYFirmas(pdf);
            PdfReader reader = new PdfReader(pdf);
            int paginas;
            try { paginas = reader.getNumberOfPages(); } finally { reader.close(); }
            comprobarPaginado(pdf, paginas);
            if (i == 0 && paginas != 1) throw new Exception("La previa normal no ocupa una pagina.");
            if (i > 0 && paginas <= 1) throw new Exception("La previa extensa debe paginar.");
            System.out.println("PREVIA_PDF_OK caso=" + i + " bytes=" + pdf.length + " paginas=" + paginas);
        }
        RequerimientoCompraOrden invalida = previa(1);
        invalida.setIdOrdenCompra(101); rechazarPrevia(invalida, "NUMERO_DEFINITIVO");
        invalida = previa(1); invalida.setIdOrdenCompra(-1); rechazarPrevia(invalida, "NUMERO_NEGATIVO");
        invalida = previa(1); invalida.getRequerimiento().setBajaFecha(new Date());
        rechazarPrevia(invalida, "REQUERIMIENTO_INACTIVO");
        invalida = previa(1); invalida.getRequerimiento().setEstado(47);
        rechazarPrevia(invalida, "ESTADO_AUTORIZADO");
        invalida = previa(1); invalida.getRequerimiento().setId(Integer.valueOf(124));
        rechazarPrevia(invalida, "REQUERIMIENTO_AJENO");
        invalida = previa(1); invalida.getDetalles().get(0).setPrecioUnitarioEstimado(null);
        invalida.getDetalles().get(0).setPrecioTotalEstimado(null);
        rechazarPrevia(invalida, "PRECIO_AUSENTE");
        invalida = previa(1); invalida.getDetalles().get(0).setPrecioTotalEstimado(BigDecimal.ONE);
        rechazarPrevia(invalida, "TOTAL_DETALLE_INCONSISTENTE");
        RequerimientoCompraOrden totalInvalido = new RequerimientoCompraOrden() {
            public BigDecimal getTotal() { return BigDecimal.ONE; }
        };
        RequerimientoCompraOrden datos = previa(1);
        totalInvalido.setIdRequerimientoCompra(datos.getIdRequerimientoCompra());
        totalInvalido.setRequerimiento(datos.getRequerimiento());
        totalInvalido.setFechaEmision(datos.getFechaEmision());
        totalInvalido.setDetalles(datos.getDetalles());
        rechazarPrevia(totalInvalido, "TOTAL_ORDEN_INCONSISTENTE");
        invalida = previa(1); invalida.setFechaEmision(null); rechazarPrevia(invalida, "FECHA_DOCUMENTO_AUSENTE");
        invalida = previa(1); invalida.setRequerimiento(null); rechazarPrevia(invalida, "REQUERIMIENTO_AUSENTE");
        rechazarPrevia(null, "ORDEN_AUSENTE");
    }
    private static RequerimientoCompraOrden previa(int caso) {
        RequerimientoCompraOrden orden = fixture(caso);
        orden.setIdOrdenCompra(0);
        orden.getRequerimiento().setEstado(46);
        orden.setFechaEstimadaEntrega(null);
        return orden;
    }
    private static void rechazarPrevia(RequerimientoCompraOrden orden, String caso) throws Exception {
        try {
            new RequerimientoCompraOrdenPdfHelper().generarParaAutorizacion(orden);
            throw new Exception("Acepto previa invalida: " + caso);
        } catch (IllegalArgumentException esperado) {
            System.out.println("PREVIA_" + caso + "_RECHAZADA");
        }
    }
    private static void comprobarFinalesLargos(byte[] pdf, int caso) throws Exception {
        if (caso != 3) return;
        String contenido = texto(pdf);
        String[] finales = { "FIN_PROVEEDOR", "FIN_DOMICILIO", "FIN_CONTACTO", "FIN_EMAIL",
                "FIN_CONDICION", "FIN_PAGO", "FIN_SOLICITANTE", "FIN_ENTREGA", "FIN_DIRECCION" };
        for (int i = 0; i < finales.length; i++) {
            if (contenido.indexOf(finales[i]) < 0) throw new Exception("Texto largo recortado: " + finales[i]);
        }
    }
    private static void comprobarIdentidadYFirmas(byte[] pdf) throws Exception {
        String contenido = texto(pdf).toUpperCase(new java.util.Locale("es", "AR"));
        String[] datos = { "OSPIM", "30-62913856-7", "SOLICITANTE", "AUDITOR", "FIRMA AUTORIZADA", "CORREO ELECTR\u00d3NICO", "CONTACTO EMISOR" };
        for (int i = 0; i < datos.length; i++) {
            if (contenido.indexOf(datos[i]) < 0) throw new Exception("Falta identidad o firma en PDF: " + datos[i]);
        }
    }
    private static void comprobarPaginado(byte[] pdf, int paginas) throws Exception {
        PDDocument documento = PDDocument.load(new ByteArrayInputStream(pdf));
        try {
            for (int pagina = 1; pagina <= paginas; pagina++) {
                PDFTextStripper lector = new PDFTextStripper();
                lector.setStartPage(pagina);
                lector.setEndPage(pagina);
                String contenido = lector.getText(documento).replaceAll("\\s+", " ");
                if (contenido.toUpperCase(new java.util.Locale("es", "AR")).indexOf(
                        "P\u00c1GINA " + pagina + " DE " + paginas) < 0) {
                    throw new Exception("Falta numeracion completa en pagina " + pagina + " de " + paginas);
                }
            }
        } finally { documento.close(); }
    }
    private static String texto(byte[] pdf) throws Exception {
        PDDocument documento = PDDocument.load(new ByteArrayInputStream(pdf));
        try { return new PDFTextStripper().getText(documento).replaceAll("\\s+", " "); }
        finally { documento.close(); }
    }
    private static void comprobarPesos(byte[] pdf) throws Exception {
        String contenido = texto(pdf);
        if (contenido.indexOf("Pesos (ARS)") < 0 || contenido.indexOf("USD") >= 0) {
            throw new Exception("El PDF debe mostrar siempre importes en Pesos (ARS).");
        }
    }
    private static void comprobarCamposVacios(byte[] pdf, int caso) throws Exception {
        String contenido = texto(pdf);
        if (contenido.indexOf("No informado") >= 0 || contenido.indexOf("No informada") >= 0) {
            throw new Exception("Los campos sin datos deben quedar vacios en el PDF: caso " + caso);
        }
        if (caso == 4 || caso == 8) {
            String[] etiquetas = { "DOMICILIO", "CONTACTO", "CORREO",
                    "FORMA DE PAGO", "PLAZO DE ENTREGA", "INSTRUCCIONES" };
            for (int i = 0; i < etiquetas.length; i++) {
                if (contenido.toUpperCase(new java.util.Locale("es", "AR")).indexOf(etiquetas[i]) < 0) {
                    throw new Exception("Falta la etiqueta del campo vacio: " + etiquetas[i]);
                }
            }
            if (ocurrencias(contenido, "0,00") < 2) {
                throw new Exception("IVA e IIBB sin informar deben conservar el cero.");
            }
        }
        if (caso == 5 && contenido.indexOf("0,00") >= 0) {
            throw new Exception("Un importe desconocido debe quedar vacio y no convertirse en cero.");
        }
        if (caso == 6 && ocurrencias(contenido, "0,00") < 10) {
            throw new Exception("Los precios, subtotales, impuestos y total cero deben conservarse.");
        }
        if (caso == 8) {
            String[] etiquetas = { "AFILIADO", "PLAN / COBERTURA", "TEL", "DOMICILIO", "PROVINCIA / EMAIL" };
            for (int i = 0; i < etiquetas.length; i++) {
                if (contenido.toUpperCase(new java.util.Locale("es", "AR")).indexOf(etiquetas[i]) < 0) {
                    throw new Exception("Falta la etiqueta del dato medico vacio: " + etiquetas[i]);
                }
            }
            if (contenido.indexOf("Reclamo prestacional: 0") >= 0) {
                throw new Exception("El reclamo ausente debe quedar vacio y no mostrar cero.");
            }
        }
    }
    private static int ocurrencias(String texto, String valor) {
        int cantidad = 0;
        int posicion = 0;
        while ((posicion = texto.indexOf(valor, posicion)) >= 0) {
            cantidad++;
            posicion += valor.length();
        }
        return cantidad;
    }
    private static void rechazar(RequerimientoCompraOrden orden, String nombre) throws Exception {
        try { new RequerimientoCompraOrdenPdfHelper().generar(orden); throw new Exception("Acepto " + nombre); }
        catch (IllegalArgumentException expected) { System.out.println(nombre + "_RECHAZADO"); }
    }
    private static RequerimientoCompraOrden fixture(int caso) {
        RequerimientoCompra r = new RequerimientoCompra();
        r.setId(Integer.valueOf(123)); r.setEstado(5);
        r.setSectorDescripcion(caso == 0 || caso == 4 || caso == 6 ? "SISTEMAS" : "PRESTACIONES MEDICAS");
        r.setRequiereAfiliado(caso != 0 && caso != 4 && caso != 6); r.setAfiliadoNombre("AFILIADO"); r.setAfiliadoApellido("DE PRUEBA");
        r.setAfiliadoDocumento("Documento de prueba"); r.setAfiliadoLocalidad("Localidad de prueba");
        r.setAfiliadoIdOspim(Integer.valueOf(1234));
        r.setAfiliadoDireccion("DOMICILIO_AFILIADO 123 Piso 2 Dto A");
        r.setAfiliadoProvincia("PROVINCIA_AFILIADO"); r.setAfiliadoTelefono("TELEFONO_AFILIADO");
        r.setAfiliadoCelular("CELULAR_AFILIADO"); r.setAfiliadoEmail("EMAIL_AFILIADO@example.invalid");
        RequerimientoCompraOrden o = new RequerimientoCompraOrden();
        o.setIdOrdenCompra(100 + caso); o.setIdRequerimientoCompra(123); o.setFechaEmision(new Date(1792713600000L));
        o.setRequerimiento(r); o.setMoneda("ARS");
        o.setFechaEstimadaEntrega(new Date(1793318400000L));
        o.setProveedor("PROVEEDOR DE PRUEBA"); o.setProveedorCuit("CUIT de prueba");
        o.setProveedorDomicilio("Domicilio de prueba"); o.setProveedorContacto("Contacto de prueba");
        o.setProveedorEmail("compras@example.invalid"); o.setProveedorTelefono("Telefono de prueba");
        o.setCondicion("Condicion registrada"); o.setFormaPago("Forma de pago registrada"); o.setPlazoPago("Plazo registrado");
        o.setEntrega("Entrega registrada en el requerimiento"); o.setSolicitante("Sector solicitante");
        if (caso == 1) {
            o.setLugarEntrega("Av. de Prueba 123, planta baja");
            o.setProveedorEmail("compras@example.invalid;pedidos@example.invalid");
            o.setFormaPago("45 dias");
            o.setPlazoEntregaComparativa("24/48");
            o.setEntrega("24/48 - Envio registrado");
        }
        o.setConfeccionadoPor("Usuario de prueba"); o.setTelefonoCompras("Telefono interno de prueba");
        o.setPlan("Plan de prueba"); o.setIdReclamoPrestacional(456);
        o.setFechaOrdenMedica(new Date(1792713600000L)); o.setFechaRecepcion(new Date(1792713600000L));
        o.setObservaciones("Datos de ejemplo exclusivamente para verificar el formato. Sin valor de orden de compra.");
        o.setIva(new BigDecimal("123.45")); o.setIibb(new BigDecimal("12.34"));
        List<RequerimientoCompraDetalle> detalles = new ArrayList<RequerimientoCompraDetalle>();
        for (int i = 0; i < (caso == 2 ? 60 : 3); i++) {
            RequerimientoCompraDetalle d = new RequerimientoCompraDetalle();
            d.setCantidad(Integer.valueOf(i + 1)); d.setPrecioUnitarioEstimado(new BigDecimal("1234.56"));
            d.setDescripcionItem(caso == 0 || caso == 4 || caso == 6 ? "Equipo y servicios de prueba" : "Prestacion medica de prueba con descripcion extensa para verificar la lectura completa y el crecimiento de la fila de detalle.");
            d.setObservaciones(caso == 2 ? "Observacion extensa para asegurar que el texto continua dentro de la columna, mantiene los valores unitarios y no pierde la separacion visual entre renglones." : "Observacion de prueba");
            if (caso == 1 && i == 0) {
                d.setTipoItem("NOMENCLADOR");
                d.setDescripcionItem("OC-DESCRIPCION-EDITADA");
                d.setDescripcionNomenclador("OC-DESCRIPCION-EDITADA");
                d.setObservaciones("OC-NOTA-TECNICA");
            }
            detalles.add(d);
        }
        if (caso == 3) {
            String largo = "";
            for (int j = 0; j < 12; j++) largo += "Dato extenso de prueba ";
            o.setProveedor(largo + "FIN_PROVEEDOR"); o.setProveedorDomicilio(largo + "FIN_DOMICILIO");
            o.setProveedorContacto(largo + "FIN_CONTACTO"); o.setProveedorEmail(largo + "FIN_EMAIL");
            o.setCondicion(largo + "FIN_CONDICION"); o.setFormaPago(largo + "FIN_PAGO");
            o.setSolicitante(largo + "FIN_SOLICITANTE");
            o.setLugarEntrega("Deposito - entrada por calle de prueba 321 FIN_DIRECCION");
            o.setEntrega(largo + "FIN_ENTREGA"); o.setObservaciones(largo + largo + "FIN_OBSERVACIONES");
        }
        if (caso == 4) {
            o.setMoneda(null); o.setIva(null); o.setIibb(null);
            o.setCondicion(null); o.setFormaPago(null); o.setPlazoPago(null); o.setEntrega(null);
            o.setProveedorDomicilio(null); o.setProveedorContacto(null); o.setProveedorEmail(null);
            o.setProveedorTelefono(null); o.setObservaciones(null); o.setTelefonoCompras(null);
        } else if (caso == 5) {
            detalles.get(1).setPrecioUnitarioEstimado(null);
            detalles.get(1).setPrecioTotalEstimado(null);
        } else if (caso == 6) {
            o.setIva(BigDecimal.ZERO); o.setIibb(BigDecimal.ZERO);
            for (RequerimientoCompraDetalle d : detalles) d.setPrecioUnitarioEstimado(BigDecimal.ZERO);
        } else if (caso == 7) {
            o.setMoneda(null);
        } else if (caso == 8) {
            o.setPlan(null); o.setIdReclamoPrestacional(0);
            o.setFechaOrdenMedica(null); o.setFechaRecepcion(null);
            o.setCondicion("  "); o.setFormaPago(null); o.setPlazoPago(null); o.setEntrega(null);
            o.setProveedorDomicilio(null); o.setProveedorContacto(null); o.setProveedorEmail(null);
            o.setProveedorTelefono(null); o.setObservaciones(null); o.setTelefonoCompras(null);
            o.setIva(null); o.setIibb(null);
            r.setAfiliadoNombre(null); r.setAfiliadoApellido(null); r.setAfiliadoDocumento(null);
            r.setAfiliadoIdOspim((Integer) null); r.setAfiliadoDireccion(null);
            r.setAfiliadoLocalidad(null); r.setAfiliadoProvincia(null); r.setAfiliadoTelefono(null);
            r.setAfiliadoCelular(null); r.setAfiliadoEmail(null);
        }
        o.setDetalles(detalles);
        if (caso == 5 && o.getTotal() != null) {
            throw new IllegalStateException("El total desconocido no debe sumar solo los importes presentes.");
        }
        if (caso == 6 && (o.getTotal() == null || o.getTotal().signum() != 0)) {
            throw new IllegalStateException("El cero informado debe conservarse.");
        }
        return o;
    }
}
