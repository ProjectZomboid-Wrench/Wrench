#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
stage=$(mktemp -d)
trap 'rm -rf "$stage"' EXIT
cp installer/{install.sh,install-dedicated.sh,wrench.nsi,start-wrench.cmd,runtime.ps1} artifacts/wrench-bootstrap.jar "$stage/"
tar -czf artifacts/WrenchSetup-linux-x64.tar.gz -C "$stage" install.sh install-dedicated.sh wrench-bootstrap.jar
"${WINCC:-x86_64-w64-mingw32-gcc}" -Os -s -shared installer/wrench-agent.c -o "$stage/wrench-agent.dll"
(cd "$stage" && makensis -V2 wrench.nsi)
cp "$stage/WrenchSetup.exe" artifacts/
