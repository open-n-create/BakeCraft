package bakecraft.shim.time;

import java.io.Serializable;

/** See Duration for why this shim exists. */
public final class Instant implements Comparable<Instant>, Serializable {
    private static final long serialVersionUID = 1L;

    public static final Instant EPOCH = new Instant(0, 0);

    private final long epochSecond;
    private final int nano;

    private Instant(long epochSecond, int nano) {
        this.epochSecond = epochSecond;
        this.nano = nano;
    }

    public static Instant now() {
        return ofEpochMilli(System.currentTimeMillis());
    }

    public static Instant ofEpochSecond(long epochSecond) {
        return new Instant(epochSecond, 0);
    }

    public static Instant ofEpochSecond(long epochSecond, long nanoAdjustment) {
        long s = epochSecond + nanoAdjustment / 1000000000L;
        long n = nanoAdjustment % 1000000000L;
        if (n < 0) {
            n += 1000000000L;
            s -= 1;
        }
        return new Instant(s, (int) n);
    }

    public static Instant ofEpochMilli(long epochMilli) {
        long s = epochMilli / 1000L;
        long m = epochMilli % 1000L;
        if (m < 0) {
            m += 1000L;
            s -= 1;
        }
        return new Instant(s, (int) (m * 1000000L));
    }

    public long getEpochSecond() {
        return epochSecond;
    }

    public int getNano() {
        return nano;
    }

    public long toEpochMilli() {
        return epochSecond * 1000L + nano / 1000000L;
    }

    public Instant plusSeconds(long seconds) {
        return new Instant(epochSecond + seconds, nano);
    }

    public Instant minusSeconds(long seconds) {
        return new Instant(epochSecond - seconds, nano);
    }

    public Instant plusMillis(long millis) {
        return ofEpochSecond(epochSecond, (long) nano + millis * 1000000L);
    }

    public Instant minusMillis(long millis) {
        return plusMillis(-millis);
    }

    public Instant plusNanos(long nanos) {
        return ofEpochSecond(epochSecond, (long) nano + nanos);
    }

    public Instant minusNanos(long nanos) {
        return plusNanos(-nanos);
    }

    public boolean isAfter(Instant other) {
        return compareTo(other) > 0;
    }

    public boolean isBefore(Instant other) {
        return compareTo(other) < 0;
    }

    public int compareTo(Instant other) {
        if (epochSecond != other.epochSecond) {
            return epochSecond < other.epochSecond ? -1 : 1;
        }
        return nano < other.nano ? -1 : (nano == other.nano ? 0 : 1);
    }

    public boolean equals(Object o) {
        if (!(o instanceof Instant)) return false;
        Instant i = (Instant) o;
        return epochSecond == i.epochSecond && nano == i.nano;
    }

    public int hashCode() {
        return (int) (epochSecond ^ (epochSecond >>> 32)) * 31 + nano;
    }

    public String toString() {
        return "Instant(epochSecond=" + epochSecond + ", nano=" + nano + ")";
    }
}
