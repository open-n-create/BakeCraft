package org.lwjgl.stb;
/** BakeCraft shim callback holder (LWJGL create/free shape). */
public class STBIReadCallback implements STBIReadCallbackI, AutoCloseable {
    private final STBIReadCallbackI delegate;
    protected STBIReadCallback(STBIReadCallbackI d) { delegate = d; }
    public static STBIReadCallback create(STBIReadCallbackI d) {
        return d == null ? null : new STBIReadCallback(d);
    }
    public int invoke(long user, long data, int size) {
        return delegate == null ? 0 : delegate.invoke(user, data, size);
    }
    public long address() { return 0L; }
    public void free() {}
    public void close() {}
}
