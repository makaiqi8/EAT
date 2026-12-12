# 会话交接文档（HANDOFF）

（截至 2026-12-12）

## 一、当前进展
- EAT 已开源至 `https://github.com/makaiqi8/EAT`，`main` 保持 SL-002 基线提交 `9f6433239b6432541c4f38dd27c1a0c35d017bca`；CI/CD 与测试修复仅在 `ci/android-devops`，草稿 PR `#1` 未合并。
- 最新代码提交 `12529b4` 的 push CI 与 CodeQL 均成功：CI run `48943556208`、CodeQL run `48943556139`；PR 的 Android 与 CodeQL 也成功；Dependency graph 与 Dependabot 安全功能已在仓库设置中启用，最新文档提交正在重跑完整检查。
- 本地最终验证：后端 13/13、Android 30/30 通过；Debug APK、Release AAB、Debug／Release Lint 成功，均 0 错误、16 条依赖版本提示。后端回环代理导致的 502 已修复并连续三轮通过，StateFlow 测试竞态已修复并强制三轮通过。
- 已加入 CI、CodeQL、Dependabot、CODEOWNERS、公开源码检查和人工签名 Draft Release；临时合成证书的 APK／AAB 签名验证通过，证书已删除，未配置生产上传密钥。
- Secret Protection 已启用，Push protection 为 `On`。Dependency graph、Dependabot alerts 和 security updates 均已现场核验为 `On`。

## 二、下一步
- 第一件事：重跑并确认 PR `#1` 的 Dependency review 及 push／PR 的 CI 与 CodeQL 全部通过后，再开始 SL-003；不再要求用户手动启用 Dependency graph。
- SL-003 按用户要求采用一个主实施块，减少继续细分为多个子切片，只保留必要计划、权限／事务测试和整体验证节点；从 `ci/android-devops` 另开 `feat/sl-003`，不合并 `main`。
- 签名发布须在受保护 `release` Environment 配置上传密钥后才可手动运行；不自动上传 Google Play，不使用临时证书冒充生产证书。

## 三、验证缺口
- Dependency graph 已启用，但最新提交的 GitHub Checks 尚待完成；未确认全绿前不得开始 SL-003。
- 未执行真实 GitHub 签名 Draft Release、生产上传证书验证或 Play 上传；`release` Secrets 未配置。
- 未连接安卓设备，未做真实进程重启、硬件 Keystore、屏幕视觉检查或真机交互；本地 JVM 与 GitHub Checks 不能替代设备验收。
- SL-003 厨房、菜谱、分类与核心订单批次尚未开始；多厨房创建／加入、共享订单批次、聚会、联系人、离线同步和云部署仍未完成。

## 四、下次会话开始需补读
- `docs/CI_CD.md`
- `docs/plans/SL-002B-ci-cd.md`
- `docs/VALIDATION.md`
- `.github/workflows/ci.yml`
- `.github/workflows/codeql.yml`
- `.github/workflows/release.yml`
- `app/src/test/java/com/mashangkaifan/eat/data/AccountIsolationTest.kt`
- `backend/tests/test_slice_a.py`
