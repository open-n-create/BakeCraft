package bakecraft.shim;

import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.function.BiConsumer;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Collector;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Static helpers that Java 8 default/static methods on JDK classes are
 * rewritten to at build time (see build.gradle), because the MobiVM
 * runtime is Java 7 era and lacks those methods. Compiled against the
 * JDK 8 APIs, then bytecode-remapped with everything else so
 * java.util.function / stream references become bakecraft.shim.*.
 * Implementations must not call the very methods being rewritten.
 */
public final class Java8 {
    private Java8() {}

    // File.toPath() is Java 7 NIO; RoboVM's File lacks it (XR round 6:
    // Minecraft.<init> NoSuchMethodError at SourceFile:496). Call sites
    // are rewritten here; our java.nio.file.Paths provides the Path.
    public static java.nio.file.Path toPath(java.io.File file) {
        return java.nio.file.Paths.get(file.getPath());
    }

    // BufferedReader.lines() is a Java 8 default; SplashManager
    // .prepare streams splashes.txt through it during the initial
    // resource reload, and the reload future died with
    // NoSuchMethodError (desktop round 8). Eager read is fine:
    // callers consume the stream immediately.
    public static Stream<String> lines(java.io.BufferedReader reader) {
        java.util.List<String> out = new java.util.ArrayList<String>();
        try {
            String line;
            while ((line = reader.readLine()) != null) out.add(line);
        } catch (java.io.IOException e) {
            throw new RuntimeException(e); // UncheckedIOException is Java 8, absent on RoboVM
        }
        return Stream.of(out.toArray(new String[0]));
    }

    // ThreadLocal.withInitial is Java 8; vanilla Block.<clinit> uses it.
    public static <T> ThreadLocal<T> withInitial(
            final Supplier<? extends T> supplier) {
        return new ThreadLocal<T>() {
            @Override protected T initialValue() { return supplier.get(); }
        };
    }

    // Collector.of factories (Java 8 static interface methods, absent
    // from streamsupport). Characteristics are stored as an EnumSet,
    // matching the JDK implementation.
    public static <T, R> Collector<T, R, R> collectorOf(
            final Supplier<R> supplier,
            final BiConsumer<R, T> accumulator,
            final BinaryOperator<R> combiner,
            final Collector.Characteristics... characteristics) {
        return new Collector<T, R, R>() {
            public Supplier<R> supplier() { return supplier; }
            public BiConsumer<R, T> accumulator() { return accumulator; }
            public BinaryOperator<R> combiner() { return combiner; }
            public Function<R, R> finisher() {
                return new Function<R, R>() {
                    public R apply(R r) { return r; }
                };
            }
            public java.util.Set<Collector.Characteristics> characteristics() {
                return characteristics.length == 0
                    ? java.util.Collections.<Collector.Characteristics>emptySet()
                    : java.util.EnumSet.copyOf(Arrays.asList(characteristics));
            }
        };
    }

    public static <T, A, R> Collector<T, A, R> collectorOf(
            final Supplier<A> supplier,
            final BiConsumer<A, T> accumulator,
            final BinaryOperator<A> combiner,
            final Function<A, R> finisher,
            final Collector.Characteristics... characteristics) {
        return new Collector<T, A, R>() {
            public Supplier<A> supplier() { return supplier; }
            public BiConsumer<A, T> accumulator() { return accumulator; }
            public BinaryOperator<A> combiner() { return combiner; }
            public Function<A, R> finisher() { return finisher; }
            public java.util.Set<Collector.Characteristics> characteristics() {
                return characteristics.length == 0
                    ? java.util.Collections.<Collector.Characteristics>emptySet()
                    : java.util.EnumSet.copyOf(Arrays.asList(characteristics));
            }
        };
    }

    public static <T> void forEach(Iterable<T> iterable, Consumer<? super T> action) {
        for (T t : iterable) action.accept(t);
    }

    public static <T> boolean removeIf(Collection<T> collection, Predicate<? super T> filter) {
        boolean removed = false;
        Iterator<T> it = collection.iterator();
        while (it.hasNext()) {
            if (filter.test(it.next())) {
                it.remove();
                removed = true;
            }
        }
        return removed;
    }

    public static <T> void replaceAll(List<T> list, UnaryOperator<T> operator) {
        for (int i = 0; i < list.size(); i++) {
            list.set(i, operator.apply(list.get(i)));
        }
    }

    public static <T> Spliterator<T> spliterator(Collection<T> collection) {
        return Spliterators.spliteratorUnknownSize(collection.iterator(),
            Spliterator.SIZED);
    }

    // Iterable.spliterator() default; vanilla Registry is Iterable but
    // not a Collection, and its stream() goes through here.
    public static <T> Spliterator<T> spliterator(Iterable<T> iterable) {
        if (iterable instanceof Collection) {
            return spliterator((Collection<T>) iterable);
        }
        return Spliterators.spliteratorUnknownSize(iterable.iterator(), 0);
    }

    public static <T> Spliterator<T> spliterator(T[] array) {
        return Spliterators.spliterator(array, 0);
    }

    public static Spliterator.OfInt spliterator(int[] array) {
        return Spliterators.spliterator(array, 0);
    }

    public static Spliterator.OfLong spliterator(long[] array) {
        return Spliterators.spliterator(array, 0);
    }

    public static Spliterator.OfDouble spliterator(double[] array) {
        return Spliterators.spliterator(array, 0);
    }

    public static <K extends Comparable<? super K>, V>
            Comparator<Map.Entry<K, V>> comparingByKey() {
        return new Comparator<Map.Entry<K, V>>() {
            public int compare(Map.Entry<K, V> a, Map.Entry<K, V> b) {
                return a.getKey().compareTo(b.getKey());
            }
        };
    }

    public static <K, V> Comparator<Map.Entry<K, V>> comparingByKey(
            final Comparator<? super K> cmp) {
        return new Comparator<Map.Entry<K, V>>() {
            public int compare(Map.Entry<K, V> a, Map.Entry<K, V> b) {
                return cmp.compare(a.getKey(), b.getKey());
            }
        };
    }

    public static <K, V extends Comparable<? super V>>
            Comparator<Map.Entry<K, V>> comparingByValue() {
        return new Comparator<Map.Entry<K, V>>() {
            public int compare(Map.Entry<K, V> a, Map.Entry<K, V> b) {
                return a.getValue().compareTo(b.getValue());
            }
        };
    }

    public static <K, V> Comparator<Map.Entry<K, V>> comparingByValue(
            final Comparator<? super V> cmp) {
        return new Comparator<Map.Entry<K, V>>() {
            public int compare(Map.Entry<K, V> a, Map.Entry<K, V> b) {
                return cmp.compare(a.getValue(), b.getValue());
            }
        };
    }

    public static String join(CharSequence delimiter,
                              Iterable<? extends CharSequence> elements) {
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (CharSequence e : elements) {
            if (!first) sb.append(delimiter);
            first = false;
            sb.append(e);
        }
        return sb.toString();
    }

    public static String join(CharSequence delimiter, CharSequence... elements) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < elements.length; i++) {
            if (i > 0) sb.append(delimiter);
            sb.append(elements[i]);
        }
        return sb.toString();
    }

    public static IntStream codePoints(CharSequence s) {
        int[] out = new int[s.length()];
        int n = 0;
        for (int i = 0; i < s.length();) {
            int cp = Character.codePointAt(s, i);
            out[n++] = cp;
            i += Character.charCount(cp);
        }
        return IntStream.of(Arrays.copyOf(out, n));
    }

    public static IntStream chars(CharSequence s) {
        int[] out = new int[s.length()];
        for (int i = 0; i < s.length(); i++) out[i] = s.charAt(i);
        return IntStream.of(out);
    }

    public static <T> Stream<T> stream(T[] array) {
        return StreamSupport.stream(Spliterators.spliterator(array, Spliterator.ORDERED), false);
    }

    public static <T> Stream<T> stream(T[] array, int start, int end) {
        return StreamSupport.stream(
            Spliterators.spliterator(array, start, end, Spliterator.ORDERED), false);
    }

    public static IntStream stream(int[] array) {
        return IntStream.of(array);
    }

    public static IntStream stream(int[] array, int start, int end) {
        return IntStream.of(Arrays.copyOfRange(array, start, end));
    }

    public static LongStream stream(long[] array) {
        return LongStream.of(array);
    }

    public static LongStream stream(long[] array, int start, int end) {
        return LongStream.of(Arrays.copyOfRange(array, start, end));
    }

    public static DoubleStream stream(double[] array) {
        return DoubleStream.of(array);
    }

    public static DoubleStream stream(double[] array, int start, int end) {
        return DoubleStream.of(Arrays.copyOfRange(array, start, end));
    }

    public static <T> void setAll(T[] array, IntFunction<? extends T> generator) {
        for (int i = 0; i < array.length; i++) array[i] = generator.apply(i);
    }

    public static <T> void parallelSetAll(T[] array, IntFunction<? extends T> generator) {
        setAll(array, generator);
    }

    public static void setAll(int[] array, java.util.function.IntUnaryOperator generator) {
        for (int i = 0; i < array.length; i++) array[i] = generator.applyAsInt(i);
    }

    public static void parallelSetAll(int[] array,
                                      java.util.function.IntUnaryOperator generator) {
        setAll(array, generator);
    }

    public static void setAll(long[] array, java.util.function.IntToLongFunction generator) {
        for (int i = 0; i < array.length; i++) array[i] = generator.applyAsLong(i);
    }

    public static void parallelSetAll(long[] array,
                                      java.util.function.IntToLongFunction generator) {
        setAll(array, generator);
    }

    public static void setAll(double[] array,
                              java.util.function.IntToDoubleFunction generator) {
        for (int i = 0; i < array.length; i++) array[i] = generator.applyAsDouble(i);
    }

    public static void parallelSetAll(double[] array,
                                      java.util.function.IntToDoubleFunction generator) {
        setAll(array, generator);
    }

    public static <T> void parallelSort(T[] array) {
        Arrays.sort(array);
    }

    public static <T> void parallelSort(T[] array, Comparator<? super T> cmp) {
        Arrays.sort(array, cmp);
    }

    public static void parallelSort(int[] array) { Arrays.sort(array); }
    public static void parallelSort(long[] array) { Arrays.sort(array); }
    public static void parallelSort(double[] array) { Arrays.sort(array); }

    // java.util.Locale script/tag APIs (Java 7+) missing in MobiVM's
    // runtime; icu4j ULocale init calls getScript() (XR screenshot).
    public static String localeScript(Locale locale) { return ""; }
    public static String localeDisplayScript(Locale locale) { return ""; }
    public static String localeDisplayScript(Locale locale, Locale inLocale) {
        return "";
    }
    public static String localeToLanguageTag(Locale locale) {
        String lang = locale.getLanguage();
        String country = locale.getCountry();
        return country == null || country.length() == 0 ? lang : lang + "-" + country;
    }
    public static Locale localeForLanguageTag(String tag) {
        if (tag == null || tag.length() == 0) return new Locale("");
        String[] parts = tag.split("[-_]");
        if (parts.length == 1) return new Locale(parts[0]);
        if (parts.length == 2) return new Locale(parts[0], parts[1]);
        return new Locale(parts[0], parts[1], parts[2]);
    }
    public static String localeExtension(Locale locale, char key) { return null; }
    public static boolean localeHasExtensions(Locale locale) { return false; }
    public static Locale localeStripExtensions(Locale locale) { return locale; }
    public static java.util.Set<String> localeEmptySet(Locale locale) {
        return java.util.Collections.emptySet();
    }
    public static String localeUnicodeType(Locale locale, String key) { return null; }

    // Wrapper.hashCode(primitive) statics are Java 8; RoboVM's
    // runtime lacks them (XR Step 7: Boolean.hashCode(Z) in
    // RenderStateShard$BooleanStateShard.hashCode, reached from
    // FontManager reload -> RenderType.create). Exact JDK values.
    public static int hashCode(boolean value) { return value ? 1231 : 1237; }
    public static int hashCode(byte value) { return value; }
    public static int hashCode(char value) { return value; }
    public static int hashCode(short value) { return value; }
    public static int hashCode(int value) { return value; }
    public static int hashCode(long value) {
        return (int) (value ^ (value >>> 32));
    }
    public static int hashCode(float value) {
        return Float.floatToIntBits(value);
    }
    public static int hashCode(double value) {
        long bits = Double.doubleToLongBits(value);
        return (int) (bits ^ (bits >>> 32));
    }

    // Double/Float.isFinite are Java 8; RoboVM rt lacks them.
    // Round 66 XR: integrated server crashed in Entity.load
    // (PlayerList.load -> placeNewPlayer) on Double.isFinite,
    // killing the server at login: client in-world at saved
    // y=4, chunks=1, no chunk packets after.
    public static boolean isFinite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }
    public static boolean isFinite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }

    public static int sum(int a, int b) { return a + b; }
    public static int max(int a, int b) { return a >= b ? a : b; }
    public static int min(int a, int b) { return a <= b ? a : b; }
    public static long sum(long a, long b) { return a + b; }
    public static long max(long a, long b) { return a >= b ? a : b; }
    public static long min(long a, long b) { return a <= b ? a : b; }
    public static float sum(float a, float b) { return a + b; }
    public static float max(float a, float b) { return Math.max(a, b); }
    public static float min(float a, float b) { return Math.min(a, b); }
    public static double sum(double a, double b) { return a + b; }
    public static double max(double a, double b) { return Math.max(a, b); }
    public static double min(double a, double b) { return Math.min(a, b); }

    public static int compareUnsigned(int x, int y) {
        return Integer.compare(x ^ Integer.MIN_VALUE, y ^ Integer.MIN_VALUE);
    }

    public static int divideUnsigned(int dividend, int divisor) {
        if (divisor == 0) throw new ArithmeticException("/ by zero");
        if (dividend >= 0 && divisor > 0) return dividend / divisor;
        return (int) ((dividend & 0xffffffffL) / (divisor & 0xffffffffL));
    }

    public static int remainderUnsigned(int dividend, int divisor) {
        if (divisor == 0) throw new ArithmeticException("/ by zero");
        if (dividend >= 0 && divisor > 0) return dividend % divisor;
        return (int) ((dividend & 0xffffffffL) % (divisor & 0xffffffffL));
    }

    public static int compareUnsigned(long x, long y) {
        return Long.compare(x ^ Long.MIN_VALUE, y ^ Long.MIN_VALUE);
    }

    public static long divideUnsigned(long dividend, long divisor) {
        if (divisor == 0) throw new ArithmeticException("/ by zero");
        if (dividend >= 0 && divisor > 0) return dividend / divisor;
        if (compareUnsigned(dividend, divisor) < 0) return 0;
        long q = (dividend >>> 1) / (divisor >>> 1);
        long r = dividend - q * divisor;
        if (compareUnsigned(r, divisor) >= 0) q++;
        return q;
    }

    public static long remainderUnsigned(long dividend, long divisor) {
        if (divisor == 0) throw new ArithmeticException("/ by zero");
        if (dividend >= 0 && divisor > 0) return dividend % divisor;
        return dividend - divideUnsigned(dividend, divisor) * divisor;
    }

    public static int addExact(int x, int y) {
        int r = x + y;
        if (((x ^ r) & (y ^ r)) < 0) throw new ArithmeticException("integer overflow");
        return r;
    }

    public static long addExact(long x, long y) {
        long r = x + y;
        if (((x ^ r) & (y ^ r)) < 0) throw new ArithmeticException("long overflow");
        return r;
    }

    public static int subtractExact(int x, int y) {
        int r = x - y;
        if (((x ^ y) & (x ^ r)) < 0) throw new ArithmeticException("integer overflow");
        return r;
    }

    public static long subtractExact(long x, long y) {
        long r = x - y;
        if (((x ^ y) & (x ^ r)) < 0) throw new ArithmeticException("long overflow");
        return r;
    }

    public static int multiplyExact(int x, int y) {
        long r = (long) x * (long) y;
        if ((int) r != r) throw new ArithmeticException("integer overflow");
        return (int) r;
    }

    public static long multiplyExact(long x, long y) {
        long r = x * y;
        long ax = Math.abs(x);
        long ay = Math.abs(y);
        if (((ax | ay) >>> 31) != 0 && ((y != 0 && r / y != x)
                || (x == Long.MIN_VALUE && y == -1))) {
            throw new ArithmeticException("long overflow");
        }
        return r;
    }

    public static int incrementExact(int x) {
        if (x == Integer.MAX_VALUE) throw new ArithmeticException("integer overflow");
        return x + 1;
    }

    public static long incrementExact(long x) {
        if (x == Long.MAX_VALUE) throw new ArithmeticException("long overflow");
        return x + 1;
    }

    public static int decrementExact(int x) {
        if (x == Integer.MIN_VALUE) throw new ArithmeticException("integer overflow");
        return x - 1;
    }

    public static long decrementExact(long x) {
        if (x == Long.MIN_VALUE) throw new ArithmeticException("long overflow");
        return x - 1;
    }

    public static int negateExact(int x) {
        if (x == Integer.MIN_VALUE) throw new ArithmeticException("integer overflow");
        return -x;
    }

    public static long negateExact(long x) {
        if (x == Long.MIN_VALUE) throw new ArithmeticException("long overflow");
        return -x;
    }

    public static int toIntExact(long x) {
        if ((int) x != x) throw new ArithmeticException("integer overflow");
        return (int) x;
    }

    public static int floorDiv(int x, int y) {
        int r = x / y;
        if ((x ^ y) < 0 && r * y != x) r--;
        return r;
    }

    public static long floorDiv(long x, long y) {
        long r = x / y;
        if ((x ^ y) < 0 && r * y != x) r--;
        return r;
    }

    public static int floorMod(int x, int y) {
        return x - floorDiv(x, y) * y;
    }

    public static long floorMod(long x, long y) {
        return x - floorDiv(x, y) * y;
    }
}
