# CarLink 3.0 – test regime

Decided by the owner on 20 Dec 2026: CarLink 3.0 is optimised everywhere it can be **without changing what any
function does or how it behaves**, nothing may break on the way, and 2.x stays available so going back is always
possible. This file is the rulebook every change follows. Claude reads it before changing code.

## 1. Two version lines – going back is always possible

| Line | Built from | GitHub release | Shown as |
|---|---|---|---|
| **3.x** (new, default) | branch `main` | `siste` | 3.0.0, 3.0.1 … |
| **2.x** (previous) | branch `v2` | `siste-2` | 2.2.5, 2.2.6 … |

- Every publishing run on `main` builds **both** lines with the **same build number** (versionCode). Android never
  installs a lower build number over a higher one, but the same number is fine – so switching works both ways.
- Switch: **Settings → Updates → «Version line»** on the car screen, the **Updates** card in CarLink Sender on the phone.
  Pick the line, then *Update*. All settings, learning, logs, contacts and road data stay (same app, same data).
  Diagnose follows the line it was installed from (CarLink installs it from the chosen line).
- Rules in `core/UpdateLine.kt`, tested in `UpdateLineTest`.
- **Compatibility rule (keeps going back safe):** 3.x must not change the format of anything 2.x reads – saved settings
  (keys and value types), files in `files/` (logs, roads, battery, phone cache, learning), the phone↔screen messages in
  `Protocol.kt`/`LinkService`. New things get *new* keys/fields that 2.x simply ignores. A 3.x phone must work with a
  2.x screen and the other way round.
- **2.x is the fallback and is frozen at 2.2.6** (owner, 20 Dec 2026): nothing is changed on `v2` without the owner's
  explicit yes for that particular change. If a fix seems needed there, ask first.

## 2. Automatic checks – on every push, before anything is published

All of these run on GitHub; if one fails, **nothing is published** (the apps keep the version they have).

1. **Unit tests** (`core`, `diagnose`): road data, speed sign and tunnel (with a replayed drive through a real tunnel),
   Wi-Fi learning, mouse magnet, T9/keyboard words, reverse detection, caller info, car pictures, battery verdicts,
   version lines.
2. **«Same result» tests** (`SameResultTest`): every optimisation that makes code faster keeps the *old* code in the
   test and runs both on real data and tricky input. One different answer stops the build.
3. **Build** of all three apps for both lines, R8-optimised.
4. **Signature check**: every APK has the new key + the key-rotation proof, and only the four expected files go out.
5. **Lint gate** (3.x): Android Lint must find no *new* errors. Errors that existed before 3.0 are listed in
   `lint-baseline.xml` per app (fix them one by one; never add to the list by hand).
6. **Emulator simulation** (Android 9, 1920×720 and others): CarLink must not crash, the tunnel drive must dim and
   un-dim at the right places. Screenshots, frame times and memory go to the release `simulering` as a report
   (emulator timing is too uneven to block on – real numbers come from the car log, section 4).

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
| 13 | Updates | «Version line» shows 3; switching to 2 and back works |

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

A 3.0 number that is worse than 2.x is treated as a fault: fix it, or go back to 2.x (section 1) until it is fixed.
