package dev.larry.inicio;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;

/**
 * La pared de la sala en el estilo Ambilight: degradado liso y profundo, más claro arriba a la izquierda
 * y hundido en negro abajo. Se pinta una vez con tramado en la CPU (en la GPU de la tele el tramado por
 * fotograma costaba ~13 ms) y luego solo se copia 1:1.
 *
 * Con «Una luz» toma la temperatura del momento del día ({@link Identidad#momento}): grafito de día,
 * cálida al anochecer, más oscura y ámbar de madrugada. Sin «Una luz» (momento -1), la de siempre.
 */
final class Pared {
    private Pared() { }

    static Bitmap pintar(int w, int h, int momento) {
        int[] c = momento == 1 ? new int[]{0xFF1A1613, 0xFF0D0B0A, 0xFF050404}
                : momento == 2 ? new int[]{0xFF130F0B, 0xFF090706, 0xFF030303}
                : new int[]{0xFF141821, 0xFF0A0C11, 0xFF040506};
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.DITHER_FLAG);
        p.setShader(new LinearGradient(0, 0, w, h, c, null, Shader.TileMode.CLAMP));
        new Canvas(b).drawRect(0, 0, w, h, p);
        return b;
    }
}
