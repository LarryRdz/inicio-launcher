package dev.larry.inicio;

import java.util.Calendar;

/**
 * Identidad «Una luz» (docs/2026-11-07-plan-identidad-una-luz.md): la tele es la única luz de una sala a
 * oscuras. Tokens comunes de Inicio y Calma: un blanco neutro (sin dominante cálida) que de madrugada solo
 * baja de brillo, el «filo» (línea de luz de 1 dp que sustituye a cajas y bordes) y una respiración común
 * muy lenta. El color lo pone la app con foco; el sistema no tiñe nada de amarillo a ninguna hora.
 *
 * Solo se aplica con "estilo": "unaluz" (Fire TV); sin él Inicio queda como siempre (TCL).
 */
final class Identidad {
    private Identidad() { }

    /** true con "estilo": "unaluz" (lo fija Inicio al construir; Calma solo existe en el Fire TV). */
    static boolean activa;

    /** Momento del día: 0 día (8–18 h), 1 anochecer (18–23 h), 2 madrugada (23–8 h). */
    static int momento(float h) { return h >= 8 && h < 18 ? 0 : h >= 18 && h < 23 ? 1 : 2; }

    /** Respiración común (ms por ciclo): la luz de Inicio, el halo de Calma y el filo laten a la vez. */
    static final long RESPIRA_MS = 8000;

    /** Hora local con fracción (0..24). Para pruebas: propiedad debug.inicio.hora (p. ej. 3.5). */
    static float hora() {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - horaAt < 10_000 && horaAt != 0) return horaCache;
        horaAt = now;
        return horaCache = leerHora();
    }

    private static long horaAt;
    private static float horaCache;

    /** Color de la última luz que hubo en Inicio (la app con foco): Calma nace de ella. 0 = ninguna. */
    static int ultimaLuz;

    private static float leerHora() {
        try {
            String p = (String) Class.forName("android.os.SystemProperties")
                    .getMethod("get", String.class).invoke(null, "debug.inicio.hora");
            if (p != null && !p.isEmpty()) return Float.parseFloat(p);
        } catch (Exception ignored) {
        }
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f;
    }

    // blanco de la sala: el mismo neutro (un pelo frío) a cualquier hora; antes se calentaba al anochecer y
    // era ámbar de madrugada, y toda la interfaz se veía amarilla. Lo único que cambia con la hora es el brillo.
    private static final int BLANCO = 0xFFF1F3F6;
    private static final float[] H = {0, 6, 8, 18, 21, 23, 24};
    private static final float[] B = {0.72f, 0.72f, 1f, 1f, 0.92f, 0.72f, 0.72f};

    /** Blanco de la sala (opaco): neutro, igual a cualquier hora. */
    static int blanco(float h) { return BLANCO; }

    /** Brillo general de la sala a esta hora (1 de día, 0,72 de madrugada). */
    static float brillo(float h) {
        int i = tramo(h);
        return B[i] + (B[i + 1] - B[i]) * (h - H[i]) / (H[i + 1] - H[i]);
    }

    /** Blanco de la sala con opacidad. */
    static int blanco(float h, float a) { return Theme.withAlpha(blanco(h), a); }

    /** Respiración común: 0..1, seno lento compartido por todo. */
    static float respira(long uptime) {
        return 0.5f + 0.5f * (float) Math.sin(2 * Math.PI * (uptime % RESPIRA_MS) / RESPIRA_MS);
    }

    private static int tramo(float h) {
        h = Math.max(0, Math.min(23.999f, h));
        int i = 0;
        while (i < H.length - 2 && h >= H[i + 1]) i++;
        return i;
    }
}
