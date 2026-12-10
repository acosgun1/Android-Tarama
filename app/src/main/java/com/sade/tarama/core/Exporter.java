package com.sade.tarama.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * DXF / SVG / metin çıktıları. Tüm ölçüler mm.
 * DXF'te orijin resmin sol-alt köşesidir (y yukarı); PNG de aynı noktaya yerleştirilince üst üste oturur.
 */
public final class Exporter {
    private Exporter() {}

    private static String f(double v) { return String.format(Locale.US, "%.3f", v); }
    private static String f2(double v) { return String.format(Locale.US, "%.2f", v); }

    private static double xm(Session s, double px) { return s.mm(px - s.originX); }
    private static double ym(Session s, double py) { return s.mm(s.originY - py); } // y yukarı

    // ---------------- DXF (R12, ASCII) ----------------
    public static String dxf(Session s) {
        StringBuilder b = new StringBuilder();
        g(b, 0, "SECTION"); g(b, 2, "HEADER");
        g(b, 9, "$ACADVER"); g(b, 1, "AC1009");
        g(b, 9, "$INSUNITS"); g(b, 70, "4");     // milimetre
        g(b, 9, "$MEASUREMENT"); g(b, 70, "1");  // metrik
        g(b, 0, "ENDSEC");
        g(b, 0, "SECTION"); g(b, 2, "ENTITIES");

        // resim çerçevesi (PNG'yi hizalamak için)
        rect(b, "CERCEVE", xm(s, 0), ym(s, s.imgH), xm(s, s.imgW), ym(s, 0));
        // hizalanmış obje dikdörtgeni; sol-alt köşesi orijin
        if (s.part != null) rect(b, "PARCA", xm(s, s.part[0]), ym(s, s.part[3]), xm(s, s.part[2]), ym(s, s.part[1]));

        for (Feature ft : s.features) {
            if (!ft.complete()) continue;
            switch (ft.type) {
                case Feature.HOLE: {
                    double[] c = ft.circle();
                    if (c == null) break;
                    g(b, 0, "CIRCLE"); g(b, 8, "DELIK");
                    g(b, 10, f(xm(s, c[0]))); g(b, 20, f(ym(s, c[1]))); g(b, 30, "0.0");
                    g(b, 40, f(s.mm(c[2])));
                    point(b, "DELIK_MERKEZ", xm(s, c[0]), ym(s, c[1]));
                    break;
                }
                case Feature.LINE:
                    line(b, "CIZGI", xm(s, ft.pts[0]), ym(s, ft.pts[1]), xm(s, ft.pts[2]), ym(s, ft.pts[3]));
                    break;
                case Feature.SCALE:
                    line(b, "REFERANS", xm(s, ft.pts[0]), ym(s, ft.pts[1]), xm(s, ft.pts[2]), ym(s, ft.pts[3]));
                    break;
                case Feature.POINT:
                    point(b, "NOKTA", xm(s, ft.pts[0]), ym(s, ft.pts[1]));
                    break;
                case Feature.DIST: {
                    double[] ca = ft.a.circle(), cb = ft.b.circle();
                    if (ca == null || cb == null) break;
                    line(b, "MESAFE", xm(s, ca[0]), ym(s, ca[1]), xm(s, cb[0]), ym(s, cb[1]));
                    break;
                }
            }
        }
        g(b, 0, "ENDSEC");
        g(b, 0, "EOF");
        return b.toString();
    }

    private static void g(StringBuilder b, int code, String v) {
        b.append(code).append("\r\n").append(v).append("\r\n");
    }

    private static void line(StringBuilder b, String layer, double x1, double y1, double x2, double y2) {
        g(b, 0, "LINE"); g(b, 8, layer);
        g(b, 10, f(x1)); g(b, 20, f(y1)); g(b, 30, "0.0");
        g(b, 11, f(x2)); g(b, 21, f(y2)); g(b, 31, "0.0");
    }

    private static void rect(StringBuilder b, String layer, double x0, double y0, double x1, double y1) {
        line(b, layer, x0, y0, x1, y0);
        line(b, layer, x1, y0, x1, y1);
        line(b, layer, x1, y1, x0, y1);
        line(b, layer, x0, y1, x0, y0);
    }

    private static void point(StringBuilder b, String layer, double x, double y) {
        g(b, 0, "POINT"); g(b, 8, layer);
        g(b, 10, f(x)); g(b, 20, f(y)); g(b, 30, "0.0");
    }

    // ---------------- SVG (mm, y aşağı) ----------------
    public static String svg(Session s) {
        double w = s.mm(s.imgW), h = s.mm(s.imgH);
        StringBuilder b = new StringBuilder();
        b.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        b.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"").append(f(w)).append("mm\" height=\"")
                .append(f(h)).append("mm\" viewBox=\"0 0 ").append(f(w)).append(' ').append(f(h)).append("\">\n");
        b.append("<g fill=\"none\" stroke-width=\"0.2\">\n");
        b.append("<rect id=\"cerceve\" x=\"0\" y=\"0\" width=\"").append(f(w)).append("\" height=\"").append(f(h))
                .append("\" stroke=\"#999999\"/>\n");
        if (s.part != null) {
            b.append("<rect id=\"parca\" x=\"").append(f(s.mm(s.part[0]))).append("\" y=\"").append(f(s.mm(s.part[1])))
                    .append("\" width=\"").append(f(s.mm(s.part[2] - s.part[0]))).append("\" height=\"")
                    .append(f(s.mm(s.part[3] - s.part[1]))).append("\" stroke=\"#000000\"/>\n");
        }
        for (Feature ft : s.features) {
            if (!ft.complete()) continue;
            switch (ft.type) {
                case Feature.HOLE: {
                    double[] c = ft.circle();
                    if (c == null) break;
                    b.append("<circle cx=\"").append(f(s.mm(c[0]))).append("\" cy=\"").append(f(s.mm(c[1])))
                            .append("\" r=\"").append(f(s.mm(c[2]))).append("\" stroke=\"#000000\"/>\n");
                    break;
                }
                case Feature.LINE:
                case Feature.SCALE:
                    b.append("<line x1=\"").append(f(s.mm(ft.pts[0]))).append("\" y1=\"").append(f(s.mm(ft.pts[1])))
                            .append("\" x2=\"").append(f(s.mm(ft.pts[2]))).append("\" y2=\"").append(f(s.mm(ft.pts[3])))
                            .append("\" stroke=\"").append(ft.type == Feature.SCALE ? "#ff8800" : "#0000ff").append("\"/>\n");
                    break;
                case Feature.POINT:
                    b.append("<circle cx=\"").append(f(s.mm(ft.pts[0]))).append("\" cy=\"").append(f(s.mm(ft.pts[1])))
                            .append("\" r=\"0.3\" fill=\"#ff0000\" stroke=\"none\"/>\n");
                    break;
                case Feature.DIST: {
                    double[] ca = ft.a.circle(), cb = ft.b.circle();
                    if (ca == null || cb == null) break;
                    b.append("<line x1=\"").append(f(s.mm(ca[0]))).append("\" y1=\"").append(f(s.mm(ca[1])))
                            .append("\" x2=\"").append(f(s.mm(cb[0]))).append("\" y2=\"").append(f(s.mm(cb[1])))
                            .append("\" stroke=\"#00aa00\" stroke-dasharray=\"1 1\"/>\n");
                    break;
                }
            }
        }
        b.append("</g>\n</svg>\n");
        return b.toString();
    }

    // ---------------- Ekran etiketi ----------------
    public static String label(Feature ft, Session s) {
        if (!ft.complete()) return "";
        switch (ft.type) {
            case Feature.SCALE: {
                double measured = ft.lengthPx() / s.nominalPpmm;
                return "Ref " + f2(ft.refMm) + " (kağıda göre " + f2(measured) + ")";
            }
            case Feature.HOLE: {
                double[] c = ft.circle();
                return "D" + s.holeNumber(ft) + " " + (c == null ? "?" : "Ø" + f2(s.mm(2 * c[2])));
            }
            case Feature.DIST: {
                double len = ft.lengthPx();
                if (Double.isNaN(len)) return "?";
                return "D" + s.holeNumber(ft.a) + "–D" + s.holeNumber(ft.b) + " " + f2(s.mm(len)) + " mm";
            }
            case Feature.LINE:
                return f2(s.mm(ft.lengthPx())) + " mm";
            default:
                return "";
        }
    }

    /** Obje dikdörtgeninin ölçüsü, ör. "Obje 85.60 × 53.98 mm". */
    public static String partLabel(Session s) {
        if (s.part == null) return "";
        return "Obje " + f2(s.mm(s.part[2] - s.part[0])) + " × " + f2(s.mm(s.part[3] - s.part[1])) + " mm";
    }

    // ---------------- Özet metni ----------------
    public static String summary(Session s) {
        StringBuilder b = new StringBuilder();
        List<Double> refs = s.refPpmms();
        b.append(String.format(Locale.US, "Ölçek: %.3f px/mm (%.1f DPI)\n", s.ppmm(), s.ppmm() * 25.4));
        if (refs.isEmpty()) b.append("Kaynak: kağıt ölçüsü (referans yok)\n");
        else {
            b.append("Kaynak: ").append(refs.size()).append(" kumpas referansı");
            double d = s.discrepancyPct();
            if (d >= 0) b.append(String.format(Locale.US, ", aralarındaki fark %%%.2f", d));
            b.append('\n');
            b.append(String.format(Locale.US, "Kağıda göre düzeltme oranı: %.4f\n", s.nominalPpmm / s.ppmm()));
        }
        b.append(String.format(Locale.US, "Resim: %.1f × %.1f mm\n", s.mm(s.imgW), s.mm(s.imgH)));
        if (s.part != null) b.append(partLabel(s)).append(" (koordinatların orijini objenin sol-alt köşesi)\n");

        List<double[]> holes = new ArrayList<>();
        List<Integer> nums = new ArrayList<>();
        for (Feature ft : s.features) {
            double[] c = ft.circle();
            if (c != null) { holes.add(c); nums.add(s.holeNumber(ft)); }
        }
        boolean anyDist = false;
        for (Feature ft : s.features) {
            if (ft.type != Feature.DIST || Double.isNaN(ft.lengthPx())) continue;
            if (!anyDist) b.append("\nSeçilen mesafeler (merkezden merkeze):\n");
            anyDist = true;
            b.append(String.format(Locale.US, "D%d–D%d: %.2f mm\n", s.holeNumber(ft.a), s.holeNumber(ft.b),
                    s.mm(ft.lengthPx())));
        }
        if (!holes.isEmpty()) {
            b.append(s.part != null ? "\nDelikler (merkez, objenin sol-alt köşesine göre mm):\n"
                    : "\nDelikler (merkez, resmin sol-alt köşesine göre mm):\n");
            for (int i = 0; i < holes.size(); i++) {
                double[] c = holes.get(i);
                b.append(String.format(Locale.US, "D%d: Ø%.2f  x=%.2f  y=%.2f\n", nums.get(i),
                        s.mm(2 * c[2]), xm(s, c[0]), ym(s, c[1])));
            }
            if (holes.size() >= 2 && holes.size() <= 8) {
                b.append("\nTüm merkezler arası mesafeler:\n");
                for (int i = 0; i < holes.size(); i++)
                    for (int j = i + 1; j < holes.size(); j++) {
                        double[] a = holes.get(i), c = holes.get(j);
                        b.append(String.format(Locale.US, "D%d–D%d: %.2f mm\n", nums.get(i), nums.get(j),
                                s.mm(Geo.dist(a[0], a[1], c[0], c[1]))));
                    }
            }
        }
        int lines = 0;
        for (Feature ft : s.features) {
            if (ft.type == Feature.LINE && ft.complete()) {
                if (lines == 0) b.append("\nÇizgiler:\n");
                lines++;
                b.append(String.format(Locale.US, "Ç%d: %.2f mm\n", lines, s.mm(ft.lengthPx())));
            }
        }
        return b.toString();
    }
}
