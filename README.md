# 马上开饭

面向家庭成员与朋友聚餐、共享厨房和日常饮食记录的安卓原生应用。首个视觉主题为 3D 果冻质感瓷片。

## 开源与 CI/CD

- 公开仓库：`https://github.com/makaiqi8/EAT`，根目录 `LICENSE` 为 MIT 许可证。
- Android、PocketBase、依赖审查、CodeQL 与人工签名草稿发布说明见 `docs/CI_CD.md`。
- 功能分支验证不代表已合并 `main`，本地测试也不替代 GitHub Checks、真机或 Play 验收。

## 当前状态

- `SL-001` 本地 Room＋Preferences DataStore 持久化原型已完成源码、8 项 JVM 测试、APK 与 Lint 验收；真机重启验收仍待设备重新连接。
- 111 张业务参考图及用户文字回复已整理为正式需求基线，**尚未把这些新需求宣称已实现**。
- `SL-002` 切片 A～D 及限流加固已完成本地验证：后端 13 项、Android 30 项测试通过，APK、源码包和 SHA-256 已生成并复核；真机验收待设备连接与明确授权。不使用短信验证码。
- `SL-003` 计划内功能已完成本地验证：后端 21 项、Android 49 项测试通过。完整菜谱字段／编辑／排序／状态／批量管理、必点菜、订单明细与批量管理，以及 WorkManager 离线队列和失败重试均已实现；真机验收仍待设备授权。
- 不做价格、库存、支付、会员、广告、虚拟币或厨房克隆。

## 项目结构

- `app/src/main/java/com/mashangkaifan/eat/data`：Room 离线数据、Preferences 偏好、网络数据层与仓库。
- `ui/components`：果冻瓷片、按钮、菜谱卡片、底部导航等设计系统。
- `feature/*`：按用户功能划分的 Compose 页面。
- `backend/pb_hooks`、`backend/pb_migrations`、`backend/tests`：PocketBase 受控扩展、集合迁移和集成测试；`backend/pb_data` 仅为本地运行数据，禁止打包。
- `docs/REQUIREMENTS_BASELINE.md`：已确认业务规则，优先于全部截图。
- `docs/ARCHITECTURE.md`：Android＋PocketBase 共享架构、权限、同步与测试设计。
- `docs/plans/`：按最小切片划分的 `SL-XXX.md` 实施计划。
- `scripts/`：隔离构建、工具链、停止预览和交接校验脚本。
- `docs/UI_PROMPTS.md`：生成式资产提示词。
- `docs/ASSET_SOURCES.md`：照片与生成资产来源。

## 隔离构建

所有工具与缓存均在项目目录内：`.toolchain`、`.gradle-home`、`.home`、`.tmp`、`.android`。不要设置或修改宿主机全局 JDK/SDK。

在 WSL2 Ubuntu 中：

```bash
cd /home/makaiqi/projects/EAT
bash scripts/wsl-toolchain.sh  # 已准备好时可跳过
bash scripts/wsl-build.sh :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

设备 UI 测试需要用户重新连接并明确授权的设备或模拟器：

```bash
bash scripts/wsl-build.sh :app:connectedDebugAndroidTest
```

实际验证结果以 `docs/VALIDATION.md` 为准。编译成功不等于业务完成，本地后端不等于云部署。

## 本地 PocketBase 后端

```bash
cd /home/makaiqi/projects/EAT
bash scripts/pocketbase-install.sh  # 固定 v0.40.6 并核验 SHA-256
bash scripts/backend-test.sh        # 18 项后端集成测试，无需真机
bash scripts/backend-dev.sh         # 仅监听 127.0.0.1:8090
```

测试使用独立临时数据目录并自动停止服务；开发数据只写 `backend/pb_data/`。当前已有本地认证与账号隔离 UI，五 Tab 只展示当前账号数据；没有云部署、生产认证或真机验收。

## 交付物与验证

- `deliverables/EAT-debug.apk`：当前 SL-002 账号隔离版本 Debug APK，已通过签名验证；不是商店发布包。
- `deliverables/EAT-source.zip`：当前源码包，不含工具链、运行数据、缓存、设备证据和用户参考图。
- `deliverables/SHA256SUMS.txt`：当前 APK 与源码包的最终 SHA-256。
- `docs/VALIDATION.md`：实际测试、哈希与设备验证边界。

## 手机实时预览

当前设备已断开且预览已停止。仅在用户重新连接并明确授权后，显式设置本次 `ANDROID_SERIAL`，再在 WSL 中分别运行 `python3 verification/mcp_stream.py` 和 `python3 verification/preview_page.py`，然后在侧边栏打开 `http://127.0.0.1:7184`。详见 `docs/PHONE_PREVIEW.md`。
