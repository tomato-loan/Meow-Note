#!/usr/bin/env bash
# 推送 GitHub 并创建/更新 Release，附 APK 和 sha256，最后线上核对。
# 可在构建机上由 release.sh 调用，也可以在连 GitHub 更快的机器上单独运行。
#
# 用法：gh-publish.sh <仓库目录> <账号/仓库> <分支> <应用名> <APK 路径> <Release 附件名>
# 需要：环境变量 GH_TOKEN；仓库目录里 HEAD 已是要发布的提交、已打好 vX.Y.Z 标签；
#       <仓库目录>/.release-notes 是更新说明（每行一条）。
set -Eeuo pipefail
REPO_DIR=$1 GH_REPO=$2 BRANCH=$3 APP_NAME=$4 APK=$5 ASSET=$6
die() { printf '\n[失败] %s\n' "$*" >&2; exit 1; }
trap 'die "第 $LINENO 行出错：$BASH_COMMAND"' ERR
[ -n "${GH_TOKEN:-}" ] || die "没有 GH_TOKEN 环境变量"
cd "$REPO_DIR"
TAG=$(git describe --tags --exact-match HEAD) || die "HEAD 上没有版本标签"
VER=${TAG#v}
SHA=$(sha256sum "$APK" | cut -d' ' -f1)

echo "==> 推送 $BRANCH 和 $TAG"
AUTH=(-c credential.helper= -c 'credential.helper=!f(){ echo username=x-access-token; echo "password=$GH_TOKEN"; }; f')
for i in 1 2 3; do
  timeout 300 git "${AUTH[@]}" push -q origin "HEAD:$BRANCH" && timeout 120 git "${AUTH[@]}" push -q -f origin "$TAG" && break
  [ "$i" = 3 ] && die "推送 GitHub 失败三次"
  echo "推送失败，10 秒后重试（第 $i 次）"; sleep 10
done

echo "==> Release"
API="https://api.github.com/repos/$GH_REPO"
H=(-H "Authorization: Bearer $GH_TOKEN" -H "Accept: application/vnd.github+json" -sS --retry 3)
BODY=$(sed 's/^/- /' .release-notes | jq -Rs .)
RID=$(curl "${H[@]}" "$API/releases/tags/$TAG" | jq -r '.id // empty')
if [ -z "$RID" ]; then
  RID=$(curl "${H[@]}" -X POST "$API/releases" \
    -d "{\"tag_name\":\"$TAG\",\"name\":\"$APP_NAME $VER\",\"body\":$BODY}" | jq -r .id)
else
  curl "${H[@]}" -X PATCH "$API/releases/$RID" -d "{\"name\":\"$APP_NAME $VER\",\"body\":$BODY}" >/dev/null
fi
[ -n "$RID" ] && [ "$RID" != null ] || die "创建 Release 失败"
for f in "$ASSET" "$ASSET.sha256"; do
  AID=$(curl "${H[@]}" "$API/releases/$RID/assets" | jq -r --arg n "$f" '.[]|select(.name==$n)|.id')
  if [ -n "$AID" ]; then curl "${H[@]}" -X DELETE "$API/releases/assets/$AID" >/dev/null; fi
done
UP="https://uploads.github.com/repos/$GH_REPO/releases/$RID/assets"
enc() { jq -rn --arg s "$1" '$s|@uri'; }
curl "${H[@]}" -H "Content-Type: application/vnd.android.package-archive" \
  --data-binary @"$APK" "$UP?name=$(enc "$ASSET")" >/dev/null
echo "$SHA  $ASSET" > "/tmp/$ASSET.sha256"
curl "${H[@]}" -H "Content-Type: text/plain" --data-binary @"/tmp/$ASSET.sha256" \
  "$UP?name=$(enc "$ASSET.sha256")" >/dev/null

echo "==> 核对"
REMOTE=$(curl "${H[@]}" "$API/commits/$BRANCH" | jq -r .sha)
[ "$REMOTE" = "$(git rev-parse HEAD)" ] || die "GitHub 上 $BRANCH 不是本次提交"
N=$(curl "${H[@]}" "$API/releases/$RID" | jq '[.assets[]|select(.name==$a or .name==($a+".sha256"))]|length' --arg a "$ASSET")
[ "$N" = 2 ] || die "Release 附件不全（$N/2）"
echo "GitHub 完成：https://github.com/$GH_REPO/releases/tag/$TAG"
echo "SHA-256 $SHA"
