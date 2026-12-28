玩机小白，有漏洞勿喷 😭

# Monster Halo

iQOO 13（V2408A）后盖 Monster Halo 光环控制工具；iQOO 15（V2505A）的免 root（Binder）路线也已实测可点亮。**有无 root 均可**，V26.0 起有两条正式路线：

- **Root 完整模式**：root 执行器直接控制 `/dev/vlight`，支持底层 Type、逐灯时序、多段编排、充电灯效、自定义 Plus 和开发者模式「自定义 Ultra！」。
- **免 root（Binder）模式**：不申请 root，不需要 Shizuku，直接调用系统 `vivo_light_service`，支持 17 个内置光效、1–8 段自制光效模板、四灯颜色、亮度、速度和循环次数 / 持续循环。

首次启动选择一次，之后可在「设置」里切换；切换路线时会先关闭另一条路线的灯光。**Root 不再是使用全部功能的硬门槛**，但如果要底层 Type、逐灯时序、充电灯效和「自定义 Ultra！」等 Root 能力，仍需要 root。

当前版本：**V27.2.1**（versionName `27.2.1`，versionCode **314**），内置执行器 **26.0**（本次未改执行器）。包名 `com.monsterhalo.pub`；v21.17 起更换包名和签名，旧包名版本不能覆盖安装，旧配置也不会迁移。源码、测试和构建脚本全部开源（MIT）。

## V27.2.1 补丁

- **Binder 支持删除模块**：长按拖动到屏幕底部红色垃圾桶即可删除，长按菜单也提供「删除」；内置和自制模块都可以删。
- **恢复默认模块**：Binder 的「自制光效」管理器里新增「恢复默认模块」，可恢复 17 个内置模块、重置顺序/名称/参数，自制模板保留。
- **保护**：至少保留一个模块，避免把网格删空。
- **版本**：App 27.2.1 / versionCode 314，内置执行器仍为 26.0（未改执行器）；签名证书、包名不变，可直接覆盖 27.2 安装。
- **测试**：halo logic `688`、binder logic `165`、C prefs/runtime 全部通过；签名构建通过。

## V27.2 更新

- **iQOO 15 免 root 路线已实测可点亮**：根据抖音朋友的真机数据，iQOO 15（V2505A）走 Binder 路线可以直接点亮；Root 路线仍只有静态反推、未在真机验证，启动 Root 前会明确提示。
- **自动识别机型**：`V2408*` 显示 iQOO 13，`V2505*` 显示 iQOO 15；Root 首页、Binder 首页和 Root 更多页页脚会跟着变。
- **Binder 模块管理补齐**：Binder 的 17 个内置光效 + 自制模板现在支持长按拖拽排序、模块自命名，顺序和名字都会保存。
- **长按编辑参数**：长按模块不拖动会出菜单（重命名 / 编辑参数 / 恢复默认）。自制模板打开原编辑器；**17 个内置模块也能直接改参数并就地覆盖**，后台实际播放会使用改后的模板，也可以一键恢复默认。
- **版本**：App 27.2 / versionCode 313，内置执行器仍为 26.0（未改执行器）；权限保持 5 项，没有 `INTERNET`。
- **测试**：`halo logic tests: OK (688 checks)`、`binder logic tests: OK (165 checks)`、C prefs/runtime 全部通过；签名构建通过。

## V27.1 更新

- **首页去重装大按钮**：移除「重装 / 重启执行器」入口，下面的预览和卡片直接上移。
- **执行器安装走弹窗**：首次进入 Root 路线且没装过执行器时，自动弹「安装执行器」确认；未安装时连接条显示「执行器未安装 / 首次使用需授权 root 后安装」，只有点确认才会部署。
- **执行器维护进设置**：Root 用户真正装过执行器后，设置里才出现「执行器」卡片，内含「重装 / 重启执行器」；没装过的人看不到，避免误点。
- **覆盖安装提示**：App 被覆盖安装后，启动时弹「检测到覆盖安装」，提供「重装执行器 / 稍后」；旧 27.0 用户升级也会识别。提示只弹一次，之后可在设置里处理。
- **卸载重装不继承旧执行器**：全新安装不再把 `/data/adb` 里残留的旧执行器状态当成本机已安装，也不会误显示已连接；安装确认/重装弹窗不能点外面误关。
- **版本**：App 27.1 / versionCode 310，内置执行器仍为 26.0（未改执行器）；权限保持 5 项，没有 `INTERNET`。
- **测试**：`halo logic tests: OK (688 checks)`、`binder logic tests: OK (165 checks)`、C prefs/runtime 全部通过；签名构建通过。

## V27.0 更新

- **界面彻底翻新**：Root 路线改成「光环 / 更多」两页，控制与灯效放在同一页；Binder 路线单页化，不再有空的「更多」页。
- **手机预览重做**：浅色机身为银白渐变，深色保持深色；去掉白卡外框，手机直接悬浮在彩色 Aurora 渐变背景上。
- **弹窗统一磨砂**：所有 AlertDialog、调色盘、模式选择、路线切换弹窗都改成更不透明的玻璃底，并开启系统级背景模糊；Android 12 以下自动回退。
- **动效重做**：欢迎页约 3.3 秒分层弹簧入场（顶部导航 → Hero → 预览 → 主控卡 → 效果卡），按钮和卡片有按压缩放、回弹、玻璃呼吸与触觉反馈。
- **Root 操作简化**：官方灯效只显示 4 套真实引擎（常亮 / 单色呼吸 / 跑马 / 流光），移除 Type 7–10 与重复的 Type 2/3/5；自定义 Plus / Ultra 移进「更多」，保存后自动回到光环页并滚到效果区。
- **安全面板**：原「高级参数」更名为「安全」，删除与效果速度重复的周期微调、与 Ultra 偏移重复的 u18 叠加；保留停止执行器、本地体检包、版本/执行器协议信息。
- **版本**：App 27.0 / versionCode 307，内置执行器仍为 26.0（未改执行器）；权限仍为 5 项，没有 `INTERNET`。
- **测试**：halo logic `688`、binder logic `165`、C prefs/runtime 全部通过；本地签名构建和资产校验通过。

## V26.2 更新

- **全英文界面**：设置里新增「语言 / Language」，可一键切换「简体中文 / English」；默认跟随系统语言，切换后立即生效并记住。MainActivity、BinderActivity、SettingsActivity 会刷新，Binder 前台通知和服务文案同步更新。
- **检查更新（零网络权限）**：设置 → 关于新增「检查更新 / Check for updates」，用浏览器打开 GitHub `releases/latest`。App 仍然**不申请 `INTERNET` 权限**、不后台联网、不自动上传任何东西；点击后由浏览器负责联网。
- **联系作者**：设置底部新增抖音 `69499082970`、Telegram `@fadelQ13`（`t.me/fadelQ13`）；有问题、改进建议，甚至想骂都可以联系我。Telegram 链接可直接点击，由系统浏览器/Telegram 打开。
- **版本**：App 26.2 / versionCode 288；内置执行器仍为 26.0（本次未改执行器）。权限仍为 `VIBRATE`、`WAKE_LOCK`、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`，没有 `INTERNET`。
- 本地回归：`halo logic tests: OK (688 checks)`、`binder logic tests: OK (165 checks)`；C prefs/runtime 均通过。

## V26.1 更新

- **把名字说清楚**：Ultra 和官方 Type 列表里的底层 Type 1/2 单色引擎改名为「**单色呼吸**」。
- **引擎边界**：Root 底层 Type 1/2 的呼吸引擎只读第一颗灯颜色，**本身只支持单色**；四色呼吸和其他多色自定义要通过**跑马（marquee）引擎**实现。
- 主界面「呼吸」预设、自定义 Plus 的四色呼吸模板、Binder 的「呼吸」按钮、Binder 自制模板里的呼吸段，都是 **marquee/pulse 四色实现**，所以这些地方继续叫「呼吸」，不要和单色呼吸引擎混淆。
- Binder 路线的自制模板和内置光效当前没有调用官方 `breathing` 类型；四色呼吸用的是 `marquee` 的 pulse 子类型。
- 本次无功能逻辑变化、无执行器变化；versionCode 287 高于 V26.0 的 286，可直接覆盖升级。

## V26.0 更新

- **双路线**：首次启动询问「是否使用 Root？」；是 → Root 完整模式，否 → 免 root（Binder）。选择会记住，设置里随时可改，切换时收掉另一条路线的灯光。
- **Root 光效扩容**：24 项预设（含关闭）。保留并重做原有常亮、呼吸、脉冲、闪烁、流光、跑马；新增 6 个官方同款（频闪、追逐、双闪、方波、彗星、交替）和 11 个自研光效（潮汐、星火、涟漪、萤火、极光、星环、月相、旋涡、浪涌、幻影、风铃）。
- **Root 自定义升级**：
  - 「自定义 Plus」：8 个槽位，四灯共用四段亮度曲线 + 四灯相位偏移，4 个模板（呼吸、彗星、方波、涟漪），实时预览。
  - 「自定义 Ultra！」：8 个槽位，开发者模式。四灯独立颜色、亮度、亮灭，逐灯 t1–t4 与偏移，底层类型合并为常亮 / 单色呼吸 / 跑马 / 流光（V26.1 起把原来的「呼吸」标为「单色呼吸」）；控制值只收 0–255，**0 = 持续循环，1–255 = 有限**。
- **彻底移除心跳**：Root 旧心跳/重复模式读取时归一为呼吸；Binder 删除心跳光效。
- **Binder 路线**：17 个内置光效（7 个基础 + 10 个固定配色）：「频闪、追逐、双闪、呼吸、方波、彗星、交替」+「霓虹、落日、冰川、森语、樱粉、紫夜、熔金、薄荷、赛博、星云」。
  - 自制光效模板：最多 8 个，每个 1–8 段，每段可选官方 strobe/marquee 基础动作、四色、周期、次数、亮度。
  - 循环次数 1–50，下面新增「持续循环」开关；默认开启（保持原来一直亮），关闭后按次数播完就停。
  - 前台服务 + 常驻通知 + 一键熄灭；App 切到后台仍保持灯效。
- **底层语义修正**：按驱动反汇编确认 Type 0–6 不是七种独立效果——T0 常亮；T1/T2 同一单色呼吸引擎（只用第一颗灯）；T3/T4 同一 marquee（四色呼吸/多色自定义也走它）；T5/T6 同一 flowing；T7/T8 是空操作。Type 7–10 不再提供；自定义 Ultra 选项合并为 4 类，旧 Type 2/3/5 和旧大数自动迁移。
- **删除会误导的「循环次数」底层字段**：312 包 +292 实际是 fallback 配置 id，不是循环次数。现在固定 `-1`；旧数据里的 `-1..999` 仍能读入但不生效。
- **启动与 UI**：Root 效果区默认 24 项（4 列 × 6 行）；新增设置入口；修复进场第一帧按钮只显示半个；修复按钮按下放大时被外层容器的方框裁掉边缘；保留开场动画、拖拽排序、长按改名、拖底删除、深浅色跟随。
- **既有能力保留**：多段编排（最多 8 段）、充电灯效（最多 12 档）、模式选择（永远亮 / 跟随系统）、逐灯关闭、亮度/幅度/四灯颜色、本地体检包、状态卡。多段、充电、Type 和逐灯关闭仅 Root 路线支持。

## 支持情况

| 机型 / 系统 | 状态 |
|---|---|
| iQOO 13（V2408A）· OriginOS 7 / Android 17 · `PD2408D_A_17.2.13.3.W10` | 已真机验证（主测试环境） |
| iQOO 13（V2408A）· OriginOS 6 / Android 16 · `PD2408D_A_16.1.15.3.W10` | 已真机验证（304 字节路径，抖音 @抉择） |
| iQOO 13（V2408A）· OriginOS 5 / Android 15 · `PD2408_A_15.0.26.6.W10.V000L1` | 仅全量包静态核对，未真机 |
| iQOO 15（V2505A）· 海外 OOS6 `PD2505F_A_16.0.22.3.W20` | **免 root Binder：已由抖音朋友实测可点亮；Root：仅全量包静态反推，未在真机验证，不构成保证** |
| 其它机型、系统版本、修改过的系统 | 未验证 |

Root 路线当前验证环境是 KernelSU 临时内核 root（重启后失效）。免 root 路线依赖设备提供 `vivo_light_service`；系统更新或设备差异可能导致调用失败，App 会明确报错，不会假装启动成功。

## 安装

仓库根目录提供 `HaloControlPub.apk`，校验值见 `SHA256SUMS`。

1. 先把 APK 放到 `/data/local/tmp` 再安装。直接从 `/sdcard` 安装可能失败：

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
   - **是，Root**：进入 Root 完整模式。点「一键启动」，在 root 管理器中授权；执行器会部署到 `/data/adb/monster_halo_pub/`。
   - **否，免 root**：进入 Binder 模式，不申请 root；系统会显示前台常驻通知，建议允许通知权限。
3. 之后随时可在「设置 → 控制方式」切换路线；切换时会先关闭当前灯光、收掉另一条路线的控制状态。

升级说明：升级前先关闭光环并等灯灭（若开启充电灯效，同时拔掉充电器）；覆盖安装后，Root 路线启动时会弹「重装执行器」提示，也可以稍后在设置 → 执行器里重装/重启。未装过执行器的用户看不到这个入口。从旧版升级首次打开会询问控制方式，旧配置会保留。

## 权限与访问范围

App 申请以下权限，**没有 `INTERNET`、没有存储权限、没有后台定位**：

- `VIBRATE`
- `WAKE_LOCK`
- `POST_NOTIFICATIONS`（Binder 前台通知；Android 13+）
- `FOREGROUND_SERVICE`
- `FOREGROUND_SERVICE_SPECIAL_USE`（Binder 路线保持灯效的前台服务）

Root 执行器读取 SharedPreferences、`/dev/vlight`、`/sys/class/leds/aw22xxx_led/effect`、`/sys/class/power_supply/` 下电池/充电只读节点、`/data/adb/monster_halo_pub/filter`；写状态文件、日志、锁文件和 root-only 的 owned 标记；并对 `vlight-service` 做 ptrace 拦截。`effect` 节点为 `0x00` 时会写 `1` 唤醒。

它不访问 `/dev/block/*`、分区、`/system`、`/sys/class/leds/aw22xxx_led/reg` 和寄存器 `0x05`/`0x0E`，不终止或重启 `vlight-service`。免 root 路线不启动 root 执行器，只通过普通 App 身份调用系统 `vivo_light_service` 的 `startLightJson` / 停止接口，并通过自己的前台服务续播。

体检包只在本机生成，内容含设备信息、状态、`filter` 和日志；由用户手动复制、保存或分享，不会自动上传。完整访问范围见 [docs/USAGE.md](docs/USAGE.md)。

## 已知限制

- 底层 Type 7–10（官方 WorkMode 的 FLASH、FLASH_CYCLE、LASER、LASER_CYCLE）在当前控制链路里不可用；自定义 Ultra 已合并为 4 个有效类型。
- 免 root 路线只使用官方 JSON 能表达的 strobe / marquee（四色呼吸用 marquee/pulse）与四灯颜色/参数；不支持 Root 的 4 套引擎、充电档位、逐灯关闭等能力。
- iQOO 15（V2505A）的**免 root Binder 路线已有真机可点亮数据**；**Root 路线仍只有海外 OOS6 全量包静态反推，未在 iQOO 15 真机验证**，不能视为已支持；Root 路线仍保留该机型的 312 字节静态档位并在启动时提示“未经真机”。
- App 里的光环预览是界面示意，不读取硬件状态；四灯相邻区域存在硬件导光漏光混色，软件无法彻底压黑。
- 整个项目仍处于持续真机验证阶段；v26.0 新增的双路线、Binder 自定义模板、Ultra 类型/控制值改动和按钮裁切修复已通过本地 C/Java 回归与签名构建，最终以真机使用为准。详细状态见 [docs/KNOWN-ISSUES.md](docs/KNOWN-ISSUES.md)。
- 独立的「实时动画」功能自 v24.0 起已移除（逐帧下发会触发 `led_init` 频闪）；普通灯效与预览保留。

## 文档

[使用说明](docs/USAGE.md) · [FAQ](docs/FAQ.md) · [已知问题](docs/KNOWN-ISSUES.md) · [兼容性](docs/COMPATIBILITY.md) · [构建与测试](docs/BUILD.md) · [版本记录](CHANGELOG.md) · [贡献指南](CONTRIBUTING.md) · [文档索引](docs/README.md)

技术资料：[APK 技术原理](docs/MonsterHalo-APK-技术原理解析.md)、[OOS6/OOS7 驱动逆向](docs/OriginOS6-OOS7-vlight驱动逆向.md)、[iQOO 15 全量包取证与接口笔记（Root 仅静态、Binder 已实测点亮）](docs/iQOO15-vlight-全量包取证与接口笔记.md)。

## 协议参考与致谢

- [monster_halo](https://pub.dev/packages/monster_halo) 0.1.0（MIT，作者 amarnathcjd，源码：[github.com/amarnathcjd/monster_halo](https://github.com/amarnathcjd/monster_halo)）：本项目 Binder 路线的 `vivo_light_service` 调用协议与已用 marquee 子类型取值参考了该项目。该 Flutter/Kotlin 包不随 APK 分发，不是本 App 的运行时依赖；本项目的 Binder 实现为独立原生 Java 代码。

## 联系

- 抖音：`69499082970`
- Telegram：`@fadelQ13`（[t.me/fadelQ13](https://t.me/fadelQ13)）
- 有问题、改进建议都可以联系我；想骂也随便骂。

## English

The app UI can be switched to full English: **Settings → Language → English** (it follows the system language by default). “Check for updates” opens GitHub Releases in your browser; the app itself has **no `INTERNET` permission**. Contact: Douyin `69499082970`, Telegram `@fadelQ13` ([t.me/fadelQ13](https://t.me/fadelQ13)). Source, tests and build scripts remain MIT-licensed.

## 许可证

MIT License，见 [LICENSE](LICENSE)。


## UI 组件灵感

本项目的界面、布局与动效参考了以下公开组件/设计资源；仅作设计灵感，没有复制其源码，也不是本 App 的运行时依赖（各项目许可以其仓库/站点为准）：

- [React Bits](https://reactbits.dev/)：Aurora、Gradient Text、Spotlight 等
- [Aceternity UI](https://ui.aceternity.com/)：Animated Tabs、Bento Grid、Glow Card 等
- [Motion Primitives](https://motion-primitives.com/)：微交互与弹簧动效
- [Cult UI](https://www.cult-ui.com/)：创意交互组件
- [Animate UI](https://animate-ui.com/)：动画组件与基础控件
- [Libraries.dev](https://libraries.dev/)：UI 动效与交互库索引
