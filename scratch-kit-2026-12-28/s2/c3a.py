import re,sys
R='/tmp/claude-0/s/042001204567/scratchpad/wt/ops/core/src/main/java/com/legend/'
files={}
def rd(f):
    if f not in files: files[f]=open(R+f).read()
    return files[f]
def sub(f,a,b,n=1):
    s=rd(f)
    assert s.count(a)==n,(f,s.count(a),a[:90])
    files[f]=s.replace(a,b)

# 1. the body writer: what it is written after
f='compiler/spec/BodyWriter.java'
sub(f,'''    /** The body, written with {@code b}. Raises what lite cannot write
     *  ({@link com.legend.error.UnsupportedMappingException}), and what the load met where the body reads it. */
    TypedSpec write(BodyBuilder b);
''','''    /** The body, written with {@code b}. Raises what lite cannot write
     *  ({@link com.legend.error.UnsupportedMappingException}), and what the load met where the body reads it. */
    TypedSpec write(BodyBuilder b);

    /** The function whose body is written first, for this one to take what the two make alike of
     *  ({@link BodyBuilder#before}); null for one written by itself. */
    default @Nullable String after() {
        return null;
    }
''')
sub(f,'''import com.legend.compiler.spec.typed.TypedSpec;
''','''import com.legend.base.Nullable;
import com.legend.compiler.spec.typed.TypedSpec;
''')

# 2. the builder
f='compiler/spec/BodyBuilder.java'
sub(f,'''    private final Env env;

    BodyBuilder(Typer t, Env env) {
        this.t = t;
        this.env = env;
    }
''','''    private final Env env;
    private final @Nullable Left before;
    private @Nullable Left leaves;

    /** What the writing of one body leaves for the bodies written after it ({@link BodyWriter#after}): its writer's own,
     *  which nothing here reads. */
    public interface Left {
    }

    /** {@code before}: what the body this one is written after left. */
    BodyBuilder(Typer t, Env env, @Nullable Left before) {
        this.t = t;
        this.env = env;
        this.before = before;
    }

    /** What the body this one is written after left; null where it is written after none, or nothing was left. */
    public @Nullable Left before() {
        return before;
    }

    /** Leaves {@code left} for the bodies written after this one. */
    public void leave(Left left) {
        leaves = left;
    }

    @Nullable Left leaves() {
        return leaves;
    }
''')
sub(f,'''     * @param shown the expression a person wrote, which a refusal of the value shows; null where lite wrote it
     */
    public record Field(String name, boolean local, @Nullable TypedSpec given, @Nullable TypedSpec asItIs,
            @Nullable RuntimeException refusal, @Nullable ValueSpecification shown) {
''','''     * @param shown the expression a person wrote, which a refusal of the value shows; null where lite wrote it
     * @param held whether an instance holds the value already, for the same property
     */
    public record Field(String name, boolean local, @Nullable TypedSpec given, @Nullable TypedSpec asItIs,
            @Nullable RuntimeException refusal, @Nullable ValueSpecification shown, boolean held) {

        private Field(String name, boolean local, @Nullable TypedSpec given, @Nullable TypedSpec asItIs,
                @Nullable RuntimeException refusal, @Nullable ValueSpecification shown) {
            this(name, local, given, asItIs, refusal, shown, false);
        }
''')
sub(f,'''    /** The body of a set's function: an instance of {@code classFqn} for each of {@code rows}. */
    public TypedSpec set(String classFqn, TypedSpec rows, String row, Function<TypedSpec, Lines> lines) {''',
'''    /** The instances of a set: {@code all}, the body of its function. */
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

        public TypedSpec all() {
            return all;
        }

        /** What {@code line} gives its property, as each instance holds it, for an instance of a class that has the same
         *  property; null where the property is refused, or given twice. */
        public @Nullable Field held(Field line) {
            TypedSpec value = each == null || line.given() == null || twice.contains(line.name()) ? null
                    : each.properties().get(line.name());
            return value != line.given() || value == null ? null
                    : new Field(line.name(), line.local(), value, value, null, null, true);
        }
    }

    /** The instances of a set, one of {@code classFqn} for each of {@code rows}. */
    public Instances set(String classFqn, TypedSpec rows, String row, Function<TypedSpec, Lines> lines) {''')
sub(f,'''        Lines written = lines.apply(each);
        return MapChecker.ofRows(rows, function(each, instance(classFqn, written.fields(), written.again())));
''','''        Lines written = lines.apply(each);
        TypedSpec instance = instance(classFqn, written.fields(), written.again());
        return new Instances(MapChecker.ofRows(rows, function(each, instance)),
                instance instanceof TypedNewInstance made ? made : null, written.again());
''')

# 3. the construction
f='compiler/spec/NewChecker.java'
sub(f,'''        for (BodyBuilder.Field line : lines) {
            bind(t, classFqn, line.name(), line.local(), line.shown(), line::value, properties, env);
        }
''','''        for (BodyBuilder.Field line : lines) {
            if (line.held()) {
                properties.put(line.name(), line.value());
            } else {
                bind(t, classFqn, line.name(), line.local(), line.shown(), line::value, properties, env);
            }
        }
''')
sub(f,'''    /** An instance a mapping builds: each of {@code lines} bound as a construction written in Pure binds it, one more
     *  for a property given twice. */''','''    /** An instance a mapping builds: each of {@code lines} bound as a construction written in Pure binds it, one more
     *  for a property given twice; a value an instance holds already for the same property is held to it no more. */''')

# 4. the compiler
f='compiler/spec/SpecCompiler.java'
sub(f,'''    /** The functions {@link #unwritten(TypedFunction)} compiled, each once. */
    private final java.util.Set<TypedFunction> askedOfWriting =
            java.util.Collections.newSetFromMap(new IdentityHashMap<>());
''','''    /** What the writing of a function left for those written after it ({@link BodyWriter#after}). */
    private final Map<TypedFunction, BodyBuilder.Left> left = new IdentityHashMap<>();
    /** The functions compiled for what their writing left, or what stopped it ({@link #ask}). */
    private final java.util.Set<TypedFunction> asked = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
''')
sub(f,'''        List<TypedRefusal> refused = setFunction(fn) ? new java.util.ArrayList<>() : null;
        try {
            // flat: check() never re-enters compile(); a set that extends another asks for its parent's first
            cf = check(fn, refused);
''','''        List<TypedRefusal> refused = setFunction(fn) ? new java.util.ArrayList<>() : null;
        // flat: check() never re-enters compile(); a function written after another has that one compiled first
        BodyBuilder.Left before = fn.body().orElse(null) instanceof BodyWriter writer ? before(writer) : null;
        try {
            cf = check(fn, refused, before);
''')
sub(f,'''        if (!(fn.body().orElse(null) instanceof BodyWriter) || memo.containsKey(fn)) {
            return null;
        }
        if (askedOfWriting.add(fn)) {
            try {
                compile(fn);
            } catch (com.legend.error.LegendCompileException | com.legend.error.NotImplementedException met) {
                // what stopped the writing is kept; a body written and refused is refused where it is compiled
            }
        }
        return unwritten.get(fn);
    }

    /** The body {@code writer} writes in {@code scope}. What lite does not support of it is said of the function: a
     *  query that needs a set lite cannot write is refused as that set's. */
    private TypedSpec written(TypedFunction fn, BodyWriter writer, Env scope) {
        RuntimeException refusal = unwritten.get(fn);
        if (refusal == null) {
            try {
                return writer.write(new BodyBuilder(typer, scope));
''','''        if (!(fn.body().orElse(null) instanceof BodyWriter) || memo.containsKey(fn)) {
            return null;
        }
        ask(fn);
        return unwritten.get(fn);
    }

    /** What the function {@code writer} writes after left; null where it writes after none, or that one left nothing. */
    private BodyBuilder.@com.legend.base.Nullable Left before(BodyWriter writer) {
        String name = writer.after();
        java.util.Collection<TypedFunction> named = name == null ? List.of() : ctx.findFunction(name);
        if (named.size() != 1) {
            return null;
        }
        TypedFunction first = named.iterator().next();
        ask(first);
        return left.get(first);
    }

    /** Compiles {@code fn}, once, for what its writing leaves or what stops it. A body refused is refused where it is
     *  compiled for itself. */
    private void ask(TypedFunction fn) {
        if (!memo.containsKey(fn) && asked.add(fn)) {
            try {
                compile(fn);
            } catch (com.legend.error.LegendCompileException | com.legend.error.NotImplementedException met) {
                // what stopped the writing is kept (unwritten)
            }
        }
    }

    /** The body {@code writer} writes with {@code b}. What lite does not support of it is said of the function: a
     *  query that needs a set lite cannot write is refused as that set's. */
    private TypedSpec written(TypedFunction fn, BodyWriter writer, BodyBuilder b) {
        RuntimeException refusal = unwritten.get(fn);
        if (refusal == null) {
            try {
                return writer.write(b);
''')
sub(f,'''    private CompiledFunction check(TypedFunction fn, @com.legend.base.Nullable List<TypedRefusal> refused) {
        return typer.inFunctionScope(fn, () -> checkBody(fn, refused));
    }
''','''    private CompiledFunction check(TypedFunction fn, @com.legend.base.Nullable List<TypedRefusal> refused,
            BodyBuilder.@com.legend.base.Nullable Left before) {
        return typer.inFunctionScope(fn, () -> checkBody(fn, refused, before));
    }
''')
sub(f,'''    /** {@code refused}: a set's function's refusals, added as the typer writes each; null for any other
     *  function. */
    private CompiledFunction checkBody(TypedFunction fn, @com.legend.base.Nullable List<TypedRefusal> refused) {''',
'''    /** {@code refused}: a set's function's refusals, added as the typer writes each; null for any other
     *  function. {@code before}: what the function this one is written after left. */
    private CompiledFunction checkBody(TypedFunction fn, @com.legend.base.Nullable List<TypedRefusal> refused,
            BodyBuilder.@com.legend.base.Nullable Left before) {''')
sub(f,'''            return new CompiledFunction(fn, List.of(returning(fn, written(fn, writer, scope))));
''','''            BodyBuilder b = new BodyBuilder(typer, scope, before);
            CompiledFunction compiled = new CompiledFunction(fn, List.of(returning(fn, written(fn, writer, b))));
            if (b.leaves() != null) {
                left.put(fn, b.leaves());
            }
            return compiled;
''')

# 5. the pipeline
f='normalizer/Pipeline.java'
sub(f,'''final class Pipeline {
    TypedSpec expr;
''','''final class Pipeline {
    /** The rows as they are now. */
    private TypedSpec expr;
    /** The rows after each thing made of the table or view they start from, a set's filter and grouping apart. */
    private final List<Made> made = new java.util.ArrayList<>();
    /** The pipeline of the set this one's extends, while all that is made here was made there. */
    private @com.legend.base.Nullable Pipeline like;
    private @com.legend.base.Nullable Made kept;
''')
sub(f,'''    /** The section the pipeline's text is written in: the mapping's, or a view's database's. */
''','''    /** {@code rows}, and what they are made by: all that decides them but the rows they are made of. */
    private record Made(Object by, TypedSpec rows) {
    }

    /** The section the pipeline's text is written in: the mapping's, or a view's database's. */
''')
sub(f,'''    Pipeline(BodyBuilder b, TypedSpec expr, LiftedViews views, SynthesizedNames.Section names,
            StoreRelation main, @com.legend.base.Nullable Map<String, String> groupKeys) {
        this(b, expr, false, views, names, main, groupKeys);
    }

    private Pipeline(BodyBuilder b, TypedSpec expr, boolean ofView, LiftedViews views, SynthesizedNames.Section names,
            StoreRelation main, @com.legend.base.Nullable Map<String, String> groupKeys) {
        this.b = b;
        this.groupKeys = groupKeys;
        this.expr = expr;
        this.main = main;
        this.ofView = ofView;
        this.views = java.util.Objects.requireNonNull(views, "views");
        this.names = java.util.Objects.requireNonNull(names, "names");
    }

    /** A VIEW's relation pipeline. */
    static Pipeline forView(BodyBuilder b, TypedSpec expr, LiftedViews views, StoreRelation root) {
        return new Pipeline(b, expr, true, views, views.names(root.db()), root, null);
    }
''','''    /** A pipeline of the rows of {@code main}. {@code like}: the one of the set its set extends. */
    Pipeline(BodyBuilder b, LiftedViews views, SynthesizedNames.Section names, StoreRelation main,
            @com.legend.base.Nullable Map<String, String> groupKeys, @com.legend.base.Nullable Pipeline like) {
        this(b, null, false, views, names, main, groupKeys, like);
    }

    private Pipeline(BodyBuilder b, @com.legend.base.Nullable TypedSpec rows, boolean ofView, LiftedViews views,
            SynthesizedNames.Section names, StoreRelation main,
            @com.legend.base.Nullable Map<String, String> groupKeys, @com.legend.base.Nullable Pipeline like) {
        this.b = b;
        this.groupKeys = groupKeys;
        this.main = main;
        this.ofView = ofView;
        this.views = java.util.Objects.requireNonNull(views, "views");
        this.names = java.util.Objects.requireNonNull(names, "names");
        this.like = like;
        this.expr = rows != null ? rows : next(new From(main.db(), main.table(), main.view()),
                () -> main.rows(b, views));
    }

    /** A VIEW's relation pipeline. */
    static Pipeline forView(BodyBuilder b, TypedSpec rows, LiftedViews views, StoreRelation root) {
        return new Pipeline(b, rows, true, views, views.names(root.db()), root, null, null);
    }

    /** The table or view a set's rows start from. */
    private record From(String db, String table,
            com.legend.model.DatabaseDefinition.@com.legend.base.Nullable ViewDefinition view) {
    }

    /** The rows as they are now. */
    TypedSpec rows() {
        return expr;
    }

    /** Makes the rows {@code rows} of these. */
    void rows(TypedSpec rows) {
        like = null;
        expr = rows;
    }

    /**
     * Makes the next rows of these. {@code by} is all that decides them but these, so they are those of the set this
     * one extends while the two sets make the same of the same.
     */
    void make(Object by, java.util.function.Supplier<TypedSpec> rows) {
        expr = next(by, rows);
    }

    private TypedSpec next(Object by, java.util.function.Supplier<TypedSpec> rows) {
        int at = made.size();
        if (like != null && (at >= like.made.size() || !like.made.get(at).by().equals(by))) {
            like = null;
        }
        Made next = like != null ? like.made.get(at) : new Made(by, rows.get());
        made.add(next);
        return next.rows();
    }

    /** Keeps {@code rows} of these, those {@code filter} does: the ones the set this one extends keeps, where the two
     *  sets keep the same of the same. */
    void keep(com.legend.model.FilterMapping filter, java.util.function.Supplier<TypedSpec> rows) {
        Pipeline of = madeAlike();
        Made theirs = of == null ? null : of.kept;
        kept = theirs != null && theirs.by().equals(filter) ? theirs : new Made(filter, rows.get());
        expr = kept.rows();
    }

    /** The pipeline of the set this one extends, where the rows are made as its are but for the filters; else null. */
    @com.legend.base.Nullable Pipeline madeAlike() {
        return like != null && made.size() == like.made.size() ? like : null;
    }
''')
sub(f,'''    /** Takes back what was written since the pipeline was {@code before} and had {@code slots} slots. */
    void withdraw(TypedSpec before, int slots) {
        expr = before;
''','''    /** Takes back what was written since the rows were {@code before} and had {@code slots} slots. */
    void withdraw(TypedSpec before, int slots) {
        rows(before);
''')

# 6. the walk
f='normalizer/SetWalk.java'
sub(f,'final class SetWalk {\n','final class SetWalk implements BodyBuilder.Left {\n')
sub(f,"""    /** The pipeline the walk writes the set's function into; none while it only decides. */
    private final @com.legend.base.Nullable Pipeline p;
""","""    /** The pipeline the walk writes the set's function into; none while it only decides. */
    private final @com.legend.base.Nullable Pipeline p;
    /** The walk that wrote the set this one extends, whose parts are this one's where the two make the same of the
     *  same; null where there is none. */
    private final @com.legend.base.Nullable SetWalk parent;
    /** What the walk wrote for each line, and the instances that hold it. */
    private BodyBuilder.@com.legend.base.Nullable Field[] given = {};
    private BodyBuilder.@com.legend.base.Nullable Instances made;
""")
sub(f,"""        this.mainDb = main == null ? null : main.db();
        this.p = null;
    }
""","""        this.mainDb = main == null ? null : main.db();
        this.p = null;
        this.parent = null;
    }
""")
sub(f,"""     *  record resolved it, its main table written, and read through its frame where that is a view.
     *  {@code sourceOverride}: a source the pipeline starts from that is no table, a view's frame. */
    SetWalk(BodyBuilder b, ResolvedSet resolved, ResolvedMapping md, Set<String> mapped,
            @com.legend.base.Nullable TypedSpec sourceOverride) {
""","""     *  record resolved it, its main table written, and read through its frame where that is a view. */
    SetWalk(BodyBuilder b, ResolvedSet resolved, ResolvedMapping md, Set<String> mapped) {
""")
sub(f,"""        // the database is an element and the table a string, the shapes #>{db.TABLE}# produces
        this.p = new Pipeline(b, sourceOverride != null ? sourceOverride : b.table(mainDb, mainTable),
                md.views(), md.names(), main,
                rcm.groupBy().isEmpty() ? null : GroupBySynthesis.groupedKeyColumnNames(rcm, mainTable));
""","""        boolean grouped = !rcm.groupBy().isEmpty();
        // a grouped or a distinct set's rows are its lines' too: it is written whole
        this.parent = !grouped && !rcm.distinct() && b.before() instanceof SetWalk walk ? walk : null;
        this.p = new Pipeline(b, md.views(), md.names(), main,
                grouped ? GroupBySynthesis.groupedKeyColumnNames(rcm, mainTable) : null,
                parent == null ? null : parent.pipeline());
""")
sub(f,"""                p.expr = JoinChainEmission.rowsKept(new Pipeline(p.b, p.main.rows(p.b, p.views), p.views,
                        p.names, p.main, null), inner, through, tree.kept(), md);
""","""                p.make(inner, () -> JoinChainEmission.rowsKept(new Pipeline(p.b, p.views, p.names, p.main, null, null),
                        inner, through, tree.kept(), md));
""")
sub(f,"""                p.expr = MappingNormalizer.applyDirectFilter(p.expr, p, condition.read().found());
""","""                p.keep(d, () -> MappingNormalizer.applyDirectFilter(p.rows(), p, condition.read().found()));
""")
sub(f,"""                p.expr = p.b.filter(p.expr, "row", row -> JoinChainEmission.filterThroughJoins(p, jm, through,
                        tree.kept(), row));
""","""                p.keep(jm, () -> p.b.filter(p.rows(), "row", row -> JoinChainEmission.filterThroughJoins(p, jm,
                        through, tree.kept(), row)));
""")
sub(f,"""                p.expr = GroupBySynthesis.applyGroupBy(p, rcm, md, this::unwritten);
""","""                p.rows(GroupBySynthesis.applyGroupBy(p, rcm, md, this::unwritten));
""")
sub(f,"""                    TypedSpec groups = p.expr;
""","""                    TypedSpec groups = p.rows();
""")
sub(f,"""        return p.b.set(rcm.className(), p.expr, "row",
                row -> lines(new Writing(row, p.over(row), table, p), grouped));
    }
""","""        made = p.b.set(rcm.className(), p.rows(), "row",
                row -> lines(new Writing(row, p.over(row), table, p), grouped));
        return made.all();
    }
""")
sub(f,"""        Declared declared = tree.declared();
        for (int i = 0; i < pms.size(); i++) {
            PropertyMapping pm = pms.get(i);
            boolean leftOut = w != null""","""        Declared declared = tree.declared();
        BodyBuilder.@com.legend.base.Nullable Field[] given = new BodyBuilder.Field[w == null ? 0 : pms.size()];
        for (int i = 0; i < pms.size(); i++) {
            PropertyMapping pm = pms.get(i);
            boolean leftOut = w != null""")
sub(f,"""            BodyBuilder.Field field = grouped && into == null ? null
                    : bound(pm, tree.lines().get(i), tree.stored(i), rcm.className(), declared, i, into, grouped);
            if (field != null) {
                again = MappingNormalizer.putField(fields, again, pms, pm, field, declared, i);
            }
        }
        return new BodyBuilder.Lines(fields.values(), again.values());
    }
""","""            BodyBuilder.Field field = into == null ? null : inherited(pm, i, into.pipeline());
            if (field == null && !(grouped && into == null)) {
                field = bound(pm, tree.lines().get(i), tree.stored(i), rcm.className(), declared, i, into, grouped);
            }
            if (field != null) {
                given[i] = field;
                again = MappingNormalizer.putField(fields, again, pms, pm, field, declared, i);
            }
        }
        this.given = given;
        return new BodyBuilder.Lines(fields.values(), again.values());
    }

    /** What the set this one extends gives the property of line {@code at}, {@code pm}: the same line read from rows made
     *  alike, for a property the two classes have in common. Null where it is written here: one that differs, and one
     *  that makes an instance, each set's own. */
    private BodyBuilder.@com.legend.base.Nullable Field inherited(PropertyMapping pm, int at, Pipeline p) {
        if (parent == null || p.madeAlike() == null || p.gapOf(pm) != null
                || makesAnInstance(pm, tree.lines().get(at))) {
            return null;
        }
        // its lines stand in their order, before the set's own
        List<PropertyMapping> lines = parent.rcm.propertyMappings();
        for (int there = at; there < lines.size(); there++) {
            if (lines.get(there) == pm) {
                BodyBuilder.Field line = parent.given[there];
                return line == null || parent.made == null || tree.declared() == null || parent.tree.declared() == null
                        || !tree.declared().inherits(at, parent.tree.declared(), there) ? null : parent.made.held(line);
            }
        }
        return null;
    }

    private static boolean makesAnInstance(PropertyMapping pm, ResolvedSet.Line line) {
        return line.document() != null || switch (pm) {
            case PropertyMapping.Embedded ignored -> true;
            case PropertyMapping.OtherwiseEmbedded ignored -> true;
            case PropertyMapping.InlineEmbedded ignored -> true;
            case PropertyMapping.LocalProperty local -> makesAnInstance(local.body(), line.subs().get(0));
            case PropertyMapping.Column ignored -> false;
            case PropertyMapping.EnumeratedColumn ignored -> false;
            case PropertyMapping.Expression ignored -> false;
            case PropertyMapping.EnumeratedExpression ignored -> false;
            case PropertyMapping.JoinTerminalColumn ignored -> false;
            case PropertyMapping.Join ignored -> false;
        };
    }
""")
f='normalizer/Declared.java'
sub(f,"""    /** Whether line {@code at}'s property is the one {@code parent}'s class has of the name. */
    boolean inherits(Declared parent, int at) {
        return types[at] == parent.types[at] && stored[at] == parent.stored[at];
    }
""","""    /** Whether line {@code at}'s property is the one {@code parent}'s class has of the name. */
    boolean inherits(Declared parent, int at) {
        return inherits(at, parent, at);
    }

    /** Whether line {@code at}'s property is that of line {@code there} of {@code parent}, one line of the two sets. */
    boolean inherits(int at, Declared parent, int there) {
        return types[at] == parent.types[there] && stored[at] == parent.stored[there];
    }
""")

# 7. the hops
f='normalizer/JoinChainEmission.java'
sub(f,"""            if (emitNavigate) {
                String target = Objects.requireNonNull(targetClassFqn);
                p.expr = several != null
                        ? p.b.navigate(p.expr, slot, target,
                                routes(p, several, propName, prevTable, prevAlias, Objects.requireNonNull(md)))
                        : p.b.navigate(p.expr, slot, target, rows(p, hopDb, place),
                                (row, found) -> joined.on(p.b, row, found),
                                pin == null || com.legend.model.SetId.isDefault(pin.setId(), target) ? null : pin.setId());
                p.classSlots.add(slot);
            } else {
                p.expr = p.b.join(p.expr, slot, place.view() == null ? null : targetTable, rows(p, hopDb, place),
                        (row, found) -> joined.on(p.b, row, found));
                p.slotOfStep.put(step, slot);
""","""            Routes.Several ways = several;
            if (emitNavigate) {
                String target = Objects.requireNonNull(targetClassFqn);
                String set = pin == null || com.legend.model.SetId.isDefault(pin.setId(), target) ? null : pin.setId();
                p.make(new Hop(slot, target, ways != null ? ways : set, joined.on(), joined.fromTable(),
                        joined.fromAlias(), targetTable, hopDb, place.view()), () -> ways != null
                        ? p.b.navigate(p.rows(), slot, target, routes(p, ways, propName, joined.fromTable(),
                                joined.fromAlias(), Objects.requireNonNull(md)))
                        : p.b.navigate(p.rows(), slot, target, rows(p, hopDb, place),
                                (row, found) -> joined.on(p.b, row, found), set));
                p.classSlots.add(slot);
            } else {
                p.make(new Hop(slot, null, null, joined.on(), joined.fromTable(), joined.fromAlias(), targetTable, hopDb,
                        place.view()), () -> p.b.join(p.rows(), slot, place.view() == null ? null : targetTable,
                                rows(p, hopDb, place), (row, found) -> joined.on(p.b, row, found)));
                p.slotOfStep.put(step, slot);
""")
sub(f,"""    /** The rows a hop of {@code db} lands on. */
""","""    /** All that decides what a hop makes of the rows before it: its slot; the class a link goes to and, where it names
     *  one, the set or the routes; its condition, the table it leaves and the slot that is in, and where it lands. */
    private record Hop(String slot, @com.legend.base.Nullable String target, @com.legend.base.Nullable Object to,
            RelationalOperation on, @com.legend.base.Nullable String fromTable,
            @com.legend.base.Nullable String fromSlot, String table, @com.legend.base.Nullable String db,
            DatabaseDefinition.@com.legend.base.Nullable ViewDefinition view) {
    }

    /** The rows a hop of {@code db} lands on. */
""")
sub(f,"""        TypedSpec rows = p.b.filter(p.expr, "irow", row -> filterThroughJoins(p, filter, through, kept, row));
""","""        TypedSpec rows = p.b.filter(p.rows(), "irow", row -> filterThroughJoins(p, filter, through, kept, row));
""")
f='normalizer/GroupBySynthesis.java'
sub(f,"p.b.groupBy(p.expr,","p.b.groupBy(p.rows(),")
f='normalizer/ViewRelation.java'
sub(f,"            TypedSpec src = vp.expr;","            TypedSpec src = vp.rows();")
sub(f,"src = b.filter(vp.expr,","src = b.filter(vp.rows(),")

# 8. the sets' writers
f='normalizer/MappingNormalizer.java'
sub(f,"p.expr = b.distinct(b.select(p.expr, List.copyOf(mappedCols)));","p.rows(b.distinct(b.select(p.rows(), List.copyOf(mappedCols))));")
sub(f,"p.expr = b.distinct(p.expr, cols);","p.rows(b.distinct(p.rows(), cols));")
sub(f,"""                    p.expr = b.extend(p.expr, "row", row -> {""","""                    p.rows(b.extend(p.rows(), "row", row -> {""")
sub(f,"""                            cols.add(name);
                        }
                        return columns;
                    });
                }
""","""                            cols.add(name);
                        }
                        return columns;
                    }));
                }
""")
sub(f,"""        Map<String, Long> mappingsPerClass = setsPerClass(md);
        List<MappingDefinition.ClassBinding> classBindings =
""","""        Map<String, Long> mappingsPerClass = setsPerClass(md);
        Map<String, String> extended = extended(md, mappingsPerClass);
        List<MappingDefinition.ClassBinding> classBindings =
""")
sub(f,"""            lifted.add(synthesizeClassMapping(md, cm, ofItsOwn, ledger.mapped()));
""","""            lifted.add(synthesizeClassMapping(md, cm, ofItsOwn, ledger.mapped(), extended));
""")
sub(f,"""                    lifted.add(synthesizeClassMapping(md, view.set(), true, ledger.mapped()));
""","""                    lifted.add(synthesizeClassMapping(md, view.set(), true, ledger.mapped(), Map.of()));
""")
sub(f,"""            out.add(synthesizeClassMapping(md, cm, setDiscriminated(mappingsPerClass, cm), ledger.mapped()));
""","""            out.add(synthesizeClassMapping(md, cm, setDiscriminated(mappingsPerClass, cm), ledger.mapped(), Map.of()));
""")
sub(f,"""    /** The function {@code cm} is realized as; its body is what writes it. */
    static FunctionDefinition synthesizeClassMapping(ResolvedMapping md,
                                                            ClassMapping cm,
                                                            boolean setDiscriminated,
                                                            Set<String> mapped) {
        com.legend.compiler.spec.BodyWriter body = switch (cm) {
            case ClassMapping.Pure pcm -> b -> synthM2M(b, md, pcm);
            case ClassMapping.Relational rcm -> b -> synthRelational(b, md, rcm, mapped);
""","""    /** The function of each relational set of {@code md} that another set of it extends, by the set's id. */
    private static Map<String, String> extended(ResolvedMapping md, Map<String, Long> setsPerClass) {
        Map<String, String> functions = new HashMap<>();
        for (ClassMapping cm : md.classMappings()) {
            if (md.set(cm.extendsSetId()) instanceof ClassMapping.Relational parent && md.frame(parent) != null) {
                functions.computeIfAbsent(cm.extendsSetId(), id -> classFunctionFqn(md.qualifiedName(), parent,
                        setDiscriminated(setsPerClass, parent)));
            }
        }
        return functions;
    }

    /** What writes the function of a relational set. One that extends another is written after it ({@code after}), and
     *  one that others extend leaves them the walk that wrote it. */
    private record SetWriter(ResolvedMapping md, ClassMapping.Relational set, Set<String> mapped,
            @com.legend.base.Nullable String after, boolean extended) implements com.legend.compiler.spec.BodyWriter {
        @Override public TypedSpec write(BodyBuilder b) {
            SetWalk walk = walkOf(b, md, set, mapped);
            TypedSpec body = walk.run();
            if (extended) {
                b.leave(walk);
            }
            return body;
        }
    }

    /** The function {@code cm} is realized as; its body is what writes it. {@code extended}: the functions of the sets
     *  that others extend ({@link #extended(ResolvedMapping, Map)}). */
    static FunctionDefinition synthesizeClassMapping(ResolvedMapping md, ClassMapping cm, boolean setDiscriminated,
            Set<String> mapped, Map<String, String> extended) {
        com.legend.compiler.spec.BodyWriter body = switch (cm) {
            case ClassMapping.Pure pcm -> b -> synthM2M(b, md, pcm);
            case ClassMapping.Relational rcm -> new SetWriter(md, rcm, mapped,
                    rcm.extendsSetId() == null ? null : extended.get(rcm.extendsSetId()),
                    extended.containsKey(ResolvedMapping.idOf(rcm)));
""")
sub(f,"""    /** The body of the function of {@code rcm}, a table's or a view's set. */
    static TypedSpec synthRelational(BodyBuilder b, ResolvedMapping md, ClassMapping.Relational rcm,
            Set<String> mapped) {
""","""    /** The body of the function of {@code rcm}, a table's or a view's set. */
    static TypedSpec synthRelational(BodyBuilder b, ResolvedMapping md, ClassMapping.Relational rcm,
            Set<String> mapped) {
        return walkOf(b, md, rcm, mapped).run();
    }

    private static SetWalk walkOf(BodyBuilder b, ResolvedMapping md, ClassMapping.Relational rcm,
            Set<String> mapped) {
""")
sub(f,"""        DatabaseDefinition.ViewDefinition view = main.view();
        if (view == null) {
            return new SetWalk(b, written, md, mapped, null).run();
        }
        // a view reached as a relation is an IDENTITY-CARRYING FRAME: a row-defining subselect as the pipeline's
        // source (its ~filter / ~groupBy / ~distinct inside), as the engine's ViewSelectSQLQuery extends TABLE: a
        // view never flattens. Every reference the set makes to the view's root table resolves to the declared
        // column that carries it, loud when none does
        TypedSpec source = md.views().rows(b, view);
        return new SetWalk(b, written.through(new ViewRelation.Frame(view, main.named().table(), md)), md, mapped,
                source).run();
    }
""","""        DatabaseDefinition.ViewDefinition view = main.view();
        // a view reached as a relation is an IDENTITY-CARRYING FRAME: a row-defining subselect as the pipeline's
        // source (its ~filter / ~groupBy / ~distinct inside), as the engine's ViewSelectSQLQuery extends TABLE: a
        // view never flattens. Every reference the set makes to the view's root table resolves to the declared
        // column that carries it, loud when none does
        return new SetWalk(b, view == null ? written
                : written.through(new ViewRelation.Frame(view, main.named().table(), md)), md, mapped);
    }
""")
for f,s in files.items(): open(R+f,'w').write(s)
print('ok')
