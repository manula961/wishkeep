package android.os;

/** Host marker only. These tests do not run Android's event loop. */
public final class Looper {
    private static final Looper MAIN = new Looper();
    private Looper() { }
    public static Looper getMainLooper() { return MAIN; }
}
