# Shared by the build scripts of ARLU and of its separate apps: the tools, the libraries and the steps to an APK.
$ErrorActionPreference = 'Stop'
$project = $PSScriptRoot
$tools = Join-Path $project 'tools'
$jdk = (Get-ChildItem -LiteralPath (Join-Path $tools 'jdk') -Directory | Select-Object -First 1).FullName
$buildTools = Join-Path $tools 'build-tools\android-14'
$androidJar = Join-Path $tools 'platform\android-12\android.jar'
$out = Join-Path $project 'out'
$env:JAVA_HOME = $jdk
New-Item -ItemType Directory -Force $out | Out-Null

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
            # Not again, so that two apps can be built at the same time.
            if (Test-Path -LiteralPath (Join-Path $target $_.Name)) { return }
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

<#
Compiles, packs and signs one app into the project folder.
  Work       folder under out for what is made on the way
  Resources  resource folders; the first is the app's own where names clash
  Sources    source folders; classes they use from src are found and added
  Skip       names of libraries the app does without
  Contents   folders whose named entry goes into the APK as it is, as folder, entry pairs
#>
function Build-App($Name, $Work, $Manifest, [string[]]$Resources, $Assets, [string[]]$Sources, $Skip, $Contents) {
    $work = Join-Path $out $Work
    $classes = Join-Path $work 'classes'; $dex = Join-Path $work 'dex'; $generated = Join-Path $work 'generated'
    # Started afresh, so that a class whose source is gone does not linger.
    foreach ($folder in $classes, $dex, $generated) {
        if (Test-Path -LiteralPath $folder) { Remove-Item -LiteralPath $folder -Recurse -Force }
        New-Item -ItemType Directory -Force $folder | Out-Null
    }
    $unsigned = Join-Path $work 'unsigned.apk'
    $own = @()
    foreach ($folder in $Resources) {
        $compiled = Join-Path $work ('resources{0}.zip' -f $own.Count)
        Invoke-BuildTool $aapt @('compile','--dir',$folder,'-o',$compiled)
        $own += @('-R', $compiled)
    }
    Invoke-BuildTool $aapt (@('link','--auto-add-overlay','-I',$androidJar,'--manifest',$Manifest,
        '-A',$Assets,'--java',$generated,'--extra-packages',($packages -join ':')) + $resourceSets + $own + @('-o',$unsigned))

    $used = @($jars | Where-Object { -not $Skip -or $_ -notmatch $Skip })
    $files = @(Get-ChildItem -LiteralPath ($Sources + $generated) -Recurse -Filter '*.java' | ForEach-Object FullName)
    Invoke-BuildTool (Join-Path $jdk 'bin\javac.exe') (@('-encoding','UTF-8','-source','8','-target','8','-Xlint:-options','-implicit:class',
        '-sourcepath',(Join-Path $project 'src'),'-classpath',((@($androidJar) + $used) -join ';'),'-d',$classes) + $files)
    # Jarred so that the thousands of class names do not overflow the command line.
    $appJar = Join-Path $work 'app-classes.jar'
    Invoke-BuildTool $jar @('cf',$appJar,'-C',$classes,'.')
    Invoke-BuildTool (Join-Path $buildTools 'd8.bat') (@('--lib',$androidJar,'--min-api','26','--release','--output',$dex,$appJar) + $used)
    Invoke-BuildTool $jar @('uf',$unsigned,'-C',$dex,'.')
    # Not through aapt2, which writes folders inside an assets folder with backslashes on Windows.
    foreach ($pair in $Contents) { Invoke-BuildTool $jar @('uf',$unsigned,'-C',$pair[0],$pair[1]) }
    $aligned = Join-Path $work 'aligned.apk'
    Invoke-BuildTool (Join-Path $buildTools 'zipalign.exe') @('-f','4',$unsigned,$aligned)
    # One key for all: ARLU and its apps recognise each other by it.
    $key = Join-Path $project 'dashboard-local.jks'
    if (-not (Test-Path -LiteralPath $key)) {
        Invoke-BuildTool (Join-Path $jdk 'bin\keytool.exe') @('-genkeypair','-keystore',$key,'-alias','dashboard','-keyalg','RSA','-keysize','2048','-validity','10000','-storepass','android','-keypass','android','-dname','CN=ARLU')
    }
    $apk = Join-Path $project "$Name.apk"
    Invoke-BuildTool (Join-Path $buildTools 'apksigner.bat') @('sign','--ks',$key,'--ks-key-alias','dashboard','--ks-pass','pass:android','--key-pass','pass:android','--out',$apk,$aligned)
    Invoke-BuildTool (Join-Path $buildTools 'apksigner.bat') @('verify','--verbose',$apk)
    Get-Item -LiteralPath $apk | Select-Object FullName,Length
}

<#
Builds one of ARLU's separate apps, which lives in apps\<Folder>. It takes its look and its rules from ARLU's src and
res, and what the apps have in common from apps\shared; of ARLU's drawings only those named in Drawables go along.
#>
function Build-SuiteApp($Name, $Folder, [string[]]$Drawables, [string[]]$Assets) {
    $app = Join-Path $project "apps\$Folder"
    $shared = Join-Path $out "$Folder\shared"
    if (Test-Path -LiteralPath $shared) { Remove-Item -LiteralPath $shared -Recurse -Force }
    New-Item -ItemType Directory -Force "$shared\res\values", "$shared\res\drawable", "$shared\assets" | Out-Null
    Copy-Item -Path (Join-Path $project 'res\values\*.xml') -Destination "$shared\res\values"
    New-Item -ItemType Directory -Force "$shared\res\values-night" | Out-Null
    Copy-Item -Path (Join-Path $project 'res\values-night\*.xml') -Destination "$shared\res\values-night"
    foreach ($drawable in @('carbon_home', 'carbon_settings', 'ic_launcher_background') + $Drawables) {
        Copy-Item -LiteralPath (Join-Path $project "res\drawable\$drawable.xml") -Destination "$shared\res\drawable"
    }
    Copy-Item -Path (Join-Path $project 'assets\IBMPlex*'), (Join-Path $project 'assets\NotoSans*'), (Join-Path $project 'assets\MaterialSymbols-LICENSE.md') -Destination "$shared\assets"
    foreach ($asset in $Assets) { Copy-Item -Path (Join-Path $project "assets\$asset") -Destination "$shared\assets" }
    # Added by jar, as aapt2 writes the folders inside an assets folder with backslashes on Windows.
    $contents = @(if (Test-Path -LiteralPath (Join-Path $app 'assets')) { , @($app, 'assets') })
    Build-App -Name $Name -Work $Folder -Manifest (Join-Path $app 'AndroidManifest.xml') -Resources "$shared\res", (Join-Path $app 'res') `
        -Assets "$shared\assets" -Sources (Join-Path $app 'src'), (Join-Path $project 'apps\shared\src') -Skip '\\(jna|vosk)-' -Contents $contents
}
