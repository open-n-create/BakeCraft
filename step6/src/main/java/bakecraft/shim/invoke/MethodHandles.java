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

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

public final class MethodHandles {
    private MethodHandles() {}

    public static Lookup lookup() { return new Lookup(); }
    public static Lookup publicLookup() { return new Lookup(); }

    public static Lookup privateLookupIn(Class<?> targetClass, Lookup lookup) {
        return new Lookup();
    }

    public static final class Lookup {
        Lookup() {}

        public Class<?> lookupClass() { return MethodHandles.class; }

        public MethodHandle findStatic(Class<?> refc, String name, MethodType type)
                throws NoSuchMethodException, IllegalAccessException {
            Method m = refc.getDeclaredMethod(name, type.parameterArray());
            return new MethodHandle(m, null, false);
        }

        public MethodHandle findVirtual(Class<?> refc, String name, MethodType type)
                throws NoSuchMethodException, IllegalAccessException {
            Method m = refc.getDeclaredMethod(name, type.parameterArray());
            return new MethodHandle(m, null, false);
        }

        public MethodHandle findConstructor(Class<?> refc, MethodType type)
                throws NoSuchMethodException, IllegalAccessException {
            Constructor<?> c = refc.getDeclaredConstructor(type.parameterArray());
            return new MethodHandle(c, null, false);
        }

        public MethodHandle findStaticGetter(Class<?> refc, String name, Class<?> type)
                throws NoSuchFieldException, IllegalAccessException {
            Field f = refc.getDeclaredField(name);
            return new MethodHandle(f, null, false);
        }

        public MethodHandle findGetter(Class<?> refc, String name, Class<?> type)
                throws NoSuchFieldException, IllegalAccessException {
            Field f = refc.getDeclaredField(name);
            return new MethodHandle(f, null, false);
        }

        public MethodHandle unreflect(Method m) throws IllegalAccessException {
            return new MethodHandle(m, null, false);
        }

        public MethodHandle unreflectConstructor(Constructor<?> c)
                throws IllegalAccessException {
            return new MethodHandle(c, null, false);
        }

        public MethodHandle unreflectGetter(Field f) throws IllegalAccessException {
            return new MethodHandle(f, null, false);
        }
    }
}
