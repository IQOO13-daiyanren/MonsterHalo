# 构建与测试

当前版本 **V28.5**（versionCode 351），内置执行器 **26.7**。V26.0 起 App 有 Root 完整模式与免 root（Binder）模式两条路线；构建产物仍是同一个 APK 与同一个 root 执行器。

## 1. 环境要求

- JDK 17 或 21。本仓库在 JDK 17 上验证；build-tools 35 的 D8 在 JDK 25 上崩溃。
- Android SDK：platform 37、build-tools 35。脚本默认优先使用 SDK 中的 `d8` / `apksigner`。
- `zip`、`readelf`、`sha256sum`、`keytool`、Python 3（读取 APK 内执行器并校验哈希）。
- keystore。仓库不包含签名密钥。
- 构建执行器需要 aarch64 交叉工具链，例如 `aarch64-linux-gnu-gcc` 或 NDK clang。
- 回归测试需要本机 C 编译器与 JDK；不需要 Android SDK、keystore 或真机。

## 2. 签名密钥与环境变量

首次构建前生成密钥：

```bash
keytool -genkey -v -keystore keystore.jks -alias halo \
  -keyalg RSA -keysize 2048 -validity 10000
```

```bash
export ANDROID_HOME=$HOME/Android/Sdk
export KS=$PWD/keystore.jks
export KS_PASS='你的密码'
export KEY_ALIAS=halo
```

签名口令只通过 `KS_PASS` / `KEY_PASS` 环境变量传给 apksigner，不进入命令行参数。`keystore.jks` 已在 `.gitignore` 中；密钥、签名与用户日志不入库。

## 3. 构建 APK

```bash
./build-hook.sh    # 修改 C 执行器时需要；重新生成 src/halo_hook_pub.sha256 与 app/assets/halo_hook_pub.version
./build-pub.sh
```

产物：`HaloControlPub.apk`。两个二进制的 SHA-256 见根目录 `SHA256SUMS`；执行器哈希见 `src/halo_hook_pub.sha256`；APK 内置执行器版本见 `app/assets/halo_hook_pub.version`（由 `build-hook.sh` 从 C 源码 `HALO_VERSION` 生成）。

`build-pub.sh` 校验执行器架构/路径/哈希、证书指纹、v2/v3 签名、zipalign、包名版本与 APK 内执行器哈希，全部通过后才替换正式 APK。默认版本由脚本常量给出：v28.0 对应 `VERSION_CODE=333`、`VERSION_NAME=28.0`，可用环境变量覆盖。

可选环境变量：`BT_DIR`、`ANDROID_JAR`、`D8_JAR`、`APKSIGNER_JAR`、`HOOK_HASH_FILE`、`KEY_PASS`、`VERSION_CODE`、`VERSION_NAME`、`SOURCE_DATE_EPOCH`。

`SOURCE_DATE_EPOCH` 默认取当前提交时间。本机在固定 JDK 17 + SDK 35 工具链下连续两次构建得到相同 APK SHA-256；跨操作系统/工具链版本的逐字节复现未验证。每次构建的工具链版本与 jar 哈希记录在 `out-pub/build-info.txt`。

APK 签名证书 SHA-256：

```
DE:B3:09:4B:79:77:8A:51:24:31:89:C7:9C:D2:13:18:7B:9E:3E:7E:AE:15:74:11:46:87:78:02:03:3E:B0:5F
```

keystore alias 为 `halo`。`build-pub.sh` 默认固定校验该指纹，不匹配时不产出新 APK。v21.17 更换包名与签名证书，旧版 APK 无法覆盖升级。

`--target-sdk-version 37`。App 申请 `VIBRATE`、`WAKE_LOCK`、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`INTERNET`、`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`、`READ_PHONE_STATE`、`READ_CALL_LOG`；没有存储权限。`INTERNET` 仅用于首次匿名安装计数与手动查看，不做后台轮询；`READ_PHONE_STATE`/`READ_CALL_LOG` 仅用于来电提醒检测响铃状态。状态文件写在 App 自己的外部私有目录。Android 15+ 的强制 edge-to-edge 已通过 `WindowInsets` 给状态栏/导航栏留出间距。Binder 路线使用前台服务、常驻通知和 WakeLock；Root 执行器仍保持 root-only 部署。V26.2 的“检查更新”通过 `Intent.ACTION_VIEW` 打开浏览器，不新增网络权限。

## 4. 构建执行器

`app/assets/halo_hook_pub` 由 `src/halo_hook_pub.c` 编译：

```bash
./build-hook.sh
# 交叉编译：CC=aarch64-linux-gnu-gcc ./build-hook.sh
```

`build-hook.sh`：

- 使用 `-static-pie`、stack protector、FORTIFY_SOURCE、RELRO/NOW 与 strip，以 `-Wall -Wextra` 编译；
- 计算 `src/halo_hook_pub.c` 的 SHA-256 并编译进执行器（`HALO_SOURCE_SHA` / `HALO_BUILD_STAMP`）；
- 从 `src/halo_hook_pub.c` 读取 `HALO_VERSION`，要求格式合法，生成 `app/assets/halo_hook_pub.version`；
- 编译后用 `readelf` 校验 AArch64、PIE(DYN)、无 `PT_INTERP`、无 `NEEDED`，检查二进制内只有当前包名路径和源码版本/哈希标记；结果不符时不替换现有资产；
- 成功后更新 `app/assets/halo_hook_pub`、`app/assets/halo_hook_pub.version` 与 `src/halo_hook_pub.sha256`。

执行器只保留 `src/halo_hook_pub.c` 一个版本。

## 5. 回归测试

```bash
./tests/run-tests.sh
```

`tests/run-tests.sh` 依次运行 C 测试与纯 Java 测试。

C 测试覆盖：

- 多段计时、暂停与跨轮追赶，以及关闭态、失败重试和短暂/长时间读取异常恢复（GNU ld `--wrap` 模拟文件、时间与灯光操作）；
- 深度状态机：watch prefs 的 mtime 变化触发重读、stat 丢失 5 秒后关闭并恢复、owned 标记启动/退出清理、关闭交接时“关闭态但仍 owned”的拦截决策；
- prefs 严格解析：模块名文本不能冒充 `mode`；截断/重复键/错误根元素/根后多余内容/越界 mode（含 7–10）不覆盖上一次有效状态；符号链接拒绝；旧 `stages` 非法段跳过；`stages2` 字段数、0/1 时序标志和空段规则；FIFO 在 `O_NONBLOCK` 下不阻塞读取；
- 执行器退出释放（`shutdown_release_light()`）和效果指纹（常亮/固定周期模式忽略无用参数）；
- 机型档位：V2505A 只走 312；V2408A 保持 SDK 35/36 优先 304；
- 官方动作命令拦截名单：`0x7610` 查询必须放行；STOP 不误判。

测试当前输出：`prefs + interface tests: OK`、`runtime: off / retry / recovery OK`、`halo logic tests: OK (688 checks)`、`binder logic tests: OK (165 checks)`。

纯 Java 测试（`tests/HaloLogicTest.java`、`tests/BinderLogicTest.java`，检查项数以脚本输出为准）覆盖：

- `Stage` / `StageCodec`：单灯与四灯时序解析、时序滑块映射、旧 `stages` 与新 `stages2` 解析、严格 timingOn/空段规则、阶段字符串、坏数据回退；
- `HaloStatus`：状态 JSON 宽松读取（含冒号前空白）、状态有效性粗判、状态文案、版本比较与「执行器可更新」判断、版本/协议显示文案；
- `HealthReport`：体检包文本渲染，含完整与缺失字段边界、日志尾部保留末尾。
- V26.0 的 `UltraCodec`：Ultra 7 行格式往返、旧 Type 2/3/5 与旧大数迁移、0–255 控制值、旧 fallback/循环字段兼容、非法值拒绝。
- V26.0 的 `StageCodec` Type 语义、Root 24 项预设/旧模式归一、`BinderPresets` 17 项与 `BinderCustom` 多段模板解析/构建。
- V26.1 的 `StageCodec` 单色呼吸命名与提示（T1/T2 显示「单色呼吸」、T4 提示四色呼吸使用跑马引擎）。
- V26.2 的 `Lang` 字典样例（英文效果名、全角括号/引号标点、未收录回退、中文恢复）；`LangPrefs` 在前台 Activity 中负责语言偏好读写。
- C prefs/runtime 测试补充 `custom_plus` 迁移、常亮控制值 0、Type 7–10 不原样下发等断言。

Java 部分需要 `javac` / `java`（JDK 17+；脚本优先使用 `JAVA_HOME`，否则用 PATH 中的 JDK），无第三方依赖。测试只依赖本机 C 编译器与 JDK，不需要 Android SDK、keystore 或真机。

## 6. 持续集成（v22.9 起）

GitHub Actions 工作流（`.github/workflows/ci.yml`）在 push / pull_request 时运行：

- 最小权限 `permissions: contents: read`；`ubuntu-latest`；Actions 固定到 commit SHA；安装 Java 17；
- 运行 `./tests/run-tests.sh`（C 测试与纯 Java 解析测试）；
- 校验 `src/halo_hook_pub.sha256` 与 `app/assets/halo_hook_pub` 一致；
- 校验 `app/assets/halo_hook_pub.version` 与 `src/halo_hook_pub.c` 的 `HALO_VERSION` 一致，执行器内嵌源码 SHA 与当前源码一致，且为 AArch64 静态 PIE（无 `INTERP`/`NEEDED`）；
- 校验 `SHA256SUMS` **精确**覆盖 `app/assets/halo_hook_pub` 与 `HaloControlPub.apk` 两项并逐项校验；
- 校验 `HaloControlPub.apk` 的固定证书指纹、单签名者、v2/v3 签名、包名、版本号（与 `build-pub.sh` 默认值一致）、七个声明权限（`VIBRATE` / `WAKE_LOCK` / `POST_NOTIFICATIONS` / `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` / `INTERNET` / `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`）、包内执行器与仓库资产一致；
- 不配置签名密钥、token 或 secret；不发布产物；不接触用户设备。

## 7. 仓库结构

| 路径 | 说明 |
|---|---|
| `app/` | Android 源码（包名 `com.monsterhalo.pub`，minSdk 26，targetSdk 37） |
| `app/assets/` | 后盖图、四角光环遮罩、预编译执行器、内置执行器版本文件 |
| `src/halo_hook_pub.c` | 执行器源码（单版本） |
| `src/halo_hook_pub.sha256` | 构建校验使用的执行器哈希清单 |
| `build-pub.sh` | 构建 APK |
| `build-hook.sh` | 构建执行器（需要 aarch64 工具链） |
| `tests/` | prefs、机型协议、官方命令判断与解析逻辑回归测试 |
| `docs/` | 使用、构建、兼容、已知问题、FAQ 与技术文档 |
| `HaloControlPub.apk` | 构建产物（随仓库提供；以 `SHA256SUMS` 为准） |
| `SHA256SUMS` | 执行器与 APK 的 SHA-256 清单 |

## 8. 发布检查

发布前核对：

- `build-pub.sh` 的默认 `VERSION_CODE` / `VERSION_NAME`；
- `src/halo_hook_pub.c` 的 `HALO_VERSION` 与 `app/assets/halo_hook_pub.version` 一致；
- `HaloControlPub.apk`、`SHA256SUMS`、`out-pub/build-info.txt` 与新版本一致；
- README 的当前版本、CHANGELOG 顶部条目和 [KNOWN-ISSUES.md](KNOWN-ISSUES.md) 未验证项无遗漏。

发布流程（当前手动）：

1. 本地完成测试、`./build-hook.sh`（若改了 C）和 `./build-pub.sh`，确认 `SHA256SUMS`、`src/halo_hook_pub.sha256`、`out-pub/build-info.txt` 与仓库资产一致；
2. 提交并推送 `main`，创建并推送 `vX.Y` 标签，等待 `main` 与标签两条 CI 成功；
3. 通过 GitHub REST API 创建 Release，上传 `HaloControlPub.apk`、`SHA256SUMS`、`build-info.txt` 三份资产，再回读并从发布页重新下载核对 SHA-256；
4. 把正式 APK 复制到 `/sdcard/Download/DSH-Go/` 留档；不自动改 tag/Release 资产。
