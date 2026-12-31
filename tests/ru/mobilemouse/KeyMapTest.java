package ru.mobilemouse;

public final class KeyMapTest {
    private static void verify(boolean ru, char c, int usage, int modifiers, char shifted) {
        if (KeyMap.usage(c, ru) != usage || KeyMap.modifiers(c, ru) != modifiers
                || KeyMap.shifted(c, ru) != shifted) {
            throw new AssertionError((ru ? "RU " : "US ") + "U+" + Integer.toHexString(c));
        }
    }

    // Characters in consecutive HID usage order, independently of physical row order.
    private static void block(boolean ru, int firstUsage, String plain, String shifted) {
        if (plain.length() != shifted.length()) throw new AssertionError("Mismatched layers");
        for (int i = 0; i < plain.length(); i++) {
            char base = plain.charAt(i);
            char upper = shifted.charAt(i);
            verify(ru, base, firstUsage + i, 0, upper);
            verify(ru, upper, firstUsage + i, 2, upper);
        }
    }

    public static void main(String[] args) {
        block(false, 0x04, "abcdefghijklmnopqrstuvwxyz", "ABCDEFGHIJKLMNOPQRSTUVWXYZ");
        block(true, 0x04, "фисвуапршолдьтщзйкыегмцчня", "ФИСВУАПРШОЛДЬТЩЗЙКЫЕГМЦЧНЯ");
        block(false, 0x1e, "1234567890", "!@#$%^&*()");
        block(true, 0x1e, "1234567890", "!\"№;%:?*()");
        block(false, 0x2d, "-=[]\\", "_+{}|");
        block(true, 0x2d, "-=хъ\\", "_+ХЪ/");
        block(false, 0x33, ";'`,./", ":\"~<>?");
        block(true, 0x33, "жэёбю.", "ЖЭЁБЮ,");
        for (boolean ru : new boolean[]{true, false}) {
            verify(ru, '\r', 0x28, 0, '\r');
            verify(ru, '\n', 0x28, 0, '\n');
            verify(ru, '\b', 0x2a, 0, '\b');
            verify(ru, '\t', 0x2b, 0, '\t');
            verify(ru, ' ', 0x2c, 0, ' ');
            for (char c : (ru ? "aZ@#\u0000" : "ёЦ№\u0000").toCharArray()) {
                verify(ru, c, 0, 0, c);
            }
        }
        System.out.println("KeyMapTest passed");
    }
}
