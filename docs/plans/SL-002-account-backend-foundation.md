# SL-002：账号、默认厨房与后端数据隔离底座

日期：2026-12-12  
状态：切片 A～D 本地实现与交付已完成；真机验收待设备连接与明确授权  
项目：`/home/makaiqi/projects/EAT`  
需求基线：`docs/REQUIREMENTS_BASELINE.md`

## 目标

用最小垂直切片打通“注册／登录 → 创建默认厨房 → 两个账号数据隔离 → 修改／找回密码 → 退出登录”，为后续菜谱、订单、联系人和聚会提供可信账号边界。

本切片不追求页面数量，优先证明账号体系和后端规则正确。

## 已确认的技术路线

- Android：Kotlin、Compose、Hilt、Retrofit／OkHttp、kotlinx.serialization、Room、Preferences DataStore。
- 后端：PocketBase，复用认证、SQLite WAL、实时能力、文件存储和 JSVM 扩展，不自建通用后端框架。
- 使用唯一用户名字段承载规范化手机号，密码登录，不启用短信验证码。
- 找回密码采用一次性恢复码，校验后调用官方密码重置机制；重置成功必须使旧令牌失效。
- Room 是设备端离线事实源，PocketBase 是共享账号与厨房数据的权威来源。
- 本地后端仅绑定 `127.0.0.1`，二进制、数据、日志、缓存均放项目内部，禁止污染宿主机。

官方依据：

- https://pocketbase.io/docs/authentication/ — 可用唯一用户名字段进行密码认证。
- https://pocketbase.io/docs/api-records/ — 密码重置及旧令牌失效。
- https://pocketbase.io/jsvm/ — 受控服务端扩展。
- https://supabase.com/docs/guides/auth/passwords — 手机号回收风险，不忽略安全边界。

## 切片 A：后端认证与恢复码技术验证

- [x] 从官方发布渠道固定 PocketBase 版本和 SHA-256，禁止 `latest` 漂移；二进制放 `.toolchain/pocketbase/`，数据放 `backend/pb_data/`，均不得进入源码包。
- [x] 新增 `backend/pb_hooks/`、`backend/tests/` 和项目内开发启动脚本，脚本只操作本项目进程，不注册系统服务。
- [x] 配置 `users` 的唯一用户名作为手机号，另保存不可公开的手机号字段和唯一用户标识码；密码使用框架默认哈希与令牌机制。
- [x] 注册后在同一服务端事务中创建默认厨房和创建者成员关系，失败不得留下半个账号。
- [x] 实现一次性恢复码：随机生成、哈希存储、过期、单次使用、用后轮换。校验后走官方密码重置与令牌失效能力，不允许匿名直接修改密码。
- [x] 验证两个账号可独立注册登录、错误密码失败、重复手机号失败、恢复码只能使用一次、旧令牌不能继续调用。
- [x] 验收：后端集成测试覆盖上述流程，无短信、无全局安装、无公网监听。

**A 未通过不得继续做 UI。**若官方 API 不能满足恢复码后的令牌失效，停止扩展并重新评估，不能用自研明文密码或绕过验证掩盖。

实际验收：`bash scripts/backend-test.sh` 运行 7 项集成测试，7/7 通过、0 失败。覆盖注册登录、规范化手机号去重、默认厨房事务失败回滚、双账号与匿名访问隔离、恢复码哈希／过期／单次使用／轮换，以及官方确认重置后的旧令牌失效。测试仅使用 WSL 内临时 PocketBase 实例与 `127.0.0.1` 随机端口，未使用真机、短信、全局工具或云服务。

## 切片 B：Android 注册、登录与会话

- [x] 新增 `data/auth/`：登录 API、会话存储、AuthRepository、错误映射；网络调用不进入 Composable。
- [x] 新增 `feature/auth/`：注册、登录、找回密码、修改密码、退出登录及加载／错误状态。
- [x] 注册和登录使用手机号＋密码；找回密码要求一次性恢复码，修改密码要求旧密码。
- [x] 令牌使用 Android Keystore 支持的加密存储，密码不落盘；DataStore 不保存密码或恢复码。
- [x] 注册成功拉取默认厨房并写入 Room，登录恢复会话，退出时清除令牌和对应的私有缓存。
- [x] 导航增加未登录／已登录分流，登录页不展示旧演示厨房数据。

验收：两个测试账号可分别完成注册、登录、重启恢复会话和退出；错误提示不泄露密码、恢复码或令牌。

实际验收：`bash scripts/backend-test.sh` 8/8 通过；`:app:testDebugUnitTest :app:assembleDebug :app:lintDebug` 成功，Android JVM 24/24 通过、0 失败，Lint 0 错误、16 条依赖版本提示。覆盖会话重建、双账号切换缓存清理、默认厨房 Room v2、注册／登录／找回／修改密码及 Compose 交互。Keystore 使用 JVM 专用 Provider 验证生产 AES/GCM 路径，不等于硬件 Keystore 或真实进程重启；真机验收保留在切片 D。

## 切片 C：账号与厨房数据隔离

- [x] 服务端 API 规则限制私有厨房和成员关系只能由有权限的账号读取；创建者／管理员与成员权限分开。
- [x] 默认厨房创建、菜谱读取和成员查询携带账号身份，不再依赖硬编码 `kitchen-family` 或客户端自报权限。
- [x] Android Repository 以当前账号和当前厨房为作用域，Room 查询不得再跨账号或跨厨房读取。
- [x] 集成测试使用账号 A、B：A 的私有厨房和菜谱对 B 不可见，B 无法通过修改 ID 越权读取或写入。
- [x] 回归测试 SL-001 的本地持久化逻辑，记录新基线移除价格／库存字段所需的后续迁移，不在本切片伪造兼容。

验收：双账号后端隔离测试和 Android JVM 测试通过，`:app:testDebugUnitTest :app:assembleDebug :app:lintDebug` 成功。

实际验收：后端 9/9 通过，覆盖四账号创建者／管理员／成员／局外人及受控厨房、成员、菜谱命令；Android 30/30 通过，覆盖真实账号不见 `legacy-demo`、账号与厨房双作用域、默认厨房选择、2→3 数据迁移和 Compose 内容分流。Room schema 3 删除 `price`、`total`、`priceSnapshot`，旧行归 `legacy-demo` 保存。APK 构建成功，Lint 0 错误、16 条依赖提示；真机验收保留在切片 D。

## 切片 D：验证、文档与交付

- [x] 后端测试与 Android 测试分别保留命令和结果；未连接真机时明确保留设备缺口。
- [x] 更新 `docs/VALIDATION.md`、架构、APK、源码包和 SHA256；源码包排除 `backend/pb_data/`、二进制、恢复码、令牌、日志及用户参考图。
- [x] 更新 `HANDOFF.md`，说明已实现的真实能力，不把本地后端验证称为云部署或生产认证。
- [x] 执行 `python3 scripts/handoff.py --check --root /home/makaiqi/projects/EAT`，FAIL 逐项修完。
- [ ] 用户重新连接并明确授权后，补做两个账号的真实设备注册／登录／退出／重启验收。

本地交付验收：后端 9/9、Android JVM 30/30 通过，APK 构建与 Debug 签名验证成功，Lint 0 错误、16 条依赖提示。`deliverables/EAT-debug.apk`、`EAT-source.zip` 和 `SHA256SUMS.txt` 已生成并复核通过；源码包 224 个条目，ZIP CRC 与排除项检查通过，已注册为 Android 源码交付物。真机项保持未完成，不以 JVM 结果替代。

## 明确不做

- 不接短信服务、第三方 OAuth、云部署或生产证书。
- 不实现聚会、联系人、生活分享、公开菜谱、订单批次、经营分析等后续切片。
- 不开放“只输入手机号即可改密”，不把恢复码写入日志、文档、源码包或截图。
- 不清空现有数据库、不卸载应用、不伪造多账号在线结果，不将静态登录页当成账号体系完成。
- 不提前引入 Room 3、Proto、多 Gradle 模块或自研通用权限框架。

## 测试清单

| 层 | 必测行为 |
|---|---|
| PocketBase | 注册、登录、重复手机号、错误密码、默认厨房事务、恢复码单次使用、重置后旧令牌失效 |
| API 权限 | A／B 私有厨房隔离、匿名拒绝、修改 ID 不能越权、成员与管理员权限差异 |
| Android Repository | 会话保存／清除、当前账号与厨房作用域、网络错误映射 |
| Android UI | 注册／登录／找回／修改密码／退出、加载与错误状态、长中文和密码可见性切换 |
| 构建 | JVM 测试、Debug APK、Lint、源码包排除项和交接校验 |
| 真机（待授权） | 两账号注册登录、重启恢复、退出清缓存、订单／厨房数据不串号 |
