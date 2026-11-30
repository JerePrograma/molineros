param(
    [Parameter(Mandatory=$true)][ValidatePattern('^compras_orden_test_rp_[a-z0-9_]+$')][string]$Database,
    [Parameter(Mandatory=$true)][ValidateRange(1,65535)][int]$Port
)
$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$work = New-Item -Type Directory -Path (Join-Path $env:TEMP ('prueba-rp-' + [guid]::NewGuid()))
$pg = 'C:\Program Files (x86)\PostgreSQL\9.6\bin\psql.exe'
$jdk = 'C:\Program Files\Java\jdk1.8.0_251\bin'
$latin = [Text.Encoding]::GetEncoding(28591)
# Los scripts SQL y los archivos que genera el runner estan en ISO-8859-1.
$psqlArgs = @('-X','-w','-h','127.0.0.1','-p',"$Port",'-d',$Database,'-v','ON_ERROR_STOP=1','-c','\encoding LATIN1')
function EjecutarSql($ruta) {
    & $pg @psqlArgs -f $ruta
    if ($LASTEXITCODE -ne 0) { throw "Fallo de psql en $ruta ($LASTEXITCODE)." }
}
function Leer($ruta) {
    return [IO.File]::ReadAllText((Join-Path $repo $ruta), $latin).Replace("`r`n","`n")
}
Set-Location -LiteralPath $repo
# Reusar el esquema sintetico de Compras; su primera sentencia comprueba que la BD esta vacia.
$base = Leer 'test/compras/orden_compra_test.sql'
$fin = $base.IndexOf('INSERT INTO compras.sector_requerimiento')
if ($fin -lt 0) { throw 'No se encontro el limite del esquema sintetico de OC.' }
$init = Join-Path $work 'esquema.sql'
[IO.File]::WriteAllText($init, $base.Substring(0,$fin), $latin)
EjecutarSql $init
EjecutarSql (Join-Path $PSScriptRoot 'fixtures/datos/reapertura_rp.sql')
EjecutarSql (Join-Path $repo 'docs/sql/compras/20261014_baja_vinculo_reclamo_prestacional.sql')
# Instalar la funcion de validacion real, como estaba tras normalizar afiliados.
$origen = Leer 'docs/sql/compras/20261102_normalizar_afiliado_requerimiento.sql'
$marca = '$ddl_normalizar_validar_requerimiento_fila$'
$partes = $origen.Split(@($marca), [StringSplitOptions]::None)
if ($partes.Length -ne 3) { throw 'Definicion del trigger no reconocida.' }
$validador = Join-Path $work 'validador.sql'
$ddl = $partes[1] + "`nCREATE TRIGGER validar BEFORE INSERT OR UPDATE ON compras.requerimiento FOR EACH ROW EXECUTE PROCEDURE compras.validar_requerimiento_fila();"
[IO.File]::WriteAllText($validador, $ddl, $latin)
$migracion = Join-Path $repo 'docs/sql/compras/20261119_reapertura_rp.sql'
# Forzar un error del ultimo bloque, despues de crear notificaciones, historial y funciones.
$variante = Join-Path $work 'variante-validador.sql'
[IO.File]::WriteAllText($variante, "CREATE OR REPLACE FUNCTION compras.validar_requerimiento_fila() RETURNS trigger LANGUAGE plpgsql AS 'BEGIN RETURN NEW; END;';", $latin)
EjecutarSql $variante
try {
    $ErrorActionPreference = 'Continue'
    $diagnostico = & $pg @psqlArgs -v VERBOSITY=verbose -f $migracion 2>&1 | Out-String
    $codigo = $LASTEXITCODE
} finally {
    $ErrorActionPreference = 'Stop'
}
if ($codigo -ne 3 -or $diagnostico -notmatch 'Variante\s+desconocida de validar_requerimiento_fila') {
    throw "No se alcanzo el rechazo del validador al final del instalador ($codigo): $diagnostico"
}
$consulta = "SELECT to_regclass('compras.requerimiento_autorizacion_notificacion') IS NULL AND to_regclass('compras.requerimiento_reclamo_prestacional_historial') IS NULL AND to_regprocedure('compras.validar_dependencias_reapertura_rp(integer,integer)') IS NULL"
$sinCambios = & $pg @psqlArgs -At -c $consulta
if ($LASTEXITCODE -ne 0 -or $sinCambios -cne 't') { throw 'El fallo posterior dejo DDL persistido o no pudo verificarse.' }
Write-Output 'OK Fallo tardio revierte notificaciones, historial y funcion de reapertura en una transaccion.'
EjecutarSql $validador
EjecutarSql $migracion
# Solo los lectores del popup de comparativa requieren los catalogos ajenos al fixture.
# La restriccion de cantidades, el adjudicador, los triggers y el backfill son los del instalador.
$cantidades = Leer 'docs/sql/compras/20261126_cantidad_adjudicada.sql'
$inicioLectores = $cantidades.IndexOf('CREATE OR REPLACE FUNCTION compras.listar_detalles_omitidos_por_adjudicacion(')
$inicioAdjudicador = $cantidades.IndexOf('CREATE OR REPLACE FUNCTION compras.actualizar_detalle_adjudicado(')
if ($inicioLectores -lt 0 -or $inicioAdjudicador -le $inicioLectores) { throw 'No se reconocio el DDL de cantidades.' }
$cantidadesFixture = Join-Path $work 'cantidades.sql'
[IO.File]::WriteAllText($cantidadesFixture, $cantidades.Remove($inicioLectores,$inicioAdjudicador-$inicioLectores), $latin)
EjecutarSql $cantidadesFixture
$migracionEstados = Join-Path $repo 'docs/sql/compras/20261128_reapertura_rp_estados.sql'
EjecutarSql $migracionEstados
# La base sintetica contiene el dominio RP. Cargar las funciones JDBC reales que usa este flujo.
$ddlJdbc = @()
$dominios = @(
    @{ archivo = '20261120_01_busqueda_funciones.sql'; nombres = @('consulta_configuracion') },
    @{ archivo = '20261120_02_edicion_funciones.sql'; nombres = @('usuario_conexion_compras','actualizar_estado_vigente') },
    @{ archivo = '20261120_04_rp_notificaciones_funciones.sql'; nombres = @(
        'rp_vinculo_requerimiento','rp_vinculos_requerimientos','rp_vinculos_por_reclamo',
        'rp_requerimientos_por_reclamo','rp_bloquear_reclamo','rp_bloquear_vinculos_por_reclamo',
        'rp_guardar_baja_vinculo','rp_bloquear_cabecera_reserva','rp_insertar_reserva',
        'rp_confirmar_vinculo','rp_actualizar_vinculo','rp_eliminar_reserva',
        'rp_bloquear_reclamo_por_requerimiento','rp_bloquear_vinculo_por_requerimiento',
        'bloquear_fila_requerimiento','rp_guardar_observacion_estado') }
)
foreach ($dominio in $dominios) {
    $fuente = Leer ('docs/sql/compras/' + $dominio.archivo)
    foreach ($nombre in $dominio.nombres) {
        $patron = '(?ms)^CREATE OR REPLACE FUNCTION compras\.' + [regex]::Escape($nombre) + '\(.*? AS (?<delim>\$\w*\$).*?^\k<delim>;'
        $funcion = [regex]::Matches($fuente, $patron)
        if ($funcion.Count -ne 1) { throw "No se encontro la definicion JDBC de $nombre en $($dominio.archivo)." }
        $ddlJdbc += $funcion[0].Value
    }
}
$archivoJdbc = Join-Path $work 'funciones-jdbc.sql'
[IO.File]::WriteAllLines($archivoJdbc, $ddlJdbc, $latin)
EjecutarSql $archivoJdbc
$cp = @($work.FullName,'ext-impl/classes','ext-service/classes','lib/global/*','lib/portal/*','ext-lib/global/*',
    'C:\apache-tomcat-8.5.23\lib\*','C:\apache-tomcat-8.5.23\webapps\ROOT\WEB-INF\classes',
    'C:\apache-tomcat-8.5.23\webapps\ROOT\WEB-INF\lib\*') -join ';'
$rp = 'ext-impl/src/ar/com/ospim/compras/requerimientos'
$src = @("$rp/helper/RequerimientoCompraReclamoPrestacionalHelper.java","$rp/service/RequerimientoCompraReclamoPrestacionalServiceImpl.java",
    "$rp/service/RequerimientoCompraReclamoPrestacionalServiceUtil.java","$rp/service/RequerimientoCompraReclamoPrestacionalTransaccion.java",
    "$rp/helper/ConfiguracionComprasHelper.java","$rp/service/BusquedaRequerimientoCompraServiceImpl.java",
    "$rp/service/FuncionesComprasJdbc.java","$rp/service/EditarRequerimientoCompraServiceImpl.java",
    'test/compras/ComprasReaperturaRpJdbcTest.java')
& "$jdk\javac.exe" -encoding ISO-8859-1 -source 1.5 -target 1.5 -classpath $cp -d $work.FullName @src
if ($LASTEXITCODE -ne 0) { throw "javac fallo ($LASTEXITCODE)." }
$log = Join-Path $work 'log4j.properties'
[IO.File]::WriteAllText($log, "log4j.rootLogger=WARN,consola`nlog4j.appender.consola=org.apache.log4j.ConsoleAppender`nlog4j.appender.consola.layout=org.apache.log4j.PatternLayout`n", $latin)
& "$jdk\java.exe" ("-Dlog4j.configuration=" + ([Uri]$log).AbsoluteUri) -cp $cp ComprasReaperturaRpJdbcTest $Database $Port
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

# La suite deja un envio pendiente (req 12), el RP 101 archivado y sus dos lineas OTR.
$estadoInstalado = @'
SELECT row_to_json(n), row_to_json(h), row_to_json(rp), row_to_json(p), row_to_json(r), row_to_json(v)
FROM compras.requerimiento_autorizacion_notificacion n
CROSS JOIN compras.requerimiento_reclamo_prestacional_historial h
JOIN autorizaciones.reclamos_prestacionales rp ON rp.id = h.id_reclamo_prestacional
JOIN autorizaciones.reclamos_prestacionales_prestaciones p ON p.id_reclamo_prestacional = rp.id
JOIN compras.requerimiento r ON r.id_requerimiento = h.id_requerimiento
JOIN compras.requerimiento_reclamo_prestacional v ON v.id_requerimiento = r.id_requerimiento
WHERE n.id_requerimiento = 12 AND n.estado_envio = 'ENVIANDO'
  AND h.id_requerimiento = 1 AND rp.id = 101 AND rp.baja_fecha = h.baja_fecha
  AND p.comprobante_tipo = 'OTR' AND p.comprobante_fecha = DATE '2026-11-16'
ORDER BY p.id;
'@
$antes = @(& $pg @psqlArgs -At -c $estadoInstalado)
if ($LASTEXITCODE -ne 0 -or $antes.Count -ne 2) { throw 'Faltan los datos esperados para probar la reinstalacion.' }
EjecutarSql $migracion
EjecutarSql $migracionEstados
$despues = @(& $pg @psqlArgs -At -c $estadoInstalado)
if ($LASTEXITCODE -ne 0 -or $despues.Count -ne 2 -or ($antes -join "`n") -cne ($despues -join "`n")) {
    throw 'La reinstalacion no conservo los registros o no pudo verificarse.'
}
Write-Output 'OK Reinstalacion conserva envio, historial, RP, compras y comprobantes OTR.'
exit 0
