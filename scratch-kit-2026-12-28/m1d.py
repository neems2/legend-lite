import re
R='/tmp/claude-0/s/042001204567/scratchpad/wt/p633/core/src/main/java/com/legend/normalizer/'
def edit(name, pairs, root=R):
    p=root+name; s=open(p).read()
    for old,new in pairs:
        assert s.count(old)==1,(name,s.count(old),old[:90])
        s=s.replace(old,new)
    open(p,'w').write(s)
# the splice goes back to what it was; the set's lines hold their chains in two lists
edit('ResolvedSet.java',[
('''     * walk's to refuse. {@code apart}: the chains the expressions of an included mapping's set take, none of them
     * written with the line's set's.
     */
    record Splice(ClassMapping.@Nullable Relational own, ClassMapping.@Nullable Relational read,
            @Nullable Declared declared, @Nullable String refusal, List<Chain> apart) {
    }
''','''     * walk's to refuse.
     */
    record Splice(ClassMapping.@Nullable Relational own, ClassMapping.@Nullable Relational read,
            @Nullable Declared declared, @Nullable String refusal) {
    }

    /**
     * The chains the lines' expressions take, in the order the lines hold them: {@code carried}, those the set's rows
     * carry; {@code apart}, those of an included mapping's set an Inline line splices, for which no join is written.
     */
    record Taken(List<Chain> carried, List<Chain> apart) {
        private static final Taken NONE = new Taken(List.of(), List.of());
    }
'''),
('''            List<Chain> inLines = own != null ? in.inLines() : new ArrayList<>(0);
            List<Line> subs = List.of();
''','''            List<Line> subs = List.of();
'''),
('''                        inLines, spliced));
''','''                        own != null ? in.inLines() : apart, spliced));
'''),
('''            return new Line(null, null, subs, null, new Splice(own, read, splice, refusal,
                    own != null ? List.of() : inLines), false, false, stored, null);
''','''            return new Line(null, null, subs, null, new Splice(own, read, splice, refusal), false, false, stored,
                    null);
'''),
('''        /** The sets being spliced, outermost first: none but under an Inline line. */
        private final Set<String> splicing = new java.util.LinkedHashSet<>(0);
''','''        /** The sets being spliced, outermost first: none but under an Inline line. */
        private final Set<String> splicing = new java.util.LinkedHashSet<>(0);
        /** The chains the expressions of an included mapping's spliced set take ({@link Taken#apart}). */
        private final List<Chain> apart = new ArrayList<>(0);
'''),
('''    private final List<Chain> inLines;
    private final List<Chain> inKeys;
''','''    private final Taken inLines;
    private final List<Chain> inKeys;
'''),
('''            @Nullable Declared declared, List<Chain> inLines, List<Chain> inKeys, @Nullable Direct direct,
''','''            @Nullable Declared declared, Taken inLines, List<Chain> inKeys, @Nullable Direct direct,
'''),
('''    /** The join navigations inside the lines' expressions, in the order the lines hold them. */
    List<Chain> inLines() {
''','''    /** The join navigations inside the lines' expressions. */
    Taken inLines() {
'''),
('''        return resolver.resolve(set, lines, own, inLines.isEmpty() ? List.of() : inLines,
''','''        return resolver.resolve(set, lines, own, inLines.isEmpty() && resolver.apart.isEmpty() ? Taken.NONE
                        : new Taken(inLines, resolver.apart),
'''),
('''                List<Chain> inLines, Routed routed, Routes routes, boolean anyUnread,
''','''                Taken inLines, Routed routed, Routes routes, boolean anyUnread,
'''),
])
edit('SetWalk.java',[
('''        navigations(tree.inLines(), held(routes));
''','''        navigations(tree.inLines().carried(), held(routes));
        if (p != null) {
            tree.inLines().apart().forEach(p::navigates);
        }
'''),
])
p=R+'MappingNormalizer.java'; s=open(p).read()
def one(old,new):
    global s
    assert s.count(old)==1,(s.count(old),old[:100]); s=s.replace(old,new)
one('''            Set<String> joinKeys, Set<String> lineSlots, boolean grouped, ResolvedMapping md) {
''','''            Set<String> joinKeys, Set<String> lineSlots, boolean grouped, List<ResolvedSet.Line> lines) {
''')
one('''                distinctValues(rcm.propertyMappings(), scope, rowBind, p, values, md);
                mappedCols.addAll(joinKeys);
                for (PropertyMapping pm : rcm.propertyMappings()) {
                    plainColumns &= collectMappedColumns(pm, mappedCols, md);
                }
''','''                distinctValues(rcm.propertyMappings(), lines, scope, rowBind, p, values);
                mappedCols.addAll(joinKeys);
                plainColumns &= collectMappedColumns(rcm.propertyMappings(), lines, mappedCols);
''')
a=s.index('''    private static void distinctValues(List<PropertyMapping> pms, Map<String, SetNode> scope,'''); b=s.index('''    private static void distinctValue(PropertyMapping pm, SetNode value, SetNode.Row rowBind, Pipeline p,''')
s=s[:a]+'''    private static void distinctValues(List<PropertyMapping> pms, List<ResolvedSet.Line> lines,
            Map<String, SetNode> scope, SetNode.Row rowBind, Pipeline p, List<SetNode.Col> values) {
        for (int i = 0; i < lines.size(); i++) {
            PropertyMapping pm = pms.get(i);
            ResolvedSet.Line line = lines.get(i);
            switch (pm) {
                case PropertyMapping.LocalProperty lp ->
                        distinctValues(List.of(lp.body()), line.subs(), scope, rowBind, p, values);
                case PropertyMapping.Embedded emb ->
                        distinctValues(emb.propertyMappings(), line.subs(), scope, rowBind, p, values);
                case PropertyMapping.OtherwiseEmbedded oe ->
                        distinctValues(oe.embedded(), line.subs(), scope, rowBind, p, values);
                case PropertyMapping.InlineEmbedded ignored ->
                        distinctValues(inlinedLines(line), line.subs(), scope, rowBind, p, values);
                case PropertyMapping.Expression e -> distinctValue(pm, RelOpTranslator.value(e.expression(), scope,
                        null, rowBind, p.view()), rowBind, p, values);
                case PropertyMapping.EnumeratedExpression e -> distinctValue(pm, RelOpTranslator.value(
                        e.expression(), scope, null, rowBind, p.view()), rowBind, p, values);
                case PropertyMapping.Column ignored -> { }
                case PropertyMapping.EnumeratedColumn ignored -> { }
                case PropertyMapping.JoinTerminalColumn ignored -> { }
                case PropertyMapping.Join ignored -> { }
            }
        }
    }

    /** The lines of the one set an Inline line splices, read off its owner's row as an embedded mapping's are, each as
     *  {@code line} holds it. */
    private static List<PropertyMapping> inlinedLines(ResolvedSet.Line line) {
        ResolvedSet.Splice splice = Objects.requireNonNull(line.splice());
        return Objects.requireNonNull(splice.read() != null ? splice.read() : splice.own()).propertyMappings();
    }

'''+s[b:]
a=s.index('''    /** The MAIN-TABLE columns a property mapping reads into {@code sink};'''); b=s.index('''    /** The set PINS a relational set's own property mappings declare''')
s=s[:a]+'''    /** The MAIN-TABLE columns property mappings read into {@code sink}, each resolved as {@code lines} holds it;
     * TRUE when every one is a plain read (no join slot). An embedded
     * block contributes its sub-mappings' columns (they read the owner's
     * row); its otherwise-fallback join and every join-carrying mapping
     * answer FALSE — their reads ride a slot the dedup lists beside the
     * columns. */
    private static boolean collectMappedColumns(List<PropertyMapping> pms, List<ResolvedSet.Line> lines,
            Set<String> sink) {
        boolean plain = true;
        for (int i = 0; i < lines.size(); i++) {
            List<ResolvedSet.Line> subs = lines.get(i).subs();
            switch (pms.get(i)) {
                case PropertyMapping.Column c -> sink.add(c.column());
                case PropertyMapping.EnumeratedColumn ec -> sink.add(ec.column());
                case PropertyMapping.Expression ignored -> { }            // its value's column (distinctValues)
                case PropertyMapping.EnumeratedExpression ignored -> { }
                case PropertyMapping.LocalProperty lp -> plain &= collectMappedColumns(List.of(lp.body()), subs, sink);
                case PropertyMapping.Embedded emb -> plain &= collectMappedColumns(emb.propertyMappings(), subs, sink);
                case PropertyMapping.OtherwiseEmbedded oe -> {
                    collectMappedColumns(oe.embedded(), subs, sink);
                    plain = false;
                }
                case PropertyMapping.Join ignored -> plain = false;
                case PropertyMapping.JoinTerminalColumn ignored -> plain = false;
                case PropertyMapping.InlineEmbedded ignored ->
                        plain &= collectMappedColumns(inlinedLines(lines.get(i)), subs, sink);
            }
        }
        return plain;
    }

'''+s[b:]
open(p,'w').write(s)
