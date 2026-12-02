# Uplink

> **Work in progress.** Uplink is in early development and not released yet.

Uplink is a Minecraft mod that turns your server into a small web dashboard. Open it in a browser
on your desktop, tablet or phone to see TPS, tick times, online players and more, and query the
same data through an HTTP API.

## Planned features

- Live server status: TPS, MSPT, tick time per dimension, players and ping, memory, CPU, chunks
  and entities
- Long-term history with automatic downsampling, plotted on a server-runtime axis
- Per-player views: every player sees their own things, admins see everything
- Login by typing a short code in game chat — no passwords
- REST + Server-Sent Events API with OpenAPI documentation, API tokens, Prometheus metrics
- Optional integrations with other mods, starting with Flux Networks
- Works on dedicated servers and in singleplayer; clients do not need the mod to join a server

## Targets

| Minecraft | Loaders |
| --- | --- |
| 1.20.1 | Forge, Fabric |
| 1.21.1 | NeoForge, Fabric |

More versions will follow.

## Security

The web server binds to `127.0.0.1` by default. To reach it from other machines, put a reverse
proxy with HTTPS in front of it. Do not expose plain HTTP to the internet. See
[SECURITY.md](SECURITY.md).

## Project

- [Plan and decisions](docs/plan.md), [ADRs](docs/adr/)
- [Roadmap](ROADMAP.md)
- [Contributing](CONTRIBUTING.md)

## License

[MIT](LICENSE)
