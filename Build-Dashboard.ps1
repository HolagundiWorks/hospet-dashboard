$ErrorActionPreference = 'Stop'
$project = $PSScriptRoot
$tools = Join-Path $project 'tools'
$jdk = (Get-ChildItem -LiteralPath (Join-Path $tools 'jdk') -Directory | Select-Object -First 1).FullName
$buildTools = Join-Path $tools 'build-tools\android-14'
$androidJar = Join-Path $tools 'platform\android-12\android.jar'
$out = Join-Path $project 'out'
$classes = Join-Path $out 'classes'
$dex = Join-Path $out 'dex'
$env:JAVA_HOME = $jdk
New-Item -ItemType Directory -Force $classes, $dex | Out-Null

function Invoke-BuildTool($program, [string[]]$arguments) {
    & $program @arguments
    if ($LASTEXITCODE -ne 0) { throw "$program failed ($LASTEXITCODE)" }
}

$sources = @(Get-ChildItem -LiteralPath (Join-Path $project 'src') -Recurse -Filter '*.java' | ForEach-Object FullName)
Invoke-BuildTool (Join-Path $jdk 'bin\javac.exe') (@('-encoding','UTF-8','-source','8','-target','8','-Xlint:-options','-classpath',$androidJar,'-d',$classes) + $sources)
$classFiles = @(Get-ChildItem -LiteralPath $classes -Recurse -Filter '*.class' | ForEach-Object FullName)
Invoke-BuildTool (Join-Path $buildTools 'd8.bat') (@('--lib',$androidJar,'--min-api','26','--output',$dex) + $classFiles)
$unsigned = Join-Path $out 'dashboard-unsigned.apk'
$compiled = Join-Path $out 'resources.zip'
Invoke-BuildTool (Join-Path $buildTools 'aapt2.exe') @('compile','--dir',(Join-Path $project 'res'),'-o',$compiled)
Invoke-BuildTool (Join-Path $buildTools 'aapt2.exe') @('link','-I',$androidJar,'--manifest',(Join-Path $project 'AndroidManifest.xml'),'-A',(Join-Path $project 'assets'),'-R',$compiled,'-o',$unsigned)
Invoke-BuildTool (Join-Path $jdk 'bin\jar.exe') @('uf',$unsigned,'-C',$dex,'classes.dex')
$aligned = Join-Path $out 'dashboard-aligned.apk'
Invoke-BuildTool (Join-Path $buildTools 'zipalign.exe') @('-f','4',$unsigned,$aligned)
$key = Join-Path $project 'dashboard-local.jks'
if (-not (Test-Path -LiteralPath $key)) {
    Invoke-BuildTool (Join-Path $jdk 'bin\keytool.exe') @('-genkeypair','-keystore',$key,'-alias','dashboard','-keyalg','RSA','-keysize','2048','-validity','10000','-storepass','android','-keypass','android','-dname','CN=Hospet Dashboard')
}
$apk = Join-Path $project 'Hospet-Dashboard.apk'
Invoke-BuildTool (Join-Path $buildTools 'apksigner.bat') @('sign','--ks',$key,'--ks-key-alias','dashboard','--ks-pass','pass:android','--key-pass','pass:android','--out',$apk,$aligned)
Invoke-BuildTool (Join-Path $buildTools 'apksigner.bat') @('verify','--verbose',$apk)
Get-Item -LiteralPath $apk | Select-Object FullName,Length
