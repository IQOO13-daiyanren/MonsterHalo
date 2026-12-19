# 构建与测试

本文说明 Monster Halo 对外版的本地构建、执行器构建和回归测试。当前版本 v22.9（versionCode 237）。

## 1. 环境要求

- JDK 17 或 21（本仓库在 JDK 17 上验证；build-tools 35 的 D8 在 JDK 25 上会崩溃）。
- Android SDK：platform 37、build-tools 35；脚本默认优先使用 SDK 里的 `d8`/`apksigner`。
- `zip`、`readelf`、`sha256sum`、`keytool`。
- keystore（仓库不包含签名密钥，需自己生成）。
- 构建执行器需要 aarch64 交叉工具链（如 `aarch64-linux-gnu-gcc`，或 NDK clang）。
- 回归测试只需要本机 C 编译器和 JDK；不需要 Android SDK、keystore 或真机。

## 2. 签名密钥与环境变量

仓库不包含签名密钥。首次构建前生成一份：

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

签名口令只通过 `KS_PASS` / `KEY_PASS` 环境变量传给 apksigner，不进入命令行参数。`keystore.jks` 已在 `.gitignore` 中，切勿提交密钥、签名或用户日志。

## 3. 构建 APK

```bash
./build-hook.sh    # 改了 C 执行器时需要；会重新生成 src/halo_hook_pub.sha256 和 app/assets/halo_hook_pub.version
./build-pub.sh
```

产物：`HaloControlPub.apk`。当前两个二进制的 SHA-256 见根目录 `SHA256SUMS`；执行器构建哈希见 `src/halo_hook_pub.sha256`；APK 内置执行器版本见 `app/assets/halo_hook_pub.version`（由 `build-hook.sh` 从 C 源码 `HALO_VERSION` 生成）。

`build-pub.sh` 会校验执行器架构/路径/哈希、证书指纹、v2/v3 签名、zipalign、包名版本和 APK 内执行器哈希，全部通过后才替换正式 APK。默认版本由脚本常量给出；v22.9 对应 `VERSION_CODE=237`、`VERSION_NAME=22.9`，以脚本当前值为准（也可用环境变量覆盖）。

可选环境变量：`BT_DIR`、`ANDROID_JAR`、`D8_JAR`、`APKSIGNER_JAR`、`HOOK_HASH_FILE`、`KEY_PASS`、`VERSION_CODE`、`VERSION_NAME`、`SOURCE_DATE_EPOCH`。

`SOURCE_DATE_EPOCH` 默认取当前提交时间。本机在固定 JDK 17 + SDK 35 工具链下连续两次构建得到相同 APK SHA-256；尚未承诺跨操作系统/工具链版本的逐字节复现。每次构建的工具链版本和 jar 哈希记录在 `out-pub/build-info.txt`。

APK 使用新的签名证书，SHA-256：

```
DE:B3:09:4B:79:77:8A:51:24:31:89:C7:9C:D2:13:18:7B:9E:3E:7E:AE:15:74:11:46:87:78:02:03:3E:B0:5F
```

（keystore alias `halo`）。`build-pub.sh` 默认固定校验该指纹，不匹配时不会产出新 APK。v21.17 更换了包名和签名证书，旧版 APK 无法覆盖升级。

`--target-sdk-version 37`。App 只申请 `VIBRATE`，状态文件写在 App 自己的外部私有目录，不需要存储权限；Android 15+ 的强制 edge-to-edge 已通过 `WindowInsets` 给状态栏/导航栏留出间距。

## 4. 构建执行器

`app/assets/halo_hook_pub` 由 `src/halo_hook_pub.c` 编译：

```bash
./build-hook.sh
# 交叉编译：CC=aarch64-linux-gnu-gcc ./build-hook.sh
```

`build-hook.sh`：

- 使用 `-static-pie`、stack protector、FORTIFY_SOURCE、RELRO/NOW 和 strip，并以 `-Wall -Wextra` 编译；
- 从 `src/halo_hook_pub.c` 与 `src/halo_hook17.c` 读取 `HALO_VERSION`，要求格式合法且两份一致，并生成 `app/assets/halo_hook_pub.version`；
- 编译后强制用 `readelf` 校验 AArch64，并检查二进制内只有对外版包名路径，结果不符时不替换现有资产；
- 成功后更新 `app/assets/halo_hook_pub`、`app/assets/halo_hook_pub.version` 和 `src/halo_hook_pub.sha256`。

`src/halo_hook17.c` 与 `src/halo_hook_pub.c` 有三处路径常量不同，使用相同编译参数。当前 `build-hook.sh` 会从两份 C 源码读取 `HALO_VERSION`，校验格式合法且一致后才继续构建，并把对外版版本号写入 `app/assets/halo_hook_pub.version`。

## 5. 回归测试

```bash
./tests/run-tests.sh
```

`tests/run-tests.sh` 依次运行 C 测试与纯 Java 测试。

C 测试覆盖：

- prefs 严格解析（模块名文本不能冒充 `mode`、截断 XML / 越界 mode 不会覆盖上一次有效状态、FIFO 在 `O_NONBLOCK` 下不会阻塞读取）；
- 机型档位（V2505A 只走 312、V2408A 保持 SDK 35/36 优先 304）；
- 官方动作命令拦截名单（`0x7610` 查询必须放行、STOP 不误判）。

纯 Java 测试（v22.9 起，`tests/HaloLogicTest.java`，461 项检查）覆盖：

- `Stage` / `StageCodec`：单灯/四灯时序解析、时序滑块映射、旧 `stages` 与新 `stages2` 解析、阶段字符串、坏数据回退；
- `HaloStatus`：状态 JSON 宽松读取、状态文案、版本比较与「执行器可更新」判断、版本/协议显示文案；
- `HealthReport`：体检包文本渲染（完整与缺失字段边界）。

Java 部分需要 `javac` / `java`（JDK 17+；脚本优先使用 `JAVA_HOME`，否则用 PATH 中的 JDK），不依赖第三方库。测试只依赖本机 C 编译器与 JDK，不需要 Android SDK、keystore 或真机。

## 6. 持续集成（v22.9 起）

GitHub Actions 工作流（`.github/workflows/ci.yml`）在 push / pull_request 时运行：

- 最小权限 `permissions: contents: read`，`ubuntu-latest`，安装 Java 17；
- 运行 `./tests/run-tests.sh`（C 测试与纯 Java 解析测试，461 项检查）；
- 校验 `src/halo_hook_pub.sha256` 与 `app/assets/halo_hook_pub` 一致；
- 校验 `app/assets/halo_hook_pub.version` 与 `src/halo_hook_pub.c` 的 `HALO_VERSION` 一致；
- 校验 `SHA256SUMS` 与 `app/assets/halo_hook_pub`、`HaloControlPub.apk` 一致；
- 不配置签名密钥、token 或 secret，不发布产物，不接触用户设备。

## 7. 仓库结构

| 路径 | 说明 |
|---|---|
| `app/` | 对外版 Android 源码（包名 `com.monsterhalo.pub`，minSdk 26，targetSdk 37） |
| `app/assets/` | 后盖图、四角光环遮罩、预编译执行器、内置执行器版本文件 |
| `src/halo_hook_pub.c` | 对外版执行器源码 |
| `src/halo_hook17.c` | 自用版执行器源码 |
| `src/halo_hook_pub.sha256` | 构建门禁使用的执行器哈希清单 |
| `build-pub.sh` | 构建 APK |
| `build-hook.sh` | 构建执行器（需要 aarch64 工具链） |
| `tests/` | prefs、机型协议、官方命令判断和解析逻辑回归测试 |
| `docs/` | 使用、构建、兼容、已知问题、FAQ 与技术文档 |
| `HaloControlPub.apk` | 构建产物（随仓库提供；以 `SHA256SUMS` 为准） |
| `SHA256SUMS` | 执行器与 APK 的 SHA-256 清单 |

## 8. 版本号与发布检查

发布前请核对：

- `build-pub.sh` 的默认 `VERSION_CODE` / `VERSION_NAME`；
- `src/halo_hook_pub.c` 与 `src/halo_hook17.c` 的 `HALO_VERSION` 一致（`build-hook.sh` 会校验），且与 `app/assets/halo_hook_pub.version` 一致；
- `HaloControlPub.apk`、`SHA256SUMS`、`out-pub/build-info.txt` 与新版本一致；
- README 的当前版本、CHANGELOG 顶部条目和 [KNOWN-ISSUES.md](KNOWN-ISSUES.md) 未验证项没有遗漏。
