# Security Policy

## 报告漏洞

请优先使用 GitHub 仓库的 Private vulnerability reporting／Security advisory 私下报告。不要为未修复的越权、令牌、恢复码、签名或隐私问题创建公开 Issue，也不要在报告中放入真实凭证、手机号、恢复码或设备数据。

## 支持范围

当前仓库是开发中的开源原型。本地 PocketBase 验证不等于云部署或生产认证，Debug APK 不等于商店发布包。安全问题修复以 `main` 的已发布版本为准，功能分支不视为稳定发布。

## 贡献者边界

- 不提交账户密码、私钥、JKS、Play 凭证、完整令牌、恢复码、`backend/pb_data/` 或设备证据。
- 不使用真实用户数据编写公开测试夹具。
- 不通过日志、Issue、PR、Actions Artifacts 或截图传播敏感信息。
- 发现已提交的秘密时，立即停止传播并轮换；仅从 Git 历史删除不能使秘密恢复安全。
