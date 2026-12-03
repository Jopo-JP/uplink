# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Users

- **First:** the maintainer, admin of a small private modpack server (Star Technology, Forge
  1.20.1), and their friends. They check quickly from a phone or PC whether the server is
  healthy: TPS, who is online, later their Flux Networks and storage.
- **Later:** admins of larger servers with many players. Every player sees only their own data
  (e.g. networks they own or belong to); others only as name, head and ping.
- The same UI runs in singleplayer: the host opens it for their own world.

## Product Purpose

Uplink is a Minecraft mod that serves a dashboard and an HTTP API from inside the server
process. It shows live server health and, step by step, data from other mods (Flux Networks
first), with long-term history. Success: a player opens the page, logs in with a code typed in
game, and sees accurate live data on any device without installing anything else.

## Positioning

Runs inside the Minecraft server itself: no external service, no agent, no hosted account. The
same mod works on dedicated servers and in singleplayer, across loaders (Forge, NeoForge,
Fabric) and Minecraft versions. Login is tied to the Minecraft account by typing a code in game.

## Operating Context

- Served by the mod at `http://127.0.0.1:25580` by default; public access only through a reverse
  proxy with HTTPS. The page must work on plain HTTP too (e.g. clipboard fallback).
- Content Security Policy is self-only: no external fonts, scripts or CDNs at runtime.
- Used on phone, tablet and desktop, in light and dark mode.
- Live data arrives via Server-Sent Events (`/api/v1/events`); the API is described in
  `api/openapi.yaml` and `api/sse.md`.

## Capabilities and Constraints

- Roles: anonymous (login page only), player, admin (operator level 4 plus an Uplink grant).
- Login by code: 6 characters, valid 60 s, typed as `/uplink link <code>` in game.
- Read-only at first; actions come later with fine-grained permissions.
- UI strings in English via i18next; more languages later.
- Built with React, Vite, TypeScript, Tailwind and shadcn/ui components.
- Undecided: the visual identity. Mockups with real data come in milestone M3; until then the UI
  uses shadcn defaults and the focus is structure.

## Brand Commitments

- Name: **Uplink**.
- Voice: clear and technical, like a good admin tool. Short, factual, precise. Minecraft terms
  (TPS, MSPT, dimension, OP) are used without explanation. No jokes in error messages.
- The maintainer wants a modern look with its own identity, explicitly not generic "AI slop".

## Evidence on Hand

- No screenshots, testimonials, customers or usage numbers exist yet; do not invent any.

## Product Principles

1. Accurate and live beats decorative: numbers must be trustworthy and current.
2. Every player sees only what they may see; access rules are visible, not surprising.
3. Works everywhere the mod runs: dedicated or singleplayer, phone or desktop, HTTP or HTTPS.
4. Fast to glance at: the health of the server is clear within seconds.

## Accessibility & Inclusion

WCAG 2.2 AA: sufficient contrast in light and dark, fully keyboard operable, meaningful screen
reader labels, `prefers-reduced-motion` respected.
