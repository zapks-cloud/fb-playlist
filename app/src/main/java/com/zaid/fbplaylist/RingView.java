package com.zaid.fbplaylist;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** The countdown ring from his next-up card: a track and an accent arc that empties as the seconds run out. */
public class RingView extends View {
    private float frac = 1f;
    private int color = 0xFF2E9BFF, track = 0x33FFFFFF;

    public RingView(Context c) { super(c); }
    public RingView(Context c, AttributeSet a) { super(c, a); }

    public void setFraction(float f) { frac = Math.max(0f, Math.min(1f, f)); invalidate(); }
    public void setColors(int c, int t) { color = c; track = t; invalidate(); }

    @Override protected void onDraw(Canvas cv) {
        float w = Math.min(getWidth(), getHeight());
        float sw = Math.max(4f, w * 0.085f);
        float r = w / 2f - sw / 2f - 2f;
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(sw);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(track);
        cv.drawCircle(cx, cy, r, p);
        if (frac > 0f) {
            p.setColor(color);
            cv.drawArc(new RectF(cx - r, cy - r, cx + r, cy + r), -90f, 360f * frac, false, p);
        }
    }
}
