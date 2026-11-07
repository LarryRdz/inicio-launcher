package dev.larry.inicio;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

/** Fila horizontal de tarjetas solapadas: la enfocada se dibuja la última para que su halo quede encima. */
final class Track extends LinearLayout {
    Track(Context ctx) {
        super(ctx);
        setOrientation(HORIZONTAL);
        setClipChildren(false);
        setClipToPadding(false);
        setChildrenDrawingOrderEnabled(true);
    }

    /** La transparencia de la línea se reparte a cada tarjeta: sin capa intermedia. */
    @Override
    public boolean hasOverlappingRendering() { return false; }

    @Override
    protected int getChildDrawingOrder(int count, int i) {
        View f = getFocusedChild();
        int fi = f == null ? -1 : indexOfChild(f);
        if (fi < 0) return i;
        if (i == count - 1) return fi;
        return i >= fi ? i + 1 : i;
    }

    @Override
    public void requestChildFocus(View child, View focused) {
        super.requestChildFocus(child, focused);
        invalidate();
    }
}
