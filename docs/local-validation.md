# 本机验收记录

日期：2026-12-10。设备：PLK110 / Android 17 / API 37，KernelSU Root。

## 已验证

- Gradle 8.13：`testDebugUnitTest lintDebug assembleDebug` 成功。
- 单元测试 8 项通过，覆盖归档完整性、路径安全、不可覆盖批次、范围验证，以及后台游标不能跳过离线空窗。
- lint：0 错误、20 条提示，主要为固定依赖版本更新、目标 SDK 36 及 SharedPreferences KTX 建议；未屏蔽规则。
- 安装最终调试 APK 后，AndroidJUnitRunner 实机测试 4 项全部通过：界面重建、Root 不可用时的导出兼容路径、缺少 Usage Access 时的部分批次与游标保护、两次完整 Root 采集与导出。
- 首次 Root 被拒绝的批次记录为 incomplete；用户在 KernelSU 授权 App 后完整采集成功。ADB Root 与 App Root 独立验证。
- 从「批次」页点击导出，通过 Android 系统文件选择器保存至 Download，界面显示 Export completed。
- 将该 ZIP 复制到电脑，`python scripts/verify_export.py exports/ui-export.zip` 返回 `Verified: status=complete, files=5, events=973`。
- ZIP 包含五个源文件及 manifest。逐文件长度、SHA-256、JSON/JSONL、事件查询范围、tar 可读性均通过独立脚本校验。
- Root tar 含 17 个普通文件。可读桶文件名中的时间戳范围为 2026-11-28 至 2026-12-09（UTC）；这只是桶文件名证据，不代表该范围内每一天都有完整事件，更不保证系统已删除历史可恢复。
- 已确认真实 ZIP、截图、需求原文、设备数据、本机 SDK 配置被 Git 忽略。

## 验收注意

首次界面重建测试因设备锁屏停在 STOPPED；解锁后重跑全部四项测试通过。执行界面测试时需保持解锁。

实机测试会保留真实测试批次，其中包括故意拒绝 Usage Access 生成的 incomplete 批次；不会自动删除证据。

后台调度已接入 WorkManager，但未进行多日续航与后台保活验证。Root 快照是活动文件的尽力复制，不是事务快照。历史校验耗时随批次数量增长。

当前阶段未连接 NAS、未验证 WebDAV、未生成 ActivityWatch 会话事件。APK 为本机调试签名。

## 本机文件（不进入 Git）

- `exports/ui-export.zip`：通过界面与系统文件选择器导出的完整批次。
- `exports/acceptance.zip`：实机自动验收生成的完整批次。
- `app/build/outputs/apk/debug/app-debug.apk`：含自适应图标的安装包。

## 2026-12-11 联调复验

- `testDebugUnitTest lintDebug assembleDebug` 成功。
- `connectedDebugAndroidTest` 首次运行 4 项通过，但默认测试清理自动卸载应用并清除应用本地数据。已在 README 的命令加入保留安装参数；实机测试前仍需自行备份已有数据。
- 重新安装后需重新允许 KernelSU Root。未授权时 3 项通过，完整 Root 采集测试失败；重新授权并通过 ADB 直接运行 instrumentation 后，4 项全部通过，应用与导出文件保留。
- 新导出 `exports/flow-fresh.zip` 独立校验通过：complete、5 个源文件、980 条事件。
- 使用 screentime-service 本地接收目录进行离线联调，修复服务端对 Tracker `bytes` 字段的兼容；原始清单不改写。覆盖归档、回执、SQLite 清洗、ActivityWatch 发布与 CSV，WebDAV 和上传未测试。
- `exports/flow-acceptance.zip` 为本轮测试前从手机取回的完整样本，独立校验为 5 个文件、1040 条事件。本轮真实数据仅留本机，不提交。
- Shizuku 授权列为后续功能，尚未实现。
