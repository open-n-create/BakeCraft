package org.tukaani.xz;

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
public class UnsupportedOptionsException extends java.io.IOException {
    private static final long serialVersionUID = 1L;

    public UnsupportedOptionsException() {
        super();
    }

    public UnsupportedOptionsException(String message) {
        super(message);
    }

    public UnsupportedOptionsException(String message, Throwable cause) {
        super(message);
        initCause(cause);
    }

    public UnsupportedOptionsException(String message, String detail) {
        super(message);
    }

    public UnsupportedOptionsException(String file, String other, String reason) {
        super(reason);
    }
}
