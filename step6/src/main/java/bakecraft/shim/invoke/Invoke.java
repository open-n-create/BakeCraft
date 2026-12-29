package bakecraft.shim.invoke;

/**
 * BakeCraft java.lang.invoke shim: RoboVM's invoke classes are empty
 * stubs (MethodHandles.lookup() does not exist - XR Step 6). The
 * remapper rewrites java/lang/invoke/* onto this package, same
 * pattern as java.time. Reflection-backed; signature-polymorphic
 * MethodHandle.invoke/invokeExact call sites are rewritten by the
 * remapper to the typed helpers in Invoke, because their bytecode
 * descriptors vary per call site and cannot be declared in source.
 */

/**
 * Typed invoke/invokeExact helpers. The remapper rewrites each
 * signature-polymorphic call site in the fat jar to the helper whose
 * descriptor matches it exactly (audit list, Step 6 round 2). Add a
 * helper here when the audit shows a new descriptor.
 */
public final class Invoke {
    private Invoke() {}

    public static int invokeExact_I(MethodHandle h) throws Throwable {
        return ((Number) h.call(new Object[0])).intValue();
    }

    public static boolean invokeExact_Z(MethodHandle h) throws Throwable {
        return ((Boolean) h.call(new Object[0])).booleanValue();
    }

    public static void invoke_J_V(MethodHandle h, long arg) throws Throwable {
        h.call(new Object[] { Long.valueOf(arg) });
    }

    public static java.util.Date invoke_J_Date(MethodHandle h, long arg)
            throws Throwable {
        return (java.util.Date) h.call(new Object[] { Long.valueOf(arg) });
    }

    public static org.apache.logging.log4j.util.StringMap invoke_StringMap(
            MethodHandle h) throws Throwable {
        return (org.apache.logging.log4j.util.StringMap) h.call(new Object[0]);
    }

    public static org.apache.logging.log4j.util.StringMap invoke_I_StringMap(
            MethodHandle h, int arg) throws Throwable {
        return (org.apache.logging.log4j.util.StringMap)
                h.call(new Object[] { Integer.valueOf(arg) });
    }
}
