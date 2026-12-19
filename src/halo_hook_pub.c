/* 玩机小白，有漏洞勿喷。
 * 支持 iQOO 13（V2408A）；iQOO 15（V2505A）为理论适配：
 * 仅根据海外版 OOS6 全量包静态反推，未在任何 iQOO 15 真机上测试。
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
// halo_hook_pub / halo_hook17（同一份逻辑，路径不同）
// 轮询 prefs → V2505A 固定 312 / V2408A 按 SDK 的 312/304 ioctl；ptrace attach vlight-service，默认只拦 STOP
// filter=block 只在“光环开启”时拦官方状态改变命令；关闭光环后官方状态命令和 STOP 一律放行
// 多段：prefs.stages（字符串变化时复位计时）；stage_on 是总开关；mode=11 关灯优先
// 状态：halo_status.json（含 attached，表示真的接管了灯光服务）
//
// 注意：
//   - 只在效果指纹变化时 SET，绝不逐帧下发
//   - 亮度 = 颜色 ARGB 的 A 通道；每通道压到 200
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
#if defined(__aarch64__)
#include <asm/ptrace.h>
#else
/* 非 AArch64 宿主只运行 prefs/命令名单测试，不执行 ptrace；补同名结构使测试可编译。 */
struct user_pt_regs {
    unsigned long regs[31];
};
#endif
#include <dirent.h>
#include "halo_anim.h"

/* 实时动画公共引擎：src/halo_anim.h（两个执行器源文件共用） */
static volatile sig_atomic_t g_stop = 0;
static volatile int g_attached = 0;   // 是否真的接管了 vlight-service（写进状态文件）
static int g_intercept_ok = 0;        // 已 attach 且拦截链路健康；状态和 App 用这个判断
static int g_apply_ok = 1;            // 最近一次效果下发是否成功
static int g_apply_errno = 0;
static long long g_last_ok_ts = 0;
static char g_fw[64] = "";            // ro.build.display.id，写进状态文件方便诊断
static void on_sig(int s) { (void)s; g_stop = 1; }

#define CMD_SET    0xc1387612UL   /* Android 17 / OriginOS 7：312 字节包 */
#define CMD_SET_V6 0xc1307612UL   /* Android 15/16 / OriginOS 5/6：304 字节包 */
#define CMD_STOP   0x0000760fUL
#define SZ 312
#define HALO_VERSION "23.0"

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
/* 实时动画控制文件（与 halo_status.json 同目录；脚本可用 /data/local/tmp 候选）。
 * 使用 #ifndef 允许主机单测把路径重定向到临时目录。 */
#ifndef ANIM_PATH
#define ANIM_PATH        ST_DIR "/halo_anim"
#endif
#ifndef ANIM_SCRIPT_PATH
#define ANIM_SCRIPT_PATH "/data/local/tmp/halo_anim"
#endif
#define ANIM_FPS 30
/* 锁放在 root-only 的 /data/adb，避免 shell 预建文件或符号链接干扰启动。
 * 自用版也用同一路径，保证两版执行器不能同时 attach vlight-service。 */
#define LOCK_PATH "/data/adb/monster_halo.lock"
#define PREFS_LOST_GRACE_MS 5000
#define PREFS_MAX 65536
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


static pthread_mutex_t g_lock = PTHREAD_MUTEX_INITIALIZER;
static pthread_mutex_t g_apply_lock = PTHREAD_MUTEX_INITIALIZER;
static int g_fd = -1;
static int g_lock_fd = -1;
static unsigned long g_blocked = 0;
static int g_block_set = 0;   // 0=只拦stop；1=光环开启时全部拦（关闭后仍放行官方）
static unsigned int g_seen_cmds[12];
static int g_seen_n = 0;
static volatile int g_threads = 0;     // vlight-service 当前线程数；只支持单线程服务
static int g_target_pid = 0;           // 已接管的 vlight-service（只在 g_lock 内读写）
static int g_trace_bad = 0;            // watcher 发现主线程之外还有线程时置位，主循环尽快放行
static int g_vlight_ref_ok = 0;       // 是否拿到了 /dev/vlight 的设备号用于校验 fd
static dev_t g_vlight_rdev = 0;

// ---------- 实时动画状态（halo_anim.h：控制文件 + 5 类内置图案） ----------
// 控制文件由 App（外部 files 根 halo_anim）或脚本（/data/local/tmp/halo_anim）原子写；
// watcher 每轮（约 150ms）热加载，anim_thread 以 30fps 逐帧发 type=0 常亮包，
// 四灯颜色每帧变化。动画优先级：mode=11 关灯 > 动画 > stages / work_mode / 基础效果。
typedef struct {
    int req;            // 控制文件 on
    int enable;         // 实际允许发帧：req && mode != 11 && 线程可用
    int pattern;
    int speed_ms;
    int bright;
    uint32_t colors[4];
    long long rev;
    int have_cfg;       // 是否成功加载过控制文件（也用于“文件消失”错误判定）
    int file_err;       // 0/1/2/3/4/6：1=曾加载过但当前文件缺失；解析失败保留上次有效配置
    int suppressed;     // 1=已请求但被 mode=11 关灯压制（状态报 7）
    int send_fail;      // 最近一帧 ioctl 失败
    int fps;            // 最近 1s 实测帧率
    long long gen;      // 配置代数：pattern/speed/启停变化时 +1，帧线程据此重置相位
} anim_state;
static anim_state g_anim;
static pthread_mutex_t g_anim_lock = PTHREAD_MUTEX_INITIALIZER;
static volatile int g_anim_playing = 0;     // 已请求且正在播（供 ptrace 快速读取，不等锁）
static volatile int g_anim_thread_ok = 0;   // 帧线程是否创建成功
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
}  // vlight-service 最近一次 SET 的时间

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
static char g_eff_fp[512] = "";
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
static int effective_mode_snapshot(void) {
    pthread_mutex_lock(&g_lock);
    int m = mode_code;
    if (m != 11 && !work_mode_on && stages_n > 0 && stages_on) {
        int idx = g_stage_idx;
        if (idx >= 0 && idx < stages_n) {
            m = g_stages[idx].kind == STAGE_WORKMODE ? 0 : g_stages[idx].value;
        }
    }
    pthread_mutex_unlock(&g_lock);
    // 动画在播时按“开灯”处理：ptrace 继续拦官方 STOP；mode=11 关灯仍最高优先。
    if (m != 11 && g_anim_playing) m = 0;
    return m;
}

static void anim_freeze_for_off(void) {
    pthread_mutex_lock(&g_anim_lock);
    g_anim.enable = 0;
    g_anim_playing = 0;
    pthread_mutex_unlock(&g_anim_lock);
}
static int anim_req_active(void) {
    int r;
    pthread_mutex_lock(&g_anim_lock);
    r = g_anim.req && g_anim.have_cfg;
    pthread_mutex_unlock(&g_anim_lock);
    return r;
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
            r = ioctl(g_fd, CMD_SET, P);
            if (r == 0) {
                g_proto_v6 = 0;
                fprintf(stderr, "[hook] proto=312B (iQOO 15 static profile, no 304 fallback)\n");
            }
        } else if (g_proto_prefer_v6) {
            r = ioctl(g_fd, CMD_SET_V6, P);
            if (r == 0) {
                g_proto_v6 = 1;
                fprintf(stderr, "[hook] proto=OOS5/OOS6 304B (sdk-preferred)\n");
            } else {
                int e1 = errno;
                r = ioctl(g_fd, CMD_SET, P);
                if (r == 0) {
                    g_proto_v6 = 0;
                    fprintf(stderr, "[hook] proto=OOS7 312B (prefer 304 failed errno=%d, 0xc1387612 ok)\n", e1);
                } else {
                    errno = e1;  // 报最初偏好的错误，保持老行为
                }
            }
        } else {
            r = ioctl(g_fd, CMD_SET, P);
            if (r != 0) {
                int e1 = errno;
                r = ioctl(g_fd, CMD_SET_V6, P);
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
        r = ioctl(g_fd, CMD_SET, P);
    } else {
        r = ioctl(g_fd, CMD_SET_V6, P);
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

// 确保灯电源已打开。effect=0 时芯片不通电，发什么效果都不亮。
// 写 1 = 开电源 + led_init，只在检测到 0x00 时写一次。
static int ensure_power(void) {
    char b[32];
    if (read_small("/sys/class/leds/aw22xxx_led/effect", b, sizeof(b)) < 0) return 1;  // 判断不了就不阻断
    if (!strstr(b, "0x00")) return 1;   // 已经通电
    int fd = open("/sys/class/leds/aw22xxx_led/effect", O_WRONLY | O_CLOEXEC | O_NOFOLLOW);
    if (fd < 0) {
        static int power_err_log = 0;
        if (power_err_log < 8) {
            power_err_log++;
            fprintf(stderr, "[power] open effect failed errno=%d (%s)\n", errno, strerror(errno));
        }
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
        return 0;
    }
    usleep(120000);
    char b2[32] = "";
    if (read_small("/sys/class/leds/aw22xxx_led/effect", b2, sizeof(b2)) == 0 && strstr(b2, "0x01")) {
        static int power_ok_log = 0;
        if (power_ok_log < 8) {
            power_ok_log++;
            fprintf(stderr, "[power] effect 0x00 -> 0x01 ok\n");
        }
        return 1;
    }
    static int power_verify_log = 0;
    if (power_verify_log < 8) {
        power_verify_log++;
        fprintf(stderr, "[power] effect write failed (read back: %s)\n", b2);
    }
    return 0;
}


// 通过官方 AIDL 下发效果：写 JSON 文件 -> app_process 调 HaloInject startfile
// 不碰裸寄存器，全部参数走官方 IVivoLightManager.startLightJson

// 直接写芯片寄存器（sysfs），不触发 led_init，颜色和状态都能保留

// 官方 32 字节效果命令：mode 1=限时 2=按周期，bright 0-100，dur 毫秒，id 官方效果 id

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
    last_ok_ts = g_last_ok_ts;
    pthread_mutex_unlock(&g_lock);
    // 当前协议：-1=还没成功下发过，0=312 字节，1=304 字节；g_proto_v6 只在 g_apply_lock 内改写。
    int proto_v6;
    pthread_mutex_lock(&g_apply_lock);
    proto_v6 = g_proto_v6;
    pthread_mutex_unlock(&g_apply_lock);
    // 动画状态快照（状态文件字段见 docs/REPORT.md）。
    int a_req, a_on, a_pat, a_speed, a_bright, a_fps, a_file_err, a_supp, a_send;
    long long a_rev;
    pthread_mutex_lock(&g_anim_lock);
    a_req = g_anim.req;
    a_on = g_anim.enable;
    a_pat = g_anim.have_cfg ? g_anim.pattern : -1;
    a_speed = g_anim.have_cfg ? g_anim.speed_ms : 0;
    a_bright = g_anim.have_cfg ? g_anim.bright : 0;
    a_rev = g_anim.rev;
    a_file_err = g_anim.file_err;
    a_supp = g_anim.suppressed;
    a_send = g_anim.send_fail;
    a_fps = g_anim.fps;
    pthread_mutex_unlock(&g_anim_lock);
    int a_err = a_file_err ? a_file_err
                           : (a_supp ? HA_ERR_SUPPRESSED : (a_send ? HA_ERR_SEND : 0));
    if (!g_anim_thread_ok && a_req) a_err = HA_ERR_SEND;
    const char *a_pat_s = (a_pat >= 0) ? halo_anim_pattern_name(a_pat) : "";
    const char *proto = proto_v6 < 0 ? "unknown" : (proto_v6 == 0 ? "312" : "304");
    const char *sc = mode == 11 ? "off" : ((nstages > 0 && stages_on_local) ? "stages" : "idle");
    char fw_esc[256];
    json_escape(g_fw, fw_esc, sizeof(fw_esc));
    char path[512], tmp[512];
    snprintf(path, sizeof(path), "%s/.halo_status.tmp", ST_DIR);
    snprintf(tmp, sizeof(tmp), "%s", path);
    int fd = open(tmp, O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC | O_NOFOLLOW, 0644);
    if (fd < 0) return;
    char buf[4096];
    int n = snprintf(buf, sizeof(buf),
                     "{\"scene\":\"%s\",\"mode\":%d,\"type\":%d,\"stages\":%d,\"attached\":%d,\"intercept_ok\":%d,\"threads\":%d,\"apply_ok\":%d,\"errno\":%d,\"pid\":%d,\"fw\":\"%s\",\"last_ok\":%lld,\"ts\":%lld,\"hook_version\":\"%s\",\"proto\":\"%s\","
                     "\"anim_ver\":1,\"anim_req\":%d,\"anim_on\":%d,\"anim_pattern\":\"%s\",\"anim_speed_ms\":%d,\"anim_bright\":%d,\"anim_fps\":%d,\"anim_rev\":%lld,\"anim_err\":%d}\n",
                     sc, mode, last_type, nstages, attached, intercept_ok, threads,
                     apply_ok, err, (int)getpid(), fw_esc, last_ok_ts, now_ms(),
                     HALO_VERSION, proto,
                     a_req, a_on, a_pat_s, a_speed, a_bright, a_fps, a_rev, a_err);
    if (n <= 0 || n >= (int)sizeof(buf) || write_all(fd, buf, (size_t)n) != 0) {
        close(fd);
        unlink(tmp);
        return;
    }
    close(fd);
    rename(tmp, ST_PATH);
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
} effect_cfg;

static int apply_light(const effect_cfg *cfg, int *last_type) {
    if (cfg->mode == 11) {
        uint32_t z[4] = { 0, 0, 0, 0 };
        int tl[4][4] = {{0}};
        int ul[4] = { 0, 0, 0, 0 };
        *last_type = 0;
        int r = send_packet(0, z, 0, tl, ul, 0, -1);
        int s = -1;
        if (g_fd >= 0) s = ioctl(g_fd, CMD_STOP, NULL);
        if (r == 0 || s == 0) return 0;
        return -1;
    }
    // 应用 App 亮度/幅度（0 表示不缩放，沿用 v14 语义）
    uint32_t c[4];
    memcpy(c, cfg->colors, sizeof(c));
    for (int i = 0; i < 4; i++) {
        uint32_t v = c[i];
        if (v && cfg->bright[i] > 0) v = scale_a(v, cfg->bright[i]);
        if (v && cfg->amp < 100) v = scale_a(v, cfg->amp);
        c[i] = v;
    }
    // 每通道压到 200：满值 255 触发 pwm_x over 0xff，芯片反而把通道压暗
    uint32_t cc[4];
    for (int i = 0; i < 4; i++) {
        int r = (int)((c[i] >> 16) & 0xff), g = (int)((c[i] >> 8) & 0xff), b = (int)(c[i] & 0xff);
        if (r > 200) r = 200;
        if (g > 200) g = 200;
        if (b > 200) b = 200;
        cc[i] = (c[i] & 0xFF000000u) | ((uint32_t)r << 16) | ((uint32_t)g << 8) | (uint32_t)b;
    }
    int mode = cfg->mode;
    int type = 3;
    int tt = 0x7FFFFFFF;
    int tz[4] = { 0, 0, 0, 0 };
    if (mode == 0 || mode == 7) {
        // 常亮：type 0 单次下发（实测可长时间保持）
        type = 0;
        tz[0] = 1000; tz[1] = 0; tz[2] = 1000; tz[3] = 0;
    } else if (mode == 5 || mode == 6 || mode == 10) {
        // 流光/跑马：官方实测 type 5 + t=(0,period,0,0) + totalTime=0
        int pp = cfg->period >= 300 ? cfg->period : 5000;
        type = 5;
        tt = 0;
        tz[0] = 0; tz[1] = pp; tz[2] = 0; tz[3] = 0;
    } else {
        // 呼吸/心跳/脉冲/闪烁：type 3 marquee 四段等分（四色渐变）
        int p = cfg->period >= 300 ? cfg->period : 2000;
        if (mode == 2) p = 1200;
        else if (mode == 3) p = 900;
        else if (mode == 4) p = 500;
        type = 3;
        tz[0] = p / 4; tz[1] = p / 4; tz[2] = p / 4; tz[3] = p / 4;
    }

    // 只选底层灯效类型时沿用原时间模板；该类型或分段配了逐灯时序则用它，
    // totalTime 按实验值固定为 0x7FFFFFFF。
    int custom = cfg->work_timing_on;
    int tl[4][4];
    int ul[4];
    for (int i = 0; i < 4; i++) {
        for (int j = 0; j < 4; j++)
            tl[i][j] = custom ? cfg->work_timing[i][j] : tz[j];
        ul[i] = custom ? cfg->work_timing[i][4] : cfg->u18_ms;
    }
    if (cfg->work_mode_on) type = cfg->work_mode;
    if (custom) tt = 0x7FFFFFFF;
    *last_type = type;
    return send_packet(type, cc, 0, tl, ul, tt, -1);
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
    if (!stage_active) {
        cfg.work_mode_on = work_mode_on;
        cfg.work_mode = work_mode;
        cfg.work_timing_on = work_timing_on;
        memcpy(cfg.work_timing, work_timing, sizeof(cfg.work_timing));
    }
    char prev_fp[512];
    snprintf(prev_fp, sizeof(prev_fp), "%s", g_eff_fp);
    pthread_mutex_unlock(&g_lock);

    // 关灯（mode=11）最高优先：先冻结动画，再发关灯包，避免动画线程在关灯后补帧。
    if (cfg.mode == 11) anim_freeze_for_off();
    // 动画请求生效时不发静态包；停止动画后由 anim_watch 清指纹并重发静态效果。
    if (cfg.mode != 11 && g_anim_thread_ok && anim_req_active()) {
        pthread_mutex_unlock(&g_apply_lock);
        return;
    }

    char fp[512];
    int off = snprintf(fp, sizeof(fp),
                       "%s|%d|%08X%08X%08X%08X|%d|%d,%d,%d,%d|%d,%d|wm=%d:%d|wt=%d",
                       tag, cfg.mode, cfg.colors[0], cfg.colors[1],
                       cfg.colors[2], cfg.colors[3], cfg.period,
                       cfg.bright[0], cfg.bright[1], cfg.bright[2], cfg.bright[3],
                       cfg.amp, cfg.u18_ms, cfg.work_mode_on, cfg.work_mode,
                       cfg.work_timing_on);
    if (off > 0 && cfg.work_timing_on) {
        for (int i = 0; i < 4 && off < (int)sizeof(fp); i++) {
            int n = snprintf(fp + off, sizeof(fp) - (size_t)off,
                             "|%d,%d,%d,%d,%d",
                             cfg.work_timing[i][0], cfg.work_timing[i][1],
                             cfg.work_timing[i][2], cfg.work_timing[i][3],
                             cfg.work_timing[i][4]);
            if (n < 0) break;
            off += n;
        }
    }
    // 指纹相同也可能被外部断电；读取 effect 是安全的（绝不碰 reg）。
    int same = (strcmp(fp, prev_fp) == 0);
    if (same && cfg.mode != 11) {
        char eff[32];
        if (read_small("/sys/class/leds/aw22xxx_led/effect", eff, sizeof(eff)) == 0 &&
            strstr(eff, "0x00") != NULL) {
            same = 0;
        }
    }
    if (same) {
        pthread_mutex_unlock(&g_apply_lock);
        return;
    }

    // 用最终生效的 mode 判断电源（关闭优先；只有多段真正接管时才用 stage）
    if (cfg.mode != 11 && !ensure_power()) {
        static long long last_power_log = 0;
        long long t = now_ms();
        if (t - last_power_log >= 60000) {
            last_power_log = t;
            fprintf(stderr, "[apply] power not ready why=%s (will retry)\n", why);
        }
        pthread_mutex_lock(&g_lock);
        g_apply_ok = 0;
        g_apply_errno = EIO;
        pthread_mutex_unlock(&g_lock);
        pthread_mutex_unlock(&g_apply_lock);
        return;
    }

    int last_type = 0;
    int ok = (apply_light(&cfg, &last_type) == 0);
    int apply_errno = ok ? 0 : (errno ? errno : EIO);
    pthread_mutex_lock(&g_lock);
    g_last_type = last_type;
    if (ok) {
        g_apply_ok = 1;
        g_apply_errno = 0;
        g_last_ok_ts = (long long)time(NULL);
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

// ---------- 实时动画引擎：控制文件热加载 + 30fps 逐帧 type=0 ----------
// 候选路径：App 外部 files 根（与 halo_status.json 同目录）和 /data/local/tmp。
// 两处都存在时取 mtime 最新者；App 写外部文件，脚本可写 /data/local/tmp。
static int anim_choose_control(char *src, size_t srccap) {
    const char *cand[2] = { ANIM_PATH, ANIM_SCRIPT_PATH };
    int best = -1;
    struct stat bestst;
    memset(&bestst, 0, sizeof(bestst));
    for (int i = 0; i < 2; i++) {
        struct stat st;
        if (lstat(cand[i], &st) != 0 || !S_ISREG(st.st_mode)) continue;
        if (best < 0 ||
            st.st_mtim.tv_sec > bestst.st_mtim.tv_sec ||
            (st.st_mtim.tv_sec == bestst.st_mtim.tv_sec &&
             st.st_mtim.tv_nsec > bestst.st_mtim.tv_nsec)) {
            best = i;
            bestst = st;
        }
    }
    if (best < 0) return -1;
    if (src && srccap) snprintf(src, srccap, "%s", cand[best]);
    return best;
}

static void anim_watch(void) {
    char buf[HALO_ANIM_MAX_BYTES + 1];
    char src[256] = "";
    halo_anim_cfg cfg;
    int have = 0, rerr = 0;
    int which = anim_choose_control(src, sizeof(src));
    if (which >= 0) {
        const char *path = (which == 0) ? ANIM_PATH : ANIM_SCRIPT_PATH;
        int rr = halo_anim_read(path, buf, sizeof(buf));
        if (rr == 0) {
            int pr = halo_anim_parse(buf, &cfg);
            if (pr == 0) have = 1;
            else rerr = -pr;
        } else {
            rerr = -rr;
        }
    } else {
        rerr = HA_ERR_MISSING;
    }

    int mode;
    pthread_mutex_lock(&g_lock);
    mode = mode_code;
    pthread_mutex_unlock(&g_lock);

    int prev_enable, need_restore = 0;
    int log_start = 0, log_stop = 0;
    pthread_mutex_lock(&g_anim_lock);
    prev_enable = g_anim.enable;
    if (have) {
        if (!g_anim.have_cfg || g_anim.pattern != cfg.pattern ||
            g_anim.speed_ms != cfg.speed_ms)
            g_anim.gen++;               // pattern/speed 变了：帧线程重置相位
        g_anim.pattern = cfg.pattern;
        g_anim.speed_ms = cfg.speed_ms;
        g_anim.bright = cfg.bright;
        memcpy(g_anim.colors, cfg.colors, sizeof(g_anim.colors));
        g_anim.rev = cfg.rev;
        g_anim.req = cfg.on;
        g_anim.have_cfg = 1;
        g_anim.file_err = 0;
    } else if (rerr == HA_ERR_MISSING) {
        if (g_anim.have_cfg) {
            // 曾加载过，文件被删/不可读：停止动画并恢复旧灯效。
            g_anim.file_err = HA_ERR_MISSING;
            g_anim.req = 0;
        } else {
            g_anim.file_err = 0;        // 从未使用动画：不算错误
            g_anim.req = 0;
        }
    } else {
        // 解析/读取/版本/图案错误：保留上一份有效配置继续播，只报 err。
        g_anim.file_err = rerr;
    }

    int req = g_anim.req;
    int enable = 0, suppress = 0;
    if (g_anim_thread_ok && req && mode != 11) enable = 1;
    else if (req && mode == 11) suppress = 1;
    if (enable && !prev_enable) {
        g_anim.gen++;
        g_anim.fps = 0;
        g_anim.send_fail = 0;
        log_start = 1;
    }
    if (!enable && prev_enable) {
        need_restore = 1;
        log_stop = 1;
    }
    g_anim.suppressed = suppress;
    g_anim.enable = enable;
    g_anim_playing = enable;
    int st_pat = g_anim.pattern;
    int st_speed = g_anim.speed_ms;
    int st_bright = g_anim.bright;
    long long st_rev = g_anim.rev;
    int st_err = g_anim.file_err;
    pthread_mutex_unlock(&g_anim_lock);

    static int last_logged_err = -1;
    if (st_err != last_logged_err) {
        if (st_err)
            fprintf(stderr, "[anim] control error=%d src=%s (last valid config kept if any)\n",
                    st_err, src[0] ? src : "-");
        last_logged_err = st_err;
    }
    if (log_start)
        fprintf(stderr, "[anim] start pattern=%s speed=%d bright=%d rev=%d src=%s\n",
                halo_anim_pattern_name(st_pat), st_speed, st_bright, (int)st_rev,
                src[0] ? src : "-");
    if (log_stop)
        fprintf(stderr, "[anim] stop mode=%d req=%d err=%d\n", mode, req, st_err);

    if (need_restore) {
        // 动画结束（on=0 / 文件被删 / 被关灯）：清指纹，强制按当前 prefs 重发旧灯效。
        pthread_mutex_lock(&g_lock);
        g_eff_fp[0] = 0;
        pthread_mutex_unlock(&g_lock);
        apply_effective(mode == 11 ? "anim-off" : "anim-stop");
    }
}

// 状态变化指纹：watcher 用它决定是否立即写一次 halo_status.json（每 150ms 最多一次）。
static long long anim_state_sig(void) {
    unsigned long long h = 1469598103934665603ULL;
    int mode_sig;
    pthread_mutex_lock(&g_lock);
    mode_sig = mode_code;
    pthread_mutex_unlock(&g_lock);
    pthread_mutex_lock(&g_anim_lock);
    unsigned long long v[12] = {
        (unsigned long long)(unsigned)g_anim.req,
        (unsigned long long)(unsigned)g_anim.enable,
        (unsigned long long)(unsigned)g_anim.pattern,
        (unsigned long long)(unsigned)g_anim.speed_ms,
        (unsigned long long)(unsigned)g_anim.bright,
        (unsigned long long)(unsigned)g_anim.file_err,
        (unsigned long long)(unsigned)g_anim.suppressed,
        (unsigned long long)(unsigned)g_anim.send_fail,
        (unsigned long long)(unsigned)g_anim.have_cfg,
        (unsigned long long)g_anim.rev,
        (unsigned long long)g_anim_thread_ok,
        (unsigned long long)(unsigned)mode_sig,
    };
    pthread_mutex_unlock(&g_anim_lock);
    for (int i = 0; i < 12; i++) {
        h ^= v[i];
        h *= 1099511628211ULL;
    }
    return (long long)h;
}

// 30fps 逐帧线程：在 g_apply_lock 内重新核对 enable/gen，保证停止后不会补帧。
// 每帧一个 type=0 常亮包（四灯颜色由 halo_anim_frame 生成）；每 30 帧检查一次
// 灯电源（effect==0x00 时 ensure_power），与 apply_effective 共用同一把发送锁。
static void *anim_thread(void *arg) {
    (void)arg;
    int tl[4][4] = { { 1000, 0, 1000, 0 }, { 1000, 0, 1000, 0 },
                     { 1000, 0, 1000, 0 }, { 1000, 0, 1000, 0 } };
    int ul[4] = { 0, 0, 0, 0 };
    uint32_t out[4];
    long long start_ms = 0, gen_seen = -1, next_ns = 0, fps_win = 0;
    unsigned long long seq = 0;
    int fps_n = 0;
    while (!g_stop) {
        int enable;
        long long gen;
        pthread_mutex_lock(&g_anim_lock);
        enable = g_anim.enable;
        gen = g_anim.gen;
        pthread_mutex_unlock(&g_anim_lock);
        if (!enable) {
            gen_seen = -1;
            next_ns = 0;
            usleep(10000);
            continue;
        }
        long long now = now_ms();
        if (gen_seen != gen) {
            gen_seen = gen;
            start_ms = now;
            fps_win = now;
            fps_n = 0;
            next_ns = 0;
        }
        if (next_ns == 0) next_ns = now * 1000000LL;
        long long now_ns = now * 1000000LL;
        if (next_ns > now_ns) {
            struct timespec ts;
            ts.tv_sec = (time_t)(next_ns / 1000000000LL);
            ts.tv_nsec = (long)(next_ns % 1000000000LL);
            clock_nanosleep(CLOCK_MONOTONIC, TIMER_ABSTIME, &ts, NULL);
            if (g_stop) break;
        }

        pthread_mutex_lock(&g_apply_lock);
        pthread_mutex_lock(&g_anim_lock);
        enable = g_anim.enable;
        long long gen_now = g_anim.gen;
        halo_anim_cfg cfg;
        cfg.on = g_anim.req;
        cfg.pattern = g_anim.pattern;
        cfg.speed_ms = g_anim.speed_ms;
        cfg.bright = g_anim.bright;
        memcpy(cfg.colors, g_anim.colors, sizeof(cfg.colors));
        cfg.rev = g_anim.rev;
        pthread_mutex_unlock(&g_anim_lock);
        if (enable && gen_now == gen_seen) {
            long long t = now_ms() - start_ms;
            halo_anim_frame(&cfg, t, out);
            if ((seq % 30) == 0) {
                char eff[32];
                if (read_small("/sys/class/leds/aw22xxx_led/effect", eff, sizeof(eff)) == 0 &&
                    strstr(eff, "0x00") != NULL) {
                    ensure_power();
                }
            }
            int r = send_packet(0, out, 0, tl, ul, 0x7FFFFFFF, -1);
            seq++;
            long long tnow = now_ms();
            pthread_mutex_lock(&g_anim_lock);
            if (r == 0) {
                g_anim.send_fail = 0;
                fps_n++;
                if (tnow - fps_win >= 1000) {
                    g_anim.fps = (int)((long long)fps_n * 1000 / (tnow - fps_win));
                    fps_win = tnow;
                    fps_n = 0;
                }
            } else {
                g_anim.send_fail = 1;
            }
            pthread_mutex_unlock(&g_anim_lock);
        }
        pthread_mutex_unlock(&g_apply_lock);

        next_ns += 1000000000LL / ANIM_FPS;
        long long cur = now_ms();
        if (next_ns < (cur - 2) * 1000000LL) next_ns = (cur + 1) * 1000000LL;
    }
    g_anim_playing = 0;
    return NULL;
}

// ---------- prefs ----------
static int load_prefs_once(void);
static const char *str_in(const char *xml, const char *name, char *out, int n) {
    char key[80];
    // SharedPreferences 的字符串是 <string name="x">value</string>
    snprintf(key, sizeof(key), "<string name=\"%s\">", name);
    const char *p = strstr(xml, key);
    if (p) {
        p += strlen(key);
        const char *e = strstr(p, "</string>");
        if (!e) return NULL;
        int len = (int)(e - p);
        if (len >= n) len = n - 1;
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

// 一灯五个数：t1,t2,t3,t4,u18，单位毫秒；越界钳到 0–60000。
static int parse_lamp_timing(const char *s, int out[5]) {
    int a[5];
    if (!s || sscanf(s, "%d,%d,%d,%d,%d",
                     &a[0], &a[1], &a[2], &a[3], &a[4]) != 5) return 0;
    for (int i = 0; i < 5; i++) {
        if (a[i] < 0) a[i] = 0;
        if (a[i] > 60000) a[i] = 60000;
        out[i] = a[i];
    }
    return 1;
}

// App 写 work_timing_<type>：四灯用分号分隔，每灯 t1,t2,t3,t4,u18。
static int parse_work_timing(const char *s, int out[4][5]) {
    char buf[512];
    if (!s || !*s) return 0;
    snprintf(buf, sizeof(buf), "%s", s);
    char *save = NULL;
    char *tok = strtok_r(buf, ";", &save);
    int lamp = 0;
    while (tok) {
        if (lamp >= 4) return 0;
        if (!parse_lamp_timing(tok, out[lamp])) return 0;
        lamp++;
        tok = strtok_r(NULL, ";", &save);
    }
    return lamp == 4;
}

static int is_preset_mode_value(int m) {
    return (m >= 0 && m <= 6) || m == 11;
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
    snprintf(buf, sizeof(buf), "%s", s);
    char *save = NULL;
    char *tok = strtok_r(buf, ";", &save);
    while (tok && stages_n < MAX_STAGES) {
        int m = 0, ms = 0;
        unsigned long c = 0;
        if (sscanf(tok, "%d:%lx:%d", &m, &c, &ms) == 3) {
            if (ms < 500) ms = 500;
            if (ms > 30000) ms = 30000;
            int m2 = (m >= 0 && m <= 11) ? m : 0;
            stage_item *si = &g_stages[stages_n];
            si->kind = STAGE_PRESET;
            si->value = m2;
            si->colors[0] = si->colors[1] = si->colors[2] = si->colors[3] =
                    0xFF000000u | ((uint32_t)c & 0xFFFFFFu);
            si->ms = ms;
            si->timing_on = 0;
            stages_n++;
        }
        tok = strtok_r(NULL, ";", &save);
    }
}

// 新格式（stages2）：
// kind,value,ms,timingOn,c0,c1,c2,c3,t0,t1,...,t19;...
// kind=0 预设 mode，value 取 EFF_MODE；kind=1 底层灯效，value 取 0-10（当前 App 只写 0-6）。
// 每个 stage 必须正好 28 个字段；任何字段非法都返回 -1，让调用方回退旧 stages。
static int parse_stages2(const char *s) {
    if (!s || !*s) {
        stages_n = 0;
        memset(g_stages, 0, sizeof(g_stages));
        return 0;
    }
    if (strlen(s) >= 4096) return -1;
    char buf[4096];
    snprintf(buf, sizeof(buf), "%s", s);
    stage_item out[MAX_STAGES];
    memset(out, 0, sizeof(out));
    int n = 0;
    char *save1 = NULL;
    char *tok = strtok_r(buf, ";", &save1);
    while (tok) {
        if (n >= MAX_STAGES) return -1;
        char *f[28];
        int nf = 0;
        char *save2 = NULL;
        for (char *p = strtok_r(tok, ",", &save2); p; p = strtok_r(NULL, ",", &save2)) {
            if (nf >= 28) return -1;
            f[nf++] = p;
        }
        if (nf != 28) return -1;
        long kind, value, ms, timing_on;
        if (parse_num_field(f[0], 10, 0, 1, &kind) != 0 ||
            parse_num_field(f[1], 10, 0, 11, &value) != 0 ||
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
        stage_item *si = &out[n];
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
        tok = strtok_r(NULL, ";", &save1);
    }
    if (n == 0) return -1;
    memcpy(g_stages, out, sizeof(out));
    stages_n = n;
    return 0;
}

// 锁外读取 prefs。0=成功；-1=文件不存在/打不开；-2=类型、大小或 XML 结构非法。
static int read_prefs_buf(char *buf, size_t cap) {
    int fd = open(PREFS, O_RDONLY | O_CLOEXEC | O_NOFOLLOW | O_NONBLOCK);
    if (fd < 0) return -1;
    struct stat st;
    if (fstat(fd, &st) != 0 || !S_ISREG(st.st_mode) ||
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
            return -2;
        }
        if (r == 0) break;
        total += (size_t)r;
    }
    close(fd);
    if (total == 0 || total >= cap - 1) return -2;
    if (memchr(buf, 0, total) != NULL) return -2;
    buf[total] = 0;
    if (strstr(buf, "<map") == NULL || strstr(buf, "</map>") == NULL) return -2;
    return 0;
}

// 解析在内存中完成，调用者必须持有 g_lock。
static int parse_prefs_buf(const char *buf) {
    int m;
    if (parse_int_elem(buf, "mode", &m) != 1 || m < 0 || m > 11) return -1;

    int changed = 0;
    if (mode_code != m) changed = 1;
    mode_code = m;

    int v;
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
            fprintf(stderr, "[hook] stages2 malformed, falling back to legacy stages\n");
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
    int changed = parse_prefs_buf(buf);
    pthread_mutex_unlock(&g_lock);
    free(buf);
    return changed;
}

// ---------- watcher ----------
static int count_threads(pid_t pid);
static void *watcher(void *arg) {
    (void)arg;
    char *pbuf = malloc(PREFS_MAX);
    if (!pbuf) {
        fprintf(stderr, "[hook] watcher malloc failed\n");
        g_stop = 1;
        return NULL;
    }
    long last_sec = 0, last_nsec = -1, last_size = -1;
    unsigned long last_ino = 0;
    int pending = 0;
    long long pending_at = 0;
    long long last_status = 0;
    int stat_was_ok = 0;
    long long prefs_lost_at = 0;
    int prefs_forced_off = 0;
    long long last_anim_sig = -1;
    struct stat st;
    while (!g_stop) {
        usleep(150000);
        anim_watch();   // 热加载 halo_anim 控制文件 / 处理启停（内部不阻塞）
        int stat_ok = (stat(PREFS, &st) == 0);
        if (stat_ok) {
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
                pending_at = now_ms();
            }
        } else if (prefs_lost_at == 0) {
            prefs_lost_at = now_ms();
        }
        stat_was_ok = stat_ok;
        if (pending && now_ms() - pending_at >= 300) {
            pending = 0;
            int rr = read_prefs_buf(pbuf, PREFS_MAX);
            if (rr == 0) {
                pthread_mutex_lock(&g_lock);
                int parsed = parse_prefs_buf(pbuf);
                pthread_mutex_unlock(&g_lock);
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
            pthread_mutex_unlock(&g_lock);
            fprintf(stderr, "[hook] prefs missing >%dms, turning off and passing official controls\n",
                    PREFS_LOST_GRACE_MS);
            apply_effective("prefs-lost");
        }
        // stages 到点切段。stage_loop=0 时只播一轮，停在最后一段。
        // 光环关掉（mode=11）或多段总开关关掉时切段暂停，重新打开后从当前段重新计时。
        int tick = 0;
        pthread_mutex_lock(&g_lock);
        if (stages_n > 0) {
            if (mode_code == 11 || !stages_on) {
                g_stage_at = now_ms();
            } else {
                long long at = g_stage_at;
                if (at == 0) { g_stage_at = now_ms(); at = g_stage_at; }
                if (now_ms() - at >= g_stages[g_stage_idx % stages_n].ms) {
                    if (stage_loop || g_stage_idx + 1 < stages_n) {
                        g_stage_idx = (g_stage_idx + 1) % stages_n;
                        g_stage_at = now_ms();
                        tick = 1;
                    }
                }
            }
        }
        pthread_mutex_unlock(&g_lock);
        if (tick) apply_effective("stage-tick");
        // 下发失败时每 2 秒重试一次（指纹不提交，所以会真正重发）
        static long long last_retry = 0;
        if (now_ms() - last_retry >= 2000) {
            last_retry = now_ms();
            apply_effective("retry");
        }
        // 状态回写：App 靠这个文件的 mtime 判断执行器还在不在。
        // 动画关键状态变化立即写（watcher 150ms 一轮，最多 1 次/150ms）；其余仍按 2s 心跳。
        long long anim_sig = anim_state_sig();
        if (anim_sig != last_anim_sig || now_ms() - last_status >= 2000) {
            last_anim_sig = anim_sig;
            last_status = now_ms();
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
// 读不到 /proc/<pid>/fd 时返回 1，保持原行为，不让权限/SELinux 问题导致拦截失效。
static int fd_is_vlight(pid_t pid, unsigned long fd) {
    if (!g_vlight_ref_ok) return 1;
    if (fd > 0x7fffffffUL) return 0;
    char path[64];
    int n = snprintf(path, sizeof(path), "/proc/%d/fd/%lu", (int)pid, fd);
    if (n <= 0 || n >= (int)sizeof(path)) return 1;
    struct stat st;
    if (stat(path, &st) != 0) {
        static int verify_err_log = 0;
        if (verify_err_log < 8) {
            verify_err_log++;
            fprintf(stderr, "[hook] stat %s failed errno=%d (%s); keeping old behavior\n",
                    path, errno, strerror(errno));
        }
        return 1;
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

int main(int argc, char **argv) {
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
        printf("model=%s rc=%d kind=%s sdk=%d preferred=%s experimental_iqoo15=%d\n",
               m, r, halo_model_kind_name(kind), sdkv, pref,
               kind == HALO_MODEL_IQOO15 ? 1 : 0);
        return kind != HALO_MODEL_UNSUPPORTED ? 0 : 1;
    }

    char model[64] = "";
    halo_model_kind kind = HALO_MODEL_UNSUPPORTED;
    if (getprop_value("ro.product.model", model, sizeof(model)) == 0) {
        kind = halo_model_kind_from(model);
        if (kind == HALO_MODEL_UNSUPPORTED) {
            fprintf(stderr, "[hook] 不支持的机型 %s（只支持 iQOO 13 / V2408A，iQOO 15 / V2505A 理论适配），退出\n", model);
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
        fprintf(stderr, "[hook] model=%s profile=%s sdk=%d prefer=%s%s\n",
                model, halo_model_kind_name(kind), sdkv,
                g_proto_prefer_v6 ? "304B" : "312B",
                g_proto_strict_312 ? " (V2505A strict 312B, no 304 fallback)" : "");
    }

    // 单实例锁：pub 与自用版共用同一个 lock，同一时间只能有一个执行器。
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
            g_block_set = (strstr(fb, "block") != NULL);
        fprintf(stderr, "[hook] filter=%s\n", g_block_set ? "block-system" : "pass-system");
    }

    if (load_prefs_once() < 0) {
        // 没有 App 配置就不要用默认颜色点灯；先保持关闭，等 prefs 出现。
        mode_code = 11;
        fprintf(stderr, "[hook] prefs unavailable at startup, staying off\n");
    }
    g_fd = open("/dev/vlight", O_RDWR | O_CLOEXEC);
    fprintf(stderr, "[hook] halo_hook %s vlight fd=%d\n", HALO_VERSION, g_fd);
    {
        struct stat vst;
        if (g_fd >= 0 && fstat(g_fd, &vst) == 0 && S_ISCHR(vst.st_mode)) {
            g_vlight_rdev = vst.st_rdev;
            g_vlight_ref_ok = 1;
        } else if (stat("/dev/vlight", &vst) == 0 && S_ISCHR(vst.st_mode)) {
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
    pthread_t ta;
    int have_anim = 0;
    int have_watcher = (pthread_create(&tw, NULL, watcher, NULL) == 0);
    if (!have_watcher) {
        fprintf(stderr, "[hook] watcher thread create failed, refusing to attach\n");
        pthread_sigmask(SIG_UNBLOCK, &sigs, NULL);
        if (g_fd >= 0) close(g_fd);
        if (g_lock_fd >= 0) close(g_lock_fd);
        return 4;
    }
    // 帧线程与 watcher 都在信号屏蔽区内创建（信号只由主线程处理）。
    // 创建失败只降级动画功能，不影响执行器原有的 prefs/ptrace 主流程。
    if (pthread_create(&ta, NULL, anim_thread, NULL) == 0) {
        have_anim = 1;
        g_anim_thread_ok = 1;
    } else {
        fprintf(stderr, "[anim] thread create failed; animation disabled\n");
    }
    pthread_sigmask(SIG_UNBLOCK, &sigs, NULL);

    // 启动先按基础效果点一次
    apply_effective("boot");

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
        g_eff_fp[0] = 0;
        pthread_mutex_unlock(&g_lock);
        // 目标仍在运行时先下发；绝不在 PTRACE_ATTACH 停住目标之后等待 I/O 锁。
        apply_effective("attach");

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
            ptrace(PTRACE_DETACH, pid, NULL, NULL);
            usleep(500000);
            pid = -1;
            continue;
        }
        if (!process_identity_ok(pid) || count_threads(pid) != 1) {
            fprintf(stderr, "[hook] target identity/thread count changed before attach settled; detaching\n");
            ptrace(PTRACE_DETACH, pid, NULL, NULL);
            usleep(500000);
            pid = -1;
            continue;
        }
        fprintf(stderr, "[hook] attached pid=%d threads=%d\n", pid, threads);

        if (ptrace(PTRACE_SETOPTIONS, pid, NULL, (void *)PTRACE_O_TRACESYSGOOD) != 0) {
            fprintf(stderr, "[hook] SETOPTIONS pid=%d failed errno=%d (%s)\n",
                    pid, errno, strerror(errno));
            ptrace(PTRACE_DETACH, pid, NULL, NULL);
            usleep(500000);
            pid = -1;
            continue;
        }
        if (ptrace(PTRACE_SYSCALL, pid, NULL, NULL) != 0) {
            fprintf(stderr, "[hook] PTRACE_SYSCALL(init) pid=%d failed errno=%d (%s)\n",
                    pid, errno, strerror(errno));
            ptrace(PTRACE_DETACH, pid, NULL, NULL);
            pid = -1;
            continue;
        }
        pthread_mutex_lock(&g_lock);
        g_attached = 1;
        g_intercept_ok = 1;
        g_target_pid = pid;
        g_threads = threads;
        g_trace_bad = 0;
        // 强制 watcher 在目标恢复运行后重新下发一次，避免在目标停住时等锁。
        g_eff_fp[0] = 0;
        pthread_mutex_unlock(&g_lock);

        int gone = 0;
        int dead = 0;   // 目标已经退出并被 waitpid 收走
        while (!g_stop && !gone) {
            pid_t t = waitpid(pid, &st, __WALL);
            if (t < 0) {
                if (errno == EINTR) continue;
                if (errno == ECHILD) dead = 1;
                fprintf(stderr, "[hook] waitpid pid=%d failed errno=%d (%s)\n",
                        pid, errno, strerror(errno));
                gone = 1;
                break;
            }
            if (WIFEXITED(st) || WIFSIGNALED(st)) { gone = 1; dead = 1; break; }
            if (!WIFSTOPPED(st)) continue;

            pthread_mutex_lock(&g_lock);
            int trace_bad = g_trace_bad;
            pthread_mutex_unlock(&g_lock);
            if (trace_bad) {
                fprintf(stderr, "[hook] target thread count changed while tracing; detaching\n");
                gone = 1;
                break;
            }

            int sig = WSTOPSIG(st);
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
                    gone = 1;
                } else if (si.op == PTRACE_SYSCALL_INFO_ENTRY) {
                    long nr = (long)si.entry.nr;
                    unsigned int cmd = (unsigned int)si.entry.args[1];
                    int hit = 0;
                    if (nr == 29) {
                        note_cmd(cmd);
                        int em = effective_mode_snapshot();
                        if (is_official_effect_cmd(cmd)) {
                            // 官方下发：只有“光环开着 + block 调试”才拦；
                            // 光环关闭（含 stage 关闭）一律放行，官方灯效必须可用。
                            // 动画在播时也拦官方效果命令（不依赖 filter=block 文件），
                            // 避免通知灯/侧边灯把动画顶掉；关灯（em==11）仍放行。
                            if ((g_block_set || g_anim_playing) && em != 11) {
                                hit = 1;
                            }
                        } else if ((cmd & 0xFFFFu) == 0x760Fu) {
                            // 0x760F 和带方向/长度位的 0x4020760F 都是 STOP（OOS6 HAL 两种都会发）。
                            // 只有我们的效果在播时才拦 STOP。光环关闭时完全
                            // 放行官方 STOP，避免官方氛围光效关不掉。
                            if (em != 11) {
                                hit = 1;
                            }
                        }
                    }
                    if (hit && !fd_is_vlight(pid, (unsigned long)si.entry.args[0])) {
                        hit = 0;
                    }
                    if (hit) {
                        struct user_pt_regs regs;
                        if (regs_read(pid, &regs) != 0) {
                            fprintf(stderr, "[hook] GETREGSET pid=%d failed errno=%d (%s)\n",
                                    pid, errno, strerror(errno));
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
                }
            }
            int deliver = 0;
            if (sig != (SIGTRAP | 0x80) && sig != SIGSTOP && sig != SIGTRAP) deliver = sig;
            if (ptrace(PTRACE_SYSCALL, pid, NULL, (void *)(long)deliver) != 0) {
                fprintf(stderr, "[hook] PTRACE_SYSCALL pid=%d failed errno=%d (%s)\n",
                        pid, errno, strerror(errno));
                gone = 1;
                break;
            }
        }
        // 尝试 DETACH。目标仍在运行或已被收走时失败是正常的，进程退出时内核会
        // 自动解除剩余跟踪关系；失败时短暂重试，并把状态降到“未接管”。
        if (!dead) {
            int dr = -1;
            for (int i = 0; i < 3; i++) {
                dr = ptrace(PTRACE_DETACH, pid, NULL, NULL);
                if (dr == 0) break;
                usleep(50000);
            }
            if (dr != 0)
                fprintf(stderr, "[hook] detach pid=%d failed errno=%d (%s)\n",
                        pid, errno, strerror(errno));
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
    if (have_anim) pthread_join(ta, NULL);
    if (g_fd >= 0) close(g_fd);
    if (g_lock_fd >= 0) close(g_lock_fd);
    return 0;
}
