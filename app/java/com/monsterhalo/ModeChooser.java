package com.monsterhalo;

import com.monsterhalo.pub.R;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.Window;
import android.widget.Button;

/**
 * 第一次启动和“设置 → 更改控制方式”共用的 Root / 免 root 选择弹窗。
 *
 * 约定：点“是”进入现有 Root 完整模式，点“否”进入免 root Binder 模式。
 * 首次启动不可取消；从设置进入时可以取消，避免误触。
 */
final class ModeChooser {

    interface OnMode {
        void onMode(String mode);
    }

    private ModeChooser() {
    }

    static AlertDialog show(final Activity activity, boolean allowCancel, final OnMode cb) {
        AlertDialog.Builder b = new AlertDialog.Builder(activity)
                .setTitle(Lang.tr("是否使用 Root？"))
                .setMessage(Lang.tr("是：Root 完整模式\n")
                        + Lang.tr("用 root 执行器直驱后盖灯光，支持 Type 0–6、逐灯时序、多段和充电灯效。\n\n")
                        + Lang.tr("否：免 root（Binder）\n")
                        + Lang.tr("不申请 root，直接调用系统后置光效服务。支持 17 个内置光效（含 10 个固定配色）、四灯颜色、亮度、速度、循环/持续循环和 1–8 段自制光效模板。\n\n")
                        + Lang.tr("选择会记住，之后可在「设置」里随时更改。切换路线时会先关闭另一条路线的灯光。"))
                .setPositiveButton(Lang.tr("是，Root"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        if (cb != null) cb.onMode(ModeStore.ROOT);
                    }
                })
                .setNegativeButton(Lang.tr("否，免 root"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        if (cb != null) cb.onMode(ModeStore.BINDER);
                    }
                });
        if (allowCancel) b.setNeutralButton(Lang.tr("取消"), null);
        final AlertDialog dialog = b.create();
        dialog.setCancelable(allowCancel);
        dialog.setCanceledOnTouchOutside(allowCancel);
        Window w = dialog.getWindow();
        if (w != null) w.setWindowAnimations(R.style.MonsterDialogAnim);
        dialog.show();

        // 跟根模式里的对话框一样补上按压缩放和触觉反馈。
        int[] ids = {AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE,
                AlertDialog.BUTTON_NEUTRAL};
        for (int id : ids) {
            Button btn = dialog.getButton(id);
            if (btn != null) Fx.pressable(btn, Haptics.LIGHT);
        }
        return dialog;
    }
}
