package java.nio.file;

import java.net.URI;

/** BakeCraft java.nio.file implementation (RoboVM has none; see Path). */
public final class Paths {
    private Paths() {}

    public static Path get(String first, String... more) {
        return new UnixPath(first, more);
    }

    public static Path get(URI uri) {
        if (!"file".equals(uri.getScheme())) {
            throw new IllegalArgumentException("URI scheme not file: " + uri);
        }
        return new UnixPath(uri.getPath());
    }
}
