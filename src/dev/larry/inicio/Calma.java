package dev.larry.inicio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Environment;
import android.os.SystemClock;
import android.service.dreams.DreamService;
import android.view.View;
import android.view.WindowManager;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import java.util.Random;

/**
 * Salvapantallas «Calma» (estilo Ambilight, pensado para el Fire TV). Reloj y fecha finos abajo a la
 * izquierda, derivando para no marcar el panel. Va aparte de {@link Reposo} para no cambiar el
 * salvapantallas de las otras teles. Dos fondos:
 * - Fotos de /sdcard/Inicio/fondos (*.jpg, serie «una sola luz», preparadas en el PC con
 *   firetv/diseno/reposo/fondos.py): a pantalla completa, una a la vez, naciendo de un filo de luz y
 *   cerrándose hacia él; colección según el momento del día. Nunca dos fotos a la vez (caro en esta GPU).
 * - Sin fotos: luz viva, cuatro manchas de colores vivos sin bordes que derivan despacio, en 20 escenas
 *   (paletas) que se turnan interpolando colores. Maqueta: firetv/diseno/reposo/calma.py.
 */
public class Calma extends DreamService {
    private Sky sky;

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);   // cualquier tecla despierta y el sistema vuelve a donde estaba
        setFullscreen(true);
        // la app va sin aceleración por defecto; aquí los degradados a pantalla completa necesitan la GPU
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED);
        sky = new Sky(this);
        setContentView(sky);
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        sky.start();
    }

    @Override
    public void onDreamingStopped() {
        sky.stop();
        super.onDreamingStopped();
    }

    /** Escenas: nombre y cuatro colores (manchas 1..4). Las mismas que firetv/diseno/reposo/escenas.txt. */
    static final String[] NAMES = {
            "Aurora", "Brasa", "Abismo", "Orquídea", "Tus apps", "Bosque", "Lava", "Glaciar", "Neón", "Ocaso",
            "Lavanda", "Jade", "Rubí", "Medianoche", "Coral", "Ámbar", "Tormenta", "Selva", "Boreal", "Sakura"};
    static final int[][] SCENES = {
            {0x14C8A4, 0x2F5BEA, 0x8B3FE0, 0x0E8F9C},
            {0xFF6A2B, 0xD11F4F, 0xFFAE42, 0x8A1E3C},
            {0x1E6FFF, 0x00B4CC, 0x4B32D6, 0x0A3F9E},
            {0xE0409A, 0x7B3FE4, 0xFF7A8A, 0x4A2BB0},
            {0xFF1E2D, 0x8F45F7, 0xF07A1A, 0xE0402A},   // YouTube, Twitch, Downloader, RTVE
            {0x1FBF6A, 0x0E7C66, 0x9ADB3A, 0x0B5E4A},
            {0xFF3B1F, 0xFF8A00, 0xB3122E, 0xFFC23D},
            {0x4FB8FF, 0x2E5BFF, 0x1FD6C8, 0x1A3FB8},
            {0xFF2E97, 0x00E5FF, 0x7A2CFF, 0xFF5ACD},
            {0xFF7A45, 0xC2357A, 0x5B2A9E, 0xFFB067},
            {0xA57CFF, 0x6B5BEA, 0xE08BFF, 0x3E3AA8},
            {0x00C29A, 0x2BD9C4, 0x0B7A8F, 0x6EE07A},
            {0xE0103A, 0x9E0F4A, 0xFF4D5E, 0x5E0B2A},
            {0x2342FF, 0x5C2BD9, 0x0D1F8C, 0x3D7BFF},
            {0xFF5A4A, 0xFF8A5C, 0xE0306E, 0xA0205A},
            {0xFFB000, 0xE07A00, 0xFFD25A, 0x9E4A00},
            {0x4A6CFF, 0x8A5CFF, 0x2BB5E0, 0x1A2E7A},
            {0x18A84A, 0xA8D81E, 0x0D6E5A, 0x7ED957},
            {0x2EF5A0, 0x1F8BFF, 0xC04BFF, 0x15B8A6},
            {0xFF5C9D, 0xD63C9A, 0xFF8AB0, 0x7A3FD9},
    };

    /**
     * Trayectorias de las manchas (fracciones de pantalla, periodos en s): amplitud x, amplitud y,
     * periodo x, periodo y, fase, centro x, centro y, σ (fracción del ancho), opacidad.
     */
    private static final float[][] PATHS = {
            {0.16f, 0.14f, 97, 71, 0.0f, 0.24f, 0.30f, 0.135f, 0.70f},
            {0.15f, 0.16f, 83, 109, 1.7f, 0.78f, 0.70f, 0.150f, 0.62f},
            {0.18f, 0.12f, 113, 61, 3.1f, 0.66f, 0.22f, 0.105f, 0.52f},
            {0.14f, 0.14f, 67, 89, 4.4f, 0.36f, 0.82f, 0.115f, 0.42f},
    };
    /** Cada escena dura esto (ms) y el cambio de colores a la siguiente, esto otro. */
    static final long SCENE_MS = 120_000, CHANGE_MS = 15_000;
    private static final float CUT = 2.6f;   // la gaussiana llega a cero en 2,6 σ
    /** Fotos: cada una dura esto (ms), con entrada y salida desde negro. */
    static final long PHOTO_MS = 60_000, FADE_IN = 3_000, FADE_OUT = 2_500;

    static final class Sky extends View {
        private final Paint[] blob = new Paint[4];
        private final RadialGradient[] shader = new RadialGradient[4];
        private final int[] filterColor = new int[4];
        private final Matrix m = new Matrix();
        private final Paint time = new Paint(Paint.ANTI_ALIAS_FLAG), date = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.getDefault());
        private final SimpleDateFormat dmy = new SimpleDateFormat("EEEE · d MMMM", Locale.getDefault());
        private String timeText = "", dateText = "";
        private long minute = -1;
        private final long t0;
        private final int first;   // escena con la que empieza (al azar: cada vez una distinta)

        // fotos a pantalla completa: la que se ve (una sola en memoria), desde cuándo y cuál sigue
        private final File[] all;
        private File[] photos;
        private int momento = -1;
        private final Paint photoPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint filo = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix pm = new Matrix();
        private Bitmap photo;
        private long shown;
        private int next, side, count;
        private boolean loading, running;
        private final int entrada;   // color de la luz de Inicio de la que nace el primer cuadro

        /** 60 fps sincronizados con el vsync; como mucho una callback pendiente (ver start). */
        private boolean tickQueued;

        private final Runnable tick = new Runnable() {
            @Override public void run() {
                tickQueued = false;
                if (!running) return;
                invalidate();
                tickQueued = true;
                postOnAnimation(this);
            }
        };

        Sky(Context ctx) {
            super(ctx);
            for (int k = 0; k < 4; k++) {
                float[] pos = new float[9];
                int[] col = new int[9];
                float floor = (float) Math.exp(-CUT * CUT / 2);
                for (int i = 0; i < 9; i++) {
                    pos[i] = i / 8f;
                    double z = pos[i] * CUT;
                    float g = Math.max(0, ((float) Math.exp(-z * z / 2) - floor) / (1 - floor));
                    col[i] = (Math.round(255 * g) << 24) | 0xFFFFFF;
                }
                shader[k] = new RadialGradient(0, 0, 1, col, pos, Shader.TileMode.CLAMP);
                blob[k] = new Paint();
                blob[k].setShader(shader[k]);
                if (android.os.Build.VERSION.SDK_INT >= 29) blob[k].setBlendMode(BlendMode.SCREEN);   // la luz se suma, nunca tapa
                else blob[k].setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SCREEN));
            }
            time.setTypeface(Typeface.create("sans-serif-thin", Typeface.NORMAL));
            time.setColor(Theme.white(0.9f));
            time.setLetterSpacing(-0.02f);
            date.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            date.setColor(Theme.white(0.5f));
            date.setLetterSpacing(0.32f);
            t0 = SystemClock.uptimeMillis();
            first = new Random().nextInt(SCENES.length);
            File[] f = new File(Environment.getExternalStorageDirectory(), "Inicio/fondos")
                    .listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".jpg"));
            all = f == null ? new File[0] : f;
            Arrays.sort(all);
            photos = all;
            entrada = Identidad.ultimaLuz;
        }

        void start() { running = true; if (!tickQueued) { tickQueued = true; postOnAnimation(tick); } }

        void stop() {
            running = false;
            if (photo != null) { photo.recycle(); photo = null; }
        }

        /**
         * Colección del momento del día (prefijo del archivo: tarde-, noche-, madrugada-): de día ventanas
         * y luz natural, al anochecer farolas y lámparas, de madrugada velas y luces mínimas. Si una
         * colección tiene pocas fotos, se usan todas.
         */
        private void pickCollection() {
            int m = Identidad.momento(Identidad.hora());
            if (m == momento) return;
            momento = m;
            String pre = m == 0 ? "tarde-" : m == 1 ? "noche-" : "madrugada-";
            java.util.List<File> l = new java.util.ArrayList<>();
            for (File f : all) if (f.getName().startsWith(pre)) l.add(f);
            photos = l.size() >= 5 ? l.toArray(new File[0]) : all;
            next = new Random().nextInt(photos.length);
        }

        /** Decodifica la siguiente foto fuera del hilo principal (con la pantalla cerrada en el filo). */
        private void loadNext() {
            loading = true;
            pickCollection();
            File f = photos[next % photos.length];
            next = (next + 1) % photos.length;
            new Thread(() -> {
                // ARGB_8888: en RGB_565 los oscuros harían bandas
                Bitmap b = BitmapFactory.decodeFile(f.getPath());
                if (b != null) b.prepareToDraw();   // textura subida antes del primer fotograma
                post(() -> {
                    loading = false;
                    if (!running) { if (b != null) b.recycle(); return; }
                    photo = b;
                    side ^= 1;
                    count++;
                    shown = SystemClock.uptimeMillis();
                });
            }, "Calma-foto").start();
        }

        /**
         * Foto a pantalla completa, con su brillo original y un acercamiento lentísimo. Nace de un filo de
         * luz que cruza la pantalla y se abre desde él hasta llenarla; al final se cierra hacia el filo.
         * El primer filo toma el color de la última luz de Inicio: la sala no se apaga, se transforma.
         */
        private void drawPhoto(Canvas c, int w, int h, float hour) {
            if (photo == null) { if (!loading) loadNext(); return; }
            long e = SystemClock.uptimeMillis() - shown;
            if (e >= PHOTO_MS) {
                photo.recycle();
                photo = null;
                loadNext();
                return;
            }
            float in = Math.min(e, PHOTO_MS - e);
            float line = smooth(clamp01(in / 900f)), open = smooth(clamp01((in - 700) / 2200f));
            float cy = h / 2f;
            if (open > 0.001f) {
                float p = e / (float) PHOTO_MS;
                float sc = Math.max(w / (float) photo.getWidth(), h / (float) photo.getHeight()) * (1.0f + 0.04f * p);
                float dx = (count % 2 == 0 ? 1 : -1) * 0.012f * w * p;
                pm.setScale(sc, sc);
                pm.postTranslate((w - photo.getWidth() * sc) / 2 + dx, (h - photo.getHeight() * sc) / 2);
                c.save();
                c.clipRect(0, cy - h / 2f * open, w, cy + h / 2f * open);
                photoPaint.setAlpha((int) (255 * Math.min(1, open * 1.3f)));
                c.drawBitmap(photo, pm, photoPaint);
                c.restore();
            }
            if (line > 0.001f && open < 0.999f) {
                // el primer filo viene con el color de la app que estaba encendida en Inicio
                int col = count == 1 && entrada != 0 && e < PHOTO_MS / 2
                        ? Theme.lerp(entrada, Identidad.blanco(hour), open) : Identidad.blanco(hour);
                float half = w / 2f * line, k = 1 - open;
                filo.setColor(Theme.withAlpha(col, 0.18f * k));
                c.drawRect(w / 2f - half, cy - h * 0.004f, w / 2f + half, cy + h * 0.004f, filo);
                filo.setColor(Theme.withAlpha(Theme.lerp(col, 0xFFFFFFFF, 0.3f), 0.95f * k));
                c.drawRect(w / 2f - half, cy - h * 0.0007f, w / 2f + half, cy + h * 0.0007f, filo);
            }
        }

        @Override
        public boolean hasOverlappingRendering() { return false; }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w == 0) return;
            c.drawColor(0xFF05060A);
            long el = SystemClock.uptimeMillis() - t0;
            if (all.length > 0) {
                float hour = Identidad.hora();
                drawPhoto(c, w, h, hour);
                drawFrameClock(c, w, h, hour);
                return;
            }
            // escena actual y mezcla hacia la siguiente en los últimos CHANGE_MS
            int n = (int) (el / SCENE_MS);
            long in = el % SCENE_MS;
            float mix = in < SCENE_MS - CHANGE_MS ? 0 : smooth((in - (SCENE_MS - CHANGE_MS)) / (float) CHANGE_MS);
            int[] from = SCENES[(first + n) % SCENES.length], to = SCENES[(first + n + 1) % SCENES.length];
            double t = el / 1000.0 + first * 37;   // cada vez empieza en otro punto de las órbitas
            for (int k = 0; k < 4; k++) {
                float[] p = PATHS[k];
                int color = Theme.lerp(0xFF000000 | from[k], 0xFF000000 | to[k], mix);
                float a = p[8] * (lumaGain(from[k]) * (1 - mix) + lumaGain(to[k]) * mix);
                float bx = (p[5] + p[0] * (float) Math.sin(2 * Math.PI * t / p[2] + p[4])) * w;
                float by = (p[6] + p[1] * (float) Math.sin(2 * Math.PI * t / p[3] + p[4] * 1.3)) * h;
                float breathe = 1 + 0.06f * (float) Math.sin(2 * Math.PI * t / 23 + p[4]);
                float rx = p[7] * w * breathe * CUT, ry = rx * 0.87f;
                m.setScale(rx, ry);
                m.postTranslate(bx, by);
                shader[k].setLocalMatrix(m);
                if (color != filterColor[k]) {
                    blob[k].setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
                    filterColor[k] = color;
                }
                blob[k].setAlpha((int) (255 * Math.min(1, a)));
                c.drawRect(Math.max(0, bx - rx), Math.max(0, by - ry), Math.min(w, bx + rx), Math.min(h, by + ry), blob[k]);
            }
            drawClock(c, w, h, el / 1000.0);
        }

        /** Reloj y fecha abajo a la izquierda, derivando despacio (una vuelta cada ~11 min). */
        private void drawClock(Canvas c, int w, int h, double s) {
            updateText();
            if (time.getTextSize() != h * 0.185f) {
                time.setTextSize(h * 0.185f);
                date.setTextSize(h * 0.024f);
                // sombra suave: el reloj se lee también sobre fotos claras sin oscurecer la imagen
                time.setShadowLayer(h * 0.03f, 0, 0, 0x73000000);
                date.setShadowLayer(h * 0.012f, 0, 0, 0x99000000);
            }
            float x = w * (0.078f + 0.031f * (float) Math.sin(2 * Math.PI * s / 660));
            float y = h * (0.77f + 0.037f * (float) Math.sin(2 * Math.PI * s / 470));
            c.drawText(timeText, x, y, time);
            c.drawText(dateText, x + h * 0.012f, y + h * 0.075f, date);
        }

        /**
         * Reloj del cuadro: en el lado libre, alineado con el pie del cuadro, en el blanco neutro de la sala (más tenue de madrugada).
         * Entre la hora y la fecha, el filo avanza y marca el tiempo hasta el siguiente cuadro. Cambia de
         * lado con cada foto: nada se queda quieto en el panel.
         */
        private void drawFrameClock(Canvas c, int w, int h, float hour) {
            updateText();
            float dim = Identidad.brillo(hour);
            if (time.getTextSize() != h * 0.15f) {
                time.setTextSize(h * 0.15f);
                date.setTextSize(h * 0.022f);
                time.setFontFeatureSettings("tnum");   // cifras de ancho fijo: la hora no baila
                // sombra suave: se lee sobre una ventana clara sin oscurecer la foto
                time.setShadowLayer(h * 0.03f, 0, 0, 0x80000000);
                date.setShadowLayer(h * 0.012f, 0, 0, 0xA0000000);
            }
            time.setColor(Identidad.blanco(hour, 0.94f * dim));
            date.setColor(Identidad.blanco(hour, 0.62f * dim));
            boolean left = side == 0;
            Paint.Align al = left ? Paint.Align.LEFT : Paint.Align.RIGHT;
            time.setTextAlign(al);
            date.setTextAlign(al);
            float x = left ? w * 0.06f : w * 0.94f, y = h * 0.80f;
            c.drawText(timeText, x, y, time);
            float tw = time.measureText(timeText);
            float p = photo == null ? 0 : clamp01((SystemClock.uptimeMillis() - shown) / (float) PHOTO_MS);
            float fy = y + h * 0.032f, th = h * 0.0009f;
            filo.setColor(Identidad.blanco(hour, 0.22f * dim));
            c.drawRect(left ? x : x - tw, fy - th, left ? x + tw : x, fy + th, filo);
            filo.setColor(Identidad.blanco(hour, 0.8f * dim));
            c.drawRect(left ? x : x - tw * p, fy - th, left ? x + tw * p : x, fy + th, filo);
            c.drawText(dateText, x, y + h * 0.078f, date);
        }

        private void updateText() {
            long now = System.currentTimeMillis(), min = now / 60_000;
            if (min != minute) {
                minute = min;
                Date d = new Date(now);
                timeText = hm.format(d);
                dateText = dmy.format(d).toUpperCase(Locale.getDefault());
            }
        }

        private static float clamp01(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

        /** Brillo percibido parecido en todas las escenas: un ámbar no deslumbra más que un azul. */
        private static float lumaGain(int rgb) {
            float l = (0.2126f * ((rgb >> 16) & 0xFF) + 0.7152f * ((rgb >> 8) & 0xFF) + 0.0722f * (rgb & 0xFF)) / 255f;
            return Math.max(0.55f, Math.min(1.3f, 0.5f / Math.max(0.05f, l)));
        }

        private static float smooth(float x) { return x * x * (3 - 2 * x); }
    }
}
