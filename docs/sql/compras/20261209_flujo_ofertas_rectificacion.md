# Flujo de ofertas y rectificacion de Compras

Decisiones confirmadas el 09/12/2026.

- ABM incorpora prestadores activos y registra propuestas en todos los estados activos, con RP, OC o movimientos.
- Una oferta vigente por prestador. Conservar los PDF y datos de cada version anterior.
- Rectificar admite otro prestador y tambien nuevos importes, cantidades y condiciones del mismo prestador.
- En PARA AUTORIZAR se actualiza la solicitud pendiente sin enviar correo. Conservar el antecedente.
- ABM corrige o desvincula un RP asociado por error con motivo, validando ambos expedientes y la ausencia de OC y movimientos.
- Se permiten propuestas de alta, baja y sustitucion de productos con RP. Los cambios que requieren Autorizaciones quedan pendientes antes de aplicarse.
- Al aplicar, conservar RP y autorizacion cuando corresponda. Sustituir OC reversible; con liquidacion o pago registrar pendiente del area titular.

## Criterios de entrega

1. Registrar propuestas sin modificar los valores comerciales aplicados.
2. Comparar la adjudicacion persistida con la oferta propuesta, incluso si el prestador es el mismo.
3. Versionar en la misma transaccion que el PDF y la comparativa, preservando compensacion e idempotencia.
4. Mostrar los controles segun permiso, estado real y operacion. Formato legacy de Liquidaciones.
5. Verificar registros con RP y estado discordante, permisos, rechazos, concurrencia e historial.
6. Completar los casos de QA segun sus precondiciones reales antes de presentarlos como listos.

## Verificacion de base

Checkout C:\wsmolineros\ext, main, HEAD db2cb3932e7883b22f24b6984ede46f7531d226a.
FETCH_HEAD no admite escritura. HEAD, origin/main y refs/heads/main consultada con Git/OpenSSL coinciden.
Se preserva el trabajo previo y el indice. Referencia de UI: liquidaciones/editar_liquidacion.jsp, fieldset block-labels, lfr-table y botonera.

## Cierre del 10/12/2026

El detalle de clases, SQL, pruebas y pendientes esta en `20261210_cierre_refactor_abm.md`.
Paquete generado: `20261210_actualizar_abm_compras.sql`. Instalacion en QA y prueba UI manual pendientes.
