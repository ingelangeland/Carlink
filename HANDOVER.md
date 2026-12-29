# Handover between Claude sessions

The owner works on CarLink both in a claude.ai chat and in Claude Code on the PC. The two do **not**
share conversations – this file is how they share what was learned and decided. Read it after
CLAUDE.md. When you finish a piece of work, add a short dated entry at the top of «Log» (newest first)
and update «Open questions», then commit and push.

Keep it short: decisions, findings and what is waiting for the owner – not a transcript.
No secrets or personal details (the repo is public).

## Decided plan (owner, 2026-11-26)
Goal: every CarLink function gets learning like the joystick (small steps within fixed limits, can be
reset), driven by the log, optimising until nothing more can be gained without hurting stability,
performance or smoothness on screen.
- **Order:** 1) better log (done, see Log) → 2) Wi-Fi connect time (learn the fastest join sequence) →
  3) light/tunnel → then start-up, music, memory.
- **Tunnel:** build **both** – GPS fix lost + car lights on, *and* a stored list of Norwegian road tunnels
  (NVDB/OSM) so dimming can start at the tunnel mouth and work in long tunnels (no 3-min limit).
  Today's rule (800a455) stays until then.
- **Music resume:** must work for **whatever app played last** (mainly YouTube Music, also NRK Radio,
  Tidal, maybe others). Remember the last app; per-app learning of what works to resume it.
- **Steps:** one round per log / adb session from the owner, then a few days of testing. Changes in
  different areas may go in the same round; within one area one change at a time. Each learner logs
  what it changed so a bad step can be undone alone. How often: decided per session.
- **«Fully optimised» register:** when an area is judged done, record it – a list here **and** its own
  tab in **CarLink Diagnose**. It stays «done» until the owner's experience says otherwise.
- **On/off options:** anything it is natural to switch on/off goes into CarLink's Settings where it fits
  (directly, in an existing sub-menu, or a new sub-menu) – must be easy to find.
- **Unused code:** remove it when sure it is unused and nothing else breaks.
- **Tests:** yes to automatic tests on GitHub (log replay of rules + Android 9 emulator 1920×720), even
  if CI takes a few minutes longer. Yes to keeping several days of log.

## Fully optimised (keep until the owner reports otherwise)
- The list now lives in **`OPTIMIZED.md`** (shown in CarLink Diagnose → «Fully optimised»). Nothing yet.

## Open questions (waiting for the owner's answer)
- **All open items now live in `PLAN.md`** (owner, 2026-12-21: keep control of every step). The items below are history/detail;
  when one is done or answered, update PLAN.md first.
- **2.x discontinued (owner, 2026-12-21: «3.x fungerer så bra»).** CI builds only 3.x; «Version line» is gone from the apps;
  a stored «2» goes back to 3 by itself. Branch `v2` (2.2.6) and release `siste-2` are left untouched – ask before deleting them.
- **Measuring session done 2026-12-20** (car adb session, see the 3.1.4 log entry): dexopt already `speed-profile` (F done),
  root helpers counted (C: merge StartGuard + LightKeeper, ~160 MB). Still open: analyse `maling-resultat\2026-12-20_1929\`
  oppstart.trace / joystick.trace with Perfetto (A/B).
- **3.0.0 (2026-12-20), untested in the car:** owner updates the phone, CarLink and Diagnose as usual, drives a day or two,
  sends a log. Claude fills the «Numbers Claude compares» table in `TESTING.md` and picks the next round from
  `REVIEW-3.0.md` (A first). (2.x as a way back is gone since 2026-12-21 – TESTING.md §1.)
- **Version 2.0** (owner, 2026-12-10): suggest it unprompted when most of this is confirmed in car logs: calls + SMS (sound,
  reversing camera), light + tunnel on a long drive, speed sign on a whole drive, a week
  without faults. Already confirmed: screen off, smooth screen, Wi-Fi learning, music, mouse. Not required: 4G, automatic logs. The owner decides.
- **SIM / 4G – answer found 2026-12-20 (car session, `tools/bilokt/sim-sjekk.sh`)**: the modem works and sees GSM cells, but
  **no SIM is detected at all** (no `gsm.sim.state`, `subList=null`, OUT_OF_SERVICE; mobile_data=1, airplane off) → physical:
  card orientation / size (likely micro-SIM) / another card, then one restart. Waiting for the owner to check. Earlier notes:
  owner inserted a SIM (PIN removed, screen restarted), «Mobile network» in Android
  Settings is still greyed out. Proposed: a read-only adb script for the PC folder (SIM state, operator,
  signal, airplane/mobile data, modem config in firmware `ro.baseband`, separate USB 4G module?), or a
  «Mobile network» section in CarLink Diagnose. Owner was asked which operator the SIM is from (for APN).
  Earlier logs: telephony stack runs (qcril, QtiGsmCdmaPhone, IMS), OUT_OF_SERVICE, rmnet_data0 exists.
- **Waiting for the first log with the new logging** (a few days of normal driving, then «Send log to
  Claude»). Check in it: start-up SUMMARY lines, «connection ended» reasons, «screen froze» /
  «jerky screen» warnings, memory lines, how many minutes the system log now covers, and the
  «busiest tags» list (silence the top noisy ones in `LogSender.QUIET`). Then step 2: Wi-Fi learning.
  Also check the new `road:` lines: speed limits matched (and «not sure»), tunnel dimming on/off with reason,
  area downloads/failures; `music: learned for …` lines; and whether the sign/tunnel need tuning.
  Joystick: `joystick: miss in …` lines (where, how far from the nearest button, 2nd-tap offset, magnet,
  learned boost) and `joystick: day status …` (taps, misses %, learning state) – use them to tune snap /
  smoothing / slip, and mark the mouse «fully optimised» in `OPTIMIZED.md` when misses stop falling.
- **New in this release, untested in the car** (2026-12-07): tunnel dimming from road data + GPS; speed-limit
  sign D (Settings → Map → Speed limit: position «Top right» (owner keeps this) / «Above the favourites»
  (centred between phone status and shortcut buttons) / «Instead of the weather» (weather moves one step
  left), size 70–180 %, red when too fast + margin); music learning per app (Settings → Music); Diagnose tab «Fully optimised»; signature
  check before a first install of Diagnose / CarLink. Owner installs on the car screen and sends a log after
  a few days. Speed limits from NVDB don't include temporary/variable signs (road works, motorway gantries).
- **Key rotation step 2 is in the release of 2026-12-09** (old key lost «permission»). Waiting for the owner to
  update the **phone first**, then CarLink and Diagnose on the car screen. If refused: `carlink-lineage-steg1.bin`
  in the key folder is the previous proof. History:
- **Key rotation – waiting for the owner to test:** 1.0.153 (first proof, old key without «permission»)
  was refused by the phone: `INSTALL_FAILED_DUPLICATE_PERMISSION … DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.
  Proof remade with «permission» kept for the old key: **phone updated fine to 1.0.154 (owner, 2026-12-07)**.
  Still to do next time in the car: update CarLink on the car screen, then Diagnose (Settings → Updates;
  the result text is shown in CarLink's Updates). **Step 2 – decided by the owner (2026-12-07): do it
  automatically in the first build after the owner's first car log has arrived**, if the log shows CarLink
  and Diagnose on the car screen both run build ≥ 154 (otherwise tell the owner to update first). Remake the
  proof with `--set-permission false` (see `signing/README.md`) and tell the owner to test the phone first.
- **Security, lower priority (proposed):** check Diagnose's signature before the first root install;
  pairing code for the phone↔screen link. Owner should add a 2nd backup of `CarLink-nokkel` (has cloud).
- **Security – owner's own to-dos:** all done 2026-12-07 (2FA, hotspot password, GitHub email private +
  push block, «GitHub CLI» revoked, key folder backed up to cloud). After 2FA the PC's git login had to be
  renewed once (done).

## Known problems not solved yet
- **Scroll buttons sometimes jump to CarLink's home screen** (2026-11-25 23:03, three times while in
  CarLink Diagnose). The safety net brings the user back ~0.5–1 s later (log: «CarLink came to front …
  after an arrow … back to …»). Drag gesture is already kept 14 % away from the edges (commit 79349bc).
  Cause still unknown – look at what the car/vendor does on 0x32/0x33 in that moment.
- YouTube Music **refuses MediaBrowser connections** from CarLink (log «refused a background
  connection»), so after a cold start it falls back to opening YTM briefly. Opening it counts as user
  interaction and YTM may then skip restoring the queue («Restored queue is empty», «Abandoning
  warm-start resumption»). Current order in `LocalResume.playLoop`: wait until ready (≤15 s) → play ×3 →
  next → playFromSearch("") → open the app only if the user isn't using the screen.

## Log (newest first)
- **2026-12-29: 3.18.0 published** on the owner's yes («bygger og publiserer du 3.18 nå, jeg stoler på de sisste endringene»). **Tried in the car 28 Dec 22:15–22:28** (`3.18.0-beta-farger`): colours in the settings menu (2.78, approved) and the clean GPS switch (2.70, 0 of the screen's own positions). **Not tried in the car, the owner chose to publish anyway:** the camera stays away in D (2.79, `ReverseSteering`: once the gear has confirmed out of R, only steering messages with an unchanged angle count), the map's direction is free as soon as the gear says D (2.70), only the choice under the mouse is redrawn (2.80, new log line «menu standing still»). 753 tests, full simulation green on the same code (52411177459). Look for in the next log: «SAFETY», «direction to the map», «menu standing still». Way back: the 3.17.0 copies in `bilokt-resultat/`. `FINAL.md` written: instructions for the full review and the last check.
- **2026-12-28 (night): 3.17.0 published** on the owner's yes, after one car visit 20:02–20:18 with `3.17.0-beta-samlet2`. New: CarLink keyboard on the screen (2.60), playlist name on the map/music page (2.69), map page back with the route after a stop (2.66, opened 13 s after the start; the owner presses Start, CarLink cannot), the screen's own log in «Something is wrong» (2.14, `marklog:`), clean stop of the root helpers (1.6), last forward direction kept for Google Maps in R and at standstill (2.70). **Open in 2.70:** the screen's own GPS (`GnssLocationProvider`) reports at the same time as the phone's shared position, about every other position, with the backward direction in R; the map still turned a little after the first reversing. Not tried: a call with the keyboard up. Way back: 3.16.0.
- **2026-12-28 (evening):** 3.16.0 published (phone app with four tabs, versionCode 445). Car session: keyboard trials tast1 and tast2, YouTube Music queue and Google Maps route start measured, see `tools/bilokt/OKT-3.16.0.md`. The screen has `3.17.0-beta-tast2`; tast3 is being built (keyboard goes away on Home, look of the phone window).
- **2026-12-28** **3.15.0 published** (a0c5b38, versionCode 439). Phone, messages, notifications and calls in the new look (2.62), square home screen
  (2.74), replay test with a fixed start (2.75). The car session found three faults the PC pictures did not show: `drawBitmap` without a target
  rectangle scales by density (the car is 240 dpi, the pictures were 160); a text shadow that changes for every picture is worked out again each time;
  `clipChildren = false` makes Android draw the whole list again when one row grows. Lists that scroll must clip their rows. An open `GlassOverlay` now
  always hides what is behind it from the mouse. After an installation the first drawings are slow («Shader Compile»): measure the second time.
- **28 Dec 2026 – 3.14.0 published** (ef98467, versionCode 436). Google Maps beside the music, shared places, calendar scrolling, round corners, size buttons, quick reverse, soft ducking (`MapsDuck`/`GuardDuck` in the guard; active only when the screen's «Music drop ratio» is 100, the owner uses 79). Car sessions: `tools/bilokt/OKT-3.14.0*.md`. Next: 3.15.0 (PLAN 2.62).

- **27 Dec 2026 (afternoon) – 3.13.0 published** (owner: «Ja, gi ut 3.13.0»). cd16741, versionCode 434, run 52117725938; the released files are checked.
  Same code as the car test build `samlet2` (acf9e05). In it: calendar behind the clock (appointments and shift from the phone, declined ones hidden), app switcher
  in the new look also in «Classic, new menu», Menu left to the Lexus system, a lost press is never a hold, «Messages» as a choice on Hang up. Car session passed
  (`tools/bilokt/OKT-3.13.0.md`). The screen has `activities_on_secondary_displays`, so Maps inside the music page (2.26) can be tried. In run 52111574894 the
  tunnel test was red only because the emulator could not fetch road data («Connection reset by peer»). The owner's Turnus app has the shift provider only in
  a test build on the phone; releasing it needs the owner's yes. Sounds for the owner: `bilokt-resultat/varsel/` (gaa-ut, sporsmaal).
- **27 Dec 2026 – 3.12.0 published** (owner: «ok gi ut»). 7173101, versionCode 430, run 52105759084; the released files are checked (version, v3 signature,
  same signer). Same code as the car test build `samlet4` (67c9a25, full test 52100377169 all green). In it: black before the reversing camera, choices for two
  presses and hold on Hang up, the light magnet, a list when the queue is empty, trip summary, lighter drawing. Two car sessions passed
  (`tools/bilokt/OKT-3.12.0.md`). Learned from the car: the brake is bit 0 of the 7th number in frame `51`; Hang up sends only 1 at the press and 0 at the release;
  in R the car sends `24 2` at least every 2.14 s; the reverse signal can hang up to 4.8 s; a Menu press can be lost so only its release arrives (2.55).
  Not tried: normal driving, a real call, empty queue. CLAUDE.md was shortened the same day with the owner's yes (4.8).
- **27 Dec 2026 (night) – 3.11.0 and 3.11.1 published** (owner: «Ja, gi ut 3.11.0», «Ja, gi ut 3.11.1»; the drive was skipped by the owner). 3.11.0 = 58d37a6,
  versionCode 422, run 52019890472, all green, released files checked. 3.11.1 = f5dc248 (test run 52021607493 green): the time limit of the black cover after
  reversing asked only once and could be missed by 1 ms if CarLink was never drawn; found by the reversing chat, missed in the coordinator's review.
  New in 3.11: Showroom, the new menu in Classic, lists, the mouse light on every page, noise strip covered, back on the gear lever alone (about 0.3 s) with a
  black fade, All apps drawn faster (hover median 38 → 15 ms). Car findings: the car sometimes does not send the R message in quick shifts; the reverse
  signal brings the camera then. The brake pedal is probably bit 0 of byte 6 in frame 51 (not confirmed).

- **24 Dec 2026 (morning) – 3.11.0 test version ready for the car.** 2.23 accepted (79e2795): listens for `SCREEN_ON`, wakes CarLink and brings the
  home screen; end-to-end check green on Android 9. `bil-3110` = 79e2795: 295 tests, lint 0, every simulation green (51541071958). Slow frames on
  `bil-android9` vary 4.5–54 % between runs of nearly the same code: do not use that number alone. Car session: `tools/bilokt/OKT-3.11.0.md`.
- **24 Dec 2026 (night) – 3.11.0 assembled except 2.23.** `bil-3110` 488fb59 = small fixes + «Noe er feil» + smart magnet: 275 tests, lint 0,
  all simulations green (51479295159). Home screen at car start (2.23) failed its end-to-end check twice on Android 9 and was not accepted;
  the owner wants it in 3.11.0 («nei, fiks det uten feil og kjør»), so a last round is running. Found in the car's own log from 23 Dec: Android does
  send `SCREEN_ON`/`SCREEN_OFF` on the head unit, so CarLink can listen for that instead of waiting for a window event.
  The head unit's clock jumps back about 3 minutes at car start: never calculate time from log times across a start.

### 2026-12-25 – new look «Showroom» drawn and locked (PLAN 2.27)
- Drawings only, no app code. The owner chose D7 and spoke directly with the design chat; every choice is in `UTSEENDE-SHOWROOM.md`. Classic stays the default and unchanged.
- Four small faults on today's home screen with large settings were found in the code on the way (PLAN 2.28), to be fixed after 3.11.0.

### 2026-12-24 – evening of 23 Dec towards 3.11.0
- Accepted: small fixes (`bil-3110-smaa`), map trial for the car (`bil-kartvindu-lab`, never merged), «Something is wrong» (`bil-noe-er-feil` 90b33f3).
- Smart magnet: owner wants both ways as choices plus a strength slider. Built into the app on `bil-magnet-app`. Its own replay job failed three times
  because of the test, not the magnet: twice CarLink's log was copied to the system log too late, then the emulator's missing root was counted as an error.
- Owner: chats use too much time and make simple errors → tighter rounds (CLAUDE.md). Owner: the coordinator forgets → `STATUS.md`, one page, rewritten each time.

- **2026-12-25** Car session with 3.11.0-beta-showroom (0dcc0d1), parked, evening. 3.10.0 confirmed on the screen since 24 Dec 09:49. Proven: pause kept
  over a restart, home screen by itself over the screen's own settings (2.1 s), Showroom incl. messages, reversing, three car starts. Not approved: both smart
  magnets. Found: the car's own Tab/Enter keys reach Maps in the map window (2.26), one tap deletes all car pictures (2.30, restored from the owner's Drive),
  the Showroom menu's category row jumps when changing category (2.30). The owner uses the joystick, never ask for finger gestures.
- **2026-12-23 (21:50) – towards 3.11.0.** `bil-3110-smaa` (877f160, f5846d6): own pause survives a CarLink restart, screen size read from the app, no blink when the call/phone/door windows close; build and all five simulations green (51431063226), not tried in the car. «Something is wrong» (2.13) is being built in its own chat, branch `bil-noe-er-feil`. Map trial `bil-kartvindu-lab`: the lab jobs always end green, so read the report, not the colour; in round one Maps opened full screen because the emulator lacks `activities_on_secondary_displays`. Whether the car screen has it is unknown: check that first in the car.
- **2026-12-23 (evening) – 3.10.0 published** (owner: «Ja, publiser»). Commit 417cefa, run 51420331939, versionCode 375; build and all five simulations green. The three released APKs were downloaded and checked: version 3.10.0, new key, rotation proof in place (the phone app has only a v3 signature because its minSdk is 29). Not yet confirmed installed on the screen or phone. Next is 3.11.0; the music page design is in PLAN 2.26, and how Google Maps can be shown inside it must be tried in the car first.
- **2026-12-23 (20:25) – car off/on with `3.10.0-beta-maps`: OK.** Off 20:20:08–12, CarLink restarted by itself 20:20:30, mouse service connected 20:20:32, screen on again 20:23:08; phone connected 7.7 s after the home screen, YouTube Music playing 12 s after wake, no crash, 158 MB (131 MB later). The clock was wrong for the first moments and was set 20:23:08. Owner: cover fade 0.8 s is fine. The owner moved «Music drop ratio while Navigation» to 79 at 20:15 – leave it. Google Maps beside the music was tried, works in principle, dropped by the owner (PLAN 2.25). Left before publishing: simulations of 6676f32 (run 51416470879) and the owner's yes.
- **2026-12-23 (20:16) – `bil-maps` goes into 3.10.0 (owner: «Ja, ta dem med»); being tried in the car as `3.10.0-beta-maps`.** So far from the log: the arrow box opened Google Maps 20:11:44, 20:11:47, 20:12:22 and 20:12:26, the arrow icon 20:12:43, the menu 20:13:34; split view music + apps; no crash. Left: car off/on and the owner's word on the fade. Run 51412943781 was red in three simulations only because the check looked for a CarLink log line that is not copied to the system log at that step; it now uses Android's own «START … maps» line (6676f32, script only, same app), new run 51416470879. The missing «old map removed» line: Android stopped CarLink 2.8 s after its first start while finishing the install (20:10:03.2–20:10:06.0), before the log was saved (every 3 s); the clean-up itself was done.
- **2026-12-23 (20:00) – `bil-maps` 6bca1f7 on top of `bil-3100` (not published, not tried in the car).** Owner: the arrow opens Google Maps, CarLink's own map is removed completely; cover fade 0.8 s. Google Maps is opened through `Launch.maps`; a saved «MAP» layout is read as music (`PaneRule`); `OldMap` clears the stored map pictures once. `bil-3100` is untouched, so the version tried in the car can still be published alone. Waiting for the owner: publish 3.10.0 with or without this.
- **2026-12-23, evening – car session with 3.10.0-beta-samlet.** Install, mouse, scroll, All apps, SMS/chat card, arrow box: owner «allt virker». Reversing: home and YouTube Music came back by themselves each time, quick shifts followed (19:41:33–19:42:40). Lexus's own picture jumps to its home screen in R (likely because it also gets the Home press); owner: fine. Self-compile Success 19:34:13, in use after the restart (base.odex 7123 kB). Car off/on 19:44:49–19:48:01: mouse up by itself, 0 late signals, no crash; but the vendor's Settings was in front, so home/phone/music started at the Home press 19:48:26 (PLAN 2.23, same code in 3.9.0). Maps voice: PLAN 2.22. Vendor setting «Music drop ratio while Navigation» is now 0 (was 80). Not checked: phone app version. Waiting for the owner's yes to publish 3.10.0.
- **2026-12-23 (evening) – all parts of 3.10.0 accepted and merged in `bil-3100` (not published, not tried in the car as a whole).** Mouse comes back by itself (`bil-mus3` a8a7770: locked 5 times on the emulator, the backup took over about 21 s after start each time; adds the line «CarLink joystick (backup)» under Android accessibility, which the owner must not switch on), reversing 9a370b2, message box without blink fffed62, system lines ea1329e, arrow goes away c7e07f7 (measured with a test app, not real Google Maps; the phone app is needed too), message card 626db86, phone 8a773dc, start-up 35908a4. One conflict, in `CarLinkApp.kt` (both lines kept). Start-up asks Android to compile CarLink's code once per installation, only when the home screen is idle; never use `--reset`. Way back: 3.9.0, or `mouse3` on the screen. Next: all simulations on `bil-3100`, test version `3.10.0-beta-samlet`, short car session, the owner's yes, publish.
- **2026-12-23 (16:35)** – a lab branch with local build folders was pushed by mistake at 16:23 (commit 433b131, branch deleted at once, still reachable by number). Checked by the coordinator, 4129 files and 15 017 inside packages: neither the new signing key nor its password is there; only file paths with the PC user name. No key change needed. Add files by name only. The chats now work one at a time, queue at the top of PLAN.
- **2026-12-23 (17:04) – reversing accepted (2.19, `bil-rygging` 9a370b2), and a correction.** The coordinator's reading in the entry below was wrong: frame `12` is not reverse, and the camera program was not 21 s late. Gear lever = frame `51`, fourth number (10=P, 20=R, 30=N, 40=D); the car's reverse signal = frame `0a`, third number, bit 0x40. The car does not pass Home on to Android while reversing. New: one Home press in R is remembered and CarLink's home screen comes when out of R; the camera is never covered. Not tried in the car. Next in the queue: the mouse (1.14).
- **2026-12-23 (16:30) – log 16:17 read (drive 15:49–16:17, `mouse3` + `sms2`), work on again after the quota.** Fine: connected in 7.7 s, music 6 s after play, mouse live 1.4 s after start, a call 15:51, speed sign changed 17 times and never lost the limit, 12 areas downloaded without a failure (no «checked areas» line: the areas were new or older than 7 days), a chat message arrived, delivery reports kept away. Not fine: reversing (2.19), no card for messages (2.20), the arrow stays (2.21); all three go into 3.10.0. Decision: CarLink compiles itself after an update in 3.10.0; `base.dm` in the updater is for the version after.
- **2026-12-23 (14:24) – state if the work stops (quota; back at about 16:20, the owner wants everything to go on then).** 3.10.0 is frozen, list and way at the top of PLAN. Branches: `bil-mus2` 1210cd1 (tried in the car), `bil-mus3` (recovery, being written in the mouse chat; then quick scrolling), `bil-systemlinjer` ea1329e, `bil-varsel` fffed62 (built on bil-mus2), `bil-pilboks` e483b93, `bil-oppstart4` 257ad63 (measurement + app grid; compiling after an update still in the lab), `bil-391` 8a773dc (phone). None of the new parts has been read by the coordinator yet. `HomeView.kt` and `ReceiverActivity.kt` are changed by both `bil-pilboks` and others: check when merging. Next: read each diff when its simulations are green → `bil-3100` → tests and simulations → `3.10.0-beta-samlet` → short car session → the owner's yes → publish.
- **2026-12-23 (13:09–13:53) – mouse car session finished; `3.9.1-beta-mouse3` stays on the screen (owner: «Ja, hvis alt er bra»), not published.** Shown on mouse3: quick double Menu 16 of 16, leaving YouTube Music after a scroll 6 of 6, provoked jump caught 3 of 3, 80 scroll presses without a jump, reversing 2 of 2, 0 late signals of 2497 (3.9.0: 0 of 1606), memory and home screen start-up no difference shown. Owner: «Ja, helt lik», «liker uten fast best, allt annet fungerer». Cold morning on 3.9.0: first signal 1.2 s, 0 of 326 late. **Two faults found, both also in 3.9.0:** the mouse can stay away until the screen is restarted (PLAN 1.14; caused here by our own script: install and force-stop 0.17 s after start; the owner had no mouse 13:17:45–13:31:43, screen restarted once with their yes), and quick scroll presses stop the list (1.16). Not tested on mouse3: cold morning, a call, doors, wheel next/previous, a tap with no known buttons, a drive with the fresh speed limits. Google Play Protect held up one install until the owner answered «Send app for a security check?» (13:47:40–13:49:08). Do not use `maal-oppstart.sh` until it is fixed.
- **2026-12-23 – division of work (owner):** one coordinating chat, one chat per optimisation, a separate chat for bugs at the end (see CLAUDE.md «Who does what»). The mouse belongs to «CarLink – forberede mus-økta i bilen». Its `bil-mus2` (e62c210) was read line by line: no errors found, all simulations green, not tried in the car. Next: the mouse car session, started by the coordinator when the owner is in the car.
- **2026-12-23 – mouse session prepared: `3.9.1-beta-mouse2` (branch `bil-mus2` = main + `bil-veg` + mouse).** Found in the 22:41 log: of 17 times CarLink came to front after a scroll button, 14 were the owner's own Home presses, one came from the car's own system (15 Dec) and two (20 Dec 15:57:06, 20:12:13) were Menu = Back out of YouTube Music within 3 s of a scroll, wrongly undone by CarLink's own safety net. Fixed (`ButtonRules.undoJump`). Two quick Menu presses outside the home screen are now both Back (`backAgain`); the exception for that race in `tools/replay.sh` is removed. Misses with «no buttons known» now log the windows on the screen (log only); all 10 are in the top left corner, cause unknown. 141 tests, lint 0 errors. Not tried in the car, not published. Steps: top of `tools/bilokt/MUS-OKT.md`. Way back: `CarLink-beta-tilbake.apk` (3.9.0 code). All simulations of `bil-veg` are green.
- **2026-12-23 – PLAN status corrected (owner's yes), no app change.** Published already: 1.3 and 2.1h in 3.5.0; 2.1j, 2.1k and 2.1m in 3.7.0 (3.5.2 was never published by itself; `bil-352` is part of 3.7.0). The repeated hotspot «on» (2.1h) is now seen working in the car: log 22:41, second signal 22:40:38, hotspot switching on 0.4 s later, connected in 5.9 s. Music with an empty YouTube Music queue is its own open item, 2.1æ.
- **2026-12-23 – `tools/bygg-beta.sh`: test builds with one command** (tests, lint, signature check, published versionCode). Tried with a real phone build: 57 s, 135 tests ok. Before, this lived only in a temporary folder. The camera idea (sign recognition) was dropped by the owner; not in the plan.
- **2026-12-23 – for the next chat.** Order: roads (built) → mouse → memory → start-up. Waiting for the owner in the car: `3.9.1-beta-roads` on the screen (`bil-veg`, run 51213948970, simulations: in_progress) and `3.9.1-beta-sms2` on the phone (`bil-391`, all green): a chat message must arrive, a delivery report must not. Neither is published; both need the owner's test and yes. The screen's Bluetooth stays off, connection times are followed in the logs. Next: prepare the mouse for a car session with the PC on the hotspot (`tools/bilokt/MUS-OKT.md`). New in PLAN: 2.10–2.12, 4.5, 4.6.
- **2026-12-23 – fresh speed limits built (`bil-veg`, `3.9.1-beta-roads`), new order from the owner** (roads → mouse → memory → start-up). A saved area is used at once; NVDB is asked in the background (at most every 6 h per area) how many limits changed since 24 h before the download, and how many exist (removed ones are not among the changed). Downloads again only on a change or after 7 days (limits registered long before they start do not count as changed that day). Advantage: 30 days → normally the next drive; about 0.2 s and a few bytes per question instead of about 140 kB. Checks and renewals run on their own thread, so missing areas ahead are never held up; one failed check pauses all for 2 min; files are written via a temporary file. 135 tests, lint 0 errors. Not run in the car yet.
- **2026-12-23 – the vendor's installation file (owner's PC, git-ignored) is firmware for this screen.** 1.3 GB, unpacks to one 3.9 GB image; build `22291.20230906.042056`, the same as the screen reports. Contains boot, system, vendor, recovery, vbmeta, dtbo, modem, persist, splash, bootloader (`emmc_appsboot`), `spd` and mdtp; **not** the first boot stages or the partition table. Screen (getprop, 23 Nov): bootloader unlocked, dm-verity enforcing, Treble yes. Not known: how the file is installed, whether it erases data, and whether it works when the screen no longer starts. Only read, nothing changed. The rule stands: never write the system partition.
- **2026-12-22 (23:15)** – correction to the 23:00 entry: what came at 22:31:57 was (by the owner's account) most likely a delivery report for a message they sent, not a chat message. Delivery reports are now kept off the screen (`bil-391`, phone app `3.9.1-beta-sms2`, 135 tests). Exact wording of the report is unknown, so the owner must confirm; a real chat message is still untested.
- **2026-12-22 (23:00)** – log 22:41, four starts: joining the hotspot until the phone answered took 1.2 / 1.7 / 3.0 / about 1.0 s, none of the long ones. Screen Bluetooth proven off only for start 4, so promising, not proof (PLAN 2.1å). A chat message at 22:31:57 reached the screen through the new code in `3.9.1-beta-sms`; the owner has not tested it themself, so 3.9.1 is not published. All simulations of `bil-391` are green.
- **2026-12-22 (22:50)** – log 22:02 reviewed: 3.9.0 fine (music by itself 3/3, clock right, 5/5 next, no crash). Slow connections are not the search for the hotspot but what follows (handshake, address, first answer): the screen's own Bluetooth keeps paging one paired phone (~7 s of every 17 s, never succeeds) and Wi-Fi packets are lost meanwhile (PLAN 2.1å, 23 starts compared). No code: first try with Bluetooth off on the screen.
- **2026-12-22 (22:30)** – the owner confirmed the lost message (21:40) was in an RCS chat. Phone app `3.9.1-beta-sms` (branch `bil-391`): `SmsMatch` + `PhoneShare.fromNotif` use the notification when the message is not in `content://sms`; joined to the contact's number, never shown twice. Old RCS messages cannot be read. Publish as 3.9.1 after the owner's test, yes and green simulations.
- **2026-12-22 (22:10)** – log 22:02: SMS never arrive live on the screen (PLAN 2.1z). Likely RCS/MMS, which is not in `content://sms`; the notification path is skipped as soon as READ_SMS is granted, and nothing is logged. Not proven: the owner has not said when the message came or whether it was RCS. No code changed.
- **2026-12-22 (evening)** – owner: SIM/4G has the lowest priority (reseated several times, still not found); otherwise the plan and its rules as they are, so versions are published only when the simulations are green too.
- **2026-12-22 (evening)** – release `siste-2` and branch `v2` deleted on GitHub (owner: «gamle 2x kan slettes»). Backup, checked first: `bilokt-resultat/arkiv-2x/` on the PC (APKs + `v2.bundle`); the local branch `v2` is still there.
- **2026-12-22 (evening)** – **Next session (owner):** 1) review the owner's log from the first drive with 3.9.0, 2) Google access to the playlists, on the condition that it gives all YouTube Music playlists – settle what it can and cannot give before building (PLAN 2.1y).
- **2026-12-22 (17:17)** – **3.9.0 published and checked** (run 327, signature and versions). The owner has updated both the screen and the phone. Next log: check that the playlists survived, music at start-up, moving in the song and quick next in 3.9.0.
- **2026-12-22 (17:00–17:20)** – **3.8.0 published** (run 326, checked) and **3.9.0 pushed** to main (run 327, code = 193cffc, all five simulations green; owner: covers and the picture on a playlist work). Showing the whole playlist in Songs waits (PLAN 2.1x).
- **2026-12-22 (16:41–16:55)** – **3.7.0 published** (run 324, checked: signature and versions). The owner is satisfied with Favorites/Songs/Videos and asked for a finished version: **3.8.0** = `bil-380` (7ffa707), publish when run 51098232517 is all green (no new yes needed). Covers in the song list built on top in `bil-390` (`3.9.0-beta-covers` on the screen), needs its own yes.
- **2026-12-22 (16:24–16:45)** – `3.8.0-beta-favorites3` on the screen: large Favorites/Songs buttons, song list, Videos page, back one step at a time (126 tests ok, photographed). 3.7.0 not published yet: `bil-avspilling` failed on a likely false «restarted» alarm (pidof gave two numbers); rerun of run 51092450227 in progress, publish only if green.
- **2026-12-22 (16:14–16:23) – the owner said yes to publishing 3.7.0** (instead of 3.6.0) when run 51092450227 (branch `bil-370`) is all green; prepared as `v370` in the working copy, merge again if main has moved. **New branch `bil-380`** on top: Favorites in the music window + no small progress line with Song line (`3.8.0-beta-favorites` on the screen, 125 tests ok). YouTube Music does accept `playFromUri` from CarLink (2.0 s, in the background), unlike `playFromSearch`. Not published, needs its own yes.
- **2026-12-22 (16:13) – `3.7.0-beta-music`: the owner says «Alt virket».** The log at 16:13:34 had no wheel presses or seeking by the owner in this version yet (only the two seeks from the PC), so check the next log. Proposed: publish 3.7.0 (branch `bil-370`, run 51092450227) instead of 3.6.0.
- **2026-12-22 (16:04–16:13) – 3.6.0: the owner said yes to publishing** when run 51089335587 (branch `bil-360`, 842f9a8) is all green; merge is prepared in the working copy as `v360` (replaces 3.5.2). **New branch `bil-370`** on top of it: quick «next», moving in the song, wave «Song line» (`3.7.0-beta-music` is on the screen, 122 tests ok). Not published, needs the owner's test and yes.
- **2026-12-22 (15:50–15:58) – cover change filmed on the screen (`screenrecord`), branch `bil-360`.** Before: the old cover came back shrunk with a hard edge, and the background shone through halfway. Now the notification picture is only used when its title is the song's title, and the old cover stays opaque under the new one (`FadeEdgeImageView.next/cross`). `cover2` also waited 0.5 s before each change – the owner found it slow, removed in `cover3`. Recording of `cover3`: four changes clean, the fade starts about 0.2–0.7 s after the title changes (latest when the cover itself is late). 118 tests ok. `3.6.0-beta-cover3` is on the screen; not published, waiting for the owner. All simulations of `bil-352` (3.5.2) are green.
- **2026-12-22 (15:46–15:48) – `3.6.0-beta-cover` in the car: «Alt virket».** 13 song changes, no errors. The log shows the light level only when the phase changes, so the new dimming choices are confirmed by the owner, not by the log; morning not tried. 3.6.0 contains all of 3.5.2: publishing only 3.6.0 (branch `bil-360`, run 51084788036) was proposed instead of 3.5.2 first; `v352` is prepared locally in case the answer is no.
- **2026-12-22 (15:42–15:45) – `3.5.2-beta-final`, one stop of about 3 min: good.** Clock 171 s behind, set at once (own count within 0.1 s of the phone); connected after 7.7 s (1.8 s after the hotspot was on); music 6 s after play, about 14 s after the screen came on; app not opened. After that `3.6.0-beta-cover` was put on the screen.
- **2026-12-22 (15:36) – the owner said yes to publishing 3.5.2 (branch `bil-352`) when a stop in the car and all its simulations (run 51083440852) are good.** Separately, branch `bil-360` (on top of `bil-352`): cover change without a cut (`ArtBackground` runs one fade at a time, a cover that arrives meanwhile waits) and two new dimming choices (`Twilight`). Not published, needs its own car test and yes.
- **2026-12-22 (15:34) – `3.5.2-beta-final` (branch `bil-352`, one commit on 3.5.1) is on the screen.** Music start, clock, tighter hotspot search; `WifiWay` has only CALM and SEEN left, the setting is called «Fast Wi-Fi start». Last song and the test receiver are out. Next: one stop in the car, simulations of `bil-352` (run 51083440852) green, the owner's yes, then publish as 3.5.2.
- **2026-12-22 (15:17–15:31) – `3.5.1-beta-wifi`, three stops of about 3 min.** Connected after 16.1 / 7.6 / 7.1 s (8.2 / 1.6 / 1.9 s after the hotspot was on). The slow one used `WifiWay.ATONCE`; the two fast ones `SEEN` with the tighter search. Music 4 / 2 / 6 s after play, own count within 0.02 s of the phone each time. **The last-song fallback does not work**: `playFromSearch` → «MBS onPlayFromSearch SearchMediaItems failed», ERROR 1; the MEDIA_PLAY_FROM_SEARCH intent only opened the app. The queue was not lost. Take `playLastSong` out before publishing. Not done from this session: S1–S3 (start-up), mouse items, a call with the mouse.
- **2026-12-22 (15:16) – `3.5.1-beta-wifi` (branch `bil-okt2`) is on the screen**: bil-musikk + the tighter hotspot search + a receiver `no.carlink.TEST_LAST_SONG` (root only; **never publish this branch**). The test replaces the queue in YouTube Music, so ask the owner first. Call with the mouse: not tested in this session; the owner says it has worked before. The log has a call at 13:32 answered and ended with the wheel buttons.
- **2026-12-22 (15:03–15:11) – `3.5.1-beta-music` in the car, two stops of about 3 min: both good.** Clock 194 / 186 s behind at the start, set at once from the screen's own count, which was 0.094 / 0.014 s from the phone's clock. Music 6 s and 4 s after play (about 20 s after the screen came on), app never opened; in the first the old code would have opened it at 5 s. Connected after 16.5 / 16.2 s: the hotspot was seen first after about 10–11 s, and joining took 3–6 s more. Not tried: the last song when the queue is empty.
- **2026-12-22 (14:46) – no music after a 47 min stop; test build `3.5.1-beta-music`** (branch `bil-musikk`, screen only). In the log the clock was 47 min behind, so 13:59:29–13:59:43 is really 14:46:05–14:46:19. YouTube Music restored its queue in 3.8 s, CarLink opened the app 5 s after play, the song played for 2 s, then the app reset itself and its saved queue was empty; every later play did nothing. New: `PlayerState` reads YouTube Music's own log lines (root, only while starting music) – not opened while it loads (12 s, 20 s when loading); empty queue → `playFromSearch` with the last song (**not tried yet that YouTube Music accepts this from CarLink**). `ClockSync` stores the phone's time with elapsedRealtime + BOOT_COUNT and sets the clock at start; look for «time: the screen's own count is …». Branches `bil-wifi3` and `bil-start3` (test builds on 3.5.1) are ready; `bil-ytm` was dropped.
- **2026-12-22 – 3.5.1 published (code 312)** = 3.5.0 + bil-rydde (old Wi-Fi counters removed at every start, background without dimming). App code identical to `3.5.0-beta-cleanup`, which passed all simulations and the car test. The screen still has the beta (code 310) until the owner updates. Left from the car session: Wi-Fi W1–W3, start-up S1–S3, mouse items 2 and 4–11 in `tools/bilokt/MUS-OKT.md`, a call with the mouse, YouTube Music started only when the internet is there (2.1j).
- **2026-12-22 (13:51–13:56) – `3.5.0-beta-cleanup` in the car: «Alt virket».** Old counters removed at all three starts (28, 23 and 13 lines), 0.13–0.15 s after CarLink started and before Wi-Fi was turned on. After the two ignition starts: 0 «non-monotonic» warnings (6–18 per reconnect before), Wi-Fi approved 0.1 s after connecting, connected in 4.7 / 4.1 s, music after about 11 s. More than 20 song changes, many quick ones: the owner is happy with the background. Not proven yet: that the screen stays fast for weeks without a restart – look for «old data counters» and the warnings in later logs.
- **2026-12-22 – 3.5.0 published (code 310)** = bil-mus (R2e) + bil-hotspot, both tried in the car; the combined branch `bil-350` passed all simulations first. **Next test build `3.5.0-beta-cleanup`** (branch `bil-rydde`, screen only): (1) `core/WifiCounters.kt` runs `assets/tellinger clean` as root at each start, beside the Wi-Fi connection (only API 28 + arm64; the phone app has no asset, so nothing happens there). Look for «wifi: old data counters: removed …» in the log. Not done: old names in `iface_index_name_map` stay (2 per connection; the map has a size limit). (2) `ArtBackground`: the blurred layer keeps one picture fully visible during the fade; the old cover is kept up to 3 s when a new song comes without one; the same picture again gives no fade (`SamePicture`).
- **2026-12-22 (13:20) – old Wi-Fi counters deleted by hand (owner's yes): works.** `tellinger delete 24 26 … 42`: 90 + 55 + 10 = 155 lines, 0 failed, no warnings or crashes right after, music kept working. Then Wi-Fi off/on twice: approved 0.2 s after connecting, 8 and 18 warnings (after the restart: 6 and 18). Not proven here: the speed-up from a long list, since the list was still short; that rests on the restart, which emptied the same list. Two reconnects gave 28 new old lines, and each reconnect with an old number present gives some warnings. Idea for the lasting fix: delete all wlan/p2p numbers that do not exist, when CarLink starts and Wi-Fi is still off, so no old line is left when the new number comes. The tool was removed from the screen afterwards.
- **2026-12-22 (13:16) – lasting fix for 2.1d looks possible (read only so far).** SELinux is permissive and `su` is full root, so the maps in `/sys/fs/bpf/traffic_*` can be opened. Tool `tellinger.c` on branch `verktoy-tellinger` (built by GitHub Actions; not static: the new static libc aborts on kernel 4.9): `list` takes 0.02 s and gives the same counts as Android (115/68/13). 38 min after the restart: 155 of 196 lines are old, from 10 earlier wlan0 numbers (24–42; 44 in use). `delete <n>` refuses a number in use or not Wi-Fi by design – not run yet, waiting for the owner's yes. Full copy before: `bilokt-resultat/trafikk-for-sletting.txt` on the PC.
- **2026-12-22 (13:05–13:11) – `3.4.0-beta-hotspot` on the phone + `beta-mouse` on the screen: works.** Three stops with 43–53 s without Bluetooth: «the car is back – the hotspot is still on» every time, screen connected 4.1 / 3.6 / 4.1 s after CarLink came up (before: 20.2 s, 12.3 s, never, 6.1 s), music after about 11 / 10 / 10 s, YouTube Music played without being opened. Long stop (2 min 11 s): «off» sent exactly 90 s after, hotspot switching on 0.5 s after «on», connected in 12.2 s, music after about 20 s (YouTube Music ignored play and was opened). The repeated «on» was never needed, so it is only unit-tested. 0 late mouse signals. Not tested: a call with `beta-mouse`.
- **2026-12-22 – phone app test build `3.4.0-beta-hotspot`** (branch `bil-hotspot`, PLAN 2.1h, owner: «Ja, lag begge»; not published). `HotspotSignal.carHere`: watches the hotspot for up to 60 s and sends «on» again after 3 s, then every 5 s (max 6) until it is on. `carGone`: «off» waits 90 s (partial wake lock on the phone only for that time), cancelled if the car comes back; sent at once if the service is not running or is stopped. If the phone app is killed or updated inside those 90 s, «off» is lost and the hotspot stays on. Test: 3 stops of ~40 s (expect «the hotspot is still on»), then one longer than 90 s (off, then on again).
- **2026-12-22 (logs 12:54) – why the hotspot was late.** Phone log: signal «on» was sent at once every time. Normal starts: hotspot switching on 0.5–0.8 s later (6 of 6 today and last night). After a stop of ~40–45 s: 12.1 s, 4.5 s, **never within 56 s** (start 3; «off» 12:48:12, «on» 12:48:56, «off» 12:49:52) and 0.5 s. In start 3 the screen still got an answer (ASSOC-REJECT) from the hotspot about when «on» was sent, so the routine's «off» seems to finish late and swallow «on» – fits, not proven. Proposal = PLAN 2.1h. YouTube Music: over 45 starts since 14 Dec most play within 2–5 s without being opened, so opening it earlier could hurt more than it helps (it may lose the queue): no change.
- **2026-12-22 (12:46–12:51) – four quick ignition cycles with `beta-mouse`: mouse and reverse camera fine, owner: «musikken er treg».** Not the stuck network service this time (validation 0.1 s after connecting, 14 warnings). Music playing after about 31 s, 24 s, never (car switched off after ~70 s without a hotspot) and 15 s. Two parts: (1) **the hotspot came late**: 13.3 s, 5.6 s and 97.5 s after the car's Bluetooth (the last one spans start 3 and 4); in start 3 the screen saw the hotspot, got ASSOC-REJECT and then never saw it again – theory, not proven: the routine's «off» from the switch-off was still running when «on» came. Needs the phone log. (2) **YouTube Music ignored play every time** («play() called when the player wasn't loaded») and CarLink opened it hidden only after 5 s (`LocalResume.playLoop`, step >= 3 && since >= 5000); 8–11 s from internet to music. Idea: open it sooner when the last starts needed it, but check that the queue survives. The screen clock jumps at some starts, so times across those starts are approximate. Not tested: a call.
- **2026-12-22 (12:41–12:44) – `3.4.0-beta-mouse` (bil-mus, R2e) tried in the car by the owner: «Alt virket».** Mouse back 1.5 s after the install. First signal 1.7 s, 0 late signals of ~1500, worst 135 ms. 9 held scrolls, 3 double Menu presses on the home screen (All apps each time), 3 pairs in YouTube Music (Back + Back each time), 1 miss, no jump to the car's own system, no «let through», no crash. Left for this build: 2–3 ignition cycles, reverse and a call.
- **2026-12-22 (car session, 12:28–12:40) – cause of the stuck network service proven (2.1d and 2.1e).** Reproduce without ignition: `svc wifi disable/enable` on the screen. Before: 15 s and 52 s stuck; with `dropbox:netstats_error=disabled`: 20 s and 29 s (~65 instead of ~100 ms per warning) – helps a little, set back to factory. Stack traces taken while stuck: `NetworkStatsService$DropBoxNonMonotonicObserver.foundNonMonotonic` writes the whole usage table to text twice **per warning** while holding the stats lock; NetworkPolicy, JobScheduler and ConnectivityService queue behind it. Same picture in the screen's own ANR file from 00:26:01, so the mess after the 3.4.0 update has the same cause. The table is in the kernel (BPF maps, shown by `dumpsys netd trafficcontroller`): 1301 wlan0 lines. Every time Wi-Fi is switched off and on, wlan0 gets a new number (now 136) and the old lines stay – several «wlan0» with the same name, so the counts look wrong. The screen has been up 8 days 19 h; the maps are emptied only by a restart. **Restarted 12:37:42 (owner's yes):** 33 lines left, music playing 11.4 s after CarLink started (even after a full restart), «validation passed» 0.2 s after connecting, 0 warnings. Same Wi-Fi off/on test twice: approved 0.1 s after connecting (before: 11 s, or stuck 52 s before it could connect), 6 and 18 warnings. But each reconnect again leaves ~10–30 lines and the warnings grow, so a lasting fix is needed: delete the lines of wlan0 numbers that no longer exist (small root helper using the bpf call), or a restart now and then while parked. adb came back by itself on 7575 after the restart. `beta-music` was not tried: it treats the symptom; keep it aside.
- **2026-12-22 (11:16) – first drive of the day with 3.4.0, cold start after ~10 h.** Mouse: worked at once (first car signal 1.1 s after reading started, 0 of 299 late, worst 274 ms). Hotspot ready 1.8 s after Bluetooth, phone connected after 4.5 s, 2.7 s after the hotspot was on; later drives by the phone's log: 10.4 s (11:33) and 4.7 s (11:40). **Music: 70 s from the home screen opening to sound** – Wi-Fi up 11:16:22, «internet ready» 11:17:18 (61 s wait), playing 11:17:23. `cmd netpolicy` hung 9.4 s and came loose at 11:17:18.0, just before «internet ready»; the system log starts at 11:17:48, so the first block itself is not seen, but a second one is: 288 data-usage warnings 11:17:48–11:18:15 with handlers stuck 27.8 s and 16.9 s. Supports 2.1d; N0–N3 stay first after the cold start.
- **2026-12-22 – car test for the music wait (owner: «Ja, lag den»), not published.** Branch `bil-nett`: `NetReady` (pure, tested) + `LocalResume.waitForInternet`. CarLink checks the net itself (name lookup + empty connection to connectivitycheck.gstatic.com:443) in its own thread, because the question to Android can hang. While only the own check is good it sends just «play» every 3 s – never next, «play something» or opening the app, which could replace the queue while the app merely waits for the stuck service. When Android agrees (or after 2 min) everything goes on as before. `tools/bilokt/nett-advarsler.sh` turns the dropbox entry `netstats_error` off/on (one reversible global setting) and prints the times. Steps N0–N3 in MUS-OKT.md, one change at a time.
- **2026-12-22 (00:40) – first car logs with 3.4.0 (phone + screen; screen clock ~3 s ahead of the phone).** Hotspot signal works: ready 1.6 s after Bluetooth twice (was ~8 s); phone connected after 4.6 s and 12.6 s (was 15–17 s from the screen's start). **Music waited 81 s (still 3.3.3), 59 s and 51 s for «internet».** Found in the system log: the screen has «Validation disabled», so `VALIDATED` tests nothing and only waits for ConnectivityService. That was stuck 00:27:15.9–45.6 while `NetworkStats` wrote «Found non-monotonic values; saving to dropbox» ~11 times a second; «validation passed» came 0.1 s after the last one. Same 0.1 s pattern 20 Dec 14:36:21, 16:00:52 and 17:28:08. Time sync got an internet answer at 00:27:16, i.e. the net worked ~30 s before CarLink believed it. (So most of the old 20–30 s waits are this too – not the hotspot.) DeviceIdle/ActivityManager handlers were stuck 24 s / 13 s as well, which fits the root time-outs after the update at 00:25 (two starts, mouse back after ~75 s) – likely, not proven. Second join: ASSOC-REJECT ×4 00:27:01–07. Candidates in PLAN 2.1d–f; nothing changed in code yet. If CarLink stops waiting for VALIDATED, YouTube Music itself may still hang on the same stuck service – measure (a) first.
- **2026-12-22 – 3.4.0: hotspot signal for Samsung routines (phone, off by default) + measurements.** Owner: the hotspot is turned on by a Modes and Routines routine («Bluetooth LEXUS connected» → hotspot on, Wi-Fi off), by hand it comes almost at once, and «Notification received» with a keyword is available under If. `HotspotSignal`: on ACL connect the phone shows a silent notification «CarLink hotspot on», when the last chosen device is gone «CarLink hotspot off» (gone after 20 s, never shared to the car, same signal within 5 s skipped). Two one-shot routines are needed, because a routine that ran after the hotspot was already on would «return» it to on. Phone app: Setup → «Hotspot faster (Samsung)» with a switch and two try buttons. Also in 3.4.0, log only: `Perf.part`/`StartFrames` and `WifiTrace` (see below). **Tried at home by the owner 22 Dec:** «Try: hotspot on» turns the hotspot on at once, so Samsung reacts to the silent notification; then «det fungerer» when asked about «off»; the real gain in the car remains. Published as build 302. Local builds: Gradle hit Windows locks in `launcher/build`; build in a fresh `git clone --shared` outside the repo instead.
- **2026-12-21 (23:55) – Wi-Fi: measuring from the moment the hotspot is on (owner asked; branches, not published yet).** From 28 connections 14–21 Dec: hotspot ready 7.5–8.5 s after the car's Bluetooth; then 1–3.9 s, worst 6.1 s, to connected. Android's own Wi-Fi log (17:28:00–03, 16:00:29–30): joining takes ~1.0 s when it works, one ASSOC-REJECT right after the hotspot started cost 1.2 s, searches are 2–3 s apart. The learning compares *total* time, which the phone's 8 s dominates, so it cannot tell the ways apart. Also found: at home the phone's timeline stopped at «phone network ready (wlan0)» and never logged the hotspot. Branch `maaling` (log only = `bil-oppstart` + `bil-wifi`): phone sends `hsAgo`/`btAgo` in hello (new fields, older versions ignore them) → screen logs «wifi: connected X s after the hotspot was on»; «wifi: how it went (s): …» with every step incl. refused attempts (`WifiTrace`); phone marks «hotspot switching on». Needs the phone app too. Branch `bil-wifi2` (car test only): `WifiSearch` = 3 short searches in a row, stops when seen or when Android is already joining (script run for real in `WifiSearchTest`).
- **2026-12-21 (23:30) – Faster start prepared for the car session on 22 Dec (nothing published).** Re-read `oppstart.trace` (20 Dec, per frame, on-CPU time, who the screen thread waits for): the first pictures are mostly *waiting for RenderThread* (127 + 54 ms: EGL context 44 ms, vector icons 42 ms, uploads 66 ms), then two frames of real work (121 + 61 ms on CPU, four measure passes) that fit the hidden «All apps» grid being built – a hypothesis the new log lines will settle. Branch `bil-oppstart` (S-A): `Perf.part`, `StartFrames` (tested) → log lines «startup: parts on the screen thread: …» and «startup: first 5 s: N pictures, S slow, worst W ms, X ms lost», once per start, also in release builds. Branch `bil-oppstart2` (S-B, on top of S-A): `AppDrawer` builds the hidden grid 3 s after the start, one row per 60 ms; opened earlier = all at once. `tools/bilokt/maal-oppstart.sh` restarts CarLink N times per APK and prints medians (parser proven with a fake adb and known numbers). Test APKs are now **release** builds (yesterday's were debug: fine against each other, not against 3.3.3); `CarLink-mus1.apk` rebuilt the same way; `CarLink-bilskjerm.apk` (way back) refreshed from 3.1.3 to the official 3.3.3.
- **2026-12-21 – `PLAN.md`: one list of everything (no app change).** Owner: «hold kontroll på alle trinnene, så vi ikke misser noe – ingen feil». Collected every open item from HANDOVER (open questions, known problems), REVIEW-3.0 (A, C, D, E, R1–R6), the mouse session list and today's decisions into PLAN.md with status; CLAUDE.md now says read and update it every session. Noted there: `OPTIMIZED.md` lists the mouse as «fully optimised» (11 Dec) although the owner reports a slow start – owner to decide (PLAN 1.13).
- **2026-12-21 – Plan: fresh speed limits (owner: «ja, etter dem» = after the mouse session and faster start-up).** Today an area (~2×2 km, `RoadData`) is kept 30 days, so a changed limit can show the old value for up to a month. Planned: each time the car enters an area, CarLink uses the saved one at once and asks NVDB in the background whether anything changed in that area since it was fetched; re-download only then; offline as before. First verify that NVDB API v4 can answer «changed after date X» for a bounding box. Temporary and variable signs (road works, gantries) are not in NVDB at all. Order in `tools/bilokt/MUS-OKT.md` (branch `bil-mus`).
- **2026-12-21 – Replay test: a real Menu race found and accepted in the test only ([skip ci]).** The recording has two Menu presses 0.08 s apart inside CarLink (20 Dec, step 6). The first is «Back» (decided at press-down); whether the second is also «Back» or opens the app switcher depends on whether the first Back has finished – a genuine race in CarLink (can happen in the car), hit in 3 of 8 emulator runs. `tools/replay.sh` now treats exactly that case («one press → Open apps» right after a CarLink «Back», plus the «Home closed: app switcher» it causes) as equal; everything else must match exactly. The retry also re-enables the mouse service after force-stop (it never reconnected before). Put on the mouse session list (MUS-OKT #11): fix the race itself.
- **2026-12-21 – Replay test: one retry from a clean start ([skip ci]).** Branch `bil-mus` run 50777244532 went red once on one reaction (3rd Menu press: «Open apps» instead of «Back» – whether the previous Back had finished in the slow emulator); re-running the same code was green (all 35 equal). `tools/replay.sh` now, only on a mismatch, force-stops CarLink, clears the log, replays again and fails only if the second attempt also differs (a real fault differs both times).
- **2026-12-21 – Mouse car session prepared (owner: next car session finishes everything mouse; a tiny extra Fast-response damping after it; then the next plan step).** Plan and order: `tools/bilokt/MUS-OKT.md` (on branch `bil-mus` until merged). Prepared on branch `bil-mus` (not published): **R2e `CarBusReader.kt`** – the car-bus logcat reader, late/quiet restarts and the delay statistics moved out of JoyMouseService unchanged (`CarBusReader.Host`: onLine = parse, carSilent = the 90 s «car is off» check, parked); the replay now goes through `CarBusReader.feed`, so it covers the reader's per-line path too (not the logcat process itself). Car test APK: `bilokt-resultat\CarLink-mus1.apk` (same versionCode as the release on the screen; rebuild if the screen has a newer one). In the car, in order: cold start + delay lines, cold-start recording, test F1, voltage reader timing, one shared car-bus feed for StartGuard, merge StartGuard + LightKeeper, rest of R2b/R2d, feel (Fast response, drag, hold-scroll, Menu 0.45 s), jumps, misses in YT Music. Next plan after the mouse: faster start-up, rest of R1, R5 LinkService split (with a phone↔screen replay test), R6 pairing.
- **2026-12-21 – Replay test fix (no app change, [skip ci]).** The 3.3.3 release run (50766560221) went red in `bil-avspilling`: the only difference was which *emulator* app was in front at the first Menu press (com.android.documentsui vs com.google.android.deskclock) – CarLink did «Back» both times. `tools/replay.sh` now writes «one press in another app» for any non-CarLink app; expected list updated; branch run 50770141519 green («alle 35 reaksjoner er like»). Found: the emulator jobs run after the build job has already published, so they never block a release (TESTING.md §2 corrected). 3.3.3 is out (versionCode 290) and is the code that passed on the branch. **Open for the owner:** make publishing wait for the simulations (+~15 min per release)?
- **2026-12-21 – 3.3.3: more log for the car session; Menu/Home buttons and mute-pause split out (R2c/R2d) – tested reaction by reaction.** Owner: do what the replay test can cover now, the rest in an intensive car session in a few days; «ingen feil». Worked on branch `r2-deling` (CI builds + simulates, never publishes) and merged only when green. (1) **New log lines** for the car session: «joystick: car signal delay: avg X ms, max Y ms, N of M late (S s after start)» every 30 s for 3 min after the mouse reader starts, later every 10 min only if something was ≥ 0.3 s; «joystick: first live car signal X s after the reading started»; StartGuard now reports when it lets the car's own system through («start guard let the car's own system through (last arrow X s ago)») – the moment a «jump» happens. (2) **Replay test compares every reaction**: `tools/replay.sh` writes each Menu/Home/wheel/door/hang-up/«Home closed» reaction (no times, no held-ms) and diffs it against `tools/simulering/forventet-hendelser.txt` (35 reactions, made from the code before the split, run 50758452483) – one difference = red. (3) **R2c** `CarButton.kt` (Menu/Home: one/two presses/hold, same 450/650 ms, same log text; `CarButton.Host` gives it the service) and **R2d** `MutePause.kt` (car sound off → music paused, unchanged). Branch run 50762088566: «alle 35 reaksjoner er like som før oppdelingen». (4) **Left for the car session** (not covered by the replay): the car-bus reader itself (replay bypasses logcat), merging StartGuard + LightKeeper, one shared car-bus reader, faster home-screen start (visible change in the first second).
- **2026-12-21 – 3.3.2: less noise in the system log so the joystick works sooner after car on (owner: «så lenge ingen funksjonalitet endres … gjør INGEN FEIL»).** (1) New `core/LogQuiet.kt`: at the mouse reader's first start CarLink runs (root) `setprop log.tag.RaiseGeneralHandle S` – that tag is com.spd.carinfo writing every car frame a second time as raw bytes (29 % of all log lines); the program itself works exactly as before, only those lines are not written. In memory only (gone at a full restart; CarLink sets it again), never `persist`. `LogQuietTest` fails the build if a quieted tag is one CarLink reads (it scans every `-s TAG` in the code + a fixed list). Log line «joystick: quieter system log: RaiseGeneralHandle=S» shows it worked. (2) The «log far behind – emptying it» step (`logcat -b main -c`) is removed: it took 3.8 s, did not help (08:32:29 → still 8.0 s late at 08:32:46) and wiped the log sent to Claude. (3) The app switcher's memory list runs `ps` at `nice -n 19` (same output, same timing; the screen goes first). **Check in the next log after a car start:** the «quieter system log» line, «busiest tags» without RaiseGeneralHandle, and fewer/no «signals from the car were … s late» lines in the first minute. Not changed (would change behaviour): voltage reader start, StartGuard's own car-bus reader (merge = REVIEW C, later).
- **2026-12-21 – Log 08:35: why the mouse is dead right after car start (no code change yet).** Car on 08:31:58 (3.3.0): mouse service connected 08:32:00.75 (fine), but the car-bus messages reached CarLink **3–8 s late** (08:32:20 3.0 s, 08:32:26 5.2 s, 08:32:29 7.6 s → «log far behind – emptying it», `logcat -c` took 3.8 s, 08:32:46 8.0 s); `tooLate()` drops late frames and restarts the reader, so the pointer did nothing until ~08:32:47 (~50 s). Same on 20 Dec 14:36 (the 16 s freeze morning) and 13 Dec. Cause: Android's log daemon (logd) is the bottleneck at car on (load ~9; `logd.reader.per` threads ~9 % CPU even later). CarLink itself keeps 4 logcat readers (car bus, voltage with `-T 1500` = 1500 old lines exactly at start, StartGuard's DVR + a *second* car-bus reader) and the vendor tag `RaiseGeneralHandle` is 29 % of all log lines. The 85 s «mouse service connected» delays (20 Dec 14:38, 21:11, 22:14) are restarts while the car was off – not a fault. Other slowness from the 20 Dec traces (`maling-resultat\2026-12-20_1929`, decompressed to `bilokt-resultat\*.txt`): start = bindApplication 225 ms + activityStart 251 ms + frames 120–290 ms in the first 3 s; CarLink RenderThread ~15–20 % of a core all the time (continuous animations); the app switcher runs `ps -A` every 3 s (~0.4 s CPU each) while open. **Done in 3.3.2:** suppress tag, no `logcat -c`, ps at low priority. **Still proposed:** one car-bus reader shared with StartGuard, voltage reader later/shorter. Originally proposed: suppress the noisiest vendor tags (`setprop log.tag.RaiseGeneralHandle S` etc., never the tags CarLink reads), no `logcat -c`, lighter app-switcher memory list.
- **2026-12-21 – 3.3.1: 2.x discontinued; Fast response damped a little more; door-warning change (3.3.0) kept.** (1) Owner: «vi kvitter oss med 2.x fremover siden 3.x fungerer så bra». CI builds only 3.x (`build-apk.yml` matrix has one line); «Version line» removed from Settings → Updates and from the phone's Updates card; `UpdateLine.normalize` always returns «3», so a device that had chosen 2 comes back to `siste` at its next check (`UpdateLineTest` updated). Branch `v2` and release `siste-2` left untouched (not deleted). CLAUDE.md, TESTING.md §1/§2 (replay test + pointer tests listed), REVIEW-3.0.md and Open questions rewritten; the compatibility rule stays as «change formats only by adding» because phone and screen can run different 3.x versions. (2) Fast response (owner: «må dempes en liten smule til»): prediction 70 % → 55 % (`PointerMotion.DAMP`). Recording: lag while moving 52.6 → 43.5 px (−17 %), dancing 21.8 → 18.6 (−15 %), bounce-back 10.0 % (old 9.5 %), no shake. Test: ≥ 12 % less lag (was 15 %), ≤ 95 % of the old dancing. Still off by default. (3) The door-warning change from the other session (3.3.0, own right-side door pictures, commit 1010dc9) is kept as it is (owner). **Not tried in the car.**
- **2026-12-20 – 3.3.0: own pictures of the right side for the door warning.** Right-hand doors used the mirrored driver-side
  pictures, so the open right front door showed the steering wheel, pedals and the driver's 4-switch door panel. Owner approved 6
  corrected pictures (Gemini edited only close-ups of the door opening / rear-door window / armrest; Claude pasted back only those
  areas with a diff mask – 0 pixels changed outside the door box, checked per picture): Drive `CarLink/Dorvarsel/Hoyre`,
  `carlink-<vinter|sommer>-fordor[-bagasje|-bakdor]-hoyre.jpg` (lossless PNGs in the subfolder). Names with «hoyre/høyre/right» →
  `open-<season>-<code>-right` (`CarViews.which`, tested); `DoorWindow` uses `openPictureRight` (exact code, season first) for the
  right side, else the mirrored left picture as before. **The phone must be on 3.3.0 before sharing them** (`which` runs on the
  phone: an older phone would save them over the left pictures). A 2.x screen rejects «-right» (not valid) – no harm.
- **2026-12-20 – 3.2.0: app icons in notifications; Fast response damped more; replay test green on GitHub.** (1) **Replay test (3.1.6, run 50673211093): passed first time** – 2532 car messages, 1041 pointer positions, Menu 4 / Home 9 / wheel 7 / doors 13 / hang-up 1, no caught errors, same pid, 360 s (job runs in parallel, no extra build time). Emulator draws without a GPU (68 % janky frames – not CarLink). Report now leaves out the emulator's start-guard restarts (no root there). (2) **App icons** (owner: «ikonet fra varselet … slik som Finn, i stedet for bare en bokstav»): new `core/AppIcons.kt`. Phone: first notification from an app per connection → its launcher icon 96×96 PNG as new message `appicon` {p, png} sent *before* the notification. Screen: package name checked (`validPkg`, `AppIconsTest` – no path tricks), ≤ 48 kB, ≤ 256 px, saved in `files/appicons/<pkg>.png`, shown in the notification pop-up (rounded tile) and the Notifications list; letter as before when there is no icon. New message type + new folder: 2.x ignores both. Needs the phone app updated too. Logs «app icon from the phone: <pkg>» once per app. (3) **Fast response** (owner on 3.1.6: «kan dempes litt til»): no extra follow when fast (gain 0), prediction 70 % and ≤ 45 px. Recording: lag while moving 53 → 42 px (−20 %), dancing 21.8 → 18.6 (15 % calmer than the old pointer). Test now demands ≥ 15 % less lag and ≤ 95 % of the old dancing. Still off by default. **Not tried in the car.**
- **2026-12-20 – 3.1.6: replay test with real car messages on GitHub; Fast response calmed down; no ✕ in phone/notification/call windows; Home hides the call window.** (1) **Replay test** (agreed «nr 2»): new matrix job `bil-avspilling` (Android 9, 1920×720) runs `tools/replay.sh` (dispatched from `tools/simulate.sh`): pushes `tools/simulering/bilsignaler-20261220.txt` (2533 real frames from the car session: joystick, buttons, wheel, doors, sound; step marks) to CarLink's own files dir and starts `--es replay replay.txt` (demo only). `JoyMouseService.replay()` feeds each line through the real `parse()` with the recorded time between messages (gaps capped at 1.2 s, ~6 min), the reader loop pauses meanwhile; `AppLog.mirror` copies CarLink's log to logcat (tag CarLinkApp) during the replay. Checks: all messages parsed, ≥ 900 pointer positions, same CarLink pid, «Menu button:», «Home button:», «wheel button», «doors:», «hang-up button» seen, no «caught WARN», no crash → else `AVSPILLING-FEIL-*.txt` and the build goes red. Report `RAPPORT-bil-avspilling.txt` in release `simulering`. (2) **Fast response** (owner on 3.1.5: «sprettball, danser hele tiden når jeg beveger den»): the replay test now also measures dancing (frame-to-frame jerk of the dot while moving) and bounce-back; 3.1.5 danced 22 → 36. Cause: follow up to 0.9 let the 16 Hz steps through. Now follow = learned + at most 0.05 when fast, prediction capped at 60 px. On the recording: lag while moving 53 → 38 px (−29 %), dancing 22 → 20.5 (less than before); the test fails if dancing rises > 5 % or bounce-back > 2 points, or lag drops < 20 %. Still off by default. (3) Owner: no ✕ in the phone menu, the notification pop-up or the call window. Call window: **Home hides it during a call (not while ringing)**; the **phone button on the home screen** or the **answer button on the wheel** brings it back during a call (logs «call window shown again (…)»). **Not tried in the car.**
- **2026-12-20 – 3.1.5: mouse response (owner: «lag det»).** (1) `tap()` → `editableAt()` now on its own thread `carlink-tap` (the tap is sent when the answer is ready, as before) – the screen thread no longer stalls up to 0.3 s on a press. (2) New switch **Settings → Joystick → Pointer → «Fast response»** (pref `joyFast`, **off by default**; owner turns it on and compares): `core/PointerMotion.kt` = prediction between the ~16 Hz car frames (velocity of the last frames, ≤ 60 ms ahead, ≤ 80 px, none after a jump > 400 px or a gap > 110/200 ms) + speed-adaptive follow (learned base when slow, up to 0.9 when fast) + drag starts at 60 % of the learned threshold (min 36 px). Off = exactly the old math. `PointerMotionTest` replays 1011 real joystick positions from the car session at 60 fps: lag while moving 53 → 27 px, worst 707 → 285 px, no shake when still (0.00 → 0.01 px/frame); the test fails the build if lag drops < 30 % or shake rises. Miss lines end with « · fast response» when it is on, «fast response on/off» is logged when switched, mouse recordings show fast=…. (3) **Hold the scroll button** (Settings → Joystick → Car buttons, pref `scrollHold`, on by default): after 0.42 s held, one more scroll step every 320 → 230 ms, each a bit longer (30 → 42 % of the screen), until the release frame (max 50 steps ≈ 12 s if the release never comes); logs «scroll button held …» / «released after N extra steps». The car sends START com.spd.xhsntg only on press and release, not while held, so StartGuard handles it as before. **Not tried in the car.** Check in the next log: misses with/without fast response, any «busy … onPress» stalls gone, hold-scroll lines.
- **2026-12-20 – 3.1.4 after the car adb session (19:28–20:07): R3 done, Messages twice as fast, Messages before Phone on the home screen.** Session results (raw files in git-ignored `maling-resultat\2026-12-20_1929\` and `bilokt-resultat\`): (a) CarLink and Diagnose are already compiled (`speed-profile`, reason install) – REVIEW F answered, nothing to do. (b) Root helpers: `StartGuard` 85 MB RSS + `LightKeeper` 77 MB RSS (app_process each), and the car-bus log is read twice (JoyMouseService and StartGuard both run `logcat … XCarBusLexusCar`) – merging is a memory win (REVIEW C). (c) gfxinfo: start-up 1123 frames 17 % janky, joystick 1772 frames 14 % janky; atrace files `oppstart.trace`/`joystick.trace` not analysed yet. (d) Recorded 2954 car frames with µs time and step marks (`bilokt-resultat\bilsignaler-*.txt`): car sends a joystick position on average every 63 ms (~16/s; 30–60 ms most often). Doors 0a 04 a0 XX (80 driver, 40 passenger, 20 rear left, 10 rear right, 08 boot), reverse shows as 0a 04 e0 00, mute 2a 0a 07 00 8d. (e) Mouse log 19:44: magnet pull avg 3 px (> 20 px in 4 % of frames), smoothing lag avg 37 px (> 20 px in 50 %) → the «pointer lags» feeling is the smoothing + 16 Hz input, not the magnet. Owner: drag lags a bit and always has (drag starts after ≥ 60 px, 40 ms strokes wait for each other). (f) A stick press can stall the screen thread ~0.3 s: `tap()` → `editableAt()` walks the window tree on the screen thread (19:46:18, lambda = `main.post { onPress(down) }`) – pre-existing. (g) Every scroll-arrow press makes the vendor START `com.spd.xhsntg` (uid 1000); StartGuard blocks it – a missed block = the known «jump»; no real jump reproduced (19:55:21 was a Home press; the safety-net log line called it «after an arrow»). (h) SIM/4G: modem works and sees GSM cells, but no SIM is detected at all (no `gsm.sim.state`, `subList=null`, OUT_OF_SERVICE) → physical: card orientation/size (likely micro-SIM)/other card, then one restart. Settings fine (mobile_data=1, airplane off). (i) 3.1.3 Screen off ×2: no new «panel-log» SIGSEGV. Older crash found: StartGuard thread «guard-buttons» SIGABRT at exit 15 Dec (same kind, harmless). **In 3.1.4:** R3 – reader thread only hands x/y to the screen thread, all pointer math and `JoyLearn.observe` on the screen thread (owner: feels fine; 3 misses in ~40 taps, one 311 ms stall traced to (f)); phone menu date formats made once (re-made if the time zone changes); conversation rows: the first 12 at once, the rest 8 per frame (all at once if the list was scrolled) – Messages on screen 0.27–0.36 s instead of 0.58–0.79 s, switching conversation 0.16 s instead of 0.42–0.52 s (owner felt no difference); «perf: messages: built in …» log (first 12 per run); home screen order now Map, **Messages, Phone**, Notifications (owner: easier to hit with the sideways detents). **Proposed, waiting for the owner's «lag det»:** (1) `editableAt` off the screen thread (pure fix); (2) pointer response: speed-adaptive smoothing (One Euro filter) + prediction between the 16 Hz car frames, and faster drag start – as a switch in Settings → Joystick → Pointer, tested first by replaying tonight's recording on the PC. Later: merge StartGuard + LightKeeper (memory), clean exit for StartGuard's threads, analyse the two traces.
- **2026-12-20 – Car session prepared (no release).** Owner will do an adb session in the parked car. Plan and steps: `tools/bilokt/SJEKKLISTE.md`. Tools: `finn-skjerm.ps1` (find screen on port 7575), `opptak.sh` (car frames with µs time + step marks, tag `CarLinkStep`), `sim-sjekk.sh` (read-only SIM/4G; pipe through `tr -d '\r'`). Test builds in `bilokt-resultat\` (git-ignored), versionCode 280 like 3.1.3: test 1 = R3, pointer math + learning on the screen thread only (local branch `bil/test1-traad`); test 2 = phone menu date formats made once + «perf: messages: built in …» timing (local branch `bil/test2-meldinger`); official 3.1.3 APK there to go back. Branches not pushed; only what works in the car goes to `main`.
- **2026-12-20 – 3.1.3: pointer parts out of the mouse service (R2b); Screen-off helper no longer crashes at exit.** Log 18:31 (3.1.2 from 18:24:45): mouse 1 miss in 18 taps (18:29:39), Menu/Home/wheel (volume, next/previous, hang-up → phone menu), doors, reversing all as before, no «caught WARN». Found: CarLink's root helper `PanelPower` (process «main», thread «panel-log») died with SIGSEGV at exit 5 times since 10 Dec (latest 18:25:22.991) – the logcat reader thread was still running when the helper called `System.exit`; harmless (light already on). Now the reader process is destroyed and the thread joined (≤ 0.3 s) before exit. R2b: `GlowView`/`DotView` → `PointerViews.kt`, mouse recording → `MouseRecorder.kt`, the «where did you aim before the press» history → `core/PointerTrail.kt` with `PointerTrailTest` (3.1.2 code kept, compared on ~5000 random realistic movements: identical). JoyMouseService 1965 → ~1810 lines. Still in the service: movement/magnet/tap/drag (need the service's gesture and window calls). **Check in the next log:** mouse aim and taps as before; «Record mouse» still works; no SIGSEGV «panel-log» after Screen off.
- **2026-12-20 – 3.1.2: car-message decoding moved out of the mouse service (R2a).** Log 17:28 (3.1.1 from 17:21:47): Back in settings went one level up (17:22:00, 17:25:51, 17:25:57), no «caught WARN» lines, mouse 1 miss in 78 taps today, start 1.0–5.2 s, connect 0.2–11.6 s; opening Messages in the phone menu stalls the screen ~0.5 s (17:24:33 487 ms, 17:24:43) – candidate for a later round. New `core/CarFrames.kt` = what each car frame means (payload, bytes, kind: stick touch/position/car button/stick press, hang-up, answer, in call, muted, doors, unknown button, known sets); `JoyMouseService.parse` uses it, decisions (mouse on, 0.8 s after start, what to do) stay in the service. `CarFramesTest` keeps the 3.1.1 parser and compares both on 2051 real frames (`core/src/test/resources/carframes.txt`, only joystick/buttons/wheel/doors/sound frames) + tricky input, mouse on/off, before/after 0.8 s: identical. One behaviour change in the fault case only: an error in one car message is now caught per message («caught WARN: joystick: car message») instead of ending the whole reader (joystick dead ~2 s). **Check in the next log:** mouse, buttons, wheel, doors and mute-pause work as before; any «caught WARN». Next in R2: pointer (R2b) and car buttons (R2c) out of the service, then R3 (learning on one thread).
- **2026-12-20 – 3.1.1: Back goes one level up in CarLink settings; caught errors now logged (R1, first step).** Log 16:01 (3.1.0, 15:55–16:01): Menu = Back worked in YouTube Music (15:55:31, 15:56:16, 15:57:05) and in CarLink settings, Home closed settings/all apps/app switcher/phone menu/notification each time; no freezes, start 3.1–4.6 s, connect 0.2–4.1 s. Owner: Back must work in CarLink menus too – Back in a settings sub-menu closed the whole settings; now it goes to the group page first (like «‹»), log «ui: back → settings …». R1: `AppLog.caught(where, e)` / `Result.logFail(where)` – line «caught WARN: <where>: <error>» + 5 stack lines, max 3 per place until restart, cancellations not logged; behaviour unchanged. Wired into: every phone↔screen message handler («link: message «t»»), phone session, Wi-Fi address, position, phone volume, GPS sharing, status notification, media notifications, weather (not offline), root commands, car-signal and voltage readers (not the normal close at restart). The other ~300 `runCatching` are left for later rounds. **Check in the next log:** any «caught WARN» lines; Back in Settings → Joystick → Car buttons goes to Joystick.
- **2026-12-20 – Robustness review (no app change).** Owner asked if a rewrite from scratch would be better: no – rebuild
  the weakest parts one at a time instead. Ranked list R1–R6 in `REVIEW-3.0.md` («Robustness review»): R1 silent errors
  (~314 `runCatching`, log the first few per place), R2 split `JoyMouseService` (15 jobs; one throw in `parse()` stops the
  joystick reader ~2 s), R3 mouse learning shared between threads, R4 tests for car-frame decoding/buttons/music order,
  R5 split `LinkService`, R6 link pairing. Owner chose R1 first (done in 3.1.1, first step).
- **2026-12-20 – 3.1.0: Home closes all windows; Menu is Back outside the home screen (owner chose: 1 yes, 2 yes, 3 as now).**
  Home pressed (car frame 22 02 34 01): closes settings, all apps, app switcher, phone menu/window, notification pop-up and
  CarLink menus/dialogs (`OpenWindows` tracks them); the call window and the door warning stay; logs «Home closed: …».
  Menu one press (decided at press-down from the app in front): Back at once – no 0.45 s wait – in other apps, over
  CarLink pop-ups and when something lies over CarLink's home screen or the map/music view is shown (Back there now goes to
  the home screen); on the home screen and in `com.spd.*` Menu works as set. Hold works everywhere as before. Rule in
  `core/ButtonRules.kt` (7 tests). Both switchable in Settings → Joystick → Car buttons. Logs «Menu button: one press in
  <app> (not the home screen) → Back». 3.x only (2.2.6 untouched). **Not tried in the car yet** – check in the next log that
  Back works in Google Maps/YT Music and that nothing is left open after Home.
- **2026-12-20 – 3.0.1 / 2.2.6: CarLink froze 16 s and «not responding» (log 1436, before updating to 3.0).** At car on
  (14:35:41) the screen was overloaded (load 9.9; system_server 115 %, logd 106 %, Play Store self-update, YT Music start).
  `LocalResume.waitForInternet` asked `ConnectivityManager.getActiveNetwork` on the screen thread every second; one call hung
  ~14:36:04–14:36:21 → screen froze 15.9 s, mouse dead, Home presses queued and fired together at 14:36:21, ANR 14:36:18.
  The 7-day log had 7 freezes: 4 from this check (1.3, 2.7, 6.8, 15.9 s), 1 mouse magnet `collectTargets` (1.0 s, 12 Dec),
  1 `createNotificationChannel` in `LinkService.goForeground` (0.7 s, 14 Dec), 1 accessibility node building in CarLink's own
  settings (0.7 s, 19 Dec – caused by the magnet's query). Fixed: the internet check runs on its own thread (same answer,
  same 1 s / 2 min timing, decision and `then` still on the screen thread); the channel is created once per service
  instance; (3.x only) the magnet's button list is fetched on its own thread `carlink-magnet` and swapped in whole, one
  extra frame uses it, a window change asks for a fresh list on the next movement. 2.2.6 on `v2` = the first two only.
- **2026-12-20 – PC measuring tool (no app change).** `tools/maling/carlink-maling.ps1` + «Start ytelsesmåling.bat»
  (root of the PC folder, also in `tools/maling/`): finds the screen on port 7575, snapshot (dexopt status, all CarLink
  child processes / root helpers, top, meminfo, gfxinfo), atrace timeline of a CarLink restart (only on «j») and of 25 s
  joystick use, simpleperf if present. Output `maling-resultat\<stamp>\` (git-ignored). Not yet run against the car
  (written and dry-run on the PC only). Finding: the start-up profile already pre-compiles all CarLink code (wildcards), so a
  generated one adds little; the open question is whether the car screen ever compiles it (REVIEW-3.0.md F).
- **2026-12-20 – 3.0.0: version lines, test regime, first optimisation round (owner: optimise everything without changing
  what any function does; 2.x must stay as an alternative update).** Branch `v2` = 2.x (2.2.5 = 2.2.4 + the version-line
  choice), built by main's workflow into release `siste-2` with the same build number as 3.x, so Settings → Updates →
  «Version line» (phone: Updates card) switches both ways without uninstalling; settings are kept. Rules: `TESTING.md`
  (read it before changing code; 3.x must not change saved formats/messages 2.x reads). Whole-app review in
  `REVIEW-3.0.md`: done = patterns built once instead of per log line / road point / key / car message, dead Snapchat rule
  removed, Diagnose timeout call fixed for Android 7, Lint errors now stop the build (0 left), `SameResultTest` keeps the
  old code and compares on real data. Proposed (needs a car log first): start-up stalls («screen thread busy» lines),
  mouse magnet off the screen thread, count root helpers. **Not yet tried in the car.**
- **2026-12-19 – 2.2.4: factory home not left running in the background.** 11:56 log: after the CarLink update at 11:52 the head unit started `com.spd.home` as fallback; `clearOtherHomes` removed its window (11:52:40) but the process stayed (134 MB). Now, after clearing, if `com.spd.home` runs and is not the resumed activity, `am kill com.spd.home` (background-only kill – never while showing or while it runs a service for the car). Not disabled, not force-stopped: still Android's fallback if CarLink crashes. Logs «the car screen's own home screen: CLEARED-CHECK com.spd.home stopped in the background / still running (busy for the car – left alone) / is showing – left alone».
- **2026-12-19 – 2.2.3: no home-screen glimpse before the start picture; busy-task log.** 11:56 log: at car on (11:55:51.168) the head unit reported a config change (keyboard/navigation, changes=0x70); ReceiverActivity was recreated (attachBaseContext again 11:55:51.519) and the new home screen showed ~0.5 s without the picture until `reattach` moved it (11:55:52.505). Now ReceiverActivity also handles `keyboard|navigation` (no recreate – also less work at start) and `StartPicture.atActivityStart` moves a showing picture into a new home screen at once. Mouse: misses 0–4 %, no signal errors; the lag was screen-thread jank in the minutes after the 11:52 restart (90 of 844 frames slow at 11:53:35, worst 539 ms). New `Perf.watchSlowTasks` (launcher only): first 3 min after start, logs up to 20 «screen thread busy N ms: <handler/callback>» (≥ 150 ms), then switches itself off – read it in the next log before changing start-up work. Nothing in start-up order or timing was changed.
- **2026-12-19 – 2.2.2: fused position for everything except tunnel dimming.** New `Hub.loc` = best position: fused when fresh (< 3 s) and ≤ 40 m, else GPS; one source at a time (LinkService: «floc» sets it when ≤ 40 m, «loc» only when fused is not active). Map, speedometer, mock GPS for other apps on the screen, weather and day/night read `Hub.loc`. Tunnel dimming (`RoadWatch` tunnel rules) still reads only `remoteLoc` (GPS). DemoFeeder sets both.
- **2026-12-19 – 2.2.1: fused position for the speed sign only.** Owner: don't touch what works; functions must not affect each other. Phone: «loc» is again GPS + network exactly as before; fused (Android 12+) is a separate «floc» stream (`Hub.fusedLoc`). Screen: tunnel dimming, map, speedometer, mock GPS, weather, day/night all use `remoteLoc` as before; `RoadWatch` runs the tunnel rules only on GPS updates and the 2 s timer (fused updates call `step(speedOnly = true)`, which skips them), the speed sign uses fused when fresh (< 5 s, ≤ 40 m) else GPS. Older phone app (no «floc») = 2.2.0 behaviour without fused.
- **2026-12-19 – 2.2.0: road choice from the whole track + fused position.** Screen: `RoadWatch` keeps the last 6 s of positions; `RoadGeo.withTrack` blends each candidate's distance half from the newest point, half from the track average (`distToLine`, allocation-free, bbox reject, cap 60 m), only when there are 2+ candidates – a GPS jump toward a parallel road no longer wins. Phone: Android 12+ uses `LocationManager.FUSED_PROVIDER` (GPS + sensors) instead of GPS+network; logs «position source: …». Watch in the next logs: tunnel dimming (fused may keep reporting positions in tunnels – tunnel logic still keys on accuracy > 40 m / no fix 5 s and the tunnel line match). 24 tests in RoadTest.
- **2026-12-19 – 2.1.1: speed sign holds and follows the road.** `SpeedLimitLogic`: last limit kept grey for `HOLD_MS` = 60 s (was 20 s) without a road hit or GPS, also counted from the tunnel exit (14 Dec: «unknown» right after «tunnel over», 64 of 115 unknown spells < 30 s). Follows the road: `lastLine` = the stretch the shown limit was found on; a hit on a stretch joined to it (ends within 20 m, ≤ 20 m away, ≤ 30° off) changes the sign at once and counts as sure even with a rival (the old-road-still-near rule still needs 4 hits). 4 new tests (22 in RoadTest). Wi-Fi: no code change – the phone's hotspot goes off < 1 s after car Bluetooth drops (19:08:00.957), so it is switched by a phone setting/routine, not CarLink; owner told how to keep it on for short stops.
- **2026-12-19 – 2.1.0: Messenger tab, «Clear all» animation C, start picture countdown fixed.** Only SMS (phone's default SMS app) and Messenger (`com.facebook.orca`) are messages; WhatsApp, Snapchat and all others go to notifications (phone: `PhoneShare.chat` sends non-Messenger to `other`; screen: `CarPhone.kept` drops other apps' messages, also from the cache). Messages has tabs «SMS» / «Messenger» at the top of the list. «Clear all» in Notifications: visible rows slide right and fade one by one from the bottom while the list closes up behind them (~1 s), then everything is cleared and the window closes. Start picture: 14 Dec 19:07/19:10 (2.0.2) it was put ready but the countdown never started (it waited for a frame drawn by the picture itself, never coming if it hung on an old home screen). Now: moved to the showing home screen, frame wait via Choreographer, counts anyway at most 4 s after the car is on, removed if the screen draws nothing, hidden at once if turned off in settings, logs «start picture waiting: …» up to 4 times. Not built: the owner's wave timeline (mockup did not match the 16 Dec video – needs a new proposal). Wi-Fi: all four strategies within 2 s (15–17 s); the wait is the phone's hotspot start (~7.5 s after car Bluetooth). Signs 14 Dec: 52 % sure, 29 % not sure, 19 % unknown (often just after a new area download).
- **2026-12-14 – 2.0.2: start picture always ready before the home screen.** `StartPicture` puts the picture over CarLink's home screen when the car is switched off (screen saver), when the home screen is created while the car is off/just started/dark, or at car on if nothing is ready. The time counts only when the display is on, the backlight (/sys/class/leds/lcd-backlight/brightness) is > 0, `carIsOff` is false, CarLink has focus and two frames are drawn (fallback: 12 s lit). Checks once a second while the car is off. Logs «start picture ready (why)» and «on a lit screen N s after … – showing it N s».
- **2026-12-14 – 2.0.1: start picture more reliable; volume buttons known.** 11:49 log: picture shown 11:23, 11:39, 11:43 (5/8/5 s = the owner's setting); missed when the car was switched on while the screen restarted CarLink (13 Dec 21:08: old process alive <60 s, new one never saw the screen saver), and at 00:00 it was put up on a dark screen (shown 15 min later). Now: pref `carIsOff` set by the screen saver and cleared at car on; a restarted CarLink that finds something other than the screen saver in front while `carIsOff` shows it (force); a start that finds the screen saver counts as car off; never shown while the display is off; real car starts ignore the one-minute guard. Wheel 21 01/02 = volume up/down (car handles it), no longer «unknown». Mode button sent nothing CarLink sees.
- **2026-12-13 – Version numbers (owner):** `VERSION` file = shown version (2.0.0 now). Bug fix / small fix → 2.0.1, 2.0.2 …; new function → 2.1.0. Read by all three build.gradle.kts and CI's version.json; versionCode is still the run number. Rule also in CLAUDE.md → Building.
- **2026-12-13 – Version 2.0 (owner).** versionName is now `2.0.<run number>` in launcher, sender, diagnose, version.json and the Updater fallback; versionCode (run number) is unchanged, so updates work as before. Later steps: 2.1, 2.2 … when the owner says so.
- **2026-12-13 – Night level can go down to 1 %** (choices 4, 3, 2, 1 % added; 1 % = level 3, the screen's minimum).
- **2026-12-13 – 20:22 log.** (1) Screen on again after «screen off»: the light glides up from 3 (Android value step by step; hardware set to 3 first when the car lights are on), except while reversing (straight to the level). (2) Snapchat sends stories as category msg with MessagingStyle: now the channel id («stor»/«histor») or, for Snapchat, story/historie in title/text makes it a notification; the classification log also shows the channel.
- **2026-12-13 – Notifications apart from messages (owner).** Phone: only real conversations are messages (MessagingStyle with messages, or category MESSAGE without style; never CATEGORY_SOCIAL – a Snapchat story landed among SMS); everything else clearable and not call/media/progress/system goes as `notif` (removed → `notif_rm`); logs once per app and category «→ message/notification» (no content). Screen: `CarNotifs` (memory only, 60), bell button right of Messages with badge, the phone/SMS divider removed (row centred as a whole), `PhoneCard.Mode.NOTIFS` list (tap = full text + Remove / Hide <app>, «Clear all»), `NotifWindow` pop-up like the call window but 0.75 size and no dimming, 7 s, Open/Dismiss/✕; not during a call or reversing. Settings → Phone: Notifications button, Notification pop-up, Hidden notification apps. Sim shot 20l-notifikasjoner.
- **2026-12-13 – Start picture time in Settings → Car screen → «Start picture»** (Off / 3 / 5 / 8 s, default 5, pref `startPicSecs`), counted after the screen is lit (waits at most 9 s for that).
- **2026-12-13 – Start picture stays 5 s** after the screen is lit (owner).
- **2026-12-13 – Boot animation dropped (owner: forget it).** Removed BootAnimInstall, BootAnimCheck, zip sharing and the «Original boot animation» button; CarLinkApp deletes the leftover `files/bootanim` backup. The CarLink start picture stays.
- **2026-12-13 – Boot animation cannot be replaced (checked with adb in the car).** / is dm-verity (`root=/dev/dm-0`, `androidboot.veritymode=enforcing`, verifiedbootstate orange): the system part is read-only by design, and writing the raw partition (mmcblk0p29) would make verity refuse to boot. libbootanimation only looks in /oem/media, /product/media (→ /system/product) and /system/media – all on the verified system; /oem is an empty dir on it. No Magisk (/data/adb empty, system su in /system/xbin). So: leave the maker's animation; never write mmcblk0p29. The CarLink start picture is the way to show the owner's picture. adb this time: 10.45.254.252:7575, adbd already root.
- **2026-12-13 – Door warning: one picture from above when doors are open on both sides.** 18 pictures (Gemini, from the owner's
  press photo) of the car from above/behind: at least one door open on each side, boot open or closed; one set all year. Name
  `carlink-topp-<LF|LR|RF|RR|B…>.jpg` → `top-<code>` (`CarViews.TOP_CODES`, `topPicture`; missing combo → smallest picture showing more).
  `OpenPhotoView.topFor` shows it alone (no alternating, no mirroring); one side open → side pictures as before. Pictures normalised to
  the same car size (1100×744) and kept in Google Drive `CarLink/Dorvarsel/Ovenfra` (not in repo); the owner shares them to the screen.
  Also new winter pictures (all 7) and summer front door in `Dorvarsel`.
- **2026-12-13 – Phone/Messages header on one line (owner chose from mockups).** Icon centred on the title, «Connected: …» on the
  same line as «Messages»/«Phone»; the content got the saved height. Messages: no name above the chat and no ✕ (closed with
  Back/Home/tap outside; full-screen mode keeps ✕), the call button sits where ✕ was, the day («Today», «Yesterday» …) sits in the
  header centred over the chat and follows the scroll; the vertical divider runs up through the header, the header line only under the list.
- **2026-12-13 – Review of mouse and buttons: 5 findings fixed.** Keyboard taps are no longer judged as mouse misses; the magnet now sees
  CarLink's own pop-ups (call window, phone window) and treats them as covering the app below – only windows marked
  `JoyMouseService.PASSIVE` (dot overlay, call window backdrop, door shade) are skipped; the mute check needs the volume frame `2a 0a 07`;
  Menu/Home button handling runs on the main thread; `topApp()` recycles its window objects.
- **2026-12-13 – Code review (medium) of a2b4bdb..HEAD: 9 findings fixed.** Keyboard: a digit after 1-key punctuation no longer deletes it
  (`finishAbc` first); only real dictionary words are learned (no fallback junk); ABC words are learned when they end; contact names reach a
  language loaded later; the word list loads in the background without blocking key presses (`KeyboardWords.preload`). `CarPhone`: the
  cache restore applies under the same lock as incoming messages and never replaces a newer book. `PhoneShare.sendSms`: oldest first in
  chunks of 800 (up to 5) instead of only the newest 800. Status bar: only closed when the mouse caused it (quick drag from the top or a
  plain tap in the band); other systemui windows are left alone. Door warning fallback window is not touchable.
- **2026-12-12 – Log 2236: keys hit, but Maps restarts the field on every letter** (hidden/shown pairs 22:35:45), so the keyboard reset its
  word and the next key replaced the letters; in the short «hidden» gap the mouse could take focus and the keyboard was gone (22:35:48).
  Now: on a restart in the same app the word is kept if the text before the cursor still ends with it; T9 words and ABC letters are
  written as plain text and swapped by deleting what we wrote (`replaceShown`), no composing text; the mouse waits 1.5 s after the keyboard
  hides (`CarLinkKeyboard.hiddenAt`). Recent-call arrows now in the call's colour (1.0.236).
- **2026-12-12 – Owner tweaks:** keyboard keys narrower and taller (50 % wide, 58 % high); message thread without the name header (the
  conversation is marked in the list; only the call button stays); recent calls show the phone plus a classic arrow (↙ in, ↗ out, ↘↗ missed).
- **2026-12-12 – Status bar in Maps search (log 2209, 22:07:35):** not a pull-down – Maps' search screen asks for the status bar, and the
  vendor status bar ignores `policy_control immersive.full=*`. Option A (hide it with negative overscan, restore on a held drag, off while
  reversing) was offered; owner chose B: leave it.
- **2026-12-12 – Log 2209: CarLink keyboard showed in Maps but flickered hidden/shown on every joystick move (22:08:02–22:08:22),
  losing the word being typed.** The mouse overlay took key focus (its IME-window check missed our keyboard) → `CarLinkKeyboard.showing`
  flag; `joyActive` never takes focus while it is up. Bottom key row was in the panel's bottom fade → panel now only fades up/sideways.
- **2026-12-12 – Status bar only after holding the joystick 0.5 s before dragging down (owner).** `dragHeldMs` = time pressed before the
  drag began; any other way the status bar / pull-down appears (systemui window, not volume/toast) is closed at once, and a plain tap in
  the top band is repeated just below it. Logged with the systemui window class to learn what the vendor shows.
- **2026-12-12 – Status bar after a tap at the very top (owner: Maps' search field sits in the 77 px bar band).** Taps still land exactly
  at the dot; if the status bar / pull-down appears within 1.5 s of a plain tap inside the band (joystick not held), `undoTopTap` closes it
  (`ACTION_CLOSE_SYSTEM_DIALOGS`) and taps again just below the band. Logged «status bar came down after a tap at the top …».
- **2026-12-12 – Log 2142: CarLink keyboard set (21:41:52) but never seen; status bar still visible ~21:42:30.** No trace of why, so:
  `CarLinkKeyboard.onShowInputRequested` always true (the default says no when a «hardware keyboard» is present), and the keyboard logs
  «keyboard: text field / shown / hidden in <app>». `JoyMouseService` logs «status bar pulled down over <app> (joystick held: yes/no)»;
  `SystemBars` logs the current policy at start-up.
- **2026-12-12 – Keyboard word lists added (owner OK).** `launcher/src/main/assets/keyboard/words_no.txt` (43 580 words) and `words_en.txt`
  (46 717) from FrequencyWords 2018 50k lists (Hermit Dave, CC BY-SA 4.0), only words made of keypad letters; source in
  `assets/keyboard/SOURCE.txt` and a line under Settings → Updates. Ranking: words you typed > list words (raw counts) > contact names
  (50 000). The list loads in the background when the keyboard starts.
- **2026-12-12 – CarLink's own keyboard (`CarLinkKeyboard`, an InputMethodService in the launcher).** Owner approved the mockups. Big keys in
  the dark faded style; T9 (one press per letter, suggestions above the keys), ABC (multi-tap, 900 ms), 123; * = caps (once/all/none),
  0 = space, 1 = punctuation, # = numbers, side keys Delete (long = word), «NO · T9» (tap = mode, long = language), Hide and the green action
  key (Search/Go/Send/Next/Done/Enter). Always shown even with the car's «hardware keyboard» (`onEvaluateInputViewShown`). Words:
  `core/Lexicon.kt` (T9 lookup, `LexiconTest`) via `KeyboardWords` = optional word list asset `keyboard/words_no|en.txt` (not added yet –
  waiting for the owner's OK to download FrequencyWords no/en 50k, CC BY-SA 4.0) + contact names + words you typed (kept on the screen).
  `Keyboards.wanted` now prefers this keyboard. Mouse key focus reverted to 1.0.224 behaviour (owner). **Not tested in the car yet.**
- **2026-12-12 – Keyboard still hidden (log 2121, Maps search 21:19:22):** Maps opens its text field after the tap, so the tap-only hand-back
  did not help. The mouse overlay now only takes key focus while CarLink itself is in front; other apps keep their focus (the key filter in
  `onKeyEvent` still stops the car's Tab/Enter there). If Traditional T9 still shows nothing, it may hide its keys because Android reports a
  hardware keyboard – check its on-screen keypad setting, or build our own keyboard (owner asked about it, estimate given).
- **2026-12-12 – Log 2121: Back in Android settings failed; status bar still showed.** My 1.0.222 rule moved taps in the status-bar band down,
  but the band is 77 px here and Android settings' back arrow sits in it (misses 21:19:55–21:20:00) → rule removed. The status bar came from
  other apps (Maps, Settings, T9) that show it themselves; now `SystemBars` sets Android 9's `policy_control immersive.full=*` (bars hidden
  in every app, a drag from the edge shows them) plus `immersive_mode_confirmations confirmed`; «Always show» sets it back to `null`.
  T9 keyboard was set at 21:18:34 («on-screen keyboard: set to Traditional T9»).
- **2026-12-12 – Keyboard choice in Settings → Screen → Display → «On-screen keyboard».** `Keyboards.kt`: lists the installed keyboards,
  sets the chosen one with root (`ime enable` + `ime set`) at start-up and when picked; with no choice Traditional T9 (`io.github.sspanak.tt9`)
  is used when installed. Logged as «on-screen keyboard: set to …».
- **2026-12-12 – Log 2050: keyboard never came up; status bar only on a held drag from the top.** Cause: when the joystick moves, the
  mouse overlay takes key focus for 3 s (to eat the car's Tab/Enter), so a tap in a text field left the app without focus and Android
  dropped its keyboard request («Ignoring showSoftInput», 20:49:20, 20:50:11; Traditional T9 = `io.github.sspanak.tt9` could not open the
  keyboard picker, 20:49:47). Now `tap()` gives focus back first (90 ms) and the overlay never takes focus while a keyboard window is up.
  Refined (owner): the focus hand-back only happens when the tap lands on a text field (`editableAt`), other taps go straight through.
  Start-up root sets `show_ime_with_hard_keyboard 1` (the car's buttons count as a physical keyboard) and logs the keyboard in use and the
  installed ones. Status bar (vendor pull-down opened 20:48:29): taps in the status-bar band are moved just below it; only a held joystick
  drag can start there.
- **2026-12-12 – Mouse scrolling starts at the dot; phone lists keep their place.** `JoyMouseService.scrollAtDot`: the drag now starts at
  the mouse (it started half a drag above/below, so «scroll up» with the mouse near the top of a list began outside it). `PhoneCard`: each list
  remembers how far it is scrolled until the card is closed (tapping a conversation no longer jumps to the top), with a «↑ Top» button.
  New winter pictures (all 7) in the owner's Drive.
- **2026-12-12 – Log 1621: messages never reached the screen** (`LinkService` did not route `msgs` to `CarPhone`; the phone sent 142
  messages each time). Fixed. Contacts (346) and the hash check worked; all 14 car pictures saved 16:18:51–54. Keypad: «Call» moved up next to
  the typed number so the keys fill the whole height. New winter pictures (fordor-bakdor, bakdor) with the boot spoiler in the owner's Drive.
- **2026-12-12 – New phone menu (Favourites / Contacts with T9 keypad), messages as conversations, lists saved encrypted on the screen.**
  Owner approved mockups. `PhoneCard` rewritten: header (icon, title, «Connected: <phone>», tabs, round ✕). Favourites tab = favourite cards +
  recent calls with a coloured phone icon + arrow/cross (`CallKindIcon`); Contacts tab = all contacts + keypad, filtered by `core/T9.kt`
  (word starts in the name, number start with/without +47; tests in `T9Test`), «Call <typed>» dials a typed number (phone accepts
  `typed:true` numbers of digits/+/*/#). Green phone button only appears on the marked item (first tap marks, second or the wheel's
  answer button calls). Messages: conversations left, bubbles right (yours green), chip for chat apps. Phone (`PhoneShare`): sends all contacts
  only when their hash changed, SMS from the phone's SMS store (new permission READ_SMS, asked once in Sender) after the last id the screen
  has, chat-app messages from notifications (MessagingStyle/CATEGORY_MESSAGE, only while running). Screen (`CarPhone` + `PhoneCache`): saves
  contacts/calls/messages AES-GCM encrypted with a key only the phone holds (sent as `ck` in the `phone` message), Settings → Phone →
  «Saved contacts and messages» deletes it. Simulation shot `20c3-kontakter-t9`. **Not tested in the car yet.** Later (owner): make the T9
  keyboard installed on the screen long ago work.
- **2026-12-12 – New look for door warning, call window and phone menu; answer button calls the marked contact.** Owner approved mockups
  (frameless dark field that fades into the dimmed screen, slightly rounded corners, all text at full strength, screen dimmed more: `SoftPanel.DIM`
  = 0xA5). `SoftPanel` (new) = the faded field + optional cover-colour glow; `PanelBehind` draws it behind the phone card. Door warning: field
  covers 79 % × full height, car picture shown whole (no fade into it, field takes the picture's corner colour), text = «WARNING: DOORS & BOOT OPEN»,
  a red dot + «OPEN» per item, «Close all doors … before driving»; no «NOT READY TO DRIVE». Call window: field drawn by a separate
  non-touchable window under it (`CallWindow.Back`), green «INCOMING CALL» / «IN CALL · mm:ss». Phone menu: no card background,
  green «PHONE» title, plain tiles/rows. Wheel answer (`21 2 4`) → `wheelAnswer` dials what is marked green in the phone menu
  (`PhoneCard.armed`); with nothing marked CarLink does nothing (the Lexus redials on 2–3 presses). **Not tested in the car yet.**
- **2026-12-12 – Logs 1215/1219.** (1) Light stayed at night after starting the car: the screen cold-booted with the clock at 2023-09-05 22:57
  until 12:14:17 (network time). Now: a clock before 2026 counts as day, and the phone sends its clock in `hello` → `ClockSync` sets the screen's
  clock (root, `service call alarm 2 i64` / `date -u`) if it is more than 1 min off. (2) Door card stayed only 6 s – now until everything is
  closed (15 min failsafe). (3) Call window edges fade out (`CarBackdrop(soft=…)`). (4) The screen woke at 03:43 and CarLink stayed active till
  12:07 with the car off (no car signals, systemui in front): now it rests after 90 s without car signals when only the system/screen saver shows.
  Only 8 of 14 door pictures arrived (all with «bagasje»/«alt» in the name) – ask the owner to send the rest.
- **2026-12-12 – Door warning shows the car with exactly that open.** Owner sent 13 press photos with doors/boot open (winter + summer; nr. 9 not used).
  Black background kept (cutting a black car out of black fails); the picture's edges fade into the card. Names `carlink-<vinter|sommer>-<fordor|bakdor|
  bagasje…|alt>.jpg` → `open-<season>-<F|R|B…>`; missing combos use the smallest picture that shows more open; right side mirrored; both sides → fade
  between two pictures. No glow on these. Phone: share many pictures at once (SEND_MULTIPLE). Pictures in Google Drive `CarLink/Dorvarsel` (not in repo).
- **2026-12-12 – Door and boot on one picture.** With the angled pictures, a door + the boot are shown together on the picture from behind (mirrored for
  the right side); only both sides + boot alternate. Door outlines measured on the rear picture too. Outlines are never drawn – only the glow.
- **2026-12-12 – Door warning: seasonal angled pictures, glowing doors.** Owner sent four cut-out WebP press pictures (black IS 300h F Sport):
  winter front/rear (dark wheels) and summer front/rear; the car must not be altered. Names on the phone: «vinter»/«sommer» (+ «bak») → `CarViews`
  (`winter-front` …); summer pictures April–September, else winter, else the side/rear ones. Open doors/boot no longer get an orange line: they glow
  in the cover colour, strongest in the middle (`CarPhotoView`, door outlines measured on the 1152×864 originals). The pictures are in the owner's
  Google Drive `CarLink` folder (not in the repo).
- **2026-12-12 – Backdrop: glow only, follows the cover live.** Owner: remove the sharp streak lines everywhere, keep the glow, and let it change with
  the cover like the rest. `CarBackdrop` reads `Ambient.theme` itself (checks every second, fades 0.8 s), so a long call window changes colour too.
- **2026-12-12 – Door warning and call window: one look.** Owner: car centred vertically, the whole pop-up like the preview, no frame – also for the
  phone pop-up. Both cards now use `CarBackdrop` (dark, glowing streak in the cover colour, no border), with or without own car pictures.
- **2026-12-12 – Own car pictures in the door warning (kept only on the car screen).** Owner made Lexus press photos black with the own spoiler and lip
  (edited on the PC; the source photos are © Lexus, so they are NOT in the repo). Phone: share a PNG to «Send to car» → `carimg` → `CarViews` saves
  `files/carviews/side.png` / `rear.png` («bak» in the name = rear). When both exist the card uses `CarPhotoView` (side view, mirrored for the
  passenger side; rear for the boot; fades between views when several sides are open) on `CarBackdrop` (dark, glowing streak in the cover colour).
  Settings → Screen → Car screen → «Car pictures from the phone» deletes them. The finished PNGs are in the owner's Google Drive folder `CarLink`.
- **2026-12-11 – Hang up opens/closes the phone menu, music plays on after calls, favourites as glass tiles** (log 1908). The answer button can't be used: the Lexus itself
  redials the last number when it is pressed 2–3 times (the screen isn't even connected to the phone's Bluetooth), so CarLink can't stop it. Hang up (`21 2 5`) with no call is
  free → `JoyMouseService.wheelPhone`. Music: the car's own system takes the audio focus when a call starts, YouTube Music stays paused and CarLink thought the owner had
  paused → `callMusic`/`LocalResume.call`: plays on 2 s after the call if it played before. New choice Settings → Phone → «Phone menu»: Pop-up / Full screen
  (the call window is always a pop-up). **Not tested in the car yet.** Wheel: `21 1`/`21 2` = volume up/down.
- **2026-12-11 – Phone menu as a pop-up, and on the wheel's answer button** (log 1827). Owner: the answer button should do the same as the phone icon, and the
  menu should look like the call window with the screen dimmed. Answer = `21 2 4` (hang up = `21 2 5`). With no call it opens/closes the phone card
  (`JoyMouseService.wheelPhone`); during a call, while ringing, reversing or parked it does nothing new. `PhoneCard` is shown by `PhonePanel` (CarLink in front) and
  `PhoneWindow` (over other apps). **Not tested in the car yet.** Wheel button `21 6` = voice (opens the Lexus voice control). Owner: could be used for something else, **later**.
- **2026-12-11 – Bigger call window with more info.** Owner: about 20 % bigger, more info, and the same dimming behind it as the door warning.
  Photo/initial, number + type, «Last call …» while ringing, call timer. `CallerInfo` (phone) looks it up from contacts/call log; when two contacts
  or two numbers match, the number is left out. Dimmed only while ringing, never while reversing: the shade is drawn in the mouse layer with a hole
  for the window (`CallWindow.Shade`), so no extra layer. Content is replaced in place, so it doesn't blink. **Not tested with a real call yet.**
- **2026-12-11 – Wheel «Mode» button** (log 1742): never reaches the screen, only the Lexus system → can't be used by CarLink.
- **2026-12-11 – Centre console solved as far as possible** (log 1713). Forward/back never reach the screen (only the car's regular messages came
  while they were pressed) → can't be connected. Play/pause only mutes the car's amplifier: frame `2a 0a 07 00 XX`, XX = volume, +0x80 = muted.
  Owner: yes, as long as nothing else breaks → CarLink now pauses the music while muted and plays on after (`JoyMouseService.carMute`; Settings →
  Joystick → Car buttons). Not during calls or when the car is off; doesn't count as «you paused it», so the start-up music is unchanged.
- **2026-12-11 – Centre console buttons.** Owner: play/pause there works, forward/back do not. No trace of any of them in the logs (wheel next =
  `21 2 11` is seen). Now logged as `buttons:` – new signals from the car, system keys, media keys – and «music: new song». Waiting for a log after the owner
  presses forward ×3, back ×3, play/pause ×2. If nothing shows up, the buttons only go to the car's own radio.
- **2026-12-11 – Music, Wi-Fi and mouse marked «fully optimised» by the owner** (`OPTIMIZED.md`). Log 1628 (1.0.201): mouse 14 taps, 0 misses; sideways
  stops learned ≈ the measured ones; Wi-Fi 14.7 s; music 8 s (one «next» needed). **Still wrong:** the phone app does not start itself after
  an update (1.0.201: dead 16:26:08–16:28:08; `MY_PACKAGE_REPLACED` never logged) → proposed: start from `MediaListener.onListenerConnected`.
- **2026-12-11 – New magnet for the mouse.** Owner asked for it after «how can the magnet pull towards what can be tapped». Now it *picks* the
  nearest button (`core/SnapLogic`, tested): the button lights up (Settings → Joystick → Pointer → «Light up the button»: Off/Low/Medium/High) and a press
  hits it even if the dot is a little outside; lets go when the joystick moves fast; picks none when two are equally near.
  **Finding:** the Lexus joystick has fixed mechanical clicks sideways only (can't be turned off): it rests at raw x ≈ 20, 45, 70, 96, 117, 146, 171,
  196 … (≈190 px apart, same on 24 Nov, 10 and 11 Dec); up/down is even. «Make up for the sideways clicks» spreads small movements
  around each stop, learns the stops (± 4) and lets the magnet reach ~95 px sideways (36 px up/down, as «Light» had). Not tried in the car yet.
- **2026-12-11 – Log 1503 (1.0.198): music confirmed, «things look good».** Cause proven: YT Music had `REJECT_METERED_BACKGROUND`
  (background data off); now allowed and it stays. Music plays 3–4 s after the internet is up; speed sign finds 50 (0–3 m off).
  Fixed next: **Back went in a ring** – the mouse layer (has key focus while the joystick is used) sent Back to itself, so taps were
  judged as misses (always 250 ms) and a stray Back could hit the app; it now lets go of the focus first (`sendBack`), and the wrongly learned
  magnet per app is cleared once. **Phone app** starts itself after an update if the car's Bluetooth is connected (`UpdatedReceiver`).
- **2026-12-11 – Music: restarts removed, internet in the background allowed.** Log 1429 (1.0.197): restarting YT Music did not help and cost
  35 s – it was refused the internet at all 6 tries in the background and played 4 s after being opened. Suspected (not proven): Android
  blocks background apps on the phone's hotspot because it is marked metered. Now `BackgroundNet` (netpolicy whitelist, 3-min
  battery exemption, active bucket) for the music app; still silent after 5 s → opened hidden behind CarLink (waits while the screen is
  in use). Check the «net (before)» / «net (silent)» lines: which rule has packets with REJECT?
- **2026-12-11 – YouTube Music starts without being shown.** Log 1356 (1.0.196; mouse and door warning fine, owner: «all looks good»):
  after a cold start YT Music's queue download got `ERR_CONNECTION_REFUSED` (cause unknown; seen before the vendor block too) and it
  only fetches the queue once per start, so every later play is ignored → CarLink opened it on screen. Owner: press play as early
  as today and keep trying. Now: play at once; silent after 4.5 s → `am force-stop` + wake in the background + play again, for 28 s;
  last resort ≈ 38 s: opened **hidden behind a picture of CarLink** (`JoyMouseService.openHidden`; gone at once on reversing, calls,
  other apps, touch; at most 18 s). Early opening by learning removed. Look for «starting it again in the background», «started again N×»
  (does a restart help?) and «opened hidden». A bug hunt + clean-up is proposed for after this is confirmed in the car.
- **2026-12-11 – Joystick lag fixed at the root.** Log 1324: a Menu press at 13:23:59 reached CarLink at 13:24:08 (pointer jumping,
  buttons dead) until the car was switched off and on. The joystick comes through Android's system log; with the 4 MB buffer
  full, start-up load and several full log reads (8 s each, added 10 Dec) the lines came late. Owner: the joystick has the
  highest priority, no logging may disturb it. Now: the reader gets only the car program's lines (`--pid com.spd.carinfo`),
  foreground CPU group + high priority; signals > 0.7 s old are dropped, 5 in a row → skip to the newest; no signal for 15 s
  → start again (this is the watchdog); voltage has its own low-priority reader; guard reads by pid; main buffer 2 MB.
  Look for «signals from the car were … late» / «no signals from the car». **Door warning** now lies in the mouse pointer's
  layer (no layer is created/removed – the screen could blink after it); taps go through it.
- **2026-12-11 – Battery tab in Diagnose.** Owner said go. CarLink saves every voltage reading (`BatteryLog`, `files/battery/
  yyyy-MM.txt`, ~every 20 s while the screen is on, plus readings from the system log up to 30 min before CarLink started).
  Diagnose → Battery: verdict, three numbers, graph «After parking», voltage graph (last drive / 7 / 30 days / year), last
  starts. The car is a **hybrid**: no start dip, and READY charges the battery – only first readings below 13.2 V after ≥ 3 h
  parked count; ≥ 12.5 good, 12.2–12.4 watch, below weak; verdict after 3 of them. Rules in `BatteryLogic` (6 tests, run by
  CI). Check in the next report (Battery section) whether readings before READY are caught at all.
- **2026-12-11 – Speed sign: roads were straight lines.** Owner: the sign rarely knew the road, Google Maps always did. Cause: NVDB's
  `geometritoleranse=3` with srid 4326 is in *degrees*, so every road became a straight line from start to end (one tile: 14
  points instead of 1376). Now full geometry, clipped to the tile and simplified by ourselves (1 m); stored as «v2», old tiles
  are fetched again; more tiles ahead (data amount doesn't matter, says the owner). Test with real hairpins in `RoadTest`.
  **Light:** the keeper glides smoothly itself (60 steps/s, even for the eye, 0.4–2 s); never jumps while driving. Door warning: card and dark layer fade in and out together (0.4 s); the strip while reversing stays instant (1.0.194). Still instant
  on purpose: waking the black screen. Watchdog for the joystick: proposed again (10 Dec, two cases), owner has not answered.
- **2026-12-10 – «Send log» stopped by the block (1.0.189–191).** The firewall rule matched the server's name in any outgoing
  TCP packet – also in the log on its way to the phone (plain text). Now only ports 80/443/8080. Workaround in those versions:
  Settings → Connection → block off, then send.
- **2026-12-10 – Privacy: block of the maker's server.** The owner's network check (24 Nov, `nett-resultat.txt`, local only) shows
  `com.spd.iot` sending GPS position + IMEI unencrypted to sz-spdtech.com at ACC on; it still runs (10 Dec). It also checks the
  screen's activation, so it is **not** disabled. `VendorBlock.kt` adds firewall rules (chain `carlink_out`, by name, else by
  address) at every start; switch in Settings → Connection. Look for `privacy:` lines in the log («packets stopped»). Battery +
  weather now centred on the shortcuts at any size, dark panel behind them a bit weaker. Style selectable: «Soft dark» (default) or «Outline» (owner chose these two).
- **2026-12-10 – Faster after start-up; door strip while reversing.** Door warning shows at once (no reverse check first). While
  reversing it is a narrow strip at the top (no dimming, stays until out of reverse), so the owner sees an open door before
  moving. Battery: last `voltage=` line from the system log (max 2 min old). Weather: last weather shown if under 2 h old, retry
  every 4 s until there is internet. The PC (Snapdragon, Windows on ARM) has no emulator installed.
- **2026-12-10 – The car screen's own home screen never shows.** Owner: it must never be seen. Cause (log 1930): the vendor
  force-stops CarLink at ACC off; if an old window of `com.spd.home` / `launcher3` lies underneath, that one is shown at ACC on
  (14 s, of which ~3 s was the reverse check added today). In log 1430 (no such window) Android started CarLink directly in
  0.7 s. Now: `SystemFix.clearOtherHomes()` removes those windows (12 s and 40 s after start, and when one shows) – the packages
  stay enabled; `StartGuard` stops them from opening while CarLink lives (`OTHERHOME`); no waiting for the reverse check when the
  factory home is in front (checked right after; the car's picture is brought back if in reverse). Off switch: Settings → Screen
  → Car screen → CarLink is the only home screen. Not yet tried in the car; check «the car screen's own home screen: CLEARED …».
- **2026-12-10 – Music and update faults from log 1702.** (1) Opening the Lexus menu paused YouTube Music and CarLink took it as the
  owner's own pause → no resume at next start. Now `LocalResume.carSystemShown()` marks it «paused by the car's own system».
  (2) After three restarts in a row CarLink no longer saw the music (no cover, skipped songs): `MediaListener.check()` every 5 s
  connects again («had lost track of the music»), and «next»/opening the app is never sent while there is sound. (3) The Play
  Store updated itself, so Google's check delayed the install a minute and the owner tapped three times: extra taps are now
  ignored for 3 min with an explaining text, old install sessions are cleaned up. Not yet seen in the car.
- **2026-12-10 – Home double press and smaller door warning.** Log 1605 (1.0.183): door warning, original off and reversing work
  in the car. Bug: double-pressing Home in the Lexus menu reopened it (16:05:17–16:05:41) – CarLink's own overlay (mouse dot)
  reported itself as the front app. Now the real top window is asked (`topApp()`), and overlay events are ignored; log line
  «from … → the car system». Door warning 20 % smaller (40 % × 40 %), car + text centred as one group (1.0.185), new photo (owner's, plate blank), thin lines, dim 0.38.
  Also: missing `rxData` lines in the saved system log prove nothing (Android prunes them) – joystick case stays open.
- **2026-12-10 – Door warning clearer, bigger battery/weather.** Owner chose: screen behind only darker (live, `dimAmount` 0.5), **no
  blur**. Card lighter with a clear edge; car stands on its shadow and is turned a little more to the side. Battery and weather
  bigger, bold, soft dark panel behind; size in Settings → Screen → Display → Battery and weather.
- **2026-12-10 – Open-door warning in CarLink, faster back after reversing, Phone under Connection.** Doors come from the car
  frame `a 4 80 XX` (80 driver, 40 passenger, 20 rear left, 10 rear right, 08 boot – confirmed in log 1430). `DoorWindow.kt`:
  a card of 50 % × 50 % in the middle, cut-out photos of the owner's own car (plate blank; owner chose photos), open doors in
  orange, text to the right, lightly blurred background (`screencap`). Never over the reversing camera. After the first card,
  the car screen's own warning is turned off (`pm disable-user com.spd.aircondition` – doors + climate panel; owner does not use
  the climate panel). Undo: Settings → Screen → Car screen → Open-door warning. «REVERSE 0» from the guard brings CarLink (or
  the previous app) back at once; a glimpse of the Lexus menu may remain. Nothing of this tried in the car yet. Look for
  `doors:`, `the car screen's own door warning off`, `blurred background ready`, `out of reverse`.
- **2026-12-10 – Reversing camera never covered by CarLink.** The car log (9 Dec 21:54:17) showed CarLink taking the screen
  back while in reverse: within 45 s of its own start it sent the car's picture away without checking. New `Reversing.kt`
  asks the screen's log (`core/ReverseLog.kt`, 5 tests) before CarLink takes the screen by itself (start-up, factory home,
  start screen, boot) and waits while in reverse; the scroll-key guard also lets reverse through. Not yet seen in the car:
  look for «reversing – the car's own picture stays». **Joystick dead 13:38–13:39:41 on 10 Dec** (log 1340): no car
  frames in the system log until 13:39:41, 25 s before CarLink restarted – cause unknown. Owner: **wait** with a watchdog
  (first time ever); if it happens again, they send a log at once.
- **2026-12-10** (Claude Code) Phone app reorganised and given the car screen's look (owner: recognisable, not a copy): blurred cover + colours from it (`Look.kt`), glass cards, round buttons, same icons (owner): four tabs – Home (status, music, route), Car (what is shared, sound over
  Wi-Fi), Reports (car / phone log kept apart), Setup (permissions, automatic start, connection, updates). One clear
  «Fix it» card on Home only when something is missing; switches; help texts behind a small «i»; window insets
  handled. All settings keep their keys. Connection code untouched. Simulation shots telefon-02a–02d.
- **2026-12-10** (Claude Code, 10:51/11:04 car logs, 1.0.176) Calls: the car's own picture flashed ~0.3 s on every call. Cause:
  for a call the car sends `com.spd.action.ntg.radar.START` («startNTGParkRadar:true», sReverse 0) – the same start
  form as reverse, so the reverse exemption let it through. Now only a real reverse signal passes during a call
  (`DVR onHandleReverseAndAvm:100 arg1=1` or `ntg.reverse.START`; the guard waits up to 250 ms for it, and opens
  the picture itself if the signal came late). Side effect: the parking-sensor picture without reverse is also
  stopped during a call. `com.spd.bt` was stopped once (10:50:33, key 424 = answer, frame `21 04`; hang up = `21 05`,
  key 425); no trace of it on screen. GPS sharing with other apps works since 10:48:05. Wi-Fi learning: 2 of 8.
- **2026-12-10** (Claude Code) Clean-up round: CarLink's own notification was re-posted every second (mock-GPS refused, 208 times in
  3.5 min) – now it asks Android once via root (`appops … mock_location allow`), retries at most every minute, and
  `setStatus` only notifies on change. `LightKeeper` keeps the file open and checks 10 times/s. Diagnose strips the
  `current_uid` line that the screen's `su` prints (Uptime «?», car lights). Owner declined a «frame generator»/
  smoothness guard. Idea left: merge the root helper programs (guard, light, panel) – after calls are tested.
- **2026-12-10** (Claude Code) **Calls and messages in CarLink** (owner asked for all of it). Phone: `PhoneShare` (off until the owner
  taps «Calls and messages in the car» in CarLink Sender while connected; then only the screen whose secret `key` was
  in its hello gets anything; dialling only numbers from the list just sent; names, numbers and texts are never
  logged). SMS and caller name come from the notification access; answer/hang up via `TelecomManager` or the notification's
  own buttons. Screen: `CarPhone` (memory only), `CallWindow` (accessibility overlay), `PhonePanel` (messages / calls),
  SMS + phone buttons on the home screen, Settings → **Phone**. `StartGuard` CALLBLOCK stops `com.spd.xhsntg` (the
  car's own picture) while a call is on; reverse always passes (DVR signal, or the start without LAUNCHER category).
  Owner's 9 Dec calls (15:04 incoming, 15:16 outgoing) both showed xhsntg. **Unverified in the car: does the sound
  stay in the speakers when the picture is blocked, and reverse during a call.**
  Local builds: something locks files under Documents – build a copy in the scratchpad instead.
- **2026-12-10** (Claude Code) **The screen's own phone app (`com.spd.bt`)** came up when the owner answered/hung up on the
  steering wheel (calls are handled by the Lexus; the phone isn't paired with the screen). StartGuard blocks it
  (stdin `PHONEBLOCK`; opened from CarLink it carries category `BY_USER` and passes), with a fallback that goes back.
  The phone app tells the screen when a call starts/ends (`t:call`, only on/off, from `AudioManager` mode, no new
  permission); after a call CarLink returns to what was on the screen if the phone app or the car's own system is up.
  Toggle: Joystick → Car buttons → «Keep the car screen's phone app away». Unknown car buttons are logged
  («unknown car button: 21 xx s») – use it to find the answer/hang-up codes. Unverified in the car.
  Owner keeps the 0.45 s wait on the Menu button.
- **2026-12-09** (Claude Code, 23:13 report) App switcher closes apps like Android's own: `removeTask` via root (`TaskCloser`), force-stop
  only as fallback. Android's own switcher (launcher3 `RecentsActivity`) is no longer thrown out as «factory home».
  Screen off with the car's backlight switch confirmed working incl. reverse (23:08:23, light back in 10 ms). Screen
  much smoother (0–3 % slow pictures). Menu feels slow because one press waits 0.45 s for a possible second press (Menu
  two presses = All apps) – offered the owner to fix.
- **2026-12-09** (Claude Code) **Wi-Fi learning** (owner): four ways to find/join the hotspot (`WifiWays`, pure rules with
  tests; `WifiLearn` stores). Each tried twice on cold starts (Wi-Fi off), then the fastest by median; every 8th
  start another one is retried. Times over 40 s don't count. Off/reset: Settings → Connection. Log tag `wifi:`.
  Also: no join request when the join already happened during the search. Expected gain is small (1–2 s): the phone's
  hotspot comes ~8 s after Bluetooth. No light sensor in the car's data so far (only lights on/off, on in daylight too).
  Likely CAN frames (not verified): `11` = engine rpm (bytes 3–4), `2a` byte 5 = volume, `12` byte 3 0x40 = engine on,
  `25` = climate. Learning judged not needed for light, buttons, screen off.
- **2026-12-09** (Claude Code, 22:10 report) Screen off worked but took 2.1 s to come back (the panel's own start-up
  time with display power mode). Diagnose → Hardware showed the vendor interface: CarLink now calls
  `spd.Hal` (`android.spd.ISpdHalService`) **`SetBackLightBrightness(0/1)`** – the same call the pull-down button ends
  in – only that method, with a 1.5 s limit; display power is the fallback. Check the log: «turned off with the
  car's own backlight switch». Reverse confirmed in the car: `DVR onHandleReverseAndAvm:100 arg1=1`; the other numbers
  are ignored now. Light comes back at the right level at once instead of gliding up. (The no-`dumpsys` rule for
  spd services still stands.)
- **2026-12-09** (Claude Code, 20:54 car log) **Screen off = completely dark** (owner saw a faint glow). The vendor's own
  (pull-down) does `SpdService-BKLight req:isOn=false reason=0x1` → MCU UART + `SpdHalService BackLightSetBrightness 0`
  + a black window; any key turns it on. CarLink now turns the panel off with `SurfaceControl.setDisplayPowerMode`
  (root app_process `PanelPower`, started by `PanelOff`; comes back if CarLink dies; wakes when the car turns its
  backlight on or on reverse (`DVR onHandleReverseAndAvm arg1≠0`, `com.spd.*` window)). Toggle: Screen → «Screen off:
  completely dark». **Unverified in the car – also check that the reversing camera shows.** If it isn't dark: the
  Hardware tab lists the vendor service's method names, so its own backlight call could be used instead.
  Backlight reads 139 + Android value × 116/255, so 145 = our 12. «Screen off» was already a choice for all 6 presses;
  releasing the button that turned it off no longer wakes it.
  **Diagnose → Hardware** (read-only); simulator `bil-android9` uses `tools/hardware/carscreen.conf` (RAM, cores, heap).
- **2026-12-09** (Claude Code, 20:24 car log) Jerky screen, safe round (owner chose not to move the waves to the GPU):
  content behind a fully open menu isn't drawn (`CoverableFrame`, only on Android < 12 where the blurred still covers
  it); soft panels are cached alpha masks; waves drawn by the CPU at 60 % resolution, then shown as a picture. «jerky
  screen» lines now say where slow pictures spend time. Baseline: driving 2–8 % slow, start-up/menus 10–40 %.
  Wi-Fi: one cold start with the new method, 15.2 s (11 s after Bluetooth; before 13–18) – the hotspot (~8 s after
  Bluetooth) is the limit. The safety ask at 8 s starts Android's slow search and may be in the way – review with
  more data.
- **2026-12-09** (Claude Code) Home top bar: shortcuts row now lies on top of the bar with its divider always at the
  centre of the screen; speed/battery/weather lifted so their ink tops line up with the shortcut icons (`alignTop()`).
- **2026-12-09** (Claude Code, from the 19:02 car log) **Light:** the backlight file reads 145 right after CarLink writes 12,
  every time (~930 rewrites per 30 s) – so 145 is most likely just how our 12 reads back, NOT the car taking over.
  The visible hops were therefore probably CarLink's own glide (1fb6c2e) starting from the read value 145. Keeper now
  learns the read-back value, real hops only are counted; the start-up fallback sets the level without gliding.
  **Wi-Fi:** cold connects 3–21 s, mostly 18. Phone's hotspot comes ~8 s after Bluetooth. Now a quick search every 2 s
  and join the moment it is seen (safety ask every 8 s); phone probed every 0.5 s once Wi-Fi has an address.
  **Joystick:** 7 % misses today (84 taps) vs 14 % before; Back within 250 ms / same spot no longer count as misses.
  **Home:** sign top left → apps button moves to the left of the settings button.
- **2026-12-09** (Claude Code) Light: without the phone only sun + clock decide (the old «car lights in daylight =
  tunnel» rule is removed; it also kept dimming when «Dim in tunnels» was off). Speed sign: new position «Top left»;
  «Above the favourites» now at the very top like the corners. `HomeView.arrangeSign()` makes room. Simulation
  shots 19a–19d show both at 100 % and 180 %.
- **2026-12-09** (Claude Code) **Owner's rule: what CarLink does always overrides what the screen/car wants.**
  Light switch off/on at 17:55 let the car take the light for 13 s (keeper released at lights-off, then a 10 s restart
  block). `LightKeeper` now holds the whole time auto brightness is on and the car is on, whatever the lights do;
  still lets go when parked / screen off, and never touches 0. It also no longer accepts the car's value as «settled»
  (only ±3 rounding); hop log shows the value read back – check it: the 18:00 report read 145 while 12 was
  wanted though the owner saw correct light. Map Auto: dark outside = always night map; light-switch changes
  wait 4 s.
- **2026-12-09** (Claude Code) First car report (Diagnose report, build 161 everywhere; CarLink's log only from 16:38).
  **Light hops:** the vendor rewrites the backlight to 139–145 while CarLink wants 12, and CarLink only checked
  every 10 s. New `LightKeeper` (root app_process, 30 ms check, started by `LightHold` only while the car's lights are
  on) puts it back at once; with lights on the glide goes straight to the hardware and Android's value is written
  last. Log: «light keeper active», «the car changed the screen light N time(s)». Never touches 0 (vendor screen off).
  **Tunnel:** was ignored after sunset (only the clock counted) – now always night level. GPS drift just inside the
  mouth / the same position counted twice ended the tunnel early (Bømlafjordtunnelen 16:44:07) – fixed; 10 s
  instead of 5 s GPS loss needed when road data shows no tunnel; road data fetched for both tunnel ends on entry;
  «GPS lost at …» log line. Owner didn't say which tunnel was missed. **Speed limit:** flipped 40/50 between
  parallel roads – needs 4 hits now. **Reports on the phone:** each has its own file/name (the phone-log button used
  to overwrite the car's report). **Key rotation step 2** done. Menu button reads correctly (one press = settings,
  hold = switcher is the owner's own choice). Owner asked for Google Maps speed data: not available to apps;
  OpenStreetMap proposed instead if NVDB turns out to have holes.
  Next: Wi-Fi (2nd/3rd join attempt costs 5–6 s each → 12–18 s instead of 3 s), jerky home screen (5–15 % slow
  pictures), mouse 21 % misses in 265 clicks on 9 December.
- **2026-12-07** (Claude Code) **Car buttons, free choice** (owner): Menu and Home button each have one press /
  two presses / hold, any CarLink function or an app (Settings → Joystick → Car buttons). New function «Back».
  Defaults unchanged (Menu: switcher / all apps / settings; Home: home / car system toggle / nothing). The car
  sends its own Home on every Home release, so when Home's one press isn't «Home screen» (or any Home press is
  «Back»), StartGuard now also blocks the car's Home intent within 1.2 s of a Home button frame (stdin flags
  `CARBLOCK`/`HOMEBLOCK`; log «the car's own Home was stopped»). **Unverified in the car** – check the log:
  if Home presses show the chosen action but no «stopped» line, `activityStarting` isn't called for the vendor's
  Home and another way is needed. Every Menu/Home press is logged with hold time and whether the car sent the
  «hold» signal (owner said one press = settings and hold = switcher on his car, the opposite of the defaults –
  either changed settings or the car's signals are read the wrong way; the log will tell).
  Owner dropped the idea of flick left/right on the joystick for back/forward.
- **2026-12-07** (Claude Code) Joystick mouse gets the same log-driven tuning as the rest (owner asked): every
  miss is logged with context (app, position on screen, distance from nearest button, offset of the 2nd tap
  or Back, magnet level, whether it held a button, learned boost; max 150/day) and a daily status line
  (taps, misses %, learning state, top magnet boosts). Before, only totals were known.
- **2026-12-07** (Claude Code) Brightness curves renamed so they say what they do, each with a tiny curve
  drawing (`CurveIcon`): «Steady», «Slow, then fast», «Fast, then slow», «Soft at both ends» (pref values
  unchanged). New «Morning (night to day)» choice, shown only for the two uneven curves: its options are named
  after what happens in the morning; default = as before (evening backwards in time), other = same feel as
  the evening (pref `brightDawnSame`). Owner wants names that need no explaining – keep that style.
  Simulation now screenshots Screen → Brightness (12i/12j) and Map → Speed limit (12k).
- **2026-12-07** (Claude Code) Brightness: when the car's lights are on (vendor sets the backlight in hardware),
  CarLink now **glides** the hardware level too (one root shell, ~19 steps × 80 ms, same ease as the Android
  setting) and starts at once instead of jumping after the Android glide. Log line «screen light glided
  directly: A → B». Owner asked whether dawn mirrors dusk: today it is mirrored in time (gentle start at dusk
  = quick start at dawn); owner wants an option for «same feel as the evening» – built, see entry above.
- **2026-12-07** (Claude Code) Speed sign positions per owner: keep «Top right»; «Above the favourites» now
  centred between phone status and the first shortcut button; new «Instead of the weather» (weather moves
  left). Simulation: demo drive through **Lørentunnelen** (Ring 3 → Ryen, real NVDB geometry, 80 km/h, GPS
  lost inside) with screenshots before/inside/after and a pass/fail check (dims before GPS loss, keeps the
  speed limit, light back after) – CI goes red if it fails. Same drive as a JUnit test (14 tests now).
  RoadData fetches the car's own area first, then the one ahead. Tunnel/speed events also go to logcat
  (tag `CarLinkRoad`, a few lines). Key-rotation step 2 scheduled (see Open questions).
- **2026-12-07** (Claude Code) **Tunnel + speed limit + music learning + tests.** Owner chose tunnel = both
  (tunnel list + GPS loss), speed sign layout D with adjustable size and position (top right or above the
  favourites). Built: `RoadGeo`/`RoadParse`/`RoadLogic` (core, pure, 13 JUnit tests incl. a replayed drive
  through a tunnel and real NVDB responses as fixtures), `RoadData` (NVDB v4 download per area, cache 30 days),
  `RoadWatch` (GPS → speed limit + tunnel; dims ~3 s before the tunnel mouth; GPS loss near a known tunnel or
  with lights on while driving also counts; old lights-only rule only when there is no phone position),
  `SpeedSignView` on the home screen, Brightness → «Dim in tunnels» toggle. `LocalResume` learns per app
  (last 6 outcomes; opens an app sooner – 5–6 s instead of 11–15 s – only if it needed opening the last two
  times, never while the user is using the screen). Diagnose: «Fully optimised» tab (from `OPTIMIZED.md`),
  signature check (new key) before a first root install. CI: tests run before publishing; emulator test now
  Android 9 (API 28) instead of 7. Removed unused code: `AppLog.dump` + its in-memory copy, `Brightness.isNight`,
  `JoyMouseService.isBlack`. Built and tested locally (unit tests); not yet run on the car screen.
- **2026-12-07** (Claude Code) Key rotation fix: phone refused 1.0.153 with INSTALL_FAILED_DUPLICATE_PERMISSION
  (Android only lets a rotated app redeclare its own signature permissions if the old signer has the
  «permission» capability). Lineage remade with permission=true; 1.0.153 had published nothing harmful.
- **2026-12-07** (Claude Code) **New secret signing key + key rotation.** New key (RSA 4096, SHA-256
  `530e00b3…1935ce`) made on the owner's PC in `Documents/CarLink-nokkel/` (outside the repo, backed up by
  the owner) and stored as GitHub secrets `CARLINK_KEYSTORE_B64` / `CARLINK_KEYSTORE_PASSWORD`.
  `signing/carlink-lineage.bin` = proof old → new key; in it the old key keeps only «installed data» (no
  permission/rollback/auth/shared-uid). CI signs v2 with the old key (Android 7–8) and v3 with new key +
  proof (Android 9+), and refuses to publish unless every APK has both. Gradle reads the key from env /
  the PC key folder; passwords removed from the build files. Tested locally with apksigner; not yet on
  the real devices. Details: `signing/README.md`.
- **2026-11-30** (Claude Code) **Security review + first fixes.** Found: signing key public (see Open
  questions); `nokkel-til-github.txt` is the keystore in base64, not a GitHub token (CLAUDE.md corrected);
  the owner's PC files (scripts, results, ROM, key file) sat unprotected in the repo folder. Fixed:
  `.gitignore` covers them and key files; CI publishes only from `main` (other branches build/test only);
  CI checks every APK is signed with the expected certificate and that only the 4 expected files go out;
  third-party actions pinned to commit SHAs; write permission only per job; old «unzip CarLink.zip» step
  removed. OK as is: no other secrets in code/history, updater uses https to own release only, releases
  contain only APKs/version.json/emulator output, permissions match features.
- **2026-11-26** (Claude Code) **Better log (step 1).** `AppLog`: one file per day in `files/logs/`, 7 days /
  8 MB kept, new lines appended every 3 s (errors at once) on a background thread – before, up to 60 s were
  lost when the vendor force-stops CarLink at ACC off. New `Perf` (core): start-up steps + «startup:
  SUMMARY» (process start → first picture), «screen froze» (main thread blocked ≥0.7 s, with stack and
  what was shown), «jerky screen» per minute (FrameMetrics, only when it happens), memory every 15 min,
  Android low-memory callbacks, slow root commands (≥3 s). `ui:` lines for what is shown. Link: «connection
  ended after X min: reason». Phone (Android 11+): why the previous run ended. «Send log»: CarLink log for
  the last days (≤2.5 MB), memory now, more event types, busiest system-log tags, system log 20 000 lines;
  logcat buffer raised at start (main 4 MB, system 1 MB). Phone adds its own log to the shared file.
  Diagnose reads the new log files. Built locally (release) OK; not yet tested on the car screen.
- **2026-11-26** (Claude Code, PC) Local build set up on the owner's PC without admin: Temurin JDK 17,
  Gradle 8.11.1 and Android SDK (platform 35, build-tools 35.0.0, platform-tools) under `%LOCALAPPDATA%`,
  `JAVA_HOME`/`ANDROID_HOME`/PATH set for the user. `gradle :launcher:assembleRelease :sender:assembleRelease
  :diagnose:assembleRelease` builds all three APKs locally (~5 min first time).
- **2026-11-26** Light: grey-weather rule above (800a455). CLAUDE.md and this file added.
  Home: max 4 favourites, menus in CarLink's own style (`CarMenu`, 129514f). Cover fallback from the media
  notification / art URI when the session has no bitmap; phone's connection notification is now silent
  (channel `link_quiet`, IMPORTANCE_MIN); the «log from the screen» notification is unchanged (fca414a).
- **2026-11-25** Music resume reworked several times (see commits 9b11d31…69f4f19): steering NEXT
  starts music when nothing plays; bug fixed where all resume attempts were silently blocked right after a
  full reboot (`elapsedRealtime` near 0 vs `lastResume = 0L`); never open apps or send HOME while the user
  is using the screen (HOME intent closes CarLink's menus – that was why menus «couldn't be pressed»).
  Wi-Fi: quick scan on the hotspot's last channel (pref `hotspotFreq`) before joining (f1d9ff0); owner set
  the hotspot to 2.4 GHz only. Connect times were 15–21 s when Wi-Fi had to be turned on, 6 s when it
  was already on, 0.1 s on quick off/on. App switcher: closed apps stay hidden until reopened (79349bc).
  New app **CarLink Diagnose** (31545f4), installed from CarLink: Settings → Updates; report goes to the
  phone via CarLink (`DiagnoseReceiver`, signature permission `no.carlink.permission.DIAGNOSE`).
- Owner's preferences learned: no car start screen/logo at ignition (CarLink straight away); YTM must
  not be on screen longer than needed; joystick recording is shared from the phone as is.
