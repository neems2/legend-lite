import sys,os
R=sys.argv[1]+'/core/src/main/java/com/legend/'
edits={}
def f(p):
    if p not in edits: edits[p]=open(R+p).read()
    return edits[p]
def sub(p,a,b,n=1):
    s=f(p); assert s.count(a)==n,(p,s.count(a),a[:90]); edits[p]=s.replace(a,b)

# --- what is noted of a body: an enumeration, in a set that is the typer's own
sub('compiler/spec/Typer.java','''    /** What was noted of the body being typed ({@link BodyNotes}). */
    private int notes;

    void note(int what) {
        notes |= what;
    }

    int notes() {
        return notes;
    }

    /** What typing a body gave, and what was noted of the body meanwhile ({@link BodyNotes}). */
    record Noted<R>(R typed, int notes) {
    }
''','''    /** What was noted of the body being typed. */
    private final java.util.EnumSet<BodyNote> notes = java.util.EnumSet.noneOf(BodyNote.class);

    void note(BodyNote what) {
        notes.add(what);
    }

    /** What was noted of the body being typed, so far. */
    java.util.Set<BodyNote> notes() {
        return notes.isEmpty() ? java.util.Set.of() : java.util.Set.copyOf(notes);
    }

    /** What typing a body gave, and what was noted of the body meanwhile. */
    record Noted<R>(R typed, java.util.Set<BodyNote> notes) {
    }
''')
sub('compiler/spec/Typer.java','''        int around = notes;
        notes = 0;
        try {
            R typed = body.get();
            return new Noted<>(typed, notes);
        } finally {
            notes = around;
        }
''','''        java.util.Set<BodyNote> around = notes();
        notes.clear();
        try {
            R typed = body.get();
            return new Noted<>(typed, notes());
        } finally {
            notes.clear();
            notes.addAll(around);
        }
''')
for n in ('CLASS_READ','QUANTIFIED','ACROSS_TYPES'): sub('compiler/spec/Typer.java','note(BodyNotes.%s)'%n,'note(BodyNote.%s)'%n)
sub('compiler/spec/SpecCompiler.java','''    /** What was noted of each function's body as it was typed ({@link BodyNotes}), where anything was. */
    private final Map<TypedFunction, Integer> noted = new IdentityHashMap<>();
''','''    /** What was noted of each function's body as it was typed, where anything was. */
    private final Map<TypedFunction, java.util.Set<BodyNote>> noted = new IdentityHashMap<>();
''')
sub('compiler/spec/SpecCompiler.java','        if (checked.notes() != 0) {\n','        if (!checked.notes().isEmpty()) {\n')
sub('compiler/spec/SpecCompiler.java','private static void refuseAcrossTypes(List<TypedSpec> body, int notes) {\n        if ((notes & BodyNotes.ACROSS_TYPES) != 0) {','private static void refuseAcrossTypes(List<TypedSpec> body, java.util.Set<BodyNote> notes) {\n        if (notes.contains(BodyNote.ACROSS_TYPES)) {')
sub('compiler/spec/SpecCompiler.java','''                        int notes = engineOnlyToo ? noted.getOrDefault(tf, 0) : 0;
                        if (notes != 0) {
''','''                        java.util.Set<BodyNote> notes =
                                engineOnlyToo ? noted.getOrDefault(tf, java.util.Set.of()) : java.util.Set.of();
                        if (!notes.isEmpty()) {
''')
sub('compiler/spec/SpecCompiler.java','if ((notes & BodyNotes.QUANTIFIED) != 0) {','if (notes.contains(BodyNote.QUANTIFIED)) {')
sub('compiler/spec/SpecCompiler.java','if ((notes & BodyNotes.CLASS_READ) != 0) {','if (notes.contains(BodyNote.CLASS_READ)) {')
sub('compiler/spec/SpecCompiler.java','if ((typed.notes() & BodyNotes.QUANTIFIED) != 0) {','if (typed.notes().contains(BodyNote.QUANTIFIED)) {')
sub('compiler/spec/SpecCompiler.java','if ((typed.notes() & BodyNotes.CLASS_READ) != 0) {','if (typed.notes().contains(BodyNote.CLASS_READ)) {')

# --- what a body leaves goes to who asked for it
sub('compiler/spec/BodyBuilder.java','''    private final @Nullable Left before;
    private @Nullable Left leaves;

    /** What the writing of one body leaves for those written after it ({@link BodyWriter#after}): {@code parts}, its
     *  writer's own, and what was noted of the body they are of ({@link BodyNotes}). */
    record Left(Object parts, int notes) {
    }

    BodyBuilder(Typer t, Env env) {
        this(t, env, null);
    }

    /** {@code before}: what the body this one is written after left. */
    BodyBuilder(Typer t, Env env, @Nullable Left before) {
        this.t = t;
        this.env = env;
        this.before = before;
        if (before != null) {
            t.note(before.notes());
        }
    }
''','''    private final @Nullable Left before;
    private final java.util.function.Consumer<Left> left;

    /** What the writing of one body leaves for those written after it ({@link BodyWriter#after}): {@code parts}, its
     *  writer's own, and what was noted of the body they are of. */
    record Left(Object parts, Set<BodyNote> notes) {
    }

    /** For a body no other is written after. */
    BodyBuilder(Typer t, Env env) {
        this(t, env, null, parts -> { });
    }

    /** {@code before}: what the body this one is written after left; {@code left}: takes what this one leaves. */
    BodyBuilder(Typer t, Env env, @Nullable Left before, java.util.function.Consumer<Left> left) {
        this.t = t;
        this.env = env;
        this.before = before;
        this.left = left;
        if (before != null) {
            before.notes().forEach(t::note);
        }
    }
''')
sub('compiler/spec/BodyBuilder.java','''    /** Leaves {@code parts} for the bodies written after this one, now written. */
    public void leave(Object parts) {
        leaves = new Left(parts, t.notes());
    }

    @Nullable Left leaves() {
        return leaves;
    }
''','''    /** Leaves {@code parts}, now written, for the bodies written after this one. */
    public void leave(Object parts) {
        left.accept(new Left(parts, t.notes()));
    }
''')
sub('compiler/spec/SpecCompiler.java','''            BodyBuilder b = new BodyBuilder(typer, scope, before);
            CompiledFunction compiled = new CompiledFunction(fn, List.of(returning(fn, written(fn, writer, b))));
            if (b.leaves() != null) {
                left.put(fn, b.leaves());
            }
            return compiled;
''','''            BodyBuilder b = new BodyBuilder(typer, scope, before, parts -> left.put(fn, parts));
            return new CompiledFunction(fn, List.of(returning(fn, written(fn, writer, b))));
''')

# --- a set taken whole
sub('compiler/spec/BodyBuilder.java','''    /** The instances of a set: {@code all}, the body of its function. */
    public static final class Instances {
        private final TypedSpec all;
        private final @Nullable TypedNewInstance each;
        private final Set<String> twice;

        private Instances(TypedSpec all, @Nullable TypedNewInstance each, Collection<Field> again) {
            this.all = all;
            this.each = each;
            this.twice = again.isEmpty() ? Set.of() : again.stream().map(Field::name)
                    .collect(java.util.stream.Collectors.toSet());
        }
''','''    /** The instances of a set: {@code all}, the body of its function. */
    public static final class Instances {
        private final TypedSpec all;
        private final @Nullable TypedNewInstance each;
        private final Set<String> twice;
        private final int lines;

        private Instances(TypedSpec all, @Nullable TypedNewInstance each, Lines written) {
            this.all = all;
            this.each = each;
            this.twice = written.again().isEmpty() ? Set.of() : written.again().stream().map(Field::name)
                    .collect(java.util.stream.Collectors.toSet());
            this.lines = written.fields().size();
        }

        /** Whether each instance holds what the set's lines give and nothing else, none of it refused. */
        public boolean asWritten() {
            return each != null && twice.isEmpty() && each.properties().size() == lines
                    && each.properties().values().stream().noneMatch(TypedRefusal.class::isInstance);
        }
''')
sub('compiler/spec/BodyBuilder.java','''    public Instances set(String classFqn, TypedSpec rows, String row, Function<TypedSpec, Lines> lines) {
        Type.RelationType of = Type.relationSchema(rows.info().type());
        if (of == null) {
            throw new TypeInferenceException("the set of '" + classFqn + "' maps the rows of a relation, and its rows"
                    + " are " + rows.info().type().typeName());
        }
        TypedVariable each = new TypedVariable(row, ExprType.one(of));
        Lines written = lines.apply(each);
        TypedSpec instance = instance(classFqn, written.fields(), written.again());
        return new Instances(MapChecker.ofRows(rows, function(each, instance)),
                instance instanceof TypedNewInstance made ? made : null, written.again());
    }
''','''    public Instances set(String classFqn, TypedSpec rows, String row, Function<TypedSpec, Lines> lines) {
        TypedVariable each = rowOf(classFqn, rows, row);
        Lines written = lines.apply(each);
        TypedSpec instance = instance(classFqn, written.fields(), written.again());
        return new Instances(MapChecker.ofRows(rows, function(each, instance)),
                instance instanceof TypedNewInstance made ? made : null, written);
    }

    /** The same where each holds what each of {@code like} holds ({@link Instances#asWritten}): {@code rows} are of one
     *  type with those of {@code like}, and the two classes declare the properties alike. */
    public TypedSpec set(String classFqn, TypedSpec rows, String row, Instances like) {
        return MapChecker.ofRows(rows, function(rowOf(classFqn, rows, row),
                NewChecker.like(t, classFqn, java.util.Objects.requireNonNull(like.each), env)));
    }

    private static TypedVariable rowOf(String classFqn, TypedSpec rows, String row) {
        Type.RelationType of = Type.relationSchema(rows.info().type());
        if (of == null) {
            throw new TypeInferenceException("the set of '" + classFqn + "' maps the rows of a relation, and its rows"
                    + " are " + rows.info().type().typeName());
        }
        return new TypedVariable(row, ExprType.one(of));
    }
''')
sub('compiler/spec/NewChecker.java','''    private static void requireClass(Typer t, String classFqn) {
''','''    /** A construction of {@code classFqn} that gives its properties what {@code of} gives them: its class declares each as
     *  {@code of}'s does. */
    static TypedSpec like(Typer t, String classFqn, TypedNewInstance of, Env env) {
        requireClass(t, classFqn);
        return made(t, classFqn, java.util.List.of(), of.properties(),
                com.legend.compiler.spec.typed.Evaluation.synthesized(), env);
    }

    private static void requireClass(Typer t, String classFqn) {
''')
sub('compiler/spec/NewChecker.java','''            typeArguments, Map<String, TypedSpec> properties, com.legend.compiler.spec.typed.Evaluation evaluation,
            Env env) {
''','''            typeArguments, Map<String, TypedSpec> bound, com.legend.compiler.spec.typed.Evaluation evaluation,
            Env env) {
        Map<String, TypedSpec> properties = bound;
''')
sub('compiler/spec/NewChecker.java','''                        && !properties.containsKey(s.name())) {
                    properties.put(''','''                        && !properties.containsKey(s.name())) {
                    if (properties == bound) {
                        properties = new LinkedHashMap<>(bound);
                    }
                    properties.put(''')

# --- the pipeline: what is its parent's is said where it is made
P='normalizer/Pipeline.java'
sub(P,'''    /** The pipeline of the set this one's extends, while all that is made here was made there. */
    private @com.legend.base.Nullable Pipeline like;
''','''    /** The pipeline of the set this one's extends, whose rows are these while the two are made alike; null where there is
     *  none, and where they part after the rows they start from. */
    private final @com.legend.base.Nullable Pipeline like;
''')
sub(P,'''    /** {@code rows}, and what they are made by: all that decides them but the rows they are made of. */
    private record Made(Object by, TypedSpec rows) {
    }
''','''    /** {@code rows}, and what they are made by: all that decides them but the rows they are made of. {@code alike}:
     *  whether these and all before them are made as those of the set this one's extends. */
    private record Made(Object by, TypedSpec rows, boolean alike) {
    }
''')
sub(P,'''    /** A pipeline of the rows of {@code main}. {@code like}: the one of the set its set extends. */
    Pipeline(BodyBuilder b, LiftedViews views, SynthesizedNames.Section names, StoreRelation main,
            @com.legend.base.Nullable Map<String, String> groupKeys, @com.legend.base.Nullable Pipeline like) {
        this(b, null, false, views, names, main, groupKeys, like);
    }
''','''    /** A pipeline of the rows of {@code main}. {@code parent}: the one of the set its set extends; {@code throughout}:
     *  whether what is made of the rows may be that one's too, or only the rows it starts from. */
    Pipeline(BodyBuilder b, LiftedViews views, SynthesizedNames.Section names, StoreRelation main,
            @com.legend.base.Nullable Map<String, String> groupKeys, @com.legend.base.Nullable Pipeline parent,
            boolean throughout) {
        this(b, null, false, views, names, main, groupKeys, parent, throughout);
    }
''')
sub(P,'''            @com.legend.base.Nullable Map<String, String> groupKeys, @com.legend.base.Nullable Pipeline like) {
        this.b = b;
''','''            @com.legend.base.Nullable Map<String, String> groupKeys, @com.legend.base.Nullable Pipeline parent,
            boolean throughout) {
        this.b = b;
''')
sub(P,'''        this.like = like;
        this.expr = rows != null ? rows : start();
''','''        this.like = throughout ? parent : null;
        this.expr = rows != null ? rows : start(parent);
''')
sub(P,'''    private TypedSpec start() {
        From from = new From(main.db(), main.table(), main.view());
        if (like != null && !like.made.get(0).by().equals(from)) {
            like = null;
        }
        Made start = like != null && main.view() == null ? like.made.get(0) : new Made(from, main.rows(b, views));
        made.add(start);
        return start.rows();
    }
''','''    private TypedSpec start(@com.legend.base.Nullable Pipeline parent) {
        From from = new From(main.db(), main.table(), main.view());
        Made theirs = parent != null && parent.made.get(0).by().equals(from) ? parent.made.get(0) : null;
        TypedSpec rows = theirs != null && main.view() == null ? theirs.rows() : main.rows(b, views);
        made.add(new Made(from, rows, theirs != null));
        return rows;
    }
''')
sub(P,'''        return new Pipeline(b, rows, true, views, views.names(root.db()), root, null, null);
''','''        return new Pipeline(b, rows, true, views, views.names(root.db()), root, null, null, false);
''')
sub(P,'''    /** What is made from here on is this pipeline's own. */
    void apart() {
        like = null;
    }

''','')
sub(P,'''        int at = made.size();
        if (like != null && (at >= like.made.size() || !like.made.get(at).by().equals(by))) {
            like = null;
        }
        Made next = like != null ? like.made.get(at) : new Made(by, rows.get());
        made.add(next);
        expr = next.rows();
    }
''','''        int at = made.size();
        Made theirs = like != null && at < like.made.size() && made.get(at - 1).alike()
                && like.made.get(at).by().equals(by) ? like.made.get(at) : null;
        TypedSpec next = theirs != null ? theirs.rows() : rows.get();
        made.add(new Made(by, next, theirs != null));
        expr = next;
    }
''')
sub(P,'''        return like != null && made.size() == like.made.size();
''','''        return like != null && made.size() == like.made.size() && made.get(made.size() - 1).alike();
''')
sub(P,'''    java.util.function.Function<TypedSpec, RelOpTranslator> reading() {
        Map<String, String> slots = slotOfTable();
''','''    java.util.function.Function<TypedSpec, RelOpTranslator> reading() {
        return reading(b);
    }

    private java.util.function.Function<TypedSpec, RelOpTranslator> reading(BodyBuilder b) {
        Map<String, String> slots = slotOfTable();
''')
sub(P,'''    /** {@link #reading}, of the row {@code row}. */
    RelOpTranslator over(TypedSpec row) {
        return reading().apply(row);
    }
''','''    /** {@link #reading}, of the row {@code row}. */
    RelOpTranslator over(TypedSpec row) {
        return over(b, row);
    }

    /** {@link #over(TypedSpec)}, for the function {@code b} writes: a set's whose rows are these but for its filter. */
    RelOpTranslator over(BodyBuilder b, TypedSpec row) {
        return reading(b).apply(row);
    }
''')

# --- the walk: what it wrote is a value it answers
W='normalizer/SetWalk.java'
sub(W,'''    /** The walk that wrote the set this one extends, whose parts are this one's where the two make the same of the
     *  same; null where there is none. */
    private final @com.legend.base.Nullable SetWalk parent;
    /** What the walk wrote for each line, and the instances that hold it. */
    private BodyBuilder.@com.legend.base.Nullable Field @com.legend.base.Nullable [] given;
    private BodyBuilder.@com.legend.base.Nullable Instances made;
''','''    /** The set this one extends as it was written, whose parts are this one's where the two make the same of the same;
     *  null where there is none. */
    private final @com.legend.base.Nullable Written parent;

    /**
     * A set as its walk wrote it, for the sets that extend it. {@code tree}: the set as the walk read it; {@code p}: what
     * its rows were made by; {@code unfiltered}: they before its own filter; {@code given}: what each line was written as,
     * null of one left out; {@code instances}: what holds that. {@code whole}: whether a set that reads as this one is it
     * but for its class and its filter ({@link #reads}).
     */
    record Written(ResolvedSet tree, Pipeline p, TypedSpec unfiltered,
            List<BodyBuilder.@com.legend.base.Nullable Field> given, BodyBuilder.Instances instances, boolean whole) {

        /** Whether {@code set}, which extends this one, is it but for its class and its filter: the load step held it to
         *  no rule but its filter's then ({@link MappingReferences}). */
        boolean reads(ResolvedSet set) {
            return whole && !linesDecideRows(set.set()) && !filteredThroughJoins(set) && set.readsAs(tree);
        }

        /** The function of {@code set}, which {@link #reads} as this one, written with {@code b}. */
        TypedSpec of(ResolvedSet set, BodyBuilder b, ResolvedMapping md, Set<String> mapped) {
            new SetWalk(set, md, mapped).decideFilter();
            ResolvedSet.Condition own = set.condition();
            TypedSpec rows = own == null ? unfiltered
                    : b.filter(unfiltered, "row", row -> p.over(b, row).translate(own.read().found()));
            return b.set(set.set().className(), rows, "row", instances);
        }
    }
''')
sub(W,'''        SetWalk extended = b.before() instanceof SetWalk walk ? walk : null;
        this.p = new Pipeline(b, md.views(), md.names(), main,
                rcm.groupBy().isEmpty() ? null : GroupBySynthesis.groupedKeyColumnNames(rcm, mainTable),
                extended == null ? null : extended.pipeline());
        // the lines of a grouped or a distinct set decide its rows too: it has only the first of its parent's
        this.parent = extended == null || linesDecideRows(rcm) || linesDecideRows(extended.rcm) ? null : extended;
        if (parent == null) {
            p.apart();
        }
    }
''','''        Written extended = b.before() instanceof Written of ? of : null;
        // the lines of a grouped or a distinct set decide its rows too: it has only the first of its parent's
        this.parent = extended == null || linesDecideRows(rcm) || linesDecideRows(extended.tree().set()) ? null
                : extended;
        this.p = new Pipeline(b, md.views(), md.names(), main,
                rcm.groupBy().isEmpty() ? null : GroupBySynthesis.groupedKeyColumnNames(rcm, mainTable),
                extended == null ? null : extended.p(), parent != null);
    }
''')
sub(W,'''    private static boolean linesDecideRows(ClassMapping.Relational set) {
''','''    /** Whether the filter of {@code set} joins its rows to others, or is none the store has. */
    private static boolean filteredThroughJoins(ResolvedSet set) {
        ResolvedSet.Condition condition = set.condition();
        return set.set().filter() != null && (!(set.set().filter() instanceof FilterMapping.Direct) || condition == null
                || !condition.joins().isEmpty());
    }

    private static boolean linesDecideRows(ClassMapping.Relational set) {
''')
sub(W,'''     * pipeline. The set.
     */
    TypedSpec run() {
        innerSource();
        return java.util.Objects.requireNonNull(passes(routes()));
    }

    /** What the set's rows were written by. */
    Pipeline pipeline() {
        return java.util.Objects.requireNonNull(p, "a walk that only decides writes nothing");
    }
''','''     * pipeline. The set.
     */
    Written run() {
        innerSource();
        return java.util.Objects.requireNonNull(passes(routes()));
    }
''')
sub(W,'''new Pipeline(p.b, p.views, p.names, p.main, null, null),
''','''new Pipeline(p.b, p.views, p.names, p.main, null, null, false),
''')
sub(W,'''    private @com.legend.base.Nullable TypedSpec passes(ResolvedSet.Routed routes) {
''','''    private @com.legend.base.Nullable Written passes(ResolvedSet.Routed routes) {
''')
sub(W,'''        filter();
        return grouped(routes, joinKeys, lineSlots);
    }
''','''        TypedSpec unfiltered = p == null ? null : p.rows();
        filter();
        return grouped(routes, joinKeys, lineSlots, unfiltered);
    }
''')
sub(W,'''    /** The grouping, then each line's value. */
    private @com.legend.base.Nullable TypedSpec grouped(ResolvedSet.Routed routes, Set<String> joinKeys,
            Set<String> lineSlots) {
''','''    /** The grouping, then each line's value. {@code unfiltered}: the rows before the filter, null where the walk only
     *  decides. */
    private @com.legend.base.Nullable Written grouped(ResolvedSet.Routed routes, Set<String> joinKeys,
            Set<String> lineSlots, @com.legend.base.Nullable TypedSpec unfiltered) {
''')
sub(W,'''        if (p == null) {
            lines(null, grouped);
            return null;
        }
''','''        if (p == null || unfiltered == null) {
            lines(null, new BodyBuilder.Field[0], grouped);
            return null;
        }
''')
sub(W,'''        made = p.b.set(rcm.className(), p.rows(), "row",
                row -> lines(new Writing(row, p.over(row), table, p), grouped));
        return made.all();
    }
''','''        BodyBuilder.@com.legend.base.Nullable Field[] given = new BodyBuilder.Field[pms.size()];
        BodyBuilder.Instances made = p.b.set(rcm.className(), p.rows(), "row",
                row -> lines(new Writing(row, p.over(row), table, p), given, grouped));
        return new Written(tree, p, unfiltered, java.util.Arrays.asList(given), made,
                main.view() == null && !linesDecideRows(rcm) && !filteredThroughJoins(tree) && noneMakesAnInstance()
                        && made.asWritten());
    }

    private boolean noneMakesAnInstance() {
        List<PropertyMapping> pms = rcm.propertyMappings();
        for (int i = 0; i < pms.size(); i++) {
            if (makesAnInstance(pms.get(i), tree.lines().get(i))) {
                return false;
            }
        }
        return true;
    }
''')
sub(W,'''    /** Each line's value, decided and, with {@code w}, written as the field the instance holds. A dropped route has no
''','''    /** Each line's value, decided and, with {@code w}, written as the field the instance holds, which {@code given} has
     *  by the line. A dropped route has no
''')
sub(W,'''    private BodyBuilder.Lines lines(@com.legend.base.Nullable Writing w, boolean grouped) {
''','''    private BodyBuilder.Lines lines(@com.legend.base.Nullable Writing w,
            BodyBuilder.@com.legend.base.Nullable Field[] given, boolean grouped) {
''')
sub(W,'''        BodyBuilder.@com.legend.base.Nullable Field @com.legend.base.Nullable [] given =
                w == null ? null : new BodyBuilder.Field[pms.size()];
        for (int i''','''        for (int i''')
sub(W,'''            if (field != null && given != null) {
''','''            if (field != null && w != null) {
''')
sub(W,'''        this.given = given;
        return new BodyBuilder.Lines(''','''        return new BodyBuilder.Lines(''')
sub(W,'''        if (parent == null || parent.made == null || parent.given == null || !p.madeAlike() || declared == null
                || p.gapOf(pm) != null''','''        if (parent == null || !p.madeAlike() || declared == null || p.gapOf(pm) != null''')
sub(W,'''        List<PropertyMapping> lines = parent.rcm.propertyMappings();
''','''        List<PropertyMapping> lines = parent.tree().set().propertyMappings();
''')
sub(W,'''                BodyBuilder.Field line = parent.given[there];
                Declared theirs = parent.tree.declared();
''','''                BodyBuilder.Field line = parent.given().get(there);
                Declared theirs = parent.tree().declared();
''')
sub(W,'''                        : parent.made.held(line);
''','''                        : parent.instances().held(line);
''')
N='normalizer/MappingNormalizer.java'
sub(N,'''     *  one that others extend leaves them the walk that wrote it. */
''','''     *  one that others extend leaves them what its walk wrote. */
''')
sub(N,'''            SetWalk walk = walkOf(b, md, set, mapped);
            TypedSpec body = walk.run();
            if (extended) {
                b.leave(walk);
            }
            return body;
''','''            ResolvedSet resolved = resolvedOf(md, set);
            if (b.before() instanceof SetWalk.Written parent && parent.reads(resolved)) {
                if (extended) {
                    b.leave(parent);
                }
                return parent.of(resolved, b, md, mapped);
            }
            SetWalk.Written written = walkOf(b, md, set, mapped).run();
            if (extended) {
                b.leave(written);
            }
            return written.instances().all();
''')
sub(N,'''        return walkOf(b, md, rcm, mapped).run();
''','''        return walkOf(b, md, rcm, mapped).run().instances().all();
''')
for p,s in edits.items(): open(R+p,'w').write(s)
open(R+'compiler/spec/BodyNote.java','w').write('''// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.spec;

/**
 * What the type-checker notes of a body as it types it: that it made a node one of the rules of a whole body is of. A
 * body is walked for a rule only where it was noted, so most are walked once, as they are typed. A note may be of a node
 * the body did not keep; each rule keeps its own test of a node and its own refusal.
 */
enum BodyNote {
    /** A comparison across types ({@link CrossTypeComparisons}). */
    ACROSS_TYPES,
    /** A quantified comparison over a relation ({@link RelationQuantifierChecks}). */
    QUANTIFIED,
    /** A class read through a property of a class ({@link MilestonedEndChecks}). */
    CLASS_READ
}
''')
os.remove(R+'compiler/spec/BodyNotes.java')
print('ok',len(edits),'files')
