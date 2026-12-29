package javax.script;

import java.util.Map;

/**
 * Minimal javax.script stub. The MobiVM runtime has no javax.script at
 * all, but log4j-core's AbstractConfiguration unconditionally creates a
 * ScriptManager, whose constructor builds a ScriptEngineManager - so
 * plain logger startup died with NoClassDefFoundError on device
 * (Step 3 XR screenshot). These stubs provide the API surface with no
 * script engines installed: getEngineByName returns null, which log4j
 * already handles ("No ScriptEngine found for language ..."). Scripts
 * in a log4j config will not run; the default config has none.
 */
public interface Bindings extends Map<String, Object> {
    Object put(String name, Object value);
}
