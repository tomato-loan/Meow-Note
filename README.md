<div align="center">

<img src="website/assets/img/icon-256.webp" width="96" alt="喵记图标">

# 喵记

安卓上的 Markdown 笔记、待办与日记。

[![版本](https://img.shields.io/badge/版本-1.2.0-3b6ea8)](https://github.com/tomato-loan/Meow-Note/releases/latest)
[![许可证](https://img.shields.io/badge/许可证-MIT-2ea44f)](LICENSE)
[![平台](https://img.shields.io/badge/Android-7.0%2B-3ddc84?logo=android&logoColor=white)](#下载)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7f52ff?logo=kotlin&logoColor=white)](gradle/libs.versions.toml)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285f4?logo=jetpackcompose&logoColor=white)](gradle/libs.versions.toml)
[![官网](https://img.shields.io/badge/官网-note.tomato.loan-555)](https://note.tomato.loan)

[官网](https://note.tomato.loan) · [下载 APK](https://github.com/tomato-loan/Meow-Note/releases/latest) · [更新日志](CHANGELOG.md) · [报告问题](https://github.com/tomato-loan/Meow-Note/issues)

</div>

## 截图

| 首页 | 编辑 | 阅读 | 待办 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home-light.webp" width="200" alt="首页"> | <img src="docs/screenshots/editor-light.webp" width="200" alt="编辑"> | <img src="docs/screenshots/reader-light.webp" width="200" alt="阅读"> | <img src="docs/screenshots/todo-light.webp" width="200" alt="待办"> |
| **喵见** | **喵见日记** | **个人主页** | **消息** |
| <img src="docs/screenshots/feed-light.webp" width="200" alt="喵见"> | <img src="docs/screenshots/post-light.webp" width="200" alt="喵见日记"> | <img src="docs/screenshots/profile-light.webp" width="200" alt="个人主页"> | <img src="docs/screenshots/msg-light.webp" width="200" alt="消息"> |
| **分享** | **话题** | **评论** | **个人中心** |
| <img src="docs/screenshots/share-light.webp" width="200" alt="分享"> | <img src="docs/screenshots/topics-light.webp" width="200" alt="话题"> | <img src="docs/screenshots/comments-light.webp" width="200" alt="评论"> | <img src="docs/screenshots/me-light.webp" width="200" alt="个人中心"> |
| **格式工具** | **写作统计** | **语音输入** | **自定义背景图** |
| <img src="docs/screenshots/panel-light.png" width="200" alt="格式工具"> | <img src="docs/screenshots/stats-light.png" width="200" alt="写作统计"> | <img src="docs/screenshots/voice-light.png" width="200" alt="语音输入"> | <img src="docs/screenshots/wall-light.png" width="200" alt="自定义背景图"> |

<details>
<summary>深色模式截图</summary>

| 首页 | 编辑 | 阅读 | 待办 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home-dark.webp" width="200" alt="首页（深色）"> | <img src="docs/screenshots/editor-dark.webp" width="200" alt="编辑（深色）"> | <img src="docs/screenshots/reader-dark.webp" width="200" alt="阅读（深色）"> | <img src="docs/screenshots/todo-dark.webp" width="200" alt="待办（深色）"> |
| **喵见** | **喵见日记** | **个人主页** | **消息** |
| <img src="docs/screenshots/feed-dark.webp" width="200" alt="喵见（深色）"> | <img src="docs/screenshots/post-dark.webp" width="200" alt="喵见日记（深色）"> | <img src="docs/screenshots/profile-dark.webp" width="200" alt="个人主页（深色）"> | <img src="docs/screenshots/msg-dark.webp" width="200" alt="消息（深色）"> |
| **分享** | **话题** | **评论** | **个人中心** |
| <img src="docs/screenshots/share-dark.webp" width="200" alt="分享（深色）"> | <img src="docs/screenshots/topics-dark.webp" width="200" alt="话题（深色）"> | <img src="docs/screenshots/comments-dark.webp" width="200" alt="评论（深色）"> | <img src="docs/screenshots/me-dark.webp" width="200" alt="个人中心（深色）"> |
| **格式工具** | **写作统计** | **语音输入** | **自定义背景图** |
| <img src="docs/screenshots/panel-dark.png" width="200" alt="格式工具（深色）"> | <img src="docs/screenshots/stats-dark.png" width="200" alt="写作统计（深色）"> | <img src="docs/screenshots/voice-dark.png" width="200" alt="语音输入（深色）"> | <img src="docs/screenshots/wall-dark.png" width="200" alt="自定义背景图（深色）"> |

</details>

## 功能

- **喵见社区**：把日记分享到喵见，选话题、设置是否允许评论，发布后可更新或撤下。首页分最新、关注、话题三栏，可搜索喵友和话题，查看个人主页、关注与粉丝。
- **点赞、收藏与评论**：喵见日记支持点赞、收藏、评论和回复，评论可带图片；消息页集中查看评论、赞和收藏、新关注。
- **个人主页**：头图、头像、简介，日记与收藏一页看全；大字号下统计排版自动调整。
- **笔记分享**：一键生成排版分享页或纯文本直链，可设访问密码和有效期，支持批量分享、修改和撤销；分享页带目录、阅读进度、代码复制和看图。
- **我的分享**：集中管理所有链接，查看分享方式、有效期、访问密码和浏览次数，可批量修改或撤销。
- **Markdown 编辑**：语法实时高亮，标题、清单、表格、代码与标注块即写即见。
- **阅读视图**：编辑与阅读一键切换，代码、列表和引用按排版呈现，笔记里夹带的 HTML 也能正常显示。
- **命令面板与格式工具**：行首输入 `/` 唤出命令面板，支持拼音首字母检索；格式面板收纳 30 多个工具。
- **待办与提醒**：按逾期、今天、明天、以后分组，可设提醒时间，到点发出通知。
- **写作统计**：连续记录天数、近 14 天字数、近 20 周热力图和最常动笔的时段。
- **语音输入**：云端识别，不依赖手机自带的语音服务；单次最长 2 分钟，结果直接写入正文。
- **外观**：深色模式、7 种主题色；可设自定义背景图，文字保护按明暗自动加深遮罩。
- **双向链接与标签**：反向链接列出所有引用处，`#标签` 可直接检索。
- **今日日记与模板**：会议纪要、读书笔记、周计划、出行清单、灵感速记。
- **涂鸦**：手绘草图，支持橡皮擦、撤销与重做。
- **私密笔记与应用锁**：4 位数字密码，可用指纹或面容解锁。
- **云端同步**：邮箱注册登录后自动同步，可设为仅在 Wi-Fi 下同步；不登录也能完整使用本地功能。
- **大纲、查找替换、专注模式**，以及支持 `tag:`、`in:`、`has:` 语法的搜索。
- **从别的应用分享进来**：在微信、浏览器里点分享、选“存到喵记”就存成笔记；链接自动带上网页标题，图片存为附件，不用离开原应用。
- **拍照识字**：拍纸质笔记、白板或书页，云端识别并还原标题、段落和清单，校对后存成笔记，或在编辑器的工具箱和快捷栏里一键插进正文；没网或服务繁忙时自动改用手机内置的离线模型。
- **悬浮快记**：离开喵记后屏幕边上留一颗悬浮球（可换成自己的图片）。轻点展开半弧菜单，或按住滑到想要的功能松手；新建笔记、待办、闪念、拍照识字都在弹出的悬浮面板里完成，面板里就是完整的编辑器和工具箱，写完点球收起，不用切回喵记。拖到屏幕底部的 × 可暂时收起。
- **小组件**：桌面小组件查看笔记与待办。
- **备份与导出**：备份可加密或存到 WebDAV，单篇笔记可导出为 Markdown 或 PDF。

## 下载

| 方式 | 说明 |
| --- | --- |
| GitHub Release | [v1.2.0](https://github.com/tomato-loan/Meow-Note/releases/tag/v1.2.0)，附 APK 与 SHA-256 校验文件 |
| 仓库内安装包 | [`release/喵记-v1.2.0.apk`](release/喵记-v1.2.0.apk)（约 25 MB） |
| 官网 | <https://note.tomato.loan>（之后的版本可在应用内直接更新） |

- 系统要求：Android 7.0（API 24）及以上的手机和平板。
- 包名 `com.tomato.miaoji`，versionName 1.2.0，versionCode 1005。
- SHA-256：`74a61e82b7893080a2da5f341be8c8a56b59661f597c585858ffb38ac0c14151`
- 签名证书 SHA-256：`81:00:DE:B0:04:86:5F:66:36:E7:0E:BC:07:4F:A9:D1:22:92:27:73:C6:0F:06:87:8F:7B:83:08:5E:E4:B0:C8`

> **装过测试版？** 1.0.1 起安装包带有签名轮换记录，Android 9 及以上的手机可以直接覆盖安装测试版，数据保留。Android 7 和 8 请先在旧版导出备份或确认已登录同步，卸载测试版后再安装。
>
> versionCode 从 1000 起，比所有测试版都大，所以系统允许覆盖安装。

更新内容见 [CHANGELOG.md](CHANGELOG.md)。

## 从源码构建

环境：JDK 17、Android SDK（compileSdk / targetSdk 37，build-tools 37.0.0）。Gradle Wrapper、AGP、Kotlin、Compose 的版本见 [`gradle/libs.versions.toml`](gradle/libs.versions.toml)。

```bash
git clone https://github.com/tomato-loan/Meow-Note.git
cd Meow-Note
echo "sdk.dir=/path/to/android-sdk" > local.properties

# 调试包（无需签名）
./gradlew assembleDebug

# 单元测试
./gradlew testDebugUnitTest
```

正式包需要你自己的签名文件（别名固定为 `miaoji`，密钥库密码同时用作密钥密码）：

```bash
export MJ_KEYSTORE=/path/to/miaoji.jks
export MJ_KS_PASS=你的密钥库密码
./gradlew assembleRelease
# 输出：app/build/outputs/apk/release/app-release.apk
```

用自己的密钥签出的包与官方包签名不同，两者不能互相覆盖安装。

## 在云服务器上部署

喵记的服务端由三部分组成，彼此独立，可以只部署需要的部分：

```
                     ┌──────────────────────────────┐
  App / 浏览器 ──HTTPS──▶ nginx（你的域名）              │
                     │  /            官网静态文件 website/ │
                     │  /update.json 应用内更新           │
                     │  /apk/        安装包               │
                     │  /api/        ──▶ server/server.py（127.0.0.1:18820）
                     │  /api/asr     ──▶ server/asr/server.py（:30001，附加密钥）
                     └──────────────────────────────┘
```

### 1. 官网与安装包

把 `website/` 里的文件放到站点根目录，在根目录下新建 `apk/` 放安装包。发布新版本时：

1. 把新 APK 放进 `apk/`；
2. 修改 `update.json`：`versionCode`、`versionName`、`time`、`apk`（文件名，相对 `/apk/`）、`content`（更新说明，每条一行）、`history`；
3. 把 `index.html` 里的下载链接改成新文件名（`assets/main.js` 也会按 `update.json` 自动改写）。

App 只在服务器的 `versionCode` 大于本机时提示更新，下载后会校验包名和版本号再交给系统安装器。

### 2. 云端服务（账号与同步）

`server/server.py` 只用 Python 标准库（线上为 Python 3.12），没有第三方依赖，首次启动自动建表。

```bash
cd server
cp .env.example .env      # 按下文“配置”填写，.env 不要提交
chmod 600 .env
bash start.sh             # 后台守护运行，退出 2 秒后自动重启
```

`start.sh` 用名为 `miaoji-supervisor` 的 bash 循环守护进程，重启时会 `pkill -f miaoji-supervisor`。如果更习惯 systemd，可以参考 [`deploy/systemd/miaoji.service.example`](deploy/systemd/miaoji.service.example)（两者二选一）：

```bash
sudo cp deploy/systemd/miaoji.service.example /etc/systemd/system/miaoji.service
# 按实际路径修改 EnvironmentFile 和 ExecStart
sudo systemctl daemon-reload && sudo systemctl enable --now miaoji
curl http://127.0.0.1:18820/api/ping
```

接口同时接受 `/api/...` 和 `/miaoji/api/...` 两种前缀。

### 3. 语音识别服务（可选）

`server/asr/server.py` 基于 [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx)，建议部署在内存 6 GB 以上的机器上。

```bash
sudo useradd -r -s /usr/sbin/nologin asr
sudo mkdir -p /opt/miaoji-asr && sudo cp server/asr/server.py /opt/miaoji-asr/
python3 -m venv /opt/miaoji-asr/venv
/opt/miaoji-asr/venv/bin/pip install -r server/asr/requirements.txt
```

模型文件不在仓库里，请从 sherpa-onnx 下载后放到 `server.py` 同级的 `models/` 目录：

```
models/
├── paraformer/model.int8.onnx   中文 Paraformer 离线识别
├── paraformer/tokens.txt
├── punct/model.int8.onnx        CT-Transformer 标点
└── vad.onnx                     VAD（长音频分段）
```

```bash
sudo cp server/asr/.env.example /etc/miaoji-asr.env && sudo chmod 600 /etc/miaoji-asr.env
sudo cp deploy/systemd/miaoji-asr.service /etc/systemd/system/
sudo systemctl daemon-reload && sudo systemctl enable --now miaoji-asr
```

限制：单次最长 120 秒，请求体最大 8 MB，带简单的频率限制。

### 4. nginx

把 [`deploy/nginx/miaoji.conf`](deploy/nginx/miaoji.conf) 加进站点的 `server { }` 块，替换其中的 `ASR_HOST` 和 `REPLACE_WITH_ASR_KEY`，然后 `nginx -t && nginx -s reload`。这份配置会：

- 把 `/api/` 转发到云端服务，把 `/api/asr` 转发到语音识别服务并附加 `X-Asr-Key`（密钥只存在于 nginx 和服务器上，App 里没有）；
- 让 `/server/`、`/logs/` 返回 404（如果它们放在网站根目录下）；
- `update.json` 不缓存，`/assets/` 缓存 30 天。页面里的资源地址带 `?v=` 版本号，换图或改样式后要同步修改。

HTTPS 证书请用 certbot 或面板自行配置。

## 配置

### 云端服务 `server/.env`

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `MJ_HOST` | `127.0.0.1` | 监听地址，前面由 nginx 反向代理 |
| `MJ_PORT` | `18820` | 监听端口 |
| `MJ_DATA` | `/www/miaoji-data` | 数据目录：`miaoji.db`（SQLite，WAL）、`avatars/`、`files/` |
| `MJ_LOGS` | 站点下 `logs/` | 客户端上传的崩溃与运行日志，建议放在网站目录之外 |
| `MJ_SMTP_HOST` / `MJ_SMTP_PORT` | `smtp.qq.com` / `465` | 发送注册、找回密码验证码的 SMTP（SSL） |
| `MJ_SMTP_USER` / `MJ_SMTP_PASS` | 无 | SMTP 账号与密码（授权码）。未设置 `MJ_SMTP_PASS` 时，`start.sh` 会在启动时提示输入 |

### 语音识别 `/etc/miaoji-asr.env`

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `ASR_HOST` / `ASR_PORT` | `0.0.0.0` / `30001` | 监听地址与端口 |
| `ASR_KEY` | 空 | 共享密钥，须与 nginx 中的 `X-Asr-Key` 一致；留空则不校验 |
| `ASR_THREADS` / `ASR_WORKERS` / `ASR_SEG_THREADS` | 4 / 4 / 8 | 识别线程、并发数、长音频分段线程 |

### 让 App 连接你自己的服务器

修改 `app/build.gradle.kts` 中 `defaultConfig` 的两个常量后重新构建：

```kotlin
buildConfigField("String", "SITE_BASE", "\"https://你的域名\"")      // 官网、更新检查、安装包下载
buildConfigField("String", "API_BASE", "\"https://你的域名/api\"")   // 云端接口，语音识别走 API_BASE + "/asr"
```

## 仓库结构

```
├── app/                 Android 应用（Kotlin + Jetpack Compose）
├── server/              云端服务（账号、同步、上传）与 asr/ 语音识别服务
├── deploy/              nginx 配置片段与 systemd 单元
├── website/             官网静态文件
├── release/             正式版安装包
└── docs/screenshots/    截图
```

## 开源许可

喵记以 [MIT 许可证](LICENSE) 开源：可以自由使用、复制、修改、合并、发布、分发、再授权和销售，只需在副本中保留版权声明和许可声明。软件按“原样”提供，不附带任何担保。

## 参与贡献

- 发现问题请提交 [Issue](https://github.com/tomato-loan/Meow-Note/issues)，写明机型、Android 版本、喵记版本和复现步骤；崩溃记录可在“设置 → 开发者选项”中查看。
- 改进代码请提交 Pull Request：一个 PR 只做一件事，沿用项目现有写法，提交前确认 `./gradlew assembleDebug testDebugUnitTest` 通过。
- 不要在代码、配置或提交记录中包含密码、授权码、签名文件等敏感信息。

## 致谢

- 开发者：**番茄酱诶**，负责设计、开发与维护。
- 本项目在 Claude Opus 5.5 的辅助下编写。
- 依赖的开源项目：[Jetpack Compose](https://developer.android.com/compose)、[Material 3](https://m3.material.io)、[sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx)；单元测试使用 JUnit 与 org.json。
- 截图中的背景图版权归 ©NEXON Games & Yostar 所有，仅用于展示自定义背景功能。

## 许可证

许可证：待定。在许可证确定之前，保留所有权利。
