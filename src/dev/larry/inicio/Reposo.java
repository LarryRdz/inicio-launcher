package dev.larry.inicio;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.service.dreams.DreamService;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextClock;

import java.util.Random;

/**
 * Salvapantallas: reloj fino y fecha sobre la luz del tema. Cada minuto se funde y reaparece en otro
 * punto para no marcar el panel. Sin red, sin fotos, sin sugerencias: sustituye al "Ambient mode".
 */
public class Reposo extends DreamService {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private View clock;
    private FrameLayout root;
    private final Random rnd = new Random();

    private final Runnable drift = new Runnable() {
        @Override public void run() {
            clock.animate().alpha(0f).setDuration(1200).withEndAction(() -> {
                place();
                clock.animate().alpha(1f).setDuration(1600).start();
            }).start();
            handler.postDelayed(this, 60_000);
        }
    };

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        Config cfg = Config.load(this);
        root = build(this, Theme.get(cfg.theme));
        clock = root.getChildAt(0);
        setContentView(root);
    }

    /** Vista del salvapantallas (también la usan las capturas de prueba). */
    static FrameLayout build(Context ctx, Theme theme) {
        DisplayMetrics dm = new DisplayMetrics();
        ((WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(dm);
        int w = Math.max(dm.widthPixels, dm.heightPixels), h = Math.min(dm.widthPixels, dm.heightPixels);
        FrameLayout root = new FrameLayout(ctx);
        root.setBackground(new Backdrop.Drawable(Backdrop.render(w / 2, h / 2, theme, null), theme.blob.length > 0));

        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        TextClock time = new TextClock(ctx);
        time.setFormat24Hour("HH:mm");
        time.setFormat12Hour("HH:mm");
        time.setTextSize(TypedValue.COMPLEX_UNIT_SP, 132);
        time.setTypeface(Typeface.create("sans-serif-thin", Typeface.NORMAL));
        time.setTextColor(Theme.white(0.88f));
        time.setLetterSpacing(-0.02f);
        time.setIncludeFontPadding(false);
        time.setShadowLayer(dm.density * 30, 0, 0, Theme.withAlpha(theme.accent, 0.22f));
        TextClock date = new TextClock(ctx);
        date.setFormat24Hour("EEEE · d MMMM");
        date.setFormat12Hour("EEEE · d MMMM");
        date.setAllCaps(true);
        date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        date.setLetterSpacing(0.32f);
        date.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        date.setTextColor(Theme.white(0.48f));
        date.setPadding(0, (int) (dm.density * 10), 0, 0);
        box.addView(time);
        box.addView(date);
        root.addView(box, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        return root;
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        clock.setAlpha(0f);
        clock.post(() -> {
            place();
            clock.animate().alpha(1f).setDuration(2000).start();
        });
        handler.postDelayed(drift, 60_000);
    }

    @Override
    public void onDreamingStopped() {
        handler.removeCallbacks(drift);
        super.onDreamingStopped();
    }

    /** Coloca el reloj en un punto aleatorio dentro del área segura. */
    private void place() {
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) clock.getLayoutParams();
        lp.gravity = Gravity.TOP | Gravity.START;
        int mx = Math.max(1, root.getWidth() - clock.getWidth() - root.getWidth() / 8);
        int my = Math.max(1, root.getHeight() - clock.getHeight() - root.getHeight() / 6);
        lp.leftMargin = root.getWidth() / 16 + rnd.nextInt(mx);
        lp.topMargin = root.getHeight() / 12 + rnd.nextInt(my);
        clock.setLayoutParams(lp);
    }
}
