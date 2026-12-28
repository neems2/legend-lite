R='/tmp/claude-0/s/042001204567/scratchpad/wt/p633/core/src/main/java/com/legend/normalizer/'
def edit(name, pairs, root=R):
    p=root+name; s=open(p).read()
    for old,new in pairs:
        assert s.count(old)==1,(name,s.count(old),old[:90])
        s=s.replace(old,new)
    open(p,'w').write(s)
edit('ResolvedSet.java',[
('''     * the id, several, or one of a class the property does not hold; a splice that returns to itself is the
     * walk's to refuse.
     */
    record Splice(ClassMapping.@Nullable Relational own, ClassMapping.@Nullable Relational read,
            @Nullable Declared declared, @Nullable String refusal) {
    }
''','''     * the id, several, or one of a class the property does not hold; a splice that returns to itself is the
     * walk's to refuse. {@code apart}: the chains the expressions of an included mapping's set take, none of them
     * written with the line's set's.
     */
    record Splice(ClassMapping.@Nullable Relational own, ClassMapping.@Nullable Relational read,
            @Nullable Declared declared, @Nullable String refusal, List<Chain> apart) {
    }
'''),
('''            // routes are refused here. An included mapping's set is read off the row with no chain of its own
            // written: its lines are resolved for the lines they hold, their navigations and routes kept nowhere
            List<Line> subs = List.of();
''','''            // routes are refused here. An included mapping's set is read off the row with no chain of its own
            // written: its expressions' navigations are kept apart, and its routes nowhere
            List<Chain> inLines = own != null ? in.inLines() : new ArrayList<>(0);
            List<Line> subs = List.of();
'''),
('''                        own != null ? in.inLines() : new ArrayList<>(), spliced));
''','''                        inLines, spliced));
'''),
('''            return new Line(null, null, subs, null, new Splice(own, read, splice, refusal), false, false, stored,
                    null);
''','''            return new Line(null, null, subs, null, new Splice(own, read, splice, refusal,
                    own != null ? List.of() : inLines), false, false, stored, null);
'''),
])
