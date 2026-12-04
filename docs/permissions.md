# Permissions

Uplink has three roles. Every API endpoint declares which one it needs (`x-uplink-access` in
`api/openapi.yaml`); anything else is denied.

| Role | Who | Can |
| --- | --- | --- |
| Anonymous | Not logged in | Health check and the login page |
| Player | Logged in with `/uplink link` (see below) | Server status and their own data |
| Admin | Player with **operator level 4 and** an Uplink admin grant | Everything, incl. server settings |

## Admin role

The admin role needs both:

1. **Operator level 4** on the server (`/op`, or `op-permission-level=4` in `server.properties`).
   In singleplayer the host of the world counts as level 4, with or without cheats.
2. An **Uplink admin grant**:

```text
/uplink admin grant <player>    give the admin role
/uplink admin revoke <player>   take it away
/uplink admin list              show grants; "inactive" means the player lacks operator level 4
```

These commands work from the server console, for operators with level 4 and for the
singleplayer host. The same goes for `/uplink status` and `/uplink history backup` (see
[configuration.md](configuration.md#backups)). Grants and revokes are announced to operators and written to the server log.

Losing operator level 4 removes admin access within one second, even with a grant. Removing the
grant takes effect on the next request.

## Where grants are stored

Grants are world data: `<world>/uplink/admins.json`. They travel with a copied world, which is
harmless on a dedicated server because operator level 4 on the target server is still required.

## Logging in

1. Open the Uplink page in the browser (by default `http://127.0.0.1:25580` on the server
   machine, or your `web.publicUrl`). It shows a six-character code, valid for 60 seconds.
   Clicking it copies the command.
2. In game, type `/uplink link <code>` (e.g. `/uplink link K7Q2MX`). Upper or lower case and
   spaces do not matter.
3. The browser is now logged in as that player.

Only use codes from your own browser: typing someone else's code logs **their** browser in as
you. `/uplink sessions` shows every browser that is logged in with your account.

Limits against guessing and abuse:

- A code works once and only within 60 seconds.
- Five wrong codes lock a player out of `/uplink link` for five minutes.
- At most 10 codes per IP address in five minutes, at most 200 open codes and 60 link attempts
  per minute on the whole server.

Open logins end when the server stops; the browser simply shows a new code.

## Browser sessions

After logging in, a browser keeps an `uplink_session` cookie (`HttpOnly`, `SameSite=Strict`,
`Secure` behind HTTPS). It is valid for 30 days after login and expires after 7 days without
use. When a player's role changes (admin or not), the browser gets a new session ID on its next
request and the old one stops working.

```text
/uplink sessions                    list the browsers logged in with your account
/uplink sessions revoke             log all of them out
/uplink sessions revoke <player>    (admins) log out all browsers of a player
```

Sessions are stored per world in `<world>/uplink/credentials.json`, only as HMAC hashes made with
the instance key. If the key changed (copied world, deleted `instance.key`), Uplink deletes all
sessions on start; see [configuration.md](configuration.md#instance-key).

## API tokens

For scripts and monitoring, admins create API tokens in game:

```text
/uplink token create <name> [scopes]   create a token (default scope: server:read)
/uplink token list                     list tokens (id, name, scopes, last use)
/uplink token revoke <id>              revoke a token
```

- Admins can also manage tokens on the **Server** page of the web UI (create with an optional
  expiry, list, revoke).
- The token (`uplink_<id>_<secret>`) is shown **once**, only to the player who created it; click
  it to copy. The server console cannot create tokens because its output goes to the server log.
- Send it as `Authorization: Bearer <token>`. Tokens in URLs or cookies are ignored.
- Scope `server:read` reaches the server overview, tick, players, dimensions, JVM and the event
  stream. A token never counts as a player: it cannot reach session, admin or player-only
  endpoints such as the mod list.
- Only an HMAC of each token is stored in `<world>/uplink/credentials.json`, next to the sessions.
  A changed instance key deletes all tokens, like all sessions.

## Flux networks

With Flux Networks installed, players see in Uplink:

| Network | Visible to |
| --- | --- |
| Own network (owner) | the owner |
| Network with the player as member (admin or user) | the member, whatever the security level |
| Public network | every player, marked as public |
| Encrypted or private network of someone else | nobody but its owner and members |
| Any network the player is **blocked** in | not the blocked player, even if public |

Uplink admins see every network, marked as visible through the admin role. Each network shows
its security level (public, encrypted, private) and why the viewer sees it. Member lists are not
shown, only their number. API tokens cannot read Flux networks yet.

