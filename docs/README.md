# 文档索引

Monster Halo 当前版本 v22.9（versionCode 237）。本目录是文档入口；根目录 [README](../README.md) 只保留项目简介、当前状态、支持矩阵、安装使用入口、风险、隐私和贡献入口。

## 面向使用者

| 文档 | 内容 |
|---|---|
| [README](../README.md) | 项目简介、v22.9 状态、支持矩阵、三步使用、风险、隐私与权限、访问范围摘要、贡献入口 |
| [USAGE.md](USAGE.md) | 完整使用指南：安装、第一次启动、效果与模块、多段编排、预览、状态与日志、高级参数、体检包、filter、停止与卸载、执行器访问范围 |
| [FAQ.md](FAQ.md) | 常见问题：安装位置、升级后旧执行器、停止执行器、官方氛围灯、重启后 root 失效、混色、体检包与隐私、状态含义等 |
| [KNOWN-ISSUES.md](KNOWN-ISSUES.md) | 已知问题与未验证项：iQOO 15 未真机测试、Android 15 / OOS5 仅静态核对、Type 7–10 不可用、预览为示意、执行器需重装、四灯视觉混色（待验证）等 |
| [COMPATIBILITY.md](COMPATIBILITY.md) | 支持矩阵、真机验证环境、312/304 协议差异、服务与线程要求、WorkMode 差异、适用范围 |
| [CHANGELOG.md](../CHANGELOG.md) | 版本记录：v22.9 至 v21.2 |

## 面向开发者与贡献者

| 文档 | 内容 |
|---|---|
| [BUILD.md](BUILD.md) | 构建环境、签名、APK 与执行器构建、回归测试、CI、仓库结构、发布检查 |
| [CONTRIBUTING.md](../CONTRIBUTING.md) | 如何提 Issue / PR、隐私红线、本地测试命令、文档与测试约定 |
| `.github/ISSUE_TEMPLATE/` | GitHub Issue 表单（Bug 报告 / 功能建议）与链接配置 |
| `.github/workflows/ci.yml` | GitHub Actions：运行 `tests/run-tests.sh`，校验执行器哈希清单与版本文件 |

## 技术资料

| 文档 | 说明 |
|---|---|
| [MonsterHalo-APK-技术原理解析.md](MonsterHalo-APK-技术原理解析.md) | APK、执行器、312/304 结构、ioctl、ptrace、prefs 与状态回写的原理说明。该文更新于 v22.7 时期（对应 versionName 22.7 / versionCode 232、执行器 22.5）；v22.9 新增的版本/协议显示、体检包、状态字段与解析拆分以 [USAGE.md](USAGE.md) 和 [BUILD.md](BUILD.md) 为准。 |
| [OriginOS6-OOS7-vlight驱动逆向.md](OriginOS6-OOS7-vlight驱动逆向.md) | OOS6 / OOS7 的 vlight HAL 与 `leds-aw22xxx.ko` 静态逆向记录（含 OOS5 补充）。 |
| [iQOO15-vlight-全量包取证与接口笔记.md](iQOO15-vlight-全量包取证与接口笔记.md) | iQOO 15 海外 OOS6 全量包与国行增量包的静态取证笔记；不是真机验证报告。 |

## 文档状态与维护约定

- 当前版本：v22.9（versionCode 237），执行器 `halo_hook_pub` 22.9。本版新增 GitHub Actions、Issue 表单、`CONTRIBUTING.md`、体检包导出、低调的版本/协议显示、纯 Java 解析测试与文档拆分；完整变更见 [CHANGELOG.md](../CHANGELOG.md)。
- 版本变更记录统一写在 [CHANGELOG.md](../CHANGELOG.md)；README 只保留当前状态，不堆历史。
- 已知问题和「待验证」内容写在 [KNOWN-ISSUES.md](KNOWN-ISSUES.md)，只记录现象与现有证据，不预设结论，不承诺修复。
- 文档里的相对链接应指向仓库中实际存在的文件；新增文档请同时更新本索引。
- 不要在文档、Issue 或 PR 中写入账号、序列号、IMEI、密钥、签名材料或未脱敏的用户日志。

---

返回：[根目录 README](../README.md) · [版本记录](../CHANGELOG.md) · [贡献指南](../CONTRIBUTING.md)
