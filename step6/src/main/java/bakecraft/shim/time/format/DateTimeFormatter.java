package bakecraft.shim.time.format;

import bakecraft.shim.time.LocalDateTime;
import bakecraft.shim.time.temporal.TemporalField;

import java.util.List;

/**
 * See bakecraft.shim.time.Duration for why this shim exists. Holds the
 * parts DateTimeFormatterBuilder recorded; vanilla's formatter is the
 * LevelStorageSource backup timestamp
 * (YEAR-MONTH-DAY_HOUR-MINUTE-SECOND, zero-padded).
 */
public final class DateTimeFormatter {
    static final class Part {
        final TemporalField field; // null for literals
        final String literal;
        final int minWidth;
        final int maxWidth;

        Part(TemporalField field, int minWidth, int maxWidth) {
            this.field = field;
            this.literal = null;
            this.minWidth = minWidth;
            this.maxWidth = maxWidth;
        }

        Part(String literal) {
            this.field = null;
            this.literal = literal;
            this.minWidth = 0;
            this.maxWidth = 0;
        }
    }

    private final List<Part> parts;

    DateTimeFormatter(List<Part> parts) {
        this.parts = parts;
    }

    public String format(LocalDateTime dateTime) {
        StringBuilder sb = new StringBuilder();
        for (Part p : parts) {
            if (p.field == null) {
                sb.append(p.literal);
            } else {
                String v = String.valueOf(dateTime.get(p.field));
                for (int i = v.length(); i < p.minWidth; i++) sb.append('0');
                sb.append(v);
            }
        }
        return sb.toString();
    }
}
