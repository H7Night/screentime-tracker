# ScreenTime Tracker — Android

Android 系统使用数据采集器。此仓库只包含 Android App；不开发 NAS 服务。

当前阶段：设计与设备可行性核查。首个里程碑为 Root 原始备份、UsageStats / UsageEvents 采集、本地批次存储和电脑导出验证。

设计见 [Android 设计方案](docs/superpowers/specs/2026-12-10-android-collector-design.md)。

## 数据与隐私

真实设备数据、导出包、凭据、签名密钥和本机配置不得提交。原始需求文件保留在本机，不进入公开仓库。

## 范围

- Kotlin / Jetpack Compose / Material 3，采用自有 Line 主题。
- Room 保存批次、采集游标与操作日志；libsu 执行 Root 操作。
- WorkManager 定期采集；OkHttp 用于后续 WebDAV 同步。
- 先完成离线导出验收，再接入 NAS；不生成虚假的统计数据。
