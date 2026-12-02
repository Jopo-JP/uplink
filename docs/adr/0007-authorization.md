# 0007 Authorization, default-deny, SSE revocation

- Status: accepted
- Date: 2026-12-02

## Decision
- Roles: anonymous (login page), player (server status + own data; others: name/head/ping only),
  admin (dedicated: OP 4 **and** `/uplink admin grant`; singleplayer host may run Uplink admin
  commands regardless of vanilla OP/cheats, but the admin role still requires the grant).
- Uplink commands use their own permission check for both tree visibility and execution.
- Central authorization with **default-deny**: routes without a declared role/scope fail at
  build/startup.
- CSRF: Origin check against configured `public_url` or trusted-proxy-derived origin, custom
  header on non-GET, reject `Origin: null`/missing on writes. CORS off. Host header validated.
- SSE: one writer per connection, authz check and send under the same lock, write timeouts,
  bounded queues; on revocation drop queue and close. After effective revocation no further events
  are delivered.

## Consequences
Future actions only add permissions/scopes; they cannot bypass the central check.
