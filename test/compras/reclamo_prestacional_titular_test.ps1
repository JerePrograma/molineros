$ErrorActionPreference='Stop'
$repo=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..'))
$salida=Join-Path ([IO.Path]::GetTempPath()) ('rp-titular-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $salida | Out-Null
Push-Location -LiteralPath $repo
try {
    $javaHome='C:\Program Files\Java\jdk1.8.0_251'
    $base=@($salida,'ext-impl/classes','ext-service/classes','ext-web/docroot/WEB-INF/classes')
    foreach ($ruta in @('lib/global','lib/portal','lib/development','ext-lib/global','modules','ext-web/docroot/WEB-INF/lib')) {
        $base+=@(Get-ChildItem $ruta -Filter '*.jar' -ErrorAction SilentlyContinue |
            Where-Object { $_.Length -gt 10 -and $_.Name -ne 'ecj.jar' } | ForEach-Object { $_.FullName })
    }
    $classpath=$base -join ';'
    $flags=@('-encoding','ISO-8859-1','-source','1.5','-target','1.5','-classpath',$classpath,'-sourcepath',$salida,'-d',$salida)
    $servicio='ext-impl/src/ar/com/ospim/autorizaciones/services/ReclamoPrestacionServiceImpl.java'
    & "$javaHome\bin\javac.exe" @flags $servicio
    if ($LASTEXITCODE -ne 0) { throw "Compilacion del servicio: $LASTEXITCODE" }
    $jdbc='test/compras/fixtures/lecturas-orden-rp/ar/com/ospim/util/ConnectionHelper.java'
    & "$javaHome\bin\javac.exe" @flags $jdbc 'test/compras/ReclamoPrestacionalTitularTest.java'
    if ($LASTEXITCODE -ne 0) { throw "Compilacion de la prueba: $LASTEXITCODE" }
    & "$javaHome\bin\java.exe" -classpath $classpath ReclamoPrestacionalTitularTest
    if ($LASTEXITCODE -ne 0) { throw "Prueba de titular de RP: $LASTEXITCODE" }
} finally {
    Pop-Location
}
