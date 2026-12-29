package java.nio.file.attribute;

/** BakeCraft java.nio.file implementation (RoboVM has none; see Path). */
import java.util.concurrent.TimeUnit;
public final class FileTime implements Comparable<FileTime> {
    private final long millis;
    private FileTime(long m) { millis = m; }
    public static FileTime fromMillis(long value) { return new FileTime(value); }
    public static FileTime from(long value, TimeUnit unit) {
        return new FileTime(unit.toMillis(value));
    }
    public long toMillis() { return millis; }
    public long to(TimeUnit unit) { return unit.convert(millis, TimeUnit.MILLISECONDS); }
    public int compareTo(FileTime other) {
        return millis < other.millis ? -1 : (millis == other.millis ? 0 : 1);
    }
    public boolean equals(Object o) {
        return o instanceof FileTime && millis == ((FileTime) o).millis;
    }
    public int hashCode() { return (int) (millis ^ (millis >>> 32)); }
    public String toString() { return String.valueOf(millis); }
}
