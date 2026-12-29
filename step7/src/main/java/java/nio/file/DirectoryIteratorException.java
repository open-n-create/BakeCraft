package java.nio.file;

/**
 * BakeCraft stub: RoboVM's runtime does not provide this exception type,
 * but vanilla/library bytecode catches it. Soot (the RoboVM compiler
 * front end) fails the whole AOT build with "Exception reference used
 * other than as the first statement of an exception handler" when a
 * multi-catch handler's trap type is a phantom class (verified locally
 * against VanillaPackResources.getResources and
 * MinecraftServerStatistics.registerJmxMonitoring, Step 6 run
 * 52573563483). The stub only needs to exist as a Throwable subtype so
 * the handler compiles; the APIs that would throw it are absent on iOS.
 */
public class DirectoryIteratorException extends java.util.ConcurrentModificationException {
    private static final long serialVersionUID = 1L;
    private final java.io.IOException ioCause;

    public DirectoryIteratorException(java.io.IOException cause) {
        super(cause == null ? null : cause.toString());
        ioCause = cause;
        if (cause != null) initCause(cause);
    }

    @Override
    public java.io.IOException getCause() { return ioCause; }

    public DirectoryIteratorException() {
        super();
        ioCause = null;
    }

    public DirectoryIteratorException(String message) {
        super(message);
        ioCause = null;
    }

    public DirectoryIteratorException(String message, Throwable cause) {
        super(message);
        ioCause = cause instanceof java.io.IOException
                ? (java.io.IOException) cause : null;
        if (cause != null) initCause(cause);
    }

    public DirectoryIteratorException(String message, String detail) {
        super(message);
        ioCause = null;
    }

    public DirectoryIteratorException(String file, String other, String reason) {
        super(reason);
        ioCause = null;
    }
}
