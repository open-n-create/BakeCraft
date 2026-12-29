package bakecraft.shim.time.format;

import bakecraft.shim.time.temporal.TemporalField;

import java.util.ArrayList;
import java.util.List;

/** See bakecraft.shim.time.Duration for why this shim exists. */
public final class DateTimeFormatterBuilder {
    private final List<DateTimeFormatter.Part> parts =
        new ArrayList<DateTimeFormatter.Part>();

    public DateTimeFormatterBuilder() {
    }

    public DateTimeFormatterBuilder appendValue(TemporalField field) {
        parts.add(new DateTimeFormatter.Part(field, 1, 19));
        return this;
    }

    public DateTimeFormatterBuilder appendValue(TemporalField field, int width) {
        parts.add(new DateTimeFormatter.Part(field, width, width));
        return this;
    }

    public DateTimeFormatterBuilder appendValue(TemporalField field,
                                                int minWidth, int maxWidth,
                                                SignStyle signStyle) {
        parts.add(new DateTimeFormatter.Part(field, minWidth, maxWidth));
        return this;
    }

    public DateTimeFormatterBuilder appendLiteral(char literal) {
        parts.add(new DateTimeFormatter.Part(String.valueOf(literal)));
        return this;
    }

    public DateTimeFormatterBuilder appendLiteral(String literal) {
        parts.add(new DateTimeFormatter.Part(literal));
        return this;
    }

    public DateTimeFormatter toFormatter() {
        return new DateTimeFormatter(
            new ArrayList<DateTimeFormatter.Part>(parts));
    }
}
