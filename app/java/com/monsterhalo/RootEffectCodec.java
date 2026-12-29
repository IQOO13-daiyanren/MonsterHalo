package com.monsterhalo;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Root 自定义 Plus / Ultra 的配置码：可直接复制发到 QQ，再粘贴导入。 */
final class RootEffectCodec {
    static final String PLUS_PREFIX = "MH1P:";
    static final String ULTRA_PREFIX = "MH1U:";
    private static final int MAX_CODE_LENGTH = 8192;

    static final class Decoded {
        boolean plus;
        String name = "";
        int[][] shape;
        int speedMs = 2000;
        int brightness = 100;
        int durationMs = 0;
        int[] colors;
        UltraCodec.Fx ultra;
    }

    private RootEffectCodec() {
    }

    static String encodePlus(String name, int[][] shape, int speedMs, int brightness,
                             int durationMs, int[] colors) {
        StringBuilder p = new StringBuilder();
        p.append(cleanName(name)).append('\n');
        p.append(formatShape(shape)).append('\n');
        p.append(speedMs).append(',').append(brightness).append(',').append(durationMs).append('\n');
        p.append(formatColors(colors));
        return PLUS_PREFIX + enc(p.toString());
    }

    static String encodeUltra(String name, UltraCodec.Fx fx) {
        if (fx == null) return "";
        return ULTRA_PREFIX + enc(cleanName(name) + "\n" + UltraCodec.format(fx));
    }

    static Decoded decode(String code) {
        if (code == null) return null;
        String s = code.replaceAll("\\s+", "");
        if (s.length() == 0 || s.length() > MAX_CODE_LENGTH) return null;
        boolean plus;
        if (s.startsWith(PLUS_PREFIX)) plus = true;
        else if (s.startsWith(ULTRA_PREFIX)) plus = false;
        else return null;
        try {
            String payload = dec(s.substring(plus ? PLUS_PREFIX.length() : ULTRA_PREFIX.length()));
            String[] lines = payload.split("\n", -1);
            Decoded d = new Decoded();
            d.plus = plus;
            if (plus) {
                if (lines.length != 4) return null;
                d.name = parseName(lines[0]);
                d.shape = new int[4][5];
                if (!parseShape(lines[1], d.shape)) return null;
                String[] nums = lines[2].split(",", -1);
                if (nums.length != 3) return null;
                d.speedMs = Integer.parseInt(nums[0].trim());
                d.brightness = Integer.parseInt(nums[1].trim());
                d.durationMs = Integer.parseInt(nums[2].trim());
                if (d.speedMs < 100 || d.speedMs > 3000) return null;
                if (d.brightness < 1 || d.brightness > 100) return null;
                if (d.durationMs < 0 || d.durationMs > 30000) return null;
                d.colors = parseColors(lines[3]);
                if (d.colors == null) return null;
            } else {
                if (lines.length != 2) return null;
                d.name = parseName(lines[0]);
                d.ultra = new UltraCodec.Fx();
                if (!UltraCodec.parse(lines[1], d.ultra)) return null;
            }
            return d;
        } catch (Exception e) {
            return null;
        }
    }

    private static String enc(String s) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(
                s.getBytes(StandardCharsets.UTF_8));
    }

    private static String dec(String s) {
        return new String(Base64.getUrlDecoder().decode(s), StandardCharsets.UTF_8);
    }

    private static String cleanName(String name) {
        String n = name == null ? "" : name.trim();
        if (n.indexOf('\n') >= 0 || n.indexOf('\r') >= 0 || n.indexOf('|') >= 0) return "";
        return n.length() > 20 ? n.substring(0, 20) : n;
    }

    private static String parseName(String name) {
        String n = name == null ? "" : name.trim();
        if (n.length() > 20 || n.indexOf('\r') >= 0 || n.indexOf('|') >= 0) return null;
        return n;
    }

    private static String formatShape(int[][] shape) {
        StringBuilder sb = new StringBuilder();
        for (int lamp = 0; lamp < 4; lamp++) {
            if (lamp > 0) sb.append(';');
            for (int j = 0; j < 5; j++) {
                if (j > 0) sb.append(',');
                sb.append(shape[lamp][j]);
            }
        }
        return sb.toString();
    }

    private static boolean parseShape(String s, int[][] out) {
        if (s == null || s.length() == 0) return false;
        String[] rows = s.split(";", -1);
        if (rows.length != 4) return false;
        for (int lamp = 0; lamp < 4; lamp++) {
            String[] f = rows[lamp].split(",", -1);
            if (f.length != 5) return false;
            int sum = 0;
            for (int j = 0; j < 5; j++) {
                int v = Integer.parseInt(f[j].trim());
                if (v < 0 || v > 100) return false;
                out[lamp][j] = v;
                if (j < 4) sum += v;
            }
            if (sum <= 0) return false;
        }
        return true;
    }

    private static String formatColors(int[] colors) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            if (i > 0) sb.append(',');
            int c = colors == null || i >= colors.length ? 0xFFFFFFFF : colors[i];
            sb.append(String.format(java.util.Locale.US, "%08X", c));
        }
        return sb.toString();
    }

    private static int[] parseColors(String s) {
        String[] f = s.split(",", -1);
        if (f.length != 4) return null;
        int[] out = new int[4];
        try {
            for (int i = 0; i < 4; i++) {
                long v = Long.parseLong(f[i].trim(), 16);
                if (v < 0 || v > 0xFFFFFFFFL) return null;
                out[i] = (int) v;
            }
        } catch (Exception e) {
            return null;
        }
        return out;
    }
}
