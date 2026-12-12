# 会话交接文档（HANDOFF）

（截至 2026-12-12）

## 一、当前进展
- `feat/sl-003` 代码提交 `73b0057ade65a94b7ae1fec15e6ea881a9eb0289` 已完成本地与 GitHub 验证：后端 18/18、Android 37/37，Debug APK、Release AAB 与 Debug／Release Lint 成功，Lint 均 0 错误、21 条依赖版本提示。
- 分类管理页已支持列表、新建、重命名、上移／下移和删除；创建者／管理员可写，普通成员只读，服务端仍强制校验角色。
- 订单批次离线队列已接入 Room 4→5 `sync_operations`、WorkManager 2.12 唯一串行任务、网络约束、指数退避、最多 5 次尝试和服务端 `clientOpId` 幂等；成功后在同一 Room 事务写订单、标成功并清篮，失败保留菜篮。
- 本地队列测试覆盖先入队、成功清篮、重复 drain 不重复提交、失败保留／恢复与 5 次上限；分类测试覆盖新建、重命名、换向和删除。
- 代码提交的 push CI `48971994431`、push CodeQL `48971994421`、PR CI `48971999518`、PR CodeQL `48971999498` 全部成功，PR Dependency review 成功；草稿 PR `#10` 未合并。
- CI/CD 基线 `ed4cd48` 和草稿 PR `#1` 保持不合并；Secret Protection、Push protection、Dependency graph、Dependabot alerts 和 security updates 已启用。
- `main` 仍为 SL-002 基线 `9f6433239b6432541c4f38dd27c1a0c35d017bca`，未合并 CI/CD 或 SL-003 新工作。

## 二、下一步
- 后续优先在同一 `feat/sl-003` 主线下补齐菜谱详情完整字段及剩余交互，不把当前主块称为 SL-003 全部页面完成，也不为剩余工作机械拆多个子切片。
- 完善 `FAILED` 批次的界面重试入口和离线状态反馈；通用实体冲突解决不在当前完成范围内。
- 若推进真机验收，先获得用户明确授权并连接设备，再验证真实 WorkManager 调度、进程强制停止／重启、硬件 Keystore、双账号隔离、批次交互和视觉布局。
- 生产签名发布仍需受保护 `release` Environment 和上传密钥；不自动上传 Google Play，不合并 `main`。

## 三、验证缺口
- 后续仅文档的 `[skip ci]` 提交不新增业务验证；业务验证结论只对应代码提交 `73b0057`。
- 未连接安卓设备，未做安装启动、真实进程重启、硬件 Keystore、真实网络退避、屏幕视觉检查或真机交互。Robolectric 独立测试 Application 不能替代生产 Hilt Worker 注入与调度验收。
- 菜谱详情完整字段、`FAILED` 专门界面重试入口和全实体完整冲突解决尚未实现；本地后端不等于云部署。
- 未配置生产上传密钥，未执行真实 GitHub 签名 Draft Release 或 Play 上传；Release AAB 仅为构建验证产物。
- 可选 `tools/scrcpy-mcp` 仍有 70 条 Dependabot 告警（2 critical、20 high、42 moderate、6 low），未修复，不得称为已解决。

## 四、下次会话开始需补读
- `docs/plans/SL-003-kitchen-orders.md`
- `docs/VALIDATION.md`
- `app/src/main/java/com/mashangkaifan/eat/feature/categories/CategoryScreen.kt`
- `app/src/main/java/com/mashangkaifan/eat/data/AppRepository.kt`
- `app/src/main/java/com/mashangkaifan/eat/data/orders/OrderSyncScheduler.kt`
- `app/src/main/java/com/mashangkaifan/eat/data/orders/OrderSyncProcessor.kt`
- `app/src/main/java/com/mashangkaifan/eat/data/local/SyncOperationEntity.kt`
- `app/src/main/java/com/mashangkaifan/eat/data/local/Migrations.kt`
- `app/src/test/java/com/mashangkaifan/eat/data/SyncQueueTest.kt`
- `app/src/test/java/com/mashangkaifan/eat/data/CategoryRepositoryTest.kt`
- `backend/pb_hooks/eat_order_routes.pb.js`
- `backend/tests/test_slice_c_orders.py`
