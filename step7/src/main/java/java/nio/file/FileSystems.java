package java.nio.file;

import java.io.IOException;
import java.net.URI;
import java.nio.file.attribute.UserPrincipal;
import java.nio.file.attribute.GroupPrincipal;
import java.nio.file.attribute.UserPrincipalLookupService;
import java.nio.file.spi.FileSystemProvider;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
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

    public static FileSystem getFileSystem(URI uri) {
        if ("file".equals(uri.getScheme())) return DEFAULT;
        throw new FileSystemNotFoundException(String.valueOf(uri));
    }

    public static FileSystem newFileSystem(URI uri, Map<String, ?> env)
            throws IOException {
        // Zip/jar file systems (resource packs) are a later step; fail
        // loudly rather than pretending.
        throw new UnsupportedOperationException(
                "newFileSystem not implemented in BakeCraft nio.file: " + uri);
    }

    public static FileSystem newFileSystem(Path path, ClassLoader loader)
            throws IOException {
        throw new UnsupportedOperationException(
                "newFileSystem not implemented in BakeCraft nio.file: " + path);
    }
}
