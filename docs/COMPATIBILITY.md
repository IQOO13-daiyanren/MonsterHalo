# 兼容性与支持范围

当前版本 v22.9（versionCode 237）。本工具只在 iQOO 13（V2408A）上做过真机验证。**iQOO 15（V2505A）是理论适配，未在任何一台 iQOO 15 真机上测试，仅通过海外版 OOS6 全量包静态反推，不能视为已验证支持。**

## 支持矩阵

| 机型 / 系统 | 状态 | 说明 |
|---|---|---|
| iQOO 13（V2408A）· OriginOS 7 / Android 17 · `PD2408D_A_17.2.13.3.W10` | **已真机验证**（主测试环境） | 312 字节路径 |
| iQOO 13 · OriginOS 6 / Android 16 · `PD2408D_A_16.1.15.3.W10` | **已真机验证**（抖音 @抉择 实测授权合入） | 304 字节路径，v22.0 起按 SDK 36 优先 304 |
| iQOO 13 · OriginOS 5 / Android 15 · `PD2408_A_15.0.26.6.W10.V000L1` | **仅全量包静态核对，未真机实测** | 304 字节路径，v22.7 起按 SDK 35 优先 304 |
| iQOO 15（V2505A）· 海外 OOS6 `PD2505F_A_16.0.22.3.W20` | **仅全量包静态反推，未真机测试；不能视为已验证支持** | 固定 312 字节，不回退 304 |
| 其它机型、其它系统版本、修改过的系统 | 未验证 | App 会拒绝未知机型；未知 Android 版本提示后仍可尝试 |

## 真机验证环境

| 项 | 值 |
|---|---|
| 机型 | iQOO 13（V2408A） |
| 系统 | OriginOS 7 / Android 17 |
| 版本号 | `PD2408D_A_17.2.13.3.W10` |
| 另已验证 | Android 16 / OriginOS 6（`PD2408D_A_16.1.15.3.W10`，抖音 @抉择） |
| root | KernelSU 临时内核 root |
| 内核版本 | OriginOS 7 / Android 17：6.6.127；OriginOS 6 / Android 16：6.6.89；OriginOS 5 / Android 15：6.6.57 |
| 执行器 | `halo_hook_pub` 22.8（package `com.monsterhalo.pub`）——当前已完成的真机验证基于该版本 |
| iQOO 15（V2505A） | **仅海外 OOS6 全量包静态反推，未在任何 iQOO 15 真机上测试** |

v22.9 的版本/协议显示、体检包、状态字段与解析测试改动以本地构建、静态检查和自动测试为主，尚无真机交互验证记录；详见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md)。

## 协议差异（312 / 304）

- **Android 17 / OriginOS 7（OOS7）**：驱动只接受 312 字节 `ioctl(0xC1387612)`，主测试机实测可用。
- **Android 16 / OriginOS 6（OOS6）**：驱动只接受 304 字节 `ioctl(0xC1307612)`，前 296 字节布局相同。v22.0 起执行器读取 `ro.build.version.sdk`，SDK 36 优先发 304，不再先故意发一次 312。
- **Android 15 / OriginOS 5（OOS5）**：全量包静态核对显示驱动与 vlight-service 都只接受 304 字节 `ioctl(0xC1307612)`，STOP 为 `0x760F`；AIDL V2 库、init、VINTF manifest 与 OOS6 逐字节一致。v22.7 起按 Android SDK 35 优先发 304。**尚未在 Android 15 真机上实测。**
- **iQOO 15（V2505A）**：仅按海外 OOS6 `PD2505F_A_16.0.22.3.W20` 全量包静态反推。驱动 `leds-aw22xxx.ko` 的自定义命令只接受 312 字节 `ioctl(0xC1387612)`；官方 `setMutiLightEffect` 也只发这一条 312 字节命令（名称按取证笔记原文）。执行器对 `V2505A` 固定 312，失败直接报错，不再尝试 304。**未在任何 iQOO 15 真机上测试；国行 OOS7 只有增量包，未完整还原 vendor。**
- **机型档位**：执行器按 `ro.product.model` 区分。`V2505A` 固定 312；`V2408A` 按 SDK 35/36 优先 304、SDK 37 优先 312，失败后回退另一协议并缓存。`--check-device` 会输出 profile/sdk/preferred/experimental_iqoo15。
- **Android 15 早期测试**（`PD2408_A_15.0.26.0.W10.V000L1`）中 312 字节命令返回 `EPERM`；与上述 304 静态核对一致。
- 两代官方固件的 `vendor_boot` 里驱动文件同名：`lib/modules/leds-aw22xxx.ko`。静态反汇编显示命令分发逻辑基本一致，差异是编译进驱动的 ioctl 结构大小（304 / 312）；传错大小时命令校验直接返回 `EPERM`，不读取用户缓冲区，也不发起 I²C 读写；在节点正常打开的路径上，分发前会调用一次 `cancel_work_sync`。详见 [OriginOS6-OOS7-vlight驱动逆向.md](OriginOS6-OOS7-vlight驱动逆向.md)。
- STOP 拦截比较低 16 位，兼容 OOS6 HAL 的 `0x4020760F` 和 OOS7 的 `0x760F`。注意：`0x4020760F` 是发给 `/dev/blight` 的另一路，不是 vlight 的 STOP；vlight 的 STOP 是 `0x760F`。

## 服务与线程要求

- 执行器只支持单线程的 `vlight-service`，接管前校验 exe、argv0、UID 1000 和线程数；线程数不是 1 时不接管并尽快放行。
- OOS7 实机该服务只有 1 个线程。
- OOS6 `16.1.19.14.W10` 静态核对：服务启动时调用 `ABinderProcess_setThreadPoolMaxThreadCount(0)` 后进入线程池；按该配置不额外开 Binder 工作线程，但没有 OOS6 实机的线程数记录。它链接 AIDL V2 库（OOS7 是 V3）；执行器按 syscall 拦截，不依赖接口版本。
- iQOO 15 海外 OOS6 的 `vlight-service` 同样先调用 `ABinderProcess_setThreadPoolMaxThreadCount(0)`，静态反推为单线程；没有 iQOO 15 真机线程数记录。
- 若系统更新把服务改成多线程，执行器会拒绝接管并在状态里报告，而不是只拦主线程假装成功。详见 [使用指南](USAGE.md) 的状态说明。

## WorkMode 集合差异

App 里的 Type 不是官方 WorkMode 编号，而是 `/dev/vlight` 直接接收的底层灯效类型。当前控制方式只能使用 Type 0–6；官方 WorkMode 的 FLASH、FLASH_CYCLE、LASER、LASER_CYCLE 未接入，Type 7–10 在界面置灰。OriginOS 6 的 WorkMode 只有 0–8，没有激光模式；OriginOS 7 才有 0–10。详细映射见 [使用指南](USAGE.md)。

## 适用范围

本工具面向已解锁/可用的 root 环境（当前验证环境为 KernelSU 临时内核 root），只用于自己的设备。使用前请确认设备型号和系统版本与支持矩阵一致；运行需要 root 权限，临时 root 在重启后失效。

v22.0 起另对 OOS6 `16.1.19.14.W10` 与 OOS7 `17.2.13.3.W10` 的 vlight HAL / `leds-aw22xxx.ko` 做了静态核对；v22.1 基于代码审计收紧了锁范围、目标进程校验和发布门禁。

其他机型、系统版本和修改过的系统未验证。Android 15 / OOS5 只做了全量包静态核对；iQOO 15 只有海外 OOS6 全量包静态反推；这些路径的真实表现见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md)。

## 已知限制

- 未在任何 iQOO 15 真机上测试；未在 Android 15 真机上实测。
- Type 7–10 当前不可用。
- App 预览（`HaloPreview`）为界面示意，不读取硬件状态。
- 升级 App 后执行器不会自动替换，需要在 App 里重装/重启执行器。
- 相邻灯区存在视觉混色现象，原因未最终证明，状态为待验证（见 [KNOWN-ISSUES.md](KNOWN-ISSUES.md)）。
- 不扫描固件版本，不提供 App 启动固件矩阵（本版明确不做）。

## 致谢

- **抖音 @抉择**：提供并授权合入 OriginOS 6 / Android 16 / 内核 6.6.89 的 304 字节协议适配与真机验证。
