# CarLink – fully optimised

Functions that have been tuned as far as it makes sense without hurting stability, speed or smoothness on
the screen. Shown in **CarLink Diagnose → Fully optimised** (fetched from this file on GitHub).
An item stays here until the owner's experience says otherwise – then it is removed and worked on again.

Format for each item (one line, under the heading below):
`- **Name** – what was measured and why more tuning would not help (date, version)`

## Fully optimised
- **Music** – starts 3–8 s after the internet is ready, in the background. The cause of the slow starts was found: Android blocked YouTube Music's internet in the background; CarLink now allows it (11 December 2026, 1.0.201)
- **Wi-Fi** – about 15 s from start to connected, whichever of the learned ways is used. The rest is the car screen turning its Wi-Fi on and waiting for the phone's hotspot (11 December 2026, 1.0.201)
- **Mouse** – picks and lights up the button a press will hit, makes up for the joystick's sideways clicks, and always comes before other work. No misses in the first 14 taps with the new magnet (11 December 2026, 1.0.201)
