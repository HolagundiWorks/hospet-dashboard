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

function Hide-ParameterNames($path) {
    Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
    $latin = [Text.Encoding]::GetEncoding(28591)
    $zip = [IO.Compression.ZipFile]::Open($path, 'Update')
    try {
        foreach ($entry in @($zip.Entries | Where-Object { $_.Name -like '*.class' })) {
            $stream = $entry.Open()
            $bytes = New-Object IO.MemoryStream
            $stream.CopyTo($bytes)
            $text = $latin.GetString($bytes.ToArray())
            if ($text.Contains('MethodParameters')) {
                $changed = $latin.GetBytes($text.Replace('MethodParameters', 'xethodParameters'))
                $stream.Position = 0
                $stream.Write($changed, 0, $changed.Length)
            }
            $stream.Dispose()
        }
    } finally { $zip.Dispose() }
}

# Material Components and the AndroidX libraries they need, in tools\libs. Each is unpacked and compiled once.
$libraries = Join-Path $out 'libs'
New-Item -ItemType Directory -Force $libraries | Out-Null
$jar = Join-Path $jdk 'bin\jar.exe'
$aapt = Join-Path $buildTools 'aapt2.exe'
$native = Join-Path $out 'native'
$jars = @(); $resourceSets = @(); $packages = @()
foreach ($library in Get-ChildItem -LiteralPath (Join-Path $tools 'libs') -File | Sort-Object Name) {
    # Since Kotlin 1.8 the jdk7 and jdk8 jars are part of the standard library itself.
    if ($library.Name -match '^kotlin-stdlib-jdk') { continue }
    if ($library.Extension -eq '.jar') { $jars += $library.FullName; continue }
    $unpacked = Join-Path $libraries $library.BaseName
    $compiledSet = "$unpacked.zip"
    if (-not (Test-Path -LiteralPath (Join-Path $unpacked 'AndroidManifest.xml'))) {
        New-Item -ItemType Directory -Force $unpacked | Out-Null
        Push-Location $unpacked
        try { Invoke-BuildTool $jar @('xf', $library.FullName) } finally { Pop-Location }
        # Resources for Android versions newer than the platform we build with cannot be linked, and the phone runs 12.
        # This d8 stops at nameless method parameters, which JNA is compiled with. Under another name of the same length
        # the label is an unknown one, which every reader of class files skips.
        if ($library.Name -like 'jna-*') { Hide-ParameterNames (Join-Path $unpacked 'classes.jar') }
        Get-ChildItem -Path (Join-Path $unpacked 'res') -Directory -ErrorAction SilentlyContinue |
            Where-Object { $_.Name -match '-v(\d+)$' -and [int]$Matches[1] -gt 31 } | Remove-Item -Recurse -Force
    }
    $classesJar = Join-Path $unpacked 'classes.jar'
    if (Test-Path -LiteralPath $classesJar) { $jars += $classesJar }
    $packages += ([xml](Get-Content -LiteralPath (Join-Path $unpacked 'AndroidManifest.xml') -Raw)).manifest.package
    # The phone is ARM; the libraries for other processors would only add weight.
    foreach ($abi in 'arm64-v8a', 'armeabi-v7a') {
        Get-ChildItem -Path (Join-Path $unpacked "jni\$abi\*.so") -ErrorAction SilentlyContinue | ForEach-Object {
            $target = Join-Path $native "lib\$abi"
            New-Item -ItemType Directory -Force $target | Out-Null
            Copy-Item -LiteralPath $_.FullName -Destination $target
        }
    }
    $resources = Join-Path $unpacked 'res'
    if ((Test-Path -LiteralPath $resources) -and (Get-ChildItem -LiteralPath $resources -Recurse -File)) {
        if (-not (Test-Path -LiteralPath $compiledSet)) { Invoke-BuildTool $aapt @('compile','--dir',$resources,'-o',$compiledSet) }
        $resourceSets += @('-R', $compiledSet)
    }
}

$unsigned = Join-Path $out 'dashboard-unsigned.apk'
$compiled = Join-Path $out 'resources.zip'
$generated = Join-Path $out 'generated'
Invoke-BuildTool $aapt @('compile','--dir',(Join-Path $project 'res'),'-o',$compiled)
Invoke-BuildTool $aapt (@('link','--auto-add-overlay','-I',$androidJar,'--manifest',(Join-Path $project 'AndroidManifest.xml'),
    '-A',(Join-Path $project 'assets'),'--java',$generated,'--extra-packages',($packages -join ':')) + $resourceSets + @('-R',$compiled,'-o',$unsigned))

$sources = @(Get-ChildItem -LiteralPath (Join-Path $project 'src'), $generated -Recurse -Filter '*.java' | ForEach-Object FullName)
$classpath = (@($androidJar) + $jars) -join ';'
Invoke-BuildTool (Join-Path $jdk 'bin\javac.exe') (@('-encoding','UTF-8','-source','8','-target','8','-Xlint:-options','-classpath',$classpath,'-d',$classes) + $sources)
# Jarred so that the thousands of class names do not overflow the command line.
$appJar = Join-Path $out 'app-classes.jar'
Invoke-BuildTool $jar @('cf',$appJar,'-C',$classes,'.')
Remove-Item -Path (Join-Path $dex '*.dex') -ErrorAction SilentlyContinue
Invoke-BuildTool (Join-Path $buildTools 'd8.bat') (@('--lib',$androidJar,'--min-api','26','--release','--output',$dex,$appJar) + $jars)
Invoke-BuildTool $jar @('uf',$unsigned,'-C',$dex,'.')
Invoke-BuildTool $jar @('uf',$unsigned,'-C',$native,'lib')
# Not through aapt2, which writes folders inside an assets folder with backslashes on Windows.
Invoke-BuildTool $jar @('uf',$unsigned,'-C',(Join-Path $tools 'voice'),'assets')
$aligned = Join-Path $out 'dashboard-aligned.apk'
Invoke-BuildTool (Join-Path $buildTools 'zipalign.exe') @('-f','4',$unsigned,$aligned)
$key = Join-Path $project 'dashboard-local.jks'
if (-not (Test-Path -LiteralPath $key)) {
    Invoke-BuildTool (Join-Path $jdk 'bin\keytool.exe') @('-genkeypair','-keystore',$key,'-alias','dashboard','-keyalg','RSA','-keysize','2048','-validity','10000','-storepass','android','-keypass','android','-dname','CN=ARLU')
}
$apk = Join-Path $project 'ARLU.apk'
Invoke-BuildTool (Join-Path $buildTools 'apksigner.bat') @('sign','--ks',$key,'--ks-key-alias','dashboard','--ks-pass','pass:android','--key-pass','pass:android','--out',$apk,$aligned)
Invoke-BuildTool (Join-Path $buildTools 'apksigner.bat') @('verify','--verbose',$apk)
Get-Item -LiteralPath $apk | Select-Object FullName,Length
