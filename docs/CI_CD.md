# EAT CI/CD 与签名发布

日期：2026-12-12
分支：`ci/android-devops`（不表示已合并 `main`）

## 分支与发布边界

- `main` 保存 SL-002 开源基线；CI/CD 从 `ci/android-devops` 验证，SL-003 后续从该分支另开功能分支。
- 不自动合并 Pull Request，不自动推送 `main`，不自动上传 Google Play。
- 普通 CI 只生成 Debug APK 和未签名 Release AAB 构建结果；签名草稿发布仅由人工 `workflow_dispatch` 触发。
- 真机、硬件 Keystore、生产上传证书、云后端和 Play 发布是独立验收项，不能由 CI 成功替代。

## 工作流

| 工作流 | 触发 | 职责 |
|---|---|---|
| `CI` | push、pull_request、手动 | 公开源码检查、PocketBase 集成测试、Android JVM 测试、Debug APK、Release AAB、Debug／Release Lint、报告与 APK Artifacts |
| `CI / Dependency review` | pull_request | 阻止引入中等级别及以上的已知漏洞依赖；依赖图在 `main` push 时提交 |
| `CodeQL` | push、pull_request、每周、手动 | Java/Kotlin 手工构建分析与 JavaScript/TypeScript 静态分析，使用 `security-and-quality` 查询 |
| `Signed draft release` | 仅手动 | 全量复验、Secrets 存在性检查、签名 APK/AAB、签名校验、SHA-256、来源证明、GitHub Draft Release |

Actions 全部固定到完整提交 SHA；`GITHUB_TOKEN` 顶层只有 `contents: read`，只有草稿发布任务获得写入、来源证明所需权限。未使用 `pull_request_target`，公共仓库使用 GitHub 托管的临时 Runner。

Compose Robolectric 测试只在当前支持的 Debug 变体执行；Release 通过 R8、AAB 和 Lint 验证。未把依赖 Debug 测试清单的 UI 测试复制到 Release 变体。

CodeQL 的 Gradle 编译只对依赖下载／网络错误重试一次，间隔 15 秒；真实源码编译错误不重试，避免用反复运行掩盖代码问题。

## 本地对应命令

```bash
cd /home/makaiqi/projects/EAT
python3 scripts/verify_public_source.py
bash scripts/pocketbase-install.sh
bash scripts/backend-test.sh
bash scripts/wsl-build.sh :app:testDebugUnitTest :app:assembleDebug :app:bundleRelease :app:lintDebug :app:lintRelease
```

`scripts/verify_public_source.py` 检查 Git 跟踪文件中的常见密钥、私钥、签名文件、运行数据、APK/ZIP，以及未固定 SHA 的 Actions。它是补充检查，不替代 GitHub Secret Scanning、Push Protection、CodeQL 或人工审查。

## 配置受保护的签名发布

1. 在 GitHub 仓库创建 `release` Environment，并配置必需审批人；不要先把上传密钥放进普通 PR 可见环境。
2. 准备独立的上传密钥。Play App Signing 的应用签名密钥与上传密钥应分离，上传证书可重置，应用签名密钥不进入本仓库。
3. 在 `release` Environment 配置以下 Secrets：
   - `EAT_UPLOAD_KEYSTORE_BASE64`：上传 JKS 的 Base64 内容。
   - `EAT_UPLOAD_STORE_PASSWORD`：JKS 密码。
   - `EAT_UPLOAD_KEY_ALIAS`：上传密钥别名。
   - `EAT_UPLOAD_KEY_PASSWORD`：上传密钥密码。
4. 手动运行 `Signed draft release`，输入目标 tag。任务先检查 Secrets 是否存在，再解码到 Runner 临时目录；不会打印密钥内容。
5. 检查 APK 的 `apksigner verify --print-certs`、AAB 的 `jarsigner -verify`、SHA-256、来源证明和 Draft Release。
6. 人工确认版本、隐私、需求与真机验收后，再上传 Google Play internal track。当前没有 Play Service Account，也没有自动商店发布任务。

正式上传证书未配置时，发布工作流会明确失败；这不影响普通 CI 的未签名构建验证。不得用 Debug 证书或临时测试证书冒充生产上传证书。

## 推荐仓库保护

- `main` 要求 Pull Request、必需审批和 CI／CodeQL 状态检查，禁止 force push 与删除。
- 对 `.github/workflows/`、`app/build.gradle.kts`、后端权限文件应用 CODEOWNERS 审查。
- 开启 Secret Scanning、Push Protection、Dependabot alerts 和 Dependency graph。
- 只在受保护的 `release` Environment 保存发布 Secrets，并定期轮换。

## 官方与参考依据

- Android 持续集成：https://developer.android.com/studio/projects/continuous-integration
- Android 应用签名与 Play App Signing：https://developer.android.com/studio/publish/app-signing
- GitHub Android starter workflow：https://github.com/actions/starter-workflows/blob/main/ci/android.yml
- GitHub Gradle 构建指南：https://docs.github.com/actions/guides/building-and-testing-java-with-gradle
- GitHub Actions 安全加固：https://docs.github.com/en/actions/security-for-github-actions/security-guides/security-hardening-for-github-actions
- Now in Android 构建与发布：https://github.com/android/nowinandroid/tree/main/.github/workflows

参考项目中的自动提交基线、写权限 PR、自托管设备和直接 Release 做法没有原样照搬；本仓库按公共开源与当前原型阶段收窄权限和触发器。
