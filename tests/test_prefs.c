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

static int parse_plus_row0(const char *row0, custom_plus_cfg *out) {
    char s[512];
    int n = snprintf(s, sizeof(s),
            "%s;FFFFFFFF,FFFF0000,FF00FF00,FF0000FF;50,100,0,100;"
            "100,200,300,400,50;250,0,250,0,0;1,2,3,4,5;60000,0,0,1,2",
            row0);
    return n > 0 && n < (int)sizeof(s) && parse_custom_plus(s, out);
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
    put_file("<?xml version='1.0' ?><map><int name=\"mode\" value=\"99\" /></map>");
    assert(load_prefs_once() < 0);
    assert(mode_code == 5);

    // 非法预设 7–10 必须拒绝，不能点灯。
    put_file("<?xml version='1.0' ?><map><int name=\"mode\" value=\"7\" /></map>");
    assert(load_prefs_once() < 0);
    assert(mode_code == 5);

    // 同名键、错误根元素、根后面还有内容都必须拒绝。
    put_file("<?xml version='1.0' ?><map><int name=\"mode\" value=\"1\" />"
             "<int name=\"mode\" value=\"5\" /></map>");
    assert(load_prefs_once() < 0);
    assert(mode_code == 5);
    put_file("<?xml version='1.0' ?><mapfoo><int name=\"mode\" value=\"1\" /></mapfoo>");
    assert(load_prefs_once() < 0);
    assert(mode_code == 5);
    put_file("<?xml version='1.0' ?><map><int name=\"mode\" value=\"1\" /></map><extra />");
    assert(load_prefs_once() < 0);
    assert(mode_code == 5);

    // 注释合法。
    put_file("<?xml version='1.0' ?><map><!-- c --><int name=\"mode\" value=\"1\" /></map>");
    assert(load_prefs_once() >= 0 && mode_code == 1);

    // 符号链接在运行中视为路径非法（-2），立即关闭，不按 5 秒宽限处理。
    {
        const char *target = "/tmp/halo-prefs-target.xml";
        const char *valid = "<?xml version='1.0' ?><map><int name=\"mode\" value=\"1\" /></map>";
        FILE *f = fopen(target, "wb");
        assert(f != NULL && fputs(valid, f) >= 0 && fclose(f) == 0);
        unlink(PREFS);
        assert(symlink(target, PREFS) == 0);
        assert(load_prefs_once() < 0);
        assert(mode_code == 1);
        unlink(PREFS);
        unlink(target);
    }

    // 旧 stages：非法预设/多余冒号必须跳过，不能钳成常亮。
    parse_stages("48:FF0000:1000;7:00FF00:1200;2:0000FF:800:extra;1:112233:600");
    assert(stages_n == 1 && g_stages[0].value == 1 && g_stages[0].ms == 600);
    parse_stages("22:FF0000:1000;31:00FF00:1100");
    assert(stages_n == 2 && g_stages[0].value == 22 && g_stages[1].value == 31);

    // stages2：timingOn 只能 0/1；纯分号视为空；空段拒绝。
    {
        const char *ok = "0,1,1000,0,FFFFFFFF,FFFFFFFF,FFFFFFFF,FFFFFFFF,"
                "0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0";
        const char *badFlag = "0,1,1000,2,FFFFFFFF,FFFFFFFF,FFFFFFFF,FFFFFFFF,"
                "0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0";
        assert(parse_stages2(ok) == 0 && stages_n == 1);
        assert(parse_stages2(badFlag) == -1);
        assert(parse_stages2(";") == 0 && stages_n == 0);
        char badMixed[256];
        snprintf(badMixed, sizeof(badMixed), ";%s", ok);
        assert(parse_stages2(badMixed) == -1);
    }

    // 用户自制光效定义：4 灯 × [亮起,保持,熄灭,等待,相位]（0–100）。
    put_file("<?xml version='1.0' ?><map><int name=\"mode\" value=\"1\" />"
             "<string name=\"custom_fx_0\">10,20,30,40,0;20,10,20,50,25;"
             "5,5,10,80,50;25,25,25,25,75</string></map>");
    assert(load_prefs_once() >= 0);
    assert(custom_fx_on[0] == 1);
    assert(custom_fx[0][0][0] == 10 && custom_fx[0][0][3] == 40 && custom_fx[0][0][4] == 0);
    assert(custom_fx[0][1][4] == 25 && custom_fx[0][3][3] == 25 && custom_fx[0][3][4] == 75);
    assert(custom_fx_on[1] == 0);
    put_file("<?xml version='1.0' ?><map><int name=\"mode\" value=\"1\" />"
             "<string name=\"custom_fx_0\">10,20,30</string></map>");
    assert(load_prefs_once() >= 0);
    assert(custom_fx_on[0] == 0);

    // 开发者模式自定义 Plus：完整 312/304 字段。
    put_file("<?xml version='1.0' ?><map><int name=\"mode\" value=\"1\" />"
             "<string name=\"custom_plus_0\">4,12345,3,1;"
             "FFFFFFFF,FFFF0000,FF00FF00,FF0000FF;50,100,0,100;"
             "100,200,300,400,50;250,0,250,0,0;1,2,3,4,5;60000,0,0,1,2</string></map>");
    assert(load_prefs_once() >= 0);
    assert(custom_plus_on[0] == 1);
    assert(custom_plus[0].type == 4 && custom_plus[0].tt == 57);
    // 旧「循环次数」=3 仍能读入（兼容旧数据），但不会再进入下发包。
    assert(custom_plus[0].off_mask == 1);
    assert(custom_plus[0].colors[0] == 0xFFFFFFFFu && custom_plus[0].colors[3] == 0xFF0000FFu);
    assert(custom_plus[0].bright[2] == 0 && custom_plus[0].off_mask == 1);
    assert(custom_plus[0].tl[0][0] == 100 && custom_plus[0].tl[0][3] == 400 && custom_plus[0].ul[0] == 50);
    assert(custom_plus[0].tl[3][0] == 60000 && custom_plus[0].ul[3] == 2);
    put_file("<?xml version='1.0' ?><map><int name=\"mode\" value=\"1\" />"
             "<string name=\"custom_plus_0\">4,12345</string></map>");
    assert(load_prefs_once() >= 0);
    assert(custom_plus_on[0] == 0);
    put_file("<?xml version='1.0' ?><map><int name=\"mode\" value=\"1\" />"
             "<string name=\"custom_plus_0\">4,12345,1000,0;"
             "FFFFFFFF,FFFF0000,FF00FF00,FF0000FF;50,100,0,100;"
             "100,200,300,400,50;250,0,250,0,0;1,2,3,4,5;60000,0,0,1,2</string></map>");
    assert(load_prefs_once() >= 0);
    assert(custom_plus_on[0] == 0);

    // 旧 Type 2/3/5 合并；旧大数按硬件实际收下的宽度折算，旧的 0x7FFFFFFF 迁成持续 0。
    {
        custom_plus_cfg t;
        assert(parse_plus_row0("2,300,-1,0", &t) && t.type == 1 && t.tt == 255);
        assert(parse_plus_row0("3,12345,-1,0", &t) && t.type == 4 && t.tt == 0);
        assert(parse_plus_row0("5,12345,-1,0", &t) && t.type == 6 && t.tt == 0);
        assert(parse_plus_row0("4,2147483647,-1,0", &t) && t.type == 4 && t.tt == 0);
        assert(parse_plus_row0("1,2147483647,-1,0", &t) && t.type == 1 && t.tt == 0);
        assert(parse_plus_row0("4,257,-1,0", &t) && t.type == 4 && t.tt == 1);
        assert(parse_plus_row0("1,257,-1,0", &t) && t.type == 1 && t.tt == 255);
        assert(parse_plus_row0("0,123,-1,0", &t) && t.type == 0 && t.tt == 0);
        assert(parse_plus_row0("4,300,-1,0", &t) && t.type == 4 && t.tt == 44);
        assert(!parse_plus_row0("7,0,-1,0", &t));
        assert(!parse_plus_row0("4,2147483648,-1,0", &t));
    }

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

    // 多段按绝对时间推进，不把 150ms 轮询量化误差累积进每一段。
    memset(g_stages, 0, sizeof(g_stages));
    g_stages[0].ms = 500;
    g_stages[1].ms = 1000;
    stages_n = 2;
    mode_code = 1;
    stages_on = 1;
    work_mode_on = 0;
    stage_loop = 1;
    g_stage_idx = 0;
    g_stage_at = 10000;
    assert(advance_stage(10600) == 1 && g_stage_idx == 1 && g_stage_at == 10500);
    assert(advance_stage(11500) == 1 && g_stage_idx == 0 && g_stage_at == 11500);
    // 睡眠/停顿跨过多轮时直接跳到正确阶段，不逐段补发过期效果。
    assert(advance_stage(14500) == 0 && g_stage_idx == 0 && g_stage_at == 14500);
    stages_on = 0;
    assert(!advance_stage(16000) && g_stage_at == 0);
    stages_on = 1;
    assert(!advance_stage(17000) && g_stage_at == 17000);
    stage_loop = 0;
    g_stage_idx = 0;
    g_stage_at = 20000;
    assert(advance_stage(22000) == 1 && g_stage_idx == 1);
    assert(advance_stage(23000) == 0 && g_stage_idx == 1);

    // 关闭态和底层灯效覆盖时，多段计时暂停并重置。
    stages_on = 1;
    work_mode_on = 0;
    mode_code = 11;
    g_stage_idx = 0;
    g_stage_at = 30000;
    assert(advance_stage(40000) == 0 && g_stage_at == 0);
    mode_code = 1;
    work_mode_on = 1;
    g_stage_at = 40000;
    assert(advance_stage(50000) == 0 && g_stage_at == 0);
    work_mode_on = 0;

    // 越界索引归零，不越界访问。
    g_stage_idx = 5;
    g_stage_at = 50000;
    assert(advance_stage(50001) == 0 && g_stage_idx == 0);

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

    // App 的“模式选择”通过 exclusive_mode 切换：1=永远亮/独占，0=跟随系统。
    // 旧配置没有这个键时，不覆盖从 filter 文件读到的兼容设置。
    atomic_store(&g_block_set, 1);
    put_file("<?xml version='1.0' ?><map><int name=\"mode\" value=\"1\" /></map>");
    assert(load_prefs_once() >= 0);
    assert(atomic_load(&g_block_set) == 1);
    put_file("<?xml version='1.0' ?><map><int name=\"mode\" value=\"1\" />"
             "<int name=\"exclusive_mode\" value=\"0\" /></map>");
    assert(load_prefs_once() >= 0);
    assert(atomic_load(&g_block_set) == 0);
    put_file("<?xml version='1.0' ?><map><int name=\"mode\" value=\"1\" />"
             "<int name=\"exclusive_mode\" value=\"1\" /></map>");
    assert(load_prefs_once() >= 0);
    assert(atomic_load(&g_block_set) == 1);
    put_file("<?xml version='1.0' ?><map><int name=\"mode\" value=\"1\" />"
             "<int name=\"exclusive_mode\" value=\"2\" /></map>");
    assert(load_prefs_once() >= 0);
    assert(atomic_load(&g_block_set) == 1);

    // 逐灯关闭位图独立于颜色：bit0/bit2 关闭后，这两路输出必须为黑，另外两路不变。
    put_file("<?xml version='1.0' ?><map><int name=\"mode\" value=\"1\" />"
             "<int name=\"lamp_off_mask\" value=\"5\" /></map>");
    assert(load_prefs_once() >= 0);
    assert(g_lamp_off_mask == 5);
    {
        effect_cfg cfg;
        effect_packet pkt;
        memset(&cfg, 0, sizeof(cfg));
        cfg.mode = 0;
        cfg.period = 2000;
        cfg.amp = 100;
        for (int i = 0; i < 4; i++) {
            cfg.colors[i] = 0xFFFF2979u;
            cfg.bright[i] = 100;
        }
        cfg.lamp_off_mask = 5;
        prepare_effect(&cfg, &pkt);
        assert(pkt.colors[0] == 0 && pkt.colors[2] == 0);
        assert(pkt.colors[1] != 0 && pkt.colors[3] != 0);
        // 不再把 RGB 通道压到 200；满通道 255 必须按原值下发。
        assert(((pkt.colors[1] >> 16) & 0xff) == 0xff);
        assert(((pkt.colors[3] >> 16) & 0xff) == 0xff);
    }

    // 充电灯效 prefs 与状态机：一条区间（21–49%）+ 100% 充满效果。
    put_file("<?xml version='1.0' ?><map>"
             "<int name=\"mode\" value=\"1\" />"
             "<int name=\"charge_enabled\" value=\"1\" />"
             "<int name=\"charge_count\" value=\"1\" />"
             "<int name=\"c0_start\" value=\"21\" />"
             "<int name=\"c0_end\" value=\"49\" />"
             "<int name=\"c0_mode\" value=\"1\" />"
             "<int name=\"c0_p0\" value=\"1\" />"
             "<int name=\"c0_p1\" value=\"2\" />"
             "<int name=\"c0_p2\" value=\"3\" />"
             "<int name=\"c0_p3\" value=\"4\" />"
             "<int name=\"c0_b0\" value=\"80\" />"
             "<int name=\"c0_b1\" value=\"70\" />"
             "<int name=\"c0_b2\" value=\"60\" />"
             "<int name=\"c0_b3\" value=\"50\" />"
             "<int name=\"c0_amp\" value=\"90\" />"
             "<int name=\"c0_speed_ms\" value=\"1500\" />"
             "<int name=\"c0_u18\" value=\"20\" />"
             "<int name=\"c0_lamp_off_mask\" value=\"3\" />"
             "<int name=\"c0_work_mode_on\" value=\"1\" />"
             "<int name=\"c0_work_mode\" value=\"3\" />"
             "<string name=\"c0_work_mode_name\">MyType</string>"
             "<string name=\"c0_work_timing\">1900,100,1900,1100,20;1900,100,1900,1100,20;1900,100,1900,1100,20;1900,100,1900,1100,20</string>"
             "<int name=\"c0_stage_loop\" value=\"1\" />"
             "<int name=\"c0_stage_on\" value=\"1\" />"
             "<int name=\"charge_full\" value=\"1\" />"
             "<int name=\"cf_mode\" value=\"0\" />"
             "<int name=\"cf_p0\" value=\"11\" />"
             "<int name=\"cf_p1\" value=\"12\" />"
             "<int name=\"cf_p2\" value=\"13\" />"
             "<int name=\"cf_p3\" value=\"14\" />"
             "<int name=\"cf_b0\" value=\"100\" />"
             "<int name=\"cf_b1\" value=\"100\" />"
             "<int name=\"cf_b2\" value=\"100\" />"
             "<int name=\"cf_b3\" value=\"100\" />"
             "<int name=\"cf_amp\" value=\"100\" />"
             "<int name=\"cf_speed_ms\" value=\"2000\" />"
             "<int name=\"cf_u18\" value=\"0\" />"
             "<int name=\"cf_lamp_off_mask\" value=\"0\" />"
             "<int name=\"cf_work_mode_on\" value=\"0\" />"
             "<int name=\"cf_work_mode\" value=\"0\" />"
             "<int name=\"cf_stage_loop\" value=\"1\" />"
             "<int name=\"cf_stage_on\" value=\"1\" />"
             "</map>");
    assert(load_prefs_once() >= 0);
    assert(g_charge_enabled == 1 && g_charge_configured == 1 && g_charge_count == 1);
    assert(g_charge_rules[0].valid);
    assert(g_charge_rules[0].start == 21 && g_charge_rules[0].end == 49);
    assert(g_charge_rules[0].effect.mode == 1);
    assert(g_charge_rules[0].effect.colors[3] == 4);
    assert(g_charge_rules[0].effect.bright[0] == 80);
    assert(g_charge_rules[0].effect.period == 1500);
    assert(g_charge_rules[0].effect.u18_ms == 20);
    assert(g_charge_rules[0].effect.amp == 90);
    assert(g_charge_rules[0].effect.lamp_off_mask == 3);
    assert(g_charge_rules[0].effect.work_mode_on == 1);
    assert(g_charge_rules[0].effect.work_mode == 3);
    assert(g_charge_rules[0].effect.work_timing_on == 1);
    assert(g_charge_rules[0].effect.work_timing[0][0] == 1900);
    assert(g_charge_rules[0].effect.work_timing[3][4] == 20);
    assert(g_charge_rules[0].effect.stages_n == 0);
    assert(g_charge_full_valid && g_charge_full.mode == 0);
    assert(g_charge_full.colors[0] == 11 && g_charge_full.bright[2] == 100);
    assert(atomic_load(&g_charge_ctrl) == 1);

    charge_reset_runtime_locked();
    assert(charge_update_locked(0, 40, 1000) == 0);
    assert(charge_update_locked(1, 40, 2000) == 1);
    assert(atomic_load(&g_charge_active) == 1 && g_charge_effect == 0);
    assert(charge_update_locked(1, 41, 2500) == 0);
    assert(charge_update_locked(1, 50, 3000) == 1);
    assert(g_charge_effect == -1);
    assert(charge_update_locked(1, 49, 3500) == 1);
    assert(g_charge_effect == 0);
    assert(charge_update_locked(1, 100, 4000) == 1);
    assert(g_charge_effect == CHARGE_FULL_SLOT && g_charge_full_played == 1);
    assert(charge_update_locked(1, 100, 5000) == 0);
    assert(charge_update_locked(1, 100, 14001) == 1);
    assert(g_charge_effect == -1);
    assert(charge_update_locked(1, 100, 15000) == 0);
    assert(charge_update_locked(0, 100, 16000) == 1);
    assert(atomic_load(&g_charge_active) == 0 && g_charge_full_played == 0);
    assert(charge_update_locked(1, 100, 17000) == 1);
    assert(g_charge_effect == CHARGE_FULL_SLOT);

    // 官方充电 0x320 底层特征：type3 四灯同色、type4 绿光、以及通知多色不命中。
    {
        uint32_t w[76];
        memset(w, 0, sizeof(w));
        w[0] = 3;
        w[1] = 4;
        for (int i = 0; i < 4; i++) {
            uint32_t *led = &w[2 + i * 7];
            led[0] = (uint32_t)i;
            led[1] = 0xFFFF0D00u;
            led[2] = 1900;
            led[3] = 100;
            led[4] = 1900;
            led[5] = 1100;
            led[6] = 20;
        }
        w[72] = 0;
        w[73] = 0xFFFFFFFFu;
        assert(is_charge_effect_signature((const unsigned char *)w, 312) == 1);
        assert(is_charge_effect_signature((const unsigned char *)w, 304) == 1);

        w[0] = 4;
        for (int i = 0; i < 4; i++) {
            uint32_t *led = &w[2 + i * 7];
            led[1] = 0xFF1AFF00u;
            led[2] = 500;
            led[3] = 9000;
            led[4] = 500;
            led[5] = 20;
            led[6] = 20;
        }
        w[72] = 1;
        assert(is_charge_effect_signature((const unsigned char *)w, 312) == 1);

        // 通知：type4 多色、1000/480/1000/640、duration=5，不能被当成充电。
        w[2 + 1 * 7 + 1] = 0xFF9900FFu;
        for (int i = 0; i < 4; i++) {
            uint32_t *led = &w[2 + i * 7];
            led[2] = 1000;
            led[3] = 480;
            led[4] = 1000;
            led[5] = 640;
        }
        w[72] = 5;
        assert(is_charge_effect_signature((const unsigned char *)w, 312) == 0);
    }

    // 充电可覆盖主控关闭；强制停止会另外关闭充电并停执行器。
    {
        FILE *pf = fopen(PREFS, "rb");
        assert(pf != NULL);
        char doc[16384];
        size_t dn = fread(doc, 1, sizeof(doc) - 1, pf);
        assert(!ferror(pf));
        fclose(pf);
        doc[dn] = 0;
        const char *old_mode = "<int name=\"mode\" value=\"1\" />";
        char *mp = strstr(doc, old_mode);
        assert(mp != NULL);
        char offdoc[16384];
        int n = snprintf(offdoc, sizeof(offdoc),
                         "%.*s<int name=\"mode\" value=\"11\" />%s",
                         (int)(mp - doc), doc, mp + strlen(old_mode));
        assert(n > 0 && n < (int)sizeof(offdoc));
        put_file(offdoc);
        charge_reset_runtime_locked();
        assert(load_prefs_once() >= 0);
        assert(mode_code == 11);
        assert(g_charge_enabled && g_charge_configured);
        assert(atomic_load(&g_charge_ctrl) == 1);
        assert(charge_update_locked(1, 40, 30000) == 1);
        assert(atomic_load(&g_charge_active) == 1 && g_charge_effect == 0);
        assert(effective_mode_snapshot() == g_charge_rules[0].effect.mode);
    }

    // 手改/旧版本留下的重叠档位只保留先出现的一条，不能把重叠状态送进状态机。
    {
        charge_rule ov[3];
        memset(ov, 0, sizeof(ov));
        ov[0].valid = 1; ov[0].start = 0;  ov[0].end = 20;
        ov[1].valid = 1; ov[1].start = 15; ov[1].end = 30;
        ov[2].valid = 1; ov[2].start = 21; ov[2].end = 40;
        assert(charge_filter_overlaps(ov, 3) == 1);
        assert(ov[0].valid && !ov[1].valid && ov[2].valid);
    }

    puts("prefs + interface tests: OK");
    return 0;
}
