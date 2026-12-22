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
 * half a minute). It writes no column through an UNPIVOT. So in a statement of {@link #STATEMENT} nodes or more once
 * written out, a level that adds {@link #ADDED} or more carries a constant beside its columns, and the constant alone
 * is unpivoted: each row once, every other column as it is.
 *
 * <p>A smaller statement is left as it is: an UNPIVOT also stops a filter the database derives from a join, which then
 * reads the whole table. A level computed once computes what it holds, so it holds only columns that are read: one that
 * nobody reads was never computed, and could raise. Left as they are: a level whose rows are in an order, which an
 * UNPIVOT need not keep; one read by a star, which would read the constant; an expression's subquery and a lateral
 * join's right side, which a correlated read cannot enter through an UNPIVOT; and an as-of join's right side itself, on
 * which Snowflake fails.
 */
final class LevelsComputedOnce extends SqlRewriter {

    /** The nodes from which a statement's levels are computed once: a smaller one compiles no faster for it. */
    private static final int STATEMENT = 500;

    /** The nodes from which a level is computed once, of those it adds by being written into its reader:
     *  {@code (reads - 1) * (size - 1)} over its columns, as the lowering's fold bounds its own (Fold.Budget). */
    private static final int ADDED = 100;

    /** Past any size that matters: a chain of levels left as they are doubles at each one. */
    private static final long MOST = 1L << 40;

    private static final OutputCol ONE = new OutputCol("__d", SqlType.Scalar.BIGINT, false);

    @Override
    public SqlQuery rewriteRoot(SqlQuery q) {
        Walk asItIs = new Walk(false);
        asItIs.statement(q);
        return asItIs.nodes < STATEMENT ? q : new Walk(true).statement(q);
    }

    /** A query as it is written, and its columns' sizes with every level below written into them. */
    private record Level(SqlQuery query, Map<String, Long> sizes) {
    }

    /** How often each column is read, by its source's alias, anywhere in one query block ({@link QueryBlocks}). */
    private record Reads(Map<String, Map<String, Integer>> byAlias) {

        static Reads in(SqlSelect block) {
            Map<String, Map<String, Integer>> byAlias = new HashMap<>();
            new SqlRewriter() {
                @Override
                protected SqlExpr expr(SqlExpr e) {
                    if (e instanceof SqlExpr.Column c) {
                        byAlias.computeIfAbsent(c.table() == null ? "" : c.table(), a -> new HashMap<>())
                                .merge(key(c.name()), 1, Integer::sum);
                    }
                    return e;
                }
            }.rewrite(block);
            return new Reads(byAlias);
        }

        int of(String alias, String column) {
            return byAlias.getOrDefault(alias, Map.of()).getOrDefault(column, 0);
        }

        /** Whether anything reads {@code column} of {@code alias}: an unqualified read may be its. */
        boolean any(String alias, @Nullable String column) {
            return column != null && of(alias, key(column)) + of("", key(column)) > 0;
        }
    }

    /** A column's name whatever its case: a level may label a store's name as the database folds it. */
    private static String key(String name) {
        return name.toUpperCase(Locale.ROOT);
    }

    /** One walk of a statement, counting its nodes once written out; its levels computed {@code once} or as they
     *  are. */
    private static final class Walk {
        private final boolean once;
        private long nodes;

        Walk(boolean once) {
            this.once = once;
        }

        SqlQuery statement(SqlQuery q) {
            Level whole = query(q, null, Map.of());
            count(whole);
            return whole.query();
        }

        private void count(Level level) {
            level.sizes().values().forEach(n -> nodes += n);
        }

        /** {@code reads} its block's, null where {@code q} is no block's part yet. */
        private Level query(SqlQuery q, @Nullable Reads reads, Map<String, Map<String, Long>> ctes) {
            return switch (q) {
                case SqlSelect s -> select(s, reads == null ? Reads.in(s) : reads, ctes);
                case SqlUnion u -> union(u, reads, ctes);
                case SqlWith w -> with(w, reads, ctes);
            };
        }

        private Level select(SqlSelect s, Reads reads, Map<String, Map<String, Long>> ctes) {
            boolean star = !listed(s);
            Map<String, Map<String, Long>> sources = new LinkedHashMap<>();
            SqlSource from = source(s.from(), !star, reads, sources, ctes);
            Map<String, Long> sizes = new LinkedHashMap<>();
            if (star) {
                sources.values().forEach(sizes::putAll);
            }
            for (SqlSelect.Projection p : s.projections()) {
                String name = p.outputName();
                if (name != null) {
                    sizes.put(key(name), size(p.expr(), sources));
                }
            }
            nodes += size(s.where(), sources) + size(s.having(), sources) + size(s.qualify(), sources);
            s.groupBy().forEach(e -> nodes += size(e, sources));
            s.orderBy().forEach(k -> nodes += size(k.expr(), sources));
            return new Level(from == s.from() ? s : s.withFrom(from), sizes);
        }

        /** {@code src} with its levels written, {@code sources} filled with what is left to write into its reader. */
        private SqlSource source(SqlSource src, boolean mayUnpivot, Reads reads,
                Map<String, Map<String, Long>> sources, Map<String, Map<String, Long>> ctes) {
            if (src instanceof SqlSource.Join j) {
                boolean lateral = j.kind() == SqlSource.Join.Kind.CROSS_LATERAL
                        || j.kind() == SqlSource.Join.Kind.LEFT_LATERAL;
                SqlSource left = source(j.left(), mayUnpivot, reads, sources, ctes);
                SqlSource right = lateral ? j.right() : source(j.right(),
                        mayUnpivot && j.kind() != SqlSource.Join.Kind.ASOF_LEFT, reads, sources, ctes);
                nodes += size(j.on(), sources);
                return left == j.left() && right == j.right() ? j : new SqlSource.Join(left, right, j.kind(), j.on());
            }
            if (src instanceof SqlSource.Cte c) {
                sources.put(c.alias(), ctes.getOrDefault(c.name(), Map.of()));
                return c;
            }
            if (!(src instanceof SqlSource.Subselect sub) || ExplosionMarkers.isMarker(sub.inner())) {
                return src;
            }
            Level level = query(sub.inner(), reads, ctes);
            SqlSelect held = once && mayUnpivot && added(level, sub.alias(), reads) >= ADDED
                    ? besideOne(level.query(), sub.alias(), reads) : null;
            if (held != null) {
                return new SqlSource.Unpivot(held, ONE, "__o", "__c", sub.alias());
            }
            sources.put(sub.alias(), level.sizes());
            return level.query() == sub.inner() ? sub
                    : new SqlSource.Subselect(level.query(), sub.alias(), sub.frameName());
        }

        /** A union's column is as many nodes as its branches' together, by position, under the first branch's name. */
        private Level union(SqlUnion u, @Nullable Reads reads, Map<String, Map<String, Long>> ctes) {
            List<SqlQuery> branches = new ArrayList<>();
            Map<String, Long> sizes = new LinkedHashMap<>();
            for (SqlQuery b : u.branches()) {
                Level level = query(b, reads, ctes);
                branches.add(level.query());
                if (branches.size() == 1) {
                    sizes.putAll(level.sizes());
                } else {
                    Iterator<Long> next = level.sizes().values().iterator();
                    sizes.replaceAll((name, n) -> next.hasNext() ? Math.min(MOST, n + next.next()) : n);
                }
            }
            return new Level(new SqlUnion(branches, u.all(), u.outputs()), sizes);
        }

        /** A common table expression read once is written into its reader as a subquery is; one read more is not. */
        private Level with(SqlWith w, @Nullable Reads reads, Map<String, Map<String, Long>> outer) {
            Map<String, Integer> read = cteReads(w);
            Map<String, Map<String, Long>> sizes = new HashMap<>(outer);
            List<SqlWith.Cte> ctes = new ArrayList<>();
            for (SqlWith.Cte c : w.ctes()) {
                Level level = query(c.query(), reads, sizes);
                ctes.add(new SqlWith.Cte(c.name(), level.query(), c.materialized()));
                boolean many = read.getOrDefault(c.name(), 0) > 1;
                if (many) {
                    count(level);
                }
                sizes.put(c.name(), many ? Map.of() : level.sizes());
            }
            Level body = query(w.body(), reads, sizes);
            return new Level(w.with(ctes, body.query()), body.sizes());
        }
    }

    /** The nodes {@code level} adds by being written into its reader. */
    private static long added(Level level, String alias, Reads reads) {
        long added = 0;
        for (Map.Entry<String, Long> column : level.sizes().entrySet()) {
            added += Math.max(0, reads.of(alias, column.getKey()) - 1) * (column.getValue() - 1);
        }
        return added;
    }

    /** The columns of {@code level} that are read, the constant before them; null where it is left as it is. */
    private static @Nullable SqlSelect besideOne(SqlQuery level, String alias, Reads reads) {
        List<SqlSelect.Projection> ps = new ArrayList<>();
        ps.add(new SqlSelect.Projection(new SqlExpr.IntLit(1), ONE.name(), ONE));
        if (level instanceof SqlSelect s) {
            if (!listed(s) || !s.orderBy().isEmpty()) {
                return null;
            }
            s.projections().stream().filter(p -> s.distinct() || reads.any(alias, p.outputName())).forEach(ps::add);
            return s.withProjections(ps);
        }
        if (!level.outputs().stream().allMatch(c -> reads.any(alias, c.name()))) {
            return null;
        }
        ps.add(new SqlSelect.Projection(new SqlExpr.Star(alias), null, null));
        return SqlSelect.starOf(new SqlSource.Subselect(level, alias, null)).withProjections(ps);
    }

    /** Whether {@code s} lists its columns: none of them a star. */
    private static boolean listed(SqlSelect s) {
        return !s.projections().isEmpty() && s.projections().stream().noneMatch(
                p -> p.expr() instanceof SqlExpr.Star || p.expr() instanceof SqlExpr.StarExcept);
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

    /** {@code e}'s nodes, each column it reads counted as what the database writes there. */
    private static long size(@Nullable SqlExpr e, Map<String, Map<String, Long>> sources) {
        if (e == null) {
            return 0;
        }
        if (e instanceof SqlExpr.Column c) {
            return sources.getOrDefault(c.table(), Map.of()).getOrDefault(key(c.name()), 1L);
        }
        long n = 1;
        for (SqlExpr child : e.children()) {
            n += size(child, sources);
        }
        return Math.min(MOST, n);
    }
}
