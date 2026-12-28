package com.monsterhalo;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 匿名安装计数。只发送本机随机生成的安装 UUID，不发送设备信息。
 * 每个安装只上报一次；查看页面会用同一个 UUID 刷新，不会重复计数。
 */
public final class InstallStats {

    private static final String ENDPOINT =
            "https://1585794111-4n5qo1ch9x.ap-guangzhou.tencentscf.com";
    private static final String PREFS = "install_stats";
    private static final String KEY_ID = "install_id";
    private static final String KEY_REPORTED = "reported";
    private static final Pattern INSTALLS = Pattern.compile("\"installs\"\\s*:\\s*(\\d+)");

    public interface Callback {
        void onResult(int count, String error);
    }

    private static final class Result {
        final int count;
        final String error;

        Result(int count, String error) {
            this.count = count;
            this.error = error;
        }
    }

    private InstallStats() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String ensureId(Context c) {
        SharedPreferences p = prefs(c);
        String id = p.getString(KEY_ID, null);
        if (id == null || id.isEmpty()) {
            id = UUID.randomUUID().toString();
            p.edit().putString(KEY_ID, id).apply();
        }
        return id;
    }

    /** 启动时调用；已上报过的安装直接跳过。 */
    public static void reportOnce(Context c) {
        if (prefs(c).getBoolean(KEY_REPORTED, false)) return;
        final Context app = c.getApplicationContext();
        final String id = ensureId(app);
        new Thread(new Runnable() {
            @Override public void run() {
                Result result = send(id);
                if (result.count >= 0) {
                    prefs(app).edit().putBoolean(KEY_REPORTED, true).apply();
                }
            }
        }, "halo-install-report").start();
    }

    /** 查看安装数：用同一个安装 UUID 请求，只返回计数，不新增安装。 */
    public static void refresh(Context c, final Callback callback) {
        final String id = ensureId(c.getApplicationContext());
        new Thread(new Runnable() {
            @Override public void run() {
                Result result = send(id);
                if (result.count >= 0) {
                    prefs(c).edit().putBoolean(KEY_REPORTED, true).apply();
                }
                if (callback != null) callback.onResult(result.count, result.error);
            }
        }, "halo-installs-refresh").start();
    }

    private static Result send(String id) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(ENDPOINT);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            // Android 默认 User-Agent 会带 Build.MODEL 和系统版本，固定成最小标识。
            conn.setRequestProperty("User-Agent", "MonsterHalo-Android");
            byte[] payload = ("{\"id\":\"" + id + "\"}").getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(payload.length);
            OutputStream os = conn.getOutputStream();
            os.write(payload);
            os.flush();
            os.close();

            int code = conn.getResponseCode();
            InputStream in = code >= 200 && code < 300
                    ? conn.getInputStream() : conn.getErrorStream();
            StringBuilder sb = new StringBuilder();
            if (in != null) {
                BufferedReader br = new BufferedReader(
                        new InputStreamReader(in, StandardCharsets.UTF_8));
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();
            }
            String body = sb.toString();
            if (code < 200 || code >= 300) {
                return new Result(-1, "HTTP " + code);
            }
            Matcher m = INSTALLS.matcher(body);
            if (!m.find()) return new Result(-1, "响应里没有计数");
            return new Result(Integer.parseInt(m.group(1)), null);
        } catch (Throwable t) {
            return new Result(-1, t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage());
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
