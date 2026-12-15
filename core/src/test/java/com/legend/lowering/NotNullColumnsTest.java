// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.legend.sql.OutputCol;
import com.legend.sql.RaiseKind;
import com.legend.sql.SqlAgg;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;
import com.legend.sql.SqlQuery;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlSource;
import com.legend.sql.SqlType;
import com.legend.testbackend.TestBackends;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * {@link NotNullColumns}: an answer's filter {@code v IS NOT NULL}, over a value a select below computes, read from the
 * value's own inputs passed up by name, where it takes a computation apart -- and each place it must not reach: a
 * value that is a column under its CASE (it would take nothing apart, and its passed columns can keep a level that
 * would have been merged away: the island's Sharpe, 2026-12-13), a quotient whose divisor may be zero, an arm it
 * cannot take apart (copied, it would cost what it saved: the core set's Cypher statements). A check stays its CASE's
 * condition, read before its arm, so it refuses on the rows it refused on.
 */
class NotNullColumnsTest {

    private static SqlExpr num(String table, String name) {
        return SqlExpr.Column.of(table, name, SqlType.Scalar.DOUBLE, true, OutputCol.Origin.DERIVED);
    }

    private static SqlSource.Table t(String alias) {
        return new SqlSource.Table("t", alias, List.of(), false, Map.of(), com.legend.sql.NameQuoting.BARE);
    }

    private static SqlSelect select(SqlSource from, SqlExpr where, Map<String, SqlExpr> projections) {
        List<SqlSelect.Projection> ps = new java.util.ArrayList<>();
        projections.forEach((name, e) -> ps.add(new SqlSelect.Projection(e, name,
                new OutputCol(name, SqlType.Scalar.DOUBLE, true, OutputCol.Origin.DERIVED))));
        return SqlSelect.starOf(from).withProjections(ps).withWhere(where);
    }

    private static SqlExpr notNull(SqlExpr e) {
        return SqlExpr.Call.of(SqlFn.IS_NOT_NULL, e);
    }

    private static SqlExpr dbl(SqlExpr e) {
        return new SqlExpr.Cast(e, SqlType.Scalar.DOUBLE, SqlExpr.Reason.OPERATOR);
    }

    private static SqlExpr when(SqlExpr condition, SqlExpr then, SqlExpr otherwise) {
        return new SqlExpr.Case(List.of(new SqlExpr.Case.When(condition, then)), otherwise, SqlExpr.Reason.OPERATOR);
    }

    private static final SqlExpr ZERO = new SqlExpr.IntLit(0);

    /** {@code SELECT t1.v FROM (SELECT <value> AS v FROM t AS t0) AS t1 WHERE <test of t1.v>}. */
    private static SqlQuery answer(SqlExpr value, java.util.function.UnaryOperator<SqlExpr> test) {
        SqlSelect inner = select(t("t0"), null, Map.of("v", value));
        SqlExpr v = num("t1", "v");
        return select(new SqlSource.Subselect(inner, "t1", null), test.apply(v), Map.of("v", v));
    }

    /** The select's WHERE, as the in-process database writes it. */
    private static String where(SqlSelect s) {
        SqlExpr w = java.util.Objects.requireNonNull(s.where());
        String text = sql(select(t("t9"), w, Map.of("one", new SqlExpr.IntLit(1))));
        return text.substring(text.indexOf(" WHERE ") + " WHERE ".length()).trim();
    }

    private static String sql(SqlQuery q) {
        return TestBackends.inProcess().get(0).dialect().render(q).toString().replaceAll("\\s+", " ");
    }

    /** A quotient its CASE guards against a zero divisor. */
    private static final SqlExpr GUARDED = when(SqlExpr.Call.of(SqlFn.EQUAL, num("t0", "y"), ZERO),
            new SqlExpr.NullLit(), SqlExpr.Call.of(SqlFn.DIVIDE, dbl(num("t0", "x")), dbl(num("t0", "y"))));

    @Test
    void aGuardedQuotientIsReadFromItsInputs() {
        SqlSelect lifted = (SqlSelect) NotNullColumns.lean(answer(GUARDED, NotNullColumnsTest::notNull));
        // CASE WHEN y = 0 THEN FALSE ELSE x IS NOT NULL AND y IS NOT NULL END: y = 0 not TRUE and y not NULL is
        // NOT y = 0, which is NULL where y is (a WHERE's FALSE); y's own NULL test is not written again
        assertEquals("NOT \"t1\".\"nn0_y\" = 0 AND \"t1\".\"nn0_x\" IS NOT NULL", where(lifted));
        String rewritten = sql(lifted);
        // NOT v IS NULL is the same test
        assertEquals(rewritten, sql(NotNullColumns.lean(answer(GUARDED, v -> SqlExpr.Call.of(SqlFn.NOT,
                SqlExpr.Call.of(SqlFn.IS_NULL, v))))));
    }

    @Test
    void aClampedQuotientAndAnArithmeticAreReadFromTheirInputs() {
        // c / greatest(1.0, abs(c)): the divisor is at least 1, never NULL
        SqlExpr clamp = SqlExpr.Call.of(SqlFn.DIVIDE, dbl(num("t0", "x")), dbl(SqlExpr.Call.of(SqlFn.GREATEST,
                new SqlExpr.DecimalLit(java.math.BigDecimal.ONE), SqlExpr.Call.of(SqlFn.ABS, num("t0", "x")))));
        assertEquals("\"t1\".\"nn0_x\" IS NOT NULL",
                where((SqlSelect) NotNullColumns.lean(answer(clamp, NotNullColumnsTest::notNull))));
        // the same operand twice is tested once
        SqlExpr square = SqlExpr.Call.of(SqlFn.TIMES, num("t0", "x"), num("t0", "x"));
        assertEquals("\"t1\".\"nn0_x\" IS NOT NULL",
                where((SqlSelect) NotNullColumns.lean(answer(square, NotNullColumnsTest::notNull))));
    }

    @Test
    void aCheckStaysTheConditionReadFirst() {
        // CASE WHEN <check> THEN v ELSE NULL END: the check is the condition of the rewritten test, read before its arm
        SqlExpr raise = SqlExpr.Call.of(SqlFn.ERROR, new SqlExpr.RaiseText(RaiseKind.DIVIDE_BY_ZERO, List.of()));
        SqlExpr check = when(SqlExpr.Call.of(SqlFn.GREATER, num("t0", "m"), new SqlExpr.IntLit(1)), raise,
                new SqlExpr.BoolLit(true));
        String rewritten = where((SqlSelect) NotNullColumns.lean(answer(when(check, GUARDED, new SqlExpr.NullLit()),
                NotNullColumnsTest::notNull)));
        assertEquals(true, rewritten.startsWith("CASE WHEN CASE WHEN \"t1\".\"nn0_m\" > 1 THEN"), rewritten);
        assertEquals(true, rewritten.contains("THEN NOT \"t1\".\"nn0_y\" = 0 AND \"t1\".\"nn0_x\" IS NOT NULL ELSE"
                + " FALSE END"), rewritten);
    }

    @Test
    void aGuardOverAColumnNothingTestsStaysACase() {
        // z > 0 is NULL where z is, and nothing else tests z: NOT (z > 0) AND ... would drop the rows CASE keeps
        SqlExpr sum = when(SqlExpr.Call.of(SqlFn.GREATER, num("t0", "z"), ZERO), new SqlExpr.NullLit(),
                SqlExpr.Call.of(SqlFn.PLUS, num("t0", "x"), num("t0", "y")));
        assertEquals("CASE WHEN \"t1\".\"nn0_z\" > 0 THEN FALSE ELSE \"t1\".\"nn0_x\" IS NOT NULL AND \"t1\"."
                + "\"nn0_y\" IS NOT NULL END", where((SqlSelect) NotNullColumns.lean(answer(sum,
                NotNullColumnsTest::notNull))));
    }

    @Test
    void aFilterThatWouldTakeNothingApartIsLeftAsItIs() {
        // a column under its CASE
        SqlQuery bare = answer(when(SqlExpr.Call.of(SqlFn.GREATER, num("t0", "y"), ZERO), num("t0", "x"),
                new SqlExpr.NullLit()), NotNullColumnsTest::notNull);
        assertSame(bare, NotNullColumns.lean(bare));
        // a quotient whose divisor may be zero (a NULL there on one database, an error on another)
        SqlQuery unguarded = answer(SqlExpr.Call.of(SqlFn.DIVIDE, dbl(num("t0", "x")), dbl(num("t0", "y"))),
                NotNullColumnsTest::notNull);
        assertSame(unguarded, NotNullColumns.lean(unguarded));
        // an arm it cannot take apart
        SqlQuery upper = answer(when(SqlExpr.Call.of(SqlFn.GREATER, num("t0", "y"), ZERO), SqlExpr.Call.of(SqlFn.TIMES,
                num("t0", "x"), SqlExpr.Call.of(SqlFn.SQRT, num("t0", "y"))), new SqlExpr.NullLit()),
                NotNullColumnsTest::notNull);
        assertSame(upper, NotNullColumns.lean(upper));
    }

    @Test
    void aSideAJoinPadsIsNotFollowed() {
        // #285's audit, 2: on a LEFT join's unmatched row every column of the right side is NULL; a test TRUE there
        // (CASE WHEN x > 0 THEN x IS NOT NULL ELSE TRUE END) would keep a row whose value is NULL
        SqlExpr arm = when(SqlExpr.Call.of(SqlFn.GREATER, num("t0", "x"), ZERO),
                SqlExpr.Call.of(SqlFn.TIMES, num("t0", "x"), new SqlExpr.IntLit(2)), new SqlExpr.IntLit(0));
        SqlSelect right = select(t("t0"), null, Map.of("v", arm));
        SqlExpr v = num("t2", "v");
        for (SqlSource.Join.Kind kind : List.of(SqlSource.Join.Kind.LEFT, SqlSource.Join.Kind.FULL,
                SqlSource.Join.Kind.ASOF_LEFT)) {
            SqlSource joined = new SqlSource.Join(t("t9"), new SqlSource.Subselect(right, "t2", null), kind,
                    SqlExpr.Call.of(SqlFn.GREATER, num("t9", "id"), ZERO));
            SqlQuery q = select(joined, notNull(v), Map.of("v", v));
            assertSame(q, NotNullColumns.lean(q), kind.toString());
        }
        // a RIGHT join pads its left side: the subselect there is not followed
        SqlSource padsLeft = new SqlSource.Join(new SqlSource.Subselect(right, "t2", null), t("t9"),
                SqlSource.Join.Kind.RIGHT, SqlExpr.Call.of(SqlFn.GREATER, num("t9", "id"), ZERO));
        SqlQuery rightJoined = select(padsLeft, notNull(v), Map.of("v", v));
        assertSame(rightJoined, NotNullColumns.lean(rightJoined));
        // nor through a level that only passes the value on over a LEFT join's padded side
        SqlSelect passing = select(new SqlSource.Join(t("t9"), new SqlSource.Subselect(right, "t2", null),
                SqlSource.Join.Kind.LEFT, SqlExpr.Call.of(SqlFn.GREATER, num("t9", "id"), ZERO)), null, Map.of("v", v));
        SqlExpr pv = num("t3", "v");
        SqlQuery passed = select(new SqlSource.Subselect(passing, "t3", null), notNull(pv), Map.of("v", pv));
        assertSame(passed, NotNullColumns.lean(passed));
        // the side a join never pads is followed
        SqlSource inner = new SqlSource.Join(t("t9"), new SqlSource.Subselect(right, "t2", null),
                SqlSource.Join.Kind.INNER, SqlExpr.Call.of(SqlFn.GREATER, num("t9", "id"), ZERO));
        SqlSelect followed = (SqlSelect) NotNullColumns.lean(select(inner, notNull(v), Map.of("v", v)));
        assertEquals(true, where(followed).contains("nn0_x"), where(followed));
    }

    @Test
    void aTestingSelectWithAStarIsLeftAsItIs() {
        // #285's audit, 3: its star would answer the columns brought up
        SqlSelect inner = select(t("t0"), null, Map.of("v", GUARDED));
        SqlQuery starred = SqlSelect.starOf(new SqlSource.Subselect(inner, "t1", null)).withProjections(List.of(
                new SqlSelect.Projection(new SqlExpr.Star("t1"), null, null))).withWhere(notNull(num("t1", "v")));
        assertSame(starred, NotNullColumns.lean(starred));
    }

    @Test
    void aConditionHoldingASubqueryIsLeftAsItIs() {
        // #285's audit, 4: brought up, the subquery's own columns would be renamed with the select's
        SqlExpr exists = new SqlExpr.Exists(select(t("t5"), SqlExpr.Call.of(SqlFn.GREATER, num("t5", "id"),
                num("t0", "y")), Map.of("one", new SqlExpr.IntLit(1))));
        SqlQuery q = answer(when(exists, SqlExpr.Call.of(SqlFn.PLUS, num("t0", "x"), new SqlExpr.IntLit(1)),
                new SqlExpr.NullLit()), NotNullColumnsTest::notNull);
        assertSame(q, NotNullColumns.lean(q));
    }

    @Test
    void aCheckInTheElseStaysInItsBranch() {
        // #285's audit, S1: CASE WHEN y = 0 THEN FALSE ELSE <a test holding a check> END is not written as an AND, which
        // keeps no order: the check could be read where y = 0
        SqlExpr raise = SqlExpr.Call.of(SqlFn.ERROR, new SqlExpr.RaiseText(RaiseKind.DIVIDE_BY_ZERO, List.of()));
        SqlExpr check = when(SqlExpr.Call.of(SqlFn.GREATER, num("t0", "m"), new SqlExpr.IntLit(1)), raise,
                new SqlExpr.BoolLit(true));
        // y never NULL, so a guard over it alone could be written NOT y = 0 AND ...: only the check stops it (#285's
        // second audit, S-a: with a nullable y the test passed without the fix)
        SqlExpr y = SqlExpr.Column.of("t0", "y", SqlType.Scalar.DOUBLE, false, OutputCol.Origin.DERIVED);
        SqlExpr value = when(SqlExpr.Call.of(SqlFn.EQUAL, y, ZERO), new SqlExpr.NullLit(),
                when(check, SqlExpr.Call.of(SqlFn.PLUS, num("t0", "x"), new SqlExpr.IntLit(1)), new SqlExpr.NullLit()));
        String rewritten = where((SqlSelect) NotNullColumns.lean(answer(value, NotNullColumnsTest::notNull)));
        assertEquals(true, rewritten.startsWith("CASE WHEN \"t1\".\"nn0_y\" = 0 THEN FALSE ELSE CASE WHEN CASE WHEN"),
                rewritten);
    }

    @Test
    void aClampOverAnotherColumnIsNotTakenApart() {
        // #285's audit, S2: x / greatest(1, abs(y)) is NULL where y is on some databases (a GREATEST that does not
        // skip NULLs) and not on others; the clamp is taken apart only over the dividend's own columns
        SqlExpr other = SqlExpr.Call.of(SqlFn.DIVIDE, dbl(num("t0", "x")), dbl(SqlExpr.Call.of(SqlFn.GREATEST,
                new SqlExpr.DecimalLit(java.math.BigDecimal.ONE), SqlExpr.Call.of(SqlFn.ABS, num("t0", "y")))));
        SqlQuery q = answer(other, NotNullColumnsTest::notNull);
        assertSame(q, NotNullColumns.lean(q));
    }

    @Test
    void aStarLevelIsFollowed() {
        // SELECT t2.v FROM (SELECT t1.*, x AS w FROM (SELECT <guarded> AS v FROM t AS t0) AS t1) AS t2 WHERE t2.v ...
        SqlSelect inner = select(t("t0"), null, Map.of("v", GUARDED));
        SqlSelect starred = SqlSelect.starOf(new SqlSource.Subselect(inner, "t1", null)).withProjections(List.of(
                new SqlSelect.Projection(new SqlExpr.Star("t1"), null, null),
                new SqlSelect.Projection(new SqlExpr.IntLit(7), "w", null)));
        SqlExpr v = num("t2", "v");
        SqlQuery q = select(new SqlSource.Subselect(starred, "t2", null), notNull(v), Map.of("v", v));
        String rewritten = where((SqlSelect) NotNullColumns.lean(q));
        assertEquals(true, rewritten.startsWith("NOT \"t2\".\"nn0_y\" = 0 AND"), rewritten);
    }

    /** A count: a whole number, never NULL. */
    private static SqlExpr count(String table, String name) {
        return SqlExpr.Column.of(table, name, SqlType.Scalar.BIGINT, false, OutputCol.Origin.DERIVED);
    }

    private static SqlExpr or(SqlExpr... args) {
        return SqlExpr.Call.of(SqlFn.OR, args);
    }

    /** {@code SUM(t0.<of>) OVER (ORDER BY t0.o)}: a value its select's window computes. */
    private static SqlExpr window(String of) {
        return new SqlExpr.WindowCall(new SqlAgg.Reducer(SqlAgg.Fn.SUM, List.of(num("t0", of)), false, List.of()),
                List.of(), List.of(new SqlSelect.SortKey(num("t0", "o"), true, null, null)), null);
    }

    /** {@code SELECT 1 FROM (SELECT <each of below> FROM t AS t0) AS t1 WHERE <value> IS NOT NULL}: the value written
     *  in the select that tests it, over the columns of the select below. */
    private static SqlSelect tested(Map<String, SqlExpr> below, SqlExpr value) {
        return select(new SqlSource.Subselect(select(t("t0"), null, below), "t1", null), notNull(value),
                Map.of("one", new SqlExpr.IntLit(1)));
    }

    private static String inPlace(Map<String, SqlExpr> below, SqlExpr value) {
        return where((SqlSelect) NotNullColumns.lean(tested(below, value)));
    }

    /** n, va, c and x, each a window's result of the select below. */
    private static final Map<String, SqlExpr> WINDOWS = new java.util.LinkedHashMap<>();

    static {
        for (String name : List.of("n", "va", "c", "x", "y", "z")) {
            WINDOWS.put(name, window(name));
        }
    }

    @Test
    void aValueWrittenOverTheWindowsBelowIsTestedInPlaceAsPlainComparisons() {
        // a correlation's answer (lead_lag's, 2026-12-15): none under 63 pairs or where a side does not vary, else c
        // clamped. Nothing is below to read from: the test is taken apart where it stands, no column passed up, and
        // NOT (n < 63 OR va IS NULL OR va = 0) is n >= 63 AND NOT va = 0 -- each column read once, va's NULL test left
        // to its comparison (n, a count, is never NULL: a column that could be, and that nothing tests, keeps the
        // CASE -- aGuardOverAColumnNothingTestsStaysACase)
        SqlExpr n = count("t1", "n");
        SqlExpr va = num("t1", "va");
        SqlExpr c = num("t1", "c");
        SqlExpr clamped = SqlExpr.Call.of(SqlFn.DIVIDE, dbl(c), dbl(SqlExpr.Call.of(SqlFn.GREATEST,
                new SqlExpr.DecimalLit(java.math.BigDecimal.ONE), SqlExpr.Call.of(SqlFn.ABS, c))));
        SqlExpr value = when(or(SqlExpr.Call.of(SqlFn.LESS, n, new SqlExpr.IntLit(63)),
                SqlExpr.Call.of(SqlFn.IS_NULL, va), SqlExpr.Call.of(SqlFn.EQUAL, va, ZERO)),
                new SqlExpr.NullLit(), clamped);
        assertEquals("\"t1\".\"n\" >= 63 AND NOT \"t1\".\"va\" = 0 AND \"t1\".\"c\" IS NOT NULL",
                inPlace(WINDOWS, value));
    }

    @Test
    void onlyAValueOverTheWindowsOfTheSelectBelowIsTakenApartInPlace() {
        // #307's audit (2026-12-15): taken apart, a test is several, each of fewer columns, and a database applies a
        // test as far down as its columns reach. A window's result reaches no further than its own select; a column
        // only passed on, or computed from its row, reaches below it -- under a join, before the check that two lines'
        // rows meet (a ratio of two lines tied on a date, the divisor 0 there: answered where main refuses;
        // TsIslandTest.aRatioOfTwoLinesTiedOnADateIsRefusedThoughItsDivisorIsZeroThere). So the in-place path asks
        // that every column the value reads be a window's result in the one select below
        SqlExpr quotient = when(SqlExpr.Call.of(SqlFn.EQUAL, num("t1", "y"), ZERO), new SqlExpr.NullLit(),
                SqlExpr.Call.of(SqlFn.DIVIDE, dbl(num("t1", "x")), dbl(num("t1", "y"))));
        java.util.function.Function<Map<String, SqlExpr>, SqlSource> below =
                columns -> new SqlSource.Subselect(select(t("t0"), null, columns), "t1", null);
        assertEquals(true, NotNullColumns.windowsBelow(quotient, below.apply(WINDOWS)));
        assertEquals("NOT \"t1\".\"y\" = 0 AND \"t1\".\"x\" IS NOT NULL", inPlace(WINDOWS, quotient));
        // y only passed on by the select below, and y computed there from its row
        Map<String, SqlExpr> passed = new java.util.LinkedHashMap<>(WINDOWS);
        passed.put("y", num("t0", "y"));
        assertEquals(false, NotNullColumns.windowsBelow(quotient, below.apply(passed)));
        Map<String, SqlExpr> computed = new java.util.LinkedHashMap<>(WINDOWS);
        computed.put("y", SqlExpr.Call.of(SqlFn.PLUS, num("t0", "y"), new SqlExpr.IntLit(1)));
        assertEquals(false, NotNullColumns.windowsBelow(quotient, below.apply(computed)));
        // a table, and a join of two selects: there is no one select below whose windows they are
        assertEquals(false, NotNullColumns.windowsBelow(quotient, t("t1")));
        SqlSource join = new SqlSource.Join(below.apply(WINDOWS), new SqlSource.Subselect(select(t("t0"), null,
                WINDOWS), "t2", null), SqlSource.Join.Kind.INNER, new SqlExpr.BoolLit(true));
        assertEquals(false, NotNullColumns.windowsBelow(quotient, join));
        // a value that reads no column at all
        assertEquals(false, NotNullColumns.windowsBelow(ZERO, below.apply(WINDOWS)));
    }

    @Test
    void aValueTheSelectBelowComputesOverWindowsIsWrittenPlainlyToo() {
        // SELECT t2.v FROM (SELECT <value over t1's windows> AS v FROM (SELECT <windows> FROM t AS t0) AS t1) AS t2
        // WHERE t2.v IS NOT NULL: the value's inputs are passed up by name (a correlation's answer, 2026-12-15), and
        // each is a window's result of the one select below the value's, so its test is written plainly as well
        SqlExpr n = count("t1", "n");
        SqlExpr va = num("t1", "va");
        SqlExpr value = when(or(SqlExpr.Call.of(SqlFn.LESS, n, new SqlExpr.IntLit(63)),
                SqlExpr.Call.of(SqlFn.IS_NULL, va), SqlExpr.Call.of(SqlFn.EQUAL, va, ZERO)),
                new SqlExpr.NullLit(), SqlExpr.Call.of(SqlFn.PLUS, num("t1", "c"), num("t1", "x")));
        SqlSelect computing = select(new SqlSource.Subselect(select(t("t0"), null, WINDOWS), "t1", null), null,
                Map.of("v", value));
        SqlExpr v = num("t2", "v");
        SqlQuery q = select(new SqlSource.Subselect(computing, "t2", null), notNull(v), Map.of("v", v));
        assertEquals("\"t2\".\"nn0_n\" >= 63 AND NOT \"t2\".\"nn0_va\" = 0 AND \"t2\".\"nn0_c\" IS NOT NULL"
                + " AND \"t2\".\"nn0_x\" IS NOT NULL", where((SqlSelect) NotNullColumns.lean(q)));
        // over a table's columns (aGuardedQuotientIsReadFromItsInputs) the NOT stays one test, as before
    }

    @Test
    void anOrderComparisonOfExactNumbersIsItsComplementAndAFloatsStaysUnderItsNot() {
        SqlExpr n = count("t1", "n");
        SqlExpr rest = SqlExpr.Call.of(SqlFn.PLUS, num("t1", "x"), num("t1", "y"));
        String tail = " AND \"t1\".\"x\" IS NOT NULL AND \"t1\".\"y\" IS NOT NULL";
        // each of the four, a whole number against a whole number: <, <=, >, >=
        Map<SqlFn, String> complements = new java.util.LinkedHashMap<>();
        complements.put(SqlFn.LESS, ">=");
        complements.put(SqlFn.LESS_EQUAL, ">");
        complements.put(SqlFn.GREATER, "<=");
        complements.put(SqlFn.GREATER_EQUAL, "<");
        complements.forEach((fn, op) -> assertEquals("\"t1\".\"n\" " + op + " 5" + tail, inPlace(WINDOWS,
                when(SqlExpr.Call.of(fn, n, new SqlExpr.IntLit(5)), new SqlExpr.NullLit(), rest)), fn.toString()));
        // the literal on the left: the operands keep their sides
        assertEquals("5 >= \"t1\".\"n\"" + tail, inPlace(WINDOWS,
                when(SqlExpr.Call.of(SqlFn.LESS, new SqlExpr.IntLit(5), n), new SqlExpr.NullLit(), rest)));
        // a Decimal is exact too
        SqlExpr d = SqlExpr.Column.of("t1", "z", new SqlType.Decimal(38, 2), false, OutputCol.Origin.DERIVED);
        assertEquals("\"t1\".\"z\" > 1.50" + tail, inPlace(WINDOWS, when(SqlExpr.Call.of(SqlFn.LESS_EQUAL, d,
                new SqlExpr.DecimalLit(new java.math.BigDecimal("1.50"))), new SqlExpr.NullLit(), rest)));
        // a Float's stays under its NOT: a NaN is above every number on one database and compares FALSE with all on
        // another, so NOT (x < 1) and x >= 1 can differ there
        SqlExpr x = num("t1", "x");
        assertEquals("NOT \"t1\".\"x\" < 1 AND \"t1\".\"y\" IS NOT NULL", inPlace(WINDOWS,
                when(SqlExpr.Call.of(SqlFn.LESS, x, new SqlExpr.IntLit(1)), new SqlExpr.NullLit(),
                        SqlExpr.Call.of(SqlFn.PLUS, x, num("t1", "y")))));
    }

    @Test
    void aNullTestOfAColumnNoComparisonReadsIsItsOpposite() {
        // z is only NULL-tested: NOT (z IS NULL OR y = 0) is z IS NOT NULL AND NOT y = 0
        SqlExpr value = when(or(SqlExpr.Call.of(SqlFn.IS_NULL, num("t1", "z")),
                SqlExpr.Call.of(SqlFn.EQUAL, num("t1", "y"), ZERO)), new SqlExpr.NullLit(),
                SqlExpr.Call.of(SqlFn.DIVIDE, dbl(num("t1", "x")), dbl(num("t1", "y"))));
        assertEquals("\"t1\".\"z\" IS NOT NULL AND NOT \"t1\".\"y\" = 0 AND \"t1\".\"x\" IS NOT NULL",
                inPlace(WINDOWS, value));
    }

    @Test
    void aTestInPlaceThatWouldTakeNothingApartIsLeftAsItIs() {
        // a column under its CASE: nothing to take apart, the filter as written
        SqlExpr value = when(SqlExpr.Call.of(SqlFn.IS_NULL, num("t1", "z")), new SqlExpr.NullLit(), num("t1", "x"));
        SqlSelect q = tested(WINDOWS, value);
        assertSame(q, NotNullColumns.lean(q));
    }
}
