#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

if [ ! -d "build/classes" ]; then
  "$ROOT/scripts/build.sh"
fi

CP="build/classes:lib/sqlite-jdbc-3.49.1.0.jar:lib/slf4j-api-2.0.16.jar:lib/slf4j-nop-2.0.16.jar"
exec java --enable-native-access=ALL-UNNAMED -cp "$CP" com.bomberman.client.ClientMain "$@"
