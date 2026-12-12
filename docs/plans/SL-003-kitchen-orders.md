# SL-003 厨房、菜谱、分类与核心订单批次实施计划

状态：SL-003 计划内功能已完成本地验证；真机验收仍待设备连接与明确授权

> **For agentic workers:** 使用当前会话内联执行，不再拆成多个子切片；先写权限／事务测试，再做一次主实施和整体验证。

**目标：** 在一个主实施块内打通“厨房菜谱与分类 → 独立下单菜篮 → 主单与多次加菜批次 → 服务端角色权限／事务 → Android Flow 页面”的核心链路，不把本地演示订单称为共享订单或生产同步。

**架构：** PocketBase 是共享菜谱、分类、主单、批次和明细的权威来源；Room 保存 Android 离线快照和每人独立菜篮。订单主单与批次分开，明细保存菜名／规格／数量快照及 ACTIVE/CANCELLED 状态。普通成员只读自己的订单，创建者／管理员管理全部订单；聚会不在本切片实现。

**技术：** PocketBase JSVM、Room 3→4／4→5 migration、Retrofit/kotlinx.serialization、WorkManager 2.12＋Hilt Worker、Compose、Python unittest、Robolectric/MockWebServer。

## 全局约束

- 不做价格、金额、支付、库存、商业化额度、厨房克隆、聚会、联系人、云部署或全实体完整冲突解决。
- 写接口使用 PocketBase 原生限流前缀独立桶；直接集合 API 默认锁定，所有写操作走受控 JSVM 命令。
- 提交批次必须事务化并支持 `clientOpId` 幂等；失败不得留下主单、批次或明细。
- Android 页面不直接请求网络；AppRepository 在数据层调用 API，页面观察 Flow。
- 不继续拆 A～D 子切片；联系人、聚会、公开发现、回收站页面和生产发布仍按后续切片处理。

## 主实施块

**后端文件：**
- 新建 `backend/pb_migrations/1765591200_slice_c_orders.pb.js`：categories、orders、order_batches、order_items，recipes 增加 category。
- 新建 `backend/pb_hooks/eat_order_utils.js`：角色、订单序列化、快照与批次辅助。
- 新建 `backend/pb_hooks/eat_order_routes.pb.js`：菜谱／分类／订单读取、批次提交、状态、退菜。
- 修改 `backend/pb_hooks/eat_rate_limits.pb.js`：厨房、订单和明细写接口原生独立限流。
- 新建 `backend/tests/test_slice_c_orders.py`：权限、事务、幂等、批次、状态、退菜、分类和限流测试。
- 修改 `backend/tests/test_slice_a.py` 与 `scripts/backend-test.sh`：共用测试服务器并发现 `test_slice_*.py`。

**Android 文件：**
- 新建 `data/orders/KitchenApi.kt`：Retrofit DTO 与 API。
- 修改 `AppRepository.kt`、`AppRepositoryWrites.kt`、`Models.kt`、`AppViewModel.kt`：远端菜谱／订单提交、刷新、状态和退菜。
- 修改 `CommerceEntities.kt`、`OrderDao.kt`、`Mappers.kt`、`Migrations.kt`、`EatDatabase.kt`、`PersistenceModule.kt`：Room 3→4，主单 ID、批次 ID、快照与明细状态。
- 修改 `OrdersScreen.kt`、`CartScreen.kt`：批次展示、管理操作和错误反馈；管理入口只读 `canManageKitchen`，服务端仍强制校验。

**先写失败测试：**
- 后端：成员连续两批生成同一主单不同批次；创建者／管理员看全部，成员只看自己；局外人与越权写拒绝；无效明细整笔回滚；`clientOpId` 重放不新增；全部退完取消主单，恢复明细恢复订单；分类非空删除拒绝；业务写第 31 次返回 429。
- Android：MockWebServer／Fake API 验证批次提交后保存快照并清空菜篮、刷新不重复、角色管理标志、状态与退菜映射、3→4 数据保留。

**实现后整体验证：**
```bash
python3 scripts/verify_public_source.py
bash scripts/backend-test.sh
bash scripts/wsl-build.sh :app:testDebugUnitTest :app:assembleDebug :app:bundleRelease :app:lintDebug :app:lintRelease
python3 scripts/handoff.py --check --root /home/makaiqi/projects/EAT
```

只报告实际结果；未执行真机、硬件 Keystore、真实 WorkManager 进程恢复或 Play 上传时保留缺口。

## 追加主块：分类管理与可靠离线队列（已完成本地验证）

- 分类页支持列表、新建、重命名、上移／下移和删除；仅创建者／管理员可写，服务端复核权限。
- Room 先记录 `SyncOperation`，再按账号＋厨房创建唯一 WorkManager 任务；网络约束、指数退避、失败次数上限和服务端幂等共同避免重复订单。
- 同步成功才清空菜篮并写入权威订单；离线时不得显示为已同步完成。
- 使用 WorkManager 2.12.0、`@HiltWorker`、`HiltWorkerFactory` 和 `Configuration.Provider`，移除默认初始化器。
- 新增 Room 4→5 `sync_operations` 表与测试，保留既有订单和分类数据。

实际验收：后端 18/18、Android 37/37 通过，Debug APK、Release AAB 与 Debug／Release Lint 成功，Lint 均为 0 错误、21 条依赖版本提示。分类测试覆盖新建、重命名、换向和删除；队列测试覆盖先入队、成功后清篮、重复 drain 幂等、失败保留／恢复及 5 次上限，Room 4→5 测试通过。代码提交为 `73b0057`；真机、真实进程重启、完整菜谱详情字段和生产发布仍不在本次完成声明内。

远端验收：push CI `48971994431`、push CodeQL `48971994421`、PR CI `48971999518`、PR CodeQL `48971999498` 均成功；草稿 PR `#10` 未合并。

## 剩余功能一次性补齐（已完成本地验证）

- 菜谱新增／编辑／详情覆盖封面 URL、名称、描述、分类、推荐星级、状态、公开范围（仅自己／仅厨房）、标签、食材用量、步骤、多规格、烹饪信息、营养成分和必点标记；支持排序、上下架、删除、批量操作和已完成订单销量。
- 必点菜自动加入菜篮，普通成员不可移除，服务端提交时复核；创建者／管理员可调整。
- 订单明细支持数量增减、退菜／恢复和删除；订单支持按时间／用户排列、状态与“我下单的”筛选，以及批量完成、取消、取消出餐和软删除。
- `FAILED` 批次可在菜篮用同一 `clientOpId` 重试；待同步或失败时禁止重复提交，同步期间新增加的数量在成功后保留。
- Room 5→6 增加完整菜谱字段、食材用量和订单软删除字段，schema 与迁移测试已保存。PocketBase 同步迁移字段，所有写操作继续复核角色、归属和事务边界。

实际验收：后端 21/21、Android 49/49 通过；Debug APK、Release AAB 和 Debug／Release Lint 成功，均 0 错误、21 条版本提示。代码提交为 `dcbf137`。真机、真实进程恢复、硬件 Keystore 和生产发布不在本地完成声明内。

远端验收：push CI `48978923358`、push CodeQL `48978923412`、PR CI `48978928217`、PR CodeQL `48978928225` 均成功；草稿 PR `#10` 未合并。
