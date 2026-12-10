package com.sade.tarama.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Koyu zemin üzerindeki açık renkli kağıdın 4 köşesini bulur.
 * Adımlar: parlaklık → Otsu eşiği → en büyük açık bölge → sınır pikselleri → dışbükey zarf →
 * en büyük alanlı dörtgen → her kenara doğru uydurma → kenar kesişimleri (piksel altı hassasiyet).
 */
public final class AutoCorners {
    private AutoCorners() {}

    /** @param argb piksel dizisi (w*h), @return sıralı köşeler {x0,y0..x3,y3} ya da null */
    public static float[] detect(int[] argb, int w, int h) {
        int n = w * h;
        int[] lum = new int[n];
        int[] hist = new int[256];
        for (int i = 0; i < n; i++) {
            int c = argb[i];
            int l = (((c >> 16) & 255) * 299 + ((c >> 8) & 255) * 587 + (c & 255) * 114) / 1000;
            lum[i] = l;
            hist[l]++;
        }
        int t = otsu(hist, n);
        boolean[] bright = new boolean[n];
        for (int i = 0; i < n; i++) bright[i] = lum[i] > t;

        boolean[] comp = largestComponent(bright, w, h);
        if (comp == null) return null;

        // sınır pikselleri (piksel merkezleri)
        List<double[]> border = new ArrayList<>();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                if (!comp[i]) continue;
                boolean edge = x == 0 || y == 0 || x == w - 1 || y == h - 1
                        || !comp[i - 1] || !comp[i + 1] || !comp[i - w] || !comp[i + w];
                if (edge) border.add(new double[]{x + 0.5, y + 0.5});
            }
        }
        if (border.size() < 20) return null;

        List<double[]> hull = convexHull(border);
        if (hull.size() < 4) return null;
        if (hull.size() > 300) {
            List<double[]> sub = new ArrayList<>();
            double step = hull.size() / 300.0;
            for (int k = 0; k < 300; k++) sub.add(hull.get((int) (k * step)));
            hull = sub;
        }
        double[][] q = maxQuad(hull);
        if (q == null) return null;

        double area = Math.abs(polyArea(q));
        if (area < 0.05 * w * h) return null;

        double[][] refined = refine(q, border, Math.hypot(w, h));
        float[] out = new float[8];
        for (int k = 0; k < 4; k++) {
            out[2 * k] = (float) refined[k][0];
            out[2 * k + 1] = (float) refined[k][1];
        }
        return Geo.sortCorners(out);
    }

    static int otsu(int[] hist, int total) {
        double sum = 0;
        for (int i = 0; i < 256; i++) sum += i * (double) hist[i];
        double sumB = 0, best = -1;
        int wB = 0, t = 128;
        for (int i = 0; i < 256; i++) {
            wB += hist[i];
            if (wB == 0) continue;
            int wF = total - wB;
            if (wF == 0) break;
            sumB += i * (double) hist[i];
            double mB = sumB / wB, mF = (sum - sumB) / wF;
            double between = (double) wB * wF * (mB - mF) * (mB - mF);
            if (between > best) { best = between; t = i; }
        }
        return t;
    }

    /** 4-komşuluklu en büyük bölge. */
    static boolean[] largestComponent(boolean[] m, int w, int h) {
        int n = w * h;
        int[] label = new int[n];
        int[] stack = new int[n];
        int cur = 0, bestLabel = 0, bestSize = 0;
        for (int s = 0; s < n; s++) {
            if (!m[s] || label[s] != 0) continue;
            cur++;
            int sp = 0, size = 0;
            stack[sp++] = s;
            label[s] = cur;
            while (sp > 0) {
                int i = stack[--sp];
                size++;
                int x = i % w, y = i / w;
                if (x > 0 && m[i - 1] && label[i - 1] == 0) { label[i - 1] = cur; stack[sp++] = i - 1; }
                if (x < w - 1 && m[i + 1] && label[i + 1] == 0) { label[i + 1] = cur; stack[sp++] = i + 1; }
                if (y > 0 && m[i - w] && label[i - w] == 0) { label[i - w] = cur; stack[sp++] = i - w; }
                if (y < h - 1 && m[i + w] && label[i + w] == 0) { label[i + w] = cur; stack[sp++] = i + w; }
            }
            if (size > bestSize) { bestSize = size; bestLabel = cur; }
        }
        if (bestLabel == 0) return null;
        boolean[] out = new boolean[n];
        for (int i = 0; i < n; i++) out[i] = label[i] == bestLabel;
        return out;
    }

    private static double cross(double[] o, double[] a, double[] b) {
        return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0]);
    }

    static List<double[]> convexHull(List<double[]> pts) {
        double[][] p = pts.toArray(new double[0][]);
        Arrays.sort(p, (a, b) -> a[0] != b[0] ? Double.compare(a[0], b[0]) : Double.compare(a[1], b[1]));
        int k = 0;
        double[][] hull = new double[2 * p.length][];
        for (double[] pt : p) {
            while (k >= 2 && cross(hull[k - 2], hull[k - 1], pt) <= 0) k--;
            hull[k++] = pt;
        }
        for (int i = p.length - 2, lo = k + 1; i >= 0; i--) {
            while (k >= lo && cross(hull[k - 2], hull[k - 1], p[i]) <= 0) k--;
            hull[k++] = p[i];
        }
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i < k - 1; i++) out.add(hull[i]);
        return out;
    }

    private static double tri(double[] a, double[] b, double[] c) {
        return Math.abs(cross(a, b, c)) / 2;
    }

    /** Zarf köşeleri arasından en büyük alanlı dörtgen. */
    static double[][] maxQuad(List<double[]> hl) {
        int n = hl.size();
        double best = -1;
        int[] bi = null;
        for (int i = 0; i < n; i++) {
            for (int j = i + 2; j < n; j++) {
                double b1 = -1, b2 = -1;
                int k1 = -1, k2 = -1;
                for (int k = i + 1; k < j; k++) {
                    double a = tri(hl.get(i), hl.get(j), hl.get(k));
                    if (a > b1) { b1 = a; k1 = k; }
                }
                for (int k = j + 1; k < n + i; k++) {
                    double a = tri(hl.get(i), hl.get(j), hl.get(k % n));
                    if (a > b2) { b2 = a; k2 = k % n; }
                }
                if (k1 < 0 || k2 < 0) continue;
                if (b1 + b2 > best) { best = b1 + b2; bi = new int[]{i, k1, j, k2}; }
            }
        }
        if (bi == null) return null;
        return new double[][]{hl.get(bi[0]), hl.get(bi[1]), hl.get(bi[2]), hl.get(bi[3])};
    }

    static double polyArea(double[][] q) {
        double a = 0;
        for (int i = 0; i < q.length; i++) {
            double[] p = q[i], r = q[(i + 1) % q.length];
            a += p[0] * r[1] - r[0] * p[1];
        }
        return a / 2;
    }

    /** Her kenara sınır noktalarından doğru uydurup kesişimlerden köşeleri yeniden hesaplar. */
    static double[][] refine(double[][] q, List<double[]> border, double diag) {
        double tol = Math.max(2.0, diag * 0.006);
        double cx = 0, cy = 0;
        for (double[] p : q) { cx += p[0] / 4; cy += p[1] / 4; }
        double[][] lines = new double[4][]; // {px, py, dx, dy}
        for (int k = 0; k < 4; k++) {
            double[] a = q[k], b = q[(k + 1) % 4];
            double dx = b[0] - a[0], dy = b[1] - a[1], len = Math.hypot(dx, dy);
            if (len < 1e-6) return q;
            dx /= len; dy /= len;
            double sx = 0, sy = 0, sxx = 0, syy = 0, sxy = 0;
            int cnt = 0;
            for (double[] p : border) {
                double vx = p[0] - a[0], vy = p[1] - a[1];
                double tpar = (vx * dx + vy * dy) / len;
                if (tpar < 0.1 || tpar > 0.9) continue;
                double d = Math.abs(vx * dy - vy * dx);
                if (d > tol) continue;
                sx += p[0]; sy += p[1]; sxx += p[0] * p[0]; syy += p[1] * p[1]; sxy += p[0] * p[1];
                cnt++;
            }
            double px, py, ux, uy;
            if (cnt >= 10) {
                px = sx / cnt; py = sy / cnt;
                double cxx = sxx / cnt - px * px, cyy = syy / cnt - py * py, cxy = sxy / cnt - px * py;
                double ang = 0.5 * Math.atan2(2 * cxy, cxx - cyy);
                ux = Math.cos(ang); uy = Math.sin(ang);
            } else {
                px = a[0]; py = a[1]; ux = dx; uy = dy;
            }
            // sınır pikselleri kağıdın içinde; gerçek kenar yarım piksel dışarıda
            double nx = -uy, ny = ux;
            if ((cx - px) * nx + (cy - py) * ny > 0) { nx = -nx; ny = -ny; }
            px += 0.5 * nx; py += 0.5 * ny;
            lines[k] = new double[]{px, py, ux, uy};
        }
        double[][] out = new double[4][];
        for (int k = 0; k < 4; k++) {
            double[] l1 = lines[(k + 3) % 4], l2 = lines[k]; // köşe k: önceki kenar ile bu kenar
            double[] p = intersect(l1, l2);
            if (p == null || Math.hypot(p[0] - q[k][0], p[1] - q[k][1]) > 6 * tol) p = q[k];
            out[k] = p;
        }
        return out;
    }

    private static double[] intersect(double[] l1, double[] l2) {
        double det = l1[2] * l2[3] - l1[3] * l2[2];
        if (Math.abs(det) < 1e-9) return null;
        double wx = l2[0] - l1[0], wy = l2[1] - l1[1];
        double t = (wx * l2[3] - wy * l2[2]) / det;
        return new double[]{l1[0] + t * l1[2], l1[1] + t * l1[3]};
    }
}
