package javax.naming.directory;
import java.util.ArrayList;
import java.util.List;
import javax.naming.NamingEnumeration;
import javax.naming.NamingException;
public class BasicAttribute implements Attribute {
    private final String id;
    private final List<Object> values = new ArrayList<Object>();
    public BasicAttribute(String id) { this.id = id; }
    public BasicAttribute(String id, Object value) { this.id = id; values.add(value); }
    public String getID() { return id; }
    public NamingEnumeration<Object> getAll() { return new Enum(values); }
    public Object get() throws NamingException {
        if (values.isEmpty()) throw new NamingException("no value");
        return values.get(0);
    }
    public int size() { return values.size(); }
    public Object get(int i) { return values.get(i); }
    public boolean contains(Object v) { return values.contains(v); }
    public boolean add(Object v) { return values.add(v); }
    public boolean remove(Object v) { return values.remove(v); }
    public void clear() { values.clear(); }
    public Object remove(int i) { return values.remove(i); }
    public boolean add(int i, Object v) { values.add(i, v); return true; }
    public Object set(int i, Object v) { return values.set(i, v); }
    public Object clone() {
        BasicAttribute b = new BasicAttribute(id);
        b.values.addAll(values);
        return b;
    }
    public boolean isOrdered() { return false; }
    static final class Enum implements NamingEnumeration<Object> {
        private final List<Object> list; private int i;
        Enum(List<Object> l) { list = l; }
        public boolean hasMoreElements() { return i < list.size(); }
        public Object nextElement() { return list.get(i++); }
        public Object next() { return nextElement(); }
        public boolean hasMore() { return hasMoreElements(); }
        public void close() {}
    }
}
