package ru.mobilemouse;

/** USB HID keyboard page (0x07). Positions are shared by US and Windows Russian. */
final class KeyMap {
    private KeyMap() {}

    // Each column in a row denotes the same physical key across all four layers.
    private static final String US = "`1234567890-=" + "qwertyuiop[]\\" + "asdfghjkl;'" + "zxcvbnm,./";
    private static final String US_SHIFT = "~!@#$%^&*()_+" + "QWERTYUIOP{}|" + "ASDFGHJKL:\"" + "ZXCVBNM<>?";
    private static final String RU = "ё1234567890-=" + "йцукенгшщзхъ\\" + "фывапролджэ" + "ячсмитьбю.";
    private static final String RU_SHIFT = "Ё!\"№;%:?*()_+" + "ЙЦУКЕНГШЩЗХЪ/" + "ФЫВАПРОЛДЖЭ" + "ЯЧСМИТЬБЮ,";
    private static final int[] USAGES = {
        0x35, 0x1e, 0x1f, 0x20, 0x21, 0x22, 0x23, 0x24, 0x25, 0x26, 0x27, 0x2d, 0x2e,
        0x14, 0x1a, 0x08, 0x15, 0x17, 0x1c, 0x18, 0x0c, 0x12, 0x13, 0x2f, 0x30, 0x31,
        0x04, 0x16, 0x07, 0x09, 0x0a, 0x0b, 0x0d, 0x0e, 0x0f, 0x33, 0x34,
        0x1d, 0x1b, 0x06, 0x19, 0x05, 0x11, 0x10, 0x36, 0x37, 0x38
    };

    static int usage(char c, boolean russian) {
        switch (c) {
            case '\r':
            case '\n': return 0x28;
            case '\b': return 0x2a;
            case '\t': return 0x2b;
            case ' ': return 0x2c;
        }
        int index = (russian ? RU : US).indexOf(c);
        if (index < 0) index = (russian ? RU_SHIFT : US_SHIFT).indexOf(c);
        return index < 0 ? 0 : USAGES[index];
    }

    static int modifiers(char c, boolean russian) {
        return (russian ? RU_SHIFT : US_SHIFT).indexOf(c) < 0 ? 0 : 0x02;
    }

    static char shifted(char c, boolean russian) {
        int index = (russian ? RU : US).indexOf(c);
        return index < 0 ? c : (russian ? RU_SHIFT : US_SHIFT).charAt(index);
    }
}
