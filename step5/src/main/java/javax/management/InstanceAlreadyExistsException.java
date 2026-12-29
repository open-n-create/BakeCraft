package javax.management;

/**
 * BakeCraft stub: RoboVM's runtime does not provide this exception type,
 * but vanilla/library bytecode catches it. Soot (the RoboVM compiler
 * front end) fails the whole AOT build with "Exception reference used
 * other than as the first statement of an exception handler" when a
 * multi-catch handler's trap type is a phantom class (verified locally
 * against VanillaPackResources.getResources and
 * MinecraftServerStatistics.registerJmxMonitoring, Step 5 run
 * 52573563483). The stub only needs to exist as a Throwable subtype so
 * the handler compiles; the APIs that would throw it are absent on iOS.
 */
public class InstanceAlreadyExistsException extends Exception {
    private static final long serialVersionUID = 1L;

    public InstanceAlreadyExistsException() {
        super();
    }

    public InstanceAlreadyExistsException(String message) {
        super(message);
    }

    public InstanceAlreadyExistsException(String message, Throwable cause) {
        super(message);
        initCause(cause);
    }

    public InstanceAlreadyExistsException(String message, String detail) {
        super(message);
    }

    public InstanceAlreadyExistsException(String file, String other, String reason) {
        super(reason);
    }
}
