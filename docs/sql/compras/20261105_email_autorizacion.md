# Compras: correo al enviar el RP a autorizar

Para enviar un requerimiento con RP a PARA AUTORIZAR, el operador necesita
el rol COTIZAR_COMPRAS. El portal prepara y valida los siguientes adjuntos
antes de cambiar el estado del requerimiento.

- Pedido de presupuesto del prestador adjudicado y del intento vigente,
  conservado en Document Library: RequerimientoCompra_{idCompra}.pdf.
- Comparativa asociada al RP en Document Library, en su version actual:
  {idRP}-ComparativaCompra_{idCompra}.pdf.
- Ficha imprimible del RP generada con el reporte Jasper vigente: RP {idRP}.pdf.
- Todas las ordenes medicas activas de la compra, con sus nombres y formatos originales.
- Todos los presupuestos PDF activos cargados en la grilla Cotizaciones, de todos
  los prestadores, conservando sus nombres y bytes originales. No se adjunta OC.

La ficha PDF corresponde a la aclaracion funcional del 05/11/2026.
No se adjuntan otros archivos de la pestana Imagenes del RP.
El asunto reproduce el formato del correo de referencia, con los datos
vigentes del afiliado y de la compra, sin prefijo de reenvio:

    RP:{idRP}-{APELLIDO NOMBRE}-DU:{documento}-{LOCALIDAD}-{PROVINCIA}-ID:{idCompra}-COMPARATIVA

Los campos faltantes se muestran como S/D. Los controles y saltos de linea
se retiran del asunto. El cuerpo informa el envio a autorizar y la lista
de documentos, sin copiar firmas, direcciones o destinatarios del ejemplo.
Comienza con "Se envía a autorizar el requerimiento de compra Nro. " seguido
del ID y el RP; no incluye la linea Usuario ni el nombre de quien opera.

## Configuracion

La migracion 20261105_email_autorizacion.sql agrega COMPRAS_EMAIL_AUTORIZACION
con valor vacio, por pedido funcional. Es repetible y conserva cualquier valor
ya configurado; aborta ante claves duplicadas. Esta entrega prepara el script,
no lo aplica a una base de datos ni cambia direcciones reales.

Completar el destinatario en SystemConfig para habilitar el aviso por correo.
Admite una o varias direcciones separadas por punto y coma o coma.
Como cotizacion, ignora elementos vacios entre separadores, incluido el punto
y coma final. Exige al menos una direccion valida y sigue rechazando cualquier
direccion no vacia invalida o saltos de linea. Esto aplica tambien al destino QA.
Si la lista efectiva está vacía o contiene una dirección inválida, la
preparación falla y el requerimiento conserva su estado de origen.

Se reutilizan SMTP, remitente y credenciales del correo de cotizaciones de
Compras. Se respeta REQUERIMIENTO_REDIRECCION_QA_HABILITADA; si esta habilitada,
REQUERIMIENTO_EMAIL_QA reemplaza los destinos y tambien se valida estrictamente.
No se agregan las copias de cotizacion a esta notificacion de autorizacion.
Si GMAIL_SIZE_VALIDO_ADJUNTOS tiene un valor, se valida la suma de los bytes de
los adjuntos antes de enviar el correo, segun la convencion de Autorizaciones.
El limite no incluye la sobrecarga MIME ni reemplaza las restricciones del SMTP.

## Errores y concurrencia

El portal verifica la identidad del documento en Document Library, la empresa,
el sitio y el permiso VIEW antes de leer los bytes. Las órdenes médicas y los
presupuestos de los prestadores deben estar disponibles y ser válidos. Cuando
falta el pedido histórico del adjudicado, o falta la comparativa archivada,
el portal puede generar una copia actual si los datos permiten reconstruirla.
La copia se identifica en el aviso. Los originales históricos que contienen
datos inválidos se informan al operador.

Para el pase inicial, un error de documentos, destinatarios, configuración,
tamaño o generación de los adjuntos deja el requerimiento en RECLAMO (RP).
El operador puede corregir la causa y volver a enviarlo a autorizar.

La transacción relee el requerimiento y el RP bajo bloqueo, verifica los datos
y las versiones de los documentos preparados y guarda el pase a PARA AUTORIZAR
junto con la reserva ENVIANDO. SMTP se invoca después del commit. Si la
aplicación pierde la confirmación del commit, corresponde consultar el estado
del requerimiento y la reserva antes de decidir cualquier reintento.

Una vez confirmado el pase, el resultado SMTP se registra por separado. El
estado ENVIADO con resultado ACEPTADO acredita la aceptación del servidor SMTP.
Los resultados PARCIAL, RECHAZADO o INCIERTO quedan bajo una reserva INCIERTO.
Una reserva ENVIANDO también bloquea otro envío. Estas situaciones requieren
verificar el resultado anterior y conservan el requerimiento en PARA AUTORIZAR.

Para avisos anteriores pendientes, el botón Reintentar aviso de autorización
requiere un requerimiento activo en PARA AUTORIZAR, su RP vinculado, el permiso
para cotizar y la confirmación del operador. El reintento prepara el aviso y
solo lo envía si puede reservarlo. El estado del requerimiento se conserva.

RRHH y Sistemas mantienen su circuito de autorización sin RP y sin este correo.

## Referencias legacy

- Liquidaciones: EditarOrdenesPagoOspimAction.processAction (guardado, correo posterior,
  destinatario faltante registrado en log y respuesta exitosa habitual), y
  SalvarUploadOrdenPagoFarmaciaOspimAction.enviaMailsTransferencias.
- Caller de esa referencia: OrdenPago.enviarMailTransferenciaBCC delega al envio
  desatendido; los problemas SMTP no modifican el resultado de la operacion.
- PreAutorizacionAction.enviarCorreoAutorizacion: solo referencia de adjuntos/SystemConfig.
- DescargarDocumentoCompraReclamoAction.descargarComparativa y descargarPedidoCotizacion:
  identidad DL, company/site, permiso VIEW y lectura segura.
- PdfServlet.generaRptReclamoPrestacional: plantilla y parametros de la ficha RP.
- CotizacionPrestadorMailHelper: transporte SMTP y construccion MIME de Compras.

## Validacion

Ejecutar test/compras/autorizacion_email_test.ps1 con Java 8 source/target 1.5.
Comprueba MIME real, documentos multiples, asunto, configuracion/QA, contexto,
relacion, secuencia de operaciones, limites y fallos de datos/persistencia/SMTP.
La recuperacion de presupuestos usa la misma lista activa de la grilla, verifica
identidad DL, empresa, sitio, VIEW y PDF antes de agregarlos al MIME y al limite.
El numero de adjuntos varia con las ordenes medicas y los presupuestos cargados.
Las fronteras de datos, DL y SMTP se simulan; no demuestra entrega real ni
persistencia en base de datos. El mismo script ejecuta tambien la clase existente
ComprasAutorizadorPermisosTest para la regresion de reglas y transiciones.

PRUEBA UI MANUAL PENDIENTE: no habia listener de Tomcat en 8080 ni una sesion
local autenticada durante la revision del 11/11/2026. Quedan pendientes el build completo,
la instalacion de la clave, la prueba de la ficha Jasper con datos reales y
el envio SMTP con un destinatario configurado.
