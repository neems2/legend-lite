import re,sys
N='/home/user/legend-lite/core/src/main/java/com/legend/normalizer/'
def edit(f, pairs):
    p=N+f; s=open(p).read()
    for old,new,*n in pairs:
        want=n[0] if n else 1
        c=s.count(old)
        if c!=want: sys.exit(f"{f}: {c} matches, wanted {want}: {old[:90]!r}")
        s=s.replace(old,new)
    open(p,'w').write(s)

edit('SetFrame.java',[(
'''/**
 * What the load step finds of a relational set before it resolves its lines: the table its rows are read from, the
 * one it writes or the one its lines' columns name, and the chain of a filter it reads through joins. Found once
 * for each relational set of the mapping's view and kept whether or not the set's rules hold: the set's check, its
 * resolution and legend-pure's structure rules all read it. {@code refusal}: why the columns of a set that writes
 * no main table name none.
 */''',
'''/**
 * What the load step finds of a relational set before it resolves its lines: the table its rows are read from, the
 * one it writes or the one its lines' columns name, and the chain of a filter it reads through joins. Found once
 * for each relational set of the mapping, before anything asks which table a set reads, and kept whether or not the
 * set's rules hold. {@code refusal}: why the columns of a set that writes no main table name none.
 */'''),(
'''    /** The chain of the filter {@code set} reads through joins,''',
'''    /** The table the rows of {@code set}, a set with no frame, are read from: the one it writes, else the one its
     *  lines' columns name; null where they name none, or several. */
    static LegacyMappingDefinition.@Nullable TableReference tableOf(ClassMapping.Relational set) {
        return set.mainTable() != null ? set.mainTable() : MappingNormalizer.mainTableByColumns(set, null).table();
    }

    /** The chain of the filter {@code set} reads through joins,''')])

edit('ResolvedMapping.java',[(
'''    /** The frame of {@code set}, a relational set of this mapping; null for a set of a mapping it includes, which
     *  the record frames nowhere. */
    @com.legend.base.Nullable SetFrame frame(ClassMapping.Relational set) {
        return frames.get(set);
    }
''',
'''    /** This record with the frames of its relational sets. */
    ResolvedMapping withFrames(Map<ClassMapping, SetFrame> frames) {
        return new ResolvedMapping(this, invalid, invalidAssociations, resolvedAssociations, expansionMapping,
                resolved, declaredSets, frames);
    }

    /** The frame of {@code set}, a relational set of this mapping; null for a set of a mapping it includes, which
     *  the record frames nowhere. */
    @com.legend.base.Nullable SetFrame frame(ClassMapping.Relational set) {
        return frames.get(set);
    }

    /** The table the rows of {@code set}, a relational set this mapping sees, are read from; null where it has
     *  none. */
    LegacyMappingDefinition.@com.legend.base.Nullable TableReference mainOf(ClassMapping.Relational set) {
        SetFrame frame = frames.get(set);
        return frame != null ? frame.main() : SetFrame.tableOf(set);
    }

    /** The table {@code classFqn} is read from as this mapping sees it: its root set's, which {@code .all()} and
     *  every association's predicate read, else its first set's that has one; null where no relational set of the
     *  class has one. */
    LegacyMappingDefinition.@com.legend.base.Nullable TableReference mainOf(
            @com.legend.base.Nullable String classFqn) {
        LegacyMappingDefinition.TableReference first = null;
        for (ClassMapping.Relational set : relationalSets(classFqn)) {
            LegacyMappingDefinition.TableReference main = mainOf(set);
            if (main != null && set.root()) {
                return main;
            }
            if (first == null) {
                first = main;
            }
        }
        return first;
    }
'''),(
'''    /** {@code set} as the record resolved it; null for a set the record did not resolve (a view's frame, an
     *  aggregate view's set). */''',
'''    /** {@code set} as the record resolved it; null for a set the record did not resolve (one it refused, one
     *  rewritten over a view's frame). */''')])

edit('MappingValidation.java',[(
'''        ResolvedMapping view = MappingReferences.expansionView(r, model);
        Set<String> mapped''',
'''        // each relational set's frame, by the set: of a set already invalid too, which the structure rules read
        List<ClassMapping> held = r.classMappings();
        Map<ClassMapping, SetFrame> frames = new java.util.IdentityHashMap<>();
        for (ClassMapping cm : held) {
            if (cm instanceof ClassMapping.Relational rcm) {
                frames.put(rcm, SetFrame.of(rcm, r, model));
            }
        }
        ResolvedMapping view = MappingReferences.expansionView(r.withFrames(frames), model);
        // the view holds each of the mapping's sets at its place, an association's lines added to some: joins, which
        // name no main table, so a set so rebuilt has the frame it had. A set of an included mapping it holds a copy
        // of has one of its own
        List<ClassMapping> viewed = view.classMappings();
        for (int at = 0; at < viewed.size(); at++) {
            if (!(viewed.get(at) instanceof ClassMapping.Relational rcm) || frames.containsKey(rcm)) {
                continue;
            }
            if (at >= held.size()) {
                frames.put(rcm, SetFrame.of(rcm, view, model));
                continue;
            }
            if (!ResolvedMapping.idOf(held.get(at)).equals(ResolvedMapping.idOf(rcm))) {
                throw new IllegalStateException("the expansion's view moved the set "
                        + ResolvedMapping.idOf(held.get(at)) + " of " + r.qualifiedName());
            }
            frames.put(rcm, java.util.Objects.requireNonNull(frames.get(held.get(at)),
                    "the frame of a relational set of the mapping"));
        }
        Set<String> mapped'''),(
'''        // each relational set's frame, by the set: of a set already invalid too, which the structure rules read.
        // The view holds each of the mapping's sets at its place, a line of an association's added to some: the
        // frame of a set so rebuilt is its frame as the mapping holds it, which the structure rules ask by
        List<ClassMapping> held = r.classMappings();
        List<ClassMapping> viewed = view.classMappings();
        Map<ClassMapping, SetFrame> frames = new java.util.IdentityHashMap<>();
        for (int at = 0; at < viewed.size(); at++) {
            if (!(viewed.get(at) instanceof ClassMapping.Relational rcm)) {
                continue;
            }
            SetFrame frame = SetFrame.of(rcm, view, model);
            frames.put(rcm, frame);
            if (at < held.size() && held.get(at) != rcm) {
                if (!ResolvedMapping.idOf(held.get(at)).equals(ResolvedMapping.idOf(rcm))) {
                    throw new IllegalStateException("the expansion's view moved the set "
                            + ResolvedMapping.idOf(held.get(at)) + " of " + r.qualifiedName());
                }
                frames.put(held.get(at), frame);
            }
        }
''',''),(
'''                Resolved set = MappingReferences.checkSet(cm, view, model, mapped,
                        aggregateViews(cm, setsPerClass), associationLines, resolved, columns, frames);
                if (set != null) {
                    resolved.put(cm, set);
                }
''',
'''                resolved.put(cm, MappingReferences.checkSet(cm, view, model, mapped,
                        aggregateViews(cm, setsPerClass), associationLines, resolved, columns));
''')])

edit('MappingReferences.java',[(
'''     * whether the expansion synthesizes the set's AggregationAware views after it (a root or sole set's). The
     * set as it was resolved; null for a relational set whose routes are a gap of lite's. {@code resolved}: the
     * mapping's sets resolved so far, each
     * by the set. {@code columns}: where the set's first column its store lacks is kept,
     * by the set's id (its own, else the first of its views'): the record raises it after every set's other rules.
     * {@code frames}: the frame of each relational set of the view, by the set.
     */
    static @com.legend.base.Nullable Resolved checkSet(ClassMapping cm, ResolvedMapping md, ModelBuilder model,
            Set<String> mapped, boolean aggregateViews, Set<AssociationLine> associationLines,
            Map<ClassMapping, Resolved> resolvedSets, Map<String, ModelException> columns,
            Map<ClassMapping, SetFrame> frames) {''',
'''     * whether the expansion synthesizes the set's AggregationAware views after it (a root or sole set's). The
     * set as it was resolved. {@code resolvedSets}: the sets resolved so far, each by the set, where the sets
     * {@code cm}'s function is written of beside its own are kept too: its views', and the sole member of an
     * inheritance. {@code columns}: where the set's first column its store lacks is kept,
     * by the set's id (its own, else the first of its views'): the record raises it after every set's other rules.
     */
    static Resolved checkSet(ClassMapping cm, ResolvedMapping md, ModelBuilder model,
            Set<String> mapped, boolean aggregateViews, Set<AssociationLine> associationLines,
            Map<ClassMapping, Resolved> resolvedSets, Map<String, ModelException> columns) {'''),(
'''                ResolvedSet resolved = relational(rcm, java.util.Objects.requireNonNull(frames.get(rcm),
                        "the frame of a relational set of the view"), md, model, mapped, associationLines,''',
'''                ResolvedSet resolved = relational(rcm, java.util.Objects.requireNonNull(md.frame(rcm),
                        "the frame of a relational set of the view"), md, model, mapped, associationLines,'''),(
'''                        relational(view.set(), SetFrame.of(view.set(), md, model), md, model, mapped,
                                associationLines, null, id, columns);
''',
'''                        resolvedSets.put(view.set(), relational(view.set(), SetFrame.of(view.set(), md, model), md,
                                model, mapped, associationLines, null, id, columns));
'''),(
'''                if (found.sets().size() == 1) {
                    // the member is held here as its own set is; an included mapping's is framed for this check
                    ClassMapping.Relational member = (ClassMapping.Relational) found.sets().get(0);
                    SetFrame own = frames.get(member);
                    relational(member, own != null ? own : SetFrame.of(member, md, model), md, model, mapped,
                            associationLines, null, null, null);
                }
''',
'''                if (found.sets().size() == 1) {
                    // the member is held here as its own set is; an included mapping's is resolved for this one
                    ClassMapping.Relational member = (ClassMapping.Relational) found.sets().get(0);
                    if (!resolvedSets.containsKey(member)) {
                        SetFrame own = md.frame(member);
                        resolvedSets.put(member, relational(member, own != null ? own
                                : SetFrame.of(member, md, model), md, model, mapped, associationLines, null, null,
                                null));
                    }
                }
'''),(
'''                // a set of an included mapping is no set of this record's: its table is found for this line
                SetFrame own = md.frame(rcm);
                LegacyMappingDefinition.TableReference main = own != null ? own.named()
                        : rcm.mainTable() != null ? rcm.mainTable() : MappingNormalizer.inferMainTable(rcm, model);
''',
'''                // a set of an included mapping is no set of this record's: its table is found for this line
                SetFrame own = md.frame(rcm);
                LegacyMappingDefinition.TableReference main = (own != null ? own : SetFrame.of(rcm, md, model))
                        .named();
'''),(
'''    /** MappingNormalizer.synthRelational: the set resolved, each of its rules held; null where its routes are a
     *  gap of lite's, and nothing is built of it. {@code parent}: the set it extends, resolved and held to each
     *  rule, where that is known: a set that reads as its parent does is held as its parent was, its own filter
     *  apart. {@code columns}: where the first column the set reads that its store lacks is kept under {@code id}
     *  once the set's rules hold, a gap of lite's among them; null where the set is checked for another's sake. */
    private static @com.legend.base.Nullable ResolvedSet relational(ClassMapping.Relational rcm, SetFrame frame,''',
'''    /** MappingNormalizer.synthRelational: the set resolved, each of its rules held as far as its routes let the
     *  walk go (past a gap of lite's in them nothing is decided, and nothing is built). {@code parent}: the set it
     *  extends, resolved and held to each
     *  rule, where that is known: a set that reads as its parent does is held as its parent was, its own filter
     *  apart. {@code columns}: where the first column the set reads that its store lacks is kept under {@code id}
     *  once the set's rules hold, a gap of lite's among them; null where the set is checked for another's sake. */
    private static ResolvedSet relational(ClassMapping.Relational rcm, SetFrame frame,'''),(
'''        boolean held = true;
        if (parent != null && resolved.readsAs(parent)) {''',
'''        if (parent != null && resolved.readsAs(parent)) {'''),(
'''            held = new SetWalk(resolved, md, model, mapped, associationLines).decide();
        }''',
'''            new SetWalk(resolved, md, model, mapped, associationLines).decide();
        }'''),(
'''        return held ? resolved : null;
''',
'''        return resolved;
''')])

edit('SetWalk.java',[(
'''    /** The walk where it only decides: whether the set was held to every rule. Not where its routes are a gap of
     *  lite's: nothing past them is decided. */
    boolean decide() {
        innerSource();
        Routes routes = routes();
        if (routes == null) {
            return false;
        }
        passes(routes);
        return true;
    }
''',
'''    /** The walk where it only decides. Nothing is decided past routes that are a gap of lite's. */
    void decide() {
        innerSource();
        Routes routes = routes();
        if (routes != null) {
            passes(routes);
        }
    }
''')])

edit('ImplicitInheritance.java',[(
'''            LegacyMappingDefinition.TableReference childMain =
                    child.mainTable() != null ? child.mainTable()
                            : MappingNormalizer.inferMainTableQuiet(child);
            if (childMain == null) {
                rewritten.add(cm);
                continue;
            }
            ClassMapping.Relational ancestor = nearestMappedAncestor(
                    childMain, child.className(), model, byClass);
''',
'''            ClassMapping.Relational ancestor = nearestMappedAncestor(child, model, byClass);
'''),(
'''    private static ClassMapping.@com.legend.base.Nullable Relational nearestMappedAncestor(
            LegacyMappingDefinition.TableReference childMain,
            String childClass, ModelBuilder model,
            Map<String, List<ClassMapping.Relational>> byClass) {
        // ancestors nearest-first (the kernel's breadth-first order)
        for (String cls : model.knowledge().ancestorsAndSelf(childClass)) {
            if (cls.equals(childClass)) {
                continue;
            }
            List<ClassMapping.Relational> cands = byClass
                    .getOrDefault(cls, List.of()).stream()
                    .filter(a -> {
                        var am = a.mainTable() != null ? a.mainTable()
                                : MappingNormalizer.inferMainTableQuiet(a);
                        return am != null && am.equals(childMain);
                    })
                    .toList();
            if (cands.size() == 1) {
                return cands.get(0);
            }
            if (!cands.isEmpty()) {
                return null;   // ambiguous — stay loud downstream
            }
        }
        return null;
    }
''',
'''    private static ClassMapping.@com.legend.base.Nullable Relational nearestMappedAncestor(
            ClassMapping.Relational child, ModelBuilder model,
            Map<String, List<ClassMapping.Relational>> byClass) {
        LegacyMappingDefinition.TableReference main = null;
        // ancestors nearest-first (the kernel's breadth-first order)
        for (String cls : model.knowledge().ancestorsAndSelf(child.className())) {
            List<ClassMapping.Relational> sets = byClass.get(cls);
            if (sets == null || cls.equals(child.className())) {
                continue;
            }
            if (main == null) {
                main = SetFrame.tableOf(child);
                if (main == null) {
                    return null;
                }
            }
            ClassMapping.Relational over = null;
            for (ClassMapping.Relational set : sets) {
                if (main.equals(SetFrame.tableOf(set))) {
                    if (over != null) {
                        return null;    // ambiguous: stays loud downstream
                    }
                    over = set;
                }
            }
            if (over != null) {
                return over;
            }
        }
        return null;
    }
''')])
print("ok")
