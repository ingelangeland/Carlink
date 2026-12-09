# Signering av CarLink

All three apps (car screen, phone, Diagnose) are signed with the same key, so new versions install
over the old ones.

## Keys
| | Where | Secret? |
|---|---|---|
| **New key** (RSA 4096, SHA-256 `530e00b3…1935ce`) | GitHub secrets `CARLINK_KEYSTORE_B64` + `CARLINK_KEYSTORE_PASSWORD`; owner's PC `Documents/CarLink-nokkel/` (+ owner's backups) | **Yes – never in this repo** |
| **Old key** `carlink.keystore` (RSA 2048, SHA-256 `77c5f8e3…449349`) | this repo | No – it has been public since 2026-11-22 |

## Key rotation (APK Signature Scheme v3, Android 9+)
`carlink-lineage.bin` is a proof, signed by the old key, that the new key replaces it. CI signs each APK with
the old key (v2, for Android 7–8) **and** the new key + this proof (v3, Android 9+), see
`.github/workflows/build-apk.yml`. Android 9+ then installs the update over apps signed with the old key,
without uninstalling, and from then on trusts the new key.

In the proof the old key has lost the right to share user ID, to authenticate and to install older versions
(«rollback»). It keeps only «installed data» (the update keeps the app's settings). Step 2 (removing «permission») was done
2026-12-09.

Why «permission» was kept at first: Android lets the rotated app redeclare its own signature permissions (e.g. the
AndroidX `…DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, and `no.carlink.permission.DIAGNOSE`) only if the
old key has that capability. Without it the update fails with `INSTALL_FAILED_DUPLICATE_PERMISSION`
(seen on the phone, 2026-12-07, with the first proof).

**Step 2 (done 2026-12-09):** once the car screen, the phone and Diagnose all run a rotated version, make the proof
again with `--set-permission false` (same `apksigner rotate` command as before) and release it. Android
combines the installed and the new proof and keeps the stricter rights, so the old key then loses
«permission» too. Test on the phone first.

The proof contains only certificates and signatures – no private keys – so it is safe in a public repo.
It must stay here: every future release is signed with it.

## If the new key is lost
Updates can no longer be made. Both apps must then be uninstalled and installed again (settings are lost)
with a brand-new key. Keep the backups.

## Local builds
Gradle finds the new key in `Documents/CarLink-nokkel/` (see the root `build.gradle.kts`). A local build is
signed with the new key only (no proof): it installs over a version that already came through CI with the
rotation, but not over an app that still has only the old key.
