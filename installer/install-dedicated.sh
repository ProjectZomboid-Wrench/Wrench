#!/usr/bin/env bash
set -euo pipefail
export WRENCH_ROLE=server
exec bash "$(dirname "$0")/install.sh" "${1:?Pass the directory containing start-server.sh}"
