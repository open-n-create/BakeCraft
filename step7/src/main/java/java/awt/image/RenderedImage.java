package java.awt.image;

// Round 80: RoboVM has no java.awt.image. Vanilla only reaches
// this as the ImageIO.write parameter type in
// MinecraftServer.updateStatusIcon (server favicon), which
// crashed reloads once a world icon.png existed.
public interface RenderedImage {
    int getWidth();
    int getHeight();
}
