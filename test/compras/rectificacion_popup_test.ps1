$ErrorActionPreference = 'Stop'
$repoPath = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..'))
Set-Location -LiteralPath $repoPath
if ((git rev-parse --show-toplevel).Trim() -ne 'C:/wsmolineros/ext' -or
    (git remote get-url origin).Trim() -ne 'https://github.com/JerePrograma/molineros.git') { throw 'Repositorio incorrecto.' }
$salida = Join-Path $repoPath 'tmp\rectificaciones_popup_java'
New-Item -ItemType Directory -Path $salida -Force | Out-Null
$classpathEntries = @($salida, (Join-Path $repoPath 'ext-impl\classes'), (Join-Path $repoPath 'ext-service\classes'))
foreach ($folder in @('lib\global','lib\portal','lib\development','ext-lib\global','modules')) {
    $classpathEntries += @(Get-ChildItem -LiteralPath (Join-Path $repoPath $folder) -Filter '*.jar' -ErrorAction SilentlyContinue |
        Where-Object { $_.Length -gt 10 -and $_.Name -ne 'ecj.jar' } | ForEach-Object { $_.FullName })
}
$classpath = $classpathEntries -join ';'
$fuentes = @('ext-impl\src\ar\com\ospim\compras\requerimientos\action\RectificacionCompraPopup.java',
    'ext-impl\src\ar\com\ospim\compras\requerimientos\action\RequerimientoCompraGuardadoToken.java',
    'test\compras\ComprasRectificacionPopupTest.java')
$ErrorActionPreference = 'Continue'
$compilacion = @(& 'C:\Program Files\Java\jdk1.8.0_251\bin\javac.exe' '-encoding' 'ISO-8859-1' '-source' '1.5' '-target' '1.5' '-classpath' $classpath '-d' $salida @fuentes 2>&1 | ForEach-Object { $_.ToString() })
$codigoCompilacion = $LASTEXITCODE
$ErrorActionPreference = 'Stop'
[IO.File]::WriteAllLines((Join-Path $salida 'javac.log'), $compilacion, [Text.Encoding]::GetEncoding(28591))
if ($codigoCompilacion -ne 0) { $compilacion | Write-Output;throw 'Fallo javac.' }
$ErrorActionPreference = 'Continue'
$resultado = @(& 'C:\Program Files\Java\jdk1.8.0_251\bin\java.exe' '-Djava.awt.headless=true' '-cp' $classpath 'ComprasRectificacionPopupTest' 2>&1 | ForEach-Object { $_.ToString() })
$codigoJava = $LASTEXITCODE
$ErrorActionPreference = 'Stop'
[IO.File]::WriteAllLines((Join-Path $salida 'java.log'), $resultado, [Text.Encoding]::GetEncoding(28591))
$resultado | Write-Output
if ($codigoJava -ne 0) { throw 'Fallo la prueba de recibos de rectificacion.' }
