# Monster Halo 使用指南

本文说明对外版 Monster Halo 的安装、日常使用、停止与卸载。当前版本 v22.9（versionCode 237）；支持范围见 [兼容性说明](COMPATIBILITY.md)，已知问题见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md)，常见问题见 [FAQ.md](FAQ.md)。

> **iQOO 15 重要声明：本版对 iQOO 15（V2505A）的支持未在任何一台 iQOO 15 真机上进行过测试，仅通过海外版 OOS6 全量包（`PD2505F_A_16.0.22.3.W20`）静态反推。机型识别、312 字节命令、四灯映射、单线程服务、亮度和官方命令拦截都可能在真机上与推断不同，不能把 iQOO 15 当成已验证支持。**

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

执行器只支持单线程的 `vlight-service`。OOS7 实机该服务只有 1 个线程；OOS6 `16.1.19.14.W10` 的静态核对显示服务启动时调用 `ABinderProcess_setThreadPoolMaxThreadCount(0)` 后进入线程池，按该配置不额外开 Binder 工作线程，但仍没有 OOS6 实机的线程数记录。执行器在接管前会核对 exe、argv0、UID 1000 和线程数，线程数不是 1 时不接管。接管后状态文件的 `intercept_ok` 表示拦截链路健康，`threads` 是看到的线程数；App 只有在 `attached=1` 且 `intercept_ok=1` 时才显示「已连接」。

iQOO 15 海外 OOS6 的 `vlight-service` 同样是主函数里先调用 `ABinderProcess_setThreadPoolMaxThreadCount(0)`，静态反推为单线程；这条结论没有 iQOO 15 真机线程数记录。

## 2. 下载与安装

- 从本仓库根目录获取 `HaloControlPub.apk`（当前 v22.9，versionCode 237）；哈希对照仓库根目录的 `SHA256SUMS`。
- 必须先把 APK 放到 `/data/local/tmp`，再从那里安装。从 `/sdcard` 直接 `pm install` 可能因 system_server 对 FUSE 无权限失败：

   ```bash
   cp /sdcard/Download/HaloControlPub.apk /data/local/tmp/h.apk
   pm install -r -t /data/local/tmp/h.apk
   ```

   用电脑时先 `adb push HaloControlPub.apk /data/local/tmp/h.apk`，再执行 `adb shell pm install -r -t /data/local/tmp/h.apk`。

- v21.17 起应用包名改为 `com.monsterhalo.pub`，并更换了签名证书。旧包名的版本不能直接覆盖升级，需要安装新包；旧版里的模块和配置不会自动带过去。同包名的后续版本可以直接覆盖安装。
- 以后升级 App 后，请在 App 里点一次「重装 / 重启执行器」，让新 APK 内置的执行器重新部署；旧执行器进程不会随 APK 自动替换。

## 3. 第一次使用

1. 打开 App，点击「一键启动」，在 root 管理器中授权。
2. 一键启动会部署执行器到 `/data/adb/monster_halo_pub/`，并在 `/data/adb/monster_halo.lock` 申请单实例锁（公私两版共用，锁文件所在目录只有 root 可写）。
3. App 在执行器启动前会把当前界面配置写入 `halo.xml`；首次使用即使没改过任何设置也能正常启动。
4. 一键启动不覆盖已有的 `/data/adb/monster_halo_pub/filter`；文件不存在时写入 `pass-system`。
5. 更换执行器版本或一键启动失败时，使用顶部「重装 / 重启执行器」。

启动检查：

- App 读取 `Build.MODEL`。`V2408A` 和 `V2505A` 放行；其它机型拒绝启动。
- `V2505A` 每次启动前会弹出强制确认：本版仅通过全量包反推、未在任何 iQOO 15 真机上测试。取消则不启动。
- 执行器读取 `ro.product.model`，按机型选择协议：`V2505A` 固定 312 字节且不回退 304；`V2408A` 继续按 SDK 优先 312/304 并回退。
- Android 15、16 与 17 放行；其它 Android 版本显示“未验证”提示，确认后仍可继续尝试。
- App 启动时不扫描固件版本，也不弹固件提示（启动固件矩阵本版明确不做）；请自行按 [兼容性说明](COMPATIBILITY.md) 核对系统版本。

## 4. 选择效果、颜色和亮度

1. 选择效果、颜色和亮度。原有 8 个预设效果和底层的 type 映射保持不变，它们现在是效果区里的普通模块，也可以移动位置或删除。
2. 点效果区下面的“+”方框，进入灯效选择列表：Type 0–6 显示实际效果名，Type 7–10 置灰。点一个可用类型进入模块编辑：可以改模块名称、调节能生效的每颗灯快慢；最后必须点一次「保存」，模块才会生成并出现在效果区（如果该 Type 已有模块则更新它）。每颗灯的快慢默认是 0.25/0.50/0.75/1.00 秒；名称默认是 `Type N`，留空也回到默认名。
3. 长按效果区里的任意模块（包括原有 8 个预设），可以上移、下移、移到最前、移到最后或删除。选择列表底部有「恢复默认模块」，会补回并重置为 8 个预设在前、自定义模块在后，自定义模块会保留。
4. 每个灯效 Type 目前只对应一个自定义模块；再次保存是更新。
5. 模块的顺序和删除只影响主效果网格；多段里的每一段可以选预设或可用官方灯效（Type 0–6）。

### 预设效果实际使用的 type

执行器真正写入 312/304 字节包 `type` 字段的编号如下：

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

模式 1–4 的差别是时间参数与固定周期，硬件 type 都是 3。模式 2/3/4 的周期分别固定为 1.2/0.9/0.5 秒。`HaloPreview` 仍按基础效果示意，模式 1–4 对应 type 3 渐变（周期不同），模式 5/6 对应 type 5 流光。

### 灯效类型与官方 WorkMode

App 里的 Type 不是官方 WorkMode 编号，而是 `/dev/vlight` 直接接收的底层灯效类型。按驱动里的枚举和发送路径核对，当前能通过这条控制方式使用的只有 7 种：

| 界面 Type | 实际灯效 | 对应官方 WorkMode |
|---|---|---|
| 0 | 常亮 | CONSTANT（2） |
| 1 | 呼吸 | BREATH（1） |
| 2 | 呼吸循环 | BREATH_CYCLE（4） |
| 3 | 跑马 | MARQUEE（5） |
| 4 | 跑马循环 | MARQUEE_CYCLE（6） |
| 5 | 流光 | FLOWING（7） |
| 6 | 流光循环 | FLOWING_CYCLE（8） |

注意编号并不相同：例如官方 WorkMode 的 2 是常亮，在这里是 Type 0；官方 WorkMode 的 5 是跑马，这里是 Type 3。界面已经按实际效果显示名字，不再把 Type 当成 WorkMode 编号使用。

官方 WorkMode 还有 FLASH、FLASH_CYCLE、LASER、LASER_CYCLE；当前这条底层控制方式没有接入它们，所以 Type 7–10 在界面上置灰、不能选择。系统版本也不同：OriginOS 6 的 WorkMode 只有 0–8，没有激光模式；OriginOS 7 才有 0–10。Type 7–10 的旧自定义模块不再显示，旧分段里用到 7–10 的官方段会在打开 App 时清理；原有 Type 0–6 模块和分段继续可用。

### 四颗灯的设置范围

- Type 0（常亮）：四颗灯的颜色可以分别设置，快慢设置不生效。
- Type 1、2（呼吸类）：只用第一颗灯的颜色和快慢，后三颗的单独设置不生效。
- Type 3–6（跑马/流光及循环）：四颗灯的颜色和快慢都会分别生效。

不适用当前灯效的项目会置灰，并在界面上写明。原有的 8 个预设不受影响，仍按原来的底层 type 映射工作。

### 自定义模块的下发规则

选中模块后，执行器使用对应 type 和每颗灯的快慢值，总时长固定为实验值 `0x7FFFFFFF`、`repeat=-1`；此时速度滑杆和全局 `u18` 不参与实际下发。颜色、亮度仍按当前选择。自定义模块覆盖期间多段不生效；选择原有效果或启用多段会退出覆盖。

手动调每颗灯快慢时，统一为每颗灯一个秒数，写入 `t1=t2=t3=t4`、`u18=0`，没有逐阶段的 `u18` 调节。

## 5. 多段编排

1. 在「多段编排」里点「+ 添加一段」。每段可选预设灯效或可用官方灯效（Type 0–6）。
2. 每段的四颗灯颜色可以分别改；能生效的每颗灯快慢也能分开调：往右调大更慢，往左调小更快；这一段亮多久也能单独调。不适用当前灯效的项目会置灰，并在界面上写明。
3. 最多 8 段。官方 Type 3–6 会逐颗使用四色和快慢；Type 0 常亮只用四色、不含快慢；Type 1/2 只用第一颗灯的颜色和快慢。
4. 新格式写入 `stages2`，同时继续写旧 `stages`；旧配置或旧执行器仍能读取，损坏的 `stages2` 会回退旧格式。
5. 原有每次保存、最多 8 段、长按管理和恢复默认等行为不变。

「试听全部效果」仍按原有 8 个预设工作；手动选择效果或开始试听后会自动暂停多段。

## 6. 预览说明

`HaloPreview` 为界面示意，**不读取硬件状态**，也不代表实际动画。实际颜色、效果和时序以执行器下发和灯环显示为准。

前两颗颜色在显示上互换：当前的红色画在左上、紫色画在右上；颜色区前两颗颜色球也互换，编号仍按从左到右 1、2、3、4，底色数据、时序和下发通道不变。四颗灯的着色按左上、右上、左下、右下各占一个角，相邻两角在环上羽化过渡（显示层），不改变下发数据。

## 7. 状态文件、日志与「执行器可更新」

- 状态文件：`/storage/emulated/0/Android/data/com.monsterhalo.pub/files/halo_status.json`。
- 状态字段：`scene`、`mode`、`type`、`stages`、`attached`、`intercept_ok`、`threads`、`apply_ok`、`errno`、`pid`、`fw`、`last_ok`、`ts`；v22.9 起新增 `hook_version`（运行中的执行器版本）与 `proto`（`312` / `304` / `unknown`，表示当前使用的协议）。
- 旧执行器缺少 `attached` 或 `intercept_ok` 字段时，App 显示「旧执行器 · 未验证」；新状态带 `intercept_ok` 和 `threads`。
- App 状态语义：
  - 没有新鲜状态文件，或状态中 `attached=0`：显示「未连接」。
  - 状态缺少 `attached` 或 `intercept_ok` 字段：显示「旧执行器 · 未验证」。
  - `attached=1` 但 `intercept_ok=0`：显示「已连接 · 拦截异常」。
  - 拦截健康但最近一次下发失败（`apply_ok=0`）：显示「已连接 · 未生效」。
  - 只有 `attached=1` 且 `intercept_ok=1` 且 `apply_ok=1` 才显示「已连接」。
  - v22.9 起，运行中的执行器版本缺失或与 APK 内置版本不一致时，状态胶囊里会以更小更淡的第二行显示「执行器可更新」，不弹窗。此时点「重装 / 重启执行器」即可。
- 状态轮询随 App 生命周期暂停；状态读取为单次读取并正确关闭流。
- 主状态胶囊里的「执行器可更新」是第二行小字，不是一个新的连接状态；基础状态仍按上表显示。
- 执行器日志：`/data/adb/monster_halo_pub/halo_hook_pub.log`。正常切段不写日志，只记录启动、attach、配置变化和限速后的错误；每次一键启动会截断重建。
- 执行器连续 5 秒读不到 `halo.xml`（App 被卸载或数据被清）会灭灯并放行官方控制；文件存在但类型、大小、XML 结构或 `mode` 非法时会立即关闭并放行，配置恢复合法后自动恢复。启动时没有 `halo.xml` 也不会用默认颜色点灯。

## 8. 高级参数、filter 与体检包

「高级参数」是折叠面板，包含：

- **版本与协议**（v22.9，低调小字）：第一行显示 App 版本与内置执行器版本（如 `App 22.9（237） · 内置执行器 22.9`），第二行显示运行中执行器版本与协议（如 `运行执行器 22.9 · 协议 312B`）；运行版本与内置版本不一致时，运行版本后追加「（可更新）」；未连接时显示「运行执行器 未连接 · 协议 —」。运行版本和协议来自执行器状态（`hook_version` / `proto`），内置版本来自 APK 里的 `assets/halo_hook_pub.version`。
- **体检包**（v22.9）：在「高级参数」底部点「生成本地体检包」，按钮下方小字提示「仅本机生成，不上传；含设备/系统、状态 JSON、filter 与日志尾部。」点击后在后台采集（用 su 只读 filter 和日志，可能等待 root 授权），弹出「本地体检包」预览对话框，文本可选中，按钮为「复制」「保存」「分享」「关闭」。
  - 内容：设备与系统信息（厂商、型号、设备代号、主板、硬件、产品、Android 版本与 SDK、安全补丁、系统构建号、显示构建、构建指纹、内核等）、App 版本、内置与运行执行器版本、协议、版本检查、状态 JSON 原文、root 读取状态、filter、日志尾部；root 字段取不到时会标注「未获取」或「取不到」及原因。状态 JSON、filter 与日志尾部有长度上限。
  - 保存：优先保存到「下载/MonsterHalo/halo_report_<日期-时间-毫秒>.txt」（Android 10+ 走 MediaStore，不需要存储权限）；失败时回退到 App 的外部私有目录。
  - 分享：走系统分享（文本），**不会自动发送或上传**。
  - 体检包只在本地生成，不自动上传，不新增权限；不含账号、序列号、IMEI 等个人标识。报告开头固定为「Monster Halo 本地体检包」和「仅本机生成，分享前自行检查」，并注明不会自动上传。分享前仍建议自己检查一遍设备信息和日志。
- **filter**：`/data/adb/monster_halo_pub/filter`，启动时读取一次；修改后需要重启执行器（点「重装 / 重启执行器」，或先停止再一键启动）才生效。在 root shell 里修改该文件即可，例如 `echo block > /data/adb/monster_halo_pub/filter` 或 `echo pass-system > /data/adb/monster_halo_pub/filter`；不要用 `kill -9` 作为常规停止方式。
  - `pass-system`（默认）：只保护当前效果，光环开启时拦截官方 STOP；官方其它状态命令不拦截。
  - `block`：光环开启时拦截官方状态改变命令（SET、参数、预烘焙、常亮、亮度、拾音）；查询周期继续放行。关闭光环（包括多段中的关闭阶段）时，官方状态命令和 STOP 全部放行，官方氛围光效能正常关闭。
  - 无论哪种 filter，只读查询命令都不拦截。
- **停止执行器（归还系统控制）**：见下一节。
- **手动调每颗灯快慢**时写入 `t1=t2=t3=t4`、`u18=0`；高级参数里的 `u18` 叠加会拖慢一轮，具体不生效的场景见上文。

## 9. 停止执行器、归还系统控制与卸载

- 在 App 的「高级参数」中点击「停止执行器（归还系统控制）」，或在顶部关闭光环（`mode=11`，含多段中的关闭阶段）。
  - 停止执行器后，系统灯光服务接管；灯可能停在当前状态，建议先关闭光环。再次使用请点「一键启动」。
  - 仅关闭光环时，官方状态命令和 STOP 全部放行，官方氛围光效能正常关闭，但执行器进程仍在运行。
- `halo_hook17` 与 `halo_hook_pub` 不能同时运行。对外版一键启动前会检查 `halo_hook17`；停止时若 `halo_hook17` 仍在运行，会如实报告系统控制未完全归还，不会谎报已归还。
- 执行器是 `/data/adb/monster_halo_pub` 下的独立 root 进程。**卸载 App 不会停止或删除执行器**。卸载前请先在 App 的「高级参数」中点击「停止执行器（归还系统控制）」，或先关闭光环。
- 需要清理部署文件时，在 root shell 中执行：

   ```bash
   for p in $(pidof halo_hook_pub); do kill $p; done
   rm -f /data/adb/monster_halo_pub/halo_hook_pub /data/adb/monster_halo_pub/filter /data/adb/monster_halo_pub/halo_hook_pub.log /data/adb/monster_halo.lock /data/local/tmp/monster_halo.lock
   rmdir /data/adb/monster_halo_pub 2>/dev/null
   ```

- 临时 root 在重启后失效。重启后需要重新授权并再点击一次「一键启动」。

## 10. 执行器访问范围

访问项：

- `SharedPreferences`（`/data/user/0/com.monsterhalo.pub/shared_prefs/halo.xml`）
- `ro.product.model`、`ro.build.display.id`（通过 `getprop`）
- `/dev/vlight`：`V2505A` 固定 `ioctl(0xC1387612, 312 字节)`；`V2408A` 按 Android SDK 优先 312/304，失败回退；`ioctl(0x760F)` 停止
- `vlight-service`：ptrace attach，匹配并修改需要拦截的 ioctl 参数。光环开启时修改 STOP；`filter=block` 且光环开启时也修改官方状态命令（SET/参数/预烘焙/常亮/亮度/拾音），查询周期保持放行；关闭光环后完全放行
- `/sys/class/leds/aw22xxx_led/effect`：读取状态，值为 `0x00` 时写入 `1`
- `/data/adb/monster_halo_pub/filter`：只读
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

## 11. 反馈问题

- 遇到问题先看 [FAQ.md](FAQ.md) 和 [KNOWN-ISSUES.md](KNOWN-ISSUES.md)。
- 反馈时附上 App 版本、执行器版本、协议、机型、系统构建号、内核版本，以及「高级参数」导出的体检包文本；分享前请自行检查并去掉隐私内容，不要贴账号、序列号、IMEI 或密钥。
- 工作流、Issue 表单与 `CONTRIBUTING.md` 见仓库根目录的贡献入口说明。
