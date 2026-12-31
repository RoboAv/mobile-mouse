package ru.mobilemouse;

import android.graphics.Canvas;
import android.graphics.CornerPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

/** Touch coordinates stay local even when a second finger holds one of the separate mouse keys. */
final class PadView extends View {
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path pointer = new Path();
    private final CornerPathEffect softCorners;
    private final Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final float d;
    private final TouchEngine engine;
    private final float[] fingers = new float[4];
    private int count;
    private boolean used, online;
    private float[] grid;
    private Shader surface, halo;

    PadView(Ui ui, TouchEngine engine) {
        super(ui.context);
        this.engine = engine;
        d = ui.density;
        softCorners = new CornerPathEffect(2 * d);
        pointer.moveTo(-14*d, -15*d);
        pointer.lineTo(22*d, -1*d);
        pointer.lineTo(7*d, 5*d);
        pointer.lineTo(0, 21*d);
        pointer.close();
        setBackground(ui.panel(0xFF151E2B, 26, 0));
        setClipToOutline(true);
        setFocusable(true);
        setOnline(false);
    }

    void setOnline(boolean active) {
        online = active;
        used = false;
        setContentDescription(active ? "Тачпад. Нажмите для левого щелчка." : "Тачпад. Подключить компьютер");
        cancel();
    }

    void cancel() {
        engine.cancel();
        count = 0;
        invalidate();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!online) return super.onTouchEvent(event);
        int action = event.getActionMasked();
        int at = event.getActionIndex();
        long t = event.getEventTime();
        if (action == MotionEvent.ACTION_CANCEL) {
            cancel();
            return true;
        }
        boolean lift = action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_UP;
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            if (action == MotionEvent.ACTION_DOWN) engine.cancel();
            used = true;
            engine.down(event.getPointerId(at), event.getX(at), event.getY(at), t);
        } else if (lift) {
            engine.up(event.getPointerId(at), event.getX(at), event.getY(at), t);
        } else if (action == MotionEvent.ACTION_MOVE) {
            for (int i = 0; i < event.getPointerCount(); i++)
                engine.move(event.getPointerId(i), event.getX(i), event.getY(i), t);
        }
        count = 0;
        for (int i = 0; i < event.getPointerCount() && count < 2; i++) {
            if (lift && i == at) continue;
            fingers[count*2] = event.getX(i);
            fingers[count*2+1] = event.getY(i);
            count++;
        }
        invalidate();
        return true;
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        float step = 18 * d;
        int nx = Math.max(0, (int) (w / step) - 1);
        int ny = Math.max(0, (int) (h / step) - 1);
        grid = new float[2 * nx * ny];
        for (int i = 0, pos = 0; i < nx; i++) {
            for (int j = 0; j < ny; j++) {
                grid[pos++] = w/2f + step * (i - (nx - 1)/2f);
                grid[pos++] = h/2f + step * (j - (ny - 1)/2f);
            }
        }
        surface = new LinearGradient(0, 0, w, h, 0xFF192637, 0xFF131C2A, Shader.TileMode.CLAMP);
        halo = new RadialGradient(0, 0, 140 * d,
                new int[]{0xFF213D55, 0xF017283A, 0x00162335}, new float[]{0, .54f, 1}, Shader.TileMode.CLAMP);
    }

    private void ring(Canvas c, float x, float y, float radius, int color, float weight) {
        ink.setColor(color);
        ink.setStyle(weight > 0 ? Paint.Style.STROKE : Paint.Style.FILL);
        ink.setStrokeWidth(d * weight);
        c.drawCircle(x, y, d * radius, ink);
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        ink.setStyle(Paint.Style.FILL);
        ink.setShader(surface);
        c.drawRect(0, 0, w, h, ink);
        ink.setShader(null);
        ink.setColor(0xFF34455B);
        ink.setStrokeCap(Paint.Cap.ROUND);
        ink.setStrokeWidth(1.75f * d);
        if (grid.length != 0) c.drawPoints(grid, ink);

        if (!used) {
            float scale = Math.min(1, Math.min(w/(290*d), h/(228*d)));
            c.save();
            c.translate(w/2f, h/2f);
            c.scale(scale, scale);
            c.translate(0, -30*d);
            ink.setShader(halo);
            c.drawCircle(0, 0, 140*d, ink);
            ink.setShader(null);
            ring(c, 0, 0, 66, 0x385AAAD8, 1);
            ring(c, 0, 0, 48, 0x605AAAD8, 1);
            ring(c, 0, 0, 33, 0x208DDCFF, 0);
            ring(c, 0, 0, 33, 0x606EBCE6, 1);
            ring(c, 41.57f*d, -24*d, 2.8f, Ui.BLUE, 0);
            ring(c, -57.16f*d, 33*d, 2, 0xFF5C9CBF, 0);
            ink.setPathEffect(softCorners);
            ink.setColor(Ui.BLUE);
            c.drawPath(pointer, ink);
            ink.setPathEffect(null);
            ink.setTextAlign(Paint.Align.CENTER);
            ink.setTextSize(18 * d);
            ink.setTypeface(medium);
            ink.setColor(Ui.PAPER);
            c.drawText("Ведите одним пальцем", 0, 103*d, ink);
            ink.setTypeface(Typeface.DEFAULT);
            ink.setTextSize(14 * d);
            ink.setColor(0xFFB3C6DB);
            c.drawText("Два пальца для прокрутки", 0, 127*d, ink);
            c.restore();
        }
        for (int i = 0; i < count; i++) {
            float x = fingers[2*i], y = fingers[2*i+1];
            ring(c, x, y, 34, 0x298DDCFF, 0);
            ring(c, x, y, 34, 0xB38DDCFF, 1.5f);
            ring(c, x, y, 9, Ui.BLUE, 0);
        }
        ink.setStyle(Paint.Style.STROKE);
        ink.setColor(0xFF314355);
        ink.setStrokeWidth(d);
        c.drawRoundRect(d/2, d/2, w-d/2, h-d/2, 26*d, 26*d, ink);
    }
}
