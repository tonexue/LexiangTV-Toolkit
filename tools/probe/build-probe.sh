#!/usr/bin/env bash
# Rebuild app/src/main/assets/lxprobe.dex from Probe.java.
# Run from Git Bash:  bash tools/probe/build-probe.sh
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"
JDK="$ROOT/.toolchain/jdk/jdk-17.0.21.1+2/bin"
D8JAR="$ROOT/.toolchain/sdk/build-tools/35.0.0/lib/d8.jar"
ANDROID_JAR="$ROOT/.toolchain/sdk/platforms/android-36/android.jar"
ASSETS="$ROOT/lexiang-tool/app/src/main/assets"
WORK="$HERE/.build"

mkdir -p "$WORK/classes" "$WORK/dex" "$ASSETS"
AJ="$(cygpath -w "$ANDROID_JAR")"
DJ="$(cygpath -w "$D8JAR")"
SRC="$(cygpath -w "$HERE/com/lexiang/probe/Probe.java")"
CLSDIR="$(cygpath -w "$WORK/classes")"
CLSFILE="$(cygpath -w "$WORK/classes/com/lexiang/probe/Probe.class")"
DEXOUT="$(cygpath -w "$WORK/dex")"

export MSYS_NO_PATHCONV=1
"$JDK/javac.exe" -source 8 -target 8 -nowarn -cp "$AJ" -d "$CLSDIR" "$SRC"
"$JDK/java.exe" -cp "$DJ" com.android.tools.r8.D8 --lib "$AJ" --min-api 24 --output "$DEXOUT" "$CLSFILE"
cp "$WORK/dex/classes.dex" "$ASSETS/lxprobe.dex"
rm -rf "$WORK"
echo "wrote $ASSETS/lxprobe.dex"
