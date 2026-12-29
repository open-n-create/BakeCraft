package org.lwjgl.stb;
/** BakeCraft shim callback holder (LWJGL create/free shape). */
public class STBIEOFCallback implements STBIEOFCallbackI, AutoCloseable {
    private final STBIEOFCallbackI delegate;
    protected STBIEOFCallback(STBIEOFCallbackI d) { delegate = d; }
    public static STBIEOFCallback create(STBIEOFCallbackI d) {
        return d == null ? null : new STBIEOFCallback(d);
    }
    public int invoke(long user) {
        return delegate == null ? 1 : delegate.invoke(user);
    }
    public long address() { return 0L; }
    public void free() {}
    public void close() {}
}
