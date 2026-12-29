package javax.script;

import java.io.Reader;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;

public class SimpleScriptContext implements ScriptContext {
    protected Bindings engineScope = new SimpleBindings();
    protected Bindings globalScope;
    protected Reader reader;
    protected Writer writer;
    protected Writer errorWriter;

    public void setBindings(Bindings bindings, int scope) {
        if (scope == ENGINE_SCOPE) {
            if (bindings == null) throw new NullPointerException("Engine scope Bindings cannot be null");
            engineScope = bindings;
        } else if (scope == GLOBAL_SCOPE) {
            globalScope = bindings;
        } else {
            throw new IllegalArgumentException("Invalid scope value");
        }
    }

    public Bindings getBindings(int scope) {
        if (scope == ENGINE_SCOPE) return engineScope;
        if (scope == GLOBAL_SCOPE) return globalScope;
        throw new IllegalArgumentException("Invalid scope value");
    }

    public void setAttribute(String name, Object value, int scope) {
        Bindings b = getBindings(scope);
        if (b != null) b.put(name, value);
    }

    public Object getAttribute(String name, int scope) {
        Bindings b = getBindings(scope);
        return b == null ? null : b.get(name);
    }

    public Object removeAttribute(String name, int scope) {
        Bindings b = getBindings(scope);
        return b == null ? null : b.remove(name);
    }

    public Object getAttribute(String name) {
        if (engineScope != null && engineScope.containsKey(name)) {
            return engineScope.get(name);
        }
        if (globalScope != null && globalScope.containsKey(name)) {
            return globalScope.get(name);
        }
        return null;
    }

    public int getAttributesScope(String name) {
        if (engineScope != null && engineScope.containsKey(name)) return ENGINE_SCOPE;
        if (globalScope != null && globalScope.containsKey(name)) return GLOBAL_SCOPE;
        return -1;
    }

    public Writer getWriter() { return writer; }
    public void setWriter(Writer writer) { this.writer = writer; }
    public Writer getErrorWriter() { return errorWriter; }
    public void setErrorWriter(Writer writer) { this.errorWriter = writer; }
    public Reader getReader() { return reader; }
    public void setReader(Reader reader) { this.reader = reader; }

    public List<Integer> getScopes() {
        List<Integer> scopes = new ArrayList<Integer>();
        scopes.add(Integer.valueOf(ENGINE_SCOPE));
        scopes.add(Integer.valueOf(GLOBAL_SCOPE));
        return scopes;
    }
}
