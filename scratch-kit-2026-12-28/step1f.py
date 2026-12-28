def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b in pairs:
        assert s.count(a)==1,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
sub('compiler/spec/Env.java',[
('''    /** The refusals of a relational set's function, as the typer writes each ({@link #withSetFunction}); null in
     *  any other body. */
    private final java.util.@com.legend.base.Nullable List<com.legend.compiler.spec.typed.TypedRefusal> setFunction;
''','''    /** The mapping's set's function whose body this is ({@link #withSetFunction}); null in any other body. */
    private final @com.legend.base.Nullable SetFunction setFunction;
'''),
('''            boolean lenientNew,
            java.util.@com.legend.base.Nullable List<com.legend.compiler.spec.typed.TypedRefusal> setFunction,
            Map<String, com.legend.model.SetNode.View> views) {
''','''            boolean lenientNew,
            @com.legend.base.Nullable SetFunction setFunction,
            Map<String, com.legend.model.SetNode.View> views) {
'''),
('''    public Env withSetFunction(java.util.List<com.legend.compiler.spec.typed.TypedRefusal> refusals) {
        return new Env(vars, exprAliases, true, java.util.Objects.requireNonNull(refusals, "refusals"), views);
    }

    public boolean setFunction() {
        return setFunction != null;
    }

    /** A property the typer refused in this set function's constructor. */
    void refused(com.legend.compiler.spec.typed.TypedRefusal refusal) {
        java.util.Objects.requireNonNull(setFunction, "a refusal outside a set function").add(refusal);
    }
''','''    public Env withSetFunction(java.util.List<com.legend.compiler.spec.typed.TypedRefusal> refusals,
            boolean relational) {
        return new Env(vars, exprAliases, true, new SetFunction(refusals, relational), views);
    }

    /** A set's function. {@code refusals}: the properties the typer refused in it, each added as it is written.
     *  {@code relational}: whether it is written in the relational language. */
    private record SetFunction(java.util.List<com.legend.compiler.spec.typed.TypedRefusal> refusals,
            boolean relational) {
    }

    /** Whether this is the body of a relational set's function. */
    public boolean setFunction() {
        return setFunction != null && setFunction.relational();
    }

    /** Whether {@code error}, met in the value of a property a constructor binds, is that property's refusal and not
     *  the body's error ({@link #withSetFunction}). */
    boolean leaves(RuntimeException error) {
        return setFunction != null
                && (setFunction.relational() || error instanceof com.legend.error.NotImplementedException);
    }

    /** A property the typer refused in this set function's constructor. */
    void refused(com.legend.compiler.spec.typed.TypedRefusal refusal) {
        java.util.Objects.requireNonNull(setFunction, "a refusal outside a set function").refusals().add(refusal);
    }
'''),
])
s=open('compiler/spec/Env.java',encoding='utf-8').read()
i=s.index('    /** A RELATIONAL SET\'S FUNCTION'); j=s.index('    public Env withSetFunction(')
s=s[:i]+'''    /** A SET'S FUNCTION ({@code $class$}-marked, the generated-source escape's first case): besides the escape, what
     *  lite cannot do of a property its constructor binds stands in the property's place as a refusal
     *  ({@code typed.TypedRefusal}), so a query that does not read the property answers. In a relational set's
     *  ({@code relational}: written in the relational language, which no upstream types when it compiles a mapping) so
     *  does any other error of the property's value; in any other set's, the user's Pure, that is the body's error, as
     *  every error is in a property's default value, the escape's other case. {@code refusals}: this function's, each
     *  added as the typer writes it ({@link #refused}), so its compile knows whether its body holds any without
     *  walking it. */
'''+s[j:]
open('compiler/spec/Env.java','w',encoding='utf-8').write(s)
sub('compiler/spec/NewChecker.java',[
('''            properties.put(name, typed.get());
            return;
''','''            TypedSpec own;
            try {
                own = typed.get();
            } catch (com.legend.error.NotImplementedException gap) {
                if (!env.leaves(gap)) {
                    throw gap;
                }
                own = refusal(name, classFqn, new ExprType(Type.ANY, Multiplicity.Bounded.ZERO_MANY), gap, env);
            }
            properties.put(name, own);
            return;
'''),
('''            // a RELATIONAL SET FUNCTION's constructor (Env#setFunction): the value the typer refuses is left in
            // its place as a refusal, typed as the property is declared -- the refusal lands on its property, at
            // use (the normalizer on demand; the user's ruling of 2026-12-17, register
            // relational-mapping-type-at-compile); a body the user wrote as Pure is refused whole
            if (!env.setFunction()) {
                throw refused;
            }
            value = refusal(name, classFqn, prop, refused, env);
''','''            // a set function's constructor (Env#leaves): the refused value's refusal stands in its place, typed as
            // the property is declared, and lands on the property, at use (register
            // relational-mapping-type-at-compile)
            if (!env.leaves(refused)) {
                throw refused;
            }
            value = refusal(name, classFqn, new ExprType(prop.type(), prop.multiplicity()), refused, env);
'''),
('''            properties.put(name, refusal(name, classFqn, prop, new TypeInferenceException("property '" + name
                    + "' of '" + classFqn + "' has two mappings, and a property takes one"), env));
''','''            properties.put(name, refusal(name, classFqn, new ExprType(prop.type(), prop.multiplicity()),
                    new TypeInferenceException("property '" + name + "' of '" + classFqn
                            + "' has two mappings, and a property takes one"), env));
'''),
])
s=open('compiler/spec/NewChecker.java',encoding='utf-8').read()
i=s.index('    private static com.legend.compiler.spec.typed.TypedRefusal refusal('); print(s[i-260:i+620])
i=s.index('import com.legend.compiler.element'); print(s[i:i+500])
