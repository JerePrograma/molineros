param(
    [Parameter(Mandatory=$true)][ValidateRange(1024,65535)][int]$Puerto,
    [string]$Usuario='postgres',
    [string]$EvidencePath=''
)
$ErrorActionPreference='Stop'
Set-Location -LiteralPath 'C:\wsmolineros\ext'
$raiz=git rev-parse --show-toplevel
if($LASTEXITCODE -ne 0 -or $raiz -ne 'C:/wsmolineros/ext'){throw 'Raiz de pruebas incorrecta.'}
$remoto=git remote get-url origin
if($LASTEXITCODE -ne 0 -or $remoto -cne 'https://github.com/JerePrograma/molineros.git'){throw 'Remoto de pruebas incorrecto.'}
if(-not $EvidencePath){$EvidencePath=Join-Path $env:TEMP ('compras_contactos_'+[guid]::NewGuid().ToString('N'))}
New-Item -ItemType Directory -Path $EvidencePath -Force | Out-Null
$latin=[Text.Encoding]::GetEncoding(28591)
$pg='C:\Program Files (x86)\PostgreSQL\9.6\bin'
$jdk='C:\Program Files\Java\jdk1.8.0_251\bin'
$endpoint=@('-X','-w','-h','127.0.0.1','-p',[string]$Puerto,'-U',$Usuario,'-v','ON_ERROR_STOP=1')
$base='compras_contactos_test_'+[guid]::NewGuid().ToString('N').Substring(0,12)
$crear=@('-w','-h','127.0.0.1','-p',[string]$Puerto,'-U',$Usuario)
$version=& (Join-Path $pg 'psql.exe') @endpoint -d postgres -At -c 'SHOW server_version;'
if($LASTEXITCODE -ne 0 -or $version -ne '9.6.5'){throw 'Esta prueba exige la instancia temporal PostgreSQL 9.6.5.'}
& (Join-Path $pg 'createdb.exe') @crear $base
if($LASTEXITCODE -ne 0){throw 'No se pudo crear la base sintetica.'}
$salida=@(& (Join-Path $pg 'psql.exe') @endpoint -d $base -f 'test/compras/contactos_compras_test.sql' 2>&1 | ForEach-Object{$_.ToString()})
$codigo=$LASTEXITCODE
[IO.File]::WriteAllLines((Join-Path $EvidencePath 'sql_migracion.log'),$salida+('psql_exit='+$codigo),$latin)
if($codigo -ne 0){$salida | Select-Object -Last 20;throw 'Fallo la migracion real o su reejecucion.'}
Write-Output 'SQL migracion e idempotencia: OK'

$casos=@(
    @('capacidad',"ALTER TABLE public.prestador ADD COLUMN email_orden_compra varchar(254); UPDATE public.prestador SET email_orden_compra=repeat('a',110)||'@example.invalid' WHERE id_prestador=10;",
        'DO $c$ BEGIN ASSERT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema=''public'' AND table_name=''prestador'' AND column_name=''email_orden_compra''); ASSERT (SELECT length(email_orden_compra)>100 FROM public.prestador WHERE id_prestador=10); END $c$;'),
    @('catalogo',"UPDATE public.tipo_contacto_e SET descripcion='Otro significado' WHERE id_tipo_contacto_e='C';",
        'DO $c$ BEGIN ASSERT (SELECT descripcion=''Otro significado'' FROM public.tipo_contacto_e WHERE id_tipo_contacto_e=''C''); END $c$;'),
    @('dependencia',"ALTER TABLE public.prestador ADD COLUMN email_orden_compra varchar(254); UPDATE public.prestador SET email_orden_compra='nuevo@example.invalid' WHERE id_prestador=12; CREATE VIEW public.correo_dependiente AS SELECT email_orden_compra FROM public.prestador;",
        'DO $c$ BEGIN ASSERT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema=''public'' AND table_name=''prestador'' AND column_name=''email_orden_compra''); ASSERT NOT EXISTS (SELECT 1 FROM public.contacto_e WHERE contacto=''nuevo@example.invalid''); ASSERT to_regclass(''public.correo_dependiente'') IS NOT NULL; END $c$;')
)
foreach($caso in $casos){
    $baseCaso=$base+'_'+$caso[0]
    & (Join-Path $pg 'createdb.exe') @crear -T $base $baseCaso
    if($LASTEXITCODE -ne 0){throw ('No se pudo crear fixture '+$caso[0])}
    & (Join-Path $pg 'psql.exe') @endpoint -d $baseCaso -c $caso[1] | Out-Null
    if($LASTEXITCODE -ne 0){throw ('No se pudo preparar '+$caso[0])}
    $fallo=@(& (Join-Path $pg 'psql.exe') @endpoint -d $baseCaso -f 'docs/sql/compras/20261210_contactos_compras_orden_compra.sql' 2>&1 | ForEach-Object{$_.ToString()})
    $codigo=$LASTEXITCODE
    [IO.File]::WriteAllLines((Join-Path $EvidencePath ('rechazo_'+$caso[0]+'.log')),$fallo+('psql_exit='+$codigo),$latin)
    if($codigo -ne 3){throw ('No se produjo el rechazo esperado en '+$caso[0]+': '+$codigo)}
    & (Join-Path $pg 'psql.exe') @endpoint -d $baseCaso -c ('SET plpgsql.check_asserts=on; '+$caso[2]) | Out-Null
    if($LASTEXITCODE -ne 0){throw ('No se confirmo rollback en '+$caso[0])}
    Write-Output ('SQL rechazo y rollback '+$caso[0]+': OK')
}

$clases=Join-Path $EvidencePath 'classes'
New-Item -ItemType Directory -Path $clases -Force | Out-Null
$entradas=@($clases,'ext-impl/classes','ext-service/classes','ext-web/docroot/WEB-INF/classes')
foreach($carpeta in @('lib/global','lib/portal','lib/development','ext-lib/global','modules','ext-web/docroot/WEB-INF/lib')){
    $entradas+=@(Get-ChildItem -LiteralPath $carpeta -Filter '*.jar' -ErrorAction SilentlyContinue | Where-Object{$_.Length -gt 10 -and $_.Name -ne 'ecj.jar'} | ForEach-Object{$_.FullName})
}
$classpath=$entradas -join ';'
$fuentes=@('test/compras/ComprasOrdenCorreoTest.java','test/compras/ComprasContactosOrdenJdbcTest.java','test/compras/ComprasContactoComprasValidacionTest.java')
$compilacion=@(& (Join-Path $jdk 'javac.exe') -encoding ISO-8859-1 -source 1.5 -target 1.5 -classpath $classpath -sourcepath 'ext-impl/src;ext-service/src;ext-web/docroot/WEB-INF/src' -d $clases @fuentes 2>&1 | ForEach-Object{$_.ToString()})
$codigo=$LASTEXITCODE
[IO.File]::WriteAllLines((Join-Path $EvidencePath 'javac.log'),$compilacion+('javac_exit='+$codigo),$latin)
if($codigo -ne 0){$compilacion | Select-Object -Last 30;throw 'No compilaron las pruebas con JDK 8/source 1.5.'}
$pruebas=@(
    @('ar.com.ospim.compras.requerimientos.helper.ComprasOrdenCorreoTest',@()),
    @('ar.com.ospim.prestadores.action.ComprasContactoComprasValidacionTest',@()),
    @('ar.com.ospim.compras.requerimientos.helper.ComprasContactosOrdenJdbcTest',@($base,[string]$Puerto,$Usuario))
)
foreach($prueba in $pruebas){
    $parametros=$prueba[1]
    $salida=@(& (Join-Path $jdk 'java.exe') '-Djava.awt.headless=true' -cp $classpath $prueba[0] @parametros 2>&1 | ForEach-Object{$_.ToString()})
    $codigo=$LASTEXITCODE
    [IO.File]::WriteAllLines((Join-Path $EvidencePath ($prueba[0].Split('.')[-1]+'.log')),$salida+('java_exit='+$codigo),$latin)
    if($codigo -ne 0){$salida | Select-Object -Last 25;throw ('Fallo '+$prueba[0])}
    $salida | Where-Object{$_ -like 'OK *'} | Write-Output
}
$salidaJs=@(& node 'test/compras/contactos_compras_ui_test.js' 2>&1 | ForEach-Object{$_.ToString()})
$codigoJs=$LASTEXITCODE
[IO.File]::WriteAllLines((Join-Path $EvidencePath 'contactos_compras_ui_test.log'),$salidaJs+('node_exit='+$codigoJs),$latin)
$salidaJs | Write-Output
if($codigoJs -ne 0){throw 'Fallo el comportamiento JavaScript de contactos.'}
Write-Output ('Base sintetica: '+$base)
Write-Output ('Evidencia: '+$EvidencePath)
Write-Output 'CONTACTOS_COMPRAS_TEST_OK'
