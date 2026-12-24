# 使用说明

当前版本 v24.10（versionCode 251），执行器 24.8。兼容范围见 [COMPATIBILITY.md](COMPATIBILITY.md)，已知问题见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md)，常见问题见 [FAQ.md](FAQ.md)。

v24.10：调色盘底部新增逐灯开关「关闭此灯」/「打开此灯」，只切换当前灯珠，颜色保留；主界面色球显示「关」，预览同步熄灭。执行器 24.8 用独立位图处理，多段与官方 Type 灯效也生效。真机实测确认：被关闭灯珠所在区域仍会被邻灯照亮（邻灯颜色的暗版），这是硬件导光漏光，暂时无法用软件手段彻底压黑。v24.9 的官方场景回收与模式选择、v24.7 的开场动画、2 倍分辨率预览素材、按压回弹与模块拖动排序保留。正常停止会先释放自己点亮的灯效，异常退出仍不保证灭灯。

iQOO 15（V2505A）未在任何真机测试；相关结论仅来自海外版 OOS6 全量包（`PD2505F_A_16.0.22.3.W20`）的静态反推。机型识别、312 字节命令、四灯映射、单线程服务、亮度处理与官方命令拦截均可能不同。iQOO 15 不在已验证支持范围内。

## 1. 运行方式

```
Android App（普通 UID）
  ├─ 写 SharedPreferences
  └─ 通过 su 部署并启动执行器

halo_hook_pub（root）
  ├─ 轮询 SharedPreferences
  ├─ ioctl(/dev/vlight, V2505A 固定 312；V2408A 按 SDK 的 312/304 并回退)
  ├─ ptrace vlight-service，修改其 ioctl 参数
  └─ 写状态文件
```

执行器只支持单线程的 `vlight-service`。OOS7 实机该服务只有 1 个线程；OOS6 `16.1.19.14.W10` 的静态核对显示，服务启动时调用 `ABinderProcess_setThreadPoolMaxThreadCount(0)` 后进入线程池，按该配置不额外开 Binder 工作线程，但没有 OOS6 实机的线程数记录。执行器接管前核对目标 exe、argv0、UID 1000 和线程数；线程数不为 1 时不接管。接管后状态文件中的 `intercept_ok` 表示拦截链路健康，`threads` 为观察到的线程数；状态判定见第 7 节。

iQOO 15 海外 OOS6 的 `vlight-service` 同样在启动时调用 `ABinderProcess_setThreadPoolMaxThreadCount(0)`，静态反推为单线程；无 iQOO 15 真机线程数记录。

界面深浅色跟随系统：系统深色时保持原有外观，系统浅色时使用新增的浅色配色；后盖预览里的机身也随主题换色（深色为原来的黑色机身，浅色为白色机身）。系统切换深浅色时就在当前 Activity 内重建主界面并应用新配色，无需重启；已保存的设置、已打开弹窗、未保存编辑与主界面滚动位置保留（弹窗配色关闭重开后才完全同步）。浅色配色与就地重建已随版本在 iQOO 13 上使用。

v24.0 起不再提供独立的「实时动画」入口与页面；普通灯效（常亮、呼吸、心跳、闪烁、流光、跑马等）与后盖预览原有动态效果不受影响，详见 [CHANGELOG.md](../CHANGELOG.md)。

## 2. 安装

- 仓库根目录提供 `HaloControlPub.apk`（v24.8，versionCode 249）。哈希见根目录 `SHA256SUMS`。
- APK 先复制到 `/data/local/tmp` 再安装。从 `/sdcard` 直接 `pm install` 可能因 system_server 对 FUSE 无权限而失败：

  ```bash
  cp /sdcard/Download/HaloControlPub.apk /data/local/tmp/h.apk
  pm install -r -t /data/local/tmp/h.apk
  ```

  电脑安装：先 `adb push HaloControlPub.apk /data/local/tmp/h.apk`，再执行 `adb shell pm install -r -t /data/local/tmp/h.apk`。
- v21.17 起包名为 `com.monsterhalo.pub`，签名证书同时更换。旧包名版本不能覆盖升级，需安装新包；旧版模块与配置不迁移。同包名后续版本可直接覆盖安装。
- 升级前先关闭光环并等灯灭；升级 App 后，在 App 内点一次「重装 / 重启执行器」，部署新 APK 内置的执行器。旧执行器进程不随 APK 替换。

## 3. 首次启动

1. 打开 App，点「一键启动」，在 root 管理器中授权。
2. 一键启动部署执行器到 `/data/adb/monster_halo_pub/`，并在 `/data/adb/monster_halo.lock` 申请单实例锁。执行器使用该锁；锁文件所在目录仅 root 可写。
3. 执行器启动前，App 将当前界面配置写入 `halo.xml`。首次使用未改设置也可启动。
4. 一键启动不覆盖已有 `/data/adb/monster_halo_pub/filter`；文件不存在时写入 `pass-system`。App 的「模式选择」保存在 SharedPreferences（`exclusive_mode`）中，优先于旧 `filter` 文件。
5. 更换执行器版本或一键启动失败时，使用顶部「重装 / 重启执行器」。

启动检查：

- App 读取 `Build.MODEL`：`V2408A`、`V2505A` 放行，其它机型拒绝启动。
- `V2505A` 每次启动前弹出强制确认：仅通过全量包反推、未在任何 iQOO 15 真机测试。取消则不启动。
- 执行器读取 `ro.product.model` 选择协议：`V2505A` 固定 312 字节，不回退 304；`V2408A` 按 SDK 优先 312/304 并回退。
- Android 15、16、17 放行。其它 Android 版本显示「未验证」提示，确认后可继续。
- App 启动时不扫描固件版本，也不弹固件提示（启动固件矩阵本版不做）。系统版本按 [COMPATIBILITY.md](COMPATIBILITY.md) 核对。

## 4. 灯效、颜色与模块

1. 选择效果、颜色和亮度。原有 8 个预设效果与底层 type 映射不变；预设作为效果区普通模块，可移动、删除。
2. 点效果区下方“+”进入灯效选择列表。Type 0–6 显示实际效果名，Type 7–10 置灰。点可用类型进入模块编辑：修改模块名称，调节能生效的每颗灯快慢。点「保存」后模块生成并出现在效果区；该 Type 已有模块时更新。每颗灯快慢默认 0.25/0.50/0.75/1.00 秒；名称默认 `Type N`，留空恢复默认名。
3. 长按效果区模块（含 8 个预设）后直接拖动排序，其他模块会绕着空位自动让位；拖到屏幕底部带垃圾桶图标的删除区松开可删除（会再确认一次）。选择列表底部「恢复默认模块」补回并重置 8 个预设在前、自定义模块在后；自定义模块保留。
4. 每个灯效 Type 对应一个自定义模块；再次保存为更新。
5. 模块顺序与删除只影响主效果网格。多段的每一段可选预设或可用官方灯效（Type 0–6）。

### 预设效果实际使用的 type

执行器写入 312/304 字节包 `type` 字段的编号：

| App mode | 效果 | 实际 type |
|---|---|---|
| 0 | 常亮 | 0 |
| 1 | 呼吸 | 3 |
| 2 | 心跳 | 3 |
| 3 | 脉冲 | 3 |
| 4 | 闪烁 | 3 |
| 5 | 流光 | 5 |
| 6 | 跑马 | 5 |
| 11 | 关闭 | 0（全零包）并发送 `CMD_STOP` |

模式 1–4 的差别在于时间参数与固定周期，硬件 type 均为 3。模式 2/3/4 的周期分别固定为 1.2/0.9/0.5 秒。`HaloPreview` 按基础效果示意：模式 1–4 对应 type 3 渐变（周期不同），模式 5/6 对应 type 5 流光。

### Type 与官方 WorkMode

App 的 Type 为 `/dev/vlight` 直接接收的底层灯效类型，编号与官方 WorkMode 不同。按驱动枚举与发送路径核对，当前控制方式可用以下 7 种：

| 界面 Type | 实际灯效 | 对应官方 WorkMode |
|---|---|---|
| 0 | 常亮 | CONSTANT（2） |
| 1 | 呼吸 | BREATH（1） |
| 2 | 呼吸循环 | BREATH_CYCLE（4） |
| 3 | 跑马 | MARQUEE（5） |
| 4 | 跑马循环 | MARQUEE_CYCLE（6） |
| 5 | 流光 | FLOWING（7） |
| 6 | 流光循环 | FLOWING_CYCLE（8） |

编号对应不同：官方 WorkMode 2 为常亮，在此为 Type 0；官方 WorkMode 5 为跑马，在此为 Type 3。界面按实际效果显示名称。

官方 WorkMode 还有 FLASH、FLASH_CYCLE、LASER、LASER_CYCLE；当前底层控制方式未接入这四类灯效，Type 7–10 在界面置灰、不能选择。本机 OOS7 的 HAL 拒绝 WorkMode 0/3；WorkMode 9/10 会变成 312 字节包的底层 type 7/8，而驱动只处理 type 0–6，不产生灯效；官方 `startLightJson` 也不能表达 0/3/9/10。详见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md) 第 3 条。OriginOS 6 的 WorkMode 只有 0–8，无激光模式；OriginOS 7 为 0–10。旧 Type 7–10 自定义模块不再显示；旧分段中使用 7–10 的官方段在打开 App 时清理；Type 0–6 模块与分段继续可用。

### 四颗灯的设置范围

- Type 0（常亮）：四颗灯颜色分别生效，快慢设置不生效。
- Type 1、2（呼吸类）：只用第一颗灯的颜色与快慢，后三颗的单独设置不生效。
- Type 3–6（跑马/流光及循环）：四颗灯的颜色与快慢分别生效。

不适用当前灯效的项目置灰，界面有文字说明。8 个预设不受影响，沿用原底层 type 映射。

### 自定义模块的下发规则

选中模块后，执行器使用对应 type 与每颗灯的快慢值；总时长固定为实验值 `0x7FFFFFFF`，`repeat=-1`。此时速度滑杆与全局 `u18` 不参与实际下发；颜色、亮度按当前选择。自定义模块覆盖期间多段不生效；选择原有效果或启用多段退出覆盖。

手动调每颗灯快慢时，每颗灯一个秒数，写入 `t1=t2=t3=t4`、`u18=0`；无逐阶段 `u18` 调节。

### 关闭此灯

每个调色盘底部都有「关闭此灯」按钮：点击只切换当前那颗灯珠的开关，不改变颜色。关闭主界面色球会显示「关」，预览里对应灯熄灭；再次打开该灯的调色盘时按钮变成「打开此灯」，点击恢复。

这个开关按灯珠独立保存（`lamp_off_mask`），普通效果、多段和官方 Type 灯效都生效。**硬件限制**：被关闭的灯珠颜色已经置黑，但它所在区域仍会被相邻灯珠的光照亮，看起来是邻灯颜色的暗版；继续关掉相邻灯时那块区域会变暗，但只要还有邻灯亮着，通常不会彻底黑。原因是导光结构漏光，不是软件颜色计算错误，暂时无法用软件手段彻底解决。

### 模式选择

「光环」卡片下方有「模式选择」，控制官方通知、充电等灯效能否暂时接管后盖灯光：

- 「永远亮」：官方状态改变命令和 STOP 都被拦截；光环开启期间，通知、充电等官方灯效无法打断。关闭光环、停止执行器、重启手机或丢失 root 仍会结束灯效。
- 「跟随系统」（默认）：官方通知、充电等场景的灯效可暂时接管；官方场景收尾的 STOP 放行，结束后执行器重新下发 App 选择的灯效。

选择写入 `exclusive_mode`，执行器实时读取，不需要改文件或重启。旧配置没有该键时回退读取 `filter` 文件。

## 5. 多段编排

1. 「多段编排」中点「+ 添加一段」。每段可选预设灯效或可用官方灯效（Type 0–6）。
2. 每段四颗灯颜色可分别修改；能生效的每颗灯快慢可分别调节，往右调大更慢、往左调小更快；每段亮多久单独设置。不适用当前灯效的项目置灰并在界面写明。
3. 最多 8 段。每段四灯参数的使用范围同第 4 节。
4. 新格式写 `stages2`，并写旧 `stages`。旧配置或旧执行器仍可读取；`stages2` 损坏时回退旧格式。旧 `stages` 只写预设段（官方灯效段只在 `stages2` 中），避免旧执行器把官方 Type 当预设 mode 播放。
5. 保存、最多 8 段、长按管理与恢复默认行为不变。

「试听全部效果」按原有 8 个预设工作。手动选择效果或开始试听后，多段自动暂停。

## 6. 预览

`HaloPreview` 为界面示意，不读取硬件状态，也不代表实际动画。实际颜色、效果与时序以执行器下发与灯环显示为准。

显示层中前两颗颜色互换：红色在左上、紫色在右上；颜色区前两颗颜色球互换，编号仍从左到右 1、2、3、4；底色数据、时序与下发通道不变。四颗灯着色按左上、右上、左下、右下各占一个角，相邻两角羽化过渡（显示层），不改变下发数据。

## 7. 状态文件、日志与版本提示

- 状态文件：`/storage/emulated/0/Android/data/com.monsterhalo.pub/files/halo_status.json`。
- 字段：`scene`、`mode`、`type`、`stages`、`attached`、`intercept_ok`、`threads`、`apply_ok`、`power`、`errno`、`pid`、`fw`、`last_ok`、`ts`、`hook_version`（运行中执行器版本）与 `proto`（`312` / `304` / `unknown`）。`power`：1=确认通电，0=断电，-1=未知；`last_ok` 与 `ts` 均为 epoch 毫秒。v24.0 起不再产生 v23.0 的 `anim_*` 字段。
- 旧执行器缺少 `attached` 或 `intercept_ok` 时显示「旧执行器 · 未验证」；新状态包含 `intercept_ok` 与 `threads`。
- 状态文案：
  - 状态文件不存在、过期、为空/损坏/不是状态 JSON、时间戳在未来，或 `attached=0`：「未连接」。
  - 缺少 `attached` 或 `intercept_ok`：「旧执行器 · 未验证」。
  - `attached=1`、`intercept_ok=0`：「已连接 · 拦截异常」。
  - 拦截健康但最近一次下发失败（`apply_ok=0`）：「已连接 · 未生效」。
  - `attached=1`、`intercept_ok=1`、`apply_ok=1`：「已连接」。
  - 运行版本缺失或与内置版本不一致：状态胶囊第二行以更小淡色小字显示「执行器可更新」；未连接时不显示；不弹窗，不构成独立连接状态，基础状态与状态点颜色不变。
- 状态轮询随 App 生命周期暂停；状态读取为单次读取，读取后关闭流。
- 执行器日志：`/data/adb/monster_halo_pub/halo_hook_pub.log`。正常切段不写日志，只记录启动、attach、配置变化与限速后的错误；每次一键启动截断重建。
- 执行器连续 5 秒读不到 `halo.xml`（App 被卸载或数据被清）时灭灯并放行官方控制。文件存在但类型、大小、XML 结构或 `mode` 非法时立即关闭并放行；配置恢复合法后自动恢复。启动时没有 `halo.xml` 时，不使用默认颜色点灯。

## 8. 高级参数、模式与体检包

「高级参数」为折叠面板，包含：

- 版本与协议（v22.9 起，小字）：第一行显示 App 版本与内置执行器版本（如 `App 24.10（251） · 内置执行器 24.8`），第二行显示运行中执行器版本与协议（如 `运行执行器 24.8 · 协议 312B`）；运行版本与内置版本不一致时，运行版本后追加「（可更新）」；未连接时显示 `运行执行器 未连接 · 协议 —`。运行版本与协议来自执行器状态（`hook_version` / `proto`），内置版本来自 APK 内的 `assets/halo_hook_pub.version`。
- 体检包（v22.9）：「高级参数」底部按钮「生成本地体检包」。按钮下方两行提示：「仅本机生成，不上传；含设备/系统、状态 JSON、filter 与日志尾部。」「root 项会只读读取，取不到会注明。」点击后后台采集（su 只读 filter 与日志，可能等待 root 授权），弹出标题为「本地体检包」的预览对话框，文本可选中，按钮为「复制」「保存」「分享」和系统「关闭」。
  - 内容：设备与系统信息（厂商、型号、设备代号、主板、硬件、产品、Android 版本与 SDK、安全补丁、系统构建号、显示构建、构建指纹、内核等）、App 版本、内置与运行执行器版本、协议、版本检查、状态 JSON 原文、root 读取状态、filter、日志尾部；root 字段取不到时标注「未获取」或「取不到」及原因；状态 JSON、filter、日志尾部有长度上限。
  - 保存：优先写「下载/MonsterHalo/halo_report_<日期-时间-毫秒>.txt」（Android 10+ 使用 MediaStore，不需要存储权限）；失败时写 App 外部私有目录。
  - 分享：系统文本分享。
  - 体检包只在本机生成，不自动上传，不新增权限，不含账号、序列号、IMEI 等个人标识。开头写明「Monster Halo 本地体检包」「仅本机生成，分享前自行检查」和不会自动上传的说明。分享前自行检查设备信息与日志。
- 旧 `filter` 兼容：`/data/adb/monster_halo_pub/filter`，启动时读取一次；只有 App 配置中没有 `exclusive_mode` 时才作为回退。正常使用请直接在「模式选择」中切换；直接修改该文件后需重启执行器（点「重装 / 重启执行器」，或先停止再一键启动）。示例：`echo block > /data/adb/monster_halo_pub/filter`、`echo pass-system > /data/adb/monster_halo_pub/filter`。不要以 `kill -9` 作为常规停止方式。
  - `pass-system`（对应「跟随系统」）：光环开启时，官方通知、充电等场景可暂时接管；官方场景收尾的 STOP 放行，STOP 完成后执行器重新下发我们的灯效。
  - `block`（对应「永远亮」）：光环开启时拦截官方状态改变命令（SET、参数、预烘焙、常亮、亮度、拾音）和 STOP，查询周期放行。关闭光环（含多段的关闭阶段）时，官方状态命令与 STOP 全部放行。
  - 两种值下，只读查询命令均不拦截。
- 停止执行器（归还系统控制）：见第 9 节。
- 高级参数中的 `u18` 叠加会拖慢一轮；自定义模块手动快慢时的写入规则见第 4 节。

## 9. 停止执行器与卸载

- 在 App「高级参数」点「停止执行器（归还系统控制）」，或在顶部关闭光环（`mode=11`，含多段的关闭阶段）。
  - 停止前建议先关闭光环；执行器正常停止时会先尝试释放自己点亮的灯效（v24.3 起），异常退出不保证灭灯。停止后系统灯光服务接管。
  - 仅关闭光环时，官方状态命令与 STOP 全部放行，官方氛围灯可正常关闭；执行器进程仍在运行。
- 执行器只维护一个版本。
- 执行器是 `/data/adb/monster_halo_pub` 下的独立 root 进程，并维护 root-only 的 owned 标记。卸载 App 不停止、不删除执行器。卸载前在「高级参数」停止执行器**并**关闭光环。
- 清理部署文件（root shell）：

  ```bash
  for p in $(pidof halo_hook_pub); do kill $p; done
  rm -f /data/adb/monster_halo_pub/halo_hook_pub /data/adb/monster_halo_pub/halo_hook_pub.old /data/adb/monster_halo_pub/light_owned /data/adb/monster_halo_pub/filter /data/adb/monster_halo_pub/halo_hook_pub.log /data/adb/monster_halo.lock /data/local/tmp/monster_halo.lock
  rmdir /data/adb/monster_halo_pub 2>/dev/null
  ```

- 临时 root 在重启后失效。重启后重新授权，再点「一键启动」。

## 10. 执行器访问范围

访问项：

- `SharedPreferences`（`/data/user/0/com.monsterhalo.pub/shared_prefs/halo.xml`）
- `ro.product.model`、`ro.build.display.id`、`ro.build.version.sdk`（`getprop`）
- `/dev/vlight`：`V2505A` 固定 `ioctl(0xC1387612, 312 字节)`；`V2408A` 按 Android SDK 优先 312/304，失败回退；`ioctl(0x760F)` 停止
- `vlight-service`：ptrace attach，匹配并修改需要拦截的 ioctl 参数。光环开启时保护 STOP；「永远亮」还拦截官方状态命令（SET/参数/预烘焙/常亮/亮度/拾音）；「跟随系统」放行官方场景命令，在官方 STOP 退出后重新下发我们的效果；关闭光环后完全放行
- `/sys/class/leds/aw22xxx_led/effect`：读取状态，值为 `0x00` 时写入 `1`
- `/data/adb/monster_halo_pub/filter`：只读（App 未设置 `exclusive_mode` 时作为回退）
- `/data/adb/monster_halo_pub/light_owned`：root-only owned 标记（启动/退出清理遗留灯效）
- 状态文件 `/storage/emulated/0/Android/data/com.monsterhalo.pub/files/halo_status.json`
- 单实例锁 `/data/adb/monster_halo.lock`

不访问：

- `/dev/block/*`
- 任何分区或 `/system`
- `/sys/class/leds/aw22xxx_led/reg`
- 寄存器 `0x05`、`0x0E`
- 系统设置
- 不终止、不重启 `vlight-service`

运行需要 root 权限。除上述路径外，执行器不联网、不读取账号或设备标识。

## 11. 问题反馈

- 先查 [FAQ.md](FAQ.md) 与 [KNOWN-ISSUES.md](KNOWN-ISSUES.md)。
- 反馈附：App 版本、执行器版本、协议、机型、系统构建号、内核版本，以及「高级参数」生成的本地体检包文本。分享前删除隐私内容；不要贴账号、序列号、IMEI 或密钥。
- Issue 表单见 `.github/ISSUE_TEMPLATE/`；贡献流程见 [CONTRIBUTING.md](../CONTRIBUTING.md)。
