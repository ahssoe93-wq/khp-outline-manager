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
