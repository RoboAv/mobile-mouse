package ru.mobilemouse;

/** A short tap arms the next key. A held modifier can be used for multiple keystrokes. */
final class Modifiers {
    private int armed, held, used;

    int active() { return armed | held; }

    void press(int bit) {
        held |= bit;
        used &= ~bit;
    }

    void release(int bit, boolean cancelled) {
        if ((held & bit) == 0) return;
        if (!cancelled && (used & bit) == 0) armed ^= bit;
        held &= ~bit;
        used &= ~bit;
    }

    int consume() {
        int result = active();
        used |= held;
        armed = 0;
        return result;
    }

    void clear() { armed = held = used = 0; }
}
