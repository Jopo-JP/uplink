# Security Policy

Uplink runs an HTTP server inside your Minecraft server process. We take security reports
seriously.

## Reporting a vulnerability

Please **do not open a public issue**. Use GitHub's
[private vulnerability reporting](../../security/advisories/new) for this repository. We aim to
respond within 7 days.

## Supported versions

Uplink is pre-release. Only the latest commit on `main` receives fixes.

## Safe deployment

- The web server binds to `127.0.0.1` by default. Changing it to `0.0.0.0` binds to all
  interfaces.
- Expose Uplink to the internet only through a reverse proxy with HTTPS, and configure
  `trusted_proxies`.
- Keep `config/uplink/instance.key` private. Deleting or replacing it signs everyone out and
  revokes all API tokens.
- API tokens are shown once; store them like passwords.
