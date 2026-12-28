p='/tmp/claude-0/s/042001204567/scratchpad/wt/ops/core/src/main/java/com/legend/compiler/spec/BodyBuilder.java'
s=open(p,encoding='utf-8').read()
def r(a,b):
    global s
    assert s.count(a)==1,(s.count(a),a[:100]); s=s.replace(a,b)
r('''    public SetNode.View whole(SetNode row) {
        return new SetNode.View(row);
    }
''','''    public View whole(SetNode row) {
        return new View(new SetNode.View(row));
    }

    /** What a person's variable stands for: {@code row}, but for the properties of {@code reads}, each of which is what
     *  that gives. */
    public View whole(SetNode row, Map<String, SetNode> reads) {
        return new View(new SetNode.View(row, true, reads, Map.of()));
    }
''')
r('''    public SetNode.View view(SetNode row, Map<String, SetNode> reads, Map<String, SetNode.View> through) {
        return new SetNode.View(row, false, reads, through);
    }
''','''    public View view(SetNode row, Map<String, SetNode> reads, Map<String, View> through) {
        return new View(new SetNode.View(row, false, reads, written(through)));
    }

    private static Map<String, SetNode.View> written(Map<String, View> views) {
        Map<String, SetNode.View> written = new LinkedHashMap<>();
        views.forEach((name, view) -> written.put(name, view.written()));
        return written;
    }

    /** What a person's variable stands for. */
    public record View(SetNode.View written) {
    }

    /** {@code body}, which a person wrote over the {@code parameters} and over what {@code views} make of its
     *  variables, to be typed as a function's is. */
    public MappingExpansion.Program program(List<FunctionDefinition.ParameterDefinition> parameters,
            Map<String, View> views, List<ValueSpecification> body) {
        return new MappingExpansion.Program(parameters, List.of(), written(views), body);
    }
''')
i=s.index("    public SetNode written(ValueSpecification written, Map<String, SetNode.View> views) {")
j=s.index("\n    }\n",i)+7
s=s[:i]+'''    public SetNode written(ValueSpecification written, Map<String, View> views) {
        return new SetNode.Pure(written, written(views));
    }
'''+s[j:]
open(p,'w',encoding='utf-8').write(s)
