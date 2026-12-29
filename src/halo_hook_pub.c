/* 玩机小白，有漏洞勿喷。
 * 支持 iQOO 13（V2408A）与 iQOO 15（V2505A）：
 * iQOO 15 的 Root 路线已在 OriginOS 7 真机确认；OriginOS 6 / 5 理论支持。
 * iQOO 15 的静态基线与海外 OOS6 全量包取证见 docs/iQOO15-vlight-全量包取证与接口笔记.md。
 * iQOO 13：Android 17 / OriginOS 7 的 312 字节协议已实测；
 * Android 15 / OriginOS 5 / 6.6.57 的 304 字节路径按 15.0.26.6.W10 全量包静态核对，尚未真机实测；
 * Android 16 / OriginOS 6 / 6.6.89 的 304 字节协议由抖音 @抉择 实测并授权合入。
 *
 * 驱动层核对（2026-12-19，OOS6 16.1.19.14 / OOS7 17.2.13.3）：
 *   两版 vendor_boot 都是 lib/modules/leds-aw22xxx.ko；命令分发逻辑基本一致，
 *   只是编译进驱动的 ioctl 结构大小分别是 304 / 312：
 *     OOS6：ioctl(0xC1307612)   OOS7：ioctl(0xC1387612)
 *   iQOO 15 海外 OOS6 16.0.22.3 虽然也是 Android 16，但驱动已改成 312 字节
 *   （另一个模块增加音频光效函数）。所以 V2505A 固定使用 312 字节命令，
 *   不再误试 304；iQOO 13 仍按 SDK 优先并保留回退。
 *   错误大小的命令会在命令校验处返回 -EPERM；校验前只会 cancel_work_sync，
 *   不会读取用户缓冲区，也不会发起 I2C 读写。详见
 *   docs/iQOO15-vlight-全量包取证与接口笔记.md 和 docs/OriginOS6-OOS7-vlight驱动逆向.md。
 */
// 执行器：单一版本。
// 轮询 prefs → V2505A 固定 312 / V2408A 按 SDK 的 312/304 ioctl；ptrace attach vlight-service：
// 光环开启时拦 STOP；看到官方场景的 SET/参数等命令后放行该场景的 STOP，STOP 完成后再强制恢复我们的效果
// filter=block 只在“光环开启”时把官方状态改变命令和 STOP 一起拦掉（强接管）
// 多段：prefs.stages（字符串变化时复位计时）；stage_on 是总开关；mode=11 关灯优先
// 状态：halo_status.json（含 attached，表示真的接管了灯光服务）
//
// 注意：
//   - 只在效果指纹变化时 SET，绝不逐帧下发
//   - 亮度 = 颜色 ARGB 的 A 通道；RGB 通道原样下发（最高 255）
//   - 时间参数是原始毫秒
//
// 用法: halo_hook [vlight-service pid]
#define _GNU_SOURCE
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <errno.h>
#include <signal.h>
#include <unistd.h>
#include <fcntl.h>
#include <stdint.h>
#include <pthread.h>
#include <time.h>
#include <sys/ptrace.h>
#include <sys/wait.h>
#include <sys/uio.h>
#include <sys/ioctl.h>
#include <sys/stat.h>
#include <sys/file.h>
#include <elf.h>
#include <limits.h>
#include <stdatomic.h>
#if defined(__aarch64__)
#include <asm/ptrace.h>
#else
/* 非 AArch64 宿主只运行 prefs/命令名单测试，不执行 ptrace；补同名结构使测试可编译。 */
struct user_pt_regs {
    unsigned long regs[31];
};
#endif
#include <dirent.h>

static _Atomic int g_stop = 0;
static volatile int g_attached = 0;   // 是否真的接管了 vlight-service（写进状态文件）
static int g_intercept_ok = 0;        // 已 attach 且拦截链路健康；状态和 App 用这个判断
static int g_apply_ok = 1;            // 最近一次效果下发是否成功
static int g_apply_errno = 0;
static int g_power_state = -1;        // -1=未知，0=effect 读到 0x00，1=确认已通电
static long long g_last_ok_ts = 0;
static char g_fw[64] = "";            // ro.build.display.id，写进状态文件方便诊断
static void on_sig(int s) { (void)s; g_stop = 1; }

#define CMD_SET    0xc1387612UL   /* Android 17 / OriginOS 7：312 字节包 */
#define CMD_SET_V6 0xc1307612UL   /* Android 15/16 / OriginOS 5/6：304 字节包 */
#define CMD_STOP   0x0000760fUL
#define SZ 312
#define HALO_VERSION "26.7"
#ifndef HALO_SOURCE_SHA
#define HALO_SOURCE_SHA "unknown"
#endif
#define HALO_BUILD_STAMP "MonsterHalo-Hook-" HALO_VERSION "-src-" HALO_SOURCE_SHA

/* 协议选择：-1=未探测，0=312 字节(Android 17)，1=304 字节(Android 15/16)。
 * 反汇编确认这些驱动只认各自编译出的结构大小；首次下发先按机型和 SDK 的偏好试，
 * iQOO 13 判断错时仍会回退试另一个并缓存；V2505A 固定 312，不回退 304。 */
static int g_proto_v6 = -1;
static int g_proto_prefer_v6 = 0;   // 0=先试 312，1=先试 304
static int g_proto_strict_312 = 0;  // 1=V2505A：只接受 312，不回退 304

#ifndef PREFS
#define PREFS   "/data/user/0/com.monsterhalo.pub/shared_prefs/halo.xml"
#endif
#define ST_DIR  "/storage/emulated/0/Android/data/com.monsterhalo.pub/files"
#define ST_PATH ST_DIR "/halo_status.json"
/* 锁放在 root-only 的 /data/adb，避免 shell 预建文件或符号链接干扰启动。 */
#define LOCK_PATH "/data/adb/monster_halo.lock"
/* 本执行器上次成功点亮后留下的标记；启动时 mode=11 也要据此补一次 STOP。 */
#ifndef OWNED_PATH
#define OWNED_PATH "/data/adb/monster_halo_pub/light_owned"
#endif
#define PREFS_LOST_GRACE_MS 5000
#define PREFS_MAX 262144
#define ALERT_PATH "/data/user/0/com.monsterhalo.pub/files/root_alert.txt"
#define VLIGHT_EXE "/vendor/bin/hw/vendor.vivo.hardware.vlight-service"
#define VLIGHT_UID 1000

/* Linux 5.3+ 的 PTRACE_GET_SYSCALL_INFO ABI。这里自己定义，避免
 * 不同 libc 头文件对 struct ptrace_syscall_info 的暴露方式不同。 */
struct halo_syscall_info {
    uint8_t op;
    uint8_t pad[3];
    uint32_t arch;
    uint64_t instruction_pointer;
    uint64_t stack_pointer;
    union {
        struct { uint64_t nr; uint64_t args[6]; } entry;
        struct { int64_t rval; uint8_t is_error; } exit;
        struct { uint64_t nr; uint64_t args[6]; uint32_t ret_data; } seccomp;
    };
};
#ifndef PTRACE_GET_SYSCALL_INFO
#define PTRACE_GET_SYSCALL_INFO 0x420e
#endif
#ifndef PTRACE_SYSCALL_INFO_ENTRY
#define PTRACE_SYSCALL_INFO_ENTRY 1
#endif

/* 诊断开关：默认关闭。为排查官方灯效只读记录 vlight-service 收到的 ioctl
 * 负载；不改变下发或拦截逻辑，不应在正式包里开启。 */
#ifndef HALO_DIAG_IOCTL
#define HALO_DIAG_IOCTL 0
#endif


static pthread_mutex_t g_lock = PTHREAD_MUTEX_INITIALIZER;
static pthread_mutex_t g_apply_lock = PTHREAD_MUTEX_INITIALIZER;
static int g_fd = -1;
static int g_lock_fd = -1;
static unsigned long g_blocked = 0;
static _Atomic int g_block_set = 0;   // 0=跟随系统；1=独占（光环开启时官方改灯命令全拦）
static int g_lamp_off_mask = 0;      // 逐灯关闭位图，独立于颜色
static unsigned int g_seen_cmds[12];
static int g_seen_n = 0;
static volatile int g_threads = 0;     // vlight-service 当前线程数；只支持单线程服务
static int g_target_pid = 0;           // 已接管的 vlight-service（只在 g_lock 内读写）
static int g_trace_bad = 0;            // watcher 发现主线程之外还有线程时置位，主循环尽快放行
static _Atomic int g_vlight_ref_ok = 0;       // 是否拿到了 /dev/vlight 的设备号用于校验 fd
static _Atomic dev_t g_vlight_rdev = 0;
static long long g_last_apply_log = 0;
static void note_cmd(unsigned int cmd) {
    for (int i = 0; i < g_seen_n; i++) if (g_seen_cmds[i] == cmd) return;
    if (g_seen_n < 12) {
        g_seen_cmds[g_seen_n++] = cmd;
        fprintf(stderr, "[hook] seen cmd=0x%x\n", cmd);
    }
}

/* iQOO 15 海外 OOS6 16.0.22.3 的官方 vlight-service 实际会下发的状态改变命令：
 *   0x760B 参数(40B) / 0x760C 预烘焙(32B) / 0x760D 常亮(20B) /
 *   0x760E 亮度(4B) / 0x7612 自定义多灯(304 或 312B) / 0x7616 拾音(72B)。
 * 0x7610 是查询周期，必须放行；STOP 0x760F 另有单独逻辑。
 * 用低 16 位匹配命令号，这样 304/312 两种 SET 和以后同号不同尺寸都能拦到。 */
static int is_official_effect_cmd(unsigned int cmd) {
    switch (cmd & 0xffffu) {
    case 0x760bu:
    case 0x760cu:
    case 0x760du:
    case 0x760eu:
    case 0x7612u:
    case 0x7616u:
        return 1;
    default:
        return 0;
    }
}

static int is_stop_cmd(unsigned int cmd) {
    return (cmd & 0xffffu) == 0x760fu;
}

static int ioctl_payload_size(unsigned int cmd) {
    return (int)((cmd >> 16) & 0x3fffu);
}

static int read_remote_memory(pid_t pid, unsigned long addr, void *buf, size_t n) {
    if (addr == 0 || n == 0) return -1;
    struct iovec local = { buf, n };
    struct iovec remote = { (void *)(uintptr_t)addr, n };
    ssize_t got = process_vm_readv(pid, &local, 1, &remote, 1, 0);
    return got == (ssize_t)n ? 0 : -1;
}

// 只匹配本机 OOS7 充电 0x320 实际下发过的 0x7612 特征：
// 0-3 档 type3、四灯同色、1900/100/1900/1100ms、duration=0；
// 100%   type4、四灯同色、 500/9000/500/20ms、duration=1。
// 这些值来自真机日志，普通通知的 type4/多色/1000-480-1000-640 不会命中。
static int is_charge_effect_signature(const unsigned char *raw, size_t len) {
    if (len < 304 || len > 312) return 0;
    uint32_t w[76];
    memcpy(w, raw, sizeof(w));
    if (w[1] != 4) return 0;
    uint32_t color = w[3];
    for (int i = 0; i < 4; i++) {
        const uint32_t *led = &w[2 + i * 7];
        if (led[0] != (uint32_t)i || led[1] != color) return 0;
    }
    for (int i = 4; i < 10; i++) {
        const uint32_t *led = &w[2 + i * 7];
        for (int j = 0; j < 7; j++) if (led[j] != 0) return 0;
    }
    if (w[73] != 0xFFFFFFFFu || w[74] != 0 || w[75] != 0) return 0;
    if (w[0] == 3) {
        static const uint32_t palette[4] = {
            0xFFFF0D00u, 0xFFFF4D00u, 0xFFFF8C00u, 0xFF1A66FFu
        };
        int ok = 0;
        for (int i = 0; i < 4; i++) if (color == palette[i]) ok = 1;
        if (!ok || w[72] != 0) return 0;
        for (int i = 0; i < 4; i++) {
            const uint32_t *led = &w[2 + i * 7];
            if (led[2] != 1900 || led[3] != 100 ||
                led[4] != 1900 || led[5] != 1100 || led[6] != 20) return 0;
        }
        return 1;
    }
    if (w[0] == 4) {
        if (color != 0xFF1AFF00u || w[72] != 1) return 0;
        for (int i = 0; i < 4; i++) {
            const uint32_t *led = &w[2 + i * 7];
            if (led[2] != 500 || led[3] != 9000 ||
                led[4] != 500 || led[5] != 20 || led[6] != 20) return 0;
        }
        return 1;
    }
    return 0;
}

static int is_official_charge_set(pid_t pid, unsigned int cmd,
                                  unsigned long arg) {
    if ((cmd & 0xffffu) != 0x7612u) return 0;
    int sz = ioctl_payload_size(cmd);
    if (sz < 304 || sz > 312) return 0;
    unsigned char buf[312];
    if (read_remote_memory(pid, arg, buf, (size_t)sz) != 0) return 0;
    return is_charge_effect_signature(buf, (size_t)sz);
}

// vlight-service 最近一次 SET 的时间

// 关灯交接：mode 已经是 11，但本进程还持有灯效（owned）时，暂时继续拦截
// 官方状态命令和 STOP，直到关闭包发送完成；否则官方刚设置的效果会被我们
// 随后的 STOP 灭掉。没有 owned 时，关闭态完全放行官方控制。
static int ptrace_block_decision(int effective_mode, int block, int owned,
                                 int official, unsigned int cmd) {
    int closing = (effective_mode == 11 && owned);
    if (is_official_effect_cmd(cmd)) {
        if (closing) return 1;
        return block && effective_mode != 11;
    }
    if (is_stop_cmd(cmd)) {
        if (closing) return 1;
        if (effective_mode == 11) return 0;
        // 官方场景已经接管时，收尾 STOP 必须放行，否则官方灯效会卡住。
        // block 模式仍然强制拦截；pass-system 下只有我们自己的效果才保护 STOP。
        return block || !official;
    }
    return 0;
}

// ---------- prefs ----------
static int   mode_code = 0;
static uint32_t cols[4] = { 0xFFFF2979u, 0xFFFF0000u, 0xFFFFD400u, 0xFF9C27FFu };
static int   bright[4] = { 0, 0, 0, 0 };
static int   t1 = 1000, t2 = 0, t3 = 1000, t4 = 0;
static int   speed_ms = 0;
static int   u18_ms = 0;
static int   amp = 100;

// 底层灯效覆盖：App 在“+”界面里选类型；当前 App 只用 Type 0–6。
// 没配逐灯时序时只替换 type；配了 work_timing_<type> 时改用四灯 t1–t4/u18。
// 默认关闭，关闭时原有映射不变。
static int   work_mode_on = 0;
static int   work_mode = 0;
static int   work_timing_on = 0;       // 选中的灯效类型是否带自定义逐灯时序
static int   work_timing[4][5];        // 每灯 t1,t2,t3,t4,u18
// 用户自制光效（mode 32–39）：每灯 [亮起%, 保持%, 熄灭%, 等待%, 相位偏移%]。
#define CUSTOM_FX_MAX 8
#define CUSTOM_FX_START 32
static int   custom_fx_on[CUSTOM_FX_MAX];
static int   custom_fx[CUSTOM_FX_MAX][4][5];
static int   custom_fx_speed[CUSTOM_FX_MAX];
static int   custom_fx_bright[CUSTOM_FX_MAX];
static int   custom_fx_duration[CUSTOM_FX_MAX];
// 开发者模式「自定义 Plus」（mode 40–47）：直接写 312/304 包的每个字段。
#define CUSTOM_PLUS_MAX 8
#define CUSTOM_PLUS_START 40
typedef struct {
    int type;
    uint32_t colors[4];
    int bright[4];
    int off_mask;
    int tl[4][4];
    int ul[4];
    int tt;
} custom_plus_cfg;
static int custom_plus_on[CUSTOM_PLUS_MAX];
static custom_plus_cfg custom_plus[CUSTOM_PLUS_MAX];
static int   g_last_type = 0;

// 场景配置


// 运行态
// stages
#define MAX_STAGES 8
#define STAGE_PRESET   0
#define STAGE_WORKMODE 1
typedef struct {
    int kind;              // STAGE_PRESET / STAGE_WORKMODE
    int value;             // preset mode 或底层灯效编号 0-10（当前 App 只用 0-6）
    uint32_t colors[4];    // 四灯独立颜色
    int ms;
    int timing_on;         // 1=使用下方四灯时序；底层灯效段固定为 1
    int timing[4][5];      // 每灯 t1,t2,t3,t4,u18
} stage_item;
static int stages_n = 0;
static stage_item g_stages[MAX_STAGES];
static int stage_loop = 1;
static int stages_on = 1;    // 多段总开关；App 可在手动选效果/试听时暂停它

// 临时提醒：由 :halo 进程写入文件，执行器自己计时并在结束后恢复原效果。
// 不修改 App 的用户配置，所以清理/崩溃后仍按 prefs 正常恢复。
typedef struct {
    int kind;
    int period;
    int count;
    int brightness;
    uint32_t colors[4];
} alert_item;
static struct {
    int active;
    int n;
    int idx;
    int custom_slot;
    int shape_valid;
    int shape[4][5];
    int speed_ms;
    int brightness;
    long long seg_at;
    long long until;
    alert_item items[MAX_STAGES];
    unsigned long long seq;
} g_alert;

/** Binder 模板动作与 Root 预设的对应关系：0=流光…6=交替。 */
static int alert_root_mode(int kind) {
    switch (kind) {
        case 0: return 12; // 流光/strobe
        case 1: return 13; // 追逐
        case 2: return 14; // 双闪
        case 3: return 1;  // 呼吸
        case 4: return 16; // 方波
        case 5: return 17; // 彗星
        case 6: return 18; // 交替
        default: return 12;
    }
}

// ---------- 充电灯效 ----------
#define MAX_CHARGE_RULES 12
#define CHARGE_FULL_SLOT MAX_CHARGE_RULES
typedef struct {
    int mode;
    uint32_t colors[4];
    int bright[4];
    int amp;
    int period;
    int u18_ms;
    int lamp_off_mask;
    int work_mode_on;
    int work_mode;
    int work_timing_on;
    int work_timing[4][5];
    int stages_n;
    stage_item stages[MAX_STAGES];
    int stage_loop;
    int stages_on;
} charge_effect;
typedef struct {
    int valid;
    int start;
    int end;
    charge_effect effect;
} charge_rule;
static int g_charge_enabled = 0;
static int g_charge_configured = 0;   // 至少有一条有效区间或充满效果
static int g_charge_count = 0;
static charge_rule g_charge_rules[MAX_CHARGE_RULES];
static int g_charge_full_valid = 0;
static charge_effect g_charge_full;

// 充电配置由执行器自己按电池节点驱动；ptrace 线程只用下面两个原子值。
static _Atomic int g_charge_ctrl = 0;    // 允许按官方充电特征选择性拦截
static _Atomic int g_charge_active = 0;  // 充电自定义覆盖正在生效
static int g_charge_effect = -1;         // -1=普通效果；0..N-1 区间；CHARGE_FULL_SLOT 充满
static int g_charge_stage_idx = 0;
static long long g_charge_stage_at = 0;
static int g_charge_full_played = 0;
static long long g_charge_full_until = 0;
static long long g_charge_full_started = 0;

static char g_eff_fp[512] = "";   // 仅在 g_apply_lock 内访问
// 写入在 g_apply_lock 内；ptrace 线程原子读取，用于关闭交接期间暂时继续拦截。
static _Atomic int g_may_own_light = 0;
static int g_force_reapply = 0;   // g_lock 内；重连只刷新开启中的效果
static _Atomic int g_official_takeover = 0;  // pass-system 下官方场景灯效已经接管
static _Atomic int g_official_reclaim = 0;   // 官方 STOP 已完成，等 watcher 重新下发我们的效果
static long long g_stage_at = 0;
static int g_stage_idx = 0;

static unsigned char P[SZ];

// 312 字节包按 ABI 是小端 uint32；用 memcpy 避免不对齐指针和严格别名问题。
static void put_u32(unsigned char *p, uint32_t v) {
    memcpy(p, &v, sizeof(v));
}

// ---------- 工具 ----------
static long long now_ms(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (long long)ts.tv_sec * 1000LL + ts.tv_nsec / 1000000LL;
}
// ptrace 主线程判断“现在是不是关灯”要用最终生效的 mode：
// 顶层 mode=11 优先；否则多段开启时看当前 stage。这样 stage 选“关闭”时也会放行官方灯效。
static const charge_effect *charge_slot_effect_locked(int slot);
static int effective_mode_snapshot(void) {
    pthread_mutex_lock(&g_lock);
    if (g_alert.active && g_alert.shape_valid) {
        pthread_mutex_unlock(&g_lock);
        return 100;
    }
    if (g_alert.active && g_alert.custom_slot >= 0
            && g_alert.custom_slot < CUSTOM_FX_MAX) {
        int am = CUSTOM_FX_START + g_alert.custom_slot;
        pthread_mutex_unlock(&g_lock);
        return am;
    }
    if (g_alert.active && g_alert.n > 0) {
        int ai = g_alert.idx;
        if (ai < 0 || ai >= g_alert.n) ai = 0;
        int am = alert_root_mode(g_alert.items[ai].kind);
        pthread_mutex_unlock(&g_lock);
        return am;
    }
    int m = mode_code;
    // 充电效果可覆盖普通灯效，包括主控关闭（mode=11）；
    // 只有“强制停止”才通过关闭充电设置 + 停止执行器来彻底停掉。
    if (atomic_load(&g_charge_active)) {
        const charge_effect *ce = charge_slot_effect_locked(g_charge_effect);
        if (ce && ce->mode != 11) {
            int cm = ce->mode;
            pthread_mutex_unlock(&g_lock);
            return cm;
        }
    }
    if (m != 11 && !work_mode_on && stages_n > 0 && stages_on) {
        int idx = g_stage_idx;
        if (idx >= 0 && idx < stages_n) {
            m = g_stages[idx].kind == STAGE_WORKMODE ? 0 : g_stages[idx].value;
        }
    }
    pthread_mutex_unlock(&g_lock);
    return m;
}
static uint32_t scale_a(uint32_t argb, int pct) {
    if (pct <= 0) return 0;
    if (pct > 100) pct = 100;
    uint32_t a = (argb >> 24) & 0xff;
    a = a * (uint32_t)pct / 100u;
    return (argb & 0xFFFFFFu) | (a << 24);
}
static int enc(int ms, int q8) {
    if (ms < 0) ms = 0;
    if (ms > 60000) ms = 60000;
    return q8 ? ms * 256 : ms;
}

// ---------- 发包 ----------
static void remember_vlight_rdev(int fd) {
    struct stat st;
    if (fd < 0 || fstat(fd, &st) != 0 || !S_ISCHR(st.st_mode)) return;
    g_vlight_rdev = st.st_rdev;
    g_vlight_ref_ok = 1;
}

// 发 SET；fd 失效时关闭，下一次重试重新 open，不永久复用坏 fd。
static int vlight_ioctl(unsigned long cmd) {
    int r = ioctl(g_fd, cmd, P);
    if (r != 0) {
        int e = errno;
        if (e == EBADF || e == ENODEV || e == ENXIO) {
            close(g_fd);
            g_fd = -1;
        }
        errno = e;
    }
    return r;
}

static int send_packet(int type, uint32_t c[4], int q8,
                       const int tl[4][4], const int ul[4], int tt, int repeat) {
    if (g_fd < 0) g_fd = open("/dev/vlight", O_RDWR | O_CLOEXEC);
    if (g_fd < 0) {
        int e = errno;
        static int elog_open = 0;
        if (elog_open < 8) {
            elog_open++;
            fprintf(stderr, "[apply] open /dev/vlight failed errno=%d (%s)\n", e, strerror(e));
        }
        errno = e;
        return -1;
    }
    if (!g_vlight_ref_ok) remember_vlight_rdev(g_fd);
    memset(P, 0, sizeof(P));
    put_u32(P + 0x00, (uint32_t)type);
    put_u32(P + 0x04, 4);
    for (int i = 0; i < 4; i++) {
        unsigned char *b = P + 8 + 28 * i;
        put_u32(b + 0,  (uint32_t)i);
        put_u32(b + 4,  c[i]);
        put_u32(b + 8,  (uint32_t)enc(tl[i][0], q8));
        put_u32(b + 12, (uint32_t)enc(tl[i][1], q8));
        put_u32(b + 16, (uint32_t)enc(tl[i][2], q8));
        put_u32(b + 20, (uint32_t)enc(tl[i][3], q8));
        put_u32(b + 24, (uint32_t)enc(ul[i], q8));
    }
    put_u32(P + 288, (uint32_t)tt);
    put_u32(P + 292, (uint32_t)repeat);
    int r;
    if (g_proto_v6 < 0) {
        // 第一次下发。V2505A 按官方 312 路径只试一次，失败就报错，
        // 不再拿已知不兼容的 304 去碰。iQOO 13 继续按 SDK 偏好试并回退。
        if (g_proto_strict_312) {
            r = vlight_ioctl(CMD_SET);
            if (r == 0) {
                g_proto_v6 = 0;
                fprintf(stderr, "[hook] proto=312B (iQOO 15 static profile, no 304 fallback)\n");
            }
        } else if (g_proto_prefer_v6) {
            r = vlight_ioctl(CMD_SET_V6);
            if (r == 0) {
                g_proto_v6 = 1;
                fprintf(stderr, "[hook] proto=OOS5/OOS6 304B (sdk-preferred)\n");
            } else {
                int e1 = errno;
                r = vlight_ioctl(CMD_SET);
                if (r == 0) {
                    g_proto_v6 = 0;
                    fprintf(stderr, "[hook] proto=OOS7 312B (prefer 304 failed errno=%d, 0xc1387612 ok)\n", e1);
                } else {
                    errno = e1;  // 报最初偏好的错误，保持老行为
                }
            }
        } else {
            r = vlight_ioctl(CMD_SET);
            if (r != 0) {
                int e1 = errno;
                r = vlight_ioctl(CMD_SET_V6);
                if (r == 0) {
                    g_proto_v6 = 1;
                    fprintf(stderr, "[hook] proto=OOS5/OOS6 304B (0xc1387612 errno=%d, 0xc1307612 ok)\n", e1);
                } else {
                    errno = e1;  // 报最初的错误，保持老行为
                }
            } else {
                g_proto_v6 = 0;
            }
        }
    } else if (g_proto_v6 == 0) {
        r = vlight_ioctl(CMD_SET);
    } else {
        r = vlight_ioctl(CMD_SET_V6);
    }
    if (r != 0) {
        int e = errno;
        static int elog = 0;
        if (elog < 8) {
            elog++;
            fprintf(stderr, "[apply] SET ioctl r=%d errno=%d (%s)\n", r, e, strerror(e));
        }
        errno = e;
        return -1;
    }
    return 0;
}

static int read_small(const char *path, char *buf, int n);

// 读 effect 节点：-1=读不到/无法判断，0=读到 0x00（未通电），1=确认已通电。
static int power_state_read(void) {
    char b[32];
    if (read_small("/sys/class/leds/aw22xxx_led/effect", b, sizeof(b)) < 0) return -1;
    if (strstr(b, "0x00")) return 0;
    if (strstr(b, "0x01")) return 1;
    return -1;
}

// 确保灯电源已打开。effect=0 时芯片不通电，发什么效果都不亮。
// 写 1 = 开电源 + led_init，只在检测到 0x00 时写一次；读不到时保留“未知”状态，
// 不把发送成功等同于已确认通电。
static int ensure_power(void) {
    int st = power_state_read();
    if (st == 1) {
        g_power_state = 1;
        return 1;
    }
    if (st < 0) {
        static long long last_read_log = 0;
        long long t = now_ms();
        if (t - last_read_log >= 60000) {
            last_read_log = t;
            fprintf(stderr, "[power] effect read failed; power state unknown\n");
        }
        g_power_state = -1;
        errno = EIO;
        return 1;  // 判断不了就不阻断发送；状态里会显示 power_unknown
    }
    g_power_state = 0;
    int fd = open("/sys/class/leds/aw22xxx_led/effect", O_WRONLY | O_CLOEXEC | O_NOFOLLOW);
    if (fd < 0) {
        int e = errno;
        static int power_err_log = 0;
        if (power_err_log < 8) {
            power_err_log++;
            fprintf(stderr, "[power] open effect failed errno=%d (%s)\n", e, strerror(e));
        }
        errno = e;
        return 0;
    }
    ssize_t w = write(fd, "1", 1);
    int e = errno;
    close(fd);
    if (w != 1) {
        static int power_write_log = 0;
        if (power_write_log < 8) {
            power_write_log++;
            fprintf(stderr, "[power] write effect failed errno=%d (%s)\n", e, strerror(e));
        }
        errno = e ? e : EIO;
        return 0;
    }
    usleep(120000);
    int st2 = power_state_read();
    if (st2 == 1) {
        g_power_state = 1;
        static int power_ok_log = 0;
        if (power_ok_log < 8) {
            power_ok_log++;
            fprintf(stderr, "[power] effect 0x00 -> 0x01 ok\n");
        }
        return 1;
    }
    g_power_state = st2;
    static int power_verify_log = 0;
    if (power_verify_log < 8) {
        power_verify_log++;
        fprintf(stderr, "[power] effect write not confirmed (state=%d)\n", st2);
    }
    errno = EIO;
    return 0;
}

// 执行器自有的“上次点亮过”标记，放在 root-only 目录，避免 App 数据丢失后灯还亮着。
static int owned_marker_present(void) {
    int fd = open(OWNED_PATH, O_RDONLY | O_CLOEXEC | O_NOFOLLOW | O_NONBLOCK);
    if (fd < 0) return 0;
    close(fd);
    return 1;
}

static void owned_marker_set(int owned) {
    if (owned) {
        int fd = open(OWNED_PATH, O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC | O_NOFOLLOW, 0600);
        if (fd < 0) {
            static int mark_err_log = 0;
            if (mark_err_log < 8) {
                mark_err_log++;
                fprintf(stderr, "[owned] open %s failed errno=%d (%s)\n",
                        OWNED_PATH, errno, strerror(errno));
            }
            return;
        }
        const char m[] = "1\n";
        ssize_t w = write(fd, m, sizeof(m) - 1);
        if (w != (ssize_t)(sizeof(m) - 1)) {
            static int mark_write_log = 0;
            if (mark_write_log < 8) {
                mark_write_log++;
                fprintf(stderr, "[owned] write %s failed errno=%d (%s)\n",
                        OWNED_PATH, errno, strerror(errno));
            }
        }
        (void)fsync(fd);
        close(fd);
    } else {
        if (unlink(OWNED_PATH) != 0 && errno != ENOENT) {
            static int mark_unlink_log = 0;
            if (mark_unlink_log < 8) {
                mark_unlink_log++;
                fprintf(stderr, "[owned] unlink %s failed errno=%d (%s)\n",
                        OWNED_PATH, errno, strerror(errno));
            }
        }
    }
}


// Root 执行器不走 Binder/startLightJson：ptrace 附到系统的 vlight-service，
// 直接把效果参数编码成 312/304 字节的官方 ioctl 包下发（不写裸 sysfs 寄存器）。

// ---------- 效果翻译 ----------
// 把 (mode, colors, period, amp/bright) 翻成 type + q8 + 四个时间参数


// ---------- 场景检测 ----------
static int read_small(const char *path, char *buf, int n) {
    int fd = open(path, O_RDONLY | O_CLOEXEC | O_NOFOLLOW);
    if (fd < 0) return -1;
    int r = read(fd, buf, n - 1);
    close(fd);
    if (r < 0) return -1;
    buf[r] = 0;
    char *nl = strchr(buf, '\n');
    if (nl) *nl = 0;
    return 0;
}

#if HALO_DIAG_IOCTL
// 诊断构建专用：读取 vlight-service 的 ioctl 参数缓冲区并输出到执行器日志。
static size_t diag_ioctl_arglen(unsigned int cmd) {
    size_t n = (cmd >> 16) & 0x3fffu;
    if (n > 512) n = 512;
    return n;
}

static void diag_log_ioctl(pid_t pid, unsigned int cmd, unsigned long arg) {
    char st[32] = "?";
    char cap[16] = "?";
    read_small("/sys/class/power_supply/battery/status", st, sizeof st);
    read_small("/sys/class/power_supply/battery/capacity", cap, sizeof cap);
    struct timespec ts;
    clock_gettime(CLOCK_REALTIME, &ts);
    struct tm tm;
    localtime_r(&ts.tv_sec, &tm);
    char tbuf[32];
    strftime(tbuf, sizeof tbuf, "%H:%M:%S", &tm);
    long ms = ts.tv_nsec / 1000000L;
    size_t n = diag_ioctl_arglen(cmd);
    if (n == 0 || arg == 0) {
        fprintf(stderr, "[diag] %s.%03ld cap=%s status=%s cmd=0x%x arg=0x%lx no_buffer\n",
                tbuf, ms, cap, st, cmd, arg);
        return;
    }
    unsigned char buf[512];
    struct iovec local = { buf, n };
    struct iovec remote = { (void *)(uintptr_t)arg, n };
    ssize_t got = process_vm_readv(pid, &local, 1, &remote, 1, 0);
    if (got < 0) {
        fprintf(stderr, "[diag] %s.%03ld cap=%s status=%s cmd=0x%x arg=0x%lx read_errno=%d (%s)\n",
                tbuf, ms, cap, st, cmd, arg, errno, strerror(errno));
        return;
    }
    fprintf(stderr, "[diag] %s.%03ld cap=%s status=%s cmd=0x%x len=%zd hex=",
            tbuf, ms, cap, st, cmd, got);
    for (ssize_t i = 0; i < got; i++) fprintf(stderr, "%02x", buf[i]);
    fprintf(stderr, "\n");
}
#endif







// ---------- status 回写 ----------
static int write_all(int fd, const char *buf, size_t n) {
    size_t done = 0;
    while (done < n) {
        ssize_t w = write(fd, buf + done, n - done);
        if (w < 0) {
            if (errno == EINTR) continue;
            return -1;
        }
        if (w == 0) return -1;
        done += (size_t)w;
    }
    return 0;
}

static void json_escape(const char *in, char *out, size_t cap) {
    size_t o = 0;
    if (cap == 0) return;
    for (; *in != 0 && o + 7 < cap; in++) {
        unsigned char c = (unsigned char)*in;
        if (c == '"' || c == '\\') {
            out[o++] = '\\';
            out[o++] = (char)c;
        } else if (c == '\n') {
            out[o++] = '\\'; out[o++] = 'n';
        } else if (c == '\r') {
            out[o++] = '\\'; out[o++] = 'r';
        } else if (c == '\t') {
            out[o++] = '\\'; out[o++] = 't';
        } else if (c < 0x20) {
            int n = snprintf(out + o, cap - o, "\\u%04x", c);
            if (n <= 0) break;
            o += (size_t)n;
        } else {
            out[o++] = (char)c;
        }
    }
    out[o] = 0;
}

static void write_status(void) {
    int nstages, mode, last_type, attached, threads, apply_ok, err, intercept_ok, stages_on_local;
    int work_on;
    long long last_ok_ts;
    pthread_mutex_lock(&g_lock);
    nstages = stages_n;
    mode = mode_code;
    last_type = g_last_type;
    attached = g_attached ? 1 : 0;
    threads = g_threads;
    apply_ok = g_apply_ok ? 1 : 0;
    err = g_apply_errno;
    intercept_ok = g_intercept_ok ? 1 : 0;
    stages_on_local = stages_on;
    work_on = work_mode_on;
    last_ok_ts = g_last_ok_ts;
    pthread_mutex_unlock(&g_lock);
    // 当前协议：-1=还没成功下发过，0=312 字节，1=304 字节；只在 g_apply_lock 内改写。
    int proto_v6, power;
    pthread_mutex_lock(&g_apply_lock);
    proto_v6 = g_proto_v6;
    power = g_power_state;
    pthread_mutex_unlock(&g_apply_lock);
    const char *proto = proto_v6 < 0 ? "unknown" : (proto_v6 == 0 ? "312" : "304");
    const char *sc = mode == 11 ? "off" : ((!work_on && nstages > 0 && stages_on_local) ? "stages" : "idle");
    char fw_esc[256];
    json_escape(g_fw, fw_esc, sizeof(fw_esc));
    char tmp[512];
    snprintf(tmp, sizeof(tmp), "%s/.halo_status.tmp", ST_DIR);
    long long now_epoch = (long long)time(NULL) * 1000LL;
    char buf[1024];
    int n = snprintf(buf, sizeof(buf),
                     "{\"scene\":\"%s\",\"mode\":%d,\"type\":%d,\"stages\":%d,\"attached\":%d,\"intercept_ok\":%d,\"threads\":%d,\"apply_ok\":%d,\"power\":%d,\"errno\":%d,\"pid\":%d,\"fw\":\"%s\",\"last_ok\":%lld,\"ts\":%lld,\"hook_version\":\"%s\",\"proto\":\"%s\"}\n",
                     sc, mode, last_type, nstages, attached, intercept_ok, threads,
                     apply_ok, power, err, (int)getpid(), fw_esc, last_ok_ts, now_epoch,
                     HALO_VERSION, proto);
    int fd = open(tmp, O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC | O_NOFOLLOW, 0644);
    if (fd < 0) goto fail;
    if (n <= 0 || n >= (int)sizeof(buf) || write_all(fd, buf, (size_t)n) != 0) {
        close(fd);
        unlink(tmp);
        goto fail;
    }
    if (fsync(fd) != 0) {
        close(fd);
        unlink(tmp);
        goto fail;
    }
    if (close(fd) != 0) {
        unlink(tmp);
        goto fail;
    }
    if (rename(tmp, ST_PATH) != 0) {
        unlink(tmp);
        goto fail;
    }
    return;
fail:
    {
        int e = errno;
        static long long last_status_err = 0;
        static int status_err_count = 0;
        long long t = now_ms();
        if (status_err_count < 8 || t - last_status_err >= 60000) {
            status_err_count++;
            last_status_err = t;
            fprintf(stderr, "[status] write %s failed errno=%d (%s)\n",
                    ST_PATH, e, strerror(e));
        }
        errno = e;
    }
}

// ---------- 充电状态机 ----------
static const charge_effect *charge_slot_effect_locked(int slot) {
    if (slot == CHARGE_FULL_SLOT) {
        return g_charge_full_valid ? &g_charge_full : NULL;
    }
    if (slot >= 0 && slot < MAX_CHARGE_RULES && g_charge_rules[slot].valid) {
        return &g_charge_rules[slot].effect;
    }
    return NULL;
}

static int charge_stage_list_active(const charge_effect *ce) {
    return ce && ce->mode != 11 && !ce->work_mode_on &&
           ce->stages_n > 0 && ce->stages_on;
}

// 只读电池节点，不改任何系统状态。plugged 同时参考 online 节点和 status；
// 100% 插着电时 status 可能是 Full，不能只看 Charging。
static int read_battery_charge_state(int *plugged, int *capacity) {
    char buf[64];
    if (read_small("/sys/class/power_supply/battery/capacity", buf, sizeof(buf)) != 0) {
        return -1;
    }
    errno = 0;
    char *end = NULL;
    long c = strtol(buf, &end, 10);
    if (errno != 0 || end == buf || *end != 0 || c < 0 || c > 100) return -1;
    int p = 0;
    static const char *online_paths[] = {
        "/sys/class/power_supply/usb/online",
        "/sys/class/power_supply/ac/online",
        "/sys/class/power_supply/wireless/online",
        "/sys/class/power_supply/battery/online",
    };
    for (size_t i = 0; i < sizeof(online_paths) / sizeof(online_paths[0]); i++) {
        if (read_small(online_paths[i], buf, sizeof(buf)) == 0 && atoi(buf) > 0) {
            p = 1;
            break;
        }
    }
    if (read_small("/sys/class/power_supply/battery/status", buf, sizeof(buf)) == 0) {
        if (!strcmp(buf, "Charging") || !strcmp(buf, "Full") ||
            !strcmp(buf, "Not charging")) {
            p = 1;
        }
    }
    *plugged = p;
    *capacity = (int)c;
    return 0;
}

// 通用多段推进；原普通多段和充电多段共用，避免两套计时行为漂移。
static int advance_stage_list(const stage_item *stages, int n, int loop,
                              int *idx, long long *at, long long now) {
    if (!stages || n <= 0) {
        *at = 0;
        return 0;
    }
    if (*idx < 0 || *idx >= n) *idx = 0;
    if (!*at || now < *at) *at = now;
    if (now - *at < stages[*idx].ms) return 0;
    if (loop) {
        long long cycle = 0;
        for (int i = 0; i < n; i++) cycle += stages[i].ms;
        if (cycle <= 0) return 0;
        *at += ((now - *at) / cycle) * cycle;
    }
    int start = *idx;
    while (now - *at >= stages[*idx].ms) {
        if (!loop && *idx + 1 == n) {
            *at = now;
            break;
        }
        *at += stages[*idx].ms;
        *idx = (*idx + 1) % n;
    }
    return start != *idx;
}

static long long charge_full_duration_ms(const charge_effect *ce) {
    if (!ce) return 0;
    if (charge_stage_list_active(ce)) {
        long long sum = 0;
        for (int i = 0; i < ce->stages_n; i++) sum += ce->stages[i].ms;
        if (sum < 500) sum = 500;
        if (sum > 600000) sum = 600000;
        return sum;
    }
    // 与官方充满段一致：不是常亮，默认播一次约 10 秒后回到普通灯效。
    return 10000;
}

// 执行器自己按电池状态选择充电效果。返回值表示调用方需要强制重发。
static int charge_update_locked(int plugged, int capacity, long long now) {
    int force = 0;
    int active = g_charge_enabled && g_charge_configured && plugged && capacity >= 0;
    int was_active = atomic_load(&g_charge_active);
    if (!active) {
        if (was_active) {
            fprintf(stderr, "[charge] inactive cap=%d plugged=%d\n", capacity, plugged);
        }
        if (was_active || g_charge_effect >= 0) {
            g_charge_effect = -1;
            g_charge_stage_idx = 0;
            g_charge_stage_at = 0;
            force = 1;
        }
        atomic_store(&g_charge_active, 0);
        g_charge_full_played = 0;
        g_charge_full_until = 0;
        g_charge_full_started = 0;
        return force;
    }
    atomic_store(&g_charge_active, 1);
    if (!was_active) {
        fprintf(stderr, "[charge] active cap=%d plugged=%d\n", capacity, plugged);
        force = 1;
    }
    if (capacity < 100) g_charge_full_played = 0;

    int desired = -1;
    if (capacity == 100 && g_charge_full_valid) {
        if (!g_charge_full_played) {
            g_charge_full_played = 1;
            desired = CHARGE_FULL_SLOT;
            g_charge_full_started = now;
            g_charge_full_until = now + charge_full_duration_ms(&g_charge_full);
            g_charge_stage_idx = 0;
            g_charge_stage_at = 0;
            fprintf(stderr, "[charge] full start duration_ms=%lld\n",
                    g_charge_full_until - now);
            force = 1;
        } else if (g_charge_effect == CHARGE_FULL_SLOT) {
            if (now >= g_charge_full_until) {
                desired = -1;
                fprintf(stderr, "[charge] full end\n");
                force = 1;
            } else {
                desired = CHARGE_FULL_SLOT;
            }
        } else {
            desired = -1;
        }
    } else if (capacity >= 0) {
        for (int i = 0; i < g_charge_count; i++) {
            const charge_rule *r = &g_charge_rules[i];
            if (r->valid && capacity >= r->start && capacity <= r->end) {
                desired = i;
                break;
            }
        }
    } else {
        desired = g_charge_effect;
    }
    if (desired != g_charge_effect) {
        fprintf(stderr, "[charge] cap=%d effect=%d\n", capacity, desired);
        g_charge_effect = desired;
        g_charge_stage_idx = 0;
        g_charge_stage_at = 0;
        force = 1;
    }
    return force;
}

static int advance_charge_stage_locked(long long now) {
    if (g_charge_effect < 0) return 0;
    const charge_effect *ce = charge_slot_effect_locked(g_charge_effect);
    if (!ce || !charge_stage_list_active(ce)) {
        g_charge_stage_at = 0;
        return 0;
    }
    // 充满效果只播一轮：即使快照里 stage_loop 为真，也不允许满电后无限循环。
    int loop = (g_charge_effect == CHARGE_FULL_SLOT) ? 0 : ce->stage_loop;
    return advance_stage_list(ce->stages, ce->stages_n, loop,
                              &g_charge_stage_idx, &g_charge_stage_at, now);
}

// ---------- 生效效果 ----------
typedef struct {
    int mode;
    uint32_t colors[4];
    int bright[4];
    int amp;
    int period;
    int u18_ms;
    int work_mode_on;
    int work_mode;
    int work_timing_on;
    int work_timing[4][5];
    int lamp_off_mask;
} effect_cfg;

typedef struct {
    int type;
    uint32_t colors[4];
    int q8;
    int tl[4][4];
    int ul[4];
    int tt;
    int repeat;
} effect_packet;

/*
 * 官方 JsonLightEffect 的 marquee 图案。数值逐项移植自 vivo_light_service
 * 的 ILightCreator.marqueePoints / marqueeOffsets，单位与 JSON periodTime 相同。
 * subtype: 0 追逐 1 双闪 2 呼吸 3 方波 4 彗星 5 交替
 */
static void marquee_shape(int subtype, int p, int tl[4][4], int ul[4]) {
    memset(tl, 0, sizeof(int) * 16);
    memset(ul, 0, sizeof(int) * 4);
    if (subtype == 1) {
        int a = p / 7;
        int b = (p * 3) / 14;
        int d = p / 2;
        int even[4] = {a, b, a, d};
        int odd[4] = {a, b, a, 0};
        memcpy(tl[0], even, sizeof(even));
        memcpy(tl[1], odd, sizeof(odd));
        memcpy(tl[2], even, sizeof(even));
        memcpy(tl[3], odd, sizeof(odd));
        ul[0] = 0;
        ul[1] = p / 2;
        ul[2] = 0;
        ul[3] = p / 2;
        return;
    }
    if (subtype == 2) {
        int stage[4] = {(p * 32) / 100, (p * 15) / 100,
                        (p * 32) / 100, (p * 21) / 100};
        for (int i = 0; i < 4; i++) memcpy(tl[i], stage, sizeof(stage));
        return;
    }
    if (subtype == 3) {
        int stage[4] = {20, p / 2, 20, p / 2};
        for (int i = 0; i < 4; i++) memcpy(tl[i], stage, sizeof(stage));
        return;
    }
    if (subtype == 4) {
        int stage[4] = {(p * 4) / 100, (p * 6) / 100,
                        (p * 32) / 100, (p * 58) / 100};
        for (int i = 0; i < 4; i++) memcpy(tl[i], stage, sizeof(stage));
        return;
    }
    // subtype 0（追逐）和 5（交替）的 points 同属默认分支，offsets 不同。
    int q1 = p / 4;
    int q2 = p / 2;
    int q3 = (p * 3) / 4;
    int s0[4] = {0, q1, 0, q3};
    int s1[4] = {0, q1, 0, q2};
    int s2[4] = {0, q1, 0, q1};
    int s3[4] = {0, q1, 0, 0};
    memcpy(tl[0], s0, sizeof(s0));
    memcpy(tl[1], s1, sizeof(s1));
    memcpy(tl[2], s2, sizeof(s2));
    memcpy(tl[3], s3, sizeof(s3));
    if (subtype == 0) {
        ul[0] = 0;
        ul[1] = q1;
        ul[2] = q2;
        ul[3] = q3;
    }
    // subtype 5 以及未知值时 offsets 全 0（官方 marqueeOffsets 的 >=2 分支）。
}

// 自研图案（22–31）：每颗灯四个阶段的时长 = 亮度包络的 rise / hold / fall / close，
// 再用逐灯 offset 错开相位。百分比之和按 100 计，p 为整轮周期。
static void self_shape(int mode, int p, int tl[4][4], int ul[4]) {
    memset(tl, 0, sizeof(int) * 16);
    memset(ul, 0, sizeof(int) * 4);
    int st[4];
    if (mode == 30 || mode == 31) {
        // 每颗灯包络不同：风铃（零散轻响）/ 阶梯（逐灯加宽）
        static const int firefly[4][4] = {
                {3, 5, 10, 82}, {5, 4, 14, 77}, {4, 6, 12, 78}, {6, 3, 16, 75}
        };
        static const int stair[4][4] = {
                {4, 8, 4, 84}, {8, 16, 8, 68}, {12, 24, 12, 52}, {16, 32, 16, 36}
        };
        const int (*tbl)[4] = (mode == 30) ? firefly : stair;
        int offs30[4] = {0, (p * 2) / 7, (p * 4) / 7, (p * 5) / 7};
        int offs31[4] = {0, p / 4, p / 2, (p * 3) / 4};
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) st[j] = (p * tbl[i][j]) / 100;
            memcpy(tl[i], st, sizeof(st));
            ul[i] = (mode == 30) ? offs30[i] : offs31[i];
        }
        return;
    }
    int r = 0, h = 0, f = 0, c = 0;
    switch (mode) {
        case 22: r = 6;  h = 6;  f = 12; c = 76; break; // 涟漪
        case 23: r = 2;  h = 2;  f = 4;  c = 92; break; // 萤火
        case 24: r = 35; h = 10; f = 35; c = 20; break; // 极光
        case 25: r = 10; h = 10; f = 10; c = 70; break; // 星环
        case 26: r = 15; h = 50; f = 25; c = 10; break; // 月相
        case 27: r = 12; h = 4;  f = 28; c = 56; break; // 旋涡
        case 28: r = 40; h = 0;  f = 40; c = 20; break; // 浪涌
        case 29: r = 5;  h = 10; f = 5;  c = 80; break; // 幻影
        default: r = 15; h = 15; f = 20; c = 50; break;
    }
    for (int j = 0; j < 4; j++) st[j] = (p * (j == 0 ? r : j == 1 ? h : j == 2 ? f : c)) / 100;
    for (int i = 0; i < 4; i++) memcpy(tl[i], st, sizeof(st));
    if (mode == 25) {
        // 星环：0/2 灯与 1/3 灯分成两组交替。
        ul[0] = 0; ul[1] = p / 2; ul[2] = 0; ul[3] = p / 2;
    } else if (mode == 29) {
        // 幻影：两组短脉冲错开，形成回声。
        ul[0] = 0; ul[1] = p / 8; ul[2] = p / 2; ul[3] = (p * 5) / 8;
    } else if (mode == 23) {
        // 萤火：不规则短闪点位。
        ul[0] = 0; ul[1] = (p * 3) / 8; ul[2] = (p * 5) / 8; ul[3] = (p * 7) / 8;
    } else if (mode == 22 || mode == 24) {
        ul[0] = 0; ul[1] = p / 8; ul[2] = p / 4; ul[3] = (p * 3) / 8;
    } else if (mode == 26 || mode == 28) {
        ul[0] = 0; ul[1] = p / 4; ul[2] = p / 2; ul[3] = (p * 3) / 4;
    } else if (mode == 27) {
        // 旋涡：与涟漪反向传播。
        ul[0] = 0; ul[1] = (p * 3) / 4; ul[2] = p / 2; ul[3] = p / 4;
    } else {
        for (int i = 0; i < 4; i++) ul[i] = (p * i) / 4;
    }
}

static void custom_user_shape(int slot, int p, int tl[4][4], int ul[4]) {
    memset(tl, 0, sizeof(int) * 16);
    memset(ul, 0, sizeof(int) * 4);
    if (slot < 0 || slot >= CUSTOM_FX_MAX || !custom_fx_on[slot]) return;
    for (int i = 0; i < 4; i++) {
        int sum = 0;
        for (int j = 0; j < 4; j++) sum += custom_fx[slot][i][j];
        if (sum <= 0) continue;
        for (int j = 0; j < 4; j++) {
            tl[i][j] = (p * custom_fx[slot][i][j]) / sum;
        }
        int off = custom_fx[slot][i][4];
        if (off < 0) off = 0;
        if (off > 100) off = 100;
        ul[i] = (p * off) / 100;
    }
}

static void alert_user_shape(int p, int tl[4][4], int ul[4]);

static int strict_fields(char *buf, char sep, char **out, int max);
static int parse_num_field(const char *s, int base, long min, long max, long *out);

// 旧 Type 2/3/5 合并到 1/4/6；旧 UI 的 0x7FFFFFFF 是“无限”占位，迁成 0（持续）。
// 其它大数按驱动真正收下的宽度折算：呼吸最多 255，跑马/流光只取低 8 位。
static void normalize_custom_plus(int *type, int *tt) {
    if (*type == 2) {
        *type = 1;
    } else if (*type == 3) {
        *type = 4;
        *tt = 0;
    } else if (*type == 5) {
        *type = 6;
        *tt = 0;
    }
    if (*type == 0) {
        *tt = 0;
    } else if (*type == 1) {
        if (*tt == 0x7FFFFFFF) *tt = 0;
        else if (*tt > 255) *tt = 255;
    } else if (*type == 4 || *type == 6) {
        if (*tt == 0x7FFFFFFF) *tt = 0;
        else *tt &= 0xFF;
    }
}

// App 写 custom_plus_<slot>：7 行，分号分隔。
// 行0=type,tt,legacyRepeat,offmask；行1=4个颜色(8位十六进制)；行2=4灯亮度(0–100)；
// 行3–6=每灯 t1,t2,t3,t4,offset（毫秒，0–60000）。
// legacyRepeat 是旧 App 的「循环次数」：312 包 +292 实际是 fallback 配置 id，
// 只有 -1 走正常 Type 分发，所以只兼容读取旧范围，丢弃不用，永远下发 -1。
static int parse_custom_plus(const char *s, custom_plus_cfg *out) {
    char buf[512];
    if (!s || !*s || strlen(s) >= sizeof(buf)) return 0;
    memset(out, 0, sizeof(*out));
    snprintf(buf, sizeof(buf), "%s", s);
    size_t len = strlen(buf);
    while (len > 0 && buf[len - 1] == ';') buf[--len] = 0;
    char *rows[8];
    if (strict_fields(buf, ';', rows, 8) != 7) return 0;
    {
        char *f[5];
        if (strict_fields(rows[0], ',', f, 5) != 4) return 0;
        long v0, v1, v2, v3;
        if (parse_num_field(f[0], 10, 0, 6, &v0) != 0 ||
            parse_num_field(f[1], 10, 0, 0x7FFFFFFFL, &v1) != 0 ||
            parse_num_field(f[2], 10, -1, 999, &v2) != 0 ||
            parse_num_field(f[3], 10, 0, 15, &v3) != 0) return 0;
        int ptype = (int)v0;
        int ptt = (int)v1;
        normalize_custom_plus(&ptype, &ptt);
        out->type = ptype;
        out->tt = ptt;
        out->off_mask = (int)v3;
        (void)v2; // 旧「循环次数」只做兼容校验，不再进入下发包
    }
    {
        char *f[5];
        if (strict_fields(rows[1], ',', f, 5) != 4) return 0;
        for (int i = 0; i < 4; i++) {
            long v;
            if (parse_num_field(f[i], 16, 0, 0xFFFFFFFFL, &v) != 0) return 0;
            out->colors[i] = (uint32_t)v;
        }
    }
    {
        char *f[5];
        if (strict_fields(rows[2], ',', f, 5) != 4) return 0;
        for (int i = 0; i < 4; i++) {
            long v;
            if (parse_num_field(f[i], 10, 0, 100, &v) != 0) return 0;
            out->bright[i] = (int)v;
        }
    }
    for (int lamp = 0; lamp < 4; lamp++) {
        char *f[6];
        if (strict_fields(rows[3 + lamp], ',', f, 6) != 5) return 0;
        for (int j = 0; j < 4; j++) {
            long v;
            if (parse_num_field(f[j], 10, 0, 60000, &v) != 0) return 0;
            out->tl[lamp][j] = (int)v;
        }
        long off;
        if (parse_num_field(f[4], 10, 0, 60000, &off) != 0) return 0;
        out->ul[lamp] = (int)off;
    }
    return 1;
}

// 把配置归一化成真正会进入 312/304 包的字段；指纹也用它，避免无关参数触发重复 SET。
static void prepare_effect(const effect_cfg *cfg, effect_packet *out) {
    memset(out, 0, sizeof(*out));
    int mode = cfg->mode;
    int plus_slot = (mode >= CUSTOM_PLUS_START &&
                     mode < CUSTOM_PLUS_START + CUSTOM_PLUS_MAX &&
                     custom_plus_on[mode - CUSTOM_PLUS_START])
            ? mode - CUSTOM_PLUS_START : -1;
    // 应用 App 亮度/幅度（0 表示不缩放，沿用 v14 语义）；Plus 用自己的四灯颜色/亮度/关闭。
    uint32_t c[4];
    int src_bright[4];
    int src_mask;
    if (plus_slot >= 0) {
        memcpy(c, custom_plus[plus_slot].colors, sizeof(c));
        memcpy(src_bright, custom_plus[plus_slot].bright, sizeof(src_bright));
        src_mask = custom_plus[plus_slot].off_mask;
    } else {
        memcpy(c, cfg->colors, sizeof(c));
        memcpy(src_bright, cfg->bright, sizeof(src_bright));
        src_mask = cfg->lamp_off_mask;
    }
    for (int i = 0; i < 4; i++) {
        if (src_mask & (1 << i)) { c[i] = 0; continue; }
        uint32_t v = c[i];
        if (plus_slot >= 0) {
            int pb = src_bright[i];
            if (pb > 100) pb = 100;
            if (pb <= 0) { c[i] = 0; continue; }
            v = scale_a(v, pb);
            if (v && cfg->amp < 100) v = scale_a(v, cfg->amp);
            c[i] = v;
            continue;
        }
        if (v && src_bright[i] > 0) v = scale_a(v, src_bright[i]);
        if (v && cfg->amp < 100) v = scale_a(v, cfg->amp);
        c[i] = v;
    }
    if (plus_slot >= 0) {
        const custom_plus_cfg *px = &custom_plus[plus_slot];
        int ptype = px->type;
        if (ptype < 0) ptype = 0;
        if (ptype > 6) ptype = 6;
        int ptt = px->tt;
        if (ptt < 0) ptt = 0;
        int ptype_norm = ptype;
        normalize_custom_plus(&ptype_norm, &ptt);
        ptype = ptype_norm;
        out->type = ptype;
        out->q8 = 0;
        out->tt = ptt;
        out->repeat = -1;
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                int tv = px->tl[i][j];
                if (tv < 0) tv = 0;
                if (tv > 60000) tv = 60000;
                out->tl[i][j] = tv;
            }
            int ov = px->ul[i];
            if (ov < 0) ov = 0;
            if (ov > 60000) ov = 60000;
            out->ul[i] = ov;
        }
        memcpy(out->colors, c, sizeof(c));
        return;
    }
    // RGB 通道原样下发（最高 255）。历史上压到 200 的原因（255 会被芯片压暗）
    // 没有实测亮度依据；当时极暗是时间参数误用了 Q8 编码，不是通道溢出。
    // 旧数据兼容：2（旧心跳）、15（重复呼吸）、19（重复心跳）已从 App 删除，
    // 一律按 1（官方同款呼吸）播放；新 App 写盘前已经迁移成 1。
    if (mode == 2 || mode == 15 || mode == 19) mode = 1;
    int custom_slot = (mode >= CUSTOM_FX_START &&
                       mode < CUSTOM_FX_START + CUSTOM_FX_MAX &&
                       custom_fx_on[mode - CUSTOM_FX_START])
            ? mode - CUSTOM_FX_START : -1;
    int type = 3;
    // 0 = 持续循环（官方系统把“结束时间为 0”当无限记录）；普通预设也默认持续。
    int tt = 0;
    int tz[4] = { 0, 0, 0, 0 };
    int tzl[4][4];
    int tzl_off[4];
    int use_lamp = 0;
    memset(tzl, 0, sizeof(tzl));
    memset(tzl_off, 0, sizeof(tzl_off));
    if (mode == 100 && g_alert.active && g_alert.shape_valid) {
        int p = cfg->period >= 300 ? cfg->period : 2000;
        alert_user_shape(p, tzl, tzl_off);
        type = 4;
        use_lamp = 1;
        tt = 0;
    } else if (custom_slot >= 0) {
        // 用户自制光效：四段包络 + 逐灯相位，全部由 prefs 里的 custom_fx_<slot> 定义。
        int p = cfg->period >= 300 ? cfg->period : 2000;
        custom_user_shape(custom_slot, p, tzl, tzl_off);
        type = 4;
        use_lamp = 1;
        if (!g_alert.active && custom_fx_duration[custom_slot] > 0) {
            long cycles = ((long) custom_fx_duration[custom_slot] + p - 1) / p;
            if (cycles < 1) cycles = 1;
            if (cycles > 255) cycles = 255;
            tt = (int) cycles;
        }
    } else if (mode == 0 || mode == 7) {
        // 常亮：type 0 单次下发（实测可长时间保持）
        type = 0;
        tz[0] = 1000; tz[1] = 0; tz[2] = 1000; tz[3] = 0;
    } else if (mode == 5 || mode == 6 || mode == 10) {
        // 流光/跑马：官方实测 type 5 + t=(0,period,0,0) + totalTime=0
        int pp = cfg->period >= 300 ? cfg->period : 5000;
        type = 5;
        tt = 0;
        tz[0] = 0; tz[1] = pp; tz[2] = 0; tz[3] = 0;
    } else if (mode == 1 || (mode >= 12 && mode <= 31)) {
        // 1 呼吸 + 12/13/14/16/17/18 的官方同款光效：点位/偏移逐项照抄官方参数表，
        // 但由本执行器直接走 312/304，不调用 Binder/startLightJson；
        // 20/21 与 22–31 是自研图案，由 self_shape 生成逐灯包络和相位。
        int p = cfg->period >= 300 ? cfg->period : 2000;
        if (mode == 12) {
            // 官方 strobe：FlowingSegment，LightSingle stages=[0,period,0,0]。
            type = 6;
            for (int i = 0; i < 4; i++) {
                tzl[i][0] = 0; tzl[i][1] = p; tzl[i][2] = 0; tzl[i][3] = 0;
                tzl_off[i] = 0;
            }
        } else if (mode >= 22) {
            self_shape(mode, p, tzl, tzl_off);
            type = 4;
        } else {
            int sub;
            switch (mode) {
                case 1: sub = 2; break;
                case 13: sub = 0; break;
                case 14: sub = 1; break;
                case 16: sub = 3; break;
                case 17: sub = 4; break;
                case 18: sub = 5; break;
                case 20: sub = 2; break;
                default: sub = 0; break; // 21 星火：自研组合不再用彗星
            }
            marquee_shape(sub, p, tzl, tzl_off);
            if (mode == 20 || mode == 21) {
                // 自研：四个灯位依次错开四分之一周期。
                tzl_off[0] = 0;
                tzl_off[1] = p / 4;
                tzl_off[2] = p / 2;
                tzl_off[3] = (p * 3) / 4;
            }
            type = 4;
        }
        use_lamp = 1;
    } else {
        // 脉冲/闪烁：type 3 marquee 四段等分（四色渐变）
        int p = cfg->period >= 300 ? cfg->period : 2000;
        if (mode == 3) p = 900;
        else if (mode == 4) p = 500;
        type = 3;
        tz[0] = p / 4; tz[1] = p / 4; tz[2] = p / 4; tz[3] = p / 4;
    }
    // 只选底层灯效类型时沿用原时间模板；该类型或分段配了逐灯时序则用它，
    // 持续效果的控制值用 0。
    int custom = cfg->work_timing_on;
    for (int i = 0; i < 4; i++) {
        for (int j = 0; j < 4; j++)
            out->tl[i][j] = custom ? cfg->work_timing[i][j]
                    : (use_lamp ? tzl[i][j] : tz[j]);
        out->ul[i] = custom ? cfg->work_timing[i][4]
                : (use_lamp ? tzl_off[i] : cfg->u18_ms);
    }
    // Type 7/8 在驱动里是空操作（不写寄存器），9/10 同样不可用；只接受 0–6，
    // 旧配置里残留的越界 work_mode 不再覆盖成空操作，退回当前预设类型。
    if (cfg->work_mode_on && cfg->work_mode >= 0 && cfg->work_mode <= 6)
        type = cfg->work_mode;
    if (custom) tt = 0;
    out->type = type;
    out->q8 = 0;
    out->tt = tt;
    out->repeat = -1;
    memcpy(out->colors, c, sizeof(c));
}

static int apply_light(const effect_cfg *cfg, int *last_type) {
    if (cfg->mode == 11) {
        uint32_t z[4] = { 0, 0, 0, 0 };
        int tl[4][4] = {{0}};
        int ul[4] = { 0, 0, 0, 0 };
        *last_type = 0;
        (void)send_packet(0, z, 0, tl, ul, 0, -1);
        int s = -1;
        if (g_fd >= 0) {
            s = ioctl(g_fd, CMD_STOP, NULL);
            if (s != 0) {
                int e = errno;
                if (e == EBADF || e == ENODEV || e == ENXIO) {
                    close(g_fd);
                    g_fd = -1;
                }
                errno = e;
            }
        }
        // 关闭态必须确认 STOP 成功；只发黑帧但 STOP 失败时保留 owned 标记，
        // 让 watcher/下次停止继续补发 STOP，不能假装已经归还系统。
        if (s == 0) return 0;
        return -1;
    }
    effect_packet pkt;
    prepare_effect(cfg, &pkt);
    *last_type = pkt.type;
    return send_packet(pkt.type, pkt.colors, pkt.q8, pkt.tl, pkt.ul, pkt.tt, pkt.repeat);
}

static void effect_fingerprint(const effect_cfg *cfg, char *buf, size_t cap) {
    effect_packet pkt;
    prepare_effect(cfg, &pkt);
    int off = snprintf(buf, cap, "t=%d|q=%d|c=%08X%08X%08X%08X|tt=%d|r=%d",
                       pkt.type, pkt.q8, pkt.colors[0], pkt.colors[1],
                       pkt.colors[2], pkt.colors[3], pkt.tt, pkt.repeat);
    for (int i = 0; i < 4 && off > 0 && off < (int)cap; i++) {
        int n = snprintf(buf + off, cap - (size_t)off, "|%d,%d,%d,%d,%d",
                         pkt.tl[i][0], pkt.tl[i][1], pkt.tl[i][2], pkt.tl[i][3], pkt.ul[i]);
        if (n < 0) break;
        off += n;
    }
}

static void apply_effective(const char *why) {
    pthread_mutex_lock(&g_apply_lock);

    effect_cfg cfg;
    memset(&cfg, 0, sizeof(cfg));
    const char *tag = "base";
    pthread_mutex_lock(&g_lock);
    cfg.mode = mode_code;
    memcpy(cfg.colors, cols, sizeof(cfg.colors));
    cfg.period = speed_ms >= 300 ? speed_ms : 2000;

    // 顶部光环开关关掉（mode=11）就全灭；多段总开关关掉时也不覆盖。
    // 底层灯效覆盖时忽略多段，保留基础效果的颜色/时序模板。
    int stage_active = 0;
    if (mode_code != 11 && !work_mode_on && stages_n > 0 && stages_on) {
        if (g_stage_idx >= stages_n) g_stage_idx = 0;
        const stage_item *si = &g_stages[g_stage_idx];
        stage_active = 1;
        cfg.mode = si->kind == STAGE_PRESET ? si->value : 0;
        memcpy(cfg.colors, si->colors, sizeof(cfg.colors));
        cfg.work_mode_on = si->kind == STAGE_WORKMODE ? 1 : 0;
        cfg.work_mode = si->kind == STAGE_WORKMODE ? si->value : 0;
        cfg.work_timing_on = 0;
        if (si->kind == STAGE_WORKMODE ||
            (si->kind == STAGE_PRESET && si->timing_on && si->value != 11)) {
            cfg.work_timing_on = 1;
            memcpy(cfg.work_timing, si->timing, sizeof(cfg.work_timing));
        }
        tag = "stage";
    }
    memcpy(cfg.bright, bright, sizeof(cfg.bright));
    cfg.amp = amp;
    cfg.u18_ms = u18_ms;
    cfg.lamp_off_mask = g_lamp_off_mask;
    if (!stage_active) {
        cfg.work_mode_on = work_mode_on;
        cfg.work_mode = work_mode;
        cfg.work_timing_on = work_timing_on;
        memcpy(cfg.work_timing, work_timing, sizeof(cfg.work_timing));
    }
    // 充电自定义效果：生效时完全替换普通效果，普通多段/底层类型都不再参与。
    int charge_slot = atomic_load(&g_charge_active) ? g_charge_effect : -1;
    const charge_effect *ce = charge_slot >= 0
            ? charge_slot_effect_locked(charge_slot) : NULL;
    if (ce) {
        cfg.mode = ce->mode;
        memcpy(cfg.colors, ce->colors, sizeof(cfg.colors));
        memcpy(cfg.bright, ce->bright, sizeof(cfg.bright));
        cfg.amp = ce->amp;
        cfg.period = ce->period >= 300 ? ce->period : 2000;
        cfg.u18_ms = ce->u18_ms;
        cfg.lamp_off_mask = ce->lamp_off_mask;
        cfg.work_mode_on = ce->work_mode_on;
        cfg.work_mode = ce->work_mode;
        cfg.work_timing_on = ce->work_timing_on;
        memcpy(cfg.work_timing, ce->work_timing, sizeof(cfg.work_timing));
        tag = charge_slot == CHARGE_FULL_SLOT ? "charge-full" : "charge";
        if (charge_stage_list_active(ce)) {
            int cidx = g_charge_stage_idx;
            if (cidx < 0 || cidx >= ce->stages_n) cidx = 0;
            const stage_item *si = &ce->stages[cidx];
            cfg.mode = si->kind == STAGE_PRESET ? si->value : 0;
            memcpy(cfg.colors, si->colors, sizeof(cfg.colors));
            cfg.work_mode_on = si->kind == STAGE_WORKMODE ? 1 : 0;
            cfg.work_mode = si->kind == STAGE_WORKMODE ? si->value : 0;
            cfg.work_timing_on = 0;
            if (si->kind == STAGE_WORKMODE ||
                (si->kind == STAGE_PRESET && si->timing_on && si->value != 11)) {
                cfg.work_timing_on = 1;
                memcpy(cfg.work_timing, si->timing, sizeof(cfg.work_timing));
            }
            tag = charge_slot == CHARGE_FULL_SLOT
                    ? "charge-full-stage" : "charge-stage";
        }
    }
    if (cfg.mode >= CUSTOM_FX_START && cfg.mode < CUSTOM_FX_START + CUSTOM_FX_MAX) {
        int cs = cfg.mode - CUSTOM_FX_START;
        if (cs >= 0 && cs < CUSTOM_FX_MAX && custom_fx_on[cs]) {
            if (custom_fx_speed[cs] >= 100) {
                cfg.period = custom_fx_speed[cs] > 3000 ? 3000 : custom_fx_speed[cs];
            }
            if (custom_fx_bright[cs] > 0) {
                int bb = custom_fx_bright[cs] > 100 ? 100 : custom_fx_bright[cs];
                for (int i = 0; i < 4; i++) cfg.bright[i] = bb;
            }
            cfg.amp = 100;
        }
    }
    if (g_alert.active && g_alert.custom_slot >= 0) {
        cfg.mode = CUSTOM_FX_START + g_alert.custom_slot;
        cfg.period = g_alert.speed_ms >= 300 ? g_alert.speed_ms : 2000;
        for (int i = 0; i < 4; i++) cfg.bright[i] = g_alert.brightness;
        cfg.amp = 100;
        cfg.u18_ms = 0;
        cfg.lamp_off_mask = 0;
        cfg.work_mode_on = 0;
        cfg.work_mode = 0;
        cfg.work_timing_on = 0;
        tag = "alert-plus";
    } else if (g_alert.active && g_alert.shape_valid) {
        cfg.mode = 100;
        memcpy(cfg.colors, cols, sizeof(cfg.colors));
        cfg.period = g_alert.speed_ms >= 300 ? g_alert.speed_ms : 2000;
        for (int i = 0; i < 4; i++) cfg.bright[i] = g_alert.brightness;
        cfg.amp = 100;
        cfg.u18_ms = 0;
        cfg.lamp_off_mask = 0;
        cfg.work_mode_on = 0;
        cfg.work_mode = 0;
        cfg.work_timing_on = 0;
        tag = "alert-shape";
    } else if (g_alert.active && g_alert.n > 0) {
        int ai = g_alert.idx;
        if (ai < 0 || ai >= g_alert.n) ai = 0;
        const alert_item *a = &g_alert.items[ai];
        cfg.mode = alert_root_mode(a->kind);
        memcpy(cfg.colors, a->colors, sizeof(cfg.colors));
        cfg.period = a->period >= 300 ? a->period : 2000;
        for (int i = 0; i < 4; i++) {
            cfg.bright[i] = a->brightness;
        }
        cfg.amp = 100;
        cfg.u18_ms = 0;
        cfg.lamp_off_mask = 0;
        cfg.work_mode_on = 0;
        cfg.work_mode = 0;
        cfg.work_timing_on = 0;
        tag = "alert";
    }
    int previous_apply_ok = g_apply_ok;
    int force = g_force_reapply;
    g_force_reapply = 0;
    if (cfg.mode == 11 && !atomic_load(&g_may_own_light)) {
        // 启动时已经关闭，或已归还系统。无论配置、分段或连接如何变化都不发包。
        g_apply_ok = 1;
        g_apply_errno = 0;
        g_last_type = 0;
        g_eff_fp[0] = 0;
        pthread_mutex_unlock(&g_lock);
        pthread_mutex_unlock(&g_apply_lock);
        return;
    }
    pthread_mutex_unlock(&g_lock);

    char fp[512];
    if (cfg.mode == 11) {
        // 关闭态不受颜色、亮度、时序等参数影响；关闭后只下发一次 STOP，
        // 后续改设置或重新 attach 不得反复打断系统官方灯效。
        snprintf(fp, sizeof(fp), "off");
    } else {
        effect_fingerprint(&cfg, fp, sizeof(fp));
    }
    // 指纹相同也可能被外部断电；读取 effect 是安全的（绝不碰 reg）。
    int power = -1;
    if (cfg.mode != 11) {
        power = power_state_read();
        g_power_state = power;
    }
    int same = !force && previous_apply_ok && strcmp(fp, g_eff_fp) == 0;
    if (same && cfg.mode != 11 && power == 0) same = 0;
    if (same) {
        pthread_mutex_unlock(&g_apply_lock);
        return;
    }

    // 用最终生效的 mode 判断电源（关闭优先；只有多段真正接管时才用 stage）
    if (cfg.mode != 11) {
        if (!atomic_load(&g_may_own_light)) {
            owned_marker_set(1);
            atomic_store(&g_may_own_light, 1);
        }
        if (!ensure_power()) {
            int e = errno ? errno : EIO;
            static long long last_power_log = 0;
            long long t = now_ms();
            if (t - last_power_log >= 60000) {
                last_power_log = t;
                fprintf(stderr, "[apply] power not ready why=%s (will retry)\n", why);
            }
            pthread_mutex_lock(&g_lock);
            g_apply_ok = 0;
            g_apply_errno = e;
            pthread_mutex_unlock(&g_lock);
            pthread_mutex_unlock(&g_apply_lock);
            return;
        }
    }

    int last_type = 0;
    int ok = (apply_light(&cfg, &last_type) == 0);
    int apply_errno = ok ? 0 : (errno ? errno : EIO);
    int post_power = power_state_read();
    g_power_state = post_power;
    if (cfg.mode != 11 && ok && post_power == 0) {
        ok = 0;
        apply_errno = EIO;
    }
    if (cfg.mode == 11 && ok) {
        atomic_store(&g_may_own_light, 0);
        owned_marker_set(0);
    }
    pthread_mutex_lock(&g_lock);
    if (ok) {
        g_last_type = last_type;
        g_apply_ok = 1;
        g_apply_errno = 0;
        g_last_ok_ts = (long long)time(NULL) * 1000LL;
        // 只有真正下发成功才提交指纹；失败时不提交，watcher 每 2 秒重试
        snprintf(g_eff_fp, sizeof(g_eff_fp), "%s", fp);
    } else {
        g_apply_ok = 0;
        g_apply_errno = apply_errno;
    }
    pthread_mutex_unlock(&g_lock);

    if (ok) {
        // 多段每 500ms 切一次，不能每切一次都写日志；只记状态变化，并限速。
        long long t = now_ms();
        int important = strcmp(why, "stage-tick") != 0 && strcmp(why, "retry") != 0;
        int always = !strcmp(why, "boot") || !strcmp(why, "attach") ||
                     !strcmp(why, "prefs-lost");
        if (important && (always || t - g_last_apply_log >= 60000)) {
            g_last_apply_log = t;
            fprintf(stderr, "[apply] why=%s tag=%s mode=%d type=%d period=%d\n",
                    why, tag, cfg.mode, last_type, cfg.period);
        }
    } else {
        static long long last_fail_log = 0;
        long long t = now_ms();
        if (t - last_fail_log >= 60000) {
            last_fail_log = t;
            fprintf(stderr, "[apply] FAILED why=%s tag=%s mode=%d period=%d (will retry)\n",
                    why, tag, cfg.mode, cfg.period);
        }
    }
    pthread_mutex_unlock(&g_apply_lock);
}

// ---------- prefs ----------
static int load_prefs_once(void);
static int parse_num_field(const char *s, int base, long min, long max, long *out);
static const char *str_in(const char *xml, const char *name, char *out, int n) {
    char key[80];
    // SharedPreferences 的字符串是 <string name="x">value</string>
    snprintf(key, sizeof(key), "<string name=\"%s\">", name);
    const char *p = strstr(xml, key);
    if (p) {
        p += strlen(key);
        const char *e = strstr(p, "</string>");
        if (!e) return NULL;
        size_t len = (size_t)(e - p);
        if (len >= (size_t)n) return NULL;
        memcpy(out, p, len);
        out[len] = 0;
        return out;
    }
    return NULL;
}
// 只匹配真正的 <int name="x" value="N" /> 元素，且数字必须能解析完整。
// 1=有效，0=不存在，-1=存在但格式错误。
static int parse_int_elem(const char *xml, const char *name, int *out) {
    char key[64];
    int kn = snprintf(key, sizeof(key), "<int name=\"%s\" value=\"", name);
    if (kn <= 0 || kn >= (int)sizeof(key)) return -1;
    const char *p = strstr(xml, key);
    if (!p) return 0;
    p += kn;
    errno = 0;
    char *end = NULL;
    long v = strtol(p, &end, 10);
    if (errno != 0 || end == p || v < INT_MIN || v > INT_MAX) return -1;
    if (*end != '"') return -1;
    const char *q = end + 1;
    while (*q == ' ' || *q == '\t' || *q == '\r' || *q == '\n') q++;
    if (q[0] != '/' || q[1] != '>') return -1;
    *out = (int)v;
    return 1;
}
static int parse_int(const char *xml, const char *name, int def) {
    int v;
    return parse_int_elem(xml, name, &v) == 1 ? v : def;
}
// 区分“键不存在”和“值合法但为 -1”（-1 是合法的纯白颜色）。
// 1=有效，0=不存在，-1=格式错误。
static int parse_int_opt(const char *xml, const char *name, int *out) {
    return parse_int_elem(xml, name, out);
}

// 严格切分：连续/尾部空字段都保留为空串，由调用方决定是否拒绝。
static int strict_fields(char *buf, char sep, char **out, int max) {
    int n = 0;
    char *p = buf;
    for (;;) {
        if (n >= max) return -1;
        out[n++] = p;
        char *q = strchr(p, sep);
        if (!q) break;
        *q = 0;
        p = q + 1;
    }
    return n;
}

// 一灯五个数：t1,t2,t3,t4,u18，单位毫秒；字段必须完整且都在 0–60000。
static int parse_lamp_timing(const char *s, int out[5]) {
    if (!s || strlen(s) >= 128) return 0;
    char buf[128];
    snprintf(buf, sizeof(buf), "%s", s);
    char *f[6];
    if (strict_fields(buf, ',', f, 6) != 5) return 0;
    for (int i = 0; i < 5; i++) {
        long v;
        if (parse_num_field(f[i], 10, 0, 60000, &v) != 0) return 0;
        out[i] = (int)v;
    }
    return 1;
}

// App 写 work_timing_<type>：四灯用分号分隔，每灯 t1,t2,t3,t4,u18。
static int parse_work_timing(const char *s, int out[4][5]) {
    char buf[512];
    if (!s || !*s || strlen(s) >= sizeof(buf)) return 0;
    snprintf(buf, sizeof(buf), "%s", s);
    size_t len = strlen(buf);
    while (len > 0 && buf[len - 1] == ';') buf[--len] = 0;
    char *f[5];
    if (strict_fields(buf, ';', f, 5) != 4) return 0;
    for (int lamp = 0; lamp < 4; lamp++) {
        if (!parse_lamp_timing(f[lamp], out[lamp])) return 0;
    }
    return 1;
}

// App 写 custom_fx_<slot>：四灯用分号分隔，每灯 亮起%,保持%,熄灭%,等待%,相位偏移%（均 0–100）。
static int parse_custom_shape(const char *s, int out[4][5]) {
    char buf[256];
    if (!s || !*s || strlen(s) >= sizeof(buf)) return 0;
    snprintf(buf, sizeof(buf), "%s", s);
    size_t len = strlen(buf);
    while (len > 0 && buf[len - 1] == ';') buf[--len] = 0;
    char *rows[5];
    if (strict_fields(buf, ';', rows, 5) != 4) return 0;
    for (int lamp = 0; lamp < 4; lamp++) {
        char row[64];
        if (strlen(rows[lamp]) >= sizeof(row)) return 0;
        snprintf(row, sizeof(row), "%s", rows[lamp]);
        char *f[6];
        if (strict_fields(row, ',', f, 6) != 5) return 0;
        int sum = 0;
        for (int j = 0; j < 5; j++) {
            long v;
            if (parse_num_field(f[j], 10, 0, 100, &v) != 0) return 0;
            out[lamp][j] = (int)v;
            if (j < 4) sum += (int)v;
        }
        if (sum <= 0) return 0;
    }
    return 1;
}

static int is_preset_mode_value(int m) {
    return (m >= 0 && m <= 6) || m == 11 || (m >= 12 && m <= 31) ||
           (m >= CUSTOM_FX_START && m < CUSTOM_FX_START + CUSTOM_FX_MAX) ||
           (m >= CUSTOM_PLUS_START && m < CUSTOM_PLUS_START + CUSTOM_PLUS_MAX);
}

static int parse_num_field(const char *s, int base, long min, long max, long *out) {
    if (!s || !*s) return -1;
    errno = 0;
    char *end = NULL;
    long v = strtol(s, &end, base);
    if (errno != 0 || end == s || *end != 0 || v < min || v > max) return -1;
    *out = v;
    return 0;
}

// 旧格式：mode:RRGGBB:ms;...。继续兼容旧 App / 旧执行器留下的数据。
static void parse_stages(const char *s) {
    stages_n = 0;
    memset(g_stages, 0, sizeof(g_stages));
    if (!s || !*s) return;
    char buf[1024];
    if (strlen(s) >= sizeof(buf)) return;
    snprintf(buf, sizeof(buf), "%s", s);
    char *save = NULL;
    char *tok = strtok_r(buf, ";", &save);
    while (tok && stages_n < MAX_STAGES) {
        char *p1 = strchr(tok, ':');
        char *p2 = p1 ? strchr(p1 + 1, ':') : NULL;
        if (p1 && p2 && !strchr(p2 + 1, ':')) {
            *p1 = 0;
            *p2 = 0;
            long m = 0, c = 0, ms = 0;
            if (parse_num_field(tok, 10, -2147483647L, 2147483647L, &m) == 0 &&
                parse_num_field(p1 + 1, 16, 0, 0xFFFFFFL, &c) == 0 &&
                parse_num_field(p2 + 1, 10, -2147483647L, 2147483647L, &ms) == 0 &&
                is_preset_mode_value((int)m)) {
                if (ms < 500) ms = 500;
                if (ms > 30000) ms = 30000;
                stage_item *si = &g_stages[stages_n];
                si->kind = STAGE_PRESET;
                si->value = (int)m;
                si->colors[0] = si->colors[1] = si->colors[2] = si->colors[3] =
                        0xFF000000u | ((uint32_t)c & 0xFFFFFFu);
                si->ms = (int)ms;
                si->timing_on = 0;
                stages_n++;
            }
        }
        tok = strtok_r(NULL, ";", &save);
    }
}

// 新格式（stages2）：kind,value,ms,timingOn,c0,c1,c2,c3,t0,t1,...,t19;...
// kind=0 预设 mode，value 取 EFF_MODE；kind=1 底层灯效，value 取 0-10（当前 App 只写 0-6）。
// 每个 stage 必须正好 28 个字段；任何字段非法都返回 -1。
// out 由调用方提供，使普通灯效和每条充电规则各有一份独立的段列表。
static int parse_stages2_into(const char *s, stage_item *out, int *out_n) {
    memset(out, 0, sizeof(stage_item) * MAX_STAGES);
    *out_n = 0;
    if (!s || !*s) return 0;
    if (strlen(s) >= 4096) return -1;
    char buf[4096];
    snprintf(buf, sizeof(buf), "%s", s);
    size_t blen = strlen(buf);
    while (blen > 0 && buf[blen - 1] == ';') buf[--blen] = 0;
    if (blen == 0) return 0;
    stage_item tmp[MAX_STAGES];
    memset(tmp, 0, sizeof(tmp));
    int n = 0;
    char *tok = buf;
    while (tok) {
        if (n >= MAX_STAGES) return -1;
        char *seg = strsep(&tok, ";");
        if (!seg || !*seg) return -1;
        char *f[29];
        int nf = 0;
        char *q = seg;
        while (q != NULL) {
            if (nf >= 29) return -1;
            f[nf] = strsep(&q, ",");
            if (f[nf][0] == 0) return -1;
            nf++;
        }
        if (nf != 28) return -1;
        long kind, value, ms, timing_on;
        if (parse_num_field(f[0], 10, 0, 1, &kind) != 0 ||
            parse_num_field(f[1], 10, 0, 47, &value) != 0 ||
            parse_num_field(f[2], 10, 500, 30000, &ms) != 0 ||
            parse_num_field(f[3], 10, 0, 1, &timing_on) != 0) {
            return -1;
        }
        if (kind == STAGE_PRESET) {
            if (!is_preset_mode_value((int)value)) return -1;
        } else if (kind == STAGE_WORKMODE) {
            if (value < 0 || value > 10) return -1;
            timing_on = 1;
        } else {
            return -1;
        }
        stage_item *si = &tmp[n];
        si->kind = (int)kind;
        si->value = (int)value;
        si->ms = (int)ms;
        si->timing_on = (int)timing_on;
        for (int i = 0; i < 4; i++) {
            long c;
            if (parse_num_field(f[4 + i], 16, 0, 0xFFFFFFFFL, &c) != 0) return -1;
            si->colors[i] = (uint32_t)c;
        }
        for (int i = 0; i < 20; i++) {
            long t;
            if (parse_num_field(f[8 + i], 10, 0, 60000, &t) != 0) return -1;
            si->timing[i / 5][i % 5] = (int)t;
        }
        n++;
    }
    if (n == 0) return -1;
    memcpy(out, tmp, sizeof(tmp));
    *out_n = n;
    return 0;
}

static int parse_stages2(const char *s) {
    stage_item tmp[MAX_STAGES];
    int n = 0;
    int r = parse_stages2_into(s, tmp, &n);
    if (r != 0) return -1;
    memcpy(g_stages, tmp, sizeof(tmp));
    stages_n = n;
    return 0;
}

static unsigned long long g_alert_seen_seq = 0;

static int parse_alert_spec(const char *s, alert_item *out, int *out_n) {
    if (!s || !*s || strlen(s) >= 4096) return -1;
    char buf[4096];
    snprintf(buf, sizeof(buf), "%s", s);
    alert_item tmp[MAX_STAGES];
    memset(tmp, 0, sizeof(tmp));
    int n = 0;
    char *tok = buf;
    while (tok) {
        char *seg = strsep(&tok, ";");
        if (!seg || !*seg) return -1;
        char *f[8];
        int nf = 0;
        char *q = seg;
        while (q != NULL) {
            if (nf >= 8) return -1;
            f[nf] = strsep(&q, ",");
            if (f[nf][0] == 0) return -1;
            nf++;
        }
        if (nf != 8 || n >= MAX_STAGES) return -1;
        long kind, period, count, bright;
        if (parse_num_field(f[0], 10, 0, 6, &kind) != 0 ||
            parse_num_field(f[1], 10, 100, 3000, &period) != 0 ||
            parse_num_field(f[2], 10, 1, 50, &count) != 0 ||
            parse_num_field(f[3], 10, 1, 100, &bright) != 0) return -1;
        alert_item *a = &tmp[n];
        a->kind = (int)kind;
        a->period = (int)period;
        a->count = (int)count;
        a->brightness = (int)bright;
        for (int i = 0; i < 4; i++) {
            long c;
            if (parse_num_field(f[4 + i], 16, 0, 0xFFFFFFFFL, &c) != 0) return -1;
            a->colors[i] = (uint32_t)c;
        }
        n++;
    }
    if (n == 0) return -1;
    memcpy(out, tmp, sizeof(tmp));
    *out_n = n;
    return 0;
}

static void alert_user_shape(int p, int tl[4][4], int ul[4]) {
    memset(tl, 0, sizeof(int) * 16);
    memset(ul, 0, sizeof(int) * 4);
    for (int i = 0; i < 4; i++) {
        int sum = 0;
        for (int j = 0; j < 4; j++) sum += g_alert.shape[i][j];
        if (sum <= 0) sum = 1;
        for (int j = 0; j < 4; j++) tl[i][j] = (p * g_alert.shape[i][j]) / sum;
        int off = g_alert.shape[i][4];
        if (off < 0) off = 0;
        if (off > 100) off = 100;
        ul[i] = (p * off) / 100;
    }
}

/** 读取 :halo 写入的临时提醒文件；执行器自己负责计时和恢复。 */
static int poll_root_alert(long long now) {
    int fd = open(ALERT_PATH, O_RDONLY | O_CLOEXEC);
    if (fd < 0) return 0;
    char buf[4097];
    int n = 0;
    while (n < 4096) {
        ssize_t r = read(fd, buf + n, 4096 - n);
        if (r <= 0) break;
        n += (int)r;
    }
    close(fd);
    unlink(ALERT_PATH);
    if (n <= 0) return 0;
    buf[n] = 0;
    char *p1 = strchr(buf, '|');
    if (!p1) return 0;
    *p1 = 0;
    char *p2 = strchr(p1 + 1, '|');
    if (!p2) return 0;
    *p2 = 0;
    char *p3 = strchr(p2 + 1, '|');
    if (!p3) return 0;
    *p3 = 0;
    char *ep = NULL;
    unsigned long long seq = strtoull(buf, &ep, 10);
    if (ep == buf) return 0;
    long long uptime = strtoll(p1 + 1, NULL, 10);
    long duration = strtol(p2 + 1, NULL, 10);
    if (duration < 1000) duration = 1000;
    if (duration > 15000) duration = 15000;
    // 旧文件（执行器没运行时留下的）不要补播。
    if (uptime > 0 && (now < uptime - 5000 || now > uptime + 15000)) return 0;
    alert_item items[MAX_STAGES];
    int count = 0;
    int custom_slot = -1;
    int shape_valid = 0;
    int shape[4][5];
    memset(shape, 0, sizeof(shape));
    int speed_ms = 2000;
    int brightness = 100;
    char *payload = p3 + 1;
    if (payload[0] == 'S' && payload[1] == '|') {
        char *q = payload + 2;
        char *s1 = strchr(q, '|');
        if (!s1) return 0;
        *s1 = 0;
        char *s2 = strchr(s1 + 1, '|');
        if (!s2) return 0;
        *s2 = 0;
        speed_ms = (int) strtol(q, NULL, 10);
        brightness = (int) strtol(s1 + 1, NULL, 10);
        if (speed_ms < 100) speed_ms = 100;
        if (speed_ms > 3000) speed_ms = 3000;
        if (brightness < 1) brightness = 1;
        if (brightness > 100) brightness = 100;
        if (!parse_custom_shape(s2 + 1, shape)) return 0;
        shape_valid = 1;
    } else if (payload[0] == 'P' && payload[1] == '|') {
        char *q = payload + 2;
        char *s1 = strchr(q, '|');
        if (!s1) return 0;
        *s1 = 0;
        char *s2 = strchr(s1 + 1, '|');
        if (!s2) return 0;
        *s2 = 0;
        custom_slot = (int) strtol(q, NULL, 10);
        speed_ms = (int) strtol(s1 + 1, NULL, 10);
        brightness = (int) strtol(s2 + 1, NULL, 10);
        if (custom_slot < 0 || custom_slot >= CUSTOM_FX_MAX) return 0;
        if (speed_ms < 100) speed_ms = 100;
        if (speed_ms > 3000) speed_ms = 3000;
        if (brightness < 1) brightness = 1;
        if (brightness > 100) brightness = 100;
    } else if (parse_alert_spec(payload, items, &count) != 0) {
        return 0;
    }
    pthread_mutex_lock(&g_lock);
    if (seq != g_alert_seen_seq) {
        g_alert_seen_seq = seq;
        g_alert.n = count;
        memcpy(g_alert.items, items, sizeof(items));
        g_alert.custom_slot = custom_slot;
        g_alert.shape_valid = shape_valid;
        memcpy(g_alert.shape, shape, sizeof(shape));
        g_alert.speed_ms = speed_ms;
        g_alert.brightness = brightness;
        g_alert.idx = 0;
        g_alert.seg_at = now;
        g_alert.until = now + duration;
        g_alert.seq = seq;
        g_alert.active = 1;
        pthread_mutex_unlock(&g_lock);
        return 1;
    }
    pthread_mutex_unlock(&g_lock);
    return 0;
}

static int alert_tick(long long now) {
    int apply = 0;
    pthread_mutex_lock(&g_lock);
    if (g_alert.active) {
        if (now >= g_alert.until
                || (g_alert.n <= 0 && g_alert.custom_slot < 0 && !g_alert.shape_valid)) {
            g_alert.active = 0;
            apply = 1;
        } else {
            if (g_alert.idx < 0 || g_alert.idx >= g_alert.n) g_alert.idx = 0;
            alert_item *a = &g_alert.items[g_alert.idx];
            long long segdur = (long long) a->period * a->count;
            if (now - g_alert.seg_at >= segdur) {
                g_alert.idx = (g_alert.idx + 1) % g_alert.n;
                g_alert.seg_at = now;
                apply = 1;
            }
        }
    }
    pthread_mutex_unlock(&g_lock);
    return apply;
}

// ---------- 充电规则 prefs ----------
static int pref_int_opt(const char *xml, const char *prefix, const char *name, int *out) {
    char key[64];
    int n = snprintf(key, sizeof(key), "%s%s", prefix, name);
    if (n <= 0 || n >= (int)sizeof(key)) return -1;
    return parse_int_elem(xml, key, out);
}

static const char *pref_str(const char *xml, const char *prefix, const char *name,
                            char *out, int n) {
    char key[64];
    int kn = snprintf(key, sizeof(key), "%s%s", prefix, name);
    if (kn <= 0 || kn >= (int)sizeof(key)) return NULL;
    return str_in(xml, key, out, n);
}

// 一条充电效果快照（区间或 100% 充满效果共用）。
// 1=有效，0=缺字段或非法。所有字段都由 App 写入；缺字段不猜默认值，避免把损坏配置
// 当成另一套灯效。
static int parse_charge_effect(const char *xml, const char *prefix, charge_effect *out) {
    memset(out, 0, sizeof(*out));
    int v;
    if (pref_int_opt(xml, prefix, "mode", &v) != 1 || !is_preset_mode_value(v)) return 0;
    out->mode = v;
    for (int i = 0; i < 4; i++) {
        char name[16];
        snprintf(name, sizeof(name), "p%d", i);
        if (pref_int_opt(xml, prefix, name, &v) != 1) return 0;
        out->colors[i] = (uint32_t)v;
        snprintf(name, sizeof(name), "b%d", i);
        if (pref_int_opt(xml, prefix, name, &v) != 1 || v < 1 || v > 100) return 0;
        out->bright[i] = v;
    }
    if (pref_int_opt(xml, prefix, "amp", &v) != 1 || v < 0 || v > 100) return 0;
    out->amp = v;
    if (pref_int_opt(xml, prefix, "speed_ms", &v) != 1 || v < 0 || v > 60000) return 0;
    out->period = v;
    if (pref_int_opt(xml, prefix, "u18", &v) != 1 || v < 0 || v > 60000) return 0;
    out->u18_ms = v;
    if (pref_int_opt(xml, prefix, "lamp_off_mask", &v) != 1 || v < 0 || v > 15) return 0;
    out->lamp_off_mask = v;
    if (pref_int_opt(xml, prefix, "work_mode_on", &v) != 1 || v < 0 || v > 1) return 0;
    out->work_mode_on = v;
    if (pref_int_opt(xml, prefix, "work_mode", &v) != 1 || v < 0 || v > 10) return 0;
    out->work_mode = v;
    out->work_timing_on = 0;
    if (out->work_mode_on) {
        char ts[512];
        ts[0] = 0;
        if (pref_str(xml, prefix, "work_timing", ts, sizeof(ts)) &&
            parse_work_timing(ts, out->work_timing)) {
            out->work_timing_on = 1;
        }
    }
    if (pref_int_opt(xml, prefix, "stage_loop", &v) == 1) {
        if (v < 0 || v > 1) return 0;
        out->stage_loop = v;
    } else {
        return 0;
    }
    if (pref_int_opt(xml, prefix, "stage_on", &v) == 1) {
        if (v < 0 || v > 1) return 0;
        out->stages_on = v;
    } else {
        return 0;
    }
    char s2[4096];
    s2[0] = 0;
    (void)pref_str(xml, prefix, "stages2", s2, sizeof(s2));
    if (parse_stages2_into(s2, out->stages, &out->stages_n) != 0) return 0;
    return 1;
}

static void charge_reset_runtime_locked(void) {
    g_charge_effect = -1;
    g_charge_stage_idx = 0;
    g_charge_stage_at = 0;
    g_charge_full_played = 0;
    g_charge_full_until = 0;
    g_charge_full_started = 0;
    atomic_store(&g_charge_active, 0);
}

// 配置丢失/损坏或执行器退出时必须真正释放，不能因为主光环关闭了
// 还继续按充电开关接管（此时 prefs 已不可信）。
static void charge_disable_locked(void) {
    g_charge_enabled = 0;
    g_charge_configured = 0;
    atomic_store(&g_charge_ctrl, 0);
    charge_reset_runtime_locked();
}

// 兜底：就算 prefs 被手改/旧版本写坏，重叠档位也只保留先出现的一条，
// 后面的标为无效，避免把不明确的状态送进状态机。
static int charge_filter_overlaps(charge_rule *rules, int n) {
    int dropped = 0;
    for (int i = 0; i < n; i++) {
        if (!rules[i].valid) continue;
        for (int j = 0; j < i; j++) {
            if (!rules[j].valid) continue;
            if (rules[i].start <= rules[j].end && rules[i].end >= rules[j].start) {
                rules[i].valid = 0;
                dropped = 1;
                break;
            }
        }
    }
    return dropped;
}

#define PREFS_MAX_KEYS 1024

static int xml_is_ws(char c) {
    return c == ' ' || c == '\t' || c == '\r' || c == '\n';
}

static int xml_name_char(char c) {
    return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') ||
           (c >= '0' && c <= '9') || c == '_' || c == '-' || c == '.';
}

static int xml_skip_ws_comments(const char **pp) {
    const char *p = *pp;
    for (;;) {
        while (xml_is_ws(*p)) p++;
        if (strncmp(p, "<!--", 4) == 0) {
            const char *e = strstr(p + 4, "-->");
            if (!e) return -1;
            p = e + 3;
            continue;
        }
        break;
    }
    *pp = p;
    return 0;
}

// 从 '<' 开始找到本标签的 '>'，跳过引号内的 '>'。
static int xml_find_tag_end(const char *p, const char **endp) {
    char quote = 0;
    for (; *p; p++) {
        if (quote) {
            if (*p == quote) quote = 0;
        } else if (*p == '"' || *p == '\'') {
            quote = *p;
        } else if (*p == '>') {
            *endp = p;
            return 0;
        }
    }
    return -1;
}

// 解析标签内属性，只提取 name="..."；返回 1=找到，0=没有，-1=格式错。
static int xml_name_attr(const char *p, const char *end, char *out, size_t cap) {
    int found = 0;
    while (p < end) {
        while (p < end && xml_is_ws(*p)) p++;
        if (p >= end) break;
        if (*p == '/') { p++; continue; }
        const char *ns = p;
        while (p < end && xml_name_char(*p)) p++;
        if (p == ns) return -1;
        size_t nl = (size_t)(p - ns);
        while (p < end && xml_is_ws(*p)) p++;
        if (p >= end || *p != '=') return -1;
        p++;
        while (p < end && xml_is_ws(*p)) p++;
        if (p >= end || (*p != '"' && *p != '\'')) return -1;
        char quote = *p++;
        const char *vs = p;
        while (p < end && *p != quote) {
            if (*p == '<') return -1;
            p++;
        }
        if (p >= end) return -1;
        if (nl == 4 && strncmp(ns, "name", 4) == 0) {
            if (found) return -1;
            size_t vl = (size_t)(p - vs);
            if (vl >= cap) return -1;
            memcpy(out, vs, vl);
            out[vl] = 0;
            found = 1;
        }
        p++;
    }
    return found ? 1 : 0;
}

// 轻量 XML 结构校验：必须只有一个 <map> 根、子元素成对、键不重复。
static int validate_prefs_xml(const char *s) {
    const char *p = s;
    if ((unsigned char)p[0] == 0xEF && (unsigned char)p[1] == 0xBB &&
        (unsigned char)p[2] == 0xBF) {
        p += 3;
    }
    while (xml_is_ws(*p)) p++;
    if (strncmp(p, "<?xml", 5) == 0) {
        const char *e = strstr(p, "?>");
        if (!e) return -1;
        p = e + 2;
    }
    if (xml_skip_ws_comments(&p) != 0) return -1;
    if (strncmp(p, "<map", 4) != 0) return -1;
    if (!(p[4] == '>' || xml_is_ws(p[4]))) return -1;
    const char *tagEnd;
    if (xml_find_tag_end(p, &tagEnd) != 0) return -1;
    const char *r = tagEnd;
    while (r > p && xml_is_ws(r[-1])) r--;
    int rootSelf = (r > p && r[-1] == '/');
    p = tagEnd + 1;
    if (rootSelf) {
        if (xml_skip_ws_comments(&p) != 0) return -1;
        return *p == 0 ? 0 : -1;
    }

    char seen[PREFS_MAX_KEYS][64];
    int nseen = 0;
    for (;;) {
        if (xml_skip_ws_comments(&p) != 0) return -1;
        if (strncmp(p, "</map", 5) == 0) {
            if (!(p[5] == '>' || xml_is_ws(p[5]))) return -1;
            if (xml_find_tag_end(p, &tagEnd) != 0) return -1;
            p = tagEnd + 1;
            if (xml_skip_ws_comments(&p) != 0) return -1;
            return *p == 0 ? 0 : -1;
        }
        if (*p != '<') return -1;
        if (p[1] == '/' || p[1] == '!' || p[1] == '?') return -1;
        const char *tagNameStart = p + 1;
        const char *q = tagNameStart;
        while (xml_name_char(*q)) q++;
        if (q == tagNameStart || (size_t)(q - tagNameStart) >= 32) return -1;
        char tagName[32];
        size_t tn = (size_t)(q - tagNameStart);
        memcpy(tagName, tagNameStart, tn);
        tagName[tn] = 0;

        if (xml_find_tag_end(p, &tagEnd) != 0) return -1;
        char key[64];
        if (xml_name_attr(q, tagEnd, key, sizeof(key)) != 1) return -1;
        if (nseen >= PREFS_MAX_KEYS) return -1;
        for (int i = 0; i < nseen; i++) {
            if (strcmp(seen[i], key) == 0) return -1;
        }
        snprintf(seen[nseen], sizeof(seen[nseen]), "%s", key);
        nseen++;

        const char *rr = tagEnd;
        while (rr > q && xml_is_ws(rr[-1])) rr--;
        int selfClose = (rr > q && rr[-1] == '/');
        p = tagEnd + 1;
        if (!selfClose) {
            char close[40];
            snprintf(close, sizeof(close), "</%s", tagName);
            const char *lt = strchr(p, '<');
            if (!lt) return -1;
            size_t clen = strlen(close);
            if (strncmp(lt, close, clen) != 0) return -1;
            const char *z = lt + clen;
            while (xml_is_ws(*z)) z++;
            if (*z != '>') return -1;
            p = z + 1;
        }
    }
}

// 锁外读取 prefs。0=成功；-1=文件不存在/打不开；-2=类型、大小或 XML 结构非法。
static int read_prefs_buf(char *buf, size_t cap) {
    int fd = open(PREFS, O_RDONLY | O_CLOEXEC | O_NOFOLLOW | O_NONBLOCK);
    if (fd < 0) {
        int e = errno;
        if (e == ELOOP || e == ENOTDIR) return -2;
        return -1;
    }
    struct stat st;
    if (fstat(fd, &st) != 0) {
        close(fd);
        return -1;
    }
    if (!S_ISREG(st.st_mode) ||
        st.st_size <= 0 || (uintmax_t)st.st_size >= cap) {
        close(fd);
        return -2;
    }
    size_t total = 0;
    while (total < cap - 1) {
        ssize_t r = read(fd, buf + total, cap - 1 - total);
        if (r < 0) {
            if (errno == EINTR) continue;
            close(fd);
            return -1;
        }
        if (r == 0) break;
        total += (size_t)r;
    }
    close(fd);
    if (total == 0 || total >= cap - 1) return -2;
    if (memchr(buf, 0, total) != NULL) return -2;
    buf[total] = 0;
    if (validate_prefs_xml(buf) != 0) return -2;
    return 0;
}

// 解析在内存中完成，调用者必须持有 g_lock。stages2_fallback 由调用方在锁外记录日志。
static int parse_prefs_buf(const char *buf, int *stages2_fallback) {
    if (stages2_fallback) *stages2_fallback = 0;
    int m;
    if (parse_int_elem(buf, "mode", &m) != 1 || !is_preset_mode_value(m)) return -1;

    int changed = 0;
    if (mode_code != m) changed = 1;
    mode_code = m;

    int v;
    // App 新版的“模式选择”：0=跟随系统（官方灯效可打断），1=永远亮（独占）。
    // 旧配置没有这个键时继续沿用 filter 文件的兼容逻辑。
    if (parse_int_elem(buf, "exclusive_mode", &v) == 1 && (v == 0 || v == 1)) {
        if (atomic_load(&g_block_set) != v) {
            atomic_store(&g_block_set, v);
            atomic_store(&g_official_takeover, 0);
            atomic_store(&g_official_reclaim, 0);
            g_force_reapply = 1;
            changed = 1;
            fprintf(stderr, "[hook] exclusive_mode=%d\n", v);
        }
    }
    {
        int lamp_off = parse_int(buf, "lamp_off_mask", g_lamp_off_mask);
        if (lamp_off < 0) lamp_off = 0;
        if (lamp_off > 15) lamp_off = 15;
        if (lamp_off != g_lamp_off_mask) {
            g_lamp_off_mask = lamp_off;
            g_force_reapply = 1;
            changed = 1;
        }
    }
    if (parse_int_opt(buf, "p0", &v) == 1) cols[0] = (uint32_t)v;
    if (parse_int_opt(buf, "p1", &v) == 1) cols[1] = (uint32_t)v;
    if (parse_int_opt(buf, "p2", &v) == 1) cols[2] = (uint32_t)v;
    if (parse_int_opt(buf, "p3", &v) == 1) cols[3] = (uint32_t)v;
    for (int i = 0; i < 4; i++) {
        char key[16];
        snprintf(key, sizeof(key), "b%d", i);
        bright[i] = parse_int(buf, key, 0);
        if (bright[i] < 0) bright[i] = 0;
        if (bright[i] > 100) bright[i] = 100;
    }
    t1 = parse_int(buf, "t1", 1000);
    t2 = parse_int(buf, "t2", 0);
    t3 = parse_int(buf, "t3", 1000);
    t4 = parse_int(buf, "t4", 0);
    speed_ms = parse_int(buf, "speed_ms", 0);
    if (speed_ms < 0) speed_ms = 0;
    if (speed_ms > 60000) speed_ms = 60000;
    u18_ms = parse_int(buf, "u18", 0);
    if (u18_ms < 0) u18_ms = 0;
    if (u18_ms > 60000) u18_ms = 60000;
    amp = parse_int(buf, "amp", 100);
    if (amp < 0) amp = 0;
    if (amp > 100) amp = 100;
    work_mode_on = parse_int(buf, "work_mode_on", 0) ? 1 : 0;
    work_mode = parse_int(buf, "work_mode", 0);
    if (work_mode < 0) work_mode = 0;
    if (work_mode > 10) work_mode = 10;
    work_timing_on = 0;
    if (work_mode_on) {
        char key[32], ts[512];
        snprintf(key, sizeof(key), "work_timing_%d", work_mode);
        ts[0] = 0;
        if (str_in(buf, key, ts, sizeof(ts)) && parse_work_timing(ts, work_timing)) {
            work_timing_on = 1;
        }
    }
    if (speed_ms >= 100) { t1 = speed_ms; t3 = speed_ms; }
    // 用户自制光效定义：任何一条变化都要触发重新下发/刷新指纹。
    for (int i = 0; i < CUSTOM_FX_MAX; i++) {
        char key[32], cs[256];
        int on = 0;
        int tmp[4][5];
        memset(tmp, 0, sizeof(tmp));
        snprintf(key, sizeof(key), "custom_fx_%d", i);
        cs[0] = 0;
        if (str_in(buf, key, cs, sizeof(cs)) != NULL && parse_custom_shape(cs, tmp)) {
            on = 1;
            if (memcmp(tmp, custom_fx[i], sizeof(tmp)) != 0) {
                memcpy(custom_fx[i], tmp, sizeof(tmp));
                changed = 1;
            }
        } else {
            memset(custom_fx[i], 0, sizeof(custom_fx[i]));
        }
        if (custom_fx_on[i] != on) {
            custom_fx_on[i] = on;
            changed = 1;
        }
        {
            char kk[48];
            int vv;
            snprintf(kk, sizeof(kk), "custom_fx_%d_speed", i);
            vv = parse_int(buf, kk, 0);
            if (vv < 0) vv = 0;
            if (vv > 3000) vv = 3000;
            if (custom_fx_speed[i] != vv) { custom_fx_speed[i] = vv; changed = 1; }
            snprintf(kk, sizeof(kk), "custom_fx_%d_bright", i);
            vv = parse_int(buf, kk, 0);
            if (vv < 0) vv = 0;
            if (vv > 100) vv = 100;
            if (custom_fx_bright[i] != vv) { custom_fx_bright[i] = vv; changed = 1; }
            snprintf(kk, sizeof(kk), "custom_fx_%d_duration", i);
            vv = parse_int(buf, kk, 0);
            if (vv < 0) vv = 0;
            if (vv > 60000) vv = 60000;
            if (custom_fx_duration[i] != vv) { custom_fx_duration[i] = vv; changed = 1; }
        }
    }
    for (int i = 0; i < CUSTOM_PLUS_MAX; i++) {
        char key[32], cs[512];
        custom_plus_cfg tmp;
        int on = 0;
        memset(&tmp, 0, sizeof(tmp));
        snprintf(key, sizeof(key), "custom_plus_%d", i);
        cs[0] = 0;
        if (str_in(buf, key, cs, sizeof(cs)) != NULL && parse_custom_plus(cs, &tmp)) {
            on = 1;
            if (memcmp(&tmp, &custom_plus[i], sizeof(tmp)) != 0) {
                memcpy(&custom_plus[i], &tmp, sizeof(tmp));
                changed = 1;
            }
        } else {
            memset(&custom_plus[i], 0, sizeof(custom_plus[i]));
        }
        if (custom_plus_on[i] != on) {
            custom_plus_on[i] = on;
            changed = 1;
        }
    }

    int old_n = stages_n;
    char st[1024] = "";
    char st2[4096] = "";
    int has2 = (str_in(buf, "stages2", st2, sizeof(st2)) != NULL);
    if (!str_in(buf, "stages", st, sizeof(st))) st[0] = 0;
    int used2 = 0;
    if (has2) {
        if (parse_stages2(st2) == 0) {
            used2 = 1;
        } else {
            if (stages2_fallback) *stages2_fallback = 1;
        }
    }
    if (!used2) parse_stages(st);
    const char *stage_text = used2 ? st2 : st;
    // 段列表内容变了就复位计时与索引；否则删空再加回来可能直接跳过第一段
    {
        static char last_stages[4096] = "";
        if (strcmp(stage_text, last_stages) != 0) {
            snprintf(last_stages, sizeof(last_stages), "%s", stage_text);
            g_stage_idx = 0;
            g_stage_at = 0;
        }
    }
    stage_loop = parse_int(buf, "stage_loop", 1);
    stages_on = parse_int(buf, "stage_on", 1) ? 1 : 0;
    if (stages_n != old_n) changed = 1;

    // 充电效果：声明的区间数有限；每条规则的字段独立保存，缺字段即视为无效。
    {
        int c_enabled = 0;
        if (parse_int_elem(buf, "charge_enabled", &v) == 1 && (v == 0 || v == 1)) {
            c_enabled = v;
        }
        int c_count = 0;
        if (parse_int_elem(buf, "charge_count", &v) == 1 && v >= 0) {
            c_count = v;
        }
        if (c_count > MAX_CHARGE_RULES) c_count = MAX_CHARGE_RULES;

        charge_rule new_rules[MAX_CHARGE_RULES];
        memset(new_rules, 0, sizeof(new_rules));
        int any_valid = 0;
        for (int i = 0; i < c_count; i++) {
            char prefix[16];
            snprintf(prefix, sizeof(prefix), "c%d_", i);
            charge_rule *r = &new_rules[i];
            int s0 = 0, s1 = 0;
            if (pref_int_opt(buf, prefix, "start", &s0) == 1 &&
                pref_int_opt(buf, prefix, "end", &s1) == 1 &&
                s0 >= 0 && s0 <= 100 && s1 >= 0 && s1 <= 100 && s0 <= s1 &&
                parse_charge_effect(buf, prefix, &r->effect)) {
                r->start = s0;
                r->end = s1;
                r->valid = 1;
                any_valid = 1;
            }
        }
        charge_effect new_full;
        int full_valid = 0;
        int full_flag = 0;
        if (parse_int_elem(buf, "charge_full", &v) == 1 && (v == 0 || v == 1)) {
            full_flag = v;
        }
        if (full_flag && parse_charge_effect(buf, "cf_", &new_full)) {
            full_valid = 1;
            any_valid = 1;
        }
        if (charge_filter_overlaps(new_rules, c_count)) {
            fprintf(stderr, "[charge] overlapping rules ignored\n");
        }

        g_charge_enabled = c_enabled;
        g_charge_count = c_count;
        memcpy(g_charge_rules, new_rules, sizeof(new_rules));
        g_charge_full_valid = full_valid;
        if (full_valid) memcpy(&g_charge_full, &new_full, sizeof(new_full));
        else memset(&g_charge_full, 0, sizeof(g_charge_full));
        g_charge_configured = any_valid;
        if (!g_charge_enabled || !g_charge_configured) {
            charge_reset_runtime_locked();
        }
        int block = g_charge_enabled && g_charge_configured;
        if (atomic_load(&g_charge_ctrl) != block) {
            atomic_store(&g_charge_ctrl, block);
            fprintf(stderr, "[hook] charge_ctrl=%d rules=%d full=%d\n",
                    block, c_count, full_valid);
        }
    }

    return changed;
}

// 启动阶段使用：完整读入后在锁内解析。
static int load_prefs_once(void) {
    char *buf = malloc(PREFS_MAX);
    if (!buf) return -2;
    int rr = read_prefs_buf(buf, PREFS_MAX);
    if (rr != 0) {
        free(buf);
        return rr;
    }
    pthread_mutex_lock(&g_lock);
    int fallback = 0;
    int changed = parse_prefs_buf(buf, &fallback);
    pthread_mutex_unlock(&g_lock);
    if (fallback) {
        fprintf(stderr, "[hook] stages2 malformed, falling back to legacy stages\n");
    }
    free(buf);
    return changed;
}

// 持有 g_lock。只输出赶上当前时间后的那一段，不突发补发错过的灯效。
static int advance_stage(long long now) {
    if (!stages_n || mode_code == 11 || !stages_on || work_mode_on) {
        g_stage_at = 0;
        return 0;
    }
    return advance_stage_list(g_stages, stages_n, stage_loop,
                              &g_stage_idx, &g_stage_at, now);
}

// ---------- watcher ----------
static int count_threads(pid_t pid);
static void *watcher(void *arg) {
    (void)arg;
    char *pbuf = malloc(PREFS_MAX);
    if (!pbuf) {
        fprintf(stderr, "[hook] watcher malloc failed\n");
        g_stop = 1;
        (void)kill(getpid(), SIGTERM);
        return NULL;
    }
    long last_sec = 0, last_nsec = -1, last_size = -1;
    unsigned long last_ino = 0;
    int pending = 0;
    long long pending_at = 0;
    long long last_status = 0;
    long long last_thread_check = 0;
    long long last_charge_poll = 0;
    int stat_was_ok = 0;
    long long prefs_lost_at = 0;
    int prefs_forced_off = 0;
    struct stat st;
    while (!g_stop) {
        usleep(150000);
        if (g_stop) break;
        int stat_ok = (stat(PREFS, &st) == 0);
        if (stat_ok) {
            // 文件重新出现时重新给 5 秒宽限，避免在宽限最后一刻被读前防抖误关灯。
            if (!stat_was_ok) prefs_lost_at = 0;
            int changed = !stat_was_ok;
            if (st.st_mtim.tv_sec != last_sec ||
                st.st_mtim.tv_nsec != last_nsec ||
                st.st_size != last_size ||
                (unsigned long)st.st_ino != last_ino) {
                last_sec = st.st_mtim.tv_sec;
                last_nsec = st.st_mtim.tv_nsec;
                last_size = st.st_size;
                last_ino = (unsigned long)st.st_ino;
                changed = 1;
            }
            if (changed) {
                pending = 1;
                if (pending_at == 0) pending_at = now_ms();
            }
        } else if (prefs_lost_at == 0) {
            prefs_lost_at = now_ms();
        }
        stat_was_ok = stat_ok;
        if (pending && now_ms() - pending_at >= 300) {
            pending = 0;
            pending_at = 0;
            int rr = read_prefs_buf(pbuf, PREFS_MAX);
            if (rr == 0) {
                int fallback = 0;
                pthread_mutex_lock(&g_lock);
                int parsed = parse_prefs_buf(pbuf, &fallback);
                pthread_mutex_unlock(&g_lock);
                if (fallback) {
                    fprintf(stderr, "[hook] stages2 malformed, falling back to legacy stages\n");
                }
                if (parsed >= 0) {
                    prefs_lost_at = 0;
                    prefs_forced_off = 0;
                    apply_effective("prefs");
                } else {
                    rr = -2;
                }
            }
            if (rr == -2) {
                prefs_forced_off = 1;
                prefs_lost_at = 0;
                pthread_mutex_lock(&g_lock);
                mode_code = 11;
                charge_disable_locked();
                pthread_mutex_unlock(&g_lock);
                {
                    static long long last_invalid_log = 0;
                    long long t = now_ms();
                    if (t - last_invalid_log >= 60000) {
                        last_invalid_log = t;
                        fprintf(stderr, "[hook] prefs malformed, staying off and passing official controls\n");
                    }
                }
                apply_effective("prefs-invalid");
            } else if (rr == -1) {
                // stat 成功但短暂打不开/读不到时，文件 mtime 可能不再变化；
                // 保持 pending 并重试，避免一次瞬时 I/O 错误把光环永久关掉。
                pending = 1;
                pending_at = now_ms();
                if (prefs_lost_at == 0) prefs_lost_at = now_ms();
            }
        }
        // App 被卸载或数据被清后 prefs 会消失。连续几秒读不到就当作关闭：
        // 灭掉自己的效果并放行官方 STOP，避免执行器残留拦截。文件重新出现会自动恢复。
        if (prefs_lost_at != 0 &&
            now_ms() - prefs_lost_at >= PREFS_LOST_GRACE_MS &&
            !prefs_forced_off) {
            prefs_forced_off = 1;
            pthread_mutex_lock(&g_lock);
            mode_code = 11;
            charge_disable_locked();
            pthread_mutex_unlock(&g_lock);
            fprintf(stderr, "[hook] prefs missing >%dms, turning off and passing official controls\n",
                    PREFS_LOST_GRACE_MS);
            apply_effective("prefs-lost");
        }
        // 充电灯效由电池节点驱动。和官方一样，只在插入/拔出或跨档时换效果；
        // 同一档位内轮询不会重发（apply_effective 的指纹兜底）。
        long long charge_now = now_ms();
        if (charge_now - last_charge_poll >= 500) {
            last_charge_poll = charge_now;
            int plugged = 0;
            int capacity = -1;
            if (read_battery_charge_state(&plugged, &capacity) == 0) {
                static int charge_read_logged = 0;
                int force = 0;
                pthread_mutex_lock(&g_lock);
                if (!charge_read_logged) {
                    charge_read_logged = 1;
                    fprintf(stderr, "[charge] battery read plugged=%d cap=%d\n",
                            plugged, capacity);
                }
                force = charge_update_locked(plugged, capacity, charge_now);
                pthread_mutex_unlock(&g_lock);
                if (force) apply_effective("charge");
            } else {
                static long long last_charge_read_err = 0;
                if (charge_now - last_charge_read_err >= 60000) {
                    last_charge_read_err = charge_now;
                    fprintf(stderr, "[charge] battery read failed\n");
                }
            }
        }
        long long alert_now = now_ms();
        if (poll_root_alert(alert_now)) {
            apply_effective("alert");
        } else if (alert_tick(alert_now)) {
            apply_effective("alert-tick");
        }
        // stages 到点切段。stage_loop=0 时只播一轮，停在最后一段。
        // 充电自定义效果生效时推进它自己的段，普通段暂停；不在自定义效果中
        // 则继续普通多段（例如区间空档）。
        pthread_mutex_lock(&g_lock);
        int charge_controls = g_charge_effect >= 0;
        int tick = charge_controls
                ? advance_charge_stage_locked(charge_now)
                : advance_stage(charge_now);
        pthread_mutex_unlock(&g_lock);
        if (tick) apply_effective(charge_controls ? "charge-tick" : "stage-tick");
        // 官方场景接管后由执行器自己收尾：它结束时只允许那一次 STOP，
        // 等 STOP 真正退出后再把我们的效果重新下发；其他官方 STOP 继续保护。
        if (effective_mode_snapshot() == 11) {
            atomic_store(&g_official_takeover, 0);
            atomic_store(&g_official_reclaim, 0);
        } else if (atomic_exchange(&g_official_reclaim, 0)) {
            pthread_mutex_lock(&g_lock);
            g_force_reapply = 1;
            pthread_mutex_unlock(&g_lock);
            apply_effective("official-end");
        }
        // 下发失败时每 2 秒重试一次（指纹不提交，所以会真正重发）
        static long long last_retry = 0;
        if (now_ms() - last_retry >= 2000) {
            last_retry = now_ms();
            apply_effective("retry");
        }
        // 只支持单线程服务；发现目标多出线程就尽快标记重连，不等状态回写周期。
        if (now_ms() - last_thread_check >= 500) {
            last_thread_check = now_ms();
            pid_t tpid = 0;
            pthread_mutex_lock(&g_lock);
            if (g_intercept_ok) tpid = g_target_pid;
            pthread_mutex_unlock(&g_lock);
            if (tpid > 0) {
                int nt = count_threads(tpid);
                if (nt > 0) {
                    int newly_bad = 0;
                    pthread_mutex_lock(&g_lock);
                    g_threads = nt;
                    if (nt > 1 && g_intercept_ok) {
                        g_intercept_ok = 0;
                        g_trace_bad = 1;
                        newly_bad = 1;
                    }
                    pthread_mutex_unlock(&g_lock);
                    if (newly_bad)
                        fprintf(stderr, "[hook] target now has %d threads; stopping partial interception\n", nt);
                }
            }
        }
        // 状态回写：App 靠这个文件的 mtime 判断执行器还在不在
        if (now_ms() - last_status >= 2000) {
            last_status = now_ms();
            write_status();
        }
    }
    free(pbuf);
    return NULL;
}

// ---------- 场景线程 ----------

// ---------- 找 vlight-service ----------
static int process_identity_ok(pid_t pid);

static int read_file_limited(const char *path, char *buf, size_t cap) {
    int fd = open(path, O_RDONLY | O_CLOEXEC | O_NOFOLLOW);
    if (fd < 0) return -1;
    size_t total = 0;
    while (total < cap - 1) {
        ssize_t r = read(fd, buf + total, cap - 1 - total);
        if (r < 0) {
            if (errno == EINTR) continue;
            close(fd);
            return -1;
        }
        if (r == 0) break;
        total += (size_t)r;
    }
    close(fd);
    if (total == 0 || total >= cap - 1) return -1;
    buf[total] = 0;
    return (int)total;
}

static pid_t find_vlight_pid(void) {
    DIR *d = opendir("/proc");
    if (!d) return -1;
    struct dirent *e;
    pid_t found = -1;
    while ((e = readdir(d)) != NULL) {
        if (e->d_name[0] < '0' || e->d_name[0] > '9') continue;
        char path[300], buf[1024];
        snprintf(path, sizeof(path), "/proc/%s/cmdline", e->d_name);
        if (read_file_limited(path, buf, sizeof(buf)) <= 0) continue;
        // 只认 argv[0] 的进程名，避免 grep vlight-service 之类的进程被误 attach
        char *base = strrchr(buf, '/');
        base = base ? base + 1 : buf;
        if (strcmp(base, "vendor.vivo.hardware.vlight-service") != 0) continue;
        pid_t candidate = (pid_t)atoi(e->d_name);
        if (candidate > 0 && process_identity_ok(candidate)) {
            found = candidate;
            break;
        }
    }
    closedir(d);
    return found;
}

// 确认 ioctl 的 fd 指向 /dev/vlight，避免只凭 cmd 误拦同进程的其它设备。
// 无法确认设备号时 fail-closed（不拦截），避免把 /dev/blight 的 STOP 误当 vlight。
static int fd_is_vlight(pid_t pid, unsigned long fd) {
    if (!g_vlight_ref_ok) {
        static int no_ref_log = 0;
        if (no_ref_log < 8) {
            no_ref_log++;
            fprintf(stderr, "[hook] no /dev/vlight rdev; fd check disabled\n");
        }
        return 0;
    }
    if (fd > 0x7fffffffUL) return 0;
    char path[64];
    int n = snprintf(path, sizeof(path), "/proc/%d/fd/%lu", (int)pid, fd);
    if (n <= 0 || n >= (int)sizeof(path)) return 0;
    struct stat st;
    if (stat(path, &st) != 0) {
        static int verify_err_log = 0;
        if (verify_err_log < 8) {
            verify_err_log++;
            fprintf(stderr, "[hook] stat %s failed errno=%d (%s); not intercepting\n",
                    path, errno, strerror(errno));
        }
        return 0;
    }
    return S_ISCHR(st.st_mode) && st.st_rdev == g_vlight_rdev;
}

// 只支持单线程服务。调用方在 attach 前核对线程数，接管后 watcher 还会复查。
static int count_threads(pid_t pid) {
    char path[64];
    snprintf(path, sizeof(path), "/proc/%d/task", (int)pid);
    DIR *d = opendir(path);
    if (!d) return 0;
    int n = 0;
    struct dirent *e;
    while ((e = readdir(d)) != NULL) {
        if (e->d_name[0] >= '0' && e->d_name[0] <= '9') n++;
    }
    closedir(d);
    return n;
}

static int process_identity_ok(pid_t pid) {
    char path[96], exe[256], cmd[512], status[8192];
    snprintf(path, sizeof(path), "/proc/%d/exe", (int)pid);
    ssize_t l = readlink(path, exe, sizeof(exe) - 1);
    if (l <= 0 || l >= (ssize_t)sizeof(exe)) return 0;
    exe[l] = 0;
    if (strcmp(exe, VLIGHT_EXE) != 0) return 0;

    snprintf(path, sizeof(path), "/proc/%d/cmdline", (int)pid);
    if (read_file_limited(path, cmd, sizeof(cmd)) <= 0) return 0;
    char *base = strrchr(cmd, '/');
    base = base ? base + 1 : cmd;
    if (strcmp(base, "vendor.vivo.hardware.vlight-service") != 0) return 0;

    snprintf(path, sizeof(path), "/proc/%d/status", (int)pid);
    if (read_file_limited(path, status, sizeof(status)) <= 0) return 0;
    char *u = strstr(status, "Uid:");
    if (!u) return 0;
    int ru = -1, eu = -1, su = -1, fu = -1;
    if (sscanf(u, "Uid:%d%d%d%d", &ru, &eu, &su, &fu) != 4) return 0;
    (void)su;
    (void)fu;
    return ru == VLIGHT_UID && eu == VLIGHT_UID;
}

// ---------- ptrace ----------
static int regs_read(pid_t pid, struct user_pt_regs *r) {
    struct iovec iov = { r, sizeof(*r) };
    return ptrace(PTRACE_GETREGSET, pid, (void *)NT_PRSTATUS, &iov);
}
static int regs_write(pid_t pid, struct user_pt_regs *r) {
    struct iovec iov = { r, sizeof(*r) };
    return ptrace(PTRACE_SETREGSET, pid, (void *)NT_PRSTATUS, &iov);
}
static int get_syscall_info(pid_t pid, struct halo_syscall_info *si) {
    memset(si, 0, sizeof(*si));
    return ptrace(PTRACE_GET_SYSCALL_INFO, pid,
                  (void *)sizeof(*si), (void *)si) < 0 ? -1 : 0;
}



// 读取 Android 属性。失败返回 -1（调用方自行决定是否继续）。
static int getprop_value(const char *name, char *out, int n) {
    int fds[2];
    if (pipe(fds) != 0) return -1;
    pid_t p = fork();
    if (p < 0) { close(fds[0]); close(fds[1]); return -1; }
    if (p == 0) {
        close(fds[0]);
        if (dup2(fds[1], STDOUT_FILENO) < 0) _exit(127);
        close(fds[1]);
        execl("/system/bin/getprop", "getprop", name, (char *)NULL);
        _exit(127);
    }
    close(fds[1]);
    int total = 0, r;
    while (total < n - 1 && (r = read(fds[0], out + total, (size_t)(n - 1 - total))) > 0)
        total += r;
    close(fds[0]);
    waitpid(p, NULL, 0);
    if (total <= 0) { out[0] = 0; return -1; }
    out[total] = 0;
    while (total > 0 && (out[total - 1] == '\n' || out[total - 1] == '\r' || out[total - 1] == ' '))
        out[--total] = 0;
    return 0;
}

typedef enum {
    HALO_MODEL_UNSUPPORTED = 0,
    HALO_MODEL_IQOO13,
    HALO_MODEL_IQOO15
} halo_model_kind;

static halo_model_kind halo_model_kind_from(const char *model) {
    if (model == NULL) return HALO_MODEL_UNSUPPORTED;
    // 机型字符串里只放 V2408A / V2505A 这样的前缀；优先识别更新的 V2505A。
    if (strcasestr(model, "V2505A") != NULL) return HALO_MODEL_IQOO15;
    if (strcasestr(model, "V2408A") != NULL) return HALO_MODEL_IQOO13;
    return HALO_MODEL_UNSUPPORTED;
}

static const char *halo_model_kind_name(halo_model_kind kind) {
    switch (kind) {
    case HALO_MODEL_IQOO13:
        return "iQOO13";
    case HALO_MODEL_IQOO15:
        return "iQOO15";
    default:
        return "unsupported";
    }
}

/* V2505A 的海外 OOS6 驱动和 vlight-service 都是 312 字节；不能按 SDK 35/36
 * 的 iQOO 13 规则误发 304。iQOO 13 继续保持按 SDK 优先、失败回退。 */
static int halo_model_prefers_304(halo_model_kind kind, int sdk) {
    return kind == HALO_MODEL_IQOO13 && (sdk == 35 || sdk == 36);
}

static int halo_model_strict_312(halo_model_kind kind) {
    return kind == HALO_MODEL_IQOO15;
}

// 正常停止/重装/异常退出前的统一收尾；测试也直接调用这一路径。
static void shutdown_release_light(void) {
    int owned = atomic_load(&g_may_own_light);
    if (!owned) return;
    pthread_mutex_lock(&g_apply_lock);
    pthread_mutex_lock(&g_lock);
    mode_code = 11;
    charge_disable_locked();
    pthread_mutex_unlock(&g_lock);
    pthread_mutex_unlock(&g_apply_lock);
    // STOP 失败时保留 owned 标记，并做少量有界重试；不能向外宣布已释放。
    for (int i = 0; i < 3 && atomic_load(&g_may_own_light); i++) {
        g_force_reapply = 1;
        apply_effective("shutdown");
        if (atomic_load(&g_may_own_light)) usleep(50000);
    }
}

int main(int argc, char **argv) {
    if (argc >= 2 && strcmp(argv[1], "--stop") == 0) {
        int fd = open("/dev/vlight", O_RDWR | O_CLOEXEC);
        if (fd < 0) {
            fprintf(stderr, "[stop] open /dev/vlight failed errno=%d (%s)\n", errno, strerror(errno));
            return 2;
        }
        int r = ioctl(fd, CMD_STOP, NULL);
        int e = errno;
        close(fd);
        if (r != 0) {
            fprintf(stderr, "[stop] CMD_STOP failed errno=%d (%s)\n", e, strerror(e));
            return 3;
        }
        owned_marker_set(0);
        return 0;
    }
    if (argc >= 2 && strcmp(argv[1], "--check-device") == 0) {
        char m[64] = "";
        char sdk[16] = "";
        int r = getprop_value("ro.product.model", m, sizeof(m));
        int sdkv = -1;
        if (getprop_value("ro.build.version.sdk", sdk, sizeof(sdk)) == 0)
            sdkv = atoi(sdk);
        halo_model_kind kind = (r == 0) ? halo_model_kind_from(m) : HALO_MODEL_UNSUPPORTED;
        const char *pref = (kind == HALO_MODEL_UNSUPPORTED)
                ? "n/a" : (halo_model_prefers_304(kind, sdkv) ? "304B" : "312B");
        printf("model=%s rc=%d kind=%s sdk=%d preferred=%s experimental_iqoo15=%d stamp=%s\n",
               m, r, halo_model_kind_name(kind), sdkv, pref,
               kind == HALO_MODEL_IQOO15 ? 1 : 0, HALO_BUILD_STAMP);
        return kind != HALO_MODEL_UNSUPPORTED ? 0 : 1;
    }

    char model[64] = "";
    halo_model_kind kind = HALO_MODEL_UNSUPPORTED;
    if (getprop_value("ro.product.model", model, sizeof(model)) == 0) {
        kind = halo_model_kind_from(model);
        if (kind == HALO_MODEL_UNSUPPORTED) {
            fprintf(stderr, "[hook] 不支持的机型 %s（支持 iQOO 13 / V2408A 与 iQOO 15 / V2505A；iQOO 15 Root 在 OriginOS 7 已真机确认），退出\n", model);
            return 2;
        }
    } else {
        fprintf(stderr, "[hook] 读不到 ro.product.model，无法确认机型，退出\n");
        return 2;
    }
    if (getprop_value("ro.build.display.id", g_fw, sizeof(g_fw)) != 0)
        g_fw[0] = 0;
    {
        char sdk[16] = "";
        int sdkv = -1;
        if (getprop_value("ro.build.version.sdk", sdk, sizeof(sdk)) == 0)
            sdkv = atoi(sdk);
        g_proto_prefer_v6 = halo_model_prefers_304(kind, sdkv);
        g_proto_strict_312 = halo_model_strict_312(kind);
        fprintf(stderr, "[hook] %s\n", HALO_BUILD_STAMP);
        fprintf(stderr, "[hook] model=%s profile=%s sdk=%d prefer=%s%s\n",
                model, halo_model_kind_name(kind), sdkv,
                g_proto_prefer_v6 ? "304B" : "312B",
                g_proto_strict_312 ? " (V2505A strict 312B, no 304 fallback)" : "");
    }

    // 单实例锁：同一时间只能运行一个执行器。
    // 正常退出/被杀时内核会释放 flock；锁文件本身保留。
    g_lock_fd = open(LOCK_PATH, O_RDWR | O_CREAT | O_CLOEXEC | O_NOFOLLOW, 0600);
    if (g_lock_fd < 0) {
        fprintf(stderr, "[hook] open lock %s failed errno=%d (%s)\n",
                LOCK_PATH, errno, strerror(errno));
        return 3;
    }
    {
        struct stat lst;
        if (fstat(g_lock_fd, &lst) != 0 || !S_ISREG(lst.st_mode)) {
            fprintf(stderr, "[hook] lock %s is not a regular file\n", LOCK_PATH);
            close(g_lock_fd);
            return 3;
        }
    }
    if (flock(g_lock_fd, LOCK_EX | LOCK_NB) != 0) {
        fprintf(stderr, "[hook] another executor is running, exiting\n");
        close(g_lock_fd);
        return 3;
    }

    // 不要 SA_RESTART：否则 SIGTERM 打断不了 waitpid，退出时会把 vlight-service 留在 syscall-stop
    struct sigaction sa;
    memset(&sa, 0, sizeof(sa));
    sa.sa_handler = on_sig;
    sigemptyset(&sa.sa_mask);
    sa.sa_flags = 0;
    sigaction(SIGINT, &sa, NULL);
    sigaction(SIGTERM, &sa, NULL);

    {
        char fb[48] = "";
        if (read_small("/data/adb/monster_halo_pub/filter", fb, sizeof(fb)) == 0)
            atomic_store(&g_block_set, strstr(fb, "block") != NULL ? 1 : 0);
        fprintf(stderr, "[hook] filter=%s\n",
                atomic_load(&g_block_set) ? "block-system" : "pass-system");
    }

    if (load_prefs_once() < 0) {
        // 没有 App 配置就不要用默认颜色点灯；先保持关闭，等 prefs 出现。
        mode_code = 11;
        fprintf(stderr, "[hook] prefs unavailable at startup, staying off\n");
    }
    atomic_store(&g_may_own_light, owned_marker_present());
    if (atomic_load(&g_may_own_light))
        fprintf(stderr, "[hook] previous owned light marker present\n");
    g_fd = open("/dev/vlight", O_RDWR | O_CLOEXEC);
    fprintf(stderr, "[hook] halo_hook %s vlight fd=%d\n", HALO_VERSION, g_fd);
    {
        struct stat vst;
        if (g_fd >= 0) remember_vlight_rdev(g_fd);
        if (!g_vlight_ref_ok && stat("/dev/vlight", &vst) == 0 && S_ISCHR(vst.st_mode)) {
            g_vlight_rdev = vst.st_rdev;
            g_vlight_ref_ok = 1;
        }
    }

    // 信号只给主线程（watcher 继承屏蔽），确保能打断卡在 waitpid 的主线程
    sigset_t sigs;
    sigemptyset(&sigs);
    sigaddset(&sigs, SIGINT);
    sigaddset(&sigs, SIGTERM);
    pthread_sigmask(SIG_BLOCK, &sigs, NULL);
    pthread_t tw;
    int have_watcher = (pthread_create(&tw, NULL, watcher, NULL) == 0);
    if (!have_watcher) {
        fprintf(stderr, "[hook] watcher thread create failed, refusing to attach\n");
        pthread_sigmask(SIG_UNBLOCK, &sigs, NULL);
        if (g_fd >= 0) close(g_fd);
        if (g_lock_fd >= 0) close(g_lock_fd);
        return 4;
    }
    pthread_sigmask(SIG_UNBLOCK, &sigs, NULL);

    // 启动先按基础效果点一次；启动期间收到停止信号则不再点亮。
    if (!g_stop) apply_effective("boot");

    pid_t pid = (argc >= 2 && atoi(argv[1]) > 0) ? (pid_t)atoi(argv[1]) : find_vlight_pid();

    while (!g_stop) {
        pthread_mutex_lock(&g_lock);
        g_attached = 0;
        g_intercept_ok = 0;
        g_trace_bad = 0;
        g_threads = 0;
        g_target_pid = 0;
        pthread_mutex_unlock(&g_lock);

        if (pid <= 0 || !process_identity_ok(pid)) {
            pid = find_vlight_pid();
            if (pid <= 0) {
                usleep(1000000);
                continue;
            }
        }
        int threads = count_threads(pid);
        if (threads != 1) {
            static long long last_mt_log = 0;
            long long t = now_ms();
            if (t - last_mt_log >= 60000) {
                last_mt_log = t;
                fprintf(stderr, "[hook] target thread count=%d; only a single-threaded service is supported, not attaching\n",
                        threads);
            }
            pthread_mutex_lock(&g_lock);
            g_threads = threads > 0 ? threads : 0;
            pthread_mutex_unlock(&g_lock);
            usleep(1000000);
            continue;
        }
        pthread_mutex_lock(&g_lock);
        g_threads = threads;
        g_force_reapply = 1;
        pthread_mutex_unlock(&g_lock);
        // 目标仍在运行时先下发；绝不在 PTRACE_ATTACH 停住目标之后等待 I/O 锁。
        if (g_stop) break;
        apply_effective("attach");
        if (g_stop) break;

        if (ptrace(PTRACE_ATTACH, pid, NULL, NULL) != 0) {
            usleep(1000000);
            pid = -1;
            continue;
        }
        int st;
        int w;
        do { w = waitpid(pid, &st, __WALL); } while (w < 0 && errno == EINTR && !g_stop);
        if (w < 0) {
            fprintf(stderr, "[hook] attach waitpid failed pid=%d errno=%d (%s)\n",
                    pid, errno, strerror(errno));
            if (g_stop) {
                (void)ptrace(PTRACE_DETACH, pid, NULL, NULL);
                break;
            }
            (void)ptrace(PTRACE_DETACH, pid, NULL, NULL);
            pid = -1;
            usleep(500000);
            continue;
        }
        if (!WIFSTOPPED(st)) {
            fprintf(stderr, "[hook] target changed before attach settled; reconnecting\n");
            pid = -1;
            usleep(500000);
            continue;
        }
        if (!process_identity_ok(pid) || count_threads(pid) != 1) {
            fprintf(stderr, "[hook] target identity/thread count changed before attach settled; detaching\n");
            if (ptrace(PTRACE_DETACH, pid, NULL, NULL) != 0) _exit(5);
            usleep(500000);
            pid = -1;
            continue;
        }
        fprintf(stderr, "[hook] attached pid=%d threads=%d\n", pid, threads);

        if (ptrace(PTRACE_SETOPTIONS, pid, NULL, (void *)PTRACE_O_TRACESYSGOOD) != 0) {
            fprintf(stderr, "[hook] SETOPTIONS pid=%d failed errno=%d (%s)\n",
                    pid, errno, strerror(errno));
            if (ptrace(PTRACE_DETACH, pid, NULL, NULL) != 0) _exit(5);
            pid = -1;
            usleep(500000);
            continue;
        }
        if (ptrace(PTRACE_SYSCALL, pid, NULL, NULL) != 0) {
            fprintf(stderr, "[hook] PTRACE_SYSCALL(init) pid=%d failed errno=%d (%s)\n",
                    pid, errno, strerror(errno));
            if (ptrace(PTRACE_DETACH, pid, NULL, NULL) != 0) _exit(5);
            pid = -1;
            usleep(500000);
            continue;
        }
        pthread_mutex_lock(&g_lock);
        g_attached = 1;
        g_intercept_ok = 1;
        g_target_pid = pid;
        g_threads = threads;
        g_trace_bad = 0;
        g_force_reapply = 1;
        pthread_mutex_unlock(&g_lock);

        int gone = 0;
        int dead = 0;   // 目标已经退出并被 waitpid 收走
        int fatal_trace = 0;
        int stopped = 0;
        int detach_sig = 0;
        int official_stop_exit = 0;
        while (!g_stop && !gone) {
            pid_t t = waitpid(pid, &st, __WALL);
            if (t < 0) {
                if (errno == EINTR && g_stop) {
                    // 不丢弃仍被本进程跟踪的服务后回到外层重试。
                    // 退出 tracer 会由内核解除 ptrace 并恢复 tracee。
                    fatal_trace = 1;
                    gone = 1;
                    break;
                }
                if (errno == EINTR) continue;
                if (errno == ECHILD) dead = 1;
                else fatal_trace = 1;
                fprintf(stderr, "[hook] waitpid pid=%d failed errno=%d (%s)\n",
                        pid, errno, strerror(errno));
                gone = 1;
                break;
            }
            if (WIFEXITED(st) || WIFSIGNALED(st)) { gone = 1; dead = 1; break; }
            if (!WIFSTOPPED(st)) continue;
            stopped = 1;

            pthread_mutex_lock(&g_lock);
            int trace_bad = g_trace_bad;
            pthread_mutex_unlock(&g_lock);
            if (trace_bad) {
                fprintf(stderr, "[hook] target thread count changed while tracing; detaching\n");
                fatal_trace = 1;
                gone = 1;
                break;
            }

            int sig = WSTOPSIG(st);
            int deliver = 0;
            if (sig != (SIGTRAP | 0x80) && sig != SIGSTOP && sig != SIGTRAP) deliver = sig;
            if (sig == (SIGTRAP | 0x80)) {
                // attach 时目标可能正阻塞在 binder ioctl，第一个 syscall-stop 是
                // “退出”而不是“进入”。不能靠奇偶翻转猜，必须问内核这次停点类型。
                struct halo_syscall_info si;
                if (get_syscall_info(pid, &si) != 0) {
                    static int info_err_log = 0;
                    if (info_err_log < 8) {
                        info_err_log++;
                        fprintf(stderr, "[hook] GET_SYSCALL_INFO pid=%d failed errno=%d (%s)\n",
                                pid, errno, strerror(errno));
                    }
                    fatal_trace = 1;
                    gone = 1;
                } else if (si.op == PTRACE_SYSCALL_INFO_ENTRY) {
                    long nr = (long)si.entry.nr;
                    unsigned int cmd = (unsigned int)si.entry.args[1];
                    int hit = 0;
                    if (nr == 29) {
                        note_cmd(cmd);
                        int effect_cmd = is_official_effect_cmd(cmd);
                        int stop_cmd = is_stop_cmd(cmd);
                        if ((effect_cmd || stop_cmd)
                                && fd_is_vlight(pid, (unsigned long)si.entry.args[0])) {
#if HALO_DIAG_IOCTL
                            diag_log_ioctl(pid, cmd, (unsigned long)si.entry.args[2]);
#endif
                            int em = effective_mode_snapshot();
                            int owned = atomic_load(&g_may_own_light);
                            int closing = (em == 11 && owned);
                            int official = atomic_load(&g_official_takeover);
                            int block = atomic_load(&g_block_set);
                            hit = ptrace_block_decision(em, block, owned, official, cmd);
                            // 自定义充电开启时，仅按充电 0x320 的底层签名拦官方充电灯效，
                            // 普通通知/来电等仍按原“跟随系统”流程放行。
                            if (!hit && effect_cmd &&
                                atomic_load(&g_charge_ctrl)) {
                                if (is_official_charge_set(pid, cmd,
                                        (unsigned long)si.entry.args[2])) {
                                    hit = 1;
                                    fprintf(stderr,
                                            "[hook] blocked official charge set cmd=0x%x\n", cmd);
                                }
                            }
                            if (effect_cmd) {
                                if (!hit && !closing && em != 11 && !block) {
                                    if (!atomic_exchange(&g_official_takeover, 1)) {
                                        fprintf(stderr,
                                                "[hook] official effect takeover cmd=0x%x\n", cmd);
                                    }
                                }
                            } else if (stop_cmd) {
                                if (!hit && em != 11 && !closing && official && !block) {
                                    // 官方场景要收尾的 STOP 放行；等系统调用退出后再恢复我们的效果。
                                    atomic_store(&g_official_takeover, 0);
                                    official_stop_exit = 1;
                                } else if (!hit && em == 11) {
                                    atomic_store(&g_official_takeover, 0);
                                }
                            }
                        }
                    }
                    if (hit) {
                        struct user_pt_regs regs;
                        if (regs_read(pid, &regs) != 0) {
                            fprintf(stderr, "[hook] GETREGSET pid=%d failed errno=%d (%s)\n",
                                    pid, errno, strerror(errno));
                            fatal_trace = 1;
                            gone = 1;
                            break;
                        }
                        // arm64 ioctl(fd, request, arg) 中 x1 是 request（cmd）。
                        // 把它改成 0，让这次 ioctl 参数非法直接失败。
                        // 这不是改 fd；request 被改掉后目标调用返回 ENOTTY。
                        regs.regs[1] = 0;
                        if (regs_write(pid, &regs) != 0) {
                            fprintf(stderr, "[hook] SETREGSET pid=%d failed errno=%d (%s) cmd=0x%x; detaching\n",
                                    pid, errno, strerror(errno), cmd);
                            fatal_trace = 1;
                            gone = 1;
                        } else {
                            g_blocked++;
                            long long now = now_ms();
                            static long long last_block_log = 0;
                            if (g_blocked == 1 || now - last_block_log >= 60000) {
                                last_block_log = now;
                                fprintf(stderr, "[hook] blocked external ioctl cmd=0x%x total=%lu\n",
                                        cmd, (unsigned long)g_blocked);
                            }
                        }
                    }
                } else if (si.op == PTRACE_SYSCALL_INFO_EXIT) {
                    if (official_stop_exit) {
                        official_stop_exit = 0;
                        atomic_store(&g_official_reclaim, 1);
                        fprintf(stderr, "[hook] official stop completed; restoring our effect\n");
                    }
                }
            }
            if (gone || g_stop) {
                fatal_trace = 1;
                gone = 1;
                if (deliver) detach_sig = deliver;
                break;
            }
            detach_sig = deliver;
            if (ptrace(PTRACE_SYSCALL, pid, NULL, (void *)(long)deliver) != 0) {
                fprintf(stderr, "[hook] PTRACE_SYSCALL pid=%d failed errno=%d (%s)\n",
                        pid, errno, strerror(errno));
                fatal_trace = 1;
                gone = 1;
                break;
            }
            detach_sig = 0;
            stopped = 0;
        }
        if (fatal_trace || g_stop || !dead) {
            // 先尝试放行服务：成功则清状态后重连；无法脱离时直接退出，由内核解除跟踪。
            if (stopped) {
                if (ptrace(PTRACE_DETACH, pid, NULL, (void *)(long)detach_sig) != 0) _exit(5);
            } else if (!dead && !g_stop) {
                // 无法确认已脱离时不要二次 ATTACH；退出进程让内核解除跟踪。
                fprintf(stderr, "[hook] tracing failed while target running; exiting\n");
                g_stop = 1;
            }
            pthread_mutex_lock(&g_lock);
            g_attached = 0;
            g_intercept_ok = 0;
            g_target_pid = 0;
            g_trace_bad = 0;
            pthread_mutex_unlock(&g_lock);
            if (g_stop) break;
            fprintf(stderr, "[hook] tracing interrupted, reconnecting...\n");
            pid = -1;
            usleep(1000000);
            continue;
        }
        pthread_mutex_lock(&g_lock);
        g_attached = 0;
        g_intercept_ok = 0;
        g_trace_bad = 0;
        g_threads = 0;
        g_target_pid = 0;
        pthread_mutex_unlock(&g_lock);
        fprintf(stderr, "[hook] service lost, reconnecting...\n");
        pid = -1;
        usleep(1000000);
    }

    g_stop = 1;
    if (have_watcher) pthread_join(tw, NULL);
    // 正常停止、重装或 ptrace 故障退出前释放本执行器成功接管的灯效。
    // 仅改内存 prefs；不改系统持久配置，不触碰寄存器节点。
    shutdown_release_light();
    if (g_fd >= 0) close(g_fd);
    if (g_lock_fd >= 0) close(g_lock_fd);
    return 0;
}
