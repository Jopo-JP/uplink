# 0003 Server-side mod on the logical server

- Status: accepted
- Date: 2026-12-02

## Context
Players must be able to join a server without installing Uplink, but singleplayer/LAN (integrated
server) must work too. Fabric `environment: "server"` would exclude singleplayer and LAN.

## Decision
- Fabric `environment: "*"`; Forge/NeoForge marked optional on the client.
- No client-only Minecraft classes in shared entrypoints.
- All functionality starts on the **logical server** (dedicated or integrated) and stops with it.
- Chat messages are translated server-side using the client-reported locale or the player's
  Uplink setting, English fallback.

## Consequences
- The M1 checklist verifies: vanilla client joins a dedicated server with Uplink; integrated server
  serves the API.
