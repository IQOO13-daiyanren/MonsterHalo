# Monster Halo（com.monsterhalo.pub）APK 技术原理解析

> 路径均相对仓库根目录（如 `app/`、`src/`、`docs/`）。示例使用包名 `com.monsterhalo.pub` 与执行器 `halo_hook_pub`，名称沿用至当前版本。

> 更新于 2026-12-19 · 文档主体对应 versionName 22.7 / versionCode 232（历史基线）
> 配套执行器：halo_hook_pub（v22.5，312/304 字节双协议）
> 当前版本 **V27.2.1**（versionCode 314）/ 执行器 **26.0**。**V26.0 起 App 新增免 root（Binder）路线、Root 24 项预设、自定义 Plus、自定义 Ultra！、Type 语义修正与 Binder 持续循环；V26.1 把底层 Type 1/2 的选项改名为「单色呼吸」，并说明四色呼吸走跑马（marquee）引擎；V27.0 重做界面/弹窗/动效，官方灯效界面只保留四套引擎，原「高级参数」改名「安全」并移除重复的周期微调/u18；V27.1 把执行器重装/重启入口移进设置，首次安装和覆盖安装改为弹窗；V27.2 加入 iQOO 15 识别与 Binder 真机可点亮说明，Binder 模块支持拖动/重命名/参数编辑。本文主体仍是 v22.7 的 Root 执行器技术基线，含 Manifest/权限、Type 名称和 UI 的旧描述，这些内容以 [README](../README.md)、[USAGE.md](USAGE.md) 和 [CHANGELOG.md](../CHANGELOG.md) 为准。** 后续版本变更（含 v25.0 充电灯效、v24.0 移除「实时动画」、深浅色跟随系统、v24.3–v25.1 的稳定性与 RGB 通道修正等）见上述文档。
> Android 15 / OriginOS 5：全量包静态核对 304 字节路径，尚未真机实测
> 设备：iQOO 13（V2408A）
> 驱动/HAL 静态核对记录：docs/OriginOS6-OOS7-vlight驱动逆向.md

---

## 一、执行器与 APK 的分工

APK 是参数面板，不直接访问硬件。

它只做三件事：把用户在界面上的操作写进 `SharedPreferences`、读一个状态文件、画一张示意预览图。
控制灯的是 root 侧的 C 执行器 `halo_hook_pub`：轮询 prefs、直接给 `/dev/vlight` 发 312/304 字节 ioctl，并用 ptrace 拦住官方 HAL 的 stop。

APK 的实现依赖执行器，两部分需要一起看。

---

## 二、系统全图

```
┌─────────────────────────────────────────────────────┐
│  com.monsterhalo.pub（本 APK，普通 App，无 root）            │
│                                                     │
│  MainActivity                                        │
│   ├─ 效果/颜色/速度/多段 UI                      │
│   ├─ HaloPreview  官方后盖图 + 四角光环遮罩           │
│   ├─ ColorPicker / HueWheel  四灯取色                 │
│   └─ load()/save() → SharedPreferences               │
│                                                     │
│  写：/data/user/0/com.monsterhalo.pub/shared_prefs/halo.xml │
│  读：.../files/halo_status.json（判在线）             │
└──────────────────────┬──────────────────────────────┘
                       │ 只有文件，没有 Binder/root
                       ▼
┌─────────────────────────────────────────────────────┐
│  halo_hook_pub（root 原生进程，静态 aarch64）            │
│                                                     │
│  watcher 线程                                        │
│    stat(prefs) 150ms → 变化 → 300ms 防抖 → 读 XML     │
│    → 指纹去重 → apply_light()                        │
│    → 多段到点切段                                     │
│    → 每 2s 写 halo_status.json                       │
│                                                     │
│  apply_light()                                       │
│    open(/dev/vlight) → ioctl(CMD_SET, 312/304 字节)   │
│                                                     │
│  ptrace 主循环                                        │
│    PTRACE_ATTACH vlight-service                      │
│    PTRACE_SYSCALL → 匹配 ioctl 的 cmd → 吞掉          │
└──────────────────────┬──────────────────────────────┘
                       ▼
              /dev/vlight（aw22xxx LED 驱动）
                       ▼
                   后盖四颗灯
```

两个进程之间唯一的通信介质是 **SharedPreferences 文件**。App 没有 root，不能对 `vlight-service` 做 ptrace，也不直接发 ioctl；执行器有 root，负责拦截与下发，不负责界面交互。

---

## 三、接口选择依据

### 3.1 目标

1. 四颗灯**各自独立**的颜色；
2. 节奏（周期）自定义；
3. 多段编排，到点自动切换；
4. 常驻、不依赖 App 开着。

### 3.2 官方接口的限制

- 官方的 `vivo_light_service`（`vivo.app.vivolight.IVivoLightManager`）和 `startLightJson` 只支持**整套效果模板**，颜色是整环同色或官方预设渐变，没有四灯独立通道；
- Android 标准的 `android.hardware.lights.ILightsManager`：早期版本曾声明 `android.permission.LIGHTS` 并尝试通过该框架控制，但后盖光环没有注册进这个框架；该权限已从清单删除。

### 3.3 `/dev/vlight` 的四灯通道

四灯独立的能力只存在于这个字符设备的 ioctl 里（312/304 字节结构，见第五节）。`/dev/vlight` 在 OOS7 实机上的权限是 0666，OOS5/OOS6 的 init 里是 0664；本工具仍然走 root 执行器，因为要拦截官方 HAL 的 STOP，必须对 `vlight-service` 做 ptrace。

### 3.4 官方 HAL 的 STOP 拦截

驱动本身没有问题。**vivo 的 HAL 下发效果后 0.82 秒会自己调一次 stopLight（`0x760f`）**：HAL 随后查询周期失败并关灯，这是灯效在 2 秒内熄灭的来源。

只有 root 权限不够，还需要一个进程 `PTRACE_ATTACH` 到 `vlight-service` 上，在 syscall 层吞掉这个 stop。

### 3.5 结论

> App 提供参数，root 执行器负责权限和 312/304 字节命令，ptrace 阻止 HAL 关闭灯效，状态文件把执行器状态回传给 App。

---

## 四、APK 本体

### 4.1 构建

依赖：JDK 17 或 21、Android SDK（platform 37、build-tools 35）、`zip`、`readelf`、`sha256sum`。`build-pub.sh` 七步，全手工，不用 Gradle：

| 步骤 | 做什么 |
|---|---|
| 1 | `aapt2 compile` 编 res |
| 2 | `aapt2 link` 链接资源 + 清单 + assets，生成 `base.apk` 和 `R.java` |
| 3 | JDK 17/21 的 `javac -source 8 -target 8` 编所有 Java（bootclasspath 指向 android-37 的 android.jar） |
| 4 | SDK 35 的 `d8` 转 dex（8.6.x；旧 d8 8.2 会在本项目上崩溃） |
| 5 | 把 classes.dex 塞进 apk |
| 6 | `zipalign` |
| 7 | SDK 35 的 `apksigner` 签名（keystore 由 `KS` 指定，仓库不含） |

关键参数：
- `--min-sdk-version 26` / `--target-sdk-version 37`
- `--version-code 232` / `--version-name 22.7`
- 签名包含 v1 文件和 v2/v3 方案；构建门禁强制校验 v2/v3（minSdk 26 下 v1 非必需）
- `build-hook.sh` 使用 `-static-pie`、stack protector、FORTIFY_SOURCE、RELRO/NOW、strip 和 `-Wall -Wextra`；编译后强制校验 ELF 架构和公私版路径，x86 或混版结果不会覆盖执行器资产，并通过 `src/halo_hook_pub.sha256` 交给打包脚本校验
- `build-pub.sh` 在签名后校验证书指纹、v2/v3 签名、zipalign、包名版本、执行器哈希和 APK 内执行器哈希；通过后才用临时产物替换 `HaloControlPub.apk`。签名口令通过 `KS_PASS` / `KEY_PASS` 环境变量传入，不进入命令行

targetSdk 37 适配核对：Manifest 只有一个 Activity 且已声明 `android:exported="true"`；没有 PendingIntent、Receiver/Service/Provider；不需要新增权限，只保留 `VIBRATE`。Android 15+ 的强制 edge-to-edge 由 `MainActivity` 的 `WindowInsets` 监听处理，为状态栏、导航栏和挖孔区域留出空间。

回归测试：`./tests/run-tests.sh`。它不需要 Android SDK，覆盖 prefs 严格解析、模块名冒充 `mode`、截断/越界配置和 FIFO 读取不阻塞。

> `HaloPreview` 的动画是示意动画，不回读硬件：模式 1–4 实际都是 type 3 渐变（只改周期），模式 5/6 都是 type 5 流光。

**安装前必须先把 APK 拷到 `/data/local/tmp`**：从 `/sdcard` 直接 `pm install` 会因 system_server 对 fuse 无权限而失败：

```bash
cp HaloControlPub.apk /data/local/tmp/h.apk
pm install -r -t /data/local/tmp/h.apk
```

### 4.2 代码结构

```
app/java/com/monsterhalo/
├─ MainActivity.java   约 1960 行，界面 + 数据层
├─ Ui.java             视觉底座：颜色、卡片、滑杆、色环、按钮
├─ HaloPreview.java    后盖示意预览（抠图 + 四角遮罩 + 动画）
├─ ToggleView.java     自绘开关（粉紫渐变胶囊）
├─ ColorPicker.java    取色弹窗
├─ HueWheel.java       二维色轮（逐像素生成位图）
├─ ColorMap.java / Fx.java / Haptics.java
└─ RootHook.java       一键启动 / 停止执行器

app/assets/
├─ halo_phone.png      官方后盖图（920×868，透明底；源图 460×434 的 2 倍清晰化）
└─ halo_ring0..3.png   官方光环四角遮罩（左上/右上/左下/右下）
```

### 4.3 界面：全代码构建，没有 XML 布局

`MainActivity.onCreate()` 里用代码搭 ScrollView → LinearLayout → 各卡片。所有圆角、描边、渐变都用 `GradientDrawable` 现场生成。

`Ui.java` 是统一的视觉底座，核心常量如下：

```java
BG      = 0xFF060608   // 底色，比官方更黑
CARD    = 0xFF111114   // 卡片
CARD_HI = 0xFF1B1B21
TEXT    = 0xFFF2F2F5
SUB     = 0xFF8C8C95
PINK    = 0xFFFF3D8B   // 品牌强调色（粉→紫→青渐变）
PURPLE  = 0xFFA05CFF
CYAN    = 0xFF29E0FF
GREEN   = 0xFF3DDC84
```

卡片统一 26dp 圆角 + 8% 白描边（`0x14FFFFFF`）。标题 `Monster Halo` 用 `LinearGradient` 刷粉→紫→青。

自绘开关 `ToggleView`：58×34dp 胶囊，开=粉紫渐变、关=深灰，220ms 缓动，拇指白圆带投影；重写 `onMeasure` 给固定尺寸，`onDraw` 自己画。

滑杆 `Ui.slider()`：
- 轨道是 `LayerDrawable`：底轨 `0xFF23232A` + `ClipDrawable` 包粉紫渐变填充
- thumb 是 `GradientDrawable` 椭圆，白芯 + 粉色描边，`setSize(26dp, 26dp)` **必须设 intrinsic size**（旧 bug：用 `LayerDrawable` 做 thumb 时没有 intrinsic size，SeekBar 量不到尺寸就不绘制整个滑杆）
- 触摸区 `setMinimumHeight(48dp)`，上下 10dp padding 防裁切

### 4.4 示意预览 HaloPreview

**素材来源**：不使用手绘矢量，直接从官方「气氛光效」页面截图抠取像素，再以预乘 alpha 做 2 倍 Lanczos 清晰化输出（v24.7 起为 920×868），避免低分辨率放大后的毛刺。

| 文件 | 内容 |
|---|---|
| `halo_phone.png` | 机身 + 相机模组 + 四摄，920×868，透明底（源图 460×434，泛洪抠掉卡片背景后 2 倍清晰化） |
| `halo_ring0..3.png` | 官方光环按**左上/右上/左下/右下**四个灯位切开，白色 + alpha，含官方光晕 |

四个角是这样切出来的：对每个像素算它相对环中心（2 倍坐标 `(361, 364)`）的角度，左上/右上/左下/右下四个方向（-135°/-45°/135°/45°）各给一个 `cos²` 权重并归一化，相邻角之间自动羽化。v22.6 把前两颗颜色在预览绘制和颜色区圆圈里的显示顺序互换（当前红色在左上、紫色在右上），颜色区编号仍按从左到右 1、2、3、4；底层颜色数据、时序和下发通道不变。

App 给每层套一个 `PorterDuffColorFilter`，在透明图层里用 `PorterDuff.Mode.ADD` 按各灯权重相加，再把整层盖到机身上；这样两个角交界处是两色混合，不会后画的一层把先画的盖暗。亮度仍由当前模式给每层一个 alpha。

**几何**（全部照官方卡片比例）：

```java
CARD_RATIO = 2.12f;   // 官方卡片 1028×485，视图高 = 宽 / 2.12
BODY_W     = 0.4475f; // 机身宽 / 卡片宽
BODY_TOP   = 0.105f;  // 机身顶 / 卡片高
SRC_W = 920, SRC_H = 868, RING_RADIUS = 292
```

`onMeasure` 让视图高 = 宽 / 2.12；`onSizeChanged` 里算目标矩形，等比缩放素材。环中心和平滑触控点也一起换算。

**动画**：一个 `ValueAnimator` 无限循环，每帧 `invalidate()`，`amps()` 按当前模式和耗时算四个 0~1 的亮度：

| 模式 | 算法 |
|---|---|
| 0 常亮 | 全部 1 |
| 1–4 | 同一种渐变：`0.16 + 0.84 * (0.5 - 0.5·cos(2πph))`，只是周期不同 |
| 5/6 | 同一种流光：每段相位错 0.25，`cos` 亮区沿环滑动 |
| 11 关闭 | 全 0 |

周期：模式 2 固定 1.2s、3 固定 0.9s、4 固定 0.5s，其余用 `speed_ms`。每段结果再乘 `bright[i]/100`。

> 模式名 2/3/4 的“心跳/脉冲/闪烁”是界面历史名称，实际硬件都是 type 3 渐变；预览与执行器模板一致，不来自硬件回读。
>
> 选中底层灯效覆盖时，预览仍按当前基础效果模式播放，不代表实际灯效的动画。

**点击**：`onTouchEvent` 按手指相对环中心的上下、左右位置映射到左上/右上/左下/右下四个角，再按 `LAMP_AT_CORNER = {1, 0, 2, 3}` 换成颜色数据序号（和预览绘制一致），回调 `OnLamp` → 打开该灯的取色盘。

**素材加载**：`getAssets().open("halo_phone.png")` → `BitmapFactory.decodeStream`。加载失败时退化为绘制圆角矩形，不会崩溃。

### 4.5 数据层：SharedPreferences 协议

**prefs 文件**：`/data/user/0/com.monsterhalo.pub/shared_prefs/halo.xml`

当前 App 写的键：

| 键 | 含义 |
|---|---|
| `mode` | 效果编号（0/1/2/3/4/5/6/11） |
| `last_mode` | 关灯前最后一个效果，用来恢复 |
| `speed_ms` | 周期（300–10000 ms） |
| `t1` `t3` | 兼容键，执行器读，等于 speed_ms |
| `amp` | 幅度 0–100（本版界面无控件，保留兼容） |
| `bright` | 总亮度 1–100（界面有滑块） |
| `b0`–`b3` | 四灯各自亮度 1–100 |
| `p0`–`p3` | 四灯 ARGB 颜色 |
| `lamp_off_mask` | 逐灯关闭位图（0–15），与颜色字段相互独立；v24.10 起使用 |
| `exclusive_mode` | 模式选择：0=跟随系统，1=永远亮；v24.9 起使用 |
| `u18` | 驱动周期叠加（0–3000 ms） |
| `work_mode_on` | 底层灯效覆盖开关（1 开 / 0 关，默认关） |
| `work_mode` | 底层灯效编号；界面只提供 0–6，旧数据里的 7–10 会隐藏/停用 |
| `work_mode_name_0`…`work_mode_name_10` | 各 type 的名称，默认 `Type 0`…`Type 10`；7–10 在界面置灰 |
| `work_timing_0`…`work_timing_10` | 该 type 的四灯自定义时序，四段 `t1,t2,t3,t4,u18` 用分号隔开；键存在即表示生成模块（7–10 不显示） |
| `module_order` | 效果区模块顺序，逗号分隔；`p<mode>` 是预设，`w<type>` 是 0–6 的自定义 Type 模块 |
| `stages` | 旧版多段格式 `mode:6位十六进制颜色:ms;...`，继续写入以兼容旧执行器 |
| `stages2` | 新版多段：`kind,value,ms,timingOn,c0,c1,c2,c3,t0...t19;...`，每段四灯四色和四个灯的快慢 |
| `stage_loop` | 是否循环 |
| `stage_on` | 多段总开关（1 开 / 0 暂停）；手动选效果或开始试听时 App 会自动暂停多段 |

> 旧版还留下 `scene_on` `call_*` `chg_*` `mus_*` `game_*` `on` `effect` `hue` `sat` 等场景键，当前版本不读不写，执行器也不看。

逐灯关闭由 App 的 `lamp_off_mask` 控制：执行器在 `prepare_effect` 里把对应灯的 ARGB 颜色置 0，颜色字段本身不改；该位图也进入效果指纹，所以开关灯会触发一次重新下发。硬件导光会让关闭灯珠的区域继续被邻灯照亮，这是物理漏光，软件只能关闭灯珠，不能让整个区域彻底变黑。

**保存**：`save()` 不直接写，250ms 防抖后 `doSave()` 一次性 `commit()`，避免拖动滑杆时频繁写文件。

**加载**：`load()` 防御性 clamp——mode 不在表里就归 0，且修复会标记迁移并保存；周期 <300 回默认、>10000 截断；亮度夹 1–100；amp 夹 0–100。加载时先填入测试时序（灯 1–4 的 `t1`–`t4` 为 250/500/750/1000，`u18=0`），再用 `work_timing_<type>` 覆盖；解析成功的 type 标记为有自定义模块。若当前选中的是 0–6 以外的旧 type，会停止使用该覆盖并保存；多段里的官方段如果用到 7–10，会在打开 App 时清理。多段优先读取 `stages2`；缺失、类型不对或结构非法时回退旧 `stages`。

**多段序列化**：

- 旧 `stages`：如 `1:FF00AA:2000;5:00FFEE:4000`。旧执行器用 `strtok_r(";")` + `sscanf("%d:%lx:%d")` 解析，新版继续写入以兼容回退。
- 新 `stages2`：每段 28 个字段，`kind,value,ms,timingOn,c0,c1,c2,c3,t0...t19`。`kind=0` 是预设，`value` 取 `EFF_MODE`；`kind=1` 是底层灯效，`value` 取 0–6（旧数据里的 7–10 会被加载逻辑清理）。颜色为 8 位十六进制 ARGB；20 个数值是四颗灯各自的 `t1,t2,t3,t4,u18`。底层灯效段强制使用自己的四灯快慢。
- 执行器读取 `stages2` 时做完整字段数、范围和 values 校验；非法则回退旧 `stages`。每段内容变化会重置当前段和计时。

**效果表**：

```java
EFF_MODE = {0, 1, 2, 3, 4, 5, 6, 11};
EFF_NAME = {"常亮","呼吸","心跳","脉冲","闪烁","流光","跑马","关闭"};
EFF_DESC = {"恒亮","明暗","双跳","闪光","频闪","相位","绕圈","全灭"};
```

### 4.6 交互流程

- **效果网格**：网格按 `module_order` 排列，`p<mode>` 是原预设，`w<type>` 是自定义模块；全部使用同款单元格。点预设 → `workModeOn=false`、`mode=<mode>`、`save()`、`refreshState()`；点自定义模块 → 选中对应的底层灯效。有多段时会先自动暂停多段。长按任意模块进入系统拖拽：原位置留下空位，其他模块随手指位置自动让位，松手保存新的可见顺序；松手在网格外也会落在最后一个目标位置；拖到屏幕底部带垃圾桶图标的删除目标松开并确认后删除。删除当前模块时会尝试选第一个剩余的非关闭模块。选择列表底部「恢复默认模块」会把 8 个预设补回并把顺序重置为预设在前、自定义在后。
- **灯效选择界面（V27.0）**：点“+”后只显示常亮、单色呼吸、跑马、流光四套真实引擎；Type 7–10 和重复的 Type 2/3/5 不再提供。点一项进入模块编辑。
- **模块编辑/保存**：模块编辑里有名称输入框和四灯滑块（0.05–10.00 秒、步长 0.05 秒；默认 0.25/0.50/0.75/1.00 秒）。可以不改名称、不改滑块，直接点一次「保存」；保存后写入 `work_timing_<type>`、把 `w<type>` 加到 `module_order`（没有则追加）、关闭两个弹窗并自动选中/应用该模块。滑块写入每灯 `t1=t2=t3=t4`、`u18=0`。编辑已有模块时「保存」是更新，不会重复添加；编辑里也可以移除模块。每个 type 仍只对应一个模块。常亮不看快慢，呼吸类只用第一颗灯的快慢；这些不生效的滑块会置灰，并在界面写明原因。
- **总开关**：开时若正在使用底层灯效覆盖则恢复覆盖，否则恢复仍然存在的 `last_mode`；没有可用预设时拒绝开灯。关=`mode=11`、记下最后预设并停止试听
- **色环**：`buildLamps()` 生成 4 个 `TextView`，背景是"外环描边 + 内芯实色"的 LayerDrawable；点击 → `ColorPicker`
- **多段**：时间轴色条按毫秒比例分宽，点行进 `AlertDialog` 编辑：可选预设灯效或底层灯效，四颗灯分别改颜色，能生效的每颗灯快慢分开调（往右更慢、往左更快），这一段亮多久单独设；不生效的快慢滑块会置灰并在说明里写清楚；✕ 删除。右上「多段 · 开/关」是总开关，「循环 · 开/关」控制一轮还是反复。界面用“每颗灯的快慢”“这一段亮多久”等说法，不使用内部术语。
- **试听**：`tourStep` 每 3.5s 切换一个效果并写 prefs；开始试听会暂停多段，关灯/切后台会停止
- **亮度**：`bright` 滑块统一改四灯亮度（`b0`–`b3`），拖动即时下发
- **安全（V27.0 起）**：停止执行器 + 生成本地体检包 + 版本/协议信息；周期微调与 u18 叠加已删除。

`refreshAll()` 是统一刷新入口：预览 `setState(cols, bright, mode, periodMs)`、开关状态、效果高亮、色环、速度/亮度标签、多段列表。

> 本版**有亮度滑块**（v21.5 起恢复）；幅度控件仍未放出来。v21.3 起执行器指纹包含 `amp`/`b0`–`b3`/`u18`，亮度改动会立即下发。v21.12 起指纹也包含底层灯效开关和编号。

### 4.7 在线状态

App 在前台时每 2 秒在后台线程读 `getExternalFilesDir()/halo_status.json`（暂停/进入后台时停止轮询，恢复时重新开始）；空文件、损坏 JSON、未来时间戳都按不新鲜处理：

- 文件 **mtime < 8 秒**、`"attached":1`、`"intercept_ok":1`：`"apply_ok":1` → 绿点「已连接」；`"apply_ok":0` → 琥珀点「已连接 · 未生效」
- 文件 mtime 在 8 秒内但没有 `attached` 或 `intercept_ok` 字段（旧执行器）：琥珀点「旧执行器 · 未验证」，不再显示“已连接”
- `"attached":1` 但 `"intercept_ok":0`：琥珀点「已连接 · 拦截异常」
- 否则 → 灰点「未连接」

执行器每 2 秒写这个文件；`attached` 表示 ptrace 关系是否建立，`intercept_ok` 表示 syscall 拦截链路是否健康，`apply_ok` 表示最近一次下发是否成功，`power` 表示 effect 节点确认的通电状态（1/0/-1 未知），`type` 是最近一次**成功下发**的 312/304 type，`threads` 是当前看到的 vlight-service 线程数。跟踪出错后会尽量 DETACH 并重新查找服务；只有脱离失败或收到停止信号才退出。`errno` / `pid` / `fw` / `last_ok` / `ts` 用于排查，`last_ok` 与 `ts` 都是 epoch 毫秒。App 只读一次状态文件并复用同一份快照，避免字段来自不同版本的文件。

状态文件内容：

```json
{"scene":"idle","mode":6,"type":5,"stages":0,"attached":1,"intercept_ok":1,"threads":1,"apply_ok":1,"power":1,"errno":0,"pid":12345,"fw":"PD2408D_A_17.2.13.3.W10","last_ok":1797754779000,"ts":1797754782000}
```

---

## 五、执行器 halo_hook_pub

### 5.1 启动

```bash
cd /data/adb/monster_halo_pub
setsid ./halo_hook_pub >halo_hook_pub.log 2>&1 </dev/null &
```

静态编译，无依赖。root 来自临时内核 root（KernelSU），**重启即丢**；每次重启后要重新授权，再点一次「一键启动」。

启动时会申请 `/data/adb/monster_halo.lock` 单实例锁；已有执行器时新进程会退出。执行器使用这个 root-only 锁文件，正常退出由内核释放，锁文件本身会保留。旧版本留在 `/data/local/tmp/monster_halo.lock` 的文件不再使用。

启动时如果读不到 `halo.xml`，执行器保持关闭、不用默认颜色点灯；运行中连续 5 秒读不到 `halo.xml`，会灭灯并放行官方 STOP，等文件出现后重新读取。文件存在但类型、大小、XML 结构或 `mode` 非法时，立即关闭并放行，配置恢复合法后再继续；这样 App 被卸载、数据被清或 prefs 损坏后，不会留下继续拦截官方控制的残留执行器。

`halo_hook_pub` 由 App 的「一键启动」自动部署到 `/data/adb/monster_halo_pub/` 并拉起（见 `RootHook.java`），不依赖自启模块。部署先写临时文件并用 `cmp` 校验字节一致，再停旧进程；旧二进制备份为 `.old`，换新后校验启动，失败时自动恢复旧二进制并重启旧执行器。执行器只保留一个版本。

### 5.2 轮询

watcher 线程：

1. `usleep(150000)`（150ms 一轮）
2. `stat(prefs)` 比对 `mtime + size + inode`，有变化就置 pending
3. pending 后等 300ms 防抖
4. **锁外**读文件：`O_NONBLOCK` + `O_NOFOLLOW`，要求大小受控的常规文件；XML 结构校验根元素/配对/重复键，`mode` 只接受 0–6/11；读到 XML 后**只在锁内**解析和提交
5. `apply_effective()` 按归一化后真正下发的字段（type、亮度后的四色、四段时序、totalTime、repeat）算指纹，和上次一样就直接 return（**绝不重复下发**）；配置快照在锁内取，sysfs/`/dev/vlight` 访问在锁外做，结果再锁内提交
6. 多段：`stages2`（或回退的 `stages`）内容变化时复位索引/计时；`stage_on` 开且 `mode_code != 11` 时按每段 `ms` 到点切下一段；`stage_loop=0` 走完一轮停在最后一段。当前段有独立效果、四色和四灯快慢，底层灯效段还会覆盖全局灯效
7. 文件缺失连续 5 秒才关闭并放行；XML/文件类型非法则立即关闭并放行，文件恢复合法后重新读取
8. 每 2 秒检查目标线程数并 `write_status()`；线程数大于 1 时把 `intercept_ok` 置 0，主循环在下一次停点 DETACH 后重新查找服务；只有脱离失败或收到停止信号才退出

**日志**：日志在 `/data/adb/monster_halo_pub/halo_hook_pub.log`。启动、attach、配置变化会记一条；正常多段切段不写；错误日志按 60 秒限速并封顶，避免 500ms 切段把 `/data/adb` 写满。

**去重原因**：每次 SET 都会触发驱动 `cancel_work_sync + aw22xxx_led_init`，重复下发会出现 16ms 的过渡闪。

### 5.3 模式 → 312/304 参数

Android 17 / OriginOS 7 使用 312 字节命令 `ioctl(0xC1387612)`；Android 15 / OriginOS 5 与 Android 16 / OriginOS 6 使用 304 字节命令 `ioctl(0xC1307612)`。OOS5 已做全量包静态核对，尚未真机实测。三代 `vendor_boot` 中的驱动都叫 `lib/modules/leds-aw22xxx.ko`，命令分发逻辑基本相同，区别是编进驱动的 ioctl 结构大小；前 296 字节字段布局沿用既有 312/304 结构。v22.7 的执行器启动时读取 `ro.build.version.sdk`：SDK 35/36 先试 304，SDK 37 先试 312，失败后再回退另一个并缓存。命令大小不对时，驱动在命令校验处返回 `EPERM`；该路径没有读取用户缓冲区，也没有 I²C 访问（节点正常打开的路径上，入口会调用一次 `cancel_work_sync`，详见 `docs/OriginOS6-OOS7-vlight驱动逆向.md`）。

312 字节布局：

```
+0    uint32 type
+4    uint32 count = 4
+8    4 × 28 字节，每灯：
         +0  idx
         +4  ARGB
         +8  t1
         +12 t2
         +16 t3
         +20 t4
         +24 u18
+288  uint32 totalTime
+292  uint32 repeat
```

下发：`ioctl(fd, 0xc1387612, buf)`。`0xc1387612` = `CMD_SET`。

| App mode | 名称 | 312/304 参数 |
|---|---|---|
| 0 | 常亮 | type 0，t=1000,0,1000,0，tt=0x7FFFFFFF |
| 1 | 呼吸 | type 3，t = period/4 ×4 |
| 2 | 心跳 | type 3，p=1200 等分 |
| 3 | 脉冲 | type 3，p=900 等分 |
| 4 | 闪烁 | type 3，p=500 等分 |
| 5 | 流光 | type 5，t=0,period,0,0，tt=0 |
| 6 | 跑马 | type 5（同流光，靠 period 区分） |
| 11 | 关闭 | type 0 全 0 + 直发 CMD_STOP |

时间参数是**原始毫秒**，不使用 Q8；Q8 乘 256 会变成 128 秒渐亮，视觉上接近全暗。

原有效果实际只使用 0、3、5 这三个 type：常亮用 0，呼吸/心跳/脉冲/闪烁用 3，流光/跑马用 5；关闭是 type 0 全零再发 `CMD_STOP`。其它编号通过下面的开发界面覆盖使用，不会改动这 8 个预设的映射。

### 5.3.1 底层灯效类型与官方 WorkMode

`312/304` 结构的第 0 个字段是驱动里的底层灯效类型 `LED_CUSTOM_RUN_TYPE`；厂商 HAL 的 `WorkMode` 编号是另一套，两者名称相近，编号不同。

驱动 BTF 里的底层类型（两代共有 0–6，7 之后不同）：

| 界面 Type | 底层枚举 | 实际效果 | 对应官方 WorkMode |
|---|---|---|---|
| 0 | `CONSTANT_MUTI_COLOR` | 常亮 | 2 `CONSTANT` |
| 1 | `BREATH` | 呼吸 | 1 `BREATH` |
| 2 | `BREATH_CYCLE` | 呼吸循环 | 4 `BREATH_CYCLE` |
| 3 | `MARQUEE` | 跑马 | 5 `MARQUEE` |
| 4 | `MARQUEE_CYCLE` | 跑马循环 | 6 `MARQUEE_CYCLE` |
| 5 | `FLOWING` | 流光 | 7 `FLOWING` |
| 6 | `FLOWING_CYCLE` | 流光循环 | 8 `FLOWING_CYCLE` |

- OriginOS 6 的 `WorkMode` 到 8 为止（没有 `LASER`）；OriginOS 7 到 10（多了 `LASER` / `LASER_CYCLE`）。两代的 HAL 自己把 WorkMode 映射到底层类型：1→1、2→0、4→2、5→3、6→4、7→5、8→6；OriginOS 7 的 9→7、10→8。`FLASH`（0）和 `FLASH_CYCLE`（3）在多灯自定义路径里没有映射。
- 底层枚举的 7/8 在 OriginOS 7 是 `LASER` / `LASER_CYCLE`，但当前 `312` SET 处理路径静态核对只处理 0–6，7 之后不会产生效果；OriginOS 6 的 7 是 `LED_TYPE_ALL`。
- App 只把 Type 0–6 作为可用项，Type 7–10 在界面上置灰。OOS7 的 `LASER` / `LASER_CYCLE`、两代的 `FLASH` / `FLASH_CYCLE` 都没有接入这条控制方式。
- 四灯参数的实际生效范围也不同：Type 0 使用四颗灯的颜色，但不使用快慢；Type 1/2 只读取第一颗灯的颜色和四颗时间值；Type 3–6 才逐颗使用四颗灯的颜色、四段时间。模块编辑和多段编辑都会把不生效的快慢滑块置灰并写明原因。

App 的“效果”卡片里有“+”方框。点开后列出 Type 0–10：0–6 显示实际效果名，7–10 置灰；点可用 Type 进入模块编辑。模块编辑里可以改名称、调节生效的每颗灯快慢，最后必须点一次「保存」。保存时名称写入 `work_mode_name_<type>`；滑块写入 `work_timing_<type>`；把 `w<type>` 追加到 `module_order`；关闭编辑和选择两个弹窗，自动选中并应用这个模块。每个 type 仍只对应一个模块，再改是更新。模块网格里的所有模块（含原 8 个预设）都可以长按后自由拖动排序，拖到底部删除目标可删除；选择列表底部可恢复默认顺序。删除当前模块后选中第一个剩余的非关闭模块；如果列表为空则回到关闭状态。

选中模块后 App 写 `work_mode_on`、`work_mode` 和对应的 `work_timing_<type>`。执行器使用该 type 和四灯时序，`totalTime=0x7FFFFFFF`、`repeat=-1`，速度滑杆和全局 `u18` 不参与实际下发。颜色、亮度仍按当前选择。旧版可能遗留“选了 type 但没有保存模块”的状态，此时执行器仍按旧逻辑只替换 type、沿用基础效果时间模板；新界面不再产生这种状态。覆盖期间执行器忽略多段；App 在选中 type/模块时会暂停多段，选择原有效果或启用多段会退出覆盖。预览仍然按基础效果模式播放，不代表底层灯效的真实动画。

旧数据兼容：v22.2 及更早版本把 Type 7–10 当可用项保存过。v22.3 加载时会把正在使用的 7–10 停用并保存，把这些 type 的自定义模块从效果区移除；多段里 `kind=1` 且值为 7–10 的段会清理。执行器对 stages2 里的官方段仍能解析 0–10（兼容旧数据），但顶层 mode 只接受 0–6/11；新 App 只写 0–6。

### 5.4 亮度与颜色

- 颜色是 ARGB，**A 通道就是亮度**
- 先按 `bright[i]/100` 缩放 A，再按 `amp/100` 缩放
- RGB 通道不再压到 200，按 ARGB 原值下发（最高 255）。历史版本曾因驱动 `pwm_x over 0xff` 警告把通道压到 200；后续复查确认当时极暗是时间参数误用 Q8 编码（被当成 128 秒渐变），不是通道溢出压暗，官方充电包本身就是满通道 255
- 亮度值 0 在执行器里表示"不缩放"

### 5.5 ptrace

执行器主循环：

1. 查找并确认 `vendor.vivo.hardware.vlight-service`：argv0、`/proc/<pid>/exe`、UID 1000 都要匹配；线程数不是 1 时拒绝 attach
2. `PTRACE_ATTACH` 到该进程；attach 前先确认目标仍在运行、身份/线程数仍匹配，attach 后再复核一次
3. `PTRACE_O_TRACESYSGOOD` + `PTRACE_SYSCALL`
4. 每条 syscall 进出都停：用 `PTRACE_GET_SYSCALL_INFO` 读取 `op`，只有 `PTRACE_SYSCALL_INFO_ENTRY` 才处理，退出停点直接跳过。**进入/退出不能用停点次数的奇偶判断**：attach 时目标可能正阻塞在 binder ioctl，第一个停点就是退出，奇偶关系反转，导致 `attached=1` 但拦截静默失效
5. `syscall_info.entry.nr` 是 syscall 号，**ioctl = 29**
6. `syscall_info.entry.args[1]` 是 ioctl 的 request（cmd）；命中后读回 `user_pt_regs`，把 `regs[1]` 改成 0，再 `PTRACE_SETREGSET` 写回 → 这次 ioctl 参数非法，直接失败（不是改 fd）
7. 命中前还会看 `args[0]` 对应的 `/proc/<pid>/fd/<fd>`，用 `st_rdev` 确认它和 `/dev/vlight` 是同一个字符设备；不是同一设备或无法确认设备号就不拦截（fail-closed），避免误伤 `/dev/blight` 等其它设备
8. `GET_SYSCALL_INFO` 或 `SETREGSET` 关键失败、`PTRACE_SYSCALL` 失败、waitpid 失败时会尽量 DETACH 并把 `attached` / `intercept_ok` 置 0，然后重新查找服务；只有 DETACH 失败或收到停止信号才退出
9. watcher 每 2 秒检查目标线程数；如果接管后目标新开线程，先把 `intercept_ok` 置 0，主循环在下一次 syscall 停点脱离并重新查找

效果下发在 attach **之前**完成（目标此时还在运行）；attach 成功后通过 `g_force_reapply` 让 watcher 在目标恢复运行后重新下发一次。主线程在 ptrace-stop 期间不调用任何会做文件/驱动 I/O 的 apply 路径。

要吞的命令（按当前有效 mode 判断：mode=11 包括多段里的“关闭”阶段；底层灯效覆盖时不取多段 stage）：

| 命令 | 什么时候吞 |
|---|---|
| `0x760f` | vlight 的 STOP：光环开启且尚未出现官方场景时吞掉，保护我们的效果；检测到官方 SET/参数等命令后视为官方场景接管，放行其 STOP，STOP 退出后强制恢复我们的效果；关闭光环（含多段关闭阶段）时完全放行。两代 vlight HAL 都发这个命令。执行器比较低 16 位只是防御性兼容；`0x4020760f` 实际属于 `/dev/blight`，不指向 `/dev/vlight`，不会命中 vlight 的拦截。 |
| `0xc1387612` / `0xc1307612` | 仅「永远亮」（独占/block）且光环开启时拦截；「跟随系统」放行并标记官方场景接管；关闭光环后一律放行。OOS7 用前者，OOS6 用后者 |
| `0xc020760c` | 同上 |

**只拦截 vlight-service 的调用**。执行器直接发往 `/dev/vlight` 的 ioctl 不经过它，不受影响。

### 5.6 模式选择与旧 filter 兼容

App 的「模式选择」写入 SharedPreferences 的 `exclusive_mode`，执行器实时读取：

| App 模式 | `exclusive_mode` | 行为 |
|---|---|---|
| 永远亮 | `1` | 对应原 `block`。光环开启时官方状态改变命令和 STOP 全部拦截；关闭光环后放行 |
| 跟随系统（默认） | `0` | 对应原 `pass-system`。官方通知/充电等场景可暂时接管；检测到官方场景命令后放行其收尾 STOP，STOP 退出后强制恢复 App 灯效 |

没有 `exclusive_mode` 的旧配置仍回退读取旧 filter 文件：

```bash
/data/adb/monster_halo_pub/filter
```

| 内容 | 行为 |
|---|---|
| `pass-system`（回退值） | 对应 App「跟随系统」：官方场景可暂时接管，放行其收尾 STOP 后恢复我们的灯效；关闭光环后全部放行。 |
| `block`（回退值） | 对应 App「永远亮」：只在光环开启时 STOP + 官方状态命令全拦；关闭光环后全部放行，不会锁死系统灯效。 |

旧 filter 文件在启动时读取一次；App 的模式选择不需要改文件或重启执行器。正常退出用 SIGTERM 通知执行器收尾。目标正在运行时 `PTRACE_DETACH` 可能失败，执行器退出时内核会自动解除剩余跟踪关系。`kill -9` 不作为常规停止步骤：

```bash
echo block > /data/adb/monster_halo_pub/filter
for p in $(pidof halo_hook_pub); do kill $p; done
sleep 2
cd /data/adb/monster_halo_pub && setsid ./halo_hook_pub >halo_hook_pub.log 2>&1 </dev/null &
```

### 5.7 状态回写

每 2 秒写 `/storage/emulated/0/Android/data/com.monsterhalo.pub/files/halo_status.json`：

```json
{"scene":"idle","mode":6,"type":5,"stages":0,"attached":1,"intercept_ok":1,"threads":1,"apply_ok":1,"power":1,"errno":0,"pid":12345,"fw":"PD2408D_A_17.2.13.3.W10","last_ok":1797754779000,"ts":1797754782000}
```

先写 `.tmp` 再 `rename`，避免 App 读到半个文件。

---

## 六、一次点击的完整时序

以用户点『流光』为例：

```
1. MainActivity 点击 → mode = 5
2. save()  → 250ms 后 doSave()
3. SharedPreferences 写入 mode/speed_ms/p0-p3/... → halo.xml mtime 变化
4. watcher：150ms 轮询发现变化 → 300ms 防抖
5. load_prefs_once() 读 XML
6. apply_effective()：指纹变化 → apply_light(5, cols, period)
7. open(/dev/vlight) → 填 312 字节 → 按 Android SDK 优先 ioctl(0xc1387612 / 0xc1307612)，失败回退另一个
8. 驱动收到 type 5 → flowing_effect_play → 相位表 → 灯流动
9. 0.82s 后 HAL 调 stopLight(0x760f) → 被 ptrace 改成 cmd=0 → 失败
10. 灯继续流动
11. 2s 后 write_status() → halo_status.json 写入 attached=1、intercept_ok=1 并更新 mtime
12. App 2s 轮询看到新 mtime + attached=1 + intercept_ok=1 → 显示「已连接」
```

App 关闭时：`mode=11` → 执行器发 type 0 全 0 + `CMD_STOP` → 灯灭。

---

## 七、关键约束（红线）

以下操作为硬性限制，不可执行：

| 禁止 | 后果 |
|---|---|
| 写 `/dev/block/*`、`rm -rf /data*`、remount rw | 硬砖，无救 |
| 重启/关机 | 临时 root 掉，很多活干不了 |
| 读 `/sys/class/leds/aw22xxx_led/reg` | `reg_show` 有 bug，读一次打乱芯片（灯乱/灭） |
| 写 `0x05 / 0x0E` 寄存器 | 电源/保护，**上次过流硬重启**（文档第 17 行） |
| kill `vlight-service`、unbind 灯驱动 | 丢状态 |
| 传超范围参数 | brightness ≤ 100，312/304 通道压 200 |
| 跑 frida-server | 会 setenforce 0 跑死系统 → 强制重启 → 掉 root |

执行器只操作以下路径：
- `/sys/class/leds/aw22xxx_led/effect`（读到 0x00 才写 1，写完回读）
- `/dev/vlight` 的 312/304 ioctl
- prefs / 状态文件

当前不写 0x05/0x0E、不读 reg、不写分区、不 kill 服务。

---

## 八、已知限制

- V27.0 界面只显示四套引擎（常亮/单色呼吸/跑马/流光）；官方 WorkMode 里的 FLASH、FLASH_CYCLE、LASER、LASER_CYCLE 未接入，Type 7–10 不再提供。
- 四颗灯参数只在适用模式生效：常亮不看快慢；呼吸类只用第一颗灯的颜色和快慢；跑马/流光类逐颗生效。
- OOS6 的 WorkMode 到 8，OOS7 到 10；OOS7 的激光模式当前没有接入这条控制方式
- 模块顺序和删除只影响主效果网格；多段每段可以选预设或底层灯效，并按上面各模式的适用范围使用四色和每颗灯的快慢；“试听全部效果”仍按原有 8 个预设工作
- 多段使用旧 `stages` 数据迁移时只有单色、自动快慢；在新界面保存后进入 `stages2`，四色和手动快慢才会生效。v22.2 留下的灯效 Type 7–10 段会在 v22.3 加载时清理
- 每个灯效 Type 只对应一个自定义模块；再次保存是更新
- 时序滑块统一写入每灯 `t1=t2=t3=t4`、`u18=0`
- 灯效 Type 的预览仍按基础效果模式播放，不代表实际灯效动画
- 流光各 period 的观感没逐个校准（相位表来自官方抓包，能流动，但周期不同观感不同）
- 多段长时间循环没有做过 24h 稳定性测试
- 状态文件依赖执行器在跑；执行器被杀就显示"未连接"
- 执行器只支持单线程的 `vlight-service`。OOS7 实机是 1 线程；OOS5 `15.0.26.6.W10` 与 OOS6 `16.1.19.14.W10` 的静态反汇编显示服务先调用 `ABinderProcess_setThreadPoolMaxThreadCount(0)` 再进入线程池，按该配置预期不额外开 Binder 工作线程，但 OOS5/OOS6 都还没有实机 `threads` 记录。如果目标版本变成多线程，执行器会拒绝接管并在状态里报告，不会只跟踪主线程并报告已连接。
- v22.1 的锁范围、目标身份校验、fail-closed 和发布门禁通过了本地编译、静态检查与构建验证；本次没有在真机上重新跑 OOS6/OOS7 动态测试
- v22.3 的灯效名称、可用范围、旧分段清理，以及不生效滑块的置灰只经过本地编译、静态检查和构建验证；没有在真机上做完整交互测试
- v22.4 的预览灯位、四角着色和颜色区位置标签只经过本地遮罩合成检查、编译与构建验证；没有在真机上做完整交互测试
- v22.5 只交换颜色区圆圈内 1、2 的显示编号，预览位置和下发数据不变；已通过本地编译与构建验证，没有在真机上做完整交互测试
- v22.6 只交换前两颗颜色在预览和颜色区的显示顺序，编号恢复 1–4；已通过本地编译与构建验证，没有在真机上做完整交互测试
- v22.7 的 Android 15 / OOS5 路径只做全量包静态核对与本地构建验证，没有在 Android 15 真机上实测
- 系统光效总开关是单独一套（`vivo_rear_lighting_effects_state`），与官方页面上的开关相互独立
- 临时 root：重启后要手动拉起执行器
- 安装必须走 `/data/local/tmp`，不能从 `/sdcard` 直接装

---

## 九、文件清单

| 路径 | 说明 |
|---|---|
| `app/java/com/monsterhalo/MainActivity.java` | 界面 + 数据层 |
| `app/java/com/monsterhalo/Ui.java` | 视觉底座 |
| `app/java/com/monsterhalo/HaloPreview.java` | 后盖预览 |
| `app/java/com/monsterhalo/ToggleView.java` | 自绘开关 |
| `app/assets/halo_phone.png` | 官方后盖底图 |
| `app/assets/halo_ring0..3.png` | 官方光环四角遮罩（左上/右上/左下/右下） |
| `build-pub.sh` | 构建脚本 |
| `tests/run-tests.sh` | 本地回归测试入口 |
| `HaloControlPub.apk` | 构建产物 |
| `src/halo_hook_pub.c` | 执行器源码 |
| `src/halo_hook_pub.sha256` | 构建门禁使用的执行器哈希清单 |
| `halo_hook_pub` | 执行器产物（自行编译生成，APK 内为 `app/assets/halo_hook_pub`） |
| `/data/adb/monster_halo_pub/halo_hook_pub` | 设备上的执行器 |
| `/data/adb/monster_halo_pub/halo_hook_pub.log` | 执行器日志（每次一键启动截断；正常切段不写） |
| `/data/adb/monster_halo_pub/filter` | 旧版拦截开关（pass-system / block）；有 App `exclusive_mode` 时仅作回退 |
| `/data/adb/monster_halo.lock` | 单实例锁（公私公用，root-only；进程退出由内核释放，文件会保留） |
| `/storage/emulated/0/Android/data/com.monsterhalo.pub/files/halo_status.json` | 状态文件 |
| `HaloControlPub.apk`（或自行构建的 APK） | 安装包 |

---

## 十、总结

APK 负责界面、参数保存和状态显示；执行器通过 SharedPreferences 文件接收参数，向 `/dev/vlight` 发送 312/304 字节命令，用 ptrace 拦截官方 HAL 的 STOP，并把状态写回给 APK。

---

## 十一、致谢

- **抖音 @抉择**：提供并授权合入 OriginOS 6 / Android 16 / 内核 6.6.89 的 304 字节协议适配与真机验证。
