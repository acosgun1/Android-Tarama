package com.sade.tarama.core;

import java.util.ArrayList;
import java.util.List;

/** Düzeltilmiş görüntü ve üzerindeki işaretler. */
public final class Session {
    public final double nominalPpmm; // kağıt ölçüsünden gelen px/mm
    public final int imgW, imgH;
    public final List<Feature> features = new ArrayList<>();
    /** 2. aşamada hizalanan obje dikdörtgeni {x0, y0, x1, y1} (px) ya da null. */
    public double[] part;
    /** Çıktılarda (0,0) kabul edilen nokta (px): varsayılan resmin sol-alt köşesi, obje varsa objenin sol-alt köşesi. */
    public double originX, originY;

    public Session(double nominalPpmm, int imgW, int imgH) {
        this.nominalPpmm = nominalPpmm;
        this.imgW = imgW;
        this.imgH = imgH;
        this.originX = 0;
        this.originY = imgH;
    }

    public void setPart(double x0, double y0, double x1, double y1) {
        part = new double[]{x0, y0, x1, y1};
        originX = x0;
        originY = y1;
    }

    /** Tamamlanmış ölçek referanslarının her birinin verdiği px/mm. */
    public List<Double> refPpmms() {
        List<Double> r = new ArrayList<>();
        for (Feature f : features) {
            if (f.type == Feature.SCALE && f.complete() && f.refMm > 0) {
                double len = f.lengthPx();
                if (len > 0) r.add(len / f.refMm);
            }
        }
        return r;
    }

    /** Kullanılan ölçek: referans varsa onların ortalaması, yoksa kağıttan gelen değer. */
    public double ppmm() {
        List<Double> r = refPpmms();
        if (r.isEmpty()) return nominalPpmm;
        double s = 0;
        for (double v : r) s += v;
        return s / r.size();
    }

    /** En az iki referans varsa aralarındaki fark (%); yoksa -1. */
    public double discrepancyPct() {
        List<Double> r = refPpmms();
        if (r.size() < 2) return -1;
        double mn = Double.MAX_VALUE, mx = -Double.MAX_VALUE, s = 0;
        for (double v : r) { mn = Math.min(mn, v); mx = Math.max(mx, v); s += v; }
        return (mx - mn) / (s / r.size()) * 100.0;
    }

    public double mm(double px) { return px / ppmm(); }

    /** Öğeyi ve ona bağlı mesafeleri siler. */
    public void remove(Feature f) {
        features.remove(f);
        for (int i = features.size() - 1; i >= 0; i--) {
            Feature d = features.get(i);
            if (d.type == Feature.DIST && (d.a == f || d.b == f)) features.remove(i);
        }
    }

    /** Deliğin 1'den başlayan numarası (D1, D2...), delik değilse 0. */
    public int holeNumber(Feature h) {
        int k = 0;
        for (Feature f : features) {
            if (f.type == Feature.HOLE && f.complete()) {
                k++;
                if (f == h) return k;
            }
        }
        return 0;
    }

    /** İki delik arasında mesafe zaten tanımlı mı? */
    public boolean hasDist(Feature a, Feature b) {
        for (Feature f : features)
            if (f.type == Feature.DIST && ((f.a == a && f.b == b) || (f.a == b && f.b == a))) return true;
        return false;
    }
}
