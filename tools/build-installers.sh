#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
stage=$(mktemp -d)
trap 'rm -rf "$stage"' EXIT
cp installer/{install.sh,install-dedicated.sh,wrench.nsi,start-wrench.cmd,runtime.ps1} artifacts/wrench-bootstrap.jar "$stage/"
bundle=()
flags=()
if [[ -n ${1:-} ]]; then
    [[ $1 =~ ^0\.0\.[0-9]+$ ]] || exit 1
    bundle=(wrench.release "Wrench-$1.zip")
    flags=("-DBUNDLED_LOADER=$1")
    cp artifacts/wrench.release "artifacts/Wrench-$1.zip" "$stage/"
fi
tar -czf artifacts/WrenchSetup-linux-x64.tar.gz -C "$stage" install.sh install-dedicated.sh wrench-bootstrap.jar "${bundle[@]}"
"${WINCC:-x86_64-w64-mingw32-gcc}" -Os -s -shared installer/wrench-agent.c -o "$stage/wrench-agent.dll"
(cd "$stage" && makensis -V2 "${flags[@]}" wrench.nsi)
cp "$stage/WrenchSetup.exe" artifacts/
