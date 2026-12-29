package javax.script;

import java.util.HashMap;
import java.util.Map;

public class SimpleBindings extends HashMap<String, Object> implements Bindings {
    private static final long serialVersionUID = 1L;

    public SimpleBindings() {
        super();
    }

    public SimpleBindings(Map<String, Object> map) {
        super(map);
    }

    @Override
    public Object put(String name, Object value) {
        if (name == null) throw new NullPointerException("name is null");
        if (name.length() == 0) throw new IllegalArgumentException("name is empty");
        return super.put(name, value);
    }

    @Override
    public void putAll(Map<? extends String, ?> toMerge) {
        for (Map.Entry<? extends String, ?> e : toMerge.entrySet()) {
            put(e.getKey(), e.getValue());
        }
    }
}
