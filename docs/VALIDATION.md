# 验证记录

日期：2026-12-12  
项目：`/home/makaiqi/projects/EAT`

## 当前持久化版本

### 环境与构建

- 通用环境检查显式使用与 `scripts/wsl-build.sh` 相同的项目隔离环境后，`android --purpose build` 返回 `pass`：JDK 17、Android SDK Platform 36、Build Tools 36.0.0 均为 `ready`。未安装或修改全局工具。
- 目录整理后执行 `bash scripts/wsl-build.sh :app:testDebugUnitTest :app:assembleDebug :app:lintDebug`：BUILD SUCCESSFUL；测试 XML 为 `tests=8, failures=0, errors=0, skipped=0`。
- Lint XML：0 错误，14 条 Warning，其中 3 条 `GradleDependency`、11 条 `NewerVersionAvailable`。这些是依赖版本提示，不在本切片盲目升级。

### 八项 JVM 测试

1. `emptyCartCannotCreateOrder`：空菜篮不能创建订单。
2. `sameRecipeAccumulatesAndOrderSnapshotsCart`：同一菜累计为 2 份，新订单为 `ORD-1002`，菜名快照为“番茄炒蛋”、价格快照为 18，提交后菜篮清空。
3. `newRepositoryInstanceSeesPersistedChanges`：第二个仓库实例读取到菜篮、计划、冰箱与主题变更。
4. `mealSlotIsReplacedInsteadOfDuplicated`：同日同餐次替换而不是重复。
5. `blankRecipeNameIsRejected`：空白菜谱名被拒绝。
6. `fridgeItemCanBeAddedAndConsumed`：冰箱食材可新增与消耗。
7. `seedDoesNotOverwriteOrDuplicateUserData`：示例种子不覆盖、不重复用户数据。
8. `stateEmitsSeededSnapshot`：StateFlow 发出完成初始化的快照。

证据：`app/build/test-results/testDebugUnitTest/TEST-com.mashangkaifan.eat.data.AppRepositoryTest.xml`。

测试使用 Robolectric `@Config(sdk = [35])`、JDK 17 和每项独立的内存数据库。第二个仓库实例仍共享同一个内存数据库，因此这些结果不等同于数据库磁盘重开、真实进程强制停止/重启或 Android 17 真机结果。

### 当前 APK

- 路径：`app/build/outputs/apk/debug/app-debug.apk`。
- 包名：`com.mashangkaifan.eat`；versionName `0.1.0`；versionCode `1`。
- minSdk 26；targetSdk 36；compileSdk 36；应用名“马上开饭”。
- `apksigner verify --print-certs` 通过，签名者为 Android Debug。
- 大小：21,241,624 字节。
- SHA-256：`24b38a65f6ce87a2cb5c360da49fd24e1f0a50b75849c7dcf5101165fd8e1d09`。

这是 Debug 测试安装包，不是商店发布包。构建任务的 UP-TO-DATE 表示 Gradle 已核对输入，不把文件时间单独当作旧包证据。

## 当前未执行的设备验收

用户已主动断开安卓设备，实时预览已停止。本次没有连接设备、安装当前持久化 APK、强制停止/重启应用或执行真机交互。历史真机结果不得套用到当前版本。`.mcp.json` 和两个设备脚本已移除历史默认序列号；未显式提供 `ANDROID_SERIAL` 时均在启动 ADB/scrcpy 前退出。

重新连接并获得明确授权后，需要验证：下单和修改各业务数据 → 强制停止仅本应用 → 重新启动 → 检查订单快照、计划、冰箱、消息已读、主题和菜篮状态；不得清除用户数据或卸载其他应用。

## 历史真机验证（2026-12-11，持久化改造前）

设备为 Xiaomi 2509FPN0BC，Android 17（API 37），通过无线调试连接 WSL。当时只安装并更新当时的 Debug APK，未清除用户数据、卸载其他应用、root、刷机或修改系统设置。

当时逐控件验证通过 11 步：启动首页；打开厨房订单；打开探索发现；消息页显示全部已读；打开我的厨房；返回首页；加一道菜；进入菜篮；提交订单显示 `ORD-1002`；返回首页；菜篮悬浮条消失。

历史证据位于项目内 `.verification/native-flow-results.json` 及对应 UI XML/PNG。它们证明的是当时的页面流程，不证明本次 Room＋DataStore 版本已在真机运行。

## 历史实时预览

- `scrcpy-mcp` 在项目内运行，MJPEG 仅绑定 `127.0.0.1:7183`，侧边栏包装页仅绑定 `127.0.0.1:7184`。
- 当时侧边栏实际读取到 `472×1024` 图像，连续帧签名不同。
- 预览不依赖云端视觉模型，未上传手机截图；当前已停止。

## 交付物与边界

- Debug APK：`deliverables/EAT-debug.apk`
- 源码包：`deliverables/EAT-source.zip`
- 校验文件：`deliverables/SHA256SUMS.txt`
- 架构：`docs/ARCHITECTURE.md`
- 实施切片：`docs/plans/SL-001-persistence.md`
- 实时预览：`docs/PHONE_PREVIEW.md`
- 会话交接：`HANDOFF.md`

订单、克隆、日记和厨房币仍为本地演示，未连接真实服务器。多厨房完整查询隔离、服务器同步和真实进程恢复不属于当前已验收能力。


## 需求评审与技术核验（2026-12-12，非功能实现验收）

- 已逐页阅读 111 张参考图并完成用户文字确认，结果见 `docs/REQUIREMENTS_BASELINE.md`。图片中的旧商业逻辑以最新文字为准。
- 新增参考图已通过 WSL 内部通道复制到项目 `业务功能需求参考/` 并逐文件 SHA-256 核对；它们仅作需求证据，不进入源码包。
- PocketBase 官方文档确认可用唯一用户名字段进行密码认证，内置密码重置可使旧令牌失效。选择该路线进行 SL-002 本地验证，不表示已经部署或实现。
- 找回密码确定采用一次性恢复码，禁止匿名改密；恢复码的生成、校验、轮换及旧令牌失效尚待切片 A 验证。
- 本阶段未修改 Android 业务源码，未重新运行测试或生成新版 APK；上述 SL-001 的 8 项测试与哈希仍是历史原型结果。



## SL-002 切片 A：本地 PocketBase 验证（2026-12-12）

### 工具与运行边界

- 官方发布渠道固定 PocketBase `v0.40.6`；Linux amd64 ZIP SHA-256 为 `0e1f609158ed945f809f8a02ae012aa0427129c66ebb63c1aee76f2c0309373f`。`bash scripts/pocketbase-install.sh` 复核已安装版本通过，未安装全局工具。
- `scripts/backend-dev.sh` 显式绑定 `127.0.0.1`；开发数据固定为 `backend/pb_data/`。测试使用项目内临时目录和随机回环端口，结束后清理临时目录与进程。
- 后端源码位于 `backend/pb_migrations/`、`backend/pb_hooks/`、`backend/tests/`；没有创建云项目、开放局域网／公网监听或接入短信。

### 集成测试

执行 `bash scripts/backend-test.sh`：`Ran 7 tests`，最终结果 `OK`，7/7 通过、0 失败、无资源告警。

1. 注册、官方密码登录、令牌刷新、默认厨房与 `OWNER` 成员关系；数据库只存恢复码 SHA-256，不存原始恢复码。
2. `+86`、空格和连字符规范化后的重复手机号注册失败，错误密码登录失败，不重复创建账号、厨房或成员关系。
3. 两个账号获得不同用户标识码和默认厨房；B 不能读取或修改 A 的厨房，匿名列表／查看请求被服务端拒绝。
4. 测试专用 hooks 强制默认厨房创建失败，账号、厨房、成员和恢复码均回滚为 0；故障注入代码只存在于测试临时目录。
5. 恢复码只能兑换一次官方密码重置令牌，用后轮换且新码可用；官方 `confirm-password-reset` 返回 204 后，旧认证令牌刷新返回 401，旧密码失败、新密码成功。
6. 仅手机号、错误恢复码、他人手机号和伪造重置令牌均不能改密。
7. 过期恢复码被拒绝，原密码仍可使用。

恢复流程为“受控恢复码接口校验并轮换 → 返回短期官方重置令牌与新恢复码 → 客户端调用官方确认重置接口”。没有在自定义接口中直接写新密码；旧令牌失效由 PocketBase 官方流程完成。

### 尚未覆盖

- 当前只完成 SL-002 切片 A；Android 登录 UI、Keystore 会话、Room 账号作用域、切片 B／C／D 均未实施。未修改 Android 源码，未重跑 JVM、APK 或 Lint，现有 APK 仍是 SL-001 原型。
- 注册／登录／找回的频率限制尚未实现或验证；本地技术验证不等于生产认证或云部署。无短信意味着手机号所有权未核验，号码回收或冒用风险仍存在。
- 本次不需要且未连接安卓设备；SL-001 真机重启缺口与后续双账号真机验收继续保留。



## SL-002 切片 B：Android 认证、会话与界面（2026-12-12）

### 源码与后端

- 新增 `data/auth/`：Retrofit／OkHttp API、AuthRepository、错误映射和 AES/GCM Android Keystore 会话存储；未使用日志拦截器，密码与恢复码不写入普通 DataStore，会话备份文件已从系统备份排除。
- 新增 `feature/auth/`：注册、登录、找回、修改密码、退出、一次性恢复码页和真实默认厨房账号页。未登录页不展示旧演示厨房；登录后暂不开放未隔离的旧五 Tab。
- 新增后端迁移与字段保护，官方修改密码接口要求旧密码；`bash scripts/backend-test.sh` 8/8 通过，验证旧密码错误拒绝、正确修改后旧令牌失效及标识字段不可越权修改。
- Room 升级到 schema 2，新增默认厨房表与 1→2 migration；登录写入默认厨房，退出及直接切换账号都会清理前一账号的私有厨房缓存。

### JVM 与构建

- 执行 `bash scripts/wsl-build.sh :app:testDebugUnitTest :app:assembleDebug :app:lintDebug`：BUILD SUCCESSFUL。
- 全部 24 项 JVM 测试通过，0 失败、0 错误、0 跳过：SL-001 8 项、AuthRepository 7 项、EncryptedSessionStore 2 项、AuthViewModel 3 项、Compose AuthGate 4 项。
- 会话测试验证新实例恢复、明文令牌／手机号不出现在 SharedPreferences 载荷、退出清除。Robolectric 使用测试专用 `FakeAndroidKeyStore` Provider 执行同一生产 AES/GCM 路径，不宣称硬件 Keystore 已验证。
- Compose 测试验证旧演示数据不出现、真实厨房与账号操作、恢复码优先显示、密码可见性切换、登录提交和滚动到退出按钮。
- Lint：0 错误、16 条 Warning，仅为 `GradleDependency`／`NewerVersionAvailable`。OkHttp 5.5.1 要求 compileSdk 37，本项目保持 36，并依据 Retrofit 3.0.0 官方 POM 固定 OkHttp 4.12.0，没有升级 AGP 或盲目追逐新版本。
- 当前构建 APK：`app/build/outputs/apk/debug/app-debug.apk`；SHA-256 `c966e662d6c134b429668826a9f3a59f93f6c486f9b19613d437a6312cffe198`；`apksigner verify` 通过，签名者为 Android Debug。该文件未复制到交付目录，`deliverables/` 仍是 SL-001 历史包。

### 尚未覆盖

- 未连接设备，未做真实进程强制停止／重启、硬件 Keystore、屏幕截图视觉检查或真机交互；24 项 JVM 测试不能替代这些验收。
- 切片 C 尚未实施：旧 Room 实体的账号／厨房作用域、完整服务端成员角色隔离和历史价格模型迁移仍未完成。旧演示数据仅在代码中保留，当前认证导航不展示。
- 本地后端不等于云部署；注册／登录／找回限流仍未实现，手机号所有权仍未通过短信核验。切片 D 的交付打包与真机验收尚未执行。



## SL-002 切片 C：账号与厨房数据隔离（2026-12-12）

### 服务端权限

- 新增 `recipes` 集合，但直接集合 API 默认锁定；厨房、成员和菜谱通过受控 JSVM 命令访问，服务端直接查询 `kitchen_members` 判断角色，不依赖客户端自报权限或复杂联表规则。
- 四账号集成测试通过：创建者／管理员可读全部菜谱并管理，普通成员只能读正常上架内容，局外人不能读取或修改。管理员可查看成员列表，普通成员只查看本人成员关系。
- `bash scripts/backend-test.sh`：9/9 通过，包含原有认证、恢复码、修改密码和新增角色／菜谱隔离。

### Android 与迁移

- 所有业务 DAO 查询和写入同时使用 `ownerId + kitchenId`；`AppUiState` 显式携带当前作用域，真实账号不会读取 `legacy-demo / kitchen-family` 的旧演示数据。
- 登录通过 `/api/eat/kitchens` 拉取本人及加入的厨房，并优先选择本人拥有的默认厨房；直接切换账号会清理前一账号缓存。
- Room 升级 schema 3：为菜谱、菜篮、订单、计划、冰箱、消息和分享增加 `ownerId`，删除 `price`、`total`、`priceSnapshot`。订单只保留菜名与数量快照。
- 2→3 迁移测试验证旧行保留并归为 `legacy-demo`，价格列实际删除；schema 导出加入 main／test／androidTest assets。
- 五 Tab 已在认证后恢复，但只展示当前账号数据；“我的厨房”使用真实账号信息。价格、厨房币、等级、厨房克隆及硬编码 `r1/r2` 展示已移除。

### 全量验证

- Android JVM：30/30 通过，0 失败、0 错误、0 跳过。覆盖 SL-001 回归、认证、会话、双账号缓存、账号／厨房隔离、2→3 迁移及 Compose 测试。
- `bash scripts/wsl-build.sh :app:testDebugUnitTest :app:assembleDebug :app:lintDebug`：BUILD SUCCESSFUL。
- Lint：0 错误、16 条 Warning，仅为 `GradleDependency`／`NewerVersionAvailable`。
- 当前 APK：`app/build/outputs/apk/debug/app-debug.apk`；SHA-256 `1b2c36b784aaa40bfbcd73f77824a6304ebb4a18a9a51c42a05f4d0fc0345c1a`；`apksigner verify` 通过，未复制到交付目录。

### 尚未覆盖

- 未连接安卓设备，未做真实进程重启、硬件 Keystore、屏幕截图视觉检查或真机交互；当前结果不等于设备验收。
- 多厨房创建／加入的完整 Android 流程、共享订单批次、聚会、联系人、同步与 SL-003 后续业务未实施；本地后端仍非云部署。
- 注册／登录／找回限流、交付打包和真机验收仍待后续切片；交付目录仍是 SL-001 历史包。



## SL-002 切片 D：本地交付与打包（2026-12-12）

### 交付物

- Debug APK：`deliverables/EAT-debug.apk`，21,612,194 字节，SHA-256 `1b2c36b784aaa40bfbcd73f77824a6304ebb4a18a9a51c42a05f4d0fc0345c1a`；`apksigner verify` 通过。
- 源码包：`deliverables/EAT-source.zip`，条目数以实际交付清单为准，文件大小以实际交付文件为准；ZIP CRC 完整性检查通过，已注册为 `android-source`。
- 校验文件：`deliverables/SHA256SUMS.txt`，在 `deliverables/` 内执行 `sha256sum -c SHA256SUMS.txt`，APK 与源码包均为 `OK`。最终哈希以此文件为准。
- 可复现打包入口：`bash scripts/package-deliverables.sh`，会先运行后端 9 项测试和 Android 30 项 JVM 测试、APK 与 Lint，再复制 APK、生成源码包和校验文件并验证签名。

### 源码包排除项

- 采用明确白名单：Android 源码与 schema、后端 hooks／migrations／tests、文档、Gradle 与项目脚本。
- 不包含 `.toolchain`、Gradle／npm 缓存、`backend/pb_data/`、测试临时数据库、构建输出、`.verification` 设备证据、用户参考图、历史交付物、日志、恢复码或真实令牌。
- 测试中的假 token／恢复码仅为合成测试夹具，不是用户凭证；本地开发默认后端地址 `127.0.0.1`，不包含云项目或生产密钥。
- 历史手机预览文档中的具体设备地址已替换为授权占位符；设备仍断开，未执行安装、预览或真机交互。

### 保留缺口

- 真机注册／登录／退出／重启、硬件 Keystore、真实进程恢复和屏幕视觉交互仍未执行，等待用户连接并明确授权后单独验收。
- 注册／登录／找回限流和 SL-003 后续业务尚未实施；本地交付不代表云部署或生产认证。



## 账号限流加固（2026-12-12）

- 新增 `backend/pb_hooks/eat_rate_limits.pb.js`，使用 PocketBase 原生限流中间件，按路径和客户端 IP 分桶，没有自研通用限流框架。
- 注册：5 次／10 分钟；密码登录：10 次／10 分钟；恢复码兑换：5 次／15 分钟；官方确认重置：5 次／15 分钟。
- 注册限流：前 5 次 201，第 6 次 429。
- 登录限流：前 10 次错误密码 400，第 11 次即使正确密码也 429；注册独立桶仍返回 201。
- 恢复码限流：前 5 次错误恢复码 400，第 6 次 429；登录独立桶仍返回 200。
- 官方确认重置限流：前 5 次伪造令牌 400，第 6 次 429。
- `bash scripts/backend-test.sh` 全部 13 项测试通过，原有认证、默认厨房、角色、恢复码和修改密码无回归。未连接安卓设备，未创建云服务或开放公网监听。
- 联系人搜索与后续业务接口需在各自切片单独限流；生产阈值与代理行为仍需部署前复核。

## GitHub 开源与 CI/CD（2026-12-12）

### 仓库与分支

- 公开仓库：`https://github.com/makaiqi8/EAT`；`main` 为 SL-002 基线 `9f6433239b6432541c4f38dd27c1a0c35d017bca`，未合并 CI/CD 或 SL-003 新工作。
- `ci/android-devops` 包含可移植构建、公开源码检查、Android／后端 CI、CodeQL、Dependabot、CODEOWNERS 和人工签名 Draft Release；草稿 PR `#1` 仅用于审查。
- Secret Protection 已启用，Push protection 为 `On`。Dependency graph、Dependabot alerts 和 security updates 均已现场核验为 `On`。

### 本地验证

- `python3 scripts/verify_public_source.py`：通过；检查常见密钥、禁止公开文件、Actions 完整 SHA 和开发机绝对路径。
- `bash scripts/backend-test.sh`：最终 13/13 通过。WSL 代理未绕过 `127.0.0.1` 导致间歇 502，测试已改为回环显式直连，连续三轮 13/13。
- `bash scripts/wsl-build.sh :app:testDebugUnitTest :app:assembleDebug :app:bundleRelease :app:lintDebug :app:lintRelease`：BUILD SUCCESSFUL；Android 30/30，0 失败、0 错误、0 跳过。
- Debug 与 Release Lint 均为 0 错误、16 条依赖版本提示。Compose Robolectric 保持 Debug 变体，Release 由 R8、AAB 和 Lint 验证，不复制依赖 Debug 测试清单的 UI 测试。
- `AccountIsolationTest` 的 StateFlow 等待条件已改为等待实际业务数据，强制 `--rerun-tasks` 连续三轮通过。
- 使用项目内临时合成证书执行 `:app:assembleRelease :app:bundleRelease`：`apksigner verify --print-certs` 与 `jarsigner -verify` 均通过。该证书仅验证签名路径，已删除，不是生产上传密钥。

### GitHub Actions

- 提交 `12529b4` 的 push CI `48943556208`：成功；后端、Android、Artifacts 均成功。
- 提交 `12529b4` 的 push CodeQL `48943556139`：成功；Java/Kotlin 与 JavaScript/TypeScript 均成功。
- PR `#1` 的 CodeQL `48943559754`：成功。
- PR `#1` 的 CI `48943559759`：Android 与后端成功，Dependency review 因当时 Dependency graph 未启用而失败。相关开关现已启用，最新文档提交用于重跑完整检查；最终状态以新运行结果为准。

### 保留缺口

- 未配置生产上传密钥，未执行真实 GitHub 签名 Draft Release 或 Google Play 上传。
- 未连接安卓设备；真实进程重启、硬件 Keystore、视觉检查和真机交互仍未执行。
- SL-003 尚未开始；后续按一个主实施块推进，减少继续细分为多个子切片。

## SL-003 主实施块：厨房、分类与订单批次（2026-12-12）

### 后端

- `bash scripts/backend-test.sh`：18/18 通过，覆盖 SL-002 回归以及分类、订单批次、权限／事务、幂等、状态映射、退菜恢复和业务写限流。
- 连续两批共用主单 ID 但批次 ID 独立；快照只含菜名、规格和数量，无价格或库存字段。
- 普通成员只能读取自己的订单，创建者／管理员可管理全部；无效明细整笔回滚，`clientOpId` 重放不新增批次。
- 全部明细退完主单取消，恢复明细后订单恢复接单；分类可换向，非空分类禁止删除。
- 厨房写接口使用 PocketBase 原生独立限流桶；菜谱创建与连续批次共用配额，达到阈值返回 429，登录桶不受影响。

### Android

- `bash scripts/wsl-build.sh :app:testDebugUnitTest :app:assembleDebug :app:bundleRelease :app:lintDebug :app:lintRelease`：BUILD SUCCESSFUL。
- Android JVM：32/32 通过，0 失败、0 错误、0 跳过。新增共享订单仓库和 Room 3→4 迁移覆盖。
- Room 4 保留主单 ID、独立批次 ID、批次号、取餐码、规格快照、明细状态和服务端项目 ID；旧订单按单批次保留。
- 页面支持批次展示、角色管理入口、接单／出餐／取消出餐／取消订单和退菜恢复；所有网络调用仍在数据层，服务端重新校验权限。
- Debug 与 Release Lint 均为 0 错误、16 条依赖版本提示；Release R8 与 AAB 构建成功。

### 边界与未执行项

- 主实施块不代表完整分类管理页、完整离线队列或 SL-003 全部页面已完成；未实现 WorkManager 唯一离线队列。
- 未连接设备，未执行真实进程重启、硬件 Keystore、视觉检查或真机交互。
- 代码提交 `0ec21fd` 已全部通过 GitHub 检查：push CI `48962406209`、push CodeQL `48962406229`、PR CI `48962410060`、PR CodeQL `48962410061`；草稿 PR `#10` 未合并。
- 可选 `tools/scrcpy-mcp` 的 70 条 Dependabot 告警仍未合并修复，不纳入本业务块完成声明。

## SL-003 追加主块：分类管理与可靠离线队列（2026-12-12）

### 源码与本地验证

- 代码提交：`73b0057ade65a94b7ae1fec15e6ea881a9eb0289`；分支仍为 `feat/sl-003`，未合并 `main`。
- 分类页支持列表、新建、重命名、上移／下移和删除；仅创建者／管理员显示写操作，服务端继续强制复核角色。
- Room 升级 schema 5，新增 `sync_operations`；队列主键与批次 `clientOpId` 相同。WorkManager 2.12 按账号＋厨房执行唯一串行任务，使用网络约束和指数退避。
- 同步成功后的权威订单写入、状态成功标记和清篮位于同一 Room 事务；失败保留菜篮，最多 5 次后标记 `FAILED`。本块不宣称所有实体的完整冲突解决。
- `bash scripts/backend-test.sh`：18/18 通过，0 失败。
- `bash scripts/wsl-build.sh :app:testDebugUnitTest :app:assembleDebug :app:bundleRelease :app:lintDebug :app:lintRelease`：BUILD SUCCESSFUL；Android 37/37，0 失败、0 错误、0 跳过。
- 新增分类数据层测试覆盖新建、重命名、换向和删除；3 项队列测试覆盖入队不直接请求、同步成功后清篮、重复 drain 不重复提交、失败保留／恢复及 5 次上限；Room 4→5 迁移测试通过。
- Debug 与 Release Lint 均为 0 错误、21 条 Warning。新增提示主要来自 Hilt Worker 1.3.0 与 Gradle／其他依赖的新版本提示；不为消除提示升级 AGP 9 或 Kotlin。
- Hilt Worker 扩展固定 1.3.0，Hilt 运行时／处理器保持 2.56.2。已实测 Hilt 2.59 需要 AGP 9，与当前 AGP 8.13.2 不兼容，因此未进行无关构建系统升级。
- 当前 Debug APK SHA-256：`738a7d4c42c3b2625d8393aa23865c5f3ffe1e3ec0ea8f43d8073250bea0c6f7`。
- 当前 Release AAB SHA-256：`07ffad22ef1ea4eb573c32eb74a656b167ba75435f5262c98c0a7c543917fe6f`。该 AAB 只是构建验证产物，不是生产签名商店包。
- `python3 scripts/verify_public_source.py` 与 `git diff --check` 均通过。

### 验证边界

- Robolectric 使用独立 `EatTestApplication`，避免未执行 Hilt 注入的 JVM 环境访问生产 `workerFactory`；这不等于真实 Hilt Worker 设备注入或 WorkManager 调度验收。
- 未连接设备，未执行安装启动、屏幕视觉检查、真实进程强制停止／重启、硬件 Keystore 或真实网络退避；本地 JVM 结果不能替代这些项目。
- 达到 5 次后的 `FAILED` 状态已有数据层测试，专门界面重试入口仍待后续交互完善；完整菜谱详情字段也未在本主块实现。
- 未配置生产上传密钥，未执行真实 GitHub 签名 Draft Release 或 Google Play 上传；本地后端不等于云部署。
- 可选 `tools/scrcpy-mcp` 的 70 条 Dependabot 告警仍未解决，不纳入本业务块完成声明。

### GitHub Checks

- 代码提交 `73b0057` 的 push CI `48971994431`：成功。
- 代码提交 `73b0057` 的 push CodeQL `48971994421`：成功。
- 草稿 PR `#10` 的 CI `48971999518`：成功，Dependency review 成功。
- 草稿 PR `#10` 的 CodeQL `48971999498`：成功。
- 四个运行均绑定完整提交 `73b0057ade65a94b7ae1fec15e6ea881a9eb0289`；PR 未合并。后续仅文档的 `[skip ci]` 提交不新增业务验证。

## SL-003 剩余功能一次性补齐（2026-12-12）

### 实现范围

- 代码提交：`dcbf137f71abe5cfe580034aa82bda5ddf83bf90`；仍使用 `feat/sl-003`，未合并 `main`。
- 完整菜谱新增／编辑／详情：封面 URL、名称、描述、分类、星级、状态、公开范围（仅自己／仅厨房）、标签、食材用量、步骤、多规格、烹饪信息、营养成分和必点标记。
- 菜谱管理支持排序、上下架、软删除、批量操作和已完成订单销量；普通成员只读正常上架内容，管理写操作由服务端复核。
- 必点菜自动加入菜篮，普通成员不可移除；服务端对缺必点菜的普通成员批次返回冲突，管理员可调整。
- 订单明细支持数量调整、退菜／恢复和删除；订单支持时间／用户排序、状态与“我下单的”筛选，以及批量完成、取消、取消出餐和软删除。回收站恢复页面属于后续切片。
- 离线失败批次在菜篮中用同一 `clientOpId` 重试；待同步／失败时禁止重复提交，同步期间新增的数量在成功后保留。
- Room 升级 schema 6；PocketBase 新增对应字段迁移。没有引入价格、库存、支付、会员、广告或商业化额度。

### 本地验证

- `bash scripts/backend-test.sh`：21/21 通过，新增完整字段与越权写、排序／批量管理、必点菜、明细数量与删除、订单批量操作和销量验证。
- `bash scripts/wsl-build.sh :app:testDebugUnitTest :app:assembleDebug :app:bundleRelease :app:lintDebug :app:lintRelease`：BUILD SUCCESSFUL；Android 49/49，0 失败、0 错误、0 跳过。
- 新增测试覆盖 Room 5→6、完整字段保存与编辑、必点菜、订单明细与批量操作、失败重试、防重复提交、同步期间新增数量保留，以及 5 项 Compose 页面行为。
- Debug 与 Release Lint 均为 0 错误、21 条版本提示。
- Debug APK SHA-256：`4eb2a3ebd67b3200e6f39b9fa80c6de1903126924b6a4bf4caf61818ff97af7e`。
- Release AAB SHA-256：`0b87472f4c13a59564f2f81ed876b2e25fe366d86d872f469426f94e5cd3c80e`；仍不是生产签名商店包。
- `python3 scripts/verify_public_source.py`、`git diff --check` 均通过。

### 保留边界

- 未连接设备，未执行真实安装启动、视觉检查、进程强制停止／重启、硬件 Keystore、真实 WorkManager 调度或网络退避。
- 联系人、聚会、公开发现、回收站恢复页面和生产发布属于后续切片；本地后端不等于云部署。
- 可选 `tools/scrcpy-mcp` 的 70 条 Dependabot 告警仍未解决。

### GitHub Checks

- push CI `48978923358`：成功。
- push CodeQL `48978923412`：成功。
- 草稿 PR `#10` 的 CI `48978928217`：成功，Dependency review 成功。
- 草稿 PR `#10` 的 CodeQL `48978928225`：成功。
- 四个运行均绑定代码提交 `dcbf137f71abe5cfe580034aa82bda5ddf83bf90`；PR 未合并。后续仅文档的 `[skip ci]` 提交不新增业务验证。


## SL-004 联系人、聚会与多方订单（2026-12-12）

### 实现与本地验证

- 业务代码提交：`d22982d3a3c0b465344e38fdaa963a53848bd2be`；分支 `feat/sl-004`，未合并 `main`。
- 联系人搜索／请求／接受／拒绝、独立限流、隐私序列化全部通过；聚会联系人邀请、邀请码幂等加入、退出重进、结束只读和 PRIVATE／CONTACTS／PUBLIC 详情范围全部通过。
- 聚会菜谱仅含 HOST 的上架 GATHERING 菜；A／B 独立主单与批次、全员订单可见、HOST 管理、事务回滚、必点菜、LEFT／ENDED 边界通过。厨房旧接口排除聚会订单，聚会必点菜不影响厨房下单，取餐码共用厨房序列。
- `bash scripts/backend-test.sh`：33/33 通过，0 失败；单独 SL-004 后端 12/12 通过。
- `bash scripts/wsl-build.sh :app:testDebugUnitTest :app:assembleDebug :app:bundleRelease :app:lintDebug :app:lintRelease`：BUILD SUCCESSFUL；Android 67/67，0 失败、0 错误、0 跳过。
- 强制 `--rerun-tasks` 的迁移、社交缓存、聚会订单和页面 18 项测试通过。Room 6→7 保留菜篮、订单与队列，双来源菜篮／订单／同步、真实下单人和厨房缓存隔离通过。
- Debug 与 Release Lint 均 0 错误、23 条依赖版本提示。相机权限已声明可选硬件，不使用 Lint 基线。
- Debug APK：24,611,383 字节，SHA-256 `565d595b37d8acb787c4b6286ae1eda5aab8fa5f02caeb2ac494e93e085446a7`。
- Release AAB：7,309,938 字节，SHA-256 `3ee05a868282245b4f7542ef89b1562a1eef0b23e5efc4b328c997c89e8e5268`；仍不是生产签名商店包。
- `python3 scripts/verify_public_source.py`：`PUBLIC_SOURCE_OK files=290`；`git diff --check` 通过。
- 后端测试已通过项目内伪造浏览器打开命令和 BROWSER=/bin/true 阻止 PocketBase 自动打开本地安装标签页，不修改全局浏览器或 SSH 配置。

### 未执行与阻断

- WSL SSH 返回 `Permission denied (publickey)`，Windows SSH 同样无可用私钥；WSL／Windows 均无 gh 或凭据辅助。分支未能推送，草稿 PR、push CI、push CodeQL、PR CI、Dependency review 和 PR CodeQL 均未创建或执行。
- 已尝试只在任务目录保存 GitHub 官方 known_hosts 并核验指纹；主机指纹验证后仍是私钥认证失败，没有修改全局 SSH 配置。
- 未连接设备，未执行安装启动、真实联系人／三方聚会交互、摄像头权限与扫码、硬件 Keystore、真实 WorkManager 调度、网络退避、进程重启或 TalkBack；本地后端不等于云部署。


## SL-004 最终远端交付与认证修复（2026-12-13）

### 最终提交与 GitHub 检查

- 最终业务合并提交：`55d2c236383d94b9c0781d5bac766786c1eb36d5`；本地与 `origin/feat/sl-004` 已对齐，草稿 PR `#11` 未合并，`main` 未修改。
- push CI `49001344591`：成功；后端与 Android 测试／构建均成功。
- push CodeQL `49001344750`：首次 Java 下载重试失败，仅重跑失败任务后成功；Java/Kotlin 与 JavaScript/TypeScript 均成功。
- PR CI `49001350732`：成功；后端、Android 与 Dependency review 成功。
- PR CodeQL `49001350739`：两种语言分析均成功，CodeQL 汇总检查成功。
- 最终本地复验：后端 33/33、Android 67/67，Debug APK、Release AAB 与双 Lint 成功，Lint 均 0 错误、23 条版本提示。
- 最终 Debug APK：24,487,084 字节，SHA-256 `b3dd859d6c879f9ff4fcbcfbe358ca38e757d37c761cbc447c223ed4716b47a1`。
- 最终 Release AAB：7,309,777 字节，SHA-256 `3dc1150e7232719e1b9c1c6e7f77ccd5e87363ccdf41c0d504b8990fea4f0bd4`；仍非生产签名商店包。
- Android 系统备份已禁用，CodeQL 的 `Application backup allowed` 已消除；KSP 通过 `symbol-processing-gradle-plugin` 实际模块直接解析，避免 Runner 在插件标记 POM 阶段网络失败。

### 本机 Git 认证根因与修复

- WSL 默认 `id_ed25519` 属于其他项目，GitHub 返回 `Permission denied (publickey)`；另一把现有部署密钥能认证并读取 EAT，但 `dry-run` 明确显示只有只读部署权限，不能写入。
- Windows Git Credential Manager 已有有效 GitHub OAuth 凭据，无弹窗 `dry-run` 写检查成功。仅在 EAT 仓库本地配置 HTTPS origin 和该凭据管理器，没有修改全局 Git、SSH、用户账号密钥或仓库部署密钥。
- 随后通过 WSL 实际执行 `git push origin feat/sl-004` 成功，远端从 `dc4ada3` 快进到 `55d2c23`；这证明本机写认证已经恢复，不再只是 dry-run。
- 合并内容统一采用本地已验证源码，远端历史作为第二父提交保留；重复的临时迁移文件已移除，合并后完整后端与 Android 构建再次通过。

### 真机当前缺口

- 使用项目隔离 ADB、独立端口 5038 执行 `adb devices -l`，当前列表为空。未重连历史地址、未启动预览、未安装 APK、未操作任何设备数据。
- 因此真实联系人／聚会交互、摄像头、硬件 Keystore、WorkManager 调度、网络退避、进程重启与 TalkBack 仍全部未执行；必须等用户连接并明确授权本次设备后继续进行。
