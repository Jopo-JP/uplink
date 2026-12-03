# Server-Sent Events contract

Status: **draft**. The first stream is added with #17; this document is the contract for it, and
contract tests check every event against the schemas named here. OpenAPI 3.1 cannot describe
event streams well, so the stream endpoint is in `openapi.yaml` and its events are described here.

## Conventions

- **Transport:** `GET` with `Accept: text/event-stream`, response `Content-Type:
  text/event-stream; charset=utf-8`, `Cache-Control: no-store`. Authentication and errors before
  the stream starts follow `openapi.yaml` (problem details).
- **Event names:** `<area>.<name>` in lower case, e.g. `metrics.tps`. Clients ignore unknown
  event names, so new events are not breaking changes.
- **Data:** one JSON object per event (single `data:` line), validated against a schema in
  `openapi.yaml` `components/schemas`. Timestamps are UTC (RFC 3339), units are in the field name
  or documented in the schema.
- **`retry`:** sent once at the start of a stream.
- **Keep-alive:** a comment line (`: keep-alive`) when no event was sent for a while, so proxies do
  not close idle connections.
- **`id` / `Last-Event-ID`:** live data has no replay. After a reconnect the server sends the
  current state first. Whether `id` is used at all is decided with the first stream.
- **Authorization:** every event is re-authorized before it is sent. When access is revoked the
  server sends no further events and closes the connection.

## Events

None yet.

| Event | Data schema | Access | Sent when |
| --- | --- | --- | --- |
