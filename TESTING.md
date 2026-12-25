# CarLink 3.0 – test regime

Decided by the owner on 20 Dec 2026: CarLink 3.0 is optimised everywhere it can be **without changing what any
function does or how it behaves**, and nothing may break on the way. This file is the rulebook every change follows.
Claude reads it before changing code.

## 1. One version line (3.x) – 2.x discontinued 21 Dec 2026

| Line | Built from | GitHub release | Shown as |
|---|---|---|---|
| **3.x** | branch `main` | `siste` | 3.0.0 … 3.3.1 … |

- **2.x is discontinued** (owner, 21 Dec 2026: «3.x fungerer så bra»). From 20 to 21 Dec 2026 both lines were built with the
  same build number and could be switched in Settings → Updates → «Version line». Now CI builds only 3.x, the switch is
  gone from the car screen and the phone, and `UpdateLine.normalize` turns a stored «2» into «3» (tested in `UpdateLineTest`).
  Branch `v2` and release `siste-2` were deleted 22 December 2026.
- **Going back** now means installing an older 3.x APK (from a GitHub run, or a local build with the same build number)
  with adb – ask the owner first.
- **Compatibility rule (still kept):** phone and screen are updated one at a time, so for a while one runs a newer 3.x than
  the other. Saved settings (keys and value types), files in `files/` and the phone↔screen messages (`Protocol.kt`/
  `LinkService`) change only by *adding*: new keys, new fields, new message types – which an older 3.x simply ignores.

## 2. Automatic checks – on every push, before anything is published

**What must be green (owner, 25 Dec 2026):** only the checks for what the change can affect. A red job for something the diff cannot have
touched is read and explained, but holds nothing back. Everything is tested together in the full review at the end (PLAN 3.1).

All of these run on GitHub. Points 1–5 run in the build job: if one fails, **nothing is published**. The emulator jobs (6–7)
run *after* the build job has published (found 21 Dec 2026) – a red simulation does not stop that release. So refactors go to a
branch first (CI builds and simulates there, never publishes) and are merged only when everything is green. (Making publishing
wait for the simulations would add ~15 min per release – the owner decides.)

1. **Unit tests** (`core`, `diagnose`): road data, speed sign and tunnel (with a replayed drive through a real tunnel),
   Wi-Fi learning, mouse magnet, T9/keyboard words, reverse detection, caller info, car pictures, battery verdicts,
   version lines.
2. **«Same result» tests** (`SameResultTest`): every optimisation that makes code faster keeps the *old* code in the
   test and runs both on real data and tricky input. One different answer stops the build.
3. **Build** of all three apps, R8-optimised.
4. **Signature check**: every APK has the new key + the key-rotation proof, and only the four expected files go out.
5. **Lint gate** (3.x): Android Lint must find no *new* errors. Errors that existed before 3.0 are listed in
   `lint-baseline.xml` per app (fix them one by one; never add to the list by hand).
6. **Emulator simulation** (Android 9, 1920×720 and others): CarLink must not crash, the tunnel drive must dim and
   un-dim at the right places. Screenshots, frame times and memory go to the release `simulering` as a report
   (emulator timing is too uneven to block on – real numbers come from the car log, section 4).
7. **Replay of real car messages** (job `bil-avspilling`, since 3.1.6): 2558 messages recorded in the owner's car on
   20 Dec 2026 (joystick, Menu/Home, scroll buttons, wheel, doors, sound) go through CarLink's own decoding and handling
   with the recorded timing. Red if not all messages pass, the pointer gets < 900 positions, Menu/Home/wheel/doors/hang-up
   are not seen, an error is caught, or CarLink restarts or crashes (`RAPPORT-bil-avspilling.txt`). Since 3.3.3 every reaction
   (35: Menu/Home action, «Home closed», wheel, hang-up, doors) must match `tools/simulering/forventet-hendelser.txt` exactly.
   Refactors are pushed to a branch first (CI tests, never publishes) and merged only when this is green.
8. **Log noise** (`LogQuietTest`, 3.3.2): the vendor log tag CarLink quiets at start must never be one CarLink reads.
9. **Pointer tests on real joystick data** (`PointerMotionTest`, `PointerTrailTest`, `CarFramesTest`): the same recording
   played at 60 fps; «Fast response» must lag clearly less than the old pointer, **dance less** (owner on 3.1.5:
   «sprettball») and not bounce back or shake more.

## 3. Rules for every change

- **One change per area per round** (owner's plan, 26 Nov). Changes in different areas may go together.
- **Optimise = same behaviour.** If the result could differ in any case, it is not an optimisation but a change of
  behaviour: it needs the owner's yes and its own entry in HANDOVER.md.
- **Measure first.** Performance work starts from a car log (start-up SUMMARY, «screen froze», «jerky screen»,
  «screen thread busy», memory lines) – not from guesses. After the change the same lines show the gain.
- **Leave a trace.** New behaviour logs one line when it acts, so a bad step can be found and undone alone.
- **Never** touch the rules in CLAUDE.md «Never do this» (factory home, spd dumpsys, system partition, wake locks …).
- Local check before pushing: `gradle :core:testDebugUnitTest :diagnose:testDebugUnitTest` and
  `gradle :launcher:assembleDebug :sender:assembleDebug :diagnose:assembleDebug`.

## 4. In the car – after each new version (owner)

Drive as normal for a day or two, then **Settings → Updates → «Send log to Claude»** and share it. Claude reads it and
compares with the table below before anything new is built. Things to notice while driving (only say if one fails):

| # | Function | OK when |
|---|---|---|
| 1 | Start | Start picture shows, then CarLink – never the factory home screen |
| 2 | Phone link | Connected about 15 s after the car is switched on |
| 3 | Music | Last app starts playing by itself; wheel next/previous work |
| 4 | Joystick | Pointer follows smoothly, taps hit, scroll buttons scroll |
| 5 | Car buttons | Menu / Home do what is set in Settings → Joystick → Car buttons |
| 6 | Light | Day/night and tunnel dimming as before |
| 7 | Speed sign | Shows the limit, holds it in tunnels |
| 8 | Phone | Calls, SMS, Messenger and notifications on the screen |
| 9 | Doors | Door warning when a door is open; never over the reversing camera |
| 10 | Reversing | The car's camera always comes up at once |
| 11 | Screen off | Completely dark; joystick/reverse wakes it |
| 12 | Keyboard | CarLink keyboard in Maps search |
| 13 | Updates | New version found and installed on the car screen and the phone |

### Numbers Claude compares (from the log)

| Measure | Log line | 2.2.x (before 3.0) | 3.0 |
|---|---|---|---|
| Start-up to first picture | `startup: SUMMARY` | from the next 2.2.x log | |
| Slow frames while driving / at start | `jerky screen` | 2–8 % / 10–40 % (9 Dec) | |
| Screen-thread stalls first 3 min | `screen thread busy` | from the next log | |
| Wi-Fi connect (cold) | `timeline: SUMMARY` | 15–17 s (19 Dec) | |
| Music playing after start | `music:` | 3–8 s (11 Dec) | |
| Mouse misses | `joystick: day status` | 0–4 % (19 Dec) | |
| Memory | `memory` | from the next log | |

### Deeper measuring (PC in the car)
When the log shows *that* something is slow but not *why*: **«Start ytelsesmåling.bat»** in the PC folder
(`tools/maling/carlink-maling.ps1`). PC on the phone's hotspot, car screen on, about 10 minutes. It only measures: a
snapshot (versions, whether Android has pre-compiled CarLink, every process CarLink has started, CPU, memory, frame
times), a timeline (`atrace`, opened with Perfetto) of a CarLink restart – only if you answer yes – and of 25 s
joystick use, and a CPU profile (`simpleperf`, if the screen has it). Results in `maling-resultat\<date-time>`
(kept out of git); Claude reads them from the PC folder.

A 3.x number that is worse than the 2.2.x numbers above is treated as a fault: fix it (or, with the owner's yes, install an
older 3.x with adb until it is fixed – section 1).
