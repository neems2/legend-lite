import pathlib, sys
D = pathlib.Path('/tmp/claude-0/s/042001204567/scratchpad/land/core/src/main/java/com/legend/normalizer')
def edit(name, pairs):
    p = D / name; s = p.read_text()
    for old, new, n in pairs:
        c = s.count(old)
        if c != n:
            sys.exit(f'{name}: {c} of {n}: {old[:90]!r}')
        s = s.replace(old, new)
    p.write_text(s)
edit('MappingNormalizer.java', [
 # the stamp reads the resolved set
 ('relationalSourceOf(rSrc)', 'relationalSourceOf(md, rSrc)', 2),
 ('''        ResolvedSet resolved = md.resolved(rcm);
        LegacyMappingDefinition.TableReference main = resolved != null ? resolved.main()
                : SetWalk.mainTableOf(rcm, SetFrame.of(rcm, md, model), model);
        if (main == null) {''',
  '''        ResolvedSet resolved = resolvedOf(md, rcm);
        LegacyMappingDefinition.TableReference main = resolved.main();
        if (main == null) {''', 1),
 ('''    /**
     * The RESOLVED main source of a relational set: explicit
     * {@code ~mainTable}, or the engine-parity inference when absent
     * (real engine: the table of the first direct column binding when
     * all agree; corpus mappings rarely spell {@code ~mainTable}). Null
     * for sets with nothing to infer from (the synthesis walls loudly). THE one resolution &mdash;
     * both the function synthesis and the {@code ClassBinding} stamp
     * read this, so the derivation logic exists in exactly one place.
     */
    static LegacyMappingDefinition.@com.legend.base.Nullable TableReference
            resolvedMainTable(ClassMapping.Relational rcm) {
        return rcm.mainTable() != null ? rcm.mainTable() : inferMainTable(rcm);
    }

    /** The {@code ClassBinding} STAMP for a relational set — cached
     * answers computed by the SAME resolution the function synthesis
     * uses ({@link #resolvedMainTable}); consumers read them verbatim
     * (the {@code RelationalSource} razor). TOTAL: a set whose synthesis
     * is about to wall never reaches it (the wall poisons first). */
    static MappingDefinition.RelationalSource
            relationalSourceOf(ClassMapping.Relational rcm) {
        var main = resolvedMainTable(rcm);
''',
  '''    /** A relational set whose function is written, as the mapping's record resolved it. */
    private static ResolvedSet resolvedOf(ResolvedMapping md, ClassMapping.Relational rcm) {
        return java.util.Objects.requireNonNull(md.resolved(rcm), "a set the mapping's record resolved");
    }

    /** The {@code ClassBinding} STAMP for a relational set, from the resolution its function is written from;
     * consumers read it verbatim (the {@code RelationalSource} razor). TOTAL: a set whose synthesis
     * is about to wall never reaches it (the wall poisons first). */
    static MappingDefinition.RelationalSource
            relationalSourceOf(ResolvedMapping md, ClassMapping.Relational rcm) {
        var main = resolvedOf(md, rcm).main();
''', 1),
 # what a set that extends another is built from
 ('''     * it and maps nothing of its own is built from it ({@link #extended}), not expanded again. {@code set}: the set
     * as it was expanded; {@code lines}: its record's lines; {@code resolved}: the set as the mapping's record
     * resolved it, null for a set the record did not resolve.
     */
    record Built(ClassMapping.Relational set, RelationalParts parts, List<com.legend.model.SetBody.Line> lines,
            @com.legend.base.Nullable ResolvedSet resolved) {
    }
''',
  '''     * it and maps nothing of its own is built from it ({@link #extended}), not expanded again. {@code set}: the set
     * as it was expanded; {@code lines}: its record's lines; {@code resolved}: the set as the mapping's record
     * resolved it.
     */
    record Built(ClassMapping.Relational set, RelationalParts parts, List<com.legend.model.SetBody.Line> lines,
            ResolvedSet resolved) {
    }
''', 1),
 ('''        String classFqn = rcm.className();
        Built parent = sourceOverride == null ? ledger.built(rcm.extendsSetId()) : null;
        Built built = parent == null ? null : extended(md, rcm, resolved, parent, model);
        if (built == null) {
            int written = ledger.written();
            RelationalParts parts = synthTableBackedParts(md, rcm, resolved, model, ledger, sourceOverride);
            java.util.Set<String> trusted = new java.util.HashSet<>();
            Map<String, SetNode.Bound> declared = declaredValues(parts.fields(), parts.declared(), trusted);
            Map<String, SetNode.Bound> again = parts.again();
            List<com.legend.model.SetBody.Line> lines = new ArrayList<>(declared.size() + again.size());
            declared.forEach((name, key) -> lines.add(line(name, key, parts.rowBind(), trusted.contains(name))));
            again.forEach((name, key) -> lines.add(new com.legend.model.SetBody.Line(name, key.value(),
                    key.isLocal(), null, false)));
            built = new Built(rcm, parts, List.copyOf(lines), resolved);
            if (sourceOverride != null || ledger.written() != written) {
                // what the expansion recorded is recorded against this set's class: a set built from this one
                // would record nothing
                return body(built);
            }
        }
        ledger.built(ResolvedMapping.idOf(rcm), built);
        return body(built);
    }

    private static com.legend.model.SetBody body(Built built) {
        String classFqn = built.set().className();
        RelationalParts parts = built.parts();
        List<com.legend.model.SetBody.Line> lines = built.lines();
        return new com.legend.model.SetBody(classFqn, parts.pipeline(), parts.rowBind(), lines);
    }
''',
  '''        Built parent = resolved == null ? null : ledger.built(rcm.extendsSetId());
        Built extended = resolved == null || parent == null ? null : extended(md, rcm, resolved, parent, model);
        if (extended != null) {
            ledger.built(ResolvedMapping.idOf(rcm), extended);
            return body(rcm, extended.parts(), extended.lines());
        }
        int written = ledger.written();
        RelationalParts parts = synthTableBackedParts(md, rcm, resolved, model, ledger, sourceOverride);
        java.util.Set<String> trusted = new java.util.HashSet<>();
        Map<String, SetNode.Bound> declared = declaredValues(parts.fields(), parts.declared(), trusted);
        Map<String, SetNode.Bound> again = parts.again();
        List<com.legend.model.SetBody.Line> lines = new ArrayList<>(declared.size() + again.size());
        declared.forEach((name, key) -> lines.add(line(name, key, parts.rowBind(), trusted.contains(name))));
        again.forEach((name, key) -> lines.add(new com.legend.model.SetBody.Line(name, key.value(),
                key.isLocal(), null, false)));
        List<com.legend.model.SetBody.Line> kept = List.copyOf(lines);
        // what the expansion recorded is recorded against this set's class: a set built from this one would record
        // nothing
        if (resolved != null && ledger.written() == written) {
            ledger.built(ResolvedMapping.idOf(rcm), new Built(rcm, parts, kept, resolved));
        }
        return body(rcm, parts, kept);
    }

    private static com.legend.model.SetBody body(ClassMapping.Relational rcm, RelationalParts parts,
            List<com.legend.model.SetBody.Line> lines) {
        return new com.legend.model.SetBody(rcm.className(), parts.pipeline(), parts.rowBind(), lines);
    }
''', 1),
 ('''    private static @com.legend.base.Nullable Built extended(ResolvedMapping md, ClassMapping.Relational rcm,
            @com.legend.base.Nullable ResolvedSet resolved, Built parent, ModelBuilder model) {
''',
  '''    private static @com.legend.base.Nullable Built extended(ResolvedMapping md, ClassMapping.Relational rcm,
            ResolvedSet resolved, Built parent, ModelBuilder model) {
''', 1),
 ('''                || !declaredAlike(rcm, resolved, of, parent.resolved(), model)) {
''', '''                || !declaredAlike(rcm, resolved, of, parent.resolved())) {
''', 1),
 ('''        // the set's resolution found the filter; a set whose database lacks it is refused and never built
        ResolvedSet.Direct found = (resolved != null ? resolved
                : ResolvedSet.of(rcm, main, null, md, model, null)).direct();
        DatabaseDefinition.FilterDefinition filter = java.util.Objects.requireNonNull(
                java.util.Objects.requireNonNull(found, "a direct filter resolved in no database").filter(),
''',
  '''        // the set's resolution found the filter; a set whose database lacks it is refused and never built
        DatabaseDefinition.FilterDefinition filter = java.util.Objects.requireNonNull(
                java.util.Objects.requireNonNull(resolved.direct(), "a direct filter resolved in no database").filter(),
''', 1),
 ('''    private static boolean declaredAlike(ClassMapping.Relational set, @com.legend.base.Nullable ResolvedSet resolved,
            ClassMapping.Relational other, @com.legend.base.Nullable ResolvedSet otherResolved, ModelBuilder model) {
        if (set.className().equals(other.className())) {
            return true;
        }
        Declared own = resolved != null ? resolved.declared() : Declared.ofSet(set, null, model);
        Declared others = otherResolved != null ? otherResolved.declared() : Declared.ofSet(other, null, model);
        return own != null && others != null && own.alike(others);
''',
  '''    private static boolean declaredAlike(ClassMapping.Relational set, ResolvedSet resolved,
            ClassMapping.Relational other, ResolvedSet otherResolved) {
        if (set.className().equals(other.className())) {
            return true;
        }
        Declared own = resolved.declared();
        Declared others = otherResolved.declared();
        return own != null && others != null && own.alike(others);
''', 1),
])
edit('AggregateViewLift.java', [
 ('MappingNormalizer.relationalSourceOf(view.set())', 'MappingNormalizer.relationalSourceOf(md, view.set())', 1),
])
print('ok')
