# Builds ARLU.apk. The tests use its classes, in out\dashboard\classes.
. (Join-Path $PSScriptRoot 'Build-Common.ps1')
Build-App -Name 'ARLU' -Work 'dashboard' -Manifest (Join-Path $project 'AndroidManifest.xml') `
    -Resources (Join-Path $project 'res') -Assets (Join-Path $project 'assets') -Sources (Join-Path $project 'src') `
    -Contents @(@($native, 'lib'), @((Join-Path $tools 'voice'), 'assets'))
