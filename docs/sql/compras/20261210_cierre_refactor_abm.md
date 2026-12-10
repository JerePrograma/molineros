# Cierre del refactor de ABM de Compras

Fecha: 10/12/2026. Estado: implementacion local compilada y pruebas focalizadas aprobadas. PRUEBA UI MANUAL PENDIENTE.
No se declara listo para produccion. El paquete SQL de esta entrega y el Java/JSP deben instalarse juntos en QA.

## 1. Causa de los bloqueos de presupuesto

El estado de Compras y el vinculo al RP se guardan por separado:

- `compras.requerimiento.estado` define el estado visible del requerimiento.
- `compras.requerimiento_reclamo_prestacional` identifica el RP real, el estado del vinculo y su baja.
- El PDF de un presupuesto, el desglose de su oferta y la adjudicacion aplicada son registros diferentes.

Por eso un requerimiento podia figurar ENVIADO A COTIZAR y conservar un RP VINCULADO. El upload admitia abrir el formulario, pero `RequerimientoCompraComparativaHelper.guardar` rechazaba cualquier vinculo al RP, con el mensaje impreciso de creacion iniciada. No bastaba cambiar el boton o el estado de Compras.

El circuito ABM ahora diferencia registrar una propuesta y aplicar una rectificacion. La validacion ordinaria conserva sus restricciones. La facultad especial requiere ABM de Compras y valida usuario, sitio, estado real, documento y revision vigente.

## 2. Flujo implementado

| Situacion | Registrar oferta | Aplicar el cambio |
| --- | --- | --- |
| Requerimiento activo, antes del RP | ABM puede incorporar el prestador y cargar PDF e importes | Se conserva el circuito normal de adjudicacion. |
| Con RP, sin OC | Se carga una propuesta sin cambiar RP ni adjudicacion | Rectificar con motivo actualiza proveedor e importes y conserva el RP. |
| PARA AUTORIZAR | Se conserva la version actualmente aplicada | Al rectificar se versiona la solicitud pendiente sin correo. Un formulario anterior no puede autorizarla. |
| AUTORIZADO, sin OC | Se carga una propuesta | La rectificacion conserva la autorizacion y el RP cuando resulta aplicable. |
| OC reversible | Se carga una propuesta | La sustitucion de la OC y la rectificacion deben confirmarse en la misma transaccion. Se conserva la OC anterior. |
| Liquidacion, pago u otro impedimento del area titular | Se carga una propuesta | Se registra pendiente; no se alteran por esta via los movimientos financieros. |
| Alta, baja o sustitucion de producto con RP | Se registra la propuesta con respaldo y motivo | Si el detalle clinico no coincide, queda pendiente de Autorizaciones. ABM puede revisar y retomar despues. |
| RP asociado por error o estado discordante | ABM revisa la correccion con motivo | Se valida afiliado, productos, cantidades, importes, ausencia de OC y movimientos. Se conserva el antecedente. |

Los estados activos de esta ampliacion son los IDs 1 a 7. Un expediente anulado o dado de baja no obtiene automaticamente facultades de rectificacion.

### Ofertas y versiones

Una oferta vigente por prestador. Una carga nueva conserva la version anterior y su PDF. La fuente de la adjudicacion se conserva por separado hasta confirmar otra version.

Para empresas se usa CUIT y sucursal. Puede mantenerse el respaldo aplicado junto a una propuesta nueva de esa misma empresa. Al confirmar se retira del conjunto vigente el respaldo sustituido y se conserva su documento para auditoria.

Rectificar admite otro proveedor y nuevos precios, cantidades, condiciones, IVA o IIBB del mismo proveedor. La revision compara importes anteriores y nuevos. RP mantiene la semantica neta existente; los impuestos del presupuesto y de la OC se muestran por separado.

La OC, la comparativa usada como adjunto y la preparacion de la autorizacion leen la oferta aplicada. Cargar una propuesta nueva no la convierte en adjudicada. La marca de oferta aplicada se cambia antes de generar una OC sustituta, dentro de la misma transaccion.

La incorporacion tardia conserva la excepcion de rubro con motivo limitada al requerimiento. No modifica el padron maestro ni envia correo por el solo hecho de incorporar o cargar la oferta. La invitacion individual permanece como accion expresa del circuito habilitado.

### Productos

Los sectores con codigo seleccionan productos del nomenclador configurado. El circuito de empresas tambien admite descripciones libres en los sectores habilitados. Las propuestas guardan el detalle revisado, el presupuesto original y su huella; al retomarlas se vuelve a comprobar el respaldo y el estado real.

La coincidencia clinica del RP no se inventa desde Compras. Los registros historicos que no permiten una correspondencia verificable requieren reconstruccion o intervencion funcional de Autorizaciones antes de aplicar. No se ejecuta una conversion masiva de productos historicos.

## 3. Clases principales y motivo

Las rutas Java de la tabla, salvo PdfServlet, estan dentro de `ext-impl/src/ar/com/ospim/compras/requerimientos/`.

| Clase o grupo | Cambio |
| --- | --- |
| `helper/PresupuestoCompraHelper.java` | Carga ABM con RP y estados avanzados; PDF y desglose atomicos; reemplazo versionado; revision contra formularios viejos; compensacion de Document Library; lectura de la fuente aplicada. |
| `helper/RequerimientoCompraComparativaHelper.java` | Guardado de propuestas separado del guardado ordinario; recuperacion de cantidades, condiciones e impuestos aplicados para las salidas del expediente. |
| `helper/CambioAdjudicadoCompraHelper.java` | Rectificacion del mismo u otro prestador; revision de importes y efectos; coordinacion de RP, OC y pendientes; propuestas de productos y retoma. |
| `helper/CambioEmpresaCompraHelper.java` | Rectificacion de la misma empresa o de otra; transcripcion contra presupuesto; conserva el documento aplicado hasta confirmar. |
| `helper/RequerimientoCompraReclamoPrestacionalHelper.java` | Revision, correccion o desvinculacion del RP con motivo, historial y resultado transaccional. |
| `helper/EditarRequerimientoCompraHelper.java` | La pantalla conserva los importes aplicados cuando existe otra propuesta; control de version al autorizar. |
| `helper/ConfiguracionComprasHelper.java` | Permiso ABM explicito para registrar ofertas en los estados activos. |
| `helper/NotificarCotizacionPrestadorHelper.java` | Incorporacion de prestadores activos en estados avanzados, con controles de rubro y auditoria. |
| `helper/RequerimientoCompraOrdenHelper.java` | La OC usa presupuesto, cantidades, precios y condiciones aplicados. |
| `helper/NotificarAutorizacionCompraHelper.java` | La preparacion documental usa la fuente adjudicada aunque exista un presupuesto mas nuevo. No se usa para enviar un aviso al rectificar. |
| `action/UploadPresupuestosComprasAction.java` | Adapta la carga al circuito de propuesta, conserva validacion de permisos y deriva el guardado atomico. |
| `action/RequerimientoCompraComparativaAction.java` | Formularios de revision y confirmacion; mismo prestador; propuestas de productos, busqueda y retoma. |
| `action/VerRequerimientoCompraAction.java` | Correccion del vinculo a RP y consulta del vinculo real aun con estado de Compras discordante. |
| `action/EditarRequerimientoCompraAction.java` y `RequerimientoCompraRenderActionUtil.java` | Acceso y controles segun estado y vinculo real; datos de version e historiales con contenido. |
| `action/BuscarEmpresasCotizacionCompraAction.java` | Busqueda de empresas para propuestas ABM en estados avanzados. |
| `action/CambiarEstadoRequerimientoCompraAction.java` | Recibe la version de la solicitud para impedir una autorizacion desde una pantalla anterior. |
| `beans/CambioAdjudicadoCompra.java` | Condiciones e impuestos anteriores y propuestos para revisar la rectificacion. |
| `service/EditarRequerimientoCompraServiceImpl.java` y `ServiceUtil.java` | Llamadas JDBC, mapeo y delegacion de versiones, rectificaciones, productos y correccion de RP sobre la conexion existente. |
| `service/RequerimientoCompraOrdenServiceImpl.java` y `ServiceUtil.java` | Lectura de la oferta aplicada usando la transaccion de OC. |
| `ext-impl/src/ar/com/ospim/servlets/PdfServlet.java` | La comparativa generada como adjunto toma la adjudicacion vigente. Se preservaron los finales de linea mixtos del archivo. |

Se mantiene el monolito y sus capas Action / Helper / ServiceUtil / ServiceImpl / PostgreSQL. Los contratos existentes conservan sobrecargas y rutas Struts. No se incorporaron frameworks ni dependencias nuevas. Java compila con JDK 8 y source/target 1.5.

El refactor acumulado ya incluia recuperacion documental, conciliacion de OC externas, reaperturas y solicitudes de cambio de adjudicado. Esta ampliacion utiliza esas operaciones. El filtro de busqueda de OC por RP pertenece a un cambio separado.

## 4. JSP y formato

Referencia utilizada: `ext-web/docroot/html/portlet/liquidaciones/editar_liquidacion.jsp`; fieldset `block-labels`, tablas `lfr-table`, botones y controles legacy. Se conserva ES5 y el jQuery del portal.

- `requerimiento_compra_documentos.jsp`: carga de propuestas y revision de empresas.
- `requerimiento_compra_documentos_busqueda_resultado.jsp`: editar oferta y retirar documento se habilitan por separado.
- `requerimiento_compra_comparativa.jsp`: revision de oferta y acceso a rectificacion de productos.
- `partials/requerimiento_compra_acciones_componente.jsp`: acciones ABM, correccion de RP y version de autorizacion.
- `partials/requerimiento_compra_modelo_vista_componente.jsp`: evita usar la edicion ordinaria de adjudicacion si ya hay RP.
- `partials/requerimiento_compra_datos_basicos_componente.jsp`: numero del RP real aunque el estado de Compras no coincida.
- `partials/requerimiento_compra_cambio_adjudicado.jspf`: revision de prestador e importes, IVA, IIBB y total.
- `partials/requerimiento_compra_rectificar_renglon.jspf`: alta, baja o reemplazo de producto; presupuesto, motivo, revision y confirmacion.
- `partials/requerimiento_compra_vinculo_rp.jspf`: revision y confirmacion de correccion del vinculo.
- `partials/requerimiento_compra_historial_ofertas.jspf`: versiones consultables cuando existen antecedentes.
- `partials/requerimiento_compra_incorporar_prestador.jspf`: incorporacion sin correo; invitacion solo en el contexto habilitado.
- `partials/requerimiento_compra_documentos_componente.jsp`: integracion de documentos e historial.

Los historiales nuevos no agregan mensajes de lista vacia. La revision visual y de interaccion en el portal sigue pendiente: compilar JSP no acredita alineacion ni usabilidad real.

## 5. SQL nuevo y modificado

| Archivo nuevo | Responsabilidad |
| --- | --- |
| `20261209_ofertas_rectificacion.sql` | Versiones de ofertas, fuente aplicada, condiciones anteriores/nuevas, historial y version de solicitud de autorizacion sin SMTP. |
| `20261209_ofertas_empresa.sql` | Propuesta vigente por CUIT/sucursal, huella de cotizaciones y retiro del respaldo aplicado al confirmar su sustitucion. |
| `20261209_correccion_vinculo_rp.sql` | Revision y correccion del RP asociado; regularizacion de estado; antecedente de vinculo y solicitud. |
| `20261209_rectificacion_renglones.sql` | Propuestas de alta, baja y sustitucion; derivacion de impedimentos; retoma, aplicacion e historial. |

Tablas nuevas: `requerimiento_oferta_version`, `requerimiento_autorizacion_rectificacion`, `requerimiento_correccion_vinculo_rp`, `requerimiento_rectificacion_renglon`.

Archivos existentes ajustados:

- `20261204_incorporar_prestador.sql`: admite incorporacion en los estados activos.
- `20261204_cambio_adjudicado_rp.sql`: admite mismo prestador y misma empresa, conservando verificaciones de RP y movimientos.
- `20261204_solicitud_cambio_adjudicado.sql`: conserva condiciones de las ofertas en el antecedente de la solicitud.
- `20261204_cambio_empresa_adjudicada.sql`: misma empresa o documento, control de nueva version y actualizacion silenciosa de solicitud.
- `20261120_instalar_funciones_compras.psql`: incorpora las cuatro migraciones nuevas en orden.

Paquete generado: `20261210_actualizar_abm_compras.sql`.
Comando: `python docs/sql/compras/20261120_generar_instalador_funciones.py --incremental-abm docs/sql/compras/20261210_actualizar_abm_compras.sql`.

Es un instalador incremental sobre la base de noviembre con reapertura de RP/OC y cantidades adjudicadas. Incluye las operaciones ABM del 03/04 y las migraciones del 09/12. Tiene una transaccion exterior y marca final `FIN FUNCIONES COMPRAS`. No es un parche de datos para los requerimientos 120, 121 o 128.

El paquete nuevo no fue ejecutado en la base compartida de QA durante este cierre. Se verificaron las funciones de negocio en una instancia aislada de PostgreSQL 9.6.5. La instalacion integral sobre el esquema compartido sigue pendiente.

## 6. Verificaciones

| Verificacion | Resultado | Alcance real |
| --- | --- | --- |
| Ant `compile` de ext-service, ext-impl y ext-web | Exit 0 en los tres | Java del proyecto, con JDK 8 y source/target 1.5. |
| Suite `documentos_transaccion_test.ps1` | 60 aprobadas, 0 fallidas | Helpers y coordinacion reales; JDBC, datos y Document Library simulados en sus fronteras. Red bloqueada durante la ejecucion. |
| `flujo_ofertas_rectificacion_test.py --puerto 55449` | Exit 0 | Funciones reales en PostgreSQL 9.6.5; versiones, mismo prestador, RP, misma empresa, correccion del vinculo, productos codificados y libres, pendientes y proteccion ante cambios. Dependencias de modulos vecinos controladas por fixtures. |
| `cambio_adjudicado_transaccion_test.ps1 -Puerto 55449` | Exit 0, JAVA_PG_OK | Coordinacion Java/JDBC/PostgreSQL: pendiente, retoma, importes, idempotencia, rollback y auditoria. Aplicador clinico simulado; probado por separado en SQL. Solo permite conexion al PostgreSQL local indicado. |
| Compilacion Jasper de seis JSP y 28 includes | Exit 0 | Consulta, edicion, comparativa, empresa, documentos y resultados. Jasper de Tomcat 8.5 usa source/target 1.7 para el servlet generado. Se corrigio un import faltante. |
| `git diff --check` | Exit 0 | Sin errores de whitespace; Git advierte normalizaciones de EOL en archivos del arbol previo. |
| Recorrido propio en el portal con el paquete final instalado | PENDIENTE | No se declara prueba de punta a punta ni preparacion para produccion. |

La compilacion inicial de JSP con source 1.5 fallo por diamond generado por el propio Jasper 8.5. Se verifico con el nivel del contenedor. El Java de negocio conserva el nivel legacy del proyecto.

Una ejecucion inicial de la suite documental fue rechazada por la revision automatica por un intento de telemetria externa cuyo contenido no estaba verificado. La corrida aprobada se hizo con conexiones de red bloqueadas desde el inicio; no se requirio autorizar salida de datos.

Evidencia local en `tmp/abm_flujo_20261209_inicio/`, `tmp/abm_jsp_flujo_20261209/` y `tmp/flujo_ofertas_20261210092650/`.

## 7. Pendientes concretos

1. Instalar el paquete SQL integral en QA y verificar sus precondiciones sobre el esquema real.
2. Hacer clean deploy desde el procedimiento habitual de Eclipse y reiniciar el Tomcat configurado. Esta entrega no copio los nuevos artefactos a Tomcat.
3. PRUEBA UI MANUAL PENDIENTE: cargar dos presupuestos, reemplazar la oferta del mismo prestador, rectificar, retomar pendientes, probar empresa, corregir vinculo y rechazar una autorizacion desde una pantalla anterior. Verificar permisos, respuesta del servidor, logs y relectura persistida.
4. Probar una sustitucion completa de OC reversible y la derivacion con liquidacion o pago reales de QA. Los ensayos aislados no acreditan integracion con los movimientos reales de esos modulos.
5. Completar y revisar el kit QA. En la ultima lectura registrada, 120 tenia RP 58288, 121 RP 58289 y 128 RP 58296. El 128 estaba A COTIZAR con RP y sin OC ni pago; no era un caso valido de PAGO. Esa preparacion no quedo corregida por cambiar el codigo.
6. Completar los PDF y desgloses faltantes por el nuevo flujo. Un RP vinculado no genera por si solo un presupuesto en Document Library ni permite inferir una oferta inexistente.
7. Commit y push pendientes: `.git` esta en solo lectura. Se conserva main, HEAD db2cb3932e7883b22f24b6984ede46f7531d226a, el indice y los cambios previos. No se creo otra rama, PR o checkout.

La flexibilidad implementada permite registrar y revisar correcciones sin SQL manual en los casos contemplados. La confirmacion final sigue usando datos verificables y deriva a Autorizaciones o al area financiera cuando el cambio les corresponde.

## 8. Base y cuidado del arbol

Checkout: `C:\wsmolineros\ext`. Rama: `main`. HEAD inicial y final: `db2cb3932e7883b22f24b6984ede46f7531d226a`.
El fetch fallo por permiso de escritura en `.git/FETCH_HEAD`. HEAD, origin/main y refs/heads/main consultada con Git/OpenSSL coinciden; main...origin/main devuelve 0/0.

Las modificaciones se contrastaron con la copia inicial de este trabajo y con el diff del checkout. Los textos propios se guardan en ISO-8859-1 sin BOM. Se revisaron los bytes y se preservaron los finales CRLF, LF o mixtos de los bloques originales. En PdfServlet se restituyeron los finales mixtos de las lineas que coinciden con HEAD sin cambiar el texto funcional. Se mantiene el trabajo acumulado previo. No se hizo limpieza de Git, logs o archivos del usuario.

## 9. Inventario de esta ampliacion

Rutas modificadas desde la copia inicial o agregadas para esta ampliacion. El listado no atribuye a esta entrega todos los archivos que ya figuraban modificados antes de ella.

### Java

- `ext-impl/src/ar/com/ospim/compras/requerimientos/action/BuscarEmpresasCotizacionCompraAction.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/action/CambiarEstadoRequerimientoCompraAction.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/action/EditarRequerimientoCompraAction.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/action/RequerimientoCompraComparativaAction.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/action/RequerimientoCompraRenderActionUtil.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/action/UploadPresupuestosComprasAction.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/action/VerRequerimientoCompraAction.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/beans/CambioAdjudicadoCompra.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/helper/CambioAdjudicadoCompraHelper.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/helper/CambioEmpresaCompraHelper.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/helper/ConfiguracionComprasHelper.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/helper/EditarRequerimientoCompraHelper.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/helper/NotificarAutorizacionCompraHelper.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/helper/NotificarCotizacionPrestadorHelper.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/helper/PresupuestoCompraHelper.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/helper/RequerimientoCompraComparativaHelper.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/helper/RequerimientoCompraOrdenHelper.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/helper/RequerimientoCompraReclamoPrestacionalHelper.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/service/EditarRequerimientoCompraServiceImpl.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/service/EditarRequerimientoCompraServiceUtil.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/service/RequerimientoCompraOrdenServiceImpl.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/service/RequerimientoCompraOrdenServiceUtil.java`
- `ext-impl/src/ar/com/ospim/servlets/PdfServlet.java`

### Vistas

- `ext-web/docroot/html/portlet/compras/requerimientos/partials/requerimiento_compra_acciones_componente.jsp`
- `ext-web/docroot/html/portlet/compras/requerimientos/partials/requerimiento_compra_cambio_adjudicado.jspf`
- `ext-web/docroot/html/portlet/compras/requerimientos/partials/requerimiento_compra_datos_basicos_componente.jsp`
- `ext-web/docroot/html/portlet/compras/requerimientos/partials/requerimiento_compra_documentos_componente.jsp`
- `ext-web/docroot/html/portlet/compras/requerimientos/partials/requerimiento_compra_historial_ofertas.jspf`
- `ext-web/docroot/html/portlet/compras/requerimientos/partials/requerimiento_compra_incorporar_prestador.jspf`
- `ext-web/docroot/html/portlet/compras/requerimientos/partials/requerimiento_compra_modelo_vista_componente.jsp`
- `ext-web/docroot/html/portlet/compras/requerimientos/partials/requerimiento_compra_rectificar_renglon.jspf`
- `ext-web/docroot/html/portlet/compras/requerimientos/partials/requerimiento_compra_vinculo_rp.jspf`
- `ext-web/docroot/html/portlet/compras/requerimientos/requerimiento_compra_comparativa.jsp`
- `ext-web/docroot/html/portlet/compras/requerimientos/requerimiento_compra_documentos.jsp`
- `ext-web/docroot/html/portlet/compras/requerimientos/requerimiento_compra_documentos_busqueda_resultado.jsp`

### SQL y documentacion

- `docs/sql/compras/20261120_instalar_funciones_compras.psql`
- `docs/sql/compras/20261204_cambio_adjudicado_rp.sql`
- `docs/sql/compras/20261204_cambio_empresa_adjudicada.sql`
- `docs/sql/compras/20261204_incorporar_prestador.sql`
- `docs/sql/compras/20261204_solicitud_cambio_adjudicado.sql`
- `docs/sql/compras/20261209_correccion_vinculo_rp.sql`
- `docs/sql/compras/20261209_flujo_ofertas_rectificacion.md`
- `docs/sql/compras/20261209_ofertas_empresa.sql`
- `docs/sql/compras/20261209_ofertas_rectificacion.sql`
- `docs/sql/compras/20261209_rectificacion_renglones.sql`
- `docs/sql/compras/20261210_actualizar_abm_compras.sql`

### Pruebas

- `test/compras/ComprasCambioAdjudicadoTransaccionTest.java`
- `test/compras/ComprasDocumentosTransaccionTest.java`
- `test/compras/ComprasOrdenHelperTest.java`
- `test/compras/cambio_empresa_rp_test.sql`
- `test/compras/correccion_vinculo_rp_test.sql`
- `test/compras/flujo_ofertas_rectificacion_test.py`
- `test/compras/ofertas_rectificacion_test.sql`
- `test/compras/rectificacion_renglones_test.sql`
- `test/compras/solicitud_cambio_adjudicado_test.sql`

