package dev.larry.inicio;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/**
 * Clima de la barra de Órbita, de Open-Meteo (gratuito, sin cuenta ni clave). Es lo único de Inicio que
 * usa Internet: una consulta como mucho cada 30 minutos (al volver a Inicio), con el resultado guardado.
 * La ciudad se busca una vez por nombre (geocodificación de Open-Meteo) y sus coordenadas se guardan.
 */
final class Clima {

    static final long CADA_MS = 30 * 60 * 1000;

    /** Una lectura del tiempo. */
    static final class Dato {
        final String ciudad;
        final float temp, max, min;
        final int code;          // código WMO del estado del cielo
        final boolean dia;
        final long cuando;

        Dato(String ciudad, float temp, float max, float min, int code, boolean dia, long cuando) {
            this.ciudad = ciudad; this.temp = temp; this.max = max; this.min = min;
            this.code = code; this.dia = dia; this.cuando = cuando;
        }
    }

    interface Listo { void listo(Dato d); }

    private static boolean pidiendo;
    private static long fallo;   // último intento fallido: sin red, no se reintenta en cada vuelta a Inicio
    private static final long ESPERA_MS = 5 * 60_000L, VIEJO_MS = 6 * 3_600_000L;

    private static SharedPreferences prefs(Context ctx) { return ctx.getSharedPreferences("clima", Context.MODE_PRIVATE); }

    /** Lo último guardado para esa ciudad (o null). */
    static Dato guardado(Context ctx, String ciudad) {
        SharedPreferences p = prefs(ctx);
        if (!ciudad.equalsIgnoreCase(p.getString("ciudad", "")) || !p.contains("cuando")) return null;
        // un tiempo de hace más de 6 horas engaña más que no poner nada
        if (System.currentTimeMillis() - p.getLong("cuando", 0) > VIEJO_MS) return null;
        return new Dato(p.getString("nombre", ciudad), p.getFloat("temp", 0), p.getFloat("max", 0), p.getFloat("min", 0),
                p.getInt("code", 0), p.getBoolean("dia", true), p.getLong("cuando", 0));
    }

    /** Pide el tiempo si lo guardado tiene más de 30 minutos; avisa en el hilo principal solo si hay dato nuevo. */
    static void actualizar(Context ctx, String ciudad, Listo l) {
        Dato g = guardado(ctx, ciudad);
        long ahora = System.currentTimeMillis();
        if (pidiendo || ciudad.isEmpty() || (g != null && ahora - g.cuando < CADA_MS) || ahora - fallo < ESPERA_MS) return;
        pidiendo = true;
        Context app = ctx.getApplicationContext();
        new Thread(() -> {
            Dato d = null;
            try {
                d = pedir(app, ciudad);
            } catch (Exception ignored) {
                // sin red o sin respuesta: se queda lo guardado y se reintenta en la próxima vuelta
            }
            final Dato fin = d;
            new Handler(Looper.getMainLooper()).post(() -> {
                pidiendo = false;
                if (fin != null) l.listo(fin); else fallo = System.currentTimeMillis();
            });
        }, "clima").start();
    }

    private static Dato pedir(Context ctx, String ciudad) throws Exception {
        SharedPreferences p = prefs(ctx);
        double lat, lon;
        String nombre;
        if (ciudad.equalsIgnoreCase(p.getString("geo", ""))) {
            lat = Double.longBitsToDouble(p.getLong("lat", 0));
            lon = Double.longBitsToDouble(p.getLong("lon", 0));
            nombre = p.getString("nombre", ciudad);
        } else {
            JSONObject g = get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=es&countryCode=ES&name=" + URLEncoder.encode(ciudad, "UTF-8"));
            JSONObject r = g.getJSONArray("results").getJSONObject(0);
            lat = r.getDouble("latitude");
            lon = r.getDouble("longitude");
            nombre = r.optString("name", ciudad);
            p.edit().putString("geo", ciudad).putLong("lat", Double.doubleToLongBits(lat)).putLong("lon", Double.doubleToLongBits(lon))
                    .putString("nombre", nombre).apply();
        }
        JSONObject f = get("https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lon
                + "&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1");
        JSONObject cur = f.getJSONObject("current"), day = f.getJSONObject("daily");
        Dato d = new Dato(nombre, (float) cur.getDouble("temperature_2m"),
                (float) day.getJSONArray("temperature_2m_max").getDouble(0), (float) day.getJSONArray("temperature_2m_min").getDouble(0),
                cur.getInt("weather_code"), cur.optInt("is_day", 1) == 1, System.currentTimeMillis());
        p.edit().putString("ciudad", ciudad).putString("nombre", nombre).putFloat("temp", d.temp).putFloat("max", d.max)
                .putFloat("min", d.min).putInt("code", d.code).putBoolean("dia", d.dia).putLong("cuando", d.cuando).apply();
        return d;
    }

    private static JSONObject get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        try (InputStream in = c.getInputStream()) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            return new JSONObject(out.toString("UTF-8"));
        } finally {
            c.disconnect();
        }
    }

    // ------------------------------------------------------------------ estado del cielo

    static final int SOL = 0, LUNA = 1, CLARO = 2, NUBE = 3, NIEBLA = 4, LLUVIA = 5, NIEVE = 6, TORMENTA = 7;

    static int icono(int code, boolean dia) {
        if (code <= 1) return dia ? SOL : LUNA;
        if (code == 2) return CLARO;
        if (code == 3) return NUBE;
        if (code == 45 || code == 48) return NIEBLA;
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return NIEVE;
        if (code >= 95) return TORMENTA;
        return LLUVIA;
    }

    static String texto(int code) {
        if (code == 0) return "Despejado";
        if (code == 1) return "Casi despejado";
        if (code == 2) return "Algo nuboso";
        if (code == 3) return "Nublado";
        if (code == 45 || code == 48) return "Niebla";
        if (code >= 51 && code <= 57) return "Llovizna";
        if (code >= 61 && code <= 67) return "Lluvia";
        if (code >= 71 && code <= 77) return "Nieve";
        if (code >= 80 && code <= 82) return "Chubascos";
        if (code == 85 || code == 86) return "Chubascos de nieve";
        if (code >= 95) return "Tormenta";
        return "—";
    }
}
