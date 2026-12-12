# 会话交接文档（HANDOFF）

（截至 2026-12-12）

## 一、当前进展
- SL-003 主实施块已完成本地与 GitHub 验证：后端 18/18、Android 32/32 测试通过，Debug APK、Release AAB 与 Debug／Release Lint 成功，均 0 错误、16 条依赖版本提示；代码提交 `0ec21fd` 的 push／PR CI 和 CodeQL 全部通过，未继续拆成多个子切片。
- PocketBase 已加入菜谱分类、主单、订单批次和明细快照；支持连续加菜、`clientOpId` 幂等、事务回滚、创建者／管理员与成员权限、状态映射、退菜恢复、分类换向及非空删除保护，业务写接口使用原生独立限流桶。
- Android 已接入 Retrofit 数据层、Room 3→4 迁移和订单批次页面；提交后清篮、刷新去重、角色管理入口、接单／出餐／取消出餐／取消订单及退菜恢复均保留在数据层和服务端校验之下。
- CI/CD 基线提交 `ed4cd48` 的 push／PR CI 和 CodeQL 已全部通过；Dependency graph、Dependabot alerts 和 security updates 已启用，Secret Protection 与 Push protection 已启用。
- 当前工作分支为 `feat/sl-003`，基于 `ci/android-devops`；`main` 仍为 SL-002 基线 `9f64332`，未合并任何 CI/CD 或 SL-003 新工作。

## 二、下一步
- 第一件事：按同一主实施块思路补齐 SL-003 剩余页面与离线边界，不继续细分为多个子切片；代码提交 `0ec21fd` 的 push CI `48962406209`、push CodeQL `48962406229`、PR CI `48962410060`、PR CodeQL `48962410061` 均已通过，草稿 PR `#10` 不合并。
- 分类管理完整页面、菜谱详情完整字段和 WorkManager 唯一离线队列尚未实现；不得把当前远端订单功能称为完整离线同步或 SL-003 全部页面完成。
- 若推进到真机验收，先暂停并获得用户明确授权和设备连接，验证真实进程重启、硬件 Keystore、双账号订单隔离、批次交互与视觉布局。
- 生产签名发布仍需配置受保护 `release` Environment 和上传密钥；不自动上传 Google Play。

## 三、验证缺口
- 代码提交 `0ec21fd` 已完成 GitHub Checks；后续仅文档的 `[skip ci]` 提交不新增业务验证，真机与剩余页面缺口仍需单独处理。
- 未连接安卓设备，未做真实进程重启、硬件 Keystore、屏幕视觉检查或真机交互；本地 JVM 与后端集成测试不能替代设备验收。
- 未实现完整分类管理页和 WorkManager 离线队列；远端菜谱目前增量 upsert，未声明完整离线冲突解决。
- 未配置生产上传密钥，未执行真实 GitHub 签名 Draft Release 或 Play 上传。
- 可选 `tools/scrcpy-mcp` 仍有 70 条 Dependabot 告警（2 critical、20 high、42 moderate、6 low），修复 PR 未合并；未把告警称为已解决。

## 四、下次会话开始需补读
- `docs/plans/SL-003-kitchen-orders.md`
- `backend/pb_hooks/eat_order_routes.pb.js`
- `backend/pb_migrations/1765591200_slice_c_orders.pb.js`
- `backend/tests/test_slice_c_orders.py`
- `app/src/main/java/com/mashangkaifan/eat/data/orders/KitchenApi.kt`
- `app/src/main/java/com/mashangkaifan/eat/data/AppRepository.kt`
- `app/src/test/java/com/mashangkaifan/eat/data/SharedOrderRepositoryTest.kt`
- `app/src/main/java/com/mashangkaifan/eat/data/local/Migrations.kt`
