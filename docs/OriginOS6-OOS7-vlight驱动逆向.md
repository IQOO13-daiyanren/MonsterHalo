# OriginOS 6 / OriginOS 7 vlight 驱动与 HAL 核对（含 OOS5 补充）

> 2026-12-19 · 对应 MonsterHalo v22.7；V26.0 增补：App 新增免 root（Binder）路线，直接调用 `vivo_light_service`，不需要 root、不 ptrace。下文关于 root 执行器、ptrace 拦截和机型协议档位的描述只对应 Root 完整模式。

记录 OOS6 / OOS7 的 vlight HAL、`/dev/vlight` 驱动与 312 / 304 字节命令关系的静态核对结果，以及它对执行器协议选择的直接影响；2026-12-19 追加 OOS5（Android 15）全量包静态核对。核对对象均为官方固件中的二进制。

## 结论

1. OOS6 与 OOS7 的 `vendor_boot` 中都有同名驱动：`lib/modules/leds-aw22xxx.ko`。两者的命令分发逻辑接近，主要区别是编进驱动的 ioctl 结构大小：

   - OOS6：304 字节，`ioctl(0xC1307612)`。
   - OOS7：312 字节，`ioctl(0xC1387612)`。

   两个命令都是 `_IOWR('v', 0x12, ...)` 的不同尺寸版本（方向位为 READ|WRITE）。驱动的结构定义和 HAL 接口版本（V2 / V3）一起变化。

2. OOS6 收到 312 命令（`0xC1387612`）时，命令比较不通过，走到 `aw2027_do_ioctl err cmd` 日志分支，返回 `-1`（EPERM）。这条路径**不拷贝用户缓冲区、不做 I²C 读写**。

3. “完全零副作用”的说法不准确：在节点正常打开、ctx 非空的路径上，驱动会在命令分发前调用一次 `cancel_work_sync`，取消本驱动已排队的 work；`file->private_data` 为空时会提前返回，走不到这次取消。这是内核调度状态上的副作用，但不会写 LED 寄存器，不会留下锁，也不会让后续合法的 304 命令失败。@抉择 的 OOS6 真机测试已经证实，312 失败后 304 正常生效。

4. `aw2027_do_ioctl` 和 `aw22xxx_do_ioctl` 都是模块内部的日志/函数名字符串，两代模块里都能看到；两代使用同名驱动，不存在两套完全独立的驱动。

5. v22.0 的执行器改为先读取 `ro.build.version.sdk`：SDK 36（Android 16）先发 304，SDK 37（Android 17）先发 312；v22.7 起 SDK 35（Android 15）也先发 304。判断失败仍回退另一个协议。OOS5/OOS6 启动时不必再故意发一次注定失败的 312。

6. 312/304 结构的第 0 个字段是底层 `LED_CUSTOM_RUN_TYPE`；HAL 的 `WorkMode` 编号是另一套，两者编号不同。v22.3 按 BTF 核对：两代底层类型 0–6 对应常亮、呼吸、呼吸循环、跑马、跑马循环、流光、流光循环；OOS6 的 WorkMode 只到 8，OOS7 到 10。当前 312 处理路径只处理 0–6，Type 7–10 在 App 里置灰。

7. OOS5（Android 15，`PD2408_A_15.0.26.6.W10.V000L1`）全量包静态核对：`leds-aw22xxx.ko`（134,152 字节，SHA-256 `8c5eef4d683c4540746caef4dcc3dff9fbcc80fa26f4e899d29183c4bdf59323`）在 `aw22xxx_ioctl_handler` 里只比较 `0xC1307612`（304 字节），与 OOS6 同分支，驱动 vermagic 为 `6.6.57-android15`；`vlight-service`（69,656 字节，SHA-256 `f6c6424a000c429d65a52accb5ad6e424c7124cf223fe2fbff726f19d26d28d2`）同样使用 304 字节 `0xC1307612`，STOP 为 `0x760F`；AIDL V2 库、init rc、VINTF manifest 与 OOS6 逐字节一致。service 启动路径调用 `ABinderProcess_setThreadPoolMaxThreadCount(0)`，仍待 OOS5 实机 `threads` 记录确认。尚未在 Android 15 真机上实测。

## 数据来源

| 项目 | OOS6 | OOS7 |
|---|---|---|
| 系统 | Android 16 / OriginOS 6，SDK 36 | Android 17 / OriginOS 7，SDK 37 |
| 版本 | 全量包 `PD2408_A_16.1.19.14.W10.V000L1` | 实机 `PD2408D_A_17.2.13.3.W10` |
| 样本 | 官方全量 OTA，`package-type=full` | 当前运行设备（KernelSU 临时 root） |
| 真机内核 | 6.6.89（@抉择 的 `16.1.15.3`） | 6.6.127（`17.2.13.3`） |

- OOS6 全量包从 vivo 官方 OTA 接口取得，SHA-256 校验为 `5516e46c958238a4450cfb2000434b28f9853eecdfc76692ff59e4e63dc5eb38`。它对应的 Android 版本是 16，post-sdk 36，`pre-device=PD2408`。
- **@抉择** 实测的 OOS6 真机为 `PD2408D_A_16.1.15.3.W10`（内核 6.6.89）。本次拆解的是更新的 16.1.19.14 全量包；16.1.15.3 的驱动二进制没有单独拿到，“命令校验与错误路径”的逐指令证据来自 16.1.19.14。两份系统同属 Android 16 / 304 字节分支，@抉择 的 dmesg 也显示同一个 `aw2027_do_ioctl err cmd` 错误路径。16.1.19.14 的静态模块 vermagic 是 6.6.127，与真机内核 6.6.89 不同；静态样本的内核版本不能当作真机内核版本。
- OOS7 的完整 OTA 接口对 17.2.13.3 和 17.2.10.6 都返回“无更新”，没有拿到 OOS7 全量包。改为从实机只读导出当前 slot 的 `vendor_boot_a`（块设备 `/dev/block/sde23`）到 `/sdcard` 的普通文件，再从里面解包。**没有向该块设备写入，也没有刷机。**
- OOS6 的 `vendor` / `vendor_boot` 由 `payload.bin` 提取；`vendor` 为 EROFS 镜像，使用只读提取方式还原。
- OOS5 全量包 `PD2408_A_15.0.26.6.W10.V000L1` 从 vivo 官方 OTA 接口取得（请求 `isFull=1`），大小 9,080,647,711 字节，SHA-256 `9bc4eb533e57ef6683f71d5f077f6337bc72b70da1fee9f4ccd08282c3818822`；zip 内 `META-INF/com/android/metadata` 显示 `package-type=full`、`post-sdk-level=35`。
- 以上核对均在 Ubuntu/proot 容器内完成，与手机当前 `/vendor` 无关。

## 路径与二进制

### HAL 层

| 项 | OOS6（Android 16） | OOS7（Android 17） |
|---|---|---|
| 服务二进制 | `/vendor/bin/hw/vendor.vivo.hardware.vlight-service` | 同路径 |
| 服务大小 | 69,656 字节 | 69,840 字节 |
| 服务 SHA-256 | `e01d3930acbf1385c8adac12296ac9632f92cd46a426f29ce105766137f51564` | `d8f0683bc6cadc995264b04a5c9071b6580dcae04581c386ab95fbd33ae28835` |
| AIDL 接口库 | `vendor.vivo.hardware.vlight-V2-ndk.so` | `vendor.vivo.hardware.vlight-V3-ndk.so` |
| 接口库大小 | 85,320 字节 | 85,360 字节 |
| 接口库 SHA-256 | `870c8763c1371f3746c901080da7f7572a0ac72bc53c4649f62f3e93dd8fafc3` | `cf6a426154fe990ed7adff134cd09cc6159c1b624e774c046aa6aeb01ae1582f` |
| init | `/vendor/etc/init/vendor.vivo.hardware.vlight.rc` | 同路径 |
| VINTF manifest | `/vendor/etc/vintf/manifest/vendor.vivo.hardware.vlight.xml` | 同路径 |

OOS6 包内 manifest 的版本是 2，OOS7 实机是 3。OOS7 实机的 VINTF 内容：

```xml
<hal format="aidl">
    <name>vendor.vivo.hardware.vlight</name>
    <version>3</version>
    <fqname>IVlight/default</fqname>
</hal>
```

OOS7 的服务名为 `vendor.vlight-default`，接口为 `vendor.vivo.hardware.vlight.IVlight/default`，运行用户是 `system`。检查时 pid 为 1837，**只有 1 个线程**，seccomp 为 0。v22.1 的执行器要求目标必须是单线程，并在 attach 前用 `/proc/<pid>/task` 核对线程数；如果系统更新后该服务变成多线程，执行器会拒绝接管并在状态里报告，不会只跟踪主线程。

OOS6 `16.1.19.14.W10` 的 `vendor.vivo.hardware.vlight-service` 没有实机运行数据，但静态反汇编显示其启动主流程依次是：`ABinderProcess_setThreadPoolMaxThreadCount(0)` → `AServiceManager_addService` → `ABinderProcess_joinThreadPool`。OOS7 服务的启动顺序相同。按 libbinder 的语义，线程池上限为 0 时不会另外创建 Binder 工作线程，该 OOS6 版本的预期线程数也是 1，但仍需 OOS6 实机的 `threads` 字段确认。OOS6 服务的静态调用点显示 SET 使用 `ioctl(fd, 0xC1307612, ...)`，vlight 的 STOP 使用 `ioctl(fd, 0x760F, ...)`；`0x4020760F` 是同一个服务发往 `/dev/blight` 的命令，不属于 vlight。OOS6 服务链接 `vendor.vivo.hardware.vlight-V2-ndk.so`，OOS7 链接 V3；执行器是按 syscall 拦截，不依赖 AIDL 接口版本。

OOS7 的服务/接口库字符串里能看到这些 AIDL 方法名：

`hasLight`、`setLightEffect`、`setLightEffectAndTime`、`setLightEffectAndCycle`、`setBrightness`、`stopLight`、`getlight`、`getEffectPeriod`、`setMutiLightEffect`、`setColorLightEffectAndTime`、`setColorLightEffectAndCycle`、`setColorsLightEffect`、`stopLightByPartition`。

其中服务本体内能确认 11 个方法，`getlight` 和 `stopLightByPartition` 只在接口库中出现；上面为了完整列出而合并展示，不能据此说服务本体实现了 13 个方法。

服务里还有 `ioctl failed, request: 0x%lx, errno: %d` 这样的日志格式，说明 HAL 会把实际请求号写进日志。OOS7 使用的设备节点字符串包括 `/dev/vlight`、`/dev/blight`、`/dev/vlight0`、`/dev/vlight1`；实机上当时只存在 `/dev/vlight`。OOS6 的 init rc 设置 `/dev/vlight`、`/dev/blight` 为 0664；OOS7 的 init rc 还包含 `/dev/vlight0`（0666）、`/dev/vlight1`（0664），并把 `/dev/vlight` 设为 0666。另有一份 `init.bkkj.rc` 也会把 `/dev/vlight` 设为 0664；这些 rc 的加载先后和最终覆盖顺序尚未确认。OOS7 实机上 `/dev/vlight` 最终是 `system:system 0666`。

> 当时本工具使用 root 执行器：`/dev/vlight` 是 0666，但不代表可以去掉 root——拦截官方 HAL 的 STOP 必须 `PTRACE_ATTACH` 到 `vlight-service`，这一步需要 root。V26.0 新增的免 root（Binder）路线不拦截官方 STOP、不 ptrace，只以普通 App 身份调用 `vivo_light_service`，因此不需要 root；这是另一条路线。

### 内核驱动

两代 `vendor_boot` 里都是：

```
lib/modules/leds-aw22xxx.ko
```

| 项 | OOS6 | OOS7 |
|---|---|---|
| 模块大小 | 134,080 字节 | 134,176 字节 |
| SHA-256 | `80adc2828a0c3bdc998cd14a8702a820f02ab35316ecdf5d5e03450e1fe5abdf` | `bc289d3feec9ffd26a848f9d8efd561e44079f2e07119183f2ea9a70933df0dc` |
| `aw22xxx_ioctl_handler` | 11,544 字节 | 11,588 字节 |
| `aw22xxx_ioctl` | 28 字节 | 28 字节 |

（OOS6 的运行信息来自 @抉择，本次没有在 OOS6 实机上运行 `lsmod`，不对其 sysfs 做额外断言。OOS7 实机 `lsmod` 显示模块名为 `leds_aw22xxx`，LED class 为 `/sys/class/leds/aw22xxx_led`。）

模块是 AArch64 可重定位 ELF，`.symtab` 保留，能直接看到 `aw22xxx_ioctl`、`aw22xxx_ioctl_handler`、`aw22xxx_i2c_probe` 等本地符号。驱动通过 `/dev/vlight` 暴露字符设备；`aw22xxx_ioctl` 是薄包装，主体在 `aw22xxx_ioctl_handler`。

## 底层灯效类型与结构体差异（v22.3 补充）

- OOS6 和 OOS7 的驱动 `.BTF` 都保留了类型信息。312/304 结构的类型是 `led_custom_config`：OOS6 为 304 字节，OOS7 为 312 字节；OOS7 在 +0x128 增加了 `Imax`，`cycleTime` 从 +0x128 移到 +0x130。两代 `led_list` 都是 10 项，每项 `led_single` 28 字节（`ledNo`、`argb`、四个时间段、`relative`）。
- 两代 HAL 的 `setCustomLightEffect` 都把 WorkMode 映射到底层类型：1→1、2→0、4→2、5→3、6→4、7→5、8→6；OOS7 另外 9→7、10→8；0（FLASH）和 3（FLASH_CYCLE）在这个多灯自定义路径里不做映射。OOS7 的 `LED_CUSTOM_RUN_TYPE` 还有 7（LASER）、8（LASER_CYCLE）、9（LED_TYPE_ALL）；OOS6 只有 0–6 和 7（LED_TYPE_ALL）。
- `aw22xxx_ioctl_handler` 的静态分发只看到底层 0–6 的专用处理；7 以上不进入这些分支。App 只提供 0–6，7–10 置灰。
- 逐灯参数的使用范围：底层 0（常亮）读取四颗灯的颜色但不使用四段时间；1/2（呼吸类）只读取第一颗灯的颜色和四段时间；3–6（跑马/流光及循环）按项处理四颗灯的颜色、四段时间和 `relative`。BTF 里 `led_single` 偏移 0x18 的官方名字是 `relative`，旧 App 界面把它叫 `u18`。
- OOS6 和 OOS7 的 vlight 服务都用 `ioctl(0x760F)` 停止；`0x4020760F` 是同一个服务发给 `/dev/blight` 的停止命令，驱动 `/dev/vlight` 不接收它。执行器按 fd 对应的 `rdev` 只拦 vlight；之前记录的“OOS6 vlight 会发 0x4020760F”来自看错设备路径。
- OOS6 的 WorkMode 枚举到 8（无 LASER）；OOS7 的 WorkMode 枚举到 10（有 LASER / LASER_CYCLE），但当前 App 走的是 312 自定义灯效路径，9/10 无法使用。

## 关键反汇编证据

以下地址是模块 `.text` 内的偏移（16 进制）。

### 1. OOS6 只比较 304 字节的 SET 命令

OOS6 的 `aw22xxx_ioctl_handler` 在偏移 `0x2f4c` 附近：

```asm
2f4c: mov  w8, #0x7612
2f50: movk w8, #0xc130, lsl #16   ; 0xC1307612
2f54: cmp  w22, w8                ; w22 = 当前 ioctl cmd
2f58: b.ne 0x3e58                 ; 不是 304 SET，跳到错误路径
```

OOS7 同位置的模块是：

```asm
2f54: mov  w8, #0x7612
2f58: movk w8, #0xc138, lsl #16   ; 0xC1387612
2f5c: cmp  w22, w8
2f60: b.ne 0x3e4c
```

OOS6 收到 312 的 `0xC1387612` 不会进入 SET 分支，会走到错误路径。同一函数里还有其它命令（例如 STOP 的 `0x760F` 变体、其它场景命令），它们也是逐个比较命令号，不匹配时统一走错误路径。

OOS6 的两处 `#0x138` 实际都是 `#0x1388`（例如 5000ms 延时），与 312 无关；模块中也没有第二个接收 312 SET 的路径。

### 2. 错误路径返回 EPERM

OOS6 在 `0x3e58`：

```asm
3e58: adrp x0, ... .rodata+0x1163   ; "aw2027_do_ioctl err cmd" 日志格式
...
3e70: mov  w2, #0x9a7               ; 行号
3e74: mov  w4, w22                  ; 打印当前 cmd
3e78: bl   _printk
3e7c: mov  x0, #-1                  ; -EPERM
3e80: b    0x3f88                   ; 函数收尾
```

这与 @抉择 提供的 OOS6 内核日志 `aw2027_do_ioctl err cmd`、返回 EPERM 一致。模块的 `.rodata` 中同时存在 `aw22xxx_do_ioctl` 和 `aw2027_do_ioctl` 两个字符串；它们是模块内部的日志/函数名，两代使用同名驱动。

### 3. 命令校验前的执行路径

OOS6 handler 入口到命令比较之间（`0x2e0c`–`0x2f58`）只有：

- 清零一段 **304 字节的栈缓冲区**（`mov w2,#0x130` + `memset`）；
- 若干 `_printk`（初始化/调试/失败信息）；
- 在 `0x2ee8` 对 `ctx+0x3c8` 调一次 **`cancel_work_sync`**。这条路径要求 `ctx` 非空；更早的 `0x2eb4` 在 `file->private_data` 为空时直接返回，因此 `cancel_work_sync` 是有条件执行的；
- 一系列命令号比较。

没有 `_copy_from_user`、没有 `aw22xxx_i2c_read/write`、没有拿锁/解锁。函数里确实有 `copy_from_user` 和 `mutex_lock` 的引用，但它们都在后面的合法命令分支或其它辅助函数里，不是 312 错误分支之前执行的。

### 4. 312 失败对后续 304 的影响

- 312 命令在命令校验处被拒绝，不会读用户提供的 312 字节缓冲区，也不会触碰 LED 硬件。
- 唯一的前置副作用是 `cancel_work_sync`：如果驱动里有排队的 work，它会被取消。这是调度状态上的变化，不涉及寄存器或硬件状态，也不会留下阻止下一次调用的锁。
- 下一次 304 命令仍会进入同一个 handler，重新执行入口逻辑并走 304 SET 分支。@抉择 的真机结果已经证明 304 成功、后续控制正常。
- “312 失败会导致后续 304 失败”没有代码依据；准确结论是“312 失败会取消一次排队 work，但不写硬件、不阻断 304”。

v22.0 起保留回退逻辑，并加了按 SDK 的优先选择，这覆盖 304 / 312 两个已知结构尺寸。若未来出现第三种结构尺寸，两个已知命令都会失败，不在当前回退逻辑的覆盖范围内。

## 对 MonsterHalo 的影响（v22.0 起，v22.7 补充 Android 15）

- 执行器启动时读取 `ro.build.version.sdk`：SDK 35/36 先试 304，SDK 37 先试 312，其它未知版本保持原来的 312 优先；失败时仍会回退另一种并缓存。
- App 系统检查改为按 `Build.VERSION.SDK_INT` 放行 Android 16 / 17；其它版本才显示“未验证”提示。
- App 页脚、技术说明、源码注释同步为两代支持；“面具”提示改为通用 root 管理器提示。
- v22.1 起执行器在接管前校验目标的 exe、argv0、UID 1000 和线程数；线程数不是 1 时拒绝接管，状态新增 `intercept_ok` 表示拦截链路健康。
- 原有 8 个预设、Type 0–6 自定义模块、时序编辑、多段、保存和长按管理功能保持不变；Type 7–10 当前调不了，在 App 中置灰。

## 已知边界

- 本次没有 OOS6 真机的运行环境，v22.0 的“SDK 36 先 304”路径是静态证据和 @抉择 原实测的组合；执行器原有的回退逻辑仍在。
- OOS6 证据来自 16.1.19.14，@抉择 实测的是 16.1.15.3；两者同为 Android 16 / 304 分支，日志路径一致，但未做 16.1.15.3 的逐字节驱动比对。
- OOS7 只核对了当前 `PD2408D_A_17.2.13.3.W10` / 内核 6.6.127；其它批次或未来版本未验证。
- Android 15 仍未真机实测；v22.7 起已按 OOS5 全量包静态核对加入 304 路径支持，尚未真机验证。

## 复核方法（静态、只读）

1. 用官方 OTA 接口下载完整包（非增量包），校验 SHA-256。
2. 从 zip 取出 `payload.bin`，用 payload dumper 提取 `vendor`、`vendor_boot`、`vendor_dlkm` 等镜像。
3. 用 AOSP 的 `unpack_bootimg.py` 拆 `vendor_boot`；vendor ramdisk 用 `lz4` 解压，再按 cpio 提取 `lib/modules/leds-aw22xxx.ko`。
4. `vendor.img` 是 EROFS，用只读工具提取 HAL 服务、`-V2/-V3-ndk.so`、init 和 VINTF 文件。
5. `readelf -sW`、`strings`、`objdump -dr` 分析模块符号和命令分发，不需要启动 VM，也不需要刷入设备。
