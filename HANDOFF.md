# 会话交接文档（HANDOFF）

（截至 2026-12-12）

## 一、当前进展
- SL-002 切片 A～D 及限流加固已完成本地验证：后端 13/13、Android 30/30 测试通过，APK 与 Lint 构建成功，Lint 0 错误、16 条依赖版本提示；真机验收仍待设备连接与明确授权。
- 新增 PocketBase 原生限流：注册 5 次／10 分钟、登录 10 次／10 分钟、恢复码兑换与官方确认重置各 5 次／15 分钟，按路径与 IP 分桶；已验证 429 及注册／登录／找回独立桶。
- 服务端受控厨房／成员／菜谱命令已验证创建者、管理员、成员和局外人权限；Android 全部业务 DAO 使用 `ownerId + kitchenId`，Room schema 3 已删除价格列并通过 2→3 迁移测试，五 Tab 只展示当前账号数据。
- 当前 Debug APK 为 `deliverables/EAT-debug.apk`，SHA-256 `1b2c36b784aaa40bfbcd73f77824a6304ebb4a18a9a51c42a05f4d0fc0345c1a`，Debug 签名验证通过。
- 当前源码包为 `deliverables/EAT-source.zip`，条目数以实际交付清单为准，ZIP CRC 与排除项检查通过，已注册为 Android 源码交付物；最终哈希以 `deliverables/SHA256SUMS.txt` 为准。

## 二、下一步
- 第一件事：进入 SL-003 厨房、菜谱、分类与核心订单批次，先写最小实施计划和权限／事务测试，不把当前本地订单演示称为共享订单或生产同步；联系人搜索与后续业务接口需分别补限流。
- 后续打包继续使用 `bash scripts/package-deliverables.sh`，并在交付前复核 `deliverables/SHA256SUMS.txt`、ZIP 排除项和 `python3 scripts/handoff.py --check --root /home/makaiqi/projects/EAT`。
- 若推进到必须真机的验收环节，按用户要求先暂停并明确告知；设备仍保持断开，不自动重连。届时验证硬件 Keystore、真实进程重启、双账号与 SL-001 重启缺口。

## 三、验证缺口
- 最大缺口：未连接安卓设备，未做真实进程重启、硬件 Keystore、屏幕截图视觉检查或真机交互；30 项 JVM 测试与 13 项后端测试不能替代设备验收。
- 无短信意味着手机号所有权未核验；恢复码中途进程死亡后的补领流程仍未覆盖。限流为本地开发阈值，生产代理行为和客户端分布仍需部署前复核。
- 多厨房创建／加入的完整 Android 流程、共享订单批次、聚会、联系人、离线同步与 SL-003 后续业务未实施；本地后端不等于云部署或生产认证。
- 项目不是 Git 仓库，交接时效的 Git 检查只能未核验；不得伪造提交、提交时间或差异。

## 四、下次会话开始需补读
- `docs/plans/SL-002A-auth-rate-limit.md`
- `backend/pb_hooks/eat_rate_limits.pb.js`
- `backend/tests/test_slice_a.py`
- `scripts/package-deliverables.sh`
- `scripts/package_deliverables.py`
- `deliverables/SHA256SUMS.txt`
- `app/src/main/java/com/mashangkaifan/eat/data/AppRepository.kt`
- `app/src/main/java/com/mashangkaifan/eat/data/local/Migrations.kt`
