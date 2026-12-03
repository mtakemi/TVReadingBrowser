package com.simplewebbrowser.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** リモコンの十字キーで動かす仮想マウスカーソル。先端 (cx, cy) がクリック位置。 */
public class CursorView extends View {
    private float cx = -1, cy = -1;
    private final float d;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path();
    private long pulseUntil;

    public CursorView(Context context) {
        super(context);
        d = getResources().getDisplayMetrics().density;
        fill.setColor(0xFFFFFFFF);
        fill.setStyle(Paint.Style.FILL);
        stroke.setColor(0xFF000000);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(1.5f * d);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        ring.setColor(0xCCFFB300);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(3f * d);
        setFocusable(false);
        setClickable(false);
        setWillNotDraw(false);
    }

    public float getCx() { return cx; }
    public float getCy() { return cy; }

    public void center() {
        cx = getWidth() / 2f;
        cy = getHeight() / 2f;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (cx < 0 || cy < 0) {
            cx = w / 2f;
            cy = h / 2f;
        } else {
            cx = clamp(cx, 0, w - 1);
            cy = clamp(cy, 0, h - 1);
        }
    }

    /** @return 画面端で止まらず全量移動できたら true */
    public boolean moveBy(float dx, float dy) {
        float nx = clamp(cx + dx, 0, getWidth() - 1);
        float ny = clamp(cy + dy, 0, getHeight() - 1);
        boolean full = nx == cx + dx && ny == cy + dy;
        cx = nx;
        cy = ny;
        invalidate();
        return full;
    }

    /** クリック時に一瞬リングを表示する */
    public void pulse() {
        pulseUntil = System.currentTimeMillis() + 250;
        invalidate();
        postDelayed(this::invalidate, 260);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (cx < 0) return;
        if (System.currentTimeMillis() < pulseUntil) {
            canvas.drawCircle(cx, cy, 14 * d, ring);
        }
        float s = 1.4f * d;
        arrow.reset();
        arrow.moveTo(cx, cy);
        arrow.lineTo(cx, cy + 20 * s);
        arrow.lineTo(cx + 5 * s, cy + 15.5f * s);
        arrow.lineTo(cx + 8.5f * s, cy + 23 * s);
        arrow.lineTo(cx + 11.5f * s, cy + 21.5f * s);
        arrow.lineTo(cx + 8 * s, cy + 14.5f * s);
        arrow.lineTo(cx + 14.5f * s, cy + 14.5f * s);
        arrow.close();
        canvas.drawPath(arrow, fill);
        canvas.drawPath(arrow, stroke);
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
