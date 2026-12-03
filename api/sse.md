# Server-Sent Events contract

Status: **stable for v1**. Contract tests check every event against the schemas named here.
OpenAPI 3.1 cannot describe event streams well, so the stream endpoint is in `openapi.yaml` and
its events are described here.

## Conventions

- **Endpoint:** `GET /api/v1/events` (player access). One stream carries all events the caller
  may see.
- **Transport:** `GET` with `Accept: text/event-stream`, response `Content-Type:
  text/event-stream; charset=utf-8`, `Cache-Control: no-store`. Authentication and errors before
  the stream starts follow `openapi.yaml` (problem details).
- **Event names:** `<area>.<name>` in lower case, e.g. `server.tick`. Clients ignore unknown
  event names, so new events are not breaking changes.
- **Data:** one JSON object per event (single `data:` line), validated against a schema in
  `openapi.yaml` `components/schemas`. Timestamps are UTC (RFC 3339), units are in the field name
  or documented in the schema.
- **`retry`:** `5000` ms, sent once at the start of a stream.
- **Keep-alive:** `server.tick` is sent every second, which keeps proxies from closing the
  connection. Streams without a frequent event will send a comment line (`: keep-alive`).
- **No `id` / `Last-Event-ID`:** live data has no replay. After a reconnect the server first sends
  the current value of every event.
- **Authorization:** every event is re-authorized before it is sent, and all streams are
  re-checked once per second. After logout, session expiry or a lost role the server sends no
  further events and closes the connection. Re-checks never extend or rotate the session.
- **Back-pressure:** each stream has a small queue; when a client is too slow the oldest queued
  events are dropped (only the newest values matter). A write blocked for more than 10 seconds
  closes the stream.
- **Limits:** at most 4 streams per player and 64 in total; more get `429`.

## Events

| Event | Data schema | Access | Sent when |
| --- | --- | --- | --- |
| `server.tick` | `TickStatus` | player | On connect and every second |
| `server.players` | `PlayerList` | player | On connect and every 5 seconds |
| `server.dimensions` | `DimensionList` | player | On connect and every 5 seconds |
| `server.jvm` | `JvmStatus` | player | On connect and every 5 seconds |
