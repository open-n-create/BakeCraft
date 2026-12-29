package org.lwjgl.stb;

import org.lwjgl.system.MemoryStack;

/**
 * BakeCraft shim: stb_image IO callbacks struct shape (LWJGL).
 * NativeImage.read(InputStream) builds one with read/skip/eof
 * lambdas over the stream; STBImage.stbi_load_from_callbacks
 * pulls bytes through the read callback.
 */
public class STBIIOCallbacks {
    STBIReadCallbackI readCallback;
    STBISkipCallbackI skipCallback;
    STBIEOFCallbackI eofCallback;

    public static STBIIOCallbacks mallocStack(MemoryStack stack) {
        return new STBIIOCallbacks();
    }
    public static STBIIOCallbacks malloc() { return new STBIIOCallbacks(); }
    public STBIIOCallbacks read(STBIReadCallbackI callback) {
        readCallback = callback;
        return this;
    }
    public STBIIOCallbacks skip(STBISkipCallbackI callback) {
        skipCallback = callback;
        return this;
    }
    public STBIIOCallbacks eof(STBIEOFCallbackI callback) {
        eofCallback = callback;
        return this;
    }
    public long address() { return 0L; }
    public void free() {}
}
