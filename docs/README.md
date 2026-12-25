# 文档索引

当前版本 v25.0（versionCode 261），执行器 `halo_hook_pub` 25.0。

## 使用文档

| 文档 | 内容 |
|---|---|
| [README](../README.md) | 项目简介、当前版本、支持情况、安装、深浅色、说明、权限、文档链接 |
| [USAGE.md](USAGE.md) | 安装、启动、深浅色与界面重建、模块与多段、逐灯关闭、模式选择、充电灯效、状态、高级参数、filter 兼容、体检包、停止与卸载、访问范围 |
| [FAQ.md](FAQ.md) | 安装位置、升级与执行器重装、系统控制、灯效与预览、逐灯关闭与硬件混色、体检包、权限、机型检查 |
| [KNOWN-ISSUES.md](KNOWN-ISSUES.md) | 平台支持范围、已知限制、硬件导光混色说明 |
| [COMPATIBILITY.md](COMPATIBILITY.md) | 支持矩阵、验证环境、312/304 协议、服务线程要求、适用范围 |
| [CHANGELOG.md](../CHANGELOG.md) | 版本记录，v25.0 至 v21.2 |

## 开发与工程

| 文档 | 内容 |
|---|---|
| [BUILD.md](BUILD.md) | 构建环境、签名、APK 与执行器构建、回归测试、CI、仓库结构、发布检查 |
| [CONTRIBUTING.md](../CONTRIBUTING.md) | Issue / PR 流程、隐私与凭证要求、本地测试、提交约定 |
| `.github/ISSUE_TEMPLATE/` | Issue 表单：Bug 报告、功能建议、链接配置 |
| `.github/workflows/ci.yml` | CI：运行 `tests/run-tests.sh`，校验执行器哈希/版本/源码标记/静态 PIE、`SHA256SUMS` 精确覆盖，以及 APK 签名证书、v2/v3、包名版本、权限和内嵌执行器 |

## 技术文档

| 文档 | 内容 |
|---|---|
| [MonsterHalo-APK-技术原理解析.md](MonsterHalo-APK-技术原理解析.md) | APK、执行器、312/304 结构、ioctl、ptrace、prefs 与状态回写。主体基于 v22.7（versionName 22.7 / versionCode 232、执行器 22.5）编写，属历史基线文档；后续版本变更见 [CHANGELOG.md](../CHANGELOG.md)，v22.9 的版本显示、体检包与状态字段见 [USAGE.md](USAGE.md) 和 [BUILD.md](BUILD.md) |
| [OriginOS6-OOS7-vlight驱动逆向.md](OriginOS6-OOS7-vlight驱动逆向.md) | OOS6 / OOS7 的 vlight HAL 与 `leds-aw22xxx.ko` 静态逆向记录，含 OOS5 补充 |
| [iQOO15-vlight-全量包取证与接口笔记.md](iQOO15-vlight-全量包取证与接口笔记.md) | iQOO 15 海外 OOS6 全量包与国行增量包的静态取证笔记，无真机验证数据 |
