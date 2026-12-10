package com.sade.tarama;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Dosya okuma / kaydetme yardımcıları (Android 10+, izin gerektirmez). */
final class Storage {
    private Storage() {}

    static final String FOLDER = "Tarama";
    static final int MAX_SIDE = 4096;

    /** Kamera uygulamasının fotoğrafı yazacağı yeri oluşturur (Resimler/Tarama). */
    static Uri newCameraUri(Context c, String name) {
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, name + ".jpg");
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/" + FOLDER);
        return c.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
    }

    /** İndirilenler/Tarama klasörüne dosya yazar. */
    static Uri saveDownload(Context c, String fileName, String mime, byte[] data) throws IOException {
        ContentResolver cr = c.getContentResolver();
        ContentValues v = new ContentValues();
        v.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
        v.put(MediaStore.Downloads.MIME_TYPE, mime);
        v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER);
        v.put(MediaStore.Downloads.IS_PENDING, 1);
        Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
        if (uri == null) throw new IOException("Dosya oluşturulamadı: " + fileName);
        try (OutputStream os = cr.openOutputStream(uri)) {
            if (os == null) throw new IOException("Yazılamadı: " + fileName);
            os.write(data);
        }
        ContentValues done = new ContentValues();
        done.put(MediaStore.Downloads.IS_PENDING, 0);
        cr.update(uri, done, null, null);
        return uri;
    }

    /** Resmi yükler: uzun kenar en fazla MAX_SIDE, EXIF yönü uygulanır. */
    static Bitmap loadBitmap(Context c, Uri uri) throws IOException {
        ContentResolver cr = c.getContentResolver();
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream is = cr.openInputStream(uri)) {
            BitmapFactory.decodeStream(is, null, o);
        }
        if (o.outWidth <= 0 || o.outHeight <= 0) throw new IOException("Resim okunamadı");
        int sample = 1;
        while (Math.max(o.outWidth, o.outHeight) / sample > MAX_SIDE) sample *= 2;

        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        o2.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap b;
        try (InputStream is = cr.openInputStream(uri)) {
            b = BitmapFactory.decodeStream(is, null, o2);
        }
        if (b == null) throw new IOException("Resim çözülemedi");

        int rot = 0;
        try (InputStream is = cr.openInputStream(uri)) {
            if (is != null) {
                ExifInterface ex = new ExifInterface(is);
                int or = ex.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                if (or == ExifInterface.ORIENTATION_ROTATE_90) rot = 90;
                else if (or == ExifInterface.ORIENTATION_ROTATE_180) rot = 180;
                else if (or == ExifInterface.ORIENTATION_ROTATE_270) rot = 270;
            }
        } catch (Exception ignored) {
        }
        if (rot != 0) {
            Matrix m = new Matrix();
            m.postRotate(rot);
            Bitmap r = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            if (r != b) b.recycle();
            b = r;
        }
        return b;
    }
}
