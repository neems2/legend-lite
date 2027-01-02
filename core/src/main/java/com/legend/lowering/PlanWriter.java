// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.spec.typed.TypedExtendAgg;
import com.legend.compiler.spec.typed.TypedExtendWindow;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.lowering.Resolvers.ColumnResolver;
import com.legend.sql.Conditions;
import com.legend.sql.OutputCol;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlSource;
import com.legend.sql.SqlUnion;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Writes a {@link Plan} as its one statement, the only place the statement's shape is decided. Each value is written
 * here, once, by its function's own rule, reading its columns where the statement has them by then.
 */
final class PlanWriter {

    private final Lowerer lowerer;
    private final Plan plan;
    /** Each read's rows as the statement has them by now: its table, or a table made of it once conditions hold. */
    private final SqlSource[] rows;
    /** Whether a read's columns may be absent, a join having kept the rows of its other side that matched none. */
    private final boolean[] padded;
    /** Whether a read is a side joined under no prefix: its select gives it by its star, and a column of it is read
     *  with the conditions that stand on the rows then ({@link #matched}). */
    private final boolean[] starred;
    /** The conditions on the rows of each select being written, not yet its where: the last is the innermost's. */
    private final List<List<SqlExpr>> standing = new ArrayList<>(1);
    /** Each column the statement has under a name of its own by now: one a step made, or one of a side of several
     *  tables once that side is a table of its own. A table's column not in here is read of {@link #rows}. */
    private final SqlExpr[] placed;
    /** A table's column as it was last read of {@link #rows}: one expression however often it is read, so the
     *  statement's passes meet each column once. {@link #ownOf} and {@link #ownAbsent} say what it was read of. */
    private final SqlExpr[] own;
    private final SqlSource[] ownOf;
    private final boolean[] ownAbsent;
    /** Whether what a column carries is settled: a list read it of the rows as they were then, and a condition
     *  after that leaves it so. */
    private final boolean[] settled;
    /** The rows outside this plan's own that its values may read, where it stands inside a value: nearest first. */
    private final List<ColumnResolver> outside;
    /** The key of each step that puts rows in the order of a value, written where its step stands among the others:
     *  what a key takes a name for, it takes before any step after it does. */
    private final List<SqlExpr> keys = new ArrayList<>(0);
    /** The keys of each step that puts rows in the order of columns, each as it was read where its step stands: a
     *  condition after the step leaves the key what it was, and a list after that reads the column as the rows are
     *  by then. */
    private final List<SqlExpr[]> sorted = new ArrayList<>(0);
    /** For each read, the rows its source gives where the writer made the select so far a table of its own: a star
     *  of that source gives every column of those rows. */
    private final Plan.Listing[] apart;

    private PlanWriter(Lowerer lowerer, Plan plan) {
        this.lowerer = lowerer;
        this.plan = plan;
        this.outside = lowerer.outside();
        this.rows = new SqlSource[plan.reads()];
        this.padded = new boolean[plan.reads()];
        this.starred = new boolean[plan.reads()];
        this.apart = new Plan.Listing[plan.reads()];
        this.placed = new SqlExpr[plan.columns()];
        this.own = new SqlExpr[plan.columns()];
        this.ownOf = new SqlSource[plan.columns()];
        this.ownAbsent = new boolean[plan.columns()];
        this.settled = new boolean[plan.columns()];
    }

    /** {@code plan} as a select giving the columns of {@code asked}, the query's own type. */
    static SqlSelect write(Lowerer lowerer, Plan plan) {
        PlanWriter writer = new PlanWriter(lowerer, plan);
        if (!plan.holdsQueries()) {
            return writer.finished(writer.listed(writer.rowsOf(plan.steps)));
        }
        return writer.withQueries();
    }

    /** The plan's select, each table query inside its values written from the plan of it. */
    private SqlSelect withQueries() {
        Plan was = lowerer.writing(plan);
        try {
            return finished(listed(rowsOf(plan.steps)));
        } finally {
            lowerer.writing(was);
        }
    }

    /** {@code plan}, whose rows are those of several queries put together and nothing over them, as the statement's
     *  own union. */
    static SqlUnion rootUnion(Lowerer lowerer, Plan plan) {
        Plan.Combine together = (Plan.Combine) plan.steps.get(0);
        return lowerer.rootUnion(together.rows, new PlanWriter(lowerer, plan).each(together));
    }

    /** Each query of {@code together} as its select, asked for in the order {@code together} has them. */
    private java.util.function.Function<TypedSpec, SqlSelect> each(Plan.Combine together) {
        java.util.Iterator<Plan> next = together.branches.iterator();
        return query -> write(lowerer, next.next());
    }

    /** {@code select} with its last parts: each different row once, the rows in their order, the rows cut. */
    private SqlSelect finished(SqlSelect select) {
        SqlSelect out = select;
        int key = 0;
        int sort = 0;
        // rows made a table of their own for an order's keys are each different row once there, where they were
        boolean inside = false;
        for (Plan.Step step : plan.steps) {
            inside |= step instanceof Plan.Order order && onto(order);
        }
        for (Plan.Step step : plan.steps) {
            if (step instanceof Plan.Distinct) {
                out = inside ? out : out.withDistinct();
            } else if (step instanceof Plan.Order order) {
                inside = false;
                List<SqlSelect.SortKey> keys = new ArrayList<>(order.reads.length);
                SqlExpr[] read = sorted.get(sort++);
                for (int i = 0; i < order.reads.length; i++) {
                    com.legend.compiler.spec.typed.TypedSort.TypedSortKey k = order.keys.get(i);
                    SqlExpr now = at(order.reads[i]);
                    // the key as its step read it, where the rows are still of the table it was read of
                    boolean stands = read[i] instanceof SqlExpr.Column was && now instanceof SqlExpr.Column is
                            && java.util.Objects.equals(was.table(), is.table()) && was.name().equals(is.name());
                    keys.add(new SqlSelect.SortKey(stands ? read[i] : now, k.ascending(), Sorts.nullsOf(k, true),
                            order.named && !onto(order) ? k.column() : null));
                }
                out = out.withOrderBy(keys);
            } else if (step instanceof Plan.OrderBy by) {
                out = Sorts.sortedBy(out, keys.get(key++), by.ascending);
            } else if (step instanceof Plan.Cut cut) {
                out = cut.skip < 0 ? out : out.withOffset(cut.skip);
                out = cut.keep < 0 ? out : out.withLimit(cut.keep);
            }
        }
        return out;
    }

    /** The select of {@code steps}' rows, every column of them still its table's, without its last parts. */
    private SqlSelect rowsOf(List<Plan.Step> steps) {
        SqlSelect select = null;
        List<SqlExpr> held = new ArrayList<>();
        standing.add(held);
        Plan.Step last = null;
        boolean different = false;
        Plan.Group groups = null;
        SqlExpr[] totals = null;
        for (Plan.Step step : steps) {
            switch (step) {
                case Plan.Document d -> {
                    select = lowerer.documentRead(d.at);
                    rows[d.number] = select.from();
                }
                case Plan.Read r -> {
                    select = lowerer.tableRead(r.table);
                    rows[r.number] = select.from();
                }
                case Plan.Kept k -> {
                    select = lowerer.keptRead(k.table);
                    rows[k.number] = select.from();
                }
                case Plan.Deployed d -> {
                    select = lowerer.deployedRead(d.read);
                    rows[d.number] = select.from();
                }
                case Plan.Written w -> {
                    select = lowerer.tdsLiteral(w.rows);
                    rows[w.number] = select.from();
                }
                case Plan.Combine c -> {
                    select = c.once == null ? lowerer.concatenate(c.rows, each(c))
                            : lowerer.eachOnce(c.once, c.rows, each(c));
                    rows[c.number] = select.from();
                }
                case Plan.Rows r -> {
                    select = r.ordered ? Sorts.isolateOrdered(lowerer, write(lowerer, r.plan))
                            : lowerer.isolate(write(lowerer, r.plan));
                    rows[r.number] = select.from();
                }
                case Plan.Shared s -> {
                    select = lowerer.relation(s.node);
                    if (!(select.from() instanceof SqlSource.Cte) || !select.projections().isEmpty()) {
                        throw new IllegalStateException("a plan reads by name a relation its statement gives none");
                    }
                    rows[s.number] = select.from();
                }
                case Plan.Filter f -> {
                    for (int id : f.listed) {
                        settle(id);
                    }
                    if (f.groups) {
                        select = among(java.util.Objects.requireNonNull(select), f.condition,
                                java.util.Objects.requireNonNull(groups), java.util.Objects.requireNonNull(totals));
                    } else if (f.under != null) {
                        select = kept(java.util.Objects.requireNonNull(select), held, f.condition, f.under);
                    } else if (f.mapping) {
                        held.add(lowerer.mappingCondition(f.condition.body, reader(f.condition),
                                java.util.Objects.requireNonNull(select)));
                    } else {
                        held.add(condition(java.util.Objects.requireNonNull(select), f.condition,
                                last instanceof Plan.Rows));
                    }
                }
                case Plan.Join j -> {
                    select = joined(where(select, held), ((Plan.Source) steps.get(0)).number(), j);
                    held.clear();
                }
                case Plan.Spread s -> {
                    select = spread(java.util.Objects.requireNonNull(select), ((Plan.Source) steps.get(0)).number(), s);
                }
                case Plan.Group g -> {
                    try {
                        select = g.under != null
                                ? grouped(java.util.Objects.requireNonNull(select), held, g, g.under)
                                : lowerer.grouped(where(select, held), reader(g, false), g.keys, g.totals, g.type,
                                        java.util.Map.of());
                    } catch (Resolvers.UnfoldableRef refused) {
                        throw unanswered(refused, g.keys.isEmpty() ? "aggregate" : "groupBy");
                    }
                    held.clear();
                    groups = g;
                    totals = new SqlExpr[g.makes.length - g.keys.size()];
                    // a key is read, where the groups are put in its order, as the select wrote it
                    for (int i = 0; i < g.makes.length; i++) {
                        SqlExpr made = select.projections().get(i).expr();
                        if (i < g.keys.size()) {
                            placed[g.makes[i]] = made;
                        } else {
                            totals[i - g.keys.size()] = made;
                        }
                    }
                }
                case Plan.Choice c -> select = chosen(java.util.Objects.requireNonNull(select), c);
                case Plan.Constants c -> {
                    select = lowerer.constants(java.util.Objects.requireNonNull(select), c.columns, c.type);
                    int first = select.projections().size() - c.makes.length;
                    for (int i = 0; i < c.makes.length; i++) {
                        placed[c.makes[i]] = select.projections().get(first + i).expr();
                    }
                }
                case Plan.Compute c -> {
                    if (c.under != null) {
                        select = copying(java.util.Objects.requireNonNull(select), held, c, c.under);
                    } else {
                        for (int i = 0; i < c.makes.length; i++) {
                            Plan.Value v = c.values.get(i);
                            SqlExpr made = lowerer.scalar(v.body, reader(v));
                            if (i == c.list) {
                                com.legend.sql.SqlType each = PureSql.type(java.util.Objects.requireNonNull(c.each));
                                SqlSource.Join beside = lowerer.besideEach(
                                        java.util.Objects.requireNonNull(select).from(), v.body, made, each);
                                select = select.withFrom(beside);
                                made = Lowerer.eachValue(beside, each);
                            }
                            placed[c.makes[i]] = made;
                        }
                    }
                }
                case Plan.Window w -> select = windowed(java.util.Objects.requireNonNull(select), held, w);
                // a select's last parts are written once its columns are listed
                case Plan.Distinct d -> different = true;
                case Plan.Order o -> {
                    if (o.under != null && !inPlace(o)) {
                        // groups' select lists their keys and totals as it stands
                        SqlSelect listed = where(grouped() ? java.util.Objects.requireNonNull(select)
                                : listed(java.util.Objects.requireNonNull(select), o.under), held);
                        select = apart(different ? listed.withDistinct() : listed, o.under);
                        held.clear();
                    }
                    SqlExpr[] read = new SqlExpr[o.reads.length];
                    for (int i = 0; i < read.length; i++) {
                        read[i] = at(o.reads[i]);
                    }
                    sorted.add(read);
                }
                case Plan.OrderBy by -> keys.add(lowerer.scalar(by.key.body, reader(by.key)));
                case Plan.Cut c -> { }
            }
            last = step;
        }
        return where(select, held);
    }

    /** {@code select} narrowed to the columns of {@code choice}, each as the select has it. */
    private SqlSelect chosen(SqlSelect select, Plan.Choice choice) {
        List<SqlSelect.Projection> columns = Fold.tryProjectAll(select, choice.columns, carried(choice.type), null);
        if (columns == null) {
            throw new IllegalStateException("a plan's groups do not have the columns " + choice.columns);
        }
        return select.withProjections(columns);
    }

    /** {@code select}, which makes the groups of {@code groups}, with {@code condition} on them: a key and a total
     *  are read as the select wrote them, {@code totals} being how it wrote each total. */
    private SqlSelect among(SqlSelect select, Plan.Value condition, Plan.Group groups, SqlExpr[] totals) {
        int keys = groups.keys.size();
        ColumnResolver columns = reader(condition);
        ColumnResolver reads = (var, name) -> {
            int through = var == null ? -1 : condition.through.indexOf(var);
            if (through >= 0 && name != null) {
                int id = condition.rows.get(through).find(name);
                for (int i = keys; i < groups.makes.length; i++) {
                    if (groups.makes[i] == id) {
                        return totals[i - keys];
                    }
                }
            }
            return columns.resolve(var, name);
        };
        SqlExpr on = lowerer.predicate(condition.body, true, reads);
        return select.withHaving(select.having() == null ? on : Conditions.allOf(select.having(), on));
    }

    /** Whether each key of {@code o} is written in the order as its select has it: a column, or a value of the row
     *  alone that reads one. */
    private boolean inPlace(Plan.Order o) {
        for (int read : o.reads) {
            SqlExpr e = placed[read];
            if (e != null && !(e instanceof SqlExpr.Column)
                    && !(Fold.scalarInlineable(e) && Fold.referencesColumn(e))) {
                return false;
            }
        }
        return true;
    }

    /** Whether the rows were made a table of their own for {@code o}'s keys: nothing after an order makes them
     *  one again. */
    private boolean onto(Plan.Order o) {
        return o.under != null && apart[((Plan.Source) plan.steps.get(0)).number()] == o.under;
    }

    /** {@code refused} by a step's value: a row outside this plan may still answer it; else it is the statement's
     *  error, in the words the fold rules have for {@code step}. */
    private static RuntimeException unanswered(Resolvers.UnfoldableRef refused, String step) {
        return refused.enclosing() ? refused
                : new Lowerer.IsolationWall(step + " reference '" + refused.getMessage()
                        + "' cannot be resolved even after isolation");
    }

    /**
     * {@code condition} on the rows of {@code select}, none of whose worked-out columns it reads. Where a row
     * outside this plan refuses one of its reads, the refusal is that row's step's to answer and is handed on. The
     * fold rules try the condition twice more before they hand it on, the second time with these rows a table of
     * their own, unless the rows were made one for the condition ({@code apart}): nothing of those tries is kept,
     * but the names they take are taken.
     */
    private SqlExpr condition(SqlSelect select, Plan.Value condition, boolean apart) {
        try {
            return lowerer.predicate(condition.body, true, reader(condition));
        } catch (Resolvers.UnfoldableRef refused) {
            if (!apart) {
                again(select, condition);
                lowerer.nextAlias();
                try {
                    lowerer.predicate(condition.body, true, reader(condition));
                } catch (Resolvers.UnfoldableRef same) {
                    // handed on below
                }
            }
            throw refused;
        }
    }

    /**
     * The columns of {@code c} over {@code select}, whose rows are {@code under}: some read a column worked out in
     * that select, and such a read writes the column's value again. How much a list of columns may grow its select
     * that way has a limit ({@link Fold.Budget}, {@link Fold#overCopied}). Past it the step is not of that select:
     * the rows so far are a table of their own, and the columns read theirs of it by name.
     */
    private SqlSelect copying(SqlSelect select, List<SqlExpr> held, Plan.Compute c, Plan.Listing under) {
        SqlSelect base = listed(select, under);
        if (fits(base, c)) {
            return select;
        }
        SqlSelect apart = apart(where(base, held), under);
        held.clear();
        for (int i = 0; i < c.makes.length; i++) {
            Plan.Value v = c.values.get(i);
            placed[c.makes[i]] = lowerer.scalar(v.body, reader(v));
        }
        return apart;
    }

    /**
     * {@code condition} on the rows of {@code select}, which are {@code under}, added to {@code held}: it reads a
     * column worked out in that select, whose value it writes again, within the limit a condition has
     * ({@link Fold.Budget}). Past it the rows so far are a table of their own, and the condition is on that.
     */
    private SqlSelect kept(SqlSelect select, List<SqlExpr> held, Plan.Value condition, Plan.Listing under) {
        try {
            held.add(lowerer.predicate(condition.body, true, counted(condition, new Fold.Budget())));
            return select;
        } catch (Resolvers.UnfoldableRef past) {
            SqlSelect base = listed(select, under);
            again(base, condition);
            SqlSelect apart = apart(where(base, held), under);
            held.clear();
            held.add(lowerer.predicate(condition.body, true, reader(condition)));
            return apart;
        }
    }

    /**
     * What the fold rules write of a condition past its limit before its rows are a table of their own: the
     * condition once more, each read the column as {@code base} lists it, as far as a read that is none of its
     * list. Nothing of it is kept, but the names its tables took are taken.
     */
    private void again(SqlSelect base, Plan.Value condition) {
        try {
            lowerer.predicate(condition.body, true, (var, name) -> {
                if (name != null && (var == null || condition.through.contains(var))) {
                    for (SqlSelect.Projection p : base.projections()) {
                        if (name.equals(p.outputName())) {
                            return p.expr();
                        }
                    }
                }
                throw new Resolvers.UnfoldableRef(name == null ? "<whole variable>" : name);
            });
        } catch (Resolvers.UnfoldableRef none) {
            // the rows are a table of their own next, whatever this read
        }
    }

    /**
     * The rows of {@code select}, which are {@code under}, as the groups of {@code g}: a key or a total reads a
     * column worked out in that select, whose value it writes again. A value that is not a row's own to write
     * twice is read by name instead, of the rows as a table of their own.
     */
    private SqlSelect grouped(SqlSelect select, List<SqlExpr> held, Plan.Group g, Plan.Listing under) {
        try {
            return lowerer.grouped(where(select, held), reader(g, true), g.keys, g.totals, g.type,
                    java.util.Map.of());
        } catch (Resolvers.UnfoldableRef past) {
            return lowerer.grouped(apart(where(listed(select, under), held), under), reader(g, false), g.keys,
                    g.totals, g.type, java.util.Map.of());
        }
    }

    /**
     * The window columns of {@code w} over {@code select}, whose rows are {@code w.under}. The rule the fold rules
     * have for such columns writes them, over the select that lists those rows: where it may not read one of their
     * columns in place, the rows so far are a table of their own, and the columns are over that.
     */
    private SqlSelect windowed(SqlSelect select, List<SqlExpr> held, Plan.Window w) {
        SqlSelect base = where(listed(select, w.under), held);
        SqlSelect rows = select;
        SqlSelect out;
        try {
            out = windowed(base, w.node);
        } catch (Resolvers.UnfoldableRef past) {
            rows = apart(base, w.under);
            held.clear();
            try {
                out = windowed(rows, w.node);
            } catch (Resolvers.UnfoldableRef refused) {
                throw new Lowerer.IsolationWall((w.node instanceof TypedExtendWindow ? "extend window"
                        : "extend aggregate") + " reference '" + refused.getMessage()
                        + "' cannot be resolved even after isolation");
            }
        }
        if (out.from() != (rows == select ? base : rows).from()) {
            throw new IllegalStateException("a window's columns are written over other rows than the plan's");
        }
        int first = out.projections().size() - w.makes.length;
        for (int i = 0; i < w.makes.length; i++) {
            placed[w.makes[i]] = out.projections().get(first + i).expr();
        }
        return rows;
    }

    private SqlSelect windowed(SqlSelect base, TypedSpec node) {
        return node instanceof TypedExtendWindow window ? lowerer.windowed(base, window)
                : lowerer.windowed(base, (TypedExtendAgg) node);
    }

    /** The reads of {@code value}, each of its own row's columns charged to {@code budget} for what it writes. */
    private ColumnResolver counted(Plan.Value value, Fold.Budget budget) {
        ColumnResolver reads = reader(value);
        return (var, name) -> {
            SqlExpr read = reads.resolve(var, name);
            if (read != null && name != null && value.through.contains(var)) {
                lowerer.spend(budget, name, again(name, read, true));
            }
            return read;
        };
    }

    /** Whether the columns of {@code c}, written over {@code base}, keep within the limit: they are written here. */
    private boolean fits(SqlSelect base, Plan.Compute c) {
        Fold.Budget budget = new Fold.Budget();
        List<SqlSelect.Projection> written = new ArrayList<>(base.projections().size() + c.makes.length);
        if (c.keeps) {
            written.addAll(lowerer.starProjections(base));
            // a column the rows keep is written once already: a read of it is its second
            for (SqlSelect.Projection p : base.projections()) {
                if (!(p.expr() instanceof SqlExpr.Column) && p.outputName() != null) {
                    budget.kept(p.outputName());
                }
            }
        }
        try {
            for (int i = 0; i < c.makes.length; i++) {
                Plan.Value v = c.values.get(i);
                SqlExpr e = lowerer.scalar(v.body, counted(v, budget));
                placed[c.makes[i]] = e;
                written.add(new SqlSelect.Projection(e, plan.nameOf(c.makes[i]), null));
            }
        } catch (Resolvers.UnfoldableRef past) {
            return false;
        }
        return Fold.overCopied(base, written) == null;
    }

    /**
     * {@code listed}, a select that lists the rows of {@code under}, as a table of its own: every column of those
     * rows is read of it from here on, and a star of it gives them all.
     */
    private SqlSelect apart(SqlSelect listed, Plan.Listing under) {
        SqlSelect outer = lowerer.isolate(listed);
        SqlSource from = outer.from();
        List<OutputCol> gives = from.outputs();
        int first = ((Plan.Source) plan.steps.get(0)).number();
        rows[first] = from;
        apart[first] = under;
        for (int i = under.whole; i < under.answer.length; i++) {
            placed[under.answer[i]] = SqlExpr.Column.of(from.alias(), gives.get(i));
        }
        return outer;
    }

    /** One condition is the where as it was written; several are one AND of them all, joined once. */
    private static SqlSelect where(@com.legend.base.Nullable SqlSelect select, List<SqlExpr> held) {
        if (select == null) {
            throw new IllegalStateException("a plan reads a table first");
        }
        if (held.isEmpty()) {
            return select;
        }
        return select.withWhere(held.size() == 1 ? held.get(0) : Conditions.allOf(held.toArray(SqlExpr[]::new)));
    }

    /**
     * {@code left}'s rows, whose first table is read {@code first}, joined to the rows of {@code j}'s side. Rows with
     * conditions on them are a table of their own before they are joined, on either side, and so is a side of
     * several tables, which lists its whole row. A side's column is read as its own in the join's condition, and as
     * one that may be absent after a join that keeps the left rows no row of the side matched.
     */
    private SqlSelect joined(SqlSelect left, int first, Plan.Join j) {
        SqlSource leftRows = left.from();
        if (left.where() != null) {
            if (leftRows instanceof SqlSource.Join) {
                throw new IllegalStateException("a plan's join over conditions on a join");
            }
            leftRows = new SqlSource.Subselect(left, lowerer.nextAlias(), null);
            rows[first] = leftRows;
        }
        int side = ((Plan.Source) j.side.get(0)).number();
        // a side that is the rows of a plan of its own is that plan's select, a table of its own as it stands
        SqlSelect sideRows;
        Plan.Whole whole = j.whole;
        if (j.side.size() == 1 && j.side.get(0) instanceof Plan.Rows made) {
            sideRows = write(lowerer, made.plan);
        } else {
            sideRows = rowsOf(j.side);
            // the side's conditions stand while its own select reads its columns
            if (whole != null) {
                sideRows = sideRows.withProjections(wholeRow(rows[side].alias(), whole));
            }
            standing.remove(standing.size() - 1);
        }
        SqlSource rightRows = lowerer.asRightSide(sideRows, j.frame);
        if (whole != null) {
            place(whole, rightRows, false);
        } else {
            rows[side] = rightRows;
        }
        SqlExpr on = lowerer.joinCondition(j.condition.body, j.users, reader(j.condition));
        SqlSource.Join.Kind kind = Lowerer.joinKind(j.kind);
        if (kind.padsRight()) {
            if (whole != null) {
                place(whole, rightRows, true);
            } else {
                padded[side] = true;
                starred[side] = j.prefix.isEmpty();
            }
        }
        return SqlSelect.starOf(new SqlSource.Join(leftRows, rightRows, kind, on));
    }

    /** {@code left}'s rows, each beside each value of the list {@code s} reads of it. */
    private SqlSelect spread(SqlSelect left, int first, Plan.Spread s) {
        SqlSource leftRows = lowerer.asLeftJoinSide(left);
        if (leftRows != left.from()) {
            rows[first] = leftRows;
        }
        SqlSelect values = CollectionRelations.flattened(lowerer, s.rows, lowerer.scalar(s.list.body, reader(s.list)));
        SqlSource beside = new SqlSource.Subselect(values, lowerer.nextAlias(), null);
        rows[s.number] = beside;
        return SqlSelect.starOf(new SqlSource.Join(leftRows, beside, SqlSource.Join.Kind.CROSS_LATERAL, null));
    }

    /** A joined row in full: its first table's star, then each joined column under the name the row knows it by. */
    private List<SqlSelect.Projection> wholeRow(String firstAlias, Plan.Whole whole) {
        List<OutputCol> carried = carried(whole.type);
        List<SqlSelect.Projection> columns = new ArrayList<>(whole.ids.length - whole.first + 1);
        columns.add(new SqlSelect.Projection(new SqlExpr.Star(firstAlias), null, null));
        for (int i = whole.first; i < whole.ids.length; i++) {
            columns.add(new SqlSelect.Projection(at(whole.ids[i]), whole.names[i], named(carried, i, whole.names[i])));
        }
        return columns;
    }

    /** Every column of {@code whole} read of {@code from}, the table its rows have become. */
    private void place(Plan.Whole whole, SqlSource from, boolean absent) {
        List<OutputCol> gives = from.outputs();
        for (int i = 0; i < whole.ids.length; i++) {
            SqlExpr.Column column = SqlExpr.Column.of(from.alias(), named(gives, i, whole.names[i]));
            placed[whole.ids[i]] = absent ? column.asNullable() : column;
        }
    }

    /** What each column of rows of {@code type} carries, in the type's order. */
    private List<OutputCol> carried(ExprType type) {
        return lowerer.outputsOf(type);
    }

    private static OutputCol named(List<OutputCol> columns, int at, String name) {
        OutputCol column = columns.get(at);
        if (!column.name().equals(name)) {
            throw new IllegalStateException("a plan's column " + name + " is not where its rows have it");
        }
        return column;
    }

    /**
     * {@code select} giving the answer's columns. The first table's whole row, where no step listed its columns, is
     * its star; every other column is written, under the answer's name for it where that is not the name it has.
     */
    private SqlSelect listed(SqlSelect select) {
        return grouped() ? select : listed(select, plan.listing());
    }

    /** {@code select} giving the columns of {@code listing}. */
    private SqlSelect listed(SqlSelect select, Plan.Listing listing) {
        int[] answer = listing.answer;
        int whole = listing.whole;
        Plan.Listing star = plan.steps.isEmpty() ? null : apart[((Plan.Source) plan.steps.get(0)).number()];
        if (star != null && star.base == listing.base && star.answer.length <= answer.length
                && Arrays.equals(star.answer, star.whole, star.answer.length, answer, star.whole,
                        star.answer.length)) {
            // rows that were made a table of their own are given by its star, where the list begins with them
            whole = star.answer.length;
        }
        if (whole == answer.length) {
            return select;
        }
        List<OutputCol> asked = carried(listing.type);
        List<SqlSelect.Projection> columns = new ArrayList<>(answer.length - whole + 1);
        if (whole > 0 && select.projections().isEmpty()) {
            // every table's whole row, where they are joined under no prefix, is the star of no one table
            columns.add(new SqlSelect.Projection(new SqlExpr.Star(listing.every ? null : rows[0].alias()), null,
                    null));
        } else if (whole > 0) {
            // rows whose select lists their columns keep that list
            if (select.projections().size() != whole) {
                throw new IllegalStateException("a plan's rows list " + select.projections().size()
                        + " columns, and are " + whole + " wide");
            }
            columns.addAll(select.projections());
        }
        for (int i = whole; i < answer.length; i++) {
            OutputCol c = asked.get(i);
            int id = answer[i];
            SqlExpr e = at(id);
            // a column picked by name keeps its own name unsaid; one a step read of a table is named by the step
            boolean itself = listing.picked.get(i)
                    ? e instanceof SqlExpr.Column column && column.name().equals(c.name())
                    : plan.ofATable(id) && plan.nameOf(id).equals(c.name());
            columns.add(new SqlSelect.Projection(e, itself ? null : c.name(), c));
        }
        return select.withProjections(columns);
    }

    /** Whether the plan's rows are groups: their select lists their keys and totals, the answer's columns as they
     *  stand. */
    private boolean grouped() {
        for (Plan.Step step : plan.steps) {
            if (step instanceof Plan.Group) {
                return true;
            }
        }
        return false;
    }

    /** A value's reads of its rows: each a column its step said it reads, as the statement has it. A variable that is
     *  not one of the value's rows is a scope's outside this plan to answer, and one that none has is signalled. */
    private ColumnResolver reader(Plan.Value value) {
        return (var, name) -> {
            int through = var == null ? -1 : value.through.indexOf(var);
            if (var != null && through < 0) {
                return lowerer.readOutside(outside, var, name);
            }
            if (through >= 0 && name != null) {
                int id = value.rows.get(through).find(name);
                for (int read : value.reads) {
                    if (read == id) {
                        return at(id);
                    }
                }
            }
            if (through >= 0 && lowerer.forAnother()) {
                // asked by a query inside the value for a row of this variable's name that is not this one
                throw Resolvers.UnfoldableRef.ofItsRow(name);
            }
            throw new IllegalStateException("a plan's value read " + (var == null ? "" : "$" + var)
                    + (name == null ? "" : "." + name) + ", which its step does not say it reads");
        };
    }

    /** {@code read}, what a read of the column {@code name} writes in its place: a value that is not a row's own to
     *  write twice (a total, a query of its own, a draw) is refused. {@code ofItsRow} is whether the refusal says
     *  that the row is the one the read's variable is, as a reader that knows its variables says it. */
    private static SqlExpr again(String name, SqlExpr read, boolean ofItsRow) {
        if (!(read instanceof SqlExpr.Column) && !Fold.scalarInlineable(read)) {
            throw ofItsRow ? Resolvers.UnfoldableRef.ofItsRow(name) : new Resolvers.UnfoldableRef(name);
        }
        return read;
    }

    /** A group's reads of the rows it is made of: each a column its step said it reads, found by its name alone, as
     *  the rules that write totals read their rows. The whole of a variable, and a column of one a let holds, are a
     *  scope's outside this plan to answer. A read through a variable that is not the group's, or one a query inside a
     *  total asks of the rows around it, of a column the group does not read, is another row's: this one has none
     *  to give. {@code inPlace} is whether a read of a column worked out in the rows' select writes its value
     *  again. */
    private ColumnResolver reader(Plan.Group group, boolean inPlace) {
        return (var, name) -> {
            boolean own = var == null || group.through.contains(var);
            if (var != null && (name == null || (!own && lowerer.letBound(var)))) {
                return lowerer.readOutside(outside, var, name);
            }
            if (!own) {
                // another row's variable, which a query inside a total asks the rows around it for
                throw new Resolvers.UnfoldableRef(name == null ? "<whole variable>" : name);
            }
            int id = name == null ? -1 : group.row.find(name);
            for (int read : group.reads) {
                if (read == id) {
                    return inPlace && name != null ? again(name, at(id), var != null) : at(id);
                }
            }
            if (lowerer.forAnother()) {
                throw Resolvers.UnfoldableRef.ofItsRow(name);
            }
            throw new IllegalStateException("a plan's group read " + (var == null ? "" : "$" + var)
                    + (name == null ? "" : "." + name) + ", which its step does not say it reads");
        };
    }

    private SqlExpr at(int id) {
        SqlExpr e = placed[id];
        if (e != null) {
            return e;
        }
        if (!plan.ofATable(id)) {
            throw new IllegalStateException("a plan's column " + plan.nameOf(id) + " read before it is made");
        }
        int read = plan.readOf(id);
        SqlSource from = rows[read];
        if (from == null) {
            throw new IllegalStateException("a plan's column " + plan.nameOf(id) + " read before its table is");
        }
        SqlExpr had = own[id];
        boolean absent = settled[id] && had != null && ownOf[id] == from ? ownAbsent[id]
                : padded[read] && !(starred[read] && matched(from));
        if (had != null && ownOf[id] == from && ownAbsent[id] == absent) {
            return had;
        }
        SqlExpr.Column column = SqlExpr.Column.of(from.alias(), named(from.outputs(), plan.slotOf(id), plan.nameOf(id)));
        own[id] = absent ? column.asNullable() : column;
        ownOf[id] = from;
        ownAbsent[id] = absent;
        return own[id];
    }

    /** The column numbered {@code id}, of a side joined under no prefix, carries from here on what it does now. */
    private void settle(int id) {
        if (placed[id] == null && plan.ofATable(id) && starred[plan.readOf(id)]) {
            at(id);
            settled[id] = true;
        }
    }

    /** Whether a condition standing on the rows is never true of a row that no row of {@code side} matched: no such
     *  row is left, and a column of the side is read as the side has it. */
    private boolean matched(SqlSource side) {
        for (SqlExpr condition : standing.get(standing.size() - 1)) {
            java.util.Set<String> rejected = com.legend.sql.SqlTyping.whereNullRejections(condition);
            for (OutputCol c : side.outputs()) {
                if (rejected.contains(c.name())) {
                    return true;
                }
            }
        }
        return false;
    }
}
