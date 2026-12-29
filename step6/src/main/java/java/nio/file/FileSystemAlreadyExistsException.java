package java.nio.file;

/**
 * BakeCraft java.nio.file implementation: RoboVM's runtime (old
 * Android libcore) has no java.nio.file at all - XR Step 6:
 * NoClassDefFoundError java/nio/file/StandardOpenOption in
 * NativeImage.<clinit> killed title-assets. This is a real, small
 * Unix-path implementation over java.io.File covering the surface
 * vanilla 1.16.5 + its libraries reference, not a stub: options,
 * saves and resource loading stand on it in later steps.
 */
public class FileSystemAlreadyExistsException extends IllegalStateException {
    private static final long serialVersionUID = 1L;
    public FileSystemAlreadyExistsException() { super(); }
    public FileSystemAlreadyExistsException(String message) { super(message); }
    public FileSystemAlreadyExistsException(String file, String other, String reason) { super(reason); }
}
