#!/usr/bin/env bash
# Dedicated-server smoke test for one Stonecutter target in itzg/minecraft-server.
#
# Usage: scripts/smoke-test.sh <target> <jar> [image]
#   target  e.g. 1.20.1-forge, 1.21.1-fabric
#   jar     the built Uplink jar for that target
#   image   Docker image (default: itzg/minecraft-server with the Java version of the target)
#
# Starts a server with the jar and checks: /uplink and /uplink status (incl. TPS) via RCON;
# inside the container GET /api/v1/health, that /api/v1/server/tick needs a login and that an
# unknown Host header is rejected; admin grant/revoke and world/uplink/admins.json; the session
# store's key fingerprint and /uplink sessions revoke; the default config/uplink.json; the
# instance key (mode 600, never logged). Then stops the server and checks the shutdown log.
# Loader and dependency versions come from stonecutter.properties.toml.
set -euo pipefail

target=${1:?target}
jar=${2:?jar}
mc=${target%%-*}
loader=${target#*-}
image=${3:-}
if [ -z "$image" ]; then
  case "$mc" in
    1.20.*) image=itzg/minecraft-server:java17 ;;
    *) image=itzg/minecraft-server:java21 ;;
  esac
fi
name="uplink-smoke-$target"
root=$(cd "$(dirname "$0")/.." && pwd)

# prop <path>: value from stonecutter.properties.toml, e.g. prop forge/1.20.1/deps/forge
prop() {
  python3 - "$root/stonecutter.properties.toml" "$1" <<'PY'
import sys, tomllib
node = tomllib.load(open(sys.argv[1], "rb"))
for part in sys.argv[2].split("/"):
    node = node[part]
print(node)
PY
}

env=(-e EULA=TRUE -e ONLINE_MODE=FALSE -e LEVEL_TYPE=FLAT -e MEMORY=2G -e VERSION="$mc")
case "$loader" in
  forge)
    forge=$(prop "forge/$mc/deps/forge")
    env+=(-e TYPE=FORGE -e FORGE_VERSION="${forge#"$mc"-}") ;;
  neoforge)
    env+=(-e TYPE=NEOFORGE -e NEOFORGE_VERSION="$(prop "neoforge/$mc/deps/neoforge")") ;;
  fabric)
    env+=(-e TYPE=FABRIC -e FABRIC_LOADER_VERSION="$(prop deps/fabric_loader)"
      -e MODRINTH_PROJECTS="fabric-api:$(prop "fabric/$mc/deps/fabric_api")") ;;
  *) echo "unknown loader: $loader" >&2; exit 2 ;;
esac

fail() {
  echo "::error::$target: $1"
  docker logs "$name" 2>&1 | tail -n 150 || true
  docker rm -f "$name" >/dev/null 2>&1 || true
  exit 1
}

docker rm -f "$name" >/dev/null 2>&1 || true
echo "Starting $target in $image"
docker run -d --name "$name" "${env[@]}" \
  -v "$(realpath "$jar"):/mods/$(basename "$jar"):ro" "$image" >/dev/null

started=$(timeout 900 bash -c "docker logs -f '$name' 2>&1 | grep -m1 -E 'Done \\(|Exception in server tick loop|Crash report|Failed to start'" || true)
case "$started" in
  *"Done ("*) echo "Server started" ;;
  *) fail "server did not start: ${started:-container exited or timed out}" ;;
esac

rcon() { docker exec "$name" rcon-cli "$@" | sed 's/\x1b\[[0-9;]*m//g'; }

info=$(rcon uplink)
echo "/uplink -> $info"
version=$(basename "$jar")
version=${version#uplink-}
version=${version%%+*}
[[ "$info" == "Uplink $version (Minecraft $mc"* ]] || fail "/uplink returned: $info (expected version $version)"

status=$(rcon uplink status)
echo "/uplink status -> $status"
[[ "$status" == *"Web server: listening on http://127.0.0.1:25580"* ]] || fail "/uplink status returned: $status"
# Right after start the server is still warming up, so only the format is checked.
[[ "$status" =~ TPS\ [0-9]+\.[0-9]\ \(1m\ [0-9]+\.[0-9]\),\ MSPT ]] || fail "/uplink status shows no TPS: $status"

tick=$(docker exec "$name" bash -c 'exec 3<>/dev/tcp/127.0.0.1/25580
printf "GET /api/v1/server/tick HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n" >&3
cat <&3' | tr -d '\r')
# Only the status line; no `head` in the pipe, it would end the pipe early under pipefail.
tick=${tick%%$'\n'*}
echo "tick (anonymous) -> $tick"
[[ "$tick" == "HTTP/1.1 401 Unauthorized" ]] || fail "/api/v1/server/tick without login: $tick"

health=$(docker exec "$name" bash -c 'exec 3<>/dev/tcp/127.0.0.1/25580
printf "GET /api/v1/health HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n" >&3
cat <&3' | tr -d '\r')
echo "health -> $(head -n1 <<<"$health") $(tail -n1 <<<"$health")"
[[ "$(head -n1 <<<"$health")" == "HTTP/1.1 200 OK" ]] || fail "health status: $(head -n1 <<<"$health")"
[[ "$(tail -n1 <<<"$health")" == '{"status":"ok"}' ]] || fail "health body: $(tail -n1 <<<"$health")"

rebinding=$(docker exec "$name" bash -c 'exec 3<>/dev/tcp/127.0.0.1/25580
printf "GET /api/v1/health HTTP/1.1\r\nHost: evil.example\r\nConnection: close\r\n\r\n" >&3
cat <&3' | tr -d '\r')
rebinding=${rebinding%%$'\n'*}
echo "unknown Host -> $rebinding"
[[ "$rebinding" == "HTTP/1.1 400 Bad Request" ]] || fail "unknown Host header was not rejected: $rebinding"

granted=$(rcon uplink admin grant smoketester)
[[ "$granted" == *"Granted the Uplink admin role to smoketester"* ]] || fail "admin grant returned: $granted"
sleep 1 # grants are written by a background thread
grep -q '"name": "smoketester"' <<<"$(docker exec "$name" cat /data/world/uplink/admins.json 2>/dev/null)" ||
  fail "admin grant was not written to world/uplink/admins.json"
revoked=$(rcon uplink admin revoke smoketester)
[[ "$revoked" == *"Revoked the Uplink admin role from smoketester"* ]] || fail "admin revoke returned: $revoked"
echo "admin grant/revoke -> ok"

sessions=$(docker exec "$name" cat /data/world/uplink/sessions.json 2>/dev/null || true)
grep -q '"keyFingerprint": "' <<<"$sessions" || fail "world/uplink/sessions.json has no key fingerprint: $sessions"
loggedOut=$(rcon uplink sessions revoke smoketester)
[[ "$loggedOut" == *"Logged out 0 browser(s) of smoketester"* ]] || fail "sessions revoke returned: $loggedOut"
echo "sessions -> fingerprint recorded, revoke ok"

config=$(docker exec "$name" cat /data/config/uplink.json 2>/dev/null || true)
grep -q '"schemaVersion": 1' <<<"$config" || fail "config/uplink.json was not written: $config"
echo "config -> written"

mode=$(docker exec "$name" stat -c %a /data/config/uplink/instance.key 2>/dev/null || true)
[[ "$mode" == 600 ]] || fail "instance key missing or not mode 600: '$mode'"
key=$(docker exec "$name" cat /data/config/uplink/instance.key | tr -d '[:space:]')
echo "instance key -> mode $mode"

docker stop -t 120 "$name" >/dev/null
logs=$(docker logs "$name" 2>&1)
grep -q "Uplink stopped" <<<"$logs" || fail "no 'Uplink stopped' in the shutdown log"
if grep -qF "$key" <<<"$logs"; then
  fail "the instance key appears in the log"
fi
if grep -nE '\[uplink[^]]*/(ERROR|WARN)\]|ERROR\]: .*[Uu]plink' <<<"$logs"; then
  fail "Uplink logged warnings or errors"
fi
docker rm "$name" >/dev/null
echo "Smoke test passed: $target"
