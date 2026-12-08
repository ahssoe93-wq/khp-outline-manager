# KHP Outline Manager — Build Spec (v1)

Name (settled, user 2026-12-05 ~05:22): **KHP Outline Manager**
Repo: https://github.com/ahssoe93-wq/khp-outline-manager (public, created 2026-12-05)
Package (recommended): `com.khp.outline.manager`
User: Aung Hein Soe ("သူဌေးကြီး") — sells Outline VPN keys. Branding is **"KHP" ONLY — never his real name "Aung Hein Soe" anywhere in the app or repo.**
Reference: Outline Keeper, Apache 2.0, https://github.com/sirekanian/outline (Kotlin + Jetpack Compose, official Outline Server Management API). Study it, learn from it. **Do NOT clone the repo and rebrand it; do NOT copy its code wholesale — build our own implementation.** Keep Apache-2.0 attribution in mind (NOTICE/LICENSE if any part is reused).
Research brief (API reference + Keeper architecture): `research/API_BRIEF.md` (written by the research subagent — read it before implementing).

## UI THEME — HARD REQUIREMENT (user confirmation 2026-12-05 ~05:26)
- **Dark theme + LIME (lime-green) accent — same as the Family Panel and KHP Xray Panel.**
- Dark background, lime primary accent, big readable cards/rows.
- This is NOT optional and NOT a suggestion. Every screen follows it.

## APP ICON — DECIDED BY THE USER (2026-12-05 ~05:31, his own design)
- **Final icon file: `~/workspace/imagine_media/khp-outline-manager-icon-final-key.png` (1600x1600 PNG, verified).** Source image: `~/workspace/user/files/1000013250_52_wwdc.webp`.
- Design: a lime-green key that forms the letter **K** (round bow on top, shaft + diagonal arms = K, key teeth at the bottom), on dark navy **#121945**, with "Outline Manager" in small white bold text at the base.
- **Use this EXACT icon as the app launcher icon.** Adapt to adaptive-icon foreground/background as needed, keeping the key-K and the navy background. Do NOT use the earlier AI-generated monogram options.

## APK SIZE — HARD REQUIREMENT (user 2026-12-05 ~06:03: "သေးသေး ပေါ့ပေါ့ပါးလေး")
- **The app MUST be small and lightweight.** Keep the APK size down, no heavy dependencies, lean build. This is a hard requirement alongside the dark + lime theme.
- Rules: no Firebase, no Play Services, no heavy image/network libraries — only what v1 needs (Compose, OkHttp, Room, EncryptedSharedPreferences, ZXing **core only** for QR). If the current build pulls in anything heavy, strip it.
- Enable R8 minification + resource shrinking for the release build. Report the final APK size in MB in the delivery report.

## V1 SCOPE (keep it light — fast key issuing is the whole point)
1. Add server: paste Management API URL + access key (like Keeper: "Management API URL" field, "Trust self-signed certificates" / "Allow insecure connection" option — the Outline API uses a self-signed cert, the app must support trusting it).
2. Server list (multiple servers).
3. Key list per server: slim rows, name + used GB (like Keeper's list), sorted by usage. "+ Add key" button.
4. Add key = ONE TAP, fast: creates a key immediately with an auto-name (Key 1, Key 2...), no form to fill. Rename later via Edit. (User 2026-12-05 ~05:18: what he likes most about Keeper is keys issued fast and lightly — this is the core requirement.)
5. Key actions (bottom sheet like Keeper): Copy link, Share, Edit (rename), Delete.
6. Refresh button (⋮ menu → Update, and/or a visible refresh icon): one tap reloads the key list + usage from the server. Must show visible feedback (spinner / bright colour) while refreshing.
7. Per-key GB limit (Outline API supports per-key data limits) and expiry date tracked in the app.
8. Search keys (by name; also match a pasted key link).
9. Domain share address: per server, the seller can set a DOMAIN; issued key links (ss://) must use the domain as the server address, NOT the raw IP — so keys keep working when the server IP changes (update DNS only). **Hard requirement.**
10. Backup/restore: export/import the server list (API URLs + keys) as a file.
11. Burmese + English UI (Burmese first).
12. QR code per key (shareable image).
13. Dark theme, KHP lime/green accent (see above).

## SERVER INSTALL SCRIPT (part of this project) — REQUIRED v1 DELIVERABLE, alongside the app APK (user confirmation 2026-12-05 ~05:43)
- **Both deliverables are required in v1: (1) the app APK + (2) the one-time-run server script. The build is NOT complete with the app alone.**
- A one-command script that runs on a fresh VPS: installs the official Outline Server, asks for/picks a domain, and prints the Management API URL (using the DOMAIN, not the IP) + access key, ready to paste into the app. The domain must resolve to the server (DNS done beforehand by the user in Cloudflare). The script lives in the same repo.

## API FACTS (verify against Keeper's source + Outline docs while building)
- Outline Server Management API: GET /access-keys, POST /access-keys, DELETE /access-keys/{id}, PUT /access-keys/{id}/name, PUT /access-keys/{id}/data-limit, GET /metrics/transfer, GET /server. Access-key links are ss:// URLs. The Management API URL from the official installer looks like https://IP:PORT/SECRET with a self-signed cert.

## DELIVERY
- **Two deliverables, both required in v1:** (1) built APK (debug APK is fine for v1 testing) as a file the user can install on his phone, plus the repo link; (2) the server install script in the same repo (`scripts/install-outline-server.sh`), syntax-checked (`bash -n`) and dry-run reviewed — do NOT run it against any real server.
- **Google Drive (user instruction 2026-12-05 ~05:49): when the APK is ready, ALSO upload it to his Google Drive in a dedicated folder named "KHP Outline Manager" — create the folder if it does not exist. NEVER drop files loose in the Drive root (his standing Drive rule, 2026-12-03). Final delivery = APK file in chat + the same APK in Drive folder "KHP Outline Manager" + repo link + install script.**
- Verify the build compiles cleanly and the app runs (at minimum build + lint + unit tests; test the API flow against a real Outline server if one can be stood up — do NOT touch his production servers: SG-GIFT/JP-GIFT, PRE8S, TH-XI, PRE7J, or any 3X-UI/Marzban server).
- NO secrets (passwords, tokens, API keys, key links) in the repo, ever.
- Follow ~/workspace/custom-skills/khp_vpn_app_build/SKILL.md where it fits (verify before claiming; mark anything untested as untested).

## RULES
- This build is already ordered by the user ("အခုစမ်းကြည့်မလား" 2026-12-05 ~05:23) — build it.
- Design approval is never a build order — but this build IS ordered, so build it.
- Do not message the user directly — the parent agent delivers to him.

## v1.0.2 — Add Server main-thread fix (user resume order 2026-12-08 03:21)
- ROOT CAUSE (proven, not guessed): Add Server ran the blocking OkHttp
  `execute()` on the caller's thread. From the ViewModel that is
  `viewModelScope` = Dispatchers.Main, where Android throws
  `NetworkOnMainThreadException` (a `RuntimeException`, so
  `OutlineApi.classifyError` mapped it to `ApiError.Generic` — "Something
  went wrong") in EVERY trust mode, even though the server was up and
  Chrome reached it. Proof chain: `MainActivity` Add dialog
  → `MainViewModel.addServer` (`viewModelScope.launch`, Main)
  → `OutlineRepository.addServer` (no dispatcher switch)
  → `OutlineApi.getServer` → `request()` → blocking `execute()`;
  `grep Dispatchers` over `app/src/main` found ZERO dispatcher switches.
  The v1.0.1 retest still failed with exactly that exception — the v1.0.1
  TLS fixes (TlsApiTest proves TLS itself works) were aimed at the wrong
  layer. INTERNET permission is present in the manifest (ruled out).
- FIX: `OutlineApi.request()` now runs the blocking call inside
  `withContext(Dispatchers.IO)`; all public API methods became `suspend`
  functions. `OutlineRepository` methods that do blocking I/O
  (addServer, refreshServer, createKey, renameKey, deleteKey,
  setDataLimit, buildBackup, importBackup, deleteServer) also wrap their
  bodies in `withContext(Dispatchers.IO)` — this also moves the
  EncryptedSharedPreferences (Keystore/disk) I/O off Main. The v1.0.1
  real-error display (exception class + message under the generic text,
  `detailOf`, shown in `MainActivity` Add dialog) is kept unchanged.
- TESTS: new `MainThreadApiTest` (2 tests: plain HTTP + real-TLS TrustAll)
  calls the client from a single-thread dispatcher ("main-sim") while the
  server delays its response 3s; a probe coroutine on the same thread must
  finish while the call is still in flight. Verified it FAILS (2/2) on the
  pre-fix code and PASSES on the fix. Existing `OutlineApiTest` /
  `TlsApiTest` call sites updated to `runBlocking` for the suspend API.
- VERSION: versionCode 3, versionName 1.0.2.
- NOT YET VERIFIED: Add Server on a physical phone against the live
  SG-GIFT Outline server (its Management API secret is held by the user,
  never recorded) — the user must confirm Add Server works after
  installing this build. End-to-end coverage here: real local TLS server
  (self-signed cert, real Outline API JSON shapes) + the dispatcher
  regression test above.

## v1.0.3 — Drawer, presets, credit, theme, key-list redesign, full backup (user build order 2026-12-08 05:53)
- 9 features, exactly as ordered (samples in the project root matched):
  1. Side slide drawer (`ModalNavigationDrawer`): server list with traffic,
     selected server as a green pill with ✓, "+ Add server", "All servers",
     "About". Hamburger on both screens opens it.
  2. Menu bar (Keeper style): hamburger + search/refresh/overflow; FAB
     bottom-right opens the Add key dialog. Kept simple.
  3. Add key with presets: 1M 400GB 4,000 / 2M 1000GB 7,000 / 3M 1500GB
     10,000 Ks; tap a preset and the key is issued immediately. Presets are
     user-editable (Settings → Key presets, stored in `khp_prefs` as JSON,
     defaults = his KHP presets). Custom GB, custom expiry date
     (dd/mm/yyyy, strict parse) + time (00:00/06:00/12:00/18:00/23:59,
     default 23:59), custom price in the same dialog; all-empty custom =
     plain one-tap key.
  4. Credit toggle on Add key (applies to preset and custom creates) and
     in Edit; credit keys are excluded from sales totals until marked Paid
     (Edit → "Mark as paid", or the sales line counts them only once paid).
     New Room columns `isCredit` / `priceKs` / `paidAtEpochMs` on `keys`
     (DB v1→2, real `Migration(1,2)`, additive only — no data loss).
  5. Dark / Light mode toggle (Settings → Appearance, persisted
     `dark_mode`, default dark). `KhpColors` is now theme-aware (a
     `mutableStateOf`-backed `dark` flag; all 59 call sites recompose on
     toggle, no call-site changes). Light palette from the light-mode
     sample: warm off-white #F7F4EC background, white cards, same lime.
  6. Keys shown as KHP-style cards: lime left bar + outline, name, usage,
     usage bar, "No GB limit • No expiry" line, price, inline
     Copy / Share / QR / Edit pills. The bottom sheet is REMOVED.
  7. Long-press a key → DropdownMenu with Copy / Edit / Delete
     (Delete in red). Tap opens the single combined Edit dialog (name, GB
     limit, expiry date/time, price, Credit, Mark-as-paid) — it replaces
     the three separate Rename/Limit/Expiry dialogs.
  8. Full backup / restore INSIDE the app: v2 JSON format — every server +
     every key with its Shadowsocks password (parsed from the cached
     accessUrl), data limit, expiry, credit, price, paid. Restore matches
     existing keys BY PASSWORD (pure planner `domain/RestorePlan.kt`:
     same password+name+limit → skip; name/limit differs → update; no
     match → create WITH the backup's password), renames/re-limits as
     needed and syncs local meta in all cases. Safety: after the first
     create on a server the returned password is verified against the
     requested one — if the server ignored it, the key is deleted and the
     rest of that server's keys count as failed (never create wrong-
     password keys silently). v1 backup files still import (expiries only).
     Restore to a DIFFERENT (new) server requires editing the backup
     file's `apiUrl` to the new server's URL first.
  9. Existing features kept working: Add server, key list, GB limit,
     expiry. Sort gains "Newest" (key id descending) and it is the
     default. Server Online/Offline dot in the keys top bar.
- TESTS: 63/63 pass (43 existing + 20 new): `PresetsTest` (defaults,
  JSON round-trip, invalid → null), `BackupCodecTest` (v2 round-trip,
  password-less keys skipped on import, v1 import, junk rejected),
  `RestorePlanTest` (skip/update/create by password, incl. same-name-
  different-password → create), `ExpiryInputTest` (dd/mm/yyyy + HH:mm,
  strict), `OutlineApiTest` +2 (create sends password in body; getKeys
  parses the `password` field).
- E2E RESTORE (mock server, `tools/test_restore_e2e.py`): create with a
  chosen password + 400 GB limit → delete → recreate with the same
  password + limit → the restored accessUrl is BYTE-IDENTICAL to the
  original link. PASS. The mock server (`tools/mock_outline_server.py`)
  now honours a `password` field in POST /access-keys, like the real API.
- VERSION: versionCode 4, versionName 1.0.3. APKs:
  `app/build/outputs/apk/debug/app-debug.apk` (19,045,852 bytes),
  `app/build/outputs/apk/release/app-release.apk` (1,740,130 bytes, R8).
- NOT YET VERIFIED ON A REAL PHONE: the "Test" server connection lives
  on the user's phone and cannot be reached from here, so the on-phone
  backup → delete → restore flow was verified at the API level (unit
  tests + mock-server e2e above), not by tapping the app on his phone.
  He should test: Add key via preset, Credit + Mark-as-paid, light mode,
  long-press menu, and a full backup → delete a test key → restore.
