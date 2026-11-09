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
 * Reloj de tarjetas (horas, minutos y segundos), versión mínima: placas casi transparentes, cifra fina
 * y un corte limpio por la bisagra. Al cambiar, la mitad de arriba cae y la nueva mitad de abajo se
 * asienta. Solo se redibuja al cambiar una cifra (y durante el giro), y no corre con Inicio oculto.
 */
final class Flip extends View {

    // medidas en dp (como en la maqueta): cifra grande, segundos, huecos
    private static final float W = 44, H = 64, FS = 52, SW = 24, SH = 34, SFS = 26;
    private static final float GAP = 3, GROUP = 8, SEP = 8, SEC_EXTRA = 6, RADIUS = 5;
    private static final long DOWN = 240, UP = 360;   // ms: cae la mitad de arriba; se asienta la de abajo

    private final float d;
    private final Paint plate = new Paint(Paint.ANTI_ALIAS_FLAG), flap = new Paint(Paint.ANTI_ALIAS_FLAG),
            text = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Camera camera = new Camera();
    private final Matrix m = new Matrix();
    private final RectF r = new RectF();
    private final float[] pt = new float[2];
    private static final String[] DIGIT = {"0", "1", "2", "3", "4", "5", "6", "7", "8", "9"};
    private float baseBig, baseSmall;   // desplazamiento de la línea base para centrar la cifra (grande y segundos)

    private final char[] now = new char[6], old = new char[6];
    private final long[] start = new long[6];   // inicio del giro de cada cifra (0 = quieta)
    private final float[] x = new float[6];     // borde izquierdo de cada cifra (px)
    private float sepX;
    private final int color;

    Flip(Context ctx, int color) {
        super(ctx);
        d = ctx.getResources().getDisplayMetrics().density;
        this.color = color;
        plate.setColor(0x0BFFFFFF);   // blanco al 4,5 %
        // la solapa es de la misma placa translúcida: no tapa nada; la media placa fija solo se pinta donde la
        // solapa ya no está (recorte por la proyección de su borde), así no hace falta una caja opaca
        flap.setColor(0x0BFFFFFF);
        text.setTypeface(Typeface.create("sans-serif-thin", Typeface.NORMAL));
        text.setTextAlign(Paint.Align.CENTER);
        dot.setColor(Theme.white(0.3f));
        camera.setLocation(0, 0, -10);
        float px = 0;
        for (int i = 0; i < 6; i++) {
            if (i == 2) { sepX = px + GROUP - GAP; px += GROUP * 2 + SEP - GAP; }
            if (i == 4) px += GROUP - GAP + SEC_EXTRA;
            x[i] = px * d;
            px += (i < 4 ? W : SW) + GAP;
        }
        read(now);
        System.arraycopy(now, 0, old, 0, 6);
        Paint.FontMetrics fm = new Paint.FontMetrics();
        text.setTextSize(FS * d);
        text.getFontMetrics(fm);
        baseBig = -(fm.ascent + fm.descent) / 2;
        text.setTextSize(SFS * d);
        text.getFontMetrics(fm);
        baseSmall = -(fm.ascent + fm.descent) / 2;
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(Math.round(x[5] + SW * d + 1), Math.round(H * d));
    }

    @Override
    public boolean hasOverlappingRendering() { return false; }

    private static void read(char[] out) {
        Calendar c = Calendar.getInstance();
        int[] v = {c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), c.get(Calendar.SECOND)};
        for (int i = 0; i < 3; i++) {
            out[i * 2] = (char) ('0' + v[i] / 10);
            out[i * 2 + 1] = (char) ('0' + v[i] % 10);
        }
    }

    /** Cada segundo, justo al cambiar: las cifras distintas empiezan a girar. */
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            char[] next = new char[6];
            read(next);
            long t = SystemClock.uptimeMillis();
            for (int i = 0; i < 6; i++) {
                if (next[i] != now[i]) { old[i] = now[i]; now[i] = next[i]; start[i] = t; }
            }
            invalidate();
            postDelayed(this, 1000 - System.currentTimeMillis() % 1000 + 5);
        }
    };

    @Override
    protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        removeCallbacks(tick);
        if (v == VISIBLE) {
            // al volver, la hora aparece ya puesta (sin girar todo de golpe)
            read(now);
            System.arraycopy(now, 0, old, 0, 6);
            java.util.Arrays.fill(start, 0);
            invalidate();
            postDelayed(tick, 1000 - System.currentTimeMillis() % 1000 + 5);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        long t = SystemClock.uptimeMillis();
        boolean moving = false;
        float big = H * d;
        // dos puntos, discretos, a media altura de la cifra
        float cy = big / 2, sx = sepX * d + SEP * d / 2;
        c.drawCircle(sx, cy - 7 * d, 1.5f * d, dot);
        c.drawCircle(sx, cy + 7 * d, 1.5f * d, dot);
        for (int i = 0; i < 6; i++) {
            boolean sec = i >= 4;
            float w = (sec ? SW : W) * d, h = (sec ? SH : H) * d, top = big - h;
            text.setTextSize((sec ? SFS : FS) * d);
            text.setColor(sec ? Theme.withAlpha(color, 0.45f) : color);
            int plateAlpha = sec ? 0x05 : 0x0B;
            plate.setAlpha(plateAlpha);
            long e = start[i] == 0 ? DOWN + UP : t - start[i];
            if (e >= DOWN + UP) start[i] = 0; else moving = true;
            float hinge = top + h / 2, cut = 0.5f * d, cx = x[i] + w / 2, base = sec ? baseSmall : baseBig;
            flap.setAlpha(plateAlpha);
            if (e < DOWN) {
                // cae la mitad de arriba (cifra vieja): la nueva asoma por encima de la solapa
                float p = e / (float) DOWN;
                p = p * p;   // cae acelerando
                float yf = Math.max(top, Math.min(hinge - cut, project(cx, hinge, -90 * p, top)));
                drawHalf(c, now[i], x[i], top, w, h, top, yf, plate, base);
                drawHalf(c, old[i], x[i], top, w, h, hinge + cut, top + h, plate, base);
                flap(c, old[i], x[i], top, w, h, top, hinge - cut, 1 - 0.4f * p, base);
            } else if (e < DOWN + UP) {
                // baja la mitad de abajo (cifra nueva): la vieja asoma por debajo hasta que la tapa
                float p = (e - DOWN) / (float) UP;
                p = 1 - (1 - p) * (1 - p) * (1 - p);   // se asienta frenando
                float yf = Math.max(hinge + cut, Math.min(top + h, project(cx, hinge, 90 * (1 - p), top + h)));
                drawHalf(c, now[i], x[i], top, w, h, top, hinge - cut, plate, base);
                drawHalf(c, old[i], x[i], top, w, h, yf, top + h, plate, base);
                flap(c, now[i], x[i], top, w, h, hinge + cut, top + h, 0.6f + 0.4f * p, base);
            } else {
                drawHalf(c, now[i], x[i], top, w, h, top, hinge - cut, plate, base);
                drawHalf(c, now[i], x[i], top, w, h, hinge + cut, top + h, plate, base);
            }
        }
        if (moving) postInvalidateOnAnimation();
    }

    /** Parte de la placa (entre y0 e y1) con su parte de cifra; la bisagra deja medio píxel de aire. */
    private void drawHalf(Canvas c, char ch, float left, float top, float w, float h, float y0, float y1, Paint bg, float base) {
        if (y1 - y0 < 0.5f) return;
        r.set(left, y0, left + w, y1);
        c.save();
        c.clipRect(r);
        float rad = RADIUS * d;
        // esquinas redondeadas solo por fuera: se dibuja la placa entera y la recorta el trozo
        c.drawRoundRect(left, top, left + w, top + h, rad, rad, bg);
        c.drawText(digit(ch), left + w / 2, top + h / 2 + base, text);
        c.restore();
    }

    private static String digit(char ch) { return ch >= '0' && ch <= '9' ? DIGIT[ch - '0'] : String.valueOf(ch); }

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
    private void flap(Canvas c, char ch, float left, float top, float w, float h, float y0, float y1, float shade, float base) {
        c.save();
        c.concat(m);
        int ta = text.getAlpha();
        text.setAlpha((int) (ta * shade));
        drawHalf(c, ch, left, top, w, h, y0, y1, flap, base);
        text.setAlpha(ta);
        c.restore();
    }

}
