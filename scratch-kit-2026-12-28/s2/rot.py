import re
p='RelOpTranslator.java'; s=open(p).read()
def r(a,b,n=1):
    global s
    c=s.count(a)
    assert c==n, (c, a[:90])
    s=s.replace(a,b)
N='@com.legend.base.Nullable '
r(''' * <p>Context: {@code tableScope} binds table names to row expressions;
 * {@code targetVarOrNull} binds {@code {target}.col} reads (join
 * conditions); {@code rowBindOrNull} is the pipeline row variable; the
 * {@link PipelineView} exposes what the surrounding join pipeline knows
 * (ambiguous tables; hoisted join slots for nested JoinNavigation).
 */
final class RelOpTranslator {

    private RelOpTranslator() {
    }
''',''' * <p>One is made for the rows in reach: a row's lines, or a join's condition, are all written with the same one.
 */
final class RelOpTranslator {

    private final BodyBuilder b;
    /** The row each table in reach is read from. */
    private final Map<String, SetNode> tables;
    /** What a join's condition reads as {@code {target}}; null outside one. */
    private final @com.legend.base.Nullable SetNode target;
    /** The pipeline's row, whose slots the end of a chain is read from; null in a join's own condition. */
    private final @com.legend.base.Nullable SetNode row;
    /** What the surrounding join pipeline knows: its ambiguous tables, its slots. */
    private final PipelineView pipeline;

    RelOpTranslator(BodyBuilder b, Map<String, SetNode> tables, @com.legend.base.Nullable SetNode target,
            @com.legend.base.Nullable SetNode row, PipelineView pipeline) {
        this.b = b;
        this.tables = tables;
        this.target = target;
        this.row = row;
        this.pipeline = pipeline;
    }

    /** The same, {@code table} read from {@code from}. */
    RelOpTranslator with(String table, SetNode from) {
        Map<String, SetNode> inside = new LinkedHashMap<>(tables);
        inside.put(table, from);
        return new RelOpTranslator(b, inside, target, row, pipeline);
    }
''')
r('''    static SetNode columnRead(String table, String column,
                                                Map<String, SetNode> tableScope,
                                                String defaultTable, PipelineView pipeline) {
        SetNode base = tableScope.get(table);
        if (base == null && pipeline.ambiguousTables().contains(table)) {
            throw ambiguousTableRef(table, column, pipeline);
        }
        if (base == null) base = tableScope.get(defaultTable);
''','''    /** {@code table}'s {@code column}, read from {@code defaultTable} where the table is not in reach. */
    SetNode columnRead(String table, String column, String defaultTable) {
        SetNode base = tables.get(table);
        if (base == null && pipeline.ambiguousTables().contains(table)) {
            throw ambiguousTableRef(table, column);
        }
        if (base == null) base = tables.get(defaultTable);
''')
r("available=\" + tableScope.keySet()","available=\" + tables.keySet()",2)
r('''    static SetNode value(RelationalOperation op, Map<String, SetNode> tableScope,
            @com.legend.base.Nullable SetNode targetVarOrNull,
            @com.legend.base.Nullable SetNode.Row rowBindOrNull, PipelineView pipeline) {
''','''    SetNode value(RelationalOperation op) {
''')
r('''    private static List<SetNode> translateArgs(
            RelationalOperation.FunctionCall call,
            Map<String, SetNode> tableScope,
            @com.legend.base.Nullable SetNode targetVarOrNull, @com.legend.base.Nullable SetNode.Row rowBindOrNull,
            PipelineView pipeline) {
        return call.args().stream()
                .map(a -> {
                    SetNode t = translate(a);
                    return isScalar(a)
                            ? b.one(t) : t;
                })
                .toList();
    }
''','''    private List<SetNode> translateArgs(RelationalOperation.FunctionCall call) {
        List<SetNode> args = new ArrayList<>(call.args().size());
        for (RelationalOperation arg : call.args()) {
            SetNode value = translate(arg);
            args.add(isScalar(arg) ? b.one(value) : value);
        }
        return args;
    }
''')
r('''    private static boolean isScalar(RelationalOperation op, @com.legend.base.Nullable SetNode targetVarOrNull,
            @com.legend.base.Nullable SetNode.Row rowBindOrNull) {
        return (targetVarOrNull == null || rowBindOrNull != null)
''','''    private boolean isScalar(RelationalOperation op) {
        return (target == null || row != null)
''')
r('''    /** The dyna lane's to-one trust wrap (SQL null-propagates; the
     * lowering's erasure makes toOne free) — ONE spelling for every
     * dyna emission whose pure counterpart is strict [1]. */
    private static SetNode toOne(SetNode v) {
        return b.one(v);
    }

    private static List<SetNode> toOneAll(List<SetNode> vs) {
        // COLLECTION operands stay bare (an in-list is genuinely many —
        // toOne over it would be the very stamp lie the invariant
        // catches; the corpus 'in'-prefix family proved it)
        return vs.stream().map(v -> v instanceof
                        SetNode.Many ? v : b.one(v))
                .toList();
    }
''','''    /** The operands of {@code call}, each taken as exactly one: SQL's null propagates through the call. A list stays
     *  as it is: it holds many. */
    private List<SetNode> eachOne(RelationalOperation.FunctionCall call) {
        List<SetNode> args = new ArrayList<>(call.args().size());
        for (RelationalOperation arg : call.args()) {
            SetNode value = translate(arg);
            args.add(isList(arg) ? value : b.one(value));
        }
        return args;
    }

    /** Whether {@code op} is a list as written, alone or at the end of a chain. */
    private static boolean isList(RelationalOperation op) {
        return switch (op) {
            case RelationalOperation.ArrayLiteral ignored -> true;
            case RelationalOperation.Group g -> isList(g.inner());
            case RelationalOperation.FunctionCall call -> dyna(call) == DynaFn.GROUP && call.args().size() == 1
                    && isList(call.args().get(0));
            case RelationalOperation.JoinNavigation at -> at.terminal() != null && isList(at.terminal());
            default -> false;
        };
    }
''')
s=re.sub(r'toOneAll\(\s*translateArgs\(call\)\)','eachOne(call)',s)
r('''    private static SetNode condition(RelationalOperation operand, Map<String, SetNode> tableScope,
            @com.legend.base.Nullable SetNode targetVarOrNull,
            @com.legend.base.Nullable SetNode.Row rowBindOrNull, PipelineView pipeline) {
''','''    private SetNode condition(RelationalOperation operand) {
''')
r('    private static SetNode strCast(','    private SetNode strCast(')
r('    private static RuntimeException ambiguousTableRef(String table, String column, PipelineView pipeline) {','    private static RuntimeException ambiguousTableRef(String table, String column) {')
r('''    static SetNode translate(RelationalOperation op,
                                                    Map<String, SetNode> tableScope,
                                                    @com.legend.base.Nullable SetNode targetVarOrNull,
                                                    @com.legend.base.Nullable SetNode.Row rowBindOrNull,
                                                    PipelineView pipeline) {
''','''    SetNode translate(RelationalOperation op) {
''')
r('SetNode path = tableScope.get(refTable);','SetNode path = tables.get(refTable);')
r('throw ambiguousTableRef(refTable, ref.column(), pipeline);','throw ambiguousTableRef(refTable, ref.column());')
r('if (targetVarOrNull == null) {','if (target == null) {')
r('b.read(targetVarOrNull, tref.column())','b.read(target, tref.column())')
r('literalToValueSpec(lit.value(), pipeline)','literalToValueSpec(b, lit.value())')
r('static SetNode literalToValueSpec(Object value, PipelineView pipeline) {','static SetNode literalToValueSpec(BodyBuilder b, Object value) {')
r('''    private static SemiStructuredArrays arrays(@com.legend.base.Nullable SetNode targetVarOrNull,
            @com.legend.base.Nullable SetNode.Row rowBindOrNull, PipelineView pipeline) {
        return new SemiStructuredArrays((op, scope) -> translate(op, scope, targetVarOrNull, rowBindOrNull, pipeline));
    }

''','')
r('''    private static SetNode translateTail(RelationalOperation op,
            Map<String, SetNode> tableScope,
            @com.legend.base.Nullable SetNode targetVarOrNull,
            @com.legend.base.Nullable SetNode.Row rowBindOrNull,
            PipelineView pipeline) {
''','''    private SetNode translateTail(RelationalOperation op) {
''')
r('''                    when arrays(targetVarOrNull, rowBindOrNull, pipeline).value(call, tableScope)
                            instanceof SetNode read -> read;
''','''                    when new SemiStructuredArrays(b, this).value(call) instanceof SetNode read -> read;
''')
r('SemiStructuredPath.read(value, path)','SemiStructuredPath.read(b, value, path)')
r('when SemiStructuredArrays.parameter(parameter.name(), tableScope)','when tables.get(SemiStructuredArrays.PARAMETER + parameter.name())')
r('''            Map<String, SetNode> tableScope,
            @com.legend.base.Nullable SetNode targetVarOrNull,
            @com.legend.base.Nullable SetNode.Row rowBindOrNull,
            PipelineView pipeline) {
        if (rowBindOrNull == null || !pipeline.hasSlots()) {
''','''            @@) {
        if (row == null || !pipeline.hasSlots()) {
''')
s=re.sub(r'private static SetNode joinNavigation\(\s*RelationalOperation\.JoinNavigation jn,\s*@@\)','private SetNode joinNavigation(RelationalOperation.JoinNavigation jn)',s)
assert '@@' not in s
r('''        Map<String, SetNode> innerScope = new LinkedHashMap<>(tableScope);
        innerScope.put(at.table(), b.read(rowBindOrNull, at.slot()));
''','')
s,n=re.subn(r'return translate\(terminal, innerScope, targetVarOrNull, rowBindOrNull,\s*pipeline\);','return with(at.table(), b.read(row, at.slot())).translate(terminal);',s); assert n==1
r('import com.legend.compiler.spec.SetNodes;','import com.legend.compiler.spec.BodyBuilder;')
open(p,'w').write(s)
