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

    // 心跳周期固定 1.2s，period 变化同样不应重发。
    mode_code = 2;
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
    swap_doc = "<map><int name=\"mode\" value=\"2\" /></map>";
    swap_at = ms + 1000;
    end_time = ms + 4000;
    watcher(NULL);
    assert(attempts > 1 && mode_code == 2);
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
    puts("runtime: off / retry / recovery OK");
    return 0;
}
