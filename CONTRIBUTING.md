# 贡献指南

Monster Halo 是 iQOO 13（V2408A）后盖 Monster Halo 光环控制工具，并含 iQOO 15（V2505A）理论适配。欢迎报告问题、改进文档、提交代码或帮忙做真机验证。

动手前请先读：

- [README](README.md)：项目组成、适用范围、安装使用、风险与隐私说明
- [docs/BUILD.md](docs/BUILD.md)：本地构建、执行器构建与回归测试
- [docs/USAGE.md](docs/USAGE.md)：详细使用说明（高级参数、体检包、filter 等）
- [docs/KNOWN-ISSUES.md](docs/KNOWN-ISSUES.md)：已知问题与未验证项
- [docs/FAQ.md](docs/FAQ.md)：常见问题（安装、升级、停止执行器、体检包等）
- [docs/](docs/)：其余文档（兼容性、协议与驱动逆向笔记）
- [CHANGELOG.md](CHANGELOG.md)：版本变更记录
- [LICENSE](LICENSE)：MIT 许可

> iQOO 15 目前只有海外 OOS6 全量包的静态反推，没有真机验证；Android 15 / OOS5 也只有静态核对。提 issue 或 PR 时请如实说明验证状态，不要把「未验证」写成「已支持」。

## 报告问题（Issue）

- 使用仓库的 Issue 表单：**Bug 报告** 或 **功能建议**。Bug 表单的必填项请完整填写，不要删字段：
  机型、系统构建号、Android/SDK、App 版本、运行中执行器版本、协议、filter、是否 root、复现步骤、期望结果、实际结果，以及是否已从「高级参数」导出体检包。
- 提交前先查 [docs/KNOWN-ISSUES.md](docs/KNOWN-ISSUES.md) 与 [docs/FAQ.md](docs/FAQ.md)，避免重复；也请确认系统版本在 README 的兼容范围内。
- 「体检包」在 App 的「高级参数」里导出，**只在本机生成、不会自动上传**。反馈时请直接把文本粘贴到 issue 的「体检包文本」栏，**不要上传文件、压缩包、原始日志或未打码截图**；粘贴前自己检查一遍。
- 描述现象时写清楚：是没启动、没连接（`attached=1` 且 `intercept_ok=1` 才显示已连接）、灯色不对，还是官方氛围灯没被拦截；能复现的步骤比结论更有用。
- 一次 issue 只报一个问题；不同问题分开提。

### 隐私红线（Issue 与 PR 都适用）

**不要公开贴出**：账号 / 用户名 / 手机号 / 邮箱、设备序列号、IMEI / MEID、MAC 地址、Wi-Fi 名称、锁屏密码或验证码、位置信息、签名 keystore 及密码、token / API key / CI secret，以及包含这些内容的截图、日志原文或体检包。

- 体检包已尽量不采集个人标识，但仍请**先自己检查再粘贴**；删掉不想公开的字段。
- 涉及未公开的安全问题或敏感数据时，不要直接开公开 issue：先只保留脱敏后的最小信息，等维护者回复。
- 提交前确认没有把别人的体检包、日志或截图当作自己的素材使用。

### 保密的凭证与签名材料

- **keystore 不入库**：`keystore.jks`、`*.keystore`、`*.jks`、`*.p12`、`*.pfx` 已被 `.gitignore` 忽略；不要把 keystore、密码、私钥、token 或签名配置提交到任何分支、附件或 issue。
- 签名密码只通过环境变量（`KS_PASS` / `KEY_PASS`）传给 `build-pub.sh`，不要写进脚本、命令历史或文档。
- CI（`.github/workflows/ci.yml`）只做测试与资产校验：不配置签名密钥、token 或 secret，不构建或发布 APK，也不接触设备。
- 不要提交从他人设备取得的用户日志、体检包、截图或个人信息；不要提交官方固件全量包、厂商私有二进制或其他受版权保护的内容。

## 提交代码（Pull Request）

1. 先从 `main` 拉分支，一个 PR 只做一件事，避免夹带无关格式化或大规模重排。
2. 较大的改动或涉及协议 / 兼容性的改动，先开 issue 说明现象与思路，再动手。
3. 改动范围保持清晰：
   - App：`app/java/`、`app/res/`；纯解析逻辑请抽成不依赖 Android 的类，便于测试。
   - 执行器：`src/halo_hook_pub.c`、`src/halo_hook17.c`；两者只应差三处路径常量，改动需同步两边（自用版不随发布构建）。
   - 测试：`tests/`；C 测试与纯 Java 测试都要能通过 `./tests/run-tests.sh` 运行，**不引入第三方依赖**，不要求 Android SDK、keystore 或真机。新增测试时请保留 `tests/run-tests.sh` 的可执行位。
   - 文档：`README.md`、`CHANGELOG.md`、`docs/`、`CONTRIBUTING.md`。
   - CI / Issue 模板：`.github/`。
4. 改了执行器 C 源码时，用 aarch64 工具链重新构建，**不要手改**产物、`src/halo_hook_pub.sha256` 或 `app/assets/halo_hook_pub.version`：

   ```bash
   CC=aarch64-linux-gnu-gcc ./build-hook.sh
   ```

   该脚本会校验 AArch64 架构与对外版包名路径，并更新执行器资产、哈希清单和版本文件。交叉编译环境不可用时请在 PR 里说明，由维护者在合并前重建。
5. 改了 App 或版本号时，保持 `README.md`、`CHANGELOG.md` 与执行器 `HALO_VERSION` 的版本信息一致；`build-pub.sh` 顶部的 `VERSION_CODE` / `VERSION_NAME`（或同名环境变量）决定 APK 版本号。发布用的 APK 与签名由维护者统一构建，PR 里不要提交或替换根目录的 `HaloControlPub.apk`，也不要提交自签名 APK。
6. 不要提交生成物：`out/`、`out-pub/`、`*.idsig`（已在 `.gitignore` 中）；也不要提交用户日志、体检包或未脱敏截图。
7. PR 描述请写清：改了什么、为什么、怎么测的（贴命令与结果）、哪些点没有条件验证（例如没有对应真机）。关联对应 issue。
8. 保持现有代码风格，不引入新的权限或依赖；不要引入分区写入、remount `/system`、持久化系统修改等超出工具范围的操作。

## 本地测试

测试不依赖 Android SDK、keystore 或真机；C 测试用系统 C 编译器（`cc`），纯 Java 测试用 JDK 17 / 21 的 `javac` / `java`（CI 使用 JDK 17），脚本会自动处理：

```bash
./tests/run-tests.sh
```

CI 在 `ubuntu-latest` 上安装 JDK 17 后运行同一条命令，并额外做三项资产校验；本地可以用同样的命令复现：

```bash
# 1) 执行器哈希清单与 app/assets/halo_hook_pub 一致
sha256sum --strict -c src/halo_hook_pub.sha256

# 2) 版本文件与 src/halo_hook_pub.c 的 HALO_VERSION 一致
v=$(sed -nE 's/^[[:space:]]*#define[[:space:]]+HALO_VERSION[[:space:]]+"([^"]+)".*/\1/p' src/halo_hook_pub.c | head -n 1)
test -n "$v" && test "$v" = "$(tr -d '[:space:]' < app/assets/halo_hook_pub.version)" && echo "版本一致：$v"

# 3) SHA256SUMS 同时匹配执行器资产与根目录 APK
sha256sum --strict -c SHA256SUMS
```

## 构建前置

完整步骤见 [docs/BUILD.md](docs/BUILD.md)（[README](README.md) 保留构建入口与摘要）。要点：

- **JDK 17 或 21**：`build-pub.sh` 要求 `javac` 主版本在 17–21 之间，本仓库在 JDK 17 上验证。build-tools 35 的 D8 在 JDK 25 上会崩溃。
- **Android SDK**：platform 37（`android.jar`）与 build-tools 35（`aapt2`、`d8.jar`、`apksigner.jar`、`zipalign`），默认从 `ANDROID_HOME` 查找；也可用 `BT_DIR`、`ANDROID_JAR`、`D8_JAR`、`APKSIGNER_JAR` 覆盖。
- **其他工具**：`zip`、`unzip`、`readelf`、`sha256sum`。
- **keystore**：仓库不包含签名密钥。本地构建需要自己的 keystore（`KS`，默认 `keystore.jks`），可用 [docs/BUILD.md](docs/BUILD.md) 里的 `keytool` 命令生成；密码通过 `KS_PASS` / `KEY_PASS` 提供。**keystore 与密码不入库。**
- **执行器交叉编译**：需要 `aarch64-linux-gnu-gcc` 或 NDK clang；`build-hook.sh` 会拒绝非 AArch64 产物或混入自用版包名的资产。
- 官方 APK 使用维护者的证书签名（证书指纹见 [docs/BUILD.md](docs/BUILD.md) 与 `build-pub.sh`）；自建 keystore 仅用于本地实验构建，需要把 `EXPECTED_CERT_SHA256` 设为自己的证书指纹，不要提交或分发自签名包。
- CI **不**构建 APK、不签名、不发布、不接触设备；它只验证测试与资产一致性。

## 文档与链接

- 使用说明、兼容范围、风险与隐私：[README.md](README.md)
- 详细使用：[docs/USAGE.md](docs/USAGE.md)、兼容性：[docs/COMPATIBILITY.md](docs/COMPATIBILITY.md)
- 构建与测试：[docs/BUILD.md](docs/BUILD.md)、已知问题：[docs/KNOWN-ISSUES.md](docs/KNOWN-ISSUES.md)、FAQ：[docs/FAQ.md](docs/FAQ.md)、其余技术笔记：[docs/](docs/)
- 版本记录：[CHANGELOG.md](CHANGELOG.md)
- 许可证：[LICENSE](LICENSE)（MIT）
