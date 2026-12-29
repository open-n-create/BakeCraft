package org.lwjgl.system;
import java.nio.*;
import org.lwjgl.PointerBuffer;
/** BakeCraft shim: stack allocations are ordinary registered buffers. */
public class MemoryStack implements AutoCloseable {
    private static final MemoryStack INSTANCE = new MemoryStack();
    public static MemoryStack stackPush() { return INSTANCE; }
    public static MemoryStack stackGet() { return INSTANCE; }
    public void close() {}
    public ByteBuffer malloc(int size) { return MemoryUtil.memAlloc(size); }
    public ByteBuffer calloc(int num, int size) { return MemoryUtil.memAlloc(num * size); }
    public IntBuffer mallocInt(int size) { return MemoryUtil.memAllocInt(size); }
    public FloatBuffer mallocFloat(int size) { return MemoryUtil.memAllocFloat(size); }
    public PointerBuffer mallocPointer(int size) { return new PointerBuffer(size); }
    public long nmalloc(int size) { return MemoryUtil.nmemAlloc(size); }
    public ByteBuffer UTF8(CharSequence s) { return MemoryUtil.memUTF8(s); }
    public ByteBuffer ASCII(CharSequence s) { return MemoryUtil.memASCII(s); }
}
