package dev.larry.inicio;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Debug;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.animation.ValueAnimator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class Home extends Activity {

    /** App lanzable. Los dibujables se cargan solo si su banner no está ya en caché. */
    static final class App {
        final String pkg, label;
        final ComponentName cn;
        final boolean leanback;
        final ResolveInfo ri;
        Drawable banner, icon;
        boolean loaded;

        App(String pkg, String label, ComponentName cn, boolean leanback, ResolveInfo ri) {
            this.pkg = pkg;
            this.label = label;
            this.cn = cn;
            this.leanback = leanback;
            this.ri = ri;
        }

        void load(PackageManager pm) {
            if (loaded || ri == null) return;
            ActivityInfo ai = ri.activityInfo;
            banner = hiRes(pm, ai, ai.getBannerResource());
            if (banner == null) banner = ai.loadBanner(pm);
            if (banner == null) banner = ai.applicationInfo.loadBanner(pm);
            if (banner == null) icon = ri.loadIcon(pm);
            loaded = true;
        }

        /** El banner en la mayor densidad que traiga la app (se reduce después: más nitidez). */
        private static Drawable hiRes(PackageManager pm, ActivityInfo ai, int id) {
            if (id == 0) id = ai.applicationInfo.banner;
            if (id == 0) return null;
            try {
                return pm.getResourcesForApplication(ai.applicationInfo)
                        .getDrawableForDensity(id, DisplayMetrics.DENSITY_XXXHIGH, null);
            } catch (Exception e) {
                return null;
            }
        }
    }

    /** Solo para las capturas de prueba en el PC: sustituye a las apps instaladas. */
    static List<App> demoApps;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, App> apps = new LinkedHashMap<>();
    private final Map<String, Bitmap> bannerCache = new HashMap<>();
    private final Map<String, Integer> glowCache = new HashMap<>();
    private final Map<String, View> focusTargets = new HashMap<>();
    private final List<View> rowViews = new ArrayList<>();

    private Config cfg;
    private String cfgRaw;   // contenido del archivo tal como se cargó/guardó por última vez
    private long cfgMod = -1, cfgLen = -1;   // fecha y tamaño del archivo la última vez que se leyó
    private Theme theme;
    private FrameLayout root;
    private ScrollView scroll;
    private LinearLayout col;
    private Bitmap backdrop;
    private String backdropKey;
    private Sheet sheet;
    private String sheetReturn;
    private String moving;
    private boolean built;
    private String resumeFocus;
    private boolean wasStopped, entrancePending;
    private String backdropJob;
    private View dimmedFor;
    private float density;
    private int screenW, screenH;
    private Ambient ambient;
    private Light light;
    private Fondo fondo;
    private Orbita orbita;   // solo con la distribución Órbita
    private Barra barra;
    private final Map<String, Light.Glow> glows = new HashMap<>();
    private Scan scan;
    private String lastFocusKey;
    private ValueAnimator scanAnim;

    private final Runnable rebuild = () -> { if (this.built && this.sheet == null && this.moving == null) build(currentKey()); };

    private final BroadcastReceiver packages = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            Uri u = i.getData();
            if (u != null) forgetPackage(u.getSchemeSpecificPart());
            handler.removeCallbacks(rebuild);
            handler.postDelayed(rebuild, 400);
        }
    };

    // ================================================================== ciclo de vida

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        DisplayMetrics dm = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(dm);
        density = dm.density;
        screenW = Math.max(dm.widthPixels, dm.heightPixels);
        screenH = Math.min(dm.widthPixels, dm.heightPixels);
        loadConfig();
        if (cfg.gpu) {
            // por defecto se dibuja con CPU (~25 MB menos de RAM); con GPU todo es más fluido
            getWindow().setFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED);
        }

        root = new FrameLayout(this);
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setClipChildren(false);
        scroll.setVerticalFadingEdgeEnabled(cfg.gpu);
        scroll.setFadingEdgeLength(dp(56));
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        // luz del estilo Ambilight: detrás de las tarjetas, delante del fondo
        light = new Light(this);
        root.addView(light, 0, new FrameLayout.LayoutParams(-1, -1));
        // pared de estuco con luz de ventana y polvo («Una luz»): detrás de la luz. Sin capa propia: se
        // redibuja a 60 fps de todos modos y la luz se suma sobre la pared en el mismo destino (ver Fondo)
        fondo = new Fondo(this);
        root.addView(fondo, 0, new FrameLayout.LayoutParams(-1, -1));
        scan = new Scan(this);
        root.addView(scan, new FrameLayout.LayoutParams(-1, -1));
        if (cfg.gpu && cfg.ambient && !cfg.ambilight()) {   // en Ambilight y Órbita nunca se enciende
            ambient = new Ambient(this);
            root.addView(ambient, 0, new FrameLayout.LayoutParams(-1, -1));
        }
        setContentView(root);
        root.getViewTreeObserver().addOnGlobalFocusChangeListener((was, now) -> {
            // giro continuo de Órbita: el foco lo tiene un momento el anillo; no es ir a la cabecera
            if (now != null && now == orbita) return;
            // diagnóstico (raro y barato): quién saca el foco del carrusel de Órbita, con la pila de llamadas
            if (orbita != null && was instanceof Card && now != null && !(now instanceof Card))
                android.util.Log.i("InicioFoco", "foco de una tarjeta a " + now.getClass().getSimpleName(), new Throwable());
            dimRows(now, true);
            if (ambient != null && !(now instanceof Card) && sheet == null) ambient.to(0, 0, theme.accent, false);
            // foco en la cabecera: la luz se queda encendida, pero baja
            if (cfg.ambilight() && !(now instanceof Card) && now != null && sheet == null) {
                light.setLevel(0.35f, cfg.animations);
                if (orbita != null) orbita.poolLevel(0.45f, cfg.animations);
            }
        });

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(packages, f);

        build(null);
        if (demoApps == null && cfg.animations && cfg.gpu) {
            // al arrancar Inicio también se escanea la cuadrícula (y así la primera vuelta no compila nada)
            prepareEntrance();
            entrancePending = true;
            handler.postDelayed(() -> { if (entrancePending) runEntrance(); }, 700);
        }
        if (demoApps == null && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            loadConfig();
            build(null);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        // Las vistas se conservan unos segundos al pasar a segundo plano: volver rápido no reconstruye nada.
        // Si estuvo mucho tiempo fuera (o el sistema pidió memoria) se soltaron y aquí se reconstruyen.
        handler.removeCallbacks(releaseIdle);
        if (!built) build(resumeFocus);
        if (wasStopped) {
            wasStopped = false;
            if (cfg.animations && cfg.gpu) {
                prepareEntrance();
                entrancePending = true;
                // red de seguridad: si la ventana no llega a recibir el foco, se lanza igualmente
                handler.postDelayed(() -> { if (entrancePending) runEntrance(); }, 700);
            }
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        // el escaneo arranca cuando la transición del sistema ya terminó: la GPU está libre
        if (hasFocus && entrancePending) handler.postDelayed(() -> { if (entrancePending) runEntrance(); }, 80);
    }

    /** Inicio está en primer plano (lo consulta el portero de Fire TV para no reabrirlo). */
    static boolean front;

    @Override
    protected void onResume() {
        super.onResume();
        front = true;
        handler.post(() -> visible = true);   // después de onNewIntent de este mismo regreso
        if (barra != null) barra.memoria();
        pedirClima();
        if (built && sheet == null && configChangedOnDisk()) build(currentKey());
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (sheet != null) sheet.close(false);
        if (moving != null) endMove();
        // la última app enfocada (al pasar a segundo plano la ventana ya puede no tener foco)
        String k = currentKey();
        resumeFocus = k != null ? k : lastFocusKey;
        // se deja todo en su estado de reposo para el próximo regreso
        if (scanAnim != null) scanAnim.cancel();
        if (scan != null) scan.set(-1, 0);
        entrancePending = false;
        for (View r : rowViews) r.setClipBounds(null);
        View header = col == null ? null : col.getChildAt(0);
        if (header != null) {
            header.animate().cancel();
            header.setAlpha(1f);
        }
        wasStopped = true;
        handler.removeCallbacks(releaseIdle);
        handler.postDelayed(releaseIdle, IDLE_RELEASE_MS);
    }

    /**
     * Tiempo en segundo plano tras el cual se sueltan vistas y texturas. Ir y volver de una app dentro
     * de ese margen es instantáneo y fluido; en una sesión larga (una serie, una película) se libera
     * la memoria (~20 MB) y la vuelta cuesta una reconstrucción de ~65 ms.
     */
    private static final long IDLE_RELEASE_MS = 3 * 60_000;
    private final Runnable releaseIdle = () -> releaseViews(false);

    /**
     * Suelta la cuadrícula, las texturas de la GPU y el fondo (el fondo se recarga de disco en ~10 ms).
     * Los banners ya reducidos se conservan salvo que sea el sistema quien pida memoria.
     */
    private void releaseViews(boolean dropBanners) {
        if (visible || !built) return;
        if (sheet != null) sheet.close(false);
        scroll.removeAllViews();
        focusTargets.clear();
        rowViews.clear();
        col = null;
        built = false;
        backdrop = null;
        backdropKey = null;
        root.setBackground(null);
        homeBg = null;
        orbita = null;     // Órbita guarda los suelos (reflejos) y la barra; se rehacen al volver
        barra = null;
        dimmedFor = null;
        if (dropBanners) {
            bannerCache.clear();
            ambiBg = null;   // la pared de Ambilight (~8 MB) se vuelve a pintar al volver
            fondo.set(null, null);   // y la de estuco (8 MB) se vuelve a cargar de disco
        }
        if (cfg.gpu) handler.post(Home::trimGraphics);
    }

    @SuppressWarnings("JavaReflectionMemberAccess")
    private static void trimGraphics() {
        try {
            Class<?> c = Class.forName("android.view.WindowManagerGlobal");
            Object g = c.getMethod("getInstance").invoke(null);
            c.getMethod("trimMemory", int.class).invoke(g, android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND);
        } catch (Throwable ignored) {
        }
    }

    /** El sistema pide memoria: con Inicio oculto se suelta todo, banners incluidos. */
    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE) releaseViews(true);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        unregisterReceiver(packages);
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Home desde otra app: se vuelve a la app que se abrió (lo hace onStart). Home estando ya en
        // Inicio: cerrar lo que haya abierto y volver arriba, a la primera app.
        if (!visible) return;
        // las comprobaciones repetidas del Portero pueden llegar con Inicio ya delante: no es una pulsación de Inicio
        if (intent != null && intent.getBooleanExtra(Portero.EXTRA, false)) return;
        if (sheet != null) sheet.close(true);
        if (moving != null) endMove();
        if (cfg.animations) animateScroll(0); else scroll.scrollTo(0, 0);
        focusFirst(null);
    }

    private boolean visible;

    @Override
    protected void onPause() {
        visible = false;
        front = false;
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (moving != null) endMove();
        // un launcher no se cierra con Atrás
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (moving != null && sheet == null) {
            int k = e.getKeyCode();
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                switch (k) {
                    case KeyEvent.KEYCODE_DPAD_LEFT: moveStep(-1, 0); return true;
                    case KeyEvent.KEYCODE_DPAD_RIGHT: moveStep(1, 0); return true;
                    case KeyEvent.KEYCODE_DPAD_UP: moveStep(0, -1); return true;
                    case KeyEvent.KEYCODE_DPAD_DOWN: moveStep(0, 1); return true;
                }
            }
            if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_BACK) {
                if (e.getAction() == KeyEvent.ACTION_UP) endMove();
                return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    // ================================================================== configuración

    private void loadConfig() {
        cfg = Config.load(this);
        Motion.reflect = cfg.reflectionLevel();
        cfgRaw = Config.read(cfg.file);
        theme = Theme.get(cfg.theme);
    }

    private void saveConfig() {
        cfg.save();
        cfgRaw = Config.read(cfg.file);
    }

    /** Se compara el contenido (no la fecha: adb push conserva la fecha del PC). Recarga si cambió. */
    private boolean configChangedOnDisk() {
        // leer /sdcard en el hilo principal cuesta (FUSE): solo si cambió la fecha o el tamaño del archivo
        long mod = cfg.file.lastModified(), len = cfg.file.length();
        if (mod == cfgMod && len == cfgLen) return false;
        cfgMod = mod;
        cfgLen = len;
        String now = Config.read(cfg.file);
        if (now == null || now.equals(cfgRaw)) return false;
        loadConfig();
        return true;
    }

    /** Guarda y redibuja detrás del panel abierto, refrescando también su cristal. */
    private void apply() {
        saveConfig();
        theme = Theme.get(cfg.theme);
        build(sheetReturn != null ? sheetReturn : currentKey());
        if (sheet != null) {
            sheet.setTheme(theme);
            sheet.refresh();
            afterLayout(() -> {
                if (sheet == null) return;
                // el panel está encima: se captura por software sin él
                Bitmap l = snapshot(4, 1);
                sheet.setBlurred(l, Backdrop.heavier(l));
            });
        }
    }

    // ================================================================== construcción

    private void build(String focusKey) {
        configChangedOnDisk();
        Motion.reflect = cfg.reflectionLevel();   // nunca guardar encima de una edición hecha por ADB
        theme = Theme.get(cfg.theme);
        Identidad.activa = "unaluz".equals(cfg.estilo);
        loadApps();
        boolean changed = cfg.reconcile(apps.keySet());
        if (cfg.grid()) changed |= cfg.mergeForGrid();
        if (changed) saveConfig();
        Bitmap bd = cfg.ambilight() ? null : backdrop();
        android.graphics.drawable.Drawable bgd = bd != null ? new Backdrop.Drawable(bd, false)   // el grano ya va dentro
                : new android.graphics.drawable.ColorDrawable(theme.base1 | 0xFF000000);
        fondoOn = cfg.ambilight() && Identidad.activa;
        if (fondoOn) bgd = estucoBackground();
        else if (cfg.ambilight()) bgd = ambilightBackground();
        if (!fondoOn) fondo.set(null, null);
        fondo.setAnimar(cfg.animations);
        fondo.setVisibility(fondoOn ? View.VISIBLE : View.GONE);
        if (homeBg != null) homeBg = bgd; else root.setBackground(bgd);   // con el menú tapándolo, se guarda para después
        focusTargets.clear();
        rowViews.clear();
        dimmedFor = null;
        Orbita before = orbita;   // al reconstruir a la vista, el charco nuevo nace como estaba (no se apaga y vuelve)
        orbita = null;
        barra = null;
        Set<String> used = new HashSet<>();

        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        col.setPadding(0, 0, 0, dp(72));
        col.addView(header());
        if (!cfg.ambilight()) light.setLevel(0, false);
        if (cfg.orbita()) {
            orbitaView(cfg.allApps(), used);
        } else if (cfg.ambilight()) {
            ambilightView(cfg.allApps(), used);
        } else if (cfg.grid()) {
            gridView(cfg.allApps(), used);
        } else {
            for (Config.Row r : cfg.rows) {
                if (r.apps.isEmpty()) continue;
                col.addView(rowView(r, used));
            }
        }
        bannerCache.keySet().retainAll(used);
        if (orbita != null && before != null) orbita.poolFrom(before);

        linkHeader();
        scroll.removeAllViews();
        scroll.addView(col, new ViewGroup.LayoutParams(-1, -2));
        built = true;
        // reconstruida después de onStart (cambio en onResume): las tarjetas nuevas nacen ocultas para la entrada
        if (entrancePending && cfg.ambilight()) prepareEntrance();
        focusFirst(focusKey);
    }

    private View header() {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setClipChildren(false);
        // el lado derecho compensa el margen interno de los botones para alinear con la cuadrícula
        h.setPadding(dp(MARGIN), dp(36), dp(MARGIN - 6), dp(4));

        LinearLayout clock = new LinearLayout(this);
        clock.setOrientation(LinearLayout.VERTICAL);
        if (cfg.showClock) {
            TextClock time = new TextClock(this);
            time.setFormat24Hour("HH:mm");
            time.setFormat12Hour("HH:mm");
            time.setTextSize(TypedValue.COMPLEX_UNIT_SP, 68);
            time.setTextColor(Theme.white(0.96f));
            time.setTypeface(Typeface.create("sans-serif-thin", Typeface.NORMAL));
            time.setLetterSpacing(-0.02f);
            time.setIncludeFontPadding(false);
            time.setShadowLayer(dp(18), 0, 0, Theme.withAlpha(theme.accent, 0.18f));
            TextClock date = new TextClock(this);
            date.setFormat24Hour("EEEE · d MMMM");
            date.setFormat12Hour("EEEE · d MMMM");
            date.setAllCaps(true);
            date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            date.setLetterSpacing(0.26f);
            date.setTextColor(Theme.white(0.52f));
            date.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            date.setPadding(dp(4), dp(6), 0, 0);
            if ("unaluz".equals(cfg.estilo)) {
                // «Una luz»: reloj de placas mínimas (horas y minutos, línea de segundos) en el blanco neutro de la sala
                float hr = Identidad.hora();
                clock.addView(new Flip(this, Identidad.blanco(hr, 0.96f)));
                date.setTextColor(Identidad.blanco(hr, 0.52f));
                date.setPadding(cfg.orbita() ? 0 : dp(2), dp(11), 0, 0);   // bajo la línea de los segundos (maqueta B)
                date.setGravity(cfg.orbita() ? Gravity.CENTER_HORIZONTAL : Gravity.START);
            } else {
                clock.addView(time);
            }
            clock.addView(date);
        }
        if (cfg.orbita()) clock.setGravity(Gravity.CENTER_HORIZONTAL);
        GlassButton.filo = "unaluz".equals(cfg.estilo);
        GlassButton tune = new GlassButton(this, GlassButton.GLYPH_TUNE, "Personalizar", cfg.animations && cfg.gpu);
        tune.setOnClickListener(v -> openSettings());
        GlassButton gear = new GlassButton(this, GlassButton.GLYPH_GEAR, "Ajustes", cfg.animations && cfg.gpu);
        gear.setOnClickListener(v -> launch(systemSettings()));
        focusTargets.put("btn:tune", tune);
        focusTargets.put("btn:gear", gear);
        // la cabecera es una fila cerrada: ← en el primero, → en el último y ↑ se quedan donde están (la búsqueda
        // automática de Android bajaba a una tarjeta, que está a la izquierda y abajo); ↓ lo fija quien monta las apps
        tune.setId(View.generateViewId());
        gear.setId(View.generateViewId());
        tune.setNextFocusLeftId(tune.getId());
        tune.setNextFocusRightId(gear.getId());
        tune.setNextFocusUpId(tune.getId());
        gear.setNextFocusLeftId(tune.getId());
        gear.setNextFocusRightId(gear.getId());
        gear.setNextFocusUpId(gear.getId());
        View btns;
        if (cfg.ambilight()) {
            // foco líquido: el círculo fluye de un botón a otro como una gota
            Goo goo = new Goo(this);
            goo.add(tune);
            goo.add(gear);
            btns = goo;
        } else {
            LinearLayout b = new LinearLayout(this);
            b.addView(tune);
            b.addView(gear);
            btns = b;
        }
        if (cfg.orbita()) {
            // Órbita: reloj y fecha centrados arriba; los botones, arriba a la derecha
            FrameLayout f = new FrameLayout(this);
            f.setClipChildren(false);
            f.setPadding(0, dp(30), 0, dp(4));
            clock.setGravity(Gravity.CENTER_HORIZONTAL);
            f.addView(clock, new FrameLayout.LayoutParams(-1, -2));
            FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
            bl.rightMargin = dp(MARGIN - 6);
            bl.topMargin = dp(6);
            f.addView(btns, bl);
            return f;
        }
        h.addView(clock, new LinearLayout.LayoutParams(0, -2, 1));
        h.addView(btns);
        return h;
    }

    private static final int GRID_GAP = 12;   // dp entre tarjetas de la cuadrícula
    private static final int MARGIN = 44;     // dp de margen lateral (cabecera y cuadrícula alineadas)

    /** Columnas de la cuadrícula: Compactas 5, Medianas 4, Grandes 3. */
    private int gridColumns() {
        switch (cfg.cardSize) {
            case "l": return 3;
            case "m": return 4;
            default: return 5;
        }
    }

    /** En cuadrícula las tarjetas llenan el ancho útil (márgenes de 72 dp). */
    private int[] gridCardSize() {
        int cols = gridColumns(), gap = dp(GRID_GAP), avail = screenW - dp(MARGIN * 2);
        int w = (avail - gap * (cols - 1)) / cols;
        return new int[]{w, Math.round(w * 9f / 16f)};
    }

    /** Cuadrícula sin categorías: líneas de tarjetas solapadas por su margen de halo. */
    private void gridView(List<String> pkgs, Set<String> used) {
        int[] size = gridCardSize();
        int cols = gridColumns();
        Track line = null;
        int n = 0, padX = 0, padTop = 0, padBottom = 0;
        for (String pkg : pkgs) {
            App a = apps.get(pkg);
            if (a == null) continue;
            if (n % cols == 0) {
                line = new Track(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                if (n == 0) lp.topMargin = dp(10);
                col.addView(line, lp);
                rowViews.add(line);
            }
            Card c = makeCard(a, size[0], size[1], used);
            padX = c.padX();
            padTop = c.padTop();
            padBottom = c.padBottom();
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            if (n % cols != cols - 1) lp.rightMargin = dp(GRID_GAP) - padX * 2;
            line.addView(c, lp);
            n++;
        }
        // las líneas se solapan en el margen del halo; con nombres visibles se deja sitio para ellos
        int gapV = dp(GRID_GAP) + (cfg.captionMode() == Card.CAPTION_NEVER ? 0 : dp(26));
        for (int i = 0; i < rowViews.size(); i++) {
            View v = rowViews.get(i);
            v.setPadding(dp(MARGIN) - padX, 0, 0, 0);
            if (i > 0) ((LinearLayout.LayoutParams) v.getLayoutParams()).topMargin = gapV - padTop - padBottom;
        }
    }

    private static final int AMBI_W = 240, AMBI_GAP = 24, AMBI_COLS = 4, AMBI_MARGIN = MARGIN;   // dp (margen alineado con el reloj)
    private static final int AMBI_GAP_V = 56, AMBI_BELOW = 40;   // dp: entre líneas y bajo la última (nombre)

    private static Bitmap ambiBg;

    private int ambiMomento = -2;   // momento del día con el que se pintó la pared

    private boolean fondoOn;            // pared de estuco ({@link Fondo}) en vez del fondo de la ventana
    private Drawable estucoProvisional;  // color medio mientras se hornea la pared la primera vez
    private boolean estucoJob;

    /**
     * «Una luz» en Órbita/Ambilight: la pared de estuco la dibuja {@link Fondo} (opaca), así que la raíz no
     * lleva fondo (null). Se carga de la caché de disco (unas decenas de ms); si no existe (primera vez o versión
     * nueva) se hornea en un hilo aparte y mientras tanto se ve el color medio de la pared.
     */
    private Drawable estucoBackground() {
        if (fondo.pared() != null && fondo.pared().getWidth() == screenW && fondo.pared().getHeight() == screenH) return null;
        byte[] luz = Estuco.luz(getResources());
        File f = Estuco.archivo(this, screenW, screenH);
        Bitmap p = Estuco.cargar(f, screenW, screenH);
        if (p != null) {
            fondo.set(p, luz);
            return null;
        }
        if (!estucoJob) {
            estucoJob = true;
            final int w = screenW, h = screenH;
            final android.content.res.Resources res = getResources();
            new Thread(() -> {
                Bitmap b = null;
                try {
                    b = Estuco.hornear(res, w, h);
                    Estuco.guardar(f, b);
                } catch (Exception e) {
                    android.util.Log.w("Inicio", "no se pudo hornear el estuco", e);
                }
                final Bitmap hecho = b;
                handler.post(() -> {
                    estucoJob = false;
                    if (hecho == null || !fondoOn || isDestroyed()) return;
                    fondo.set(hecho, luz);
                    if (root.getBackground() == estucoProvisional) root.setBackground(null);
                    if (homeBg == estucoProvisional) homeBg = null;
                    estucoProvisional = null;
                });
            }, "estuco").start();
        }
        estucoProvisional = new android.graphics.drawable.ColorDrawable(Estuco.MEDIO);
        return estucoProvisional;
    }

    /** Fondo Ambilight: la pared de la sala ({@link Pared}), según el momento del día con «Una luz». */
    private Drawable ambilightBackground() {
        int m = Identidad.activa ? Identidad.momento(Identidad.hora()) : -1;
        if (ambiBg == null || ambiBg.getWidth() != screenW || ambiBg.getHeight() != screenH || m != ambiMomento) {
            ambiMomento = m;
            ambiBg = Pared.pintar(screenW, screenH, m);
        }
        BitmapDrawable d = new BitmapDrawable(getResources(), ambiBg);
        d.setFilterBitmap(false);
        return d;
    }

    /**
     * Ambilight: tarjetas grandes en una fila centrada (hasta 4 por línea), con aire alrededor para la
     * luz, y el nombre bajo la tarjeta con foco (lo dibuja {@link Light}).
     */
    private void ambilightView(List<String> pkgs, Set<String> used) {
        List<App> list = new ArrayList<>();
        for (String pkg : pkgs) { App a = apps.get(pkg); if (a != null) list.add(a); }
        Track line = null;
        int perLine = Math.max(1, Math.min(AMBI_COLS, list.size()));
        // tarjetas grandes, pero la línea siempre cabe con margen (con 4 apps se reducen un poco)
        int avail = screenW - dp(AMBI_MARGIN * 2);
        int w = Math.min(dp(AMBI_W), (avail - dp(AMBI_GAP) * (perLine - 1)) / perLine);
        // en vertical, las líneas se centran en el hueco bajo la cabecera; si no caben, se encogen
        View header = col.getChildAt(0);
        header.measure(View.MeasureSpec.makeMeasureSpec(screenW, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int lines = (list.size() + perLine - 1) / perLine, gapV = dp(AMBI_GAP_V), below = dp(AMBI_BELOW);
        int availH = screenH - header.getMeasuredHeight() - below;
        int maxH = (availH - dp(16) * 2 - gapV * (lines - 1)) / Math.max(1, lines);
        w = Math.max(dp(80), Math.min(w, Math.round(maxH * 16f / 9f)));
        int h = Math.round(w * 9f / 16f);
        int top = Math.max(dp(16), (availH - lines * h - gapV * (lines - 1)) / 2);
        col.setPadding(0, 0, 0, below);
        for (int n = 0; n < list.size(); n++) {
            Card c = makeCard(list.get(n), w, h, used);
            if (n % perLine == 0) {
                line = new Track(this);
                int count = Math.min(perLine, list.size() - n);
                int lineW = count * w + (count - 1) * dp(AMBI_GAP);
                line.setPadding((screenW - lineW) / 2 - c.padX(), 0, 0, 0);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                // las siguientes, con sitio para la barra y el nombre
                lp.topMargin = (n == 0 ? top : gapV) - c.padTop() - (n == 0 ? 0 : c.padBottom());
                col.addView(line, lp);
                rowViews.add(line);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            if (n % perLine != perLine - 1) lp.rightMargin = dp(AMBI_GAP) - c.padX() * 2;
            line.addView(c, lp);
            // el halo de la última línea ya ocupa parte del hueco de abajo: que no sobre nada para desplazarse
            if (n == list.size() - 1) col.setPadding(0, 0, 0, Math.max(0, below - c.padBottom()));
        }
    }

    private ValueAnimator entranceAnim;

    private List<Card> ambiCards() {
        List<Card> out = new ArrayList<>();
        for (View r : rowViews) collectCards(r, out);
        return out;
    }

    private static final int ORBITA_W = 320, ORBITA_H = 180, ORBITA_CY = 290;   // dp: tarjeta central y su centro en pantalla

    /**
     * Órbita: carrusel con la app con foco en el centro (ver {@link Orbita}) y, abajo, la barra con la
     * memoria y el clima. Todo cabe en la pantalla: nada se desplaza.
     */
    private void orbitaView(List<String> pkgs, Set<String> used) {
        col.setPadding(0, 0, 0, 0);
        View header = col.getChildAt(0);
        header.measure(View.MeasureSpec.makeMeasureSpec(screenW, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int hh = header.getMeasuredHeight();
        FrameLayout stage = new FrameLayout(this);
        stage.setClipChildren(false);
        orbita = new Orbita(this, dp(ORBITA_CY) - hh);
        int w = dp(ORBITA_W), h = dp(ORBITA_H);
        List<App> list = new ArrayList<>();
        for (String pkg : pkgs) { App a = apps.get(pkg); if (a != null) list.add(a); }
        // anillo sin fin: cada app va dos veces (la original y una copia visual) para que siempre haya vecinos
        Map<String, Card> primary = new HashMap<>();
        for (App a : list) {
            Card c = makeCard(a, w, h, used);
            primary.put(a.pkg, c);
            orbita.add(c, true, bannerCache.get(a.pkg + "@" + w + "x" + h), w, h);
        }
        if (list.size() > 1) {
            for (App a : list) {
                Card copia = makeCard(a, w, h, used);
                orbita.add(copia, false, bannerCache.get(a.pkg + "@" + w + "x" + h), w, h);
            }
            // makeCard registra cada tarjeta en focusTargets: la clave vuelve a apuntar a la original
            for (App a : list) focusTargets.put("app:" + a.pkg, primary.get(a.pkg));
        }
        View tune = focusTargets.get("btn:tune");
        orbita.setOnCenter(card -> {
            // arriba, a los botones; desde los botones, abajo vuelve a la app del centro
            if (card.getId() == View.NO_ID) card.setId(View.generateViewId());
            if (tune != null) {
                if (tune.getId() == View.NO_ID) tune.setId(View.generateViewId());
                card.setNextFocusUpId(tune.getId());
            }
            for (String k : new String[]{"btn:tune", "btn:gear"}) {
                View b = focusTargets.get(k);
                if (b != null) b.setNextFocusDownId(card.getId());
            }
        });
        stage.addView(orbita, new FrameLayout.LayoutParams(-1, -1));
        barra = new Barra(this, Identidad.activa ? Identidad.blanco(Identidad.hora()) : Theme.white(1f));
        barra.setPadding(dp(MARGIN), 0, dp(MARGIN), dp(26));
        barra.clima(Clima.guardado(this, cfg.ciudad));
        stage.addView(barra, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        col.addView(stage, new LinearLayout.LayoutParams(-1, screenH - hh));
        rowViews.add(stage);
        pedirClima();
    }

    /** Pide el clima si lo guardado es viejo (como mucho, una vez cada 30 minutos). */
    private void pedirClima() {
        if (barra == null || cfg.ciudad.isEmpty()) return;
        Clima.actualizar(this, cfg.ciudad, d -> { if (barra != null) barra.clima(d); });
    }

    /** Lleva la luz Ambilight a la tarjeta (calcula su luz la primera vez). */
    private void lightAt(Card card, App a, Bitmap banner) {
        if (card.getWidth() == 0) { afterLayout(() -> { if (card.isFocused()) lightAt(card, a, banner); }); return; }
        android.graphics.Rect body = card.body();
        String k = a.pkg + "@" + body.width();
        Light.Glow g = glows.get(k);
        if (g == null) {
            Bitmap src = banner;
            if (src == null) {
                a.load(getPackageManager());
                src = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888);
                if (a.icon != null) { a.icon.setBounds(14, 0, 50, 36); a.icon.draw(new Canvas(src)); }
            }
            g = Light.Glow.make(src, body.width(), body.height(), theme.accent);
            glows.put(k, g);
        }
        int[] p = new int[2], q = new int[2];
        card.getLocationInWindow(p);
        light.getLocationInWindow(q);
        float cx = p[0] - q[0] + body.centerX(), cy = p[1] - q[1] + body.centerY();
        if (orbita != null) {
            cx = light.getWidth() / 2f;
            cy = dp(ORBITA_CY) - q[1];
            orbita.poolColor(g.tone, cfg.animations);
            orbita.poolLevel(1, cfg.animations);
        }
        light.to(g, cx, cy, cfg.animations);
        Identidad.ultimaLuz = g.tone | 0xFF000000;
    }

    private View rowView(Config.Row r, Set<String> used) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        row.setTag(r);

        TextView title = new TextView(this);
        title.setText(r.name.toUpperCase());
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        title.setLetterSpacing(0.28f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(Theme.white(0.58f));
        title.setPadding(dp(74), dp(rowViews.isEmpty() ? 22 : 6), 0, 0);
        row.addView(title);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        hs.setClipChildren(false);
        hs.setClipToPadding(false);
        // los bordes difuminados usan capas: gratis con GPU, caros dibujando con CPU
        hs.setHorizontalFadingEdgeEnabled(cfg.gpu);
        hs.setFadingEdgeLength(dp(64));

        int[] size = cardSize(r.big);
        Track track = new Track(this);
        int padX = 0;
        for (String pkg : r.apps) {
            App a = apps.get(pkg);
            if (a == null) continue;
            Card c = makeCard(a, size[0], size[1], used);
            padX = c.padX();
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = dp(22) - padX * 2;
            track.addView(c, lp);
        }
        track.setPadding(dp(72) - padX, 0, dp(72) - padX, 0);
        hs.addView(track);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = -dp(8);
        row.addView(hs, hlp);
        rowViews.add(row);
        return row;
    }

    private int[] cardSize(boolean big) {
        float w;
        switch (cfg.cardSize) {
            case "s": w = 140; break;
            case "l": w = 196; break;
            default: w = 168;
        }
        if (big) w *= 1.25f;
        return new int[]{dp(w), dp(w * 9f / 16f)};
    }

    private Card makeCard(App a, int w, int h, Set<String> used) {
        String bk = a.pkg + "@" + w + "x" + h;
        Bitmap banner = bannerCache.get(bk);
        if (banner == null && !bannerCache.containsKey(bk)) {
            a.load(getPackageManager());
            if (a.banner != null) {
                banner = rasterize(a.banner, Math.round(w * Card.FOCUS_SCALE), Math.round(h * Card.FOCUS_SCALE));
                if (!glowCache.containsKey(a.pkg)) glowCache.put(a.pkg, Backdrop.dominant(banner, 0));
                // el original (a máxima densidad, varios MB) ya no hace falta: si se vuelve a necesitar, se recarga
                a.banner = null;
                a.loaded = false;
            }
            bannerCache.put(bk, banner);
        }
        used.add(bk);
        Drawable icon = null;
        if (banner == null) {
            a.load(getPackageManager());
            icon = a.icon;
        }
        Integer g = glowCache.get(a.pkg);
        int glow = g == null || g == 0 ? theme.accent : g;

        String key = "app:" + a.pkg;
        boolean ambi = cfg.ambilight();
        Card c = new Card(this, key, label(a.pkg), banner, icon, glow, w, h, ambi ? Card.CAPTION_NEVER : cfg.captionMode(), cfg.animations && cfg.gpu);
        if (ambi) c.setAmbilight();
        final Bitmap bannerForLight = banner;
        c.setOnClickListener(v -> { if (moving == null) press(v, () -> launchApp(a, v)); });
        c.setOnLongClickListener(v -> { appMenu(a.pkg); return true; });
        c.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_MENU && e.getAction() == KeyEvent.ACTION_UP) {
                appMenu(a.pkg);
                return true;
            }
            return false;
        });
        c.setFocusListener((card, has) -> {
            if (!has) return;
            lastFocusKey = key;
            int dy = revealRow(card);
            if (ambi) {
                if (dy == 0) lightAt(card, a, bannerForLight);
                else handler.postDelayed(() -> { if (card.isFocused()) lightAt(card, a, bannerForLight); }, Motion.forDistance(dy, density));
                return;
            }
            glowAt(card, glow, dy);
            // solo si hubo desplazamiento hace falta reajustar la luz cuando termina
            if (dy != 0) handler.postDelayed(() -> { if (card.isFocused()) glowAt(card, glow, 0); }, 360);
        });
        if (a.pkg.equals(moving)) c.setMoving(true);
        focusTargets.put(key, c);
        return c;
    }

    /**
     * Rasteriza un banner al tamaño pedido con reducción progresiva (mitades sucesivas con filtrado):
     * más nítido que escalar de golpe. Con mipmaps para que la GPU lo reduzca bien en reposo.
     */
    private static Bitmap rasterize(Drawable d, int w, int h) {
        int iw = d.getIntrinsicWidth(), ih = d.getIntrinsicHeight();
        Bitmap cur;
        if (iw > w && ih > h && d instanceof BitmapDrawable && ((BitmapDrawable) d).getBitmap() != null) {
            cur = ((BitmapDrawable) d).getBitmap();
            while (cur.getWidth() / 2 >= w && cur.getHeight() / 2 >= h) {
                Bitmap half = Bitmap.createScaledBitmap(cur, cur.getWidth() / 2, cur.getHeight() / 2, true);
                if (cur != ((BitmapDrawable) d).getBitmap()) cur.recycle();
                cur = half;
            }
            Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG | android.graphics.Paint.ANTI_ALIAS_FLAG);
            new Canvas(out).drawBitmap(cur, null, new android.graphics.Rect(0, 0, w, h), p);
            if (cur != ((BitmapDrawable) d).getBitmap()) cur.recycle();
            out.setHasMipMap(true);
            return out;
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, w, h);
        d.draw(new Canvas(out));
        out.setHasMipMap(true);
        return out;
    }

    private String backdropKeyNow() {
        File img = new File(cfg.dir(), cfg.wallpaperFile);
        String k = theme.id + "-" + cfg.wallpaper + "-" + screenW + "x" + screenH;
        if ("image".equals(cfg.wallpaper)) k += "-" + img.lastModified();
        return k;
    }

    private File backdropFile(String key) {
        return new File(getCacheDir(), "fondo-" + key + ".565");
    }

    /**
     * Fondo a pantalla completa con el grano horneado (se dibuja 1:1 en una sola pasada). Se guarda en
     * disco: cargarlo cuesta ~10 ms. Si aún no existe se genera en segundo plano y mientras tanto se
     * usa el color base del tema (devuelve null); al terminar se sustituye sin parpadeo.
     */
    private Bitmap backdrop() {
        final String k = backdropKeyNow();
        if (backdrop != null && k.equals(backdropKey)) return backdrop;
        Bitmap cached = Backdrop.load(backdropFile(k), screenW, screenH);
        if (cached != null) {
            backdrop = cached;
            backdropKey = k;
            return backdrop;
        }
        if (!k.equals(backdropJob)) {
            backdropJob = k;
            final Theme t = theme;
            final boolean image = "image".equals(cfg.wallpaper);
            final File imgFile = new File(cfg.dir(), cfg.wallpaperFile);
            new Thread(() -> {
                Bitmap src = image && imgFile.exists() ? decode(imgFile) : null;
                Bitmap b = Backdrop.render(screenW, screenH, t, src, t.blob.length > 0 || src != null);
                if (src != null) src.recycle();
                File f = backdropFile(k);
                Backdrop.save(f, b);
                File[] old = getCacheDir().listFiles((dir, n) -> n.startsWith("fondo-") && !n.equals(f.getName()));
                if (old != null) for (File o : old) o.delete();   // solo se conserva el vigente
                handler.post(() -> {
                    backdropJob = null;
                    if (!k.equals(backdropKeyNow())) return;   // mientras tanto cambió el tema
                    backdrop = b;
                    backdropKey = k;
                    Backdrop.Drawable d = new Backdrop.Drawable(b, false);
                    if (homeBg != null) homeBg = d; else if (root != null) root.setBackground(d);
                });
            }, "fondo").start();
        }
        return null;
    }

    private Bitmap decode(File f) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        int sample = 1;
        while (o.outWidth / (sample * 2) >= screenW) sample *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    // ================================================================== foco, profundidad y movimiento

    private void focusFirst(String key) {
        if (sheet != null) return;
        // el anillo se centra ya, antes del primer fotograma (si no, se veía uno con la primera app en el centro)
        if (orbita != null && col != null) {
            View c = key != null ? focusTargets.get(key) : null;
            if (c instanceof Card) orbita.centerOn((Card) c, false);
        }
        handler.post(() -> {
            if (sheet != null || col == null) return;
            View v = key != null ? focusTargets.get(key) : null;
            if (v == null) {
                for (Config.Row r : cfg.rows) {
                    if (!r.apps.isEmpty()) {
                        v = focusTargets.get("app:" + r.apps.get(0));
                        if (v != null) break;
                    }
                }
            }
            if (orbita != null && !(v instanceof Card)) v = orbita.center();
            if (orbita != null && v != null) orbita.centerOn((Card) v, false);
            if (v != null) v.requestFocus();
            dimRows(v, false);
        });
    }

    /**
     * Desde la primera línea de apps, «arriba» va al botón de cabecera más cercano en horizontal
     * (los botones están a la derecha y el buscador de foco de Android no los alcanza solo).
     */
    private void linkHeader() {
        if (rowViews.isEmpty() || orbita != null) return;
        List<Card> first = new ArrayList<>();
        collectCards(rowViews.get(0), first);
        String[] keys = {"btn:tune", "btn:tune", "btn:gear"};
        View[] btns = new View[keys.length];
        for (int i = 0; i < keys.length; i++) {
            btns[i] = focusTargets.get(keys[i]);
            if (btns[i] != null && btns[i].getId() == View.NO_ID) btns[i].setId(View.generateViewId());
        }
        int n = first.size();
        for (int i = 0; i < n; i++) {
            // reparto: las últimas columnas a Ajustes y Personalizar, el resto a la cuenta
            int b = i == n - 1 && n > 2 ? 2 : i == n - 2 && n > 3 ? 1 : 0;
            if (btns[b] != null) first.get(i).setNextFocusUpId(btns[b].getId());
        }
        // y desde los botones, «abajo» vuelve a la primera app
        if (!first.isEmpty()) {
            Card c0 = first.get(0);
            if (c0.getId() == View.NO_ID) c0.setId(View.generateViewId());
            for (View b : btns) if (b != null) b.setNextFocusDownId(c0.getId());
        }
    }

    private static void collectCards(View v, List<Card> out) {
        if (v instanceof Card) out.add((Card) v);
        else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectCards(g.getChildAt(i), out);
        }
    }

    /** Clave ("app:…" o "btn:…") de la vista con foco. */
    private String currentKey() {
        View f = getCurrentFocus();
        // las copias del anillo de Órbita no están en focusTargets: su clave es la de la original
        if (f instanceof Card) return ((Card) f).key;
        for (Map.Entry<String, View> e : focusTargets.entrySet()) if (e.getValue() == f) return e.getKey();
        return null;
    }

    /** La fila con foco a plena luz; el resto se retira (transparencia), dando profundidad. */
    private void dimRows(View focused, boolean animate) {
        if (col == null || focused == null) return;
        View row = focused;
        while (row != null && row.getParent() != col) row = row.getParent() instanceof View ? (View) row.getParent() : null;
        if (row == null || row == dimmedFor) return;
        dimmedFor = row;
        boolean inHeader = col.indexOfChild(row) == 0;
        if (!cfg.gpu || cfg.grid()) return;   // capas: solo con GPU; en cuadrícula todo a plena luz
        for (View r : rowViews) {
            float target = inHeader ? 0.82f : (r == row ? 1f : 0.5f);
            if (animate && cfg.animations) r.animate().alpha(target).setDuration(240).setInterpolator(new DecelerateInterpolator()).start();
            else r.setAlpha(target);
        }
    }

    /**
     * Posición vertical fija para la fila con foco (como en Google TV): la primera fila deja ver la
     * cabecera; las siguientes se colocan a la misma altura, con la anterior asomando por arriba.
     */
    /** @return cuánto se va a desplazar la vista en vertical (para colocar la luz donde acabará la tarjeta). */
    private int revealRow(View card) {
        View row = card;
        while (row != null && row.getParent() != col) row = row.getParent() instanceof View ? (View) row.getParent() : null;
        if (row == null) return 0;
        int idx = col.indexOfChild(row);
        int max = Math.max(0, col.getHeight() - scroll.getHeight());
        int target;
        if (cfg.ambilight()) {
            target = 0;   // pantalla fija: todo cabe sin desplazarse
        } else if (cfg.grid()) {
            // cuadrícula: solo se desplaza lo justo para ver la línea entera
            int y = scroll.getScrollY(), h = scroll.getHeight(), m = dp(40);
            target = idx <= 1 ? 0 : row.getTop() - m < y ? row.getTop() - m : row.getBottom() + m > y + h ? row.getBottom() + m - h : y;
            target = Math.min(max, Math.max(0, target));
        } else {
            target = idx <= 1 ? 0 : Math.min(max, Math.max(0, row.getTop() - dp(118)));
        }
        int dy = target - scroll.getScrollY();
        if (dy != 0) {
            if (cfg.animations) animateScroll(target); else scroll.scrollTo(0, target);
        }
        return dy;
    }

    private ValueAnimator scrollAnim;

    /** Desplazamiento con la curva común; la duración crece con la distancia. */
    private void animateScroll(int target) {
        if (scrollAnim != null) scrollAnim.cancel();
        int from = scroll.getScrollY();
        scrollAnim = ValueAnimator.ofInt(from, target);
        scrollAnim.setDuration(Motion.forDistance(target - from, density));
        scrollAnim.setInterpolator(Motion.MOVE);
        scrollAnim.addUpdateListener(a -> scroll.scrollTo(0, (int) a.getAnimatedValue()));
        scrollAnim.start();
    }

    /** Lleva la luz ambiental al centro de la tarjeta (descontando el desplazamiento pendiente). */
    private void glowAt(Card card, int color, int pendingDy) {
        if (ambient == null) return;
        int[] a = new int[2], b = new int[2];
        card.getLocationInWindow(a);
        root.getLocationInWindow(b);
        android.graphics.Rect r = card.body();
        ambient.to(a[0] - b[0] + r.centerX(), a[1] - b[1] + r.centerY() - pendingDy, color, true);
    }

    /**
     * Las filas suben suavemente al volver a Inicio. Empieza tras el primer fotograma (en el que se
     * suben las texturas a la GPU) para que la animación no arranque con un tirón.
     */
    /**
     * Al volver a Inicio: escaneo holográfico. Una línea de luz con estela baja por la cuadrícula y
     * cada línea de apps se revela (recortada justo por la línea) a medida que la luz pasa; la cabecera
     * aparece con un fundido. Recortar no cuesta nada a la GPU, al contrario que fundir 15 tarjetas.
     */
    /** Deja la cuadrícula oculta (recortada) y la cabecera casi transparente hasta que corra el escaneo. */
    private void prepareEntrance() {
        View header = col == null ? null : col.getChildAt(0);
        if (header != null) header.setAlpha(0.01f);
        if (cfg.ambilight()) {
            light.reset();
            light.setLevel(0, false);
            if (entranceAnim != null) entranceAnim.cancel();
            for (Card c : ambiCards()) {
                c.setEntrance(0f, dp(16));
                if (orbita != null) orbita.floorAlpha(c, 0f);
            }
            return;
        }
        final android.graphics.Rect hidden = new android.graphics.Rect(-10000, -10000, 10000, 0);
        for (View r : rowViews) r.setClipBounds(hidden);
        if (scanAnim != null) scanAnim.cancel();
    }

    private void runEntrance() {
        entrancePending = false;
        View header = col == null ? null : col.getChildAt(0);
        if (cfg.ambilight()) {
            // las tarjetas se encienden de izquierda a derecha y la luz llega detrás
            if (header != null) header.animate().alpha(1f).setDuration(Motion.LONG).setInterpolator(Motion.FADE).start();
            // en Órbita, de la central hacia fuera; el suelo de cada tarjeta se funde con ella
            final List<Card> cards = orbita != null ? orbita.entranceOrder() : ambiCards();
            final long step = 45, dur = 480, total = dur + step * Math.max(0, cards.size() - 1);
            entranceAnim = ValueAnimator.ofFloat(0, total);
            entranceAnim.setDuration(total);
            entranceAnim.setInterpolator(null);
            entranceAnim.addUpdateListener(an -> {
                float ms = (float) an.getAnimatedValue();
                for (int i = 0; i < cards.size(); i++) {
                    float t = Motion.clamp01((ms - step * i) / dur);
                    float a = Motion.FADE.getInterpolation(t);
                    cards.get(i).setEntrance(a, dp(16) * (1 - Motion.ENTER.getInterpolation(t)));
                    if (orbita != null) orbita.floorAlpha(cards.get(i), a);
                }
            });
            entranceAnim.start();
            // con el foco en la cabecera (al volver de Ajustes) la luz se queda baja, no apagada
            handler.postDelayed(() -> light.setLevel(getCurrentFocus() instanceof Card ? 1 : 0.35f, true), 140);
            return;
        }
        if (col == null || rowViews.isEmpty() || scan == null) {
            for (View r : rowViews) r.setClipBounds(null);
            if (header != null) header.setAlpha(1f);
            return;
        }
        if (header != null) header.animate().alpha(1f).setDuration(Motion.MEDIUM).setInterpolator(Motion.FADE).start();
        View first = rowViews.get(0), last = rowViews.get(rowViews.size() - 1);
        final float from = first.getTop() - dp(6), to = last.getBottom() + dp(4);
        View fc = getCurrentFocus();
        scan.setAccent(fc instanceof Card ? 0xFFFFFFFF : theme.accent);
        final List<View> rows = new ArrayList<>(rowViews);
        scanAnim = ValueAnimator.ofFloat(0f, 1f);
        scanAnim.setDuration(Math.max(520, Math.min(760, (long) ((to - from) / density * 1.5f))));
        scanAnim.setInterpolator(Motion.MOVE);
        final android.graphics.Rect clip = new android.graphics.Rect();
        scanAnim.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue(), y = from + (to - from) * t;
            for (View r : rows) {
                int reveal = (int) (y - r.getTop());
                if (reveal >= r.getHeight() + dp(40)) r.setClipBounds(null);
                else {
                    clip.set(-10000, -10000, 10000, Math.max(0, reveal));
                    r.setClipBounds(clip);
                }
            }
            float fade = t < 0.08f ? t / 0.08f : t > 0.85f ? (1 - t) / 0.15f : 1f;
            scan.set(y - scroll.getScrollY() + scroll.getTop(), fade);
        });
        scanAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator x) {
                for (View r : rows) r.setClipBounds(null);
                scan.set(-1, 0);
            }
        });
        scanAnim.start();
    }

    private void startMove(String pkg) {
        moving = pkg;
        View v = focusTargets.get("app:" + pkg);
        if (v instanceof Card) ((Card) v).setMoving(true);
        toast("Mueve con las flechas · OK para terminar");
    }

    private void moveStep(int dx, int dy) {
        Config.Row r = cfg.rowOf(moving);
        if (r == null) return;
        int i = r.apps.indexOf(moving);
        if (cfg.orbita()) {
            // en el anillo solo hay izquierda y derecha, y no tiene extremos: da la vuelta
            int n = r.apps.size();
            if (dx == 0 || n < 2) return;
            int j = ((i + dx) % n + n) % n;
            r.apps.remove(i);
            r.apps.add(j, moving);
            build("app:" + moving);
            return;
        }
        if (cfg.grid()) {
            int j = i + dx + dy * gridColumns();
            if (j < 0 || j >= r.apps.size()) return;
            r.apps.remove(i);
            r.apps.add(j, moving);
            build("app:" + moving);
            return;
        }
        if (dx != 0) {
            int j = i + dx;
            if (j < 0 || j >= r.apps.size()) return;
            r.apps.set(i, r.apps.get(j));
            r.apps.set(j, moving);
        } else {
            int ri = cfg.rows.indexOf(r) + dy;
            while (ri >= 0 && ri < cfg.rows.size() && cfg.rows.get(ri).apps.isEmpty()) ri += dy;
            if (ri < 0 || ri >= cfg.rows.size()) return;
            Config.Row t = cfg.rows.get(ri);
            r.apps.remove(moving);
            t.apps.add(Math.min(i, t.apps.size()), moving);
        }
        build("app:" + moving);
    }

    private void endMove() {
        String pkg = moving;
        moving = null;
        saveConfig();
        if (built) build("app:" + pkg);
    }

    private void forgetPackage(String pkg) {
        glowCache.remove(pkg);
        bannerCache.keySet().removeIf(k -> k.startsWith(pkg + "@"));
    }

    // ================================================================== apps

    private void loadApps() {
        apps.clear();
        if (demoApps != null) {
            for (App a : demoApps) apps.put(a.pkg, a);
            return;
        }
        PackageManager pm = getPackageManager();
        addApps(pm, pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0), true);
        addApps(pm, pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0), false);
    }

    private void addApps(PackageManager pm, List<ResolveInfo> list, boolean leanback) {
        for (ResolveInfo ri : list) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || apps.containsKey(pkg)) continue;
            apps.put(pkg, new App(pkg, ri.loadLabel(pm).toString(), new ComponentName(pkg, ri.activityInfo.name), leanback, ri));
        }
    }

    private String label(String pkg) {
        String custom = cfg.names.get(pkg);
        if (!TextUtils.isEmpty(custom)) return custom;
        App a = apps.get(pkg);
        return a != null ? a.label : pkg;
    }

    /**
     * Pulsación: la tarjeta se hunde un instante, emite una onda de luz de su color y la app se abre
     * mientras la onda sigue expandiéndose.
     */
    private void press(View v, Runnable then) {
        if (!cfg.animations || !cfg.gpu) {
            then.run();
            return;
        }
        if (v instanceof Card) ((Card) v).pulse();
        // vuelve a la escala de foco (al pulsar, la tarjeta puede estar aún a medio crecer)
        float s = v instanceof Card && v.isFocused() ? Card.FOCUS_SCALE : v.getScaleX();
        v.animate().scaleX(s * 0.95f).scaleY(s * 0.95f).setDuration(80).setInterpolator(Motion.EXIT).withEndAction(() ->
                v.animate().scaleX(s).scaleY(s).setDuration(220).setInterpolator(Motion.ENTER).start()).start();
        handler.postDelayed(then, 150);
    }

    private void launchApp(App a, View from) {
        Intent i = new Intent(Intent.ACTION_MAIN)
                .addCategory(a.leanback ? Intent.CATEGORY_LEANBACK_LAUNCHER : Intent.CATEGORY_LAUNCHER)
                .setComponent(a.cn)
                .addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        // en Fire TV, abrir el launcher de Amazon a propósito: el portero no lo devuelve a Inicio
        if (Portero.AMAZON.equals(a.cn.getPackageName())) Portero.amazonUntil = android.os.SystemClock.uptimeMillis() + 3000;
        Bundle opts = null;
        if (from != null && cfg.animations) {
            // la app "crece" desde su tarjeta
            android.graphics.Rect r = from instanceof Card ? ((Card) from).body() : new android.graphics.Rect(0, 0, from.getWidth(), from.getHeight());
            opts = android.app.ActivityOptions.makeScaleUpAnimation(from, r.left, r.top, r.width(), r.height()).toBundle();
        }
        launch(i, opts);
    }

    private void launch(Intent i) { launch(i, null); }

    /**
     * Ajustes del sistema por la vía de Android TV (en Fire TV, ACTION_SETTINGS rebota por el launcher
     * de Amazon antes de abrirlos); si la tele no la tiene, los Ajustes de siempre.
     */
    private Intent systemSettings() {
        Intent tv = new Intent(Intent.ACTION_MAIN).addCategory("android.intent.category.LEANBACK_SETTINGS");
        return tv.resolveActivity(getPackageManager()) != null ? tv : new Intent(Settings.ACTION_SETTINGS);
    }

    private void launch(Intent i, Bundle opts) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), opts);
        } catch (Exception e) {
            toast("No se pudo abrir");
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    // ================================================================== paneles de cristal

    /** Instantánea reducida (1/f) y desenfocada de la pantalla, para el cristal. */
    Bitmap snapshot() { return snapshot(10, 5); }

    Bitmap snapshot(int f, int radius) {
        Bitmap b = Bitmap.createBitmap(Math.max(1, root.getWidth() / f), Math.max(1, root.getHeight() / f), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.scale(1f / f, 1f / f);
        android.graphics.drawable.Drawable bg = homeBg != null ? homeBg : root.getBackground();
        if (bg != null) {
            bg.setBounds(0, 0, root.getWidth(), root.getHeight());
            bg.draw(c);
        }
        c.translate(scroll.getLeft(), scroll.getTop());
        scroll.draw(c);
        Backdrop.blur(b, radius);
        return b;
    }

    private void afterLayout(Runnable r) {
        root.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override public void onGlobalLayout() {
                root.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                r.run();
            }
        });
        root.requestLayout();
    }

    private void openSheet(Sheet.Page first) {
        if (sheet != null || sheetPending) return;
        sheetReturn = currentKey();
        sheetPending = true;
        captureScreen(light -> {
            sheetPending = false;
            if (sheet != null || !built) return;
            Bitmap blur = Backdrop.heavier(light);
            scroll.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            sheet = new Sheet(this, theme, light, blur, () -> {
                sheet = null;
                coverHome(false);
                scroll.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
                String k = sheetReturn;
                sheetReturn = null;
                focusFirst(k);
            });
            sheet.setCoverListener(this::coverHome);
            sheet.open(root, first, cfg.animations);
        });
    }

    /** Con el menú abierto y el fondo desenfocado cubriéndolo todo, Inicio deja de dibujarse debajo. */
    private void coverHome(boolean covered) {
        int vis = covered ? View.INVISIBLE : View.VISIBLE;
        scroll.setVisibility(vis);
        if (ambient != null) ambient.setVisibility(vis);
        if (fondo != null && fondoOn) fondo.setVisibility(vis);   // tapados por el menú: que no sigan animándose
        if (light != null) light.setVisibility(vis);
        if (covered) {
            homeBg = root.getBackground();
            root.setBackground(null);
        } else if (homeBg != null) {
            root.setBackground(homeBg);
            homeBg = null;
        }
    }

    private android.graphics.drawable.Drawable homeBg;

    private boolean sheetPending;

    /**
     * Captura de lo que hay en pantalla a 1/4 y con desenfoque ligero. Con GPU se copia directamente
     * la imagen ya dibujada (PixelCopy, unos milisegundos); sin GPU se redibuja por software.
     */
    private void captureScreen(java.util.function.Consumer<Bitmap> done) {
        int w = Math.max(1, root.getWidth() / 4), h = Math.max(1, root.getHeight() / 4);
        if (cfg.gpu && android.os.Build.VERSION.SDK_INT >= 26) {
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            try {
                android.view.PixelCopy.request(getWindow(), b, result -> {
                    if (result == android.view.PixelCopy.SUCCESS) {
                        Backdrop.blur(b, 1);
                        done.accept(b);
                    } else {
                        done.accept(snapshot(4, 1));
                    }
                }, handler);
                return;
            } catch (Exception ignored) {
            }
        }
        done.accept(snapshot(4, 1));
    }

    private void openSettings() {
        openSheet(settingsPage());
    }

    private Sheet.Page settingsPage() {
        return new Sheet.Page("Personalizar")
                .nav("Tema", () -> theme.name, () -> sheet.push(themePage()))
                .nav("Fondo", () -> "image".equals(cfg.wallpaper) ? "Imagen" : "Generado", () -> sheet.push(wallpaperPage()))
                .nav("Distribución", () -> cfg.orbita() ? "Órbita" : cfg.ambilight() ? "Ambilight" : cfg.grid() ? "Cuadrícula" : "Filas", () -> sheet.push(choicePage(
                        "Distribución", new String[]{"orbita", "ambilight", "grid", "rows"}, new String[]{"Órbita (carrusel centrado con luz)", "Ambilight (fila centrada con luz)", "Cuadrícula (sin categorías)", "Filas por categorías"},
                        () -> cfg.layout, v -> cfg.layout = v)))
                .nav("Tamaño de tarjetas", () -> nameOf(Config.SIZES, Config.SIZE_NAMES, cfg.cardSize), () -> sheet.push(choicePage(
                        "Tamaño de tarjetas", Config.SIZES, Config.SIZE_NAMES, () -> cfg.cardSize, v -> cfg.cardSize = v)))
.nav("Reflejos", () -> nameOf(Config.REFLECTIONS, Config.REFLECTION_NAMES, cfg.reflections), () -> sheet.push(choicePage(
                        "Reflejos", Config.REFLECTIONS, Config.REFLECTION_NAMES, () -> cfg.reflections, v -> cfg.reflections = v)))
                                .nav("Nombres de las apps", () -> nameOf(Config.CAPTIONS, Config.CAPTION_NAMES, cfg.captions), () -> sheet.push(choicePage(
                        "Nombres de las apps", Config.CAPTIONS, Config.CAPTION_NAMES, () -> cfg.captions, v -> cfg.captions = v)))
.toggle("Luz ambiental", () -> cfg.ambient, () -> {
                    cfg.ambient = !cfg.ambient;
                    saveConfig();
                    sheet.close(false);
                    recreate();
                })
                .toggle("Reloj", () -> cfg.showClock, () -> { cfg.showClock = !cfg.showClock; apply(); })
                .toggle("Animaciones", () -> cfg.animations, () -> { cfg.animations = !cfg.animations; apply(); })
                .toggle("Aceleración por GPU (desactivar ahorra ~20 MB)", () -> cfg.gpu, () -> {
                    cfg.gpu = !cfg.gpu;
                    saveConfig();
                    sheet.close(false);
                    recreate();
                })
                .nav("Filas", () -> String.valueOf(cfg.rows.size()), () -> sheet.push(rowsPage()))
                .nav("Apps ocultas", () -> String.valueOf(cfg.hidden.size()), () -> sheet.push(hiddenPage()))
                .action("Ajustes de Android", () -> launch(systemSettings()))
                .nav("Acerca de Inicio", null, () -> sheet.push(aboutPage()));
    }

    private Sheet.Page themePage() {
        Sheet.Page p = new Sheet.Page("Tema");
        for (Theme t : Theme.ALL) {
            p.radio(t.name, () -> theme.id.equals(t.id), () -> { cfg.theme = t.id; apply(); });
            int[] sw = t.blobColor.length >= 2 ? new int[]{t.blobColor[0], t.blobColor[1], t.base1} : new int[]{0xFF3A3A3A, 0xFF000000};
            p.swatch(sw);
        }
        return p;
    }

    private Sheet.Page wallpaperPage() {
        File img = new File(cfg.dir(), cfg.wallpaperFile);
        return new Sheet.Page("Fondo")
                .caption("Para usar una imagen propia, cópiala como\n" + img.getPath() + "\n(por USB o con adb push).")
                .radio("Generado (luz del tema)", () -> !"image".equals(cfg.wallpaper), () -> { cfg.wallpaper = "aurora"; apply(); })
                .radio("Imagen propia", () -> "image".equals(cfg.wallpaper), () -> {
                    if (!img.exists()) {
                        toast("No encuentro " + img.getName() + " en " + img.getParent());
                        return;
                    }
                    cfg.wallpaper = "image";
                    apply();
                });
    }

    private Sheet.Page choicePage(String title, String[] values, String[] names,
                                  java.util.function.Supplier<String> get, java.util.function.Consumer<String> set) {
        Sheet.Page p = new Sheet.Page(title);
        for (int i = 0; i < values.length; i++) {
            String v = values[i];
            p.radio(names[i], () -> v.equals(get.get()), () -> { set.accept(v); apply(); });
        }
        return p;
    }

    private Sheet.Page rowsPage() {
        Sheet.Page p = new Sheet.Page("Filas").caption("Las apps nuevas aparecen en la fila «Apps».");
        for (Config.Row r : cfg.rows) {
            p.nav(r.name, () -> r.apps.size() + (r.apps.size() == 1 ? " app" : " apps"), () -> sheet.push(rowPage(r)));
        }
        p.action("+  Nueva fila", () -> sheet.push(new Sheet.Page("Nueva fila").input("", "Nombre de la fila", s -> {
            if (s.isEmpty()) return;
            cfg.rows.add(0, new Config.Row(s));
            apply();
            sheet.back();
            sheet.replace(rowsPage());
        })));
        return p;
    }

    private Sheet.Page rowPage(Config.Row r) {
        return new Sheet.Page(r.name)
                .nav("Renombrar", () -> r.name, () -> sheet.push(new Sheet.Page("Renombrar fila").input("", r.name, s -> {
                    if (s.isEmpty()) { sheet.back(); return; }
                    r.name = s;
                    apply();
                    sheet.back();
                    sheet.replace(rowPage(r));
                })))
                .toggle("Tarjetas grandes", () -> r.big, () -> { r.big = !r.big; apply(); })
                .action("Subir", () -> shiftRow(r, -1))
                .action("Bajar", () -> shiftRow(r, 1))
                .action("Eliminar fila", () -> {
                    cfg.rows.remove(r);
                    apply();       // reconcile() lleva sus apps a «Apps»
                    sheet.back();
                    sheet.replace(rowsPage());
                });
    }

    private void shiftRow(Config.Row r, int d) {
        int i = cfg.rows.indexOf(r), j = i + d;
        if (j < 0 || j >= cfg.rows.size()) return;
        cfg.rows.remove(i);
        cfg.rows.add(j, r);
        apply();
    }

    private Sheet.Page hiddenPage() {
        Sheet.Page p = new Sheet.Page("Apps ocultas");
        if (cfg.hidden.isEmpty()) p.caption("No hay ninguna app oculta.");
        else p.caption("Elige una para volver a mostrarla.");
        for (String pkg : new ArrayList<>(cfg.hidden)) {
            p.action(label(pkg), () -> {
                cfg.hidden.remove(pkg);
                apply();
                sheet.replace(hiddenPage());
            });
        }
        return p;
    }

    private Sheet.Page aboutPage() {
        long mb = Math.round(Debug.getPss() / 1024.0);
        return new Sheet.Page("Inicio")
                .caption("Launcher ligero hecho a medida. Solo usa Internet para el clima de Órbita (Open-Meteo): "
                        + "no muestra anuncios ni recomendaciones.\n\n"
                        + "Memoria en uso: " + mb + " MB\n"
                        + "Gráficos: " + (cfg.gpu ? "GPU (modo fluido)" : "CPU (ahorro)") + "\n"
                        + "Configuración: " + cfg.file.getPath())
                .action("Recargar configuración", () -> { loadConfig(); apply(); toast("Configuración recargada"); });
    }

    private void appMenu(String pkg) {
        App a = apps.get(pkg);
        Config.Row row = cfg.rowOf(pkg);
        if (a == null || row == null) return;
        openSheet(new Sheet.Page(label(pkg)).caption(row.name)
                .action("Abrir", () -> { sheet.close(false); launchApp(a, null); })
                .action("Mover", () -> { sheet.close(false); startMove(pkg); })
                .nav("Mover a la fila", () -> row.name, () -> sheet.push(moveToRowPage(pkg)))
                .nav("Renombrar", null, () -> sheet.push(new Sheet.Page("Renombrar").input("", label(pkg), s -> {
                    if (s.isEmpty()) { sheet.back(); return; }          // vacío: no cambia nada
                    if (s.equals(a.label)) cfg.names.remove(pkg); else cfg.names.put(pkg, s);
                    apply();
                    sheet.close(true);
                })))
                .action(cfg.names.containsKey(pkg) ? "Restaurar nombre original" : null, () -> {
                    cfg.names.remove(pkg);
                    apply();
                    sheet.close(true);
                })
                .action("Ocultar", () -> {
                    cfg.hidden.add(pkg);
                    sheetReturn = null;
                    apply();
                    sheet.close(true);
                })
                .action("Información de la app", () -> {
                    sheet.close(false);
                    launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg)));
                }));
    }

    private Sheet.Page moveToRowPage(String pkg) {
        Sheet.Page p = new Sheet.Page("Mover a la fila");
        for (Config.Row r : cfg.rows) {
            p.radio(r.name, () -> r.apps.contains(pkg), () -> {
                Config.Row from = cfg.rowOf(pkg);
                if (from == r) return;
                if (from != null) from.apps.remove(pkg);
                r.apps.add(0, pkg);
                apply();
            });
        }
        return p;
    }

    private static String nameOf(String[] values, String[] names, String v) {
        for (int i = 0; i < values.length; i++) if (values[i].equals(v)) return names[i];
        return v;
    }

    private int dp(float v) { return (int) (v * density + 0.5f); }

    // ---------------------------------------------------------------- acceso para las capturas de prueba
    View viewFor(String key) { return focusTargets.get(key); }
    void openSettingsForTest() { openSettings(); }
    void openAppMenuForTest(String pkg) { appMenu(pkg); }
    void startMoveForTest(String pkg) { startMove(pkg); }
    Sheet sheetForTest() { return sheet; }
    void pushThemePageForTest() { sheet.push(themePage()); }
}
