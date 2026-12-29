package bakecraft.shim.time;

import bakecraft.shim.time.format.DateTimeFormatter;
import bakecraft.shim.time.temporal.ChronoField;
import bakecraft.shim.time.temporal.TemporalField;

import java.io.Serializable;
import java.util.Calendar;

/**
 * See Duration for why this shim exists. Vanilla uses
 * LocalDateTime.now().format(formatter) for world backup folder names
 * (LevelStorageSource), so now() is local time via Calendar.
 */
public final class LocalDateTime implements Comparable<LocalDateTime>, Serializable {
    private static final long serialVersionUID = 1L;

    private final int year;
    private final int month;
    private final int day;
    private final int hour;
    private final int minute;
    private final int second;
    private final int nano;

    private LocalDateTime(int year, int month, int day,
                          int hour, int minute, int second, int nano) {
        this.year = year;
        this.month = month;
        this.day = day;
        this.hour = hour;
        this.minute = minute;
        this.second = second;
        this.nano = nano;
    }

    public static LocalDateTime now() {
        Calendar c = Calendar.getInstance();
        return new LocalDateTime(c.get(Calendar.YEAR),
                                 c.get(Calendar.MONTH) + 1,
                                 c.get(Calendar.DAY_OF_MONTH),
                                 c.get(Calendar.HOUR_OF_DAY),
                                 c.get(Calendar.MINUTE),
                                 c.get(Calendar.SECOND),
                                 c.get(Calendar.MILLISECOND) * 1000000);
    }

    public static LocalDateTime of(int year, int month, int dayOfMonth,
                                   int hour, int minute) {
        return new LocalDateTime(year, month, dayOfMonth, hour, minute, 0, 0);
    }

    public static LocalDateTime of(int year, int month, int dayOfMonth,
                                   int hour, int minute, int second) {
        return new LocalDateTime(year, month, dayOfMonth, hour, minute, second, 0);
    }

    public int getYear() { return year; }
    public int getMonthValue() { return month; }
    public int getDayOfMonth() { return day; }
    public int getHour() { return hour; }
    public int getMinute() { return minute; }
    public int getSecond() { return second; }
    public int getNano() { return nano; }

    public int get(TemporalField field) {
        if (field == ChronoField.YEAR || field == ChronoField.YEAR_OF_ERA) return year;
        if (field == ChronoField.MONTH_OF_YEAR) return month;
        if (field == ChronoField.DAY_OF_MONTH) return day;
        if (field == ChronoField.HOUR_OF_DAY) return hour;
        if (field == ChronoField.MINUTE_OF_HOUR) return minute;
        if (field == ChronoField.SECOND_OF_MINUTE) return second;
        if (field == ChronoField.NANO_OF_SECOND) return nano;
        if (field == ChronoField.MILLI_OF_SECOND) return nano / 1000000;
        if (field == ChronoField.AMPM_OF_DAY) return hour < 12 ? 0 : 1;
        if (field == ChronoField.HOUR_OF_AMPM) return hour % 12;
        if (field == ChronoField.ERA) return year > 0 ? 1 : 0;
        throw new IllegalArgumentException("Unsupported field: " + field);
    }

    public String format(DateTimeFormatter formatter) {
        return formatter.format(this);
    }

    public int compareTo(LocalDateTime other) {
        int[] a = {year, month, day, hour, minute, second, nano};
        int[] b = {other.year, other.month, other.day, other.hour,
                   other.minute, other.second, other.nano};
        for (int i = 0; i < a.length; i++) {
            if (a[i] != b[i]) return a[i] < b[i] ? -1 : 1;
        }
        return 0;
    }

    public boolean equals(Object o) {
        return o instanceof LocalDateTime && compareTo((LocalDateTime) o) == 0;
    }

    public int hashCode() {
        return ((((year * 372 + month * 31 + day) * 24 + hour) * 60
                 + minute) * 60 + second) * 31 + nano;
    }

    public String toString() {
        return year + "-" + pad(month) + "-" + pad(day)
             + "T" + pad(hour) + ":" + pad(minute) + ":" + pad(second);
    }

    private static String pad(int v) {
        return v < 10 ? "0" + v : String.valueOf(v);
    }
}
