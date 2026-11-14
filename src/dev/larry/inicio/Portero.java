package dev.larry.inicio;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * Portero para Fire TV. Fire OS no deja cambiar de launcher: el de Amazon es un paquete protegido
 * (no se puede desactivar, suspender ni ocultar), set-home-activity se ignora y el botón Inicio del
 * mando se procesa antes de que lo vea ningún servicio de accesibilidad. Así que el portero vigila la
 * pantalla: cuando el launcher de Amazon sale en primer plano (botón Inicio, al encender, al salir de
 * una app) le cede el sitio a Inicio. Medido: Inicio queda delante ~0,5 s después de pulsar.
 *
 * La decisión se toma preguntando al sistema qué ventana está activa de verdad, varias veces tras cada
 * aparición de Amazon. No se fía de indicadores propios (Inicio en primer plano, etc.): con pulsaciones
 * rápidas, el aviso de Amazon y el ciclo de vida de Inicio llegan desordenados y Amazon se quedaba.
 * En una tele con Android normal no hace falta activarlo.
 */
public final class Portero extends AccessibilityService {
    static final String AMAZON = "com.amazon.tv.launcher";
    /** Marca los intents del portero (Home los distingue de una pulsación de Inicio). */
    static final String EXTRA = "dev.larry.inicio.portero";
    private static final String AMAZON_HOME = "com.amazon.tv.launcher.ui.HomeActivity_vNext";
    /** Comprobaciones tras cada aparición de Amazon (ms): al momento y luego mientras se asienta. */
    private static final long[] CHECKS = {0, 300, 800, 1600, 3000};

    /** Al abrir a propósito el launcher de Amazon desde Inicio, su llegada no se intercepta hasta entonces. */
    static long amazonUntil;
    /**
     * Cuándo se abrió una app a propósito (botón APPS → {@link Atajo}). Si es posterior a la última aparición de
     * Amazon, las comprobaciones que quedaban de esa aparición ya no valen: sin esto, las de 1,6 y 3 s llegaban
     * con LTube ya delante y la tapaban con Inicio. Una pulsación de Inicio después es una aparición nueva.
     */
    static volatile long appAt;
    private long amazonSeen;
    private long opened;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable check = () -> check(false);
    private final Runnable checkStrict = () -> check(true);

    /**
     * Al enlazarse (arranque, o tras reinstalar Inicio) Amazon puede estar ya delante: reinstalar mata a Inicio
     * y el sistema saca su launcher antes de que el portero vuelva, así que ese aviso se pierde y Amazon se
     * quedaba hasta la siguiente pulsación. Aquí solo se actúa si el sistema confirma que Amazon es la ventana
     * activa: sin ese dato no se abre nada (podría haber otra app delante).
     */
    @Override
    protected void onServiceConnected() {
        for (long delay : CHECKS) handler.postDelayed(checkStrict, delay);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        if (e.getClassName() == null || !AMAZON_HOME.contentEquals(e.getClassName())) return;
        if (SystemClock.uptimeMillis() < amazonUntil) return;
        amazonSeen = SystemClock.uptimeMillis();
        handler.removeCallbacks(check);
        for (long delay : CHECKS) handler.postDelayed(check, delay);
    }

    /** Si la ventana activa es el launcher de Amazon, abre Inicio. Con strict, solo si el sistema lo confirma. */
    private void check(boolean strict) {
        if (SystemClock.uptimeMillis() < amazonUntil) return;
        if (appAt > amazonSeen) return;   // tras la última aparición de Amazon se abrió una app a propósito
        String active = activePackage();
        boolean amazon = active != null ? AMAZON.equals(active) : !strict && !Home.front;
        if (!amazon) return;
        // varias comprobaciones seguidas con Amazon aún delante: no repetir la petición en el mismo instante
        if (SystemClock.uptimeMillis() - opened < 250) return;
        opened = SystemClock.uptimeMillis();
        startActivity(new Intent(this, Home.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(EXTRA, true));
    }

    /** Paquete de la ventana activa según el sistema (null si no se sabe). */
    private String activePackage() {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return null;
            CharSequence p = root.getPackageName();
            return p == null ? null : p.toString();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    @Override
    public void onInterrupt() {
    }
}
