package java.nio.file.attribute;

/** BakeCraft java.nio.file implementation (RoboVM has none; see Path). */
public interface FileAttribute<T> {
    String name();
    T value();
}
