# 文档索引

当前版本 **V27.2.1**（versionCode 314），内置执行器 `halo_hook_pub` **26.0**（本次未变）。V27.2 加入 iQOO 15 识别与 Binder 真机可点亮说明；V27.2.1 补上 Binder 模块拖到垃圾桶删除与恢复默认；执行器仍 26.0。

## 使用文档

| 文档 | 内容 |
|---|---|
| [README](../README.md) | 项目简介、V27.2.1 / V27.2 / V27.1 / V27.0 / V26.2 / V26.1 / V26.0 更新、支持情况、安装、权限、限制、联系、致谢 |
| [USAGE.md](USAGE.md) | 双路线、安装、首次启动、Root 预设/四引擎/自定义 Plus/自定义 Ultra！、Binder 路线、关闭此灯、模式选择、充电灯效、多段、预览、状态、安全面板、停止与卸载、访问范围 |
| [FAQ.md](FAQ.md) | 是否还需要 root、安装位置、升级与执行器重装、系统控制、灯效与预览、逐灯关闭与硬件混色、体检包、权限、机型检查 |
| [KNOWN-ISSUES.md](KNOWN-ISSUES.md) | V27.2.1 验证范围、平台支持、四引擎语义、Binder 限制、预览与硬件漏光说明 |
| [COMPATIBILITY.md](COMPATIBILITY.md) | 支持矩阵、验证环境、312/304 协议、服务线程要求、WorkMode 与 Type、适用范围 |
| [CHANGELOG.md](../CHANGELOG.md) | 版本记录，v27.0 至 v21.2 |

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
| [MonsterHalo-APK-技术原理解析.md](MonsterHalo-APK-技术原理解析.md) | APK、执行器、312/304 结构、ioctl、ptrace、prefs 与状态回写。主体基于 v22.7 编写，属历史基线文档；V27.2.1 的 Binder 模块删除行为以 [README](../README.md) / [USAGE.md](USAGE.md) / [CHANGELOG.md](../CHANGELOG.md) 为准 |
| [OriginOS6-OOS7-vlight驱动逆向.md](OriginOS6-OOS7-vlight驱动逆向.md) | OOS6 / OOS7 的 vlight HAL 与 `leds-aw22xxx.ko` 静态逆向记录，含 OOS5 补充；其中 root 执行器描述仅对应 Root 完整模式 |
| [iQOO15-vlight-全量包取证与接口笔记.md](iQOO15-vlight-全量包取证与接口笔记.md) | iQOO 15（V2505A）海外 OOS6 全量包与国行增量包的静态取证笔记；Binder 已有真机可点亮数据，Root 仍仅静态反推 |

## 开源与依赖

- 本项目的源码、测试、构建脚本和发布校验和均公开，许可证为 MIT（见 [LICENSE](../LICENSE)）。
- Binder 路线的 `vivo_light_service` 调用协议和已用 marquee 子类型值参考 [monster_halo](https://pub.dev/packages/monster_halo) 0.1.0（MIT，作者 amarnathcjd，[源码](https://github.com/amarnathcjd/monster_halo)）；该 Flutter/Kotlin 包不随 APK 分发，不是本 App 的运行时依赖。

## UI 组件灵感

界面布局与动效参考了以下公开组件/设计资源；仅作设计灵感，没有复制其源码，也不是本 App 的运行时依赖（各项目许可以其仓库/站点为准）：

- [React Bits](https://reactbits.dev/)：Aurora、Gradient Text、Spotlight 等
- [Aceternity UI](https://ui.aceternity.com/)：Animated Tabs、Bento Grid、Glow Card 等
- [Motion Primitives](https://motion-primitives.com/)：微交互与弹簧动效
- [Cult UI](https://www.cult-ui.com/)：创意交互组件
- [Animate UI](https://animate-ui.com/)：动画组件与基础控件
- [Libraries.dev](https://libraries.dev/)：UI 动效与交互库索引
