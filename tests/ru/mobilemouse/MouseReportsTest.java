package ru.mobilemouse;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class MouseReportsTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void expect(byte[] actual, int... values) {
        byte[] expected = new byte[values.length];
        for (int i = 0; i < values.length; i++) expected[i] = (byte) values[i];
        check(Arrays.equals(actual, expected),
                "expected " + Arrays.toString(expected) + ", got " + Arrays.toString(actual));
    }

    private static void descriptor() {
        byte[] data = MouseReports.descriptor();
        int width = 0, count = 0, bits = 0, id = 0;
        // Inspect short items to ensure payload length agrees with the advertised fields.
        for (int i = 0; i < data.length;) {
            int tag = data[i++] & 255;
            int size = tag & 3;
            check(size <= 1, "unexpected size for item " + tag);
            int value = size == 0 ? 0 : data[i++] & 255;
            if (tag == 0x75) width = value;
            if (tag == 0x95) count = value;
            if (tag == 0x85) id = value;
            if (tag == 0x81) {
                check(id == 2 && id == MouseReports.ID, "mouse report ID");
                if (bits == 0) check(width == 1 && count == 3 && value == 2, "buttons");
                if (bits == 3) check(width * count == 5 && value == 1, "padding");
                if (bits == 8) check(width == 8 && count == 3 && value == 6, "axes");
                bits += width * count;
            }
        }
        check(bits == 32, "descriptor length");
    }

    private static void buttons() {
        List<byte[]> sent = new ArrayList<>();
        MouseReports m = new MouseReports(sent::add);
        m.move(0, 0);
        m.scroll(0);
        m.press(1);
        m.press(1);
        m.click(1);
        m.move(-127, 127);
        m.click(2);
        m.scroll(1);
        m.press(4);
        m.release(1);
        m.releaseAll();
        m.releaseAll();
        check(sent.size() == 8, "redundant button or motion report");
        expect(sent.get(0), 1, 0, 0, 0);
        expect(sent.get(1), 1, -127, 127, 0);
        expect(sent.get(2), 3, 0, 0, 0);
        expect(sent.get(3), 1, 0, 0, 0);
        expect(sent.get(4), 1, 0, 0, 1);
        expect(sent.get(5), 5, 0, 0, 0);
        expect(sent.get(6), 4, 0, 0, 0);
        expect(sent.get(7), 0, 0, 0, 0);
    }

    private static void splitMotion() {
        List<byte[]> sent = new ArrayList<>();
        MouseReports m = new MouseReports(sent::add);
        m.press(2);
        m.move(400, -160);
        m.scroll(-255);
        check(sent.size() == 8, "unexpected split");
        for (int i = 1; i <= 4; i++) expect(sent.get(i), 2, 100, -40, 0);
        for (int i = 5; i <= 7; i++) expect(sent.get(i), 2, 0, 0, -85);
        sent.clear();
        m.move(-128, 5);
        check(sent.size() == 2, "split -128");
        expect(sent.get(0), 2, -64, 2, 0);
        expect(sent.get(1), 2, -64, 3, 0);
        expect(m.snapshot(), 2, 0, 0, 0);
    }

    private static void protocol() {
        List<byte[]> sent = new ArrayList<>();
        MouseReports m = new MouseReports(sent::add);
        check(MouseReports.ID == 2, "mouse ID for both protocols");
        m.press(0xFF);
        m.setBootProtocol(true);
        expect(m.snapshot(), 7, 0, 0);
        m.scroll(10);
        m.move(10, -20);
        expect(sent.get(1), 7, 10, -20);
        m.setBootProtocol(false);
        expect(m.snapshot(), 7, 0, 0, 0);
        m.setBootProtocol(true);
        m.reset();
        check(sent.size() == 2, "silent reset");
        expect(m.snapshot(), 0, 0, 0, 0);
    }

    private static void failedSend() {
        List<byte[]> sent = new ArrayList<>();
        MouseReports m = new MouseReports(data -> {
            sent.add(data);
            return false;
        });
        m.move(Integer.MIN_VALUE, Integer.MAX_VALUE);
        check(sent.size() == 1, "movement must stop on error");
        m.scroll(256);
        check(sent.size() == 2, "scroll must stop on error");
        m.click(1);
        check(sent.size() == 3, "click must stop on error");
        expect(m.snapshot(), 0, 0, 0, 0);
    }

    public static void main(String[] args) {
        descriptor();
        buttons();
        splitMotion();
        protocol();
        failedSend();
        System.out.println("MouseReportsTest passed");
    }
}
