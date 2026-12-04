# 0015 Chart library: uPlot

- Status: accepted
- Date: 2026-12-04

## Context

The dashboard needs time-series charts for the history (Flux energy first, server health
next): up to 1500 points per series by default and 5000 on request, on phones too, with a
crosshair and tooltip, light and dark themes from the design tokens, and a self-only CSP.
Candidates from the plan: Recharts and uPlot. Measured on 2026-12-04 by bundling a minimal
line chart with esbuild (minified, gzip -9, React excluded): **Recharts 3.11.3: 126 KB**,
**uPlot 1.6.32: 23 KB** (the whole dashboard was 136 KB before).

## Decision

uPlot, wrapped once in `web/src/components/charts/RuntimeChart.tsx`.

- Canvas rendering stays fast with thousands of points per series on phones; Recharts draws
  every point as SVG and would roughly double the bundle.
- The wrapper reads series colors from CSS variables (`--series-1`, `--series-2`, validated
  for color-vision deficiencies against both themes) and redraws when the theme changes.
- Canvas is invisible to screen readers, so every chart has a visible title, a legend for two
  or more series, a tooltip listing every series at the crosshair, and a table view with
  every value.
- The x axis is active runtime (pauses and downtime collapsed); labels show the real time of
  the nearest bucket.

## Consequences

- Tooltips, legends and the table are our own React code; uPlot only draws.
- Pages must not import uPlot directly; new chart types extend the wrapper.
