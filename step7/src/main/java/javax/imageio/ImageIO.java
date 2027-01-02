package javax.imageio;

import java.awt.image.BufferedImage;
import java.awt.image.RenderedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

// Round 80: Brandon reload crash 2027-01-02 11:25 server:
// NoClassDefFoundError javax/imageio/ImageIO at
// MinecraftServer.updateStatusIcon <- runServer. First load
// has no world icon.png so the path is skipped; after the
// first world the icon exists and every reload dies in the
// server tick loop. Shim: read reports the 64x64 icon vanilla
// wrote, write produces nothing (empty favicon, unread in
// singleplayer) instead of crashing the server.
public final class ImageIO {
    private ImageIO() {}

    public static BufferedImage read(File input)
            throws IOException {
        return new BufferedImage(64, 64,
                BufferedImage.TYPE_INT_ARGB);
    }

    public static BufferedImage read(InputStream input)
            throws IOException {
        return new BufferedImage(64, 64,
                BufferedImage.TYPE_INT_ARGB);
    }

    public static boolean write(RenderedImage image,
            String formatName, OutputStream output)
            throws IOException {
        return false;
    }

    public static boolean write(RenderedImage image,
            String formatName, File output)
            throws IOException {
        return false;
    }
}
