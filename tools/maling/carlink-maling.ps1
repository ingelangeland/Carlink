# CarLink ytelsesmåling (3.0-testregimet, TESTING.md): måler hva bilskjermen og CarLink bruker tid på.
# Bare måler og leser – endrer ingenting i CarLink eller bilskjermen. Ett unntak, og bare hvis du svarer ja:
# CarLink startes på nytt én gang (som «Restart CarLink» i CarLink Diagnose), for å måle oppstarten.
#
# Krav: PC-en på telefonens hotspot, bilskjermen på (bilen trenger ikke kjøre). Resultatet havner i mappa
# «maling-resultat\<dato-tid>» ved siden av denne fila. Si så fra til Claude.
$ErrorActionPreference = 'Continue'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$root = (Resolve-Path (Join-Path $here '..\..')).Path
$stamp = Get-Date -Format 'yyyy-MM-dd_HHmm'
$out = Join-Path $root "maling-resultat\$stamp"
New-Item -ItemType Directory -Force -Path $out | Out-Null
$logf = Join-Path $out 'logg.txt'
function Log($t) { Write-Host $t; Add-Content -Path $logf -Value $t -Encoding UTF8 }
Set-Content -Path $logf -Value "CarLink ytelsesmåling $(Get-Date)" -Encoding UTF8
$PKG = 'no.carlink.launcher'

# ---------------------------------------------------------------- ADB (Googles verktøy)
$adb = Join-Path $root 'platform-tools\adb.exe'
if (-not (Test-Path $adb)) {
    $sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
    if (Test-Path $sdk) { $adb = $sdk }
}
if (-not (Test-Path $adb)) { Log 'Fant ikke adb.exe (platform-tools). Si fra til Claude.'; Read-Host 'Trykk Enter for å lukke'; exit }

# ---------------------------------------------------------------- finn bilskjermen (port 7575)
$port = 7575
$cands = @('10.67.90.252', '10.45.254.252')
$ips = Get-NetIPAddress -AddressFamily IPv4 | Where-Object { $_.IPAddress -notlike '127.*' -and $_.IPAddress -notlike '169.254.*' }
foreach ($ip in $ips) {
    $base = (($ip.IPAddress -split '\.')[0..2]) -join '.'
    $cands += "$base.252"
    foreach ($n in 1..254) { $cands += "$base.$n" }
}
$cands = $cands | Select-Object -Unique
Log "Leter etter bilskjermen (port $port) ..."
$found = $null
$probes = @()
foreach ($a in $cands) { $c = New-Object System.Net.Sockets.TcpClient; $probes += ,@($a, $c, $c.ConnectAsync($a, $port)) }
Start-Sleep -Seconds 4
foreach ($p in $probes) { if (-not $found -and $p[2].Status -eq 'RanToCompletion' -and $p[1].Connected) { $found = $p[0] }; $p[1].Close() }
if (-not $found) {
    Log 'Fant ikke bilskjermen. Sjekk at PC-en er koblet til telefonens hotspot og at bilskjermen er på, og prøv igjen.'
    Read-Host 'Trykk Enter for å lukke'; exit
}
$t = "$($found):$port"
Log "Fant bilskjermen på $t – kobler til ..."
& $adb connect $t 2>&1 | Out-Null
for ($i = 0; $i -lt 20; $i++) {
    $st = (& $adb -s $t get-state 2>&1 | Out-String).Trim()
    if ($st -eq 'device') { break }
    Start-Sleep 2; & $adb connect $t 2>&1 | Out-Null
}
if ($st -ne 'device') { Log "Fikk ikke kontakt ($st). Si fra til Claude."; Read-Host 'Trykk Enter for å lukke'; exit }

function A { & $adb -s $t @args 2>&1 }
$isRoot = ((A shell id | Out-String) -match 'uid=0')
# Skript kjøres som root: lagres som fil på skjermen (bare linjeskift, ikke Windows-linjeskift) og kjøres derfra
function Dev($name, $script) {
    $f = Join-Path $env:TEMP "carlink-$name.sh"
    [IO.File]::WriteAllText($f, ($script -replace "`r", ''), (New-Object Text.UTF8Encoding($false)))
    A push $f "/data/local/tmp/carlink-$name.sh" | Out-Null
    Remove-Item $f -ErrorAction SilentlyContinue
    if ($isRoot) { A shell "sh /data/local/tmp/carlink-$name.sh; rm -f /data/local/tmp/carlink-$name.sh" }
    else { A shell "su -c sh < /data/local/tmp/carlink-$name.sh; rm -f /data/local/tmp/carlink-$name.sh" }
}
function Save($file, $text) { ($text | Out-String) | Set-Content -Path (Join-Path $out $file) -Encoding UTF8 }
function Countdown($s, $job) {
    for ($i = $s; $i -gt 0; $i--) {
        if ($job -and $job.State -ne 'Running') { break }
        Write-Host -NoNewline "`r  $i s igjen ...   "; Start-Sleep 1
    }
    Write-Host ''
}
# Kjører et skript på skjermen i bakgrunnen mens du gjør noe, med nedtelling
function DevTimed($name, $script, $secs) {
    $job = Start-Job -ScriptBlock {
        param($adb, $t, $isRoot, $name, $script)
        $f = Join-Path $env:TEMP "carlink-$name.sh"
        [IO.File]::WriteAllText($f, ($script -replace "`r", ''), (New-Object Text.UTF8Encoding($false)))
        & $adb -s $t push $f "/data/local/tmp/carlink-$name.sh" 2>&1 | Out-Null
        Remove-Item $f -ErrorAction SilentlyContinue
        if ($isRoot) { & $adb -s $t shell "sh /data/local/tmp/carlink-$name.sh; rm -f /data/local/tmp/carlink-$name.sh" 2>&1 }
        else { & $adb -s $t shell "su -c sh < /data/local/tmp/carlink-$name.sh; rm -f /data/local/tmp/carlink-$name.sh" 2>&1 }
    } -ArgumentList $adb, $t, $isRoot, $name, $script
    Countdown ($secs + 8) $job
    $r = Receive-Job -Job $job -Wait; Remove-Job $job; $r
}

# ---------------------------------------------------------------- 1. Øyeblikksbilde (leser bare)
Log ''
Log '1/4  Leser av skjermen nå (versjoner, forhåndskompilering, prosesser, minne) ...'
Save 'oversikt.txt' (Dev 'info' @"
echo "== tid: `$(date)   oppetid: `$(cat /proc/uptime)"
echo "== root: `$(id)"
echo "== Android: `$(getprop ro.build.version.release) (API `$(getprop ro.build.version.sdk)), `$(getprop ro.build.type)"
for p in no.carlink.launcher no.carlink.diagnose; do echo "== `$p: `$(dumpsys package `$p | grep -m2 -E 'versionName|versionCode' | tr -s ' ' | tr '\n' ' ')"; done
echo; echo "== Forhåndskompilering (status=speed-profile/speed = klar; quicken/verify/interpret = ikke kompilert)"
dumpsys package dexopt | grep -A4 -E '^ *\[(no\.carlink\.|com\.google\.android\.apps\.youtube\.music|com\.google\.android\.apps\.maps)'
echo; echo "== Profilfiler for CarLink"
ls -l /data/misc/profiles/cur/0/$PKG /data/misc/profiles/ref/$PKG 2>&1
echo; echo "== Verktøy"
for x in atrace simpleperf perfetto; do echo "`$x: `$(command -v `$x || echo mangler)"; done
echo; echo "== Minne"; head -5 /proc/meminfo
echo; echo "== CarLink-prosesser og alt CarLink har startet (root-hjelpere, logcat-lesere)"
L=`$(pidof $PKG)
echo "CarLink pid: `$L"
ps -A -o PID,PPID,USER,RSS,TIME,ARGS 2>/dev/null | awk -v l="`$L" 'NR==1 || `$1==l || `$2==l || /app_process.*carlink|no\.carlink/'
echo; echo "== Alle prosesser startet av root-skall (su/sh) – for å telle CarLinks hjelpere"
ps -A -o PID,PPID,USER,RSS,TIME,ARGS 2>/dev/null | grep -E 'logcat|app_process|su$|su |sh -c' | grep -v grep
echo; echo "== Prosessor nå (3 målinger, 2 s mellom)"
top -b -n 3 -d 2 -m 20 2>/dev/null || top -n 3 -d 2 -m 20
echo; echo "== CarLinks minne"; dumpsys meminfo $PKG | head -40
echo; echo "== CarLinks bilder (tegnetid siden start)"; dumpsys gfxinfo $PKG | head -60
"@)
Log '     lagret: oversikt.txt'

$tools = Get-Content (Join-Path $out 'oversikt.txt') -Raw
$hasAtrace = $tools -match 'atrace: /'
$hasPerf = $tools -match 'simpleperf: /'
Log ("     atrace (tidslinje): " + $(if ($hasAtrace) { 'finnes' } else { 'mangler' }) + " · simpleperf (prosessormåling): " + $(if ($hasPerf) { 'finnes' } else { 'mangler' }))

$CATS = 'gfx input view wm am sched freq dalvik res binder_driver'

# ---------------------------------------------------------------- 2. Oppstart (bare hvis du sier ja)
Log ''
Log '2/4  OPPSTART: CarLink startes på nytt én gang (som «Restart CarLink» i Diagnose), og de første 25 sekundene måles.'
$ans = Read-Host '     Skal CarLink startes på nytt nå? Skriv j og trykk Enter (bare Enter = hopp over)'
if ($ans -match '^[jJyY]') {
    if ($hasAtrace) {
        Log '     Måler oppstarten – ikke rør skjermen før nedtellingen er ferdig ...'
        $r = DevTimed 'start' @"
atrace -z -b 8192 -t 25 $CATS > /data/local/tmp/carlink-oppstart.trace 2>/dev/null &
sleep 2
am force-stop $PKG; sleep 1; am start -n $PKG/no.carlink.ReceiverActivity >/dev/null
wait
ls -l /data/local/tmp/carlink-oppstart.trace
"@ 27
        Log ("     " + ($r | Out-String).Trim())
        A pull /data/local/tmp/carlink-oppstart.trace (Join-Path $out 'oppstart.trace') | Out-Null
        A shell 'rm -f /data/local/tmp/carlink-oppstart.trace' | Out-Null
    } else {
        Dev 'restart' "am force-stop $PKG; sleep 1; am start -n $PKG/no.carlink.ReceiverActivity >/dev/null" | Out-Null
        Start-Sleep 25
    }
    Save 'oppstart-bilder.txt' (Dev 'gfx' "dumpsys gfxinfo $PKG | head -60")
    Log '     lagret: oppstart.trace, oppstart-bilder.txt'
} else { Log '     hoppet over' }

# ---------------------------------------------------------------- 3. Joystick (tidslinje)
Log ''
Log '3/4  JOYSTICK: når nedtellingen starter, bruk joysticken i 25 sekunder som vanlig:'
Log '     flytt pekeren rundt på hjemskjermen, åpne og lukk menyen, åpne Google Maps og flytt pekeren over knappene der.'
Read-Host '     Trykk Enter når du er klar'
A shell "dumpsys gfxinfo $PKG reset" | Out-Null
if ($hasAtrace) {
    $r = DevTimed 'joy' @"
atrace -z -b 8192 -t 25 $CATS > /data/local/tmp/carlink-joystick.trace 2>/dev/null
ls -l /data/local/tmp/carlink-joystick.trace
"@ 25
    Log ("     " + ($r | Out-String).Trim())
    A pull /data/local/tmp/carlink-joystick.trace (Join-Path $out 'joystick.trace') | Out-Null
    A shell 'rm -f /data/local/tmp/carlink-joystick.trace' | Out-Null
} else { Countdown 25 $null }
Save 'joystick-bilder.txt' (Dev 'gfx2' "dumpsys gfxinfo $PKG | head -60")
Log '     lagret: joystick.trace, joystick-bilder.txt'

# ---------------------------------------------------------------- 4. Prosessormåling (hva i CarLink som regner)
Log ''
if ($hasPerf) {
    Log '4/4  PROSESSOR: gjør det samme en gang til i 20 sekunder (pekeren rundt, meny, Google Maps).'
    Read-Host '     Trykk Enter når du er klar'
    $r = DevTimed 'perf' @"
P=`$(pidof $PKG)
simpleperf record -p `$P --duration 20 -f 1000 -o /data/local/tmp/carlink.perf >/dev/null 2>&1
simpleperf report -i /data/local/tmp/carlink.perf --sort comm,dso,symbol -n --percent-limit 0.2 2>&1 | head -400
rm -f /data/local/tmp/carlink.perf
"@ 20
    Save 'prosessor.txt' $r
    Log '     lagret: prosessor.txt'
} else { Log '4/4  PROSESSOR: simpleperf finnes ikke på skjermen – hoppet over (tidslinjen over viser det meste)' }

# ---------------------------------------------------------------- etterpå
Save 'etterpa.txt' (Dev 'after' @"
echo "== Prosessor nå"; top -b -n 1 -m 15 2>/dev/null || top -n 1 -m 15
echo; echo "== CarLinks minne"; dumpsys meminfo $PKG | head -25
"@)
Log ''
Get-ChildItem $out | ForEach-Object { Log ("{0,12:N0}  {1}" -f $_.Length, $_.Name) }
Log ''
Log "Ferdig. Resultatet ligger i: $out"
Log 'Si fra til Claude at målingen er klar.'
Read-Host 'Trykk Enter for å lukke'
