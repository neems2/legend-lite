package com.legend.lowering;

import com.legend.error.NotImplementedException;
import com.legend.sql.Conditions;
import com.legend.sql.OuterReads;
import com.legend.sql.SqlAgg;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;
import com.legend.sql.SqlQuery;
import com.legend.sql.SqlRewriter;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlType;
import com.legend.sql.TypeFact;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Keeps an aggregate its select's own. A database gives an aggregate to the innermost query one of whose columns its
 *  argument reads, itself or through a query inside it: one that reads the rows around its select and none of the
 *  select's own is worked out over the rows around, one value for all of them. Where the select's own condition says
 *  a column it reads of the rows around equals one of the select's own, the select's own is written in its place;
 *  where none does, the aggregate is refused. Only whole numbers of one type are tied: equal text may be two
 *  spellings, where a database compares it without case. Around grouped rows it is the group's own aggregate, read
 *  where a lookup needs it, and is left as it is. */
final class OwnAggregates extends SqlRewriter {

    /** A column by the source it is read of and its name. */
    private record Read(String table, String name) {}

    /** The selects around the one walked, the nearest first. */
    private final Deque<SqlSelect> around = new ArrayDeque<>();

    private OwnAggregates() {
    }

    static SqlQuery checked(SqlQuery q) {
        return new OwnAggregates().rewrite(q);
    }

    @Override
    protected SqlSelect enter(SqlSelect s) {
        around.push(s);
        return s;
    }

    @Override
    protected SqlQuery select(SqlSelect s) {
        around.pop();
        Set<String> own = OuterReads.aliases(s.from());
        List<SqlSelect.Projection> projections = new ArrayList<>();
        boolean same = true;
        for (SqlSelect.Projection p : s.projections()) {
            SqlExpr e = own(p.expr(), s, own);
            same &= e == p.expr();
            projections.add(e == p.expr() ? p : new SqlSelect.Projection(e, p.alias(), p.out()));
        }
        SqlExpr having = s.having() == null ? null : own(s.having(), s, own);
        same &= having == s.having();
        List<SqlSelect.SortKey> orderBy = new ArrayList<>();
        for (SqlSelect.SortKey k : s.orderBy()) {
            SqlExpr e = own(k.expr(), s, own);
            same &= e == k.expr();
            orderBy.add(e == k.expr() ? k : new SqlSelect.SortKey(e, k.ascending(), k.nullOrder(), k.outputName()));
        }
        return same ? s : new SqlSelect(projections, s.distinct(), s.from(), s.where(), s.groupBy(), having,
                s.qualify(), orderBy, s.limit(), s.offset(), s.outputs());
    }

    /** {@code e}, a term of {@code s}, with each aggregate in it the select's own. */
    private SqlExpr own(SqlExpr e, SqlSelect s, Set<String> own) {
        if (e instanceof SqlExpr.ScalarSubquery || e instanceof SqlExpr.Exists || e instanceof SqlExpr.InSubquery
                || e instanceof SqlExpr.Quantified || e instanceof SqlExpr.WindowCall) {
            // a select of its own, or worked out over the rows the select gives
            return e;
        }
        if (e instanceof SqlAgg.Reducer || e instanceof SqlExpr.OrderedListAgg || e instanceof SqlExpr.JsonArrayAgg) {
            Set<String> reads = OuterReads.of(e);
            if (reads.isEmpty() || reads.contains(OuterReads.UNNAMED) || !Collections.disjoint(reads, own)
                    || ofAGroup(reads)) {
                return e;
            }
            Tied tied = new Tied(ties(s, own));
            SqlExpr of = tied.in(e);
            if (of == e || tied.hidden) {
                throw new NotImplementedException("a question about the values of a list that read the row the list is"
                        + " of and nothing of the list's own is not supported yet");
            }
            return of;
        }
        return e.mapChildren(c -> own(c, s, own));
    }

    /** The columns of the rows around {@code s} that its own condition says are equal to one of its {@code own}, each
     *  with that one. */
    private static Map<Read, SqlExpr.Column> ties(SqlSelect s, Set<String> own) {
        Map<Read, SqlExpr.Column> ties = new LinkedHashMap<>();
        for (SqlExpr part : Conditions.conjuncts(s.where())) {
            if (part instanceof SqlExpr.Call c && c.fn() == SqlFn.EQUAL && c.args().size() == 2
                    && Conditions.ungrouped(c.args().get(0)) instanceof SqlExpr.Column a
                    && Conditions.ungrouped(c.args().get(1)) instanceof SqlExpr.Column b
                    && a.table() != null && b.table() != null && own.contains(a.table()) != own.contains(b.table())
                    && sameWholeNumbers(a, b)) {
                SqlExpr.Column outer = own.contains(a.table()) ? b : a;
                ties.putIfAbsent(new Read(java.util.Objects.requireNonNull(outer.table()), outer.name()),
                        outer == a ? b : a);
            }
        }
        return ties;
    }

    private static boolean sameWholeNumbers(SqlExpr.Column a, SqlExpr.Column b) {
        return a.type() instanceof TypeFact.Typed x && b.type() instanceof TypeFact.Typed y
                && x.type().equals(y.type()) && (x.type() == SqlType.Scalar.INTEGER
                        || x.type() == SqlType.Scalar.BIGINT || x.type() == SqlType.Scalar.HUGEINT);
    }

    /** Writes each tied column of the rows around as the select's own column it equals, at any depth. */
    private static final class Tied extends SqlRewriter {

        private final Map<Read, SqlExpr.Column> ties;
        private final Set<String> names = new HashSet<>();
        /** Whether a query inside names a source as one of the tied columns' is named. */
        private boolean hidden;

        Tied(Map<Read, SqlExpr.Column> ties) {
            this.ties = ties;
            ties.forEach((outer, own) -> {
                names.add(outer.table());
                if (own.table() != null) {
                    names.add(own.table());
                }
            });
        }

        SqlExpr in(SqlExpr e) {
            return ties.isEmpty() ? e : rewriteExpr(e);
        }

        @Override
        protected SqlSelect enter(SqlSelect s) {
            hidden |= !Collections.disjoint(names, OuterReads.aliases(s.from()));
            return s;
        }

        @Override
        protected SqlExpr expr(SqlExpr e) {
            return e instanceof SqlExpr.Column c && c.table() != null
                    && ties.get(new Read(c.table(), c.name())) instanceof SqlExpr.Column own ? own : e;
        }
    }

    /** Whether the nearest select around that gives one of {@code reads} is grouped. */
    private boolean ofAGroup(Set<String> reads) {
        for (SqlSelect s : around) {
            if (!Collections.disjoint(reads, OuterReads.aliases(s.from()))) {
                return !s.groupBy().isEmpty();
            }
        }
        return false;
    }
}
