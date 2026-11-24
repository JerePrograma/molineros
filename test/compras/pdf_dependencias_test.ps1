param([string]$EvidencePath = '')
$ErrorActionPreference = 'Stop'
$repo = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..'))
Set-Location -LiteralPath $repo
$root = git rev-parse --show-toplevel
if ($LASTEXITCODE -ne 0 -or $root -ne 'C:/wsmolineros/ext') { throw 'Raiz incorrecta.' }
$origin = git remote get-url origin
if ($LASTEXITCODE -ne 0 -or $origin -cne 'https://github.com/JerePrograma/molineros.git') { throw 'Remoto incorrecto.' }
if ($EvidencePath -eq '') { $EvidencePath = Join-Path ([IO.Path]::GetTempPath()) ('compras-pdf-paquete-' + [Guid]::NewGuid().ToString('N')) }
$staging = Join-Path $EvidencePath 'staging'
$enc = [Text.Encoding]::GetEncoding(28591)
$env:JAVA_HOME = 'C:\Program Files\Java\jdk1.8.0_251'
$env:JRE_HOME = Join-Path $env:JAVA_HOME 'jre'
$env:ANT_HOME = 'C:\wsmolineros\tools\apache-ant-1.10.17'
$ant = Join-Path $env:ANT_HOME 'bin\ant.bat'
foreach ($path in @($ant, (Join-Path $env:JAVA_HOME 'bin\java.exe'))) {
    if (-not (Test-Path -LiteralPath $path)) { throw ('No existe ' + $path) }
}
New-Item -ItemType Directory -Path (Join-Path $staging 'WEB-INF/lib') -Force | Out-Null
[IO.File]::WriteAllText((Join-Path $staging 'WEB-INF/web.xml'), '<web-app />', $enc)
[IO.File]::WriteAllText((Join-Path $staging 'contenido.txt'), 'Paquete sintetico; sin configuracion real ni datos.', $enc)
$bcName = 'bcprov-jdk15-1.38.jar'
$sourceBc = Join-Path $repo ('lib/portal/' + $bcName)
Copy-Item -LiteralPath $sourceBc -Destination (Join-Path $staging ('WEB-INF/lib/' + $bcName))
Add-Type -AssemblyName System.IO.Compression.FileSystem
foreach ($environment in @('qa', 'produccion')) {
    $package = Join-Path $EvidencePath $environment
    $arguments = @('-f', (Join-Path $repo 'build.xml'), ('-D' + $environment + '.staging.dir=' + $staging), ('-D' + $environment + '.paquete.dir=' + $package), ('empaquetar-war-' + $environment))
    $run = @(& $ant @arguments 2>&1 | ForEach-Object { $_.ToString() })
    $code = $LASTEXITCODE
    [IO.File]::WriteAllLines((Join-Path $EvidencePath ($environment + '-ant.log')), ($run + ('exit=' + $code)), $enc)
    if ($code -ne 0) { $run | Write-Output; throw ('Ant fallo para ' + $environment + ': ' + $code) }
    $war = Join-Path $package 'webapps/ROOT.war'
    $bc = Join-Path $package ('lib/ext/' + $bcName)
    if (-not (Test-Path -LiteralPath $war) -or -not (Test-Path -LiteralPath $bc)) { throw 'Paquete incompleto.' }
    if ((Get-FileHash -LiteralPath $bc).Hash -ne (Get-FileHash -LiteralPath $sourceBc).Hash) { throw 'El proveedor fue modificado.' }
    $zip = [IO.Compression.ZipFile]::OpenRead($war)
    try {
        if ($zip.GetEntry('WEB-INF/lib/' + $bcName)) { throw 'El WAR duplica el proveedor comun.' }
        if (-not $zip.GetEntry('WEB-INF/web.xml') -or -not $zip.GetEntry('contenido.txt')) { throw 'Falta contenido del WAR.' }
    } finally { $zip.Dispose() }
    $jar = [IO.Compression.ZipFile]::OpenRead($bc)
    try {
        foreach ($class in @('org/bouncycastle/asn1/ASN1OctetString.class', 'org/bouncycastle/asn1/DEREncodable.class')) {
            if (-not $jar.GetEntry($class)) { throw ('Falta clase ' + $class) }
        }
    } finally { $jar.Dispose() }
    Write-Output ('PASS PAQUETE_' + $environment.ToUpperInvariant() + ' war_sin_bcprov proveedor_comun_identico exit=0')
}
# Control estatico del deploy local: no se ejecuta deploy ni se toca Tomcat.
[xml]$build = [IO.File]::ReadAllText((Join-Path $repo 'build-parent.xml'), $enc)
$deploy = $build.project.target | Where-Object { $_.name -eq 'deploy' }
$global = $deploy.copy | Where-Object { $_.todir -eq '${app.server.lib.global.dir}' }
$globalBc = @($global.fileset | Where-Object { $_.dir -eq 'lib/portal' -and $_.includes -eq $bcName })
$portal = @($deploy.copy | Where-Object { $_.todir -eq '${app.server.lib.portal.dir}' })
$portalBc = @($portal.fileset | Where-Object { $_.dir -eq 'lib/portal' })
if ($globalBc.Count -ne 1 -or $portalBc.Count -ne 2) { throw 'Distribucion de deploy inesperada.' }
foreach ($fileset in $portalBc) { if ($fileset.excludes -ne $bcName) { throw 'Deploy duplica el proveedor en el portal.' } }
Write-Output 'PASS DEPLOY_LOCAL_CONTRATO_ESTATICO proveedor_comun sin_ejecucion_deploy'
Write-Output ('PDF_DEPENDENCIAS_OK evidencia=' + $EvidencePath)
