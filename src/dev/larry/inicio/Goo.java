package dev.larry.inicio;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.widget.LinearLayout;

import java.nio.ByteBuffer;

/**
 * Botones de la cabecera con foco líquido de verdad: un campo de metaballs. Cada gota aporta r²/d² y
 * cada tubo r²/d² al segmento; la superficie es donde la suma vale 1. Así el líquido nunca tiene
 * esquinas y las partes se funden solas (Jamie Wong, «Metaballs and marching squares»; efecto «gooey»).
 *
 * Coreografía: el círculo se vacía soltando un hilo con una gota en la punta; al tocar el otro botón,
 * unos brazos lo abrazan y el líquido se llena hasta ser el círculo. Nunca supera el tamaño de reposo
 * (medido en el prototipo, firetv/diseno/v2/fluido2.py).
 *
 * Dibujo: el campo se calcula en una rejilla de 3 px, se vuelca a un bitmap de alfa y la GPU lo amplía
 * con filtrado y un umbral de alfa (matriz de color): borde suave y sin desenfoques por fotograma.
 * En reposo se dibuja un círculo sin más.
 */
final class Goo extends LinearLayout {
    private static final long FLOW_MS = 900, POP_MS = 300;
    private static final int CELL = 3;            // px por punto de la rejilla del campo
    private static final float EDGE = 24;         // pendiente del umbral: cuanto más alta, más nítido el borde

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), field = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF dst = new RectF();
    private final float d;
    private GlassButton from, to;               // en viaje de «from» a «to» (from null: aparece; to null: se va)
    private float t = 1;
    private ValueAnimator anim;

    private Bitmap grid;
    private byte[] alpha;
    private ByteBuffer buf;
    private int gw, gh;
    // elementos del campo de este fotograma: gotas (x, y, r) y tubos (x0, y0, x1, y1, r)
    private final float[] balls = new float[3 * 8], tubes = new float[5 * 16];
    private int nBalls, nTubes;

    Goo(Context ctx) {
        super(ctx);
        d = ctx.getResources().getDisplayMetrics().density;
        setOrientation(HORIZONTAL);
        setClipChildren(false);
        setClipToPadding(false);
        setWillNotDraw(false);
        int white = Math.round(255 * 0.94f);
        fill.setColor(Theme.white(0.94f));
        field.setColor(0xFFFFFFFF);
        // umbral del campo: alfa' = EDGE·alfa − (EDGE−1)·127,5 (el campo 1 queda en alfa 127,5); color fijo
        field.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(new float[]{
                0, 0, 0, 0, white,
                0, 0, 0, 0, white,
                0, 0, 0, 0, white,
                0, 0, 0, EDGE, -(EDGE - 1) * 127.5f})));
    }

    void add(GlassButton b) {
        b.setGoo();
        addView(b);
        b.setOnFocusChangeListener((v, has) -> {
            if (has) go((GlassButton) v);
            else if (!(findFocus() instanceof GlassButton)) post(() -> { if (!(findFocus() instanceof GlassButton)) go(null); });
        });
    }

    /** Lleva el líquido al botón (null: se recoge y desaparece). */
    private void go(GlassButton target) {
        // a mitad de un viaje entre los dos botones: seguirlo o deshacerlo desde donde está (antes volvía a empezar
        // desde un extremo y el líquido que iba por el camino desaparecía de golpe)
        if (from != null && to != null && t < 1 && target != null && (target == to || target == from)) {
            flow(target == to ? 1 : 0);
            return;
        }
        GlassButton here = t >= 0.5f ? to : from;
        if (target == here && t >= 1) return;
        // el botón que se abandona recupera su icono claro (si no, se quedaba a medio oscurecer)
        if (from != null && from != here) from.setCover(0);
        if (to != null && to != here) to.setCover(0);
        if (anim != null) anim.cancel();
        from = here;
        to = target;
        t = 0;
        anim = ValueAnimator.ofFloat(0, 1);
        anim.setDuration(from != null && to != null ? FLOW_MS : POP_MS);
        anim.setInterpolator(null);
        anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
        anim.start();
    }

    /** Lleva el viaje en curso hasta end (1: llega al destino; 0: vuelve al origen) desde donde esté. */
    private void flow(float end) {
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(t, end);
        anim.setDuration(Math.max(1, (long) (FLOW_MS * Math.abs(end - t))));
        anim.setInterpolator(null);
        anim.addUpdateListener(a -> {
            t = (float) a.getAnimatedValue();
            if (t <= 0) {
                // de vuelta en el origen: queda en reposo allí
                GlassButton gone = to;
                to = from;
                from = null;
                t = 1;
                if (gone != null) gone.setCover(0);
            }
            invalidate();
        });
        anim.start();
    }

    /** Radio del círculo en reposo. */
    private float radius() { return d * 21; }

    private float cx(View b) { return b.getLeft() + b.getWidth() / 2f; }

    private float cy(View b) { return b.getTop() + d * 7 + d * 25; }

    @Override
    protected void dispatchDraw(Canvas c) {
        drawGoo(c);
        super.dispatchDraw(c);
    }

    private void drawGoo(Canvas c) {
        if (from == null && to == null) return;
        float r = radius();
        if (from == null || to == null || t >= 1) {
            // aparece o se va: solo cambia de tamaño, sin pasarse nunca del de reposo
            GlassButton b = to != null ? to : from;
            float k = to != null ? (t >= 1 ? 1 : easeOut(t)) : 1 - ease(t);
            if (k > 0.01f) c.drawCircle(cx(b), cy(b), r * k, fill);
            if (from != null) from.setCover(to == null ? 1 - ease(t) : 0);
            if (to != null) to.setCover(t >= 1 ? 1 : easeOut(t));
            return;
        }
        build(t, r);
        render();
        dst.set(-CELL / 2f, -CELL / 2f, gw * CELL - CELL / 2f, gh * CELL - CELL / 2f);
        c.drawBitmap(grid, null, dst, field);
        // el icono pasa a oscuro según el líquido que tiene encima
        from.setCover(coverAt(cx(from), cy(from)));
        to.setCover(coverAt(cx(to), cy(to)));
    }

    /** Coloca las gotas y los tubos de este instante (la coreografía del prototipo). */
    private void build(float t, float r) {
        nBalls = nTubes = 0;
        float ax = cx(from), bx = cx(to), y = cy(to), dir = Math.signum(bx - ax);
        // 1. el origen se vacía y se inclina hacia el destino
        float drain = ease(t / 0.58f), rs = r * (float) Math.pow(1 - drain, 0.75), sx = ax + dir * r * 0.67f * drain;
        ball(sx, y, rs);
        // 2. hilo con una gota en la punta: avanza hasta tocar el destino y luego le sigue la cola
        float contact = bx - dir * r * 0.78f;
        float head = sx + (contact - sx) * easeOut((t - 0.04f) / 0.36f);
        float tail = sx + (contact - sx) * ease((t - 0.42f) / 0.36f);
        float rt = r * 0.2f * (1 - 0.5f * ease((t - 0.62f) / 0.3f));
        if (Math.abs(head - tail) > 1) tube(tail, y, head, y, rt);
        ball(head, y, r * 0.27f * (1 - ease((t - 0.7f) / 0.25f)));
        // 3. brazos que abrazan el destino por arriba y por abajo
        float wrap = ease((t - 0.32f) / 0.4f), thick = r * 0.28f * (1 - ease((t - 0.7f) / 0.3f));
        if (wrap > 0.01f && thick > 0.3f) {
            float rr = r * 0.6f, start = dir > 0 ? (float) Math.PI : 0, way = dir > 0 ? -1 : 1;
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                float px = 0, py = 0;
                for (int i = 0; i <= 6; i++) {
                    double a = start + way * Math.PI * wrap * i / 6;
                    float qx = bx + rr * (float) Math.cos(a), qy = y + sgn * rr * (float) Math.sin(a);
                    if (i > 0) tube(px, py, qx, qy, thick * 0.55f);
                    px = qx; py = qy;
                }
            }
        }
        // 4. se llena hasta ser el círculo (más pequeño mientras quedan brazos: la suma del campo infla)
        float arms = wrap > 0.01f ? thick / (r * 0.28f) : 0;
        ball(bx, y, r * easeOut((t - 0.45f) / 0.55f) * (1 - 0.4f * arms));
    }

    private void ball(float x, float y, float r) {
        if (r <= 0.3f || nBalls * 3 >= balls.length) return;
        balls[nBalls * 3] = x; balls[nBalls * 3 + 1] = y; balls[nBalls * 3 + 2] = r * r;
        nBalls++;
    }

    private void tube(float x0, float y0, float x1, float y1, float r) {
        if (r <= 0.3f || nTubes * 5 >= tubes.length) return;
        int o = nTubes * 5;
        tubes[o] = x0; tubes[o + 1] = y0; tubes[o + 2] = x1; tubes[o + 3] = y1; tubes[o + 4] = r * r * 0.85f;
        nTubes++;
    }

    /** Valor del campo en un punto. */
    private float fieldAt(float x, float y) {
        float f = 0;
        for (int i = 0; i < nBalls; i++) {
            float dx = x - balls[i * 3], dy = y - balls[i * 3 + 1];
            f += balls[i * 3 + 2] / (dx * dx + dy * dy + 0.01f);
        }
        for (int i = 0; i < nTubes; i++) {
            int o = i * 5;
            float x0 = tubes[o], y0 = tubes[o + 1], ex = tubes[o + 2] - x0, ey = tubes[o + 3] - y0;
            float l2 = ex * ex + ey * ey + 1e-4f;
            float u = ((x - x0) * ex + (y - y0) * ey) / l2;
            u = u < 0 ? 0 : u > 1 ? 1 : u;
            float dx = x - (x0 + u * ex), dy = y - (y0 + u * ey);
            f += tubes[o + 4] / (dx * dx + dy * dy + 0.01f);
        }
        return f;
    }

    /** Campo → alfa (el campo 1 queda en 127,5; el umbral lo hace la matriz de color al dibujar). */
    private void render() {
        int w = getWidth() / CELL + 2, h = getHeight() / CELL + 2;
        if (grid == null || w != gw || h != gh) {
            gw = w; gh = h;
            grid = Bitmap.createBitmap(gw, gh, Bitmap.Config.ALPHA_8);
            alpha = new byte[gw * gh];
            buf = ByteBuffer.wrap(alpha);
        }
        for (int j = 0; j < gh; j++) {
            float y = j * CELL;
            for (int i = 0; i < gw; i++) {
                float v = fieldAt(i * CELL, y) * 127.5f;
                alpha[j * gw + i] = (byte) (v > 255 ? 255 : (int) v);
            }
        }
        buf.rewind();
        grid.copyPixelsFromBuffer(buf);
    }

    /** Cuánto líquido cubre el centro de un botón (0..1), para el color de su icono. */
    private float coverAt(float x, float y) {
        float f = fieldAt(x, y);
        return Motion.clamp01((f - 1.2f) / 2.5f);
    }

    // ------------------------------------------------------------------ curvas

    private static float easeOut(float x) { x = Motion.clamp01(x); return 1 - (1 - x) * (1 - x) * (1 - x); }

    private static float ease(float x) {
        x = Motion.clamp01(x);
        return x < 0.5f ? 4 * x * x * x : 1 - (float) Math.pow(-2 * x + 2, 3) / 2;
    }
}
