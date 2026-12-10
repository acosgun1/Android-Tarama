package com.sade.tarama;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;

import com.sade.tarama.core.Exporter;
import com.sade.tarama.core.Feature;
import com.sade.tarama.core.Session;

/** Düzeltilmiş resim üzerinde ölçek referansı, delik, çizgi ve nokta işaretleme. */
public class MeasureView extends ZoomImageView {

    public interface Listener {
        void onFeatureCompleted(Feature f);
        void onChanged();
    }

    private Session session;
    private Listener listener;
    private int tool = -1;
    private Feature pending;
    private Feature distFirst; // Mesafe aracında seçilen ilk delik

    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dash = new Paint(Paint.ANTI_ALIAS_FLAG);

    static final int C_SCALE = Color.rgb(255, 152, 0);
    static final int C_HOLE = Color.rgb(0, 229, 255);
    static final int C_LINE = Color.rgb(68, 138, 255);
    static final int C_POINT = Color.rgb(255, 64, 129);
    static final int C_DIST = Color.rgb(118, 255, 3);

    public MeasureView(Context c) {
        super(c);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(2f * dp);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(1.5f * dp);
        text.setTextSize(13 * dp);
        text.setColor(Color.WHITE);
        textBg.setColor(Color.argb(170, 0, 0, 0));
        dash.setStyle(Paint.Style.STROKE);
        dash.setStrokeWidth(2f * dp);
        dash.setColor(C_DIST);
        dash.setPathEffect(new DashPathEffect(new float[]{8 * dp, 5 * dp}, 0));
    }

    public void setSession(Session s) { session = s; pending = null; distFirst = null; invalidate(); }
    public Feature getDistFirst() { return distFirst; }
    public void setListener(Listener l) { listener = l; }
    public int getTool() { return tool; }
    public Feature getPending() { return pending; }

    public void setTool(int t) {
        if (pending != null) {
            session.features.remove(pending);
            pending = null;
        }
        distFirst = null;
        tool = t;
        changed();
    }

    /** Son eklenen noktayı (tamamlanmamış öğe varsa) ya da son öğeyi siler. */
    public void undo() {
        if (session == null) return;
        if (distFirst != null) {
            distFirst = null;
        } else if (pending != null) {
            pending.n--;
            if (pending.n <= 0) {
                session.features.remove(pending);
                pending = null;
            }
        } else if (!session.features.isEmpty()) {
            session.remove(session.features.get(session.features.size() - 1));
        }
        changed();
    }

    private void changed() {
        invalidate();
        if (listener != null) listener.onChanged();
    }

    // ---- tutamaçlar: tüm öğelerin tüm noktaları ----
    @Override
    protected int handleCount() {
        if (session == null) return 0;
        int c = 0;
        for (Feature f : session.features) c += f.n;
        return c;
    }

    /** {öğe indeksi, nokta indeksi} */
    private int[] locate(int h) {
        for (int i = 0; i < session.features.size(); i++) {
            Feature f = session.features.get(i);
            if (h < f.n) return new int[]{i, h};
            h -= f.n;
        }
        return null;
    }

    @Override
    protected float handleX(int h) {
        int[] l = locate(h);
        return l == null ? 0 : session.features.get(l[0]).pts[2 * l[1]];
    }

    @Override
    protected float handleY(int h) {
        int[] l = locate(h);
        return l == null ? 0 : session.features.get(l[0]).pts[2 * l[1] + 1];
    }

    @Override
    protected void moveHandle(int h, float x, float y) {
        int[] l = locate(h);
        if (l == null) return;
        Feature f = session.features.get(l[0]);
        f.pts[2 * l[1]] = x;
        f.pts[2 * l[1] + 1] = y;
    }

    @Override
    protected void onHandleReleased(int i) {
        if (listener != null) listener.onChanged();
    }

    @Override
    protected void onTapImage(float x, float y) {
        if (session == null || tool < 0) return;
        if (tool == Feature.DIST) {
            tapDist(x, y);
            return;
        }
        if (pending == null) {
            pending = new Feature(tool);
            session.features.add(pending);
        }
        pending.add(x, y);
        if (pending.complete()) {
            Feature f = pending;
            pending = null;
            if (listener != null) listener.onFeatureCompleted(f);
        }
        changed();
    }

    /** Dokunulan yere en yakın deliği seçer; iki delik seçilince mesafe eklenir. */
    private void tapDist(float x, float y) {
        Feature best = null;
        double bestD = Double.MAX_VALUE;
        double minR = 40 * dp / currentScale();
        for (Feature f : session.features) {
            double[] c = f.circle();
            if (c == null) continue;
            double d = Math.hypot(c[0] - x, c[1] - y);
            if (d <= Math.max(c[2] * 1.3, minR) && d < bestD) { bestD = d; best = f; }
        }
        if (best == null) return;
        if (distFirst == null) {
            distFirst = best;
        } else if (best == distFirst) {
            distFirst = null;
        } else {
            if (!session.hasDist(distFirst, best)) {
                Feature d = Feature.dist(distFirst, best);
                session.features.add(d);
                if (listener != null) listener.onFeatureCompleted(d);
            }
            distFirst = null;
        }
        changed();
    }

    private void drawLabel(Canvas c, String lab, float lx, float ly) {
        if (lab.isEmpty()) return;
        float tw = text.measureText(lab);
        float pad = 3 * dp;
        float tx = lx - tw / 2, ty = ly - 6 * dp;
        c.drawRect(tx - pad, ty + text.ascent() - pad, tx + tw + pad, ty + text.descent() + pad, textBg);
        c.drawText(lab, tx, ty, text);
    }

    // ---- çizim ----
    @Override
    protected void drawOverlay(Canvas c, Matrix m) {
        if (session == null) return;
        float r = 12 * dp;
        if (session.part != null) {
            float[] q = {(float) session.part[0], (float) session.part[1], (float) session.part[2], (float) session.part[3]};
            m.mapPoints(q);
            dash.setColor(Color.WHITE);
            c.drawRect(q[0], q[1], q[2], q[3], dash);
            dash.setColor(C_DIST);
            drawLabel(c, Exporter.partLabel(session), (q[0] + q[2]) / 2, q[1] - 4 * dp);
        }
        for (Feature f : session.features) {
            if (f.type == Feature.DIST) {
                double[] ca = f.a.circle(), cb = f.b.circle();
                if (ca == null || cb == null) continue;
                float[] q = {(float) ca[0], (float) ca[1], (float) cb[0], (float) cb[1]};
                m.mapPoints(q);
                c.drawLine(q[0], q[1], q[2], q[3], dash);
                drawLabel(c, Exporter.label(f, session), (q[0] + q[2]) / 2, (q[1] + q[3]) / 2);
                continue;
            }
            int col;
            switch (f.type) {
                case Feature.SCALE: col = C_SCALE; break;
                case Feature.HOLE: col = C_HOLE; break;
                case Feature.LINE: col = C_LINE; break;
                default: col = C_POINT; break;
            }
            stroke.setColor(col);
            ring.setColor(col);
            float[] p = new float[2 * f.n];
            System.arraycopy(f.pts, 0, p, 0, 2 * f.n);
            m.mapPoints(p);

            float lx = p[0], ly = p[1];
            if (f.complete()) {
                if (f.type == Feature.SCALE || f.type == Feature.LINE) {
                    c.drawLine(p[0], p[1], p[2], p[3], stroke);
                    lx = (p[0] + p[2]) / 2;
                    ly = (p[1] + p[3]) / 2;
                } else if (f.type == Feature.HOLE) {
                    double[] cc = f.circle();
                    if (cc != null) {
                        float[] q = {(float) cc[0], (float) cc[1]};
                        m.mapPoints(q);
                        float rr = m.mapRadius((float) cc[2]);
                        c.drawCircle(q[0], q[1], rr, stroke);
                        float k = 6 * dp;
                        c.drawLine(q[0] - k, q[1], q[0] + k, q[1], stroke);
                        c.drawLine(q[0], q[1] - k, q[0], q[1] + k, stroke);
                        lx = q[0];
                        ly = q[1] - rr - 8 * dp;
                    }
                }
            }
            for (int i = 0; i < f.n; i++) c.drawCircle(p[2 * i], p[2 * i + 1], r, ring);

            drawLabel(c, Exporter.label(f, session), lx, ly);
        }
        if (distFirst != null) {
            double[] cc = distFirst.circle();
            if (cc != null) {
                float[] q = {(float) cc[0], (float) cc[1]};
                m.mapPoints(q);
                float rr = m.mapRadius((float) cc[2]) + 6 * dp;
                dash.setPathEffect(null);
                dash.setStrokeWidth(3f * dp);
                c.drawCircle(q[0], q[1], rr, dash);
                dash.setStrokeWidth(2f * dp);
                dash.setPathEffect(new DashPathEffect(new float[]{8 * dp, 5 * dp}, 0));
            }
        }
    }
}
