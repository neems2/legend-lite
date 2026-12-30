package com.legend.lowering;

import com.legend.base.Nullable;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;
import com.legend.sql.SqlQuery;
import java.util.ArrayList;
import java.util.List;

/**
 * An AND or an OR read as a value, written so that no side is worked out once the sides before it have decided it.
 *
 * <p>Pure reads the sides in order and stops at the one that decides. A database does so only where the AND or the OR
 * is a test (a filter's, a join's, a CASE's WHEN); as a value (a column, an argument, under a NOT, a lambda's body) it
 * may work out every side, so a side that can raise raises for a row an earlier side had refused. SQL promises an
 * order in one place, a CASE's tests: such an AND or OR is written as one. Where no later side can raise it stays as
 * it is.
 */
final class SidesInOrder {

    private SidesInOrder() {
    }

    static SqlQuery of(SqlQuery q) {
        return LetBinding.map(q, SidesInOrder::value, SidesInOrder::test);
    }

    /** {@code e}, a value: null where its children are walked as values. */
    private static @Nullable SqlExpr value(SqlExpr e) {
        return switch (e) {
            case SqlExpr.Call c when c.fn() == SqlFn.AND || c.fn() == SqlFn.OR ->
                    inOrder(c, c.args().stream().map(a -> LetBinding.mapExpr(a, SidesInOrder::value)).toList());
            case SqlExpr.Case c -> {
                List<SqlExpr.Case.When> whens = c.whens().stream().map(w -> new SqlExpr.Case.When(test(w.condition()),
                        LetBinding.mapExpr(w.then(), SidesInOrder::value))).toList();
                yield new SqlExpr.Case(whens, c.otherwise() == null ? null
                        : LetBinding.mapExpr(c.otherwise(), SidesInOrder::value), c.reason());
            }
            case SqlExpr.ScalarSubquery s -> new SqlExpr.ScalarSubquery(of(s.subquery()), s.type());
            case SqlExpr.Exists x -> new SqlExpr.Exists(of(x.subquery()), x.type());
            case SqlExpr.InSubquery i -> new SqlExpr.InSubquery(LetBinding.mapExpr(i.value(), SidesInOrder::value),
                    of(i.subquery()), i.type());
            case SqlExpr.Quantified q -> new SqlExpr.Quantified(LetBinding.mapExpr(q.value(), SidesInOrder::value),
                    q.comparison(), q.quantifier(), of(q.subquery()), q.type());
            default -> null;
        };
    }

    /** {@code e}, a test: its AND's and its OR's sides are tests too, and anything else in it is a value. */
    private static SqlExpr test(SqlExpr e) {
        if (e instanceof SqlExpr.Call c && (c.fn() == SqlFn.AND || c.fn() == SqlFn.OR)) {
            List<SqlExpr> sides = c.args().stream().map(SidesInOrder::test).toList();
            return sides.equals(c.args()) ? c : new SqlExpr.Call(c.fn(), sides);
        }
        return LetBinding.mapExpr(e, SidesInOrder::value);
    }

    /** {@code c}, an AND or an OR of {@code sides}, with each run of sides before one that can raise as the test of a
     *  CASE around the rest. */
    private static SqlExpr inOrder(SqlExpr.Call c, List<SqlExpr> sides) {
        SqlFn fn = c.fn();
        int last = sides.size() - 1;
        while (last > 0 && !LetBinding.canRaise(sides.get(last))) {
            last--;
        }
        if (last == 0) {
            return sides.equals(c.args()) ? c : new SqlExpr.Call(fn, sides);
        }
        SqlExpr rest = join(fn, sides.subList(last, sides.size()));
        int i = last - 1;
        while (i >= 0) {
            int from = i;
            while (from > 0 && !LetBinding.canRaise(sides.get(from)) && !LetBinding.canRaise(sides.get(from - 1))) {
                from--;
            }
            SqlExpr guard = join(fn, sides.subList(from, i + 1));
            rest = neverNull(guard) ? decided(fn, guard, rest) : new SqlExpr.Case(List.of(new SqlExpr.Case.When(
                    fn == SqlFn.AND ? SqlExpr.Call.of(SqlFn.NOT, guard) : guard, new SqlExpr.BoolLit(fn == SqlFn.OR))),
                    join(fn, List.of(guard, rest)), SqlExpr.Reason.OPERATOR);
            i = from - 1;
        }
        return rest;
    }

    /** {@code guard}, which is never NULL, read once: the rest where it does not decide. */
    private static SqlExpr decided(SqlFn fn, SqlExpr guard, SqlExpr rest) {
        return fn == SqlFn.AND
                ? new SqlExpr.Case(List.of(new SqlExpr.Case.When(guard, rest)), new SqlExpr.BoolLit(false),
                        SqlExpr.Reason.OPERATOR)
                : new SqlExpr.Case(List.of(new SqlExpr.Case.When(guard, new SqlExpr.BoolLit(true))), rest,
                        SqlExpr.Reason.OPERATOR);
    }

    /** Whether {@code e} is TRUE or FALSE on every row by its own form: a test of a NULL, and an AND, an OR or a NOT
     *  of such tests. */
    private static boolean neverNull(SqlExpr e) {
        return switch (e) {
            case SqlExpr.Group g -> neverNull(g.inner());
            case SqlExpr.BoolLit b -> true;
            case SqlExpr.Call c when c.fn() == SqlFn.IS_NULL || c.fn() == SqlFn.IS_NOT_NULL
                    || c.fn() == SqlFn.IS_DISTINCT_FROM -> true;
            case SqlExpr.Call c when c.fn() == SqlFn.AND || c.fn() == SqlFn.OR || c.fn() == SqlFn.NOT ->
                    c.args().stream().allMatch(SidesInOrder::neverNull);
            default -> false;
        };
    }

    private static SqlExpr join(SqlFn fn, List<SqlExpr> sides) {
        if (sides.size() == 1) {
            return sides.get(0);
        }
        List<SqlExpr> flat = new ArrayList<>();
        for (SqlExpr s : sides) {
            if (s instanceof SqlExpr.Call c && c.fn() == fn) {
                flat.addAll(c.args());
            } else {
                flat.add(s);
            }
        }
        return new SqlExpr.Call(fn, flat);
    }
}
