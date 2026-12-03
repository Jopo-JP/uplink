---

version: 1
slug: "src-app-tsx"
primary_target: "src/App.tsx"
related_targets: []
---

## Scope

Dashboard app shell and pages (overview, players, dimensions, server). Mode: Operate.

## Audience and task

Server admins and players checking "is everything running smoothly?" within seconds: on a phone
in passing, on a second monitor while playing, and on a desktop when hunting lag. Must not feel
playful/colourful or empty/minimal. Minecraft references and density are allowed.

## Status (2026-12-04)

Direction round ran degraded (telemetry off: no challengers, no quality-bar boards).
Seed reference: seed:e7cb94d8a7bbd9de. Assigned candidate: "Tiefenschnitt" (geological section,
tick budget drawn as strata). Pick: "Andon board". Canon: standard KPI-card dashboard.

The maintainer chose to build a **base design first** (shared shell, health model, live data,
theme tokens) with a restrained Andon start, and to compare full directions later as theme
variants in separate branches with real data. The direction is therefore **not yet committed**;
the direction contract, finish review and DESIGN.md follow once a variant is chosen.

## Fixed for every direction

- Shell: header with overall health verdict, navigation (Overview, Players, Dimensions, Server),
  phone and desktop layouts, standard web controls.
- Health model: one state per area (tick, each dimension, memory, CPU) with a short reason;
  overall = worst. States: ok, strained, critical, paused, unknown.
- Theme: colours and status colours only via tokens in `src/index.css`.

## Unresolved

- Which direction (Andon, Tiefenschnitt, canon, or a re-roll) becomes the committed world.
