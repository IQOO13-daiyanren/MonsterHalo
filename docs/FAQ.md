# FAQ

当前版本 v24.9（versionCode 250），执行器 24.7。兼容范围见 [COMPATIBILITY.md](COMPATIBILITY.md)，已知问题见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md)，操作细节见 [USAGE.md](USAGE.md)。

## 安装与升级

### 从 `/data/local/tmp` 安装

从 `/sdcard` 直接 `pm install` 可能因 system_server 对 FUSE 无权限而失败。先把 APK 复制到 `/data/local/tmp`：

```bash
cp /sdcard/Download/HaloControlPub.apk /data/local/tmp/h.apk
pm install -r -t /data/local/tmp/h.apk
```

电脑安装：`adb push HaloControlPub.apk /data/local/tmp/h.apk`，再执行 `adb shell pm install -r -t /data/local/tmp/h.apk`。这些命令在 adb shell 或 root shell 中执行，普通 App 无权限。

### 升级路径与配置保留

- 同包名（`com.monsterhalo.pub`）的后续版本可直接覆盖安装。模块、多段与设置保存在 SharedPreferences 中，覆盖安装不丢失。
- v21.17 起包名与签名证书更换。v21.16 及更早版本不能直接覆盖到新包，需安装新包；旧包中的模块与配置不迁移。
- 升级前先关闭光环并等灯灭；升级 App 后点一次「重装 / 重启执行器」。
- 当前版本 v24.9，versionCode 250。APK 哈希与仓库根目录 `SHA256SUMS` 对照。

## 执行器与系统控制

### 升级 App 后仍显示旧执行器

执行器是 `/data/adb/monster_halo_pub` 下的独立 root 进程，升级 APK 不替换运行中的旧进程。

- v22.9 起，「高级参数」小字显示 App 版本、内置执行器版本、运行中执行器版本与协议。例：第一行 `App 24.9（250） · 内置执行器 24.7`，第二行 `运行执行器 24.7 · 协议 312B`。运行版本与内置不一致时，运行版本后加「（可更新）」。
- 运行版本缺失或与内置不一致时，状态胶囊第二行显示「执行器可更新」（未连接时不显示），不弹窗。
- 更旧的执行器缺少 `attached` / `intercept_ok` 字段时显示「旧执行器 · 未验证」。
- 处理：点「重装 / 重启执行器」。重装部署 APK 内置执行器，不覆盖已有 `filter`。

### 卸载 App 后执行器仍在运行

执行器是 `/data/adb/monster_halo_pub` 下的独立 root 进程。卸载 App 不停止、不删除执行器。卸载前在「高级参数」点「停止执行器（归还系统控制）」并关闭光环；清理命令见 [USAGE.md](USAGE.md) 第 9 节。

### 停止执行器并归还系统控制

「高级参数」→「停止执行器（归还系统控制）」。确认后系统灯光服务接管。

- 正常停止会先尝试释放自己点亮的灯效（v24.3 起）；异常退出不保证灭灯。仍建议先关闭光环再停止。
- 再次使用点「一键启动」。
- 关闭光环（`mode=11`）不移除执行器进程：光环关闭后灯灭，官方命令与 STOP 放行，执行器继续运行。

卸载 App 前停止执行器并关闭光环。

### 官方氛围灯与 STOP 拦截

- 官方氛围灯完全接管：先关闭光环，或在「高级参数」停止执行器。关闭光环（含多段的关闭阶段）时，官方状态命令与 STOP 全部放行。
- App 的「模式选择」决定官方灯效能否打断我们：
  - 「跟随系统」（默认）：官方通知、充电等场景的 SET、参数等命令会放行并暂时接管；官方收尾的 STOP 也放行，STOP 完成后执行器会重新下发我们的灯效。
  - 「永远亮」：光环开启时拦截官方状态改变命令和 STOP，通知、充电等官方灯效无法打断。
- 「永远亮」只针对官方灯效；关闭光环、停止执行器、重启手机或丢失 root 仍会结束灯效。
- 只读查询始终放行。
- App 的模式选择优先；旧配置没有该选择时回退读取 `/data/adb/monster_halo_pub/filter`（`pass-system` / `block`）。直接改 `filter` 文件后需重启执行器（「重装 / 重启执行器」，或先停止再一键启动）。

### 重启手机后不工作

本工具依赖 root。当前验证环境为 KernelSU 临时内核 root；重启后 root 失效，执行器进程不跨重启运行。

- 重启后重新获取 root、重新授权，再点「一键启动」。
- App 中的效果、模块与多段配置保留。
- 「一键启动」重新部署执行器并申请单实例锁。
- 执行器不自启动。

### 状态文案的含义

| 状态 | 含义 |
|---|---|
| 未连接 | 状态文件不存在、过期、为空/损坏/时间戳异常，或 `attached=0` |
| 旧执行器 · 未验证 | 状态缺少 `attached` 或 `intercept_ok` 字段 |
| 已连接 · 拦截异常 | 已 attach，但 `intercept_ok=0` |
| 已连接 · 未生效 | 拦截健康，但最近一次下发失败（`apply_ok=0`） |
| 已连接 | `attached=1` 且 `intercept_ok=1` 且 `apply_ok=1` |
| 状态胶囊第二行「执行器可更新」 | 运行版本缺失或与内置版本不一致；小字提示，不弹窗，不构成独立连接状态 |

状态文件：`/storage/emulated/0/Android/data/com.monsterhalo.pub/files/halo_status.json`。日志：`/data/adb/monster_halo_pub/halo_hook_pub.log`。处理：先点「重装 / 重启执行器」；仍异常时生成本地体检包反馈。

## 灯效与预览

### Type 7–10 与官方 FLASH / LASER 不可用

当前控制方式未接入 Type 7–10（官方 WorkMode 的 FLASH / FLASH_CYCLE / LASER / LASER_CYCLE）。界面置灰，不能选择；旧版本保存的 Type 7–10 模块不再显示，旧分段中使用 7–10 的官方段在打开 App 时清理。OriginOS 6 的 WorkMode 为 0–8，无激光模式；OriginOS 7 为 0–10；当前控制方式同样未接入 9/10。

本机 OOS7 的 HAL 与驱动没有可用的官方 FLASH / LASER 路径：HAL 拒绝 WorkMode 0/3；WorkMode 9/10 被映射成 312 字节包的底层 type 7/8，而 `leds-aw22xxx.ko` 只处理 type 0–6。官方 `startLightJson` 也不能表达 0/3/9/10。激光等官方灯效当前使用系统自带灯光控制。详见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md) 第 3 条。

### 深浅色怎么切换

App 没有单独的深浅色开关，颜色跟随系统设置：系统深色时保持原有深色外观，系统浅色时使用新增的浅色配色。系统切换深浅色时就在当前 Activity 内重建主界面并应用新配色，无需重启；已保存的设置、已打开弹窗、未保存编辑与主界面滚动位置保留（弹窗配色关闭重开后才完全同步）。v24.0 的浅色配色已由用户在 iQOO 13 上验收；v24.4 起的就地重建尚未真机验收。

### 「实时动画」怎么没有了

v23.0 引入的独立「实时动画」功能已在 v24.0 彻底移除：约 30fps 逐帧下发会触发 `led_init` 导致频闪，且没有可用绕法。原来的「实时动画」入口与页面、`tools/haloctl` 与 `anim_*` 状态字段均已移除；`halo_anim` 控制文件不再被读取。本次只移除这个独立功能，普通灯效（常亮、呼吸、心跳、闪烁、流光、跑马等）与后盖预览原有动态效果全部保留。历史说明见 [CHANGELOG.md](../CHANGELOG.md) 的 v23.0 与 v24.0 条目。

### 预览与实际灯效不一致

`HaloPreview` 为界面示意，不读取硬件状态，也不代表实际动画。模式 1–4 对应 type 3 渐变，模式 5/6 对应 type 5 流光。

显示层中前两颗颜色互换（红色在左上、紫色在右上），颜色区前两颗颜色球也互换，编号仍从左到右 1–4；底色数据、时序与下发通道不变。详见 [USAGE.md](USAGE.md)。

### 四颗灯颜色或快慢不生效

- Type 0（常亮）：四颗灯颜色分别生效，快慢不生效。
- Type 1、2（呼吸类）：只用第一颗灯的颜色与快慢。
- Type 3–6（跑马/流光及循环）：四颗灯颜色与快慢分别生效。

不适用当前灯效的项目置灰并在界面写明。选中自定义模块时，速度滑杆与全局 `u18` 不参与下发，时间参数来自每颗灯的快慢；调整快慢进模块编辑或使用多段编排。详见 [USAGE.md](USAGE.md)。

### Type 与官方 WorkMode 编号不同

App 的 Type 为 `/dev/vlight` 直接接收的底层灯效类型，编号与官方 WorkMode 不同。例：官方 WorkMode 2 为常亮，在此为 Type 0；官方 WorkMode 5 为跑马，在此为 Type 3。对照表见 [USAGE.md](USAGE.md)。

## 颜色混色

### 四灯相邻区域混色（待验证）

相邻灯区颜色在视觉上互相叠加。例：红色灯区受相邻紫色/绿色影响，偏粉/偏橙。现有证据：App 与执行器分别下发四路独立颜色；官方 HAL 静态核对未见额外颜色补偿；硬件/光学侧无直接证据，原因未最终证明。详见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md) 第 6 条。

硬件侧取证尚未完成。可用方式：只点亮单颗灯并遮挡相邻灯区、逐灯对比、分光或色度测量，记录环境光与拍摄条件。反馈附机型、系统构建号、四灯设置、亮度、版本、协议和可复现照片或数据。该条目只记录现象与证据，不承诺修复时间或方案。

## 体检包与隐私

### 体检包的位置、内容与上传

v22.9 起，在「高级参数」底部点「生成本地体检包」。生成文本包含：设备与系统信息（厂商、型号、Android 版本与 SDK、安全补丁、系统构建号、构建指纹、内核等）、App 版本、内置与运行执行器版本、协议、版本检查、原始状态 JSON、root 读取状态、`filter`、日志尾部；root 字段取不到时在包内注明。生成后弹出「本地体检包」预览，可「复制」「保存」「分享」或「关闭」。

- 只在本机生成，不自动上传；不新增网络权限。
- 不含账号、序列号、IMEI 等个人标识。
- 手动复制、保存或系统分享；保存优先到「下载/MonsterHalo/halo_report_<日期-时间-毫秒>.txt」（Android 10+ 不需要存储权限），失败回退 App 私有目录；文首写明「仅本机生成，分享前自行检查」，并注明不会自动上传。
- 分享前检查设备信息与日志，不贴密钥或隐私内容。

入口自 v22.9 起提供；旧版本没有该功能。

### App 的联网与权限

App 只申请 `VIBRATE` 权限，没有 `INTERNET` 权限。执行器不联网、不上传数据。状态文件写在 App 自己的外部私有目录，不需要存储权限；体检包只在本机生成，由用户手动分享。

### APK 完整性校验

仓库根目录 `SHA256SUMS` 列出执行器与 `HaloControlPub.apk` 的 SHA-256。可在仓库根目录执行 `sha256sum -c SHA256SUMS`，或单独执行 `sha256sum HaloControlPub.apk` 对照。SHA256SUMS 与对应版本配套。

## 其它

### 支持机型与固件提示

只验证了 iQOO 13（V2408A）：OriginOS 7 / Android 17 为主测试环境，OriginOS 6 / Android 16 有真机验证记录；OriginOS 5 / Android 15 仅静态核对；iQOO 15（V2505A）仅海外 OOS6 全量包静态反推，未真机测试。其它机型被 App 拒绝启动。完整矩阵见 [COMPATIBILITY.md](COMPATIBILITY.md)。

App 启动固件矩阵本版不做：启动时不扫描固件版本，也不弹固件提示。系统构建号按兼容性表核对。

### 启动时的机型与系统检查

- `V2505A`（iQOO 15）：每次启动前强制确认「仅通过全量包反推，未真机测试」，取消则不启动。
- 其它机型（`Build.MODEL` 非 `V2408A` / `V2505A`）：拒绝启动。
- Android 15、16、17 放行；其它 Android 版本显示「未验证」提示，确认后可继续。

### 系统修改范围与 root 需求

执行器不访问 `/dev/block/*`、任何分区、`/system`、`/sys/class/leds/aw22xxx_led/reg` 和系统设置，不终止或重启 `vlight-service`。执行器只读 SharedPreferences、向 `/dev/vlight` 下发命令、ptrace 修改需要拦截的 ioctl 参数。这些访问需要 root。完整访问范围见 [USAGE.md](USAGE.md)。

### 反馈所需信息

机型、系统构建号、Android/SDK、App 版本、运行中执行器版本、协议、`filter`、是否 root、复现步骤、期望与实际结果；必要时附「高级参数」生成的本地体检包文本。分享前删除隐私内容；不要贴账号、序列号、IMEI、完整日志原文或密钥。Issue 表单与贡献指南见 `.github/ISSUE_TEMPLATE/` 和 [CONTRIBUTING.md](../CONTRIBUTING.md)。
