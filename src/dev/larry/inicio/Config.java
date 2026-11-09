package dev.larry.inicio;

import android.content.Context;
import android.os.Environment;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Configuración en JSON, en /sdcard/Inicio/config.json,
 * para que se pueda editar tanto desde la tele como por ADB desde el PC.
 */
final class Config {
    static final String[] SIZES = {"s", "m", "l"};
    static final String[] SIZE_NAMES = {"Compactas", "Medianas", "Grandes"};
    static final String[] REFLECTIONS = {"subtle", "normal", "intense"};
    static final String[] REFLECTION_NAMES = {"Sutiles", "Normales", "Intensos"};
    static final float[] REFLECTION_LEVEL = {0.55f, 1f, 1.35f};
    static final String[] CAPTIONS = {"focus", "always", "never"};
    static final String[] CAPTION_NAMES = {"Al enfocar", "Siempre", "Nunca"};

    static final class Row {
        String name;
        boolean big;
        final List<String> apps = new ArrayList<>();
        Row(String name) { this.name = name; }
    }

    String theme = "aurora";
    String wallpaper = "aurora";          // "aurora" (generado) o "image"
    String wallpaperFile = "wallpaper.jpg";
    String cardSize = "m";
    String captions = "focus";
    String reflections = "subtle";
    String layout = "grid";               // "grid" (cuadrícula sin categorías), "rows" (filas), "ambilight" u "orbita"
    boolean showClock = true;
    String estilo = "";                   // "unaluz": identidad «Una luz» (solo Fire TV; vacío = como siempre)
    String ciudad = "";                   // clima de la barra de Órbita (vacío = sin clima; se pone en config.json)
    boolean animations = true;
    boolean gpu = true;
    boolean ambient = false;
    final List<Row> rows = new ArrayList<>();
    final Set<String> hidden = new LinkedHashSet<>();
    final Map<String, String> names = new HashMap<>();

    final File file;

    private Config(File file) { this.file = file; }

    File dir() { return file.getParentFile(); }

    static Config load(Context ctx) {
        File dir = new File(Environment.getExternalStorageDirectory(), "Inicio");
        if (!(dir.isDirectory() || dir.mkdirs()) || !dir.canWrite()) {
            // sin permiso de almacenamiento todavía: carpeta privada de la app
            dir = ctx.getExternalFilesDir(null);
            if (dir == null) dir = ctx.getFilesDir();
        }
        Config c = new Config(new File(dir, "config.json"));
        if (!c.file.exists()) {
            c.defaults();
            c.save();
            return c;
        }
        try {
            c.parse(new JSONObject(read(c.file)));
        } catch (Exception e) {
            // JSON roto: se guarda aparte para no perderlo y se arranca con valores por defecto
            c.file.renameTo(new File(dir, "config.roto.json"));
            c.rows.clear();
            c.defaults();
            c.save();
        }
        return c;
    }

    static String read(File f) {
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } catch (Exception e) {
            return null;
        }
    }

    private void defaults() {
        Row fav = new Row("Favoritas");
        fav.big = true;
        fav.apps.add("org.smarttube.beta");
        fav.apps.add("ar.tvplayer.tv");
        rows.add(fav);
        rows.add(new Row("Apps"));
    }

    private void parse(JSONObject o) throws JSONException {
        int version = o.optInt("version", 1);
        theme = o.optString("theme", theme);
        cardSize = o.optString("cardSize", cardSize);
        reflections = o.optString("reflections", reflections);
        layout = o.optString("layout", layout);
        showClock = o.optBoolean("showClock", showClock);
        estilo = o.optString("estilo", estilo);
        ciudad = o.optString("ciudad", ciudad);
        animations = o.optBoolean("animations", animations);
        ambient = o.optBoolean("ambient", ambient);
        gpu = version < 2 || o.optBoolean("gpu", gpu);   // en 1.0 la CPU era el valor por defecto
        wallpaperFile = o.optString("wallpaperFile", wallpaperFile);
        String wp = o.optString("wallpaper", wallpaper);
        wallpaper = "image".equals(wp) ? "image" : "aurora";
        if (version < 2) {
            // formato 1.0: se respetan las elecciones hechas con el launcher anterior
            switch (theme) {
                case "oled": break;
                case "nord": break;
                case "grafito": theme = "ambar"; break;     // el antiguo "grafito" era cálido
                case "nord-gris": theme = "grafito"; break;
                default: theme = "aurora";
            }
            readMap(o.optJSONObject("labels"), names);
            captions = o.optBoolean("showLabels", true) ? "focus" : "never";
        } else {
            captions = o.optString("captions", captions);
            readMap(o.optJSONObject("names"), names);
        }
        JSONArray h = o.optJSONArray("hidden");
        if (h != null) for (int i = 0; i < h.length(); i++) hidden.add(h.optString(i));
        JSONArray rs = o.optJSONArray("rows");
        if (rs != null) {
            for (int i = 0; i < rs.length(); i++) {
                JSONObject r = rs.getJSONObject(i);
                Row row = new Row(r.optString("name", "Fila " + (i + 1)));
                row.big = r.optBoolean("big", false);
                JSONArray apps = r.optJSONArray("apps");
                if (apps != null) for (int j = 0; j < apps.length(); j++) row.apps.add(apps.getString(j));
                rows.add(row);
            }
        }
        if (rows.isEmpty()) rows.add(new Row("Apps"));
    }

    void save() {
        try {
            JSONObject o = new JSONObject();
            o.put("version", 2);
            o.put("theme", theme);
            o.put("wallpaper", wallpaper);
            o.put("wallpaperFile", wallpaperFile);
            o.put("cardSize", cardSize);
            o.put("reflections", reflections);
            o.put("layout", layout);
            if (!estilo.isEmpty()) o.put("estilo", estilo);
            o.put("ciudad", ciudad);
            o.put("captions", captions);
            o.put("showClock", showClock);
            o.put("animations", animations);
            o.put("gpu", gpu);
            o.put("ambient", ambient);
            JSONArray rs = new JSONArray();
            for (Row r : rows) {
                JSONObject ro = new JSONObject();
                ro.put("name", r.name);
                if (r.big) ro.put("big", true);
                ro.put("apps", new JSONArray(r.apps));
                rs.put(ro);
            }
            o.put("rows", rs);
            o.put("hidden", new JSONArray(hidden));
            o.put("names", new JSONObject(names));
            File tmp = new File(file.getPath() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(o.toString(2).getBytes(StandardCharsets.UTF_8));
            }
            tmp.renameTo(file);
        } catch (Exception ignored) {
        }
    }

    /** Coloca cada app instalada y visible en alguna fila y quita de las filas las desinstaladas. */
    boolean reconcile(Set<String> installed) {
        boolean changed = false;
        Set<String> placed = new LinkedHashSet<>();
        for (Row r : rows) {
            Iterator<String> it = r.apps.iterator();
            while (it.hasNext()) {
                String p = it.next();
                if (!installed.contains(p) || hidden.contains(p) || !placed.add(p)) {
                    it.remove();
                    changed = true;
                }
            }
        }
        Row apps = null;
        for (Row r : rows) if ("Apps".equals(r.name)) apps = r;
        for (String p : installed) {
            if (placed.contains(p) || hidden.contains(p)) continue;
            if (apps == null) {
                apps = new Row("Apps");
                rows.add(apps);
            }
            apps.apps.add(p);
            changed = true;
        }
        return changed;
    }

    float reflectionLevel() {
        for (int i = 0; i < REFLECTIONS.length; i++) if (REFLECTIONS[i].equals(reflections)) return REFLECTION_LEVEL[i];
        return REFLECTION_LEVEL[0];
    }

    boolean grid() { return !"rows".equals(layout); }

    /** Estilo Ambilight: una fila centrada y la luz de la app con foco (ver {@link Light}). Órbita lo hereda. */
    boolean ambilight() { return "ambilight".equals(layout) || orbita(); }

    /** Órbita: carrusel con la app con foco en el centro (ver {@link Orbita}). */
    boolean orbita() { return "orbita".equals(layout); }

    /** Todas las apps visibles en orden (la cuadrícula es una sola lista). */
    List<String> allApps() {
        List<String> all = new ArrayList<>();
        for (Row r : rows) all.addAll(r.apps);
        return all;
    }

    /** En cuadrícula todo vive en una única fila «Apps» (conserva el orden). */
    boolean mergeForGrid() {
        if (rows.size() == 1 && "Apps".equals(rows.get(0).name)) return false;
        Row apps = new Row("Apps");
        apps.apps.addAll(allApps());
        rows.clear();
        rows.add(apps);
        return true;
    }

    Row rowOf(String pkg) {
        for (Row r : rows) if (r.apps.contains(pkg)) return r;
        return null;
    }

    int captionMode() {
        switch (captions) {
            case "always": return Card.CAPTION_ALWAYS;
            case "never": return Card.CAPTION_NEVER;
            default: return Card.CAPTION_FOCUS;
        }
    }

    private static void readMap(JSONObject o, Map<String, String> into) {
        if (o == null) return;
        Iterator<String> it = o.keys();
        while (it.hasNext()) {
            String k = it.next();
            into.put(k, o.optString(k));
        }
    }
}
