package bakecraft.shim.time;

import bakecraft.shim.time.temporal.ChronoField;
import bakecraft.shim.time.temporal.TemporalField;

import java.io.Serializable;
import java.util.Calendar;

/**
 * See Duration for why this shim exists. Vanilla uses
 * LocalDate.now().get(MONTH_OF_YEAR / DAY_OF_MONTH) for the Halloween
 * checks in Bat/Zombie/AbstractSkeleton, so now() is local time via
 * Calendar, matching java.time semantics.
 */
public final class LocalDate implements Comparable<LocalDate>, Serializable {
    private static final long serialVersionUID = 1L;

    private final int year;
    private final int month; // 1..12
    private final int day;   // 1..31

    private LocalDate(int year, int month, int day) {
        this.year = year;
        this.month = month;
        this.day = day;
    }

    public static LocalDate now() {
        Calendar c = Calendar.getInstance();
        return new LocalDate(c.get(Calendar.YEAR),
                             c.get(Calendar.MONTH) + 1,
                             c.get(Calendar.DAY_OF_MONTH));
    }

    public static LocalDate of(int year, int month, int dayOfMonth) {
        return new LocalDate(year, month, dayOfMonth);
    }

    public int getYear() {
        return year;
    }

    public int getMonthValue() {
        return month;
    }

    public int getDayOfMonth() {
        return day;
    }

    public int get(TemporalField field) {
        if (field == ChronoField.YEAR || field == ChronoField.YEAR_OF_ERA) {
            return year;
        }
        if (field == ChronoField.MONTH_OF_YEAR) return month;
        if (field == ChronoField.DAY_OF_MONTH) return day;
        if (field == ChronoField.ERA) return year > 0 ? 1 : 0;
        throw new IllegalArgumentException("Unsupported field: " + field);
    }

    public int compareTo(LocalDate other) {
        if (year != other.year) return year < other.year ? -1 : 1;
        if (month != other.month) return month < other.month ? -1 : 1;
        return day < other.day ? -1 : (day == other.day ? 0 : 1);
    }

    public boolean equals(Object o) {
        if (!(o instanceof LocalDate)) return false;
        LocalDate d = (LocalDate) o;
        return year == d.year && month == d.month && day == d.day;
    }

    public int hashCode() {
        return (year * 372 + month * 31 + day);
    }

    public String toString() {
        return year + "-" + (month < 10 ? "0" : "") + month
             + "-" + (day < 10 ? "0" : "") + day;
    }
}
