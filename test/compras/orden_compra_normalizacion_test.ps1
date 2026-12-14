param(
    [Parameter(Mandatory = $true)][string]$TestDatabase,
    [ValidateRange(1, 65535)][int]$TestPort = 55449,
    [string]$EvidenceName = 'normalizacion',
    [string]$PsqlPath = '',
    [switch]$SqlOnly
)
$ErrorActionPreference = 'Stop'
if ($TestDatabase -notmatch '^compras_orden_test_edicion_[a-z0-9_]+$') {
    throw 'Se requiere una base vacia aislada compras_orden_test_edicion_*.'
}
$repoPath = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..'))
$artifactPath = Join-Path $repoPath ('output\orden-compra-qa\' + $EvidenceName)
$latinEncoding = [System.Text.Encoding]::GetEncoding(28591)
if (-not $PsqlPath) {
    $PsqlPath = @('C:\Program Files (x86)\PostgreSQL\9.6\bin\psql.exe',
        'C:\Program Files\PostgreSQL\17\bin\psql.exe') | Where-Object { Test-Path -LiteralPath $_ -PathType Leaf } | Select-Object -First 1
    if (-not $PsqlPath) { $PsqlPath = (Get-Command psql.exe -ErrorAction Stop).Source }
}
New-Item -ItemType Directory -Path $artifactPath -Force | Out-Null
$initialHead = (& git -C $repoPath rev-parse HEAD).Trim()
if ($LASTEXITCODE -ne 0) { throw 'No se pudo registrar HEAD inicial.' }
[System.IO.File]::WriteAllLines((Join-Path $artifactPath 'normalizacion-context.txt'), @(
    ('Inicio America/Buenos_Aires: ' + [DateTimeOffset]::UtcNow.ToOffset([TimeSpan]::FromHours(-3)).ToString('o')),
    ('HEAD inicial: ' + $initialHead),
    ('Base aislada: ' + $TestDatabase + ' Puerto: ' + $TestPort),
    'Estado inicial: OC anterior con moneda/IVA/precios NOT NULL; fuentes y snapshots sinteticos.',
    'Log inicial: sin portal; migracion real dos veces y JDBC productivo con creacion, consulta y concurrencia.',
    'El runner exige base vacia; no crea bases ni inicia o detiene PostgreSQL.'
), $latinEncoding)
$fixture = [System.IO.File]::ReadAllText((Join-Path $PSScriptRoot 'orden_compra_test.sql'), $latinEncoding)
$firstInclude = [regex]::Match($fixture, '(?m)^\\ir ')
if (-not $firstInclude.Success) { throw 'No se encontro el inicio de la instalacion OC del fixture historico.' }
$setup = $fixture.Substring(0, $firstInclude.Index).Replace('compras_orden_test_%', 'compras_orden_test_edicion_%')
$testPath = (Join-Path $PSScriptRoot 'orden_compra_normalizacion_test.sql').Replace('\', '/')
$setup += "`r`n\i '$testPath'`r`n"
if (-not $SqlOnly) {
    $seguimiento = (Join-Path $PSScriptRoot 'orden_seguimiento_test.sql').Replace('\', '/')
    $padrones = (Join-Path $PSScriptRoot 'fixtures\datos\orden_edicion.sql').Replace('\', '/')
    $renombre = (Join-Path $repoPath 'docs\sql\compras\20261120_06_orden_compra_entidad.sql').Replace('\', '/')
    $funcionesOrden = (Join-Path $repoPath 'docs\sql\compras\20261120_03_orden_funciones.sql').Replace('\', '/')
    $descripciones = (Join-Path $repoPath 'docs\sql\compras\20261120_11_descripciones_productos_orden.sql').Replace('\', '/')
    $lugarEntrega = (Join-Path $repoPath 'docs\sql\compras\20261210_orden_lugar_entrega.sql').Replace('\', '/')
    $setup += "\i '$seguimiento'`r`n\i '$renombre'`r`n\i '$funcionesOrden'`r`n\i '$padrones'`r`n\i '$descripciones'`r`n\i '$lugarEntrega'`r`n"
    $lecturas = [IO.File]::ReadAllText((Join-Path $repoPath 'docs\sql\compras\20261120_01_busqueda_funciones.sql'), $latinEncoding)
    foreach ($nombre in @('consulta_cabeceras', 'consulta_detalles_vigentes', 'consulta_requerimiento',
            'consulta_detalle_requerimiento', 'consulta_documentos_resueltos', 'consulta_documentos',
            'consulta_ordenes_medicas', 'consulta_configuracion', 'consulta_empresas_cotizacion', 'consulta_sector_vigente')) {
        $patron = '(?ms)^CREATE OR REPLACE FUNCTION compras\.' + $nombre + '\(.*?^\$func\$;'
        $definicion = [regex]::Match($lecturas, $patron)
        if (-not $definicion.Success) { throw "No se encontro la funcion de prueba $nombre." }
        $setup += $definicion.Value + "`r`n"
    }
}
$fixturePath = Join-Path $artifactPath 'normalizacion-fixture.sql'
[System.IO.File]::WriteAllText($fixturePath, $setup, $latinEncoding)
$previousEncoding = $env:PGCLIENTENCODING
try {
    $env:PGCLIENTENCODING = 'LATIN1'
    $result = @(& $PsqlPath '-X' '-v' 'ON_ERROR_STOP=1' '-h' '127.0.0.1' '-p' $TestPort '-U' 'postgres' '-d' $TestDatabase '-f' $fixturePath 2>&1 | ForEach-Object { $_.ToString() })
    $sqlExit = $LASTEXITCODE
    [System.IO.File]::WriteAllLines((Join-Path $artifactPath 'normalizacion-sql.log'), ($result + ('psql_exit=' + $sqlExit)), $latinEncoding)
    $result | Write-Output
    if ($sqlExit -ne 0) { throw ('SQL normalizacion fallo: ' + $sqlExit) }
} finally {
    $env:PGCLIENTENCODING = $previousEncoding
}
if (-not $SqlOnly) {
    & (Join-Path $PSScriptRoot 'orden_compra_test.ps1') -EvidenceName $EvidenceName -TestDatabase $TestDatabase -TestPort $TestPort
}
