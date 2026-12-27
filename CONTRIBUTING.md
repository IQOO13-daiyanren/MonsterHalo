# 贡献

先看 [README](README.md)、[使用说明](docs/USAGE.md)、[已知问题](docs/KNOWN-ISSUES.md)、[FAQ](docs/FAQ.md) 和 [构建说明](docs/BUILD.md)。完整文档索引在 [docs/README.md](docs/README.md)。

iQOO 15 只有海外 OOS6 全量包的静态分析，Android 15 / OOS5 只有静态核对。它们没有真机验证记录。

## 问题反馈

用仓库的 Issue 表单（Bug 报告 / 功能建议）。Bug 表单要求填写：机型、系统构建号、Android/SDK、App 版本、运行中执行器版本（免 root 路线写「免 root / 无执行器」）、协议、模式选择（Root 路线）、是否 root / 控制路线、复现步骤、期望结果、实际结果、是否已从高级参数生成本地体检包。

提交前先查 [docs/KNOWN-ISSUES.md](docs/KNOWN-ISSUES.md) 和 [docs/FAQ.md](docs/FAQ.md)。一个 Issue 只写一个问题。能复现的步骤比结论有用。写清楚是没启动、没连接、灯色不对，还是官方氛围灯没被拦截。

体检包在 App 的「高级参数」里生成，只在本机生成，不会自动上传。把文本直接贴到 Issue 的「体检包文本」栏，不要上传文件、压缩包、原始日志或未打码截图。贴之前先检查一遍。

Issue 和 PR 里不要写：账号、用户名、手机号、邮箱、设备序列号、IMEI/MEID、MAC 地址、Wi-Fi 名称、锁屏密码或验证码、位置、签名 keystore 及密码、token/API key/CI secret，以及包含这些内容的截图、日志或体检包。

未公开的安全问题不要直接开公开 Issue。只保留脱敏后的最小信息，等维护者回复。

## 凭证和外部材料

- `keystore.jks`、`*.keystore`、`*.jks`、`*.p12`、`*.pfx` 已被 `.gitignore` 忽略，不要提交。
- 签名密码只通过环境变量 `KS_PASS` / `KEY_PASS` 传给 `build-pub.sh`，不要写进脚本、命令历史或文档。
- CI 只做测试和资产校验，不配置签名密钥、token 或 secret，不构建或发布 APK，也不接触设备。
- 不要提交其他设备的日志、体检包、截图或个人信息，也不要提交官方固件包、厂商私有二进制或其他受版权保护的内容。

## Pull Request

从 `main` 拉分支。一个 PR 只做一件事，不要夹带无关格式化或大规模重排。大改动或协议、兼容性改动先开 Issue。

改动范围：

- App：`app/java/`、`app/res/`。时序、状态解析等纯逻辑放到不依赖 Android 的类中。
- 执行器：`src/halo_hook_pub.c`（只保留一个版本）。
- 测试：`tests/`。C 测试和纯 Java 测试都要能通过 `./tests/run-tests.sh`；不引入第三方依赖，不依赖 Android SDK、keystore 或真机。保留脚本的可执行位。
- 文档：`README.md`、`CHANGELOG.md`、`docs/`、`CONTRIBUTING.md`。
- CI 和 Issue 模板：`.github/`。

改了执行器 C 源码时，用 AArch64 工具链重新构建：

```bash
CC=aarch64-linux-gnu-gcc ./build-hook.sh
```

不要手改 `app/assets/halo_hook_pub`、`src/halo_hook_pub.sha256` 或 `app/assets/halo_hook_pub.version`。脚本会校验 AArch64 架构和当前包名路径。没有交叉编译环境时，在 PR 里说明，由维护者合并前重建。

改了 App 或版本号时，保持 README、CHANGELOG 和执行器 `HALO_VERSION` 一致。APK 版本由 `build-pub.sh` 的 `VERSION_CODE` / `VERSION_NAME` 或同名环境变量决定。发布用 APK 由维护者构建和签名；PR 不要提交、替换根目录的 `HaloControlPub.apk`，也不要提交自签名 APK。

不要提交 `out/`、`out-pub/`、`*.idsig`（已在 `.gitignore` 中）、用户日志、体检包和未脱敏截图。

PR 描述写清楚：改了什么、为什么改、怎么测试、哪些情况没条件验证。关联对应 Issue。代码沿用现有风格，不要新增权限或依赖，不要加入分区写入、remount `/system`、持久化系统修改等超出工具范围的操作。

## 本地测试

```bash
./tests/run-tests.sh
```

C 测试使用系统 C 编译器（`cc`），Java 测试使用 JDK 17 / 21 的 `javac` / `java`（CI 使用 JDK 17）。脚本不依赖 Android SDK、keystore 或真机。

CI 在 `ubuntu-latest` 上安装 JDK 17 后运行同一命令，并做三项资产校验：

```bash
# 1) 执行器哈希清单与 app/assets/halo_hook_pub 一致
sha256sum --strict -c src/halo_hook_pub.sha256

# 2) 版本文件和源码 HALO_VERSION 一致
v=$(sed -nE 's/^[[:space:]]*#define[[:space:]]+HALO_VERSION[[:space:]]+"([^"]+)".*/\1/p' src/halo_hook_pub.c | head -n 1)
test -n "$v" && test "$v" = "$(tr -d '[:space:]' < app/assets/halo_hook_pub.version)" && echo "版本一致：$v"

# 3) SHA256SUMS 与执行器资产、根目录 APK 一致
sha256sum --strict -c SHA256SUMS
```

## 构建前置

完整步骤见 [docs/BUILD.md](docs/BUILD.md)。

- JDK 17 或 21。`build-pub.sh` 要求 `javac` 主版本在 17–21，build-tools 35 的 D8 在 JDK 25 上会崩溃。
- Android SDK：platform 37、build-tools 35（`aapt2`、`d8.jar`、`apksigner.jar`、`zipalign`）。默认从 `ANDROID_HOME` 查找，可用 `BT_DIR`、`ANDROID_JAR`、`D8_JAR`、`APKSIGNER_JAR` 覆盖。
- 其他工具：`zip`、`unzip`、`readelf`、`sha256sum`。
- 本地 keystore 用 `KS` 指定，默认 `keystore.jks`；生成命令见 docs/BUILD。密码用 `KS_PASS` / `KEY_PASS` 提供。keystore 和密码不要入库。
- 执行器交叉编译需要 `aarch64-linux-gnu-gcc` 或 NDK clang。`build-hook.sh` 会拒绝非 AArch64 产物和带旧包名的资产。
- 官方 APK 用维护者证书签名。自建 keystore 只用于本地实验，需要把 `EXPECTED_CERT_SHA256` 改成自己的证书指纹；不要分发带非官方签名的 APK。
- CI 不构建 APK、不签名、不发布、不接触设备。
