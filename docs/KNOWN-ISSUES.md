# 已知问题与限制

当前版本 **V26.1**（versionCode 287），内置执行器 **26.0**。V26.0 起有 Root 完整模式与免 root（Binder）模式两条路线；V26.1 只改 App 文案/命名与文档，执行器逻辑未变。

## 1. V26.1 的验证范围

- 已通过的本地验证：`prefs + interface tests: OK`、`runtime: off / retry / recovery OK`、`halo logic tests: OK (681 checks)`、`binder logic tests: OK (165 checks)`、Android 源码全量编译、签名 APK 与资产/证书校验。
- V26.1 仅把单色呼吸引擎选项改名为「单色呼吸」并同步说明，不改变执行器、灯光时序或颜色；执行器仍为 26.0。
- v25.1 及以前的 Root 能力（312/304 协议、充电灯效、逐灯关闭、模式选择、浅色/预览等）已有 iQOO 13 真机使用/验证记录。
- V26.0 新增的双路线、Binder 路线、自制光效模板、Ultra 类型/控制值调整和按钮裁切修复尚未由用户在 V26.0 正式版上完成全量真机验收；最终以实际机型使用反馈为准。
- 双路线切换、Binder 自定义模板和持续循环的真实后台表现，建议按 [FAQ.md](FAQ.md) 与 [USAGE.md](USAGE.md) 验证后反馈。

## 2. 平台支持

- 公开验证以 iQOO 13（V2408A）为主：OriginOS 7 / Android 17 为主测试环境，OriginOS 6 / Android 16 有真机验证记录；OriginOS 5 / Android 15 仅全量包静态核对，未真机实测。
- **iQOO 15（V2505A）**：仅海外 OOS6 全量包 `PD2505F_A_16.0.22.3.W20` 静态反推，**理论可行，未经真机验证，不构成真机保证**。Root 路线保留固定 312 字节的单向静态档位并在启动时提示“未经真机”；Binder 路线是否能调用 `vivo_light_service` 也未经该机型真机验证。取证见 [iQOO15-vlight-全量包取证与接口笔记.md](iQOO15-vlight-全量包取证与接口笔记.md)。
- 其它机型、系统版本、修改过的系统均未验证。Root 路线受内置机型校验影响；Binder 路线还取决于设备是否提供可用的 `vivo_light_service`。
- 免 root 路线需要系统服务接受普通 App 调用；系统更新可能改变 Binder/JSON 行为，App 会明确报错而不是假装成功。

## 3. Type 7–10 与底层 Type 语义

- Root 路线当前不接入 Type 7–10（官方 WorkMode 的 FLASH / FLASH_CYCLE / LASER / LASER_CYCLE）。界面置灰或不提供；旧版本保存的 Type 7–10 自定义模块不显示，旧分段中使用 7–10 的官方段在打开 App 时清理。
- 按驱动反汇编，Type 0–6 不是七种独立引擎：T0 常亮；T1/T2 同一**单色呼吸引擎**（只用第一颗灯）；T3/T4 同一 marquee（四色呼吸/多色自定义也用它）；T5/T6 同一 flowing；T7/T8 是空操作、不写寄存器。Type 2/3/5 在自定义 Ultra 数据里迁移到 1/4/6；新 UI 的 Ultra 类型合并为常亮/单色呼吸/跑马/流光。
- 官方 WorkMode 是另一套编号；官方 `startLightJson` 提供 strobe / marquee / breathing 接口，本项目 Binder 路线实际使用 strobe / marquee（四色呼吸用 marquee/pulse，未调用 breathing），不能表达 Type 7–10 或官方 FLASH / LASER 路径。
- 312 包 +292 是 fallback 配置 id，不是循环次数；执行器固定发 `-1`。V26.0 的 Ultra 控制值只收 0–255，0=持续、1–255=有限；旧大数按迁移规则折算。

## 4. 免 root（Binder）路线的限制

- 只支持官方 JSON 的 strobe / marquee（四色呼吸用 marquee/pulse）、四灯颜色、亮度、速度、循环次数和自制 1–8 段模板；不支持 Root 的 Type 0–6、充电档位、逐灯关闭、多段编排（Root 版）和体检包。
- 灯效依赖前台服务、常驻通知和 WakeLock。Android 13+ 未授予通知权限时灯效仍可用，但常驻通知可能不显示；系统清理后台/强制停止 App 会停止灯效。
- 循环默认开启「持续循环」，由 App 的 `BinderService` 按段续播；关闭后按选定次数播完一轮自动停止并结束前台服务。它不是芯片级永久标志，而是 App 侧续播。
- 设备没有 `vivo_light_service`、服务调用失败或系统更新改变接口时会明确报错。免 root 模式不运行 root 执行器，不支持模式选择/官方 STOP 拦截。

## 5. App 预览不读取硬件状态

`HaloPreview` 为界面示意，不读取硬件状态，也不代表实际动画。实际颜色、效果与时序以执行器下发或 Binder 服务调用结果为准；硬件导光乱色也不在预览中完整模拟。

## 6. 升级 App 后 Root 执行器仍为旧版本

Root 执行器是 `/data/adb/monster_halo_pub` 下的独立 root 进程；升级 APK 不自动替换运行中的旧执行器。

- 「高级参数」小字显示 App 版本、内置执行器版本、运行中执行器版本与协议；运行版本缺失或与内置版本不一致时，状态胶囊第二行显示「执行器可更新」，不弹窗。
- 处理：点「重装 / 重启执行器」。重装不覆盖已有 `filter`。
- 免 root Binder 路线不使用 Root 执行器，升级后重新进入 App 并启动灯效即可。

## 7. 四灯相邻区域视觉混色（硬件导光漏光）

状态：已确认是硬件导光漏光，不是软件颜色计算错误；暂时没有软件手段能彻底消除。

- 相邻灯区颜色不同时，视觉上互相叠加。例：红色灯区受相邻紫色/绿色影响，偏粉/偏橙。
- 关掉某颗灯珠后，它所在区域仍会被相邻灯照亮，看到的是邻灯颜色的暗版；继续关掉相邻灯，该区域会变暗但只要还有别的灯亮着通常不会彻底黑。
- App 和执行器为四颗灯分别下发颜色；关闭某颗灯会把对应灯颜色置 0。官方 HAL 未见相邻混色补偿字段。
- 只能同时压暗相邻灯、把效果改成相邻相近色/渐变，或从硬件上隔光。

## 8. Android 15 / OriginOS 5 仅静态核对

- 全量包 `PD2408_A_15.0.26.6.W10.V000L1` 的静态核对：驱动与 vlight-service 只接受 304 字节 `ioctl(0xC1307612)`，STOP 为 `0x760F`；AIDL V2 库、init、VINTF manifest 与 OOS6 逐字节一致。
- 执行器按 SDK 35 优先发 304；App 对 Android 15 放行。未做 Android 15 真机完整交互验证。

## 9. 其它限制

- 独立的「实时动画」功能自 v24.0 起已移除：逐帧下发会触发 `led_init` 导致频闪，没有可用绕法；普通灯效与预览保留。
- App 启动固件矩阵不做：启动时不扫描、不提示固件版本；系统构建号按 [COMPATIBILITY.md](COMPATIBILITY.md) 核对。
- 仓库不包含签名密钥；密钥、签名与用户日志不入库。
- 反馈请附：App 版本、执行器版本、路线（Root / Binder）、机型、系统构建号、复现步骤、期望与实际结果；体检包分享前删除隐私内容；不要贴账号、序列号、IMEI 或密钥。
