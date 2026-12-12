# 会话交接文档（HANDOFF）

（截至 2026-12-12）

## 一、当前进展
- `feat/sl-003` 代码提交 `dcbf137f71abe5cfe580034aa82bda5ddf83bf90` 已完成本地与 GitHub 验证：后端 21/21、Android 49/49，Debug APK、Release AAB 与 Debug／Release Lint 成功，均 0 错误、21 条版本提示。
- SL-003 计划内剩余功能已一次性补齐：完整菜谱新增／编辑／详情、排序、上下架、软删除、批量管理和销量；字段包含封面 URL、标签、食材用量、步骤、多规格、烹饪信息、营养成分、公开范围和必点标记。
- 必点菜自动加入菜篮，普通成员不可移除，服务端提交时复核；创建者／管理员可调整。
- 订单明细支持数量调整、退菜／恢复和删除；订单支持时间／用户排序、状态与“我下单的”筛选，以及批量完成、取消、取消出餐和软删除。
- 离线队列新增 `FAILED` 菜篮重试、待同步／失败防重复提交及同步期间新增数量保留；重试使用同一 `clientOpId`。
- Room 已升级 schema 6，PocketBase 已加入对应字段迁移；完整菜谱、权限、事务、销量、迁移和 Compose 行为均有新增测试。
- 代码提交的 push CI `48978923358`、push CodeQL `48978923412`、PR CI `48978928217`、PR CodeQL `48978928225` 全部成功，PR Dependency review 成功；草稿 PR `#10` 未合并。
- `main` 仍为 SL-002 基线 `9f6433239b6432541c4f38dd27c1a0c35d017bca`，CI/CD 与 SL-003 均未合并。

## 二、下一步
- SL-003 计划内功能已收尾；下一阶段按需求顺序进入 SL-004 联系人、聚会及多方订单可见性，开始前先复核本切片文档和真机缺口，不机械拆分子切片。
- 若进行 SL-003 真机验收，先获得用户明确授权并连接设备，验证完整菜谱表单滚动与长中文、订单批量操作、离线重试、真实 WorkManager 调度、进程重启和硬件 Keystore。
- 生产发布仍需受保护 `release` Environment、上传密钥及人工审核；不自动上传 Google Play，不合并 `main`。

## 三、验证缺口
- 后续仅文档的 `[skip ci]` 提交不新增业务验证；业务验证结论只对应代码提交 `dcbf137`。
- 未连接安卓设备，未做安装启动、视觉检查、真实进程重启、硬件 Keystore、真实网络退避或真机交互。JVM／Compose 测试不能替代设备验收。
- 联系人、聚会、公开发现、回收站恢复页面、全实体冲突解决和生产发布属于后续工作；本地后端不等于云部署。
- 未配置生产上传密钥，未执行真实 GitHub 签名 Draft Release 或 Play 上传；Release AAB 仅为构建验证产物。
- 可选 `tools/scrcpy-mcp` 仍有 70 条 Dependabot 告警（2 critical、20 high、42 moderate、6 low），未修复，不得称为已解决。

## 四、下次会话开始需补读
- `docs/plans/SL-003-kitchen-orders.md`
- `docs/VALIDATION.md`
- `app/src/main/java/com/mashangkaifan/eat/feature/recipe/AddRecipeScreen.kt`
- `app/src/main/java/com/mashangkaifan/eat/feature/recipe/RecipeDetailScreen.kt`
- `app/src/main/java/com/mashangkaifan/eat/feature/recipe/RecipeManagementScreen.kt`
- `app/src/main/java/com/mashangkaifan/eat/feature/orders/OrdersScreen.kt`
- `app/src/main/java/com/mashangkaifan/eat/feature/cart/CartScreen.kt`
- `app/src/main/java/com/mashangkaifan/eat/data/AppRepository.kt`
- `app/src/main/java/com/mashangkaifan/eat/data/orders/KitchenApi.kt`
- `app/src/main/java/com/mashangkaifan/eat/data/orders/OrderSyncProcessor.kt`
- `app/src/test/java/com/mashangkaifan/eat/data/RecipeCompletionTest.kt`
- `app/src/test/java/com/mashangkaifan/eat/data/OrderManagementTest.kt`
- `app/src/test/java/com/mashangkaifan/eat/data/SyncQueueTest.kt`
- `backend/pb_hooks/eat_recipe_utils.js`
- `backend/pb_hooks/eat_sl003_completion.pb.js`
- `backend/pb_migrations/1765598400_sl003_completion.pb.js`
- `backend/tests/test_slice_c_orders.py`
