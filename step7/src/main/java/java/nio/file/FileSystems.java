package java.nio.file;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.attribute.UserPrincipal;
import java.nio.file.attribute.GroupPrincipal;
import java.nio.file.attribute.UserPrincipalLookupService;
import java.nio.file.spi.FileSystemProvider;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** BakeCraft java.nio.file implementation (RoboVM has none; see Path). */
public final class FileSystems {
    private FileSystems() {}

    private static final FileSystem DEFAULT = new FileSystem() {
        public FileSystemProvider provider() { return null; }
        public void close() throws IOException {}
        public boolean isOpen() { return true; }
        public boolean isReadOnly() { return false; }
        public String getSeparator() { return "/"; }
        public Iterable<Path> getRootDirectories() {
            List<Path> roots = new ArrayList<Path>();
            roots.add(UnixPath.of("/"));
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
            return new UnixPath(first, more);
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
                public GroupPrincipal lookupPrincipalByGroupName(final String group) {
                    return new GroupPrincipal() {
                        public String getName() { return group; }
                    };
                }
            };
        }
        public WatchService newWatchService() throws IOException {
            throw new UnsupportedOperationException(
                    "WatchService not implemented in BakeCraft nio.file");
        }
    };

    public static FileSystem getDefault() { return DEFAULT; }

    // Open jar file systems by canonical jar path. VanillaPackResources
    // .<clinit> opens the fat jar once; returning the cached instance
    // (instead of zipfs FileSystemAlreadyExistsException) keeps a
    // second opener working.
    private static final Map<String, JarFileSystem> JARS =
            new HashMap<String, JarFileSystem>();

    static synchronized void forgetJar(JarFileSystem fs) {
        JARS.values().remove(fs);
    }

    static synchronized JarFileSystem openJar(File jarFile)
            throws IOException {
        String key = jarFile.getCanonicalPath();
        JarFileSystem existing = JARS.get(key);
        if (existing != null && existing.isOpen()) return existing;
        JarFileSystem fs = new JarFileSystem(jarFile);
        JARS.put(key, fs);
        return fs;
    }

    /** jar:file:/path/to.jar!/entry -> the jar File. */
    static File jarFileOf(URI uri) throws IOException {
        String text = uri.toString();
        if (!text.startsWith("jar:")) {
            throw new IllegalArgumentException("not a jar URI: " + uri);
        }
        String inner = text.substring(4);
        int bang = inner.indexOf("!/");
        if (bang >= 0) inner = inner.substring(0, bang);
        else if (inner.endsWith("!")) {
            inner = inner.substring(0, inner.length() - 1);
        }
        URI fileUri;
        try {
            fileUri = new URI(inner);
        } catch (Exception e) {
            throw new IOException("bad jar URI: " + uri, e);
        }
        if (!"file".equals(fileUri.getScheme())) {
            throw new UnsupportedOperationException(
                    "jar file system only over file: " + uri);
        }
        return new File(fileUri.getPath());
    }

    /** Entry path inside the jar URI ("/assets/..."), or "/". */
    static String jarEntryOf(URI uri) {
        String text = uri.toString();
        int bang = text.indexOf("!/");
        return bang >= 0 ? text.substring(bang + 1) : "/";
    }

    public static FileSystem getFileSystem(URI uri) {
        if ("file".equals(uri.getScheme())) return DEFAULT;
        if ("jar".equals(uri.getScheme())) {
            try {
                synchronized (FileSystems.class) {
                    JarFileSystem fs = JARS.get(
                            jarFileOf(uri).getCanonicalPath());
                    if (fs != null && fs.isOpen()) return fs;
                }
            } catch (IOException ignored) {
            }
        }
        throw new FileSystemNotFoundException(String.valueOf(uri));
    }

    public static FileSystem newFileSystem(URI uri, Map<String, ?> env)
            throws IOException {
        if ("jar".equals(uri.getScheme())) {
            return openJar(jarFileOf(uri));
        }
        throw new UnsupportedOperationException(
                "newFileSystem not implemented in BakeCraft nio.file: " + uri);
    }

    public static FileSystem newFileSystem(Path path, ClassLoader loader)
            throws IOException {
        // Zip resource packs land here later; read-only jar view is
        // the honest subset (no write-back into the pack).
        return openJar(path.toFile());
    }
}
