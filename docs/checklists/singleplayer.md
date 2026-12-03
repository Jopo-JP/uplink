# Singleplayer checklist

Version: 2 (2026-12-03). Re-run on any change to side handling, lifecycle or permissions, and
before every release. Record results in the PR.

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
