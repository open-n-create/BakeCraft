package java.nio.file;

/**
 * BakeCraft java.nio.file implementation: RoboVM's runtime (old
 * Android libcore) has no java.nio.file at all - XR Step 6:
 * NoClassDefFoundError java/nio/file/StandardOpenOption in
 * NativeImage.<clinit> killed title-assets. This is a real, small
 * Unix-path implementation over java.io.File covering the surface
 * vanilla 1.16.5 + its libraries reference, not a stub: options,
 * saves and resource loading stand on it in later steps.
 */
public final class StandardWatchEventKinds {
    private StandardWatchEventKinds() {}
    private static final class KindImpl<T> implements WatchEvent.Kind<T> {
        private final String name; private final Class<T> type;
        KindImpl(String n, Class<T> t) { name = n; type = t; }
        public String name() { return name; }
        public Class<T> type() { return type; }
        public String toString() { return name; }
    }
    public static final WatchEvent.Kind<Object> OVERFLOW =
            new KindImpl<Object>("OVERFLOW", Object.class);
    public static final WatchEvent.Kind<Path> ENTRY_CREATE =
            new KindImpl<Path>("ENTRY_CREATE", Path.class);
    public static final WatchEvent.Kind<Path> ENTRY_DELETE =
            new KindImpl<Path>("ENTRY_DELETE", Path.class);
    public static final WatchEvent.Kind<Path> ENTRY_MODIFY =
            new KindImpl<Path>("ENTRY_MODIFY", Path.class);
}
