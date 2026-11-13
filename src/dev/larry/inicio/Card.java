package dev.larry.inicio;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.HashMap;
import java.util.Map;

/**
 * Tarjeta de app con aspecto de cristal: banner con esquinas redondeadas, borde de luz, reflejo
 * diagonal y, al enfocarla, halo del color de la app, ampliación y nombre debajo.
 * Dibuja fuera de la tarjeta (halo y nombre), así que la vista incluye ese margen.
 */
final class Card extends View {
    static final int CAPTION_NEVER = 0, CAPTION_FOCUS = 1, CAPTION_ALWAYS = 2;

    interface FocusListener { void onCardFocus(Card c, boolean has); }

    final String key;
    private final String label;
    private final Bitmap banner;     // ya escalado a w × h
    private final Drawable icon;     // solo si no hay banner
    private final int glow;
    private final int w, h, padX, padTop, padBottom, captionMode;
    private int radius;
    private final float d;
    private final RectF body = new RectF(), rimRect = new RectF();
    static final float FOCUS_SCALE = 1.045f;
    private String captionText;
    private final Paint bannerPaint, glassPaint, rimPaint, sheenPaint, glowPaint, movePaint;
    private final TextPaint captionPaint, innerPaint;
    private FocusListener listener;
    private ValueAnimator anim;
    private float f;                 // foco 0..1
    private boolean moving;
    /** Estilo «Ambilight»: sin halo propio (la luz la pone {@link Light}), atenuada sin foco, filo fino. */
    private boolean ambi;
    private final Paint dimPaint = new Paint(Paint.ANTI_ALIAS_FLAG), shadowPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Matrix bannerMatrix = new Matrix();
    private BitmapShader bannerShader;
    /** Paralaje (estilo Apple TV): al llegar el foco, el banner se desliza dentro de la tarjeta y se asienta. */
    private float parX;
    private ValueAnimator parAnim;

    // --- firma «luz que recorre el cristal» ---
    private final Paint glintPaint = new Paint(Paint.ANTI_ALIAS_FLAG), tracePaint = new Paint(Paint.ANTI_ALIAS_FLAG),
            ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix fxMatrix = new Matrix();
    private final RectF ringRect = new RectF();
    private Shader glintShader, traceShader;
    private float glintT = -1, traceT = -1, ringT = -1;   // -1: en reposo
    private int glintDir = 1;                              // 1 izquierda→derecha, -1 al revés
    private ValueAnimator glintAnim, traceAnim, ringAnim, floatAnim;
    // «Trazo» (Ambilight y Órbita; maqueta firetv/diseno/foco/propuesta-2.html): una luz recorre una vez el contorno, por
    // fuera de la tarjeta, y deja un borde tenue; al pulsar, el contorno entero se enciende
    private static final float EDGE_OUT = 4.25f, EDGE_W = 1.5f;   // px reales: a 5 px de la tarjeta, 1,5 px de grosor
    private static final android.view.animation.Interpolator TRACE =
            new android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f);
    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF edgeRect = new RectF();
    private Shader ambiTrace;

    // las máscaras de halo solo dependen del tamaño: se comparten entre todas las tarjetas
    private static final Map<String, Bitmap> GLOW_MASKS = new HashMap<>();
    private static final int GLOW = 34;   // alcance del halo (dp)

    Card(Context ctx, String key, String label, Bitmap banner, Drawable icon, int glow,
         int w, int h, int captionMode, boolean animate) {
        super(ctx);
        this.key = key;
        this.label = label;
        this.banner = banner;
        this.icon = icon;
        this.glow = glow;
        this.w = w;
        this.h = h;
        this.captionMode = captionMode;
        d = ctx.getResources().getDisplayMetrics().density;
        padX = dp(36);
        padTop = dp(24);
        padBottom = dp(52);
        radius = dp(6);   // esquinas sobrias
        durationScale = animate ? 1f : 0f;
        body.set(padX, padTop, padX + w, padTop + h);
        rimRect.set(padX + 1, padTop + 1, padX + w - 1, padTop + h - 1);

        bannerPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (banner != null) {
            BitmapShader s = new BitmapShader(banner, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            // el banner viene rasterizado al tamaño ampliado (con foco): en reposo se reduce, nunca se amplía
            m.setTranslate(padX, padTop);
            m.preScale(w / (float) banner.getWidth(), h / (float) banner.getHeight());
            s.setLocalMatrix(m);
            bannerPaint.setShader(s);
            bannerShader = s;
        }
        glassPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(2f);   // 2 px exactos, alineados a píxel (ver rimRect)
        final float r = Motion.reflect;
        final float rr = 0.6f + 0.4f * r;   // el borde de luz se atenúa menos que los reflejos
        rimPaint.setShader(new LinearGradient(0, padTop, 0, padTop + h,
                new int[]{Theme.white(0.55f * rr), Theme.white(0.16f * rr), Theme.white(0.30f * rr)},
                new float[]{0, 0.6f, 1}, Shader.TileMode.CLAMP));
        sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        sheenPaint.setShader(new LinearGradient(padX, padTop, padX + w * 0.75f, padTop + h,
                new int[]{Theme.white(0.30f * r), Theme.white(0.06f * r), 0}, new float[]{0, 0.35f, 0.62f}, Shader.TileMode.CLAMP));
        glowPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
        movePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        movePaint.setStyle(Paint.Style.STROKE);
        movePaint.setStrokeCap(Paint.Cap.ROUND);
        movePaint.setStrokeJoin(Paint.Join.ROUND);
        movePaint.setStrokeWidth(dp(2.5f));

        captionPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG);
        captionPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        captionPaint.setTextSize(dp(14));
        captionPaint.setTextAlign(Paint.Align.CENTER);
        captionPaint.setColor(Theme.white(0.92f));
        captionPaint.setShadowLayer(dp(6), 0, dp(1), 0x99000000);
        innerPaint = new TextPaint(captionPaint);
        innerPaint.setTextSize(dp(13));
        innerPaint.clearShadowLayer();

        // destello: franja de luz inclinada 18°, transparente en los extremos (solo pinta dentro del cristal)
        // dos reflejos, como en un cristal grueso: franja principal ancha y una línea fina detrás
        float band = w * 0.42f;
        double ang = Math.toRadians(18);
        glintShader = new LinearGradient(0, 0, (float) (band * Math.cos(ang)), (float) (band * Math.sin(ang)),
                new int[]{0, Theme.white(0.08f * r), Theme.white(0.44f * r), Theme.white(0.08f * r), 0, Theme.white(0.30f * r), 0},
                new float[]{0, 0.22f, 0.38f, 0.54f, 0.66f, 0.72f, 0.78f}, Shader.TileMode.CLAMP);
        glintPaint.setShader(glintShader);
        // trazo de energía: cometa del color de la app (cabeza casi blanca) que da una vuelta al borde
        int head = Theme.withAlpha(Theme.lerp(0xFFFFFFFF, glow | 0xFF000000, 0.35f), 0.55f + 0.45f * r);
        traceShader = new android.graphics.SweepGradient(body.centerX(), body.centerY(),
                new int[]{0, 0, Theme.withAlpha(glow, 0.55f * r), head, 0},
                new float[]{0, 0.62f, 0.9f, 0.985f, 1f});
        tracePaint.setShader(traceShader);
        tracePaint.setStyle(Paint.Style.STROKE);
        tracePaint.setStrokeWidth(dp(1.6f));
        ringPaint.setStyle(Paint.Style.STROKE);

        setFocusable(true);
        setPivotX(padX + w / 2f);
        setPivotY(padTop + h / 2f);
    }

    private final float durationScale;

    void setFocusListener(FocusListener l) { listener = l; }

    /**
     * Entrada en cascada: transparencia y caída propias, separadas de las animaciones de foco (que
     * cancelan las de la vista). El desplazamiento se aplica al dibujar.
     */
    private float enterDy;

    void setEntrance(float alpha, float dy) {
        setAlpha(alpha);
        if (dy != enterDy) { enterDy = dy; invalidate(); }
    }

    void setAmbilight() {
        ambi = true;
        radius = dp(9);
        dimPaint.setColor(0xFF000000);
        shadowPaint.setColor(0xFF000000);
        // el trazo: una punta de luz blanca y, detrás, el color de la app que se apaga (70° de los 360°). En una
        // línea de 1,5 px el color se diluye: va casi puro (90 %) para que se lea como el de la carátula
        int tint = Theme.lerp(0xFFFFFFFF, glow | 0xFF000000, 0.9f);
        ambiTrace = new android.graphics.SweepGradient(body.centerX(), body.centerY(),
                new int[]{0x00FFFFFF, tint & 0x00FFFFFF, tint, Theme.white(0.85f), 0x00FFFFFF},
                new float[]{0, 0.01f, 46 / 360f, 62 / 360f, 70 / 360f});
        edgeRect.set(body.left - EDGE_OUT, body.top - EDGE_OUT, body.right + EDGE_OUT, body.bottom + EDGE_OUT);
        edgePaint.setStyle(Paint.Style.STROKE);
        edgePaint.setStrokeWidth(EDGE_W);
        invalidate();
    }

    /** Rectángulo de la tarjeta dentro de la vista (sin el margen del halo y del nombre). */
    Rect body() { return new Rect((int) body.left, (int) body.top, (int) body.right, (int) body.bottom); }

    int padTop() { return padTop; }
    int padBottom() { return padBottom; }

    /** Margen transparente alrededor de la tarjeta (para colocar las vistas solapadas). */
    int padX() { return padX; }

    void setMoving(boolean m) {
        moving = m;
        if (floatAnim != null) floatAnim.cancel();
        if (m && durationScale > 0) {
            // flota: sube y baja 4 dp, respiración lenta
            floatAnim = ValueAnimator.ofFloat(0f, 1f);
            floatAnim.setDuration(1100);
            floatAnim.setRepeatCount(ValueAnimator.INFINITE);
            floatAnim.setRepeatMode(ValueAnimator.REVERSE);
            floatAnim.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
            floatAnim.addUpdateListener(a -> {
                setTranslationY(-dp(4) * (float) a.getAnimatedValue());
                invalidate();
            });
            floatAnim.start();
        } else {
            setTranslationY(0);
        }
        invalidate();
    }

    /** Onda de luz del color de la app al pulsarla. */
    void pulse() {
        if (durationScale == 0) return;
        if (ringAnim != null) ringAnim.cancel();
        ringAnim = ValueAnimator.ofFloat(0f, 1f);
        ringAnim.setDuration(ambi ? 900 : 560);   // en Ambilight, el contorno se enciende y se queda mientras se abre la app
        ringAnim.setInterpolator(Motion.FADE);
        ringAnim.addUpdateListener(a -> {
            ringT = (float) a.getAnimatedValue();
            invalidate();
        });
        ringAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator x) { ringT = -1; invalidate(); }
        });
        ringAnim.start();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(w + padX * 2, padTop + h + padBottom);
    }

    /** Fundidos sin capa intermedia (el halo y el reflejo apenas se solapan con el banner). */
    @Override
    public boolean hasOverlappingRendering() { return false; }

    private boolean longFired;

    /**
     * Pulsación larga de OK = menú de la app. Se detecta por las repeticiones de la tecla (lo que
     * envía cualquier mando al mantenerla) en vez de por el temporizador de la vista.
     */
    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (isConfirm(code)) {
            if (e.getRepeatCount() == 0) {
                longFired = false;
                return true;
            }
            if (!longFired) {
                longFired = true;
                performLongClick();
            }
            return true;
        }
        return super.onKeyDown(code, e);
    }

    @Override
    public boolean onKeyUp(int code, KeyEvent e) {
        if (isConfirm(code)) {
            if (!longFired && !e.isCanceled()) performClick();
            longFired = false;
            return true;
        }
        return super.onKeyUp(code, e);
    }

    private static boolean isConfirm(int code) {
        return code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == KeyEvent.KEYCODE_BUTTON_A;
    }

    @Override
    protected void onFocusChanged(boolean gain, int direction, Rect previous) {
        super.onFocusChanged(gain, direction, previous);
        if (anim != null) anim.cancel();
        // la escala va por el hilo de render (ViewPropertyAnimator sin oyentes): fluida aunque el
        // hilo principal esté ocupado. Al entrar, un leve rebote elástico; al salir, suave.
        long dur = (long) ((gain ? 320 : 180) * durationScale);
        float target = gain ? FOCUS_SCALE : 1f;
        animate().cancel();
        // inercia: la tarjeta llega girada unos grados en el sentido del movimiento y se nivela
        float tiltY = 0, tiltX = 0;
        if (gain && previous != null && durationScale > 0) {
            float dx = previous.centerX() - getWidth() / 2f, dy = previous.centerY() - getHeight() / 2f;
            if (Math.abs(dx) >= Math.abs(dy)) tiltY = dx < 0 ? 4.5f : -4.5f; else tiltX = dy < 0 ? -3.5f : 3.5f;
            glintDir = dx > 0 ? -1 : 1;
        } else if (gain) {
            glintDir = 1;
        }
        // inercia en 2D (la 3D cuesta demasiado a esta GPU): llega unos píxeles desde el lado por el que
        // entra el foco y se asienta con el mismo rebote que la escala
        if (gain && durationScale > 0 && !moving && !ambi) {
            setTranslationX(tiltY == 0 ? 0 : (tiltY > 0 ? -dp(7) : dp(7)));
            setTranslationY(tiltX == 0 ? 0 : (tiltX > 0 ? dp(5) : -dp(5)));
        }
        animate().scaleX(target).scaleY(target).translationX(0).translationY(moving ? getTranslationY() : 0)
                .setDuration(ambi ? (long) ((gain ? 340 : 260) * durationScale) : gain ? (long) (440 * durationScale) : dur)
                .setInterpolator(ambi ? Motion.MOVE : gain ? new android.view.animation.OvershootInterpolator(1.1f) : new DecelerateInterpolator(1.6f))
                .start();
        if (dur == 0) {
            setScaleX(target);
            setScaleY(target);
        }
        if (gain && durationScale > 0) startLightFx();
        if (ambi && gain && durationScale > 0 && previous != null && bannerShader != null) {
            float dx = previous.centerX() - getWidth() / 2f;
            if (parAnim != null) parAnim.cancel();
            // llega desplazado hacia donde venía el foco y se asienta despacio
            parAnim = ValueAnimator.ofFloat(dx < 0 ? -1f : 1f, 0f);
            parAnim.setDuration((long) (620 * durationScale));
            parAnim.setInterpolator(Motion.ENTER);
            parAnim.addUpdateListener(a -> { parX = (float) a.getAnimatedValue(); updateBanner(); invalidate(); });
            parAnim.start();
        }
        if (!gain) stopLightFx();
        // halo, reflejo, borde y nombre: brillo propio, algo más rápido que la escala
        anim = ValueAnimator.ofFloat(f, gain ? 1f : 0f);
        anim.setDuration((long) ((gain ? 240 : 160) * durationScale));
        anim.setInterpolator(new DecelerateInterpolator(1.8f));
        anim.addUpdateListener(a -> setFocusAmount((float) a.getAnimatedValue()));
        anim.start();
        if (listener != null) listener.onCardFocus(this, gain);
    }

    /** Destello que cruza el cristal y cometa que recorre el borde: una sola vez por llegada del foco. */
    private void startLightFx() {
        stopLightFx();
        if (ambi) {
            // Trazo: una vuelta al contorno en 1 s; sin destello
            traceAnim = ValueAnimator.ofFloat(0f, 1f);
            traceAnim.setDuration(1000);
            traceAnim.setInterpolator(TRACE);
            traceAnim.addUpdateListener(a -> { traceT = (float) a.getAnimatedValue(); invalidate(); });
            traceAnim.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator x) { traceT = -1; invalidate(); }
            });
            traceAnim.start();
            return;
        }
        glintAnim = ValueAnimator.ofFloat(0f, 1f);
        glintAnim.setStartDelay(60);
        glintAnim.setDuration(520);
        glintAnim.setInterpolator(Motion.MOVE);
        glintAnim.addUpdateListener(a -> { glintT = (float) a.getAnimatedValue(); invalidate(); });
        glintAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator x) { glintT = -1; invalidate(); }
        });
        glintAnim.start();
        if (ambi) return;   // en Ambilight solo el destello: menos es más
        traceAnim = ValueAnimator.ofFloat(0f, 1f);
        traceAnim.setStartDelay(30);
        traceAnim.setDuration(760);
        traceAnim.setInterpolator(Motion.MOVE);
        traceAnim.addUpdateListener(a -> { traceT = (float) a.getAnimatedValue(); invalidate(); });
        traceAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator x) { traceT = -1; invalidate(); }
        });
        traceAnim.start();
    }

    private void stopLightFx() {
        if (glintAnim != null) glintAnim.cancel();
        if (traceAnim != null) traceAnim.cancel();
        glintT = traceT = -1;
    }

    private void setFocusAmount(float v) {
        f = v;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (ambi) { drawAmbilight(c); return; }
        // 1. halo de color bajo la tarjeta
        if (f > 0.01f && glow != 0) {
            Bitmap mask = glowMask();
            int g = dp(GLOW);
            glowPaint.setColor(glow);
            glowPaint.setAlpha((int) (f * 210));
            c.drawBitmap(mask, padX - g, padTop - g + dp(14), glowPaint);
        }

        // 2. cuerpo: banner o cristal con icono
        if (banner != null) {
            c.drawRoundRect(body, radius, radius, bannerPaint);
        } else {
            glassPaint.setColor(Theme.white(0.075f + 0.06f * f));
            c.drawRoundRect(body, radius, radius, glassPaint);
            if (icon != null) {
                int s = (int) (h * 0.40f), cx = (int) body.centerX(), top = (int) (body.top + h * 0.17f);
                icon.setBounds(cx - s / 2, top, cx + s / 2, top + s);
                icon.draw(c);
            }
            innerPaint.setAlpha((int) (200 + 55 * f));
            String t = TextUtils.ellipsize(label, innerPaint, w - dp(16), TextUtils.TruncateAt.END).toString();
            c.drawText(t, body.centerX(), body.bottom - h * 0.13f, innerPaint);
        }

        // 3. reflejo de cristal (más visible con foco) y borde de luz
        sheenPaint.setAlpha((int) (70 + 150 * f));
        c.drawRoundRect(body, radius, radius, sheenPaint);
        rimPaint.setAlpha((int) (120 + 135 * f));
        c.drawRoundRect(rimRect, radius - 1, radius - 1, rimPaint);

        // 3b. destello que cruza el cristal (campana de intensidad: nace, brilla, se apaga)
        if (glintT >= 0) {
            float band = w * 0.42f, travel = w + band * 1.6f;
            float x = glintDir > 0 ? body.left - band * 1.2f + travel * glintT : body.right + band * 0.4f - travel * glintT;
            fxMatrix.setTranslate(x, body.top);
            glintShader.setLocalMatrix(fxMatrix);
            glintPaint.setAlpha((int) (255 * Math.sin(Math.PI * glintT)));
            c.drawRoundRect(body, radius, radius, glintPaint);
        }
        // 3c. cometa de energía: una vuelta al borde que arranca arriba y se desvanece al final
        if (traceT >= 0) {
            fxMatrix.setRotate(-90 + 360 * glintDir * traceT, body.centerX(), body.centerY());
            if (glintDir < 0) fxMatrix.preScale(-1, 1, body.centerX(), body.centerY());
            traceShader.setLocalMatrix(fxMatrix);
            float fade = traceT < 0.15f ? traceT / 0.15f : traceT > 0.75f ? (1 - traceT) / 0.25f : 1f;
            // pasada ancha y tenue (halo del cometa) + pasada fina y brillante
            tracePaint.setStrokeWidth(dp(5));
            tracePaint.setAlpha((int) (70 * fade));
            c.drawRoundRect(rimRect, radius - 1, radius - 1, tracePaint);
            tracePaint.setStrokeWidth(dp(1.8f));
            tracePaint.setAlpha((int) (255 * fade));
            c.drawRoundRect(rimRect, radius - 1, radius - 1, tracePaint);
        }
        // 3d. onda al pulsar: aro del color de la app que se expande y se apaga
        if (ringT >= 0) {
            float grow = dp(18) * ringT;
            ringRect.set(body.left - grow, body.top - grow, body.right + grow, body.bottom + grow);
            ringPaint.setStrokeWidth(dp(1) + dp(2.5f) * (1 - ringT));
            ringPaint.setColor(Theme.withAlpha(Theme.lerp(0xFFFFFFFF, glow | 0xFF000000, 0.5f), 0.85f * (1 - ringT)));
            c.drawRoundRect(ringRect, radius + grow, radius + grow, ringPaint);
        }

        // 4. modo mover: flechas a los lados (laten con la flotación)
        if (moving) {
            float beat = floatAnim != null ? (float) floatAnim.getAnimatedValue() : 0f;
            movePaint.setColor(Theme.white(0.6f + 0.4f * beat));
            float cy = body.centerY(), a = dp(7), gap = dp(14) + dp(3) * beat;
            Path p = new Path();
            p.moveTo(body.left - gap, cy - a);
            p.lineTo(body.left - gap - a, cy);
            p.lineTo(body.left - gap, cy + a);
            p.moveTo(body.right + gap, cy - a);
            p.lineTo(body.right + gap + a, cy);
            p.lineTo(body.right + gap, cy + a);
            c.drawPath(p, movePaint);
        }

        // 5. nombre bajo la tarjeta
        float ca = captionMode == CAPTION_ALWAYS ? 0.55f + 0.45f * f : captionMode == CAPTION_FOCUS ? f : 0f;
        if (ca > 0.01f && banner != null) {
            captionPaint.setAlpha((int) (ca * 255));
            if (captionText == null) captionText = TextUtils.ellipsize(label, captionPaint, w + padX, TextUtils.TruncateAt.END).toString();
            c.drawText(captionText, body.centerX(), body.bottom + dp(28) - (1 - f) * dp(5), captionPaint);
        }
    }

    /** Desplaza el banner dentro de la tarjeta (ampliándolo lo justo para que no asome el borde). */
    private void updateBanner() {
        float off = parX * w * 0.022f, zoom = 1 + Math.abs(parX) * 0.05f;
        bannerMatrix.setTranslate(padX + off, padTop);
        bannerMatrix.preScale(zoom, zoom, w / 2f, h / 2f);
        bannerMatrix.preScale(w / (float) banner.getWidth(), h / (float) banner.getHeight());
        bannerShader.setLocalMatrix(bannerMatrix);
    }

    /** Tarjeta Ambilight: sombra que la eleva, banner, velo sin foco, borde tenue y el trazo de luz al llegar el foco. */
    private void drawAmbilight(Canvas c) {
        if (enterDy != 0) c.translate(0, enterDy);
        if (f > 0.01f) {
            // sombra suave bajo la tarjeta: con foco «flota» sobre la luz
            Bitmap mask = glowMask();
            int g = dp(GLOW);
            shadowPaint.setAlpha((int) (f * 150));
            c.drawBitmap(mask, padX - g, padTop - g + dp(12), shadowPaint);
        }
        if (banner != null) {
            c.drawRoundRect(body, radius, radius, bannerPaint);
        } else {
            glassPaint.setColor(Theme.white(0.07f + 0.05f * f));
            c.drawRoundRect(body, radius, radius, glassPaint);
            if (icon != null) {
                int s = (int) (h * 0.40f), cx = (int) body.centerX(), top = (int) (body.top + h * 0.17f);
                icon.setBounds(cx - s / 2, top, cx + s / 2, top + s);
                icon.draw(c);
            }
            innerPaint.setAlpha((int) (200 + 55 * f));
            String t = TextUtils.ellipsize(label, innerPaint, w - dp(16), TextUtils.TruncateAt.END).toString();
            c.drawText(t, body.centerX(), body.bottom - h * 0.13f, innerPaint);
        }
        // sin foco se retira: velo oscuro (más barato que un filtro de color y sin recompilar sombreadores)
        float veil = 0.16f * (1 - f);
        if (veil > 0.005f) {
            dimPaint.setAlpha((int) (255 * veil));
            c.drawRoundRect(body, radius, radius, dimPaint);
        }
        float er = radius + EDGE_OUT;
        // borde tenue: lo deja el trazo en la segunda mitad de su vuelta; al pulsar, se enciende entero
        float edge = 0.14f * f * (traceT >= 0 ? Light.clamp01((traceT - 0.5f) / 0.5f) : 1f);
        if (ringT >= 0) {
            float on = ringT < 0.2f ? ringT / 0.2f : ringT > 0.7f ? (1 - ringT) / 0.3f : 1f;
            edge = Math.max(edge, 0.75f * on);
        }
        if (edge > 0.004f) {
            edgePaint.setColor(Theme.white(edge));
            c.drawRoundRect(edgeRect, er, er, edgePaint);
        }
        if (traceT >= 0 && ambiTrace != null) {
            // empieza arriba, 60° antes de las doce, y da la vuelta en el sentido de las agujas
            fxMatrix.setRotate(-150 + 360 * traceT, body.centerX(), body.centerY());
            ambiTrace.setLocalMatrix(fxMatrix);
            float fade = traceT < 0.12f ? traceT / 0.12f : traceT > 0.8f ? (1 - traceT) / 0.2f : 1f;
            tracePaint.setShader(ambiTrace);
            tracePaint.setStrokeWidth(EDGE_W);
            tracePaint.setAlpha((int) (255 * fade * f));
            c.drawRoundRect(edgeRect, er, er, tracePaint);
        }
        if (moving) {
            float beat = floatAnim != null ? (float) floatAnim.getAnimatedValue() : 0f;
            movePaint.setColor(Theme.white(0.6f + 0.4f * beat));
            float cy = body.centerY(), a = dp(7), gap = dp(14) + dp(3) * beat;
            Path p = new Path();
            p.moveTo(body.left - gap, cy - a);
            p.lineTo(body.left - gap - a, cy);
            p.lineTo(body.left - gap, cy + a);
            p.moveTo(body.right + gap, cy - a);
            p.lineTo(body.right + gap + a, cy);
            p.lineTo(body.right + gap, cy + a);
            c.drawPath(p, movePaint);
        }
    }

    private Bitmap glowMask() {
        String k = w + "x" + h;
        Bitmap m = GLOW_MASKS.get(k);
        if (m == null) {
            int g = dp(GLOW);
            m = Bitmap.createBitmap(w + g * 2, h + g * 2, Bitmap.Config.ALPHA_8);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setMaskFilter(new BlurMaskFilter(g * 0.62f, BlurMaskFilter.Blur.NORMAL));
            int in = dp(4);
            new Canvas(m).drawRoundRect(new RectF(g + in, g + in, g + w - in, g + h - in), radius, radius, p);
            GLOW_MASKS.put(k, m);
        }
        return m;
    }

    private int dp(float v) { return (int) (v * d + 0.5f); }
}
