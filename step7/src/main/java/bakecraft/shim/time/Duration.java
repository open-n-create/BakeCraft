package bakecraft.shim.time;

import java.io.Serializable;

/**
 * BakeCraft java.time shim: RoboVM's runtime has no java.time at all
 * (XR Step 6: NoClassDefFoundError java/time/Duration in
 * SharedConstants.<clinit>, which cascaded into every bootstrap
 * section). The shim remapper rewrites java/time/* references in
 * vanilla + libraries to bakecraft/shim/time/*, same pattern as the
 * java.util.function/stream shim. Only the surface vanilla 1.16.5 +
 * its libraries actually reference is implemented (audited against
 * the transformed fat jar), plus the obvious neighbouring factories
 * so the next step does not re-hit the same wall one method later.
 */
public final class Duration implements Comparable<Duration>, Serializable {
    private static final long serialVersionUID = 1L;

    public static final Duration ZERO = new Duration(0, 0);

    private final long seconds;
    private final int nanos; // 0..999,999,999, sign carried by seconds

    private Duration(long seconds, int nanos) {
        this.seconds = seconds;
        this.nanos = nanos;
    }

    private static Duration of(long seconds, long nanos) {
        long s = seconds + nanos / 1000000000L;
        long n = nanos % 1000000000L;
        if (n < 0) {
            n += 1000000000L;
            s -= 1;
        }
        return new Duration(s, (int) n);
    }

    public static Duration ofDays(long days) {
        return of(days * 86400L, 0);
    }

    public static Duration ofHours(long hours) {
        return of(hours * 3600L, 0);
    }

    public static Duration ofMinutes(long minutes) {
        return of(minutes * 60L, 0);
    }

    public static Duration ofSeconds(long seconds) {
        return of(seconds, 0);
    }

    public static Duration ofSeconds(long seconds, long nanoAdjustment) {
        return of(seconds, nanoAdjustment);
    }

    public static Duration ofMillis(long millis) {
        return of(millis / 1000L, (millis % 1000L) * 1000000L);
    }

    public static Duration ofNanos(long nanos) {
        return of(0, nanos);
    }

    public long getSeconds() {
        return seconds;
    }

    public int getNano() {
        return nanos;
    }

    public boolean isZero() {
        return seconds == 0 && nanos == 0;
    }

    public boolean isNegative() {
        return seconds < 0;
    }

    public Duration plus(Duration other) {
        return of(seconds + other.seconds, (long) nanos + other.nanos);
    }

    public Duration minus(Duration other) {
        return of(seconds - other.seconds, (long) nanos - other.nanos);
    }

    public Duration plusMillis(long millis) {
        return plus(ofMillis(millis));
    }

    public Duration plusSeconds(long secs) {
        return of(seconds + secs, nanos);
    }

    public Duration minusMillis(long millis) {
        return minus(ofMillis(millis));
    }

    public Duration minusSeconds(long secs) {
        return of(seconds - secs, nanos);
    }

    public Duration negated() {
        return of(-seconds - (nanos == 0 ? 0 : 1),
                  nanos == 0 ? 0 : 1000000000L - nanos);
    }

    public Duration abs() {
        return isNegative() ? negated() : this;
    }

    public long toDays() {
        return toHours() / 24L;
    }

    public long toHours() {
        return toMinutes() / 60L;
    }

    public long toMinutes() {
        return seconds / 60L;
    }

    public long toMillis() {
        return seconds * 1000L + nanos / 1000000L;
    }

    public long toNanos() {
        return seconds * 1000000000L + nanos;
    }

    public int compareTo(Duration other) {
        if (seconds != other.seconds) {
            return seconds < other.seconds ? -1 : 1;
        }
        return nanos < other.nanos ? -1 : (nanos == other.nanos ? 0 : 1);
    }

    public boolean equals(Object o) {
        if (!(o instanceof Duration)) return false;
        Duration d = (Duration) o;
        return seconds == d.seconds && nanos == d.nanos;
    }

    public int hashCode() {
        return (int) (seconds ^ (seconds >>> 32)) * 31 + nanos;
    }

    public String toString() {
        if (isZero()) return "PT0S";
        StringBuilder sb = new StringBuilder();
        if (isNegative()) sb.append('-');
        Duration a = abs();
        sb.append("PT");
        long h = a.toHours();
        long m = a.toMinutes() % 60L;
        long s = a.seconds % 60L;
        if (h != 0) sb.append(h).append('H');
        if (m != 0) sb.append(m).append('M');
        if (s != 0 || a.nanos != 0 || (h == 0 && m == 0)) {
            sb.append(s);
            if (a.nanos != 0) {
                String frac = String.valueOf(a.nanos + 1000000000L).substring(1);
                int end = frac.length();
                while (end > 0 && frac.charAt(end - 1) == '0') end--;
                sb.append('.').append(frac.substring(0, end));
            }
            sb.append('S');
        }
        return sb.toString();
    }
}
