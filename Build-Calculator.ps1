# Builds ArchiCalc.apk, the calculator as an app of its own. It takes its look and its rules from ARLU's src and res.
. (Join-Path $PSScriptRoot 'Build-Common.ps1')
$app = Join-Path $project 'apps\calculator'
# Of ARLU's resources and assets, only what the calculator shows.
$shared = Join-Path $out 'calculator\shared'
if (Test-Path -LiteralPath $shared) { Remove-Item -LiteralPath $shared -Recurse -Force }
New-Item -ItemType Directory -Force "$shared\res\values", "$shared\res\drawable", "$shared\assets" | Out-Null
Copy-Item -Path (Join-Path $project 'res\values\*.xml') -Destination "$shared\res\values"
foreach ($name in 'carbon_home', 'ic_trash', 'ic_launcher_background') { Copy-Item -LiteralPath (Join-Path $project "res\drawable\$name.xml") -Destination "$shared\res\drawable" }
Copy-Item -Path (Join-Path $project 'assets\GoogleSansFlex*'), (Join-Path $project 'assets\MaterialSymbols-LICENSE.md') -Destination "$shared\assets"
Build-App -Name 'ArchiCalc' -Work 'calculator' -Manifest (Join-Path $app 'AndroidManifest.xml') `
    -Resources "$shared\res", (Join-Path $app 'res') -Assets "$shared\assets" -Sources (Join-Path $app 'src') -Skip '\\(jna|vosk)-'
