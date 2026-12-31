package ru.mobilemouse;

import static ru.mobilemouse.KeyboardReports.*;

public final class ModifiersTest {
    private static void eq(int expected, int actual) {
        if (expected != actual) throw new AssertionError("Expected " + expected + ", got " + actual);
    }

    private static void tap(Modifiers state, int bit) {
        state.press(bit);
        state.release(bit, false);
    }

    public static void main(String[] args) {
        Modifiers state = new Modifiers();
        tap(state, CTRL);
        tap(state, ALT);
        eq(CTRL | ALT, state.consume());
        eq(0, state.consume());
        tap(state, WIN);
        tap(state, WIN);
        eq(0, state.active());

        state.press(SHIFT);
        tap(state, CTRL);
        eq(SHIFT | CTRL, state.consume());
        eq(SHIFT, state.consume());
        state.release(SHIFT, false);
        eq(0, state.active());

        state.press(CTRL);
        state.press(SHIFT);
        eq(CTRL | SHIFT, state.consume());
        state.release(CTRL, false);
        eq(SHIFT, state.consume());
        state.release(SHIFT, false);
        eq(0, state.active());

        state.press(ALT);
        state.release(ALT, true);
        eq(0, state.active());
        tap(state, CTRL);
        state.press(SHIFT);
        state.clear();
        state.release(SHIFT, false);
        eq(0, state.consume());
        System.out.println("ModifiersTest passed");
    }
}
