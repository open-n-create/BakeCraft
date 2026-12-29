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

import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

public final class MethodHandle {
    final AccessibleObject member;
    final Object receiver;
    final boolean hasReceiver;

    MethodHandle(AccessibleObject member, Object receiver, boolean hasReceiver) {
        this.member = member;
        this.receiver = receiver;
        this.hasReceiver = hasReceiver;
        try { member.setAccessible(true); } catch (Throwable ignored) {}
    }

    public MethodHandle bindTo(Object x) {
        return new MethodHandle(member, x, true);
    }

    public MethodType type() {
        if (member instanceof Method) {
            Method m = (Method) member;
            return MethodType.methodType(m.getReturnType(), m.getParameterTypes());
        }
        if (member instanceof Constructor) {
            return MethodType.methodType(((Constructor<?>) member).getDeclaringClass(),
                    ((Constructor<?>) member).getParameterTypes());
        }
        return MethodType.methodType(((Field) member).getType());
    }

    Object call(Object[] args) throws Throwable {
        try {
            if (member instanceof Method) {
                Method m = (Method) member;
                boolean isStatic = Modifier.isStatic(m.getModifiers());
                Object target = isStatic ? null
                        : (hasReceiver ? receiver : args[0]);
                Object[] rest = args;
                if (!isStatic && !hasReceiver) {
                    rest = new Object[args.length - 1];
                    System.arraycopy(args, 1, rest, 0, rest.length);
                } else if (isStatic && hasReceiver) {
                    // bindTo on a static handle binds its first argument.
                    rest = new Object[args.length + 1];
                    rest[0] = receiver;
                    System.arraycopy(args, 0, rest, 1, args.length);
                }
                return m.invoke(target, rest);
            }
            if (member instanceof Constructor) {
                return ((Constructor<?>) member).newInstance(args);
            }
            Field f = (Field) member;
            Object target = Modifier.isStatic(f.getModifiers()) ? null
                    : (hasReceiver ? receiver : args[0]);
            return f.get(target);
        } catch (InvocationTargetException e) {
            throw e.getCause() != null ? e.getCause() : e;
        }
    }

    public Object invokeWithArguments(Object... args) throws Throwable {
        return call(args);
    }

    public Object invokeWithArguments(java.util.List<?> args) throws Throwable {
        return call(args.toArray());
    }
}
