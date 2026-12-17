#!/usr/bin/env bash
# 通用 Android 一键发布脚本（四川构建机 /www/build/tools/release.sh）
#
# 用法：
#   release.sh <项目配置.conf> [--dry-run]
#
# 发布前 AI 要做好的事：
#   1. 改好代码，在 app/build.gradle.kts 里把 versionName、versionCode 改成新版本
#   2. 更新 README、CHANGELOG（以及仓库里的官网目录，如果有）
#   3. 把本版更新说明写进 $REPO_DIR/.release-notes，每行一条（这个文件不提交）
#
# 需要的环境变量（只放在当前会话里，不写进任何文件）：
#   GH_TOKEN         GitHub fine-grained 令牌（只限本仓库，Contents 读写）
#   SECRET_PATTERNS  可选，用 | 分隔的密码片段；提交前会在改动里搜，搜到就中止
#
# 配置文件里的变量见 /www/build/tools/example.release.conf
set -Eeuo pipefail

CONF=${1:?用法: release.sh <项目配置.conf> [--dry-run]}
DRY=${2:-}
# shellcheck disable=SC1090
source "$CONF"
source /www/build/android-env.sh
[ -n "${BUILD_ENV:-}" ] && source "$BUILD_ENV"

: "${APP_NAME:?} ${REPO_DIR:?} ${GH_REPO:?} ${APK_NAME:?}"
MODULE=${MODULE:-app}
BRANCH=${BRANCH:-main}
REPO_APK_DIR=${REPO_APK_DIR:-release}
SITE_SRC=${SITE_SRC:-}
SITE_HOST=${SITE_HOST:-}
SITE_DIR=${SITE_DIR:-}
SITE_URL=${SITE_URL:-}
SITE_APK_DIR=${SITE_APK_DIR:-apk}
UPDATE_JSON=${UPDATE_JSON:-}          # 仓库里 update.json 的相对路径，例如 website/update.json
NOTES_FILE="$REPO_DIR/.release-notes"

step() { printf '\n==> %s\n' "$*"; }
die()  { printf '\n[失败] %s\n' "$*" >&2; exit 1; }
trap 'die "第 $LINENO 行出错：$BASH_COMMAND"' ERR

cd "$REPO_DIR"
GRADLE_FILE="$MODULE/build.gradle.kts"
VER=$(grep -oP 'versionName\s*=\s*"\K[^"]+' "$GRADLE_FILE")
CODE=$(grep -oP 'versionCode\s*=\s*\K[0-9]+' "$GRADLE_FILE")
TAG="v$VER"
echo "项目 $APP_NAME，版本 $VER（versionCode $CODE），仓库 $GH_REPO"
[ -s "$NOTES_FILE" ] || die "缺少更新说明：$NOTES_FILE（每行一条）"
GITHUB_FROM=${GITHUB_FROM:-here}     # here：本机推 GitHub；elsewhere：本机连 GitHub 太慢，交给 gh-publish.sh 在别处推
[ -n "$DRY" ] || [ "$GITHUB_FROM" != here ] || [ -n "${GH_TOKEN:-}" ] || die "没有 GH_TOKEN 环境变量"

step "1/6 密钥检查"
PAT='ghp_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,}'
[ -n "${SECRET_PATTERNS:-}" ] && PAT="$PAT|$SECRET_PATTERNS"
git add -A
git add -f "$REPO_APK_DIR" 2>/dev/null || true
if git diff --cached -U0 | grep -E '^\+' | grep -qE "$PAT"; then
  git reset -q
  die "改动里发现疑似密钥，已中止。用 git diff 查看后删掉再发布"
fi
git reset -q
echo "通过"

step "2/6 构建 release 包"
echo "sdk.dir=$ANDROID_HOME" > local.properties
chmod +x gradlew
./gradlew ":$MODULE:assembleRelease" --console=plain -q 2>&1 | grep -vE '^w: ' || true
APK_SRC=$(ls -t "$MODULE"/build/outputs/apk/release/*.apk 2>/dev/null | head -1)
[ -f "$APK_SRC" ] || die "没找到 release APK，构建失败，日志见上面"
REPO_APK="$REPO_APK_DIR/$APK_NAME-v$VER.apk"
mkdir -p "$REPO_APK_DIR"
cp "$APK_SRC" "$REPO_APK"
SHA=$(sha256sum "$REPO_APK" | cut -d' ' -f1)
SIZE=$(stat -c %s "$REPO_APK")
echo "$SHA  $APK_NAME-$VER.apk" > "/tmp/$APK_NAME-$VER.apk.sha256"
echo "APK $SIZE 字节，SHA-256 $SHA"

step "3/6 更新 update.json"
SITE_APK_FILE="$APK_NAME-$VER.apk"
if [ -n "$UPDATE_JSON" ]; then
  NOW=$(TZ=Asia/Shanghai date '+%Y-%m-%d %H:%M')
  NOTES_JSON=$(jq -R . < "$NOTES_FILE" | jq -s 'map(select(length>0))')
  OLD=$(cat "$UPDATE_JSON" 2>/dev/null || echo '{}')
  echo "$OLD" | jq --argjson code "$CODE" --arg ver "$VER" --arg time "$NOW" \
      --arg apk "$SITE_APK_FILE" --argjson notes "$NOTES_JSON" '
    (if (.versionCode // null) != null and .versionCode != $code
       then [ {versionCode, versionName, time, apk, content} ] + (.history // [])
       else (.history // []) end) as $hist
    | {versionCode:$code, versionName:$ver, time:$time, apk:$apk, content:$notes, history:$hist}
  ' > "$UPDATE_JSON.tmp" && mv "$UPDATE_JSON.tmp" "$UPDATE_JSON"
  echo "已写入 $UPDATE_JSON"
fi

if [ -n "$DRY" ]; then
  step "试运行结束：构建和检查通过，没有推送和上传"
  git checkout -q -- "$UPDATE_JSON" 2>/dev/null || true
  git checkout -q -- "$REPO_APK" 2>/dev/null || rm -f "$REPO_APK"   # 试运行不留下安装包改动
  echo "试运行的安装包：$APK_SRC"
  exit 0
fi

step "4/7 提交"
git add -A
git add -f "$REPO_APK"
git -c user.name="${GIT_NAME:-release-bot}" -c user.email="${GIT_EMAIL:-release@localhost}" \
  commit -q -m "$APP_NAME $VER" || echo "没有新改动需要提交"
git tag -f "$TAG" >/dev/null
COMMIT=$(git rev-parse --short HEAD)
echo "提交 $COMMIT，标签 $TAG"
RELEASE_URL="https://github.com/$GH_REPO/releases/tag/$TAG"
if [ "$GITHUB_FROM" = here ]; then
  "$(dirname "$0")/gh-publish.sh" "$REPO_DIR" "$GH_REPO" "$BRANCH" "$APP_NAME" "$REPO_APK" "${RELEASE_ASSET_NAME:-$APK_NAME}-v$VER.apk"
else
  git bundle create "/tmp/$(basename "$REPO_DIR")-$VER.bundle" "origin/$BRANCH..HEAD" "$TAG" 2>/dev/null \
    || git bundle create "/tmp/$(basename "$REPO_DIR")-$VER.bundle" --all
  echo "GitHub 部分交给别处：取回 /tmp/$(basename "$REPO_DIR")-$VER.bundle 和 $REPO_DIR/$REPO_APK、$NOTES_FILE，"
  echo "在能快速连 GitHub 的机器上 git fetch 这个 bundle 后运行 tools/gh-publish.sh"
fi

step "5/6 官网"
if [ -n "$SITE_HOST" ]; then
  SSH=(ssh -o BatchMode=yes -o ConnectTimeout=15 "$SITE_HOST")
  "${SSH[@]}" "mkdir -p '$SITE_DIR/$SITE_APK_DIR'"
  scp -q -o BatchMode=yes "$REPO_APK" "$SITE_HOST:$SITE_DIR/$SITE_APK_DIR/$SITE_APK_FILE"
  scp -q -o BatchMode=yes "/tmp/$APK_NAME-$VER.apk.sha256" "$SITE_HOST:$SITE_DIR/$SITE_APK_DIR/$SITE_APK_FILE.sha256"
  if [ -n "$SITE_SRC" ] && [ -d "$SITE_SRC" ]; then
    tar -C "$SITE_SRC" --exclude="$SITE_APK_DIR" --exclude=logs --exclude=server -cf - . \
      | "${SSH[@]}" "tar -C '$SITE_DIR' -xf -"
    echo "已同步 $SITE_SRC 到 $SITE_DIR"
  elif [ -n "$UPDATE_JSON" ]; then
    scp -q -o BatchMode=yes "$UPDATE_JSON" "$SITE_HOST:$SITE_DIR/update.json"
  fi
else
  echo "未配置官网，跳过"
fi

step "6/6 线上核对"
FAIL=0
if [ -n "$SITE_URL" ]; then
  U="$SITE_URL/$SITE_APK_DIR/$(jq -rn --arg s "$SITE_APK_FILE" '$s|@uri')"
  R=$(curl -sS -o "/tmp/verify.apk" -w '%{http_code}' "$U")
  RS=$(sha256sum /tmp/verify.apk | cut -d' ' -f1); rm -f /tmp/verify.apk
  [ "$R" = 200 ] && [ "$RS" = "$SHA" ] && echo "官网 APK：200，校验一致" || { echo "官网 APK 不对：HTTP $R"; FAIL=1; }
  if [ -n "$UPDATE_JSON" ]; then
    LC=$(curl -sS "$SITE_URL/update.json?t=$(date +%s)" | jq -r .versionCode)
    [ "$LC" = "$CODE" ] && echo "update.json：versionCode $LC" || { echo "update.json 还是 $LC"; FAIL=1; }
  fi
fi
[ "$FAIL" = 0 ] || die "线上核对没通过，看上面哪一项"

cat <<EOF

发布完成
  版本      $VER（versionCode $CODE）
  提交      $COMMIT
  Release   $RELEASE_URL
  官网 APK  ${SITE_URL:+$SITE_URL/$SITE_APK_DIR/$SITE_APK_FILE}
  APK       $SIZE 字节
  SHA-256   $SHA
EOF
