// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * A value one query reads for another: a Float to its last digit, and for each row the value of its own key. It makes no
 * table, so the warehouses run it too.
 */
class LookedUpValuesTest extends AbstractDatabaseTest {

    /** Seventeen digits, a third, a large, a small and a negative one, and the ends of a double's range. */
    private static final List<Double> VALUES = List.of(0.1 + 0.2, 1.0 / 3.0, 1918.6466666666665, 185.46332835263038, 1948878528.8944077,
            -0.1, 1.0e300, 1.0e-300, Double.MAX_VALUE, Double.MIN_NORMAL);

    private static final String TABLE = "#TDS{k:Integer[1], x:Float[1]\n" + IntStream.range(0, VALUES.size())
            .mapToObj(k -> k + ", " + VALUES.get(k)).collect(Collectors.joining("\n")) + "}#";

    private static final String DOUBLED = "#TDS{k:Integer[1], x:Float[1]\n1, 0.5\n2, 1.5\n2, 2.5}#";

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

    private static String lookup(String rows) {
        return lookup(TABLE, rows, "x");
    }

    private static String lookup(String table, String rows, String column) {
        return table + "->filter(q|" + rows + ")->map(q|$q." + column + ")->toOne()";
    }

    /** The one value of the one row that {@code query} answers. */
    private Object one(String query) {
        var rows = executeRelation(query).rows();
        assertEquals(1, rows.size(), query);
        return rows.getFirst().getFirst();
    }

    /** What {@code query} answers beside each id, in the order of the ids. */
    private List<Object> beside(String query) {
        return executeRelation(query + "->sort(ascending(~id))").rows().stream().map(r -> r.get(1)).toList();
    }

    @Test
    void aValueBesideARowIsTheOneItWasReadFrom() {
        for (int k = 0; k < VALUES.size(); k++) {
            String value = lookup("$q.k == " + k);
            assertEquals(VALUES.get(k), one("|#TDS{id\n1}#->extend(~v: r|" + value + ")->select(~v)"));
            assertEquals(VALUES.get(k), one("{|let v = " + value + "; #TDS{id\n1}#->extend(~v: r|$v)->select(~v);}"));
        }
    }

    @Test
    void aFilterFindsTheRowOfAValueLookedUp() {
        for (int k = 0; k < VALUES.size(); k++) {
            assertEquals((long) k, one("|" + TABLE + "->filter(r|$r.x == " + lookup("$q.k == " + k) + ")->select(~k)"));
        }
        assertEquals((long) VALUES.indexOf(Double.MAX_VALUE),
                one("|" + TABLE + "->filter(r|$r.x == " + TABLE + "->map(q|$q.x)->max()->toOne())->select(~k)"));
    }

    @Test
    void eachRowFindsTheValueOfItsOwnKey() {
        // beside the values' own keys, one whose value may be empty and is, and an id that is no key
        String mayBeEmpty = TABLE.replace("x:Float[1]", "x:Float[0..1]").replace("}#", "\n" + VALUES.size() + ", null}#");
        String ids = IntStream.rangeClosed(0, VALUES.size() + 1).mapToObj(String::valueOf).collect(Collectors.joining("\n"));
        List<Object> found = new ArrayList<>(VALUES);
        found.addAll(Arrays.asList(null, null));
        for (String table : List.of(TABLE, mayBeEmpty)) {
            assertEquals(found, beside("|#TDS{id:Integer[1]\n" + ids + "}#->extend(~v: r|" + lookup(table, "$q.k == $r.id", "x") + ")"));
        }
    }

    @Test
    void aValueOfAnyKindIsFoundByKey() {
        String kinds = "#TDS{k:Integer[1], n:Integer[1], d:Decimal[1], s:String[1], b:Boolean[1], day:StrictDate[1], at:DateTime[1]\n"
                + "1, 5, 1.5, a, true, 2026-01-01, 2026-01-01T10:20:30.123456\n"
                + "2, 6, 2.5, b, false, 2026-01-02, 2026-01-02T10:20:30.123456}#";
        String mayBeEmpty = kinds.replace("[1]", "[0..1]").replace("k:Integer[0..1]", "k:Integer[1]").replace("}#", "\n3, null, null, null, null, null, null}#");
        for (String kind : List.of("n", "d", "s", "b", "day", "at")) {
            List<Object> found = Arrays.asList(one("|" + kinds + "->filter(q|$q.k == 1)->select(~" + kind + ")"),
                    one("|" + kinds + "->filter(q|$q.k == 2)->select(~" + kind + ")"), null);
            for (String table : List.of(kinds, mayBeEmpty)) {
                assertEquals(found, beside("|#TDS{id:Integer[1]\n1\n2\n3}#->extend(~v: r|" + lookup(table, "$q.k == $r.id", kind) + ")"), kind);
            }
        }
    }

    @Test
    void aFormulaAFilterAndASumReadEachRowsOwnValue() {
        String prices = "#TDS{k:String[1], from:Integer[1], to:Integer[1], x:Float[1]\nA, 1, 5, 0.5\nA, 5, 9, 2.0\nB, 1, 9, 4.0}#";
        String trades = "|#TDS{id:Integer[1], k:String[1], day:Integer[1], n:Float[1]\n1, A, 2, 10.0\n2, A, 7, 10.0\n3, B, 7, 10.0}#";
        String price = lookup(prices, "$q.k == $t.k && ($q.from <= $t.day) && ($q.to > $t.day)", "x");
        assertEquals(List.of(5.0, 20.0, 40.0), beside(trades + "->extend(~v: t|$t.n * " + price + ")->select(~[id, v])"));
        assertEquals(List.of("A", "B"), beside(trades + "->filter(t|" + price + " > 1.0)->select(~[id, k])"));
        assertEquals(List.of(25.0, 40.0), beside(trades + "->groupBy(~[k], ~[v: t|$t.n * " + price + " : y|$y->sum()])->rename(~k, ~id)"));
    }

    @Test
    void noRowIsNoValue() {
        assertNull(one("|#TDS{id\n1}#->extend(~v: r|" + lookup("$q.k == 99") + ")->select(~v)"));
    }

    /** The key is worked out from two columns: Databricks passes over a doubled key no plain column has by itself. */
    @Test
    void aKeyThatIsThereTwiceIsNothingToARowOfAnotherKey() {
        assertEquals(Arrays.asList(0.5, null), beside("|#TDS{id:Integer[1], m:Integer[1]\n1, 0\n2, 1}#->extend(~v: r|"
                + lookup(DOUBLED, "$q.k == $r.id + $r.m", "x") + ")->select(~[id, v])"));
    }

    @Test
    void twoRowsAreRefused() {
        assertThrows(RuntimeException.class, () -> one("|#TDS{id\n1}#->extend(~v: r|" + lookup("$q.k < 2") + ")->select(~v)"),
                "two rows for one value");
        for (String two : List.of("1.5\n2, 2.5", "1.5\n2, 1.5", "1.5\n2, null", "null\n2, 1.5", "null\n2, null")) {
            String table = "#TDS{k:Integer[1], x:Float[0..1]\n1, 0.5\n2, " + two + "}#";
            assertThrows(RuntimeException.class, () -> beside("|#TDS{id:Integer[1]\n1\n2}#->extend(~v: r|"
                    + lookup(table, "$q.k == $r.id", "x") + ")"), "two rows for one of the keys: " + two);
        }
    }
}
