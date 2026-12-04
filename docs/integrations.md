# Integrations

Uplink reads data from other mods through integrations ([ADR 0010](adr/0010-integrations.md)).
They are part of the Uplink jar; nothing else needs to be installed.

## Tested versions

An integration starts only when the other mod is installed in a version it was tested with.
Other versions are skipped with a warning in the log, so an update of the other mod never breaks
the server; Uplink adds support in a later release.

| Integration | Mod id | Targets | Tested versions |
| --- | --- | --- | --- |
| Flux Networks | `fluxnetworks` | Forge 1.20.1 | 7.2.1.15 |

## Status and failures

`/uplink status` shows one line per integration of this target, for example:

```text
Flux Networks 7.2.1.15: active, 3 networks
Flux Networks 7.3.0: off, version 7.3.0 is not supported; tested: 7.2.1.15
```

- Uplink loads an integration's classes only after it found the mod in a tested version.
- If an integration fails (an error from the other mod, or a changed API), only that
  integration is turned off for the rest of the run, with the reason in the log and in
  `/uplink status`. The server and the rest of Uplink keep running.
- Integrations only read. Data is copied on the server thread once per second; requests from
  the web UI never call into the other mod.

## Flux Networks

Every second Uplink copies each network's name, color, owner, security level, members and
statistics (energy input and output per tick, buffered and stored energy, number of plugs,
points, controllers and storages, tick time). Who sees which network is described in
[permissions.md](permissions.md#flux-networks). API: `GET /api/v1/integrations/flux/networks`.

The history records per network (label `network` = network id) the energy input and output
(`flux.energy.input`, `flux.energy.output`, FE/t) and the stored energy (`flux.energy.stored`,
FE). These series follow the same visibility: `GET /api/v1/history` answers `403` for a network
the caller may not see, series of deleted networks are visible to Uplink admins only, and API
tokens cannot read them.

## Adding a tested version

1. Compile the target against the new version (`build.<loader>.gradle.kts`).
2. Run the smoke test with that version installed (`scripts/smoke-test.sh`, pinned by hash).
3. Add the version to the spec in `UplinkIntegrations` and to the table above. A version with a
   breaking API change gets its own adapter; the old adapter stays for the old version.
