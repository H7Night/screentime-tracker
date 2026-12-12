# ScreenTime Tracker — Android

Android 系统使用数据采集器。此仓库包含 Android App 和可选增强备份模块；NAS 服务位于独立仓库。

当前实现支持 UsageStats / UsageEvents 采集、Root 原始备份、不可覆盖的本地批次、SHA-256 清单、ZIP 导出、设备身份恢复、定期采集，以及带 CA 固定和回执校验的 HTTPS WebDAV 上传。WebDAV 地址、账号、密码与 CA 会保存在应用私有存储；默认可手动上传，也可选择 15 / 30 / 60 / 120 分钟定时同步。后台采集间隔同样可选 15 / 30 / 60 / 120 分钟；定时同步会先探测 NAS 主机端口，能连接时才上传尚未归档的完整批次。

## Shizuku 授权

普通采集仅需系统使用情况访问权限，新安装默认关闭增强备份；已有安装保留原设置。在「设置 → 增强备份（可选）」选择 Shizuku，先在 Shizuku 管理器启动服务，再点击「授权 / 检查 Shizuku」并允许本应用。首页显示当前连接、授权和 Root / ADB 身份；选择会保存，手动和后台增强备份均使用这一方式，不自动切回 Root。

关闭增强备份时，普通归档包含使用事件、使用时长和包名映射三个源文件。Shizuku 以 Root 身份启动时可额外保存原始快照和 dumpsys；以 ADB 身份启动时无法读取 Root 原始目录。增强失败会记录错误和 `enhanced_backup_status: incomplete`，不影响普通采集的完整状态和连续后台采集游标；普通数据源失败仍会产生 incomplete 批次。

新清单的 `status` / `collection_status` 表示普通采集结果，`enhanced_backup_status` 单独记录 disabled / complete / incomplete；`privilege_backend` 为 none / root / shizuku，`source_errors` 保留所有源错误。旧归档保持原状态，不改写历史证据。Shizuku UserService 只提供固定的 tar / dumpsys 采集，数据通过文件描述符写回本应用，不开放任意命令执行。

## Magisk / KernelSU 增强备份模块

模块独立运行，无需授予 Tracker Root。每小时和管理器动作按钮可生成原始 UsageStats + dumpsys 快照，保存在用户可见的 `Documents/ScreenTime/EnhancedBackup`，不会把归档写入根分区或模块安装目录。默认备份预算 1 GiB、最低剩余空间 1 GiB，内容相同的文件以硬链接去重；达到限制时暂停，不自动删除历史文件。

构建：`python scripts/build_module.py`。安装包：`module/build/screentime-enhanced-backup-v0.1.0.zip`。在 Magisk / KernelSU 管理器中安装。KernelSU 已通过实机安装和重启自启验收；Magisk 未做实机验证。启用该独立模块时，可以将 App 内增强备份设为关闭，避免重复保存。

详见[模块说明](module/README.md)。模块归档是独立的增强备份格式，不是 Tracker 普通使用数据 ZIP，当前不自动导入 NAS 或 AW。

设计见 [Android 设计方案](docs/superpowers/specs/2026-12-10-android-collector-design.md)。

## 数据与隐私

真实设备数据、导出包、凭据、签名密钥和本机配置不得提交。原始需求文件保留在本机，不进入公开仓库。

## 使用

1. 安装调试 APK，在系统设置允许使用情况访问权限；普通采集无需 Root。需要增强备份时再选择模块、Shizuku 或 App Root 方式。
2. 在「采集」页输入起止日期，执行采集。结束日期包含当天，使用手机时区。
3. 在「数据」页的批次列表确认完整性，点击「导出 ZIP」，通过系统文件选择器保存。
4. 在「设置」的 WebDAV 区保存地址、账号、密码和 NAS CA，点击「保存连接」；「上传最近批次」会先探测 NAS 主机端口，再上传并等待回执。打开「自动同步」并选择 15 / 30 / 60 / 120 分钟，可在能连接 NAS 时自动补传尚未归档的批次。
5. 将 ZIP 复制到电脑，执行 `python scripts/verify_export.py <导出包.zip>` 独立校验。

修改设备名称不改变 UUID；重装或清除数据前请先导出设备身份，之后只恢复本机自己的身份。

界面分为首页、数据、记录、设置四个入口。首页可立即采集当天数据；日期范围采集位于数据页，设备名称和身份管理位于设置页。数据概况展示真实批次、最近完整批次的事件数量与归档占用。

## 构建与验证

需要 JDK 17+、Android SDK 36、Build Tools 36.0.0。将本机 SDK 路径配置到不提交的 `local.properties`。

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
.\gradlew.bat connectedDebugAndroidTest '-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true'
```

实机测试需要已连接且已解锁的 Root 设备、App Root 授权与 Usage Access 权限。保留上述参数以免测试结束自动卸载应用并清除本地数据。测试会创建真实批次及本地 ZIP，并临时关闭再恢复本 App 的 Usage Access 以验证拒绝权限场景。

调试 APK：`app/build/outputs/apk/debug/app-debug.apk`。调试签名用于本机验证，未配置发布签名。

## 实现范围

- Kotlin / Jetpack Compose / Material 3，采用自有 Line 主题。
- Room 保存批次、采集游标与操作日志；libsu 执行 Root 操作。
- WorkManager 定期采集与可选定时同步；OkHttp 执行 WebDAV 上传。
- 后台采集间隔可选 15 / 30 / 60 / 120 分钟，Android 可能延迟；关闭自动采集不会删除已有数据。
- WebDAV 默认手动上传；开启定时同步后，只在配置的主机端口可连接时上传尚未归档的完整批次；上传成功的回执哈希被 NAS 与 App 双向校验。
- WebDAV 凭据保存在应用私有 SharedPreferences，开启 CA 固定后证书副本保存在应用私有目录；系统备份已关闭。
- 失败或不完整批次保留证据；只有连续的普通采集完整后台批次推进后台游标，增强备份状态独立记录，手动补采不跳过离线空窗。
- Root 快照和 dumpsys 保存仍可读的系统历史，日期过滤仅用于 Usage API；系统已清理的历史无法恢复。
- 原始归档不自动删除；长期运行需手动管理存储空间。恢复时会校验历史文件，耗时随归档增长。
- 不生成会话分析、ActivityWatch 事件或 NAS 端程序。

字体授权见 `third_party/fonts/`。应用自带紫色统计线条自适应图标，支持 Android 13+ 主题图标。

## 共享开发签名

在受信任的开发机上，把同一份 Android Dev keystore 放在私有目录，并通过 `SCREENTIME_DEV_KEYSTORE` 指定其本地路径。该配置沿用 Android 的 debug key 约定，适用于调试包。换机器前用 `apksigner verify --print-certs` 比对 APK 的签名证书 SHA-256。keystore 通过私有通道分发，Git 仓库只保留构建配置。
