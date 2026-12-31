package ru.mobilemouse;

import java.util.HashMap;
import java.util.Map;

/** Tracks only contacts that started on the pad. Coordinates are pixels, times are event times. */
public final class TouchEngine {
    public interface Listener {
        void move(int dx, int dy);
        void scroll(int wheel);
        void tap(int button);
    }

    private static final long TAP_MS = 250;
    private static final double SLOP_DP = 4;
    private static final double COUNTS_PER_DP = 2.5;
    private static final double DP_PER_NOTCH = 24;

    private static final class Contact {
        final float startX, startY;
        float x, y;

        Contact(float x, float y) {
            this.x = startX = x;
            this.y = startY = y;
        }
    }

    private final Map<Integer, Contact> contacts = new HashMap<>();
    private final Listener listener;
    private final float density;
    private float sensitivity = 1;
    private boolean naturalScroll = true;
    private boolean tapEnabled = true;

    private long started;
    private int fingersUsed;
    private boolean tapPossible, moving;
    private double remainderX, remainderY, scrollPx;

    public TouchEngine(float density, Listener listener) {
        if (!(density > 0) || Float.isInfinite(density)) throw new IllegalArgumentException("density");
        this.density = density;
        this.listener = listener;
    }

    public void setSensitivity(float multiplier) {
        if (!(multiplier > 0) || Float.isInfinite(multiplier)) throw new IllegalArgumentException("sensitivity");
        sensitivity = multiplier;
    }

    public void setNaturalScroll(boolean enabled) {
        if (naturalScroll != enabled) scrollPx = 0;
        naturalScroll = enabled;
    }

    public void setTapEnabled(boolean enabled) {
        tapEnabled = enabled;
        if (!enabled) tapPossible = false;
    }

    public void down(int id, float x, float y, long timeMs) {
        if (contacts.containsKey(id)) return;
        if (contacts.isEmpty()) {
            started = timeMs;
            fingersUsed = 0;
            tapPossible = tapEnabled;
            moving = false;
            remainderX = remainderY = scrollPx = 0;
        }
        contacts.put(id, new Contact(x, y));
        if (++fingersUsed > 2) tapPossible = false;
    }

    public void move(int id, float x, float y, long timeMs) {
        Contact c = contacts.get(id);
        if (c == null || fingersUsed > 2) return;
        double dx = x - c.x;
        double dy = y - c.y;
        c.x = x;
        c.y = y;

        double offsetX = x - c.startX;
        double offsetY = y - c.startY;
        double distance2 = offsetX * offsetX + offsetY * offsetY;
        double slop = SLOP_DP * density;
        if (distance2 > slop * slop) tapPossible = false;

        if (fingersUsed == 1) {
            if (!moving) {
                if (distance2 <= slop * slop) return;
                // Discard the tap dead zone once, then allow even subpixel corrections.
                double distance = Math.sqrt(distance2);
                dx = offsetX - slop * offsetX / distance;
                dy = offsetY - slop * offsetY / distance;
                moving = true;
            }
            double gain = COUNTS_PER_DP * sensitivity;
            remainderX += dx * gain / density;
            remainderY += dy * gain / density;
            int mx = (int) remainderX;
            int my = (int) remainderY;
            remainderX -= mx;
            remainderY -= my;
            if (mx != 0 || my != 0) listener.move(mx, my);
        } else if (contacts.size() == 2) {
            // Each finger contributes half its delta. A lone remaining finger stays idle.
            scrollPx += dy / 2;
            double stepPx = DP_PER_NOTCH * density;
            int notches = (int) (scrollPx / stepPx);
            scrollPx -= notches * stepPx;
            if (notches != 0) listener.scroll(naturalScroll ? notches : -notches);
        }
    }

    public void up(int id, float x, float y, long timeMs) {
        move(id, x, y, timeMs);
        if (contacts.remove(id) == null) return;
        if (contacts.isEmpty() && tapPossible && timeMs - started <= TAP_MS) {
            listener.tap(fingersUsed == 1 ? 1 : 2);
        }
    }

    public void cancel() {
        contacts.clear();
    }
}
