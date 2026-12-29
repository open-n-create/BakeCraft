package java.nio.file.attribute;

/** BakeCraft java.nio.file implementation (RoboVM has none; see Path). */
import java.io.IOException;
public interface BasicFileAttributeView extends FileAttributeView {
    String name();
    BasicFileAttributes readAttributes() throws IOException;
    void setTimes(FileTime lastModifiedTime, FileTime lastAccessTime,
                  FileTime createTime) throws IOException;
}
