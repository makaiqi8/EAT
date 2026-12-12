# SL-004 联系人、聚会及多方订单可见性 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:executing-plans` for inline, task-by-task execution with review checkpoints. Do not dispatch subagents. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 打通“标识码搜索联系人 → 对方确认 → 邀请联系人或扫码加入聚会 → 每人独立菜篮与批次 → 聚会全员查看全部订单 → 结束后只读”的完整链路，同时保持 SL-003 厨房订单行为不回归。

**Architecture:** PocketBase 是联系人、聚会、共享菜谱与订单的权威来源，直接集合写 API 保持锁定，写操作经受控 JSVM 命令复核身份、角色、来源、状态和事务。Android 以 Room schema 7 缓存联系人、聚会和订单，区分本机缓存账号、实际下单人、厨房来源与聚会来源；复用 Flow／Repository／WorkManager，不建立第二份可写内存业务真相。

**Execution status:** Task 1～9 的实现、本地验证、远端推送、草稿 PR、CI 与 CodeQL 已完成；唯一剩余项为连接授权设备后的真机验收。最终业务验证绑定合并提交 `55d2c236383d94b9c0781d5bac766786c1eb36d5`，草稿 PR `#11` 未合并。

**Tech Stack:** PocketBase 0.40.6／JSVM／Python unittest；Kotlin 2.2.20、Compose、Hilt 2.56.2、Room 2.8.3、Retrofit 3.0.0、OkHttp 4.12.0、WorkManager 2.12.0；CameraX 1.4.2 与 ZXing 3.5.4 仅用于邀请二维码。

## Global Constraints

- 所有写入、构建、缓存和临时文件只走 WSL2 内 `/home/makaiqi/projects/EAT`，禁止 UNC 写入。
- 从 `feat/sl-003` 的 `c9dc443` 新建 `feat/sl-004`；不得合并 `main`、改写历史或强推。
- 不做聊天、公开发现、生活分享、回收站恢复页面、云部署、生产签名或 Play 上传；以下任务是审查门，不是另行拆分的交付切片。
- 不做价格、金额、支付、库存、会员、广告、虚拟币、商业化额度或厨房克隆；订单快照只保留菜名、规格、数量及必要归属。
- 联系人搜索只接受 12 位 `publicCode`，响应只含用户 ID、标识码和昵称，绝不返回手机号、令牌或恢复码。
- 厨房角色与聚会角色独立；加入或退出聚会不得修改 `kitchen_members`。
- 每位聚会参与者有独立菜篮和主单；ACTIVE 成员可读全部订单，只有创建者可管理。普通厨房成员仍只能看自己的订单。
- 聚会结束后禁止新增批次以及状态、退菜、数量、删除和批量写操作，历史订单只读保留。
- 聚会菜谱只显示 HOST 厨房中 `status = PUBLISHED`、`deletedAt = ''` 且 `visibility = GATHERING` 的记录；`PRIVATE` 和 `KITCHEN` 不因聚会绕过范围。
- `PRIVATE／CONTACTS／PUBLIC` 控制聚会详情只读可见性；下单和订单读取始终要求 ACTIVE 成员，邀请码不授予管理能力。
- 批次使用全局唯一 `clientOpId` 幂等；无效明细、非联系人邀请或归属变化必须整笔回滚。
- 联系人搜索、联系人写、邀请码加入使用 PocketBase 原生独立限流桶，并实测 429 与登录桶隔离。
- UI 观察 Repository Flow，ViewModel 用 `stateIn`；网络调用只留在数据层。
- 保持 JDK 17、compileSdk 36、targetSdk 36、buildToolsVersion 36.0.0、AGP 8.13.2、Kotlin 2.2.20、KSP 2.2.20-2.0.2；Robolectric 固定 `@Config(sdk = [35])`。
- 触控目标至少 48 dp，覆盖长中文、空态、错误态与屏幕阅读器描述。
- 真机、摄像头、硬件 Keystore、真实 WorkManager 调度与进程恢复须在用户明确授权并连接设备后单独验收。
- 每个任务先写失败测试，再写最小实现；任务结束运行指定回归并提交，文档只记录实际结果。

## 已确定的范围解释

1. 联系人接受后可用于邀请；拒绝会删除待处理记录，之后可重新发起，不保留聊天。
2. 创建聚会可直接邀请已确认联系人；二维码与手动输入共用邀请码加入命令。
3. 参与者退出后失去交互和订单读取权限，历史订单保留；HOST 通过结束聚会关闭整体。
4. `CONTACTS` 允许 HOST 的已确认联系人只读详情；`PUBLIC` 允许已登录局外人只读详情，公开列表属于 SL-005。
5. 二维码编解码可做 JVM 测试；真实摄像头、权限拒绝和扫码加入仍列真机缺口。

## 文件结构与职责

**后端：**
- Create `backend/pb_migrations/1765606800_sl004_contacts.pb.js`：联系人、规范字段和唯一索引。
- Create `backend/pb_migrations/1765607100_sl004_gatherings.pb.js`：聚会、成员、订单来源与 `GATHERING` 范围。
- Create `backend/pb_hooks/eat_contact_utils.js`、`eat_contact_routes.pb.js`：搜索、请求、接受、拒绝和列表。
- Create `backend/pb_hooks/eat_gathering_utils.js`、`eat_gathering_routes.pb.js`：聚会生命周期、可见性和邀请码。
- Create `backend/pb_hooks/eat_gathering_order_routes.pb.js`：聚会菜谱、订单读取、批次和批量管理。
- Modify `eat_order_utils.js`、`eat_order_routes.pb.js`、`eat_sl003_completion.pb.js`、`eat_recipe_utils.js`、`eat_rate_limits.pb.js`：统一来源、权限、只读状态和限流。
- Create `backend/tests/test_slice_d_contacts_gatherings.py`：权限、事务、幂等、可见性和限流测试。

**Android：**
- Create `data/local/SocialEntities.kt`、`SocialDao.kt`：按本机账号隔离的联系人／聚会缓存和 Flow。
- Create `data/social/SocialModels.kt`、`SocialApi.kt`、`SocialRepository.kt`：不可变状态、Retrofit DTO、网络刷新与 main-safe 写入。
- Create `feature/social/SocialViewModel.kt`、`feature/contacts/ContactsScreen.kt`、`feature/gathering/GatheringsScreen.kt`、`GatheringDetailScreen.kt`：联系人及聚会页面。
- Create `feature/gathering/InviteQr.kt`、`QrJoinDialog.kt`：二维码编解码、CameraX 预览与权限状态。
- Modify `AccountScope.kt`、`CommerceEntities.kt`、`SyncOperationEntity.kt`、`OrderDao.kt`、`Mappers.kt`：完整来源与实际下单人。
- Modify `EatDatabase.kt`、`Migrations.kt`、`PersistenceModule.kt`：schema 7 与保留数据的 6→7 迁移。
- Modify `data/orders/KitchenApi.kt`、`RemoteMappers.kt`、`OrderLocalStore.kt`、`OrderSyncProcessor.kt`、`OrderSyncScheduler.kt`：聚会端点、映射和唯一同步任务。
- Modify `AppRepository.kt`、`AppRepositoryWrites.kt`、`Models.kt`、`AuthModule.kt`：来源切换、刷新、缓存和 DI。
- Modify `MainActivity.kt`、`ui/EatApp.kt`、`AppViewModel.kt`、`Destinations.kt`、`BottomBar.kt`：状态注入、导航和“联系人”底部入口。
- Delete `feature/messages/MessagesScreen.kt`：移除旧消息页路由，保留订单通知数据模型。
- Modify `HomeScreen.kt`、`OrdersScreen.kt`、`AndroidManifest.xml`、`app/build.gradle.kts`、`gradle/libs.versions.toml`：来源 UI、真实下单人、相机权限与固定依赖。
- Create `SocialRepositoryTest.kt`、`GatheringOrderRepositoryTest.kt`、`Sl004ScreenTest.kt`、`InviteQrTest.kt`；更新现有迁移、共享订单、同步队列和 Compose 测试。

---
### Task 1: 联系人确认关系与隐私边界

**Files:** Create `1765606800_sl004_contacts.pb.js`、`eat_contact_utils.js`、`eat_contact_routes.pb.js`、`test_slice_d_contacts_gatherings.py`；Modify `eat_rate_limits.pb.js`。

**Interfaces:** Consumes `PocketBaseServer.request` 和 `users.publicCode`。Produces `POST /api/eat/contacts/search`、`POST /api/eat/contacts/requests`、`GET /api/eat/contacts`、`POST /api/eat/contacts/requests/{id}/accept`、`POST /api/eat/contacts/requests/{id}/reject`；DTO 固定为 `{id,userId,publicCode,nickname,status,direction}`。

- [x] **Step 1: 写三个失败集成测试**

新建 `SliceDContactsGatheringsIntegrationTest`，`setUp` 启动 `PocketBaseServer` 并注册 HOST、GUEST、OUTSIDER，`tearDown` 停止服务。首个测试完整断言如下；另两个覆盖反向重复／自搜／代接受／拒绝后重发，以及 21 次搜索触发独立 429。

```python
import json
import secrets
import unittest
from test_slice_a import PocketBaseServer

class SliceDContactsGatheringsIntegrationTest(unittest.TestCase):
    def setUp(self):
        self.server = PocketBaseServer()
        self.password = "D!" + secrets.token_urlsafe(18)
        self.host = self.register("13900000001")
        self.guest = self.register("13900000002")
        self.outsider = self.register("13900000003")

    def tearDown(self): self.server.stop()

    def register(self, phone):
        status, body = self.server.request("POST", "/api/eat/auth/register", {
            "phone": phone, "password": self.password, "passwordConfirm": self.password})
        self.assertEqual(201, status, body)
        return body

    def request_contact(self, account, code):
        return self.server.request("POST", "/api/eat/contacts/requests",
            {"publicCode": code}, token=account["token"])

    def test_contact_confirmation_and_privacy(self):
        status, found = self.server.request("POST", "/api/eat/contacts/search",
            {"publicCode": self.guest["user"]["publicCode"]}, token=self.host["token"])
        self.assertEqual(200, status, found)
        self.assertEqual(self.guest["user"]["id"], found["userId"])
        self.assertNotIn("phone", json.dumps(found))
        status, pending = self.request_contact(self.host, self.guest["user"]["publicCode"])
        self.assertEqual(200, status, pending)
        self.assertEqual(("PENDING", "OUTGOING"), (pending["status"], pending["direction"]))
        status, accepted = self.server.request("POST",
            f"/api/eat/contacts/requests/{pending['id']}/accept", {}, token=self.guest["token"])
        self.assertEqual(200, status, accepted)
        self.assertEqual("ACCEPTED", accepted["status"])
        status, items = self.server.request("GET", "/api/eat/contacts", token=self.host["token"])
        self.assertEqual(200, status)
        self.assertEqual(["ACCEPTED"], [item["status"] for item in items["items"]])
        self.assertNotIn("phone", json.dumps(items))
```

反向测试断言 A→B 待处理时 B→A 为 409；自搜／自己加自己为 400／404；HOST 或局外人代接受为 404；拒绝后双方列表为空且可重发。限流测试前 20 次搜索非 429、第 21 次 429，随后密码登录 200。

- [x] **Step 2: 确认路由缺失导致失败**

Run: `cd backend/tests && python3 -m unittest test_slice_d_contacts_gatherings.SliceDContactsGatheringsIntegrationTest.test_contact_confirmation_and_privacy -v`

Expected: FAIL，搜索返回 404 而非 200。

- [x] **Step 3: 添加迁移、受控路由与独立限流**

迁移创建 `contacts`，所有直接规则为 `null`。字段为 requesterId／addresseeId relation、`pairKey` text、`status = PENDING|ACCEPTED` 和 autodate；`pairKey` 唯一，另建 requesterId+status、addresseeId+status 索引。

```javascript
function pairKey(a, b) { return [a, b].sort().join(":"); }
function publicUser(user) {
  return { userId: user.id, publicCode: user.getString("publicCode"), nickname: user.getString("name") };
}
function serializeContact(app, contact, viewerId) {
  const incoming = contact.getString("addresseeId") === viewerId;
  const otherId = incoming ? contact.getString("requesterId") : contact.getString("addresseeId");
  const other = app.findRecordById("users", otherId);
  return {
    id: contact.id, userId: otherId, publicCode: other.getString("publicCode"),
    nickname: other.getString("name"), status: contact.getString("status"),
    direction: contact.getString("status") === "ACCEPTED" ? "CONTACT" : (incoming ? "INCOMING" : "OUTGOING"),
  };
}
```

路由处理函数内加载普通 `.js` 辅助模块。搜索／请求只接受 `/^[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{12}$/`；接受必须满足 addresseeId 为当前用户且 PENDING，拒绝允许请求方或接收方并删除记录。创建与接受都在事务中重读记录，列表跳过缺失用户，不暴露手机号。追加规则：

```javascript
{ label: "POST /api/eat/contacts/search", audience: "@auth", maxRequests: 20, duration: 600 },
{ label: "POST /api/eat/contacts/requests", audience: "@auth", maxRequests: 30, duration: 600 },
```

- [x] **Step 4: 运行新测试和旧回归**

Run: `cd backend/tests && python3 -m unittest test_slice_d_contacts_gatherings -v`

Expected: 3/3 PASS，响应无 phone、username、email、recoveryCode 或 token。

Run: `bash scripts/backend-test.sh`

Expected: 24/24 PASS。

- [x] **Step 5: 提交**

```bash
git add backend/pb_migrations/1765606800_sl004_contacts.pb.js backend/pb_hooks/eat_contact_utils.js backend/pb_hooks/eat_contact_routes.pb.js backend/pb_hooks/eat_rate_limits.pb.js backend/tests/test_slice_d_contacts_gatherings.py
git commit -m "feat: add confirmed contacts backend"
```

---
### Task 2: 聚会创建、邀请、加入、退出与可见性

**Files:** Create `1765607100_sl004_gatherings.pb.js`、`eat_gathering_utils.js`、`eat_gathering_routes.pb.js`；Modify `eat_rate_limits.pb.js`、SL-004 测试。

**Interfaces:** Consumes 已确认联系人、users、kitchens。Produces `{id,hostId,kitchenId,title,visibility,status,inviteCode,startsAt,endsAt,members}`；成员为 `{userId,publicCode,nickname,role,status}`，仅 HOST 响应含非空 inviteCode。

- [x] **Step 1: 写四个失败测试**

添加两个可复用辅助函数，accept 路径与 Task 1 一致；创建只传 title、inviteeIds、visibility：

```python
def make_contacts(self, a, b):
    status, pending = self.request_contact(a, b["user"]["publicCode"])
    self.assertEqual(200, status, pending)
    status, accepted = self.server.request("POST",
        f"/api/eat/contacts/requests/{pending['id']}/accept", {}, token=b["token"])
    self.assertEqual(200, status, accepted)

def create_gathering(self, host, invitee_ids, visibility="PRIVATE", title="周末聚餐"):
    return self.server.request("POST", "/api/eat/gatherings", {
        "title": title, "inviteeIds": invitee_ids, "visibility": visibility,
    }, token=host["token"])
```

首测邀请已确认联系人成功、非联系人导致整笔回滚，并核对厨房成员不变：

```python
def test_create_invites_only_confirmed_contacts_and_rolls_back(self):
    status, pending = self.request_contact(self.host, self.guest["user"]["publicCode"])
    self.server.request("POST", f"/api/eat/contacts/requests/{pending['id']}/accept", {}, token=self.guest["token"])
    status, gathering = self.create_gathering(self.host, [self.guest["user"]["id"]])
    self.assertEqual(200, status, gathering)
    self.assertEqual(["HOST", "PARTICIPANT"], [m["role"] for m in gathering["members"]])
    with self.server.db() as db:
        count = db.execute("SELECT COUNT(*) FROM kitchen_members WHERE userId = ? AND kitchenId = ?",
            (self.guest["user"]["id"], gathering["kitchenId"])).fetchone()[0]
    self.assertEqual(0, count)
    status, _ = self.create_gathering(self.host,
        [self.guest["user"]["id"], self.outsider["user"]["id"]])
    self.assertIn(status, (400, 409))
    with self.server.db() as db:
        self.assertEqual(1, db.execute("SELECT COUNT(*) FROM gatherings").fetchone()[0])
```

其余测试完整覆盖：邀请码加入、重复加入幂等、LEFT 后重新加入；HOST 结束后加入／退出／改范围均 409；PRIVATE 局外人 404、CONTACTS 已确认联系人 200、PUBLIC 局外人 200，所有非成员 inviteCode 为空。每次加入都断言 kitchen_members 数量不变。

- [x] **Step 2: 确认创建路由失败**

Run: `cd backend/tests && python3 -m unittest test_slice_d_contacts_gatherings.SliceDContactsGatheringsIntegrationTest.test_create_invites_only_confirmed_contacts_and_rolls_back -v`

Expected: FAIL，`POST /api/eat/gatherings` 返回 404。

- [x] **Step 3: 添加聚会模型和生命周期命令**

迁移创建 `gatherings` 与 `gathering_members`，直接 API 全锁定。title 1～80 字，visibility 为 PRIVATE／CONTACTS／PUBLIC，status 为 ACTIVE／ENDED，inviteCode 为隐藏且唯一的 12 位文本；成员角色 HOST／PARTICIPANT、状态 ACTIVE／LEFT，gatheringId+userId 唯一。

```javascript
const ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
function memberRole(app, gatheringId, userId) {
  try {
    const member = app.findFirstRecordByFilter("gathering_members",
      "gatheringId = {:gatheringId} && userId = {:userId} && status = 'ACTIVE'", { gatheringId, userId });
    return member.getString("role");
  } catch (_) { return null; }
}
function canView(app, gathering, userId) {
  if (memberRole(app, gathering.id, userId)) return true;
  if (gathering.getString("visibility") === "PUBLIC") return true;
  if (gathering.getString("visibility") !== "CONTACTS") return false;
  const pair = [gathering.getString("hostId"), userId].sort().join(":");
  try {
    return Boolean(app.findFirstRecordByFilter("contacts",
      "pairKey = {:pair} && status = 'ACCEPTED'", { pair }));
  } catch (_) { return false; }
}
```

`serializeGathering` 仅向 ACTIVE 成员输出填充昵称／标识码的成员列表，非成员 members 为空；只有 hostId 等于 viewerId 时输出 inviteCode。创建命令接收 `{title,inviteeIds,visibility}`，事务内重查 HOST 最早创建的自有厨房和每个 ACCEPTED 联系人；重复、自己或非联系人 invitee 均抛错回滚。邀请码用 `$security.randomStringWithAlphabet(12, ALPHABET)` 最多尝试 12 次。

`GET /api/eat/gatherings` 只列当前用户 ACTIVE 成员关系对应的聚会并按创建时间倒序，LEFT 不出现在列表；PUBLIC／CONTACTS 非成员只能凭 ID 只读详情，不进入列表。`POST /api/eat/gatherings/join` 接收 inviteCode，事务内只允许 ACTIVE 聚会；LEFT 更新为 ACTIVE，已有 ACTIVE 返回原结果。`leave` 仅允许非 HOST ACTIVE 成员；`end` 仅 HOST，设置 ENDED 与 endsAt；`PATCH` 仅 ACTIVE HOST 且只允许 title、visibility。追加限流：

```javascript
{ label: "POST /api/eat/gatherings/join", audience: "@auth", maxRequests: 10, duration: 600 },
```

- [x] **Step 4: 运行聚会与全部后端回归**

Run: `cd backend/tests && python3 -m unittest test_slice_d_contacts_gatherings -v`

Expected: 7/7 PASS，非成员看不到邀请码，厨房成员数量不变。

Run: `bash scripts/backend-test.sh`

Expected: 28/28 PASS。

- [x] **Step 5: 提交**

```bash
git add backend/pb_migrations/1765607100_sl004_gatherings.pb.js backend/pb_hooks/eat_gathering_utils.js backend/pb_hooks/eat_gathering_routes.pb.js backend/pb_hooks/eat_rate_limits.pb.js backend/tests/test_slice_d_contacts_gatherings.py
git commit -m "feat: add gathering lifecycle backend"
```

---
### Task 3: 聚会菜谱、独立批次与全员订单可见性

**Files:** Modify 聚会迁移、`eat_order_utils.js`、`eat_order_routes.pb.js`、`eat_sl003_completion.pb.js`、`eat_recipe_utils.js`、SL-004 测试；Create `eat_gathering_order_routes.pb.js`。

**Interfaces:** Produces `GET /api/eat/gatherings/{id}/recipes|orders`、`POST .../order-batches`、`POST .../orders/bulk`。订单 DTO 新增 `gatheringId: string`、`ownerDisplayName: string`，厨房 gatheringId 固定为空。

- [x] **Step 1: 写五个失败测试**

每个测试先调用以下来源辅助：member_a 使用 guest，member_b 使用 outsider，再注册新的局外人；A／B 都与 HOST 建立联系人并通过邀请进入同一聚会。create_recipe 始终使用 HOST token 和聚会 kitchenId。

```python
def setup_gathering_orders(self):
    self.member_a = self.guest
    self.member_b = self.outsider
    self.outsider = self.register("13900000004")
    self.make_contacts(self.host, self.member_a)
    self.make_contacts(self.host, self.member_b)
    status, self.gathering = self.create_gathering(self.host,
        [self.member_a["user"]["id"], self.member_b["user"]["id"]])
    self.assertEqual(200, status, self.gathering)

def create_recipe(self, title, status="PUBLISHED", visibility="GATHERING", **fields):
    payload = {"title": title, "description": "家常菜", "status": status, "visibility": visibility}
    payload.update(fields)
    return self.server.request("POST", f"/api/eat/kitchens/{self.gathering['kitchenId']}/recipes",
        payload, token=self.host["token"])[1]
```

随后由 HOST 创建：

```python
visible = self.create_recipe("聚会菜", status="PUBLISHED", visibility="GATHERING")
private = self.create_recipe("私藏菜", status="PUBLISHED", visibility="PRIVATE")
hidden = self.create_recipe("下架聚会菜", status="HIDDEN", visibility="GATHERING")
```

1. `test_gathering_recipes_only_expose_host_published_gathering_scope`：参与者只见 visible；参与者不能创建／修改菜谱；局外人 404。
2. `test_each_member_has_independent_order_and_batches`：A 两批共享主单且批次独立，B 主单不同；clientOpId 重放不新增。
3. `test_all_active_members_see_all_orders_but_only_host_manages`：A／B／HOST 均读到两个主单；A 不能管理 B，HOST 可以；ownerDisplayName 正确且无手机号。
4. `test_invalid_gathering_item_rolls_back_and_required_recipe_is_enforced`：private、hidden、参与者自己的菜谱、数量 0 均整笔回滚；缺必点菜 409，HOST 可调整。
5. `test_ended_gathering_is_read_only_and_left_member_cannot_read`：结束后所有写操作 409，ACTIVE 成员可 GET 历史，LEFT 和局外人 404。

连续批次必须断言：

```python
status, second = self.server.request("POST", f"/api/eat/gatherings/{gathering_id}/order-batches", {
    "clientOpId": "gathering-a-0002",
    "items": [{"recipeId": visible["id"], "quantity": 1, "specSnapshot": "大份"}],
}, token=self.member_a["token"])
self.assertEqual(200, status, second)
self.assertEqual(first["id"], second["id"])
self.assertEqual([1, 2], [batch["batchNumber"] for batch in second["batches"]])
```

- [x] **Step 2: 确认聚会订单路由失败**

Run: `cd backend/tests && python3 -m unittest test_slice_d_contacts_gatherings.SliceDContactsGatheringsIntegrationTest.test_each_member_has_independent_order_and_batches -v`

Expected: FAIL，下单路径 404。

- [x] **Step 3: 扩展来源模型与权限辅助**

聚会迁移给 recipes.visibility 增加 GATHERING，给 orders、order_batches 增加非必填 gatheringId relation，并建立 orders gathering+owner 非唯一索引、kitchenId+gatheringId+pickupCode 唯一索引及 batches gathering+owner 索引，同时保留原 kitchenId+pickupCode 唯一索引，旧厨房数据保持空值。菜谱范围白名单改为：

```javascript
if (!["PRIVATE", "KITCHEN", "GATHERING"].includes(body.visibility)) throw new Error("公开范围无效");
```

通用订单权限与只读检查如下；状态、退菜、数量、明细删除和批量写全部接入：

```javascript
function canManageOrder(app, userId, order) {
  const gatheringId = order.getString("gatheringId");
  if (!gatheringId) return isManager(role(app, userId, order.getString("kitchenId")));
  try {
    const gathering = app.findRecordById("gatherings", gatheringId);
    return gathering.getString("hostId") === userId;
  } catch (_) { return false; }
}
function assertOrderWritable(app, order) {
  const gatheringId = order.getString("gatheringId");
  if (!gatheringId) return;
  const gathering = app.findRecordById("gatherings", gatheringId);
  if (gathering.getString("status") !== "ACTIVE") throw new Error("gathering read only");
}
```

`serializeOrder` 增加 gatheringId，并从 ownerId 对应用户记录读取 ownerDisplayName。聚会 GET 订单先验证 ACTIVE 成员，再按 gatheringId+deletedAt 查询，不按 viewer 过滤。

所有旧厨房路径必须显式限定空 gatheringId：厨房订单列表、查找可追加主单、取餐码序列、clientOpId 重放、必点菜历史订单和批量结果都排除聚会记录；厨房批量循环同时要求 `order.kitchenId == path kitchenId && !order.gatheringId`，不能利用旧接口管理聚会订单。非厨房管理者的聚会成员仍只走聚会端点。厨房普通菜谱列表和通用 recipeId 详情不得向非厨房管理者暴露 GATHERING 菜谱，聚会参与者从聚会菜谱端点读取。测试 3 增加“厨房管理员但不是聚会成员”的账号，断言厨房订单接口看不到聚会订单，也不能通过厨房批量接口操作它们。

聚会下单事务按以下顺序完整实现：重读聚会并要求 ACTIVE；验证 ACTIVE 成员；验证 1～100 条明细、整数数量 1～9999；逐条重查 recipe，要求 HOST kitchenId、PUBLISHED、未删除、GATHERING；复核聚会必点菜；检查全局 clientOpId；按 gatheringId+ownerId 找主单；创建主单／批次／明细并写相同 gatheringId。取餐码从 1000 起，唯一索引防碰撞。任何错误回滚。批量接口仅 HOST，逐单核对 gatheringId，结束后只读。

- [x] **Step 4: 运行 SL-004 和全部后端回归**

Run: `cd backend/tests && python3 -m unittest test_slice_d_contacts_gatherings -v`

Expected: 12/12 PASS，厨房普通成员可见性不变。

Run: `bash scripts/backend-test.sh`

Expected: 33/33 PASS，原 21 项无回归。

- [x] **Step 5: 提交**

```bash
git add backend/pb_migrations/1765607100_sl004_gatherings.pb.js backend/pb_hooks/eat_gathering_order_routes.pb.js backend/pb_hooks/eat_order_utils.js backend/pb_hooks/eat_order_routes.pb.js backend/pb_hooks/eat_sl003_completion.pb.js backend/pb_hooks/eat_recipe_utils.js backend/tests/test_slice_d_contacts_gatherings.py
git commit -m "feat: add shared gathering orders backend"
```

---
### Task 4: Room 7 与厨房／聚会来源隔离

**Files:** Modify `AccountScope.kt`、`CommerceEntities.kt`、`SyncOperationEntity.kt`、`OrderDao.kt`、`Mappers.kt`、`EatDatabase.kt`、`Migrations.kt`、`PersistenceModule.kt`、`OrderSyncScheduler.kt`、`MigrationTest.kt`；Create `SocialEntities.kt`、`SocialDao.kt`、`OrderSourceScopeTest.kt`。

**Interfaces:** `AccountScope(ownerId: String, kitchenId: String, gatheringId: String = "")`。OrderEntity.ownerId 继续表示本机缓存账号，新 `submitterId` 表示真实下单人；空 gatheringId 永远表示厨房来源。

- [x] **Step 1: 写三个失败测试**

1. 6→7 迁移保留厨房菜篮、订单、同步队列，新增 gatheringId 全为空、submitterId 等于旧 ownerId，联系人和聚会表存在。
2. 同一账号、厨房、recipeId 在 gatheringId 空与 `g1` 下可各存一条菜篮；两个来源各提交一个 SyncOperation，互不清空。
3. 本地缓存属于 viewer，但两个远端订单的 submitterId 分别为 A／B；`OrderWithItems.toOrder().ownerId` 必须返回真实 submitterId。

迁移核心断言：

```kotlin
@Test fun migration6To7PreservesKitchenRowsAndAddsEmptyGatheringScope() {
    val name = "migration-6-7.db"
    helper.createDatabase(name, 6).use { db ->
        db.execSQL("INSERT INTO recipes (id,ownerId,kitchenId,title,description,category,imageRes,minutes,rating,difficulty,tagsJson,status,version,updatedAt,coverUrl,visibility,servings,specsJson,nutritionJson,mustOrder,position,sales) VALUES ('r1','u1','k1','菜','','热菜',1,10,5.0,'简单','[]','PUBLISHED',1,1,'','PRIVATE',1,'[]','{}',0,1,0)")
        db.execSQL("INSERT INTO cart_items (ownerId,kitchenId,recipeId,quantity) VALUES ('u1','k1','r1',2)")
    }
    helper.runMigrationsAndValidate(name, 7, true, MIGRATION_6_7).use { db ->
        db.query("SELECT gatheringId,quantity FROM cart_items WHERE ownerId='u1'").use { cursor ->
            assertTrue(cursor.moveToFirst()); assertEquals("", cursor.getString(0)); assertEquals(2, cursor.getInt(1))
        }
        assertTrue(columnNames(db, "orders").containsAll(listOf("gatheringId", "submitterId", "ownerDisplayName")))
    }
}
```

- [x] **Step 2: 确认 schema 7 不存在而失败**

Run: `bash scripts/wsl-build.sh :app:testDebugUnitTest --tests '*MigrationTest.migration6To7PreservesKitchenRowsAndAddsEmptyGatheringScope'`

Expected: FAIL，找不到 MIGRATION_6_7 或版本 7 schema。

- [x] **Step 3: 实现实体、DAO 和保留数据迁移**

AccountScope 增加 gatheringId；CartItemEntity 主键改为 ownerId+kitchenId+gatheringId+recipeId。OrderEntity 新增 `gatheringId: String = ""`、`submitterId: String = ownerId`、`ownerDisplayName: String = ""`；SyncOperationEntity 新增 gatheringId。SocialEntities 使用复合主键：

```kotlin
@Entity(tableName = "contacts", primaryKeys = ["cacheOwnerId", "id"])
data class ContactEntity(
    val cacheOwnerId: String, val id: String, val userId: String,
    val publicCode: String, val nickname: String, val status: String, val direction: String,
)

@Entity(tableName = "gatherings", primaryKeys = ["cacheOwnerId", "id"])
data class GatheringEntity(
    val cacheOwnerId: String, val id: String, val hostId: String, val kitchenId: String,
    val title: String, val visibility: String, val status: String, val inviteCode: String,
    val startsAt: String, val endsAt: String,
)

@Entity(tableName = "gathering_members", primaryKeys = ["cacheOwnerId", "gatheringId", "userId"])
data class GatheringMemberEntity(
    val cacheOwnerId: String, val gatheringId: String, val userId: String,
    val publicCode: String, val nickname: String, val role: String, val status: String,
)

@Entity(tableName = "gathering_recipes", primaryKeys = ["cacheOwnerId", "gatheringId", "recipeId"])
data class GatheringRecipeEntity(
    val cacheOwnerId: String, val gatheringId: String, val recipeId: String, val payloadJson: String,
)
```

SocialDao 提供 `observeContacts(cacheOwnerId): Flow<List<ContactEntity>>`、`observeGatherings(cacheOwnerId)`、`observeMembers(cacheOwnerId,gatheringId)`，以及 `replaceContacts`、`replaceGatherings`、`replaceMembers`、`observeGatheringRecipes`、`replaceGatheringRecipes`；replace 方法必须在 Room 事务中只删除当前 cacheOwnerId 的对应范围。

6→7 重建 cart_items，以 gatheringId 默认空字符串保留旧行并恢复外键和索引；orders 直接 ADD COLUMN gatheringId／submitterId／ownerDisplayName，随后 `UPDATE orders SET submitterId=ownerId`；sync_operations ADD COLUMN gatheringId 并重建来源索引；创建四张社交／聚会缓存表。所有 SQL 都明确 NOT NULL DEFAULT ''，不得删除用户订单。

OrderDao 的 observeCart、getCartItem、deleteCartItem、clearCart、observeOrdersWithItems、countOrders、deleteOrders、deleteOrder 全部增加 gatheringId 条件。OrderSyncScheduler 输入和唯一任务名增加 gatheringId：

```kotlin
val data = Data.Builder().putString("ownerId", scope.ownerId)
    .putString("kitchenId", scope.kitchenId).putString("gatheringId", scope.gatheringId).build()
val uniqueName = "eat-orders-${scope.ownerId}-${scope.kitchenId}-${scope.gatheringId.ifBlank { "kitchen" }}"
```

Mapper 用 cacheOwnerId 写 OrderEntity.ownerId，用远端 Order.ownerId 写 submitterId；AppUiState.ownerId 仍是本机账号，Order.ownerId 仍是实际下单人。

- [x] **Step 4: 运行迁移、来源和旧 Android 回归**

Run: `bash scripts/wsl-build.sh :app:testDebugUnitTest --tests '*MigrationTest' --tests '*OrderSourceScopeTest' --tests '*SyncQueueTest'`

Expected: 新增 3 项通过，旧同步队列全部通过，无跨来源清篮。

- [x] **Step 5: 提交**

```bash
git add app/src/main/java/com/mashangkaifan/eat/data app/src/main/java/com/mashangkaifan/eat/ui app/src/test/java/com/mashangkaifan/eat/data app/schemas/7.json
git commit -m "feat: add gathering source to local storage"
```

---
### Task 5: 联系人与聚会生命周期数据层

**Files:** Create `SocialModels.kt`、`SocialApi.kt`、`SocialRepository.kt`、`SocialRepositoryTest.kt`；Modify `AuthModule.kt`。

**Interfaces:** `SocialRepository.observe(): Flow<SocialUiState>`；`search(publicCode): ContactSearchResult?`、`sendRequest(publicCode)`、`accept(contactId)`、`reject(contactId)`、`createGathering(title,inviteeIds,visibility)`、`updateGathering(gatheringId,title,visibility)`、`join(inviteCode)`、`leave(gatheringId)`、`end(gatheringId)`、`refresh()` 均为 suspend；`setTransientError(message: String)` 只更新瞬态。网络只在本文件和 Retrofit 接口出现。

- [x] **Step 1: 写四个失败测试**

使用 FakeSessionStore、FakeSocialApi 和内存 Room：① 搜索／请求／接受后刷新，联系人进入 ACCEPTED 且缓存无手机号；② 双账号切换只显示各自缓存；③ 创建、邀请码加入、退出、结束后 Room 状态与成员角色正确；④ 断网 refresh 保留旧缓存并抛出可映射错误，不能先清表。

核心测试：

```kotlin
@Test fun acceptedContactIsCachedWithoutPhoneAndSurvivesOfflineRefresh() = runTest {
    session.save(AuthSession("token", "host", "HOSTCODE", "", "kitchen-host"))
    api.contacts += ApiContact("c1", "guest", "GUESTCODE", "朋友", "ACCEPTED", "CONTACT")
    repository.refresh()
    api.error = IOException("offline")
    assertFailsWith<IOException> { repository.refresh() }
    val state = repository.observe().first()
    assertEquals("朋友", state.contacts.single().nickname)
    assertEquals("ACCEPTED", state.contacts.single().status)
    database.openHelper.readableDatabase.query("SELECT * FROM contacts").use { cursor ->
        assertEquals(-1, cursor.getColumnIndex("phone"))
    }
}
```

测试直接检查 Room 表结构不含 phone 列；生产代码不增加日志或数据转储函数。

- [x] **Step 2: 确认 SocialApi 尚未定义而失败**

Run: `bash scripts/wsl-build.sh :app:testDebugUnitTest --tests '*SocialRepositoryTest'`

Expected: FAIL，SocialApi／SocialRepository 未解析。

- [x] **Step 3: 实现 DTO、Retrofit 和 Room 事务刷新**

领域模型固定如下，页面和 Task 6／7 只依赖这些类型：

```kotlin
data class Contact(val id: String, val userId: String, val publicCode: String,
    val nickname: String, val status: String, val direction: String)
data class ContactSearchResult(val userId: String, val publicCode: String, val nickname: String)
data class GatheringMember(val userId: String, val publicCode: String, val nickname: String,
    val role: String, val status: String)
data class Gathering(val id: String, val hostId: String, val kitchenId: String, val title: String,
    val visibility: String, val status: String, val inviteCode: String,
    val startsAt: String, val endsAt: String, val members: List<GatheringMember>)
data class SocialUiState(val contacts: List<Contact> = emptyList(),
    val gatherings: List<Gathering> = emptyList(), val searchResult: ContactSearchResult? = null,
    val isLoading: Boolean = false, val errorMessage: String? = null)
```

DTO 固定如下，可选响应字段给默认值：

```kotlin
@Serializable data class ApiPublicUser(val userId: String, val publicCode: String, val nickname: String = "")
@Serializable data class ApiContact(
    val id: String, val userId: String, val publicCode: String,
    val nickname: String = "", val status: String, val direction: String,
)
@Serializable data class ApiContactList(val items: List<ApiContact> = emptyList())
@Serializable data class ApiPublicCodeWrite(val publicCode: String)
@Serializable data class ApiGatheringMember(
    val userId: String, val publicCode: String = "", val nickname: String = "",
    val role: String, val status: String,
)
@Serializable data class ApiGathering(
    val id: String, val hostId: String, val kitchenId: String, val title: String,
    val visibility: String = "PRIVATE", val status: String = "ACTIVE", val inviteCode: String = "",
    val startsAt: String = "", val endsAt: String = "", val members: List<ApiGatheringMember> = emptyList(),
)
@Serializable data class ApiGatheringList(val items: List<ApiGathering> = emptyList())
@Serializable data class ApiGatheringWrite(val title: String, val inviteeIds: List<String>, val visibility: String)
@Serializable data class ApiInviteWrite(val inviteCode: String)
@Serializable data class ApiGatheringPatch(val title: String, val visibility: String)
@Serializable data class ApiDeleteResponse(val deleted: Boolean = true)
```

Retrofit 接口逐一对应受控路由，accept／reject 路径必须与 Task 1 的独立限流前缀一致：

```kotlin
interface SocialApi {
    @POST("api/eat/contacts/search") suspend fun search(@Header("Authorization") token: String, @Body body: ApiPublicCodeWrite): ApiPublicUser
    @POST("api/eat/contacts/requests") suspend fun sendRequest(@Header("Authorization") token: String, @Body body: ApiPublicCodeWrite): ApiContact
    @GET("api/eat/contacts") suspend fun contacts(@Header("Authorization") token: String): ApiContactList
    @POST("api/eat/contacts/requests/{id}/accept") suspend fun accept(@Header("Authorization") token: String, @Path("id") id: String): ApiContact
    @POST("api/eat/contacts/requests/{id}/reject") suspend fun reject(@Header("Authorization") token: String, @Path("id") id: String): ApiDeleteResponse
    @GET("api/eat/gatherings") suspend fun gatherings(@Header("Authorization") token: String): ApiGatheringList
    @POST("api/eat/gatherings") suspend fun createGathering(@Header("Authorization") token: String, @Body body: ApiGatheringWrite): ApiGathering
    @PATCH("api/eat/gatherings/{id}") suspend fun updateGathering(@Header("Authorization") token: String, @Path("id") id: String, @Body body: ApiGatheringPatch): ApiGathering
    @POST("api/eat/gatherings/join") suspend fun join(@Header("Authorization") token: String, @Body body: ApiInviteWrite): ApiGathering
    @POST("api/eat/gatherings/{id}/leave") suspend fun leave(@Header("Authorization") token: String, @Path("id") id: String): ApiGathering
    @POST("api/eat/gatherings/{id}/end") suspend fun end(@Header("Authorization") token: String, @Path("id") id: String): ApiGathering
}
```

SocialApi 路径严格对应 Task 1／2，Authorization 沿用现有原始 token 参数。SocialUiState 包含 contacts、gatherings、searchResult、isLoading、errorMessage；searchResult 和 errorMessage 是瞬态，不写 Room。observe() 使用 session.flatMapLatest，session 为空时发射空状态，否则 combine 当前 cacheOwnerId 的联系人和聚会 Flow。

refresh() 先完成所有网络请求，再在 `database.withTransaction` 中替换当前账号缓存；请求失败不得删除旧数据。create／update／join／leave／end 成功后调用 refresh()。昵称和标题 trim，标题限制 1～80，邀请码转大写并校验 12 位。AuthModule 增加：

```kotlin
@Provides @Singleton
fun provideSocialApi(retrofit: Retrofit): SocialApi = retrofit.create(SocialApi::class.java)
```

- [x] **Step 4: 运行数据层与旧回归**

Run: `bash scripts/wsl-build.sh :app:testDebugUnitTest --tests '*SocialRepositoryTest' --tests '*AccountIsolationTest'`

Expected: 新 4 项通过，账号隔离旧测试无回归，断网不丢缓存。

- [x] **Step 5: 提交**

```bash
git add app/src/main/java/com/mashangkaifan/eat/data/social app/src/main/java/com/mashangkaifan/eat/data/auth/AuthModule.kt app/src/test/java/com/mashangkaifan/eat/data/SocialRepositoryTest.kt
git commit -m "feat: add contacts and gatherings repository"
```

---
### Task 6: 联系人、聚会页面与来源选择

**Files:** Create `SocialViewModel.kt`、`ContactsScreen.kt`、`GatheringsScreen.kt`、`GatheringDetailScreen.kt`、`Sl004ScreenTest.kt`；Modify `MainActivity.kt`、`EatApp.kt`、`AppViewModel.kt`、`Destinations.kt`、`BottomBar.kt`、`AppRepository.kt`、`Models.kt`；Delete `MessagesScreen.kt`。

**Interfaces:** `SocialViewModel.state: StateFlow<SocialUiState>` 并实现 `SocialActions`。`AppActions.enterGathering(gathering: Gathering)` 与 `leaveGathering()` 只选择来源，不发网络请求；Task 7 消费该来源。

- [x] **Step 1: 写四个失败 Compose 测试**

1. 联系人页输入标识码、显示搜索结果、发送请求；INCOMING 显示接受／拒绝，ACCEPTED 无聊天按钮或“发消息”文案。
2. 创建聚会页只列 ACCEPTED 联系人，未选择联系人仍可创建只有 HOST 的聚会，标题空白时按钮禁用。
3. HOST 详情显示邀请码、结束聚会和成员列表；PARTICIPANT 不显示结束按钮且看不到邀请码；ENDED 显示“历史只读”。
4. 底部第四 Tab 文案为“联系人”，点击聚会“进入点菜”回调传递正确 gatheringId，长中文标题可滚动到操作区。

```kotlin
@Test fun participantCannotSeeHostInviteOrManagement() {
    val gathering = Gathering(id="g1", hostId="host", kitchenId="k1", title="周末家庭聚餐",
        visibility="PRIVATE", status="ACTIVE", inviteCode="", startsAt="", endsAt="",
        members=listOf(GatheringMember("host","HOSTCODE","主人","HOST","ACTIVE"),
            GatheringMember("me","MECODE","我","PARTICIPANT","ACTIVE")))
    compose.setContent { EatTheme { GatheringDetailScreen(gathering, currentUserId="me",
        onBack={}, onEnter={}, onLeave={}, onEnd={}, onQr={}) } }
    compose.onNodeWithText("结束聚会").assertDoesNotExist()
    compose.onNodeWithText("邀请码", substring=true).assertDoesNotExist()
    compose.onNodeWithText("进入点菜").assertIsDisplayed()
}
```

- [x] **Step 2: 确认页面尚未定义而失败**

Run: `bash scripts/wsl-build.sh :app:testDebugUnitTest --tests '*Sl004ScreenTest'`

Expected: FAIL，ContactsScreen／GatheringDetailScreen 未解析。

- [x] **Step 3: 实现 stateIn、页面和导航**

SocialActions 与 Repository 一一对应：`search(publicCode)`、`sendRequest(publicCode)`、`accept(contactId)`、`reject(contactId)`、`createGathering(title,inviteeIds,visibility)`、`updateGathering(gatheringId,title,visibility)`、`join(inviteCode)`、`leave(gatheringId)`、`end(gatheringId)`、`refresh()`。SocialViewModel 在 ViewModel 中生成不可变状态，所有写动作捕获异常并更新 errorMessage：

```kotlin
@HiltViewModel
class SocialViewModel @Inject constructor(private val repository: SocialRepository) : ViewModel(), SocialActions {
    val state = repository.observe().stateIn(viewModelScope, SharingStarted.Eagerly, SocialUiState(isLoading = true))
    override fun sendRequest(publicCode: String) = viewModelScope.launch {
        runCatching { repository.sendRequest(publicCode) }
            .onFailure { repository.setTransientError(it.message ?: "联系人请求失败") }
    }
}
```

其余动作采用同一 launch／runCatching 模式，但分别调用已定义的 Repository 接口，错误文案使用“搜索失败”“加入聚会失败”“结束聚会失败”等具体文字。页面只用原生 Compose 组件：ContactsScreen 包含搜索框、待处理邀请和联系人列表；GatheringsScreen 包含创建、手动邀请码加入和聚会列表；GatheringDetailScreen 包含成员、范围、邀请操作、退出／结束和进入点菜。所有 LazyColumn key 使用服务端 ID，操作按钮最小高度 48 dp。

Destinations 将 Messages 改为 Contacts，新增 Gatherings 和 `GatheringDetail(gatheringId)`；BottomBar 第四项改为“联系人”和 Icons.Rounded.Contacts。MainActivity 注入 SocialViewModel 并将 socialState／socialActions 传给 EatApp。EatApp 注册三个页面，删除 MessagesScreen 引用；从详情进入点菜时调用：

```kotlin
appActions.enterGathering(gathering)
selectTop(AppDestination.Home)
```

AppRepository 使用私有选择类型，防止直接切换账号后沿用旧聚会：

```kotlin
private data class GatheringSelection(val cacheOwnerId: String, val gathering: Gathering)
private val activeGathering = MutableStateFlow<GatheringSelection?>(null)
```

`enterGathering` 以 currentScope().ownerId 写入 GatheringSelection；scopeFlow combine session、currentKitchenId、activeGathering，只有 selection.cacheOwnerId == session.userId 才产生 `AccountScope(session.userId, selection.gathering.kitchenId, selection.gathering.id)`，否则维持厨房。监听 session.userId 变化并清空旧选择，退出登录回 LegacyDemoScope。AppUiState 增加 `gatheringId: String = ""`、`activeGatheringTitle: String = ""`；`leaveGathering()` 清空选择。

- [x] **Step 4: 运行 UI 与导航回归**

Run: `bash scripts/wsl-build.sh :app:testDebugUnitTest --tests '*Sl004ScreenTest' --tests '*Sl003ScreenTest' --tests '*AuthGateTest'`

Expected: 新 4 项通过，SL-003 和认证导航无回归，无“消息”底部入口或聊天按钮。

- [x] **Step 5: 提交**

```bash
git add app/src/main/java/com/mashangkaifan/eat app/src/test/java/com/mashangkaifan/eat/feature/Sl004ScreenTest.kt
git commit -m "feat: add contacts and gatherings screens"
```

---
### Task 7: 聚会点菜、菜篮、订单与离线同步

**Files:** Modify `KitchenApi.kt`、`RemoteMappers.kt`、`OrderLocalStore.kt`、`OrderSyncProcessor.kt`、`AppRepository.kt`、`AppRepositoryWrites.kt`、`Models.kt`、`AppViewModel.kt`、`HomeScreen.kt`、`OrdersScreen.kt`、`AddRecipeScreen.kt`、`RecipeDetailScreen.kt`、`SocialEntities.kt`、`SocialDao.kt`；Create `GatheringOrderRepositoryTest.kt`；更新旧 Fake 和 Compose 测试。

**Interfaces:** `AppActions.refreshCurrentSource()` 替代页面中的 refreshKitchen；`submitOrder()` 签名不变。`KitchenApi` 新增 gatheringRecipes、gatheringOrders、submitGatheringBatch、bulkGatheringOrders。聚会菜谱使用独立 Room 缓存，绝不覆盖 HOST 厨房完整缓存。

- [x] **Step 1: 写五个失败数据／界面测试**

1. 同一 recipe 在厨房与聚会各有菜篮，提交聚会只清聚会菜篮；两个 SyncOperation 的唯一任务名不同。
2. Fake API 返回 A／B 两个主单，viewer 为 A；刷新后两个 Order.ownerId 分别为 A／B，ownerDisplayName 正确，本地 cacheOwnerId 都是 A。
3. 同步处理器在 gatheringId 非空时只调用 submitGatheringBatch，clientOpId 不变；成功只写该聚会订单，厨房订单数量不变。
4. 聚会全员订单列表显示两个下单人；HOST 显示管理按钮，PARTICIPANT 不显示；ENDED 时提交、加菜、再次点菜禁用。

核心来源测试（setUp 先在厨房与聚会缓存分别放入 shared-recipe，并先在厨房菜篮加入 1 份）：

```kotlin
@Test fun gatheringSubmissionDoesNotClearKitchenCartOrOrders() = runTest {
    repository.enterGathering(gathering("g1", "host-kitchen"))
    repository.addToCart("shared-recipe")
    assertTrue(repository.submitOrder())
    repository.drainSyncQueue()
    assertEquals(1, api.gatheringSubmitCount)
    assertEquals(0, api.kitchenSubmitCount)
    assertTrue(database.orderDao().observeCart("user-a", "host-kitchen", "g1").first().isEmpty())
    repository.leaveGathering()
    assertEquals(1, database.orderDao().observeCart("user-a", "host-kitchen", "").first().size)
}
```

5. 缓存隔离测试：HOST 厨房有 PRIVATE/HIDDEN 菜，聚会刷新只写 gathering_recipes；离开聚会后厨房完整列表仍存在，进入聚会只见 GATHERING/PUBLISHED。

- [x] **Step 2: 确认聚会 API 方法缺失而失败**

Run: `bash scripts/wsl-build.sh :app:testDebugUnitTest --tests '*GatheringOrderRepositoryTest'`

Expected: FAIL，gatheringRecipes／submitGatheringBatch 未解析。

- [x] **Step 3: 实现独立聚会缓存、来源刷新与同步路由**

使用 Task 4 已定义的 GatheringRecipeEntity、observeGatheringRecipes 和 replaceGatheringRecipes，payloadJson 只保存 ApiRecipe 的非敏感完整 DTO。AppRepository 按 scope 选择普通 RecipeDao 或 gathering_recipes Flow，JSON 解码失败时跳过单条并保留其他缓存，不建立可写内存副本。

KitchenApi 增加：

```kotlin
@GET("api/eat/gatherings/{gatheringId}/recipes")
suspend fun gatheringRecipes(@Header("Authorization") token: String, @Path("gatheringId") gatheringId: String): ApiRecipeList
@GET("api/eat/gatherings/{gatheringId}/orders")
suspend fun gatheringOrders(@Header("Authorization") token: String, @Path("gatheringId") gatheringId: String): ApiOrderList
@POST("api/eat/gatherings/{gatheringId}/order-batches")
suspend fun submitGatheringBatch(@Header("Authorization") token: String, @Path("gatheringId") gatheringId: String, @Body request: ApiBatchWrite): ApiOrder
@POST("api/eat/gatherings/{gatheringId}/orders/bulk")
suspend fun bulkGatheringOrders(@Header("Authorization") token: String, @Path("gatheringId") gatheringId: String, @Body request: ApiOrderBulkWrite): ApiOrderList
```

ApiOrder 增加默认空 gatheringId／ownerDisplayName；领域 Order 同样增加 `gatheringId: String = ""`、`ownerDisplayName: String = ""`，RemoteMappers 写入 submitterId、来源和显示名。refreshCurrentSource 在厨房来源执行原四请求；在聚会来源请求 gatheringRecipes、gatheringOrders，先网络成功后在一个 Room 事务替换当前 gathering 的菜谱和订单，分类从菜谱名称去重生成，只读派生状态不写业务表。AppUiState 增加 `canManageOrders` 与 `isSourceReadOnly`：厨房取 canManageKitchen，聚会取 selection.gathering.hostId == ownerId，ENDED 时只读。

submitOrder 的 SyncOperation 写完整 scope；OrderSyncProcessor 根据 gatheringId 选择提交端点，清篮、失败重试和新增数量保留继续使用同一 scope。状态、退菜、数量、删除、批量操作都在网络请求前捕获 scope，响应写回同一 scope，禁止响应后重新读取已切换的 currentScope。addToCart、updateCart、clearCart、repeatOrder 都从当前来源菜谱和 DAO 读取；ENDED 直接提示“聚会已结束，历史订单只读”，服务端仍复核。

HomeScreen 和 OrdersScreen 的 LaunchedEffect 使用 ownerId、kitchenId、gatheringId 并调用 refreshCurrentSource。OrdersScreen 管理条件改 canManageOrders，标题按来源为“厨房订单／聚会订单”，下单人显示 ownerDisplayName；Home 在聚会来源隐藏厨房菜谱管理入口，ENDED 隐藏加菜和提交操作。AddRecipeScreen 的公开范围增加“仅聚会（GATHERING）”，仅厨房创建者／管理员可保存；RecipeDetailScreen 增加对应中文映射，使 HOST 能在厨房管理页主动分享上架菜谱。

- [x] **Step 4: 运行聚会与全部 Android 回归**

Run: `bash scripts/wsl-build.sh :app:testDebugUnitTest`

Expected: 65/65 PASS；49 项旧测试无回归，新增迁移／社交／页面／聚会订单测试全部通过。

- [x] **Step 5: 提交**

```bash
git add app/src/main/java/com/mashangkaifan/eat/data app/src/main/java/com/mashangkaifan/eat/feature app/src/main/java/com/mashangkaifan/eat/ui app/src/test/java/com/mashangkaifan/eat app/schemas/7.json
git commit -m "feat: add gathering ordering on android"
```

---
### Task 8: 邀请二维码展示与扫码加入

**Files:** Create `InviteQr.kt`、`QrJoinDialog.kt`、`InviteQrTest.kt`；Modify `GatheringDetailScreen.kt`、`GatheringsScreen.kt`、`AndroidManifest.xml`、`app/build.gradle.kts`、`gradle/libs.versions.toml`。

**Interfaces:** `QrCodec.encode(content: String, size: Int = 512): ImageBitmap`；`QrCodec.decodeRgb(width: Int, height: Int, pixels: IntArray): String?`。二维码内容仅为 `EAT-GATHERING:<inviteCode>`，不包含手机号、用户 ID、令牌或后端地址。

- [x] **Step 1: 写两个失败 JVM 测试**

```kotlin
@Test fun inviteCodeRoundTripsThroughQrBitmap() {
    val bitmap = QrCodec.encode("EAT-GATHERING:ABCDEFGHJKLM", 256)
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.asAndroidBitmap().getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    assertEquals("EAT-GATHERING:ABCDEFGHJKLM", QrCodec.decodeRgb(bitmap.width, bitmap.height, pixels))
}

@Test fun invalidImageReturnsNullWithoutThrowing() {
    assertNull(QrCodec.decodeRgb(2, 2, intArrayOf(0, 0, 0, 0)))
    assertFailsWith<IllegalArgumentException> { QrCodec.encode("", 256) }
}
```

测试只证明编码／解码，不宣称摄像头或权限已验证。

- [x] **Step 2: 确认 QrCodec 不存在而失败**

Run: `bash scripts/wsl-build.sh :app:testDebugUnitTest --tests '*InviteQrTest'`

Expected: FAIL，QrCodec 未解析。

- [x] **Step 3: 添加固定依赖、编解码和 CameraX 页面**

版本目录只增加固定版本，不改 AGP／Kotlin／OkHttp：

```toml
cameraX = "1.4.2"
zxing = "3.5.4"
androidx-camera-core = { module = "androidx.camera:camera-core", version.ref = "cameraX" }
androidx-camera-camera2 = { module = "androidx.camera:camera-camera2", version.ref = "cameraX" }
androidx-camera-lifecycle = { module = "androidx.camera:camera-lifecycle", version.ref = "cameraX" }
androidx-camera-view = { module = "androidx.camera:camera-view", version.ref = "cameraX" }
zxing-core = { module = "com.google.zxing:core", version.ref = "zxing" }
```

在 app 模块加入五个 implementation，Manifest 增加 `<uses-permission android:name="android.permission.CAMERA" />`，不声明自动授予。QrCodec 使用 QRCodeWriter、RGBLuminanceSource、HybridBinarizer 和 MultiFormatReader；空白内容或尺寸小于 1 抛 IllegalArgumentException，NotFoundException／ChecksumException／FormatException 返回 null，不记录图像。

QrJoinDialog 使用 AndroidView 包裹 PreviewView，ProcessCameraProvider 绑定当前 LifecycleOwner、DEFAULT_BACK_CAMERA 和 ImageAnalysis。分析器按 rowStride 裁剪并复制 ImageProxy 的 Y plane，再交给 PlanarYUVLuminanceSource，成功解析且前缀匹配后停止分析并回调一次 12 位邀请码，finally 必须 `image.close()`。页面用 `rememberLauncherForActivityResult(RequestPermission())` 请求权限；拒绝时显示“未获得相机权限，可手动输入邀请码”，手动输入始终可用。成功回调只调用 SocialActions.join(inviteCode)，不在页面直接请求 Retrofit。

HOST 详情点击“邀请二维码”显示 QrCodec.encode 生成的 ImageBitmap 和复制邀请码按钮；非 HOST 不显示邀请码。二维码对话框提供关闭按钮，内容描述为“聚会邀请二维码”，扫描区按钮和关闭按钮均至少 48 dp。

- [x] **Step 4: 运行二维码、页面和构建回归**

Run: `bash scripts/wsl-build.sh :app:testDebugUnitTest --tests '*InviteQrTest' --tests '*Sl004ScreenTest' :app:assembleDebug`

Expected: 2 个二维码测试和页面测试通过，Debug APK 构建成功；真实相机仍标记未验证。

- [x] **Step 5: 提交**

```bash
git add gradle/libs.versions.toml app/build.gradle.kts app/src/main/AndroidManifest.xml app/src/main/java/com/mashangkaifan/eat/feature/gathering app/src/test/java/com/mashangkaifan/eat/feature/gathering/InviteQrTest.kt
git commit -m "feat: add gathering invite qr flow"
```

---
### Task 9: 全量回归、公开源码检查、CI 与交接

**Files:** Modify `docs/plans/SL-004-contacts-gatherings.md`、`docs/ARCHITECTURE.md`、`docs/VALIDATION.md`、`HANDOFF.md`；按需更新 `HANDOFF_BOOTSTRAP.md`，治理清单保持 5～8 个文件。

**Interfaces:** 最终业务验证必须绑定同一个代码提交；后续 `[skip ci]` 文档提交不得增加业务完成声明。

- [x] **Step 1: 运行格式、公开源码和完整后端测试**

```bash
cd /home/makaiqi/projects/EAT
python3 scripts/verify_public_source.py
git diff --check
bash scripts/backend-test.sh
```

Expected: 公开源码检查 PASS、diff 无空白错误、后端 33/33 PASS。重点核对 contacts／gatherings／gathering_members／orders 直接 API 无越权，测试日志无手机号明文、恢复码或完整令牌。

- [x] **Step 2: 运行完整 Android 测试、构建和 Lint**

```bash
bash scripts/wsl-build.sh :app:testDebugUnitTest :app:assembleDebug :app:bundleRelease :app:lintDebug :app:lintRelease
```

Expected: BUILD SUCCESSFUL，Android 67/67 PASS，Debug／Release Lint 均 0 错误。记录实际版本提示数量；CameraX／ZXing 提示不得成为盲目升级 AGP、Kotlin 或 OkHttp 的理由。Release AAB 仍只是构建验证产物。

- [x] **Step 3: 运行针对性权限与迁移回归，确认不是缓存假绿**

```bash
bash scripts/wsl-build.sh :app:testDebugUnitTest --rerun-tasks --tests '*MigrationTest' --tests '*GatheringOrderRepositoryTest' --tests '*SocialRepositoryTest' --tests '*Sl004ScreenTest'
cd backend/tests && python3 -m unittest test_slice_d_contacts_gatherings -v
```

Expected: 所有指定测试重新执行并通过；至少覆盖双账号联系人、三方聚会、A／B 独立菜篮与主单、全员订单可见、参与者越权、结束后只读、6→7 数据保留和厨房旧流程。

- [x] **Step 4: 推送功能分支并创建草稿 PR，不合并**

先核对 `git status --short --branch` 和公开源码边界，再执行：

```bash
git push -u origin feat/sl-004
gh pr create --draft --base feat/sl-003 --head feat/sl-004 --title "SL-004 contacts and gatherings" --body "Backend and Android implementation with permission, migration, ordering and offline-sync regression tests. Device validation remains separate."
```

Expected: push CI、push CodeQL、PR CI、PR Dependency review、PR CodeQL 均绑定同一业务代码提交并成功；记录实际运行 ID。不得自动合并到 `feat/sl-003` 或 `main`。

- [x] **Step 5: 更新真实验证记录和交接**

在 SL-004 计划勾选实际完成步骤，在 ARCHITECTURE 写明联系人／聚会／来源模型和权限边界，在 VALIDATION 分别记录源码、后端、JVM／Compose、APK、AAB、Lint、GitHub Checks。HANDOFF §一第一条件业务代码提交与结果，§二第一条件真机或 SL-005 决策，§三第一条保留未执行设备验证，§四加入本计划和实际关键源码。

```bash
python3 scripts/handoff.py --check --root /home/makaiqi/projects/EAT
git add docs/plans/SL-004-contacts-gatherings.md docs/ARCHITECTURE.md docs/VALIDATION.md HANDOFF.md HANDOFF_BOOTSTRAP.md
git commit -m "docs: record SL-004 validation and handoff [skip ci]"
```

Expected: `RESULT: ALL PASS`；若 HANDOFF_BOOTSTRAP.md 内容未变，提交前用 `git restore --staged HANDOFF_BOOTSTRAP.md` 移除空暂存。文档提交不能写成新增业务验证。

- [ ] **Step 6: 单独列出授权后的设备验收，不自动连接**

明确授权并连接后验证：两个真实账号联系人请求／确认；HOST 邀请 A、B 扫码加入；A／B 只看到允许的上架聚会菜谱；双方菜篮与多次批次独立；三方看到全部订单；参与者管理被拒；退出与结束后只读；断网重试、真实 WorkManager 调度、进程强制停止／重启、硬件 Keystore、摄像头权限拒绝、长中文和 TalkBack。设备断开立即停止，不重连、不清数据。

Expected: 每项分别记录实际结果；未授权或未完成时全部保留在 HANDOFF §三，不能由 CI 或 Robolectric 替代。

---

## 需求与测试对应表

| 需求基线 | 实现任务 | 必过证据 |
|---|---|---|
| 标识码搜索、对方确认、无聊天 | Task 1、5、6 | 联系人隐私／反向重复／接受拒绝测试；联系人 Compose 测试 |
| 联系人邀请与二维码加入 | Task 2、5、6、8 | 非联系人事务回滚、邀请码幂等加入、QR 往返测试、授权后真机扫码 |
| 聚会与厨房角色独立 | Task 2、4 | 每次加入／退出核对 kitchen_members 不变；Room 双来源测试 |
| 仅 HOST 上架且主动共享的聚会菜谱 | Task 3、7 | PRIVATE／HIDDEN／他人菜谱不可见或提交；厨房缓存不被聚会覆盖 |
| 每人独立菜篮、主单与多次批次 | Task 3、4、7 | A／B 主单与批次测试、同菜双来源菜篮、clientOpId 重放 |
| 聚会全员订单可见、HOST 管理 | Task 3、7 | 三方列表相同；参与者状态／退菜／数量／删除／批量越权拒绝 |
| 普通厨房成员仍只看自己 | Task 3、7、9 | 原 SL-003 21 项后端与 49 项 Android 回归全部通过 |
| 退出与结束后历史只读 | Task 2、3、6、7 | LEFT 读取拒绝、ENDED 全写路径 409、UI 只读状态 |
| 独立限流与隐私 | Task 1、2、9 | 搜索／加入 429 且登录桶独立；响应和日志无手机号／凭证 |
| 离线队列、迁移与真实恢复边界 | Task 4、7、9 | schema 7 迁移、双来源队列、旧 SyncQueue；真机缺口单独保留 |

## 完成定义

- 后端 33/33、Android 67/67、Debug APK、Release AAB、Debug／Release Lint 和公开源码检查均实际通过。
- 草稿 PR 的所有必需检查绑定同一业务代码提交并成功，未合并 main。
- 无价格、库存、聊天、厨房成员隐式变更或客户端自报权限。
- 文档与 HANDOFF 只写观察到的结果，真机、摄像头、硬件 Keystore、真实调度／重启和云部署未被冒充为完成。
