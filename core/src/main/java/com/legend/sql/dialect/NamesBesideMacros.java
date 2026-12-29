// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.sql.dialect;

import com.legend.sql.DialectCapability;
import com.legend.base.Nullable;
import com.legend.sql.AliasPrefix;
import com.legend.sql.OuterReads;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlQuery;
import com.legend.sql.SqlRewriter;
import com.legend.sql.SqlSource;
import com.legend.sql.SqlWith;

import java.util.HashSet;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * THE NAMES A STATEMENT GIVES ITS ROWS AND ITS QUERIES, each said another way, where DuckDB reads a macro's argument inside the
 * macro's own text: one that names a row of the statement that calls it would else be of the macro's row of that name.
 */
final class NamesBesideMacros {

    private final UnaryOperator<String> another;
    private final Set<String> aliases = new HashSet<>();
    private final SqlQuery query;

    /** {@code another}: what each of its rows' names becomes; {@code queries}: what each of its named queries' does, a name
     *  that is written bare. */
    NamesBesideMacros(SqlQuery query, UnaryOperator<String> another, UnaryOperator<String> queries) {
        this.another = another;
        SqlQuery named = new SqlRewriter() {
            @Override
            protected SqlWith.Cte cte(SqlWith.Cte c) {
                return new SqlWith.Cte(queries.apply(c.name()), c.query(), c.materialized());
            }

            @Override
            protected SqlSource source(SqlSource s) {
                aliases.addAll(OuterReads.aliases(s));
                return s instanceof SqlSource.Cte c ? new SqlSource.Cte(queries.apply(c.name()), c.alias(), c.outputs()) : s;
            }
        }.rewrite(query);
        this.query = AliasPrefix.renamed(named, this::name);
    }

    /** The statement, its names said so. */
    SqlQuery query() {
        return query;
    }

    /** {@code e}, a value read among the statement's rows, alike. */
    SqlExpr value(SqlExpr e) {
        return AliasPrefix.renamed(e, this::name);
    }

    private String name(String alias) {
        return aliases.contains(alias) ? another.apply(alias) : alias;
    }

    /** {@code query} where it gives a deployed function a value of its own rows: its names are ones that no macro holds, one of
     *  an earlier lite either, whose text says {@code t0} as this does. Else as it is. */
    static SqlQuery asking(SqlQuery query) {
        NamesBesideMacros asks = of(query);
        return asks == null ? query : asks.query();
    }

    /** {@link #asking}'s names; null where {@code query} keeps its own. */
    static @Nullable NamesBesideMacros of(SqlQuery query) {
        boolean[] gives = new boolean[1];
        new SqlRewriter() {
            @Override
            protected SqlSource source(SqlSource s) {
                if (s instanceof SqlSource.Deployed d) {
                    for (SqlSource.Deployed.Argument a : d.arguments()) {
                        Set<String> reads = OuterReads.of(a.value());
                        if (reads.contains(OuterReads.UNNAMED)) {
                            throw new DialectCapability("the function " + d.accessPoint() + " given a value of a column that no"
                                    + " table's name stands before: DuckDB would read it of the function's own rows");
                        }
                        gives[0] |= !reads.isEmpty() || asks(a.value());
                    }
                }
                return s;
            }
        }.rewrite(query);
        return gives[0] ? new NamesBesideMacros(query, name -> name + " asking", name -> "__asking" + name) : null;
    }

    /** Whether {@code value} is worked out by a query, which may read one that the statement names. */
    private static boolean asks(SqlExpr value) {
        boolean[] asks = new boolean[1];
        new SqlRewriter() {
            @Override
            protected SqlSource source(SqlSource s) {
                asks[0] = true;
                return s;
            }

            SqlExpr in(SqlExpr e) {
                return rewriteExpr(e);
            }
        }.in(value);
        return asks[0];
    }
}
