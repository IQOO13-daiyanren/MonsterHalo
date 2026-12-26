玩机小白，有漏洞勿喷 😭

# Monster Halo

iQOO 13（V2408A）后盖 Monster Halo 光环控制工具。App 写参数；root 执行器读 SharedPreferences，通过 `/dev/vlight` 控制四颗 RGB，并 ptrace `vlight-service` 拦截官方 STOP。

当前版本：v25.1（versionCode 262），执行器 25.1。包名 `com.monsterhalo.pub`；v21.17 起更换包名和签名，旧版不能覆盖安装，旧配置也不会迁移。

v25.1 修正执行器的 RGB 通道上限：不再把颜色压到 200，按 ARGB 原值下发到 255。历史“255 会触发 `pwm_x over 0xff` 并导致变暗”的结论已复查：当时画面极暗是时间参数误用 Q8（被当成 128 秒渐变），不是通道溢出；官方充电包本身也是满通道 255。升级后点一次「重装 / 重启执行器」。

v25.0 新增「充电灯效」：卡片右上角直接开关，首次升级自动填入官方五档 0–20/21–49/50–79/80–99/100% 充满；列表用中文颜色名（多色显示「多色」），点整行在同一页改电量区间和灯效，可删除或拆分现有档位添加新档。灯效执行器 25.0 读取电池节点，插电接管、跨档切换、拔电恢复普通灯效；100% 充满只播一次；不依赖主「光环」开关，只拦官方充电灯效，通知等其它官方灯效仍按「模式选择」处理。重叠档位在保存、加载、执行器解析三层拦截。v24.10 的逐灯关闭与硬件漏光说明、v24.9 的官方场景回收和模式选择、v24.7 的开场动画等保留。升级后点一次「重装 / 重启执行器」。充电状态机与默认五档已在 iQOO 13 上实测；最终颜色文字与重叠兜底经本地回归和签名构建验证；下表为历次兼容记录。

## 支持情况

| 机型 | 系统 / 构建号 | 结果 |
|---|---|---|
| iQOO 13（V2408A） | OriginOS 7 / Android 17 / `PD2408D_A_17.2.13.3.W10` | 已真机验证，312 字节 |
| iQOO 13（V2408A） | OriginOS 6 / Android 16 / `PD2408D_A_16.1.15.3.W10` | @抉择 真机验证，304 字节 |
| iQOO 13（V2408A） | OriginOS 5 / Android 15 / `PD2408_A_15.0.26.6.W10.V000L1` | 仅静态核对，304 字节 |
| iQOO 15（V2505A） | 海外 OOS6 / `PD2505F_A_16.0.22.3.W20` | 仅静态分析，固定 312 字节，未真机 |
| 其它机型、系统版本、修改过的系统 | — | 未验证 |

## 安装

`HaloControlPub.apk` 与 `SHA256SUMS` 在仓库根目录。

1. 先把 APK 放到 `/data/local/tmp` 再安装。从 `/sdcard` 直接安装可能因 system_server 读不了 FUSE 路径而失败。

   ```bash
   cp /sdcard/Download/HaloControlPub.apk /data/local/tmp/h.apk
   pm install -r -t /data/local/tmp/h.apk
   ```

   用电脑时先 `adb push HaloControlPub.apk /data/local/tmp/h.apk`，再执行 `adb shell pm install -r -t /data/local/tmp/h.apk`。

2. 打开 App，点击「一键启动」，在 root 管理器中授权。
3. 在 App 里设置效果、颜色和亮度。效果区下方的“+”可选 Type 0–6；多段最多 8 段；长按模块后直接拖动排序，拖到底部带垃圾桶图标的删除区、松手后可确认删除。

升级前先关闭光环并等灯灭（若开启充电灯效，同时拔掉充电器）；升级 APK 后点一次「重装 / 重启执行器」。临时 root 重启后失效。

## 深浅色

界面颜色跟随系统深浅色：系统深色时保持原有深色外观，系统浅色时使用新增的浅色配色；后盖预览里的机身也随主题换色（深色为原来的黑色机身，浅色为白色机身）。系统切换深浅色时就在当前 Activity 内重建主界面并应用新配色，无需重启；已保存的设置、已打开的弹窗、未保存编辑与主界面滚动位置保留（弹窗自身配色要关闭重开后才完全同步）。浅色配色与就地重建已随版本在 iQOO 13 上使用。

## 说明

- 需要 root。当前验证环境是 KernelSU 临时内核 root。
- 执行器只保留一个版本。
- Type 7–10 未接入，选择列表中置灰不可用。iQOO 13 的 OOS7 上，官方 HAL 和 `leds-aw22xxx.ko` 没有可用的 FLASH、FLASH_CYCLE、LASER、LASER_CYCLE 路径。见 [docs/KNOWN-ISSUES.md](docs/KNOWN-ISSUES.md)。
- v24.0 起移除独立的「实时动画」功能（主界面入口与页面、执行器逐帧动画引擎、`haloctl` 与 `halo_anim` 控制文件）：逐帧下发会触发 `led_init` 导致频闪，没有可用绕法。普通灯效（常亮、呼吸、心跳、闪烁、流光、跑马等）与后盖预览原有动态效果全部保留，不受影响；旧控制文件不再读取，详见 [CHANGELOG.md](CHANGELOG.md)。
- App 里的光环预览是示意，不读取硬件状态。
- 四灯相邻区域存在硬件导光漏光混色；关闭单灯后该区域仍会被邻灯照亮，软件无法彻底压黑，见 [docs/KNOWN-ISSUES.md](docs/KNOWN-ISSUES.md)。
- 操作细节、状态字段、模式选择、旧 `filter` 兼容和停止/卸载步骤见 [docs/USAGE.md](docs/USAGE.md)。

## 权限

App 只申请 `VIBRATE`，没有 `INTERNET`。状态文件写在 App 的外部私有目录。高级参数里可以生成本地体检包，内容含设备信息、状态、`filter` 和日志；只在本机生成，由用户手动复制、保存或分享，不会自动上传。执行器不联网。

执行器读 SharedPreferences、`/dev/vlight`、`/sys/class/leds/aw22xxx_led/effect`、`/sys/class/power_supply/` 下电池/充电只读节点、`/data/adb/monster_halo_pub/filter`，写状态文件、日志、锁文件和 root-only 的 owned 标记，并对 `vlight-service` 做 ptrace；也读 `ro.product.model`、`ro.build.display.id`、`ro.build.version.sdk`。effect 节点为 `0x00` 时写 `1`。完整访问范围见 [docs/USAGE.md](docs/USAGE.md)。

它不访问 `/dev/block/*`、分区、`/system`、`/sys/class/leds/aw22xxx_led/reg` 和寄存器 `0x05`/`0x0E`，也不终止或重启 `vlight-service`。

## 文档

[使用说明](docs/USAGE.md) · [FAQ](docs/FAQ.md) · [已知问题](docs/KNOWN-ISSUES.md) · [兼容性](docs/COMPATIBILITY.md) · [构建与测试](docs/BUILD.md) · [版本记录](CHANGELOG.md) · [贡献指南](CONTRIBUTING.md) · [文档索引](docs/README.md)

技术资料：[APK 技术原理](docs/MonsterHalo-APK-技术原理解析.md)、[OOS6/OOS7 驱动逆向](docs/OriginOS6-OOS7-vlight驱动逆向.md)、[iQOO 15 全量包取证](docs/iQOO15-vlight-全量包取证与接口笔记.md)。

## 致谢

- 抖音 @抉择：OriginOS 6 / Android 16（304 字节）协议适配与真机验证。

## 许可证

MIT License，见 [LICENSE](LICENSE)。
