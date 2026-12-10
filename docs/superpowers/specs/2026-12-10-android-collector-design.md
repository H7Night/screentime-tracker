# Android Collector 设计方案（待审阅）

## 目标与边界

实现长期自用的 Android 数据采集器，优先保留可重放的原始证据，避免系统滚动清理导致历史丢失。当前只开发 Android App，连接已 Root 的第一台设备，在本机完成真实数据导出测试。不实现 NAS 服务、清洗、分类、跨设备去重或报表。

用户明确指定 Kotlin、Compose、Material 3、Room、libsu、WorkManager、OkHttp。NAS 暂不可达，WebDAV 地址和凭据后续配置，不作为本阶段验收前提。

## 当前设备证据

2026-12-10 经 ADB 检查：PLK110，Android 17，API 37；su -c id 返回 uid=0。ADB Root 可用不代表 App 已获 Root，安装后仍须单独验证 App 的授权。

## 实现选择（由实现者提出）

- 应用最低 API 26，编译及目标 SDK 以本机 SDK 与 Android 官方发布状态核实后决定。
- 永久 device_id 使用首次启动生成并持久保存的 UUID；禁止备份恢复复制设备身份。重装或清除数据会重置身份，提供身份导出/恢复以支持长期使用。设备名称可修改，不用于唯一键或路径安全判断。
- 时间统一输出 UTC RFC3339，同时记录源时区 ID、偏移、查询区间和采集时间。查询使用左闭右开区间。
- 本阶段四个入口为概览、采集、批次、设备；配置页面从设备页进入。采用应用自有 Line 主题和中英资源。

## 采集与本地保存

1. 检查 Usage Access、Root 和剩余空间；授权缺失时给出可操作错误。
2. 手动选择日期范围，分别采集 UsageEvents、UsageStats 与应用名称映射，保留事件类型、时间戳、包名和可用系统字段。不把系统聚合值当成精确会话。
3. Root 备份系统 usagestats 目录，并保存 dumpsys 输出。先核实设备目录、用户/工作资料及 SELinux 限制；明确记录实际覆盖范围。活动文件复制可能不一致，manifest 必须记录采集起止与一致性限制，不声称是事务快照。
4. 每次生成独立批次 UUID，在临时目录写入文件、计算 SHA-256、最后写 manifest 并原子提交。失败批次单独记录，不显示为成功；成功原始批次不可覆盖。
5. Room 记录批次状态、文件位置、时间区间、错误和采集游标。可重叠查询以防边界漏取；游标只在批次成功后推进。原始重复允许保留，后续 NAS 负责去重。
6. 用串行任务/互斥避免手动与后台重复运行。后台采用 WorkManager 周期任务，明确系统最短周期与调度延迟，不承诺精确触发。

## 导出格式

实现约束：首次验收仅覆盖当前 Android 用户的 Usage API；Root 快照和 dumpsys 保留系统可读范围，可能包含其他用户。默认不自动删除原始批次，空间不足则停止。完整批次要求全部五种源数据文件（另加 manifest，共六个文件）成功生成且校验通过；部分源失败为 incomplete，无可用数据或提交失败为 failed；仅 complete 推进游标。启动时扫描临时目录与磁盘已提交批次，将中断任务标记失败，并按有效 manifest 修复 Room 索引。身份恢复必须由用户显式选择并确认，不能自动复制其他设备身份。

schema v1：manifest 时间为 RFC3339 UTC；事件的 timestamp_ms、统计的 start_ms/end_ms/total_foreground_ms 为整数毫秒；事件含 package_name、event_type（系统整数）、class_name（可空）。UsageStats 保存系统返回的实际区间与请求区间，不假定两者一致。packages 按 package_name 映射 label，无法解析时 label 为 null。额外可用字段允许增加；缺失值写 null，不以零代替。具体 JSON 示例和自动校验随实现计划补齐。

本机归档路径：raw/android/<device_id>/<采集日期>/<batch_id>/。每个批次包含 manifest.json、usage-events.jsonl、usage-stats.json、packages.json、root-usagestats.tar、dumpsys-usagestats.txt；不可取得的可选源明确标记缺失原因。Root 备份失败时状态为不完整，不冒充完整备份。

manifest 含 schema_version、batch_id、device_id、device_name、platform、系统版本、时区、查询范围、采集起止、源可用性，以及每个文件的相对路径、字节数和 SHA-256。路径仅由受控 ID 生成。

用户通过系统文件选择器导出 ZIP；取消不改变批次状态。App 私有目录保留原始批次，导出成功不等于已上传。导出包和电脑解包结果必须逐文件验哈希。

ActivityWatch 兼容约定留在数据契约：未来使用 aw-watcher-android_<device_id> 桶，currentwindow 类型，事件包含 timestamp、duration 和 data.app/title。此阶段不从不完整原始事件强行构造会话；跨午夜拆分与事件去重属于 NAS 后续工作。

## WebDAV 后续接入

提供地址、用户名、密码、根目录和网络条件配置。凭据使用 Android Keystore 保护且不写日志。优先 HTTPS，内网 HTTP 仅明确启用后允许。上传保持原始批次不可变，manifest 最后提交，失败可重试；远端完成校验后才能标记已同步。当前不连接 NAS，也不写 NAS 程序。

## 验收

- Gradle 构建、单元测试、lint 通过；测试集中在哈希、manifest、时间范围、批次原子性和失败恢复。
- 安装到实际设备，验证 App 自身 Root 与 Usage Access、执行指定区间采集；真实数据不提交 Git。
- 导出到本机，验证文件清单、SHA-256、原始备份可读性、时间范围和重复采集不覆盖。
- 验证权限拒绝、无数据、任务中断及导出取消均有明确状态。
- 记录设备实际可读历史范围；没有数据不能解释成零使用。

## 里程碑

1. 工程、主题、权限与设备身份。
2. 真实采集、批次存储、manifest 与本机导出闭环。
3. 自动采集、历史批次与日志。
4. 凭据与网络条件准备好后接入 WebDAV，并单独验证上传。
