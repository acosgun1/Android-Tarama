package com.sade.tarama.core;

import java.util.ArrayList;
import java.util.List;

/** Düzeltilmiş görüntü ve üzerindeki işaretler. */
public final class Session {
    public final double nominalPpmm; // kağıt ölçüsünden gelen px/mm
    public final int imgW, imgH;
    public final List<Feature> features = new ArrayList<>();

    public Session(double nominalPpmm, int imgW, int imgH) {
        this.nominalPpmm = nominalPpmm;
        this.imgW = imgW;
        this.imgH = imgH;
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
}
