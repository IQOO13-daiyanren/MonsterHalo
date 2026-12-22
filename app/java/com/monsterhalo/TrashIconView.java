package com.monsterhalo;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** 删除投放区中央的小垃圾桶图标（按 24 格描边，缩放不糊）。 */
public class TrashIconView extends View {

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    public TrashIconView(Context c) {
        super(c);
        p.setColor(0xFFFFFFFF);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) return;
        float s = Math.min(w, h) / 24f;
        float ox = (w - 24f * s) / 2f;
        float oy = (h - 24f * s) / 2f;
        p.setStrokeWidth(1.8f * s);

        // 桶盖
        c.drawLine(ox + 5f * s, oy + 7f * s, ox + 19f * s, oy + 7f * s, p);
        // 提手
        path.reset();
        path.moveTo(ox + 9f * s, oy + 7f * s);
        path.lineTo(ox + 10f * s, oy + 4f * s);
        path.lineTo(ox + 14f * s, oy + 4f * s);
        path.lineTo(ox + 15f * s, oy + 7f * s);
        c.drawPath(path, p);
        // 桶身
        path.reset();
        path.moveTo(ox + 7f * s, oy + 7f * s);
        path.lineTo(ox + 8f * s, oy + 19f * s);
        path.quadTo(ox + 8f * s, oy + 21f * s, ox + 10f * s, oy + 21f * s);
        path.lineTo(ox + 14f * s, oy + 21f * s);
        path.quadTo(ox + 16f * s, oy + 21f * s, ox + 16f * s, oy + 19f * s);
        path.lineTo(ox + 17f * s, oy + 7f * s);
        c.drawPath(path, p);
        // 桶身竖纹
        c.drawLine(ox + 10.5f * s, oy + 10f * s, ox + 10.5f * s, oy + 18f * s, p);
        c.drawLine(ox + 13.5f * s, oy + 10f * s, ox + 13.5f * s, oy + 18f * s, p);
    }
}
