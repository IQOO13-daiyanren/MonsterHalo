# 使用说明

当前版本 **V26.2**（versionCode 288），内置执行器 **26.0**（执行器未变）。兼容范围见 [COMPATIBILITY.md](COMPATIBILITY.md)，已知问题见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md)，常见问题见 [FAQ.md](FAQ.md)。

V26.1 命名修正：底层 Type 1/2 单色呼吸引擎在 Ultra/官方 Type 列表里改叫「单色呼吸」；主界面「呼吸」预设、自定义 Plus 四色呼吸和 Binder 的「呼吸」仍是 marquee 四色实现。

V26.2：设置里可一键切换中文/English（默认跟随系统）；设置 → 关于的「检查更新」用浏览器打开 GitHub 最新 Release，不申请 `INTERNET` 权限；设置底部有抖音 `69499082970` 与 Telegram `@fadelQ13` 联系方式。

V26.0 起有两条路线：**Root 完整模式**和**免 root（Binder）模式**。首次启动询问一次“是否使用 Root？”，之后可在「设置 → 控制方式」切换。Root 不再是使用全部功能的硬门槛，但底层 Type、逐灯时序、多段、充电灯效、模式选择、逐灯关闭和自定义 Ultra 仍需要 Root。

## 1. 两条路线

### Root 完整模式

```
Android App（普通 UID）
  ├─ 写 SharedPreferences（halo.xml）
  └─ 通过 su 部署并启动 root 执行器

halo_hook_pub（root）
  ├─ 轮询 halo.xml
  ├─ ioctl(/dev/vlight, 312/304)
  ├─ ptrace vlight-service，拦截/回收官方灯效
  └─ 写状态文件
```

- 支持：24 项预设（含关闭）、自定义 Plus、自定义 Ultra！、逐灯时序、多段编排（最多 8 段）、充电灯效（最多 12 档）、模式选择、逐灯关闭、亮度/幅度/四灯颜色、体检包、状态卡。
- Root 执行器只支持单线程的 `vlight-service`；接管前核对 exe、argv0、UID 1000 和线程数。当前验证环境是 KernelSU 临时内核 root，重启后 root 会掉，需重新启动执行器。
- 312 结构第 0 个字段是底层 Type；Type 0–6 的驱动真实语义见第 4 节。执行器按 Android SDK 与机型选 312/304 并校验回退路径。

### 免 root（Binder）模式

```
Android App（普通 UID）
  ├─ ServiceManager.getService("vivo_light_service")
  ├─ IVivoLightManager.startLightJson / stop（Binder）
  ├─ 前台服务 BinderService + WakeLock
  └─ 按段时长 Handler 续播
```

- 不申请 root，不需要 Shizuku；不运行 `halo_hook_pub`，不 ptrace 官方服务。
- 17 个内置光效：7 个基础（频闪、追逐、双闪、呼吸、方波、彗星、交替）+ 10 个固定配色（霓虹、落日、冰川、森语、樱粉、紫夜、熔金、薄荷、赛博、星云）。固定配色不跟随四灯颜色。
- Binder 的「呼吸」是 **marquee/pulse 四色实现**（不是官方 `breathing` 类型）；Binder 自制模板中的呼吸段同理。
- 自制光效模板：最多 8 个槽位，每个 1–8 段；每段可选 strobe / marquee 基础动作（频闪、追逐、双闪、呼吸、方波、彗星、交替）、四灯独立颜色、周期 100–3000ms、次数 1–50、亮度 1–100。
- 循环次数 1–50；下方的「持续循环」开关默认开启，开启时一直循环、滑杆置灰；关闭后按选定次数播完一轮（自制模板为整段 1–8 段各一次）自动停止。
- 前台服务负责逐段续播、WakeLock、常驻通知和一键熄灭；App 退到后台仍保持灯效。
- 限制：只使用官方 JSON 能表达的 strobe / marquee（四色呼吸用 marquee/pulse）与四灯颜色/参数；不支持 Root 的底层 Type 0–6、充电档位、逐灯关闭、多段编排和体检包。设备没有 `vivo_light_service` 或系统拒绝调用时会明确报错。

切换路线时，App 会先收掉当前路线的灯光；Root → Binder 会保存并关闭 Root 的 `mode` / `charge_enabled`，Binder → Root 会恢复切换前的 Root 模式；切回 Root 后需要在首页重新启动执行器。

## 2. 安装

- 仓库根目录提供 `HaloControlPub.apk`（V26.2，versionCode 288）与 `SHA256SUMS`。
- 先把 APK 放到 `/data/local/tmp` 再安装；直接从 `/sdcard` 安装可能因 system_server 对 FUSE 权限不足而失败：

  ```bash
  cp /sdcard/Download/HaloControlPub.apk /data/local/tmp/h.apk
  pm install -r -t /data/local/tmp/h.apk
  ```

  电脑安装：先 `adb push HaloControlPub.apk /data/local/tmp/h.apk`，再执行 `adb shell pm install -r -t /data/local/tmp/h.apk`。
- v21.17 起包名为 `com.monsterhalo.pub`，签名证书同时更换。旧包名版本不能覆盖升级，旧配置也不迁移。同包名后续版本可直接覆盖安装。
- Root 路线升级前建议先关闭光环并等灯灭（若开启充电灯效，同时拔掉充电器）；升级 APK 后在 App 内点一次「重装 / 重启执行器」，部署新 APK 内置的执行器。Binder 路线升级后重新进入 App 即可，不需要 root 执行器。
- 首次从旧版升级会在桌面入口询问控制方式；此前的 Root 配置会保留。

## 3. 首次启动

1. 打开 App，弹出「是否使用 Root？」：
   - **是，Root**：进入 Root 完整模式。在首页点「一键启动」，在 root 管理器中授权；执行器部署到 `/data/adb/monster_halo_pub/`，并在 `/data/adb/monster_halo.lock` 申请单实例锁。执行器使用该锁；锁文件所在目录仅 root 可写。
   - **否，免 root**：进入 Binder 模式。系统会显示前台常驻通知；Android 13+ 建议授予通知权限（不授予时灯效仍可用，但常驻通知可能不显示）。不需要 root 弹窗。
2. 选择会记住，之后从桌面进入直接沿用它。在「设置 → 控制方式」中可随时切换。
3. Root 路线一键启动前，App 将当前界面配置写入 `halo.xml`；首次使用未改设置也可启动。一键启动不覆盖已有 `/data/adb/monster_halo_pub/filter`；文件不存在时写入 `pass-system`。App 的「模式选择」保存在 SharedPreferences（`exclusive_mode`）中，优先于旧 `filter` 文件。
4. 更换执行器版本或一键启动失败时，使用顶部「重装 / 重启执行器」。

Root 启动检查：

- App 读取 `Build.MODEL`；Root 路线只对已放行的机型启动，其它机型/系统不在公开验证范围。公开验证以 iQOO 13（V2408A）为主；iQOO 15（V2505A）只有海外 OOS6 全量包静态反推，**理论可行、未经真机、不构成保证**，每次启动 Root 执行器前都会弹出确认，取消则不启动。
- 执行器读取 `ro.product.model` 选择协议。Android 15/16/17 有相应协议分支；其它 Android 版本显示「未验证」提示，确认后可继续。
- App 启动时不扫描固件版本，也不弹固件提示；系统版本按 [COMPATIBILITY.md](COMPATIBILITY.md) 核对。

### 语言、检查更新与联系

- **语言**：设置 → 「语言 / Language」可在「简体中文 / English」间切换；默认跟随系统语言，选择后立即生效并记住。MainActivity、BinderActivity、SettingsActivity 会刷新，Binder 前台通知和通知渠道文案同步更新。
- **检查更新**：设置 → 关于 → 「检查更新 / Check for updates」会用浏览器打开 GitHub `releases/latest`。App 仍然**不申请 `INTERNET` 权限**，不后台联网；由浏览器负责访问页面，用户自己对照最新版本。
- **联系作者**：设置底部显示抖音 `69499082970`、Telegram `@fadelQ13`（`t.me/fadelQ13`），并注明“有问题或改进建议都可以联系我，想骂也随便骂”。Telegram 链接可点击，由系统浏览器/Telegram 打开。

## 4. 灯效、颜色与模块

### 4.1 Root 预设（24 项，含关闭）

常亮、呼吸、脉冲、闪烁、流光、跑马、频闪、追逐、双闪、方波、彗星、交替、潮汐、星火、涟漪、萤火、极光、星环、月相、旋涡、浪涌、幻影、风铃、关闭。

- **注意**：这里主界面的「呼吸」预设是四色呼吸，底层使用 Type 4（marquee），不是 Type 1/2 单色呼吸引擎；自定义 Plus 的「呼吸」模板同样走 Type 4。
- 新增 6 个官方同款（频闪、追逐、双闪、方波、彗星、交替）和 11 个自研（潮汐、星火、涟漪、萤火、极光、星环、月相、旋涡、浪涌、幻影、风铃）。
- 心跳已删除；旧 heartbeat/重复 mode（2/15/19）读取时归一为呼吸（1）。
- 预设实际下发的底层 Type：常亮 0；呼吸/追逐/双闪/方波/彗星/交替/潮汐/星火/涟漪/萤火/极光/星环/月相/旋涡/浪涌/幻影/风铃 4；脉冲/闪烁 3；流光/跑马 5；频闪 6；关闭 0（全零包）并发送 STOP。

### 4.2 底层 Type（驱动真实语义）

312 结构第 0 个字段是底层 `type`，与官方 WorkMode 编号不同。按 `leds-aw22xxx.ko` 反汇编，App 可用的不是七种独立效果：

| Type | 真实情况 |
|---|---|
| 0 | 常亮，四颗灯颜色分别生效，不使用逐灯时间 |
| 1 / 2 | 同一**单色呼吸引擎**，只读第一颗灯的颜色和 t1–t4；T2 与 T1 驱动层等价 |
| 3 / 4 | 同一 marquee 引擎；T4 在控制值 > 0 时把该值作为控制值写入，T3 固定 1 |
| 5 / 6 | 同一 flowing 引擎；T6 在控制值 > 0 时把该值作为控制值写入，T5 固定 1 |
| 7 / 8 | 驱动默认分支，直接返回，不写寄存器；不产生效果 |
| 9 / 10 | 未接入，不可用 |

- 官方 WorkMode 是另一套编号；官方 JSON 的 FLASH / FLASH_CYCLE / LASER / LASER_CYCLE 在本机控制链路不可用。Type 7–10 界面置灰或不提供。
- 旧 Type 2/3/5 在自定义 Ultra 数据里自动迁移为 1/4/6；旧保存的官方段 7–10 在打开 App 时清理。
- **单色呼吸只支持单颗灯**；四色呼吸、其他多色自定义效果必须使用跑马（marquee，Type 4）引擎实现，主界面「呼吸」预设、自定义 Plus 四色呼吸和 Binder 的「呼吸」都已这样实现。
- 自定义 Ultra 只保留四个类型选择：常亮 / 单色呼吸 / 跑马 / 流光。控制值只收 0–255：0 = 持续循环，1–255 = 有限；旧 0x7FFFFFFF 迁为持续 0，旧呼吸值超 255 压到 255，旧跑马/流光取低 8 位。

### 4.3 自定义 Plus

- 8 个槽位，mode 32–39。
- 四灯共用四段亮度曲线（亮起 / 保持 / 熄灭 / 等待，按比例归一）和四灯相位偏移；4 个快捷模板（呼吸 / 彗星 / 方波 / 涟漪）。
- 四灯颜色/亮度跟随主界面；实时预览；保存为 `custom_fx_<slot>`，可命名，进入效果网格。
- 实际下发走 Type 4（marquee），百分比统一换算为逐灯时序/偏移。

### 4.4 自定义 Ultra！（开发者模式）

- 8 个槽位，mode 40–47，默认名 `Ultra！N`。
- 底层类型：常亮 / 单色呼吸 / 跑马 / 流光；控制值 0–255（0 持续，1–255 有限）。四色呼吸请选跑马（Type 4），不是这里的单色呼吸。
- 每灯独立：颜色、亮度、亮/灭、t1–t4、偏移；实时预览；快捷「固定常亮 / 全灭 / 偏移清零」。
- 保存为 `custom_plus_<slot>` 的 7 行格式（第 0 行第 3 字段固定 -1，312 包 +292 的 fallback 固定 -1，不是循环次数）。
- 旧数据读取兼容并在加载时迁移：Type 2→1、3→4、5→6；旧大数按上面控制值规则折算；旧第三字段 `-1..999` 仍可读但丢弃。

### 4.5 自定义模块与顺序

1. 点效果区下方“+”进入官方灯效列表；Type 0–6 显示实际效果名，Type 7–10 置灰。点可用类型进入模块编辑：修改模块名称，调节能生效的每颗灯快慢。点「保存」后模块生成并出现在效果区；该 Type 已有模块时更新。每颗灯快慢默认 0.25/0.50/0.75/1.00 秒。
2. 长按效果区模块（含预设）后直接拖动排序，其他模块会绕空位让位；拖到屏幕底部带垃圾桶图标的删除区松开可删除（会再确认）。选择列表底部「恢复默认模块」补回并重置默认顺序，自定义模块保留。
3. 自定义模块下发时控制值用 0（持续），`repeat=-1`；速度滑杆与全局 `u18` 不参与实际下发，颜色/亮度按当前选择。自定义模块覆盖期间多段不生效；选择原有效果或启用多段退出覆盖。
4. 手动调每颗灯快慢时，每颗灯一个秒数，写入 `t1=t2=t3=t4`、`u18=0`。

**下面的「关闭此灯」「模式选择」「充电灯效」只适用于 Root 路线；免 root（Binder）见后面的小节。**

### 关闭此灯

每个调色盘底部都有「关闭此灯」按钮：点击只切换当前那颗灯珠的开关，不改变颜色。关闭主界面色球会显示「关」，预览里对应灯熄灭；再次打开该灯的调色盘时按钮变成「打开此灯」，点击恢复。

这个开关按灯珠独立保存（`lamp_off_mask`），普通效果、多段和官方 Type 灯效都生效。**硬件限制**：被关闭的灯珠颜色已经置黑，但它所在区域仍会被相邻灯珠的光照亮，看起来是邻灯颜色的暗版；继续关掉相邻灯时那块区域会变暗，但只要还有邻灯亮着，通常不会彻底黑。原因是导光结构漏光，不是软件颜色计算错误，暂时无法用软件手段彻底解决。

### 模式选择

「光环」卡片下方有「模式选择」，控制官方通知、充电等灯效能否暂时接管后盖灯光：

- 「永远亮」：官方状态改变命令和 STOP 都被拦截；光环开启期间，通知、充电等官方灯效无法打断。关闭光环会结束普通灯效（充电灯效仍由充电卡片自己的开关控制）；停止执行器、重启手机或丢失 root 仍会结束所有自定义灯效。
- 「跟随系统」（默认）：官方通知、充电等场景的灯效可暂时接管；官方场景收尾的 STOP 放行，结束后执行器重新下发 App 选择的灯效。

选择写入 `exclusive_mode`，执行器实时读取，不需要改文件或重启。旧配置没有该键时回退读取 `filter` 文件。

上面两档描述的是普通光环的官方接管规则。开启充电灯效并正在充电时，充电档位由充电卡片自己的开关决定，主「光环」关闭也会生效；充电结束后回到光环关闭状态。

### 充电灯效

- 「充电灯效」卡片位于「多段编排」下方。右上角是独立开关，不需要打开上面的「光环」；执行器必须处于运行状态。关掉 App、锁屏或被系统清理后台都不影响已经在运行的执行器；重启手机（临时 root 丢失）、手动停止执行器、卸载 App 或清空 App 数据会让它恢复官方充电灯效。
- 首次安装或升级到 v25.0 会填入官方五档：`0–20 / 21–49 / 50–79 / 80–99 / 100% 充满`。之后再启动不会覆盖你的修改；档位可以删除、改范围或通过拆分添加。
- 默认五档使用抓到的官方充电配置：0–99% 为底层 Type 3（界面显示「呼吸」），100% 为一次性 Type 4。默认颜色依次为红、橙、橙黄、蓝、绿；每档都可以进入编辑页改颜色、速度、亮度、逐灯关闭、官方 Type 或多段。
- 列表每行显示中文颜色名（四灯不是同一色时显示「多色」）、电量区间和灯效摘要。点整行进入编辑页，同一页可改电量范围和灯效；右侧 ✕ 删除（会确认）；`+ 添加区间` 在 0–99% 已铺满时会先选择一档拆分，再编辑新档。最多 12 个区间，另加独立的 100% 充满档。
- 100% 充满只会在插电到 100% 时播放一次（单效果约 10 秒，多段按一轮总时长）；可删除，删掉后点列表里的 `100% 充满 · 未设置` 可重新添加。插电按当前档位生效，跨档切换，拔电后恢复普通光环状态。
- 充电灯效启用时，执行器只拦截匹配官方充电底层签名的命令及对应 STOP；通知等其它官方灯效仍按「模式选择」处理，结束后恢复充电效果。
- 电量区间不能重叠：保存时会拒绝并提示；App 加载时会丢弃重叠档；执行器解析配置时再丢弃一次，只保留先出现的有效档，不把重叠规则送进状态机。

### 4.6 免 root（Binder）路线细节

- 17 个内置光效、8 槽自制模板、循环次数/持续循环见第 1 节。
- 内置的「呼吸」和自制模板里的呼吸段使用 marquee/pulse，四色可用；当前 Binder 代码没有调用官方 `breathing` 类型。
- 固定配色光效（从「霓虹」到「星云」）使用内置四色，不跟随主界面四灯颜色；四灯颜色/速度/亮度只对基础 7 个光效生效（自制模板参数在模板内编辑）。
- 自制模板每段参数：动作类型、四灯颜色、周期、次数、亮度；保存后出现在 Binder 网格，预览取第一段；主界面的全局速度/亮度/次数/四色不覆盖模板内部参数。
- 持续循环开启时后台服务按段续播；关闭时按选定次数播放完一整轮后停止。通知栏提供「熄灭」。
- 需要系统存在 `vivo_light_service`，不需要 root/Shizuku；系统更新或设备差异导致 Binder 服务不可用时会明确报错。

## 5. 多段编排（Root 路线）

1. 「多段编排」中点「+ 添加一段」。每段可选预设灯效或可用官方灯效（Type 0–6）。
2. 每段四颗灯颜色可分别修改；能生效的每颗灯快慢可分别调节，往右调大更慢、往左调小更快；每段亮多久单独设置。不适用当前灯效的项目置灰并在界面写明。
3. 最多 8 段。每段四灯参数的使用范围同第 4 节。
4. 新格式写 `stages2`，并写旧 `stages`。旧配置或旧执行器仍可读取；`stages2` 损坏时回退旧格式。旧 `stages` 只写预设段（官方灯效段只在 `stages2` 中），避免旧执行器把官方 Type 当预设 mode 播放。
5. 保存、最多 8 段、长按管理与恢复默认行为不变。

「试听全部效果」按当前全部 Root 预设工作。手动选择效果或开始试听后，多段自动暂停。

## 6. 预览

`HaloPreview` 为界面示意，不读取硬件状态，也不代表实际动画。实际颜色、效果与时序以执行器下发与灯环显示为准。

显示层中前两颗颜色互换：红色在左上、紫色在右上；颜色区前两颗颜色球互换，编号仍从左到右 1、2、3、4；底色数据、时序与下发通道不变。四颗灯着色按左上、右上、左下、右下各占一个角，相邻两角羽化过渡（显示层），不改变下发数据。

## 7. 状态文件、日志与版本提示（Root 路线）

- 状态文件：`/storage/emulated/0/Android/data/com.monsterhalo.pub/files/halo_status.json`。
- 免 root（Binder）路线不写这个状态文件；它通过 App 内状态、前台服务和通知展示运行状态。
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

- 版本与协议（v22.9 起，小字）：第一行显示 App 版本与内置执行器版本（如 `App 26.0（286） · 内置执行器 26.0`），第二行显示运行中执行器版本与协议（如 `运行执行器 26.0 · 协议 312B`）；运行版本与内置版本不一致时，运行版本后追加「（可更新）」；未连接时显示 `运行执行器 未连接 · 协议 —`。运行版本与协议来自执行器状态（`hook_version` / `proto`），内置版本来自 APK 内的 `assets/halo_hook_pub.version`。
- 体检包（v22.9）：「高级参数」底部按钮「生成本地体检包」。按钮下方两行提示：「仅本机生成，不上传；含设备/系统、状态 JSON、filter 与日志尾部。」「root 项会只读读取，取不到会注明。」点击后后台采集（su 只读 filter 与日志，可能等待 root 授权），弹出标题为「本地体检包」的预览对话框，文本可选中，按钮为「复制」「保存」「分享」和系统「关闭」。
  - 内容：设备与系统信息（厂商、型号、设备代号、主板、硬件、产品、Android 版本与 SDK、安全补丁、系统构建号、显示构建、构建指纹、内核等）、App 版本、内置与运行执行器版本、协议、版本检查、状态 JSON 原文、root 读取状态、filter、日志尾部；root 字段取不到时标注「未获取」或「取不到」及原因；状态 JSON、filter、日志尾部有长度上限。
  - 保存：优先写「下载/MonsterHalo/halo_report_<日期-时间-毫秒>.txt」（Android 10+ 使用 MediaStore，不需要存储权限）；失败时写 App 外部私有目录。
  - 分享：系统文本分享。
  - 体检包只在本机生成，不自动上传，不新增权限，不含账号、序列号、IMEI 等个人标识。开头写明「Monster Halo 本地体检包」「仅本机生成，分享前自行检查」和不会自动上传的说明。分享前自行检查设备信息与日志。
- 旧 `filter` 兼容：`/data/adb/monster_halo_pub/filter`，启动时读取一次；只有 App 配置中没有 `exclusive_mode` 时才作为回退。正常使用请直接在「模式选择」中切换；直接修改该文件后需重启执行器（点「重装 / 重启执行器」，或先停止再一键启动）。示例：`echo block > /data/adb/monster_halo_pub/filter`、`echo pass-system > /data/adb/monster_halo_pub/filter`。不要以 `kill -9` 作为常规停止方式。
  - `pass-system`（对应「跟随系统」）：光环开启时，官方通知、充电等场景可暂时接管；官方场景收尾的 STOP 放行，STOP 完成后执行器重新下发我们的灯效。
  - `block`（对应「永远亮」）：光环开启时拦截官方状态改变命令（SET、参数、预烘焙、常亮、亮度、拾音）和 STOP，查询周期放行。关闭光环（含多段的关闭阶段）且未处于充电接管时，官方状态命令与 STOP 全部放行。
  - 两种值下，只读查询命令均不拦截。
- 停止执行器（归还系统控制）：见第 9 节。
- 高级参数中的 `u18` 叠加会拖慢一轮；自定义模块手动快慢时的写入规则见第 4 节。

## 9. 停止执行器与卸载

- **免 root（Binder）路线**：在 App 里关闭光环，或在通知栏点「熄灭」，即可停止灯效；切回 Root 也会先收掉 Binder 灯光。卸载 App 会停止它的前台服务；卸载前建议先在通知栏熄灭并等待灯灭。
- 在 App「高级参数」点「停止执行器（归还系统控制）」，或在顶部关闭光环（`mode=11`，含多段的关闭阶段；若充电灯效开启并正在充电，可先在充电卡片关闭它或拔掉充电器）。
  - 停止前建议先关闭光环；执行器正常停止时会先尝试释放自己点亮的灯效（v24.3 起），异常退出不保证灭灯。停止后系统灯光服务接管。
  - 仅关闭光环且未处于充电接管时，官方状态命令与 STOP 全部放行，官方氛围灯可正常关闭；执行器进程仍在运行。
- 执行器只维护一个版本。
- 执行器是 `/data/adb/monster_halo_pub` 下的独立 root 进程，并维护 root-only 的 owned 标记。卸载 App 不停止、不删除执行器。卸载前在「高级参数」停止执行器**并**关闭光环（同时断开充电器）。
- 清理部署文件（root shell）：

  ```bash
  for p in $(pidof halo_hook_pub); do kill $p; done
  rm -f /data/adb/monster_halo_pub/halo_hook_pub /data/adb/monster_halo_pub/halo_hook_pub.old /data/adb/monster_halo_pub/light_owned /data/adb/monster_halo_pub/filter /data/adb/monster_halo_pub/halo_hook_pub.log /data/adb/monster_halo.lock /data/local/tmp/monster_halo.lock
  rmdir /data/adb/monster_halo_pub 2>/dev/null
  ```

- 临时 root 在重启后失效。重启后重新授权，再点「一键启动」。

## 10. 执行器访问范围

**Root 执行器**访问项：

访问项：

- `SharedPreferences`（`/data/user/0/com.monsterhalo.pub/shared_prefs/halo.xml`）
- `ro.product.model`、`ro.build.display.id`、`ro.build.version.sdk`（`getprop`）
- `/dev/vlight`：按内置机型档位选择 `ioctl(0xC1387612, 312 字节)` 或 `ioctl(0xC1307612, 304 字节)`，失败时按策略回退；`ioctl(0x760F)` 停止
- `vlight-service`：ptrace attach，匹配并修改需要拦截的 ioctl 参数。光环开启时保护 STOP；「永远亮」还拦截官方状态命令（SET/参数/预烘焙/常亮/亮度/拾音）；「跟随系统」放行官方场景命令，在官方 STOP 退出后重新下发我们的效果；关闭光环且未处于充电接管时完全放行。开启充电灯效后，官方充电底层签名由充电开关单独拦截
- `/sys/class/leds/aw22xxx_led/effect`：读取状态，值为 `0x00` 时写入 `1`
- `/sys/class/power_supply/battery/capacity`、`/sys/class/power_supply/battery/status`、`online`，以及 `usb`、`ac`、`wireless` 的 `online` 节点：只读，用于充电状态机，每 500ms 轮询一次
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

Root 路线运行需要 root 权限（当前验证环境为 KernelSU 临时内核 root）；Binder 路线不运行这个执行器，只以普通 App 身份调用 `vivo_light_service` 并运行自己的前台服务，不需要 root、不访问 `/dev/vlight`、不 ptrace。两条路线都不联网、不读取账号或设备标识。

**免 root（Binder）路线**访问项：App 自己的 SharedPreferences（`binder_halo.xml`、`control_route.xml`）、系统 `vivo_light_service` 的 `startLightJson` / stop 接口、自己的前台服务、WakeLock、通知；不访问 `/data/adb`、`/dev/vlight`、LED 寄存器或分区，也不拦截系统服务。

## 11. 问题反馈

- 先查 [FAQ.md](FAQ.md) 与 [KNOWN-ISSUES.md](KNOWN-ISSUES.md)。
- 反馈附：App 版本、执行器版本、协议、机型、系统构建号、内核版本，以及「高级参数」生成的本地体检包文本。分享前删除隐私内容；不要贴账号、序列号、IMEI 或密钥。
- Issue 表单见 `.github/ISSUE_TEMPLATE/`；贡献流程见 [CONTRIBUTING.md](../CONTRIBUTING.md)。
