# 0009 Metric model and aggregation

- Status: accepted
- Date: 2026-12-02

## Decision
- Every series has: ID, type (gauge, counter, rate, histogram), unit, source, bounded labels, UTC
  timestamp, cumulative active runtime, server-session ID.
- Aggregation per type (gauge: avg/min/max; counter: deltas with reset handling; histogram:
  merge buckets). Histograms store mergeable buckets with `bucket_schema_version`; P50/P95/P99 are
  computed from buckets, never averaged.
- Tiers (defaults, configurable): 1 s/1 h, 1 min/7 d, 1 h/1 y, 1 d/unlimited; aging by active
  runtime. Charts default to the runtime axis.
- TPS/MSPT are global; per dimension we report tick duration of `ServerLevel.tick()`.
- Prometheus export uses bounded labels only.

## Consequences
Integrations only declare series; history logic is shared.
