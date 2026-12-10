package com.sade.tarama.core;

import java.util.Arrays;

/** Saf geometri yardımcıları (Android bağımlılığı yok). */
public final class Geo {
    private Geo() {}

    public static double dist(double x1, double y1, double x2, double y2) {
        return Math.hypot(x2 - x1, y2 - y1);
    }

    /**
     * 4 köşeyi (x0,y0,...,x3,y3) saat yönünde sıralar ve sol-üst köşeden başlatır:
     * sonuç sırası: sol-üst, sağ-üst, sağ-alt, sol-alt (görüntü koordinatı, y aşağı).
     */
    public static float[] sortCorners(float[] p) {
        final double cx = (p[0] + p[2] + p[4] + p[6]) / 4.0;
        final double cy = (p[1] + p[3] + p[5] + p[7]) / 4.0;
        Integer[] idx = {0, 1, 2, 3};
        final double[] ang = new double[4];
        for (int i = 0; i < 4; i++) ang[i] = Math.atan2(p[2 * i + 1] - cy, p[2 * i] - cx);
        Arrays.sort(idx, (a, b) -> Double.compare(ang[a], ang[b]));
        // y aşağı olduğundan artan açı = ekranda saat yönü
        int start = 0;
        double best = Double.MAX_VALUE;
        for (int k = 0; k < 4; k++) {
            int i = idx[k];
            double s = p[2 * i] + p[2 * i + 1];
            if (s < best) { best = s; start = k; }
        }
        float[] out = new float[8];
        for (int k = 0; k < 4; k++) {
            int i = idx[(start + k) % 4];
            out[2 * k] = p[2 * i];
            out[2 * k + 1] = p[2 * i + 1];
        }
        return out;
    }

    /** Üç noktadan geçen çember: {cx, cy, r}; noktalar doğrusal ise null. */
    public static double[] circle3(double x1, double y1, double x2, double y2, double x3, double y3) {
        double d = 2 * (x1 * (y2 - y3) + x2 * (y3 - y1) + x3 * (y1 - y2));
        if (Math.abs(d) < 1e-9) return null;
        double s1 = x1 * x1 + y1 * y1, s2 = x2 * x2 + y2 * y2, s3 = x3 * x3 + y3 * y3;
        double ux = (s1 * (y2 - y3) + s2 * (y3 - y1) + s3 * (y1 - y2)) / d;
        double uy = (s1 * (x3 - x2) + s2 * (x1 - x3) + s3 * (x2 - x1)) / d;
        return new double[]{ux, uy, dist(ux, uy, x1, y1)};
    }

    /** Perspektif düzeltme planı. */
    public static final class Plan {
        public final double mmW, mmH, ppmm;
        public final int outW, outH;
        Plan(double mmW, double mmH, double ppmm) {
            this.mmW = mmW; this.mmH = mmH; this.ppmm = ppmm;
            this.outW = (int) Math.ceil(mmW * ppmm);
            this.outH = (int) Math.ceil(mmH * ppmm);
        }
    }

    /**
     * Sıralı köşeler ve kağıt ölçüsünden (sıra fark etmez) çıktı boyutunu hesaplar.
     * Kağıdın yönü (yatay/dikey) fotoğraftaki dörtgenden otomatik bulunur.
     * Çözünürlük, fotoğrafın kendi detayına yakın seçilir (4..16 px/mm, uzun kenar en fazla 4096 px).
     */
    public static Plan plan(float[] s, double paperA, double paperB) {
        double top = dist(s[0], s[1], s[2], s[3]);
        double bottom = dist(s[6], s[7], s[4], s[5]);
        double left = dist(s[0], s[1], s[6], s[7]);
        double right = dist(s[2], s[3], s[4], s[5]);
        double w = (top + bottom) / 2, h = (left + right) / 2;
        double lng = Math.max(paperA, paperB), shr = Math.min(paperA, paperB);
        double mmW = w >= h ? lng : shr;
        double mmH = w >= h ? shr : lng;
        double src = (w / mmW + h / mmH) / 2;
        double p = Math.round(src);
        p = Math.max(4, Math.min(16, p));
        double cap = Math.floor(4096.0 / lng);
        if (cap < 1) cap = 4096.0 / lng;
        p = Math.min(p, cap);
        return new Plan(mmW, mmH, p);
    }
}
