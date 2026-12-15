// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import com.legend.sql.SqlAgg;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;
import com.legend.sql.SqlQuery;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlSource;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A count of rows a declared key makes one is 1 ({@link KeyedCounts}, the time model's D2): each rule that carries a
 * key -- a WHERE fixing a key's column, plain columns, a join on the other side's key, a GROUP BY -- and each place it
 * must not reach.
 */
class KeyedCountsTest {

    /** prices read as t0, keyed (symbol, date). */
    private static final Map<String, List<String>> KEYS = Map.of("t0", List.of("symbol", "date"), "t9",
            List.of("symbol", "date"));

    private static SqlExpr col(String table, String name) {
        return SqlExpr.Column.derived(table, name);
    }

    private static SqlSource.Table prices(String alias) {
        return new SqlSource.Table("prices", alias, List.of(), false, Map.of(), com.legend.sql.NameQuoting.BARE);
    }

    private static SqlExpr count(SqlExpr... partition) {
        return new SqlExpr.WindowCall(new SqlAgg.Reducer(SqlAgg.Fn.COUNT, List.of(), false, List.of()),
                List.of(partition), List.of(), null);
    }

    private static SqlSelect select(SqlSource from, SqlExpr where, SqlExpr... projections) {
        List<SqlSelect.Projection> ps = new java.util.ArrayList<>();
        for (int i = 0; i < projections.length; i++) {
            ps.add(new SqlSelect.Projection(projections[i], "c" + i, null));
        }
        return SqlSelect.starOf(from).withProjections(ps).withWhere(where);
    }

    /** Whether the select's last projection was folded to the literal 1. */
    private static boolean folded(SqlQuery q) {
        SqlSelect s = (SqlSelect) KeyedCounts.fold(q, KEYS);
        return s.projections().get(s.projections().size() - 1).expr() instanceof SqlExpr.IntLit one
                && one.value() == 1;
    }

    private static SqlExpr ko(String table) {
        return SqlExpr.Call.of(SqlFn.EQUAL, col(table, "symbol"), new SqlExpr.StringLit("KO"));
    }

    @Test
    void aCheckOfACountTheKeyMadeOneIsDecided() {
        // the library's check reads its count by name one level up, CASE WHEN t6.c1 > 1 THEN <raise> ELSE TRUE END:
        // once the count below is the literal 1 the check can never raise, and it is TRUE (deadChecks; of the
        // documents' 246 library checks, 149 were such, 2026-12-12)
        SqlExpr raise = SqlExpr.Call.of(SqlFn.ERROR, new SqlExpr.RaiseText(com.legend.sql.RaiseKind.DIVIDE_BY_ZERO,
                List.of()));
        java.util.function.Function<SqlSelect, SqlSelect> checked = inner -> {
            SqlExpr check = new SqlExpr.Case(List.of(new SqlExpr.Case.When(SqlExpr.Call.of(SqlFn.GREATER,
                    col("t6", "c1"), new SqlExpr.IntLit(1)), raise)), new SqlExpr.BoolLit(true),
                    SqlExpr.Reason.OPERATOR);
            return select(new SqlSource.Subselect(inner, "t6", null), null, col("t6", "c0"), check);
        };
        SqlSelect keyed = (SqlSelect) KeyedCounts.fold(checked.apply(select(prices("t0"), null, col("t0", "date"),
                count(col("t0", "symbol"), col("t0", "date")))), KEYS);
        assertEquals(new SqlExpr.BoolLit(true), keyed.projections().get(1).expr());
        // a count no key makes one keeps its check
        SqlSelect unkeyed = (SqlSelect) KeyedCounts.fold(checked.apply(select(prices("t0"), null,
                col("t0", "date"), count(col("t0", "date")))), KEYS);
        assertEquals(true, unkeyed.projections().get(1).expr() instanceof SqlExpr.Case, unkeyed.toString());
        // the check of two lines meeting, both counts present and above 1: FALSE where one of them is 1
        SqlExpr meet = SqlExpr.Call.of(SqlFn.AND, SqlExpr.Call.of(SqlFn.AND, SqlExpr.Call.of(SqlFn.IS_NOT_NULL,
                col("t6", "c1")), SqlExpr.Call.of(SqlFn.IS_NOT_NULL, col("t6", "c0"))), SqlExpr.Call.of(SqlFn.AND,
                SqlExpr.Call.of(SqlFn.GREATER, col("t6", "c1"), new SqlExpr.IntLit(1)),
                SqlExpr.Call.of(SqlFn.GREATER, col("t6", "c0"), new SqlExpr.IntLit(1))));
        SqlSelect inner = select(prices("t0"), null, col("t0", "date"), count(col("t0", "symbol"), col("t0", "date")));
        SqlSelect meeting = (SqlSelect) KeyedCounts.fold(select(new SqlSource.Subselect(inner, "t6", null), null,
                col("t6", "c0"), new SqlExpr.Case(List.of(new SqlExpr.Case.When(meet, raise)), new SqlExpr.BoolLit(true),
                        SqlExpr.Reason.OPERATOR)), KEYS);
        assertEquals(new SqlExpr.BoolLit(true), meeting.projections().get(1).expr());
        // a column defined as 1 below, read through the NULL side of an outer join, is NULL on an unmatched row: a
        // WHEN it would make TRUE stays (TRUE would take the arm where NULL did not; the audit of #271), one it makes
        // FALSE is dropped (FALSE is not taken, as NULL is not)
        SqlSelect constant = select(prices("t1"), null, col("t1", "symbol"), new SqlExpr.IntLit(1));
        SqlSource joined = new SqlSource.Join(new SqlSource.Subselect(inner, "t6", null),
                new SqlSource.Subselect(constant, "r", null), SqlSource.Join.Kind.LEFT,
                SqlExpr.Call.of(SqlFn.EQUAL, col("t6", "c0"), col("r", "c0")));
        SqlExpr matched = new SqlExpr.Case(List.of(new SqlExpr.Case.When(SqlExpr.Call.of(SqlFn.GREATER_EQUAL,
                col("r", "c1"), new SqlExpr.IntLit(1)), new SqlExpr.BoolLit(true))), new SqlExpr.BoolLit(false),
                SqlExpr.Reason.OPERATOR);
        SqlExpr padCheck = new SqlExpr.Case(List.of(new SqlExpr.Case.When(SqlExpr.Call.of(SqlFn.GREATER,
                col("r", "c1"), new SqlExpr.IntLit(1)), raise)), new SqlExpr.BoolLit(true), SqlExpr.Reason.OPERATOR);
        SqlSelect padded = (SqlSelect) KeyedCounts.fold(select(joined, null, col("t6", "c1"), matched, padCheck),
                KEYS);
        assertEquals(matched, padded.projections().get(1).expr(), padded.toString());
        assertEquals(new SqlExpr.BoolLit(true), padded.projections().get(2).expr(), padded.toString());
    }

    @Test
    void aCheckOfAKeyedCountInAQualifyIsNoClause() {
        // the #TS check once a line (the plan's C2): QUALIFY CASE WHEN COUNT(*) OVER (PARTITION BY symbol, date) > 1
        // THEN <raise> ELSE TRUE END over prices keyed (symbol, date): the count is 1, the check TRUE, the QUALIFY gone
        SqlExpr raise = SqlExpr.Call.of(SqlFn.ERROR, new SqlExpr.RaiseText(com.legend.sql.RaiseKind.DIVIDE_BY_ZERO,
                List.of()));
        java.util.function.Function<SqlExpr, SqlExpr> check = n -> new SqlExpr.Case(List.of(new SqlExpr.Case.When(
                SqlExpr.Call.of(SqlFn.GREATER, n, new SqlExpr.IntLit(1)), raise)), new SqlExpr.BoolLit(true),
                SqlExpr.Reason.OPERATOR);
        SqlSelect keyed = select(prices("t0"), null, col("t0", "date"))
                .withQualify(check.apply(count(col("t0", "symbol"), col("t0", "date"))));
        assertEquals(null, ((SqlSelect) KeyedCounts.fold(keyed, KEYS)).qualify());
        // a count no key makes one keeps its check
        SqlSelect unkeyed = select(prices("t0"), null, col("t0", "date"))
                .withQualify(check.apply(count(col("t0", "date"))));
        assertEquals(unkeyed.qualify(), ((SqlSelect) KeyedCounts.fold(unkeyed, KEYS)).qualify());
    }

    /** {@code CASE WHEN n > 1 THEN <raise> ELSE TRUE END}: the #TS library's check once a line. */
    private static SqlExpr lineCheck(SqlExpr n) {
        SqlExpr raise = SqlExpr.Call.of(SqlFn.ERROR, new SqlExpr.RaiseText(com.legend.sql.RaiseKind.DIVIDE_BY_ZERO,
                List.of()));
        return new SqlExpr.Case(List.of(new SqlExpr.Case.When(SqlExpr.Call.of(SqlFn.GREATER, n,
                new SqlExpr.IntLit(1)), raise)), new SqlExpr.BoolLit(true), SqlExpr.Reason.OPERATOR);
    }

    /** prices read as t5 (no declared key), its symbol and date as c0 and c1, kept by {@code qualify}; read by a select
     *  as t11 that numbers its rows where {@code shield} (a window no filter above it moves below); and a select over
     *  that as t12 whose QUALIFY checks its rows on c0 and c1 again. */
    private static SqlSelect checkedTwice(SqlExpr qualify, boolean shield) {
        SqlSelect inner = select(prices("t5"), null, col("t5", "symbol"), col("t5", "date")).withQualify(qualify);
        SqlExpr rn = new SqlExpr.WindowCall(new SqlAgg.RankingFn(SqlAgg.Fn.ROW_NUMBER, List.of()), List.of(col("t11", "c0")),
                List.of(SqlSelect.SortKey.asc(col("t11", "c1"))), null);
        SqlSelect middle = shield
                ? select(new SqlSource.Subselect(inner, "t11", null), null, col("t11", "c0"), col("t11", "c1"), rn)
                : select(new SqlSource.Subselect(inner, "t11", null), null, col("t11", "c0"), col("t11", "c1"));
        return select(new SqlSource.Subselect(middle, "t12", null), null, col("t12", "c0"), col("t12", "c1"))
                .withQualify(lineCheck(count(col("t12", "c0"), col("t12", "c1"))));
    }

    @Test
    void aLineCheckedUnderAWindowIsUniqueAbove() {
        // reversion B (the plan's step C5, 2026-12-14): its ramp checks the line, then its answer checks it again over the
        // rows the ramp kept -- a check that can never raise where the first ran on every row. It does where a window
        // above the first shields it from every filter written later (the ramp's row number): the rows it keeps are
        // unique on its columns, the select above counts 1, and its check is decided
        SqlExpr below = lineCheck(count(col("t5", "symbol"), col("t5", "date")));
        SqlSelect out = (SqlSelect) KeyedCounts.fold(checkedTwice(below, true), Map.of());
        assertEquals(null, out.qualify(), out.toString());
        // the check below stays: no check proves itself
        SqlSelect inner = (SqlSelect) ((SqlSource.Subselect) ((SqlSelect) ((SqlSource.Subselect) out.from()).inner())
                .from()).inner();
        assertEquals(below, inner.qualify());
        // the check under a filter, CASE WHEN <check> THEN x ELSE FALSE END: TRUE only where the check is
        SqlExpr ramp = new SqlExpr.Case(List.of(new SqlExpr.Case.When(below, SqlExpr.Call.of(SqlFn.GREATER,
                col("t5", "close"), new SqlExpr.IntLit(252)))), new SqlExpr.BoolLit(false), SqlExpr.Reason.OPERATOR);
        assertEquals(null, ((SqlSelect) KeyedCounts.fold(checkedTwice(ramp, true), Map.of())).qualify());
    }

    @Test
    void aLineCheckNoWindowShieldsProvesNothing() {
        // with no window above it, a database may move a later filter into the check's own and skip the check where that
        // filter is FALSE (DuckDB moved the answer's not-null filter so, and a line of several rows a date answered
        // none where it is refused: TsIslandTest's D8, 2026-12-14): the check above stays
        SqlExpr below = lineCheck(count(col("t5", "symbol"), col("t5", "date")));
        SqlSelect out = (SqlSelect) KeyedCounts.fold(checkedTwice(below, false), Map.of());
        assertEquals(true, out.qualify() != null, out.toString());
    }

    @Test
    void onlyACheckThatKeepsNoTwoRowsMakesThemUnique() {
        // a running count (ORDER BY) counts a row's predecessors, a check that can be TRUE where the count is 2 keeps
        // both rows, and a check over a column the select above does not count by proves nothing of its count
        SqlExpr running = new SqlExpr.WindowCall(new SqlAgg.Reducer(SqlAgg.Fn.COUNT, List.of(), false, List.of()),
                List.of(col("t5", "symbol"), col("t5", "date")), List.of(SqlSelect.SortKey.asc(col("t5", "close"))),
                null);
        SqlExpr lenient = new SqlExpr.Case(List.of(new SqlExpr.Case.When(SqlExpr.Call.of(SqlFn.GREATER,
                count(col("t5", "symbol"), col("t5", "date")), new SqlExpr.IntLit(1)), col("t5", "flag"))),
                new SqlExpr.BoolLit(true), SqlExpr.Reason.OPERATOR);
        SqlExpr byClose = lineCheck(count(col("t5", "symbol"), col("t5", "close")));
        for (SqlExpr q : List.of(lineCheck(running), lenient, byClose)) {
            SqlSelect out = (SqlSelect) KeyedCounts.fold(checkedTwice(q, true), Map.of());
            assertEquals(true, out.qualify() != null, q.toString());
        }
    }

    @Test
    void aValueUnderACheckTheKeyDecidedIsTheValue() {
        // CASE WHEN (CASE WHEN t6.c1 > 1 THEN <raise> ELSE TRUE END) THEN t6.c0 END, the count below made 1 by the key:
        // the check is TRUE, and the CASE over it is its value (the plan's C3, 2026-12-13: interpolate A kept
        // CASE WHEN TRUE THEN v END)
        SqlExpr raise = SqlExpr.Call.of(SqlFn.ERROR, new SqlExpr.RaiseText(com.legend.sql.RaiseKind.DIVIDE_BY_ZERO,
                List.of()));
        SqlExpr check = new SqlExpr.Case(List.of(new SqlExpr.Case.When(SqlExpr.Call.of(SqlFn.GREATER, col("t6", "c1"),
                new SqlExpr.IntLit(1)), raise)), new SqlExpr.BoolLit(true), SqlExpr.Reason.OPERATOR);
        SqlExpr value = new SqlExpr.Case(List.of(new SqlExpr.Case.When(check, col("t6", "c0"))), new SqlExpr.NullLit(),
                SqlExpr.Reason.OPERATOR);
        SqlSelect inner = select(prices("t0"), null, col("t0", "date"), count(col("t0", "symbol"), col("t0", "date")));
        SqlSelect keyed = (SqlSelect) KeyedCounts.fold(select(new SqlSource.Subselect(inner, "t6", null), null,
                col("t6", "c0"), value), KEYS);
        assertEquals(col("t6", "c0"), keyed.projections().get(1).expr(), keyed.toString());
        // no key, no decision: the CASE stays
        SqlSelect unkeyed = (SqlSelect) KeyedCounts.fold(select(new SqlSource.Subselect(select(prices("t0"), null,
                col("t0", "date"), count(col("t0", "date"))), "t6", null), null, col("t6", "c0"), value), KEYS);
        assertEquals(true, unkeyed.projections().get(1).expr() instanceof SqlExpr.Case, unkeyed.toString());
    }

    @Test
    void aDecidedCaseOfALiteralKeepsTheLiteralsRules() {
        // #291's first audit: only a value that reads a column is its decided CASE; a number's literal stays held at the
        // CASE's type (a bare 1 beside a SMALLINT is one, and 32767 + 1 overflows on DuckDB), and a text's is not folded
        SqlExpr one = ConstantArms.fold(new SqlExpr.Case(List.of(new SqlExpr.Case.When(new SqlExpr.BoolLit(true),
                new SqlExpr.IntLit(1))), new SqlExpr.NullLit(), SqlExpr.Reason.OPERATOR));
        assertEquals(new SqlExpr.Cast(new SqlExpr.IntLit(1), com.legend.sql.SqlType.Scalar.BIGINT,
                SqlExpr.Reason.OPERATOR), one, one.toString());
        SqlExpr text = ConstantArms.fold(new SqlExpr.Case(List.of(new SqlExpr.Case.When(new SqlExpr.BoolLit(true),
                new SqlExpr.StringLit("a"))), new SqlExpr.NullLit(), SqlExpr.Reason.OPERATOR));
        assertEquals(true, text instanceof SqlExpr.Case, text.toString());
        // a column under the decided CASE is the column
        SqlExpr column = ConstantArms.fold(new SqlExpr.Case(List.of(new SqlExpr.Case.When(new SqlExpr.BoolLit(true),
                col("t6", "c0"))), new SqlExpr.NullLit(), SqlExpr.Reason.OPERATOR));
        assertEquals(col("t6", "c0"), column);
    }

    @Test
    void aCountOverTheWholeKeyIsOne() {
        assertEquals(true, folded(select(prices("t0"), null, col("t0", "date"),
                count(col("t0", "symbol"), col("t0", "date")))));
    }

    @Test
    void aCountOfAFrameWithoutTheRowIsNotFolded() {
        // the A2' review's finding 2 (2026-11-06): over one row a frame that ends a row back counts none of it; a frame
        // holding the row counts it
        SqlExpr.WindowCall.Frame back = new SqlExpr.WindowCall.Frame(SqlExpr.WindowCall.Frame.Kind.ROWS,
                new SqlExpr.WindowCall.Frame.Bound.UnboundedPreceding(), SqlExpr.WindowCall.Frame.Bound.Preceding.of(1));
        SqlExpr.WindowCall.Frame toDate = new SqlExpr.WindowCall.Frame(SqlExpr.WindowCall.Frame.Kind.ROWS,
                new SqlExpr.WindowCall.Frame.Bound.UnboundedPreceding(), new SqlExpr.WindowCall.Frame.Bound.CurrentRow());
        for (var f : List.of(back, toDate)) {
            SqlExpr counted = new SqlExpr.WindowCall(new SqlAgg.Reducer(SqlAgg.Fn.COUNT, List.of(), false, List.of()),
                    List.of(col("t0", "symbol"), col("t0", "date")), List.of(), f);
            assertEquals(f == toDate, folded(select(prices("t0"), null, col("t0", "date"), counted)), f.toString());
        }
    }

    @Test
    void aWhereFixingAKeysColumnLeavesTheRestAKey() {
        assertEquals(true, folded(select(prices("t0"), ko("t0"), col("t0", "date"), count(col("t0", "date")))));
        // without the WHERE, one date is every symbol's row of it
        assertEquals(false, folded(select(prices("t0"), null, col("t0", "date"), count(col("t0", "date")))));
        // a WHERE that is no equality to a literal fixes nothing
        assertEquals(false, folded(select(prices("t0"), SqlExpr.Call.of(SqlFn.GREATER, col("t0", "symbol"),
                new SqlExpr.StringLit("KO")), col("t0", "date"), count(col("t0", "date")))));
    }

    @Test
    void aCountOfTheWholeAnswerIsNeverFolded() {
        // toOne()'s guard counts the whole answer (no partition): a key pinned by its WHERE says at most one row, but a
        // database that does not enforce the key may hold two, and upstream checks the size whatever the store
        // declares (the final review of PR #81, 2026-11-09)
        SqlExpr pinned = SqlExpr.Call.of(SqlFn.AND, ko("t0"), SqlExpr.Call.of(SqlFn.EQUAL, col("t0", "date"),
                new SqlExpr.StringLit("2024-01-02")));
        assertEquals(false, folded(select(prices("t0"), pinned, col("t0", "close"), count())));
    }

    @Test
    void aFlattenedSelectHasNoKey() {
        // a select-list UNNEST (flatten) makes rows of each source row: a count over the source's key counts them
        // (the final review of PR #81, 2026-11-09: it had folded to 1)
        SqlExpr unnest = SqlExpr.Call.of(SqlFn.UNNEST, col("t0", "close"));
        SqlSelect flat = select(prices("t0"), null, col("t0", "symbol"), col("t0", "date"), unnest);
        SqlSource.Subselect t1 = new SqlSource.Subselect(flat, "t1", null);
        assertEquals(false, folded(select(t1, null, col("t1", "c2"), count(col("t1", "c0"), col("t1", "c1")))));
        // the same select without the UNNEST keeps the key
        SqlSelect plain = select(prices("t0"), null, col("t0", "symbol"), col("t0", "date"), col("t0", "close"));
        assertEquals(true, folded(select(new SqlSource.Subselect(plain, "t1", null), null, col("t1", "c2"),
                count(col("t1", "c0"), col("t1", "c1")))));
    }

    @Test
    void aKeyIsCarriedThroughPlainColumnsUnderEachName() {
        // the date named twice, as a line's period and its date: a key under either name
        SqlSelect line = select(prices("t0"), ko("t0"), col("t0", "date"), col("t0", "date"), col("t0", "close"));
        SqlSource.Subselect t1 = new SqlSource.Subselect(line, "t1", null);
        assertEquals(true, folded(select(t1, null, col("t1", "c1"), count(col("t1", "c1")))));
        // a computed column is no key
        SqlSelect computed = select(prices("t0"), ko("t0"),
                SqlExpr.Call.of(SqlFn.PLUS, col("t0", "close"), new SqlExpr.IntLit(1)));
        assertEquals(false, folded(select(new SqlSource.Subselect(computed, "t2", null), null,
                count(col("t2", "c0")))));
    }

    @Test
    void aJoinOnTheOtherSidesKeyKeepsThisSidesKey() {
        SqlSource.Subselect a = new SqlSource.Subselect(select(prices("t0"), ko("t0"), col("t0", "date")), "a",
                null);
        SqlSource.Subselect b = new SqlSource.Subselect(select(prices("t9"), ko("t9"), col("t9", "date")), "b",
                null);
        SqlExpr on = SqlExpr.Call.of(SqlFn.EQUAL, col("a", "c0"), col("b", "c0"));
        // the later of two dates the join makes equal is that date
        SqlExpr later = new SqlExpr.Case(List.of(new SqlExpr.Case.When(SqlExpr.Call.of(SqlFn.GREATER_EQUAL,
                col("a", "c0"), col("b", "c0")), col("a", "c0"))), col("b", "c0"), SqlExpr.Reason.OPERATOR);
        SqlSelect met = select(new SqlSource.Join(a, b, SqlSource.Join.Kind.INNER, on), null, later);
        assertEquals(true, folded(select(new SqlSource.Subselect(met, "m", null), null, count(col("m", "c0")))));
        // a count over the join itself, on either side's date
        assertEquals(true, folded(select(new SqlSource.Join(a, b, SqlSource.Join.Kind.INNER, on), null,
                count(col("b", "c0")))));
        // a join on no key multiplies rows: no key
        SqlSource.Subselect all = new SqlSource.Subselect(select(prices("t9"), null, col("t9", "date")), "b",
                null);
        assertEquals(false, folded(select(new SqlSource.Join(a, all, SqlSource.Join.Kind.INNER,
                SqlExpr.Call.of(SqlFn.EQUAL, col("a", "c0"), col("b", "c0"))), null, count(col("a", "c0")))));
    }

    @Test
    void aLeftJoinKeepsOnlyTheLeftsKey() {
        SqlSource.Subselect a = new SqlSource.Subselect(select(prices("t0"), ko("t0"), col("t0", "date")), "a",
                null);
        SqlSource.Subselect b = new SqlSource.Subselect(select(prices("t9"), ko("t9"), col("t9", "date")), "b",
                null);
        SqlSource.Join left = new SqlSource.Join(a, b, SqlSource.Join.Kind.LEFT,
                SqlExpr.Call.of(SqlFn.EQUAL, col("a", "c0"), col("b", "c0")));
        assertEquals(true, folded(select(left, null, count(col("a", "c0")))));
        // the right's columns may be null where no row met: no key of them, nor an equality
        assertEquals(false, folded(select(left, null, count(col("b", "c0")))));
    }

    @Test
    void aGroupIsUniqueOnItsKeys() {
        SqlSelect grouped = select(prices("t0"), null, col("t0", "symbol"),
                new SqlAgg.Reducer(SqlAgg.Fn.MAX, List.of(col("t0", "close")), false, List.of()))
                .withGroupBy(List.of(col("t0", "symbol")));
        assertEquals(true, folded(select(new SqlSource.Subselect(grouped, "g", null), null, col("g", "c0"),
                count(col("g", "c0")))));
    }

    @Test
    void onlyACountOfRowsIsFolded() {
        // COUNT(x) counts x's values, none where x is null
        SqlExpr countOfX = new SqlExpr.WindowCall(new SqlAgg.Reducer(SqlAgg.Fn.COUNT, List.of(col("t0", "close")),
                false, List.of()), List.of(col("t0", "symbol"), col("t0", "date")), List.of(), null);
        assertEquals(false, folded(select(prices("t0"), null, countOfX)));
        // a table of no declared key
        SqlSource.Table plain = new SqlSource.Table("trades", "t5", List.of(), false, Map.of(),
                com.legend.sql.NameQuoting.BARE);
        assertEquals(false, folded(select(plain, null, count(col("t5", "symbol"), col("t5", "date")))));
    }
}
