package com.legend.lowering;

import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedExtend;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedFrom;
import com.legend.compiler.spec.typed.TypedFuncCol;
import com.legend.compiler.spec.typed.TypedGroupBy;
import com.legend.compiler.spec.typed.TypedJoin;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedLimit;
import com.legend.compiler.spec.typed.TypedProject;
import com.legend.compiler.spec.typed.TypedRename;
import com.legend.compiler.spec.typed.TypedSelect;
import com.legend.compiler.spec.typed.TypedSort;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedTableReference;
import com.legend.compiler.spec.typed.TypedViewRelation;
import com.legend.lowering.Resolvers.ColumnResolver;
import com.legend.sql.Conditions;
import com.legend.sql.NameQuoting;
import com.legend.sql.OutputCol;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;
import com.legend.sql.SqlRewriter;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlSource;
import com.legend.sql.TypeFact;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;

/**
 * A TRIAL, not for merge: a query written as SQL through a plan of table steps. Every column has a number, given where
 * it is born; a step says only what it adds; one pass down says which columns are read and where last; one pass up
 * lays the steps out as SQL, opening a sub-query only where the next step does not fit.
 */
final class PlanRoad {

    static final boolean ON = !"0".equals(System.getProperty("legend.planroad"));
    static final boolean NO_LEAN = System.getProperty("legend.planroad.nolean") != null;
    static final @com.legend.base.Nullable String LEAN_PART = System.getProperty("legend.planroad.leanpart");
    private static final boolean WRAP = System.getProperty("legend.planroad.wrap") != null;

    /** Raised while a plan is built: the statement is written by the old road. */
    static final class Unplanned extends RuntimeException {
        Unplanned(String why) {
            super(why, null, false, false);
        }
    }

    // ------------------------------------------------------------------ the census

    private static final Map<String, int[]> CENSUS = new java.util.HashMap<>();

    /** What took which road, for a probe to print. */
    static synchronized String census() {
        StringBuilder b = new StringBuilder("PLANROAD-CENSUS");
        new TreeMap<>(CENSUS).forEach((k, v) -> b.append(" | ").append(k).append('=').append(v[0]));
        return b.toString();
    }

    static synchronized void count(String what) {
        CENSUS.computeIfAbsent(what, k -> new int[1])[0]++;
    }

    // ------------------------------------------------------------------ small things

    private static final String PLACE = "\u0001";
    private static final String GROUPED = "\u0001g";
    private static final int ROOT = Integer.MAX_VALUE;
    /** What a source's column has where a computed one has its value. */
    private static final SqlExpr NO_VALUE = new SqlExpr.NullLit();
    /** A value read more than once is written at each read while the copies stay under this many nodes. */
    private static final int INLINE = 16;
    /** Off, the plan is written as it was asked: the measure of what the rewrite buys. */
    private static final boolean CUT = !"0".equals(System.getProperty("legend.planroad.cut"));
    private static final boolean FLAT = !"0".equals(System.getProperty("legend.planroad.flat"));

    private static final class Ints {
        int[] a = new int[4];
        int n;

        void add(int v) {
            if (n == a.length) {
                a = java.util.Arrays.copyOf(a, n * 2);
            }
            a[n++] = v;
        }
    }

    // ------------------------------------------------------------------ rows: names to numbers

    private abstract static class Row {
        /** The number of the column this row knows as {@code name}; -1 where it has none. */
        abstract int find(String name);
    }

    /** A source's columns, numbered as each is first read. */
    private final class SourceRow extends Row {
        private final Read read;
        private final HashMap<String, Integer> given = new HashMap<>();
        private @com.legend.base.Nullable HashMap<String, OutputCol> index;

        SourceRow(Read read) {
            this.read = read;
        }

        @Override
        int find(String name) {
            Integer id = given.get(name);
            if (id != null) {
                return id;
            }
            OutputCol oc = column(name);
            if (oc == null) {
                return -1;
            }
            int n = PlanRoad.this.column(oc, NO_VALUE);
            now[n] = SqlExpr.Column.of(read.source.alias(), oc);
            given.put(name, n);
            read.ids.add(n);
            return n;
        }

        private @com.legend.base.Nullable OutputCol column(String name) {
            List<OutputCol> outs = read.source.outputs();
            if (outs.size() <= 12) {
                for (OutputCol c : outs) {
                    if (c.name().equals(name)) {
                        return c;
                    }
                }
                return null;
            }
            if (index == null) {
                index = new HashMap<>();
                for (OutputCol c : outs) {
                    index.putIfAbsent(c.name(), c);
                }
            }
            return index.get(name);
        }
    }

    /** The columns a project, a select, a rename or a group gives. */
    private static final class Listed extends Row {
        final LinkedHashMap<String, Integer> cols = new LinkedHashMap<>();

        @Override
        int find(String name) {
            Integer id = cols.get(name);
            return id == null ? -1 : id;
        }
    }

    /** A row with the columns an extend adds over it. */
    private static final class Extended extends Row {
        final Row under;
        final HashMap<String, Integer> added = new HashMap<>();

        Extended(Row under) {
            this.under = under;
        }

        @Override
        int find(String name) {
            Integer id = added.get(name);
            return id != null ? id : under.find(name);
        }
    }

    /** A join's row: the left's columns, then the right's under the join's prefix. Neither side is copied. */
    private final class Joined extends Row {
        final Row left;
        final @com.legend.base.Nullable String prefix;
        final Row right;
        final SqlSource.Join.Kind kind;

        Joined(Row left, @com.legend.base.Nullable String prefix, Row right, SqlSource.Join.Kind kind) {
            this.left = left;
            this.prefix = prefix;
            this.right = right;
            this.kind = kind;
        }

        @Override
        int find(String name) {
            int id = left.find(name);
            if (id >= 0) {
                if (kind.padsLeft()) {
                    padded[id] = true;
                }
                return id;
            }
            if (prefix == null) {
                id = right.find(name);
            } else if (name.startsWith(prefix)) {
                id = right.find(name.substring(prefix.length()));
            }
            if (id >= 0 && kind.padsRight()) {
                padded[id] = true;
            }
            return id;
        }
    }

    // ------------------------------------------------------------------ the plan: a list of steps

    private abstract static class Step {
        int at;

        Step(int at) {
            this.at = at;
        }
    }

    private static final class Read extends Step {
        final SqlSource source;
        final Ints ids = new Ints();
        /** The columns no two of its rows share; empty where none is declared. */
        List<String> key = List.of();

        Read(int at, SqlSource source) {
            super(at);
            this.source = source;
        }
    }

    private static final class Filter extends Step {
        final SqlExpr cond;
        final Ints reads;

        Filter(int at, SqlExpr cond, Ints reads) {
            super(at);
            this.cond = cond;
            this.reads = reads;
        }
    }

    private static final class Compute extends Step {
        final Ints made = new Ints();

        Compute(int at) {
            super(at);
        }
    }

    private static final class Group extends Step {
        final List<SqlExpr> keys;
        final Ints keyReads;
        final Ints made = new Ints();

        Group(int at, List<SqlExpr> keys, Ints keyReads) {
            super(at);
            this.keys = keys;
            this.keyReads = keyReads;
        }
    }

    private static final class Join extends Step {
        final List<Step> right;
        final SqlSource.Join.Kind kind;
        final SqlExpr on;
        final Ints reads;
        final @com.legend.base.Nullable String frame;

        Join(int at, List<Step> right, SqlSource.Join.Kind kind, SqlExpr on, Ints reads,
                @com.legend.base.Nullable String frame) {
            super(at);
            this.right = right;
            this.kind = kind;
            this.on = on;
            this.reads = reads;
            this.frame = frame;
        }
    }

    /** One column a sort orders by. */
    private record Key(int id, boolean ascending, SqlSelect.SortKey.@com.legend.base.Nullable NullOrder nulls,
            @com.legend.base.Nullable String name) {
    }

    private static final class Sort extends Step {
        final List<Key> keys;

        Sort(int at, List<Key> keys) {
            super(at);
            this.keys = keys;
        }
    }

    private static final class Limit extends Step {
        final long count;

        Limit(int at, long count) {
            super(at);
            this.count = count;
        }
    }

    // ------------------------------------------------------------------ the columns, by number

    private final Lowerer lowerer;
    private OutputCol[] fact = new OutputCol[32];
    private SqlExpr[] made = new SqlExpr[32];
    private Ints[] reads = new Ints[32];
    private SqlExpr[] now = new SqlExpr[32];
    private int[] uses = new int[32];
    private int[] lastUse = new int[32];
    private int[] weight = new int[32];
    private boolean[] drawing = new boolean[32];
    private boolean[] needed = new boolean[32];
    private boolean[] padded = new boolean[32];
    private boolean[] computed = new boolean[32];
    private int columns;
    private int steps;
    private boolean opaque;
    private boolean ordered;
    private boolean notPlain;

    private PlanRoad(Lowerer lowerer) {
        this.lowerer = lowerer;
    }

    private int column(OutputCol oc, SqlExpr value) {
        if (columns == fact.length) {
            int n = columns * 2;
            fact = java.util.Arrays.copyOf(fact, n);
            made = java.util.Arrays.copyOf(made, n);
            reads = java.util.Arrays.copyOf(reads, n);
            now = java.util.Arrays.copyOf(now, n);
            uses = java.util.Arrays.copyOf(uses, n);
            lastUse = java.util.Arrays.copyOf(lastUse, n);
            weight = java.util.Arrays.copyOf(weight, n);
            drawing = java.util.Arrays.copyOf(drawing, n);
            needed = java.util.Arrays.copyOf(needed, n);
            padded = java.util.Arrays.copyOf(padded, n);
            computed = java.util.Arrays.copyOf(computed, n);
        }
        fact[columns] = oc;
        made[columns] = value;
        lastUse[columns] = -1;
        return columns++;
    }

    /** The column as a value reads it before the layout: its number in a column's clothes. */
    private SqlExpr place(int id) {
        OutputCol oc = fact[id];
        if (made[id] != NO_VALUE && made[id].type() instanceof TypeFact.Typed t) {
            // a computed column is read as its value is typed, as a read through the old road's projection is
            return new SqlExpr.Column(PLACE, Integer.toString(id),
                    padded[id] && !t.nullable() ? new TypeFact.Typed(t.type(), true) : t, oc.origin());
        }
        return SqlExpr.Column.of(PLACE, Integer.toString(id), oc.type(), oc.nullable() || padded[id], oc.origin());
    }

    private ColumnResolver reader(Row row, @com.legend.base.Nullable String own, Ints into) {
        return (var, name) -> {
            if (var != null && !var.equals(own)) {
                throw new Unplanned("a value reading a row that is not its own");
            }
            if (name == null) {
                throw new Unplanned("a value reading its whole row");
            }
            int id = row.find(name);
            if (id < 0) {
                throw new Unplanned("a column its row does not have");
            }
            into.add(id);
            return place(id);
        };
    }

    private <T> T value(Supplier<T> lowered) {
        boolean was = lowerer.planGuard;
        lowerer.planGuard = true;
        try {
            return lowered.get();
        } finally {
            lowerer.planGuard = was;
        }
    }

    // ------------------------------------------------------------------ entry

    static TypedSpec rootOf(TypedSpec root) {
        TypedSpec r = root;
        while (r instanceof TypedFrom f) {
            r = f.source();
        }
        return r;
    }

    /** {@code root} as one select, or null where the old road writes it. */
    static @com.legend.base.Nullable SqlSelect plan(Lowerer lowerer, TypedSpec root) {
        if (under(root) == null && !(root instanceof TypedTableReference)) {
            count("old: root " + root.getClass().getSimpleName());
            return null;
        }
        PlanRoad road = new PlanRoad(lowerer);
        Lowerer.PlanMark mark = lowerer.planMark();
        try {
            SqlSelect out = road.planned(root);
            count(road.opaque ? "new over an old part" : "new, whole");
            return out;
        } catch (Unplanned u) {
            lowerer.planReset(mark);
            count("old: " + u.getMessage());
            return null;
        }
    }

    /** Time spent planning one statement, in nanoseconds: 0 from the stage's tree, 1 from the mapping's facts. */
    public static final long[] NANOS = new long[2];

    /** SPIKE C: the plan built from a class query's facts, or null where they do not make one. */
    static @com.legend.base.Nullable SqlSelect planClass(Lowerer lowerer, com.legend.compiler.spec.typed.DirectPlan.ClassPlan cp,
            TypedSpec root) {
        PlanRoad road = new PlanRoad(lowerer);
        Lowerer.PlanMark mark = lowerer.planMark();
        try {
            SqlSelect out = road.plannedClass(cp, root);
            count("new, from the mapping's facts");
            return out;
        } catch (Unplanned u) {
            lowerer.planReset(mark);
            count("facts refused: " + u.getMessage());
            return null;
        }
    }

    /** A row read through a LEFT join: a value that reads it may meet no row. */
    private final class Padded extends Row {
        private final Row under;

        Padded(Row under) {
            this.under = under;
        }

        @Override
        int find(String name) {
            int id = under.find(name);
            if (id >= 0) {
                padded[id] = true;
            }
            return id;
        }
    }

    private SqlSelect plannedClass(com.legend.compiler.spec.typed.DirectPlan.ClassPlan cp, TypedSpec root) {
        List<Step> chain = new ArrayList<>();
        List<Row> met = new ArrayList<>();
        List<Row> read = new ArrayList<>();
        Row base = build(cp.base(), chain);
        met.add(base);
        read.add(base);
        TypedLambda filter = cp.filter();
        if (filter != null) {
            // the query's condition reads the class's properties: each is the mapping's value for it over the row
            Row object = new Row() {
                private final HashMap<String, Integer> known = new HashMap<>();

                @Override
                int find(String property) {
                    Integer id = known.get(property);
                    if (id != null) {
                        return id;
                    }
                    TypedSpec value = cp.values().get(property);
                    if (value == null) {
                        return -1;
                    }
                    Ints r = new Ints();
                    SqlExpr e = lowerer.scalar(CastPolicy.cellRootUnwrapWire(value), reader(base, cp.rowVar(), r));
                    if (!(e instanceof SqlExpr.Column c) || !PLACE.equals(c.table())) {
                        throw new Unplanned("a property the mapping computes, read by a condition");
                    }
                    int n = Integer.parseInt(c.name());
                    known.put(property, n);
                    return n;
                }
            };
            Ints r = new Ints();
            SqlExpr cond = value(() -> lowerer.predicate(LambdaBinding.last(filter), true,
                    reader(object, filter.parameters().get(0), r)));
            chain.add(new Filter(steps++, cond, r));
        }
        for (com.legend.compiler.spec.typed.DirectPlan.Hop h : cp.hops()) {
            List<Step> right = new ArrayList<>();
            Row target = build(h.pipeline(), right);
            Row source = read.get(h.from());
            TypedLambda cond = h.condition();
            if (cond.parameters().size() != 2) {
                throw new Unplanned("a mapping's condition that is not over two rows");
            }
            String sourceVar = cond.parameters().get(h.reverse() ? 1 : 0);
            String targetVar = cond.parameters().get(h.reverse() ? 0 : 1);
            Ints r = new Ints();
            ColumnResolver sides = (var, prop) -> {
                if (prop == null || var == null || (!var.equals(sourceVar) && !var.equals(targetVar))) {
                    throw new Unplanned("a mapping's condition reading more than its two rows' columns");
                }
                int id = (var.equals(sourceVar) ? source : target).find(prop);
                if (id < 0) {
                    throw new Unplanned("a mapping's condition reading a column its row does not have");
                }
                r.add(id);
                return place(id);
            };
            SqlExpr on = value(() -> lowerer.joinCondition(LambdaBinding.last(cond), sides, true));
            chain.add(new Join(steps++, right, SqlSource.Join.Kind.LEFT, on, r, null));
            met.add(target);
            read.add(new Padded(target));
        }
        List<Type.Column> schema = Type.requireRelationSchema(root.info().type()).columns();
        Compute step = new Compute(steps++);
        Listed out = new Listed();
        for (com.legend.compiler.spec.typed.DirectPlan.Col c : cp.cols()) {
            Type.Column tc = null;
            for (Type.Column k : schema) {
                if (k.name().equals(c.name())) {
                    tc = k;
                    break;
                }
            }
            if (tc == null) {
                throw new Unplanned("a column the answer's type does not name");
            }
            Ints r = new Ints();
            TypedSpec body = CastPolicy.cellRootUnwrapWire(c.value());
            SqlExpr e = value(() -> lowerer.scalar(body, reader(read.get(c.row()), c.rowVar(), r)));
            int id = column(lowerer.outputOf(tc), e);
            reads[id] = r;
            step.made.add(id);
            out.cols.put(c.name(), id);
        }
        chain.add(step);
        Row row = out;
        if (cp.sort() != null) {
            row = apply(cp.sort(), row, chain);
        }
        if (cp.limit() != null) {
            row = apply(cp.limit(), row, chain);
        }
        return written(root, chain, row);
    }

    private SqlSelect planned(TypedSpec root) {
        List<Step> chain = new ArrayList<>();
        Row row = build(root, chain);
        return written(root, chain, row);
    }

    private SqlSelect written(TypedSpec root, List<Step> chain, Row row) {
        if (ordered) {
            throw new Unplanned("an ordered part alone");
        }
        if (notPlain && !WRAP) {
            throw new Unplanned("a step over an old part that is not a plain source");
        }
        List<OutputCol> contract = lowerer.outputsOf(root.info());
        int[] rootIds = new int[contract.size()];
        for (int i = 0; i < rootIds.length; i++) {
            rootIds[i] = row.find(contract.get(i).name());
            if (rootIds[i] < 0) {
                throw new Unplanned("an answer's column its row does not have");
            }
        }
        for (int id : rootIds) {
            needed[id] = true;
            uses[id]++;
            lastUse[id] = ROOT;
        }
        if (FLAT && flatten(chain)) {
            steps = renumber(chain, 0);
        }
        if (CUT) {
            cutFirst(chain);
        }
        tidy(chain);
        return finish(layout(chain), contract, rootIds);
    }

    // ------------------------------------------------------------------ stage 3: the plan

    /** What {@code s} is a step over, or null where {@code s} is where a chain starts. */
    private static @com.legend.base.Nullable TypedSpec under(TypedSpec s) {
        return switch (s) {
            case TypedFilter f when f.stamp() == TypedFilter.Stamp.NONE -> f.source();
            case TypedExtend e -> e.source();
            // the old road writes a project of an instance literal, and one of a graph, by rules of their own
            case TypedProject p when !VariantShapes.isInstanceLiteral(p.source())
                    && !(LambdaBinding.last(p.columns().get(0).fn())
                            instanceof com.legend.compiler.spec.typed.TypedSerializeGraph) -> p.source();
            case TypedSelect sel when Fold.restrictOverWholeRowDistinct(sel) == null -> sel.source();
            case TypedRename r -> r.source();
            case TypedGroupBy g -> g.source();
            case TypedJoin j -> j.left();
            case TypedSort srt -> srt.source();
            case TypedLimit l when Type.relationValued(l.source().info()) -> l.source();
            case TypedFrom f -> f.source();
            case TypedViewRelation v -> v.body();
            default -> null;
        };
    }

    private Row build(TypedSpec top, List<Step> into) {
        ArrayList<TypedSpec> chain = new ArrayList<>();
        TypedSpec s = top;
        while (true) {
            chain.add(s);
            TypedSpec u = lowerer.sharedHere(s) ? null : under(s);
            if (u == null) {
                break;
            }
            s = u;
        }
        Row row = leaf(chain.get(chain.size() - 1), into);
        for (int i = chain.size() - 2; i >= 0; i--) {
            row = apply(chain.get(i), row, into);
        }
        return row;
    }

    private Row leaf(TypedSpec s, List<Step> into) {
        SqlSelect sel;
        boolean opaqueHere = false;
        if (s instanceof TypedTableReference t && !lowerer.sharedHere(s)) {
            sel = lowerer.tableRead(t);
        } else {
            opaque = true;
            opaqueHere = true;
            count("old part: " + s.getClass().getSimpleName());
            boolean was = lowerer.planGuard;
            lowerer.planGuard = false;
            try {
                sel = lowerer.relation(s);
            } finally {
                lowerer.planGuard = was;
            }
        }
        if (!sel.orderBy().isEmpty() && into.isEmpty() && steps > 0) {
            throw new Unplanned("an ordered part on a join's right");
        }
        ordered = ordered || !sel.orderBy().isEmpty();
        // a filter after a window column lands under the window on the old road, as legend-engine's does: a meaning
        // the old road's folding carries, which the trial leaves to it
        if (!bare(sel) && (sel.qualify() != null || windowed(sel))) {
            ordered = true;
        }
        // a union's rows keep their order for what reads them in order (a joined text's ORDER BY): another meaning the
        // old road's shapes carry, left to it
        if (sel.from() instanceof SqlSource.Subselect sub && sub.inner() instanceof com.legend.sql.SqlUnion) {
            ordered = true;
        }
        if (opaqueHere && (!bare(sel) || sel.from() instanceof SqlSource.Join)) {
            // the old road folds the next step into such a part; wrapped, it is a sub-query more
            notPlain = true;
        }
        SqlSource source = bare(sel) && !(sel.from() instanceof SqlSource.Join)
                ? sel.from() : new SqlSource.Subselect(sel, lowerer.nextAlias(), null);
        Read read = new Read(steps++, source);
        if (s instanceof TypedTableReference t && source instanceof SqlSource.Table) {
            read.key = t.key();
        }
        into.add(read);
        return new SourceRow(read);
    }

    private static boolean windowed(SqlSelect sel) {
        boolean[] found = new boolean[1];
        SqlRewriter seeks = new SqlRewriter() {
            @Override
            protected SqlExpr expr(SqlExpr e) {
                found[0] = found[0] || e instanceof SqlExpr.WindowCall;
                return e;
            }

            @Override
            protected SqlSelect enter(SqlSelect s) {
                return s;
            }
        };
        for (SqlSelect.Projection p : sel.projections()) {
            if (p.expr() instanceof SqlExpr.WindowCall) {
                return true;
            }
        }
        seeks.rewrite(sel);
        return found[0];
    }

    private static boolean bare(SqlSelect side) {
        return side.projections().isEmpty() && !side.distinct()
                && side.where() == null && side.groupBy().isEmpty() && side.having() == null
                && side.qualify() == null && side.orderBy().isEmpty()
                && side.limit() == null && side.offset() == null;
    }

    private Row apply(TypedSpec node, Row row, List<Step> into) {
        if (ordered && !(node instanceof TypedFrom) && !(node instanceof TypedViewRelation)) {
            // an ordered sub-query orders nothing outside it: the old road carries the order, and the trial does not
            throw new Unplanned("a step over an ordered part");
        }
        return switch (node) {
            case TypedFilter f -> {
                Ints r = new Ints();
                String own = f.predicate().parameters().get(0);
                SqlExpr cond = value(() -> lowerer.predicate(LambdaBinding.last(f.predicate()), true,
                        reader(row, own, r)));
                into.add(new Filter(steps++, cond, r));
                yield row;
            }
            case TypedExtend e -> compute(e.columns(), e.info(), row, true, into);
            case TypedProject p -> compute(p.columns(), p.info(), row, false, into);
            case TypedSelect sel -> {
                Listed out = new Listed();
                for (String name : sel.columns()) {
                    int id = row.find(name);
                    if (id < 0) {
                        throw new Unplanned("a selected column its row does not have");
                    }
                    out.cols.put(name, id);
                }
                yield out;
            }
            case TypedRename r -> {
                Listed out = new Listed();
                for (Type.Column c : Type.requireRelationSchema(r.info().type()).columns()) {
                    String from = c.name();
                    for (TypedRename.ColRename cr : r.renames()) {
                        if (cr.to().equals(c.name())) {
                            from = cr.from();
                            break;
                        }
                    }
                    int id = row.find(from);
                    if (id < 0) {
                        throw new Unplanned("a renamed column its row does not have");
                    }
                    out.cols.put(c.name(), id);
                }
                yield out;
            }
            case TypedGroupBy g -> group(g, row, into);
            case TypedJoin j -> join(j, row, into);
            case TypedSort srt -> {
                List<Key> keys = new ArrayList<>(srt.keys().size());
                for (TypedSort.TypedSortKey k : srt.keys()) {
                    int id = row.find(k.column());
                    if (id < 0) {
                        throw new Unplanned("a sort by a column its row does not have");
                    }
                    keys.add(new Key(id, k.ascending(), Sorts.nullsOf(k, true), k.column()));
                }
                into.add(new Sort(steps++, keys));
                yield row;
            }
            case TypedLimit l -> {
                into.add(new Limit(steps++, ConstBounds.intOf(l.count())));
                yield row;
            }
            case TypedFrom f -> row;
            case TypedViewRelation v -> row;
            default -> throw new IllegalStateException("not a step: " + node.getClass().getSimpleName());
        };
    }

    private Row compute(List<TypedFuncCol> cols, ExprType info, Row row, boolean keep, List<Step> into) {
        List<Type.Column> schema = Type.requireRelationSchema(info.type()).columns();
        int first = schema.size() - cols.size();
        Compute step = new Compute(steps++);
        Map<String, Integer> out;
        Row result;
        if (keep) {
            Extended x = row instanceof Extended mine ? mine : new Extended(row);
            out = x.added;
            result = x;
        } else {
            Listed l = new Listed();
            out = l.cols;
            result = l;
        }
        // an extend's values read the row under it, never each other
        Map<String, Integer> fresh = new LinkedHashMap<>();
        for (int i = 0; i < cols.size(); i++) {
            TypedFuncCol c = cols.get(i);
            if (Fold.isManyScalarCol(c)) {
                throw new Unplanned("a column of many values");
            }
            Type.Column tc = first >= 0 && schema.get(first + i).name().equals(c.name()) ? schema.get(first + i) : null;
            if (tc == null) {
                for (Type.Column k : schema) {
                    if (k.name().equals(c.name())) {
                        tc = k;
                        break;
                    }
                }
            }
            if (tc == null || tc.type() instanceof Type.RelationType) {
                throw new Unplanned("a computed column its step's type does not name");
            }
            TypedSpec body = CastPolicy.cellRootUnwrapWire(LambdaBinding.last(c.fn()));
            Ints r = new Ints();
            String own = c.fn().parameters().isEmpty() ? null : c.fn().parameters().get(0);
            SqlExpr e = value(() -> lowerer.scalar(body, reader(row, own, r)));
            int id = column(lowerer.outputOf(tc), e);
            reads[id] = r;
            step.made.add(id);
            fresh.put(c.name(), id);
        }
        out.putAll(fresh);
        into.add(step);
        return result;
    }

    private Row group(TypedGroupBy g, Row row, List<Step> into) {
        // the group's own rule writes it over a stand-in for its source's row, and the stand-in's columns are numbered
        List<OutputCol> outs = new ArrayList<>();
        for (Type.Column c : Type.requireRelationSchema(g.source().info().type()).columns()) {
            if (c.type() instanceof Type.RelationType sub) {
                for (Type.Column sc : sub.columns()) {
                    standIn(row, c.name() + "_" + sc.name(), outs);
                }
            } else {
                standIn(row, c.name(), outs);
            }
        }
        SqlSource.Table table = new SqlSource.Table(GROUPED, GROUPED, outs, false, Map.of(),
                new NameQuoting(false, false, null));
        SqlSelect r = value(() -> lowerer.buildGroupBy(SqlSelect.starOf(table), g));
        if (r.from() != table || r.where() != null || r.having() != null || r.qualify() != null
                || !r.orderBy().isEmpty() || r.limit() != null || r.offset() != null || r.distinct()) {
            throw new Unplanned("a group its rule reshapes");
        }
        Numbered numbered = new Numbered(row);
        List<SqlExpr> keys = new ArrayList<>(r.groupBy().size());
        for (SqlExpr k : r.groupBy()) {
            keys.add(numbered.run(k));
        }
        Group step = new Group(steps++, keys, numbered.into);
        Listed out = new Listed();
        for (SqlSelect.Projection p : r.projections()) {
            String name = p.outputName();
            if (name == null || p.out() == null) {
                throw new Unplanned("a group's column with no name");
            }
            numbered.into = new Ints();
            SqlExpr e = numbered.run(p.expr());
            int id = column(p.out(), e);
            reads[id] = numbered.into;
            step.made.add(id);
            out.cols.put(name, id);
        }
        into.add(step);
        return out;
    }

    private void standIn(Row row, String name, List<OutputCol> outs) {
        int id = row.find(name);
        if (id >= 0) {
            OutputCol f = fact[id];
            outs.add(new OutputCol(name, f.type(), f.nullable() || padded[id], f.origin()));
        }
    }

    /** A value written over the group's stand-in, its columns as their numbers. */
    private final class Numbered extends SqlRewriter {
        private final Row row;
        Ints into = new Ints();

        Numbered(Row row) {
            this.row = row;
        }

        SqlExpr run(SqlExpr e) {
            return rewriteExpr(e);
        }

        @Override
        protected SqlExpr expr(SqlExpr e) {
            if (e instanceof SqlExpr.Column c && GROUPED.equals(c.table())) {
                int id = row.find(c.name());
                if (id < 0) {
                    throw new Unplanned("a group reading a column its row does not have");
                }
                into.add(id);
                return place(id);
            }
            return e;
        }
    }

    private Row join(TypedJoin j, Row left, List<Step> into) {
        List<Step> rightSteps = new ArrayList<>();
        Row right = build(j.right(), rightSteps);
        SqlSource.Join.Kind kind = switch (j.kind().value()) {
            case "INNER" -> SqlSource.Join.Kind.INNER;
            case "LEFT" -> SqlSource.Join.Kind.LEFT;
            case "RIGHT" -> SqlSource.Join.Kind.RIGHT;
            case "FULL" -> SqlSource.Join.Kind.FULL;
            default -> throw new Unplanned("a join of another kind");
        };
        if (j.prefix().isEmpty()) {
            Set<String> names = new HashSet<>();
            for (Type.Column c : Type.requireRelationSchema(j.left().info().type()).columns()) {
                names.add(c.name());
            }
            for (Type.Column c : Type.requireRelationSchema(j.right().info().type()).columns()) {
                if (names.contains(c.name())) {
                    throw new Unplanned("a join whose sides share a name");
                }
            }
        }
        TypedLambda cond = j.condition();
        String leftVar = cond.parameters().get(0);
        String rightVar = cond.parameters().size() > 1 ? cond.parameters().get(1) : null;
        Ints r = new Ints();
        TypedSpec on = LambdaBinding.last(cond);
        ColumnResolver sides = (var, prop) -> {
            if (var != null && !var.equals(leftVar) && !var.equals(rightVar)) {
                throw new Unplanned("a join's condition reading a row that is neither side's");
            }
            if (prop == null) {
                throw new Unplanned("a join's condition reading a whole row");
            }
            int id = (leftVar.equals(var) ? left : right).find(prop);
            if (id < 0) {
                throw new Unplanned("a join's condition reading a column its side does not have");
            }
            r.add(id);
            return place(id);
        };
        SqlExpr e = value(() -> lowerer.joinCondition(on, sides, !j.userCondition()));
        into.add(new Join(steps++, rightSteps, kind, e, r, j.frameName()));
        return new Joined(left, j.prefix().orElse(null), right, kind);
    }

    // ------------------------------------------------------------------ stage 4: the rewrites

    /**
     * Cut rows first: a limit, with the sort under it, moves below every join above which nothing else changes the
     * rows, where the join can neither add a row nor drop one (a LEFT join whose right side has one row a key at
     * most). The database cannot make the move: it does not know the right side's key.
     */
    private void cutFirst(List<Step> chain) {
        int top = 1;
        while (top < chain.size() && !(chain.get(top) instanceof Limit)) {
            top++;
        }
        if (top == chain.size()) {
            return;
        }
        Limit limit = (Limit) chain.get(top);
        int i = top - 1;
        Sort sort = i >= 0 && chain.get(i) instanceof Sort srt ? srt : null;
        if (sort != null) {
            i--;
        }
        int lowest = -1;
        for (; i >= 1; i--) {
            Step s = chain.get(i);
            if (s instanceof Compute) {
                continue;
            }
            if (s instanceof Join j && j.kind == SqlSource.Join.Kind.LEFT && oneRowAKey(j)) {
                lowest = i;
                continue;
            }
            break;
        }
        if (lowest < 0) {
            return;
        }
        Set<Integer> under = new HashSet<>();
        idsOf(chain, lowest, under);
        List<Key> keys = new ArrayList<>();
        if (sort != null) {
            for (Key k : sort.keys) {
                int id = k.id;
                while (!under.contains(id) && made[id] instanceof SqlExpr.Column c && PLACE.equals(c.table())) {
                    id = Integer.parseInt(c.name());
                }
                if (!under.contains(id)) {
                    return;
                }
                keys.add(new Key(id, k.ascending(), k.nulls(), k.name()));
            }
        }
        // the sort stays where it was, for the order of the answer: a join keeps no order
        chain.remove(top);
        if (sort != null) {
            chain.add(lowest, new Sort(0, keys));
            chain.add(lowest + 1, new Limit(0, limit.count));
        } else {
            chain.add(lowest, new Limit(0, limit.count));
        }
        steps = renumber(chain, 0);
        count("rewrite: cut rows first");
    }

    /**
     * A path's joins in a row: a LEFT join whose right side is itself a read with LEFT joins over it is written as
     * those joins one after another. The rows are the same where each inner join's condition cannot hold of a row
     * the outer join padded, which an equality on one of the padded columns ensures.
     */
    private boolean flatten(List<Step> chain) {
        boolean any = false;
        for (int i = 1; i < chain.size(); i++) {
            if (!(chain.get(i) instanceof Join j) || j.kind != SqlSource.Join.Kind.LEFT || j.frame != null
                    || j.right.size() < 2 || !(j.right.get(0) instanceof Read b)) {
                continue;
            }
            Set<Integer> padded = new HashSet<>();
            for (int k = 0; k < b.ids.n; k++) {
                padded.add(b.ids.a[k]);
            }
            Set<Integer> inner = new HashSet<>();
            boolean ok = true;
            for (int k = 1; ok && k < j.right.size(); k++) {
                ok = j.right.get(k) instanceof Join in && in.kind == SqlSource.Join.Kind.LEFT
                        && in.frame == null && failsOnNull(in.on, padded);
                if (ok) {
                    Set<Integer> more = new HashSet<>();
                    idsOf(((Join) j.right.get(k)).right, ((Join) j.right.get(k)).right.size(), more);
                    padded.addAll(more);
                    inner.addAll(more);
                }
            }
            for (int k = 0; ok && k < j.reads.n; k++) {
                ok = !inner.contains(j.reads.a[k]);
            }
            if (!ok) {
                continue;
            }
            List<Step> rest = new ArrayList<>(j.right.subList(1, j.right.size()));
            List<Step> first = new ArrayList<>();
            first.add(b);
            chain.set(i, new Join(0, first, SqlSource.Join.Kind.LEFT, j.on, j.reads, null));
            chain.addAll(i + 1, rest);
            count("rewrite: joins in a row");
            any = true;
        }
        return any;
    }

    /** Whether {@code on} cannot hold where every column of {@code ids} is null: one of its ANDed parts is an
     *  equality on one of them. */
    private static boolean failsOnNull(SqlExpr on, Set<Integer> ids) {
        for (SqlExpr c : Conditions.conjuncts(on)) {
            if (c instanceof SqlExpr.Call eq && eq.fn() == SqlFn.EQUAL && eq.args().size() == 2
                    && (ids.contains(placeOf(eq.args().get(0))) || ids.contains(placeOf(eq.args().get(1))))) {
                return true;
            }
        }
        return false;
    }

    private int renumber(List<Step> chain, int from) {
        int n = from;
        for (Step s : chain) {
            if (s instanceof Join j) {
                n = renumber(j.right, n);
            }
            s.at = n++;
        }
        return n;
    }

    private void idsOf(List<Step> chain, int end, Set<Integer> into) {
        for (int i = 0; i < end; i++) {
            switch (chain.get(i)) {
                case Read r -> {
                    for (int k = 0; k < r.ids.n; k++) {
                        into.add(r.ids.a[k]);
                    }
                }
                case Compute c -> {
                    for (int k = 0; k < c.made.n; k++) {
                        into.add(c.made.a[k]);
                    }
                }
                case Group g -> {
                    for (int k = 0; k < g.made.n; k++) {
                        into.add(g.made.a[k]);
                    }
                }
                case Join j -> idsOf(j.right, j.right.size(), into);
                default -> { }
            }
        }
    }

    /** Whether the join's right side has at most one row for a row of its left: its key is met by equalities. */
    private boolean oneRowAKey(Join j) {
        if (!(j.right.get(0) instanceof Read read) || read.key.isEmpty()) {
            return false;
        }
        // a filter drops rows and a join that is itself one row a key adds none: the key still holds over them
        for (int i = 1; i < j.right.size(); i++) {
            Step s = j.right.get(i);
            boolean keeps = s instanceof Filter || (s instanceof Join in
                    && (in.kind == SqlSource.Join.Kind.LEFT || in.kind == SqlSource.Join.Kind.INNER) && oneRowAKey(in));
            if (!keeps) {
                return false;
            }
        }
        Set<Integer> rightIds = new HashSet<>();
        idsOf(j.right, j.right.size(), rightIds);
        Set<String> met = new HashSet<>();
        for (SqlExpr c : Conditions.conjuncts(j.on)) {
            if (c instanceof SqlExpr.Call eq && (eq.fn() == SqlFn.EQUAL || eq.fn() == SqlFn.NULL_SAFE_EQUAL)
                    && eq.args().size() == 2) {
                int a = placeOf(eq.args().get(0));
                int b = placeOf(eq.args().get(1));
                if (a >= 0 && b >= 0 && rightIds.contains(a) != rightIds.contains(b)) {
                    met.add(fact[rightIds.contains(a) ? a : b].name());
                }
            }
        }
        return met.containsAll(read.key);
    }

    private static int placeOf(SqlExpr e) {
        return e instanceof SqlExpr.Column c && PLACE.equals(c.table()) ? Integer.parseInt(c.name()) : -1;
    }

    // ------------------------------------------------------------------ stage 4: what is read, going down

    private void touch(Ints r, int at) {
        for (int i = 0; i < r.n; i++) {
            int id = r.a[i];
            needed[id] = true;
            uses[id]++;
            if (lastUse[id] < at) {
                lastUse[id] = at;
            }
        }
    }

    private void tidy(List<Step> chain) {
        for (int i = chain.size() - 1; i >= 0; i--) {
            Step s = chain.get(i);
            switch (s) {
                case Filter f -> touch(f.reads, f.at);
                case Compute c -> {
                    for (int k = 0; k < c.made.n; k++) {
                        int id = c.made.a[k];
                        if (needed[id]) {
                            touch(reads[id], c.at);
                        }
                    }
                }
                case Group g -> {
                    touch(g.keyReads, g.at);
                    for (int k = 0; k < g.made.n; k++) {
                        int id = g.made.a[k];
                        if (needed[id]) {
                            touch(reads[id], g.at);
                        }
                    }
                }
                case Join j -> {
                    touch(j.reads, j.at);
                    tidy(j.right);
                }
                case Sort srt -> {
                    // an order is carried up through every sub-query over it, so its columns are read to the top
                    for (Key k : srt.keys) {
                        needed[k.id] = true;
                        uses[k.id]++;
                        lastUse[k.id] = ROOT;
                    }
                }
                default -> { }
            }
        }
    }

    // ------------------------------------------------------------------ stage 5: SQL, written once, going up

    private static final class Block {
        SqlSource from;
        /** The conditions, a list: one AND is written of them when the block is closed. */
        final List<SqlExpr> where = new ArrayList<>();
        @com.legend.base.Nullable List<SqlExpr> groupBy;
        final List<SqlExpr> having = new ArrayList<>();
        @com.legend.base.Nullable List<Key> order;
        @com.legend.base.Nullable Long limit;
        Ints ids = new Ints();

        Block(SqlSource from) {
            this.from = from;
        }
    }

    private final class Placed extends SqlRewriter {
        int weight;
        boolean draws;

        SqlExpr run(SqlExpr e) {
            weight = 0;
            draws = false;
            return rewriteExpr(e);
        }

        @Override
        protected SqlExpr expr(SqlExpr e) {
            if (e instanceof SqlExpr.Column c && PLACE.equals(c.table())) {
                int id = Integer.parseInt(c.name());
                SqlExpr at = now[id];
                if (at == null) {
                    throw new IllegalStateException("column " + id + " read before it is placed");
                }
                weight += Math.max(1, PlanRoad.this.weight[id]);
                draws = draws || (drawing[id] && !(at instanceof SqlExpr.Column));
                return at;
            }
            weight++;
            draws = draws || Fold.nondeterministic(e);
            return e;
        }
    }

    private final Placed placed = new Placed();

    private Block layout(List<Step> chain) {
        Read first = (Read) chain.get(0);
        Block b = new Block(first.source);
        b.ids = first.ids;
        for (int at = 1; at < chain.size(); at++) {
            Step s = chain.get(at);
            switch (s) {
                case Filter f -> {
                    if (b.limit != null) {
                        b = isolate(b, f.at, null);
                    }
                    SqlExpr e = placed.run(f.cond);
                    (b.groupBy != null ? b.having : b.where).add(e);
                }
                case Sort srt -> {
                    if (b.limit != null) {
                        b = isolate(b, srt.at, null);
                    }
                    List<Key> keys = new ArrayList<>(srt.keys);
                    for (Key k : srt.keys) {
                        if (!Fold.referencesColumn(now[k.id])) {
                            throw new Unplanned("a sort by a value that reads no column");
                        }
                    }
                    // Pure's sort is stable: the order under it follows its own keys
                    if (b.order != null) {
                        keys.addAll(b.order);
                    }
                    b.order = keys;
                }
                case Limit l -> {
                    if (b.limit != null) {
                        b = isolate(b, l.at, null);
                    }
                    b.limit = l.count;
                }
                case Compute c -> {
                    boolean name = false;
                    for (int k = 0; k < c.made.n; k++) {
                        int id = c.made.a[k];
                        if (!needed[id]) {
                            continue;
                        }
                        SqlExpr e = placed.run(made[id]);
                        now[id] = e;
                        weight[id] = placed.weight;
                        drawing[id] = placed.draws;
                        b.ids.add(id);
                        if (!(e instanceof SqlExpr.Column)) {
                            computed[id] = true;
                            // a value read more than once is written at each read only while the copies are small, and
                            // one that draws afresh wherever it is written (a random number) never
                            if (uses[id] > 1 && (placed.draws || (long) (uses[id] - 1) * placed.weight > INLINE)) {
                                name = true;
                            }
                        }
                    }
                    if (name) {
                        b = isolate(b, c.at + 1, null);
                    }
                }
                case Group g -> {
                    if (b.order != null || b.limit != null) {
                        throw new Unplanned("a group over a sorted or cut part");
                    }
                    if (b.groupBy != null) {
                        b = isolate(b, g.at, null);
                    }
                    List<SqlExpr> keys = new ArrayList<>(g.keys.size());
                    for (SqlExpr k : g.keys) {
                        keys.add(placed.run(k));
                    }
                    Ints ids = new Ints();
                    for (int k = 0; k < g.made.n; k++) {
                        int id = g.made.a[k];
                        if (!needed[id]) {
                            continue;
                        }
                        now[id] = placed.run(made[id]);
                        weight[id] = placed.weight;
                        computed[id] = true;
                        ids.add(id);
                    }
                    b.groupBy = keys;
                    b.ids = ids;
                }
                case Join j -> b = joined(b, j);
                default -> throw new IllegalStateException("not a step");
            }
        }
        return b;
    }

    private boolean live(int id, int from) {
        return needed[id] && lastUse[id] >= from;
    }

    private boolean computedLive(Block b, int from) {
        for (int i = 0; i < b.ids.n; i++) {
            int id = b.ids.a[i];
            if (computed[id] && live(id, from)) {
                return true;
            }
        }
        return false;
    }

    private SqlSelect clauses(Block b, boolean closing) {
        SqlSelect sel = SqlSelect.starOf(b.from);
        // a sub-query's order matters only to its own limit: the select over it carries the order
        if (b.order != null && (!closing || b.limit != null)) {
            List<SqlSelect.SortKey> keys = new ArrayList<>(b.order.size());
            Set<SqlExpr> seen = new HashSet<>();
            for (Key k : b.order) {
                SqlExpr e = now[k.id];
                if (seen.add(e)) {
                    keys.add(new SqlSelect.SortKey(e, k.ascending(), k.nulls(), k.name()));
                }
            }
            sel = sel.withOrderBy(keys);
        }
        if (b.limit != null) {
            sel = sel.withLimit(b.limit);
        }
        if (!b.where.isEmpty()) {
            sel = sel.withWhere(Conditions.allOf(b.where.toArray(new SqlExpr[0])));
        }
        if (b.groupBy != null) {
            sel = sel.withGroupBy(b.groupBy);
            if (!b.having.isEmpty()) {
                sel = sel.withHaving(Conditions.allOf(b.having.toArray(new SqlExpr[0])));
            }
        }
        return sel;
    }

    /** {@code b} closed as a sub-query that gives the columns read at step {@code from} or above. */
    private Block isolate(Block b, int from, @com.legend.base.Nullable String frame) {
        String alias = lowerer.nextAlias();
        SqlSelect sel = clauses(b, true);
        Ints ids = new Ints();
        boolean star = b.groupBy == null && !(b.from instanceof SqlSource.Join) && !computedLive(b, from);
        if (star) {
            for (int i = 0; i < b.ids.n; i++) {
                int id = b.ids.a[i];
                if (live(id, from)) {
                    SqlExpr.Column c = (SqlExpr.Column) now[id];
                    now[id] = new SqlExpr.Column(alias, c.name(), c.type(), c.origin());
                    ids.add(id);
                }
            }
        } else {
            List<SqlSelect.Projection> ps = new ArrayList<>();
            Set<String> names = new HashSet<>();
            // over one source its own columns pass as a star, and only what the block computed is listed
            boolean passes = b.groupBy == null && !(b.from instanceof SqlSource.Join);
            if (passes) {
                for (OutputCol c : b.from.outputs()) {
                    names.add(c.name());
                }
                ps.add(new SqlSelect.Projection(new SqlExpr.Star(b.from.alias()), null, null));
            }
            for (int i = 0; i < b.ids.n; i++) {
                int id = b.ids.a[i];
                if (!live(id, from)) {
                    continue;
                }
                SqlExpr e = now[id];
                if (passes && e instanceof SqlExpr.Column c) {
                    now[id] = new SqlExpr.Column(alias, c.name(), c.type(), c.origin());
                    ids.add(id);
                    continue;
                }
                String name = e instanceof SqlExpr.Column c ? c.name() : fact[id].name();
                if (!names.add(name)) {
                    name = name + "_" + id;
                    names.add(name);
                }
                boolean own = e instanceof SqlExpr.Column c && c.name().equals(name);
                OutputCol.Origin origin = own && ((SqlExpr.Column) e).origin() != null
                        ? ((SqlExpr.Column) e).origin() : OutputCol.Origin.DERIVED;
                boolean nullable = !(e.type() instanceof TypeFact.Typed t) || t.nullable();
                OutputCol out = new OutputCol(name, fact[id].type(), nullable, origin);
                ps.add(new SqlSelect.Projection(e, own ? null : name, out));
                now[id] = SqlExpr.Column.of(alias, name, out.type(), out.nullable(), origin);
                computed[id] = false;
                weight[id] = 1;
                ids.add(id);
            }
            if (ps.isEmpty()) {
                throw new Unplanned("a part nothing is read from");
            }
            sel = sel.withProjections(ps);
        }
        Block up = new Block(new SqlSource.Subselect(sel, alias, frame));
        up.ids = ids;
        up.order = b.order;
        return up;
    }

    private Block joined(Block left, Join j) {
        SqlSource.Join.Kind k = j.kind;
        boolean keeps = k == SqlSource.Join.Kind.INNER || k == SqlSource.Join.Kind.LEFT;
        Block lb = left;
        if (lb.groupBy != null || lb.limit != null || (!lb.where.isEmpty() && !keeps)
                || (k.padsLeft() && computedLive(lb, j.at))) {
            lb = isolate(lb, j.at, null);
        }
        Block rb = layout(j.right);
        if (rb.order != null && rb.limit == null) {
            throw new Unplanned("a sorted part on a join's right");
        }
        boolean plain = rb.groupBy == null && rb.limit == null && !(rb.from instanceof SqlSource.Join)
                && (rb.where.isEmpty() || keeps) && !(k.padsRight() && computedLive(rb, j.at));
        if (!plain) {
            rb = isolate(rb, j.at, j.frame);
        }
        SqlExpr on = placed.run(j.on);
        if (!rb.where.isEmpty()) {
            List<SqlExpr> all = new ArrayList<>(rb.where.size() + 1);
            all.add(on);
            all.addAll(rb.where);
            on = Conditions.allOf(all.toArray(new SqlExpr[0]));
        }
        if (k.padsRight()) {
            pad(rb.ids);
        }
        if (k.padsLeft()) {
            pad(lb.ids);
        }
        lb.from = new SqlSource.Join(lb.from, rb.from, k, on);
        // the left's list is its source's own where the left is a bare read: a copy, so the source's stays its own
        Ints ids = new Ints();
        for (int i = 0; i < lb.ids.n; i++) {
            ids.add(lb.ids.a[i]);
        }
        for (int i = 0; i < rb.ids.n; i++) {
            ids.add(rb.ids.a[i]);
        }
        lb.ids = ids;
        return lb;
    }

    private void pad(Ints ids) {
        for (int i = 0; i < ids.n; i++) {
            if (now[ids.a[i]] instanceof SqlExpr.Column c) {
                now[ids.a[i]] = c.asNullable();
            }
        }
    }

    private SqlSelect finish(Block b, List<OutputCol> contract, int[] rootIds) {
        SqlSelect sel = clauses(b, false);
        int starred = 0;
        if (b.groupBy == null) {
            List<OutputCol> outs = b.from.outputs();
            boolean all = contract.size() >= outs.size() && !outs.isEmpty();
            for (int i = 0; all && i < outs.size(); i++) {
                all = contract.get(i).name().equals(outs.get(i).name())
                        && now[rootIds[i]] instanceof SqlExpr.Column c && c.name().equals(outs.get(i).name())
                        && !PLACE.equals(c.table());
            }
            if (all && (contract.size() == outs.size() || !(b.from instanceof SqlSource.Join))) {
                starred = outs.size();
            }
        }
        if (starred == contract.size()) {
            return sel;
        }
        List<SqlSelect.Projection> ps = new ArrayList<>();
        if (starred > 0) {
            ps.add(new SqlSelect.Projection(new SqlExpr.Star(b.from.alias()), null, null));
        }
        for (int i = starred; i < contract.size(); i++) {
            OutputCol c = contract.get(i);
            SqlExpr e = now[rootIds[i]];
            boolean own = e instanceof SqlExpr.Column col && col.name().equals(c.name());
            ps.add(new SqlSelect.Projection(e, own ? null : c.name(), c));
        }
        return sel.withProjections(ps);
    }
}
