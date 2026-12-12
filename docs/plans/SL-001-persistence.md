# SL-001：Room＋DataStore 持久化实施计划

日期：2026-12-11  
状态：本地切片完成；真机重启验收待补  
项目：`/home/makaiqi/projects/EAT`

> 历史切片：本文记录 SL-001 的本地持久化实现。后续以 `docs/REQUIREMENTS_BASELINE.md` 为准，价格、库存和金额不得迁入新模型；新增账号、厨房和聚会作用域前不得直接套用旧权限。

## 目标与验收

将当前内存仓库迁移为 Room 单一事实源，并用 Preferences DataStore 保存轻量偏好。保持五个 Tab 和现有页面协议基本不变。

最终验收：强制停止并重新创建仓库后，菜篮、订单、计划、冰箱、消息已读和主题均保留；全新数据库才注入示例数据。JVM、构建、Lint 通过；真机验收在设备重新连接后执行。

## 核查依据

- Android 官方 Room 指南：Entity、DAO、Database、编译期 SQL 校验、单例数据库。
- Android 官方 Offline-first：本地数据源是高层唯一读取来源；读取用 Flow，写入用 suspend/main-safe API。
- Android 官方 DataStore：小型键值数据用 Preferences；DataStore 操作留在数据层，单例、不可变类型。
- Now in Android：Repository、Room/Preferences、Flow、UseCase 按需、按规模渐进模块化。
- HANDOFF 没有 Android 官方统一格式；本项目采用 session-handoff 四段契约与 `scripts/handoff.py --check`。
- Robolectric 4.17 的 SDK 36/37 需要 Java 21；本阶段 JVM 测试固定 `@Config(sdk = [35])`，不冒充 Android 17 真机验证。

参考：
- https://developer.android.com/training/data-storage/room
- https://developer.android.com/topic/libraries/architecture/datastore
- https://developer.android.com/topic/architecture/data-layer/offline-first
- https://github.com/android/nowinandroid/blob/main/docs/ArchitectureLearningJourney.md
- https://docs.github.com/copilot/customizing-copilot/adding-repository-custom-instructions-for-github-copilot

## 切片 A：依赖与单例基础

- [x] 添加 Room 2.8.x、Room KSP、Room Testing、Preferences DataStore、Robolectric。
- [x] 创建 `EatDatabase`、Hilt 单例和 `Context.userPreferencesDataStore`。
- [x] 开启 schema 导出，保留迁移证据。
- [x] 验收：`:app:compileDebugKotlin` 成功，现有 UI 协议保持不变；此项不替代真机回归。

## 切片 B：实体、DAO 与一次性种子

- [x] 建立 Recipe/Ingredient/Step、Cart、Order/OrderItem、MealPlan、Fridge、Message、Post 实体和关系。
- [x] 用 `@Transaction` 读取菜谱详情和订单快照，用 Flow 观察变更。
- [x] 创建实体↔领域模型 mapper，订单保存提交时名称与价格快照。
- [x] 仅在 `initial_v1` 标记不存在时于事务内注入整套示例并写入标记；不得覆盖或重复用户数据。
- [x] 验收：DAO 编译期 SQL 校验通过，种子只执行一次（`:app:compileDebugKotlin` 通过）。

## 切片 C：仓库读取与全部写入迁移

- [x] `AppRepository` 组合 DAO Flow 与 DataStore Flow，ViewModel 使用 `stateIn`。
- [x] 菜篮、下单、再次点菜、计划、冰箱、消息已读、添加菜谱全部落库。
- [x] 下单在一个 Room 事务中写订单、订单项、通知并清空菜篮；空菜篮返回 false。
- [x] 主题和当前厨房写 DataStore；搜索、分类、选中日期和 Snackbar 保持界面态。
- [x] 增加明确的初始化/加载状态，避免把空数据误显示为错误空态。
- [x] 验收：`AppRepositoryTest` 8 项全部通过，0 失败、0 错误、0 跳过；主流程编译与 APK 构建通过。

## 切片 D：重启验证、交付与治理

- [x] 用每项独立的 Robolectric 内存数据库，验证两个仓库实例间数据保留、订单快照和种子幂等；不等同于真实进程重启。
- [x] 跑通 `:app:testDebugUnitTest :app:assembleDebug :app:lintDebug`；8 项测试通过，Lint 0 错误、14 条依赖升级提示。
- [x] 更新 `docs/VALIDATION.md`、当前 APK、源码包和 SHA256。
- [x] 写 `AGENTS.md`、`HANDOFF_BOOTSTRAP.md`、`HANDOFF_INVARIANTS.md` 与 `HANDOFF.md`。
- [x] 执行 `python3 scripts/handoff.py --check --root /home/makaiqi/projects/EAT`，结果 ALL PASS；非 Git 时效未核验已保留。
- [ ] 真机重连后补做强制停止/重启和主流程验收，未执行前保留验证缺口。

## 明确不做

- 不在本切片接服务器、WorkManager、Proto schema、Room 3 新包或多 Gradle 模块。
- 不为了测试修改手机系统设置，不伪造已执行的真机结果。
- 不把 `HANDOFF.md` 当任务清单堆历史；只保留结果、下一步、缺口和任务补读。
