# KHP Outline Manager

A lightweight Android app for managing [Outline](https://getoutline.org) VPN
servers through the official Outline Server Management API — built for fast,
one-tap key issuing.

* **One-tap keys** — a single tap issues a key, auto-named `Key 1`, `Key 2`…
  No form to fill. Rename it later if you want.
* **Preset keys (v1.0.3)** — tap a preset and the key is issued immediately:
  1M 400GB 4,000 Ks / 2M 1000GB 7,000 Ks / 3M 1500GB 10,000 Ks.
  Presets are user-editable in Settings → Key presets. Custom GB, custom
  expiry date (dd/mm/yyyy) + time, and custom price are in the same dialog.
* **Credit keys (v1.0.3)** — mark a buyer as Credit when issuing (or in
  Edit); credit keys are excluded from the sales total until marked Paid.
* **Key list (v1.0.3)** — KHP-style cards with a lime left bar: name, usage,
  usage bar, "No GB limit • No expiry" line, price, and inline
  Copy / Share / QR / Edit pills. Tap a key to edit; long-press for
  Copy / Edit / Delete. Sort: Newest (default) / Usage / Name.
* **Side drawer (v1.0.3)** — hamburger menu: server list (selected server
  is a green pill with ✓), Add server, All servers, About.
* **Dark / Light mode (v1.0.3)** — toggle in Settings → Appearance
  (dark navy + lime by default).
* **Sales summary (v1.0.3)** — under the search bar: paid sales total and
  pending credit total for the open server.
* **Refresh button** — visible in the top bar, with a spinner while it works.
* **Per-key GB limit** — uses the API's data limit (presets 50–1500 GB).
* **Per-key expiry date** — tracked in the app (the Outline API has no
  expiry); expired and soon-to-expire keys are flagged.
* **Domain share address** — per server, set a domain and every shared
  `ss://` link uses the domain as host instead of the raw IP, so keys keep
  working when the server IP changes.
* **Search** — by name, or paste a whole `ss://` key link to find its key.
* **Key actions** — inline pills (Copy, Share, QR, Edit) plus a long-press
  menu (Copy / Edit / Delete).
* **Full backup / restore (v1.0.3)** — export/import servers AND every key
  with its password, data limit, expiry, credit and price. Restore recreates
  keys with the SAME passwords, so old customer links keep working if a
  server dies. ⚠️ The file contains your Management API URLs AND every key
  password (full control of servers and keys) — keep it private and never
  share it. Old v1 backup files (servers + expiries only) still import.
* **Burmese first, English second** — in-app language switcher.
* **Dark theme + lime accent** — everywhere, no exceptions.

Management API URLs are stored encrypted on the device
(`EncryptedSharedPreferences`, Android Keystore) and are never logged.

## Install a server (one command)

On a **fresh Ubuntu 22.04/24.04 VPS**, first create a DNS A record for your
domain pointing at the server, then run:

```bash
curl -sS https://raw.githubusercontent.com/ahssoe93-wq/khp-outline-manager/main/scripts/install-outline-server.sh | sudo bash
```

The script installs Docker if needed, verifies the domain resolves to the
server, installs the official Outline Server with that domain as hostname,
and prints the **Management API URL (using the domain)** — paste it into the
app. See [`scripts/install-outline-server.sh`](scripts/install-outline-server.sh)
for the details; you can download and read it before running.

## Add a server in the app

1. Tap **Add server**.
2. Paste the Management API URL from the installer
   (`https://domain:8443/SECRET`) — or paste the installer's whole JSON
   (`{"apiUrl": …, "certSha256": …}`) so the app can pin the certificate.
3. Keep **Trust self-signed certificate** on (Outline servers use a
   self-signed certificate).
4. The app validates the server with `GET /server` and opens its key list.

## Build the app

```bash
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Requirements: JDK 17+, Android SDK with platform 36. The debug APK is the
v1 test build; there is no release signing yet.

Unit tests (link rewriting, auto-naming, GB formatting, API client against a
mock server):

```bash
./gradlew testDebugUnitTest
```

A small mock Outline Management API (Python stdlib only) lives in
[`tools/mock_outline_server.py`](tools/mock_outline_server.py) for testing the
API layer without a real server:

```bash
python3 tools/mock_outline_server.py 18080
# then add http://127.0.0.1:18080/SECRET in the app
```

## Screenshots

_Screenshots coming soon — the app is in v1 testing._

## App icon

The launcher icon is the user's own design: a lime-green key forming the
letter K on dark navy `#121945`, with "Outline Manager" at the base.
The verified source artwork is [`icon/khp-outline-manager-icon-final-key.png`](icon/khp-outline-manager-icon-final-key.png);
the Android adaptive icon is derived from it (artwork scaled into the safe
zone over the same navy background).

## How it works (technical)

* Kotlin + Jetpack Compose (Material 3), single `app` module, minSdk 24.
* Networking: OkHttp directly against the Management API. Auth is the API
  URL itself (the secret path segment); a wrong secret surfaces as HTTP 404.
  Per-server trust: system trust, trust-any (self-signed toggle), or
  SHA-256 certificate pinning from the installer JSON.
* Storage: Room cache for servers + keys (instant lists, offline-friendly);
  API URLs in `EncryptedSharedPreferences`.
* The Outline API has no expiry endpoint — expiry is app-side only and the
  app never auto-deletes a key.

## License

Apache License 2.0 — see [LICENSE](LICENSE). This is our own implementation;
it was built with the help of a research brief on the Outline Management API
and the reference app Outline Keeper (Apache 2.0), but no Keeper code was
copied.
