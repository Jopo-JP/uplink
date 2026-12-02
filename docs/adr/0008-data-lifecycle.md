# 0008 Data lifecycle and storage layout

- Status: accepted
- Date: 2026-12-02

## Context
The maintainer wants worlds to be self-contained for moving and backups; a reviewer pointed out
that copied worlds must not carry usable credentials.

## Decision
| Location | Content |
| --- | --- |
| `config/uplink.json` | settings only (Gson, `schemaVersion`, migrations, live vs. restart flag) |
| `config/uplink/instance.key` | instance key (ADR 0006) |
| `<world>/uplink/` | SQLite: history, HMAC'd sessions/tokens, admin grants, personal settings, key fingerprint |

- SQLite with one writer thread and a bounded queue; never I/O on the tick thread.
- Schema migrations from the first history release; backups via the Online Backup API; no WAL on
  network file systems.
- Storage budget with warning; thin finest tiers first, keep coarse aggregates, record thinning,
  no unbounded retries.
- Failures (corrupt DB, missing native driver, full disk) disable history only.

## Consequences
In singleplayer every world has its own logins and personal settings.
