package org.lwjgl;
import java.nio.*;
public final class BufferUtils {
    private BufferUtils(){}
    public static ByteBuffer createByteBuffer(int n){return ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder());}
    public static IntBuffer createIntBuffer(int n){return createByteBuffer(n*4).asIntBuffer();}
    public static FloatBuffer createFloatBuffer(int n){return createByteBuffer(n*4).asFloatBuffer();}
    public static PointerBuffer createPointerBuffer(int n){return new PointerBuffer(n);}
}
