#!/usr/bin/env bash
# Shrinks the core code and its libraries with R8 and the app's rules (as the release build does), then
# runs both Claude calls against a local fake API. Fails if the shrunk code can't talk to Claude.
set -euo pipefail
R8_VERSION="${R8_VERSION:-8.7.18}"
dir=core/build/probe
./gradlew :core:probeInputs --no-configuration-cache -q
curl -sSfL -o "$dir/r8.jar" "https://dl.google.com/android/maven2/com/android/tools/r8/$R8_VERSION/r8-$R8_VERSION.jar"

# Rules that libraries ship inside their jars, which the Android build also applies.
rm -rf "$dir/rules" && mkdir -p "$dir/rules"
for j in "$dir"/libs/*.jar; do
  entries=$(unzip -Z1 "$j" 2>/dev/null | grep -E '^META-INF/(proguard/[^/]+\.pro|com\.android\.tools/r8/[^/]+\.pro)$' || true)
  for e in $entries; do
    unzip -p "$j" "$e" > "$dir/rules/$(basename "$j" .jar)--$(basename "$e")"
  done
done

(cd "$dir/probe" && jar cf ../probe.jar .)
rules=()
for r in "$dir"/rules/*.pro; do rules+=(--pg-conf "$r"); done
echo "Library rules: $(ls "$dir/rules" | tr '\n' ' ')"

shrink_and_run() {
  local out="$1"; shift
  java -cp "$dir/r8.jar" com.android.tools.r8.R8 --release --classfile --pg-compat \
    --lib "$JAVA_HOME" --output "$out" \
    --pg-conf app/proguard-rules.pro --pg-conf tools/probe.pro "${rules[@]}" "$@" \
    "$dir"/libs/*.jar "$dir/probe.jar" 2>"$out.log" || { tail -20 "$out.log"; return 1; }
  echo "Shrunk jar: $(du -h "$out" | cut -f1)"
  java -cp "$out" dev.autumn852.kit.core.probe.ClaudeProbe 2>&1 | head -8
  return "${PIPESTATUS[0]}"
}

if [ -n "${PROBE_VARIANTS:-}" ]; then
  # Diagnosis only: try extra rule sets and report which ones work. Never fails the build.
  for v in tools/probe-variants/*.pro; do
    echo "=== Variant $(basename "$v")"
    shrink_and_run "$dir/variant.jar" --pg-conf "$v" && echo "=== $(basename "$v"): WORKS" || echo "=== $(basename "$v"): fails"
  done
fi
echo "=== Rules as shipped"
shrink_and_run "$dir/shrunk.jar"
