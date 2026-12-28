// 仅运行宿主机状态机。时钟、文件和灯光 I/O 全部替代，不运行执行器入口。
#define PREFS "mock.xml"
#define OWNED_PATH "mock_owned"
#define main unused_executor
#include "../src/halo_hook_pub.c"
#undef main
#include <assert.h>

static int sets, stops, fail, attempts, read_started;
static long long ms, readable_after, end_time;
static char doc[512] = "<map><int name=\"mode\" value=\"1\" /></map>";
static size_t doc_len;
static long long doc_mtime_ms = 1000;
static int mock_owned;
static long long swap_at = -1;
static const char *swap_doc;
static long long missing_from = -1, missing_until = -1;

static void set_mock_doc(const char *s) {
    snprintf(doc, sizeof(doc), "%s", s);
    doc_len = strlen(doc);
}

int __wrap_clock_gettime(clockid_t id, struct timespec *t) {
    (void)id;
    t->tv_sec = ms / 1000;
    t->tv_nsec = (ms % 1000) * 1000000;
    return 0;
}
int __wrap_usleep(useconds_t us) {
    ms += us / 1000;
    if (swap_at >= 0 && ms >= swap_at) {
        swap_at = -1;
        set_mock_doc(swap_doc);
        doc_mtime_ms += 1000;
    }
    if (ms >= end_time) g_stop = 1;
    return 0;
}
int __wrap_stat(const char *path, struct stat *st) {
    assert(!strcmp(path, PREFS));
    if (missing_from >= 0 && ms >= missing_from &&
        (missing_until < 0 || ms < missing_until)) {
        errno = ENOENT;
        return -1;
    }
    memset(st, 0, sizeof(*st));
    st->st_size = doc_len;
    st->st_ino = 10;
    st->st_mtim.tv_sec = doc_mtime_ms / 1000;
    st->st_mtim.tv_nsec = (doc_mtime_ms % 1000) * 1000000;
    return 0;
}
int __wrap_open(const char *path, int flags, ...) {
    if (!strcmp(path, OWNED_PATH)) {
        if ((flags & O_ACCMODE) == O_RDONLY) {
            if (mock_owned) return 104;
        } else {
            return 104;
        }
        errno = ENOENT;
        return -1;
    }
    if (!strcmp(path, PREFS)) {
        attempts++;
        if (ms >= readable_after) return 101;
    }
    errno = EIO;
    return -1;
}
int __wrap_fstat(int fd, struct stat *st) {
    if (fd == 123) {
        memset(st, 0, sizeof(*st));
        st->st_mode = S_IFCHR;
        st->st_rdev = 7;
        return 0;
    }
    assert(fd == 101);
    memset(st, 0, sizeof(*st));
    st->st_mode = S_IFREG;
    st->st_size = doc_len;
    return 0;
}
ssize_t __wrap_read(int fd, void *buf, size_t n) {
    assert(fd == 101 && n >= doc_len);
    if (read_started) { read_started = 0; return 0; }
    read_started = 1;
    memcpy(buf, doc, doc_len);
    return doc_len;
}
ssize_t __wrap_write(int fd, const void *buf, size_t n) {
    (void)buf;
    if (fd == 104) { mock_owned = 1; return (ssize_t)n; }
    errno = EBADF;
    return -1;
}
int __wrap_fsync(int fd) { return fd == 104 ? 0 : -1; }
int __wrap_unlink(const char *path) {
    if (!strcmp(path, OWNED_PATH)) { mock_owned = 0; return 0; }
    errno = ENOENT;
    return -1;
}
int __wrap_close(int fd) { assert(fd == 101 || fd == 104); return 0; }
int __wrap_ioctl(int fd, unsigned long cmd, ...) {
    assert(fd == 123);
    if (cmd == CMD_STOP) stops++;
    else { assert(cmd == CMD_SET); sets++; }
    if (fail) { errno = EIO; return -1; }
    return 0;
}

static void check_apply(int mode, int expected_sets, int expected_stops, int expected_ok) {
    mode_code = mode;
    sets = stops = 0;
    apply_effective("retry");
    assert(sets == expected_sets && stops == expected_stops && g_apply_ok == expected_ok);
}

static void check_recovery(long long outage, int expected_stops) {
    g_stop = 0;
    sets = stops = attempts = 0;
    readable_after = ms + outage;
    end_time = ms + 10000;
    watcher(NULL);
    assert(attempts > 1 && mode_code == 1 && stops == expected_stops && g_apply_ok);
    if (expected_stops > 0) assert(sets > 0);  // 超过宽限灭灯后，配置恢复必须重新点亮
}

static void check_fingerprint_normalized(void) {
    // 常亮不看 period：改速度不应触发重复 SET。
    mode_code = 0;
    speed_ms = 2000;
    sets = stops = 0;
    apply_effective("init");
    assert(sets == 1);
    speed_ms = 5000;
    sets = stops = 0;
    apply_effective("retry");
    assert(sets == 0);

    // 脉冲周期固定 0.9s，period 变化同样不应重发。
    mode_code = 3;
    sets = stops = 0;
    apply_effective("init");
    assert(sets == 1);
    speed_ms = 4000;
    sets = stops = 0;
    apply_effective("retry");
    assert(sets == 0);

    // 显式 force 时，即使指纹相同也必须重发一次。
    g_force_reapply = 1;
    sets = stops = 0;
    apply_effective("attach");
    assert(sets == 1);
    sets = stops = 0;
    apply_effective("retry");
    assert(sets == 0);
}

static void check_shutdown_release(void) {
    g_may_own_light = 0;
    mode_code = 1;
    sets = stops = 0;
    shutdown_release_light();
    assert(sets == 0 && stops == 0);

    g_may_own_light = 1;
    mode_code = 1;
    sets = stops = 0;
    shutdown_release_light();
    assert(sets == 1 && stops == 1 && !g_may_own_light && mode_code == 11);
}

static void check_close_handoff_decision(void) {
    // 关闭态且已没有任何自有灯效：官方的 SET / STOP 全部放行。
    assert(ptrace_block_decision(11, 0, 0, 0, 0x7612u) == 0);
    assert(ptrace_block_decision(11, 1, 0, 0, 0x7612u) == 0);
    assert(ptrace_block_decision(11, 0, 0, 0, 0x760fu) == 0);
    // 关闭态但本进程仍持有灯效：关闭 STOP 发完前继续拦截，避免误杀官方新效果。
    assert(ptrace_block_decision(11, 0, 1, 0, 0x7612u) == 1);
    assert(ptrace_block_decision(11, 0, 1, 0, 0x760fu) == 1);
    assert(ptrace_block_decision(11, 0, 1, 1, 0x760fu) == 1);
    // 开启态：默认只拦 STOP；官方场景接管后放行它自己的收尾 STOP。
    assert(ptrace_block_decision(1, 0, 1, 0, 0x7612u) == 0);
    assert(ptrace_block_decision(1, 0, 1, 0, 0x760fu) == 1);
    assert(ptrace_block_decision(1, 0, 1, 1, 0x7612u) == 0);
    assert(ptrace_block_decision(1, 0, 1, 1, 0x760fu) == 0);
    // block 模式同时拦效果命令和 STOP，即使错误地带着接管标记也不放行。
    assert(ptrace_block_decision(1, 1, 1, 0, 0x7612u) == 1);
    assert(ptrace_block_decision(1, 1, 1, 0, 0x760fu) == 1);
    assert(ptrace_block_decision(1, 1, 1, 1, 0x760fu) == 1);
    // 查询周期始终放行。
    assert(ptrace_block_decision(1, 1, 1, 0, 0x7610u) == 0);
    assert(ptrace_block_decision(11, 1, 1, 0, 0x7610u) == 0);
    assert(is_stop_cmd(0x760fu));
    assert(is_stop_cmd(0x4020760fu));
    assert(!is_stop_cmd(0x7610u));
}

static void check_owned_marker_startup_and_exit(void) {
    owned_marker_set(0);
    atomic_store(&g_may_own_light, 0);
    assert(!owned_marker_present());

    // 上次遗留 owned 标记 + 当前关闭：启动时补发一次关闭并清标记。
    owned_marker_set(1);
    assert(mock_owned && owned_marker_present());
    atomic_store(&g_may_own_light, owned_marker_present());
    mode_code = 11;
    g_apply_ok = 0;
    g_eff_fp[0] = 0;
    sets = stops = 0;
    apply_effective("boot");
    assert(sets == 1 && stops == 1);
    assert(!atomic_load(&g_may_own_light) && !mock_owned && !owned_marker_present());

    // 没有 owned 的关闭态不重复发包。
    mode_code = 11;
    sets = stops = 0;
    apply_effective("boot");
    assert(sets == 0 && stops == 0);

    // 开启效果写入标记；退出路径清标记并归还系统。
    mode_code = 1;
    atomic_store(&g_may_own_light, 0);
    sets = stops = 0;
    apply_effective("init");
    assert(mock_owned && atomic_load(&g_may_own_light));
    sets = stops = 0;
    shutdown_release_light();
    assert(sets == 1 && stops == 1);
    assert(!mock_owned && !atomic_load(&g_may_own_light));
}

static void check_watcher_mtime_change(void) {
    set_mock_doc("<map><int name=\"mode\" value=\"1\" /></map>");
    doc_mtime_ms = 2000;
    mode_code = 1;
    g_stop = 0;
    readable_after = ms;
    attempts = 0;
    swap_doc = "<map><int name=\"mode\" value=\"3\" /></map>";
    swap_at = ms + 1000;
    end_time = ms + 4000;
    watcher(NULL);
    assert(attempts > 1 && mode_code == 3);
    assert(swap_at < 0);
}

static void check_watcher_stat_missing_and_recovery(void) {
    set_mock_doc("<map><int name=\"mode\" value=\"1\" /></map>");
    doc_mtime_ms = 3000;
    mode_code = 1;
    g_stop = 0;
    readable_after = ms;
    sets = stops = 0;
    missing_from = ms + 500;
    missing_until = ms + 7000;
    end_time = ms + 11000;
    watcher(NULL);
    assert(stops > 0 && mode_code == 1 && g_apply_ok);
    missing_from = missing_until = -1;
}

static void prep_mode(effect_cfg *cfg, effect_packet *pkt, int mode, int period) {
    memset(cfg, 0, sizeof(*cfg));
    for (int i = 0; i < 4; i++) cfg->bright[i] = 100;
    cfg->colors[0] = cfg->colors[1] = cfg->colors[2] = cfg->colors[3] = 0xFFFFFFFFu;
    cfg->amp = 100;
    cfg->period = period;
    cfg->mode = mode;
    cfg->lamp_off_mask = 0;
    prepare_effect(cfg, pkt);
}

static void check_official_copy_packets(void) {
    effect_cfg cfg;
    effect_packet pkt;

    // 12 频闪：官方 strobe = FlowingSegment，WorkMode 8，底层 type 6，
    // 每颗灯 stages=[0,period,0,0]。
    prep_mode(&cfg, &pkt, 12, 1000);
    assert(pkt.type == 6);
    assert(pkt.tt == 0 && pkt.repeat == -1);
    for (int i = 0; i < 4; i++) {
        assert(pkt.tl[i][0] == 0 && pkt.tl[i][1] == 1000);
        assert(pkt.tl[i][2] == 0 && pkt.tl[i][3] == 0);
        assert(pkt.ul[i] == 0);
    }

    // 13 追逐：官方 marquee subtype 0，WorkMode 6，底层 type 4。
    prep_mode(&cfg, &pkt, 13, 1000);
    assert(pkt.type == 4);
    assert(pkt.tl[0][1] == 250 && pkt.tl[0][3] == 750);
    assert(pkt.tl[1][3] == 500 && pkt.tl[2][3] == 250 && pkt.tl[3][3] == 0);
    assert(pkt.ul[0] == 0 && pkt.ul[1] == 250 && pkt.ul[2] == 500 && pkt.ul[3] == 750);

    // Type 7–10 在驱动里无效果 / 不可用：执行器不能把越界 work_mode 原样下发。
    for (int wm = 7; wm <= 10; wm++) {
        prep_mode(&cfg, &pkt, 1, 1000);
        cfg.work_mode_on = 1;
        cfg.work_mode = wm;
        prepare_effect(&cfg, &pkt);
        assert(pkt.type == 4); // 退回 mode 1 的底层 type 4，而不是 7–10
        assert(pkt.repeat == -1);
    }
    // 0–6 的 work_mode 仍正常覆盖。
    prep_mode(&cfg, &pkt, 1, 1000);
    cfg.work_mode_on = 1;
    cfg.work_mode = 6;
    prepare_effect(&cfg, &pkt);
    assert(pkt.type == 6);

    // 14 双闪：官方 marquee subtype 1。
    prep_mode(&cfg, &pkt, 14, 1000);
    assert(pkt.type == 4);
    assert(pkt.tl[0][0] == 142 && pkt.tl[0][1] == 214);
    assert(pkt.tl[0][3] == 500 && pkt.tl[1][3] == 0);
    assert(pkt.tl[2][3] == 500 && pkt.tl[3][3] == 0);
    assert(pkt.ul[0] == 0 && pkt.ul[1] == 500 && pkt.ul[2] == 0 && pkt.ul[3] == 500);

    // 1 呼吸（替换旧 1/2/15/19）：官方 marquee subtype 2。
    prep_mode(&cfg, &pkt, 1, 1000);
    assert(pkt.type == 4);
    for (int i = 0; i < 4; i++) {
        assert(pkt.tl[i][0] == 320 && pkt.tl[i][1] == 150);
        assert(pkt.tl[i][2] == 320 && pkt.tl[i][3] == 210);
        assert(pkt.ul[i] == 0);
    }
    // 旧 2/15/19 数据仍按同一呼吸参数播放（兼容旧 App / 旧存盘）。
    int legacy_modes[] = {2, 15, 19};
    for (int li = 0; li < 3; li++) {
        prep_mode(&cfg, &pkt, legacy_modes[li], 1000);
        assert(pkt.type == 4);
        for (int i = 0; i < 4; i++) {
            assert(pkt.tl[i][0] == 320 && pkt.tl[i][1] == 150);
            assert(pkt.tl[i][2] == 320 && pkt.tl[i][3] == 210);
            assert(pkt.ul[i] == 0);
        }
    }

    // 16 方波：官方 marquee subtype 3。
    prep_mode(&cfg, &pkt, 16, 1000);
    assert(pkt.type == 4);
    for (int i = 0; i < 4; i++) {
        assert(pkt.tl[i][0] == 20 && pkt.tl[i][1] == 500);
        assert(pkt.tl[i][2] == 20 && pkt.tl[i][3] == 500 && pkt.ul[i] == 0);
    }

    // 17 彗星：官方 marquee subtype 4。
    prep_mode(&cfg, &pkt, 17, 1000);
    assert(pkt.type == 4);
    for (int i = 0; i < 4; i++) {
        assert(pkt.tl[i][0] == 40 && pkt.tl[i][1] == 60);
        assert(pkt.tl[i][2] == 320 && pkt.tl[i][3] == 580 && pkt.ul[i] == 0);
    }

    // 18 交替：官方 marquee subtype 5，points 走默认分支、offsets 全 0。
    prep_mode(&cfg, &pkt, 18, 1000);
    assert(pkt.type == 4);
    assert(pkt.tl[0][3] == 750 && pkt.tl[1][3] == 500);
    assert(pkt.tl[2][3] == 250 && pkt.tl[3][3] == 0);
    for (int i = 0; i < 4; i++) assert(pkt.ul[i] == 0);

    // 20 潮汐 / 21 星火：自研的逐灯错峰版本。
    prep_mode(&cfg, &pkt, 20, 1000);
    assert(pkt.type == 4);
    assert(pkt.tl[0][0] == 320 && pkt.tl[0][1] == 150);
    assert(pkt.tl[0][3] == 210);
    assert(pkt.ul[0] == 0 && pkt.ul[1] == 250 && pkt.ul[2] == 500 && pkt.ul[3] == 750);
    prep_mode(&cfg, &pkt, 21, 1000);
    assert(pkt.type == 4);
    // 21 星火改为追逐；不再借官方彗星（subtype 4）。
    assert(pkt.tl[0][1] == 250 && pkt.tl[0][3] == 750);
    assert(pkt.ul[0] == 0 && pkt.ul[1] == 250 && pkt.ul[2] == 500 && pkt.ul[3] == 750);

    // 22 涟漪：窄脉冲 + 1/8 周期递进相位。
    prep_mode(&cfg, &pkt, 22, 1000);
    assert(pkt.type == 4);
    for (int i = 0; i < 4; i++) {
        assert(pkt.tl[i][0] == 60 && pkt.tl[i][1] == 60);
        assert(pkt.tl[i][2] == 120 && pkt.tl[i][3] == 760);
    }
    assert(pkt.ul[0] == 0 && pkt.ul[1] == 125 && pkt.ul[2] == 250 && pkt.ul[3] == 375);

    // 25 星环：0/2 与 1/3 两组交替。
    prep_mode(&cfg, &pkt, 25, 1000);
    assert(pkt.type == 4);
    assert(pkt.tl[0][3] == 700);
    assert(pkt.ul[0] == 0 && pkt.ul[1] == 500 && pkt.ul[2] == 0 && pkt.ul[3] == 500);

    // 30 风铃：逐灯不同包络 + 2/7 相位。
    prep_mode(&cfg, &pkt, 30, 1000);
    assert(pkt.type == 4);
    assert(pkt.tl[0][0] == 30 && pkt.tl[0][3] == 820);
    assert(pkt.tl[1][0] == 50 && pkt.tl[1][1] == 40);
    assert(pkt.tl[3][3] == 750);
    assert(pkt.ul[0] == 0 && pkt.ul[1] == 285 && pkt.ul[2] == 571 && pkt.ul[3] == 714);

    // 31 阶梯：逐灯加宽包络。
    prep_mode(&cfg, &pkt, 31, 1000);
    assert(pkt.type == 4);
    assert(pkt.tl[0][0] == 40 && pkt.tl[3][0] == 160 && pkt.tl[3][1] == 320);
    assert(pkt.ul[0] == 0 && pkt.ul[1] == 250 && pkt.ul[2] == 500 && pkt.ul[3] == 750);

    // 22–31 每个图案参数都必须与其它图案不同（防止抄错分支）。
    for (int m = 22; m <= 31; m++) {
        effect_packet a, b;
        prep_mode(&cfg, &a, m, 1000);
        for (int om = 22; om <= 31; om++) {
            if (om == m) continue;
            prep_mode(&cfg, &b, om, 1000);
            assert(memcmp(&a, &b, sizeof(a)) != 0);
        }
    }
}

static void check_custom_fx_packets(void) {
    effect_cfg cfg;
    effect_packet pkt;
    memset(custom_fx_on, 0, sizeof(custom_fx_on));
    memset(custom_fx, 0, sizeof(custom_fx));
    int def[4][5] = {
            {10, 20, 30, 40, 0},
            {20, 10, 20, 50, 25},
            {5, 5, 10, 80, 50},
            {25, 25, 25, 25, 75}
    };
    memcpy(custom_fx[0], def, sizeof(def));
    custom_fx_on[0] = 1;
    prep_mode(&cfg, &pkt, 32, 1000);
    assert(pkt.type == 4 && pkt.tt == 0 && pkt.repeat == -1);
    assert(pkt.tl[0][0] == 100 && pkt.tl[0][1] == 200);
    assert(pkt.tl[0][2] == 300 && pkt.tl[0][3] == 400 && pkt.ul[0] == 0);
    assert(pkt.tl[1][0] == 200 && pkt.tl[1][3] == 500 && pkt.ul[1] == 250);
    assert(pkt.tl[3][0] == 250 && pkt.tl[3][3] == 250 && pkt.ul[3] == 750);
    // 四段权重按比例归一：总和 200 时仍铺满一个周期。
    int def2[4][5] = {
            {20, 40, 60, 80, 0},
            {20, 10, 20, 50, 25},
            {5, 5, 10, 80, 50},
            {25, 25, 25, 25, 75}
    };
    memcpy(custom_fx[0], def2, sizeof(def2));
    prep_mode(&cfg, &pkt, 32, 1000);
    assert(pkt.tl[0][0] == 100 && pkt.tl[0][1] == 200);
    assert(pkt.tl[0][2] == 300 && pkt.tl[0][3] == 400);
    // 未启用的 slot 不再按自制模式下发。
    custom_fx_on[0] = 0;
    memset(custom_fx, 0, sizeof(custom_fx));
}

static void check_custom_plus_packets(void) {
    effect_cfg cfg;
    effect_packet pkt;
    memset(custom_plus_on, 0, sizeof(custom_plus_on));
    memset(custom_plus, 0, sizeof(custom_plus));
    custom_plus_cfg *px = &custom_plus[0];
    px->type = 4;
    px->colors[0] = 0xFFFFFFFFu;
    px->colors[1] = 0xFFFF0000u;
    px->colors[2] = 0xFF00FF00u;
    px->colors[3] = 0xFF0000FFu;
    px->bright[0] = 50; px->bright[1] = 100; px->bright[2] = 0; px->bright[3] = 100;
    px->off_mask = 1;
    px->tl[0][0] = 100; px->tl[0][1] = 200; px->tl[0][2] = 300; px->tl[0][3] = 400;
    px->ul[0] = 50;
    px->tl[3][0] = 60000; px->tl[3][1] = 0; px->tl[3][2] = 0; px->tl[3][3] = 1;
    px->ul[3] = 2;
    px->tt = 12345;
    custom_plus_on[0] = 1;
    prep_mode(&cfg, &pkt, 40, 2000);
    assert(pkt.type == 4 && pkt.q8 == 0);
    // +292 是 fallback 配置 id，不是循环次数；Ultra 永远只发 -1（正常 Type 分发）。
    assert(pkt.tt == 57 && pkt.repeat == -1);
    assert(pkt.colors[0] == 0u);
    assert(pkt.colors[1] == 0xFFFF0000u);
    assert(pkt.colors[2] == 0u);
    assert(pkt.colors[3] == 0xFF0000FFu);
    assert(pkt.tl[0][0] == 100 && pkt.tl[0][1] == 200);
    assert(pkt.tl[0][2] == 300 && pkt.tl[0][3] == 400 && pkt.ul[0] == 50);
    assert(pkt.tl[3][0] == 60000 && pkt.tl[3][3] == 1 && pkt.ul[3] == 2);
    // 即使全局配置被污染成越界值，下发前仍会被钳制到安全范围。
    memset(px, 0, sizeof(*px));
    px->type = 99;
    px->tt = -5;
    px->colors[0] = 0xFFFFFFFFu;
    px->bright[0] = 500;
    px->off_mask = 0;
    px->tl[0][0] = -10;
    px->tl[0][1] = 70000;
    px->tl[0][2] = 20;
    px->tl[0][3] = 30;
    px->ul[0] = 90000;
    prep_mode(&cfg, &pkt, 40, 2000);
    assert(pkt.type == 6 && pkt.tt == 0 && pkt.repeat == -1);
    assert(pkt.colors[0] == 0xFFFFFFFFu);
    assert(pkt.tl[0][0] == 0 && pkt.tl[0][1] == 60000);
    assert(pkt.tl[0][2] == 20 && pkt.tl[0][3] == 30 && pkt.ul[0] == 60000);
    custom_plus_on[0] = 0;
    memset(custom_plus, 0, sizeof(custom_plus));
}

int main(void) {
    g_fd = 123;
    g_proto_v6 = 0;
    ms = 60000;
    doc_len = strlen(doc);
    check_apply(11, 0, 0, 1); // 冷启动已关
    check_apply(1, 1, 0, 1);
    check_apply(11, 1, 1, 1);
    bright[0] = 80;
    cols[0] = 0xff112233;
    g_force_reapply = 1;
    check_apply(11, 0, 0, 1); // 改参数 + 重连
    check_apply(1, 1, 0, 1);
    fail = 1;
    check_apply(5, 1, 0, 0);
    fail = 0;
    check_apply(1, 1, 0, 1); // A 成功、B 失败、回 A 必须重发
    check_apply(1, 0, 0, 1);
    parse_stages("11:123456:500;11:654321:500");
    check_apply(1, 1, 1, 1);
    g_stage_idx = 1;
    check_apply(1, 0, 0, 1);
    parse_stages("");
    check_apply(1, 1, 0, 1);
    check_recovery(1000, 0);
    check_recovery(7000, 1);
    check_fingerprint_normalized();
    check_shutdown_release();
    check_close_handoff_decision();
    check_owned_marker_startup_and_exit();
    check_watcher_mtime_change();
    check_watcher_stat_missing_and_recovery();
    check_official_copy_packets();
    check_custom_fx_packets();
    check_custom_plus_packets();
    puts("runtime: off / retry / recovery OK");
    return 0;
}
