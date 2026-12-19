/* halo_anim.h —— MonsterHalo 实时灯效动画引擎（预研原型，首版 5 类内置图案）
 *
 * 设计目标：
 *   - 只做纯逻辑（解析 + 逐帧颜色计算），不碰 /dev/vlight、不依赖 libm；
 *   - 被 src/halo_hook_pub.c 与 src/halo_hook17.c 同时 #include（两版共用，一处维护）；
 *   - 也可被独立帧率探针 / 主机单测包含。
 *
 * 控制文件（文本，UTF-8/ASCII，≤ 4096 字节）：
 *   HALOANIM 1
 *   rev=7
 *   on=1
 *   pattern=trail          # 或 0..4
 *   speed_ms=1600          # 100..30000，越小越快
 *   bright=85              # 0..100，0=全灭；默认 100
 *   c0=FFFF2979            # 8 位 ARGB 或 6 位 RGB（自动补 FF）
 *   c1=FFFF0000
 *   c2=FFFFD400
 *   c3=FF9C27FF
 * 未知键忽略（向前兼容）；'#' 开头整行注释；空行忽略。
 *
 * 状态/解析错误码（与 halo_status.json 的 anim_err 一致）：
 *   0 正常 | 1 曾加载过但当前文件缺失 | 2 格式非法 | 3 图案未知
 *   4 版本不支持 | 5 发包/ioctl 失败 | 6 文件过大 | 7 被 mode=11 关灯压制（非错误）
 *
 * 图案与灯序（以现有 App 映射为准，数据通道 -> 物理位置）：
 *   通道 0=右上、1=左上、2=左下、3=右下。
 *   物理顺时针环：左上 -> 右上 -> 右下 -> 左下 = 数据通道 {1,0,3,2}。
 *   chase / trail / step 的环序即按 {1,0,3,2}。
 *
 * 亮度：RGB 每通道压到 200（芯片约束，与现有 apply_light 一致）；
 *       A 通道 = 配置色 A × bright% × 图案包络%。bright=0 为全灭。
 */
#ifndef HALO_ANIM_H
#define HALO_ANIM_H

#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <errno.h>
#include <fcntl.h>
#include <unistd.h>
#include <sys/stat.h>

#if defined(__GNUC__)
#define HA_UNUSED __attribute__((unused))
#else
#define HA_UNUSED
#endif

#define HALO_ANIM_VER 1
#define HALO_ANIM_MAX_BYTES 4096

#define HA_ERR_OK 0
#define HA_ERR_MISSING 1
#define HA_ERR_FORMAT 2
#define HA_ERR_PATTERN 3
#define HA_ERR_VERSION 4
#define HA_ERR_SEND 5
#define HA_ERR_TOO_BIG 6
#define HA_ERR_SUPPRESSED 7

enum {
    HA_PAT_GRADIENT = 0,
    HA_PAT_CHASE = 1,
    HA_PAT_TRAIL = 2,
    HA_PAT_STEP = 3,
    HA_PAT_BREATHE2 = 4,
    HA_PAT_COUNT = 5
};

typedef struct {
    int on;             /* 0/1，缺省 0（只写参数不写 on 不会自己亮） */
    int pattern;        /* HA_PAT_* */
    int speed_ms;       /* 100..30000，缺省 2000 */
    int bright;         /* 0..100，缺省 100 */
    uint32_t colors[4]; /* ARGB，按数据通道 0..3 */
    long long rev;      /* 控制文件序号，UI 用来确认参数已生效 */
} halo_anim_cfg;

/* 数据通道的物理顺时针环序：左上(1) -> 右上(0) -> 右下(3) -> 左下(2)。 */
static HA_UNUSED const int HALO_ANIM_RING[4] = { 1, 0, 3, 2 };

/* 五类图案名字；与 status.anim_pattern 一致。 */
static HA_UNUSED const char *const HALO_ANIM_PATTERN_NAMES[HA_PAT_COUNT] = {
    "gradient", "chase", "trail", "step", "breathe2"
};

static HA_UNUSED const char *halo_anim_pattern_name(int pattern) {
    if (pattern < 0 || pattern >= HA_PAT_COUNT) return "";
    return HALO_ANIM_PATTERN_NAMES[pattern];
}

/* 名字或数字（"0".."4"）；成功返回 0。 */
static HA_UNUSED int halo_anim_pattern_from(const char *s, int *out) {
    if (!s || !out) return -1;
    for (int i = 0; i < HA_PAT_COUNT; i++) {
        if (strcmp(s, HALO_ANIM_PATTERN_NAMES[i]) == 0) {
            *out = i;
            return 0;
        }
    }
    if (s[0] >= '0' && s[0] <= '9' && s[1] == 0) {
        int v = s[0] - '0';
        if (v >= 0 && v < HA_PAT_COUNT) {
            *out = v;
            return 0;
        }
    }
    return -1;
}

/* 把 ARGB 的 RGB 每通道压到 200；A 乘 bright% 与包络 env%（0..100）。
 * bright=0 -> A=0（全灭）。 */
static HA_UNUSED uint32_t halo_anim_apply(uint32_t argb, int bright, int env) {
    if (bright < 0) bright = 0;
    if (bright > 100) bright = 100;
    if (env < 0) env = 0;
    if (env > 100) env = 100;
    int a = (int)((argb >> 24) & 0xff);
    int r = (int)((argb >> 16) & 0xff);
    int g = (int)((argb >> 8) & 0xff);
    int b = (int)(argb & 0xff);
    if (r > 200) r = 200;
    if (g > 200) g = 200;
    if (b > 200) b = 200;
    int a2 = a * bright * env / 10000;
    if (a2 < 0) a2 = 0;
    if (a2 > 255) a2 = 255;
    return ((uint32_t)a2 << 24) | ((uint32_t)r << 16) | ((uint32_t)g << 8) | (uint32_t)b;
}

/* 两个 ARGB 线性混合，frac 为 0..65536（0 -> a，65536 -> b）。 */
static HA_UNUSED uint32_t halo_anim_mix(uint32_t a, uint32_t b, unsigned frac) {
    if (frac > 65536u) frac = 65536u;
    unsigned inv = 65536u - frac;
    uint32_t out = 0;
    for (int sh = 0; sh <= 24; sh += 8) {
        unsigned ca = (a >> sh) & 0xffu;
        unsigned cb = (b >> sh) & 0xffu;
        unsigned v = (ca * inv + cb * frac + 32768u) >> 16;
        if (v > 255u) v = 255u;
        out |= (v & 0xffu) << sh;
    }
    return out;
}

/* 第 t_ms 毫秒时（相对动画起点）的一帧四灯 ARGB。
 * t_ms 建议传相对时间；内部对 speed_ms 取模，负值按 0 处理。
 * 输出已应用 RGB<=200 与 bright。 */
static HA_UNUSED void halo_anim_frame(const halo_anim_cfg *cfg, long long t_ms, uint32_t out[4]) {
    uint32_t base[4];
    int env[4];
    if (!cfg || !out) return;
    for (int i = 0; i < 4; i++) {
        base[i] = cfg->colors[i];
        env[i] = 100;
    }
    int speed = cfg->speed_ms;
    if (speed < 100) speed = 100;
    if (speed > 30000) speed = 30000;

    unsigned long long t = t_ms > 0 ? (unsigned long long)t_ms : 0ULL;
    /* p: 0..65535 表示周期相位 */
    unsigned long long p = (t % (unsigned long long)speed) * 65536ULL / (unsigned long long)speed;
    /* ringc[j] = 物理环位 j 的颜色 */
    uint32_t ringc[4];
    for (int j = 0; j < 4; j++) ringc[j] = cfg->colors[HALO_ANIM_RING[j]];

    switch (cfg->pattern) {
    case HA_PAT_GRADIENT: {
        /* 四灯沿环连续四色渐变并流动：环位 j 取色位置 f=(4p+j) mod 4。 */
        for (int j = 0; j < 4; j++) {
            unsigned long long fp = (p * 4ULL + (unsigned long long)j * 65536ULL) % (4ULL * 65536ULL);
            unsigned idx = (unsigned)(fp >> 16);
            unsigned frac = (unsigned)(fp & 0xffffULL);
            base[HALO_ANIM_RING[j]] = halo_anim_mix(ringc[idx & 3], ringc[(idx + 1) & 3], frac);
            env[HALO_ANIM_RING[j]] = 100;
        }
        break;
    }
    case HA_PAT_CHASE: {
        /* 单点追光：亮点连续位置 pos=4p，环位 j 的包络 e=max(0,1-d)，d=环距（半宽 1 灯位）。 */
        unsigned long long pos = p * 4ULL;
        for (int j = 0; j < 4; j++) {
            unsigned long long jq = (unsigned long long)j * 65536ULL;
            unsigned long long d = pos > jq ? pos - jq : jq - pos;
            if (d > 2ULL * 65536ULL) d = 4ULL * 65536ULL - d;
            int e = 0;
            if (d < 65536ULL) e = (int)((65536ULL - d) * 100ULL / 65536ULL);
            base[HALO_ANIM_RING[j]] = ringc[j];
            env[HALO_ANIM_RING[j]] = e;
        }
        break;
    }
    case HA_PAT_TRAIL: {
        /* 拖尾：pos=4p，灯 j 后向距离 b=(pos-j) mod 4，e=max(0,1-b/3)，三格线性衰减。 */
        unsigned long long pos = p * 4ULL;
        for (int j = 0; j < 4; j++) {
            unsigned long long jq = (unsigned long long)j * 65536ULL;
            unsigned long long b = (pos + 4ULL * 65536ULL - jq) % (4ULL * 65536ULL);
            int e = 0;
            if (b < 3ULL * 65536ULL) e = (int)((3ULL * 65536ULL - b) * 100ULL / (3ULL * 65536ULL));
            base[HALO_ANIM_RING[j]] = ringc[j];
            env[HALO_ANIM_RING[j]] = e;
        }
        break;
    }
    case HA_PAT_STEP: {
        /* 逐格点亮：pos=4.5p，灯 j 在 (pos-j) 的 0..0.6 格内线性淡入，之后满亮保持；周期末约 20% 全亮。 */
        unsigned long long pos = p * 9ULL / 2ULL;
        for (int j = 0; j < 4; j++) {
            unsigned long long jq = (unsigned long long)j * 65536ULL;
            unsigned long long fade = 39321ULL; /* 0.6 灯位 */
            int e = 0;
            if (pos > jq) {
                unsigned long long d = pos - jq;
                e = d >= fade ? 100 : (int)(d * 100ULL / fade);
            }
            base[HALO_ANIM_RING[j]] = ringc[j];
            env[HALO_ANIM_RING[j]] = e;
        }
        break;
    }
    case HA_PAT_BREATHE2:
    default: {
        /* 双色呼吸：四灯同相，只用 c0 与 c1。r=1-|2p-1|，s=r^2(3-2r)；
         * 颜色=lerp(c0,c1,s)，亮度=20%+80%*s。 */
        unsigned long long tri = p < 32768ULL ? p * 2ULL : (65536ULL - p) * 2ULL;
        unsigned long long x2 = (tri * tri) >> 16;
        unsigned long long s = (x2 * (3ULL * 65536ULL - 2ULL * tri)) >> 16;
        if (s > 65536ULL) s = 65536ULL;
        int e = 20 + (int)(s * 80ULL / 65536ULL);
        uint32_t col = halo_anim_mix(cfg->colors[0], cfg->colors[1], (unsigned)s);
        for (int i = 0; i < 4; i++) {
            base[i] = col;
            env[i] = e;
        }
        break;
    }
    }
    for (int i = 0; i < 4; i++)
        out[i] = halo_anim_apply(base[i], cfg->bright, env[i]);
}

/* ---------- 解析 ---------- */

static void ha_trim(char *s) {
    char *p = s;
    while (*p == ' ' || *p == '\t' || *p == '\r' || *p == '\n') p++;
    if (p != s) memmove(s, p, strlen(p) + 1);
    size_t n = strlen(s);
    while (n > 0 && (s[n - 1] == ' ' || s[n - 1] == '\t' || s[n - 1] == '\r' || s[n - 1] == '\n'))
        s[--n] = 0;
}

static int ha_parse_ll(const char *s, long long minv, long long maxv, long long *out) {
    if (!s || !*s) return -1;
    const char *q = s;
    if (*q == '+') q++;
    if (*q < '0' || *q > '9') return -1;
    errno = 0;
    char *end = NULL;
    long long v = strtoll(q, &end, 10);
    if (errno != 0 || end == q || *end != 0) return -1;
    if (v < minv || v > maxv) return -1;
    *out = v;
    return 0;
}

static int ha_hexval(int c) {
    if (c >= '0' && c <= '9') return c - '0';
    if (c >= 'a' && c <= 'f') return c - 'a' + 10;
    if (c >= 'A' && c <= 'F') return c - 'A' + 10;
    return -1;
}

/* 6 位 RGB 或 8 位 ARGB；6 位自动补 FF。 */
static int ha_parse_color(const char *s, uint32_t *out) {
    size_t n = s ? strlen(s) : 0;
    if (n != 6 && n != 8) return -1;
    uint32_t v = 0;
    for (size_t i = 0; i < n; i++) {
        int h = ha_hexval((unsigned char)s[i]);
        if (h < 0) return -1;
        v = (v << 4) | (uint32_t)h;
    }
    *out = (n == 6) ? (0xFF000000u | v) : v;
    return 0;
}

/* 解析控制文件文本；成功返回 0，失败返回 -HA_ERR_*。只写 out 一次（成功时），
 * 失败时不改动 out。 */
static HA_UNUSED int halo_anim_parse(const char *text, halo_anim_cfg *out) {
    halo_anim_cfg c;
    if (!text || !out) return -HA_ERR_FORMAT;
    c.on = 0;
    c.pattern = HA_PAT_GRADIENT;
    c.speed_ms = 2000;
    c.bright = 100;
    c.colors[0] = 0xFFFF2979u;
    c.colors[1] = 0xFFFF0000u;
    c.colors[2] = 0xFFFFD400u;
    c.colors[3] = 0xFF9C27FFu;
    c.rev = 0;

    size_t len = strlen(text);
    if (len > HALO_ANIM_MAX_BYTES) return -HA_ERR_TOO_BIG;
    if (len == 0) return -HA_ERR_FORMAT;

    const char *p = text;
    int line_no = 0;
    int have_header = 0;
    while (*p) {
        const char *nl = strchr(p, '\n');
        size_t n = nl ? (size_t)(nl - p) : strlen(p);
        if (n >= 256) return -HA_ERR_FORMAT;
        char line[256];
        memcpy(line, p, n);
        line[n] = 0;
        p = nl ? nl + 1 : p + n;
        line_no++;
        ha_trim(line);
        if (line[0] == 0 || line[0] == '#') continue;

        if (!have_header) {
            /* 首行必须是 HALOANIM <ver>；后面可以有空格 / # 注释。 */
            char *sp = line;
            char *ver = NULL;
            while (*sp && *sp != ' ' && *sp != '\t') sp++;
            if (*sp) {
                *sp++ = 0;
                while (*sp == ' ' || *sp == '\t') sp++;
                ver = sp;
                char *vend = ver;
                while (*vend && *vend != ' ' && *vend != '\t' && *vend != '#') vend++;
                *vend = 0;
            }
            if (strcmp(line, "HALOANIM") != 0) return -HA_ERR_FORMAT;
            long long v;
            if (ha_parse_ll(ver ? ver : "", 0, 1000000, &v) != 0) return -HA_ERR_FORMAT;
            if (v != HALO_ANIM_VER) return -HA_ERR_VERSION;
            have_header = 1;
            continue;
        }

        char *eq = strchr(line, '=');
        if (!eq) return -HA_ERR_FORMAT;
        *eq = 0;
        char *key = line;
        char *val = eq + 1;
        ha_trim(key);
        ha_trim(val);
        if (!*key) return -HA_ERR_FORMAT;

        if (strcmp(key, "on") == 0) {
            long long v;
            if (ha_parse_ll(val, 0, 1, &v) != 0) return -HA_ERR_FORMAT;
            c.on = (int)v;
        } else if (strcmp(key, "pattern") == 0) {
            int pat;
            if (halo_anim_pattern_from(val, &pat) != 0) return -HA_ERR_PATTERN;
            c.pattern = pat;
        } else if (strcmp(key, "speed_ms") == 0) {
            long long v;
            if (ha_parse_ll(val, 0, 100000000LL, &v) != 0) return -HA_ERR_FORMAT;
            if (v < 100) v = 100;
            if (v > 30000) v = 30000;
            c.speed_ms = (int)v;
        } else if (strcmp(key, "bright") == 0) {
            long long v;
            if (ha_parse_ll(val, 0, 1000000, &v) != 0) return -HA_ERR_FORMAT;
            if (v < 0) v = 0;
            if (v > 100) v = 100;
            c.bright = (int)v;
        } else if (strcmp(key, "rev") == 0) {
            long long v;
            if (ha_parse_ll(val, 0, 2147483647LL, &v) != 0) return -HA_ERR_FORMAT;
            c.rev = v;
        } else if (key[0] == 'c' && key[1] >= '0' && key[1] <= '3' && key[2] == 0) {
            uint32_t col;
            if (ha_parse_color(val, &col) != 0) return -HA_ERR_FORMAT;
            c.colors[key[1] - '0'] = col;
        }
        /* 未知键忽略，向前兼容。 */
    }
    if (!have_header) return -HA_ERR_FORMAT;
    *out = c;
    return 0;
}

/* 读取控制文件（只读、防 FIFO/符号链接/阻塞）。成功返回 0；失败返回 -HA_ERR_*。 */
static HA_UNUSED int halo_anim_read(const char *path, char *buf, size_t cap) {
    if (!path || !buf || cap < 2) return -HA_ERR_FORMAT;
    int fd = open(path, O_RDONLY | O_CLOEXEC | O_NOFOLLOW | O_NONBLOCK);
    if (fd < 0) return -HA_ERR_MISSING;
    struct stat st;
    if (fstat(fd, &st) != 0 || !S_ISREG(st.st_mode)) {
        close(fd);
        return -HA_ERR_MISSING;
    }
    if (st.st_size <= 0) {
        close(fd);
        return -HA_ERR_FORMAT;
    }
    if ((unsigned long long)st.st_size > HALO_ANIM_MAX_BYTES ||
        (unsigned long long)st.st_size >= (unsigned long long)cap) {
        close(fd);
        return -HA_ERR_TOO_BIG;
    }
    size_t total = 0;
    while (total < cap - 1) {
        ssize_t r = read(fd, buf + total, cap - 1 - total);
        if (r < 0) {
            if (errno == EINTR) continue;
            close(fd);
            return -HA_ERR_MISSING;
        }
        if (r == 0) break;
        total += (size_t)r;
        if (total >= HALO_ANIM_MAX_BYTES) break;
    }
    close(fd);
    if (total == 0 || total > HALO_ANIM_MAX_BYTES) return -HA_ERR_FORMAT;
    if (memchr(buf, 0, total) != NULL) return -HA_ERR_FORMAT;
    buf[total] = 0;
    return 0;
}

#endif /* HALO_ANIM_H */
