# Builds ARTO.apk, ARLU's tools as an ordinary upright app. It is compiled from ARLU's src; the classes in
# apps\arto\src stand in for those of the same name there.
. (Join-Path $PSScriptRoot 'Build-Common.ps1')
$app = Join-Path $project 'apps\arto'
$shared = Join-Path $out 'arto\shared'
if (Test-Path -LiteralPath $shared) { Remove-Item -LiteralPath $shared -Recurse -Force }
New-Item -ItemType Directory -Force "$shared\res\values", "$shared\res\drawable", "$shared\res\raw", "$shared\assets" | Out-Null
Copy-Item -Path (Join-Path $project 'res\values\*.xml') -Destination "$shared\res\values"
Copy-Item -Path (Join-Path $project 'res\drawable\*.xml') -Exclude 'ic_launcher_*' -Destination "$shared\res\drawable"
Copy-Item -LiteralPath (Join-Path $project 'res\raw\pomodoro_chime.wav') -Destination "$shared\res\raw"
foreach ($asset in 'GoogleSansFlex*', 'IBMPlexSans*', 'MaterialSymbols-LICENSE.md', 'Carbon-Icons-LICENSE.txt', 'Sounds-LICENSE.md', 'moon-*', 'web.html') {
    Copy-Item -Path (Join-Path $project "assets\$asset") -Destination "$shared\assets"
}
Build-App -Name 'ARTO' -Work 'arto' -Manifest (Join-Path $app 'AndroidManifest.xml') `
    -Resources @((Join-Path $app 'res'), "$shared\res") -Assets "$shared\assets" `
    -Sources @((Join-Path $app 'src'), (Join-Path $project 'apps\shared\src')) `
    -Contents @(@($native, 'lib'), @((Join-Path $tools 'voice'), 'assets'), @($app, 'assets'))
