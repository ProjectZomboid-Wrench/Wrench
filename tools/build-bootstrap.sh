#!/usr/bin/env bash
set -euo pipefail
# Pass the public Ed25519 PEM, never the signing key.
key=$(realpath "${1:?expected release public key PEM}")
cd "$(dirname "$0")/.."
classes=$(mktemp -d)
trap 'rm -rf "$classes"' EXIT
mkdir -p artifacts
openssl pkey -pubin -in "$key" -outform DER -out "$classes/release.der"
javac --release 22 -cp Wrench.Agent/bin/Release/net10.0/wrench-agent.jar -d "$classes" Wrench.Bootstrap/src/io/pznet/wrench/boot/*.java
jar --create --file "${BOOTSTRAP_OUT:-artifacts/wrench-bootstrap.jar}" --manifest Wrench.Bootstrap/MANIFEST.MF -C "$classes" .
