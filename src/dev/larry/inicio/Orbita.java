package dev.larry.inicio;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * Distribución «Órbita»: la app con foco en el centro, grande, y las demás a los lados, cada vez más
 * pequeñas y apagadas. Es un anillo sin fin: cada app tiene una copia visual, de modo que siempre hay
 * tarjeta a izquierda y derecha y el giro es continuo (nunca salta de un lado a otro a la vista).
 * Bajo cada tarjeta, un suelo pulido (reflejo, sombra de contacto); bajo la central, un charco de luz.
 *
 * Solo la tarjeta del centro puede tener foco: izquierda y derecha giran el anillo; arriba va a la cabecera.
 */
final class Orbita extends FrameLayout {

    // huecos (dp, escala, opacidad) por distancia al centro: 0, 1, 2, 3 (a partir de 3, invisible)
    private static final float[] SX = {0, 290, 470, 600}, SS = {1, 0.62f, 0.42f, 0.3f}, SO = {1, 0.5f, 0.18f, 0};
    private static final long MOVE_MS = 560;

    /** La tarjeta del centro ha cambiado. */
    interface OnCenter { void center(Card card); }

    private final float d, cy;                                       // cy: centro vertical de la central (px)
    private final List<FrameLayout> slots = new ArrayList<>();       // anillo: 2 posiciones por app (original y copia)
    private final List<Card> cards = new ArrayList<>();              // la tarjeta de cada posición
    private final List<Card> real = new ArrayList<>();               // las tarjetas reales (con foco y acciones)
    private final List<View> floors = new ArrayList<>();             // el suelo (reflejo y sombra) de cada posición, o null
    private final java.util.Map<Bitmap, Bitmap> floorCache = new java.util.HashMap<>();   // original y copia comparten suelo
    private int c;                                                   // posición del centro, en [0, L)
    private float p;                                                 // posición animada del anillo (en posiciones)
    private ValueAnimator move;
    private OnCenter onCenter;

    // giro continuo al mantener ←/→: velocidad en posiciones por segundo, sube con suavidad hasta VMAX
    private static final float V0 = 2.5f, VMAX = 8f, RAMP_MS = 1600f;
    private static final android.view.animation.Interpolator LAND = new android.view.animation.DecelerateInterpolator();
    private boolean spinning;
    private int spinDir;
    private float vel;
    private long spinStart, lastFrame, lastKey;
    private float spinFrom;                     // velocidad con la que entra el giro continuo (sin tirón)
    // velocidad real del anillo (posiciones/s), medida en cada fotograma de las animaciones
    private float vNow;
    private long lastPT;
    private final Runnable spinTick = this::spinStep;

    // charco de luz bajo la central
    private final Paint pool = new Paint();
    private final RadialGradient poolShader;
    private final Matrix pm = new Matrix();
    private int poolFrom, poolTo, poolFilter;
    private float poolT = 1, poolLevel;
    private ValueAnimator poolAnim, levelAnim;

    Orbita(Context ctx, float centerY) {
        super(ctx);
        d = ctx.getResources().getDisplayMetrics().density;
        cy = centerY;
        setClipChildren(false);
        setClipToPadding(false);
        setWillNotDraw(false);
        poolShader = new RadialGradient(0, 0, 1, new int[]{0xFFFFFFFF, 0x66FFFFFF, 0x00FFFFFF}, new float[]{0, 0.5f, 1}, Shader.TileMode.CLAMP);
        pool.setShader(poolShader);
    }

    void setOnCenter(OnCenter l) { onCenter = l; }

    /**
     * Añade una posición del anillo.
     * @param card    tarjeta (la original o su copia visual)
     * @param primary true si es la original (la que tiene foco y acciones)
     * @param banner  banner rasterizado, para el suelo (null: sin reflejo)
     */
    void add(Card card, boolean primary, Bitmap banner, int w, int h) {
        // sin capa aparte al aplicar la opacidad: tarjeta y suelo solo se solapan 2 dp (ahorra una capa por hueco y fotograma)
        FrameLayout slot = new FrameLayout(getContext()) {
            @Override public boolean hasOverlappingRendering() { return false; }
        };
        slot.setClipChildren(false);
        slot.setClipToPadding(false);
        slot.addView(card, new LayoutParams(-2, -2));
        Reflejo r = null;
        if (banner != null) {
            Bitmap fb = floorCache.get(banner);
            if (fb == null) { fb = Reflejo.make(banner, w, h, d); floorCache.put(banner, fb); }
            r = new Reflejo(getContext(), fb);
            LayoutParams lp = new LayoutParams(w, r.height());
            lp.leftMargin = card.padX();
            lp.topMargin = card.padTop() + h - Math.round(2 * d);   // la sombra de contacto empieza 2 dp dentro
            slot.addView(r, 0, lp);
        }
        // el centro de la tarjeta (sin el margen del halo) es el punto fijo de la escala
        slot.setPivotX(card.padX() + w / 2f);
        slot.setPivotY(card.padTop() + h / 2f);
        addView(slot, new LayoutParams(-2, -2));
        slots.add(slot);
        floors.add(r);
        cards.add(card);
        card.setFocusable(false);
        if (primary) real.add(card);
    }

    /** Todas las tarjetas, de la central hacia fuera: el orden en que se encienden al volver a Inicio. */
    List<Card> entranceOrder() {
        List<Card> out = new ArrayList<>(cards);
        java.util.Collections.sort(out, (a, b) -> Float.compare(Math.abs(rel(cards.indexOf(a))), Math.abs(rel(cards.indexOf(b)))));
        return out;
    }

    /** Opacidad del suelo de una tarjeta (para que se funda con ella al entrar). */
    void floorAlpha(Card card, float a) {
        int i = cards.indexOf(card);
        View f = i < 0 ? null : floors.get(i);
        if (f != null) f.setAlpha(a);
    }

    /** Tarjetas reales (una por app), en el orden de la configuración. */
    List<Card> real() { return real; }

    /** Centra una app real (sin animar al arrancar o al volver). Ella recibe el foco después. */
    void centerOn(Card primary, boolean animate) {
        int i = real.indexOf(primary);
        if (i >= 0) go(i, animate, 0);
    }

    Card center() { return cards.isEmpty() ? null : cards.get(c); }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        // cada hueco, centrado en (mitad del ancho, cy): el movimiento es solo de transformaciones
        for (int i = 0; i < slots.size(); i++) {
            FrameLayout s = slots.get(i);
            Card card = cards.get(i);
            int left = Math.round(getWidth() / 2f - card.padX() - (card.getMeasuredWidth() - 2 * card.padX()) / 2f);
            int top = Math.round(cy - card.padTop() - (card.getMeasuredHeight() - card.padTop() - card.padBottom()) / 2f);
            s.layout(left, top, left + s.getMeasuredWidth(), top + s.getMeasuredHeight());
        }
        place();
    }

    /** Distancia (con signo, en posiciones) de la posición i al centro animado, por el camino corto. */
    private float rel(int i) {
        return wrap(i - p, cards.size());
    }

    /** Lleva una distancia al intervalo (-L/2, L/2]: el camino más corto alrededor del anillo. */
    private static float wrap(float x, int L) {
        if (L <= 0) return 0;
        float r = x % L;
        if (r < 0) r += L;
        if (r > L / 2f) r -= L;
        return r;
    }

    private void place() {
        for (int i = 0; i < slots.size(); i++) {
            float r = rel(i), a = Math.min(3, Math.abs(r));
            int k = Math.min(2, (int) a);
            float f = a - k, sg = Math.signum(r);
            float x = SX[k] + (SX[k + 1] - SX[k]) * f, s = SS[k] + (SS[k + 1] - SS[k]) * f, o = SO[k] + (SO[k + 1] - SO[k]) * f;
            // con pocas apps, la posición de enfrente (a media vuelta) cambia de lado: se funde antes de llegar
            o *= Light.clamp01((slots.size() / 2f - Math.abs(r)) / 0.5f);
            FrameLayout v = slots.get(i);
            v.setTranslationX(sg * x * d);
            v.setScaleX(s);
            v.setScaleY(s);
            v.setAlpha(o);
            v.setVisibility(o < 0.01f ? INVISIBLE : VISIBLE);
            v.setTranslationZ(-a);   // las de delante tapan a las de atrás
        }
    }

    /**
     * Gira el anillo hasta la posición t. dir: +1 o -1 si viene de una pulsación (sentido del giro),
     * 0 para el camino más corto.
     */
    private void go(int t, boolean animate, int dir) {
        int L = cards.size();
        if (L == 0) return;
        Card old = cards.get(c);
        boolean hadFocus = old.isFocused();
        c = ((t % L) + L) % L;
        Card now = cards.get(c);

        float steps = wrap(c - p, L);
        if (dir > 0 && steps < 0) steps += L;
        if (dir < 0 && steps > 0) steps -= L;
        final float from = p, to = p + steps;

        if (spinning) { spinning = false; removeCallbacks(spinTick); }
        float vDir = speedNow() * Math.signum(to - from);   // velocidad que lleva, en el sentido del nuevo giro
        if (move != null) move.cancel();
        if (!animate || steps == 0) {
            p = to;
            place();
        } else {
            move = ValueAnimator.ofFloat(0, 1);
            if (vDir > 0.5f) {
                // toque encadenado: sigue a la velocidad que llevaba y frena (Decelerate: v0 = 2·d/duración)
                move.setDuration((long) Math.max(220, Math.min(MOVE_MS, Math.abs(to - from) * 2 / vDir * 1000)));
                move.setInterpolator(LAND);
            } else {
                move.setDuration(MOVE_MS);
                move.setInterpolator(Motion.MOVE);
            }
            move.addUpdateListener(a -> setP(from + (to - from) * (float) a.getAnimatedValue()));
            move.start();
        }

        // foco: solo la central es enfocable. Primero se le da el foco y luego se quita a las demás: al revés, la
        // tarjeta enfocada perdería el foco y este pasaría un instante a la cabecera (animaciones de más)
        now.setFocusable(true);
        if (hadFocus || (now != old && !hasFocusedCard())) now.requestFocus();
        for (Card card : cards) if (card != now) card.setFocusable(false);
        if (isFocusable()) setFocusable(false);   // si se centró a mitad de un giro continuo
        if (onCenter != null) onCenter.center(now);
    }

    /** Mueve el anillo y anota su velocidad (posiciones/s). */
    private void setP(float np) {
        long now = android.os.SystemClock.uptimeMillis();
        if (now > lastPT) vNow = (np - p) * 1000f / (now - lastPT);
        lastPT = now;
        p = np;
        place();
    }

    /** Velocidad con signo que lleva el anillo ahora (0 si está quieto). */
    private float speedNow() {
        if (spinning) return spinDir * vel;
        if (move == null || !move.isRunning()) return 0;
        return android.os.SystemClock.uptimeMillis() - lastPT > 50 ? 0 : vNow;
    }

    private boolean hasFocusedCard() {
        for (Card card : cards) if (card.isFocused()) return true;
        return false;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        // mientras gira, arriba/abajo/OK no hacen nada (el foco lo tiene el anillo hasta soltar)
        if (spinning && (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN
                || k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER)) return true;
        int dir = k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
        if (dir != 0 && cards.size() > 1) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                if (spinning) {
                    lastKey = e.getEventTime();
                    // cambio de sentido sin soltar: vuelve a arrancar desde la velocidad inicial
                    if (dir != spinDir) { spinDir = dir; spinStart = lastKey; spinFrom = 0; vel = 0; }
                    return true;
                }
                if (center() != null && center().isFocused()) {
                    if (e.getRepeatCount() == 0) go(c + dir, true, dir);
                    else startSpin(dir, e.getEventTime());
                    return true;
                }
            } else if (e.getAction() == KeyEvent.ACTION_UP && spinning) {
                land();
                return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    // ------------------------------------------------------------------ giro continuo

    /**
     * Tecla mantenida: el anillo gira con velocidad continua (sin reiniciar la curva en cada repetición).
     * Mientras gira, el foco lo tiene el anillo: así no se disparan el rebote, el destello ni las animaciones
     * de luz y charco de cada app que pasa; la que queda al soltar recibe el foco como siempre.
     */
    private void startSpin(int dir, long now) {
        spinFrom = Math.max(0, speedNow() * dir);
        if (move != null) move.cancel();
        spinning = true;
        spinDir = dir;
        vel = spinFrom;
        spinStart = lastKey = now;
        lastFrame = 0;
        setFocusable(true);
        requestFocus();
        postOnAnimation(spinTick);
    }

    private void spinStep() {
        if (!spinning) return;
        long now = android.os.SystemClock.uptimeMillis();
        // sin repeticiones de la tecla (se perdió el «soltar»): frena igual
        if (now - lastKey > 500) { land(); return; }
        float dt = lastFrame == 0 ? 0 : Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        float r = Light.clamp01((now - spinStart) / RAMP_MS), q = Light.clamp01((now - spinStart) / 250f);
        float target = V0 + (VMAX - V0) * r * r * (3 - 2 * r);
        // los primeros 250 ms enlaza con la velocidad que traía (casi parado al llegar la primera repetición)
        vel = spinFrom + (target - spinFrom) * q * q * (3 - 2 * q);
        p += spinDir * vel * dt;
        int L = cards.size();
        c = ((Math.round(p) % L) + L) % L;
        place();
        postOnAnimation(spinTick);
    }

    /** Suelta: frena desde la velocidad que llevaba hasta la siguiente posición entera y le da el foco. */
    private void land() {
        if (!spinning) return;
        spinning = false;
        removeCallbacks(spinTick);
        float target = spinDir > 0 ? (float) Math.ceil(p) : (float) Math.floor(p);
        // con DecelerateInterpolator la velocidad inicial es 2·distancia/duración: que haya sitio para frenar
        while (Math.abs(target - p) * 2 / Math.max(vel, 0.1f) < 0.18f) target += spinDir;
        final float from = p, to = target;
        long ms = (long) Math.max(180, Math.min(850, Math.abs(to - from) * 2 / Math.max(vel, 0.1f) * 1000));
        int L = cards.size();
        c = ((Math.round(to) % L) + L) % L;
        move = ValueAnimator.ofFloat(0, 1);
        move.setDuration(ms);
        move.setInterpolator(LAND);
        lastPT = android.os.SystemClock.uptimeMillis();
        move.addUpdateListener(a -> setP(from + (to - from) * (float) a.getAnimatedValue()));
        move.start();
        Card now = cards.get(c);
        now.setFocusable(true);
        now.requestFocus();
        for (Card card : cards) if (card != now) card.setFocusable(false);
        setFocusable(false);
        if (onCenter != null) onCenter.center(now);
    }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (!has && spinning) land();
    }

    // ------------------------------------------------------------------ charco de luz

    /** Color de la app central: el charco lo cambia fundiéndolo (700 ms). */
    void poolColor(int color, boolean animate) {
        int cur = currentPool();
        if (poolAnim != null) poolAnim.cancel();
        poolFrom = cur;
        poolTo = color | 0xFF000000;
        if (!animate || poolFrom == 0) { poolFrom = poolTo; poolT = 1; invalidate(); return; }
        poolT = 0;
        poolAnim = ValueAnimator.ofFloat(0, 1);
        poolAnim.setDuration(700);
        poolAnim.setInterpolator(Motion.FADE);
        poolAnim.addUpdateListener(a -> { poolT = (float) a.getAnimatedValue(); invalidate(); });
        poolAnim.start();
    }

    /** Intensidad del charco: 1 con foco en el carrusel, más baja con el foco en la cabecera. */
    void poolLevel(float target, boolean animate) {
        if (levelAnim != null) levelAnim.cancel();
        if (!animate) { poolLevel = target; invalidate(); return; }
        levelAnim = ValueAnimator.ofFloat(poolLevel, target);
        levelAnim.setDuration(target > poolLevel ? 500 : 300);
        levelAnim.setInterpolator(Motion.FADE);
        levelAnim.addUpdateListener(a -> { poolLevel = (float) a.getAnimatedValue(); invalidate(); });
        levelAnim.start();
    }

    /** El charco nace como estaba en la Órbita anterior (al reconstruir con Inicio a la vista). */
    void poolFrom(Orbita o) {
        poolTo = poolFrom = o.currentPool();
        poolT = 1;
        poolLevel = o.poolLevel;
        invalidate();
    }

    private int currentPool() {
        if (poolTo == 0) return 0;
        return Theme.lerp(poolFrom, poolTo, poolT) | 0xFF000000;
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        int col = currentPool();
        float a = 0.16f * poolLevel;
        if (col != 0 && a > 0.004f) {
            // elipse 500 × 120 dp, a ras de suelo bajo la central (difusa: el degradado ya llega a cero)
            float rx = 250 * d, ry = 60 * d, x = getWidth() / 2f, y = cy + 128 * d;
            pm.setScale(rx, ry);
            pm.postTranslate(x, y);
            poolShader.setLocalMatrix(pm);
            if (col != poolFilter) {
                pool.setColorFilter(new android.graphics.PorterDuffColorFilter(col, PorterDuff.Mode.SRC_IN));
                poolFilter = col;
            }
            pool.setAlpha((int) (255 * a));
            canvas.drawRect(x - rx, y - ry, x + rx, y + ry, pool);
        }
        super.dispatchDraw(canvas);
    }

    // ------------------------------------------------------------------ suelo pulido

    /**
     * Suelo pulido bajo una tarjeta, precalculado una vez: reflejo nítido (más oscuro y algo apagado, se
     * desvanece en el primer 28 % de su alto), reflejo difuso que sigue hasta el 40 %, ambos fundidos por
     * los lados, y sombra de contacto. Por fotograma se dibuja un solo bitmap.
     */
    static final class Reflejo extends View {
        private final Bitmap bmp;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);

        Reflejo(Context ctx, Bitmap floor) {
            super(ctx);
            setWillNotDraw(false);
            bmp = floor;
        }

        int height() { return bmp.getHeight(); }

        @Override
        protected void onDraw(Canvas c) { c.drawBitmap(bmp, 0, 0, paint); }

        @Override
        public boolean hasOverlappingRendering() { return false; }

        static Bitmap make(Bitmap banner, int w, int h, float d) {
            int gap = Math.round(5 * d);              // 2 dp de sombra dentro de la tarjeta + 3 dp de aire
            int rh = Math.round(h * 0.46f);
            Bitmap out = Bitmap.createBitmap(w, gap + rh, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);

            // la parte de abajo de la imagen, volteada, con las esquinas de la tarjeta y algo apagada
            Bitmap flip = Bitmap.createBitmap(w, rh, Bitmap.Config.ARGB_8888);
            Canvas fc = new Canvas(flip);
            Paint ip = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
            ColorMatrix cm = new ColorMatrix();
            cm.setSaturation(0.85f);
            ColorMatrix dark = new ColorMatrix();
            dark.setScale(0.8f, 0.8f, 0.8f, 1);
            cm.postConcat(dark);
            ip.setColorFilter(new ColorMatrixColorFilter(cm));
            fc.save();
            fc.scale(1, -1, 0, 0);
            fc.translate(0, -h);
            float rad = 14 * d;
            Path clip = new Path();
            clip.addRoundRect(new RectF(0, 0, w, h), rad, rad, Path.Direction.CW);
            fc.clipPath(clip);
            fc.drawBitmap(banner, null, new RectF(0, 0, w, h), ip);
            fc.restore();

            // reflejo difuso: la misma imagen muy reducida, emborronada y ampliada otra vez
            Bitmap small = Bitmap.createScaledBitmap(flip, Math.max(1, w / 6), Math.max(1, rh / 6), true);
            Backdrop.blur(small, 2);
            Bitmap far = Bitmap.createScaledBitmap(small, w, rh, true);
            small.recycle();
            mask(far, w, rh, new int[]{0x00000000, 0x00000000, 0x33000000, 0x14000000, 0x00000000},
                    new float[]{0, 0.1f, 0.3f, 0.65f, 1});
            mask(flip, w, rh, new int[]{0xB3000000, 0x59000000, 0x1A000000, 0x00000000, 0x00000000},
                    new float[]{0, 0.2f, 0.45f, 0.62f, 1});

            c.drawBitmap(far, 0, gap, null);
            c.drawBitmap(flip, 0, gap, null);
            far.recycle();
            flip.recycle();

            // sombra de contacto: elipse oscura y suave donde la tarjeta toca el suelo
            Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
            float sw = w * 0.44f, sh = 14 * d;
            Matrix m = new Matrix();
            RadialGradient rg = new RadialGradient(0, 0, 1, 0x8C000000, 0x00000000, Shader.TileMode.CLAMP);
            m.setScale(sw, sh);
            m.postTranslate(w / 2f, 0);
            rg.setLocalMatrix(m);
            sp.setShader(rg);
            c.drawRect(w / 2f - sw, 0, w / 2f + sw, sh, sp);
            return out;
        }

        /** Alfa del bitmap = caída vertical (colores dados) × fundido de los lados (10 % a cada lado). */
        private static void mask(Bitmap b, int w, int h, int[] v, float[] pos) {
            Canvas c = new Canvas(b);
            Paint p = new Paint();
            p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            p.setShader(new LinearGradient(0, 0, 0, h, v, pos, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(new LinearGradient(0, 0, w, 0, new int[]{0x00000000, 0xFF000000, 0xFF000000, 0x00000000},
                    new float[]{0, 0.1f, 0.9f, 1}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
        }
    }
}
