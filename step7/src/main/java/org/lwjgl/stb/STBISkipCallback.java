package org.lwjgl.stb;
/** BakeCraft shim callback holder (LWJGL create/free shape). */
public class STBISkipCallback implements STBISkipCallbackI, AutoCloseable {
    private final STBISkipCallbackI delegate;
    protected STBISkipCallback(STBISkipCallbackI d) { delegate = d; }
    public static STBISkipCallback create(STBISkipCallbackI d) {
        return d == null ? null : new STBISkipCallback(d);
    }
    public void invoke(long user, int n) {
        if (delegate != null) delegate.invoke(user, n);
    }
    public long address() { return 0L; }
    public void free() {}
    public void close() {}
}
