# iQOO 15（V2505A）vlight 全量包取证与接口笔记

日期：2026-12-19。对象是 iQOO 15 海外全量包 `PD2505F_EX_A_16.0.22.3.W20`（Android 16 / OriginOS 6），以及国行增量包 `17.1.11.14.W10`。本文结论来自静态取证，未做真机 Root 验证。

> **2026-12-28 更新**：根据真机反馈，iQOO 15（V2505A）的 **免 root（Binder）路线已可点亮**；**Root 路线已在 OriginOS 7 真机确认，OriginOS 6 / 5 理论支持**。

## 结论

- 后盖能量光环是 **4 颗 RGB 灯珠**（硬件侧确认）；每颗可以独立给颜色。芯片本身是 AW22127B，规格支持最多 9 组 RGB（27 颗单色 LED），但本机只装了 4 颗。
- 官方自定义四灯的 HAL 入口是 `setMutiLightEffect`，最终只发 **一条 312 字节 ioctl：`0xC1387612`**，未使用 304 字节命令。
- `/dev/vlight` 驱动只认 312 字节自定义命令；1–10 个灯位都接受，当前 App 发 4 个。
- 官方 `vlight-service` 启动时调用 `ABinderProcess_setThreadPoolMaxThreadCount(0)`，单线程，满足执行器 attach 要求。
- 普通官方预设不是 312，会走 40 / 20 / 32 / 4 字节命令；拾音走 72 字节。当前 App 只做自定义四灯；「永远亮」模式会把这些官方状态命令一并拦截，否则官方可能覆盖四灯效果。
- 原始全量包已删除；关键二进制、官方框架 JAR、反编译接口和本笔记保存在 `iQOO-vlight-interface-backup-20261219.tar.zst`。

## 1. 样本与版本

- 海外全量：`iqoo15-global-16.0.22.3.W20.zip`，15,013,035,128 字节；QFIL 目录前缀 `PD2505F_EX_A_16.0.22.3.W20.V000L1_vivo_qcom_LA.VENDOR.16.2.0.r1-02800-kaanapali.0-1-sm88xx_split`。
- 国行增量：`iqoo15-cn-17.1.11.14.W10.zip`，5,290,884,838 字节；目标版本 `17.1.11.14.W10`，底座 `16.0.30.23.W10`。增量需要底座才能完整还原，本次没有拿到底座，无法把国行 OOS7 的 `vendor` 全部解出；国行真机仍需实测。
- 型号：`V2505A`（国行）；全量包是 `PD2505F`（海外）。
- 系统：Android 16 / OriginOS 6；AIDL V2。
- 芯片：AW22127B；驱动 `leds-aw22xxx.ko`，vermagic `6.12.58-android16-6-gb54faf65b71c-4k`。
- 说明：`support_light_type=6`、`light_item_nfc=true` 等属于灯效类型/功能开关，**与灯珠数量无关**，不能当作“6 颗灯”。

## 2. 官方软件链路

```
Settings / GameCube / system UI
  -> com.vivo.framework.vivolight.VivoLightManager（vivo-framework.jar）
  -> vivo.app.vivolight.IVivoLightManager
  -> com.vivo.services.vivolight.VivoLightManagerService（vivo-services.jar）
  -> DualLightHalWrapper
  -> vendor.vivo.hardware.vlight.IVlight/default（AIDL V2）
  -> /vendor/bin/hw/vendor.vivo.hardware.vlight-service
  -> /dev/vlight
  -> leds-aw22xxx.ko
  -> AW22127B
```

补充：

- `/system/bin/vlightstore` 只读写 `/dev/block/by-name/reserved` 里的 `DynamicLight-store` 数据，不属于灯控协议。
- Settings 里有 `VivoLightManagerServiceWrapper`、`VLightEffectUtils`；GameCube / vivogame / SystemUI / GlobalAnimation / VivoDaemonService 也引用 `VivoLightManager` 或 `VLightEffectUtils`。这些是高层调用方，不直接发 ioctl。
- `VivoLightManager` 的公开高层接口包括 `hasLight`、`getLightCase`、`getLightType`、`startLight`、`startLightByDuration`、`startLightByTimes`、`startLightForGame`、`startLightForIncoming`、`stopLightAll`、`stopLightById`、`stopLightByLightType`、`updateBrightnessById` 等。四灯独立颜色最终仍由 `VivoLightManagerService` / `DualLightHalWrapper` 转成 vendor AIDL 的多灯状态。

## 3. 驱动与 ioctl

文件：`vendor/lib/modules/leds-aw22xxx.ko`，124,456 字节，SHA-256 `8fee07ac60d8446f37fd24cbcc17920c83b1907b4d4c7cc576e2e9585c3b5030`。

- 没有 `.BTF`，但符号表保留；命令分发 `aw22xxx_ioctl`。
- 自定义命令只比较 `0xC1387612`（312 字节）；不存在 304 分支。
- 312 结构 `led_custom_config`：`type`、`led_list_len`、`led_list[10]`、`durationOrCycle`、`fallback`、`Imax`、`cycleTime`。
- `led_list_len` 校验范围 1–10；App 发 4。
- `led_single` 每项 28 字节：`ledNo`、`argb`、`riseTime`、`onTime`、`fallTime`、`offTime`、`relativeTime`。
- 低层类型 0–6 都有处理分支：常亮、呼吸、呼吸循环、跑马、跑马循环、流光、流光循环。官方 `WorkMode` 还包含 `FLASH` 和 `FLASH_CYCLE`，不用于多灯自定义。
- `Imax==0` 时驱动默认 30mA / 25mA / 25mA，不会因 App 不填 Imax 直接熄灭。官方会写入由亮度算出的 Imax；当前 App 依赖默认电流，这是亮度/电流精度差异，命令号正确。
- 官方 HAL 的 `fallback` 字段放在 312 的 +0x124；当前 App 该位置始终发 `repeat = -1`，与官方“无 fallback”哨兵一致。

## 4. 官方 AIDL（V2）

服务：`vendor.vivo.hardware.vlight.IVlight/default`，AIDL 版本 2。服务二进制 69,664 字节，SHA-256 `e371f76996aeba4eaa93bcdcb206959d574413fb353c219b827fbf15dcc7d8fc`。VINTF manifest 为 2；`vlight-service` 主函数设置线程池上限为 0。

方法：

- `hasLight()`
- `setLightEffect(VlightState)`
- `setLightEffectAndTime(int,int,int)`
- `setLightEffectAndCycle(int,int,int)`
- `setBrightness(int)`
- `stopLight()`
- `getlight() -> VlightInfo`
- `getEffectPeriod(int)`
- `setMutiLightEffect(VlightMultiState)`
- `setColorLightEffectAndTime(int,int,vector<int>,int)`
- `setColorLightEffectAndCycle(int,int,vector<int>,int)`

### 4.1 Java 侧字段

`vendor.vivo.hardware.vlight.VlightSingle`（由该类反编译）：

- `idx`
- `color`
- `amp`
- `riseTime`
- `onTime`
- `fallTime`
- `offTime`
- `relativeTime`

`VlightMultiState`：

- `mode: byte`
- `leds: List<VlightSingle>`
- `colorMoveFlag: boolean`
- `duration_ms`
- `brightness`
- `fallback`

`VlightState`：

- `mode: byte`
- `color`
- `brightness`
- `riseTime`
- `onHoldTime`
- `fallTime`
- `offHoldTime`
- `duration_ms`
- `fallback`

`VlightInfo`：

- `capacity`

`WorkMode`：

- `FLASH=0`
- `BREATH=1`
- `CONSTANT=2`
- `FLASH_CYCLE=3`
- `BREATH_CYCLE=4`
- `MARQUEE=5`
- `MARQUEE_CYCLE=6`
- `FLOWING=7`
- `FLOWING_CYCLE=8`

官方多灯会把 `mode` 映射到低层类型，再把 `leds` 中的每一项转成 28 字节 `led_single`。`color` 与 `amp` 在服务端合成 ARGB。

## 5. 官方实际下发的 ioctl

对 `vlight-service` 的静态核对结果：

- `0x760F` / `0x4020760F`：STOP。
- `0xC028760B`，40 字节：`VLIGHT_START_LIGHT_PARAMS`。
- `0x4014760D`，20 字节：`VLIGHT_START_LIGHT_CONSTANT`。
- `0xC020760C`，32 字节：`VLIGHT_START_LIGHT_PREBAKE`。
- `0x4004760E`，4 字节：`VLIGHT_UPDATE_BRIGHTNESS`。
- `0xC0087610`，8 字节：查询效果周期（`getEffectPeriod`），**必须放行**。
- `0xC1387612`，312 字节：`VLIGHT_NEW_PLAY_CUSTOM`，也是自定义多灯的唯一发包。
- `0xC0487616`，72 字节：驱动侧是 `led_audio_config`，官方拾音/音频路径使用。
- 本次服务代码中未看到 `0x760A` 的调用；驱动里虽有该号分支，不能把它当作当前官方常规行为。

官方 `setMutiLightEffect` 的函数区间约在 `0x6890–0x737c`。它构造 312 字节包，随后只执行一次 `ioctl(0xC1387612)`；没有先发 STOP/PREBAKE/PARAMS。当前 App 只发 312 的做法与该官方路径的底层行为一致。

## 6. App 当前适配与差异

- 机型白名单：`V2408A`、`V2505A`。
- V2505A 固定 312，不尝试 304；失败直接报错。V2408A 继续按 Android SDK 优先 304/312 并回退。
- 执行器版本 22.8；接管前校验服务 exe、argv0、UID 1000、单线程。
- 「永远亮」（原 `filter=block`）拦截低 16 位的官方状态命令：0x760B、0x760C、0x760D、0x760E、0x7612、0x7616；STOP 单独拦。查询 `0x7610` 继续放行。
- 默认「跟随系统」（原 `filter=pass-system`）允许官方场景暂时接管，放行官方收尾 STOP 后恢复我们的效果；若希望官方完全无法改灯，在 App「模式选择」切到「永远亮」。
- 执行器会把见过的 ioctl 命令号写进 `/data/adb/monster_halo_pub/halo_hook_pub.log`，可用来看官方实际下发了什么。

历史构建：`HaloControlPub.apk`，versionCode 236，versionName `22.8`，执行器 22.8，SHA-256 `616134d5301b90920a2a90e74bb66694ee881c872c318fd9e421ef5589a010ef`。当时对 iQOO 15 没有真机 Root 验证；现在 Root 路线已在 OriginOS 7 真机确认。

## 7. 仍需验证与限制

- iQOO 15 Root 路线在 OriginOS 7 已真机确认；OriginOS 6 / 5 理论支持，未逐版本真机 Root 验证。
- 真实灯珠数量、光效方向/顺序、亮度和电流表现、服务线程数、「永远亮」模式是否会影响用户保留的官方功能，仍需更多真机记录。
- 国行 OOS7 只有增量包，未完整还原 vendor；本文的官方代码结论主要来自海外 OOS6。
- 拾音光效、屏幕光效没有在 App 中实现；本次只验证四灯自定义通道。
- 后盖预览仍使用 iQOO 13 示意图。

## 8. 关键文件 SHA-256

- iQOO 15 `vendor.vivo.hardware.vlight-service`：`e371f76996aeba4eaa93bcdcb206959d574413fb353c219b827fbf15dcc7d8fc`
- iQOO 15 AIDL V2 库：`eac41c9666e89fff9c5269148f2364956d8c05708c9a3a48aa1700176a62bfb3`
- iQOO 15 驱动：`8fee07ac60d8446f37fd24cbcc17920c83b1907b4d4c7cc576e2e9585c3b5030`
- iQOO 15 `vlightstore`：`84b3ea01dcb87225c4a74d323df6fe22b524f354672d63d0ecb1a0fb41f593e9`
- iQOO 15 `vivo-services.jar`：`12c896a7a8d525fedfdb520c0f19f822ef8668c3f3fc050d92fbd13dbdd5cbfb`
- iQOO 15 `vivo-framework.jar`：`7f0c88bef70f12e2d7a9beb8171f0b31d55f6ef3a149d45c2f115bcfe9040999`
- 正式 APK：`616134d5301b90920a2a90e74bb66694ee881c872c318fd9e421ef5589a010ef`

## 9. 删除与重新获取

删除的是原始固件大文件：iQOO 15 海外 zip、国行增量 zip、iQOO 15 的 `vendor`/`system` 展开树，以及 iQOO 13 的 OOS5/OOS6 全量包、payload 和 OOS7 提取目录。保留项目源码、正式 APK、文档和本备份包。

以后重新获取时按以下识别：

- iQOO 15 海外：`iqoo15-global-16.0.22.3.W20.zip`，15,013,035,128 字节。
- iQOO 15 国行增量：`iqoo15-cn-17.1.11.14.W10.zip`，5,290,884,838 字节；需要 `16.0.30.23.W10` 底座才能还原完整 vendor。
- iQOO 13 OOS5：`PD2408_A_15.0.26.6.W10.V000L1`（9,080,647,711 字节，详见 `OriginOS6-OOS7-vlight驱动逆向.md`）。
- iQOO 13 OOS6：`PD2408_A_16.1.19.14.W10.V000L1`（10,170,061,816 字节，详见同文档）。
- iQOO 13 OOS7：实机 `PD2408D_A_17.2.13.3.W10`。
