#define PREFS "/tmp/halo-prefs-test.xml"
/* 测试时把动画控制文件候选路径重定向到 /tmp，避免碰真机的 App 外部目录。 */
#define ANIM_PATH        "/tmp/halo-anim-test.ctrl"
#define ANIM_SCRIPT_PATH "/tmp/halo-anim-test.script"
#define main halo_executor_main
#include "../src/halo_hook_pub.c"
#undef main

#include <assert.h>

static void put_file(const char *text) {
    FILE *f = fopen(PREFS, "wb");
    assert(f != NULL);
    assert(fputs(text, f) >= 0);
    assert(fclose(f) == 0);
}

static void put_doc(const char *stages, const char *stages2) {
    char xml[8192];
    int n = snprintf(xml, sizeof(xml),
            "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n"
            "<map>\n"
            "    <int name=\"mode\" value=\"5\" />\n"
            "    <int name=\"p0\" value=\"287454020\" />\n"
            "    <int name=\"b0\" value=\"150\" />\n"
            "    <int name=\"speed_ms\" value=\"1500\" />\n"
            "    <int name=\"work_mode_on\" value=\"1\" />\n"
            "    <int name=\"work_mode\" value=\"7\" />\n"
            "    <string name=\"work_timing_7\">1,2,3,4,5;6,7,8,9,10;11,12,13,14,15;16,17,18,19,20</string>\n"
            "    <string name=\"work_mode_name_0\">name=\"mode\" value=\"1</string>\n"
            "    <string name=\"work_mode_name_1\">&lt;int name=\"mode\" value=\"9\" /&gt;</string>\n"
            "    <string name=\"stages\">%s</string>\n"
            "    <string name=\"stages2\">%s</string>\n"
            "    <int name=\"stage_on\" value=\"1\" />\n"
            "    <int name=\"stage_loop\" value=\"0\" />\n"
            "</map>\n", stages, stages2);
    assert(n > 0 && n < (int)sizeof(xml));
    put_file(xml);
}

/* ---------- 实时动画（halo_anim.h）测试辅助 ---------- */
static const char *ANIM_APP = "/tmp/halo-anim-test.ctrl";
static const char *ANIM_SCRIPT = "/tmp/halo-anim-test.script";

static void anim_put(const char *path, const char *text, time_t sec) {
    char tmp[256];
    snprintf(tmp, sizeof(tmp), "%s.tmp", path);
    FILE *f = fopen(tmp, "wb");
    assert(f != NULL);
    assert(fputs(text, f) >= 0);
    assert(fclose(f) == 0);
    assert(rename(tmp, path) == 0);
    struct timespec ts[2];
    ts[0].tv_sec = sec; ts[0].tv_nsec = 0;
    ts[1].tv_sec = sec; ts[1].tv_nsec = 0;
    assert(utimensat(AT_FDCWD, path, ts, 0) == 0);
}

static void anim_reset(void) {
    unlink(ANIM_APP);
    unlink(ANIM_SCRIPT);
    pthread_mutex_lock(&g_anim_lock);
    memset(&g_anim, 0, sizeof(g_anim));
    pthread_mutex_unlock(&g_anim_lock);
    g_anim_playing = 0;
    g_anim_thread_ok = 1;
    pthread_mutex_lock(&g_lock);
    g_eff_fp[0] = 0;
    pthread_mutex_unlock(&g_lock);
}

static void anim_set_mode(int m) {
    pthread_mutex_lock(&g_lock);
    mode_code = m;
    pthread_mutex_unlock(&g_lock);
}

typedef struct {
    int req, on, pat, speed, bright, err, supp, playing;
    long long rev;
} anim_snap;

static anim_snap anim_snap_get(void) {
    anim_snap s;
    memset(&s, 0, sizeof(s));
    pthread_mutex_lock(&g_anim_lock);
    s.req = g_anim.req;
    s.on = g_anim.enable;
    s.pat = g_anim.pattern;
    s.speed = g_anim.speed_ms;
    s.bright = g_anim.bright;
    s.err = g_anim.file_err;
    s.supp = g_anim.suppressed;
    s.rev = g_anim.rev;
    s.playing = g_anim_playing;
    pthread_mutex_unlock(&g_anim_lock);
    return s;
}

/* 纯逻辑：控制文件解析、5 类图案帧、读取层（不碰硬件）。 */
static void test_anim_engine(void) {
    halo_anim_cfg c;
    uint32_t out[4];

    assert(halo_anim_parse("HALOANIM 1\non=1\npattern=trail\nspeed_ms=1600\nbright=85\n"
                           "c0=FF112233\nc1=445566\nc2=FF778899\nc3=FFAABBCC\nrev=42\n", &c) == 0);
    assert(c.on == 1 && c.pattern == HA_PAT_TRAIL && c.speed_ms == 1600 && c.bright == 85);
    assert(c.colors[0] == 0xFF112233u && c.colors[1] == 0xFF445566u && c.rev == 42);
    assert(halo_anim_parse("HALOANIM 1\non=1\nspeed_ms=1\nbright=999\n", &c) == 0);
    assert(c.speed_ms == 100 && c.bright == 100);
    assert(halo_anim_parse("HALOANIM 1\non=0\npattern=2\nfuture_key=x\n", &c) == 0);
    assert(c.pattern == HA_PAT_TRAIL && c.on == 0);
    assert(halo_anim_parse("HALOANIM 2\non=1\n", &c) == -HA_ERR_VERSION);
    assert(halo_anim_parse("HALOANIM 1\npattern=rainbow\n", &c) == -HA_ERR_PATTERN);
    assert(halo_anim_parse("HALOANIM 1\nc0=zzzzzz\n", &c) == -HA_ERR_FORMAT);
    assert(halo_anim_parse("HALOANIM 1\non=2\n", &c) == -HA_ERR_FORMAT);
    assert(halo_anim_parse("HALOANIM 1\njust_a_line\n", &c) == -HA_ERR_FORMAT);
    assert(halo_anim_parse("", &c) == -HA_ERR_FORMAT);
    assert(strcmp(halo_anim_pattern_name(HA_PAT_BREATHE2), "breathe2") == 0);
    assert(strcmp(halo_anim_pattern_name(99), "") == 0);
    int pat = -1;
    assert(halo_anim_pattern_from("chase", &pat) == 0 && pat == HA_PAT_CHASE);
    assert(halo_anim_pattern_from("3", &pat) == 0 && pat == HA_PAT_STEP);
    assert(halo_anim_pattern_from("nope", &pat) != 0);

    assert(halo_anim_parse("HALOANIM 1\non=1\npattern=gradient\nspeed_ms=2000\nbright=100\n"
                           "c0=FFFF2979\nc1=FFFF0000\nc2=FFFFD400\nc3=FF9C27FF\n", &c) == 0);
    halo_anim_frame(&c, 0, out);
    for (int i = 0; i < 4; i++) {
        assert(out[i] == halo_anim_apply(c.colors[i], 100, 100));
        assert(((out[i] >> 16) & 0xff) <= 200);
        assert(((out[i] >> 8) & 0xff) <= 200);
        assert((out[i] & 0xff) <= 200);
    }
    for (int pc = 0; pc < HA_PAT_COUNT; pc++) {
        c.pattern = pc;
        for (long long t = 0; t < 4000; t += 53) {
            halo_anim_frame(&c, t, out);
            for (int i = 0; i < 4; i++) {
                assert(((out[i] >> 16) & 0xff) <= 200);
                assert(((out[i] >> 8) & 0xff) <= 200);
                assert((out[i] & 0xff) <= 200);
                assert(((out[i] >> 24) & 0xff) <= 255);
            }
        }
    }
    c.pattern = HA_PAT_CHASE;
    halo_anim_frame(&c, 0, out);
    assert(((out[1] >> 24) & 0xff) == 255);   /* 环位 0 = 通道 1（左上） */
    assert(((out[0] >> 24) & 0xff) == 0);
    c.pattern = HA_PAT_BREATHE2;
    halo_anim_frame(&c, 1000, out);
    for (int i = 1; i < 4; i++) assert(out[i] == out[0]);
    assert((out[0] & 0xFFFFFF) == 0xC80000);  /* c1 全亮：FF 压到 200 */
    c.bright = 0;
    halo_anim_frame(&c, 0, out);
    for (int i = 0; i < 4; i++) assert(((out[i] >> 24) & 0xff) == 0);

    const char *rp = "/tmp/halo-anim-read-test";
    char buf[HALO_ANIM_MAX_BYTES + 1];
    unlink(rp);
    assert(halo_anim_read(rp, buf, sizeof(buf)) == -HA_ERR_MISSING);
    FILE *f = fopen(rp, "wb");
    assert(f != NULL);
    assert(fputs("HALOANIM 1\non=1\n", f) >= 0);
    assert(fclose(f) == 0);
    assert(halo_anim_read(rp, buf, sizeof(buf)) == 0);
    assert(halo_anim_parse(buf, &c) == 0 && c.on == 1 && c.pattern == HA_PAT_GRADIENT);
    unlink(rp);
    assert(mkfifo(rp, 0600) == 0);
    assert(halo_anim_read(rp, buf, sizeof(buf)) == -HA_ERR_MISSING);
    unlink(rp);
    puts("animation engine tests: OK");
}

/* 状态机：on/off、mode=11 压制、坏文件保留、删除恢复、脚本候选路径。
 * 只在 /dev/vlight 不可写时跑（CI/普通主机）；避免在真机 root 环境误改灯效。 */
static void test_anim_state_machine(void) {
    if (access("/dev/vlight", R_OK | W_OK) == 0) {
        puts("animation state-machine tests skipped: /dev/vlight writable");
        return;
    }
    anim_snap s;

    /* 没有控制文件：不算错误、不启动 */
    anim_reset();
    unlink(ANIM_APP);
    unlink(ANIM_SCRIPT);
    anim_set_mode(5);
    anim_watch();
    s = anim_snap_get();
    assert(s.req == 0 && s.on == 0 && s.err == 0 && s.supp == 0 && s.playing == 0);

    /* on=1 且 mode=5：接管；ptrace 快照按开灯处理 */
    anim_put(ANIM_APP, "HALOANIM 1\nrev=7\non=1\npattern=trail\nspeed_ms=1200\nbright=80\n", 100);
    anim_watch();
    s = anim_snap_get();
    assert(s.req == 1 && s.on == 1 && s.pat == HA_PAT_TRAIL && s.speed == 1200 && s.bright == 80);
    assert(s.err == 0 && s.supp == 0 && s.rev == 7 && s.playing == 1);
    assert(effective_mode_snapshot() == 0);

    /* mode=11 关灯最高优先：压制但不丢请求 */
    anim_set_mode(11);
    anim_watch();
    s = anim_snap_get();
    assert(s.req == 1 && s.on == 0 && s.supp == 1 && s.err == 0 && s.playing == 0);
    assert(effective_mode_snapshot() == 11);

    /* 重新开灯：动画自动恢复 */
    anim_set_mode(5);
    anim_watch();
    s = anim_snap_get();
    assert(s.req == 1 && s.on == 1 && s.supp == 0 && s.playing == 1);

    /* on=0：停止并恢复旧灯效 */
    anim_put(ANIM_APP, "HALOANIM 1\nrev=8\non=0\npattern=trail\nspeed_ms=1200\n", 200);
    anim_watch();
    s = anim_snap_get();
    assert(s.req == 0 && s.on == 0 && s.err == 0 && s.rev == 8 && s.playing == 0);

    /* 坏文件（图案未知）：保留上一份有效配置继续播，rev 不前进 */
    anim_put(ANIM_APP, "HALOANIM 1\nrev=9\non=1\npattern=trail\nspeed_ms=1200\n", 300);
    anim_watch();
    anim_put(ANIM_APP, "HALOANIM 1\nrev=10\non=1\npattern=nope\n", 400);
    anim_watch();
    s = anim_snap_get();
    assert(s.req == 1 && s.on == 1 && s.pat == HA_PAT_TRAIL && s.speed == 1200);
    assert(s.err == HA_ERR_PATTERN && s.rev == 9 && s.playing == 1);

    /* 修复：err 清零、rev 前进、切图案 */
    anim_put(ANIM_APP, "HALOANIM 1\nrev=11\non=1\npattern=chase\nspeed_ms=900\n", 500);
    anim_watch();
    s = anim_snap_get();
    assert(s.req == 1 && s.on == 1 && s.pat == HA_PAT_CHASE && s.speed == 900);
    assert(s.err == 0 && s.rev == 11);

    /* 曾加载过、文件被删：停播恢复旧灯效，err=1 */
    unlink(ANIM_APP);
    anim_watch();
    s = anim_snap_get();
    assert(s.req == 0 && s.on == 0 && s.err == HA_ERR_MISSING && s.rev == 11 && s.playing == 0);

    /* 脚本路径 /data/local/tmp 候选：mtime 更新者生效 */
    anim_reset();
    anim_set_mode(5);
    anim_put(ANIM_APP, "HALOANIM 1\nrev=1\non=1\npattern=gradient\n", 1000);
    anim_put(ANIM_SCRIPT, "HALOANIM 1\nrev=2\non=1\npattern=step\n", 2000);
    anim_watch();
    s = anim_snap_get();
    assert(s.req == 1 && s.on == 1 && s.pat == HA_PAT_STEP && s.rev == 2);

    /* 帧线程不可用：不启动动画（状态层仍会报 err=5） */
    anim_reset();
    g_anim_thread_ok = 0;
    anim_set_mode(5);
    anim_put(ANIM_APP, "HALOANIM 1\nrev=1\non=1\npattern=gradient\n", 100);
    anim_watch();
    s = anim_snap_get();
    assert(s.req == 1 && s.on == 0 && s.err == 0 && s.playing == 0);

    /* 从未加载过：版本/格式错误各自上报、不播 */
    anim_reset();
    anim_set_mode(5);
    anim_put(ANIM_APP, "HALOANIM 2\non=1\n", 100);
    anim_watch();
    s = anim_snap_get();
    assert(s.req == 0 && s.on == 0 && s.err == HA_ERR_VERSION);
    anim_put(ANIM_APP, "HALOANIM 1\non=1\nc0=zzzzzz\n", 200);
    anim_watch();
    s = anim_snap_get();
    assert(s.req == 0 && s.on == 0 && s.err == HA_ERR_FORMAT);

    unlink(ANIM_APP);
    unlink(ANIM_SCRIPT);
    unlink("/tmp/halo-anim-test.ctrl.tmp");
    unlink("/tmp/halo-anim-test.script.tmp");
    unlink("/tmp/halo-anim-read-test");
    puts("animation state-machine tests: OK");
}

int main(void) {
    const char *legacy_stages = "2:00FF00:1200;11:0000FF:900";
    const char *v2_stages =
            "1,7,1500,1,FF112233,FF445566,FF778899,FFAABBCC,"
            "100,200,300,400,500,600,700,800,900,1000,1100,1200,1300,1400,1500,"
            "1600,1700,1800,1900,2000;"
            "0,5,700,1,FFFF0000,FF00FF00,FF0000FF,FFFFFFFF,"
            "10,20,30,40,50,60,70,80,90,100,110,120,130,140,150,160,170,180,190,200";

    unlink(PREFS);
    put_doc(legacy_stages, v2_stages);
    assert(load_prefs_once() >= 0);
    assert(mode_code == 5);
    assert(cols[0] == 0x11223344u);
    assert(bright[0] == 100);
    assert(speed_ms == 1500);
    assert(work_mode_on == 1 && work_mode == 7 && work_timing_on == 1);
    assert(work_timing[0][0] == 1 && work_timing[3][4] == 20);
    assert(stages_n == 2);
    assert(g_stages[0].kind == STAGE_WORKMODE);
    assert(g_stages[0].value == 7 && g_stages[0].ms == 1500 && g_stages[0].timing_on == 1);
    assert(g_stages[0].colors[0] == 0xFF112233u);
    assert(g_stages[0].colors[3] == 0xFFAABBCCu);
    assert(g_stages[0].timing[0][0] == 100);
    assert(g_stages[0].timing[3][4] == 2000);
    assert(g_stages[1].kind == STAGE_PRESET);
    assert(g_stages[1].value == 5 && g_stages[1].ms == 700 && g_stages[1].timing_on == 1);
    assert(g_stages[1].colors[0] == 0xFFFF0000u);
    assert(g_stages[1].timing[3][4] == 200);
    assert(stages_on == 1 && stage_loop == 0);

    // stages2 损坏时回退到旧 stages，而不是让整个配置失效。
    put_doc(legacy_stages, "1,7,1500");
    assert(load_prefs_once() >= 0);
    assert(stages_n == 2);
    assert(g_stages[0].kind == STAGE_PRESET);
    assert(g_stages[0].value == 2 && g_stages[0].ms == 1200 && g_stages[0].timing_on == 0);
    assert(g_stages[0].colors[0] == 0xFF00FF00u);
    assert(g_stages[1].value == 11);

    // 截断的 XML 必须在读取阶段失败，并且不能覆盖上一次的有效状态。
    put_file("<?xml version='1.0' ?><map><int name=\"mode\" value=\"2\" />");
    assert(load_prefs_once() < 0);
    assert(mode_code == 5);

    // 结构完整但 mode 越界：解析失败，仍保持上一次状态。
    put_file("<?xml version='1.0' ?><map><int name=\"mode\" value=\"12\" /></map>");
    assert(load_prefs_once() < 0);
    assert(mode_code == 5);

    // FIFO 不能阻塞 root 执行器；O_NONBLOCK + 非常规文件检查应立即拒绝。
    unlink(PREFS);
    assert(mkfifo(PREFS, 0600) == 0);
    assert(load_prefs_once() < 0);
    unlink(PREFS);

    // 机型档位：V2505A 只能走 312；V2408A 继续按 SDK 走 304/312 回退。
    assert(halo_model_kind_from("V2408A") == HALO_MODEL_IQOO13);
    assert(halo_model_kind_from("V2505A") == HALO_MODEL_IQOO15);
    assert(halo_model_kind_from("V2408A_extra") == HALO_MODEL_IQOO13);
    assert(halo_model_kind_from("V2505A_extra") == HALO_MODEL_IQOO15);
    assert(halo_model_kind_from("V2505") == HALO_MODEL_UNSUPPORTED);
    assert(halo_model_kind_from("OTHER") == HALO_MODEL_UNSUPPORTED);
    assert(halo_model_kind_from(NULL) == HALO_MODEL_UNSUPPORTED);
    assert(halo_model_prefers_304(HALO_MODEL_IQOO13, 35));
    assert(halo_model_prefers_304(HALO_MODEL_IQOO13, 36));
    assert(!halo_model_prefers_304(HALO_MODEL_IQOO13, 37));
    assert(!halo_model_prefers_304(HALO_MODEL_IQOO15, 35));
    assert(!halo_model_prefers_304(HALO_MODEL_IQOO15, 36));
    assert(!halo_model_prefers_304(HALO_MODEL_IQOO15, 37));
    assert(halo_model_strict_312(HALO_MODEL_IQOO15));
    assert(!halo_model_strict_312(HALO_MODEL_IQOO13));

    // 官方命令拦截按低 16 位识别；0x7610 查询必须放行，STOP 走独立逻辑。
    assert(is_official_effect_cmd(0xC1387612u));
    assert(is_official_effect_cmd(0xC1307612u));
    assert(is_official_effect_cmd(0xC028760Bu));
    assert(is_official_effect_cmd(0x4014760Du));
    assert(is_official_effect_cmd(0x4004760Eu));
    assert(is_official_effect_cmd(0xC020760Cu));
    assert(is_official_effect_cmd(0xC0487616u));
    assert(!is_official_effect_cmd(0xC0087610u));
    assert(!is_official_effect_cmd(0x4020760Fu));
    assert(!is_official_effect_cmd(0x760Fu));

    test_anim_engine();
    test_anim_state_machine();
    puts("prefs + iQOO 15 interface tests: OK");
    return 0;
}
