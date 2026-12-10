param([ValidateRange(1024,65535)][int]$Puerto)
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath 'C:\wsmolineros\ext'
$raiz = git rev-parse --show-toplevel
if ($LASTEXITCODE -ne 0 -or $raiz -ne 'C:/wsmolineros/ext') { throw 'Raiz de pruebas incorrecta.' }
$remoto = git remote get-url origin
if ($LASTEXITCODE -ne 0 -or $remoto -cne 'https://github.com/JerePrograma/molineros.git') { throw 'Remoto incorrecto.' }
if (-not $Puerto) { throw 'Indique el puerto de la instancia PostgreSQL 9.6.5 temporal.' }
$pg = 'C:\Program Files (x86)\PostgreSQL\9.6\bin'
$jdk = 'C:\Program Files\Java\jdk1.8.0_251\bin'
$base = 'compras_cambio_adj_test_' + (Get-Random)
$salida = Join-Path $env:TEMP $base
New-Item -ItemType Directory -Path $salida -ErrorAction Stop | Out-Null
$endpoint = @('-w','-h','127.0.0.1','-p',$Puerto,'-U','postgres')
& (Join-Path $pg 'createdb.exe') @endpoint $base
if ($LASTEXITCODE -ne 0) { throw 'No se pudo crear la base temporal.' }
Write-Output ('Base de prueba: ' + $base)
& (Join-Path $pg 'psql.exe') @endpoint -X -d $base -v ON_ERROR_STOP=1 -f 'test/compras/solicitud_cambio_adjudicado_test.sql'
if ($LASTEXITCODE -ne 0) { throw 'Fallo al preparar la prueba SQL.' }
$entradas = @($salida,'ext-impl\classes','ext-impl\build\classes','ext-service\classes','ext-web\docroot\WEB-INF\classes')
foreach ($carpeta in @('lib\global','lib\portal','lib\development','ext-lib\global','modules','ext-web\docroot\WEB-INF\lib')) {
    $entradas += @(Get-ChildItem -LiteralPath $carpeta -Filter '*.jar' -ErrorAction SilentlyContinue |
        Where-Object { $_.Length -gt 10 -and $_.Name -ne 'ecj.jar' } | ForEach-Object { $_.FullName })
}
$classpath = $entradas -join ';'
$fuentes = @('test\compras\ComprasCambioAdjudicadoTransaccionTest.java')
foreach ($archivo in @('beans\CambioAdjudicadoCompra.java','helper\CambioAdjudicadoCompraHelper.java',
        'service\EditarRequerimientoCompraServiceUtil.java','service\EditarRequerimientoCompraServiceImpl.java')) {
    $fuentes += Join-Path 'ext-impl\src\ar\com\ospim\compras\requerimientos' $archivo
}
& (Join-Path $jdk 'javac.exe') -encoding ISO-8859-1 -source 1.5 -target 1.5 -classpath $classpath -sourcepath 'ext-impl\src;ext-service\src;ext-web\docroot\WEB-INF\src' -d $salida @fuentes
if ($LASTEXITCODE -ne 0) { throw 'No se pudo compilar con JDK 8.' }
& (Join-Path $jdk 'java.exe') -classpath $classpath ComprasCambioAdjudicadoTransaccionTest $base $Puerto
if ($LASTEXITCODE -ne 0) { throw 'Fallo en orquestacion Java / PostgreSQL.' }
