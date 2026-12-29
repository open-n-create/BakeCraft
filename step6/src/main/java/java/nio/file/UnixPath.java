package java.nio.file;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** BakeCraft Path implementation: normalized Unix string, File-backed. */
public final class UnixPath implements Path {
    private final String path; // "" = empty relative path, "/" = root

    public UnixPath(String first, String... more) {
        StringBuilder sb = new StringBuilder(first == null ? "" : first);
        if (more != null) {
            for (String part : more) {
                if (part == null || part.isEmpty()) continue;
                if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '/') sb.append('/');
                sb.append(part);
            }
        }
        this.path = clean(sb.toString());
    }

    private UnixPath(String cleaned, boolean alreadyClean) {
        this.path = cleaned;
    }

    static UnixPath of(String cleaned) { return new UnixPath(cleaned, true); }

    /** Collapse duplicate separators and trailing slash (except root). */
    private static String clean(String p) {
        if (p == null || p.isEmpty()) return "";
        boolean abs = p.startsWith("/");
        String[] raw = p.split("/");
        List<String> parts = new ArrayList<String>();
        for (String part : raw) {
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

    public FileSystem getFileSystem() { return FileSystems.getDefault(); }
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
            throw new IllegalArgumentException("subpath " + beginIndex + ".." + endIndex);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = beginIndex; i < endIndex; i++) {
            if (i > beginIndex) sb.append('/');
            sb.append(n.get(i));
        }
        return of(sb.toString());
    }

    public boolean startsWith(Path other) {
        if (!(other instanceof UnixPath)) return false;
        UnixPath o = (UnixPath) other;
        if (isAbsolute() != o.isAbsolute()) return false;
        List<String> a = names(), b = o.names();
        if (b.size() > a.size()) return false;
        for (int i = 0; i < b.size(); i++) {
            if (!a.get(i).equals(b.get(i))) return false;
        }
        return true;
    }

    public boolean startsWith(String other) { return startsWith(new UnixPath(other)); }

    public boolean endsWith(Path other) {
        if (!(other instanceof UnixPath)) return false;
        UnixPath o = (UnixPath) other;
        if (o.isAbsolute()) return equals(o);
        List<String> a = names(), b = o.names();
        if (b.size() > a.size()) return false;
        for (int i = 0; i < b.size(); i++) {
            if (!a.get(a.size() - b.size() + i).equals(b.get(i))) return false;
        }
        return true;
    }

    public boolean endsWith(String other) { return endsWith(new UnixPath(other)); }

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
        return new UnixPath(path, other.toString());
    }

    public Path resolve(String other) { return resolve(new UnixPath(other)); }

    public Path resolveSibling(Path other) {
        Path parent = getParent();
        return parent == null ? other : parent.resolve(other);
    }

    public Path resolveSibling(String other) {
        return resolveSibling(new UnixPath(other));
    }

    public Path relativize(Path other) {
        UnixPath o = (UnixPath) other;
        if (isAbsolute() != o.isAbsolute()) {
            throw new IllegalArgumentException("cannot relativize " + this + " -> " + other);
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

    public URI toUri() { return toAbsolutePath().toFile().toURI(); }

    public Path toAbsolutePath() {
        if (isAbsolute()) return this;
        String cwd = System.getProperty("user.dir");
        if (cwd == null || cwd.isEmpty()) cwd = "/";
        return new UnixPath(cwd, path);
    }

    public Path toRealPath(LinkOption... options) throws IOException {
        File f = toFile();
        if (!f.exists()) throw new NoSuchFileException(path);
        return new UnixPath(f.getCanonicalPath());
    }

    public File toFile() { return new File(path.isEmpty() ? "." : path); }

    public WatchKey register(WatchService watcher, WatchEvent.Kind<?>[] events,
                             WatchEvent.Modifier... modifiers) throws IOException {
        throw new UnsupportedOperationException("WatchService not implemented in BakeCraft nio.file");
    }

    public WatchKey register(WatchService watcher, WatchEvent.Kind<?>... events)
            throws IOException {
        throw new UnsupportedOperationException("WatchService not implemented in BakeCraft nio.file");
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

    public int compareTo(Path other) { return path.compareTo(other.toString()); }

    public boolean equals(Object other) {
        return other instanceof UnixPath && path.equals(((UnixPath) other).path);
    }

    public int hashCode() { return path.hashCode(); }
    public String toString() { return path; }
}
