# 兼容性

当前版本 **V28.5**（versionCode 351），内置执行器 **26.7**。V26.0 起提供 **Root 完整模式**与**免 root（Binder）模式**两条路线；Root 完整模式公开验证覆盖 iQOO 13（V2408A）与 iQOO 15（V2505A，OriginOS 7）；Binder 路线依赖设备提供的 `vivo_light_service`。V26.1 改命名，V26.2 新增英文界面、浏览器检查更新与联系信息；V27.0 重做界面/弹窗/动效与四引擎官方灯效；V27.1 把执行器入口移进设置并改进首次/覆盖安装流程；V27.2 加入 iQOO 15 识别与 Binder 真机可点亮说明、Binder 模块管理与内置模块编辑；V27.3 加入移除执行器；V27.4 加入颜色重置与 iQOO 15 Root 支持说明；V27.5 Binder 内置光效扩充到 52 个并改模块方块为名称+渐变；V27.9 修复关灯/停止可靠性与充电优先级；V28.5 Binder 内置模板改为 7 基础 + 21 新模板并加入通知/来电提醒；执行器为 26.7。

## 支持矩阵

| 机型 / 系统 | 状态 | 说明 |
|---|---|---|
| iQOO 13（V2408A）· OriginOS 7 / Android 17 · `PD2408D_A_17.2.13.3.W10` | 已真机验证（主测试环境） | Root 路线 312 字节路径；Binder 路线为同一系统服务链路 |
| iQOO 13 · OriginOS 6 / Android 16 · `PD2408D_A_16.1.15.3.W10` | 已真机验证（抖音 @抉择 实测授权合入） | Root 路线 304 字节路径，v22.0 起按 SDK 36 优先 304 |
| iQOO 13 · OriginOS 5 / Android 15 · `PD2408_A_15.0.26.6.W10.V000L1` | 仅全量包静态核对，未真机实测 | Root 路线 304 字节路径，v22.7 起按 SDK 35 优先 304 |
| iQOO 15（V2505A）· OriginOS 7 / Android 17 | **Root 已真机验证；Binder 已有真机可点亮数据** | Root 路线 312 字节固定档位；不再弹出 iQOO 15 专属提示 |
| iQOO 15（V2505A）· OriginOS 6 / Android 16 · 海外全量包 `PD2505F_A_16.0.22.3.W20` | **Root 理论支持**；Binder 路线不设系统门槛 | Root 仅全量包静态反推，未逐版本真机 Root 验证 |
| iQOO 15（V2505A）· OriginOS 5 / Android 15 | **Root 理论支持**；Binder 路线不设系统门槛 | 未在真机 Root 环境验证 |
| 其它机型、其它系统版本、修改过的系统 | 未验证 | 不承诺可用；Root 路线的设备检查会影响启动，Binder 路线取决于系统服务是否存在 |

## 验证环境

- 主测试机：iQOO 13（V2408A），OriginOS 7 / Android 17，构建号 `PD2408D_A_17.2.13.3.W10`，KernelSU 临时内核 root。
- 另已验证：iQOO 13，Android 16 / OriginOS 6（`PD2408D_A_16.1.15.3.W10`，抖音 @抉择）。
- Android 15 / OriginOS 5 仅全量包静态核对（`PD2408_A_15.0.26.6.W10.V000L1`），未真机实测。
- iQOO 15（V2505A）：Root 路线在 OriginOS 7 已真机验证；OriginOS 6 / 5 理论支持。Binder 路线已有真机可点亮数据。
- 执行器：`halo_hook_pub` **26.1**（包名 `com.monsterhalo.pub`）。Root 路线的 v25.1 及以前能力有真机使用记录；V26.0 新增的双路线、Binder 路线、自定义 Plus/Ultra 和 Ultra 类型/控制值改动已通过本地回归与签名构建，Binder 路线的最终真机体验以实际使用为准。

v23.0 的独立「实时动画」功能已在 v24.0 彻底移除（普通灯效与后盖预览不受影响）；v23.1 起只维护单版本执行器。v24.0 的浅色模式、预览机身与系统切换后的界面重建由用户在 iQOO 13 上使用。

## 协议差异（312 / 304）

- Android 17 / OriginOS 7（OOS7）：驱动只接受 312 字节 `ioctl(0xC1387612)`，主测试机实测可用。
- Android 16 / OriginOS 6（OOS6）：驱动只接受 304 字节 `ioctl(0xC1307612)`，前 296 字节布局相同。执行器读取 `ro.build.version.sdk`，SDK 36 优先发 304。
- Android 15 / OriginOS 5（OOS5）：全量包静态核对显示驱动与 vlight-service 只接受 304 字节 `ioctl(0xC1307612)`，STOP 为 `0x760F`；AIDL V2 库、init、VINTF manifest 与 OOS6 逐字节一致。执行器按 SDK 35 优先发 304。尚未在 Android 15 真机实测。
- iQOO 15（V2505A）：Root 路线在 OriginOS 7 已真机验证；OriginOS 6 / 5 理论支持。驱动自定义命令只接受 312 字节 `ioctl(0xC1387612)`，官方 `setMutiLightEffect` 也只发 312 字节；执行器对 `V2505A` 固定 312、不回退 304。Binder 路线已有真机可点亮数据。
- 机型档位：执行器按 `ro.product.model` 与 SDK 选择协议并回退；`--check-device` 可输出机型、协议偏好与执行器版本/源码哈希等调试信息。
- STOP 拦截比较低 16 位，兼容 OOS6 HAL 的 `0x4020760F` 与 OOS7 的 `0x760F`。`0x4020760F` 发往 `/dev/blight`；vlight 的 STOP 为 `0x760F`。
- 两代官方固件的 `vendor_boot` 中驱动文件同名：`lib/modules/leds-aw22xxx.ko`。静态反汇编显示命令分发逻辑基本一致，差异为编译进驱动的 ioctl 结构大小（304 / 312）。传错大小时命令校验直接返回 `EPERM`，不读取用户缓冲区，也不发起 I²C 读写；节点正常打开的路径上，分发前调用一次 `cancel_work_sync`。见 [OriginOS6-OOS7-vlight驱动逆向.md](OriginOS6-OOS7-vlight驱动逆向.md)。

## 服务与线程要求

- Root 执行器只支持单线程的 `vlight-service`。接管前校验 exe、argv0、UID 1000 与线程数；线程数不为 1 时不接管并尽快放行。
- OOS7 实机该服务有 1 个线程。
- OOS6 `16.1.19.14.W10` 静态核对：服务启动时调用 `ABinderProcess_setThreadPoolMaxThreadCount(0)` 后进入线程池；按该配置不额外开 Binder 工作线程，无 OOS6 真机线程数记录。
- iQOO 15 海外 OOS6 的 `vlight-service` 同样先调用 `ABinderProcess_setThreadPoolMaxThreadCount(0)`，静态反推为单线程；无 iQOO 15 真机线程数记录。
- 若系统更新把服务改为多线程，Root 执行器拒绝接管并在状态文件中报告。见 [USAGE.md](USAGE.md) 第 7 节。
- 免 root（Binder）路线不接管、不 ptrace 服务；只以普通 App 身份调用 `vivo_light_service`，通过前台服务续播自己的灯光参数。

## WorkMode 与 Type

App 的 Type 为 `/dev/vlight` 直接接收的底层灯效类型，编号与官方 WorkMode 不同。V26.0 按驱动反汇编确认：

| Type | 真实情况 |
|---|---|
| 0 | 常亮 |
| 1 / 2 | 同一单色呼吸引擎，只用第一颗灯 |
| 3 / 4 | 同一 marquee 引擎 |
| 5 / 6 | 同一 flowing 引擎 |
| 7 / 8 | 驱动默认空操作，不写寄存器 |
| 9 / 10 | 未接入 |

Root 路线只使用 Type 0–6；官方 WorkMode 的 FLASH、FLASH_CYCLE、LASER、LASER_CYCLE 没有可用路径：本机 OOS7 的 HAL 拒绝 0/3，9/10 被映射成驱动不处理的 312 type 7/8。官方 `startLightJson` 提供 strobe / marquee / breathing 接口；本项目 Binder 路线实际使用 strobe 和 marquee（四色呼吸用 marquee/pulse，未调用 breathing）。四色呼吸/其他多色自定义由跑马（marquee）引擎实现，Root Type 1/2 呼吸引擎只支持单色。Type 说明见 [USAGE.md](USAGE.md)，取证见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md) 第 3 条。

## 适用范围

- **Root 完整模式**：需要 root 权限，仅限自有设备；当前验证环境为 KernelSU 临时内核 root，重启后失效。使用前核对机型与系统版本是否在支持矩阵内。
- **免 root（Binder）模式**：不需要 root，也不需要 Shizuku；依赖系统 `vivo_light_service` 和前台服务权限。代码不按 `Build.MODEL` 或 Android 版本设门槛；iQOO 13 / iQOO 15 中只要系统提供并兼容该服务即可调用。系统没有该服务、服务被系统更新改变或拒绝调用时会明确报错；其它 iQOO/vivo 机型未逐项验证。
- **iQOO 15（V2505A）**：Root 路线在 OriginOS 7 已真机验证；OriginOS 6 / 5 理论支持。Binder 路线已有真机可点亮数据。
- 其它机型、系统版本与修改过的系统未验证。Android 15 / OOS5 只有全量包静态核对。

## 已知限制

- Type 7–10 当前不可用；官方 FLASH / LASER 在本机 OOS7 固件上也没有可用路径。
- iQOO 15（V2505A）的 Root 路线在 OriginOS 7 已真机验证；OriginOS 6 / 5 理论支持。Binder 路线已有真机可点亮数据。iQOO 13 的 Android 15 / OOS5 仍仅静态核对。
- 免 root 路线只使用官方 JSON 的 strobe / marquee（四色呼吸用 marquee/pulse）与四灯颜色/参数；不支持 Root 的 Type 0–6、充电档位、逐灯关闭、多段编排等能力。
- 独立的「实时动画」功能/入口已在 v24.0 彻底移除（普通灯效与后盖预览不受影响）；v24.0 的浅色模式、预览机身与系统切换自动重建界面已由用户真机验收。
- App 预览（`HaloPreview`）为界面示意，不读取硬件状态。
- Root 路线升级 App 后执行器不自动替换，会弹「重装执行器」提示；也可在 设置 → 执行器 中重装 / 重启。
- 相邻灯区存在硬件导光漏光混色；关闭指定灯珠后其区域仍会被邻灯照亮，软件无法彻底压黑（见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md)）。
- 不扫描固件版本；App 启动固件矩阵本版不做。

## 第三方验证

OOS6（Android 16 / 内核 6.6.89）的 304 字节协议适配与真机验证由抖音 @抉择 提供并授权合入。
