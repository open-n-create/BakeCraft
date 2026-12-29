package org.lwjgl.system;

import java.nio.*;
import java.util.*;

/**
 * BakeCraft LWJGL shim: org.lwjgl.system.MemoryUtil.
 * There is no off-heap native memory contract on iOS AOT the way LWJGL
 * expects, so allocations are direct ByteBuffers and "addresses" are
 * fake handles: (id << 32) | offset. Every buffer handed out (and every
 * buffer whose address vanilla asks for) is registered, so the GL shim
 * can resolve a vertex-pointer address back to the exact ByteBuffer
 * bytes BufferBuilder wrote. memGet/memPut/memCopy operate through the
 * same registry. This is what makes Blaze3D client arrays work AOT.
 */
public final class MemoryUtil {
    private MemoryUtil() {}
    /** Reflectively read by vanilla DebugMemoryUntracker (ALLOCATOR field). */
    public static class LazyInit {
        public static final MemoryManage.DebugAllocator ALLOCATOR =
                new MemoryManage.DebugAllocator();
    }
    private static final Map<Integer, ByteBuffer> REGISTRY = new HashMap<Integer, ByteBuffer>();
    private static final Map<ByteBuffer, Integer> IDS = new IdentityHashMap<ByteBuffer, Integer>();
    private static int nextId = 1;

    public static synchronized long register(ByteBuffer buf) {
        Integer id = IDS.get(buf);
        if (id == null) {
            id = nextId++;
            IDS.put(buf, id);
            REGISTRY.put(id, buf);
        }
        return ((long) id << 32);
    }
    public static synchronized ByteBuffer resolve(long address) {
        int id = (int) (address >>> 32);
        return REGISTRY.get(id);
    }
    public static int resolveOffset(long address) { return (int) (address & 0xffffffffL); }
    public static synchronized int registrySize() { return REGISTRY.size(); }

    public static ByteBuffer memAlloc(int size) {
        ByteBuffer b = ByteBuffer.allocateDirect(Math.max(1, size)).order(ByteOrder.nativeOrder());
        register(b);
        return b;
    }
    public static ByteBuffer memCalloc(int num, int size) { return memAlloc(num * size); }
    public static FloatBuffer memAllocFloat(int size) { return memAlloc(size * 4).asFloatBuffer(); }
    public static IntBuffer memAllocInt(int size) { return memAlloc(size * 4).asIntBuffer(); }
    public static ByteBuffer memRealloc(ByteBuffer buf, int size) {
        if (buf == null) return memAlloc(size);
        ByteBuffer n = memAlloc(size);
        ByteBuffer src = buf.duplicate(); src.clear();
        int copy = Math.min(src.remaining(), size);
        src.limit(copy);
        n.put(src);
        n.position(Math.min(buf.position(), size));
        n.limit(size);
        return n;
    }
    public static synchronized void memFree(Buffer buf) {
        // Registry must not retain freed buffers: atlas stitching
        // allocs/frees thousands of sprite images and OOMed the
        // desktop reload at 2g heap (round 8).
        if (buf instanceof ByteBuffer) {
            Integer id = IDS.remove((ByteBuffer) buf);
            if (id != null) REGISTRY.remove(id);
        }
    }
    public static long nmemAlloc(long size) { return register(memAlloc((int) size)); }
    public static long nmemCalloc(long num, long size) { return register(memAlloc((int) (num * size))); }
    public static synchronized void nmemFree(long address) {
        ByteBuffer buf = REGISTRY.remove((int) (address >>> 32));
        if (buf != null) IDS.remove(buf);
    }

    public static long memAddress(ByteBuffer buf) { return register(buf) + buf.position(); }
    public static long memAddress(FloatBuffer buf) {
        // FloatBuffer views: register a byte view sharing content is not
        // possible generically; vanilla only asks for the address to pass
        // to glMultMatrixf-style calls which our shim intercepts by buffer.
        ByteBuffer b = memAlloc(buf.remaining() * 4);
        FloatBuffer f = b.asFloatBuffer();
        f.put(buf.duplicate());
        return register(b);
    }
    public static long memAddress(IntBuffer buf) {
        ByteBuffer b = memAlloc(buf.remaining() * 4);
        b.asIntBuffer().put(buf.duplicate());
        return register(b);
    }

    // View of registered memory at address (NativeImage read
    // callback writes stream bytes through this).
    public static ByteBuffer memByteBuffer(long address, int capacity) {
        ByteBuffer b = resolve(address);
        if (b == null) return ByteBuffer.allocate(capacity);
        ByteBuffer d = b.duplicate();
        int o = resolveOffset(address);
        d.position(o);
        d.limit(Math.min(b.capacity(), o + capacity));
        return d.slice();
    }
    public static java.nio.IntBuffer memIntBuffer(long address, int capacity) {
        return memByteBuffer(address, capacity * 4).asIntBuffer();
    }
    public static java.nio.FloatBuffer memFloatBuffer(long address, int capacity) {
        return memByteBuffer(address, capacity * 4).asFloatBuffer();
    }
    public static byte memGetByte(long address) {
        ByteBuffer b = resolve(address);
        return b == null ? 0 : b.get(resolveOffset(address));
    }
    // Little-endian manual assembly: buffer order flag is not reliable
    // for vanilla-allocated buffers on RoboVM (see GL11.readComponent).
    public static int memGetInt(long address) {
        ByteBuffer b = resolve(address);
        if (b == null) return 0;
        int o = resolveOffset(address);
        return (b.get(o) & 0xFF) | ((b.get(o + 1) & 0xFF) << 8)
                | ((b.get(o + 2) & 0xFF) << 16) | ((b.get(o + 3) & 0xFF) << 24);
    }
    public static long memGetLong(long address) {
        ByteBuffer b = resolve(address);
        if (b == null) return 0L;
        int o = resolveOffset(address);
        long lo = memGetInt(address) & 0xffffffffL;
        long hi = memGetInt(address + 4) & 0xffffffffL;
        return lo | (hi << 32);
    }
    public static void memPutInt(long address, int value) {
        ByteBuffer b = resolve(address);
        if (b == null) return;
        int o = resolveOffset(address);
        b.put(o, (byte) value); b.put(o + 1, (byte) (value >>> 8));
        b.put(o + 2, (byte) (value >>> 16)); b.put(o + 3, (byte) (value >>> 24));
    }
    public static void memPutByte(long address, byte value) {
        ByteBuffer b = resolve(address);
        if (b != null) b.put(resolveOffset(address), value);
    }
    public static void memCopy(long src, long dst, long bytes) {
        ByteBuffer s = resolve(src), d = resolve(dst);
        if (s == null || d == null) return;
        int so = resolveOffset(src), dOff = resolveOffset(dst);
        for (long i = 0; i < bytes; i++) d.put(dOff + (int) i, s.get(so + (int) i));
    }
    public static void memSet(long address, int value, long bytes) {
        ByteBuffer b = resolve(address);
        if (b == null) return;
        int o = resolveOffset(address);
        for (long i = 0; i < bytes; i++) b.put(o + (int) i, (byte) value);
    }
    public static String memUTF8(long address) {
        ByteBuffer b = resolve(address);
        if (b == null) return "";
        int o = resolveOffset(address);
        StringBuilder sb = new StringBuilder();
        while (o < b.capacity() && b.get(o) != 0) sb.append((char) (b.get(o++) & 0xFF));
        return sb.toString();
    }
    public static String memASCII(ByteBuffer buf, int length) {
        StringBuilder sb = new StringBuilder();
        ByteBuffer d = buf.duplicate();
        for (int i = 0; i < length && d.hasRemaining(); i++) sb.append((char) (d.get() & 0xFF));
        return sb.toString();
    }
    public static String memUTF8(ByteBuffer buf) { return memASCII(buf, buf.remaining()); }
    public static ByteBuffer memUTF8(CharSequence s) {
        byte[] bytes = s.toString().getBytes(java.nio.charset.Charset.forName("UTF-8"));
        ByteBuffer b = memAlloc(bytes.length + 1);
        b.put(bytes); b.put((byte) 0); b.flip();
        return b;
    }
    public static ByteBuffer memASCII(CharSequence s) { return memUTF8(s); }
}
