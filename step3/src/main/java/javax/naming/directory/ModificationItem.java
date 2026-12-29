package javax.naming.directory;
public class ModificationItem {
    private final int op; private final Attribute attr;
    public ModificationItem(int op, Attribute attr) { this.op=op; this.attr=attr; }
    public int getModificationOp() { return op; }
    public Attribute getAttribute() { return attr; }
}
