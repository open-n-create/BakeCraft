package bakecraft.shim;
import java.io.File;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Set;
/** RoboVM FileChannel has no open(Path,...) (DirectoryLock XR). */
public final class FileChannels {
    private FileChannels() {}
    public static FileChannel open(Path path, OpenOption... options) throws Exception {
        boolean write = false, append = false, create = false, trunc = false;
        if (options != null) for (OpenOption o : options) {
            if (o == StandardOpenOption.WRITE || o == StandardOpenOption.CREATE
                    || o == StandardOpenOption.CREATE_NEW) write = true;
            if (o == StandardOpenOption.APPEND) { write = true; append = true; }
            if (o == StandardOpenOption.CREATE || o == StandardOpenOption.CREATE_NEW) create = true;
            if (o == StandardOpenOption.TRUNCATE_EXISTING) trunc = true;
        }
        File f = path.toFile();
        if (f.getParentFile() != null) f.getParentFile().mkdirs();
        if (create && !f.exists()) f.createNewFile();
        RandomAccessFile raf = new RandomAccessFile(f, write ? "rw" : "r");
        if (trunc) raf.setLength(0);
        if (append) raf.seek(raf.length());
        return raf.getChannel();
    }
    public static FileChannel open(Path path, Set<? extends OpenOption> options,
            java.nio.file.attribute.FileAttribute<?>... attrs) throws Exception {
        return open(path, options.toArray(new OpenOption[0]));
    }
}
