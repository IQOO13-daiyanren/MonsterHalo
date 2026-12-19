# 使用说明

当前版本 v23.0（versionCode 238），执行器 23.0。兼容范围见 [COMPATIBILITY.md](COMPATIBILITY.md)，已知问题见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md)，常见问题见 [FAQ.md](FAQ.md)。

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

## 2. 安装

- 仓库根目录提供 `HaloControlPub.apk`（v23.0，versionCode 238）。哈希见根目录 `SHA256SUMS`。
- APK 先复制到 `/data/local/tmp` 再安装。从 `/sdcard` 直接 `pm install` 可能因 system_server 对 FUSE 无权限而失败：

  ```bash
  cp /sdcard/Download/HaloControlPub.apk /data/local/tmp/h.apk
  pm install -r -t /data/local/tmp/h.apk
  ```

  电脑安装：先 `adb push HaloControlPub.apk /data/local/tmp/h.apk`，再执行 `adb shell pm install -r -t /data/local/tmp/h.apk`。
- v21.17 起包名为 `com.monsterhalo.pub`，签名证书同时更换。旧包名版本不能覆盖升级，需安装新包；旧版模块与配置不迁移。同包名后续版本可直接覆盖安装。
- 升级 App 后，在 App 内点一次「重装 / 重启执行器」，部署新 APK 内置的执行器。旧执行器进程不随 APK 替换。

## 3. 首次启动

1. 打开 App，点「一键启动」，在 root 管理器中授权。
2. 一键启动部署执行器到 `/data/adb/monster_halo_pub/`，并在 `/data/adb/monster_halo.lock` 申请单实例锁。公私两版共用该锁；锁文件所在目录仅 root 可写。
3. 执行器启动前，App 将当前界面配置写入 `halo.xml`。首次使用未改设置也可启动。
4. 一键启动不覆盖已有 `/data/adb/monster_halo_pub/filter`；文件不存在时写入 `pass-system`。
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
3. 长按效果区模块（含 8 个预设）：上移、下移、移到最前、移到最后或删除。选择列表底部「恢复默认模块」补回并重置 8 个预设在前、自定义模块在后；自定义模块保留。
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

## 5. 多段编排

1. 「多段编排」中点「+ 添加一段」。每段可选预设灯效或可用官方灯效（Type 0–6）。
2. 每段四颗灯颜色可分别修改；能生效的每颗灯快慢可分别调节，往右调大更慢、往左调小更快；每段亮多久单独设置。不适用当前灯效的项目置灰并在界面写明。
3. 最多 8 段。每段四灯参数的使用范围同第 4 节。
4. 新格式写 `stages2`，并写旧 `stages`。旧配置或旧执行器仍可读取；`stages2` 损坏时回退旧格式。
5. 保存、最多 8 段、长按管理与恢复默认行为不变。

「试听全部效果」按原有 8 个预设工作。手动选择效果或开始试听后，多段自动暂停。

## 6. 预览

`HaloPreview` 为界面示意，不读取硬件状态，也不代表实际动画。实际颜色、效果与时序以执行器下发与灯环显示为准。

显示层中前两颗颜色互换：红色在左上、紫色在右上；颜色区前两颗颜色球互换，编号仍从左到右 1、2、3、4；底色数据、时序与下发通道不变。四颗灯着色按左上、右上、左下、右下各占一个角，相邻两角羽化过渡（显示层），不改变下发数据。

## 7. 状态文件、日志与版本提示

- 状态文件：`/storage/emulated/0/Android/data/com.monsterhalo.pub/files/halo_status.json`。
- 字段：`scene`、`mode`、`type`、`stages`、`attached`、`intercept_ok`、`threads`、`apply_ok`、`errno`、`pid`、`fw`、`last_ok`、`ts`；v22.9 新增 `hook_version`（运行中执行器版本）与 `proto`（`312` / `304` / `unknown`）；v23.0 新增 `anim_ver`、`anim_req`、`anim_on`、`anim_pattern`、`anim_speed_ms`、`anim_bright`、`anim_fps`、`anim_rev`、`anim_err`。
- 旧执行器缺少 `attached` 或 `intercept_ok` 时显示「旧执行器 · 未验证」；新状态包含 `intercept_ok` 与 `threads`。
- 状态文案：
  - 状态文件不存在、过期，或 `attached=0`：「未连接」。
  - 缺少 `attached` 或 `intercept_ok`：「旧执行器 · 未验证」。
  - `attached=1`、`intercept_ok=0`：「已连接 · 拦截异常」。
  - 拦截健康但最近一次下发失败（`apply_ok=0`）：「已连接 · 未生效」。
  - `attached=1`、`intercept_ok=1`、`apply_ok=1`：「已连接」。
  - 运行版本缺失或与内置版本不一致：状态胶囊第二行以更小淡色小字显示「执行器可更新」；未连接时不显示；不弹窗，不构成独立连接状态，基础状态与状态点颜色不变。
- 状态轮询随 App 生命周期暂停；状态读取为单次读取，读取后关闭流。
- 执行器日志：`/data/adb/monster_halo_pub/halo_hook_pub.log`。正常切段不写日志，只记录启动、attach、配置变化与限速后的错误；每次一键启动截断重建。
- 执行器连续 5 秒读不到 `halo.xml`（App 被卸载或数据被清）时灭灯并放行官方控制。文件存在但类型、大小、XML 结构或 `mode` 非法时立即关闭并放行；配置恢复合法后自动恢复。启动时没有 `halo.xml` 时，不使用默认颜色点灯。

## 8. 高级参数、filter 与体检包

「高级参数」为折叠面板，包含：

- 版本与协议（v22.9 起，小字）：第一行显示 App 版本与内置执行器版本（如 `App 23.0（238） · 内置执行器 23.0`），第二行显示运行中执行器版本与协议（如 `运行执行器 23.0 · 协议 312B`）；运行版本与内置版本不一致时，运行版本后追加「（可更新）」；未连接时显示 `运行执行器 未连接 · 协议 —`。运行版本与协议来自执行器状态（`hook_version` / `proto`），内置版本来自 APK 内的 `assets/halo_hook_pub.version`。
- 体检包（v22.9）：「高级参数」底部按钮「生成本地体检包」。按钮下方两行提示：「仅本机生成，不上传；含设备/系统、状态 JSON、filter 与日志尾部。」「root 项会只读读取，取不到会注明。」点击后后台采集（su 只读 filter 与日志，可能等待 root 授权），弹出标题为「本地体检包」的预览对话框，文本可选中，按钮为「复制」「保存」「分享」和系统「关闭」。
  - 内容：设备与系统信息（厂商、型号、设备代号、主板、硬件、产品、Android 版本与 SDK、安全补丁、系统构建号、显示构建、构建指纹、内核等）、App 版本、内置与运行执行器版本、协议、版本检查、状态 JSON 原文、root 读取状态、filter、日志尾部；root 字段取不到时标注「未获取」或「取不到」及原因；状态 JSON、filter、日志尾部有长度上限。
  - 保存：优先写「下载/MonsterHalo/halo_report_<日期-时间-毫秒>.txt」（Android 10+ 使用 MediaStore，不需要存储权限）；失败时写 App 外部私有目录。
  - 分享：系统文本分享。
  - 体检包只在本机生成，不自动上传，不新增权限，不含账号、序列号、IMEI 等个人标识。开头写明「Monster Halo 本地体检包」「仅本机生成，分享前自行检查」和不会自动上传的说明。分享前自行检查设备信息与日志。
- filter：`/data/adb/monster_halo_pub/filter`，启动时读取一次；修改后需重启执行器（点「重装 / 重启执行器」，或先停止再一键启动）生效。在 root shell 中修改该文件，例如 `echo block > /data/adb/monster_halo_pub/filter`、`echo pass-system > /data/adb/monster_halo_pub/filter`。不要以 `kill -9` 作为常规停止方式。
  - `pass-system`（默认）：光环开启时拦截官方 STOP，保护当前效果；官方其它状态命令不拦截。
  - `block`：光环开启时拦截官方状态改变命令（SET、参数、预烘焙、常亮、亮度、拾音），查询周期放行。关闭光环（含多段的关闭阶段）时，官方状态命令与 STOP 全部放行，官方氛围灯可正常关闭。
  - 两种 filter 下，只读查询命令均不拦截。
- 停止执行器（归还系统控制）：见第 9 节。
- 高级参数中的 `u18` 叠加会拖慢一轮；自定义模块手动快慢时的写入规则见第 4 节。

## 9. 停止执行器与卸载

- 在 App「高级参数」点「停止执行器（归还系统控制）」，或在顶部关闭光环（`mode=11`，含多段的关闭阶段）。
  - 停止前先关闭光环；停止后系统灯光服务接管，灯可能停在当前状态。
  - 仅关闭光环时，官方状态命令与 STOP 全部放行，官方氛围灯可正常关闭；执行器进程仍在运行。
- `halo_hook17` 与 `halo_hook_pub` 不能同时运行。对外版一键启动前检查 `halo_hook17`；停止时若 `halo_hook17` 仍在运行，App 报告系统控制未完全归还。
- 执行器是 `/data/adb/monster_halo_pub` 下的独立 root 进程。卸载 App 不停止、不删除执行器。卸载前在「高级参数」停止执行器，或关闭光环。
- 清理部署文件（root shell）：

  ```bash
  for p in $(pidof halo_hook_pub); do kill $p; done
  rm -f /data/adb/monster_halo_pub/halo_hook_pub /data/adb/monster_halo_pub/filter /data/adb/monster_halo_pub/halo_hook_pub.log /data/adb/monster_halo.lock /data/local/tmp/monster_halo.lock
  rmdir /data/adb/monster_halo_pub 2>/dev/null
  ```

- 临时 root 在重启后失效。重启后重新授权，再点「一键启动」。

## 10. 执行器访问范围

访问项：

- `SharedPreferences`（`/data/user/0/com.monsterhalo.pub/shared_prefs/halo.xml`）
- `ro.product.model`、`ro.build.display.id`（`getprop`）
- `/dev/vlight`：`V2505A` 固定 `ioctl(0xC1387612, 312 字节)`；`V2408A` 按 Android SDK 优先 312/304，失败回退；`ioctl(0x760F)` 停止
- `vlight-service`：ptrace attach，匹配并修改需要拦截的 ioctl 参数。光环开启时修改 STOP；`filter=block` 且光环开启时也修改官方状态命令（SET/参数/预烘焙/常亮/亮度/拾音），查询周期放行；关闭光环后完全放行
- `/sys/class/leds/aw22xxx_led/effect`：读取状态，值为 `0x00` 时写入 `1`
- `/data/adb/monster_halo_pub/filter`：只读
- `halo_anim` 控制文件：`/storage/emulated/0/Android/data/com.monsterhalo.pub/files/halo_anim`、`/data/local/tmp/halo_anim`（只读，取修改时间较新的一个）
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

## 11. 实时动画与脚本

主界面「实时动画」入口。需要先「一键启动」且光环开启，执行器为 23.0 或以上。页面提供 5 种图案：

- `gradient` 渐变流转：四种颜色沿灯环首尾相接循环流动。
- `chase` 四灯追光：亮点沿左上→右上→右下→左下绕圈。
- `trail` 拖尾：亮点后带三格渐暗尾迹。
- `step` 逐格点亮：四灯依次点亮，全亮后从头开始。
- `breathe2` 双色呼吸：用颜色 1、2 在双色间整体呼吸。

页面可调四灯颜色、亮度和速度。速度滑块 300–10000ms，控制文件允许 100–30000ms；亮度 0–100。开始后执行器按约 30fps 逐帧发 type 0 常亮包。点「停止」或返回动画页写 `on=0`，执行器恢复原来的灯效；切到后台不主动写停止。熄屏持续没有真机验证。执行器 23.0 与 App 页面未做完整真机验收，见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md)。

控制文件位于 `/storage/emulated/0/Android/data/com.monsterhalo.pub/files/halo_anim`；也支持 `/data/local/tmp/halo_anim`，两处取修改时间较新的一个。执行器约 150ms 重读一次。格式：

```
HALOANIM 1
rev=1
on=1
pattern=gradient
speed_ms=1500
bright=100
c0=FFFF2979
c1=FFFF0000
c2=FFFFD400
c3=FF9C27FF
```

- `pattern`：`gradient` / `chase` / `trail` / `step` / `breathe2`，或 `0`–`4`。
- `speed_ms`：100–30000；`bright`：0–100；`c0`–`c3`：6 或 8 位十六进制 ARGB。
- `on=0` 停止并恢复旧灯效；`rev` 变化后执行器确认新参数。
- 控制文件缺失、非法或超大时，执行器保留上一份有效配置；`anim_err` 记录原因。
- 脚本写入时先写临时文件再改名，避免执行器读到半个文件。

仓库里的 `tools/haloctl` 可直接写控制文件：

```bash
tools/haloctl on --pattern chase --speed 1200 --bright 80 --colors FFFF2979,FFFF0000,FFD40000,FF9C27FF
tools/haloctl off
tools/haloctl show
```

`haloctl` 默认写 `/data/local/tmp/halo_anim`。若同时保留了 App 的 `halo_anim`，执行器取修改时间较新的一个；不用脚本时执行 `haloctl off`，避免旧脚本文件在下次启动时重新生效。写 `/data/local/tmp` 或 App 外部目录并运行执行器需要 root。

## 12. 问题反馈

- 先查 [FAQ.md](FAQ.md) 与 [KNOWN-ISSUES.md](KNOWN-ISSUES.md)。
- 反馈附：App 版本、执行器版本、协议、机型、系统构建号、内核版本，以及「高级参数」导出的体检包文本。分享前删除隐私内容；不要贴账号、序列号、IMEI 或密钥。
- Issue 表单见 `.github/ISSUE_TEMPLATE/`；贡献流程见 [CONTRIBUTING.md](../CONTRIBUTING.md)。
