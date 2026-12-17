#!/usr/bin/env bash
# 通用 Android 构建脚本（四川构建机 /www/build/tools/build.sh）
#
# 用法：
#   build.sh <项目配置.conf> check     只做 Kotlin 编译检查，最快，开发中用
#   build.sh <项目配置.conf> release   打 release 包（R8），测试前打一次
#   build.sh <项目配置.conf> stop      停掉常驻的构建守护进程（一般不用）
#
# 守护进程、构建缓存、配置缓存都在 $GRADLE_USER_HOME/gradle.properties 里全局开启，
# 不要加 --no-daemon，也不要 clean，否则缓存全部作废。
set -Eeuo pipefail
CONF=${1:?用法: build.sh <项目配置.conf> check|release|stop}
MODE=${2:-check}
# shellcheck disable=SC1090
source "$CONF"
source /www/build/android-env.sh
[ -n "${BUILD_ENV:-}" ] && source "$BUILD_ENV"
MODULE=${MODULE:-app}
cd "$REPO_DIR"
echo "sdk.dir=$ANDROID_HOME" > local.properties
chmod +x gradlew

LOG=/tmp/build-$(basename "$REPO_DIR").log
START=$(date +%s)
case "$MODE" in
  check)   TASK=":$MODULE:compileReleaseKotlin" ;;
  release) TASK=":$MODULE:assembleRelease" ;;
  stop)    ./gradlew --stop; exit 0 ;;
  *)       echo "未知模式 $MODE"; exit 1 ;;
esac
set +e
./gradlew "$TASK" --console=plain > "$LOG" 2>&1
RC=$?
set -e
grep -E '^e: |What went wrong|BUILD (SUCCESSFUL|FAILED)|Configuration cache entry' -A3 "$LOG" | head -80
echo "用时 $(( $(date +%s) - START )) 秒，完整日志 $LOG"
if [ "$MODE" = release ] && [ $RC = 0 ]; then
  ls -la "$MODULE"/build/outputs/apk/release/*.apk
fi
exit $RC
