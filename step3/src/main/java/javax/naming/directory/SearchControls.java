package javax.naming.directory;
public class SearchControls {
    public static final int OBJECT_SCOPE = 0;
    public static final int ONELEVEL_SCOPE = 1;
    public static final int SUBTREE_SCOPE = 2;
    private int scope = ONELEVEL_SCOPE;
    private long countLimit, timeLimit;
    private String[] returningAttributes;
    private boolean derefLinkFlag, returningObjFlag;
    public SearchControls() {}
    public SearchControls(int scope, long countLimit, int timeLimit,
            String[] attrs, boolean returningObj, boolean deref) {
        this.scope=scope; this.countLimit=countLimit; this.timeLimit=timeLimit;
        this.returningAttributes=attrs; this.returningObjFlag=returningObj;
        this.derefLinkFlag=deref;
    }
    public int getSearchScope() { return scope; }
    public void setSearchScope(int s) { scope=s; }
    public long getCountLimit() { return countLimit; }
    public void setCountLimit(long l) { countLimit=l; }
    public int getTimeLimit() { return (int) timeLimit; }
    public void setTimeLimit(int l) { timeLimit=l; }
    public String[] getReturningAttributes() { return returningAttributes; }
    public void setReturningAttributes(String[] a) { returningAttributes=a; }
    public boolean getReturningObjFlag() { return returningObjFlag; }
    public void setReturningObjFlag(boolean b) { returningObjFlag=b; }
    public boolean getDerefLinkFlag() { return derefLinkFlag; }
    public void setDerefLinkFlag(boolean b) { derefLinkFlag=b; }
}
