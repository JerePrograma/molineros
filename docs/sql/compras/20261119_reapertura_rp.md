# Reapertura de Compras por baja de un Reclamo Prestacional

## Instalar la migración consolidada

1. Identificar servidor, puerto, base y versión con la primera consulta de abajo. Contrastar el resultado con el pool de Compras y Autorizaciones de la instancia.
2. Verificar que la base de negocio ya tiene instalados Compras, Autorizaciones y el circuito de baja del vínculo de octubre. La reapertura usa el vínculo operativo con su auditoría de baja, el bloqueo por requerimiento, el catálogo de estados, las prestaciones del RP, las órdenes de compra y las asociaciones de Liquidaciones y Reintegros. La conciliación masiva del instalador histórico de octubre queda fuera de esta instalación.
3. Ejecutar completo [20261119_reapertura_rp.sql](20261119_reapertura_rp.sql) en esa base. Es el único archivo SQL de esta entrega, tanto para una primera instalación como para actualizar una reapertura existente. En pgAdmin, abrir el archivo y ejecutar todo el texto hasta `COMMIT;`. El archivo instala en una transacción el registro de notificaciones con su resultado SMTP, el historial de vínculos y las funciones de reapertura, incluida la validación de OTR/AUT. Si la instalación falla, revisar el primer error del servidor antes de reintentar el archivo completo.
4. Después del `COMMIT`, ejecutar la segunda consulta en una sesión nueva. Deben estar presentes las dos tablas y la función. En la instalación inicial de la funcionalidad, desplegar después el Java y los JSP que utilizan este contrato. Probar el ciclo del portal con una cuenta autorizada y el editor abierto de nuevo para que tome los datos vigentes.

```sql
SELECT inet_server_addr(), inet_server_port(), current_database(), current_setting('server_version');

SELECT to_regclass('compras.requerimiento_autorizacion_notificacion') AS notificaciones,
       to_regclass('compras.requerimiento_reclamo_prestacional_historial') AS historial,
       to_regprocedure('compras.validar_dependencias_reapertura_rp(integer,integer)') AS validador;
```

La migración conserva las reservas y resultados de envío registrados. Si una tabla de notificaciones con datos fue eliminada anteriormente, corresponde recuperar esa auditoría antes de reintentar una operación que dependa de ella. Si pgAdmin informa 42601 en `$ciclo$`, comprobar que el texto enviado incluye el cierre de la función y el `COMMIT;` final del archivo.

## Verificar la baja de un RP

Consultar el RP en una sesión nueva antes y después de volver a usar **Eliminar**. Este ejemplo usa el RP del incidente de QA. Para otro caso, reemplazar únicamente el ID de la última línea.

```sql
SELECT rp.id AS rp, rp.baja_fecha AS baja_rp,
       r.id_requerimiento, r.baja_fecha AS baja_compra, e.descripcion AS estado_compra,
       actual.estado AS vinculo_actual, actual.id_reclamo_prestacional AS rp_actual,
       actual.baja_fecha AS baja_vinculo_actual, h.reapertura_fecha AS archivado
FROM autorizaciones.reclamos_prestacionales rp
LEFT JOIN compras.requerimiento_reclamo_prestacional v ON v.id_reclamo_prestacional = rp.id
LEFT JOIN compras.requerimiento_reclamo_prestacional_historial h ON h.id_reclamo_prestacional = rp.id
LEFT JOIN compras.requerimiento r ON r.id_requerimiento = coalesce(v.id_requerimiento,h.id_requerimiento)
LEFT JOIN compras.listar_estados_requerimiento() e ON e.id = r.estado
LEFT JOIN compras.requerimiento_reclamo_prestacional actual ON actual.id_requerimiento = r.id_requerimiento
WHERE rp.id = 58272;
```

Reintentar desde Autorizaciones si siguen activos el RP y la compra, el estado es **RECLAMO (RP)**, el vínculo actual está **VINCULADO** al mismo RP, su baja es nula y el RP carece de archivo histórico. Una baja que se completa debe dejar fechas en `baja_rp` y `archivado`, liberar el vínculo y devolver la compra a cotización. Ante otro resultado o una dependencia informada, conservar los datos y revisar el caso.

El guardado normal de Autorizaciones pide fecha de emisión y admite OTR/AUT sin número. Esa fecha por sí sola permite continuar la reapertura. Las facturas FCP/FCE, un número significativo de cualquier tipo o una fecha con tipo diferente de OTR/AUT (incluido un tipo nulo) impiden la baja. También se verifican los renglones históricos y las dependencias de OC, notificación e imputación financiera.

## Baja normal

En Autorizaciones, usar **Eliminar** sobre el RP vigente. Al confirmarse la operación, el RP conserva su ID y la fecha de baja. Compras archiva ese vínculo, registra el usuario y la selección adjudicada anterior y devuelve la cabecera a **ENVIADO A COTIZAR**. Los detalles vuelven a quedar disponibles para adjudicar. Las comparativas, los presupuestos, los anexos y las cantidades originales del requerimiento se conservan.

El cierre automático se admite desde **RECLAMO (RP)**. Compras rechaza la reapertura si encuentra una OC, una notificación de autorización, datos de factura o una asociación financiera vigente de la cabecera o de una prestación. Los estados de autorización, orden de compra y anulación requieren revisión por su propio circuito. Estas validaciones se ejecutan en la transacción de la baja del RP.

En Compras, revisar los presupuestos y guardar la nueva adjudicación. Una vez en **COTIZADO**, abrir **Crear Reclamo Prestacional**, revisar la nueva precarga y grabar. El nuevo ID se asigna al guardar. La consulta del RP vigente y sus permisos siguen el flujo habitual. El historial de Compras se consulta por el par requerimiento/RP. Cada baja conserva su auditoría y su anterior adjudicación.

## Recuperar una baja anterior a la instalación

El operador necesita los dos identificadores y su usuario de auditoría. Este ejemplo usa variables de **psql**. Definir `req`, `rp` y `operador` para un único caso, por ejemplo mediante las opciones `-v` del cliente. Contrastar los dos IDs y el ambiente con la solicitud operativa antes de escribir.

```sql
SELECT r.id_requerimiento, r.estado AS estado_compra, r.baja_fecha AS baja_compra,
       v.id_reclamo_prestacional, v.estado AS estado_vinculo,
       v.baja_fecha AS baja_vinculo, v.baja_usr AS usuario_vinculo,
       rp.baja_fecha AS baja_rp, rp.baja_usr AS usuario_rp
FROM compras.requerimiento r
LEFT JOIN compras.requerimiento_reclamo_prestacional v
       ON v.id_requerimiento = r.id_requerimiento
LEFT JOIN autorizaciones.reclamos_prestacionales rp
       ON rp.id = v.id_reclamo_prestacional
WHERE r.id_requerimiento = :req;

SELECT id_requerimiento, id_reclamo_prestacional, baja_fecha, baja_usr,
       reapertura_fecha, reapertura_usr, estado_origen, estado_destino
FROM compras.requerimiento_reclamo_prestacional_historial
WHERE id_requerimiento = :req
ORDER BY reapertura_fecha, id_reclamo_prestacional;
```

Si el par ya figura en el historial, verificar la cabecera y el vínculo actual antes de repetir cualquier acción. Para una baja pendiente, comprobar que el vínculo operativo corresponde al RP esperado, que ambas bajas coinciden, que su fecha ya se cumplió y que la compra sigue activa. La recuperación admite RECLAMO (RP) y ENVIADO A COTIZAR. En este último caso, conserva detalles ya liberados y exige evidencia de que la selección que deba retirar precede a la baja. Una adjudicación posterior o de antigüedad dudosa requiere conciliación. También se detiene el procedimiento si el caso histórico figura en COTIZADO, porque esos datos pueden corresponder a una adjudicación posterior que debe preservarse. Ejecutar el siguiente bloque en **una misma sesión**.

```sql
BEGIN;
SET LOCAL lock_timeout = '5s';
SELECT compras.recuperar_baja_rp(:req, :rp, :'operador');
```

Volver a ejecutar las dos lecturas anteriores dentro de la transacción. Para confirmar con `COMMIT` deben verse una fila histórica para ese par, la cabecera activa en ENVIADO A COTIZAR y el vínculo operativo libre. Ante rechazo o discrepancia, ejecutar `ROLLBACK` y revisar el motivo. Tras el commit, releer desde una nueva transacción y seguir con la adjudicación normal. Una reserva, ERROR o referencia financiera pendiente requiere su propio tratamiento operativo.

## Comprobar el ciclo en el portal

Registrar usuario/roles, requerimiento, IDs de RP, hora y fragmento de log. Para cada baja y alta comparar la respuesta del portal con una lectura persistida. Hacer dos bajas y dos nuevas adjudicaciones sobre el mismo requerimiento de prueba. Deben quedar dos RP anteriores de baja con sus dos filas históricas y, al finalizar la tercera alta, un único vínculo vigente. Comprobar que el documento del nuevo RP corresponde a la adjudicación vigente y que la consulta de los anteriores respeta los permisos habituales.

## Evidencia local del 19/11/2026

Checkout `C:\wsmolineros\ext`, rama `main`, HEAD inicial y final `8a1ed0f4f5e4d98c7ce2c5dee4b66ef0245b6853`. El índice estaba vacío. Había 96 archivos modificados y 18 sin seguimiento antes de empezar. El fetch devolvió 255 al intentar escribir FETCH_HEAD. GitHub confirmó para main el mismo SHA que las referencias locales main y origin/main.

**Reproducción previa.** Con cabecera COTIZADO y fila BAJA en la tabla operativa, el helper real rechazó la nueva reserva antes del INSERT (JDK 8, compilación 0, prueba de aceptación previa 1). En la carga de un presupuesto, el SQL de existencia y el validador real de la comparativa reprodujeron «El requerimiento ya tiene una creacion de RP iniciada.» con cabecera ENVIADO A COTIZAR. La condición depende del vínculo anterior. El botón para crear tenía además una validación independiente en el JSP y en el servidor. El disparador del incidente original del 1467 sigue sin una petición registrada para contrastarlo.

| Ejecución | Evidencia y resultado |
| --- | --- |
| `test/compras/reapertura_rp_test.ps1 -Database compras_orden_test_rp_5d536753b8 -Port 59517` | Base local efímera PostgreSQL 9.6.5. Migración aplicada dos veces. Pasaron 42 comprobaciones JDBC. Códigos 0 de psql, javac y java. |
| Relectura en una conexión nueva tras cerrar la JVM | Requerimiento de prueba 1. RP 101 y 102 dados de baja, unitarios anteriores 10,00 y 12,00 archivados, RP 103 activo. Una sola fila operativa VINCULADO. |
| Reapertura, nueva adjudicación y alta integrada en el requerimiento 4 | Tras el histórico RP 404, el helper real de cotización adjudicó al prestador 502. El RP 910 quedó vinculado con 2 unidades a 33,50. En este primer paso se ejerció el alta JDBC y después la reentrada idempotente del orquestador completó el estado de la cabecera. |
| Segunda baja y alta del mismo requerimiento, `PruebaOrquestador fixture` | La baja normal del RP 910 habilitó adjudicar al prestador 501. `reiniciarYRegistrarContextoDesdeCompras`, `precargar` y `crearYVincular` crearon el RP 913. Una conexión nueva leyó RECLAMO (RP), un único vínculo a 913 y los históricos 404 y 910. La prestación 450 quedó con cantidad 2, unitario 29,50 y total 59,00. Código 0. Se usaron PostgreSQL 9.6.5, los procedimientos de alta y revisión extraídos del catálogo histórico de QA y el PDF generado por Jasper. Se simularon la sesión HTTP y los servicios de archivos y permisos de Liferay. |
| Fallo de Document Library antes del alta definitiva | Una consulta nueva confirmó COTIZADO, sin reserva ni RP o revisión nuevos y con ambos vínculos históricos íntegros. La prueba posterior completó el alta en el mismo requerimiento. |
| Precarga y alta de Farmacia | En la base aislada, los helpers reales de precarga formaron dos prestaciones con importes 2 × 15 y 3 × 22. El servicio real de Autorizaciones y los procedimientos de cabecera, estado y prestación generaron los RP 5 y 6. En otra conexión se releyó una fila en cada una de las tres tablas por RP, con totales 30 y 66. Al revertir el alta del RP 7 quedaron cero filas en las tres tablas. Se simularon el catálogo de sector y la lista de adjuntos. |
| Dos conexiones concurrentes y fallos inducidos | Solo una reserva. El token anterior y el ID del RP histórico fueron rechazados. Un fallo de alta de reserva, de vinculación o posterior al archivo dejó el estado anterior comprobable por una nueva lectura. La baja fallida conservó también la cuenta bancaria del RP. |
| Recuperación individual y dependencias | RECLAMO (RP) y ENVIADO A COTIZAR. Se rechazaron las bajas programadas a futuro, tanto en el vínculo operativo como en el historial. Se conservaron una adjudicación dudosa, los anulados y los finalizados. Se rechazaron OC, factura, liquidación sin OC, reintegro por prestación y aviso de autorización. |
| `test/compras/roles_permisos_test.ps1` y `reclamo_prestacional_navegacion_test.ps1` | 426 comprobaciones de permisos con roles simulados y 210 de navegación/sesión. Ambas con código 0. Se comprobaron las combinaciones necesarias de Compras y RP en la validación de creación. |
| `test/compras/comparativa_sincronizacion_test.ps1 -EvidenceName ciclo-lectura-final` | Jasper real y Document Library simulada. 41 comprobaciones, código 0. Al cambiar el RP durante la generación de la respuesta, la descarga anterior entregó cero cabeceras y cero bytes. |
| `test/compras/lecturas_orden_rp_test.ps1` y `detalle_adjudicado_vista_test.ps1` | 52 comprobaciones de lecturas OC/RP y 41 de detalle adjudicado, código 0. La matriz focal de la botonera pasó 16 casos. `comparativa_recuperacion_test.ps1` pasó otras 100 comprobaciones. |
| `ComprasReservaRpJavaTest` | JDK 8, JDBC simulado. 38 comprobaciones de reserva, vinculación y mensajes de rechazo, código 0. |
| Ant y Jasper | `ant -f ext-service/build.xml compile`, luego el mismo target en `ext-impl` y `ext-web`. Los tres devolvieron 0. Jasper 8.5.23 compiló las vistas afectadas de Compras, los buscadores de Autorizaciones y la vista que incluye el panel de documentos. |
| Controles de revisión | `git diff --check` focalizado devolvió 0. El control global devolvió 2 antes y después, con los mismos 109 hallazgos en 14 rutas preexistentes. Verificación de bytes ISO-8859-1, BOM, secuencias corruptas y finales de línea por archivo. |
| Suite de asociaciones | `asociaciones_configuracion_test.ps1` pasa 47 comprobaciones de asociaciones y 89 de corrección y luego devuelve 1 en `ComprasDuplicadoJavaTest.java:26`. El informe y la reejecución de las clases compiladas el 18/11 reproducen ese mismo fallo. |

**PRUEBA UI MANUAL PENDIENTE.** La navegación a http://127.0.0.1:8080/web/guest mostró ERR_CONNECTION_REFUSED. Tomcat estaba detenido. El build local no instala el JAR ni los JSP en esa instancia. La configuración instalada apunta Compras y Autorizaciones a 12.1.1.12:5432/devmolineros y Liferay a lportal. La conexión actual a QA devolvió 10013 antes de autenticar (psql 2). El catálogo archivado de QA del 30/10 identifica PostgreSQL 9.6.15. Se usó la certificación QA del 02/11 para contrastar las funciones de Autorizaciones y las referencias en Liquidaciones y Reintegros. Queda pendiente la prueba con sesión, intercambio HTTP, logs y Document Library del portal real.

### Seguimiento del fallo 42P01 del RP 58272

El 19/11 a las 11:54:19 el Tomcat local recibió **Eliminar** para 58272. A las 11:54:21 el log registró la tabla de notificaciones faltante en `validar_dependencias_reapertura_rp`. La acción la ejecutó el usuario. Al verificar este incidente, el portal local respondió HTTP 200. El pool de negocio está configurado para 12.1.1.12:5432/devmolineros. El intento de lectura directa con `psql -X -w` terminó con código 2, error Windows 10013 antes de autenticar. **PRUEBA UI MANUAL PENDIENTE** para el reintento: esta sesión carece de acceso interactivo al navegador autenticado. Quedan por confirmar en QA la versión efectiva, el estado persistido del RP y la baja posterior al prerrequisito.

En PostgreSQL 9.6.5 aislado (127.0.0.1:59517), la versión anterior del instalador terminó con código 0 sin la tabla de notificaciones. La baja y reapertura del RP sintético 303 del requerimiento 3 devolvió el mismo 42P01 (psql 3). En una conexión nueva seguían activos el RP, la cuenta bancaria y el vínculo, la compra permanecía en RECLAMO (RP) y el historial tenía cero filas. En esa misma base se instaló únicamente `compras_autorizacion_notificacion.sql` (0). La baja transaccional siguiente confirmó (0). Una nueva consulta leyó la compra en A COTIZAR, un vínculo archivado con la auditoría del RP, ningún vínculo operativo, un detalle liberado y el presupuesto conservado. Se ejecutó también la consulta de diagnóstico de esta guía sobre el RP sintético (0).

En una segunda base aislada, `test/compras/reapertura_rp_test.ps1 -Database compras_orden_test_rp_58272_suite -Port 59517` devolvió 0. Sin la tabla, esa versión intermedia del instalador devolvió 42P01 con la ruta de instalación (psql 3) y se comprobó la ausencia de los objetos nuevos. Con el esquema real de notificaciones se instaló la reapertura dos veces y pasaron las 42 comprobaciones JDBC. La reserva de envío ENVIANDO produjo P4006 y se conservaron la notificación, el RP y el vínculo activos, la cabecera y el historial. El cambio de este seguimiento alcanza el instalador, esta guía y las tres rutas de prueba de reapertura.

### Prueba de la corrección de fecha OTR/AUT

En PostgreSQL 9.6.5 local, una reproducción con dos prestaciones OTR del 16/11/2026 sin número dio P4005 antes del cambio (psql 3). Una conexión nueva confirmó que seguían activos RP y vínculo. Enviar el instalador anterior truncado al primer BEGIN de la función de ciclo reprodujo el 42601 en el carácter 5190 con finales CRLF (psql 1) y el instalador anterior completo devolvió 0 sobre el esquema de prueba.

Sobre esa instalación, la sentencia de actualización se aplicó dos veces (psql 0). Se compararon los datos antes y después del DDL. La baja transaccional siguiente archivó un vínculo, liberó la adjudicación y conservó el presupuesto. En una conexión nueva se verificaron A COTIZAR, la auditoría de la baja y las dos fechas de emisión originales. Esta prueba usó el requerimiento sintético 1 y los identificadores de RP y renglones del caso de QA.

En una segunda base local, `test/compras/reapertura_rp_test.ps1 -Database compras_orden_test_rp_otr_suite191126 -Port 59517` instaló dos veces la migración completa corregida y pasó 51 comprobaciones JDBC (código 0). Incluyó dos ciclos con OTR y AUT, un RP con OTR y factura juntos, siete combinaciones fiscales bloqueantes y los controles previos del flujo. **PRUEBA UI MANUAL PENDIENTE en QA.** La conexión a su base fue rechazada antes de autenticar (psql 2, Windows 10013) y el portal local rechazó la conexión al puerto 8080. La relectura del requerimiento 48 aquí documentada fue aportada por el operador antes de instalar esta corrección.

**Ejecución externa en QA.** Antes del reintento, el operador leyó el requerimiento 48 activo en RECLAMO (RP), vinculado al RP 58272. Los renglones activos 71869 y 71870 eran OTR con fecha de emisión 16/11/2026 y sin número significativo. El operador informó que la corrección funcionó en QA. Quedan pendientes una relectura compartida posterior a la baja y la prueba del ciclo completo en el portal con la migración consolidada.

### Prueba de instalación consolidada

En PostgreSQL 9.6.5 local, el archivo íntegro `20261119_reapertura_rp.sql` (SHA-256 `50a41febc5db9546e0b44c8cf9797f8789af5d325f70c25ad39c3938a594807f`) se probó sobre el circuito histórico de Compras y Autorizaciones.

| Caso | Resultado comprobado |
| --- | --- |
| Primera instalación y reinstalación | `test/compras/reapertura_rp_test.ps1 -Database compras_orden_test_rp_consolidado_fin191126 -Port 59517` terminó con código 0 y pasaron las 51 comprobaciones JDBC. La instalación creó el registro de notificaciones. La reinstalación conservó el envío 12 en ENVIANDO, el RP histórico 101 con sus dos OTR, la cabecera y el vínculo. |
| Registro de notificaciones anterior sin columna SMTP | El instalador agregó `resultado_smtp` y conservó la fila de envío con resultado nulo. Las siete columnas y cinco restricciones coincidieron con el esquema canónico de notificaciones. |
| Esquema incompatible | Un validador de cabecera de variante desconocida provocó el rollback de la instalación (psql 3). En otro ensayo, la tabla sin clave única sobre el requerimiento produjo 42P10 (psql 3). Una conexión nueva confirmó que la fila ENVIANDO seguía intacta, la columna SMTP se había revertido y la tabla de historial seguía ausente. |

## Rutas del cambio

- `ext-impl/src/ar/com/ospim/autorizaciones/action/DescargarDocumentoCompraReclamoAction.java`
- `ext-impl/src/ar/com/ospim/autorizaciones/action/EditarReclamosEntryAction.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/action/IniciarReclamoPrestacionalCompraAction.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/helper/RequerimientoCompraReclamoPrestacionalHelper.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/service/RequerimientoCompraReclamoPrestacionalServiceImpl.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/service/RequerimientoCompraReclamoPrestacionalServiceUtil.java`
- `ext-impl/src/ar/com/ospim/compras/requerimientos/service/RequerimientoCompraReclamoPrestacionalTransaccion.java`
- `ext-web/docroot/html/portlet/compras/requerimientos/partials/requerimiento_compra_acciones_componente.jsp`
- `ext-web/docroot/html/portlet/autorizaciones/reclamos_prestacionales/busqueda_reclamos_prestacionales.jsp`
- `ext-web/docroot/html/portlet/autorizaciones/reclamos_prestacionales/busqueda_reclamos_prestacionales_seccional.jsp`
- `ext-web/docroot/html/portlet/autorizaciones/reclamos_prestacionales/documentacion_compras.jsp`
- `test/compras/ComprasRolesPermisosTest.java`
- `test/compras/ComprasReservaRpJavaTest.java`
- `test/compras/ComprasComparativaSincronizacionTest.java`
- `test/compras/ComprasReaperturaRpJdbcTest.java`
- `test/compras/fixtures/datos/reapertura_rp.sql`
- `test/compras/reapertura_rp_test.ps1`
- `docs/sql/compras/20261119_reapertura_rp.sql`
- `docs/sql/compras/20261119_reapertura_rp.md`

La tabla operativa conserva su PK por requerimiento. Por eso el JSP y `EditarRequerimientoCompraServiceImpl.tieneCreacionReclamoPrestacional` pueden seguir exigiendo ausencia de vínculo para crear o editar una comparativa. Una BAJA residual queda sujeta a recuperación individual. Las consultas de listados y OC conservan su cardinalidad y el historial se consulta explícitamente.

Como referencia de Autorizaciones se usaron `EditarReclamosEntryAction`, `editar_reclamosprestacionales_entry.jsp` y `editar_borrar_reclamosprestacionales.jsp` para el rechazo visible y la distinción entre RP activo y dado de baja. En Liquidaciones se contrastó `ComprobanteItemServiceUtil.deleteLiquidacionReclamo` con las relaciones físicas verificadas en el catálogo de QA archivado. La descarga sigue validando el par requerimiento/RP, el sitio, la compañía y los permisos de Document Library.
