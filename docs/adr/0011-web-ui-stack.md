# 0011 Web UI stack

- Status: accepted
- Date: 2026-12-02

## Decision
- React + Vite + TypeScript, shadcn/ui with an own visual identity, TanStack Query, client
  generated from OpenAPI, static build bundled into the JAR, responsive.
- Mockups only with real data. One chart library, chosen in M5 (Recharts vs. uPlot);
  server-side downsampling limits points.
- i18next, English source, `fallbackLng: "en"`; more languages later with coverage threshold,
  opt-in for incomplete languages, Weblate.
- Biome for lint/format.
