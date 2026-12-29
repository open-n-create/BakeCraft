package javax.naming.directory;
import javax.naming.Binding;
public class SearchResult extends Binding {
    private Attributes attributes;
    private boolean relative = true;
    public SearchResult(String name, Object obj, Attributes attrs) {
        super(name, obj); this.attributes = attrs;
    }
    public SearchResult(String name, String className, Object obj, Attributes attrs) {
        super(name, className, obj); this.attributes = attrs;
    }
    public Attributes getAttributes() { return attributes; }
    public void setAttributes(Attributes a) { attributes=a; }
    public boolean isRelative() { return relative; }
    public void setRelative(boolean r) { relative=r; }
}
