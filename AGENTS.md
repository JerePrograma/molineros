# MOLINEROS - INSTRUCCIONES OBLIGATORIAS PARA CODEX

## 1. Elegir el procedimiento segun el pedido

Leer este archivo completo antes de inspeccionar Git o trabajar en el proyecto.
Aplicar la fila que corresponda y sumar las de las etapas que incluya el pedido.

| Tarea | Controles que corresponden |
| --- | --- |
| Diagnostico de solo lectura | Verificar el checkout (2.1), seguir el flujo afectado y distinguir hechos, hipotesis y evidencia faltante. Dejar el arbol, el indice, los datos y los servicios como se encontraron. |
| Edicion documental | Verificar la base (2.1 y 2.2), comparar el texto previo con HEAD, contrastar lo escrito con sus fuentes, releer el archivo entero y revisar bytes y diff (6). La evidencia es documental. |
| Cambio funcional | Verificar la base, delimitar el cambio y sus contratos (3), reproducir el defecto o definir la aceptacion de la mejora (4). Aplicar las reglas de implementacion (5) y ejecutar las pruebas afectadas. |
| Prueba de UI | Si se pide validar un recorrido o cambia el comportamiento observable del portal, aplicar 4.2 en el entorno indicado. Usar datos y operaciones autorizados para ese entorno. |
| Publicacion en Git | Aplicar 7.1 a una entrega que incluya commit o push. Una solicitud de edicion local para revisar termina con el diff sin preparar. |
| Despliegue | Aplicar 7.2 cuando el pedido incluya instalar artefactos u operar la instancia destino. Un push por si solo no autoriza un despliegue. |

Respetar el alcance indicado. Si una operacion necesaria contradice una regla
vigente, explicar el conflicto y pedir una decision antes de esa operacion.
Continuar lo independiente que siga autorizado. No interpretar el silencio como
permiso para ampliar alcance, modernizar o modificar contratos.

## 2. Git y proteccion del trabajo existente

### 2.1 Al inicio de toda tarea

Desde PowerShell, comprobar el directorio y el remoto antes de los demas
comandos Git. Repetir el control si cambia la sesion o el directorio de trabajo.

~~~powershell
Set-Location -LiteralPath 'C:\wsmolineros\ext' -ErrorAction Stop
$root = git rev-parse --show-toplevel
if ($LASTEXITCODE -ne 0 -or $root -ne 'C:/wsmolineros/ext') {
    throw 'Raiz incorrecta o no verificable.'
}
$origin = git remote get-url origin
if ($LASTEXITCODE -ne 0 -or $origin -cne 'https://github.com/JerePrograma/molineros.git') {
    throw 'Remoto incorrecto o no verificable.'
}
git status --short
git branch --show-current
git rev-parse HEAD
git log -1 --oneline
~~~

Registrar rama, SHA inicial y rutas con cambios, incluidos los preparados y
los no rastreados. Verificar el resultado de cada comando antes del paso que
dependa de el. Ante raiz o remoto incorrectos, detener la operacion sin cambiar
la configuracion. El unico checkout es el de arriba. Trabajar y publicar en
`main` / `origin/main`. No crear ramas ni PR salvo pedido expreso.

### 2.2 Antes de modificar archivos

1. Para cada ruta afectada con trabajo previo, leer `git diff HEAD -- <ruta>`,
   `git diff --cached -- <ruta>` y `git diff -- <ruta>`. Si la ruta ya existe
   sin rastrear, leerla. Preservar su contenido y los cambios que el usuario dejo preparados.
   Si un cambio se superpone y no se puede integrar sin perder esa intencion,
   detener esa edicion e indicar la ruta y el bloque. Dejar intacto lo ajeno.
2. Ejecutar `git fetch origin --prune`. Si ya se esta en `main`, conservarla.
   En otra rama o con HEAD separado, usar `git switch main` solo si el arbol y
   el indice estan limpios y se conoce el destino del trabajo local. Si hay un
   merge en curso, conflictos o cambios que se trasladarian, conservar el estado
   y pedir una decision. Un diagnostico de solo lectura informa la rama observada.
3. Ya en `main`, leer `git rev-list --left-right --count main...origin/main`.
   El primer numero cuenta commits solo locales y el segundo solo remotos. Dos
   ceros indican la misma base. Si solo falta historia remota, revisar las rutas entrantes
   y ejecutar `git merge --ff-only origin/main` cuando se pueda preservar el
   trabajo local. Si solo hay commits locales, conservarlos e identificarlos.
   Si ambos lados avanzaron, detener la integracion inicial e informar los SHA.
   Tras una actualizacion, volver a registrar HEAD, estado y diffs afectados.
4. Un fetch fallido deja la referencia de seguimiento sin refrescar. Para una
   edicion local se puede comprobar por separado que HEAD en `main`,
   `origin/main` y el SHA actual de `refs/heads/main` en el remoto autorizado
   coinciden. Registrar como se consulto y el fallo del fetch. Si la base sigue
   sin verificar, continuar el diagnostico y resolver ese punto antes de editar.

Quedan prohibidos `git reset --hard`, `git clean -fd`, `git checkout -- .`,
`git restore .`, `git stash`, `git rebase`, `git push --force`,
`git push --force-with-lease`, `git add .`, `git add -A` y equivalentes que
descarten, oculten o mezclen trabajo ajeno. No cambiar de clon ni de worktree.

## 3. Alcance y referencia antes del cambio funcional

Seguir los archivos nombrados, sus callers, contratos, dependencias directas
indispensables y pruebas focalizadas. Revisar Struts, Tiles o configuracion
global solo ante una incompatibilidad concreta con la ruta afectada. Evitar
limpieza, reformateo general, renombrados, capas o helpers genericos para un
unico caso, cambios esteticos y refactorizaciones ajenas al pedido.

Buscar por clase, metodo, etiqueta o comportamiento. Empezar en el modulo
afectado, seguir en Liquidaciones y luego en Autorizaciones hasta encontrar
una referencia aplicable. Limitar la busqueda a las raices pertinentes.

    ext-impl/src/ar/com/ospim/liquidaciones
    ext-web/docroot/html/portlet/liquidaciones
    ext-impl/src/ar/com/ospim/autorizaciones
    ext-web/docroot/html/portlet/autorizaciones

Al crear o redisenar una implementacion (accion, servicio, consulta, validacion,
documento, correo, permiso o control de UI), identificar ademas un ejemplo real
de Liquidaciones o Autorizaciones. Para cualquier interfaz nueva o modificada,
indicar el JSP analogo de uno de esos dos modulos antes de editar la vista o
su HTML, CSS o JavaScript. Para una
correccion interna puntual sobre un patron existente basta identificar el punto
que se corrige y el comportamiento que se reutiliza. Si se requiere una
referencia y no se encuentra, indicar donde se busco y pedir una decision
antes de implementar. Adaptar el patron sin acoplar modulos en tiempo de ejecucion.

Antes de la primera edicion funcional, registrar en la conversacion alcance,
defecto reproducido o criterio de aceptacion, rutas candidatas, contrato, diff
minimo, pruebas y riesgos. Para la referencia elegida dar ruta y simbolo o
JSP, comportamiento reutilizado, diferencias necesarias y por que aplica.
Para texto basta indicar archivo, inconsistencia y fuente de verificacion.

## 4. Diagnostico, pruebas y evidencia

### 4.1 Reproducir y probar por capa

Para un defecto, registrar antes del cambio el entorno, fecha y hora, HEAD y
cambios locales relevantes, estado inicial, entrada, pasos, resultado esperado
y observado. En una prueba que usa el portal, tomar hora o posicion inicial
del log para aislar esa operacion. Reproducir por la entrada normal afectada o
con una prueba focalizada que ejecute la misma condicion y muestre la falla.
Una captura, un relato o leer el codigo orienta el diagnostico. Identificar su
origen y que falta para reproducir. Si la causa sigue siendo una hipotesis,
continuar el diagnostico antes de modificar.

Para una mejora, definir el caso de aceptacion y la conducta previa a conservar.
Ejecutar los casos pertinentes, incluidos rechazo, permisos, datos legacy,
concurrencia o reintento cuando el cambio afecte esos contratos. Una prueba
automatizada exige ejecutar una entrada con datos definidos, comprobar una
expectativa y registrar comando, resultado y codigo de salida. Indicar la capa
ejercida y las dependencias simuladas. Un analisis de fuentes prueba solo la
condicion estatica inspeccionada. Un build acredita lo que compilo. Repetir las
pruebas afectadas despues de cualquier ajuste o integracion. Para un defecto,
volver a ejecutar el caso que fallo y comprobar el resultado esperado.

### 4.2 Verificar un recorrido del portal

Usar la sesion autenticada preparada por el usuario en el entorno indicado.
El portal local configurado es `http://127.0.0.1:8080/web/guest`. Para
acreditar un recorrido de punta a punta, ejecutar personalmente la navegacion,
identificar rol, URL, registro y accion, y correlacionar estas observaciones:

| Observacion | Evidencia minima |
| --- | --- |
| Estado visible | Controles disponibles, datos iniciales, accion efectuada y mensaje, campos y controles finales. |
| Resultado del servidor | Peticion y respuesta de esa operacion y ese registro. Comprobar la confirmacion o el rechazo funcional segun el contrato. Revisar consola y tramo correspondiente del log backend. |
| Estado persistido | Para una escritura, releer el registro desde el servidor con una nueva consulta del portal o de la base autorizada. Comprobar los valores y efectos esperados, incluso ante un rechazo o posible duplicado. Para una consulta, contrastar el resultado con los datos esperados. |

El formulario puede conservar los datos aunque se desconozca el resultado.
Una alerta, un HTTP 200 o un log sin errores son evidencia insuficiente
para concluir que hubo guardado o rollback. Si falta confirmacion, conservar
campos, bloqueo de doble envio, token/nonce e idempotencia. Consultar el estado
antes de repetir. Reintentar solo cuando el contrato lo permita y sea seguro
hacerlo con el estado y token vigentes.

Si faltan navegador, sesion, servidor, logs o acceso al dato, ejecutar las
verificaciones independientes disponibles. Marcar la evidencia que falta y el
motivo. Usar `PRUEBA UI MANUAL PENDIENTE` si queda pendiente la navegacion
propia. Identificar los clics de terceros como ejecucion externa. Un recorrido
parcial se informa con el ultimo paso comprobado.

## 5. Compatibilidad, capas y seguridad

- Usar el JDK 8 del entorno. `build.properties` fija por defecto
  `ant.build.javac.source=1.5` y `ant.build.javac.target=1.5`. Consultar en
  `build-common.xml` la precedencia de propiedades de usuario, equipo, ext y
  base. Con esos valores no se admiten diamond ni try-with-resources. Comprobar
  el nivel efectivo antes de usar una construccion. No introducir lambdas,
  streams, Optional, var, records, switch expressions ni text blocks. Usar
  construcciones presentes en el proyecto y validar con el build focalizado.
- Mantener contratos de Liferay 5.2, JSP, Struts y Tiles existentes. En la UI
  respetar ES5 y el jQuery del portal. No introducir fetch, Promises, async/await,
  arrow functions, let, const, template literals, APIs modernas de Liferay,
  frameworks y dependencias nuevas.
- Reutilizar de la vista de referencia fieldset/legend,
  block-labels, lfr-table, taglibs, portlet:namespace, clases, iconos, botones,
  popups y grillas existentes. Mantener dimensiones, etiquetas, orden,
  alineacion, espacios, estados disabled/readonly, teclado y compatibilidad del
  navegador. No sustituir la disposicion por Flexbox/Grid si el patron no los
  usa ni deformar una pantalla para reutilizar un componente.
- En SQL de Compras respetar el objetivo PostgreSQL 9.6.5 documentado en
  `docs/sql/compras/20260922_compras_fuente_verdad_produccion.md`. Conservar
  las funciones existentes y verificar el ambiente efectivo cuando importe.

### Fronteras de Compras

| Capa | Responsabilidad |
| --- | --- |
| JSP / JavaScript ES5 | Presentacion y composicion / comportamiento de interfaz. |
| Action | Adaptacion HTTP, permisos y coordinacion. |
| Helper | Validacion y reglas funcionales. |
| ServiceUtil | Delegacion. |
| ServiceImpl | JDBC, conexion, llamada a la funcion y mapeo. |
| PostgreSQL | Persistencia y operaciones atomicas cuando el contrato ya usa funciones. |

No agregar SQL a JSP, JavaScript, Action o Helper ni llevar reglas funcionales
a ServiceImpl si ya existe la separacion Action/Helper. Mantener las capas
salvo cambio solicitado, las firmas, parametros, IDs, atributos de request y
sesion, URLs, struts_action, forwards, nombres de botones y contratos AJAX.

La validacion autoritativa se hace en el servidor. Verificar identidad, rol,
permisos, parametros, token/nonce y estado vigente. Mantener el rechazo seguro
(fail-closed), prevencion de doble envio, idempotencia, concurrencia, transacciones
y compensacion de documentos en fallos parciales. Distinguir datos, validacion,
permisos, concurrencia, persistencia, SMTP, Document Library e infraestructura.
No simular exito, silenciar excepciones, usar catch vacios, exponer trazas al
usuario, saltar controles o modificar la base para hacer pasar una prueba.
No hardcodear correos, usuarios ni claves. No guardar credenciales en el
repo, .codex, scripts, prompts, logs o commits ni volcar datos sensibles.

## 6. Bytes y diff de toda edicion

Guardar los archivos de texto creados o modificados en ISO-8859-1 sin BOM con
una codificacion explicita. Este AGENTS.md usa solo ASCII y casillas Markdown.
Antes y despues, revisar bytes y finales de linea de cada ruta. Consultar
`git ls-files --eol -- <ruta>` y `.gitattributes`, incluidas las excepciones
`-text`. Respetar los finales del bloque editado y las diferencias entre indice
y copia de trabajo. Conservar intactos los bytes ajenos al cambio y los binarios.

Comprobar ausencia de BOM UTF-8 y UTF-16 LE/BE, de U+FFFD y de mojibake
asociado a U+00C3/U+00C2. Revisar tildes y enies en la lectura prevista.
Como ISO-8859-1 asigna un caracter a cada byte, una decodificacion sin
error resulta insuficiente. En este archivo comprobar ademas que todo byte sea < 128.

~~~text
git diff --check
git status --short
git diff --stat
git diff -- <rutas-exactas-modificadas>
~~~

Leer el diff completo y, en una edicion documental, el archivo final completo.
Para archivos nuevos, revisar directamente el contenido. Distinguir cambios
propios, previos y preparados. Si un control global falla en una ruta ajena,
informarlo y comprobar tambien las rutas propias. Verificar alcance, contratos,
referencia aplicable, encoding y ausencia de debug, imports sobrantes,
hardcodes, bypasses o recodificacion accidental.

## 7. Publicacion y despliegue

### 7.1 Commit y push

La entrega habitual de cambios sigue la politica de publicacion de
`docs/CONFIGURACION_TRABAJO_MOLINEROS.md`, salvo indicacion contraria. Respetar
pedidos de solo lectura o edicion local. Para un commit sin push, completar
solo los pasos 1 y 2. Para publicar un commit ya creado, verificar su SHA y
alcance en el paso 1 y seguir con los pasos 3 y 4.

1. Revisar indice, diff, pruebas y commits que saldrian en el push. Preservar
   lo preparado por el usuario. Si una ruta mezcla trabajo ajeno y propio o
   el indice incluye cambios ajenos, separar solo lo autorizado sin desarmar
   lo previo. Si no es posible o hay commits de alcance dudoso, detener la
   publicacion e indicar las rutas o SHA.
2. Cuando haya cambios autorizados para confirmar, agregar solo rutas exactas con `git add -- <ruta>`. Ejecutar
   `git status --short`, `git diff --cached --check`, `git diff --cached --stat`
   y leer `git diff --cached` completo. Crear un commit detallado en espanol.
3. Antes del push, ejecutar `git fetch origin --prune`. Si el remoto avanzo
   despues de la base verificada, revisar los commits y rutas entrantes e
   integrar por merge, sin rebase, preservando trabajo local. Resolver solo
   conflictos triviales propios. Ante conflicto ajeno o no trivial, detenerse,
   registrar estado y pedir una decision. Repetir las pruebas afectadas.
4. Verificar con `git remote get-url --push --all origin` que el unico destino
   sea el repositorio de 2.1. Publicar con
   `git push origin main:main`. Ante rechazo, informar y reevaluar la base.
   Verificar `git rev-parse main`, `git rev-parse origin/main`,
   `git merge-base --is-ancestor <commit-a-publicar> origin/main` y
   `git status --short --branch`. Ambos SHA deben coincidir y el commit debe
   estar contenido en el remoto.

### 7.2 Build, servicios y despliegue

Usar exclusivamente el entorno configurado para Molineros en esta estacion.

    JAVA_HOME=C:\Program Files\Java\jdk1.8.0_251
    ANT_HOME=C:\wsmolineros\tools\apache-ant-1.10.17
    CATALINA_HOME=C:\apache-tomcat-8.5.23
    CATALINA_BASE=C:\apache-tomcat-8.5.23

Leer las acciones del perfil local `.codex/environments/environment.toml` y
comprobar rutas, ejecutables y destino antes de usarlas. El perfil se instala
por estacion. Donde falte, indicar que queda pendiente verificar.

- Usar *Diagn&oacute;stico Molineros*, `Estado Tomcat`, `Ver log` y
  `Errores recientes` para las comprobaciones pertinentes.
- `Build Java focalizado` ejecuta el target `compile` de ext-service,
  ext-impl y ext-web en ese orden, seguido de `git diff --check`. Distinguir
  el resultado de cada paso. Validar JSP y navegacion cuando correspondan.
- `Abrir portal` abre la URL local de 4.2. Antes de `Iniciar Tomcat`,
  comprobar el listener en 8080. Si esta ocupado, identificar PID, ejecutable
  y CommandLine antes de actuar. Evitar una segunda instancia. Para
  `Detener Tomcat`, verificar la instancia y usar shutdown.bat. No matar
  procesos a ciegas. El uso de fuerza requiere autorizacion expresa.
- Para desplegar, verificar ambiente, artefacto, procedimiento y alcance
  autorizados. Los targets por defecto de `build.xml` y `ext-web/build.xml`
  son `deploy`. No invocar Ant sin target como diagnostico ni inventar comandos
  de build o deploy. Verificar el artefacto instalado y el smoke test del flujo
  en el destino. No ejecutar `ant clean` ni eliminar automaticamente logs,
  temp, work o webapps\ROOT de Tomcat.

## 8. Cierre proporcional a la tarea

- [ ] En toda entrega, identificar el checkout, rama, HEAD revisado, resultado,
  evidencia, limitaciones y pendientes con su motivo.
- [ ] Para una edicion, informar archivos y motivo, HEAD inicial y final,
  metodo de verificacion de bytes y diff, y estado del trabajo previo.
- [ ] Para cambio funcional, publicacion o despliegue, dar el informe completo
  de las etapas realizadas: referencia, contratos y efectos, comandos y
  codigos de salida, pruebas aprobadas, fallidas o sin ejecutar, fallos
  preexistentes y riesgos. En UI distinguir ejecucion propia, externa y pendiente.
- [ ] En publicacion, registrar commit, resultado del push y SHA local y remoto.
  En despliegue, identificar entorno, artefacto y pruebas en destino. Para
  declarar que un cambio esta listo para produccion se requieren build completo
  y smoke tests reales.