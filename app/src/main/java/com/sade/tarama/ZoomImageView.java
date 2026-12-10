package com.sade.tarama;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * Yakınlaştırılabilir resim görünümü.
 * - İki parmak: yakınlaştır / kaydır
 * - Tek parmak boşlukta: kaydır, kısa dokunuş: onTapImage
 * - Tek parmak bir tutamacın yakınında: tutamacı göreli olarak sürükler (parmak noktayı kapatmaz)
 *   ve köşede büyüteç gösterir.
 */
public abstract class ZoomImageView extends View {
    protected Bitmap bmp;
    protected final Matrix view = new Matrix();
    protected final float dp;

    private final ScaleGestureDetector scaleDetector;
    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint loupeBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cross = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float slop;
    private float fitScale = 1f;
    private boolean fitted;

    private int dragHandle = -1;
    private float lastX, lastY, downX, downY;
    private boolean moved, multi;

    public ZoomImageView(Context c) {
        super(c);
        dp = getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        loupeBorder.setStyle(Paint.Style.STROKE);
        loupeBorder.setStrokeWidth(3 * dp);
        loupeBorder.setColor(Color.WHITE);
        cross.setStyle(Paint.Style.STROKE);
        cross.setStrokeWidth(1f * dp);
        cross.setColor(Color.RED);
        scaleDetector = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                float f = d.getScaleFactor();
                float s = currentScale();
                float target = s * f;
                float min = fitScale * 0.5f, max = 40f;
                if (target < min) f = min / s;
                if (target > max) f = max / s;
                view.postScale(f, f, d.getFocusX(), d.getFocusY());
                invalidate();
                return true;
            }
        });
        setBackgroundColor(Color.rgb(30, 30, 30));
    }

    public void setBitmap(Bitmap b) {
        bmp = b;
        fitted = false;
        invalidate();
    }

    public Bitmap getBitmap() { return bmp; }

    // ---- alt sınıfların tanımladığı tutamaçlar ----
    protected abstract int handleCount();
    protected abstract float handleX(int i);
    protected abstract float handleY(int i);
    protected abstract void moveHandle(int i, float x, float y);
    /** @param m resim koordinatından ekran koordinatına dönüşüm */
    protected abstract void drawOverlay(Canvas c, Matrix m);
    protected void onTapImage(float x, float y) {}
    protected void onHandleReleased(int i) {}

    protected float currentScale() {
        float[] v = new float[9];
        view.getValues(v);
        return v[Matrix.MSCALE_X];
    }

    public void fit() {
        if (bmp == null || getWidth() == 0 || getHeight() == 0) return;
        float s = Math.min(getWidth() / (float) bmp.getWidth(), getHeight() / (float) bmp.getHeight()) * 0.92f;
        fitScale = s;
        view.reset();
        view.postScale(s, s);
        view.postTranslate((getWidth() - bmp.getWidth() * s) / 2f, (getHeight() - bmp.getHeight() * s) / 2f);
        fitted = true;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        fit();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (bmp == null) return;
        if (!fitted) fit();
        c.save();
        c.concat(view);
        c.drawBitmap(bmp, 0, 0, bmpPaint);
        c.restore();
        drawOverlay(c, view);
        if (dragHandle >= 0 && dragHandle < handleCount()) drawLoupe(c);
    }

    private void drawLoupe(Canvas c) {
        float r = 75 * dp, m = 12 * dp;
        float[] p = {handleX(dragHandle), handleY(dragHandle)};
        view.mapPoints(p);
        float cx = m + r, cy = m + r;
        if (lastX < 2 * r + 4 * m && lastY < 2 * r + 4 * m) cx = getWidth() - m - r;
        float k = 4f;
        float s = currentScale();
        if (s * k > 30f) k = Math.max(1.5f, 30f / s);
        Matrix lm = new Matrix(view);
        lm.postTranslate(-p[0], -p[1]);
        lm.postScale(k, k);
        lm.postTranslate(cx, cy);

        c.save();
        Path clip = new Path();
        clip.addCircle(cx, cy, r, Path.Direction.CW);
        c.clipPath(clip);
        c.drawColor(Color.DKGRAY);
        c.save();
        c.concat(lm);
        c.drawBitmap(bmp, 0, 0, bmpPaint);
        c.restore();
        drawOverlay(c, lm);
        float g = 6 * dp;
        c.drawLine(cx - r, cy, cx - g, cy, cross);
        c.drawLine(cx + g, cy, cx + r, cy, cross);
        c.drawLine(cx, cy - r, cx, cy - g, cross);
        c.drawLine(cx, cy + g, cx, cy + r, cross);
        c.restore();
        c.drawCircle(cx, cy, r, loupeBorder);
    }

    private int hitHandle(float sx, float sy) {
        int best = -1;
        double bestD = 40 * dp;
        float[] p = new float[2];
        for (int i = 0; i < handleCount(); i++) {
            p[0] = handleX(i);
            p[1] = handleY(i);
            view.mapPoints(p);
            double d = Math.hypot(p[0] - sx, p[1] - sy);
            if (d < bestD) { bestD = d; best = i; }
        }
        return best;
    }

    private static float focus(MotionEvent e, boolean x, int skip) {
        float sum = 0;
        int n = 0;
        for (int i = 0; i < e.getPointerCount(); i++) {
            if (i == skip) continue;
            sum += x ? e.getX(i) : e.getY(i);
            n++;
        }
        return n == 0 ? 0 : sum / n;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (bmp == null) return false;
        scaleDetector.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = e.getX();
                downY = lastY = e.getY();
                moved = false;
                multi = false;
                dragHandle = hitHandle(e.getX(), e.getY());
                invalidate();
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                multi = true;
                dragHandle = -1;
                lastX = focus(e, true, -1);
                lastY = focus(e, false, -1);
                invalidate();
                break;
            case MotionEvent.ACTION_MOVE: {
                float fx = focus(e, true, -1), fy = focus(e, false, -1);
                float dx = fx - lastX, dy = fy - lastY;
                if (!moved && Math.hypot(e.getX() - downX, e.getY() - downY) > slop) {
                    moved = true;
                    dx = 0; // eşik mesafesini atla: küçük titremeler noktayı oynatmasın
                    dy = 0;
                }
                if (e.getPointerCount() > 1) {
                    view.postTranslate(dx, dy);
                } else if (dragHandle >= 0) {
                    if (moved) {
                        float s = currentScale();
                        moveHandle(dragHandle, handleX(dragHandle) + dx / s, handleY(dragHandle) + dy / s);
                    }
                } else if (!multi && moved) {
                    view.postTranslate(dx, dy);
                }
                lastX = fx;
                lastY = fy;
                invalidate();
                break;
            }
            case MotionEvent.ACTION_POINTER_UP:
                lastX = focus(e, true, e.getActionIndex());
                lastY = focus(e, false, e.getActionIndex());
                break;
            case MotionEvent.ACTION_UP:
                if (dragHandle >= 0 && moved) {
                    int h = dragHandle;
                    dragHandle = -1;
                    onHandleReleased(h);
                } else if (!moved && !multi) {
                    dragHandle = -1; // tutamaca dokunup bırakmak da yeni nokta sayılır
                    Matrix inv = new Matrix();
                    if (view.invert(inv)) {
                        float[] p = {e.getX(), e.getY()};
                        inv.mapPoints(p);
                        onTapImage(p[0], p[1]);
                    }
                }
                dragHandle = -1;
                invalidate();
                break;
            case MotionEvent.ACTION_CANCEL:
                dragHandle = -1;
                invalidate();
                break;
        }
        return true;
    }
}
