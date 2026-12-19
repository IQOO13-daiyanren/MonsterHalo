玩机小白，有漏洞勿喷 😢

# Monster Halo

iQOO 13（V2408A）后盖 Monster Halo 光环控制工具。App 写参数；root 执行器读 SharedPreferences，通过 `/dev/vlight` 控制四颗 RGB，并 ptrace `vlight-service` 拦截官方 STOP。

当前版本：v23.1（versionCode 239），执行器 23.1。包名 `com.monsterhalo.pub`；v21.17 起更换包名和签名，旧版不能覆盖安装，旧配置也不会迁移。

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
3. 在 App 里设置效果、颜色和亮度。效果区下方的“+”可选 Type 0–6；多段最多 8 段；长按模块可移动或删除。

升级 APK 后点一次「重装 / 重启执行器」。临时 root 重启后失效。

## 实时动画

主界面「实时动画」入口。先「一键启动」并点亮光环，再进入页面选择图案：渐变流转、四灯追光、拖尾、逐格点亮、双色呼吸。四灯颜色、速度和亮度可调。

- 执行器以 30fps 左右逐帧下发。App 把参数写到外部私有目录的 `halo_anim`；开始写 `on=1`，停止或返回写 `on=0`，执行器随即恢复原来的灯效。切到后台不主动写停止，熄屏持续没有真机验证。
- 需要执行器 23.1；旧执行器、未启动或光环关闭时，页面会给出提示。
- 脚本可以写同一个控制文件。仓库里的 `tools/haloctl` 和 `tools/halo_anim.sample` 可直接用，格式见 [docs/USAGE.md](docs/USAGE.md)。

## 说明

- 需要 root。当前验证环境是 KernelSU 临时内核 root。
- 执行器只保留一个版本。
- Type 7–10 未接入。iQOO 13 的 OOS7 上，官方 HAL 和 `leds-aw22xxx.ko` 没有可用的 FLASH、FLASH_CYCLE、LASER、LASER_CYCLE 路径；没有添加对应入口。见 [docs/KNOWN-ISSUES.md](docs/KNOWN-ISSUES.md)。
- App 里的光环预览是示意，不读取硬件状态。
- 四灯相邻区域存在视觉混色，原因未确认，见 [docs/KNOWN-ISSUES.md](docs/KNOWN-ISSUES.md)。
- 操作细节、状态字段、`filter` 和停止/卸载步骤见 [docs/USAGE.md](docs/USAGE.md)。

## 权限

App 只申请 `VIBRATE`，没有 `INTERNET`。状态文件和 `halo_anim` 控制文件写在 App 的外部私有目录。高级参数里可以生成本地体检包，内容含设备信息、状态、`filter` 和日志；只在本机生成，由用户手动复制、保存或分享，不会自动上传。执行器不联网。

执行器读 SharedPreferences、`/dev/vlight`、`/sys/class/leds/aw22xxx_led/effect`、`/data/adb/monster_halo_pub/filter`，写状态文件、日志和锁文件，并对 `vlight-service` 做 ptrace；也读 `ro.product.model`、`ro.build.display.id`。effect 节点为 `0x00` 时写 `1`。完整访问范围见 [docs/USAGE.md](docs/USAGE.md)。

它不访问 `/dev/block/*`、分区、`/system`、`/sys/class/leds/aw22xxx_led/reg` 和寄存器 `0x05`/`0x0E`，也不终止或重启 `vlight-service`。

## 文档

[使用说明](docs/USAGE.md) · [FAQ](docs/FAQ.md) · [已知问题](docs/KNOWN-ISSUES.md) · [兼容性](docs/COMPATIBILITY.md) · [构建与测试](docs/BUILD.md) · [版本记录](CHANGELOG.md) · [贡献指南](CONTRIBUTING.md) · [文档索引](docs/README.md)

技术资料：[APK 技术原理](docs/MonsterHalo-APK-技术原理解析.md)、[OOS6/OOS7 驱动逆向](docs/OriginOS6-OOS7-vlight驱动逆向.md)、[iQOO 15 全量包取证](docs/iQOO15-vlight-全量包取证与接口笔记.md)。

## 致谢

- 抖音 @抉择：OriginOS 6 / Android 16（304 字节）协议适配与真机验证。

## 许可证

MIT License，见 [LICENSE](LICENSE)。
