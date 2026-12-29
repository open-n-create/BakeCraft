package org.lwjgl.stb;
/** BakeCraft shim: stb_image read callback shape (LWJGL). */
public interface STBIReadCallbackI {
    int invoke(long user, long data, int size);
}
