package com.monsterhalo;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

/** Binder 自制光效配置码：MH1B:<base64(name\nspec)>。 */
final class BinderCodeCodec {
    static final String PREFIX = "MH1B:";
    private static final int MAX_CODE_LENGTH = 8192;

    static final class Decoded {
        String name;
        List<BinderCustom.Segment> segs;
    }

    private BinderCodeCodec() {
    }

    static String encode(String name, List<BinderCustom.Segment> segs) {
        if (segs == null || segs.isEmpty()) return "";
        String n = cleanName(name);
        String spec = BinderCustom.formatSpec(segs);
        if (spec.length() == 0) return "";
        String payload = n + "\n" + spec;
        return PREFIX + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
    }

    static Decoded decode(String code) {
        if (code == null) return null;
        String s = code.replaceAll("\\s+", "");
        if (!s.startsWith(PREFIX) || s.length() > MAX_CODE_LENGTH) return null;
        try {
            String payload = new String(Base64.getUrlDecoder().decode(
                    s.substring(PREFIX.length())), StandardCharsets.UTF_8);
            String[] lines = payload.split("\n", -1);
            if (lines.length != 2) return null;
            String n = lines[0].trim();
            if (n.length() > 20 || n.indexOf('\r') >= 0) return null;
            List<BinderCustom.Segment> segs = BinderCustom.parseSpec(lines[1]);
            if (segs.isEmpty()) return null;
            Decoded d = new Decoded();
            d.name = n;
            d.segs = segs;
            return d;
        } catch (Exception e) {
            return null;
        }
    }

    private static String cleanName(String name) {
        String n = name == null ? "" : name.trim();
        if (n.indexOf('\n') >= 0 || n.indexOf('\r') >= 0) return "";
        return n.length() > 20 ? n.substring(0, 20) : n;
    }
}
