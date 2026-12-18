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

int main(void) {
    const char *good =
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
            "    <string name=\"stages\">1:FF0000:500;11:00FF00:2000</string>\n"
            "    <int name=\"stage_on\" value=\"1\" />\n"
            "    <int name=\"stage_loop\" value=\"0\" />\n"
            "</map>\n";

    unlink(PREFS);
    put_file(good);
    assert(load_prefs_once() >= 0);
    assert(mode_code == 5);
    assert(cols[0] == 0x11223344u);
    assert(bright[0] == 100);
    assert(speed_ms == 1500);
    assert(work_mode_on == 1 && work_mode == 7 && work_timing_on == 1);
    assert(work_timing[0][0] == 1 && work_timing[3][4] == 20);
    assert(stages_n == 2);
    assert(st_mode[0] == 1 && st_mode[1] == 11);
    assert(st_color[0] == 0xFFFF0000u);
    assert(stages_on == 1 && stage_loop == 0);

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
