package org.lwjgl.system;
/** BakeCraft shim: DebugMemoryUntracker reflectively looks this up. */
public final class MemoryManage {
    private MemoryManage() {}
    public static class DebugAllocator {
        public static void untrack(long address) {}
    }
}
