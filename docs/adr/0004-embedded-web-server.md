# 0004 Embedded web server and hosting

- Status: accepted
- Date: 2026-12-02

## Context
A centrally hosted HTTPS UI cannot call `http://ip:port` (mixed content, local network access
rules) nor servers with self-signed certificates. Web-map mods use own NIO (BlueMap), Undertow
(Pl3xMap, squaremap) or Jetty (Dynmap). Netty bundled with MC differs per version.

## Decision
- The mod serves UI and API itself using JDK `com.sun.net.httpserver` behind an internal
  transport abstraction (router, middleware, SSE helper, precompressed assets). If `jdk.httpserver`
  is missing, the web server stays off with a clear message.
- Bounded executor, request size limits, timeouts, SSE connection caps, clean shutdown.
- Defaults: enabled, bind `127.0.0.1`, port `25580`. `0.0.0.0` logs a "bound to all interfaces"
  warning.
- No TLS in the mod. Public exposure via reverse proxy; docs provide Caddy, docker-compose and Nginx
  templates (SSE-safe), and Docker network guidance.
- Forwarded headers are honoured only from TCP peers listed in `trusted_proxies`.

## Consequences
- Undertow is the escape hatch but needs its own adapter.
- Hosted UI / tunnel / certificate service are roadmap ideas only.
