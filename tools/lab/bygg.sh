#!/usr/bin/env bash
# «etter» = denne grenen, «for» = koden før rettelsen (bil-mus3). Begge får den samme prøvelista.
set -e
lag() { cp tools/lab/LabList.kt "$1/launcher/src/main/java/no/carlink/"; sed -i 's#<service#<activity android:name="no.carlink.LabList" android:exported="true" />\n        <service#;' "$1/launcher/src/main/AndroidManifest.xml"; python3 - "$1/launcher/src/main/AndroidManifest.xml" <<'P'
import sys; p=sys.argv[1]; s=open(p).read(); a='<activity android:name="no.carlink.LabList" android:exported="true" />\n        '; i=s.index(a)+len(a); open(p,'w').write(s[:i]+s[i:].replace(a,''))
P
(cd "$1" && gradle -q :launcher:assembleDebug); cp "$1/launcher/build/outputs/apk/debug/launcher-debug.apk" "$PWD/$2.apk"; }
git worktree add -q ../for origin/bil-mus3
lag "$PWD/../for" for; lag "$PWD" etter
