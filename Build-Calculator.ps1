# Builds ArchiCalc.apk, the calculator as an app of its own.
. (Join-Path $PSScriptRoot 'Build-Common.ps1')
Build-SuiteApp -Name 'ArchiCalc' -Folder 'calculator' -Drawables 'ic_trash'
