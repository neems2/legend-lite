R='/tmp/claude-0/s/042001204567/scratchpad/wt/p633/core/src/main/java/com/legend/normalizer/'
def edit(name, pairs, root=R):
    p=root+name; s=open(p).read()
    for old,new in pairs:
        assert s.count(old)==1,(name,s.count(old),old[:90])
        s=s.replace(old,new)
    open(p,'w').write(s)
edit('MappingNormalizer.java',[
('''                case PropertyMapping.InlineEmbedded ignored ->
                        distinctValues(inlinedLines(line), line.subs(), scope, rowBind, p, values);
''','''                case PropertyMapping.InlineEmbedded ignored -> {
                    ClassMapping.Relational read = Objects.requireNonNull(line.splice()).read();
                    if (read != null) {
                        distinctValues(read.propertyMappings(), line.subs(), scope, rowBind, p, values);
                    }
                }
'''),
('''    /** The lines of the one set an Inline line splices, read off its owner's row as an embedded mapping's are, each as
     *  {@code line} holds it. */
    private static List<PropertyMapping> inlinedLines(ResolvedSet.Line line) {
        ResolvedSet.Splice splice = Objects.requireNonNull(line.splice());
        return Objects.requireNonNull(splice.read() != null ? splice.read() : splice.own()).propertyMappings();
    }

''',''),
('''            List<ResolvedSet.Line> subs = lines.get(i).subs();
            switch (pms.get(i)) {
''','''            ResolvedSet.Line line = lines.get(i);
            List<ResolvedSet.Line> subs = line.subs();
            switch (pms.get(i)) {
'''),
('''                case PropertyMapping.InlineEmbedded ignored ->
                        plain &= collectMappedColumns(inlinedLines(lines.get(i)), subs, sink);
''','''                case PropertyMapping.InlineEmbedded ignored -> {
                    ClassMapping.Relational read = Objects.requireNonNull(line.splice()).read();
                    plain &= read == null || collectMappedColumns(read.propertyMappings(), subs, sink);
                }
'''),
])
edit('SetWalk.java',[('lineSlots, grouped, md);\n            Map<String, SetNode> scope = new LinkedHashMap<>();','lineSlots, grouped, tree.lines());\n            Map<String, SetNode> scope = new LinkedHashMap<>();')])
