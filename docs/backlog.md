# Backlog seed

Used once to create GitHub labels, milestones and issues (step 5 in `plan.md` §0). After that,
GitHub issues are the source of truth and this file can be deleted.

## Labels

`area:common` `area:mod` `area:web` `area:api` `area:docs` `area:ci` `area:build`
`integration:flux-networks` `type:feature` `type:bug` `type:chore` `type:security`
`status:blocked` `good first issue`

## Milestones and issues

### M0 Foundation
- Create public repo, settings (rebase merge only, auto-merge, delete branch on merge)
- Ruleset for `main`: PR required, `ci-ok` required, linear history, no force push
- Labels, milestones, issues from this file
- GitHub Project "Roadmap" with `Category` field
- Verify CI on a first PR (commitlint, `ci-ok`)

### M1 Architecture PoC
- Spike: Stonecutter + Modstitch building Forge 1.20.1, Fabric 1.20.1, NeoForge 1.21.1, Fabric 1.21.1
- `common` module (pure Java, `--release 17`) + Spotless
- Side setup: Fabric `environment: "*"`, Forge/NeoForge client-optional, logical-server lifecycle
- JDK HTTP server behind transport abstraction, `/api/v1/health`, limits, clean shutdown
- `/uplink` command with own permission check (incl. singleplayer host without cheats)
- Dedicated-server smoke test in CI (Docker / runServer) per target
- Singleplayer manual checklist run (incl. Mojang launcher runtime has `jdk.httpserver`)
- Vanilla client joins dedicated server running Uplink
- Decide ADR 0002 (accept or switch to Architectury)

### M2 Vertical slice
- Config file (`schemaVersion`, migrations, live/restart flags)
- Instance key + HKDF/HMAC + fingerprint invalidation
- OpenAPI spec skeleton + contract test harness
- TPS/MSPT measurement
- Login by code (rate limits, lockout) + sessions
- Central default-deny authorization, roles, admin grant
- SSE endpoint with revocation semantics
- Minimal web page (Vite/React) showing live TPS after login
- `ci-ok` aggregate with job-level path filters for mod/web/api

### M3 Dashboard
- Remaining MVP metrics (players/ping, uptime, JVM, chunks/entities, tick per dimension, mods)
- Mockups with real data (shadcn/ui, own look)
- Dashboard pages, responsive
- Personal settings
- API tokens (scopes, one-time display, revoke)
- i18next setup (`fallbackLng: "en"`)
- Playwright E2E: login → data → SSE update

### M4 History
- SQLite driver/packaging decision, writer thread, migrations
- Metric model + histogram buckets with schema version
- Tiered aggregation by runtime, runtime axis
- Storage budget + thinning
- Online backup

### M5 Flux Networks
- Flux Networks 7.2.1 adapter (Forge 1.20.1), detection and isolation
- Ownership/membership-based visibility + security test
- Flux series + UI, chart library decision

### M6 Docs & metrics
- Zudoku site on GitHub Pages (sub-path verified)
- Guides: install, config, reverse proxy (Caddy/Nginx/Docker), security, backups/migration
- Prometheus `/metrics` with bounded labels

## Roadmap ideas (Project "Roadmap", not milestones)

| Category | Items |
| --- | --- |
| Energy | Mekanism, Powah |
| Storage | AE2, Refined Storage, Tom's Simple Storage, Functional Storage, Sophisticated Storage |
| Autocrafting | AE2 crafting jobs, RS autocrafting |
| Machines & Processing | GregTech CEu Modern, Mekanism machines, Create |
| Performance | spark deep integration, lag sources |
| World & Players | statistics, BlueMap/squaremap links |
| Infrastructure | hosted tunnel / certificate service, chat login link, public provider API, actions, more MC versions, Modrinth/CurseForge publishing |
