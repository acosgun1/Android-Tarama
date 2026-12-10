package com.sade.tarama;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.sade.tarama.core.Align;
import com.sade.tarama.core.AutoCorners;
import com.sade.tarama.core.Exporter;
import com.sade.tarama.core.Feature;
import com.sade.tarama.core.Geo;
import com.sade.tarama.core.PngDpi;
import com.sade.tarama.core.Session;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQ_CAMERA = 1, REQ_GALLERY = 2;
    private static final int SCR_HOME = 0, SCR_CORNERS = 1, SCR_MEASURE = 2, SCR_ALIGN = 3;
    private static final double MARGIN_MM = 5; // obje dikdörtgeni çevresinde bırakılan pay

    private int screen = SCR_HOME;
    private Uri camUri;
    private Bitmap src, rect;
    private Bitmap rectBase;      // 1. aşama sonucu: kağıdı düzeltilmiş resim
    private double basePpmm;      // kağıttan gelen px/mm
    private float[] corners;      // kağıt köşeleri (fotoğrafta)
    private float[] partCorners;  // obje çerçevesi (düzeltilmiş resimde)
    private Feature partRefW, partRefH;
    private String paperName = "A4";
    private double paperA = 210, paperB = 297;
    private Session session;
    private boolean busy;

    private CornerView cornerView;
    private MeasureView measureView;
    private TextView info;
    private final ArrayList<Button> toolButtons = new ArrayList<>();
    private float dp;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        dp = getResources().getDisplayMetrics().density;
        if (state != null) {
            String u = state.getString("camUri");
            if (u != null) camUri = Uri.parse(u);
        }
        showHome();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (camUri != null) out.putString("camUri", camUri.toString());
    }

    // ================= Ortak arayüz parçaları =================
    private Button button(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setOnClickListener(l);
        return b;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundColor(Color.rgb(18, 18, 18));
        return l;
    }

    private TextView infoBar() {
        TextView t = new TextView(this);
        t.setTextColor(Color.WHITE);
        t.setTextSize(14);
        t.setBackgroundColor(Color.rgb(30, 58, 95));
        int p = (int) (10 * dp);
        t.setPadding(p, p, p, p);
        return t;
    }

    private HorizontalScrollView toolbar(LinearLayout row) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setBackgroundColor(Color.rgb(40, 40, 40));
        row.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(row);
        return hs;
    }

    private static LinearLayout.LayoutParams weightOne() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    // ================= 1. Ana ekran =================
    private void showHome() {
        screen = SCR_HOME;
        cornerView = null;
        measureView = null;
        LinearLayout root = column();
        int p = (int) (20 * dp);
        root.setPadding(p, p, p, p);
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView title = new TextView(this);
        title.setText("Sade Tarama");
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        title.setPadding(0, p, 0, p);
        root.addView(title);

        Button cam = button("📷  Fotoğraf çek", v -> startCamera());
        Button gal = button("🖼  Galeriden seç", v -> startGallery());
        cam.setTextSize(20);
        gal.setTextSize(20);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (72 * dp));
        bp.bottomMargin = (int) (12 * dp);
        root.addView(cam, bp);
        root.addView(gal, new LinearLayout.LayoutParams(bp));

        if (src != null) {
            root.addView(button("↩  Son fotoğrafa dön", v -> showCorners()),
                    new LinearLayout.LayoutParams(bp));
        }

        TextView tips = new TextView(this);
        tips.setTextColor(Color.rgb(200, 200, 200));
        tips.setTextSize(15);
        tips.setPadding(0, p, 0, 0);
        tips.setText("İpuçları\n"
                + "• Parçayı kağıdın ortasına koy, kağıdın dört köşesi görünsün.\n"
                + "• Telefonu tam tepeden ve olabildiğince yukarıdan tut. 2x yakınlaştırma (ya da telefoto lens) paralaksı azaltır.\n"
                + "• Geniş açı (0.5x) lensi kullanma.\n"
                + "• Işık eşit olsun, sert gölge olmasın.\n"
                + "• En iyi sonuç için parça üzerinde iki delik merkezi arasını kumpasla ölç; uygulamada 'Ölçek' olarak gireceksin.\n\n"
                + "Çıktılar İndirilenler/Tarama klasörüne kaydedilir.");
        ScrollView sv = new ScrollView(this);
        sv.addView(tips);
        root.addView(sv, weightOne());
        setContentView(root);
    }

    private void startCamera() {
        String name = "foto_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        try {
            camUri = Storage.newCameraUri(this, name);
        } catch (Exception e) {
            camUri = null;
        }
        if (camUri == null) { toast("Fotoğraf için yer açılamadı"); return; }
        Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        i.putExtra(MediaStore.EXTRA_OUTPUT, camUri);
        i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(i, REQ_CAMERA);
        } catch (ActivityNotFoundException e) {
            deleteCamUri();
            toast("Kamera uygulaması bulunamadı");
        }
    }

    private void deleteCamUri() {
        if (camUri != null) {
            try { getContentResolver().delete(camUri, null, null); } catch (Exception ignored) {}
            camUri = null;
        }
    }

    private void startGallery() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(i, "Fotoğraf seç"), REQ_GALLERY);
        } catch (ActivityNotFoundException e) {
            toast("Galeri açılamadı");
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_CAMERA) {
            if (res == RESULT_OK && camUri != null) {
                Uri u = camUri;
                camUri = null;
                load(u);
            } else {
                deleteCamUri();
            }
        } else if (req == REQ_GALLERY && res == RESULT_OK && data != null && data.getData() != null) {
            load(data.getData());
        }
    }

    private void load(Uri uri) {
        if (busy) return;
        busy = true;
        toast("Fotoğraf yükleniyor…");
        new Thread(() -> {
            Bitmap b = null;
            String err = null;
            try {
                b = Storage.loadBitmap(this, uri);
            } catch (OutOfMemoryError e) {
                err = "Bellek yetersiz";
            } catch (Exception e) {
                err = "Fotoğraf açılamadı: " + e.getMessage();
            }
            final Bitmap fb = b;
            final String fe = err;
            runOnUiThread(() -> {
                busy = false;
                if (fb == null) { toast(fe); return; }
                src = fb;
                corners = null;
                rect = null;
                rectBase = null;
                partCorners = null;
                session = null;
                showCorners();
            });
        }).start();
    }

    // ================= 2. Köşe işaretleme =================
    private void showCorners() {
        if (src == null) { showHome(); return; }
        screen = SCR_CORNERS;
        measureView = null;
        LinearLayout root = column();
        info = infoBar();
        info.setText("Kağıdın 4 köşesini sürükle. Noktayı parmağının altında değil, büyüteçte gör. İki parmakla yakınlaştır.");
        root.addView(info);

        cornerView = new CornerView(this);
        cornerView.setImage(src, corners);
        root.addView(cornerView, weightOne());

        LinearLayout row = new LinearLayout(this);
        row.addView(button("◀ Geri", v -> { corners = cornerView.getCorners(); showHome(); }));
        Button paper = button("Kağıt: " + paperLabel(), null);
        paper.setOnClickListener(v -> choosePaper(paper));
        row.addView(paper);
        row.addView(button("Otomatik bul", v -> autoDetect()));
        row.addView(button("Sığdır", v -> cornerView.fit()));
        Button go = button("Düzelt ▶", v -> rectify());
        go.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(go);
        root.addView(toolbar(row));
        setContentView(root);
    }

    private void autoDetect() {
        if (busy || src == null || cornerView == null) return;
        busy = true;
        toast("Kağıt aranıyor…");
        final Bitmap source = src;
        new Thread(() -> {
            float[] found = null;
            try {
                int w = source.getWidth(), h = source.getHeight();
                float k = Math.min(1f, 1000f / Math.max(w, h));
                int sw = Math.max(1, Math.round(w * k)), sh = Math.max(1, Math.round(h * k));
                Bitmap sm = (sw == w && sh == h) ? source : Bitmap.createScaledBitmap(source, sw, sh, true);
                int[] px = new int[sw * sh];
                sm.getPixels(px, 0, sw, 0, 0, sw, sh);
                if (sm != source) sm.recycle();
                found = AutoCorners.detect(px, sw, sh);
                if (found != null) {
                    float fx = w / (float) sw, fy = h / (float) sh;
                    for (int i = 0; i < 4; i++) {
                        found[2 * i] = Math.max(0, Math.min(w, found[2 * i] * fx));
                        found[2 * i + 1] = Math.max(0, Math.min(h, found[2 * i + 1] * fy));
                    }
                }
            } catch (Throwable e) {
                found = null;
            }
            final float[] ff = found;
            runOnUiThread(() -> {
                busy = false;
                if (ff == null) {
                    toast("Kağıt bulunamadı. Zemin kağıttan koyu olmalı; köşeleri elle yerleştir.");
                    return;
                }
                if (cornerView != null && screen == SCR_CORNERS) {
                    cornerView.setCorners(ff);
                    corners = ff;
                    toast("Köşeler bulundu, gerekirse ince ayar yap.");
                }
            });
        }).start();
    }

    private String paperLabel() {
        return paperName + " (" + fmt(Math.min(paperA, paperB)) + "×" + fmt(Math.max(paperA, paperB)) + ")";
    }

    private static String fmt(double v) {
        return (v == Math.rint(v)) ? String.valueOf((long) v) : String.format(Locale.US, "%.1f", v);
    }

    private void choosePaper(Button target) {
        final String[] names = {"A4", "A5", "A3", "Letter", "Özel ölçü…"};
        final double[][] sizes = {{210, 297}, {148, 210}, {297, 420}, {215.9, 279.4}};
        String[] labels = {"A4 (210×297)", "A5 (148×210)", "A3 (297×420)", "Letter (215.9×279.4)", "Özel ölçü…"};
        new AlertDialog.Builder(this)
                .setTitle("Kağıt ölçüsü")
                .setItems(labels, (d, which) -> {
                    if (which < 4) {
                        paperName = names[which];
                        paperA = sizes[which][0];
                        paperB = sizes[which][1];
                        target.setText("Kağıt: " + paperLabel());
                    } else {
                        customPaper(target);
                    }
                })
                .show();
    }

    private EditText numberField(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        return e;
    }

    private static double parse(String s) {
        try {
            return Double.parseDouble(s.trim().replace(',', '.'));
        } catch (Exception e) {
            return -1;
        }
    }

    private void customPaper(Button target) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (20 * dp);
        l.setPadding(p, p / 2, p, 0);
        EditText w = numberField("Kısa kenar (mm)");
        EditText h = numberField("Uzun kenar (mm)");
        l.addView(w);
        l.addView(h);
        new AlertDialog.Builder(this)
                .setTitle("Özel kağıt ölçüsü")
                .setView(l)
                .setPositiveButton("Tamam", (d, x) -> {
                    double a = parse(w.getText().toString()), b = parse(h.getText().toString());
                    if (a <= 0 || b <= 0) { toast("Geçersiz ölçü"); return; }
                    paperName = "Özel";
                    paperA = a;
                    paperB = b;
                    target.setText("Kağıt: " + paperLabel());
                })
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    private void rectify() {
        if (busy) return;
        corners = cornerView.getCorners();
        final float[] sorted = Geo.sortCorners(corners);
        final Geo.Plan plan = Geo.plan(sorted, paperA, paperB);
        busy = true;
        toast("Düzeltiliyor…");
        final Bitmap source = src;
        new Thread(() -> {
            Bitmap out = null;
            String err = null;
            try {
                out = Bitmap.createBitmap(plan.outW, plan.outH, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(out);
                c.drawColor(Color.WHITE);
                float W = (float) (plan.mmW * plan.ppmm), H = (float) (plan.mmH * plan.ppmm);
                float[] dst = {0, 0, W, 0, W, H, 0, H};
                Matrix m = new Matrix();
                if (!m.setPolyToPoly(sorted, 0, dst, 0, 4)) throw new IllegalStateException("Köşeler geçersiz");
                c.drawBitmap(source, m, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
            } catch (OutOfMemoryError e) {
                err = "Bellek yetersiz";
            } catch (Exception e) {
                err = "Düzeltme başarısız: " + e.getMessage();
            }
            final Bitmap fo = out;
            final String fe = err;
            runOnUiThread(() -> {
                busy = false;
                if (fe != null) { toast(fe); return; }
                rectBase = fo;
                basePpmm = plan.ppmm;
                partCorners = null;
                rect = null;
                session = null;
                showAlign();
            });
        }).start();
    }

    // ================= 2. Obje çerçevesi: döndür ve kırp =================
    private void showAlign() {
        if (rectBase == null) { showCorners(); return; }
        screen = SCR_ALIGN;
        measureView = null;
        LinearLayout root = column();
        info = infoBar();
        info.setText("Objenin etrafına 4 köşeli çerçeve çek: halkaları objenin köşelerine sürükle "
                + "(yuvarlak köşede kenarların kesiştiği yere). Beyaz kesikli çizgi, oluşacak dikdörtgen. "
                + "Hizala: obje düz oturur ve çerçeveye kırpılır. İstemezsen Atla.");
        root.addView(info);

        cornerView = new CornerView(this);
        cornerView.setImage(rectBase, partCorners, 0.35f);
        cornerView.setShowFit(true);
        root.addView(cornerView, weightOne());

        LinearLayout row = new LinearLayout(this);
        row.addView(button("◀ Kağıt", v -> { partCorners = cornerView.getCorners(); showCorners(); }));
        row.addView(button("Sığdır", v -> cornerView.fit()));
        row.addView(button("Atla ▶", v -> skipAlign()));
        Button go = button("Hizala ▶", v -> doAlign());
        go.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(go);
        root.addView(toolbar(row));
        setContentView(root);
    }

    private void skipAlign() {
        if (busy) return;
        partCorners = cornerView.getCorners();
        rect = rectBase;
        session = new Session(basePpmm, rect.getWidth(), rect.getHeight());
        partRefW = partRefH = null;
        showMeasure();
    }

    private void doAlign() {
        if (busy) return;
        partCorners = cornerView.getCorners();
        final Align al = Align.compute(partCorners, MARGIN_MM * basePpmm);
        if (al.outW < 10 || al.outH < 10) { toast("Çerçeve çok küçük"); return; }
        busy = true;
        final Bitmap base = rectBase;
        new Thread(() -> {
            Bitmap out = null;
            String err = null;
            try {
                out = Bitmap.createBitmap(al.outW, al.outH, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(out);
                c.drawColor(Color.WHITE);
                Matrix m = new Matrix();
                m.setRotate((float) al.angleDeg);
                m.postTranslate((float) al.tx, (float) al.ty);
                c.drawBitmap(base, m, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
            } catch (OutOfMemoryError e) {
                err = "Bellek yetersiz";
            } catch (Exception e) {
                err = "Hizalama başarısız: " + e.getMessage();
            }
            final Bitmap fo = out;
            final String fe = err;
            runOnUiThread(() -> {
                busy = false;
                if (fe != null) { toast(fe); return; }
                rect = fo;
                session = new Session(basePpmm, fo.getWidth(), fo.getHeight());
                session.setPart(al.partX0, al.partY0, al.partX1, al.partY1);
                partRefW = partRefH = null;
                toast(String.format(Locale.US, "%s, döndürme %.1f°, köşe sapması %.2f mm",
                        Exporter.partLabel(session), al.angleDeg, al.maxDevPx / basePpmm));
                showMeasure();
            });
        }).start();
    }

    // ================= 3. Ölçek ve işaretleme =================
    private void showMeasure() {
        if (rect == null || session == null) { showCorners(); return; }
        screen = SCR_MEASURE;
        cornerView = null;
        LinearLayout root = column();
        info = infoBar();
        root.addView(info);

        measureView = new MeasureView(this);
        measureView.setBitmap(rect);
        measureView.setSession(session);
        measureView.setListener(new MeasureView.Listener() {
            @Override public void onFeatureCompleted(Feature f) {
                if (f.type == Feature.SCALE) askScale(f);
                updateInfo();
            }
            @Override public void onChanged() { updateInfo(); }
        });
        root.addView(measureView, weightOne());

        toolButtons.clear();
        LinearLayout row = new LinearLayout(this);
        row.addView(button("◀ Obje", v -> showAlign()));
        if (session.part != null) row.addView(button("Obje ölçüsü", v -> askPartSize()));
        addTool(row, "Ölçek", Feature.SCALE);
        addTool(row, "Delik", Feature.HOLE);
        addTool(row, "Mesafe", Feature.DIST);
        addTool(row, "Çizgi", Feature.LINE);
        addTool(row, "Nokta", Feature.POINT);
        row.addView(button("Geri al", v -> measureView.undo()));
        row.addView(button("Sığdır", v -> measureView.fit()));
        Button ex = button("Kaydet ▶", v -> export());
        ex.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(ex);
        root.addView(toolbar(row));
        setContentView(root);
        updateInfo();
    }

    private void addTool(LinearLayout row, String label, int type) {
        Button b = button(label, v -> {
            measureView.setTool(measureView.getTool() == type ? -1 : type);
            updateInfo();
        });
        b.setTag(type);
        toolButtons.add(b);
        row.addView(b);
    }

    private void updateInfo() {
        if (screen != SCR_MEASURE || measureView == null || session == null) return;
        int tool = measureView.getTool();
        for (Button b : toolButtons) {
            boolean sel = ((Integer) b.getTag()) == tool;
            b.setTextColor(sel ? Color.rgb(255, 193, 7) : Color.WHITE);
            b.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
        StringBuilder s = new StringBuilder();
        int refs = session.refPpmms().size();
        if (refs == 0) {
            s.append(String.format(Locale.US, "Ölçek kağıttan: %.2f px/mm. Kumpas ölçüsü için 'Ölçek' aracını kullan.", session.ppmm()));
        } else {
            s.append(String.format(Locale.US, "Ölçek: %d referans, %.3f px/mm (kağıda göre ×%.4f)",
                    refs, session.ppmm(), session.nominalPpmm / session.ppmm()));
            double d = session.discrepancyPct();
            if (d >= 0) {
                s.append(String.format(Locale.US, ", referanslar arası fark %%%.2f", d));
                if (d > 1.0) s.append(" ⚠ köşeleri ya da noktaları kontrol et");
            }
        }
        s.append('\n');
        Feature p = measureView.getPending();
        int done = p == null ? 0 : p.n;
        switch (tool) {
            case Feature.SCALE:
                s.append("Ölçek: kumpasla ölçtüğün mesafenin iki ucuna dokun (" + done + "/2)");
                break;
            case Feature.HOLE:
                s.append("Delik: deliğin kenarında birbirinden uzak 3 noktaya dokun (" + done + "/3)");
                break;
            case Feature.DIST: {
                Feature first = measureView.getDistFirst();
                if (first == null) s.append("Mesafe: merkezleri arası ölçülecek ilk deliğe dokun");
                else s.append("Mesafe: D" + session.holeNumber(first) + " seçili, ikinci deliğe dokun");
                break;
            }
            case Feature.LINE:
                s.append("Çizgi: iki uca dokun (" + done + "/2)");
                break;
            case Feature.POINT:
                s.append("Nokta: işaretlemek istediğin yere dokun");
                break;
            default:
                s.append("Bir araç seç. Noktaları sürükleyerek büyüteçle ince ayar yapabilirsin.");
        }
        info.setText(s.toString());
    }

    private void askScale(Feature f) {
        EditText e = numberField("Gerçek mesafe (mm)");
        LinearLayout l = new LinearLayout(this);
        int p = (int) (20 * dp);
        l.setPadding(p, p / 2, p, 0);
        l.addView(e, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this)
                .setTitle("Kumpas ölçüsü")
                .setMessage(String.format(Locale.US, "Kağıda göre bu mesafe %.2f mm görünüyor. Gerçek değeri gir:",
                        f.lengthPx() / session.nominalPpmm))
                .setView(l)
                .setCancelable(false)
                .setPositiveButton("Tamam", (d, x) -> {
                    double v = parse(e.getText().toString());
                    if (v <= 0) {
                        session.remove(f);
                        toast("Geçersiz değer, referans silindi");
                    } else {
                        f.refMm = v;
                    }
                    measureView.invalidate();
                    updateInfo();
                })
                .setNegativeButton("Vazgeç", (d, x) -> {
                    session.remove(f);
                    measureView.invalidate();
                    updateInfo();
                })
                .show();
    }

    /** Objenin bilinen gerçek ölçüleri: dikdörtgenin kenarları ölçek referansı olur. */
    private void askPartSize() {
        if (session == null || session.part == null) return;
        double[] p = session.part;
        double mw = (p[2] - p[0]) / session.nominalPpmm, mh = (p[3] - p[1]) / session.nominalPpmm;
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * dp);
        l.setPadding(pad, pad / 2, pad, 0);
        EditText w = numberField(String.format(Locale.US, "Yatay kenar (kağıda göre %.2f)", mw));
        EditText h = numberField(String.format(Locale.US, "Dikey kenar (kağıda göre %.2f)", mh));
        if (partRefW != null) w.setText(String.valueOf(partRefW.refMm));
        if (partRefH != null) h.setText(String.valueOf(partRefH.refMm));
        l.addView(w);
        l.addView(h);
        new AlertDialog.Builder(this)
                .setTitle("Objenin gerçek ölçüsü (mm)")
                .setMessage("Kumpasla ölçtüğün kenarları gir; biri boş kalabilir. Bu değerler ölçeği düzeltir.")
                .setView(l)
                .setPositiveButton("Tamam", (d, x) -> {
                    if (partRefW != null) session.remove(partRefW);
                    if (partRefH != null) session.remove(partRefH);
                    partRefW = partRefH = null;
                    double vw = parse(w.getText().toString()), vh = parse(h.getText().toString());
                    if (vw > 0) {
                        partRefW = new Feature(Feature.SCALE);
                        partRefW.add((float) p[0], (float) p[1]);
                        partRefW.add((float) p[2], (float) p[1]);
                        partRefW.refMm = vw;
                        session.features.add(partRefW);
                    }
                    if (vh > 0) {
                        partRefH = new Feature(Feature.SCALE);
                        partRefH.add((float) p[0], (float) p[1]);
                        partRefH.add((float) p[0], (float) p[3]);
                        partRefH.refMm = vh;
                        session.features.add(partRefH);
                    }
                    measureView.invalidate();
                    updateInfo();
                })
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    // ================= 4. Kaydetme =================
    private void export() {
        if (busy || rect == null || session == null) return;
        busy = true;
        toast("Kaydediliyor…");
        final Bitmap img = rect;
        final Session s = session;
        final String base = "tarama_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        new Thread(() -> {
            ArrayList<Uri> uris = new ArrayList<>();
            String err = null;
            try {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                img.compress(Bitmap.CompressFormat.PNG, 100, bo);
                byte[] png = PngDpi.setPixelsPerMeter(bo.toByteArray(), s.ppmm() * 1000.0);
                uris.add(Storage.saveDownload(this, base + ".png", "image/png", png));
                uris.add(Storage.saveDownload(this, base + ".dxf", "application/octet-stream",
                        Exporter.dxf(s).getBytes(StandardCharsets.US_ASCII)));
                uris.add(Storage.saveDownload(this, base + ".svg", "image/svg+xml",
                        Exporter.svg(s).getBytes(StandardCharsets.UTF_8)));
            } catch (OutOfMemoryError e) {
                err = "Bellek yetersiz";
            } catch (Exception e) {
                err = "Kaydedilemedi: " + e.getMessage();
            }
            final String fe = err;
            runOnUiThread(() -> {
                busy = false;
                if (fe != null) { toast(fe); return; }
                showExportDialog(base, uris, Exporter.summary(s));
            });
        }).start();
    }

    private void showExportDialog(String base, ArrayList<Uri> uris, String summary) {
        TextView t = new TextView(this);
        int p = (int) (20 * dp);
        t.setPadding(p, p / 2, p, 0);
        t.setTextSize(14);
        t.setTextIsSelectable(true);
        t.setTypeface(Typeface.MONOSPACE);
        t.setText("İndirilenler/Tarama klasörüne kaydedildi:\n" + base + ".png / .dxf / .svg\n\n" + summary);
        ScrollView sv = new ScrollView(this);
        sv.addView(t);
        new AlertDialog.Builder(this)
                .setTitle("Kaydedildi")
                .setView(sv)
                .setPositiveButton("Paylaş", (d, x) -> share(uris, summary))
                .setNegativeButton("Tamam", null)
                .show();
    }

    private void share(ArrayList<Uri> uris, String summary) {
        Intent i = new Intent(Intent.ACTION_SEND_MULTIPLE);
        i.setType("*/*");
        i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        i.putExtra(Intent.EXTRA_TEXT, summary);
        ClipData clip = ClipData.newRawUri("tarama", uris.get(0));
        for (int k = 1; k < uris.size(); k++) clip.addItem(new ClipData.Item(uris.get(k)));
        i.setClipData(clip);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(i, "Paylaş"));
        } catch (ActivityNotFoundException e) {
            toast("Paylaşacak uygulama yok");
        }
    }

    // ================= Geri tuşu =================
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (screen == SCR_MEASURE) {
            showAlign();
        } else if (screen == SCR_ALIGN) {
            if (cornerView != null) partCorners = cornerView.getCorners();
            showCorners();
        } else if (screen == SCR_CORNERS) {
            if (cornerView != null) corners = cornerView.getCorners();
            showHome();
        } else {
            super.onBackPressed();
        }
    }
}
