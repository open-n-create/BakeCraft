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

import java.util.List;

public final class MethodType {
    private final Class<?> returnType;
    private final Class<?>[] parameterTypes;

    private MethodType(Class<?> r, Class<?>[] p) {
        returnType = r;
        parameterTypes = p.clone();
    }

    // Explicit overloads: call sites compiled against the JDK carry
    // descriptors (Class) and (Class,Class), which the varargs form
    // (Class,[Class) does not match (desktop FAIL title-input).
    public static MethodType methodType(Class<?> returnType) {
        return new MethodType(returnType, new Class<?>[0]);
    }

    public static MethodType methodType(Class<?> returnType, Class<?> p0) {
        return new MethodType(returnType, new Class<?>[] { p0 });
    }

    public static MethodType methodType(Class<?> returnType,
                                        Class<?>... parameterTypes) {
        return new MethodType(returnType, parameterTypes);
    }

    public static MethodType methodType(Class<?> returnType,
                                        List<Class<?>> parameterTypes) {
        return new MethodType(returnType,
                parameterTypes.toArray(new Class<?>[parameterTypes.size()]));
    }

    public static MethodType methodType(Class<?> returnType, MethodType form) {
        return new MethodType(returnType, form.parameterTypes);
    }

    public Class<?> returnType() { return returnType; }
    public int parameterCount() { return parameterTypes.length; }
    public Class<?> parameterType(int index) { return parameterTypes[index]; }
    public Class<?>[] parameterArray() { return parameterTypes.clone(); }

    public List<Class<?>> parameterList() {
        return java.util.Arrays.asList(parameterTypes.clone());
    }

    public MethodType changeReturnType(Class<?> newReturnType) {
        return new MethodType(newReturnType, parameterTypes);
    }

    public MethodType dropParameterTypes(int start, int end) {
        Class<?>[] kept = new Class<?>[parameterTypes.length - (end - start)];
        System.arraycopy(parameterTypes, 0, kept, 0, start);
        System.arraycopy(parameterTypes, end, kept, start,
                parameterTypes.length - end);
        return new MethodType(returnType, kept);
    }

    public String toString() {
        StringBuilder sb = new StringBuilder("(");
        for (int i = 0; i < parameterTypes.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(parameterTypes[i].getName());
        }
        return sb.append(')').append(returnType.getName()).toString();
    }
}
