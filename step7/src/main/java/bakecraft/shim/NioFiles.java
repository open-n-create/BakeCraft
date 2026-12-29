package bakecraft.shim;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.DirectoryStream;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.stream.Stream;

/**
 * Stream-returning java.nio.file.Files helpers.
 *
 * On desktop the JDK bootstrap loader shadows our java.nio.file
 * shim classes with the real JDK ones, whose walk/list/lines
 * return java.util.stream.Stream - but vanilla call sites are
 * remapped to expect bakecraft.shim.stream.Stream, so the JVM
 * throws NoSuchMethodError (FontManager reload listing font/*.json
 * through VanillaPackResources.getResources -> Files.walk).
 * Call sites are rewritten here; the implementation only uses
 * descriptor-safe Files methods that exist identically in the
 * JDK and in our XR shim.
 */
public final class NioFiles {
    private NioFiles() {}

    public static Stream<Path> list(Path dir) throws IOException {
        List<Path> out = new ArrayList<Path>();
        DirectoryStream<Path> stream = Files.newDirectoryStream(dir);
        try {
            for (Path child : stream) out.add(child);
        } finally {
            stream.close();
        }
        return Stream.of(out.toArray(new Path[0]));
    }

    private static void walkInto(Path path, int depth, List<Path> out)
            throws IOException {
        out.add(path);
        if (depth <= 0) return;
        if (Files.isDirectory(path)) {
            DirectoryStream<Path> stream = Files.newDirectoryStream(path);
            try {
                for (Path child : stream) walkInto(child, depth - 1, out);
            } finally {
                stream.close();
            }
        }
    }

    public static Stream<Path> walk(Path start, int maxDepth,
                                    FileVisitOption... options)
            throws IOException {
        List<Path> out = new ArrayList<Path>();
        walkInto(start, maxDepth, out);
        return Stream.of(out.toArray(new Path[0]));
    }

    public static Stream<Path> walk(Path start, FileVisitOption... options)
            throws IOException {
        return walk(start, Integer.MAX_VALUE, options);
    }

    public static Stream<Path> find(Path start, int maxDepth,
                                    BiPredicate<Path, BasicFileAttributes> matcher,
                                    FileVisitOption... options)
            throws IOException {
        List<Path> all = new ArrayList<Path>();
        walkInto(start, maxDepth, all);
        List<Path> out = new ArrayList<Path>();
        for (Path path : all) {
            BasicFileAttributes attrs = Files.readAttributes(
                    path, BasicFileAttributes.class);
            if (matcher.test(path, attrs)) out.add(path);
        }
        return Stream.of(out.toArray(new Path[0]));
    }

    public static Stream<String> lines(Path path, Charset cs)
            throws IOException {
        List<String> all = Files.readAllLines(path, cs);
        return Stream.of(all.toArray(new String[0]));
    }

    public static Stream<String> lines(Path path) throws IOException {
        return lines(path, Charset.defaultCharset());
    }
}
