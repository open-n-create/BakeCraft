package bakecraft.shim.time;

import java.io.Serializable;
import java.util.Calendar;
import java.util.TimeZone;

/**
 * See Duration for why this shim exists. Vanilla's only use is
 * DetectedVersion parsing version.json's build_time
 * (e.g. "2021-01-14T16:05:32+00:00") and calling toInstant(), so
 * parse() handles ISO offset date-times and toInstant() is exact.
 */
public final class ZonedDateTime implements Serializable {
    private static final long serialVersionUID = 1L;

    private final long epochMilli;

    private ZonedDateTime(long epochMilli) {
        this.epochMilli = epochMilli;
    }

    public static ZonedDateTime parse(CharSequence text) {
        String s = text.toString().trim();
        // yyyy-MM-ddTHH:mm[:ss[.fraction]](Z|+HH:mm|-HH:mm|+HHmm|+HH)
        int t = s.indexOf('T');
        if (t < 0) throw new IllegalArgumentException("Cannot parse: " + s);
        String date = s.substring(0, t);
        String rest = s.substring(t + 1);

        int offsetMinutes = 0;
        String time = rest;
        if (rest.endsWith("Z") || rest.endsWith("z")) {
            time = rest.substring(0, rest.length() - 1);
        } else {
            int sign = Math.max(rest.lastIndexOf('+'), rest.lastIndexOf('-'));
            if (sign > 0) {
                time = rest.substring(0, sign);
                String off = rest.substring(sign + 1).replace(":", "");
                int oh = Integer.parseInt(off.substring(0, 2));
                int om = off.length() >= 4
                    ? Integer.parseInt(off.substring(2, 4)) : 0;
                offsetMinutes = oh * 60 + om;
                if (rest.charAt(sign) == '-') offsetMinutes = -offsetMinutes;
            }
        }

        String[] d = date.split("-");
        int year = Integer.parseInt(d[0]);
        int month = Integer.parseInt(d[1]);
        int day = Integer.parseInt(d[2]);

        int fracMillis = 0;
        int dot = time.indexOf('.');
        if (dot >= 0) {
            String frac = time.substring(dot + 1);
            time = time.substring(0, dot);
            while (frac.length() < 3) frac += "0";
            fracMillis = Integer.parseInt(frac.substring(0, 3));
        }
        String[] hms = time.split(":");
        int hour = Integer.parseInt(hms[0]);
        int minute = hms.length > 1 ? Integer.parseInt(hms[1]) : 0;
        int second = hms.length > 2 ? Integer.parseInt(hms[2]) : 0;

        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.clear();
        c.set(year, month - 1, day, hour, minute, second);
        c.set(Calendar.MILLISECOND, fracMillis);
        return new ZonedDateTime(
            c.getTimeInMillis() - (long) offsetMinutes * 60000L);
    }

    public Instant toInstant() {
        return Instant.ofEpochMilli(epochMilli);
    }

    public String toString() {
        return "ZonedDateTime(epochMilli=" + epochMilli + ")";
    }
}
