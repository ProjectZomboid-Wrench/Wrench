#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
agent=$PWD/Wrench.Agent/bin/Release/net10.0/wrench-agent.jar
openssl genpkey -algorithm Ed25519 -out "$work/test.pem"
openssl pkey -in "$work/test.pem" -pubout -out "$work/test.pub"
BOOTSTRAP_OUT="$work/wrench-bootstrap.jar" tools/build-bootstrap.sh "$work/test.pub"
for version in 42.23.9 42.23.10; do
    cp "$1" "$work/Wrench-$version.zip"
    python3 tools/sign-release.py "$work/Wrench-$version.zip" "$work/test.pem"
    if [[ $version == 42.23.9 ]]; then
        java -jar "$work/wrench-bootstrap.jar" install "$work"
    fi
done
javac --release 22 -cp "$agent:$work/wrench-bootstrap.jar" -d "$work" Wrench.Bootstrap/test/*.java
java -cp "$agent:$work/wrench-bootstrap.jar:$work" io.pznet.wrench.PromptTest
java -cp "$agent:$work/wrench-bootstrap.jar:$work" io.pznet.wrench.boot.UpdateTest "$work"
fixture="$PWD/Wrench.Tests/bin/Release/net11.0"
ln -sT "$fixture/dist/mods" "$work/mods"
# On developer machines the SDK can still be a preview. Use an explicitly supplied stable runtime.
if [[ -n ${WRENCH_TEST_RUNTIME:-} ]]; then ln -sT "$WRENCH_TEST_RUNTIME" "$work/runtime"; fi
java --enable-native-access=ALL-UNNAMED -Dwrench.test.nodecision -Dwrench.test.home="$work/home" \
    -Dwrench.test.pzmods="$fixture/pzmods" -javaagent:"$work/wrench-bootstrap.jar" \
    -cp "$fixture/classes" LuaDriver >"$work/driver.log" 2>&1 || { cat "$work/driver.log"; exit 1; }
grep '^WrenchHost.version=[0-9]' "$work/driver.log"
grep -Fm1 'Loaded Wrench.Tests.SampleMod' "$work/driver.log"
