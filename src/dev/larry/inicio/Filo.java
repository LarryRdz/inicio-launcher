package dev.larry.inicio;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/**
 * El filo de «Una luz» bajo el reloj de Inicio: una línea de luz de 1 dp del ancho de la hora, que
 * toma el color de la app con foco (como si su luz llegara hasta la cabecera). Sin cajas ni bordes.
 */
final class Filo extends View {
    private final android.widget.TextView ref;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    private int color = 0, from = 0, to = 0;
    private ValueAnimator anim;

    /** @param ref la vista de la hora: el filo mide lo mismo que ella */
    Filo(Context ctx, android.widget.TextView ref) {
        super(ctx);
        this.ref = ref;
        d = ctx.getResources().getDisplayMetrics().density;
        color = Identidad.blanco(Identidad.hora());
    }

    /** Lleva el filo al color de la app con foco (en ~400 ms). */
    void tint(int c, boolean animate) {
        c |= 0xFF000000;
        if (c == to) return;
        if (anim != null) anim.cancel();
        from = color;
        to = c;
        if (!animate) { color = c; invalidate(); return; }
        anim = ValueAnimator.ofFloat(0, 1);
        anim.setDuration(420);
        anim.setInterpolator(Motion.FADE);
        anim.addUpdateListener(a -> { color = Theme.lerp(from, to, (float) a.getAnimatedValue()); invalidate(); });
        anim.start();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = Math.min(getWidth(), ref.getPaint().measureText(ref.getText().toString()) - 4 * d), y = getHeight() / 2f, x = 2 * d;
        // resplandor: dos pasadas anchas y tenues bajo la línea, que es fina y viva
        p.setColor(Theme.withAlpha(color, 0.10f));
        c.drawRect(x, y - 3 * d, x + w, y + 3 * d, p);
        p.setColor(Theme.withAlpha(color, 0.22f));
        c.drawRect(x, y - 1.5f * d, x + w, y + 1.5f * d, p);
        p.setColor(Theme.withAlpha(Theme.lerp(color, 0xFFFFFFFF, 0.35f), 0.95f));
        c.drawRect(x, y - 0.5f * d, x + w, y + 0.5f * d, p);
    }
}
