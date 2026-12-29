package bakecraft.shim.time.temporal;

/** See bakecraft.shim.time.Duration for why this shim exists. */
public interface TemporalField {
    boolean isDateBased();

    boolean isTimeBased();
}
