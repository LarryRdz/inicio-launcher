package dev.larry.inicio;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/**
 * Luz ambiental: un resplandor amplio y muy suave del color de la app con foco, detrás de todo.
 * Se desliza y cambia de tono al moverse por las tarjetas. Solo se usa con GPU.
 * (Probado: sumarla al fondo con un sombreador combinado sale más caro en esta GPU que esta capa.)
 */
final class Ambient extends View {
    private final Paint paint = new Paint(Paint.DITHER_FLAG);
    private float x, y, a;
    private int color;
    private float fx, fy, fa;
    private int fc;
    private float tx, ty, ta;
    private int tc;
    private ValueAnimator anim;
    // degradado unitario creado una vez; posición y tamaño por matriz, color por filtro
    private final RadialGradient unit = new RadialGradient(0, 0, 1,
            new int[]{0x4DFFFFFF, 0x1FFFFFFF, 0x08FFFFFF, 0}, new float[]{0, 0.35f, 0.7f, 1}, Shader.TileMode.CLAMP);
    private final android.graphics.Matrix m = new android.graphics.Matrix();
    private int filterColor;

    Ambient(Context ctx) {
        super(ctx);
        setWillNotDraw(false);
    }

    /** Lleva la luz a (cx, cy) con el color dado; on=false la apaga suavemente. */
    void to(float cx, float cy, int c, boolean on) {
        if (getWidth() == 0) {
            x = tx = cx;
            y = ty = cy;
            color = tc = c;
            a = ta = on ? 1 : 0;
            invalidate();
            return;
        }
        fx = x; fy = y; fa = a; fc = color;
        tx = cx; ty = cy; tc = c; ta = on ? 1 : 0;
        if (!on) { tx = x; ty = y; tc = color; }
        if (a < 0.02f) { fx = tx; fy = ty; fc = tc; }   // si estaba apagada, nace ya en su sitio
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(0, 1);
        anim.setDuration(520);
        anim.setInterpolator(Motion.MOVE);
        anim.addUpdateListener(v -> {
            float t = (float) v.getAnimatedValue();
            x = fx + (tx - fx) * t;
            y = fy + (ty - fy) * t;
            a = fa + (ta - fa) * t;
            color = Theme.lerp(fc, tc, t);
            invalidate();
        });
        anim.start();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (a < 0.01f) return;
        float r = getWidth() * 0.62f;
        m.setScale(r, r);
        m.postTranslate(x, y);
        unit.setLocalMatrix(m);
        paint.setShader(unit);
        int opaque = color | 0xFF000000;
        if (opaque != filterColor) {
            paint.setColorFilter(new android.graphics.PorterDuffColorFilter(opaque, android.graphics.PorterDuff.Mode.SRC_IN));
            filterColor = opaque;
        }
        paint.setAlpha((int) (255 * a));
        c.drawRect(0, 0, getWidth(), getHeight(), paint);
    }
}
