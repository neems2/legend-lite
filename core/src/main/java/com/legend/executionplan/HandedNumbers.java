// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0
package com.legend.executionplan;

import com.legend.sql.DeclaredKind;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlQuery;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlSource;
import com.legend.sql.SqlType;
import com.legend.sql.SqlUnion;
import com.legend.sql.SqlWith;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/** Which columns of a statement are worked out from a Number or a Decimal that its run hands over. The database's type of
 *  such a column is not known before the value is there: a Number may be a whole number, a decimal or a double, and a
 *  decimal has the digits of the value. */
public final class HandedNumbers {

    /** What was found of each column of each query, so that one that many places read is looked at once. */
    private final Map<SqlQuery, Map<String, Boolean>> found = new IdentityHashMap<>();

    /** Whether the column {@code name} of {@code q}, of the Pure type {@code type} in the slot {@code slot}, is one. */
    boolean in(SqlQuery q, String name, String type, @com.legend.base.Nullable SqlType slot) {
        return ofNumbers(type, slot) && in(q, name, Map.of());
    }

    /** Whether the columns that {@code using} makes of {@code pivot}, of the Pure type {@code type}, are. */
    public static boolean in(SqlSource.Pivot pivot, SqlSource.Pivot.Using using, String type) {
        return ofNumbers(type, using.type()) && new HandedNumbers().in(using.agg(), pivot.source(), Map.of());
    }

    /** Whether the Pure type {@code type} says numbers and not which: a Number, or a Decimal of digits not said. A column with a
     *  place for each kind says which, and its slot says the places. */
    private static boolean ofNumbers(String type, @com.legend.base.Nullable SqlType slot) {
        return !(slot instanceof SqlType.Tagged) && (type.equals("Number") || type.equals("Decimal"));
    }

    private boolean in(SqlQuery q, String name, Map<String, SqlQuery> ctes) {
        Map<String, Boolean> columns = found.computeIfAbsent(q, k -> new HashMap<>());
        // not one while it is looked at: a query that reads its own rows adds none
        Boolean before = columns.putIfAbsent(name, false);
        if (before != null) {
            return before;
        }
        boolean handed = switch (q) {
            case SqlSelect s -> {
                boolean star = s.projections().isEmpty();
                for (SqlSelect.Projection p : s.projections()) {
                    if (p.expr() instanceof SqlExpr.Star || p.expr() instanceof SqlExpr.StarExcept) {
                        star = true;
                    } else if (name.equals(p.outputName())) {
                        yield in(p.expr(), s.from(), ctes);
                    }
                }
                yield star && in(s.from(), null, name, ctes);
            }
            case SqlUnion u -> u.branches().stream().anyMatch(b -> in(b, name, ctes));
            case SqlWith w -> {
                Map<String, SqlQuery> scope = new HashMap<>(ctes);
                w.ctes().forEach(c -> scope.put(c.name(), c.query()));
                yield in(w.body(), name, scope);
            }
        };
        columns.put(name, handed);
        return handed;
    }

    private boolean in(SqlExpr value, SqlSource from, Map<String, SqlQuery> ctes) {
        return switch (value) {
            case SqlExpr.PlanParam p -> p.declared() == DeclaredKind.NUMBER || p.declared() == DeclaredKind.DECIMAL;
            case SqlExpr.Column c -> in(from, c.table(), c.name(), ctes);
            case SqlExpr.ScalarSubquery sq -> sq.subquery().outputs().stream().anyMatch(o -> in(sq.subquery(), o.name(), ctes));
            default -> value.children().stream().anyMatch(c -> in(c, from, ctes));
        };
    }

    private boolean in(SqlSource from, @com.legend.base.Nullable String alias, String name, Map<String, SqlQuery> ctes) {
        return switch (from) {
            case SqlSource.Subselect sub -> named(sub.alias(), alias) && in(sub.inner(), name, ctes);
            case SqlSource.Cte c -> {
                SqlQuery defined = ctes.get(c.name());
                yield defined != null && named(c.alias(), alias) && in(defined, name, ctes);
            }
            case SqlSource.Join j -> in(j.left(), alias, name, ctes) || in(j.right(), alias, name, ctes);
            // one of its keys, or a column that an aggregate makes, whose name ends with the aggregate's
            case SqlSource.Pivot p -> named(p.alias(), alias) && (in(p.source(), null, name, ctes) || p.usings().stream()
                    .anyMatch(u -> name.endsWith(u.alias()) && in(u.agg(), p.source(), ctes)));
            case SqlSource.Unpivot up -> named(up.alias(), alias)
                    && in(up.rows(), name.equals(up.value()) ? up.column().name() : name, ctes);
            case SqlSource.ListElements le -> named(le.alias(), alias) && name.equals(le.element().name())
                    && in(le.list(), from, ctes);
            case SqlSource.Values v -> named(v.alias(), alias) && v.columns().contains(name) && v.rows().stream()
                    .map(r -> r.get(v.columns().indexOf(name))).anyMatch(e -> in(e, from, ctes));
            case SqlSource.Table t -> false;
            case SqlSource.Held h -> false;
            case SqlSource.Dual d -> false;
            case SqlSource.SourceUrl u -> false;
            case SqlSource.RawSql r -> false;
            case SqlSource.GridReport g -> false;
            case SqlSource.Catalog c -> false;
        };
    }

    /** Whether a source called {@code its} is what {@code alias} names: every one is where none is named. */
    private static boolean named(String its, @com.legend.base.Nullable String alias) {
        return alias == null || alias.equals(its);
    }
}
