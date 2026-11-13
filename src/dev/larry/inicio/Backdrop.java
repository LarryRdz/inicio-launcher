package dev.larry.inicio;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.Random;

/** Fondo pre-renderizado, desenfoque barato para el cristal esmerilado y color dominante de los banners. */
final class Backdrop {
    private Backdrop() { }

    /**
     * Fondo a resolución de pantalla en RGB_565 (4 MB a 1080p). El grano y el tramado evitan el
     * "banding" típico de los degradados oscuros en 16 bits.
     */
    static Bitmap render(int w, int h, Theme t, Bitmap image) { return render(w, h, t, image, false); }

    /** @param grain hornea el grano en el propio bitmap (una pasada a pantalla completa menos por fotograma) */
    static Bitmap render(int w, int h, Theme t, Bitmap image, boolean grain) {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG | Paint.FILTER_BITMAP_FLAG);

        if (image != null) {
            float s = Math.max(w / (float) image.getWidth(), h / (float) image.getHeight());
            Matrix m = new Matrix();
            m.setScale(s, s);
            m.postTranslate((w - image.getWidth() * s) / 2f, (h - image.getHeight() * s) / 2f);
            c.drawBitmap(image, m, p);
            p.setShader(new LinearGradient(0, 0, 0, h,
                    new int[]{Theme.withAlpha(t.base0, 0.55f), Theme.withAlpha(t.base0, 0.35f), Theme.withAlpha(t.base0, 0.75f)},
                    new float[]{0, 0.45f, 1}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
        } else {
            p.setShader(new LinearGradient(0, 0, 0, h, t.base0, t.base1, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            for (int i = 0; i < t.blob.length; i++) {
                float[] b = t.blob[i];
                int col = t.blobColor[i];
                p.setShader(new RadialGradient(b[0] * w, b[1] * h, b[2] * w,
                        new int[]{Theme.withAlpha(col, b[3]), Theme.withAlpha(col, b[3] * 0.42f), Theme.withAlpha(col, b[3] * 0.12f), 0},
                        new float[]{0, 0.38f, 0.7f, 1}, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, w, h, p);
            }
        }

        // viñeta: oscurece bordes y esquinas, centra la mirada
        if (image == null && t.blob.length == 0) return bmp;
        p.setShader(new RadialGradient(w * 0.5f, h * 0.42f, Math.max(w, h) * 0.78f,
                new int[]{0, 0, 0x99000000}, new float[]{0, 0.55f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        if (grain) {
            p.setShader(new BitmapShader(noise(128), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
            c.drawRect(0, 0, w, h, p);
        }
        return bmp;
    }

    /**
     * Dibujable del fondo: el bitmap (generado a media resolución: es todo luz difusa) escalado con
     * filtrado, y encima el grano fino a resolución completa, que además rompe el "banding".
     */
    static final class Drawable extends android.graphics.drawable.Drawable {
        private final Bitmap bmp;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        private final Paint grain = new Paint();
        private final android.graphics.Rect dst = new android.graphics.Rect();
        private final boolean withGrain;
        private final BitmapShader bmpShader;
        private final Matrix bm = new Matrix();
        // luz ambiental sumada al fondo en la misma pasada (sin capa encima)
        private float ambX, ambY, ambR, ambA;
        private int ambColor;

        /** Sin grano para el negro puro: el negro tiene que ser negro. */
        Drawable(Bitmap bmp, boolean withGrain) {
            this.bmp = bmp;
            this.withGrain = withGrain;
            bmpShader = new BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            if (withGrain) grain.setShader(new BitmapShader(noise(128), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        }

        void setAmbient(float x, float y, float r, int color, float a) {
            ambX = x;
            ambY = y;
            ambR = r;
            ambColor = color;
            ambA = a;
            invalidateSelf();
        }

        @Override public void draw(Canvas c) {
            dst.set(getBounds());
            c.drawBitmap(bmp, null, dst, paint);
            if (withGrain) c.drawRect(dst, grain);
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
    }

    private static Bitmap noise(int size) {
        Random r = new Random(7);
        int[] px = new int[size * size];
        for (int i = 0; i < px.length; i++) {
            int a = r.nextInt(9);                    // opacidad 0..3,5 %
            px[i] = (a << 24) | (r.nextBoolean() ? 0xFFFFFF : 0);
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888);
    }

    /** Fondo guardado en disco (RGB_565 en bruto): cargarlo cuesta ~10 ms; generarlo, cientos. */
    static Bitmap load(java.io.File f, int w, int h) {
        if (!f.isFile() || f.length() != (long) w * h * 2) return null;
        try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
            byte[] raw = new byte[w * h * 2];
            int off = 0, n;
            while (off < raw.length && (n = in.read(raw, off, raw.length - off)) > 0) off += n;
            if (off != raw.length) return null;
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
            b.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(raw));
            return b;
        } catch (Exception e) {
            return null;
        }
    }

    static void save(java.io.File f, Bitmap b) {
        try {
            java.nio.ByteBuffer buf = java.nio.ByteBuffer.allocate(b.getByteCount());
            b.copyPixelsToBuffer(buf);
            java.io.File tmp = new java.io.File(f.getPath() + ".tmp");
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(tmp)) {
                out.write(buf.array());
            }
            tmp.renameTo(f);
        } catch (Exception ignored) {
        }
    }

    /** Esmerilado fuerte a partir del ligero: se reduce a 2/5 y se desenfoca (sin volver a dibujar la pantalla). */
    static Bitmap heavier(Bitmap light) {
        Bitmap b = Bitmap.createScaledBitmap(light, Math.max(1, light.getWidth() * 2 / 5), Math.max(1, light.getHeight() * 2 / 5), true);
        if (b == light) b = light.copy(Bitmap.Config.ARGB_8888, true);
        blur(b, 4);
        return b;
    }

    /** Desenfoque de caja de 3 pasadas (≈ gaussiano) sobre un bitmap pequeño ARGB_8888, en el sitio. */
    static void blur(Bitmap bmp, int radius) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int[] a = new int[w * h], b = new int[w * h];
        bmp.getPixels(a, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 3; pass++) {
            boxH(a, b, w, h, radius);
            boxV(b, a, w, h, radius);
        }
        bmp.setPixels(a, 0, w, 0, 0, w, h);
    }

    private static void boxH(int[] src, int[] dst, int w, int h, int r) {
        int div = r * 2 + 1;
        for (int y = 0; y < h; y++) {
            int row = y * w, sa = 0, sr = 0, sg = 0, sb = 0;
            for (int i = -r; i <= r; i++) {
                int c = src[row + Math.max(0, Math.min(w - 1, i))];
                sa += c >>> 24; sr += (c >> 16) & 0xFF; sg += (c >> 8) & 0xFF; sb += c & 0xFF;
            }
            for (int x = 0; x < w; x++) {
                dst[row + x] = ((sa / div) << 24) | ((sr / div) << 16) | ((sg / div) << 8) | (sb / div);
                int out = src[row + Math.max(0, x - r)], in = src[row + Math.min(w - 1, x + r + 1)];
                sa += (in >>> 24) - (out >>> 24);
                sr += ((in >> 16) & 0xFF) - ((out >> 16) & 0xFF);
                sg += ((in >> 8) & 0xFF) - ((out >> 8) & 0xFF);
                sb += (in & 0xFF) - (out & 0xFF);
            }
        }
    }

    private static void boxV(int[] src, int[] dst, int w, int h, int r) {
        int div = r * 2 + 1;
        for (int x = 0; x < w; x++) {
            int sa = 0, sr = 0, sg = 0, sb = 0;
            for (int i = -r; i <= r; i++) {
                int c = src[Math.max(0, Math.min(h - 1, i)) * w + x];
                sa += c >>> 24; sr += (c >> 16) & 0xFF; sg += (c >> 8) & 0xFF; sb += c & 0xFF;
            }
            for (int y = 0; y < h; y++) {
                dst[y * w + x] = ((sa / div) << 24) | ((sr / div) << 16) | ((sg / div) << 8) | (sb / div);
                int out = src[Math.max(0, y - r) * w + x], in = src[Math.min(h - 1, y + r + 1) * w + x];
                sa += (in >>> 24) - (out >>> 24);
                sr += ((in >> 16) & 0xFF) - ((out >> 16) & 0xFF);
                sg += ((in >> 8) & 0xFF) - ((out >> 8) & 0xFF);
                sb += (in & 0xFF) - (out & 0xFF);
            }
        }
    }

    /**
     * Color "de marca" de un banner para su halo: media de tonos ponderada por saturación y brillo.
     * Banners grises o negros (sin color claro) devuelven el acento del tema.
     */
    static int dominant(Bitmap banner, int fallback) {
        // 32×18: a 16×9 un logo de color pequeño sobre fondo oscuro (RTVE) se diluía y caía en el color por defecto
        Bitmap s = Bitmap.createScaledBitmap(banner, 32, 18, true);
        float[] hsv = new float[3];
        double x = 0, y = 0, wsum = 0, sat = 0, val = 0;
        for (int i = 0; i < 32; i++) {
            for (int j = 0; j < 18; j++) {
                int c = s.getPixel(i, j);
                if ((c >>> 24) < 128) continue;
                Color.colorToHSV(c, hsv);
                if (hsv[2] < 0.12f) continue;   // el negro del fondo no cuenta (su tono es ruido)
                double wt = hsv[1] * hsv[1] * hsv[2];
                double rad = Math.toRadians(hsv[0]);
                x += Math.cos(rad) * wt;
                y += Math.sin(rad) * wt;
                sat += hsv[1] * wt;
                val += hsv[2] * wt;
                wsum += wt;
            }
        }
        if (s != banner) s.recycle();
        if (wsum < 12) return fallback;   // el mismo umbral de antes, para 4 veces más muestras
        float hue = (float) ((Math.toDegrees(Math.atan2(y, x)) + 360) % 360);
        float sv = (float) Math.max(0.45, Math.min(0.85, sat / wsum * 1.1));
        float vv = (float) Math.max(0.80, Math.min(1.0, val / wsum * 1.15));
        return Color.HSVToColor(new float[]{hue, sv, vv});
    }
}
