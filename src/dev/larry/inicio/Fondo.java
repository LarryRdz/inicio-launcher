package dev.larry.inicio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

import java.nio.ByteBuffer;
import java.util.Random;

/**
 * Fondo del estilo «Una luz» (Órbita y Ambilight): pared de estuco ({@link Estuco}) con polvo en suspensión.
 * Maqueta: docs/fondo-piedra/piedra.py (sin el haz de la ventana, que Larry quitó).
 *
 * Por fotograma solo se dibuja:
 * <ol>
 * <li>la pared, 1:1 y opaca;</li>
 * <li>60 motas: un sprite gaussiano pequeño en modo ADD, con opacidad = presencia (nacen abajo y se apagan
 *     arriba) × destello × profundidad.</li>
 * </ol>
 * Sin desenfoques en vivo ni capa propia. Nada corre con Inicio oculto o tapado.
 */
final class Fondo extends View {

    private static final int COLOR_LUZ = 0xF7FBFF; // luz de día neutra-fría (0,97 · 0,985 · 1)
    private static final float PRESENCIA = 0.55f;  // opacidad de las motas a media altura (antes, la luz del haz)

    private Bitmap pared;
    private final Paint paredPaint = new Paint();
    private final Paint motaPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Bitmap sprite;
    private boolean animar = true;

    // polvo: posición inicial (0..1), profundidad, fase y ritmo de giro (destello)
    private static final int MOTAS = 60;
    private final float[] mx = new float[MOTAS], my = new float[MOTAS], mz = new float[MOTAS],
            mph = new float[MOTAS], mgiro = new float[MOTAS];
    private final RectF motaDst = new RectF();

    Fondo(Context ctx) {
        super(ctx);
        Random r = new Random(9);
        for (int i = 0; i < MOTAS; i++) {
            mx[i] = r.nextFloat();
            my[i] = r.nextFloat();
            mz[i] = (float) Math.pow(r.nextFloat(), 1.6);   // la mayoría lejos: pequeñas y lentas
            mph[i] = r.nextFloat() * 6.3f;
            mgiro[i] = 0.25f + r.nextFloat() * 0.65f;
        }
        sprite = mota();
        motaPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
        setWillNotDraw(false);
    }

    /** Sprite de una mota: gaussiana de σ = 8 px hasta 4σ, en alfa (se tiñe con el color de la luz). */
    private static Bitmap mota() {
        int n = 64;
        byte[] a = new byte[n * n];
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                float dx = x + 0.5f - n / 2f, dy = y + 0.5f - n / 2f;
                a[y * n + x] = (byte) Math.round(255 * Math.exp(-(dx * dx + dy * dy) / (2 * 8f * 8f)));
            }
        }
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ALPHA_8);
        b.copyPixelsFromBuffer(ByteBuffer.wrap(a));
        b.setHasMipMap(true);   // las lejanas se dibujan a ~11 px: sin mipmaps saldrían con dientes
        return b;
    }

    /** La pared (null: aún horneándose, o soltada para liberar memoria). */
    void set(Bitmap pared) {
        this.pared = pared;
        invalidate();
    }

    Bitmap pared() { return pared; }

    /** Sin animaciones (ajuste de Inicio) se queda quieto: pared y motas en su sitio. */
    void setAnimar(boolean a) {
        if (animar == a) return;
        animar = a;
        arrancar();
    }

    @Override
    public boolean hasOverlappingRendering() { return false; }

    @Override
    public boolean isOpaque() { return pared != null; }

    /**
     * 60 fps sincronizados con el vsync de la tele (el mismo pulso que la luz y la Órbita). Como mucho una
     * callback pendiente: parar y arrancar de nuevo no duplica el ciclo.
     */
    private boolean tickQueued;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            tickQueued = false;
            if (getVisibility() != VISIBLE || getWindowVisibility() != VISIBLE || !animar) return;   // tapado (menú): se reanuda al volver
            invalidate();
            tickQueued = true;
            postOnAnimation(this);
        }
    };

    private void arrancar() {
        if (tickQueued || !animar || getVisibility() != VISIBLE || getWindowVisibility() != VISIBLE) return;
        tickQueued = true;
        postOnAnimation(tick);
    }

    @Override
    protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        arrancar();
    }

    @Override
    protected void onVisibilityChanged(View changed, int v) {
        super.onVisibilityChanged(changed, v);
        arrancar();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (pared == null) return;   // mientras se hornea, el fondo de la ventana (color medio) hace de pared
        c.drawBitmap(pared, 0, 0, paredPaint);
        // en double: con float, tras días encendida, el tiempo pierde precisión y el movimiento va a saltitos
        double t = SystemClock.uptimeMillis() / 1000.0;
        float w = getWidth(), h = getHeight();

        // polvo (mismas fórmulas que la maqueta: pantallas por segundo, radios a 1080p)
        float escala = w / 1920f;
        for (int i = 0; i < MOTAS; i++) {
            float z = mz[i], ph = mph[i];
            double vel = 0.004 + 0.012 * z;
            float x = frac(mx[i] + 0.010 * Math.sin(t * 0.23 + ph) + 0.006 * Math.sin(t * 0.51 + ph * 2));
            float y = frac(my[i] - vel * t + 0.004 * Math.sin(t * 0.37 + ph));
            float mi = PRESENCIA * (float) Math.sin(Math.PI * y);   // nace abajo, se apaga arriba: nunca aparece de golpe
            if (mi < 0.05f) continue;
            float destello = 0.45f + 0.55f * (float) Math.pow(Math.max(0, Math.sin(t * mgiro[i] * 6.28 + ph)), 6);
            float a = 0.38f * mi * destello * (0.35f + 0.65f * (1 - Math.abs(z - 0.45f) * 1.4f));   // las muy cercanas, tenues
            int alpha = Math.min(255, Math.round(a * 255));
            if (alpha <= 0) continue;
            float px = x * w, py = y * h;
            float rr = (0.7f + 2.6f * z) * 2 * escala * 4;   // σ en píxeles × 4 = medio lado del sprite
            motaDst.set(px - rr, py - rr, px + rr, py + rr);
            motaPaint.setColor((alpha << 24) | COLOR_LUZ);
            c.drawBitmap(sprite, null, motaDst, motaPaint);
        }
    }

    private static float frac(double v) {
        return (float) (v - Math.floor(v));
    }
}
