package java.nio.file;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.Charset;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * BakeCraft java.nio.file implementation (RoboVM has none; see Path).
 * Real File-backed operations for the surface vanilla 1.16.5 and its
 * libraries use. Stream-returning methods use java.util.stream, which
 * the build remaps onto the bakecraft.shim.stream backport.
 */
public final class Files {
    private Files() {}

    private static File file(Path path) { return path.toFile(); }

    private static boolean isJar(Path path) { return path instanceof JarPath; }

    private static IOException readOnly(Path path) {
        return new IOException("read-only jar file system: " + path);
    }

    private static boolean has(OpenOption[] options, StandardOpenOption want) {
        if (options != null) {
            for (OpenOption o : options) if (o == want) return true;
        }
        return false;
    }

    private static boolean hasCopy(CopyOption[] options, StandardCopyOption want) {
        if (options != null) {
            for (CopyOption o : options) if (o == want) return true;
        }
        return false;
    }

    // ---- existence / type -------------------------------------------------
    public static boolean exists(Path path, LinkOption... options) {
        return isJar(path) ? ((JarPath) path).exists() : file(path).exists();
    }

    public static boolean notExists(Path path, LinkOption... options) {
        return !exists(path, options);
    }

    public static boolean isDirectory(Path path, LinkOption... options) {
        return isJar(path) ? ((JarPath) path).isDirectory()
                : file(path).isDirectory();
    }

    public static boolean isRegularFile(Path path, LinkOption... options) {
        return isJar(path) ? ((JarPath) path).isRegularFile()
                : file(path).isFile();
    }

    public static boolean isSymbolicLink(Path path) { return false; }
    public static boolean isReadable(Path path) {
        return isJar(path) ? ((JarPath) path).exists() : file(path).canRead();
    }
    public static boolean isWritable(Path path) {
        return !isJar(path) && file(path).canWrite();
    }
    public static boolean isExecutable(Path path) {
        return !isJar(path) && file(path).canExecute();
    }
    public static boolean isHidden(Path path) throws IOException {
        return !isJar(path) && file(path).isHidden();
    }

    public static boolean isSameFile(Path path, Path path2) throws IOException {
        if (path.equals(path2)) return true;
        if (isJar(path) || isJar(path2)) return false;
        return file(path).getCanonicalFile().equals(file(path2).getCanonicalFile());
    }

    public static long size(Path path) throws IOException {
        if (isJar(path)) {
            JarPath jar = (JarPath) path;
            if (jar.isDirectory()) return 0L;
            return jar.fs.entrySize(path.toString());
        }
        File f = file(path);
        if (!f.exists()) throw new NoSuchFileException(path.toString());
        return f.length();
    }

    public static FileTime getLastModifiedTime(Path path, LinkOption... options)
            throws IOException {
        if (isJar(path)) {
            return FileTime.fromMillis(
                    ((JarPath) path).fs.entryTime(path.toString()));
        }
        File f = file(path);
        if (!f.exists()) throw new NoSuchFileException(path.toString());
        return FileTime.fromMillis(f.lastModified());
    }

    public static Path setLastModifiedTime(Path path, FileTime time) throws IOException {
        if (isJar(path)) throw readOnly(path);
        file(path).setLastModified(time.toMillis());
        return path;
    }

    public static String probeContentType(Path path) throws IOException {
        return null;
    }

    // ---- create / delete --------------------------------------------------
    public static Path createDirectory(Path dir, FileAttribute<?>... attrs)
            throws IOException {
        if (isJar(dir)) throw readOnly(dir);
        File f = file(dir);
        if (f.exists()) throw new FileAlreadyExistsException(dir.toString());
        if (!f.mkdir()) throw new IOException("createDirectory failed: " + dir);
        return dir;
    }

    public static Path createDirectories(Path dir, FileAttribute<?>... attrs)
            throws IOException {
        if (isJar(dir)) throw readOnly(dir);
        File f = file(dir);
        if (f.isDirectory()) return dir;
        if (f.exists()) throw new FileAlreadyExistsException(dir.toString());
        if (!f.mkdirs() && !f.isDirectory()) {
            throw new IOException("createDirectories failed: " + dir);
        }
        return dir;
    }

    public static Path createFile(Path path, FileAttribute<?>... attrs)
            throws IOException {
        if (isJar(path)) throw readOnly(path);
        File f = file(path);
        if (!f.createNewFile()) throw new FileAlreadyExistsException(path.toString());
        return path;
    }

    public static Path createTempFile(Path dir, String prefix, String suffix,
                                      FileAttribute<?>... attrs) throws IOException {
        File f = File.createTempFile(prefix == null ? "" : prefix, suffix,
                dir == null ? null : file(dir));
        return new UnixPath(f.getPath());
    }

    public static Path createTempFile(String prefix, String suffix,
                                      FileAttribute<?>... attrs) throws IOException {
        return createTempFile(null, prefix, suffix, attrs);
    }

    public static Path createTempDirectory(Path dir, String prefix,
                                           FileAttribute<?>... attrs) throws IOException {
        File f = File.createTempFile(prefix == null ? "" : prefix, "",
                dir == null ? null : file(dir));
        if (!f.delete() || !f.mkdir()) {
            throw new IOException("createTempDirectory failed: " + f);
        }
        return new UnixPath(f.getPath());
    }

    public static Path createTempDirectory(String prefix, FileAttribute<?>... attrs)
            throws IOException {
        return createTempDirectory(null, prefix, attrs);
    }

    public static void delete(Path path) throws IOException {
        if (isJar(path)) throw readOnly(path);
        File f = file(path);
        if (!f.exists()) throw new NoSuchFileException(path.toString());
        if (f.isDirectory()) {
            String[] kids = f.list();
            if (kids != null && kids.length > 0) {
                throw new DirectoryNotEmptyException(path.toString());
            }
        }
        if (!f.delete()) throw new IOException("delete failed: " + path);
    }

    public static boolean deleteIfExists(Path path) throws IOException {
        if (!exists(path)) return false;
        delete(path);
        return true;
    }

    // ---- streams ----------------------------------------------------------
    public static InputStream newInputStream(Path path, OpenOption... options)
            throws IOException {
        if (isJar(path)) {
            JarPath jar = (JarPath) path;
            if (jar.isDirectory()) {
                throw new IOException("is a directory: " + path);
            }
            return jar.fs.openEntry(path.toString());
        }
        File f = file(path);
        if (!f.exists()) throw new NoSuchFileException(path.toString());
        if (f.isDirectory()) throw new IOException("is a directory: " + path);
        return new FileInputStream(f);
    }

    public static OutputStream newOutputStream(Path path, OpenOption... options)
            throws IOException {
        if (isJar(path)) throw readOnly(path);
        File f = file(path);
        boolean append = has(options, StandardOpenOption.APPEND);
        if (has(options, StandardOpenOption.CREATE_NEW) && f.exists()) {
            throw new FileAlreadyExistsException(path.toString());
        }
        if (!f.exists() && !has(options, StandardOpenOption.CREATE)
                && !has(options, StandardOpenOption.CREATE_NEW)
                && options != null && options.length > 0
                && !append && !has(options, StandardOpenOption.WRITE)
                && !has(options, StandardOpenOption.TRUNCATE_EXISTING)) {
            throw new NoSuchFileException(path.toString());
        }
        return new FileOutputStream(f, append);
    }

    public static BufferedReader newBufferedReader(Path path, Charset cs)
            throws IOException {
        return new BufferedReader(new InputStreamReader(newInputStream(path), cs));
    }

    public static BufferedReader newBufferedReader(Path path) throws IOException {
        return newBufferedReader(path, Charset.defaultCharset());
    }

    public static BufferedWriter newBufferedWriter(Path path, Charset cs,
                                                   OpenOption... options)
            throws IOException {
        return new BufferedWriter(new OutputStreamWriter(
                newOutputStream(path, options), cs));
    }

    public static BufferedWriter newBufferedWriter(Path path, OpenOption... options)
            throws IOException {
        return newBufferedWriter(path, Charset.defaultCharset(), options);
    }

    // ---- read / write -----------------------------------------------------
    public static byte[] readAllBytes(Path path) throws IOException {
        InputStream in = newInputStream(path);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    public static List<String> readAllLines(Path path, Charset cs) throws IOException {
        List<String> lines = new ArrayList<String>();
        BufferedReader reader = newBufferedReader(path, cs);
        try {
            String line;
            while ((line = reader.readLine()) != null) lines.add(line);
        } finally {
            reader.close();
        }
        return lines;
    }

    public static List<String> readAllLines(Path path) throws IOException {
        return readAllLines(path, Charset.defaultCharset());
    }

    public static Path write(Path path, byte[] bytes, OpenOption... options)
            throws IOException {
        OutputStream out = newOutputStream(path, options);
        try {
            out.write(bytes);
        } finally {
            out.close();
        }
        return path;
    }

    public static Path write(Path path, Iterable<? extends CharSequence> lines,
                             Charset cs, OpenOption... options) throws IOException {
        BufferedWriter writer = newBufferedWriter(path, cs, options);
        try {
            for (CharSequence line : lines) {
                writer.write(line.toString());
                writer.newLine();
            }
        } finally {
            writer.close();
        }
        return path;
    }

    public static Path write(Path path, Iterable<? extends CharSequence> lines,
                             OpenOption... options) throws IOException {
        return write(path, lines, Charset.defaultCharset(), options);
    }

    // ---- copy / move ------------------------------------------------------
    public static long copy(InputStream in, Path target, CopyOption... options)
            throws IOException {
        if (isJar(target)) throw readOnly(target);
        File f = file(target);
        if (f.exists() && !hasCopy(options, StandardCopyOption.REPLACE_EXISTING)) {
            throw new FileAlreadyExistsException(target.toString());
        }
        OutputStream out = new FileOutputStream(f);
        long total = 0;
        try {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                total += n;
            }
        } finally {
            out.close();
        }
        return total;
    }

    public static long copy(Path source, OutputStream out) throws IOException {
        InputStream in = newInputStream(source);
        long total = 0;
        try {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                total += n;
            }
        } finally {
            in.close();
        }
        return total;
    }

    public static Path copy(Path source, Path target, CopyOption... options)
            throws IOException {
        if (isJar(target)) throw readOnly(target);
        if (!exists(source)) throw new NoSuchFileException(source.toString());
        File dst = file(target);
        if (dst.exists() && !hasCopy(options, StandardCopyOption.REPLACE_EXISTING)) {
            throw new FileAlreadyExistsException(target.toString());
        }
        if (isDirectory(source)) {
            if (!dst.exists() && !dst.mkdirs()) {
                throw new IOException("copy directory failed: " + target);
            }
            return target;
        }
        InputStream in = newInputStream(source);
        try {
            copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            in.close();
        }
        if (hasCopy(options, StandardCopyOption.COPY_ATTRIBUTES)) {
            dst.setLastModified(getLastModifiedTime(source).toMillis());
        }
        return target;
    }

    public static Path move(Path source, Path target, CopyOption... options)
            throws IOException {
        if (isJar(source)) throw readOnly(source);
        if (isJar(target)) throw readOnly(target);
        File src = file(source), dst = file(target);
        if (!src.exists()) throw new NoSuchFileException(source.toString());
        if (dst.exists()) {
            if (!hasCopy(options, StandardCopyOption.REPLACE_EXISTING)) {
                throw new FileAlreadyExistsException(target.toString());
            }
            delete(target);
        }
        if (src.renameTo(dst)) return target;
        copy(source, target, StandardCopyOption.REPLACE_EXISTING);
        delete(source);
        return target;
    }

    // ---- directory listing ------------------------------------------------
    static boolean globMatches(String glob, String name) {
        StringBuilder re = new StringBuilder();
        for (int i = 0; i < glob.length(); i++) {
            char c = glob.charAt(i);
            if (c == '*') {
                if (i + 1 < glob.length() && glob.charAt(i + 1) == '*') {
                    re.append(".*");
                    i++;
                } else {
                    re.append("[^/]*");
                }
            } else if (c == '?') {
                re.append("[^/]");
            } else if ("+()|[]{}^$\\.".indexOf(c) >= 0) {
                re.append('\\').append(c);
            } else {
                re.append(c);
            }
        }
        return name.matches(re.toString());
    }

    private static List<Path> listChildren(Path dir) throws IOException {
        if (isJar(dir)) {
            List<Path> out = new ArrayList<Path>();
            for (String name : ((JarPath) dir).fs.childNames(dir.toString())) {
                out.add(dir.resolve(name));
            }
            return out;
        }
        File f = file(dir);
        if (!f.exists()) throw new NoSuchFileException(dir.toString());
        if (!f.isDirectory()) throw new NotDirectoryException(dir.toString());
        String[] names = f.list();
        List<Path> out = new ArrayList<Path>();
        if (names != null) {
            Arrays.sort(names);
            for (String name : names) out.add(dir.resolve(name));
        }
        return out;
    }

    public static DirectoryStream<Path> newDirectoryStream(Path dir)
            throws IOException {
        return newDirectoryStream(dir, (DirectoryStream.Filter<Path>) null);
    }

    public static DirectoryStream<Path> newDirectoryStream(Path dir, final String glob)
            throws IOException {
        return newDirectoryStream(dir, new DirectoryStream.Filter<Path>() {
            public boolean accept(Path entry) {
                Path name = entry.getFileName();
                return name != null && globMatches(glob, name.toString());
            }
        });
    }

    public static DirectoryStream<Path> newDirectoryStream(
            Path dir, DirectoryStream.Filter<? super Path> filter) throws IOException {
        final List<Path> entries = new ArrayList<Path>();
        for (Path child : listChildren(dir)) {
            if (filter == null || filter.accept(child)) entries.add(child);
        }
        return new DirectoryStream<Path>() {
            public Iterator<Path> iterator() { return entries.iterator(); }
            public void close() throws IOException {}
        };
    }

    public static Stream<Path> list(Path dir) throws IOException {
        List<Path> children = listChildren(dir);
        return Stream.of(children.toArray(new Path[children.size()]));
    }

    private static void walkInto(Path path, int depth, List<Path> out)
            throws IOException {
        out.add(path);
        if (depth <= 0) return;
        if (isDirectory(path)) {
            for (Path child : listChildren(path)) {
                walkInto(child, depth - 1, out);
            }
        }
    }

    public static Stream<Path> walk(Path start, int maxDepth,
                                    FileVisitOption... options) throws IOException {
        if (!exists(start)) throw new NoSuchFileException(start.toString());
        List<Path> out = new ArrayList<Path>();
        walkInto(start, maxDepth, out);
        return Stream.of(out.toArray(new Path[out.size()]));
    }

    public static Stream<Path> walk(Path start, FileVisitOption... options)
            throws IOException {
        return walk(start, Integer.MAX_VALUE, options);
    }

    public static Stream<String> lines(Path path, Charset cs) throws IOException {
        List<String> all = readAllLines(path, cs);
        return Stream.of(all.toArray(new String[all.size()]));
    }

    public static Stream<String> lines(Path path) throws IOException {
        return lines(path, Charset.defaultCharset());
    }

    // ---- attributes -------------------------------------------------------
    public static <A extends BasicFileAttributes> A readAttributes(
            Path path, Class<A> type, LinkOption... options) throws IOException {
        if (isJar(path)) {
            final JarPath jar = (JarPath) path;
            if (!jar.exists()) throw new NoSuchFileException(path.toString());
            BasicFileAttributes attrs = new BasicFileAttributes() {
                public FileTime lastModifiedTime() {
                    try {
                        return FileTime.fromMillis(
                                jar.fs.entryTime(jar.toString()));
                    } catch (IOException e) {
                        return FileTime.fromMillis(0L);
                    }
                }
                public FileTime lastAccessTime() { return lastModifiedTime(); }
                public FileTime creationTime() { return lastModifiedTime(); }
                public boolean isRegularFile() { return jar.isRegularFile(); }
                public boolean isDirectory() { return jar.isDirectory(); }
                public boolean isSymbolicLink() { return false; }
                public boolean isOther() {
                    return !jar.isRegularFile() && !jar.isDirectory();
                }
                public long size() {
                    try {
                        return jar.isRegularFile()
                                ? jar.fs.entrySize(jar.toString()) : 0L;
                    } catch (IOException e) {
                        return 0L;
                    }
                }
                public Object fileKey() { return null; }
            };
            return type.cast(attrs);
        }
        final File f = file(path);
        if (!f.exists()) throw new NoSuchFileException(path.toString());
        BasicFileAttributes attrs = new BasicFileAttributes() {
            public FileTime lastModifiedTime() {
                return FileTime.fromMillis(f.lastModified());
            }
            public FileTime lastAccessTime() { return lastModifiedTime(); }
            public FileTime creationTime() { return lastModifiedTime(); }
            public boolean isRegularFile() { return f.isFile(); }
            public boolean isDirectory() { return f.isDirectory(); }
            public boolean isSymbolicLink() { return false; }
            public boolean isOther() { return !f.isFile() && !f.isDirectory(); }
            public long size() { return f.isFile() ? f.length() : 0L; }
            public Object fileKey() { return null; }
        };
        return type.cast(attrs);
    }

    public static Map<String, Object> readAttributes(Path path, String attributes,
                                                     LinkOption... options)
            throws IOException {
        BasicFileAttributes attrs = readAttributes(path, BasicFileAttributes.class, options);
        Map<String, Object> out = new java.util.HashMap<String, Object>();
        out.put("lastModifiedTime", attrs.lastModifiedTime());
        out.put("lastAccessTime", attrs.lastAccessTime());
        out.put("creationTime", attrs.creationTime());
        out.put("isRegularFile", Boolean.valueOf(attrs.isRegularFile()));
        out.put("isDirectory", Boolean.valueOf(attrs.isDirectory()));
        out.put("isSymbolicLink", Boolean.FALSE);
        out.put("isOther", Boolean.valueOf(attrs.isOther()));
        out.put("size", Long.valueOf(attrs.size()));
        out.put("fileKey", null);
        return out;
    }

    public static Object getAttribute(Path path, String attribute,
                                      LinkOption... options) throws IOException {
        Map<String, Object> attrs = readAttributes(path, "*", options);
        String name = attribute.contains(":")
                ? attribute.substring(attribute.indexOf(':') + 1) : attribute;
        return attrs.get(name);
    }

    public static Path setAttribute(Path path, String attribute, Object value,
                                    LinkOption... options) throws IOException {
        if (attribute.endsWith("lastModifiedTime") && value instanceof FileTime) {
            setLastModifiedTime(path, (FileTime) value);
        }
        return path;
    }

    public static Set<java.nio.file.attribute.PosixFilePermission>
            getPosixFilePermissions(Path path, LinkOption... options)
            throws IOException {
        Set<java.nio.file.attribute.PosixFilePermission> out =
                new HashSet<java.nio.file.attribute.PosixFilePermission>();
        if (isJar(path)) {
            out.add(java.nio.file.attribute.PosixFilePermission.OWNER_READ);
            return out;
        }
        File f = file(path);
        if (f.canRead()) {
            out.add(java.nio.file.attribute.PosixFilePermission.OWNER_READ);
        }
        if (f.canWrite()) {
            out.add(java.nio.file.attribute.PosixFilePermission.OWNER_WRITE);
        }
        if (f.canExecute()) {
            out.add(java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE);
        }
        return out;
    }

    public static Path setPosixFilePermissions(Path path,
            Set<java.nio.file.attribute.PosixFilePermission> perms)
            throws IOException {
        if (isJar(path)) throw readOnly(path);
        File f = file(path);
        f.setReadable(perms.contains(
                java.nio.file.attribute.PosixFilePermission.OWNER_READ));
        f.setWritable(perms.contains(
                java.nio.file.attribute.PosixFilePermission.OWNER_WRITE));
        f.setExecutable(perms.contains(
                java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE));
        return path;
    }

    public static FileStore getFileStore(Path path) throws IOException {
        if (isJar(path)) {
            final File jar = ((JarPath) path).fs.jarFile;
            return new FileStore() {
                public String name() { return jar.getPath(); }
                public String type() { return "jar"; }
                public boolean isReadOnly() { return true; }
                public long getTotalSpace() { return jar.length(); }
                public long getUsableSpace() { return 0L; }
                public long getUnallocatedSpace() { return 0L; }
            };
        }
        final File f = file(path).getAbsoluteFile();
        return new FileStore() {
            public String name() { return f.getPath(); }
            public String type() { return "bakefs"; }
            public boolean isReadOnly() { return !f.canWrite(); }
            public long getTotalSpace() { return f.getTotalSpace(); }
            public long getUsableSpace() { return f.getUsableSpace(); }
            public long getUnallocatedSpace() { return f.getFreeSpace(); }
        };
    }

    public static Path walkFileTree(Path start, Set<FileVisitOption> options,
                                    int maxDepth, FileVisitor<? super Path> visitor)
            throws IOException {
        walkTree(start, maxDepth, visitor);
        return start;
    }

    public static Path walkFileTree(Path start, FileVisitor<? super Path> visitor)
            throws IOException {
        return walkFileTree(start, java.util.Collections.<FileVisitOption>emptySet(),
                Integer.MAX_VALUE, visitor);
    }

    private static FileVisitResult walkTree(Path path, int depth,
            FileVisitor<? super Path> visitor) throws IOException {
        BasicFileAttributes attrs;
        try {
            attrs = readAttributes(path, BasicFileAttributes.class);
        } catch (IOException e) {
            return visitor.visitFileFailed(path, e);
        }
        if (!attrs.isDirectory()) {
            return visitor.visitFile(path, attrs);
        }
        FileVisitResult result = visitor.preVisitDirectory(path, attrs);
        if (result != FileVisitResult.CONTINUE) {
            return result == FileVisitResult.SKIP_SUBTREE
                    ? FileVisitResult.CONTINUE : result;
        }
        IOException failure = null;
        if (depth > 0) {
            try {
                for (Path child : listChildren(path)) {
                    FileVisitResult childResult = walkTree(child, depth - 1, visitor);
                    if (childResult == FileVisitResult.TERMINATE) {
                        return FileVisitResult.TERMINATE;
                    }
                    if (childResult == FileVisitResult.SKIP_SIBLINGS) break;
                }
            } catch (IOException e) {
                failure = e;
            }
        }
        return visitor.postVisitDirectory(path, failure);
    }

    public static java.nio.channels.SeekableByteChannel newByteChannel(
            Path path, Set<? extends OpenOption> options,
            FileAttribute<?>... attrs) throws IOException {
        OpenOption[] opts = options == null ? new OpenOption[0]
                : options.toArray(new OpenOption[options.size()]);
        return newByteChannel(path, opts);
    }

    public static java.nio.channels.SeekableByteChannel newByteChannel(
            Path path, OpenOption... options) throws IOException {
        if (isJar(path)) {
            boolean write = has(options, StandardOpenOption.WRITE)
                    || has(options, StandardOpenOption.APPEND)
                    || has(options, StandardOpenOption.CREATE)
                    || has(options, StandardOpenOption.CREATE_NEW)
                    || has(options, StandardOpenOption.TRUNCATE_EXISTING);
            if (write) throw readOnly(path);
            final byte[] data = readAllBytes(path);
            return new java.nio.channels.SeekableByteChannel() {
                private boolean open = true;
                private long position = 0L;
                public int read(java.nio.ByteBuffer dst) throws IOException {
                    if (position >= data.length) return -1;
                    int n = Math.min(dst.remaining(),
                            data.length - (int) position);
                    dst.put(data, (int) position, n);
                    position += n;
                    return n;
                }
                public int write(java.nio.ByteBuffer src) throws IOException {
                    throw new IOException("read-only jar file system");
                }
                public long position() throws IOException { return position; }
                public java.nio.channels.SeekableByteChannel position(
                        long newPosition) throws IOException {
                    position = newPosition;
                    return this;
                }
                public long size() throws IOException { return data.length; }
                public java.nio.channels.SeekableByteChannel truncate(
                        long size) throws IOException {
                    throw new IOException("read-only jar file system");
                }
                public boolean isOpen() { return open; }
                public void close() throws IOException { open = false; }
            };
        }
        final java.io.RandomAccessFile raf;
        boolean write = has(options, StandardOpenOption.WRITE)
                || has(options, StandardOpenOption.APPEND)
                || has(options, StandardOpenOption.CREATE)
                || has(options, StandardOpenOption.CREATE_NEW)
                || has(options, StandardOpenOption.TRUNCATE_EXISTING);
        File f = file(path);
        if (has(options, StandardOpenOption.CREATE_NEW) && f.exists()) {
            throw new FileAlreadyExistsException(path.toString());
        }
        if (!f.exists() && !has(options, StandardOpenOption.CREATE)
                && !has(options, StandardOpenOption.CREATE_NEW)) {
            throw new NoSuchFileException(path.toString());
        }
        raf = new java.io.RandomAccessFile(f, write ? "rw" : "r");
        if (has(options, StandardOpenOption.TRUNCATE_EXISTING)) raf.setLength(0);
        if (has(options, StandardOpenOption.APPEND)) raf.seek(raf.length());
        return new java.nio.channels.SeekableByteChannel() {
            private boolean open = true;
            public int read(java.nio.ByteBuffer dst) throws IOException {
                if (dst.hasArray()) {
                    int n = raf.read(dst.array(),
                            dst.arrayOffset() + dst.position(), dst.remaining());
                    if (n > 0) dst.position(dst.position() + n);
                    return n;
                }
                byte[] tmp = new byte[dst.remaining()];
                int n = raf.read(tmp);
                if (n > 0) dst.put(tmp, 0, n);
                return n;
            }
            public int write(java.nio.ByteBuffer src) throws IOException {
                int n = src.remaining();
                if (src.hasArray()) {
                    raf.write(src.array(),
                            src.arrayOffset() + src.position(), n);
                    src.position(src.position() + n);
                } else {
                    byte[] tmp = new byte[n];
                    src.get(tmp);
                    raf.write(tmp);
                }
                return n;
            }
            public long position() throws IOException {
                return raf.getFilePointer();
            }
            public java.nio.channels.SeekableByteChannel position(long newPosition)
                    throws IOException {
                raf.seek(newPosition);
                return this;
            }
            public long size() throws IOException { return raf.length(); }
            public java.nio.channels.SeekableByteChannel truncate(long size)
                    throws IOException {
                if (size < raf.length()) raf.setLength(size);
                return this;
            }
            public boolean isOpen() { return open; }
            public void close() throws IOException {
                open = false;
                raf.close();
            }
        };
    }
}
