import ar.com.ospim.compras.WebKeysCompras;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompra;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraDetalle;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativa;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraComparativaDetalle;
import ar.com.ospim.compras.requerimientos.helper.RequerimientoCompraComparativaHelper;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraReclamoPrestacional;
import ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPresupuesto;
import ar.com.ospim.compras.requerimientos.service.BusquedaRequerimientoCompraServiceUtil;
import com.liferay.documentlibrary.service.DLLocalService;
import com.liferay.documentlibrary.service.DLLocalServiceUtil;
import com.liferay.portlet.documentlibrary.model.DLFileEntry;
import com.liferay.portlet.documentlibrary.service.DLFileEntryLocalService;
import com.liferay.portlet.documentlibrary.service.DLFileEntryLocalServiceUtil;
import ar.com.ospim.compras.requerimientos.helper.CotizacionPrestadorMailHelper;
import ar.com.ospim.compras.requerimientos.helper.CotizacionPrestadorMailHelper.AdjuntoOrdenMedica;
import ar.com.ospim.compras.requerimientos.helper.NotificarAutorizacionCompraHelper;
import ar.com.ospim.compras.requerimientos.documentos.DocumentoLibraryComprasHelper;
import com.liferay.portal.model.User;
import com.liferay.portal.kernel.util.PortalClassLoaderUtil;
import com.liferay.portal.security.permission.PermissionChecker;
import com.liferay.portal.theme.ThemeDisplay;
import com.lowagie.text.Document;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.io.InputStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.LogRecord;
import javax.imageio.ImageIO;
import javax.mail.BodyPart;
import javax.mail.Multipart;
import javax.mail.internet.MimeUtility;

/** Reglas productivas con fronteras simuladas; se prepara en origen y se envia tras confirmar estado y reserva. */
public class ComprasAutorizacionEmailTest {
    private static int checks;
    private static final int ID = 1376;
    private static final String DESTINO = "COMPRAS_EMAIL_AUTORIZACION";
    private static final String QA = "REQUERIMIENTO_EMAIL_QA";
    private static final String REDIRECCION = "REQUERIMIENTO_REDIRECCION_QA_HABILITADA";
    private static final String LOG_SMTP_INCIERTO = "Correo de autorizacion. id=" + ID + ". No se pudo confirmar el resultado SMTP del aviso.";
    private static final CapturaLog LOGS = new CapturaLog();
    private static Fixture activo;

    public static void main(String[] args) throws Exception {
        Logger logger = Logger.getLogger(NotificarAutorizacionCompraHelper.class.getName());
        Level nivelAnterior = logger.getLevel();
        boolean propagar = logger.getUseParentHandlers();
        logger.setLevel(Level.ALL);
        logger.setUseParentHandlers(false);
        logger.addHandler(LOGS);
        Fronteras fronteras = new Fronteras();
        try {
            probarSeparadoresFinales();
            probarMime();
            probarOrdenMedicaCifrada();
            probarOrdenMedicaJpegConSef();
            probarClaveVacia();
            probarEnvio();
            probarConfiguracion();
            probarDestinatariosPorSector();
            probarLimite();
            probarContexto();
            probarRelacion();
            probarFallos();
            probarPresupuestos();
            probarFaltantesDeOtrosOferentes();
            probarPresupuestoVersionAdjudicada();
            probarPedidoExterno();
            probarEstadoCopiaActual();
            probarRecuperacion();
            probarOriginalesRecuperacion();
            probarRevisionOriginales();
            probarDatosVigentes();
            probarPrestacionNoCotizadaEnCero();
            probarAdjuntosReconstruibles();
            probarSnapshotConcurrente();
            probarTransaccionReservaJdbc();
            probarResultadosSmtp();
            probarPedidoHistoricoYAusencias();
            System.out.println("COMPRAS_AUTORIZACION_EMAIL_OK checks=" + checks);
        } finally {
            fronteras.close();
            logger.removeHandler(LOGS);
            logger.setLevel(nivelAnterior);
            logger.setUseParentHandlers(propagar);
        }
    }

    private static void probarSeparadoresFinales() throws Exception {
        String[] valores = {"autorizacion@example.invalid;", "autorizacion@example.invalid;; ",
            "; autorizacion@example.invalid ;; suplente@example.invalid; ",
            "autorizacion@example.invalid;AUTORIZACION@example.invalid;"};
        for (int qa = 0; qa < 2; qa++) {
            for (int i = 0; i < valores.length; i++) {
                Fixture f = new Fixture();
                f.configuracion.put(REDIRECCION, qa == 1 ? "true" : "false");
                f.configuracion.put(qa == 1 ? QA : DESTINO, valores[i]);
                LOGS.registros.clear();
                f.enviarAAutorizar(ID, "usuario-prueba", contexto());
                verificar(f.envios == 1 && f.estadoPersistido == 6 && LOGS.registros.isEmpty(),
                        "Tolera separadores vacios sin perder el envio: QA=" + qa + " caso=" + i);
                verificar(f.destinos.length == (i == 2 ? 2 : 1), "Conserva destinatarios validos sin duplicar ni agregar vacios.");
            }
        }
        aprobado("SEPARADOR_FINAL_Y_VACIOS_TOLERADOS_EN_DESTINO_Y_QA");
    }

    private static void probarMime() throws Exception {
        Fixture f = new Fixture();
        f.enviarAAutorizar(ID, "usuario-prueba", contexto());
        Multipart mime = new Correo().multipart(f.cuerpo, f.pedidoEnviado, f.adjuntosEnviados);
        verificar(mime.getCount() == 9, "MIME: texto y ocho adjuntos con dos presupuestos, sin Orden de Compra.");
        verificar(mime.getBodyPart(0).getContent().equals(f.cuerpo), "Conserva el cuerpo acentuado del correo.");
        comprobarParte(mime.getBodyPart(1), f.pedido);
        for (int i = 0; i < f.adjuntos.size(); i++) comprobarParte(mime.getBodyPart(i + 2), f.adjuntos.get(i));
        verificar(f.documentos.get(Long.valueOf(701)).leido && f.documentos.get(Long.valueOf(702)).leido,
                "Recupera los bytes reales de ambas cotizaciones por la frontera DL simulada.");
        comprobarParte(mime.getBodyPart(7), f.documentos.get(Long.valueOf(701)).adjuntoEsperado());
        comprobarParte(mime.getBodyPart(8), f.documentos.get(Long.valueOf(702)).adjuntoEsperado());
        aprobado("MIME_REAL_OCHO_ADJUNTOS_SIN_OC_CONSERVA_PRESUPUESTOS_NOMBRES_FORMATOS_Y_BYTES");
    }

    private static void probarOrdenMedicaCifrada() throws Exception {
        for (int modo = 0; modo < 2; modo++) {
            for (int caso = 0; caso < 3; caso++) {
                Fixture f = new Fixture();
                f.prepararAdjuntosProductivos();
                DocumentoSimulado orden = f.documentos.get(Long.valueOf(802));
                byte[] original = pdf("Orden de prueba", caso == 1 ? "lectura" : "");
                orden.contenido = caso == 2 ? Arrays.copyOf(original, original.length / 2)
                        : (byte[]) original.clone();
                if (modo == 1) {
                    f.requerimiento.setEstado(6); f.estadoPersistido = 6;
                    f.reintentarNotificacion(ID, "usuario-prueba", contexto());
                } else if (caso == 2) {
                    rechazoPreparacion(f, contexto(), null);
                } else {
                    f.enviarAAutorizar(ID, "usuario-prueba", contexto());
                }
                if (caso < 2) {
                    verificar(f.envios == 1 && f.reservas == 1 && f.cambios == (modo == 0 ? 1 : 0),
                            "Orden AES completa con o sin clave de apertura en envio inicial y recuperacion.");
                    Multipart mime = new Correo().multipart(f.cuerpo, f.pedidoEnviado, f.adjuntosEnviados);
                    comprobarParte(mime.getBodyPart(4),
                            new AdjuntoOrdenMedica(original, orden.nombreOriginal, "application/pdf"));
                } else {
                    verificar(f.envios == 0 && f.reservas == 0 && f.cambios == 0,
                            "Una orden AES truncada impide reservar y enviar el aviso.");
                }
            }
        }
        aprobado("ORDEN_AES_CON_O_SIN_CLAVE_CONSERVA_BYTES_MIME_Y_RECHAZA_TRUNCADO");
    }

    private static void probarOrdenMedicaJpegConSef() throws Exception {
        byte[] original = ComprasImagenSefFixture.agregarSef(ComprasImagenSefFixture.jpeg());
        for (int intento = 0; intento < 2; intento++) {
            Fixture f = new Fixture();
            f.prepararAdjuntosProductivos();
            RequerimientoCompraPresupuesto registro = f.ordenesDocumentos.get(0);
            registro.setNombreOriginal("orden_escaneada.jpg");
            registro.setNombrePersistido("orden-802.jpg");
            DocumentoSimulado orden = new DocumentoSimulado(registro, (byte[]) original.clone());
            orden.titulo = WebKeysCompras.TITULO_ORDEN_MEDICA + " " + ID + " original";
            f.documentos.put(Long.valueOf(orden.id), orden);
            if (intento == 0) {
                f.enviarAAutorizar(ID, "usuario-prueba", contexto());
            } else {
                f.requerimiento.setEstado(6);
                f.estadoPersistido = 6;
                f.reintentarNotificacion(ID, "usuario-prueba", contexto());
            }
            verificar(f.envios == 1 && f.reservas == 1 && f.cambios == (intento == 0 ? 1 : 0),
                    "El aviso con JPEG y SEF reserva y envia una vez en el envio inicial y en la recuperacion.");
            verificar(Arrays.equals(original, orden.contenido), "La orden escaneada en DL conserva los metadatos.");
            Multipart mime = new Correo().multipart(f.cuerpo, f.pedidoEnviado, f.adjuntosEnviados);
            comprobarParte(mime.getBodyPart(4), new AdjuntoOrdenMedica(original, registro.getNombreOriginal(), "image/jpeg"));
        }
        aprobado("ORDEN_JPEG_SEF_CONSERVA_BYTES_EN_ENVIO_Y_REINTENTO");
    }

    private static void comprobarParte(BodyPart parte, AdjuntoOrdenMedica esperado) throws Exception {
        verificar(esperado.getNombre().equals(MimeUtility.decodeText(parte.getFileName())), "Nombre MIME " + esperado.getNombre());
        verificar(parte.getDataHandler().getContentType().equals(esperado.getContentType()), "Tipo MIME " + esperado.getNombre());
        InputStream entrada = parte.getInputStream();
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        try {
            byte[] bloque = new byte[1024];
            int n;
            while ((n = entrada.read(bloque)) != -1) salida.write(bloque, 0, n);
        } finally { entrada.close(); }
        verificar(Arrays.equals(esperado.getContenido(), salida.toByteArray()), "Bytes MIME " + esperado.getNombre());
    }

    private static void probarClaveVacia() throws Exception {
        Fixture f = new Fixture();
        f.configuracion.put(DESTINO, "");
        rechazoPreparacion(f, contexto(), null);
        verificar(f.envios == 0, "La clave vacia no envia a destinos alternativos.");
        verificar(f.eventos.isEmpty(), "La clave vacia se rechaza antes de recuperar documentos.");
        aprobado("CLAVE_VACIA_CONSERVA_EL_ESTADO_DE_ORIGEN");
    }

    private static void probarEnvio() throws Exception {
        Fixture f = new Fixture();
        f.enviarAAutorizar(ID, "usuario-prueba", contexto());
        verificar(f.preparacionesMime == 1 && f.cambios == 1 && f.envios == 1 && f.estadoPersistido == 6,
                "Prepara el MIME una vez en origen y envia despues de confirmar.");
        verificar(f.eventos.equals(Arrays.asList(new String[] {"presupuestos", "ordenes", "pedido", "adjuntos", "commit", "correo"})), "Confirma estado y reserva entre la preparacion y SMTP.");
        verificar(Arrays.equals(f.destinos, new String[] {"autorizacion@example.invalid", "suplente@example.invalid", "tercera@example.invalid"}), "Resuelve ambos separadores configurables.");
        verificar("RP:68180-APELLIDO NOMBRE-DU:12345678-LOCALIDAD-PROVINCIA-ID:1376-COMPARATIVA".equals(f.asunto), "Asunto respeta el formato RP y los datos del afiliado en mayusculas.");
        verificar(f.pedidoEnviado == f.pedido, "Conserva el pedido de presupuesto original.");
        verificar(f.adjuntosEnviados == f.adjuntos, "Conserva exactamente los documentos recuperados para el envio.");
        verificar(f.adjuntos.size() == 7 && f.listados == 1, "Comparativa, ficha RP, tres ordenes medicas y todos los presupuestos originales.");
        for (int i = 0; i < f.adjuntosEnviados.size(); i++) {
            verificar(f.adjuntosEnviados.get(i).getNombre().indexOf("OrdenCompra") < 0,
                    "El correo no genera ni adjunta Orden de Compra.");
        }
        verificar(f.cuerpo.indexOf("Orden de Compra") < 0, "El cuerpo no anuncia una OC antes de la autorizacion.");
        verificar(f.cuerpo.startsWith("Se envía a autorizar el requerimiento de compra Nro. " + ID),
                "El cuerpo usa Se envía y conserva el numero de compra.");
        verificar(f.cuerpo.indexOf("Reclamo Prestacional Nro. 68180") >= 0
                && f.cuerpo.indexOf("presupuestos cargados") >= 0, "El cuerpo conserva RP y anuncia todos los presupuestos cargados.");
        verificar(f.cuerpo.indexOf("Usuario:") < 0 && f.cuerpo.indexOf("usuario-prueba") < 0,
                "El cuerpo no informa el usuario que realizo la transicion.");
        aprobado("ENVIO_UNICO_DESPUES_DE_CAMBIO_CONFIRMADO");
        f.configuracion.clear();
        LOGS.registros.clear();
        fallo(f, null, null);
        verificar(f.cambios == 1 && f.envios == 1 && f.reservas == 1 && f.listados == 1,
                "Segundo intento no prepara, reserva ni reenvia el correo.");
        aprobado("DOBLE_PETICION_RECHAZADA_ANTES_DE_PREPARAR_CORREO");

        f = new Fixture();
        f.requerimiento.setSectorDescripcion("SISTEMAS");
        f.requerimiento.setRequiereAfiliado(false);
        f.requerimiento.setEstado(1);
        f.estadoPersistido = 1;
        f.configuracion.clear();
        f.relacion = null;
        LOGS.registros.clear();
        f.enviarAAutorizar(ID, "usuario-prueba", null);
        verificar(LOGS.registros.isEmpty(), "Empresa sin RP conserva exito sin incidencia de correo.");
        verificar(f.cambios == 1 && f.envios == 0 && f.listados == 0, "Empresa confirma sin contexto documental, RP ni consultas de presupuestos.");
        verificar(f.eventos.equals(Arrays.asList(new String[] {"cambiar"})), "Sector empresa no recupera documentos de RP.");
        f = new Fixture();
        f.requerimiento.setSectorDescripcion("RRHH");
        f.requerimiento.setRequiereAfiliado(false);
        f.requerimiento.setEstado(1); f.estadoPersistido = 1;
        f.configuracion.clear();
        f.relacion = null;
        f.enviarAAutorizar(ID, "usuario-prueba", null);
        verificar(f.cambios == 1 && f.reservas == 0 && f.envios == 0 && f.listados == 0,
                "RRHH conserva su transicion sin preparar un aviso de RP.");
        aprobado("EMPRESA_SIN_RP_NI_CONTEXTO_CONSERVA_FLUJO");
    }

    private static void probarConfiguracion() throws Exception {
        String[] invalidas = {null, "", "   ", "; ;;; ", ",,;", "direccion-invalida",
            "autorizacion@example.invalid;direccion-invalida;", "autorizacion@example.invalid\r\nBcc: otro@example.invalid"};
        for (int qa = 0; qa < 2; qa++) {
            for (int i = 0; i < invalidas.length; i++) {
                Fixture f = new Fixture();
                f.configuracion.put(REDIRECCION, qa == 1 ? "true" : "false");
                f.configuracion.put(qa == 1 ? QA : DESTINO, invalidas[i]);
                rechazoPreparacion(f, contexto(), null);
                verificar(f.envios == 0 && f.listados == 0 && f.eventos.isEmpty(),
                        "Destino invalido no prepara ni envia ni cae en destino real: QA=" + qa + " caso=" + i);
                verificar(f.getAdvertenciaNotificacion().indexOf("destinatarios") >= 0,
                        "El rechazo indica revisar los destinatarios.");
            }
        }
        aprobado("CONFIGURACION_INVALIDA_Y_SOLO_SEPARADORES_NO_ENVIA_EN_DESTINO_NI_QA");
        Fixture f = new Fixture();
        f.configuracion.put(DESTINO, "invalido");
        f.configuracion.put(REDIRECCION, " true ");
        f.configuracion.put(QA, "qa@example.invalid;");
        f.enviarAAutorizar(ID, "usuario-prueba", contexto());
        verificar(Arrays.equals(f.destinos, new String[] {"qa@example.invalid"}), "QA con separador final reemplaza destinos reales incluso si no estan configurados correctamente.");
        aprobado("REDIRECCION_QA_RESPETADA_SIN_FALLBACK");
    }

    private static void probarDestinatariosPorSector() throws Exception {
        String otros = "COMPRAS_EMAIL_AUTORIZACION_OTROS_SECTORES";
        String listaOtros = "primero@example.invalid;segundo@example.invalid";
        String[] sectores = {" farmacia ", "Prestaciones  M\u00e9dicas", "Odontolog\u00eda", "Otros", "Legales"};
        for (int i = 0; i < sectores.length; i++) {
            Fixture f = new Fixture();
            f.requerimiento.setSectorDescripcion(sectores[i]);
            f.configuracion.put(DESTINO, "habitual@example.invalid");
            f.configuracion.put(otros, listaOtros);
            f.enviarAAutorizar(ID, "usuario-prueba", contexto());
            String[] esperados = i < 2 ? new String[] {"habitual@example.invalid"} : listaOtros.split(";");
            verificar(f.envios == 1 && Arrays.equals(f.destinos, esperados), "Lista exclusiva de " + sectores[i]);
        }
        Fixture f = new Fixture();
        f.requerimiento.setSectorDescripcion("Odontologia");
        rechazoPreparacion(f, contexto(), "Solicite a Sistemas revisar los destinatarios configurados en " + otros + ".");
        verificar(f.envios == 0 && f.reservas == 0, "Sin lista propia conserva RP sin reservar ni enviar.");
        f.configuracion.put(REDIRECCION, "true");
        f.configuracion.put(QA, "prueba@example.invalid");
        f.enviarAAutorizar(ID, "usuario-prueba", contexto());
        verificar(Arrays.equals(f.destinos, new String[] {"prueba@example.invalid"}), "QA reemplaza la lista sectorial.");

        f = new Fixture();
        f.requerimiento.setSectorDescripcion("Legales");
        f.requerimiento.setEstado(6);
        f.estadoPersistido = 6;
        f.configuracion.put(otros, listaOtros);
        f.reintentarNotificacion(ID, "usuario-prueba", contexto());
        verificar(f.cambios == 0 && Arrays.equals(f.destinos, listaOtros.split(";")), "El reintento usa su lista.");

        f = new Fixture();
        f.requerimiento.setSectorDescripcion(" ");
        rechazoPreparacion(f, contexto(), "Falta identificar el sector del requerimiento para enviar el aviso.");
        aprobado("DESTINATARIOS_POR_SECTOR_EN_ENVIO_REINTENTO_Y_QA");
    }

    private static void probarLimite() throws Exception {
        String[] invalidos = {"invalido", "1.5", "0", "-1"};
        for (int i = 0; i < invalidos.length; i++) {
            Fixture f = new Fixture();
            f.configuracion.put("GMAIL_SIZE_VALIDO_ADJUNTOS", invalidos[i]);
            rechazoPreparacion(f, contexto(), null);
            verificar(f.envios == 0, "Limite invalido no envia: " + invalidos[i]);
        }
        Fixture f = new Fixture();
        f.configuracion.put("GMAIL_SIZE_VALIDO_ADJUNTOS", "1");
        rechazoPreparacion(f, contexto(), null);
        verificar(f.envios == 0 && f.getAdvertenciaNotificacion().indexOf("limite") >= 0,
                "Documentos que exceden el limite indican la causa y no se envian.");
        f = new Fixture();
        long total = f.pedido.getContenido().length;
        for (int i = 0; i < f.adjuntos.size(); i++) total += f.adjuntos.get(i).getContenido().length;
        for (int i = 0; i < f.ordenesAdjuntos.size(); i++) total += f.ordenesAdjuntos.get(i).getContenido().length;
        for (DocumentoSimulado documento : f.documentos.values()) total += documento.contenido.length;
        f.configuracion.put("GMAIL_SIZE_VALIDO_ADJUNTOS", String.valueOf(total));
        rechazoPreparacion(f, contexto(), null);
        verificar(f.envios == 0, "El total exacto del limite no se envia.");
        f = new Fixture();
        f.configuracion.put("GMAIL_SIZE_VALIDO_ADJUNTOS", String.valueOf(total + 1));
        f.enviarAAutorizar(ID, "usuario-prueba", contexto());
        verificar(f.cambios == 1 && f.envios == 1, "Limite suficiente permite todos los documentos.");
        aprobado("LIMITE_DOCUMENTAL_SE_VALIDA_EN_ORIGEN");
    }

    private static void probarContexto() throws Exception {
        Contexto sinUsuario = contexto();
        sinUsuario.usuario = null;
        Contexto sinChecker = contexto();
        sinChecker.checker = null;
        ThemeDisplay[] invalidos = {null, sinUsuario, sinChecker, contexto(0L, 10136L, 501L, 501L), contexto(1L, 0L, 501L, 501L), contexto(1L, 10136L, 501L, 999L)};
        for (int i = 0; i < invalidos.length; i++) {
            Fixture f = new Fixture();
            rechazoPreparacion(f, invalidos[i], null);
            verificar(f.envios == 0 && f.eventos.isEmpty(), "Contexto documental incompleto o ajeno no envia: caso " + i);
        }
        aprobado("CONTEXTO_DOCUMENTAL_INVALIDO_RECHAZADO_EN_ORIGEN");
        Fixture f = new Fixture();
        f.requerimiento.setBajaFecha(new Date());
        rechazoPreparacion(f, contexto(), null);
        verificar(f.envios == 0, "Lectura inicial inactiva no envia correo.");
        f = new Fixture();
        f.requerimiento.setId(Integer.valueOf(ID + 1));
        rechazoPreparacion(f, contexto(), null);
        verificar(f.envios == 0, "Lectura inicial de otro requerimiento no envia correo.");
        aprobado("LECTURA_INICIAL_INCONSISTENTE_NO_CAMBIA_ESTADO");
    }

    private static void probarRelacion() throws Exception {
        Fixture f = new Fixture();
        f.relacion = null;
        rechazoPreparacion(f, contexto(), null);
        verificar(f.envios == 0, "No envia sin relacion de RP vigente.");
        f = new Fixture();
        f.relacion.setEstado(WebKeysCompras.VINCULO_RECLAMO_RESERVADO);
        rechazoPreparacion(f, contexto(), null);
        verificar(f.envios == 0, "No envia con RP reservado.");
        f = new Fixture();
        f.relacion.setIdRequerimientoCompra(ID + 1);
        rechazoPreparacion(f, contexto(), null);
        verificar(f.envios == 0, "No envia con relacion de otro requerimiento.");
        f = new Fixture();
        f.relacion.setBajaFecha(new Date());
        rechazoPreparacion(f, contexto(), null);
        verificar(f.envios == 0, "No envia con relacion de baja.");
        aprobado("RELACION_DOCUMENTAL_INVALIDA_NO_CAMBIA_ESTADO");
    }

    private static void probarFallos() throws Exception {
        Fixture f = new Fixture();
        f.fallaPedido = true;
        rechazoPreparacion(f, contexto(), "Fallo DL pedido simulado.");
        verificar(f.envios == 0, "Pedido faltante no envia correo incompleto.");
        f = new Fixture();
        f.fallaAdjuntos = true;
        rechazoPreparacion(f, contexto(), "Fallo DL adjuntos simulado.");
        verificar(f.envios == 0, "Fallo DL no envia correo incompleto.");
        aprobado("FALLOS_DOCUMENTALES_CONSERVAN_EL_ESTADO_DE_ORIGEN");
        f = new Fixture();
        f.adjuntos.set(0, new AdjuntoOrdenMedica(new byte[] {1, 2, 3}, "comparativa.pdf", "application/pdf"));
        rechazoPreparacion(f, contexto(), null);
        verificar(f.envios == 0, "MIME invalido no se envia y conserva el estado de origen.");
        aprobado("MIME_INVALIDO_NO_ENVIA_NI_CAMBIA_ESTADO");
        f = new Fixture();
        f.fallaCambio = true;
        Exception error = fallo(f, contexto(), null);
        verificar(!(error instanceof NotificarAutorizacionCompraHelper.PreparacionAutorizacionException),
                "Una escritura o commit fallido exige releer estado antes de intentar nuevamente.");
        verificar(f.cambios == 0 && f.envios == 0 && f.estadoPersistido == 4 && f.listados == 1 && f.reservas == 0,
                "Un fallo transaccional despues de preparar no inicia SMTP.");
        f = new Fixture();
        f.confirmacionCommitPerdida = true;
        error = fallo(f, contexto(), null);
        verificar(!(error instanceof NotificarAutorizacionCompraHelper.PreparacionAutorizacionException)
                && f.cambios == 1 && f.estadoPersistido == 6 && f.reservas == 1
                && "ENVIANDO".equals(f.reservaEstado) && f.envios == 0,
                "Si la base confirmo y la respuesta se perdio, el resultado exige consulta y se conserva la reserva.");
        f.confirmacionCommitPerdida = false;
        f.reintentarNotificacion(ID, "usuario-prueba", contexto());
        verificar(f.cambios == 1 && f.reservas == 1 && f.envios == 0, "La reserva incierta bloquea el reenvio.");
        aprobado("FALLO_TRANSACCIONAL_Y_RESPUESTA_COMMIT_PERDIDA_NO_INICIAN_SMTP");
        f = new Fixture();
        f.fallaSmtp = true;
        LogRecord registro = incidenciaSmtp(f, contexto(), "detalle interno SMTP que no debe mostrarse");
        verificar(f.envios == 1, "SMTP se intento una vez despues del estado confirmado.");
        verificar(registro.getMessage().indexOf("detalle interno") < 0, "El texto del log identifica la incidencia sin incorporar el mensaje de la causa.");
        aprobado("FALLO_SMTP_LOGUEADO_CON_RETORNO_NORMAL_Y_ESTADO_CONFIRMADO");
    }

    private static void probarFaltantesDeOtrosOferentes() throws Exception {
        Fixture f = new Fixture();
        RequerimientoCompraDetalle adjudicado = f.requerimiento.getDetalles().get(0);
        adjudicado.setIdPrestador(Integer.valueOf(2624));
        adjudicado.setIdPrestacion(Integer.valueOf(105));
        RequerimientoCompraComparativa otra = f.cotizaciones.get(1);
        otra.setPrestador("Prestador alternativo");
        RequerimientoCompraComparativaDetalle renglon = new RequerimientoCompraComparativaDetalle();
        renglon.setIdDetalle(501);
        renglon.setIdPrestacion(adjudicado.getIdPrestacion().intValue());
        renglon.setCantidad(Integer.valueOf(2));
        renglon.setImporteUnitario(new java.math.BigDecimal("150"));
        otra.getDetalles().add(renglon);
        RequerimientoCompraComparativa invitado = RequerimientoCompraComparativa.paraMapeo();
        invitado.setIdRequerimiento(ID);
        invitado.setIdPrestador(99332);
        invitado.setPrestador("Solo invitado");
        f.cotizaciones.add(invitado);
        RequerimientoCompraPresupuesto pdfGanador = f.presupuestos.get(0);
        f.presupuestos.remove(1);

        rechazoPreparacion(f, contexto(), null);
        String mensaje = f.getAdvertenciaNotificacion();
        verificar(mensaje.indexOf("Prestador alternativo") >= 0 && mensaje.indexOf("92967") >= 0
                && mensaje.indexOf("99332") < 0 && mensaje.indexOf("Rectificar cotizaciones") >= 0 && mensaje.indexOf("Adjuntar PDF") >= 0,
                "El aviso identifica al oferente sin original e indica donde cargarlo: " + mensaje);
        String revision = f.revisarOriginales(f.requerimiento, contexto()).get("Presupuestos");
        verificar(revision.indexOf("Prestador alternativo") >= 0 && revision.indexOf("Rectificar cotizaciones") >= 0
                && revision.indexOf("Sistemas") < 0,
                "La consulta de originales explica el mismo faltante.");

        f.presupuestos.clear();
        rechazoPreparacion(f, contexto(), null);
        mensaje = f.getAdvertenciaNotificacion();
        verificar(mensaje.toLowerCase(Locale.ENGLISH).indexOf("prestador 2624") >= 0 && mensaje.indexOf("92967") >= 0
                && mensaje.indexOf("99332") < 0,
                "El aviso incluye en un solo intento al ganador sin nombre y al otro oferente faltante.");
        f.presupuestos.add(pdfGanador);
        f.agregarPresupuesto(703L, 92967, "Oferta alternativa.pdf");
        f.enviarAAutorizar(ID, "usuario-prueba", contexto());
        boolean adjuntoRecuperado = false;
        for (AdjuntoOrdenMedica adjunto : f.adjuntosEnviados) {
            if ("Oferta alternativa.pdf".equals(adjunto.getNombre())
                    && Arrays.equals(f.documentos.get(Long.valueOf(703L)).contenido, adjunto.getContenido())) {
                adjuntoRecuperado = true;
            }
        }
        verificar(f.envios == 1 && f.reservas == 1 && f.estadoPersistido == 6 && adjuntoRecuperado
                && f.requerimiento.getIdPrestadorAdjudicadoInt() == 2624,
                "Con el PDF del otro oferente se envia una vez sin cambiar el adjudicado.");
        aprobado("ORIGINALES_DE_OFERENTES_CON_COTIZACION_PERSISTIDA");
    }

    private static void probarPresupuestoVersionAdjudicada() throws Exception {
        Fixture f = new Fixture();
        org.json.JSONObject version = new org.json.JSONObject();
        int prestador = f.requerimiento.getIdPrestadorAdjudicadoInt();
        version.put("id_requerimiento", ID).put("id_prestador", prestador).put("aplicada", true);
        version.put("id_presupuesto", org.json.JSONObject.NULL).put("documento", org.json.JSONObject.NULL)
                .put("documento_actual", org.json.JSONObject.NULL);
        f.versionAplicada = version;
        rechazoPreparacion(f, contexto(), null);
        String mensaje = f.getAdvertenciaNotificacion();
        verificar(mensaje.indexOf(String.valueOf(prestador)) >= 0 && mensaje.indexOf("Rectificar cotizaciones") >= 0
                && mensaje.indexOf("Revisar oferta") >= 0,
                "Si solo la propuesta posterior tiene PDF, el aviso identifica al prestador y la rectificacion.");
        String revision = f.revisarOriginales(f.requerimiento, contexto()).get("Presupuestos");
        verificar(f.preparacionesMime == 0 && revision != null && revision.indexOf("Revisar oferta") >= 0 && mensaje.endsWith(revision),
                "La consulta de originales presenta la misma indicacion que el envio inicial.");

        org.json.JSONObject original = new org.json.JSONObject();
        original.put("id_requerimiento_presupuesto", 888).put("id_requerimiento", ID).put("id_prestador", prestador)
                .put("tipo_documento", 1).put("dl_group_id", 1).put("dl_folder_id", 2)
                .put("dl_file_entry_id", 3).put("dl_file_uuid", "presupuesto-prueba");
        version.put("id_presupuesto", 888).put("documento", original);
        rechazoPreparacion(f, contexto(), null);
        mensaje = f.getAdvertenciaNotificacion();
        verificar(mensaje.indexOf("Sistemas") >= 0 && mensaje.indexOf("Rectificar cotizaciones") < 0,
                "Si desaparecio la asociacion historica corresponde verificarla.");
        version.put("documento_actual", new org.json.JSONObject(original.toString()).put("dl_file_entry_id", 4));
        rechazoPreparacion(f, contexto(), null);
        mensaje = f.getAdvertenciaNotificacion().toLowerCase(Locale.ENGLISH);
        verificar(mensaje.indexOf("identidad") >= 0 && mensaje.indexOf("sistemas") >= 0,
                "Una identidad documental diferente exige revisar la evidencia.");
        version.remove("documento_actual");
        rechazoPreparacion(f, contexto(), null);
        verificar(f.getAdvertenciaNotificacion().indexOf("error de persistencia") >= 0,
                "La respuesta malformada de la consulta conserva su diagnostico tecnico generico.");
        aprobado("PRESUPUESTO_DE_LA_VERSION_ADJUDICADA");
    }

    private static void probarPresupuestos() throws Exception {
        Fixture f = new Fixture();
        f.presupuestos.clear();
        rechazarPresupuesto(f);
        verificar(f.getAdvertenciaNotificacion().toLowerCase(Locale.ENGLISH).indexOf("presupuesto") >= 0,
                "Sin originales se informa el documento obligatorio, no un exito incompleto.");
        f = new Fixture();
        f.presupuestos = null;
        rechazarPresupuesto(f);
        f = new Fixture();
        f.fallaListado = true;
        rechazoPreparacion(f, contexto(), "Listado de presupuestos simulado.");
        verificar(f.envios == 0, "Un fallo de listado no se interpreta como lista vacia.");
        for (int caso = 0; caso < 17; caso++) {
            f = new Fixture();
            RequerimientoCompraPresupuesto presupuesto = f.presupuestos.get(1);
            DocumentoSimulado documento = f.documentos.get(Long.valueOf(702));
            if (caso == 0) presupuesto.setIdRequerimiento(Integer.valueOf(ID + 1));
            if (caso == 1) presupuesto.setTipoDocumento(Integer.valueOf(2));
            if (caso == 2) presupuesto.setBajaFecha(new Date());
            if (caso == 3) presupuesto.setIdPrestador(null);
            if (caso == 4) presupuesto.setDlFileUuid("uuid-ajeno");
            if (caso == 5) presupuesto.setNombrePersistido("otro.pdf");
            if (caso == 6) documento.empresa = 99L;
            if (caso == 7) { documento.grupo = 99L; presupuesto.setDlGroupId(Long.valueOf(99L)); }
            if (caso == 8) documento.permitido = false;
            if (caso == 9) documento.contenido = new byte[] {1, 2, 3};
            if (caso == 10) documento.contenido = new byte[0];
            if (caso == 11) f.documentos.remove(Long.valueOf(702));
            if (caso == 12) presupuesto.setNombreOriginal("cotizacion.exe");
            if (caso == 13) presupuesto.setIdRequerimientoPresupuesto(Integer.valueOf(0));
            if (caso == 14) f.presupuestos.set(1, f.presupuestos.get(0));
            if (caso == 15) documento.contenido = "%PDF-".getBytes("ISO-8859-1");
            if (caso == 16) documento.titulo = WebKeysCompras.getPrefijoDocumentoRequerimientoCompra(ID + 1) + documento.nombreOriginal;
            rechazarPresupuesto(f);
            if (caso <= 8 || caso == 11 || caso == 13 || caso == 14 || caso == 16) verificar(!documento.leido,
                    "Identidad, relacion, sitio, permiso y duplicados se rechazan antes del contenido: caso=" + caso);
        }
        f = new Fixture();
        f.documentos.get(Long.valueOf(702)).fallaLectura = true;
        rechazoPreparacion(f, contexto(), "Fallo DL segundo presupuesto simulado.");
        verificar(f.envios == 0 && f.estadoPersistido == 4
                && f.documentos.get(Long.valueOf(701)).leido,
                "El fallo del segundo presupuesto no envia el primero parcialmente ni cambia el estado.");
        aprobado("PRESUPUESTOS_REALES_IDENTIDAD_COMPRA_ACTIVO_VIEW_VERSION_CONTENIDO_Y_FALLOS");
    }

    private static void rechazarPresupuesto(Fixture f) throws Exception {
        rechazoPreparacion(f, contexto(), null);
        verificar(f.envios == 0 && f.listados == 1 && f.estadoPersistido == 4,
                "Un presupuesto inconsistente evita el correo completo y conserva el estado de origen.");
    }

    private static void probarPedidoExterno() throws Exception {
        Fixture f = externo();
        f.enviarAAutorizar(ID, "usuario-prueba", contexto());
        verificar(f.envios == 1 && f.generaciones == 1 && f.cambios == 1, "Sin pedido genera copia actual y envia una vez.");
        verificar(f.pedidoEnviado.getNombre().endsWith("_copia_actual.pdf")
                && f.cuerpo.toLowerCase(Locale.ENGLISH).indexOf("copia actual") >= 0,
                "La copia actual se identifica y no se presenta como pedido historico.");
        verificar(f.isCorreoConfirmado() && f.getAdvertenciaNotificacion() == null
                && "ENVIADO".equals(f.reservaEstado) && "ACEPTADO".equals(f.reservaResultado),
                "El resultado aceptado queda registrado y visible.");
        verificar(f.datosPedido.get("intentos").equals(Integer.valueOf(0))
                && Boolean.FALSE.equals(f.datosPedido.get("tiene_pedido")), "La generacion no modifica la historia de cotizacion.");
        for (int caso = 0; caso < 6; caso++) {
            f = externo();
            if (caso == 0) f.datosPedido.put("intentos", Integer.valueOf(1));
            if (caso == 1) f.datosPedido.put("intentos", Integer.valueOf(2));
            if (caso == 2) f.datosPedido.put("tiene_pedido", Boolean.TRUE);
            if (caso == 3) f.datosPedido.put("estado_envio", "ENVIADO");
            if (caso == 4) f.datosPedido.put("estado_envio", "PENDIENTE");
            if (caso == 5) f.datosPedido = null;
            Map<String, Object> datosAntes = f.datosPedido != null ? new HashMap<String, Object>(f.datosPedido) : null;
            f.requerimiento.setEstado(6); f.estadoPersistido = 6;
            f.reintentarNotificacion(ID, "usuario-prueba", contexto());
            verificar(f.envios == 1 && f.generaciones == 1 && f.cambios == 0 && "ENVIADO".equals(f.reservaEstado),
                    "Datos funcionales coherentes permiten copia actual independientemente de notificacion/historia: " + caso);
            verificar(datosAntes == null ? f.datosPedido == null : datosAntes.equals(f.datosPedido),
                    "No inventa ni modifica notificacion, intentos o historia de pedidos.");
            verificar(f.cuerpo.indexOf("No existe un pedido historico") < 0,
                    "No afirma ausencia de historico cuando solo se prepara copia actual.");
        }
        for (int caso = 0; caso < 3; caso++) {
            f = externo();
            if (caso == 0) f.fallaGeneracion = true;
            if (caso == 1) f.pdfGenerado = new byte[] {1, 2, 3};
            if (caso == 2) f.fallaConsultaPedido = true;
            rechazoPreparacion(f, contexto(), null);
            verificar(f.envios == 0 && f.reservas == 0 && f.getAdvertenciaNotificacion() != null,
                    "Error de generador, contenido o JDBC no llega a reserva ni SMTP: " + caso);
            if (caso == 2) verificar(f.generaciones == 0, "No genera para ocultar un fallo JDBC.");
        }
        f = externo();
        f.pedidoConsultado = new ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPedidoCotizacion();
        rechazoPreparacion(f, contexto(), null);
        verificar(f.envios == 0 && f.generaciones == 0, "Asociacion existente incompleta no se oculta con copia actual.");
        aprobado("COPIA_ACTUAL_INDEPENDIENTE_DE_INTENTOS_ESTADO_NOTIFICACION_E_HISTORIA");
    }

    private static void probarEstadoCopiaActual() throws Exception {
        Fixture f = externo();
        f.filasJasper = new ArrayList<Map<String, Object>>();
        Map<String, Object> fila = new HashMap<String, Object>();
        fila.put("id_requerimiento", Integer.valueOf(ID));
        fila.put("id_estado", Integer.valueOf(4));
        fila.put("estado_descripcion", "RECLAMO (RP)");
        f.filasJasper.add(fila);
        f.enviarAAutorizar(ID, "usuario-prueba", contexto());
        org.pdfbox.pdmodel.PDDocument pdf = org.pdfbox.pdmodel.PDDocument.load(
                new ByteArrayInputStream(f.pedidoEnviado.getContenido()));
        try {
            String contenido = new org.pdfbox.util.PDFTextStripper().getText(pdf);
            verificar(contenido.indexOf("PARA AUTORIZAR") >= 0 && contenido.indexOf("RECLAMO (RP)") < 0,
                    "La copia adjunta contiene el estado confirmado al enviarse.");
        } finally {
            pdf.close();
        }
        aprobado("COPIA_JASPER_REAL_PREPARADA_EN_ORIGEN_MUESTRA_ESTADO_CONFIRMADO");
    }

    private static Fixture externo() throws Exception {
        Fixture f = new Fixture();
        f.pedidoProductivo = true;
        f.datosPedido = new HashMap<String, Object>();
        f.datosPedido.put("id_requerimiento", Integer.valueOf(ID));
        f.datosPedido.put("id_prestador", Integer.valueOf(92967));
        f.datosPedido.put("estado_envio", "COTIZADO");
        f.datosPedido.put("intentos", Integer.valueOf(0));
        f.datosPedido.put("tiene_pedido", Boolean.FALSE);
        return f;
    }

    private static void probarRecuperacion() throws Exception {
        Fixture f = new Fixture();
        f.prepararAdjuntosProductivos();
        DocumentoSimulado orden = f.documentos.get(Long.valueOf(802));
        byte[] original = orden.contenido;
        orden.contenido = Arrays.copyOf(original, original.length / 2);
        rechazoPreparacion(f, contexto(), null);
        String advertencia = f.getAdvertenciaNotificacion();
        verificar(!f.isCorreoConfirmado() && advertencia.indexOf(orden.nombreOriginal) >= 0
                && advertencia.indexOf("Reemplazar archivo") >= 0 && advertencia.indexOf("802") < 0,
                "El aviso identifica la orden truncada por nombre e indica como reemplazarla.");
        verificar(LOGS.registros.size() == 1 && LOGS.registros.get(0).getMessage().equals(
                "No se inicio el envio del correo de autorizacion. etapa=PREPARACION, id=" + ID)
                && LOGS.registros.get(0).getThrown() != null,
                "La incidencia de preparacion se registra con su causa antes de iniciar SMTP.");
        orden.contenido = original;
        f.enviarAAutorizar(ID, "usuario-prueba", contexto());
        verificar(f.cambios == 1 && f.estadoPersistido == 6 && f.envios == 1 && f.isCorreoConfirmado(),
                "Con el original corregido la transicion normal envia una vez.");
        f.reintentarNotificacion(ID, "usuario-prueba", contexto());
        verificar(f.envios == 1 && f.reservas == 1 && f.cambios == 1 && f.getAdvertenciaNotificacion() != null,
                "Reintento explicito posterior no duplica SMTP.");
        f = new Fixture();
        f.requerimiento.setEstado(6); f.estadoPersistido = 6; f.fallaSmtp = true;
        f.reintentarNotificacion(ID, "usuario-prueba", contexto());
        verificar(f.envios == 1 && f.cambios == 0 && "INCIERTO".equals(f.reservaEstado)
                && !f.isCorreoConfirmado() && f.getAdvertenciaNotificacion().indexOf("bloqueado") >= 0,
                "Excepcion posterior a iniciar SMTP queda incierta y bloqueada.");
        f.fallaSmtp = false;
        f.reintentarNotificacion(ID, "usuario-prueba", contexto());
        verificar(f.envios == 1 && f.cambios == 0, "Resultado incierto no admite repeticion automatica ni manual ciega.");
        f = new Fixture();
        f.requerimiento.setEstado(6); f.estadoPersistido = 6; f.fallaRegistro = true;
        f.reintentarNotificacion(ID, "usuario-prueba", contexto());
        verificar(f.envios == 1 && f.isCorreoConfirmado() && "ENVIANDO".equals(f.reservaEstado)
                && f.getAdvertenciaNotificacion().indexOf("SMTP acepto") >= 0,
                "SMTP aceptado con auditoria fallida no informa pendiente reenviable.");
        for (int estado = 1; estado <= 7; estado++) {
            if (estado == 6) continue;
            f = new Fixture(); f.requerimiento.setEstado(estado);
            boolean rechazo = false;
            try { f.reintentarNotificacion(ID, "usuario-prueba", contexto()); }
            catch (Exception esperado) { rechazo = true; }
            verificar(rechazo && f.cambios == 0 && f.envios == 0, "Recuperacion rechaza estado ajeno: " + estado);
        }
        aprobado("RECUPERACION_SIN_TRANSICION_RESERVA_UNICA_Y_SMTP_INCIERTO_BLOQUEADO");
    }

    private static void probarRevisionOriginales() throws Exception {
        Fixture f = new Fixture();
        f.estadoLectura = f.estadoPersistido;
        f.prepararAdjuntosProductivos();
        Map<String, String> resultado = f.revisarOriginales(f.requerimiento, contexto());
        String ordenes = "Órdenes médicas";
        verificar(resultado.get("Presupuestos").endsWith("2.") && resultado.get(ordenes).endsWith("1."),
                "La consulta valida los dos presupuestos y la orden con los validadores de envio.");
        f.presupuestos.clear();
        resultado = f.revisarOriginales(f.requerimiento, contexto());
        verificar(resultado.get("Presupuestos").indexOf("2624") >= 0 && resultado.get("Presupuestos").indexOf("92967") >= 0
                && resultado.get(ordenes).endsWith("1."),
                "Un presupuesto faltante permite conocer el resultado independiente de la orden.");
        f.ordenesDocumentos.get(0).setNombreOriginal("dato-reservado.pdf");
        f.documentos.get(Long.valueOf(802)).contenido = new byte[] {1, 2, 3};
        resultado = f.revisarOriginales(f.requerimiento, contexto());
        String revision = resultado.get(ordenes);
        verificar(revision.indexOf("No se puede abrir la orden") >= 0 && revision.indexOf("802") < 0
                && revision.indexOf("dato-reservado") < 0,
                "La consulta describe la orden ilegible sin exponer su nombre ni su ID documental: " + revision);
        verificar(f.envios == 0 && f.reservas == 0 && f.cambios == 0 && f.estadoPersistido == 4,
                "Revisar originales conserva estado, reserva y correo.");
        f = new Fixture();
        resultado = f.revisarOriginales(f.requerimiento, null);
        verificar(resultado.containsKey("Expediente") && f.listados == 0, "Sin contexto vigente no se leen originales.");
        f.requerimiento.setEstado(1);
        resultado = f.revisarOriginales(f.requerimiento, contexto());
        verificar(resultado.containsKey("Expediente") && f.listados == 0, "Fuera del circuito de autorizacion no se leen originales.");
        aprobado("REVISION_ORIGINALES_INDEPENDIENTE_SIN_ESTADO_RESERVA_SMTP_NI_NOMBRES");
    }

    private static void probarOriginalesRecuperacion() throws Exception {
        for (int caso = 0; caso < 2; caso++) {
            Fixture f = new Fixture();
            if (caso == 0) f.presupuestos.clear();
            else f.presupuestos.remove(1);
            f.requerimiento.setEstado(6); f.estadoPersistido = 6;
            f.reintentarNotificacion(ID, "usuario-prueba", contexto());
            verificar(f.cambios == 0 && f.estadoPersistido == 6 && f.envios == 0 && f.reservas == 0,
                    "Recuperacion sin original obligatorio no repite transicion ni llega SMTP: " + caso);
            verificar(!f.isCorreoConfirmado() && f.getAdvertenciaNotificacion() != null
                    && f.getAdvertenciaNotificacion().toLowerCase(Locale.ENGLISH).indexOf("presupuesto") >= 0,
                    "El visible identifica el presupuesto obligatorio faltante.");
        }
        aprobado("RECUPERACION_RECHAZA_ORIGINALES_AUSENTES_SIN_CAMBIAR_ESTADO");
    }

    private static void probarDatosVigentes() throws Exception {
        for (int caso = 0; caso < 6; caso++) {
            Fixture f = new Fixture();
            f.requerimiento.setEstado(6); f.estadoPersistido = 6;
            if (caso == 0) f.requerimiento.getDetalles().get(0).setIdPrestador(null);
            if (caso == 1) {
                RequerimientoCompraDetalle otro = new RequerimientoCompraDetalle();
                otro.setId(Integer.valueOf(2)); otro.setIdRequerimientoCompra(ID);
                otro.setIdPrestador(Integer.valueOf(2624));
                f.requerimiento.getDetalles().add(otro);
            }
            if (caso == 2) f.relacionesRp.get(0).put("baja", new Date());
            if (caso == 3) f.relacionesRp.get(0).put("rp_id", Integer.valueOf(68181));
            if (caso == 4) f.relacionesRp.clear();
            if (caso == 5) f.relacionesRp.get(0).put("vinculo_baja", new Date());
            f.reintentarNotificacion(ID, "usuario-prueba", contexto());
            verificar(f.cambios == 0 && f.envios == 0 && f.reservas == 0 && !f.isCorreoConfirmado(),
                    "Recuperacion revalida adjudicacion y RP real antes de SMTP: " + caso);
            verificar(f.getAdvertenciaNotificacion() != null, "La inconsistencia funcional queda visible.");
        }
        aprobado("RECUPERACION_REVALIDA_ADJUDICADO_UNICO_Y_RP_REAL_ACTIVO");
    }

    private static void probarPrestacionNoCotizadaEnCero() throws Exception {
        for (int caso = 0; caso < 3; caso++) {
            Fixture f = new Fixture();
            RequerimientoCompraDetalle noCotizada = new RequerimientoCompraDetalle();
            noCotizada.setId(Integer.valueOf(2)); noCotizada.setIdRequerimientoCompra(ID);
            noCotizada.setDescripcionItem("Prestacion no cotizada"); noCotizada.setCantidad(Integer.valueOf(caso == 1 ? 1 : 0));
            noCotizada.setPrecioUnitarioEstimado(new java.math.BigDecimal(caso == 2 ? "1.00" : "0.00"));
            f.requerimiento.getDetalles().add(noCotizada);
            f.requerimiento.setEstado(6); f.estadoPersistido = 6;
            f.reintentarNotificacion(ID, "usuario-prueba", contexto());
            verificar(f.cambios == 0 && f.envios == (caso == 0 ? 1 : 0),
                    "Linea no cotizada sin prestador solo es coherente con cantidad e importe cero: " + caso);
            verificar(noCotizada.getCantidad().intValue() == (caso == 1 ? 1 : 0)
                    && noCotizada.getIdPrestadorInt() == 0, "Preparar correo no readjudica ni cambia cantidad no cotizada.");
        }
        aprobado("PRESTACION_NO_COTIZADA_EN_CERO_CONSERVA_LINEA_SIN_ADJUDICACION_FICTICIA");
    }

    private static void probarAdjuntosReconstruibles() throws Exception {
        for (int caso = 0; caso < 12; caso++) {
            Fixture f = new Fixture();
            f.prepararAdjuntosProductivos();
            f.requerimiento.setEstado(6); f.estadoPersistido = 6;
            if (caso == 1) f.comparativaEntrada = null;
            if (caso == 2) f.documentos.get(Long.valueOf(801)).ausenteFisico = true;
            if (caso == 3) { f.comparativaEntrada = null; f.cotizaciones.get(1).getDetalles().clear(); }
            if (caso == 4) f.documentos.get(Long.valueOf(801)).permitido = false;
            if (caso == 5) f.fallaComparativaConsulta = true;
            if (caso == 6) f.ordenesDocumentos.clear();
            if (caso == 7) f.documentos.get(Long.valueOf(802)).ausenteFisico = true;
            if (caso == 8) f.fallaFicha = true;
            if (caso == 9) f.documentos.get(Long.valueOf(802)).titulo = WebKeysCompras.TITULO_ORDEN_MEDICA + " " + (ID + 1) + " original";
            if (caso >= 10) {
                f.comparativaEntrada = null;
                RequerimientoCompraDetalle noCotizada = new RequerimientoCompraDetalle();
                noCotizada.setId(Integer.valueOf(2)); noCotizada.setIdRequerimientoCompra(ID);
                noCotizada.setIdPrestacion(Integer.valueOf(124)); noCotizada.setDescripcionItem("Prestacion no cotizada");
                noCotizada.setCantidad(Integer.valueOf(0)); noCotizada.setPrecioUnitarioEstimado(java.math.BigDecimal.ZERO);
                f.requerimiento.getDetalles().add(noCotizada);
                for (int i = 0; i < f.cotizaciones.size(); i++) {
                    RequerimientoCompraComparativaDetalle blanco = new RequerimientoCompraComparativaDetalle();
                    blanco.setIdDetalle(200 + i); blanco.setIdPrestacion(124);
                    if (caso == 11 && i == 1) blanco.setImporteUnitario(java.math.BigDecimal.ZERO);
                    f.cotizaciones.get(i).getDetalles().add(blanco);
                }
            }
            f.reintentarNotificacion(ID, "usuario-prueba", contexto());
            if (caso <= 2 || caso == 10) {
                verificar(f.envios == 1 && f.cambios == 0 && f.fichasGeneradas == 1,
                        "Adjuntos validos preparan correo del mismo RP existente: " + caso + "; visible=" + f.getAdvertenciaNotificacion());
                verificar(f.comparativasGeneradas == 1, "Genera la comparativa vigente para el envio.");
                if (caso == 0) {
                    verificar(Arrays.equals(f.comparativaGenerada, f.adjuntosEnviados.get(0).getContenido()),
                            "El correo usa el PDF vigente aunque el adjunto anterior exista.");
                }
                String nombre = f.adjuntosEnviados.get(0).getNombre();
                verificar((nombre.indexOf("copia_actual") >= 0) == (caso > 0),
                        "Comparativa reconstruida se identifica como actual, historica conserva nombre.");
            } else {
                verificar(f.envios == 0 && f.reservas == 0 && f.cambios == 0 && f.getAdvertenciaNotificacion() != null,
                        "Falta externa, datos insuficientes, permisos o infraestructura bloquean: " + caso);
                if (caso == 3 || caso == 4 || caso == 5 || caso == 11) verificar(f.comparativasGeneradas == 0,
                        "No regenera silenciosamente para ocultar datos insuficientes, permiso o infraestructura.");
                if (caso == 6 || caso == 7 || caso == 9) verificar(f.comparativasGeneradas == 0 && f.fichasGeneradas == 0,
                        "Original de orden faltante se detecta antes de generar documentos del sistema.");
            }
            verificar(f.relacion.getIdReclamoPrestacionalInt() == 68180 && f.requerimiento.getIdPrestadorAdjudicadoInt() == 92967,
                    "Preparar documentos conserva vinculo RP y adjudicado.");
        }
        Fixture f = new Fixture();
        f.prepararAdjuntosProductivos();
        f.requerimiento.setEstado(6); f.estadoPersistido = 6;
        f.cotizaciones.clear();
        f.reintentarNotificacion(ID, "usuario-prueba", contexto());
        verificar(f.envios == 1 && Arrays.equals(f.documentos.get(Long.valueOf(801)).contenido,
                f.adjuntosEnviados.get(0).getContenido()), "Sin datos estructurados adjunta el historico validado.");

        f = new Fixture(); f.prepararAdjuntosProductivos();
        f.requerimiento.setEstado(6); f.estadoPersistido = 6;
        f.fallaComparativaGeneracion = true;
        f.reintentarNotificacion(ID, "usuario-prueba", contexto());
        verificar(f.envios == 0 && f.reservas == 0 && f.comparativasGeneradas == 1,
                "Un fallo al generar no habilita el envio de la version archivada.");

        f = new Fixture(); f.prepararAdjuntosProductivos();
        f.requerimiento.setEstado(6); f.estadoPersistido = 6;
        f.documentos.get(Long.valueOf(801)).contenido = new byte[] {1, 2, 3};
        f.reintentarNotificacion(ID, "usuario-prueba", contexto());
        verificar(f.envios == 0 && f.reservas == 0 && f.comparativasGeneradas == 0,
                "El PDF archivado corrupto se informa antes de preparar el correo.");

        f = new Fixture(); f.prepararAdjuntosProductivos();
        f.requerimiento.setEstado(6); f.estadoPersistido = 6;
        f.comparativaEntrada = null;
        f.cotizaciones.get(0).getDetalles().get(0).setIdPrestacion(125);
        f.reintentarNotificacion(ID, "usuario-prueba", contexto());
        verificar(f.envios == 1 && f.comparativasGeneradas == 1
                && f.adjuntosEnviados.get(0).getNombre().indexOf("copia_actual") >= 0,
                "Reconstruye con prestaciones vigentes si un oferente solo cotizo una retirada.");
        aprobado("COMPARATIVA_VIGENTE_HISTORICA_SIN_DESGLOSE_Y_RECUPERACION_POR_AUSENCIA");
    }

    private static void probarSnapshotConcurrente() throws Exception {
        Fixture f = new Fixture();
        f.cambioDurantePreparacion = true;
        Exception error = fallo(f, contexto(), null);
        verificar(!(error instanceof NotificarAutorizacionCompraHelper.PreparacionAutorizacionException)
                && f.estadoPersistido == 4 && f.cambios == 0 && f.envios == 0 && f.reservas == 0,
                "El cambio de huella bajo lock impide confirmar estado y reserva y requiere relectura.");
        f = new Fixture();
        f.requerimiento.setEstado(6); f.estadoPersistido = 6; f.cambioDurantePreparacion = true;
        f.reintentarNotificacion(ID, "usuario-prueba", contexto());
        verificar(f.cambios == 0 && f.envios == 0 && f.reservas == 0 && f.getAdvertenciaNotificacion() != null,
                "Cambio de snapshot entre preparacion y reserva no usa el MIME anterior.");
        aprobado("REVALIDACION_REAL_DEL_SNAPSHOT_ANTES_DE_RESERVA_SIMULADA");
    }

    private static void probarTransaccionReservaJdbc() throws Exception {
        for (int caso = 0; caso < 3; caso++) {
            Fixture f = new Fixture();
            f.requerimiento.setIdSector(Integer.valueOf(2));
            f.casoJdbc = caso;
            if (caso == 0) {
                f.enviarAAutorizar(ID, "usuario-prueba", contexto());
                verificar(f.envios == 1 && f.isCorreoConfirmado(), "Reserva y cambio confirmados habilitan el SMTP.");
            } else {
                Exception error = fallo(f, contexto(), null);
                verificar(!(error instanceof NotificarAutorizacionCompraHelper.PreparacionAutorizacionException)
                        && f.requerimiento.getEstado() == 4 && f.envios == 0,
                        "Fallo al insertar o confirmar la reserva deja el estado de origen y no inicia SMTP: " + caso);
            }
        }
        aprobado("COORDINACION_REAL_CAS_RESERVA_COMMIT_Y_ROLLBACK_EN_UNA_CONEXION_JDBC");
    }

    private static void probarResultadosSmtp() throws Exception {
        String[] resultados = {"INCIERTO", "RECHAZADO", "PARCIAL"};
        for (int caso = 0; caso < resultados.length; caso++) {
            Fixture f = new Fixture();
            f.requerimiento.setEstado(6); f.estadoPersistido = 6;
            if (caso == 0) f.errorSmtp = new java.io.IOException("Conexion SMTP incierta simulada.");
            if (caso == 1) f.errorSmtp = new com.sun.mail.smtp.SMTPSendFailedException(
                    "RCPT TO:<autorizacion@example.invalid>", 550, "Rechazo SMTP simulado", null,
                    new javax.mail.Address[0], new javax.mail.Address[] {new javax.mail.internet.InternetAddress("autorizacion@example.invalid")},
                    new javax.mail.Address[] {new javax.mail.internet.InternetAddress("invalida@example.invalid")});
            if (caso == 2) {
                java.lang.reflect.Constructor ctor = CotizacionPrestadorMailHelper.EnvioParcialException.class.getDeclaredConstructor(
                        new Class[] {Integer.TYPE, Integer.TYPE, Boolean.TYPE, Throwable.class});
                ctor.setAccessible(true);
                f.errorSmtp = (Exception) ctor.newInstance(new Object[] {Integer.valueOf(1), Integer.valueOf(3), Boolean.FALSE,
                        new javax.mail.SendFailedException("Parcial SMTP simulado")});
            }
            f.reintentarNotificacion(ID, "usuario-prueba", contexto());
            verificar(f.envios == 1 && f.cambios == 0 && "INCIERTO".equals(f.reservaEstado)
                    && resultados[caso].equals(f.reservaResultado) && !f.isCorreoConfirmado(),
                    "Resultado SMTP diferenciado, reserva bloqueada sin confirmar entrega: " + resultados[caso]);
            String visible = f.getAdvertenciaNotificacion();
            verificar(visible != null && visible.toLowerCase(Locale.ENGLISH).indexOf(caso == 2 ? "parte de" : caso == 1 ? "rechaz" : "confirmar") >= 0,
                    "El mensaje distingue rechazo, parcial e incertidumbre: " + resultados[caso]);
            f.errorSmtp = null;
            f.reintentarNotificacion(ID, "usuario-prueba", contexto());
            verificar(f.envios == 1 && f.cambios == 0, "Resultado SMTP no se reintenta automaticamente ni por segunda solicitud.");
        }
        aprobado("SMTP_TIPADO_RECHAZADO_PARCIAL_INCIERTO_SIN_REENVIO_AMBIGUO");
    }

    private static void probarPedidoHistoricoYAusencias() throws Exception {
        for (int caso = 0; caso < 9; caso++) {
            Fixture f = new Fixture(); f.prepararPedidoHistorico();
            f.requerimiento.setEstado(6); f.estadoPersistido = 6;
            DocumentoSimulado documento = f.documentos.get(Long.valueOf(811));
            byte[] historico = (byte[]) documento.contenido.clone();
            if (caso == 1 || caso == 3) f.entradasAusentes.add(Long.valueOf(811));
            if (caso == 2) documento.ausenteFisico = true;
            if (caso == 3) f.permisoCarpetaPedido = false;
            if (caso == 4) documento.permitido = false;
            if (caso == 5) documento.titulo = DocumentoLibraryComprasHelper.TITULO_PEDIDO_COTIZACION + " " + (ID + 1) + " prestador 92967 intento 1";
            if (caso == 6) documento.fallaLectura = true;
            if (caso == 7) f.pedidoConsultado.setDlFileUuid("uuid-otro");
            if (caso == 8) documento.contenido = "%PDF-".getBytes("ISO-8859-1");
            f.reintentarNotificacion(ID, "usuario-prueba", contexto());
            if (caso <= 2) {
                verificar(f.envios == 1 && f.cambios == 0 && f.generaciones == (caso == 0 ? 0 : 1),
                        "Historico valido se reutiliza; ausencia DL o fisica tipificada permite copia actual: " + caso);
                verificar((f.pedidoEnviado.getNombre().indexOf("copia_actual") >= 0) == (caso > 0),
                        "No presenta la reconstruccion como pedido historico.");
                verificar(Arrays.equals(historico, documento.contenido), "La preparacion no sobrescribe bytes historicos.");
            } else {
                verificar(f.envios == 0 && f.reservas == 0 && f.generaciones == 0,
                        "Permiso, identidad, sitio, infraestructura y contenido invalido no disparan regeneracion silenciosa: " + caso);
            }
            verificar(f.pedidoConsultado.getIntento().intValue() == 1 && f.pedidoConsultado.getDlFileEntryId().longValue() == 811L,
                    "No altera intento ni identidad de la asociacion historica.");
        }
        aprobado("PEDIDO_HISTORICO_VALIDO_Y_AUSENCIAS_TIPIFICADAS_SIN_OCULTAR_ERRORES");
    }

    /** Captura el LogFactory Jdk14 real; no agrega hooks a la clase productiva. */
    private static final class CapturaLog extends Handler {
        private final List<LogRecord> registros = new ArrayList<LogRecord>();
        public void publish(LogRecord registro) { if (registro.getLevel().intValue() >= Level.WARNING.intValue()) registros.add(registro); }
        public void flush() { }
        public void close() { }
    }

    private static void rechazoPreparacion(Fixture f, ThemeDisplay contexto, String causa) throws Exception {
        LOGS.registros.clear();
        Exception error = fallo(f, contexto, null);
        verificar(error instanceof NotificarAutorizacionCompraHelper.PreparacionAutorizacionException,
                "El rechazo anterior a iniciar la transaccion es identificable: " + error);
        verificar(f.cambios == 0 && f.estadoPersistido == 4 && f.reservas == 0 && f.envios == 0,
                "La preparacion fallida conserva RECLAMO_RP, sin reservar ni iniciar SMTP.");
        if (causa != null) {
            Throwable actual = error;
            while (actual != null && !causa.equals(actual.getMessage())) actual = actual.getCause();
            verificar(actual != null, "La excepcion conserva la causa original: " + causa);
        }
    }

    private static LogRecord incidenciaSmtp(Fixture f, ThemeDisplay contexto, String causa) throws Exception {
        LOGS.registros.clear();
        f.enviarAAutorizar(ID, "usuario-prueba", contexto);
        verificar(f.cambios == 1 && f.estadoPersistido == 6, "El correo no debe impedir ni revertir la transicion a PARA AUTORIZAR.");
        verificar(LOGS.registros.size() == 1, "La incidencia del correo se registra una vez y el metodo retorna normalmente.");
        LogRecord registro = LOGS.registros.get(0);
        verificar(registro.getLevel().intValue() >= Level.SEVERE.intValue(), "La incidencia se registra como error.");
        verificar(registro.getMessage().startsWith(LOG_SMTP_INCIERTO), "El log identifica el intento de envio y su resultado SMTP incierto.");
        verificar(registro.getThrown() instanceof Exception, "El log conserva la excepcion original para el diagnostico.");
        if (causa != null) {
            boolean encontrada = false;
            Throwable actual = registro.getThrown();
            for (int profundidad = 0; actual != null && profundidad < 20; profundidad++) {
                if (causa.equals(actual.getMessage())) { encontrada = true; break; }
                actual = actual.getCause();
            }
            verificar(encontrada, "El log conserva la causa original aunque la advertencia sea documental y segura.");
        }
        return registro;
    }
    private static Exception fallo(Fixture f, ThemeDisplay contexto, String mensaje) throws Exception {
        try { f.enviarAAutorizar(ID, "usuario-prueba", contexto); }
        catch (Exception error) {
            if (mensaje != null) verificar(mensaje.equals(error.getMessage()), "Mensaje esperado: " + mensaje + "; recibido: " + error.getMessage());
            return error;
        }
        throw new IllegalStateException("Debia rechazar el caso.");
    }
    static Contexto contexto() { return contexto(1L, 10136L, 501L, 501L); }
    private static Contexto contexto(long empresa, long grupo, long usuario, long checkerUsuario) {
        return new Contexto(empresa, grupo,
                (User) modelo(User.class, "getUserId", usuario),
                (PermissionChecker) modelo(PermissionChecker.class, "getUserId", checkerUsuario));
    }

    /** ThemeDisplay setters consultan servicios del portal; la frontera offline provee solo getters. */
    private static final class Contexto extends ThemeDisplay {
        private final long empresa;
        private final long grupo;
        private User usuario;
        private PermissionChecker checker;
        Contexto(long empresa, long grupo, User usuario, PermissionChecker checker) {
            this.empresa = empresa;
            this.grupo = grupo;
            this.usuario = usuario;
            this.checker = checker;
        }
        public long getCompanyId() { return empresa; }
        public long getScopeGroupId() { return grupo; }
        public User getUser() { return usuario; }
        public PermissionChecker getPermissionChecker() { return checker; }
    }

    private static Object modelo(final Class tipo, final String getter, final long valor) {
        return Proxy.newProxyInstance(tipo.getClassLoader(), new Class[] {tipo}, new InvocationHandler() {
            public Object invoke(Object proxy, Method metodo, Object[] argumentos) {
                if (getter.equals(metodo.getName())) return Long.valueOf(valor);
                if (tipo == PermissionChecker.class && "hasOwnerPermission".equals(metodo.getName())) return Boolean.FALSE;
                if (tipo == PermissionChecker.class && "hasPermission".equals(metodo.getName())) {
                    DocumentoSimulado documento = activo.documentos.get((Long) argumentos[2]);
                    verificar(documento != null && Long.valueOf(documento.grupo).equals(argumentos[0])
                            && DLFileEntry.class.getName().equals(argumentos[1]) && "VIEW".equals(argumentos[3]),
                            "Comprueba VIEW para la identidad DL antes de abrir el presupuesto.");
                    documento.vista = documento.permitido;
                    return Boolean.valueOf(documento.permitido);
                }
                if (metodo.getReturnType() == Boolean.TYPE) return Boolean.TRUE;
                if (metodo.getReturnType() == Long.TYPE) return Long.valueOf(0L);
                if (metodo.getReturnType() == Integer.TYPE) return Integer.valueOf(0);
                return null;
            }
        });
    }

    private static byte[] pdf(String texto) throws Exception {
        return pdf(texto, null);
    }

    private static byte[] pdf(String texto, String claveApertura) throws Exception {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document documento = new Document();
        PdfWriter writer = PdfWriter.getInstance(documento, salida);
        if (claveApertura != null) {
            writer.setEncryption(claveApertura.getBytes("ISO-8859-1"), "propietario".getBytes("ISO-8859-1"),
                    PdfWriter.ALLOW_PRINTING, PdfWriter.ENCRYPTION_AES_128);
        }
        documento.open();
        documento.add(new Paragraph(texto));
        documento.close();
        return salida.toByteArray();
    }

    private static byte[] png() throws Exception {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        BufferedImage imagen = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        imagen.setRGB(0, 0, 0x123456);
        ImageIO.write(imagen, "png", salida);
        return salida.toByteArray();
    }

    private static void verificar(boolean valor, String mensaje) {
        if (!valor) throw new IllegalStateException(mensaje);
        checks++;
    }
    private static void aprobado(String caso) { System.out.println("PASS " + caso); }

    private static final class Correo extends CotizacionPrestadorMailHelper {
        Multipart multipart(String cuerpo, AdjuntoOrdenMedica pedido, List<AdjuntoOrdenMedica> adjuntos) throws Exception {
            return construirMultipart(cuerpo, pedido.getContenido(), pedido.getNombre(), adjuntos);
        }
    }

    /** Patron de ComprasComparativaRecuperacionTest y ComprasDocumentosPermisoAltaTest. */
    static final class Fronteras implements InvocationHandler {
        private final ClassLoader portalAnterior = PortalClassLoaderUtil.getClassLoader();
        private final Field consultas = BusquedaRequerimientoCompraServiceUtil.class.getDeclaredField("instance");
        private final Field entradas = DLFileEntryLocalServiceUtil.class.getDeclaredField("_service");
        private final Field archivos = DLLocalServiceUtil.class.getDeclaredField("_service");
        private final Object consultasAnteriores;
        private final Object entradasAnteriores;
        private final Object archivosAnteriores;
        Fronteras() throws Exception {
            PortalClassLoaderUtil.setClassLoader(ComprasAutorizacionEmailTest.class.getClassLoader());
            consultas.setAccessible(true); entradas.setAccessible(true); archivos.setAccessible(true);
            consultasAnteriores = consultas.get(null); entradasAnteriores = entradas.get(null); archivosAnteriores = archivos.get(null);
            consultas.set(null, new Lecturas());
            entradas.set(null, Proxy.newProxyInstance(DLFileEntryLocalService.class.getClassLoader(),
                    new Class[] {DLFileEntryLocalService.class}, this));
            archivos.set(null, Proxy.newProxyInstance(DLLocalService.class.getClassLoader(),
                    new Class[] {DLLocalService.class}, this));
        }
        void close() throws Exception {
            consultas.set(null, consultasAnteriores); entradas.set(null, entradasAnteriores); archivos.set(null, archivosAnteriores);
            activo = null;
            PortalClassLoaderUtil.setClassLoader(portalAnterior);
        }
        public Object invoke(Object proxy, Method metodo, Object[] argumentos) throws Throwable {
            String nombre = metodo.getName();
            DocumentoSimulado documento = null;
            if ("getDLFileEntry".equals(nombre)) {
                if (activo.entradasAusentes.contains((Long) argumentos[0])) throw new com.liferay.portlet.documentlibrary.NoSuchFileEntryException("Registro DL simulado ausente.");
                documento = activo.documentos.get((Long) argumentos[0]);
            }
            else if ("getFileEntry".equals(nombre) || "getFileAsStream".equals(nombre)) {
                int indice = "getFileEntry".equals(nombre) ? 1 : 2;
                for (DocumentoSimulado candidato : activo.documentos.values()) {
                    if (candidato.nombre.equals(argumentos[indice])) { documento = candidato; break; }
                }
            } else throw new UnsupportedOperationException("Frontera DL inesperada: " + nombre);
            if (documento == null) throw new com.liferay.portal.SystemException("Documento DL simulado no encontrado.");
            activo.validarEstadoLectura();
            if ("getFileAsStream".equals(nombre)) {
                verificar(argumentos.length == 4 && Long.valueOf(documento.empresa).equals(argumentos[0])
                        && Long.valueOf(documento.carpeta).equals(argumentos[1])
                        && Double.valueOf(2.5D).equals(argumentos[3]) && documento.vista,
                        "La lectura conserva empresa, carpeta, version vigente y VIEW previo.");
                if (documento.fallaLectura) throw new com.liferay.portal.SystemException("Fallo DL segundo presupuesto simulado.");
                if (documento.ausenteFisico) throw new com.liferay.documentlibrary.NoSuchFileException("Archivo fisico simulado ausente.");
                documento.leido = true;
                return new ByteArrayInputStream(documento.contenido);
            }
            return documento.entry;
        }
    }

    private static final class Lecturas extends ConfiguracionComprasDatosFixture {
        public List<RequerimientoCompraPresupuesto> listarPresupuestos(int id) throws Exception {
            activo.validarEstadoLectura();
            verificar(id == ID, "Lista cotizaciones del mismo requerimiento.");
            activo.listados++;
            activo.eventos.add("presupuestos");
            if (activo.fallaListado) throw new Exception("Listado de presupuestos simulado.");
            return activo.presupuestos;
        }
    }

    private static final class DocumentoSimulado implements InvocationHandler {
        final DLFileEntry entry;
        final long id;
        final long carpeta = 600L;
        final String nombre;
        final String uuid;
        final String nombreOriginal;
        long empresa = 1L;
        long grupo = 10136L;
        byte[] contenido;
        boolean permitido = true;
        boolean vista;
        boolean leido;
        boolean fallaLectura;
        boolean ausenteFisico;
        String titulo;
        DocumentoSimulado(RequerimientoCompraPresupuesto p, byte[] bytes) {
            id = p.getDlFileEntryId().longValue(); nombre = p.getNombrePersistido();
            uuid = p.getDlFileUuid(); nombreOriginal = p.getNombreOriginal(); contenido = bytes;
            entry = (DLFileEntry) Proxy.newProxyInstance(DLFileEntry.class.getClassLoader(), new Class[] {DLFileEntry.class}, this);
        }
        AdjuntoOrdenMedica adjuntoEsperado() { return new AdjuntoOrdenMedica(contenido, nombreOriginal, "application/pdf"); }
        public Object invoke(Object proxy, Method metodo, Object[] argumentos) throws Throwable {
            String n = metodo.getName();
            if ("getCompanyId".equals(n)) return Long.valueOf(empresa);
            if ("getGroupId".equals(n)) return Long.valueOf(grupo);
            if ("getFileEntryId".equals(n)) return Long.valueOf(id);
            if ("getFolderId".equals(n)) return Long.valueOf(carpeta);
            if ("getName".equals(n)) return nombre;
            if ("getUuid".equals(n)) return uuid;
            if ("getTitle".equals(n)) return titulo != null ? titulo : WebKeysCompras.getPrefijoDocumentoRequerimientoCompra(ID) + nombreOriginal;
            if ("getDescription".equals(n)) return "";
            if ("getSize".equals(n)) return Integer.valueOf(contenido.length);
            if ("getVersion".equals(n)) return Double.valueOf(2.5D);
            if ("getUserId".equals(n)) return Long.valueOf(501L);
            throw new UnsupportedOperationException("Modelo DL inesperado: " + n);
        }
    }

    static final class Fixture extends NotificarAutorizacionCompraHelper {
        RequerimientoCompra requerimiento = new RequerimientoCompra();
        RequerimientoCompraReclamoPrestacional relacion = new RequerimientoCompraReclamoPrestacional();
        Map<String, String> configuracion = new HashMap<String, String>();
        List<String> eventos = new ArrayList<String>();
        AdjuntoOrdenMedica pedido;
        List<AdjuntoOrdenMedica> adjuntos = new ArrayList<AdjuntoOrdenMedica>();
        List<AdjuntoOrdenMedica> ordenesAdjuntos = new ArrayList<AdjuntoOrdenMedica>();
        AdjuntoOrdenMedica pedidoEnviado;
        List<AdjuntoOrdenMedica> adjuntosEnviados;
        String[] destinos;
        String asunto;
        String cuerpo;
        boolean pedidoProductivo;
        boolean fallaGeneracion;
        List<Map<String, Object>> filasJasper;
        boolean adjuntosProductivos;
        boolean ordenesProductivas;
        boolean fallaComparativaConsulta;
        boolean fallaComparativaGeneracion;
        byte[] comparativaGenerada;
        boolean fallaFicha;
        boolean cambioDurantePreparacion;
        boolean permisoCarpetaPedido = true;
        List<Long> entradasAusentes = new ArrayList<Long>();
        int comparativasGeneradas;
        int fichasGeneradas;
        DLFileEntry comparativaEntrada;
        List<RequerimientoCompraPresupuesto> ordenesDocumentos = new ArrayList<RequerimientoCompraPresupuesto>();
        boolean fallaConsultaPedido;
        boolean fallaRegistro;
        int generaciones;
        int reservas;
        int casoJdbc = -1;
        String tokenEsperado = "token-prueba";
        String reservaEstado;
        String reservaResultado;
        String huella = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        List<Map<String, Object>> relacionesRp = new ArrayList<Map<String, Object>>();
        List<RequerimientoCompraComparativa> cotizaciones = new ArrayList<RequerimientoCompraComparativa>();
        byte[] pdfGenerado;
        Map<String, Object> datosPedido;
        ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPedidoCotizacion pedidoConsultado;
        int cambios;
        int envios;
        int preparacionesMime;
        int estadoPersistido = 4;
        int estadoLectura;
        void validarEstadoLectura() {
            verificar(estadoPersistido == estadoLectura,
                    "Toda lectura documental corresponde al estado persistido al iniciar la operacion.");
        }
        public void enviarAAutorizar(int id, String usuario, ThemeDisplay contexto) throws Exception {
            estadoLectura = estadoPersistido;
            super.enviarAAutorizar(id, usuario, contexto);
        }
        public void reintentarNotificacion(int id, String usuario, ThemeDisplay contexto) throws Exception {
            estadoLectura = estadoPersistido;
            super.reintentarNotificacion(id, usuario, contexto);
        }
        boolean fallaPedido;
        boolean fallaAdjuntos;
        boolean fallaCambio;
        boolean confirmacionCommitPerdida;
        boolean fallaSmtp;
        Exception errorSmtp;
        boolean fallaListado;
        int listados;
        List<RequerimientoCompraPresupuesto> presupuestos = new ArrayList<RequerimientoCompraPresupuesto>();
        Map<Long, DocumentoSimulado> documentos = new HashMap<Long, DocumentoSimulado>();
        final Exception errorCambio = new Exception("Fallo de persistencia simulado.");
        final Exception errorDuplicado = new Exception("La transicion ya fue procesada.");

        Fixture() throws Exception {
            activo = this;
            requerimiento.setId(Integer.valueOf(ID));
            requerimiento.setEstado(4);
            RequerimientoCompraDetalle detalle = new RequerimientoCompraDetalle();
            detalle.setId(Integer.valueOf(1)); detalle.setIdRequerimientoCompra(ID);
            detalle.setIdPrestador(Integer.valueOf(92967)); detalle.setCantidad(Integer.valueOf(1));
            detalle.setDescripcionItem("Prestacion de prueba");
            detalle.setPrecioUnitarioEstimado(new java.math.BigDecimal("123.45"));
            List<RequerimientoCompraDetalle> detalles = new ArrayList<RequerimientoCompraDetalle>();
            detalles.add(detalle); requerimiento.setDetalles(detalles);
            Map<String, Object> filaRp = new HashMap<String, Object>();
            filaRp.put("estado", WebKeysCompras.VINCULO_RECLAMO_VINCULADO);
            filaRp.put("id", Integer.valueOf(68180)); filaRp.put("rp_id", Integer.valueOf(68180));
            filaRp.put("baja", null); filaRp.put("vinculo_baja", null); relacionesRp.add(filaRp);
            requerimiento.setSectorDescripcion("PRESTACIONES MEDICAS");
            requerimiento.setRequiereAfiliado(true);
            requerimiento.setAfiliadoApellido("Apellido");
            requerimiento.setAfiliadoNombre("Nombre");
            requerimiento.setAfiliadoDocumentoTipo("DU");
            requerimiento.setAfiliadoDocumentoNro("12345678");
            requerimiento.setAfiliadoLocalidad("Localidad");
            requerimiento.setAfiliadoProvincia("Provincia");
            relacion.setIdRequerimientoCompra(ID);
            relacion.setIdReclamoPrestacional(Integer.valueOf(68180));
            relacion.setEstado(WebKeysCompras.VINCULO_RECLAMO_VINCULADO);
            configuracion.put(DESTINO, "autorizacion@example.invalid, suplente@example.invalid; tercera@example.invalid");
            configuracion.put(REDIRECCION, "false");
            configuracion.put("COMPRAS_ESTADOS_ENVIO", "PENDIENTE=PENDIENTE;ENVIADO=ENVIADO;COTIZADO=COTIZADO");
            pedido = new AdjuntoOrdenMedica(pdf("Pedido de presupuesto"), "RequerimientoCompra_1376.pdf", "application/pdf");
            adjuntos.add(new AdjuntoOrdenMedica(pdf("Comparativa"), "68180-ComparativaCompra_1376.pdf", "application/pdf"));
            adjuntos.add(new AdjuntoOrdenMedica(pdf("Ficha imprimible del RP"), "RP 68180.pdf", "application/pdf"));
            ordenesAdjuntos.add(new AdjuntoOrdenMedica(png(), "orden_medica_1.png", "image/png"));
            ordenesAdjuntos.add(new AdjuntoOrdenMedica(pdf("Segunda orden medica"), "orden_medica_2.pdf", "application/pdf"));
            ordenesAdjuntos.add(new AdjuntoOrdenMedica(pdf("Tercera orden medica"), "orden_medica_3.pdf", "application/pdf"));
            agregarPresupuesto(701L, 2624, "Cotizacion proveedor A (1).pdf");
            agregarPresupuesto(702L, 92967, "Presupuesto proveedor B - noviembre.pdf");
            RequerimientoCompraComparativa cotizacion = new RequerimientoCompraComparativa();
            cotizacion.setIdComparativa(1); cotizacion.setIdRequerimiento(ID); cotizacion.setIdPrestador(2624); cotizaciones.add(cotizacion);
            cotizacion = new RequerimientoCompraComparativa();
            cotizacion.setIdComparativa(2); cotizacion.setIdRequerimiento(ID); cotizacion.setIdPrestador(92967); cotizaciones.add(cotizacion);
        }
        private void agregarPresupuesto(long id, int prestador, String nombre) throws Exception {
            RequerimientoCompraPresupuesto p = new RequerimientoCompraPresupuesto();
            p.setIdRequerimientoPresupuesto(Integer.valueOf((int) id));
            p.setIdRequerimiento(Integer.valueOf(ID));
            p.setTipoDocumento(Integer.valueOf(RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_PRESUPUESTO));
            p.setIdPrestador(Integer.valueOf(prestador));
            p.setNombreOriginal(nombre);
            p.setNombrePersistido("cotizacion-" + id + ".pdf");
            p.setDlGroupId(Long.valueOf(10136L));
            p.setDlFolderId(Long.valueOf(600L));
            p.setDlFileEntryId(Long.valueOf(id));
            p.setDlFileUuid("uuid-" + id);
            presupuestos.add(p);
            documentos.put(Long.valueOf(id), new DocumentoSimulado(p, pdf("Presupuesto del prestador " + prestador)));
        }
        org.json.JSONObject versionAplicada;
        protected RequerimientoCompra obtenerRequerimiento(int id) { return requerimiento; }
        protected List<RequerimientoCompraPresupuesto> obtenerPresupuestos(int id) throws Exception {
            if (versionAplicada != null) {
                RequerimientoCompraComparativaHelper.presupuestoAplicado(requerimiento, versionAplicada.toString());
            }
            return BusquedaRequerimientoCompraServiceUtil.listarPresupuestos(id);
        }
        protected String obtenerHuellaPreparacion(int id) { return huella; }
        protected List<Map<String, Object>> obtenerRelacionesRp(int id) { return relacionesRp; }
        protected List<RequerimientoCompraComparativa> obtenerCotizaciones(int id) { return cotizaciones; }
        protected String getConfiguracion(String clave) { return configuracion.get(clave); }
        protected CotizacionPrestadorMailHelper.EnvioPreparado prepararCorreo(final String[] destinos,
                final String asunto, final String cuerpo, final AdjuntoOrdenMedica pedido,
                final List<AdjuntoOrdenMedica> adjuntos) throws Exception {
            validarEstadoLectura();
            preparacionesMime++;
            new Correo().multipart(cuerpo, pedido, adjuntos);
            return new CotizacionPrestadorMailHelper.EnvioPreparado() {
                public void enviar() throws Exception {
                    enviarCorreo(destinos, asunto, cuerpo, pedido, adjuntos);
                }
            };
        }
        protected RequerimientoCompraReclamoPrestacional obtenerRelacion(int id) { return relacion; }
        protected AdjuntoOrdenMedica recuperarPedido(int id, ThemeDisplay contexto) throws Exception {
            eventos.add("pedido");
            if (fallaPedido) throw new Exception("Fallo DL pedido simulado.");
            return pedidoProductivo ? super.recuperarPedido(id, contexto) : pedido;
        }
        protected List<AdjuntoOrdenMedica> recuperarOrdenes(int id, ThemeDisplay contexto) throws Exception {
            eventos.add("ordenes");
            return ordenesProductivas ? super.recuperarOrdenes(id, contexto) : ordenesAdjuntos;
        }
        protected List<RequerimientoCompraPresupuesto> obtenerOrdenes(int id) { return ordenesDocumentos; }
        protected DLFileEntry obtenerComparativa(int id, int rp, long group) throws Exception {
            if (fallaComparativaConsulta) throw new com.liferay.portal.SystemException("Infraestructura comparativa simulada.");
            return comparativaEntrada;
        }
        protected byte[] generarFichaRp(int rp) throws Exception {
            fichasGeneradas++;
            if (fallaFicha) throw new Exception("Fallo Jasper ficha RP simulado.");
            verificar(rp == relacion.getIdReclamoPrestacionalInt(), "Ficha generada sobre el RP ya vinculado.");
            return pdf("Ficha del RP " + rp);
        }
        protected byte[] generarComparativaActual(int id) throws Exception {
            comparativasGeneradas++;
            if (fallaComparativaGeneracion) throw new IllegalArgumentException("Guarde la comparativa antes de imprimir.");
            if (cotizaciones.isEmpty()) throw new RequerimientoCompraComparativaHelper.SinComparativaGuardadaException("Sin comparativa estructurada.");
            comparativaGenerada = pdf("Comparativa actual de prueba");
            return comparativaGenerada;
        }
        protected void validarCarpetaPedidoAusente(ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPedidoCotizacion pedido, ThemeDisplay contexto) throws Exception {
            if (!permisoCarpetaPedido) throw new com.liferay.portal.security.auth.PrincipalException("Sin VIEW sobre carpeta del pedido.");
        }
        private void prepararPedidoHistorico() throws Exception {
            pedidoProductivo = true;
            agregarPresupuesto(811L, 92967, "pedido_historico.pdf");
            RequerimientoCompraPresupuesto documento = presupuestos.remove(presupuestos.size() - 1);
            pedidoConsultado = new ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPedidoCotizacion();
            pedidoConsultado.setIdRequerimiento(Integer.valueOf(ID)); pedidoConsultado.setIdPrestador(Integer.valueOf(92967));
            pedidoConsultado.setIntento(Integer.valueOf(1)); pedidoConsultado.setDlGroupId(documento.getDlGroupId());
            pedidoConsultado.setDlFolderId(documento.getDlFolderId()); pedidoConsultado.setDlFileEntryId(documento.getDlFileEntryId());
            pedidoConsultado.setDlFileUuid(documento.getDlFileUuid()); pedidoConsultado.setNombrePersistido(documento.getNombrePersistido());
            pedidoConsultado.setNombreOriginal(documento.getNombreOriginal());
            documentos.get(Long.valueOf(811)).titulo = DocumentoLibraryComprasHelper.TITULO_PEDIDO_COTIZACION + " " + ID + " prestador 92967 intento 1";
            pedidoConsultado.setTitulo(documentos.get(Long.valueOf(811)).titulo);
        }
        private void prepararAdjuntosProductivos() throws Exception {
            adjuntosProductivos = true; ordenesProductivas = true;
            requerimiento.getDetalles().get(0).setIdPrestacion(Integer.valueOf(123));
            for (int i = 0; i < cotizaciones.size(); i++) {
                RequerimientoCompraComparativaDetalle detalle = new RequerimientoCompraComparativaDetalle();
                detalle.setIdDetalle(100 + i); detalle.setIdPrestacion(123); detalle.setCantidad(Integer.valueOf(1));
                detalle.setImporteUnitario(new java.math.BigDecimal("123.45")); detalle.setSubtotal(new java.math.BigDecimal("123.45"));
                List<RequerimientoCompraComparativaDetalle> detalles = new ArrayList<RequerimientoCompraComparativaDetalle>();
                detalles.add(detalle); cotizaciones.get(i).setDetalles(detalles);
            }
            agregarPresupuesto(801L, 92967, "ComparativaCompra_1376.pdf"); presupuestos.remove(presupuestos.size() - 1);
            DocumentoSimulado comparativa = documentos.get(Long.valueOf(801));
            comparativa.titulo = "68180-ComparativaCompra_1376"; comparativaEntrada = comparativa.entry;
            agregarPresupuesto(802L, 92967, "orden_medica_original.pdf");
            RequerimientoCompraPresupuesto orden = presupuestos.remove(presupuestos.size() - 1);
            orden.setTipoDocumento(Integer.valueOf(RequerimientoCompraPresupuesto.TIPO_DOCUMENTO_ORDEN_MEDICA));
            orden.setIdPrestador(null); orden.setFechaDocumento(new Date()); orden.setTitulo(WebKeysCompras.TITULO_ORDEN_MEDICA);
            documentos.get(Long.valueOf(802)).titulo = WebKeysCompras.TITULO_ORDEN_MEDICA + " " + ID + " original";
            ordenesDocumentos.add(orden);
        }
        protected List<AdjuntoOrdenMedica> recuperarAdjuntos(int id, RequerimientoCompraReclamoPrestacional vinculo, ThemeDisplay contexto) throws Exception {
            eventos.add("adjuntos");
            if (fallaAdjuntos) throw new Exception("Fallo DL adjuntos simulado.");
            if (cambioDurantePreparacion) huella = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
            return adjuntosProductivos ? super.recuperarAdjuntos(id, vinculo, contexto) : adjuntos;
        }
        protected ar.com.ospim.compras.requerimientos.beans.RequerimientoCompraPedidoCotizacion obtenerPedidoAdjudicado(int id) throws Exception {
            if (fallaConsultaPedido) throw new Exception("Fallo JDBC simulado.");
            return pedidoConsultado;
        }
        protected Map<String, Object> obtenerContextoPedidoAutorizacion(int id) { return datosPedido; }
        protected List<Map<String, Object>> obtenerFilasPedidoActual(int id) {
            verificar(id == ID && estadoPersistido == 4, "El Jasper se prepara con el requerimiento en origen.");
            return filasJasper;
        }
        protected byte[] generarPedidoActual(int id) throws Exception {
            generaciones++;
            if (filasJasper != null) return super.generarPedidoActual(id);
            if (fallaGeneracion) throw new Exception("Fallo Jasper simulado.");
            return pdfGenerado != null ? pdfGenerado : pdf("Copia actual del requerimiento");
        }
        protected String reservarNotificacion(final int id, final String usuario) throws Exception {
            if (casoJdbc >= 0) {
                tokenEsperado = ComprasCorreccionJavaTransaccionTest.probarReservaEnTransaccion(requerimiento,
                        casoJdbc, new ComprasCorreccionJavaTransaccionTest.OperacionReserva() {
                    public String ejecutar() throws Exception {
                        return Fixture.super.reservarNotificacion(id, usuario);
                    }
                });
                estadoPersistido = requerimiento.getEstado();
                reservaEstado = "ENVIANDO";
                return tokenEsperado;
            }
            validarPreparacionVigente(requerimiento, relacionesRp, huella);
            if (reservaEstado != null) throw new Exception("Reserva ya existente.");
            if (fallaCambio) throw errorCambio;
            if (estadoPersistido == 4) {
                estadoPersistido = 6;
                requerimiento.setEstado(6);
                cambios++;
            }
            eventos.add("commit");
            reservas++;
            reservaEstado = "ENVIANDO";
            if (confirmacionCommitPerdida) throw new java.sql.SQLException("Se perdio la respuesta de commit.");
            return "token-prueba";
        }
        protected void finalizarNotificacion(int id, String token, String estado) throws Exception {
            finalizarNotificacion(id, token, estado, "ENVIADO".equals(estado) ? "ACEPTADO" : "INCIERTO");
        }
        protected void finalizarNotificacion(int id, String token, String estado, String resultado) throws Exception {
            verificar(tokenEsperado.equals(token) && "ENVIANDO".equals(reservaEstado), "Solo finaliza reserva propia en curso.");
            if (fallaRegistro) throw new Exception("Fallo registro simulado.");
            reservaEstado = estado;
            reservaResultado = resultado;
        }
        protected void cambiarEstado(int id, String usuario) throws Exception {
            eventos.add("cambiar");
            if (fallaCambio) throw errorCambio;
            if (estadoPersistido == 6) throw errorDuplicado;
            estadoPersistido = 6;
            requerimiento.setEstado(6);
            cambios++;
        }
        protected void enviarCorreo(String[] destinatarios, String titulo, String cuerpo, AdjuntoOrdenMedica documentoPedido, List<AdjuntoOrdenMedica> documentos) throws Exception {
            verificar(estadoPersistido == 6 && "ENVIANDO".equals(reservaEstado),
                    "SMTP empieza una vez confirmados el estado y la reserva.");
            eventos.add("correo");
            envios++;
            destinos = destinatarios;
            asunto = titulo;
            this.cuerpo = cuerpo;
            pedidoEnviado = documentoPedido;
            adjuntosEnviados = documentos;
            if (fallaSmtp) throw new Exception("detalle interno SMTP que no debe mostrarse");
            if (errorSmtp != null) throw errorSmtp;
        }
    }
}
