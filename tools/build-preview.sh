#!/usr/bin/env bash
# Only for disposable GitHub Actions previews. A new build uses a different trust root.
set -euo pipefail
cd "$(dirname "$0")/.."
version=${1:?expected preview version}
[[ $version =~ ^0\.0\.[0-9]+$ ]] || exit 1
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
openssl genpkey -algorithm Ed25519 -out "$work/preview.pem"
openssl pkey -in "$work/preview.pem" -pubout -out "$work/preview.pub"
python3 tools/sign-release.py "artifacts/Wrench-$version.zip" "$work/preview.pem"
tools/build-bootstrap.sh "$work/preview.pub"
tools/build-installers.sh "$version"

tools/test-installers.sh
tools/sign-checksums.sh "$work/preview.pem" "$work/preview.pub" "$version"
