package javax.naming;
public class NameClassPair {
    private String name, className;
    public NameClassPair(String name, String className) { this.name=name; this.className=className; }
    public String getName() { return name; }
    public String getClassName() { return className; }
    public void setName(String n) { name=n; }
    public void setClassName(String c) { className=c; }
    public String getNameInNamespace() { return name; }
    public void setNameInNamespace(String n) { name=n; }
}
