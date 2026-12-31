// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import com.legend.sql.SqlQuery;
import com.legend.sql.SqlSelect;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * {@link CutRowsFirst}: the statement of a query it tunes is the statement of the same query written with the cut
 * by hand, which the fold rules write too ({@link BothRoads}); the selects it leaves alone; and the selects written
 * uncut, a value over the cut being one that can raise.
 */
class CutRowsFirstTest {

    private static final String PERSON = PlanTest.PERSON;
    /** A person's firm beside them, its columns under {@code f_}; a person of no firm is kept. */
    private static final String EMPLOYED = PlanTest.EMPLOYED;
    /** The firm's city beside those, under {@code c_}. */
    private static final String PLACED = "->join(" + PlanTest.CITY
            + ", JoinKind.LEFT, {r, c|$r.f_CITY == $c.C_NAME}, 'c_')";
    private static final String OLDEST = "->sort(~AGE->descending())";
    private static final String LISTED = "->project(~[who: r|$r.NAME, years: r|$r.AGE, at: r|$r.f_CITY])";

    private static Plan planOf(String query) {
        Plan plan = Plan.of(PlanTest.lowerer(), PlanTest.typed(query));
        assertNotNull(plan, query);
        return plan;
    }

    private static SqlQuery written(String query) {
        return PlanTest.lowerer().lower(List.of(PlanTest.typed(query)));
    }

    /** A query the pass tunes, and the same query with the table cut by hand before it is joined. */
    static Stream<List<String>> cutByHand() {
        return Stream.of(
                // the oldest ten, each with their firm
                List.of(PERSON + EMPLOYED + OLDEST + "->limit(10)",
                        PERSON + OLDEST + "->limit(10)" + EMPLOYED + OLDEST + "->limit(10)"),
                // two keys
                List.of(PERSON + EMPLOYED + "->sort([~AGE->descending(), ~NAME->ascending()])->limit(10)",
                        PERSON + "->sort([~AGE->descending(), ~NAME->ascending()])->limit(10)" + EMPLOYED
                                + "->sort([~AGE->descending(), ~NAME->ascending()])->limit(10)"),
                // two tables joined
                List.of(PERSON + EMPLOYED + PLACED + OLDEST + "->limit(10)",
                        PERSON + OLDEST + "->limit(10)" + EMPLOYED + PLACED + OLDEST + "->limit(10)"),
                // rows skipped: the table keeps those skipped and those kept
                List.of(PERSON + EMPLOYED + OLDEST + "->drop(20)->limit(10)",
                        PERSON + OLDEST + "->limit(30)" + EMPLOYED + OLDEST + "->drop(20)->limit(10)"),
                List.of(PERSON + EMPLOYED + OLDEST + "->slice(20, 30)",
                        PERSON + OLDEST + "->limit(30)" + EMPLOYED + OLDEST + "->slice(20, 30)"),
                // a condition on the table's own rows stays with the table
                List.of(PERSON + "->filter(p|$p.AGE > 30)" + EMPLOYED + OLDEST + "->limit(10)",
                        PERSON + "->filter(p|$p.AGE > 30)" + OLDEST + "->limit(10)" + EMPLOYED + OLDEST + "->limit(10)"),
                // a key under a new name is the table's column still
                List.of(PERSON + EMPLOYED + LISTED + "->sort(~years->descending())->limit(5)",
                        PERSON + OLDEST + "->limit(5)" + EMPLOYED + LISTED + "->sort(~years->descending())->limit(5)"),
                // columns listed between the order and the cut
                List.of(PERSON + EMPLOYED + OLDEST + LISTED + "->limit(5)",
                        PERSON + OLDEST + "->limit(5)" + EMPLOYED + OLDEST + LISTED + "->limit(5)"),
                // a select under another is tuned as the one at the top is
                List.of(PERSON + EMPLOYED + OLDEST + "->limit(10)->filter(r|$r.AGE > 30)",
                        PERSON + OLDEST + "->limit(10)" + EMPLOYED + OLDEST + "->limit(10)->filter(r|$r.AGE > 30)"),
                // and so is each query of several put together
                List.of(PERSON + EMPLOYED + OLDEST + "->limit(10)->concatenate(" + PERSON + EMPLOYED + OLDEST
                                + "->drop(2)->limit(3))",
                        PERSON + OLDEST + "->limit(10)" + EMPLOYED + OLDEST + "->limit(10)->concatenate(" + PERSON
                                + OLDEST + "->limit(5)" + EMPLOYED + OLDEST + "->drop(2)->limit(3))"),
                // a value that cannot raise is made of the rows kept
                List.of(PERSON + EMPLOYED + "->extend(~older: r|$r.AGE + 1)" + OLDEST + "->limit(10)",
                        PERSON + OLDEST + "->limit(10)" + EMPLOYED + "->extend(~older: r|$r.AGE + 1)" + OLDEST
                                + "->limit(10)"));
    }

    @ParameterizedTest
    @MethodSource("cutByHand")
    @DisplayName("a table joined, sorted by its own columns and cut is cut before it is joined, as by hand")
    void cutAsByHand(List<String> pair) {
        assertEquals(written(pair.get(1)), written(pair.get(0)), pair.get(0));
        Plan asked = planOf(pair.get(0));
        assertNotSame(asked, asked.tuned(), pair.get(0));
        // the query cut by hand is as the pass would make it: the pass tunes a table's rows once
        Plan byHand = planOf(pair.get(1));
        assertSame(byHand, byHand.tuned(), pair.get(1));
    }

    /** A sort by {@code keys}, each a column's two names (the table's, the list's) and whether it ascends. */
    private static String sorted(List<List<String>> keys, int name) {
        List<String> parts = new ArrayList<>();
        for (List<String> key : keys) {
            parts.add("~" + key.get(name) + "->" + key.get(2) + "()");
        }
        return "->sort(" + (parts.size() == 1 ? parts.get(0) : "[" + String.join(", ", parts) + "]") + ")";
    }

    @Test
    @DisplayName("every make of a condition, joins, a list, keys and a cut is cut as by hand")
    void madeCutsAreAsByHand() {
        List<String> age = List.of("AGE", "years");
        List<String> name = List.of("NAME", "who");
        List<List<List<String>>> orders = new ArrayList<>();
        for (String first : List.of("ascending", "descending")) {
            orders.add(List.of(List.of(age.get(0), age.get(1), first)));
            orders.add(List.of(List.of(name.get(0), name.get(1), first)));
            String second = first.equals("ascending") ? "descending" : "ascending";
            orders.add(List.of(List.of(age.get(0), age.get(1), first), List.of(name.get(0), name.get(1), second)));
            orders.add(List.of(List.of(name.get(0), name.get(1), first), List.of(age.get(0), age.get(1), second)));
        }
        // a cut, and how many rows of the table it needs
        List<List<String>> cuts = List.of(List.of("->limit(7)", "7"), List.of("->drop(3)->limit(7)", "10"),
                List.of("->slice(3, 10)", "10"));
        int made = 0;
        for (String held : List.of("", "->filter(p|$p.AGE > 30)")) {
            for (String joined : List.of(EMPLOYED, EMPLOYED + PLACED)) {
                for (String added : List.of("", "->extend(~older: r|$r.AGE + 1)")) {
                    for (int listed = 0; listed < 2; listed++) {
                        for (List<List<String>> keys : orders) {
                            for (List<String> cut : cuts) {
                                String over = joined + added + (listed == 1 ? LISTED : "") + sorted(keys, listed)
                                        + cut.get(0);
                                String asked = PERSON + held + over;
                                String byHand = PERSON + held + sorted(keys, 0) + "->limit(" + cut.get(1) + ")" + over;
                                assertEquals(written(byHand), written(asked), asked);
                                made++;
                            }
                        }
                    }
                }
            }
        }
        assertEquals(384, made);
    }

    @Test
    @DisplayName("the table keeps the rows skipped and the rows kept, in the keys' order; the cut over the join stays")
    void theTableIsCutToTheRowsSkippedAndKept() {
        Plan tuned = planOf(PERSON + EMPLOYED + LISTED + "->sort(~years->descending())->drop(20)->limit(10)").tuned();
        Plan.Rows rows = assertInstanceOf(Plan.Rows.class, tuned.steps.get(0));
        List<Plan.Step> table = rows.plan.steps;
        assertEquals(3, table.size());
        assertInstanceOf(Plan.Read.class, table.get(0));
        Plan.Order order = assertInstanceOf(Plan.Order.class, table.get(1));
        assertEquals(List.of("AGE"), order.keys.stream().map(k -> k.column()).toList());
        assertEquals(List.of(false), order.keys.stream().map(k -> k.ascending()).toList());
        Plan.Cut first = assertInstanceOf(Plan.Cut.class, table.get(2));
        assertEquals(-1, first.skip);
        assertEquals(30, first.keep);
        Plan.Cut last = assertInstanceOf(Plan.Cut.class, tuned.steps.get(tuned.steps.size() - 1));
        assertEquals(20, last.skip);
        assertEquals(10, last.keep);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            // a join that drops a row no row matched: the first rows of the table may all be dropped
            PERSON + "->join(" + PlanTest.FIRM + ", JoinKind.INNER, {p, f|$p.FIRM == $f.F_NAME}, 'f_')" + OLDEST + "->limit(10)",
            PERSON + EMPLOYED + "->join(" + PlanTest.CITY + ", JoinKind.INNER, {r, c|$r.f_CITY == $c.C_NAME}, 'c_')" + OLDEST
                    + "->limit(10)",
            // a key of the joined table says nothing of the first table's order
            PERSON + EMPLOYED + "->sort(~f_CITY->ascending())->limit(10)",
            PERSON + EMPLOYED + "->sort([~AGE->descending(), ~f_CITY->ascending()])->limit(10)",
            // a condition on joined rows may drop the first rows of the table
            PERSON + EMPLOYED + "->filter(r|$r.AGE > 30)" + OLDEST + "->limit(10)",
            // each different row once: several rows of the table may give one
            PERSON + EMPLOYED + "->distinct()" + OLDEST + "->limit(10)",
            // no order says which rows are first, and no cut asks for few
            PERSON + EMPLOYED + "->limit(10)",
            PERSON + EMPLOYED + OLDEST,
            PERSON + EMPLOYED + OLDEST + "->drop(10)",
            // nothing is joined
            PERSON + OLDEST + "->limit(10)",
            // more rows skipped and kept than a number counts
            PERSON + EMPLOYED + OLDEST + "->drop(9223372036854775806)->limit(5)",
    })
    @DisplayName("a select the cut cannot go under is left as it is")
    void leftAlone(String query) {
        Plan asked = planOf(query);
        assertSame(asked, asked.tuned(), query);
    }

    private static SqlSelect select(Plan plan) {
        return PlanWriter.write(PlanTest.lowerer(), plan);
    }

    /** A select with a value or a join's condition over the cut that can raise, and the same with one that cannot. */
    static Stream<List<String>> raising() {
        String placed = "->join(" + PlanTest.CITY + ", JoinKind.LEFT, {r, c|%s > $c.C_NAME->length()}, 'c_')";
        return Stream.of(
                // text that is no number, a division by nothing, a part past the text's end
                List.of(PERSON + EMPLOYED + "->extend(~n: r|$r.NAME->%s())" + OLDEST + "->limit(10)", "parseInteger", "length"),
                List.of(PERSON + EMPLOYED + "->extend(~n: r|$r.AGE %s ($r.AGE - 50))" + OLDEST + "->limit(10)", "/", "*"),
                List.of(PERSON + EMPLOYED + "->extend(~n: r|$r.AGE%s($r.AGE - 50))" + OLDEST + "->limit(10)", "->mod", " - "),
                List.of(PERSON + EMPLOYED + "->project(~[who: r|$r.NAME->%s, years: r|$r.AGE])"
                        + "->sort(~years->descending())->limit(10)", "substring(0, 3)", "toUpper()"),
                // one value of several
                List.of(PERSON + EMPLOYED + "->extend(~older: r|$r.AGE + 1)->extend(~n: r|$r.NAME->%s())" + OLDEST
                        + "->drop(2)->limit(10)", "parseInteger", "length"),
                // a join's condition, of either join
                List.of(PERSON + "->join(" + PlanTest.FIRM + ", JoinKind.LEFT, {p, f|$p.NAME->%s() == $f.F_NAME->length()}, 'f_')"
                        + OLDEST + "->limit(10)", "parseInteger", "length"),
                List.of(PERSON + EMPLOYED + placed.formatted("($r.AGE %s ($r.AGE - 50))") + OLDEST + "->limit(10)", "/", "*"),
                // under another select
                List.of(PERSON + EMPLOYED + "->extend(~n: r|$r.NAME->%s())" + OLDEST + "->limit(10)->filter(r|$r.AGE > 30)",
                        "parseInteger", "length"));
    }

    @ParameterizedTest
    @MethodSource("raising")
    @DisplayName("a value or a join's condition that can raise is computed for every row: the select is written uncut")
    void whatCanRaiseIsComputedForEveryRow(List<String> made) {
        String raising = made.get(0).formatted(made.get(1));
        Plan asked = planOf(raising);
        assertEquals(select(asked), select(asked.tuned()), raising);
        // with nothing over the cut that can raise, the same select is cut
        String quiet = made.get(0).formatted(made.get(2));
        Plan cut = planOf(quiet);
        assertNotEquals(select(cut), select(cut.tuned()), quiet);
    }

    @Test
    @DisplayName("of queries put together, the one with a value that can raise is written uncut and the other is cut")
    void eachQueryPutTogetherIsCutByItself() {
        String raising = PERSON + EMPLOYED + "->extend(~n: r|$r.NAME->parseInteger())" + OLDEST + "->limit(10)";
        String quiet = PERSON + EMPLOYED + "->extend(~n: r|$r.NAME->length())" + OLDEST + "->limit(10)";
        String byHand = PERSON + OLDEST + "->limit(10)" + EMPLOYED + "->extend(~n: r|$r.NAME->length())" + OLDEST
                + "->limit(10)";
        Plan asked = planOf(raising + "->concatenate(" + quiet + ")");
        // the plan of the query cut by hand, written as it was made: its first query as it was asked
        assertEquals(PlanWriter.rootUnion(PlanTest.lowerer(), planOf(raising + "->concatenate(" + byHand + ")")),
                PlanWriter.rootUnion(PlanTest.lowerer(), asked.tuned()));
    }
}
