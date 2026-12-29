package javax.script;

public class ScriptException extends Exception {
    private static final long serialVersionUID = 1L;

    public ScriptException(String message) {
        super(message);
    }

    public ScriptException(Exception e) {
        super(e);
    }

    public ScriptException(String message, String fileName, int lineNumber) {
        super(message);
    }

    public ScriptException(String message, String fileName, int lineNumber,
                           int columnNumber) {
        super(message);
    }

    public String getFileName() { return null; }
    public int getLineNumber() { return -1; }
    public int getColumnNumber() { return -1; }
}
