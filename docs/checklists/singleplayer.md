# Singleplayer checklist

Version: 4 (2026-12-03). Record results in the PR or issue.

**When to run it**

- **Before every release:** full checklist on all targets.
- **On changes to side handling, lifecycle or permissions:** short form, one target per Minecraft
  version (e.g. 1.20.1 Forge and 1.21.1 Fabric). Command and permission code is shared by all
  loaders; the per-loader registration is covered by the dedicated-server smoke tests in CI.
- **Not needed** for Minecraft, loader or dependency updates alone: CI builds every target and
  runs the dedicated-server smoke tests (`scripts/smoke-test.sh`).

Automating the integrated-server rows is tracked in #49.

| # | Check | 1.20.1 Forge | 1.20.1 Fabric | 1.21.1 NeoForge | 1.21.1 Fabric |
| --- | --- | --- | --- | --- | --- |
| 1 | Game starts with Uplink installed (Mojang launcher runtime) | | | | |
| 2 | `jdk.httpserver` available in that runtime (else clear message, game runs) | | | | |
| 3 | Opening a world starts the web server on `127.0.0.1:25580` | | | | |
| 4 | `/api/v1/health` answers | | | | |
| 5 | World **without cheats**: host sees and can run `/uplink status` (later also `/uplink admin grant` for themselves) | | | | |
| 6 | Leaving the world stops the web server, port is free again | | | | |
| 7 | Re-opening another world works, data is per world | | | | |
| 8 | "Open to LAN" does not change the bind address unless configured | | | | |
| 9 | LAN guest without OP sees `/uplink` but not `/uplink status` (no tab completion, "Unknown or incomplete command") | | | | |
| 10 | Login: `POST /api/v1/login/challenges` code, `/uplink link <code>` as the host, then `GET /api/v1/session` shows the host with role `player` (or `admin` after `/uplink admin grant` for themselves) | | | | |
