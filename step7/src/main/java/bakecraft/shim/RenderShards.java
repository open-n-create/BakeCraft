package bakecraft.shim;

import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * RenderStateShard setup replacements that do not dereference
 * Minecraft.getInstance().
 *
 * Vanilla shards assume a fully constructed Minecraft:
 *  - TextureStateShard setup binds through
 *    Minecraft.getInstance().getTextureManager()
 *  - Lightmap/Overlay shards go through
 *    Minecraft.getInstance().gameRenderer
 *  - OutputStateShard MAIN_TARGET (and the level-renderer targets)
 *    bind through Minecraft.getInstance().getMainRenderTarget() /
 *    .levelRenderer
 * BakeCraft renders the title path before Minecraft.<init> completes
 * (and the constructor stops partway on device), so instance fields
 * like textureManager/gameRenderer/mainRenderTarget are still null.
 * Font.drawShadow -> RenderType.text endBatch -> shard setup then
 * NPEs every frame, leaves the Tesselator BufferBuilder building,
 * and the next frame's draws inherit the poisoned state (Step 7
 * round 5 XR: no text, glitchy panorama/logo, ERROR NPE).
 *
 * The build-time RewriteVisitor points those shard lambdas here:
 * texture binds go through the TextureManager Step7Sections built
 * (which owns the font atlas), lightmap/overlay are no-ops (the FF
 * GLES emulation ignores lightmap UVs), and output targets bind the
 * GLKView default framebuffer through the GL30 shim's 0-translation.
 */
public final class RenderShards {
    private RenderShards() {}

    private static TextureManager textureManager;

    public static void registerTextureManager(TextureManager manager) {
        textureManager = manager;
    }

    public static void setupTexture(ResourceLocation location,
                                    boolean blur, boolean mipmap) {
        // FF shim samples unit 0 only.
        org.lwjgl.opengl.GL13.glActiveTexture(
                org.lwjgl.opengl.GL11.GL_TEXTURE0);
        RenderSystem.enableTexture();
        if (textureManager != null && location != null) {
            textureManager.bind(location);
        } else {
            RenderSystem.bindTexture(0);
        }
        int minFilter = mipmap
                ? (blur ? GL11.GL_LINEAR_MIPMAP_LINEAR
                        : GL11.GL_NEAREST_MIPMAP_LINEAR)
                : (blur ? GL11.GL_LINEAR : GL11.GL_NEAREST);
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D,
                GL11.GL_TEXTURE_MIN_FILTER, minFilter);
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D,
                GL11.GL_TEXTURE_MAG_FILTER,
                blur ? GL11.GL_LINEAR : GL11.GL_NEAREST);
    }

    public static void bindMainTarget() {
        // Round 67: in-world, output shards must bind the real
        // main target like vanilla (level+HUD render there, then
        // blitToScreen presents). Binding default here sent chunk
        // layers to screen while Gui blits went to the main
        // target, so HUD never presented. Before join (title
        // path, instance/target/level null) keep default FBO.
        try {
            net.minecraft.client.Minecraft mc =
                    net.minecraft.client.Minecraft.getInstance();
            if (mc != null && mc.level != null
                    && mc.player != null
                    && mc.getMainRenderTarget() != null) {
                mc.getMainRenderTarget().bindWrite(false);
                return;
            }
        } catch (Throwable ignored) {}
        // GL30 shim translates framebuffer 0 to the captured GLKView
        // default FBO (desktop semantics vanilla assumes).
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
    }
}
