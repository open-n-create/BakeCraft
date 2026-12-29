package org.lwjgl.stb;
public final class STBImageWrite {
    private STBImageWrite() {}
    /** PNG writing (screenshots) not implemented yet: honest failure. */
    public static int nstbi_write_png_to_func(long func, long context, int w, int h,
                                              int comp, long data, int stride) {
        return 0;
    }
}
