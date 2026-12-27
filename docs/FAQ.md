# FAQ

当前版本 **V26.0**（versionCode 286），内置执行器 **26.0**。兼容范围见 [COMPATIBILITY.md](COMPATIBILITY.md)，已知问题见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md)，操作细节见 [USAGE.md](USAGE.md)。

### V26.0 还需要 root 吗？

不再一定需要。首次启动会在「是否使用 Root？」里选一次：

- **是，Root**：进入 Root 完整模式，需要 root 授权；底层 Type、逐灯时序、多段、充电灯效、逐灯关闭和「自定义 Ultra！」等完整能力在这里。
- **否，免 root**：进入 Binder 模式，不需要 root、不需要 Shizuku；直接调用系统 `vivo_light_service`，支持 17 个内置光效、1–8 段自制光效模板、四灯颜色/亮度/速度、循环次数和持续循环。

选择可在「设置 → 控制方式」里改；切换时会先关闭另一条路线的灯光。两种模式共用同一个 App 和同一套配色。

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
- Root 路线升级前先关闭光环并等灯灭（若开启充电灯效，同时拔掉充电器）；升级 App 后点一次「重装 / 重启执行器」。Binder 路线升级后重新进入 App 即可，不需要 root 执行器。
- 当前版本 V26.0，versionCode 286，内置执行器 26.0。APK 哈希与仓库根目录 `SHA256SUMS` 对照。

## 执行器与系统控制

以下「执行器」相关条目默认为 **Root 完整模式**；免 root Binder 路线不运行 root 执行器，由 App 的直接 Binder 调用和前台服务控制灯光。

### 升级 App 后仍显示旧执行器

执行器是 `/data/adb/monster_halo_pub` 下的独立 root 进程，升级 APK 不替换运行中的旧进程。

- v22.9 起，「高级参数」小字显示 App 版本、内置执行器版本、运行中执行器版本与协议。例：第一行 `App 26.0（286） · 内置执行器 26.0`，第二行 `运行执行器 26.0 · 协议 312B`。运行版本与内置不一致时，运行版本后加「（可更新）」。
- 运行版本缺失或与内置不一致时，状态胶囊第二行显示「执行器可更新」（未连接时不显示），不弹窗。
- 更旧的执行器缺少 `attached` / `intercept_ok` 字段时显示「旧执行器 · 未验证」。
- 处理：点「重装 / 重启执行器」。重装部署 APK 内置执行器，不覆盖已有 `filter`。

### 卸载 App 后执行器仍在运行

执行器是 `/data/adb/monster_halo_pub` 下的独立 root 进程。卸载 App 不停止、不删除执行器。卸载前在「高级参数」点「停止执行器（归还系统控制）」、关闭光环并断开充电器；清理命令见 [USAGE.md](USAGE.md) 第 9 节。

### 停止执行器并归还系统控制

「高级参数」→「停止执行器（归还系统控制）」。确认后系统灯光服务接管。

- 正常停止会先尝试释放自己点亮的灯效（v24.3 起）；异常退出不保证灭灯。仍建议先关闭光环并拔掉充电器再停止。
- 再次使用点「一键启动」。
- 关闭光环（`mode=11`）不移除执行器进程：普通灯效熄灭；未处于充电接管时官方命令与 STOP 放行，执行器继续运行。开启充电灯效并正在充电时，充电档位仍由充电卡片接管。

卸载 App 前停止执行器并关闭光环。

### 官方氛围灯与 STOP 拦截

- 官方氛围灯完全接管：先关闭光环并断开充电器，或在「高级参数」停止执行器。关闭光环（含多段的关闭阶段）且未处于充电接管时，官方状态命令与 STOP 全部放行。
- App 的「模式选择」决定官方灯效能否打断我们：
  - 「跟随系统」（默认）：官方通知、充电等场景的 SET、参数等命令会放行并暂时接管；官方收尾的 STOP 也放行，STOP 完成后执行器会重新下发我们的灯效。
  - 「永远亮」：光环开启时拦截官方状态改变命令和 STOP，通知、充电等官方灯效无法打断。
- 「永远亮」只针对官方灯效；关闭光环会结束普通灯效（充电灯效由充电卡片独立控制），停止执行器、重启手机或丢失 root 仍会结束所有自定义灯效。
- 只读查询始终放行。
- App 的模式选择优先；旧配置没有该选择时回退读取 `/data/adb/monster_halo_pub/filter`（`pass-system` / `block`）。直接改 `filter` 文件后需重启执行器（「重装 / 重启执行器」，或先停止再一键启动）。

### 充电灯效需要执行器吗？为什么插电还是官方灯效？

- 需要。充电灯效由 root 执行器读取电池节点、拦截官方充电命令并驱动后盖；App 只保存设置。划掉 App、锁屏、系统清后台不会停止执行器；手机重启、手动停止执行器、卸载 App 或清空 App 数据后才会失效。
- 执行器必须在运行且版本足够新（当前 26.0）。开启充电卡片开关后不用再开主「光环」；如果插电仍是官方灯效，先检查执行器状态/版本和充电卡片开关。
- 电量档位不能重叠。保存时会拒绝重叠，加载和执行器解析时也会丢弃重叠档位，不会把重叠配置送进状态机。

### 重启手机后不工作

Root 完整模式依赖 root。当前验证环境为 KernelSU 临时内核 root；重启后 root 失效，执行器进程不跨重启运行。Binder 路线不需要 root，但重启后前台服务不会自动恢复，需要重新打开 App 启动灯效。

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

当前 Root 控制方式未接入 Type 7–10（官方 WorkMode 的 FLASH / FLASH_CYCLE / LASER / LASER_CYCLE）。界面置灰，不能选择；旧版本保存的 Type 7–10 模块不再显示，旧分段中使用 7–10 的官方段在打开 App 时清理。

V26.0 按驱动反汇编修正了 Type 0–6 的语义：T0 常亮；T1/T2 同一呼吸引擎（只用第一颗灯）；T3/T4 同一 marquee 引擎；T5/T6 同一 flowing 引擎；T7/T8 是驱动空操作。Type 1/2、3/4、5/6 不是六种独立效果；自定义 Ultra 的选择已合并为常亮/呼吸/跑马/流光。官方 WorkMode 是另一套编号，编号对照见 [USAGE.md](USAGE.md)。

本机 OOS7 的 HAL 与驱动没有可用的官方 FLASH / LASER 路径：HAL 拒绝 WorkMode 0/3；WorkMode 9/10 被映射成 312 字节包的底层 type 7/8，而 `leds-aw22xxx.ko` 只处理 type 0–6。官方 `startLightJson` 也不能表达 0/3/9/10。激光等官方灯效当前使用系统自带灯光控制。详见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md) 第 3 条。

### 深浅色怎么切换

App 没有单独的深浅色开关，颜色跟随系统设置：系统深色时保持原有深色外观，系统浅色时使用新增的浅色配色。系统切换深浅色时就在当前 Activity 内重建主界面并应用新配色，无需重启；已保存的设置、已打开弹窗、未保存编辑与主界面滚动位置保留（弹窗配色关闭重开后才完全同步）。浅色配色与就地重建已随版本在 iQOO 13 上使用。

### 「实时动画」怎么没有了

v23.0 引入的独立「实时动画」功能已在 v24.0 彻底移除：约 30fps 逐帧下发会触发 `led_init` 导致频闪，且没有可用绕法。原来的「实时动画」入口与页面、`tools/haloctl` 与 `anim_*` 状态字段均已移除；`halo_anim` 控制文件不再被读取。本次只移除这个独立功能，普通灯效（常亮、呼吸、心跳、闪烁、流光、跑马等）与后盖预览原有动态效果全部保留。历史说明见 [CHANGELOG.md](../CHANGELOG.md) 的 v23.0 与 v24.0 条目。

### 预览与实际灯效不一致

`HaloPreview` 为界面示意，不读取硬件状态，也不代表实际动画。预览按当前效果模式与灯位做近似显示，实际以执行器下发与灯环显示为准。

显示层中前两颗颜色互换（红色在左上、紫色在右上），颜色区前两颗颜色球也互换，编号仍从左到右 1–4；底色数据、时序与下发通道不变。详见 [USAGE.md](USAGE.md)。

### 四颗灯颜色或快慢不生效

- Type 0（常亮）：四颗灯颜色分别生效，快慢不生效。
- Type 1、2（呼吸类）：只用第一颗灯的颜色与快慢。
- Type 3–6（跑马/流光及循环）：四颗灯颜色与快慢分别生效。

不适用当前灯效的项目置灰并在界面写明。选中自定义模块时，速度滑杆与全局 `u18` 不参与下发，时间参数来自每颗灯的快慢；调整快慢进模块编辑或使用多段编排。详见 [USAGE.md](USAGE.md)。

### Type 与官方 WorkMode 编号不同

App 的 Type 为 `/dev/vlight` 直接接收的底层灯效类型，编号与官方 WorkMode 不同。例：官方 WorkMode 2 为常亮，在此为 Type 0；官方 WorkMode 5 为跑马，在此为 Type 3。对照表见 [USAGE.md](USAGE.md)。

## 颜色混色

### 关闭此灯后，为什么那个位置还是亮的？

调色盘里的「关闭此灯」只关闭当前那颗灯珠，保留它的颜色值。v24.10 真机实测发现：关掉指定灯珠后，它所在区域仍会被相邻灯珠的光照亮，看到的是邻灯颜色的暗版；继续把旁边的灯也关掉，该区域会进一步变暗，但只要还有灯亮着，通常不会彻底黑。

原因是硬件导光结构漏光，不是软件颜色计算错误，也不是「关闭此灯」没生效。暂时无法用软件手段彻底破解；只能同时压暗相邻灯、调整效果颜色设计，或从硬件上隔光。详见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md) 第 6 条。

## 体检包与隐私

### 体检包的位置、内容与上传

v22.9 起，在「高级参数」底部点「生成本地体检包」。生成文本包含：设备与系统信息（厂商、型号、Android 版本与 SDK、安全补丁、系统构建号、构建指纹、内核等）、App 版本、内置与运行执行器版本、协议、版本检查、原始状态 JSON、root 读取状态、`filter`、日志尾部；root 字段取不到时在包内注明。生成后弹出「本地体检包」预览，可「复制」「保存」「分享」或「关闭」。

- 只在本机生成，不自动上传；不新增网络权限。
- 不含账号、序列号、IMEI 等个人标识。
- 手动复制、保存或系统分享；保存优先到「下载/MonsterHalo/halo_report_<日期-时间-毫秒>.txt」（Android 10+ 不需要存储权限），失败回退 App 私有目录；文首写明「仅本机生成，分享前自行检查」，并注明不会自动上传。
- 分享前检查设备信息与日志，不贴密钥或隐私内容。

入口自 v22.9 起提供；旧版本没有该功能。

### App 的联网与权限

App 申请 `VIBRATE`、`WAKE_LOCK`、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE` 权限，**没有 `INTERNET`、没有存储权限**。Binder 路线的前台服务用常驻通知保持灯效；Android 13+ 未授予通知权限时灯效仍可用，但常驻通知可能不显示。状态文件写在 App 自己的外部私有目录；体检包只在本机生成，由用户手动分享。Root 执行器不联网、不上传数据。

### APK 完整性校验

仓库根目录 `SHA256SUMS` 列出执行器与 `HaloControlPub.apk` 的 SHA-256。可在仓库根目录执行 `sha256sum -c SHA256SUMS`，或单独执行 `sha256sum HaloControlPub.apk` 对照。SHA256SUMS 与对应版本配套。

## 其它

### 支持机型与固件提示

公开验证以 iQOO 13（V2408A）为主：OriginOS 7 / Android 17 为主测试环境，OriginOS 6 / Android 16 有真机验证记录；OriginOS 5 / Android 15 仅静态核对。iQOO 15（V2505A）只在海外 OOS6 全量包上静态反推，**理论可行，未经真机验证，不构成保证**；其它机型与系统版本未验证；免 root 路线还取决于设备是否能提供 `vivo_light_service`。完整矩阵见 [COMPATIBILITY.md](COMPATIBILITY.md)。

App 启动固件矩阵本版不做：启动时不扫描固件版本，也不弹固件提示。系统构建号按兼容性表核对。

### 启动时的机型与系统检查

- Root 路线读取 `Build.MODEL` 并走内置机型校验；公开验证以 iQOO 13（V2408A）为主，其它机型未验证。`V2505A`（iQOO 15）在每次启动 Root 执行器前会提示「仅海外 OOS6 全量包静态反推、理论可行、未经真机、不构成保证」，取消则不启动；它只在机型白名单里，不代表已支持。
- 免 root 路线不启动 root 执行器；只要系统提供 `vivo_light_service` 并能成功调用，就可以尝试使用。
- Android 15、16、17 放行；其它 Android 版本显示「未验证」提示，确认后可继续。

### 系统修改范围与 root 需求

Root 执行器不访问 `/dev/block/*`、任何分区、`/system`、`/sys/class/leds/aw22xxx_led/reg` 和系统设置，不终止或重启 `vlight-service`；它只读 SharedPreferences、向 `/dev/vlight` 下发命令、ptrace 修改需要拦截的 ioctl 参数，这些访问需要 root。

免 root（Binder）路线不运行 root 执行器、不 ptrace、不访问 `/dev/vlight` 或 `/data/adb`；它只以普通 App 身份调用系统 `vivo_light_service`，并运行自己的前台服务/WakeLock/通知。Binder 不需要 root，也不需要 Shizuku。完整访问范围见 [USAGE.md](USAGE.md)。

### 反馈所需信息

机型、系统构建号、Android/SDK、App 版本、运行中执行器版本、协议、`filter`、是否 root、复现步骤、期望与实际结果；必要时附「高级参数」生成的本地体检包文本。分享前删除隐私内容；不要贴账号、序列号、IMEI、完整日志原文或密钥。Issue 表单与贡献指南见 `.github/ISSUE_TEMPLATE/` 和 [CONTRIBUTING.md](../CONTRIBUTING.md)。
