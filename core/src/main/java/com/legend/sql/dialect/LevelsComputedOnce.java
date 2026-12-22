// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.sql.dialect;

import com.legend.base.Nullable;
import com.legend.sql.OutputCol;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlQuery;
import com.legend.sql.SqlRewriter;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlSource;
import com.legend.sql.SqlType;
import com.legend.sql.SqlUnion;
import com.legend.sql.SqlWith;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * LEVELS COMPUTED ONCE, for a database that, as it compiles, writes a subquery's columns into every place that reads
 * them, level after level (Snowflake: 11,404 characters of an option's price and Greeks were 530,362 nodes to it, and
 * half a minute). It writes no column through an UNPIVOT. So in a statement its levels add {@link #STATEMENT} nodes to
 * that way, each level that adds {@link #LEVEL} carries a constant beside its columns, and the constant alone is
 * unpivoted: each row once, every other column as it is.
 *
 * <p>A smaller statement is left as it is: an UNPIVOT also stops a filter the database derives from a join, which then
 * reads the whole table. A level computed once computes what it holds, so it holds only columns that are read: one that
 * nobody reads was never computed, and could raise. Left as they are: a level whose rows are in an order, which an
 * UNPIVOT need not keep; one read by a star, which would read the constant; an expression's subquery and a lateral
 * join's right side, which a correlated read cannot enter through an UNPIVOT; and an as-of join's right side itself, on
 * which Snowflake fails.
 */
final class LevelsComputedOnce extends SqlRewriter {

    /** The nodes its levels add to a statement from which they are computed once: a smaller one compiles no faster. */
    private static final int STATEMENT = 300;

    /** The nodes a level adds from which it is computed once, as the lowering's fold bounds its own (Fold.Budget). */
    private static final int LEVEL = 100;

    /** Past any size that matters: a chain of levels left as they are doubles at each one. */
    private static final long MOST = 1L << 40;

    private static final OutputCol ONE = new OutputCol("__d", SqlType.Scalar.BIGINT, false);

    @Override
    public SqlQuery rewriteRoot(SqlQuery q) {
        return new Walk(false, Map.of(), Map.of()).query(q).added() < STATEMENT ? q
                : new Walk(true, Map.of(), Map.of()).query(q).query();
    }

    /** A query as it is written, its columns' sizes with every level below written into them, and the nodes its levels
     *  add by being written into their readers. */
    private record Level(SqlQuery query, Map<String, Long> sizes, long added) {
    }

    /** A source as it is written, the sizes of the columns its reader writes out, by alias, and the nodes its levels
     *  add. */
    private record Source(SqlSource source, Map<String, Map<String, Long>> sizes, long added) {
    }

    /** A walk of a statement, its levels computed {@code once} or as they are. {@code reads}: how often each column is
     *  read in the query block it is in ({@link QueryBlocks}), by its source's alias, empty outside one; {@code ctes}:
     *  the sizes of the columns of the common table expressions written into their reader. */
    private record Walk(boolean once, Map<String, Map<String, Integer>> reads, Map<String, Map<String, Long>> ctes) {

        Level query(SqlQuery q) {
            return switch (q) {
                case SqlSelect s -> reads.isEmpty() ? new Walk(once, readsIn(s), ctes).select(s) : select(s);
                case SqlUnion u -> union(u);
                case SqlWith w -> with(w);
            };
        }

        private Level select(SqlSelect s) {
            boolean listed = listed(s);
            Source from = source(s.from(), listed);
            Map<String, Long> sizes = new LinkedHashMap<>();
            if (!listed) {
                from.sizes().values().forEach(sizes::putAll);
            }
            for (SqlSelect.Projection p : s.projections()) {
                String name = p.outputName();
                if (name != null) {
                    sizes.put(key(name), size(p.expr(), from.sizes()));
                }
            }
            return new Level(from.source() == s.from() ? s : s.withFrom(from.source()), sizes, from.added());
        }

        private Source source(SqlSource src, boolean mayUnpivot) {
            if (src instanceof SqlSource.Join j) {
                boolean lateral = j.kind() == SqlSource.Join.Kind.CROSS_LATERAL
                        || j.kind() == SqlSource.Join.Kind.LEFT_LATERAL;
                Source left = source(j.left(), mayUnpivot);
                Source right = lateral ? new Source(j.right(), Map.of(), 0)
                        : source(j.right(), mayUnpivot && j.kind() != SqlSource.Join.Kind.ASOF_LEFT);
                Map<String, Map<String, Long>> sizes = new LinkedHashMap<>(left.sizes());
                sizes.putAll(right.sizes());
                return new Source(left.source() == j.left() && right.source() == j.right() ? j
                        : new SqlSource.Join(left.source(), right.source(), j.kind(), j.on()), sizes,
                        left.added() + right.added());
            }
            if (src instanceof SqlSource.Cte c) {
                return new Source(c, Map.of(c.alias(), ctes.getOrDefault(c.name(), Map.of())), 0);
            }
            if (!(src instanceof SqlSource.Subselect sub) || ExplosionMarkers.isMarker(sub.inner())) {
                return new Source(src, Map.of(), 0);
            }
            Level level = query(sub.inner());
            long added = 0;
            for (Map.Entry<String, Long> column : level.sizes().entrySet()) {
                added += Math.max(0, times(sub.alias(), column.getKey()) - 1) * (column.getValue() - 1);
            }
            SqlSelect held = once && mayUnpivot && added >= LEVEL ? besideOne(level.query(), sub.alias()) : null;
            if (held != null) {
                return new Source(new SqlSource.Unpivot(held, ONE, "__o", "__c", sub.alias()), Map.of(), level.added());
            }
            return new Source(level.query() == sub.inner() ? sub
                    : new SqlSource.Subselect(level.query(), sub.alias(), sub.frameName()),
                    Map.of(sub.alias(), level.sizes()), Math.min(MOST, level.added() + added));
        }

        /** A union's column is as large as its branches' together, by position, under the first branch's name. */
        private Level union(SqlUnion u) {
            List<SqlQuery> branches = new ArrayList<>();
            Map<String, Long> sizes = new LinkedHashMap<>();
            long added = 0;
            for (SqlQuery b : u.branches()) {
                Level level = query(b);
                Iterator<Long> next = level.sizes().values().iterator();
                sizes.replaceAll((name, n) -> next.hasNext() ? Math.min(MOST, n + next.next()) : n);
                if (branches.isEmpty()) {
                    sizes.putAll(level.sizes());
                }
                branches.add(level.query());
                added += level.added();
            }
            return new Level(new SqlUnion(branches, u.all(), u.outputs()), sizes, added);
        }

        /** A common table expression read once is written into its reader as a subquery is; one read more is not. */
        private Level with(SqlWith w) {
            Map<String, Integer> read = cteReads(w);
            Map<String, Map<String, Long>> sizes = new HashMap<>(ctes);
            List<SqlWith.Cte> written = new ArrayList<>();
            long added = 0;
            for (SqlWith.Cte c : w.ctes()) {
                Level level = new Walk(once, reads, sizes).query(c.query());
                written.add(new SqlWith.Cte(c.name(), level.query(), c.materialized()));
                sizes.put(c.name(), read.getOrDefault(c.name(), 0) > 1 ? Map.of() : level.sizes());
                added += level.added();
            }
            Level body = new Walk(once, reads, sizes).query(w.body());
            return new Level(w.with(written, body.query()), body.sizes(), added + body.added());
        }

        /** The columns of {@code level} that are read, the constant before them; null where it is left as it is. */
        private @Nullable SqlSelect besideOne(SqlQuery level, String alias) {
            List<SqlSelect.Projection> ps = new ArrayList<>();
            ps.add(new SqlSelect.Projection(new SqlExpr.IntLit(1), ONE.name(), ONE));
            if (level instanceof SqlSelect s) {
                if (!listed(s) || !s.orderBy().isEmpty()) {
                    return null;
                }
                s.projections().stream().filter(p -> s.distinct() || read(alias, p.outputName())).forEach(ps::add);
                return s.withProjections(ps);
            }
            if (!level.outputs().stream().allMatch(c -> read(alias, c.name()))) {
                return null;
            }
            ps.add(new SqlSelect.Projection(new SqlExpr.Star(alias), null, null));
            return SqlSelect.starOf(new SqlSource.Subselect(level, alias, null)).withProjections(ps);
        }

        private int times(String alias, String key) {
            return reads.getOrDefault(alias, Map.of()).getOrDefault(key, 0);
        }

        /** Whether anything reads {@code column} of {@code alias}: an unqualified read may be its. */
        private boolean read(String alias, @Nullable String column) {
            return column != null && times(alias, key(column)) + times("", key(column)) > 0;
        }
    }

    private static Map<String, Map<String, Integer>> readsIn(SqlSelect block) {
        Map<String, Map<String, Integer>> reads = new HashMap<>();
        new SqlRewriter() {
            @Override
            protected SqlExpr expr(SqlExpr e) {
                if (e instanceof SqlExpr.Column c) {
                    reads.computeIfAbsent(c.table() == null ? "" : c.table(), a -> new HashMap<>())
                            .merge(key(c.name()), 1, Integer::sum);
                }
                return e;
            }
        }.rewrite(block);
        return reads;
    }

    private static Map<String, Integer> cteReads(SqlQuery q) {
        Map<String, Integer> reads = new HashMap<>();
        new SqlRewriter() {
            @Override
            protected SqlSource source(SqlSource s) {
                if (s instanceof SqlSource.Cte c) {
                    reads.merge(c.name(), 1, Integer::sum);
                }
                return s;
            }
        }.rewrite(q);
        return reads;
    }

    /** A column's name whatever its case: a level may label a store's name as the database folds it. */
    private static String key(String name) {
        return name.toUpperCase(Locale.ROOT);
    }

    /** Whether {@code s} lists its columns: none of them a star. */
    private static boolean listed(SqlSelect s) {
        return !s.projections().isEmpty() && s.projections().stream().noneMatch(
                p -> p.expr() instanceof SqlExpr.Star || p.expr() instanceof SqlExpr.StarExcept);
    }

    /** {@code e}'s nodes, each column it reads as large as what the database writes there. */
    private static long size(SqlExpr e, Map<String, Map<String, Long>> sizes) {
        if (e instanceof SqlExpr.Column c) {
            return c.table() == null ? 1 : sizes.getOrDefault(c.table(), Map.of()).getOrDefault(key(c.name()), 1L);
        }
        long n = 1;
        for (SqlExpr child : e.children()) {
            n += size(child, sizes);
        }
        return Math.min(MOST, n);
    }
}
