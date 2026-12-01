#!/bin/sh
# Monorepo wrapper — delegates to backend Gradle wrapper.
set -e
ROOT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
cd "$ROOT_DIR/backend"
exec ./gradlew "$@"