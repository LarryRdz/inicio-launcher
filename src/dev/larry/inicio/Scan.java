package dev.larry.inicio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;

/**
 * Línea de escaneo holográfico: una línea de luz horizontal con estela que baja por la cuadrícula al
 * volver a Inicio. Los extremos se funden; la estela queda por encima de la línea (lo ya revelado).
 */
final class Scan extends View {
    private final Paint core = new Paint(), trail = new Paint();
    private final float d;
    private float y = -1, alpha;
    private int accent = 0xFFFFFFFF;
    private Shader coreShader, trailShader;
    private int shaderW;

    Scan(Context ctx) {
        super(ctx);
        d = ctx.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setFocusable(false);
    }

    void setAccent(int c) { accent = c | 0xFF000000; coreShader = null; }

    /** y en píxeles de la vista; a < 0.01 la oculta. */
    void set(float y, float a) {
        this.y = y;
        alpha = a;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (alpha < 0.01f || y < 0) return;
        int w = getWidth();
        float left = 40 * d, right = w - 40 * d, th = 26 * d;
        if (coreShader == null || shaderW != w) {
            int mid = Theme.lerp(0xFFFFFFFF, accent, 0.25f);
            coreShader = new LinearGradient(left, 0, right, 0,
                    new int[]{0, Theme.withAlpha(mid, 0.9f), 0xFFFFFFFF, Theme.withAlpha(mid, 0.9f), 0},
                    new float[]{0, 0.18f, 0.5f, 0.82f, 1}, Shader.TileMode.CLAMP);
            trailShader = new LinearGradient(left, 0, right, 0,
                    new int[]{0, Theme.withAlpha(accent, 0.22f), Theme.withAlpha(accent, 0.30f), Theme.withAlpha(accent, 0.22f), 0},
                    new float[]{0, 0.2f, 0.5f, 0.8f, 1}, Shader.TileMode.CLAMP);
            shaderW = w;
        }
        // estela: varias bandas que se desvanecen hacia arriba (sin capas: rectángulos con alfa)
        trail.setShader(trailShader);
        int steps = 6;
        for (int i = 0; i < steps; i++) {
            float k = (i + 1f) / steps;
            trail.setAlpha((int) (255 * alpha * (1 - k) * 0.9f));
            c.drawRect(left, y - th * k, right, y - th * (k - 1f / steps), trail);
        }
        core.setShader(coreShader);
        core.setAlpha((int) (255 * alpha));
        c.drawRect(left, y - 1.5f * d / 2, right, y + 1.5f * d / 2, core);
    }
}
