package java.nio.file;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.attribute.GroupPrincipal;
import java.nio.file.attribute.UserPrincipal;
import java.nio.file.attribute.UserPrincipalLookupService;
import java.nio.file.spi.FileSystemProvider;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * BakeCraft read-only jar/zip FileSystem (RoboVM has no zipfs).
 *
 * XR Step 7: VanillaPackResources.<clinit> opens
 * FileSystems.newFileSystem(jar:file:.../bakecraft-shimmed.jar!/
 * assets/.mcassetsroot) and our shim threw
 * UnsupportedOperationException, killing step7-resources and
 * cascading into textures (null resource manager) and font.
 * Desktop has real zipfs, which is why pre-flight was green.
 *
 * Backed by java.util.zip.ZipFile over the jar file RoboVM ships in
 * the app bundle (lib/bakecraft-shimmed.jar). Directory entries are
 * usually absent from our fat jar (ZipOutputStream writes files
 * only), so directories are derived from entry name prefixes.
 * Paths are absolute inside the jar: "/" is the root.
 */
public final class JarFileSystem extends FileSystem {
    final File jarFile;
    private final ZipFile zip;
    private final Map<String, ZipEntry> entries =
            new HashMap<String, ZipEntry>();
    private final Set<String> dirs = new HashSet<String>();
    private boolean open = true;

    JarFileSystem(File jarFile) throws IOException {
        this.jarFile = jarFile;
        this.zip = new ZipFile(jarFile);
        dirs.add("");
        Enumeration<? extends ZipEntry> en = zip.entries();
        while (en.hasMoreElements()) {
            ZipEntry entry = en.nextElement();
            String name = entry.getName();
            while (name.startsWith("/")) name = name.substring(1);
            if (name.isEmpty()) continue;
            if (entry.isDirectory()) {
                dirs.add(stripTrailingSlash(name));
            } else {
                entries.put(name, entry);
            }
            // Every prefix of an entry name is a directory.
            int slash = name.indexOf('/');
            while (slash >= 0) {
                dirs.add(name.substring(0, slash));
                slash = name.indexOf('/', slash + 1);
            }
        }
    }

    private static String stripTrailingSlash(String name) {
        while (name.endsWith("/")) name = name.substring(0, name.length() - 1);
        return name;
    }

    /** JarPath string ("/a/b", "/" root, "" empty) -> entry name. */
    static String entryName(String path) {
        String name = path == null ? "" : path;
        while (name.startsWith("/")) name = name.substring(1);
        return stripTrailingSlash(name);
    }

    boolean existsEntry(String path) {
        String name = entryName(path);
        return entries.containsKey(name) || dirs.contains(name);
    }

    boolean isDirectoryEntry(String path) {
        return dirs.contains(entryName(path));
    }

    boolean isFileEntry(String path) {
        return entries.containsKey(entryName(path));
    }

    InputStream openEntry(String path) throws IOException {
        ZipEntry entry = entries.get(entryName(path));
        if (entry == null) throw new NoSuchFileException(path);
        return zip.getInputStream(entry);
    }

    long entrySize(String path) throws IOException {
        ZipEntry entry = entries.get(entryName(path));
        if (entry == null) throw new NoSuchFileException(path);
        long size = entry.getSize();
        return size < 0 ? 0L : size;
    }

    long entryTime(String path) throws IOException {
        String name = entryName(path);
        ZipEntry entry = entries.get(name);
        if (entry != null) return entry.getTime();
        if (dirs.contains(name)) return jarFile.lastModified();
        throw new NoSuchFileException(path);
    }

    /** Immediate child names (not paths) of a directory entry. */
    List<String> childNames(String path) throws IOException {
        String name = entryName(path);
        if (!dirs.contains(name)) {
            if (entries.containsKey(name)) {
                throw new NotDirectoryException(path);
            }
            throw new NoSuchFileException(path);
        }
        String prefix = name.isEmpty() ? "" : name + "/";
        Set<String> seen = new HashSet<String>();
        List<String> out = new ArrayList<String>();
        for (String entry : entries.keySet()) {
            if (!entry.startsWith(prefix)) continue;
            String rest = entry.substring(prefix.length());
            int slash = rest.indexOf('/');
            String child = slash >= 0 ? rest.substring(0, slash) : rest;
            if (!child.isEmpty() && seen.add(child)) out.add(child);
        }
        for (String dir : dirs) {
            if (dir.isEmpty() || !dir.startsWith(prefix)) continue;
            String rest = dir.substring(prefix.length());
            if (rest.isEmpty() || rest.indexOf('/') >= 0) continue;
            if (seen.add(rest)) out.add(rest);
        }
        Collections.sort(out);
        return out;
    }

    public FileSystemProvider provider() { return null; }

    public void close() throws IOException {
        if (!open) return;
        open = false;
        FileSystems.forgetJar(this);
        zip.close();
    }

    public boolean isOpen() { return open; }
    public boolean isReadOnly() { return true; }
    public String getSeparator() { return "/"; }

    public Iterable<Path> getRootDirectories() {
        List<Path> roots = new ArrayList<Path>();
        roots.add(new JarPath(this, "/"));
        return roots;
    }

    public Iterable<FileStore> getFileStores() {
        return Collections.emptyList();
    }

    public Set<String> supportedFileAttributeViews() {
        Set<String> views = new HashSet<String>();
        views.add("basic");
        return views;
    }

    public Path getPath(String first, String... more) {
        StringBuilder sb = new StringBuilder(first == null ? "" : first);
        if (more != null) {
            for (String part : more) {
                if (part == null || part.isEmpty()) continue;
                if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '/') {
                    sb.append('/');
                }
                sb.append(part);
            }
        }
        return new JarPath(this, sb.toString());
    }

    public PathMatcher getPathMatcher(String syntaxAndPattern) {
        final String pattern = syntaxAndPattern.startsWith("glob:")
                ? syntaxAndPattern.substring(5) : syntaxAndPattern;
        return new PathMatcher() {
            public boolean matches(Path path) {
                return Files.globMatches(pattern, path.toString());
            }
        };
    }

    public UserPrincipalLookupService getUserPrincipalLookupService() {
        return new UserPrincipalLookupService() {
            public UserPrincipal lookupPrincipalByName(final String name) {
                return new UserPrincipal() {
                    public String getName() { return name; }
                };
            }
            public GroupPrincipal lookupPrincipalByGroupName(
                    final String group) {
                return new GroupPrincipal() {
                    public String getName() { return group; }
                };
            }
        };
    }

    public WatchService newWatchService() throws IOException {
        throw new UnsupportedOperationException(
                "WatchService not implemented in BakeCraft jar file system");
    }
}
