# CarLink – notes for Claude

Read this first. It is written for Claude Code sessions on the owner's Windows PC.
Next read **STATUS.md** (one page: where we are now, what comes next). The coordinator reads it after every summary of the chat and before
every status to the owner, and rewrites it (never appends) in the same turn as anything in it changes (owner, 24 Dec 2026).
Then read **PLAN.md** (the one list of everything to do or check – keep its status up to date, and add every new item
there; owner, 21 Dec 2026: «hold kontroll på alle trinnene, så vi ikke misser noe – ingen feil»), **TESTING.md** (the 3.0
test regime: rules every change follows) and **HANDOVER.md**: what was decided and found in the owner's other Claude
sessions, and what is waiting for an answer. Before you start: `git pull`. When you finish: add a short entry to
HANDOVER.md, update PLAN.md, commit and push, so the other session sees it.

## The owner
- Write to the owner in **Norwegian**, in plain language. The owner is not a programmer: explain what
  happened and what it means, not the code.
- **If the owner's message ends with a question mark, only answer it.** Make no changes and run no
  commands that change anything. Words like «ja», «lag det», «fiks», «lag nr 1» mean go ahead.
- The UI text of all apps is **English**.
- The owner tests in the car and sends logs. When a log arrives, read it before you answer, and give
  times (hh:mm:ss) so the owner can relate them to what they did.

## The vision (what every chat works towards)
CarLink was made because wireless ZLink never worked in this car. The goal is a car screen the owner never has to think about:
- **Get in and drive.** The screen, phone connection, music, clock and mouse come up by themselves, quickly, the same way every time.
- **Made for driving.** Big targets, few presses, nothing that jumps, freezes or surprises. Back goes back; a button always does the same.
- **Our functions win over the vendor's software**, but what the car needs (reversing camera, power, sleep, sound) is never disturbed.
- **Light and lasting.** Little memory and processor, no battery use when parked, still just as good after weeks without a restart.
A quick, simple and dependable function is worth more than a new one. If a change does not bring the owner closer to this, leave it out.

## How we work (the owner's rules – they apply to every change, in every session)
The owner drives with this. «Ingen feil» comes before speed and before new functions. The owner's own words:
- «alle endringer ska ha en fordel over eksisterende i hennhold til beste kjendte praksis i app og programerings miljøet: ytelse
  optimalisering, bedre stabilitet, robusthet og Ingen feil i kode!»
- «vi må være sikker på at de endringene vi gjør er beste praksis og ikke et skritt tilbake på noen av de nevnte punktene!»
- «så lenge ingen funksjonalitet endres så kan du kjøre på og gjør INGEN FEIL!»

**Before a change:** find the real cause in the logs or by measuring, not by guessing. Write down the advantage (performance, stability or
robustness). No clear advantage → don't make it. If it changes how something behaves for the owner, ask first.
**While making it:** one change per area per round, on a test branch. Add unit tests, and a log line that shows the effect. Then read your own
diff once more, looking for what could get worse: start-up, mouse, music, memory, no internet, wrong clock, power cut at ACC off.
**Before it is published, all of this:** tests, lint and every simulation green · measured before and after, and no number worse · the owner
has tried it in the car and said yes to that version. Never publish because «it is probably fine».
**Test only what the change can affect (owner, 25 Dec 2026: «vi tester aldrig kode for feil om det ikke er gjort endringer som kan påvirke
den, dette skal tas til slutt når vi tar full gjennomgang»):** say in the assignment which functions the diff can affect (also through shared
code), and test those, on the PC and in the car. Never ask the owner to test, or wait for, anything else. «Green» above and below means the
checks for what the change can affect. The other automatic jobs still run by themselves on GitHub: if one is red, read why; it holds nothing
back when the diff cannot be the cause. Everything is tested together once, in the full review at the end (PLAN 3.1).
**Telling the owner:** say what is proven and what is only likely, and what is not tested. Check the code or the log before stating how
something works. If you were wrong, say so at once and correct PLAN/HANDOVER (22–23 Dec 2026: a delivery report was taken for a chat
message, and a file size was misread – both from concluding too early).
**Nothing gets lost:** every finding, idea and open question goes into PLAN.md the same day, with its real status.

**Who does what (owner, 23 Dec 2026):** the owner talks only with the coordinating chat («App rebuild fra scratch»). It keeps PLAN.md, HANDOVER.md
and this file, decides the order, reads every diff, passes questions to and from the owner, pushes to `main` and publishes. A task goes to the existing chat whose earlier work is closest (owner,
25 Dec 2026; list in PLAN «Hvem gjør hva»), no new chats. The chat works on a `bil-…` branch, never edits the plan or publishes, and reports back
(proven / likely / not tested). It gets a full assignment each time and reads this file again first: long chats forget. Two chats never
change the same files, only one builds at a time, and only one uses adb.
**FINAL (owner, 25 Dec 2026):** only when the owner says the FINAL version is to be made, one new chat tests everything and goes through the whole
project; it lists faults and changes nothing. Then the coordinator does the last review itself, checks the findings, and explains the result to the owner.
**What a chat must show before its work is accepted:** (1) the cause or need, with evidence and times; (2) the advantage, with numbers before and
after; (3) what could get worse and how that was checked; (4) tests that fail without the change, lint 0 errors, all simulations green; (5) the way
back; (6) proven / likely / not tested, kept apart. The coordinator reads the diff and sends it back if anything is missing or unclear. An
unexplained result counts as an error until it is explained. When in doubt: stop and ask, never fill in with a guess.
**Tighter rounds (owner, 24 Dec 2026: «vi må stramme opp chattene, de bruker for mye tid og gjør for mye enkle feil»):**
- Try it on the PC first. A new check or script is run there against a log that must pass and one that must fail before anything is pushed.
- One push with everything gathered, then at most one correction round on GitHub. If that fails too: stop and ask the coordinator.
- A measurement is planned before it starts (what, how, compared with what) and run once. No clear answer → report «not proven» with the numbers.
- Only what the assignment says. Other ideas go in the report, not in the code.
- The report is at most one page and comes as soon as the work is done.
- The coordinator gives the whole assignment at the start, and does not add to it on the way unless the owner asks for it.

**Simpler rounds (owner, 25 Dec 2026: «jeg tro vi jobber for tungvindt og at ting tare mye lenger tid en det trenge», yes to this the same day).
Where this differs from the rules above, this applies:**
- Parts that build on each other are made by the same chat, one after the other, without waiting for GitHub in between.
- Each function is built and tested on the PC by itself (core tests, lint, build; only what the change can affect). When the whole of it is done, e.g. the
  whole new look, it is pushed once and tested on GitHub. The assignment says which tests, how many times, and what is good enough. The coordinator reads the diff once and gathers the corrections.
- «vi må huske å jobbe effektivt men kontrollert uten feil hele veien» (owner, 25 Dec 2026): faster means fewer rounds, never fewer checks of what changed.
- A fault in a check or test script alone holds nothing back: it is corrected together with the next push.
- Small faults in the look go on the list and are corrected together after the owner has seen it in the car.
- What can affect start-up, mouse, music, memory, calls or the reversing camera still stops the work until it is explained. Nothing is published without the
  owner's car test and yes.

**Control before GitHub (owner, 25 Dec 2026: «VI SKAL JOBBE EFFEKTIVT OG GJØRE INGEN FEIL NÅR VI BYGGER OG FØR DET GÅR TIL GIT!»; 9 of the last 16
runs were red, mostly from our own test scripts and an Android version the car does not have). These come before the rules above:**
1. **No chat pushes before the coordinator has answered «PUSH» for that exact commit.** One «PUSH» is one push. The same goes for lab branches.
2. To get it, the chat sends: commit, changed files, and the PC results as numbers (core tests, lint, builds). For every new or changed check or
   script: the result against a log that must pass **and** one that must fail. Anything not run is written as «not run», never left out.
3. **The car screen is tested on Android 9 (API 28) only**, which is what the car has. The phone app is tested on new Android. A fault seen only on an
   Android version that app does not run on is written in PLAN and holds nothing back.
4. A red run: the chat stops and reports which job, the cause with evidence, and app fault / script fault / emulator fault. It starts nothing new.
5. The first word of a message from the coordinator is START, CHANGE, PUSH or STOP. The newest message replaces the older ones. A chat without a START
   does nothing, also not its own proposals. If messages cross, the chat stops and asks which one applies.
6. **New or changed test scripts (owner, 26 Dec 2026: «har vert mye rødt nå, må stramme inn!»; 4 of 5 runs that day were not green, 3 of them only from our
   test scripts).** Before a PUSH the report also shows: the time the job will take, added up, against its limit · that the script sees its own log lines after
   every restart of the app · that the test uses the screen the way the car does (joystick in use, started like the car) · the new part tried alone first,
   on a short lab run with only that job, before the full test. The coordinator checks these four before answering «PUSH».

**Every assignment from the coordinator says (owner, 24 Dec 2026: «tydelige og konstruktive beskjeder til de andre chatene»):**
(1) the goal, in the owner's words, and why it matters in the car; (2) what is known, with evidence, times and files, and what is only
assumed; (3) exactly what to make, and what not to touch; (4) which branch to start from; (5) which tests and measurements, how, and the
number that counts as good enough; (6) when to stop and ask; (7) what the report must contain. Anything missing → the chat asks before it starts.
A correction says what is wrong, where (file, line, log time), the cause if known, what to change, and how to check it on the PC first.

If you were started by the owner directly and not by the coordinator: ask the owner before changing anything.

## What CarLink is
Android Auto–like system for a Lexus with an aftermarket Android head unit.

| Module | App | Runs on |
|---|---|---|
| `launcher` | `no.carlink.launcher` – home screen/launcher, music, map, split screen, joystick mouse | car screen |
| `sender` | `no.carlink.sender` – phone app (GPS, music, logs) | Galaxy S24 Ultra |
| `core` | shared code: `LinkService` (Wi-Fi link), `Hub` (state flows), `MediaListener`, `LocalResume`, `AppLog`, `ConnTimeline`, `Updater` | both |
| `diagnose` | `no.carlink.diagnose` – CarLink Diagnose (tests, mouse test, report). No services, no background work, never blocks sleep | car screen |

- Phone and screen talk over Wi-Fi (phone hotspot). Phone app auto-starts on the car's Bluetooth.
- Logs: `AppLog` (CarLink's own log, one file per day in `files/logs/`, 7 days), `Perf` (start-up, freezes,
  jank, memory), `ConnTimeline` (connection steps, «timeline: SUMMARY …» lines), `road:` lines (speed limit,
  tunnel). «Send log to Claude» sends CarLink log + system log to the phone, which adds its own log.
- Road data: `RoadData` downloads speed limits (NVDB type 105) and tunnels (type 67) from Statens vegvesen's
  NVDB API v4 in ~2×2 km areas as the car drives (header `X-Client` is required), kept 30 days in
  `files/roads/`. `RoadWatch` matches the phone's GPS to it; rules in `core/RoadLogic.kt`, tested in
  `core/src/test` (CI runs them before publishing). «Fully optimised» list: `OPTIMIZED.md` (shown in Diagnose).

## The car screen (head unit)
- Qualcomm msm8953, really Android 9 / API 28 (claims «Android 12»), 1920×720, **rooted**.
- Root: run scripts as `su -c sh` with the script on **stdin**. `su -c "<cmd>"` fails («su: failed to exec»).
  In code: `Root.run()` (launcher), `rootSh()` (LinkService), `Sh.run()` (diagnose).
- adb over Wi-Fi: port **7575** (adbd runs as root). The screen's address on the hotspot has been `10.67.90.252` and `10.45.254.252` (the subnet changes; scan port 7575)
  (check it if adb can't connect). The PC must be on the phone's hotspot.
- Vendor parts: `com.spd.*` apps, car bus via logcat tag `XCarBusLexusCar` (rxData frames; the same process also writes every
  frame as raw bytes under `RaiseGeneralHandle` – CarLink quiets that tag in memory at start, `core/LogQuiet.kt`, 3.3.2),
  `SpdService-HandlerManager voltage=137` (battery in tenths of a volt), screensaver `com.spd.screen.saver`.
- At ACC off the vendor force-stops apps, pauses music and turns Wi-Fi off; CarLink is restarted ~10 s
  later by the notification-listener rebind.
- Joystick: car frames `0x57` = stick position, `0x22 2 <code> <state>` = buttons
  (0x10 press, 0x2a menu, 0x32/0x33 scroll up/down, 0x34 home), `0x21 2 0x11/0x10` = wheel next/previous.
  **The steering wheel has no play/pause button.**
- It has a 4G modem (telephony stack running). SIM/mobile data is not working yet – investigate before changing.

### Never do this
- **Do not disable or remove `com.spd.home`** (factory launcher). It broke start-up before; it is Android's fallback if CarLink crashes.
- **Do not run `dumpsys` against the `spd` / `spd.Hal` services** – it can hang or reboot the screen.
- Do not decompile the vendor's apps.
- Nothing in CarLink or Diagnose may keep the screen awake when the car is off (no wake locks/alarms for that).
- Do not factory-reset or reboot the screen without asking.
- **Never write the system partition** (mmcblk0p29): / is dm-verity enforcing, so a changed system part stops the screen from booting. The boot animation cannot be replaced.

### Known behaviour
- YouTube Music after a cold start ignores play until it has loaded («player wasn't loaded»), and
  showing the app counts as user interaction so it may skip restoring the queue. It refuses
  MediaBrowser connections from CarLink. See `LocalResume.playLoop` for the current order of attempts.
- `SystemClock.elapsedRealtime()` is near 0 right after a reboot: never use `0L` to mean «long ago».
- Opening an Activity or sending a HOME intent closes CarLink's menus – never do it while the user is
  using the screen (`Hub.userActiveAt`, `Hub.frontApp`).

## Building
- Gradle, Kotlin, JDK 17, compileSdk 35, minSdk 24. All apps are signed with the **new secret key** (not in
  the repo) and, in CI, with key rotation from the old public `carlink.keystore` – see `signing/README.md`.
- **One version line: 3.x** = branch `main` → release `siste`. **2.x was discontinued by the owner on 21 Dec 2026**
  («3.x fungerer så bra»): CI no longer builds it, «Version line» is gone from Settings and the phone app, and an app that
  still had «2» stored comes back to 3 by itself. Branch `v2` and release `siste-2` were deleted on GitHub
  on 22 Dec 2026 (owner's yes); a copy is on the PC in `bilokt-resultat/arkiv-2x/`. Saved formats and phone↔screen messages still change only by *adding*
  (TESTING.md §1): phone and screen can run different 3.x versions for a while.
- **Version name** (owner, 13 Dec 2026): the file `VERSION` (e.g. `2.0.0`) is the name shown in all apps and version.json.
  Bump it in every commit that publishes: bug fix or small fix → last number (2.0.0 → 2.0.1); new function → middle
  number and last back to 0 (2.0.3 → 2.1.0). Docs-only `[skip ci]` commits don't bump. versionCode stays the run number.
  Test builds for the car (never published) are named `<version>-beta-<what>`, e.g. `3.4.0-beta-music` (owner, 22 Dec 2026), so the
  screen shows which build is installed; the file is `CarLink-beta-<what>.apk`.
- CI: `.github/workflows` builds launcher, sender and diagnose on every push to `main` and publishes them to
  the GitHub release **`siste`** (`CarLink-bilskjerm.apk`, `CarLink-Sender-telefon.apk`,
  `CarLink-Diagnose.apk`, `version.json`). versionCode = GitHub run number. The apps update themselves from there.
  Then emulator jobs run (`tools/simulate.sh`), among them **`bil-avspilling`**: real car messages recorded in the car
  (`tools/simulering/bilsignaler-20261220.txt`) are replayed through CarLink's own code (`tools/replay.sh`); a failure
  turns the build red (TESTING.md §2).
- Car session tools (adb in the parked car): `tools/bilokt/` – `finn-skjerm.ps1` (find the screen), `opptak.sh` (record
  car messages with µs time), `sim-sjekk.sh` (read-only SIM/4G), `SJEKKLISTE.md`; results in git-ignored `bilokt-resultat\`.
- There is no `gradlew` script in the repo: CI uses Gradle **8.11.1**. Locally, install Gradle 8.11.1 (or generate
  the wrapper with it: `gradle wrapper --gradle-version 8.11.1`) and the Android SDK (platform 35, build-tools).
- Local test build: `gradle :launcher:assembleDebug` (signed with the new key from `Documents/CarLink-nokkel/`;
  installs only over a version that already came through CI with the rotation), then
  `adb install -r -d launcher/build/outputs/apk/debug/launcher-debug.apk`. A local build has versionCode 1,
  so the app will later offer the GitHub version as an update – that is fine.
- **Test builds for the car:** `bash tools/bygg-beta.sh skjerm|telefon <version> <what> [--disk]` (Git Bash): core tests, lint, signed release build,
  copy to `bilokt-resultat/`, with `--disk` also to the owner's Google Drive. It uses the published versionCode: a lower one is refused by
  Android, a higher one would block the next real update. Work in a separate `git clone` in the scratchpad, one build at a time (little RAM).
  Then push the branch: CI builds and simulates every branch, but only `main` is published.
- When something works locally, commit and push to `main` so CI makes the real version.
  End commit messages with a Co-Authored-By line for Claude.

## Secrets
- **Signing key:** the new secret key lives in `C:\Users\<owner>\Documents\CarLink-nokkel\` (outside the repo:
  `carlink-ny.p12`, `passord.txt`, a copy of the lineage) and as GitHub secrets `CARLINK_KEYSTORE_B64` /
  `CARLINK_KEYSTORE_PASSWORD`. Never print the password, never copy the key or password into the repo.
- `nokkel-til-github.txt` in the repo folder is the **old** public keystore in base64 (obsolete, ignored by
  git). Git pushes log in through Git Credential Manager (browser login).
- The PC folder *is* the repo and holds the owner's own tools, results and ROM files. `.gitignore` keeps
  them out – still never use `git add -A` / `git add .`; add the files you changed by name.
- `carlink.keystore` (old key) and its password are public in the repo since 2026-11-22. It stays there only
  as the «old signer» for the key rotation (`signing/carlink-lineage.bin`, which must never be removed).
  CI refuses to publish unless every APK has the new key + the rotation proof.

## Planned (not built yet)
- YouTube Music playlists/queue in CarLink via the YouTube Data API (owner's own Google account).
- Theme for the screen's Android Settings (root overlay, switchable).
- CarLink's «Screen off» button should turn the backlight fully off like the vendor's pull-down menu
  (`SpdService-BKLight req:isOn=false reason=0x1`; services `spd` [com.spd.system.aidl.ISpdService]
  and `spd.Hal` [android.spd.ISpdHalService]).
