# 0005 REST + SSE, spec-first OpenAPI

- Status: accepted
- Date: 2026-12-02

## Context
Live values (TPS, players) need push; requests must be curl-friendly and documentable. WebSocket
auth in browsers is awkward; GraphQL is heavy in Java and unfriendly for Prometheus users.

## Decision
- REST for queries (and later actions via POST), **Server-Sent Events** for live data.
- `/api/v1`, RFC 9457 problem details, UTC timestamps, explicit units.
- **Spec-first** OpenAPI in `api/`, growing per feature; TS client generated; contract tests verify
  real responses. SSE events (names, payloads, ids, retry, errors) documented separately and
  contract-tested.
- Docs built with Zudoku and deployed to GitHub Pages.

## Consequences
Every feature PR touches spec + implementation (+ UI) together.
