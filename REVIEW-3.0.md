# CarLink 3.0 – review of the whole app (20 Dec 2026)

Goal from the owner: optimise performance and everything to do with the interface **without changing any function or
how it behaves**; more code where it gives better performance/stability, less where it can be removed; a solid test
regime (see `TESTING.md`); 3.0 must not replace 2.x – going back must always be possible.

Scope read: all four modules (~22 000 lines), with most time on what runs all the time – the car-signal reader and
mouse (`JoyMouseService`), the phone link (`LinkService`), logging (`AppLog`, `Perf`), drawing (home screen, waves,
cover background, pop-ups), road data, updates and the CI workflow. Android Lint run on all three apps.

Overall: the code that runs all the time is already in good shape after the tuning rounds in Nov–Dec (drawing reuses
its paints and pictures, slow work is off the screen thread, readers have their own priorities, logging is batched).
There is no large hidden cost that can be removed blind. What is left is (a) waste that can be removed with
*proven* identical results – done in 3.0.0 – and (b) work that should only be done when a car log shows it matters.

## Done in 3.0.0 (same behaviour – proven by tests or by reading)

| # | Where | What | Proof |
|---|---|---|---|
| 1 | Updates | Version lines 3.x / 2.x, switch both ways (Settings → Updates → «Version line»; phone: Updates card; Diagnose follows its line) | `UpdateLineTest` (8 tests) |
| 2 | CI | Both lines built in the same run with the same build number; 2.x → release `siste-2` | workflow |
| 3 | `AppLog.i` | A text pattern was built again for **every log line**; now once, and only used when the text can contain it | `SameResultTest` |
| 4 | `RoadGeo.parseWkt` | Two patterns were built again for **every road point** (thousands per downloaded area); now once | `SameResultTest` on all real NVDB test data + tricky input |
| 5 | Car-signal reader (`JoyMouseService.parse`) | Three number sets were built again for every car message (many per second, on the highest-priority thread); now fixed sets. «rxData» is looked up once instead of three times | reading: same sets, same order |
| 6 | Keyboard, resource monitor | Patterns built per key press / per sample; now once | reading |
| 7 | `PhoneShare` (phone) | A Snapchat rule that can never run since 2.1.0 (only Messenger reaches that line) removed; its pattern also had a typo (`\b` = backspace) | reading: the line above returns for every other app |
| 8 | Diagnose `Sh.run` | Used a timeout call that does not exist before Android 8 (would crash on Android 7; the car is Android 9) – now works on both | Lint error gone |
| 9 | Lint | 3 other Lint errors checked: all intentional (keyboard always shown, Android 9-only helper, same constant values) – marked with the reason. Lint errors now **stop the build** | Lint: 0 errors |

## Proposed next – each only after a car log shows it matters (TESTING.md §3: measure first)

| # | Area | Finding | Why wait |
|---|---|---|---|
| A | Start-up smoothness | 19 Dec: 90 of 844 frames slow right after a restart (worst 539 ms). 2.2.3 logs «screen thread busy N ms: …» for 3 min after start | The next log names the tasks; change only those |
| B ✔ | Mouse magnet (done in 3.0.1 – the 12 Dec log had a 1 s freeze here) | `collectTargets()` walks every window's button tree **on the screen thread** every 300 ms while the pointer moves (one call to Android per button). Moving it to its own thread would remove that load from the screen | The mouse is marked «fully optimised» by the owner (0–4 % misses). Only if A's log points here |
| C | Root helpers | Up to ~5 root processes read the system log or poll all the time while the car is on (joystick, voltage, start guard, light keeper …) | Count them and their memory in the next log; merging was an earlier idea (10 Dec) |
| D | Home progress bar | Updated every 0.5 s also when nothing plays | Tiny gain; leave unless A shows the home screen is busy |
| F | Pre-compiled code | CarLink already asks Android to pre-compile **all** its code (`baseline-prof.txt` uses wildcards), so a generated start-up profile would add little. But Android only does that compiling during «idle maintenance» (screen idle + charging) – the car screen may never get there, and then CarLink runs slower, half-interpreted code. Measured by the PC tool (`dexopt` status). If it says `quicken`/`verify`: compile it with root after each update (`cmd package compile -m speed-profile`) – same code, only ready sooner | Measure first (PC tool) |
| E | Lint warnings | 85 (launcher), 15 (phone), 26 (Diagnose): mostly old-API notes, «leaks» that are application-context or weak references (checked: not leaks), 4 «draw allocations» that only happen once | Clean up gradually, one area at a time |

## Not changed on purpose
- Anything in CLAUDE.md «Never do this», start-up order and timing, Wi-Fi learning, music resume order, light keeper –
  tuned from car logs; changing them blind would break the owner's rule «don't touch what works».
- Saved formats and phone↔screen messages – must stay readable by 2.x so going back works (TESTING.md §1).
