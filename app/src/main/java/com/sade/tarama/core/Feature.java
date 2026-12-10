package com.sade.tarama.core;

/** Düzeltilmiş görüntü üzerinde işaretlenmiş bir öğe. Koordinatlar piksel cinsindendir. */
public final class Feature {
    public static final int SCALE = 0; // ölçek referansı: 2 nokta + gerçek mm
    public static final int HOLE = 1;  // delik: kenarda 3 nokta
    public static final int LINE = 2;  // çizgi: 2 nokta
    public static final int POINT = 3; // tek nokta

    public final int type;
    public final float[] pts;
    public int n;
    public double refMm; // yalnızca SCALE

    public Feature(int type) {
        this.type = type;
        this.pts = new float[2 * needed(type)];
    }

    public static int needed(int type) {
        switch (type) {
            case HOLE: return 3;
            case POINT: return 1;
            default: return 2;
        }
    }

    public boolean complete() { return n == needed(type); }

    public void add(float x, float y) {
        if (complete()) return;
        pts[2 * n] = x;
        pts[2 * n + 1] = y;
        n++;
    }

    public double lengthPx() {
        return Geo.dist(pts[0], pts[1], pts[2], pts[3]);
    }

    /** Delik için {cx, cy, r} (piksel) ya da null. */
    public double[] circle() {
        if (type != HOLE || !complete()) return null;
        return Geo.circle3(pts[0], pts[1], pts[2], pts[3], pts[4], pts[5]);
    }
}
