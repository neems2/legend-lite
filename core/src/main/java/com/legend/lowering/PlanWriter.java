// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.lowering.Resolvers.ColumnResolver;
import com.legend.sql.Conditions;
import com.legend.sql.OutputCol;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlSource;
import com.legend.sql.SqlUnion;

import java.util.ArrayList;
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
    /** Each column the statement has under a name of its own by now: one a step made, or one of a side of several
     *  tables once that side is a table of its own. A table's column not in here is read of {@link #rows}. */
    private final SqlExpr[] placed;
    /** A table's column as it was last read of {@link #rows}: one expression however often it is read, so the
     *  statement's passes meet each column once. {@link #ownOf} and {@link #ownAbsent} say what it was read of. */
    private final SqlExpr[] own;
    private final SqlSource[] ownOf;
    private final boolean[] ownAbsent;
    /** The rows outside this plan's own that its values may read, where it stands inside a value: nearest first. */
    private final List<ColumnResolver> outside;
    /** The key of each step that puts rows in the order of a value, written where its step stands among the others:
     *  what a key takes a name for, it takes before any step after it does. */
    private final List<SqlExpr> keys = new ArrayList<>(0);

    private PlanWriter(Lowerer lowerer, Plan plan) {
        this.lowerer = lowerer;
        this.plan = plan;
        this.outside = lowerer.outside();
        this.rows = new SqlSource[plan.reads()];
        this.padded = new boolean[plan.reads()];
        this.placed = new SqlExpr[plan.columns()];
        this.own = new SqlExpr[plan.columns()];
        this.ownOf = new SqlSource[plan.columns()];
        this.ownAbsent = new boolean[plan.columns()];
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
        for (Plan.Step step : plan.steps) {
            if (step instanceof Plan.Distinct) {
                out = out.withDistinct();
            } else if (step instanceof Plan.Order order) {
                List<SqlSelect.SortKey> keys = new ArrayList<>(order.reads.length);
                for (int i = 0; i < order.reads.length; i++) {
                    com.legend.compiler.spec.typed.TypedSort.TypedSortKey k = order.keys.get(i);
                    keys.add(new SqlSelect.SortKey(at(order.reads[i]), k.ascending(), Sorts.nullsOf(k, true),
                            order.named ? k.column() : null));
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
                case Plan.Combine c -> {
                    select = c.once == null ? lowerer.concatenate(c.rows, each(c))
                            : lowerer.eachOnce(c.once, c.rows, each(c));
                    rows[c.number] = select.from();
                }
                case Plan.Rows r -> {
                    select = lowerer.isolate(write(lowerer, r.plan));
                    rows[r.number] = select.from();
                }
                case Plan.Filter f -> held.add(f.mapping
                        ? lowerer.mappingCondition(f.condition.body, reader(f.condition),
                                java.util.Objects.requireNonNull(select))
                        : lowerer.predicate(f.condition.body, true, reader(f.condition)));
                case Plan.Join j -> {
                    select = joined(where(select, held), ((Plan.Source) steps.get(0)).number(), j);
                    held.clear();
                }
                case Plan.Group g -> {
                    select = lowerer.grouped(where(select, held), reader(g), g.keys, g.totals, g.type,
                            java.util.Map.of());
                    held.clear();
                    // a key is read, where the groups are put in its order, as the select wrote it
                    for (int i = 0; i < g.keys.size(); i++) {
                        placed[g.makes[i]] = select.projections().get(i).expr();
                    }
                }
                case Plan.Compute c -> {
                    for (int i = 0; i < c.makes.length; i++) {
                        Plan.Value v = c.values.get(i);
                        placed[c.makes[i]] = lowerer.scalar(v.body, reader(v));
                    }
                }
                // a select's last parts are written once its columns are listed
                case Plan.Distinct d -> { }
                case Plan.Order o -> { }
                case Plan.OrderBy by -> keys.add(lowerer.scalar(by.key.body, reader(by.key)));
                case Plan.Cut c -> { }
            }
        }
        return where(select, held);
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
        SqlSelect sideRows = rowsOf(j.side);
        Plan.Whole whole = j.whole;
        if (whole != null) {
            sideRows = sideRows.withProjections(wholeRow(rows[side].alias(), whole));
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
            }
        }
        return SqlSelect.starOf(new SqlSource.Join(leftRows, rightRows, kind, on));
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
        int[] answer = plan.answer();
        int whole = plan.whole();
        if (whole == answer.length || grouped()) {
            return select;
        }
        List<OutputCol> asked = carried(plan.type);
        List<SqlSelect.Projection> columns = new ArrayList<>(answer.length - whole + 1);
        if (whole > 0 && select.projections().isEmpty()) {
            columns.add(new SqlSelect.Projection(new SqlExpr.Star(rows[0].alias()), null, null));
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
            boolean itself = plan.picked(i) ? e instanceof SqlExpr.Column column && column.name().equals(c.name())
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
            throw new IllegalStateException("a plan's value read " + (var == null ? "" : "$" + var)
                    + (name == null ? "" : "." + name) + ", which its step does not say it reads");
        };
    }

    /** A group's reads of the rows it is made of: each a column its step said it reads, found by its name alone, as
     *  the rules that write totals read their rows. The whole of a variable, and a column of one a let holds, are a
     *  scope's outside this plan to answer. */
    private ColumnResolver reader(Plan.Group group) {
        return (var, name) -> {
            if (var != null && (name == null || (!group.through.contains(var) && lowerer.letBound(var)))) {
                return lowerer.readOutside(outside, var, name);
            }
            int id = name == null ? -1 : group.row.find(name);
            for (int read : group.reads) {
                if (read == id) {
                    return at(id);
                }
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
        if (had != null && ownOf[id] == from && ownAbsent[id] == padded[read]) {
            return had;
        }
        SqlExpr.Column column = SqlExpr.Column.of(from.alias(), named(from.outputs(), plan.slotOf(id), plan.nameOf(id)));
        own[id] = padded[read] ? column.asNullable() : column;
        ownOf[id] = from;
        ownAbsent[id] = padded[read];
        return own[id];
    }
}
