package dev.larry.inicio;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Panel lateral de cristal esmerilado: lo que hay detrás se ve desenfocado de verdad (instantánea
 * reducida y desenfocada). Páginas apiladas: Atrás vuelve a la anterior.
 */
final class Sheet extends FrameLayout {
    static final int ACTION = 0, NAV = 1, TOGGLE = 2, RADIO = 3, INPUT = 4;

    static final class Item {
        final String label;
        final int kind;
        Supplier<String> value;
        BooleanSupplier on;
        Runnable action;
        Consumer<String> input;
        String hint;
        int[] swatch;      // muestra de color (temas)
        Bitmap photo;      // foto redonda (cuentas)

        Item(String label, int kind) {
            this.label = label;
            this.kind = kind;
        }
    }

    static final class Page {
        final String title;
        String caption;
        final List<Item> items = new ArrayList<>();
        int focus;

        Page(String title) { this.title = title; }

        Page caption(String c) { caption = c; return this; }

        /** Con etiqueta nula no se añade (para opciones condicionales). */
        Page action(String label, Runnable r) { if (label == null) return this; Item i = new Item(label, ACTION); i.action = r; items.add(i); return this; }

        Page nav(String label, Supplier<String> value, Runnable r) { Item i = new Item(label, NAV); i.value = value; i.action = r; items.add(i); return this; }

        Page toggle(String label, BooleanSupplier on, Runnable flip) { Item i = new Item(label, TOGGLE); i.on = on; i.action = flip; items.add(i); return this; }

        Page radio(String label, BooleanSupplier on, Runnable pick) { Item i = new Item(label, RADIO); i.on = on; i.action = pick; items.add(i); return this; }

        Page swatch(int[] colors) { items.get(items.size() - 1).swatch = colors; return this; }

        Page photo(Bitmap b) { items.get(items.size() - 1).photo = b; return this; }

        Page input(String initial, String hint, Consumer<String> done) {
            Item i = new Item(initial, INPUT);
            i.hint = hint;
            i.input = done;
            items.add(i);
            return this;
        }
    }

    private final float d;
    private final int panelW;
    private final Panel panel;
    private final Column content;
    private boolean transitioning;   // durante el cambio de página se ignoran teclas
    private final ArrayDeque<Page> stack = new ArrayDeque<>();
    private final Runnable onClosed;
    private Theme theme;
    private Bitmap blurred;     // desenfoque fuerte: dentro del panel
    private Bitmap light;       // desenfoque ligero: el resto de la pantalla
    private float shown;            // 0..1 (animación de entrada)
    private boolean closing;
    private final Paint scrim = new Paint();

    /** Avisa cuando el fondo desenfocado tapa por completo la pantalla (para no dibujar lo de debajo). */
    interface CoverListener { void onCovered(boolean covered); }
    private CoverListener cover;

    void setCoverListener(CoverListener l) { cover = l; }

    Sheet(Context ctx, Theme theme, Bitmap light, Bitmap blurred, Runnable onClosed) {
        super(ctx);
        this.theme = theme;
        this.light = light;
        this.blurred = blurred;
        this.onClosed = onClosed;
        d = ctx.getResources().getDisplayMetrics().density;
        panelW = dp(460);
        setWillNotDraw(false);
        setClipChildren(false);
        setFocusable(false);

        panel = new Panel(ctx);
        addView(panel, new LayoutParams(panelW, -1, Gravity.END));
        ScrollView scroll = new ScrollView(ctx);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        scroll.setVerticalFadingEdgeEnabled(false);   // el difuminado del final lo pinta el panel (sin capas)
        scroll.setClipToPadding(false);
        content = new Column(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(40), dp(64), dp(40), dp(48));
        scroll.addView(content, new ViewGroup.LayoutParams(-1, -2));
        panel.addView(scroll, new LayoutParams(-1, -1));
    }

    private boolean animated = true;

    void open(ViewGroup root, Page first, boolean animate) {
        animated = animate;
        root.addView(this, new ViewGroup.LayoutParams(-1, -1));
        stack.push(first);
        // las opciones entran en cascada cuando el panel ya va por la mitad de su recorrido
        render(animate ? 1 : 0, 110);
        animateShown(1f, animate ? OPEN_MS : 0, null);
    }

    void push(Page p) {
        Page cur = stack.peek();
        if (cur != null) cur.focus = focusedIndex();
        stack.push(p);
        transition(1);
    }

    /** Atrás: página anterior, o cierra si es la primera. */
    void back() {
        if (stack.size() > 1) {
            stack.pop();
            transition(-1);
        } else {
            close(true);
        }
    }

    /** La página actual sale hacia un lado y la nueva entra desde el otro, en cascada. */
    private void transition(int dir) {
        if (!animated) {
            render(0, 0);
            return;
        }
        transitioning = true;
        content.hideHighlight();
        content.animate().alpha(0f).translationX(-dir * dp(28)).setDuration(Motion.SHORT - 40)
                .setInterpolator(Motion.EXIT).withEndAction(() -> {
                    content.setAlpha(1f);
                    content.setTranslationX(0);
                    render(dir, 0);
                    transitioning = false;
                }).start();
    }

    void close(boolean animate) {
        if (closing) return;
        closing = true;
        hideKeyboard();
        content.hideHighlight();
        if (cover != null) cover.onCovered(false);
        animateShown(0f, animate ? CLOSE_MS : 0, () -> {
            ViewGroup p = (ViewGroup) getParent();
            if (p != null) p.removeView(this);
            onClosed.run();
            // las capturas desenfocadas (~0,7 MB) se liberan ya, sin esperar al recolector
            final Bitmap l = light, h = blurred;
            light = null;
            blurred = null;
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                if (l != null && !l.isRecycled()) l.recycle();
                if (h != null && !h.isRecycled()) h.recycle();
            }, 400);
        });
    }

    boolean isClosing() { return closing; }

    /** Repinta la página actual (valores cambiados) manteniendo el foco. */
    void refresh() {
        Page cur = stack.peek();
        if (cur == null) return;
        cur.focus = focusedIndex();
        render(0, 0);
    }

    void setTheme(Theme t) {
        theme = t;
        panel.invalidate();
    }

    /** Sustituye la página actual (p. ej. una lista que ha cambiado). */
    void replace(Page p) {
        Page cur = stack.peek();
        if (cur != null) {
            p.focus = Math.min(focusedIndex(), Math.max(0, p.items.size() - 1));
            stack.pop();
        }
        stack.push(p);
        render(0, 0);
    }

    void setBlurred(Bitmap light, Bitmap heavy) {
        this.light = light;
        blurred = heavy;
        invalidate();
        panel.invalidate();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (transitioning || closing) return true;
        if (e.getAction() == KeyEvent.ACTION_UP && (e.getKeyCode() == KeyEvent.KEYCODE_BACK || e.getKeyCode() == KeyEvent.KEYCODE_ESCAPE)) {
            back();
            return true;
        }
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) return true;
        if (e.getAction() == KeyEvent.ACTION_UP && e.getKeyCode() == KeyEvent.KEYCODE_MENU) {
            close(true);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    // ------------------------------------------------------------------ pintado

    /**
     * Fondo: desenfoque ligero que entra con un leve zoom de profundidad (de 1,03 a 1) y algo de sombra;
     * encima, el panel.
     */
    @Override
    protected void dispatchDraw(Canvas c) {
        if (light != null) {
            // el oscurecimiento va en el propio dibujo (filtro de color): una pasada a pantalla completa menos
            int k = Math.round(255 * (1 - 0.22f * shown));
            if (k != dimLevel) {
                blurPaint.setColorFilter(new android.graphics.LightingColorFilter(0xFF000000 | (k << 16) | (k << 8) | k, 0));
                dimLevel = k;
            }
            blurPaint.setAlpha((int) (255 * shown));
            float z = 0.03f * (1 - shown), w = getWidth(), h = getHeight();
            bgRect.set(-w * z / 2, -h * z / 2, w * (1 + z / 2), h * (1 + z / 2));
            c.drawBitmap(light, null, bgRect, blurPaint);
            blurPaint.setAlpha(255);
        }
        if (blurred != null) {
            // esmerilado fuerte solo en la zona del panel (sigue al panel mientras entra)
            float x = panel.getLeft() + panel.getTranslationX();
            c.save();
            c.clipRect(x, panel.getTop(), x + panel.getWidth(), panel.getBottom());
            fullRect.set(0, 0, getWidth(), getHeight());
            android.graphics.ColorFilter cf = blurPaint.getColorFilter();
            blurPaint.setColorFilter(null);
            c.drawBitmap(blurred, null, fullRect, blurPaint);
            blurPaint.setColorFilter(cf);
            c.restore();
        }
        super.dispatchDraw(c);
    }

    private final Paint blurPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final RectF bgRect = new RectF(), fullRect = new RectF();
    private int dimLevel = -1;
    private boolean coverSent;
    private static final long OPEN_MS = 460, CLOSE_MS = 240;

    /**
     * Un único reloj lineal; panel y fondo lo leen con curvas distintas: el fondo se funde antes
     * (300 ms) y el panel desliza con la curva enfática (420 ms). Al cerrar, todo acelera y se va.
     */
    private void animateShown(float to, long ms, Runnable end) {
        boolean opening = to > shown;
        float from = shown;
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(ms);
        a.setInterpolator(null);   // lineal: las curvas se aplican abajo
        a.addUpdateListener(v -> {
            float t = (float) v.getAnimatedValue();
            float p;
            if (opening) {
                shown = from + (to - from) * Motion.FADE.getInterpolation(Motion.clamp01(t * OPEN_MS / 300f));
                p = Motion.ENTER.getInterpolation(Motion.clamp01(t * OPEN_MS / 420f));
            } else {
                shown = from + (to - from) * t;
                p = 1 - Motion.EXIT.getInterpolation(t);
            }
            panel.setTranslationX((1 - p) * panelW);
            if (opening) {
                panel.edgeP = Motion.ENTER.getInterpolation(Motion.clamp01((t * OPEN_MS - 120) / 520f));
                panel.invalidate();
            }
            invalidate();
            if (opening && !coverSent && shown >= 0.999f && cover != null) {
                coverSent = true;
                cover.onCovered(true);
            }
        });
        if (end != null) {
            a.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator x) { end.run(); }
            });
        }
        a.start();
        if (ms == 0) {
            a.end();
        }
    }

    /** El panel: cristal esmerilado (instantánea desenfocada de lo que tiene detrás) + tinte + filo de luz. */
    private final class Panel extends FrameLayout {
        private final Paint tint = new Paint(Paint.DITHER_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG),
                spark = new Paint(Paint.ANTI_ALIAS_FLAG);
        /** 0..1: el filo de luz nace en el centro y se extiende hasta los extremos al abrir. */
        float edgeP = 1f;
        private android.graphics.RadialGradient sparkShader;

        Panel(Context ctx) {
            super(ctx);
            setWillNotDraw(false);
            setClipChildren(false);
        }

        private Shader tintH, tintV, edgeV;
        private Theme shaderTheme;
        private int shaderW, shaderH;

        @Override
        protected void onDraw(Canvas c) {
            // cristal más denso que el fondo desenfocado que tiene debajo, con filo de luz a la izquierda
            int w = getWidth(), h = getHeight();
            if (tintH == null || shaderTheme != theme || shaderW != w || shaderH != h) {
                if (Identidad.activa) {
                    // «Una luz»: el panel es la misma pared oscura de la sala; solo el filo de la izquierda es luz
                    int warm = Identidad.blanco(Identidad.hora());
                    tintH = new LinearGradient(0, 0, w, 0, new int[]{0xD905060A, 0xF205060A}, null, Shader.TileMode.CLAMP);
                    tintV = new LinearGradient(0, 0, 0, h, 0, 0, Shader.TileMode.CLAMP);
                    edgeV = new LinearGradient(0, 0, 0, h, new int[]{Theme.withAlpha(warm, 0.02f), Theme.withAlpha(warm, 0.45f), Theme.withAlpha(warm, 0.02f)},
                            null, Shader.TileMode.CLAMP);
                } else {
                tintH = new LinearGradient(0, 0, w, 0, new int[]{Theme.withAlpha(theme.base0, 0.30f), Theme.withAlpha(theme.base0, 0.58f)},
                        null, Shader.TileMode.CLAMP);
                tintV = new LinearGradient(0, 0, 0, h, Theme.white(0.07f), Theme.white(0.02f), Shader.TileMode.CLAMP);
                edgeV = new LinearGradient(0, 0, 0, h, new int[]{Theme.white(0.04f), Theme.white(0.32f), Theme.white(0.04f)},
                        null, Shader.TileMode.CLAMP);
                }
                shaderTheme = theme;
                shaderW = w;
                shaderH = h;
            }
            c.clipRect(0, 0, w, h);
            tint.setShader(tintH);
            c.drawRect(0, 0, w, h, tint);
            tint.setShader(tintV);
            c.drawRect(0, 0, w, h, tint);
            edge.setShader(edgeV);
            float half = h / 2f * edgeP, cy = h / 2f;
            c.drawRect(0, cy - half, 2, cy + half, edge);
            if (edgeP < 0.999f) {
                // chispas en los extremos mientras el filo crece, y un brillo extra que se apaga
                if (sparkShader == null) sparkShader = new android.graphics.RadialGradient(0, 0, dp(22),
                        new int[]{Theme.white(0.55f * Motion.reflect), Theme.white(0.12f * Motion.reflect), 0}, new float[]{0, 0.35f, 1}, Shader.TileMode.CLAMP);
                spark.setShader(sparkShader);
                spark.setAlpha((int) (255 * (1 - edgeP)));
                for (float yy : new float[]{cy - half, cy + half}) {
                    c.save();
                    c.translate(1, yy);
                    c.drawCircle(0, 0, dp(22), spark);
                    c.restore();
                }
                edge.setAlpha((int) (255 * (1 - edgeP) * 0.8f));
                c.drawRect(0, cy - half, 3, cy + half, edge);
                edge.setAlpha(255);
            }
        }

        private Shader bottomFade;
        private int fadeH;

        /** Difuminado del final de la lista: un degradado fijo encima del contenido (sin capa). */
        @Override
        protected void dispatchDraw(Canvas c) {
            super.dispatchDraw(c);
            int h = getHeight(), fh = dp(56);
            if (bottomFade == null || fadeH != h) {
                bottomFade = new LinearGradient(0, h - fh, 0, h, 0, Theme.withAlpha(theme.base0, 0.85f), Shader.TileMode.CLAMP);
                fadeH = h;
            }
            tint.setShader(bottomFade);
            c.drawRect(0, h - fh, getWidth(), h, tint);
        }
    }

    // ------------------------------------------------------------------ contenido

    /** @param dir 0 sin animación; 1 entra desde la derecha (abrir/avanzar); -1 desde la izquierda (atrás) */
    private void render(int dir, long baseDelay) {
        Page p = stack.peek();
        if (p == null) return;
        content.removeAllViews();
        content.hideHighlight();

        if (stack.size() > 1) {
            TextView crumb = text(stack.toArray(new Page[0])[1].title.toUpperCase(), 11, 0.42f, "sans-serif-medium");
            crumb.setLetterSpacing(0.22f);
            crumb.setPadding(dp(4), 0, 0, dp(8));
            content.addView(crumb);
        }
        TextView title = text(p.title, 30, 0.96f, "sans-serif-light");
        if (dir != 0) {
            // el título entra «comprimiendo» su espaciado: de abierto a su medida
            title.setLetterSpacing(0.16f);
            ValueAnimator tr = ValueAnimator.ofFloat(0.16f, 0f);
            tr.setStartDelay(baseDelay);
            tr.setDuration(560);
            tr.setInterpolator(Motion.ENTER);
            tr.addUpdateListener(a -> title.setLetterSpacing((float) a.getAnimatedValue()));
            tr.start();
        }
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setPadding(dp(2), 0, 0, 0);
        content.addView(title);
        if (p.caption != null) {
            TextView cap = text(p.caption, 13, 0.50f, "sans-serif");
            cap.setPadding(dp(4), dp(8), dp(8), 0);
            cap.setLineSpacing(dp(3), 1f);
            content.addView(cap);
        }
        View spacer = new View(getContext());
        content.addView(spacer, new LinearLayout.LayoutParams(1, dp(26)));

        View toFocus = null;
        int idx = 0;
        for (Item it : p.items) {
            View v = it.kind == INPUT ? inputView(it) : new Row(getContext(), it);
            content.addView(v);
            if (idx == p.focus || toFocus == null) toFocus = v;
            idx++;
        }
        if (toFocus != null) toFocus.requestFocus();
        if (toFocus instanceof EditText) showKeyboard(toFocus);

        long last = 0;
        if (dir != 0) {
            // cascada: cada elemento entra un poco después del anterior (en el hilo de render)
            for (int i = 0; i < content.getChildCount(); i++) {
                View v = content.getChildAt(i);
                long delay = baseDelay + i * Motion.STAGGER;
                v.setAlpha(0f);
                v.setTranslationX(dir * dp(36));
                v.animate().alpha(1f).translationX(0).setStartDelay(delay).setDuration(Motion.LONG - 60)
                        .setInterpolator(Motion.ENTER).start();
                if (v == toFocus) last = delay + 120;
            }
        }
        // la cápsula de selección aparece sobre la opción enfocada cuando esta ya ha llegado
        final View target = toFocus;
        content.postDelayed(() -> { if (target != null && target.isFocused()) content.moveHighlight(target, false); }, last);
    }

    /**
     * Columna de opciones con una única cápsula de selección que se desliza de una a otra
     * (en lugar de que cada opción encienda la suya).
     */
    private final class Column extends LinearLayout {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF hl = new RectF();
        private float top, bottom, alpha;
        private ValueAnimator anim, glintAnim;
        private float glintT = -1;
        private final Paint glint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Shader glintShader;
        private final android.graphics.Matrix gm = new android.graphics.Matrix();
        private Shader shader;
        private int shaderW;

        Column(Context ctx) {
            super(ctx);
            setWillNotDraw(false);
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(2f);
        }

        void hideHighlight() {
            if (anim != null) anim.cancel();
            if (glintAnim != null) glintAnim.cancel();
            glintT = -1;
            alpha = 0;
            invalidate();
        }

        /** Lleva la cápsula hasta la opción; si estaba oculta, aparece ahí mismo con un fundido. */
        void moveHighlight(View row, boolean slide) {
            if (!(row instanceof Row)) {
                hideHighlight();
                return;
            }
            float t1 = row.getTop() + dp(3), b1 = row.getBottom() - dp(3);
            float t0 = top, b0 = bottom, a0 = alpha;
            boolean jump = !slide || alpha < 0.05f;
            if (jump) {
                t0 = t1;
                b0 = b1;
            }
            final float ft0 = t0, fb0 = b0;
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(jump ? Motion.SHORT : Motion.MEDIUM - 60);
            anim.setInterpolator(Motion.MOVE);
            anim.addUpdateListener(v -> {
                float k = (float) v.getAnimatedValue();
                top = ft0 + (t1 - ft0) * k;
                bottom = fb0 + (b1 - fb0) * k;
                alpha = a0 + (1 - a0) * k;
                invalidate();
            });
            anim.start();
            // al llegar, la misma luz que cruza las tarjetas recorre la cápsula
            if (glintAnim != null) glintAnim.cancel();
            glintAnim = ValueAnimator.ofFloat(0f, 1f);
            glintAnim.setStartDelay(jump ? 60 : 120);
            glintAnim.setDuration(620);
            glintAnim.setInterpolator(Motion.MOVE);
            glintAnim.addUpdateListener(v -> { glintT = (float) v.getAnimatedValue(); invalidate(); });
            glintAnim.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator x) { glintT = -1; invalidate(); }
            });
            glintAnim.start();
        }

        @Override
        protected void dispatchDraw(Canvas c) {
            if (alpha > 0.01f && Identidad.activa) {
                // «Una luz»: sin tarjeta; un filo de luz cálida bajo la opción con foco
                int w = getWidth() - getPaddingLeft() - getPaddingRight();
                float y = bottom - dp(3), d1 = dp(1);
                int warm = Identidad.blanco(Identidad.hora());
                fill.setShader(null);
                fill.setColor(Theme.withAlpha(warm, 0.10f * alpha));
                c.drawRect(getPaddingLeft() + dp(14), y - 3 * d1, getPaddingLeft() + w - dp(14), y + 3 * d1, fill);
                fill.setColor(Theme.withAlpha(warm, 0.85f * alpha));
                c.drawRect(getPaddingLeft() + dp(14), y - d1 / 2f, getPaddingLeft() + w - dp(14), y + d1 / 2f, fill);
            } else if (alpha > 0.01f) {
                int w = getWidth() - getPaddingLeft() - getPaddingRight();
                if (shader == null || shaderW != w) {
                    shader = new LinearGradient(getPaddingLeft(), 0, getPaddingLeft() + w, 0, Theme.white(0.20f), Theme.white(0.10f), Shader.TileMode.CLAMP);
                    shaderW = w;
                }
                hl.set(getPaddingLeft(), top, getPaddingLeft() + w, bottom);
                fill.setShader(shader);
                fill.setAlpha((int) (255 * alpha));
                c.drawRoundRect(hl, dp(14), dp(14), fill);
                rim.setColor(Theme.white(0.30f * alpha));
                hl.inset(1, 1);
                c.drawRoundRect(hl, dp(14) - 1, dp(14) - 1, rim);
                if (glintT >= 0) {
                    float band = dp(120);
                    if (glintShader == null) glintShader = new LinearGradient(0, 0, band * 0.95f, band * 0.31f,
                            new int[]{0, Theme.white(0.06f * Motion.reflect), Theme.white(0.26f * Motion.reflect), Theme.white(0.06f * Motion.reflect), 0},
                            new float[]{0, 0.3f, 0.5f, 0.7f, 1}, Shader.TileMode.CLAMP);
                    gm.setTranslate(hl.left - band + (hl.width() + band) * glintT, hl.top);
                    glintShader.setLocalMatrix(gm);
                    glint.setShader(glintShader);
                    glint.setAlpha((int) (255 * alpha * Math.sin(Math.PI * glintT)));
                    c.drawRoundRect(hl, dp(14), dp(14), glint);
                }
            }
            super.dispatchDraw(c);
        }
    }

    private int focusedIndex() {
        View f = findFocus();
        int idx = 0;
        for (int i = 0; i < content.getChildCount(); i++) {
            View v = content.getChildAt(i);
            if (v instanceof Row || v instanceof EditText) {
                if (v == f) return idx;
                idx++;
            }
        }
        return 0;
    }

    private TextView text(String s, float sp, float alpha, String family) {
        TextView t = new TextView(getContext());
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(Theme.white(alpha));
        t.setTypeface(Typeface.create(family, Typeface.NORMAL));
        return t;
    }

    private View inputView(Item it) {
        EditText e = new EditText(getContext());
        e.setText(it.label);
        e.setHint(it.hint);
        e.setSingleLine(true);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        e.setTextColor(Theme.white(0.96f));
        e.setHintTextColor(Theme.white(0.35f));
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        e.setPadding(dp(18), dp(14), dp(18), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(Theme.white(0.08f));
        bg.setStroke(Math.max(2, dp(1)), Theme.white(0.35f));
        e.setBackground(bg);
        e.setOnEditorActionListener((v, actionId, ev) -> {
            hideKeyboard();
            it.input.accept(e.getText().toString().trim());
            return true;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(14);
        e.setLayoutParams(lp);
        return e;
    }

    private void showKeyboard(View v) {
        v.post(() -> {
            InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(getWindowToken(), 0);
    }

    /** Fila de menú: texto, valor/interruptor/marca a la derecha; con foco, cápsula de cristal iluminada. */
    private final class Row extends View {
        private final Item item;
        private final TextPaint label = new TextPaint(Paint.ANTI_ALIAS_FLAG), value = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pill = new Paint(Paint.ANTI_ALIAS_FLAG), stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private ValueAnimator anim;
        private float f;
        private Shader pillShader;
        private float pillW;

        Row(Context ctx, Item item) {
            super(ctx);
            this.item = item;
            setFocusable(true);
            label.setTextSize(dp(17));
            label.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            value.setTextSize(dp(15));
            value.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            value.setTextAlign(Paint.Align.RIGHT);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            setOnClickListener(v -> {
                if (item.action != null) item.action.run();
                if (item.kind == TOGGLE || item.kind == RADIO) refresh();
            });
        }

        @Override
        protected void onMeasure(int wSpec, int hSpec) {
            setMeasuredDimension(MeasureSpec.getSize(wSpec), dp(item.photo != null ? 68 : 56));
        }

        /** Sus trazos no se solapan: el fundido se aplica a cada trazo, sin capa intermedia en la GPU. */
        @Override
        public boolean hasOverlappingRendering() { return false; }

        @Override
        protected void onFocusChanged(boolean gain, int dir, Rect prev) {
            super.onFocusChanged(gain, dir, prev);
            if (anim != null) anim.cancel();
            if (gain && !transitioning) content.moveHighlight(this, true);
            anim = ValueAnimator.ofFloat(f, gain ? 1 : 0);
            anim.setDuration(gain ? 220 : 160);
            anim.setInterpolator(Motion.FADE);
            anim.addUpdateListener(a -> {
                f = (float) a.getAnimatedValue();
                invalidate();
            });
            anim.start();
        }

        @Override
        protected void onDraw(Canvas c) {
            float h = getHeight(), w = getWidth(), cy = h / 2f;
            r.set(0, dp(3), w, h - dp(3));
            float x = dp(20);
            if (item.photo != null) {
                float r0 = dp(18), sx = x + r0;
                Bitmap ph = item.photo;
                android.graphics.BitmapShader sh = new android.graphics.BitmapShader(ph, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                float s = 2 * r0 / ph.getWidth();
                android.graphics.Matrix m = new android.graphics.Matrix();
                m.setScale(s, s);
                m.postTranslate(sx - ph.getWidth() * s / 2, cy - ph.getHeight() * s / 2);
                sh.setLocalMatrix(m);
                pill.setShader(sh);
                c.drawCircle(sx, cy, r0, pill);
                pill.setShader(null);
                stroke.setStrokeWidth(Math.max(1.5f, d));
                stroke.setColor(Theme.white(0.30f + 0.5f * f));
                c.drawCircle(sx, cy, r0, stroke);
                x += r0 * 2 + dp(16);
            } else if (item.swatch != null) {
                // esfera con la luz del tema
                float r0 = dp(11), sx = x + r0;
                int[] sw = item.swatch;
                pill.setShader(new android.graphics.RadialGradient(sx - r0 * 0.35f, cy - r0 * 0.4f, r0 * 1.6f,
                        sw, null, Shader.TileMode.CLAMP));
                c.drawCircle(sx, cy, r0, pill);
                pill.setShader(null);
                stroke.setStrokeWidth(Math.max(1.5f, d * 0.8f));
                stroke.setColor(Theme.white(0.35f));
                c.drawCircle(sx, cy, r0, stroke);
                x += r0 * 2 + dp(16);
            }
            label.setColor(Theme.white(0.74f + 0.26f * f));
            float right = w - dp(20);
            float base = cy - (label.descent() + label.ascent()) / 2f;

            if (item.kind == TOGGLE) {
                boolean on = item.on.getAsBoolean();
                float sw = dp(40), sh = dp(22);
                RectF t = new RectF(right - sw, cy - sh / 2, right, cy + sh / 2);
                pill.setShader(null);
                pill.setColor(on ? theme.accent : Theme.white(0.16f));
                if (on) pill.setAlpha(230);
                c.drawRoundRect(t, sh / 2, sh / 2, pill);
                pill.setColor(on ? 0xFF0B0D11 : Theme.white(0.85f));
                c.drawCircle(on ? t.right - sh / 2 : t.left + sh / 2, cy, sh / 2 - dp(3), pill);
                right -= sw + dp(16);
            } else if (item.kind == RADIO) {
                if (item.on.getAsBoolean()) {
                    stroke.setStrokeWidth(dp(2.2f));
                    stroke.setColor(theme.accent);
                    Path p = new Path();
                    p.moveTo(right - dp(16), cy);
                    p.lineTo(right - dp(10), cy + dp(6));
                    p.lineTo(right, cy - dp(6));
                    c.drawPath(p, stroke);
                }
                right -= dp(32);
            } else if (item.kind == NAV) {
                stroke.setStrokeWidth(dp(1.8f));
                stroke.setColor(Theme.white(0.45f + 0.4f * f));
                Path p = new Path();
                p.moveTo(right - dp(5), cy - dp(6));
                p.lineTo(right + dp(1), cy);
                p.lineTo(right - dp(5), cy + dp(6));
                c.drawPath(p, stroke);
                right -= dp(20);
                String v = item.value != null ? item.value.get() : null;
                if (v != null && !v.isEmpty()) {
                    value.setColor(Theme.white(0.45f + 0.25f * f));
                    c.drawText(v, right, base, value);
                    right -= value.measureText(v) + dp(16);
                }
            }
            String t = TextUtils.ellipsize(item.label, label, right - x, TextUtils.TruncateAt.END).toString();
            c.drawText(t, x, base, label);
        }
    }

    private int dp(float v) { return (int) (v * d + 0.5f); }
}
