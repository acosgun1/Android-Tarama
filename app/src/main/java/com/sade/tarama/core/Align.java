package com.sade.tarama.core;

/**
 * 2. aşama: objenin etrafına işaretlenen 4 noktaya en uygun dikdörtgeni bulur;
 * resmi bu dikdörtgen ekrana paralel olacak şekilde döndürüp kenar payıyla kırpmak için gereken dönüşümü verir.
 * Dönüşüm yalnızca döndürme + kaydırmadır (ölçek ve şekil değişmez), yani ölçüler korunur.
 *
 * Android karşılığı: matrix.setRotate(angleDeg); matrix.postTranslate(tx, ty);
 */
public final class Align {
    public final double angleDeg;   // Matrix.setRotate açısı
    public final double tx, ty;     // döndürmeden sonraki kaydırma
    public final int outW, outH;    // çıktı resmi boyutu
    public final double partX0, partY0, partX1, partY1; // çıktı resminde dikdörtgen (px)
    public final double maxDevPx;   // işaretlenen noktaların dikdörtgenden en büyük sapması
    public final float[] fitted;    // uydurulan dikdörtgenin köşeleri, kaynak resim koordinatında

    private final double cs, sn;

    private Align(double theta, double[] box, double margin, float[] rawRotated) {
        // theta: objenin kaynak resimdeki eğimi; resmi -theta kadar döndürürüz
        this.angleDeg = Math.toDegrees(-theta);
        this.cs = Math.cos(-theta);
        this.sn = Math.sin(-theta);
        double xl = box[0], yt = box[1], xr = box[2], yb = box[3];
        this.tx = -(xl - margin);
        this.ty = -(yt - margin);
        this.outW = (int) Math.ceil(xr - xl + 2 * margin);
        this.outH = (int) Math.ceil(yb - yt + 2 * margin);
        this.partX0 = margin;
        this.partY0 = margin;
        this.partX1 = margin + (xr - xl);
        this.partY1 = margin + (yb - yt);
        double dev = 0;
        for (int k = 0; k < 4; k++) {
            double x = rawRotated[2 * k], y = rawRotated[2 * k + 1];
            // köşeye en yakın dikdörtgen köşesine uzaklık
            double cx = Math.abs(x - xl) < Math.abs(x - xr) ? xl : xr;
            double cy = Math.abs(y - yt) < Math.abs(y - yb) ? yt : yb;
            dev = Math.max(dev, Math.hypot(x - cx, y - cy));
        }
        this.maxDevPx = dev;
        // uydurulan dikdörtgeni kaynak koordinatına geri döndür
        double[][] rc = {{xl, yt}, {xr, yt}, {xr, yb}, {xl, yb}};
        fitted = new float[8];
        for (int k = 0; k < 4; k++) {
            // ters döndürme: +theta
            double x = rc[k][0], y = rc[k][1];
            fitted[2 * k] = (float) (x * cs + y * sn);
            fitted[2 * k + 1] = (float) (-x * sn + y * cs);
        }
    }

    /** Kaynak resim noktasını çıktı resmine taşır (Android Matrix ile aynı sonuç). */
    public double[] map(double x, double y) {
        return new double[]{x * cs - y * sn + tx, x * sn + y * cs + ty};
    }

    /** Sadece uydurulan dikdörtgen (önizleme için), kaynak koordinatında. */
    public static float[] fitOnly(float[] corners) {
        return compute(corners, 0).fitted;
    }

    /**
     * @param corners objenin etrafındaki 4 nokta (herhangi sırada), kaynak px
     * @param marginPx dikdörtgenin çevresinde bırakılacak pay (px)
     */
    public static Align compute(float[] corners, double marginPx) {
        float[] s = Geo.sortCorners(corners);
        // kenar yönlerinin 90° periyotlu ortalaması (uzun kenarlar daha çok ağırlık taşır)
        double sx = 0, sc = 0;
        for (int k = 0; k < 4; k++) {
            double dx = s[2 * ((k + 1) % 4)] - s[2 * k], dy = s[2 * ((k + 1) % 4) + 1] - s[2 * k + 1];
            double len = Math.hypot(dx, dy), phi = Math.atan2(dy, dx);
            sx += len * Math.sin(4 * phi);
            sc += len * Math.cos(4 * phi);
        }
        double theta = Math.atan2(sx, sc) / 4; // -45°..45°
        double c = Math.cos(-theta), sn = Math.sin(-theta);
        float[] r = new float[8];
        for (int k = 0; k < 4; k++) {
            double x = corners[2 * k], y = corners[2 * k + 1];
            r[2 * k] = (float) (x * c - y * sn);
            r[2 * k + 1] = (float) (x * sn + y * c);
        }
        float[] rs = Geo.sortCorners(r);
        double xl = (rs[0] + rs[6]) / 2, xr = (rs[2] + rs[4]) / 2;
        double yt = (rs[1] + rs[3]) / 2, yb = (rs[5] + rs[7]) / 2;
        if (xr < xl) { double t = xl; xl = xr; xr = t; }
        if (yb < yt) { double t = yt; yt = yb; yb = t; }
        return new Align(theta, new double[]{xl, yt, xr, yb}, marginPx, rs);
    }
}
