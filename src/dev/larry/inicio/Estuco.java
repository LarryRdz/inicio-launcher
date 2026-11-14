package dev.larry.inicio;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.zip.GZIPInputStream;

/**
 * La pared de estuco veneciano del estilo «Una luz» (maqueta aprobada: docs/fondo-piedra/piedra.py, tipo
 * «estuco») y la máscara del haz de luz de la ventana.
 *
 * La pared sale de la propia maqueta: docs/fondo-piedra/exportar.py guarda el estuco con su viñeteado a ¼ de
 * resolución (todo es baja frecuencia: 0,09 LSB de diferencia media al reescalarlo) en res/raw. Aquí se
 * reescala en bicúbica a la pantalla, se tiñe en frío (r 0,93 · g 1 · b 1,08: nunca amarillo) y se trama
 * con ½ LSB aleatorio en ARGB_8888 (en RGB_565 los grises oscuros harían bandas). Se hace una vez en un hilo
 * aparte y se guarda en caché en disco; cargarla luego cuesta unas decenas de milisegundos.
 */
final class Estuco {
    private Estuco() { }

    /** Sube al cambiar el horneado: invalida la caché de disco vieja. */
    static final String VERSION = "estuco-v1";

    private static final int QW = 480, QH = 270;      // pared guardada a ¼
    static final int LW = 960, LH = 540;              // máscara de luz a ½
    private static final float[] FRIO = {0.93f, 1f, 1.08f};

    /** Color medio de la pared: lo que se ve el instante en que aún se hornea por primera vez. */
    static final int MEDIO = 0xFF1F2124;

    static File archivo(Context c, int w, int h) {
        return new File(c.getCacheDir(), "fondo-" + VERSION + "-" + w + "x" + h + ".8888");
    }

    /** La pared guardada en disco, o null si no existe (o es de otro tamaño). */
    static Bitmap cargar(File f, int w, int h) {
        long bytes = (long) w * h * 4;
        if (!f.isFile() || f.length() != bytes) return null;
        try (FileInputStream in = new FileInputStream(f); FileChannel ch = in.getChannel()) {
            // mapeada: los 8 MB van directos del archivo al bitmap, sin pasar por el montón de Java
            ByteBuffer buf = ch.map(FileChannel.MapMode.READ_ONLY, 0, bytes);
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            b.copyPixelsFromBuffer(buf);
            b.setHasAlpha(false);
            return b;
        } catch (Exception e) {
            return null;
        }
    }

    static void guardar(File f, Bitmap b) {
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp); FileChannel ch = out.getChannel()) {
            ByteBuffer buf = ByteBuffer.allocateDirect(b.getByteCount());
            b.copyPixelsToBuffer(buf);
            buf.flip();
            while (buf.hasRemaining()) ch.write(buf);
        } catch (Exception e) {
            tmp.delete();
            return;
        }
        if (!tmp.renameTo(f)) { tmp.delete(); return; }
        // solo se conserva el fondo vigente (los fondo-* de otras versiones o estilos se borran)
        File[] old = f.getParentFile().listFiles((dir, n) -> n.startsWith("fondo-") && !n.equals(f.getName()));
        if (old != null) for (File o : old) o.delete();
    }

    /** Hornea la pared a w×h (cientos de milisegundos: siempre fuera del hilo principal). */
    static Bitmap hornear(Resources res, int w, int h) throws IOException {
        float[] q = new float[QW * QH];
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(res.openRawResource(R.raw.estuco_pared), 1 << 16))) {
            byte[] raw = new byte[QW * QH * 2];
            in.readFully(raw);
            for (int i = 0; i < q.length; i++) q[i] = (((raw[2 * i] & 0xFF) << 8) | (raw[2 * i + 1] & 0xFF)) / 65535f;
        }
        // bicúbica separable (Catmull-Rom, centros de píxel alineados, como la de PIL): primero en x
        int[] ix = new int[w * 4];
        float[] wx = new float[w * 4];
        pesos(QW, w, ix, wx);
        float[] fila = new float[QH * w];
        for (int y = 0; y < QH; y++) {
            int o = y * QW, d = y * w;
            for (int x = 0; x < w; x++) {
                int k = x * 4;
                fila[d + x] = q[o + ix[k]] * wx[k] + q[o + ix[k + 1]] * wx[k + 1]
                        + q[o + ix[k + 2]] * wx[k + 2] + q[o + ix[k + 3]] * wx[k + 3];
            }
        }
        int[] iy = new int[h * 4];
        float[] wy = new float[h * 4];
        pesos(QH, h, iy, wy);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        int[] px = new int[w];
        int s = 0x2545F491;   // xorshift: el tramado (½ LSB aleatorio por canal, como a_img de la maqueta)
        for (int y = 0; y < h; y++) {
            int k = y * 4;
            int r0 = iy[k] * w, r1 = iy[k + 1] * w, r2 = iy[k + 2] * w, r3 = iy[k + 3] * w;
            float w0 = wy[k], w1 = wy[k + 1], w2 = wy[k + 2], w3 = wy[k + 3];
            for (int x = 0; x < w; x++) {
                float v = (fila[r0 + x] * w0 + fila[r1 + x] * w1 + fila[r2 + x] * w2 + fila[r3 + x] * w3) * 255f;
                s ^= s << 13; s ^= s >>> 17; s ^= s << 5;
                int r = canal(v * FRIO[0], s & 0xFF);
                int g = canal(v * FRIO[1], (s >>> 8) & 0xFF);
                int bl = canal(v * FRIO[2], (s >>> 16) & 0xFF);
                px[x] = 0xFF000000 | (r << 16) | (g << 8) | bl;
            }
            b.setPixels(px, 0, w, 0, y, w, 1);
        }
        b.setHasAlpha(false);
        return b;
    }

    private static int canal(float v, int ruido) {
        int c = (int) (v + ruido / 256f);   // suelo de v + U[0,1): redondeo estocástico
        return c < 0 ? 0 : c > 255 ? 255 : c;
    }

    /** Índices y pesos Catmull-Rom (a = -0,5) para reescalar n muestras a m. */
    private static void pesos(int n, int m, int[] idx, float[] wt) {
        float sc = n / (float) m;
        for (int i = 0; i < m; i++) {
            float c = (i + 0.5f) * sc - 0.5f;
            int c0 = (int) Math.floor(c);
            float t = c - c0;
            float[] p = {cubica(1 + t), cubica(t), cubica(1 - t), cubica(2 - t)};
            for (int j = 0; j < 4; j++) {
                idx[i * 4 + j] = Math.max(0, Math.min(n - 1, c0 - 1 + j));
                wt[i * 4 + j] = p[j];
            }
        }
    }

    private static float cubica(float x) {
        x = Math.abs(x);
        if (x < 1) return (1.5f * x - 2.5f) * x * x + 1;
        if (x < 2) return ((-0.5f * x + 2.5f) * x - 4) * x + 2;
        return 0;
    }

    /** La máscara del haz de luz (960×540, un byte por píxel): estática, solo se traslada al dibujarla. */
    static byte[] luz(Resources res) {
        byte[] m = new byte[LW * LH];
        try (InputStream raw = res.openRawResource(R.raw.estuco_luz);
             DataInputStream in = new DataInputStream(new GZIPInputStream(raw, 1 << 16))) {
            in.readFully(m);
            return m;
        } catch (IOException e) {
            return null;
        }
    }
}
