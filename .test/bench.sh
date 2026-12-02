#!/usr/bin/env bash
# R3 表达式热路径基准（纯离线，不启动服务端）
# 用法： .test/bench.sh
set -u

export PATH="/usr/bin:/bin:/c/Windows/System32:$PATH"

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT" || exit 1

JDK_BIN="/c/Program Files/Java/jdk-25.0.3/bin"
if [ ! -x "$JDK_BIN/javac" ]; then
  JDK_BIN="$(dirname "$(command -v javac)")"
fi

MVN="$ROOT/.tools/apache-maven-3.9.9/bin/mvn"
if [ ! -x "$MVN" ]; then
  MVN="$(command -v mvn)"
fi

echo "== 构建插件 =="
"$MVN" -o -q -f SilverEnchantments/pom.xml package -DskipTests || exit 1

# 类路径：cp.txt 只有 Paper API，EnumSet 的枚举常量需要 guava
CP="$(cat .test/cp.txt)"
GUAVA="$(ls "$HOME"/.m2/repository/com/google/guava/guava/*/guava-*.jar 2>/dev/null \
  | grep -v sources | grep -v javadoc | sort -V | tail -1)"
if [ -n "${GUAVA:-}" ]; then
  CP="$CP;$(cygpath -w "$GUAVA" 2>/dev/null || echo "$GUAVA")"
fi
FAILUREACCESS="$(ls "$HOME"/.m2/repository/com/google/guava/failureaccess/*/failureaccess-*.jar 2>/dev/null \
  | grep -v sources | sort -V | tail -1)"
if [ -n "${FAILUREACCESS:-}" ]; then
  CP="$CP;$(cygpath -w "$FAILUREACCESS" 2>/dev/null || echo "$FAILUREACCESS")"
fi

OUT=".test/benchout"
rm -rf "$OUT"
mkdir -p "$OUT"

"$JDK_BIN/javac" --release 21 -encoding UTF-8 -cp "$CP" -d "$OUT" .test/BenchExpr.java || exit 1
"$JDK_BIN/java" -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 \
  -cp "$CP;$OUT" BenchExpr
