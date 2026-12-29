package bakecraft.shim.time.temporal;

/** See bakecraft.shim.time.Duration for why this shim exists. */
public enum ChronoField implements TemporalField {
    NANO_OF_SECOND(false, true),
    NANO_OF_DAY(false, true),
    MICRO_OF_SECOND(false, true),
    MICRO_OF_DAY(false, true),
    MILLI_OF_SECOND(false, true),
    MILLI_OF_DAY(false, true),
    SECOND_OF_MINUTE(false, true),
    SECOND_OF_DAY(false, true),
    MINUTE_OF_HOUR(false, true),
    MINUTE_OF_DAY(false, true),
    HOUR_OF_AMPM(false, true),
    CLOCK_HOUR_OF_AMPM(false, true),
    HOUR_OF_DAY(false, true),
    CLOCK_HOUR_OF_DAY(false, true),
    AMPM_OF_DAY(false, true),
    DAY_OF_WEEK(true, false),
    ALIGNED_DAY_OF_WEEK_IN_MONTH(true, false),
    ALIGNED_DAY_OF_WEEK_IN_YEAR(true, false),
    DAY_OF_MONTH(true, false),
    DAY_OF_YEAR(true, false),
    EPOCH_DAY(true, false),
    ALIGNED_WEEK_OF_MONTH(true, false),
    ALIGNED_WEEK_OF_YEAR(true, false),
    MONTH_OF_YEAR(true, false),
    PROLEPTIC_MONTH(true, false),
    YEAR_OF_ERA(true, false),
    YEAR(true, false),
    ERA(true, false),
    INSTANT_SECONDS(false, true),
    OFFSET_SECONDS(false, false);

    private final boolean dateBased;
    private final boolean timeBased;

    ChronoField(boolean dateBased, boolean timeBased) {
        this.dateBased = dateBased;
        this.timeBased = timeBased;
    }

    public boolean isDateBased() {
        return dateBased;
    }

    public boolean isTimeBased() {
        return timeBased;
    }
}
