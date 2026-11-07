package dev.larry.inicio;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * Luz «Ambilight»: alrededor de la tarjeta con foco, tres manchas con los colores vivos de la app
 * orbitan despacio (como una lámpara de lava muy lenta) y un filo LED se pega a su borde.
 *
 * Lo caro se calcula una vez por app ({@link Glow#make}): un halo a ¼ de resolución con el borde ya
 * difuminado y una mancha de pared diminuta. Por fotograma la GPU solo escala esos bitmaps: ningún
 * desenfoque en vivo.
 */
final class Light extends View {

    /** Luz precalculada de una app para un tamaño de tarjeta. */
    static final class Glow {
        static final int GRID_W = 16, GRID_H = 9;   // zonas de «LED» alrededor del banner
        static final int HALO_SCALE = 4;            // el halo se guarda a ¼ y la GPU lo amplía (ya es borroso)

        final Bitmap halo;                          // filo LED pegado a la tarjeta
        final int[] tones;                          // los tres colores de las manchas de luz
        final float[] alphas;                       // su intensidad, igualada por luminancia percibida
        final int cw, ch, pad;

        private Glow(Bitmap halo, int[] tones, float[] alphas, int cw, int ch, int pad) {
            this.halo = halo;
            this.tones = tones;
            this.alphas = alphas;
            this.cw = cw;
            this.ch = ch;
            this.pad = pad;
        }

        /**
         * @param banner banner ya rasterizado (cualquier tamaño)
         * @param cw     ancho de la tarjeta en reposo (px)
         * @param reach  alcance del resplandor fuera de la tarjeta (px; el lienzo es mayor, ver padFor)
         * @param fallback color si el banner no tiene ningún color vivo (blanco, gris, negro)
         */
        static Glow make(Bitmap banner, int cw, int ch, int reach, int fallback) {
            float[][] e = emission(banner, fallback);
            int pad = padFor(reach);
            int[] tones = palette(banner, fallback);
            float[] alphas = new float[3];
            for (int k = 0; k < 3; k++) alphas[k] = Math.min(1, (0.55f - 0.1f * k) * BLOB_LUMA / Math.max(0.05f, luma(tones[k])));
            return new Glow(halo(e, cw, ch, reach, pad), tones, alphas, cw, ch, pad);
        }

        /**
         * Mapa de emisión: cada zona del banner emite su color solo si es vivo (un LED reproduce color,
         * no blanco ni negro). Se normaliza para que todas las apps brillen parecido, y se mezcla con el
         * color medio para que un banner oscuro con un logo de color también ilumine sus bordes.
         * @return {r, g, b} por zona, 0..1
         */
        private static float[][] emission(Bitmap banner, int fallback) {
            Bitmap s = Bitmap.createScaledBitmap(banner, GRID_W, GRID_H, true);
            int n = GRID_W * GRID_H;
            int[] px = new int[n];
            s.getPixels(px, 0, GRID_W, 0, 0, GRID_W, GRID_H);
            if (s != banner) s.recycle();
            float[] r = new float[n], g = new float[n], b = new float[n];
            float mr = 0, mg = 0, mb = 0, mw = 0, peak = 0;
            float[] hsl = new float[3];
            for (int i = 0; i < n; i++) {
                int c = px[i];
                if ((c >>> 24) < 40) continue;   // transparente: no emite
                toHsl(c, hsl);
                float sat = hsl[1], l = hsl[2];
                float k = clamp01(sat * 1.6f) * Math.max(0, 1 - Math.abs(l - 0.5f) * 1.2f);
                int out = fromHsl(hsl[0], Math.min(1, sat * 1.4f + 0.1f), 0.55f);
                r[i] = ((out >> 16) & 0xFF) / 255f * k;
                g[i] = ((out >> 8) & 0xFF) / 255f * k;
                b[i] = (out & 0xFF) / 255f * k;
                mr += r[i] * k; mg += g[i] * k; mb += b[i] * k; mw += k;
                peak = Math.max(peak, Math.max(r[i], Math.max(g[i], b[i])));
            }
            if (peak < 0.06f || mw < 0.01f) {
                // sin color vivo: luz neutra y suave del color de reserva
                float fr = ((fallback >> 16) & 0xFF) / 255f * 0.45f, fg = ((fallback >> 8) & 0xFF) / 255f * 0.45f, fb = (fallback & 0xFF) / 255f * 0.45f;
                for (int i = 0; i < n; i++) { r[i] = fr; g[i] = fg; b[i] = fb; }
                return new float[][]{r, g, b};
            }
            mr /= mw; mg /= mw; mb /= mw;
            float mpeak = Math.max(mr, Math.max(mg, mb));
            float ms = mpeak > 0 ? 0.95f / mpeak : 0;
            float ps = 0.95f / peak;
            // las zonas que no emiten (blanco, negro) toman el color medio, algo más bajo: así un banner
            // blanco o negro con logo de color ilumina todo su borde con el color de la marca
            for (int i = 0; i < n; i++) {
                float own = Math.max(r[i], Math.max(g[i], b[i])) * ps;
                float mix = 0.35f + 0.45f * (1 - clamp01(own));
                r[i] = clamp01((1 - mix) * r[i] * ps + mix * mr * ms);
                g[i] = clamp01((1 - mix) * g[i] * ps + mix * mg * ms);
                b[i] = clamp01((1 - mix) * b[i] * ps + mix * mb * ms);
            }
            return equalize(r, g, b);
        }

        /** Brillo percibido de todas las luces: el mismo para cada app (el naranja no deslumbra más que el rojo). */
        static final float TARGET_LUMA = 0.2f;

        /**
         * Escala la emisión para que su luminancia percibida media (Rec. 709) sea {@link #TARGET_LUMA}.
         * Si un color no puede llegar sin saturarse (un rojo puro es oscuro para el ojo), se acerca
         * al blanco lo justo, conservando el tono.
         */
        private static float[][] equalize(float[] r, float[] g, float[] b) {
            int n = r.length;
            for (int iter = 0; iter < 3; iter++) {
                float l = 0;
                for (int i = 0; i < n; i++) l += 0.2126f * r[i] + 0.7152f * g[i] + 0.0722f * b[i];
                l /= n;
                if (l < 1e-4f) break;
                float k = TARGET_LUMA / l;
                if (Math.abs(k - 1) < 0.02f) break;
                for (int i = 0; i < n; i++) {
                    float nr = r[i] * k, ng = g[i] * k, nb = b[i] * k, over = Math.max(nr, Math.max(ng, nb)) - 1;
                    if (over > 0) {   // lo que no cabe en el canal se reparte como blanco
                        nr = Math.min(1, nr) + over * 0.5f; ng = Math.min(1, ng) + over * 0.5f; nb = Math.min(1, nb) + over * 0.5f;
                    }
                    r[i] = clamp01(nr); g[i] = clamp01(ng); b[i] = clamp01(nb);
                }
            }
            return new float[][]{r, g, b};
        }

        /** Muestra bilineal del mapa de emisión en coordenadas de zona (0..GRID-1). */
        private static void sample(float[][] e, float gx, float gy, float[] out) {
            gx = Math.max(0, Math.min(GRID_W - 1, gx));
            gy = Math.max(0, Math.min(GRID_H - 1, gy));
            int x0 = (int) gx, y0 = (int) gy, x1 = Math.min(GRID_W - 1, x0 + 1), y1 = Math.min(GRID_H - 1, y0 + 1);
            float fx = gx - x0, fy = gy - y0;
            for (int c = 0; c < 3; c++) {
                float[] a = e[c];
                float top = a[y0 * GRID_W + x0] * (1 - fx) + a[y0 * GRID_W + x1] * fx;
                float bot = a[y1 * GRID_W + x0] * (1 - fx) + a[y1 * GRID_W + x1] * fx;
                out[c] = top * (1 - fy) + bot * fy;
            }
        }

        /**
         * Halo: cada punto de alrededor toma el color del punto más cercano del borde de la tarjeta (así
         * funciona un Ambilight: cada LED proyecta su zona hacia fuera) y se apaga con la distancia.
         */
        /** Margen del lienzo del halo para un alcance dado: ahí el resplandor ya vale ~0 (no se corta). */
        static int padFor(int reach) { return Math.round(reach * 2.8f); }

        /**
         * Halo de dos capas: un filo pegado al borde (redondeado, como los LED contra la pared) y un
         * resplandor elíptico amplio. El lienzo es tan grande que el resplandor se apaga del todo dentro
         * de él: no hay recuadro ni aristas.
         */
        private static Bitmap halo(float[][] e, int cw, int ch, int reach, int pad) {
            int k = HALO_SCALE, w = Math.max(8, (cw + 2 * pad) / k), h = Math.max(8, (ch + 2 * pad) / k);
            float l = pad / (float) k, t = pad / (float) k, rr = l + cw / (float) k, bb = t + ch / (float) k;
            float tailS = reach / (float) k, coreS = tailS * 0.3f;
            float[] pr = new float[w * h], pg = new float[w * h], pb = new float[w * h], pa = new float[w * h];
            float[] col = new float[3];
            float mx = (l + rr) / 2, my = (t + bb) / 2, hx = (rr - l) / 2, hy = (bb - t) / 2;
            float ex = hx * 1.1f, ey = hy * 1.4f, em = (ex + ey) / 2;   // elipse que envuelve la tarjeta
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    float cx = Math.max(l, Math.min(rr, x + 0.5f)), cy = Math.max(t, Math.min(bb, y + 0.5f));
                    float qx = Math.abs(x + 0.5f - mx), qy = Math.abs(y + 0.5f - my);
                    float core = roundRect(qx, qy, hx, hy, hy * 0.6f) / coreS;
                    float el = (float) Math.sqrt((qx / ex) * (qx / ex) + (qy / ey) * (qy / ey));
                    float tail = Math.max(0, el - 1) * em / tailS;
                    float a = 0.45f * (float) Math.exp(-core * core) + 0.55f * (float) Math.exp(-tail * tail);
                    sample(e, (cx - l) / (rr - l) * GRID_W - 0.5f, (cy - t) / (bb - t) * GRID_H - 0.5f, col);
                    int i = y * w + x;
                    // premultiplicado: el desenfoque no oscurece los bordes
                    pr[i] = col[0] * a; pg[i] = col[1] * a; pb[i] = col[2] * a; pa[i] = a;
                }
            }
            int rad = Math.max(2, Math.round(coreS * 0.5f));
            for (int pass = 0; pass < 2; pass++) {
                blur(pr, w, h, rad); blur(pg, w, h, rad); blur(pb, w, h, rad); blur(pa, w, h, rad);
            }
            // seguro: los últimos píxeles a cero exacto (el resplandor ya llega casi nulo)
            float edge = pad / (float) k * 0.2f;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    float m = Math.min(Math.min(x + 0.5f, w - x - 0.5f), Math.min(y + 0.5f, h - y - 0.5f));
                    float f = smooth(m / edge);
                    int i = y * w + x;
                    pr[i] *= f; pg[i] *= f; pb[i] *= f; pa[i] *= f;
                }
            }
            return toBitmap(pr, pg, pb, pa, w, h);
        }

        /** Distancia de un punto (relativo al centro, en valor absoluto) a un rectángulo de esquinas redondeadas. */
        private static float roundRect(float qx, float qy, float hx, float hy, float rad) {
            rad = Math.min(rad, Math.min(hx, hy));
            float ax = Math.max(0, qx - (hx - rad)), ay = Math.max(0, qy - (hy - rad));
            return Math.max(0, (float) Math.sqrt(ax * ax + ay * ay) - rad);
        }

        /** Luminancia percibida de referencia de las manchas: iguala el brillo entre apps. */
        static final float BLOB_LUMA = 0.44f;

        static float luma(int c) {
            return (0.2126f * ((c >> 16) & 0xFF) + 0.7152f * ((c >> 8) & 0xFF) + 0.0722f * (c & 0xFF)) / 255f;
        }

        /**
         * Tres tonos para las manchas, solo de los colores vivos del banner (el blanco y el negro no dan
         * luz): el tono dominante (media circular), uno más profundo y otro algo desplazado.
         */
        private static int[] palette(Bitmap banner, int fallback) {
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
            float h0, sat;
            if (n < 6) {
                toHsl(fallback, hsl);
                h0 = hsl[0]; sat = 0.25f;
            } else {
                h0 = (float) ((Math.atan2(sy, sx) / (2 * Math.PI) + 1) % 1);
                sat = 0.85f;
            }
            return new int[]{fromHsl(h0, sat, 0.5f), fromHsl((h0 + 0.96f) % 1, Math.min(1, sat * 1.06f), 0.36f),
                    fromHsl((h0 + 0.06f) % 1, sat * 0.88f, 0.58f)};
        }

        private static Bitmap toBitmap(float[] pr, float[] pg, float[] pb, float[] pa, int w, int h) {
            int[] out = new int[w * h];
            for (int i = 0; i < out.length; i++) {
                float a = clamp01(pa[i]);
                if (a < 1f / 255) continue;
                // setPixels quiere color sin premultiplicar
                int r = (int) (clamp01(pr[i] / a) * 255), g = (int) (clamp01(pg[i] / a) * 255), b = (int) (clamp01(pb[i] / a) * 255);
                out[i] = ((int) (a * 255) << 24) | (r << 16) | (g << 8) | b;
            }
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            bmp.setPixels(out, 0, w, 0, 0, w, h);
            return bmp;
        }

        /** Desenfoque de caja separable (dos pasadas ≈ gaussiano). */
        private static void blur(float[] a, int w, int h, int r) {
            float[] tmp = new float[Math.max(w, h)];
            float inv = 1f / (2 * r + 1);
            for (int y = 0; y < h; y++) {
                float s = 0;
                for (int x = -r; x <= r; x++) s += a[y * w + Math.max(0, Math.min(w - 1, x))];
                for (int x = 0; x < w; x++) {
                    tmp[x] = s * inv;
                    s += a[y * w + Math.min(w - 1, x + r + 1)] - a[y * w + Math.max(0, x - r)];
                }
                System.arraycopy(tmp, 0, a, y * w, w);
            }
            for (int x = 0; x < w; x++) {
                float s = 0;
                for (int y = -r; y <= r; y++) s += a[Math.max(0, Math.min(h - 1, y)) * w + x];
                for (int y = 0; y < h; y++) {
                    tmp[y] = s * inv;
                    s += a[Math.min(h - 1, y + r + 1) * w + x] - a[Math.max(0, y - r) * w + x];
                }
                for (int y = 0; y < h; y++) a[y * w + x] = tmp[y];
            }
        }

        private static float smooth(float x) { x = clamp01(x); return x * x * (3 - 2 * x); }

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

    // ------------------------------------------------------------------ vista

    private final float d;
    private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG);
    // manchas de luz: degradado radial gaussiano (posición y tamaño por matriz, color por filtro), uno
    // por mancha (el dibujo graba el sombreador tal como está: no se puede compartir entre manchas)
    private static final int BLOBS = 3;
    private final Paint[] blobPaint = new Paint[BLOBS];
    private final android.graphics.RadialGradient[] blobShader = new android.graphics.RadialGradient[BLOBS];
    private final int[] blobFilterColor = new int[BLOBS];
    private final android.graphics.Matrix blobM = new android.graphics.Matrix();
    /** Una vuelta de las manchas alrededor de la tarjeta (ms): movimiento lento, de lámpara de lava. */
    private static final long ORBIT_MS = 18000;
    private final RectF r = new RectF();

    // luz que se va (prev) y la que llega (cur); se deslizan juntas de una tarjeta a otra
    private Glow prev, cur;
    private float px, py, cx, cy;           // centro de la tarjeta (de donde viene la luz y adonde va)
    private float t = 1;                    // 0..1 del cambio prev → cur
    private float level;                    // intensidad global (0 apagada, 1 con foco en una tarjeta)
    private float flare;                    // destello al abrir una app
    private ValueAnimator move, fade, flareAnim;
    private float orbit;                    // ángulo de la órbita de las manchas

    Light(Context ctx) {
        super(ctx);
        d = ctx.getResources().getDisplayMetrics().density;
        for (int k = 0; k < BLOBS; k++) {
            // gaussiana con el borde a 2,6 σ: llega a cero sin que se note dónde acaba
            float[] pos = new float[9];
            int[] col = new int[9];
            for (int i = 0; i < 9; i++) {
                pos[i] = i / 8f;
                double z = pos[i] * 2.6;
                col[i] = (Math.round(255 * (float) Math.exp(-z * z / 2) * (i == 8 ? 0 : 1)) << 24) | 0xFFFFFF;
            }
            blobShader[k] = new android.graphics.RadialGradient(0, 0, 1, col, pos, android.graphics.Shader.TileMode.CLAMP);
            blobPaint[k] = new Paint();
            blobPaint[k].setShader(blobShader[k]);
            blobPaint[k].setBlendMode(android.graphics.BlendMode.SCREEN);   // la luz se suma, nunca tapa
        }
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
            prev = t < 0.5f && prev != null ? prev : cur;
            px = ox; py = oy;
            cur = g;
            cx = x; cy = y;
            t = 0;
            move = ValueAnimator.ofFloat(0, 1);
            move.setDuration(520);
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

    float level() { return level; }

    /** Al abrir una app: la luz de la pared crece y se intensifica, como si la app «encendiera» la sala. */
    void flare() {
        if (flareAnim != null) flareAnim.cancel();
        flareAnim = ValueAnimator.ofFloat(0, 1);
        flareAnim.setDuration(320);
        flareAnim.setInterpolator(Motion.ENTER);
        flareAnim.addUpdateListener(a -> { flare = (float) a.getAnimatedValue(); invalidate(); });
        flareAnim.start();
    }

    /** Deja la luz en reposo (al volver a Inicio). */
    void resetFlare() {
        if (flareAnim != null) flareAnim.cancel();
        flare = 0;
        invalidate();
    }

    /**
     * Órbita de las manchas: a 20 fotogramas por segundo (se mueven ~3 px por paso en manchas enormes y
     * difusas: no se distinguen los pasos y cuesta un tercio). Solo con Inicio a la vista.
     */
    private final Runnable breathe = new Runnable() {
        @Override public void run() {
            orbit = (float) (2 * Math.PI * (android.os.SystemClock.uptimeMillis() % ORBIT_MS) / ORBIT_MS);
            if (level > 0.005f) invalidate();
            postDelayed(this, 50);
        }
    };

    @Override
    protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        removeCallbacks(breathe);
        if (v == VISIBLE) post(breathe);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (level < 0.005f || cur == null) return;
        float e = ease(t);
        float x = mix(px, cx, e), y = mix(py, cy, e);
        boolean mixing = prev != null && t < 1;
        drawBlobs(c, mixing ? prev : cur, cur, mixing ? t : 1, x, y);
        if (Identidad.activa && flare > 0.001f) drawWave(c, cur, x, y);
        if (mixing) {
            drawGlow(c, prev, x, y, level * (1 - t));
            drawGlow(c, cur, x, y, level * t);
        } else {
            drawGlow(c, cur, x, y, level);
        }
    }

    /**
     * Manchas de luz: tres colores vivos de la app que orbitan despacio alrededor de la tarjeta, como una
     * lámpara de lava muy lenta. Al cambiar de app, los colores se funden mientras la luz viaja.
     */
    private void drawBlobs(Canvas c, Glow from, Glow to, float t, float x, float y) {
        float ch = to.ch, cw = to.cw;
        for (int k = 0; k < BLOBS; k++) {
            float a = level * Math.min(1, (from.alphas[k] + (to.alphas[k] - from.alphas[k]) * t) * (1 + 0.8f * flare));
            if (Identidad.activa) a *= 0.9f + 0.1f * Identidad.respira(android.os.SystemClock.uptimeMillis());   // late con el resto
            if (a < 0.004f) continue;
            int color = Theme.lerp(from.tones[k], to.tones[k], t) | 0xFF000000;
            double ang = orbit + k * 2.094;
            float bx = x + (float) Math.cos(ang) * cw * 0.55f, by = y + (float) Math.sin(ang) * ch * 0.45f - d * 10;
            // radio del degradado = 2,6 σ; σ como en el prototipo (1,55 → 1,15 × alto de tarjeta)
            float rad = ch * (1.55f - 0.2f * k) * 2.6f * 0.62f * (1 + 0.45f * flare);
            blobM.setScale(rad, rad * 0.87f);
            blobM.postTranslate(bx, by);
            blobShader[k].setLocalMatrix(blobM);
            if (color != blobFilterColor[k]) {
                blobPaint[k].setColorFilter(new android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN));
                blobFilterColor[k] = color;
            }
            blobPaint[k].setAlpha((int) (255 * a));
            // solo la parte que cae en pantalla
            c.drawRect(Math.max(0, bx - rad), Math.max(0, by - rad * 0.87f), Math.min(getWidth(), bx + rad), Math.min(getHeight(), by + rad * 0.87f), blobPaint[k]);
        }
    }

    // «Una luz»: al abrir una app, su luz se expande como una ola y «enciende la sala» de su color
    private Paint wavePaint;
    private android.graphics.RadialGradient waveShader;
    private int waveColor;

    private void drawWave(Canvas c, Glow g, float x, float y) {
        if (wavePaint == null) {
            waveShader = new android.graphics.RadialGradient(0, 0, 1, new int[]{0xFFFFFFFF, 0xB3FFFFFF, 0x00FFFFFF},
                    new float[]{0, 0.55f, 1}, android.graphics.Shader.TileMode.CLAMP);
            wavePaint = new Paint();
            wavePaint.setShader(waveShader);
            wavePaint.setBlendMode(android.graphics.BlendMode.SCREEN);
        }
        int color = g.tones[0] | 0xFF000000;
        if (color != waveColor) {
            wavePaint.setColorFilter(new android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN));
            waveColor = color;
        }
        float diag = (float) Math.hypot(getWidth(), getHeight());
        float rad = diag * (0.15f + 0.95f * flare);
        blobM.setScale(rad, rad);
        blobM.postTranslate(x, y);
        waveShader.setLocalMatrix(blobM);
        wavePaint.setAlpha((int) (255 * 0.55f * (float) Math.sin(Math.PI * Math.min(1, flare * 1.1f))));
        c.drawRect(0, 0, getWidth(), getHeight(), wavePaint);
    }

    private void drawGlow(Canvas c, Glow g, float x, float y, float a) {
        if (a < 0.004f) return;
        // halo alrededor de la tarjeta (a la escala de la tarjeta con foco)
        float s = Card.FOCUS_SCALE * (1 + 0.12f * flare);
        float hw = (g.cw + 2 * g.pad) * s, hh = (g.ch + 2 * g.pad) * s;
        r.set(x - hw / 2, y - hh / 2, x + hw / 2, y + hh / 2);
        bmp.setAlpha((int) (255 * Math.min(1, a * 0.95f * (1 - 0.3f * flare))));
        c.drawBitmap(g.halo, null, r, bmp);
    }

    private static float ease(float t) { return Motion.MOVE.getInterpolation(clamp01(t)); }

    private static float mix(float a, float b, float t) { return a + (b - a) * t; }

    static float clamp01(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }
}
