玩机小白，有漏洞勿喷 😭

# Monster Halo

**下载**：[GitHub Releases](https://github.com/IQOO13-daiyanren/MonsterHalo/releases) · [直接下载 APK](https://github.com/IQOO13-daiyanren/MonsterHalo/releases/latest/download/HaloControlPub.apk)

**QQ 群：`1128565004`**

iQOO 13（V2408A）后盖 Monster Halo 光环控制工具。iQOO 15（V2505A）的免 root（Binder）路线已有真机可点亮数据；Root 路线已在 OriginOS 7 真机确认，OriginOS 6 / 5 理论支持。提供 Root 完整模式与免 root（Binder）模式两条路线。

当前版本：**V28.8**（versionName `28.8`，versionCode **366**），内置执行器 **26.7**。包名 `com.monsterhalo.pub`。源码、测试与构建脚本使用 MIT 许可证。

> **重要：Binder 路线的灯效要求 App 进程存活。使用时必须让 App 保留在后台且不被系统清理（建议加入电池白名单、允许后台运行、锁定最近任务）；如果把 App 从最近任务划掉、系统清理后台、强行停止 App 或重启手机，灯光会熄灭。Root 执行器不受此限制。**

## 功能

### 两条路线

- **Root 完整模式**：通过 root 执行器控制 `/dev/vlight`。需要 root 权限；iQOO 13 为已真机验证环境；iQOO 15 的 Root 路线已在 OriginOS 7 真机确认，OriginOS 6 / 5 理论支持。
- **免 root（Binder）模式**：不申请 root，不使用 Shizuku，通过系统 `vivo_light_service` 的 `startLightJson` 接口控制灯光。代码不设置机型或 Android 版本门槛；iQOO 13 与 iQOO 15 中只要系统提供该服务即可调用。iQOO 15 的该路线已有真机可点亮数据。
- 首次启动选择路线，之后可在设置中切换。切换时先关闭当前路线的灯光。

### Root 路线

- 24 项预设（含关闭）：常亮、呼吸、脉冲、闪烁、流光、跑马、流光循环、追逐、双闪、方波、彗星、交替、潮汐、星火、涟漪、萤火、极光、星环、月相、旋涡、浪涌、幻影、风铃、关闭。
- 官方模块提供 4 套引擎：常亮、单色呼吸、跑马、流光。
- 支持四灯颜色、整体亮度、亮度幅度、速度（周期 300–10000ms）、逐灯关闭、模式选择（永远亮 / 跟随系统）。
- 多段编排最多 8 段，每段可选择预设或官方灯效，并设置时长与逐灯快慢。
- 多段编排卡片底部提供「▶ 播放多段编排」按钮；点每一段可编辑，点「多段·开」只切总开关，点「循环·开」只切循环，启动播放用底部按钮。
- 充电灯效有独立开关，默认 5 档（0–20% / 21–49% / 50–79% / 80–99% / 100%），最多 12 个电量区间与 100% 充满档；每档可设置颜色、速度、亮度、逐灯关闭、官方引擎或多段。
- 自定义 Plus：8 个槽位。四灯共用四段亮度曲线，四灯相位分别可调；提供呼吸、彗星、方波、涟漪 4 个模板；支持实时预览。
- 自定义 Plus 编辑器提供速度、时长、亮度滑杆，每个槽位单独保存。
- 自定义 Plus 管理器支持「复制」配置码和「导入配置码」：配置码包含名称、亮度曲线/相位、速度、亮度、时长和四灯颜色，离线发给对方后粘贴即可导入。
- 自定义 Ultra：8 个槽位。四灯独立颜色、亮度、亮灭、t1–t4 与偏移；底层类型为常亮 / 单色呼吸 / 跑马 / 流光；控制值范围 0–255，0 表示持续循环，1–255 表示有限次数。
- 自定义 Ultra 编辑器提供整体亮度、速度、时长滑杆。
- 自定义 Ultra 管理器同样支持「复制」和「导入配置码」：配置码包含完整 Ultra 参数，导入后放入空槽位，不覆盖已有配置。
- 通知 / 来电提醒：Root 路线也会接收通知和来电；点提醒灯效会当场弹出与自定义 Plus 相同的编辑面板，不需要先去主页创建槽位；可调速度、时长、亮度。通知可按 App 作用域，指定 App 单独设置灯效。提醒由执行器临时接管，结束恢复原灯效。
- 官方模块编辑：4 套引擎均可建立模块并调整每颗灯的快慢；自定义模块可命名。
- Root 模块支持拖动排序、长按重命名、拖到底部删除区删除；长按不拖动会弹出管理菜单，支持重命名、删除、增加至多段编排，Custom Plus/Ultra 模块可直接进入编辑参数。
- Root 定时关闭：光环开启时可拖动设置 1 分钟到 2 小时自动熄灭，到点关闭执行器并熄灭光环。
- 快捷设置磁贴：可在 Android 快捷设置中添加「光环」磁贴，点击开关当前路线的光环。
- 安全面板包含：停止执行器（归还系统控制）、移除执行器（恢复系统灯光）、生成本地体检包、App / 内置执行器 / 运行执行器 / 协议信息。
- 移除执行器：先向执行器发送 SIGTERM 让其释放灯光并退出；确认退出后只删除 App 自己的 `/data/adb/monster_halo_pub` 目录内容与锁文件。执行器未退出或操作超时时不删除文件。应用设置与灯效模块保留。
- Root 执行器管理：
  - 首次进入 Root 路线且未安装过执行器时，启动后弹出「安装执行器」确认；未安装时连接条显示「执行器未安装」。
  - 执行器安装成功后，设置中才出现「执行器」卡片，包含「重装 / 重启执行器」。
  - App 覆盖安装后，启动时弹出「检测到覆盖安装」，提供「重装执行器」与「稍后」。
  - 全新安装不继承 `/data/adb` 中旧执行器的状态；安装与重装弹窗需通过按钮确认。

### 免 root（Binder）路线

- 28 个内置光效：7 个基础（流光、追逐、双闪、呼吸、方波、彗星、交替）+ 21 个新模板：爆闪、红蓝爆闪、星澜、紫电、赤焰、朔望、极光、潮生、桃夭、冰蓝、紫霄、熔金、星云、夜息、深海、极昼、熔心、流霞、白昼、幽澜、星火。
- **KPL 灯效**：Binder 页同样提供 KPL 1/2/3 三个选项，走系统游戏灯效接口；无需包名白名单，切换时先停掉 Binder 服务。
- 7 个基础使用可编辑的四灯颜色；21 个新模板使用固定高对比四色。`爆闪` 是七彩最快爆闪，`红蓝爆闪` 是红蓝极速爆闪；其余 19 个新模板全部慢速，且速度彼此不同。
- 支持整体亮度 1–100、周期 100–3000ms、循环次数 1–50、持续循环开关。
- 自制光效模板：最多 8 个槽位，每个 1–8 段；每段可选择流光、追逐、双闪、呼吸、方波、彗星、交替 7 种动作，并设置四灯颜色、周期 100–3000ms、次数 1–50、亮度 1–100。
- Binder 自制光效支持配置码：每个模板可复制 `MH1B:...`，管理器底部可「导入配置码」，导入到空槽位；只分享自制模板，不改 28 个内置模板。
- **Binder 多段编排**：Binder 页新增多段编排卡片，最多 8 段，支持循环播放、编辑、删除；预设长按菜单可把预设加入多段编排。
- Binder 定时关闭：持续循环或多段循环时可设置 1 分钟到 2 小时自动熄灭。
- 快捷设置磁贴：可与 Root 路线共用「光环」磁贴开关。
- 通知提醒 / 来电提醒：各自有独立灯效；通知可按 App 作用域（长列表、顶部全选），指定 App 可单独设置灯效；提醒灯效复用自己的多段面板，支持提醒时长 1–15 秒、速度 0.1–3.0 秒、样式、四色、周期、次数与亮度。来电为全局一套（系统来电没有 App 归属）。
- 模块管理：
  - 长按模块后拖动可排序；顺序写入本地配置。
  - 长按不拖动弹出菜单：重命名、编辑参数、删除；内置模块存在修改时额外显示「恢复此模块默认」。
  - 长按拖动到屏幕底部红色垃圾桶可删除模块。
  - 内置 28 个光效可直接编辑参数，保存后覆盖该内置模块，后台播放使用覆盖后的模板；可恢复默认。
  - 自制模板打开原编辑器修改名称与各段参数。
  - 「自制光效」管理器底部提供「恢复默认模块」，恢复 28 个内置模块并重置顺序、名称、参数；自制模板保留。
  - 至少保留一个模块。
- 使用前台服务、WakeLock 与常驻通知续播；通知提供熄灭按钮。
- 设置页底部提供「赞赏」入口，完全自愿，不影响任何功能。
- 页脚按 iQOO 13 / iQOO 15 和当前时段自动显示问候。
- **Binder 路线必须让 App 保留在后台且不被杀掉**：划掉最近任务、系统清理后台、强行停止 App 或重启手机都会让灯光熄灭；建议设置电池白名单、允许后台运行、锁定最近任务。Root 路线由独立执行器驱动，不受 App 进程影响。
- 不申请 root，不使用 Shizuku；设备缺少 `vivo_light_service` 或服务调用失败时直接报错。

### 模块编辑

- Root：官方引擎模块的参数编辑、自定义 Plus / Ultra 编辑、模块重命名、排序与删除。
- Binder：内置 28 个模块与自制模板均可重命名、拖动排序、编辑参数与删除；内置模块的覆盖参数会写入实际播放。
- 模块顺序、名称、内置模块覆盖参数均保存在 App 私有配置中。

### 界面与交互

- Root 路线分为「光环」与「更多」两页；Binder 路线为单页。
- 支持跟随系统的浅色 / 深色主题；切换主题时重建当前界面。
- 界面使用 Aurora 渐变背景、半透明卡片与自绘手机预览；预览不读取硬件状态。
- 进入 Root / Binder 首页时播放约 3.3 秒的分层弹簧入场；按钮与卡片带按压缩放、回弹与触觉反馈。
- 按钮与卡片在按压时改变透明度；入场动画期间临时关闭祖先裁切。
- 弹窗使用更不透明的玻璃填充；Android 12 及以上启用窗口背景模糊与 Activity 背景模糊；低版本回退为半透明填充。
- 设置中包含语言、控制方式、Binder 后台运行（仅 Binder）、执行器（仅安装过执行器的 Root 用户）、关于、检查更新、联系信息。
- 设置中另有「APP 灯效管理」：查看每个 App 当前使用的灯效，点一下即可单独自定义；这些 App 灯效不会加入第一页的模块列表，第一页模块区不新增模块。
- 支持简体中文 / English 运行时切换；默认跟随系统语言。Binder 通知与通知渠道文案同步更新。
- 「检查更新」用系统浏览器打开 GitHub Releases；App 新增 `INTERNET` 权限，只用于首次匿名安装计数和手动查看安装数，不做后台轮询。
- 识别 `Build.MODEL`：`V2408*` 显示 iQOO 13，`V2505*` 显示 iQOO 15，其它显示 iQOO；Root 首页、Binder 首页与 Root 更多页页脚使用该显示。
- Root / Binder 颜色区均提供「四灯同色」与「重置颜色」；重置恢复当前光效默认四色。
- 调色盘提供色轮和色板两种样式，另有「白色」快捷选项；明度滑块主要影响亮暗。**由于后盖 LED 硬件不支持那么多颜色/灰度分级，调明度实际作用有限，通常只是变暗，不一定能得到明显不同的颜色**，实际以真机效果为准。
- Binder / Root 的模块方块只显示名称，不再显示描述；每个模块方块用该模块的代表色渐变，自制光效按钮在 Binder 光效卡片顶部。
- 保留联系文案与必要页脚。

## 支持情况

| 机型 / 系统 | 状态 |
|---|---|
| iQOO 13（V2408A）· OriginOS 7 / Android 17 · `PD2408D_A_17.2.13.3.W10` | 已真机验证（主测试环境） |
| iQOO 13（V2408A）· OriginOS 6 / Android 16 · `PD2408D_A_16.1.15.3.W10` | 已真机验证（304 字节路径，抖音 @抉择） |
| iQOO 13（V2408A）· OriginOS 5 / Android 15 · `PD2408_A_15.0.26.6.W10.V000L1` | 仅全量包静态核对，未真机 |
| iQOO 15（V2505A）· OriginOS 7 / Android 17 | Root 已真机验证；Binder 已有真机可点亮数据 |
| iQOO 15（V2505A）· OriginOS 6 / Android 16 · 海外全量包 `PD2505F_A_16.0.22.3.W20` | Root 理论支持；Binder 路线不设系统门槛 |
| iQOO 15（V2505A）· OriginOS 5 / Android 15 | Root 理论支持；Binder 路线不设系统门槛 |
| 其它机型、系统版本、修改过的系统 | 未验证 |

Root 路线当前验证环境为 KernelSU 临时内核 root（重启后失效）。Binder 路线在代码中不设机型或系统版本门槛，依赖设备提供的 `vivo_light_service`；系统更新或设备差异可能导致调用失败，App 会显示错误信息。其它 iQOO / vivo 机型和系统版本未逐项验证。

## 安装与升级

仓库根目录提供 `HaloControlPub.apk`，校验值见 `SHA256SUMS`。

1. 先把 APK 放入 `/data/local/tmp` 再安装：

   ```bash
   cp /sdcard/Download/HaloControlPub.apk /data/local/tmp/h.apk
   pm install -r -t /data/local/tmp/h.apk
   ```

   电脑安装：

   ```bash
   adb push HaloControlPub.apk /data/local/tmp/h.apk
   adb shell pm install -r -t /data/local/tmp/h.apk
   ```

2. 首次打开 App，选择控制方式：
   - **是，Root**：进入 Root 完整模式。点击「一键启动」，在 root 管理器中授权；执行器部署到 `/data/adb/monster_halo_pub/`。
   - **否，免 root**：进入 Binder 模式；系统显示前台常驻通知，Android 13+ 建议授予通知权限。
3. 之后可在「设置 → 控制方式」切换；切换时先关闭当前灯光并清理另一条路线的控制状态。

升级说明：升级前关闭光环并等待灯灭；若启用充电灯效，同时拔掉充电器。覆盖安装后，Root 路线启动时会弹出「重装执行器」提示，也可在设置 → 执行器里重装或重启。未安装过执行器的用户不显示该入口。从旧版升级首次打开会询问控制方式，旧配置保留。

## 权限与访问范围

App 申请以下权限，不包含存储权限或后台定位：

- `VIBRATE`
- `WAKE_LOCK`
- `POST_NOTIFICATIONS`（Binder 前台通知；Android 13+）
- `FOREGROUND_SERVICE`
- `FOREGROUND_SERVICE_SPECIAL_USE`（Binder 路线保持灯效的前台服务）
- `INTERNET`（仅首次匿名安装计数与手动查看安装数）
- `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`（仅用于把后台光环从系统冻结保护；不读数据）
- `READ_PHONE_STATE`、`READ_CALL_LOG`（仅用于来电提醒，检测来电响铃状态；不读取通话内容）

安装计数只发送一个随机安装 UUID，不发送设备型号、系统版本、账号或位置；覆盖安装不会重复计数。服务端只保存 UUID 的 SHA-256 哈希和计数。所有用户都可以在「设置 → 安装数」查看当前 App 的累计安装数。

Root 执行器读取 SharedPreferences、`/dev/vlight`、`/sys/class/leds/aw22xxx_led/effect`、`/sys/class/power_supply/` 下的电池/充电只读节点、`/data/adb/monster_halo_pub/filter`；写入状态文件、日志、锁文件与 root-only 的 owned 标记；对 `vlight-service` 执行 ptrace 拦截。`effect` 节点为 `0x00` 时写入 `1` 唤醒。

Root 执行器不访问 `/dev/block/*`、分区、`/system`、`/sys/class/leds/aw22xxx_led/reg`、寄存器 `0x05`/`0x0E`；不终止或重启 `vlight-service`。Binder 路线不启动 root 执行器，只以普通 App 身份调用 `vivo_light_service` 的 `startLightJson` 与停止接口，并通过自己的前台服务续播。

体检包在本机生成，内容包含设备信息、状态、`filter` 与日志；由用户手动复制、保存或分享。完整访问范围见 [docs/USAGE.md](docs/USAGE.md)。

## 已知限制

- 底层 Type 7–10（官方 WorkMode 的 FLASH、FLASH_CYCLE、LASER、LASER_CYCLE）在当前控制链路中不可用；Ultra 类型为常亮 / 单色呼吸 / 跑马 / 流光。
- Binder 路线只使用官方 JSON 能表达的 strobe / marquee（四色呼吸使用 marquee/pulse）与四灯颜色/参数；不支持 Root 的 4 套引擎、充电档位、逐灯关闭等 Root 功能。
- Binder 路线不按 `Build.MODEL` 或 Android 版本拒绝；实际可用性取决于设备是否注册了 `vivo_light_service` 及该内部 AIDL 是否保持兼容。系统更新可能改变该服务接口；当前无 root 实现不做机型或系统版本白名单。
- Binder 路线不能拦截系统官方灯效：官方场景或用户在官方灯效界面切换时可能再次下发并覆盖 App 效果。出现原厂颜色通常表示官方灯效再次下发；App 服务失败通常表现为熄灭。
- iQOO 15（V2505A）的 Binder 路线已有真机可点亮数据；Root 路线在 OriginOS 7 已真机验证，OriginOS 6 / 5 理论支持。Root 路线保留 312 字节固定档位；启动 Root 不再弹出 iQOO 15 专属提示。
- 光环预览为界面示意，不读取硬件状态。四灯相邻区域存在硬件导光漏光混色，软件无法完全压黑。
- **Binder 路线必须保留 App 后台进程**：从最近任务划掉、系统清理后台、强行停止 App 或重启手机都会让灯灭；这不是灯效失效，而是进程已被系统杀掉。
- **调明度作用有限**：后盖 LED 硬件不支持那么多颜色/灰度分级，调低明度通常只是变暗，不代表能显示更多颜色；色板/白色选项可用，但实际效果以真机为准。
- 独立「实时动画」功能自 v24.0 起移除；逐帧下发会触发 `led_init` 频闪。普通灯效与预览保留。
- iQOO 13 的 Android 15 路径仅做全量包静态核对；其它机型与系统版本未验证。详细状态见 [docs/KNOWN-ISSUES.md](docs/KNOWN-ISSUES.md)。

## 文档

[使用说明](docs/USAGE.md) · [FAQ](docs/FAQ.md) · [已知问题](docs/KNOWN-ISSUES.md) · [兼容性](docs/COMPATIBILITY.md) · [构建与测试](docs/BUILD.md) · [版本记录](CHANGELOG.md) · [贡献指南](CONTRIBUTING.md) · [文档索引](docs/README.md)

技术资料：[APK 技术原理](docs/MonsterHalo-APK-技术原理解析.md)、[OOS6/OOS7 驱动逆向](docs/OriginOS6-OOS7-vlight驱动逆向.md)、[iQOO 15 全量包取证与接口笔记（Root OOS7 已确认、Binder 已实测点亮）](docs/iQOO15-vlight-全量包取证与接口笔记.md)。

## 协议参考与致谢

- [monster_halo](https://pub.dev/packages/monster_halo) 0.1.0（MIT，作者 amarnathcjd，源码：[github.com/amarnathcjd/monster_halo](https://github.com/amarnathcjd/monster_halo)）：Binder 路线的 `vivo_light_service` 调用协议与所用 marquee 子类型取值参考了该项目。该 Flutter/Kotlin 包不随 APK 分发，本项目在运行时未依赖它；Binder 实现为独立原生 Java 代码。

## 联系

- QQ 群：`1128565004`
- 抖音：`69499082970`
- Telegram：`@fadelQ13`（[t.me/fadelQ13](https://t.me/fadelQ13)）
- 有问题、改进建议都可以联系我；想骂也随便骂。

## English

The app UI can be switched between Simplified Chinese and English at runtime. The default follows the system language. "Check for updates" opens GitHub Releases in the system browser. The app requests `INTERNET` only for a one-time anonymous install count and manual install-count viewing; it does not poll in the background. QQ group: `1128565004`. Contact: Douyin `69499082970`, Telegram `@fadelQ13` ([t.me/fadelQ13](https://t.me/fadelQ13)). Source, tests and build scripts are MIT-licensed.

## 许可证

MIT License，见 [LICENSE](LICENSE)。

## UI 组件灵感

界面布局与动效参考了以下公开组件或设计资源。项目未复制其源码，运行时未依赖这些项目；各项目许可以其仓库/站点为准：

- [React Bits](https://reactbits.dev/)：Aurora、Gradient Text、Spotlight 等
- [Aceternity UI](https://ui.aceternity.com/)：Animated Tabs、Bento Grid、Glow Card 等
- [Motion Primitives](https://motion-primitives.com/)：微交互与弹簧动效
- [Cult UI](https://www.cult-ui.com/)：创意交互组件
- [Animate UI](https://animate-ui.com/)：动画组件与基础控件
- [Libraries.dev](https://libraries.dev/)：UI 动效与交互库索引

---

作者本人抖音：@Fade


## 赞赏

如果这个项目帮到了你，可以自愿扫码支持一下开发者。

**赞赏完全自愿，不影响任何正常使用，也不解锁或限制任何功能。**

![微信赞赏码](docs/support-qr.png)
