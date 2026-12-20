# CarLink bil-økt: finner bilskjermen på telefonens hotspot (adb port 7575) og kobler til. Bare leser.
# Skriver adressen (f.eks. 10.45.254.252:7575) på siste linje og i bilokt-resultat\skjerm.txt.
$ErrorActionPreference = 'Continue'
$root = (Resolve-Path (Join-Path (Split-Path -Parent $MyInvocation.MyCommand.Path) '..\..')).Path
$adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
if (-not (Test-Path $adb)) { $adb = Join-Path $root 'platform-tools\adb.exe' }
$port = 7575
$cands = @('10.45.254.252', '10.67.90.252')
Get-NetIPAddress -AddressFamily IPv4 | Where-Object { $_.IPAddress -notlike '127.*' -and $_.IPAddress -notlike '169.254.*' } | ForEach-Object {
    $base = (($_.IPAddress -split '\.')[0..2]) -join '.'
    $cands += "$base.252"; foreach ($n in 1..254) { $cands += "$base.$n" }
}
$cands = $cands | Select-Object -Unique
$probes = @(); foreach ($a in $cands) { $c = New-Object System.Net.Sockets.TcpClient; $probes += ,@($a, $c, $c.ConnectAsync($a, $port)) }
Start-Sleep -Seconds 4
$found = $null
foreach ($p in $probes) { if (-not $found -and $p[2].Status -eq 'RanToCompletion' -and $p[1].Connected) { $found = $p[0] }; $p[1].Close() }
if (-not $found) { Write-Output 'IKKE-FUNNET'; exit 1 }
$t = "$($found):$port"
& $adb connect $t | Out-Null
for ($i = 0; $i -lt 15; $i++) { if ((& $adb -s $t get-state 2>$null) -eq 'device') { break }; Start-Sleep 2; & $adb connect $t | Out-Null }
New-Item -ItemType Directory -Force -Path (Join-Path $root 'bilokt-resultat') | Out-Null
Set-Content -Path (Join-Path $root 'bilokt-resultat\skjerm.txt') -Value $t -Encoding ascii
Write-Output $t
