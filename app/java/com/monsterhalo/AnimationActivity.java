package com.monsterhalo;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.util.Locale;

/**
 * 实时动画页：5 类图案 + 四灯颜色 + 速度 + 亮度 + 开始/停止。
 *
 * 数据通道：只写 App 外部私有目录 files/halo_anim（HALOANIM 1，tmp+rename），
 * 不写任何 SharedPreferences 键（只读 mode / 首次进入时的 p0..p3 作默认色）。
 * 执行器按控制文件实时驱动后盖；本页只做参数下发与 HaloPreview 示意预览。
 *
 * 生命周期（与 lead/engine 定稿一致）：
 *   - 点停止 / 点返回或系统返回（Activity finishing）→ 写 on=0，旧灯效由执行器恢复；
 *   - 按 Home / 锁屏 / 切后台（不 finishing）→ 不写 on=0，执行器继续；
 *   - 划掉最近任务 / 强杀无可靠回调，重开 App 后由主界面横幅或本页显式停止；
 *   - 状态只认执行器状态文件（anim_ver/anim_req/anim_on/anim_rev/anim_err），
 *     不把“文件写入成功”当作“灯已经亮了”。
 *
 * 页面本身不申请任何新权限，不部署/启动执行器（由主界面一键启动负责）。
 */
public class AnimationActivity extends Activity {

    // 状态轮询：执行器关键状态变化会在 ≤300ms 内重写状态文件；400ms 足够及时且不折腾磁盘。
    private static final int STATUS_POLL_MS = 400;
    private static final int STATUS_READ_MAX = 4096;
    private static final long STORAGE_ERR_TOAST_GAP = 2500L;
    private static final long PENDING_STOP_TIMEOUT_MS = 2200L;

    // 界面速度滑杆覆盖主界面既有 300–10000ms 习惯；执行器允许 100–30000ms，
    // 读到范围外的文件值保留原值，只有用户拖动后才写回滑杆范围内的值。
    private static final int UI_SPEED_MIN = 300;
    private static final int UI_SPEED_MAX = 10000;

    private static final int AMBER = 0xFFFFA000;

    private static final String[] PATTERN_HINTS = {
            "四色沿灯环首尾相接、循环流动；四颗灯的颜色都参与。",
            "亮灯沿左上→右上→右下→左下（物理顺时针）绕圈；四灯各用自身颜色。",
            "亮点后拖三格渐暗的尾巴；四灯各用自身颜色。",
            "四灯依次点亮，最后全亮后从头开始；四灯各用自身颜色。",
            "只用颜色 1、2（左上、右上）在双色间整体呼吸；左下、右下不参与。"
    };

    private Ui ui;
    private SharedPreferences sp;
    private final Handler uiThread = new Handler(Looper.getMainLooper());

    private HaloPreview preview;
    private HaloAnim spec;

    // 页面/控件
    private TextView headerChip;
    private TextView statusText;
    private final LinearLayout[] patternCells = new LinearLayout[HaloAnim.PATTERN_COUNT];
    private final TextView[] patternNames = new TextView[HaloAnim.PATTERN_COUNT];
    private TextView patternHint;
    private LinearLayout colorRow;
    private SeekBar speedBar;
    private SeekBar brightBar;
    private TextView speedVal;
    private TextView brightVal;
    private TextView actionBtn;

    // 执行器状态（自己解析 anim_*，不依赖 HaloStatus 未来字段）
    private int mode = 0;
    private boolean live;
    private boolean supported;
    private boolean storageOk;
    private int aVer;
    private int aReq;
    private int aOn;
    private int aFps;
    private int aErr;
    private int aRev;
    private String aPattern = "";

    // 本地状态
    private boolean dirty;
    private boolean bindingSliders;
    private boolean resumed;
    private boolean everActive;
    private boolean pendingStop;
    private long pendingStopAt;
    private long lastWriteAt;
    private long lastErrToastAt;

    private final Runnable statusPoll = new Runnable() {
        @Override
        public void run() {
            if (isFinishing() || isDestroyed()) return;
            readEngineState();
            refreshUi();
            uiThread.postDelayed(this, STATUS_POLL_MS);
        }
    };

    // ---------------- 生命周期 ----------------

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui = new Ui(this);
        sp = getSharedPreferences("halo", 0);
        spec = loadSpec();
        mode = readMode();
        readEngineState();
        buildUi();
        bindSpecToUi();
        refreshUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        // 从后台回来：若本地没有未保存的改动，以控制文件为准（脚本/主界面可能改过它）。
        if (!dirty) {
            HaloAnim disk = HaloAnimFile.read(this);
            if (disk != null) {
                spec = disk;
                if (spec.on) everActive = true;
                bindSpecToUi();
            }
        }
        readEngineState();
        if (preview != null) preview.setAnimationPaused(false);
        bindPreview();
        refreshUi();
        uiThread.removeCallbacks(statusPoll);
        uiThread.post(statusPoll);
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        uiThread.removeCallbacks(statusPoll);
        if (preview != null) preview.setAnimationPaused(true);
        if (isFinishing()) {
            stopForFinish();
        } else {
            // Home / 锁屏：不写 on=0，只把尚未落盘的参数写进去；动画由执行器继续。
            flushDirty();
        }
    }

    @Override
    protected void onStop() {
        if (isFinishing()) stopForFinish();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        uiThread.removeCallbacks(statusPoll);
        uiThread.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /** 返回 / 退出动画页：停止本次动画（on=0，不删文件、保留参数）。 */
    private void stopForFinish() {
        if (spec == null) return;
        if (!spec.on && !dirty) return;
        spec.on = false;
        if (HaloAnimFile.write(this, spec)) {
            dirty = false;
            pendingStop = false;
        }
        // 写失败时不做二次重试；主界面 onResume 会按 halo_anim 兜底（横幅/停止）并提示。
    }

    // ---------------- 数据读取 ----------------

    private HaloAnim loadSpec() {
        HaloAnim s = HaloAnimFile.read(this);
        if (s != null) return s;
        s = HaloAnim.defaults();
        // 首次进入沿用主界面当前四灯颜色（只读 p0..p3，不写 prefs）。
        try {
            for (int i = 0; i < 4; i++) {
                s.colors[i] = sp.getInt("p" + i, HaloAnim.DEFAULT_COLORS[i]);
            }
        } catch (RuntimeException ignored) {
            s.colors = HaloAnim.DEFAULT_COLORS.clone();
        }
        s.normalize();
        return s;
    }

    private int readMode() {
        try {
            int m = sp.getInt("mode", 0);
            if (m < 0 || m > 11) m = 0;
            return m;
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private File statusFile() {
        File d = getExternalFilesDir(null);
        return d == null ? null : new File(d, "halo_status.json");
    }

    private String readStatusText(File f) {
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            byte[] buf = new byte[STATUS_READ_MAX];
            int total = 0;
            while (total < buf.length) {
                int n = in.read(buf, total, buf.length - total);
                if (n <= 0) break;
                total += n;
            }
            return total > 0 ? new String(buf, 0, total, "UTF-8") : null;
        } catch (Throwable t) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    /** 读状态文件并解析动画字段；语义与 MainActivity.updateStatusUi 的 live 判定保持一致。 */
    private void readEngineState() {
        File f = statusFile();
        boolean fresh = f != null && f.exists()
                && System.currentTimeMillis() - f.lastModified() < 8000;
        String raw = fresh ? readStatusText(f) : null;
        HaloStatus st = HaloStatus.parse(fresh ? raw : null);
        boolean freshLive = fresh && raw != null && (!st.hasAttach || st.attached == 1);

        int ver = 0, req = 0, on = 0, fps = 0, err = 0, rev = 0;
        String pat = "";
        boolean hasAnim = raw != null && raw.contains("\"anim_ver\":");
        if (hasAnim) {
            ver = HaloStatus.jsonInt(raw, "anim_ver", 0);
            req = HaloStatus.jsonInt(raw, "anim_req", 0);
            on = HaloStatus.jsonInt(raw, "anim_on", 0);
            fps = HaloStatus.jsonInt(raw, "anim_fps", 0);
            err = HaloStatus.jsonInt(raw, "anim_err", 0);
            rev = HaloStatus.jsonInt(raw, "anim_rev", 0);
            String p = HaloStatus.jsonString(raw, "anim_pattern");
            pat = p == null ? "" : p;
        }
        live = freshLive;
        supported = live && hasAnim && ver >= 1;
        aVer = ver;
        aReq = req;
        aOn = on;
        aFps = fps;
        aErr = err;
        aRev = rev;
        aPattern = pat;
        mode = readMode();
        storageOk = HaloAnimFile.storageReady(this);
        if (spec != null && spec.on) everActive = true;
        if (live && supported && (aReq == 1 || aOn == 1)) everActive = true;
    }

    // ---------------- 数据写入 ----------------

    private boolean engineRequested() {
        return live && supported && (aReq == 1 || aOn == 1);
    }

    private boolean isRequested() {
        return spec != null && (spec.on || engineRequested());
    }

    /** 参数改动：立即/节流写控制文件；不改变 on，不碰任何 prefs。 */
    private void specEdited(boolean immediate) {
        dirty = true;
        bindPreview();
        if (immediate) persistNow();
        else persistThrottled();
    }

    private void persistThrottled() {
        dirty = true;
        long now = SystemClock.uptimeMillis();
        if (now - lastWriteAt >= 90L) {
            lastWriteAt = now;
            persistNow();
        }
    }

    private boolean persistNow() {
        if (spec == null) return false;
        if (HaloAnimFile.write(this, spec)) {
            dirty = false;
            lastWriteAt = SystemClock.uptimeMillis();
            return true;
        }
        errToast("无法写入控制文件，本次改动尚未生效；请检查存储后重试");
        return false;
    }

    private void flushDirty() {
        if (dirty) persistNow();
    }

    private void pollSoon() {
        if (!resumed) return;
        uiThread.removeCallbacks(statusPoll);
        uiThread.postDelayed(statusPoll, 120L);
    }

    // ---------------- 交互 ----------------

    private void pickColor(final int channel) {
        if (spec == null || channel < 0 || channel > 3) return;
        new ColorPicker(this, spec.colors[channel], new ColorPicker.OnPick() {
            @Override
            public void onPick(int c) {
                spec.colors[channel] = c | 0xFF000000;
                dirty = true;
                refreshColorRow();
                bindPreview();
                if (persistNow() && spec.on) pollSoon();
            }
        }).show();
    }

    private void choosePattern(int index) {
        if (spec == null || index < 0 || index >= HaloAnim.PATTERN_COUNT) return;
        if (spec.pattern == index) return;
        spec.pattern = index;
        dirty = true;
        refreshPatternSelection();
        if (patternHint != null) patternHint.setText(PATTERN_HINTS[index]);
        bindPreview();
        if (persistNow() && spec.on) pollSoon();
    }

    private void onActionClick() {
        if (spec == null) return;
        if (isRequested()) {
            stopAnimation();
        } else {
            startAnimation();
        }
    }

    private void startAnimation() {
        // 以磁盘上的最新状态为准（防止刚在别处关了执行器/光环）。
        readEngineState();
        if (spec.on || engineRequested()) {
            refreshUi();
            return;
        }
        if (!live) {
            toast("执行器未连接，请先回主界面点「一键启动」");
            refreshUi();
            return;
        }
        if (!supported) {
            toast("当前执行器不支持实时动画，请先回主界面重装 / 重启执行器");
            refreshUi();
            return;
        }
        if (mode == 11) {
            toast("光环已关闭，请先回主界面点亮「光环」再开始动画");
            refreshUi();
            return;
        }
        if (!storageOk) {
            toast("存储不可用，无法写入控制文件，动画未生效");
            refreshUi();
            return;
        }
        spec.on = true;
        if (!HaloAnimFile.write(this, spec)) {
            spec.on = false;
            errToast("无法写入控制文件，动画未生效");
            refreshUi();
            return;
        }
        dirty = false;
        pendingStop = false;
        everActive = true;
        lastWriteAt = SystemClock.uptimeMillis();
        Haptics.tap(this, Haptics.MEDIUM);
        bindPreview();
        refreshUi(); // 状态文件可能还没更新：先显示“已下发，等待执行器确认…”
        pollSoon();
    }

    private void stopAnimation() {
        if (spec == null) return;
        boolean wasLocalOn = spec.on;
        spec.on = false;
        if (!HaloAnimFile.write(this, spec)) {
            spec.on = wasLocalOn;
            errToast("无法写入停止文件，请检查存储后重试");
            refreshUi();
            return;
        }
        dirty = false;
        pendingStop = true;
        pendingStopAt = SystemClock.uptimeMillis();
        lastWriteAt = SystemClock.uptimeMillis();
        Haptics.tap(this, Haptics.MEDIUM);
        bindPreview();
        refreshUi(); // 先显示“已下发停止，等待执行器确认…”
        pollSoon();
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private void errToast(String msg) {
        long now = SystemClock.uptimeMillis();
        if (now - lastErrToastAt < STORAGE_ERR_TOAST_GAP) return;
        lastErrToastAt = now;
        toast(msg);
    }

    private void attachTap(final View v, final int level) {
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    Fx.press(view);
                } else if (a == MotionEvent.ACTION_UP) {
                    Fx.release(view);
                    Haptics.tap(AnimationActivity.this, level);
                } else if (a == MotionEvent.ACTION_CANCEL) {
                    Fx.release(view);
                }
                return false;
            }
        });
    }

    // ---------------- 界面 ----------------

    private void buildUi() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(Ui.BG);
        if (Build.VERSION.SDK_INT >= 35) {
            // Android 15+ 强制 edge-to-edge；和 MainActivity 一样自己把系统栏让出来。
            outer.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    Insets bars = insets.getInsets(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                    return insets;
                }
            });
        }

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        sv.setVerticalScrollBarEnabled(false);
        sv.setFillViewport(false);
        outer.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(ui.dp(18), ui.dp(12), ui.dp(18), ui.dp(26));
        sv.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        content.addView(buildHeader(), ui.lp(-1, -2, 0, 14));

        // 预览
        LinearLayout pcard = new LinearLayout(this);
        pcard.setOrientation(LinearLayout.VERTICAL);
        pcard.setBackground(ui.cardBg());
        pcard.setClipToOutline(true);
        preview = new HaloPreview(this);
        preview.setOnLamp(new HaloPreview.OnLamp() {
            @Override
            public void onLamp(int i) {
                pickColor(i);
            }
        });
        pcard.addView(preview, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        content.addView(pcard, ui.lp(-1, -2, 0, 4));

        TextView cap = ui.text("后盖示意 · 非硬件回读 · 预览不模拟 25–30fps 与每通道 200 限幅",
                10.5f, Ui.FAINT);
        cap.setGravity(Gravity.CENTER);
        content.addView(cap, ui.lp(-1, -2, 2, 10));

        // 状态卡
        LinearLayout scard = new LinearLayout(this);
        scard.setOrientation(LinearLayout.VERTICAL);
        scard.setBackground(ui.round(0xFF1B1B21, 16));
        scard.setPadding(ui.dp(14), ui.dp(11), ui.dp(14), ui.dp(11));
        statusText = ui.text("", 12.5f, Ui.SUB);
        statusText.setLineSpacing(ui.dp(2), 1.1f);
        scard.addView(statusText);
        content.addView(scard, ui.lp(-1, -2, 0, 12));

        // 图案卡
        content.addView(buildPatternCard(), ui.lp(-1, -2, 0, 12));

        // 颜色卡
        content.addView(buildColorCard(), ui.lp(-1, -2, 0, 12));

        // 速度/亮度卡
        content.addView(buildSpeedBrightCard(), ui.lp(-1, -2, 0, 12));

        // 说明
        TextView foot = ui.text(
                "动画由执行器内置引擎实时驱动，本页只下发参数并显示示意预览。\n"
                        + "点返回会停止动画并恢复原灯效；按 Home / 锁屏不主动停（锁屏是否持续以真机为准）。\n"
                        + "若刚用过系统官方光效，请先在系统里关闭它，否则可能与 MonsterHalo 互相覆盖。",
                10.5f, Ui.FAINT);
        foot.setLineSpacing(ui.dp(2), 1.12f);
        content.addView(foot, ui.lp(-1, -2, 2, 4));

        // 底部固定操作栏
        View divider = new View(this);
        divider.setBackgroundColor(Ui.DIVIDER);
        outer.addView(divider, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ui.dp(1)));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(ui.dp(18), ui.dp(10), ui.dp(18), ui.dp(12));

        actionBtn = ui.chip("开始动画", true);
        actionBtn.setTextSize(15f);
        actionBtn.setContentDescription("开始或停止实时动画");
        actionBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onActionClick();
            }
        });
        attachTap(actionBtn, Haptics.MEDIUM);
        bottom.addView(actionBtn, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ui.dp(50)));

        TextView bottomHint = ui.text(
                "返回=停止并恢复原灯效 · Home/锁屏=继续（实际以真机为准）", 10f, Ui.FAINT);
        bottomHint.setGravity(Gravity.CENTER);
        bottom.addView(bottomHint, ui.lp(-1, -2, 6, 0));
        outer.addView(bottom, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        setContentView(outer);
    }

    private View buildHeader() {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        TextView back = ui.text("‹ 返回", 13.5f, Ui.SUB);
        back.setGravity(Gravity.CENTER);
        back.setPadding(ui.dp(10), ui.dp(7), ui.dp(10), ui.dp(7));
        back.setBackground(ui.round(0xFF1B1B21, 16));
        back.setContentDescription("返回主界面");
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        attachTap(back, Haptics.MEDIUM);
        head.addView(back);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = ui.dp(12);
        head.addView(titles, tlp);

        TextView title = ui.text("实时动画", 27f, Ui.TEXT);
        title.setTypeface(Ui.BLACK);
        title.setLetterSpacing(-0.02f);
        Ui.gradient(title, new int[]{Ui.PINK, Ui.PURPLE, Ui.CYAN});
        titles.addView(title);
        titles.addView(ui.text("实时参数 · 示意预览", 11f, Ui.SUB), ui.lp(-2, -2, 3, 0));

        headerChip = ui.text("执行器 已连接", 11f, Ui.SUB);
        headerChip.setGravity(Gravity.CENTER);
        headerChip.setTypeface(Ui.MEDIUM);
        headerChip.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setColor(0xFF14141A);
        chipBg.setCornerRadius(ui.dp(20));
        chipBg.setStroke(ui.dp(1), Ui.LINE);
        headerChip.setBackground(chipBg);
        head.addView(headerChip);
        return head;
    }

    private View buildPatternCard() {
        LinearLayout card = ui.card();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(ui.label("图案"), new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(ui.text("实时切换", 12f, Ui.SUB));
        card.addView(head);

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 3; i++) addPatternCell(row1, i);
        card.addView(row1, ui.lp(-1, -2, 10, 0));

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        addPatternCell(row2, 3);
        addPatternCell(row2, 4);
        View blank = new View(this);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, ui.dp(58), 1f);
        blp.setMargins(ui.dp(3), ui.dp(8), ui.dp(3), 0);
        row2.addView(blank, blp);
        card.addView(row2);

        patternHint = ui.text("", 11.5f, Ui.SUB);
        patternHint.setLineSpacing(ui.dp(2), 1.1f);
        card.addView(patternHint, ui.lp(-1, -2, 10, 0));
        return card;
    }

    private void addPatternCell(LinearLayout row, final int index) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(ui.dp(3), ui.dp(10), ui.dp(3), ui.dp(9));
        cell.setBackground(cellBg(false));
        TextView name = ui.text(HaloAnim.PATTERN_NAMES[index], 12.5f, Ui.TEXT);
        name.setTypeface(Ui.MEDIUM);
        name.setGravity(Gravity.CENTER);
        cell.addView(name);
        patternCells[index] = cell;
        patternNames[index] = name;
        cell.setContentDescription("图案：" + HaloAnim.PATTERN_NAMES[index]);
        cell.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                choosePattern(index);
            }
        });
        attachTap(cell, Haptics.LIGHT);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ui.dp(58), 1f);
        lp.setMargins(ui.dp(3), ui.dp(8), ui.dp(3), 0);
        row.addView(cell, lp);
    }

    private GradientDrawable cellBg(boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(ui.dp(16));
        if (on) {
            g.setColors(new int[]{0x33FF3D8B, 0x33A05CFF});
            g.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
            g.setStroke(ui.dp(1.4f), Ui.PINK);
        } else {
            g.setColor(0xFF17171C);
            g.setStroke(ui.dp(1), 0x0AFFFFFF);
        }
        return g;
    }

    private View buildColorCard() {
        LinearLayout card = ui.card();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(ui.label("四灯颜色"), new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(ui.text("点圆点或后盖光环改色", 11.5f, Ui.SUB));
        card.addView(head);

        colorRow = new LinearLayout(this);
        colorRow.setOrientation(LinearLayout.HORIZONTAL);
        card.addView(colorRow, ui.lp(-1, -2, 10, 0));

        TextView help = ui.text(
                "编号从左到右：1 左上、2 右上、3 左下、4 右下。\n"
                        + "双色呼吸只用 1、2（左上、右上）；其余图案四色都参与。",
                10.5f, Ui.FAINT);
        help.setLineSpacing(ui.dp(1), 1.1f);
        card.addView(help, ui.lp(-1, -2, 8, 0));
        return card;
    }

    private void refreshColorRow() {
        if (colorRow == null || spec == null) return;
        colorRow.removeAllViews();
        for (int pos = 0; pos < 4; pos++) {
            final int channel = HaloAnim.DISPLAY_ORDER[pos];
            LinearLayout wrap = new LinearLayout(this);
            wrap.setOrientation(LinearLayout.VERTICAL);
            wrap.setGravity(Gravity.CENTER_HORIZONTAL);

            TextView dot = ui.lampDot(pos, spec.colors[channel], false);
            dot.setContentDescription("颜色 " + (pos + 1) + " " + HaloAnim.LAMP_NAMES[pos]);
            dot.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    pickColor(channel);
                }
            });
            attachTap(dot, Haptics.LIGHT);
            wrap.addView(dot, new LinearLayout.LayoutParams(ui.dp(46), ui.dp(46)));

            TextView label = ui.text(HaloAnim.LAMP_NAMES[pos], 10f, Ui.FAINT);
            label.setGravity(Gravity.CENTER);
            wrap.addView(label, ui.lp(-2, -2, 4, 0));
            colorRow.addView(wrap, new LinearLayout.LayoutParams(0, ui.dp(68), 1f));
        }
    }

    private View buildSpeedBrightCard() {
        LinearLayout card = ui.card();

        LinearLayout sHead = new LinearLayout(this);
        sHead.setOrientation(LinearLayout.HORIZONTAL);
        sHead.setGravity(Gravity.CENTER_VERTICAL);
        sHead.addView(ui.label("速度"), new LinearLayout.LayoutParams(0, -2, 1f));
        speedVal = ui.text("", 12.5f, Ui.SUB);
        sHead.addView(speedVal);
        card.addView(sHead);

        speedBar = ui.slider(UI_SPEED_MAX - UI_SPEED_MIN, 0);
        speedBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (bindingSliders) return;
                spec.speedMs = UI_SPEED_MIN + progress;
                speedVal.setText(formatSpeed(spec.speedMs));
                specEdited(false);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                flushDirty();
                if (spec.on) pollSoon();
            }
        });
        card.addView(speedBar, ui.lp(-1, -2, 4, 0));
        card.addView(ui.text("往左更快，往右更慢（一轮 0.3–10 秒，默认 2 秒）。", 10.5f, Ui.FAINT),
                ui.lp(-1, -2, 0, 4));

        card.addView(ui.divider());

        LinearLayout bHead = new LinearLayout(this);
        bHead.setOrientation(LinearLayout.HORIZONTAL);
        bHead.setGravity(Gravity.CENTER_VERTICAL);
        bHead.addView(ui.label("亮度"), new LinearLayout.LayoutParams(0, -2, 1f));
        brightVal = ui.text("", 12.5f, Ui.SUB);
        bHead.addView(brightVal);
        card.addView(bHead);

        brightBar = ui.slider(HaloAnim.BRIGHT_MAX, 0);
        brightBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (bindingSliders) return;
                spec.bright = progress;
                brightVal.setText(progress + "%");
                specEdited(false);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                flushDirty();
                if (spec.on) pollSoon();
            }
        });
        card.addView(brightBar, ui.lp(-1, -2, 4, 0));
        card.addView(ui.text("0% 全灭；硬件每通道最高 200，100% 不等于 255。", 10.5f, Ui.FAINT),
                ui.lp(-1, -2, 0, 4));
        return card;
    }

    // ---------------- 刷新 ----------------

    private void bindSpecToUi() {
        if (spec == null) return;
        bindingSliders = true;
        if (speedBar != null) {
            int prog = Math.max(UI_SPEED_MIN, Math.min(UI_SPEED_MAX, spec.speedMs)) - UI_SPEED_MIN;
            speedBar.setProgress(prog);
        }
        if (brightBar != null) {
            brightBar.setProgress(Math.max(0, Math.min(HaloAnim.BRIGHT_MAX, spec.bright)));
        }
        bindingSliders = false;
        if (speedVal != null) speedVal.setText(formatSpeed(spec.speedMs));
        if (brightVal != null) brightVal.setText(Math.max(0, Math.min(100, spec.bright)) + "%");
        if (patternHint != null) patternHint.setText(PATTERN_HINTS[
                Math.max(0, Math.min(HaloAnim.PATTERN_COUNT - 1, spec.pattern))]);
        refreshPatternSelection();
        refreshColorRow();
        bindPreview();
    }

    private void refreshPatternSelection() {
        if (spec == null) return;
        for (int i = 0; i < HaloAnim.PATTERN_COUNT; i++) {
            if (patternCells[i] == null) continue;
            boolean on = i == spec.pattern;
            patternCells[i].setBackground(cellBg(on));
            if (patternNames[i] != null) {
                patternNames[i].setTextColor(on ? 0xFFFFFFFF : Ui.TEXT);
            }
        }
    }

    private void bindPreview() {
        if (preview == null || spec == null) return;
        boolean run = spec.on && mode != 11;
        preview.setAnimationState(spec.colors, spec.pattern, spec.speedMs, spec.bright, run);
    }

    private void refreshUi() {
        if (statusText == null || actionBtn == null || spec == null || ui == null) return;
        refreshPatternSelection();
        if (patternHint != null) {
            patternHint.setText(PATTERN_HINTS[
                    Math.max(0, Math.min(HaloAnim.PATTERN_COUNT - 1, spec.pattern))]);
        }
        if (speedVal != null) speedVal.setText(formatSpeed(spec.speedMs));
        if (brightVal != null) brightVal.setText(Math.max(0, Math.min(100, spec.bright)) + "%");
        bindPreview();
        refreshHeaderChip();
        refreshStatusAndButton();
    }

    private void refreshHeaderChip() {
        if (headerChip == null) return;
        String text;
        int color;
        if (!live) {
            text = "执行器 未连接";
            color = Ui.FAINT;
        } else if (!supported) {
            text = "执行器 需更新";
            color = AMBER;
        } else if (aOn == 1) {
            text = "动画 运行中";
            color = Ui.GREEN;
        } else {
            text = "执行器 已连接";
            color = Ui.GREEN;
        }
        headerChip.setText(text);
        headerChip.setTextColor(color);
    }

    private String currentPatternName() {
        if (aPattern != null && aPattern.length() > 0) return HaloAnim.patternNameOf(aPattern);
        return HaloAnim.patternName(spec.pattern);
    }

    private String fpsText() {
        return aFps > 0 ? " · 约 " + aFps + " fps" : "";
    }

    private void refreshStatusAndButton() {
        boolean requested = isRequested();
        if (requested) everActive = true;

        // 停止请求发出后，等执行器确认；超时则把状态让回“外部请求/仍在运行”，按钮恢复可用。
        if (pendingStop && (aReq == 0 && aOn == 0)) pendingStop = false;
        boolean stopWait = pendingStop && !spec.on && (aReq == 1 || aOn == 1)
                && SystemClock.uptimeMillis() - pendingStopAt < PENDING_STOP_TIMEOUT_MS;

        String msg;
        int color;
        if (!live) {
            if (spec.on) {
                msg = "执行器未连接。动画请求已保存；执行器启动后会继续。\n"
                        + "可点「停止动画」清除请求，或回主界面点「一键启动」。";
            } else {
                msg = "执行器未连接。请先回主界面点「一键启动」，再回来开始动画。";
            }
            color = AMBER;
        } else if (!supported) {
            msg = "当前执行器不支持实时动画（需要更新到 23.0）。\n"
                    + "请回主界面点「重装 / 重启执行器」；更新后已保存的请求会自动续播。";
            color = AMBER;
        } else if (aErr >= 1 && aErr <= 6) {
            msg = HaloAnim.errText(aErr);
            if (aOn == 1) msg += "\n执行器仍在播放上一份有效设置。";
            else if (spec.on) msg += "\n动画未生效；可点「停止动画」清除请求。";
            color = AMBER;
        } else if (aErr == 7) {
            msg = "已请求动画，但光环处于关闭状态，动画被压制。\n"
                    + "回主界面点亮「光环」后会自动开始（不会先恢复旧灯效）；也可在此点「停止动画」。";
            color = AMBER;
        } else if (spec.on) {
            if (aReq == 1 && aOn == 1 && aRev == spec.rev) {
                msg = "运行中 · " + currentPatternName() + fpsText();
                color = Ui.GREEN;
            } else if (aReq == 1 && aOn == 1) {
                msg = "运行中 · " + currentPatternName() + fpsText()
                        + "\n参数确认中（执行器仍在应用上一组参数）。";
                color = Ui.GREEN;
            } else {
                msg = "已下发，等待执行器确认…";
                color = Ui.SUB;
            }
        } else if (stopWait) {
            msg = "已下发停止，等待执行器确认…";
            color = Ui.SUB;
        } else if (aReq == 1 || aOn == 1) {
            // 文件不是本地请求（脚本/其他写入者），但执行器在播；仍提供停止（写外部 on=0）。
            msg = "执行器正在播放实时动画（由其他写入者控制）· " + currentPatternName() + fpsText()
                    + "\n可点「停止动画」写 on=0 停止。";
            color = Ui.GREEN;
        } else {
            pendingStop = false;
            if (mode == 11) {
                msg = "光环已关闭。请先回主界面点亮「光环」，再回来开始动画。";
                color = AMBER;
            } else if (!storageOk) {
                msg = "存储不可用，无法写入控制文件，动画未生效。";
                color = AMBER;
            } else if (everActive) {
                msg = "已停止（已恢复原有灯效）。";
                color = Ui.SUB;
            } else {
                msg = "就绪，可开始动画。";
                color = Ui.SUB;
            }
        }

        statusText.setText(msg);
        statusText.setTextColor(color);

        if (stopWait) {
            actionBtn.setText("停止中…");
            actionBtn.setEnabled(false);
            actionBtn.setAlpha(0.6f);
        } else if (requested) {
            actionBtn.setText("停止动画");
            actionBtn.setEnabled(true);
            actionBtn.setAlpha(1f);
        } else {
            boolean can = live && supported && mode != 11 && storageOk;
            actionBtn.setText("开始动画");
            actionBtn.setEnabled(can);
            actionBtn.setAlpha(can ? 1f : 0.4f);
        }
    }

    private String formatSpeed(int ms) {
        float sec = ms / 1000f;
        return String.format(Locale.US, ms < 1000 ? "%.2f 秒" : "%.1f 秒", sec);
    }
}
