package org.lwjgl.stb;
import java.nio.ByteBuffer;
import org.lwjgl.system.MemoryUtil;
public final class STBImageResize {
    private STBImageResize() {}
    /** Nearest-neighbour resize through the MemoryUtil registry. */
    public static int nstbir_resize_uint8(long input, int inW, int inH, int inStride,
                                          long output, int outW, int outH, int outStride, int channels) {
        ByteBuffer in = MemoryUtil.resolve(input);
        ByteBuffer out = MemoryUtil.resolve(output);
        if (in == null || out == null) return 0;
        int inOff = MemoryUtil.resolveOffset(input);
        int outOff = MemoryUtil.resolveOffset(output);
        int is = inStride != 0 ? inStride : inW * channels;
        int os = outStride != 0 ? outStride : outW * channels;
        for (int y = 0; y < outH; y++) {
            int sy = inH == 0 ? 0 : y * inH / outH;
            for (int x = 0; x < outW; x++) {
                int sx = inW == 0 ? 0 : x * inW / outW;
                for (int c = 0; c < channels; c++) {
                    out.put(outOff + y * os + x * channels + c,
                            in.get(inOff + sy * is + sx * channels + c));
                }
            }
        }
        return 1;
    }
}
