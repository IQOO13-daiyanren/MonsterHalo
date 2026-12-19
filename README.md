玩机小白，有漏洞勿喷 😢

# Monster Halo

iQOO 13（V2408A）后盖 Monster Halo 光环控制工具，并含 iQOO 15（V2505A）理论适配。Android 应用负责界面、参数和状态显示；root 执行器负责灯光下发和 HAL 停止拦截。

> **iQOO 15 重要声明：本版对 iQOO 15 的支持未在任何一台 iQOO 15 真机上进行过测试，仅通过海外版 OOS6 全量包（`PD2505F_A_16.0.22.3.W20`）静态反推。机型识别、312 字节命令、四灯映射、单线程服务、亮度和官方命令拦截都可能在真机上与推断不同，不能把 iQOO 15 当成已验证支持。**

当前版本：**v22.9（versionCode 237）**，执行器 `halo_hook_pub` 22.9。v21.17 起应用包名改为 `com.monsterhalo.pub`，旧版不能直接覆盖升级，需要安装新包；旧版里的模块和配置不会自动带过去。


## v22.9 状态

- 低调的版本与协议显示：在「高级参数」里用小字显示 App 版本、内置/运行中执行器版本和协议；运行版本缺失或与内置版本不一致时，状态胶囊里以更小更淡的第二行显示「执行器可更新」，不弹窗。
- 本地体检包导出：在「高级参数」底部点「生成本地体检包」预览，可复制/保存/分享；只在本地生成、手动分享，不自动上传。
- 工程：GitHub Actions 跑 C 与纯 Java 回归测试，并校验执行器哈希、版本文件与 `SHA256SUMS`；Issue 表单、[CONTRIBUTING.md](CONTRIBUTING.md) 与纯 Java 解析测试均已加入。
- 文档：README 精简；旧版本记录完整移入 [CHANGELOG.md](CHANGELOG.md)；详细使用、构建、兼容、已知问题与 FAQ 移入 [docs/README.md](docs/README.md)。
- **明确不做**：App 启动固件矩阵（启动时不扫描固件版本、不弹固件提示）。
- 未验证项不变：iQOO 15 未真机测试、Android 15 / OOS5 仅静态核对；详见 [docs/KNOWN-ISSUES.md](docs/KNOWN-ISSUES.md)。

## 支持矩阵

| 机型 / 系统 | 状态 |
|---|---|
| iQOO 13（V2408A）· OriginOS 7 / Android 17 · `PD2408D_A_17.2.13.3.W10` | **已真机验证**（主测试环境，312 字节） |
| iQOO 13 · OriginOS 6 / Android 16 · `PD2408D_A_16.1.15.3.W10` | **已真机验证**（抖音 @抉择，304 字节） |
| iQOO 13 · OriginOS 5 / Android 15 · `PD2408_A_15.0.26.6.W10.V000L1` | **仅全量包静态核对，未真机实测**（304 字节） |
| iQOO 15（V2505A）· 海外 OOS6 `PD2505F_A_16.0.22.3.W20` | **仅全量包静态反推，未真机测试**；不能视为已验证支持（固定 312 字节） |
| 其它机型、系统版本、修改过的系统 | 未验证；App 会拒绝未知机型 |

协议差异、验证环境与线程要求见 [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md)。

## 下载与三步使用

**下载**：从本仓库根目录获取 `HaloControlPub.apk`（v22.9，versionCode 237）与 `SHA256SUMS`；JDK/SDK 版本要求、签名指纹等见 [docs/BUILD.md](docs/BUILD.md)。

1. **先放到 `/data/local/tmp` 再安装**（从 `/sdcard` 直接 `pm install` 可能因 system_server 对 FUSE 无权限失败）：

   ```bash
   cp /sdcard/Download/HaloControlPub.apk /data/local/tmp/h.apk
   pm install -r -t /data/local/tmp/h.apk
   ```

   用电脑时先 `adb push HaloControlPub.apk /data/local/tmp/h.apk`，再执行 `adb shell pm install -r -t /data/local/tmp/h.apk`。
2. **打开 App，点击「一键启动」**，在 root 管理器中授权。
3. **选择效果、颜色和亮度**。点效果区下面的“+”选 Type 0–6 灯效，改名称或每颗灯快慢后点「保存」；「多段编排」最多 8 段；长按效果区模块可移动或删除。

升级 App 后点一次「重装 / 重启执行器」。重启手机后临时 root 失效，需要重新授权并再点「一键启动」。完整操作、状态含义与 `filter` 说明见 [docs/USAGE.md](docs/USAGE.md)。

## 风险与注意

- 只有 iQOO 13 做过真机验证；iQOO 15 仅静态反推、Android 15 / OOS5 仅静态核对，详见 [docs/KNOWN-ISSUES.md](docs/KNOWN-ISSUES.md)。
- 需要 root；当前验证环境是 KernelSU 临时内核 root，重启后失效。
- 本工具会 ptrace `vlight-service` 并写 `/dev/vlight`，请只在了解风险、且属于你自己的设备上使用。
- App 预览（`HaloPreview`）是界面示意，不读取硬件状态；Type 7–10 当前不可用。
- 升级 App 后旧执行器不会自动替换，需重装/重启执行器；v22.9 会在状态胶囊里出现低调的第二行「执行器可更新」。
- 四灯相邻区域存在视觉混色现象，原因未最终证明，标为待验证，详见 [docs/KNOWN-ISSUES.md](docs/KNOWN-ISSUES.md)。

## 隐私与权限

- App **只申请 `VIBRATE`，没有 `INTERNET`**；执行器不联网、不上传数据。状态文件写在 App 自己的外部私有目录，不需要存储权限。
- 体检包（v22.9）：在「高级参数」底部点「生成本地体检包」，预览后手动**复制/保存/分享**；只在本地生成，不自动上传，不新增权限，不含账号、序列号、IMEI 等个人标识；包含设备型号、系统/内核、App 与执行器版本、协议、状态 JSON、`filter` 和日志尾部；报告开头写明「仅本机生成，分享前自行检查」。分享前请再自行检查一遍。
- 不要在 Issue、PR 或文档里公开密钥、签名材料、账号、序列号、IMEI 或未脱敏的日志与截图。

## 执行器访问范围

访问项：

- `SharedPreferences`（`/data/user/0/com.monsterhalo.pub/shared_prefs/halo.xml`）
- `ro.product.model`、`ro.build.display.id`（`getprop`）
- `/dev/vlight`：`V2505A` 固定 `ioctl(0xC1387612, 312 字节)`；`V2408A` 按 Android SDK 优先 312/304，失败回退；`ioctl(0x760F)` 停止
- `vlight-service`：ptrace attach，按需修改 ioctl 参数（光环开启时修改 STOP；`filter=block` 且光环开启时也修改官方状态命令，查询周期放行；关闭光环后完全放行）
- `/sys/class/leds/aw22xxx_led/effect`：读取状态，值为 `0x00` 时写入 `1`
- `/data/adb/monster_halo_pub/filter`：只读；状态文件；单实例锁 `/data/adb/monster_halo.lock`

不访问：`/dev/block/*`、任何分区或 `/system`、`/sys/class/leds/aw22xxx_led/reg`、寄存器 `0x05` / `0x0E`、系统设置；不终止、不重启 `vlight-service`。逐项细节见 [docs/USAGE.md](docs/USAGE.md)。

## 文档入口

| 文档 | 内容 |
|---|---|
| [docs/USAGE.md](docs/USAGE.md) | 完整使用指南：安装、效果与模块、多段、状态与日志、高级参数、体检包、filter、停止与卸载、访问范围 |
| [docs/FAQ.md](docs/FAQ.md) | 常见问题：安装位置、升级后旧执行器、停止/归还系统控制、官方氛围灯、重启后 root 失效、混色、体检包与隐私 |
| [docs/KNOWN-ISSUES.md](docs/KNOWN-ISSUES.md) | 已知问题与未验证项（iQOO 15、OOS5、Type 7–10、预览示意、执行器重装、四灯视觉混色待验证） |
| [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md) | 支持矩阵、验证环境、312/304 协议、线程要求、适用范围 |
| [docs/BUILD.md](docs/BUILD.md) | 构建环境、签名、APK/执行器构建、回归测试、CI、仓库结构、发布检查 |
| [docs/README.md](docs/README.md) | 文档索引与维护约定 |
| [CHANGELOG.md](CHANGELOG.md) | 版本记录（v22.9 至 v21.2） |
| [CONTRIBUTING.md](CONTRIBUTING.md) | 贡献指南：Issue/PR 流程、隐私红线、本地测试 |
| [LICENSE](LICENSE) | MIT 许可证 |

技术资料：[APK 技术原理解析](docs/MonsterHalo-APK-技术原理解析.md)、[OOS6/OOS7 驱动逆向](docs/OriginOS6-OOS7-vlight驱动逆向.md)、[iQOO 15 全量包取证](docs/iQOO15-vlight-全量包取证与接口笔记.md)。

## 贡献入口

- 欢迎 Issue 和 PR。动手前请先读 [CONTRIBUTING.md](CONTRIBUTING.md)（含隐私红线、测试命令与提交约定）和 [docs/README.md](docs/README.md)。
- Issue 表单在 `.github/ISSUE_TEMPLATE/`：Bug 报告请填机型、系统构建号、Android/SDK、App 与运行中执行器版本、协议、`filter`、是否 root、复现步骤、期望/实际；可粘贴「高级参数」导出的体检包文本，**不要上传文件或未脱敏内容**。
- 本地测试：`./tests/run-tests.sh`（C 测试与纯 Java 解析测试；CI 还会校验执行器哈希、版本文件与 `SHA256SUMS`）。构建见 [docs/BUILD.md](docs/BUILD.md)。
- 文档维护：版本变更写 [CHANGELOG.md](CHANGELOG.md)，新文档登记到 [docs/README.md](docs/README.md)，已知问题写 [docs/KNOWN-ISSUES.md](docs/KNOWN-ISSUES.md)。

## 致谢

- **抖音 @抉择**：提供并授权合入 OriginOS 6 / Android 16 / 内核 6.6.89 的 304 字节协议适配与真机验证。

## 许可证

MIT License，见 [LICENSE](LICENSE)。允许使用、修改和再分发；需要保留版权声明和许可声明。
