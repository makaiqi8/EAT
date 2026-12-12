# 会话交接文档（HANDOFF）

（截至 2026-12-13）

## 一、当前进展
- 最终业务合并提交 `55d2c236383d94b9c0781d5bac766786c1eb36d5` 已完成本地与 GitHub 验证：后端 33/33、Android 67/67，Debug APK、Release AAB、双 Lint、push／PR CI 与 CodeQL 全部成功。
- 草稿 PR `#11` 已创建且未合并；push CI `49001344591`、push CodeQL `49001344750`、PR CI `49001350732`、PR CodeQL `49001350739` 均成功，PR Dependency review 成功。
- 本机 Git 写认证已修复：EAT 仓库级 HTTPS＋Windows Git Credential Manager，实际 WSL push 成功；未改全局配置、账号密钥或部署密钥。本地与远端 `feat/sl-004` 已对齐。
- Android 系统备份已禁用，KSP 直接解析实际 Gradle 模块；聚会清篮来源回归通过。`main` 未修改。

## 二、下一步
- 第一件事是等待用户连接并明确授权本次安卓设备，然后用显式 `ANDROID_SERIAL` 和独立 ADB 端口执行 SL-004 真机验收；不得重连历史地址。
- 真机依次验证联系人确认、三方聚会、二维码、独立菜篮／批次、全员订单可见、HOST 管理、LEFT／ENDED、真实调度／重启、硬件 Keystore、摄像头权限与无障碍。
- 真机完成后按需求顺序进入 SL-005 发现灵感、生活分享、厨房日记与公开范围，不自动合并 PR 或 `main`。

## 三、验证缺口
- 最大缺口是真机未执行：项目隔离 ADB 端口 5038 当前设备列表为空，未安装启动、未操作设备数据，不能将 JVM／Compose／CI 结果称为设备验收。
- 真实摄像头／扫码、硬件 Keystore、真实 WorkManager 调度、网络退避、进程重启和 TalkBack 均未验证；本地后端不等于云部署。
- 公开发现、生活分享、厨房日记、回收站恢复、全实体冲突解决和生产发布属于后续工作。
- 可选 `tools/scrcpy-mcp` 的 70 条 Dependabot 告警仍未修复，不得称为已解决。

## 四、下次会话开始需补读
- `docs/plans/SL-004-contacts-gatherings.md`
- `docs/VALIDATION.md`
- `docs/CI_CD.md`
- `docs/PHONE_PREVIEW.md`
- `backend/tests/test_slice_d_contacts_gatherings.py`
- `app/src/test/java/com/mashangkaifan/eat/data/GatheringOrderRepositoryTest.kt`
- `app/src/test/java/com/mashangkaifan/eat/feature/Sl004ScreenTest.kt`
- `settings.gradle.kts`
- `scripts/gradle-with-download-retry.sh`
