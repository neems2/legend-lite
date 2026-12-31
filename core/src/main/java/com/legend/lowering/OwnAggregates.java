package com.legend.lowering;

import com.legend.error.NotImplementedException;
import com.legend.sql.OuterReads;
import com.legend.sql.SqlAgg;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlQuery;
import com.legend.sql.SqlRewriter;
import com.legend.sql.SqlSelect;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

/** Refuses an aggregate whose argument reads, itself and not through a query inside it, the rows around its select and
 *  none of the select's own, where those rows are not grouped: a database works such a one out over the rows around
 *  it, one value for all of them, and not over the rows it stands among. Around grouped rows it is the group's own
 *  aggregate, read where a lookup needs it. */
final class OwnAggregates extends SqlRewriter {

    /** The selects around the one walked, the nearest first. */
    private final Deque<SqlSelect> around = new ArrayDeque<>();

    private OwnAggregates() {
    }

    static SqlQuery checked(SqlQuery q) {
        new OwnAggregates().rewrite(q);
        return q;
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
        s.projections().forEach(p -> check(p.expr(), own));
        if (s.having() != null) {
            check(s.having(), own);
        }
        s.orderBy().forEach(k -> check(k.expr(), own));
        return s;
    }

    private void check(SqlExpr e, Set<String> own) {
        if (e instanceof SqlExpr.ScalarSubquery || e instanceof SqlExpr.Exists || e instanceof SqlExpr.InSubquery
                || e instanceof SqlExpr.Quantified || e instanceof SqlExpr.WindowCall) {
            // a select of its own, or worked out over the rows the select gives
            return;
        }
        if (e instanceof SqlAgg.Reducer || e instanceof SqlExpr.OrderedListAgg || e instanceof SqlExpr.JsonArrayAgg) {
            Set<String> reads = new LinkedHashSet<>();
            e.children().forEach(c -> itself(c, Set.of(), reads));
            if (!reads.isEmpty() && !reads.contains(OuterReads.UNNAMED) && Collections.disjoint(reads, own)
                    && !ofAGroup(reads)) {
                throw new NotImplementedException("a question about the values of a list that read the row the list is"
                        + " of and nothing of the list's own is not supported yet");
            }
            return;
        }
        e.children().forEach(c -> check(c, own));
    }

    /** Adds to {@code reads} the sources {@code e} reads itself, not through a query inside it; {@code named}: the
     *  parameters of the lambdas around it. */
    private static void itself(SqlExpr e, Set<String> named, Set<String> reads) {
        if (e instanceof SqlExpr.Column c) {
            if (c.table() != null) {
                reads.add(c.table());
            } else if (!named.contains(c.name())) {
                reads.add(OuterReads.UNNAMED);
            }
        } else if (e instanceof SqlExpr.Star s) {
            if (s.table() != null) {
                reads.add(s.table());
            }
        } else if (e instanceof SqlExpr.StarExcept s) {
            if (s.table() != null) {
                reads.add(s.table());
            }
        } else if (e instanceof SqlExpr.Lambda l) {
            Set<String> inside = new HashSet<>(named);
            inside.addAll(l.params());
            itself(l.body(), inside, reads);
        } else {
            // a query inside has no children here: what it reads is its own to answer for
            e.children().forEach(c -> itself(c, named, reads));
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
