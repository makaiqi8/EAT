# 马上开饭：项目级 Agent 指南

## 1. 项目根与产品边界

- 项目根固定为 `/home/makaiqi/projects/EAT`。所有源码、构建工具、缓存和临时文件只通过 WSL2 内部通道写入，禁止 UNC 路径转义和宿主机环境污染。
- 公开仓库为 `https://github.com/makaiqi8/EAT`。不得擅自合并 `main`、改写历史或强推；新工作使用功能分支，提交与推送前核对分支和公开源码边界。
- 包名 `com.mashangkaifan.eat`，目标是家庭／朋友聚餐与饮食记录，不是商业收银、外卖或会员广告平台。
- `main` 仍为 SL-002 基线；当前功能分支实现 SL-003 厨房、分类和核心订单批次。账号、共享厨房、聚会和公开内容必须按 `docs/REQUIREMENTS_BASELINE.md` 实现，禁止把旧演示数据或本地订单称为真实在线能力。
- 不做价格、金额、支付、菜谱库存、会员、充值、广告、虚拟币、厨房克隆、商业化额度。菜品、分类和成员数量只做统计。
- 设备测试必须由用户明确授权并连接。不得清数据、卸载其他应用、root、刷机、改系统设置或安装无关辅助工具。用户断开时立即停止预览，不重连。

## 2. 开工与交接

- 新会话先读 `HANDOFF_BOOTSTRAP.md` 列出的治理文件，再读 `HANDOFF.md` 与任务相关源码。
- `HANDOFF.md` 是唯一交接快照，采用四段：当前进展、下一步、验证缺口、下次会话开始需补读。不得另建第二套编号交接文件。
- `AGENTS.md` 管长期纪律；`HANDOFF_INVARIANTS.md` 管不可违反的红线；`HANDOFF.md` 管当前快照，不能互相替代。
- 写交接后必须执行：`python3 scripts/handoff.py --check --root /home/makaiqi/projects/EAT`，FAIL 必须修完。

## 3. 构建与验证

所有构建都在 WSL 项目目录内，使用项目隔离工具链：

```bash
cd /home/makaiqi/projects/EAT
bash scripts/wsl-toolchain.sh  # 已准备好时跳过
bash scripts/wsl-build.sh :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

- GitHub Actions 的 Android、后端、依赖审查与 CodeQL 配置见 `docs/CI_CD.md`；签名发布只走人工草稿发布，不把未签名构建称为商店包。
- 不把源码完成等同于编译通过，不把编译通过等同于真机验证通过，不把本地后端等同于云部署。
- 每次交付分别报告：源码、编译、JVM 测试、后端权限测试、Lint、设备安装／启动、真实交互、未执行缺口。
- 真机自动化优先读取 UI 层级后点击；需要输入权限时由用户手动开启，不得绕过 `INJECT_EVENTS`。
- 设备重连后使用显式序列号和独立 ADB 端口，避免影响其他会话。
- 后端二进制、数据、日志与缓存仅在项目内；开发服务只绑定 `127.0.0.1`，禁止隐式公网监听或云项目创建。

## 4. 数据、账号与权限纪律

- Room 是设备端离线事实源；服务端是账号、联系人、厨房成员、聚会和公开内容的共享权威来源。禁止第二份可写内存业务真相。
- DataStore 只保存主题、当前厨房、布局等轻量偏好；搜索、分类、选中日期和 Snackbar 是界面瞬态。密码、恢复码和完整令牌不得写入普通 DataStore。
- Repository 读取使用 Flow，ViewModel 用 `stateIn` 生成不可变 UiState；写入使用 main-safe suspend，网络调用只留在数据层。
- 所有查询和写入必须有 `ownerId/kitchenId/gatheringId` 等正确作用域，禁止依赖客户端自报权限或硬编码 `kitchen-family`。
- 账号应用层面平等，厨房内分创建者／管理员／成员；聚会是独立关系，加入聚会不自动成为厨房成员。
- 聚会参与者各有独立下单菜篮，全员可看本次全部订单；普通厨房成员只看自己的订单。
- 下单菜篮与食材采购清单、菜谱库存、冰箱数量是不同模型，禁止混表。
- 订单快照只保留菜名、规格和数量，禁止价格或库存快照；多次加菜形成批次，状态与出餐／退菜映射按需求基线执行。
- 找回密码禁止只凭手机号改密，必须使用一次性恢复码并走官方密码重置与旧令牌失效流程。
- 示例种子只能执行一次，不得覆盖用户数据。数据库升版必须保留 schema 和 migration；SL-001 的价格字段属于历史原型，不得迁入新模型。
- 网络同步后续只能叠加在本地 SSOT 上，使用 WorkManager、唯一任务、指数退避和幂等队列，不让 UI 直接请求 Retrofit。

## 5. 已踩过的坑，禁止重复

1. **依赖元数据**：DataStore 1.3 需要 Kotlin 2.2 元数据。当前固定 Kotlin 2.2.20＋KSP 2.2.20-2.0.2，升降级必须整体验证。
2. **扩展函数导入**：`AppRepositoryWrites.kt` 中的扩展函数必须在使用包中显式 import，不能当成员函数调用。
3. **导航状态**：目的地与底部选中状态必须同步更新，不能只修改返回栈；菜篮必须有明确高度。
4. **MCP 协议**：当前 scrcpy-mcp SDK 使用逐行 JSON，不是 Content-Length。修改协议前先读实际依赖源码。
5. **MJPEG 预览**：侧边栏打开包装页 `7184`，真实流只监听 `7183`，均仅限 localhost，避免直接流导航骨架。
6. **测试兼容**：Android 16+ 用 Espresso 3.7+、Test Core/Runner 1.7+；Robolectric 4.17 的 SDK 36/37 需要 Java 21。本阶段 JVM 测试固定 `@Config(sdk = [35])`，不得冒充 Android 17 真机结果。
7. **源码打包**：不得包含 `.toolchain`、`.gradle-home`、`.npm-cache`、`node_modules`、`backend/pb_data/`、用户参考图、设备证据、令牌或恢复码。
8. **StateFlow 测试**：禁止在 Robolectric 主线程用 `runBlocking` 等待同线程 StateFlow；使用 `runTest`，长期 StateFlow 放入 `backgroundScope`。
9. **环境检查**：通用 checker 必须读取与 `scripts/wsl-build.sh` 相同的隔离 JDK/SDK。已固定 `buildToolsVersion = "36.0.0"`；`pending` 不是通过。
10. **设备地址**：预览和原生流程脚本不得保存历史默认序列号；每次经用户授权后显式注入 `ANDROID_SERIAL`，缺失时必须在启动 ADB/scrcpy 前失败。
11. **PocketBase 0.40.6**：路由处理函数在独立 JSVM 运行时执行，文件顶层闭包不会复制；共享辅助函数放普通 `.js` 模块，并在处理函数内 `require(__hooks + "/模块.js")`。默认邮箱为必填，手机号路线必须显式改为可选并自建唯一 `username`，不得伪造邮箱。
12. **Android 认证测试**：Compose Robolectric 必须开启 `isIncludeAndroidResources`；`FakeAndroidKeyStore` 仅属于测试源码，不得冒充硬件 Keystore。OkHttp 5.5.1 要求 compileSdk 37，当前 Retrofit 3.0.0 按官方 POM 固定 OkHttp 4.12.0，不为依赖提示升级 AGP。切片 C 完成前不得在认证导航中开放旧五 Tab 演示数据。
13. **账号与厨房隔离**：业务 DAO 必须同时携带 `ownerId + kitchenId`；旧演示数据只允许归 `legacy-demo / kitchen-family`。复杂 `@collection` 权限联表不得未经实测直接使用，当前角色判断走受控 JSVM 命令并锁定直接菜谱 API。Room 2→3 已删除价格列，禁止复活；迁移测试 schema 使用项目内明确的 assets 路径。
14. **账号限流**：注册、密码登录、恢复码兑换和官方确认重置必须使用 PocketBase 原生限流规则，按路径与 IP 分桶，不自研通用框架。后续联系人搜索和业务接口需分别配置并实测 429 与独立桶。

## 6. 实施方式

- 按 `docs/plans/SL-XXX.md` 的最小切片逐项完成，每片有独立边界和可验证结果，失败先修复再继续。
- 计划放 `docs/plans/`，可执行脚本放 `scripts/`，PocketBase 扩展放 `backend/pb_hooks/`；根目录只保留构建入口、README 与契约要求的治理文件。
- 优先复用 Jetpack、PocketBase、官方示例和成熟开源库，不创建万能 BaseActivity/BaseViewModel，不机械套 Clean Architecture，不自建通用后端或权限框架。
- 修改 UI 时保持原生 Compose、48 dp 触控目标、文字对比度、长中文和屏幕阅读器可用性，不用整页图片代替组件。
- 首个主题为 3D 果冻瓷片；新增主题只能依赖前端设计令牌，不得要求修改业务数据。
- 依赖版本只在 `gradle/libs.versions.toml` 管理；PocketBase 版本和 SHA-256 固定，禁止 latest 漂移。
- 文档只写已验证事实；未执行项进入 `HANDOFF.md` 的验证缺口。交接与文档中禁止明文密钥、恢复码和截图。

## 7. 实时预览与 ARTEMIS

- 实时预览是可选项，不是应用运行依赖。启动、停止只操作项目内进程，见 `docs/PHONE_PREVIEW.md`。
- 不安装 ARTEMIS 全局规则、全局 MCP 配置或手机辅助服务。后续需要自然语言探索测试时再单独评审数据与安全边界。
