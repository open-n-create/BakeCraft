package bakecraft.shim;

import java.io.ByteArrayOutputStream;
import java.util.zip.Inflater;

/**
 * BakeCraft Step 6: minimal pure-Java PNG decoder standing in for
 * stb_image (no native code AOT). Handles the PNGs Minecraft ships:
 * color types 0/2/3/4/6, bit depth 8/16, palette + tRNS, all five
 * row filters, non-interlaced. Output is always RGBA8.
 */
public final class PngDecoder {
    private PngDecoder() {}
    public static class Image {
        public int width, height;
        public byte[] rgba;
    }
    public static Image decode(byte[] data) throws Exception {
        if (data.length < 8 || (data[0] & 0xFF) != 0x89 || data[1] != 'P')
            throw new Exception("not a PNG");
        int width = 0, height = 0, bitDepth = 8, colorType = 6, interlace = 0;
        byte[] palette = null, trns = null;
        ByteArrayOutputStream idat = new ByteArrayOutputStream();
        int pos = 8;
        while (pos + 8 <= data.length) {
            int len = readInt(data, pos);
            String type = new String(data, pos + 4, 4, "ASCII");
            int start = pos + 8;
            if (type.equals("IHDR")) {
                width = readInt(data, start);
                height = readInt(data, start + 4);
                bitDepth = data[start + 8] & 0xFF;
                colorType = data[start + 9] & 0xFF;
                interlace = data[start + 12] & 0xFF;
            } else if (type.equals("PLTE")) {
                palette = new byte[len];
                System.arraycopy(data, start, palette, 0, len);
            } else if (type.equals("tRNS")) {
                trns = new byte[len];
                System.arraycopy(data, start, trns, 0, len);
            } else if (type.equals("IDAT")) {
                idat.write(data, start, len);
            } else if (type.equals("IEND")) {
                break;
            }
            pos = start + len + 4;
        }
        if (width <= 0 || height <= 0) throw new Exception("PNG missing IHDR");
        if (interlace != 0) throw new Exception("interlaced PNG not supported by BakeCraft decoder");
        int channels = colorType == 0 ? 1 : colorType == 2 ? 3 : colorType == 3 ? 1
                     : colorType == 4 ? 2 : 4;
        int bytesPerPixel = Math.max(1, channels * bitDepth / 8);
        int rowBytes = (width * channels * bitDepth + 7) / 8;
        byte[] raw = inflate(idat.toByteArray(), (rowBytes + 1) * height);
        byte[] rows = unfilter(raw, width, height, rowBytes, bytesPerPixel);
        Image img = new Image();
        img.width = width; img.height = height;
        img.rgba = new byte[width * height * 4];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int o = (y * width + x) * 4;
                int r = 0, g = 0, b = 0, a = 255;
                if (colorType == 3) {
                    int idx = sample(rows, y, x, rowBytes, bitDepth, 0) & 0xFF;
                    if (palette != null && idx * 3 + 2 < palette.length) {
                        r = palette[idx * 3] & 0xFF;
                        g = palette[idx * 3 + 1] & 0xFF;
                        b = palette[idx * 3 + 2] & 0xFF;
                    }
                    if (trns != null && idx < trns.length) a = trns[idx] & 0xFF;
                } else if (colorType == 0) {
                    r = g = b = sample8(rows, y, x, rowBytes, bitDepth, channels, 0);
                } else if (colorType == 4) {
                    r = g = b = sample8(rows, y, x, rowBytes, bitDepth, channels, 0);
                    a = sample8(rows, y, x, rowBytes, bitDepth, channels, 1);
                } else {
                    r = sample8(rows, y, x, rowBytes, bitDepth, channels, 0);
                    g = sample8(rows, y, x, rowBytes, bitDepth, channels, 1);
                    b = sample8(rows, y, x, rowBytes, bitDepth, channels, 2);
                    if (channels == 4) a = sample8(rows, y, x, rowBytes, bitDepth, channels, 3);
                }
                img.rgba[o] = (byte) r; img.rgba[o + 1] = (byte) g;
                img.rgba[o + 2] = (byte) b; img.rgba[o + 3] = (byte) a;
            }
        }
        return img;
    }
    private static int sample(byte[] rows, int y, int x, int rowBytes, int bitDepth, int ch) {
        if (bitDepth == 8) return rows[y * rowBytes + x] & 0xFF;
        if (bitDepth < 8) {
            int bitPos = x * bitDepth;
            int byteVal = rows[y * rowBytes + bitPos / 8] & 0xFF;
            int shift = 8 - bitDepth - (bitPos % 8);
            return (byteVal >> shift) & ((1 << bitDepth) - 1);
        }
        return rows[y * rowBytes + x * 2] & 0xFF;
    }
    private static int sample8(byte[] rows, int y, int x, int rowBytes, int bitDepth, int channels, int ch) {
        if (bitDepth == 16) return rows[y * rowBytes + (x * channels + ch) * 2] & 0xFF;
        if (bitDepth == 8) return rows[y * rowBytes + x * channels + ch] & 0xFF;
        int v = sample(rows, y, x, rowBytes, bitDepth, ch);
        int max = (1 << bitDepth) - 1;
        return max == 0 ? 0 : v * 255 / max;
    }
    private static int readInt(byte[] d, int o) {
        return ((d[o] & 0xFF) << 24) | ((d[o + 1] & 0xFF) << 16)
             | ((d[o + 2] & 0xFF) << 8) | (d[o + 3] & 0xFF);
    }
    private static byte[] inflate(byte[] data, int expected) throws Exception {
        Inflater inf = new Inflater();
        inf.setInput(data);
        byte[] out = new byte[expected];
        int n = inf.inflate(out);
        inf.end();
        if (n < expected) {
            byte[] trimmed = new byte[n];
            System.arraycopy(out, 0, trimmed, 0, n);
            return trimmed;
        }
        return out;
    }
    private static byte[] unfilter(byte[] raw, int width, int height, int rowBytes, int bpp) {
        byte[] out = new byte[rowBytes * height];
        for (int y = 0; y < height; y++) {
            int filter = raw[y * (rowBytes + 1)] & 0xFF;
            int src = y * (rowBytes + 1) + 1;
            int dst = y * rowBytes;
            for (int x = 0; x < rowBytes; x++) {
                int cur = raw[src + x] & 0xFF;
                int left = x >= bpp ? out[dst + x - bpp] & 0xFF : 0;
                int up = y > 0 ? out[dst - rowBytes + x] & 0xFF : 0;
                int upLeft = (y > 0 && x >= bpp) ? out[dst - rowBytes + x - bpp] & 0xFF : 0;
                int v;
                switch (filter) {
                    case 1: v = cur + left; break;
                    case 2: v = cur + up; break;
                    case 3: v = cur + (left + up) / 2; break;
                    case 4: v = cur + paeth(left, up, upLeft); break;
                    default: v = cur; break;
                }
                out[dst + x] = (byte) v;
            }
        }
        return out;
    }
    private static int paeth(int a, int b, int c) {
        int p = a + b - c;
        int pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c);
        if (pa <= pb && pa <= pc) return a;
        if (pb <= pc) return b;
        return c;
    }
}
