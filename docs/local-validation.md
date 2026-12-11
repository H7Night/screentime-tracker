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
- 当时 Shizuku 授权列为后续功能，后续实现与验收见下节。

## 2026-12-11 Shizuku 功能验收

- 已增加 Root / Shizuku 采集方式选择、持久化、授权请求与结果回调、连接/断开监听及回到前台刷新。当前手机已授权 Shizuku，选用 Shizuku 采集。
- 使用 Shizuku API / Provider 13.1.5 和 AIDL UserService；只提供固定源采集，通过调用者打开的文件描述符回写归档，不接受任意命令或输出路径。后台采集读取同一设置，不自动切回 Root。
- 安装前通过 `run-as` 备份应用数据至被忽略的 `exports/pre-shizuku-app-backup.tar`，使用 `adb install -r` 覆盖安装。复核安装前的 40 个原始归档文件字节不变、设备 UUID 不变；没有卸载应用。
- 新增权限边界单元测试，首次因缺少新实现而编译失败，完成实现后共 12 项单元测试通过；构建和 lint 通过，lint 为 0 错误、29 条提示。
- 未授权实机用例单独运行通过（原始 instrumentation 状态码 0，未跳过）：保留 Usage API 证据，Root 快照和 dumpsys 错误写入清单，批次 incomplete，游标不变，不回退 Root。
- 用户通过真实授权弹窗允许后，Root 模式 Shizuku 实机用例通过：连续两次采集、五源归档、ZIP 导出、原始归档校验均成功。原有 4 项实机测试通过，Root 专属用例显式选择 Root 并恢复原设置。
- `exports/shizuku-acceptance.zip` 独立校验为 complete、5 个源文件、990 条事件。导入本地 service 后，总计 3 个批次、396 段会话，与 AW 的 396 条事件逐条一致，4 份 CSV 汇总及归档/回执哈希通过核对。
- 首页实际点击「立即采集」，显示 Complete；重启应用后仍显示 Shizuku 已授权 · Root。
- 另用 `app_process` 在真实 ADB shell UID 2000 下运行测试 APK 中的 `ShellCaptureProbe`：同一采集服务成功生成 dumpsys，拒绝 Root 原始快照，未回退 Root。该项验证实际 OS 权限与输出文件描述符；未重启全局 Shizuku 为 ADB 模式，故不等同于 ADB 模式 Shizuku 的完整绑定验收。
- Shizuku 授权/未授权两项 instrumentation 用例需要不同前置状态，按方法单独执行；不满足前置状态时跳过。不能将一次整类运行的结果当作两种状态均已验证。

### 本轮发现与处理的问题

1. Build Tools 35.0.0 的 Windows AIDL 生成器未转义注释中的路径，`C:\Users\user` 中的反斜杠导致 Java 报非法 Unicode 转义。切换至 36.0.0，清理并重建成功。此前一次增量 Kotlin 编译还出现未修改 UI 组件无法解析，完整重编译后消失。
2. 初版每个数据源结束直接销毁 UserService，旧连接的 Binder death 回调干扰下一次连接，产生 `Shizuku disconnected`；真实采集测试因此失败。改为在主线程先解绑并清除 SDK 连接登记，再销毁远端服务；连续数据源与连续批次测试通过。
3. Shizuku 的 ADB 身份没有 Root 原始目录读取能力。按实际能力保留源错误和 incomplete 状态，不把授权成功等同于完整采集。
4. AW 的 Uncategorized 为未命中分类规则：当前导入事件使用 Android 包名作为 `app`、空 `title`，本机未配置自定义类别。应在 AW 分类设置中按包名配置规则，保留原始事件，不删除未分类记录。本轮没有修改用户分类偏好。
