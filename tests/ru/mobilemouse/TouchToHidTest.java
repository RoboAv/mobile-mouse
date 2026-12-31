package ru.mobilemouse;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Queue;

public final class TouchToHidTest {
    private final Queue<byte[]> reports = new ArrayDeque<>();
    private final MouseReports mouse = new MouseReports(reports::add);
    private final TouchEngine pad = new TouchEngine(1, new TouchEngine.Listener() {
        @Override public void move(int dx, int dy) { mouse.move(dx, dy); }
        @Override public void scroll(int wheel) { mouse.scroll(wheel); }
        @Override public void tap(int button) { mouse.click(button); }
    });

    private void expect(int buttons, int x, int y, int wheel) {
        byte[] expected = {(byte) buttons, (byte) x, (byte) y, (byte) wheel};
        byte[] actual = reports.poll();
        if (!Arrays.equals(expected, actual)) {
            throw new AssertionError(Arrays.toString(expected) + " != " + Arrays.toString(actual));
        }
    }

    private void expectQuiet() {
        if (!reports.isEmpty()) throw new AssertionError("Extra report " + Arrays.toString(reports.peek()));
    }

    private void dragAndCancel() {
        mouse.press(MouseReports.LEFT);
        pad.setTapEnabled(false);
        pad.down(3, 0, 100, 0);
        pad.move(3, 104, 100, 5);
        pad.move(3, 104, 96, 10);
        pad.cancel();
        mouse.releaseAll();
        pad.setTapEnabled(true);
        pad.up(3, 104, 96, 15);
        expect(1, 0, 0, 0);
        expect(1, 125, 0, 0);
        expect(1, 125, 0, 0);
        expect(1, 0, -10, 0);
        expect(0, 0, 0, 0);
        expectQuiet();

        // The button is released before the stationary finger leaves the pad.
        pad.down(2, 30, 30, 20);
        pad.setTapEnabled(false);
        mouse.press(MouseReports.LEFT);
        mouse.release(MouseReports.LEFT);
        pad.setTapEnabled(true);
        pad.up(2, 30, 30, 60);
        expect(1, 0, 0, 0);
        expect(0, 0, 0, 0);
        expectQuiet();
    }

    private void tapsAndScroll() {
        for (int t = 100; t < 200; t += 50) {
            pad.down(1, 20, 40, t);
            pad.up(1, 20, 41, t + 30);
            expect(1, 0, 0, 0);
            expect(0, 0, 0, 0);
        }
        pad.down(1, 20, 40, 200);
        pad.down(7, 60, 40, 210);
        pad.up(1, 20, 40, 220);
        expectQuiet();
        pad.up(7, 60, 40, 230);
        expect(2, 0, 0, 0);
        expect(0, 0, 0, 0);

        pad.down(1, 20, 40, 300);
        pad.down(7, 60, 40, 310);
        pad.move(1, 20, 16, 320);
        pad.move(7, 60, 16, 320);
        pad.up(7, 60, 16, 330);
        pad.up(1, 20, 1, 340);
        expect(0, 0, 0, -1);
        expectQuiet();
    }

    public static void main(String[] args) {
        TouchToHidTest test = new TouchToHidTest();
        test.dragAndCancel();
        test.tapsAndScroll();
        System.out.println("TouchToHidTest passed");
    }
}
