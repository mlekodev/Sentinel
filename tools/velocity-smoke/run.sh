#!/usr/bin/env bash
# Starts the newest Velocity build with Sentinel, pings it once through the full pipeline and fails on
# any sign that Sentinel did not load or could not hook into the proxy.
#
# Usage: tools/velocity-smoke/run.sh <path to Sentinel-Velocity jar> [velocity version, default: newest]
set -euo pipefail

jar="$(realpath "$1")"
version="${2:-}"
work="$(mktemp -d)"
trap 'kill "${pid:-0}" 2>/dev/null || true; rm -rf "$work"' EXIT

api="https://fill.papermc.io/v3/projects/velocity"
if [ -z "$version" ]; then
  version="$(curl -fsS "$api" | python3 -I -c '
import json, sys
groups = json.load(sys.stdin)["versions"]
newest = max(groups, key=lambda g: tuple(int(p) for p in g.split(".")))
print(groups[newest][0])')"
fi
url="$(curl -fsS "$api/versions/$version/builds" | python3 -I -c '
import json, sys
builds = json.load(sys.stdin)
print(next(iter(builds[0]["downloads"].values()))["url"])')"
echo "Velocity $version: $url"

mkdir -p "$work/plugins"
curl -fsSLo "$work/velocity.jar" "$url"
cp "$jar" "$work/plugins/"
# Sentinel needs PacketEvents as its own plugin; always test against its newest Velocity release.
pe_url="$(curl -fsS -H 'User-Agent: Sentinel-Antibot' \
  'https://api.modrinth.com/v2/project/packetevents/version?loaders=%5B%22velocity%22%5D' | python3 -I -c '
import json, sys
release = json.load(sys.stdin)[0]
print(next(f["url"] for f in release["files"] if not f["filename"].endswith("-sources.jar")))')"
echo "PacketEvents: $pe_url"
curl -fsSLo "$work/plugins/packetevents.jar" "$pe_url"
port=25599

(cd "$work" && exec java -Xmx512m -jar velocity.jar > log.txt 2>&1 < /dev/null) &
pid=$!

for _ in $(seq 1 120); do
  grep -q "Done (" "$work/log.txt" 2>/dev/null && break
  kill -0 "$pid" 2>/dev/null || { cat "$work/log.txt"; echo "Velocity exited early"; exit 1; }
  sleep 1
done
grep -q "Done (" "$work/log.txt" || { cat "$work/log.txt"; echo "Velocity did not start"; exit 1; }

# Restart on a fixed port, so the ping does not depend on the generated default.
kill "$pid"; wait "$pid" 2>/dev/null || true
sed -i -E "s/^bind = .*/bind = \"127.0.0.1:$port\"/" "$work/velocity.toml"
: > "$work/log.txt"
(cd "$work" && exec java -Xmx512m -jar velocity.jar > log.txt 2>&1 < /dev/null) &
pid=$!
for _ in $(seq 1 120); do
  grep -q "Done (" "$work/log.txt" 2>/dev/null && break
  sleep 1
done

python3 -I "$(dirname "$(realpath "$0")")/ping.py" 127.0.0.1 "$port"
sleep 1
cat "$work/log.txt"

fail=0
grep -q "Loaded plugin sentinel" "$work/log.txt" || { echo "FAIL: Sentinel did not load"; fail=1; }
grep -q "Loaded plugin packetevents" "$work/log.txt" || { echo "FAIL: PacketEvents did not load"; fail=1; }
grep -q "Could not hook into Velocity" "$work/log.txt" && { echo "FAIL: packet limiter hook failed"; fail=1; }
grep -qE "Exception|Error" <(grep -i -A3 "sentinel" "$work/log.txt") && { echo "FAIL: Sentinel logged an error"; fail=1; }
exit "$fail"
