package javax.naming;
import java.util.Enumeration;
public interface Name extends Cloneable {
    int size(); boolean isEmpty(); Enumeration<String> getAll();
    String get(int posn); Name getPrefix(int posn); Name getSuffix(int posn);
    boolean startsWith(Name n); boolean endsWith(Name n);
    Name addAll(Name suffix) throws InvalidNameException;
    Name addAll(int posn, Name n) throws InvalidNameException;
    Name add(String comp) throws InvalidNameException;
    Name add(int posn, String comp) throws InvalidNameException;
    Object remove(int posn) throws InvalidNameException;
    Object clone(); int compareTo(Object obj);
}
