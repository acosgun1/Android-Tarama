package com.sade.tarama.core;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

/** PNG dosyasına çözünürlük (pHYs) bilgisi yazar; böylece programlar resmi gerçek boyutunda açabilir. */
public final class PngDpi {
    private PngDpi() {}

    /** @param pixelsPerMeter metre başına piksel (px/mm × 1000) */
    public static byte[] setPixelsPerMeter(byte[] png, double pixelsPerMeter) {
        if (png.length < 33 || (png[0] & 0xFF) != 0x89) return png;
        long ppm = Math.round(pixelsPerMeter);
        ByteArrayOutputStream out = new ByteArrayOutputStream(png.length + 32);
        out.write(png, 0, 33); // imza (8) + IHDR (25)
        byte[] data = new byte[9];
        putInt(data, 0, ppm);
        putInt(data, 4, ppm);
        data[8] = 1; // birim: metre
        writeChunk(out, "pHYs", data);
        // mevcut pHYs varsa atla, gerisini kopyala
        int pos = 33;
        while (pos + 8 <= png.length) {
            int len = ((png[pos] & 0xFF) << 24) | ((png[pos + 1] & 0xFF) << 16)
                    | ((png[pos + 2] & 0xFF) << 8) | (png[pos + 3] & 0xFF);
            String type = new String(png, pos + 4, 4, StandardCharsets.ISO_8859_1);
            int total = 12 + len;
            if (len < 0 || pos + total > png.length) { out.write(png, pos, png.length - pos); break; }
            if (!type.equals("pHYs")) out.write(png, pos, total);
            pos += total;
        }
        return out.toByteArray();
    }

    private static void putInt(byte[] b, int off, long v) {
        b[off] = (byte) (v >>> 24); b[off + 1] = (byte) (v >>> 16);
        b[off + 2] = (byte) (v >>> 8); b[off + 3] = (byte) v;
    }

    private static void writeChunk(ByteArrayOutputStream out, String type, byte[] data) {
        byte[] len = new byte[4];
        putInt(len, 0, data.length);
        out.write(len, 0, 4);
        byte[] t = type.getBytes(StandardCharsets.ISO_8859_1);
        out.write(t, 0, 4);
        out.write(data, 0, data.length);
        CRC32 crc = new CRC32();
        crc.update(t);
        crc.update(data);
        byte[] c = new byte[4];
        putInt(c, 0, crc.getValue());
        out.write(c, 0, 4);
    }
}
