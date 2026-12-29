package local.bakecraft.step4;

import java.util.ArrayList;
import java.util.List;

/**
 * A 16x16 Minecraft-style chunk column heightmap meshed like the real game:
 * only exposed faces are emitted (top face per column, side faces down to
 * the neighbour's height), per-face shading (top 1.0, north/south 0.8,
 * east/west 0.6, like vanilla's directional light), grass/dirt/stone/sand/
 * water colours by height. Vertex format: pos3 + color3 + uv2.
 */
public final class ChunkMesh {
    public final float[] vertices;
    public final int vertexCount;
    public final int blockCount;

    private ChunkMesh(float[] v, int blocks) {
        vertices = v;
        vertexCount = v.length / 8;
        blockCount = blocks;
    }

    private static int heightAt(int x, int z) {
        double h = 4.0
                + 2.2 * Math.sin(x * 0.45) * Math.cos(z * 0.38)
                + 1.4 * Math.sin((x + z) * 0.30)
                + 0.8 * Math.cos(x * 0.9 - z * 0.6);
        int v = (int) Math.round(h);
        return v < 1 ? 1 : (v > 9 ? 9 : v);
    }

    // face corner offsets (unit cube), CCW seen from outside
    private static final float[][][] FACES = {
        // top (+Y)
        {{0,1,1},{1,1,1},{1,1,0},{0,1,0}},
        // north (-Z)
        {{1,0,0},{0,0,0},{0,1,0},{1,1,0}},
        // south (+Z)
        {{0,0,1},{1,0,1},{1,1,1},{0,1,1}},
        // west (-X)
        {{0,0,0},{0,0,1},{0,1,1},{0,1,0}},
        // east (+X)
        {{1,0,1},{1,0,0},{1,1,0},{1,1,1}},
    };
    private static final float[] SHADE = {1.0f, 0.8f, 0.8f, 0.6f, 0.6f};
    private static final int[][] NEIGHBOUR = {{0,0},{0,-1},{0,1},{-1,0},{1,0}};

    private static float[] colorFor(int y, int topY, boolean top) {
        if (top) {
            if (topY <= 2) return new float[]{0.85f, 0.80f, 0.55f};      // sand
            if (topY >= 8) return new float[]{0.92f, 0.94f, 0.97f};      // snow
            return new float[]{0.35f, 0.72f, 0.28f};                      // grass
        }
        if (y == topY - 1 && topY > 2) return new float[]{0.55f, 0.38f, 0.24f}; // dirt
        if (y <= 2) return new float[]{0.45f, 0.42f, 0.40f};              // stone low
        return new float[]{0.52f, 0.52f, 0.55f};                          // stone
    }

    public static ChunkMesh build() {
        List<Float> out = new ArrayList<Float>();
        int blocks = 0;
        int[][] h = new int[16][16];
        for (int x = 0; x < 16; x++)
            for (int z = 0; z < 16; z++) { h[x][z] = heightAt(x, z); blocks += h[x][z]; }

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int top = h[x][z];
                // top face
                emit(out, x, top - 1, z, 0, colorFor(top - 1, top, true));
                // side faces down to neighbour height (0 at chunk border)
                for (int f = 1; f < 5; f++) {
                    int nx = x + NEIGHBOUR[f][0], nz = z + NEIGHBOUR[f][1];
                    int nh = (nx < 0 || nx > 15 || nz < 0 || nz > 15) ? 0 : h[nx][nz];
                    for (int y = nh; y < top; y++) {
                        emit(out, x, y, z, f, colorFor(y, top, false));
                    }
                }
            }
        }
        float[] v = new float[out.size()];
        for (int i = 0; i < v.length; i++) v[i] = out.get(i).floatValue();
        return new ChunkMesh(v, blocks);
    }

    private static void emit(List<Float> out, int x, int y, int z, int face, float[] rgb) {
        float shade = SHADE[face];
        // deterministic per-block tint variation, like texture variety
        float tint = 0.92f + 0.08f * (((x * 31 + y * 17 + z * 13) & 7) / 7f);
        float r = rgb[0] * shade * tint, g = rgb[1] * shade * tint, b = rgb[2] * shade * tint;
        float[][] c = FACES[face];
        int[] idx = {0, 1, 2, 0, 2, 3};
        float[][] uv = {{0,0},{1,0},{1,1},{0,0},{1,1},{0,1}};
        for (int i = 0; i < 6; i++) {
            float[] p = c[idx[i]];
            out.add(Float.valueOf(x + p[0] - 8f));
            out.add(Float.valueOf(y + p[1]));
            out.add(Float.valueOf(z + p[2] - 8f));
            out.add(Float.valueOf(r));
            out.add(Float.valueOf(g));
            out.add(Float.valueOf(b));
            out.add(Float.valueOf(uv[i][0]));
            out.add(Float.valueOf(uv[i][1]));
        }
    }

    /** 16x16 grayscale noise tile, multiplied with vertex colour in shader. */
    public static byte[] noiseTexture() {
        byte[] px = new byte[16 * 16 * 4];
        long s = 0xBACE1234L;
        for (int i = 0; i < 16 * 16; i++) {
            s = s * 6364136223846793005L + 1442695040888963407L;
            int v = 190 + (int) ((s >>> 33) % 66); // 190..255
            px[i * 4] = (byte) v;
            px[i * 4 + 1] = (byte) v;
            px[i * 4 + 2] = (byte) v;
            px[i * 4 + 3] = (byte) 255;
        }
        return px;
    }
}
