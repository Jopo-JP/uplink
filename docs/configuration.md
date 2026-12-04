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
    "port": 25580,
    "publicUrl": null,
    "trustedProxies": []
  },
  "history": {
    "enabled": true,
    "maxSizeMb": 1024
  }
}
```

## Settings

| Setting | Default | Applies | Description |
| --- | --- | --- | --- |
| `web.enabled` | `true` | next start | Start the embedded web server. |
| `web.bind` | `"127.0.0.1"` | next start | Address to listen on. `127.0.0.1` keeps it local. `0.0.0.0` listens on all interfaces and logs a warning: expose Uplink publicly only through a reverse proxy with HTTPS. |
| `web.port` | `25580` | next start | TCP port of the web server (1-65535). Not the Minecraft port. |
| `web.publicUrl` | `null` | next start | The URL users open when Uplink is behind a reverse proxy, e.g. `"https://mc.example.com"` (scheme, host and optional port; no path). Its host is accepted in the `Host` header, and it is the only `Origin` accepted for changes. |
| `web.trustedProxies` | `[]` | next start | IP addresses or CIDR ranges of your reverse proxies, e.g. `["127.0.0.1"]` or `["172.18.0.0/16"]`. Only requests from these addresses may set `X-Forwarded-For`, `X-Forwarded-Proto` and `X-Forwarded-Host`; Uplink ignores these headers from everyone else. |

| `history.enabled` | `true` | next start | Record long-term history in `<world>/uplink/history.db` (SQLite). `false` leaves the file untouched. |
| `history.maxSizeMb` | `1024` | next start | Storage budget of the history in MiB; `0` means no limit. Uplink warns at 80 % and, when the budget is reached, thins out the finest resolutions first (see below). |

"next start" means the next dedicated server start, or the next time a singleplayer world is
opened. The settings catalog in the code (`Settings.ALL`) is the source for this table.

## Request checks

Uplink checks every request before it reaches an endpoint:

- **Host header:** only IP addresses, `localhost` and the host of `web.publicUrl` are accepted.
  Other host names get `400`, which protects against DNS rebinding. If you open Uplink through a
  host name, set `web.publicUrl`.
- **Changes** (anything but `GET`/`HEAD`/`OPTIONS`) need an `Origin` header that matches the
  page's own origin (or `web.publicUrl`) and the header `X-Uplink-CSRF: 1`. The web UI sends both;
  scripts using API tokens will get their own rules.
- **CORS** is off: other websites cannot read Uplink's responses in a browser.

## Errors and upgrades

- **Invalid JSON:** Uplink logs a warning, uses the defaults and leaves the file unchanged.
- **Invalid value** (e.g. a port of `70000`): only that setting falls back to its default, with
  a warning.
- **Unknown setting** (e.g. a typo): logged as a warning and ignored.
- **Older `schemaVersion`:** Uplink migrates the file and keeps the original as
  `uplink.json.v<N>.bak`.
- **Newer `schemaVersion`** (file from a newer Uplink): Uplink uses the defaults and does not
  touch the file.

## Instance key

On the first start Uplink creates `config/uplink/instance.key`: a random 256-bit key, readable
only by the server user (mode `600` where the file system supports it). Uplink never logs it.

- Logins and API tokens are stored in the world only as HMAC hashes made with this key. The key
  stays **outside the world**, so a copied world carries no usable logins or tokens.
- **Moving a server or restoring a backup:** copy `config/uplink/instance.key` together with the
  world, otherwise everyone has to log in again and API tokens must be recreated. Back up both
  as one unit.
- **Log everyone out:** stop the server, delete `instance.key`, start again. Uplink creates a new
  key and deletes all logins and tokens. Restoring a world backup from before that also needs
  this step again.
- If the file is damaged, Uplink renames it to `instance.key.corrupt-<time>` and creates a new
  key (with the same effect as deleting it).

## History database

The history lives in the world, in `<world>/uplink/history.db` (SQLite in WAL mode, with the
`-wal` and `-shm` files next to it while the server runs), so it moves and is backed up with the
world. `/uplink status` shows whether it is recording.

- Uplink writes on its own thread and never slows down the server; if writes pile up, the oldest
  pending ones are dropped and counted in `/uplink status`.
- If the database cannot be opened or written (broken file, full disk, unsupported platform),
  only the history is turned off; everything else keeps working. The reason is in the server log
  and in `/uplink status`.
- A database written by a newer Uplink is left untouched.
- SQLite's native library is unpacked into the Java temp directory. If that directory is
  read-only or mounted `noexec`, start the server with `-Dorg.sqlite.tmpdir=<writable dir>`.
- Keep the world on a local disk: SQLite's WAL mode does not work on network file systems.

What is recorded, once per second of *active runtime* (seconds in which the server ticked; a
paused singleplayer world or a stopped server does not count): TPS, tick durations (MSPT), tick
count, players online, per dimension the tick duration, loaded chunks and entities, the JVM's
heap in use and CPU share, and with Flux Networks the energy of each network
([integrations.md](integrations.md#flux-networks)). Each second is rolled up into coarser buckets:

| Resolution | Kept for (active runtime) |
| --- | --- |
| 1 second | 1 hour |
| 1 minute | 7 days |
| 1 hour | 1 year |
| 1 day | forever |

Because ages count active runtime, a server that is off for a month loses no history. Every
bucket also stores its real (UTC) time and the server start it belongs to. When the server
stops, the unfinished minute, hour and day are saved and continued after the next start; after a
crash at most the last minute is missing from the coarse resolutions.

### Storage budget

`history.maxSizeMb` limits the space the history uses (checked once per minute). At 80 % Uplink
logs a warning. When the budget is reached, it deletes the oldest buckets of the finest
resolution that still has data (seconds first, then minutes, then hours) until the history is
back at 90 %. Daily buckets are never thinned out, so the long-term overview stays complete;
if they alone exceed the budget, Uplink logs a warning and keeps them. Every thinning step is
recorded in the database, and `/uplink status` shows the size and how many buckets were
thinned. Freed space is reused; the file does not shrink.

Charts ask for the finest resolution that still covers the chosen time range, so thinned or
expired seconds and minutes fall back to the next coarser resolution automatically.

### Backups

While the server runs, `history.db` changes every second and part of it sits in the `-wal`
file, so a plain file copy can be inconsistent. For a consistent copy run (server console,
operators with level 4 and the singleplayer host):

```text
/uplink history backup
```

Uplink copies the database with SQLite's online backup in the background, without pausing the
server, to `<world>/uplink/backups/history-<UTC time>.db`, and keeps the newest three. World
backup tools pick these files up with the world. A stopped server's `history.db` is always
consistent and can be copied directly.

**Restore unit:** the world folder together with `config/uplink/instance.key`. The history needs
no key, but logins, API tokens and admin grants in the world are bound to it (see
[Instance key](#instance-key)); restoring the world without the matching key logs everyone out.

**Restoring the history** from a backup:

1. Stop the server.
2. Delete `<world>/uplink/history.db` and, if present, `history.db-wal` and `history.db-shm`.
3. Copy the backup to `<world>/uplink/history.db`.
4. Start the server. The runtime axis continues from the backup; seconds recorded after it are
   gone.

