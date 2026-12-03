# Configuration

Uplink reads `config/uplink.json` from the loader's config directory every time a server starts
(dedicated server start, or opening a singleplayer world). If the file is missing, Uplink writes
one with the defaults. The file holds settings only, never secrets.

```json
{
  "schemaVersion": 1,
  "web": {
    "enabled": true,
    "bind": "127.0.0.1",
    "port": 25580
  }
}
```

## Settings

| Setting | Default | Applies | Description |
| --- | --- | --- | --- |
| `web.enabled` | `true` | next start | Start the embedded web server. |
| `web.bind` | `"127.0.0.1"` | next start | Address to listen on. `127.0.0.1` keeps it local. `0.0.0.0` listens on all interfaces and logs a warning: expose Uplink publicly only through a reverse proxy with HTTPS. |
| `web.port` | `25580` | next start | TCP port of the web server (1-65535). Not the Minecraft port. |

"next start" means the next dedicated server start, or the next time a singleplayer world is
opened. The settings catalog in the code (`Settings.ALL`) is the source for this table.

## Errors and upgrades

- **Invalid JSON:** Uplink logs a warning, uses the defaults and leaves the file unchanged.
- **Invalid value** (e.g. a port of `70000`): only that setting falls back to its default, with
  a warning.
- **Unknown setting** (e.g. a typo): logged as a warning and ignored.
- **Older `schemaVersion`:** Uplink migrates the file and keeps the original as
  `uplink.json.v<N>.bak`.
- **Newer `schemaVersion`** (file from a newer Uplink): Uplink uses the defaults and does not
  touch the file.
