package javax.script;

public abstract class CompiledScript {
    public abstract Object eval(ScriptContext context) throws ScriptException;

    public Object eval(Bindings bindings) throws ScriptException {
        ScriptContext ctx = getEngine().getContext();
        Bindings old = ctx.getBindings(ScriptContext.ENGINE_SCOPE);
        ctx.setBindings(bindings, ScriptContext.ENGINE_SCOPE);
        try {
            return eval(ctx);
        } finally {
            ctx.setBindings(old, ScriptContext.ENGINE_SCOPE);
        }
    }

    public Object eval() throws ScriptException {
        return eval(getEngine().getContext());
    }

    public abstract ScriptEngine getEngine();
}
