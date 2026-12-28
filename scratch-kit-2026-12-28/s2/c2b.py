exec(open('/tmp/claude-0/s/042001204567/scratchpad/s6/s2/c2a.py').read().split("O='compiler/spec/Overloads.java'")[0])
X='model/MappingExpansion.java'
sub(X,'''     * a mapping, read with each of {@code parameters} in scope at its declared type and multiplicity, each of
     * {@code derived} at the type of the values another program gives, and each of {@code views} a parameter whose
     * properties a set reads its own way ({@link SetNode.View}). Stated as data: no Pure is built around the
     * statements to say what they read, and none of them is re-written.
     */''','''     * a mapping, read with each of {@code parameters} in scope at its declared type and multiplicity, each of
     * {@code derived} at the type of the values another program gives; {@code reads} names, of a parameter, each
     * property that another of the parameters stands for. Stated as data: no Pure is built around the statements to
     * say what they read, and none of them is re-written.
     */''')
sub(X,'''            java.util.Map<String, SetNode.View> views,
''','''            java.util.Map<String, java.util.Map<String, String>> reads,
''')
sub(X,'''            views = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(views));
''','''            reads = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(reads));
''')
sub(X,'''     * {@code program}, the set's relation mapped by a lambda over its row ({@code src}) whose body reads the
     * property's column or expression, and {@code declared}, the property's multiplicity, which must subsume the
     * body's ({@code compiler.spec.RelationFunctionChecks}).
     */''','''     * {@code declared}, the property's multiplicity, must subsume that of what the property's line reads of a row of
     * the set's relation ({@code compiler.spec.RelationFunctionChecks}).
     */''')
sub(X,'''    /** One property of a relation-function set: its program and its declared multiplicity. {@code ownRead}: the
     *  line's column is read by no other program (a line read through a Binding, which the set's function leaves
     *  out), so a program that does not type is the line's own refusal, never left to the set's function. */
    record RelationTyping(String property, com.legend.protocol.Multiplicity.Concrete declared,
            SetNode program, boolean ownRead) {
        public RelationTyping {
            Objects.requireNonNull(property, "property");
            Objects.requireNonNull(declared, "declared");
            Objects.requireNonNull(program, "program");
        }
    }''','''    /** One property of a relation-function set: its declared multiplicity, and what its line reads of a row (named
     *  {@code row}) of {@code relation}, the set's: a {@code column}, or an {@code expression} over the row.
     *  {@code ownRead}: nothing else reads the line (one read through a Binding, which the set's function leaves out),
     *  so what does not type is the line's own refusal, never left to the set's function. */
    record RelationTyping(String property, com.legend.protocol.Multiplicity.Concrete declared,
            com.legend.protocol.spec.ValueSpecification relation, String row,
            @com.legend.base.Nullable String column,
            com.legend.protocol.spec.@com.legend.base.Nullable ValueSpecification expression, boolean ownRead) {
        public RelationTyping {
            Objects.requireNonNull(property, "property");
            Objects.requireNonNull(declared, "declared");
            Objects.requireNonNull(relation, "relation");
            Objects.requireNonNull(row, "row");
        }
    }''')
F='compiler/spec/RelationFunctionChecks.java'
sub(F,'specs.typeNode(typing.program())','specs.typeLine(typing)')
S='compiler/spec/SpecCompiler.java'
sub(S,'''    /** The body {@code writer} writes. What lite does not support of it is said of the function: a query that needs
     *  a set lite cannot write is refused as that set's. */
    private com.legend.model.FunctionBody written(TypedFunction fn, BodyWriter writer) {
        RuntimeException refusal = unwritten.get(fn);
        if (refusal == null) {
            try {
                return writer.write(new BodyBuilder());
            } catch (com.legend.error.NotImplementedException | com.legend.error.ModelException met) {
                refusal = met;
                unwritten.put(fn, met);
            }
        }
''','''    /** The body {@code writer} writes in {@code scope}. What lite does not support of it is said of the function: a
     *  query that needs a set lite cannot write is refused as that set's. */
    private TypedSpec written(TypedFunction fn, BodyWriter writer, Env scope) {
        RuntimeException refusal = unwritten.get(fn);
        if (refusal == null) {
            try {
                return writer.write(new BodyBuilder(typer, scope));
            } catch (com.legend.error.UnsupportedMappingException gap) {
                refusal = gap;
            } catch (com.legend.error.ModelException mistake) {
                if (mistake.phase() == com.legend.error.LegendCompileException.Phase.TYPE
                        || M2mChecks.ofAValue(mistake)) {
                    // of what the body says, which was written
                    throw mistake;
                }
                refusal = mistake;
            }
            unwritten.put(fn, refusal);
        }
''')
sub(S,'''    /** {@code refused}: a set's function's refusals, added as the typer writes each; null for any other
     *  function. A body the normalizer built is typed from its nodes ({@link SetTyper}, {@link SetChecker}). */''','''    /** {@code refused}: a set's function's refusals, added as the typer writes each; null for any other
     *  function. */''')
sub(S,'''        com.legend.model.FunctionBody held = fn.body().get();
        if (held instanceof BodyWriter writer) {
            held = written(fn, writer);
        }
        if (held instanceof com.legend.model.SetBody set) {
            TypedSpec rows = SetTyper.direct(typer, set.rows(), scope);
            return new CompiledFunction(fn, List.of(returning(fn, SetChecker.check(typer, set, rows, scope))));
        }
        if (held instanceof com.legend.model.NodeBody nodes) {
            return new CompiledFunction(fn, List.of(returning(fn, SetTyper.direct(typer, nodes.expression(), scope))));
        }
''','''        if (fn.body().get() instanceof BodyWriter writer) {
            return new CompiledFunction(fn, List.of(returning(fn, written(fn, writer, scope))));
        }
''')
sub(S,'''        for (java.util.Map.Entry<String, com.legend.model.SetNode.View> view : program.views().entrySet()) {
            scope = scope.withView(view.getKey(), SetTyper.direct(typer, view.getValue().row(), scope).info(),
                    view.getValue());
        }
''','''        BodyBuilder b = new BodyBuilder(typer, scope);
        for (java.util.Map.Entry<String, java.util.Map<String, String>> held : program.reads().entrySet()) {
            java.util.Map<String, java.util.function.Supplier<TypedSpec>> reads = new java.util.LinkedHashMap<>();
            held.getValue().forEach((property, parameter) -> reads.put(property, () -> b.parameter(parameter)));
            TypedSpec instance = b.parameter(held.getKey());
            scope = scope.withView(held.getKey(), instance.info(),
                    new RowView(instance, true, reads, java.util.Map.of()));
        }
''')
sub(S,'''    /** A node a mapping's record states for a check of its own ({@link com.legend.model.SetNode}), typed in no
     *  scope. */
    public TypedSpec typeNode(com.legend.model.SetNode node) {
        com.legend.base.RunScope.planning("type a spec");
        return SetTyper.direct(typer, node, Env.empty());
    }
''','''    /** The rows of the relation {@code line} is over, each mapped to what the line reads of it. */
    TypedSpec typeLine(com.legend.model.MappingExpansion.RelationTyping line) {
        com.legend.base.RunScope.planning("type a spec");
        BodyBuilder b = new BodyBuilder(typer, Env.empty());
        return b.map(b.written(line.relation()), line.row(), row -> line.expression() != null
                ? b.written(line.expression(), row)
                : b.read(row, java.util.Objects.requireNonNull(line.column(), "a line reads a column or an expression")));
    }
''')
P='normalizer/M2mTypings.java'
sub(P,'''        java.util.Map<String, BodyBuilder.View> views = new java.util.LinkedHashMap<>();
        BodyBuilder b = new BodyBuilder();
        // a local property of a parameter's set is the parameter that stands for it; any other is the class's own
        byParam.forEach((name, set) -> {
            java.util.Map<String, com.legend.compiler.spec.typed.TypedSpec> reads = new java.util.LinkedHashMap<>();
            set.locals().keySet().forEach(local -> reads.put(local, b.parameter(localName(name, local))));
            views.put(name, b.whole(b.parameter(name), reads));
        });
        return b.program(parameters, views, lambda.body());
''','''        // a local property of a parameter's set is the parameter that stands for it; any other is the class's own
        java.util.Map<String, java.util.Map<String, String>> reads = new java.util.LinkedHashMap<>();
        byParam.forEach((name, set) -> {
            java.util.Map<String, String> held = new java.util.LinkedHashMap<>();
            set.locals().keySet().forEach(local -> held.put(local, localName(name, local)));
            reads.put(name, held);
        });
        return new com.legend.model.MappingExpansion.Program(parameters, List.of(), reads, lambda.body());
''')
sub(P,'''                BodyBuilder b = new BodyBuilder();
                out.add(new com.legend.model.MappingExpansion.RelationTyping(c.property(), declared,
                        b.map(b.written(pipeline), MappingNormalizer.RELATION_ROW, row -> c.expr() != null
                                ? b.written(c.expr()) : b.read(row, java.util.Objects.requireNonNull(c.column()))),
                        ownRead));
''','''                out.add(new com.legend.model.MappingExpansion.RelationTyping(c.property(), declared, pipeline,
                        MappingNormalizer.RELATION_ROW, c.column(), c.expr(), ownRead));
''')
for f,s in out.items():
    open(R+f,'w').write(s)
print('written', list(out))
