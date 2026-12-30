#!/bin/sh
# Compatibility entry point; maintenance.py owns locking, validation and retention.
set -eu
SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
exec /usr/bin/python3 "$SCRIPT_DIR/maintenance.py" --root "${DEPLOY_ROOT:-/opt/latesteventschool}" backup "$@"
