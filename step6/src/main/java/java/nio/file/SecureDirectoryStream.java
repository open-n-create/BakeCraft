package java.nio.file;

import java.io.IOException;
import java.nio.file.attribute.FileAttributeView;

/** BakeCraft java.nio.file implementation (RoboVM has none; see Path). */
public interface SecureDirectoryStream<T> extends DirectoryStream<T> {
    SecureDirectoryStream<T> newDirectoryStream(T path, LinkOption... options)
            throws IOException;
    void deleteFile(T path) throws IOException;
    void deleteDirectory(T path) throws IOException;
    void move(T srcpath, SecureDirectoryStream<T> targetDir, T targetpath)
            throws IOException;
    <V extends FileAttributeView> V getFileAttributeView(T path, Class<V> type,
            LinkOption... options);
}
