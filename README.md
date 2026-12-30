# AppDive

Android 14+ 语音看屏助手 · Kotlin / Compose / MediaProjection / WebRTC / Go

[下载 APK](https://github.com/Crayon-hua/appdive/releases) · [构建记录](https://github.com/Crayon-hua/appdive/actions) · [验收记录](docs/TEST.md) · [接口与费用](docs/API.md)

**测试版**。需要自己的服务器和可调用 Realtime API 的 OpenAI 项目。安装包不含公共服务、长期 API Key 或赠送额度。真实设备和 API 验收见测试记录。docs 里的 Phase 0 和 HTML 是早期设计，实际行为以本文与源码为准。

## 1 · 启动服务器

准备一台有 Docker Compose v2、Bash、OpenSSL、curl 的 Linux 主机。将域名 A / AAAA 指向该主机，确保公网可访问 TCP 80 和 443，主机能访问 api.openai.com。手机也必须能直接连接 OpenAI WebRTC。不要把域名指向其他人的服务。

下载同一 Release 的 backend.tar.gz 并解压，或从源码启动。

```bash
git clone https://github.com/Crayon-hua/appdive.git
cd appdive
bash setup.sh
```

首次输入域名（如 dive.example.org，无协议和路径）与 OpenAI API Key（隐藏输入）。脚本创建权限受限的 .env、生成随机 APP_TOKEN、构建后端并启动 Caddy。只在私人终端查看令牌，不要把 .env 或屏幕截图上传。再次运行复用旧配置。等待证书签发后检查公网地址。

```bash
curl -fsS https://dive.example.org/health
docker compose ps
docker compose logs --tail 60 api proxy
```

预期得到 {"ok":true}。此检查不请求模型。若证书异常检查 DNS、防火墙、端口冲突。可手工复制 .env.example 为 .env，填写三个必需值，再运行 docker compose up -d --build。默认单用户、单实例、活动会话在内存，重启丢失。需要持久化时设置 DB_PASSWORD 为随机十六进制字符串（脚本已生成），执行以下命令，以后维护也使用同样的 -f 组合。

```bash
docker compose -f compose.yaml -f compose.mysql.yaml up -d --build
```

MySQL 8.4 首次启动后由 Go 自动应用 server/init.sql，仅保存统计和动作名，按创建时间清理七天前记录。升级前备份 .env 和数据卷，避免使用 down -v。普通部署更新使用 git pull --ff-only 和 bash setup.sh。停服用 docker compose down。

## 2 · 连接手机

1. 下载 AppDive.apk（AAB 用于分发平台，不能直接安装）。用 SHA256SUMS 核对，安装后打开设置。输入 https://你的域名 和服务端显示的 APP_TOKEN，点验证并保存。长期 OpenAI 密钥仅放服务端。HTTP 401 请检查令牌，502 检查模型权限、额度及网络，429 表示创建太快或活动记录超限。
2. 默认只观察。要操作时先阅读权限披露，在系统无障碍设置启用 AppDive，再返回应用勾选允许本次操作。系统限制时保持只读。每次结束会关闭应用内操作授权，可在系统彻底停用服务。
3. 开始实时协助，允许麦克风、通知和整个屏幕共享。应用自身使用安全窗口保护，切到普通非敏感页面，看到通知显示收图后再问“你现在看到什么”。系统若只允许共享单个 App，请关闭操作模式。收图仅表示会话收到图片。
4. 说“帮我打开设置”，阅读弹窗并批准。页面稳定后再说“点击 WLAN”。目标文字必须唯一且完全匹配。点击、返回、输入再次确认。拒绝不明请求。语音插话可能有延迟，立即停止请点通知的结束。已经提交系统的操作不能撤回。
5. 暂停共享仍能通话，历史图片可能还在模型上下文。静音会关闭 WebRTC 音轨发送。彻底释放请结束会话。断线重建新模型会话，重新描述任务，不会自动续做。历史摘要默认关闭，不保存音视频文件。

**隐私**　共享会将其他应用、通知等可见信息送至 OpenAI，无法可靠自动识别全部敏感信息。进入银行、验证码、密码、私聊页面前务必结束。无障碍过滤只是辅助，禁止用于支付、发消息、删除等敏感任务。不要将本测试包作为已获 Google Play 批准的产品发布。[政策说明](https://support.google.com/googleplay/android-developer/answer/10964491)

## 3 · 开发与发布

使用 JDK 17、Android SDK 35、Gradle 8.10.2、Go 1.26.2+。在仓库根目录执行以下命令。

```bash
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb logcat -s AppDive
(cd server && go test -race -v ./... && go vet ./...)
```

真实凭证冒烟测试仅在服务端已安全导出 OPENAI_API_KEY 时运行，命令为 cd server 后 go test -v -run TestLiveTicket -count=1。无密钥显示 SKIP。该测试不代表语音和视觉通过。

Verify 在 push 和 PR 上执行。Release 在推送版本标签时运行，校验标签提交属于 main、测试、签名、验证 APK/AAB、构建 amd64/arm64 镜像并上传 GitHub Release。仅在可信提交上打标签。复刻仓库需自行设置 GitHub Actions Secrets，SIGN_KEY 为 PKCS12 文件的 Base64，别名 appdive，SIGN_PASS 为库与私钥共用密码。签名必须长期备份。发布版本号取 Release 工作流 run_number，不要删除重建该工作流。含横线的标签生成预发布。例：

```bash
git tag v0.1.1-beta.1
git push origin v0.1.1-beta.1
```

使用 ghcr.io/crayon-hua/appdive:标签 前确认包访问权限。默认部署从同版本源码本机构建，无需 GHCR 登录。
