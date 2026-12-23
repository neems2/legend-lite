// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** What a query inside another reads of a row around it is that row's: here every table names its number {@code x}. */
class OuterRowReadsTest extends AbstractDatabaseTest {

    private static final String TRADES = "|#TDS{id:Integer[1], k:String[1], x:Float[1]\n1, A, 100.0\n2, B, 200.0\n3, C, 300.0}#";
    private static final String BOOK = "#TDS{k:String[1], x:Float[1]\nA, 2.0\nA, 4.0\nB, 3.0}#";
    private static final String RATES = "#TDS{k:String[1], x:Float[1]\nA, 10.0\nB, 20.0}#";
    private static final String SUMS = BOOK + "->groupBy(~[k], ~[x: q|$q.x : y|$y->sum(), n: q|$q : y|$y->size()])";
    private static final String RANKED = BOOK + "->extend(over(~k, ~x->ascending()), ~n: {p,w,r|$p->rowNumber($r)})";

    @BeforeEach
    void setUp() {
        connection = backend().openSession();
    }

    @AfterEach
    void tearDown() {
        if (connection != null) {
            connection.close();
        }
    }

    /** What {@code value} is for each of the trades {@code t}. */
    private List<Object> ofEach(String value) {
        return column(TRADES + "->extend(~v: t|" + value + ")->sort(ascending(~id))->select(~v)");
    }

    private List<Object> column(String query) {
        return executeRelation(query).rows().stream().map(List::getFirst).toList();
    }

    private static String rate(String row, String value) {
        return RATES + "->filter(z|$z.k == $" + row + ".k)->map(z|" + value + ")->toOne()";
    }

    @Test
    void aSumReadsTheRowAroundIt() {
        List<Object> amounts = Arrays.asList(600.0, 600.0, null);
        String its = BOOK + "->filter(q|$q.k == $t.k)";
        assertEquals(amounts, ofEach(its + "->groupBy(~[k], ~[y: q|$q.x * $t.x : y|$y->sum()])->map(q|$q.y)->toOne()"));
        assertEquals(amounts, ofEach(its + "->aggregate(~y: q|$q.x * $t.x : y|$y->sum())->map(q|$q.y)->toOne()"));
        assertEquals(Arrays.asList(60.0, 60.0, null), ofEach(its + "->groupBy(~[k], ~[y: q|$q.x * " + rate("t", "$z.x")
                + " : y|$y->sum()])->map(q|$q.y)->toOne()"));
    }

    @Test
    void aSumOverAWholeTableReadsTheRowAroundIt() {
        assertEquals(Arrays.asList(600.0, 600.0, null), ofEach(BOOK + "->groupBy(~[k], ~[y: q|$q.x * $t.x : y|$y->sum()])->filter(q|$q.k == $t.k)"
                + "->map(q|$q.y)->toOne()"));
    }

    @Test
    void aLookupInAGroupReadsTheGroupsRow() {
        String total = SUMS + "->extend(~y: d|" + rate("d", "$z.x * $d.x") + ")->filter(q|$q.k == $t.k)->map(q|$q.y)->toOne()";
        assertEquals(Arrays.asList(60.0, 60.0, null), ofEach(total));
        // and so in a sum of its own, whose row has an x too
        assertEquals(Arrays.asList(60.0, 60.0, null), column(TRADES + "->groupBy(~[id], ~[v: t|" + total
                + " : y|$y->sum()])->sort(ascending(~id))->select(~v)"));
        assertEquals(List.of(1L, 2L), column(TRADES + "->filter(t|" + total + " < 100.0)->sort(ascending(~id))->select(~id)"));
    }

    /** Written in the lookup itself, a count would be of the lookup's own rows. */
    @Test
    void aGroupsSumAndCountAreReadInsideALookup() {
        String groups = "|" + SUMS;
        assertEquals(List.of("A"), column(groups + "->filter(g|" + rate("g", "$g.n") + " > 1)->select(~k)"));
        assertEquals(List.of("B"), column(groups + "->filter(g|" + rate("g", "$z.x - $g.x") + " > 5.0)->select(~k)"));
        assertEquals(List.of("A"), column(groups + "->filter(g|" + BOOK + "->filter(z|$z.k == $g.k && ($z.x == $g.x - 2.0))->size() > 0)->select(~k)"));
        assertEquals(List.of(60.0, 60.0), column(groups + "->extend(~v: g|" + rate("g", "$z.x * $g.x") + ")->sort(ascending(~k))->select(~v)"));
    }

    @Test
    void aRankIsReadInsideALookup() {
        assertEquals(List.of(4.0), column("|" + RANKED + "->filter(g|" + rate("g", "$g.n") + " > 1)->select(~x)"));
        assertEquals(List.of(2.0, 3.0), column("|" + RANKED + "->filter(g|#TDS{n:Integer[1], w:Integer[1]\n1, 5}#->filter(z|$z.n == $g.n)->map(z|$z.w)->toOne() > 0)"
                + "->sort(ascending(~x))->select(~x)"));
        assertEquals(List.of(10.0, 20.0, 20.0), column("|" + RANKED + "->extend(~v: g|" + rate("g", "$z.x * $g.n") + ")->sort([ascending(~k), ascending(~x)])->select(~v)"));
    }

    @Test
    void aListIsMadeOfAGroupsSumOrARank() {
        String groups = "|" + SUMS;
        for (String list : List.of("flatten([$g.x, 1.0], ~v)", "[$g.x, 1.0]->flatten(~v)")) {
            assertEquals(List.of("A"), column(groups + "->filter(g|" + list + "->filter(v|$v.v > 5.0)->size() > 0)->select(~k)"), list);
        }
        assertEquals(List.of("A"), column(groups + "->filter(g|flatten([$g.n, 0], ~v)->filter(v|$v.v > 1)->size() > 0)->select(~k)"));
        assertEquals(List.of(1L, 0L), column(groups + "->extend(~v: g|flatten([$g.x, 1.0], ~v)->filter(v|$v.v > 5.0)->size())->sort(ascending(~k))->select(~v)"));
        assertEquals(List.of(4.0), column("|" + RANKED + "->filter(g|flatten([$g.n, 0], ~v)->filter(v|$v.v > 1)->size() > 0)->select(~x)"));
    }

    /** SQL takes a sum over the row around alone for that row's query's own. */
    @Test
    void aSumOfTheRowAroundItAloneIsRefusedByName() {
        RuntimeException e = assertThrows(RuntimeException.class, () -> ofEach(BOOK + "->filter(q|$q.k == $t.k)->aggregate(~y: q|$t.x : y|$y->sum())->map(q|$q.y)->toOne()"));
        assertEquals("the aggregate 'y' is over the outer row's value alone: take it outside the group, times the group's count() where it is a sum",
                e.getMessage());
    }
}
