package dev.larry.inicio;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Botón circular de cristal con icono de línea; con foco se vuelve sólido y muestra su nombre debajo. */
final class GlassButton extends View {
    static final int GLYPH_TUNE = 0, GLYPH_GEAR = 1, GLYPH_AVATAR = 2;
    /** «Una luz»: iconos de filo (trazo de 1 dp en el blanco neutro de la sala). */
    static boolean filo;

    private final int glyph;
    private String label;
    private android.graphics.Bitmap photo;
    private final Paint photoPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final float d;
    private final int size, labelH;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), rim = new Paint(Paint.ANTI_ALIAS_FLAG),
            line = new Paint(Paint.ANTI_ALIAS_FLAG), halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final float durationScale;
    private ValueAnimator anim, glintAnim;
    private float f, glintT = -1;
    private final Paint glint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private android.graphics.LinearGradient glintShader;
    private final android.graphics.Matrix gm = new android.graphics.Matrix(), haloM = new android.graphics.Matrix();

    GlassButton(Context ctx, int glyph, String label, boolean animate) {
        super(ctx);
        this.glyph = glyph;
        this.label = label;
        d = ctx.getResources().getDisplayMetrics().density;
        size = dp(50);
        labelH = dp(26);
        durationScale = animate ? 1f : 0f;
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(1.5f, d * 0.9f));
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(dp(1.6f));
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        // halo con degradado radial (un filtro de desenfoque se rasterizaría por software en cada fotograma)
        halo.setShader(new android.graphics.RadialGradient(0, 0, 1, new int[]{0xFFFFFFFF, 0x55FFFFFF, 0},
                new float[]{0, 0.55f, 1}, android.graphics.Shader.TileMode.CLAMP));
        text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        text.setTextSize(dp(11));
        text.setLetterSpacing(0.12f);
        text.setTextAlign(Paint.Align.CENTER);
        setFocusable(true);
        setContentDescription(label);
    }

    /** Foto de la cuenta (si falta, su inicial). */
    void setAvatar(android.graphics.Bitmap photo, String name) {
        this.photo = photo;
        label = name;
        setContentDescription(name);
        if (photo != null) {
            photoPaint.setShader(new android.graphics.BitmapShader(photo,
                    android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP));
        }
        invalidate();
    }

    /** Estrecho a propósito: el nombre (solo con foco) puede salirse por los lados. */
    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(size + dp(12), size + labelH + dp(14));
    }

    @Override
    protected void onFocusChanged(boolean gain, int direction, Rect previous) {
        super.onFocusChanged(gain, direction, previous);
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(f, gain ? 1f : 0f);
        anim.setDuration((long) (180 * durationScale));
        anim.setInterpolator(new DecelerateInterpolator(1.6f));
        anim.addUpdateListener(a -> {
            f = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.start();
        // la misma luz que cruza las tarjetas atraviesa el botón al enfocarlo
        if (glintAnim != null) glintAnim.cancel();
        glintT = -1;
        if (gain && durationScale > 0) {
            glintAnim = ValueAnimator.ofFloat(0f, 1f);
            glintAnim.setStartDelay(60);
            glintAnim.setDuration(520);
            glintAnim.setInterpolator(Motion.MOVE);
            glintAnim.addUpdateListener(a -> { glintT = (float) a.getAnimatedValue(); invalidate(); });
            glintAnim.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator x) { glintT = -1; invalidate(); }
            });
            glintAnim.start();
        }
    }

    /** Sin cristal en reposo: solo el trazo del icono; el círculo aparece al enfocarlo (estilo Ambilight). */
    private boolean bare;

    void setBare() { bare = true; invalidate(); }

    /** Dentro de {@link Goo}: el círculo blanco lo pinta la gota; aquí solo el icono, según lo que lo cubra. */
    private boolean goo;
    private float cover;

    void setGoo() { goo = true; bare = true; invalidate(); }

    void setCover(float c) { if (c != cover) { cover = c; invalidate(); } }

    @Override
    protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f, cy = dp(7) + size / 2f, r = size / 2f * (1 + 0.06f * f);
        if (f > 0.01f && !bare) {
            float hr = r + dp(16);
            haloM.setScale(hr, hr);
            haloM.postTranslate(cx, cy + dp(3));
            halo.getShader().setLocalMatrix(haloM);
            halo.setAlpha((int) (255 * 0.22f * f));
            c.drawCircle(cx, cy + dp(3), hr, halo);
        }
        if (glyph == GLYPH_AVATAR && photo != null) {
            // foto recortada algo hacia dentro (las capturas traen el aro del selector de Google)
            float s = 2 * r / photo.getWidth();   // foto entera, como en Google TV
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.setScale(s, s);
            m.postTranslate(cx - photo.getWidth() * s / 2, cy - photo.getHeight() * s / 2);
            photoPaint.getShader().setLocalMatrix(m);
            c.drawCircle(cx, cy, r, photoPaint);
            rim.setColor(Theme.white(0.30f + 0.65f * f));
            rim.setStrokeWidth(dp(1 + 1.6f * f));
            c.drawCircle(cx, cy, r, rim);
            rim.setStrokeWidth(Math.max(1.5f, d * 0.9f));
        } else {
            if (!goo) {
                fill.setColor(Theme.lerp(Theme.white(bare ? 0f : 0.08f), Theme.white(0.94f), f));
                c.drawCircle(cx, cy, r, fill);
                rim.setColor(Theme.white((bare ? 0f : 0.28f) * (1 - f)));
                c.drawCircle(cx, cy, r, rim);
            }
        }

        float ink = goo ? cover : f;
        int calm = filo ? Identidad.blanco(Identidad.hora(), bare ? 0.62f : 0.9f) : Theme.white(bare ? 0.5f : 0.86f);
        line.setStrokeWidth(filo ? dp(1.1f) : dp(1.6f));
        line.setColor(Theme.lerp(calm, 0xFF0A0C10, ink));
        if (glyph == GLYPH_AVATAR) {
            if (photo == null) {
                text.setTextSize(dp(20));
                text.setColor(Theme.lerp(Theme.white(0.9f), 0xFF0A0C10, f));
                String ini = label == null || label.isEmpty() ? "?" : label.substring(0, 1).toUpperCase();
                c.drawText(ini, cx, cy - (text.descent() + text.ascent()) / 2, text);
                text.setTextSize(dp(11));
            }
        } else if (glyph == GLYPH_GEAR) {
            // engranaje de línea: 8 dientes trapezoidales y un aro interior
            Path g = new Path();
            int teeth = 8;
            float ro = dp(11), ri = dp(8.6f);
            for (int i = 0; i < teeth * 4; i++) {
                double a = Math.PI * 2 * i / (teeth * 4) - Math.PI / 2;
                float rr = (i % 4 == 0 || i % 4 == 1) ? ro : ri;
                float px = cx + (float) Math.cos(a) * rr, py = cy + (float) Math.sin(a) * rr;
                if (i == 0) g.moveTo(px, py); else g.lineTo(px, py);
            }
            g.close();
            c.drawPath(g, line);
            c.drawCircle(cx, cy, dp(3.6f), line);
        } else {
            // deslizadores: tres líneas con su tirador
            float[] knob = {0.30f, 0.68f, 0.45f};
            for (int i = 0; i < 3; i++) {
                float y = cy + (i - 1) * dp(6.5f), x0 = cx - dp(10), x1 = cx + dp(10);
                float k = x0 + (x1 - x0) * knob[i];
                c.drawLine(x0, y, k - dp(3), y, line);
                c.drawLine(k + dp(3), y, x1, y, line);
                c.drawCircle(k, y, dp(2.4f), line);
            }
        }

        if (glintT >= 0 && !goo) {   // con la gota no: su forma cambia y el destello asomaría por fuera
            float r0 = size / 2f * (1 + 0.06f * f), band = r0 * 1.6f;
            if (glintShader == null) glintShader = new android.graphics.LinearGradient(0, 0, band * 0.95f, band * 0.31f,
                    new int[]{0, Theme.white(0.10f * Motion.reflect), Theme.white(0.55f * Motion.reflect), Theme.white(0.10f * Motion.reflect), 0},
                    new float[]{0, 0.3f, 0.5f, 0.7f, 1}, android.graphics.Shader.TileMode.CLAMP);
            float cx0 = getWidth() / 2f, cy0 = dp(7) + size / 2f;
            gm.setTranslate(cx0 - r0 - band + (2 * r0 + band) * glintT, cy0 - r0);
            glintShader.setLocalMatrix(gm);
            glint.setShader(glintShader);
            glint.setAlpha((int) (255 * Math.sin(Math.PI * glintT)));
            c.drawCircle(cx0, cy0, r0, glint);
        }
        if (f > 0.01f && !goo) {   // con la gota, sin nombre: los iconos bastan y no se pisan
            text.setColor(Theme.white(0.85f * f));
            c.drawText(label == null ? "" : label.toUpperCase(), cx, dp(7) + size + dp(22) - (1 - f) * dp(4), text);
        }
    }

    private int dp(float v) { return (int) (v * d + 0.5f); }
}
