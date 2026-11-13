package dev.larry.inicio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/**
 * Fondo animado del estilo Ambilight, muy lento y apagado para no cansar. Tres variantes que se
 * turnan cada vez que se vuelve a Inicio ({@link #siguiente}):
 * Niebla (tres nubes de color que derivan), Marea (una franja de luz que cruza) y Polvo (motas que suben).
 * Solo se mueven degradados ya hechos (sin desenfoques en vivo) y nada corre con Inicio oculto.
 */
final class Fondo extends View {

    static final int NIEBLA = 0, MAREA = 1, POLVO = 2, VARIANTES = 3;

    /** Variante actual; vive lo que el proceso (al volver a Inicio se pasa a la siguiente). */
    private static int turno;

    private final float d;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix m = new Matrix();

    // Niebla: x, y, ancho, alto (dp, como en la maqueta), desplazamiento final, escala final, ciclo (s)
    private static final float[][] NUBES = {
            {-300, -250, 900, 700, 260, 140, 1.15f, 90},
            {400, 100, 900, 700, -320, -120, 0.9f, 120},
            {100, 250, 900, 700, 280, -180, 1.2f, 150},
    };
    private static final int[] NUBE_COLOR = {0x5246526E, 0x3D5A5A66, 0x333A6056};   // apagados y sin marrón, ~20-32 % alfa
    private final RadialGradient[] nube = new RadialGradient[NUBES.length];

    private final LinearGradient marea;
    private static final float MAREA_S = 40;

    private static final int MOTAS = 40;
    private final float[] mx = new float[MOTAS], my = new float[MOTAS], mr = new float[MOTAS],
            mv = new float[MOTAS], mph = new float[MOTAS], msw = new float[MOTAS];
    private final java.util.Random rnd = new java.util.Random();
    private long last;

    Fondo(Context ctx) {
        super(ctx);
        d = ctx.getResources().getDisplayMetrics().density;
        for (int i = 0; i < NUBES.length; i++) {
            int c = NUBE_COLOR[i];
            nube[i] = new RadialGradient(0, 0, 1, new int[]{c, c & 0x00FFFFFF}, null, Shader.TileMode.CLAMP);
        }
        marea = new LinearGradient(0, 0, 1, 0, new int[]{0x00F1F3F6, 0x0BF1F3F6, 0x00F1F3F6}, null, Shader.TileMode.CLAMP);
        for (int i = 0; i < MOTAS; i++) {
            mx[i] = rnd.nextFloat() * 960; my[i] = rnd.nextFloat() * 540;
            mr[i] = 0.6f + rnd.nextFloat() * 1.2f;
            mv[i] = (0.08f + rnd.nextFloat() * 0.22f) * 30;   // dp por segundo
            mph[i] = rnd.nextFloat() * 6.28f;
            msw[i] = 8 + rnd.nextFloat() * 18;
        }
        setWillNotDraw(false);
    }

    /** Pasa a la siguiente variante (al volver a Inicio). */
    void siguiente() {
        turno = (turno + 1) % VARIANTES;
        last = 0;
        invalidate();
    }

    @Override
    public boolean hasOverlappingRendering() { return false; }

    /** Refresco: las nubes y la franja se mueven despacio (20 fps bastan); las motas, a 30. */
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (getVisibility() != VISIBLE) return;   // tapado (menú abierto): se reanuda en onVisibilityChanged
            invalidate();
            // en la rejilla del reloj del sistema: coincide con el pulso de la luz en el mismo fotograma
            long per = turno == POLVO ? 33 : 50;
            postDelayed(this, per - android.os.SystemClock.uptimeMillis() % per);
        }
    };

    @Override
    protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        removeCallbacks(tick);
        last = 0;
        if (v == VISIBLE && getVisibility() == VISIBLE) post(tick);
    }

    @Override
    protected void onVisibilityChanged(View changed, int v) {
        super.onVisibilityChanged(changed, v);
        removeCallbacks(tick);
        if (v == VISIBLE && getWindowVisibility() == VISIBLE) post(tick);
    }

    @Override
    protected void onDraw(Canvas c) {
        // en double: con float, tras días encendida, el tiempo pierde precisión y el movimiento va a saltitos
        double s = SystemClock.uptimeMillis() / 1000.0;
        if (turno == NIEBLA) drawNiebla(c, s);
        else if (turno == MAREA) drawMarea(c, s);
        else drawPolvo(c, s);
    }

    private void drawNiebla(Canvas c, double s) {
        for (int i = 0; i < NUBES.length; i++) {
            float[] n = NUBES[i];
            // ida y vuelta suave (como alternate + ease-in-out)
            float e = (float) (0.5 - 0.5 * Math.cos(Math.PI * s / n[7]));
            float sc = 1 + (n[6] - 1) * e;
            float rx = n[2] / 2 * sc * d, ry = n[3] / 2 * sc * d;
            float cx = (n[0] + n[2] / 2 + n[4] * e) * d, cy = (n[1] + n[3] / 2 + n[5] * e) * d;
            m.setScale(rx, ry);
            m.postTranslate(cx, cy);
            nube[i].setLocalMatrix(m);
            paint.setShader(nube[i]);
            c.drawRect(Math.max(0, cx - rx), Math.max(0, cy - ry), Math.min(getWidth(), cx + rx), Math.min(getHeight(), cy + ry), paint);
        }
        paint.setShader(null);
    }

    private void drawMarea(Canvas c, double s) {
        float w = getWidth(), h = getHeight();
        float p = (float) ((s % MAREA_S) / MAREA_S);
        p = p * p * (3 - 2 * p);   // entra y sale despacio
        float bw = w * 0.5f, x = -w * 0.6f + 1900 * d * p;
        c.save();
        c.translate(x, h / 2);
        c.rotate(18);
        m.setScale(bw, 1);
        marea.setLocalMatrix(m);
        paint.setShader(marea);
        c.drawRect(0, -h, bw, h, paint);
        paint.setShader(null);
        c.restore();
    }

    private void drawPolvo(Canvas c, double s) {
        long now = SystemClock.uptimeMillis();
        float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1000f);
        last = now;
        float hdp = getHeight() / d;
        for (int i = 0; i < MOTAS; i++) {
            my[i] -= mv[i] * dt;
            if (my[i] < -4) { my[i] = hdp + 4; mx[i] = rnd.nextFloat() * getWidth() / d; }
            float life = (float) Math.sin(Math.PI * Math.max(0, Math.min(1, my[i] / hdp)));
            float a = 0.22f * life * (0.6f + 0.4f * (float) Math.sin(s * 0.7f + mph[i]));
            if (a < 0.01f) continue;
            paint.setColor(Theme.withAlpha(0xFFF1F3F6, a));
            c.drawCircle((mx[i] + (float) Math.sin(s * 0.25f + mph[i]) * msw[i]) * d, my[i] * d, mr[i] * d, paint);
        }
    }
}
