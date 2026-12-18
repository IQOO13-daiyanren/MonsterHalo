#define PREFS "/tmp/halo-prefs-test.xml"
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

    puts("prefs parser tests: OK");
    return 0;
}
