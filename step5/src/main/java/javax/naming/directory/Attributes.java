package javax.naming.directory;
import javax.naming.NamingEnumeration;
public interface Attributes extends Cloneable {
    int size(); Attribute get(String attrID);
    NamingEnumeration<? extends Attribute> getAll();
    NamingEnumeration<String> getIDs();
    Attribute put(String attrID, Object val);
    Attribute put(Attribute attr);
    Attribute remove(String attrID);
    Object clone(); boolean isCaseIgnored();
}
