package dev.larry.inicio;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;

/**
 * El botón APPS del mando de Fire TV lanza {@code amzn://apps/android} (la tienda de Amazon). Si la tienda
 * está desactivada, nadie atiende el enlace y el botón no hace nada. Esta actividad lo atiende, abre LTube
 * y se cierra: sin interfaz, sin pantalla intermedia y sin tocar nada de Amazon.
 *
 * Antes de abrir LTube, avisa al Portero: Amazon muestra primero su pantalla de inicio al pulsar APPS, y sin
 * este aviso el Portero traería Inicio por encima de LTube y a veces LTube quedaba cerrada.
 */
public final class Atajo extends Activity {
    static final String LTUBE = "app.ltube";
    /** Actividad de entrada de LTube (la misma que su lanzador de Leanback). */
    static final String LTUBE_ENTRADA = "com.liskovsoft.smartyoutubetv2.tv.ui.main.SplashActivity";
    /** Tiempo que el Portero se queda quieto tras abrir LTube (Amazon reintenta el lanzamiento unos segundos). */
    static final long CEDER_MS = 8000;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Portero.amazonUntil = SystemClock.uptimeMillis() + CEDER_MS;
        Intent i = new Intent(Intent.ACTION_MAIN)
                .setComponent(new ComponentName(LTUBE, LTUBE_ENTRADA))
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
        } catch (RuntimeException e) {
            // LTube no instalada: no hay nada que abrir y el botón no hace nada, como antes
            android.util.Log.w("Inicio", "no se pudo abrir LTube", e);
        }
        finish();
    }
}
