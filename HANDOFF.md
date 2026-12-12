# 会话交接文档（HANDOFF）

（截至 2026-12-12）

## 一、当前进展
- `feat/sl-004` 业务代码提交 `d22982d3a3c0b465344e38fdaa963a53848bd2be` 已完成本地验证：后端 33/33、Android 67/67，Debug APK、Release AAB 与 Debug／Release Lint 成功，均 0 错误、23 条版本提示。
- SL-004 联系人、聚会、邀请码／二维码加入、独立菜篮与批次、多方订单可见、HOST 管理、LEFT／ENDED 只读、Room 7 和离线同步均已实现；原 SL-003 测试无回归。
- 本地验证证据见 `docs/VALIDATION.md`；公开源码检查通过，业务提交未合并 `main`。
- 远端推送被 GitHub 私钥认证阻断，未创建草稿 PR，未执行远端 CI／CodeQL；不能把本地结果称为 GitHub 验证。

## 二、下一步
- 第一件事是恢复仓库推送权限，推送本地 `feat/sl-004` 并对 `d22982d3a3c0b465344e38fdaa963a53848bd2be` 创建草稿 PR、等待 push／PR CI 与 CodeQL；不得改写本地历史或合并 `main`。
- 远端检查完成后，按需求顺序进入 SL-005 发现灵感、生活分享、厨房日记与公开范围；开始前先复核真机缺口。
- 若进行真机验收，先获得用户明确授权并连接设备，验证双账号联系人、三方聚会、二维码、独立菜篮／批次、订单权限、真实调度／重启、硬件 Keystore 和无障碍。

## 三、验证缺口
- 最大缺口是远端交付未完成：WSL／Windows 均无可用 GitHub 私钥或 gh，分支未推送，草稿 PR 与所有远端检查未执行；本地业务验证只对应 `d22982d3a3c0b465344e38fdaa963a53848bd2be`。
- 未连接安卓设备，未做安装启动、视觉检查、真实摄像头／扫码、硬件 Keystore、真实 WorkManager 调度、网络退避、进程重启或 TalkBack。
- 公开发现、生活分享、厨房日记、回收站恢复、全实体冲突解决和生产发布属于后续工作；本地后端不等于云部署。
- 可选 `tools/scrcpy-mcp` 的 70 条 Dependabot 告警仍未修复，不得称为已解决。

## 四、下次会话开始需补读
- `docs/plans/SL-004-contacts-gatherings.md`
- `docs/VALIDATION.md`
- `backend/tests/test_slice_d_contacts_gatherings.py`
- `backend/pb_hooks/eat_contact_routes.pb.js`
- `backend/pb_hooks/eat_gathering_routes.pb.js`
- `backend/pb_hooks/eat_gathering_order_routes.pb.js`
- `app/src/main/java/com/mashangkaifan/eat/data/social/SocialRepository.kt`
- `app/src/main/java/com/mashangkaifan/eat/data/AppRepository.kt`
- `app/src/main/java/com/mashangkaifan/eat/data/orders/OrderSyncProcessor.kt`
- `app/src/test/java/com/mashangkaifan/eat/data/GatheringOrderRepositoryTest.kt`
- `app/src/test/java/com/mashangkaifan/eat/feature/Sl004ScreenTest.kt`
- `app/src/test/java/com/mashangkaifan/eat/feature/gathering/InviteQrTest.kt`
