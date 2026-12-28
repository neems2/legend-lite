import re
R='/tmp/claude-0/s/042001204567/scratchpad/wt/ops/core/src/main/java/com/legend/'
out={}
def rd(f):
    return out.get(f) or open(R+f).read()
def sub(f, old, new, count=1):
    s=rd(f)
    assert s.count(old)==count, (f, s.count(old), old[:90])
    out[f]=s.replace(old,new)
def cut(f, start, end, new):
    """from start (included) to end (kept) put new"""
    s=rd(f)
    assert s.count(start)==1, (f,'start',s.count(start),start[:80])
    i=s.index(start); j=s.index(end,i)
    out[f]=s[:i]+new+s[j:]

O='compiler/spec/Overloads.java'
cut(O,'''    /** {@link #checkWithDeferred} of a call of {@code function} over a set's nodes ({@code raw}). */''',
'''    /** What a function may answer: anything, at most one of anything, and whether something holds. */''',
'''    /** {@link #checkWithDeferred} of a call of {@code function} over {@code values}, typed already, and then
     *  {@code last}. */
    Application checkWith(String function, List<String> referents, List<TypedSpec> values, Part.Slot last) {
        List<Part.@com.legend.base.Nullable Slot> slots = new ArrayList<>(values.size() + 1);
        for (int i = 0; i < values.size(); i++) {
            slots.add(null);
        }
        slots.add(last);
        return checkSlots(function, false, candidatesOf(function, referents), slots, values::get,
                (chosen, typed, out) -> out);
    }

    /** The function of {@code parameters} that answers {@code value}, typed over them already, as {@code declared}, the
     *  function type an overload's parameter states, takes it with what {@code b} has solved. */
    TypedLambda functionOf(List<com.legend.compiler.spec.typed.TypedVariable> parameters, TypedSpec value,
            Type declared, Bindings b) {
        Type.FunctionType ftype = extractFunctionType(declared);
        if (ftype.params().size() != parameters.size()) {
            throw new TypeInferenceException("lambda has " + parameters.size()
                    + " parameter(s) but the function type expects " + ftype.params().size());
        }
        return closed(ftype, parameters, value, b);
    }

    /** {@link #functionOf} where nothing is left to solve: {@code value} is held to {@code answer}. */
    TypedLambda functionOf(List<com.legend.compiler.spec.typed.TypedVariable> parameters, TypedSpec value,
            Type.Param answer) {
        return closed(new Type.FunctionType(List.of(), answer), parameters, value, new Bindings());
    }

    private TypedLambda closed(Type.FunctionType ftype,
            List<com.legend.compiler.spec.typed.TypedVariable> parameters, TypedSpec value, Bindings b) {
        List<String> names = new ArrayList<>(parameters.size());
        List<Type.Param> scope = new ArrayList<>(parameters.size());
        for (com.legend.compiler.spec.typed.TypedVariable parameter : parameters) {
            names.add(parameter.name());
            scope.add(new Type.Param(parameter.info().type(), parameter.info().multiplicity()));
        }
        return closeLambda(ftype, names, scope, new ArrayList<>(1), value, b);
    }

''')
cut(O,'''    /** {@code lam}, a set's function whose {@code parameters}' types are known,''',
'''    /** Parameter {@code i} of a function typed against {@code ftype}, as {@code b} has solved it. */''','')
sub(O,'''    /** The value of a function a set's nodes call, applied as {@code a}: what {@link #applyGeneric} makes of the same
     *  call written as Pure. */''','''    /** The value of a call lite writes, applied as {@code a}: what {@link #applyGeneric} makes of the same call written
     *  as Pure. */''')

T='compiler/spec/Typer.java'
sub(T,'''            case Variable v when env.view(v.name()) instanceof com.legend.model.SetNode.View view && view.whole() ->
                    SetTyper.direct(this, view.row(), env);
''','''            case Variable v when env.view(v.name()) instanceof RowView view && view.whole() -> view.row();
''')
sub(T,'com.legend.model.SetNode.@com.legend.base.Nullable Handoff handoff) {','M2mChecks.@com.legend.base.Nullable Handoff handoff) {')
sub(T,'''        com.legend.model.SetNode.View view = com.legend.model.SetNode.View.of(ap.receiver(), env::view);
        com.legend.model.SetNode setRead = view == null ? null : view.reads().get(ap.property());
        if (setRead != null) {
            return SetTyper.direct(this, setRead, env);
        }
''','''        RowView view = RowView.of(ap.receiver(), env::view);
        java.util.function.Supplier<TypedSpec> setRead = view == null ? null : view.reads().get(ap.property());
        if (setRead != null) {
            return setRead.get();
        }
''')
cut(T,'''    /** {@link Overloads#functionNode}. */''','''    /** {@link Overloads#applied(Application, Env)}. */''','''    /** {@link Overloads#functionOf(List, TypedSpec, Type.Param)}. */
    TypedLambda functionOf(List<TypedVariable> parameters, TypedSpec value, Type.Param answer) {
        return overloads.functionOf(parameters, value, answer);
    }

    /** {@link Overloads#functionOf(List, TypedSpec, Type, Bindings)}. */
    TypedLambda functionOf(List<TypedVariable> parameters, TypedSpec value, Type declared, Bindings solved) {
        return overloads.functionOf(parameters, value, declared, solved);
    }

    /** {@link Overloads#checkWith}. */
    Application checkWith(String function, List<String> referents, List<TypedSpec> values, Part.Slot last) {
        return overloads.checkWith(function, referents, values, last);
    }

''')

E='compiler/spec/Env.java'
s=rd(E)
s=s.replace('com.legend.model.SetNode.@com.legend.base.Nullable View view(','@com.legend.base.Nullable RowView view(')
s=s.replace('{@link com.legend.model.SetNode.Row#own}','{@link RowView#own}').replace('com.legend.model.SetNode.Row.isOwn(','RowView.isOwn(')
s=s.replace('com.legend.model.SetNode.View','RowView')
assert 'SetNode' not in s
out[E]=s

N='compiler/spec/NewChecker.java'
cut(N,'''    /** The instance a relational set builds from one row of type {@code row}, from the set's record:''',
'''    private static void requireClass(Typer t, String classFqn) {''','''    /** An instance a mapping builds: each of {@code lines} bound as a construction written in Pure binds it, one more
     *  for a property given twice. */
    static TypedSpec of(Typer t, String classFqn, java.util.List<BodyBuilder.Field> lines, Env env) {
        Map<String, TypedSpec> properties = new LinkedHashMap<>();
        requireClass(t, classFqn);
        for (BodyBuilder.Field line : lines) {
            bind(t, classFqn, line.name(), line.local(), line.shown(), line::value, properties, env);
        }
        return made(t, classFqn, java.util.List.of(), properties,
                com.legend.compiler.spec.typed.Evaluation.synthesized(), env);
    }

''')
sub(N,'''     *  {@code written}: what a refusal of the value shows ({@link #written}). */''','''     *  {@code written}: what a refusal of the value shows, the expression a person wrote; null where lite wrote it,
     *  and its property names it. */''')

J='compiler/spec/JsonChecker.java'
cut(J,'''    /** {@code made}, a JSON array a set builds, as {@link #newInstance} writes one. */''','''    /** {@code ^JSONArray(values = <elements>)}: the JSON array of its''','''    /** The JSON array of {@code elements} that a mapping builds, as {@link #newInstance} writes one. */
    static TypedSpec arrayOf(TypedSpec elements, BodyBuilder b) {
        return b.cast(b.exact("meta::pure::functions::variant::convert::toVariant", elements),
                PlatformTypes.JSON_ARRAY);
    }

''')

M='compiler/spec/M2mChecks.java'
sub(M,'''    static void handedOn(com.legend.model.SetNode.Handoff handoff, Type value, boolean engineRules,''','''    static void handedOn(Handoff handoff, Type value, boolean engineRules,''')
sub(M,'''    /** A value an M2M line hands on to another set, checked where the type-checker types it''','''    /** A value a model-to-model line hands on to a set: the line's {@code property} of {@code mapping}, and the classes
     *  the set builds from. {@code union}: the set is one of several. */
    record Handoff(String mapping, String property, List<String> sourceClasses, boolean union) {
        Handoff {
            sourceClasses = List.copyOf(sourceClasses);
        }
    }

    /** Whether {@code mistake} is of a value's type, which this rule refuses, and not one the load met. */
    static boolean ofAValue(ModelException mistake) {
        CompileKind kind = mistake.kind();
        return kind == CompileKind.M2M_PROPERTY_TYPE || kind == CompileKind.M2M_PROPERTY_MULTIPLICITY
                || kind == CompileKind.M2M_PROPERTY_NARROWING || kind == CompileKind.M2M_PROPERTY_NOT_THE_SOURCE;
    }

    /** A value an M2M line hands on to another set, checked where the type-checker types it''')

B='model/FunctionBody.java'
sub(B,'permits FunctionBody.Statements, FunctionBody.Generated, SetBody, NodeBody {','permits FunctionBody.Statements, FunctionBody.Generated {')
for f,s in out.items():
    open(R+f,'w').write(s)
print('written', list(out))
