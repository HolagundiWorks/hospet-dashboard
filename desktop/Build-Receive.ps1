# Builds ARLU Receive with the compiler that comes with Windows, then its installer with NSIS (nsis.sourceforge.io).
# Both end up in out\receive.
$ErrorActionPreference = 'Stop'
$here = $PSScriptRoot
$assets = Join-Path (Split-Path $here) 'assets'
$out = Join-Path (Split-Path $here) 'out\receive'
New-Item -ItemType Directory -Force $out | Out-Null

$net = Join-Path $env:WINDIR 'Microsoft.NET\Framework64\v4.0.30319'
$exe = Join-Path $out 'ARLU Receive.exe'
& "$net\csc.exe" /nologo /target:winexe /optimize+ /utf8output /codepage:65001 "/out:$exe" "/win32icon:$here\arlu.ico" `
    "/resource:$here\ReceiveWindow.xaml,ReceiveWindow.xaml" "/resource:$here\arlu.ico,arlu.ico" "/lib:$net,$net\WPF" `
    /r:PresentationFramework.dll /r:PresentationCore.dll /r:WindowsBase.dll /r:System.Xaml.dll /r:System.Security.dll /r:System.Web.Extensions.dll "$here\Receive.cs"
if ($LASTEXITCODE -ne 0) { throw 'The build failed' }
Copy-Item (Join-Path $assets 'GoogleSansFlex.ttf') $out -Force

# The installer's pictures, drawn from the logo in the app's own window.
Add-Type -AssemblyName PresentationCore, WindowsBase
$logo = [regex]::Matches((Get-Content -Raw "$here\ReceiveWindow.xaml"), '<Path Fill="(#\w+)" Data="([^"]+)"')
if ($logo.Count -ne 2) { throw 'The logo was not found in ReceiveWindow.xaml' }
function Write-Picture($file, $width, $height, $fill, $logoWidth, $x, $y) {
    $brush = New-Object Windows.Media.BrushConverter
    $visual = New-Object Windows.Media.DrawingVisual
    $draw = $visual.RenderOpen()
    $draw.DrawRectangle($brush.ConvertFromString($fill), $null, (New-Object Windows.Rect 0, 0, $width, $height))
    $draw.PushTransform((New-Object Windows.Media.TranslateTransform $x, $y))
    $draw.PushTransform((New-Object Windows.Media.ScaleTransform ($logoWidth / 473), ($logoWidth / 473)))
    foreach ($part in $logo) { $draw.DrawGeometry($brush.ConvertFromString($part.Groups[1].Value), $null, [Windows.Media.Geometry]::Parse($part.Groups[2].Value)) }
    $draw.Close()
    $image = New-Object Windows.Media.Imaging.RenderTargetBitmap $width, $height, 96, 96, ([Windows.Media.PixelFormats]::Pbgra32)
    $image.Render($visual)
    $encoder = New-Object Windows.Media.Imaging.BmpBitmapEncoder
    $encoder.Frames.Add([Windows.Media.Imaging.BitmapFrame]::Create((New-Object Windows.Media.Imaging.FormatConvertedBitmap $image, ([Windows.Media.PixelFormats]::Bgr24), $null, 0)))
    $stream = [IO.File]::Create($file); $encoder.Save($stream); $stream.Close()
}
Write-Picture "$out\side.bmp" 492 942 '#262626' 340 76 400
Write-Picture "$out\header.bmp" 450 171 '#161616' 280 140 48

$nsis = "${env:ProgramFiles(x86)}\NSIS\makensis.exe", "$env:ProgramFiles\NSIS\makensis.exe" | Where-Object { Test-Path $_ } | Select-Object -First 1
if (!$nsis) { throw 'NSIS is needed to build the installer' }
$version = (Get-Item $exe).VersionInfo.FileVersion -replace '\.0$'
Push-Location $here
try { & $nsis /V2 "/DFILES=$out" "/DVERSION=$version" Setup.nsi } finally { Pop-Location }
if ($LASTEXITCODE -ne 0) { throw 'The installer could not be built' }
Get-Item "$out\ARLU Receive Setup.exe" | ForEach-Object { "$($_.FullName)  $([math]::Round($_.Length/1MB,1)) MB  version $version" }
