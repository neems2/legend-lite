import pathlib, sys
N = pathlib.Path('/tmp/claude-0/s/042001204567/scratchpad/land/core/src/main/java/com/legend/normalizer')
def edit(name, pairs):
    p = N / name; s = p.read_text()
    for old, new in pairs:
        c = s.count(old)
        if c != 1: sys.exit(f'{name}: {c}: {old[:100]!r}')
        s = s.replace(old, new)
    p.write_text(s)
edit('Pipeline.java', [
 ('''    // Structural identity of each emitted physical sub-row hop: the
    // ordered list of join names from the main table maps to the slot
    // name actually used in the pipeline. This is the dedup key (so a
    // chain [A, B] never collides with a single join literally named
    // "A__B") AND the lookup readers use to recover the slot name,
    // rather than re-flattening the hop list (which is lossy).
    final Map<List<String>, String> pathToSlot = new LinkedHashMap<>();
''', '''    /** The slot of each physical sub-row hop: chains that begin with the same joins share their hops. */
    final Map<Step, String> slotOfStep = new java.util.HashMap<>();
    /** The slot each chain ends at, by the chain as it is written, which is how a line or an expression names it. */
    final Map<Written, String> slotOfChain = new java.util.HashMap<>();
'''),
 ('''    /** The section the pipeline's text is written in: the mapping's, or a view's database's. */
''', '''    /** A physical hop: the slot it starts from, null for the set's own row, and the join it takes. The join is its
     *  definition itself: two databases may each declare one of the same name, or one that reads alike. */
    record Step(@com.legend.base.Nullable String from, DatabaseDefinition.JoinDefinition join) {
        @Override public boolean equals(@com.legend.base.Nullable Object other) {
            return other instanceof Step step && join == step.join && java.util.Objects.equals(from, step.from);
        }

        @Override public int hashCode() {
            return 31 * System.identityHashCode(join) + java.util.Objects.hashCode(from);
        }
    }

    /** A chain as it is written: the database it names before its first hop, and its hops. */
    record Written(@com.legend.base.Nullable String db, List<JoinChainElement> hops) {
    }

    /** The section the pipeline's text is written in: the mapping's, or a view's database's. */
'''),
 ('''            @Override public String slotFor(List<JoinChainElement> chain) {
                return JoinChainEmission.slotFor(Pipeline.this, chain);
''', '''            @Override public String slotFor(@com.legend.base.Nullable String db, List<JoinChainElement> chain) {
                return JoinChainEmission.slotFor(Pipeline.this, db, chain);
'''),
 ('''import com.legend.model.JoinChainElement;
''', '''import com.legend.model.DatabaseDefinition;
import com.legend.model.JoinChainElement;
'''),
])
edit('RelOpTranslator.java', [
 ('''        /** Alias of the hoisted join step for {@code chain}; loud if absent. */
        @com.legend.base.Nullable String slotFor(List<JoinChainElement> chain);
''', '''        /** Alias of the hoisted join step for {@code chain}, written from {@code db}; loud if absent. */
        @com.legend.base.Nullable String slotFor(@com.legend.base.Nullable String db, List<JoinChainElement> chain);
'''),
 ('''                @Override public String slotFor(List<JoinChainElement> chain) {
''', '''                @Override public String slotFor(@com.legend.base.Nullable String db,
                        List<JoinChainElement> chain) {
'''),
 ('pipeline.slotFor(jn.chain()),', 'pipeline.slotFor(jn.databaseName(), jn.chain()),'),
])
edit('SetWalk.java', [
 ('JoinChainEmission.slotFor(w.pipeline(), j.joins());', 'JoinChainEmission.slotFor(w.pipeline(), j.database(), j.joins());'),
 ('JoinChainEmission.slotFor(w.pipeline(), jtc.joins());', 'JoinChainEmission.slotFor(w.pipeline(), jtc.database(), jtc.joins());'),
])
edit('JoinChainEmission.java', [
 ('''            // Dedup. Physical sub-row hops are identified by their STRUCTURED
            // prefix path (the ordered join names from the main table), so a
            // chain [A, B] and a single join literally named "A__B" stay
            // distinct. Class-instance hops dedup on the property name, since
            // their slot is the property, not a flattened chain.
            List<String> pathKey = emitNavigate ? null : List.copyOf(prefixPath);
''', '''            // Dedup. A physical sub-row hop is the join it takes from the slot
            // it starts from. Class-instance hops dedup on the property name, since
            // their slot is the property, not a flattened chain.
            Pipeline.Step step = emitNavigate ? null : new Pipeline.Step(prevAlias, jd);
            Pipeline.Written upToHere = emitNavigate ? null
                    : new Pipeline.Written(chainDb, List.copyOf(hops.subList(0, i + 1)));
'''),
 ('''                String existing = p.pathToSlot.get(pathKey);
                if (existing != null) {
''', '''                String existing = p.slotOfStep.get(step);
                if (existing != null) {
                    p.slotOfChain.put(upToHere, existing);
'''),
 ('''            // human-readable "__"-joined path, disambiguated only if that name
            // would clash with a different slot (the structured pathKey, not
            // the name, is the identity readers resolve through slotFor).
            String slotAlias = emitNavigate ? navAlias : uniqueSlotName(p, pathKey);
''', '''            // human-readable "__"-joined path, disambiguated only if that name
            // would clash with a different slot.
            String slotAlias = emitNavigate ? navAlias : uniqueSlotName(p, prefixPath);
'''),
 ('''                p.pathToSlot.put(pathKey, slotAlias);
''', '''                p.slotOfStep.put(step, slotAlias);
                p.slotOfChain.put(upToHere, slotAlias);
'''),
 ('        String terminal = slotFor(p, filter.joins());\n', '        String terminal = slotFor(p, filter.sourceDb(), filter.joins());\n'),
 ('            String slot = slotFor(p, joins.subList(0, i + 1));\n', '            String slot = slotFor(p, filter.sourceDb(), joins.subList(0, i + 1));\n'),
 ('''     * collision — e.g. chain {@code [A, B]} vs a single join named
     * {@code "A__B"}), a deterministic suffix is appended until the name is
     * free. The structured {@link Pipeline#pathToSlot} key, not this name,
     * is the dedup identity; readers recover the name via {@link #slotFor}.
     */
    static String uniqueSlotName(Pipeline p,
            @com.legend.base.Nullable List<String> path) {
''', '''     * collision — e.g. chain {@code [A, B]} vs a single join named
     * {@code "A__B"}, or two databases' joins of one name), a deterministic
     * suffix is appended until the name is free. {@link Pipeline#slotOfStep},
     * not this name, is the dedup identity; readers recover the name via
     * {@link #slotFor}.
     */
    static String uniqueSlotName(Pipeline p, List<String> path) {
'''),
 ('''    /** Ordered join names of a chain — the structured {@link Pipeline#pathToSlot} key. */
    static List<String> joinPath(List<JoinChainElement> hops) {
        List<String> names = new ArrayList<>(hops.size());
        for (JoinChainElement h : hops) names.add(h.joinName());
        return names;
    }

''', ''),
 ('''     * Recover the pipeline slot name a physical chain was emitted under.
     * Resolves through the structured path registry (collision-proof).
     * A miss is LOUD''', '''     * Recover the pipeline slot name a physical chain, written from the
     * database {@code db}, was emitted under.
     * A miss is LOUD'''),
 ('''    static String slotFor(Pipeline p, List<JoinChainElement> hops) {
        List<String> key = joinPath(hops);
        String slot = p.pathToSlot.get(key);
        if (slot == null) {
            throw new NotImplementedException("join chain " + key
''', '''    static String slotFor(Pipeline p, @com.legend.base.Nullable String db, List<JoinChainElement> hops) {
        String slot = p.slotOfChain.get(new Pipeline.Written(db, hops));
        if (slot == null) {
            throw new NotImplementedException("join chain " + hops.stream().map(JoinChainElement::joinName).toList()
'''),
])
edit('MappingNormalizer.java', [
 ('''            String bound = null;
            if (c.binding() != null) {
                // a line read through a Binding''', '''            if (c.binding() != null) {
                // a line read through a Binding'''),
 ('''                    MappingReferences.binding(c.property(), c.binding(), nr, md.qualifiedName(), model);
                }
                if (fields == null) {
                    continue;
                }
                bound = BoundDocument.readClass(ownerClassFqn, c.property(), c.binding(), model);
                if (bound == null) {
                    // not read yet: left out of the instance, so a query that reads it is refused
                    continue;
                }
            }
''', '''                    MappingReferences.binding(c.property(), c.binding(), nr, md.qualifiedName(), model);
                }
            }
'''),
 ('''                em = decode.mapping();
            }
            if (fields == null) {
                continue;
            }
            // a line's expression reads this row as $src, the row's name
''', '''                em = decode.mapping();
            }
            if (fields == null) {
                continue;
            }
            String bound = null;
            if (c.binding() != null) {
                bound = BoundDocument.readClass(ownerClassFqn, c.property(), c.binding(), model);
                if (bound == null) {
                    // not read yet: left out of the instance, so a query that reads it is refused
                    continue;
                }
            }
            // a line's expression reads this row as $src, the row's name
'''),
])
print('ok')
