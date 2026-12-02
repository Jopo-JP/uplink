# 0006 Authentication and secrets

- Status: accepted
- Date: 2026-12-02

## Decision
- **Login by code:** 6 chars without ambiguous characters, 60 s validity with visible countdown,
  one attempt per code, 5 failures → 5 min lockout per IP and per player, plus per-challenge and
  global rate limits. Copy button uses Clipboard API with `execCommand` fallback.
- **Sessions:** `HttpOnly`, `SameSite=Strict`, `Path=/`, `Secure` behind detected HTTPS; 30 days
  absolute, 7 days idle; rotated after login and privilege changes; revocable.
- **API tokens:** CSPRNG, shown once, scoped, optional expiry, revocable, `Authorization: Bearer`
  only, never in URLs/logs/errors.
- **Instance key:** `config/uplink/instance.key`, 256-bit CSPRNG, outside the world, mode 0600,
  never logged. Per-purpose keys derived (HKDF-style context strings) for sessions and tokens;
  only HMAC-SHA-256 hashes stored in the world DB together with the key fingerprint.
- Fingerprint mismatch / missing key → atomically delete all sessions and tokens and log it.
  Rotation = permanent "log everyone out".

## Consequences
- A copied world without the key carries no usable credentials; migration copies the key
  deliberately. Restoring a backup from before a rotation requires rotating again.
- Admin grants are world data and travel with copies (documented).
