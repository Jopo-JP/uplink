#!/usr/bin/env bash
# Dedicated-server smoke test for one Stonecutter target in itzg/minecraft-server.
#
# Usage: scripts/smoke-test.sh <target> <jar> [image]
#   target  e.g. 1.20.1-forge, 1.21.1-fabric
#   jar     the built Uplink jar for that target
#   image   Docker image (default: itzg/minecraft-server with the Java version of the target)
#
# Starts a server with the jar and checks: /uplink and /uplink status via RCON; inside the
# container the web UI (index.html with CSP), GET /api/v1/health, that /api/v1/server/tick and
# /api/v1/events need a login, that an unknown Host header is rejected and that a login challenge
# can be created and polled; admin grant/revoke and world/uplink/admins.json; the credential
# store's key fingerprint, /uplink sessions revoke and API token rules; the history database; the
# default config/uplink.json; the instance key (mode 600, never logged). Then stops the server and
# checks the shutdown log and the recorded history samples (needs sqlite3 on the host).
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

command -v sqlite3 >/dev/null || { echo "sqlite3 is required" >&2; exit 2; }

# Integrations under test on this target: the tested version, pinned by hash (ADR 0010).
extra_mods=()
flux_expected=""
if [[ "$target" == "1.20.1-forge" ]]; then
  cache=${XDG_CACHE_HOME:-$HOME/.cache}/uplink-smoke
  flux="$cache/FluxNetworks-1.20.1-7.2.1.15.jar"
  if [[ ! -f "$flux" ]]; then
    mkdir -p "$cache"
    curl -fsSL -o "$flux.part" \
      https://cursemaven.com/curse/maven/flux-networks-248020/5234697/flux-networks-248020-5234697.jar
    mv "$flux.part" "$flux"
  fi
  echo "8d24f39b6e1b2d83426a28a62ae0b65294b7e6e925e39a26b62f8ae077f54a89  $flux" | sha256sum -c --quiet ||
    { echo "Flux Networks jar has an unexpected hash" >&2; rm -f "$flux"; exit 2; }
  extra_mods+=(-v "$flux:/mods/$(basename "$flux"):ro")
  flux_expected="Flux Networks 7.2.1.15: active, 0 networks"
fi

fail() {
  echo "::error::$target: $1"
  docker logs "$name" 2>&1 | tail -n 150 || true
  docker rm -f "$name" >/dev/null 2>&1 || true
  exit 1
}

docker rm -f "$name" >/dev/null 2>&1 || true
echo "Starting $target in $image"
docker run -d --name "$name" "${env[@]}" "${extra_mods[@]}" \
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
[[ "$status" =~ Server:\ $loader\ [0-9][^,]*,\ [0-9]+\ mods ]] || fail "/uplink status shows no loader version: $status"
[[ "$status" =~ History:\ recording\ \(schema\ 3,\ [0-9]+\ s\ recorded,\ [0-9.]+\ of\ 1024\ MiB,\ 0\ writes\ dropped\) ]] ||
  fail "/uplink status shows no history: $status"
if [[ -n "$flux_expected" ]]; then
  [[ "$status" == *"$flux_expected"* ]] || fail "/uplink status shows no active Flux integration: $status"
  echo "integrations -> $flux_expected"
fi
[[ "$status" =~ JVM:\ [0-9]+\.[0-9]\ /\ [0-9]+\.[0-9]\ GiB ]] || fail "/uplink status shows no JVM memory: $status"
[[ "$status" =~ Players:\ 0/20 ]] || fail "/uplink status shows no player count: $status"
[[ "$status" =~ minecraft:overworld:\ [1-9][0-9]*\ chunks,\ [0-9]+\ entities,\ tick\ [0-9]+\.[0-9]\ ms ]] ||
  fail "/uplink status shows no overworld sample: $status"
# Right after start the server is still warming up, so only the format is checked.
[[ "$status" =~ TPS\ [0-9]+\.[0-9]\ \(1m\ [0-9]+\.[0-9]\),\ MSPT ]] || fail "/uplink status shows no TPS: $status"

# http <method> <path> [header lines...]: raw HTTP/1.1 request inside the container (the web
# server only listens on 127.0.0.1 there). Prints the response with CRs removed.
http() {
  local method=$1 path=$2 extra="" request
  shift 2
  for header in "$@"; do extra+="$header"$'\r\n'; done
  # printf -v keeps the trailing CRLF CRLF; command substitution would strip it.
  printf -v request '%s %s HTTP/1.1\r\n%sConnection: close\r\n\r\n' "$method" "$path" "$extra"
  printf '%s' "$request" |
    docker exec -i "$name" bash -c 'exec 3<>/dev/tcp/127.0.0.1/25580; cat >&3; cat <&3' | tr -d '\r'
}
# Only the status line; no `head` in a pipe, it would end the pipe early under pipefail.
status_line() { printf '%s' "${1%%$'\n'*}"; }
csrf=("Host: localhost:25580" "Origin: http://localhost:25580" "X-Uplink-CSRF: 1")

tick=$(status_line "$(http GET /api/v1/server/tick "Host: localhost")")
echo "tick (anonymous) -> $tick"
[[ "$tick" == "HTTP/1.1 401 Unauthorized" ]] || fail "/api/v1/server/tick without login: $tick"

events=$(status_line "$(http GET /api/v1/events "Host: localhost" "Accept: text/event-stream")")
echo "events (anonymous) -> $events"
[[ "$events" == "HTTP/1.1 401 Unauthorized" ]] || fail "/api/v1/events without login: $events"

history_api=$(status_line "$(http GET "/api/v1/history?series=tps" "Host: localhost")")
echo "history (anonymous) -> $history_api"
[[ "$history_api" == "HTTP/1.1 401 Unauthorized" ]] || fail "/api/v1/history without login: $history_api"

health=$(http GET /api/v1/health "Host: localhost")
echo "health -> $(status_line "$health") ${health##*$'\n'}"
[[ "$(status_line "$health")" == "HTTP/1.1 200 OK" ]] || fail "health status: $(status_line "$health")"
[[ "${health##*$'\n'}" == '{"status":"ok"}' ]] || fail "health body: ${health##*$'\n'}"

ui=$(http GET / "Host: localhost:25580")
[[ "$(status_line "$ui")" == "HTTP/1.1 200 OK" ]] || fail "web UI: $(status_line "$ui")"
grep -q '<div id="root">' <<<"$ui" || fail "web UI did not serve index.html"
grep -qi "^Content-Security-Policy: default-src 'self'" <<<"$ui" || fail "web UI has no Content-Security-Policy"
echo "web UI -> index.html with CSP"

rebinding=$(status_line "$(http GET /api/v1/health "Host: evil.example")")
echo "unknown Host -> $rebinding"
[[ "$rebinding" == "HTTP/1.1 400 Bad Request" ]] || fail "unknown Host header was not rejected: $rebinding"

challenge=$(http POST /api/v1/login/challenges "${csrf[@]}" "Content-Length: 0")
[[ "$(status_line "$challenge")" == "HTTP/1.1 201 Created" ]] || fail "login challenge: $challenge"
[[ "$challenge" =~ \"code\":\"[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{6}\" ]] || fail "login challenge has no code: $challenge"
login_cookie=$(grep -o 'uplink_login=[A-Za-z0-9_-]*' <<<"$challenge" || true)
[[ -n "$login_cookie" ]] || fail "login challenge set no uplink_login cookie: $challenge"
pending=$(status_line "$(http POST /api/v1/login/session "${csrf[@]}" "Cookie: $login_cookie" "Content-Length: 0")")
[[ "$pending" == "HTTP/1.1 202 Accepted" ]] || fail "login session before /uplink link: $pending"
echo "login -> challenge 201, poll 202"

granted=$(rcon uplink admin grant smoketester)
[[ "$granted" == *"Granted the Uplink admin role to smoketester"* ]] || fail "admin grant returned: $granted"
sleep 1 # grants are written by a background thread
grep -q '"name": "smoketester"' <<<"$(docker exec "$name" cat /data/world/uplink/admins.json 2>/dev/null)" ||
  fail "admin grant was not written to world/uplink/admins.json"
revoked=$(rcon uplink admin revoke smoketester)
[[ "$revoked" == *"Revoked the Uplink admin role from smoketester"* ]] || fail "admin revoke returned: $revoked"
echo "admin grant/revoke -> ok"

credentials=$(docker exec "$name" cat /data/world/uplink/credentials.json 2>/dev/null || true)
grep -q '"keyFingerprint": "' <<<"$credentials" || fail "world/uplink/credentials.json has no key fingerprint: $credentials"
loggedOut=$(rcon uplink sessions revoke smoketester)
[[ "$loggedOut" == *"Logged out 0 browser(s) of smoketester"* ]] || fail "sessions revoke returned: $loggedOut"
echo "sessions -> fingerprint recorded, revoke ok"

refused=$(rcon uplink token create smoke)
[[ "$refused" == *"Create API tokens in game"* ]] || fail "token create from the console was not refused: $refused"
[[ "$(rcon uplink token list)" == *"No API tokens"* ]] || fail "token list failed"
bearer=$(status_line "$(http GET /api/v1/server/tick "Host: localhost" "Authorization: Bearer uplink_aaaaaaaa_forged")")
[[ "$bearer" == "HTTP/1.1 401 Unauthorized" ]] || fail "invalid API token was not rejected: $bearer"
echo "api tokens -> console refused, invalid bearer 401"

config=$(docker exec "$name" cat /data/config/uplink.json 2>/dev/null || true)
grep -q '"schemaVersion": 1' <<<"$config" || fail "config/uplink.json was not written: $config"
grep -q '"maxSizeMb": 1024' <<<"$config" || fail "config/uplink.json has no history budget: $config"
echo "config -> written"

mode=$(docker exec "$name" stat -c %a /data/config/uplink/instance.key 2>/dev/null || true)
[[ "$mode" == 600 ]] || fail "instance key missing or not mode 600: '$mode'"
key=$(docker exec "$name" cat /data/config/uplink/instance.key | tr -d '[:space:]')
echo "instance key -> mode $mode"

docker exec "$name" test -s /data/world/uplink/history.db || fail "world/uplink/history.db was not created"
echo "history -> world/uplink/history.db"

backup=$(rcon uplink history backup)
echo "/uplink history backup -> $backup"
for _ in $(seq 1 30); do
  backup_file=$(docker exec "$name" sh -c 'ls /data/world/uplink/backups/history-*.db 2>/dev/null' || true)
  [[ -n "$backup_file" ]] && break
  sleep 1
done
[[ -n "$backup_file" ]] || fail "/uplink history backup wrote no file: $backup"

docker stop -t 120 "$name" >/dev/null
logs=$(docker logs "$name" 2>&1)
grep -q "Uplink stopped" <<<"$logs" || fail "no 'Uplink stopped' in the shutdown log"
if grep -qF "$key" <<<"$logs"; then
  fail "the instance key appears in the log"
fi
if grep -nE '\[uplink[^]]*/(ERROR|WARN)\]|ERROR\]: .*[Uu]plink' <<<"$logs"; then
  fail "Uplink logged warnings or errors"
fi

# The stopped server must have written samples, the partial minute and its session end.
history_dir=$(mktemp -d)
docker cp "$name:/data/world/uplink/." "$history_dir" >/dev/null
db="$history_dir/history.db"
backup_check=$(sqlite3 "$history_dir/backups/$(basename "$backup_file")" "PRAGMA integrity_check; SELECT count(*) FROM sessions")
seconds=$(sqlite3 "$db" "SELECT count(*) FROM samples s JOIN series r ON r.id = s.series WHERE r.name = 'tps' AND tier = 0")
minutes=$(sqlite3 "$db" "SELECT count(*) FROM samples s JOIN series r ON r.id = s.series WHERE r.name = 'mspt' AND tier = 1")
runtime=$(sqlite3 "$db" "SELECT value FROM meta WHERE key = 'runtime'")
stopped=$(sqlite3 "$db" "SELECT count(*) FROM sessions WHERE stopped_at IS NOT NULL")
rm -rf "$history_dir"
[[ "$backup_check" == ok$'\n'[1-9]* ]] || fail "history backup is not a valid database: $backup_check"
(( seconds > 0 && minutes > 0 && runtime >= seconds && stopped == 1 )) ||
  fail "history incomplete: $seconds tps seconds, $minutes mspt minutes, runtime $runtime, $stopped stopped sessions"
echo "history -> $seconds s of TPS, runtime $runtime s, session closed, backup valid"

docker rm "$name" >/dev/null
echo "Smoke test passed: $target"
