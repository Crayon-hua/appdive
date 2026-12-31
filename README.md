# AppDive

[![构建与测试](https://github.com/Crayon-hua/appdive/actions/workflows/check.yml/badge.svg?branch=main)](https://github.com/Crayon-hua/appdive/actions/workflows/check.yml)
[![Android 15](https://github.com/Crayon-hua/appdive/actions/workflows/device.yml/badge.svg)](https://github.com/Crayon-hua/appdive/actions/workflows/device.yml)
[![Android 14+](https://img.shields.io/badge/Android-14%2B-3DDC84)](docs/SETUP.md)
[![License MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

AppDive 是一款可自托管后端的 Android 语音看屏助手。共享屏幕后，你可以询问当前页面的内容，也可以让助手提出下一步操作，由你在手机上确认。

[下载测试版](https://github.com/Crayon-hua/appdive/releases) · [安装指南](docs/SETUP.md) · [接口与费用](docs/API.md) · [测试报告](docs/TEST.md) · [反馈问题](https://github.com/Crayon-hua/appdive/issues)

> [!IMPORTANT]
> 0.3 测试版使用阿里云百炼 Qwen Omni 实时音视频。模型服务需运营者开通，真实通话与小米兼容性待验证。0.1 旧版使用独立的 OpenAI 配对流程。

## 手机使用

下载 0.3 系列 APK，点击「开始实时协助」，确认数据使用说明并允许麦克风和系统录屏。切到普通页面即可直接语音提问，或开启「显示在其他应用上层」后在跨应用悬浮窗里打字聊天（设置页支持开启「办公静默启动」默认关麦且不出声）。

仅看屏聊天无需无障碍权限；如需让助手自动点击、输入、滑动或返回，请在系统无障碍开启「AppDive 单步操作」并启用操作模式（默认免弹窗自动执行非敏感操作，可随时在悬浮窗点击红色「手动终止」立即中断，仍自动拦截支付、密码、删除等敏感操作）。

## 快捷操作

在助手页和悬浮窗点「打开微信」「回桌面」「返回」，或输入「帮我打开微信」「打开设置」「向上滑动」。明确指令直接由手机执行，无需等待模型规划。语音仍依赖云端识别，匹配当前轮次转写后可走同一路径。复杂指令仍由模型处理。打开应用后会检查目标窗口，未确认启动时显示提示。系统权限、应用分身和厂商后台限制可能影响结果。

## 服务端

官方构建自动连接 https://appdive.yitoolbox.com 。自托管请在 Session.kt 更换域名并重新构建。将 DOMAIN、随机 APP_TOKEN（至少 32 字节，供旧接口使用）、DASHSCOPE_API_KEY 和 DASHSCOPE_WORKSPACE（北京业务空间 ID）配置到私有 .env，运行 docker compose up -d --build。不要把密钥提交到仓库。旧版 setup.sh 仅用于 OpenAI。

GET /v2/tools 返回可用工具，POST /v2/calls 代理 SDP 协商。服务端只向固定的百炼地址传递密钥，手机直接使用 WebRTC 传输音视频。未配置时返回 503。公开接口无需账户，任何人都可能使用，默认单进程每小时最多发起 60 次协商。此限制不保证费用上限，请配置云端额度监控。旧版文档只适用于 v0.1。
## 架构与数据流

```mermaid
flowchart LR
    A[Android 客户端] -->|HTTPS 会话协商| B[Go 后端]
    B -->|SDP 协商| C[Qwen Omni Realtime]
    B -->|可选审计| D[(MySQL)]
    A <-->|WebRTC 音频、截图与工具事件| C
    A -->|本机确认| E[Android 无障碍服务]
```

| 目录 | 内容 |
| --- | --- |
| [app](app) | Kotlin、Jetpack Compose、MediaProjection、WebRTC 和无障碍操作 |
| [server](server) | Go、Chi、短期凭证、会话计量及可选 MySQL 存储 |
| [docs](docs) | 部署、API、测试记录及早期设计稿 |
| [工作流](.github/workflows) | 编译、测试、模拟器检查、签名和发版 |

## 隐私与安全

自托管后端负责鉴权和计量。语音和截图由手机直接发送至阿里云百炼，可能包含通知、私人消息等敏感信息。进入支付、密码或验证码页面前请结束共享。暂停无法撤回已经发送的内容。

请勿公开令牌、密钥、签名文件或未经脱敏的日志。漏洞报告请参阅[安全政策](SECURITY.md)。

## 参与贡献

欢迎通过 [Issues](https://github.com/Crayon-hua/appdive/issues) 提交可复现的问题和功能建议。提交 Pull Request 前请阅读[贡献指南](CONTRIBUTING.md)。

## 致谢

交互设计参考了 [Freedive](https://github.com/LarryWg/freedive) 和 [Freefall](https://github.com/walidboulanouar/freefall)。

## 许可证

本项目采用 [MIT License](LICENSE)。第三方依赖遵循各自的许可证。


