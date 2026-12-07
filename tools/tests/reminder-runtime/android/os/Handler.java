package android.os;

/** Observer callbacks run synchronously in this host fixture, without Android threading. */
public final class Handler {
    public Handler(Looper looper) { }
    public boolean post(Runnable callback) { callback.run(); return true; }
}
