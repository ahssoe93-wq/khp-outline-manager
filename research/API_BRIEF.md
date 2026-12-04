# KHP Outline Manager — API & Implementation Brief

**Purpose:** Research-only brief for building our own Android app, **KHP Outline Manager**, that manages Outline VPN servers through the official Outline Server Management API ("Shadowbox" API). This document summarises — in our own words — what the reference app *Outline Keeper* (Apache 2.0, by sirekanyan) does, cross-checked against the official Outline documentation. **No Keeper code is reproduced here.**

- **Study source:** `/tmp/outline-keeper-study` (Outline Keeper for Android, read-only study)
- **Official docs consulted:** Outline Server (Shadowbox) README — `github.com/OutlineFoundation/outline-server` (`src/shadowbox/README.md`); `outline-vpn-api-client` docs (readthedocs.io); Google Developers "Dynamic Access Keys" guide; Outline cheatsheet sources.
- **Date of research:** 2026-12-05
- **Branding rule:** "KHP" only. No personal names anywhere in this file or in the app.

---

## Section 1 — Outline Management API reference

### 1.1 Base URL (the "Management API URL")

The installer prints one JSON line per server:

```json
{"apiUrl": "https://<IP>:<PORT>/<SECRET>", "certSha256": "<SHA-256 fingerprint of the self-signed cert>"}
```

- `apiUrl` format: `https://IP:PORT/SECRET` — e.g. `https://1.2.3.4:1234/3pQ4jf6qSr5WVeMO0XOo4z`.
- The management port is random by default (installer flags `--api-port` / `--keys-port` can fix it; common explicit choice is `8443`).
- The `SECRET` path segment is a 128-bit random string. **It is the credential.** There is no username/password, no login call, no token endpoint, no `Authorization` header. Anyone who holds the full `apiUrl` has full admin control of that server.
- The server presents a **self-signed TLS certificate**. The official client (Outline Manager) pins it by the `certSha256` fingerprint. Keeper instead offers an "allow insecure" toggle (see §1.7).
- On the server itself the URL is also recoverable from `/opt/outline/access.txt` (`grep "apiUrl"`).
- All requests are HTTPS to `{apiUrl}` + path below. Trailing-slash tolerance: official examples use `/access-keys/` with a trailing slash; Keeper appends paths without one (`server.id + '/' + path`). Both work.

### 1.2 Verified endpoints

| # | Method & path | Purpose | Request body | Response (success) |
|---|---|---|---|---|
| 1 | `GET /server` | Server info | — | `Server` object (§1.3). Keeper reads only `name` from it. |
| 2 | `GET /server/info` | Aggregated info (server + metrics flag + keys) | — | Object with `serverId`, `name`, `metricsEnabled`, `accessKeyDataLimit`, `accessKeys` (see note below). |
| 3 | `PUT /name` | Rename server | JSON `{"name": "New name"}` | 204 No Content |
| 4 | `GET /access-keys` | List all keys | — | `{"accessKeys": [AccessKey, …]}` (§1.4) |
| 5 | `GET /access-keys/{id}` | Get one key | — | Single `AccessKey` object |
| 6 | `POST /access-keys` | Create key | Optional JSON (see §1.5); empty body also works | New `AccessKey` object (201) |
| 7 | `PUT /access-keys/{id}/name` | Rename key | JSON `{"name": "…"}` (Keeper) — official README also shows form-encoded `-F 'name=albion'`; both are accepted | 204 No Content |
| 8 | `PUT /access-keys/{id}/data-limit` | Set per-key GB limit | JSON `{"limit": {"bytes": <int>}}` | 204 No Content |
| 9 | `DELETE /access-keys/{id}/data-limit` | Remove per-key limit | — | 204 No Content |
| 10 | `DELETE /access-keys/{id}` | Delete key | — | 204 No Content |
| 11 | `GET /metrics/transfer` | Bytes transferred per key | — | `{"bytesTransferredByUserId": {"<id>": <bytes>, …}}` (§1.6) |
| 12 | `PUT /server/access-key-data-limit` | Default limit for ALL keys | JSON `{"limit": {"bytes": <int>}}` | 204 No Content |
| 13 | `DELETE /server/access-key-data-limit` | Remove server-wide default limit | — | 204 No Content |
| 14 | `GET /metrics/enabled` | Is metrics sharing on? | — | `{"metricsEnabled": <bool>}` — see verification note |
| 15 | `PUT /metrics/enabled` | Turn metrics sharing on/off | JSON `{"metricsEnabled": <bool>}` — see verification note | 204 No Content |
| 16 | `GET /metrics/server` *(experimental)* | Detailed server metrics over a time window | Query: `since=<ISO-8601>` | Server + per-key transfer/bandwidth objects — see verification note |

**Verification status:** Endpoints 1, 3–13 are confirmed by **two independent sources each** (Keeper source + official Shadowbox README and/or the `outline-vpn-api-client` docs). Endpoint 2 (`/server/info`) is confirmed by the Outline cheatsheet source and the client library's `Info` model. Endpoints 14–15 are confirmed only through the client library's method names (`check_enabled` / `change_enabled_state`); the exact paths are inferred from the library, **not** seen in the official README — treat as *likely, verify against `api.yml` before shipping*. Endpoint 16 is documented by the client library as **experimental and subject to change** — do not build v1 on it.

**Not verified / do not assume:**
- The full field list of `GET /server` beyond `name`, `serverId`, `metricsEnabled`, `accessKeyDataLimit` (those four are confirmed via the client-library `Server`/`Info` models). Fields such as `version`, `portForNewAccessKeys`, `hostnameForAccessKeys`, `createdTimestampMs` are commonly cited in community code but were **not** confirmed in the sources read for this brief — check `src/shadowbox/api.yml` in the official repo before relying on them.
- `PUT /server/hostname` (change hostname for access keys) and `PUT /server/port-for-new-access-keys` exist in the client library (`change_hostname`, `change_default_port_for_new_keys`) but their exact paths were not verified here.
- There is **no endpoint for key expiry, no endpoint for key "last seen", and no endpoint that returns a key's password/method separately** — the only place password+method appear is inside the `accessUrl` string (§1.8).

### 1.3 Server object (`GET /server`)

```json
{
  "name": "My Server",
  "serverId": "a1b2c3d4-…",
  "metricsEnabled": true,
  "accessKeyDataLimit": { "bytes": 10737418240 },
  "version": "1.12.x",
  "portForNewAccessKeys": 443,
  "hostnameForAccessKeys": "vpn.example.com"
}
```

Field notes:
- `name` — `string`. Display name, settable via `PUT /name`. Empty string is legal; Keeper falls back to the host part of the URL when the name is empty.
- `serverId` — `string` (UUID). Stable server identity.
- `metricsEnabled` — `boolean`. Whether the server shares anonymous metrics with the Outline project. Independent of per-key transfer accounting (transfer metrics work regardless).
- `accessKeyDataLimit` — `{"bytes": <int>}` or `null`. Server-wide default limit applied to new keys.
- `version`, `portForNewAccessKeys`, `hostnameForAccessKeys` — see "not verified" note in §1.2; treat as optional/possibly absent. `hostnameForAccessKeys` is what the server itself uses to build `accessUrl` hostnames when an install hostname was given — relevant to our domain-rewriting feature (§3.5).

### 1.4 AccessKey object

```json
{
  "id": "0",
  "name": "Alice",
  "password": "…",
  "port": 443,
  "method": "chacha20-ietf-poly1305",
  "accessUrl": "ss://…@1.2.3.4:443/?outline=1#Alice",
  "dataLimit": { "bytes": 429496729600 }
}
```

Field notes:
- `id` — `string` in JSON, but numeric in practice (`"0"`, `"1"`, …). Keeper treats it as a string everywhere and sorts numerically via `toLongOrNull()` when sorting by ID. **Do not assume IDs are contiguous** — deleting a key leaves gaps.
- `name` — `string`, may be `""` (empty). Keeper displays `"Key <id>"` when the name is empty.
- `password` — `string`. The Shadowsocks password for this key. Only present on single-key reads/creation responses; the list endpoint in newer server versions returns it too, but Keeper's list model only declares `id`, `accessUrl`, `name` and parses with `ignoreUnknownKeys = true`, so extra fields are silently dropped. **Our app must never log or display the password.**
- `port` — `int`. The Shadowsocks port this key listens on (usually the server's keys port).
- `method` — `string`, e.g. `chacha20-ietf-poly1305`. The AEAD cipher.
- `accessUrl` — `string`. The ready-to-share `ss://` link (§1.8). This is the single most important field: copy/share/QR all use it.
- `dataLimit` — `{"bytes": <int>}` or absent/`null`. Per-key cap. **Keeper does not use this field at all** (its `AccessKey` model omits it) — our app must add it (§3.4).

### 1.5 Creating a key — `POST /access-keys`

- **Empty body works:** `POST /access-keys` with no body creates an unnamed key with a server-generated password and the server's default port. This is exactly what Keeper does (one tap, no dialog).
- **Optional JSON body** (verified via the client library; fields are all optional):

```json
{
  "name": "Alice",
  "password": "custom-password",
  "port": 12345,
  "limit": { "bytes": 1073741824 }
}
```

- Response is `201` with the full `AccessKey` object (§1.4).
- **Auto-naming:** the server does NOT auto-name keys. Keeper shows unnamed keys as "Key 0", "Key 1" purely as a display fallback. For our v1 auto-name requirement ("Key 1/2/3…"), the app must compute the next free number itself and send it in the create body (or rename immediately after creation — see §3.3 for the recommended approach and its race).
- **Creating with a specific ID** is possible in the client library (`create_with_special_id`) but is an unusual operation; v1 does not need it.

### 1.6 Usage / transfer metrics — `GET /metrics/transfer`

```json
{ "bytesTransferredByUserId": { "0": 123456789, "1": 0, "2": 987654321 } }
```

- Keys are access-key IDs as strings; values are **total bytes transferred (up + down combined) since the server started counting**, as `long` integers. There is no per-day / per-month breakdown and no reset endpoint; the counter is cumulative for the life of the key (a key's counter resets only if the key is deleted and recreated).
- A key with no traffic may be **absent** from the map — treat a missing entry as `0`/unknown, not as an error.
- Keeper fetches this in parallel with the key list and merges by ID; if the metrics call fails, it logs the failure and continues with `traffic = null` (rows simply show no usage) rather than failing the whole refresh. **Copy this failure tolerance.**
- Keeper computes a server's total traffic as the **sum of its keys' traffic** and its key count as the **list size** — there is no server-level totals endpoint in v1 scope.
- Display formatting (Keeper, `text/TextFormatter.kt`): decimal units, integer division — `>1 GB` → `"N GB"`, `>1 MB` → `"N MB"`, `>1 kB` → `"N kB"`, else `"N B"`. Note it uses 1000-based units and truncates (no decimals). Our app should show at least one decimal for GB (e.g. `1.2 GB`) — a deliberate improvement, not a copy.

### 1.7 Auth & certificate trust

- **Auth = the URL itself.** The random path segment (`SECRET`) is a bearer credential in the URL. Consequences for our app:
  - The stored Management API URL **is** the password. It must be stored encrypted (EncryptedSharedPreferences / SQLCipher / Android Keystore-backed encryption — see §3.6), never logged, never included in backups in plaintext, never put in a crash report.
  - No `Authorization` header is sent. No login/refresh flow exists. A `401/403`-style failure effectively means "wrong URL/secret" (in practice the server returns `404` for a wrong secret path — the path simply doesn't exist).
- **Certificate trust — two models:**
  1. **Official model (Outline Manager):** pin the certificate by its SHA-256 fingerprint (`certSha256` from the installer JSON). This is the secure option.
  2. **Keeper model:** a per-server `insecure` boolean. When on, the app builds a second HTTP client whose trust manager accepts **any** certificate and whose hostname verifier always returns true. When off, the normal system trust store is used (which will reject the self-signed cert — so in practice Keeper users must tick the box for a standard Outline install).
- **Our v1 recommendation (see §3.6):** offer both — "Trust this certificate" flow that pins the presented cert's SHA-256 on first connect (TOFU, like the official Manager), with a fallback "Allow insecure (trust any cert)" checkbox for servers whose fingerprint can't be obtained. Default to the pinning flow; never silently trust-all.
- **HTTP client notes from Keeper:** Ktor client over OkHttp engine, JSON via kotlinx-serialization with `ignoreUnknownKeys = true` (important — the server adds fields across versions; unknown fields must not break parsing). Timeouts: Keeper has **no explicit timeout** on single-server refresh, but its all-servers refresh wraps each server in a 5-second timeout. Our app should set explicit connect/read timeouts (recommend 10 s connect / 15 s read) so a dead server can't hang the UI.

### 1.8 The `ss://` link format (what the app produces and consumes)

Outline's `accessUrl` is a **SIP002** Shadowsocks URI:

```
ss://<base64url(method:password)>@<host>:<port>/?outline=1#<url-encoded key name>
```

Worked example (from Google's official Dynamic Access Keys doc):

```
ss://Y2hhY2hhMjAtaWV0Zi1wb2x5MTMwNTpleGFtcGxl@outline-server.example.com:8388/?outline=1
```

- `Y2hhY2hhMjAtaWV0Zi1wb2x5MTMwNTpleGFtcGxl` is the URL-safe Base64 (no padding) of `chacha20-ietf-poly1305:example`.
- Only `method:password` is Base64-encoded. **Host and port stay in plain text after `@`.** Never Base64-encode the whole string.
- `/?outline=1` marks the link as Outline-originated (Outline Client recognises it); standard Shadowsocks clients ignore the query.
- `#<name>` is the display tag — the key name, URL-encoded. It does not affect the connection.
- Legacy variant (also seen in the wild): `ss://<base64(method:password@host:port)>#<name>` — the *entire* `method:password@host:port` is encoded. Our parser must accept both; our generator must emit SIP002 only.
- **Domain rewriting (our v1 feature, §3.5):** to replace the host, decode the userinfo, keep `method:password` untouched, and substitute only the part between `@` and `:` with the configured domain. Port, query and fragment are preserved. The server's own `hostnameForAccessKeys` (if set at install time) already does this server-side; our app-side rewrite covers servers installed with a bare IP.
- **QR code:** a QR encoding of the full `ss://` string is what Outline Client scans. v1 generates it on-device from the (rewritten) `accessUrl`; no network needed.

### 1.9 Errors — how they surface

- The API uses plain HTTP status codes; error bodies are JSON like `{"code": "NotFound", "message": "Access key \"999\" not found"}` (confirmed via the client library docs: a missing key yields `404` with that shape).
- Keeper's error handling is deliberately coarse, and it is a good model for v1:
  - Any exception during key refresh → error state: full-screen "check network" message + **Try again** button if the list is empty; if cached keys exist, a toast instead and the stale list stays visible.
  - `SSLException` during add-server → specific "secure connection" error message (this is how the user learns they need the insecure/pinning option); any other exception → generic "check URL" error.
  - Metrics failure is swallowed (see §1.6) — it must never fail the key list.
  - Delete/rename failures are printed to log and the list is re-fetched; the UI does not show a dedicated error (a gap we should close with a toast in v1).
- Recommended v1 error mapping: `SSLException` → "certificate not trusted — use Trust this certificate"; `404` on any call → "wrong Management URL/secret or server removed"; timeout/`IOException` → "server unreachable — check IP/port/network"; `404` on a key operation → "key no longer exists — refresh the list".

---

## Section 2 — Keeper architecture summary (our own words)

Keeper is a small, single-module Android app (Kotlin + Jetpack Compose, Material 3). It is a useful reference for *structure*, not a template to copy: it is deliberately minimal — no data limits, no expiry, no QR, no backup, no per-server domain handling.

### 2.1 Module & package layout

- Single Gradle module `app`, package `org.sirekanyan.outline`, `compileSdk 34`, `minSdk 21`.
- No dependency-injection framework: a hand-rolled service locator in `App.kt` (the `Application` subclass) lazily builds one `OutlineApi`, one SQLDelight database, the DAOs, and the two repositories, exposed via a `Context.app()` extension.
- Dependencies (from `app/build.gradle.kts`): Compose Material 3, **Ktor client (OkHttp engine) + kotlinx-serialization** for networking, **SQLDelight (+ coroutines extensions)** for local storage, Firebase Crashlytics only in the Play flavour. Build flavours: `fdroid` and `play`.
- Source tree under `app/src/main/java/org/sirekanyan/outline/`:
  - `api/` — network layer (`OutlineApi.kt`, `InsecureTrustManager.kt`, `api/model/`).
  - `db/` — DAO wrappers (`KeyDao.kt`, `ServerDao.kt`, `KeyValueDao.kt`, `DebugDao.kt`); SQL in `app/src/main/sqldelight/…/db/model/*.sq`.
  - `repository/` — `ServerRepository.kt`, `KeyRepository.kt` (API + DB coordination).
  - `feature/keys/` — key list UI + state (`KeysContent.kt`, `KeyContent.kt`, `KeysState.kt`, `KeysErrorContent.kt`).
  - `feature/sort/` — sorting (`Sorting.kt`, `SortBottomSheet.kt`).
  - `ui/` — shared UI: `MainTopAppBar.kt`, `DrawerContent.kt`, `AddServerContent.kt`, `KeyBottomSheet.kt`, `AddKeyButton.kt`, `RenameContent.kt` (+ key/server variants), `SearchField.kt`, `SearchState.kt`, `theme/Theme.kt`, `icons/`.
  - `text/` — `TextFormatter.kt` (traffic/count formatting).
  - `ext/` — small extensions (logging, Flow helpers, toasts, string resources).
  - Top level: `MainActivity.kt`, `MainContent.kt`, `MainState.kt`, `Router.kt`, `App.kt`, `Res.kt`, `NotSupportedContent.kt`.

### 2.2 Network layer (`api/OutlineApi.kt`, `api/InsecureTrustManager.kt`)

- One class, `OutlineApi`, owns two Ktor `HttpClient` instances sharing the same JSON config (`ignoreUnknownKeys = true`): a normal client and an "insecure" client built on a custom OkHttp engine.
- The insecure client is configured by installing an `SSLContext` initialised with a trust manager that implements `X509TrustManager` with empty `checkClientTrusted` / `checkServerTrusted` bodies and no accepted issuers, plus a hostname verifier that always returns true (`api/InsecureTrustManager.kt`).
- Every call goes through one private `request(method, server, path, …)` helper that picks the client from `server.insecure` and calls `client.request(server.id + '/' + path)`. Note the design: **the `Server` object itself carries its own base URL as its `id`** — the Management API URL string *is* the server's primary key everywhere (DB, UI, navigation).
- Public operations implemented (exactly these, nothing more): `getServer` (`GET server`, reads `name`), `renameServer` (`PUT name`), `getKeys` (list + metrics merge), `createAccessKey` (`POST access-keys`, empty body), `renameAccessKey` (`PUT access-keys/{id}/name`), `deleteAccessKey` (`DELETE access-keys/{id}`). There is **no** data-limit call, no single-key fetch, no metrics-enabled call, no server-info call.
- `getKeys` does two requests — `GET access-keys` and `GET metrics/transfer` — and joins them in memory by key ID, attaching `traffic: Long?` to each key. The metrics request is wrapped in try/catch returning `null` on any failure (see §1.6).

### 2.3 Data model (`api/model/`)

- `Server(id, insecure, name, traffic: Long?, count: Long?)` — `id` is the full Management API URL; `insecure` is the trust-all flag; `traffic`/`count` are locally cached aggregates (sum of key traffic / number of keys), not server-reported values. Helpers: `getHost()` parses the host out of the URL for display fallback; `getBadgeText(isCount)` formats either the key count or the traffic for the drawer badge.
- `AccessKey(id, accessUrl, name)` — the wire model for the list response; deliberately minimal (no password/port/method/dataLimit fields).
- `Key(server, id, accessUrl, name, traffic: Long?)` — the UI/domain model, combining an `AccessKey` with its server and its merged traffic figure. `defaultName` is `"Key $id"`; `nameOrDefault` returns the real name or that fallback.
- `AccessKeysResponse(accessKeys: List<AccessKey>)`, `TransferMetricsResponse(bytesTransferredByUserId: Map<String, Long>)`, `ServerNameResponse(name)`, `RenameRequest(name)` — thin serializable wrappers, one per endpoint shape.
- Mapping functions convert between API models and DB entities in both directions (`toEntities` / `fromEntities` in `Server.kt` and `Key.kt`).

### 2.4 Local storage (SQLDelight, `app/src/main/sqldelight/`)

Three tables/views, all in one database file (`outline.db`):

- **`ServerEntity`** (`ServerEntity.sq`): `id TEXT PRIMARY KEY` (the Management API URL), `insecure INTEGER (boolean) DEFAULT 0`, `name TEXT DEFAULT ''`, `traffic INTEGER NULL`, `count INTEGER NULL`. Query `selectAll` orders by `lower(name), id`. Writes are `INSERT OR REPLACE`; delete cascades to that server's keys in a transaction (`ServerDao.deleteUrl`).
- **`KeyEntity`** (`KeyEntity.sq`): `serverId TEXT, id TEXT, url TEXT, name TEXT, traffic INTEGER NULL`, composite primary key `(serverId, id)`. Refresh is a **full replace inside a transaction**: `deleteKeys(serverId)` then insert all fetched keys (`KeyDao.update`). A `KeyWithServerEntity` view joins keys to their server row so the global search can show the server name alongside each key. `selectAllKeys` does `WHERE name LIKE ? LIMIT 200` — note: search matches **name only**, and is capped at 200 rows.
- **`KeyValueEntity`** (`KeyValueEntity.sq`): generic `id TEXT PRIMARY KEY, content TEXT` key/value table. Keeper uses it only to persist the chosen sort order (key `"Sorting"`). This is the pattern to reuse for our app's small preferences (theme, language, last server).
- Migrations (`migrations/1.sqm`–`3.sqm`) show the schema evolving: migration 1 added the `insecure` column and the key/value table; migration 3 added the `count` column and rebuilt the join view. Lesson: keep migrations additive and versioned from day one — our v1 schema should already include the columns Keeper added later (expiry, data limit, share domain), rather than migrating into them.
- **Caching strategy:** the DB is the single source of truth for the UI (all lists are `Flow`s observed from SQLDelight). Network refresh writes into the DB; the UI never renders network objects directly. Consequence: the app works offline showing the last-known list, and a failed refresh never blanks the screen.

### 2.5 Screens & navigation (`MainContent.kt`, `MainState.kt`, `Router.kt`)

- Navigation is a tiny hand-rolled router: a `Page` sealed class with two states — `HelloPage` (the "all keys" home) and `SelectedPage(server)` (one server's key list) — plus a `Dialog` sealed class for `AddServerDialog`, `RenameServerDialog`, `RenameKeyDialog`, `DeleteKeyDialog`, `DeleteServerDialog`, `AboutDialog`. A `ModalNavigationDrawer` wraps everything.
- **Drawer (server list)** (`ui/DrawerContent.kt`): app name + a totals badge at the top (tap toggles between total traffic and total key count across all servers), then one row per server (name + per-server badge: traffic or count, same toggle), then "Add server", then (if any server exists) "All keys", then About / (debug-only) Reset. Opening the drawer triggers a background refresh of all servers' names.
- **Home / All keys** (`HelloPage`): a single merged list of *all* keys from *all* servers, each row showing its server name as a second line. Empty state is a centred "Add server" button. Top bar: sort + search actions, overflow menu with **Update** (refresh all).
- **Server page** (`SelectedPage`): that server's keys only. Top bar: sort action, overflow menu with Rename server / Delete server. Entering the page auto-refreshes that server's keys (loading spinner if the list is empty, thin progress bar at the top if cached keys exist).
- **Key row** (`feature/keys/KeyContent.kt`): one line, name left (single line, ellipsis), usage right in small secondary-coloured text (`formatTraffic`). Minimum row height 56 dp (72 dp on the home page where the server name is a second line). Tapping a row opens the key bottom sheet. A key being deleted is shown at 50% opacity until the operation completes.
- **Sorting** (`feature/sort/Sorting.kt`): three modes — by ID (numeric), by name (empty names first, then case-insensitive, then ID), by traffic (descending, then ID). **Default is by traffic.** The choice persists in the key/value table. Sorting happens in-memory on a background dispatcher after the DB flow emits.
- **Search** (`ui/SearchState.kt`, `ui/SearchField.kt`): a top-bar search mode that replaces the title with a text field; typing filters the global key list by **name substring** (`LIKE %query%` in SQL). Back closes search and clears the query. There is no search-by-link and no per-server search.
- **Key bottom sheet** (`ui/KeyBottomSheet.kt`): opened by tapping a key row; title is the key name; four rows — **Copy** (copies `accessUrl` to clipboard + "Copied" toast), **Share** (system `ACTION_SEND` text share of the `accessUrl`), **Edit** (opens rename dialog), **Delete** (opens confirm dialog). The sheet hides itself before firing the action.
- **Add key (FAB)** (`ui/AddKeyButton.kt`): an extended floating action button ("Add key" + plus icon) visible only on a server page when the list is idle; while creating it shows a spinner. One tap → `POST /access-keys` → refresh list. No name prompt, no options — this is the core speed insight: **issuing a key is a single tap, zero typing**.
- **Add server** (`ui/AddServerContent.kt`): a dialog with a URL text field (placeholder `https://xx.xx.xx.xx:xxx/xxxxx`, URI keyboard, Done = submit), an "Allow insecure connections" checkbox, and an Add button. On submit it calls `updateServer` — i.e. it validates by immediately doing `GET /server`; on success it saves and navigates to the new server page; on `SSLException` it shows a "secure connection" error, on anything else a "check URL" error. Pasting an `ss://` link shows a "not supported" notice instead (Keeper refuses to add a server from a key link).
- **Rename dialogs** (`ui/RenameContent.kt`, `RenameKeyContent.kt`, `RenameServerContent.kt`): a text field pre-filled with the current name (placeholder = the `Key <id>` default for keys), Save → API rename → refresh list. Rename is server-persisted, so it survives reinstall.
- **Delete flows** (`MainState.kt`): delete key → API delete → refresh that server's keys (row fades while in flight); delete server → local DB delete only (keys cascade), no server-side call exists, returns to home and opens the drawer.
- **Refresh behaviour** (`MainState.kt`): `refreshCurrentKeys` (one server, optional loading state) and `refreshAllKeys` (all servers in parallel, each with a 5-second timeout; failures are counted and reported once as a pluralised "N servers failed to update" toast). Errors when the list is empty → full-screen error + Retry; errors with cached data → toast only.
- **Theme** (`ui/theme/Theme.kt`): Material 3, follows the system dark/light setting; on Android 12+ uses dynamic (wallpaper-derived) colours, otherwise fixed teal schemes (dark primary `#43DDBE`, light primary `#006B5A`, seed `#59EECE`). No in-app theme switcher.

### 2.6 What Keeper deliberately does NOT do (gaps that shape our v1)

1. No per-key data limit (no `data-limit` API use; the field isn't even parsed).
2. No expiry of any kind (the API has none; nothing is tracked locally either).
3. No QR code.
4. No backup/restore/export of servers.
5. No per-server share domain / hostname rewriting — the `accessUrl` is passed through byte-for-byte, so customers always get the raw IP host.
6. No certificate pinning — only trust-all or system-trust; the `certSha256` the installer prints is never used.
7. No auto-naming on create (relies on the `"Key <id>"` display fallback).
8. Search is name-substring only, global, capped at 200 rows; no search by pasted `ss://` link, no per-server search.
9. No usage-vs-limit display (no progress bar, no "used X of Y GB").
10. No language selection (system locale only); no Burmese strings.
11. No in-app theme choice (system only); no custom accent.
12. Delete/rename failures are silent (logged only).

---

## Section 3 — Implementation plan for OUR app v1 (KHP Outline Manager)

### 3.1 Identity & tech choices

- **Package name:** `com.khp.outline.manager` (applicationId; Play listing "KHP Outline Manager").
- **Language/framework:** Kotlin, Jetpack Compose + Material 3, single `app` module — same proven stack as Keeper, so the reference maps 1:1. `minSdk 26` (lets us use `java.time` and modern security APIs without desugaring workarounds; covers effectively all devices in use), `targetSdk 34`, `compileSdk 34`.
- **Networking:** Ktor client + OkHttp engine + kotlinx-serialization (`ignoreUnknownKeys = true`), exactly the Keeper pattern — it is small, well-understood, and handles the self-signed-cert client switch cleanly. Alternative (Retrofit + OkHttp) is equally fine; pick Ktor to stay closest to the verified reference.
- **Storage:** SQLDelight (same as Keeper) **or** Room. Recommendation: **SQLDelight** — the reference schema (`.sq` files) ports almost verbatim, migrations are plain SQL, and the `Flow`-from-query pattern already fits the cache-first UI. If the team is more fluent in Room, Room is acceptable; the table shapes in §3.6 are the contract either way.
- **No DI framework for v1:** hand-rolled lazy service locator in the `Application` class (Keeper's `App.kt` pattern). Add Hilt only if the codebase outgrows it.
- **No Firebase/Crashlytics in v1** (keep the app dependency-free and offline-first); add later if wanted.

### 3.2 Module / file layout (proposed)

```
app/src/main/java/com/khp/outline/manager/
├── App.kt                      # Application; lazy service locator (api, db, repos, prefs)
├── MainActivity.kt             # single activity, Compose entry
├── Router.kt                   # Page/Dialog sealed classes + drawer state
├── MainState.kt                # screen state, refresh/create/delete orchestration
├── MainContent.kt              # drawer + pages + top bars + FAB + sheets wiring
├── api/
│   ├── OutlineApi.kt           # Ktor client(s), request() helper, all endpoint calls
│   ├── CertTrust.kt            # TrustManager implementations: pinned (TOFU) + trust-all fallback
│   └── model/
│       ├── AccessKey.kt        # id, accessUrl, name, dataLimit
│       ├── AccessKeysResponse.kt
│       ├── Key.kt              # domain model: server + id + accessUrl + name + traffic + dataLimit
│       ├── Server.kt           # id(=apiUrl), insecure, certSha256?, name, traffic, count, shareDomain
│       ├── ServerNameResponse.kt
│       ├── TransferMetricsResponse.kt
│       ├── RenameRequest.kt    # {"name": …}
│       └── DataLimitRequest.kt # {"limit": {"bytes": …}}
├── db/
│   ├── KeyDao.kt  ServerDao.kt  PrefsDao.kt
│   └── (SQLDelight .sq files — see §3.6)
├── repository/
│   ├── KeyRepository.kt        # observe/update/create/rename/delete/limit/expiry bookkeeping
│   └── ServerRepository.kt     # observe/update/rename/delete, per-server totals
├── domain/
│   ├── SsLink.kt               # parse/build/rewrite ss:// links (SIP002 + legacy), extract method/password/host/port/tag
│   ├── UsageFormat.kt          # bytes → "1.2 GB" etc.; limit progress (used/limit)
│   └── BackupCodec.kt          # export/import JSON (de)serialisation + validation
├── feature/
│   ├── keys/                   # KeysContent, KeyRow, KeysState, KeysErrorContent
│   ├── sort/                   # Sorting (traffic default), SortBottomSheet
│   └── server/                 # ServerList (drawer rows), AddServerContent, ServerSettingsContent
├── ui/
│   ├── KeyBottomSheet.kt       # Copy / Share / QR / Edit / Set limit / Set expiry / Delete
│   ├── QrDialog.kt             # QR of (rewritten) accessUrl
│   ├── AddKeyButton.kt         # extended FAB
│   ├── SearchField.kt  SearchState.kt
│   ├── RenameContent.kt  RenameKeyContent.kt  RenameServerContent.kt
│   ├── DataLimitContent.kt     # GB picker dialog
│   ├── ExpiryContent.kt        # date picker dialog
│   ├── DrawerContent.kt
│   ├── BackupContent.kt        # export / import screens
│   └── theme/Theme.kt          # dark-first, lime/green accent (§3.8)
└── text/  (or inside domain/)  # string formatting helpers
app/src/main/res/
├── values/strings.xml          # English
├── values-my/strings.xml       # Burmese (default/first — §3.8)
├── values-night/… / xml/…      # theme resources as needed
└── drawable/…                  # app icon (KHP mark)
```

### 3.3 V1 feature list mapped to API calls

| # | V1 feature | API / local work | Notes |
|---|---|---|---|
| 1 | Add server via Management API URL + key | `GET /server` as the validation call; store URL + flags locally. Parse pasted input: accept a bare `https://IP:PORT/SECRET` URL **or** the installer's JSON `{"apiUrl": "…", "certSha256": "…"}` — if JSON is pasted, extract both fields and store the fingerprint for pinning. | Keeper's flow, extended with JSON paste + fingerprint capture. On `SSLException` offer the trust options inline (§1.7). Reject `ss://` pastes with a clear message (a key link is not a server). |
| 2 | Server list (multi-server) | Local DB `selectAll` (ordered by name); background `GET /server` per server to refresh names. | Drawer list, Keeper-style, with per-server badge (key count / total traffic, tap to toggle). |
| 3 | Key list per server; slim rows (name + used GB); sorted by usage | `GET /access-keys` + `GET /metrics/transfer`, merged by ID; sort `TRAFFIC` descending as the default (Keeper's `Sorting`). | Row: name (1 line, ellipsis) + right-aligned usage. If a limit is set, show `used / limit` and a thin progress bar (§3.4). |
| 4 | One-tap Add key, auto-name "Key 1/2/3…" | `POST /access-keys` with body `{"name": "Key N"}`. | Compute N = (max numeric suffix among existing key names matching `Key \d+`, else max key id) + 1. **Race note:** two rapid taps could compute the same N — mitigate by disabling the FAB until the refresh returns (Keeper already does this with `isFabLoading`) and by falling back to renaming after create if a duplicate name is detected. Naming is sent in the create body so the name is correct from birth — better than Keeper's display-only fallback. |
| 5 | Key bottom sheet: Copy, Share, Edit rename, Delete | Copy → clipboard (`accessUrl` **after** domain rewrite, §3.5). Share → `ACTION_SEND` text. Rename → `PUT /access-keys/{id}/name` + refresh. Delete → confirm dialog → `DELETE /access-keys/{id}` + refresh. | Plus our additions in the same sheet: QR, Set limit, Set expiry (features 7 & 12). |
| 6 | Refresh button reloads list + usage | Re-run `GET /access-keys` + `GET /metrics/transfer`; rewrite the local key table in one transaction; recompute server totals. | Place a visible Refresh action in the top bar (Keeper hides "Update" in the overflow menu on home and has no per-server refresh button — our brief explicitly wants a prominent one). Pull-to-refresh on the list as a second trigger. Per-server refresh on entering the page (Keeper behaviour) stays. |
| 7 | Per-key GB limit (API data-limit) + expiry tracked in-app | Limit: `PUT /access-keys/{id}/data-limit` `{"limit":{"bytes": GB*1_000_000_000}}`, remove with `DELETE …/data-limit`. Read back via the key's `dataLimit` field on list. Expiry: **no API** — store `expiresAtEpochMs` locally per key; on refresh, flag expired/expiring keys in the UI (badge + filter). | Units: the API takes **bytes**; the UI takes GB. Use decimal GB (1 GB = 10^9 bytes) to match the existing sales pricing (400 GB / 1000 GB / 1500 GB tiers) — document the choice; do not mix with GiB. Warn before a key hits its limit (usage ≥ 90% → amber; ≥ 100% → red; the server enforces the cap itself once reached). |
| 8 | Search by name and by pasted link | Name: SQL `LIKE %query%` over the global key list (Keeper behaviour, keep the 200-row cap). Pasted link: if the query parses as an `ss://` URL, decode it and match the key by (host, port, password-hash/method) — or simply by exact `accessUrl` equality after normalising — and jump to that key's server page with the row highlighted. | Add a "paste link" affordance in the search field (clipboard button). Never store the pasted password in search history. |
| 9 | Per-server domain share address | **Local-only rewrite** of the `accessUrl` host (§1.8, §3.5). Setting lives on the server row; applies to Copy, Share and QR. | Never send the rewritten link to the API, never store it as the key's URL — the stored `accessUrl` stays exactly as the server issued it; rewriting is a pure display/share transform. |
| 10 | Backup / restore export / import | Local only — no API. Export: JSON file (servers + per-key local metadata: expiry, share domain, custom names already on the server) via system share/save. Import: parse, validate, insert; re-validate each server with `GET /server` after import. | **Security:** the file contains Management API URLs = full admin credentials. Export must warn the user, and offer an encrypted export (password-based, e.g. AES-GCM with a user passphrase) as the default; plaintext export only behind an explicit warning. Import of a plaintext file warns likewise. |
| 11 | Burmese + English UI (Burmese first) | `values-my/strings.xml` as the primary strings file; `values/strings.xml` English fallback; in-app language switcher stored in the prefs table (do not rely on system locale alone). | All user-visible strings go through resources from day one — no hardcoded Burmese or English in composables. Dates/numbers: Burmese locale formatting for the Burmese UI. |
| 12 | QR code per key | Local generation from the (rewritten) `accessUrl` (ZXing `BarcodeEncoder` or equivalent; no network). | Show in the key sheet / a dialog, large enough to scan from another phone; include the key name + server name as a caption. White quiet-zone background even in dark theme (QR scanners need contrast). |
| 13 | Dark theme, lime/green accent | Material 3 `darkColorScheme` as the **default** (dark-first), light scheme available in settings; fixed lime/green accent — do **not** use dynamic/wallpaper colours (Keeper does; we want a consistent brand). | Suggested palette: primary lime `#A3E635` / `#84CC16` family on near-black `#121212` surfaces; verify contrast for body text (≥ 4.5:1). Keep Keeper's teal as a reference of what *not* to copy — ours is lime/green per the brief. |

### 3.4 Data-limit & expiry design (new vs Keeper)

- **Limit (server-enforced):** `dataLimit.bytes` is read from `GET /access-keys` on every refresh and cached in `KeyEntity`. The row shows `used GB / limit GB` + progress. Setting a limit: dialog with presets (e.g. 50 / 100 / 200 / 400 / 1000 / 1500 GB — match the sales tiers) + custom input; `PUT …/data-limit`; clearing: `DELETE …/data-limit` (confirm, since it removes the cap). Server-wide default limit (`PUT /server/access-key-data-limit`) is **out of v1 scope** — note it as a v1.1 candidate (it changes behaviour for every key at once and is easy to mis-tap).
- **Expiry (app-enforced only):** the Outline API has no expiry concept. Store `expiresAtEpochMs` (nullable) per key in `KeyEntity`. Setting: date picker (presets: +1 month / +2 months / +3 months from today, matching the sales tiers, + custom date). Display: "expires 12 Jan 2027" under the name, or "expired" in red. Behaviour on expiry: the app **does not** auto-delete (deletion is destructive and the API has no undo) — it flags the key and offers a one-tap Delete from the expired filter. A daily local check (WorkManager or on-app-open scan) surfaces an "N keys expired" summary. If the key is renamed/deleted on the server, the local expiry row must be cleaned up on the next refresh (keys are full-replaced per refresh, so orphan metadata must be pruned in the same transaction — keyed by `(serverId, keyId)`).

### 3.5 Domain share-address rewriting (new vs Keeper)

- Per-server setting `shareDomain` (nullable text, e.g. `sg-…premiumx.giize.com`), edited in Server settings; validated as a bare hostname (no scheme, no port, no path).
- Rewrite function (pure, unit-tested): parse the stored `accessUrl` as SIP002 (`ss://<b64url(method:password)>@<host>:<port>[/…][#…]`); if it parses, return the same string with `<host>` replaced by `shareDomain`; if it does not parse (legacy whole-string Base64 form), decode → extract method/password/host/port → re-emit as SIP002 with the new host. If `shareDomain` is empty, return the original untouched.
- The rewrite applies at the **share boundary only** (Copy / Share / QR). The key list, the DB, and every API call use the original server-issued URL.
- Edge cases: IPv6 hosts (bracketed) — only rewrite when the original host is not already the configured domain; never rewrite the port; preserve `?outline=1` and the `#name` fragment; if the key name contains characters needing URL-encoding, encode the fragment when re-emitting.

### 3.6 Local storage schema (v1, SQLDelight)

```sql
CREATE TABLE ServerEntity (
  id TEXT NOT NULL PRIMARY KEY,          -- full Management API URL (the credential)
  insecure INTEGER NOT NULL DEFAULT 0,   -- trust-any-cert fallback
  certSha256 TEXT,                       -- pinned cert fingerprint (TOFU), NULL if not pinned
  shareDomain TEXT,                      -- per-server domain for ss:// rewriting, NULL = use IP
  name TEXT NOT NULL DEFAULT '',
  traffic INTEGER,                       -- cached sum of key traffic
  count INTEGER                          -- cached key count
);

CREATE TABLE KeyEntity (
  serverId TEXT NOT NULL,
  id TEXT NOT NULL,
  url TEXT NOT NULL,                     -- server-issued accessUrl, verbatim
  name TEXT NOT NULL,
  traffic INTEGER,                       -- last-known bytes (NULL = unknown)
  dataLimitBytes INTEGER,                -- from API dataLimit.bytes, NULL = no limit
  expiresAtEpochMs INTEGER,              -- app-side expiry, NULL = none
  PRIMARY KEY (serverId, id)
);

CREATE TABLE KeyValueEntity (            -- generic prefs (sort order, theme, language)
  id TEXT NOT NULL PRIMARY KEY,
  content TEXT
);
```

- **Credential storage warning:** `ServerEntity.id` *is* the admin credential. v1 must encrypt the database or at minimum the `id` column (SQLCipher, or EncryptedSharedPreferences for the URLs with the DB holding opaque references). This is a v1 security requirement, not a nice-to-have. Never write the URL to logs, crash reports, or the backup file in plaintext (see §3.3 #10).
- Refresh replaces a server's keys in one transaction and prunes orphaned local metadata (expiry rows for keys that no longer exist on the server) in the same transaction.
- Keep Keeper's `KeyWithServerEntity` join view for the global search list.

### 3.7 Screens & flow (v1, building on Keeper's proven flow)

1. **Home (All keys)** — merged list across servers (name + server + usage), sort + search in the top bar, **Refresh** as a visible top-bar action, drawer for servers. Empty state → "Add server".
2. **Server page** — that server's keys, slim rows (name + used/limit GB + progress), FAB "Add key" (one tap, auto-named), overflow: server settings (rename, share domain, cert trust, delete server).
3. **Key bottom sheet** — Copy / Share / **QR** / Edit name / **Set limit** / **Set expiry** / Delete. This is the operator's workhorse: every key action lives here, reachable in two taps from anywhere.
4. **Add server** — URL-or-JSON paste field, trust section (pin this certificate / allow insecure), Add → validate via `GET /server` → land on the server page. Errors mapped per §1.9.
5. **Search** — name substring + pasted-`ss://` lookup (§3.3 #8).
6. **Settings** — language (Burmese/English), theme (Dark/Light/System), backup export/import, about. Keep it to one screen.
7. **Fast-issue path (the UX that matters):** server page → tap FAB → key appears at the top of the list (sorted by usage, a fresh key has 0 usage so it sorts last — **fix this**: after creation, flash/highlight the new row and scroll to it; optionally pin newly created keys at the top for 10 seconds) → tap the key → Copy. Target: key-in-hand in under 5 seconds and 3 taps. Keeper's one-tap create is the model; the highlight-after-create is our fix for its "where did my new key go?" papercut.

### 3.8 Theming & language

- Dark theme default; lime/green accent (`#A3E635` primary on `#121212`-ish background, or the `#84CC16` family — pick one, document it, use it consistently for FAB, progress, badges, links). Light theme offered but not the default. No dynamic/wallpaper colours.
- Burmese first: default locale `my` when the device is Burmese or on first run (confirm with the user in-app, don't guess silently); English as the second option; in-app switcher, no restart required (recompose with the new locale).

### 3.9 What Keeper does NOT do that we must add ourselves (checklist)

- [ ] Per-key data limit — API `PUT/DELETE …/data-limit`, `dataLimit` parsing, used/limit UI.
- [ ] Per-key expiry — local-only, date picker, expired/expiring flags, prune-on-refresh.
- [ ] Domain share-address rewriting of `ss://` links (§3.5).
- [ ] Backup / restore export / import, with encrypted-export default (§3.3 #10).
- [ ] QR code per key (on-device generation, dark-theme-safe rendering).
- [ ] Burmese strings + in-app language switcher (Burmese first).
- [ ] Prominent Refresh button (+ pull-to-refresh), not hidden in an overflow menu.
- [ ] Search by pasted `ss://` link (decode → match → jump to key).
- [ ] Certificate pinning (TOFU with `certSha256`) instead of trust-all-only.
- [ ] Auto-naming on create ("Key 1/2/3…", sent in the create body).
- [ ] Error toasts for failed rename/delete (Keeper fails silently).
- [ ] New-key highlight/scroll after creation.
- [ ] Credential protection: encrypted storage of Management API URLs; no secrets in logs/backups.
- [ ] Explicit network timeouts (Keeper has none on single-server refresh).

### 3.10 Suggested build order

1. **Milestone 1 — core:** API client (endpoints 1, 4, 6, 7, 10, 11) + trust options + DB schema + server list + key list + FAB create + bottom sheet (Copy/Share/Edit/Delete) + refresh. This is Keeper parity.
2. **Milestone 2 — operator features:** data limits, expiry, domain rewrite, search-by-link, new-key highlight.
3. **Milestone 3 — polish & safety:** QR, Burmese/English, dark lime theme, backup/restore (encrypted), cert pinning UI, error toasts, timeouts.

### 3.11 Sources

- Outline Keeper source (read-only study copy): `app/src/main/java/org/sirekanyan/outline/api/OutlineApi.kt`, `api/InsecureTrustManager.kt`, `api/model/*.kt`, `repository/*.kt`, `db/*.kt`, `feature/keys/*`, `feature/sort/Sorting.kt`, `ui/*.kt`, `text/TextFormatter.kt`, `MainState.kt`, `MainContent.kt`, `App.kt`, `Router.kt`, `app/src/main/sqldelight/**/*.sq`, `app/build.gradle.kts`.
- Official Shadowbox README: `https://github.com/OutlineFoundation/outline-server/blob/HEAD/src/shadowbox/README.md` (also mirrored at `github.com/unredacted/outline-server`).
- `outline-vpn-api-client` docs: `https://outline-vpn-api-client.readthedocs.io/en/latest/usage/` and `/api/models/`.
- Google Developers, "Dynamic Access Keys": `https://developers.google.com/outline/docs/guides/service-providers/dynamic-access-keys` (ss:// SIP002 example).
- Outline docs site: `https://getoutline.org`.

---

## Verification gaps (things this brief could NOT confirm)

1. **Exact paths for metrics on/off** (`GET/PUT /metrics/enabled`): inferred from the client library only. Verify against `src/shadowbox/api.yml` in the official repo before implementing.
2. **Full `GET /server` field list** (`version`, `portForNewAccessKeys`, `hostnameForAccessKeys`, `createdTimestampMs`): only `name`, `serverId`, `metricsEnabled`, `accessKeyDataLimit` were confirmed. Check `api.yml`.
3. **Hostname/port-for-new-keys endpoints** (`PUT /server/hostname`, `PUT /server/port-for-new-access-keys`): known to exist via the client library, exact paths unverified — not needed for v1.
4. **Experimental `GET /metrics/server`**: documented as experimental; response shape only partially reviewed. Do not use in v1.
5. **Rename via form-encoded body** (`-F 'name=…'`) vs JSON: both are cited; Keeper uses JSON successfully, so JSON is the safe choice. Form encoding is a fallback, not a requirement.
6. **Whether `GET /access-keys` (list) returns `password`/`port`/`method` on current server versions**: Keeper's model omits them and the app works without them. If v1 ever needs the password separately (it should not — the `accessUrl` carries it), fetch the single key via `GET /access-keys/{id}`.
