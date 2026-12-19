玩机小白，有漏洞勿喷 😢

# Monster Halo

iQOO 13（V2408A）后盖 Monster Halo 光环控制工具，并含 iQOO 15（V2505A）理论适配。Android 应用负责界面、参数和状态显示；root 执行器负责灯光下发和 HAL 停止拦截。

> **iQOO 15 重要声明：本版对 iQOO 15 的支持未在任何一台 iQOO 15 真机上进行过测试，仅通过海外版 OOS6 全量包（`PD2505F_A_16.0.22.3.W20`）静态反推。机型识别、312 字节命令、四灯映射、单线程服务、亮度和官方命令拦截都可能在真机上与推断不同，不能把 iQOO 15 当成已验证支持。**

当前版本：v22.8（versionCode 236）。v21.17 起应用包名改为 `com.monsterhalo.pub`，旧版不能直接覆盖升级，需要安装新包；旧版里的模块和配置不会自动带过去。

## 验证环境

| 项 | 值 |
|---|---|
| 机型 | iQOO 13（V2408A） |
| 系统 | OriginOS 7 / Android 17 |
| 版本号 | `PD2408D_A_17.2.13.3.W10` |
| 另已验证 | Android 16 / OriginOS 6（`PD2408D_A_16.1.15.3.W10`，抖音 @抉择） |
| root | KernelSU 临时内核 root |
| 执行器 | `halo_hook_pub` 22.8（package `com.monsterhalo.pub`） |
| iQOO 15（V2505A） | **仅海外 OOS6 全量包静态反推，未在任何 iQOO 15 真机上测试** |

## 组成

- `app/`：Android 应用源码，包名 `com.monsterhalo.pub`，minSdk 26，targetSdk 37。
- `app/assets/halo_hook_pub`：AArch64 静态执行器，由 `src/halo_hook_pub.c` 编译。
- `src/halo_hook_pub.c`：对外版执行器源码。
- `src/halo_hook17.c`：自用版执行器源码，与对外版有三处路径常量不同。
- `docs/`：技术原理解析，包含 312/304 字节结构、ioctl、ptrace 和 prefs 说明；驱动/HAL 反汇编记录见 `docs/OriginOS6-OOS7-vlight驱动逆向.md`（含 OOS5 补充）；iQOO 15 全量包取证见 `docs/iQOO15-vlight-全量包取证与接口笔记.md`。

运行方式：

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

`HaloPreview` 为界面示意，不读取硬件状态。模式 1–4 对应 type 3 渐变（周期不同），模式 5/6 对应 type 5 流光。前两颗颜色在显示上互换：当前的红色画在左上、紫色画在右上；颜色区前两颗颜色球也互换，编号仍按从左到右 1、2、3、4，底色数据、时序和下发通道不变。

## 现有预设效果实际使用的 type

App 原有的 8 个预设效果和底层的 type 映射保持不变；它们现在是效果区里的普通模块，也可以移动位置或删除。执行器真正写入 312/304 字节包 `type` 字段的编号如下：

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

模式 1–4 的差别是时间参数与固定周期，硬件 type 都是 3。模式 2/3/4 的周期分别固定为 1.2/0.9/0.5 秒。

## 灯效类型与官方 WorkMode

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

官方 WorkMode 还有 FLASH、FLASH_CYCLE、LASER、LASER_CYCLE；当前这条底层控制方式没有接入它们，所以 Type 7–10 在界面上置灰、不能选择。系统版本也不同：OriginOS 6 的 WorkMode 只有 0–8，没有激光模式；OriginOS 7 才有 0–10。

四颗灯各自设置也有适用范围：

- Type 0（常亮）：四颗灯的颜色可以分别设置，快慢设置不生效。
- Type 1、2（呼吸类）：只用第一颗灯的颜色和快慢，后三颗的单独设置不生效。
- Type 3–6（跑马/流光及循环）：四颗灯的颜色和快慢都会分别生效。

现有的 8 个预设不受影响，仍按原来的底层 type 映射工作。预设和底层 type 的对应关系见上一节。

App 在“效果”卡片的模块下面放了一个“+”方框。点开后进入灯效选择列表：Type 0–6 显示实际效果名，Type 7–10 置灰。点一个可用类型会进入模块编辑：可以改模块名称、调节能生效的每颗灯快慢；最后必须点一次「保存」，模块才会生成并出现在效果区（如果该 Type 已有模块则更新它）。每颗灯的快慢默认是 0.25/0.50/0.75/1.00 秒。名称默认是 `Type N`，留空也回到默认名。

效果区里的所有模块（包括原有 8 个预设）都可以长按：上移、下移、移到最前、移到最后或删除。选择列表底部有「恢复默认模块」，会补回并重置为 8 个预设在前、自定义模块在后，自定义模块会保留。

选中模块后，执行器使用对应 type 和每颗灯的快慢值，总时长固定为实验值 `0x7FFFFFFF`、`repeat=-1`；此时速度滑杆和全局 `u18` 不参与实际下发。颜色、亮度仍按当前选择。自定义模块覆盖期间多段不生效；选择原有效果或启用多段会退出覆盖。`HaloPreview` 仍按基础效果示意，不代表实际动画。

## 兼容性

- **iQOO 15（V2505A）**：仅按海外 OOS6 `PD2505F_A_16.0.22.3.W20` 全量包静态反推。驱动 `leds-aw22xxx.ko` 的自定义命令只接受 312 字节 `ioctl(0xC1387612)`；官方 `setMutiLightEffect` 也只发这一条 312 字节命令。**未在任何 iQOO 15 真机上测试；国行 OOS7 只有增量包，未完整还原 vendor。**
- Android 17 / OriginOS 7（OOS7）/ 内核 6.6.127（`PD2408D_A_17.2.13.3.W10`）：驱动的命令表只接受 312 字节 `ioctl(0xC1387612)`，主测试机实测可用。
- Android 15 / OriginOS 5（OOS5）/ 内核 6.6.57（`PD2408_A_15.0.26.6.W10.V000L1`）：全量包静态核对显示驱动与 vlight-service 都只接受 304 字节 `ioctl(0xC1307612)`，STOP 为 `0x760F`；AIDL V2 库、init、VINTF manifest 与 OOS6 逐字节一致。v22.7 起按 Android SDK 35 优先发 304。**尚未在 Android 15 真机上实测。**
- Android 16 / OriginOS 6（OOS6）/ 内核 6.6.89（`PD2408D_A_16.1.15.3.W10`）：驱动的命令表只接受 304 字节 `ioctl(0xC1307612)`，前 296 字节布局相同。**抖音 @抉择** 已在该版本上实测通过；v22.0 起按 Android SDK 36 优先发 304，不再先故意发一次 312。
- OOS6 `16.1.19.14.W10` 的服务静态核对：SET 用 `0xC1307612`、vlight 的 STOP 用 `0x760F`；`0x4020760F` 是发给 `/dev/blight` 的另一路，不是 vlight。该服务启动时调用 `ABinderProcess_setThreadPoolMaxThreadCount(0)` 后进入线程池；它链接 AIDL V2 库（OOS7 是 V3），执行器按 syscall 拦截，不依赖接口版本。这仍是静态核对，不是 OOS6 真机复测。
- 两代官方固件的 `vendor_boot` 里驱动文件同名：`lib/modules/leds-aw22xxx.ko`。静态反汇编显示命令分发逻辑基本一致，差异是编译进驱动的 ioctl 结构大小（304 / 312）；传错大小时命令校验直接返回 `EPERM`，不读取用户缓冲区，也不发起 I²C 读写；在节点正常打开的路径上，分发前会调用一次 `cancel_work_sync`。详见 `docs/OriginOS6-OOS7-vlight驱动逆向.md`。
- Android 15 早期测试（`PD2408_A_15.0.26.0.W10.V000L1`）中 312 字节命令返回 `EPERM`；与上述 304 静态核对一致。
- 其它机型与系统版本未验证。

## 机型与系统检查

- App 读取 `Build.MODEL`。`V2408A` 和 `V2505A` 放行；其它机型拒绝启动。
- `V2505A` 每次启动前会弹出强制确认：本版仅通过全量包反推、未在任何 iQOO 15 真机上测试。取消则不启动。
- 执行器读取 `ro.product.model`，按机型选择协议：`V2505A` 固定 312 字节且不回退 304；`V2408A` 继续按 SDK 优先 312/304 并回退。
- Android 15、16 与 17 放行；其它 Android 版本显示“未验证”提示，确认后仍可继续尝试。

## 使用

1. 先把 `HaloControlPub.apk` 放到 `/data/local/tmp`，再从那里安装（从 `/sdcard` 直接 `pm install` 可能因 system_server 对 FUSE 无权限失败）：

   ```bash
   cp /sdcard/Download/HaloControlPub.apk /data/local/tmp/h.apk
   pm install -r -t /data/local/tmp/h.apk
   ```

   用电脑时先 `adb push HaloControlPub.apk /data/local/tmp/h.apk`，再执行 `adb shell pm install -r -t /data/local/tmp/h.apk`。
2. 打开 App，点击「一键启动」，在 root 管理器中授权。
3. 选择效果、颜色和亮度。点效果区下面的“+”，选一个可用灯效（Type 0–6），进模块编辑改名称/每颗灯的快慢（也可以不改），点「保存」生成模块；长按效果区里的模块可以移动或删除。
4. 在「多段编排」里点「+ 添加一段」。每段可选预设灯效或可用官方灯效（Type 0–6），四颗灯分别改颜色；能生效的每颗灯快慢也能分开调：往右调大更慢，往左调小更快；这一段亮多久也能单独调。不适用当前灯效的项目会置灰并在界面上写明。最多 8 段。

补充说明：

- 临时 root 在重启后失效。重启后需要重新授权并再点击一次「一键启动」。
- 更换执行器版本或一键启动失败时，使用顶部「重装 / 重启执行器」。
- 一键启动部署到 `/data/adb/monster_halo_pub/`，并在 `/data/adb/monster_halo.lock` 申请单实例锁（公私两版共用，锁文件所在目录只有 root 可写）。
- App 在执行器启动前会把当前界面配置写入 `halo.xml`，首次使用即使没改过任何设置也能正常启动。
- 执行器连续 5 秒读不到 `halo.xml`（App 被卸载或数据被清）会灭灯并放行官方控制；文件存在但类型、大小、XML 结构或 `mode` 非法时会立即关闭并放行，配置恢复合法后自动恢复。启动时没有 `halo.xml` 也不会用默认颜色点灯。
- 一键启动不覆盖已有的 `/data/adb/monster_halo_pub/filter`。文件不存在时写入 `pass-system`。
- `filter=block` 只在光环开启时拦截官方状态改变命令（SET、参数、预烘焙、常亮、亮度、拾音）；查询周期继续放行。关闭光环（包括多段中的关闭阶段）时，官方状态命令和 STOP 全部放行，官方氛围光效能正常关闭。
- `halo_hook17` 与 `halo_hook_pub` 不能同时运行。对外版一键启动前会检查 `halo_hook17`；停止时若 `halo_hook17` 仍在运行，会如实报告系统控制未完全归还，不会谎报已归还。
- 状态文件为 `/storage/emulated/0/Android/data/com.monsterhalo.pub/files/halo_status.json`。旧执行器缺少 `attached` 或 `intercept_ok` 字段时，App 显示「旧执行器 · 未验证」；新状态带 `intercept_ok` 和 `threads`，只有 `attached=1` 且 `intercept_ok=1` 才显示「已连接」。
- 执行器日志在 `/data/adb/monster_halo_pub/halo_hook_pub.log`。正常切段不写日志，只记录启动、attach、配置变化和限速后的错误；每次一键启动会截断重建。
- 模块的顺序和删除只影响主效果网格；多段里的每一段可以选预设或可用官方灯效（Type 0–6）。官方 Type 3–6 会逐颗使用四色和快慢；Type 0 常亮只用四色、不含快慢；Type 1/2 只用第一颗灯的颜色和快慢。界面会直接显示哪些设置不生效。「试听全部效果」仍按原有 8 个预设工作。
- 每个灯效 Type 目前只对应一个自定义模块；再次保存是更新。
- 手动调每颗灯快慢时，统一为每颗灯一个秒数，写入 `t1=t2=t3=t4`、`u18=0`，没有逐阶段的 `u18` 调节。

## 构建

需要 JDK 17 或 21（本仓库在 JDK 17 上验证；build-tools 35 的 D8 在 JDK 25 上会崩溃）、Android SDK（platform 37、build-tools 35，d8 使用 35，脚本默认优先使用 SDK 里的 d8/apksigner）、`zip`、`readelf`、`sha256sum` 和 keystore。仓库不包含签名密钥。

```bash
keytool -genkey -v -keystore keystore.jks -alias halo \
  -keyalg RSA -keysize 2048 -validity 10000

export ANDROID_HOME=$HOME/Android/Sdk
export KS=$PWD/keystore.jks
export KS_PASS='你的密码'
export KEY_ALIAS=halo

./build-hook.sh    # 改了 C 执行器时需要；会重新生成 src/halo_hook_pub.sha256
./build-pub.sh
```

产物：`HaloControlPub.apk`。当前版本两个二进制的 SHA-256 见根目录 `SHA256SUMS`；执行器构建哈希见 `src/halo_hook_pub.sha256`。`build-pub.sh` 会校验执行器架构/路径/哈希、证书指纹、v2/v3 签名、zipalign、包名版本和 APK 内执行器哈希，全部通过后才替换正式 APK。

可选环境变量：`BT_DIR`、`ANDROID_JAR`、`D8_JAR`、`APKSIGNER_JAR`、`HOOK_HASH_FILE`、`KEY_PASS`、`VERSION_CODE`、`VERSION_NAME`、`SOURCE_DATE_EPOCH`。签名口令只通过 `KS_PASS` / `KEY_PASS` 环境变量传给 apksigner，不进入命令行参数。

`SOURCE_DATE_EPOCH` 默认取当前提交时间。本机在固定 JDK 17 + SDK 35 工具链下连续两次构建得到相同 APK SHA-256；尚未承诺跨操作系统/工具链版本的逐字节复现。每次构建的工具链版本和 jar 哈希记录在 `out-pub/build-info.txt`。

### 构建执行器

`app/assets/halo_hook_pub` 由 `src/halo_hook_pub.c` 编译：

```bash
./build-hook.sh
# 交叉编译：CC=aarch64-linux-gnu-gcc ./build-hook.sh
```

`build-hook.sh` 使用 `-static-pie`、stack protector、FORTIFY_SOURCE、RELRO/NOW 和 strip，并以 `-Wall -Wextra` 编译；编译后强制用 `readelf` 校验 AArch64，并检查二进制内只有对外版包名路径，结果不符时不替换现有资产。成功后会更新 `src/halo_hook_pub.sha256`。

`src/halo_hook17.c` 与 `src/halo_hook_pub.c` 有三处路径常量不同，使用相同编译参数。

### 回归测试

```bash
./tests/run-tests.sh
```

测试覆盖 prefs 严格解析（模块名文本不能冒充 `mode`、截断 XML / 越界 mode 不会覆盖上一次有效状态、FIFO 在 `O_NONBLOCK` 下不会阻塞读取），以及机型档位（V2505A 只走 312、V2408A 保持 SDK 35/36 优先 304）和官方动作命令拦截名单（0x7610 查询必须放行、STOP 不误判）。测试只依赖本机 C 编译器，不需要 Android SDK、keystore 或真机。

APK 使用新的签名证书，SHA-256：`DE:B3:09:4B:79:77:8A:51:24:31:89:C7:9C:D2:13:18:7B:9E:3E:7E:AE:15:74:11:46:87:78:02:03:3E:B0:5F`（keystore alias `halo`）。`build-pub.sh` 默认固定校验该指纹，不匹配时不会产出新 APK。v21.17 更换了包名和签名证书，旧版 APK 无法覆盖升级。

`--target-sdk-version 37`。App 只申请 `VIBRATE`，状态文件写在 App 自己的外部私有目录，不需要存储权限；Android 15+ 的强制 edge-to-edge 已通过 `WindowInsets` 给状态栏/导航栏留出间距。

## 目录

| 路径 | 说明 |
|---|---|
| `app/` | 对外版 Android 源码 |
| `app/assets/` | 后盖图、四角光环遮罩、预编译执行器 |
| `src/halo_hook_pub.c` | 对外版执行器源码 |
| `src/halo_hook17.c` | 自用版执行器源码 |
| `src/halo_hook_pub.sha256` | 构建门禁使用的执行器哈希清单 |
| `build-pub.sh` | 构建 APK |
| `build-hook.sh` | 构建执行器（需要 aarch64 工具链） |
| `tests/` | prefs、机型协议和官方命令判断回归测试 |
| `docs/` | 技术文档 |

## 执行器访问范围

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

## 卸载

执行器是 `/data/adb/monster_halo_pub` 下的独立 root 进程。卸载 App 不会停止或删除执行器。

先在 App 的「高级参数」中点击「停止执行器（归还系统控制）」，或先关闭光环，再卸载。需要清理部署文件时，在 root shell 中执行：

```bash
for p in $(pidof halo_hook_pub); do kill $p; done
rm -f /data/adb/monster_halo_pub/halo_hook_pub /data/adb/monster_halo_pub/filter /data/adb/monster_halo_pub/halo_hook_pub.log /data/adb/monster_halo.lock /data/local/tmp/monster_halo.lock
rmdir /data/adb/monster_halo_pub 2>/dev/null
```

## 适用范围

本工具只在 iQOO 13（V2408A）上做过真机验证。**iQOO 15（V2505A）是理论适配，未在任何一台 iQOO 15 真机上测试，仅通过海外版 OOS6 全量包静态反推，不能视为已验证支持。**

Android 17 / OriginOS 7 / 内核 6.6.127（`PD2408D_A_17.2.13.3.W10`）为 iQOO 13 主测试环境；Android 16 / OriginOS 6 / 内核 6.6.89（`PD2408D_A_16.1.15.3.W10`）的 304 字节协议由 **抖音 @抉择** 实测后授权合入。Android 15 / OriginOS 5 / 内核 6.6.57（`PD2408_A_15.0.26.6.W10.V000L1`）已做全量包静态核对，尚未真机实测。v22.0 起另对 OOS6 16.1.19.14 与 OOS7 17.2.13.3 的 vlight HAL / `leds-aw22xxx.ko` 做了静态核对；v22.1 基于代码审计收紧了锁范围、目标进程校验和发布门禁。其它机型、系统版本和修改后的系统未验证。

使用前请确认设备型号和系统版本与上表一致。运行需要 root 权限；临时 root 在重启后失效。

## 致谢

- **抖音 @抉择**：提供并授权合入 OriginOS 6 / Android 16 / 内核 6.6.89 的 304 字节协议适配与真机验证。

## 许可证

MIT License，见 [LICENSE](LICENSE)。允许使用、修改和再分发；需要保留版权声明和许可声明。

## 版本记录

> v22.2 及更早版本把界面里的 Type 0–10 称作官方 WorkMode，并把 7–10 当作可用灯效；v22.3 已按实际效果重命名，并把 7–10 置灰。旧版本记录保留当时的写法。

### v22.8（versionCode 236）- 2026-12-19

- **iQOO 15（V2505A）理论适配：未在任何一台 iQOO 15 真机上进行过测试，仅通过海外版 OOS6 全量包 `PD2505F_A_16.0.22.3.W20` 静态反推；不能视为已验证支持。**
- 执行器 22.8：按 `ro.product.model` 区分档位。V2408A 继续按 SDK 35/36 优先 304、SDK 37 优先 312 并保留回退；V2505A 固定 312（`0xC1387612`），失败直接报错，不再尝试 304。`--check-device` 会输出 profile/sdk/preferred/experimental_iqoo15。
- 执行器：`filter=block` 的拦截名单升级为官方 vlight-service 的全部状态命令（参数、预烘焙、常亮、亮度、自定义、拾音），查询周期 `0x7610` 继续放行；STOP 仍单独拦。
- App：V2505A 每次启动前强制弹出“仅通过全量包反推，未真机测试”的确认；取消则不启动。机型检查、页脚与注释同步。后盖预览仍沿用 iQOO 13 示意。
- 文档：新增 `docs/iQOO15-vlight-全量包取证与接口笔记.md`，记录 4 颗 RGB、312 字节官方自定义路径、AIDL/驱动/HAL 命令清单和 4 灯字段。
- 回归测试：新增机型协议档位和官方命令拦截判断的 host 测试。
- 版本号：v22.8（versionCode 236）。

### v22.7（versionCode 232）- 2026-12-19

- Android 15 / OriginOS 5：适配 iQOO 13 的 304 字节 vlight 路径。全量包 `PD2408_A_15.0.26.6.W10.V000L1` 静态核对显示，驱动 `leds-aw22xxx.ko` 与 vlight-service 都只使用 `0xC1307612`（304 字节），STOP 为 `0x760F`；AIDL V2 库、init、VINTF manifest 与 OOS6 逐字节一致。
- 执行器：`halo_hook_pub` 22.5；SDK 35/36 优先发 304 字节包，SDK 37 仍优先 312，回退逻辑不变。
- App：Android 15 直接放行，不再弹“未验证的系统版本”；页脚和说明同步。
- 说明：本版 Android 15 只做全量包静态核对与本地构建验证，没有在 Android 15 真机上实测。
- 版本号：v22.7（versionCode 232）。

### v22.6（versionCode 231）- 2026-12-19

- 预览：前两颗颜色的条条互换显示，当前红色在左上、紫色在右上；3、4 号位置不变。
- 颜色区：前两颗颜色的球互换显示，编号恢复为从左到右 1、2、3、4；左上、右上位置标签不变。
- 只改显示，底层颜色数据、时序和下发值都不变；执行器没有改。
- 版本号：v22.6（versionCode 231）。

### v22.5（versionCode 230）- 2026-12-19

- 颜色区：只把圆圈里的编号 1 和 2 对调，显示为 2、1、3、4；下面「左上 / 右上 / 左下 / 右下」的位置标签保持不变。
- 预览：四角着色和颜色位置完全沿用 v22.4，没有移动任何灯位；颜色、亮度、时序和下发数据也都不变。
- 版本号：v22.5（versionCode 230）。

### v22.4（versionCode 229）- 2026-12-19

- 预览：四颗灯的着色从“上、右、下、左各占一条边”改为“左上、右上、左下、右下各占一个角”；相邻两角的颜色在环上混合过渡，不再互相盖住。
- 颜色区：1–4 号灯下方直接标出「左上 / 右上 / 左下 / 右下」，点预览里的灯位也按这四个角对应，和实测的下发顺序一致。
- 界面：光环预览只改显示，不动颜色、亮度和下发数据；原有预设、模块和多段继续使用。
- 版本号：v22.4（versionCode 229）。

### v22.3（versionCode 228）- 2026-12-19

- 灯效：查明界面里的 Type 0–10 不是官方 WorkMode 编号，而是底层灯效类型；Type 0–6 的实际效果是常亮、呼吸、呼吸循环、跑马、跑马循环、流光、流光循环。界面现在显示实际效果名，不再假装它们是 WorkMode 编号。
- 灯效：Type 7–10 当前这条控制方式调不了，选择列表里改为置灰不可用；旧的 Type 7–10 自定义模块不再显示，旧分段里用到 7–10 的官方段会在打开 App 时清理。原来的 Type 0–6 模块和分段继续可用。
- 灯效：常亮不看快慢；官方呼吸类只用第一颗灯的颜色和快慢；跑马/流光类才逐颗使用四颗灯的参数。模块编辑和多段编辑会直接写明，并把不适用的滑块置灰。
- 文档：补上 OOS6 与 OOS7 的模式集合差异（OOS6 没有激光，OOS7 有 WorkMode 9/10，但当前控制方式未接入）；更正了常亮/呼吸/跑马/流光的编号对应关系。修正 OOS6 笔记里把 `/dev/blight` 的 `0x4020760F` 误写成 vlight STOP 的说法，vlight 的 STOP 是 `0x760F`。
- 版本号：v22.3（versionCode 228）。

### v22.2（versionCode 227）- 2026-12-19

- 多段：每一段可以选择预设灯效，也可以选择官方灯效（0–10），不再限定只用原来的预设。
- 多段：每一段的四颗灯颜色可以分别改，每颗灯的快慢也可以分别调；这一段亮多久单独设置。
- 多段界面不使用“时序”等内部说法，改为“每颗灯的快慢”“这一段亮多久”，并直接写明：往右调大更慢，往左调小更快；四颗灯设成不一样会前后错开，像流动或拖尾。
- 兼容：新格式写入 `stages2`，同时继续写旧 `stages`；旧配置或旧执行器仍能读取，损坏的 `stages2` 会回退旧格式。原有每次保存、最多 8 段、长按管理和恢复默认等行为不变。
- 执行器：旧预设段未手动改快慢时继续按原效果自动变化；手动调快慢后按四颗灯各自设置；官方灯效段使用该段自己的四颗灯快慢。
- 版本号：v22.2（versionCode 227）。

### v22.1（versionCode 226）- 2026-12-19

- 执行器：把 prefs 读取、effect 节点访问和 `/dev/vlight` ioctl 移出全局锁；锁内只做参数快照与结果提交。ptrace 主线程在目标已停住时不再等待 I/O 锁，修复可能挂住 `vlight-service` 的可用性风险。
- 执行器：PREFS 以非阻塞方式打开并要求是大小受控的常规文件；XML 只在内存中解析，要求合法 `mode` 和 `<map>` 结构。损坏或截断的配置会立即熄灭并放行官方控制，不再按默认常亮处理。
- 执行器：接管前校验 `vlight-service` 的 exe、argv0、UID 1000 和线程数；只接管单线程服务，发现多线程时拒绝接管并尽快放行。syscall/寄存器读取失败、PTRACE 关键失败和 detach 失败都会降级为未接管；状态新增 `intercept_ok`。
- 执行器：watcher 创建失败、机型属性读取失败直接退出；prefs 缺失 5 秒仍按原逻辑关闭；补上状态 JSON 转义、写入结果检查和错误日志限速。
- App：一键启动先写临时文件、`cmp` 校验、停旧进程，再原子替换；su 的 stdout/stderr 改写到临时文件，避免管道写满后卡到超时。查找和停止都会检查另一版执行器；停止时若 `halo_hook17` 仍在，会如实报告系统控制未完全归还。
- App：删除最后使用的预设后，重新开灯不会再复活已删模式；载入时校验 `mode`、`lastMode` 和多段模式/时长；SharedPreferences 类型损坏不再让启动崩溃；状态读取改为单次读取并正确关闭流，状态轮询随生命周期暂停。
- 构建：默认使用 SDK 35 的 D8/apksigner 和 JDK 17/21；`build-hook.sh` 生成执行器哈希清单，`build-pub.sh` 校验证书指纹、v2/v3 签名、zipalign、包名版本、执行器架构/路径/哈希和内嵌资产哈希，全部通过才替换正式 APK。签名口令改由环境变量传入，不再出现在命令行。
- 测试：新增 `tests/run-tests.sh`，覆盖 prefs 严格解析、模块名冒充 `mode`、截断/越界配置和 FIFO 读取不阻塞。
- 文档：补 `/data/local/tmp` 安装步骤，修正 `_IOWR`、`cancel_work_sync` 条件、OOS6/OOS7 内核版本与方法数量等描述，并删除 README 中“历史已重写”的不实声明。
- 版本号：v22.1（versionCode 226）。

### v22.0（versionCode 225）- 2026-12-19

- 逆向：核对 OOS6 全量包 16.1.19.14 和 OOS7 实机 17.2.13.3 的 vlight HAL、AIDL V2/V3 库、`vendor_boot` 中的 `leds-aw22xxx.ko`。两代驱动命令表分别只接受 304 字节 `0xC1307612` 和 312 字节 `0xC1387612`；OOS6 收到 312 时在命令校验处直接返回 `EPERM`，没有读取用户缓冲区或发起 I²C。在节点正常打开的路径上，两代驱动命令分发前都会执行一次 `cancel_work_sync`，这一点已写明，避免把它误称为“完全零副作用”。
- 执行器：启动时读取 `ro.build.version.sdk`；Android 16（SDK 36）优先 304 字节，Android 17（SDK 37）优先 312 字节，判断失败仍回退另一协议并缓存。OOS6 首次下发不再故意先打一次 312。
- App：Android 16 与 Android 17 都直接放行，其它版本才弹“未验证”确认框；页脚与源码注释同步。root 提示从“请打开面具”改为通用“root 管理器”。
- 文档：新增 `docs/OriginOS6-OOS7-vlight驱动逆向.md`，更新兼容性、技术原理和版本信息。原有 8 个预设、自定义 Type 0–10、时序/多段/保存/长按管理功能保持不变。
- 升级安装后请点一次「一键启动 / 重装重启执行器」，让 APK 内置的新执行器重新部署；旧执行器进程不会自动替换。
- 版本号：v22.0（versionCode 225）。

### v21.19（versionCode 224）- 2026-12-19

- 执行器：新增 OriginOS 6 / Android 16（内核 6.6.89，`PD2408D_A_16.1.15.3.W10`）的 304 字节协议支持。首次下发先试 312 字节 `ioctl(0xC1387612)`，失败后自动回退到 304 字节 `ioctl(0xC1307612)`，并缓存协议，日志记录 `proto=OOS6 304B`。
- 执行器：STOP 拦截改为比较低 16 位，兼容 OOS6 HAL 的 `0x4020760F` 和 OOS7 的 `0x760F`。
- 执行器：`filter=block` 的官方 SET 名单加入 `0xC1307612`。
- 协议细节来自 **抖音 @抉择** 对 OOS6 真机的实测适配，已获授权合入；本版仍保留 OOS7 的 312 字节路径和原有功能。
- 版本号：v21.19（versionCode 224）。

### v21.18（versionCode 223）- 2026-12-18

- 执行器：用 `PTRACE_GET_SYSCALL_INFO` 判断 syscall 停点是进入还是退出，修复 attach 到阻塞中的 vlight-service 时奇偶翻转导致 `attached=1` 但拦截静默失效的问题。
- 执行器：prefs 消失超过 5 秒自动灭灯并放行官方 STOP；启动时没有 prefs 不再用默认颜色点灯；prefs 恢复后自动重新读取。
- 执行器：锁文件从 `/data/local/tmp/monster_halo.lock` 移到 root-only 的 `/data/adb/monster_halo.lock`，并加 `O_NOFOLLOW`；prefs、状态临时文件、filter、sysfs 节点也使用 `O_NOFOLLOW`。
- 执行器：正常切段不再逐次写 `[apply]` 日志，成功日志限速，错误日志有上限；pub 日志文件名改为 `halo_hook_pub.log`。
- 执行器：312 字节包改用 `memcpy` 写 uint32，消除未对齐指针和严格别名问题；修正 ioctl 参数注释（改的是 x1/request，不是 fd）；状态文件增加 `threads`。
- 执行器：命中拦截前用 `/proc/<pid>/fd/<fd>` 的 char 设备号确认 fd 确实指向 `/dev/vlight`，不再只凭 cmd 匹配；读不到 `/proc` 时回退旧行为，避免误伤拦截。
- 执行器：使用 `-static-pie`、stack protector、FORTIFY_SOURCE、RELRO/NOW、strip 和 `-Wall -Wextra` 构建。
- App：一键启动前先保存当前配置文件；RootHook 的流改为 try-with-resources；删除未使用且无超时的 `hasRoot()`；改进 su 路径探测；状态匹配不再把 `pid` 前缀误配成别的进程。
- 文档：同步锁、日志、状态字段、调试行为和构建参数。

### v21.17（versionCode 222）- 2026-12-18

- 包名改为 `com.monsterhalo.pub`，并更换新的签名证书。这是新的应用包，不能直接覆盖旧版；旧版里的模块和配置不会自动带过去。
- 执行器内置的 SharedPreferences 和状态文件路径同步切换。
- 功能不变：官方 Type 0–10、模块、滑块、多段和原有 8 个预设都保持原样。

### v21.16（versionCode 221）- 2026-12-18

- 执行器：关闭光环（`mode=11`，含多段关闭阶段）时不再拦截官方 STOP，修复官方氛围光效打开后关不掉的问题。
- 执行器：光环开启时继续保护我们的效果，STOP 拦截逻辑不变；`filter=block` 行为不变。
- 文档：更新关闭光环时官方 SET/EFF/STOP 全部放行的说明。

### v21.15（versionCode 220）- 2026-12-18

- App：点“+”先选 Type，再进统一模块编辑；名称和四灯滑块可以不改，点一次「保存」即生成模块。
- App：保留「由于驱动问题，不同的 type 接口可能表现出一样的效果」的提示。
- App：效果区所有模块（包括 8 个预设）都可以长按上移、下移、移到最前/最后或删除；选择列表底部增加「恢复默认模块」。
- App：模块保存后自动选中并应用；每个 Type 仍对应一个模块。
- 文档：同步统一保存流程、驱动提示和模块移动/删除说明。

### v21.14（versionCode 219）- 2026-12-18

- App：时序编辑改成四灯各一条可拖动滑块，增加“时序是什么、调了会怎样”的简短说明。
- App：滑块范围 0.05–10.00 秒，每个灯实际写入 `t1=t2=t3=t4`、`u18=0`。
- App：保存时序后自动关闭开发界面、选中并应用新模块，修复保存后看不到模块的问题。
- 构建：targetSdk 从 27 升到 37，compileSdk 37；Android 15+ 的强制 edge-to-edge 已做系统栏 inset 适配。只申请 `VIBRATE`，其余使用 App 私有目录，不需要新增权限。
- 文档：同步滑块说明、自动生成/切换模块的流程和 targetSdk 37 说明。

### v21.13（versionCode 218）- 2026-12-18

- App：每个官方 type 增加四灯 `t1,t2,t3,t4,u18` 自定义时序编辑，默认填入测试时序。
- App：保存时序后自动在效果区生成一个同款自定义模块，名称使用自定义名称或默认 `Type N`；每个 type 只保留一个模块，可修改或移除。
- App：自定义模块和原有 8 个效果一起显示、选择，原有 8 个预设的效果映射不变。
- 执行器：选中有自定义时序的 type 时，按四灯时序下发；`totalTime=0x7FFFFFFF`、`repeat=-1`。未配置时序时保持原逻辑。
- App：移除「诊断信息」入口以及 Android 侧诊断拉取代码。
- 文档：同步说明自定义时序、自动模块和现有预设实际使用的 type。

### v21.12（versionCode 217）- 2026-12-18

- App：效果区 8 个模块下方新增“+”方框，点开后进入官方 Type 0–10 开发界面。
- App：开发界面写明这些 type 从官方接口扒出、开发者没有逐一试过、可自行探索。
- App：默认名称为 `Type 0`…`Type 10`，每个 type 都可以改名并保存。
- App：原有 8 个效果、颜色、亮度、多段和试听逻辑保持原样。
- 执行器：新增 `work_mode_on` / `work_mode` 覆盖，只替换 312 字节包里的 `type`。
- 执行器：效果指纹包含官方 type；状态文件增加最近一次实际下发的 `type`。
- 文档：列出原有预设实际使用的 type，并补充官方 WorkMode 枚举来源和未逐一对比测试的说明。

### v21.11（versionCode 216）- 2026-12-18

- 执行器：`filter=block` 仅在光环开启时拦截 SET/EFF；光环关闭或当前多段阶段为关闭时，官方 SET/EFF 放行。
- 执行器：ptrace 使用当前有效 mode（包含多段）判断停止保护。多段关闭阶段不再拦截官方 STOP。
- 执行器：增加 `/data/local/tmp/monster_halo.lock` 单实例锁。App 一键启动前检查 `halo_hook17`。
- 执行器：效果指纹未变化时仍读取 `effect` 节点。检测到 `0x00` 时重新上电并下发。
- App：调色盘保留当前明度；修正色轮光标位置；恢复顶部光环开关动画。
- App：状态文件缺少 `attached` 时显示「旧执行器 · 未验证」。
- App：一键启动校验状态文件中的 `pid`，避免旧状态文件返回 `DEPLOY_OK`。
- 构建：`build-hook.sh` 校验 ELF 架构。非 AArch64 编译结果不替换现有资产。
- 文档：修正 filter 切换示例（使用 SIGTERM）、预览算法表、状态字段和签名说明。

### v21.10（versionCode 215）- 2026-12-17

- 移除未使用的 Binder 类和测试 Receiver（HaloController / HaloOfficial / Effect / HaloTestReceiver / PreviewView）。
- 预览动画与执行器模板一致：模式 1–4 为 type 3 渐变，模式 5/6 为 type 5 流光。
- 文档：`build.sh` 改为 `build-pub.sh`，删除 LIGHTS 权限旧描述，更新类结构。
- targetSdk 保持 27。提高前需要重新验证存储和权限行为。

### v21.9（versionCode 214）- 2026-12-17

- 启动检查：Build.MODEL 不包含 V2408A 时拒绝；Android 17 允许，其它版本提示后继续。
- 执行器读取 `ro.product.model`；状态文件增加 `apply_ok` / `errno` / `pid` / `fw` / `last_ok`。
- App 在接管但下发失败时显示「已连接 · 未生效」。
- 一键启动保留已有的 `filter` 文件。
- 增加「停止执行器（归还系统控制）」；README 补充卸载清理步骤。
- 移除 CAMERA、LIGHTS 权限；README 补充主线程 ptrace 限制和签名证书指纹。

### v21.8（versionCode 213）- 2026-12-17

- 移除无调用方的 RootHalo 类和 `app/assets/halo_push` 预编译二进制。
- README 说明执行器写入 `effect=1` 的范围。
- 增加 `build-hook.sh` 及构建执行器说明。

### v21.7（versionCode 212）- 2026-12-17

- 执行器退出前等待 watcher 线程结束，再关闭 `/dev/vlight` 句柄。
- 配置读取上限从 16KB 提高到 64KB。
- 一键启动对路径做 shell 单引号转义；PID 取第一个。
- 调整亮度时不再重建四个色环控件。

### v21.6（versionCode 211）- 2026-12-17

- 关闭光环后停止试听；试听进入后台时停止。
- 亮度或速度修改后立即保存。
- 手动选择效果或开始试听后自动暂停多段；增加多段总开关。
- 状态检查确认执行器已 attach 灯光服务。
- 多段列表删除后重新添加，从第一段重新计时。
- 执行器：上电失败自动重试；ptrace 配置失败时重连；查找服务时按 cmdline argv[0] 匹配。
- 纯白颜色（-1）按有效颜色处理。
- 关闭光环时，系统官方灯效继续工作。

### v21.5（versionCode 210）- 2026-12-17

- 对外版 App 增加亮度滑块。

### v21.4（versionCode 209）- 2026-12-17

- 顶部「光环」关闭（mode=11）时，灯光全灭并暂停多段计时；重新打开后从当前段重新计时。
- 移除 v21.3 的「基础关闭但多段仍点亮」行为。

### v21.3（versionCode 208）- 2026-12-17

- 执行器：所有异常出口尝试 DETACH。
- 执行器：效果指纹包含 amp、b0–b3、u18。
- 执行器：ioctl 失败时不提交指纹，每 2 秒重试。
- 执行器：stage_loop=0 时播放一轮后停在最后一段。
- 执行器：检查 regs_write 返回值；初始化 b2；状态文件写入真实 stages 数量。
- App：测试广播 Receiver 改为不导出；一键启动校验执行器 PID；修正 RootHalo 超时判断顺序。
- 构建：修复 KEY_ALIAS 参数顺序。

### v21.2（versionCode 207）

- 对外版首个发布版本。
