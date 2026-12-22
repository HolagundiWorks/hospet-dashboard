$ErrorActionPreference = 'Stop'
$destination = Join-Path $PSScriptRoot 'res\drawable'
New-Item -ItemType Directory -Force $destination | Out-Null
$names = @('application','notification','timer','play--filled--alt','pause--filled','reset','calendar','sun','partly-cloudy','cloudy','rain','thunderstorm','fog','windy','warning--alt','moon','star','renew','triangle--outline','checkmark','information','sunrise','sunset','location','settings','settings--adjust','keyboard','home','plane')

foreach ($name in $names) {
    [xml]$svg = Get-Content -LiteralPath (Join-Path $PSScriptRoot "carbon-$name.svg") -Raw
    $nodes = $svg.DocumentElement.ChildNodes | Where-Object { $_.LocalName -in @('path','rect','polygon','circle','ellipse') }
    $style = ($svg.SelectNodes('//*[local-name()="style"]') | ForEach-Object InnerText) -join ' '
    $transparentClasses = [regex]::Matches($style,'(?is)\.([\w-]+)\s*\{[^}]*?fill\s*:\s*none') | ForEach-Object { $_.Groups[1].Value }
    $xmlParts = @('<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="32dp" android:height="32dp" android:viewportWidth="32" android:viewportHeight="32">')
    foreach ($node in $nodes) {
        if ($node.GetAttribute('fill') -eq 'none' -or $node.GetAttribute('style') -match 'fill\s*:\s*none' -or $transparentClasses -contains $node.GetAttribute('class') -or $node.GetAttribute('id') -match 'Transparent_Rectangle') { continue }
        switch ($node.LocalName) {
            'path' { $data = $node.GetAttribute('d') }
            'rect' {
                $x = [double]$node.GetAttribute('x'); $y = [double]$node.GetAttribute('y')
                $w = [double]$node.GetAttribute('width'); $h = [double]$node.GetAttribute('height')
                $data = "M$x,$y h$w v$h h-$w Z"
            }
            'polygon' { $data = 'M' + $node.GetAttribute('points') + ' Z' }
            'circle' {
                $x = [double]$node.GetAttribute('cx'); $y = [double]$node.GetAttribute('cy'); $r = [double]$node.GetAttribute('r')
                $data = "M$($x-$r),$y a$r,$r 0 1,0 $($r*2),0 a$r,$r 0 1,0 $(-$r*2),0 Z"
            }
            default { throw "Unexpected icon shape $($node.LocalName) in $name" }
        }
        $transform = $node.GetAttribute('transform')
        $group = ''
        if ($transform) {
            $translation = [regex]::Match($transform,'translate\(([-\d.]+)[, ]+([-\d.]+)\)')
            $rotation = [regex]::Match($transform,'rotate\(([-\d.]+)\)')
            if ($translation.Success) { $group += " android:translateX=`"$($translation.Groups[1].Value)`" android:translateY=`"$($translation.Groups[2].Value)`"" }
            if ($rotation.Success) { $group += " android:rotation=`"$($rotation.Groups[1].Value)`"" }
            if (-not $group) { throw "Unsupported transform $transform in $name" }
            $xmlParts += "<group$group>"
        }
        $fillType = if ($node.GetAttribute('fill-rule') -eq 'evenodd') { ' android:fillType="evenOdd"' } else { '' }
        $xmlParts += "<path android:fillColor=`"#FFFFFF`" android:pathData=`"$([System.Security.SecurityElement]::Escape($data))`"$fillType />"
        if ($group) { $xmlParts += '</group>' }
    }
    $xmlParts += '</vector>'
    $resource = 'carbon_' + $name.Replace('-','_') + '.xml'
    $xmlParts | Set-Content -LiteralPath (Join-Path $destination $resource) -Encoding UTF8
}
