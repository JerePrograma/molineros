# Compras: PDF de presupuestos y dependencia de cifrado

Fecha: 2026-11-19. Checkout: C:\wsmolineros\ext.
Repositorio: https://github.com/JerePrograma/molineros.git. Rama: main.
HEAD inicial y final: 8a1ed0f4f5e4d98c7ce2c5dee4b66ef0245b6853.

## Resultado y limite

Correccion local implementada y probada. No esta instalada en el Tomcat activo.
PRUEBA UI MANUAL PENDIENTE: faltan instalacion, reinicio y recorrido del 33.
No se acredita que el correo del 33 se haya enviado ni que el incidente este
resuelto en la instancia. No se modificaron datos ni se envio correo real.

La sesion permite escribir en el checkout pero no en el runtime de Tomcat.
.git esta en solo lectura: git fetch origin --prune fallo al abrir FETCH_HEAD.
git ls-remote tambien fallo por falta de conectividad del proceso a GitHub.
Se verifico por el conector GitHub que main remoto sigue en el SHA indicado,
igual a HEAD y origin/main locales. No se creo commit ni se hizo push.
Existen cambios previos superpuestos en build.xml, el helper y su prueba;
se preservaron sin prepararlos ni incluirlos en un commit ajeno.

## Causa y reproduccion

El log del requerimiento 33 identifica 67167-42.pdf durante la recuperacion
de presupuestos. PdfReader entra en la lectura de cifrado y PdfEncryption
no encuentra org.bouncycastle.asn1.ASN1OctetString.

En la instalacion local, iText-2.1.5.jar esta en Tomcat/lib/ext y
bcprov-jdk15-1.38.jar en ROOT/WEB-INF/lib. El cargador compartido de iText
no puede resolver clases del cargador hijo del portal. La prueba aislada
con los JAR instalados reprodujo el mismo NoClassDefFoundError; al dar ambos
JAR al cargador compartido, PdfEncryption se inicializo correctamente.

Habia otra condicion independiente: el helper rechazaba cualquier resultado
isEncrypted(), incluidos documentos que abren sin clave y solo restringen
impresion o edicion. Una regresion con un presupuesto AES de dos paginas,
sin clave de apertura, fallo antes de la correccion con el mensaje de PDF
protegido y paso despues. Falta inspeccionar el archivo real del 33.

## Implementacion y contratos

| Archivo | Cambio propio |
| --- | --- |
| build-parent.xml | Deploy copia el bcprov existente al directorio global y lo excluye de ambas copias al portal. |
| build.xml | Produccion entrega ROOT.war sin bcprov y el JAR aparte en lib/ext, siguiendo el empaquetado QA previo. Conserva ROOT.war en la raiz para el procedimiento existente. |
| DocumentoLibraryComprasHelper.java | Tras abrir el PDF sin clave, valida estructura, paginas y streams aunque tenga restricciones de edicion. |
| test/compras/ComprasAutorizacionDocumentosTest.java | AES/RC4 sin clave aceptados y bytes conservados; clave de apertura rechazada; proveedor visible/invisible probado. |
| test/compras/pdf_dependencias_test.ps1 | Ejecuta ambos empaquetados sobre staging sintetico y verifica WAR, JAR, hash y clases; inspecciona estaticamente el deploy local. |

Referencia interna: validarPdfParaCorreoAutorizacion, en el helper de
Document Library de Compras. Se reutiliza la apertura y lectura completa
existente; solo se elimina el rechazo basado exclusivamente en isEncrypted.
Referencia de empaquetado: empaquetar-war-qa existente en build.xml.

No se proporciona ninguna clave, no se modifica el cifrado del archivo,
no se reescribe el original y no se omiten los errores de lectura.
Los PDFs que exigen clave, los truncados, sin paginas o que requieren
reconstruccion estructural siguen rechazados. Se conserva la rama previa
para ordenes medicas originales, que tiene otro contrato de validacion.

El cambio no modifica estados, permisos, tokens, reserva de notificacion,
idempotencia, destinatarios ni transporte SMTP. El correo sigue incluyendo
todos los presupuestos, no solo el del adjudicado. Un fallo en preparar el
aviso no revierte la transicion de estado previamente confirmada.

## Pruebas ejecutadas

JDK: C:\Program Files\Java\jdk1.8.0_251.
Ant: C:\wsmolineros\tools\apache-ant-1.10.17.
Pruebas focalizadas compiladas con encoding ISO-8859-1, source/target 1.5.

| Comando / entrada | Resultado |
| --- | --- |
| test/compras/autorizacion_email_test.ps1 -EvidenceName 20261119-pdf-presupuesto-antes | javac=0; regresion documental falla, java=1, por rechazo del AES legible. |
| test/compras/autorizacion_email_test.ps1 -EvidenceName 20261119-pdf-presupuesto-despues | javac=0; todas las pruebas java=0. |
| ComprasAutorizacionEmailTest | 1739 comprobaciones aprobadas. |
| ComprasAutorizadorPermisosTest | 338 comprobaciones aprobadas. |
| ComprasAutorizacionReservaJdbcTest | 186 comprobaciones aprobadas, JDBC simulado. |
| ComprasAutorizacionRecuperacionActionTest | 161 comprobaciones aprobadas. |
| ComprasAutorizacionDocumentosTest | 64 comprobaciones aprobadas, PDF/imagen reales sinteticos y cargadores aislados. |
| test/compras/pdf_dependencias_test.ps1 -EvidencePath output/pdf-dependencias-20261119 | exit=0; targets reales de empaquetado QA/produccion y comprobaciones ZIP/JAR/hash aprobadas. |
| ant -f ext-service/build.xml compile | exit=0. |
| ant -f ext-impl/build.xml compile | exit=0. |
| ant -f ext-web/build.xml compile | exit=0. |
| git diff --check -- rutas afectadas | exit=0. |
| git diff --check global | exit=2 por whitespace previo en rutas ajenas; detalle en output/pdf-dependencias-20261119/diff-global.log. |

Total de comprobaciones Java: 2488. DB, DL y SMTP simulados en las pruebas
de coordinacion. No acreditan contencion PostgreSQL, entrega SMTP ni UI.
Los paquetes de la prueba contienen staging sintetico: NO son entregas del portal.
Los targets war y war-qa completos no se ejecutaron porque pre-war depende
de deploy y opera sobre el runtime. Se probaron sus targets de empaquetado.

Evidencia de ejecucion: output/autorizacion-email-qa/20261119-pdf-presupuesto-antes,
output/autorizacion-email-qa/20261119-pdf-presupuesto-despues y
output/pdf-dependencias-20261119. Sin pruebas en produccion.

## Instalacion pendiente

1. En el entorno destino, identificar la instancia, las rutas y los JAR efectivos.
   Preparar respaldo del artefacto instalado y de la distribucion previa de JAR,
   fuera de los directorios que carga Tomcat.
2. Detener la instancia por su procedimiento normal, sin fuerza. Instalar el
   artefacto de aplicacion aprobado que contenga el helper corregido.
3. Instalar el bcprov existente en el mismo cargador compartido que iText.
   En la instalacion local inspeccionada corresponde a Tomcat/lib/ext.
   Revisar las copias previas en ROOT/WEB-INF/lib y otros directorios: excluirlo
   del nuevo WAR o de las copias futuras no retira archivos ya instalados.
   Respaldar fuera del classpath la copia previa del portal durante la ventana.
   No superponer versiones diferentes ni elegir una biblioteca nueva al azar.
4. Para entregas QA, instalar ambos componentes de output/qa-tomcat:
   webapps/ROOT.war y lib/ext/bcprov-jdk15-1.38.jar.
   Para produccion, usar los equivalentes de output/produccion-tomcat.
   Instalar solo ROOT.war no completa esta correccion de infraestructura.
5. Verificar que el proveedor instalado coincide con el JAR del repositorio.
   SHA256 de bcprov-jdk15-1.38.jar:
   8C4A6F8C65D813029D81D817B382C08A7794D920ED2344E4B9828C7B478C73B3.
6. Reiniciar y verificar el cargador/origen efectivo de PdfReader y
   ASN1OctetString. Probar PDF normal, restringido sin clave y con clave.
7. Releer estado y registro de notificacion del 33 antes de cualquier reintento.
   Usar la recuperacion de aviso prevista, con token y confirmacion vigentes,
   solo si el estado y la reserva lo permiten. No modificar el estado por SQL
   ni repetir la transicion para forzar el envio.
8. Correlacionar UI, peticion/respuesta, log y estado persistido; comprobar los
   adjuntos originales y el resultado del correo. No declarar produccion lista
   hasta completar el recorrido real.

## Bytes y trabajo previo

Se guardo con ISO-8859-1 explicito sin BOM. Se comprobaron BOM UTF-8/UTF-16,
secuencias de U+FFFD y mojibake C3/C2. Se revisaron diffs completos y los
finales de linea por ruta con git ls-files --eol y conteo de bytes.
Los XML conservaron CRLF, la prueba Java LF y el helper sus finales mixtos.
Una comparacion exacta con el checkpoint confirmo que el helper solo cambio
el bloque de rechazo isEncrypted y preservo todos sus demas bytes previos.
El diff global incluye trabajo anterior; no representa exclusivamente este arreglo.
