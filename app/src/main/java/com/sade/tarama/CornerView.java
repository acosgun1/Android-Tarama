package com.sade.tarama;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;

import com.sade.tarama.core.Align;
import com.sade.tarama.core.Geo;

/** Kağıdın dört köşesinin işaretlendiği görünüm. */
public class CornerView extends ZoomImageView {
    private final float[] pts = new float[8];
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fitPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean showFit;

    public CornerView(Context c) {
        super(c);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(1.5f * dp);
        line.setColor(Color.rgb(0, 230, 118));
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(2.5f * dp);
        ring.setColor(Color.rgb(255, 152, 0));
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(Color.argb(50, 0, 230, 118));
        fitPaint.setStyle(Paint.Style.STROKE);
        fitPaint.setStrokeWidth(2f * dp);
        fitPaint.setColor(Color.WHITE);
        fitPaint.setPathEffect(new DashPathEffect(new float[]{8 * dp, 5 * dp}, 0));
    }

    /** Resmi ve (varsa) önceki köşeleri ayarlar. */
    public void setImage(Bitmap b, float[] corners) {
        setImage(b, corners, 0.2f);
    }

    /** @param inset köşe yoksa başlangıç dörtgeninin kenarlardan uzaklığı (oran) */
    public void setImage(Bitmap b, float[] corners, float inset) {
        setBitmap(b);
        if (corners != null && corners.length == 8) {
            System.arraycopy(corners, 0, pts, 0, 8);
        } else {
            float w = b.getWidth(), h = b.getHeight(), ix = w * inset, iy = h * inset;
            float[] d = {ix, iy, w - ix, iy, w - ix, h - iy, ix, h - iy};
            System.arraycopy(d, 0, pts, 0, 8);
        }
    }

    public float[] getCorners() { return pts.clone(); }

    /** Açıkken, köşelere uydurulan dikdörtgen kesikli beyaz çizgiyle gösterilir. */
    public void setShowFit(boolean on) { showFit = on; invalidate(); }

    public void setCorners(float[] c) {
        System.arraycopy(c, 0, pts, 0, 8);
        invalidate();
    }

    @Override protected int handleCount() { return 4; }
    @Override protected float handleX(int i) { return pts[2 * i]; }
    @Override protected float handleY(int i) { return pts[2 * i + 1]; }

    @Override
    protected void moveHandle(int i, float x, float y) {
        if (bmp != null) {
            x = Math.max(0, Math.min(bmp.getWidth(), x));
            y = Math.max(0, Math.min(bmp.getHeight(), y));
        }
        pts[2 * i] = x;
        pts[2 * i + 1] = y;
    }

    @Override
    protected void drawOverlay(Canvas c, Matrix m) {
        float[] s = Geo.sortCorners(pts);
        m.mapPoints(s);
        Path p = new Path();
        p.moveTo(s[0], s[1]);
        p.lineTo(s[2], s[3]);
        p.lineTo(s[4], s[5]);
        p.lineTo(s[6], s[7]);
        p.close();
        c.drawPath(p, fill);
        c.drawPath(p, line);
        if (showFit) {
            float[] f = Align.fitOnly(pts);
            m.mapPoints(f);
            Path fp = new Path();
            fp.moveTo(f[0], f[1]);
            fp.lineTo(f[2], f[3]);
            fp.lineTo(f[4], f[5]);
            fp.lineTo(f[6], f[7]);
            fp.close();
            c.drawPath(fp, fitPaint);
        }
        float r = 16 * dp;
        for (int i = 0; i < 4; i++) c.drawCircle(s[2 * i], s[2 * i + 1], r, ring);
    }
}
