def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b in pairs:
        assert s.count(a)==1,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
sub('compiler/spec/NewChecker.java',[
('''    /** A property's refusal in a relational set function's constructor: written in the property's place, typed as
     *  the property is declared, and told to the function's compile ({@link Env#refused}). */
    private static com.legend.compiler.spec.typed.TypedRefusal refusal(String name, String classFqn, Property prop,
            RuntimeException refused, Env env) {
        com.legend.compiler.spec.typed.TypedRefusal refusal = new com.legend.compiler.spec.typed.TypedRefusal(
                name, classFqn, refused, new ExprType(prop.type(), prop.multiplicity()));
''','''    /** A property's refusal in a set function's constructor: written in the property's place, typed as
     *  {@code declared}, and told to the function's compile ({@link Env#refused}). */
    private static com.legend.compiler.spec.typed.TypedRefusal refusal(String name, String classFqn,
            ExprType declared, RuntimeException refused, Env env) {
        com.legend.compiler.spec.typed.TypedRefusal refusal = new com.legend.compiler.spec.typed.TypedRefusal(
                name, classFqn, refused, declared);
'''),
('''            if (!env.leaves(refused)) {
                throw refused;
            }
            value = refusal(name, classFqn, new ExprType(prop.type(), prop.multiplicity()), refused, env);
''','''            if (!env.leaves(refused)) {
                throw refused;
            }
            value = refusal(name, classFqn, declared(prop), refused, env);
'''),
('''            properties.put(name, refusal(name, classFqn, new ExprType(prop.type(), prop.multiplicity()),
                    new TypeInferenceException("property '" + name + "' of '" + classFqn
                            + "' has two mappings, and a property takes one"), env));
''','''            properties.put(name, refusal(name, classFqn, declared(prop), new TypeInferenceException("property '"
                    + name + "' of '" + classFqn + "' has two mappings, and a property takes one"), env));
'''),
('''                            + " instances carry the properties their class declares"),
                    new ExprType(prop.type(), prop.multiplicity()));
''','''                            + " instances carry the properties their class declares"), declared(prop));
'''),
('''    /** A property's refusal in a set function's constructor: written''','''    private static ExprType declared(Property prop) {
        return new ExprType(prop.type(), prop.multiplicity());
    }

    /** A property's refusal in a set function's constructor: written'''),
])
sub('compiler/spec/SpecCompiler.java',[
('''        // a relational set's function: the one body the typer leaves a refused property in (Env#withSetFunction),
        // each added here as it is written
        List<TypedRefusal> refused = relationalSetFunction(fn) ? new java.util.ArrayList<>() : null;
''','''        // a set's function: the one body the typer leaves a refused property in (Env#withSetFunction), each added
        // here as it is written
        List<TypedRefusal> refused = setFunction(fn) ? new java.util.ArrayList<>() : null;
'''),
('''    /** Whether {@code fn} is a relational set's function: the one body the typer leaves a refused property in
     *  ({@link Env#withSetFunction}, {@code NewChecker}). */
    private static boolean relationalSetFunction(TypedFunction fn) {
        return fn.qualifiedName().contains("$class$")
                && fn.definition() instanceof com.legend.model.FunctionDefinition set && set.synthesizedFrom() != null
                && set.synthesizedFrom().relationalLanguage();
    }

    /** The properties the typer refused in {@code compiled}, a relational set's function this compiler compiled,
     *  in order ({@link TypedRefusal}); none in a function that holds none, which is not walked. */
''','''    /** Whether {@code fn} is a mapping's set's function: the one body the typer leaves a refused property in
     *  ({@link Env#withSetFunction}, {@code NewChecker}). */
    private static boolean setFunction(TypedFunction fn) {
        // the marker is the engine's own generated-name convention: '$' cannot appear in a user's identifiers
        return fn.qualifiedName().contains("$class$");
    }

    /** Whether {@code fn}, a set's function, is written in the relational language. */
    private static boolean relationalLanguage(TypedFunction fn) {
        return fn.definition() instanceof com.legend.model.FunctionDefinition set && set.synthesizedFrom() != null
                && set.synthesizedFrom().relationalLanguage();
    }

    /** The properties the typer refused in {@code compiled}, a set's function this compiler compiled, in order
     *  ({@link TypedRefusal}); none in a function that holds none, which is not walked. */
'''),
('''    /** The scope {@code fn}'s body is typed in. {@code refused}: a relational set's function's refusals, added as the
     *  typer writes each; null for any other function. */
''','''    /** The scope {@code fn}'s body is typed in. {@code refused}: a set's function's refusals, added as the typer
     *  writes each; null for any other function. */
'''),
('''        // generated-source escape (pure NewValidator parity): a
        // mapping-synth ctor body ($class$ marker — the engine's own
        // generated-FQN convention; '$' cannot appear in user pure
        // identifiers) constructs partial instances by design
        if (fn.qualifiedName().contains("$class$")) {
            // a relational set's function is typed when a query first reads its set (and on the compile route in
            // lite's edition): a property's value the typer refuses stands in its place, refused where a query
            // reads that property (typed.TypedRefusal). An M2M set's is the user's Pure, typed on every edition's
            // compile route and refused whole
            scope = refused != null ? scope.withSetFunction(refused) : scope.withLenientNew();
        }
''','''        if (refused != null) {
            // a set's function constructs partial instances by design (pure NewValidator parity), and holds the
            // refusals of its properties. A relational set's is typed when a query first reads its set (and on the
            // compile route in lite's edition); any other's is the user's Pure, typed on every edition's
            scope = scope.withSetFunction(refused, relationalLanguage(fn));
        }
'''),
])
