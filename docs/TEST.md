# 测试记录 · 0.1 测试版

本机已执行 Go 鉴权、会话生命周期单测及基础 / MySQL 两种 Compose 配置解析。GitHub CI 结果以对应提交的 Verify 和 Release 日志为准。真实凭证测试因未提供 OPENAI_API_KEY 跳过。本机无连接的 ADB 真机，以下均为待测，不作兼容声明。

|小米 / Redmi · HyperOS 2 · Android 15|通过条件|状态|
|---|---|---|
|授权、拒绝、撤销、旋转|前台通知可用，撤销即释放|待测|
|随机页面数字和图形问答|切页后能读出不同内容|待测|
|打开设置、点击 WLAN|逐步确认且不切换网络开关|待测|
|取消、停止、语音打断十次|无新动作，播报停止|待测|
|跨 App、默认和节电模式各 60 分钟|统计存活率、CPU、内存、耗电、温升|待测|
|Wi-Fi 与移动网络切换、断网 30 秒|新会话恢复新图，无旧动作|待测|
|锁屏、亮屏、系统停止投屏、结束|权限指示消失，不自动重启|待测|
|成本与延迟|对照账单与收图、首字延迟 P95|待测|

每次记录机型、系统完整版本、安全补丁、构建标签、权限、网络及脱敏错误。任何未授权执行或上传应立即停止测试。

## 已验证的 CI 结果

- [标签 Verify](https://github.com/Crayon-hua/appdive/actions/runs/52706467275) 通过 Kotlin 编译、Debug APK、Android Lint、工具参数策略单测、Go race 测试、go vet 和后端镜像构建。
- [Android 15 模拟器](https://github.com/Crayon-hua/appdive/actions/runs/52706559612) 安装同一客户端源码构建的 Debug APK，验证首页可启动、未配置时点击开始进入服务器设置并显示 APP_TOKEN 输入框。该测试使用 x86_64 API 35 模拟器，未连接真实账户。
- [发布任务](https://github.com/Crayon-hua/appdive/actions/runs/52706467474) 已通过 APK 签名校验和 AAB 验证。证书 SHA-256 为 0B:0F:F8:A6:FD:F2:3F:6A:96:36:DC:6D:86:AE:77:6B:59:9F:D5:BA:E6:CE:C8:F7:8A:70:01:C9:21:B1:17:2C。

## 0.2.0-beta.1

[Verify](https://github.com/Crayon-hua/appdive/actions/runs/52723242627) 与 [Android 15 模拟器](https://github.com/Crayon-hua/appdive/actions/runs/52723242571) 通过。首次启动点开始直接展示共享说明，无需配对。公网工具列表、缺少 SDP 的错误处理、百炼模型权限已验证。

## 0.2.0-beta.2

已通过公网后端 `https://appdive.yitoolbox.com` 完成不含个人音视频的真实 WebRTC 端到端握手验证：`GET /v2/tools` 返回 9 个工具定义，`POST /v2/calls` 返回 200 及百炼 SDP Answer，ICE 建连成功，远端 `txt` DataChannel 打开并收到 `session.created`，发送 `session.update`（含工具定义与中文指令）后收到 `session.updated`。验证中发现百炼实时视频轨仅接受 H.264（`profile-level-id=42e01f`），已将 Android 编码/解码器工厂从纯软件切换为 `DefaultVideoEncoderFactory`/`DefaultVideoDecoderFactory` 以支持硬件 H.264，并补充 Android 14+ 外放音频路由。

## 0.2.0-beta.4

修复真机无法自主找目标与操作屏幕的五个根因：1）解除全屏敏感词误杀（避免因桌面「支付宝」图标或设置「密码与安全」阻断整页操作），改为精准拦截密码输入框及敏感目标动作；2）新增 1 FPS 静态画面视频帧心跳，防止硬件 H.264 编码器在静止画面丢帧导致模型看不清屏幕；3）`get_screen_info` 返回控件 0-1000 归一化坐标 `[x,y]`，新增 `tap(x,y)` 坐标点击、`open_app` 按名启动应用、`press_home` 回桌面、四方向 `swipe`、包含匹配与手势兜底 `click` 及自动聚焦 `input_text`；4）优化多步自主探索循环（单指令最多 15 步，支持悬浮窗一键红色「手动终止」）。已验证百炼实时 `function_call` 工具调用事件链路。
