package ru.mobilemouse;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Queue;

import static ru.mobilemouse.KeyboardReports.*;

public final class KeyboardReportsTest {
    private static final int A = 4, B = 5, TAB = 0x2B;
    private final Queue<byte[]> sent = new ArrayDeque<>();
    private final KeyboardReports keyboard = new KeyboardReports(sent::add);

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private void expect(int mask, int... keys) {
        byte[] expected = new byte[8];
        expected[0] = (byte) mask;
        for (int i = 0; i < keys.length; i++) expected[i + 2] = (byte) keys[i];
        byte[] actual = sent.poll();
        check(Arrays.equals(actual, expected),
                "expected " + Arrays.toString(expected) + ", got " + Arrays.toString(actual));
    }

    private void shortcuts() {
        keyboard.down(A, CTRL | SHIFT);
        keyboard.down(A, ALT);             // same key already held
        keyboard.down(B, SHIFT);
        keyboard.click(TAB, ALT);
        keyboard.click(B, CTRL);           // no key-up for a held key
        keyboard.up(A);
        keyboard.up(A);
        keyboard.releaseAll();
        keyboard.releaseAll();
        expect(3, A);
        expect(3, A, B);
        expect(7, A, B, TAB);
        expect(3, A, B);
        expect(2, B);
        expect(0);
        check(sent.isEmpty(), "extra shortcut events");
    }

    private void modifiers() {
        keyboard.click(0, WIN);
        keyboard.down(0, CTRL);
        keyboard.click(0, SHIFT);
        keyboard.down(B, ALT);
        keyboard.up(0);
        keyboard.up(B);
        expect(8);
        expect(0);
        expect(1);
        expect(3);
        expect(1);
        expect(5, B);
        expect(4, B);
        expect(0);
        check(sent.isEmpty(), "extra modifier events");
    }

    private void rollover() {
        for (int usage = 4; usage <= 9; usage++) keyboard.down(usage, 0);
        check(sent.size() == 6, "six keys down");
        sent.clear();
        keyboard.down(10, SHIFT);
        keyboard.up(6);
        keyboard.releaseAll();
        expect(2, 1, 1, 1, 1, 1, 1);
        expect(2, 4, 5, 7, 8, 9, 10);
        expect(0);
        check(Arrays.equals(keyboard.snapshot(), new byte[8]), "held keys after reset");
    }

    private void invalidInputAndFailure() {
        for (int usage : new int[]{-1, 0, 1, 2, 3, 0xDE, 0xE1, 0x100}) {
            keyboard.down(usage, 0);
            keyboard.click(usage, 0);
        }
        keyboard.down(A, 256);
        keyboard.click(A, -1);
        check(sent.isEmpty(), "invalid usages or modifiers");
        KeyboardReports offline = new KeyboardReports(report -> {
            sent.add(report);
            return false;
        });
        offline.click(A, SHIFT);
        expect(2, A);
        check(sent.isEmpty(), "second send after failure");
        check(Arrays.equals(offline.snapshot(), new byte[8]), "failed click changed state");
    }

    private void leds() {
        check(Arrays.equals(keyboard.ledReport(), new byte[]{0}), "initial LEDs");
        check(keyboard.setLeds(new byte[]{(byte) 0xE3}), "valid LED report");
        check(!keyboard.setLeds(null) && !keyboard.setLeds(new byte[0])
                && !keyboard.setLeds(new byte[2]), "invalid LED length");
        keyboard.releaseAll();
        check(Arrays.equals(keyboard.ledReport(), new byte[]{3}), "LED mask or persistence");
    }

    private static void descriptor() {
        byte[] descriptor = ComboDescriptor.descriptor();
        int[] input = new int[3], output = new int[3];
        int depth = 0, collections = 0, id = 0, width = 0, count = 0;
        for (int i = 0; i < descriptor.length;) {
            int tag = descriptor[i++] & 0xFF;
            int size = tag & 3;
            check(size <= 2, "unexpected item");
            int value = 0;
            for (int j = 0; j < size; j++) value |= (descriptor[i++] & 255) << (j * 8);
            if (tag == 0xA1 && depth++ == 0) collections++;
            if (tag == 0xC0) depth--;
            if (tag == 0x85) id = value;
            if (tag == 0x75) width = value;
            if (tag == 0x95) count = value;
            if (tag == 0x81) input[id] += width * count;
            if (tag == 0x91) output[id] += width * count;
        }
        check(depth == 0 && collections == 2, "two top-level collections");
        check(ID == 1 && MouseReports.ID == 2, "Bluetooth boot IDs");
        check(Arrays.equals(input, new int[]{0, 64, 32}), "input sizes by ID");
        check(Arrays.equals(output, new int[]{0, 8, 0}), "output sizes by ID");
        byte[] full = new byte[8];
        check(ComboDescriptor.fitReply(full, 0).length == 8, "GET_REPORT without limit");
        check(ComboDescriptor.fitReply(full, 9).length == 8, "GET_REPORT full packet");
        check(ComboDescriptor.fitReply(full, 5).length == 4, "GET_REPORT partial packet");
    }

    public static void main(String[] args) {
        descriptor();
        KeyboardReportsTest test = new KeyboardReportsTest();
        test.shortcuts();
        test.modifiers();
        test.rollover();
        test.invalidInputAndFailure();
        test.leds();
        System.out.println("KeyboardReportsTest passed");
    }
}
