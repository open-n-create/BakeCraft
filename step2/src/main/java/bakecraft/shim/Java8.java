package bakecraft.shim;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Static helpers that Java 8 default/static methods on JDK classes are
 * rewritten to at build time (see the ASM remap in build.gradle), because
 * the MobiVM runtime is Java 7 era and lacks those methods.
 *
 * This class is compiled against the JDK 8 APIs, then bytecode-remapped
 * with everything else: java.util.function / stream / Optional references
 * become bakecraft.shim.* (the renamed streamsupport backport).
 * Implementations here must not call the very JDK 8 methods being
 * rewritten, or the rewrite would make them call themselves.
 */
public final class Java8 {
    private Java8() {}

    // Iterable.forEach / Collection.forEach
    public static <T> void forEach(Iterable<T> iterable, Consumer<? super T> action) {
        for (T t : iterable) action.accept(t);
    }

    // Collection.removeIf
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

    // List.replaceAll
    public static <T> void replaceAll(List<T> list, UnaryOperator<T> operator) {
        for (int i = 0; i < list.size(); i++) {
            list.set(i, operator.apply(list.get(i)));
        }
    }

    // Collection.spliterator and friends
    public static <T> Spliterator<T> spliterator(Collection<T> collection) {
        return Spliterators.spliteratorUnknownSize(collection.iterator(), 0);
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

    // Map.Entry.comparingByKey / comparingByValue
    public static <K extends Comparable<? super K>, V> Comparator<Map.Entry<K, V>> comparingByKey() {
        return new Comparator<Map.Entry<K, V>>() {
            public int compare(Map.Entry<K, V> a, Map.Entry<K, V> b) {
                return a.getKey().compareTo(b.getKey());
            }
        };
    }

    public static <K, V> Comparator<Map.Entry<K, V>> comparingByKey(final Comparator<? super K> cmp) {
        return new Comparator<Map.Entry<K, V>>() {
            public int compare(Map.Entry<K, V> a, Map.Entry<K, V> b) {
                return cmp.compare(a.getKey(), b.getKey());
            }
        };
    }

    public static <K, V extends Comparable<? super V>> Comparator<Map.Entry<K, V>> comparingByValue() {
        return new Comparator<Map.Entry<K, V>>() {
            public int compare(Map.Entry<K, V> a, Map.Entry<K, V> b) {
                return a.getValue().compareTo(b.getValue());
            }
        };
    }

    public static <K, V> Comparator<Map.Entry<K, V>> comparingByValue(final Comparator<? super V> cmp) {
        return new Comparator<Map.Entry<K, V>>() {
            public int compare(Map.Entry<K, V> a, Map.Entry<K, V> b) {
                return cmp.compare(a.getValue(), b.getValue());
            }
        };
    }

    // String.join
    public static String join(CharSequence delimiter, Iterable<? extends CharSequence> elements) {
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

    // Arrays.stream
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

    // Arrays.setAll / parallelSetAll (sequential is fine for correctness)
    public static <T> void setAll(T[] array, IntFunction<? extends T> generator) {
        for (int i = 0; i < array.length; i++) array[i] = generator.apply(i);
    }

    public static <T> void parallelSetAll(T[] array, IntFunction<? extends T> generator) {
        setAll(array, generator);
    }

    public static void setAll(int[] array, java.util.function.IntUnaryOperator generator) {
        for (int i = 0; i < array.length; i++) array[i] = generator.applyAsInt(i);
    }

    public static void parallelSetAll(int[] array, java.util.function.IntUnaryOperator generator) {
        setAll(array, generator);
    }

    public static void setAll(long[] array, java.util.function.IntToLongFunction generator) {
        for (int i = 0; i < array.length; i++) array[i] = generator.applyAsLong(i);
    }

    public static void parallelSetAll(long[] array, java.util.function.IntToLongFunction generator) {
        setAll(array, generator);
    }

    public static void setAll(double[] array, java.util.function.IntToDoubleFunction generator) {
        for (int i = 0; i < array.length; i++) array[i] = generator.applyAsDouble(i);
    }

    public static void parallelSetAll(double[] array, java.util.function.IntToDoubleFunction generator) {
        setAll(array, generator);
    }

    // Arrays.parallelSort (sequential fallback)
    public static <T> void parallelSort(T[] array) {
        Arrays.sort(array);
    }

    public static <T> void parallelSort(T[] array, Comparator<? super T> cmp) {
        Arrays.sort(array, cmp);
    }

    public static void parallelSort(int[] array) { Arrays.sort(array); }
    public static void parallelSort(long[] array) { Arrays.sort(array); }
    public static void parallelSort(double[] array) { Arrays.sort(array); }

    // Integer / Long / Double static helpers added in Java 8
    public static int sum(int a, int b) { return a + b; }
    public static int max(int a, int b) { return a >= b ? a : b; }
    public static int min(int a, int b) { return a <= b ? a : b; }
    public static long sum(long a, long b) { return a + b; }
    public static long max(long a, long b) { return a >= b ? a : b; }
    public static long min(long a, long b) { return a <= b ? a : b; }
    public static double sum(double a, double b) { return a + b; }
    public static double max(double a, double b) { return Math.max(a, b); }
    public static double min(double a, double b) { return Math.min(a, b); }

    public static int compareUnsigned(int x, int y) {
        return Integer.compare(x ^ Integer.MIN_VALUE, y ^ Integer.MIN_VALUE);
    }

    public static int divideUnsigned(int dividend, int divisor) {
        if (divisor == 0) throw new ArithmeticException("/ by zero");
        if (dividend >= 0 && divisor > 0) return dividend / divisor;
        long q = (dividend & 0xffffffffL) / (divisor & 0xffffffffL);
        return (int) q;
    }

    public static int remainderUnsigned(int dividend, int divisor) {
        if (divisor == 0) throw new ArithmeticException("/ by zero");
        if (dividend >= 0 && divisor > 0) return dividend % divisor;
        long r = (dividend & 0xffffffffL) % (divisor & 0xffffffffL);
        return (int) r;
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
        long q = divideUnsigned(dividend, divisor);
        return dividend - q * divisor;
    }

    // Math exact / floor helpers added in Java 8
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
        int r = x - floorDiv(x, y) * y;
        return r;
    }

    public static long floorMod(long x, long y) {
        long r = x - floorDiv(x, y) * y;
        return r;
    }

    // Convenience for Main's on-screen shim check
    public static List<String> demoList() {
        List<String> list = new ArrayList<String>();
        list.add("stone");
        list.add("dirt");
        return list;
    }
}
