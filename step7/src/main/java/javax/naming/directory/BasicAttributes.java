package javax.naming.directory;
import java.util.HashMap;
import java.util.Map;
import javax.naming.NamingEnumeration;
public class BasicAttributes implements Attributes {
    private final Map<String, Attribute> map = new HashMap<String, Attribute>();
    public BasicAttributes() {}
    public BasicAttributes(boolean ignoreCase) {}
    public BasicAttributes(String attrID, Object val) { put(attrID, val); }
    public int size() { return map.size(); }
    public Attribute get(String attrID) { return map.get(attrID); }
    public NamingEnumeration<Attribute> getAll() {
        return (NamingEnumeration) new BasicAttribute.Enum(new java.util.ArrayList<Object>(map.values()));
    }
    public NamingEnumeration<String> getIDs() {
        return (NamingEnumeration) new BasicAttribute.Enum(new java.util.ArrayList<Object>(map.keySet()));
    }
    public Attribute put(String attrID, Object val) {
        return put(new BasicAttribute(attrID, val));
    }
    public Attribute put(Attribute attr) { return map.put(attr.getID(), attr); }
    public Attribute remove(String attrID) { return map.remove(attrID); }
    public Object clone() {
        BasicAttributes b = new BasicAttributes();
        b.map.putAll(map);
        return b;
    }
    public boolean isCaseIgnored() { return false; }
}
