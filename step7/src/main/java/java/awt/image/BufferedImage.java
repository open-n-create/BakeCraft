package java.awt.image;

// Round 80: minimal BufferedImage for the server-status-icon
// path. updateStatusIcon validates 64x64 then re-encodes PNG;
// BakeCraft has no AWT raster, so dimensions are reported and
// pixels are not stored. Favicon ends up empty in singleplayer,
// which nothing reads.
public class BufferedImage implements RenderedImage {
    public static final int TYPE_INT_RGB = 1;
    public static final int TYPE_INT_ARGB = 2;
    public static final int TYPE_INT_ARGB_PRE = 3;
    public static final int TYPE_INT_BGR = 4;
    public static final int TYPE_3BYTE_BGR = 5;
    public static final int TYPE_4BYTE_ABGR = 6;
    public static final int TYPE_4BYTE_ABGR_PRE = 7;
    public static final int TYPE_USHORT_565_RGB = 8;
    public static final int TYPE_USHORT_555_RGB = 9;
    public static final int TYPE_BYTE_GRAY = 10;
    public static final int TYPE_USHORT_GRAY = 11;
    public static final int TYPE_BYTE_BINARY = 12;
    public static final int TYPE_BYTE_INDEXED = 13;
    public static final int TYPE_CUSTOM = 0;

    private final int width;
    private final int height;
    private final int type;

    public BufferedImage(int width, int height, int type) {
        this.width = width;
        this.height = height;
        this.type = type;
    }

    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public int getType() { return type; }
    public int getRGB(int x, int y) { return 0; }
    public void setRGB(int x, int y, int rgb) {}
}
