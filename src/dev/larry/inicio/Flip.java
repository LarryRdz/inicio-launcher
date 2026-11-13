package dev.larry.inicio;

import android.content.Context;
import android.graphics.Camera;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

import java.util.Calendar;

/**
 * Reloj de placas mínimas (maqueta firetv/diseno/reloj/propuesta-b.html): horas y minutos en placas de
 * contorno finísimo, cifra fina y un corte limpio por la bisagra. Al cambiar una cifra, la mitad de arriba
 * cae y la nueva mitad de abajo se asienta. Los segundos son una línea de un pelo bajo las placas que se
 * llena a lo largo de cada minuto: avanza una vez por segundo con un deslizamiento corto, así que el reloj
 * solo se redibuja entonces (y durante un giro), y no corre con Inicio oculto.
 */
final class Flip extends View {

    // medidas en dp (la maqueta, a 1080p, en píxeles: la mitad)
    private static final float W = 42, H = 61, FS = 52, GAP = 5, SEP = 13, RADIUS = 6;
    private static final float LINE_GAP = 10, LINE = 1;          // línea de los segundos: separación y grosor
    private static final long DOWN = 240, UP = 360;             // ms: cae la mitad de arriba; se asienta la de abajo
    private static final long SLIDE = 300;                       // ms: la línea avanza al cambiar de segundo
    private static final String[] DIGIT = {"0", "1", "2", "3", "4", "5", "6", "7", "8", "9"};

    private final float d;
    private final Paint plate = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG),
            text = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG),
            track = new Paint(), fill = new Paint();
    private final Camera camera = new Camera();
    private final Matrix m = new Matrix();
    private final RectF r = new RectF();
    private final float[] pt = new float[2];

    private final char[] now = new char[4], old = new char[4], next = new char[4];
    private final long[] start = new long[4];   // inicio del giro de cada cifra (0 = quieta)
    private final float[] x = new float[4];     // borde izquierdo de cada cifra (px)
    private final float sepX, width, base;
    // línea de los segundos: de dónde a dónde va (0..1) y cuándo empezó el deslizamiento
    private float lineFrom, lineTo;
    private long lineStart;

    Flip(Context ctx, int color) {
        super(ctx);
        d = ctx.getResources().getDisplayMetrics().density;
        plate.setColor(0x04FFFFFF);                 // relleno casi nada: lo que dibuja la placa es el contorno
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(1);                     // un píxel de verdad
        edge.setColor(0x17FFFFFF);
        text.setTypeface(Typeface.create("sans-serif-thin", Typeface.NORMAL));
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(FS * d);
        text.setColor(color);
        dot.setColor(Theme.white(0.35f));
        track.setColor(Theme.withAlpha(color, 0.10f));
        fill.setColor(Theme.withAlpha(color, 0.45f));
        camera.setLocation(0, 0, -10);
        // [cifra] hueco [cifra] hueco [dos puntos] hueco [cifra] hueco [cifra]
        x[0] = 0;
        x[1] = (W + GAP) * d;
        sepX = (2 * W + 2 * GAP) * d;
        x[2] = sepX + (SEP + GAP) * d;
        x[3] = x[2] + (W + GAP) * d;
        width = x[3] + W * d;
        Paint.FontMetrics fm = text.getFontMetrics();
        base = -(fm.ascent + fm.descent) / 2;
        read(now);
        System.arraycopy(now, 0, old, 0, 4);
        lineFrom = lineTo = second() / 59f;
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(Math.round(width + 1), Math.round((H + LINE_GAP + LINE) * d + 1));
    }

    @Override
    public boolean hasOverlappingRendering() { return false; }

    private static void read(char[] out) {
        Calendar c = Calendar.getInstance();
        int h = c.get(Calendar.HOUR_OF_DAY), mi = c.get(Calendar.MINUTE);
        out[0] = (char) ('0' + h / 10);
        out[1] = (char) ('0' + h % 10);
        out[2] = (char) ('0' + mi / 10);
        out[3] = (char) ('0' + mi % 10);
    }

    private static int second() { return Calendar.getInstance().get(Calendar.SECOND); }

    /** Cada segundo, justo al cambiar: avanza la línea y, si cambió una cifra, empieza a girar. */
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            read(next);
            long t = SystemClock.uptimeMillis();
            for (int i = 0; i < 4; i++) {
                if (next[i] != now[i]) { old[i] = now[i]; now[i] = next[i]; start[i] = t; }
            }
            int s = second();
            lineFrom = s == 0 ? 0 : lineAt(t);   // al empezar el minuto vuelve a cero
            lineTo = s / 59f;
            lineStart = t;
            invalidate();
            postDelayed(this, 1000 - System.currentTimeMillis() % 1000 + 5);
        }
    };

    /** Lo que mide la línea ahora (0..1), deslizándose de lineFrom a lineTo y frenando. */
    private float lineAt(long t) {
        float p = Light.clamp01((t - lineStart) / (float) SLIDE);
        p = 1 - (1 - p) * (1 - p);
        return lineFrom + (lineTo - lineFrom) * p;
    }

    @Override
    protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        removeCallbacks(tick);
        if (v == VISIBLE) {
            // al volver, la hora aparece ya puesta (sin girar todo de golpe)
            read(now);
            System.arraycopy(now, 0, old, 0, 4);
            java.util.Arrays.fill(start, 0);
            lineFrom = lineTo = second() / 59f;
            invalidate();
            postDelayed(tick, 1000 - System.currentTimeMillis() % 1000 + 5);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        long t = SystemClock.uptimeMillis();
        boolean moving = false;
        float h = H * d, top = 0, hinge = h / 2, cut = 0.5f * d;
        // dos puntos, discretos, a media altura de la cifra
        float sx = sepX + SEP * d / 2;
        c.drawCircle(sx, hinge - 5.5f * d, 1 * d, dot);
        c.drawCircle(sx, hinge + 5.5f * d, 1 * d, dot);
        float w = W * d;
        for (int i = 0; i < 4; i++) {
            long e = start[i] == 0 ? DOWN + UP : t - start[i];
            if (e >= DOWN + UP) start[i] = 0; else moving = true;
            float cx = x[i] + w / 2;
            if (e < DOWN) {
                // cae la mitad de arriba (cifra vieja): la nueva asoma por encima de la solapa
                float p = e / (float) DOWN;
                p = p * p;   // cae acelerando
                float yf = Math.max(top, Math.min(hinge - cut, project(cx, hinge, -90 * p, top)));
                drawHalf(c, now[i], x[i], top, w, h, top, yf, 1);
                drawHalf(c, old[i], x[i], top, w, h, hinge + cut, top + h, 1);
                flap(c, old[i], x[i], top, w, h, top, hinge - cut, 1 - 0.4f * p);
            } else if (e < DOWN + UP) {
                // baja la mitad de abajo (cifra nueva): la vieja asoma por debajo hasta que la tapa
                float p = (e - DOWN) / (float) UP;
                p = 1 - (1 - p) * (1 - p) * (1 - p);   // se asienta frenando
                float yf = Math.max(hinge + cut, Math.min(top + h, project(cx, hinge, 90 * (1 - p), top + h)));
                drawHalf(c, now[i], x[i], top, w, h, top, hinge - cut, 1);
                drawHalf(c, old[i], x[i], top, w, h, yf, top + h, 1);
                flap(c, now[i], x[i], top, w, h, hinge + cut, top + h, 0.6f + 0.4f * p);
            } else {
                drawHalf(c, now[i], x[i], top, w, h, top, hinge - cut, 1);
                drawHalf(c, now[i], x[i], top, w, h, hinge + cut, top + h, 1);
            }
        }
        // los segundos: pista apagada y relleno que avanza
        float ly = (H + LINE_GAP) * d, lh = Math.max(1, LINE * d), f = lineAt(t);
        c.drawRect(0, ly, width, ly + lh, track);
        if (f > 0) c.drawRect(0, ly, width * f, ly + lh, fill);
        if (t - lineStart < SLIDE) moving = true;
        if (moving) postInvalidateOnAnimation();
    }

    /** Parte de la placa (entre y0 e y1) con su parte de cifra; la bisagra deja medio píxel de aire. */
    private void drawHalf(Canvas c, char ch, float left, float top, float w, float h, float y0, float y1, float shade) {
        if (y1 - y0 < 0.5f) return;
        r.set(left, y0, left + w, y1);
        c.save();
        c.clipRect(r);
        float rad = RADIUS * d, in = 0.5f;
        // esquinas redondeadas solo por fuera: se dibuja la placa entera y la recorta el trozo
        c.drawRoundRect(left, top, left + w, top + h, rad, rad, plate);
        c.drawRoundRect(left + in, top + in, left + w - in, top + h - in, rad, rad, edge);
        int ta = text.getAlpha();
        if (shade < 1) text.setAlpha((int) (ta * shade));
        c.drawText(DIGIT[ch - '0'], left + w / 2, top + h / 2 + base, text);
        text.setAlpha(ta);
        c.restore();
    }

    /** Prepara la rotación 3D de la solapa (en m) y devuelve dónde cae en pantalla su borde y. */
    private float project(float cx, float hinge, float deg, float y) {
        camera.save();
        camera.rotateX(deg);
        camera.getMatrix(m);
        camera.restore();
        m.preTranslate(-cx, -hinge);
        m.postTranslate(cx, hinge);
        pt[0] = cx;
        pt[1] = y;
        m.mapPoints(pt);
        return pt[1];
    }

    /** La solapa que gira sobre la bisagra, con la matriz que dejó {@link #project}. */
    private void flap(Canvas c, char ch, float left, float top, float w, float h, float y0, float y1, float shade) {
        c.save();
        c.concat(m);
        drawHalf(c, ch, left, top, w, h, y0, y1, shade);
        c.restore();
    }
}
