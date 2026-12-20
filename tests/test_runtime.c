// 仅运行宿主机状态机。时钟、文件和灯光 I/O 全部替代，不运行执行器入口。
#define PREFS "mock.xml"
#define main unused_executor
#include "../src/halo_hook_pub.c"
#undef main
#include <assert.h>

static int sets, stops, fail, attempts, read_started;
static long long ms, readable_after, end_time;
static const char doc[] = "<map><int name=\"mode\" value=\"1\" /></map>";

int __wrap_clock_gettime(clockid_t id, struct timespec *t) {
    (void)id;
    t->tv_sec = ms / 1000;
    t->tv_nsec = (ms % 1000) * 1000000;
    return 0;
}
int __wrap_usleep(useconds_t us) {
    ms += us / 1000;
    if (ms >= end_time) g_stop = 1;
    return 0;
}
int __wrap_stat(const char *path, struct stat *st) {
    assert(!strcmp(path, PREFS));
    memset(st, 0, sizeof(*st));
    st->st_size = sizeof(doc) - 1;
    st->st_ino = 10;
    return 0;
}
int __wrap_open(const char *path, int flags, ...) {
    (void)flags;
    if (!strcmp(path, PREFS)) {
        attempts++;
        if (ms >= readable_after) return 101;
    }
    errno = EIO;
    return -1;
}
int __wrap_fstat(int fd, struct stat *st) {
    assert(fd == 101);
    memset(st, 0, sizeof(*st));
    st->st_mode = S_IFREG;
    st->st_size = sizeof(doc) - 1;
    return 0;
}
ssize_t __wrap_read(int fd, void *buf, size_t n) {
    assert(fd == 101 && n >= sizeof(doc));
    if (read_started) { read_started = 0; return 0; }
    read_started = 1;
    memcpy(buf, doc, sizeof(doc) - 1);
    return sizeof(doc) - 1;
}
int __wrap_close(int fd) { assert(fd == 101); return 0; }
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
    stops = attempts = 0;
    readable_after = ms + outage;
    end_time = ms + 10000;
    watcher(NULL);
    assert(attempts > 1 && mode_code == 1 && stops == expected_stops && g_apply_ok);
}

int main(void) {
    g_fd = 123;
    g_proto_v6 = 0;
    ms = 60000;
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
    puts("runtime: off / retry / recovery OK");
    return 0;
}
