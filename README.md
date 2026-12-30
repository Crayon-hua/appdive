# AppDive

[![构建与测试](https://github.com/Crayon-hua/appdive/actions/workflows/check.yml/badge.svg?branch=main)](https://github.com/Crayon-hua/appdive/actions/workflows/check.yml)
[![Android 15](https://github.com/Crayon-hua/appdive/actions/workflows/device.yml/badge.svg)](https://github.com/Crayon-hua/appdive/actions/workflows/device.yml)
[![Android 14+](https://img.shields.io/badge/Android-14%2B-3DDC84)](docs/SETUP.md)
[![License MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

AppDive 是一款可自托管后端的 Android 语音看屏助手。共享屏幕后，你可以询问当前页面的内容，也可以让助手提出下一步操作，由你在手机上确认。

[下载测试版](https://github.com/Crayon-hua/appdive/releases) · [安装指南](docs/SETUP.md) · [接口与费用](docs/API.md) · [测试报告](docs/TEST.md) · [反馈问题](https://github.com/Crayon-hua/appdive/issues)

> [!IMPORTANT]
> 当前为 Beta 版。Android 15 模拟器已验证首次启动和配置入口。真实模型通话、跨应用操作和小米 HyperOS 兼容性仍待真机验收。使用需要自备 HTTPS 服务器及有 Realtime 权限的 OpenAI API 账户，会产生 API 费用。

## 功能

- **实时语音**　通过 WebRTC 收发语音，支持静音、打断和断线重连。
- **屏幕理解**　按画面变化发送压缩截图，分别显示采集、发送和模型会话回执。回执只代表收图。
- **单步操作**　默认只读。启用无障碍服务并授权后，可确认点击、输入、滑动和返回等提议。
- **会话管理**　从前台通知暂停共享或结束会话，查看延迟与费用估算。可选保存本地摘要。

## 快速开始

准备一台安装了 Docker Compose v2、Bash、OpenSSL 和 curl 的 Linux 主机。将域名解析到该主机，开放 TCP 80、443 端口。

```bash
git clone https://github.com/Crayon-hua/appdive.git
cd appdive
bash setup.sh
```

1. 按提示输入域名和 OpenAI API Key。脚本生成 APP_TOKEN，并启动 Go 服务和 Caddy。
2. 在 Android 14 或更高版本的手机上安装 [AppDive.apk](https://github.com/Crayon-hua/appdive/releases/download/v0.1.0-beta.1/AppDive.apk)。
3. 打开「设置」，填写 HTTPS 地址和 APP_TOKEN，选择「验证并保存」。OpenAI API Key 仅放在服务器上。
4. 点击「开始实时协助」，授权后切换到普通页面，试着问「你现在看到什么？」

遇到连接问题、需要启用 MySQL 或自行构建 APK，请查看[部署、开发与发布指南](docs/SETUP.md)。

## 架构与数据流

```mermaid
flowchart LR
    A[Android 客户端] -->|HTTPS 鉴权与用量| B[Go 后端]
    B -->|申请短期凭证| C[OpenAI Realtime]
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

自托管后端负责鉴权和计量。语音和截图由手机直接发送至 OpenAI，可能包含通知、私人消息等敏感信息。进入支付、密码或验证码页面前请结束共享。暂停无法撤回已经发送的内容。

请勿公开令牌、密钥、签名文件或未经脱敏的日志。漏洞报告请参阅[安全政策](SECURITY.md)。

## 参与贡献

欢迎通过 [Issues](https://github.com/Crayon-hua/appdive/issues) 提交可复现的问题和功能建议。提交 Pull Request 前请阅读[贡献指南](CONTRIBUTING.md)。

## 致谢

交互设计参考了 [Freedive](https://github.com/LarryWg/freedive) 和 [Freefall](https://github.com/walidboulanouar/freefall)。

## 许可证

本项目采用 [MIT License](LICENSE)。第三方依赖遵循各自的许可证。
