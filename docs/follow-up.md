# 后续功能

- 2026-12-11：已接入 Shizuku 授权和 UserService 采集，支持 Root / ADB 能力区分；验证记录见 `local-validation.md`。普通采集与可选增强备份现已分开判断状态，ADB 无法读取原始 Root 目录时只影响增强备份。

## 普通采集与增强备份

- 普通统计以系统 UsageStats / UsageEvents 和使用情况访问权限为基础，新增关闭增强备份选项，新安装默认关闭。普通采集结果与可选增强备份结果分别记录；增强失败不影响普通数据完整性与连续后台游标。
- 用户允许尝试 LSPosed 或 Magisk 模块。已确认手机安装 Vector（支持 Android 17），本轮选择 Magisk/KernelSU 兼容的独立备份模块并在 KernelSU 安装验收，不依赖系统服务 hook。LSPosed 实现尚未开发。
- 独立模块在后台异步保存快照，代码在 `module/`；既有 Shizuku 和 App Root 增强方式仍作为独立选择。普通统计使用 App 的 Usage API，模块归档不会自动并入 Tracker ZIP 或 NAS。
- 用户明确要求：额外备份文件不存放在根目录/根分区，避免占满系统空间。不得把批量归档写入 `/`、`/system` 或模块安装目录。当前归档已写在 Tracker 的 `filesDir/raw/android`，临时文件在 `filesDir/pending`，属于 `/data` 用户数据分区。
- 模块已将备份保存至 `Documents/ScreenTime/EnhancedBackup`，按 SHA-256 硬链接去重，默认 1 GiB 预算和 1 GiB 最低剩余空间，达到限制时暂停，保留历史。通过系统目录选择器自选位置仍为后续功能；模拟共享存储 `/sdcard` 与 `/data` 通常共用容量，换路径不等于增加空间。
