// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import com.legend.compiler.element.type.ExprType;
import com.legend.lowering.Resolvers.ColumnResolver;
import com.legend.sql.Conditions;
import com.legend.sql.OutputCol;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlSource;

import java.util.ArrayList;
import java.util.List;

/**
 * Writes a {@link Plan} as its one statement, the only place the statement's shape is decided. Each value is written
 * here, once, by its function's own rule, reading its columns where the statement has them by then.
 */
final class PlanWriter {

    private final Lowerer lowerer;
    private final Plan plan;
    private final SqlSource from;
    /** Each column as the statement has it; a column not read or made yet has none. */
    private final SqlExpr[] placed;

    private PlanWriter(Lowerer lowerer, Plan plan, SqlSource from) {
        this.lowerer = lowerer;
        this.plan = plan;
        this.from = from;
        this.placed = new SqlExpr[plan.columns()];
    }

    /** {@code plan} as a select giving the columns of {@code asked}, the query's own type. */
    static SqlSelect write(Lowerer lowerer, Plan plan, ExprType asked) {
        SqlSelect rows = lowerer.tableRead(((Plan.Read) plan.steps.get(0)).table);
        return new PlanWriter(lowerer, plan, rows.from()).written(rows, lowerer.outputsOf(asked));
    }

    private SqlSelect written(SqlSelect rows, List<OutputCol> asked) {
        SqlSelect select = rows;
        List<SqlExpr> held = new ArrayList<>();
        for (int at = 1; at < plan.steps.size(); at++) {
            switch (plan.steps.get(at)) {
                case Plan.Filter f -> held.add(lowerer.predicate(f.condition.body, true, reader(f.condition)));
                case Plan.Compute c -> {
                    for (int i = 0; i < c.makes.length; i++) {
                        Plan.Value v = c.values.get(i);
                        placed[c.makes[i]] = lowerer.scalar(v.body, reader(v));
                    }
                }
                case Plan.Read r -> throw new IllegalStateException("a plan reads its table first");
            }
        }
        // one condition is the where as it was written; several are one AND of them all, joined once
        if (held.size() == 1) {
            select = select.withWhere(held.get(0));
        } else if (!held.isEmpty()) {
            select = select.withWhere(Conditions.allOf(held.toArray(SqlExpr[]::new)));
        }
        // the table's whole row, where no step listed its columns, is its star; a column the plan made is written
        // under its name, and a table's own column a step listed is written as itself
        int[] answer = plan.answer();
        int whole = plan.whole();
        if (whole == answer.length) {
            return select;
        }
        List<SqlSelect.Projection> columns = new ArrayList<>(answer.length - whole + 1);
        if (whole > 0) {
            columns.add(new SqlSelect.Projection(new SqlExpr.Star(from.alias()), null, null));
        }
        for (int i = whole; i < answer.length; i++) {
            OutputCol c = asked.get(i);
            columns.add(new SqlSelect.Projection(at(answer[i]), plan.ofTheTable(answer[i]) ? null : c.name(), c));
        }
        return select.withProjections(columns);
    }

    /** A value's reads of its row: each a column its step said it reads, as the statement has it. A variable that is
     *  not the value's row is another scope's to answer. */
    private ColumnResolver reader(Plan.Value value) {
        return (var, name) -> {
            if (var != null && !var.equals(value.own)) {
                return null;
            }
            if (var != null && name != null) {
                int id = value.row.find(name);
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

    private SqlExpr at(int id) {
        SqlExpr e = placed[id];
        if (e != null) {
            return e;
        }
        if (!plan.ofTheTable(id)) {
            throw new IllegalStateException("a plan's column " + plan.nameOf(id) + " read before it is made");
        }
        OutputCol declared = from.outputs().get(plan.slotOf(id));
        if (!declared.name().equals(plan.nameOf(id))) {
            throw new IllegalStateException("a plan's column " + plan.nameOf(id) + " is not where its table has it");
        }
        e = SqlExpr.Column.of(from.alias(), declared);
        placed[id] = e;
        return e;
    }
}
