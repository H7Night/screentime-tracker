# ScreenTime Tracker — Android

Android 系统使用数据采集器。此仓库只包含 Android App；不开发 NAS 服务。

当前实现支持 UsageStats / UsageEvents 采集、Root 原始备份、不可覆盖的本地批次、SHA-256 清单、ZIP 导出、设备身份恢复与定期采集。WebDAV 同步留待 NAS 可连接后接入。

## Shizuku 授权

在「设置 → 采集授权方式」选择 Shizuku，先在 Shizuku 管理器启动服务，再点击「授权 / 检查 Shizuku」并允许本应用。使用情况访问权限仍需在 Android 设置中开启。首页显示当前连接、授权和 Root / ADB 身份；选择会保存，手动和后台采集均使用这一方式，不自动切回 Root。

Shizuku 以 Root 身份启动时可采集全部五个源文件；以 ADB 身份启动时可保存 Usage API、包名和 dumpsys，但无法读取 Root 原始目录。缺少原始快照的批次标为 incomplete，保留其余证据且不推进完整后台采集游标。Shizuku 停止、授权被拒绝或连接失败时同样保留批次及错误；启动服务或重新授权后再采集。

归档清单中的 `privilege_backend` 记录 `root` / `shizuku`，旧归档仍可校验。Shizuku UserService 只提供固定的 tar / dumpsys 采集，数据通过文件描述符写回本应用，不开放任意命令执行。

设计见 [Android 设计方案](docs/superpowers/specs/2026-12-10-android-collector-design.md)。

## 数据与隐私

真实设备数据、导出包、凭据、签名密钥和本机配置不得提交。原始需求文件保留在本机，不进入公开仓库。

## 使用

1. 安装调试 APK，在系统设置允许使用情况访问权限，并在 KernelSU / Magisk 允许本 App 的 Root 权限。
2. 在「采集」页输入起止日期，执行采集。结束日期包含当天，使用手机时区。
3. 在「数据」页的批次列表确认完整性，点击「导出 ZIP」，通过系统文件选择器保存。
4. 将 ZIP 复制到电脑，执行 `python scripts/verify_export.py <导出包.zip>` 独立校验。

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
- WorkManager 定期采集；OkHttp 用于后续 WebDAV 同步。
- 后台约每 15 分钟运行一次，Android 可能延迟；关闭自动采集不会删除已有数据。
- 失败或不完整批次保留证据；只有连续的完整后台批次推进后台游标，手动补采不跳过离线空窗。
- Root 快照和 dumpsys 保存仍可读的系统历史，日期过滤仅用于 Usage API；系统已清理的历史无法恢复。
- 原始归档不自动删除；长期运行需手动管理存储空间。恢复时会校验历史文件，耗时随归档增长。
- 不生成会话分析、ActivityWatch 事件或 NAS 端程序。

字体授权见 `third_party/fonts/`。应用自带紫色统计线条自适应图标，支持 Android 13+ 主题图标。
