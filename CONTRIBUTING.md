# 贡献指南

先查看已有 Issues。较大的架构调整请先描述使用场景、兼容性影响和计划，再开始实现。

1. Fork 仓库，从 main 创建主题分支。开发环境见[构建指南](docs/SETUP.md)。
2. 每个 PR 聚焦一个变更，补充对应测试。涉及界面时附脱敏截图，涉及权限时说明拒绝与撤销后的行为。
3. 从仓库根目录运行相关检查。

```bash
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
(cd server && go test -race ./... && go vet ./...)
```

请在 PR 中列明已执行和未执行的检查。设备问题应包含 Android 版本、机型、ROM、应用版本、复现步骤与预期结果。禁止提交真实 API Key、配对凭证、签名文件以及包含用户数据的录屏。

安全漏洞请按[安全政策](SECURITY.md)私下报告。
