package org.lwjgl.stb;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import bakecraft.shim.PngDecoder;
import org.lwjgl.system.MemoryUtil;
/**
 * BakeCraft shim: stb_image over the pure-Java PNG decoder.
 * Vanilla textures are PNG; JPEG/other stb formats are not decoded.
 */
public final class STBImage {
    private STBImage() {}
    private static String failure = "";
    public static ByteBuffer stbi_load_from_memory(ByteBuffer buffer, IntBuffer x, IntBuffer y,
                                                   IntBuffer channelsInFile, int desiredChannels) {
        try {
            // Vanilla TextureUtil.readResource returns the buffer with
            // position at end-of-data (no flip); LWJGL stb reads from
            // the buffer start. Treat [0, position) as the image when
            // position > 0, else the remaining bytes.
            ByteBuffer d = buffer.duplicate();
            byte[] data;
            if (d.position() > 0) {
                data = new byte[d.position()];
                d.position(0);
                d.get(data);
            } else {
                data = new byte[d.remaining()];
                d.get(data);
            }
            PngDecoder.Image img = PngDecoder.decode(data);
            if (x != null && x.remaining() > 0) x.put(x.position(), img.width);
            if (y != null && y.remaining() > 0) y.put(y.position(), img.height);
            if (channelsInFile != null && channelsInFile.remaining() > 0)
                channelsInFile.put(channelsInFile.position(), 4);
            ByteBuffer out = MemoryUtil.memAlloc(img.rgba.length);
            out.put(img.rgba);
            out.flip();
            failure = "";
            return out;
        } catch (Exception e) {
            failure = String.valueOf(e.getMessage());
            return null;
        }
    }
    // NativeImage.read(InputStream) path (TextureAtlas sprite
    // loading during resource reload): pull the whole stream
    // through the callback, then decode as from-memory.
    public static ByteBuffer stbi_load_from_callbacks(
            STBIReadCallbackI callback, long user,
            IntBuffer x, IntBuffer y, IntBuffer channelsInFile,
            int desiredChannels) {
        java.io.ByteArrayOutputStream bos =
                new java.io.ByteArrayOutputStream();
        ByteBuffer chunk = MemoryUtil.memAlloc(8192);
        long address = MemoryUtil.memAddress(chunk);
        int read;
        while ((read = callback.invoke(user, address, 8192)) > 0) {
            ByteBuffer d = chunk.duplicate();
            d.position(0);
            d.limit(read);
            byte[] bytes = new byte[read];
            d.get(bytes);
            bos.write(bytes, 0, read);
        }
        ByteBuffer data = ByteBuffer.wrap(bos.toByteArray());
        return stbi_load_from_memory(data, x, y, channelsInFile,
                desiredChannels);
    }
    public static ByteBuffer stbi_load_from_callbacks(
            STBIIOCallbacks callbacks, long user,
            IntBuffer x, IntBuffer y, IntBuffer channelsInFile,
            int desiredChannels) {
        return stbi_load_from_callbacks(callbacks.readCallback, user,
                x, y, channelsInFile, desiredChannels);
    }
    // PngInfo: dimensions only. Parse the PNG IHDR header instead
    // of decoding the whole sprite (atlas stitching asks info for
    // every sprite; full decode each time OOMed/slowed reload).
    public static boolean stbi_info_from_callbacks(
            STBIIOCallbacks callbacks, long user,
            IntBuffer x, IntBuffer y, IntBuffer channelsInFile) {
        java.io.ByteArrayOutputStream bos =
                new java.io.ByteArrayOutputStream();
        ByteBuffer chunk = MemoryUtil.memAlloc(8192);
        long address = MemoryUtil.memAddress(chunk);
        int read;
        while (bos.size() < 33
                && (read = callbacks.readCallback.invoke(
                        user, address, 8192)) > 0) {
            ByteBuffer d = chunk.duplicate();
            d.position(0);
            d.limit(read);
            byte[] bytes = new byte[read];
            d.get(bytes);
            bos.write(bytes, 0, read);
        }
        byte[] head = bos.toByteArray();
        if (head.length < 29 || (head[0] & 0xFF) != 0x89
                || head[1] != 'P' || head[2] != 'N' || head[3] != 'G') {
            failure = "not a PNG";
            return false;
        }
        int w = ((head[16] & 0xFF) << 24) | ((head[17] & 0xFF) << 16)
                | ((head[18] & 0xFF) << 8) | (head[19] & 0xFF);
        int h = ((head[20] & 0xFF) << 24) | ((head[21] & 0xFF) << 16)
                | ((head[22] & 0xFF) << 8) | (head[23] & 0xFF);
        int colorType = head[25] & 0xFF;
        int channels = colorType == 6 ? 4 : colorType == 2 ? 3
                : colorType == 4 ? 2 : 1;
        if (x != null && x.remaining() > 0) x.put(x.position(), w);
        if (y != null && y.remaining() > 0) y.put(y.position(), h);
        if (channelsInFile != null && channelsInFile.remaining() > 0)
            channelsInFile.put(channelsInFile.position(), channels);
        failure = "";
        return true;
    }
    public static String stbi_failure_reason() { return failure; }
    public static void stbi_image_free(ByteBuffer image) { MemoryUtil.memFree(image); }
    public static void nstbi_image_free(long image) { MemoryUtil.nmemFree(image); }
    public static void stbi_set_flip_vertically_on_load(boolean flip) {}
}
