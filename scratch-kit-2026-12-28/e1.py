import re,sys
def rd(p): return open(p,encoding='utf-8').read()
def wr(p,s): open(p,'w',encoding='utf-8').write(s)
def cut(s,start,end,new,name):
    a=s.index(start); assert s.count(start)==1,(name,'start',s.count(start))
    b=s.index(end,a); 
    return s[:a]+new+s[b:]
# ---- Overloads
p='Overloads.java'; s=rd(p)
i=s.index('    Application checkDeferredNodes(String function'); j=s.rfind('    /**',0,i)
k=s.index('    /** Parameter {@code i} of a function typed against {@code ftype}')
new='''    /** {@link #checkSlots} of a call the normalizer writes ({@link TypedOperations}): each argument is a value of
     *  {@code values} or, where that is null, one of {@code slots}, typed over variables whose types it states. */
    Application checkWritten(String function, List<String> referents,
            List<@com.legend.base.Nullable TypedSpec> values, List<Part.@com.legend.base.Nullable Slot> slots) {
        return checkSlots(function, false, candidatesOf(function, referents), slots,
                i -> java.util.Objects.requireNonNull(values.get(i)), (chosen, typed, out) -> out);
    }

    /**
     * The function of {@code variables} whose value, typed already over them, is {@code value}, closed against the
     * function type its parameter declares: what {@link #typeLambda} makes of the same function read from syntax. A
     * variable was given its type before the call was typed; the declared one, as {@code b} solves it, must be the same.
     */
    TypedLambda closed(List<TypedSpec> variables, TypedSpec value, Type functionParamType, Bindings b) {
        Type.FunctionType ftype = extractFunctionType(functionParamType);
        if (ftype.params().size() != variables.size()) {
            throw new TypeInferenceException("lambda has " + variables.size()
                    + " parameter(s) but the function type expects " + ftype.params().size());
        }
        List<String> names = new ArrayList<>(variables.size());
        List<Type.Param> scopeParams = new ArrayList<>(variables.size());
        for (int i = 0; i < variables.size(); i++) {
            com.legend.compiler.spec.typed.TypedVariable variable =
                    (com.legend.compiler.spec.typed.TypedVariable) variables.get(i);
            Type.Param declared = scopeParameter(ftype, i, b);
            if (!declared.type().equals(variable.info().type())
                    || !declared.multiplicity().equals(variable.info().multiplicity())) {
                throw new IllegalStateException("the variable '" + variable.name() + "' was written as "
                        + variable.info() + " and its call takes " + declared);
            }
            names.add(variable.name());
            scopeParams.add(declared);
        }
        return closeLambda(ftype, names, scopeParams, new ArrayList<>(), value, b);
    }

'''
s=s[:j]+new+s[k:]
wr(p,s)
# ---- Typer
p='Typer.java'; s=rd(p)
i=s.index('    /** {@link Overloads#typeLambdaNode}. */')
k=s.index('    /** {@link Overloads#applied(Application, Env)}. */')
s=s[:i]+'''    /** {@link Overloads#closed}. */
    com.legend.compiler.spec.typed.TypedLambda closed(List<TypedSpec> variables, TypedSpec value,
            Type functionParamType, Bindings b) {
        return overloads.closed(variables, value, functionParamType, b);
    }

    /** {@link Overloads#checkWritten}. */
    Application checkWritten(String function, List<String> referents,
            List<@com.legend.base.Nullable TypedSpec> values, List<Part.@com.legend.base.Nullable Slot> slots) {
        return overloads.checkWritten(function, referents, values, slots);
    }

'''+s[k:]
s=s.replace('com.legend.model.SetNode.@com.legend.base.Nullable Handoff handoff','Operations.@com.legend.base.Nullable Handoff handoff')
old='''            case Variable v when env.view(v.name()) instanceof com.legend.model.SetNode.View view && view.whole() ->
                    SetTyper.direct(this, view.row(), env);
'''
assert s.count(old)==1
s=s.replace(old,'''            case Variable v when env.standing(v.name()) instanceof Operations.Standing row && row.whole() -> row.row();
''')
old='''        com.legend.model.SetNode.View view = com.legend.model.SetNode.View.of(ap.receiver(), env::view);
        com.legend.model.SetNode setRead = view == null ? null : view.reads().get(ap.property());
        if (setRead != null) {
            return SetTyper.direct(this, setRead, env);
        }
'''
assert s.count(old)==1
s=s.replace(old,'''        Operations.Standing standing = env.standing(ap.receiver());
        TypedSpec setRead = standing == null ? null : standing.read(ap.property());
        if (setRead != null) {
            return setRead;
        }
''')
wr(p,s)
# ---- Env
p='Env.java'; s=rd(p)
s=s.replace('Map<String, com.legend.model.SetNode.View>','Map<String, Operations.Standing>').replace('com.legend.model.SetNode.View>','Operations.Standing>')
print(s.count('SetNode'), [l for l in s.split('\n') if 'SetNode' in l])
wr(p,s)
# ---- M2mChecks
p='M2mChecks.java'; s=rd(p)
assert s.count('com.legend.model.SetNode.Handoff')==1
s=s.replace('com.legend.model.SetNode.Handoff','Operations.Handoff'); wr(p,s)
