package com.monsterhalo;

import com.monsterhalo.pub.R;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** 快捷设置磁贴：点击开关当前路线的光环。 */
public class HaloTileService extends TileService {
    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTile();
    }

    @Override
    public void onTileAdded() {
        super.onTileAdded();
        updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        String mode = ModeStore.getMode(this);
        if (ModeStore.BINDER.equals(mode)) {
            SharedPreferences sp = getSharedPreferences(BinderService.PREFS, MODE_PRIVATE);
            boolean active = sp.getBoolean(BinderService.K_ACTIVE, false)
                    || BinderService.isRunning();
            if (active) {
                sp.edit().putBoolean(BinderService.K_ACTIVE, false)
                        .putLong(BinderService.K_AUTO_OFF_AT, 0).apply();
                BinderService.requestStop(this);
            } else if (canStartBinder(sp)) {
                sp.edit().putBoolean(BinderService.K_ACTIVE, true).apply();
                BinderService.requestApply(this);
            } else {
                openApp(ModeStore.BINDER);
            }
        } else if (ModeStore.ROOT.equals(mode)) {
            SharedPreferences sp = getSharedPreferences("halo", MODE_PRIVATE);
            boolean active = RootHook.executorLooksRunning(this) && sp.getInt("mode", 11) != 11;
            if (active) {
                sp.edit().putInt("mode", 11).putLong("auto_off_at", 0).commit();
                if (RootOps.acquire(true)) RootOps.launchStop(getApplicationContext());
            } else if (RootHook.hasInstalledExecutor(this) && sp.getInt("mode", 11) == 11) {
                int last = sp.getInt("last_mode", 0);
                if (last < 0 || last == 11) last = 0;
                sp.edit().putInt("mode", last).putLong("auto_off_at", 0).commit();
                if (RootOps.acquire(false)) RootOps.launchStart(getApplicationContext());
            } else {
                openApp(ModeStore.ROOT);
            }
        } else {
            openApp(null);
        }
        updateTile();
    }

    private boolean canStartBinder(SharedPreferences sp) {
        int style = BinderService.loadStyle(sp);
        if (BinderPresets.isKplStyle(style)) return false;
        if (BinderPresets.isMultiStyle(style)) {
            return !BinderCustom.parseSpec(sp.getString("multi_stage_spec", "")).isEmpty();
        }
        return true;
    }

    private void openApp(String mode) {
        Class<?> target = ModeStore.BINDER.equals(mode) ? BinderActivity.class
                : (ModeStore.ROOT.equals(mode) ? MainActivity.class : LauncherActivity.class);
        Intent i = new Intent(this, target);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        try {
            startActivityAndCollapse(i);
        } catch (Throwable t) {
            try { startActivity(i); } catch (Throwable ignored) {
            }
        }
    }

    private void updateTile() {
        Tile tile = getQsTile();
        if (tile == null) return;
        boolean active = false;
        String mode = ModeStore.getMode(this);
        if (ModeStore.BINDER.equals(mode)) {
            SharedPreferences sp = getSharedPreferences(BinderService.PREFS, MODE_PRIVATE);
            active = sp.getBoolean(BinderService.K_ACTIVE, false) || BinderService.isRunning();
        } else if (ModeStore.ROOT.equals(mode)) {
            SharedPreferences sp = getSharedPreferences("halo", MODE_PRIVATE);
            active = RootHook.executorLooksRunning(this) && sp.getInt("mode", 11) != 11;
        }
        tile.setState(active ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setIcon(Icon.createWithResource(this, R.drawable.ic_qs_halo));
        tile.setLabel(Lang.tr("光环"));
        if (Build.VERSION.SDK_INT >= 29) {
            tile.setSubtitle(Lang.tr(active ? "已开启" : "已关闭"));
        }
        tile.updateTile();
    }
}
