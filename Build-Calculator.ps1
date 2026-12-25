# Builds ACAL.apk, the calculator as an app of its own.
. (Join-Path $PSScriptRoot 'Build-Common.ps1')
Build-SuiteApp -Name 'ACAL' -Folder 'calculator' -Drawables 'ic_trash', 'ic_check', 'ic_close'
