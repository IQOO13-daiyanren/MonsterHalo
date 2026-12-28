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
                .setMessage(Lang.tr("Root 完整模式：\n4 套引擎、逐灯时序、多段编排、充电灯效、自定义 Plus/Ultra、官方场景接管。\n\n免 root（Binder）：\n52 个内置光效、四灯颜色、亮度/速度/循环、1–8 段自制模板，无需 root。"))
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
        Ui.applyDialogBlur(dialog);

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
