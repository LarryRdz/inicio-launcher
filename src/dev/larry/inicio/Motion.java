package dev.larry.inicio;

import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

/**
 * Lenguaje de movimiento común: todo entra con la misma curva enfática (arranque decidido, llegada muy
 * suave) y sale con una aceleración breve. Las duraciones crecen con la distancia recorrida.
 */
final class Motion {
    private Motion() { }

    /** Entrada: desaceleración enfática (similar a «emphasized decelerate»). */
    static final Interpolator ENTER = new PathInterpolator(0.05f, 0.7f, 0.1f, 1f);
    /** Movimiento dentro de la pantalla (scroll, cápsula de selección). */
    static final Interpolator MOVE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    /** Salida: acelera y se va, sin entretenerse. */
    static final Interpolator EXIT = new PathInterpolator(0.3f, 0f, 0.8f, 0.15f);
    /** Fundidos. */
    static final Interpolator FADE = new PathInterpolator(0f, 0f, 0.2f, 1f);

    /** Intensidad de los reflejos (1 = la de antes); la fija Personalizar → Reflejos. */
    static float reflect = 0.55f;

    static final long SHORT = 160, MEDIUM = 300, LONG = 440;
    /** Retardo entre elementos de una cascada. */
    static final long STAGGER = 26;

    /** Duración proporcional a la distancia (px), entre 220 y 460 ms. */
    static long forDistance(float px, float density) {
        float dp = Math.abs(px) / density;
        return (long) Math.max(220, Math.min(460, 220 + dp * 0.55f));
    }

    static float clamp01(float v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }
}
