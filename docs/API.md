# 服务接口与计费

除 GET /health 外，所有请求须使用 HTTPS 及 Authorization 头，值为 Bearer 空格再加 APP_TOKEN。仅适合单人自托管。轮换 .env 中的令牌后重建 api 容器并重新配对。长期密钥不经手机。客户端凭证在有效期内可以复用，不能用作不可绕过的硬预算。

|接口|请求和响应|
|---|---|
|GET /health|进程检查，返回 ok|
|GET /config|返回 model，仅验证后端令牌|
|POST /sessions|空 JSON。返回 id、model、value、expires_at。value 是 30 秒临时凭证，不记录、不缓存|
|POST /sessions/{id}|JSON 字段 usd、turns、end、action。上报累计估算、轮数、结束标志和工具名。返回 Until、USD、Turns。最大 1024 字节|

未认证 401，非法计量 400，已结束或未知 404，建连限流 429，模型拒绝或不可达 502。服务端限制每两秒一次签发，最多八个未过期记录，记录最长一小时。签发记录不等于模型活动连接。

手机向 [Realtime calls](https://developers.openai.com/api/reference/resources/realtime/subresources/calls/methods/create) 发送 SDP，WebRTC 传音频，同一 oai-events 通道发送 input_image、接收语音事件及函数调用。Go 负责[临时凭证](https://developers.openai.com/api/reference/resources/realtime/subresources/client_secrets/methods/create)，不转发音视频。工具定义见 server/main.go。模型只提交建议，手机校验并交给用户确认。断线后旧连接的事件失效。

按 [gpt-realtime-2.1](https://developers.openai.com/api/docs/models/gpt-realtime-2.1) 的 response.done usage 分模态计算。单位美元/百万 token，按未缓存输入、缓存输入、输出分别计价。文本 4 / 0.4 / 24，音频 32 / 0.4 / 64，图片 5 / 0.5 / 无。每种输入先扣缓存数量。客户端按已收到的轮次累计，重连后继续。断线丢失、计量字段缺失、模型变更和价格调整会产生偏差，以供应商账单为准。更换 MODEL 时同步更新 estimate。
