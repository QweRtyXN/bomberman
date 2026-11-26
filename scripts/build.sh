#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

mkdir -p lib build/classes build/test-classes

download_if_missing() {
  local name="$1"
  local url="$2"
  if [ ! -f "lib/$name" ]; then
    echo "Downloading $name..."
    curl -fSL "$url" -o "lib/$name"
  fi
}

download_if_missing "sqlite-jdbc-3.49.1.0.jar" \
  "https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/3.49.1.0/sqlite-jdbc-3.49.1.0.jar"
download_if_missing "slf4j-api-2.0.16.jar" \
  "https://repo1.maven.org/maven2/org/slf4j/slf4j-api/2.0.16/slf4j-api-2.0.16.jar"
download_if_missing "slf4j-nop-2.0.16.jar" \
  "https://repo1.maven.org/maven2/org/slf4j/slf4j-nop/2.0.16/slf4j-nop-2.0.16.jar"

CP="lib/sqlite-jdbc-3.49.1.0.jar:lib/slf4j-api-2.0.16.jar:lib/slf4j-nop-2.0.16.jar"

echo "Copying resources (fonts)..."
if [ -d "src/main/resources" ]; then
  cp -R src/main/resources/. build/classes/
fi

echo "Compiling main sources (--release 17)..."
find src/main/java -name "*.java" > build/main_sources.txt
javac --release 17 -encoding UTF-8 -cp "$CP" -d build/classes @build/main_sources.txt

echo "Compiling test sources (--release 17)..."
find src/test/java -name "*.java" > build/test_sources.txt
javac --release 17 -encoding UTF-8 -cp "build/classes:$CP" -d build/test-classes @build/test_sources.txt

echo "Build succeeded!"
