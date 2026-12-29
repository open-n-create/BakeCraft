package javax.naming.spi;
import javax.naming.NamingException;
/** Minimal stub: BakeCraft has no JNDI. Patchy only needs the builder
 *  registration to exist so its blocked-servers guard can install. */
public final class NamingManager {
    private static InitialContextFactoryBuilder builder;
    private NamingManager() {}
    public static void setInitialContextFactoryBuilder(InitialContextFactoryBuilder b)
            throws NamingException {
        if (builder != null) throw new NamingException("builder already set");
        builder = b;
    }
    public static boolean hasInitialContextFactoryBuilder() { return builder != null; }
    public static InitialContextFactoryBuilder getInitialContextFactoryBuilder() {
        return builder;
    }
}
