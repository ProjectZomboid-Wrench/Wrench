#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
# Verify both packaged bootstraps can use the signed loader without a GitHub release.
tar -xzf artifacts/WrenchSetup-linux-x64.tar.gz -C "$work"
7z x -o"$work/windows" artifacts/WrenchSetup.exe >/dev/null
cmp LICENSE "$work/LICENSE"
cmp LICENSE "$work/windows/wrench/LICENSE"
cmp "$work/SOURCE.txt" "$work/windows/wrench/SOURCE.txt"
unzip -p "$work"/Wrench-*.zip LICENSE | cmp - LICENSE
unzip -p "$work"/Wrench-*.zip SOURCE.txt | cmp - "$work/SOURCE.txt"
cmp "$work/windows/wrench/wrench-bootstrap.jar" "$work/wrench-bootstrap.jar"
cmp artifacts/wrench.release "$work/wrench.release"
cmp artifacts/wrench.release "$work/windows/\$PLUGINSDIR/release/wrench.release"
java -jar "$work/wrench-bootstrap.jar" install "$work"
java -jar "$work/windows/wrench/wrench-bootstrap.jar" install "$work/windows/\$PLUGINSDIR/release"

# Exercise the real Linux scripts without writing to a game or Steam profile.
game="$work/Test Library/ProjectZomboid/projectzomboid"
mkdir -p "$game/jre64/bin" "$game/wrench/mods"
ln -s "$(command -v java)" "$game/jre64/bin/java"
touch "$game/projectzomboid.jar" "$game/wrench/mods/keep"
"$work/install.sh" "$game/.." </dev/null
cmp LICENSE "$game/wrench/LICENSE"
cmp "$work/SOURCE.txt" "$game/wrench/SOURCE.txt"
version=$(cat "$game/wrench/active")
dll="wrench/versions/$version/host/Wrench.Host.dll"
echo damaged > "$game/$dll"
"$work/install.sh" "$game" </dev/null
cmp "$game/$dll" "$work/versions/$version/host/Wrench.Host.dll"
printf '%s\n' '[[ $JDK_JAVA_OPTIONS == *wrench-bootstrap.jar=server* && $1 == "test arg" ]]' > "$game/start-server.sh"
"$work/install-dedicated.sh" "$game"
"$game/wrench/start-wrench.sh" "test arg"
test -f "$game/wrench/mods/keep"
# Follow the documented manual removal procedure in the disposable game directory.
mv "$game/wrench" "$game/wrench.disabled"
test ! -e "$game/wrench/wrench-bootstrap.jar"
test -f "$game/wrench.disabled/mods/keep"
test -f "$game/projectzomboid.jar" && test -f "$game/start-server.sh"
echo "PASS Linux client install, repair, server wrapper and reversible removal"
