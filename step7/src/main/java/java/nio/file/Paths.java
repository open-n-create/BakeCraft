package java.nio.file;

import java.io.IOException;
import java.net.URI;

/** BakeCraft java.nio.file implementation (RoboVM has none; see Path). */
public final class Paths {
    private Paths() {}

    public static Path get(String first, String... more) {
        return new UnixPath(first, more);
    }

    public static Path get(URI uri) {
        if ("file".equals(uri.getScheme())) {
            return new UnixPath(uri.getPath());
        }
        if ("jar".equals(uri.getScheme())) {
            try {
                JarFileSystem fs = FileSystems.openJar(
                        FileSystems.jarFileOf(uri));
                return fs.getPath(FileSystems.jarEntryOf(uri));
            } catch (IOException e) {
                throw new IllegalArgumentException(
                        "cannot open jar URI: " + uri, e);
            }
        }
        throw new IllegalArgumentException("URI scheme not file/jar: " + uri);
    }
}
