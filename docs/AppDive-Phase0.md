# AppDive · Android 实时视觉助手
Phase 0 评审稿 01 ｜ Android 14+ ｜ 首测 Redmi / 小米，HyperOS 2，Android 15

## 01 产品决策

面向正在操作其他 App、需要边看边问或完成单步操作的人。首个完整任务是通过语音从任意允许共享的页面进入系统设置并找到 WLAN。首屏默认只读，用户可随时单独关闭视觉、麦克风或操作权限。验收以真机完成下列七项为准。本文中的频率、时限、预算和性能值均为拟定初值，尚未实测。

|用户任务|第一版必须交付|通过证据|
|---|---|---|
|1 开始协助|先显示数据去向，申请麦克风、系统投屏，开始前台服务|记录首帧采集、编码、发送和服务端接收四个时间点|
|2 现在看到什么|连续语音、打断、按需刷新画面|用本地随机图形和数字测试页，答案匹配当次内容，切页后再测|
|3 打开设置|用户开启操作模式，确认单步提议，调用固定系统设置 Intent|窗口变为系统设置并回读标题，失败时提示手动打开|
|4 点击 WLAN|查询可见节点，匹配 WLAN、Wi-Fi 等本地名称，歧义时让用户选|新页面标题和列表匹配，禁止误触开关|
|5 停一下|检测插话先冻结队列，识别停止后撤销待执行任务，保留对话|停止后无新动作，报告已提交且无法撤回的动作|
|6 跨 App|选择整个屏幕，前台通知提供静音、暂停和结束|切到另一个允许共享的 App，验证新内容及双向音频|
|7 结束|系统和应用两侧均能结束|投屏、音轨、连接、通知消失，无障碍执行门关闭，费用统计封账|

另含滑动、非敏感文本输入、返回、会话详情、隐私与诊断。排除无人值守、后台自启动录屏、连续高清视频、云端录屏回放和跨设备同步。建议先通过 GitHub 分发签名测试 APK。Google Play 限制利用无障碍自主规划执行的行为，逐步确认也不保证获批。公开商店版本默认移除执行服务，仅保留指导，另行审核。[Play 政策](https://support.google.com/googleplay/android-developer/answer/10964491?hl=en)

## 02 页面与交互

    首页 · 标识 / 连接状态 / 开始实时协助 / 最近会话
    ├─ 授权说明 → 系统授权 → 实时助手 → 结束摘要 → 详情
    │                         ├─ 操作提议 → 确认或拒绝 → 结果回读
    │                         └─ 切到其他应用 ↔ 前台通知返回
    ├─ 历史 · 时间 / 摘要 / 成功、中断或取消 → 详情 → 删除
    └─ 设置 · 后端配对 / 模型 / 三项权限 / 采样与质量 / 隐私 / 日志

助手页顶部独立显示连接、画面新鲜度、麦克风、操作模式。中部显示帧预览、波形、对话和思考或执行状态，底部固定暂停共享、静音、停止操作和结束。深色蓝紫，文字和图标同时提示状态。展示自身界面时隐藏递归预览，显示上次外部帧时间。视觉稿留到 Phase 1。

首次安装 → 配对自托管服务器 → 测试连通性与模型权限 → 展示预计费用和共享范围 → 按需申请权限。拒绝麦克风可仅预览，拒绝共享可仅语音，拒绝无障碍可继续指导。单应用共享仅限所选应用，跨应用需重新授权。暂停视觉后明确显示“已暂停，仍可参考此前画面”，清空待发帧，恢复即刷新。静音时提供触控停止。结束后不自动恢复。

## 03 架构与边界

    Compose 首页、助手、历史、设置 ← StateFlow ← 会话协调器
        │                                      │
        ├─ 前台服务 → MediaProjection → 最新帧 → 感知与压缩
        ├─ 麦克风 / 扬声器 ← WebRTC 音轨 → OpenAI Realtime
        ├─ 帧、对话、工具结果 ↔ 同一连接的可靠有序 DataChannel ↔ 模型
        └─ 工具提议 → 本地安全检查 → 用户确认 → 无障碍服务 → 回读验证
    Android ↔ HTTPS / WSS ↔ Go Chi → MySQL 会话、用量、审计
                              └─ HTTPS → OpenAI 临时凭证

Kotlin、Compose、Hilt 和协程分离界面、依赖、采集与会话生命周期。OkHttp 承担业务网络，原生 WebRTC 负责媒体。Room 可选保存本地摘要。Go 单实例配 Docker Compose 和 MySQL，首版不引入 Redis。后端提供配对、会话建立、凭证刷新、结束、用量上报接口，WSS 同步撤销和状态。设备上报计费标为估算，服务端账单对账后再结算。RealtimeProvider 隔离连接、发送帧、暂停输出、工具事件和用量，便于替换供应商。

### A. 模型、凭证与连接

首选 [gpt-realtime-2.1](https://developers.openai.com/api/docs/models/gpt-realtime-2.1)，支持语音、文本、图片输入及函数调用，不接收视频输入。上线前用部署账户真实发起音频、图片和工具三项探测，失败显示模型不可用，不静默替代。采用 Realtime 协议，避免混用 Live 会话事件。

服务器一次性配对码换设备登录态 → 校验用户、设备、额度、并发 → 后端持长期密钥请求 [POST /v1/realtime/client_secrets](https://developers.openai.com/api/reference/resources/realtime/subresources/client_secrets/methods/create)，指定模型、语音、工具和拟定 30 秒有效期 → 手机用短期凭证向 [POST /v1/realtime/calls](https://developers.openai.com/api/reference/resources/realtime/subresources/calls/methods/create) 交换 SDP → 等待连接与 session.created。临时密钥过期前可复用，过期不等于终止已有连接，客户端配置也不能作为强制限额。若需强制管控，改由 Go 代理 SDP 并持有 call ID，服务端监控与挂断。[服务端控制](https://developers.openai.com/api/docs/guides/realtime-server-controls)

WebRTC 音轨双向传语音，事件通道传 JSON。WebSocket 可供服务器对接实时事件或后续代理音频，首版不另开模型会话传图片。[WebRTC](https://developers.openai.com/api/docs/guides/realtime-webrtc) · [WebSocket](https://developers.openai.com/api/docs/guides/realtime-websocket)

### B. 低延迟视觉与同轮关联

1. 可见 Activity 获得 RECORD_AUDIO 和本次投屏授权，启动已声明 mediaProjection、microphone 类型及相应权限的前台服务，按实际授权启用类型。注册回调后创建单个 VirtualDisplay。旋转时 resize 并更新 Surface，系统停止时释放并重新请求授权，禁止复用旧令牌。[投屏生命周期](https://developer.android.com/media/grow/media-projection) · [前台服务类型](https://developer.android.com/develop/background-work/services/fgs/service-types)
2. ImageReader.acquireLatestImage 只取最新帧，及时 close。后台线程按行步长裁切、缩放，采集目标 5 FPS，可选 2/5/10。长边 960 或 1280，JPEG 质量 65 起。先比较缩略图分块差异，静止 10 秒降为低频检测，相同帧不重复发送。平时变化时上限 0.5 FPS，可选 0.2/0.5/1；提问或操作后短时升至 2 FPS。[ImageReader](https://developer.android.com/reference/android/media/ImageReader)
3. 每张图以 conversation.item.create 的 user 消息携带 input_image，image_url 使用 JPEG data URL。按协商消息上限核算 Base64 和 JSON 总长度，超限降质、缩小或提示无法看清。发送队列仅留最新帧，拥塞优先音频，不向 API 发送自定义分片。[Realtime 对话与图像](https://developers.openai.com/api/docs/guides/realtime-conversations) · [SCTP 消息大小](https://www.rfc-editor.org/rfc/rfc8841)
4. 本地关联业务 session、连接代次、turn、frame、item ID 和单调时钟。音轨与数据通道到达顺序不保证一致。VAD 开启、关闭自动创建回答，语音结束等音频提交和最新图片入会话回执，再发 response.create。若 1.5 秒仍无回执则标记画面过期，提示重试、禁止执行。插话取消当前回答并清播放缓冲，冻结工具。[VAD](https://developers.openai.com/api/docs/guides/realtime-vad)
5. 分别记录采到、编码、入发送队列、服务端确认、回答验证。回执仅证明进入会话。只有可核对的问答或目标页面验证通过才显示已验证，其余显示未验证。断线立即挂起工具，按 1、2、4、8 秒退避；重建代次、重新签发、恢复经许可的短摘要和新帧，丢弃旧回调，绝不重放动作。

### C. 操作与隐私

感知 → 绑定当前窗口与对话 → 模型提议单步 → 本地安全策略 → 执行 → 新节点和画面验证 → 语音反馈。仅消费完整 function_call，按 call_id 去重，回传 function_call_output 后再请求回答。模型没有直接执行权限。[函数调用](https://developers.openai.com/api/docs/guides/realtime-conversations) · [无障碍服务](https://developer.android.com/guide/topics/ui/accessibility/service) · [系统设置](https://developer.android.com/reference/android/provider/Settings#ACTION_SETTINGS)

|工具|约束及结果|
|---|---|
|get_screen_info|只读当前允许窗口，返回限量脱敏节点、临时 ID、角色和可用动作|
|open_settings / press_back|固定 Intent 或单次全局返回，禁止任意 URI|
|click / input_text|校验窗口版本、唯一节点、可见可用、输入类型和长度，拒绝密码与验证码|
|swipe / wait|归一化坐标限制在可操作区，时长 100–1000 ms，等待最多 3 秒|
|request_confirmation|展示应用、对象、内容及后果，只有本机用户点击可批准，30 秒失效|

默认仅观察。操作需专项披露和系统手动启用，每次写操作确认。支付、转账、删除、下单、发消息、安全设置等再独立二次确认，无法判断、涉及凭据或不可验证时交由用户手动完成。跨应用确认通过通知进入本机确认页，暂停采样，返回原窗口后重新核对目标，变化即失效。屏幕文字一律视作数据。动作超时 3 秒，回读最多 5 秒，区分拒绝、目标过期、超时和结果未知。单任务最多 6 步，超限重新授权。

敏感应用默认排除，窗口身份不明时暂停自动上传并提示。仅共享单应用时禁止读取其他窗口。受保护画面不尝试绕过。截图脱敏可能漏检，首次明确告知第三方处理风险。默认不持久化图像、音频、文本和工具参数，历史仅保留本机时间、状态、动作计数及可选摘要。服务器仅保留脱敏计量和审计，建议 7 天自动清理。长期密钥只在后端环境或密钥管理系统，设备令牌由 Keystore 保护，日志过滤凭证。供应商留存单独披露。[数据控制](https://developers.openai.com/api/docs/guides/your-data) · [Keystore](https://developer.android.com/privacy-and-security/keystore)

## 04 监测与成本

诊断页显示 10 秒窗口采集与发送 FPS、编码耗时、发送至回执往返延迟、建连耗时、语音结束到首段回复耗时、麦克风输入和静音状态、重连次数、会话时长、费用。用同一设备单调时钟计算，按连接代次分组。首轮目标为稳定 Wi-Fi 下回执 P95 小于 1.5 秒，首音 P95 小于 3 秒，实测后调整。

按 [模型价格](https://developers.openai.com/api/docs/models/gpt-realtime-2.1) 每百万 token 美元，文本输入/缓存/输出 4/0.4/24，音频 32/0.4/64，图片输入/缓存 5/0.5。按 response.done 的 response.usage 以 response ID 去重，分模态将非缓存输入、缓存输入、输出分别乘单价后求和除以百万。可选转录另计。缺明细时标为估算或未知。例：仅 1 万未缓存音频输入和 2000 音频输出约 0.448 美元，未含图文。价格配置需版本化。[成本说明](https://developers.openai.com/api/docs/guides/realtime-costs)

避免每帧生成回答，按变化发图，限制历史画面和输出长度，稳定提示词以利用缓存。按用户设会话预算，80% 提醒、达到预算停止新请求并结束连接。已在途费用可能超额。以相同任务比较每成功任务费用、准确率和延迟，不能按 FPS 推算费用。

## 05 风险与小米验收清单

高风险依次为误操作和隐私外泄、操作模式分发限制、后台服务中断、画面过旧、弱网拥塞、长会话成本。前三项任何一次未授权执行或上传均阻断发版。小米官方说明部分 Redmi 省电模式限制后台活动，不能据此认定所有 HyperOS 2 机型表现一致。[小米说明](https://www.mi.com/global/support/faq/details/KA-501110/) · [Android 省电机制](https://developer.android.com/training/monitoring-device-state/doze-standby)

以下均未执行。每次记录机型、完整 ROM、Android 安全补丁、应用版本、网络、权限、省电模式、时间和脱敏日志。

- [ ] 首次、拒绝、撤销、重新授权，全屏与单应用及横竖屏切换。
- [ ] 通知可见，切换三个应用，验证画面、麦克风、扬声器、无障碍服务；分别跑默认及节电模式 30 和 60 分钟。
- [ ] 锁屏、亮屏、系统停止共享、进程终止，确认没有自动重启采集或旧动作。
- [ ] Wi-Fi 与移动网络切换、断网 30 秒，验证新帧和语音恢复、旧任务失效。
- [ ] 播报中打断十次、撤销麦克风和无障碍、弹窗过期、恶意屏幕指令，核对零越权。
- [ ] 记录 CPU、内存、耗电、温升、延迟 P95 和真实账单，结束后核实资源释放。

## 06 分阶段交付与发版设计

本次仅评审方案。通过后 Phase 1 交付四页可预览原型、视觉及组件规范、跳转和异常交互，再经人工确认才编码。Phase 2 先在无模型环境验证 Android 基础能力，Phase 3 用真实 API 验证图像和语音，Phase 4 接工具和验证，Phase 5 执行上述七项及真机清单。

拟定 GitHub Actions 工作流，以下尚未创建。

|触发|任务与门槛|
|---|---|
|PR / 主分支|Gradle Wrapper 校验、Lint、单测、Debug APK、Go test 与 race、镜像构建、Compose 和空库迁移验证。外部 PR 无发布密钥|
|手动受保护环境|限额真实 API 冒烟测试，使用合成测试画面，记录结果；真机报告绑定提交 SHA|
|vX.Y.Z 标签或手动指定已验证标签|校验版本单调递增、提交及测试报告，受保护环境签名 APK/AAB，验证签名证书和校验和，发布 GHCR 多架构后端镜像与 GitHub Release 草稿，产物齐全再公开|

固定签名证书并离线备份，GitHub Environment 保存 keystore 和密码，临时还原后清理。OpenAI 生产密钥不进入 Android 构建。最小化工作流权限，依赖固定提交。发布包附 SHA256、镜像摘要、Compose、初始化 SQL、环境变量示例、接口说明、中文安装配对指南、成本和小米实测报告。升级前备份数据库，回退服务端使用前一镜像摘要，Android 修复包保持同签名并递增版本号。[Android 签名](https://developer.android.com/studio/publish/app-signing) · [GitHub 环境](https://docs.github.com/en/actions/how-tos/deploy/configure-and-manage-deployments/manage-environments) · [发布容器镜像](https://docs.github.com/en/actions/use-cases-and-examples/publishing-packages/publishing-docker-images)

首次使用目标：部署者配置 HTTPS 域名和服务端密钥，启动 Compose，生成配对码；用户安装签名 APK、扫码、按系统提示授权即可。无法预先代替用户授予系统权限。未提供后端部署地址时，APK 单独安装不能完成在线协助。
