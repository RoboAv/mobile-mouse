package ru.mobilemouse;

public final class TouchEngineTest implements TouchEngine.Listener {
    private final TouchEngine pad;
    private int x, y, wheel, events;
    private String taps = "";

    private TouchEngineTest(float density) {
        pad = new TouchEngine(density, this);
    }

    @Override public void move(int dx, int dy) {
        check(dx != 0 || dy != 0, "empty movement");
        x += dx;
        y += dy;
        events++;
    }

    @Override public void scroll(int notches) {
        check(notches != 0, "empty scroll");
        wheel += notches;
        events++;
    }

    @Override public void tap(int button) {
        taps += button;
        events++;
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private void taps() {
        pad.down(12, 100, 100, 0);
        pad.move(12, 101, 102, 10);
        pad.up(12, 99, 99, 75);
        check(events == 1 && taps.equals("1"), "jitter should only click");

        pad.down(3, 10, 20, 100);
        pad.down(9, 280, 290, 130);
        pad.up(3, 12, 20, 170);
        check(events == 1, "premature click");
        pad.up(9, 280, 289, 190);
        check(events == 2 && taps.equals("12"), "two-finger right click");

        pad.down(5, 0, 0, 200);
        pad.up(5, 0, 0, 600);
        pad.down(5, 0, 0, 700);
        pad.setTapEnabled(false);
        pad.setTapEnabled(true);
        pad.up(5, 0, 0, 780);
        pad.setTapEnabled(false);
        pad.down(1, 0, 0, 800);
        pad.up(1, 0, 0, 850);
        check(events == 2, "long press or disabled tap");
        pad.down(1, 0, 0, 900);
        pad.up(1, 20, 0, 950);
        check(events == 3 && x > 0, "turning off taps must preserve movement");
    }

    private void movement(float density) {
        pad.down(4, 0, 0, 0);
        pad.move(4, 12 * density, 0, 10);
        check(x == 20 && y == 0, "density or threshold");
        pad.setSensitivity(1.5f);
        pad.up(4, 12 * density, -8 * density, 20);
        check(x == 20 && y == -30 && taps.isEmpty(), "final position and sensitivity");
        pad.setSensitivity(1);
        pad.down(2, 0, 0, 30);
        pad.move(2, -8 * density, 0, 35);
        for (int i = 1; i <= 16; i++) {
            pad.move(2, (-8 - i / 8f) * density, (i / 8f) * density, 35 + i);
        }
        pad.up(2, -10 * density, 2 * density, 65);
        check(x == 5 && y == -25 && taps.isEmpty(), "fractional motion on both axes");
    }

    private void scrollAndSwitch() {
        pad.down(8, 10, 20, 0);
        pad.down(1, 210, 220, 10);
        for (int i = 1; i <= 48; i++) {
            pad.move(8, 10, 20 + i, 10 + i);
            pad.move(1, 210, 220 + i, 10 + i);
        }
        check(wheel == 1 && events == 1, "natural scroll, density and averaging");
        pad.setNaturalScroll(false);
        pad.move(1, 210, 364, 65);
        pad.move(8, 10, 164, 70);
        check(wheel == -1, "reversed wheel");
        pad.up(1, 210, 364, 75);
        int before = events;
        pad.move(8, 60, 264, 80);
        pad.up(8, 60, 264, 100);
        check(events == before, "cursor jump or click after scroll");

        pad.down(8, 20, 20, 200);
        pad.move(8, 120, 20, 210);
        before = events;
        pad.down(4, 720, 900, 220);
        pad.up(8, 120, 20, 230);
        pad.up(4, 720, 900, 240);
        check(events == before, "second finger must not teleport cursor or trigger click");
    }

    private void interruptions() {
        pad.down(1, 0, 0, 0);
        pad.cancel();
        pad.move(1, 50, 50, 10);
        pad.up(1, 0, 0, 20);
        pad.down(1, 0, 0, 30);
        pad.down(2, 0, 0, 40);
        pad.down(3, 0, 0, 50);
        pad.up(2, 0, 0, 60);
        pad.up(3, 0, 0, 70);
        pad.up(1, 50, 50, 80);
        check(events == 0, "cancelled and extra fingers");
        pad.down(1, 0, 0, 100);
        pad.down(2, 0, 0, 110);
        pad.up(2, 0, 10, 120);
        pad.up(1, 0, 10, 130);
        check(events == 0, "partial scroll must not click");
        pad.down(1, 0, 0, 200);
        pad.up(1, 0, 0, 230);
        check(taps.equals("1"), "gesture recovery");
    }

    public static void main(String[] args) {
        new TouchEngineTest(1).taps();
        for (float density : new float[]{1, 2, 2.75f, 4}) {
            new TouchEngineTest(density).movement(density);
        }
        new TouchEngineTest(2).scrollAndSwitch();
        new TouchEngineTest(1).interruptions();
        System.out.println("TouchEngineTest passed");
    }
}
