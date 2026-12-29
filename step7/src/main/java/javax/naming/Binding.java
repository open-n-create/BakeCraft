package javax.naming;
public class Binding extends NameClassPair {
    private Object obj;
    public Binding(String name, Object obj) { super(name, obj==null?null:obj.getClass().getName()); this.obj=obj; }
    public Binding(String name, String className, Object obj) { super(name,className); this.obj=obj; }
    public Object getObject() { return obj; }
    public void setObject(Object o) { obj=o; }
}
