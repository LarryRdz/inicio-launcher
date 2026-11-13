package dev.larry.inicio;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/**
 * Barra de estado de Órbita, abajo: la memoria a la izquierda y el clima a la derecha. Etiquetas
 * pequeñas y apagadas, la temperatura en el mismo trazo fino que el reloj. Cada etiqueta va centrada sobre
 * su línea, y las dos líneas a la misma altura. Sin datos de clima, ese lado no se ve.
 */
final class Barra extends LinearLayout {

    private final float d;
    private final int ink;
    private final Medidor medidor;
    private final TextView memoria, lugar, temp, estado;
    private final Icono icono;
    private final LinearLayout clima;

    Barra(Context ctx, int ink) {
        super(ctx);
        d = ctx.getResources().getDisplayMetrics().density;
        this.ink = ink;
        setOrientation(HORIZONTAL);
        setGravity(Gravity.TOP);   // las dos etiquetas en la misma línea

        LinearLayout izq = new LinearLayout(ctx);
        izq.setOrientation(VERTICAL);
        izq.setGravity(Gravity.CENTER_HORIZONTAL);
        izq.addView(etiqueta("Memoria"));
        LinearLayout fila = new LinearLayout(ctx);
        fila.setGravity(Gravity.CENTER);
        fila.setPadding(0, dp(4), 0, 0);
        fila.setMinimumHeight(dp(30));   // mismo alto que la línea del clima: los dos datos a la misma altura
        medidor = new Medidor(ctx);
        fila.addView(medidor, new LayoutParams(dp(70), dp(3)));
        memoria = texto(12, 0.62f, "sans-serif");
        memoria.setPadding(dp(8), 0, 0, 0);
        fila.addView(memoria);
        izq.addView(fila);
        // la memoria a la izquierda, con su ancho justo (la etiqueta centrada sobre su línea)
        addView(izq, new LayoutParams(-2, -2));
        addView(new View(ctx), new LayoutParams(0, 0, 1));

        clima = new LinearLayout(ctx);
        clima.setOrientation(VERTICAL);
        clima.setGravity(Gravity.CENTER_HORIZONTAL);
        lugar = etiqueta("Clima");
        clima.addView(lugar);
        LinearLayout fc = new LinearLayout(ctx);
        fc.setGravity(Gravity.CENTER);
        fc.setPadding(0, dp(4), 0, 0);
        fc.setMinimumHeight(dp(30));
        icono = new Icono(ctx);
        fc.addView(icono, new LayoutParams(dp(18), dp(18)));
        temp = texto(22, 1f, "sans-serif-thin");
        temp.setPadding(dp(10), 0, dp(10), 0);
        estado = texto(12, 0.62f, "sans-serif");
        fc.addView(temp);
        fc.addView(estado);
        clima.addView(fc);
        clima.setVisibility(GONE);
        addView(clima, new LayoutParams(-2, -2));
        memoria();
    }

    private int dp(float v) { return Math.round(v * d); }

    private TextView etiqueta(String s) {
        TextView t = texto(11, 0.38f, "sans-serif-medium");
        t.setText(s);
        t.setAllCaps(true);
        t.setLetterSpacing(0.14f);
        t.setGravity(Gravity.CENTER_HORIZONTAL);   // ocupa el ancho del bloque: el texto, centrado sobre su línea
        return t;
    }

    private TextView texto(float sp, float alpha, String font) {
        TextView t = new TextView(getContext());
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(Theme.withAlpha(ink, alpha));
        t.setTypeface(Typeface.create(font, Typeface.NORMAL));
        t.setIncludeFontPadding(false);
        t.setSingleLine();
        return t;
    }

    /** Lee la memoria en uso (al volver a Inicio). */
    void memoria() {
        ActivityManager am = (ActivityManager) getContext().getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        float total = mi.totalMem / 1e9f, usada = (mi.totalMem - mi.availMem) / 1e9f;
        memoria.setText(String.format(new Locale("es", "ES"), "%.1f de %.1f GB", usada, total));
        medidor.set(mi.totalMem == 0 ? 0 : usada / total);
    }

    /** Muestra un dato de clima (o lo oculta si no hay). */
    void clima(Clima.Dato c) {
        if (c == null) { clima.setVisibility(GONE); return; }
        lugar.setText("Clima · " + c.ciudad);
        temp.setText(Math.round(c.temp) + "°");
        estado.setText(Clima.texto(c.code));
        icono.set(Clima.icono(c.code, c.dia));
        clima.setVisibility(VISIBLE);
    }

    /** Barra fina de uso: fondo blanco al 10 %, relleno al 50 %. */
    private final class Medidor extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private float f;

        Medidor(Context ctx) { super(ctx); }

        void set(float v) { f = Math.max(0, Math.min(1, v)); invalidate(); }

        @Override
        protected void onDraw(Canvas c) {
            float rad = getHeight() / 2f;
            p.setColor(Theme.withAlpha(ink, 0.1f));
            r.set(0, 0, getWidth(), getHeight());
            c.drawRoundRect(r, rad, rad, p);
            p.setColor(Theme.withAlpha(ink, 0.5f));
            r.set(0, 0, getWidth() * f, getHeight());
            c.drawRoundRect(r, rad, rad, p);
        }
    }

    /** Icono del cielo, de trazo fino (sol, luna, nube, lluvia, nieve, tormenta, niebla). */
    private final class Icono extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private int kind;

        Icono(Context ctx) {
            super(ctx);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }

        void set(int k) { kind = k; invalidate(); }

        @Override
        protected void onDraw(Canvas c) {
            float u = getWidth() / 24f;   // se dibuja en una rejilla de 24 × 24
            c.save();
            c.scale(u, u);
            p.setStrokeWidth(1.4f);
            p.setColor(Theme.withAlpha(ink, 0.8f));
            switch (kind) {
                case Clima.SOL: sol(c, 12, 12, 4, true); break;
                case Clima.LUNA: luna(c); break;
                case Clima.CLARO: sol(c, 8, 8, 3, false); nube(c, 2); break;
                case Clima.NUBE: nube(c, 0); break;
                case Clima.NIEBLA:
                    c.drawLine(4, 9, 20, 9, p); c.drawLine(3, 13, 21, 13, p); c.drawLine(5, 17, 19, 17, p); break;
                case Clima.LLUVIA: nube(c, -3); c.drawLine(8, 18, 7, 21, p); c.drawLine(12, 18, 11, 21, p); c.drawLine(16, 18, 15, 21, p); break;
                case Clima.NIEVE: nube(c, -3); p.setStyle(Paint.Style.FILL);
                    c.drawCircle(8, 19.5f, 0.9f, p); c.drawCircle(12, 20.5f, 0.9f, p); c.drawCircle(16, 19.5f, 0.9f, p);
                    p.setStyle(Paint.Style.STROKE); break;
                case Clima.TORMENTA: nube(c, -3);
                    path.reset(); path.moveTo(13, 16); path.lineTo(10.5f, 19.5f); path.lineTo(13.5f, 19.5f); path.lineTo(11, 23);
                    c.drawPath(path, p); break;
            }
            c.restore();
        }

        private void sol(Canvas c, float x, float y, float r, boolean rays) {
            c.drawCircle(x, y, r, p);
            int n = rays ? 8 : 5;
            for (int i = 0; i < n; i++) {
                double a = rays ? i * Math.PI / 4 : Math.PI * (0.75 + i * 0.25);   // con nube: solo los rayos de arriba
                float c1 = r + 2.2f, c2 = r + 4.2f;
                c.drawLine(x + (float) Math.cos(a) * c1, y + (float) Math.sin(a) * c1, x + (float) Math.cos(a) * c2, y + (float) Math.sin(a) * c2, p);
            }
        }

        private void luna(Canvas c) {
            path.reset();
            path.addCircle(12, 12, 7, Path.Direction.CW);
            Path hole = new Path();
            hole.addCircle(16, 9, 6, Path.Direction.CW);
            path.op(hole, Path.Op.DIFFERENCE);
            c.drawPath(path, p);
        }

        private void nube(Canvas c, float dy) {
            path.reset();
            path.moveTo(7, 18 + dy);
            path.cubicTo(3.5f, 18 + dy, 3, 13 + dy, 6.5f, 12.5f + dy);
            path.cubicTo(7, 8.5f + dy, 12.5f, 7.5f + dy, 14, 11 + dy);
            path.cubicTo(17, 9.5f + dy, 20.5f, 12 + dy, 19.5f, 15 + dy);
            path.cubicTo(21, 16 + dy, 20, 18 + dy, 18, 18 + dy);
            path.close();
            c.drawPath(path, p);
        }
    }
}
