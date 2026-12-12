#!/usr/bin/env bash
# 离线回归测试：R1 配置校验/原子重载 + R2 执行链语义 + UI 文案/排版 + R11 诊断统计 + R3 表达式 + R4 状态与冷却 + R6 目标选择
# 用法： .test/run-tests.sh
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
"$MVN" -o -q -f SilverEnchantments/pom.xml package || exit 1

# 类路径：优先用本机生成的 cp-full.txt，缺失时从 cp.txt + guava 现拼
if [ -f .test/cp-full.txt ]; then
  CP="$(cat .test/cp-full.txt)"
else
  CP="$(cat .test/cp.txt)"
  GUAVA="$(ls "$HOME"/.m2/repository/com/google/guava/guava/*/guava-*.jar 2>/dev/null \
    | grep -v sources | grep -v javadoc | sort -V | tail -1)"
  if [ -n "${GUAVA:-}" ]; then
    CP="$CP;$(cygpath -w "$GUAVA" 2>/dev/null || echo "$GUAVA")"
  fi
fi

OUT=".test/out"
rm -rf "$OUT"
mkdir -p "$OUT" .test/tmp

echo "== 编译测试 =="
"$JDK_BIN/javac" --release 21 -encoding UTF-8 -cp "$CP" -d "$OUT" \
  .test/LoadTest.java .test/ChainTest.java .test/UiTest.java .test/DiagTest.java \
  .test/ExprTest.java .test/StateTest.java .test/TargetTest.java .test/R8ExampleLoadTest.java .test/CatalogBatchTest.java || exit 1

echo "== R1 配置校验 =="
"$JDK_BIN/java" -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 \
  -cp "$CP;$OUT" LoadTest || FAIL=1

echo "== R2 执行链 =="
"$JDK_BIN/java" -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 \
  -cp "$CP;$OUT" ChainTest || FAIL=1

echo "== UI 文案与排版 =="
"$JDK_BIN/java" -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 \
  -cp "$CP;$OUT" UiTest || FAIL=1

echo "== R11 诊断统计 =="
"$JDK_BIN/java" -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 \
  -cp "$CP;$OUT" DiagTest || FAIL=1

echo "== R3 表达式语义 =="
"$JDK_BIN/java" -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 \
  -cp "$CP;$OUT" ExprTest || FAIL=1

echo "== R4 状态与冷却 =="
"$JDK_BIN/java" -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 \
  -cp "$CP;$OUT" StateTest || FAIL=1

echo "== R6 目标选择 =="
"$JDK_BIN/java" -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 \
  -cp "$CP;$OUT" TargetTest || FAIL=1

echo "== R8 optional examples =="
"$JDK_BIN/java" -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 \
  -cp "$CP;$OUT" R8ExampleLoadTest || FAIL=1

echo "== Packaged catalog =="
"$JDK_BIN/java" "-Djava.io.tmpdir=$ROOT/.test/tmp" -Dfile.encoding=UTF-8 \
  -cp "$CP;$OUT" CatalogBatchTest || FAIL=1

exit "${FAIL:-0}"
