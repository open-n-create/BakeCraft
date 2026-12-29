package javax.naming.directory;
import javax.naming.NamingEnumeration;
import javax.naming.NamingException;
public interface Attribute extends Cloneable {
    String getID();
    NamingEnumeration<?> getAll() throws NamingException;
    Object get() throws NamingException;
    int size();
    Object get(int i) throws NamingException;
    boolean contains(Object attrVal);
    boolean add(Object attrVal);
    boolean remove(Object attrVal);
    void clear();
    Object remove(int i);
    boolean add(int i, Object attrVal);
    Object set(int i, Object attrVal);
    Object clone();
    boolean isOrdered();
}
