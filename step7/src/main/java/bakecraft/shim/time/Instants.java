package bakecraft.shim.time;

import java.util.Date;

/**
 * Helpers for JDK methods whose descriptor mentions java.time but
 * whose owner does not - the remapper rewrites the descriptor, so the
 * real JDK method no longer matches. Vanilla's one case is
 * DetectedVersion: Date.from(ZonedDateTime.parse(build_time)
 * .toInstant()). RewriteMethodVisitor retargets it here.
 */
public final class Instants {
    private Instants() {}

    public static Date dateFrom(Instant instant) {
        return new Date(instant.toEpochMilli());
    }
}
