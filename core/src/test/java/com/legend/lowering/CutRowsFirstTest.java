// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import com.legend.sql.SqlQuery;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * {@link CutRowsFirst}: the statement of a query it tunes is the statement of the same query written with the cut
 * by hand, which the fold rules write too ({@link BothRoads}); and the selects it leaves alone.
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
                        PERSON + OLDEST + "->limit(10)" + EMPLOYED + OLDEST + "->limit(10)->filter(r|$r.AGE > 30)"));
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
                for (int listed = 0; listed < 2; listed++) {
                    for (List<List<String>> keys : orders) {
                        for (List<String> cut : cuts) {
                            String over = joined + (listed == 1 ? LISTED : "") + sorted(keys, listed) + cut.get(0);
                            String asked = PERSON + held + over;
                            String byHand = PERSON + held + sorted(keys, 0) + "->limit(" + cut.get(1) + ")" + over;
                            assertEquals(written(byHand), written(asked), asked);
                            made++;
                        }
                    }
                }
            }
        }
        assertEquals(192, made);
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
    })
    @DisplayName("a select the cut cannot go under is left as it is")
    void leftAlone(String query) {
        Plan asked = planOf(query);
        assertSame(asked, asked.tuned(), query);
    }
}
