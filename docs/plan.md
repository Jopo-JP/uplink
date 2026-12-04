# Uplink – Project Plan (v2)

> Source of truth for scope and decisions. Agreed with the maintainer on 2026-12-02 after a
> grilling session and two external review rounds. Individual decisions are recorded as ADRs in
> [`docs/adr/`](adr/). Change this file (and add/supersede an ADR) when a decision changes.

## 0. Status & next steps

**Current state (2026-12-03):** repository [`Jopo-JP/uplink`](https://github.com/Jopo-JP/uplink)
is public. Initial commits are on `main`; ruleset "Protect main" requires a PR, rebase merge,
linear history and the `ci-ok` check. Labels, milestones M0–M6 and 36 issues exist. Roadmap ideas live in the GitHub Project
[Uplink Roadmap](https://github.com/users/Jopo-JP/projects/3) (field `Category`). Private
vulnerability reporting is on; CI verified on PR #37.

**M0 Foundation is complete.** Renovate (Mend, Community plan, interactive mode) is active;
there is no onboarding PR because `renovate.json` already exists.

**M1 Architecture PoC is complete** (2026-12-03): build with Stonecutter 0.10 and per-loader
scripts (#4, ADR 0002), Spotless for `common/` (#5), lifecycle on the logical server (#6),
embedded JDK HTTP server with `GET /api/v1/health` (#7), `/uplink` command with Uplink's own
permission check (#8), dedicated-server smoke tests for all four targets in CI and CodeQL
`java-kotlin` (#9). Singleplayer checklist (#10) passed on 1.20.1 Forge with the Mojang
launcher; the other targets are covered by CI on dedicated servers and get the full checklist
before the first release. Automating the integrated-server checks: #49.

**v0.1.0** is released on GitHub (M1 state, not on Modrinth/CurseForge).

**M2 Vertical slice is complete** (2026-12-03). The maintainer logged in with `/uplink link` in a
real client and saw live TPS in the browser. Done: config file `config/uplink.json` with schema version,
migrations and per-setting fallback (#11, [docs/configuration.md](configuration.md)), instance key
with HKDF-derived purpose keys, HMAC secret hashing and the key fingerprint check (#12). Until
SQLite arrives in M4, credentials are stored in a small file store in `<world>/uplink/` behind a
store interface (with #15). OpenAPI conventions and contract tests against the spec, SSE contract
draft in `api/sse.md` (#13). TPS/MSPT from tick hooks on every loader, `GET /api/v1/server/tick`
(player access, so 401 until #16) and TPS in `/uplink status` (#14); spark as optional source:
#55. Roles and admin grant: `RoleAuthorizer` (player = authenticated, admin = OP 4 + grant),
`/uplink admin grant|revoke|list`, grants in `<world>/uplink/admins.json` written off the server
thread ([docs/permissions.md](permissions.md)), request guards: Host validation, CSRF (Origin +
`X-Uplink-CSRF`), CORS off, `web.publicUrl` and `web.trustedProxies` (#16). Sessions (part of
#15): fixed pipeline guard -> authenticator -> authorizer, `<world>/uplink/credentials.json` with HMAC
hashes and key fingerprint check, 30 d absolute / 7 d idle, new ID on role change,
`GET`/`DELETE /api/v1/session`, `/uplink sessions`. Login by code: `POST /api/v1/login/challenges`
and `/session`, `/uplink link`, one use per code, player lockout and IP/global limits (#15).
SSE: `GET /api/v1/events` with `server.tick` every second, one writer per stream, re-authorization
before every event and once per second without session side effects, bounded queues, 10 s write
timeout, 64/4 stream limits ([api/sse.md](../api/sse.md), #17). Web UI scaffold in `web/` (React,
Vite, TypeScript, Tailwind, shadcn/ui defaults, i18next, client generated from the spec): login
by code and live TPS via SSE; `web` CI job and CodeQL `javascript-typescript` (part of #18). The
visual identity is deliberately deferred to M3. The mod serves the UI from the jar (`uplink-web/`,
built by Gradle via pnpm): gzip, immutable caching for hashed assets, `index.html` fallback for
client-side routes, strict self-only CSP (#18).

**M3 Dashboard is complete** (2026-12-04):
- Paused singleplayer time no longer counts as lost TPS (#65).
- All MVP metrics via API, events and `/uplink status`: server overview, admin-only mod list,
  players with ping, chunks/entities/tick time per dimension, JVM memory and CPU (#19).
- Base design (#21): app shell with health verdict, navigation (bottom tab bar on phones), health
  model with one state and reason per area, one shared event stream, status colours as theme
  tokens; checked on phone, tablet and desktop.
- API tokens (#23): `uplink_<id>_<secret>`, HMAC in the shared credential store
  (`credentials.json`), `Authorization: Bearer` only, scope `server:read`, `/uplink token`, token
  management in the API and web UI; router path parameters.
- Personal settings (#22): theme and start page per player (`settings.json`); language, time axis
  and pinned charts follow with i18n and history.
- i18n setup (#24); Playwright E2E against `DevApiServer`, the real API with simulated data (#25).
- Moved: the visual direction (#20) to M5, compared there as theme variants with more real data
  (see `web/.impeccable/surfaces/src-app-tsx.md`). Backlog: spark as a TPS source (#55); it
  measures with tick hooks as well and only ships a SNAPSHOT API.

**M4 History** (2026-12-04). Done: SQLite driver decision and packaging (ADR 0014; spike green
on all four targets) and the history database (#26): `<world>/uplink/history.db` in WAL mode, one
writer thread with a bounded, non-blocking queue, separate read connection, ordered migrations in
transactions, newer schemas left untouched, failures (driver, broken file, 5 write errors in a
row) disable the history only, `history.enabled` setting, status in `/uplink status`. Metric model
(#27): series definitions with type, unit, source and bounded labels (`Metrics`), mergeable
gauge/counter (with resets)/histogram aggregates, bucket schema `TICK_MS_V1`, percentiles
interpolated in buckets, explicit conversion between bucket schemas. Recording (part of #28):
every active second (pauses skipped) the MVP series go into tier 0 together with the persisted
runtime; a 1-minute in-memory bucket is merged into the 1 min/1 h/1 d tiers (partial buckets on
stop, merged after the next start); retention prunes by runtime; schema v2 with `sessions`,
`series`, `samples`; `/uplink status` shows the recorded runtime.

History API (#28): `GET /api/v1/history/series` lists the recorded series, resolutions and
runtime; `GET /api/v1/history?series=…` returns one series' buckets on the runtime axis (with
UTC time), choosing the finest resolution that covers the range (at most 1500 points, 5000 when
requested explicitly); gauges as count/mean/min/max, counters as delta/rate, histograms with
p50/p95/p99. Player access and the `server:read` token scope; 503 when the history is off. The
dev server records a real history from its simulated ticks. Storage budget (#29):
`history.maxSizeMb` (default 1024, 0 = no limit), checked once per minute on the writer thread;
warning at 80 %, over the budget the oldest buckets of the finest non-empty tier are deleted
in quarter steps down to 90 % (at most 20 steps per check, the coarsest tier is never thinned),
recorded in the `thinning` table (schema v3); automatic resolution falls back to coarser tiers
where fine buckets are gone; size and thinned buckets in `/uplink status`. Online backup (#30):
`/uplink history backup` (admins) copies the database with SQLite's online backup on its own
thread to `<world>/uplink/backups/` (temporary file, atomic rename, newest three kept); world +
`config/uplink/instance.key` documented as one restore unit, with restore steps.

**M4 History is complete.** Charts for the history follow with the chart library choice (#33,
M5).

**M5 Flux Networks is in progress.** Done: integration framework in `common` (detection by mod
id and tested versions, adapters loaded by class name only after detection, every call guarded:
`Exception`/`LinkageError` disable only that integration, `VirtualMachineError` propagates) and
the Flux Networks 7.2.1.15 adapter on Forge 1.20.1 (#31): networks with owner, members,
security and statistics copied on the server thread once per second; status in `/uplink
status`; smoke test with the real Flux jar (pinned by hash). [docs/integrations.md](integrations.md)
lists tested versions.

Visibility (#32): owners and members see their networks, every player sees public networks
(marked as public), blocked players never see a network, Uplink admins see all (maintainer's
decision, 2026-12-04); `GET /api/v1/integrations` and `GET /api/v1/integrations/flux/networks`
(players only; token access undecided); the dev server simulates three Flux networks.

Flux series (part of #33): energy input, output and stored per network in the history; the
history API applies the network visibility to them (403, filtered series list, tokens none).

Flux UI (#33): chart library **uPlot** (ADR 0015: 23 KB vs. 126 KB gzip for Recharts, canvas for
thousands of points); `RuntimeChart` with crosshair tooltip, legend, table view and validated
series colors on the runtime axis; Flux page (nav entry only while the integration is active)
with visible networks, live energy and per-network history (energy flow, stored energy,
1 h/24 h/7 d/30 d of runtime). **M5 is complete apart from the dashboard variants (#20).**

Open next steps, in order:

1. [ ] Dashboard variants (#20) when the maintainer says go.

GitHub Pages (source: Actions) is enabled together with the docs deploy workflow in M6.

Deferred to the milestone that introduces the code:
- M6: Pages deploy workflow for the Zudoku site.

## 1. Goal & scope

- **Uplink** is a Minecraft mod that provides a **browser dashboard** (desktop, tablet, phone) for
  a Minecraft server plus an **HTTP API** for external access.
- First users: the maintainer's own server (modpack *Star Technology*, Forge 1.20.1) and a friend.
  Later: general use in other modpacks and on larger servers with many players, where every player
  sees their own things.
- Repo `Jopo-JP/uplink`, **public from day 1**, **MIT**. Mod ID `uplink`, package / Maven group
  `io.github.jopojp.uplink`. Modrinth slug `uplink` was free on 2026-12-02 (API 404) but is not
  reserved.
- No Modrinth/CurseForge publishing until a deliberate decision much later; GitHub Releases only.
- Read-only first. Actions (kick, commands, mod-specific actions) come later with fine-grained
  permissions.

## 2. Sides (physical vs. logical)

- Uplink must load on the **physical client** (singleplayer / LAN uses the integrated server) and
  on the **dedicated server**. Fabric: `environment: "*"` (NOT `"server"`, which excludes
  singleplayer/LAN). Forge/NeoForge: optional on the client side (`displayTest` /
  `IGNORE_SERVER_VERSION` equivalent), clients joining a dedicated server do not need it.
- No client-only Minecraft classes in the entrypoint. All functionality starts only on the
  **logical server** (server-starting/started events) and stops on server stop.
- Chat messages are translated **server-side** (client lang files are not available). Language
  source: locale the client sends in its client-information packet, or the player's Uplink
  setting. English fallback.

## 3. Targets & build

- Initial targets: **MC 1.20.1 Forge + Fabric**, **MC 1.21.1 NeoForge + Fabric**. Later: 1.21.x,
  26.x.
- Java per target via Gradle toolchains: 1.20.1 → 17, 1.21.1 → 21, 26.x → 25. The `common` module
  is pure Java (no MC classes) and compiled with `--release 17`.
- Build tooling (decided by the M1 spike, ADR 0002): **Stonecutter 0.10** with one build script
  per loader using the official plugins — Fabric Loom (via `dev.kikugie.loom-back-compat`),
  ModDevGradle (NeoForge) and ModDevGradle Legacy (Forge 1.20.1). Modstitch was dropped (no stable
  release since early 2025). Fallback: Architectury Loom. The Gradle daemon runs on Java 25.
- Known risks: Fabric 26.1 uses a new non-remapping Loom plugin (`net.fabricmc.fabric-loom`)
  and renamed Fabric API names; mods for ≤1.21.11 cannot be used on 26.1.

## 4. Web server & hosting

- The mod serves **UI and API itself** (locally hosted). A centrally hosted UI is rejected
  (HTTPS page → `http://ip:port` is mixed content; self-signed certs fail silently).
- Transport: JDK **`com.sun.net.httpserver`** behind an exchangeable internal abstraction
  (router, middleware for auth/gzip, SSE helper, precompressed static UI assets). Undertow
  (shaded/relocated) would need its own backend adapter; only switch on proven limitations.
  - `jdk.httpserver` verified present: production server (Temurin 17 JRE),
    `itzg/minecraft-server:java17`. **Still to verify in M1: Mojang launcher runtime.**
  - If the module is missing: web server stays off, clear log/chat message, game keeps running.
- Limits: bounded executor, max request size, timeouts, max SSE connections (global and per
  session), clean shutdown of all connections on server stop.
- **Defaults:** enabled, bind **`127.0.0.1`**, port **25580** (configurable). Setting
  `bind: "0.0.0.0"` logs a warning ("bound to all interfaces") with a pointer to the reverse-proxy
  docs. Same behaviour in singleplayer. Sharing the MC port 25565 is rejected.
- **HTTPS:** no TLS in the mod. Public exposure only via reverse proxy. Docs ship copy-paste
  templates: Caddyfile, docker-compose with Caddy, Nginx (with `proxy_buffering off` and long
  timeouts for SSE). Docker docs cover: same network namespace → loopback; separate containers →
  bind inside container, **no published `ports:`**, dedicated network only for proxy + MC.
- `trusted_proxies`: `X-Forwarded-*` is only honoured if the TCP peer IP is in the list;
  otherwise ignored. Cookies get `Secure` when HTTPS is detected this way. Admins see a UI warning
  when using plain HTTP over a public IP. HTTP over the internet is explicitly not recommended.
- Idea for much later (roadmap only, no commitment): hosted tunnel or Plex-style certificate
  service.

## 5. Access & permissions

- **Roles**
  - *Anonymous*: login page only.
  - *Player*: general server status + **own** data (e.g. Flux networks they own or are a member
    of). Other players: name, head, ping only — no coordinates, dimension, inventory, IP.
  - *Admin*: on dedicated servers **OP level 4 AND** explicit grant via `/uplink admin grant
    <player>` (console or OP 4). Losing OP 4 removes admin immediately.
  - *Singleplayer host*: identified as the integrated-server owner; may run Uplink admin commands
    **regardless of vanilla OP level / cheats**. The admin role itself still requires the grant.
- Uplink commands use **their own permission check** (both command-tree visibility via `requires`
  and execution), not vanilla OP alone.
- **Authorization is central, default-deny:** every endpoint must declare a role/scope or the
  build/startup fails. Every request and every open SSE connection is re-authorized.
- **Login by code:** the web page shows a 6-char code (no ambiguous characters, ~30 bit) with a
  visible **60 s countdown**; click copies `/uplink link <CODE>` (Clipboard API, fallback
  `<textarea>` + `execCommand('copy')` on plain HTTP). A code is consumed after **one attempt**
  (wrong or expired → page shows a new one). **5 failures → 5 min lockout**, per IP **and** per
  player, plus per-challenge and global limits. Chat login link (`/uplink login`) maybe later.
- **Sessions:** cookie `HttpOnly`, `SameSite=Strict`, `Path=/`, `Secure` when HTTPS detected.
  Absolute lifetime 30 days, idle timeout 7 days. New session ID after login and after any
  privilege change. Revocable via `/uplink sessions` and the UI.
- **CSRF / CORS / Host:** non-GET requests require a valid `Origin` and a custom header; `Origin:
  null` or missing Origin on writes is rejected. Expected origin comes from configured
  `public_url` or from trusted-proxy headers only. CORS off by default. `Host` header validated.
- **API tokens** (Prometheus, scripts): created by admins via `/uplink token create <name>
  [scope]` or UI; CSPRNG; shown **once**; optional expiry; revocable; scopes like `server:read`,
  `metrics:read`, `integrations:read`; `Authorization: Bearer …` only; never in URLs, logs or
  error bodies.
- **Secrets at rest (HMAC with instance key):**
  - `config/uplink/instance.key`: 256-bit CSPRNG key, created on first start, **outside the
    world**, file mode `0600` where supported, never logged/exported.
  - Session and token hashes are HMAC-SHA-256 with keys derived per purpose (HKDF / SP 800-108
    style context strings: `uplink session`, `uplink api-token`).
  - The world DB stores the key fingerprint. Missing/changed key on startup → **atomically delete
    all sessions and tokens**, log clearly, keep everything else. Key rotation = "log everyone
    out", permanently.
  - Copying a world without the key → history/settings intact, sessions/tokens invalid. Real
    migration: copy the key too. Restoring a backup older than a rotation → rotate again.
  - Admin grants are world data and travel with a copy (documented; harmless on dedicated servers
    because OP 4 on the target server is still required).
- **SSE revocation:** exactly one writer per connection; authorization check and send under the
  same lock; write timeouts and bounded queues; on revocation the queue is dropped and the
  connection closed. Guarantee: after effective revocation Uplink delivers no further events.

## 6. Data, metrics & history

- **MVP metrics:** TPS and MSPT (global), **tick duration per dimension** (wall-clock time from
  start to end of `ServerLevel.tick()`, explicitly not called MSPT; injection points tested per MC
  version), online players + ping, uptime, JVM RAM/CPU, loaded chunks and entities per dimension,
  MC version, loader, mod list.
- Sources: own measurement via tick hooks; **spark** used as a more precise source when installed
  (stability of its API to be checked). More sources later.
- **Metric model** (core, shared by integrations): metric ID, type (gauge, counter, rate,
  histogram), unit, source (minecraft / jvm / integration), bounded labels, UTC timestamp, active
  runtime. Aggregation depends on type. Histograms are stored as **mergeable buckets** with a
  `bucket_schema_version` (different versions only merged via a defined conversion); percentiles
  P50/P95/P99 computed from buckets, never averaged. Counter resets handled.
- **History:** SQLite in the world folder. Tiered resolution (defaults, all configurable incl.
  "live only" and "1 s forever"): 1 s for 1 h → 1 min for 7 d → 1 h for 1 y → 1 d unlimited.
  Tiers age by **active runtime**, not wall clock. Storage budget with warning threshold; when
  reached, thin out the finest resolutions first, keep coarse aggregates, record thinning in the
  DB, no unbounded retries on full disk.
- **Runtime axis:** each sample stores UTC time and cumulative active runtime (persisted across
  restarts) plus a server-session ID. Charts default to the runtime axis (offline gaps collapsed,
  no offline markers by default; both configurable); wall-clock axis available.
- **SQLite lifecycle:** dedicated writer thread with bounded queue, no I/O on the tick thread;
  schema migrations from M4; backups via the SQLite Online Backup API; WAL not on network file
  systems. DB broken / not writable / native driver fails → only history is disabled. Driver:
  xerial sqlite-jdbc, repackaged by the `sqlite-library` subproject and nested in every target
  (ADR 0014).
- **Prometheus** `/metrics` later (M6), bounded labels only (no player UUIDs, no unbounded item
  IDs).

## 7. Storage layout

| Location | Content |
| --- | --- |
| `config/uplink.json` | Settings only, no secrets. JSON via Gson, `schemaVersion` + migrations, each setting flagged live-applicable or restart-required. Fields documented in the docs, not as comments. |
| `config/uplink/instance.key` | Instance key (see §5). |
| `<world>/uplink/` | SQLite: history, sessions (HMAC), token hashes (HMAC), admin grants, personal settings, key fingerprint. |

Everything world-related stays in the world so moving and backing up stays simple. In
singleplayer each world therefore has its own logins and personal settings.

## 8. Settings

- **Personal** (every player): time axis, offline markers, theme, start page, pinned charts,
  language (incl. incomplete translations). Stored server-side per UUID (in the world DB).
- **Server** (admins only): history tiers/retention/budget, web server, integrations on/off,
  tokens, sessions. Written to the config file; applied live where possible.
- Everyone only sees the settings they have permission for.

## 9. API & docs

- **REST + SSE** (polling, WebSocket and GraphQL rejected). Actions later via REST `POST`.
- Conventions: `/api/v1`, errors as RFC 9457 problem details, UTC timestamps, explicit units,
  pagination/filter conventions defined with the first list endpoint.
- **OpenAPI spec-first, incremental:** the spec grows per feature; each feature PR contains spec,
  implementation and UI. TS types/client generated from the spec. **Contract tests** check real
  server responses against the spec.
- SSE contract documented separately: event names, payloads, `id`/`Last-Event-ID`, `retry`,
  error cases; covered by contract tests.
- Docs: **Zudoku** (OpenAPI) + guides (install, config, reverse proxy, security, Prometheus),
  deployed to **GitHub Pages** by CI. Verify the GitHub Pages sub-path build early.
- Security/network docs must exist **before the first release**.

## 10. Integrations

- **Internal** modules in this repo, loaded only when the other mod is present. Clean provider
  interface (`UplinkProvider` or similar) without mod-specific assumptions; may become a public
  API later.
- Versions on three levels:
  1. **Per MC version** (Stonecutter): compile against the mod version available there.
  2. **Within an MC version:** detect installed version at startup; adapters declare the
     **explicitly tested versions**; new adapter for breaking changes, old ones stay.
  3. **Isolation:** adapter classes are only loaded after the mod was detected; calls into foreign
     code catch `Exception` and `LinkageError` (never `VirtualMachineError`); a failure disables
     only that integration with a log + UI warning.
- CI tests an integration only on the targets where it exists, against the tested mod version.
- **First and only committed integration: Flux Networks 7.2.1.15** (Forge 1.20.1, installed on the
  production server).
- Roadmap ([GitHub Project "Uplink Roadmap"](https://github.com/users/Jopo-JP/projects/3),
  field `Category`), all ideas except Flux:
  - Energy: Flux Networks, Mekanism, Powah
  - Storage: AE2, Refined Storage, Tom's Simple Storage, Functional Storage, Sophisticated Storage
  - Autocrafting: AE2, RS
  - Machines & Processing: GregTech CEu Modern, Mekanism, Create
  - Performance: spark, lag sources (chunks/entities)
  - World & Players: statistics, links to BlueMap/squaremap
  - Infrastructure: hosted tunnel / certificate service
- The maintainer's AE2 web fork (`ae2webintegration`) stays **separate**.

## 11. Web UI

- React + Vite + TypeScript, **shadcn/ui** with an own look (modern, clean, not generic
  "AI slop"), TanStack Query, generated API client. Built as static files bundled into the mod
  JAR. Responsive for desktop, tablet, phone.
- Mockups only once **real data** exists (M3; Flux visuals in M5).
- Charts: **one** library, chosen with real data (Recharts via shadcn vs. uPlot). Server-side
  downsampling decides how many points the client gets.
- i18n with i18next: English is source; `fallbackLng: "en"` set explicitly. Only English at
  start. Later: CI check for missing/unused keys, "active" threshold (e.g. ≥ 90 %), users may
  enable incomplete languages, Weblate for translators.

## 12. Repo, conventions & workflow

- Monorepo: Gradle (mod) + pnpm workspace (web UI, docs). Node, pnpm, Gradle wrapper pinned;
  lockfiles required.
- **English** for code, commits, issues, docs, UI strings.
- **Conventional Commits**, small and logically separated; commitlint checks **every commit**
  (lefthook locally, CI on PRs). No `fixup!`/`wip` commits on `main` — clean up with
  `git rebase -i --autosquash` before "ready".
- Formatting: Spotless + palantir-java-format for `common/` (part of `check`), Biome (web).
  `src/` is excluded because the formatter breaks Stonecutter comments.
- Workflow: feature branch → **draft PR** → "ready for review" → **rebase merge** into protected
  `main`. No required reviews (single maintainer), `ci-ok` required, auto-merge allowed.
- Third-party licenses tracked in a `NOTICE` file once dependencies are bundled.
- Cross-session memory: GitHub issues + milestones, ADRs, `AGENTS.md`, this plan.

## 13. Testing

- **TDD** (JUnit 5) for pure logic in `common`: tiered aggregation and runtime axis, histogram
  merge, login codes (expiry, one-shot, lockout), sessions and token scopes, HMAC/key handling,
  permission checks, adapter selection, router.
- **Integration tests** instead of TDD for MC/loader glue and integrations: smoke tests (real
  dedicated server per target, `/api/v1/health`), contract tests against the spec, starts without
  the optional mod / with a wrong version / with a failing provider.
- Security tests: cookie attributes, session rotation, CSRF, proxy-header spoofing, token
  revocation, privilege loss (incl. open SSE), access to other players' Flux networks.
- SSE lifecycle tests: shutdown, reconnect, session expiry, broken connections.
- **Singleplayer:** versioned manual checklist (`docs/checklists/singleplayer.md`) re-run on
  side-architecture changes and before releases; automate where loaders allow it.
- Vitest for UI logic; one Playwright E2E (login → data → SSE update) from M3.
- Bug fixes start with a failing test.

## 14. CI/CD (GitHub Actions)

- Public repo: standard hosted runners are free; still optimise for speed (Gradle and pnpm
  caches, parallel matrix, cancel superseded runs). **No self-hosted runner.**
- Default `permissions: contents: read`; write permissions only in release/pages jobs; no secrets
  for fork PRs. Third-party actions pinned to full SHAs (Renovate updates them).
- **Draft PR:** commitlint only.
- **Ready PR / new commits:** commitlint, affected builds, unit tests, web lint/typecheck/build,
  OpenAPI lint, smoke + contract tests. Path filters at **job level** (dorny/paths-filter) plus an
  always-running **`ci-ok`** aggregate job that is the only required check. JARs attached as
  artifacts.
- **Release PR** (release-please): full matrix, all targets, no path filters.
- **Push to `main`:** deploy docs to Pages, update release PR.
- **No PAT needed:** events created with `GITHUB_TOKEN` do not start workflows, except
  `workflow_dispatch`. So `release-please.yml` dispatches `ci.yml` on the release-PR branch after
  every update (gives the release PR its `ci-ok`), and builds/uploads the release assets in its
  own `release-assets` job when `release_created` is true (a tag push by `GITHUB_TOKEN` would not
  trigger a separate workflow). Only that job has release write permissions.
- Maintenance: Renovate (grouped, Conventional Commit messages), CodeQL, Gradle wrapper
  validation.

## 15. Releases

- **release-please** with customised texts: maintains a release PR (changelog + SemVer bump);
  merging it creates tag + GitHub Release.
- One mod version for all targets, `0.x` until the first real release. Files
  `uplink-<version>+mc<mc>-<loader>.jar`, all four in one GitHub Release.
- Later: Modrinth/CurseForge upload in the same workflow (mc-publish or JReleaser).

## 16. Milestones

| Milestone | Content | Done when |
| --- | --- | --- |
| **M0 Foundation** | License, project files, agent docs, ADRs, commitlint + lefthook, Renovate, CI skeleton with `ci-ok`, release-please, labels/milestones/issues, roadmap project | Repo public, `main` protected, CI green on a PR |
| **M1 Architecture PoC** | Empty mod on all 4 targets with Stonecutter+Modstitch; JDK HTTP server serving `/api/v1/health`; Uplink command with own permission check | Builds all 4 JARs; dedicated server (Docker) answers health on each target; integrated server (manual checklist, also without cheats) answers health; vanilla client joins dedicated server without Uplink; `jdk.httpserver` checked in Mojang launcher runtime |
| **M2 Vertical slice** | One metric (TPS) → REST → login by code → browser page → SSE live update; roles + default-deny authz; config file; instance key | A player logs in from a phone and sees live TPS |
| **M3 Dashboard** | All MVP metrics, mockups with real data, first dashboard, personal settings, API tokens, Playwright E2E | Dashboard usable on desktop and phone |
| **M4 History** | SQLite, metric model, tiers, histograms, runtime axis, budget, migrations, backup | Charts survive restarts; budget enforced |
| **M5 Flux Networks** | Flux 7.2.1 integration on Forge 1.20.1, ownership-based visibility, chart library decision | Own networks visible to members only |
| **M6 Docs & metrics** | Zudoku on Pages, reverse-proxy/security guides (security docs earlier if a release happens), Prometheus `/metrics` | Docs live; Grafana can scrape |

After M6: further integrations from the roadmap, actions, more MC versions, eventually publishing.

## 17. Deliberately deferred

Final build tool (after M1) · chart library (M5) · UI design/branding (M3) · fine-grained action
permissions (authorization architecture is fixed now) · second language + i18n check · public
provider API · chat login link · tunnel/certificate service.
