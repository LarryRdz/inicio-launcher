package dev.larry.inicio;

/** Paletas. El cristal es siempre blanco translúcido; lo que cambia es la luz del fondo y el acento. */
final class Theme {
    final String id, name;
    final int base0, base1;      // degradado vertical del fondo
    final int[] blobColor;       // manchas de luz ("aurora")
    final float[][] blob;        // {cx, cy, radio (fracción del ancho), opacidad}
    final int accent;            // halo por defecto y detalles

    private Theme(String id, String name, int base0, int base1, int accent, int[] blobColor, float[][] blob) {
        this.id = id;
        this.name = name;
        this.base0 = base0;
        this.base1 = base1;
        this.accent = accent;
        this.blobColor = blobColor;
        this.blob = blob;
    }

    static final Theme[] ALL = {
            new Theme("aurora", "Aurora", 0xFF05070A, 0xFF0A0E14, 0xFF7FE3DC,
                    new int[]{0xFF2FB8B0, 0xFF5B4FE0, 0xFF9B5DE5},
                    new float[][]{{0.08f, 0.02f, 0.62f, 0.30f}, {0.95f, 1.02f, 0.70f, 0.34f}, {0.70f, 0.30f, 0.38f, 0.13f}}),
            new Theme("grafito", "Grafito", 0xFF0A0B0D, 0xFF121417, 0xFFE4E8EC,
                    new int[]{0xFF8E98A4, 0xFF56606B, 0xFFB8C0C8},
                    new float[][]{{0.10f, 0.00f, 0.65f, 0.16f}, {0.92f, 1.00f, 0.70f, 0.20f}, {0.62f, 0.38f, 0.32f, 0.06f}}),
            new Theme("nord", "Nord", 0xFF0B0E13, 0xFF121720, 0xFF88C0D0,
                    new int[]{0xFF88C0D0, 0xFF5E81AC, 0xFFB48EAD},
                    new float[][]{{0.06f, 0.04f, 0.62f, 0.22f}, {0.94f, 1.00f, 0.72f, 0.30f}, {0.72f, 0.32f, 0.34f, 0.10f}}),
            new Theme("ambar", "Ámbar", 0xFF0A0806, 0xFF13100C, 0xFFF5C26B,
                    new int[]{0xFFE08A1E, 0xFF9A3412, 0xFFF6D58E},
                    new float[][]{{0.08f, 0.02f, 0.60f, 0.20f}, {0.95f, 1.02f, 0.70f, 0.24f}, {0.66f, 0.34f, 0.30f, 0.07f}}),
            new Theme("oled", "Negro puro", 0xFF000000, 0xFF000000, 0xFFFFFFFF, new int[0], new float[0][]),
            // para el estilo Ambilight: casi negro, la luz la ponen las apps
            new Theme("noche", "Noche", 0xFF06070A, 0xFF040508, 0xFFFFFFFF, new int[0], new float[0][]),
    };

    static Theme get(String id) {
        for (Theme t : ALL) if (t.id.equals(id)) return t;
        return ALL[0];
    }

    /** Blanco con opacidad (0..1). */
    static int white(float a) {
        return (Math.round(Math.max(0, Math.min(1, a)) * 255) << 24) | 0xFFFFFF;
    }

    static int withAlpha(int color, float a) {
        return (Math.round(Math.max(0, Math.min(1, a)) * 255) << 24) | (color & 0xFFFFFF);
    }

    static int lerp(int c0, int c1, float t) {
        int a = (int) (((c0 >>> 24) & 0xFF) + (((c1 >>> 24) & 0xFF) - ((c0 >>> 24) & 0xFF)) * t);
        int r = (int) (((c0 >> 16) & 0xFF) + (((c1 >> 16) & 0xFF) - ((c0 >> 16) & 0xFF)) * t);
        int g = (int) (((c0 >> 8) & 0xFF) + (((c1 >> 8) & 0xFF) - ((c0 >> 8) & 0xFF)) * t);
        int b = (int) ((c0 & 0xFF) + ((c1 & 0xFF) - (c0 & 0xFF)) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
