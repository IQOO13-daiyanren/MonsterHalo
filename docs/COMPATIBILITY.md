# 兼容性

当前版本 v24.9（versionCode 250），执行器 24.7。本版未做真机验收，历史真机验证仅在 iQOO 13（V2408A）上完成。iQOO 15（V2505A）为理论适配：未在任何 iQOO 15 真机测试，仅通过海外版 OOS6 全量包静态反推，不能视为已验证支持。

## 支持矩阵

| 机型 / 系统 | 状态 | 说明 |
|---|---|---|
| iQOO 13（V2408A）· OriginOS 7 / Android 17 · `PD2408D_A_17.2.13.3.W10` | 已真机验证（主测试环境） | 312 字节路径 |
| iQOO 13 · OriginOS 6 / Android 16 · `PD2408D_A_16.1.15.3.W10` | 已真机验证（抖音 @抉择 实测授权合入） | 304 字节路径，v22.0 起按 SDK 36 优先 304 |
| iQOO 13 · OriginOS 5 / Android 15 · `PD2408_A_15.0.26.6.W10.V000L1` | 仅全量包静态核对，未真机实测 | 304 字节路径，v22.7 起按 SDK 35 优先 304 |
| iQOO 15（V2505A）· 海外 OOS6 `PD2505F_A_16.0.22.3.W20` | 仅全量包静态反推，未真机测试；不能视为已验证支持 | 固定 312 字节，不回退 304 |
| 其它机型、其它系统版本、修改过的系统 | 未验证 | App 拒绝未知机型；未知 Android 版本提示后可继续 |

## 验证环境

- 机型：iQOO 13（V2408A）
- 系统：OriginOS 7 / Android 17
- 版本号：`PD2408D_A_17.2.13.3.W10`
- 另已验证：Android 16 / OriginOS 6（`PD2408D_A_16.1.15.3.W10`，抖音 @抉择）
- root：KernelSU 临时内核 root
- 内核版本：OriginOS 7 / Android 17 为 6.6.127；OriginOS 6 / Android 16 为 6.6.89；OriginOS 5 / Android 15 为 6.6.57
- 执行器：`halo_hook_pub` 24.7（包名 `com.monsterhalo.pub`）。真机验证记录主要基于 22.8 / 22.9；24.0 的深浅色与预览机身随主题切换已由用户在 iQOO 13 上验收；23.0 的独立「实时动画」功能已在 24.0 移除，23.1 的单版本改动尚未做完整真机记录
- iQOO 15（V2505A）：仅海外 OOS6 全量包静态反推，未在任何 iQOO 15 真机测试

v22.9 的版本/协议显示、体检包、状态字段与解析测试以本地构建、静态检查和自动测试为主，无真机交互验证记录。v23.0 的独立「实时动画」功能已在 v24.0 彻底移除（普通灯效与后盖预览不受影响）；v23.1 删除自用版执行器源码与 App 侧检查，启动/升级流程尚无完整真机记录；v24.0 的浅色模式、预览机身与系统切换后的界面重建由用户真机验收，见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md)。

## 协议差异（312 / 304）

- Android 17 / OriginOS 7（OOS7）：驱动只接受 312 字节 `ioctl(0xC1387612)`，主测试机实测可用。
- Android 16 / OriginOS 6（OOS6）：驱动只接受 304 字节 `ioctl(0xC1307612)`，前 296 字节布局相同。v22.0 起执行器读取 `ro.build.version.sdk`，SDK 36 优先发 304，不再先发一次 312。
- Android 15 / OriginOS 5（OOS5）：全量包静态核对显示驱动与 vlight-service 只接受 304 字节 `ioctl(0xC1307612)`，STOP 为 `0x760F`；AIDL V2 库、init、VINTF manifest 与 OOS6 逐字节一致。v22.7 起按 Android SDK 35 优先发 304。尚未在 Android 15 真机实测。
- iQOO 15（V2505A）：仅按海外 OOS6 `PD2505F_A_16.0.22.3.W20` 全量包静态反推。驱动 `leds-aw22xxx.ko` 的自定义命令只接受 312 字节 `ioctl(0xC1387612)`；官方 `setMutiLightEffect` 也只发这一条 312 字节命令（名称按取证笔记原文）。执行器对 `V2505A` 固定 312，失败直接报错，不再尝试 304。未在任何 iQOO 15 真机测试；国行 OOS7 只有增量包，`vendor` 未完整还原。
- 机型档位：执行器按 `ro.product.model` 区分。`V2505A` 固定 312；`V2408A` 按 SDK 35/36 优先 304、SDK 37 优先 312，失败后回退另一协议并缓存。`--check-device` 输出 `model/rc/kind/sdk/preferred/experimental_iqoo15/stamp`（`kind` 为机型档位，`stamp` 含执行器版本与源码哈希）。
- Android 15 早期测试（`PD2408_A_15.0.26.0.W10.V000L1`）中 312 字节命令返回 `EPERM`，与上述 304 静态核对一致。
- 两代官方固件的 `vendor_boot` 中驱动文件同名：`lib/modules/leds-aw22xxx.ko`。静态反汇编显示命令分发逻辑基本一致，差异为编译进驱动的 ioctl 结构大小（304 / 312）。传错大小时命令校验直接返回 `EPERM`，不读取用户缓冲区，也不发起 I²C 读写；节点正常打开的路径上，分发前调用一次 `cancel_work_sync`。见 [OriginOS6-OOS7-vlight驱动逆向.md](OriginOS6-OOS7-vlight驱动逆向.md)。
- STOP 拦截比较低 16 位，兼容 OOS6 HAL 的 `0x4020760F` 与 OOS7 的 `0x760F`。`0x4020760F` 发往 `/dev/blight`；vlight 的 STOP 为 `0x760F`。

## 服务与线程要求

- 执行器只支持单线程的 `vlight-service`。接管前校验 exe、argv0、UID 1000 与线程数；线程数不为 1 时不接管并尽快放行。
- OOS7 实机该服务有 1 个线程。
- OOS6 `16.1.19.14.W10` 静态核对：服务启动时调用 `ABinderProcess_setThreadPoolMaxThreadCount(0)` 后进入线程池；按该配置不额外开 Binder 工作线程，无 OOS6 真机线程数记录。该服务链接 AIDL V2 库（OOS7 为 V3）；执行器按 syscall 拦截，不依赖接口版本。
- iQOO 15 海外 OOS6 的 `vlight-service` 同样先调用 `ABinderProcess_setThreadPoolMaxThreadCount(0)`，静态反推为单线程；无 iQOO 15 真机线程数记录。
- 若系统更新把服务改为多线程，执行器拒绝接管并在状态文件中报告。见 [USAGE.md](USAGE.md) 第 7 节。

## WorkMode 集合差异

App 的 Type 为 `/dev/vlight` 直接接收的底层灯效类型，编号与官方 WorkMode 不同。当前控制方式只使用 Type 0–6；官方 WorkMode 的 FLASH、FLASH_CYCLE、LASER、LASER_CYCLE 没有可用路径：本机 OOS7 的 HAL 拒绝 0/3，9/10 被映射成驱动不处理的 312 type 7/8。OriginOS 6 的 WorkMode 为 0–8，无激光模式；OriginOS 7 为 0–10，但当前固件仍无法产生 9/10 的灯效。映射见 [USAGE.md](USAGE.md)，取证见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md) 第 3 条。

## 适用范围

运行环境为已解锁或可用的 root 环境（当前验证环境为 KernelSU 临时内核 root），仅限自有设备。运行需要 root 权限；临时 root 在重启后失效。使用前核对机型与系统版本是否在支持矩阵内。

v22.0 起对 OOS6 `16.1.19.14.W10` 与 OOS7 `17.2.13.3.W10` 的 vlight HAL / `leds-aw22xxx.ko` 做静态核对；v22.1 基于代码审计收紧锁范围、目标进程校验与发布门禁。

其它机型、系统版本与修改过的系统未验证。Android 15 / OOS5 只有全量包静态核对；iQOO 15 只有海外 OOS6 全量包静态反推。相关限制见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md)。

## 已知限制

- 未在任何 iQOO 15 真机测试；未在 Android 15 真机实测。
- Type 7–10 当前不可用；官方 FLASH / LASER 在本机 OOS7 固件上也没有可用路径。
- 独立的「实时动画」功能/入口已在 v24.0 彻底移除（普通灯效与后盖预览不受影响）；v24.0 的浅色模式、预览机身与系统切换自动重建界面已由用户真机验收。
- App 预览（`HaloPreview`）为界面示意，不读取硬件状态。
- 升级 App 后执行器不自动替换，需在 App 中重装 / 重启执行器。
- 相邻灯区存在视觉混色现象，原因未最终证明，状态为待验证（见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md)）。
- 不扫描固件版本；App 启动固件矩阵本版不做。

## 第三方验证

OOS6（Android 16 / 内核 6.6.89）的 304 字节协议适配与真机验证由抖音 @抉择 提供并授权合入。
