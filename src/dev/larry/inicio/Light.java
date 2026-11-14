package dev.larry.inicio;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/**
 * Luz de la tarjeta con foco: una sola mancha suave del color dominante de la app, centrada en la
 * tarjeta. Sin órbita ni filo: al cambiar de app, la mancha se desliza y el color se funde.
 */
final class Light extends View {

    /** Intensidad máxima de la mancha, y hasta dónde llega (en múltiplos del lado mayor de la tarjeta). */
    private static final float GLOW_ALPHA = 0.34f, GLOW_REACH = 1.1f;

    /** Color precalculado de una app para un tamaño de tarjeta. */
    static final class Glow {
        int tone;   // color dominante de la app (0xAARRGGBB)
        int cw, ch;   // solo cambian en «mix», la mezcla que se está viendo a mitad de un cambio

        private Glow(int tone, int cw, int ch) {
            this.tone = tone;
            this.cw = cw;
            this.ch = ch;
        }

        /**
         * @param banner   banner ya rasterizado (cualquier tamaño)
         * @param cw       ancho de la tarjeta en reposo (px)
         * @param fallback color si el banner no tiene ningún color vivo (blanco, gris, negro)
         */
        static Glow make(Bitmap banner, int cw, int ch, int fallback) {
            return new Glow(palette(banner, fallback), cw, ch);
        }

        static float luma(int c) {
            return (0.2126f * ((c >> 16) & 0xFF) + 0.7152f * ((c >> 8) & 0xFF) + 0.0722f * (c & 0xFF)) / 255f;
        }

        /**
         * Color dominante de los colores vivos del banner (el blanco y el negro no dan luz): media circular
         * del matiz, con saturación y brillo fijos para que todas las apps brillen parecido.
         */
        private static int palette(Bitmap banner, int fallback) {
            Bitmap s = Bitmap.createScaledBitmap(banner, 48, 27, true);
            int[] px = new int[48 * 27];
            s.getPixels(px, 0, 48, 0, 0, 48, 27);
            if (s != banner) s.recycle();
            float[] hsl = new float[3];
            double sx = 0, sy = 0, ss = 0;
            int n = 0;
            for (int c : px) {
                if ((c >>> 24) < 40) continue;
                toHsl(c, hsl);
                if (hsl[1] > 0.35f && hsl[2] > 0.18f && hsl[2] < 0.82f) {
                    double a = hsl[0] * 2 * Math.PI;
                    sx += Math.cos(a); sy += Math.sin(a); ss += hsl[1]; n++;
                }
            }
            if (n < 6) {
                toHsl(fallback, hsl);
                return fromHsl(hsl[0], 0.25f, 0.5f);
            }
            float h0 = (float) ((Math.atan2(sy, sx) / (2 * Math.PI) + 1) % 1);
            return fromHsl(h0, 0.85f, 0.5f);
        }

        private static void toHsl(int c, float[] out) {
            float r = ((c >> 16) & 0xFF) / 255f, g = ((c >> 8) & 0xFF) / 255f, b = (c & 0xFF) / 255f;
            float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), l = (max + min) / 2, d = max - min;
            float h = 0, s = 0;
            if (d > 1e-4f) {
                s = d / (1 - Math.abs(2 * l - 1));
                if (max == r) h = ((g - b) / d + (g < b ? 6 : 0)) / 6;
                else if (max == g) h = ((b - r) / d + 2) / 6;
                else h = ((r - g) / d + 4) / 6;
            }
            out[0] = h; out[1] = clamp01(s); out[2] = l;
        }

        private static int fromHsl(float h, float s, float l) {
            float q = l < 0.5f ? l * (1 + s) : l + s - l * s, p = 2 * l - q;
            int r = (int) (255 * hue(p, q, h + 1f / 3)), g = (int) (255 * hue(p, q, h)), b = (int) (255 * hue(p, q, h - 1f / 3));
            return 0xFF000000 | (r << 16) | (g << 8) | b;
        }

        private static float hue(float p, float q, float t) {
            if (t < 0) t += 1;
            if (t > 1) t -= 1;
            if (t < 1f / 6) return p + (q - p) * 6 * t;
            if (t < 1f / 2) return q;
            if (t < 2f / 3) return p + (q - p) * (2f / 3 - t) * 6;
            return p;
        }
    }

    private final Paint paint = new Paint();
    private final RadialGradient shader;
    private final android.graphics.Matrix m = new android.graphics.Matrix();
    private int filterColor;

    // la mancha que se va (prev) y la que llega (cur); se deslizan juntas de una tarjeta a otra
    private Glow prev, cur;
    private final Glow mix = new Glow(0, 0, 0);   // lo que se ve a mitad de un cambio, cuando llega otro
    private float px, py, cx, cy;   // centro de la tarjeta (de donde viene la luz y adonde va)
    private float t = 1;            // 0..1 del cambio prev → cur
    private float level;            // intensidad global (0 apagada, 1 con foco en una tarjeta)
    private ValueAnimator move, fade;

    Light(Context ctx) {
        super(ctx);
        // gaussiana con el borde a 2,6 σ: llega a cero sin que se note dónde acaba
        int[] col = new int[9];
        float[] pos = new float[9];
        for (int i = 0; i < 9; i++) {
            pos[i] = i / 8f;
            double z = pos[i] * 2.6;
            col[i] = (Math.round(255 * (float) Math.exp(-z * z / 2) * (i == 8 ? 0 : 1)) << 24) | 0xFFFFFF;
        }
        shader = new RadialGradient(0, 0, 1, col, pos, Shader.TileMode.CLAMP);
        paint.setShader(shader);
        // la luz se suma, nunca tapa (setBlendMode es de API 29; minSdk es 26)
        if (android.os.Build.VERSION.SDK_INT >= 29) paint.setBlendMode(android.graphics.BlendMode.SCREEN);
        else paint.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SCREEN));
        setWillNotDraw(false);
    }

    /** No hace falta capa para los fundidos: cada elemento lleva su propia transparencia. */
    @Override
    public boolean hasOverlappingRendering() { return false; }

    /**
     * Lleva la luz a una tarjeta.
     * @param x      centro de la tarjeta (px, coordenadas de esta vista)
     * @param y      centro de la tarjeta
     */
    void to(Glow g, float x, float y, boolean animate) {
        if (move != null) move.cancel();
        if (cur == null || !animate) {
            prev = null;
            cur = g;
            cx = px = x; cy = py = y;
            t = 1;
            invalidate();
        } else {
            // la luz que se va sale desde donde esté ahora mismo (por si llega a mitad de un cambio)
            float ox = mix(px, cx, ease(t)), oy = mix(py, cy, ease(t));
            // la que se va es la mezcla que se está viendo (no prev ni cur): el color no salta
            if (prev != null && t < 1) {
                mix.tone = Theme.lerp(prev.tone, cur.tone, t);
                mix.cw = cur.cw;
                mix.ch = cur.ch;
                prev = mix;
            } else {
                prev = cur;
            }
            px = ox; py = oy;
            cur = g;
            cx = x; cy = y;
            t = 0;
            move = ValueAnimator.ofFloat(0, 1);
            move.setDuration(700);
            move.setInterpolator(null);   // la curva se aplica a mano: posición con MOVE, colores lineales
            move.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
            move.start();
        }
        setLevel(1, animate);
    }

    /** Intensidad global: 1 con foco en una tarjeta, más baja con el foco en la cabecera. */
    void setLevel(float target, boolean animate) {
        if (fade != null) fade.cancel();
        if (!animate) { level = target; invalidate(); return; }
        if (Math.abs(level - target) < 0.001f) return;
        fade = ValueAnimator.ofFloat(level, target);
        fade.setDuration(target > level ? 420 : 300);
        fade.setInterpolator(Motion.FADE);
        fade.addUpdateListener(a -> { level = (float) a.getAnimatedValue(); invalidate(); });
        fade.start();
    }

    /** Deja la luz en reposo (al volver a Inicio). */
    void reset() {
        level = 0;
        invalidate();
    }

    /**
     * Respiración de la intensidad a 60 fps, sincronizada con el vsync (la curva la marca
     * {@link Identidad#respira}). Solo mientras haya luz a la vista. Como mucho una callback pendiente.
     */
    private boolean breathing, breatheQueued;

    private final Runnable breathe = new Runnable() {
        @Override public void run() {
            breatheQueued = false;
            if (!breathing) return;
            // la respiración solo cambia la opacidad, que va en pasos de 1/255: se repinta cuando cambia
            // (~2 veces por segundo), no en cada fotograma; el resultado en pantalla es idéntico
            if (level > 0.005f && glowAlpha() != drawnAlpha) invalidate();
            breatheQueued = true;
            postOnAnimation(this);
        }
    };

    @Override
    protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        breathing = v == VISIBLE;
        if (breathing && !breatheQueued) { breatheQueued = true; postOnAnimation(breathe); }
    }

    @Override
    protected void onDraw(Canvas c) {
        drawnAlpha = glowAlpha();
        if (level < 0.005f || cur == null) return;
        float e = ease(t);
        float x = mix(px, cx, e), y = mix(py, cy, e);
        boolean mixing = prev != null && t < 1;
        drawGlow(c, mixing ? prev : cur, cur, mixing ? t : 1, x, y);
    }

    /** Opacidad con que se pinta la mancha ahora mismo (0: no se ve). La respiración solo cambia esto. */
    private int glowAlpha() {
        float a = level * GLOW_ALPHA;
        if (Identidad.activa) a *= 0.9f + 0.1f * Identidad.respira(android.os.SystemClock.uptimeMillis());
        return a < 0.004f ? 0 : (int) (255 * Math.min(1, a));
    }

    private int drawnAlpha = -1;   // la última opacidad pintada

    private void drawGlow(Canvas c, Glow from, Glow to, float t, float x, float y) {
        int alpha = drawnAlpha;
        if (alpha <= 0) return;
        int color = Theme.lerp(from.tone, to.tone, t) | 0xFF000000;
        float rad = Math.max(to.cw, to.ch) * GLOW_REACH;
        m.setScale(rad, rad * 0.62f);
        m.postTranslate(x, y);
        shader.setLocalMatrix(m);
        if (color != filterColor) {
            paint.setColorFilter(new android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN));
            filterColor = color;
        }
        paint.setAlpha(alpha);
        // solo la parte que cae en pantalla
        c.drawRect(Math.max(0, x - rad), Math.max(0, y - rad * 0.62f), Math.min(getWidth(), x + rad), Math.min(getHeight(), y + rad * 0.62f), paint);
    }

    private static float ease(float t) { return Motion.MOVE.getInterpolation(clamp01(t)); }

    private static float mix(float a, float b, float t) { return a + (b - a) * t; }

    static float clamp01(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }
}
