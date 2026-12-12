# EAT CI/CD Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在不合并 `main` 的前提下，为 EAT 建立可在 GitHub 公共仓库安全运行的 Android＋PocketBase CI，以及仅在人工触发和显式 Secrets 存在时生成签名草稿发布的 CD。

**Architecture:** `main` 保留 SL-002 开源基线；所有新工作位于 `ci/android-devops`。CI 使用 GitHub 托管的临时 Ubuntu Runner，后端与 Android 分离并行，发布工作流只响应 `workflow_dispatch`。签名配置只从环境变量读取，普通 PR 不接触发布 Secrets；Play 上传不在本次自动执行，产物先进入 GitHub Draft Release。

**Tech Stack:** GitHub Actions、JDK 17、Android SDK 36、Gradle Wrapper 8.14.2、Kotlin 2.2.20、PocketBase 0.40.6、Python 3 unittest、CodeQL、Android APK/AAB signing。

## Global Constraints

- 不合并、不变基、不强推 `main`；分支名为 `ci/android-devops`。
- 不写入账户密码，不提交私钥、JKS、Play 凭证、令牌、恢复码或设备证据。
- PocketBase 固定 `0.40.6`，SHA-256 固定为 `0e1f609158ed945f809f8a02ae012aa0427129c66ebb63c1aee76f2c0309373f`。
- Actions 全部固定到完整提交 SHA；`GITHUB_TOKEN` 默认只读，发布任务单独提权。
- 禁止 `pull_request_target` 执行未受信代码；公共仓库不使用自托管 Runner。
- 真机、硬件 Keystore、云部署和 Play 实际上传均不得伪报完成。
- Compose Robolectric 仅在已支持的 Debug 变体运行；Release 由 R8、AAB 和 Lint 验证，不复制依赖 Debug 测试清单的 UI 测试。
- 所有写入通过 WSL2 内部项目目录完成。

---

### Task 1: 可移植构建与发布签名边界

**Files:**
- Modify: `app/build.gradle.kts`
- Create: `scripts/verify_public_source.py`
- Modify: `scripts/package_deliverables.py`

**Interfaces:**
- Consumes: `EAT_UPLOAD_KEYSTORE_PATH`、`EAT_UPLOAD_STORE_PASSWORD`、`EAT_UPLOAD_KEY_ALIAS`、`EAT_UPLOAD_KEY_PASSWORD`。
- Produces: 无 Secrets 时可构建未签名 Release；四个变量齐全时由 AGP 自动签名 APK/AAB；`python3 scripts/verify_public_source.py` 返回 0 表示公开源码检查通过。

- [ ] **Step 1: 写入失败检查**

创建 `scripts/verify_public_source.py`，检查 Git 跟踪文件中不存在私钥、JKS、运行数据、交付 APK/ZIP、常见令牌，且所有 GitHub Actions `uses:` 都固定到 40 位 SHA；同时检查 `app/build.gradle.kts` 不再包含开发机绝对 schema 路径。

```python
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[1]
files = subprocess.check_output(["git", "ls-files"], cwd=ROOT, text=True).splitlines()
errors = []
for name in files:
    path = Path(name)
    if path.suffix.lower() in {".jks", ".keystore", ".apk"}:
        errors.append(f"forbidden tracked artifact: {name}")
    if any(part in {"pb_data", ".test-runs", ".verification", ".toolchain"} for part in path.parts):
        errors.append(f"forbidden tracked runtime data: {name}")
    if path.is_file() and path.stat().st_size <= 2_000_000:
        data = (ROOT / path).read_bytes()
        for pattern in (rb"-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----", rb"github_pat_[A-Za-z0-9_]{20,}", rb"gh[pousr]_[A-Za-z0-9]{20,}"):
            if re.search(pattern, data):
                errors.append(f"possible secret: {name}")
for name in files:
    if name.startswith(".github/workflows/") and name.endswith((".yml", ".yaml")):
        for number, line in enumerate((ROOT / name).read_text(encoding="utf-8").splitlines(), 1):
            if "uses:" in line and "./" not in line and not re.search(r"@[0-9a-f]{40}(?:\s|$)", line):
                errors.append(f"unpinned action: {name}:{number}")
if "/home/makaiqi" in (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8"):
    errors.append("app/build.gradle.kts contains a machine-specific absolute path")
if errors:
    raise SystemExit("\n".join(errors))
print(f"PUBLIC_SOURCE_OK files={len(files)}")
```

- [ ] **Step 2: 运行检查并确认当前构建文件失败**

Run: `cd /home/makaiqi/projects/EAT && python3 scripts/verify_public_source.py`
Expected: FAIL，指出 `app/build.gradle.kts` 的 `/home/makaiqi` 绝对路径；工作流尚不存在时不应有 Actions 错误。

- [ ] **Step 3: 实现可移植 schema 与条件签名**

将三个 `assets.srcDir("/home/makaiqi/projects/EAT/app/schemas")` 改为 `assets.srcDir("$rootDir/app/schemas")`。在 `android` 内加入四个环境变量 Provider 和仅在四项齐全时创建的 `upload` signingConfig；Release 指向该配置，并启用 R8 与资源压缩：

```kotlin
val signingValues = listOf(
    "EAT_UPLOAD_KEYSTORE_PATH",
    "EAT_UPLOAD_STORE_PASSWORD",
    "EAT_UPLOAD_KEY_ALIAS",
    "EAT_UPLOAD_KEY_PASSWORD",
).associateWith(providers::environmentVariable)
val signingReady = signingValues.values.all { it.isPresent }

signingConfigs {
    if (signingReady) {
        create("upload") {
            storeFile = file(signingValues.getValue("EAT_UPLOAD_KEYSTORE_PATH").get())
            storePassword = signingValues.getValue("EAT_UPLOAD_STORE_PASSWORD").get()
            keyAlias = signingValues.getValue("EAT_UPLOAD_KEY_ALIAS").get()
            keyPassword = signingValues.getValue("EAT_UPLOAD_KEY_PASSWORD").get()
        }
    }
}
buildTypes {
    release {
        if (signingReady) signingConfig = signingConfigs.getByName("upload")
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
}
```

把 `LICENSE`、`SECURITY.md` 加入源码包根文件清单，把 `.github` 加入源码目录清单。

- [ ] **Step 4: 验证源码检查和 Release 构建**

Run: `python3 scripts/verify_public_source.py`
Expected: `PUBLIC_SOURCE_OK`。
Run: `bash scripts/wsl-build.sh :app:bundleRelease :app:lintRelease`
Expected: BUILD SUCCESSFUL；无签名 Secrets 时产物明确为未签名测试产物，不称为商店包。

- [ ] **Step 5: 提交**

```bash
git add app/build.gradle.kts scripts/verify_public_source.py scripts/package_deliverables.py
git commit -m "build: make Android release CI-ready"
```

### Task 2: Android、后端与供应链 CI

**Files:**
- Create: `.github/workflows/ci.yml`
- Create: `.github/workflows/codeql.yml`
- Create: `.github/dependabot.yml`
- Create: `.github/CODEOWNERS`

**Interfaces:**
- Consumes: Task 1 的可移植构建与固定 PocketBase 安装脚本。
- Produces: push／PR 自动运行后端 13 项测试、Android JVM 测试、Debug APK、Release AAB、Lint、公开源码检查、依赖审查与 CodeQL；报告以 Artifacts 保留 14 天。

- [ ] **Step 1: 创建 CI 工作流**

`ci.yml` 使用 `push`、`pull_request`、`workflow_dispatch`，设置 `concurrency` 取消同分支旧运行，顶层 `permissions: contents: read`。`backend` 调用 `bash scripts/pocketbase-install.sh && bash scripts/backend-test.sh`；`android` 使用 JDK 17、SDK 36、`gradle/actions/setup-gradle`，执行 `./gradlew --no-daemon :app:testDebugUnitTest :app:assembleDebug :app:bundleRelease :app:lintDebug :app:lintRelease`；上传测试 XML、Lint 报告和 Debug APK。`dependency-review` 仅在 `pull_request` 运行。

```yaml
name: CI
on:
  push:
  pull_request:
  workflow_dispatch:
permissions:
  contents: read
concurrency:
  group: ci-${{ github.workflow }}-${{ github.ref }}
  cancel-in-progress: true
jobs:
  backend:
    runs-on: ubuntu-latest
    timeout-minutes: 20
    steps:
      - uses: actions/checkout@d23441a48e516b6c34aea4fa41551a30e30af803
      - run: python3 scripts/verify_public_source.py
      - run: bash scripts/pocketbase-install.sh
      - run: bash scripts/backend-test.sh
  android:
    runs-on: ubuntu-latest
    timeout-minutes: 45
    steps:
      - uses: actions/checkout@d23441a48e516b6c34aea4fa41551a30e30af803
      - uses: actions/setup-java@b6effb05e454b25005698d916606bdc6ffcbf961
        with: {distribution: temurin, java-version: '17', cache: gradle}
      - uses: android-actions/setup-android@9fc6c4e9069bf8d3d10b2204b1fb8f6ef7065407
      - uses: gradle/actions/setup-gradle@0723195856401067f7a2779048b490ace7a47d7c
      - run: yes | sdkmanager --licenses >/dev/null
      - run: sdkmanager "platforms;android-36" "build-tools;36.0.0"
      - run: ./gradlew --no-daemon :app:testDebugUnitTest :app:assembleDebug :app:bundleRelease :app:lintDebug :app:lintRelease
      - uses: actions/upload-artifact@b7c566a772e6b6bfb58ed0dc250532a479d7789f
        if: ${{ !cancelled() }}
        with:
          name: eat-ci-reports
          path: |
            app/build/test-results/
            app/build/reports/
            app/build/outputs/apk/debug/app-debug.apk
          if-no-files-found: error
          retention-days: 14
  dependency-review:
    if: github.event_name == 'pull_request'
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@d23441a48e516b6c34aea4fa41551a30e30af803
      - uses: actions/dependency-review-action@2031cfc080254a8a887f58cffee85186f0e49e48
```

- [ ] **Step 2: 创建 CodeQL 与依赖更新配置**

CodeQL 矩阵扫描 `java-kotlin` 与 `javascript-typescript`；Java/Kotlin 使用 manual build 并执行 `:app:compileDebugKotlin`，JS/TS 使用 none。`permissions` 仅增加 `security-events: write`。Dependabot 每周检查 `github-actions` 与 `gradle`，只开 PR，不自动合并。CODEOWNERS 将工作流、签名构建和后端权限文件指向 `@makaiqi8`。

- [ ] **Step 3: 静态验证**

Run: `python3 scripts/verify_public_source.py`
Expected: 所有第三方 `uses:` 均为完整 SHA，输出 `PUBLIC_SOURCE_OK`。
Run: `git diff --check`
Expected: 无空白错误。

- [ ] **Step 4: 提交并推送分支**

```bash
git add .github docs/plans/SL-002B-ci-cd.md
git commit -m "ci: add Android backend and supply-chain checks"
GIT_SSH_COMMAND='ssh -i /home/makaiqi/projects/EAT/.toolchain/github-eat/id_ed25519 -o IdentitiesOnly=yes' git push -u origin ci/android-devops
```

### Task 3: 人工签名草稿发布 CD

**Files:**
- Create: `.github/workflows/release.yml`
- Create: `docs/CI_CD.md`
- Create: `SECURITY.md`

**Interfaces:**
- Consumes: Task 1 四个签名环境变量；GitHub Environment `release` 中的 `EAT_UPLOAD_KEYSTORE_BASE64` 与三个密码／别名 Secrets。
- Produces: 手动 `workflow_dispatch` 后运行全部验证，生成并校验签名 APK/AAB、SHA-256、构建来源证明和 GitHub Draft Release；不自动上传 Play。

- [ ] **Step 1: 创建发布工作流**

`release.yml` 只接受 `workflow_dispatch` 和输入 `tag`。`verify` 重跑后端与 Android 检查；`draft-release` 依赖 `verify`，声明 `environment: release`，仅该 job 获得 `contents: write`、`id-token: write`、`attestations: write`。先检查 Secrets 是否存在，再 Base64 解码 JKS 到 `$RUNNER_TEMP`，执行 `:app:assembleRelease :app:bundleRelease`，用 `apksigner verify --print-certs` 和 `jarsigner -verify` 验证，生成 `SHA256SUMS.txt`，调用 `actions/attest-build-provenance`，最后用 Runner 自带 `gh release create --draft` 创建草稿。

- [ ] **Step 2: 写安全与操作文档**

`docs/CI_CD.md` 记录官方依据、分支策略、Secrets 名称、Environment 必需审批人、上传证书与 Play App Signing 分离、草稿发布后人工检查再上传 Play internal track。`SECURITY.md` 给出私下报告渠道和禁止提交真实凭证的规则，不复制任何账户密码。

- [ ] **Step 3: 验证发布边界**

Run: `python3 scripts/verify_public_source.py && git diff --check`
Expected: 通过；`release.yml` 不含 `pull_request` 或 `push` 触发器，不含明文密钥，不调用 Play 上传。

- [ ] **Step 4: 提交并推送**

```bash
git add .github/workflows/release.yml docs/CI_CD.md SECURITY.md scripts/package_deliverables.py
git commit -m "cd: add gated signed draft releases"
GIT_SSH_COMMAND='ssh -i /home/makaiqi/projects/EAT/.toolchain/github-eat/id_ed25519 -o IdentitiesOnly=yes' git push origin ci/android-devops
```

### Task 4: 本地与 GitHub 双层验收

**Files:**
- Modify: `docs/VALIDATION.md`
- Modify: `HANDOFF.md`

**Interfaces:**
- Consumes: Tasks 1～3 的分支提交。
- Produces: 本地命令结果与 GitHub Run URL／状态分别记录；不合并 `main`。

- [ ] **Step 1: 本地全量验证**

Run: `python3 scripts/verify_public_source.py`
Run: `bash scripts/backend-test.sh`
Run: `bash scripts/wsl-build.sh :app:testDebugUnitTest :app:assembleDebug :app:bundleRelease :app:lintDebug :app:lintRelease`
Expected: 后端 13/13；Android 测试数按 XML 实报；构建成功；Lint 0 错误，警告按实际报告。

- [ ] **Step 2: GitHub 验证**

确认 `ci/android-devops` 的 CI 与 CodeQL Run 均成功；若有失败，读取日志修复并重跑。Draft Release 工作流只做静态检查，因未配置签名 Secrets 不手动执行，不伪报签名发布成功。

- [ ] **Step 3: 记录并提交**

在 `docs/VALIDATION.md` 写明本地与 GitHub 结果、未执行签名／真机／Play 缺口；更新 `HANDOFF.md` 后执行：

```bash
python3 scripts/handoff.py --check --root /home/makaiqi/projects/EAT
```

Expected: `RESULT: ALL PASS`。推送同一 CI 分支，保持 `main` 在 `9f64332`，随后才创建 `feat/sl-003`。
