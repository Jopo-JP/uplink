# Permissions

Uplink has three roles. Every API endpoint declares which one it needs (`x-uplink-access` in
`api/openapi.yaml`); anything else is denied.

| Role | Who | Can |
| --- | --- | --- |
| Anonymous | Not logged in | Health check and the login page |
| Player | Logged in with `/uplink link` (milestone M2) | Server status and their own data |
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
singleplayer host. Grants and revokes are announced to operators and written to the server log.

Losing operator level 4 removes admin access within one second, even with a grant. Removing the
grant takes effect on the next request.

## Where grants are stored

Grants are world data: `<world>/uplink/admins.json`. They travel with a copied world, which is
harmless on a dedicated server because operator level 4 on the target server is still required.
