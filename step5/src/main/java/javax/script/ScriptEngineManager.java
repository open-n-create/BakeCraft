package javax.script;

import java.util.ArrayList;
import java.util.List;

/**
 * No script engines are installed in the AOT build, so every lookup
 * returns null / empty. log4j's ScriptManager handles that path.
 */
public class ScriptEngineManager {
    private Bindings globalScope = new SimpleBindings();

    public ScriptEngineManager() {
    }

    public ScriptEngineManager(ClassLoader loader) {
    }

    public ScriptEngine getEngineByName(String shortName) {
        return null;
    }

    public ScriptEngine getEngineByExtension(String extension) {
        return null;
    }

    public ScriptEngine getEngineByMimeType(String mimeType) {
        return null;
    }

    public List<ScriptEngineFactory> getEngineFactories() {
        return new ArrayList<ScriptEngineFactory>();
    }

    public void registerEngineName(String name, ScriptEngineFactory factory) {
    }

    public void registerEngineMimeType(String type, ScriptEngineFactory factory) {
    }

    public void registerEngineExtension(String extension,
                                        ScriptEngineFactory factory) {
    }

    public void setBindings(Bindings bindings) {
        globalScope = bindings;
    }

    public Bindings getBindings() {
        return globalScope;
    }

    public void put(String key, Object value) {
        globalScope.put(key, value);
    }

    public Object get(String key) {
        return globalScope.get(key);
    }
}
