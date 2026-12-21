#!/usr/bin/env bash
set -euo pipefail
key=$(realpath "${1:?expected private signing key path}")
public=$(realpath "${2:?expected pinned public key path}")
cd "$(dirname "$0")/../artifacts"
sha256sum "Wrench-${3:?expected version}.zip" wrench.release WrenchSetup.exe WrenchSetup-linux-x64.tar.gz > SHA256SUMS
openssl pkeyutl -sign -rawin -inkey "$key" -in SHA256SUMS -out SHA256SUMS.sig
openssl pkeyutl -verify -rawin -pubin -inkey "$public" -in SHA256SUMS -sigfile SHA256SUMS.sig
sha256sum --check SHA256SUMS
