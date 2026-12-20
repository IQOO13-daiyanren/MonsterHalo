# 构建与测试

当前版本 v24.1（versionCode 242），执行器 24.1。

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

`build-pub.sh` 校验执行器架构/路径/哈希、证书指纹、v2/v3 签名、zipalign、包名版本与 APK 内执行器哈希，全部通过后才替换正式 APK。默认版本由脚本常量给出：v24.1 对应 `VERSION_CODE=242`、`VERSION_NAME=24.1`，可用环境变量覆盖。

可选环境变量：`BT_DIR`、`ANDROID_JAR`、`D8_JAR`、`APKSIGNER_JAR`、`HOOK_HASH_FILE`、`KEY_PASS`、`VERSION_CODE`、`VERSION_NAME`、`SOURCE_DATE_EPOCH`。

`SOURCE_DATE_EPOCH` 默认取当前提交时间。本机在固定 JDK 17 + SDK 35 工具链下连续两次构建得到相同 APK SHA-256；跨操作系统/工具链版本的逐字节复现未验证。每次构建的工具链版本与 jar 哈希记录在 `out-pub/build-info.txt`。

APK 签名证书 SHA-256：

```
DE:B3:09:4B:79:77:8A:51:24:31:89:C7:9C:D2:13:18:7B:9E:3E:7E:AE:15:74:11:46:87:78:02:03:3E:B0:5F
```

keystore alias 为 `halo`。`build-pub.sh` 默认固定校验该指纹，不匹配时不产出新 APK。v21.17 更换包名与签名证书，旧版 APK 无法覆盖升级。

`--target-sdk-version 37`。App 只申请 `VIBRATE`；状态文件写在 App 自己的外部私有目录，不需要存储权限。Android 15+ 的强制 edge-to-edge 已通过 `WindowInsets` 给状态栏/导航栏留出间距。

## 4. 构建执行器

`app/assets/halo_hook_pub` 由 `src/halo_hook_pub.c` 编译：

```bash
./build-hook.sh
# 交叉编译：CC=aarch64-linux-gnu-gcc ./build-hook.sh
```

`build-hook.sh`：

- 使用 `-static-pie`、stack protector、FORTIFY_SOURCE、RELRO/NOW 与 strip，以 `-Wall -Wextra` 编译；
- 从 `src/halo_hook_pub.c` 读取 `HALO_VERSION`，要求格式合法，生成 `app/assets/halo_hook_pub.version`；
- 编译后用 `readelf` 校验 AArch64，并检查二进制内只有当前包名路径；结果不符时不替换现有资产；
- 成功后更新 `app/assets/halo_hook_pub`、`app/assets/halo_hook_pub.version` 与 `src/halo_hook_pub.sha256`。

执行器只保留 `src/halo_hook_pub.c` 一个版本。

## 5. 回归测试

```bash
./tests/run-tests.sh
```

`tests/run-tests.sh` 依次运行 C 测试与纯 Java 测试。

C 测试覆盖：

- 多段计时、暂停与跨轮追赶，以及关闭态、失败重试和短暂/长时间读取异常恢复（GNU ld `--wrap` 模拟文件、时间与灯光操作）；
- prefs 严格解析：模块名文本不能冒充 `mode`；截断 XML 或越界 mode 不覆盖上一次有效状态；FIFO 在 `O_NONBLOCK` 下不阻塞读取；
- 机型档位：V2505A 只走 312；V2408A 保持 SDK 35/36 优先 304；
- 官方动作命令拦截名单：`0x7610` 查询必须放行；STOP 不误判。

纯 Java 测试（`tests/HaloLogicTest.java`，v22.9 起加入；检查项数以脚本输出为准）覆盖：

- `Stage` / `StageCodec`：单灯与四灯时序解析、时序滑块映射、旧 `stages` 与新 `stages2` 解析、阶段字符串、坏数据回退；
- `HaloStatus`：状态 JSON 宽松读取、状态文案、版本比较与「执行器可更新」判断、版本/协议显示文案；
- `HealthReport`：体检包文本渲染，含完整与缺失字段边界。

Java 部分需要 `javac` / `java`（JDK 17+；脚本优先使用 `JAVA_HOME`，否则用 PATH 中的 JDK），无第三方依赖。测试只依赖本机 C 编译器与 JDK，不需要 Android SDK、keystore 或真机。

## 6. 持续集成（v22.9 起）

GitHub Actions 工作流（`.github/workflows/ci.yml`）在 push / pull_request 时运行：

- 最小权限 `permissions: contents: read`；`ubuntu-latest`；安装 Java 17；
- 运行 `./tests/run-tests.sh`（C 测试与纯 Java 解析测试）；
- 校验 `src/halo_hook_pub.sha256` 与 `app/assets/halo_hook_pub` 一致；
- 校验 `app/assets/halo_hook_pub.version` 与 `src/halo_hook_pub.c` 的 `HALO_VERSION` 一致；
- 校验 `SHA256SUMS` 与 `app/assets/halo_hook_pub`、`HaloControlPub.apk` 一致；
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
