package java.nio.file;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Path inside a JarFileSystem. Same normalized-string semantics as
 * UnixPath, bound to its jar. toFile() throws, exactly like real
 * zipfs; Files dispatches JarPath operations to the zip instead.
 */
public final class JarPath implements Path {
    final JarFileSystem fs;
    private final String path; // "" empty relative, "/" root, "/a/b"

    JarPath(JarFileSystem fs, String raw) {
        this.fs = fs;
        this.path = clean(raw);
    }

    private JarPath(JarFileSystem fs, String cleaned, boolean alreadyClean) {
        this.fs = fs;
        this.path = cleaned;
    }

    private JarPath of(String cleaned) {
        return new JarPath(fs, cleaned, true);
    }

    private static String clean(String p) {
        if (p == null || p.isEmpty()) return "";
        boolean abs = p.startsWith("/");
        List<String> parts = new ArrayList<String>();
        for (String part : p.split("/")) {
            if (!part.isEmpty()) parts.add(part);
        }
        StringBuilder sb = new StringBuilder();
        if (abs) sb.append('/');
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) sb.append('/');
            sb.append(parts.get(i));
        }
        return sb.toString();
    }

    private List<String> names() {
        List<String> out = new ArrayList<String>();
        if (path.isEmpty() || path.equals("/")) return out;
        for (String part : path.split("/")) {
            if (!part.isEmpty()) out.add(part);
        }
        return out;
    }

    boolean exists() { return fs.existsEntry(path); }
    boolean isDirectory() { return fs.isDirectoryEntry(path); }
    boolean isRegularFile() { return fs.isFileEntry(path); }

    public FileSystem getFileSystem() { return fs; }
    public boolean isAbsolute() { return path.startsWith("/"); }
    public Path getRoot() { return isAbsolute() ? of("/") : null; }

    public Path getFileName() {
        List<String> n = names();
        return n.isEmpty() ? null : of(n.get(n.size() - 1));
    }

    public Path getParent() {
        List<String> n = names();
        if (n.isEmpty()) return null;
        if (n.size() == 1) return isAbsolute() ? of("/") : null;
        StringBuilder sb = new StringBuilder();
        if (isAbsolute()) sb.append('/');
        for (int i = 0; i < n.size() - 1; i++) {
            if (i > 0) sb.append('/');
            sb.append(n.get(i));
        }
        return of(sb.toString());
    }

    public int getNameCount() { return names().size(); }

    public Path getName(int index) {
        List<String> n = names();
        if (index < 0 || index >= n.size()) {
            throw new IllegalArgumentException("name index " + index);
        }
        return of(n.get(index));
    }

    public Path subpath(int beginIndex, int endIndex) {
        List<String> n = names();
        if (beginIndex < 0 || endIndex > n.size() || beginIndex >= endIndex) {
            throw new IllegalArgumentException(
                    "subpath " + beginIndex + ".." + endIndex);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = beginIndex; i < endIndex; i++) {
            if (i > beginIndex) sb.append('/');
            sb.append(n.get(i));
        }
        return of(sb.toString());
    }

    public boolean startsWith(Path other) {
        if (!(other instanceof JarPath)) return false;
        JarPath o = (JarPath) other;
        if (fs != o.fs || isAbsolute() != o.isAbsolute()) return false;
        List<String> a = names(), b = o.names();
        if (b.size() > a.size()) return false;
        for (int i = 0; i < b.size(); i++) {
            if (!a.get(i).equals(b.get(i))) return false;
        }
        return true;
    }

    public boolean startsWith(String other) {
        return startsWith(new JarPath(fs, other));
    }

    public boolean endsWith(Path other) {
        if (!(other instanceof JarPath)) return false;
        JarPath o = (JarPath) other;
        if (o.isAbsolute()) return equals(o);
        List<String> a = names(), b = o.names();
        if (b.size() > a.size()) return false;
        for (int i = 0; i < b.size(); i++) {
            if (!a.get(a.size() - b.size() + i).equals(b.get(i))) return false;
        }
        return true;
    }

    public boolean endsWith(String other) {
        return endsWith(new JarPath(fs, other));
    }

    public Path normalize() {
        List<String> out = new ArrayList<String>();
        for (String part : names()) {
            if (part.equals(".")) continue;
            if (part.equals("..")) {
                if (!out.isEmpty() && !out.get(out.size() - 1).equals("..")) {
                    out.remove(out.size() - 1);
                } else if (!isAbsolute()) {
                    out.add(part);
                }
            } else {
                out.add(part);
            }
        }
        StringBuilder sb = new StringBuilder();
        if (isAbsolute()) sb.append('/');
        for (int i = 0; i < out.size(); i++) {
            if (i > 0) sb.append('/');
            sb.append(out.get(i));
        }
        return of(sb.toString());
    }

    public Path resolve(Path other) {
        if (other.isAbsolute()) return other;
        if (other.toString().isEmpty()) return this;
        if (path.isEmpty()) return other;
        return new JarPath(fs, path + "/" + other.toString());
    }

    public Path resolve(String other) {
        return resolve(new JarPath(fs, other));
    }

    public Path resolveSibling(Path other) {
        Path parent = getParent();
        return parent == null ? other : parent.resolve(other);
    }

    public Path resolveSibling(String other) {
        return resolveSibling(new JarPath(fs, other));
    }

    public Path relativize(Path other) {
        JarPath o = (JarPath) other;
        if (isAbsolute() != o.isAbsolute()) {
            throw new IllegalArgumentException(
                    "cannot relativize " + this + " -> " + other);
        }
        List<String> a = names(), b = o.names();
        int common = 0;
        while (common < a.size() && common < b.size()
                && a.get(common).equals(b.get(common))) common++;
        StringBuilder sb = new StringBuilder();
        for (int i = common; i < a.size(); i++) {
            if (sb.length() > 0) sb.append('/');
            sb.append("..");
        }
        for (int i = common; i < b.size(); i++) {
            if (sb.length() > 0) sb.append('/');
            sb.append(b.get(i));
        }
        return of(sb.toString());
    }

    public URI toUri() {
        try {
            String inner = fs.jarFile.toURI().toString();
            String p = isAbsolute() ? path : "/" + path;
            return new URI("jar:" + inner + "!" + p);
        } catch (Exception e) {
            throw new IllegalStateException("jar URI for " + path, e);
        }
    }

    public Path toAbsolutePath() {
        if (isAbsolute()) return this;
        return new JarPath(fs, "/" + path);
    }

    public Path toRealPath(LinkOption... options) throws IOException {
        if (!exists()) throw new NoSuchFileException(path);
        return toAbsolutePath().normalize();
    }

    public File toFile() {
        throw new UnsupportedOperationException(
                "jar path has no File: " + path);
    }

    public WatchKey register(WatchService watcher,
                             WatchEvent.Kind<?>[] events,
                             WatchEvent.Modifier... modifiers)
            throws IOException {
        throw new UnsupportedOperationException(
                "WatchService not implemented in BakeCraft jar file system");
    }

    public WatchKey register(WatchService watcher,
                             WatchEvent.Kind<?>... events)
            throws IOException {
        throw new UnsupportedOperationException(
                "WatchService not implemented in BakeCraft jar file system");
    }

    public Iterator<Path> iterator() {
        final List<String> n = names();
        return new Iterator<Path>() {
            private int i;
            public boolean hasNext() { return i < n.size(); }
            public Path next() { return of(n.get(i++)); }
            public void remove() { throw new UnsupportedOperationException(); }
        };
    }

    public int compareTo(Path other) {
        return path.compareTo(other.toString());
    }

    public boolean equals(Object other) {
        return other instanceof JarPath
                && fs == ((JarPath) other).fs
                && path.equals(((JarPath) other).path);
    }

    public int hashCode() { return path.hashCode(); }
    public String toString() { return path; }
}
