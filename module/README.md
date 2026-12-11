# 独立增强备份模块

可由 Magisk / KernelSU 管理器安装的无挂载模块。已在 KernelSU 3.0.0 / Android 17 实机安装并手动启动验收。Magisk 为兼容目标，尚未实机验证；不支持 Recovery 安装。

## 安装和运行

```powershell
python scripts/build_module.py
```

将 `module/build/screentime-enhanced-backup-v0.1.0.zip` 复制到手机，在管理器中安装并启用。首次安装后需重启，让管理器启用开机脚本和动作按钮。脚本等待系统启动且主用户完成首次解锁，然后立即备份，之后每小时一次。动作按钮执行一次备份。

已完成 KernelSU 重启后验收：正式模块目录的 worker 自动运行，主用户解锁后自动生成完整快照，取回电脑后的大小、SHA-256 和 tar 可读性校验通过。此次检查没有手动启动 worker 或触发快照。小时级循环与长时间运行仍需后续观察。

无需启用 LSPosed/Vector hook，无 `/system` 挂载、系统属性修改或 SELinux 放宽规则。手机已有 Vector，但本轮选择不依赖系统内部 hook 点的独立备份路径。

## 保存位置和容量

- 用户可见路径：`Documents/ScreenTime/EnhancedBackup`。
- 实际落盘路径：`/data/media/0/Documents/ScreenTime/EnhancedBackup`，属于 `/data` 用户数据分区。当前仅支持主用户 0。
- 模块目录仅放代码；`/data/adb/screentime-enhanced-backup` 仅保存进程 ID、锁和运行日志等少量状态。归档不会写入 `/`、`/system` 或模块安装目录。
- 默认总预算 1 GiB，数据卷可用空间必须大于 1 GiB；达到限制返回暂停状态。payload 另设保守文件大小限制与 60 秒命令超时，避免单次输出无界增长。
- `.objects` 按 SHA-256 保存内容；快照目录以硬链接引用相同内容，不重复占用相同文件的数据块。快照清单和源错误分别保留。
- 失败或被中断的暂存证据保留并计入预算，不自动删除已有快照。用户手动腾出空间后可再次执行。卸载模块不会删除 Documents 中的备份。
- `latest-status.json` 显示最近 complete / incomplete / paused 状态。`low_space` 与 `backup_budget` 表示暂停原因。

测试和一次性运行可通过 `SCREENTIME_MIN_FREE_KB`、`SCREENTIME_MAX_BACKUP_KB` 设置正整数 KiB 限额。后台任务默认使用固定限额。仅允许输出到上述备份目录及其子目录，并拒绝目录祖先中的符号链接。

## 归档与验证

每个 UUID 目录包含 `manifest.json`、`root-usagestats.tar` 和 `dumpsys-usagestats.txt`。失败时额外保留错误文本，并将状态标为 incomplete。原始源是活动文件的尽力快照，不是事务一致性备份，也不能恢复系统已经清除的历史。

把单个 UUID 目录完整复制到电脑后执行：

```powershell
python scripts/verify_module_backup.py <快照目录>
```

它校验源文件大小、SHA-256、清单覆盖及完整 tar 可读性，不打印使用内容。模块归档 `kind=enhanced_backup` 是独立格式，尚未实现与 Tracker 设备身份的关联和 NAS 自动导入；普通统计仍使用 Tracker 的 Usage API ZIP。

连接已授权 Root 的测试手机后可运行 `python scripts/test_module_device.py`。测试在备份目录下创建独立验收子目录并保留证据，覆盖正常快照、空间暂停、预算暂停、不可覆盖与内容去重、系统分区和符号链接拒绝、共享存储可读性。

管理器中停用或移除模块后，已启动的 worker 在下一次分钟级检查退出；已有备份保留。
