# 《马上开饭》安卓原生与共享后端架构设计

版本：0.5.1
日期：2026-12-13
状态：SL-004 联系人与聚会已完成本地及 GitHub 验证；真机、后续切片与全实体冲突解决仍待验收。

## 1. 架构目标与边界

目标是家庭成员和朋友之间的聚餐点菜、厨房协作与饮食记录，不是商业收银系统。架构必须优先保证：

- 账号、私有厨房、厨房成员和聚会数据严格隔离。
- 离线时核心内容可查看，联网后同步不制造重复订单或越权数据。
- 菜谱价格、库存、支付和商业化逻辑从模型中消失，而不是只隐藏 UI。
- Android 原生组件优先复用 Jetpack，后端优先复用成熟开源能力，不自建通用框架。
- 每一切片都可独立验证，不能用静态页面或本地假数据冒充在线业务完成。

需求唯一基线为 `docs/REQUIREMENTS_BASELINE.md`，文字规则优先于全部截图。

## 2. 技术选型

| 领域 | 选择 | 原因与边界 |
|---|---|---|
| UI | Kotlin＋Jetpack Compose＋Material 3 | 原生组件、状态驱动，承载 3D 果冻瓷片主题 |
| 导航 | Navigation 3＋显式返回栈 | 支持登录分流、五个 Tab 和独立子页面 |
| DI | Hilt＋KSP | 成熟且与 Android 生命周期集成，不使用 KAPT |
| 端内数据 | Room＋DAO Flow | 设备端离线事实源、关系约束、可观察更新 |
| 轻量偏好 | Preferences DataStore | 主题、当前厨房、布局等偏好；不存密码或恢复码 |
| 共享后端 | PocketBase＋官方 JSVM | 开源认证、SQLite WAL、实时、文件存储和扩展机制；支持唯一用户名密码登录 |
| Android 网络 | Retrofit＋OkHttp＋kotlinx.serialization | 仅在数据层使用，统一错误和认证拦截 |
| 后台同步 | WorkManager 2.12＋Hilt Worker | 按账号＋厨房串行唯一任务、网络约束、指数退避；UI 不直接调用 |
| 图片 | Coil＋WebP | 缓存和解码复用；上传经受控后端，不暴露第三方密钥 |
| 测试 | JUnit、Robolectric、后端集成测试、Compose UI Test | 分别证明客户端、服务端权限和真实交互，不相互替代 |

PocketBase 官方允许用唯一用户名字段进行密码认证，可将规范化手机号作为唯一身份。其内置密码重置流程能使旧令牌失效，适合无短信约束。账号、聚会和公开内容均通过接口层隔离，未来可替换其他后端而不改页面协议。

## 3. 总体结构与数据权威

```text
Compose UI
  → ViewModel / immutable UiState
  → Repository
      ├─ Room（设备端离线 SSOT）
      ├─ Preferences DataStore（本机轻量偏好）
      └─ Retrofit RemoteDataSource
             ↓
       PocketBase API / 受控 JSVM 命令
             ↓
       Auth＋SQLite WAL＋文件存储＋Realtime
```

规则：

1. 服务端是账号、联系人、厨房成员、聚会、公开内容和共享订单的权威来源；Room 是设备端离线事实源。
2. 不再保留一份可写内存业务状态作为第二真相。UI 观察 Repository 的 Flow，写入使用 main-safe suspend。
3. 普通读取可按权限直接访问 API；特权写操作必须通过受控命令，由服务端重新计算身份、角色、状态与数据归属。
4. UI 不直接访问 DAO、Retrofit、PocketBase 或 WorkManager。
5. 手机号、密码、恢复码、令牌不能进入日志、普通 DataStore、源码包或截图。
6. 旧 `kitchen-family` 仅属于演示种子，不得作为真实账号的默认厨房。

## 4. 工程结构

```text
:app                         Android 原生模块
  data/auth                 登录 API、会话与认证仓库
  data/local                Room 实体、DAO、Migration
  data/di                   Hilt 模块
  feature/                  各业务页面
  ui/                       主题、导航、通用组件
backend/
  pb_hooks/                 PocketBase 官方 JSVM 受控命令
  pb_migrations/            账号、厨房和恢复码集合迁移
  tests/                    后端认证、权限和事务测试
  pb_data/                  本地运行数据，禁止打包与提交
scripts/                    构建、后端开发、交接、预览脚本
docs/
  REQUIREMENTS_BASELINE.md  已确认业务规则
  plans/SL-XXX.md           最小切片
```

后端二进制放 `.toolchain/pocketbase/`，本地后端仅绑定 `127.0.0.1`。生产部署、云服务、证书和备份策略另开切片，不在开发切片隐式创建。

## 5. 账号与安全

- 注册／登录：规范化手机号＋密码，唯一用户名字段和唯一用户标识码分离；标识码用于联系人搜索。
- 不使用短信验证码是已确认的成本与小范围使用取舍，不代表手机号已验证。需保留号码被回收和冒用的风险说明，禁止宣称已核验手机号。
- 密码只由认证框架处理，Android 不保存密码，令牌使用 Keystore 支持的加密存储。
- 修改密码要求旧密码；找回密码要求一次性恢复码，恢复码哈希存储、过期、单次使用并轮换。
- 恢复码校验后调用官方密码重置与令牌失效机制，禁止匿名改密接口。切片 A 已验证两步流程：恢复码兑换短期官方重置令牌并轮换，再由官方确认重置接口改密和使旧令牌失效。
- 切片 B 使用 Android Keystore AES/GCM 加密会话，Android 系统备份已禁用；退出和直接切换账号均清除该账号私有厨房缓存。账号注销删除个人内容，共享历史与公开互动匿名化，重新注册得到新身份。
- 登录、注册、找回和联系人搜索分别限流；错误文案避免账号枚举和敏感信息泄露。

## 6. 权限模型

### 6.1 应用账号与厨房角色分离

所有账号应用层面能力相同，但每个厨房内有独立 `KitchenMember(role)`：

- `OWNER`：全部管理权限，另有设置管理员、转让、解散。
- `ADMIN`：菜谱、成员、订单、厨房设置和日常管理。
- `MEMBER`：查看上架菜谱、下单、查看自己的订单和饮食计划。

权限判断在服务端执行，不能只靠 Android 隐藏按钮。

### 6.2 聚会独立关系

`Gathering(hostId, visibility, status, startsAt, endsAt)` 与 `GatheringMember(userId, role, status)` 独立存在。

- 参与者读取创建者正常上架菜谱，只能点菜，不能添加或修改菜谱。
- 聚会成员默认可见，可调整为联系人或全平台可见。
- 创建者可结束，参与者可退出；结束后禁止新订单，历史只读。
- 加入聚会不创建厨房成员关系。

### 6.3 内容公开范围

`PRIVATE`、`SELF`、`KITCHEN`、`GATHERING`、`CONTACTS`、`PUBLIC` 按内容类型限制可选范围。

- 菜谱和生活分享主动公开后才进入全平台发现。
- 厨房日记默认仅成员，可设仅自己，主动同步后公开。
- 聚会内容默认仅参与者，不自动公开。
- 不展示 IP、手机号或其他未授权个人信息。

## 7. 核心数据模型

| 模型 | 关键边界 |
|---|---|
| User | id、规范化手机号、唯一标识码、昵称、头像、状态；不保存明文密码 |
| Kitchen | id、ownerId、公开范围、资料、布局与下单设置 |
| KitchenMember | kitchenId、userId、role、joinedAt、备注；联合唯一约束 |
| Recipe / Category / Ingredient / Step / Spec / Nutrition | kitchenId、封面 URL、状态、公开范围、排序、标签、食材用量、步骤、多规格、烹饪信息、营养成分、必点与销量；无价格、无库存 |
| Gathering / GatheringMember | hostId、可见范围、状态、参与者；与厨房成员分离 |
| OrderCart / OrderCartItem | ownerId、kitchenId 或 gatheringId、recipeId、数量；每人独立 |
| Order / OrderBatch / OrderItem | 主单 ID 与独立批次 ID、下单人、来源、状态、批次号、菜名／规格／数量快照、明细退菜状态；无金额和库存快照 |
| ShoppingBasketItem | kitchenId、食材、来源、待买／已买；采购清单，无金额 |
| FridgeItem / FridgeCategory | 类别、生产日、保质期、数量、单位、布局与排序 |
| MealPlan / DayNote | kitchenId＋date、餐次、菜谱、数量、备注 |
| Contact | 请求方、接收方、确认状态；确认后才可用于邀请 |
| Post / Diary / Comment / Like | 作者、公开范围、内容、图片、互动；不含奖励 |
| RecycleEntry | recipe 或 order、删除时间、到期时间；30 天恢复窗口 |
| SyncOperation | clientOpId、ownerId、kitchenId、批次载荷、PENDING／SUCCEEDED／FAILED、尝试次数与时间 |

所有共享实体按需包含 `ownerId/kitchenId/gatheringId/version/createdAt/updatedAt/deletedAt`。删除优先软删除与过期清理，禁止价格和库存字段以“兼容旧逻辑”为名复活。

## 8. 订单与批次规则

- 每个账号在来源厨房或聚会中有独立下单菜篮；不共享可写菜篮。
- 聚会全员可看全部订单，普通厨房成员仅看自己的订单，创建者／管理员看全部。
- 每次加菜创建独立批次，可按时间或用户排序。
- 状态为 `PENDING → ACCEPTED → COMPLETED`，另有 `CANCELLED`。
- 出餐＝完成；取消出餐＝已接单；退菜＝取消明细；取消退菜＝恢复明细；全部退完＝整单取消。
- 明细可增减数量、退菜／恢复或删除；全部明细删除后主单取消。创建者／管理员可批量完成、取消、取消出餐和软删除订单，删除不产生库存或金额变化；回收站页面属于后续切片。
- 批量管理仅创建者／管理员，桌号和结账相关功能不实现。
- 必点菜自动加入，普通成员不可移除，管理员可调整；服务端在普通成员提交时复核必点菜，不能只靠客户端隐藏按钮。

## 9. 受控服务端命令

以下命令不能只靠客户端直接改字段：

- 注册后创建默认厨房及创建者成员关系，必须同事务。
- 恢复码验证、密码重置与令牌失效。
- 创建／加入／结束聚会，处理联系人请求。
- 提交订单、加菜、修改明细、出餐／退菜、批量状态操作。
- 修改公开范围、成员角色、厨房所有权。
- 删除与恢复、账户注销、全量备份。

命令输入使用 `clientOpId`，服务端验证来源、身份、角色、当前状态和版本。错误统一区分未认证、无权限、冲突、不存在、限流、离线和服务异常。

## 10. 离线与同步策略

SL-003 已为订单批次叠加离线队列，但不宣称所有实体的完整冲突解决：

1. 提交批次先在 Room 记录 `SyncOperation`，菜篮保留并显示待同步；未获服务端确认时不伪造权威订单。
2. 唯一 WorkManager 任务按账号＋厨房串行执行，使用网络约束和 30 秒起始指数退避，UI 不直接请求 Retrofit。
3. 队列主键与批次 `clientOpId` 使用同一个 UUID；服务端幂等去重并返回权威订单。
4. 成功后在同一 Room 事务中写入权威订单、标记 `SUCCEEDED` 并清篮；失败保留菜篮并累加次数，达到 5 次标记 `FAILED`。
5. Room 4→5 保留既有数据并新增 `sync_operations`，schema 和 Migration 测试随源码保存；SL-001 的价格字段不得迁入。

JVM 测试覆盖入队、成功后清篮、重复 drain 不重复提交、失败保留／恢复、5 次上限、同 `clientOpId` 手动重试、待同步防重复提交及同步期间新增菜品保留。菜篮提供 `FAILED` 重试入口；真实 WorkManager 调度与进程中断恢复仍需设备验收。

## 11. 主题与页面可扩展性

- `AppTheme` 由 `themeStyleId＋colorScheme＋recipeScale` 组成，标识存 Preferences DataStore。
- 首个 `JellyTheme` 提供 3D 果冻瓷片、渐变、高光、圆角、阴影和按压缩放。
- 新主题实现相同的设计令牌和组件语义，只增加前端代码即可在系统主题页选择；不改 Room 或业务 API。
- 厨房共享布局与个人主题分离：厨房首页布局由厨房设置决定，个人颜色和显示大小由本机偏好决定。
- 保留 48 dp 触控、长中文、字体缩放、对比度和 TalkBack，不用整页图片替代原生组件。

## 12. 验证策略

| 层 | 验证内容 |
|---|---|
| PocketBase 集成 | 注册、登录、默认厨房事务、恢复码、令牌失效、API 权限与越权 |
| Room／Repository | 当前账号与厨房作用域、事务、迁移、种子幂等、离线读取 |
| ViewModel | 登录分流、加载／错误、会话恢复、订单状态映射 |
| Compose UI | 五个 Tab、核心流程、公开范围、长中文和无障碍 |
| 真机 | 两账号不串数据、重启恢复、聚会双方订单可见、退出与注销 |

SL-003 后端现有 21 项集成测试，Android 现有 49 项 JVM／Compose 测试，覆盖完整菜谱字段、编辑／排序／状态／批量管理、必点菜、明细数量与删除、订单批量操作、销量、分类、权限／事务、幂等、Room 3→4／4→5／5→6 迁移、离线队列与失败重试。Robolectric 使用独立测试 Application，不证明 Hilt Worker 的真实设备注入与调度。编译成功不等于业务完成，JVM 内存数据库不等于真实进程恢复，本地后端不等于云部署，历史真机结果不等于新版本验证。

## 13. 实施顺序

1. `SL-002` 账号、默认厨房与数据隔离。
2. `SL-003` 厨房、菜谱、分类和核心订单批次。
3. `SL-004` 联系人、聚会与多方订单。
4. `SL-005` 发现、生活分享与日记。
5. `SL-006` 冰箱、计划与采购清单。
6. `SL-007` 我的、设置、分析、回收站、备份与注销。
7. `SL-008` 全链路、真机、性能、隐私和发布加固。

每个切片先验收再继续，禁止用“后面再补权限”的方式累计跨账号数据风险。

## 14. 官方依据

- Android App Architecture：https://developer.android.com/topic/architecture
- Android Offline-first：https://developer.android.com/topic/architecture/data-layer/offline-first
- Room：https://developer.android.com/training/data-storage/room
- WorkManager 自定义初始化：https://developer.android.com/develop/background-work/background-tasks/persistent/configuration/custom-configuration
- Hilt WorkManager：https://developer.android.com/training/dependency-injection/hilt-jetpack#workmanager
- DataStore：https://developer.android.com/topic/libraries/architecture/datastore
- PocketBase Authentication：https://pocketbase.io/docs/authentication/
- PocketBase API Records：https://pocketbase.io/docs/api-records/
- PocketBase JSVM：https://pocketbase.io/jsvm/
- Spoonacular：https://spoonacular.com/food-api/docs
- Supabase 手机号风险参考：https://supabase.com/docs/guides/auth/passwords


## 15. SL-004 联系人、聚会与多方订单（2026-12-12）

- 联系人使用唯一 `publicCode` 搜索，经对方接受后建立关系；不提供聊天，响应不暴露手机号。联系人搜索、请求和邀请码加入使用独立原生限流桶。
- `Gathering` 与 `GatheringMember` 独立于厨房成员；创建者可邀请已确认联系人，参与者通过 12 位邀请码或二维码加入，退出标记 `LEFT`，结束标记 `ENDED`。
- 聚会只暴露 HOST 厨房中 `PUBLISHED + GATHERING` 的未删除菜谱。每个账号在厨房或聚会来源中拥有独立菜篮、主单和批次；ACTIVE 聚会成员可读全部订单，只有 HOST 可管理。
- 厨房旧查询、必点菜历史、幂等重放和批量写均显式排除聚会来源；厨房与聚会共用 HOST 厨房取餐码序列，避免唯一索引碰撞。聚会结束后全部订单写路径返回冲突，历史只读。
- Android Room schema 7 将本机缓存账号与真实下单人分离，并为菜篮、订单、同步队列和聚会菜谱增加来源隔离。WorkManager 唯一任务名包含 gatheringId，成功同步只清当前来源菜篮。
- 联系人与聚会使用 Room 缓存和 Retrofit 数据层；页面只观察 Flow。二维码使用固定 CameraX 1.4.2 与 ZXing 3.5.4，相机为可选硬件，权限拒绝和无相机场景保留手动邀请码入口。
- 最终合并提交 `55d2c236383d94b9c0781d5bac766786c1eb36d5` 已通过后端 33/33、Android 67/67、Debug APK、Release AAB、双 Lint、push／PR CI 与 CodeQL。真实设备、摄像头、硬件 Keystore 和真实进程／调度恢复仍未验证。
